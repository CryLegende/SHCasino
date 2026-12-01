package org.Cry_Legende.sHCasino.rendu;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Les nouveaux essais de dessin d'une machine dont BDC ne connaissait pas encore la direction quand son chunk est parti
 * (démarrage, rechargement de BDC) : sans eux, un joueur seul qui a reçu le chunk trop tôt garderait des fenêtres vides. Un
 * seul essai attend à la fois par machine, trois au plus, de plus en plus espacés ; chacun est planifié une fois, aucune
 * tâche ne se répète. Fil du serveur.
 */
final class EssaisDirection {

    /** Les délais des essais successifs, en ticks : le premier peu après, les suivants de plus en plus loin. */
    private static final int[] DELAIS = {5, 20, 80};

    /** Les essais déjà planifiés, par machine. */
    private final Map<Long, Integer> faits = new HashMap<>();
    private final Set<Long> enAttente = new HashSet<>();

    /**
     * Le délai du prochain essai de cette machine, en ticks, compté comme planifié et en attente ; -1 quand un essai attend
     * déjà ou qu'elle a eu ses trois.
     */
    int prochain(long machine) {
        int n = this.faits.getOrDefault(machine, 0);
        if (n >= DELAIS.length || !this.enAttente.add(machine)) {
            return -1;
        }
        this.faits.put(machine, n + 1);
        return DELAIS[n];
    }

    /** L'essai qui attendait est arrivé (ou n'a pas pu être planifié) : un autre peut l'être. */
    void arrive(long machine) {
        this.enAttente.remove(machine);
    }

    /** La machine est dessinée, ou partie : ses essais sont oubliés. */
    void oublier(long machine) {
        this.faits.remove(machine);
        this.enAttente.remove(machine);
    }

    /** Le nombre de machines dont des essais sont retenus. */
    int suivies() {
        return this.faits.size();
    }
}
