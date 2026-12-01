package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpectateursTest {

    /** Centre du bloc : 10,5 64,5 -4,5. */
    private static final CleBloc BLOC = new CleBloc("superiorworld", 10, 64, -5);

    /** La distance se compte depuis le centre du bloc, bord compris. */
    @Test
    void aPorteeAuBordDeLaDistance() {
        assertTrue(Spectateurs.aPortee("superiorworld", 10.5 + 24.0, 64.5, -4.5, BLOC, 24));
        assertFalse(Spectateurs.aPortee("superiorworld", 10.5 + 24.01, 64.5, -4.5, BLOC, 24));
        assertTrue(Spectateurs.aPortee("superiorworld", 10.5, 64.5, -4.5 - 24.0, BLOC, 24));
    }

    @Test
    void unAutreMondeNEstJamaisAPortee() {
        assertFalse(Spectateurs.aPortee("world", 10.5, 64.5, -4.5, BLOC, 24));
    }

    @Test
    void laHauteurCompte() {
        assertFalse(Spectateurs.aPortee("superiorworld", 10.5, 64.5 + 25, -4.5, BLOC, 24));
    }
}
