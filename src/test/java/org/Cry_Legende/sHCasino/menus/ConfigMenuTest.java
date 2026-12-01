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
        assertEquals(3, c.lignes());
        assertEquals(11, c.caseDe("ouverture"));
        assertEquals(Material.LIME_DYE, c.objet("ouverture", "objet-active"));
        assertEquals(Material.RED_DYE, c.objet("ouverture", "objet-eteint"));
        assertEquals(Material.CHEST, c.objet("caisse", "objet"));
    }

    @Test void deuxBoutonsSurLaMemeCaseSontRefusesSansDeuxPoints() throws Exception {
        YamlConfiguration y = livre();
        y.set("boutons.mise.case", 11);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> ConfigMenu.lire(y, MenuProprietaire.BOUTONS));
        assertTrue(e.getMessage().contains("boutons.mise.case"), e.getMessage());
        assertFalse(e.getMessage().contains(" : "), e.getMessage());
        assertEquals("boutons.mise.case est déjà la case du bouton ouverture", e.getMessage());
    }

    @Test void unBoutonAbsentDuFichierDuServeurVientDeLaCopieLivree() throws Exception {
        YamlConfiguration serveur = new YamlConfiguration();
        serveur.set("lignes", 3);
        serveur.set("fond", "BLACK_STAINED_GLASS_PANE");
        serveur.setDefaults(livre());
        assertEquals(15, ConfigMenu.lire(serveur, MenuProprietaire.BOUTONS).caseDe("caisse"));
    }

    @Test void chaqueRefusNommeLaCleEtNeContientPasDeDeuxPoints() throws Exception {
        YamlConfiguration horsGrille = livre();
        horsGrille.set("boutons.fermer.case", 27);
        assertEquals("boutons.fermer.case doit aller de 0 à 26", refus(horsGrille));

        YamlConfiguration sansCase = livre();
        sansCase.set("boutons.fermer.case", null);
        assertEquals("boutons.fermer.case doit aller de 0 à 26", refus(sansCase));

        YamlConfiguration sansObjet = livre();
        sansObjet.set("boutons.fermer.objet", null);
        assertEquals("boutons.fermer n'a aucun objet", refus(sansObjet));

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
