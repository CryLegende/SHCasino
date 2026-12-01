package org.Cry_Legende.sHCasino.menus;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReglagesLusTest {

    /** Aux mêmes réglages que ceux lus, le jeton se pose. */
    @Test
    void leTapisMiseAuxReglagesLus() {
        ReglagesLus.Tapis lu = new ReglagesLus.Tapis(100_000, "europeenne");
        assertTrue(lu.accepte(new ReglagesLus.Tapis(100_000, "europeenne")));
    }

    /** Un jeton qui change de valeur, ou un autre profil de roulette, refuse le clic : rien n'est pris. */
    @Test
    void leTapisRefuseUnJetonOuUnProfilChange() {
        ReglagesLus.Tapis lu = new ReglagesLus.Tapis(100_000, "europeenne");
        assertFalse(lu.accepte(new ReglagesLus.Tapis(50_000_000, "europeenne")), "jeton de 1 000 à 500 000");
        assertFalse(lu.accepte(new ReglagesLus.Tapis(100_000, "genereuse")), "profil changé");
        assertFalse(lu.accepte(new ReglagesLus.Tapis(100_000, null)), "la table n'a plus de profil");
    }

    /** Aux mêmes réglages que ceux lus, le duel s'ouvre. */
    @Test
    void lePileOuFaceMiseAuxReglagesLus() {
        List<Long> permises = List.of(100_000L, 50_000_000L);
        ReglagesLus.PileOuFace lu = new ReglagesLus.PileOuFace(100_000, 5);
        assertTrue(lu.accepte(ReglagesLus.PileOuFace.maintenant(100_000, permises, 5)));
    }

    /** Une mise éteinte n'est jamais remplacée par une autre : le clic est refusé. */
    @Test
    void lePileOuFaceRefuseUneMiseQuiNEstPlusPermise() {
        ReglagesLus.PileOuFace lu = new ReglagesLus.PileOuFace(100_000, 5);
        ReglagesLus.PileOuFace maintenant = ReglagesLus.PileOuFace.maintenant(100_000, List.of(50_000_000L), 5);
        assertEquals(ReglagesLus.PileOuFace.INTERDITE, maintenant.mise());
        assertFalse(lu.accepte(maintenant));
    }

    /** Une commission changée refuse le clic, une autre mise que celle lue aussi. */
    @Test
    void lePileOuFaceRefuseUneCommissionOuUneMiseChangee() {
        List<Long> permises = List.of(100_000L, 50_000_000L);
        ReglagesLus.PileOuFace lu = new ReglagesLus.PileOuFace(100_000, 5);
        assertFalse(lu.accepte(ReglagesLus.PileOuFace.maintenant(100_000, permises, 10)), "commission de 5 à 10 %");
        assertFalse(lu.accepte(ReglagesLus.PileOuFace.maintenant(50_000_000, permises, 5)), "mise changée");
    }

    /** Une mise que le joueur choisit lui-même est lue ; la commission lue ne bouge pas avec elle. */
    @Test
    void laMiseChoisieSeLitMaisPasLaCommission() {
        List<Long> permises = List.of(100_000L, 50_000_000L);
        ReglagesLus.PileOuFace lu = new ReglagesLus.PileOuFace(100_000, 5).avecMise(50_000_000);
        assertTrue(lu.accepte(ReglagesLus.PileOuFace.maintenant(50_000_000, permises, 5)));
        assertFalse(lu.accepte(ReglagesLus.PileOuFace.maintenant(50_000_000, permises, 10)), "la commission changée reste à lire");
    }
}
