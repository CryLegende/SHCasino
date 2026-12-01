package org.Cry_Legende.sHCasino.jeux;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TirageTest {

    @Test
    void suiteRendLesValeursDansLOrdre() {
        Tirage t = Tirage.suite(3, 0, 5);
        assertEquals(3, t.entier(6));
        assertEquals(0, t.entier(6));
        assertEquals(5, t.entier(6));
    }

    @Test
    void suiteRefuseUneValeurHorsBorne() {
        assertThrows(IllegalStateException.class, () -> Tirage.suite(6).entier(6));
        assertThrows(IllegalStateException.class, () -> Tirage.suite(-1).entier(6));
    }

    @Test
    void suiteEpuisee() {
        Tirage t = Tirage.suite(1);
        assertEquals(1, t.entier(2));
        assertThrows(IllegalStateException.class, () -> t.entier(2));
        assertThrows(IllegalStateException.class, () -> Tirage.suite().entier(2));
    }

    @Test
    void suiteNeSuitPasLeTableauDeLAppelant() {
        int[] valeurs = {2, 2};
        Tirage t = Tirage.suite(valeurs);
        valeurs[0] = 99;
        assertEquals(2, t.entier(3));
    }

    @Test
    void securiseResteDansLaBorne() {
        Tirage t = Tirage.securise();
        boolean[] vu = new boolean[6];
        for (int i = 0; i < 2_000; i++) {
            int v = t.entier(6);
            assertTrue(v >= 0 && v < 6);
            vu[v] = true;
        }
        for (boolean b : vu) {
            assertTrue(b, "chaque valeur de 0 à 5 sort sur 2 000 tirages");
        }
        assertEquals(0, t.entier(1));
        assertSame(Tirage.securise(), Tirage.securise());
    }

    @Test
    void securiseRefuseUneBorneNulle() {
        assertThrows(IllegalArgumentException.class, () -> Tirage.securise().entier(0));
    }
}
