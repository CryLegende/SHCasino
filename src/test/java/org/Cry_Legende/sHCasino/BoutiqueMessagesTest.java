package org.Cry_Legende.sHCasino;

import org.Cry_Legende.sHCasino.boutique.Boutique;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les textes de la boutique et de l'explication du casino : tous livrés, au vouvoiement, sans « label : texte », et chaque clé
 * que le code lit existe.
 */
class BoutiqueMessagesTest {

    static YamlConfiguration livre() throws Exception {
        YamlConfiguration messages = new YamlConfiguration();
        messages.loadFromString(new String(BoutiqueMessagesTest.class.getResourceAsStream("/messages.yml").readAllBytes(), StandardCharsets.UTF_8));
        return messages;
    }

    private static List<String> textes(YamlConfiguration messages, String cle) {
        List<String> textes = new ArrayList<>();
        Object valeur = messages.get(cle);
        if (valeur instanceof String texte) {
            textes.add(texte);
        } else if (valeur instanceof List<?> lignes) {
            lignes.forEach(ligne -> textes.add(String.valueOf(ligne)));
        } else if (valeur instanceof org.bukkit.configuration.ConfigurationSection section) {
            for (String sous : section.getKeys(true)) {
                textes.addAll(textes(messages, cle + "." + sous));
            }
        }
        return textes;
    }

    @Test
    void lesTextesDeLaBoutiqueEtDeLExplicationVouvoientEtSansDeuxPoints() throws Exception {
        YamlConfiguration messages = livre();
        List<String> cles = new ArrayList<>(List.of("menus.boutique", "dialogue.boutique", "dialogue.accueil", "succes.boutique-achat",
                "menus.proprietaire.aide", "menus.proprietaire.boutique", "menus.proprietaire.etape-suivante",
                "menus.proprietaire.infos.proprietaire-ne-joue-pas", "menus.gains.boutique", "info.accueil-ligne", "info.accueil-ligne-suite",
                "info.accueil-lien", "info.accueil-lien-survol"));
        for (String cle : messages.getConfigurationSection("erreur").getKeys(false)) {
            if (cle.startsWith("boutique-")) {
                cles.add("erreur." + cle);
            }
        }
        int vus = 0;
        for (String cle : cles) {
            List<String> lus = textes(messages, cle);
            assertFalse(lus.isEmpty(), cle);
            for (String texte : lus) {
                vus++;
                assertFalse(texte.contains(":"), "pas de « : » dans " + cle + " : " + texte);
                assertFalse(texte.contains("–") || texte.contains("—"), "pas de tiret long dans " + cle + " : " + texte);
                for (String tu : List.of(" tu ", " ton ", " ta ", " tes ", "Tu ", "Clique ", "Réessaie ", "Libère ", "Pose ")) {
                    assertFalse(texte.contains(tu), "« " + tu + " » dans " + cle + " : " + texte);
                }
            }
        }
        assertTrue(vus > 60, "les textes de la boutique se lisent : " + vus);
        // le vouvoiement s'y lit vraiment
        assertTrue(String.join(" ", textes(messages, "dialogue.accueil")).contains("vos visiteurs") || String.join(" ", textes(messages, "dialogue.accueil")).contains("votre"));
        assertTrue(messages.getString("erreur.boutique-sans-ile").contains("Il vous faut"));
    }

    @Test
    void chaqueRefusDeLaBoutiqueALeTexteQueSaCleDit() throws Exception {
        YamlConfiguration messages = livre();
        for (Boutique.Refus refus : Boutique.Refus.values()) {
            assertTrue(messages.isString(refus.cle()), refus.name() + " : " + refus.cle());
        }
        // les deux refus qui comptent des objets ont leur forme au singulier
        assertTrue(messages.isString("erreur.boutique-points-un"));
        assertTrue(messages.isString("erreur.boutique-eclats-un"));
    }

    @Test
    void lExplicationDitSesQuatreEtapesDansLOrdre() throws Exception {
        List<String> etapes = livre().getStringList("dialogue.accueil.etapes");
        assertEquals(4, etapes.size());
        String tout = String.join("\n", etapes);
        int caisse = tout.indexOf("caisse");
        int mise = tout.indexOf("mise");
        int ouvrez = tout.indexOf("Ouvrez");
        int visiteurs = tout.indexOf("visiteurs");
        assertTrue(0 <= caisse && caisse < mise && mise < ouvrez && ouvrez < visiteurs, tout);
        assertTrue(etapes.get(3).contains("vous ne jouez pas sur vos propres machines"), etapes.get(3));
        assertTrue(etapes.get(3).contains("marge de la maison"), etapes.get(3));
    }

    @Test
    void laLigneDeBienvenueEtSonLienSontLivrees() throws Exception {
        YamlConfiguration messages = livre();
        assertTrue(messages.getString("info.accueil-ligne").contains("{lien}"), "le lien cliquable se pose à la place de {lien}");
        assertTrue(messages.getString("info.accueil-lien").contains("[Comment ça marche]"));
    }
}
