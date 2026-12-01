package org.Cry_Legende.sHCasino.machines;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RegistreTest {
    static final UUID ILE = new UUID(1, 1), AUTRE = new UUID(1, 2);
    final CleBloc a = new CleBloc("superiorworld", 10, 64, -3);
    final CleBloc b = new CleBloc("superiorworld", 40, 64, 40);

    static Machine machine(long id, UUID ile, CleBloc bloc, boolean ouverte) {
        return new Machine(id, bloc, "casino_machine_classique", ile, ouverte, 500_000, "classique", null, Machine.RecordGain.AUCUN, 0L);
    }

    @Test
    void ajouterEtRetrouverPartout() {
        Registre r = new Registre();
        Machine m = machine(1, ILE, a, false);
        assertTrue(r.ajouter(m));
        assertSame(m, r.a(a).orElseThrow());
        assertSame(m, r.parId(1).orElseThrow());
        assertEquals(List.of(m), List.copyOf(r.duChunk(a.chunk())));
        assertEquals(List.of(m), List.copyOf(r.deLIle(ILE)));
        assertTrue(r.deLIle(AUTRE).isEmpty());
        assertEquals(List.of(m), List.copyOf(r.toutes()));
    }

    @Test
    void unBlocDejaPrisRefuseLaSecondeMachine() {
        Registre r = new Registre();
        assertTrue(r.ajouter(machine(1, ILE, a, false)));
        assertFalse(r.ajouter(machine(2, ILE, a, false)));
        assertTrue(r.parId(2).isEmpty());
        assertEquals(1, r.deLIle(ILE).size());
    }

    @Test
    void retirerVideTousLesIndexEtUneMachineRetireeNeRevientPas() {
        Registre r = new Registre();
        Machine m = machine(1, ILE, a, true);
        r.ajouter(m);
        r.retirer(m);
        assertTrue(m.retiree());
        assertTrue(r.a(a).isEmpty());
        assertTrue(r.parId(1).isEmpty());
        assertTrue(r.duChunk(a.chunk()).isEmpty());
        assertTrue(r.deLIle(ILE).isEmpty());
        assertFalse(r.ajouter(m));
    }

    @Test
    void retirerUneMachineQuiNEstPasCelleDuRegistreNeTouchePasALaPresente() {
        Registre r = new Registre();
        Machine presente = machine(1, ILE, a, false);
        r.ajouter(presente);
        r.retirer(machine(1, ILE, a, false));
        assertSame(presente, r.a(a).orElseThrow());
        assertSame(presente, r.parId(1).orElseThrow());
        assertEquals(1, r.deLIle(ILE).size());
    }

    @Test
    void ouvertesNeCompteQueLesMachinesOuvertesDeLIle() {
        Registre r = new Registre();
        r.ajouter(machine(1, ILE, a, true));
        r.ajouter(machine(2, ILE, b, false));
        r.ajouter(machine(3, AUTRE, new CleBloc("superiorworld", 900, 64, 900), true));
        assertEquals(1, r.ouvertes(ILE));
        assertEquals(1, r.ouvertes(AUTRE));
    }

    @Test
    void chargerRendLeNombreGarde() {
        Registre r = new Registre();
        assertEquals(1, r.charger(List.of(machine(1, ILE, a, false), machine(2, ILE, a, false))));
        assertEquals(1, r.toutes().size());
    }

    @Test
    void chunkDUneCoordonneeNegative() {
        assertEquals(new CleChunk("w", -1, -1), new CleBloc("w", -1, 0, -16).chunk());
        assertEquals(new CleChunk("w", 0, 0), new CleBloc("w", 15, 0, 0).chunk());
        assertEquals(new CleChunk("w", 1, -2), new CleBloc("w", 16, 0, -17).chunk());
    }

    @Test
    void lesListesRenduesSontDesCopies() {
        Registre r = new Registre();
        Machine m = machine(1, ILE, a, false);
        r.ajouter(m);
        r.ajouter(machine(2, ILE, b, false));
        var duChunk = r.duChunk(a.chunk());
        var deLIle = r.deLIle(ILE);
        var toutes = r.toutes();
        r.retirer(m);
        assertEquals(1, duChunk.size());
        assertEquals(2, deLIle.size());
        assertEquals(2, toutes.size());
    }

    @Test
    void ajoutEtRetraitEnMemeTempsNePerdentAucuneMachine() throws Exception {
        ExecutorService fils = Executors.newFixedThreadPool(2);
        int perdues = 0;
        try {
            for (int i = 0; i < 20_000; i++) {
                Registre r = new Registre();
                Machine ancienne = machine(1, ILE, a, false);
                Machine nouvelle = machine(2, ILE, b, false);
                r.ajouter(ancienne);
                CyclicBarrier depart = new CyclicBarrier(2);
                Future<?> ajout = fils.submit(() -> { depart.await(); r.ajouter(nouvelle); return null; });
                Future<?> retrait = fils.submit(() -> { depart.await(); r.retirer(ancienne); return null; });
                ajout.get();
                retrait.get();
                if (!List.copyOf(r.deLIle(ILE)).equals(List.of(nouvelle)) || r.duChunk(b.chunk()).size() != 1 || r.parId(1).isPresent()) {
                    perdues++;
                }
            }
        } finally {
            fils.shutdownNow();
        }
        assertEquals(0, perdues);
    }
}
