package org.Cry_Legende.sHCasino.machines;

import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReperesTest {

    static final Vecteur ROULEAU_GAUCHE = new Vecteur(3.55, 21.4, -4.3);

    static void proche(Vecteur attendu, Vecteur lu) {
        assertEquals(attendu.x(), lu.x(), 1e-9, "x");
        assertEquals(attendu.y(), lu.y(), 1e-9, "y");
        assertEquals(attendu.z(), lu.z(), 1e-9, "z");
    }

    /** Sans rotation, le fichier BDC est écrit tourné vers +z : x et z changent de signe, tout est divisé par 16. */
    @Test
    void sansRotation() {
        proche(new Vecteur(-0.221875, 1.3375, 0.26875), Reperes.versMonde(ROULEAU_GAUCHE, 0));
    }

    /** La rotation de BDC (PlacedDisplay.orientation) : rotationY(-yaw) de JOML. */
    @Test
    void lesQuatreDirections() {
        proche(new Vecteur(-0.26875, 1.3375, -0.221875), Reperes.versMonde(ROULEAU_GAUCHE, 90));
        proche(new Vecteur(0.221875, 1.3375, -0.26875), Reperes.versMonde(ROULEAU_GAUCHE, 180));
        proche(new Vecteur(0.26875, 1.3375, 0.221875), Reperes.versMonde(ROULEAU_GAUCHE, 270));
    }

    @Test
    void unAngleQuelconqueGardeLaDistanceAuCentre() {
        Vecteur v = Reperes.versMonde(ROULEAU_GAUCHE, 45);
        proche(new Vecteur(-0.34692426451964986, 1.3375, 0.03314563036811943), v);
        assertEquals(Math.hypot(0.221875, 0.26875), Math.hypot(v.x(), v.z()), 1e-12);
    }

    /** Un joueur qui regarde le sud pose une machine de direction 180 : sa façade regarde le nord, vers lui. */
    @Test
    void laFacadeRegardeCeluiQuiPose() {
        proche(new Vecteur(0, 0, -1), Reperes.versMonde(new Vecteur(0, 0, -16), 180));
    }

    /** La direction que regarde la façade, en blocs : celle du repère (0, 0, -16) de modeles.yml, tournée comme lui. */
    @Test
    void devantSuitLeLacet() {
        proche(new Vecteur(0, 0, 1), Reperes.devant(0));
        proche(new Vecteur(-1, 0, 0), Reperes.devant(90));
        proche(new Vecteur(0, 0, -1), Reperes.devant(180));
        proche(new Vecteur(1, 0, 0), Reperes.devant(270));
        Vecteur v = Reperes.devant(37);
        assertEquals(1.0, v.longueur(), 1e-12);
        assertEquals(0.0, v.y(), 1e-12);
    }

    @Test
    void yawCommeBdc() {
        assertEquals(93f, Reperes.yaw((short) 360, 93.4f));
        assertEquals(90f, Reperes.yaw((short) 4, 100f));
        assertEquals(0f, Reperes.yaw((short) 4, 350f));
        assertEquals(270f, Reperes.yaw((short) 4, -90f));
    }

    @Test
    void seulUnModelePoseAuSolDevientMachine() {
        assertTrue(Reperes.auSol(BlockFace.UP));
        assertFalse(Reperes.auSol(BlockFace.DOWN));
        assertFalse(Reperes.auSol(BlockFace.NORTH));
    }

    /**
     * Un modèle cliqué par qui gère l'île, sans que BDC donne sa face : il est pris pour posé au sol et devient une machine,
     * sans le « Posez-la au sol » d'un modèle au mur. À la pose, la même face absente n'est pas le sol.
     */
    @Test
    void uneFaceAbsenteCompteCommeLeSolPourAdopterUnModele() {
        assertEquals(BlockFace.UP, Reperes.faceDAdoption(null));
        assertTrue(Reperes.auSol(Reperes.faceDAdoption(null)), "adopté : posé au sol");
        assertEquals(BlockFace.NORTH, Reperes.faceDAdoption(BlockFace.NORTH));
        assertFalse(Reperes.auSol(Reperes.faceDAdoption(BlockFace.NORTH)), "au mur : toujours « Posez-la au sol »");
        assertFalse(Reperes.auSol(Reperes.faceDAdoption(BlockFace.DOWN)), "au plafond aussi");
        assertTrue(Reperes.auSol(Reperes.faceDAdoption(BlockFace.UP)));
        assertFalse(Reperes.auSol(null), "à la pose, une face absente n'est pas le sol");
    }

    @Test
    void pointsSurLaTable() {
        Modele.RoueDessinee r = new Modele.RoueDessinee(new Vecteur(13.6, 14.7, 0), new Vecteur(0, 1, 0),
                new Vecteur(1, 0, 0), new Vecteur(0, 0, 1), List.of("0", "32"), 0, true);
        proche(new Vecteur(17.1625, 15.15, 0), Reperes.surLaRoue(r, 0, 3.5625, 0.45));
        proche(new Vecteur(13.6, 15.15, 3.5625), Reperes.surLaRoue(r, 90, 3.5625, 0.45));
    }

    @Test
    void pointsSurLaRoueInclinee() {
        Modele.RoueDessinee r = new Modele.RoueDessinee(new Vecteur(0, 14.775, -1.107), new Vecteur(0, 0.906, -0.423).unitaire(),
                new Vecteur(1, 0, 0), new Vecteur(0, 0.423, 0.906), List.of("0", "32"), 0, true);
        proche(new Vecteur(5.9, 15.318663884259822, -1.3608298267570689), Reperes.surLaRoue(r, 0, 5.9, 0.6));
        proche(new Vecteur(0, 17.814363884259823, 3.9845701732429317), Reperes.surLaRoue(r, 90, 5.9, 0.6));
    }

    @Test
    void lesVecteurs() {
        assertEquals(new Vecteur(4, 6, 8), new Vecteur(1, 2, 3).plus(new Vecteur(3, 4, 5)));
        assertEquals(new Vecteur(2, 4, 6), new Vecteur(1, 2, 3).fois(2));
        assertEquals(5.0, new Vecteur(3, 4, 0).longueur(), 1e-12);
        assertEquals(1.0, new Vecteur(3, 4, 12).unitaire().longueur(), 1e-12);
        assertThrows(IllegalArgumentException.class, () -> new Vecteur(0, 0, 0).unitaire());
    }
}
