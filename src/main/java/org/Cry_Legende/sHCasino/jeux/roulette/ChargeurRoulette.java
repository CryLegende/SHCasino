package org.Cry_Legende.sHCasino.jeux.roulette;

import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lit {@code jeux/roulette.yml} : les roues, les types de mise et les profils. Tout ce qui est faux est refusé avec le
 * fichier et le profil nommés, et rien n'est chargé à moitié : un profil refusé refuse le fichier.
 */
public final class ChargeurRoulette {

    public static final String FICHIER = "jeux/roulette.yml";

    private static final String NUMERO = "0|[1-9][0-9]{0,2}";
    private static final Pattern PLAGE = Pattern.compile("(" + NUMERO + ")-(" + NUMERO + ")");
    private static final Pattern UN_NUMERO = Pattern.compile(NUMERO);
    private static final Set<String> MOTS = Set.of("rouge", "noir", "pair", "impair");

    private ChargeurRoulette() {
    }

    /** Les profils du fichier, dans l'ordre où il les écrit. */
    public static Map<String, ProfilRoulette> charger(YamlConfiguration fichier, BigDecimal retourMin, BigDecimal retourMax)
            throws ProfilInvalide {
        Map<String, String> roues = roues(fichier);
        Map<String, Brut> types = types(fichier);
        ConfigurationSection profils = fichier.getConfigurationSection("profils");
        if (profils == null || profils.getKeys(false).isEmpty()) {
            throw ProfilInvalide.duFichier(FICHIER, "la section profils est absente ou vide");
        }
        Map<String, ProfilRoulette> sortie = new LinkedHashMap<>();
        for (String id : profils.getKeys(false)) {
            try {
                sortie.put(id, profil(id, profils.getConfigurationSection(id), roues, types, retourMin, retourMax));
            } catch (ProfilInvalide e) {
                throw e.dansFichier(FICHIER);
            }
        }
        return Collections.unmodifiableMap(sortie);
    }

    /** Un type de mise tel que le fichier l'écrit : ses numéros ne prennent un sens que sur la roue d'un profil. */
    private record Brut(String id, String nom, String numeros, int multiplicateur) {
    }

    private static Map<String, String> roues(YamlConfiguration fichier) throws ProfilInvalide {
        ConfigurationSection section = fichier.getConfigurationSection("cases");
        if (section == null || section.getKeys(false).isEmpty()) {
            throw ProfilInvalide.duFichier(FICHIER, "la section cases est absente ou vide");
        }
        Map<String, String> roues = new LinkedHashMap<>();
        for (String id : section.getKeys(false)) {
            String expression = section.getString(id);
            if (expression == null || expression.isBlank()) {
                throw ProfilInvalide.duFichier(FICHIER, "la roue « " + id + " » n'a pas de numéros");
            }
            try {
                roue(expression);
            } catch (IllegalArgumentException e) {
                throw ProfilInvalide.duFichier(FICHIER, "la roue « " + id + " » n'est pas valide : " + e.getMessage());
            }
            roues.put(id, expression);
        }
        return roues;
    }

    private static Map<String, Brut> types(YamlConfiguration fichier) throws ProfilInvalide {
        ConfigurationSection section = fichier.getConfigurationSection("types");
        if (section == null || section.getKeys(false).isEmpty()) {
            throw ProfilInvalide.duFichier(FICHIER, "la section types est absente ou vide");
        }
        Map<String, Brut> types = new LinkedHashMap<>();
        for (String id : section.getKeys(false)) {
            ConfigurationSection un = section.getConfigurationSection(id);
            if (un == null) {
                throw ProfilInvalide.duFichier(FICHIER, "le type de mise « " + id + " » doit avoir un nom, des numéros et un multiplicateur");
            }
            String nom = un.getString("nom");
            if (nom == null || nom.isBlank()) {
                throw ProfilInvalide.duFichier(FICHIER, "le type de mise « " + id + " » n'a pas de nom");
            }
            String numeros = un.getString("numeros");
            if (numeros == null || numeros.isBlank()) {
                throw ProfilInvalide.duFichier(FICHIER, "le type de mise « " + id + " » n'a pas de numéros");
            }
            try {
                numeros(numeros, null);
            } catch (IllegalArgumentException e) {
                throw ProfilInvalide.duFichier(FICHIER, "les numéros du type de mise « " + id + " » ne sont pas valides : " + e.getMessage());
            }
            types.put(id, new Brut(id, nom, numeros.trim(), multiplicateur(id, un.get("multiplicateur"))));
        }
        return types;
    }

    private static int multiplicateur(String id, Object brut) throws ProfilInvalide {
        if (brut instanceof Integer || brut instanceof Long || brut instanceof Short || brut instanceof Byte) {
            long valeur = ((Number) brut).longValue();
            if (valeur >= Integer.MIN_VALUE && valeur <= Integer.MAX_VALUE) {
                return (int) valeur;
            }
        } else if (brut instanceof String texte) {
            try {
                return Integer.parseInt(texte.trim());
            } catch (NumberFormatException e) {
                // refusé ci-dessous, comme tout ce qui n'est pas un entier
            }
        }
        throw ProfilInvalide.duFichier(FICHIER, "le multiplicateur du type de mise « " + id + " » doit être un nombre entier ("
                + (brut == null ? "absent" : brut + " lu") + ")");
    }

    private static ProfilRoulette profil(String id, ConfigurationSection section, Map<String, String> roues, Map<String, Brut> types,
                                         BigDecimal retourMin, BigDecimal retourMax) throws ProfilInvalide {
        if (section == null) {
            throw new ProfilInvalide(id, "il doit contenir un nom, une roue et des types de mise");
        }
        String nom = section.getString("nom");
        if (nom == null || nom.isBlank()) {
            throw new ProfilInvalide(id, "il n'a pas de nom");
        }
        String idRoue = section.getString("cases");
        if (idRoue == null || idRoue.isBlank()) {
            throw new ProfilInvalide(id, "il n'a pas de cases");
        }
        String expression = roues.get(idRoue);
        if (expression == null) {
            throw new ProfilInvalide(id, "ses cases « " + idRoue + " » ne sont pas dans cases");
        }
        Roue roue = roue(expression);
        List<String> ids = section.getStringList("types");
        if (ids.isEmpty()) {
            throw new ProfilInvalide(id, "la liste types est absente ou vide");
        }
        List<TypeMise> choisis = new ArrayList<>();
        for (String typeId : ids) {
            Brut brut = types.get(typeId);
            if (brut == null) {
                throw new ProfilInvalide(id, "le type de mise « " + typeId + " » n'est pas dans types");
            }
            Set<String> numeros;
            try {
                numeros = numeros(brut.numeros(), roue);
            } catch (IllegalArgumentException e) {
                throw new ProfilInvalide(id, "les numéros du type de mise « " + typeId + " » ne sont pas valides : " + e.getMessage());
            }
            choisis.add(new TypeMise(brut.id(), brut.nom(), numeros, brut.multiplicateur()));
        }
        return ProfilRoulette.creer(id, nom, roue, choisis, retourMin, retourMax);
    }

    /** La roue d'une entrée de {@code cases} : des numéros seuls ou des plages, dans l'ordre écrit, sans doublon. */
    private static Roue roue(String expression) {
        return new Roue(elements(expression, null, false));
    }

    /** Les numéros d'un type de mise, une seule fois chacun même si l'expression les écrit deux fois. */
    private static Set<String> numeros(String expression, Roue roue) {
        return new LinkedHashSet<>(elements(expression, roue, true));
    }

    /**
     * Les numéros d'une expression, dans l'ordre écrit : des éléments séparés par des virgules, chacun un numéro (« 7 »),
     * une plage (« 1-12 ») ou, pour un type de mise, rouge, noir, pair ou impair. Les mots se résolvent sur la roue
     * donnée ; sans roue ils sont seulement vérifiés. Les numéros ne s'écrivent pas avec un zéro devant.
     */
    private static List<String> elements(String expression, Roue roue, boolean motsPermis) {
        List<String> sortie = new ArrayList<>();
        for (String morceau : expression.split(",", -1)) {
            String element = morceau.trim();
            Matcher plage = PLAGE.matcher(element);
            if (UN_NUMERO.matcher(element).matches()) {
                sortie.add(element);
            } else if (plage.matches()) {
                int debut = Integer.parseInt(plage.group(1));
                int fin = Integer.parseInt(plage.group(2));
                if (debut > fin) {
                    throw new IllegalArgumentException("la plage « " + element + " » va à rebours");
                }
                for (int n = debut; n <= fin; n++) {
                    sortie.add(Integer.toString(n));
                }
            } else if (motsPermis && MOTS.contains(element)) {
                if (roue != null) {
                    sortie.addAll(mot(element, roue));
                }
            } else {
                throw new IllegalArgumentException("« " + element + " » ne s'écrit pas comme un numéro de 0 à 999 (7), une plage (1-12)"
                        + (motsPermis ? " ou rouge, noir, pair, impair" : ""));
            }
        }
        return sortie;
    }

    private static Set<String> mot(String mot, Roue roue) {
        if (mot.equals("rouge")) {
            return roue.numeros(Roue.Couleur.ROUGE);
        }
        if (mot.equals("noir")) {
            return roue.numeros(Roue.Couleur.NOIR);
        }
        boolean pair = mot.equals("pair");
        Set<String> sortie = new LinkedHashSet<>();
        for (String c : roue.cases()) {
            // le zéro n'est ni pair ni impair ; les cases qui ne sont pas des numéros sont ignorées
            if (UN_NUMERO.matcher(c).matches() && !c.equals("0") && (Integer.parseInt(c) % 2 == 0) == pair) {
                sortie.add(c);
            }
        }
        return sortie;
    }
}
