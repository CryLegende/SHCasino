package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.ile.Role;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RoutageTest {

    static Routage.Action d(boolean pret, boolean machine, Role role, boolean ouverte, boolean jeu, boolean accroupi) {
        return Routage.decider(new Routage.Situation(pret, machine, role, ouverte, jeu, accroupi));
    }

    @Test
    void casinoPasPret() {
        assertEquals(Routage.Action.INDISPONIBLE, d(false, true, Role.VISITEUR, true, true, false));
    }

    @Test
    void sansMachineOuSansIleCEstUneDecoration() {
        assertEquals(Routage.Action.DECORATION, d(true, false, null, false, false, false));
        assertEquals(Routage.Action.DECORATION, d(true, true, null, true, true, false));
    }

    @Test
    void leGestionnaireOuvreSonMenuOuverteOuFermeeAccroupiOuPas() {
        assertEquals(Routage.Action.MENU_PROPRIETAIRE, d(true, true, Role.GESTIONNAIRE, false, true, false));
        assertEquals(Routage.Action.MENU_PROPRIETAIRE, d(true, true, Role.GESTIONNAIRE, true, true, false));
        assertEquals(Routage.Action.MENU_PROPRIETAIRE, d(true, true, Role.GESTIONNAIRE, false, true, true), "fermée, accroupi ou non");
        assertEquals(Routage.Action.MENU_PROPRIETAIRE, d(true, true, Role.GESTIONNAIRE, true, false, true), "sans moteur de jeu");
        assertEquals(Routage.Action.MENU_PROPRIETAIRE, d(true, true, Role.GESTIONNAIRE, false, false, false));
    }

    @Test
    void leGestionnaireAccroupiSurUneMachineOuverteLitLaFicheDesGains() {
        assertEquals(Routage.Action.FICHE_GAINS, d(true, true, Role.GESTIONNAIRE, true, true, true));
    }

    @Test
    void uneMachineFermeeEstUneDecorationPourLesAutres() {
        assertEquals(Routage.Action.DECORATION, d(true, true, Role.MEMBRE, false, true, false));
        assertEquals(Routage.Action.DECORATION, d(true, true, Role.VISITEUR, false, true, false));
    }

    @Test
    void unMembreNeJouePasSurSonIle() {
        assertEquals(Routage.Action.REFUS_MEMBRE, d(true, true, Role.MEMBRE, true, true, false));
    }

    @Test
    void leVisiteurJoueOuLitLaFiche() {
        assertEquals(Routage.Action.JOUER, d(true, true, Role.VISITEUR, true, true, false));
        assertEquals(Routage.Action.FICHE_GAINS, d(true, true, Role.VISITEUR, true, true, true));
    }

    @Test
    void unJeuSansMoteurResteUneDecoration() {
        assertEquals(Routage.Action.DECORATION, d(true, true, Role.VISITEUR, true, false, false));
    }
}
