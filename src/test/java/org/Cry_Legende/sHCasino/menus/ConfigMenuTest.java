package org.Cry_Legende.sHCasino.menus;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigMenuTest {
    static YamlConfiguration livre() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.load(new InputStreamReader(ConfigMenuTest.class.getResourceAsStream("/" + MenuProprietaire.FICHIER), StandardCharsets.UTF_8));
        return y;
    }

    private static String refus(YamlConfiguration y) {
        String message = assertThrows(IllegalArgumentException.class, () -> ConfigMenu.lire(y, MenuProprietaire.BOUTONS)).getMessage();
        assertFalse(message.contains(" : "), "pas de « label : texte » : " + message);
        return message;
    }

    @Test void leMenuDuProprietaireLivreSeLit() throws Exception {
        ConfigMenu c = ConfigMenu.lire(livre(), MenuProprietaire.BOUTONS);
        assertEquals(5, c.lignes());
        assertEquals(24, c.caseDe("ouverture"));
        assertEquals(Material.LIME_DYE, c.objet("ouverture", "objet-active"));
        assertEquals(Material.RED_DYE, c.objet("ouverture", "objet-eteint"));
        assertEquals(Material.CHEST, c.objet("caisse", "objet"));
        assertEquals(Material.BLACK_STAINED_GLASS_PANE, c.fond());
        assertEquals(Material.GRAY_STAINED_GLASS_PANE, c.accent());
        assertEquals(java.util.List.of(3, 5, 10, 11, 15, 16, 18, 26, 28, 34, 39, 41), c.casesAccents());
        assertEquals(-1, c.caseDe("fermer"));
    }

    @Test void lesCasesSEcriventEnNumerosEtEnPlagesDansLOrdre() {
        assertEquals(java.util.List.of(20, 21, 22, 23, 24, 30, 32), ConfigMenu.cases("cases", "20-24, 30, 32", 45));
        assertEquals(java.util.List.of(4, 1, 2, 3), ConfigMenu.cases("cases", "4, 1-4", 45));
        assertEquals(java.util.List.of(), ConfigMenu.cases("cases", "  ", 45));
        assertEquals("cases écrit « 3, x », des cases comme 20-24, 30, 32 sont attendues",
                assertThrows(IllegalArgumentException.class, () -> ConfigMenu.cases("cases", "3, x", 45)).getMessage());
        assertEquals("cases écrit « 40-45 », une case va de 0 à 44",
                assertThrows(IllegalArgumentException.class, () -> ConfigMenu.cases("cases", "40-45", 45)).getMessage());
    }

    @Test void uneVitreDAccentHorsDUnMenuRaccourciEstIgnoree() throws Exception {
        YamlConfiguration y = livre();
        y.set("lignes", 3);
        y.set("boutons.stats.case", 19);
        y.set("boutons.profil.case", 21);
        y.set("boutons.nom.case", 23);
        y.set("boutons.boutique.case", 25);
        assertEquals(java.util.List.of(3, 5, 10, 11, 15, 16, 18, 26), ConfigMenu.lire(y, MenuProprietaire.BOUTONS).casesAccents());
    }

    @Test void deuxBoutonsSurLaMemeCaseSontRefusesSansDeuxPoints() throws Exception {
        YamlConfiguration y = livre();
        y.set("boutons.mise.case", 24);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> ConfigMenu.lire(y, MenuProprietaire.BOUTONS));
        assertTrue(e.getMessage().contains("boutons.mise.case"), e.getMessage());
        assertFalse(e.getMessage().contains(" : "), e.getMessage());
        assertEquals("boutons.mise.case est déjà la case du bouton ouverture", e.getMessage());
    }

    @Test void unBoutonAbsentDuFichierDuServeurVientDeLaCopieLivree() throws Exception {
        YamlConfiguration serveur = new YamlConfiguration();
        serveur.set("lignes", 5);
        serveur.set("fond", "BLACK_STAINED_GLASS_PANE");
        serveur.setDefaults(livre());
        assertEquals(20, ConfigMenu.lire(serveur, MenuProprietaire.BOUTONS).caseDe("caisse"));
    }

    @Test void chaqueRefusNommeLaCleEtNeContientPasDeDeuxPoints() throws Exception {
        YamlConfiguration horsGrille = livre();
        horsGrille.set("boutons.boutique.case", 45);
        assertEquals("boutons.boutique.case doit aller de 0 à 44", refus(horsGrille));

        YamlConfiguration sansCase = livre();
        sansCase.set("boutons.boutique.case", null);
        assertEquals("boutons.boutique.case doit aller de 0 à 44", refus(sansCase));

        YamlConfiguration sansObjet = livre();
        sansObjet.set("boutons.boutique.objet", null);
        assertEquals("boutons.boutique n'a aucun objet", refus(sansObjet));

        YamlConfiguration accentInconnu = livre();
        accentInconnu.set("accent", "VERT");
        assertEquals("accent écrit un objet inconnu « VERT »", refus(accentInconnu));

        YamlConfiguration accentsIllisibles = livre();
        accentsIllisibles.set("cases-accents", "3, cinq");
        assertEquals("cases-accents écrit « 3, cinq », des cases comme 20-24, 30, 32 sont attendues", refus(accentsIllisibles));

        YamlConfiguration objetInconnu = livre();
        objetInconnu.set("boutons.caisse.objet", "COFFRE");
        assertEquals("boutons.caisse.objet écrit un objet inconnu « COFFRE »", refus(objetInconnu));

        YamlConfiguration fondInconnu = livre();
        fondInconnu.set("fond", "VITRE");
        assertEquals("fond écrit un objet inconnu « VITRE »", refus(fondInconnu));

        YamlConfiguration lignes = livre();
        lignes.set("lignes", 7);
        assertEquals("lignes doit aller de 1 à 6", refus(lignes));

        YamlConfiguration absent = livre();
        absent.set("boutons.mise", null);
        assertEquals("boutons.mise n'est écrit nulle part", refus(absent));
    }
}
