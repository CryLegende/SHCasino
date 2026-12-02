package org.Cry_Legende.sHCasino.jeux;

import java.math.BigDecimal;

/**
 * Un profil de jeu que le service des parties sait jouer : de quoi réserver le plus gros gain dans la caisse avant la mise,
 * tirer la partie, et l'écrire dans la base. Les machines à sous et la Cascade en ont un ; chacun reste libre de ce qu'il tire.
 *
 * @param <R> ce que ce profil tire
 */
public interface ProfilJeu<R extends ResultatJeu> {

    String id();

    String nom();

    /** Le nom du jeu que ce profil fait jouer, celui que les modèles de modeles.yml portent dans {@code jeu}. */
    String jeu();

    /** Le plus gros gain que le profil puisse verser, en centièmes de la mise : ce que la caisse doit couvrir. */
    int multiplicateurMaxCentiemes();

    /** Tire une partie. */
    R tirer(Tirage tirage);

    /** Le résultat tel que la base et le journal l'écrivent. */
    String ecrire(R resultat);

    /** Gain d'une mise pour un gain en centièmes de mise, arrondi au centime inférieur. */
    static long gain(long miseCentimes, int multiplicateurCentiemes) {
        if (miseCentimes < 0 || multiplicateurCentiemes < 0) {
            throw new IllegalArgumentException("la mise et le gain ne peuvent pas être négatifs");
        }
        return Math.multiplyExact(miseCentimes, (long) multiplicateurCentiemes) / 100;
    }

    /** Un multiplicateur en centièmes écrit à la française, sans zéros inutiles : 150 → « 1,5 », 500 → « 5 », 30 → « 0,3 ». */
    static String ecrireMultiplicateur(int centiemes) {
        return ProfilInvalide.nombre(BigDecimal.valueOf(centiemes, 2));
    }
}
