package org.Cry_Legende.sHCasino.menus;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GardeDoubleClicTest {

    static final UUID JOUEUR = new UUID(5, 1), AUTRE = new UUID(5, 2);
    final GardeDoubleClic garde = new GardeDoubleClic(250);

    /** Le même bouton recliqué en moins de 250 ms est un double clic : le second ne compte pas. */
    @Test void leMemeBoutonTropVitePasseUneSeuleFois() {
        assertTrue(garde.laisserPasser(JOUEUR, 10, 1_000));
        assertFalse(garde.laisserPasser(JOUEUR, 10, 1_100));
        assertTrue(garde.laisserPasser(JOUEUR, 10, 1_350), "250 ms après le clic refusé : le joueur a recliqué exprès");
    }

    /** Deux boutons différents passent tous les deux, et le même bouton après l'écart aussi. */
    @Test void deuxBoutonsDifferentsPassentTousLesDeux() {
        assertTrue(garde.laisserPasser(JOUEUR, 10, 1_000));
        assertTrue(garde.laisserPasser(JOUEUR, 11, 1_010));
        assertTrue(garde.laisserPasser(JOUEUR, 10, 1_020), "un autre bouton a passé entre-temps : ce n'est plus un double clic");
    }

    @Test void chaqueJoueurALeSien() {
        assertTrue(garde.laisserPasser(JOUEUR, 10, 1_000));
        assertTrue(garde.laisserPasser(AUTRE, 10, 1_010));
    }

    /** Un joueur qui s'en va est oublié : la garde ne grossit pas d'une ligne par joueur venu cliquer un menu. */
    @Test void leDepartOublieLeJoueur() {
        garde.laisserPasser(JOUEUR, 10, 1_000);
        garde.laisserPasser(AUTRE, 10, 1_000);
        assertEquals(2, garde.suivis());
        garde.oublier(JOUEUR);
        assertEquals(1, garde.suivis());
        assertTrue(garde.laisserPasser(JOUEUR, 10, 1_050), "revenu, son premier clic passe même 50 ms après l'ancien");
        garde.oublier(new UUID(9, 9));
        assertEquals(2, garde.suivis());
    }
}
