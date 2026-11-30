package org.Cry_Legende.sHCasino.prix;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PrixTest {

    @Test
    void nombreDObjetsGroupeParMilliers() {
        assertEquals("64", Prix.ecrireEntier(64));
        assertEquals("1 500", Prix.ecrireEntier(1_500));
        assertEquals("3 456 000", Prix.ecrireEntier(3_456_000));
    }

    @Test
    void entiers() {
        assertEquals(25_000, Prix.lire("250"));
        assertEquals(100_000, Prix.lire("1 000"));
        assertEquals(100_000, Prix.lire("1 000"));
        assertEquals(100_000, Prix.lire(" 1000 "));
    }

    @Test
    void decimales() {
        assertEquals(25_050, Prix.lire("250,5"));
        assertEquals(25_050, Prix.lire("250.50"));
        assertEquals(1, Prix.lire("0,01"));
    }

    @Test
    void suffixes() {
        assertEquals(100_000, Prix.lire("1k"));
        assertEquals(150_000, Prix.lire("1,5K"));
        assertEquals(250_000_000, Prix.lire("2,5M"));
        assertEquals(100_000_000_000L, Prix.lire("1md"));
        assertEquals(100_000_000_000L, Prix.lire("1Md"));
    }

    @Test
    void videRefuse() {
        assertEquals("erreur.prix-vide", assertThrows(PrixInvalide.class, () -> Prix.lire("  ")).cleMessage());
    }

    @Test
    void negatifRefuse() {
        assertEquals("erreur.prix-negatif", assertThrows(PrixInvalide.class, () -> Prix.lire("-5")).cleMessage());
    }

    @Test
    void texteRefuse() {
        assertEquals("erreur.prix-invalide", assertThrows(PrixInvalide.class, () -> Prix.lire("abc")).cleMessage());
        assertEquals("erreur.prix-invalide", assertThrows(PrixInvalide.class, () -> Prix.lire("1,234")).cleMessage());
        assertEquals("erreur.prix-invalide", assertThrows(PrixInvalide.class, () -> Prix.lire("1.234")).cleMessage());
    }

    @Test
    void tropDeDecimales() {
        assertEquals("erreur.prix-decimales", assertThrows(PrixInvalide.class, () -> Prix.lire("0,001")).cleMessage());
        assertEquals("erreur.prix-decimales", assertThrows(PrixInvalide.class, () -> Prix.lire("1,000005k")).cleMessage());
    }

    @Test
    void suffixeLeveLAmbiguiteDesTroisChiffres() {
        assertEquals(100_500, Prix.lire("1,005k"));
        assertEquals(100_005, Prix.lire("1,00005k"));
    }

    @Test
    void ecriture() {
        assertEquals("1 500", Prix.ecrire(150_000));
        assertEquals("2,50", Prix.ecrire(250));
        assertEquals("0", Prix.ecrire(0));
        assertEquals("999", Prix.ecrire(99_900));
        assertEquals("1 000 000,05", Prix.ecrire(100_000_005));
    }

    @Test
    void ecritureInsecable() {
        assertEquals("1 750 000", Prix.ecrireInsecable(175_000_000));
    }
}
