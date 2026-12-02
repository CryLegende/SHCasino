package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.roulette.Tour;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Les décisions de {@link RenduRoulette} qui ne demandent pas de serveur. */
class RenduRouletteTest {

    private static Etiquette.EtatTable etat(Tour.Phase phase, List<String> derniers, boolean couverte) {
        return new Etiquette.EtatTable(true, "Table de roulette", 500_000, 36 / 37.0, phase, 0, derniers, couverte);
    }

    /**
     * L'étiquette d'une table suit la règle des machines à sous : tant qu'un résultat réglé n'est pas montré sur l'île (sa
     * bille qui roule, une machine à sous qui tourne), sa couverture reste celle d'avant, couverte sans état d'avant ; le
     * reste se relit (« Rien ne va plus », puis les derniers numéros quand la bille est tombée).
     */
    @Test
    void pendantLaBilleLaCouvertureDeLaTableNeChangePas() {
        Etiquette.EtatTable mises = etat(Tour.Phase.MISES, List.of(), false);
        Etiquette.EtatTable tirageLu = etat(Tour.Phase.TIRAGE, List.of(), true);
        assertEquals(etat(Tour.Phase.TIRAGE, List.of(), false), RenduRoulette.etatMontre(tirageLu, mises, false),
                "la caisse réglée ne se montre pas avant la bille");
        assertEquals(tirageLu, RenduRoulette.etatMontre(tirageLu, mises, true));
        assertEquals(etat(Tour.Phase.TIRAGE, List.of(), true), RenduRoulette.etatMontre(etat(Tour.Phase.TIRAGE, List.of(), false),
                null, false), "première lecture pendant la bille : couverte");
        Etiquette.EtatTable resultat = etat(Tour.Phase.RESULTAT, List.of("17"), false);
        assertEquals(resultat, RenduRoulette.etatMontre(resultat, tirageLu, true), "bille tombée : tout se relit");
    }

    /** Le décompte en grand prend son texte rouge pour les dernières secondes seulement (0 = jamais). */
    @Test
    void leDecompteEnGrandChangeDeTexteAuxDernieresSecondes() {
        assertEquals("etiquette.decompte-geant", RenduRoulette.cleDecompteGeant(20, 5));
        assertEquals("etiquette.decompte-geant", RenduRoulette.cleDecompteGeant(6, 5));
        assertEquals("etiquette.decompte-geant-fin", RenduRoulette.cleDecompteGeant(5, 5));
        assertEquals("etiquette.decompte-geant-fin", RenduRoulette.cleDecompteGeant(1, 5));
        assertEquals("etiquette.decompte-geant", RenduRoulette.cleDecompteGeant(1, 0), "0 : le texte des dernières secondes ne vient jamais");
        assertEquals("etiquette.decompte-geant-fin", RenduRoulette.cleDecompteGeant(3, 20), "toute la manche en rouge");
    }
}
