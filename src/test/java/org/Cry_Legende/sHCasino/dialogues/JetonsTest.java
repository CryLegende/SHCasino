package org.Cry_Legende.sHCasino.dialogues;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JetonsTest {

    @Test void unJetonDeCeChargementNEstPasUnRechargementMemeVieux() {
        Jetons jetons = new Jetons();
        String premier = jetons.nouveau();
        String second = jetons.nouveau();
        assertNotEquals(premier, second);
        assertFalse(jetons.dUnAutreChargement("caisse/" + premier + "/depot", "caisse"));
        assertFalse(jetons.dUnAutreChargement("caisse/" + second + "/retrait", "caisse"), "un double clic n'est pas un rechargement");
    }

    @Test void unJetonDUnAutreChargementEstReconnuSeulementPourSonGenre() {
        Jetons ancien = new Jetons();
        Jetons courant = new Jetons();
        String vieux = ancien.nouveau();
        assertTrue(courant.dUnAutreChargement("caisse/" + vieux + "/depot", "caisse"));
        assertTrue(courant.dUnAutreChargement("nom/" + vieux + "/valider", "nom"));
        assertFalse(courant.dUnAutreChargement("nom/" + vieux + "/valider", "caisse"), "le bouton d'une autre fenêtre n'est pas le sien");
        assertTrue(courant.dUnAutreChargement("caisse/0123456789abcdef/depot", "caisse"), "un jeton sans identifiant date d'avant");
        assertFalse(courant.dUnAutreChargement("caisse/sansgeste", "caisse"));
    }

    @Test void lesJetonsSontDesCaracteresPermisDansUneCleDeClic() {
        String jeton = new Jetons().nouveau();
        assertTrue(jeton.matches("[a-z0-9._-]+"), jeton);
        net.kyori.adventure.key.Key.key("shcasino", "caisse/" + jeton + "/depot");
    }
}
