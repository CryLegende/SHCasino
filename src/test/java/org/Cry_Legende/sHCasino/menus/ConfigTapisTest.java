package org.Cry_Legende.sHCasino.menus;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigTapisTest {

    /** Les types de mise du profil livré « europeenne », dans l'ordre de jeux/roulette.yml. */
    static final List<String> EUROPEENNE = List.of("rouge", "noir", "pair", "impair", "manque", "passe", "douzaine-1", "douzaine-2",
            "douzaine-3", "zero");

    static YamlConfiguration livre() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.load(new InputStreamReader(ConfigTapisTest.class.getResourceAsStream("/" + MenuTapis.FICHIER), StandardCharsets.UTF_8));
        return y;
    }

    private static String refus(YamlConfiguration y) {
        String message = assertThrows(IllegalArgumentException.class, () -> ConfigTapis.lire(y)).getMessage();
        assertFalse(message.contains(" : "), "pas de « label : texte » : " + message);
        return message;
    }

    @Test
    void leTapisLivreSeLit() throws Exception {
        ConfigTapis tapis = ConfigTapis.lire(livre());
        assertEquals(5, tapis.menu().lignes());
        assertEquals(Material.BLACK_STAINED_GLASS_PANE, tapis.menu().fond());
        assertEquals(Material.GREEN_STAINED_GLASS_PANE, tapis.menu().accent());
        assertEquals(List.of(3, 5, 39, 41), tapis.menu().casesAccents());
        assertEquals(4, tapis.menu().caseDe("entete"));
        assertEquals(Material.CLOCK, tapis.menu().objet("entete", "objet"));
        assertEquals(-1, tapis.menu().caseDe("fermer"));
        Map<String, Integer> cases = Map.of("zero", 10, "douzaine-1", 12, "douzaine-2", 13, "douzaine-3", 14, "manque", 19,
                "rouge", 20, "pair", 21, "impair", 23, "noir", 24, "passe", 25);
        for (String type : EUROPEENNE) {
            assertEquals(cases.get(type), tapis.caseDe(type, EUROPEENNE), type);
        }
        assertEquals(Material.RED_WOOL, tapis.objetDe("rouge"));
        assertEquals(Material.BLACK_WOOL, tapis.objetDe("noir"));
        assertEquals(Material.LIME_WOOL, tapis.objetDe("zero"));
        assertEquals(Material.YELLOW_WOOL, tapis.objetDe("douzaine-1"));
        assertEquals(List.of(28, 29, 30, 31, 32, 33, 34), tapis.casesLibres());
        assertEquals(Material.GOLD_NUGGET, tapis.objetParDefaut());
    }

    @Test
    void unTypeAbsentDuTapisPrendLaPremiereCaseLibre() throws Exception {
        ConfigTapis tapis = ConfigTapis.lire(livre());
        List<String> types = new ArrayList<>(EUROPEENNE);
        types.add("plein-17");
        assertEquals(28, tapis.caseDe("plein-17", types));
        assertEquals(Material.GOLD_NUGGET, tapis.objetDe("plein-17"), "objet-par-defaut");
        types.add("plein-18");
        assertEquals(29, tapis.caseDe("plein-18", types));
        assertEquals(28, tapis.caseDe("plein-17", types), "dans l'ordre du profil");
        List<String> huit = new ArrayList<>(EUROPEENNE);
        for (int i = 1; i <= 8; i++) {
            huit.add("plein-" + i);
        }
        assertEquals(34, tapis.caseDe("plein-7", huit));
        assertEquals(-1, tapis.caseDe("plein-8", huit), "plus aucune case libre : pas montré");
        assertEquals(-1, tapis.caseDe("absent", EUROPEENNE), "un type que le profil n'a pas");
    }

    @Test
    void deuxMisesSurLaMemeCaseSontRefusees() throws Exception {
        YamlConfiguration y = livre();
        y.set("mises.noir.case", 20);
        assertEquals("mises.noir.case est déjà la case de la mise rouge", refus(y));
        YamlConfiguration libre = livre();
        libre.set("cases-libres", List.of(28, 20));
        assertTrue(refus(libre).contains("cases-libres"), "une case libre déjà prise");
    }

    @Test
    void uneCaseHorsDuMenuEstRefusee() throws Exception {
        YamlConfiguration y = livre();
        y.set("mises.rouge.case", 45);
        assertEquals("mises.rouge.case doit aller de 0 à 44", refus(y));
        YamlConfiguration libre = livre();
        libre.set("cases-libres", List.of(28, 45));
        assertTrue(refus(libre).contains("cases-libres"));
    }

    @Test
    void uneMiseSurLaCaseDUnBoutonEstRefusee() throws Exception {
        YamlConfiguration y = livre();
        y.set("mises.rouge.case", 4);
        assertEquals("mises.rouge.case est déjà la case du bouton entete", refus(y));
    }

    @Test
    void unObjetInconnuEstRefuse() throws Exception {
        YamlConfiguration y = livre();
        y.set("mises.rouge.objet", "PAS_UN_OBJET");
        assertTrue(refus(y).contains("mises.rouge.objet"));
        YamlConfiguration defaut = livre();
        defaut.set("objet-par-defaut", "PAS_UN_OBJET");
        assertTrue(refus(defaut).contains("objet-par-defaut"));
    }
}
