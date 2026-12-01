package org.Cry_Legende.sHCasino.machines;

import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReglagesTest {
    static final UUID ILE = new UUID(1, 1), AUTRE = new UUID(1, 2);
    static final List<Long> MISES = List.of(100_000L, 500_000L, 2_500_000L, 12_500_000L, 50_000_000L);
    final Registre registre = new Registre();
    final List<List<Operation>> lots = new ArrayList<>();
    final Reglages reglages = new Reglages(registre, Ecrivain.synchronePourTests(lots::add), "opale");

    Machine poser(long id, UUID ile, boolean ouverte, long mise) {
        Machine m = new Machine(id, new CleBloc("superiorworld", (int) id * 3, 64, 0), "casino_machine_classique", ile, ouverte,
                mise, "classique", null, Machine.RecordGain.AUCUN, 0L);
        registre.ajouter(m);
        return m;
    }

    @Test void ouvrirEcritLaMachine() {
        Machine m = poser(1, ILE, false, 500_000);
        assertTrue(reglages.basculer(m, 12, true).ok());
        assertTrue(m.ouverte());
        assertTrue(((Operation.MachineEcrite) lots.get(0).get(0)).ouverte());
        assertTrue(reglages.basculer(m, 12, true).ok());
        assertFalse(m.ouverte());
    }

    @Test void leMaximumDeMachinesOuvertesParIle() {
        poser(1, ILE, true, 500_000);
        poser(2, ILE, true, 500_000);
        poser(3, AUTRE, true, 500_000);
        Machine m = poser(4, ILE, false, 500_000);
        Reglages.Issue i = reglages.basculer(m, 2, true);
        assertEquals(Reglages.Echec.MAX_OUVERTES, i.echec());
        assertEquals(2, i.ouvertes());
        assertEquals(2, i.max());
        assertFalse(m.ouverte());
        assertTrue(lots.isEmpty());
        assertTrue(reglages.basculer(registre.parId(1).orElseThrow(), 2, true).ok(), "fermer reste possible");
    }

    @Test void fermerPendantUnePartieEstRefuse() {
        Machine m = poser(1, ILE, true, 500_000);
        m.occupee(true);
        assertEquals(Reglages.Echec.PARTIE_EN_COURS, reglages.basculer(m, 12, true).echec());
        assertTrue(m.ouverte());
    }

    /** Une machine retirée (cassée, île supprimée) ne se règle plus et ne réécrit pas sa ligne en base. */
    @Test void uneMachineRetireeNeSeRegleNiNeSEcrit() {
        Machine m = poser(1, ILE, false, 500_000);
        registre.retirer(m);
        assertEquals(Reglages.Echec.RETIREE, reglages.basculer(m, 12, true).echec());
        assertEquals(Reglages.Echec.RETIREE, reglages.changerMise(m, MISES, false).echec());
        assertFalse(m.ouverte());
        assertEquals(500_000, m.mise());
        assertTrue(lots.isEmpty(), "rien n'est réécrit pour une machine supprimée");
    }

    @Test void unJeuSansMoteurNeSOuvrePasMaisSeFerme() {
        Machine fermee = poser(1, ILE, false, 500_000);
        assertEquals(Reglages.Echec.JEU_INDISPONIBLE, reglages.basculer(fermee, 12, false).echec());
        Machine ouverte = poser(2, ILE, true, 500_000);
        assertTrue(reglages.basculer(ouverte, 12, false).ok());
    }

    @Test void miseSuivanteEtPrecedenteEnBoucle() {
        Machine m = poser(1, ILE, false, 500_000);
        reglages.changerMise(m, MISES, false);
        assertEquals(2_500_000, m.mise());
        reglages.changerMise(m, MISES, true);
        reglages.changerMise(m, MISES, true);
        assertEquals(100_000, m.mise());
        reglages.changerMise(m, MISES, true);
        assertEquals(50_000_000, m.mise());
        reglages.changerMise(m, MISES, false);
        assertEquals(100_000, m.mise());
        assertEquals(5, lots.size(), "chaque changement écrit la machine");
    }

    @Test void uneMiseQuiNExistePlusRejointLaListe() {
        assertEquals(2_500_000, Reglages.voisine(MISES, 700_000, false));
        assertEquals(500_000, Reglages.voisine(MISES, 700_000, true));
    }

    @Test void changerLaMisePendantUnePartieEstRefuse() {
        Machine m = poser(1, ILE, true, 500_000);
        m.occupee(true);
        assertEquals(Reglages.Echec.PARTIE_EN_COURS, reglages.changerMise(m, MISES, false).echec());
        assertEquals(500_000, m.mise());
    }

    /** L'étiquette de la machine se relit après chaque réglage fait. */
    @Test void unReglageFaitPrevientLAffichage() {
        List<Machine> prevenues = new ArrayList<>();
        Reglages avecAffichage = new Reglages(registre, Ecrivain.synchronePourTests(lots::add), "opale", prevenues::add);
        Machine m = poser(1, ILE, false, 500_000);
        assertTrue(avecAffichage.basculer(m, 12, true).ok());
        assertTrue(avecAffichage.changerMise(m, MISES, false).ok());
        assertEquals(List.of(m, m), prevenues);
    }

    @Test void unReglageRefuseNePrevientPas() {
        List<Machine> prevenues = new ArrayList<>();
        Reglages avecAffichage = new Reglages(registre, Ecrivain.synchronePourTests(lots::add), "opale", prevenues::add);
        Machine occupee = poser(1, ILE, true, 500_000);
        occupee.occupee(true);
        assertEquals(Reglages.Echec.PARTIE_EN_COURS, avecAffichage.basculer(occupee, 12, true).echec());
        assertEquals(Reglages.Echec.PARTIE_EN_COURS, avecAffichage.changerMise(occupee, MISES, false).echec());
        Machine retiree = poser(2, ILE, false, 500_000);
        registre.retirer(retiree);
        assertEquals(Reglages.Echec.RETIREE, avecAffichage.basculer(retiree, 12, true).echec());
        assertEquals(Reglages.Echec.RETIREE, avecAffichage.changerMise(retiree, MISES, false).echec());
        Machine deTrop = poser(3, ILE, false, 500_000);
        assertEquals(Reglages.Echec.MAX_OUVERTES, avecAffichage.basculer(deTrop, 1, true).echec());
        assertEquals(Reglages.Echec.JEU_INDISPONIBLE, avecAffichage.basculer(deTrop, 12, false).echec());
        assertTrue(prevenues.isEmpty(), prevenues.toString());
    }

    /** Un affichage en panne ne défait pas le réglage : la machine est ouverte et écrite. */
    @Test void unAffichageQuiLeveNeDefaitPasLeReglage() {
        Reglages enPanne = new Reglages(registre, Ecrivain.synchronePourTests(lots::add), "opale", m -> {
            throw new IllegalStateException("affichage en panne");
        });
        Machine m = poser(1, ILE, false, 500_000);
        assertTrue(enPanne.basculer(m, 12, true).ok());
        assertTrue(m.ouverte());
        assertEquals(1, lots.size());
        assertTrue(((Operation.MachineEcrite) lots.get(0).get(0)).ouverte());
        assertTrue(enPanne.changerMise(m, MISES, false).ok());
        assertEquals(2_500_000, m.mise());
        assertEquals(2, lots.size());
    }

    // --- au-delà du brief --------------------------------------------------------------------------------------------

    @Test void unRefusDOuvertureNEcritRien() {
        Machine m = poser(1, ILE, false, 500_000);
        assertEquals(Reglages.Echec.JEU_INDISPONIBLE, reglages.basculer(m, 12, false).echec());
        assertFalse(m.ouverte());
        assertTrue(lots.isEmpty(), "un refus n'écrit rien");
    }

    @Test void ouvrirPendantUnePartieEstRefuseAussi() {
        Machine m = poser(1, ILE, false, 500_000);
        m.occupee(true);
        assertEquals(Reglages.Echec.PARTIE_EN_COURS, reglages.basculer(m, 12, true).echec());
        assertFalse(m.ouverte());
        assertTrue(lots.isEmpty());
    }

    /** Le staff a baissé le maximum sous le nombre de machines déjà ouvertes : elles se ferment, aucune ne se rouvre. */
    @Test void unMaximumBaisseLaisseFermerMaisPasOuvrir() {
        Machine a = poser(1, ILE, true, 500_000);
        Machine b = poser(2, ILE, true, 500_000);
        Machine c = poser(3, ILE, true, 500_000);
        Machine d = poser(4, ILE, false, 500_000);
        assertEquals(Reglages.Echec.MAX_OUVERTES, reglages.basculer(d, 1, true).echec());
        assertTrue(reglages.basculer(a, 1, true).ok());
        assertTrue(reglages.basculer(b, 1, true).ok());
        assertEquals(1, registre.ouvertes(ILE));
        assertEquals(Reglages.Echec.MAX_OUVERTES, reglages.basculer(a, 1, true).echec(), "une île à son maximum ne rouvre pas");
        assertTrue(reglages.basculer(c, 1, true).ok(), "la dernière se ferme");
        assertTrue(reglages.basculer(d, 1, true).ok());
    }

    @Test void leMaximumEstCeluiDeLIleSeulement() {
        poser(1, AUTRE, true, 500_000);
        poser(2, AUTRE, true, 500_000);
        Machine m = poser(3, ILE, false, 500_000);
        assertTrue(reglages.basculer(m, 1, true).ok(), "les machines de l'autre île ne comptent pas");
    }

    @Test void lEcritureEstLEtatCompletDeLaMachineAvecLeServeur() {
        Machine m = poser(7, ILE, false, 500_000);
        m.nom("La Chance");
        reglages.changerMise(m, MISES, false);
        reglages.basculer(m, 12, true);
        assertEquals(2, lots.size());
        assertEquals(1, lots.get(1).size(), "un seul enregistrement par réglage");
        Operation.MachineEcrite ecrite = (Operation.MachineEcrite) lots.get(1).get(0);
        assertEquals(m.instantane("opale"), ecrite);
        assertTrue(ecrite.ouverte());
        assertEquals(2_500_000, ecrite.mise());
        assertEquals("La Chance", ecrite.nom());
        assertEquals("opale", ecrite.serveur());
    }

    @Test void changerLaMiseAvecUneSeuleMiseNeBougePas() {
        Machine m = poser(1, ILE, false, 500_000);
        assertTrue(reglages.changerMise(m, List.of(500_000L), false).ok());
        assertEquals(500_000, m.mise());
        assertTrue(reglages.changerMise(m, List.of(500_000L), true).ok());
        assertEquals(500_000, m.mise());
    }

    @Test void voisineAuxBornesDeLaListe() {
        assertEquals(100_000, Reglages.voisine(MISES, 50_000_000, false), "après la plus grande, la plus petite");
        assertEquals(50_000_000, Reglages.voisine(MISES, 100_000, true), "avant la plus petite, la plus grande");
        assertEquals(100_000, Reglages.voisine(MISES, 10, false), "une mise sous la liste rejoint la plus petite");
        assertEquals(50_000_000, Reglages.voisine(MISES, 10, true), "…et la précédente fait le tour");
        assertEquals(100_000, Reglages.voisine(MISES, 99_000_000, false), "une mise au-dessus de la liste fait le tour");
        assertEquals(50_000_000, Reglages.voisine(MISES, 99_000_000, true));
    }
}
