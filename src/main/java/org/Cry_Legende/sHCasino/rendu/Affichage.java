package org.Cry_Legende.sHCasino.rendu;

import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import io.papermc.paper.event.packet.PlayerChunkUnloadEvent;
import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.bdc.PontBdc;
import org.Cry_Legende.sHCasino.jeux.sous.Symbole;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.CleChunk;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.machines.Registre;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

/**
 * Ce que les joueurs voient d'une machine à sous en plus de son modèle BDC : ses trois symboles, posés dans ses fenêtres.
 * Chaque machine a sa {@link Vue} : des affichages construits mais jamais ajoutés au monde, dont les numéros et les UUID
 * restent les mêmes toute la vie de la machine, envoyés par paquets à chaque joueur qui reçoit son chunk et retirés quand il
 * l'oublie, quand la machine part et quand le plugin s'arrête. Une machine immobile n'envoie rien.
 *
 * <p>Tout se construit sur le fil du serveur. Les écouteurs des chunks peuvent tourner sur le fil d'une région : ils ne
 * lisent que {@link SHCasino#pret()}, le registre et les vues, envoient des paquets déjà prêts et passent la main au fil
 * du serveur pour le reste. Sans les paquets du serveur, rien ne se dessine et les parties se jouent quand même.
 */
public final class Affichage implements Listener {

    /** Les trois rouleaux, de gauche à droite. */
    private static final int ROULEAUX = 3;

    /**
     * Ce qui est montré d'une machine. Les numéros et UUID : trois rouleaux, puis l'étiquette (pas encore dessinée, gardée
     * pour que le retrait nomme toujours les quatre). Les affichages de travail et les symboles montrés ne se touchent que
     * sur le fil du serveur ; l'apparition est un paquet prêt, remplacé d'un bloc quand ce qu'il montre change.
     */
    private static final class Vue {
        final CleBloc bloc;
        final int[] ids;
        final UUID[] uuids;
        /** Le lacet de la machine, lu une fois chez BDC. */
        final double lacet;
        final PoseRouleau[] poses;
        final ItemDisplay[] rouleaux;
        /** Les symboles que montrent les fenêtres, de gauche à droite ; en mémoire seulement. */
        final Symbole[] montres;
        volatile Object apparition;
        final Object retrait;

        Vue(CleBloc bloc, int[] ids, UUID[] uuids, double lacet, PoseRouleau[] poses, ItemDisplay[] rouleaux, Symbole[] montres,
            Object apparition, Object retrait) {
            this.bloc = bloc;
            this.ids = ids;
            this.uuids = uuids;
            this.lacet = lacet;
            this.poses = poses;
            this.rouleaux = rouleaux;
            this.montres = montres;
            this.apparition = apparition;
            this.retrait = retrait;
        }
    }

    private final SHCasino plugin;
    private final Spectateurs spectateurs;
    /** Null quand le serveur n'a pas les paquets attendus : rien ne se dessine. */
    private final Paquets paquets;
    private final Map<Long, Vue> vues = new ConcurrentHashMap<>();
    /** L'objet montré pour chaque objet de symbole ; fil du serveur. */
    private final Map<String, ItemStack> objets = new HashMap<>();
    /** Vrai dès l'arrêt : plus rien ne se construit ni ne s'envoie. */
    private volatile boolean arrete;
    private final AtomicBoolean envoiSignale = new AtomicBoolean();
    private final AtomicBoolean constructionSignalee = new AtomicBoolean();

    /** Cherche les paquets du serveur ; s'il en manque, le dit une fois à la console et ne dessine rien. */
    public Affichage(SHCasino plugin, Spectateurs spectateurs) {
        this.plugin = plugin;
        this.spectateurs = spectateurs;
        Paquets trouves = null;
        try {
            trouves = new Paquets();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            plugin.getLogger().warning(plugin.messages().brut("console.rendu-absent", Map.of("detail", e.toString())));
        }
        this.paquets = trouves;
    }

    /** Vrai quand les machines se dessinent ; sur n'importe quel fil. */
    public boolean actif() {
        return this.paquets != null;
    }

    /** Fin du démarrage : chaque machine à sous dont le chunk est chargé a sa vue, envoyée à ceux qui ont ce chunk. */
    public void demarrer() {
        FilPrincipal.verifier("dessin des machines au démarrage");
        Registre registre = this.plugin.registre();
        if (!actif() || this.arrete || registre == null) {
            return;
        }
        for (Machine machine : registre.toutes()) {
            Vue vue = vue(machine);
            if (vue != null) {
                envoyerAuChunk(vue, vue.apparition);
            }
        }
    }

    /** Arrêt du plugin : chaque vue est retirée chez ceux qui ont son chunk puis oubliée ; plus rien ne se fait ensuite. */
    public void arreter() {
        FilPrincipal.verifier("retrait des machines dessinées à l'arrêt");
        this.arrete = true;
        if (!actif()) {
            return;
        }
        for (Vue vue : this.vues.values()) {
            envoyerAuChunk(vue, vue.retrait);
        }
        this.vues.clear();
    }

    /** Une nouvelle machine (posée, ou reprise par qui gère l'île) : sa vue, envoyée à ceux qui ont son chunk. */
    public void afficher(Machine machine) {
        FilPrincipal.verifier("dessin d'une machine");
        if (!actif() || this.arrete) {
            return;
        }
        Vue vue = vue(machine);
        if (vue != null) {
            envoyerAuChunk(vue, vue.apparition);
        }
    }

    /** Une machine s'en va (cassée, île supprimée, bloc disparu) : retirée chez ceux qui ont son chunk, sa vue oubliée. */
    public void retirer(Machine machine) {
        FilPrincipal.verifier("retrait d'une machine dessinée");
        Vue vue = this.vues.remove(machine.id());
        if (vue != null) {
            envoyerAuChunk(vue, vue.retrait);
        }
    }

    /**
     * N'importe quel fil : le joueur reçoit un chunk. Les machines de ce chunk qui ont leur vue la lui envoient tout de
     * suite ; les autres passent par le fil du serveur, qui la construit et la lui envoie s'il a toujours ce chunk.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void chunkRecu(PlayerChunkLoadEvent evenement) {
        if (!this.plugin.pret() || !actif() || this.arrete) {
            return;
        }
        Registre registre = this.plugin.registre();
        if (registre == null) {
            return;
        }
        Collection<Machine> machines = registre.duChunk(new CleChunk(evenement.getWorld().getName(), evenement.getChunk().getX(),
                evenement.getChunk().getZ()));
        if (machines.isEmpty()) {
            return;
        }
        Player joueur = evenement.getPlayer();
        for (Machine machine : machines) {
            Vue vue = this.vues.get(machine.id());
            Object apparition = vue == null ? null : vue.apparition;
            if (apparition != null) {
                envoyer(joueur, apparition);
                if (this.vues.get(machine.id()) != vue) {
                    // la machine est partie pendant l'envoi : son retrait a pu passer avant cette apparition
                    envoyer(joueur, vue.retrait);
                }
            } else if (modeleDessine(machine) != null && this.plugin.pont() != null) {
                UUID id = joueur.getUniqueId();
                auServeur(() -> rattraper(id, machine));
            }
        }
    }

    /** N'importe quel fil : le joueur oublie un chunk, les machines dessinées de ce chunk lui sont retirées. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void chunkOublie(PlayerChunkUnloadEvent evenement) {
        if (!actif() || this.vues.isEmpty()) {
            return;
        }
        Registre registre = this.plugin.pret() ? this.plugin.registre() : null;
        if (registre == null) {
            return;
        }
        for (Machine machine : registre.duChunk(new CleChunk(evenement.getWorld().getName(), evenement.getChunk().getX(),
                evenement.getChunk().getZ()))) {
            Vue vue = this.vues.get(machine.id());
            if (vue != null) {
                envoyer(evenement.getPlayer(), vue.retrait);
            }
        }
    }

    /** Fil du serveur : la vue d'une machine que ce joueur a reçue sans elle, construite et envoyée s'il a toujours son chunk. */
    private void rattraper(UUID id, Machine machine) {
        if (this.arrete || !this.plugin.pret() || machine.retiree()) {
            return;
        }
        Vue vue = vue(machine);
        Player present = this.plugin.getServer().getPlayer(id);
        if (vue != null && present != null && this.spectateurs.duChunk(vue.bloc).contains(present)) {
            envoyer(present, vue.apparition);
        }
    }

    /** Fil du serveur : la vue de cette machine, construite si elle n'en a pas ; null quand elle ne se dessine pas encore. */
    private Vue vue(Machine machine) {
        Vue vue = this.vues.get(machine.id());
        if (vue != null || machine.retiree()) {
            return vue;
        }
        vue = construire(machine);
        if (vue != null) {
            this.vues.put(machine.id(), vue);
        }
        return vue;
    }

    /** Le modèle de cette machine s'il se dessine ici : une machine à sous à trois fenêtres ; null sinon. Sur n'importe quel fil. */
    private Modele modeleDessine(Machine machine) {
        Modele modele = this.plugin.modeles().get(machine.modele());
        return modele != null && Modeles.MACHINE_A_SOUS.equals(modele.jeu()) && modele.rouleaux().size() == ROULEAUX
                ? modele : null;
    }

    /**
     * Fil du serveur : la vue d'une machine à sous dont le monde existe, le chunk est chargé et le lacet est connu de BDC ;
     * null sinon (elle se réessaie à la prochaine réception de son chunk). Ses fenêtres montrent les symboles de repos.
     */
    private Vue construire(Machine machine) {
        Modele modele = modeleDessine(machine);
        PontBdc pont = this.plugin.pont();
        CleBloc bloc = machine.bloc();
        World monde = this.plugin.getServer().getWorld(bloc.monde());
        if (modele == null || pont == null || monde == null || !monde.isChunkLoaded(bloc.x() >> 4, bloc.z() >> 4)) {
            return null;
        }
        try {
            OptionalDouble lacet = pont.lacet(bloc);
            if (lacet.isEmpty()) {
                return null;
            }
            Settings settings = this.plugin.settings();
            Symbole[] montres = this.plugin.reposSous().toArray(new Symbole[0]);
            int[] ids = new int[ROULEAUX + 1];
            UUID[] uuids = new UUID[ROULEAUX + 1];
            PoseRouleau[] poses = new PoseRouleau[ROULEAUX];
            ItemDisplay[] rouleaux = new ItemDisplay[ROULEAUX];
            List<Object> apparition = new ArrayList<>(ROULEAUX * 2);
            for (int i = 0; i < ROULEAUX; i++) {
                PoseRouleau pose = PoseRouleau.de(bloc, modele.rouleaux().get(i), lacet.getAsDouble(),
                        settings.rouleaux().decollement(), settings.rouleaux().remplissage());
                ItemDisplay rouleau = rouleau(monde, pose, objet(montres[i]), settings.distanceSymboles());
                poses[i] = pose;
                rouleaux[i] = rouleau;
                ids[i] = rouleau.getEntityId();
                uuids[i] = rouleau.getUniqueId();
                apparition.addAll(this.paquets.apparition(rouleau, ids[i], uuids[i], pose.x(), pose.y(), pose.z(), pose.yaw(), 0f));
                // l'apparition porte tout : les changements suivants ne seront que ceux d'une partie
                this.paquets.changements(rouleau, ids[i]);
            }
            TextDisplay etiquette = monde.createEntity(PontBdc.lieu(monde, bloc), TextDisplay.class);
            ids[ROULEAUX] = etiquette.getEntityId();
            uuids[ROULEAUX] = etiquette.getUniqueId();
            return new Vue(bloc, ids, uuids, lacet.getAsDouble(), poses, rouleaux, montres, this.paquets.groupe(apparition),
                    this.paquets.retrait(ids));
        } catch (RuntimeException e) {
            if (this.constructionSignalee.compareAndSet(false, true)) {
                this.plugin.getLogger().log(Level.WARNING, "symboles de la machine " + machine.id() + " pas construits", e);
            }
            return null;
        }
    }

    /** Un rouleau : l'objet du symbole à plat, de face, éclairé comme un écran, visible jusqu'à la distance des symboles. */
    private static ItemDisplay rouleau(World monde, PoseRouleau pose, ItemStack objet, int distance) {
        ItemDisplay rouleau = monde.createEntity(new Location(monde, pose.x(), pose.y(), pose.z(), pose.yaw(), 0f),
                ItemDisplay.class);
        rouleau.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        rouleau.setItemStack(objet);
        float e = pose.echelle();
        rouleau.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(e, e, e), new Quaternionf()));
        rouleau.setBrightness(new Display.Brightness(15, 15));
        rouleau.setViewRange(distance / 64f);
        rouleau.setInterpolationDuration(0);
        rouleau.setInterpolationDelay(0);
        rouleau.setTeleportDuration(0);
        return rouleau;
    }

    /**
     * Fil du serveur : l'objet que montre ce symbole, gardé par objet. Un objet que le serveur ne connaît pas devient une
     * barrière, dit une fois à la console.
     */
    private ItemStack objet(Symbole symbole) {
        ItemStack objet = this.objets.get(symbole.objet());
        if (objet == null) {
            try {
                objet = this.plugin.getServer().getItemFactory().createItemStack(symbole.objet());
            } catch (IllegalArgumentException e) {
                objet = new ItemStack(Material.BARRIER);
                this.plugin.getLogger().warning(this.plugin.messages().brut("console.symbole-inconnu",
                        Map.of("symbole", symbole.id(), "objet", symbole.objet())));
            }
            this.objets.put(symbole.objet(), objet);
        }
        return objet;
    }

    private void envoyerAuChunk(Vue vue, Object paquet) {
        for (Player joueur : this.spectateurs.duChunk(vue.bloc)) {
            envoyer(joueur, paquet);
        }
    }

    /** Envoie un paquet prêt ; une panne est dite une fois à la console et ne remonte jamais jusqu'au jeu. Sur n'importe quel fil. */
    private void envoyer(Player joueur, Object paquet) {
        if (paquet == null || this.paquets == null) {
            return;
        }
        try {
            this.paquets.envoyer(joueur, paquet);
        } catch (RuntimeException e) {
            if (this.envoiSignale.compareAndSet(false, true)) {
                this.plugin.getLogger().log(Level.WARNING, "symboles des machines pas envoyés à " + joueur.getName(), e);
            }
        }
    }

    /** Passe la main au fil du serveur ; rien quand le plugin s'arrête. */
    private void auServeur(Runnable action) {
        try {
            this.plugin.surLeFilDuServeur(action);
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête : plus rien à dessiner
        }
    }
}
