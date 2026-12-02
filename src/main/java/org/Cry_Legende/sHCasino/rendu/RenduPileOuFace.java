package org.Cry_Legende.sHCasino.rendu;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import io.papermc.paper.event.packet.PlayerChunkUnloadEvent;
import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.bdc.PontBdc;
import org.Cry_Legende.sHCasino.duel.Duel;
import org.Cry_Legende.sHCasino.duel.Duels;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.CleChunk;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.machines.Registre;
import org.bukkit.Bukkit;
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
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.scheduler.BukkitTask;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

/**
 * La pièce et l'étiquette des tables de Pile ou Face, dessinées par paquets : rien n'existe dans le monde, seuls les joueurs
 * qui ont le chunk de la table reçoivent ses affichages, et ils les reçoivent de nouveau quand ils reprennent le chunk. Une
 * table immobile n'envoie rien.
 *
 * <p>La pièce est une tête peinte posée à plat sur le plateau à ressort, un affichage dont la transformation glisse d'une image
 * à la suivante ({@link Piece}) : le client interpole, le serveur n'envoie qu'une image tous les {@code vol.pas-ticks}. Pendant
 * qu'elle vole, ses images ne partent qu'aux joueurs proches ({@code rendu.distance}) ; sa dernière image part à tous ceux qui
 * ont le chunk. Pendant qu'un duel ouvert attend un adversaire, la pièce monte et flotte en tournant lentement
 * ({@link Piece#imageAttente}) : sa montée et son retour partent à tous ceux qui ont le chunk, ses tours aux joueurs proches ;
 * au lancer, le vol part de là où elle flotte. Un seul minuteur, qui n'existe que pendant qu'au moins une pièce vole ou flotte.
 *
 * <p>Rien ne dit le côté tiré avant l'atterrissage : l'étiquette dit « La pièce tourne » pendant le vol. Tout se construit sur
 * le fil du serveur, qui seul lit les duels ; les écouteurs des chunks ne lisent que {@link SHCasino#pret()}, le registre, les
 * vues et des paquets déjà prêts. Sans les paquets du serveur, rien ne se dessine et les duels se jouent quand même.
 */
public final class RenduPileOuFace implements Listener {

    private static final int PIECE = 0;
    private static final int ETIQUETTE = 1;

    /**
     * Ce qui est montré d'une table. Les numéros et UUID : la pièce et l'étiquette (le retrait nomme toujours les deux). Les
     * affichages de travail et l'état montré ne se touchent que sur le fil du serveur ; l'apparition est un paquet prêt,
     * remplacé d'un bloc quand ce qu'il montre change.
     */
    private static final class VueDuel {
        final CleBloc bloc;
        final int[] ids;
        final UUID[] uuids;
        /** Le lacet de la table, lu une fois chez BDC. */
        final double lacet;
        final Modele.PieceDessinee dessin;
        /** La hauteur de l'étiquette au-dessus du sol de la table, en blocs (modeles.yml). */
        final double hauteurEtiquette;
        final ItemDisplay piece;
        final TextDisplay etiquette;
        /** Le côté que montre la pièce posée : le dessus du modèle à la construction, puis le dernier tiré (mémoire). */
        Duel.Cote montre;
        /** La pièce est en l'air au-dessus de sa pose : elle flotte en attendant un adversaire, ou le vol n'est pas fini. */
        boolean enHauteur;
        /** Ce que dit l'étiquette ; null tant qu'il n'a jamais été lu. */
        Etiquette.EtatDuel etat;
        boolean etiquetteMontree;
        volatile Object apparition;
        final Object retrait;
        final Object retraitEtiquette;

        VueDuel(CleBloc bloc, int[] ids, UUID[] uuids, double lacet, Modele.PieceDessinee dessin, double hauteurEtiquette,
                ItemDisplay piece, TextDisplay etiquette, Duel.Cote montre, Object retrait, Object retraitEtiquette) {
            this.bloc = bloc;
            this.ids = ids;
            this.uuids = uuids;
            this.lacet = lacet;
            this.dessin = dessin;
            this.hauteurEtiquette = hauteurEtiquette;
            this.piece = piece;
            this.etiquette = etiquette;
            this.montre = montre;
            this.retrait = retrait;
            this.retraitEtiquette = retraitEtiquette;
        }
    }

    /** Une pièce qui vole : ses images, le côté où elle se pose, le tick de départ du minuteur. */
    private static final class Vol {
        final long table;
        final VueDuel vue;
        final List<Piece.Image> images;
        final Duel.Cote sortie;
        final long debut;
        int prochaine;

        Vol(long table, VueDuel vue, List<Piece.Image> images, Duel.Cote sortie, long debut) {
            this.table = table;
            this.vue = vue;
            this.images = images;
            this.sortie = sortie;
            this.debut = debut;
        }
    }

    /**
     * Une pièce qui flotte en attendant un adversaire : le côté de celui qui défie, le tick de départ du minuteur et l'image
     * suivante due (la montée, image 0, est déjà partie).
     */
    private static final class Flottement {
        final long table;
        final VueDuel vue;
        final Duel.Cote cote;
        final long debut;
        int prochaine = 1;

        Flottement(long table, VueDuel vue, Duel.Cote cote, long debut) {
            this.table = table;
            this.vue = vue;
            this.cote = cote;
            this.debut = debut;
        }
    }

    private final SHCasino plugin;
    private final Spectateurs spectateurs;
    /** Null quand le serveur n'a pas les paquets attendus : rien ne se dessine. */
    private final Paquets paquets;
    private final Map<Long, VueDuel> vues = new ConcurrentHashMap<>();
    /** Les pièces qui volent, par table ; fil du serveur. */
    private final Map<Long, Vol> vols = new LinkedHashMap<>();
    /** Les pièces qui flottent en attendant un adversaire, par table ; fil du serveur. */
    private final Map<Long, Flottement> flottements = new LinkedHashMap<>();
    /** La tête de chaque texture, construite une fois ; fil du serveur. */
    private final Map<String, ItemStack> tetes = new HashMap<>();
    private final EssaisDirection essais = new EssaisDirection();
    /** Les ticks comptés par le minuteur ; un vol compte ses images depuis la valeur qu'il avait à son départ. */
    private long horloge;
    private BukkitTask minuteur;
    private volatile boolean arrete;
    private final AtomicBoolean envoiSignale = new AtomicBoolean();
    private final AtomicBoolean constructionSignalee = new AtomicBoolean();
    private boolean dessinSignale;
    private boolean volSignale;

    /** Takes affichage.paquets(); inactive when null. */
    public RenduPileOuFace(SHCasino plugin, Spectateurs spectateurs, Affichage affichage) {
        this.plugin = plugin;
        this.spectateurs = spectateurs;
        this.paquets = affichage.paquets();
    }

    /** Vrai quand les tables se dessinent ; sur n'importe quel fil. */
    public boolean actif() {
        return this.paquets != null;
    }

    /** End of appliquer: each duel table with a loaded chunk gets its view, sent to duChunk. */
    public void demarrer() {
        FilPrincipal.verifier("dessin des tables de Pile ou Face au démarrage");
        Registre registre = this.plugin.registre();
        if (!actif() || this.arrete || registre == null) {
            return;
        }
        for (Machine table : registre.toutes()) {
            if (modeleDessine(table) == null) {
                continue;
            }
            VueDuel vue = vue(table, false);
            if (vue != null) {
                envoyerAuChunk(vue, vue.apparition);
            }
        }
    }

    /** onDisable: coin ticker cancelled, removal to duChunk, views forgotten. */
    public void arreter() {
        FilPrincipal.verifier("retrait des tables de Pile ou Face dessinées à l'arrêt");
        this.arrete = true;
        this.vols.clear();
        this.flottements.clear();
        dormirSiRienNAnime();
        if (!actif()) {
            return;
        }
        for (VueDuel vue : this.vues.values()) {
            envoyerAuChunk(vue, vue.retrait);
        }
        this.vues.clear();
    }

    /** A new table (PontBdc.enregistrer). */
    public void afficher(Machine table) {
        FilPrincipal.verifier("dessin d'une table de Pile ou Face");
        if (!actif() || this.arrete || modeleDessine(table) == null) {
            return;
        }
        VueDuel vue = vue(table, false);
        if (vue != null) {
            envoyerAuChunk(vue, vue.apparition);
        }
    }

    /** avantRetrait: its coin stops, removal to duChunk. */
    public void retirer(Machine table) {
        FilPrincipal.verifier("retrait d'une table de Pile ou Face dessinée");
        this.vols.remove(table.id());
        this.flottements.remove(table.id());
        dormirSiRienNAnime();
        this.essais.oublier(table.id());
        VueDuel vue = this.vues.remove(table.id());
        if (vue != null) {
            envoyerAuChunk(vue, vue.retrait);
        }
    }

    /**
     * Label state re-read; nothing when equal. Fermée, son étiquette part de chez ceux qui ont le chunk ; ouverte, elle leur
     * arrive, ou ses données changent. La pièce, elle, reste posée sur sa table fermée.
     */
    public void tableChangee(Machine table) {
        FilPrincipal.verifier("étiquette d'une table de Pile ou Face");
        if (!actif() || this.arrete) {
            return;
        }
        VueDuel vue = this.vues.get(table.id());
        if (vue == null || table.retiree()) {
            return;
        }
        try {
            Etiquette.EtatDuel etat = Etiquette.etatDuel(this.plugin, table, duel(table));
            if (etat.equals(vue.etat)) {
                return;
            }
            Object paquet = null;
            if (etat.ouverte()) {
                vue.etiquette.text(Etiquette.texteDuel(this.plugin.messages(), etat));
                boolean montree = vue.etiquetteMontree;
                paquet = montree ? this.paquets.donnees(vue.etiquette, vue.ids[ETIQUETTE])
                        : this.paquets.groupe(apparitionEtiquette(vue));
                vue.etiquetteMontree = true;
                vue.apparition = apparition(vue);
                if (!montree) {
                    // l'apparition porte tout : les changements suivants ne seront que ceux d'un duel
                    this.paquets.changements(vue.etiquette, vue.ids[ETIQUETTE]);
                }
            } else if (vue.etiquetteMontree) {
                paquet = vue.retraitEtiquette;
                vue.etiquetteMontree = false;
                vue.apparition = apparition(vue);
            }
            // gardé seulement une fois les paquets faits : une panne en route se réessaie au changement suivant
            vue.etat = etat;
            if (paquet != null) {
                envoyerAuChunk(vue, paquet);
            }
        } catch (RuntimeException e) {
            signalerDessin("étiquette de la table " + table.id(), e);
        }
    }

    /**
     * Countdown: label data to proches(distanceEtiquette) only. Les joueurs plus loin reçoivent l'étiquette entière au
     * changement de phase ; l'apparition est refaite, celui qui arrive lit le bon décompte.
     */
    public void seconde(Machine table, Duel duel) {
        FilPrincipal.verifier("décompte d'une table de Pile ou Face");
        if (!actif() || this.arrete) {
            return;
        }
        VueDuel vue = this.vues.get(table.id());
        if (vue == null || !vue.etiquetteMontree) {
            return;
        }
        try {
            Etiquette.EtatDuel etat = Etiquette.etatDuel(this.plugin, table, duel);
            if (!etat.ouverte() || etat.equals(vue.etat)) {
                return;
            }
            vue.etiquette.text(Etiquette.texteDuel(this.plugin.messages(), etat));
            Object donnees = this.paquets.donnees(vue.etiquette, vue.ids[ETIQUETTE]);
            vue.etat = etat;
            vue.apparition = apparition(vue);
            for (Player proche : this.spectateurs.proches(vue.bloc, this.plugin.settings().distanceEtiquette())) {
                envoyer(proche, donnees);
            }
        } catch (RuntimeException e) {
            signalerDessin("décompte de la table " + table.id(), e);
        }
    }

    /**
     * Un duel vient de s'ouvrir : la pièce monte de {@code pile-ou-face.attente.hauteur} et flotte en attendant un adversaire
     * ({@link Piece#imageAttente}), le côté de celui qui défie vers le haut. La montée part chez tous ceux qui ont le chunk (un
     * joueur qui arrive voit la pièce en l'air) ; ensuite chaque image tourne la pièce et ne part qu'aux joueurs proches
     * ({@code rendu.distance}), au tick du minuteur qui l'attend. Une table encore sans vue la construit d'abord, déjà en l'air.
     * Rien quand {@code pile-ou-face.attente.actif} est faux.
     */
    public void attendre(Machine table, Duel duel) {
        FilPrincipal.verifier("pièce d'une table de Pile ou Face qui attend");
        Settings.PieceEnAttente reglages = this.plugin.settings().pileOuFace().attente();
        if (!actif() || this.arrete || !reglages.actif() || duel.phase() != Duel.Phase.OUVERT) {
            return;
        }
        boolean construite = !this.vues.containsKey(table.id());
        VueDuel vue = vue(table, false);
        if (vue == null) {
            return;
        }
        if (construite) {
            // construite pendant l'attente : sa pièce y est déjà en l'air (construire), il ne reste qu'à la montrer
            envoyerAuChunk(vue, vue.apparition);
            return;
        }
        try {
            appliquer(vue, Piece.imageAttente(vue.dessin, reglages, duel.cote(), 0));
            vue.enHauteur = true;
            Object donnees = this.paquets.donnees(vue.piece, vue.ids[PIECE]);
            vue.apparition = apparition(vue);
            envoyerAuChunk(vue, donnees);
            flotter(new Flottement(table.id(), vue, duel.cote(), this.horloge));
        } catch (RuntimeException e) {
            signalerVol("pièce de la table " + table.id() + " pas montée, le duel se joue sans", e);
        }
    }

    /**
     * The coin's frames, from the resting side to the drawn one. Calculées une fois ({@link Piece#chemin}) ; la première part
     * tout de suite si elle est due, les suivantes à chaque tick qui les attend. Une table encore sans vue la construit d'abord
     * et l'envoie à tous ceux qui ont son chunk.
     */
    public void lancer(Machine table, Duel duel, Modele modele) {
        FilPrincipal.verifier("pièce d'une table de Pile ou Face");
        // le duel est accepté : la pièce ne flotte plus, son vol part de la hauteur où elle se trouve
        this.flottements.remove(table.id());
        if (!actif() || this.arrete || modele == null || modele.piece() == null || duel.reglement() == null) {
            return;
        }
        boolean construite = !this.vues.containsKey(table.id());
        VueDuel vue = vue(table, false);
        if (vue == null) {
            return;
        }
        if (construite) {
            envoyerAuChunk(vue, vue.apparition);
        }
        try {
            Duel.Cote sortie = duel.reglement().sortie();
            List<Piece.Image> images = Piece.chemin(vue.dessin, vue.montre, sortie, this.plugin.settings().pileOuFace().vol());
            ajouter(new Vol(table.id(), vue, images, sortie, this.horloge));
        } catch (RuntimeException e) {
            signalerVol("pièce de la table " + table.id() + " pas lancée, le duel se joue sans", e);
        }
    }

    /** Label shows the result (the coin has landed; if its last frame did not leave yet it leaves first). */
    public void atterri(Machine table, Duel duel) {
        FilPrincipal.verifier("résultat d'une table de Pile ou Face");
        if (!actif() || this.arrete) {
            return;
        }
        Vol vol = this.vols.remove(table.id());
        if (vol != null) {
            try {
                finir(vol);
            } catch (RuntimeException e) {
                signalerVol("fin du vol de la table " + table.id(), e);
            }
            dormirSiRienNAnime();
        }
        tableChangee(table);
    }

    /**
     * Label back to rest. La pièce qui flottait (duel expiré, annulé ou fermé) revient sur sa pose en un seul glissement, vers
     * tous ceux qui ont le chunk.
     */
    public void repos(Machine table, Duel duel) {
        FilPrincipal.verifier("retour au repos d'une table de Pile ou Face");
        this.flottements.remove(table.id());
        VueDuel vue = actif() && !this.arrete ? this.vues.get(table.id()) : null;
        if (vue != null && vue.enHauteur) {
            try {
                retourAuRepos(vue);
            } catch (RuntimeException e) {
                signalerVol("pièce de la table " + table.id() + " pas reposée", e);
            }
        }
        dormirSiRienNAnime();
        tableChangee(table);
    }

    // --- chunks ---------------------------------------------------------------------------------------------------------

    /**
     * N'importe quel fil : le joueur reçoit un chunk. Les tables de ce chunk qui ont leur vue la lui envoient tout de suite ;
     * les autres passent par le fil du serveur, qui la construit et la lui envoie s'il a toujours ce chunk.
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
        Collection<Machine> tables = registre.duChunk(new CleChunk(evenement.getWorld().getName(), evenement.getChunk().getX(),
                evenement.getChunk().getZ()));
        if (tables.isEmpty()) {
            return;
        }
        Player joueur = evenement.getPlayer();
        for (Machine table : tables) {
            VueDuel vue = this.vues.get(table.id());
            Object apparition = vue == null ? null : vue.apparition;
            if (apparition != null) {
                envoyer(joueur, apparition);
                if (Affichage.retirerApresEnvoi(this.arrete, vue, this.vues.get(table.id()))) {
                    // la table est partie, ou le plugin s'arrête, pendant l'envoi : son retrait a pu passer avant
                    envoyer(joueur, vue.retrait);
                } else if (vue.apparition != apparition) {
                    // l'étiquette ou la pièce ont changé pendant l'envoi, ce changement a pu passer avant : tout repart
                    envoyer(joueur, vue.retrait);
                    envoyer(joueur, vue.apparition);
                }
            } else if (modeleDessine(table) != null && this.plugin.pont() != null) {
                UUID id = joueur.getUniqueId();
                auServeur(() -> rattraper(id, table));
            }
        }
    }

    /**
     * N'importe quel fil : le joueur oublie un chunk, les tables dessinées de ce chunk lui sont retirées. Pendant l'arrêt, sans
     * registre, les vues de ce chunk se trouvent par leur bloc.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void chunkOublie(PlayerChunkUnloadEvent evenement) {
        if (!actif() || this.vues.isEmpty()) {
            return;
        }
        CleChunk chunk = new CleChunk(evenement.getWorld().getName(), evenement.getChunk().getX(), evenement.getChunk().getZ());
        Registre registre = this.plugin.pret() ? this.plugin.registre() : null;
        if (registre == null) {
            for (VueDuel vue : Affichage.duChunk(this.vues.values(), v -> v.bloc, chunk)) {
                envoyer(evenement.getPlayer(), vue.retrait);
            }
            return;
        }
        for (Machine table : registre.duChunk(chunk)) {
            VueDuel vue = this.vues.get(table.id());
            if (vue != null) {
                envoyer(evenement.getPlayer(), vue.retrait);
            }
        }
    }

    /** Fil du serveur : la vue d'une table que ce joueur a reçue sans elle, construite et envoyée s'il a toujours son chunk. */
    private void rattraper(UUID id, Machine table) {
        if (this.arrete || !this.plugin.pret() || table.retiree()) {
            return;
        }
        boolean construite = !this.vues.containsKey(table.id());
        VueDuel vue = vue(table, true);
        if (vue == null) {
            return;
        }
        for (Player joueur : Affichage.destinataires(construite, this.plugin.getServer().getPlayer(id),
                this.spectateurs.duChunk(vue.bloc))) {
            envoyer(joueur, vue.apparition);
        }
    }

    /** Fil du serveur : BDC ne connaissait pas la direction de cette table quand son chunk est parti ; un essai plus tard. */
    private void essayerPlusTard(Machine table) {
        int delai = this.essais.prochain(table.id());
        if (delai < 0) {
            return;
        }
        try {
            this.plugin.planificateur().apres(delai, () -> essayer(table));
        } catch (RuntimeException arret) {
            // le plugin s'arrête : plus rien à dessiner
            this.essais.arrive(table.id());
        }
    }

    private void essayer(Machine table) {
        this.essais.arrive(table.id());
        if (this.arrete || !actif() || !this.plugin.pret() || table.retiree() || this.vues.containsKey(table.id())) {
            return;
        }
        VueDuel vue = vue(table, true);
        if (vue != null) {
            envoyerAuChunk(vue, vue.apparition);
        }
    }

    // --- vues -----------------------------------------------------------------------------------------------------------

    /** Fil du serveur : la vue de cette table, construite si elle n'en a pas ; null quand elle ne se dessine pas encore. */
    private VueDuel vue(Machine table, boolean reessayer) {
        VueDuel vue = this.vues.get(table.id());
        if (vue != null || table.retiree()) {
            return vue;
        }
        vue = construire(table, reessayer);
        if (vue != null) {
            this.vues.put(table.id(), vue);
            this.essais.oublier(table.id());
            if (vue.enHauteur) {
                // construite pendant l'attente d'un adversaire : la pièce y est en l'air, elle continue de flotter
                Duel ouvert = duel(table);
                if (ouvert != null && ouvert.phase() == Duel.Phase.OUVERT) {
                    flotter(new Flottement(table.id(), vue, ouvert.cote(), this.horloge));
                }
            }
        }
        return vue;
    }

    /** Le modèle de cette table s'il se dessine ici : un Pile ou Face avec sa pièce ; null sinon. Sur n'importe quel fil. */
    private Modele modeleDessine(Machine table) {
        Modele modele = this.plugin.modeles().get(table.modele());
        return modele != null && Modeles.PILE_OU_FACE.equals(modele.jeu()) && modele.piece() != null ? modele : null;
    }

    /**
     * Fil du serveur : la vue d'une table dont le monde existe, le chunk est chargé et le lacet est connu de BDC ; null sinon
     * (elle se réessaie à la prochaine réception de son chunk, et plus tard avec {@code reessayer} quand seul le lacet
     * manque). La pièce repose sur le côté du dessus du modèle ; l'étiquette est lue et montrée si la table est ouverte.
     */
    private VueDuel construire(Machine table, boolean reessayer) {
        Modele modele = modeleDessine(table);
        PontBdc pont = this.plugin.pont();
        CleBloc bloc = table.bloc();
        World monde = this.plugin.getServer().getWorld(bloc.monde());
        if (modele == null || pont == null || monde == null || !monde.isChunkLoaded(bloc.x() >> 4, bloc.z() >> 4)) {
            return null;
        }
        try {
            OptionalDouble lu = pont.lacet(bloc);
            if (lu.isEmpty()) {
                if (reessayer) {
                    essayerPlusTard(table);
                }
                return null;
            }
            double lacet = lu.getAsDouble();
            Settings settings = this.plugin.settings();
            Modele.PieceDessinee dessin = modele.piece();
            Duel.Cote montre = Duel.Cote.de(dessin.dessus());
            ItemDisplay piece = nouvellePiece(monde, new Location(monde, bloc.x() + 0.5, bloc.y(), bloc.z() + 0.5), dessin, montre,
                    lacet, settings);
            TextDisplay etiquette = Affichage.nouvelleEtiquette(monde, new Location(monde, bloc.x() + 0.5,
                    bloc.y() + modele.etiquetteHauteur(), bloc.z() + 0.5), settings);
            int[] ids = {piece.getEntityId(), etiquette.getEntityId()};
            UUID[] uuids = {piece.getUniqueId(), etiquette.getUniqueId()};
            VueDuel vue = new VueDuel(bloc, ids, uuids, lacet, dessin, modele.etiquetteHauteur(), piece, etiquette, montre,
                    this.paquets.retrait(ids), this.paquets.retrait(ids[ETIQUETTE]));
            Duel ouvert = duel(table);
            Settings.PieceEnAttente flotte = settings.pileOuFace().attente();
            if (flotte.actif() && ouvert != null && ouvert.phase() == Duel.Phase.OUVERT) {
                // un duel attend déjà un adversaire : la pièce se montre en l'air, côté de celui qui défie vers le haut
                appliquer(vue, Piece.imageAttente(dessin, flotte, ouvert.cote(), 0));
                vue.enHauteur = true;
            }
            // l'apparition porte tout : les changements suivants ne seront que ceux d'un vol
            this.paquets.changements(piece, ids[PIECE]);
            try {
                Etiquette.EtatDuel etat = Etiquette.etatDuel(this.plugin, table, duel(table));
                if (etat.ouverte()) {
                    etiquette.text(Etiquette.texteDuel(this.plugin.messages(), etat));
                }
                vue.etat = etat;
                vue.etiquetteMontree = etat.ouverte();
            } catch (RuntimeException e) {
                // la pièce se montre quand même ; l'étiquette se relit au prochain réglage ou au prochain duel
                signalerDessin("étiquette de la table " + table.id(), e);
            }
            vue.apparition = apparition(vue);
            this.paquets.changements(etiquette, ids[ETIQUETTE]);
            return vue;
        } catch (RuntimeException e) {
            if (this.constructionSignalee.compareAndSet(false, true)) {
                this.plugin.getLogger().log(Level.WARNING, "table de Pile ou Face " + table.id() + " pas construite (signalé une seule fois)", e);
            }
            return null;
        }
    }

    /**
     * La pièce : la tête peinte de {@code piece.texture}, posée à plat comme le modèle la décrit, sans orientation vers le
     * joueur, éclairée comme la table, visible jusqu'à la distance des symboles. Sa transformation seule la fait voler.
     */
    private ItemDisplay nouvellePiece(World monde, Location lieu, Modele.PieceDessinee dessin, Duel.Cote montre, double lacet,
                                      Settings settings) {
        ItemDisplay piece = monde.createEntity(lieu, ItemDisplay.class);
        piece.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
        piece.setItemStack(tete(dessin.texture()));
        piece.setBillboard(Display.Billboard.FIXED);
        piece.setTransformation(Piece.transformation(dessin, 0, Piece.angleRepos(dessin, montre), lacet));
        piece.setViewRange(settings.distanceSymboles() / 64f);
        piece.setInterpolationDuration(0);
        piece.setInterpolationDelay(0);
        return piece;
    }

    /** Fil du serveur : la tête peinte de cette texture, construite une fois. */
    private ItemStack tete(String texture) {
        ItemStack connue = this.tetes.get(texture);
        if (connue == null) {
            connue = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) connue.getItemMeta();
            PlayerProfile profil = Bukkit.createProfile(UUID.nameUUIDFromBytes(texture.getBytes(StandardCharsets.UTF_8)));
            profil.setProperty(new ProfileProperty("textures", texture));
            meta.setPlayerProfile(profil);
            connue.setItemMeta(meta);
            this.tetes.put(texture, connue);
        }
        return connue;
    }

    /** Fil du serveur : un seul paquet groupé qui montre la pièce où elle repose, et l'étiquette quand elle est montrée. */
    private Object apparition(VueDuel vue) {
        List<Object> paquets = new ArrayList<>(4);
        paquets.addAll(this.paquets.apparition(vue.piece, vue.ids[PIECE], vue.uuids[PIECE], vue.bloc.x() + 0.5, vue.bloc.y(),
                vue.bloc.z() + 0.5, 0f, 0f));
        if (vue.etiquetteMontree) {
            paquets.addAll(apparitionEtiquette(vue));
        }
        return this.paquets.groupe(paquets);
    }

    private List<Object> apparitionEtiquette(VueDuel vue) {
        return this.paquets.apparition(vue.etiquette, vue.ids[ETIQUETTE], vue.uuids[ETIQUETTE], vue.bloc.x() + 0.5,
                vue.bloc.y() + vue.hauteurEtiquette, vue.bloc.z() + 0.5, 0f, 0f);
    }

    // --- la pièce qui vole ------------------------------------------------------------------------------------------------

    /**
     * Une pièce se met à voler : sa première image part tout de suite si elle est due, les suivantes à chaque tick ; le
     * minuteur démarre s'il dormait. Un vol encore en route sur la même table est remplacé.
     */
    private void ajouter(Vol vol) {
        this.vols.put(vol.table, vol);
        if (avancer(vol)) {
            dormirSiRienNAnime();
            return;
        }
        demarrerMinuteur();
    }

    /** Une pièce se met à flotter : le minuteur démarre s'il dormait (son image de montée est déjà partie). */
    private void flotter(Flottement flottement) {
        this.flottements.put(flottement.table, flottement);
        demarrerMinuteur();
    }

    /** Le minuteur unique, qui n'existe que pendant qu'au moins une pièce vole ou flotte. */
    private void demarrerMinuteur() {
        if (this.minuteur == null) {
            try {
                this.minuteur = this.plugin.getServer().getScheduler().runTaskTimer(this.plugin, this::tick, 1, 1);
            } catch (IllegalPluginAccessException arret) {
                // le plugin s'arrête : plus rien ne vole ni ne flotte
                this.vols.clear();
                this.flottements.clear();
            }
        }
    }

    private void tick() {
        this.horloge++;
        for (Vol vol : List.copyOf(this.vols.values())) {
            if (this.vols.get(vol.table) == vol) {
                avancer(vol);
            }
        }
        for (Flottement flottement : List.copyOf(this.flottements.values())) {
            if (this.flottements.get(flottement.table) == flottement) {
                avancerFlottement(flottement);
            }
        }
        dormirSiRienNAnime();
    }

    /** Montre les images dues de ce vol ; rend vrai quand il est fini (ou abandonné sur une panne, dite une fois). */
    private boolean avancer(Vol vol) {
        try {
            montrer(vol, this.horloge - vol.debut);
        } catch (RuntimeException e) {
            this.vols.remove(vol.table, vol);
            signalerVol("pièce de la table " + vol.table + " arrêtée en route, le duel se joue sans", e);
            return true;
        }
        if (vol.prochaine < vol.images.size()) {
            return false;
        }
        this.vols.remove(vol.table, vol);
        return true;
    }

    /**
     * Les images de ce vol dues à {@code ecoule} ticks de son départ. Une image en route part aux joueurs proches (cherchés
     * une fois par tick) ; la dernière, la pièce posée sur son côté, part à tous ceux qui ont le chunk.
     */
    private void montrer(Vol vol, long ecoule) {
        VueDuel vue = vol.vue;
        List<Player> proches = null;
        while (vol.prochaine < vol.images.size() && vol.images.get(vol.prochaine).tick() <= ecoule) {
            Piece.Image image = vol.images.get(vol.prochaine++);
            appliquer(vue, image);
            if (vol.prochaine == vol.images.size()) {
                // le côté tiré reste mémorisé : la prochaine pièce part de lui, et un joueur qui arrive voit la pièce posée dessus
                vue.montre = vol.sortie;
                vue.enHauteur = false;
                envoyerAuChunk(vue, this.paquets.donnees(vue.piece, vue.ids[PIECE]));
                vue.apparition = apparition(vue);
                return;
            }
            Object changements = this.paquets.changements(vue.piece, vue.ids[PIECE]);
            if (changements == null) {
                continue;
            }
            if (proches == null) {
                proches = this.spectateurs.proches(vue.bloc, this.plugin.settings().distanceRendu());
            }
            for (Player proche : proches) {
                envoyer(proche, changements);
            }
        }
    }

    /**
     * Une image de la pièce qui flotte est due : le minuteur en retard n'en saute aucune pose, seule la plus récente se montre. Elle
     * ne part qu'aux joueurs proches. Un rechargement qui coupe {@code pile-ou-face.attente.actif} repose la pièce.
     */
    private void avancerFlottement(Flottement flottement) {
        try {
            Settings.PieceEnAttente reglages = this.plugin.settings().pileOuFace().attente();
            VueDuel vue = flottement.vue;
            if (!reglages.actif()) {
                this.flottements.remove(flottement.table, flottement);
                retourAuRepos(vue);
                return;
            }
            int pas = Math.max(1, reglages.pasTicks());
            long ecoule = this.horloge - flottement.debut;
            if (flottement.prochaine * (long) pas > ecoule) {
                return;
            }
            int k = (int) (ecoule / pas);
            flottement.prochaine = k + 1;
            appliquer(vue, Piece.imageAttente(vue.dessin, reglages, flottement.cote, k));
            Object changements = this.paquets.changements(vue.piece, vue.ids[PIECE]);
            if (changements != null) {
                for (Player proche : this.spectateurs.proches(vue.bloc, this.plugin.settings().distanceRendu())) {
                    envoyer(proche, changements);
                }
            }
        } catch (RuntimeException e) {
            this.flottements.remove(flottement.table, flottement);
            signalerVol("pièce de la table " + flottement.table + " arrêtée en route, le duel se joue sans", e);
        }
    }

    /**
     * La pièce qui flottait revient sur sa pose, côté {@code montre} vers le haut, en un seul glissement ({@link Piece#imageRepos}) ;
     * il part chez tous ceux qui ont le chunk, avec l'apparition refaite : personne ne reste avec une pièce en l'air.
     */
    private void retourAuRepos(VueDuel vue) {
        appliquer(vue, Piece.imageRepos(vue.dessin, this.plugin.settings().pileOuFace().attente(), vue.montre));
        vue.enHauteur = false;
        Object donnees = this.paquets.donnees(vue.piece, vue.ids[PIECE]);
        vue.apparition = apparition(vue);
        envoyerAuChunk(vue, donnees);
    }

    /** Fil du serveur : l'affichage de la pièce prend cette image ; le client glisse jusqu'à elle en {@code interpolationTicks}. */
    private void appliquer(VueDuel vue, Piece.Image image) {
        vue.piece.setTransformation(Piece.transformation(vue.dessin, image.hauteur(), image.angle(), vue.lacet));
        vue.piece.setInterpolationDelay(0);
        vue.piece.setInterpolationDuration(image.interpolationTicks());
    }

    /** L'atterrissage arrive avant la dernière image (minuteur en retard) : le reste du vol part d'un coup, la pièce se pose. */
    private void finir(Vol vol) {
        montrer(vol, Long.MAX_VALUE);
    }

    private void dormirSiRienNAnime() {
        if (this.vols.isEmpty() && this.flottements.isEmpty() && this.minuteur != null) {
            this.minuteur.cancel();
            this.minuteur = null;
        }
    }

    // --- outils ---------------------------------------------------------------------------------------------------------

    /** Fil du serveur : le duel de cette table ; null quand le casino n'est pas prêt ou qu'elle n'a jamais joué. */
    private Duel duel(Machine table) {
        Duels duels = this.plugin.duels();
        return duels == null ? null : duels.de(table).orElse(null);
    }

    private void envoyerAuChunk(VueDuel vue, Object paquet) {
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
                this.plugin.getLogger().log(Level.WARNING, "tables de Pile ou Face pas envoyées à " + joueur.getName()
                        + " (signalé une seule fois)", e);
            }
        }
    }

    private void signalerDessin(String quoi, RuntimeException e) {
        if (!this.dessinSignale) {
            this.dessinSignale = true;
            this.plugin.getLogger().log(Level.WARNING, quoi + " pas redessinée, le duel se joue quand même (signalé une seule fois)", e);
        }
    }

    private void signalerVol(String quoi, RuntimeException e) {
        if (!this.volSignale) {
            this.volSignale = true;
            this.plugin.getLogger().log(Level.WARNING, quoi + " (signalé une seule fois)", e);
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
