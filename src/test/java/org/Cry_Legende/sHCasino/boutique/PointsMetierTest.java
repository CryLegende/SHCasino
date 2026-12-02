package org.Cry_Legende.sHCasino.boutique;

import org.junit.jupiter.api.Test;

import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Les points de métier lus par PlaceholderAPI : un nombre, ou rien (le paiement en points compte alors comme manquant). */
class PointsMetierTest {

    @Test void unNombreSeLitAvecOuSansEspaces() {
        assertEquals(OptionalLong.of(500), PointsMetier.interpreter("500"));
        assertEquals(OptionalLong.of(0), PointsMetier.interpreter("0"));
        assertEquals(OptionalLong.of(1234), PointsMetier.interpreter("  1234\n"));
    }

    @Test void toutCeQuiNEstPasUnEntierPositifNeSeLitPas() {
        for (String reponse : new String[]{null, "", "  ", "N/A", "%shjobs_player_points%", "-5", "12.5", "1 234", "cinq", "1e3",
                "99999999999999999999"}) {
            assertEquals(OptionalLong.empty(), PointsMetier.interpreter(reponse), String.valueOf(reponse));
        }
    }
}
