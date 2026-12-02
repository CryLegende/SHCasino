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

    static Routage.Action membres(Role role, boolean ouverte, boolean jeu, boolean accroupi) {
        return Routage.decider(new Routage.Situation(true, true, role, ouverte, jeu, accroupi, true));
    }

    /** Pile ou Face, membres-jouent : le membre et le gestionnaire jouent sur une table ouverte comme un visiteur. */
    @Test
    void surUnJeuOuLesMembresJouentLesMembresJouent() {
        assertEquals(Routage.Action.JOUER, membres(Role.MEMBRE, true, true, false));
        assertEquals(Routage.Action.FICHE_GAINS, membres(Role.MEMBRE, true, true, true));
        assertEquals(Routage.Action.JOUER, membres(Role.GESTIONNAIRE, true, true, false), "son menu de joueur mène à celui de la table");
        assertEquals(Routage.Action.FICHE_GAINS, membres(Role.GESTIONNAIRE, true, true, true));
        assertEquals(Routage.Action.JOUER, membres(Role.VISITEUR, true, true, false));
    }

    /** Fermée ou sans moteur, rien ne change : le gestionnaire a son menu, les autres une décoration. */
    @Test
    void surUnJeuOuLesMembresJouentUneTableFermeeResteAuGestionnaire() {
        assertEquals(Routage.Action.MENU_PROPRIETAIRE, membres(Role.GESTIONNAIRE, false, true, false));
        assertEquals(Routage.Action.MENU_PROPRIETAIRE, membres(Role.GESTIONNAIRE, true, false, false));
        assertEquals(Routage.Action.DECORATION, membres(Role.MEMBRE, false, true, false));
        assertEquals(Routage.Action.DECORATION, membres(Role.MEMBRE, true, false, false));
    }
}
