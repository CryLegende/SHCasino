package org.Cry_Legende.sHCasino.donnees;

import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * File d'écriture en base : les opérations partent dans l'ordre où elles ont été données, sur un seul fil à part, et
 * chacune est rappelée sur le fil du serveur une fois écrite.
 *
 * <ul>
 *   <li><b>Ordre</b> : un lot est tout ce qui attend (500 opérations au plus), écrit d'un seul coup dans une transaction,
 *       toujours dans l'ordre. Rien n'est jamais réordonné ni fusionné.</li>
 *   <li><b>Pas de perte</b> : un lot refusé reste en tête de la file et repart 2 secondes plus tard, avec ce qui s'est
 *       ajouté entre-temps. Le premier échec d'une série est signalé, avec l'opération en cause ; pas les suivants.</li>
 *   <li><b>Rappel</b> : le rappel d'une opération ne part qu'une fois le lot qui la contient validé, et il ne tourne
 *       qu'une fois. C'est ce qui permet de verser un gain seulement après que sa ligne a disparu de la base.</li>
 *   <li><b>Repos</b> : fil endormi tant que la file est vide, réveillé par {@link #ajouter}. Aucune scrutation.</li>
 * </ul>
 *
 * <p>À l'arrêt, {@link #vider} écrit ce qui reste, puis rappelle sur <i>le fil qui l'appelle</i> (celui du serveur dans
 * {@code onDisable}) tous les rappels dont le lot est validé et qui n'ont pas encore tourné, y compris ceux déjà confiés
 * au planificateur de Bukkit, qui refuse tout pendant l'arrêt. Un rappel qui ajoute une opération (un versement refusé
 * qui remet son gain en dette) est donc écrit avant la fin de {@code vider}.
 *
 * <p>Si le délai de {@code vider} est écoulé alors qu'un lot est en route vers la base, aucun nouveau lot ne part, mais
 * on attend encore le résultat de celui-là (de l'ordre du délai d'une requête, 30 s) : s'il est validé, ses rappels
 * tournent sur le fil appelant comme les autres, et un gain dont la ligne vient de disparaître est bien versé. Ce qui
 * n'est pas parti est journalisé « non écrite » ; ce qui est parti sans réponse sûre, « peut-être écrite, rappel non
 * lancé » : la base a pu valider sans que la réponse nous revienne, il faut regarder la ligne avant de la refaire.
 */
public final class Ecrivain {

    /** Où l'on écrit : tout le lot dans une seule transaction, dans l'ordre, ou rien. */
    public interface Cible {
        void ecrire(List<Operation> lot) throws SQLException;
    }

    static final Duration DELAI_RETENTE = Duration.ofSeconds(2);
    /** Pendant l'arrêt on réessaie plus vite : le temps est compté. */
    private static final Duration DELAI_RETENTE_ARRET = Duration.ofMillis(200);
    private static final int LOT_MAX = 500;

    /** Combien de temps {@link #vider} attend encore le résultat du lot en route une fois son délai écoulé (un peu plus que le socketTimeout de 30 s). */
    static final Duration GRACE_ARRET = Duration.ofSeconds(35);

    /** ABANDON : le délai de {@link #vider} est écoulé, plus aucun lot ne part, on attend seulement celui qui est en route. */
    private enum Etat { NOUVEAU, EN_MARCHE, VIDAGE, ABANDON, ARRETE }

    private static final class Rappel {
        final Runnable action;
        final AtomicBoolean fait = new AtomicBoolean();

        Rappel(Runnable action) {
            this.action = action;
        }
    }

    private record Entree(Operation op, Rappel apres) {
    }

    private final Cible cible;
    private final Consumer<Runnable> versFilServeur;
    private final Consumer<String> avertir;
    private final Duration delaiRetente;
    private final Duration graceArret;
    private final boolean synchrone;

    private final Object verrou = new Object();
    /** Tout ce qui attend d'être écrit, y compris le lot en cours d'écriture (retiré seulement une fois validé). */
    private final ArrayDeque<Entree> file = new ArrayDeque<>();
    /** Rappels dont le lot est validé et qui n'ont pas encore tourné, dans l'ordre. */
    private final ArrayDeque<Rappel> aRappeler = new ArrayDeque<>();
    private Etat etat = Etat.NOUVEAU;
    private long prochaineTentative = System.nanoTime();
    private boolean serieEchecs;
    /** Nombre d'opérations du lot parti vers la base dont on attend la réponse ; 0 quand aucun lot n'est en route. */
    private int enEcriture;
    /**
     * Les {@code dejaEnvoyees} premières opérations de la file sont parties au moins une fois sans réponse sûre (en route,
     * ou refusées par une erreur qui peut venir après la validation) : la base a pu les écrire. Les suivantes ne sont
     * jamais parties.
     */
    private int dejaEnvoyees;
    private Thread fil;

    public Ecrivain(Cible cible, Consumer<Runnable> versFilServeur, Consumer<String> avertir) {
        this(cible, versFilServeur, avertir, DELAI_RETENTE, GRACE_ARRET, false);
    }

    /** Comme le constructeur public, avec le délai entre deux essais (les tests le raccourcissent). */
    Ecrivain(Cible cible, Consumer<Runnable> versFilServeur, Consumer<String> avertir, Duration delaiRetente) {
        this(cible, versFilServeur, avertir, delaiRetente, GRACE_ARRET, false);
    }

    /** Comme le précédent, avec le temps d'attente du lot en route à l'arrêt (les tests le raccourcissent). */
    Ecrivain(Cible cible, Consumer<Runnable> versFilServeur, Consumer<String> avertir, Duration delaiRetente,
             Duration graceArret) {
        this(cible, versFilServeur, avertir, delaiRetente, graceArret, false);
    }

    private Ecrivain(Cible cible, Consumer<Runnable> versFilServeur, Consumer<String> avertir, Duration delaiRetente,
                     Duration graceArret, boolean synchrone) {
        this.cible = Objects.requireNonNull(cible, "cible");
        this.versFilServeur = Objects.requireNonNull(versFilServeur, "versFilServeur");
        this.avertir = Objects.requireNonNull(avertir, "avertir");
        this.delaiRetente = Objects.requireNonNull(delaiRetente, "delaiRetente");
        this.graceArret = Objects.requireNonNull(graceArret, "graceArret");
        this.synchrone = synchrone;
    }

    /**
     * Un écrivain pour les tests des autres classes : chaque {@code ajouter} écrit tout de suite dans {@code base}, puis
     * lance son rappel tout de suite, sur le fil qui appelle. Pas de fil, rien à démarrer ni à vider.
     */
    public static Ecrivain synchronePourTests(Consumer<List<Operation>> base) {
        Objects.requireNonNull(base, "base");
        return new Ecrivain(base::accept, Runnable::run, message -> { }, DELAI_RETENTE, GRACE_ARRET, true);
    }

    /** Lance le fil d'écriture (« SHCasino-ecriture »). Sans effet s'il tourne déjà ou si l'écrivain est arrêté. */
    public void demarrer() {
        synchronized (this.verrou) {
            if (this.etat == Etat.NOUVEAU) {
                lancerSousVerrou();
            }
        }
    }

    /** Met l'opération dans la file. Rend faux si l'écriture est arrêtée : l'opération n'est alors pas gardée (voir {@link #ajouter(Operation, Runnable)}). */
    public boolean ajouter(Operation op) {
        return ajouter(op, null);
    }

    /**
     * Met l'opération dans la file ; {@code apresEcriture} tourne sur le fil du serveur une fois validé le lot qui la
     * contient (jamais avant, jamais deux fois).
     *
     * <p>Rend vrai quand l'opération est gardée, faux quand l'écriture est arrêtée ({@link #vider} a rendu la main ou son
     * délai est écoulé) : l'opération est alors perdue et son rappel ne tournera jamais. L'écrivain le journalise, mais
     * seul l'appelant sait ce que cette opération valait (un gain dû, par exemple) et doit le dire à son tour.
     */
    public boolean ajouter(Operation op, Runnable apresEcriture) {
        Objects.requireNonNull(op, "op");
        if (this.synchrone) {
            try {
                this.cible.ecrire(List.of(op));
            } catch (SQLException e) {
                throw new IllegalStateException("écriture de test refusée : " + e.getMessage(), e);
            }
            if (apresEcriture != null) {
                apresEcriture.run();
            }
            return true;
        }
        boolean perdue = false;
        synchronized (this.verrou) {
            if (this.etat == Etat.ARRETE || this.etat == Etat.ABANDON) {
                perdue = true;
            } else {
                this.file.addLast(new Entree(op, apresEcriture == null ? null : new Rappel(apresEcriture)));
                this.verrou.notifyAll();
            }
        }
        if (perdue) {
            dire("opération non écrite, l'écriture en base est arrêtée : " + op);
        }
        return !perdue;
    }

    /** Le nombre d'opérations pas encore validées en base (le lot en cours d'écriture compte). */
    public int enAttente() {
        synchronized (this.verrou) {
            return this.file.size();
        }
    }

    /**
     * À l'arrêt du plugin : écrit tout ce qui reste (en réessayant jusqu'à {@code attente}), rappelle sur ce fil ce qui
     * doit l'être, puis arrête le fil d'écriture.
     *
     * <p>Quand {@code attente} est écoulée, plus aucun lot ne part, mais on attend encore le résultat du lot déjà en route
     * (au plus 35 s) : s'il est validé, ses rappels tournent ici, sur ce fil, comme les autres. Ce qui n'a pas pu être
     * écrit est journalisé opération par opération : « non écrite » pour ce qui n'est jamais parti (la ligne de la base
     * est restée telle quelle), « peut-être écrite, rappel non lancé » pour ce qui est parti sans réponse sûre. Un lot qui
     * ne répond toujours pas après cette attente et qui est validé plus tard est journalisé de même, opération par
     * opération, pour celles qui avaient un rappel.
     */
    public void vider(Duration attente) {
        if (this.synchrone) {
            return;
        }
        long limite = System.nanoTime() + attente.toNanos();
        synchronized (this.verrou) {
            if (this.etat == Etat.NOUVEAU && this.file.isEmpty()) {
                this.etat = Etat.ARRETE;
            }
            if (this.etat == Etat.NOUVEAU) {
                lancerSousVerrou();
            }
            if (this.etat == Etat.EN_MARCHE) {
                this.etat = Etat.VIDAGE;
                this.prochaineTentative = System.nanoTime();
                this.verrou.notifyAll();
            }
        }
        // 1. écrire ce qui reste, en lançant ici les rappels des lots validés (qui peuvent ajouter des opérations)
        while (true) {
            List<Rappel> aFaire;
            synchronized (this.verrou) {
                while (true) {
                    if (!this.aRappeler.isEmpty()) {
                        aFaire = new ArrayList<>(this.aRappeler);
                        break;
                    }
                    if (this.file.isEmpty() || this.etat == Etat.ARRETE || this.etat == Etat.ABANDON) {
                        aFaire = List.of();
                        break;
                    }
                    long reste = limite - System.nanoTime();
                    if (reste <= 0 || attendre(reste)) {
                        // délai écoulé, ou serveur interrompu : plus de nouveau lot
                        aFaire = List.of();
                        break;
                    }
                }
            }
            if (aFaire.isEmpty()) {
                break;
            }
            for (Rappel rappel : aFaire) {
                executer(rappel);
            }
        }
        // 2. on ferme la porte, toujours : une opération arrivée depuis le dernier contrôle de la file vide est triée ici
        // et journalisée au lieu d'être perdue en silence. Si le délai est écoulé, on attend d'abord le résultat du lot
        // en route, sans en lancer d'autre.
        List<Entree> nonEcrites = new ArrayList<>();
        List<Entree> peutEtreEcrites = new ArrayList<>();
        synchronized (this.verrou) {
            if (this.etat != Etat.ARRETE) {
                this.etat = Etat.ABANDON;
                this.verrou.notifyAll();
                long finGrace = System.nanoTime() + this.graceArret.toNanos();
                while (this.enEcriture > 0) {
                    long reste = finGrace - System.nanoTime();
                    if (reste <= 0 || attendre(reste)) {
                        break;
                    }
                }
                int parties = this.dejaEnvoyees;
                for (Entree entree : this.file) {
                    if (parties-- > 0) {
                        peutEtreEcrites.add(entree);
                    } else {
                        nonEcrites.add(entree);
                    }
                }
            }
            this.etat = Etat.ARRETE;
            this.verrou.notifyAll();
        }
        // 3. rappels du lot validé pendant l'attente, sur ce fil ; un rappel qui ajouterait une opération la voit refusée et journalisée
        while (true) {
            List<Rappel> aFaire;
            synchronized (this.verrou) {
                aFaire = new ArrayList<>(this.aRappeler);
            }
            if (aFaire.isEmpty()) {
                break;
            }
            for (Rappel rappel : aFaire) {
                executer(rappel);
            }
        }
        for (Entree entree : peutEtreEcrites) {
            dire("opération peut-être écrite à l'arrêt (la base n'a pas confirmé), rappel non lancé, à vérifier dans la base : "
                    + entree.op());
        }
        for (Entree entree : nonEcrites) {
            dire("opération non écrite à l'arrêt, elle n'est pas partie avant la fin de l'attente : " + entree.op());
        }
    }

    /** L'état du fil d'écriture, pour les tests (endormi sans délai quand il n'y a rien à faire). */
    Thread.State etatDuFil() {
        synchronized (this.verrou) {
            return this.fil == null ? Thread.State.NEW : this.fil.getState();
        }
    }

    private void lancerSousVerrou() {
        this.etat = Etat.EN_MARCHE;
        this.fil = new Thread(this::boucle, "SHCasino-ecriture");
        this.fil.setDaemon(true);
        this.fil.start();
    }

    private void boucle() {
        while (true) {
            List<Entree> lot;
            synchronized (this.verrou) {
                while (true) {
                    if (this.etat == Etat.ARRETE || this.etat == Etat.ABANDON) {
                        return;
                    }
                    if (this.file.isEmpty()) {
                        attendreSansInterruption(0);
                        continue;
                    }
                    long reste = this.prochaineTentative - System.nanoTime();
                    if (reste <= 0) {
                        break;
                    }
                    attendreSansInterruption(reste);
                }
                lot = new ArrayList<>(Math.min(this.file.size(), LOT_MAX));
                for (Entree entree : this.file) {
                    if (lot.size() == LOT_MAX) {
                        break;
                    }
                    lot.add(entree);
                }
                this.enEcriture = lot.size();
                this.dejaEnvoyees = Math.max(this.dejaEnvoyees, lot.size());
            }
            try {
                this.cible.ecrire(operations(lot));
            } catch (SQLException | RuntimeException | LinkageError e) {
                // LinkageError : un pilote absent ou cassé ne doit pas tuer le fil en silence, la file attendrait pour rien
                echec(lot, e);
                continue;
            }
            valide(lot);
        }
    }

    private static List<Operation> operations(List<Entree> lot) {
        List<Operation> operations = new ArrayList<>(lot.size());
        for (Entree entree : lot) {
            operations.add(entree.op());
        }
        return List.copyOf(operations);
    }

    private void echec(List<Entree> lot, Throwable e) {
        boolean premier;
        int enAttente;
        synchronized (this.verrou) {
            Duration delai = this.etat == Etat.VIDAGE ? DELAI_RETENTE_ARRET : this.delaiRetente;
            this.prochaineTentative = System.nanoTime() + delai.toNanos();
            premier = !this.serieEchecs;
            this.serieEchecs = true;
            enAttente = this.file.size();
            this.enEcriture = 0;
            this.verrou.notifyAll();
        }
        if (premier) {
            dire("écriture en base impossible (" + e + "), nouvel essai dans " + this.delaiRetente.toSeconds()
                    + " s ; " + enAttente + " opération(s) en attente, la première est " + lot.get(0).op());
        }
    }

    /**
     * Le lot est validé : il quitte la file, ses rappels partent vers le fil du serveur. À l'arrêt ils restent pour
     * {@link #vider}, qui les lance sur son fil. Si {@code vider} a déjà rendu la main, personne ne peut plus les lancer :
     * chaque opération qui avait un rappel est journalisée.
     */
    private void valide(List<Entree> lot) {
        List<Rappel> aPoster = new ArrayList<>();
        List<Entree> sansRappel = new ArrayList<>();
        synchronized (this.verrou) {
            for (int i = 0; i < lot.size(); i++) {
                this.file.pollFirst();
            }
            this.serieEchecs = false;
            this.enEcriture = 0;
            this.dejaEnvoyees = 0;
            boolean tardif = this.etat == Etat.ARRETE;
            for (Entree entree : lot) {
                if (entree.apres() == null) {
                    continue;
                }
                if (tardif) {
                    sansRappel.add(entree);
                    continue;
                }
                this.aRappeler.addLast(entree.apres());
                if (this.etat == Etat.EN_MARCHE) {
                    aPoster.add(entree.apres());
                }
            }
            this.verrou.notifyAll();
        }
        for (Entree entree : sansRappel) {
            dire("opération écrite après la fin de l'attente à l'arrêt, rappel non lancé : " + entree.op());
        }
        for (Rappel rappel : aPoster) {
            try {
                this.versFilServeur.accept(() -> executer(rappel));
            } catch (RuntimeException refus) {
                // il reste dans aRappeler : vider() le lancera si le serveur s'arrête
                dire("rappel après écriture impossible à confier au fil du serveur : " + refus);
            }
        }
    }

    /** Lance un rappel une seule fois, d'où qu'il soit demandé (fil du serveur ou {@link #vider}). */
    private void executer(Rappel rappel) {
        if (!rappel.fait.compareAndSet(false, true)) {
            return;
        }
        synchronized (this.verrou) {
            this.aRappeler.remove(rappel);
        }
        try {
            rappel.action.run();
        } catch (RuntimeException e) {
            dire("un rappel après écriture a échoué : " + e);
        }
    }

    /**
     * Attend sous le verrou : {@code nanos} nanosecondes, ou sans limite si {@code nanos} vaut 0. Rend vrai si le fil a
     * été interrompu (l'indicateur d'interruption est alors remis, à l'appelant d'en tenir compte).
     */
    private boolean attendre(long nanos) {
        try {
            if (nanos <= 0) {
                this.verrou.wait();
            } else {
                this.verrou.wait(Math.max(1, (nanos + 999_999) / 1_000_000));
            }
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return true;
        }
    }

    /** Le fil d'écriture ne s'arrête que par {@link #vider} : une interruption perdue ne doit pas le faire tourner à vide. */
    private void attendreSansInterruption(long nanos) {
        if (attendre(nanos)) {
            Thread.interrupted();
        }
    }

    private void dire(String message) {
        try {
            this.avertir.accept(message);
        } catch (RuntimeException ignoree) {
            // un journal qui échoue ne doit pas arrêter l'écriture
        }
    }
}
