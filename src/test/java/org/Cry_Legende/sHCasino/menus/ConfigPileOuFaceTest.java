package org.Cry_Legende.sHCasino.menus;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigPileOuFaceTest {

    static YamlConfiguration livre() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.load(new InputStreamReader(ConfigPileOuFaceTest.class.getResourceAsStream("/" + ConfigPileOuFace.FICHIER),
                StandardCharsets.UTF_8));
        return y;
    }

    private static String refus(Consumer<YamlConfiguration> casse, String... mots) throws Exception {
        YamlConfiguration y = livre();
        casse.accept(y);
        String message = assertThrows(IllegalArgumentException.class, () -> ConfigPileOuFace.lire(y)).getMessage();
        assertFalse(message.contains(" : "), "pas de « label : texte » : " + message);
        for (String mot : mots) {
            assertTrue(message.contains(mot), message);
        }
        return message;
    }

    @Test
    void leFichierLivreSeLit() throws Exception {
        ConfigPileOuFace c = ConfigPileOuFace.lire(livre());
        assertEquals(5, c.duel().lignes());
        assertEquals(Material.BLACK_STAINED_GLASS_PANE, c.duel().fond());
        assertEquals(Material.GRAY_STAINED_GLASS_PANE, c.duel().accent());
        assertEquals(4, c.duel().caseDe("entete"));
        assertEquals(29, c.duel().caseDe("pile"));
        assertEquals(33, c.duel().caseDe("face"));
        assertEquals(31, c.duel().caseDe("annuler"));
        assertEquals(40, c.duel().caseDe("gerer"));
        assertEquals(-1, c.duel().caseDe("fermer"));
        assertEquals(Material.ORANGE_DYE, c.duel().objet("annuler", "objet"));
        assertEquals(List.of(19, 20, 21, 22, 23, 24, 25), c.casesMises());
        assertEquals(Material.GOLD_NUGGET, c.objetMise());
        assertEquals(4, c.reglages().lignes());
        assertEquals(4, c.reglages().caseDe("entete"));
        assertEquals(20, c.reglages().caseDe("commission"));
        assertEquals(31, c.reglages().caseDe("retour"));
        assertEquals(Material.PAPER, c.reglages().objet("retour", "objet"));
        assertEquals(-1, c.reglages().caseDe("fermer"));
        assertEquals(List.of(10, 11, 12, 13, 14, 15, 16), c.casesReglages());
        assertEquals(Material.LIME_DYE, c.objetActive());
        assertEquals(Material.RED_DYE, c.objetEteint());
    }

    @Test
    void uneCaseDeMiseSurUnBoutonEstRefusee() throws Exception {
        refus(y -> y.set("duel.cases-mises", List.of(4, 11, 12, 13, 14, 15, 16)), "duel.cases-mises", "4");
        refus(y -> y.set("reglages.cases-mises", List.of(10, 11, 12, 13, 14, 15, 20)), "reglages.cases-mises", "20");
    }

    @Test
    void uneCaseHorsDuMenuEstRefusee() throws Exception {
        refus(y -> y.set("duel.cases-mises", List.of(19, 20, 21, 22, 23, 24, 45)), "duel.cases-mises", "45");
        refus(y -> y.set("reglages.cases-mises", List.of(-1, 11, 12, 13, 14, 15, 16)), "reglages.cases-mises");
    }

    @Test
    void moinsDeSeptCasesEstRefuse() throws Exception {
        refus(y -> y.set("duel.cases-mises", List.of(19, 20, 21, 22, 23, 24)), "duel.cases-mises", "7");
        refus(y -> y.set("reglages.cases-mises", List.of()), "reglages.cases-mises");
    }

    @Test
    void deuxFoisLaMemeCaseEstRefusee() throws Exception {
        refus(y -> y.set("duel.cases-mises", List.of(19, 20, 21, 22, 23, 24, 24)), "duel.cases-mises", "24");
    }

    @Test
    void unObjetInconnuEstRefuse() throws Exception {
        refus(y -> y.set("duel.objet-mise", "PAS_UN_OBJET"), "duel.objet-mise", "PAS_UN_OBJET");
        refus(y -> y.set("reglages.objet-eteint", "AIR"), "reglages.objet-eteint");
        refus(y -> y.set("duel.boutons.pile.objet", "PAS_UN_OBJET"), "boutons.pile.objet");
    }
}
