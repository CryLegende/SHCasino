package org.Cry_Legende.sHCasino.menus;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NomMachineTest {

    @Test void unNomEntreTroisEtVingtQuatreCaracteresPasse() {
        assertEquals("Le Jackpot", NomMachine.lire("  Le Jackpot ").nom());
        assertEquals("abc", NomMachine.lire("abc").nom());
        assertEquals("a".repeat(24), NomMachine.lire("a".repeat(24)).nom());
    }

    @Test void lesCodesDeCouleurEtDeStyleSontRetiresAvantDeCompter() {
        assertEquals("Le Jackpot", NomMachine.lire("&6&lLe &#12ab34Jackpot").nom());
        assertEquals("Le Jackpot", NomMachine.lire("§kLe Jackpot").nom());
        assertEquals("abc", NomMachine.lire("&a&lab&rc").nom());
        assertEquals("erreur.nom-trop-court", NomMachine.lire("&a&lab").refus(), "ses codes ne comptent pas");
    }

    @Test void videRendLeNomDuModeleEtLesLongueursHorsLimiteSontRefusees() {
        assertTrue(NomMachine.lire("").ok());
        assertNull(NomMachine.lire("   ").nom());
        assertNull(NomMachine.lire(null).nom());
        assertNull(NomMachine.lire("&a&l").nom(), "que des codes : comme vide");
        assertEquals("erreur.nom-trop-court", NomMachine.lire("ab").refus());
        assertEquals("erreur.nom-trop-long", NomMachine.lire("a".repeat(25)).refus());
        assertNull(NomMachine.lire("ab").nom());
    }
}
