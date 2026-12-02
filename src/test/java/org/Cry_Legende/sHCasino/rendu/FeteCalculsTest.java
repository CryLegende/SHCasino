package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.Settings;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FeteCalculsTest {

    private static Settings.Fete livree() {
        YamlConfiguration c = YamlConfiguration.loadConfiguration(new InputStreamReader(
                FeteCalculsTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        return Settings.lire(c).fete();
    }

    /** Les paliers livrés : petit dès le premier gain, beau à ×5, gros à ×20 (celui des roulettes), jackpot à ×50. */
    @Test
    void lesPaliersLivresSeSuivent() {
        Settings.Fete fete = livree();
        assertNull(fete.palier(-1));
        assertEquals("petit", fete.palier(150).id());
        assertEquals("petit", fete.palier(499).id());
        assertEquals("beau", fete.palier(500).id());
        assertEquals("beau", fete.palier(1_500).id());
        assertEquals("gros", fete.palier(2_500).id());
        assertEquals("jackpot", fete.palier(5_000).id());
        assertEquals("jackpot", fete.palier(10_000).id());
        assertTrue(fete.palier(5_000).feux() > fete.palier(2_500).feux());
        assertTrue(fete.palier(2_500).pieces() > fete.palier(500).pieces() && fete.palier(500).pieces() > 0);
        assertTrue(fete.palier(2_500).annonceIle() && !fete.palier(500).annonceIle());
        // les titres des gros gains attendent que la machine ait réagi ; ceux sans titre viennent tout de suite
        assertEquals(0, fete.palier(150).titreApresTicks());
        assertEquals(0, fete.palier(500).titreApresTicks());
        assertTrue(fete.palier(5_000).titreApresTicks() > fete.palier(2_500).titreApresTicks()
                && fete.palier(2_500).titreApresTicks() > 0);
    }

    /** Chaque pièce touche le sol au bout du saut, quel que soit son tirage, et ne passe jamais sous le sol. */
    @Test
    void unePieceToucheLeSolAuBoutDuSaut() {
        Settings.Pieces p = livree().pieces();
        for (double r : new double[]{0, 0.5, 1}) {
            FeteCalculs.Tirage tirage = new FeteCalculs.Tirage(r, r, r, 1, 30, 1);
            List<FeteCalculs.Place> places = FeteCalculs.saut(new double[]{10.5, 65.56, 3.5}, new double[]{0, 0, -1}, 65.05, p, tirage);
            FeteCalculs.Place sol = places.stream().filter(pl -> pl.tick() == p.sautTicks()).findFirst().orElseThrow();
            assertEquals(65.05, sol.y(), 1e-9);
            assertEquals(FeteCalculs.TANGAGE_SOL, sol.pitch());
            assertTrue(sol.z() < 3.5 - 0.5, "elle part vers l'avant de la machine : " + sol.z());
            for (FeteCalculs.Place place : places) {
                assertTrue(place.y() >= 65.05 - 1e-9, "jamais sous le sol : " + place);
            }
            assertTrue(places.stream().anyMatch(pl -> pl.y() > 65.56 + 0.3), "elle monte avant de retomber");
            assertEquals(p.sautTicks() + (int) Math.round(p.poseTicks() * 1.0), places.getLast().tick(), "la pose suit le sol");
        }
    }

    /** Entre deux places, une pièce tourne de moins d'un demi-tour : le client la voit tourner dans le bon sens. */
    @Test
    void unePieceTourneDansLeBonSens() {
        Settings.Pieces p = livree().pieces();
        List<FeteCalculs.Place> places = FeteCalculs.saut(new double[]{0, 1, 0}, new double[]{1, 0, 0}, 0, p,
                new FeteCalculs.Tirage(0.5, 0.5, 0.5, 0, 0, -1));
        for (int i = 1; i < places.size(); i++) {
            assertTrue(Math.abs(places.get(i).yaw() - places.get(i - 1).yaw()) < 180, places.get(i) + " après " + places.get(i - 1));
        }
    }

    /** Le vol finit sur le gagnant au tick du vol, de plus en plus vite. */
    @Test
    void unePieceArriveSurLeGagnant() {
        Settings.Pieces p = livree().pieces();
        FeteCalculs.Place sol = new FeteCalculs.Place(12, 0, 64, 0, 0, 90);
        List<FeteCalculs.Place> vol = FeteCalculs.vol(sol, new double[]{2, 65, 2}, p);
        FeteCalculs.Place fin = vol.getLast();
        assertEquals(p.volTicks(), fin.tick());
        assertEquals(2, fin.x(), 1e-9);
        assertEquals(65, fin.y(), 1e-9);
        assertEquals(2, fin.z(), 1e-9);
        double premier = Math.hypot(vol.getFirst().x() - sol.x(), vol.getFirst().z() - sol.z());
        double dernier = Math.hypot(fin.x() - vol.get(vol.size() - 2).x(), fin.z() - vol.get(vol.size() - 2).z());
        assertTrue(dernier > premier, "elle accélère : " + premier + " puis " + dernier);
    }

    /** Le compte monte vite puis ralentit, sans jamais dépasser le gain, et finit sur le gain exact. */
    @Test
    void leCompteFinitSurLeGain() {
        assertEquals(0, FeteCalculs.compte(2_500_000, 0, 40));
        assertEquals(2_500_000, FeteCalculs.compte(2_500_000, 40, 40));
        assertEquals(2_500_000, FeteCalculs.compte(2_500_000, 99, 40));
        assertEquals(2_500_000, FeteCalculs.compte(2_500_000, 0, 0), "sans compte, le gain tout de suite");
        long moitie = FeteCalculs.compte(2_500_000, 20, 40);
        assertTrue(moitie > 1_250_000 && moitie < 2_500_000, "plus de la moitié à mi-temps : " + moitie);
        long avant = -1;
        for (int t = 0; t <= 40; t += 2) {
            long compte = FeteCalculs.compte(2_500_000, t, 40);
            assertTrue(compte >= avant && compte <= 2_500_000, t + " : " + compte);
            avant = compte;
        }
        assertEquals(1.0f, FeteCalculs.hauteurDuPas(1f, 2f, 0, 40));
        assertEquals(2.0f, FeteCalculs.hauteurDuPas(1f, 2f, 40, 40));
    }

    @Test
    void lesPulsationsMontentPuisDescendent() {
        List<int[]> moments = FeteCalculs.pulsations(2, 6);
        assertEquals(4, moments.size());
        assertArrayEquals(new int[]{0, 1}, moments.get(0));
        assertArrayEquals(new int[]{3, 0}, moments.get(1));
        assertArrayEquals(new int[]{6, 1}, moments.get(2));
        assertArrayEquals(new int[]{9, 0}, moments.get(3));
        assertEquals(12, FeteCalculs.finPulsations(2, 6));
        assertEquals(0, FeteCalculs.finPulsations(0, 6));
    }

    @Test
    void lesPiecesSortentUneAUne() {
        assertEquals(0, FeteCalculs.sortie(0, 6, 8));
        assertEquals(8, FeteCalculs.sortie(5, 6, 8));
        assertEquals(0, FeteCalculs.sortie(3, 6, 0));
        assertEquals(0, FeteCalculs.sortie(0, 1, 8));
    }

    @Test
    void lesSymbolesGagnantsSuiventLaCombinaison() {
        assertArrayEquals(new int[]{0, 1, 2}, FeteCalculs.rouleauxGagnants("trois:etoile"));
        assertArrayEquals(new int[]{0, 1}, FeteCalculs.rouleauxGagnants("deux:baies"));
        assertArrayEquals(new int[0], FeteCalculs.rouleauxGagnants("rien"));
        assertArrayEquals(new int[0], FeteCalculs.rouleauxGagnants(null));
    }

    /** Le titre d'un gain : le record aux paliers non annoncés, sinon le texte du palier, sinon gagne. */
    @Test
    void leTitreDUnGainSuitSonPalier() {
        Settings.Fete fete = livree();
        assertEquals("resultat.beau", Effets.cleGain(fete.palier(800), 4_000_000, 0, cle -> true));
        assertEquals("resultat.record", Effets.cleGain(fete.palier(800), 4_000_000, 1_000_000, cle -> true));
        assertEquals("resultat.jackpot", Effets.cleGain(fete.palier(10_000), 50_000_000, 1_000_000, cle -> true),
                "un jackpot reste un jackpot, record ou pas");
        assertEquals("resultat.gagne", Effets.cleGain(fete.palier(800), 4_000_000, 0, cle -> false), "palier sans texte");
        assertEquals("resultat.gagne", Effets.cleGain(null, 4_000_000, 0, cle -> true));
    }

    // --- tension ---------------------------------------------------------------------------------------------------------

    private static Settings.Tension tensionLivree() {
        YamlConfiguration c = YamlConfiguration.loadConfiguration(new InputStreamReader(
                FeteCalculsTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        return Settings.lire(c).tension();
    }

    private static Settings.Rouleaux rouleauxLivres() {
        YamlConfiguration c = YamlConfiguration.loadConfiguration(new InputStreamReader(
                FeteCalculsTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        return Settings.lire(c).rouleaux();
    }

    /** Les paliers livrés : rien sous ×5, beau dès ×5, gros dès ×20 (trois lingots), jackpot dès ×50 (diamants, étoiles). */
    @Test
    void lesPaliersDeTensionLivres() {
        Settings.Tension t = tensionLivree();
        assertNull(t.palier(499));
        assertEquals("beau", t.palier(500).id());
        assertEquals("gros", t.palier(2_500).id());
        assertEquals("jackpot", t.palier(10_000).id());
        assertTrue(t.palier(10_000).ticks() > t.palier(2_500).ticks() && t.palier(2_500).ticks() > t.palier(500).ticks());
    }

    /** Le cœur bat tout de suite puis s'accélère ; un écart nul ne bat jamais. */
    @Test
    void leCoeurSAccelere() {
        List<Integer> b = FeteCalculs.battements(10, 4, 50);
        assertEquals(0, b.getFirst());
        for (int i = 2; i < b.size(); i++) {
            assertTrue(b.get(i) - b.get(i - 1) <= b.get(i - 1) - b.get(i - 2), b.toString());
        }
        assertTrue(b.getLast() < 50);
        assertTrue(FeteCalculs.battements(0, 0, 50).isEmpty());
    }

    /**
     * Sous tension, le troisième rouleau s'arrête plus tard (les ticks du palier au lieu du suspense), ralentit dès l'arrêt
     * du deuxième, ne montre jamais trois symboles pareils avant son arrêt, et s'arrête sur le tirage.
     */
    @Test
    void leTroisiemeRouleauRalentitSousTension() {
        Settings.Rouleaux r = rouleauxLivres();
        Settings.PalierTension jackpot = tensionLivree().palier(10_000);
        int[] tirage = {5, 5, 5};
        assertEquals(r.arretsTicks().get(2) + jackpot.ticks(), SequenceRouleaux.arret(2, tirage, r, jackpot));
        assertEquals(r.arretsTicks().get(2) + r.suspenseTicks(), SequenceRouleaux.arret(2, tirage, r), "sans tension, le suspense");
        List<SequenceRouleaux.Image> images = SequenceRouleaux.pour(new int[]{0, 1, 2}, tirage, 6, r, jackpot);
        int deuxieme = SequenceRouleaux.arret(1, tirage, r, jackpot);
        List<SequenceRouleaux.Image> lents = images.stream().filter(i -> i.rouleau() == 2 && !i.arret() && i.tick() >= deuxieme).toList();
        assertTrue(lents.size() >= 4, lents.toString());
        // la dernière image peut être plus courte : son pas s'arrête à l'arrêt du rouleau
        for (int k = 1; k < lents.size() - 1; k++) {
            assertTrue(lents.get(k).interpolationTicks() >= lents.get(k - 1).interpolationTicks(), "il ralentit : " + lents);
        }
        assertTrue(lents.getLast().interpolationTicks() > r.pasTicks(), "plus lent qu'au départ");
        SequenceRouleaux.Image arret = images.stream().filter(i -> i.rouleau() == 2 && i.arret()).findFirst().orElseThrow();
        assertEquals(5, arret.symbole());
        assertEquals(SequenceRouleaux.arret(2, tirage, r, jackpot), arret.tick());
        for (SequenceRouleaux.Image lent : lents) {
            assertTrue(lent.symbole() != 5, "jamais le gain avant l'arrêt : " + lent);
        }
    }

    // ---- plusieurs billes sur la même machine ----

    /** Une tension en cours n'est remplacée que par un palier plus haut ; un palier pareil ou plus bas la rejoint. */
    @Test
    void uneTensionNEstRemplaceeQueParUnPalierPlusHaut() {
        assertTrue(FeteCalculs.tensionRemplace(500, 2_000), "beau puis gros : la tension monte");
        assertFalse(FeteCalculs.tensionRemplace(2_000, 500), "gros puis beau : elle n'est pas relancée");
        assertFalse(FeteCalculs.tensionRemplace(2_000, 2_000), "le même palier : elle n'est pas relancée non plus");
    }

    /** Une fête plus petite ne coupe pas une plus grande ; une pareille ou plus grande la remplace. */
    @Test
    void uneFetePlusPetiteNeCoupePasUnePlusGrande() {
        assertFalse(FeteCalculs.feteRemplace(5_000, 500), "un beau gain pendant le jackpot");
        assertTrue(FeteCalculs.feteRemplace(500, 5_000));
        assertTrue(FeteCalculs.feteRemplace(500, 500), "un palier pareil : la plus récente");
    }

    @Test
    void lesPiecesEnVolSontComptees() {
        assertEquals(24, FeteCalculs.piecesAutorisees(24, 0, 24));
        assertEquals(10, FeteCalculs.piecesAutorisees(24, 14, 24));
        assertEquals(0, FeteCalculs.piecesAutorisees(24, 24, 24));
        assertEquals(0, FeteCalculs.piecesAutorisees(6, 30, 24), "jamais négatif");
        assertEquals(6, FeteCalculs.piecesAutorisees(6, 5, 24), "une petite fête sort toutes ses pièces");
    }

    /** Dix billes qui rebondissent ne font pas vingt-trois sons par seconde ; une bille seule (un rebond tous les 5 ticks) sonne à chaque fois. */
    @Test
    void lesSonsDeRebondSontEspacesSurUneMemeMachine() {
        assertTrue(FeteCalculs.rebondAudible(-1, 100, 2), "le premier");
        assertFalse(FeteCalculs.rebondAudible(100, 100, 2), "au même tick");
        assertFalse(FeteCalculs.rebondAudible(100, 101, 2));
        assertTrue(FeteCalculs.rebondAudible(100, 102, 2));
        assertTrue(FeteCalculs.rebondAudible(100, 105, 2), "une bille seule rebondit tous les 5 ticks : chaque rebond sonne");
        assertTrue(FeteCalculs.rebondAudible(100, 100, 0), "intervalle 0 : chaque rebond sonne");
    }
}
