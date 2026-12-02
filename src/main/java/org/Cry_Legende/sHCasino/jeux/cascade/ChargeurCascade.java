package org.Cry_Legende.sHCasino.jeux.cascade;

import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Lit {@code jeux/cascade.yml} : les profils de la Cascade, chacun avec son nom et ses cinq gains du bord vers le centre. Tout
 * ce qui est faux est refusé avec le fichier et le profil nommés, et rien n'est chargé à moitié : un profil refusé refuse le
 * fichier.
 */
public final class ChargeurCascade {

    public static final String FICHIER = "jeux/cascade.yml";

    /** Le plus gros gain qu'un bac puisse écrire, en multiple de la mise (les centièmes tiennent dans un entier). */
    private static final BigDecimal MAXIMUM = BigDecimal.valueOf(100_000);

    private ChargeurCascade() {
    }

    /** Les profils du fichier, dans l'ordre où il les écrit. */
    public static Map<String, ProfilCascade> charger(YamlConfiguration fichier, BigDecimal retourMin, BigDecimal retourMax)
            throws ProfilInvalide {
        ConfigurationSection profils = fichier.getConfigurationSection("profils");
        if (profils == null || profils.getKeys(false).isEmpty()) {
            throw ProfilInvalide.duFichier(FICHIER, "la section profils est absente ou vide");
        }
        Map<String, ProfilCascade> sortie = new LinkedHashMap<>();
        for (String id : profils.getKeys(false)) {
            try {
                sortie.put(id, profil(id, profils.getConfigurationSection(id), retourMin, retourMax));
            } catch (ProfilInvalide e) {
                throw e.dansFichier(FICHIER);
            }
        }
        return Collections.unmodifiableMap(sortie);
    }

    private static ProfilCascade profil(String id, ConfigurationSection section, BigDecimal retourMin, BigDecimal retourMax)
            throws ProfilInvalide {
        if (section == null) {
            throw new ProfilInvalide(id, "il doit contenir un nom et ses gains");
        }
        String nom = section.getString("nom");
        if (nom == null || nom.isBlank()) {
            throw new ProfilInvalide(id, "il n'a pas de nom");
        }
        List<?> ecrits = section.getList("multiplicateurs");
        if (ecrits == null) {
            throw new ProfilInvalide(id, "la liste multiplicateurs est absente (" + ProfilCascade.VALEURS
                    + " gains du bord vers le centre)");
        }
        if (ecrits.size() != ProfilCascade.VALEURS) {
            throw new ProfilInvalide(id, "multiplicateurs veut " + ProfilCascade.VALEURS + " gains, du bord vers le centre ("
                    + ecrits.size() + " donné" + (ecrits.size() > 1 ? "s" : "") + ")");
        }
        int[] centiemes = new int[ProfilCascade.VALEURS];
        for (int i = 0; i < centiemes.length; i++) {
            centiemes[i] = centiemes(id, i, ecrits.get(i));
        }
        return ProfilCascade.creer(id, nom, centiemes, retourMin, retourMax);
    }

    /** Un gain écrit en multiple de la mise, rendu en centièmes ; refusé s'il n'est pas un nombre, négatif, ou précis au-delà des centièmes. */
    private static int centiemes(String profil, int rang, Object brut) throws ProfilInvalide {
        BigDecimal valeur = nombre(brut);
        String place = "le gain n°" + (rang + 1) + " de multiplicateurs";
        if (valeur == null) {
            throw new ProfilInvalide(profil, place + " n'est pas un nombre (" + brut + " lu)");
        }
        if (valeur.signum() < 0) {
            throw new ProfilInvalide(profil, place + " est négatif (" + valeur.toPlainString() + " lu)");
        }
        if (valeur.compareTo(MAXIMUM) > 0) {
            throw new ProfilInvalide(profil, place + " dépasse " + MAXIMUM.toPlainString() + " (" + valeur.toPlainString() + " lu)");
        }
        try {
            return valeur.movePointRight(2).intValueExact();
        } catch (ArithmeticException e) {
            throw new ProfilInvalide(profil, place + " a plus de deux décimales (" + valeur.toPlainString() + " lu)");
        }
    }

    private static BigDecimal nombre(Object brut) {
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
            // refusé par l'appelant, comme tout ce qui n'est pas un nombre
        }
        return null;
    }
}
