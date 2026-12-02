package org.Cry_Legende.sHCasino.suivi;

import org.Cry_Legende.sHCasino.donnees.Operation;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GagnantsTest {
    static final UUID ILE = new UUID(1, 1), NINA = new UUID(2, 1), LUC = new UUID(2, 2);

    static Operation.PartieJouee partie(long machine, UUID joueur, long gain, long date) {
        return new Operation.PartieJouee(date, machine, ILE, joueur, "machine-a-sous", 100, 0, gain, "x", date);
    }

    @Test void seulsLesGainsSeGardentLePlusRecentEnPremier() {
        Gagnants g = new Gagnants(id -> id.equals(NINA) ? "Nina" : null);
        g.accept(partie(7, NINA, 500, 1));
        g.accept(partie(7, LUC, 0, 2));
        g.accept(partie(7, LUC, 900, 3));
        g.accept(new Operation.SoldeCaisse(ILE, 5, 5));
        assertEquals(java.util.List.of(new Gagnants.Gain(LUC.toString(), 900, 3), new Gagnants.Gain("Nina", 500, 1)), g.derniers(7));
        assertTrue(g.derniers(8).isEmpty());
    }

    /** Une part de la mise rendue (un bac de la Cascade sous ×1) n'est pas un gain : elle n'entre pas dans les derniers gains. */
    @Test void unePartDeLaMiseNEstPasUnGain() {
        Gagnants g = new Gagnants(id -> "Nina");
        g.accept(partie(7, NINA, 40, 1));
        assertTrue(g.derniers(7).isEmpty(), "×0,4 de la mise");
        g.accept(partie(7, NINA, 99, 2));
        assertTrue(g.derniers(7).isEmpty(), "un centime de moins que la mise");
        g.accept(partie(7, NINA, 100, 3));
        assertEquals(java.util.List.of(new Gagnants.Gain("Nina", 100, 3)), g.derniers(7), "la mise rendue est un gain");
    }

    @Test void dixGainsAuPlusParMachineEtUneMachineRetireeSOublie() {
        Gagnants g = new Gagnants(id -> "Nina");
        for (int i = 1; i <= 15; i++) {
            g.accept(partie(7, NINA, i * 100L, i));
        }
        g.accept(partie(8, NINA, 100, 1));
        assertEquals(Gagnants.TAILLE, g.derniers(7).size());
        assertEquals(1_500, g.derniers(7).get(0).gain());
        assertEquals(600, g.derniers(7).get(9).gain(), "le 6e est le plus ancien gardé");
        g.oublier(7);
        assertTrue(g.derniers(7).isEmpty());
        assertEquals(1, g.derniers(8).size());
    }
}
