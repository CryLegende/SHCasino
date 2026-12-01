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
}
