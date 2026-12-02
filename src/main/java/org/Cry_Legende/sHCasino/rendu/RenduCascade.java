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
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.IntConsumer;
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
        final ItemDisplay bille;
        final TextDisplay etiquette;
        final TextDisplay[] bacs = new TextDisplay[Chemin.BACS];
        /** Où se tient la bille dans le monde. */
        double bx;
        double by;
        double bz;
        /** La bille est montrée (machine ouverte, partie lancée au moins une fois depuis qu'elle l'est). */
        boolean billeMontree;
        /** Ce que dit l'étiquette ; null tant qu'il n'a jamais été lu. */
        Etiquette.Etat etat;
        /** L'étiquette et les multiplicateurs sont montrés (machine ouverte) : ils sont alors dans l'apparition. */
        boolean ouverte;
        /** Les multiplicateurs écrits sous les bacs, en centièmes ; null tant qu'ils n'ont pas été écrits. */
        int[] bacsMontres;
        /** Le bac où la dernière bille est tombée, allumé ; -1 quand aucun. */
        int bacGagnant = -1;
        volatile Object apparition;
        Object retrait;
        Object retraitEtiquettes;
        Object retraitBille;

        Vue(CleBloc bloc, double lacet, Modele.CascadeDessinee geo, double hauteurEtiquette, ItemDisplay bille,
            TextDisplay etiquette) {
            this.bloc = bloc;
            this.lacet = lacet;
            this.geo = geo;
            this.hauteurEtiquette = hauteurEtiquette;
            this.bille = bille;
            this.etiquette = etiquette;
        }
    }

    /** Une bille en route : ses places du monde, le tick de chacune, ses rebonds, son arrivée, la suite à donner. */
    private static final class Chute {
        final long machine;
        final Vue vue;
        final List<double[]> places;
        final int[] ticks;
        final TrajetCascade.Trajet trajet;
        final int bac;
        final IntConsumer apresRebond;
        final long debut;
        /** La prochaine place à envoyer (la première est l'apparition). */
        int prochaine = 1;
        int prochainRebond;
        boolean arrivee;
        int pulsation;
        final List<int[]> pulsations;

        Chute(long machine, Vue vue, List<double[]> places, int[] ticks, TrajetCascade.Trajet trajet, int bac,
              IntConsumer apresRebond, long debut, List<int[]> pulsations) {
            this.machine = machine;
            this.vue = vue;
            this.places = places;
            this.ticks = ticks;
            this.trajet = trajet;
            this.bac = bac;
            this.apresRebond = apresRebond;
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
    private final Map<Long, Chute> chutes = new LinkedHashMap<>();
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
        dormirSiRienNeRoule();
        this.essais.oublier(machine.id());
        Vue vue = this.vues.remove(machine.id());
        if (vue != null) {
            envoyerAuChunk(vue, vue.retrait);
        }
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
                    vue.bacGagnant = -1;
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
                vue.billeMontree = false;
                vue.bacGagnant = -1;
                vue.apparition = apparition(vue);
                envoyerAuChunk(vue, vue.retraitBille);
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
        taille(affichage, (float) reglages.taille(), 0);
    }

    private static void taille(TextDisplay affichage, float e, int glissement) {
        affichage.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(e, e, e), new Quaternionf()));
        affichage.setInterpolationDelay(0);
        affichage.setInterpolationDuration(glissement);
    }

    // --- la bille qui tombe -----------------------------------------------------------------------------------------------

    /**
     * Une bille est lâchée : elle apparaît dans la trémie (celle de la partie d'avant disparaît, son bac s'éteint), puis suit son
     * trajet. Le premier point part tout de suite, les suivants à chaque pas du minuteur. Une machine encore sans vue la construit
     * d'abord et l'envoie à tous ceux qui ont son chunk. Sans paquets de déplacement, la bille ne tombe pas : elle saute dans son
     * bac au bout du même temps. Une panne ne remonte jamais jusqu'au jeu : la partie est déjà réglée.
     *
     * @param apresRebond reçoit la rangée (de 0 à 7) de chaque rebond, à son tick
     */
    public void lancer(Machine machine, Modele modele, ProfilCascade profil, ResultatCascade resultat, TrajetCascade.Trajet trajet,
                       IntConsumer apresRebond) {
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
        try {
            // la tension d'une partie d'avant s'éteint : la bille repart de la trémie
            this.plugin.fete().finirTension(machine.id(), true);
        } catch (RuntimeException e) {
            // la fête se signale elle-même
        }
        try {
            Settings settings = this.plugin.settings();
            regler(vue, settings);
            List<Object> paquetsDepart = new ArrayList<>(4);
            if (vue.bacGagnant >= 0 && vue.ouverte && vue.bacsMontres != null) {
                int ancien = vue.bacGagnant;
                vue.bacGagnant = -1;
                ecrireBac(vue, ancien, vue.bacsMontres[ancien], false, settings);
                paquetsDepart.add(this.paquets.donnees(vue.bacs[ancien], vue.ids[BAC + ancien]));
            }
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
            vue.bx = depart[0];
            vue.by = depart[1];
            vue.bz = depart[2];
            vue.billeMontree = true;
            vue.apparition = apparition(vue);
            // la bille d'avant part et la nouvelle apparaît dans la trémie, d'un seul paquet pour tous ceux qui ont le chunk
            paquetsDepart.add(this.paquets.retrait(vue.ids[BILLE]));
            paquetsDepart.addAll(this.paquets.apparition(vue.bille, vue.ids[BILLE], vue.uuids[BILLE], vue.bx, vue.by, vue.bz, 0f, 0f));
            this.paquets.changements(vue.bille, vue.ids[BILLE]);
            envoyerAuChunk(vue, this.paquets.groupe(paquetsDepart));
            Settings.Cascade.Bacs bacs = settings.cascade().bacs();
            List<int[]> pulsations = new ArrayList<>();
            for (int[] moment : FeteCalculs.pulsations(bacs.pulsations(), bacs.pulsationTicks())) {
                pulsations.add(new int[]{trajet.bac() + moment[0], moment[1]});
            }
            Chute chute = new Chute(machine.id(), vue, places, ticks, trajet, resultat.bac(), apresRebond, this.horloge, pulsations);
            this.chutes.put(machine.id(), chute);
            // la première place part tout de suite, les suivantes à chaque tick du minuteur
            if (avancer(chute, 0)) {
                this.chutes.remove(machine.id(), chute);
            }
            reveiller();
        } catch (RuntimeException e) {
            signalerBille("bille de la Cascade " + machine.id() + " pas lâchée, la partie se joue sans", e);
        }
    }

    /**
     * Fil du serveur, au lâcher : la bille reprend la taille, l'objet et le glissement de la configuration en place (un
     * rechargement les a pu changer) ; ce qui change part à ceux qui ont le chunk avec l'apparition qui suit.
     */
    private void regler(Vue vue, Settings settings) {
        Settings.Cascade reglages = settings.cascade();
        vue.bille.setTeleportDuration(glissement(settings));
        vue.bille.setItemStack(objetBille(reglages.bille().objet()));
        float e = tailleBille(vue.geo, settings);
        vue.bille.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(e, e, e), new Quaternionf()));
    }

    /** Le temps de glissement d'une place à la suivante : pas-ticks (0 sans paquets de déplacement : la bille saute). */
    private int glissement(Settings settings) {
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

    /** Le point du monde où se tient la bille ; vide quand la machine n'a pas de vue. */
    public Optional<Location> pointDeLaBille(Machine machine) {
        FilPrincipal.verifier("point de la bille d'une Cascade");
        Vue vue = this.vues.get(machine.id());
        World monde = vue == null ? null : this.plugin.getServer().getWorld(vue.bloc.monde());
        return monde == null ? Optional.empty() : Optional.of(new Location(monde, vue.bx, vue.by, vue.bz));
    }

    // --- le minuteur -----------------------------------------------------------------------------------------------------

    private void reveiller() {
        if (this.minuteur != null || this.chutes.isEmpty()) {
            return;
        }
        try {
            this.minuteur = this.plugin.getServer().getScheduler().runTaskTimer(this.plugin, this::tick, 1, 1);
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête : plus rien ne tombe
            this.chutes.clear();
        }
    }

    private void dormirSiRienNeRoule() {
        if (this.chutes.isEmpty() && this.minuteur != null) {
            this.minuteur.cancel();
            this.minuteur = null;
        }
    }

    private void tick() {
        this.horloge++;
        for (Chute chute : List.copyOf(this.chutes.values())) {
            if (this.chutes.get(chute.machine) != chute) {
                continue;
            }
            try {
                if (avancer(chute, (int) (this.horloge - chute.debut))) {
                    this.chutes.remove(chute.machine, chute);
                }
            } catch (RuntimeException e) {
                this.chutes.remove(chute.machine, chute);
                signalerBille("bille de la Cascade " + chute.machine + " arrêtée en route, la partie se joue sans", e);
                try {
                    atterrir(chute);
                } catch (RuntimeException suite) {
                    signalerBille("bille de la Cascade " + chute.machine + " pas posée dans son bac", suite);
                }
            }
        }
        dormirSiRienNeRoule();
    }

    /**
     * Ce que la bille fait à son tick {@code t} : ses places dues partent (chacune {@code pas-ticks} avant son tick, le temps
     * que le client glisse jusqu'à elle), ses rebonds sonnent, elle tombe dans son bac, le bac pulse. Rend vrai quand tout est fini.
     */
    private boolean avancer(Chute chute, int t) {
        Settings.Cascade reglages = this.plugin.settings().cascade();
        int avance = glissement(this.plugin.settings());
        Collection<Player> proches = null;
        while (chute.prochaine < chute.ticks.length && chute.ticks[chute.prochaine] - avance <= t) {
            int i = chute.prochaine++;
            double[] place = chute.places.get(i);
            chute.vue.bx = place[0];
            chute.vue.by = place[1];
            chute.vue.bz = place[2];
            if (i == chute.ticks.length - 1) {
                // l'arrivée dans le bac se montre plus bas, à tous ceux qui ont le chunk
                break;
            }
            if (proches == null) {
                proches = this.spectateurs.proches(chute.vue.bloc, this.plugin.settings().distanceRendu());
            }
            Object deplacement = this.paquets.deplacement(chute.vue.ids[BILLE], place[0], place[1], place[2]);
            for (Player joueur : proches) {
                envoyer(joueur, deplacement);
            }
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
            pulser(chute, chute.pulsations.get(chute.pulsation++)[1] == 1);
        }
        return chute.arrivee && chute.pulsation >= chute.pulsations.size() && t >= chute.trajet.fin();
    }

    /** Un rebond : son son, de plus en plus aigu, aux joueurs proches, puis la suite du jeu (la tension). */
    private void rebondir(Chute chute, int rang, Settings.Cascade reglages) {
        try {
            Settings.Son son = reglages.chute().rebondSon();
            float debut = son.hauteur();
            float fin = reglages.chute().rebondHauteurFin();
            float hauteur = debut + (fin - debut) * rang / (Chemin.RANGEES - 1);
            Location lieu = lieuDeLaBille(chute.vue);
            if (lieu != null) {
                for (Player joueur : this.spectateurs.proches(chute.vue.bloc, this.plugin.settings().distanceRendu())) {
                    this.plugin.sons().jouer(joueur, lieu, son, hauteur, "cascade.sons.rebond");
                }
            }
        } catch (RuntimeException e) {
            signalerBille("son du rebond de la Cascade " + chute.machine, e);
        }
        try {
            chute.apresRebond.accept(rang);
        } catch (RuntimeException e) {
            signalerBille("suite du rebond de la Cascade " + chute.machine, e);
        }
    }

    private Location lieuDeLaBille(Vue vue) {
        World monde = this.plugin.getServer().getWorld(vue.bloc.monde());
        return monde == null ? null : new Location(monde, vue.bx, vue.by, vue.bz);
    }

    /**
     * La bille est dans son bac : elle y repose désormais, l'apparition est refaite, puis elle y va chez tous ceux qui ont le chunk
     * (ceux qui sont loin n'ont reçu aucune place en route) ; le bac s'allume, le son de l'arrivée sonne près de la machine.
     */
    private void atterrir(Chute chute) {
        Vue vue = chute.vue;
        Settings settings = this.plugin.settings();
        double[] fin = chute.places.getLast();
        vue.bx = fin[0];
        vue.by = fin[1];
        vue.bz = fin[2];
        vue.billeMontree = true;
        List<Object> paquetsArrivee = new ArrayList<>(3);
        if (this.paquets.deplacements()) {
            paquetsArrivee.add(this.paquets.deplacement(vue.ids[BILLE], vue.bx, vue.by, vue.bz));
        } else {
            paquetsArrivee.add(this.paquets.retrait(vue.ids[BILLE]));
            paquetsArrivee.addAll(this.paquets.apparition(vue.bille, vue.ids[BILLE], vue.uuids[BILLE], vue.bx, vue.by, vue.bz, 0f, 0f));
        }
        if (vue.ouverte && vue.bacsMontres != null && chute.bac >= 0 && chute.bac < Chemin.BACS) {
            vue.bacGagnant = chute.bac;
            ecrireBac(vue, chute.bac, vue.bacsMontres[chute.bac], true, settings);
            paquetsArrivee.add(this.paquets.donnees(vue.bacs[chute.bac], vue.ids[BAC + chute.bac]));
        }
        vue.apparition = apparition(vue);
        envoyerAuChunk(vue, this.paquets.groupe(paquetsArrivee));
        try {
            Location lieu = lieuDeLaBille(vue);
            if (lieu != null) {
                for (Player joueur : this.spectateurs.proches(vue.bloc, settings.distanceRendu())) {
                    this.plugin.sons().jouer(joueur, lieu, settings.cascade().chute().bacSon(), null, "cascade.sons.bac");
                }
            }
        } catch (RuntimeException e) {
            signalerBille("son de l'arrivée de la Cascade " + chute.machine, e);
        }
    }

    /** Le multiplicateur du bac gagnant grossit ({@code grossir}) puis revient, pour tous ceux qui ont le chunk. */
    private void pulser(Chute chute, boolean grossir) {
        Vue vue = chute.vue;
        if (vue.bacGagnant != chute.bac || !vue.ouverte) {
            return;
        }
        Settings.Cascade.Bacs reglages = this.plugin.settings().cascade().bacs();
        int periode = reglages.pulsationTicks();
        int montee = Math.max(1, periode / 2);
        float taille = (float) reglages.taille();
        taille(vue.bacs[chute.bac], grossir ? taille * (float) reglages.pulsationEchelle() : taille,
                grossir ? montee : Math.max(1, periode - montee));
        Object changements = this.paquets.changements(vue.bacs[chute.bac], vue.ids[BAC + chute.bac]);
        if (changements != null) {
            envoyerAuChunk(vue, changements);
        }
        vue.apparition = apparition(vue);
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
            ItemDisplay bille = nouvelleBille(monde, new Location(monde, entree[0], entree[1], entree[2]), geo, settings);
            TextDisplay etiquette = Affichage.nouvelleEtiquette(monde, new Location(monde, bloc.x() + 0.5,
                    bloc.y() + modele.etiquetteHauteur(), bloc.z() + 0.5), settings);
            Vue vue = new Vue(bloc, lacet, geo, modele.etiquetteHauteur(), bille, etiquette);
            vue.ids[BILLE] = bille.getEntityId();
            vue.uuids[BILLE] = bille.getUniqueId();
            vue.ids[ETIQUETTE] = etiquette.getEntityId();
            vue.uuids[ETIQUETTE] = etiquette.getUniqueId();
            for (int bac = 0; bac < Chemin.BACS; bac++) {
                double[] p = monde(vue, geo.bacs().get(bac).etiquette());
                TextDisplay texte = nouveauBac(monde, new Location(monde, p[0], p[1], p[2]), settings);
                vue.bacs[bac] = texte;
                vue.ids[BAC + bac] = texte.getEntityId();
                vue.uuids[BAC + bac] = texte.getUniqueId();
            }
            vue.retrait = this.paquets.retrait(vue.ids);
            int[] etiquettes = new int[ENTITES - 1];
            System.arraycopy(vue.ids, ETIQUETTE, etiquettes, 0, etiquettes.length);
            vue.retraitEtiquettes = this.paquets.retrait(etiquettes);
            vue.retraitBille = this.paquets.retrait(vue.ids[BILLE]);
            double[] repos = monde(vue, geo.entree());
            vue.bx = repos[0];
            vue.by = repos[1];
            vue.bz = repos[2];
            this.paquets.changements(bille, vue.ids[BILLE]);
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
    private ItemDisplay nouvelleBille(World monde, Location lieu, Modele.CascadeDessinee geo, Settings settings) {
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
        bille.setTeleportDuration(glissement(settings));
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
     * Fil du serveur : un seul paquet groupé qui montre la bille quand elle l'est, l'étiquette et les multiplicateurs quand ils le
     * sont ; null quand la machine est fermée et au repos : il n'y a rien à montrer.
     */
    private Object apparition(Vue vue) {
        List<Object> paquets = new ArrayList<>(2 * ENTITES);
        if (vue.billeMontree) {
            paquets.addAll(this.paquets.apparition(vue.bille, vue.ids[BILLE], vue.uuids[BILLE], vue.bx, vue.by, vue.bz, 0f, 0f));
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
