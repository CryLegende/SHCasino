package org.Cry_Legende.sHCasino.boutique;

import org.Cry_Legende.sHCasino.boutique.LimitesAchats.Attente;
import org.Cry_Legende.sHCasino.boutique.LimitesAchats.Cause;
import org.Cry_Legende.sHCasino.boutique.LimitesAchats.Fenetre;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La limite d'achats : un par joueur et un par île sur une fenêtre glissante, jusqu'à la milliseconde. */
class LimitesAchatsTest {

    static final long HEURE = 3_600_000L;
    static final long SEMAINE = 168 * HEURE;
    static final Fenetre UN_PAR_SEMAINE = new Fenetre(SEMAINE, 1, 1);
    static final UUID NINA = new UUID(2, 1), LUC = new UUID(2, 2), ILE = new UUID(1, 1), AUTRE_ILE = new UUID(1, 2);
    static final long T = 1_700_000_000_000L;

    final LimitesAchats limites = new LimitesAchats();

    @Test void personneNAAcheteEtToutEstPermis() {
        assertTrue(limites.attente(NINA, ILE, T, UN_PAR_SEMAINE).libre());
        assertEquals(Attente.LIBRE, limites.attente(NINA, ILE, T, UN_PAR_SEMAINE));
    }

    @Test void unAchatBloqueLeJoueurJusquAuMomentExactOuSaSemaineFinit() {
        limites.enregistrer(NINA, ILE, T);
        Attente avant = limites.attente(NINA, ILE, T + SEMAINE - 1, UN_PAR_SEMAINE);
        assertFalse(avant.libre());
        assertEquals(new Attente(Cause.JOUEUR, T + SEMAINE), avant);
        // la fenêtre est ouverte à la milliseconde même où l'achat en sort, pas avant
        assertTrue(limites.attente(NINA, ILE, T + SEMAINE, UN_PAR_SEMAINE).libre());
        assertTrue(limites.attente(NINA, ILE, T + SEMAINE + 1, UN_PAR_SEMAINE).libre());
        // l'achat lui-même est dans la fenêtre dès sa date
        assertFalse(limites.attente(NINA, ILE, T, UN_PAR_SEMAINE).libre());
    }

    @Test void unAutreMembreDeLIleNePeutPasAcheterPendantLaSemaineDeLIle() {
        limites.enregistrer(NINA, ILE, T);
        Attente luc = limites.attente(LUC, ILE, T + HEURE, UN_PAR_SEMAINE);
        assertEquals(new Attente(Cause.ILE, T + SEMAINE), luc);
        // à la fin de la semaine de l'île, il peut
        assertTrue(limites.attente(LUC, ILE, T + SEMAINE, UN_PAR_SEMAINE).libre());
        // une autre île n'est pas touchée
        assertTrue(limites.attente(LUC, AUTRE_ILE, T + HEURE, UN_PAR_SEMAINE).libre());
    }

    @Test void unJoueurQuiChangeDIleGardeSaLimiteDeJoueur() {
        limites.enregistrer(NINA, ILE, T);
        assertEquals(Cause.JOUEUR, limites.attente(NINA, AUTRE_ILE, T + HEURE, UN_PAR_SEMAINE).cause());
    }

    @Test void siLeJoueurEtLIleSontRetenusLaPlusLointaineDecideEtLeJoueurGagneEgalite() {
        limites.enregistrer(NINA, ILE, T);
        // Luc achète plus tard sur la même île : l'île est retenue jusqu'à T2 + semaine, Nina jusqu'à T + semaine
        long t2 = T + 2 * HEURE;
        limites.enregistrer(LUC, ILE, t2);
        assertEquals(new Attente(Cause.ILE, t2 + SEMAINE), limites.attente(NINA, ILE, t2 + HEURE, UN_PAR_SEMAINE));
        // à égalité, c'est le joueur qui est nommé
        limites.enregistrer(new UUID(9, 9), AUTRE_ILE, T);
        assertEquals(Cause.JOUEUR, limites.attente(new UUID(9, 9), AUTRE_ILE, T + HEURE, UN_PAR_SEMAINE).cause());
    }

    @Test void uneLimiteAZeroNeRetientRien() {
        limites.enregistrer(NINA, ILE, T);
        assertTrue(limites.attente(NINA, ILE, T + 1, new Fenetre(SEMAINE, 0, 0)).libre());
        // seulement la limite de l'île levée : le joueur reste retenu
        assertEquals(Cause.JOUEUR, limites.attente(NINA, ILE, T + 1, new Fenetre(SEMAINE, 1, 0)).cause());
        // seulement la limite du joueur levée : l'île retient un autre membre
        assertEquals(Cause.ILE, limites.attente(LUC, ILE, T + 1, new Fenetre(SEMAINE, 0, 1)).cause());
    }

    @Test void plusieursAchatsPermisLaPlaceSeLibereAvecLePlusAncien() {
        Fenetre deux = new Fenetre(SEMAINE, 2, 0);
        limites.enregistrer(NINA, ILE, T);
        assertTrue(limites.attente(NINA, ILE, T + HEURE, deux).libre());
        limites.enregistrer(NINA, ILE, T + 10 * HEURE);
        // deux achats comptés : le suivant attend que le plus ancien sorte
        assertEquals(new Attente(Cause.JOUEUR, T + SEMAINE), limites.attente(NINA, ILE, T + 11 * HEURE, deux));
        assertTrue(limites.attente(NINA, ILE, T + SEMAINE, deux).libre());
        // le plus ancien sorti, le second compte encore : un seul compté sur deux permis
        assertTrue(limites.attente(NINA, ILE, T + SEMAINE + 5 * HEURE, deux).libre());
    }

    @Test void uneDureeChangeeParLeFichierSAppliqueToutDeSuiteAuxAchatsDejaFaits() {
        limites.enregistrer(NINA, ILE, T);
        assertFalse(limites.attente(NINA, ILE, T + 2 * HEURE, new Fenetre(SEMAINE, 1, 1)).libre());
        assertTrue(limites.attente(NINA, ILE, T + 2 * HEURE, new Fenetre(HEURE, 1, 1)).libre());
        assertEquals(new Attente(Cause.JOUEUR, T + 24 * HEURE), limites.attente(NINA, ILE, T + 2 * HEURE, new Fenetre(24 * HEURE, 1, 1)));
    }

    @Test void lesAchatsLusEnBaseDansLeDesordreComptentCommeSiIlsEtaientFaitsDansLOrdre() {
        limites.charger(List.of(
                new Operation.AchatBoutique(3, NINA, ILE, "casino_pile_ou_face", 1, 1, 1, T + 3 * HEURE),
                new Operation.AchatBoutique(1, NINA, ILE, "casino_pile_ou_face", 1, 1, 1, T),
                new Operation.AchatBoutique(2, LUC, AUTRE_ILE, "casino_pile_ou_face", 1, 1, 1, T + HEURE)));
        // le plus récent de Nina compte, pas le premier lu
        assertEquals(new Attente(Cause.JOUEUR, T + 3 * HEURE + SEMAINE), limites.attente(NINA, ILE, T + 4 * HEURE, UN_PAR_SEMAINE));
        assertEquals(new Attente(Cause.JOUEUR, T + HEURE + SEMAINE), limites.attente(LUC, AUTRE_ILE, T + 4 * HEURE, UN_PAR_SEMAINE));
    }

    @Test void unAchatPlusVieuxQueLaDureeMaximaleNeCompteJamais() {
        long ancien = T - LimitesAchats.DUREE_MAX_MS - 1;
        limites.enregistrer(NINA, ILE, ancien);
        limites.enregistrer(NINA, ILE, T);
        // même avec la durée la plus longue permise, seul l'achat récent retient
        Fenetre annee = new Fenetre(LimitesAchats.DUREE_MAX_MS, 2, 0);
        assertTrue(limites.attente(NINA, ILE, T + 1, annee).libre());
    }

    @Test void uneFenetreSansDureeOuAvecUnNombreNegatifEstRefusee() {
        assertThrows(IllegalArgumentException.class, () -> new Fenetre(0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new Fenetre(SEMAINE, -1, 1));
        assertThrows(IllegalArgumentException.class, () -> new Fenetre(SEMAINE, 1, -1));
    }
}
