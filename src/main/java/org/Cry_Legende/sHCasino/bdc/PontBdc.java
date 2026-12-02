package org.Cry_Legende.sHCasino.bdc;

import me.general_breddok.blockdisplaycreator.BlockDisplayCreator;
import me.general_breddok.blockdisplaycreator.custom.block.CustomBlock;
import me.general_breddok.blockdisplaycreator.custom.block.CustomBlockRotation;
import me.general_breddok.blockdisplaycreator.custom.block.CustomBlockService;
import me.general_breddok.blockdisplaycreator.event.custom.block.CustomBlockBreakEvent;
import me.general_breddok.blockdisplaycreator.event.custom.block.CustomBlockInteractEvent;
import me.general_breddok.blockdisplaycreator.event.custom.block.CustomBlockPlaceEvent;
import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.donnees.Identifiants;
import org.Cry_Legende.sHCasino.ile.AccesIle;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.CleChunk;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.machines.Registre;
import org.Cry_Legende.sHCasino.machines.Reperes;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.IllegalPluginAccessException;

import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.UUID;

/**
 * Le pont avec BlockDisplayCreator : un modèle du casino posé sur le dessus d'un bloc d'une île devient une machine, cassé
 * il n'en est plus une, cliqué il passe par l'aiguillage. Enregistré seulement quand BlockDisplayCreator est là.
 *
 * <p>Les évènements de BDC arrivent sur les fils des régions : leurs écouteurs ne décident que d'après l'évènement, le
 * registre et {@link Machine#occupee()}, annulent s'il le faut, puis passent la main au fil du serveur. Tout le reste
 * (registre, base, textes sous le viseur, menus) se fait là.
 */
public final class PontBdc implements Listener {

    /**
     * Un clic droit sur un modèle du casino, tel qu'il part vers le fil du serveur : le nom du modèle cliqué et la face
     * contre laquelle il est posé (null si BDC ne la donne pas) disent ce qu'il pourrait devenir s'il n'est pas encore une
     * machine.
     */
    public record Clic(UUID joueur, CleBloc bloc, String modele, BlockFace face, String interaction, boolean accroupi) {
    }

    private final SHCasino plugin;

    public PontBdc(SHCasino plugin) {
        this.plugin = plugin;
    }

    /** BDC lance l'évènement pour chaque main : seule la main principale compte, l'autre est seulement annulée. */
    static boolean mainRetenue(EquipmentSlot main) {
        return main == EquipmentSlot.HAND;
    }

    private boolean casino(CustomBlock bloc) {
        return this.plugin.modeles().containsKey(bloc.getName());
    }

    /**
     * Fil d'une région : tout clic sur un modèle du casino est annulé (BDC ne joue alors ni ses commandes ni son
     * animation) ; le clic de la main principale part vers l'aiguillage, sur le fil du serveur.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void clic(CustomBlockInteractEvent e) {
        if (!casino(e.getCustomBlock())) {
            return;
        }
        e.setCancelled(true);
        if (!mainRetenue(e.getHand())) {
            return;
        }
        Player joueur = e.getPlayer();
        CustomBlockRotation rotation = e.getCustomBlock().getRotation();
        Clic clic = new Clic(joueur.getUniqueId(), CleBloc.de(e.getCustomBlock().getLocation()), e.getCustomBlock().getName(),
                rotation == null ? null : rotation.getAttachedFace(), e.getConfiguredInteraction().getIdentifier(),
                joueur.isSneaking());
        auServeur(() -> this.plugin.aiguillage().clic(clic));
    }

    /**
     * Avant que le casino soit prêt, une machine ne peut pas être enregistrée : la pose est refusée (BDC garde l'objet) et
     * le joueur le lit sous son viseur.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void poseAvantLeDemarrage(CustomBlockPlaceEvent e) {
        if (this.plugin.pret() || !casino(e.getCustomBlock())) {
            return;
        }
        e.setCancelled(true);
        // un démarrage ordinaire dure quelques secondes ; sans base ou fermé, l'attente peut durer, le joueur le lit
        avertir(e.getPlayer(), clePoseImpossible(this.plugin.attente()));
    }

    /** Le texte d'une pose refusée parce que le casino n'est pas prêt, selon ce qu'il attend. */
    static String clePoseImpossible(SHCasino.Attente attente) {
        return switch (attente) {
            case DEMARRAGE -> "sous-titres.pose-impossible";
            case BASE_INJOIGNABLE -> "sous-titres.pose-impossible-sans-base";
            case FERME -> "sous-titres.pose-impossible-ferme";
        };
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void pose(CustomBlockPlaceEvent e) {
        CustomBlock b = e.getCustomBlock();
        if (!casino(b)) {
            return;
        }
        CustomBlockRotation rotation = b.getRotation();
        String modele = b.getName();
        CleBloc bloc = CleBloc.de(b.getLocation());
        BlockFace face = rotation == null ? null : rotation.getAttachedFace();
        Player poseur = e.getPlayer();
        UUID poseurId = poseur == null ? null : poseur.getUniqueId();
        auServeur(() -> {
            Optional<Machine> posee = enregistrer(modele, bloc, face);
            // la première machine qu'un joueur pose lui ouvre l'explication du casino
            if (posee.isPresent() && poseurId != null && this.plugin.accueil() != null) {
                Player present = this.plugin.getServer().getPlayer(poseurId);
                if (present != null) {
                    this.plugin.accueil().apresPose(present, posee.get());
                }
            }
        });
    }

    /**
     * Fil du serveur : le modèle du casino posé là devient une machine (fermée, mise et profil par défaut) s'il est posé au
     * sol sur une île et que son bloc BDC est toujours là ; au mur, au plafond ou hors d'une île, il reste une décoration.
     * Sert à la pose, et au clic de qui gère l'île sur un modèle posé sans que le casino l'ait enregistré (posé pendant
     * son absence, ou sa ligne perdue). Rend la machine créée, vide sinon.
     */
    public Optional<Machine> enregistrer(String nomModele, CleBloc bloc, BlockFace face) {
        FilPrincipal.verifier("enregistrement d'une machine");
        if (!this.plugin.pret() || !Reperes.auSol(face)) {
            return Optional.empty();
        }
        World monde = this.plugin.getServer().getWorld(bloc.monde());
        Modele modele = this.plugin.modeles().get(nomModele);
        if (monde == null || modele == null) {
            return Optional.empty();
        }
        Location lieu = lieu(monde, bloc);
        if (!blocPresent(lieu)) {
            return Optional.empty();
        }
        Optional<AccesIle.Ile> ile = this.plugin.acces().ileA(lieu);
        if (ile.isEmpty()) {
            return Optional.empty();
        }
        // la ligne d'un bloc disparu pendant l'absence du plugin, que son chunk n'a pas encore fait partir
        this.plugin.registre().a(bloc).ifPresent(this.plugin::retirerMachine);
        Machine m = new Machine(Identifiants.prochain(), bloc, nomModele, ile.get().id(), false,
                this.plugin.settings().miseParDefaut(), Modeles.profilParDefaut(modele.jeu(), this.plugin.settings()), null,
                Machine.RecordGain.AUCUN, System.currentTimeMillis(), modele.jeu());
        if (!this.plugin.registre().ajouter(m)) {
            return Optional.empty();
        }
        this.plugin.affichage().afficher(m);
        this.plugin.renduRoulette().afficher(m);
        this.plugin.renduPileOuFace().afficher(m);
        this.plugin.renduCascade().afficher(m);
        if (!this.plugin.ecrivain().ajouter(m.instantane(this.plugin.serveur()))) {
            this.plugin.getLogger().warning("machine " + m.id() + " posée en " + bloc.monde() + " " + bloc.x() + " " + bloc.y() + " "
                    + bloc.z() + " sans être écrite en base, l'écriture est arrêtée : elle redevient une décoration au"
                    + " prochain démarrage, son propriétaire la reprend d'un clic");
        }
        return Optional.of(m);
    }

    /**
     * Fil d'une région : une machine qui tourne ne se casse pas, ni d'un coup, ni par une commande, ni remplacée par une
     * autre décoration ; décidé d'après le registre et {@link Machine#occupee()} seulement, pas d'après modeles.yml (une
     * machine dont l'équipe a retiré le modèle est encore une machine).
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void cassePendantUnePartie(CustomBlockBreakEvent e) {
        Optional<Machine> m = machineA(e.getCustomBlock());
        if (m.isPresent() && m.get().occupee()) {
            e.setCancelled(true);
            avertir(e.getPlayer(), "sous-titres.casse-en-cours");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void casse(CustomBlockBreakEvent e) {
        if (machineA(e.getCustomBlock()).isEmpty()) {
            return;
        }
        CleBloc bloc = CleBloc.de(e.getCustomBlock().getLocation());
        auServeur(() -> {
            if (this.plugin.pret()) {
                this.plugin.registre().a(bloc).ifPresent(this.plugin::retirerMachine);
            }
        });
    }

    /** La machine enregistrée au bloc de cette décoration ; vide quand le casino n'est pas prêt. Sur n'importe quel fil. */
    private Optional<Machine> machineA(CustomBlock bloc) {
        Registre registre = this.plugin.pret() ? this.plugin.registre() : null;
        return registre == null ? Optional.empty() : registre.a(CleBloc.de(bloc.getLocation()));
    }

    /** Un bloc cassé pendant que SHCasino n'était pas là : sa machine part un tick après le retour de son chunk. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void chunk(ChunkLoadEvent e) {
        if (!this.plugin.pret()) {
            return;
        }
        Registre registre = this.plugin.registre();
        CleChunk cle = new CleChunk(e.getWorld().getName(), e.getChunk().getX(), e.getChunk().getZ());
        if (registre == null || registre.duChunk(cle).isEmpty()) {
            return;
        }
        try {
            this.plugin.getServer().getScheduler().runTask(this.plugin, () -> verifier(cle));
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête : la vérification se fera au prochain chargement du chunk
        }
    }

    /**
     * Fil du serveur : chaque machine de ce chunk dont le bloc BDC n'existe plus quitte le registre et la base, avec une
     * ligne à la console. Rien ne se vérifie si le chunk n'est pas chargé ou si BlockDisplayCreator n'est pas allumé.
     */
    public void verifier(CleChunk cle) {
        FilPrincipal.verifier("vérification des machines d'un chunk");
        if (!this.plugin.pret()) {
            return;
        }
        World monde = this.plugin.getServer().getWorld(cle.monde());
        CustomBlockService service = service();
        if (monde == null || service == null || !monde.isChunkLoaded(cle.x(), cle.z())) {
            return;
        }
        for (Machine m : this.plugin.registre().duChunk(cle)) {
            // deux preuves avant d'effacer : le bloc BDC n'est plus là, et le rendu de BDC ne le dessine plus
            if (m.retiree() || service.isCustomBlockOnLocation(lieu(monde, m.bloc())) || Animation.dessinee(m.bloc())) {
                continue;
            }
            this.plugin.getLogger().info(this.plugin.messages().brut("console.machine-retiree", Map.of("id", String.valueOf(m.id()),
                    "modele", m.modele(), "monde", m.bloc().monde(), "x", String.valueOf(m.bloc().x()),
                    "y", String.valueOf(m.bloc().y()), "z", String.valueOf(m.bloc().z()))));
            this.plugin.retirerMachine(m);
        }
    }

    /** Au démarrage : les chunks déjà chargés n'auront pas de ChunkLoadEvent. Fil du serveur. */
    public void verifierChunksCharges() {
        if (!this.plugin.pret()) {
            return;
        }
        Set<CleChunk> chunks = new HashSet<>();
        for (Machine m : this.plugin.registre().toutes()) {
            chunks.add(m.bloc().chunk());
        }
        chunks.forEach(this::verifier);
    }

    /**
     * Fil du serveur : le lacet que BDC donne au modèle posé sur ce bloc (sa direction ramenée au plus proche de ses côtés,
     * comme BDC le dessine). Vide quand BDC n'est pas allumé, que le chunk n'est pas chargé (il ne se charge jamais ici),
     * qu'aucun modèle n'est posé là ou qu'il n'a pas de rotation.
     */
    public OptionalDouble lacet(CleBloc bloc) {
        FilPrincipal.verifier("lecture du lacet d'une machine");
        World monde = this.plugin.getServer().getWorld(bloc.monde());
        CustomBlockService service = service();
        if (monde == null || service == null || !monde.isChunkLoaded(bloc.x() >> 4, bloc.z() >> 4)) {
            return OptionalDouble.empty();
        }
        CustomBlock modele = service.getCustomBlock(lieu(monde, bloc));
        CustomBlockRotation rotation = modele == null ? null : modele.getRotation();
        if (rotation == null) {
            return OptionalDouble.empty();
        }
        // un modèle sans côtés se lit comme BDC le lit (au moins un côté)
        return OptionalDouble.of(Reperes.yaw((short) Math.max(1, modele.getSidesCount()), rotation.getDirection()));
    }

    /**
     * Fil du serveur : le bloc BDC posé là existe encore (il a pu être cassé entre sa pose et ce tick). Faux quand son
     * chunk n'est plus chargé : le lire le chargerait d'un coup, sur le fil du serveur.
     */
    private boolean blocPresent(Location lieu) {
        CustomBlockService service = service();
        return service != null && lieu.getWorld().isChunkLoaded(lieu.getBlockX() >> 4, lieu.getBlockZ() >> 4)
                && service.isCustomBlockOnLocation(lieu);
    }

    /** Le service des blocs de BDC ; null quand BDC n'est pas allumé (rien ne se décide alors sur l'absence d'un bloc). */
    private static CustomBlockService service() {
        BlockDisplayCreator bdc = BlockDisplayCreator.getInstance();
        return bdc == null || !bdc.isEnabled() ? null : bdc.getCustomBlockService();
    }

    /** Le lieu d'un bloc tel que BDC l'attend : centre du bloc en x et z, bas du bloc en y. */
    public static Location lieu(World monde, CleBloc bloc) {
        return new Location(monde, bloc.x() + 0.5, bloc.y(), bloc.z() + 0.5);
    }

    /**
     * Le texte sous le viseur, montré depuis le fil du serveur (le joueur peut être parti entre-temps) comme les autres
     * refus : noté dans ce que le joueur a lu, avec le son « refus », pas plus souvent que l'intervalle des refus.
     */
    private void avertir(Player joueur, String cle) {
        if (joueur == null) {
            return;
        }
        UUID id = joueur.getUniqueId();
        auServeur(() -> {
            Player present = this.plugin.getServer().getPlayer(id);
            if (present != null) {
                this.plugin.retours().avertir(present, cle, Map.of());
            }
        });
    }

    /** Passe la main au fil du serveur ; rien quand le plugin s'arrête (plus rien à enregistrer ni à montrer). */
    private void auServeur(Runnable action) {
        try {
            this.plugin.surLeFilDuServeur(action);
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête
        }
    }
}
