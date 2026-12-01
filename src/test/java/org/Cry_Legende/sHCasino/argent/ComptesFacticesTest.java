package org.Cry_Legende.sHCasino.argent;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Le faux compte des tests suit le contrat de PorteMonnaie comme ArgentVault : refus et pannes ne bougent rien. */
class ComptesFacticesTest {

    static final UUID J = new UUID(2, 1);
    final ComptesFactices comptes = new ComptesFactices();

    @Test void unMontantNegatifLeveCommeArgentVault() {
        comptes.soldes.put(J, 1_000L);
        assertThrows(IllegalArgumentException.class, () -> comptes.retirer(J, -5));
        assertThrows(IllegalArgumentException.class, () -> comptes.deposer(J, -5));
        assertEquals(1_000L, comptes.solde(J));
    }

    @Test void unDepotRefuseOuEnPanneNeBougeRien() {
        comptes.refuseDepot = true;
        assertFalse(comptes.deposer(J, 300));
        comptes.refuseDepot = false;
        comptes.planteDepot = true;
        assertThrows(IllegalStateException.class, () -> comptes.deposer(J, 300));
        assertEquals(0L, comptes.soldes.getOrDefault(J, 0L));
    }

    @Test void unRetraitRefuseOuEnPanneNeBougeRien() {
        comptes.soldes.put(J, 1_000L);
        comptes.refuseRetrait = true;
        assertFalse(comptes.retirer(J, 300));
        comptes.refuseRetrait = false;
        comptes.planteRetrait = true;
        assertThrows(IllegalStateException.class, () -> comptes.retirer(J, 300));
        assertEquals(1_000L, comptes.solde(J));
    }
}
