package org.Cry_Legende.sHCasino.dialogues;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class DialogueMontantTest {

    /** Un bouton ne vaut que pour la fenêtre qui vient de s'ouvrir : le jeton de l'ancienne n'ouvre rien. */
    @Test void leBoutonSeLitAvecLeJetonDeLaFenetreCourante() {
        assertEquals(DialogueMontant.Sens.DEPOT, DialogueMontant.sens("caisse/1a2b/depot", "1a2b"));
        assertEquals(DialogueMontant.Sens.RETRAIT, DialogueMontant.sens("caisse/1a2b/retrait", "1a2b"));
        assertNull(DialogueMontant.sens("caisse/ffff/depot", "1a2b"), "jeton d'une ancienne fenêtre");
        assertNull(DialogueMontant.sens("caisse/1a2b/autre", "1a2b"));
        assertNull(DialogueMontant.sens("caisse/1a2b/depot/en-trop", "1a2b"));
        assertNull(DialogueMontant.sens("texte/1a2b", "1a2b"));
    }
}
