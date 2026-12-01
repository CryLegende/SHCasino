package org.Cry_Legende.sHCasino.gains;

import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Lectures;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GainsDusTest {

    static final UUID J = new UUID(2, 2);
    static final UUID AUTRE = new UUID(2, 3);

    static final class Banque implements GainsDus.Versement {
        final List<Long> depots = new ArrayList<>();
        final List<String> evenements;
        final List<Operation> base;
        /** Pour chaque dépôt : la suppression de la ligne était-elle déjà validée en base au moment où l'argent est parti ? */
        final List<Boolean> ligneDejaSupprimee = new ArrayList<>();
        boolean refuse;
        boolean plante;
        boolean enLigne = true;

        Banque(List<String> evenements, List<Operation> base) {
            this.evenements = evenements;
            this.base = base;
        }

        public boolean deposer(UUID joueur, long montant) {
            if (plante) {
                throw new IllegalStateException("économie en panne");
            }
            if (refuse) {
                evenements.add("refus " + montant);
                return false;
            }
            ligneDejaSupprimee.add(base.stream().anyMatch(op -> op instanceof Operation.GainDuSolde));
            evenements.add("dépôt " + montant);
            depots.add(montant);
            return true;
        }

        public boolean enLigne(UUID joueur) {
            return enLigne;
        }
    }

    /** Tout ce qu'il faut pour un test : une base qui garde ses écritures, une banque, un journal des événements dans l'ordre. */
    static final class Banc {
        final List<Operation> base = new ArrayList<>();
        final List<String> evenements = new ArrayList<>();
        final List<String> journal = new ArrayList<>();
        final Banque banque = new Banque(evenements, base);
        final GainsDus gains;

        Banc() {
            Ecrivain direct = Ecrivain.synchronePourTests(lot -> {
                for (Operation op : lot) {
                    base.add(op);
                    evenements.add("écrit " + op.getClass().getSimpleName());
                }
            });
            gains = new GainsDus(direct, banque, () -> 1000L, journal::add);
        }

        Operation derniere() {
            return base.get(base.size() - 1);
        }
    }

    @Test void payeUneSeuleFois() {
        Banc b = new Banc();
        GainsDus.GainDu du = b.gains.creer(J, 750_000, "partie", 42L);
        AtomicInteger rappels = new AtomicInteger();
        b.gains.solder(du.id(), ok -> rappels.incrementAndGet());
        b.gains.solder(du.id(), ok -> rappels.incrementAndGet());
        assertEquals(List.of(750_000L), b.banque.depots);
        assertEquals(new Operation.GainDuSolde(du.id()), b.derniere());
        assertEquals(1, rappels.get(), "seul l'appel qui lance le paiement est rappelé");
        assertEquals(0, b.gains.totalDu(J));
        assertEquals(0, b.gains.enAttente());
    }

    @Test void suppressionEcriteAvantLeVersement() {
        Banc b = new Banc();
        GainsDus.GainDu du = b.gains.creer(J, 10, "partie", null);
        AtomicBoolean rappele = new AtomicBoolean();
        AtomicReference<Boolean> resultat = new AtomicReference<>();
        b.gains.solder(du.id(), ok -> {
            rappele.set(true);
            resultat.set(ok);
        });
        assertTrue(rappele.get(), "le rappel a bien tourné");
        assertEquals(Boolean.TRUE, resultat.get());
        // l'ordre exact : la ligne est inscrite, puis supprimée et validée, puis seulement l'argent part
        assertEquals(List.of("écrit GainDuCree", "écrit GainDuSolde", "dépôt 10"), b.evenements);
        assertEquals(List.of(true), b.banque.ligneDejaSupprimee, "au moment du dépôt, la suppression était déjà en base");
    }

    @Test void versementRefuseResteDu() {
        Banc b = new Banc();
        b.banque.refuse = true;
        GainsDus.GainDu du = b.gains.creer(J, 10, "partie", 7L);
        AtomicBoolean rappele = new AtomicBoolean();
        AtomicReference<Boolean> resultat = new AtomicReference<>();
        b.gains.solder(du.id(), ok -> {
            rappele.set(true);
            resultat.set(ok);
        });
        assertTrue(rappele.get());
        assertEquals(Boolean.FALSE, resultat.get());
        assertEquals(10, b.gains.totalDu(J));
        assertEquals(1, b.gains.enAttente());
        Operation.GainDuCree remise = assertInstanceOf(Operation.GainDuCree.class, b.derniere());
        assertEquals(new Operation.GainDuCree(du.id(), J, 10, "partie", 7L, 1000L), remise,
                "même numéro, même partie, même date : la ligne revient telle qu'elle était");
        assertEquals(List.of("écrit GainDuCree", "écrit GainDuSolde", "refus 10", "écrit GainDuCree"), b.evenements);
        assertTrue(b.journal.stream().anyMatch(l -> l.contains("non versé") && l.contains("0,10")), b.journal.toString());

        b.banque.refuse = false;
        b.gains.connexion(J);
        assertEquals(List.of(10L), b.banque.depots);
        assertEquals(0, b.gains.totalDu(J));
    }

    @Test void versementQuiPlanteResteDuEtRienNeSePerd() {
        Banc b = new Banc();
        b.banque.plante = true;
        GainsDus.GainDu du = b.gains.creer(J, 25_000, "remboursement", null);
        AtomicReference<Boolean> resultat = new AtomicReference<>();
        b.gains.solder(du.id(), resultat::set);
        assertEquals(Boolean.FALSE, resultat.get());
        assertEquals(25_000, b.gains.totalDu(J));
        assertInstanceOf(Operation.GainDuCree.class, b.derniere());
        assertTrue(b.journal.stream().anyMatch(l -> l.contains("économie en panne") && l.contains("250")), b.journal.toString());

        b.banque.plante = false;
        b.gains.connexion(J);
        assertEquals(List.of(25_000L), b.banque.depots);
        assertEquals(0, b.gains.totalDu(J));
    }

    @Test void apresUnArretBrutalPayeALaConnexion() {
        Banc b = new Banc();
        b.gains.charger(List.of(new Lectures.GainDuLu(5L, J, 300, "partie", 41L, 900L),
                new Lectures.GainDuLu(6L, J, 200, "remboursement", null, 950L)));
        assertEquals(2, b.gains.enAttente());
        assertEquals(500, b.gains.totalDu(J));
        b.gains.connexion(J);
        assertEquals(List.of(300L, 200L), b.banque.depots);
        assertEquals(List.of(new Operation.GainDuSolde(5L), new Operation.GainDuSolde(6L)), b.base);
        b.gains.connexion(J);
        assertEquals(2, b.banque.depots.size());
        assertEquals(0, b.gains.enAttente());
    }

    @Test void chargerGardeLaPartieEtLaDateEnCasDeRefus() {
        Banc b = new Banc();
        b.banque.refuse = true;
        b.gains.charger(List.of(new Lectures.GainDuLu(5L, J, 300, "partie", 41L, 900L)));
        b.gains.connexion(J);
        assertEquals(new Operation.GainDuCree(5L, J, 300, "partie", 41L, 900L), b.derniere());
    }

    @Test void chargerIgnoreUneLigneIllisibleSansBloquerLesAutres() {
        Banc b = new Banc();
        b.gains.charger(List.of(new Lectures.GainDuLu(5L, J, 0, "partie", null, 900L),
                new Lectures.GainDuLu(6L, J, 200, "partie", null, 950L)));
        assertEquals(1, b.gains.enAttente());
        assertEquals(200, b.gains.totalDu(J));
        assertTrue(b.journal.stream().anyMatch(l -> l.contains("illisible") && l.contains("5")), b.journal.toString());
    }

    @Test void joueurHorsLigneGardeSonGainPourLaConnexion() {
        Banc b = new Banc();
        GainsDus.GainDu du = b.gains.creer(J, 400, "partie", 1L);
        b.banque.enLigne = false;
        AtomicReference<Boolean> resultat = new AtomicReference<>();
        b.gains.solder(du.id(), resultat::set);
        assertEquals(Boolean.FALSE, resultat.get(), "le rappel dit que rien n'a été versé");
        b.gains.connexion(J);
        assertEquals(List.of("écrit GainDuCree"), b.evenements, "ni suppression en base ni argent tant que le joueur est absent");
        assertTrue(b.banque.depots.isEmpty());
        assertEquals(400, b.gains.totalDu(J));

        b.banque.enLigne = true;
        b.gains.connexion(J);
        assertEquals(List.of(400L), b.banque.depots);
        assertEquals(0, b.gains.totalDu(J));
    }

    @Test void connexionNePayeQueSonJoueur() {
        Banc b = new Banc();
        b.gains.creer(J, 100, "partie", null);
        b.gains.creer(AUTRE, 900, "partie", null);
        b.gains.connexion(J);
        assertEquals(List.of(100L), b.banque.depots);
        assertEquals(900, b.gains.totalDu(AUTRE));
        assertEquals(1, b.gains.enAttente());
    }

    @Test void gainNulOuNegatifRefuse() {
        Banc b = new Banc();
        assertThrows(IllegalArgumentException.class, () -> b.gains.creer(J, 0, "partie", null));
        assertThrows(IllegalArgumentException.class, () -> b.gains.creer(J, -5, "partie", null));
        assertTrue(b.base.isEmpty());
        assertEquals(0, b.gains.enAttente());
    }

    @Test void journalNeMontrePasLesCentimesBruts() {
        Banc b = new Banc();
        GainsDus.GainDu du = b.gains.creer(J, 750_000, "partie", 42L);
        b.gains.solder(du.id(), ok -> { });
        assertEquals(1, b.journal.size(), b.journal.toString());
        assertTrue(b.journal.get(0).contains("7 500"), b.journal.get(0));
        assertFalse(b.journal.get(0).contains("750000") || b.journal.get(0).contains("750 000"), b.journal.get(0));
        assertTrue(b.journal.get(0).contains(J.toString()) && b.journal.get(0).contains("partie"), b.journal.get(0));
    }

    /**
     * Avec le vrai écrivain (fil à part, rappels confiés au fil du serveur), la ligne est « en cours » tant que le
     * rappel n'a pas tourné : une deuxième connexion dans ce laps de temps ne paie rien de plus.
     */
    @Test void deuxConnexionsDeSuiteNePayentPasDeuxFois() {
        List<Operation> base = new CopyOnWriteArrayList<>();
        List<Runnable> filServeur = new CopyOnWriteArrayList<>();
        Ecrivain ecrivain = new Ecrivain(lot -> base.addAll(lot), filServeur::add, m -> { });
        Banque banque = new Banque(new ArrayList<>(), base);
        GainsDus gains = new GainsDus(ecrivain, banque, () -> 1000L, m -> { });
        ecrivain.demarrer();
        gains.charger(List.of(new Lectures.GainDuLu(5L, J, 300, "partie", null, 900L),
                new Lectures.GainDuLu(6L, J, 200, "partie", null, 950L)));

        gains.connexion(J);
        gains.connexion(J);              // le premier paiement est encore en route
        assertEquals(500, gains.totalDu(J), "en cours de paiement, le gain compte encore comme dû");
        ecrivain.vider(Duration.ofSeconds(10));   // écrit, puis lance ici les rappels : les versements

        assertEquals(List.of(300L, 200L), banque.depots);
        assertEquals(List.of(new Operation.GainDuSolde(5L), new Operation.GainDuSolde(6L)), List.copyOf(base),
                "une seule suppression par ligne");
        assertEquals(0, gains.totalDu(J));
        assertEquals(0, gains.enAttente());
        filServeur.forEach(Runnable::run);   // les rappels déjà lancés par vider ne tournent pas une deuxième fois
        assertEquals(2, banque.depots.size());
    }

    @Test void arretPropreVerseUnGainDontLaLigneVientDeDisparaitre() {
        List<Operation> base = new CopyOnWriteArrayList<>();
        Ecrivain ecrivain = new Ecrivain(lot -> base.addAll(lot), r -> {
            throw new IllegalStateException("le planificateur refuse tout pendant l'arrêt");
        }, m -> { });
        Banque banque = new Banque(new ArrayList<>(), base);
        GainsDus gains = new GainsDus(ecrivain, banque, () -> 1000L, m -> { });
        ecrivain.demarrer();
        gains.charger(List.of(new Lectures.GainDuLu(5L, J, 300, "partie", null, 900L)));
        gains.connexion(J);
        ecrivain.vider(Duration.ofSeconds(10));
        assertEquals(List.of(300L), banque.depots, "l'argent part avant la fin de vider, jamais perdu");
        assertEquals(List.of(true), banque.ligneDejaSupprimee);
        assertEquals(0, gains.enAttente());
    }

    /** Écrit comme la base, mais le premier lot reste en route (sans réponse) jusqu'à {@link #libererDans}. */
    static final class CibleBloquante implements Ecrivain.Cible {
        final CountDownLatch enRoute = new CountDownLatch(1);
        private final CountDownLatch liberation = new CountDownLatch(1);
        private final AtomicInteger appels = new AtomicInteger();
        final List<Operation> base;

        CibleBloquante(List<Operation> base) {
            this.base = base;
        }

        public void ecrire(List<Operation> lot) throws SQLException {
            if (appels.getAndIncrement() == 0) {
                enRoute.countDown();
                try {
                    liberation.await();
                } catch (InterruptedException e) {
                    throw new SQLException("interrompu", e);
                }
            }
            base.addAll(lot);
        }

        void libererDans(long ms) {
            Thread t = new Thread(() -> {
                try {
                    Thread.sleep(ms);
                } catch (InterruptedException ignoree) {
                    // rien
                }
                liberation.countDown();
            });
            t.setDaemon(true);
            t.start();
        }
    }

    /**
     * La suppression de la ligne est validée après la fin du délai de {@code vider} : le versement tourne pendant l'arrêt,
     * il est refusé, et la ligne ne peut plus être réécrite. Le gain est perdu, et le journal le dit comme tel.
     */
    @Test void versementRefuseQuandLEcritureEstDejaArreteeEstJournalisePerdu() throws Exception {
        List<Operation> base = new CopyOnWriteArrayList<>();
        CibleBloquante cible = new CibleBloquante(base);
        List<String> journal = new CopyOnWriteArrayList<>();
        Ecrivain ecrivain = new Ecrivain(cible, r -> {
            throw new IllegalStateException("le planificateur refuse tout pendant l'arrêt");
        }, m -> { });
        Banque banque = new Banque(new ArrayList<>(), base);
        banque.refuse = true;
        GainsDus gains = new GainsDus(ecrivain, banque, () -> 1000L, journal::add);
        ecrivain.demarrer();
        gains.charger(List.of(new Lectures.GainDuLu(5L, J, 25_000, "partie", 41L, 900L)));
        gains.connexion(J);
        assertTrue(cible.enRoute.await(5, TimeUnit.SECONDS), "la suppression est en route vers la base");
        cible.libererDans(300);
        ecrivain.vider(Duration.ofMillis(100));

        assertTrue(banque.depots.isEmpty());
        assertEquals(List.of(new Operation.GainDuSolde(5L)), List.copyOf(base), "la ligne a bien été supprimée, rien ne l'a remise");
        assertTrue(journal.stream().anyMatch(l -> l.contains("PERDU") && l.contains(" 5 ") && l.contains(J.toString())
                && l.contains("250") && l.contains("à la main")), journal.toString());
        assertTrue(journal.stream().noneMatch(l -> l.contains("reste dû")), "ne dit pas « reste dû » d'un gain perdu : " + journal);
    }

    @Test void ecritureArreteeLeGainResteDuEtLeRappelDitFaux() {
        List<Operation> base = new CopyOnWriteArrayList<>();
        List<String> journal = new CopyOnWriteArrayList<>();
        Ecrivain ecrivain = new Ecrivain(base::addAll, r -> { }, m -> { });
        ecrivain.vider(Duration.ofSeconds(1));
        Banque banque = new Banque(new ArrayList<>(), base);
        GainsDus gains = new GainsDus(ecrivain, banque, () -> 1000L, journal::add);
        gains.charger(List.of(new Lectures.GainDuLu(5L, J, 300, "partie", null, 900L)));

        List<Boolean> reponses = new ArrayList<>();
        gains.solder(5L, reponses::add);
        gains.solder(5L, reponses::add);
        assertEquals(List.of(false, false), reponses, "ni payé, ni coincé « en cours » : le deuxième appel est rappelé aussi");
        assertTrue(banque.depots.isEmpty());
        assertTrue(base.isEmpty());
        assertEquals(300, gains.totalDu(J));
        assertTrue(journal.stream().anyMatch(l -> l.contains("5") && l.contains("l'écriture est arrêtée") && l.contains("reste en base")),
                journal.toString());

        gains.creer(J, 700, "partie", 9L);
        assertTrue(journal.stream().anyMatch(l -> l.contains("pas inscrit en base") && l.contains(J.toString())), journal.toString());
    }

    @Test void ecritureQuiEchoueSurLaSuppressionNeLaisseRienEnCours() {
        Ecrivain refuse = Ecrivain.synchronePourTests(lot -> {
            if (lot.get(0) instanceof Operation.GainDuSolde) {
                throw new IllegalStateException(new SQLException("base absente"));
            }
        });
        Banque banque = new Banque(new ArrayList<>(), new ArrayList<>());
        GainsDus gains = new GainsDus(refuse, banque, () -> 1000L, m -> { });
        GainsDus.GainDu du = gains.creer(J, 50, "partie", null);
        assertThrows(IllegalStateException.class, () -> gains.solder(du.id(), ok -> { }));
        assertTrue(banque.depots.isEmpty());
        assertEquals(50, gains.totalDu(J));
        // le gain n'est pas resté coincé « en cours » : une nouvelle tentative repart (et échoue encore, l'écriture reste refusée)
        assertThrows(IllegalStateException.class, () -> gains.connexion(J));
    }
}
