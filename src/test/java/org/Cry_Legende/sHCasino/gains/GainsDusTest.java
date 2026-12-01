package org.Cry_Legende.sHCasino.gains;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Lectures;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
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

    static class Banque implements GainsDus.Versement {
        final List<Long> depots = new ArrayList<>();
        final List<String> evenements;
        final List<Operation> base;
        /**
         * Pour chaque dépôt : les numéros des gains dont la ligne était déjà supprimée en base au moment où l'argent est parti
         * (leur dernière écriture est un {@link Operation.GainDuSolde}). Un test compare au numéro exact du gain payé.
         */
        final List<Set<Long>> supprimeesAuDepot = new ArrayList<>();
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
            supprimeesAuDepot.add(supprimees(base));
            evenements.add("dépôt " + montant);
            depots.add(montant);
            return true;
        }

        public boolean enLigne(UUID joueur) {
            return enLigne;
        }

        /** Les gains dont la ligne est supprimée en base : ceux dont la dernière écriture est la suppression. */
        static Set<Long> supprimees(List<Operation> base) {
            Map<Long, Boolean> supprimee = new LinkedHashMap<>();
            for (Operation op : base) {
                if (op instanceof Operation.GainDuSolde solde) {
                    supprimee.put(solde.id(), true);
                } else if (op instanceof Operation.GainDuCree cree) {
                    supprimee.put(cree.id(), false);
                }
            }
            Set<Long> ids = new TreeSet<>();
            supprimee.forEach((id, oui) -> {
                if (oui) {
                    ids.add(id);
                }
            });
            return ids;
        }
    }

    /** Tout ce qu'il faut pour un test : une base qui garde ses écritures, une banque, un journal des événements dans l'ordre. */
    static final class Banc {
        final List<Operation> base = new ArrayList<>();
        /** Chaque groupe écrit, tel quel : un groupe est une transaction. */
        final List<List<Operation>> lots = new ArrayList<>();
        final List<String> evenements = new ArrayList<>();
        final List<String> journal = new ArrayList<>();
        final Banque banque = new Banque(evenements, base);
        final GainsDus gains;

        Banc() {
            Ecrivain direct = Ecrivain.synchronePourTests(lot -> {
                lots.add(List.copyOf(lot));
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

    @Test void creerAvecSesLignesPartDansUnSeulGroupe() {
        List<List<Operation>> lots = new ArrayList<>();
        Banque banque = new Banque(new ArrayList<>(), new ArrayList<>());
        GainsDus g = new GainsDus(Ecrivain.synchronePourTests(lots::add), banque, () -> 1000L, m -> { });
        UUID ile = new UUID(1, 1);
        Operation partie = new Operation.PartieJouee(42L, 7L, ile, J, "machine-a-sous", 500_000, 10_000, 750_000, "deux:or or or fer", 1000L);
        Operation solde = new Operation.SoldeCaisse(ile, 99_000_000, 1000L);
        GainsDus.GainDu du = g.creer(J, 750_000, "partie", 42L, List.of(partie, solde));
        assertEquals(List.of(List.of(new Operation.GainDuCree(du.id(), J, 750_000, "partie", 42L, 1000L), partie, solde)), lots);
        assertEquals(750_000, g.totalDu(J));
        g.solder(du.id(), ok -> { });
        assertEquals(List.of(750_000L), banque.depots);
    }

    /** Sans lignes à joindre, le gain part seul, dans un groupe à lui. */
    @Test void creerSansLigneJointeEcritLeGainSeul() {
        List<List<Operation>> lots = new ArrayList<>();
        GainsDus g = new GainsDus(Ecrivain.synchronePourTests(lots::add), new Banque(new ArrayList<>(), new ArrayList<>()),
                () -> 1000L, m -> { });
        GainsDus.GainDu du = g.creer(J, 300, "remboursement", null);
        assertEquals(List.of(List.of(new Operation.GainDuCree(du.id(), J, 300, "remboursement", null, 1000L))), lots);
    }

    /** Une ligne jointe absente est refusée avant que le gain existe : jamais un gain en mémoire sans sa ligne en base. */
    @Test void uneLigneJointeAbsenteRefuseLeGainAvantDeLeCreer() {
        List<List<Operation>> lots = new ArrayList<>();
        GainsDus g = new GainsDus(Ecrivain.synchronePourTests(lots::add), new Banque(new ArrayList<>(), new ArrayList<>()),
                () -> 1000L, m -> { });
        List<Operation> troue = new ArrayList<>();
        troue.add(null);
        assertThrows(NullPointerException.class, () -> g.creer(J, 300, "partie", 1L, troue));
        assertEquals(0, g.enAttente());
        assertTrue(lots.isEmpty());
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
        assertEquals(List.of(Set.of(du.id())), b.banque.supprimeesAuDepot,
                "au moment du dépôt, la suppression de CE gain était déjà en base");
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

    @Test void leVersementReussiVaALaSortieDuJournalDuCasinoEtPlusALaConsole() {
        Banc b = new Banc();
        List<GainsDus.GainDu> versements = new ArrayList<>();
        b.gains.versements(versements::add);
        GainsDus.GainDu du = b.gains.creer(J, 750_000, "partie", 42L);
        b.gains.solder(du.id(), ok -> { });
        assertEquals(List.of(du), versements);
        assertTrue(b.journal.isEmpty(), "la ligne de versement ne part plus avec les anomalies : " + b.journal);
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
        assertEquals(List.of(Set.of(5L)), banque.supprimeesAuDepot, "la ligne du gain 5, et elle seule, était supprimée");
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

    // --- chargement une seule fois (I2) -----------------------------------------------------------------------------

    /**
     * I2 (b) : une lecture faite avant qu'un gain soit payé contient encore sa ligne. La recharger le remettrait « dû » et
     * il serait payé deux fois : un deuxième chargement est refusé.
     */
    @Test void lesGainsDusSeChargentUneSeuleFois() {
        Banc b = new Banc();
        List<Lectures.GainDuLu> lus = List.of(new Lectures.GainDuLu(5L, J, 300, "partie", 41L, 900L));
        b.gains.charger(lus);
        b.gains.connexion(J);
        assertEquals(List.of(300L), b.banque.depots);
        IllegalStateException refus = assertThrows(IllegalStateException.class, () -> b.gains.charger(lus));
        assertTrue(refus.getMessage().contains("une seule fois"), refus.getMessage());
        assertEquals(0, b.gains.enAttente(), "le gain payé n'est pas revenu");
        b.gains.connexion(J);
        assertEquals(List.of(300L), b.banque.depots, "payé une seule fois");
        assertThrows(IllegalStateException.class, () -> b.gains.charger(List.of()), "même une lecture vide est refusée");
    }

    @Test void unRegistreQuiADejaUnGainNeSeChargePas() {
        Banc b = new Banc();
        b.gains.creer(J, 100, "partie", null);
        assertThrows(IllegalStateException.class,
                () -> b.gains.charger(List.of(new Lectures.GainDuLu(5L, AUTRE, 300, "partie", null, 900L))));
        assertEquals(0, b.gains.totalDu(AUTRE), "rien de la lecture n'est mis en place");
        assertEquals(100, b.gains.totalDu(J));
    }

    /** I3 : un numéro déjà pris par un gain connu n'est jamais redonné, la ligne de l'autre joueur n'est pas écrasée. */
    @Test void unNumeroDejaPrisNEcrasePasLeGainDUnAutreJoueur() {
        List<Operation> base = new ArrayList<>();
        List<String> journal = new ArrayList<>();
        java.util.Iterator<Long> numeros = List.of(5L, 5L, 6L).iterator();
        GainsDus gains = new GainsDus(Ecrivain.synchronePourTests(base::addAll), new Banque(new ArrayList<>(), base),
                () -> 1000L, journal::add, numeros::next);
        gains.charger(List.of(new Lectures.GainDuLu(5L, AUTRE, 300, "partie", 41L, 900L)));
        GainsDus.GainDu nouveau = gains.creer(J, 100, "partie", 9L);
        assertEquals(6L, nouveau.id(), "le 5 est pris : le numéro suivant est donné");
        assertEquals(300, gains.totalDu(AUTRE), "le gain de l'autre joueur est intact");
        assertEquals(100, gains.totalDu(J));
        assertEquals(List.of(new Operation.GainDuCree(6L, J, 100, "partie", 9L, 1000L)), base, "rien n'est écrit sur la ligne 5");
        assertTrue(journal.stream().anyMatch(l -> l.contains("5") && l.contains("déjà pris")), journal.toString());
    }

    // --- erreurs graves pendant le versement (#22) ------------------------------------------------------------------

    /** Une banque dont le dépôt lève l'erreur donnée, une seule fois. */
    static Banque banqueQuiLeve(List<Operation> base, Error erreur) {
        return new Banque(new ArrayList<>(), base) {
            boolean levee;

            @Override
            public boolean deposer(UUID joueur, long montant) {
                if (!levee) {
                    levee = true;
                    throw erreur;
                }
                return super.deposer(joueur, montant);
            }
        };
    }

    /**
     * #22 : un fournisseur d'économie cassé lève une LinkageError pendant le dépôt. La ligne du gain est déjà supprimée en
     * base : le gain ne reste pas coincé « en cours », sa ligne est réécrite et le journal donne son numéro.
     */
    @Test void uneLinkageErrorDuFournisseurLaisseLeGainDuEtJournalisee() {
        List<Operation> base = new ArrayList<>();
        List<String> journal = new ArrayList<>();
        Banque banque = banqueQuiLeve(base, new NoClassDefFoundError("net/milkbowl/vault/economy/Economy"));
        GainsDus gains = new GainsDus(Ecrivain.synchronePourTests(base::addAll), banque, () -> 1000L, journal::add);
        gains.charger(List.of(new Lectures.GainDuLu(5L, J, 25_000, "partie", 41L, 900L)));
        AtomicReference<Boolean> resultat = new AtomicReference<>();
        gains.solder(5L, resultat::set);
        assertEquals(Boolean.FALSE, resultat.get(), "le rappel dit que rien n'a été versé");
        assertEquals(List.of(new Operation.GainDuSolde(5L), new Operation.GainDuCree(5L, J, 25_000, "partie", 41L, 900L)), base,
                "supprimée puis réécrite telle quelle");
        assertEquals(25_000, gains.totalDu(J));
        assertTrue(journal.stream().anyMatch(l -> l.contains("gain dû 5 ") && l.contains("NoClassDefFoundError")
                && l.contains("reste dû")), journal.toString());
        gains.connexion(J);
        assertEquals(List.of(25_000L), banque.depots, "pas coincé « en cours » : la connexion suivante le paie");
    }

    /** #22 : une VirtualMachineError est traitée comme un refus (gain remis dû, journalisé), puis repart. */
    @Test void uneVirtualMachineErrorRemetLeGainDuPuisRepart() {
        List<Operation> base = new ArrayList<>();
        List<String> journal = new ArrayList<>();
        GainsDus gains = new GainsDus(Ecrivain.synchronePourTests(base::addAll),
                banqueQuiLeve(base, new OutOfMemoryError("essai")), () -> 1000L, journal::add);
        gains.charger(List.of(new Lectures.GainDuLu(5L, J, 300, "partie", null, 900L)));
        List<Boolean> rappels = new ArrayList<>();
        assertThrows(OutOfMemoryError.class, () -> gains.solder(5L, rappels::add));
        assertEquals(List.of(false), rappels, "le rappel a tourné avant que l'erreur reparte");
        assertInstanceOf(Operation.GainDuCree.class, base.get(base.size() - 1), "la ligne est réécrite");
        assertEquals(300, gains.totalDu(J));
        assertTrue(journal.stream().anyMatch(l -> l.contains("gain dû 5 ") && l.contains("OutOfMemoryError")), journal.toString());
    }

    /**
     * #22 avec le vrai écrivain, à l'arrêt (rappels lancés par vider) : le premier versement lève une Error, le gain est
     * remis dû et sa ligne réécrite avant la fin de vider, et le versement suivant est fait quand même.
     */
    @Test void uneErrorPendantLArretNEmpechePasLesAutresVersements() {
        List<Operation> base = new CopyOnWriteArrayList<>();
        List<String> journal = new CopyOnWriteArrayList<>();
        Ecrivain ecrivain = new Ecrivain(lot -> base.addAll(lot), r -> {
            throw new IllegalStateException("le planificateur refuse tout pendant l'arrêt");
        }, m -> { });
        Banque banque = banqueQuiLeve(base, new NoClassDefFoundError("Economy"));
        GainsDus gains = new GainsDus(ecrivain, banque, () -> 1000L, journal::add);
        ecrivain.demarrer();
        gains.charger(List.of(new Lectures.GainDuLu(5L, J, 300, "partie", null, 900L),
                new Lectures.GainDuLu(6L, J, 200, "partie", null, 950L)));
        gains.connexion(J);
        ecrivain.vider(Duration.ofSeconds(10));
        assertEquals(List.of(200L), banque.depots, "le gain 6 est versé malgré l'erreur du 5");
        assertTrue(base.contains(new Operation.GainDuCree(5L, J, 300, "partie", null, 900L)), "le 5 est réécrit avant la fin de vider");
        assertEquals(300, gains.totalDu(J));
        assertTrue(journal.stream().anyMatch(l -> l.contains("gain dû 5 ") && l.contains("NoClassDefFoundError")), journal.toString());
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

    // --- versement hors du fil du serveur (phase 1, tâche 6 #2) ----------------------------------------------------

    /**
     * La vérification du fil, dans le versement, est DANS son try : un rappel lancé par erreur hors du fil du serveur ne
     * verse rien et ne laisse pas le gain coincé « en cours » (sa ligne est déjà supprimée en base). Le gain redevient dû,
     * sa ligne est réécrite telle quelle, le rappel dit faux et le journal donne la raison.
     */
    @Test void unVersementHorsDuFilDuServeurRemetLeGainDu() throws Exception {
        Field retenu = FilPrincipal.class.getDeclaredField("fil");
        retenu.setAccessible(true);
        List<Operation> base = new CopyOnWriteArrayList<>();
        List<String> journal = new CopyOnWriteArrayList<>();
        // le rappel tourne sur le fil d'écriture lui-même au lieu d'être confié au fil du serveur
        Ecrivain ecrivain = new Ecrivain(base::addAll, Runnable::run, m -> { });
        Banque banque = new Banque(new ArrayList<>(), base);
        GainsDus gains = new GainsDus(ecrivain, banque, () -> 1000L, journal::add);
        gains.charger(List.of(new Lectures.GainDuLu(5L, J, 300, "partie", 41L, 900L)));
        CompletableFuture<Boolean> rappel = new CompletableFuture<>();
        retenu.set(null, Thread.currentThread());
        try {
            ecrivain.demarrer();
            gains.solder(5L, rappel::complete);
            assertEquals(Boolean.FALSE, rappel.get(5, TimeUnit.SECONDS), "rien n'est versé hors du fil du serveur");
        } finally {
            retenu.set(null, null);
            ecrivain.vider(Duration.ofSeconds(5));
        }
        assertTrue(banque.depots.isEmpty());
        assertEquals(List.of(new Operation.GainDuSolde(5L), new Operation.GainDuCree(5L, J, 300, "partie", 41L, 900L)),
                List.copyOf(base), "supprimée puis réécrite telle quelle");
        assertEquals(300, gains.totalDu(J));
        assertTrue(journal.stream().anyMatch(l -> l.contains("gain dû 5 ") && l.contains("hors du fil du serveur")
                && l.contains("reste dû")), journal.toString());
        List<Boolean> encore = new ArrayList<>();
        gains.solder(5L, encore::add);
        assertEquals(List.of(false), encore, "pas coincé « en cours » : un nouvel essai repart et est rappelé (ici l'écriture "
                + "est arrêtée, il reste dû)");
    }

    /**
     * Le gain d'une partie payé à la fin de son animation n'écrit pas de ligne de console (il est dans l'historique des
     * parties) ; payé à la connexion, il en écrit une ; un versement refusé en écrit toujours une.
     */
    @Test void unGainPayeALaFinNEcritPasDeLigneMaisALaConnexionOui() {
        Banc b = new Banc();
        GainsDus.GainDu fin = b.gains.creer(J, 750_000, "partie", 42L);
        b.gains.solder(fin.id(), false, ok -> { });
        assertEquals(List.of(750_000L), b.banque.depots);
        assertTrue(b.journal.stream().noneMatch(l -> l.contains("versé")), b.journal.toString());
        GainsDus.GainDu connexion = b.gains.creer(J, 500_000, "partie", 43L);
        b.gains.connexion(J);
        assertEquals(List.of(750_000L, 500_000L), b.banque.depots);
        assertEquals(1, b.journal.stream().filter(l -> l.contains("gain dû " + connexion.id() + " versé")).count(), b.journal.toString());
        b.banque.refuse = true;
        GainsDus.GainDu refuse = b.gains.creer(J, 100, "partie", 44L);
        b.gains.solder(refuse.id(), false, ok -> { });
        assertEquals(1, b.journal.stream().filter(l -> l.contains("gain dû " + refuse.id() + " non versé")).count(), b.journal.toString());
    }

    // --- jetons de roulette tenus (phase 4, tâche 1) ----------------------------------------------------------------

    /**
     * Un jeton posé sur une table dont la manche est ouverte est une ligne de gain dû ordinaire en base, mais tant qu'il est
     * tenu ni la connexion de son joueur ni {@code solder} ne le paient : il est encore sur la table.
     */
    @Test void unGainTenuNeSePaieNiALaConnexionNiParSolder() {
        Banc b = new Banc();
        GainsDus.GainDu tenu = b.gains.tenir(J, 500_000, "jeton");
        assertEquals(new GainsDus.GainDu(tenu.id(), J, 500_000, "jeton", null, 1000L), tenu);
        List<Boolean> rappels = new ArrayList<>();
        b.gains.connexion(J);
        b.gains.solder(tenu.id(), rappels::add);
        b.gains.solder(tenu.id(), false, rappels::add);
        assertTrue(b.banque.depots.isEmpty(), "rien n'est versé tant que le jeton est sur la table");
        assertTrue(rappels.isEmpty(), "solder ne lance rien sur un gain tenu, donc ne rappelle pas");
        assertEquals(List.of(List.of(new Operation.GainDuCree(tenu.id(), J, 500_000, "jeton", null, 1000L))), b.lots,
                "une seule ligne, seule dans son groupe, et aucune suppression");
        assertEquals(500_000, b.gains.totalDu(J), "un jeton tenu compte dans ce que le joueur attend");
        assertEquals(1, b.gains.enAttente());
    }

    @Test void rendreVerseUnGainTenuUneSeuleFois() {
        Banc b = new Banc();
        GainsDus.GainDu tenu = b.gains.tenir(J, 500_000, "jeton");
        List<Boolean> rappels = new ArrayList<>();
        b.gains.rendre(tenu.id(), rappels::add);
        assertEquals(List.of(true), rappels);
        assertEquals(List.of(500_000L), b.banque.depots);
        assertEquals(List.of(new Operation.GainDuSolde(tenu.id())), b.lots.get(1));
        assertEquals(List.of("écrit GainDuCree", "écrit GainDuSolde", "dépôt 500000"), b.evenements,
                "la ligne est supprimée en base avant que l'argent parte");
        assertEquals(List.of(Set.of(tenu.id())), b.banque.supprimeesAuDepot);

        b.gains.rendre(tenu.id(), rappels::add);
        b.gains.connexion(J);
        assertEquals(List.of(true), rappels, "un numéro qui n'est plus tenu ne fait rien et n'est pas rappelé");
        assertEquals(List.of(500_000L), b.banque.depots, "rendu une seule fois");
        assertEquals(2, b.lots.size());
        assertEquals(0, b.gains.enAttente());
    }

    @Test void rendreHorsLigneLeLaissePourLaConnexion() {
        Banc b = new Banc();
        GainsDus.GainDu tenu = b.gains.tenir(J, 500_000, "jeton");
        b.banque.enLigne = false;
        List<Boolean> rappels = new ArrayList<>();
        b.gains.rendre(tenu.id(), rappels::add);
        assertEquals(List.of(false), rappels, "le rappel dit que rien n'a été versé");
        assertEquals(1, b.lots.size(), "ni suppression en base ni argent tant que le joueur est absent");
        assertTrue(b.banque.depots.isEmpty());
        b.gains.rendre(tenu.id(), rappels::add);
        assertEquals(List.of(false), rappels, "il n'est plus tenu : un deuxième rendre ne fait rien");

        b.banque.enLigne = true;
        b.gains.connexion(J);
        b.gains.connexion(J);
        assertEquals(List.of(500_000L), b.banque.depots, "payé une fois, à la connexion");
        assertEquals(List.of(new Operation.GainDuSolde(tenu.id())), b.lots.get(1));
        assertEquals(0, b.gains.enAttente());
    }

    @Test void reglerFaitDisparaitreLesTenusEtEcritUnSeulGroupe() {
        Banc b = new Banc();
        GainsDus.GainDu t1 = b.gains.tenir(J, 500_000, "jeton");
        GainsDus.GainDu t2 = b.gains.tenir(AUTRE, 1_000_000, "jeton");
        UUID ile = new UUID(1, 1);
        Operation partie = new Operation.PartieJouee(77L, 7L, ile, J, "roulette", 500_000, 0, 2_000_000, "17", 1000L);
        Operation solde = new Operation.SoldeCaisse(ile, 99_000_000, 1000L);
        int avant = b.lots.size();

        List<GainsDus.GainDu> nouveaux = b.gains.regler(List.of(t1.id(), t2.id()),
                List.of(new GainsDus.Nouveau(J, 2_000_000, "partie", 77L)), List.of(partie, solde));

        assertEquals(1, nouveaux.size());
        GainsDus.GainDu n = nouveaux.get(0);
        assertEquals(new GainsDus.GainDu(n.id(), J, 2_000_000, "partie", 77L, 1000L), n);
        assertEquals(avant + 1, b.lots.size(), "un seul groupe, donc une seule transaction");
        assertEquals(List.of(new Operation.GainDuSolde(t1.id()), new Operation.GainDuSolde(t2.id()),
                new Operation.GainDuCree(n.id(), J, 2_000_000, "partie", 77L, 1000L), partie, solde), b.lots.get(avant));
        assertEquals(2_000_000, b.gains.totalDu(J), "le jeton de J a disparu, son gain l'attend");
        assertEquals(0, b.gains.totalDu(AUTRE));

        b.gains.connexion(J);
        b.gains.connexion(AUTRE);
        assertEquals(List.of(2_000_000L), b.banque.depots, "seul le gain est payé, jamais les jetons réglés");
        List<Boolean> rappels = new ArrayList<>();
        b.gains.rendre(t1.id(), rappels::add);
        b.gains.rendre(t2.id(), rappels::add);
        assertTrue(rappels.isEmpty(), "un jeton réglé ne se rend plus");
        assertEquals(1, b.banque.depots.size());
        assertEquals(0, b.gains.enAttente());
    }

    @Test void reglerRefuseUnNumeroQuiNEstPasTenuSansRienChanger() {
        Banc b = new Banc();
        GainsDus.GainDu tenu = b.gains.tenir(J, 500_000, "jeton");
        GainsDus.GainDu du = b.gains.creer(AUTRE, 300, "partie", 1L);
        List<GainsDus.Nouveau> gain = List.of(new GainsDus.Nouveau(J, 2_000_000, "partie", 77L));
        int avant = b.lots.size();

        // le numéro tenu passe en premier : il ne doit pas disparaître avant que le suivant soit refusé
        assertThrows(IllegalStateException.class, () -> b.gains.regler(List.of(tenu.id(), du.id()), gain, List.of()));
        assertThrows(IllegalStateException.class, () -> b.gains.regler(List.of(tenu.id(), 999_999L), gain, List.of()));
        assertThrows(IllegalArgumentException.class, () -> b.gains.regler(List.of(tenu.id()),
                List.of(new GainsDus.Nouveau(J, 0, "partie", 77L)), List.of()), "un gain nul est refusé, lui aussi avant tout changement");

        assertEquals(avant, b.lots.size(), "rien n'est écrit");
        assertEquals(2, b.gains.enAttente(), "aucun nouveau gain, aucun jeton parti");
        b.gains.connexion(J);
        assertTrue(b.banque.depots.isEmpty(), "le jeton est toujours tenu");
        List<Boolean> rappels = new ArrayList<>();
        b.gains.rendre(tenu.id(), rappels::add);
        assertEquals(List.of(true), rappels);
        assertEquals(List.of(500_000L), b.banque.depots, "le vrai jeton se rend toujours");
        b.gains.connexion(AUTRE);
        assertEquals(List.of(500_000L, 300L), b.banque.depots, "le gain dû de l'autre joueur est intact");
    }

    @Test void unGainTenuSeRelitCommeUnGainDuApresUnArretBrutal() {
        Banc avantArret = new Banc();
        GainsDus.GainDu tenu = avantArret.gains.tenir(J, 500_000, "jeton");
        Operation.GainDuCree ecrite = assertInstanceOf(Operation.GainDuCree.class, avantArret.lots.get(0).get(0));
        Lectures.GainDuLu lue = new Lectures.GainDuLu(ecrite.id(), ecrite.joueur(), ecrite.montant(), ecrite.raison(),
                ecrite.partie(), ecrite.date());

        Banc apres = new Banc();
        apres.gains.charger(List.of(lue));
        apres.gains.connexion(J);
        apres.gains.connexion(J);
        assertEquals(List.of(500_000L), apres.banque.depots, "le jeton revient une fois, à la connexion suivante");
        assertEquals(List.of(List.of(new Operation.GainDuSolde(tenu.id()))), apres.lots);
        assertEquals(0, apres.gains.enAttente());
    }

    /** Les nouveaux gains d'un règlement ne prennent jamais un numéro connu, ni celui d'un jeton réglé, ni l'un l'autre. */
    @Test void reglerNeDonneJamaisUnNumeroDejaConnu() {
        List<List<Operation>> lots = new ArrayList<>();
        List<String> journal = new ArrayList<>();
        java.util.Iterator<Long> numeros = List.of(5L, 6L, 5L, 6L, 7L, 7L, 8L).iterator();
        GainsDus gains = new GainsDus(Ecrivain.synchronePourTests(lots::add), new Banque(new ArrayList<>(), new ArrayList<>()),
                () -> 1000L, journal::add, numeros::next);
        gains.tenir(J, 500_000, "jeton");
        gains.tenir(AUTRE, 500_000, "jeton");
        List<GainsDus.GainDu> nouveaux = gains.regler(List.of(5L, 6L), List.of(new GainsDus.Nouveau(J, 1_000_000, "partie", 1L),
                new GainsDus.Nouveau(AUTRE, 1_500_000, "partie", 2L)), List.of());
        assertEquals(List.of(7L, 8L), nouveaux.stream().map(GainsDus.GainDu::id).toList());
        assertEquals(List.of(new Operation.GainDuSolde(5L), new Operation.GainDuSolde(6L),
                new Operation.GainDuCree(7L, J, 1_000_000, "partie", 1L, 1000L),
                new Operation.GainDuCree(8L, AUTRE, 1_500_000, "partie", 2L, 1000L)), lots.get(2));
        assertEquals(1_000_000, gains.totalDu(J));
        assertEquals(1_500_000, gains.totalDu(AUTRE));
        assertTrue(journal.stream().filter(l -> l.contains("déjà pris")).count() >= 3, journal.toString());
    }

    /**
     * L'écriture est arrêtée (fin de l'arrêt) : le règlement n'est pas en base. Les jetons ne se paient plus en mémoire, leurs
     * lignes restent en base et reviennent au redémarrage ; les gains n'existent qu'en mémoire. Le journal dit les deux.
     */
    @Test void reglerAvecLEcritureArreteeLeJournalLeDit() {
        List<Operation> base = new CopyOnWriteArrayList<>();
        List<String> journal = new CopyOnWriteArrayList<>();
        Ecrivain ecrivain = new Ecrivain(base::addAll, r -> { }, m -> { });
        ecrivain.vider(Duration.ofSeconds(1));
        Banque banque = new Banque(new ArrayList<>(), base);
        GainsDus gains = new GainsDus(ecrivain, banque, () -> 1000L, journal::add);
        GainsDus.GainDu tenu = gains.tenir(J, 500_000, "jeton");
        journal.clear();

        List<GainsDus.GainDu> nouveaux = gains.regler(List.of(tenu.id()),
                List.of(new GainsDus.Nouveau(J, 2_000_000, "partie", 77L)), List.of());

        assertTrue(base.isEmpty());
        assertTrue(journal.stream().anyMatch(l -> l.contains("gain dû " + nouveaux.get(0).id() + " pas inscrit en base")
                && l.contains(J.toString()) && l.contains("20 000")), journal.toString());
        assertTrue(journal.stream().anyMatch(l -> l.contains(String.valueOf(tenu.id())) && l.contains("redémarrage")), journal.toString());
        // la ligne du jeton n'a jamais été écrite ici : le journal ne dit pas qu'elle « reste en base » sans condition
        assertTrue(journal.stream().anyMatch(l -> l.contains(String.valueOf(tenu.id())) && l.contains("si elles ont été écrites")),
                journal.toString());
        List<Boolean> rappels = new ArrayList<>();
        gains.rendre(tenu.id(), rappels::add);
        assertTrue(rappels.isEmpty(), "le jeton réglé ne se rend plus en mémoire");
        gains.connexion(J);
        assertTrue(banque.depots.isEmpty(), "rien ne se paie sans écriture");
    }

    /**
     * Un gain existe tant qu'il n'est pas versé (tenu, dû ou en cours) : une manche de roulette sait ainsi qu'un gagnant revenu
     * pendant la bille a déjà été payé à sa connexion.
     */
    @Test void duDitSiUnGainAttendEncoreSonVersement() {
        Banc b = new Banc();
        GainsDus.GainDu tenu = b.gains.tenir(J, 500_000, "jeton");
        GainsDus.GainDu gain = b.gains.creer(J, 700_000, "partie", 5L);
        assertTrue(b.gains.du(tenu.id()));
        assertTrue(b.gains.du(gain.id()));
        assertFalse(b.gains.du(gain.id() + 12_345), "un numéro inconnu");
        b.banque.enLigne = false;
        b.gains.solder(gain.id(), ok -> { });
        assertTrue(b.gains.du(gain.id()), "le joueur est absent : le gain attend sa connexion");
        b.banque.enLigne = true;
        b.gains.connexion(J);
        assertFalse(b.gains.du(gain.id()), "versé à la connexion");
        assertTrue(b.gains.du(tenu.id()), "un jeton tenu n'est pas payé à la connexion");
        b.gains.rendre(tenu.id(), ok -> { });
        assertFalse(b.gains.du(tenu.id()));
    }
}
