package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.Settings;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Le déroulé d'une partie de machine à sous, image par image, sans rien envoyer. Les trois rouleaux tournent dès le clic :
 * chacun passe au symbole suivant de la bande (l'ordre de {@code symboles:} dans jeux/machine-a-sous.yml, qui reboucle)
 * tous les {@code pas-ticks}, en glissant d'un côté puis de l'autre, puis s'arrête sur le symbole tiré, de gauche à droite ;
 * le troisième se fait attendre quand les deux premiers sont pareils. Tant qu'un rouleau tourne, les trois fenêtres ne
 * montrent jamais trois symboles pareils : ce serait annoncer un gain avant la fin.
 */
public final class SequenceRouleaux {

    private static final int ROULEAUX = 3;
    private static final Comparator<Image> ORDRE = Comparator.comparingInt(Image::tick).thenComparingInt(Image::rouleau);

    /**
     * One update of one reel: at {@code tick} (from the click), show {@code symbole} (index in the profile's symbols),
     * moved by {@code decalage} × the window height (−0.5..0.5), interpolated over {@code interpolationTicks};
     * {@code arret} for the reel's last image.
     */
    public record Image(int tick, int rouleau, int symbole, double decalage, int interpolationTicks, boolean arret) {
    }

    private SequenceRouleaux() {
    }

    /**
     * Images sorted by tick then reel, from the shown symbols {@code depart} to the result {@code arrivee}.
     *
     * @param depart         ce que montre chaque fenêtre au clic (indices dans les symboles du profil)
     * @param arrivee        le tirage, un indice par rouleau
     * @param nombreSymboles la longueur de la bande ; avec un seul symbole, chaque rouleau n'a que son image d'arrêt
     */
    public static List<Image> pour(int[] depart, int[] arrivee, int nombreSymboles, Settings.Rouleaux r) {
        if (depart.length != ROULEAUX || arrivee.length != ROULEAUX) {
            throw new IllegalArgumentException("trois rouleaux attendus (" + depart.length + " au départ, " + arrivee.length
                    + " à l'arrivée)");
        }
        if (nombreSymboles < 1) {
            throw new IllegalArgumentException("aucun symbole sur la bande");
        }
        int[] arrets = new int[ROULEAUX];
        int[] montres = new int[ROULEAUX];
        int dernier = 0;
        for (int i = 0; i < ROULEAUX; i++) {
            if (arrivee[i] < 0 || arrivee[i] >= nombreSymboles) {
                throw new IllegalArgumentException("symbole " + arrivee[i] + " hors de la bande de " + nombreSymboles);
            }
            arrets[i] = arret(i, arrivee, r);
            montres[i] = Math.floorMod(depart[i], nombreSymboles);
            dernier = Math.max(dernier, arrets[i]);
        }
        int[] tournes = new int[ROULEAUX];
        List<Image> images = new ArrayList<>();
        for (int tick = 0; tick <= dernier; tick++) {
            for (int i = 0; i < ROULEAUX; i++) {
                if (arrets[i] == tick) {
                    montres[i] = arrivee[i];
                    images.add(new Image(tick, i, arrivee[i], 0, r.fixationTicks(), true));
                }
            }
            if (nombreSymboles < 2 || tick % r.pasTicks() != 0) {
                continue;
            }
            for (int i = 0; i < ROULEAUX; i++) {
                if (tick < arrets[i]) {
                    montres[i] = suivant(i, tick, montres, arrets, arrivee, nombreSymboles, r.pasTicks());
                    // + 0.0 : un décalage réglé à 0 reste 0, jamais -0 (qui changerait la valeur envoyée pour rien)
                    double decalage = (tournes[i]++ % 2 == 0 ? r.decalage() : -r.decalage()) + 0.0;
                    images.add(new Image(tick, i, montres[i], decalage, r.pasTicks(), false));
                }
            }
        }
        images.sort(ORDRE);
        return List.copyOf(images);
    }

    /** Tick of reel {@code rouleau}'s stop (0 = left): arretsTicks[rouleau], + suspenseTicks for the third reel (index 2) when arrivee[0] == arrivee[1]. */
    public static int arret(int rouleau, int[] arrivee, Settings.Rouleaux r) {
        int tick = r.arretsTicks().get(rouleau);
        return rouleau == ROULEAUX - 1 && arrivee[0] == arrivee[1] ? tick + r.suspenseTicks() : tick;
    }

    /** Last stop + fixationTicks: when the result can be told. */
    public static int duree(int[] arrivee, Settings.Rouleaux r) {
        int dernier = 0;
        for (int i = 0; i < ROULEAUX; i++) {
            dernier = Math.max(dernier, arret(i, arrivee, r));
        }
        return dernier + r.fixationTicks();
    }

    /**
     * Le symbole que montre le rouleau {@code i} à partir de ce tick : le suivant sur la bande, ou celui d'après s'il faisait
     * trois symboles pareils avant la prochaine image de ce rouleau (avec deux symboles, celui d'après est celui qu'il montre
     * déjà). Les deux autres rouleaux comptent pour ce qu'ils montrent, et pour leur arrêt s'il tombe avant cette prochaine
     * image. Si deux arrêts dans le même pas ne laissent aucun symbole possible, seul le tick présent compte.
     */
    private static int suivant(int i, int tick, int[] montres, int[] arrets, int[] arrivee, int n, int pas) {
        int prochaine = Math.min(tick + pas, arrets[i]);
        for (int fin : new int[]{prochaine, tick + 1}) {
            for (int saut = 1; saut <= n; saut++) {
                int candidat = (montres[i] + saut) % n;
                if (!troisPareils(i, candidat, tick, fin, montres, arrets, arrivee)) {
                    return candidat;
                }
            }
        }
        return (montres[i] + 1) % n;
    }

    /** Vrai si, le rouleau {@code i} montrant {@code symbole}, les trois fenêtres sont pareilles à un tick de [debut, fin). */
    private static boolean troisPareils(int i, int symbole, int debut, int fin, int[] montres, int[] arrets, int[] arrivee) {
        for (int tick = debut; tick < fin; tick++) {
            boolean pareils = true;
            for (int j = 0; j < ROULEAUX && pareils; j++) {
                if (j != i) {
                    pareils = (arrets[j] <= tick ? arrivee[j] : montres[j]) == symbole;
                }
            }
            if (pareils) {
                return true;
            }
        }
        return false;
    }
}
