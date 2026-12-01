package org.Cry_Legende.sHCasino.menus;

import org.Cry_Legende.sHCasino.jeux.roulette.TypeMise;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MenuTapisTest {

    /** « Si ça sort » : ce que rendent les jetons du joueur, jeton compris, au format des montants du serveur. */
    @Test
    void siCaSortDitLeGainJetonCompris() {
        TypeMise rouge = new TypeMise("rouge", "Rouge", Set.of("1", "3"), 2);
        assertEquals(Map.of("type", "Rouge", "multiplicateur", "2", "jetons", "3", "gain", "30 000"),
                MenuTapis.variablesMise(rouge, 500_000, 3));
        TypeMise zero = new TypeMise("zero", "Zéro", Set.of("0"), 36);
        assertEquals("180 000", MenuTapis.variablesMise(zero, 500_000, 1).get("gain"));
        assertEquals("0", MenuTapis.variablesMise(zero, 500_000, 0).get("gain"));
    }
}
