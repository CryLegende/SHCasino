package org.Cry_Legende.sHCasino.menus;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Vue figée d'un menu simple (menus/*.yml) : lignes, fond, et pour chaque bouton sa case, ses objets (objet,
 * objet-active, objet-eteint, objet-maximum…) et ses autres réglages écrits en texte (une commande…). Les boutons
 * attendus sont donnés par le menu qui lit le fichier.
 */
public final class ConfigMenu {

    private final int lignes;
    private final Material fond;
    private final Material separateur;
    private final Map<String, Integer> cases;
    private final Map<String, Map<String, Material>> objets;
    private final Map<String, Map<String, String>> options;

    private ConfigMenu(int lignes, Material fond, Material separateur, Map<String, Integer> cases, Map<String, Map<String, Material>> objets,
                       Map<String, Map<String, String>> options) {
        this.lignes = lignes;
        this.fond = fond;
        this.separateur = separateur;
        this.cases = cases;
        this.objets = objets;
        this.options = options;
    }

    public static ConfigMenu lire(ConfigurationSection c, List<String> boutons) {
        return lire(c, boutons, java.util.Set.of());
    }

    /** « sansObjet » : boutons qui montrent autre chose qu'un objet du fichier (la fiche du shop montre son objet). */
    public static ConfigMenu lire(ConfigurationSection c, List<String> boutons, java.util.Set<String> sansObjet) {
        int lignes = c.getInt("lignes");
        if (lignes < 1 || lignes > 6) {
            throw new IllegalArgumentException("lignes doit aller de 1 à 6");
        }
        Material fond = materiau(c.getString("fond"), "fond");
        Material separateur = materiau(c.getString("separateur", "GRAY_STAINED_GLASS_PANE"), "separateur");
        Map<String, Integer> cases = new HashMap<>();
        Map<Integer, String> occupees = new HashMap<>();
        Map<String, Map<String, Material>> objets = new HashMap<>();
        Map<String, Map<String, String>> options = new HashMap<>();
        for (String bouton : boutons) {
            String cle = "boutons." + bouton;
            // un bouton ajouté depuis que le fichier du serveur a été écrit vient de la copie livrée (valeurs par défaut) :
            // la section que Bukkit rend pour une clé seulement par défaut est vide, la copie est lue directement
            ConfigurationSection section = c.isConfigurationSection(cle) && c.getConfigurationSection(cle).getKeys(false).size() > 0
                    ? c.getConfigurationSection(cle)
                    : c.getDefaultSection() != null ? c.getDefaultSection().getConfigurationSection(cle) : null;
            if (section == null) {
                throw new IllegalArgumentException(cle + " n'est écrit nulle part");
            }
            int caseMenu = section.getInt("case", -1);
            if (caseMenu < 0 || caseMenu >= lignes * 9) {
                throw new IllegalArgumentException(cle + ".case doit aller de 0 à " + (lignes * 9 - 1));
            }
            String deja = occupees.put(caseMenu, bouton);
            if (deja != null) {
                throw new IllegalArgumentException(cle + ".case est déjà la case du bouton " + deja);
            }
            cases.put(bouton, caseMenu);
            Map<String, Material> variantes = new HashMap<>();
            Map<String, String> reglages = new HashMap<>();
            for (String variante : section.getKeys(false)) {
                if (variante.startsWith("objet")) {
                    variantes.put(variante, materiau(section.getString(variante), cle + "." + variante));
                } else if (!variante.equals("case") && !section.isConfigurationSection(variante)) {
                    reglages.put(variante, section.getString(variante, "").trim());
                }
            }
            options.put(bouton, Map.copyOf(reglages));
            if (variantes.isEmpty() && !sansObjet.contains(bouton)) {
                throw new IllegalArgumentException(cle + " n'a aucun objet");
            }
            objets.put(bouton, Map.copyOf(variantes));
        }
        return new ConfigMenu(lignes, fond, separateur, Map.copyOf(cases), Map.copyOf(objets), Map.copyOf(options));
    }

    /**
     * Les cases d'une plage écrite « 10-16 » sous la clé {@code cle} : de la première à la dernière, bornes comprises. Refuse,
     * en nommant la clé, une plage illisible, hors du menu ou qui passe sur la case d'un bouton de {@code boutons}.
     */
    public List<Integer> plage(String cle, String ecrit, List<String> boutons) {
        String plage = ecrit == null ? "" : ecrit.trim();
        int tiret = plage.indexOf('-', 1);
        int debut;
        int fin;
        try {
            debut = Integer.parseInt(plage.substring(0, tiret).trim());
            fin = Integer.parseInt(plage.substring(tiret + 1).trim());
        } catch (RuntimeException illisible) {
            throw new IllegalArgumentException(cle + " écrit « " + plage + " », une plage comme 10-16 est attendue");
        }
        int taille = this.lignes * 9;
        if (debut < 0 || fin < debut || fin >= taille) {
            throw new IllegalArgumentException(cle + " écrit « " + plage + " », une plage va de 0 à " + (taille - 1));
        }
        List<Integer> cases = new java.util.ArrayList<>();
        for (int i = debut; i <= fin; i++) {
            for (String bouton : boutons) {
                if (caseDe(bouton) == i) {
                    throw new IllegalArgumentException(cle + " écrit « " + plage + " », la case " + i + " est déjà celle d'un bouton");
                }
            }
            cases.add(i);
        }
        return List.copyOf(cases);
    }

    public int lignes() {
        return this.lignes;
    }

    public Material fond() {
        return this.fond;
    }

    /** La ligne de vitre entre le contenu d'une liste et ses boutons. */
    public Material separateur() {
        return this.separateur;
    }

    public int caseDe(String bouton) {
        return this.cases.getOrDefault(bouton, -1);
    }

    /** Un réglage écrit en texte sous un bouton (une commande…) ; vide s'il n'est pas écrit. */
    public String option(String bouton, String cle) {
        return this.options.getOrDefault(bouton, Map.of()).getOrDefault(cle, "");
    }

    /** L'objet d'une variante d'un bouton ; la variante « objet » sert si celle demandée n'est pas écrite. */
    public Material objet(String bouton, String variante) {
        Map<String, Material> variantes = this.objets.getOrDefault(bouton, Map.of());
        Material materiau = variantes.get(variante);
        if (materiau == null) {
            materiau = variantes.getOrDefault("objet", variantes.values().stream().findFirst().orElse(Material.STONE));
        }
        return materiau;
    }

    private static Material materiau(String texte, String cle) {
        Material materiau = texte == null ? null : Material.matchMaterial(texte);
        if (materiau == null || materiau == Material.AIR) {
            throw new IllegalArgumentException(cle + " écrit un objet inconnu « " + texte + " »");
        }
        return materiau;
    }
}
