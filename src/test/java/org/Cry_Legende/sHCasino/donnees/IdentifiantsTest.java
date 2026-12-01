package org.Cry_Legende.sHCasino.donnees;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IdentifiantsTest {

    @Test void strictementCroissantsEtUniques() {
        long avant = Identifiants.prochain();
        Set<Long> vus = new HashSet<>();
        for (int i = 0; i < 20_000; i++) { long id = Identifiants.prochain(); assertTrue(id > avant); assertTrue(vus.add(id)); avant = id; }
    }

    @Test void uniquesEntreLesFils() throws Exception {
        int fils = 8;
        int parFil = 10_000;
        Set<Long> vus = ConcurrentHashMap.newKeySet();
        CountDownLatch depart = new CountDownLatch(1);
        List<Thread> threads = new ArrayList<>();
        AtomicLong doublons = new AtomicLong();
        for (int i = 0; i < fils; i++) {
            Thread t = new Thread(() -> {
                try {
                    depart.await();
                } catch (InterruptedException e) {
                    return;
                }
                long avant = 0;
                for (int j = 0; j < parFil; j++) {
                    long id = Identifiants.prochain();
                    if (id <= avant || !vus.add(id)) {
                        doublons.incrementAndGet();
                    }
                    avant = id;
                }
            });
            threads.add(t);
            t.start();
        }
        depart.countDown();
        for (Thread t : threads) {
            t.join();
        }
        assertEquals(0, doublons.get(), "croissants pour chaque fil, uniques pour tous");
        assertEquals(fils * parFil, vus.size());
    }

    @Test void leCompteurEpuiseAttendLaMillisecondeSuivante() {
        AtomicLong lectures = new AtomicLong();
        // l'horloge reste sur la même milliseconde pendant 4 096 numéros, puis pendant 10 lectures de plus
        Identifiants ids = new Identifiants(() -> 5_000 + (lectures.incrementAndGet() > 4_096 + 10 ? 1 : 0));
        long avant = -1;
        for (int i = 0; i < 4_096; i++) {
            long id = ids.suivant();
            assertEquals(5_000, id >>> 12);
            assertTrue(id > avant);
            avant = id;
        }
        long suivant = ids.suivant();
        assertEquals(5_001, suivant >>> 12, "le 4 097e numéro a attendu la milliseconde d'après");
        assertEquals(0, suivant & 0xFFF);
        assertTrue(suivant > avant);
        assertTrue(lectures.get() >= 4_096 + 10, "l'horloge a été relue pendant l'attente");
    }

    @Test void uneHorlogeQuiReculeNeDonneJamaisUnNumeroPlusPetit() {
        AtomicLong horloge = new AtomicLong(10_000);
        Identifiants ids = new Identifiants(horloge::get);
        long avant = ids.suivant();
        horloge.set(9_000); // l'horloge recule d'une seconde
        for (int i = 0; i < 10_000; i++) {
            long id = ids.suivant();
            assertTrue(id > avant, "le numéro " + i + " ne doit pas reculer");
            avant = id;
        }
        horloge.set(20_000);
        assertEquals(20_000, ids.suivant() >>> 12, "quand l'horloge repasse devant, on la suit");
    }

    @Test void uneHorlogeEnRetardNeBloquePasLeCompteurEpuise() {
        assertTimeoutPreemptively(Duration.ofSeconds(5), () -> {
            AtomicLong horloge = new AtomicLong(5_000);
            Identifiants ids = new Identifiants(horloge::get);
            for (int i = 0; i < 4_096; i++) {
                ids.suivant();
            }
            horloge.set(4_000);
            long avant = ids.suivant();
            assertTrue(avant >>> 12 > 5_000);
        });
    }

    @Test void leNumeroEstLHeureDecaleeDeDouzeBits() {
        long avant = System.currentTimeMillis();
        long id = Identifiants.prochain();
        long apres = System.currentTimeMillis();
        assertTrue((id >>> 12) >= avant && (id >>> 12) <= apres + 1);
    }
}
