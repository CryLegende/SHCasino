package org.Cry_Legende.sHCasino.boutique;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.OptionalLong;
import java.util.regex.Pattern;

/**
 * Les points de métier d'un joueur (SHJobs), lus par PlaceholderAPI : le casino ne dépend pas du code de SHJobs. Sans
 * PlaceholderAPI, ou quand le placeholder ne répond pas un nombre, les points ne se lisent pas : le paiement en points
 * compte alors comme manquant.
 */
public final class PointsMetier {

    private static final Pattern NOMBRE = Pattern.compile("\\d{1,18}");

    private PointsMetier() {
    }

    /**
     * Ce que le placeholder a répondu, lu comme un nombre de points : vide pour une réponse absente, vide, non résolue
     * (le placeholder rendu tel quel) ou qui n'est pas un entier positif.
     */
    public static OptionalLong interpreter(String reponse) {
        if (reponse == null) {
            return OptionalLong.empty();
        }
        String texte = reponse.strip();
        return NOMBRE.matcher(texte).matches() ? OptionalLong.of(Long.parseLong(texte)) : OptionalLong.empty();
    }

    /**
     * Les points de ce joueur, par le placeholder du fichier ; vide sans PlaceholderAPI, avec un placeholder vide ou inconnu,
     * ou quand PlaceholderAPI lève. Fil du serveur.
     */
    public static OptionalLong lire(Plugin plugin, Player joueur, String placeholder) {
        if (placeholder == null || placeholder.isBlank() || !plugin.getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            return OptionalLong.empty();
        }
        try {
            return interpreter(Papi.resoudre(joueur, placeholder));
        } catch (RuntimeException | LinkageError e) {
            return OptionalLong.empty();
        }
    }

    /** Appel à PlaceholderAPI dans une classe à part, chargée seulement quand le plugin est là. */
    private static final class Papi {
        static String resoudre(Player joueur, String placeholder) {
            return PlaceholderAPI.setPlaceholders(joueur, placeholder);
        }
    }
}
