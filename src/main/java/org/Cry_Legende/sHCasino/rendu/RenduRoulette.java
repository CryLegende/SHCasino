package org.Cry_Legende.sHCasino.rendu;

import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import io.papermc.paper.event.packet.PlayerChunkUnloadEvent;
import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.bdc.PontBdc;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.Roue;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.CleChunk;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.machines.Registre;
import org.Cry_Legende.sHCasino.machines.Reperes;
import org.Cry_Legende.sHCasino.machines.Vecteur;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.roulette.Tour;
import org.Cry_Legende.sHCasino.roulette.ToursRoulette;
import org.bukkit.Color;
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
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.logging.Level;

/**
 * Ce que les joueurs voient d'une table de roulette en plus de son modèle BDC : la bille, l'étiquette au-dessus de la table
 * quand elle est ouverte ({@link Etiquette#texteTable}) et le numéro sorti, en grand au-dessus de la roue, de la chute de la
 * bille au retour au repos ; pendant les mises, ce même affichage montre le décompte en grand (il est libre : le numéro sorti
 * est parti avant le premier jeton). Chaque table a sa vue : trois affichages construits mais jamais ajoutés au monde, dont les
 * numéros et les UUID restent les mêmes toute la vie de la table, envoyés par paquets à chaque joueur qui reçoit son chunk et
 * retirés quand il l'oublie, quand la table part et quand le plugin s'arrête. Une table immobile n'envoie rien.
 *
 * <p>La bille est un objet toujours tourné vers celui qui la regarde ; elle se déplace par sa position (un paquet de
 * déplacement absolu par point de son chemin, que le client fait glisser en {@code pas-ticks}), jamais par la translation de
 * sa transformation : le client tourne la transformation d'un affichage face au joueur avec lui, la bille quitterait la
 * roue. Pendant qu'elle roule, ses déplacements ne partent qu'aux joueurs proches ({@code rendu.distance}) ; sa chute dans la
 * case part à tous ceux qui ont le chunk. Un seul minuteur, qui n'existe que pendant qu'au moins une bille roule.
 *
 * <p>Rien ne dit le numéro avant que la bille soit tombée : pendant qu'elle roule, l'étiquette dit « Rien ne va plus » et sa
 * couverture (« Caisse vide ») reste celle d'avant ({@link Affichage#resultatCache}). Tout se construit sur le fil du serveur,
 * qui seul lit les manches ; les écouteurs des chunks ne lisent que {@link SHCasino#pret()}, le registre, les vues et des
 * paquets déjà prêts. Sans les paquets du serveur, rien ne se dessine et les manches se jouent quand même.
 */
public final class RenduRoulette implements Listener {

    private static final int BILLE = 0;
    private static final int ETIQUETTE = 1;
    private static final int NUMERO = 2;
    /** Le plus long glissement d'un déplacement que le client accepte, en ticks. */
    private static final int GLISSEMENT_MAX = 59;
    /** La couleur d'un numéro sorti quand la manche n'a plus de profil (retour au repos). */
    private static final Roue EUROPEENNE = Roue.europeenne();

    /**
     * Ce qui est montré d'une table. Les numéros et UUID : la bille, l'étiquette, le numéro sorti (le retrait nomme toujours
     * les trois). Les affichages de travail, les positions et l'état montré ne se touchent que sur le fil du serveur ;
     * l'apparition est un paquet prêt, remplacé d'un bloc quand ce qu'il montre change.
     */
    private static final class VueTable {
        final CleBloc bloc;
        final int[] ids;
        final UUID[] uuids;
        /** Le lacet de la table, lu une fois chez BDC. */
        final double lacet;
        final Modele.RoueDessinee roue;
        final Modele.BilleDessinee dessinBille;
        /** Le centre du dessus de la roue, dans le monde. */
        final double cx;
        final double cy;
        final double cz;
        /** La hauteur de l'étiquette au-dessus du sol de la table, en blocs (modeles.yml). */
        final double hauteurEtiquette;
        final ItemDisplay bille;
        final TextDisplay etiquette;
        final TextDisplay numero;
        /** Où se tient la bille dans le monde : son point d'apparition. */
        double bx;
        double by;
        double bz;
        /** La hauteur du numéro sorti dans le monde, relue à chaque numéro. */
        double ny;
        /** La case où repose la bille : la première de la roue à la construction, puis la dernière sortie (mémoire). */
        String repos;
        /** Ce que dit l'étiquette ; null tant qu'il n'a jamais été lu. */
        Etiquette.EtatTable etat;
        boolean etiquetteMontree;
        /** Le numéro sorti est montré : un numéro, ou le décompte des mises en grand ({@link #decompteMontre}). */
        boolean numeroMontre;
        /** L'affichage du numéro montre le décompte des mises, pas un numéro sorti ; {@link #decompteSecondes} : celui qu'il dit. */
        boolean decompteMontre;
        int decompteSecondes = -1;
        volatile Object apparition;
        final Object retrait;
        final Object retraitEtiquette;
        final Object retraitNumero;

        VueTable(CleBloc bloc, int[] ids, UUID[] uuids, double lacet, Modele.RoueDessinee roue, Modele.BilleDessinee dessinBille,
                 double[] centre, double hauteurEtiquette, ItemDisplay bille, TextDisplay etiquette, TextDisplay numero,
                 Object retrait, Object retraitEtiquette, Object retraitNumero) {
            this.bloc = bloc;
            this.ids = ids;
            this.uuids = uuids;
            this.lacet = lacet;
            this.roue = roue;
            this.dessinBille = dessinBille;
            this.cx = centre[0];
            this.cy = centre[1];
            this.cz = centre[2];
            this.hauteurEtiquette = hauteurEtiquette;
            this.bille = bille;
            this.etiquette = etiquette;
            this.numero = numero;
            this.retrait = retrait;
            this.retraitEtiquette = retraitEtiquette;
            this.retraitNumero = retraitNumero;
        }
    }

    /** Une bille qui roule : les points du monde où elle passe, le tick de chacun, le numéro où elle tombe. */
    private static final class Roulement {
        final long table;
        final VueTable vue;
        final List<double[]> points;
        final int[] ticks;
        final String numero;
        final long debut;
        int prochain;

        Roulement(long table, VueTable vue, List<double[]> points, int[] ticks, String numero, long debut) {
            this.table = table;
            this.vue = vue;
            this.points = points;
            this.ticks = ticks;
            this.numero = numero;
            this.debut = debut;
        }
    }

    private final SHCasino plugin;
    private final Spectateurs spectateurs;
    private final Affichage affichage;
    /** Null quand le serveur n'a pas les paquets attendus : rien ne se dessine. */
    private final Paquets paquets;
    private final Map<Long, VueTable> vues = new ConcurrentHashMap<>();
    /** Les billes qui roulent, par table ; fil du serveur. */
    private final Map<Long, Roulement> roulements = new LinkedHashMap<>();
    /** Qui a lu une barre d'objets de la manche en cours, par table : la barre s'efface à la fin des mises ; fil du serveur. */
    private final Map<Long, Set<UUID>> barres = new java.util.HashMap<>();
    /** L'objet montré par la bille, par objet de config.yml ; fil du serveur. */
    private final Map<String, ItemStack> objets = new java.util.HashMap<>();
    private final EssaisDirection essais = new EssaisDirection();
    /** Les ticks comptés par le minuteur ; une bille compte ses points depuis la valeur qu'il avait à son départ. */
    private long horloge;
    private BukkitTask minuteur;
    private volatile boolean arrete;
    private final AtomicBoolean envoiSignale = new AtomicBoolean();
    private final AtomicBoolean constructionSignalee = new AtomicBoolean();
    private boolean dessinSignale;
    private boolean billeSignalee;

    /** Takes affichage.paquets(); inactive when null. */
    public RenduRoulette(SHCasino plugin, Spectateurs spectateurs, Affichage affichage) {
        this.plugin = plugin;
        this.spectateurs = spectateurs;
        this.affichage = affichage;
        this.paquets = affichage.paquets();
    }

    /** Vrai quand les tables se dessinent ; sur n'importe quel fil. */
    public boolean actif() {
        return this.paquets != null;
    }

    /** End of appliquer: each roulette table with a loaded chunk gets its view, sent to duChunk. */
    public void demarrer() {
        FilPrincipal.verifier("dessin des roulettes au démarrage");
        Registre registre = this.plugin.registre();
        if (!actif() || this.arrete || registre == null) {
            return;
        }
        for (Machine table : registre.toutes()) {
            if (modeleDessine(table) == null) {
                continue;
            }
            VueTable vue = vue(table, false);
            if (vue != null) {
                envoyerAuChunk(vue, vue.apparition);
            }
        }
    }

    /** onDisable: ball ticker cancelled, removal to duChunk, views forgotten. */
    public void arreter() {
        FilPrincipal.verifier("retrait des roulettes dessinées à l'arrêt");
        this.arrete = true;
        this.roulements.clear();
        this.barres.clear();
        dormirSiRienNeRoule();
        if (!actif()) {
            return;
        }
        for (VueTable vue : this.vues.values()) {
            envoyerAuChunk(vue, vue.retrait);
        }
        this.vues.clear();
    }

    /** A new table (PontBdc.enregistrer). */
    public void afficher(Machine table) {
        FilPrincipal.verifier("dessin d'une roulette");
        if (!actif() || this.arrete || modeleDessine(table) == null) {
            return;
        }
        VueTable vue = vue(table, false);
        if (vue != null) {
            envoyerAuChunk(vue, vue.apparition);
        }
    }

    /** avantRetrait: its ball stops, removal to duChunk. */
    public void retirer(Machine table) {
        FilPrincipal.verifier("retrait d'une roulette dessinée");
        this.roulements.remove(table.id());
        this.barres.remove(table.id());
        dormirSiRienNeRoule();
        this.essais.oublier(table.id());
        VueTable vue = this.vues.remove(table.id());
        if (vue != null) {
            envoyerAuChunk(vue, vue.retrait);
        }
    }

    /**
     * Label state re-read; nothing when equal. Fermée, son étiquette part de chez ceux qui ont le chunk ; ouverte, elle leur
     * arrive, ou ses données changent. Pendant qu'une bille roule ou qu'une machine à sous tourne sur l'île, sa couverture
     * reste celle d'avant ({@link #etatMontre}).
     */
    public void tableChangee(Machine table) {
        FilPrincipal.verifier("étiquette d'une roulette");
        if (!actif() || this.arrete) {
            return;
        }
        tableChangee(table, this.affichage.ileAuRepos(table.ile()));
    }

    /** tableChangee for each roulette table of the island. */
    public void caisseChangee(UUID ile) {
        FilPrincipal.verifier("étiquettes des roulettes d'une île");
        Registre registre = this.plugin.registre();
        if (!actif() || this.arrete || registre == null || this.vues.isEmpty()) {
            return;
        }
        boolean auRepos = this.affichage.ileAuRepos(ile);
        for (Machine table : registre.deLIle(ile)) {
            if (this.vues.containsKey(table.id())) {
                tableChangee(table, auRepos);
            }
        }
    }

    private void tableChangee(Machine table, boolean ileAuRepos) {
        VueTable vue = this.vues.get(table.id());
        if (vue == null || table.retiree()) {
            return;
        }
        try {
            Tour tour = tour(table);
            Etiquette.EtatTable etat = etatMontre(Etiquette.etatTable(this.plugin, table, tour), vue.etat, ileAuRepos);
            if (etat.equals(vue.etat)) {
                return;
            }
            Object paquet = null;
            if (etat.ouverte()) {
                vue.etiquette.text(Etiquette.texteTable(this.plugin.messages(), etat, couleurs(tour)));
                boolean montree = vue.etiquetteMontree;
                paquet = montree ? this.paquets.donnees(vue.etiquette, vue.ids[ETIQUETTE])
                        : this.paquets.groupe(apparitionEtiquette(vue));
                vue.etiquetteMontree = true;
                vue.apparition = apparition(vue);
                if (!montree) {
                    // l'apparition porte tout : les changements suivants ne seront que ceux d'une manche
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
     * L'état à montrer : celui qui vient d'être lu, sauf sa couverture tant qu'un résultat réglé n'est pas montré sur l'île
     * (la bille qui roule, une machine à sous qui tourne) : elle reste alors celle d'avant, ou couverte sans état d'avant.
     */
    static Etiquette.EtatTable etatMontre(Etiquette.EtatTable lu, Etiquette.EtatTable avant, boolean ileAuRepos) {
        boolean couverte = ileAuRepos ? lu.couverte() : avant == null || avant.couverte();
        return couverte == lu.couverte() ? lu : new Etiquette.EtatTable(lu.ouverte(), lu.nom(), lu.jeton(), lu.retour(),
                lu.phase(), lu.secondes(), lu.derniers(), couverte, lu.barre());
    }

    /**
     * Countdown: label to proches(distanceEtiquette), action bar to proches(distanceBarre). Les joueurs plus loin reçoivent
     * l'étiquette entière au changement de phase ; l'apparition est refaite, celui qui arrive lit le bon décompte.
     */
    public void seconde(Machine table, Tour tour) {
        FilPrincipal.verifier("décompte d'une roulette");
        if (this.arrete) {
            return;
        }
        Settings settings = this.plugin.settings();
        VueTable vue = actif() ? this.vues.get(table.id()) : null;
        if (vue != null && vue.etiquetteMontree) {
            try {
                Etiquette.EtatTable etat = etatMontre(Etiquette.etatTable(this.plugin, table, tour), vue.etat,
                        this.affichage.ileAuRepos(table.ile()));
                if (etat.ouverte() && !etat.equals(vue.etat)) {
                    vue.etiquette.text(Etiquette.texteTable(this.plugin.messages(), etat, couleurs(tour)));
                    Object donnees = this.paquets.donnees(vue.etiquette, vue.ids[ETIQUETTE]);
                    vue.etat = etat;
                    vue.apparition = apparition(vue);
                    for (Player proche : this.spectateurs.proches(vue.bloc, settings.distanceEtiquette())) {
                        envoyer(proche, donnees);
                    }
                }
            } catch (RuntimeException e) {
                signalerDessin("décompte de la table " + table.id(), e);
            }
        }
        if (vue != null) {
            decompteGeant(vue, tour, settings);
        }
        try {
            barres(table, tour, settings);
        } catch (RuntimeException e) {
            signalerDessin("barre d'objets du décompte de la table " + table.id(), e);
        }
    }

    /**
     * Les jetons d'un joueur viennent de changer (un jeton posé ou repris), pendant les mises. Le premier jeton ouvre la manche :
     * le décompte en grand apparaît tout de suite au lieu d'attendre la première seconde, et le joueur lit sa barre d'objets.
     * Celui qui n'a plus de jeton ne lit plus la sienne.
     */
    public void mises(Machine table, Tour tour, UUID joueur) {
        FilPrincipal.verifier("décompte d'une roulette aux mises");
        if (this.arrete || tour.phase() != Tour.Phase.MISES) {
            return;
        }
        Settings settings = this.plugin.settings();
        if (actif()) {
            boolean construite = !this.vues.containsKey(table.id());
            VueTable vue = vue(table, false);
            if (vue != null) {
                if (construite) {
                    envoyerAuChunk(vue, vue.apparition);
                }
                decompteGeant(vue, tour, settings);
            }
        }
        try {
            Player joueurPresent = this.plugin.getServer().getPlayer(joueur);
            if (joueurPresent == null) {
                return;
            }
            if (tour.jetons(joueur) <= 0) {
                effacerBarre(table, joueurPresent);
            } else {
                barreJoueur(table, tour, joueurPresent, variablesBarre(tour, settings));
            }
        } catch (RuntimeException e) {
            signalerDessin("barre d'objets des mises de la table " + table.id(), e);
        }
    }

    /**
     * Les barres d'objets d'une seconde des mises : chaque joueur qui a au moins un jeton lit {@code barre.mises-joueur} où qu'il
     * soit, les autres joueurs proches ({@code roulette.distance-barre}) lisent {@code barre.mises}. Un texte vide coupe sa barre
     * (sans {@code barre.mises-joueur}, les joueurs de la manche lisent {@code barre.mises} s'ils sont proches). Les joueurs de la
     * manche entendent aussi le tic des dernières secondes.
     */
    private void barres(Machine table, Tour tour, Settings settings) {
        Messages messages = this.plugin.messages();
        Map<String, String> base = variablesBarre(tour, settings);
        Set<UUID> avecBarre = new java.util.HashSet<>();
        boolean barreJoueur = !messages.brut("barre.mises-joueur", base).isEmpty();
        int ticSecondes = settings.roulette().ticDernieresSecondes();
        boolean sonne = ticSecondes > 0 && tour.secondesRestantes() <= ticSecondes;
        if (barreJoueur || sonne) {
            for (UUID id : tour.joueurs()) {
                Player joueur = this.plugin.getServer().getPlayer(id);
                if (joueur == null) {
                    continue;
                }
                if (barreJoueur) {
                    avecBarre.add(id);
                    barreJoueur(table, tour, joueur, base);
                }
                if (sonne) {
                    // chaque seconde du décompte en grand de ces dernières secondes se lit et s'entend
                    this.plugin.sons().jouer(joueur, "tic");
                }
            }
        }
        if (!messages.brut("barre.mises", base).isEmpty()) {
            Component barre = messages.texte("barre.mises", base);
            for (Player proche : this.spectateurs.proches(table.bloc(), settings.roulette().distanceBarre())) {
                if (!avecBarre.contains(proche.getUniqueId())) {
                    envoyerBarre(table, proche, barre);
                }
            }
        }
    }

    /** {secondes}, {jeton} et {barre} d'une seconde des mises. */
    private Map<String, String> variablesBarre(Tour tour, Settings settings) {
        return Map.of("secondes", String.valueOf(tour.secondesRestantes()), "jeton", Prix.ecrire(tour.jeton()),
                "barre", Etiquette.barre(settings.attente().barre(), tour.secondesRestantes(), tour.decompteTotal()));
    }

    /** La barre d'objets d'un joueur de la manche, avec ses jetons ; rien quand {@code barre.mises-joueur} est vide. */
    private void barreJoueur(Machine table, Tour tour, Player joueur, Map<String, String> base) {
        Messages messages = this.plugin.messages();
        Map<String, String> variables = new java.util.HashMap<>(base);
        variables.put("jetons", Prix.ecrireEntier(tour.jetons(joueur.getUniqueId())));
        if (!messages.brut("barre.mises-joueur", variables).isEmpty()) {
            envoyerBarre(table, joueur, messages.texte("barre.mises-joueur", variables));
        }
    }

    /** Envoie une barre d'objets et retient qui l'a lue, pour l'effacer à la fin des mises. */
    private void envoyerBarre(Machine table, Player joueur, Component barre) {
        joueur.sendActionBar(barre);
        this.barres.computeIfAbsent(table.id(), t -> new java.util.HashSet<>()).add(joueur.getUniqueId());
    }

    /** La barre d'objets de ce joueur s'efface (elle resterait trois secondes sur un décompte fini). */
    private void effacerBarre(Machine table, Player joueur) {
        Set<UUID> lus = this.barres.get(table.id());
        if (lus != null && lus.remove(joueur.getUniqueId())) {
            joueur.sendActionBar(Component.empty());
        }
    }

    /** Fin des mises (« Rien ne va plus », manche annulée) : ceux qui ont lu la barre d'objets de cette table la voient partir. */
    private void effacerBarres(Machine table) {
        Set<UUID> lus = this.barres.remove(table.id());
        if (lus == null) {
            return;
        }
        for (UUID id : lus) {
            Player joueur = this.plugin.getServer().getPlayer(id);
            if (joueur != null) {
                joueur.sendActionBar(Component.empty());
            }
        }
    }

    /**
     * The ball's path from its resting pocket to the drawn one. Calculé une fois ({@link Bille#chemin}) ; le premier point
     * part tout de suite, les suivants à chaque pas du minuteur. Une table encore sans vue la construit d'abord et l'envoie
     * à tous ceux qui ont son chunk. Sans paquets de déplacement, la bille ne roule pas : elle saute dans sa case au bout du
     * même temps.
     */
    public void lancer(Machine table, Tour tour, Modele modele) {
        FilPrincipal.verifier("bille d'une roulette");
        // les mises sont finies : le décompte en grand part avant « Rien ne va plus », les barres d'objets aussi
        effacerBarres(table);
        VueTable decompte = this.vues.get(table.id());
        if (decompte != null) {
            retirerDecompte(decompte);
        }
        if (!actif() || this.arrete || modele == null) {
            return;
        }
        ToursRoulette.Reglement reglement = tour.reglement();
        if (reglement == null) {
            return;
        }
        boolean construite = !this.vues.containsKey(table.id());
        VueTable vue = vue(table, false);
        if (vue == null) {
            return;
        }
        if (construite) {
            envoyerAuChunk(vue, vue.apparition);
        }
        try {
            Settings settings = this.plugin.settings();
            Settings.Bille reglages = settings.roulette().bille();
            regler(vue, settings);
            List<Bille.Point> chemin = Bille.chemin(vue.roue, vue.dessinBille, vue.repos, reglement.numero(),
                    modele.dureeAnimationTicks(), reglages);
            if (!this.paquets.deplacements()) {
                // sans déplacement, seul le dernier point compte : la bille saute dans sa case quand elle y serait tombée
                chemin = List.of(chemin.getLast());
            }
            List<double[]> points = new ArrayList<>(chemin.size());
            int[] ticks = new int[chemin.size()];
            for (int i = 0; i < chemin.size(); i++) {
                Bille.Point point = chemin.get(i);
                points.add(monde(vue, point));
                ticks[i] = point.tick();
            }
            ajouter(new Roulement(table.id(), vue, points, ticks, reglement.numero(), this.horloge));
        } catch (RuntimeException e) {
            signalerBille("bille de la table " + table.id() + " pas lancée, la manche se joue sans", e);
        }
    }

    /**
     * The big number shown. La bille qui roulerait encore tombe d'abord (son dernier point part avant le numéro) ; une vue
     * construite pendant la bille y pose la sienne. Puis l'étiquette se relit : les derniers numéros, et la couverture
     * qu'elle gardait pendant la bille.
     */
    public void resultat(Machine table, Tour tour) {
        FilPrincipal.verifier("numéro sorti d'une roulette");
        if (!actif() || this.arrete) {
            return;
        }
        ToursRoulette.Reglement reglement = tour.reglement();
        Roulement roulement = this.roulements.get(table.id());
        if (roulement != null) {
            finir(roulement);
        }
        boolean construite = !this.vues.containsKey(table.id());
        VueTable vue = vue(table, false);
        if (vue == null || reglement == null) {
            return;
        }
        if (construite) {
            envoyerAuChunk(vue, vue.apparition);
        }
        try {
            if (!reglement.numero().equals(vue.repos)) {
                poser(vue, reglement.numero());
            }
        } catch (RuntimeException e) {
            signalerBille("bille de la table " + table.id() + " pas posée dans sa case", e);
        }
        try {
            Settings settings = this.plugin.settings();
            preparerNumero(vue, reglement, settings);
            List<Object> paquets = new ArrayList<>(3);
            if (vue.numeroMontre) {
                paquets.add(vue.retraitNumero);
            }
            paquets.addAll(apparitionNumero(vue));
            Object paquet = this.paquets.groupe(paquets);
            vue.numeroMontre = true;
            vue.decompteMontre = false;
            vue.decompteSecondes = -1;
            vue.apparition = apparition(vue);
            // l'apparition porte tout : les changements suivants ne seront que ceux du numéro suivant
            this.paquets.changements(vue.numero, vue.ids[NUMERO]);
            envoyerAuChunk(vue, paquet);
        } catch (RuntimeException e) {
            signalerDessin("numéro sorti de la table " + table.id(), e);
        }
        tableChangee(table);
    }

    /** The number (or the countdown) removed, the item bars cleared. */
    public void attente(Machine table, Tour tour) {
        FilPrincipal.verifier("fin du numéro sorti d'une roulette");
        // une manche annulée ne laisse pas sa barre d'objets (elle se lit sans les paquets d'affichage)
        effacerBarres(table);
        if (!actif() || this.arrete) {
            return;
        }
        VueTable vue = this.vues.get(table.id());
        if (vue != null && vue.numeroMontre) {
            try {
                vue.numeroMontre = false;
                vue.decompteMontre = false;
                vue.decompteSecondes = -1;
                vue.apparition = apparition(vue);
                envoyerAuChunk(vue, vue.retraitNumero);
            } catch (RuntimeException e) {
                signalerDessin("numéro sorti de la table " + table.id() + " pas retiré", e);
            }
        }
        tableChangee(table);
    }

    /** Le point du monde où se tient la bille (là où un gros gain fait ses particules) ; vide quand la table n'a pas de vue. */
    public Optional<Location> pointDeLaBille(Machine table) {
        FilPrincipal.verifier("point de la bille d'une roulette");
        VueTable vue = this.vues.get(table.id());
        World monde = vue == null ? null : this.plugin.getServer().getWorld(vue.bloc.monde());
        return monde == null ? Optional.empty() : Optional.of(new Location(monde, vue.bx, vue.by, vue.bz));
    }

    // --- le décompte des mises en grand -------------------------------------------------------------------------------------

    /** La clé du texte du décompte en grand : celui des dernières {@code finSecondes} secondes, ou le normal (0 : jamais le dernier). */
    static String cleDecompteGeant(int secondes, int finSecondes) {
        return finSecondes > 0 && secondes <= finSecondes ? "etiquette.decompte-geant-fin" : "etiquette.decompte-geant";
    }

    /**
     * Fil du serveur : le décompte des mises, en grand sur l'affichage du numéro sorti (libre pendant les mises : il part à la fin
     * du résultat). La première fois il apparaît chez tous ceux qui ont le chunk ; ensuite chaque nouvelle seconde ne part qu'aux
     * joueurs proches ({@code rendu.distance}), et l'apparition est refaite : celui qui reçoit le chunk lit le bon nombre. Rien
     * quand le nombre n'a pas changé. Hors des mises, ou coupé ({@code roulette.decompte-geant.actif}, texte vide), il s'efface.
     */
    private void decompteGeant(VueTable vue, Tour tour, Settings settings) {
        Settings.DecompteGeant reglages = settings.roulette().decompteGeant();
        int secondes = tour.secondesRestantes();
        String cle = cleDecompteGeant(secondes, reglages.finSecondes());
        Map<String, String> variables = Map.of("secondes", String.valueOf(secondes));
        Messages messages = this.plugin.messages();
        if (!reglages.actif() || tour.phase() != Tour.Phase.MISES || secondes <= 0 || messages.brut(cle, variables).isEmpty()) {
            retirerDecompte(vue);
            return;
        }
        if (vue.decompteMontre && vue.decompteSecondes == secondes) {
            return;
        }
        try {
            vue.numero.text(messages.texte(cle, variables));
            if (vue.decompteMontre) {
                Object donnees = this.paquets.donnees(vue.numero, vue.ids[NUMERO]);
                vue.decompteSecondes = secondes;
                vue.apparition = apparition(vue);
                for (Player proche : this.spectateurs.proches(vue.bloc, settings.distanceRendu())) {
                    envoyer(proche, donnees);
                }
                return;
            }
            preparerDecompte(vue, reglages, settings);
            List<Object> paquets = new ArrayList<>(3);
            if (vue.numeroMontre) {
                // un numéro encore montré (il ne devrait plus l'être aux mises) cède la place
                paquets.add(vue.retraitNumero);
            }
            paquets.addAll(apparitionNumero(vue));
            Object paquet = this.paquets.groupe(paquets);
            vue.numeroMontre = true;
            vue.decompteMontre = true;
            vue.decompteSecondes = secondes;
            vue.apparition = apparition(vue);
            // l'apparition porte tout : les changements suivants ne seront que ceux de la seconde suivante
            this.paquets.changements(vue.numero, vue.ids[NUMERO]);
            envoyerAuChunk(vue, paquet);
        } catch (RuntimeException e) {
            signalerDessin("décompte en grand de la table " + vue.bloc, e);
        }
    }

    /** Fil du serveur : l'affichage du numéro prend le fond, la taille et la hauteur du décompte en grand. */
    private void preparerDecompte(VueTable vue, Settings.DecompteGeant reglages, Settings settings) {
        vue.numero.setBackgroundColor(Color.fromARGB(reglages.fond()));
        float t = (float) reglages.taille();
        vue.numero.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(t, t, t), new Quaternionf()));
        vue.numero.setViewRange(settings.distanceRendu() / 64f);
        vue.ny = vue.cy + settings.roulette().numeroSorti().hauteur();
    }

    /** Fil du serveur : le décompte en grand part de chez tous ceux qui ont le chunk, s'il y était. */
    private void retirerDecompte(VueTable vue) {
        if (!vue.decompteMontre) {
            return;
        }
        try {
            vue.decompteMontre = false;
            vue.numeroMontre = false;
            vue.decompteSecondes = -1;
            vue.apparition = apparition(vue);
            envoyerAuChunk(vue, vue.retraitNumero);
        } catch (RuntimeException e) {
            signalerDessin("décompte en grand de la table " + vue.bloc + " pas retiré", e);
        }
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
            VueTable vue = this.vues.get(table.id());
            Object apparition = vue == null ? null : vue.apparition;
            if (apparition != null) {
                envoyer(joueur, apparition);
                if (Affichage.retirerApresEnvoi(this.arrete, vue, this.vues.get(table.id()))) {
                    // la table est partie, ou le plugin s'arrête, pendant l'envoi : son retrait a pu passer avant
                    envoyer(joueur, vue.retrait);
                } else if (vue.apparition != apparition) {
                    // l'étiquette, le numéro ou la bille ont changé pendant l'envoi, ce changement a pu passer avant : tout repart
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
            for (VueTable vue : Affichage.duChunk(this.vues.values(), v -> v.bloc, chunk)) {
                envoyer(evenement.getPlayer(), vue.retrait);
            }
            return;
        }
        for (Machine table : registre.duChunk(chunk)) {
            VueTable vue = this.vues.get(table.id());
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
        VueTable vue = vue(table, true);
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
        VueTable vue = vue(table, true);
        if (vue != null) {
            envoyerAuChunk(vue, vue.apparition);
        }
    }

    // --- vues -----------------------------------------------------------------------------------------------------------

    /** Fil du serveur : la vue de cette table, construite si elle n'en a pas ; null quand elle ne se dessine pas encore. */
    private VueTable vue(Machine table, boolean reessayer) {
        VueTable vue = this.vues.get(table.id());
        if (vue != null || table.retiree()) {
            return vue;
        }
        vue = construire(table, reessayer);
        if (vue != null) {
            this.vues.put(table.id(), vue);
            this.essais.oublier(table.id());
        }
        return vue;
    }

    /** Le modèle de cette table s'il se dessine ici : une roulette avec sa roue et sa bille ; null sinon. Sur n'importe quel fil. */
    private Modele modeleDessine(Machine table) {
        Modele modele = this.plugin.modeles().get(table.modele());
        return modele != null && Modeles.ROULETTE.equals(modele.jeu()) && modele.roue() != null && modele.bille() != null
                ? modele : null;
    }

    /**
     * Fil du serveur : la vue d'une table dont le monde existe, le chunk est chargé et le lacet est connu de BDC ; null sinon
     * (elle se réessaie à la prochaine réception de son chunk, et plus tard avec {@code reessayer} quand seul le lacet
     * manque). La bille repose dans la première case de la roue ; l'étiquette est lue et montrée si la table est ouverte.
     */
    private VueTable construire(Machine table, boolean reessayer) {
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
            Modele.RoueDessinee roue = modele.roue();
            Vecteur centre = Reperes.versMonde(roue.centre(), lacet);
            double[] c = {bloc.x() + 0.5 + centre.x(), bloc.y() + centre.y(), bloc.z() + 0.5 + centre.z()};
            String repos = roue.cases().getFirst();
            Vecteur ecart = Bille.decalage(roue, Bille.repos(roue, modele.bille(), repos), lacet);
            ItemDisplay bille = nouvelleBille(monde, new Location(monde, c[0] + ecart.x(), c[1] + ecart.y(), c[2] + ecart.z()),
                    modele.bille(), settings);
            TextDisplay etiquette = Affichage.nouvelleEtiquette(monde, new Location(monde, bloc.x() + 0.5,
                    bloc.y() + modele.etiquetteHauteur(), bloc.z() + 0.5), settings);
            TextDisplay numero = nouveauNumero(monde, new Location(monde, c[0], c[1], c[2]), settings);
            int[] ids = {bille.getEntityId(), etiquette.getEntityId(), numero.getEntityId()};
            UUID[] uuids = {bille.getUniqueId(), etiquette.getUniqueId(), numero.getUniqueId()};
            VueTable vue = new VueTable(bloc, ids, uuids, lacet, roue, modele.bille(), c, modele.etiquetteHauteur(), bille,
                    etiquette, numero, this.paquets.retrait(ids), this.paquets.retrait(ids[ETIQUETTE]),
                    this.paquets.retrait(ids[NUMERO]));
            vue.bx = c[0] + ecart.x();
            vue.by = c[1] + ecart.y();
            vue.bz = c[2] + ecart.z();
            vue.ny = c[1] + settings.roulette().numeroSorti().hauteur();
            vue.repos = repos;
            // l'apparition porte tout : les changements suivants ne seront que ceux d'une manche
            this.paquets.changements(bille, ids[BILLE]);
            this.paquets.changements(numero, ids[NUMERO]);
            try {
                Tour tour = tour(table);
                Etiquette.EtatTable etat = etatMontre(Etiquette.etatTable(this.plugin, table, tour), null,
                        this.affichage.ileAuRepos(table.ile()));
                if (etat.ouverte()) {
                    etiquette.text(Etiquette.texteTable(this.plugin.messages(), etat, couleurs(tour)));
                }
                vue.etat = etat;
                vue.etiquetteMontree = etat.ouverte();
            } catch (RuntimeException e) {
                // la bille se montre quand même ; l'étiquette se relit au prochain réglage ou à la prochaine manche
                signalerDessin("étiquette de la table " + table.id(), e);
            }
            vue.apparition = apparition(vue);
            this.paquets.changements(etiquette, ids[ETIQUETTE]);
            return vue;
        } catch (RuntimeException e) {
            if (this.constructionSignalee.compareAndSet(false, true)) {
                this.plugin.getLogger().log(Level.WARNING, "roulette " + table.id() + " pas construite (signalé une seule fois)", e);
            }
            return null;
        }
    }

    /**
     * La bille : l'objet de {@code roulette.bille.objet} toujours tourné vers celui qui la regarde, éclairé comme un écran, à
     * la taille de {@code bille.taille} de modeles.yml fois {@code grossissement}, visible jusqu'à la distance des symboles.
     * Sa transformation n'a jamais de translation (elle tournerait avec le regard) : elle se déplace par sa position, et le
     * client glisse d'un point au suivant en {@code pas-ticks}.
     */
    private ItemDisplay nouvelleBille(World monde, Location lieu, Modele.BilleDessinee dessin, Settings settings) {
        ItemDisplay bille = monde.createEntity(lieu, ItemDisplay.class);
        bille.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        bille.setItemStack(objetBille(settings.roulette().bille().objet()));
        bille.setBillboard(Display.Billboard.CENTER);
        float e = taille(dessin, settings);
        bille.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(e, e, e), new Quaternionf()));
        bille.setBrightness(new Display.Brightness(15, 15));
        bille.setViewRange(settings.distanceSymboles() / 64f);
        bille.setInterpolationDuration(0);
        bille.setInterpolationDelay(0);
        bille.setTeleportDuration(glissement(settings));
        return bille;
    }

    /** La taille de la bille, en blocs : bille.taille de modeles.yml (pixels) fois roulette.bille.grossissement. */
    private static float taille(Modele.BilleDessinee dessin, Settings settings) {
        return (float) (dessin.taille() / 16 * settings.roulette().bille().grossissement());
    }

    /** Le temps de glissement d'un point au suivant : pas-ticks (0 sans paquets de déplacement : la bille saute). */
    private int glissement(Settings settings) {
        return this.paquets != null && this.paquets.deplacements()
                ? Math.min(GLISSEMENT_MAX, Math.max(0, settings.roulette().bille().pasTicks())) : 0;
    }

    /**
     * Fil du serveur, au lancer : la bille reprend la taille et le glissement de la configuration en place (un rechargement
     * les a pu changer) ; ce qui change part à ceux qui ont le chunk, et l'apparition est refaite. Rien quand rien ne change.
     */
    private void regler(VueTable vue, Settings settings) {
        int glissement = glissement(settings);
        if (vue.bille.getTeleportDuration() != glissement) {
            vue.bille.setTeleportDuration(glissement);
        }
        float e = taille(vue.dessinBille, settings);
        Transformation actuelle = vue.bille.getTransformation();
        if (actuelle.getScale().x() != e) {
            vue.bille.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(e, e, e),
                    new Quaternionf()));
        }
        Object changes = this.paquets.changements(vue.bille, vue.ids[BILLE]);
        if (changes != null) {
            vue.apparition = apparition(vue);
            envoyerAuChunk(vue, changes);
        }
    }

    /**
     * Le numéro sorti : un texte toujours face au joueur, centré, sur un fond de la couleur du numéro, éclairé comme un écran,
     * visible jusqu'à {@code rendu.distance} ; construit vide, rempli à chaque numéro.
     */
    private static TextDisplay nouveauNumero(World monde, Location lieu, Settings settings) {
        TextDisplay numero = monde.createEntity(lieu, TextDisplay.class);
        numero.setBillboard(Display.Billboard.CENTER);
        numero.setAlignment(TextDisplay.TextAlignment.CENTER);
        numero.setDefaultBackground(false);
        numero.setSeeThrough(false);
        numero.setBrightness(new Display.Brightness(15, 15));
        numero.setViewRange(settings.distanceRendu() / 64f);
        return numero;
    }

    /** Fil du serveur : le numéro sorti prend son texte, le fond de sa couleur, sa taille et sa hauteur de la configuration. */
    private void preparerNumero(VueTable vue, ToursRoulette.Reglement reglement, Settings settings) {
        Settings.NumeroSorti reglages = settings.roulette().numeroSorti();
        vue.numero.text(this.plugin.messages().texte("etiquette.numero-sorti", Map.of("numero", reglement.numero())));
        vue.numero.setBackgroundColor(Color.fromARGB(fond(reglages, reglement.couleur())));
        float t = (float) reglages.taille();
        vue.numero.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(t, t, t), new Quaternionf()));
        vue.numero.setViewRange(settings.distanceRendu() / 64f);
        vue.ny = vue.cy + reglages.hauteur();
    }

    /** Le fond du numéro sorti selon sa couleur, en ARGB. */
    static int fond(Settings.NumeroSorti reglages, Roue.Couleur couleur) {
        return switch (couleur) {
            case ROUGE -> reglages.fondRouge();
            case NOIR -> reglages.fondNoir();
            case VERT -> reglages.fondVert();
        };
    }

    /**
     * Fil du serveur : un seul paquet groupé qui montre la bille où elle se tient, l'étiquette quand elle est montrée et le
     * numéro sorti quand il l'est.
     */
    private Object apparition(VueTable vue) {
        List<Object> paquets = new ArrayList<>(6);
        paquets.addAll(this.paquets.apparition(vue.bille, vue.ids[BILLE], vue.uuids[BILLE], vue.bx, vue.by, vue.bz, 0f, 0f));
        if (vue.etiquetteMontree) {
            paquets.addAll(apparitionEtiquette(vue));
        }
        if (vue.numeroMontre) {
            paquets.addAll(apparitionNumero(vue));
        }
        return this.paquets.groupe(paquets);
    }

    private List<Object> apparitionEtiquette(VueTable vue) {
        return this.paquets.apparition(vue.etiquette, vue.ids[ETIQUETTE], vue.uuids[ETIQUETTE], vue.bloc.x() + 0.5,
                vue.bloc.y() + vue.hauteurEtiquette, vue.bloc.z() + 0.5, 0f, 0f);
    }

    private List<Object> apparitionNumero(VueTable vue) {
        return this.paquets.apparition(vue.numero, vue.ids[NUMERO], vue.uuids[NUMERO], vue.cx, vue.ny, vue.cz, 0f, 0f);
    }

    // --- la bille qui roule -----------------------------------------------------------------------------------------------

    /** Le point du monde de ce point du chemin : le centre de la roue plus son décalage. */
    private static double[] monde(VueTable vue, Bille.Point point) {
        Vecteur ecart = Bille.decalage(vue.roue, point, vue.lacet);
        return new double[]{vue.cx + ecart.x(), vue.cy + ecart.y(), vue.cz + ecart.z()};
    }

    /**
     * Une bille se met à rouler : son point du tick 0 part tout de suite, les suivants à chaque tick ; le minuteur démarre
     * s'il dormait. Une bille encore en route sur la même table est remplacée.
     */
    private void ajouter(Roulement roulement) {
        this.roulements.put(roulement.table, roulement);
        if (avancer(roulement)) {
            dormirSiRienNeRoule();
            return;
        }
        if (this.minuteur == null) {
            try {
                this.minuteur = this.plugin.getServer().getScheduler().runTaskTimer(this.plugin, this::tick, 1, 1);
            } catch (IllegalPluginAccessException arret) {
                // le plugin s'arrête : plus rien ne roule
                this.roulements.clear();
            }
        }
    }

    private void tick() {
        this.horloge++;
        for (Roulement roulement : List.copyOf(this.roulements.values())) {
            if (this.roulements.get(roulement.table) == roulement) {
                avancer(roulement);
            }
        }
        dormirSiRienNeRoule();
    }

    /** Montre les points dus de cette bille ; rend vrai quand elle est tombée (ou abandonnée sur une panne, dite une fois). */
    private boolean avancer(Roulement roulement) {
        try {
            montrer(roulement, this.horloge - roulement.debut);
        } catch (RuntimeException e) {
            this.roulements.remove(roulement.table, roulement);
            signalerBille("bille de la table " + roulement.table + " arrêtée en route, la manche se joue sans", e);
            return true;
        }
        if (roulement.prochain < roulement.points.size()) {
            return false;
        }
        this.roulements.remove(roulement.table, roulement);
        return true;
    }

    /**
     * Les points de cette bille dus à {@code ecoule} ticks de son départ. Un point en route part aux joueurs proches (cherchés
     * une fois par tick) ; le dernier, la bille dans sa case, part à tous ceux qui ont le chunk.
     */
    private void montrer(Roulement roulement, long ecoule) {
        VueTable vue = roulement.vue;
        int dernier = roulement.points.size() - 1;
        Collection<Player> proches = null;
        while (roulement.prochain <= dernier && roulement.ticks[roulement.prochain] <= ecoule) {
            int i = roulement.prochain++;
            double[] point = roulement.points.get(i);
            vue.bx = point[0];
            vue.by = point[1];
            vue.bz = point[2];
            if (i == dernier) {
                tomber(vue, roulement.numero);
                return;
            }
            Object deplacement = this.paquets.deplacement(vue.ids[BILLE], point[0], point[1], point[2]);
            if (proches == null) {
                proches = this.spectateurs.proches(vue.bloc, this.plugin.settings().distanceRendu());
            }
            for (Player joueur : proches) {
                envoyer(joueur, deplacement);
            }
        }
    }

    /** Fil du serveur : la bille qui roule encore tombe tout de suite dans sa case. */
    private void finir(Roulement roulement) {
        this.roulements.remove(roulement.table, roulement);
        dormirSiRienNeRoule();
        try {
            double[] fin = roulement.points.getLast();
            roulement.vue.bx = fin[0];
            roulement.vue.by = fin[1];
            roulement.vue.bz = fin[2];
            tomber(roulement.vue, roulement.numero);
        } catch (RuntimeException e) {
            signalerBille("bille de la table " + roulement.table + " pas posée dans sa case", e);
        }
    }

    /**
     * La bille est dans la case de {@code numero} (sa position déjà posée sur la vue) : elle y repose désormais, l'apparition
     * est refaite, puis elle y va chez tous ceux qui ont le chunk (les joueurs loin n'ont reçu aucun point en route).
     */
    private void tomber(VueTable vue, String numero) {
        vue.repos = numero;
        Object paquet = placement(vue);
        vue.apparition = apparition(vue);
        envoyerAuChunk(vue, paquet);
    }

    /** Fil du serveur : la bille posée dans la case de ce numéro, sans rouler (vue construite pendant la bille). */
    private void poser(VueTable vue, String numero) {
        double[] point = monde(vue, Bille.repos(vue.roue, vue.dessinBille, numero));
        vue.bx = point[0];
        vue.by = point[1];
        vue.bz = point[2];
        tomber(vue, numero);
    }

    /** Le paquet qui met la bille où la vue la tient : un déplacement, ou sans eux son retrait suivi de son apparition. */
    private Object placement(VueTable vue) {
        if (this.paquets.deplacements()) {
            return this.paquets.deplacement(vue.ids[BILLE], vue.bx, vue.by, vue.bz);
        }
        List<Object> paquets = new ArrayList<>(3);
        paquets.add(this.paquets.retrait(vue.ids[BILLE]));
        paquets.addAll(this.paquets.apparition(vue.bille, vue.ids[BILLE], vue.uuids[BILLE], vue.bx, vue.by, vue.bz, 0f, 0f));
        return this.paquets.groupe(paquets);
    }

    private void dormirSiRienNeRoule() {
        if (this.roulements.isEmpty() && this.minuteur != null) {
            this.minuteur.cancel();
            this.minuteur = null;
        }
    }

    // --- outils ---------------------------------------------------------------------------------------------------------

    /** Fil du serveur : la manche de cette table ; null quand le casino n'est pas prêt ou qu'elle n'a jamais joué. */
    private Tour tour(Machine table) {
        ToursRoulette tours = this.plugin.tours();
        return tours == null ? null : tours.de(table).orElse(null);
    }

    /** La couleur des numéros sortis : la roue du profil de la manche, la roue européenne au repos. */
    private static Function<String, Roue.Couleur> couleurs(Tour tour) {
        ProfilRoulette profil = tour == null ? null : tour.profil();
        Roue roue = profil == null ? EUROPEENNE : profil.roue();
        return roue::couleur;
    }

    /**
     * Fil du serveur : l'objet que montre la bille, gardé par objet. Un objet que le serveur ne connaît pas devient une boule
     * de neige, dit une fois à la console.
     */
    private ItemStack objetBille(String objet) {
        ItemStack connu = this.objets.get(objet);
        if (connu == null) {
            try {
                connu = this.plugin.getServer().getItemFactory().createItemStack(objet);
            } catch (IllegalArgumentException e) {
                connu = new ItemStack(Material.SNOWBALL);
                this.plugin.getLogger().warning(this.plugin.messages().brut("console.bille-inconnue", Map.of("objet", objet)));
            }
            this.objets.put(objet, connu);
        }
        return connu;
    }

    private void envoyerAuChunk(VueTable vue, Object paquet) {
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
                this.plugin.getLogger().log(Level.WARNING, "roulettes pas envoyées à " + joueur.getName() + " (signalé une seule fois)", e);
            }
        }
    }

    private void signalerDessin(String quoi, RuntimeException e) {
        if (!this.dessinSignale) {
            this.dessinSignale = true;
            this.plugin.getLogger().log(Level.WARNING, quoi + " pas redessinée, la manche se joue quand même (signalé une seule fois)", e);
        }
    }

    private void signalerBille(String quoi, RuntimeException e) {
        if (!this.billeSignalee) {
            this.billeSignalee = true;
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
