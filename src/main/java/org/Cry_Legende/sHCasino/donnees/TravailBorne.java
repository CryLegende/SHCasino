package org.Cry_Legende.sHCasino.donnees;

import java.time.Duration;

/**
 * Un travail qui parle à la base et qui ne revient peut-être jamais (MariaDB bloquée : disque plein, verrou de métadonnées) :
 * lancé sur un fil à part, attendu au plus {@code delai}. Sert à l'arrêt, où le temps est compté.
 */
final class TravailBorne {

    private TravailBorne() {
    }

    /**
     * Lance {@code travail} sur un fil à part (daemon : il ne retient pas l'arrêt de la machine virtuelle) et attend au plus
     * {@code delai}. Rend vrai s'il est fini, faux sinon : il continue alors seul, c'est à l'appelant de le débloquer s'il le
     * peut. Un fil interrompu n'attend pas plus, et garde son indicateur d'interruption.
     */
    static boolean executer(String nomDuFil, Duration delai, Runnable travail) {
        Thread fil = lancer(nomDuFil, travail);
        try {
            fil.join(Math.max(1, delai.toMillis()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return !fil.isAlive();
    }

    /**
     * Lance {@code travail} sur un fil à part (daemon) sans l'attendre du tout : pour ce qui peut traîner et dont personne
     * n'attend le résultat.
     */
    static Thread lancer(String nomDuFil, Runnable travail) {
        Thread fil = new Thread(travail, nomDuFil);
        fil.setDaemon(true);
        fil.start();
        return fil;
    }
}
