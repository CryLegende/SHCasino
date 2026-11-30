package org.Cry_Legende.sHCasino.prix;

import java.math.BigDecimal;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Prix en centimes de SHCoins (long). Lecture de ce que tape un joueur (« 250 », « 1 000 », « 2,5M », « 1md ») et
 * écriture à la française (« 1 500 », « 2,50 »).
 */
public final class Prix {

    private static final Pattern NOMBRE = Pattern.compile("(\\d+)(?:[.,](\\d+))?(k|m|md)?");

    private Prix() {
    }

    /** Lit un prix tapé par un joueur ; lève PrixInvalide avec la clé du message à montrer. */
    public static long lire(String saisie) {
        String texte = saisie == null ? "" : saisie.replace(" ", "").replace(" ", "").replace(" ", "")
                .toLowerCase();
        if (texte.isEmpty()) {
            throw new PrixInvalide("erreur.prix-vide");
        }
        if (texte.startsWith("-")) {
            throw new PrixInvalide("erreur.prix-negatif");
        }
        Matcher m = NOMBRE.matcher(texte);
        if (!m.matches()) {
            throw new PrixInvalide("erreur.prix-invalide");
        }
        String entier = m.group(1);
        String decimales = m.group(2);
        String suffixe = m.group(3);
        // « 1,234 » ou « 1.234 » sans suffixe peut vouloir dire mille deux cent trente-quatre : on refuse plutôt que deviner
        if (suffixe == null && decimales != null && decimales.length() == 3 && !entier.equals("0")) {
            throw new PrixInvalide("erreur.prix-invalide");
        }
        BigDecimal valeur = new BigDecimal(decimales == null ? entier : entier + "." + decimales);
        if (suffixe != null) {
            valeur = valeur.movePointRight(switch (suffixe) {
                case "k" -> 3;
                case "m" -> 6;
                default -> 9;
            });
        }
        if (valeur.stripTrailingZeros().scale() > 2) {
            throw new PrixInvalide("erreur.prix-decimales");
        }
        try {
            return valeur.movePointRight(2).longValueExact();
        } catch (ArithmeticException e) {
            throw new PrixInvalide("erreur.prix-invalide");
        }
    }

    /** « 1 500 », « 2,50 », « 1 000 000,05 » (espace ordinaire entre les milliers). */
    public static String ecrire(long centimes) {
        return ecrire(centimes, ' ');
    }

    /** Un nombre d'objets, groupé par milliers : « 1 500 ». */
    public static String ecrireEntier(long nombre) {
        return ecrire(nombre * 100, ' ');
    }

    /** Comme ecrire, avec une espace insécable entre les milliers (étiquettes : jamais coupé en deux). */
    public static String ecrireInsecable(long centimes) {
        return ecrire(centimes, ' ');
    }

    private static String ecrire(long centimes, char separateur) {
        long entier = centimes / 100;
        long reste = Math.abs(centimes % 100);
        String chiffres = Long.toString(Math.abs(entier));
        StringBuilder sortie = new StringBuilder(chiffres.length() + 8);
        if (centimes < 0) {
            sortie.append('-');
        }
        for (int i = 0; i < chiffres.length(); i++) {
            if (i > 0 && (chiffres.length() - i) % 3 == 0) {
                sortie.append(separateur);
            }
            sortie.append(chiffres.charAt(i));
        }
        if (reste != 0) {
            sortie.append(',').append(reste < 10 ? "0" : "").append(reste);
        }
        return sortie.toString();
    }
}
