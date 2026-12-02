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

    // ---- la rafale : plusieurs billes tiennent la machine ----

    @Test void leJoueurQuiTientLaMachineYLacheDAutresBillesEtElleSeLibereAvecLaDerniere() {
        Verrous v = new Verrous();
        Machine m1 = machine(1), m2 = machine(2);
        v.prendreEnRafale(A, m1);
        assertEquals(1, v.enCours(m1));
        assertNull(v.libreEnRafale(A, m1), "A y lâche une autre bille");
        assertEquals(Refus.TOUR_EN_COURS, v.libre(A, m1), "une machine à sous refuserait ce second tour");
        v.prendreEnRafale(A, m1);
        v.prendreEnRafale(A, m1);
        assertEquals(3, v.enCours(m1));
        assertEquals(A, v.tenuePar(m1));
        assertEquals(Refus.OCCUPEE, v.libreEnRafale(B, m1), "un autre joueur lit « machine occupée »");
        assertEquals(Refus.TOUR_EN_COURS, v.libreEnRafale(A, m2), "et A n'a qu'une machine à la fois");
        v.rendre(A, m1);
        v.rendre(A, m1);
        assertTrue(m1.occupee(), "une bille roule encore");
        assertTrue(v.joue(A));
        assertEquals(Refus.OCCUPEE, v.libreEnRafale(B, m1));
        v.rendre(A, m1);
        assertFalse(m1.occupee());
        assertFalse(v.joue(A));
        assertEquals(0, v.enCours(m1));
        assertNull(v.tenuePar(m1));
        assertNull(v.libreEnRafale(B, m1));
    }

    @Test void unVerrouRenduDeTropOuParUnAutreNeLibereRien() {
        Verrous v = new Verrous();
        Machine m = machine(1);
        v.prendreEnRafale(A, m);
        v.prendreEnRafale(A, m);
        v.rendre(B, m);
        assertEquals(2, v.enCours(m), "le verrou d'un autre ne rend rien");
        v.rendre(A, m);
        v.rendre(A, m);
        v.rendre(A, m);
        v.rendre(A, m);
        assertFalse(m.occupee());
        assertEquals(0, v.enCours(m));
        v.prendreEnRafale(B, m);
        assertEquals(1, v.enCours(m), "le compte repart de zéro pour le joueur suivant");
        assertEquals(B, v.tenuePar(m));
    }

    @Test void laPremiereBilleDUneRafalePrendLaMachineLibreEtRefuseUnAutreJoueur() {
        Verrous v = new Verrous();
        Machine m = machine(1);
        v.prendreEnRafale(A, m);
        assertTrue(m.occupee());
        assertThrows(IllegalStateException.class, () -> v.prendreEnRafale(B, m));
        assertEquals(1, v.enCours(m));
    }
}
