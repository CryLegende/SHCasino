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
import static org.junit.jupiter.api.Assertions.assertThrows;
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

    /**
     * I3 : après un redémarrage, l'horloge peut être revenue en arrière (réglage, machine changée). Les numéros partent
     * au-dessus du plus grand lu en base : aucun ne retombe sur une ligne déjà écrite.
     */
    @Test void apresUnRedemarrageLesNumerosPartentAuDessusDuPlusGrandEnBase() {
        long plusGrandEnBase = (5_000L << 12) | 7;
        AtomicLong horloge = new AtomicLong(1_000); // l'horloge est en retard sur ce que la base a déjà vu
        Identifiants ids = new Identifiants(horloge::get);
        ids.plancher(plusGrandEnBase);
        long avant = ids.suivant();
        assertEquals(5_001, avant >>> 12, "la milliseconde d'après celle du plus grand numéro lu");
        for (int i = 0; i < 10_000; i++) {
            long id = ids.suivant();
            assertTrue(id > avant && id > plusGrandEnBase);
            avant = id;
        }
        horloge.set(900_000);
        assertEquals(900_000, ids.suivant() >>> 12, "quand l'horloge repasse devant, on la suit");
    }

    @Test void unPlancherPlusBasQueLHeureNeChangeRien() {
        AtomicLong horloge = new AtomicLong(9_000);
        Identifiants ids = new Identifiants(horloge::get);
        long avant = ids.suivant();
        ids.plancher(5_000L << 12);
        ids.plancher(0);
        ids.plancher(-1);
        long apres = ids.suivant();
        assertEquals(avant + 1, apres, "le compteur continue, rien ne recule ni ne saute");
    }

    @Test void unPlancherSurLaMillisecondeEnCoursAttendLaSuivante() {
        AtomicLong lectures = new AtomicLong();
        // l'horloge reste sur 5 000 pendant 3 lectures, puis passe à 5 001
        Identifiants ids = new Identifiants(() -> lectures.incrementAndGet() <= 3 ? 5_000 : 5_001);
        ids.plancher((5_000L << 12) | 2);
        long id = ids.suivant();
        assertEquals(5_001, id >>> 12);
        assertEquals(0, id & 0xFFF);
    }

    @Test void unNumeroSansPlaceAuDessusEstRefuse() {
        Identifiants ids = new Identifiants(() -> 1_000);
        assertThrows(IllegalStateException.class, () -> ids.plancher(Long.MAX_VALUE));
        long presqueAuBout = ((Long.MAX_VALUE >>> 12) - 1) << 12;
        ids.plancher(presqueAuBout);
        long id = ids.suivant();
        assertTrue(id > presqueAuBout, "encore un numéro positif au-dessus");
    }

    @Test void leNumeroEstLHeureDecaleeDeDouzeBits() {
        long avant = System.currentTimeMillis();
        long id = Identifiants.prochain();
        long apres = System.currentTimeMillis();
        assertTrue((id >>> 12) >= avant && (id >>> 12) <= apres + 1);
    }
}
