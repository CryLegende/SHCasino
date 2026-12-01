package org.Cry_Legende.sHCasino.commandes;

import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Vecteur;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ViseeTest {
    static final UUID ILE = new UUID(1, 1);

    static Machine machine(long id, String monde, int x, int y, int z) {
        return new Machine(id, new CleBloc(monde, x, y, z), "m", ILE, true, 100, "p", null, Machine.RecordGain.AUCUN, 0L);
    }

    @Test
    void laMachineLaPlusProcheDuRegardEstVisee() {
        Machine devant = machine(1, "w", 5, 64, 0);
        Machine decalee = machine(2, "w", 5, 64, 1);
        Vecteur oeil = new Vecteur(0.5, 64.5, 0.5);
        assertEquals(1, Visee.machine("w", oeil, new Vecteur(1, 0, 0), List.of(decalee, devant)).orElseThrow().id());
    }

    @Test
    void rienDerriereRienTropLoinRienDansUnAutreMonde() {
        Vecteur oeil = new Vecteur(0.5, 64.5, 0.5);
        assertTrue(Visee.machine("w", oeil, new Vecteur(-1, 0, 0), List.of(machine(1, "w", 5, 64, 0))).isEmpty());
        assertTrue(Visee.machine("w", oeil, new Vecteur(1, 0, 0), List.of(machine(1, "w", 12, 64, 0))).isEmpty());
        assertTrue(Visee.machine("w", oeil, new Vecteur(1, 0, 0), List.of(machine(1, "autre", 5, 64, 0))).isEmpty());
        assertTrue(Visee.machine("w", oeil, new Vecteur(0, 1, 0), List.of(machine(1, "w", 5, 64, 0))).isEmpty());
    }
}
