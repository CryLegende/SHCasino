package org.Cry_Legende.sHCasino.bdc;

import me.general_breddok.blockdisplaycreator.render.DisplayRenderer;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnimationTest {

    /**
     * BDC qui lève en jouant l'animation d'une partie : rien ne remonte (la partie est déjà réglée, son gain suit son cours),
     * la panne est signalée une seule fois par modèle.
     */
    @Test void unePanneDeBdcNeCassePasLaPartieEtNeSeSignaleQuUneFois() {
        List<RuntimeException> pannes = new ArrayList<>();
        List<String> avertis = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            assertFalse(Animation.jouer(() -> {
                throw new IllegalStateException("modèle illisible");
            }, "test_panne", avertis::add, pannes::add));
        }
        assertEquals(1, pannes.size());
        assertTrue(avertis.isEmpty());
    }

    @Test void uneAnimationJoueeRendVrai() {
        List<String> avertis = new ArrayList<>();
        assertTrue(Animation.jouer(() -> DisplayRenderer.PlayResult.PLAYED, "test_jouee", avertis::add, e -> { }));
        assertTrue(avertis.isEmpty());
    }

    /** Sans bloc dessiné, et sans animation : chaque raison a sa ligne, une fois par modèle. */
    @Test void chaqueRaisonSeSignaleUneFoisParModele() {
        List<String> avertis = new ArrayList<>();
        Animation.jouer(null, "test_raisons", avertis::add, e -> { });
        Animation.jouer(() -> DisplayRenderer.PlayResult.NO_BLOCK, "test_raisons", avertis::add, e -> { });
        Animation.jouer(() -> DisplayRenderer.PlayResult.NO_ANIMATION, "test_raisons", avertis::add, e -> { });
        Animation.jouer(() -> DisplayRenderer.PlayResult.NO_ANIMATION, "test_raisons", avertis::add, e -> { });
        assertEquals(List.of(Animation.SANS_BLOC, Animation.ABSENTE), avertis);
    }
}
