package org.Cry_Legende.sHCasino.rendu;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Reperes;
import org.Cry_Legende.sHCasino.machines.Vecteur;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Firework;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.logging.Level;

/**
 * La fête d'une partie gagnée à la machine à sous, à la mesure du gain (config.yml, section fete) : les symboles gagnants
 * qui grossissent et brillent, le gain écrit en grand au-dessus de la machine qui compte jusqu'à sa valeur, des pièces qui
 * jaillissent du bac puis volent jusqu'au gagnant, des feux d'artifice, des particules et des sons. Tout est montré par
 * paquets aux joueurs proches au début de la fête (rien n'existe dans le monde), et retiré chez eux à la fin.
 *
 * <p>Un seul minuteur, qui n'existe que pendant qu'une fête ou une pièce est en route. Une nouvelle partie sur la machine
 * arrête la fête de ses symboles ({@link #arreterSymboles}) ; une nouvelle fête sur la machine remplace l'ancienne (son
 * bandeau part), ses pièces finissent leur vol. Fil du serveur. Une panne ne remonte jamais jusqu'au jeu : la partie est
 * déjà payée, la fête s'arrête et la console le dit une fois.
 *
 * <p>Pendant la rafale d'une Cascade, plusieurs billes se posent à quelques ticks d'écart sur la même machine ({@link Rafale}) :
 * une fête plus petite ne coupe pas une plus grande ; une tension se partage entre les billes qui la vivent (la plus haute la
 * tient, les autres la rejoignent sans la relancer, elle finit avec la dernière) ; les pièces qui volent à la fois sur une
 * machine sont comptées.
 */
public final class Fete {

    /** Le statut d'entité d'un feu d'artifice qui éclate. */
    private static final byte ECLATE = 17;
    /** Les ticks de l'apparition du bandeau : il grossit un peu trop, puis se pose à sa taille. */
    private static final int BANDEAU_MONTEE = 3;
    private static final float BANDEAU_DEPASSE = 1.12f;
    private static final int BANDEAU_SORTIE = 4;

    /** Les symboles d'une machine à sous dessinée, tels que la fête les fait pulser (fournis par {@link Affichage}). */
    public record Symboles(ItemDisplay[] entites, int[] ids, float[] echelles) {
    }

    /**
     * D'où une fête part quand le modèle n'est pas une machine à sous (la Cascade : le bac où la bille est tombée) : le point des
     * particules et des sons, d'où sortent les pièces (position du monde, en blocs) et le lacet de la machine, qui dit où est sa
     * façade.
     *
     * @param point  où se font les particules et les sons
     * @param sortie où les pièces jaillissent, {x, y, z} du monde
     * @param lacet  le lacet de la machine, en degrés
     */
    public record Lieu(Location point, double[] sortie, double lacet) {

        public Lieu {
            sortie = sortie.clone();
        }

        @Override
        public double[] sortie() {
            return this.sortie.clone();
        }
    }

    /**
     * Une fête de la rafale d'une Cascade : d'autres billes se posent à côté.
     *
     * @param proprietaireTension la bille de cette fête : seule sa tension s'arrête avec elle, celle d'une autre bille encore en
     *                            route continue
     * @param piecesMax           les pièces que la machine peut avoir en vol, toutes fêtes confondues
     */
    public record Rafale(Object proprietaireTension, int piecesMax) {
    }

    /** Une fête en route sur une machine. */
    private static final class EnCours {
        final long machine;
        final CleBloc bloc;
        final World monde;
        final Location point;
        final List<Player> spectateurs;
        final UUID gagnant;
        final Settings.Palier palier;
        final long gain;
        final long debut;
        /** Les symboles gagnants et leur entité ; null quand la machine n'est pas dessinée ou qu'une partie les a repris. */
        Symboles symboles;
        final int[] gagnants;
        TextDisplay bandeau;
        int bandeauId;
        UUID bandeauUuid;
        boolean bandeauMontre;
        final List<double[]> feux;
        final int pieces;
        final double[] bac;
        final double[] avant;
        final double sol;
        /** Les pièces que la machine peut avoir en vol, toutes fêtes confondues ; {@link Integer#MAX_VALUE} sans limite. */
        int piecesMax = Integer.MAX_VALUE;
        int piecesSorties;
        /** Le tick où cette fête n'a plus rien à faire (ses pièces volent à part). */
        int fin;
        /** Le titre du gagnant, montré au tick titreApresTicks du palier ; null une fois montré ou sans titre à attendre. */
        Runnable titre;

        EnCours(long machine, CleBloc bloc, World monde, Location point, List<Player> spectateurs, UUID gagnant,
                Settings.Palier palier, long gain, long debut, Symboles symboles, int[] gagnants, List<double[]> feux, double[] bac,
                double[] avant, double sol) {
            this.machine = machine;
            this.bloc = bloc;
            this.monde = monde;
            this.point = point;
            this.spectateurs = spectateurs;
            this.gagnant = gagnant;
            this.palier = palier;
            this.gain = gain;
            this.debut = debut;
            this.symboles = symboles;
            this.gagnants = gagnants;
            this.feux = feux;
            this.pieces = palier.pieces();
            this.bac = bac;
            this.avant = avant;
            this.sol = sol;
        }
    }

    /** Une pièce en route : son entité, ses places, à qui elle va. */
    private static final class PieceVolante {
        final long machine;
        final ItemDisplay entite;
        final int id;
        final UUID uuid;
        final List<Player> spectateurs;
        final UUID gagnant;
        final long debut;
        List<FeteCalculs.Place> places;
        int prochaine;
        /** Vrai une fois partie du sol vers le gagnant (ses places comptent alors depuis {@code debutVol}). */
        boolean enVol;
        long debutVol;
        /** Vrai quand elle s'efface au sol (gagnant parti) : retirée au tick {@code retraitAu}. */
        long retraitAu = -1;

        PieceVolante(long machine, ItemDisplay entite, List<Player> spectateurs, UUID gagnant, long debut, List<FeteCalculs.Place> places) {
            this.machine = machine;
            this.entite = entite;
            this.id = entite.getEntityId();
            this.uuid = entite.getUniqueId();
            this.spectateurs = spectateurs;
            this.gagnant = gagnant;
            this.debut = debut;
            this.places = places;
        }
    }

    private final SHCasino plugin;
    private final Spectateurs lesSpectateurs;
    /** Null quand le serveur n'a pas les paquets attendus : seuls les sons et les particules se font. */
    private final Paquets paquets;
    private final Affichage affichage;
    private final Map<Long, EnCours> fetes = new LinkedHashMap<>();

    /** Une tension en route sur une machine : ses deux premiers symboles qui brillent et les battements de cœur. */
    private static final class Tension {
        final long machine;
        final CleBloc bloc;
        final Location point;
        final List<Player> spectateurs;
        final Settings.PalierTension palier;
        final long debut;
        int duree;
        final List<Integer> battements;
        /** Les billes qui vivent cette tension (rafale de la Cascade) ; elle finit avec la dernière. Vide pour une machine à sous. */
        final Set<Object> proprietaires = new HashSet<>();
        int prochainBattement;
        /** Les deux premiers symboles ; null quand la machine n'est pas dessinée ou qu'ils ont repris leur repos. */
        Symboles symboles;

        Tension(long machine, CleBloc bloc, Location point, List<Player> spectateurs, Settings.PalierTension palier, long debut,
                int duree, List<Integer> battements, Symboles symboles) {
            this.machine = machine;
            this.bloc = bloc;
            this.point = point;
            this.spectateurs = spectateurs;
            this.palier = palier;
            this.debut = debut;
            this.duree = duree;
            this.battements = battements;
            this.symboles = symboles;
        }
    }

    private final Map<Long, Tension> tensions = new LinkedHashMap<>();
    /** Jusqu'à quand (millisecondes) l'animation que la fête ou la tension a lancée sur le modèle de chaque machine joue encore. */
    private final Map<Long, Long> animations = new HashMap<>();
    /** Les deux premiers rouleaux, ceux qui brillent pendant une tension. */
    private static final int[] DEUX_PREMIERS = {0, 1};
    private final List<PieceVolante> pieces = new ArrayList<>();
    private final Map<String, ItemStack> objets = new HashMap<>();
    private final SplittableRandom hasard = new SplittableRandom();
    private long horloge;
    private BukkitTask minuteur;
    private boolean arrete;
    private boolean panneSignalee;
    private boolean envoiSignale;

    public Fete(SHCasino plugin, Spectateurs spectateurs, Affichage affichage) {
        this.plugin = plugin;
        this.lesSpectateurs = spectateurs;
        this.affichage = affichage;
        this.paquets = affichage.paquets();
    }

    /**
     * La fête de ce gain sur cette machine, au palier atteint : particules et sons tout de suite, le reste en route. Une fête
     * encore en route sur la machine est remplacée (son bandeau part, ses pièces finissent leur vol).
     *
     * @param gagnant     le joueur qui a gagné (ses pièces volent vers lui s'il est là)
     * @param combinaison la combinaison tirée (trois:…, deux:…), qui dit quels symboles brillent
     */
    public void lancer(Machine machine, Modele modele, UUID gagnant, Settings.Palier palier, long gain, String combinaison) {
        lancer(machine, modele, gagnant, palier, gain, combinaison, null);
    }

    /**
     * Comme {@link #lancer(Machine, Modele, UUID, Settings.Palier, long, String)}, et la fête montre le titre du gagnant à
     * son tick {@code titreApresTicks} : les symboles qui brillent et la machine qui réagit se voient d'abord. Le titre
     * vient tout de suite quand la fête ne peut pas partir, et dès qu'elle finit si elle finit avant ; une nouvelle partie
     * sur la machine l'abandonne (il n'arrive pas pendant que les rouleaux tournent).
     *
     * @param titre ce qui montre le titre au gagnant ; null sans titre à attendre
     */
    public void lancer(Machine machine, Modele modele, UUID gagnant, Settings.Palier palier, long gain, String combinaison,
                       Runnable titre) {
        lancer(machine, modele, gagnant, palier, gain, combinaison, titre, null);
    }

    /**
     * Comme {@link #lancer(Machine, Modele, UUID, Settings.Palier, long, String, Runnable)}, avec le {@code lieu} d'où elle part
     * quand ce n'est pas celui d'une machine à sous (null : ses rouleaux et le bac de son modèle).
     */
    public void lancer(Machine machine, Modele modele, UUID gagnant, Settings.Palier palier, long gain, String combinaison,
                       Runnable titre, Lieu lieu) {
        lancer(machine, modele, gagnant, palier, gain, combinaison, titre, lieu, null);
    }

    /**
     * Comme {@link #lancer(Machine, Modele, UUID, Settings.Palier, long, String, Runnable, Lieu)}, pour une bille d'une rafale
     * ({@code rafale} non nulle) : seule la tension de cette bille s'arrête, une fête plus grande encore en route n'est pas coupée
     * (la nouvelle n'a alors ni bandeau, ni pièces, ni titre), et le titre d'une fête que la suivante remplace ne se montre pas :
     * celui de la suivante le remplace.
     */
    public void lancer(Machine machine, Modele modele, UUID gagnant, Settings.Palier palier, long gain, String combinaison,
                       Runnable titre, Lieu lieu, Rafale rafale) {
        FilPrincipal.verifier("fête d'une partie gagnée");
        if (this.arrete || machine.retiree()) {
            montrer(titre);
            return;
        }
        EnCours fete = null;
        try {
            // la tension qui a précédé ce gain s'arrête : la fête reprend les symboles à sa façon (en rafale, celle d'une autre
            // bille encore en route continue)
            if (rafale == null) {
                finirTension(machine.id(), true);
            } else {
                finirTension(machine.id(), true, rafale.proprietaireTension());
            }
            EnCours ancienne = this.fetes.get(machine.id());
            if (ancienne != null && rafale != null
                    && !FeteCalculs.feteRemplace(ancienne.palier.aPartirDeCentiemes(), palier.aPartirDeCentiemes())) {
                // une fête plus grande tient la scène : elle finit ce qu'elle a commencé
                return;
            }
            this.fetes.remove(machine.id());
            if (ancienne != null) {
                if (rafale != null) {
                    // la nouvelle fête a son titre : celui de l'ancienne ne vient pas le recouvrir
                    ancienne.titre = null;
                }
                finir(ancienne, true);
            }
            World monde = this.plugin.getServer().getWorld(machine.bloc().monde());
            if (monde == null) {
                montrer(titre);
                return;
            }
            Settings.Fete reglages = this.plugin.settings().fete();
            CleBloc bloc = machine.bloc();
            List<Player> spectateurs = List.copyOf(this.lesSpectateurs.proches(bloc, reglages.distance()));
            Location point;
            double[] bac;
            Vecteur avant;
            if (lieu != null) {
                point = lieu.point();
                avant = Reperes.devant(lieu.lacet());
                bac = lieu.sortie();
            } else {
                point = this.affichage.pointDesRouleaux(machine)
                        .orElseGet(() -> new Location(monde, bloc.x() + 0.5, bloc.y() + 1.2, bloc.z() + 0.5));
                double lacet = this.affichage.lacet(machine).orElse(0.0);
                avant = Reperes.devant(lacet);
                Vecteur bacModele = modele == null || modele.bac() == null ? null : Reperes.versMonde(modele.bac(), lacet);
                bac = bacModele != null
                        ? new double[]{bloc.x() + 0.5 + bacModele.x(), bloc.y() + bacModele.y(), bloc.z() + 0.5 + bacModele.z()}
                        : new double[]{point.getX() + avant.x() * 0.3, Math.max(bloc.y() + 0.3, point.getY() - 0.5), point.getZ() + avant.z() * 0.3};
            }
            double hauteurEtiquette = modele == null ? 1.5 : modele.etiquetteHauteur();
            List<double[]> feux = new ArrayList<>();
            double ecart = reglages.feux().ecart();
            for (int k = 0; k < palier.feux(); k++) {
                feux.add(new double[]{bloc.x() + 0.5 + (2 * this.hasard.nextDouble() - 1) * ecart,
                        bloc.y() + hauteurEtiquette + reglages.feux().hauteur() + this.hasard.nextDouble() * 0.5,
                        bloc.z() + 0.5 + (2 * this.hasard.nextDouble() - 1) * ecart});
            }
            Symboles symboles = palier.pulsations() > 0 || palier.lueur() != null ? this.affichage.symboles(machine).orElse(null) : null;
            fete = new EnCours(machine.id(), bloc, monde, point, spectateurs, gagnant, palier, gain, this.horloge, symboles,
                    FeteCalculs.rouleauxGagnants(combinaison), feux, bac, new double[]{avant.x(), 0, avant.z()}, bloc.y() + 0.05);
            fete.titre = titre;
            if (rafale != null) {
                fete.piecesMax = rafale.piecesMax();
            }
            fete.fin = fin(fete, reglages);
            animerLeModele(machine, modele, palier, fete.fin);
            particules(fete);
            if (this.paquets != null && palier.bandeau() > 0) {
                construireBandeau(fete, reglages, hauteurEtiquette);
            }
            this.fetes.put(machine.id(), fete);
            avancer(fete, 0);
            reveiller();
        } catch (RuntimeException e) {
            signaler("fête de la machine " + machine.id(), e);
            if (fete == null || this.fetes.get(machine.id()) != fete) {
                // la fête n'a pas pris le titre en charge : il vient tout de suite
                montrer(titre);
            }
        }
    }

    /** Montre ce titre (rien sans titre) ; une panne ne remonte pas jusqu'à la fête. */
    private void montrer(Runnable titre) {
        if (titre == null) {
            return;
        }
        try {
            titre.run();
        } catch (RuntimeException e) {
            signaler("titre du gagnant d'une fête", e);
        }
    }

    /**
     * Une partie repart sur la machine : ses symboles reprennent leur taille et perdent leur lueur tout de suite (les rouleaux
     * vont tourner) ; le bandeau, les pièces et les feux de la fête finissent.
     */
    public void arreterSymboles(Machine machine) {
        FilPrincipal.verifier("fin de la fête des symboles");
        EnCours fete = this.fetes.get(machine.id());
        if (fete != null) {
            // le titre de la partie d'avant n'arrive pas pendant que les rouleaux tournent
            fete.titre = null;
        }
        if (fete == null || fete.symboles == null) {
            return;
        }
        try {
            reposerSymboles(fete, false);
        } catch (RuntimeException e) {
            signaler("symboles de la machine " + machine.id() + " remis au repos", e);
        }
        fete.symboles = null;
    }

    /**
     * La tension d'une machine, de l'arrêt du deuxième rouleau à celui du troisième ({@code duree} ticks) : ses deux premiers
     * symboles brillent de la lueur du palier, le cœur bat de plus en plus vite près de la machine, et le modèle joue son
     * animation de tension (modeles.yml, animations-tension). Une tension encore en route sur la machine est remplacée.
     */
    public void tension(Machine machine, Modele modele, Settings.PalierTension palier, int duree) {
        tension(machine, modele, palier, duree, null);
    }

    /**
     * Comme {@link #tension(Machine, Modele, Settings.PalierTension, int)}, les battements de cœur entendus depuis ce {@code point}
     * du monde (la bille d'une Cascade) ; null : depuis les rouleaux de la machine à sous.
     */
    public void tension(Machine machine, Modele modele, Settings.PalierTension palier, int duree, Location lieu) {
        tension(machine, modele, palier, duree, lieu, null);
    }

    /**
     * Comme {@link #tension(Machine, Modele, Settings.PalierTension, int, Location)}, pour une bille d'une rafale
     * ({@code proprietaire} : la bille). Une seule tension à la fois sur la machine : une bille dont le palier est plus haut que
     * celui de la tension en cours la remplace (le cœur et l'animation du modèle repartent), une autre la rejoint sans la relancer,
     * et la tension finit quand toutes ses billes ont fini la leur ({@link #finirTension(long, boolean, Object)}).
     */
    public void tension(Machine machine, Modele modele, Settings.PalierTension palier, int duree, Location lieu, Object proprietaire) {
        FilPrincipal.verifier("tension d'une machine");
        if (this.arrete || machine.retiree() || palier == null) {
            return;
        }
        try {
            Tension enCours = this.tensions.get(machine.id());
            Set<Object> billes = new HashSet<>();
            if (proprietaire != null && enCours != null && !enCours.proprietaires.isEmpty()) {
                if (!FeteCalculs.tensionRemplace(enCours.palier.aPartirDeCentiemes(), palier.aPartirDeCentiemes())) {
                    enCours.proprietaires.add(proprietaire);
                    // elle ne s'éteint pas avant la fin de l'attente de cette bille non plus
                    enCours.duree = Math.max(enCours.duree, (int) (this.horloge - enCours.debut) + Math.max(1, duree));
                    return;
                }
                billes.addAll(enCours.proprietaires);
            }
            if (proprietaire != null) {
                billes.add(proprietaire);
            }
            finirTension(machine.id(), true);
            World monde = this.plugin.getServer().getWorld(machine.bloc().monde());
            if (monde == null) {
                return;
            }
            CleBloc bloc = machine.bloc();
            List<Player> spectateurs = List.copyOf(this.lesSpectateurs.proches(bloc, this.plugin.settings().fete().distance()));
            Location point = lieu != null ? lieu : this.affichage.pointDesRouleaux(machine)
                    .orElseGet(() -> new Location(monde, bloc.x() + 0.5, bloc.y() + 1.2, bloc.z() + 0.5));
            Symboles symboles = palier.lueur() != null ? this.affichage.symboles(machine).orElse(null) : null;
            Tension tension = new Tension(machine.id(), bloc, point, spectateurs, palier, this.horloge, Math.max(1, duree),
                    FeteCalculs.battements(palier.battementDebutTicks(), palier.battementFinTicks(), Math.max(1, duree)), symboles);
            tension.proprietaires.addAll(billes);
            this.tensions.put(machine.id(), tension);
            if (symboles != null && this.paquets != null) {
                List<Object> paquetsLueur = new ArrayList<>(2);
                for (int r : DEUX_PREMIERS) {
                    ItemDisplay entite = symboles.entites()[r];
                    entite.setGlowColorOverride(Color.fromRGB(palier.lueur()));
                    entite.setGlowing(true);
                    Object changements = this.paquets.changements(entite, symboles.ids()[r]);
                    if (changements != null) {
                        paquetsLueur.add(changements);
                    }
                }
                if (!paquetsLueur.isEmpty()) {
                    envoyer(spectateurs, paquetsLueur.size() == 1 ? paquetsLueur.getFirst() : this.paquets.groupe(paquetsLueur));
                }
            }
            String animation = modele == null ? null : modele.animationsTension().get(palier.id());
            if (animation != null) {
                noterAnimation(machine.id(), Math.max(1, duree));
                org.Cry_Legende.sHCasino.bdc.Animation.nommee(machine.bloc(), modele.id(), animation,
                        cle -> this.plugin.getLogger().warning(this.plugin.messages().brut(cle, Map.of("modele", modele.id(),
                                "animation", animation))),
                        e -> this.plugin.getLogger().log(Level.WARNING, "animation de tension « " + animation + " » de " + modele.id()
                                + " pas jouée par BlockDisplayCreator, la tension se fait sans (signalé une seule fois)", e));
            }
            avancerTension(tension, 0);
            reveiller();
        } catch (RuntimeException e) {
            signaler("tension de la machine " + machine.id(), e);
        }
    }

    /**
     * Une bille de la rafale a fini sa tension (elle est posée) : la tension de la machine s'arrête seulement quand plus aucune
     * bille ne la vit. {@code proprietaire} null : elle s'arrête tout de suite, comme {@link #finirTension(long, boolean)}.
     */
    public void finirTension(long machine, boolean reposer, Object proprietaire) {
        FilPrincipal.verifier("fin de la tension d'une machine");
        Tension tension = this.tensions.get(machine);
        if (tension != null && proprietaire != null) {
            tension.proprietaires.remove(proprietaire);
            if (!tension.proprietaires.isEmpty()) {
                return;
            }
        }
        finirTension(machine, reposer);
    }

    /**
     * La tension de cette machine s'arrête. {@code reposer} : ses deux premiers symboles perdent leur lueur, pour tous ceux qui
     * ont le chunk (une fête qui suit les reprend aussitôt). Rien quand la machine n'est pas en tension.
     */
    public void finirTension(long machine, boolean reposer) {
        FilPrincipal.verifier("fin de la tension d'une machine");
        Tension tension = this.tensions.remove(machine);
        if (tension == null || !reposer || tension.symboles == null || this.paquets == null) {
            return;
        }
        try {
            List<Object> paquetsRepos = new ArrayList<>(2);
            for (int r : DEUX_PREMIERS) {
                ItemDisplay entite = tension.symboles.entites()[r];
                entite.setGlowing(false);
                entite.setGlowColorOverride(null);
                paquetsRepos.add(this.paquets.donnees(entite, tension.symboles.ids()[r]));
            }
            Object paquet = this.paquets.groupe(paquetsRepos);
            for (Player joueur : this.lesSpectateurs.duChunk(tension.bloc)) {
                envoyer(joueur, paquet);
            }
            this.affichage.apparitionARefaire(machine);
        } catch (RuntimeException e) {
            signaler("fin de la tension de la machine " + machine, e);
        }
    }

    /** Les battements dus à ce tick ; une tension qui dure bien au-delà de son troisième rouleau s'arrête d'elle-même. */
    private void avancerTension(Tension tension, int t) {
        while (tension.prochainBattement < tension.battements.size() && tension.battements.get(tension.prochainBattement) <= t) {
            tension.prochainBattement++;
            Settings.Son son = this.plugin.settings().tension().battement();
            for (Player spectateur : tension.spectateurs) {
                if (spectateur.isOnline()) {
                    this.plugin.sons().jouer(spectateur, tension.point, son, null, "tension.battement");
                }
            }
        }
    }

    /**
     * Vrai quand l'animation d'une fête ou d'une tension joue encore sur le modèle de cette machine : une animation de clic qui
     * partirait alors la couperait (BDC ne joue qu'une animation à la fois sur un modèle).
     */
    public boolean animationEnCours(long machine) {
        FilPrincipal.verifier("animation d'une fête");
        Long fin = this.animations.get(machine);
        return fin != null && System.currentTimeMillis() < fin;
    }

    /** Une autre animation (celle du clic) a pris la place de celle de la fête ou de la tension sur ce modèle. */
    public void animationRemplacee(long machine) {
        FilPrincipal.verifier("animation d'une fête");
        this.animations.remove(machine);
    }

    private void noterAnimation(long machine, int ticks) {
        this.animations.put(machine, System.currentTimeMillis() + ticks * 50L);
    }

    /** La machine s'en va : sa fête et ses pièces partent tout de suite de chez ceux qui les voyaient. */
    public void retirer(Machine machine) {
        FilPrincipal.verifier("retrait de la fête d'une machine");
        this.animations.remove(machine.id());
        this.tensions.remove(machine.id());
        EnCours fete = this.fetes.remove(machine.id());
        if (fete != null) {
            fete.symboles = null;
            finir(fete, true);
        }
        Iterator<PieceVolante> toutes = this.pieces.iterator();
        while (toutes.hasNext()) {
            PieceVolante piece = toutes.next();
            if (piece.machine == machine.id()) {
                envoyer(piece.spectateurs, retrait(piece.id));
                toutes.remove();
            }
        }
        dormirSiRienNeBouge();
    }

    /** Arrêt du plugin : chaque bandeau et chaque pièce partent de chez ceux qui les voyaient, plus rien ne se fait. */
    public void arreter() {
        FilPrincipal.verifier("arrêt des fêtes");
        this.arrete = true;
        this.animations.clear();
        this.tensions.clear();
        for (EnCours fete : List.copyOf(this.fetes.values())) {
            finir(fete, true);
        }
        this.fetes.clear();
        for (PieceVolante piece : this.pieces) {
            envoyer(piece.spectateurs, retrait(piece.id));
        }
        this.pieces.clear();
        dormirSiRienNeBouge();
    }

    /** L'animation BDC du palier sur le modèle (modeles.yml, animations-fete) ; rien quand le modèle n'en a pas pour ce palier. */
    private void animerLeModele(Machine machine, Modele modele, Settings.Palier palier, int ticks) {
        String animation = modele == null ? null : modele.animationsFete().get(palier.id());
        if (animation == null) {
            return;
        }
        noterAnimation(machine.id(), ticks);
        org.Cry_Legende.sHCasino.bdc.Animation.nommee(machine.bloc(), modele.id(), animation,
                cle -> this.plugin.getLogger().warning(this.plugin.messages().brut(cle, Map.of("modele", modele.id(), "animation", animation))),
                e -> this.plugin.getLogger().log(Level.WARNING, "animation de fête « " + animation + " » de " + modele.id()
                        + " pas jouée par BlockDisplayCreator, la fête se fait sans (signalé une seule fois)", e));
    }

    // --- le minuteur -------------------------------------------------------------------------------------------------

    private void reveiller() {
        if (this.minuteur != null || (this.fetes.isEmpty() && this.pieces.isEmpty() && this.tensions.isEmpty())) {
            return;
        }
        try {
            this.minuteur = this.plugin.getServer().getScheduler().runTaskTimer(this.plugin, this::tick, 1, 1);
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête : plus rien ne se fête
            this.fetes.clear();
            this.pieces.clear();
        }
    }

    private void dormirSiRienNeBouge() {
        if (this.fetes.isEmpty() && this.pieces.isEmpty() && this.tensions.isEmpty() && this.minuteur != null) {
            this.minuteur.cancel();
            this.minuteur = null;
        }
    }

    private void tick() {
        this.horloge++;
        for (Tension tension : List.copyOf(this.tensions.values())) {
            if (this.tensions.get(tension.machine) != tension) {
                continue;
            }
            int t = (int) (this.horloge - tension.debut);
            try {
                avancerTension(tension, t);
            } catch (RuntimeException e) {
                signaler("tension de la machine " + tension.machine, e);
                finirTension(tension.machine, true);
                continue;
            }
            if (t > tension.duree + 60) {
                // aucune fin de partie n'est venue la reprendre (partie perdue en route) : elle s'éteint d'elle-même
                finirTension(tension.machine, true);
            }
        }
        for (EnCours fete : List.copyOf(this.fetes.values())) {
            if (this.fetes.get(fete.machine) != fete) {
                continue;
            }
            int t = (int) (this.horloge - fete.debut);
            try {
                avancer(fete, t);
            } catch (RuntimeException e) {
                signaler("fête de la machine " + fete.machine, e);
                this.fetes.remove(fete.machine);
                finir(fete, true);
                continue;
            }
            if (t >= fete.fin) {
                this.fetes.remove(fete.machine);
                finir(fete, false);
            }
        }
        try {
            avancerPieces();
        } catch (RuntimeException e) {
            signaler("pièces des fêtes", e);
            for (PieceVolante piece : this.pieces) {
                envoyer(piece.spectateurs, retrait(piece.id));
            }
            this.pieces.clear();
        }
        dormirSiRienNeBouge();
    }

    /** Le dernier tick où cette fête a quelque chose à faire. */
    private static int fin(EnCours fete, Settings.Fete reglages) {
        Settings.Palier palier = fete.palier;
        int fin = FeteCalculs.finPulsations(palier.pulsations(), reglages.pulsationTicks());
        for (Settings.SonDate son : palier.sons()) {
            fin = Math.max(fin, son.tick());
        }
        if (palier.feux() > 0) {
            fin = Math.max(fin, (palier.feux() - 1) * reglages.feux().ecartTicks());
        }
        if (palier.pieces() > 0) {
            fin = Math.max(fin, reglages.pieces().etalementTicks());
        }
        if (palier.bandeau() > 0) {
            fin = Math.max(fin, finDuBandeau(palier, reglages) + BANDEAU_SORTIE);
        }
        return fin;
    }

    /** Le tick où le bandeau commence à partir : son apparition, son compte, sa tenue. */
    private static int finDuBandeau(Settings.Palier palier, Settings.Fete reglages) {
        return 1 + Math.max(BANDEAU_MONTEE * 2, palier.compteurTicks()) + reglages.bandeau().tenueTicks();
    }

    /** Ce que la fête fait à son tick {@code t} : sons, feux, pièces qui sortent, pulsations et bandeau. */
    private void avancer(EnCours fete, int t) {
        Settings.Fete reglages = this.plugin.settings().fete();
        Settings.Palier palier = fete.palier;
        for (Settings.SonDate son : palier.sons()) {
            if (son.tick() == t) {
                for (Player spectateur : fete.spectateurs) {
                    if (spectateur.isOnline()) {
                        this.plugin.sons().jouer(spectateur, fete.point, son.son(), null, "fete.paliers." + palier.id() + ".sons");
                    }
                }
            }
        }
        for (int k = 0; k < fete.feux.size(); k++) {
            if (k * reglages.feux().ecartTicks() == t) {
                feu(fete, fete.feux.get(k), reglages.feux());
            }
        }
        while (fete.piecesSorties < fete.pieces
                && FeteCalculs.sortie(fete.piecesSorties, fete.pieces, reglages.pieces().etalementTicks()) <= t) {
            sortirPiece(fete, reglages.pieces());
            fete.piecesSorties++;
        }
        if (fete.titre != null && t >= palier.titreApresTicks()) {
            Runnable titre = fete.titre;
            fete.titre = null;
            montrer(titre);
        }
        if (this.paquets == null) {
            return;
        }
        List<Object> paquetsDuTick = new ArrayList<>(4);
        pulser(fete, t, reglages, paquetsDuTick);
        bandeau(fete, t, reglages, paquetsDuTick);
        if (!paquetsDuTick.isEmpty()) {
            envoyer(fete.spectateurs, paquetsDuTick.size() == 1 ? paquetsDuTick.getFirst() : this.paquets.groupe(paquetsDuTick));
        }
    }

    // --- les symboles --------------------------------------------------------------------------------------------------

    private void pulser(EnCours fete, int t, Settings.Fete reglages, List<Object> paquetsDuTick) {
        Symboles symboles = fete.symboles;
        if (symboles == null || fete.gagnants.length == 0) {
            return;
        }
        int periode = reglages.pulsationTicks();
        int montee = Math.max(1, periode / 2);
        if (t >= FeteCalculs.finPulsations(fete.palier.pulsations(), periode)) {
            // les pulsations sont finies : la lueur s'éteint, et tous ceux qui ont le chunk reçoivent les symboles au repos
            reposerSymboles(fete, true);
            fete.symboles = null;
            return;
        }
        for (int[] moment : FeteCalculs.pulsations(fete.palier.pulsations(), periode)) {
            if (moment[0] != t) {
                continue;
            }
            boolean grossir = moment[1] == 1;
            for (int r : fete.gagnants) {
                ItemDisplay entite = symboles.entites()[r];
                float e = symboles.echelles()[r] * (grossir ? (float) reglages.pulsationEchelle() : 1f);
                Transformation actuelle = entite.getTransformation();
                entite.setTransformation(new Transformation(actuelle.getTranslation(), actuelle.getLeftRotation(),
                        new Vector3f(e, e, e), actuelle.getRightRotation()));
                entite.setInterpolationDelay(0);
                entite.setInterpolationDuration(grossir ? montee : Math.max(1, periode - montee));
                if (grossir && t == 0 && fete.palier.lueur() != null) {
                    entite.setGlowColorOverride(Color.fromRGB(fete.palier.lueur()));
                    entite.setGlowing(true);
                }
                Object changements = this.paquets.changements(entite, symboles.ids()[r]);
                if (changements != null) {
                    paquetsDuTick.add(changements);
                }
            }
        }
    }

    /**
     * Les symboles gagnants reprennent leur taille et perdent leur lueur. {@code fin} : la fête est finie, tous ceux qui ont
     * le chunk reçoivent les symboles au repos et la vue refait son apparition ; sinon (une partie repart) seuls les
     * spectateurs de la fête les reçoivent.
     */
    private void reposerSymboles(EnCours fete, boolean fin) {
        Symboles symboles = fete.symboles;
        if (symboles == null || this.paquets == null) {
            return;
        }
        List<Object> paquetsRepos = new ArrayList<>(fete.gagnants.length);
        for (int r : fete.gagnants) {
            ItemDisplay entite = symboles.entites()[r];
            float e = symboles.echelles()[r];
            Transformation actuelle = entite.getTransformation();
            entite.setTransformation(new Transformation(actuelle.getTranslation(), actuelle.getLeftRotation(), new Vector3f(e, e, e),
                    actuelle.getRightRotation()));
            entite.setInterpolationDelay(0);
            entite.setInterpolationDuration(0);
            entite.setGlowing(false);
            entite.setGlowColorOverride(null);
            paquetsRepos.add(this.paquets.donnees(entite, symboles.ids()[r]));
        }
        if (paquetsRepos.isEmpty()) {
            return;
        }
        Object paquet = this.paquets.groupe(paquetsRepos);
        if (fin) {
            for (Player joueur : this.lesSpectateurs.duChunk(fete.bloc)) {
                envoyer(joueur, paquet);
            }
            this.affichage.apparitionARefaire(fete.machine);
        } else {
            envoyer(fete.spectateurs, paquet);
        }
    }

    // --- le bandeau ------------------------------------------------------------------------------------------------------

    private void construireBandeau(EnCours fete, Settings.Fete reglages, double hauteurEtiquette) {
        Location lieu = new Location(fete.monde, fete.bloc.x() + 0.5, fete.bloc.y() + hauteurEtiquette + reglages.bandeau().hauteur(),
                fete.bloc.z() + 0.5);
        TextDisplay bandeau = fete.monde.createEntity(lieu, TextDisplay.class);
        bandeau.setBillboard(Display.Billboard.CENTER);
        bandeau.setAlignment(TextDisplay.TextAlignment.CENTER);
        bandeau.setShadowed(true);
        bandeau.setDefaultBackground(false);
        bandeau.setBackgroundColor(Color.fromARGB(reglages.bandeau().fond()));
        bandeau.setSeeThrough(false);
        bandeau.setBrightness(new Display.Brightness(15, 15));
        bandeau.setViewRange(reglages.distance() / 64f);
        bandeau.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0, 0, 0), new Quaternionf()));
        bandeau.setInterpolationDelay(0);
        bandeau.setInterpolationDuration(0);
        bandeau.text(texteBandeau(fete, 0));
        fete.bandeau = bandeau;
        fete.bandeauId = bandeau.getEntityId();
        fete.bandeauUuid = bandeau.getUniqueId();
        List<Object> apparition = this.paquets.apparition(bandeau, fete.bandeauId, fete.bandeauUuid, lieu.getX(), lieu.getY(),
                lieu.getZ(), 0f, 0f);
        // l'apparition porte tout : les changements suivants ne seront que ceux du bandeau qui vit
        this.paquets.changements(bandeau, fete.bandeauId);
        envoyer(fete.spectateurs, this.paquets.groupe(apparition));
        fete.bandeauMontre = true;
    }

    private void bandeau(EnCours fete, int t, Settings.Fete reglages, List<Object> paquetsDuTick) {
        TextDisplay bandeau = fete.bandeau;
        if (bandeau == null || !fete.bandeauMontre) {
            return;
        }
        Settings.Palier palier = fete.palier;
        float taille = (float) palier.bandeau();
        int depart = finDuBandeau(palier, reglages);
        boolean change = false;
        if (t == 1) {
            echelle(bandeau, taille * BANDEAU_DEPASSE, BANDEAU_MONTEE);
            change = true;
        } else if (t == 1 + BANDEAU_MONTEE) {
            echelle(bandeau, taille, BANDEAU_MONTEE);
            change = true;
        } else if (t == depart) {
            echelle(bandeau, 0, BANDEAU_SORTIE);
            change = true;
        } else if (t >= depart + BANDEAU_SORTIE) {
            envoyer(fete.spectateurs, retrait(fete.bandeauId));
            fete.bandeauMontre = false;
            return;
        }
        int pas = reglages.compteur().pasTicks();
        int ecoule = t - 1;
        if (ecoule >= 0 && ecoule <= palier.compteurTicks() && (ecoule % pas == 0 || ecoule == palier.compteurTicks())) {
            bandeau.text(texteBandeau(fete, FeteCalculs.compte(fete.gain, ecoule, palier.compteurTicks())));
            change = true;
            if (palier.compteurTicks() > 0) {
                Player gagnant = this.plugin.getServer().getPlayer(fete.gagnant);
                Settings.Son son = reglages.compteur().son();
                if (gagnant != null) {
                    this.plugin.sons().jouer(gagnant, fete.point, son,
                            FeteCalculs.hauteurDuPas(son.hauteur(), reglages.compteur().hauteurFin(), ecoule, palier.compteurTicks()),
                            "fete.compteur.son");
                }
            }
        }
        if (change) {
            Object changements = this.paquets.changements(bandeau, fete.bandeauId);
            if (changements != null) {
                paquetsDuTick.add(changements);
            }
        }
    }

    private static void echelle(TextDisplay bandeau, float e, int ticks) {
        bandeau.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(e, e, e), new Quaternionf()));
        bandeau.setInterpolationDelay(0);
        bandeau.setInterpolationDuration(ticks);
    }

    /** Le texte du bandeau : la ligne du palier (fete.bandeau.&lt;palier&gt;, rien quand elle est vide) et le gain compté. */
    private Component texteBandeau(EnCours fete, long montre) {
        Messages messages = this.plugin.messages();
        List<Component> lignes = new ArrayList<>(2);
        String cle = "fete.bandeau." + fete.palier.id();
        if (!messages.brut(cle, Map.of()).isEmpty()) {
            lignes.add(messages.texte(cle, Map.of()));
        }
        lignes.add(messages.texte("fete.bandeau.gain", Map.of("gain", Prix.ecrireInsecable(montre))));
        return Component.join(JoinConfiguration.newlines(), lignes);
    }

    // --- les feux et les particules ----------------------------------------------------------------------------------

    private void feu(EnCours fete, double[] ou, Settings.Feux reglages) {
        Location lieu = new Location(fete.monde, ou[0], ou[1], ou[2]);
        if (this.paquets == null || !this.paquets.evenements()) {
            // sans le paquet de l'éclat : des étincelles et le bruit d'un feu
            for (Player spectateur : fete.spectateurs) {
                if (spectateur.isOnline()) {
                    spectateur.spawnParticle(Particle.FIREWORK, lieu, 40, 0.3, 0.3, 0.3, 0.15);
                    spectateur.playSound(lieu, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, SoundCategory.MASTER, 1f, 1f);
                }
            }
            return;
        }
        Firework feu = fete.monde.createEntity(lieu, Firework.class);
        FireworkMeta meta = feu.getFireworkMeta();
        FireworkEffect.Builder effet = FireworkEffect.builder().with(FireworkEffect.Type.valueOf(reglages.forme()))
                .trail(reglages.traine()).flicker(reglages.scintillement());
        for (int couleur : reglages.couleurs()) {
            effet.withColor(Color.fromRGB(couleur));
        }
        for (int couleur : reglages.fondus()) {
            effet.withFade(Color.fromRGB(couleur));
        }
        meta.clearEffects();
        meta.addEffect(effet.build());
        meta.setPower(0);
        feu.setFireworkMeta(meta);
        int id = feu.getEntityId();
        List<Object> paquetsFeu = new ArrayList<>(this.paquets.apparition(feu, id, feu.getUniqueId(), ou[0], ou[1], ou[2], 0f, 0f));
        paquetsFeu.add(this.paquets.evenement(feu, ECLATE));
        paquetsFeu.add(this.paquets.retrait(id));
        envoyer(fete.spectateurs, this.paquets.groupe(paquetsFeu));
    }

    private void particules(EnCours fete) {
        for (Settings.Particules p : fete.palier.particules()) {
            Particle particule = Particle.valueOf(p.nom());
            for (Player spectateur : fete.spectateurs) {
                if (spectateur.isOnline()) {
                    spectateur.spawnParticle(particule, fete.point, p.nombre(), p.ecartX(), p.ecartY(), p.ecartZ(), p.vitesse());
                }
            }
        }
    }

    // --- les pièces ------------------------------------------------------------------------------------------------------

    private void sortirPiece(EnCours fete, Settings.Pieces reglages) {
        if (this.paquets == null || !this.paquets.deplacements()) {
            return;
        }
        if (fete.piecesMax != Integer.MAX_VALUE && FeteCalculs.piecesAutorisees(1, piecesEnVol(fete.machine), fete.piecesMax) == 0) {
            // la machine a déjà toutes les pièces permises en vol (rafale) : celle-ci ne sort pas
            return;
        }
        List<FeteCalculs.Place> places = FeteCalculs.saut(fete.bac, fete.avant, fete.sol, reglages, FeteCalculs.Tirage.de(this.hasard));
        FeteCalculs.Place depart = places.getFirst();
        ItemDisplay entite = fete.monde.createEntity(new Location(fete.monde, depart.x(), depart.y(), depart.z(), depart.yaw(),
                depart.pitch()), ItemDisplay.class);
        entite.setItemStack(objet(reglages.objet()));
        entite.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        entite.setBillboard(Display.Billboard.FIXED);
        float e = (float) reglages.taille();
        entite.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(e, e, e), new Quaternionf()));
        entite.setTeleportDuration(reglages.pasTicks());
        entite.setInterpolationDelay(0);
        entite.setInterpolationDuration(0);
        entite.setViewRange(this.plugin.settings().fete().distance() / 64f);
        PieceVolante piece = new PieceVolante(fete.machine, entite, fete.spectateurs, fete.gagnant, this.horloge, places);
        List<Object> apparition = this.paquets.apparition(entite, piece.id, piece.uuid, depart.x(), depart.y(), depart.z(),
                depart.yaw(), depart.pitch());
        this.paquets.changements(entite, piece.id);
        envoyer(piece.spectateurs, this.paquets.groupe(apparition));
        piece.prochaine = 1;
        this.pieces.add(piece);
    }

    /** Les pièces de fête que cette machine a en vol (toutes ses fêtes). */
    private int piecesEnVol(long machine) {
        int n = 0;
        for (PieceVolante piece : this.pieces) {
            if (piece.machine == machine) {
                n++;
            }
        }
        return n;
    }

    /** Chaque pièce montre ses places dues ; celles arrivées au gagnant partent (avec un son par tick au plus). */
    private void avancerPieces() {
        if (this.pieces.isEmpty()) {
            return;
        }
        Settings.Fete reglages = this.plugin.settings().fete();
        Map<List<Player>, List<Object>> parSpectateurs = new LinkedHashMap<>();
        Map<UUID, Boolean> sonne = new HashMap<>();
        Iterator<PieceVolante> toutes = this.pieces.iterator();
        while (toutes.hasNext()) {
            PieceVolante piece = toutes.next();
            List<Object> paquetsPiece = parSpectateurs.computeIfAbsent(piece.spectateurs, s -> new ArrayList<>());
            if (piece.retraitAu >= 0) {
                if (this.horloge >= piece.retraitAu) {
                    paquetsPiece.add(retrait(piece.id));
                    toutes.remove();
                }
                continue;
            }
            long t = this.horloge - (piece.enVol ? piece.debutVol : piece.debut);
            while (piece.prochaine < piece.places.size() && piece.places.get(piece.prochaine).tick() <= t) {
                FeteCalculs.Place place = piece.places.get(piece.prochaine++);
                paquetsPiece.add(this.paquets.deplacement(piece.id, place.x(), place.y(), place.z(), place.yaw(), place.pitch()));
            }
            if (piece.prochaine < piece.places.size()) {
                continue;
            }
            if (piece.enVol) {
                // arrivée au gagnant : elle part, il l'entend
                paquetsPiece.add(retrait(piece.id));
                toutes.remove();
                Player gagnant = this.plugin.getServer().getPlayer(piece.gagnant);
                if (gagnant != null && sonne.putIfAbsent(piece.gagnant, true) == null) {
                    Settings.Son son = reglages.pieces().son();
                    float hauteur = (float) Math.min(2, Math.max(0.5, son.hauteur() * (0.85 + 0.6 * this.hasard.nextDouble())));
                    this.plugin.sons().jouer(gagnant, gagnant.getLocation(), son, hauteur, "fete.pieces.son");
                }
                continue;
            }
            // posée : elle vole vers le gagnant s'il est là, sinon elle s'efface au sol
            FeteCalculs.Place sol = piece.places.getLast();
            Player gagnant = this.plugin.getServer().getPlayer(piece.gagnant);
            if (gagnant != null && gagnant.getWorld().equals(piece.entite.getWorld())
                    && gagnant.getLocation().distanceSquared(new Location(gagnant.getWorld(), sol.x(), sol.y(), sol.z()))
                    <= (double) reglages.distance() * reglages.distance()) {
                Location l = gagnant.getLocation();
                piece.places = FeteCalculs.vol(sol, new double[]{l.getX(), l.getY() + FeteCalculs.CIBLE_HAUTEUR, l.getZ()},
                        reglages.pieces());
                piece.prochaine = 0;
                piece.enVol = true;
                piece.debutVol = this.horloge;
            } else {
                Transformation actuelle = piece.entite.getTransformation();
                piece.entite.setTransformation(new Transformation(actuelle.getTranslation(), actuelle.getLeftRotation(),
                        new Vector3f(0, 0, 0), actuelle.getRightRotation()));
                piece.entite.setInterpolationDelay(0);
                piece.entite.setInterpolationDuration(BANDEAU_SORTIE);
                Object changements = this.paquets.changements(piece.entite, piece.id);
                if (changements != null) {
                    paquetsPiece.add(changements);
                }
                piece.retraitAu = this.horloge + BANDEAU_SORTIE;
            }
        }
        for (Map.Entry<List<Player>, List<Object>> groupe : parSpectateurs.entrySet()) {
            List<Object> paquetsGroupe = groupe.getValue();
            if (!paquetsGroupe.isEmpty()) {
                envoyer(groupe.getKey(), paquetsGroupe.size() == 1 ? paquetsGroupe.getFirst() : this.paquets.groupe(paquetsGroupe));
            }
        }
    }

    private ItemStack objet(String nom) {
        ItemStack connu = this.objets.get(nom);
        if (connu == null) {
            try {
                connu = this.plugin.getServer().getItemFactory().createItemStack(nom);
            } catch (IllegalArgumentException e) {
                connu = new ItemStack(Material.GOLD_NUGGET);
                this.plugin.getLogger().warning("fete.pieces.objet écrit « " + nom + " », que ce serveur ne connaît pas : une pépite le remplace");
            }
            this.objets.put(nom, connu);
        }
        return connu;
    }

    // --- outils ----------------------------------------------------------------------------------------------------------

    /**
     * La fin d'une fête : son bandeau part de chez ses spectateurs s'il est encore là ; ses symboles reprennent leur repos
     * s'ils sont encore à elle. {@code coupee} : arrêtée avant son terme (remplacée, machine partie, plugin arrêté).
     */
    private void finir(EnCours fete, boolean coupee) {
        if (fete.titre != null) {
            // la fête finit avant le tick de son titre (titre-apres-ticks au-delà de la fête, machine retirée) : il vient ici
            Runnable titre = fete.titre;
            fete.titre = null;
            montrer(titre);
        }
        try {
            if (fete.bandeau != null && fete.bandeauMontre) {
                envoyer(fete.spectateurs, retrait(fete.bandeauId));
                fete.bandeauMontre = false;
            }
            if (fete.symboles != null) {
                reposerSymboles(fete, !coupee || !this.arrete);
                fete.symboles = null;
            }
        } catch (RuntimeException e) {
            signaler("fin de la fête de la machine " + fete.machine, e);
        }
    }

    private Object retrait(int id) {
        return this.paquets == null ? null : this.paquets.retrait(id);
    }

    private void envoyer(List<Player> joueurs, Object paquet) {
        if (paquet == null) {
            return;
        }
        for (Player joueur : joueurs) {
            envoyer(joueur, paquet);
        }
    }

    private void envoyer(Player joueur, Object paquet) {
        if (paquet == null || this.paquets == null || !joueur.isOnline()) {
            return;
        }
        try {
            this.paquets.envoyer(joueur, paquet);
        } catch (RuntimeException e) {
            if (!this.envoiSignale) {
                this.envoiSignale = true;
                this.plugin.getLogger().log(Level.WARNING, "fête pas envoyée à " + joueur.getName() + " (signalé une seule fois)", e);
            }
        }
    }

    private void signaler(String quoi, RuntimeException e) {
        if (!this.panneSignalee) {
            this.panneSignalee = true;
            this.plugin.getLogger().log(Level.WARNING, quoi + " pas faite en entier, la partie est payée quand même (signalé une seule fois)", e);
        }
    }
}
