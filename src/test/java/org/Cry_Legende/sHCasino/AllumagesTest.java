package org.Cry_Legende.sHCasino;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Un essai de démarrage n'agit que pour le cycle d'activation qui l'a lancé. */
class AllumagesTest {

    @Test
    void unEssaiDuCycleEnCoursAgit() {
        Allumages allumages = new Allumages();
        int cycle = allumages.allumer();
        List<String> fait = new ArrayList<>();
        assertTrue(allumages.enCours(cycle));
        assertTrue(allumages.pourLeCycle(cycle, () -> fait.add("base publiée")));
        assertEquals(List.of("base publiée"), fait);
    }

    /**
     * Un essai lancé avant une extinction (bloqué dans MariaDB) ne fait plus rien : ni pendant que le plugin est éteint, ni
     * après son rallumage, où il ne doit pas passer pour un essai du nouveau cycle. Celui du nouveau cycle agit.
     */
    @Test
    void unEssaiDUnCycleFiniNeFaitRien() {
        Allumages allumages = new Allumages();
        int ancien = allumages.allumer();
        List<String> fait = new ArrayList<>();
        allumages.eteindre();
        assertFalse(allumages.enCours(ancien));
        assertFalse(allumages.pourLeCycle(ancien, () -> fait.add("ancien, plugin éteint")));
        int nouveau = allumages.allumer();
        assertFalse(allumages.enCours(ancien), "le rallumage ne rend pas son cycle à un ancien essai");
        assertFalse(allumages.pourLeCycle(ancien, () -> fait.add("ancien, plugin rallumé")));
        assertTrue(allumages.pourLeCycle(nouveau, () -> fait.add("nouveau")));
        assertEquals(List.of("nouveau"), fait);
    }

    /** Pendant qu'un essai publie ce qu'il a ouvert, l'extinction attend : elle voit donc tout ce qu'il a publié et le ferme. */
    @Test
    void lExtinctionAttendLaFinDUnePublication() throws Exception {
        Allumages allumages = new Allumages();
        int cycle = allumages.allumer();
        CountDownLatch dedans = new CountDownLatch(1);
        CountDownLatch relache = new CountDownLatch(1);
        Thread essai = new Thread(() -> allumages.pourLeCycle(cycle, () -> {
            dedans.countDown();
            try {
                relache.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }));
        essai.start();
        assertTrue(dedans.await(5, TimeUnit.SECONDS));
        Thread extinction = new Thread(allumages::eteindre);
        extinction.start();
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (extinction.getState() != Thread.State.BLOCKED && System.nanoTime() < limite) {
            Thread.onSpinWait();
        }
        assertEquals(Thread.State.BLOCKED, extinction.getState(), "l'extinction attend la fin de la publication");
        relache.countDown();
        essai.join(5000);
        extinction.join(5000);
        assertFalse(allumages.enCours(cycle));
    }
}
