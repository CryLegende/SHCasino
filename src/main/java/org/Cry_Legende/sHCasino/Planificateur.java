package org.Cry_Legende.sHCasino;

/**
 * Lance une action plus tard, sur le fil du serveur. Dans le jeu, c'est le planificateur de Bukkit ; les tests en donnent
 * un qui note le délai et lance l'action à la main.
 */
@FunctionalInterface
public interface Planificateur {

    /** Lance {@code action} sur le fil du serveur dans {@code ticks} ticks ; un délai négatif vaut 0 (au prochain tick). */
    void apres(int ticks, Runnable action);
}
