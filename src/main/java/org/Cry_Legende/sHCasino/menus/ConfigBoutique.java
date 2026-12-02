package org.Cry_Legende.sHCasino.menus;

import org.bukkit.Material;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Vue figée de menus/boutique.yml, le menu de la boutique du casino : le menu (en-tête, retour, fermer), les cases où se posent
 * les décorations, et l'objet qui représente chacune.
 *
 * @param menu            la disposition et les objets des boutons
 * @param casesArticles   les cases des décorations, de la première à la dernière, dans l'ordre de modeles.yml
 * @param objetArticle    l'objet d'une décoration qui n'a pas le sien
 * @param objetsArticles  l'objet de chaque décoration, par nom de modèle
 */
public record ConfigBoutique(ConfigMenu menu, List<Integer> casesArticles, Material objetArticle, Map<String, Material> objetsArticles) {

    public static final String FICHIER = "menus/boutique.yml";
    public static final List<String> BOUTONS = List.of("entete", "retour", "fermer");

    public ConfigBoutique {
        casesArticles = List.copyOf(casesArticles);
        objetsArticles = Map.copyOf(objetsArticles);
    }

    /** L'objet qui représente cette décoration. */
    public Material objetDe(String modele) {
        return this.objetsArticles.getOrDefault(modele, this.objetArticle);
    }

    /**
     * Lit le fichier (la copie du jar en valeurs par défaut). Refuse, par une IllegalArgumentException qui nomme la clé, une
     * plage de cases illisible, hors du menu ou sur un bouton, un objet inconnu.
     */
    public static ConfigBoutique lire(ConfigurationSection c) {
        ConfigMenu menu = ConfigMenu.lire(c, BOUTONS);
        List<Integer> cases = menu.plage("cases-articles", c.getString("cases-articles"), BOUTONS);
        Material parDefaut = materiau(c.getString("objet-article"), "objet-article");
        Map<String, Material> objets = new LinkedHashMap<>();
        for (String modele : noms(c, "objets-articles")) {
            objets.put(modele, materiau(c.getString("objets-articles." + modele), "objets-articles." + modele));
        }
        return new ConfigBoutique(menu, cases, parDefaut, objets);
    }

    /** Les noms écrits sous cette clé dans le fichier du serveur et dans la copie du jar : un modèle absent du premier reprend le second. */
    private static Set<String> noms(ConfigurationSection c, String cle) {
        Set<String> noms = new LinkedHashSet<>();
        if (c.get(cle) instanceof ConfigurationSection ecrits) {
            noms.addAll(ecrits.getKeys(false));
        }
        Configuration defauts = c.getRoot() == null ? null : c.getRoot().getDefaults();
        if (defauts != null && defauts.get(cle) instanceof ConfigurationSection livres) {
            noms.addAll(livres.getKeys(false));
        }
        return noms;
    }

    private static Material materiau(String texte, String cle) {
        Material materiau = texte == null ? null : Material.matchMaterial(texte);
        if (materiau == null || materiau == Material.AIR) {
            throw new IllegalArgumentException(cle + " écrit un objet inconnu « " + texte + " »");
        }
        return materiau;
    }
}
