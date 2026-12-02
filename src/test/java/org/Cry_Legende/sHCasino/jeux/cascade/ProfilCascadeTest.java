package org.Cry_Legende.sHCasino.jeux.cascade;

import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les profils de Cascade : chances des bacs, retour exact des profils livrés, tirage, refus du fichier. */
class ProfilCascadeTest {

    static final BigDecimal MIN = new BigDecimal("85"), MAX = new BigDecimal("97.5");

    static YamlConfiguration livre() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.load(new InputStreamReader(ProfilCascadeTest.class.getResourceAsStream("/" + ChargeurCascade.FICHIER), StandardCharsets.UTF_8));
        return y;
    }

    static Map<String, ProfilCascade> profilsLivres() throws Exception {
        return ChargeurCascade.charger(livre(), MIN, MAX);
    }

    static ProfilCascade normale() throws Exception {
        return profilsLivres().get("normale");
    }

    // ---- chances et retour ----

    @Test void chaqueBacALeCoefficientBinomialSur256() throws Exception {
        ProfilCascade p = normale();
        double[] attendu = {1, 8, 28, 56, 70, 56, 28, 8, 1};
        double somme = 0;
        for (int bac = 0; bac < Chemin.BACS; bac++) {
            assertEquals(attendu[bac] / 256, p.chance(bac), 1e-15, "bac " + bac);
            somme += p.chance(bac);
        }
        assertEquals(1.0, somme, 1e-15, "la bille tombe toujours dans un bac");
    }

    @Test void lesProfilsLivresRendentExactementCeQueLesChancesDisent() throws Exception {
        Map<String, ProfilCascade> profils = profilsLivres();
        assertEquals(List.of("douce", "normale", "risquee"), List.copyOf(profils.keySet()));
        // retour = somme(chemins du bac x gain en centièmes) / 256, en pourcent des mises
        assertEquals(new BigDecimal("95.15625"), profils.get("douce").retourPourcent());
        assertEquals(new BigDecimal("95.15625"), profils.get("normale").retourPourcent());
        assertEquals(0, new BigDecimal("95").compareTo(profils.get("risquee").retourPourcent()), "95 % tout rond");
        for (ProfilCascade p : profils.values()) {
            BigDecimal somme = BigDecimal.ZERO;
            for (int bac = 0; bac < Chemin.BACS; bac++) {
                somme = somme.add(BigDecimal.valueOf((long) Chemin.chemins(bac) * p.multiplicateurCentiemes(bac)));
            }
            assertEquals(0, somme.divide(BigDecimal.valueOf(256)).compareTo(p.retourPourcent()), p.id());
            assertEquals(p.retourPourcent().doubleValue() / 100, p.retour(), 1e-12, p.id());
            assertTrue(p.retourPourcent().compareTo(MIN) >= 0 && p.retourPourcent().compareTo(MAX) <= 0, p.id());
        }
    }

    @Test void lesPlusGrosGainsEtLesChancesDeGagnerDesProfilsLivres() throws Exception {
        Map<String, ProfilCascade> profils = profilsLivres();
        assertEquals(500, profils.get("douce").multiplicateurMaxCentiemes());
        assertEquals(1100, profils.get("normale").multiplicateurMaxCentiemes());
        assertEquals(2700, profils.get("risquee").multiplicateurMaxCentiemes());
        // un gain d'au moins ×1 : tous les bacs sauf le centre pour la douce, les trois bacs de chaque bord sinon
        assertEquals(186.0 / 256, profils.get("douce").chanceGain(), 1e-15);
        assertEquals(74.0 / 256, profils.get("normale").chanceGain(), 1e-15);
        assertEquals(74.0 / 256, profils.get("risquee").chanceGain(), 1e-15);
    }

    @Test void lesGainsSontSymetriquesDuBordVersLeCentre() throws Exception {
        ProfilCascade p = profilsLivres().get("risquee");
        assertEquals(List.of(2700, 430, 110, 40, 20, 40, 110, 430, 2700), p.multiplicateurs());
        for (int bac = 0; bac < Chemin.BACS; bac++) {
            assertEquals(p.multiplicateurCentiemes(bac), p.multiplicateurCentiemes(Chemin.BACS - 1 - bac), "bac " + bac);
        }
    }

    // ---- tirage ----

    @Test void huitRebondsAPileOuFaceDonnentLeBacEtSonGain() throws Exception {
        ProfilCascade p = normale();
        // 1 = vers la droite du joueur : trois à droite font le bac 3, un ×0,7
        ResultatCascade r = p.tirer(Tirage.suite(1, 0, 1, 0, 0, 1, 0, 0));
        assertArrayEquals(new boolean[]{true, false, true, false, false, true, false, false}, r.droites());
        assertEquals(3, r.bac());
        assertEquals(70, r.multiplicateurCentiemes());
        assertEquals("cascade:4", r.combinaison(), "le bac s'écrit de 1 à 9 dans la base");
        assertEquals("cascade:4", p.ecrire(r));
        ResultatCascade bord = p.tirer(Tirage.suite(1, 1, 1, 1, 1, 1, 1, 1));
        assertEquals(8, bord.bac());
        assertEquals(1100, bord.multiplicateurCentiemes());
        assertEquals("cascade:9", bord.combinaison());
        assertEquals("cascade:1", p.tirer(Tirage.suite(0, 0, 0, 0, 0, 0, 0, 0)).combinaison());
    }

    @Test void unTirageConsommeExactementHuitPilesOuFaces() throws Exception {
        assertThrows(IllegalStateException.class, () -> normale().tirer(Tirage.suite(1, 0, 1)), "pas assez de tirages");
        int[] appels = {0};
        normale().tirer(borne -> {
            assertEquals(2, borne, "un rebond est un pile ou face");
            appels[0]++;
            return 0;
        });
        assertEquals(8, appels[0]);
    }

    /** Un million de parties tirées au hasard retombent sur les chances du triangle de Pascal, et sur le retour calculé. */
    @Test void lesTiragesSuiventLesChancesEtLeRetour() throws Exception {
        ProfilCascade p = profilsLivres().get("risquee");
        Random hasard = new Random(2026);
        int parties = 1_000_000;
        long[] bacs = new long[Chemin.BACS];
        long rendu = 0;
        for (int i = 0; i < parties; i++) {
            ResultatCascade r = p.tirer(borne -> hasard.nextInt(borne));
            bacs[r.bac()]++;
            rendu += r.multiplicateurCentiemes();
        }
        for (int bac = 0; bac < Chemin.BACS; bac++) {
            double sigma = Math.sqrt(parties * p.chance(bac) * (1 - p.chance(bac)));
            assertEquals(parties * p.chance(bac), bacs[bac], 5 * sigma, "bac " + bac);
        }
        // l'écart-type d'une partie est de l'ordre de ×2,5 : sur un million de parties, la moyenne est à 0,01 près
        assertEquals(p.retour(), rendu / 100.0 / parties, 0.015);
    }

    // ---- refus d'un profil ----

    @Test void unProfilQuiRendTropOuTropPeuEstRefuse() {
        ProfilInvalide trop = assertThrows(ProfilInvalide.class,
                () -> ProfilCascade.creer("x", "X", new int[]{2700, 430, 110, 100, 50}, MIN, MAX));
        assertTrue(trop.getMessage().contains("dépasse le maximum de 97,5 %") && trop.getMessage().contains("retour.maximum"), trop.getMessage());
        ProfilInvalide peu = assertThrows(ProfilInvalide.class,
                () -> ProfilCascade.creer("x", "X", new int[]{500, 100, 100, 50, 20}, MIN, MAX));
        assertTrue(peu.getMessage().contains("est sous le minimum de 85 %") && peu.getMessage().contains("retour.minimum"), peu.getMessage());
    }

    @Test void leRetourSeComparePrecisementAuxBornes() throws Exception {
        // 100 / 100 / 100 / 100 / 100 : ×1 partout, retour 100 %
        ProfilCascade juste = ProfilCascade.creer("x", "X", new int[]{100, 100, 100, 100, 100}, MIN, new BigDecimal("100"));
        assertEquals(0, BigDecimal.valueOf(100).compareTo(juste.retourPourcent()));
        assertThrows(ProfilInvalide.class, () -> ProfilCascade.creer("x", "X", new int[]{100, 100, 100, 100, 100}, MIN, new BigDecimal("99.9999")));
        // le retour exact de la normale, 95,15625 %, est accepté à sa borne et refusé juste en dessous
        ProfilCascade.creer("n", "N", new int[]{1100, 300, 120, 70, 40}, new BigDecimal("95.15625"), MAX);
        assertThrows(ProfilInvalide.class, () -> ProfilCascade.creer("n", "N", new int[]{1100, 300, 120, 70, 40},
                new BigDecimal("95.15626"), MAX));
    }

    @Test void unNombreDeGainsQuiNEstPasCinqEstRefuse() {
        assertThrows(ProfilInvalide.class, () -> ProfilCascade.creer("x", "X", new int[]{500, 200, 110, 100}, MIN, MAX));
        assertThrows(ProfilInvalide.class, () -> ProfilCascade.creer("x", "X", new int[]{500, 200, 110, 100, 40, 40}, MIN, MAX));
    }

    @Test void unGainNegatifEstRefuseEtNommeLeProfil() {
        ProfilInvalide e = assertThrows(ProfilInvalide.class, () -> ProfilCascade.creer("pirate", "Pirate", new int[]{500, 200, 110, -100, 40}, MIN, MAX));
        assertEquals("pirate", e.profil());
        assertTrue(e.getMessage().contains("négatif"), e.getMessage());
    }

    // ---- fichier ----

    private static String avec(String ancien, String nouveau) throws Exception {
        String texte = new String(ProfilCascadeTest.class.getResourceAsStream("/" + ChargeurCascade.FICHIER).readAllBytes(), StandardCharsets.UTF_8)
                .replace("\r\n", "\n");
        assertTrue(texte.contains(ancien), ancien);
        return texte.replace(ancien, nouveau);
    }

    private static ProfilInvalide refus(String texte) {
        return assertThrows(ProfilInvalide.class, () -> {
            YamlConfiguration y = new YamlConfiguration();
            y.loadFromString(texte);
            ChargeurCascade.charger(y, MIN, MAX);
        });
    }

    @Test void unProfilRefuseNommeLeFichierEtLeProfil() throws Exception {
        ProfilInvalide e = refus(avec("[11, 3, 1.2, 0.7, 0.4]", "[11, 3, 1.2, 0.7, 4]"));
        assertEquals(ChargeurCascade.FICHIER, e.fichier());
        assertEquals("normale", e.profil());
        assertTrue(e.getMessage().contains("dépasse le maximum"), e.getMessage());
    }

    @Test void desGainsMalEcritsSontRefusesAvecLeurPlace() throws Exception {
        assertTrue(refus(avec("[11, 3, 1.2, 0.7, 0.4]", "[11, 3, 1.2, 0.7]")).getMessage().contains("5 gains"));
        assertTrue(refus(avec("[11, 3, 1.2, 0.7, 0.4]", "[11, 3, 1.2, 0.7, 0.4, 0.4]")).getMessage().contains("6 donnés"));
        assertTrue(refus(avec("[11, 3, 1.2, 0.7, 0.4]", "[11, 3, beaucoup, 0.7, 0.4]")).getMessage().contains("n°3"));
        assertTrue(refus(avec("[11, 3, 1.2, 0.7, 0.4]", "[11, 3, 1.2, 0.7, -0.4]")).getMessage().contains("négatif"));
        assertTrue(refus(avec("[11, 3, 1.2, 0.7, 0.4]", "[11, 3, 1.2, 0.7, 0.405]")).getMessage().contains("deux décimales"));
        assertTrue(refus(avec("[11, 3, 1.2, 0.7, 0.4]", "[1000000, 3, 1.2, 0.7, 0.4]")).getMessage().contains("dépasse"));
        assertTrue(refus(avec("    multiplicateurs: [11, 3, 1.2, 0.7, 0.4]\n", "")).getMessage().contains("multiplicateurs est absente"));
        assertTrue(refus(avec("nom: \"Normale\"", "nom: \"\"")).getMessage().contains("pas de nom"));
        assertTrue(refus("profils: {}\n").getMessage().contains("profils est absente ou vide"));
        assertTrue(refus("rien: 1\n").getMessage().contains("profils est absente ou vide"));
    }

    @Test void unNombreEcritEntreGuillemetsOuUneDecimaleSeLit() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(avec("[11, 3, 1.2, 0.7, 0.4]", "[\"11\", 3, '1.2', 0.7, 0.4]"));
        assertEquals(1100, ChargeurCascade.charger(y, MIN, MAX).get("normale").multiplicateurMaxCentiemes());
    }
}
