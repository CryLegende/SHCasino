package org.Cry_Legende.sHCasino.machines;

import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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

    @Test void leProfilPasseAuSuivantEnBoucleEtSEcrit() {
        Machine m = poser(1, ILE, true, 500_000);
        List<String> profils = List.of("classique", "prudente", "audacieuse");
        assertTrue(reglages.changerProfil(m, profils).ok());
        assertEquals("prudente", m.profil());
        assertEquals("prudente", ((Operation.MachineEcrite) lots.get(0).get(0)).profil());
        reglages.changerProfil(m, profils);
        reglages.changerProfil(m, profils);
        assertEquals("classique", m.profil(), "après le dernier vient le premier");
        m.profil("retire-du-fichier");
        reglages.changerProfil(m, profils);
        assertEquals("classique", m.profil(), "un profil qui n'est plus permis laisse la place au premier");
    }

    @Test void unSeulProfilOuAucunNeChangeRienEtNEcritRien() {
        Machine m = poser(1, ILE, true, 500_000);
        assertTrue(reglages.changerProfil(m, List.of("classique")).ok());
        assertTrue(reglages.changerProfil(m, List.of()).ok());
        assertEquals("classique", m.profil());
        assertTrue(lots.isEmpty());
    }

    @Test void profilEtNomSontRefusesPendantUnePartieEtPourUneMachineRetiree() {
        Machine m = poser(1, ILE, true, 500_000);
        m.occupee(true);
        assertEquals(Reglages.Echec.PARTIE_EN_COURS, reglages.changerProfil(m, List.of("classique", "prudente")).echec());
        assertEquals(Reglages.Echec.PARTIE_EN_COURS, reglages.renommer(m, "Ma machine").echec());
        assertEquals("classique", m.profil());
        assertNull(m.nom());
        assertTrue(lots.isEmpty());
        m.occupee(false);
        registre.retirer(m);
        assertEquals(Reglages.Echec.RETIREE, reglages.renommer(m, "Ma machine").echec());
        assertEquals(Reglages.Echec.RETIREE, reglages.changerProfil(m, List.of("classique", "prudente")).echec());
    }

    @Test void leNomSEcritEtUnNomVideRendLeNomDuModele() {
        Machine m = poser(1, ILE, true, 500_000);
        assertTrue(reglages.renommer(m, "Le Jackpot").ok());
        assertEquals("Le Jackpot", m.nom());
        assertEquals("Le Jackpot", ((Operation.MachineEcrite) lots.get(0).get(0)).nom());
        assertTrue(reglages.renommer(m, null).ok());
        assertNull(m.nom());
        assertNull(((Operation.MachineEcrite) lots.get(1).get(0)).nom());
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

    // --- Pile ou Face --------------------------------------------------------------------------------------------------

    Machine table(long id, String profil) {
        Machine m = new Machine(id, new CleBloc("superiorworld", (int) id * 3, 64, 0), "casino_pile_ou_face", ILE, true, 500_000,
                profil, null, Machine.RecordGain.AUCUN, 0L, "pile-ou-face");
        registre.ajouter(m);
        return m;
    }

    @Test void basculerUneMiseLaRetireOuLaRemet() {
        List<Machine> apres = new ArrayList<>();
        Reglages r = new Reglages(registre, Ecrivain.synchronePourTests(lots::add), "opale", apres::add);
        Machine m = table(1, "5");
        assertTrue(r.basculerMise(m, 500_000, MISES).ok());
        assertEquals(List.of(100_000L, 2_500_000L, 12_500_000L, 50_000_000L), m.mises());
        assertEquals("100000,2500000,12500000,50000000", ((Operation.MachineEcrite) lots.get(0).get(0)).mises());
        assertTrue(r.basculerMise(m, 500_000, MISES).ok());
        assertEquals(List.of(), m.mises(), "la liste complète s'écrit vide");
        assertNull(((Operation.MachineEcrite) lots.get(1).get(0)).mises());
        assertEquals(2, apres.size());
        assertTrue(r.basculerMise(m, 100_000, MISES).ok());
        assertTrue(r.basculerMise(m, 2_500_000, MISES).ok());
        assertEquals(List.of(500_000L, 12_500_000L, 50_000_000L), m.mises());
        assertTrue(r.basculerMise(m, 2_500_000, MISES).ok());
        assertEquals(List.of(500_000L, 2_500_000L, 12_500_000L, 50_000_000L), m.mises(), "rangée dans l'ordre du serveur");
    }

    @Test void laDerniereMiseNeSEteintPas() {
        List<Machine> apres = new ArrayList<>();
        Reglages r = new Reglages(registre, Ecrivain.synchronePourTests(lots::add), "opale", apres::add);
        Machine m = table(1, "5");
        m.mises(List.of(500_000L));
        Reglages.Issue issue = r.basculerMise(m, 500_000, MISES);
        assertEquals(Reglages.Echec.DERNIERE_MISE, issue.echec());
        assertEquals(List.of(500_000L), m.mises());
        assertTrue(lots.isEmpty());
        assertTrue(apres.isEmpty());
    }

    @Test void pendantUnVolRienNeChange() {
        Machine m = table(1, "5");
        m.occupee(true);
        assertEquals(Reglages.Echec.PARTIE_EN_COURS, reglages.basculerMise(m, 500_000, MISES).echec());
        assertEquals(Reglages.Echec.PARTIE_EN_COURS, reglages.changerCommission(m, List.of(2, 5, 10), false).echec());
        assertEquals("5", m.profil());
        assertEquals(List.of(), m.mises());
        assertTrue(lots.isEmpty());
    }

    @Test void laCommissionTourneEnBoucle() {
        Machine m = table(1, "5");
        List<Integer> commissions = List.of(2, 5, 10);
        assertTrue(reglages.changerCommission(m, commissions, false).ok());
        assertEquals("10", m.profil());
        assertEquals("10", ((Operation.MachineEcrite) lots.get(0).get(0)).profil());
        reglages.changerCommission(m, commissions, false);
        assertEquals("2", m.profil());
        reglages.changerCommission(m, commissions, false);
        assertEquals("5", m.profil());
        reglages.changerCommission(m, commissions, true);
        assertEquals("2", m.profil());
        reglages.changerCommission(m, commissions, true);
        assertEquals("10", m.profil());
        m.profil("7");
        reglages.changerCommission(m, commissions, false);
        assertEquals("10", m.profil());
        m.profil("x");
        reglages.changerCommission(m, commissions, false);
        assertEquals("2", m.profil());
        m.profil("x");
        reglages.changerCommission(m, commissions, true);
        assertEquals("10", m.profil());
    }

    @Test void uneTableDeDuelRetireeRefuse() {
        Machine m = table(1, "5");
        registre.retirer(m);
        assertEquals(Reglages.Echec.RETIREE, reglages.basculerMise(m, 500_000, MISES).echec());
        assertEquals(Reglages.Echec.RETIREE, reglages.changerCommission(m, List.of(2, 5, 10), false).echec());
        assertTrue(lots.isEmpty());
    }
}
