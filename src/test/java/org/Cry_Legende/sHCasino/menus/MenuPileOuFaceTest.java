package org.Cry_Legende.sHCasino.menus;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MenuPileOuFaceTest {

    private static final BigDecimal TAXE = new BigDecimal("2");

    /** Le gain annoncé est le pot moins la commission : deux mises de 5 000 à 5 %, 9 500. */
    @Test
    void leGainAnnonceEstLePotMoinsLaCommission() {
        assertEquals(Map.of("cote", "Face", "mise", "5 000", "gain", "9 500", "commission", "5\u00A0%"),
                MenuPileOuFace.variablesCote("Face", 500_000, 5, TAXE));
        assertEquals("19 000", MenuPileOuFace.variablesCote("Pile", 1_000_000, 5, TAXE).get("gain"));
        assertEquals("?", MenuPileOuFace.variablesCote("Pile", 1_000_000, 1, TAXE).get("gain"), "commission sous la taxe");
        assertEquals(Map.of("commission", "5\u00A0%", "part", "3\u00A0%", "taxe", "2\u00A0%"),
                MenuReglagesDuel.variablesCommission(5, TAXE));
        assertEquals("0\u00A0%", MenuReglagesDuel.variablesCommission(2, TAXE).get("part"));
        assertEquals("7,5\u00A0%".replace(',', '.'), MenuReglagesDuel.variablesCommission(10, new BigDecimal("2.5")).get("part"));
    }
}
