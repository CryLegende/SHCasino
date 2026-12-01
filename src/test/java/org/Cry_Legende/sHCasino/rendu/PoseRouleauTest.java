package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Reperes;
import org.Cry_Legende.sHCasino.machines.Vecteur;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PoseRouleauTest {

    /** Centre du bloc au sol : 10,5 64 -4,5. */
    private static final CleBloc BLOC = new CleBloc("superiorworld", 10, 64, -5);
    /** La fenêtre gauche de la machine classique (modeles.yml). */
    private static final Modele.FenetreRouleau GAUCHE = new Modele.FenetreRouleau(new Vecteur(3.55, 21.4, -4.3), 3.2, 5.6);

    @Test
    void classiqueSansRotation() {
        PoseRouleau p = PoseRouleau.de(BLOC, GAUCHE, 0, 0.02, 0.9);
        assertEquals(10.5 - 0.221875, p.x(), 1e-6);
        assertEquals(64 + 1.3375, p.y(), 1e-6);
        assertEquals(-4.5 + 0.26875 + 0.02, p.z(), 1e-6);
        assertEquals(0f, p.yaw(), 1e-6);
        assertEquals(0.18f, p.echelle(), 1e-6);
    }

    @Test
    void classiqueTourneDe90() {
        PoseRouleau p = PoseRouleau.de(BLOC, GAUCHE, 90, 0.02, 0.9);
        assertEquals(10.5 - 0.26875 - 0.02, p.x(), 1e-6);
        assertEquals(64 + 1.3375, p.y(), 1e-6);
        assertEquals(-4.5 - 0.221875, p.z(), 1e-6);
        assertEquals(90f, p.yaw(), 1e-6);
        assertEquals(0.18f, p.echelle(), 1e-6);
    }

    /** La fenêtre de la compacte est plus étroite : le symbole suit sa largeur. */
    @Test
    void compacteRemplitSaFenetreEtroite() {
        Modele.FenetreRouleau fenetre = new Modele.FenetreRouleau(new Vecteur(2.8, 4.9, -5.4), 2.5, 3.0);
        assertEquals(0.140625f, PoseRouleau.de(BLOC, fenetre, 0, 0.02, 0.9).echelle(), 1e-6);
    }

    /** Hors des quatre directions, le symbole s'écarte toujours de la façade le long de sa normale. */
    @Test
    void leDecollementSuitLaFacadeAUnAngleQuelconque() {
        PoseRouleau p = PoseRouleau.de(BLOC, GAUCHE, 37, 0.02, 0.9);
        Vecteur fenetre = Reperes.versMonde(GAUCHE.centre(), 37);
        Vecteur ecart = Reperes.devant(37).fois(0.02);
        assertEquals(ecart.x(), p.x() - 10.5 - fenetre.x(), 1e-9);
        assertEquals(ecart.y(), p.y() - 64 - fenetre.y(), 1e-9);
        assertEquals(ecart.z(), p.z() + 4.5 - fenetre.z(), 1e-9);
        assertEquals(37f, p.yaw(), 1e-6);
    }
}
