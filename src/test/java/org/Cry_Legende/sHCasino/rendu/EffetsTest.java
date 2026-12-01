package org.Cry_Legende.sHCasino.rendu;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
}
