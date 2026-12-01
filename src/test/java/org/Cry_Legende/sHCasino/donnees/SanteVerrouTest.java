package org.Cry_Legende.sHCasino.donnees;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le contrôle du verrou des tables, lancé par les parties au plus une fois par minute, sans tâche qui revient (ruling Q8). */
class SanteVerrouTest {

    static final long MINUTE = 60_000;

    /** Un verrou réglable, qui compte les contrôles et les reprises. */
    static final class Faux implements SanteVerrou.Verrou {
        boolean tenu = true;
        boolean reprenable = true;
        boolean plante;
        int controles;
        int reprises;

        public boolean toujoursTenu() {
            controles++;
            if (plante) {
                throw new IllegalStateException("pilote cassé");
            }
            return tenu;
        }

        public boolean reprendre() {
            reprises++;
            if (reprenable) {
                tenu = true;
            }
            return reprenable;
        }
    }

    final Faux verrou = new Faux();
    final List<Runnable> ailleurs = new ArrayList<>();
    final List<String> journal = new ArrayList<>();
    long ms = 1_000_000;
    final SanteVerrou sante = new SanteVerrou(verrou, () -> ms, ailleurs::add, MINUTE, () -> journal.add("perdu"),
            () -> journal.add("repris"));

    void lancer() {
        List<Runnable> taches = List.copyOf(ailleurs);
        ailleurs.clear();
        taches.forEach(Runnable::run);
    }

    @Test void auPlusUnControleParMinuteEtAucunSansDemande() {
        assertTrue(sante.sain());
        assertTrue(ailleurs.isEmpty(), "le verrou vient d'être pris : pas de contrôle avant une minute");
        ms += MINUTE - 1;
        sante.sain();
        assertTrue(ailleurs.isEmpty());
        ms += 1;
        assertTrue(sante.sain());
        assertEquals(1, ailleurs.size(), "une minute : un contrôle, lancé ailleurs");
        assertEquals(0, verrou.controles, "rien n'est demandé à la base sur le fil qui appelle");
        lancer();
        assertEquals(1, verrou.controles);
        for (int i = 0; i < 100; i++) {
            ms += 500;
            sante.sain();
        }
        assertEquals(0, ailleurs.size(), "50 s de parties : aucun autre contrôle");
        ms += 10_000;
        sante.sain();
        assertEquals(1, ailleurs.size());
        assertTrue(journal.isEmpty());
    }

    @Test void jamaisDeuxControlesEnMemeTemps() {
        ms += MINUTE;
        sante.sain();
        ms += 5 * MINUTE;
        sante.sain();
        assertEquals(1, ailleurs.size(), "le premier n'a pas encore tourné");
        lancer();
        ms += MINUTE;
        sante.sain();
        assertEquals(1, ailleurs.size(), "fini : le suivant peut partir");
    }

    /** Perdu et pas repris : les parties sont refusées, une seule ligne grave, un nouvel essai par minute. */
    @Test void unVerrouPerduRefuseLesPartiesEtNeSeDitQuUneFois() {
        verrou.tenu = false;
        verrou.reprenable = false;
        ms += MINUTE;
        assertTrue(sante.sain(), "tant que le contrôle n'a pas tourné, on ne sait pas encore");
        lancer();
        assertFalse(sante.sain());
        assertEquals(List.of("perdu"), journal);
        assertEquals(1, verrou.reprises, "la reprise est essayée tout de suite");
        ms += MINUTE;
        sante.sain();
        lancer();
        assertFalse(sante.sain());
        assertEquals(List.of("perdu"), journal, "la perte ne se redit pas");
        assertEquals(2, verrou.reprises, "un nouvel essai par contrôle");
        verrou.reprenable = true;
        ms += MINUTE;
        sante.sain();
        lancer();
        assertTrue(sante.sain(), "repris : les parties reprennent");
        assertEquals(List.of("perdu", "repris"), journal);
    }

    /** Perdu puis repris dans le même contrôle (connexion tombée, personne d'autre) : les deux lignes, et ça rejoue. */
    @Test void unVerrouPerduEtReprisAussitot() {
        verrou.tenu = false;
        ms += MINUTE;
        sante.sain();
        lancer();
        assertTrue(sante.sain());
        assertEquals(List.of("perdu", "repris"), journal);
        assertEquals(1, verrou.reprises);
    }

    /** Une perte après une reprise se dit de nouveau. */
    @Test void uneNouvellePerteSeDitDeNouveau() {
        verrou.tenu = false;
        ms += MINUTE;
        sante.sain();
        lancer();
        verrou.tenu = false;
        verrou.reprenable = false;
        ms += MINUTE;
        sante.sain();
        lancer();
        assertFalse(sante.sain());
        assertEquals(List.of("perdu", "repris", "perdu"), journal);
    }

    /** Le contrôle qui lève vaut « perdu » : on ne joue pas sans réponse sûre. */
    @Test void unControleQuiLeveVautPerdu() {
        verrou.plante = true;
        verrou.reprenable = false;
        ms += MINUTE;
        sante.sain();
        lancer();
        assertFalse(sante.sain());
        assertEquals(List.of("perdu"), journal);
    }

    /** Le serveur refuse de lancer la tâche (plugin en arrêt) : rien ne reste bloqué, la demande suivante réessaie. */
    @Test void unePlanificationRefuseeNeBloquePasLesControlesSuivants() {
        List<Runnable> lances = new ArrayList<>();
        boolean[] refuse = {true};
        SanteVerrou s = new SanteVerrou(verrou, () -> ms, tache -> {
            if (refuse[0]) {
                throw new IllegalStateException("plugin désactivé");
            }
            lances.add(tache);
        }, MINUTE, () -> { }, () -> { });
        ms += MINUTE;
        assertTrue(s.sain());
        refuse[0] = false;
        ms += MINUTE;
        s.sain();
        assertEquals(1, lances.size());
    }

    /** Le contrôle se mesure sur l'horloge qui ne recule jamais : celle du mur peut reculer et couper les contrôles. */
    @Test void lHorlogeDuJeuEstCelleQuiNeReculePas() {
        long avant = System.nanoTime() / 1_000_000L;
        long lue = SanteVerrou.maintenantMs();
        long apres = System.nanoTime() / 1_000_000L;
        assertTrue(avant <= lue && lue <= apres, avant + " <= " + lue + " <= " + apres);
    }

    /** Une horloge qui n'a pas la même origine que l'heure du mur (nanoTime) ne change rien : seules les différences comptent. */
    @Test void uneOrigineQuelconqueNeChangeRien() {
        long[] ms = {-9_000_000_000L};
        List<Runnable> taches = new ArrayList<>();
        SanteVerrou s = new SanteVerrou(verrou, () -> ms[0], taches::add, MINUTE, () -> { }, () -> { });
        ms[0] += MINUTE - 1;
        s.sain();
        assertTrue(taches.isEmpty());
        ms[0] += 1;
        s.sain();
        assertEquals(1, taches.size());
    }

    /** L'intervalle vient de la configuration (base.verification-verrou-secondes) et se relit : un rechargement le change. */
    @Test void lIntervalleSeRelitAChaqueDemande() {
        long[] intervalle = {MINUTE};
        List<Runnable> taches = new ArrayList<>();
        long[] horloge = {1_000_000};
        SanteVerrou s = new SanteVerrou(verrou, () -> horloge[0], taches::add, () -> intervalle[0], () -> { }, () -> { });
        horloge[0] += 10_000;
        s.sain();
        assertTrue(taches.isEmpty(), "10 s sur un intervalle de 60 s");
        intervalle[0] = 5_000;
        s.sain();
        assertEquals(1, taches.size(), "l'intervalle ramené à 5 s : le contrôle part");
    }
}
