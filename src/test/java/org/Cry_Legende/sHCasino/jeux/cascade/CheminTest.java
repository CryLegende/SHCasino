package org.Cry_Legende.sHCasino.jeux.cascade;

import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Le chemin d'une bille : huit rebonds à pile ou face, le bac, ce qu'elle peut encore atteindre. */
class CheminTest {

    /** Le chemin numéro n : le bit i de n dit si le rebond i va à droite. */
    static boolean[] chemin(int n) {
        boolean[] droites = new boolean[Chemin.RANGEES];
        for (int i = 0; i < droites.length; i++) {
            droites[i] = (n >> i & 1) == 1;
        }
        return droites;
    }

    @Test void leBacEstLeNombreDeRebondsADroite() {
        assertEquals(0, Chemin.bac(chemin(0)), "huit rebonds à gauche : le premier bac à gauche");
        assertEquals(8, Chemin.bac(chemin(255)), "huit rebonds à droite : le dernier bac");
        assertEquals(3, Chemin.bac(new boolean[]{true, false, true, false, false, true, false, false}));
        assertEquals(3, Chemin.bac(new boolean[]{false, false, false, false, false, true, true, true}), "l'ordre des rebonds n'y change rien");
    }

    @Test void lesChemins256SeRangentDansLesBacsCommeLeTriangleDePascal() {
        int[] comptes = new int[Chemin.BACS];
        for (int n = 0; n < Chemin.CHEMINS; n++) {
            comptes[Chemin.bac(chemin(n))]++;
        }
        assertArrayEquals(new int[]{1, 8, 28, 56, 70, 56, 28, 8, 1}, comptes);
        for (int bac = 0; bac < Chemin.BACS; bac++) {
            assertEquals(comptes[bac], Chemin.chemins(bac), "bac " + bac);
        }
    }

    @Test void unCheminSansHuitRebondsOuUnBacInconnuEstRefuse() {
        assertThrows(IllegalArgumentException.class, () -> Chemin.bac(new boolean[7]));
        assertThrows(IllegalArgumentException.class, () -> Chemin.bac(new boolean[9]));
        assertThrows(IllegalArgumentException.class, () -> Chemin.chemins(-1));
        assertThrows(IllegalArgumentException.class, () -> Chemin.chemins(9));
    }

    /** La place de la bille en demi-pas : à huit rebonds, c'est celle de son bac, 4 - bac pas à gauche du centre. */
    @Test void laPlaceAApresHuitRebondsEstCelleDeSonBac() {
        for (int n = 0; n < Chemin.CHEMINS; n++) {
            boolean[] droites = chemin(n);
            assertEquals((4 - Chemin.bac(droites)) * 2, Chemin.demiPas(droites, Chemin.RANGEES), "chemin " + n);
        }
        boolean[] gauche = {false, false, true};
        assertEquals(0, Chemin.demiPas(gauche, 0), "au départ la bille est au centre");
        assertEquals(1, Chemin.demiPas(gauche, 1));
        assertEquals(2, Chemin.demiPas(gauche, 2));
        assertEquals(1, Chemin.demiPas(gauche, 3));
    }

    @Test void lesBacsQueLaBillePeutEncoreAtteindre() {
        assertArrayEquals(new int[]{0, 8}, Chemin.bacsAtteignables(0, 0), "au départ, tous");
        assertArrayEquals(new int[]{5, 8}, Chemin.bacsAtteignables(5, 5), "cinq rebonds à droite : plus que les bacs 5 à 8");
        assertArrayEquals(new int[]{0, 3}, Chemin.bacsAtteignables(0, 5), "cinq rebonds à gauche : plus que les bacs 0 à 3");
        assertArrayEquals(new int[]{3, 3}, Chemin.bacsAtteignables(3, 8), "après le dernier rebond, son bac");
        assertThrows(IllegalArgumentException.class, () -> Chemin.bacsAtteignables(4, 3));
        assertThrows(IllegalArgumentException.class, () -> Chemin.bacsAtteignables(0, 9));
    }

    /** Le gain possible : le plus gros des bacs encore atteignables (profil Risquée : ×27, ×4,3, ×1,1, ×0,4, ×0,2). */
    @Test void lePotentielEstLePlusGrosGainEncoreAtteignable() throws ProfilInvalide {
        ProfilCascade p = ProfilCascade.creer("risquee", "Risquée", new int[]{2700, 430, 110, 40, 20}, new BigDecimal("85"),
                new BigDecimal("97.5"));
        assertEquals(2700, Chemin.potentiel(p, 0, 0), "au départ, le gros lot est possible");
        assertEquals(2700, Chemin.potentiel(p, 0, 5), "cinq rebonds tous à gauche : le bord reste à portée");
        assertEquals(2700, Chemin.potentiel(p, 5, 5), "cinq rebonds tous à droite aussi");
        assertEquals(430, Chemin.potentiel(p, 1, 5), "un seul à droite : le bac 1 (×4,3) est le meilleur qui reste");
        assertEquals(110, Chemin.potentiel(p, 2, 5), "deux à droite sur cinq : bacs 2 à 5, le meilleur est ×1,1");
        assertEquals(110, Chemin.potentiel(p, 3, 5), "trois à droite sur cinq : bacs 3 à 6, le meilleur est ×1,1 au bac 6");
        assertEquals(430, Chemin.potentiel(p, 4, 5), "quatre à droite sur cinq : bacs 4 à 7, le meilleur est ×4,3 au bac 7");
        assertEquals(20, Chemin.potentiel(p, 4, 8), "à huit rebonds, le gain de son bac");
        assertEquals(2700, Chemin.potentiel(p, 8, 8));
    }

    @Test void lePotentielDUnCheminDecroitRebondApresRebond() throws ProfilInvalide {
        ProfilCascade p = ProfilCascade.creer("normale", "Normale", new int[]{1100, 300, 120, 70, 40}, new BigDecimal("85"),
                new BigDecimal("97.5"));
        for (int n = 0; n < Chemin.CHEMINS; n++) {
            boolean[] droites = chemin(n);
            int avant = Integer.MAX_VALUE;
            for (int rebonds = 0; rebonds <= Chemin.RANGEES; rebonds++) {
                int potentiel = Chemin.potentiel(p, droites, rebonds);
                assertEquals(true, potentiel <= avant, "chemin " + n + " rebond " + rebonds);
                avant = potentiel;
            }
            assertEquals(p.multiplicateurCentiemes(Chemin.bac(droites)), avant, "à la fin, le gain de son bac");
        }
    }
}
