package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.duel.Duel;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Vecteur;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le vol de la pièce : ses images, son arrivée sur le côté tiré, et la transformation de son affichage. */
class PieceTest {

    /** Les repères livrés de casino_pile_ou_face et le vol de config.yml. */
    static final Modele.PieceDessinee PIECE = new Modele.PieceDessinee("eyJ0", new Vecteur(0, 14.88, 0), new Vecteur(0.9, 0.12, 0.9),
            new Modele.Rotation(0, 1, 0, 0), "face", new Vecteur(1, 0, 0), 16, 6);
    static final Settings.Vol VOL = new Settings.Vol(10, 36, 10, 4, 0.8, 5, 2);

    private static double modulo360(double angle) {
        return ((angle % 360) + 360) % 360;
    }

    @Test
    void laPremiereImagePartAuLancement() {
        List<Piece.Image> images = Piece.chemin(PIECE, Duel.Cote.FACE, Duel.Cote.PILE, VOL);
        assertEquals(6, images.get(0).tick());
        assertEquals(2, images.get(0).interpolationTicks());
        assertEquals(8, images.get(1).tick());
    }

    @Test
    void laPieceRetombeSurLeCoteSorti() {
        for (Duel.Cote depart : Duel.Cote.values()) {
            for (Duel.Cote sortie : Duel.Cote.values()) {
                List<Piece.Image> images = Piece.chemin(PIECE, depart, sortie, VOL);
                Piece.Image derniere = images.getLast();
                assertEquals(Piece.angleRepos(PIECE, sortie), modulo360(derniere.angle()), 1e-9, depart + " vers " + sortie);
                assertEquals(0, derniere.hauteur(), 1e-9);
                assertEquals(0, images.get(images.size() - 3).hauteur(), 1e-9, "la dernière image du vol est au sol");
            }
        }
        assertEquals(0, Piece.angleRepos(PIECE, Duel.Cote.FACE));
        assertEquals(180, Piece.angleRepos(PIECE, Duel.Cote.PILE));
    }

    @Test
    void elleFaitAuMoinsSesTours() {
        List<Piece.Image> images = Piece.chemin(PIECE, Duel.Cote.FACE, Duel.Cote.FACE, VOL);
        assertTrue(Math.abs(images.getLast().angle() - Piece.angleRepos(PIECE, Duel.Cote.FACE)) >= 1800);
        assertEquals(1800, images.getLast().angle(), 1e-9);
        assertEquals(1980, Piece.chemin(PIECE, Duel.Cote.FACE, Duel.Cote.PILE, VOL).getLast().angle(), 1e-9);
    }

    @Test
    void chaquePasTourneDeMoinsDe150Degres() {
        for (Duel.Cote sortie : Duel.Cote.values()) {
            List<Piece.Image> images = Piece.chemin(PIECE, Duel.Cote.PILE, sortie, VOL);
            double avant = Piece.angleRepos(PIECE, Duel.Cote.PILE);
            for (Piece.Image image : images) {
                assertTrue(Math.abs(image.angle() - avant) < 150, image.toString());
                avant = image.angle();
            }
        }
    }

    @Test
    void elleMonteJusquAuSommet() {
        List<Piece.Image> images = Piece.chemin(PIECE, Duel.Cote.FACE, Duel.Cote.PILE, VOL);
        double max = images.stream().mapToDouble(Piece.Image::hauteur).max().orElseThrow();
        assertEquals(16, max, 1e-9);
        for (Piece.Image image : images) {
            int arrivee = image.tick() - 6 + image.interpolationTicks();
            if (arrivee >= 10 && arrivee <= 46) {
                assertEquals(16, image.hauteur(), 1e-9, "en haut à " + arrivee);
            }
            if (arrivee < 10 && arrivee > 0) {
                assertTrue(image.hauteur() < 16 && image.hauteur() > 0);
            }
        }
    }

    @Test
    void trenteImagesLaDerniereArriveALaDuree() {
        List<Piece.Image> images = Piece.chemin(PIECE, Duel.Cote.FACE, Duel.Cote.PILE, VOL);
        assertEquals(30, images.size());
        Piece.Image derniere = images.getLast();
        assertEquals(66, derniere.tick() + derniere.interpolationTicks());
        assertEquals(66, Piece.duree(PIECE, VOL));
        assertEquals(0.8, images.get(28).hauteur(), 1e-9, "le rebond");
        for (int i = 1; i < images.size(); i++) {
            Piece.Image avant = images.get(i - 1);
            assertEquals(avant.tick() + avant.interpolationTicks(), images.get(i).tick(), "pas de trou entre deux images");
        }
    }

    @Test
    void sansRebondLaPieceSePoseALaFinDuVol() {
        Settings.Vol sansRebond = new Settings.Vol(10, 36, 10, 0, 0.8, 5, 2);
        List<Piece.Image> images = Piece.chemin(PIECE, Duel.Cote.FACE, Duel.Cote.PILE, sansRebond);
        Piece.Image derniere = images.getLast();
        assertEquals(62, derniere.tick() + derniere.interpolationTicks());
        assertEquals(62, Piece.duree(PIECE, sansRebond));
        assertEquals(28, images.size());
        assertEquals(0, derniere.hauteur(), 1e-9);
        assertTrue(images.stream().noneMatch(i -> i.tick() >= 62));
    }

    private static void assertVecteur(float x, float y, float z, Vector3f lu, String quoi) {
        assertEquals(x, lu.x, 1e-6, quoi);
        assertEquals(y, lu.y, 1e-6, quoi);
        assertEquals(z, lu.z, 1e-6, quoi);
    }

    @Test
    void auReposLaTransformationEstCelleDuModele() {
        Transformation t = Piece.transformation(PIECE, 0, 0, 0);
        assertVecteur(0, 0.96f, 0, t.getTranslation(), "translation du fichier .casino.json");
        assertEquals(0, t.getLeftRotation().x, 1e-6);
        assertEquals(1, t.getLeftRotation().y, 1e-6);
        assertEquals(0, t.getLeftRotation().z, 1e-6);
        assertEquals(0, t.getLeftRotation().w, 1e-6);
        assertVecteur(0.9f, 0.12f, 0.9f, t.getScale(), "échelle");
        assertEquals(1, t.getRightRotation().w, 1e-6);
    }

    @Test
    void coteFaceRetourneEstLaRotationDeReposFoisUnDemiTour() {
        Transformation t = Piece.transformation(PIECE, 0, 180, 0);
        Quaternionf attendu = new Quaternionf().rotationAxis((float) Math.PI, -1, 0, 0).mul(new Quaternionf(0, 1, 0, 0));
        Quaternionf lu = t.getLeftRotation();
        // un quaternion et son opposé disent la même rotation
        double signe = Math.signum(attendu.x * lu.x + attendu.y * lu.y + attendu.z * lu.z + attendu.w * lu.w);
        assertEquals(attendu.x * signe, lu.x, 1e-6);
        assertEquals(attendu.y * signe, lu.y, 1e-6);
        assertEquals(attendu.z * signe, lu.z, 1e-6);
        assertEquals(attendu.w * signe, lu.w, 1e-6);
        // la tête pend sous sa translation : retournée, elle pend de l'autre côté, son centre reste à 0,93
        assertVecteur(0, 0.93f - 0.03f, 0, t.getTranslation(), "centre + (0, -0,03, 0)");
        // le centre de la pièce, lui, ne bouge pas quand elle se retourne : translation - R(0, 0,03, 0) = centre
        Vector3f centre = new Vector3f(t.getTranslation()).sub(lu.transform(new Vector3f(0, 0.03f, 0)));
        assertVecteur(0, 0.93f, 0, centre, "centre de la pièce");
    }

    @Test
    void laPieceMonteAvecSaHauteur() {
        Transformation haut = Piece.transformation(PIECE, 16, 0, 0);
        assertEquals(0.96f + 1f, haut.getTranslation().y, 1e-6);
    }

    @Test
    void laPieceTourneAvecLaTable() {
        Transformation zero = Piece.transformation(PIECE, 5, 100, 0);
        Transformation tourne = Piece.transformation(PIECE, 5, 100, 90);
        Quaternionf lacet = new Quaternionf().rotationY((float) -Math.toRadians(90));
        Vector3f translation = lacet.transform(new Vector3f(zero.getTranslation()));
        assertVecteur(translation.x, translation.y, translation.z, tourne.getTranslation(), "translation tournée");
        Quaternionf attendue = new Quaternionf(lacet).mul(zero.getLeftRotation());
        Quaternionf lue = tourne.getLeftRotation();
        double signe = Math.signum(attendue.x * lue.x + attendue.y * lue.y + attendue.z * lue.z + attendue.w * lue.w);
        assertEquals(attendue.x * signe, lue.x, 1e-6);
        assertEquals(attendue.y * signe, lue.y, 1e-6);
        assertEquals(attendue.z * signe, lue.z, 1e-6);
        assertEquals(attendue.w * signe, lue.w, 1e-6);
        assertVecteur(0.9f, 0.12f, 0.9f, tourne.getScale(), "l'échelle ne tourne pas");
        assertFalse(tourne.getTranslation().equals(zero.getTranslation()) && Math.abs(zero.getTranslation().x) > 1e-3);
        // le même vecteur que celui de Reperes.versMonde pour le centre de la pièce
        Vecteur monde = org.Cry_Legende.sHCasino.machines.Reperes.versMonde(new Vecteur(0, 14.88, 0), 90);
        assertEquals(monde.x(), new Vector3f(tourne.getTranslation()).sub(lacet.transform(
                new Quaternionf(zero.getLeftRotation()).transform(new Vector3f(0, 0.03f, 0)))).x, 1e-3);
    }

    // --- la pièce qui flotte en attendant un adversaire ------------------------------------------------------------------

    /** Les réglages livrés : 3 pixels, un tour en 40 ticks, une image tous les 10 ticks. */
    static final Settings.PieceEnAttente ATTENTE = new Settings.PieceEnAttente(true, 3, 40, 10);

    /** La montée : la pièce prend sa hauteur en montrant le côté de celui qui défie, en un glissement d'un pas. */
    @Test
    void laPieceMonteEnMontrantLeCoteDeCeluiQuiDefie() {
        for (Duel.Cote cote : Duel.Cote.values()) {
            Piece.Image montee = Piece.imageAttente(PIECE, ATTENTE, cote, 0);
            assertEquals(0, montee.tick());
            assertEquals(3, montee.hauteur());
            assertEquals(Piece.angleRepos(PIECE, cote), montee.angle(), 1e-9, cote.name());
            assertEquals(10, montee.interpolationTicks());
        }
    }

    /** Chaque image tourne la pièce de 360 × pas ÷ tour degrés, sous les 150 degrés du client, et un tour entier prend tour-ticks. */
    @Test
    void laPieceTourneLentementAutourDeSonAxe() {
        for (Duel.Cote cote : Duel.Cote.values()) {
            for (int k = 0; k < 12; k++) {
                Piece.Image avant = Piece.imageAttente(PIECE, ATTENTE, cote, k);
                Piece.Image apres = Piece.imageAttente(PIECE, ATTENTE, cote, k + 1);
                assertEquals(90, apres.angle() - avant.angle(), 1e-9);
                assertTrue(apres.angle() - avant.angle() < 150);
                assertEquals(10, apres.tick() - avant.tick());
                assertEquals(3, apres.hauteur(), "elle ne redescend pas");
            }
            assertEquals(360, Piece.imageAttente(PIECE, ATTENTE, cote, 4).angle() - Piece.imageAttente(PIECE, ATTENTE, cote, 0).angle(), 1e-9,
                    "quatre images de 10 ticks : un tour entier en 40 ticks");
            assertEquals(40, Piece.imageAttente(PIECE, ATTENTE, cote, 4).tick());
        }
        Settings.PieceEnAttente fine = new Settings.PieceEnAttente(true, 1.5, 60, 5);
        assertEquals(30, Piece.imageAttente(PIECE, fine, Duel.Cote.FACE, 1).angle(), 1e-9);
        assertEquals(5, Piece.imageAttente(PIECE, fine, Duel.Cote.FACE, 1).interpolationTicks());
        assertEquals(1.5, Piece.imageAttente(PIECE, fine, Duel.Cote.FACE, 7).hauteur());
    }

    /** Elle monte de sa hauteur sans glisser de côté : la transformation de la montée est celle du repos, 3 pixels plus haut. */
    @Test
    void laPieceFlotteAuDessusDeSaPose() {
        for (Duel.Cote cote : Duel.Cote.values()) {
            Piece.Image montee = Piece.imageAttente(PIECE, ATTENTE, cote, 0);
            Transformation haut = Piece.transformation(PIECE, montee.hauteur(), montee.angle(), 0);
            Transformation repos = Piece.transformation(PIECE, 0, Piece.angleRepos(PIECE, cote), 0);
            assertEquals(repos.getTranslation().x(), haut.getTranslation().x(), 1e-6f);
            assertEquals(repos.getTranslation().y() + 3f / 16, haut.getTranslation().y(), 1e-6f);
            assertEquals(repos.getTranslation().z(), haut.getTranslation().z(), 1e-6f);
            assertEquals(0, repos.getLeftRotation().angle() - haut.getLeftRotation().angle(), 1e-5f);
        }
    }

    /** Le retour : un seul glissement à la hauteur 0, côté montré vers le haut, pas après pas. */
    @Test
    void laPieceRevientSurSaPoseEnUneImage() {
        for (Duel.Cote montre : Duel.Cote.values()) {
            Piece.Image repos = Piece.imageRepos(PIECE, ATTENTE, montre);
            assertEquals(0, repos.hauteur());
            assertEquals(Piece.angleRepos(PIECE, montre), repos.angle(), 1e-9);
            assertEquals(10, repos.interpolationTicks());
            Transformation pose = Piece.transformation(PIECE, repos.hauteur(), repos.angle(), 0);
            Transformation avant = Piece.transformation(PIECE, 0, Piece.angleRepos(PIECE, montre), 0);
            assertEquals(avant.getTranslation().y(), pose.getTranslation().y(), 1e-6f, "la pose, comme avant l'attente");
        }
    }
}
