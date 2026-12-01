package org.Cry_Legende.sHCasino.jeux;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Source des nombres au hasard des jeux. En production, un générateur cryptographique ; dans les tests, une suite de
 * valeurs écrites d'avance pour rejouer une partie exacte.
 */
public interface Tirage {

    /** Un entier au hasard de 0 compris à {@code borne} exclue. */
    int entier(int borne);

    /** Le générateur cryptographique du serveur, un seul pour tous les jeux (SecureRandom sait servir plusieurs fils). */
    static Tirage securise() {
        return TirageSecurise.UNIQUE;
    }

    /**
     * Rend les valeurs données, dans l'ordre. Lève IllegalStateException quand une valeur ne tient pas dans la borne
     * demandée ou quand la liste est épuisée : un test qui tire plus que prévu échoue au lieu de s'égarer.
     */
    static Tirage suite(int... valeurs) {
        int[] copie = valeurs.clone();
        AtomicInteger position = new AtomicInteger();
        return borne -> {
            int rang = position.getAndIncrement();
            if (rang >= copie.length) {
                throw new IllegalStateException("la suite de " + copie.length + " valeurs est épuisée");
            }
            int valeur = copie[rang];
            if (valeur < 0 || valeur >= borne) {
                throw new IllegalStateException("la valeur " + valeur + " (rang " + rang + ") ne tient pas dans la borne " + borne);
            }
            return valeur;
        };
    }
}
