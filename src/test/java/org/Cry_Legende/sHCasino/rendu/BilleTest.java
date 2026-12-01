package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Reperes;
import org.Cry_Legende.sHCasino.machines.Vecteur;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le chemin de la bille, sur les repères des deux roulettes livrées (modeles.yml) et les réglages livrés (config.yml). */
class BilleTest {

    private static final List<String> CASES = List.of(("0 32 15 19 4 21 2 25 17 34 6 27 13 36 11 30 8 23 10 5 24 16 33 1 20 14 31"
            + " 9 22 18 29 7 28 12 35 3 26").split(" "));

    /** casino_table_roulette : roue à plat, piste sur la roue qui tourne. */
    private static final Modele.RoueDessinee TABLE = new Modele.RoueDessinee(new Vecteur(13.6, 14.7, 0), new Vecteur(0, 1, 0),
            new Vecteur(1, 0, 0), new Vecteur(0, 0, 1), CASES, 0, true);
    private static final Modele.BilleDessinee BILLE_TABLE = new Modele.BilleDessinee(0.9, 0.45, 0.45, 4.40625, 3.5625);

    /** casino_roulette_seule : roue penchée de 25°, piste sur la cuvette fixe. */
    private static final Modele.RoueDessinee SEULE = new Modele.RoueDessinee(new Vecteur(0, 14.775, -1.107),
            new Vecteur(0, 0.906, -0.423).unitaire(), new Vecteur(1, 0, 0), new Vecteur(0, 0.423, 0.906), CASES, 0, true);
    private static final Modele.BilleDessinee BILLE_SEULE = new Modele.BilleDessinee(1.2, 0.6, 0.48, 10.9, 5.9);

    /** La section roulette.bille livrée. */
    private static final Settings.Bille LIVREE = new Settings.Bille("minecraft:snowball", 1.6, 4, 30, 20, 3, 0.8, 1);
    /** L'animation clic des deux modèles BDC. */
    private static final int ROUE = 48;
    /** La roue s'arrête au tick 48, la bille tombe à partir de 78 - 20. */
    private static final int CHUTE = 58;

    private static double modulo360(double angle) {
        return ((angle % 360) + 360) % 360;
    }

    private static Modele.RoueDessinee memeSens(Modele.RoueDessinee roue) {
        return new Modele.RoueDessinee(roue.centre(), roue.axe(), roue.angle0(), roue.angle90(), roue.cases(),
                roue.anglePremiereCase(), false);
    }

    @Test
    void laBilleFinitAuCentreDeSaCase() {
        for (Object[] modele : new Object[][]{{TABLE, BILLE_TABLE}, {SEULE, BILLE_SEULE}}) {
            Modele.RoueDessinee roue = (Modele.RoueDessinee) modele[0];
            Modele.BilleDessinee bille = (Modele.BilleDessinee) modele[1];
            for (String numero : List.of("17", "0")) {
                List<Bille.Point> chemin = Bille.chemin(roue, bille, "26", numero, ROUE, LIVREE);
                Bille.Point fin = chemin.getLast();
                double attendu = roue.angleDe(numero);
                double ecart = Math.abs(modulo360(fin.angle()) - attendu);
                assertTrue(Math.min(ecart, 360 - ecart) < 1e-9, numero + " : " + fin.angle() + " pour " + attendu);
                assertEquals(bille.rayonCase(), fin.rayon(), numero);
                assertEquals(bille.hauteur(), fin.hauteur(), numero);
                Bille.Point repos = Bille.repos(roue, bille, numero);
                assertEquals(attendu, repos.angle());
                assertEquals(bille.rayonCase(), repos.rayon());
                assertEquals(bille.hauteur(), repos.hauteur());
            }
        }
    }

    /** Chaque case de chaque roue, quelle que soit la case de départ : la bille finit dans celle du numéro. */
    @Test
    void chaqueNumeroTombeDansSaCase() {
        for (Modele.RoueDessinee roue : List.of(TABLE, SEULE, memeSens(TABLE), memeSens(SEULE))) {
            for (String numero : CASES) {
                for (String depart : List.of("0", "26", numero)) {
                    Bille.Point fin = Bille.chemin(roue, BILLE_TABLE, depart, numero, ROUE, LIVREE).getLast();
                    double ecart = Math.abs(modulo360(fin.angle()) - roue.angleDe(numero));
                    assertTrue(Math.min(ecart, 360 - ecart) < 1e-9, depart + " vers " + numero);
                }
            }
        }
    }

    @Test
    void elleRepartDeLaCaseOuElleReposait() {
        for (String depart : List.of("0", "17", "26")) {
            Bille.Point premier = Bille.chemin(SEULE, BILLE_SEULE, depart, "5", ROUE, LIVREE).getFirst();
            Bille.Point repos = Bille.repos(SEULE, BILLE_SEULE, depart);
            assertEquals(0, premier.tick());
            assertEquals(repos.angle(), premier.angle(), 1e-12);
            assertEquals(repos.rayon(), premier.rayon());
            assertEquals(repos.hauteur(), premier.hauteur());
        }
    }

    /** La roue tourne de l'angle 90 vers l'angle 0 (sens-inverse) : la bille va vers l'angle 90 ; l'inverse sinon. */
    @Test
    void elleTourneToujoursAContreSensDeLaRoue() {
        for (Modele.RoueDessinee roue : List.of(TABLE, SEULE)) {
            List<Bille.Point> chemin = Bille.chemin(roue, BILLE_TABLE, "26", "32", ROUE, LIVREE);
            for (int i = 1; i < chemin.size(); i++) {
                assertTrue(chemin.get(i).angle() > chemin.get(i - 1).angle(), "tick " + chemin.get(i).tick());
            }
            List<Bille.Point> inverse = Bille.chemin(memeSens(roue), BILLE_TABLE, "26", "32", ROUE, LIVREE);
            for (int i = 1; i < inverse.size(); i++) {
                assertTrue(inverse.get(i).angle() < inverse.get(i - 1).angle(), "même sens, tick " + inverse.get(i).tick());
            }
        }
    }

    @Test
    void elleFaitAuMoinsSesTours() {
        for (Modele.RoueDessinee roue : List.of(TABLE, memeSens(TABLE))) {
            for (String numero : List.of("0", "32", "26")) {
                List<Bille.Point> chemin = Bille.chemin(roue, BILLE_TABLE, "0", numero, ROUE, LIVREE);
                double parcours = Math.abs(chemin.getLast().angle() - chemin.getFirst().angle());
                assertTrue(parcours >= 3 * 360, numero + " : " + parcours);
                assertTrue(parcours < 4 * 360, "les tours, plus moins d'un tour jusqu'à la case : " + parcours);
            }
        }
    }

    @Test
    void unPointParPas() {
        List<Bille.Point> chemin = Bille.chemin(TABLE, BILLE_TABLE, "0", "17", ROUE, LIVREE);
        assertEquals(79, chemin.size());
        for (int i = 0; i < chemin.size(); i++) {
            assertEquals(i, chemin.get(i).tick());
        }
        Settings.Bille deux = new Settings.Bille("minecraft:snowball", 1.6, 4, 30, 20, 3, 0.8, 2);
        List<Bille.Point> parDeux = Bille.chemin(TABLE, BILLE_TABLE, "0", "17", ROUE, deux);
        assertEquals(40, parDeux.size());
        assertEquals(78, parDeux.getLast().tick());
        Settings.Bille quatre = new Settings.Bille("minecraft:snowball", 1.6, 4, 30, 20, 3, 0.8, 4);
        List<Bille.Point> parQuatre = Bille.chemin(TABLE, BILLE_TABLE, "0", "17", ROUE, quatre);
        assertEquals(List.of(72, 76, 78), parQuatre.subList(parQuatre.size() - 3, parQuatre.size()).stream()
                .map(Bille.Point::tick).toList(), "le dernier point toujours à la fin, même hors du pas");
    }

    /** La piste de la table est sur la roue qui tourne : la bille n'en descend qu'une fois la roue arrêtée (tick 48). */
    @Test
    void elleNeTombeQuApresLArretDeLaRoue() {
        for (Object[] modele : new Object[][]{{TABLE, BILLE_TABLE}, {SEULE, BILLE_SEULE}}) {
            Modele.BilleDessinee bille = (Modele.BilleDessinee) modele[1];
            for (Bille.Point point : Bille.chemin((Modele.RoueDessinee) modele[0], bille, "0", "17", ROUE, LIVREE)) {
                if (point.tick() >= LIVREE.lancerTicks() && point.tick() <= CHUTE) {
                    assertEquals(bille.rayonPiste(), point.rayon(), "tick " + point.tick());
                    assertEquals(bille.hauteurPiste(), point.hauteur(), "tick " + point.tick());
                }
            }
        }
    }

    /** Sur la table, piste et cases à la même hauteur : après le tick 58, deux bosses, la seconde moitié de la première. */
    @Test
    void deuxRebondsDontLeSecondPlusPetit() {
        List<Bille.Point> chemin = Bille.chemin(TABLE, BILLE_TABLE, "0", "17", ROUE, LIVREE);
        List<Integer> sommets = new ArrayList<>();
        for (int i = 1; i < chemin.size() - 1; i++) {
            double h = chemin.get(i).hauteur();
            if (chemin.get(i).tick() > CHUTE && h > chemin.get(i - 1).hauteur() && h > chemin.get(i + 1).hauteur()) {
                sommets.add(i);
            }
        }
        assertEquals(2, sommets.size(), sommets.toString());
        double premier = chemin.get(sommets.get(0)).hauteur() - BILLE_TABLE.hauteur();
        double second = chemin.get(sommets.get(1)).hauteur() - BILLE_TABLE.hauteur();
        assertEquals(LIVREE.rebond(), premier, 1e-9);
        assertEquals(0.5, second / premier, 0.05);
        assertTrue(chemin.get(sommets.get(0)).tick() < chemin.get(sommets.get(1)).tick());
    }

    /** Le décalage est celui du point sur la roue depuis son centre, en pixels, passé au monde avec le lacet de la machine. */
    @Test
    void leDecalageSuitLeLacet() {
        Bille.Point zero = Bille.repos(TABLE, BILLE_TABLE, "0");
        Vecteur droit = Bille.decalage(TABLE, zero, 0);
        assertEquals(-3.5625 / 16, droit.x(), 1e-12);
        assertEquals(0.45 / 16, droit.y(), 1e-12);
        assertEquals(0, droit.z(), 1e-12);
        Vecteur tourne = Bille.decalage(TABLE, zero, 90);
        assertEquals(0, tourne.x(), 1e-12);
        assertEquals(0.45 / 16, tourne.y(), 1e-12);
        assertEquals(-3.5625 / 16, tourne.z(), 1e-12);

        Bille.Point point = Bille.chemin(SEULE, BILLE_SEULE, "0", "17", ROUE, LIVREE).get(30);
        Vecteur pixels = SEULE.angle0().fois(point.rayon() * Math.cos(Math.toRadians(point.angle())))
                .plus(SEULE.angle90().fois(point.rayon() * Math.sin(Math.toRadians(point.angle()))))
                .plus(SEULE.axe().fois(point.hauteur()));
        for (double lacet : new double[]{0, 90, 37}) {
            Vecteur attendu = Reperes.versMonde(pixels, lacet);
            Vecteur vu = Bille.decalage(SEULE, point, lacet);
            assertEquals(attendu.x(), vu.x(), 1e-12, "lacet " + lacet);
            assertEquals(attendu.y(), vu.y(), 1e-12, "lacet " + lacet);
            assertEquals(attendu.z(), vu.z(), 1e-12, "lacet " + lacet);
        }
    }
}
