package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.rendu.SequenceRouleaux.Image;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SequenceRouleauxTest {

    /** Le rythme livré dans config.yml : pas 2, arrêts 30/40/50, suspense 12, fixation 3, décalage 0,15. */
    static final Settings.Rouleaux R = new Settings.Rouleaux(0.02, 0.9, 2, List.of(30, 40, 50), 12, 3, 0.15);
    static final int[] DEPART = {1, 1, 1};

    static List<Image> duRouleau(List<Image> images, int rouleau) {
        return images.stream().filter(i -> i.rouleau() == rouleau).toList();
    }

    @Test void lesDernieresImagesSontLeResultat() {
        int[] arrivee = {0, 1, 0};
        List<Image> images = SequenceRouleaux.pour(DEPART, arrivee, 5, R);
        for (int r = 0; r < 3; r++) {
            List<Image> du = duRouleau(images, r);
            Image derniere = du.getLast();
            assertTrue(derniere.arret(), "rouleau " + r);
            assertEquals(arrivee[r], derniere.symbole(), "rouleau " + r);
            assertEquals(0, derniere.decalage(), "rouleau " + r);
            assertEquals(3, derniere.interpolationTicks(), "rouleau " + r);
            assertEquals(1, du.stream().filter(Image::arret).count(), "une seule image d'arrêt par rouleau");
        }
    }

    @Test void lesRouleauxSArretentDansLOrdre() {
        int[] arrivee = {0, 1, 0};
        assertEquals(30, SequenceRouleaux.arret(0, arrivee, R));
        assertEquals(40, SequenceRouleaux.arret(1, arrivee, R));
        assertEquals(50, SequenceRouleaux.arret(2, arrivee, R));
        List<Image> arrets = SequenceRouleaux.pour(DEPART, arrivee, 5, R).stream().filter(Image::arret).toList();
        assertEquals(List.of(0, 1, 2), arrets.stream().map(Image::rouleau).toList());
        assertEquals(List.of(30, 40, 50), arrets.stream().map(Image::tick).toList());
    }

    @Test void leSuspenseNeVientQueQuandLesDeuxPremiersSontPareils() {
        assertEquals(62, SequenceRouleaux.arret(2, new int[]{1, 1, 0}, R));
        assertEquals(50, SequenceRouleaux.arret(2, new int[]{0, 1, 1}, R));
        assertEquals(30, SequenceRouleaux.arret(0, new int[]{1, 1, 0}, R), "le suspense ne retient que le troisième");
        assertEquals(40, SequenceRouleaux.arret(1, new int[]{1, 1, 0}, R), "le suspense ne retient que le troisième");
    }

    /**
     * Rejoue les images tick par tick : tant qu'un rouleau tourne, les trois fenêtres ne montrent jamais trois symboles
     * pareils (ce serait annoncer un gain avant la fin), pour chaque résultat possible, avec deux et avec cinq symboles.
     */
    @Test void jamaisTroisPareilsAvantLeDernierArret() {
        for (int n : new int[]{2, 5}) {
            for (int[] arrivee : tousLesResultats(n)) {
                verifierJamaisTroisPareils(SequenceRouleaux.pour(DEPART, arrivee, n, R), DEPART, arrivee, n, R);
            }
        }
    }

    /**
     * Des arrêts qui ne tombent pas sur un pas (réglage de l'équipe) : un rouleau arrêté entre deux images ne fait pas non
     * plus trois symboles pareils avec ceux qui tournent encore.
     */
    @Test void jamaisTroisPareilsMemeQuandUnArretTombeEntreDeuxPas() {
        Settings.Rouleaux decale = new Settings.Rouleaux(0.02, 0.9, 4, List.of(30, 41, 50), 7, 3, 0.15);
        for (int n : new int[]{2, 5}) {
            for (int[] arrivee : tousLesResultats(n)) {
                verifierJamaisTroisPareils(SequenceRouleaux.pour(DEPART, arrivee, n, decale), DEPART, arrivee, n, decale);
            }
        }
    }

    @Test void uneImageParPasEtParRouleau() {
        List<Image> sans = SequenceRouleaux.pour(DEPART, new int[]{0, 1, 0}, 5, R);
        assertEquals(63, sans.size());
        assertEquals(List.of(16L, 21L, 26L), compteParRouleau(sans));
        List<Image> avec = SequenceRouleaux.pour(DEPART, new int[]{1, 1, 0}, 5, R);
        assertEquals(69, avec.size(), "suspense : le troisième tourne jusqu'au tick 62");
        assertEquals(List.of(16L, 21L, 32L), compteParRouleau(avec));
        for (Image image : avec) {
            if (!image.arret()) {
                assertEquals(0, image.tick() % 2, "une image qui tourne tombe sur un pas : " + image);
                assertEquals(2, image.interpolationTicks(), "elle glisse pendant tout le pas : " + image);
            }
        }
    }

    /** Chaque rouleau part du symbole qu'il montrait, avance d'un cran sur la bande à chaque pas, et revient au début. */
    @Test void leRouleauAvanceSurLaBandeDepuisCeQuIlMontrait() {
        List<Image> images = SequenceRouleaux.pour(new int[]{3, 0, 4}, new int[]{0, 1, 2}, 5, R);
        assertEquals(List.of(4, 0, 1, 2), duRouleau(images, 0).stream().limit(4).map(Image::symbole).toList());
        assertEquals(List.of(1, 2, 3, 4), duRouleau(images, 1).stream().limit(4).map(Image::symbole).toList());
        assertEquals(List.of(0, 1, 2, 3), duRouleau(images, 2).stream().limit(4).map(Image::symbole).toList());
    }

    @Test void leDecalageAlternePuisRetombeAZero() {
        for (int[] arrivee : List.of(new int[]{0, 1, 0}, new int[]{1, 1, 0})) {
            List<Image> images = SequenceRouleaux.pour(DEPART, arrivee, 2, R);
            for (int r = 0; r < 3; r++) {
                List<Image> du = duRouleau(images, r);
                for (int k = 0; k < du.size() - 1; k++) {
                    assertEquals(k % 2 == 0 ? 0.15 : -0.15, du.get(k).decalage(), 1e-12, "rouleau " + r + ", image " + k);
                }
                assertEquals(0.0, du.getLast().decalage(), "rouleau " + r + " : posé au milieu de sa fenêtre");
            }
        }
    }

    @Test void laDureeComprendLaFixation() {
        assertEquals(53, SequenceRouleaux.duree(new int[]{0, 1, 0}, R));
        assertEquals(65, SequenceRouleaux.duree(new int[]{1, 1, 0}, R));
    }

    @Test void unSeulSymboleNeDonneQueLesArrets() {
        List<Image> images = SequenceRouleaux.pour(new int[]{0, 0, 0}, new int[]{0, 0, 0}, 1, R);
        assertEquals(3, images.size());
        assertTrue(images.stream().allMatch(Image::arret));
        assertEquals(List.of(30, 40, 62), images.stream().map(Image::tick).toList());
    }

    @Test void lesImagesSontRangeesParTickPuisParRouleau() {
        for (int[] arrivee : List.of(new int[]{0, 1, 0}, new int[]{1, 1, 0}, new int[]{4, 4, 4})) {
            List<Image> images = SequenceRouleaux.pour(DEPART, arrivee, 5, R);
            for (int k = 1; k < images.size(); k++) {
                Image avant = images.get(k - 1), apres = images.get(k);
                assertTrue(avant.tick() < apres.tick() || (avant.tick() == apres.tick() && avant.rouleau() < apres.rouleau()),
                        avant + " puis " + apres);
            }
        }
    }

    private static List<Long> compteParRouleau(List<Image> images) {
        return List.of(0, 1, 2).stream().map(r -> images.stream().filter(i -> i.rouleau() == r).count()).toList();
    }

    private static List<int[]> tousLesResultats(int n) {
        List<int[]> resultats = new ArrayList<>();
        for (int a = 0; a < n; a++) {
            for (int b = 0; b < n; b++) {
                for (int c = 0; c < n; c++) {
                    resultats.add(new int[]{a, b, c});
                }
            }
        }
        return resultats;
    }

    /** Ce que montrent les fenêtres à chaque tick, du clic au dernier arrêt exclu : jamais trois pareils ; puis le résultat. */
    private static void verifierJamaisTroisPareils(List<Image> images, int[] depart, int[] arrivee, int n, Settings.Rouleaux r) {
        int[] montres = depart.clone();
        int dernier = SequenceRouleaux.arret(2, arrivee, r);
        int k = 0;
        for (int tick = 0; tick <= dernier; tick++) {
            while (k < images.size() && images.get(k).tick() == tick) {
                Image image = images.get(k++);
                assertTrue(image.symbole() >= 0 && image.symbole() < n, image.toString());
                montres[image.rouleau()] = image.symbole();
            }
            if (tick < dernier) {
                assertFalse(montres[0] == montres[1] && montres[1] == montres[2], "n = " + n + ", résultat "
                        + Arrays.toString(arrivee) + " : trois pareils au tick " + tick + " " + Arrays.toString(montres));
            }
        }
        assertEquals(images.size(), k, "aucune image après le dernier arrêt");
        assertEquals(Arrays.toString(arrivee), Arrays.toString(montres), "les fenêtres finissent sur le résultat");
    }
}
