package org.Cry_Legende.sHCasino.dialogues;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Un bouton de la fenêtre ne vaut que pour sa fenêtre et que pour un de ses boutons : une clé trafiquée ne fait rien. */
class DialogueChoixTest {

    @Test void leBoutonDeLaFenetreDeCeJetonSeReconnaitParSonNumero() {
        assertEquals(0, DialogueChoix.bouton("choix/ab.cd/0", "ab.cd", 2));
        assertEquals(1, DialogueChoix.bouton("choix/ab.cd/1", "ab.cd", 2));
    }

    @Test void unAutreJetonUnNumeroHorsDesBoutonsOuIllisibleNeFaitRien() {
        assertEquals(-1, DialogueChoix.bouton("choix/ab.cd/0", "autre.jeton", 2));
        assertEquals(-1, DialogueChoix.bouton("choix/ab.cd/2", "ab.cd", 2));
        assertEquals(-1, DialogueChoix.bouton("choix/ab.cd/-1", "ab.cd", 2));
        assertEquals(-1, DialogueChoix.bouton("choix/ab.cd/un", "ab.cd", 2));
        assertEquals(-1, DialogueChoix.bouton("choix/ab.cd/", "ab.cd", 2));
        assertEquals(-1, DialogueChoix.bouton("caisse/ab.cd/0", "ab.cd", 2));
        assertEquals(-1, DialogueChoix.bouton("choix/ab.cd/0", "ab.cd", 0), "une fenêtre sans bouton d'action n'en a aucun à cliquer");
    }
}
