package org.Cry_Legende.sHCasino.donnees;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Vérifie, pendant que l'on joue, que ce serveur tient toujours le verrou de ses tables ({@link VerrouTables}). Sans
 * tâche qui revient : c'est la demande d'une partie (ou d'un mouvement de caisse) qui lance le contrôle, au plus une fois
 * par {@code intervalleMs}, sur un autre fil ; personne ne joue, aucun contrôle.
 *
 * <p>Verrou perdu : {@link #sain()} rend faux (les parties sont refusées), une seule ligne grave le dit, et le verrou est
 * repris aussitôt si personne d'autre ne le tient. Sinon on réessaie au contrôle suivant, sans redire la perte. Repris :
 * une ligne le dit et les parties reprennent.
 *
 * <p>{@link #sain()} se lit sur n'importe quel fil et n'attend jamais : il rend le résultat du dernier contrôle.
 */
public final class SanteVerrou {

    /** Ce que l'on contrôle : {@link VerrouTables} en jeu. Ses deux méthodes font des requêtes, jamais sur le fil du serveur. */
    public interface Verrou {
        boolean toujoursTenu();

        boolean reprendre();
    }

    private final Verrou verrou;
    private final LongSupplier horlogeMs;
    private final Consumer<Runnable> ailleurs;
    private final LongSupplier intervalleMs;
    private final Runnable perdu;
    private final Runnable repris;
    private final AtomicBoolean enCours = new AtomicBoolean();
    private volatile boolean tenu = true;
    private volatile long dernierControle;

    /**
     * Les millisecondes d'une horloge qui ne recule jamais ({@link System#nanoTime()}), d'origine quelconque : seules les
     * différences ont un sens. C'est celle du jeu ; l'heure du mur peut reculer (changement d'heure, correction du serveur
     * de temps) et suspendrait alors les contrôles jusqu'à ce qu'elle rattrape son retard.
     */
    public static long maintenantMs() {
        return System.nanoTime() / 1_000_000L;
    }

    /**
     * @param horlogeMs    des millisecondes d'une horloge qui ne recule pas ({@link #maintenantMs()}) ; seules les
     *                     différences comptent
     * @param ailleurs     lance une tâche sur un autre fil que celui du serveur (le planificateur asynchrone de Bukkit) ;
     *                     peut lever si le plugin s'arrête, le contrôle repart alors à la demande suivante
     * @param intervalleMs temps minimum entre deux contrôles ; le premier vient au plus tôt {@code intervalleMs} après
     *                     la création (le verrou vient d'être pris)
     * @param perdu        dit, une fois par perte, que le verrou est perdu (sur le fil du contrôle)
     * @param repris       dit que le verrou est repris (sur le fil du contrôle)
     */
    public SanteVerrou(Verrou verrou, LongSupplier horlogeMs, Consumer<Runnable> ailleurs, long intervalleMs, Runnable perdu,
                       Runnable repris) {
        this(verrou, horlogeMs, ailleurs, () -> intervalleMs, perdu, repris);
    }

    /**
     * Comme le précédent, avec un intervalle relu à chaque demande : un rechargement de la configuration le change sans
     * redémarrer ({@code base.verification-verrou-secondes}).
     */
    public SanteVerrou(Verrou verrou, LongSupplier horlogeMs, Consumer<Runnable> ailleurs, LongSupplier intervalleMs,
                       Runnable perdu, Runnable repris) {
        this.verrou = Objects.requireNonNull(verrou, "verrou");
        this.horlogeMs = Objects.requireNonNull(horlogeMs, "horlogeMs");
        this.ailleurs = Objects.requireNonNull(ailleurs, "ailleurs");
        this.intervalleMs = Objects.requireNonNull(intervalleMs, "intervalleMs");
        this.perdu = Objects.requireNonNull(perdu, "perdu");
        this.repris = Objects.requireNonNull(repris, "repris");
        this.dernierControle = horlogeMs.getAsLong();
    }

    /**
     * Vrai tant que le dernier contrôle a trouvé le verrou tenu (ou repris). Lance un contrôle sur un autre fil si le
     * précédent date d'au moins {@code intervalleMs} et qu'aucun n'est en cours ; n'attend pas son résultat.
     */
    public boolean sain() {
        long maintenant = this.horlogeMs.getAsLong();
        if (maintenant - this.dernierControle >= this.intervalleMs.getAsLong() && this.enCours.compareAndSet(false, true)) {
            this.dernierControle = maintenant;
            try {
                this.ailleurs.accept(this::controler);
            } catch (RuntimeException refus) {
                // le serveur ne lance plus de tâche (plugin en arrêt) : la prochaine demande réessaiera
                this.enCours.set(false);
            }
        }
        return this.tenu;
    }

    /** Le contrôle, sur un autre fil : toujours tenu ? sinon on le dit une fois et on le reprend si on peut. */
    void controler() {
        try {
            if (tenuSansLever()) {
                marquerRepris();
                return;
            }
            if (this.tenu) {
                this.tenu = false;
                dire(this.perdu);
            }
            if (reprisSansLever()) {
                marquerRepris();
            }
        } finally {
            this.enCours.set(false);
        }
    }

    private void marquerRepris() {
        if (!this.tenu) {
            this.tenu = true;
            dire(this.repris);
        }
    }

    private boolean tenuSansLever() {
        try {
            return this.verrou.toujoursTenu();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean reprisSansLever() {
        try {
            return this.verrou.reprendre();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static void dire(Runnable ligne) {
        try {
            ligne.run();
        } catch (RuntimeException ignoree) {
            // un journal qui échoue ne change rien à l'état du verrou
        }
    }
}
