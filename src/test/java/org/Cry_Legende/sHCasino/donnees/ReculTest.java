package org.Cry_Legende.sHCasino.donnees;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReculTest {

    static final Duration PREMIER = Duration.ofSeconds(15), PLAFOND = Duration.ofMinutes(5);

    /** Le délai double à chaque échec, puis s'arrête au plafond : jamais d'essai en boucle, jamais d'attente sans fin. */
    @Test void leDelaiDoubleAChaqueEchecJusquAuPlafond() {
        assertEquals(Duration.ofSeconds(15), Recul.delai(1, PREMIER, PLAFOND));
        assertEquals(Duration.ofSeconds(30), Recul.delai(2, PREMIER, PLAFOND));
        assertEquals(Duration.ofSeconds(60), Recul.delai(3, PREMIER, PLAFOND));
        assertEquals(Duration.ofSeconds(120), Recul.delai(4, PREMIER, PLAFOND));
        assertEquals(Duration.ofSeconds(240), Recul.delai(5, PREMIER, PLAFOND));
        assertEquals(PLAFOND, Recul.delai(6, PREMIER, PLAFOND));
        assertEquals(PLAFOND, Recul.delai(7, PREMIER, PLAFOND));
    }

    /** Après des milliers d'échecs (une base absente pendant des jours), le délai reste le plafond : pas de dépassement. */
    @Test void unGrandNombreDEchecsResteAuPlafond() {
        assertEquals(PLAFOND, Recul.delai(60, PREMIER, PLAFOND));
        assertEquals(PLAFOND, Recul.delai(5_000, PREMIER, PLAFOND));
        assertEquals(PLAFOND, Recul.delai(Integer.MAX_VALUE, PREMIER, PLAFOND));
    }

    @Test void unPremierDelaiPlusGrandQueLePlafondEstRamenePlafond() {
        assertEquals(Duration.ofSeconds(10), Recul.delai(1, Duration.ofSeconds(20), Duration.ofSeconds(10)));
    }

    @Test void ilFautAuMoinsUnEchec() {
        assertThrows(IllegalArgumentException.class, () -> Recul.delai(0, PREMIER, PLAFOND));
        assertTrue(Recul.delai(1, PREMIER, PLAFOND).compareTo(Duration.ZERO) > 0);
    }
}
