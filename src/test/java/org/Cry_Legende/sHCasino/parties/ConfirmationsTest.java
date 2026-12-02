package org.Cry_Legende.sHCasino.parties;

import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfirmationsTest {

    static final UUID A = new UUID(2, 1), B = new UUID(2, 2);
    /** Un clic droit maintenu se répète tous les 4 ticks (200 ms) ; les valeurs livrées dans config.yml. */
    static final long REPETITION = 200, MAINTIEN = 250, RELACHE = 300;
    final AtomicLong maintenant = new AtomicLong(1_000);
    final Confirmations c = new Confirmations(maintenant::get);

    @Test void unSeulClicNeConfirmePas() {
        assertFalse(c.confirmer(A, 1, 500_000, 5_000));
    }

    @Test void secondClicDansLaFenetrePuisChaqueClicJoue() {
        assertFalse(c.confirmer(A, 1, 500_000, 5_000));
        maintenant.addAndGet(5_000);
        assertTrue(c.confirmer(A, 1, 500_000, 5_000));
        maintenant.addAndGet(600_000);
        assertTrue(c.confirmer(A, 1, 500_000, 5_000), "confirmée jusqu'au départ du joueur");
    }

    @Test void secondClicTropTardRedemande() {
        assertFalse(c.confirmer(A, 1, 500_000, 5_000));
        maintenant.addAndGet(5_001);
        assertFalse(c.confirmer(A, 1, 500_000, 5_000));
        maintenant.addAndGet(1_000);
        assertTrue(c.confirmer(A, 1, 500_000, 5_000));
    }

    @Test void uneAutreMiseRedemande() {
        c.confirmer(A, 1, 500_000, 5_000);
        assertTrue(c.confirmer(A, 1, 500_000, 5_000));
        assertFalse(c.confirmer(A, 1, 2_500_000, 5_000), "le propriétaire a changé la mise");
    }

    @Test void chaqueMachineEtChaqueJoueurASaConfirmation() {
        c.confirmer(A, 1, 500_000, 5_000);
        c.confirmer(A, 1, 500_000, 5_000);
        assertFalse(c.confirmer(A, 2, 500_000, 5_000));
        assertFalse(c.confirmer(B, 1, 500_000, 5_000));
    }

    @Test void departEtMachineRetireeEffacent() {
        c.confirmer(A, 1, 500_000, 5_000);
        c.confirmer(A, 1, 500_000, 5_000);
        c.oublier(A);
        assertFalse(c.confirmer(A, 1, 500_000, 5_000));
        c.confirmer(B, 3, 500_000, 5_000);
        c.confirmer(B, 3, 500_000, 5_000);
        c.oublierMachine(3);
        assertFalse(c.confirmer(B, 3, 500_000, 5_000));
    }

    // --- clic maintenu (ruling Q1) ----------------------------------------------------------------------------------

    /** Le premier clic d'un clic maintenu compte, ses répétitions non, aussi longtemps qu'il dure. */
    @Test void lesRepetitionsDUnClicMaintenuNeComptentPas() {
        assertTrue(c.compte(A, 1, MAINTIEN, RELACHE), "le premier clic est un vrai clic");
        for (int i = 0; i < 50; i++) {
            maintenant.addAndGet(REPETITION);
            assertFalse(c.compte(A, 1, MAINTIEN, RELACHE), "répétition " + i);
        }
    }

    /** Relâcher puis recliquer : le clic compte dès qu'il suit le dernier de 300 ms au moins, pas avant. */
    @Test void relacherPuisRecliquerCompte() {
        c.compte(A, 1, MAINTIEN, RELACHE);
        maintenant.addAndGet(REPETITION);
        assertFalse(c.compte(A, 1, MAINTIEN, RELACHE));
        maintenant.addAndGet(299);
        assertFalse(c.compte(A, 1, MAINTIEN, RELACHE), "299 ms après le dernier clic maintenu : toujours maintenu");
        maintenant.addAndGet(RELACHE);
        assertTrue(c.compte(A, 1, MAINTIEN, RELACHE), "300 ms sans clic : relâché puis recliqué");
        maintenant.addAndGet(MAINTIEN);
        assertTrue(c.compte(A, 1, MAINTIEN, RELACHE), "hors clic maintenu, 250 ms suffisent entre deux clics");
    }

    /** Deux vrais clics espacés de 250 ms ou plus comptent tous les deux ; à 249 ms le second est un clic maintenu. */
    @Test void lePremierEcartDecideDuClicMaintenu() {
        assertTrue(c.compte(A, 1, MAINTIEN, RELACHE));
        maintenant.addAndGet(MAINTIEN);
        assertTrue(c.compte(A, 1, MAINTIEN, RELACHE));
        maintenant.addAndGet(MAINTIEN - 1);
        assertFalse(c.compte(A, 1, MAINTIEN, RELACHE));
    }

    /** Un clic maintenu ne vaut que pour son joueur et sa machine. */
    @Test void leClicMaintenuEstParJoueurEtParMachine() {
        c.compte(A, 1, MAINTIEN, RELACHE);
        assertTrue(c.compte(A, 2, MAINTIEN, RELACHE), "même joueur, autre machine");
        assertTrue(c.compte(B, 1, MAINTIEN, RELACHE), "même machine, autre joueur");
        assertFalse(c.compte(A, 1, MAINTIEN, RELACHE));
    }

    /** Un clic maintenu ne confirme jamais : le service ne demande la confirmation qu'aux clics qui comptent. */
    @Test void unClicMaintenuNeConfirmePas() {
        assertTrue(c.compte(A, 1, MAINTIEN, RELACHE));
        assertFalse(c.confirmer(A, 1, 500_000, 5_000), "premier clic : à confirmer");
        for (int i = 0; i < 10; i++) {
            maintenant.addAndGet(REPETITION);
            assertFalse(c.compte(A, 1, MAINTIEN, RELACHE), "maintenu : n'arrive jamais à confirmer");
        }
        maintenant.addAndGet(RELACHE);
        assertTrue(c.compte(A, 1, MAINTIEN, RELACHE));
        assertTrue(c.confirmer(A, 1, 500_000, 5_000), "relâché puis recliqué dans la fenêtre : confirmé");
    }

    @Test void sansClicMaintenuToutCompte() {
        assertTrue(c.compte(A, 1, 0, 0));
        assertTrue(c.compte(A, 1, 0, 0), "même instant");
    }

    @Test void departEtMachineRetireeOublientLesClics() {
        c.compte(A, 1, MAINTIEN, RELACHE);
        c.oublier(A);
        assertTrue(c.compte(A, 1, MAINTIEN, RELACHE), "le joueur est revenu : son premier clic compte");
        c.compte(B, 3, MAINTIEN, RELACHE);
        c.oublierMachine(3);
        assertTrue(c.compte(B, 3, MAINTIEN, RELACHE));
    }

    // --- la rafale : mise confirmée et cadence ---------------------------------------------------------------------------

    /** Un clic maintenu de la Cascade peut jouer, mais seulement une mise que son joueur a confirmée lui-même. */
    @Test void laMiseSeLitConfirmeeSansJamaisLaConfirmer() {
        assertFalse(c.confirmee(A, 1, 500_000), "rien n'a été confirmé");
        assertFalse(c.confirmer(A, 1, 500_000, 5_000));
        assertFalse(c.confirmee(A, 1, 500_000), "le premier clic n'a pas confirmé : la lire ne le fait pas non plus");
        assertTrue(c.confirmer(A, 1, 500_000, 5_000));
        assertTrue(c.confirmee(A, 1, 500_000));
        assertFalse(c.confirmee(A, 1, 2_500_000), "une autre mise redemande");
        assertFalse(c.confirmee(A, 2, 500_000), "chaque machine a la sienne");
        assertFalse(c.confirmee(B, 1, 500_000), "et chaque joueur");
    }

    /** Une bille de plus part quand 4 ticks entiers ont passé depuis la dernière, au tick le plus proche. */
    @Test void laCadenceSeCompteEnTicksEntiersAuPlusProche() {
        assertTrue(c.cadence(A, 1, 4), "aucune bille encore");
        c.lancer(A, 1);
        for (long ms : new long[]{0, 50, 100, 149, 174}) {
            maintenant.set(1_000 + ms);
            assertFalse(c.cadence(A, 1, 4), ms + " ms : moins de 4 ticks");
        }
        for (long ms : new long[]{175, 200, 224, 400}) {
            maintenant.set(1_000 + ms);
            assertTrue(c.cadence(A, 1, 4), ms + " ms : 4 ticks");
        }
        maintenant.set(1_000 + 249);
        assertFalse(c.cadence(A, 1, 6), "6 ticks demandés : 250 ms");
        maintenant.set(1_000 + 275);
        assertTrue(c.cadence(A, 1, 6));
    }

    @Test void laCadenceEstParJoueurEtParMachineEtSOublie() {
        c.lancer(A, 1);
        assertTrue(c.cadence(B, 1, 4), "une bille d'un autre joueur ne retient pas celui-ci");
        assertTrue(c.cadence(A, 2, 4), "ni celle d'une autre machine");
        assertFalse(c.cadence(A, 1, 4));
        c.oublier(A);
        assertTrue(c.cadence(A, 1, 4));
        c.lancer(B, 3);
        c.oublierMachine(3);
        assertTrue(c.cadence(B, 3, 4));
    }
}
