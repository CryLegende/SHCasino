package org.Cry_Legende.sHCasino.machines;

import org.Cry_Legende.sHCasino.donnees.Operation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MachineTest {
    static final UUID ILE = new UUID(1, 1), J = new UUID(2, 1);

    static Machine simple() {
        return new Machine(1, new CleBloc("w", 0, 0, 0), "m", ILE, false, 100, "p", null, Machine.RecordGain.AUCUN, 0L);
    }

    @Test
    void instantaneEtRelectureDonnentLaMemeMachine() {
        Machine m = new Machine(7, new CleBloc("superiorworld", 10, 64, -3), "casino_machine_classique", ILE, true, 500_000,
                "classique", "Hall nord", new Machine.RecordGain(2_500_000, J, 99L), 1_000L);
        Operation.MachineEcrite e = m.instantane("opale");
        assertEquals(new Operation.MachineEcrite(7, "opale", "superiorworld", 10, 64, -3, "casino_machine_classique", ILE, true,
                500_000, "classique", "Hall nord", 2_500_000, J, 99L, 1_000L), e);
        Machine relue = Machine.depuis(e);
        assertEquals(m.instantane("opale"), relue.instantane("opale"));
    }

    @Test
    void sansRecordRienNEstEcrit() {
        Machine m = new Machine(1, new CleBloc("w", 0, 0, 0), "m", ILE, false, 100, "p", null, Machine.RecordGain.AUCUN, 0L);
        Operation.MachineEcrite e = m.instantane("opale");
        assertEquals(0, e.recordGain());
        assertNull(e.recordJoueur());
        assertNull(e.recordDate());
        assertEquals(Machine.RecordGain.AUCUN, Machine.depuis(e).record());
    }

    @Test
    void uneMachineSansIleEstRefusee() {
        Operation.MachineEcrite e = new Operation.MachineEcrite(1, "opale", "w", 0, 0, 0, "m", null, false, 100, "p", null, 0, null, null, 0);
        assertThrows(IllegalArgumentException.class, () -> Machine.depuis(e));
    }

    @Test
    void uneLigneDeBaseAvecUneMiseNulleEstRefusee() {
        Operation.MachineEcrite e = new Operation.MachineEcrite(1, "opale", "w", 0, 0, 0, "m", ILE, false, 0, "p", null, 0, null, null, 0);
        assertThrows(IllegalArgumentException.class, () -> Machine.depuis(e));
    }

    @Test
    void uneMachineSansMiseOuSansUnDeSesElementsEstRefusee() {
        CleBloc bloc = new CleBloc("w", 0, 0, 0);
        assertThrows(IllegalArgumentException.class,
                () -> new Machine(1, bloc, "m", ILE, false, 0, "p", null, Machine.RecordGain.AUCUN, 0L));
        assertThrows(IllegalArgumentException.class,
                () -> new Machine(1, bloc, "m", ILE, false, -5, "p", null, Machine.RecordGain.AUCUN, 0L));
        assertThrows(NullPointerException.class,
                () -> new Machine(1, null, "m", ILE, false, 100, "p", null, Machine.RecordGain.AUCUN, 0L));
        assertThrows(NullPointerException.class,
                () -> new Machine(1, bloc, null, ILE, false, 100, "p", null, Machine.RecordGain.AUCUN, 0L));
        assertThrows(NullPointerException.class,
                () -> new Machine(1, bloc, "m", null, false, 100, "p", null, Machine.RecordGain.AUCUN, 0L));
        assertThrows(NullPointerException.class,
                () -> new Machine(1, bloc, "m", ILE, false, 100, null, null, Machine.RecordGain.AUCUN, 0L));
        assertThrows(NullPointerException.class, () -> new Machine(1, bloc, "m", ILE, false, 100, "p", null, null, 0L));
    }

    @Test
    void lesReglagesChangentSurLeFilDuServeur() {
        Machine m = simple();
        m.ouverte(true);
        m.mise(900);
        m.profil("autre");
        m.nom("Hall");
        m.record(new Machine.RecordGain(5_000, J, 7L));
        m.occupee(true);
        assertTrue(m.ouverte());
        assertEquals(900, m.mise());
        assertEquals("autre", m.profil());
        assertEquals("Hall", m.nom());
        assertEquals(new Machine.RecordGain(5_000, J, 7L), m.record());
        assertTrue(m.occupee());
        assertEquals(new Operation.MachineEcrite(1, "opale", "w", 0, 0, 0, "m", ILE, true, 900, "autre", "Hall", 5_000, J, 7L, 0),
                m.instantane("opale"));
    }

    @Test
    void unReglageRefuseLaisseLaMachineTelleQuelle() {
        Machine m = simple();
        assertThrows(IllegalArgumentException.class, () -> m.mise(0));
        assertThrows(NullPointerException.class, () -> m.profil(null));
        assertThrows(NullPointerException.class, () -> m.record(null));
        assertEquals(100, m.mise());
        assertEquals("p", m.profil());
        assertEquals(Machine.RecordGain.AUCUN, m.record());
    }

    /**
     * Le jeu du modèle au moment de la pose ou du chargement reste sur la machine, pour qu'un retrait ne dépende pas de ce
     * que modeles.yml dit plus tard ; il ne s'écrit pas en base (relu de modeles.yml au démarrage).
     */
    @Test
    void leJeuDeLaPoseResteSurLaMachine() {
        Machine table = new Machine(7, new CleBloc("superiorworld", 10, 64, -3), "casino_table_roulette", ILE, true, 500_000,
                "europeenne", null, Machine.RecordGain.AUCUN, 1_000L, "roulette");
        assertEquals("roulette", table.jeu());
        assertNull(simple().jeu(), "le constructeur à dix arguments ne connaît pas le jeu");

        Operation.MachineEcrite e = table.instantane("opale");
        assertEquals(new Operation.MachineEcrite(7, "opale", "superiorworld", 10, 64, -3, "casino_table_roulette", ILE, true,
                500_000, "europeenne", null, 0, null, null, 1_000L), e, "le jeu ne s'écrit pas en base");
        assertEquals(18, Operation.MachineEcrite.class.getRecordComponents().length,
                "une colonne de mises et une d'options, pas de colonne de jeu");

        table.option("caisse", "non");
        Operation.MachineEcrite avecOption = table.instantane("opale");
        assertEquals("caisse=non", avecOption.options());
        assertEquals("non", Machine.depuis(avecOption, "pile-ou-face").option("caisse"), "l'option se relit de la base");
        table.option("caisse", null);
        assertNull(table.instantane("opale").options(), "sans option, rien dans la colonne");

        Machine relue = Machine.depuis(e, "machine-a-sous");
        assertEquals("machine-a-sous", relue.jeu());
        assertEquals(e, relue.instantane("opale"));
        assertNull(Machine.depuis(e).jeu());
    }

    @Test
    void uneMachineNeuveNEstNiRetireeNiOccupee() {
        Machine m = simple();
        assertFalse(m.retiree());
        assertFalse(m.occupee());
    }

    /** Les mises d'une table de duel se gardent en base, de la plus petite à la plus grande ; une valeur illisible ne perd pas la machine. */
    @Test
    void lesMisesPermisesSeGardentEnBase() {
        Machine m = new Machine(7, new CleBloc("superiorworld", 10, 64, -3), "casino_pile_ou_face", ILE, true, 500_000, "5", null,
                Machine.RecordGain.AUCUN, 1_000L, "pile-ou-face", List.of(500_000L, 100_000L));
        assertEquals(List.of(100_000L, 500_000L), m.mises());
        assertEquals("100000,500000", m.instantane("opale").mises());
        m.mises(List.of());
        assertNull(m.instantane("opale").mises());
        m.mises(java.util.Arrays.asList(500_000L, 0L, -5L, 500_000L, 100_000L));
        assertEquals(List.of(100_000L, 500_000L), m.mises(), "sans doublon ni valeur qui n'est pas positive");
        Operation.MachineEcrite ecrite = new Operation.MachineEcrite(1, "opale", "w", 0, 0, 0, "m", ILE, false, 100, "p", null, 0,
                null, null, 0, "500000,abc,100000,100000");
        assertEquals(List.of(100_000L, 500_000L), Machine.depuis(ecrite).mises());
        assertEquals(List.of(), Machine.depuis(new Operation.MachineEcrite(1, "opale", "w", 0, 0, 0, "m", ILE, false, 100, "p", null,
                0, null, null, 0, "abc")).mises());
        assertNull(new Operation.MachineEcrite(1, "opale", "w", 0, 0, 0, "m", ILE, false, 100, "p", null, 0, null, null, 0).mises(),
                "le constructeur à seize composantes ne choisit aucune mise");
        assertEquals(List.of(), simple().mises());
    }
}
