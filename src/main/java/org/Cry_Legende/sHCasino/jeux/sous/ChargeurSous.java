package org.Cry_Legende.sHCasino.jeux.sous;

import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Lit {@code jeux/machine-a-sous.yml} : les symboles, ceux de la machine au repos et les profils. Tout ce qui est faux
 * est refusé avec le fichier et le profil nommés, et rien n'est chargé à moitié : un profil refusé refuse le fichier.
 */
public final class ChargeurSous {

    public static final String FICHIER = "jeux/machine-a-sous.yml";

    /** Nombre de rouleaux, donc de symboles montrés par une machine au repos. */
    private static final int ROULEAUX = 3;
    private static final Pattern OBJET = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private ChargeurSous() {
    }

    /** Les profils du fichier, dans l'ordre où il les écrit. */
    public static Map<String, ProfilSous> charger(YamlConfiguration fichier, BigDecimal retourMin, BigDecimal retourMax)
            throws ProfilInvalide {
        List<Symbole> symboles = symboles(fichier);
        repos(fichier, symboles);
        ConfigurationSection profils = fichier.getConfigurationSection("profils");
        if (profils == null || profils.getKeys(false).isEmpty()) {
            throw ProfilInvalide.duFichier(FICHIER, "la section profils est absente ou vide");
        }
        Map<String, ProfilSous> sortie = new LinkedHashMap<>();
        for (String id : profils.getKeys(false)) {
            try {
                sortie.put(id, profil(id, profils.getConfigurationSection(id), symboles, retourMin, retourMax));
            } catch (ProfilInvalide e) {
                throw e.dansFichier(FICHIER);
            }
        }
        return Collections.unmodifiableMap(sortie);
    }

    /** Les trois symboles montrés par une machine au repos, de gauche à droite. */
    public static List<Symbole> repos(YamlConfiguration fichier) throws ProfilInvalide {
        return repos(fichier, symboles(fichier));
    }

    private static List<Symbole> symboles(YamlConfiguration fichier) throws ProfilInvalide {
        ConfigurationSection section = fichier.getConfigurationSection("symboles");
        if (section == null || section.getKeys(false).isEmpty()) {
            throw ProfilInvalide.duFichier(FICHIER, "la section symboles est absente ou vide");
        }
        List<Symbole> symboles = new ArrayList<>();
        for (String id : section.getKeys(false)) {
            ConfigurationSection un = section.getConfigurationSection(id);
            if (un == null) {
                throw ProfilInvalide.duFichier(FICHIER, "le symbole « " + id + " » doit avoir un objet et un nom");
            }
            String objet = un.getString("objet");
            if (objet == null || objet.isBlank()) {
                throw ProfilInvalide.duFichier(FICHIER, "le symbole « " + id + " » n'a pas d'objet");
            }
            objet = objet.trim();
            if (!OBJET.matcher(objet).matches()) {
                throw ProfilInvalide.duFichier(FICHIER, "l'objet « " + objet + " » du symbole « " + id
                        + " » doit s'écrire comme minecraft:diamond");
            }
            String nom = un.getString("nom");
            if (nom == null || nom.isBlank()) {
                throw ProfilInvalide.duFichier(FICHIER, "le symbole « " + id + " » n'a pas de nom");
            }
            symboles.add(new Symbole(id, objet, nom));
        }
        return List.copyOf(symboles);
    }

    private static List<Symbole> repos(YamlConfiguration fichier, List<Symbole> symboles) throws ProfilInvalide {
        List<?> brut = fichier.getList("repos");
        if (brut == null) {
            throw ProfilInvalide.duFichier(FICHIER, "la liste repos est absente");
        }
        if (brut.size() != ROULEAUX) {
            throw ProfilInvalide.duFichier(FICHIER, "repos doit nommer exactement " + ROULEAUX + " symboles (" + brut.size() + " donnés)");
        }
        List<Symbole> repos = new ArrayList<>();
        for (Object valeur : brut) {
            String id = String.valueOf(valeur);
            repos.add(symboles.stream().filter(s -> s.id().equals(id)).findFirst()
                    .orElseThrow(() -> ProfilInvalide.duFichier(FICHIER, "repos nomme le symbole « " + id + " » qui n'est pas dans symboles")));
        }
        return List.copyOf(repos);
    }

    private static ProfilSous profil(String id, ConfigurationSection section, List<Symbole> symboles, BigDecimal retourMin,
                                     BigDecimal retourMax) throws ProfilInvalide {
        if (section == null) {
            throw new ProfilInvalide(id, "il doit contenir un nom, des poids et des gains");
        }
        String nom = section.getString("nom");
        if (nom == null || nom.isBlank()) {
            throw new ProfilInvalide(id, "il n'a pas de nom");
        }
        int n = symboles.size();
        BigDecimal[] lus = valeurs(id, section, "poids", symboles);
        int[] poids = new int[n];
        for (int i = 0; i < n; i++) {
            try {
                poids[i] = lus[i].intValueExact();
            } catch (ArithmeticException e) {
                throw new ProfilInvalide(id, "le poids de « " + symboles.get(i).id() + " » doit être un nombre entier ("
                        + lus[i].toPlainString() + " lu)");
            }
        }
        int[] trois = gains(id, section, "trois-identiques", symboles);
        int[] deux = gains(id, section, "deux-premiers", symboles);
        return ProfilSous.creer(id, nom, symboles, poids, trois, deux, retourMin, retourMax);
    }

    private static int[] gains(String profil, ConfigurationSection section, String nomSection, List<Symbole> symboles)
            throws ProfilInvalide {
        BigDecimal[] lus = valeurs(profil, section, nomSection, symboles);
        int[] centiemes = new int[lus.length];
        for (int i = 0; i < lus.length; i++) {
            try {
                centiemes[i] = lus[i].movePointRight(2).intValueExact();
            } catch (ArithmeticException e) {
                throw new ProfilInvalide(profil, "le gain de " + nomSection + " pour « " + symboles.get(i).id()
                        + " » doit avoir deux décimales au plus et rester sous 21 474 836 (" + lus[i].toPlainString() + " lu)");
            }
        }
        return centiemes;
    }

    /** Une valeur numérique par symbole, dans l'ordre des symboles ; un symbole inconnu, absent ou non numérique est refusé. */
    private static BigDecimal[] valeurs(String profil, ConfigurationSection section, String nomSection, List<Symbole> symboles)
            throws ProfilInvalide {
        ConfigurationSection valeurs = section.getConfigurationSection(nomSection);
        if (valeurs == null) {
            throw new ProfilInvalide(profil, "la section " + nomSection + " est absente");
        }
        Set<String> connus = new HashSet<>();
        for (Symbole s : symboles) {
            connus.add(s.id());
        }
        for (String cle : valeurs.getKeys(false)) {
            if (!connus.contains(cle)) {
                throw new ProfilInvalide(profil, "le symbole « " + cle + " » de " + nomSection + " n'existe pas dans symboles");
            }
        }
        BigDecimal[] sortie = new BigDecimal[symboles.size()];
        for (int i = 0; i < sortie.length; i++) {
            String id = symboles.get(i).id();
            Object brut = valeurs.get(id);
            if (brut == null) {
                throw new ProfilInvalide(profil, "il manque le symbole « " + id + " » dans " + nomSection);
            }
            sortie[i] = nombre(profil, nomSection, id, brut);
        }
        return sortie;
    }

    private static BigDecimal nombre(String profil, String nomSection, String symbole, Object brut) throws ProfilInvalide {
        try {
            if (brut instanceof Integer || brut instanceof Long || brut instanceof Short || brut instanceof Byte) {
                return BigDecimal.valueOf(((Number) brut).longValue());
            }
            if (brut instanceof Double || brut instanceof Float) {
                return new BigDecimal(brut.toString());
            }
            if (brut instanceof String texte) {
                return new BigDecimal(texte.trim());
            }
        } catch (NumberFormatException e) {
            // refusé ci-dessous, comme tout ce qui n'est pas un nombre
        }
        throw new ProfilInvalide(profil, "la valeur de « " + symbole + " » dans " + nomSection + " n'est pas un nombre ("
                + brut + " lu)");
    }
}
