package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.CleChunk;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.roulette.Tour;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntConsumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les décisions d'{@link Affichage} qui ne demandent pas de serveur. */
class AffichageTest {

    /**
     * Une apparition envoyée depuis le fil d'une région est suivie de son retrait quand la machine est partie pendant l'envoi,
     * ou quand le plugin a commencé à s'arrêter (l'arrêt a pu envoyer ses retraits avant cette apparition).
     */
    @Test void uneApparitionQuiCroiseUnRetraitOuLArretEstRetiree() {
        Object vue = new Object();
        assertFalse(Affichage.retirerApresEnvoi(false, vue, vue), "rien n'a changé : l'apparition reste");
        assertTrue(Affichage.retirerApresEnvoi(false, vue, null), "machine retirée pendant l'envoi");
        assertTrue(Affichage.retirerApresEnvoi(false, vue, new Object()), "machine remplacée pendant l'envoi");
        assertTrue(Affichage.retirerApresEnvoi(true, vue, vue), "le plugin s'arrête : sa vue est encore là, son retrait a pu passer");
    }

    /** Pendant l'arrêt, sans registre, les vues d'un chunk oublié se trouvent par leur bloc (coordonnées négatives comprises). */
    @Test void sansRegistreLesVuesDUnChunkSeTrouventParLeurBloc() {
        CleBloc ici = new CleBloc("superiorworld", -1, 64, -16), voisin = new CleBloc("superiorworld", 0, 64, -16),
                ailleurs = new CleBloc("world", -1, 64, -16), memeChunk = new CleBloc("superiorworld", -16, 70, -1);
        List<CleBloc> vues = List.of(ici, voisin, ailleurs, memeChunk);
        assertEquals(List.of(ici, memeChunk), Affichage.duChunk(vues, b -> b, new CleChunk("superiorworld", -1, -1)));
        assertEquals(List.of(), Affichage.duChunk(vues, b -> b, new CleChunk("superiorworld", 5, 5)));
    }

    /**
     * Une vue construite à l'instant (direction de la machine enfin connue de BDC) part à tous ceux qui ont le chunk : ceux
     * qui l'ont reçu avant, fenêtres vides, la reçoivent aussi. Une vue déjà là ne va qu'à celui qui reçoit le chunk.
     */
    @Test void uneVueEnfinConstruitePartATousCeuxQuiOntLeChunk() {
        List<String> chunk = List.of("Arrive", "DejaLa");
        assertEquals(chunk, Affichage.destinataires(true, "Arrive", chunk));
        assertEquals(chunk, Affichage.destinataires(true, null, chunk), "celui qui a demandé est parti : les autres la reçoivent");
        assertEquals(List.of("Arrive"), Affichage.destinataires(false, "Arrive", chunk));
        assertEquals(List.of(), Affichage.destinataires(false, "Parti", chunk), "il n'a plus le chunk : rien");
        assertEquals(List.of(), Affichage.destinataires(false, null, chunk));
    }

    /**
     * À chaque arrêt, la fenêtre du rouleau montre son symbole d'arrivée et l'apparition est refaite : un joueur qui reçoit le
     * chunk entre le premier et le dernier arrêt voit les rouleaux déjà posés sur le tirage (aucun autre paquet ne viendrait
     * les corriger), et les autres tels qu'ils tournent. Ici l'apparition est l'image des fenêtres au moment où elle se refait.
     */
    @Test void chaqueArretRefaitLApparitionAvecLesRouleauxPoses() {
        String[] montres = {"repos", "repos", "repos"};
        String[] fin = {"cerise", "cloche", "sept"};
        List<String> apparitions = new ArrayList<>();
        List<Integer> suites = new ArrayList<>();
        IntConsumer arret = Affichage.apresChaqueArret(montres, fin, () -> apparitions.add(String.join(" ", montres)), suites::add);
        arret.accept(0);
        assertEquals(List.of("cerise repos repos"), apparitions, "après le premier arrêt");
        arret.accept(1);
        assertEquals("cerise cloche repos", apparitions.get(1), "après le deuxième");
        arret.accept(2);
        assertEquals(List.of("cerise repos repos", "cerise cloche repos", "cerise cloche sept"), apparitions);
        assertEquals(List.of(0, 1, 2), suites, "la suite du jeu (son d'arrêt) après chaque apparition refaite");
        assertEquals(List.of(fin), List.of(montres), "la partie suivante part du tirage");
    }

    private static Machine machine(long id, UUID ile) {
        return new Machine(id, new CleBloc("superiorworld", (int) id * 5, 64, 0), "casino_machine_classique", ile, true, 500_000,
                "classique", null, Machine.RecordGain.AUCUN, 0L);
    }

    /** Une île est au repos quand aucune de ses machines ne tourne. */
    @Test void uneIleEstAuReposQuandAucuneMachineNeTourne() {
        UUID ile = UUID.randomUUID();
        Machine a = machine(1, ile), b = machine(2, ile);
        assertTrue(Affichage.ileAuRepos(List.of(a, b), m -> null));
        assertTrue(Affichage.ileAuRepos(List.of(), m -> null));
        b.occupee(true);
        assertFalse(Affichage.ileAuRepos(List.of(a, b), m -> null), "une partie tourne sur l'île");
        b.occupee(false);
        assertTrue(Affichage.ileAuRepos(List.of(a, b), m -> null));
    }

    /**
     * Une roulette n'arrête les couvertures de l'île (« Caisse vide » / « Clic droit pour jouer ») que pendant que sa bille
     * roule : sa manche est réglée à « Rien ne va plus », la caisse dirait le résultat avant la bille. Pendant les mises
     * (jamais occupée) et pendant le numéro sorti (occupée, mais le résultat est montré), les couvertures se relisent ; une
     * machine à sous qui tourne les arrête toujours.
     */
    @Test void uneRouletteNArreteLesCouverturesQuePendantSaBille() {
        for (Tour.Phase phase : Tour.Phase.values()) {
            assertEquals(phase == Tour.Phase.TIRAGE, Affichage.resultatCache(true, Modeles.ROULETTE, phase), phase.name());
            assertFalse(Affichage.resultatCache(false, Modeles.ROULETTE, phase), "table pas occupée, " + phase);
        }
        assertFalse(Affichage.resultatCache(true, Modeles.ROULETTE, null), "occupée sans manche : rien ne reste figé");
        assertTrue(Affichage.resultatCache(true, Modeles.MACHINE_A_SOUS, null), "une machine à sous qui tourne");
        assertTrue(Affichage.resultatCache(true, null, null), "une machine dont le jeu est inconnu se garde comme avant");
        assertFalse(Affichage.resultatCache(false, Modeles.MACHINE_A_SOUS, null));

        UUID ile = UUID.randomUUID();
        Machine sous = machine(1, ile);
        Machine table = new Machine(2, new CleBloc("superiorworld", 10, 64, 0), "casino_table_roulette", ile, true, 500_000,
                "europeenne", null, Machine.RecordGain.AUCUN, 0L, Modeles.ROULETTE);
        Map<Machine, Tour.Phase> phases = new HashMap<>();
        phases.put(table, Tour.Phase.MISES);
        assertTrue(Affichage.ileAuRepos(List.of(sous, table), phases::get), "mises ouvertes : la caisse se relit à chaque jeton");
        table.occupee(true);
        phases.put(table, Tour.Phase.TIRAGE);
        assertFalse(Affichage.ileAuRepos(List.of(sous, table), phases::get), "la bille roule");
        phases.put(table, Tour.Phase.RESULTAT);
        assertTrue(Affichage.ileAuRepos(List.of(sous, table), phases::get), "la bille est tombée : tout se relit");
        sous.occupee(true);
        assertFalse(Affichage.ileAuRepos(List.of(sous, table), phases::get), "une machine à sous tourne");
    }

    private static Etiquette.Etat etat(long record, boolean couverte) {
        return new Etiquette.Etat(true, "Machine à sous Classique", 500_000, 500, 0.925, record, null, couverte);
    }

    /**
     * La caisse est réglée au clic : tant qu'une partie tourne sur l'île, la couverture d'une machine (« Caisse vide » ou
     * « Clic droit pour jouer ») reste celle d'avant, sinon elle dirait le résultat de cette partie avant son dernier rouleau.
     * Le reste se relit (le record de la machine dont la partie vient de finir). Sans état d'avant (vue construite pendant
     * la partie), elle se dit couverte jusqu'au repos de l'île ; au repos, tout se relit.
     */
    @Test void pendantUnTourDeLIleLaCouvertureNeChangePas() {
        assertEquals(etat(0, false), Affichage.etatMontre(etat(0, false), etat(0, true), true), "île au repos : la caisse se relit");
        assertEquals(etat(0, true), Affichage.etatMontre(etat(0, false), etat(0, true), false), "pas de « Caisse vide » en cours de tour");
        assertEquals(etat(0, false), Affichage.etatMontre(etat(0, true), etat(0, false), false), "ni de « Clic droit pour jouer »");
        assertEquals(etat(750_000, true), Affichage.etatMontre(etat(750_000, false), etat(0, true), false),
                "le record de la machine qui vient de finir se montre, sa couverture attend");
        assertEquals(etat(0, true), Affichage.etatMontre(etat(0, false), null, false), "première lecture en cours de tour");
        assertEquals(etat(0, false), Affichage.etatMontre(etat(0, false), null, true));
    }

    /** Une apparition qui ne se refait pas n'empêche ni la fenêtre de se poser ni la suite du jeu. */
    @Test void uneApparitionEnPanneNEmpechePasLaSuite() {
        String[] montres = {"repos", "repos", "repos"};
        List<Integer> suites = new ArrayList<>();
        IntConsumer arret = Affichage.apresChaqueArret(montres, new String[]{"a", "b", "c"}, () -> {
            throw new IllegalStateException("paquets en panne");
        }, suites::add);
        try {
            arret.accept(0);
        } catch (IllegalStateException attendue) {
            // remonte jusqu'à Rouleaux, qui la dit une fois à la console
        }
        assertEquals("a", montres[0]);
        assertEquals(List.of(0), suites);
    }

    /**
     * Une table de Pile ou Face ne retient les couvertures de l'île que pendant que sa pièce vole : à l'atterrissage et pendant
     * le résultat (la table est encore occupée), tout se relit, et sans duel connu rien ne reste figé.
     */
    @Test void unDuelNeRetientLesCouverturesQuePendantSaPiece() {
        UUID ile = UUID.randomUUID();
        Machine table = new Machine(3, new CleBloc("superiorworld", 12, 64, 0), "casino_pile_ou_face", ile, true, 500_000, "5", null,
                Machine.RecordGain.AUCUN, 0L, Modeles.PILE_OU_FACE);
        Machine sous = machine(1, ile);
        assertTrue(Affichage.ileAuRepos(List.of(sous, table), m -> null, m -> true), "pas occupée : rien ne se retient");
        table.occupee(true);
        assertFalse(Affichage.ileAuRepos(List.of(sous, table), m -> null, m -> true), "la pièce vole");
        assertTrue(Affichage.ileAuRepos(List.of(sous, table), m -> null, m -> false), "la pièce est retombée, le résultat se montre");
        assertTrue(Affichage.ileAuRepos(List.of(table), m -> null), "sans duel connu, rien ne reste figé");
        sous.occupee(true);
        assertFalse(Affichage.ileAuRepos(List.of(sous, table), m -> null, m -> false), "une machine à sous tourne");
    }
}
