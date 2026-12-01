package org.Cry_Legende.sHCasino.jeux.roulette;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MancheTest {

    static final UUID A = new UUID(0, 1), B = new UUID(0, 2), C = new UUID(0, 3);

    static ProfilRoulette profil() throws Exception {
        return ChargeurRoulette.charger(ProfilRouletteTest.livre(), new BigDecimal("85"), new BigDecimal("97.5")).get("europeenne");
    }

    static Manche manche() throws Exception {
        return new Manche(profil(), 100_000);
    }

    @Test void pireCasSurLesNumeros() throws Exception {
        Manche m = manche();
        m.poser(A, "rouge"); m.poser(B, "noir");
        assertEquals(200_000, m.pireCas());               // un seul des deux gagne
        m.poser(C, "zero");
        assertEquals(3_600_000, m.pireCas());             // le 0 : seul C gagne, 36 jetons
        assertEquals(7_200_000, m.pireCasAvec("zero"));   // un 2e jeton sur le zéro
        assertEquals(300_000, m.totalMises());
    }

    @Test void pireCasCumuleLesTypesQuiSeRecouvrent() throws Exception {
        Manche m = manche();
        m.poser(A, "rouge"); m.poser(B, "pair"); m.poser(C, "douzaine-3");
        // 30, 32, 34 et 36 sont rouges, pairs et dans la 3e douzaine : 2 + 2 + 3 jetons rendus
        assertEquals(700_000, m.pireCas());
        assertEquals(700_000, m.gains("36").values().stream().mapToLong(Long::longValue).sum());
        assertEquals(1_000_000, m.pireCasAvec("douzaine-3"), "un jeton de plus sur la douzaine : 2 + 2 + 6");
        assertEquals(700_000, m.pireCasAvec("noir"), "un jeton noir porte 26 et 28 à 700 000 comme 36 : le pire cas ne bouge pas");
        assertEquals(700_000, m.pireCas(), "pireCasAvec ne pose rien");
        assertEquals(300_000, m.totalMises());
    }

    @Test void mancheVide() throws Exception {
        Manche m = manche();
        assertTrue(m.vide());
        assertEquals(0, m.pireCas());
        assertEquals(0, m.totalMises());
        assertEquals(Map.of(), m.mises());
        assertEquals(Map.of(), m.gains("1"));
        assertEquals(200_000, m.pireCasAvec("rouge"));
        assertEquals(0, m.pireCas());
        assertEquals(100_000, m.jeton());
    }

    @Test void gainsDUnNumero() throws Exception {
        Manche m = manche();
        m.poser(A, "rouge"); m.poser(A, "rouge"); m.poser(A, "douzaine-1"); m.poser(B, "noir");
        assertEquals(Map.of(A, 700_000L), m.gains("1"));   // 2 jetons rouges ×2 + 1 douzaine ×3
        assertEquals(Map.of(A, 300_000L, B, 200_000L), m.gains("2"));   // 2 est noir et dans la 1re douzaine
        assertEquals(Map.of(), m.gains("0"));
    }

    @Test void retirerEtRembourser() throws Exception {
        Manche m = manche();
        m.poser(A, "rouge"); m.poser(A, "noir");
        assertTrue(m.retirer(A, "rouge")); assertFalse(m.retirer(A, "rouge"));
        assertEquals(1, m.jetons(A));
        assertEquals(Map.of(A, 100_000L), m.mises());
    }

    @Test void retirerRendLaPlaceEtLeCout() throws Exception {
        Manche m = manche();
        m.poser(A, "zero"); m.poser(B, "zero"); m.poser(B, "rouge");
        assertEquals(7_200_000, m.pireCas());
        assertEquals(2, m.jetons(B)); assertEquals(1, m.jetons(B, "zero")); assertEquals(1, m.jetons(B, "rouge"));
        assertTrue(m.retirer(B, "zero"));
        assertEquals(3_600_000, m.pireCas());
        assertEquals(0, m.jetons(B, "zero"));
        assertFalse(m.retirer(B, "zero"), "plus de jeton sur le zéro");
        assertFalse(m.retirer(C, "zero"), "C n'a rien posé");
        assertEquals(200_000, m.totalMises());
        assertEquals(Map.of(A, 100_000L, B, 100_000L), m.mises());
        assertFalse(m.vide());
        assertTrue(m.retirer(A, "zero")); assertTrue(m.retirer(B, "rouge"));
        assertTrue(m.vide());
        assertEquals(Map.of(), m.mises());
        assertEquals(0, m.jetons(A));
        assertEquals(0, m.pireCas());
    }

    @Test void misesParJoueurDansLOrdreDesPremieresMises() throws Exception {
        Manche m = manche();
        m.poser(C, "rouge"); m.poser(A, "noir"); m.poser(C, "pair"); m.poser(B, "zero");
        assertEquals(List.of(C, A, B), List.copyOf(m.mises().keySet()));
        assertEquals(Map.of(C, 200_000L, A, 100_000L, B, 100_000L), m.mises());
        assertEquals(400_000, m.totalMises());
    }

    @Test void typeInconnuRefuse() throws Exception {
        Manche m = manche();
        assertThrows(IllegalArgumentException.class, () -> m.poser(A, "inconnu"));
        assertThrows(IllegalArgumentException.class, () -> m.retirer(A, "inconnu"));
        assertThrows(IllegalArgumentException.class, () -> m.jetons(A, "inconnu"));
        assertThrows(IllegalArgumentException.class, () -> m.pireCasAvec("inconnu"));
        assertThrows(IllegalArgumentException.class, () -> m.poser(A, null));
        assertTrue(m.vide(), "un type refusé ne pose rien");
    }

    @Test void numeroHorsDeLaRoueRefuse() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> manche().gains("37"));
        assertThrows(IllegalArgumentException.class, () -> manche().gains(null));
    }

    @Test void jetonInvalideRefuse() throws Exception {
        ProfilRoulette p = profil();
        assertThrows(IllegalArgumentException.class, () -> new Manche(p, 0));
        assertThrows(IllegalArgumentException.class, () -> new Manche(p, -100_000));
    }

    @Test void montantsAuDelaDeDeuxMilliardsDeCentimes() throws Exception {
        Manche m = new Manche(profil(), 50_000_000);
        m.poser(A, "zero"); m.poser(A, "zero"); m.poser(B, "zero");
        assertEquals(5_400_000_000L, m.pireCas());
        assertEquals(7_200_000_000L, m.pireCasAvec("zero"));
        assertEquals(150_000_000L, m.totalMises());
        assertEquals(Map.of(A, 3_600_000_000L, B, 1_800_000_000L), m.gains("0"));
    }

    @Test void lesGainsNeDepassentJamaisLePireCas() throws Exception {
        ProfilRoulette p = profil();
        List<String> types = p.types().stream().map(TypeMise::id).toList();
        List<UUID> joueurs = List.of(A, B, C);
        Random hasard = new Random(42);
        for (int essai = 0; essai < 200; essai++) {
            Manche m = new Manche(p, 100_000);
            int jetons = hasard.nextInt(30);
            for (int i = 0; i < jetons; i++) {
                m.poser(joueurs.get(hasard.nextInt(3)), types.get(hasard.nextInt(types.size())));
            }
            long pire = 0;
            for (String numero : p.roue().cases()) {
                long total = m.gains(numero).values().stream().mapToLong(Long::longValue).sum();
                assertTrue(total <= m.pireCas(), "le numéro " + numero + " coûte plus que le pire cas");
                pire = Math.max(pire, total);
            }
            assertEquals(pire, m.pireCas(), "le pire cas est atteint par au moins un numéro");
            for (String type : types) {
                assertTrue(m.pireCasAvec(type) >= m.pireCas());
                assertTrue(m.pireCasAvec(type) <= m.pireCas() + 100_000L * p.multiplicateurMax());
            }
        }
    }
}
