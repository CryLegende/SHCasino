package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.duel.Duel;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Le chemin de la pièce d'un Pile ou Face, et la transformation de son affichage, sans rien du serveur : de quoi calculer
 * et tester le vol. La pièce part du plateau quand l'animation le fait sauter, monte, tourne en haut, retombe, rebondit un peu
 * et se pose sur le côté tiré. Le client glisse d'une image à la suivante : chaque image dit où la pièce sera à son arrivée.
 */
public final class Piece {

    private Piece() {
    }

    /**
     * Une image de la pièce. Envoyée au tick {@code tick} après l'acceptation, le client glisse ensuite pendant
     * {@code interpolationTicks} jusqu'à : son centre {@code hauteur} pixels au-dessus de son centre au repos, tournée de
     * {@code angle} degrés autour de l'axe du modèle à partir de sa rotation de repos.
     */
    public record Image(int tick, double hauteur, double angle, int interpolationTicks) {
    }

    /** 0 quand {@code cote} est le dessus du modèle, 180 sinon. */
    public static double angleRepos(Modele.PieceDessinee piece, Duel.Cote cote) {
        return cote.id().equals(piece.dessus()) ? 0 : 180;
    }

    /** Ticks de l'acceptation à la dernière arrivée : le départ de la pièce, son vol et son rebond. */
    public static int duree(Modele.PieceDessinee piece, Settings.Vol vol) {
        return piece.lancementTicks() + vol.enLAir() + vol.rebondTicks();
    }

    /**
     * Le vol de {@code depart} (le côté vers le haut au repos) à {@code sortie}. La première image part à
     * {@code lancementTicks} (le plateau saute), les suivantes tous les {@code vol.pasTicks}, la dernière du vol arrive à la
     * hauteur 0 exactement à {@code lancementTicks + enLAir} ; puis, quand {@code rebondTicks} vaut au moins 2, deux images
     * de rebond (jusqu'à {@code rebond}, puis à 0, chacune la moitié du rebond). La dernière image arrive à
     * {@link #duree}, son angle égal à l'angle de repos de {@code sortie} modulo 360.
     */
    public static List<Image> chemin(Modele.PieceDessinee piece, Duel.Cote depart, Duel.Cote sortie, Settings.Vol vol) {
        double total = vol.tours() * 360.0 + (depart != sortie ? 180 : 0);
        double depart0 = angleRepos(piece, depart);
        int lancement = piece.lancementTicks();
        int enLAir = vol.enLAir();
        int pas = Math.max(1, vol.pasTicks());
        List<Image> images = new ArrayList<>();
        for (int debut = 0; debut < enLAir; debut += pas) {
            int arrivee = Math.min(debut + pas, enLAir);
            images.add(new Image(lancement + debut, hauteur(piece.hauteurVol(), vol, arrivee), depart0 + total * arrivee / enLAir,
                    arrivee - debut));
        }
        double angleFinal = depart0 + total;
        int rebond = vol.rebondTicks();
        if (rebond >= 2) {
            int moitie = rebond / 2;
            images.add(new Image(lancement + enLAir, vol.rebond(), angleFinal, moitie));
            images.add(new Image(lancement + enLAir + moitie, 0, angleFinal, rebond - moitie));
        } else if (rebond == 1) {
            images.add(new Image(lancement + enLAir, 0, angleFinal, 1));
        }
        return List.copyOf(images);
    }

    /**
     * L'image numéro {@code k} de la pièce qui flotte en attendant un adversaire, envoyée au tick {@code k × pas-ticks} après
     * son ouverture. L'image 0 est la montée : la pièce prend sa hauteur de flottement en montrant {@code cote} (le côté de
     * celui qui défie) ; quand elle montrait l'autre côté, la montée la retourne d'un demi-tour. Chaque image suivante tourne de
     * {@code 360 × pas-ticks ÷ tour-ticks} degrés de plus autour de l'axe du modèle (un tour entier tous les
     * {@code tour-ticks}), et le client glisse de l'une à l'autre en {@code pas-ticks}.
     */
    public static Image imageAttente(Modele.PieceDessinee piece, Settings.PieceEnAttente attente, Duel.Cote cote, int k) {
        int pas = Math.max(1, attente.pasTicks());
        return new Image(k * pas, attente.hauteur(), angleRepos(piece, cote) + 360.0 * k * pas / attente.tourTicks(), pas);
    }

    /**
     * L'image qui ramène la pièce qui flottait sur sa pose, côté {@code montre} vers le haut : un seul glissement de
     * {@code pas-ticks}, par le plus court chemin (le client interpole de la position où elle est).
     */
    public static Image imageRepos(Modele.PieceDessinee piece, Settings.PieceEnAttente attente, Duel.Cote montre) {
        return new Image(0, 0, angleRepos(piece, montre), Math.max(1, attente.pasTicks()));
    }

    /**
     * La hauteur à {@code tau} ticks du départ du vol : une montée qui ralentit, la pièce en haut pendant le suspens, une
     * chute qui accélère jusqu'à 0.
     */
    private static double hauteur(double sommet, Settings.Vol vol, int tau) {
        int montee = vol.monteeTicks();
        int suspens = vol.suspensTicks();
        int chute = vol.chuteTicks();
        if (tau <= montee) {
            double reste = 1 - (double) tau / montee;
            return sommet * (1 - reste * reste);
        }
        if (tau <= montee + suspens) {
            return sommet;
        }
        double avance = (double) (tau - montee - suspens) / chute;
        return Math.max(0, sommet * (1 - avance * avance));
    }

    /**
     * La transformation de l'affichage de la pièce, posé au centre du sol du bloc, lacet 0. Dans le repère du fichier BDC
     * (x et z de signe contraire à ceux des repères en pixels, divisés par 16) : R = rotation de {@code angle} degrés autour de
     * l'axe du modèle, après la rotation de repos ; la translation est le centre de la pièce (monté de {@code hauteur}
     * pixels) plus R appliquée au décalage {@code echelle.y / 4} (la tête pend sous sa translation). Rotation et translation
     * sont ensuite tournées de {@code rotationY(-lacet)}, comme {@link org.Cry_Legende.sHCasino.machines.Reperes#versMonde}.
     */
    public static Transformation transformation(Modele.PieceDessinee piece, double hauteur, double angle, double lacet) {
        Vector3f axe = new Vector3f((float) -piece.axe().x(), (float) piece.axe().y(), (float) -piece.axe().z()).normalize();
        Modele.Rotation r = piece.repos();
        Quaternionf rotation = new Quaternionf().rotationAxis((float) Math.toRadians(angle), axe)
                .mul(new Quaternionf((float) r.x(), (float) r.y(), (float) r.z(), (float) r.w()));
        Vector3f centre = new Vector3f((float) (-piece.centre().x() / 16), (float) ((piece.centre().y() + hauteur) / 16),
                (float) (-piece.centre().z() / 16));
        Vector3f translation = rotation.transform(new Vector3f(0, (float) (piece.echelle().y() / 4), 0)).add(centre);
        Quaternionf lacetMonde = new Quaternionf().rotationY((float) -Math.toRadians(lacet));
        lacetMonde.transform(translation);
        Quaternionf gauche = new Quaternionf(lacetMonde).mul(rotation);
        return new Transformation(translation, gauche, new Vector3f((float) piece.echelle().x(), (float) piece.echelle().y(),
                (float) piece.echelle().z()), new Quaternionf());
    }
}
