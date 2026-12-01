package org.Cry_Legende.sHCasino.caisse;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CaisseTest {

    static final UUID ILE = new UUID(1, 1);
    static final UUID AUTRE = new UUID(1, 2);

    @Test void reserveEtDisponible() {
        Caisse c = new Caisse(ILE, 1_000);
        assertTrue(c.reserver(800));
        assertEquals(200, c.disponible());
        assertFalse(c.reserver(201));
        assertEquals(800, c.reserve());
    }

    @Test void retraitPlafonneParLaReserve() {
        Caisse c = new Caisse(ILE, 100);
        c.reserver(80);
        assertFalse(c.retirer(30));
        assertTrue(c.retirer(20));
        assertEquals(80, c.solde());
        assertEquals(0, c.disponible());
    }

    @Test void partieGagnee() {
        Caisse c = new Caisse(ILE, 1_000);
        c.reserver(500);                 // gain maximum de la partie
        c.encaisser(98);                 // mise 100, taxe 2
        c.payerSurReserve(500, 300);
        assertEquals(798, c.solde());
        assertEquals(0, c.reserve());
    }

    @Test void gainPlusGrandQueLaReserveRefuse() {
        Caisse c = new Caisse(ILE, 1_000);
        c.reserver(100);
        assertThrows(IllegalArgumentException.class, () -> c.payerSurReserve(100, 101));
        // le refus ne touche à rien
        assertEquals(1_000, c.solde());
        assertEquals(100, c.reserve());
    }

    @Test void montantsNegatifsRefuses() {
        Caisse c = new Caisse(ILE, 0);
        assertThrows(IllegalArgumentException.class, () -> c.deposer(-1));
        assertThrows(IllegalArgumentException.class, () -> c.encaisser(-1));
        assertThrows(IllegalArgumentException.class, () -> c.reserver(-1));
        assertThrows(IllegalArgumentException.class, () -> c.retirer(-1));
        assertThrows(IllegalArgumentException.class, () -> c.payerSurReserve(-1, 0));
        assertThrows(IllegalArgumentException.class, () -> c.payerSurReserve(0, -1));
        assertThrows(IllegalStateException.class, () -> c.liberer(1));
        assertThrows(IllegalArgumentException.class, () -> c.liberer(-1));
        assertThrows(IllegalArgumentException.class, () -> new Caisse(ILE, -1));
    }

    @Test void taxe() {
        assertEquals(10_000, Taxe.sur(500_000, new BigDecimal("2")));
        assertEquals(0, Taxe.sur(1, new BigDecimal("2")));
        assertEquals(1, Taxe.sur(50, new BigDecimal("2")));
    }

    @Test void taxeArrondieAuCentInferieur() {
        assertEquals(1, Taxe.sur(99, new BigDecimal("2")));       // 1,98
        assertEquals(0, Taxe.sur(49, new BigDecimal("2")));       // 0,98
        assertEquals(2, Taxe.sur(150, new BigDecimal("1.5")));    // 2,25
        assertEquals(0, Taxe.sur(500_000, BigDecimal.ZERO));
        assertEquals(0, Taxe.sur(0, new BigDecimal("2")));
        assertEquals(Long.MAX_VALUE, Taxe.sur(Long.MAX_VALUE, new BigDecimal("100")));
        assertThrows(IllegalArgumentException.class, () -> Taxe.sur(-1, new BigDecimal("2")));
        assertThrows(IllegalArgumentException.class, () -> Taxe.sur(100, new BigDecimal("-0.1")));
        assertThrows(IllegalArgumentException.class, () -> Taxe.sur(100, new BigDecimal("100.1")));
    }

    @Test void versionChangeAChaqueMouvement() {
        Caisse c = new Caisse(ILE, 0);
        long v = c.version();
        c.deposer(5);
        assertTrue(c.version() > v);
        v = c.version();
        assertTrue(c.reserver(3));
        assertTrue(c.version() > v);
        v = c.version();
        c.encaisser(1);
        assertTrue(c.version() > v);
        v = c.version();
        c.payerSurReserve(3, 2);
        assertTrue(c.version() > v);
        v = c.version();
        assertTrue(c.retirer(1));
        assertTrue(c.version() > v);
        assertTrue(c.reserver(1));
        v = c.version();
        c.liberer(1);
        assertTrue(c.version() > v);
    }

    @Test void refusNeChangePasLaVersion() {
        Caisse c = new Caisse(ILE, 10);
        long v = c.version();
        assertFalse(c.reserver(11));
        assertFalse(c.retirer(11));
        assertThrows(IllegalArgumentException.class, () -> c.deposer(-1));
        assertEquals(v, c.version());
    }

    @Test void libererRendLaReserve() {
        Caisse c = new Caisse(ILE, 100);
        c.reserver(60);
        c.liberer(60);
        assertEquals(0, c.reserve());
        assertEquals(100, c.disponible());
        assertThrows(IllegalStateException.class, () -> c.liberer(1));
    }

    @Test void payerSurReservePerdante() {
        // le joueur perd : la réserve est rendue, la mise (moins la taxe) reste dans la caisse
        Caisse c = new Caisse(ILE, 1_000);
        c.reserver(500);
        c.encaisser(98);
        c.payerSurReserve(500, 0);
        assertEquals(1_098, c.solde());
        assertEquals(0, c.reserve());
        assertEquals(1_098, c.disponible());
    }

    @Test void payerSurReserveRefuseUneReserveQuiNExistePas() {
        Caisse c = new Caisse(ILE, 1_000);
        c.reserver(100);
        assertThrows(IllegalStateException.class, () -> c.payerSurReserve(101, 50));
        assertEquals(1_000, c.solde());
        assertEquals(100, c.reserve());
    }

    @Test void gainPuiseDansLaReserveSeulement() {
        // deux parties en même temps : la réserve de l'une ne sert pas à payer l'autre
        Caisse c = new Caisse(ILE, 1_000);
        c.reserver(400);
        c.reserver(400);
        c.payerSurReserve(400, 400);
        assertEquals(600, c.solde());
        assertEquals(400, c.reserve());
        assertEquals(200, c.disponible());
    }

    @Test void deposerEtRetirerLibre() {
        Caisse c = new Caisse(ILE, 0);
        c.deposer(500);
        assertTrue(c.retirer(500));
        assertEquals(0, c.solde());
        assertFalse(c.retirer(1));
    }

    @Test void montantsNuls() {
        Caisse c = new Caisse(ILE, 0);
        long v = c.version();
        assertTrue(c.reserver(0));
        assertTrue(c.retirer(0));
        c.deposer(0);
        c.encaisser(0);
        c.liberer(0);
        c.payerSurReserve(0, 0);
        assertEquals(0, c.solde());
        assertEquals(v, c.version());
    }

    @Test void depassementRefuse() {
        Caisse c = new Caisse(ILE, Long.MAX_VALUE);
        assertThrows(ArithmeticException.class, () -> c.deposer(1));
        assertThrows(ArithmeticException.class, () -> c.encaisser(1));
        assertEquals(Long.MAX_VALUE, c.solde());
        assertEquals(ILE, c.ile());
    }

    @Test void registreCreeAZeroEtGardeLaMemeCaisse() {
        Caisses caisses = new Caisses();
        assertTrue(caisses.existante(ILE).isEmpty());
        Caisse c = caisses.de(ILE);
        assertEquals(0, c.solde());
        assertSame(c, caisses.de(ILE));
        assertEquals(Optional.of(c), caisses.existante(ILE));
        assertEquals(1, caisses.toutes().size());
    }

    @Test void registreCharge() {
        Caisses caisses = new Caisses();
        caisses.charger(Map.of(ILE, 1_234L, AUTRE, 9L));
        assertEquals(2, caisses.toutes().size());
        assertEquals(1_234, caisses.de(ILE).solde());
        assertEquals(9, caisses.de(AUTRE).solde());
    }

    /** I2 : une deuxième lecture détacherait les caisses déjà servies et écraserait leur solde. */
    @Test void registreSeChargeUneSeuleFois() {
        Caisses caisses = new Caisses();
        caisses.charger(Map.of(ILE, 1_234L));
        Caisse servie = caisses.de(ILE);
        servie.deposer(66);
        IllegalStateException refus = assertThrows(IllegalStateException.class, () -> caisses.charger(Map.of(ILE, 5L)));
        assertTrue(refus.getMessage().contains("une seule fois"), refus.getMessage());
        assertSame(servie, caisses.de(ILE), "la caisse servie reste celle du registre");
        assertEquals(1_300, servie.solde(), "son solde n'est pas écrasé par la lecture");
        assertThrows(IllegalStateException.class, () -> caisses.charger(Map.of()), "même une lecture vide est refusée");
    }

    /** I2 : un registre qui a déjà servi (caisse créée avant la lecture) ne se charge plus. */
    @Test void registreDejaServiNeSeChargePas() {
        Caisses caisses = new Caisses();
        caisses.de(AUTRE).deposer(9);
        assertThrows(IllegalStateException.class, () -> caisses.charger(Map.of(ILE, 1_234L)));
        assertTrue(caisses.existante(ILE).isEmpty(), "rien de la lecture n'est mis en place");
        assertEquals(9, caisses.de(AUTRE).solde());
    }

    @Test void registreAvecUnSoldeNegatifNeChargeRien() {
        Caisses caisses = new Caisses();
        assertThrows(IllegalArgumentException.class, () -> caisses.charger(Map.of(ILE, 1_234L, AUTRE, -1L)));
        assertEquals(0, caisses.toutes().size(), "aucune caisse mise en place");
    }

    @Test void registreRetireUneIle() {
        Caisses caisses = new Caisses();
        Caisse c = caisses.de(ILE);
        assertSame(c, caisses.retirerIle(ILE));
        assertTrue(caisses.existante(ILE).isEmpty());
        assertNull(caisses.retirerIle(ILE));
        assertNotSame(c, caisses.de(ILE));
    }

    @Test void toutesEstUneCopie() {
        Caisses caisses = new Caisses();
        caisses.de(ILE);
        caisses.de(AUTRE);
        for (Caisse c : caisses.toutes()) {
            caisses.retirerIle(c.ile());   // ne casse pas le parcours
        }
        assertEquals(0, caisses.toutes().size());
    }
}
