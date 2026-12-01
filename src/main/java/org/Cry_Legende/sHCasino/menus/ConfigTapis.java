package org.Cry_Legende.sHCasino.menus;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Vue figée de menus/tapis.yml, le tapis de mise d'une roulette : ses lignes, son fond et ses boutons (en-tête, fermer), la
 * case et l'objet de chaque type de mise, et les cases libres où se posent les types que le fichier ne place pas.
 *
 * @param cases          la case de chaque type de mise écrit sous {@code mises}
 * @param objets         l'objet de chaque type de mise qui en écrit un
 * @param casesLibres    les cases des types absents de {@code mises}, prises dans l'ordre du profil
 * @param objetParDefaut l'objet d'un type qui n'en écrit pas
 */
public record ConfigTapis(ConfigMenu menu, Map<String, Integer> cases, Map<String, Material> objets, List<Integer> casesLibres,
                          Material objetParDefaut) {

    /** Les boutons que le fichier doit écrire. */
    public static final List<String> BOUTONS = List.of("entete", "fermer");

    public ConfigTapis {
        cases = Map.copyOf(cases);
        objets = Map.copyOf(objets);
        casesLibres = List.copyOf(casesLibres);
    }

    /**
     * Lit le fichier (la copie du jar en valeurs par défaut). Refuse, par une IllegalArgumentException qui nomme la clé, une
     * case hors du menu, une case prise deux fois (par deux mises, une mise et un bouton, ou une case libre) et un objet
     * inconnu.
     */
    public static ConfigTapis lire(ConfigurationSection c) {
        ConfigMenu menu = ConfigMenu.lire(c, BOUTONS);
        int taille = menu.lignes() * 9;
        Material parDefaut = materiau(c.getString("objet-par-defaut"), "objet-par-defaut");
        Map<Integer, String> occupees = new HashMap<>();
        for (String bouton : BOUTONS) {
            occupees.put(menu.caseDe(bouton), "du bouton " + bouton);
        }
        Map<String, Integer> cases = new HashMap<>();
        Map<String, Material> objets = new HashMap<>();
        ConfigurationSection mises = section(c, "mises");
        if (mises != null) {
            for (String type : mises.getKeys(false)) {
                String cle = "mises." + type;
                ConfigurationSection mise = mises.getConfigurationSection(type);
                if (mise == null) {
                    throw new IllegalArgumentException(cle + " doit écrire sa case et son objet");
                }
                int caseMenu = mise.getInt("case", -1);
                if (caseMenu < 0 || caseMenu >= taille) {
                    throw new IllegalArgumentException(cle + ".case doit aller de 0 à " + (taille - 1));
                }
                String deja = occupees.putIfAbsent(caseMenu, "de la mise " + type);
                if (deja != null) {
                    throw new IllegalArgumentException(cle + ".case est déjà la case " + deja);
                }
                cases.put(type, caseMenu);
                if (mise.contains("objet")) {
                    objets.put(type, materiau(mise.getString("objet"), cle + ".objet"));
                }
            }
        }
        List<?> ecrites = c.getList("cases-libres");
        List<Integer> libres = new ArrayList<>();
        for (Object ecrite : ecrites == null ? List.of() : ecrites) {
            if (!(ecrite instanceof Integer caseMenu)) {
                throw new IllegalArgumentException("cases-libres écrit « " + ecrite + " », un numéro de case est attendu");
            }
            if (caseMenu < 0 || caseMenu >= taille) {
                throw new IllegalArgumentException("cases-libres écrit la case " + caseMenu + ", une case va de 0 à " + (taille - 1));
            }
            String deja = occupees.putIfAbsent(caseMenu, "d'une autre case libre");
            if (deja != null) {
                throw new IllegalArgumentException("cases-libres écrit la case " + caseMenu + ", qui est déjà la case " + deja);
            }
            libres.add(caseMenu);
        }
        return new ConfigTapis(menu, cases, objets, libres, parDefaut);
    }

    /**
     * La case de ce type de mise : celle que {@code mises} lui donne ; sinon la case libre qui lui revient quand les types du
     * profil absents de {@code mises} les prennent dans l'ordre du profil ; -1 quand il n'en reste plus pour lui (il n'est
     * pas montré) ou que le profil n'a pas ce type.
     */
    public int caseDe(String typeId, List<String> typesDuProfil) {
        Integer fixe = this.cases.get(typeId);
        if (fixe != null) {
            return fixe;
        }
        int libre = 0;
        for (String type : typesDuProfil) {
            if (this.cases.containsKey(type)) {
                continue;
            }
            if (libre >= this.casesLibres.size()) {
                return -1;
            }
            if (type.equals(typeId)) {
                return this.casesLibres.get(libre);
            }
            libre++;
        }
        return -1;
    }

    /** L'objet montré pour ce type de mise : le sien dans {@code mises}, sinon {@code objet-par-defaut}. */
    public Material objetDe(String typeId) {
        return this.objets.getOrDefault(typeId, this.objetParDefaut);
    }

    /**
     * La section écrite dans le fichier du serveur, ou celle de la copie du jar quand le serveur ne l'écrit pas (la section
     * que Bukkit rend pour une clé seulement par défaut est vide).
     */
    private static ConfigurationSection section(ConfigurationSection c, String cle) {
        if (c.isConfigurationSection(cle) && !c.getConfigurationSection(cle).getKeys(false).isEmpty()) {
            return c.getConfigurationSection(cle);
        }
        return c.getDefaultSection() != null ? c.getDefaultSection().getConfigurationSection(cle) : null;
    }

    private static Material materiau(String texte, String cle) {
        Material materiau = texte == null ? null : Material.matchMaterial(texte);
        if (materiau == null || materiau == Material.AIR) {
            throw new IllegalArgumentException(cle + " écrit un objet inconnu « " + texte + " »");
        }
        return materiau;
    }
}
