package org.Cry_Legende.sHCasino;

/**
 * Les cycles d'activation du plugin. Un gestionnaire de plugins peut éteindre puis rallumer la même instance ; un essai de
 * démarrage de la base lancé pendant un cycle (sur un fil à part, parfois bloqué dans MariaDB) peut alors finir pendant le
 * suivant. Chaque essai garde le numéro du cycle qui l'a lancé et n'agit que si ce cycle est toujours en cours : un essai d'un
 * cycle fini ne publie rien, n'écrit rien, ne dit rien et ne relance rien, il referme seulement ce qu'il a ouvert. Entre une
 * extinction et le rallumage suivant, aucun cycle n'est en cours. Sur n'importe quel fil.
 */
final class Allumages {

    /** Avance à chaque activation et à chaque extinction : un numéro rendu par {@link #allumer()} ne sert qu'à un cycle. */
    private int courant;

    /** Activation : un nouveau cycle commence ; rend son numéro, que garde chaque essai de démarrage qu'il lance. */
    synchronized int allumer() {
        this.courant++;
        return this.courant;
    }

    /** Extinction : le cycle en cours finit, aucun de ses essais n'agit plus. */
    synchronized void eteindre() {
        this.courant++;
    }

    /** Vrai tant que ce cycle est celui en cours. */
    synchronized boolean enCours(int cycle) {
        return cycle == this.courant;
    }

    /**
     * Fait {@code action} seulement si ce cycle est toujours en cours, sans qu'une extinction ou une activation passe pendant :
     * ce que l'action publie, l'extinction qui suit le voit et le ferme. Rend faux, sans rien faire, pour un cycle fini.
     */
    synchronized boolean pourLeCycle(int cycle, Runnable action) {
        if (cycle != this.courant) {
            return false;
        }
        action.run();
        return true;
    }
}
