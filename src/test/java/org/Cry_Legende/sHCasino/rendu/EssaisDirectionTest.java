package org.Cry_Legende.sHCasino.rendu;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Quand réessayer de dessiner une machine dont BDC ne connaissait pas la direction à l'envoi de son chunk. */
class EssaisDirectionTest {

    /** Trois essais au plus, chacun plus loin que le précédent, puis plus rien. */
    @Test void troisEssaisDePlusEnPlusEspaces() {
        EssaisDirection essais = new EssaisDirection();
        int premier = essais.prochain(1);
        essais.arrive(1);
        int deuxieme = essais.prochain(1);
        essais.arrive(1);
        int troisieme = essais.prochain(1);
        essais.arrive(1);
        assertTrue(premier > 0 && premier <= 10, "le premier peu de ticks après : " + premier);
        assertTrue(deuxieme > premier && troisieme > deuxieme, premier + ", " + deuxieme + ", " + troisieme);
        assertEquals(-1, essais.prochain(1), "trois essais faits : plus rien");
        assertEquals(-1, essais.prochain(1));
    }

    /** Un seul essai attend à la fois : d'autres envois du chunk pendant ce temps n'en planifient pas d'autre. */
    @Test void unSeulEssaiEnAttenteParMachine() {
        EssaisDirection essais = new EssaisDirection();
        int premier = essais.prochain(1);
        assertTrue(premier > 0);
        for (int i = 0; i < 50; i++) {
            assertEquals(-1, essais.prochain(1), "un essai attend déjà");
        }
        essais.arrive(1);
        assertTrue(essais.prochain(1) > premier, "l'essai arrivé n'a compté qu'une fois");
    }

    @Test void lesMachinesSontIndependantes() {
        EssaisDirection essais = new EssaisDirection();
        int premier = essais.prochain(1);
        assertEquals(premier, essais.prochain(2));
        essais.arrive(2);
        assertTrue(essais.prochain(2) > premier);
        assertEquals(-1, essais.prochain(1), "la machine 1 attend toujours le sien");
    }

    /** Une machine enfin dessinée, ou partie, oublie ses essais : sa place ne reste pas en mémoire. */
    @Test void uneMachineDessineeOuPartieOublieSesEssais() {
        EssaisDirection essais = new EssaisDirection();
        int premier = essais.prochain(1);
        essais.arrive(1);
        essais.prochain(1);
        essais.arrive(1);
        essais.prochain(1);
        essais.oublier(1);
        assertEquals(0, essais.suivies());
        assertEquals(premier, essais.prochain(1), "repartie de zéro");
        essais.oublier(1);
        essais.arrive(1);
        assertEquals(0, essais.suivies(), "un essai qui arrive après l'oubli ne laisse rien");
    }
}
