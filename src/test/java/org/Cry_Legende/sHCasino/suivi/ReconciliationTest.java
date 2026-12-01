package org.Cry_Legende.sHCasino.suivi;

import org.Cry_Legende.sHCasino.argent.ComptesFactices;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.Cry_Legende.sHCasino.ile.FermetureIle;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Registre;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReconciliationTest {
    static final UUID VIVANTE = new UUID(1, 1), MORTE = new UUID(1, 2), SANS_CHEF = new UUID(1, 3), CHEF = new UUID(3, 1);
    final Registre registre = new Registre();
    final Caisses caisses = new Caisses();
    final List<List<Operation>> lots = new ArrayList<>();
    final ComptesFactices comptes = new ComptesFactices();
    final Set<UUID> ilesConnues = new HashSet<>(Set.of(VIVANTE));
    final List<String> rapports = new ArrayList<>();
    GainsDus gains;
    FermetureIle fermeture;

    final Reconciliation.Rapport rapport = new Reconciliation.Rapport() {
        @Override
        public void rendue(UUID ile, UUID chef, int machines, long montant) {
            rapports.add("rendue " + ile + " " + chef + " " + machines + " " + montant);
        }

        @Override
        public void sansChef(UUID ile, long montant) {
            rapports.add("sansChef " + ile + " " + montant);
        }
    };

    @BeforeEach
    void preparer() {
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lots::add);
        gains = new GainsDus(ecrivain, comptes, () -> 9L, m -> { });
        fermeture = new FermetureIle(registre, caisses, gains, ecrivain, m -> { }, () -> 9L, l -> { });
    }

    Reconciliation.Bilan lancer(Map<UUID, UUID> chefs) {
        return Reconciliation.lancer(caisses, registre, fermeture, ilesConnues::contains, chefs, rapport);
    }

    @Test
    void laCaisseDUneIleDisparueRevientUneSeuleFoisAuDernierJoueurParUnGainDu() {
        caisses.de(VIVANTE).deposer(1_000);
        caisses.de(MORTE).deposer(2_500_000);
        registre.ajouter(new Machine(1, new CleBloc("w", 5, 64, 0), "casino_machine_classique", MORTE, true, 500_000, "classique",
                null, Machine.RecordGain.AUCUN, 0L));
        Reconciliation.Bilan b = lancer(Map.of(MORTE, CHEF));
        assertEquals(new Reconciliation.Bilan(1, 0, 2_500_000), b);
        assertEquals(List.of("rendue " + MORTE + " " + CHEF + " 1 2500000"), rapports);
        assertTrue(caisses.existante(MORTE).isEmpty());
        assertEquals(1_000, caisses.existante(VIVANTE).orElseThrow().solde(), "une île qui existe n'est pas touchée");
        assertTrue(registre.deLIle(MORTE).isEmpty());
        Operation.GainDuCree du = (Operation.GainDuCree) lots.get(0).get(0);
        assertEquals(FermetureIle.RAISON_ORPHELINE, du.raison());
        assertEquals(CHEF, du.joueur());
        assertEquals(new Operation.IleSupprimee(MORTE), lots.get(0).get(2));
        assertEquals(2_500_000L, comptes.solde(CHEF), "payé tout de suite quand le gain dû se règle");
    }

    @Test
    void relanceeElleNeRendPlusRienEtNePayePasDeuxFois() {
        caisses.de(MORTE).deposer(100_000);
        lancer(Map.of(MORTE, CHEF));
        int lotsApres = lots.size();
        long soldeApres = comptes.solde(CHEF);
        Reconciliation.Bilan seconde = lancer(Map.of(MORTE, CHEF));
        assertEquals(new Reconciliation.Bilan(0, 0, 0), seconde);
        assertEquals(lotsApres, lots.size());
        gains.connexion(CHEF);
        assertEquals(soldeApres, comptes.solde(CHEF));
    }

    @Test
    void uneCaisseSansJoueurConnuResteEtLaConsoleLeDit() {
        caisses.de(SANS_CHEF).deposer(300_000);
        Reconciliation.Bilan b = lancer(Map.of());
        assertEquals(new Reconciliation.Bilan(0, 1, 0), b);
        assertEquals(300_000, caisses.existante(SANS_CHEF).orElseThrow().solde());
        assertTrue(lots.isEmpty());
        assertEquals(List.of("sansChef " + SANS_CHEF + " 300000"), rapports);
    }

    @Test
    void uneCaisseVideOuDesMachinesSeulesSeNettoientSansPayerPersonne() {
        caisses.de(MORTE).deposer(0);
        registre.ajouter(new Machine(2, new CleBloc("w", 9, 64, 0), "casino_machine_classique", SANS_CHEF, false, 500_000,
                "classique", null, Machine.RecordGain.AUCUN, 0L));
        Reconciliation.Bilan b = lancer(Map.of());
        assertEquals(new Reconciliation.Bilan(2, 0, 0), b);
        assertTrue(registre.deLIle(SANS_CHEF).isEmpty());
        assertTrue(caisses.existante(MORTE).isEmpty());
        assertEquals(0L, comptes.solde(CHEF));
    }
}
