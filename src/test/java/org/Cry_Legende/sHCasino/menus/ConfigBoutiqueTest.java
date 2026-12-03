package org.Cry_Legende.sHCasino.menus;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La disposition de la boutique : ses cases, l'objet de chaque décoration, et des refus qui nomment la clé fautive. */
class ConfigBoutiqueTest {

    static YamlConfiguration livre() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.load(new InputStreamReader(ConfigBoutiqueTest.class.getResourceAsStream("/" + ConfigBoutique.FICHIER), StandardCharsets.UTF_8));
        return y;
    }

    private static String refus(YamlConfiguration y) {
        String message = assertThrows(IllegalArgumentException.class, () -> ConfigBoutique.lire(y)).getMessage();
        assertFalse(message.contains(" : "), "pas de « label : texte » : " + message);
        return message;
    }

    @Test void leMenuLivreAUneCasePourChacuneDesSeptDecorations() throws Exception {
        ConfigBoutique c = ConfigBoutique.lire(livre());
        assertEquals(List.of(20, 21, 22, 23, 24, 30, 32), c.casesArticles());
        assertEquals(5, c.menu().lignes());
        assertEquals(40, c.menu().caseDe("retour"));
        assertEquals(Material.PAPER, c.menu().objet("retour", "objet"));
        assertEquals(-1, c.menu().caseDe("fermer"));
        assertEquals(4, c.menu().caseDe("entete"));
        assertEquals(Material.GOLD_BLOCK, c.objetDe("casino_machine_classique"));
        assertEquals(Material.GOLD_NUGGET, c.objetDe("casino_pile_ou_face"));
        assertEquals(Material.SEA_LANTERN, c.objetDe("casino_cascade_a"));
    }

    @Test void uneDecorationSansObjetPrendLObjetParDefaut() throws Exception {
        ConfigBoutique c = ConfigBoutique.lire(livre());
        assertEquals(Material.GOLD_BLOCK, c.objetDe("casino_nouvelle"));
    }

    @Test void lesObjetsDesDecorationsAbsentsDuFichierDuServeurViennentDeLaCopieLivree() throws Exception {
        YamlConfiguration serveur = new YamlConfiguration();
        serveur.set("lignes", 5);
        serveur.set("fond", "BLACK_STAINED_GLASS_PANE");
        serveur.set("cases-articles", "10-16");
        serveur.set("objet-article", "DIAMOND_BLOCK");
        serveur.set("objets-articles.casino_pile_ou_face", "EMERALD_BLOCK");
        serveur.setDefaults(livre());
        ConfigBoutique c = ConfigBoutique.lire(serveur);
        assertEquals(Material.EMERALD_BLOCK, c.objetDe("casino_pile_ou_face"));
        assertEquals(Material.SEA_LANTERN, c.objetDe("casino_cascade_a"));
        assertEquals(Material.DIAMOND_BLOCK, c.objetDe("casino_nouvelle"));
        assertEquals(4, c.menu().caseDe("entete"));
    }

    @Test void chaqueRefusNommeLaCle() throws Exception {
        YamlConfiguration horsMenu = livre();
        horsMenu.set("cases-articles", "10-50");
        assertEquals("cases-articles écrit « 10-50 », une case va de 0 à 44", refus(horsMenu));

        YamlConfiguration surBouton = livre();
        surBouton.set("cases-articles", "20-24, 36-44");
        assertEquals("cases-articles écrit « 20-24, 36-44 », la case 40 est déjà celle d'un bouton", refus(surBouton));

        YamlConfiguration illisible = livre();
        illisible.set("cases-articles", "dix");
        assertEquals("cases-articles écrit « dix », des cases comme 20-24, 30, 32 sont attendues", refus(illisible));

        YamlConfiguration absente = livre();
        absente.set("cases-articles", null);
        assertEquals("cases-articles n'écrit aucune case, des cases comme 20-24, 30, 32 sont attendues", refus(absente));

        YamlConfiguration inverse = livre();
        inverse.set("cases-articles", "16-10");
        assertTrue(refus(inverse).startsWith("cases-articles écrit « 16-10 »"), refus(inverse));

        YamlConfiguration objet = livre();
        objet.set("objet-article", "LINGOT");
        assertEquals("objet-article écrit un objet inconnu « LINGOT »", refus(objet));

        YamlConfiguration objetModele = livre();
        objetModele.set("objets-articles.casino_cascade_b", "FEU_FOLLET");
        assertEquals("objets-articles.casino_cascade_b écrit un objet inconnu « FEU_FOLLET »", refus(objetModele));

        YamlConfiguration bouton = livre();
        bouton.set("boutons.retour.case", 4);
        assertEquals("boutons.retour.case est déjà la case du bouton entete", refus(bouton));
    }
}
