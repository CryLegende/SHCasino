package org.Cry_Legende.sHCasino.menus;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Vue figée de menus/gains.yml, la fiche des gains : le menu (en-tête, pages, derniers gains, fermer), les cases où se posent
 * les gains page après page, et l'objet d'un type de mise de roulette et d'une mise de Pile ou Face.
 *
 * @param menu          la disposition et les objets des boutons
 * @param casesLignes   les cases des gains, de la première à la dernière
 * @param objetRoulette l'objet d'un type de mise de roulette
 * @param objetDuel     l'objet d'une mise de Pile ou Face
 * @param objetsCascade l'objet du bac d'une Cascade, du bac du centre vers ceux du bord (cinq, comme les gains d'un profil)
 */
public record ConfigGains(ConfigMenu menu, List<Integer> casesLignes, Material objetRoulette, Material objetDuel,
                          List<Material> objetsCascade) {

    public static final String FICHIER = "menus/gains.yml";
    public static final List<String> BOUTONS = List.of("entete", "precedent", "dernieres", "suivant", "boutique", "fermer");

    /** Les objets du bac d'une Cascade qu'un fichier doit écrire : un par distance au centre, du centre au bord. */
    public static final int OBJETS_CASCADE = 5;

    public ConfigGains {
        casesLignes = List.copyOf(casesLignes);
        objetsCascade = List.copyOf(objetsCascade);
    }

    /** L'objet du bac {@code bac} (de 0 à 8) d'une Cascade : selon sa distance au centre. */
    public Material objetDuBac(int bac) {
        return this.objetsCascade.get(Math.abs(bac - OBJETS_CASCADE + 1));
    }

    /**
     * Lit le fichier (la copie du jar en valeurs par défaut). Refuse, par une IllegalArgumentException qui nomme la clé, une
     * plage de cases illisible, hors du menu ou sur un bouton, un objet inconnu.
     */
    public static ConfigGains lire(ConfigurationSection c) {
        ConfigMenu menu = ConfigMenu.lire(c, BOUTONS);
        return new ConfigGains(menu, cases(c.getString("cases-lignes"), menu), materiau(c.getString("objet-roulette"), "objet-roulette"),
                materiau(c.getString("objet-duel"), "objet-duel"), objetsCascade(c));
    }

    private static List<Integer> cases(String ecrit, ConfigMenu menu) {
        String plage = ecrit == null ? "" : ecrit.trim();
        int tiret = plage.indexOf('-', 1);
        int debut;
        int fin;
        try {
            debut = Integer.parseInt(plage.substring(0, tiret).trim());
            fin = Integer.parseInt(plage.substring(tiret + 1).trim());
        } catch (RuntimeException illisible) {
            throw new IllegalArgumentException("cases-lignes écrit « " + plage + " », une plage comme 9-35 est attendue");
        }
        int taille = menu.lignes() * 9;
        if (debut < 0 || fin < debut || fin >= taille) {
            throw new IllegalArgumentException("cases-lignes écrit « " + plage + " », une plage va de 0 à " + (taille - 1));
        }
        Set<Integer> prises = new HashSet<>();
        for (String bouton : BOUTONS) {
            prises.add(menu.caseDe(bouton));
        }
        List<Integer> cases = new ArrayList<>();
        for (int i = debut; i <= fin; i++) {
            if (prises.contains(i)) {
                throw new IllegalArgumentException("cases-lignes écrit « " + plage + " », la case " + i + " est déjà celle d'un bouton");
            }
            cases.add(i);
        }
        return cases;
    }

    private static List<Material> objetsCascade(ConfigurationSection c) {
        List<String> ecrits = c.getStringList("objets-cascade");
        if (ecrits.size() != OBJETS_CASCADE) {
            throw new IllegalArgumentException("objets-cascade veut " + OBJETS_CASCADE + " objets, du bac du centre vers ceux du bord ("
                    + ecrits.size() + " lus)");
        }
        List<Material> objets = new ArrayList<>(OBJETS_CASCADE);
        for (String ecrit : ecrits) {
            objets.add(materiau(ecrit, "objets-cascade"));
        }
        return objets;
    }

    private static Material materiau(String texte, String cle) {
        Material materiau = texte == null ? null : Material.matchMaterial(texte);
        if (materiau == null || materiau == Material.AIR) {
            throw new IllegalArgumentException(cle + " écrit un objet inconnu « " + texte + " »");
        }
        return materiau;
    }
}
