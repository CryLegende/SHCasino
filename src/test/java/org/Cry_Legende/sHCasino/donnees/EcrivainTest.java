package org.Cry_Legende.sHCasino.donnees;

import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class EcrivainTest {

    /** Délai court entre deux essais pour que les tests n'attendent pas 2 s à chaque échec. */
    static final Duration VITE = Duration.ofMillis(20);

    static final class CibleFactice implements Ecrivain.Cible {
        final List<List<Operation>> lots = new CopyOnWriteArrayList<>();
        volatile int echecsRestants;

        public void ecrire(List<Operation> lot) throws SQLException {
            if (echecsRestants > 0) {
                echecsRestants--;
                throw new SQLException("refus");
            }
            lots.add(List.copyOf(lot));
        }

        List<Operation> tout() {
            return lots.stream().flatMap(List::stream).toList();
        }
    }

    /** Écrit comme la base, mais le premier lot reste en route (sans réponse) jusqu'à {@link #liberer()}. */
    static final class CibleBloquante implements Ecrivain.Cible {
        final CountDownLatch enRoute = new CountDownLatch(1);
        private final CountDownLatch liberation = new CountDownLatch(1);
        private final AtomicInteger appels = new AtomicInteger();
        final List<Operation> ecrites = new CopyOnWriteArrayList<>();

        public void ecrire(List<Operation> lot) throws SQLException {
            if (appels.getAndIncrement() == 0) {
                enRoute.countDown();
                try {
                    liberation.await();
                } catch (InterruptedException e) {
                    throw new SQLException("interrompu", e);
                }
            }
            ecrites.addAll(lot);
        }

        void liberer() {
            liberation.countDown();
        }

        /** Libère le lot en route après {@code ms} millisecondes, depuis un autre fil. */
        void libererDans(long ms) {
            Thread t = new Thread(() -> {
                try {
                    Thread.sleep(ms);
                } catch (InterruptedException ignoree) {
                    // rien
                }
                liberer();
            });
            t.setDaemon(true);
            t.start();
        }
    }

    /** Valide puis répond par une erreur : la réponse « validé » s'est perdue en route. */
    static final class CibleReponsePerdue implements Ecrivain.Cible {
        final List<Operation> ecrites = new CopyOnWriteArrayList<>();

        public void ecrire(List<Operation> lot) throws SQLException {
            ecrites.addAll(lot);
            throw new SQLException("réponse perdue");
        }
    }

    static Operation g(long id) {
        return new Operation.GainDuSolde(id);
    }

    static void attendre(BooleanSupplier condition, String quoi) throws InterruptedException {
        long fin = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > fin) {
                fail("trop long : " + quoi);
            }
            Thread.sleep(5);
        }
    }

    static Thread.State awaitEtat(Ecrivain e) throws InterruptedException {
        attendre(() -> e.etatDuFil() == Thread.State.TERMINATED, "le fil d'écriture s'arrête");
        return e.etatDuFil();
    }

    @Test void ordreGardeEtRappelApresEcriture() throws Exception {
        CibleFactice cible = new CibleFactice();
        List<Runnable> serveur = new CopyOnWriteArrayList<>();
        Ecrivain e = new Ecrivain(cible, serveur::add, m -> {});
        e.demarrer();
        AtomicBoolean rappele = new AtomicBoolean();
        assertTrue(e.ajouter(g(1))); e.ajouter(g(2), () -> rappele.set(true)); e.ajouter(g(3));
        e.vider(Duration.ofSeconds(5));
        assertEquals(List.of(g(1), g(2), g(3)), cible.tout());
        serveur.forEach(Runnable::run);
        assertTrue(rappele.get());
    }

    @Test void echecRetenteSansPerdreNiRappelerTrop() throws Exception {
        CibleFactice cible = new CibleFactice(); cible.echecsRestants = 2;
        List<Runnable> serveur = new CopyOnWriteArrayList<>();
        List<String> avertissements = new CopyOnWriteArrayList<>();
        Ecrivain e = new Ecrivain(cible, serveur::add, avertissements::add);
        e.demarrer();
        AtomicInteger rappels = new AtomicInteger();
        e.ajouter(g(7), rappels::incrementAndGet);
        e.vider(Duration.ofSeconds(10));
        assertEquals(List.of(g(7)), cible.tout());
        serveur.forEach(Runnable::run);
        assertEquals(1, rappels.get());
        assertEquals(1, avertissements.size(), "un seul avertissement par série d'échecs");
    }

    @Test void leFilDortSansScrutationQuandLaFileEstVide() throws Exception {
        CibleFactice cible = new CibleFactice();
        Ecrivain e = new Ecrivain(cible, r -> {}, m -> {});
        e.demarrer();
        attendre(() -> e.etatDuFil() == Thread.State.WAITING, "le fil dort sans délai");
        e.ajouter(g(1));
        attendre(() -> cible.tout().size() == 1, "le fil se réveille à l'ajout");
        attendre(() -> e.etatDuFil() == Thread.State.WAITING, "le fil se rendort");
        e.vider(Duration.ofSeconds(5));
        attendre(() -> e.etatDuFil() == Thread.State.TERMINATED, "le fil s'arrête après vider");
    }

    @Test void leFilPorteSonNomEtEstDaemon() throws Exception {
        AtomicReference<Thread> vu = new AtomicReference<>();
        Ecrivain e = new Ecrivain(lot -> vu.set(Thread.currentThread()), r -> {}, m -> {});
        e.demarrer();
        e.ajouter(g(1));
        e.vider(Duration.ofSeconds(5));
        assertEquals("SHCasino-ecriture", vu.get().getName());
        assertTrue(vu.get().isDaemon());
    }

    @Test void unLotRefuseResteEnTeteEtLOrdreSeGarde() throws Exception {
        CibleFactice cible = new CibleFactice(); cible.echecsRestants = 3;
        Ecrivain e = new Ecrivain(cible, r -> {}, m -> {}, VITE);
        e.demarrer();
        e.ajouter(g(1)); e.ajouter(g(2));
        attendre(() -> cible.echecsRestants == 0 || cible.tout().size() == 2, "essais en cours");
        assertTrue(e.ajouter(g(3)));
        e.vider(Duration.ofSeconds(5));
        assertEquals(List.of(g(1), g(2), g(3)), cible.tout(), "rien perdu, rien en double, même ordre");
        assertEquals(0, e.enAttente());
    }

    @Test void lesLotsSontBornesEtGardentLOrdre() throws Exception {
        CibleFactice cible = new CibleFactice();
        Ecrivain e = new Ecrivain(cible, r -> {}, m -> {});
        List<Operation> attendu = new ArrayList<>();
        for (long i = 0; i < 1_200; i++) {
            attendu.add(g(i));
            e.ajouter(g(i));
        }
        assertEquals(1_200, e.enAttente());
        e.demarrer();
        e.vider(Duration.ofSeconds(5));
        assertEquals(attendu, cible.tout());
        assertTrue(cible.lots.stream().allMatch(lot -> lot.size() <= 500), "500 opérations au plus par transaction");
        assertEquals(3, cible.lots.size());
    }

    @Test void leRappelNeTourneQuApresLaValidation() throws Exception {
        CibleFactice cible = new CibleFactice(); cible.echecsRestants = 1_000_000;
        List<Runnable> serveur = new CopyOnWriteArrayList<>();
        AtomicInteger rappels = new AtomicInteger();
        Ecrivain e = new Ecrivain(cible, serveur::add, m -> {}, VITE);
        e.demarrer();
        e.ajouter(g(1), rappels::incrementAndGet);
        Thread.sleep(150);
        assertTrue(serveur.isEmpty(), "rien n'est confié au serveur tant que la base refuse");
        assertEquals(0, rappels.get());
        assertEquals(1, e.enAttente());
        cible.echecsRestants = 0;
        attendre(() -> serveur.size() == 1, "le rappel part après la validation");
        assertEquals(List.of(g(1)), cible.tout());
        serveur.forEach(Runnable::run);
        assertEquals(1, rappels.get());
        e.vider(Duration.ofSeconds(5));
        assertEquals(1, rappels.get(), "vider ne relance pas un rappel déjà tourné");
    }

    @Test void lesRappelsPartentVersLeServeurDansLOrdre() throws Exception {
        CibleFactice cible = new CibleFactice();
        List<Runnable> serveur = new CopyOnWriteArrayList<>();
        List<Integer> ordre = new CopyOnWriteArrayList<>();
        Ecrivain e = new Ecrivain(cible, serveur::add, m -> {});
        e.ajouter(g(1), () -> ordre.add(1)); e.ajouter(g(2), () -> ordre.add(2)); e.ajouter(g(3), () -> ordre.add(3));
        e.demarrer();
        attendre(() -> serveur.size() == 3, "trois rappels confiés au serveur");
        serveur.forEach(Runnable::run);
        assertEquals(List.of(1, 2, 3), ordre);
        e.vider(Duration.ofSeconds(5));
    }

    @Test void viderRappelleSurLeFilAppelantQuandLePlanificateurRefuse() throws Exception {
        CibleFactice cible = new CibleFactice();
        AtomicReference<Thread> fil = new AtomicReference<>();
        AtomicBoolean ecritAvant = new AtomicBoolean();
        Ecrivain e = new Ecrivain(cible, r -> { throw new IllegalStateException("plugin désactivé"); }, m -> {});
        e.demarrer();
        e.ajouter(g(42), () -> {
            fil.set(Thread.currentThread());
            ecritAvant.set(cible.tout().contains(g(42)));
        });
        e.vider(Duration.ofSeconds(5));
        assertSame(Thread.currentThread(), fil.get(), "le rappel tourne sur le fil qui appelle vider");
        assertTrue(ecritAvant.get(), "la ligne est supprimée avant le versement");
    }

    @Test void viderLanceLesRappelsDejaConfiesAuPlanificateurMaisPasEncoreTournes() throws Exception {
        CibleFactice cible = new CibleFactice();
        List<Runnable> serveur = new CopyOnWriteArrayList<>();
        AtomicInteger rappels = new AtomicInteger();
        Ecrivain e = new Ecrivain(cible, serveur::add, m -> {});
        e.demarrer();
        e.ajouter(g(1), rappels::incrementAndGet);
        attendre(() -> serveur.size() == 1, "rappel confié au serveur, jamais lancé par lui");
        assertEquals(0, rappels.get());
        e.vider(Duration.ofSeconds(5));
        assertEquals(1, rappels.get(), "le planificateur est coupé à l'arrêt : vider lance le rappel");
        serveur.forEach(Runnable::run);
        assertEquals(1, rappels.get(), "le rappel du planificateur, arrivé trop tard, ne refait rien");
    }

    @Test void unRappelQuiAjouteUneOperationLaVoitEcriteAvantLaFinDeVider() throws Exception {
        CibleFactice cible = new CibleFactice();
        Ecrivain e = new Ecrivain(cible, r -> { throw new IllegalStateException("plugin désactivé"); }, m -> {});
        e.demarrer();
        AtomicInteger rappels = new AtomicInteger();
        e.ajouter(g(1), () -> {
            // un versement refusé remet son gain en dette
            e.ajouter(g(99), rappels::incrementAndGet);
        });
        e.vider(Duration.ofSeconds(5));
        assertEquals(List.of(g(1), g(99)), cible.tout());
        assertEquals(1, rappels.get(), "le rappel de l'opération ajoutée pendant l'arrêt tourne aussi");
        assertEquals(0, e.enAttente());
    }

    @Test void viderAbandonneApresLeDelaiEtJournalCeQuiNAPasEteEcrit() throws Exception {
        CibleFactice cible = new CibleFactice(); cible.echecsRestants = Integer.MAX_VALUE;
        List<String> avertissements = new CopyOnWriteArrayList<>();
        AtomicInteger rappels = new AtomicInteger();
        Ecrivain e = new Ecrivain(cible, r -> {}, avertissements::add, VITE);
        e.demarrer();
        e.ajouter(g(5), rappels::incrementAndGet);
        e.ajouter(new Operation.GainDuCree(6, new java.util.UUID(1, 2), 750_000, "partie", 9L, 1_000L));
        long debut = System.nanoTime();
        e.vider(Duration.ofMillis(300));
        assertTrue(Duration.ofNanos(System.nanoTime() - debut).toSeconds() < 5, "vider rend la main après le délai");
        assertEquals(0, rappels.get(), "un rappel dont l'écriture a échoué ne tourne pas");
        assertTrue(avertissements.stream().anyMatch(m -> m.contains("GainDuSolde[id=5]")), avertissements.toString());
        assertTrue(avertissements.stream().anyMatch(m -> m.contains("GainDuCree[id=6")
                && m.contains("montant=750000")), "l'opération est dans le journal, de quoi la refaire à la main");
        attendre(() -> e.etatDuFil() == Thread.State.TERMINATED, "le fil s'arrête");
    }

    @Test void uneOperationAjouteeApresLArretEstJournalisee() throws Exception {
        List<String> avertissements = new CopyOnWriteArrayList<>();
        CibleFactice cible = new CibleFactice();
        Ecrivain e = new Ecrivain(cible, r -> {}, avertissements::add);
        e.demarrer();
        e.vider(Duration.ofSeconds(5));
        assertFalse(e.ajouter(g(8), () -> fail("pas de rappel pour une opération perdue")), "refusée : l'appelant le sait");
        assertTrue(avertissements.stream().anyMatch(m -> m.contains("GainDuSolde[id=8]")));
        assertTrue(cible.tout().isEmpty());
        assertEquals(0, e.enAttente());
    }

    @Test void viderSansAvoirDemarreEcritQuandMemeLaFile() throws Exception {
        CibleFactice cible = new CibleFactice();
        Ecrivain e = new Ecrivain(cible, r -> {}, m -> {});
        e.vider(Duration.ofSeconds(1));
        assertEquals(Thread.State.NEW, e.etatDuFil(), "rien à écrire : aucun fil lancé");

        Ecrivain e2 = new Ecrivain(cible, r -> {}, m -> {});
        e2.ajouter(g(1)); e2.ajouter(g(2));
        e2.vider(Duration.ofSeconds(5));
        assertEquals(List.of(g(1), g(2)), cible.tout());
    }

    @Test void viderDeuxFoisNeCasseRien() throws Exception {
        CibleFactice cible = new CibleFactice();
        Ecrivain e = new Ecrivain(cible, r -> {}, m -> {});
        e.demarrer();
        e.ajouter(g(1));
        e.vider(Duration.ofSeconds(5));
        e.vider(Duration.ofSeconds(5));
        assertEquals(List.of(g(1)), cible.tout());
    }

    @Test void unRappelEnErreurEstJournaliseEtLesAutresTournent() throws Exception {
        CibleFactice cible = new CibleFactice();
        List<String> avertissements = new CopyOnWriteArrayList<>();
        AtomicInteger rappels = new AtomicInteger();
        Ecrivain e = new Ecrivain(cible, r -> { throw new IllegalStateException("plugin désactivé"); }, avertissements::add);
        e.demarrer();
        e.ajouter(g(1), () -> { throw new IllegalArgumentException("raté"); });
        e.ajouter(g(2), rappels::incrementAndGet);
        e.vider(Duration.ofSeconds(5));
        assertEquals(1, rappels.get());
        assertTrue(avertissements.stream().anyMatch(m -> m.contains("raté")), avertissements.toString());
    }

    @Test void leProblemeNEstSignaleQuUneFoisParSerieMaisRepartApresUneReussite() throws Exception {
        CibleFactice cible = new CibleFactice(); cible.echecsRestants = 3;
        List<String> avertissements = new CopyOnWriteArrayList<>();
        Ecrivain e = new Ecrivain(cible, r -> {}, avertissements::add, VITE);
        e.demarrer();
        e.ajouter(g(1));
        attendre(() -> cible.tout().size() == 1, "première série réussie");
        assertEquals(1, avertissements.size(), "trois échecs de suite, un seul message");
        cible.echecsRestants = 2;
        e.ajouter(g(2));
        attendre(() -> cible.tout().size() == 2, "seconde série réussie");
        assertEquals(2, avertissements.size(), "une nouvelle série se signale de nouveau");
        e.vider(Duration.ofSeconds(5));
    }

    @Test void lAvertissementNommeLOperationEnCause() throws Exception {
        CibleFactice cible = new CibleFactice(); cible.echecsRestants = 1;
        List<String> avertissements = new CopyOnWriteArrayList<>();
        Ecrivain e = new Ecrivain(cible, r -> {}, avertissements::add, VITE);
        e.demarrer();
        e.ajouter(g(1234));
        e.vider(Duration.ofSeconds(5));
        assertEquals(1, avertissements.size());
        assertTrue(avertissements.get(0).contains("GainDuSolde[id=1234]"), avertissements.get(0));
        assertTrue(avertissements.get(0).contains("refus"), avertissements.get(0));
    }

    @Test void unLotEnRouteALEcheanceEstAttenduEtSesRappelsTournentSurLeFilAppelant() throws Exception {
        CibleBloquante cible = new CibleBloquante();
        List<Runnable> serveur = new CopyOnWriteArrayList<>();
        List<String> avertissements = new CopyOnWriteArrayList<>();
        Ecrivain e = new Ecrivain(cible, serveur::add, avertissements::add, VITE, Duration.ofSeconds(10));
        e.demarrer();
        AtomicReference<Thread> fil = new AtomicReference<>();
        AtomicBoolean ecritAvant = new AtomicBoolean();
        AtomicInteger rappels = new AtomicInteger();
        e.ajouter(g(11), () -> {
            fil.set(Thread.currentThread());
            ecritAvant.set(cible.ecrites.contains(g(11)));
            rappels.incrementAndGet();
        });
        assertTrue(cible.enRoute.await(5, java.util.concurrent.TimeUnit.SECONDS));
        e.ajouter(g(12));
        e.ajouter(g(13));
        cible.libererDans(300);
        long debut = System.nanoTime();
        e.vider(Duration.ofMillis(100));
        assertTrue(Duration.ofNanos(System.nanoTime() - debut).toMillis() >= 250, "vider a attendu le lot en route");
        assertEquals(1, rappels.get(), "le gain du lot validé après le délai est bien versé");
        assertSame(Thread.currentThread(), fil.get(), "sur le fil qui appelle vider");
        assertTrue(ecritAvant.get(), "après l'écriture");
        assertEquals(List.of(g(11)), cible.ecrites, "aucun nouveau lot ne part une fois le délai écoulé");
        assertTrue(avertissements.stream().noneMatch(m -> m.contains("id=11]")), "rien de faux sur le lot validé : " + avertissements);
        assertTrue(avertissements.stream().anyMatch(m -> m.contains("non écrite") && m.contains("GainDuSolde[id=12]")), avertissements.toString());
        assertTrue(avertissements.stream().anyMatch(m -> m.contains("non écrite") && m.contains("GainDuSolde[id=13]")), avertissements.toString());
        assertTrue(avertissements.stream().noneMatch(m -> m.contains("peut-être")), avertissements.toString());
        serveur.forEach(Runnable::run);
        assertEquals(1, rappels.get());
        assertEquals(Thread.State.TERMINATED, awaitEtat(e));
    }

    @Test void unLotSansReponseApresLaGraceEstJournalisePeutEtreEcritePuisSesRappelsSontJournalises() throws Exception {
        CibleBloquante cible = new CibleBloquante();
        List<Runnable> serveur = new CopyOnWriteArrayList<>();
        List<String> avertissements = new CopyOnWriteArrayList<>();
        Ecrivain e = new Ecrivain(cible, serveur::add, avertissements::add, VITE, Duration.ofMillis(100));
        AtomicInteger rappels = new AtomicInteger();
        // les deux premières opérations sont dans la file avant le départ : elles partent ensemble, dans le même lot
        e.ajouter(g(21), rappels::incrementAndGet);
        e.ajouter(new Operation.GainDuCree(22, new java.util.UUID(1, 2), 1_000, "partie", null, 5L), rappels::incrementAndGet);
        e.demarrer();
        assertTrue(cible.enRoute.await(5, java.util.concurrent.TimeUnit.SECONDS));
        e.ajouter(g(23));
        long debut = System.nanoTime();
        e.vider(Duration.ofMillis(50));
        assertTrue(Duration.ofNanos(System.nanoTime() - debut).toSeconds() < 5, "vider rend la main après la grâce");
        assertEquals(0, rappels.get(), "sans réponse sûre, aucun rappel");
        assertTrue(avertissements.stream().anyMatch(m -> m.contains("peut-être écrite") && m.contains("rappel non lancé")
                && m.contains("GainDuSolde[id=21]")), avertissements.toString());
        assertTrue(avertissements.stream().anyMatch(m -> m.contains("peut-être écrite") && m.contains("GainDuCree[id=22")),
                avertissements.toString());
        assertTrue(avertissements.stream().anyMatch(m -> m.contains("non écrite") && m.contains("GainDuSolde[id=23]")),
                avertissements.toString());
        assertTrue(avertissements.stream().noneMatch(m -> m.contains("peut-être") && m.contains("id=23]")), avertissements.toString());
        int avant = avertissements.size();
        cible.liberer();
        attendre(() -> avertissements.size() > avant, "le lot validé trop tard est journalisé");
        attendre(() -> avertissements.stream().filter(m -> m.contains("écrite après la fin de l'attente")).count() == 2,
                "une ligne par opération qui avait un rappel");
        assertTrue(avertissements.stream().anyMatch(m -> m.contains("écrite après la fin de l'attente")
                && m.contains("GainDuSolde[id=21]")), avertissements.toString());
        assertTrue(avertissements.stream().anyMatch(m -> m.contains("écrite après la fin de l'attente")
                && m.contains("GainDuCree[id=22")), avertissements.toString());
        assertTrue(serveur.isEmpty(), "rien n'est confié au planificateur après l'arrêt");
        assertEquals(0, rappels.get());
    }

    @Test void uneReponseValideePerdueNEstJamaisJournaliseeNonEcrite() throws Exception {
        CibleReponsePerdue cible = new CibleReponsePerdue();
        List<String> avertissements = new CopyOnWriteArrayList<>();
        AtomicInteger rappels = new AtomicInteger();
        Ecrivain e = new Ecrivain(cible, r -> {}, avertissements::add, VITE);
        e.ajouter(g(31), rappels::incrementAndGet);
        e.ajouter(g(32));
        e.demarrer();
        e.vider(Duration.ofMillis(300));
        assertEquals(0, rappels.get());
        assertTrue(avertissements.stream().anyMatch(m -> m.contains("peut-être écrite") && m.contains("GainDuSolde[id=31]")),
                avertissements.toString());
        assertTrue(avertissements.stream().anyMatch(m -> m.contains("peut-être écrite") && m.contains("GainDuSolde[id=32]")),
                avertissements.toString());
        assertTrue(avertissements.stream().noneMatch(m -> m.contains("opération non écrite")), avertissements.toString());
        assertTrue(cible.ecrites.contains(g(31)), "la base l'avait bien écrite : d'où le « peut-être »");
    }

    @Test void toutesLesOperationsRefuseesSontJournaliseesALArret() throws Exception {
        CibleFactice cible = new CibleFactice(); cible.echecsRestants = Integer.MAX_VALUE;
        List<String> avertissements = new CopyOnWriteArrayList<>();
        Ecrivain e = new Ecrivain(cible, r -> {}, avertissements::add, VITE);
        e.demarrer();
        e.ajouter(g(41));
        attendre(() -> cible.echecsRestants < Integer.MAX_VALUE, "premier essai refusé");
        e.ajouter(g(42));
        e.vider(Duration.ofMillis(100));
        assertTrue(avertissements.stream().anyMatch(m -> m.contains("peut-être écrite") && m.contains("GainDuSolde[id=41]")),
                avertissements.toString());
        // 42 a pu partir avec le lot suivant ou pas : dans les deux cas il est journalisé
        assertTrue(avertissements.stream().anyMatch(m -> m.contains("GainDuSolde[id=42]")), avertissements.toString());
    }

    @Test void synchronePourTestsEcritEtRappelleToutDeSuite() {
        List<Operation> base = new ArrayList<>();
        Ecrivain e = Ecrivain.synchronePourTests(base::addAll);
        List<String> journal = new ArrayList<>();
        e.ajouter(g(1));
        e.ajouter(g(2), () -> journal.add("rappel après " + base.size() + " écriture(s)"));
        assertEquals(List.of(g(1), g(2)), base);
        assertEquals(List.of("rappel après 2 écriture(s)"), journal);
        assertEquals(0, e.enAttente());
        e.demarrer();
        e.vider(Duration.ofSeconds(1));
        assertTrue(e.ajouter(g(3)));
        assertEquals(List.of(g(1), g(2), g(3)), base);
        assertFalse(base.isEmpty());
    }
}
