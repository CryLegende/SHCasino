package org.Cry_Legende.sHCasino.parties;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les séries de billes : ce qu'une rafale compte, quand une bille est seule, quand la série dit son résultat. */
class RafalesTest {

    static final UUID A = new UUID(2, 1), B = new UUID(2, 2);
    static final long MACHINE = 7, MISE = 5_000;

    long ms = 10_000;
    final Rafales rafales = new Rafales(() -> ms);

    /** Une bille de MISE lâchée par A. */
    Rafales.Serie lancer() {
        return rafales.lancer(A, MACHINE, MISE).serie();
    }

    @Test void uneBilleQuiTombeSeuleReferemeSaSerieEtSeDitCommeUnePartieOrdinaire() {
        Rafales.Serie serie = lancer();
        assertEquals(1, serie.billes());
        assertFalse(serie.rafale(), "une seule bille lâchée : pas une rafale");
        assertFalse(rafales.enRafale(MACHINE));
        Rafales.Posee posee = rafales.poser(A, MACHINE, 2_000);
        assertTrue(posee.seule());
        assertNull(rafales.de(MACHINE), "rien ne reste à dire : le résultat de la partie a été dit à sa fin");
        assertTrue(serie.terminee());
        // la bille suivante ouvre une série neuve
        Rafales.Serie suivante = lancer();
        assertEquals(1, suivante.billes());
        assertEquals(5_000, suivante.mise());
    }

    @Test void uneSecondeBilleLanceeEnFaitUneRafaleDontLesBillesNeParlentPlusUneAUne() {
        lancer();
        assertFalse(rafales.enRafale(MACHINE));
        Rafales.Serie serie = lancer();
        assertTrue(rafales.enRafale(MACHINE), "dès la seconde bille, la première qui tombe se compte sans parler");
        Rafales.Posee premiere = rafales.poser(A, MACHINE, 2_000);
        assertFalse(premiere.seule());
        assertSame(serie, premiere.serie());
        assertEquals(1, serie.enVol());
        assertEquals(2_000, serie.gagne(), "ce que rend une bille tombée se compte, jamais celle qui roule");
        assertEquals(10_000, serie.mise());
        assertEquals(2, serie.billes());
        // la dernière tombe aussi : toujours pas seule, la série reste ouverte jusqu'à son contrôle
        assertFalse(rafales.poser(A, MACHINE, 11_000 * 5).seule());
        assertNotNull(rafales.de(MACHINE));
        assertEquals(0, serie.enVol());
    }

    @Test void laRafaleDitSonResultatUneSeuleFoisQuandPlusRienNeRouleEtQuAucuneBilleNeVient() {
        rafales.lancer(A, MACHINE, MISE);
        rafales.lancer(A, MACHINE, MISE);
        Rafales.Serie serie = rafales.lancer(A, MACHINE, MISE).serie();
        rafales.poser(A, MACHINE, 2_000);
        int versionApresLaPremiere = rafales.version(serie);
        rafales.poser(A, MACHINE, 0);
        rafales.poser(A, MACHINE, 55_000);
        int derniere = rafales.version(serie);
        // le contrôle lancé par une bille plus ancienne ne dit rien : la dernière a le sien
        assertNull(rafales.verifier(MACHINE, versionApresLaPremiere).bilan());
        Rafales.Controle fin = rafales.verifier(MACHINE, derniere);
        assertNotNull(fin.bilan());
        assertEquals(new Rafales.Bilan(A, MACHINE, 3, 15_000, 57_000, 0), fin.bilan());
        assertEquals(Rafales.Issue.GAGNE, fin.bilan().issue());
        assertTrue(serie.terminee());
        assertNull(rafales.de(MACHINE));
        // dit une seule fois : un second contrôle ne trouve plus rien
        assertNull(rafales.verifier(MACHINE, derniere).bilan());
    }

    @Test void uneBilleLanceeAvantLaFinRepousseLeResultatEtLaSerieContinue() {
        rafales.lancer(A, MACHINE, MISE);
        Rafales.Serie serie = rafales.lancer(A, MACHINE, MISE).serie();
        rafales.poser(A, MACHINE, 0);
        rafales.poser(A, MACHINE, 0);
        int version = rafales.version(serie);
        // une bille part avant la fin du délai : la série est la même, le contrôle de la version d'avant ne dit plus rien
        Rafales.Serie meme = rafales.lancer(A, MACHINE, MISE).serie();
        assertSame(serie, meme);
        assertNull(rafales.verifier(MACHINE, version).bilan());
        assertNull(rafales.verifier(MACHINE, rafales.version(serie)).bilan(), "une bille roule encore");
        rafales.poser(A, MACHINE, 0);
        Rafales.Bilan bilan = rafales.verifier(MACHINE, rafales.version(serie)).bilan();
        assertEquals(3, bilan.billes());
        assertEquals(15_000, bilan.mise());
        assertEquals(Rafales.Issue.PERDU, bilan.issue());
    }

    @Test void leResultatAttendQueLeTitreDUneFeteAitFiniDeSeLire() {
        rafales.lancer(A, MACHINE, MISE);
        Rafales.Serie serie = rafales.lancer(A, MACHINE, MISE).serie();
        rafales.poser(A, MACHINE, 55_000);
        // un gros gain : son titre se lit encore 3 secondes
        serie.attendreJusqua(ms + 3_000);
        rafales.poser(A, MACHINE, 0);
        int version = rafales.version(serie);
        Rafales.Controle trop = rafales.verifier(MACHINE, version);
        assertNull(trop.bilan(), "le résultat ne recouvre pas le titre");
        assertEquals(60, trop.attendre(), "le temps qu'il reste, en ticks");
        assertNotNull(rafales.de(MACHINE));
        ms += 1_020;
        assertEquals(40, rafales.verifier(MACHINE, version).attendre());
        ms += 1_980;
        assertNotNull(rafales.verifier(MACHINE, version).bilan());
    }

    @Test void unAutreJoueurQuiPrendLaMachineLibreFermeLaSerieDAvantAvecSonBilan() {
        rafales.lancer(A, MACHINE, MISE);
        rafales.lancer(A, MACHINE, MISE);
        rafales.poser(A, MACHINE, 3_000);
        rafales.poser(A, MACHINE, 1_000);
        Rafales.Lancement b = rafales.lancer(B, MACHINE, MISE);
        assertNotNull(b.precedent(), "la rafale de A se dit tout de suite");
        assertEquals(new Rafales.Bilan(A, MACHINE, 2, 10_000, 4_000, 0), b.precedent());
        assertEquals(Rafales.Issue.RENDU, b.precedent().issue(), "une part de la mise revient");
        assertEquals(B, b.serie().joueur());
        assertEquals(1, b.serie().billes());
    }

    @Test void uneBilleDUnAutreJoueurOuSansSerieEstSeule() {
        // le casino rechargé en cours de partie : le jeu ne connaît pas la série de la bille
        assertTrue(rafales.poser(A, MACHINE, 1_000).seule());
        assertNull(rafales.poser(A, MACHINE, 1_000).serie());
        lancer();
        assertTrue(rafales.poser(B, MACHINE, 1_000).seule(), "la série de A n'est pas touchée par une bille de B");
        assertNotNull(rafales.de(MACHINE));
    }

    @Test void uneIssueSeLitSurLeTotalDeLaSerie() {
        assertEquals(Rafales.Issue.PERDU, new Rafales.Bilan(A, 1, 4, 20_000, 0, 0).issue());
        assertEquals(Rafales.Issue.RENDU, new Rafales.Bilan(A, 1, 4, 20_000, 19_999, 0).issue());
        assertEquals(Rafales.Issue.GAGNE, new Rafales.Bilan(A, 1, 4, 20_000, 20_000, 0).issue());
        assertEquals("rendu", Rafales.Issue.RENDU.cle());
    }

    /** Une caisse vide ou un solde trop bas se dit une fois par rafale, pas à chaque clic que le jeu répète. */
    @Test void unRefusDejaLuNeSeRemontrePasTantQuAucuneBilleNeParte() {
        Rafales.Serie serie = lancer();
        assertFalse(serie.refusDit(Refus.CAISSE), "la première fois, il se dit");
        assertTrue(serie.refusDit(Refus.CAISSE));
        assertTrue(serie.refusDit(Refus.CAISSE));
        assertFalse(serie.refusDit(Refus.SOLDE), "un autre refus se dit");
        assertFalse(serie.refusDit(Refus.CAISSE), "et le précédent se redit après lui");
        // une bille lâchée : la situation a changé, le refus suivant se dit de nouveau
        assertTrue(serie.refusDit(Refus.CAISSE));
        lancer();
        assertFalse(serie.refusDit(Refus.CAISSE));
    }

    @Test void unGainGardeParLEconomieSeCompteDansLeBilan() {
        rafales.lancer(A, MACHINE, MISE);
        Rafales.Serie serie = rafales.lancer(A, MACHINE, MISE).serie();
        rafales.poser(A, MACHINE, 12_000);
        rafales.poser(A, MACHINE, 0);
        serie.garder(12_000);
        Rafales.Bilan bilan = rafales.verifier(MACHINE, rafales.version(serie)).bilan();
        assertEquals(12_000, bilan.gardes());
        assertEquals(12_000, bilan.gagne());
    }

    @Test void chaqueMachineATaSerieEtLesNumerosDeControleNeSeRepetentPas() {
        Rafales.Serie un = rafales.lancer(A, 1, MISE).serie();
        Rafales.Serie deux = rafales.lancer(B, 2, MISE).serie();
        assertNotSame(un, deux);
        assertTrue(rafales.version(un) != rafales.version(deux));
        int avant = rafales.version(un);
        rafales.lancer(A, 1, MISE);
        assertTrue(rafales.version(un) != avant);
    }

    private static void assertSame(Object attendu, Object lu) {
        org.junit.jupiter.api.Assertions.assertSame(attendu, lu);
    }

    private static void assertNotSame(Object a, Object b) {
        org.junit.jupiter.api.Assertions.assertNotSame(a, b);
    }
}
