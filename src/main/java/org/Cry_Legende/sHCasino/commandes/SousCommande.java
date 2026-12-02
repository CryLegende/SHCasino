package org.Cry_Legende.sHCasino.commandes;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/**
 * Les sous-commandes de /shcasino, chacune avec sa permission {@code shcasino.admin.<nom>} (déclarée dans plugin.yml,
 * enfant de {@code shcasino.admin}). Il n'y a pas d'aide : la ligne d'emploi ne liste que ce que celui qui tape a le droit
 * d'employer, et la complétion de même.
 */
public enum SousCommande {
    RELOAD,
    INFO,
    CASHBOX,
    CLOSE,
    PAUSE,
    RESUME,
    FETE,
    ACCUEIL;

    /** Les deux gestes de {@code cashbox <joueur> <geste> <montant>}. */
    public static final List<String> GESTES_CAISSE = List.of("add", "remove");

    /** Le mot tapé après /shcasino. */
    public String nom() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** La permission qui ouvre cette sous-commande. */
    public String permission() {
        return "shcasino.admin." + nom();
    }

    /** La sous-commande que ce mot désigne (majuscules ou minuscules), ou null. */
    public static SousCommande depuis(String mot) {
        if (mot == null) {
            return null;
        }
        for (SousCommande sous : values()) {
            if (sous.nom().equalsIgnoreCase(mot)) {
                return sous;
            }
        }
        return null;
    }

    /** Celles que {@code aLaPermission} laisse employer, dans l'ordre de la commande. */
    public static List<SousCommande> permises(Predicate<String> aLaPermission) {
        List<SousCommande> permises = new ArrayList<>();
        for (SousCommande sous : values()) {
            if (aLaPermission.test(sous.permission())) {
                permises.add(sous);
            }
        }
        return List.copyOf(permises);
    }

    /** « reload|info|… » : les sous-commandes permises, pour la ligne d'emploi. */
    public static String liste(List<SousCommande> permises) {
        return String.join("|", permises.stream().map(SousCommande::nom).toList());
    }

    /**
     * Les mots que la complétion propose pour le dernier mot de {@code args} : les sous-commandes permises en première
     * place, puis pour cashbox les joueurs ({@code joueurs}) et les deux gestes, et pour accueil les joueurs. Filtrés par ce qui est déjà tapé,
     * sans tenir compte des majuscules.
     */
    public static List<String> completer(Predicate<String> aLaPermission, String[] args, List<String> joueurs) {
        return completer(aLaPermission, args, joueurs, List.of());
    }

    /** Comme {@link #completer(Predicate, String[], List)}, avec pour fete les paliers de la fête ({@code paliers}). */
    public static List<String> completer(Predicate<String> aLaPermission, String[] args, List<String> joueurs, List<String> paliers) {
        if (args.length == 0) {
            return List.of();
        }
        String debut = args[args.length - 1].toLowerCase(Locale.ROOT);
        List<String> choix;
        if (args.length == 1) {
            choix = permises(aLaPermission).stream().map(SousCommande::nom).toList();
        } else if (depuis(args[0]) == CASHBOX && aLaPermission.test(CASHBOX.permission())) {
            choix = args.length == 2 ? joueurs : args.length == 3 ? GESTES_CAISSE : List.of();
        } else if (depuis(args[0]) == FETE && aLaPermission.test(FETE.permission()) && args.length == 2) {
            choix = paliers;
        } else if (depuis(args[0]) == ACCUEIL && aLaPermission.test(ACCUEIL.permission()) && args.length == 2) {
            choix = joueurs;
        } else {
            choix = List.of();
        }
        return choix.stream().filter(mot -> mot.toLowerCase(Locale.ROOT).startsWith(debut)).toList();
    }
}
