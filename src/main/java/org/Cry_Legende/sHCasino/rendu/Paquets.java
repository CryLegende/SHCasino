package org.Cry_Legende.sHCasino.rendu;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Les éléments internes du serveur qu'il faut pour montrer une entité aux joueurs sans qu'elle existe dans le monde (repris
 * de SHShopJoueur, étiquettes des shops) : apparition, données complètes ou seulement changées, paquet groupé et retrait.
 * Tout est cherché une fois par son nom Mojang ; s'il manque quelque chose, la construction lève et rien n'est dessiné (les
 * parties se jouent quand même). Le déplacement d'une entité (la bille des roulettes) est cherché à part : s'il manque, seul
 * lui manque ({@link #deplacements()}). Les paquets se construisent sur le fil du serveur ; {@link #envoyer} sert sur
 * n'importe quel fil.
 */
final class Paquets {

    private final MethodHandle entityHandle;
    private final MethodHandle entityData;
    private final MethodHandle nonDefaultValues;
    private final MethodHandle packDirty;
    private final MethodHandle valeurId;
    private final MethodHandle entityType;
    private final MethodHandle newAddEntity;
    private final MethodHandle newSetData;
    private final MethodHandle newBundle;
    private final MethodHandle newRemove;
    private final MethodHandle playerHandle;
    private final MethodHandle connection;
    private final MethodHandle send;
    private final Object noMotion;
    /** Le déplacement d'une entité à un point du monde ; null quand le serveur n'a pas ces paquets. */
    private final MethodHandle newVec3;
    private final MethodHandle newPositionMoveRotation;
    private final MethodHandle newTeleport;
    /** L'événement d'une entité (le feu d'artifice qui éclate) ; null quand le serveur n'a pas ce paquet. */
    private final MethodHandle newEvent;

    Paquets() throws ReflectiveOperationException {
        MethodHandles.Lookup lookup = MethodHandles.lookup();
        String craftBukkit = Bukkit.getServer().getClass().getPackageName();

        Method handle = Class.forName(craftBukkit + ".entity.CraftEntity").getMethod("getHandle");
        Class<?> entity = handle.getReturnType();
        this.entityHandle = lookup.unreflect(handle);
        Method data = entity.getMethod("getEntityData");
        this.entityData = lookup.unreflect(data);
        this.nonDefaultValues = lookup.unreflect(data.getReturnType().getMethod("getNonDefaultValues"));
        this.packDirty = lookup.unreflect(data.getReturnType().getMethod("packDirty"));
        this.valeurId = lookup.unreflect(Class.forName("net.minecraft.network.syncher.SynchedEntityData$DataValue").getMethod("id"));
        Method type = entity.getMethod("getType");
        this.entityType = lookup.unreflect(type);

        Class<?> vec3 = Class.forName("net.minecraft.world.phys.Vec3");
        this.noMotion = vec3.getField("ZERO").get(null);

        String packets = "net.minecraft.network.protocol.game.";
        this.newAddEntity = lookup.findConstructor(Class.forName(packets + "ClientboundAddEntityPacket"),
                MethodType.methodType(void.class, int.class, UUID.class, double.class, double.class, double.class,
                        float.class, float.class, type.getReturnType(), int.class, vec3, double.class));
        this.newSetData = lookup.findConstructor(Class.forName(packets + "ClientboundSetEntityDataPacket"),
                MethodType.methodType(void.class, int.class, List.class));
        this.newBundle = lookup.findConstructor(Class.forName(packets + "ClientboundBundlePacket"),
                MethodType.methodType(void.class, Iterable.class));
        this.newRemove = lookup.findConstructor(Class.forName(packets + "ClientboundRemoveEntitiesPacket"),
                MethodType.methodType(void.class, int[].class));

        Method player = Class.forName(craftBukkit + ".entity.CraftPlayer").getMethod("getHandle");
        Field connectionField = player.getReturnType().getField("connection");
        this.playerHandle = lookup.unreflect(player);
        this.connection = lookup.unreflectGetter(connectionField);
        this.send = lookup.unreflect(connectionField.getType().getMethod("send",
                Class.forName("net.minecraft.network.protocol.Packet")));

        MethodHandle point = null;
        MethodHandle position = null;
        MethodHandle teleport = null;
        try {
            Class<?> pmr = Class.forName("net.minecraft.world.entity.PositionMoveRotation");
            point = lookup.findConstructor(vec3, MethodType.methodType(void.class, double.class, double.class, double.class));
            position = lookup.findConstructor(pmr, MethodType.methodType(void.class, vec3, vec3, float.class, float.class));
            teleport = lookup.findConstructor(Class.forName(packets + "ClientboundTeleportEntityPacket"),
                    MethodType.methodType(void.class, int.class, pmr, Set.class, boolean.class));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError absent) {
            point = null;
            position = null;
            teleport = null;
        }
        this.newVec3 = point;
        this.newPositionMoveRotation = position;
        this.newTeleport = teleport;

        MethodHandle evenement = null;
        try {
            evenement = lookup.findConstructor(Class.forName(packets + "ClientboundEntityEventPacket"),
                    MethodType.methodType(void.class, entity, byte.class));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError absent) {
            evenement = null;
        }
        this.newEvent = evenement;
    }

    /** Vrai quand une entité montrée peut recevoir un événement ({@link #evenement}). */
    boolean evenements() {
        return this.newEvent != null;
    }

    /**
     * L'événement {@code statut} de cette entité construite, pour l'entité montrée sous son propre numéro (17 : un feu
     * d'artifice éclate). Seulement quand {@link #evenements()}.
     */
    Object evenement(Entity entite, byte statut) {
        if (this.newEvent == null) {
            throw new IllegalStateException("le serveur n'a pas le paquet des événements d'entité");
        }
        try {
            return this.newEvent.invoke(this.entityHandle.invoke(entite), statut);
        } catch (Throwable e) {
            throw echec(e);
        }
    }

    /** Vrai quand une entité montrée peut être déplacée ({@link #deplacement}). */
    boolean deplacements() {
        return this.newTeleport != null;
    }

    /**
     * L'entité montrée sous ce numéro va à ce point du monde (position absolue, sans rotation) ; le client y glisse en
     * {@code teleport_duration} ticks, la durée que portent ses données. Seulement quand {@link #deplacements()}.
     */
    Object deplacement(int id, double x, double y, double z) {
        return deplacement(id, x, y, z, 0f, 0f);
    }

    /** Comme {@link #deplacement(int, double, double, double)}, l'entité tournée de ce lacet et de ce tangage (le client y glisse aussi). */
    Object deplacement(int id, double x, double y, double z, float yaw, float pitch) {
        if (this.newTeleport == null) {
            throw new IllegalStateException("le serveur n'a pas les paquets de déplacement");
        }
        try {
            Object position = this.newPositionMoveRotation.invoke(this.newVec3.invoke(x, y, z), this.noMotion, yaw, pitch);
            return this.newTeleport.invoke(id, position, Set.of(), false);
        } catch (Throwable e) {
            throw echec(e);
        }
    }

    /**
     * Apparition d'une entité construite mais jamais ajoutée au monde, sous le numéro et l'UUID donnés : l'ajout, puis ses
     * données quand elle en a d'autres que celles par défaut. Pas groupés : {@link #groupe} les met ensemble.
     */
    List<Object> apparition(Entity entite, int id, UUID uuid, double x, double y, double z, float yaw, float pitch) {
        try {
            Object handle = this.entityHandle.invoke(entite);
            List<?> valeurs = (List<?>) this.nonDefaultValues.invoke(this.entityData.invoke(handle));
            Object ajout = this.newAddEntity.invoke(id, uuid, x, y, z, pitch, yaw, this.entityType.invoke(handle), 0,
                    this.noMotion, 0.0);
            if (valeurs == null || valeurs.isEmpty()) {
                return List.of(ajout);
            }
            return List.of(ajout, this.newSetData.invoke(id, valeurs));
        } catch (Throwable e) {
            throw echec(e);
        }
    }

    /** Un seul paquet groupé de ces paquets, que le client applique d'un coup (jamais un groupe dans un groupe). */
    Object groupe(List<?> paquets) {
        try {
            return this.newBundle.invoke(new ArrayList<Object>(paquets));
        } catch (Throwable e) {
            throw echec(e);
        }
    }

    /**
     * Toutes les données de l'entité construite autres que celles par défaut, et celles qui viennent de changer même si elles
     * sont revenues à leur valeur par défaut (un décalage remis à 0, le délai d'interpolation qui relance le glissement),
     * pour l'entité montrée sous ce numéro ; les changements sont marqués comme envoyés. Un joueur qui n'a rien reçu depuis
     * l'apparition et un joueur qui a tout reçu finissent sur le même état.
     */
    Object donnees(Entity entite, int id) {
        try {
            Object donnees = this.entityData.invoke(this.entityHandle.invoke(entite));
            List<?> changees = (List<?>) this.packDirty.invoke(donnees);
            List<?> valeurs = (List<?>) this.nonDefaultValues.invoke(donnees);
            List<Object> toutes = new ArrayList<>(valeurs == null ? List.of() : valeurs);
            if (changees != null && !changees.isEmpty()) {
                Set<Integer> presentes = new HashSet<>();
                for (Object valeur : toutes) {
                    presentes.add((Integer) this.valeurId.invoke(valeur));
                }
                for (Object changee : changees) {
                    if (presentes.add((Integer) this.valeurId.invoke(changee))) {
                        toutes.add(changee);
                    }
                }
            }
            return this.newSetData.invoke(id, toutes);
        } catch (Throwable e) {
            throw echec(e);
        }
    }

    /**
     * Seulement les données changées depuis le dernier appel (ou depuis la construction de l'entité), pour l'entité montrée
     * sous ce numéro ; null quand rien n'a changé. L'appel les marque comme envoyées.
     */
    Object changements(Entity entite, int id) {
        try {
            List<?> valeurs = (List<?>) this.packDirty.invoke(this.entityData.invoke(this.entityHandle.invoke(entite)));
            return valeurs == null || valeurs.isEmpty() ? null : this.newSetData.invoke(id, valeurs);
        } catch (Throwable e) {
            throw echec(e);
        }
    }

    /** Le retrait de ces entités, en un paquet. */
    Object retrait(int... ids) {
        try {
            return this.newRemove.invoke(ids.clone());
        } catch (Throwable e) {
            throw echec(e);
        }
    }

    /** Envoie un paquet au joueur ; sans danger depuis n'importe quel fil, sans effet s'il n'est plus connecté. */
    void envoyer(Player joueur, Object paquet) {
        try {
            Object connexion = this.connection.invoke(this.playerHandle.invoke(joueur));
            if (connexion != null) {
                this.send.invoke(connexion, paquet);
            }
        } catch (Throwable e) {
            throw echec(e);
        }
    }

    private static RuntimeException echec(Throwable e) {
        if (e instanceof RuntimeException runtime) {
            return runtime;
        }
        if (e instanceof Error error) {
            throw error;
        }
        return new IllegalStateException(e);
    }
}
