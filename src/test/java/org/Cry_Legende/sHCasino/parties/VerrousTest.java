package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VerrousTest {

    static final UUID A = new UUID(2, 1), B = new UUID(2, 2), ILE = new UUID(1, 1);

    static Machine machine(long id) {
        return new Machine(id, new CleBloc("w", (int) id, 64, 0), "casino_machine_classique", ILE, true, 500_000, "classique",
                null, Machine.RecordGain.AUCUN, 0L);
    }

    @Test void unTourParMachineEtParJoueur() {
        Verrous v = new Verrous();
        Machine m1 = machine(1), m2 = machine(2);
        assertNull(v.libre(A, m1));
        v.prendre(A, m1);
        assertTrue(m1.occupee());
        assertTrue(v.joue(A));
        assertEquals(Refus.TOUR_EN_COURS, v.libre(A, m1));
        assertEquals(Refus.TOUR_EN_COURS, v.libre(A, m2));
        assertEquals(Refus.OCCUPEE, v.libre(B, m1));
        assertNull(v.libre(B, m2));
        v.rendre(A, m1);
        assertFalse(m1.occupee());
        assertFalse(v.joue(A));
        assertNull(v.libre(B, m1));
    }

    @Test void prendreSansEtreLibreLeve() {
        Verrous v = new Verrous();
        Machine m = machine(1);
        v.prendre(A, m);
        assertThrows(IllegalStateException.class, () -> v.prendre(B, m));
    }

    @Test void rendreDeuxFoisOuLeVerrouDUnAutreNeCasseRien() {
        Verrous v = new Verrous();
        Machine m = machine(1);
        v.prendre(A, m);
        v.rendre(B, m);
        assertTrue(m.occupee(), "B ne rend pas le verrou de A");
        v.rendre(A, m);
        v.rendre(A, m);
        assertFalse(m.occupee());
    }
}
