package org.Cry_Legende.sHCasino.suivi;

import org.Cry_Legende.sHLogs.api.SHLogsAPI;
import org.bukkit.plugin.Plugin;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Le journal du casino : un fichier « parties » (une ligne par partie et par joueur), un fichier « caisse » (dépôts,
 * retraits, réglages du staff, îles supprimées) et un fichier « achats » (la boutique), écrits par SHLogs quand il tourne, sinon par la console. Utilisable depuis
 * n'importe quel fil, ne lève jamais : un journal qui échoue ne défait ni une partie ni un mouvement d'argent.
 */
public final class Journal {

    public static final String PARTIES = "parties";
    public static final String CAISSE = "caisse";
    public static final String ACHATS = "achats";

    /** Écrit une ligne dans un fichier ; rend faux quand personne ne l'a prise (SHLogs absent ou arrêté). */
    @FunctionalInterface
    public interface Sortie {
        boolean ecrire(String fichier, String ligne);
    }

    private final Sortie fichiers;
    private final Consumer<String> console;

    /**
     * @param fichiers la sortie SHLogs ({@link #shLogs}) ; ce qu'elle refuse ou lève part à la console
     * @param console  reçoit « [parties] ligne » quand les fichiers ne sont pas disponibles
     */
    public Journal(Sortie fichiers, Consumer<String> console) {
        this.fichiers = Objects.requireNonNull(fichiers, "fichiers");
        this.console = Objects.requireNonNull(console, "console");
    }

    public void parties(String ligne) {
        ecrire(PARTIES, ligne);
    }

    public void caisse(String ligne) {
        ecrire(CAISSE, ligne);
    }

    /** Un achat de la boutique du casino (Monnaie, points de métier et éclats pris au joueur). */
    public void achats(String ligne) {
        ecrire(ACHATS, ligne);
    }

    private void ecrire(String fichier, String ligne) {
        if (ligne == null || ligne.isBlank()) {
            return;
        }
        try {
            if (this.fichiers.ecrire(fichier, ligne)) {
                return;
            }
        } catch (RuntimeException | LinkageError e) {
            // SHLogs en panne ou mal chargé : la console prend le relais
        }
        try {
            this.console.accept("[" + fichier + "] " + ligne);
        } catch (RuntimeException ignoree) {
            // plus rien à tenter
        }
    }

    /**
     * La sortie de SHLogs pour ce plugin : ses fichiers sont ceux du dossier du plugin dans les journaux. Vérifiée à chaque
     * ligne : SHLogs peut s'arrêter ou se recharger, la console reprend alors seule.
     */
    public static Sortie shLogs(Plugin plugin) {
        return (fichier, ligne) -> plugin.getServer().getPluginManager().isPluginEnabled("SHLogs")
                && Api.ecrire(plugin, fichier, ligne);
    }

    /** Appel à SHLogs dans une classe à part, chargée seulement quand le plugin est là. */
    private static final class Api {
        static boolean ecrire(Plugin plugin, String fichier, String ligne) {
            return SHLogsAPI.log(plugin, fichier, ligne);
        }
    }
}
