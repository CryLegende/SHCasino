package org.Cry_Legende.sHCasino.rendu;

import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import io.papermc.paper.event.packet.PlayerChunkUnloadEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.bdc.PontBdc;
import org.Cry_Legende.sHCasino.jeux.ProfilJeu;
import org.Cry_Legende.sHCasino.jeux.cascade.Chemin;
import org.Cry_Legende.sHCasino.jeux.cascade.ProfilCascade;
import org.Cry_Legende.sHCasino.jeux.cascade.ResultatCascade;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.CleChunk;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.machines.Registre;
import org.Cry_Legende.sHCasino.machines.Reperes;
import org.Cry_Legende.sHCasino.machines.Vecteur;
import org.Cry_Legende.sHCasino.parties.JeuCascade;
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
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;

/**
 * Ce que les joueurs voient d'une Cascade en plus de son modèle BDC : la bille que SHCasino dessine (le fichier BDC n'en a
 * pas), l'étiquette au-dessus de la machine quand elle est ouverte ({@link Etiquette#texte}) et, sous chacun des neuf bacs, son
 * multiplicateur. Chaque machine a sa vue : onze affichages construits mais jamais ajoutés au monde, dont les numéros et les UUID
 * restent les mêmes toute la vie de la machine, envoyés par paquets à chaque joueur qui reçoit son chunk et retirés quand il
 * l'oublie, quand la machine part et quand le plugin s'arrête. Une machine immobile n'envoie rien.
 *
 * <p>La bille apparaît dans la trémie au clic, tombe au lâcher et rebondit de picot en picot ({@link TrajetCascade}) : elle se
 * déplace par sa position (un paquet de déplacement par place de son trajet, que le client fait glisser en {@code pas-ticks}),
 * jamais par la translation de sa transformation, pour rester tournée vers celui qui la regarde. Pendant qu'elle roule, ses
 * déplacements ne partent qu'aux joueurs proches ({@code rendu.distance}) ; son arrivée dans le bac part à tous ceux qui ont le
 * chunk, et elle y reste jusqu'à la partie suivante. Le bac où elle est tombée s'allume et pulse. Un seul minuteur, qui n'existe
 * que pendant qu'au moins une bille roule.
 *
 * <p>En rafale ({@code cascade.rafale}) plusieurs billes roulent à la fois sur la même machine : chacune a son affichage, pris dans
 * une réserve qui grandit avec le besoin (jamais plus que le nombre de billes en route) et dont les numéros restent ceux de la
 * machine ; les déplacements de toutes les billes d'une machine partent en un seul paquet groupé par tick ; une bille posée pendant
 * la rafale allume son bac, qui s'éteint seul avec elle quelques ticks après sa dernière pulsation (une bille seule reste dans son
 * bac jusqu'à la partie suivante, comme avant) ; les sons de rebond d'une machine sont espacés.
 *
 * <p>Rien ne dit le bac avant l'arrivée de la bille : pendant la partie, l'étiquette garde la couverture d'avant (comme celle des
 * autres jeux, {@link Affichage#resultatCache}). Les multiplicateurs se relisent quand le propriétaire change le profil. Tout se
 * construit sur le fil du serveur ; les écouteurs des chunks ne lisent que {@link SHCasino#pret()}, le registre, les vues et des
 * paquets déjà prêts. Sans les paquets du serveur, rien ne se dessine et les parties se jouent quand même.
 */
public final class RenduCascade implements Listener {

    private static final int BILLE = 0;
    private static final int ETIQUETTE = 1;
    private static final int BAC = 2;
    /** La bille, l'étiquette, puis les neuf multiplicateurs. */
    private static final int ENTITES = BAC + Chemin.BACS;
    /** Le plus long glissement d'un déplacement que le client accepte, en ticks. */
    private static final int GLISSEMENT_MAX = 59;

    /**
     * Ce qui est montré d'une machine. Les affichages de travail, les positions et l'état montré ne se touchent que sur le fil du
     * serveur ; l'apparition est un paquet prêt, remplacé d'un bloc quand ce qu'il montre change.
     */
    private static final class Vue {
        final CleBloc bloc;
        final int[] ids = new int[ENTITES];
        final UUID[] uuids = new UUID[ENTITES];
        /** Le lacet de la machine, lu une fois chez BDC. */
        final double lacet;
        final Modele.CascadeDessinee geo;
        /** La hauteur de l'étiquette au-dessus du sol de la machine, en blocs (modeles.yml). */
        final double hauteurEtiquette;
        /** Les billes de la machine (la première est celle de {@code ids[BILLE]}), une de plus chaque fois qu'il en faut ; fil du serveur. */
        final List<Bille> billes = new ArrayList<>(2);
        final TextDisplay etiquette;
        final TextDisplay[] bacs = new TextDisplay[Chemin.BACS];
        /** Ce que dit l'étiquette ; null tant qu'il n'a jamais été lu. */
        Etiquette.Etat etat;
        /** L'étiquette et les multiplicateurs sont montrés (machine ouverte) : ils sont alors dans l'apparition. */
        boolean ouverte;
        /** Les multiplicateurs écrits sous les bacs, en centièmes ; null tant qu'ils n'ont pas été écrits. */
        int[] bacsMontres;
        /** Les bacs allumés par une bille tombée. */
        final boolean[] bacAllume = new boolean[Chemin.BACS];
        /**
         * Le tick (de {@link #horloge}) où un bac allumé s'éteint tout seul ; {@link #JUSQU_A_LA_SUIVANTE} quand il reste allumé
         * jusqu'à la bille suivante (une bille seule) ; -1 quand il n'est pas allumé.
         */
        final long[] bacExtinction = new long[Chemin.BACS];
        /** Change à chaque bille qui tombe dans le bac : les pulsations d'une bille plus ancienne ne le touchent plus. */
        final int[] bacVersion = new int[Chemin.BACS];
        /** Le tick du dernier son de rebond de la machine ; -1 avant le premier. */
        long dernierSonRebond = -1;
        volatile Object apparition;
        volatile Object retrait;
        Object retraitEtiquettes;
        /** Le retrait de toutes les billes ; refait quand la réserve grandit. */
        volatile Object retraitBilles;

        Vue(CleBloc bloc, double lacet, Modele.CascadeDessinee geo, double hauteurEtiquette, TextDisplay etiquette) {
            this.bloc = bloc;
            this.lacet = lacet;
            this.geo = geo;
            this.hauteurEtiquette = hauteurEtiquette;
            this.etiquette = etiquette;
            java.util.Arrays.fill(this.bacExtinction, -1);
        }

        boolean billeMontree() {
            for (Bille bille : this.billes) {
                if (bille.montree) {
                    return true;
                }
            }
            return false;
        }
    }

    /** Un affichage de bille d'une machine : il roule, ou repose dans son bac, ou n'est pas montré (libre). */
    private static final class Bille {
        final ItemDisplay entite;
        final int id;
        final UUID uuid;
        /** Elle est montrée : dans l'apparition, chez ceux qui ont le chunk. */
        boolean montree;
        /** Où elle se tient dans le monde. */
        double x;
        double y;
        double z;
        /** La chute qui la fait rouler ; null quand elle repose ou est libre. */
        Chute chute;
        /**
         * Le tick (de {@link #horloge}) où elle part de son bac ; {@link #JUSQU_A_LA_SUIVANTE} quand elle y reste jusqu'à la bille
         * suivante.
         */
        long partA = JUSQU_A_LA_SUIVANTE;

        Bille(ItemDisplay entite) {
            this.entite = entite;
            this.id = entite.getEntityId();
            this.uuid = entite.getUniqueId();
        }
    }

    /** Ce qui ne s'éteint pas tout seul : reste jusqu'à la bille suivante, comme celle d'une partie ordinaire. */
    private static final long JUSQU_A_LA_SUIVANTE = Long.MAX_VALUE;

    /**
     * Ce que la machine apprend au rebond d'une bille : sa rangée (de 0 à 7) et où la bille se trouve à cet instant.
     */
    @FunctionalInterface
    public interface Rappel {
        void rebond(int rang, Location lieuDeLaBille);
    }

    /**
     * Ce que le jeu dit d'une bille pour son arrivée : si elle tombe pendant une rafale (décidé à son arrivée, quand on sait si
     * d'autres billes ont été lâchées pendant sa chute) et la hauteur du son de son bac quand c'est le cas.
     */
    public record Lacher(BooleanSupplier enRafale, float hauteurBac) {

        /** Une bille seule : son arrivée est celle d'une partie ordinaire. */
        public static final Lacher SEUL = new Lacher(() -> false, 1f);
    }

    /** Une bille en route : ses places du monde, le tick de chacune, ses rebonds, son arrivée, la suite à donner. */
    private static final class Chute {
        final long machine;
        final Vue vue;
        final Bille bille;
        final List<double[]> places;
        final int[] ticks;
        final TrajetCascade.Trajet trajet;
        final int bac;
        final Rappel apresRebond;
        final Lacher lacher;
        final long debut;
        /** La prochaine place à envoyer (la première est l'apparition). */
        int prochaine = 1;
        int prochainRebond;
        boolean arrivee;
        int pulsation;
        /** Vrai quand son arrivée s'est faite pendant une rafale. */
        boolean enRafale;
        /** Le numéro du bac à son arrivée : si un autre y tombe ensuite, ses pulsations s'arrêtent. */
        int versionBac;
        final List<int[]> pulsations;

        Chute(long machine, Vue vue, Bille bille, List<double[]> places, int[] ticks, TrajetCascade.Trajet trajet, int bac,
              Rappel apresRebond, Lacher lacher, long debut, List<int[]> pulsations) {
            this.machine = machine;
            this.vue = vue;
            this.bille = bille;
            this.places = places;
            this.ticks = ticks;
            this.trajet = trajet;
            this.bac = bac;
            this.apresRebond = apresRebond;
            this.lacher = lacher;
            this.debut = debut;
            this.pulsations = pulsations;
        }
    }

    private final SHCasino plugin;
    private final Spectateurs spectateurs;
    private final Affichage affichage;
    /** Null quand le serveur n'a pas les paquets attendus : rien ne se dessine. */
    private final Paquets paquets;
    private final Map<Long, Vue> vues = new ConcurrentHashMap<>();
    /** Les billes qui roulent, par machine ; fil du serveur. */
    private final Map<Long, List<Chute>> chutes = new LinkedHashMap<>();
    /** Les machines dont un bac allumé ou une bille posée doit encore s'éteindre tout seul ; fil du serveur. */
    private final Set<Vue> aEteindre = new LinkedHashSet<>();
    /** L'objet montré par la bille, par objet de config.yml ; fil du serveur. */
    private final Map<String, ItemStack> objets = new java.util.HashMap<>();
    private final EssaisDirection essais = new EssaisDirection();
    /** Les ticks comptés par le minuteur ; une bille compte ses places depuis la valeur qu'il avait à son départ. */
    private long horloge;
    private BukkitTask minuteur;
    private volatile boolean arrete;
    private final AtomicBoolean envoiSignale = new AtomicBoolean();
    private final AtomicBoolean constructionSignalee = new AtomicBoolean();
    private boolean dessinSignale;
    private boolean billeSignalee;

    /** Prend les paquets d'{@code affichage} ; sans eux, rien ne se dessine. */
    public RenduCascade(SHCasino plugin, Spectateurs spectateurs, Affichage affichage) {
        this.plugin = plugin;
        this.spectateurs = spectateurs;
        this.affichage = affichage;
        this.paquets = affichage.paquets();
    }

    /** Vrai quand les Cascades se dessinent ; sur n'importe quel fil. */
    public boolean actif() {
        return this.paquets != null;
    }

    /** Fin du démarrage : chaque Cascade dont le chunk est chargé a sa vue, envoyée à ceux qui ont ce chunk. */
    public void demarrer() {
        FilPrincipal.verifier("dessin des Cascades au démarrage");
        Registre registre = this.plugin.registre();
        if (!actif() || this.arrete || registre == null) {
            return;
        }
        for (Machine machine : registre.toutes()) {
            if (modeleDessine(machine) == null) {
                continue;
            }
            Vue vue = vue(machine, false);
            if (vue != null) {
                envoyerAuChunk(vue, vue.apparition);
            }
        }
    }

    /** Arrêt du plugin : le minuteur s'arrête, chaque vue est retirée chez ceux qui ont son chunk puis oubliée. */
    public void arreter() {
        FilPrincipal.verifier("retrait des Cascades dessinées à l'arrêt");
        this.arrete = true;
        this.chutes.clear();
        this.aEteindre.clear();
        dormirSiRienNeRoule();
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
        FilPrincipal.verifier("dessin d'une Cascade");
        if (!actif() || this.arrete || modeleDessine(machine) == null) {
            return;
        }
        Vue vue = vue(machine, false);
        if (vue != null) {
            envoyerAuChunk(vue, vue.apparition);
        }
    }

    /** Une machine s'en va (cassée, île supprimée, bloc disparu) : sa bille s'arrête, sa vue part de chez ceux qui l'avaient. */
    public void retirer(Machine machine) {
        FilPrincipal.verifier("retrait d'une Cascade dessinée");
        this.chutes.remove(machine.id());
        Vue vue = this.vues.remove(machine.id());
        if (vue != null) {
            this.aEteindre.remove(vue);
            envoyerAuChunk(vue, vue.retrait);
        }
        dormirSiRienNeRoule();
        this.essais.oublier(machine.id());
    }

    // --- l'étiquette et les multiplicateurs --------------------------------------------------------------------------

    /**
     * Fil du serveur : relit l'étiquette et les multiplicateurs de cette machine ; rien quand elle n'a pas de vue, pendant sa
     * partie, ou quand ce qu'elle dit n'a pas changé. Fermée, tout part de chez ceux qui ont le chunk ; ouverte, tout leur arrive,
     * ou les textes qui changent (un nouveau profil, la mise, la caisse) sont renvoyés. L'apparition est remplacée avant l'envoi :
     * un joueur qui reçoit le chunk pendant ce temps finit sur le bon état. Une panne ne remonte jamais jusqu'au réglage ou à la
     * partie qui l'a appelé.
     */
    public void machineChangee(Machine machine) {
        FilPrincipal.verifier("étiquette d'une Cascade");
        if (!actif() || this.arrete) {
            return;
        }
        machineChangee(machine, this.affichage.ileAuRepos(machine.ile()));
    }

    /** Fil du serveur : {@link #machineChangee(Machine)} pour chaque Cascade de l'île (sa caisse a changé). */
    public void caisseChangee(UUID ile) {
        FilPrincipal.verifier("étiquettes des Cascades d'une île");
        Registre registre = this.plugin.registre();
        if (!actif() || this.arrete || registre == null || this.vues.isEmpty()) {
            return;
        }
        boolean auRepos = this.affichage.ileAuRepos(ile);
        for (Machine machine : registre.deLIle(ile)) {
            if (this.vues.containsKey(machine.id())) {
                machineChangee(machine, auRepos);
            }
        }
    }

    private void machineChangee(Machine machine, boolean ileAuRepos) {
        Vue vue = this.vues.get(machine.id());
        if (vue == null || machine.occupee() || machine.retiree()) {
            return;
        }
        try {
            Etiquette.Etat etat = Affichage.etatMontre(Etiquette.etatCascade(this.plugin, machine), vue.etat, ileAuRepos);
            int[] bacs = multiplicateurs(machine);
            boolean memeEtat = etat.equals(vue.etat);
            boolean memesBacs = Arrays.equals(bacs, vue.bacsMontres);
            if (memeEtat && memesBacs && etat.ouverte() == vue.ouverte) {
                return;
            }
            Object paquet = null;
            if (etat.ouverte()) {
                Settings settings = this.plugin.settings();
                List<Object> changes = new ArrayList<>();
                if (!memeEtat || !vue.ouverte) {
                    vue.etiquette.text(Etiquette.texte(this.plugin.messages(), etat));
                    changes.add(vue.ouverte ? this.paquets.donnees(vue.etiquette, vue.ids[ETIQUETTE]) : null);
                }
                if (bacs != null && (!memesBacs || !vue.ouverte)) {
                    // un nouveau profil éteint le bac de la partie d'avant : ses multiplicateurs ne sont plus ceux de cette bille
                    eteindreTout(vue);
                    for (int bac = 0; bac < Chemin.BACS; bac++) {
                        ecrireBac(vue, bac, bacs[bac], false, settings);
                        changes.add(vue.ouverte ? this.paquets.donnees(vue.bacs[bac], vue.ids[BAC + bac]) : null);
                    }
                    vue.bacsMontres = bacs;
                }
                boolean etaitOuverte = vue.ouverte;
                vue.ouverte = true;
                vue.apparition = apparition(vue);
                if (etaitOuverte) {
                    List<Object> aEnvoyer = changes.stream().filter(java.util.Objects::nonNull).toList();
                    paquet = aEnvoyer.isEmpty() ? null : aEnvoyer.size() == 1 ? aEnvoyer.getFirst() : this.paquets.groupe(aEnvoyer);
                } else {
                    paquet = this.paquets.groupe(apparitionEtiquettes(vue));
                    // l'apparition porte tout : les changements suivants ne seront que ceux d'un réglage
                    this.paquets.changements(vue.etiquette, vue.ids[ETIQUETTE]);
                    for (int bac = 0; bac < Chemin.BACS; bac++) {
                        this.paquets.changements(vue.bacs[bac], vue.ids[BAC + bac]);
                    }
                }
            } else if (vue.ouverte) {
                paquet = vue.retraitEtiquettes;
                vue.ouverte = false;
                eteindreTout(vue);
                for (Bille bille : vue.billes) {
                    bille.montree = false;
                }
                vue.apparition = apparition(vue);
                envoyerAuChunk(vue, vue.retraitBilles);
            }
            // gardé seulement une fois les paquets faits : une panne en route se réessaie au changement suivant
            vue.etat = etat;
            if (paquet != null) {
                envoyerAuChunk(vue, paquet);
            }
        } catch (RuntimeException e) {
            signalerDessin("étiquette de la machine " + machine.id(), e);
        }
    }

    /** Les gains des neuf bacs de cette machine, en centièmes de la mise ; null quand son profil n'existe plus. */
    private int[] multiplicateurs(Machine machine) {
        ProfilCascade profil = JeuCascade.profil(this.plugin.profilsCascade(), machine.profil(),
                this.plugin.settings().profilCascadeParDefaut());
        return profil == null ? null : profil.multiplicateurs().stream().mapToInt(Integer::intValue).toArray();
    }

    /**
     * Fil du serveur : le texte, la couleur et le fond du multiplicateur d'un bac, éteint ou allumé. Le texte vient de
     * etiquette.cascade-bac ; sa couleur de cascade.bacs.couleurs selon la distance du bac au centre, sauf quand le texte écrit
     * la sienne.
     */
    private void ecrireBac(Vue vue, int bac, int centiemes, boolean allume, Settings settings) {
        Settings.Cascade.Bacs reglages = settings.cascade().bacs();
        Component texte = this.plugin.messages().texte("etiquette.cascade-bac",
                Map.of("multiplicateur", ProfilJeu.ecrireMultiplicateur(centiemes)));
        int rgb = allume ? reglages.couleurGagnant() : reglages.couleur(bac);
        TextDisplay affichage = vue.bacs[bac];
        affichage.text(texte.colorIfAbsent(TextColor.color(rgb)));
        affichage.setBackgroundColor(Color.fromARGB(allume ? reglages.fondGagnant() : reglages.fond()));
        affichage.setShadowed(reglages.ombre());
        taille(affichage, (float) reglages.taille(), 0, reglages.rotation());
    }

    /** Hauteur d'une ligne de texte d'un text_display à la taille 1, en blocs (10 pixels de police à 0,025 bloc). */
    static final float HAUTEUR_LIGNE = 0.25f;

    /**
     * La taille {@code e} du multiplicateur, tourné de {@code rotation} degrés sur la face du bac (-90 : à la verticale, le
     * début du texte, le ×, en haut) autour du centre de sa ligne : le texte tourné reste centré là où il l'était à l'horizontale.
     */
    private static void taille(TextDisplay affichage, float e, int glissement, double rotation) {
        affichage.setTransformation(transformation(e, rotation));
        affichage.setInterpolationDelay(0);
        affichage.setInterpolationDuration(glissement);
    }

    /** La transformation d'un multiplicateur de taille {@code e} tourné de {@code rotation} degrés autour du centre de sa ligne. */
    static Transformation transformation(float e, double rotation) {
        Quaternionf tour = new Quaternionf().rotateZ((float) Math.toRadians(rotation));
        // le centre de la ligne, au-dessus du point d'ancrage (le bas du texte) : il ne bouge pas quand le texte tourne
        Vector3f centre = new Vector3f(0, HAUTEUR_LIGNE * e / 2, 0);
        Vector3f decalage = new Vector3f(centre).sub(tour.transform(new Vector3f(centre)));
        return new Transformation(decalage, tour, new Vector3f(e, e, e), new Quaternionf());
    }

    // --- la bille qui tombe -----------------------------------------------------------------------------------------------

    /**
     * Une bille est lâchée : elle apparaît dans la trémie (les billes posées d'une partie d'avant disparaissent, leur bac
     * s'éteint), puis suit son trajet. Le premier point part tout de suite, les suivants à chaque pas du minuteur. Une machine
     * encore sans vue la construit d'abord et l'envoie à tous ceux qui ont son chunk. Sans paquets de déplacement, la bille ne
     * tombe pas : elle saute dans son bac au bout du même temps. Une panne ne remonte jamais jusqu'au jeu : la partie est déjà
     * réglée. D'autres billes de la même machine peuvent rouler en même temps : chacune garde son affichage et son trajet.
     *
     * @param apresRebond reçoit la rangée (de 0 à 7) de chaque rebond, à son tick, et où est la bille
     */
    public void lancer(Machine machine, Modele modele, ProfilCascade profil, ResultatCascade resultat, TrajetCascade.Trajet trajet,
                       Rappel apresRebond) {
        lancer(machine, modele, profil, resultat, trajet, apresRebond, Lacher.SEUL);
    }

    /** Comme {@link #lancer(Machine, Modele, ProfilCascade, ResultatCascade, TrajetCascade.Trajet, Rappel)}, avec ce que le jeu dit de son arrivée. */
    public void lancer(Machine machine, Modele modele, ProfilCascade profil, ResultatCascade resultat, TrajetCascade.Trajet trajet,
                       Rappel apresRebond, Lacher lacher) {
        FilPrincipal.verifier("bille d'une Cascade");
        if (!actif() || this.arrete || modele == null || modele.cascade() == null) {
            return;
        }
        boolean construite = !this.vues.containsKey(machine.id());
        Vue vue = vue(machine, false);
        if (vue == null) {
            return;
        }
        if (construite) {
            envoyerAuChunk(vue, vue.apparition);
        }
        Bille bille = null;
        try {
            Settings settings = this.plugin.settings();
            List<Object> paquetsDepart = new ArrayList<>(6);
            // les billes d'une partie d'avant qui reposent encore dans leur bac partent, et leur bac s'éteint
            int[] parties = billesQuiPartent(vue, JUSQU_A_LA_SUIVANTE);
            if (parties.length > 0) {
                paquetsDepart.add(this.paquets.retrait(parties));
            }
            paquetsDepart.addAll(bacsAEteindre(vue, settings, JUSQU_A_LA_SUIVANTE));
            bille = billeLibre(vue, settings);
            if (bille.montree) {
                // la plus ancienne bille posée cède sa place : elle part avant que la nouvelle apparaisse sous le même numéro
                paquetsDepart.add(this.paquets.retrait(bille.id));
            }
            regler(vue, bille, trajet, settings);
            List<double[]> places = new ArrayList<>(trajet.places().size());
            int[] ticks = new int[trajet.places().size()];
            for (int i = 0; i < ticks.length; i++) {
                places.add(monde(vue, trajet.places().get(i).lieu()));
                ticks[i] = trajet.places().get(i).tick();
            }
            if (!this.paquets.deplacements()) {
                // sans déplacement, seule la dernière place compte : la bille saute dans son bac quand elle y serait tombée
                places = List.of(places.getFirst(), places.getLast());
                ticks = new int[]{0, trajet.bac()};
            }
            double[] depart = places.getFirst();
            bille.x = depart[0];
            bille.y = depart[1];
            bille.z = depart[2];
            bille.montree = true;
            bille.partA = JUSQU_A_LA_SUIVANTE;
            vue.apparition = apparition(vue);
            // les billes posées d'avant partent et la nouvelle apparaît dans la trémie, d'un seul paquet pour tous ceux qui ont le chunk
            paquetsDepart.addAll(this.paquets.apparition(bille.entite, bille.id, bille.uuid, bille.x, bille.y, bille.z, 0f, 0f));
            this.paquets.changements(bille.entite, bille.id);
            envoyerAuChunk(vue, this.paquets.groupe(paquetsDepart));
            Settings.Cascade.Bacs bacs = settings.cascade().bacs();
            List<int[]> pulsations = new ArrayList<>();
            for (int[] moment : FeteCalculs.pulsations(bacs.pulsations(), bacs.pulsationTicks())) {
                pulsations.add(new int[]{trajet.bac() + moment[0], moment[1]});
            }
            Chute chute = new Chute(machine.id(), vue, bille, places, ticks, trajet, resultat.bac(), apresRebond, lacher, this.horloge,
                    pulsations);
            bille.chute = chute;
            List<Chute> enRoute = this.chutes.computeIfAbsent(machine.id(), id -> new ArrayList<>(2));
            enRoute.add(chute);
            // la première place part tout de suite, les suivantes à chaque tick du minuteur
            List<Object> lot = new ArrayList<>(1);
            if (avancer(chute, 0, lot)) {
                retirerChute(chute);
            }
            envoyerDeplacements(vue, lot);
            reveiller();
        } catch (RuntimeException e) {
            if (bille != null && bille.chute != null) {
                retirerChute(bille.chute);
            }
            signalerBille("bille de la Cascade " + machine.id() + " pas lâchée, la partie se joue sans", e);
        }
    }

    /**
     * Fil du serveur, au lâcher : cette bille reprend la taille, l'objet et le glissement de la configuration en place (un
     * rechargement les a pu changer) ; ce qui change part à ceux qui ont le chunk avec l'apparition qui suit. Le glissement est
     * celui du pas de son trajet : une bille lâchée pendant qu'une autre roule change de place moins souvent.
     */
    private void regler(Vue vue, Bille bille, TrajetCascade.Trajet trajet, Settings settings) {
        Settings.Cascade reglages = settings.cascade();
        bille.entite.setTeleportDuration(glissement(trajet));
        bille.entite.setItemStack(objetBille(reglages.bille().objet()));
        float e = tailleBille(vue.geo, settings);
        bille.entite.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(e, e, e), new Quaternionf()));
    }

    /** Le temps de glissement d'une place à la suivante : le pas du trajet (0 sans paquets de déplacement : la bille saute). */
    private int glissement(TrajetCascade.Trajet trajet) {
        return this.paquets != null && this.paquets.deplacements() ? Math.min(GLISSEMENT_MAX, Math.max(0, trajet.pas())) : 0;
    }

    /** Le temps de glissement de la bille d'une partie ordinaire, celui de {@code cascade.chute.pas-ticks} (sa construction). */
    private int glissementOrdinaire(Settings settings) {
        return this.paquets != null && this.paquets.deplacements()
                ? Math.min(GLISSEMENT_MAX, Math.max(0, settings.cascade().chute().pasTicks())) : 0;
    }

    /** La taille de la bille, en blocs : le côté de son cube dans modeles.yml (pixels) fois cascade.bille.grossissement. */
    private static float tailleBille(Modele.CascadeDessinee geo, Settings settings) {
        return (float) (geo.billeCote() / 16 * settings.cascade().bille().grossissement());
    }

    /** Le point du monde d'un repère du modèle (pixels), la machine tournée de son lacet. */
    private static double[] monde(Vue vue, Vecteur pixels) {
        Vecteur ecart = Reperes.versMonde(pixels, vue.lacet);
        return new double[]{vue.bloc.x() + 0.5 + ecart.x(), vue.bloc.y() + ecart.y(), vue.bloc.z() + 0.5 + ecart.z()};
    }

    /**
     * Fil du serveur : un affichage de bille pour la prochaine bille de cette machine. Un affichage qui n'est pas montré ; sinon
     * la bille posée qui part la première ; sinon (toutes roulent) un nouvel affichage, la réserve grandit d'un.
     */
    private Bille billeLibre(Vue vue, Settings settings) {
        for (Bille bille : vue.billes) {
            if (!bille.montree) {
                return bille;
            }
        }
        Bille repos = null;
        for (Bille bille : vue.billes) {
            if (bille.chute == null && (repos == null || bille.partA < repos.partA)) {
                repos = bille;
            }
        }
        return repos != null ? repos : ajouterBille(vue, settings);
    }

    /** Fil du serveur : un affichage de bille de plus pour cette machine, son retrait et celui de ses billes refaits. */
    private Bille ajouterBille(Vue vue, Settings settings) {
        World monde = this.plugin.getServer().getWorld(vue.bloc.monde());
        if (monde == null) {
            throw new IllegalStateException("le monde " + vue.bloc.monde() + " n'est plus là");
        }
        Bille bille = new Bille(nouvelleBille(monde, new Location(monde, vue.bloc.x() + 0.5, vue.bloc.y(), vue.bloc.z() + 0.5), vue.geo,
                settings, glissementOrdinaire(settings)));
        vue.billes.add(bille);
        refaireRetraits(vue);
        return bille;
    }

    /** Fil du serveur : les retraits de la machine et de ses billes, pour tous les affichages de la réserve. */
    private void refaireRetraits(Vue vue) {
        int[] billes = new int[vue.billes.size()];
        for (int i = 0; i < billes.length; i++) {
            billes[i] = vue.billes.get(i).id;
        }
        int[] tout = new int[billes.length + ENTITES - 1];
        System.arraycopy(billes, 0, tout, 0, billes.length);
        System.arraycopy(vue.ids, ETIQUETTE, tout, billes.length, ENTITES - 1);
        vue.retrait = this.paquets.retrait(tout);
        vue.retraitBilles = this.paquets.retrait(billes);
    }

    /**
     * Fil du serveur : les billes posées dont l'heure de départ est venue ({@code avant} : {@link #JUSQU_A_LA_SUIVANTE} pour
     * celles qui restent jusqu'à la bille suivante) cessent d'être montrées ; rend leurs numéros, à retirer chez ceux qui ont le
     * chunk.
     */
    private int[] billesQuiPartent(Vue vue, long quand) {
        List<Integer> ids = new ArrayList<>(2);
        for (Bille bille : vue.billes) {
            if (bille.montree && bille.chute == null && (quand == JUSQU_A_LA_SUIVANTE ? bille.partA == JUSQU_A_LA_SUIVANTE
                    : bille.partA != JUSQU_A_LA_SUIVANTE && bille.partA <= quand)) {
                bille.montree = false;
                ids.add(bille.id);
            }
        }
        return ids.stream().mapToInt(Integer::intValue).toArray();
    }

    /**
     * Fil du serveur : les bacs allumés dont l'heure est venue s'éteignent (même sélection que {@link #billesQuiPartent}) ; rend
     * les paquets de leurs données, à envoyer à tous ceux qui ont le chunk.
     */
    private List<Object> bacsAEteindre(Vue vue, Settings settings, long quand) {
        List<Object> paquets = new ArrayList<>(2);
        if (vue.bacsMontres == null) {
            return paquets;
        }
        for (int bac = 0; bac < Chemin.BACS; bac++) {
            long extinction = vue.bacExtinction[bac];
            boolean du = vue.bacAllume[bac] && (quand == JUSQU_A_LA_SUIVANTE ? extinction == JUSQU_A_LA_SUIVANTE
                    : extinction != JUSQU_A_LA_SUIVANTE && extinction <= quand);
            if (!du) {
                continue;
            }
            vue.bacAllume[bac] = false;
            vue.bacExtinction[bac] = -1;
            vue.bacVersion[bac]++;
            ecrireBac(vue, bac, vue.bacsMontres[bac], false, settings);
            if (vue.ouverte) {
                paquets.add(this.paquets.donnees(vue.bacs[bac], vue.ids[BAC + bac]));
            }
        }
        return paquets;
    }

    /** Fil du serveur : plus aucun bac n'est allumé (sans paquet : la machine redessine ses bacs ou les retire). */
    private static void eteindreTout(Vue vue) {
        java.util.Arrays.fill(vue.bacAllume, false);
        java.util.Arrays.fill(vue.bacExtinction, -1);
        for (int bac = 0; bac < Chemin.BACS; bac++) {
            vue.bacVersion[bac]++;
        }
    }

    /**
     * D'où part la fête d'une bille tombée dans ce bac (de 0 à 8) : les pièces jaillissent devant la face du bac, les particules et
     * les sons partent de la bille. Vide quand la machine n'a pas de vue.
     */
    public Optional<Fete.Lieu> lieuDeFete(Machine machine, int bac) {
        FilPrincipal.verifier("lieu de la fête d'une Cascade");
        Vue vue = this.vues.get(machine.id());
        World monde = vue == null ? null : this.plugin.getServer().getWorld(vue.bloc.monde());
        if (monde == null) {
            return Optional.empty();
        }
        double[] bille = monde(vue, vue.geo.bacs().get(bac).centre());
        return Optional.of(new Fete.Lieu(new Location(monde, bille[0], bille[1], bille[2]),
                monde(vue, vue.geo.bacs().get(bac).etiquette()), vue.lacet));
    }

    // --- le minuteur -----------------------------------------------------------------------------------------------------

    private void reveiller() {
        if (this.minuteur != null || rienNeBouge()) {
            return;
        }
        try {
            this.minuteur = this.plugin.getServer().getScheduler().runTaskTimer(this.plugin, this::tick, 1, 1);
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête : plus rien ne tombe
            this.chutes.clear();
            this.aEteindre.clear();
        }
    }

    private boolean rienNeBouge() {
        return this.chutes.isEmpty() && this.aEteindre.isEmpty();
    }

    private void dormirSiRienNeRoule() {
        if (rienNeBouge() && this.minuteur != null) {
            this.minuteur.cancel();
            this.minuteur = null;
        }
    }

    /** Fil du serveur : la bille ne roule plus ; sa machine n'a plus de chute quand c'était la dernière. */
    private void retirerChute(Chute chute) {
        chute.bille.chute = null;
        List<Chute> enRoute = this.chutes.get(chute.machine);
        if (enRoute != null) {
            enRoute.remove(chute);
            if (enRoute.isEmpty()) {
                this.chutes.remove(chute.machine);
            }
        }
    }

    /**
     * Un tick : chaque bille avance, les déplacements de toutes celles d'une machine partent en un seul paquet groupé aux joueurs
     * proches, puis ce qui doit s'éteindre s'éteint.
     */
    private void tick() {
        this.horloge++;
        for (List<Chute> enRoute : List.copyOf(this.chutes.values())) {
            if (enRoute.isEmpty()) {
                continue;
            }
            Vue vue = enRoute.getFirst().vue;
            List<Object> lot = new ArrayList<>(enRoute.size());
            for (Chute chute : List.copyOf(enRoute)) {
                if (chute.bille.chute != chute) {
                    continue;
                }
                try {
                    if (avancer(chute, (int) (this.horloge - chute.debut), lot)) {
                        retirerChute(chute);
                    }
                } catch (RuntimeException e) {
                    retirerChute(chute);
                    signalerBille("bille de la Cascade " + chute.machine + " arrêtée en route, la partie se joue sans", e);
                    try {
                        atterrir(chute);
                    } catch (RuntimeException suite) {
                        signalerBille("bille de la Cascade " + chute.machine + " pas posée dans son bac", suite);
                    }
                }
            }
            try {
                envoyerDeplacements(vue, lot);
            } catch (RuntimeException e) {
                signalerBille("déplacements des billes de la Cascade " + vue.bloc, e);
            }
        }
        eteindre();
        dormirSiRienNeRoule();
    }

    /** Les déplacements d'un tick, d'un seul paquet aux joueurs proches de la machine ; rien quand il n'y en a pas. */
    private void envoyerDeplacements(Vue vue, List<Object> lot) {
        if (lot.isEmpty()) {
            return;
        }
        Object paquet = lot.size() == 1 ? lot.getFirst() : this.paquets.groupe(lot);
        for (Player joueur : this.spectateurs.proches(vue.bloc, this.plugin.settings().distanceRendu())) {
            envoyer(joueur, paquet);
        }
    }

    /**
     * Fil du serveur : les bacs allumés par une bille de la rafale dont l'heure est venue s'éteignent, et leur bille part avec eux
     * (un seul paquet par machine, chez tous ceux qui ont le chunk).
     */
    private void eteindre() {
        if (this.aEteindre.isEmpty()) {
            return;
        }
        Settings settings = this.plugin.settings();
        for (Vue vue : List.copyOf(this.aEteindre)) {
            try {
                List<Object> paquets = new ArrayList<>(bacsAEteindre(vue, settings, this.horloge));
                int[] parties = billesQuiPartent(vue, this.horloge);
                if (parties.length > 0) {
                    paquets.add(this.paquets.retrait(parties));
                }
                if (!paquets.isEmpty()) {
                    vue.apparition = apparition(vue);
                    envoyerAuChunk(vue, paquets.size() == 1 ? paquets.getFirst() : this.paquets.groupe(paquets));
                }
                if (!resteAEteindre(vue)) {
                    this.aEteindre.remove(vue);
                }
            } catch (RuntimeException e) {
                this.aEteindre.remove(vue);
                signalerBille("extinction des bacs de la Cascade " + vue.bloc, e);
            }
        }
    }

    private static boolean resteAEteindre(Vue vue) {
        for (int bac = 0; bac < Chemin.BACS; bac++) {
            if (vue.bacAllume[bac] && vue.bacExtinction[bac] != JUSQU_A_LA_SUIVANTE) {
                return true;
            }
        }
        for (Bille bille : vue.billes) {
            if (bille.montree && bille.chute == null && bille.partA != JUSQU_A_LA_SUIVANTE) {
                return true;
            }
        }
        return false;
    }

    /**
     * Ce que la bille fait à son tick {@code t} : ses places dues rejoignent {@code lot} (chacune {@code pas-ticks} avant son tick,
     * le temps que le client glisse jusqu'à elle), ses rebonds sonnent, elle tombe dans son bac, le bac pulse. Rend vrai quand tout
     * est fini.
     */
    private boolean avancer(Chute chute, int t, List<Object> lot) {
        Settings.Cascade reglages = this.plugin.settings().cascade();
        int avance = glissement(chute.trajet);
        Bille bille = chute.bille;
        while (chute.prochaine < chute.ticks.length && chute.ticks[chute.prochaine] - avance <= t) {
            int i = chute.prochaine++;
            double[] place = chute.places.get(i);
            bille.x = place[0];
            bille.y = place[1];
            bille.z = place[2];
            if (i == chute.ticks.length - 1) {
                // l'arrivée dans le bac se montre plus bas, à tous ceux qui ont le chunk
                break;
            }
            lot.add(this.paquets.deplacement(bille.id, place[0], place[1], place[2]));
        }
        int[] rebonds = chute.trajet.rebonds();
        while (chute.prochainRebond < rebonds.length && rebonds[chute.prochainRebond] <= t) {
            int rang = chute.prochainRebond++;
            rebondir(chute, rang, reglages);
        }
        if (!chute.arrivee && t >= chute.trajet.bac()) {
            chute.arrivee = true;
            atterrir(chute);
        }
        while (chute.arrivee && chute.pulsation < chute.pulsations.size() && chute.pulsations.get(chute.pulsation)[0] <= t) {
            int[] moment = chute.pulsations.get(chute.pulsation++);
            pulser(chute, moment[1] == 1, chute.pulsation >= chute.pulsations.size());
        }
        return chute.arrivee && chute.pulsation >= chute.pulsations.size() && t >= chute.trajet.fin();
    }

    /**
     * Un rebond : son son, de plus en plus aigu, aux joueurs proches (pas plus souvent que
     * {@code cascade.rafale.rebond-son-intervalle-ticks} sur une même machine), puis la suite du jeu (la tension).
     */
    private void rebondir(Chute chute, int rang, Settings.Cascade reglages) {
        Location lieu = lieuDeLaBille(chute);
        try {
            int intervalle = reglages.rafale().actif() ? reglages.rafale().rebondSonIntervalleTicks() : 0;
            if (lieu != null && FeteCalculs.rebondAudible(chute.vue.dernierSonRebond, this.horloge, intervalle)) {
                chute.vue.dernierSonRebond = this.horloge;
                Settings.Son son = reglages.chute().rebondSon();
                float debut = son.hauteur();
                float fin = reglages.chute().rebondHauteurFin();
                float hauteur = debut + (fin - debut) * rang / (Chemin.RANGEES - 1);
                for (Player joueur : this.spectateurs.proches(chute.vue.bloc, this.plugin.settings().distanceRendu())) {
                    this.plugin.sons().jouer(joueur, lieu, son, hauteur, "cascade.sons.rebond");
                }
            }
        } catch (RuntimeException e) {
            signalerBille("son du rebond de la Cascade " + chute.machine, e);
        }
        try {
            chute.apresRebond.rebond(rang, lieu);
        } catch (RuntimeException e) {
            signalerBille("suite du rebond de la Cascade " + chute.machine, e);
        }
    }

    private Location lieuDeLaBille(Chute chute) {
        World monde = this.plugin.getServer().getWorld(chute.vue.bloc.monde());
        return monde == null ? null : new Location(monde, chute.bille.x, chute.bille.y, chute.bille.z);
    }

    /**
     * La bille est dans son bac : elle y repose désormais, l'apparition est refaite, puis elle y va chez tous ceux qui ont le chunk
     * (ceux qui sont loin n'ont reçu aucune place en route) ; le bac s'allume, le son de l'arrivée sonne près de la machine. Posée
     * pendant une rafale, elle et son bac s'éteignent seuls {@code bac-allume-ticks} après la dernière pulsation, et le son de son
     * bac monte avec son multiplicateur ; seule, elle reste dans son bac jusqu'à la bille suivante.
     */
    private void atterrir(Chute chute) {
        Vue vue = chute.vue;
        Bille bille = chute.bille;
        Settings settings = this.plugin.settings();
        Settings.Cascade.Rafale rafale = settings.cascade().rafale();
        chute.enRafale = rafale.actif() && chute.lacher.enRafale().getAsBoolean();
        double[] fin = chute.places.getLast();
        bille.x = fin[0];
        bille.y = fin[1];
        bille.z = fin[2];
        bille.montree = true;
        bille.chute = null;
        List<Object> paquetsArrivee = new ArrayList<>(3);
        if (this.paquets.deplacements()) {
            paquetsArrivee.add(this.paquets.deplacement(bille.id, bille.x, bille.y, bille.z));
        } else {
            paquetsArrivee.add(this.paquets.retrait(bille.id));
            paquetsArrivee.addAll(this.paquets.apparition(bille.entite, bille.id, bille.uuid, bille.x, bille.y, bille.z, 0f, 0f));
        }
        long extinction = chute.enRafale ? this.horloge + Math.max(0, chute.trajet.fin() - chute.trajet.bac()) + rafale.bacAllumeTicks()
                : JUSQU_A_LA_SUIVANTE;
        bille.partA = extinction;
        if (vue.ouverte && vue.bacsMontres != null && chute.bac >= 0 && chute.bac < Chemin.BACS) {
            vue.bacAllume[chute.bac] = true;
            vue.bacExtinction[chute.bac] = extinction;
            chute.versionBac = ++vue.bacVersion[chute.bac];
            ecrireBac(vue, chute.bac, vue.bacsMontres[chute.bac], true, settings);
            paquetsArrivee.add(this.paquets.donnees(vue.bacs[chute.bac], vue.ids[BAC + chute.bac]));
        }
        if (chute.enRafale) {
            this.aEteindre.add(vue);
        }
        vue.apparition = apparition(vue);
        envoyerAuChunk(vue, this.paquets.groupe(paquetsArrivee));
        try {
            Location lieu = lieuDeLaBille(chute);
            if (lieu != null) {
                for (Player joueur : this.spectateurs.proches(vue.bloc, settings.distanceRendu())) {
                    if (chute.enRafale) {
                        this.plugin.sons().jouer(joueur, lieu, rafale.bacSon(), chute.lacher.hauteurBac(), "cascade.rafale.son-bac");
                    } else {
                        this.plugin.sons().jouer(joueur, lieu, settings.cascade().chute().bacSon(), null, "cascade.sons.bac");
                    }
                }
            }
        } catch (RuntimeException e) {
            signalerBille("son de l'arrivée de la Cascade " + chute.machine, e);
        }
    }

    /**
     * Le multiplicateur du bac gagnant grossit ({@code grossir}) puis revient, pour tous ceux qui ont le chunk. Une bille tombée
     * ensuite dans le même bac reprend ses pulsations : celles-ci s'arrêtent. L'apparition n'est refaite qu'à la dernière.
     */
    private void pulser(Chute chute, boolean grossir, boolean derniere) {
        Vue vue = chute.vue;
        if (!vue.bacAllume[chute.bac] || vue.bacVersion[chute.bac] != chute.versionBac || !vue.ouverte) {
            return;
        }
        Settings.Cascade.Bacs reglages = this.plugin.settings().cascade().bacs();
        int periode = reglages.pulsationTicks();
        int montee = Math.max(1, periode / 2);
        float taille = (float) reglages.taille();
        taille(vue.bacs[chute.bac], grossir ? taille * (float) reglages.pulsationEchelle() : taille,
                grossir ? montee : Math.max(1, periode - montee), reglages.rotation());
        Object changements = this.paquets.changements(vue.bacs[chute.bac], vue.ids[BAC + chute.bac]);
        if (changements != null) {
            envoyerAuChunk(vue, changements);
        }
        if (derniere) {
            vue.apparition = apparition(vue);
        }
    }

    // --- chunks ------------------------------------------------------------------------------------------------------------

    /**
     * N'importe quel fil : le joueur reçoit un chunk. Les machines de ce chunk qui ont leur vue la lui envoient tout de suite ; les
     * autres passent par le fil du serveur, qui la construit et la lui envoie s'il a toujours ce chunk.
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
            if (vue != null) {
                // une Cascade fermée et au repos n'a rien à montrer : pas d'apparition, et pas de vue à reconstruire
                if (apparition != null) {
                    envoyer(joueur, apparition);
                    if (Affichage.retirerApresEnvoi(this.arrete, vue, this.vues.get(machine.id()))) {
                        // la machine est partie, ou le plugin s'arrête, pendant l'envoi : son retrait a pu passer avant
                        envoyer(joueur, vue.retrait);
                    } else if (vue.apparition != apparition) {
                        // la bille ou l'étiquette ont changé pendant l'envoi, ce changement a pu passer avant : tout repart
                        envoyer(joueur, vue.retrait);
                        envoyer(joueur, vue.apparition);
                    }
                }
            } else if (modeleDessine(machine) != null && this.plugin.pont() != null) {
                UUID id = joueur.getUniqueId();
                auServeur(() -> rattraper(id, machine));
            }
        }
    }

    /**
     * N'importe quel fil : le joueur oublie un chunk, les Cascades dessinées de ce chunk lui sont retirées. Pendant l'arrêt, sans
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
            for (Vue vue : Affichage.duChunk(this.vues.values(), v -> v.bloc, chunk)) {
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

    /** Fil du serveur : la vue d'une machine que ce joueur a reçue sans elle, construite et envoyée s'il a toujours son chunk. */
    private void rattraper(UUID id, Machine machine) {
        if (this.arrete || !this.plugin.pret() || machine.retiree()) {
            return;
        }
        boolean construite = !this.vues.containsKey(machine.id());
        Vue vue = vue(machine, true);
        if (vue == null) {
            return;
        }
        for (Player joueur : Affichage.destinataires(construite, this.plugin.getServer().getPlayer(id),
                this.spectateurs.duChunk(vue.bloc))) {
            envoyer(joueur, vue.apparition);
        }
    }

    /** Fil du serveur : BDC ne connaissait pas la direction de cette machine quand son chunk est parti ; un essai plus tard. */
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

    // --- vues --------------------------------------------------------------------------------------------------------------

    /** Fil du serveur : la vue de cette machine, construite si elle n'en a pas ; null quand elle ne se dessine pas encore. */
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

    /** Le modèle de cette machine s'il se dessine ici : une Cascade avec son champ de picots ; null sinon. Sur n'importe quel fil. */
    private Modele modeleDessine(Machine machine) {
        Modele modele = this.plugin.modeles().get(machine.modele());
        return modele != null && Modeles.CASCADE.equals(modele.jeu()) && modele.cascade() != null ? modele : null;
    }

    /**
     * Fil du serveur : la vue d'une machine dont le monde existe, le chunk est chargé et le lacet est connu de BDC ; null sinon
     * (elle se réessaie à la prochaine réception de son chunk, et plus tard avec {@code reessayer} quand seul le lacet manque).
     * Au repos, la machine ne montre ni bille ni multiplicateur de partie : l'étiquette et les multiplicateurs sont lus et montrés
     * si elle est ouverte, sauf pendant sa partie (ils le seront à la fin).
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
            OptionalDouble lu = pont.lacet(bloc);
            if (lu.isEmpty()) {
                if (reessayer) {
                    essayerPlusTard(machine);
                }
                return null;
            }
            double lacet = lu.getAsDouble();
            Settings settings = this.plugin.settings();
            Modele.CascadeDessinee geo = modele.cascade();
            double[] entree = {bloc.x() + 0.5, bloc.y(), bloc.z() + 0.5};
            Bille bille = new Bille(nouvelleBille(monde, new Location(monde, entree[0], entree[1], entree[2]), geo, settings,
                    glissementOrdinaire(settings)));
            TextDisplay etiquette = Affichage.nouvelleEtiquette(monde, new Location(monde, bloc.x() + 0.5,
                    bloc.y() + modele.etiquetteHauteur(), bloc.z() + 0.5), settings);
            Vue vue = new Vue(bloc, lacet, geo, modele.etiquetteHauteur(), etiquette);
            vue.billes.add(bille);
            vue.ids[BILLE] = bille.id;
            vue.uuids[BILLE] = bille.uuid;
            vue.ids[ETIQUETTE] = etiquette.getEntityId();
            vue.uuids[ETIQUETTE] = etiquette.getUniqueId();
            for (int bac = 0; bac < Chemin.BACS; bac++) {
                double[] p = monde(vue, geo.bacs().get(bac).etiquette());
                TextDisplay texte = nouveauBac(monde, new Location(monde, p[0], p[1], p[2]), settings);
                vue.bacs[bac] = texte;
                vue.ids[BAC + bac] = texte.getEntityId();
                vue.uuids[BAC + bac] = texte.getUniqueId();
            }
            refaireRetraits(vue);
            int[] etiquettes = new int[ENTITES - 1];
            System.arraycopy(vue.ids, ETIQUETTE, etiquettes, 0, etiquettes.length);
            vue.retraitEtiquettes = this.paquets.retrait(etiquettes);
            double[] repos = monde(vue, geo.entree());
            bille.x = repos[0];
            bille.y = repos[1];
            bille.z = repos[2];
            this.paquets.changements(bille.entite, bille.id);
            if (!machine.occupee()) {
                try {
                    Etiquette.Etat etat = Affichage.etatMontre(Etiquette.etatCascade(this.plugin, machine), null,
                            this.affichage.ileAuRepos(machine.ile()));
                    int[] bacs = multiplicateurs(machine);
                    if (etat.ouverte() && bacs != null) {
                        etiquette.text(Etiquette.texte(this.plugin.messages(), etat));
                        for (int bac = 0; bac < Chemin.BACS; bac++) {
                            ecrireBac(vue, bac, bacs[bac], false, settings);
                        }
                        vue.bacsMontres = bacs;
                        vue.ouverte = true;
                    }
                    vue.etat = etat;
                } catch (RuntimeException e) {
                    // la machine se dessine quand même ; l'étiquette se relit au prochain réglage ou à la prochaine partie
                    signalerDessin("étiquette de la machine " + machine.id(), e);
                }
            }
            vue.apparition = apparition(vue);
            this.paquets.changements(etiquette, vue.ids[ETIQUETTE]);
            for (int bac = 0; bac < Chemin.BACS; bac++) {
                this.paquets.changements(vue.bacs[bac], vue.ids[BAC + bac]);
            }
            return vue;
        } catch (RuntimeException e) {
            if (this.constructionSignalee.compareAndSet(false, true)) {
                this.plugin.getLogger().log(Level.WARNING, "Cascade " + machine.id() + " pas construite (signalé une seule fois)", e);
            }
            return null;
        }
    }

    /**
     * La bille : l'objet de {@code cascade.bille.objet} toujours tourné vers celui qui la regarde, éclairé comme un écran, à la
     * taille du côté de son cube dans modeles.yml fois {@code grossissement}, visible jusqu'à la distance des symboles. Sa
     * transformation n'a jamais de translation (elle tournerait avec le regard) : elle se déplace par sa position, et le client
     * glisse d'une place à la suivante en {@code pas-ticks}.
     */
    private ItemDisplay nouvelleBille(World monde, Location lieu, Modele.CascadeDessinee geo, Settings settings, int glissement) {
        ItemDisplay bille = monde.createEntity(lieu, ItemDisplay.class);
        bille.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        bille.setItemStack(objetBille(settings.cascade().bille().objet()));
        bille.setBillboard(Display.Billboard.CENTER);
        float e = tailleBille(geo, settings);
        bille.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(e, e, e), new Quaternionf()));
        bille.setBrightness(new Display.Brightness(15, 15));
        bille.setViewRange(settings.distanceSymboles() / 64f);
        bille.setInterpolationDuration(0);
        bille.setInterpolationDelay(0);
        bille.setTeleportDuration(glissement);
        return bille;
    }

    /**
     * Le multiplicateur d'un bac : un texte fixe, tourné vers la façade (son lacet est celui de l'apparition), centré, éclairé comme
     * un écran, visible jusqu'à {@code cascade.bacs.distance} ; construit vide, rempli à chaque profil.
     */
    private static TextDisplay nouveauBac(World monde, Location lieu, Settings settings) {
        TextDisplay texte = monde.createEntity(lieu, TextDisplay.class);
        texte.setBillboard(Display.Billboard.FIXED);
        texte.setAlignment(TextDisplay.TextAlignment.CENTER);
        texte.setShadowed(false);
        texte.setDefaultBackground(false);
        texte.setSeeThrough(false);
        texte.setBrightness(new Display.Brightness(15, 15));
        texte.setViewRange(settings.cascade().bacs().distance() / 64f);
        return texte;
    }

    /**
     * Fil du serveur : un seul paquet groupé qui montre les billes qui le sont (en route ou posées), l'étiquette et les
     * multiplicateurs quand ils le sont ; null quand la machine est fermée et au repos : il n'y a rien à montrer.
     */
    private Object apparition(Vue vue) {
        List<Object> paquets = new ArrayList<>(2 * (ENTITES + vue.billes.size()));
        for (Bille bille : vue.billes) {
            if (bille.montree) {
                paquets.addAll(this.paquets.apparition(bille.entite, bille.id, bille.uuid, bille.x, bille.y, bille.z, 0f, 0f));
            }
        }
        if (vue.ouverte) {
            paquets.addAll(apparitionEtiquettes(vue));
        }
        return paquets.isEmpty() ? null : this.paquets.groupe(paquets);
    }

    /** Fil du serveur : l'apparition de l'étiquette au-dessus du centre du bloc et des neuf multiplicateurs devant leurs bacs. */
    private List<Object> apparitionEtiquettes(Vue vue) {
        List<Object> paquets = new ArrayList<>(2 * (ENTITES - 1));
        paquets.addAll(this.paquets.apparition(vue.etiquette, vue.ids[ETIQUETTE], vue.uuids[ETIQUETTE], vue.bloc.x() + 0.5,
                vue.bloc.y() + vue.hauteurEtiquette, vue.bloc.z() + 0.5, 0f, 0f));
        for (int bac = 0; bac < Chemin.BACS; bac++) {
            double[] p = monde(vue, vue.geo.bacs().get(bac).etiquette());
            paquets.addAll(this.paquets.apparition(vue.bacs[bac], vue.ids[BAC + bac], vue.uuids[BAC + bac], p[0], p[1], p[2],
                    (float) vue.lacet, 0f));
        }
        return paquets;
    }

    // --- outils ------------------------------------------------------------------------------------------------------------

    /**
     * Fil du serveur : l'objet que montre la bille, gardé par objet. Un objet que le serveur ne connaît pas devient une boule de
     * neige, dit une fois à la console.
     */
    private ItemStack objetBille(String objet) {
        ItemStack connu = this.objets.get(objet);
        if (connu == null) {
            try {
                connu = this.plugin.getServer().getItemFactory().createItemStack(objet);
            } catch (IllegalArgumentException e) {
                connu = new ItemStack(Material.SNOWBALL);
                this.plugin.getLogger().warning(this.plugin.messages().brut("console.bille-cascade-inconnue", Map.of("objet", objet)));
            }
            this.objets.put(objet, connu);
        }
        return connu;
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
                this.plugin.getLogger().log(Level.WARNING, "Cascades pas envoyées à " + joueur.getName() + " (signalé une seule fois)", e);
            }
        }
    }

    private void signalerDessin(String quoi, RuntimeException e) {
        if (!this.dessinSignale) {
            this.dessinSignale = true;
            this.plugin.getLogger().log(Level.WARNING, quoi + " pas redessinée, la partie se joue quand même (signalé une seule fois)", e);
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
