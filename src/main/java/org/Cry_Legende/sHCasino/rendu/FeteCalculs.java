package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.Settings;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * Les calculs de la fête d'une partie gagnée, sans serveur : le saut d'une pièce et son vol jusqu'au gagnant, le gain qui
 * compte sur le bandeau, le rythme des pulsations des symboles gagnants. Positions en blocs dans le monde, temps en ticks
 * comptés depuis le début de ce qu'ils décrivent.
 */
final class FeteCalculs {

    private FeteCalculs() {
    }

    /** Une place d'une pièce : son tick, sa position, sa rotation (le client glisse de l'une à la suivante). */
    record Place(int tick, double x, double y, double z, float yaw, float pitch) {
    }

    /** Ce qu'une pièce tire au hasard à sa sortie, entre 0 et 1 (élan, écart, montée, pose) et sa rotation de départ. */
    record Tirage(double elan, double ecart, double montee, double pose, float yaw, float sensTangage) {

        static Tirage de(RandomGenerator hasard) {
            return new Tirage(hasard.nextDouble(), hasard.nextDouble(), hasard.nextDouble(), hasard.nextDouble(),
                    (float) (hasard.nextDouble() * 360), hasard.nextBoolean() ? 1f : -1f);
        }
    }

    /** Degrés que tourne une pièce en l'air à chaque tick. */
    static final float TOUR_PAR_TICK = 38f;
    /** Tangage d'une pièce en l'air : assez penchée pour montrer sa face en tournant. */
    static final float TANGAGE_VOL = 25f;
    /** Tangage d'une pièce posée : à plat sur le sol. */
    static final float TANGAGE_SOL = 90f;
    /** Hauteur au-dessus des pieds du gagnant où arrivent les pièces : son ventre. */
    static final double CIBLE_HAUTEUR = 0.9;
    /** Hauteur de la petite bosse du vol vers le gagnant, en blocs. */
    static final double BOSSE = 0.35;

    /**
     * Le saut d'une pièce, de la sortie du bac jusqu'au sol, puis sa pose : une place tous les {@code pas-ticks}, la dernière
     * au tick exact du sol, puis la même place tant qu'elle attend. La pesanteur est choisie pour que chaque pièce touche le
     * sol au bout de {@code saut-ticks}, quelle que soit sa montée.
     *
     * @param depart  la sortie du bac
     * @param avant   la direction de la façade de la machine (unitaire, à plat)
     * @param sol     la hauteur du sol devant la machine
     * @return les places, de la sortie à la fin de la pose ; la dernière dit où la pièce attend
     */
    static List<Place> saut(double[] depart, double[] avant, double sol, Settings.Pieces reglages, Tirage tirage) {
        int saut = reglages.sautTicks();
        int pas = reglages.pasTicks();
        double elan = reglages.elan() * (0.6 + 0.4 * tirage.elan());
        double ecart = reglages.ecart() * (2 * tirage.ecart() - 1);
        double montee = reglages.montee() * (0.7 + 0.3 * tirage.montee());
        // le côté : la façade tournée d'un quart de tour, à plat
        double coteX = -avant[2];
        double coteZ = avant[0];
        double vx = avant[0] * elan + coteX * ecart;
        double vz = avant[2] * elan + coteZ * ecart;
        double chute = depart[1] - sol;
        double pesanteur = 2 * (chute + montee * saut) / ((double) saut * saut);
        List<Place> places = new ArrayList<>();
        for (int t = 0; t <= saut; t = t == saut ? saut + 1 : Math.min(saut, t + pas)) {
            double y = t == saut ? sol : depart[1] + montee * t - pesanteur * t * t / 2;
            float pitch = t == saut ? TANGAGE_SOL : TANGAGE_VOL * tirage.sensTangage();
            places.add(new Place(t, depart[0] + vx * t, Math.max(sol, y), depart[2] + vz * t, tirage.yaw() + TOUR_PAR_TICK * t, pitch));
        }
        int pose = (int) Math.round(reglages.poseTicks() * tirage.pose());
        if (pose > 0) {
            Place posee = places.getLast();
            places.add(new Place(saut + pose, posee.x(), posee.y(), posee.z(), posee.yaw(), posee.pitch()));
        }
        return List.copyOf(places);
    }

    /**
     * Le vol d'une pièce posée jusqu'au gagnant : une place tous les {@code pas-ticks}, de plus en plus vite, avec une petite
     * bosse ; la dernière est sur le gagnant ({@code cible}, son ventre), au tick {@code vol-ticks}. Les ticks comptent depuis le
     * départ du sol.
     */
    static List<Place> vol(Place sol, double[] cible, Settings.Pieces reglages) {
        int vol = reglages.volTicks();
        int pas = reglages.pasTicks();
        List<Place> places = new ArrayList<>();
        for (int t = Math.min(vol, pas); ; t = Math.min(vol, t + pas)) {
            double f = (double) t / vol;
            // de plus en plus vite : la pièce part doucement du sol puis file vers le gagnant
            double avance = f * f;
            double bosse = Math.sin(Math.PI * f) * BOSSE;
            places.add(new Place(t, sol.x() + (cible[0] - sol.x()) * avance, sol.y() + (cible[1] - sol.y()) * avance + bosse,
                    sol.z() + (cible[2] - sol.z()) * avance, sol.yaw() + TOUR_PAR_TICK * t, TANGAGE_VOL));
            if (t == vol) {
                return List.copyOf(places);
            }
        }
    }

    /**
     * Le gain que montre le bandeau {@code ecoule} ticks après le début de son compte, en centimes : vite au début, doucement
     * à la fin (une courbe qui ralentit), en Monnaie entière pendant le compte (jamais de centimes qui défilent), le gain exact
     * à {@code duree} ticks et après ; le gain exact tout de suite quand la durée est nulle.
     */
    static long compte(long gain, int ecoule, int duree) {
        if (duree <= 0 || ecoule >= duree) {
            return gain;
        }
        if (ecoule <= 0) {
            return 0;
        }
        double f = (double) ecoule / duree;
        double ralenti = 1 - Math.pow(1 - f, 3);
        long brut = Math.min(gain, Math.round(gain * ralenti));
        return brut >= gain ? gain : brut - brut % 100;
    }

    /** La hauteur du son d'un pas du compte : de celle du son au début jusqu'à {@code fin} au dernier pas. */
    static float hauteurDuPas(float debut, float fin, int ecoule, int duree) {
        if (duree <= 0) {
            return fin;
        }
        double f = Math.min(1, Math.max(0, (double) ecoule / duree));
        return (float) (debut + (fin - debut) * f);
    }

    /**
     * Les ticks où les symboles gagnants changent de taille : pour chaque pulsation, la montée au début de sa période et la
     * descente à sa moitié. Rend des paires (tick, vrai pour grossir) ; vide sans pulsation.
     */
    static List<int[]> pulsations(int nombre, int periode) {
        List<int[]> moments = new ArrayList<>(nombre * 2);
        int montee = Math.max(1, periode / 2);
        for (int k = 0; k < nombre; k++) {
            moments.add(new int[]{k * periode, 1});
            moments.add(new int[]{k * periode + montee, 0});
        }
        return moments;
    }

    /** La fin des pulsations : le tick où la dernière descente est finie (0 sans pulsation). */
    static int finPulsations(int nombre, int periode) {
        return nombre <= 0 ? 0 : nombre * periode;
    }

    /**
     * Les ticks des battements de cœur d'une tension de {@code duree} ticks : le premier tout de suite, puis un écart qui
     * passe de {@code debut} à {@code fin} (le cœur s'accélère) ; aucun quand l'écart du début est nul.
     */
    static List<Integer> battements(int debut, int fin, int duree) {
        List<Integer> ticks = new ArrayList<>();
        if (debut <= 0 || fin <= 0) {
            return ticks;
        }
        for (int t = 0; t < duree; ) {
            ticks.add(t);
            int ecart = (int) Math.round(debut + (double) (fin - debut) * t / duree);
            t += Math.max(1, ecart);
        }
        return List.copyOf(ticks);
    }

    /** Les ticks de sortie des pièces : une à une, régulièrement pendant {@code etalement} ticks (toutes au tick 0 sans étalement). */
    static int sortie(int indice, int nombre, int etalement) {
        if (nombre <= 1 || etalement <= 0) {
            return 0;
        }
        return (int) Math.round((double) indice * etalement / (nombre - 1));
    }

    /** Les rouleaux qui ont fait le gain : les trois pour trois pareils, les deux premiers pour deux pareils, aucun sinon. */
    static int[] rouleauxGagnants(String combinaison) {
        if (combinaison == null) {
            return new int[0];
        }
        if (combinaison.startsWith("trois:")) {
            return new int[]{0, 1, 2};
        }
        if (combinaison.startsWith("deux:")) {
            return new int[]{0, 1};
        }
        return new int[0];
    }

    // --- plusieurs billes sur la même machine (la rafale de la Cascade) ---------------------------------------------------

    /**
     * Une bille annonce une tension alors qu'une autre tient déjà celle de la machine : elle la remplace seulement quand son
     * palier est plus haut ({@code aPartirDeCentiemes} plus grand) ; un palier pareil ou plus bas rejoint la tension en cours
     * sans la relancer (ni son cœur, ni l'animation du modèle).
     */
    static boolean tensionRemplace(int enCoursCentiemes, int nouvelleCentiemes) {
        return nouvelleCentiemes > enCoursCentiemes;
    }

    /**
     * Une bille gagne alors qu'une fête tient déjà la machine : la nouvelle la remplace quand son palier est aussi grand ou plus
     * grand ; une fête plus petite ne coupe pas une plus grande (son bac a quand même pulsé et sonné).
     */
    static boolean feteRemplace(int enCoursCentiemes, int nouvelleCentiemes) {
        return nouvelleCentiemes >= enCoursCentiemes;
    }

    /** Les pièces qu'une fête peut encore sortir : ce qu'elle veut, sans que la machine en ait plus de {@code max} en vol. */
    static int piecesAutorisees(int voulues, int enVol, int max) {
        return Math.max(0, Math.min(voulues, max - enVol));
    }

    /** Un son de rebond sonne quand le précédent de la machine date d'au moins {@code intervalle} ticks (ou qu'il n'y en a pas). */
    static boolean rebondAudible(long dernier, long maintenant, int intervalle) {
        return dernier < 0 || maintenant - dernier >= intervalle;
    }
}
