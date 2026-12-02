package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.Settings;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ce que montre et fait entendre la fin d'une partie, selon le gain, son multiple, le record d'avant et le seuil du gros gain. */
class EffetsTest {

    private static final Effets.Spectacle GAGNE = new Effets.Spectacle("resultat.gagne.titre", "resultat.gagne.sous-titre", "gain", false);
    private static final Effets.Spectacle RECORD = new Effets.Spectacle("resultat.record.titre", "resultat.record.sous-titre", "gain", false);
    private static final Effets.Spectacle GROS = new Effets.Spectacle("resultat.gros-gain.titre", "resultat.gros-gain.sous-titre", "gros-gain", true);

    @Test
    void unePartiePerdueDitPerdu() {
        assertEquals(new Effets.Spectacle("resultat.perdu.titre", "resultat.perdu.sous-titre", "perte", false),
                Effets.spectacle(0, 0, 1_000_000, 20));
    }

    @Test
    void unGainDitGagne() {
        assertEquals(GAGNE, Effets.spectacle(2_500_000, 500, 0, 20));
    }

    @Test
    void unGainAuDessusDUnRecordEstAnnonce() {
        assertEquals(RECORD, Effets.spectacle(2_500_000, 500, 1_000_000, 20));
        assertEquals(GAGNE, Effets.spectacle(1_000_000, 500, 1_000_000, 20), "égaler le record n'est pas en faire un");
    }

    /** Sinon chaque machine neuve annoncerait une fois « Nouveau record » pour rien ; son étiquette le montre quand même. */
    @Test
    void lePremierGainDUneMachineNEstPasUnRecord() {
        assertEquals(GAGNE, Effets.spectacle(2_500_000, 500, 0, 20));
    }

    @Test
    void unGrosGainPasseAvantLeRecord() {
        assertEquals(GROS, Effets.spectacle(25_000_000, 5_000, 1, 20));
    }

    @Test
    void leSeuilDuGrosGainEstCompris() {
        assertTrue(Effets.spectacle(10_000_000, 2_000, 0, 20).grosGain(), "×20 au seuil de 20");
        assertFalse(Effets.spectacle(9_995_000, 1_999, 0, 20).grosGain(), "×19,99 sous le seuil de 20");
    }

    /** La roulette dit les mêmes issues que la machine à sous, avec ses propres textes (le numéro sorti, pas les symboles). */
    @Test
    void lesClesDeLaRouletteSuiventLesVariantes() {
        for (String issue : new String[]{"perdu", "gagne", "record", "gros-gain"}) {
            for (String partie : new String[]{"titre", "sous-titre"}) {
                assertEquals("resultat-roulette." + issue + "." + partie, Effets.cleRoulette("resultat." + issue + "." + partie));
            }
        }
        assertTrue(Effets.spectacle(18_000_000, 3600, 0, 20).grosGain(), "un jeton sur le zéro, ×36 : gros gain au seuil de 20");
        assertEquals(3600, Effets.centiemes(18_000_000, 500_000), "le gain, jeton compris, en centièmes de la mise");
        assertEquals(1800, Effets.centiemes(18_000_000, 1_000_000), "deux jetons dont un perdu : ×18");
        assertEquals(0, Effets.centiemes(0, 500_000));
        assertEquals(Integer.MAX_VALUE, Effets.centiemes(Long.MAX_VALUE / 10, 1), "jamais de dépassement");
    }

    // ---- une partie qui rend moins que la mise ----

    /** Une fête a besoin d'un gain d'au moins la mise : la part qu'un bac de la Cascade rend n'est pas un gain. */
    @Test
    void seulUnGainQuiRendLaMiseEstGagne() {
        assertFalse(Effets.gagne(0, 500_000), "rien");
        assertFalse(Effets.gagne(200_000, 500_000), "×0,4 : une part de la mise");
        assertFalse(Effets.gagne(499_999, 500_000), "un centime sous la mise");
        assertTrue(Effets.gagne(500_000, 500_000), "×1 : la mise rendue est un gain, le palier le plus bas");
        assertTrue(Effets.gagne(600_000, 500_000));
    }

    private static final Settings.Palier PALIER_GROS = new Settings.Palier("gros", 2000, 4, null, 1, 40, 14, 1, true, java.util.List.of(),
            java.util.List.of());
    private static final Settings.Palier PALIER_PETIT = new Settings.Palier("petit", 0, 2, null, 0.6, 10, 0, 0, false, java.util.List.of(),
            java.util.List.of());

    /** Le texte d'une Cascade vient de resultat-cascade : record, palier, ou gagne quand le palier n'a pas de texte. */
    @Test
    void lesTextesDUneCascadeSontCeuxDeResultatCascade() {
        java.util.function.Predicate<String> tous = cle -> true;
        java.util.function.Predicate<String> aucun = cle -> false;
        assertEquals("resultat-cascade.gros", Effets.cleGain("resultat-cascade", PALIER_GROS, 13_500_000, 0, tous));
        assertEquals("resultat-cascade.gagne", Effets.cleGain("resultat-cascade", PALIER_GROS, 13_500_000, 0, aucun), "palier sans texte");
        assertEquals("resultat-cascade.record", Effets.cleGain("resultat-cascade", PALIER_PETIT, 600_000, 500_000, tous), "plus que le record");
        assertEquals("resultat-cascade.gros", Effets.cleGain("resultat-cascade", PALIER_GROS, 13_500_000, 500_000, tous),
                "un palier annoncé à l'île garde son texte");
        assertEquals("resultat-cascade.gagne", Effets.cleGain("resultat-cascade", null, 500_000, 0, tous));
        // la machine à sous garde ses propres clés
        assertEquals("resultat.gros", Effets.cleGain(PALIER_GROS, 13_500_000, 0, tous));
        assertEquals("resultat.record", Effets.cleGain(PALIER_PETIT, 600_000, 500_000, tous));
    }

    // ---- la rafale : qui fait sa fête entière ----

    @Test
    void uneBilleDeRafaleFaitSaFeteEntiereAPartirDuPalierReglePasEnDessous() throws Exception {
        Settings.Fete fete = org.Cry_Legende.sHCasino.rendu.TrajetCascadeTest.reglages().fete();
        Settings.Palier beau = fete.paliers().stream().filter(p -> p.id().equals("beau")).findFirst().orElseThrow();
        // une mise de 5 000 : ×1,1 petit, ×5 beau, ×11 beau, ×27 gros, ×60 jackpot
        assertEquals("petit", Effets.palierDeLaBille(fete, 5_500, 5_000, 110).id());
        assertFalse(Effets.feteEntiere(Effets.palierDeLaBille(fete, 5_500, 5_000, 110), beau), "un petit gain : bac allumé et son seulement");
        assertTrue(Effets.feteEntiere(Effets.palierDeLaBille(fete, 25_000, 5_000, 500), beau), "×5 : le palier beau, fête entière");
        assertTrue(Effets.feteEntiere(Effets.palierDeLaBille(fete, 135_000, 5_000, 2_700), beau));
        assertTrue(Effets.feteEntiere(Effets.palierDeLaBille(fete, 300_000, 5_000, 6_000), beau));
        // un bac sous la mise rend une part : ce n'est pas un gain, aucune fête
        assertNull(Effets.palierDeLaBille(fete, 2_000, 5_000, 40));
        assertNull(Effets.palierDeLaBille(fete, 0, 5_000, 0));
        assertFalse(Effets.feteEntiere(null, beau));
        // le plancher est réglable : à partir du gros, le beau gain n'a plus sa fête
        Settings.Palier gros = fete.paliers().stream().filter(p -> p.id().equals("gros")).findFirst().orElseThrow();
        assertFalse(Effets.feteEntiere(Effets.palierDeLaBille(fete, 55_000, 5_000, 1_100), gros));
        assertTrue(Effets.feteEntiere(Effets.palierDeLaBille(fete, 135_000, 5_000, 2_700), gros));
    }
}
