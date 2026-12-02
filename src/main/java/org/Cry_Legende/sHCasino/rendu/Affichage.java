package org.Cry_Legende.sHCasino.rendu;

import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import io.papermc.paper.event.packet.PlayerChunkUnloadEvent;
import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.bdc.PontBdc;
import org.Cry_Legende.sHCasino.jeux.sous.ProfilSous;
import org.Cry_Legende.sHCasino.jeux.sous.ResultatSous;
import org.Cry_Legende.sHCasino.jeux.sous.Symbole;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.CleChunk;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.machines.Registre;
import org.Cry_Legende.sHCasino.duel.Duel;
import org.Cry_Legende.sHCasino.duel.Duels;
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
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import java.util.logging.Level;

/**
 * Ce que les joueurs voient d'une machine à sous en plus de son modèle BDC : ses trois symboles, posés dans ses fenêtres, et
 * au-dessus d'elle, quand elle est ouverte, son étiquette ({@link Etiquette}). Chaque machine a sa {@link Vue} : des
 * affichages construits mais jamais ajoutés au monde, dont les numéros et les UUID restent les mêmes toute la vie de la
 * machine, envoyés par paquets à chaque joueur qui reçoit son chunk et retirés quand il l'oublie, quand la machine part et
 * quand le plugin s'arrête. Une machine immobile n'envoie rien ; une étiquette ne change que quand ce qu'elle dit change, et
 * jamais pendant une partie de la machine (son record et la caisse sont réglés au clic : ils attendent le dernier rouleau) ;
 * sa ligne « Caisse vide » attend aussi la fin des parties des autres machines de l'île.
 *
 * <p>Tout se construit sur le fil du serveur. Les écouteurs des chunks peuvent tourner sur le fil d'une région : ils ne
 * lisent que {@link SHCasino#pret()}, le registre et les vues, envoient des paquets déjà prêts et passent la main au fil
 * du serveur pour le reste. Sans les paquets du serveur, rien ne se dessine et les parties se jouent quand même.
 */
public final class Affichage implements Listener {

    /** Les trois rouleaux, de gauche à droite. */
    private static final int ROULEAUX = 3;

    /**
     * Ce qui est montré d'une machine. Les numéros et UUID : trois rouleaux, puis l'étiquette (le retrait nomme toujours les
     * quatre). Les affichages de travail, les symboles montrés et l'état de l'étiquette ne se touchent que sur le fil du
     * serveur ; l'apparition est un paquet prêt, remplacé d'un bloc quand ce qu'il montre change.
     */
    private static final class Vue {
        final CleBloc bloc;
        final int[] ids;
        final UUID[] uuids;
        /** Le lacet de la machine, lu une fois chez BDC. */
        final double lacet;
        final PoseRouleau[] poses;
        /** La hauteur de chaque fenêtre, en blocs : un symbole qui tourne glisse d'une part de cette hauteur. */
        final double[] hauteurs;
        final ItemDisplay[] rouleaux;
        /** Les symboles que montrent les fenêtres, de gauche à droite ; en mémoire seulement. */
        final Symbole[] montres;
        final TextDisplay etiquette;
        /** La hauteur de l'étiquette au-dessus du sol de la machine, en blocs (modeles.yml). */
        final double hauteurEtiquette;
        /** Ce que dit l'étiquette ; null tant qu'il n'a jamais été lu (machine construite pendant sa partie). */
        Etiquette.Etat etat;
        /** Vrai quand l'étiquette est montrée (machine ouverte) : elle est alors dans l'apparition. */
        boolean etiquetteMontree;
        volatile Object apparition;
        final Object retrait;
        final Object retraitEtiquette;

        Vue(CleBloc bloc, int[] ids, UUID[] uuids, double lacet, PoseRouleau[] poses, double[] hauteurs, ItemDisplay[] rouleaux,
            Symbole[] montres, TextDisplay etiquette, double hauteurEtiquette, Object retrait, Object retraitEtiquette) {
            this.bloc = bloc;
            this.ids = ids;
            this.uuids = uuids;
            this.lacet = lacet;
            this.poses = poses;
            this.hauteurs = hauteurs;
            this.rouleaux = rouleaux;
            this.montres = montres;
            this.etiquette = etiquette;
            this.hauteurEtiquette = hauteurEtiquette;
            this.retrait = retrait;
            this.retraitEtiquette = retraitEtiquette;
        }
    }

    private final SHCasino plugin;
    private final Spectateurs spectateurs;
    /** Null quand le serveur n'a pas les paquets attendus : rien ne se dessine. */
    private final Paquets paquets;
    /** Les parties qui tournent ; null avec les paquets. */
    private final Rouleaux rouleaux;
    private final Map<Long, Vue> vues = new ConcurrentHashMap<>();
    /** L'objet montré pour chaque objet de symbole ; fil du serveur. */
    private final Map<String, ItemStack> objets = new HashMap<>();
    /** Les nouveaux essais des machines dont BDC ne connaissait pas la direction à l'envoi de leur chunk ; fil du serveur. */
    private final EssaisDirection essais = new EssaisDirection();
    /** Vrai dès l'arrêt : plus rien ne se construit ni ne s'envoie. */
    private volatile boolean arrete;
    private final AtomicBoolean envoiSignale = new AtomicBoolean();
    private final AtomicBoolean constructionSignalee = new AtomicBoolean();
    private boolean lancementSignale;
    private boolean etiquetteSignalee;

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
        this.rouleaux = trouves == null ? null : new Rouleaux(plugin, trouves, spectateurs, plugin::settings);
    }

    /** Vrai quand les machines se dessinent ; sur n'importe quel fil. */
    public boolean actif() {
        return this.paquets != null;
    }

    /** Les paquets du serveur, partagés avec le rendu des roulettes (une seule recherche) ; null quand rien ne se dessine. */
    Paquets paquets() {
        return this.paquets;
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
        this.rouleaux.toutArreter();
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
        if (this.rouleaux != null) {
            this.rouleaux.arreter(machine.id());
        }
        this.essais.oublier(machine.id());
        Vue vue = this.vues.remove(machine.id());
        if (vue != null) {
            envoyerAuChunk(vue, vue.retrait);
        }
    }

    /**
     * Fil du serveur : fait tourner les rouleaux d'un tirage accepté ; {@code apresArret.accept(i)} à l'arrêt du rouleau i
     * (son son d'arrêt). Rien quand rien ne se dessine. Une machine encore sans vue (BDC ne connaissait pas sa direction
     * quand son chunk est arrivé) la construit d'abord et l'envoie à tous ceux qui ont son chunk. Les rouleaux partent de ce
     * que montrent les fenêtres ; à chaque arrêt, la vue montre le rouleau posé, à ceux qui reçoivent le chunk ensuite aussi
     * ({@link #apresChaqueArret}). Une panne ne remonte jamais jusqu'au jeu : la partie est déjà réglée.
     */
    public void lancer(Machine machine, ProfilSous profil, ResultatSous tirage, IntConsumer apresArret) {
        lancer(machine, profil, tirage, null, apresArret);
    }

    /** Comme {@link #lancer(Machine, ProfilSous, ResultatSous, IntConsumer)}, avec la tension de ce tirage (null : aucune). */
    public void lancer(Machine machine, ProfilSous profil, ResultatSous tirage, Settings.PalierTension tension, IntConsumer apresArret) {
        FilPrincipal.verifier("rouleaux d'une partie");
        if (!actif() || this.arrete) {
            return;
        }
        boolean construite = !this.vues.containsKey(machine.id());
        Vue vue = vue(machine);
        if (vue == null) {
            return;
        }
        if (construite) {
            envoyerAuChunk(vue, vue.apparition);
        }
        try {
            // la fête et la tension d'une partie d'avant lâchent les symboles : ils reprennent leur taille avant de tourner
            this.plugin.fete().arreterSymboles(machine);
            this.plugin.fete().finirTension(machine.id(), true);
        } catch (RuntimeException e) {
            // la fête se signale elle-même ; les rouleaux tournent quand même
        }
        try {
            List<Symbole> symboles = profil.symboles();
            int[] depart = new int[ROULEAUX];
            Symbole[] fin = new Symbole[ROULEAUX];
            for (int i = 0; i < ROULEAUX; i++) {
                depart[i] = Math.max(0, indice(symboles, vue.montres[i]));
                fin[i] = symboles.get(tirage.rouleaux()[i]);
            }
            List<ItemStack> objets = new ArrayList<>(symboles.size());
            for (Symbole symbole : symboles) {
                objets.add(objet(symbole));
            }
            List<SequenceRouleaux.Image> images = SequenceRouleaux.pour(depart, tirage.rouleaux(), symboles.size(),
                    this.plugin.settings().rouleaux(), tension);
            // à chaque arrêt l'apparition se refait : qui reçoit le chunk en cours de partie voit les rouleaux déjà posés
            this.rouleaux.ajouter(new Rouleaux.Defilement(machine.id(), vue.bloc, vue.rouleaux, Arrays.copyOf(vue.ids, ROULEAUX),
                    vue.hauteurs, images, objets, apresChaqueArret(vue.montres, fin, () -> vue.apparition = apparition(vue),
                    apresArret), () -> { }));
        } catch (RuntimeException e) {
            if (!this.lancementSignale) {
                this.lancementSignale = true;
                this.plugin.getLogger().log(Level.WARNING, "rouleaux de la machine " + machine.id()
                        + " pas lancés, la partie se joue sans (signalé une seule fois)", e);
            }
        }
    }

    /** L'indice de ce symbole dans la bande, par son identifiant ; -1 s'il n'y est pas. */
    private static int indice(List<Symbole> symboles, Symbole symbole) {
        for (int i = 0; i < symboles.size(); i++) {
            if (symboles.get(i).id().equals(symbole.id())) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Ce qui suit l'arrêt du rouleau {@code i} (fil du serveur, son image d'arrêt déjà posée sur son affichage de travail) :
     * sa fenêtre montre son symbole d'arrivée, puis l'apparition se refait depuis les affichages de travail, et enfin vient
     * la suite du jeu (son d'arrêt), même si l'apparition est en panne. Qui reçoit le chunk entre le premier et le dernier
     * arrêt voit ainsi les rouleaux déjà posés sur le tirage, et les autres tels qu'ils tournent (jamais trois pareils) ;
     * après le dernier, l'apparition montre le tirage. Une machine retirée en route n'y arrive plus : son retrait abandonne
     * sa partie.
     */
    static <S> IntConsumer apresChaqueArret(S[] montres, S[] fin, Runnable refaireApparition, IntConsumer apresArret) {
        return i -> {
            try {
                montres[i] = fin[i];
                refaireApparition.run();
            } finally {
                apresArret.accept(i);
            }
        };
    }

    /**
     * Fil du serveur : relit l'étiquette de cette machine ; rien quand elle n'a pas de vue, pendant sa partie, ou quand ce
     * qu'elle dit n'a pas changé. Tant qu'une partie tourne sur l'île, sa couverture reste celle d'avant ({@link #etatMontre}).
     * Fermée, son étiquette part de chez ceux qui ont le chunk ; ouverte, elle leur arrive, ou ses données changent.
     * L'apparition est remplacée avant l'envoi : un joueur qui reçoit le chunk pendant ce temps finit sur le bon état. Le nom
     * du détenteur du record ne se lit que quand le texte se refait. Une panne ne remonte jamais jusqu'au réglage ou à la
     * partie qui l'a appelé.
     */
    public void machineChangee(Machine machine) {
        FilPrincipal.verifier("étiquette d'une machine");
        if (!actif() || this.arrete) {
            return;
        }
        machineChangee(machine, ileAuRepos(machine.ile()));
    }

    /** Fil du serveur : {@link #machineChangee(Machine)}, l'île au repos ou non déjà su. */
    private void machineChangee(Machine machine, boolean ileAuRepos) {
        Vue vue = this.vues.get(machine.id());
        if (vue == null || machine.occupee() || machine.retiree()) {
            return;
        }
        try {
            Etiquette.Etat etat = etatMontre(Etiquette.etat(this.plugin, machine), vue.etat, ileAuRepos);
            if (etat.equals(vue.etat)) {
                return;
            }
            Object paquet = null;
            if (etat.ouverte()) {
                vue.etiquette.text(Etiquette.texte(this.plugin.messages(), etat));
                boolean montree = vue.etiquetteMontree;
                paquet = montree ? this.paquets.donnees(vue.etiquette, vue.ids[ROULEAUX])
                        : this.paquets.groupe(apparitionEtiquette(vue));
                vue.etiquetteMontree = true;
                vue.apparition = apparition(vue);
                if (!montree) {
                    // l'apparition porte tout : les changements suivants ne seront que ceux d'un réglage
                    this.paquets.changements(vue.etiquette, vue.ids[ROULEAUX]);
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
            signalerEtiquette(machine, e);
        }
    }

    private void signalerEtiquette(Machine machine, RuntimeException e) {
        if (!this.etiquetteSignalee) {
            this.etiquetteSignalee = true;
            this.plugin.getLogger().log(Level.WARNING, "étiquette de la machine " + machine.id()
                    + " pas redessinée (signalé une seule fois)", e);
        }
    }

    /**
     * Fil du serveur : {@link #machineChangee} pour chaque machine de l'île. La caisse est réglée au clic : tant qu'une
     * partie tourne sur l'île, aucune couverture ne change (elle dirait le résultat de cette partie avant son dernier
     * rouleau) ; la fin de chaque partie relit l'île, celle de la dernière remet donc tout à jour. Une roulette ne compte que
     * pendant que sa bille roule ({@link #resultatCache}) ; la chute de la bille relit l'île aussi.
     */
    public void caisseChangee(UUID ile) {
        FilPrincipal.verifier("étiquettes des machines d'une île");
        Registre registre = this.plugin.registre();
        if (!actif() || this.arrete || registre == null || this.vues.isEmpty()) {
            return;
        }
        Collection<Machine> machines = registre.deLIle(ile);
        boolean auRepos = ileAuRepos(machines, this::phaseRoulette, this::pieceEnLAir);
        for (Machine machine : machines) {
            machineChangee(machine, auRepos);
        }
    }

    /**
     * Fil du serveur : vrai quand la caisse de cette île ne porte aucun résultat pas encore montré (ou que le registre n'est
     * pas là). Sert aussi aux étiquettes des roulettes.
     */
    boolean ileAuRepos(UUID ile) {
        Registre registre = this.plugin.registre();
        return registre == null || ileAuRepos(registre.deLIle(ile), this::phaseRoulette, this::pieceEnLAir);
    }

    /** Fil du serveur : la pièce de ce Pile ou Face vole (duel accepté, pas encore retombée) ; faux pour toute autre machine. */
    private boolean pieceEnLAir(Machine machine) {
        Duels duels = Modeles.PILE_OU_FACE.equals(machine.jeu()) ? this.plugin.duels() : null;
        return duels != null && duels.de(machine).map(duel -> duel.phase() == Duel.Phase.LANCER).orElse(false);
    }

    /** Fil du serveur : la phase de la manche de cette machine si c'est une roulette qui en a une ; null sinon. */
    private Tour.Phase phaseRoulette(Machine machine) {
        ToursRoulette tours = Modeles.ROULETTE.equals(machine.jeu()) ? this.plugin.tours() : null;
        return tours == null ? null : tours.de(machine).map(Tour::phase).orElse(null);
    }

    /**
     * Vrai quand aucune de ces machines ne porte un résultat réglé mais pas encore montré ({@link #resultatCache}) : les
     * couvertures de leur île peuvent alors se relire. {@code phase} donne la phase de la manche d'une roulette.
     */
    static boolean ileAuRepos(Collection<Machine> machines, Function<Machine, Tour.Phase> phase) {
        return ileAuRepos(machines, phase, machine -> false);
    }

    /**
     * Comme ci-dessus, avec les tables de Pile ou Face : la caisse d'un duel est réglée à l'acceptation, et sa part ne se montre
     * qu'à l'atterrissage. Un duel ne retient donc les couvertures de l'île que pendant que sa pièce vole ({@code pieceEnLAir}) :
     * à l'atterrissage et pendant le résultat (la table est encore occupée), tout se relit, jamais rien ne reste figé.
     */
    static boolean ileAuRepos(Collection<Machine> machines, Function<Machine, Tour.Phase> phase, Predicate<Machine> pieceEnLAir) {
        for (Machine machine : machines) {
            boolean cache = Modeles.PILE_OU_FACE.equals(machine.jeu()) ? machine.occupee() && pieceEnLAir.test(machine)
                    : resultatCache(machine.occupee(), machine.jeu(), machine.occupee() ? phase.apply(machine) : null);
            if (cache) {
                return false;
            }
        }
        return true;
    }

    /**
     * Vrai quand cette machine porte un résultat déjà dans la caisse mais pas encore montré : une machine à sous qui tourne
     * (réglée au clic), une roulette dont la bille roule (réglée à « Rien ne va plus »). Une roulette n'est jamais occupée
     * pendant les mises ; au numéro sorti elle l'est encore (casse et réglages refusés), mais son résultat est montré : elle
     * ne retient plus rien, et sans manche connue non plus (rien ne reste figé).
     */
    static boolean resultatCache(boolean occupee, String jeu, Tour.Phase phaseRoulette) {
        if (!occupee) {
            return false;
        }
        return !Modeles.ROULETTE.equals(jeu) || phaseRoulette == Tour.Phase.TIRAGE;
    }

    /**
     * L'état à montrer : celui qui vient d'être lu, sauf sa couverture tant qu'une partie tourne sur l'île (la caisse, réglée
     * au clic, dirait son résultat avant le dernier rouleau). Elle reste alors celle d'avant, ou couverte sans état d'avant
     * (vue construite pendant la partie) ; le reste se lit.
     */
    static Etiquette.Etat etatMontre(Etiquette.Etat lu, Etiquette.Etat avant, boolean ileAuRepos) {
        boolean couverte = ileAuRepos ? lu.couverte() : avant == null || avant.couverte();
        return couverte == lu.couverte() ? lu : new Etiquette.Etat(lu.ouverte(), lu.nom(), lu.mise(),
                lu.multiplicateurMaxCentiemes(), couverte);
    }

    /**
     * Fil du serveur : les symboles de cette machine tels qu'une fête les fait grossir et briller (leurs affichages de
     * travail, leurs numéros et leur taille de repos) ; vide quand la machine n'a pas de vue.
     */
    public Optional<Fete.Symboles> symboles(Machine machine) {
        FilPrincipal.verifier("symboles d'une machine pour sa fête");
        Vue vue = this.vues.get(machine.id());
        if (vue == null) {
            return Optional.empty();
        }
        float[] echelles = new float[ROULEAUX];
        for (int i = 0; i < ROULEAUX; i++) {
            echelles[i] = vue.poses[i].echelle();
        }
        return Optional.of(new Fete.Symboles(vue.rouleaux, Arrays.copyOf(vue.ids, ROULEAUX), echelles));
    }

    /** Le lacet de cette machine lu chez BDC ; vide quand elle n'a pas de vue. Sur n'importe quel fil. */
    public Optional<Double> lacet(Machine machine) {
        Vue vue = this.vues.get(machine.id());
        return vue == null ? Optional.empty() : Optional.of(vue.lacet);
    }

    /** Fil du serveur : la fête a remis les symboles au repos, l'apparition se refait (qui reçoit le chunk les voit ainsi). */
    void apparitionARefaire(long machine) {
        Vue vue = this.vues.get(machine);
        if (vue != null && !this.arrete) {
            vue.apparition = apparition(vue);
        }
    }

    /**
     * Fil du serveur : le point du monde où se tient le rouleau du milieu (sa pose, devant la fenêtre du milieu), là où un
     * gros gain fait ses particules ; vide quand la machine n'a pas de vue.
     */
    public Optional<Location> pointDesRouleaux(Machine machine) {
        FilPrincipal.verifier("point des rouleaux d'une machine");
        Vue vue = this.vues.get(machine.id());
        World monde = vue == null ? null : this.plugin.getServer().getWorld(vue.bloc.monde());
        if (monde == null) {
            return Optional.empty();
        }
        PoseRouleau milieu = vue.poses[1];
        return Optional.of(new Location(monde, milieu.x(), milieu.y(), milieu.z()));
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
                if (retirerApresEnvoi(this.arrete, vue, this.vues.get(machine.id()))) {
                    // la machine est partie, ou le plugin s'arrête, pendant l'envoi : son retrait a pu passer avant
                    envoyer(joueur, vue.retrait);
                } else if (vue.apparition != apparition) {
                    // l'étiquette ou les symboles ont changé pendant l'envoi, et ce changement a pu passer avant : tout repart
                    envoyer(joueur, vue.retrait);
                    envoyer(joueur, vue.apparition);
                }
            } else if (modeleDessine(machine) != null && this.plugin.pont() != null) {
                UUID id = joueur.getUniqueId();
                auServeur(() -> rattraper(id, machine));
            }
        }
    }

    /**
     * N'importe quel fil : le joueur oublie un chunk, les machines dessinées de ce chunk lui sont retirées. Pendant l'arrêt,
     * entre la fin de {@link SHCasino#pret()} et le retrait de toutes les vues, le registre n'est plus là : les vues de ce
     * chunk se trouvent alors par leur bloc.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void chunkOublie(PlayerChunkUnloadEvent evenement) {
        if (!actif() || this.vues.isEmpty()) {
            return;
        }
        CleChunk chunk = new CleChunk(evenement.getWorld().getName(), evenement.getChunk().getX(), evenement.getChunk().getZ());
        Registre registre = this.plugin.pret() ? this.plugin.registre() : null;
        if (registre == null) {
            for (Vue vue : duChunk(this.vues.values(), v -> v.bloc, chunk)) {
                envoyer(evenement.getPlayer(), vue.retrait);
            }
            return;
        }
        for (Machine machine : registre.duChunk(chunk)) {
            Vue vue = this.vues.get(machine.id());
            if (vue != null) {
                envoyer(evenement.getPlayer(), vue.retrait);
            }
        }
    }

    /**
     * Fil du serveur : la vue d'une machine que ce joueur a reçue sans elle, construite et envoyée s'il a toujours son chunk.
     * Une vue construite à l'instant part à tous ceux qui ont le chunk : ceux qui l'ont reçu quand BDC ne connaissait pas
     * encore la direction de la machine (fenêtres vides) la reçoivent aussi. Si BDC ne la connaît toujours pas, la machine
     * est réessayée un peu plus tard ({@link EssaisDirection}).
     */
    private void rattraper(UUID id, Machine machine) {
        if (this.arrete || !this.plugin.pret() || machine.retiree()) {
            return;
        }
        boolean construite = !this.vues.containsKey(machine.id());
        Vue vue = vue(machine, true);
        if (vue == null) {
            return;
        }
        for (Player joueur : destinataires(construite, this.plugin.getServer().getPlayer(id), this.spectateurs.duChunk(vue.bloc))) {
            envoyer(joueur, vue.apparition);
        }
    }

    /**
     * Fil du serveur : BDC ne connaissait pas la direction de cette machine quand son chunk est parti ; un nouvel essai est
     * planifié une fois, plus tard, s'il n'en attend pas déjà un et qu'elle n'a pas eu ses trois.
     */
    private void essayerPlusTard(Machine machine) {
        int delai = this.essais.prochain(machine.id());
        if (delai < 0) {
            return;
        }
        try {
            this.plugin.planificateur().apres(delai, () -> essayer(machine));
        } catch (RuntimeException arret) {
            // le plugin s'arrête : plus rien à dessiner
            this.essais.arrive(machine.id());
        }
    }

    /**
     * Fil du serveur, un nouvel essai : la vue construite part à tous ceux qui ont le chunk, le joueur seul qui l'a reçu trop
     * tôt compris. Rien quand une autre réception du chunk ou une partie l'a déjà construite et envoyée entre-temps.
     */
    private void essayer(Machine machine) {
        this.essais.arrive(machine.id());
        if (this.arrete || !actif() || !this.plugin.pret() || machine.retiree() || this.vues.containsKey(machine.id())) {
            return;
        }
        Vue vue = vue(machine, true);
        if (vue != null) {
            envoyerAuChunk(vue, vue.apparition);
        }
    }

    /**
     * À qui part l'apparition d'une vue demandée par {@code demandeur} : à tous ceux qui ont le chunk si elle vient d'être
     * construite, sinon au demandeur seul s'il a toujours le chunk.
     */
    static <J> Collection<J> destinataires(boolean construite, J demandeur, Collection<J> chunk) {
        if (construite) {
            return chunk;
        }
        return demandeur != null && chunk.contains(demandeur) ? List.of(demandeur) : List.of();
    }

    /**
     * Vrai quand une apparition envoyée depuis le fil d'une région doit être suivie du retrait : la vue a quitté la carte
     * (machine retirée) ou le plugin s'arrête, et leur retrait a pu passer avant cette apparition.
     */
    static boolean retirerApresEnvoi(boolean arrete, Object vueEnvoyee, Object vueMaintenant) {
        return arrete || vueMaintenant != vueEnvoyee;
    }

    /** Les vues dont le bloc est dans ce chunk. */
    static <V> List<V> duChunk(Collection<V> vues, Function<V, CleBloc> bloc, CleChunk chunk) {
        List<V> dedans = new ArrayList<>();
        for (V vue : vues) {
            if (bloc.apply(vue).chunk().equals(chunk)) {
                dedans.add(vue);
            }
        }
        return dedans;
    }

    /** Fil du serveur : la vue de cette machine, construite si elle n'en a pas ; null quand elle ne se dessine pas encore. */
    private Vue vue(Machine machine) {
        return vue(machine, false);
    }

    /**
     * Fil du serveur : comme {@link #vue(Machine)} ; avec {@code reessayer} (son chunk vient de partir), une machine dont BDC
     * ne connaît pas encore la direction est réessayée plus tard.
     */
    private Vue vue(Machine machine, boolean reessayer) {
        Vue vue = this.vues.get(machine.id());
        if (vue != null || machine.retiree()) {
            return vue;
        }
        vue = construire(machine, reessayer);
        if (vue != null) {
            this.vues.put(machine.id(), vue);
            this.essais.oublier(machine.id());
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
     * null sinon (elle se réessaie à la prochaine réception de son chunk, et plus tard avec {@code reessayer} quand seul le
     * lacet manque). Ses fenêtres montrent les symboles de repos ; son étiquette est lue et montrée si elle est ouverte, sauf
     * pendant sa partie (elle le sera à la fin).
     */
    private Vue construire(Machine machine, boolean reessayer) {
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
                if (reessayer) {
                    essayerPlusTard(machine);
                }
                return null;
            }
            Settings settings = this.plugin.settings();
            Symbole[] montres = this.plugin.reposSous().toArray(new Symbole[0]);
            int[] ids = new int[ROULEAUX + 1];
            UUID[] uuids = new UUID[ROULEAUX + 1];
            PoseRouleau[] poses = new PoseRouleau[ROULEAUX];
            double[] hauteurs = new double[ROULEAUX];
            ItemDisplay[] rouleaux = new ItemDisplay[ROULEAUX];
            for (int i = 0; i < ROULEAUX; i++) {
                PoseRouleau pose = PoseRouleau.de(bloc, modele.rouleaux().get(i), lacet.getAsDouble(),
                        settings.rouleaux().decollement(), settings.rouleaux().remplissage());
                ItemDisplay rouleau = rouleau(monde, pose, objet(montres[i]), settings.distanceSymboles());
                poses[i] = pose;
                hauteurs[i] = modele.rouleaux().get(i).hauteur() / 16;
                rouleaux[i] = rouleau;
                ids[i] = rouleau.getEntityId();
                uuids[i] = rouleau.getUniqueId();
                // l'apparition porte tout : les changements suivants ne seront que ceux d'une partie
                this.paquets.changements(rouleau, ids[i]);
            }
            double hauteurEtiquette = modele.etiquetteHauteur();
            TextDisplay etiquette = nouvelleEtiquette(monde, new Location(monde, bloc.x() + 0.5, bloc.y() + hauteurEtiquette,
                    bloc.z() + 0.5), settings);
            ids[ROULEAUX] = etiquette.getEntityId();
            uuids[ROULEAUX] = etiquette.getUniqueId();
            Vue vue = new Vue(bloc, ids, uuids, lacet.getAsDouble(), poses, hauteurs, rouleaux, montres, etiquette,
                    hauteurEtiquette, this.paquets.retrait(ids), this.paquets.retrait(ids[ROULEAUX]));
            if (!machine.occupee()) {
                try {
                    Etiquette.Etat etat = etatMontre(Etiquette.etat(this.plugin, machine), null, ileAuRepos(machine.ile()));
                    if (etat.ouverte()) {
                        etiquette.text(Etiquette.texte(this.plugin.messages(), etat));
                    }
                    vue.etat = etat;
                    vue.etiquetteMontree = etat.ouverte();
                } catch (RuntimeException e) {
                    // les symboles se montrent quand même ; l'étiquette se relit au prochain réglage ou à la prochaine partie
                    signalerEtiquette(machine, e);
                }
            }
            vue.apparition = apparition(vue);
            this.paquets.changements(etiquette, ids[ROULEAUX]);
            return vue;
        } catch (RuntimeException e) {
            if (this.constructionSignalee.compareAndSet(false, true)) {
                this.plugin.getLogger().log(Level.WARNING, "symboles de la machine " + machine.id() + " pas construits", e);
            }
            return null;
        }
    }

    /**
     * Fil du serveur : un seul paquet groupé qui montre les trois rouleaux tels que les portent leurs affichages de travail,
     * et l'étiquette quand elle est montrée.
     */
    private Object apparition(Vue vue) {
        List<Object> paquets = new ArrayList<>(ROULEAUX * 2 + 2);
        for (int i = 0; i < ROULEAUX; i++) {
            PoseRouleau pose = vue.poses[i];
            paquets.addAll(this.paquets.apparition(vue.rouleaux[i], vue.ids[i], vue.uuids[i], pose.x(), pose.y(), pose.z(),
                    pose.yaw(), 0f));
        }
        if (vue.etiquetteMontree) {
            paquets.addAll(apparitionEtiquette(vue));
        }
        return this.paquets.groupe(paquets);
    }

    /** Fil du serveur : l'apparition de l'étiquette seule, au-dessus du centre du bloc de la machine. */
    private List<Object> apparitionEtiquette(Vue vue) {
        return this.paquets.apparition(vue.etiquette, vue.ids[ROULEAUX], vue.uuids[ROULEAUX], vue.bloc.x() + 0.5,
                vue.bloc.y() + vue.hauteurEtiquette, vue.bloc.z() + 0.5, 0f, 0f);
    }

    /**
     * The label TextDisplay of Phase 3 T3 (billboard CENTER, centred, shadow, no background, brightness 15, view range
     * distanceEtiquette / 64), moved out of the Vue builder and shared with RenduRoulette : construit à {@code lieu}, jamais
     * ajouté au monde.
     */
    static TextDisplay nouvelleEtiquette(World monde, Location lieu, Settings settings) {
        TextDisplay etiquette = monde.createEntity(lieu, TextDisplay.class);
        etiquette.setBillboard(Display.Billboard.CENTER);
        etiquette.setAlignment(TextDisplay.TextAlignment.CENTER);
        etiquette.setShadowed(true);
        etiquette.setDefaultBackground(false);
        etiquette.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
        etiquette.setSeeThrough(false);
        etiquette.setBrightness(new Display.Brightness(15, 15));
        etiquette.setViewRange(settings.distanceEtiquette() / 64f);
        float e = (float) settings.echelleEtiquette();
        etiquette.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(e, e, e), new Quaternionf()));
        return etiquette;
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
