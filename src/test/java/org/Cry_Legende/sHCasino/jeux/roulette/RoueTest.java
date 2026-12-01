package org.Cry_Legende.sHCasino.jeux.roulette;

import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RoueTest {

    @Test void couleurs() {
        Roue r = Roue.europeenne();
        assertEquals(37, r.cases().size());
        assertEquals(Roue.Couleur.ROUGE, r.couleur("1")); assertEquals(Roue.Couleur.NOIR, r.couleur("2"));
        assertEquals(Roue.Couleur.VERT, r.couleur("0")); assertEquals(Roue.Couleur.ROUGE, r.couleur("36"));
        assertEquals(Roue.Couleur.NOIR, r.couleur("10")); assertEquals(Roue.Couleur.ROUGE, r.couleur("19"));
    }

    @Test void lesTroisCouleursPartagentLaRoue() {
        Roue r = Roue.europeenne();
        assertEquals(Set.of("1", "3", "5", "7", "9", "12", "14", "16", "18", "19", "21", "23", "25", "27", "30", "32", "34", "36"),
                r.numeros(Roue.Couleur.ROUGE));
        assertEquals(Set.of("2", "4", "6", "8", "10", "11", "13", "15", "17", "20", "22", "24", "26", "28", "29", "31", "33", "35"),
                r.numeros(Roue.Couleur.NOIR));
        assertEquals(Set.of("0"), r.numeros(Roue.Couleur.VERT));
    }

    @Test void casesEnOrdreDeLaRoueEuropeenne() {
        List<String> attendu = new ArrayList<>();
        for (int i = 0; i <= 36; i++) {
            attendu.add(Integer.toString(i));
        }
        assertEquals(attendu, Roue.europeenne().cases());
    }

    @Test void casesEnDoubleRefusees() { assertThrows(IllegalArgumentException.class, () -> new Roue(List.of("0", "1", "1"))); }

    @Test void roueVideOuCaseSansNumeroRefusee() {
        assertThrows(IllegalArgumentException.class, () -> new Roue(List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Roue(List.of("0", " ")));
        List<String> nulle = new ArrayList<>();
        nulle.add("0");
        nulle.add(null);
        assertThrows(IllegalArgumentException.class, () -> new Roue(nulle));
    }

    @Test void lesCasesDonneesNeBougentPlus() {
        List<String> source = new ArrayList<>(List.of("0", "1", "2"));
        Roue r = new Roue(source);
        source.add("3");
        assertEquals(List.of("0", "1", "2"), r.cases());
        assertThrows(UnsupportedOperationException.class, () -> r.cases().add("4"));
    }

    @Test void tirageDansLesCases() {
        assertEquals("0", Roue.europeenne().tirer(Tirage.suite(0)));
        assertEquals("36", Roue.europeenne().tirer(Tirage.suite(36)));
    }

    @Test void chaqueCaseSortPourSonIndiceEtLaBorneEstLeNombreDeCases() {
        Roue r = Roue.europeenne();
        for (int i = 0; i < 37; i++) {
            assertEquals(Integer.toString(i), r.tirer(Tirage.suite(i)));
        }
        AtomicInteger borne = new AtomicInteger();
        r.tirer(b -> { borne.set(b); return 0; });
        assertEquals(37, borne.get());
        Roue petite = new Roue(List.of("0", "1", "2"));
        petite.tirer(b -> { borne.set(b); return 0; });
        assertEquals(3, borne.get());
        assertThrows(IllegalStateException.class, () -> petite.tirer(Tirage.suite(3)), "la case 3 n'existe pas sur trois cases");
    }

    @Test void uneCaseHorsDeLaRoueOuSansCouleurNEstPasColoree() {
        Roue petite = new Roue(List.of("0", "1"));
        assertThrows(IllegalArgumentException.class, () -> petite.couleur("2"));
        assertThrows(IllegalArgumentException.class, () -> petite.couleur(null));
        Roue lettres = new Roue(List.of("A", "B"));
        assertThrows(IllegalArgumentException.class, () -> lettres.couleur("A"));
        assertTrue(lettres.numeros(Roue.Couleur.NOIR).isEmpty());
        assertTrue(petite.contient("1") && !petite.contient("2") && !petite.contient(null));
    }
}
