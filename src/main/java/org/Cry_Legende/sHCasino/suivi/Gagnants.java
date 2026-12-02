package org.Cry_Legende.sHCasino.suivi;

import org.Cry_Legende.sHCasino.donnees.Operation;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Les 10 derniers gains de chaque machine, gardés en mémoire (ils repartent à zéro au redémarrage) pour la fiche des gains.
 * Il lit les parties au moment où elles entrent dans la file d'écriture, comme {@link Suivi} : une partie sans gain, ou qui rend moins que sa
 * mise, n'y laisse rien. Fil du serveur.
 */
public final class Gagnants implements Consumer<Operation> {

    /** Le nombre de gains gardés par machine. */
    public static final int TAILLE = 10;

    /** Un gain : le nom du joueur à ce moment-là, ce qu'il a gagné en centimes, quand (millisecondes). */
    public record Gain(String joueur, long gain, long date) {
    }

    private final Function<UUID, String> nom;
    private final Map<Long, ArrayDeque<Gain>> parMachine = new HashMap<>();

    /** @param nom le nom d'un joueur (son identifiant à défaut) */
    public Gagnants(Function<UUID, String> nom) {
        this.nom = nom;
    }

    @Override
    public synchronized void accept(Operation op) {
        // un gain sous la mise n'est pas un gain : la part qu'un bac de la Cascade rend ne figure pas parmi les derniers gains
        if (op instanceof Operation.PartieJouee p && p.gain() > 0 && p.gain() >= p.mise()) {
            String joueur = this.nom.apply(p.joueur());
            ArrayDeque<Gain> gains = this.parMachine.computeIfAbsent(p.machine(), id -> new ArrayDeque<>());
            gains.addFirst(new Gain(joueur == null ? p.joueur().toString() : joueur, p.gain(), p.date()));
            while (gains.size() > TAILLE) {
                gains.removeLast();
            }
        }
    }

    /** Les derniers gains de la machine, le plus récent d'abord (au plus {@link #TAILLE}). */
    public synchronized List<Gain> derniers(long machine) {
        ArrayDeque<Gain> gains = this.parMachine.get(machine);
        return gains == null ? List.of() : List.copyOf(new ArrayList<>(gains));
    }

    /** La machine est retirée : ses gains s'oublient. */
    public synchronized void oublier(long machine) {
        this.parMachine.remove(machine);
    }
}
