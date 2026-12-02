package org.Cry_Legende.sHCasino.boutique;

import org.Cry_Legende.sHCasino.boutique.PrixBoutique.Composant;
import org.Cry_Legende.sHCasino.boutique.PrixBoutique.Possession;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrixBoutiqueTest {

    static final PrixBoutique PRIX = new PrixBoutique(1_000_000_000L, 500, 3);

    @Test void unPrixNeSeDonnePasEnNegatif() {
        assertThrows(IllegalArgumentException.class, () -> new PrixBoutique(-1, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new PrixBoutique(0, -1, 0));
        assertThrows(IllegalArgumentException.class, () -> new PrixBoutique(0, 0, -1));
    }

    @Test void unMontantAZeroRetireCePaiementDuPrix() {
        PrixBoutique sansPoints = new PrixBoutique(1_000_000_000L, 0, 3);
        List<PrixBoutique.Ligne> lignes = sansPoints.lignes(new Possession(0, OptionalLong.of(9_999), 0));
        assertEquals(List.of(Composant.ARGENT, Composant.ECLATS), lignes.stream().map(PrixBoutique.Ligne::composant).toList());
        assertTrue(new PrixBoutique(0, 0, 0).gratuit());
        assertTrue(new PrixBoutique(0, 0, 0).lignes(new Possession(0, OptionalLong.empty(), 0)).isEmpty());
        assertFalse(PRIX.gratuit());
    }

    @Test void chaqueLigneDitCeQueLeJoueurAEtCeQuiLuiManque() {
        Possession possession = new Possession(1_200_000_000L, OptionalLong.of(120), 1);
        List<PrixBoutique.Ligne> lignes = PRIX.lignes(possession);
        assertEquals(3, lignes.size());
        assertTrue(lignes.get(0).suffisant());
        assertEquals(0, lignes.get(0).manque());
        assertFalse(lignes.get(1).suffisant());
        assertEquals(380, lignes.get(1).manque());
        assertEquals(120, lignes.get(1).possede());
        assertFalse(lignes.get(2).suffisant());
        assertEquals(2, lignes.get(2).manque());
        assertEquals(List.of(Composant.POINTS, Composant.ECLATS), PRIX.manques(possession).stream().map(PrixBoutique.Ligne::composant).toList());
    }

    @Test void avoirExactementLePrixSuffit() {
        assertTrue(PRIX.manques(new Possession(1_000_000_000L, OptionalLong.of(500), 3)).isEmpty());
        assertEquals(List.of(Composant.ARGENT), PRIX.manques(new Possession(999_999_999L, OptionalLong.of(500), 3)).stream()
                .map(PrixBoutique.Ligne::composant).toList());
    }

    @Test void desPointsIllisiblesCompteCommeUnPaiementManquantSansDireCombien() {
        List<PrixBoutique.Ligne> manques = PRIX.manques(new Possession(2_000_000_000L, OptionalLong.empty(), 9));
        assertEquals(1, manques.size());
        PrixBoutique.Ligne points = manques.get(0);
        assertEquals(Composant.POINTS, points.composant());
        assertTrue(points.illisible());
        assertFalse(points.suffisant());
        assertEquals(0, points.manque());
    }
}
