package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.CleChunk;
import org.junit.jupiter.api.Test;

import java.util.List;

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
}
