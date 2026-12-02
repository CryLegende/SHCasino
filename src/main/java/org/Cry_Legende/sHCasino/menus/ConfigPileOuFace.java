package org.Cry_Legende.sHCasino.menus;

import org.Cry_Legende.sHCasino.Settings;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Vue figée de menus/pile-ou-face.yml, les deux menus du Pile ou Face : {@code duel}, celui qu'un visiteur ouvre sur une
 * table (en-tête, les deux côtés, annuler, fermer, une case par mise), et {@code reglages}, celui de qui gère la table (en-tête,
 * commission, retour, fermer, un interrupteur par mise).
 *
 * @param duel           le menu du visiteur
 * @param casesMises     ses cases de mise, dans l'ordre de pile-ou-face.mises
 * @param objetMise      l'objet d'une mise
 * @param reglages       le menu du propriétaire
 * @param casesReglages  ses interrupteurs de mise, dans l'ordre de pile-ou-face.mises
 * @param objetActive    l'objet d'une mise activée
 * @param objetEteint    l'objet d'une mise éteinte
 */
public record ConfigPileOuFace(ConfigMenu duel, List<Integer> casesMises, Material objetMise, ConfigMenu reglages,
                               List<Integer> casesReglages, Material objetActive, Material objetEteint) {

    public static final String FICHIER = "menus/pile-ou-face.yml";
    /** Les boutons que chaque menu doit écrire. */
    public static final List<String> BOUTONS_DUEL = List.of("entete", "pile", "face", "annuler", "fermer", "gerer", "mode-duel",
            "mode-caisse");
    public static final List<String> BOUTONS_REGLAGES = List.of("entete", "commission", "retour", "fermer", "contre-caisse");

    public ConfigPileOuFace {
        casesMises = List.copyOf(casesMises);
        casesReglages = List.copyOf(casesReglages);
    }

    /**
     * Lit le fichier (la copie du jar en valeurs par défaut). Refuse, par une IllegalArgumentException qui nomme la clé, une
     * case de mise hors de son menu, sur un bouton ou prise deux fois, moins de {@link Settings.PileOuFace#MISES_MAX} cases
     * de mise, un objet inconnu.
     */
    public static ConfigPileOuFace lire(ConfigurationSection c) {
        ConfigurationSection duel = menu(c, "duel");
        ConfigurationSection reglages = menu(c, "reglages");
        ConfigMenu menuDuel = ConfigMenu.lire(duel, BOUTONS_DUEL);
        ConfigMenu menuReglages = ConfigMenu.lire(reglages, BOUTONS_REGLAGES);
        List<Integer> casesDuel = cases(duel, "duel", menuDuel, BOUTONS_DUEL);
        List<Integer> casesReglages = cases(reglages, "reglages", menuReglages, BOUTONS_REGLAGES);
        return new ConfigPileOuFace(menuDuel, casesDuel, materiau(duel.getString("objet-mise"), "duel.objet-mise"), menuReglages,
                casesReglages, materiau(reglages.getString("objet-active"), "reglages.objet-active"),
                materiau(reglages.getString("objet-eteint"), "reglages.objet-eteint"));
    }

    private static ConfigurationSection menu(ConfigurationSection c, String cle) {
        ConfigurationSection menu = c.getConfigurationSection(cle);
        if (menu == null) {
            throw new IllegalArgumentException(cle + " n'est écrit nulle part");
        }
        return menu;
    }

    private static List<Integer> cases(ConfigurationSection menu, String nom, ConfigMenu config, List<String> boutons) {
        String cle = nom + ".cases-mises";
        List<?> ecrites = menu.getList("cases-mises");
        if (ecrites == null) {
            throw new IllegalArgumentException(cle + " n'est écrit nulle part");
        }
        int taille = config.lignes() * 9;
        Set<Integer> prises = new HashSet<>();
        for (String bouton : boutons) {
            prises.add(config.caseDe(bouton));
        }
        List<Integer> cases = new ArrayList<>();
        for (Object ecrite : ecrites) {
            if (!(ecrite instanceof Integer caseMenu)) {
                throw new IllegalArgumentException(cle + " écrit « " + ecrite + " », un numéro de case est attendu");
            }
            if (caseMenu < 0 || caseMenu >= taille) {
                throw new IllegalArgumentException(cle + " écrit la case " + caseMenu + ", une case va de 0 à " + (taille - 1));
            }
            if (!prises.add(caseMenu)) {
                throw new IllegalArgumentException(cle + " écrit la case " + caseMenu + ", qui est déjà celle d'un bouton ou d'une autre mise");
            }
            cases.add(caseMenu);
        }
        if (cases.size() < Settings.PileOuFace.MISES_MAX) {
            throw new IllegalArgumentException(cle + " écrit " + cases.size() + " cases, il en faut " + Settings.PileOuFace.MISES_MAX
                    + " (une par mise possible)");
        }
        return cases;
    }

    private static Material materiau(String texte, String cle) {
        Material materiau = texte == null ? null : Material.matchMaterial(texte);
        if (materiau == null || materiau == Material.AIR) {
            throw new IllegalArgumentException(cle + " écrit un objet inconnu « " + texte + " »");
        }
        return materiau;
    }
}
