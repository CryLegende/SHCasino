package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.CleChunk;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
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
}
