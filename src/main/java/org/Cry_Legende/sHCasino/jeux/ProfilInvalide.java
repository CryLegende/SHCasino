package org.Cry_Legende.sHCasino.jeux;

import java.math.BigDecimal;

/**
 * Un profil écrit par le staff est refusé. Le message dit le fichier et le profil fautifs ; il ne va qu'à la console et
 * à celui qui recharge, le rechargement gardant l'ancienne configuration.
 */
public final class ProfilInvalide extends Exception {

    private final String fichier;
    private final String profil;
    private final String detail;

    /** Refus d'un profil, avant de savoir de quel fichier il vient (voir {@link #dansFichier}). */
    public ProfilInvalide(String profil, String detail) {
        this(null, profil, detail);
    }

    /** Refus qui touche le fichier entier et pas un profil (symbole inconnu, section absente). */
    public static ProfilInvalide duFichier(String fichier, String detail) {
        return new ProfilInvalide(fichier, null, detail);
    }

    private ProfilInvalide(String fichier, String profil, String detail) {
        super(message(fichier, profil, detail));
        this.fichier = fichier;
        this.profil = profil;
        this.detail = detail;
    }

    /** Le même refus, avec le fichier d'où vient le profil. */
    public ProfilInvalide dansFichier(String nomDuFichier) {
        return new ProfilInvalide(nomDuFichier, profil, detail);
    }

    /** Fichier fautif, ou null tant que le chargeur ne l'a pas nommé. */
    public String fichier() {
        return fichier;
    }

    /** Identifiant du profil fautif, ou null quand c'est le fichier entier. */
    public String profil() {
        return profil;
    }

    /** Ce qui ne va pas, sans le nom du fichier ni du profil. */
    public String detail() {
        return detail;
    }

    private static String message(String fichier, String profil, String detail) {
        if (profil == null) {
            return "Le fichier " + fichier + " est refusé, " + detail + ".";
        }
        return "Le profil « " + profil + " »" + (fichier == null ? "" : " de " + fichier) + " est refusé, " + detail + ".";
    }

    /** Nombre écrit à la française, sans zéros inutiles : 97,5 ; 96,8052 ; 85. */
    public static String nombre(BigDecimal valeur) {
        return valeur.stripTrailingZeros().toPlainString().replace('.', ',');
    }
}
