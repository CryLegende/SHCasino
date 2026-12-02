package org.Cry_Legende.sHCasino.machines;

import java.util.List;

/**
 * Ce que SHCasino sait d'un modèle BDC qui est un jeu (modeles.yml). Repères en pixels du modèle. Immuable.
 *
 * @param id                  nom du modèle BDC (le nom de son fichier dans custom-blocks)
 * @param jeu                 le jeu du modèle, un des {@link Modeles#JEUX}
 * @param animation           animation du fichier BDC lancée à chaque partie
 * @param dureeAnimationTicks durée de cette animation, en ticks
 * @param etiquetteHauteur    hauteur de l'étiquette au-dessus du sol de la machine, en blocs
 * @param rouleaux            les trois fenêtres d'une machine à sous, de gauche à droite ; vide pour une roulette
 * @param roue                la roue peinte d'une roulette ; null pour une machine à sous
 * @param bille               la bille d'une roulette ; null pour une machine à sous
 * @param piece               la pièce d'un Pile ou Face ; null pour les autres jeux
 * @param bac                 d'où sortent les pièces d'un gain d'une machine à sous ; null quand le modèle n'en écrit pas
 *                            (elles sortent alors devant la machine, sous ses rouleaux)
 * @param animationsFete      l'animation BDC que la fête d'une partie gagnée joue sur le modèle, par palier de fete.paliers ;
 *                            un palier absent ne joue rien sur le modèle
 * @param animationsTension   l'animation BDC que la tension joue sur le modèle, par palier de tension.paliers
 */
public record Modele(String id, String jeu, String animation, int dureeAnimationTicks, double etiquetteHauteur,
                     List<FenetreRouleau> rouleaux, RoueDessinee roue, BilleDessinee bille, PieceDessinee piece, Vecteur bac,
                     java.util.Map<String, String> animationsFete, java.util.Map<String, String> animationsTension) {

    public Modele {
        rouleaux = List.copyOf(rouleaux);
        animationsFete = animationsFete == null ? java.util.Map.of() : java.util.Map.copyOf(animationsFete);
        animationsTension = animationsTension == null ? java.util.Map.of() : java.util.Map.copyOf(animationsTension);
    }

    /** Un modèle sans animation de fête ni de tension. */
    public Modele(String id, String jeu, String animation, int dureeAnimationTicks, double etiquetteHauteur,
                  List<FenetreRouleau> rouleaux, RoueDessinee roue, BilleDessinee bille, PieceDessinee piece, Vecteur bac) {
        this(id, jeu, animation, dureeAnimationTicks, etiquetteHauteur, rouleaux, roue, bille, piece, bac, null, null);
    }

    /** Un modèle sans bac. */
    public Modele(String id, String jeu, String animation, int dureeAnimationTicks, double etiquetteHauteur,
                  List<FenetreRouleau> rouleaux, RoueDessinee roue, BilleDessinee bille, PieceDessinee piece) {
        this(id, jeu, animation, dureeAnimationTicks, etiquetteHauteur, rouleaux, roue, bille, piece, null, null, null);
    }

    /** Un modèle sans pièce (machine à sous, roulette). */
    public Modele(String id, String jeu, String animation, int dureeAnimationTicks, double etiquetteHauteur,
                  List<FenetreRouleau> rouleaux, RoueDessinee roue, BilleDessinee bille) {
        this(id, jeu, animation, dureeAnimationTicks, etiquetteHauteur, rouleaux, roue, bille, null, null, null, null);
    }

    /** La fenêtre d'un rouleau : son centre et sa taille. */
    public record FenetreRouleau(Vecteur centre, double largeur, double hauteur) {
    }

    /**
     * La roue peinte : centre de son dessus, axe de rotation (longueur 1), directions des angles 0 et 90 dans son plan,
     * numéros des cases dans l'ordre de la roue de l'angle 0 vers l'angle 90.
     */
    public record RoueDessinee(Vecteur centre, Vecteur axe, Vecteur angle0, Vecteur angle90, List<String> cases,
                               double anglePremiereCase, boolean rotationInverse) {

        public RoueDessinee {
            cases = List.copyOf(cases);
        }

        /** Angle du centre de la case de ce numéro, en degrés depuis l'angle 0 ; refusé si la roue ne l'a pas. */
        public double angleDe(String numero) {
            int rang = cases.indexOf(numero);
            if (rang < 0) {
                throw new IllegalArgumentException("la roue n'a pas de case « " + numero + " »");
            }
            return anglePremiereCase + rang * 360.0 / cases.size();
        }
    }

    /** La bille que SHCasino dessine : sa taille, ses hauteurs au-dessus du dessus de la roue et ses deux rayons. */
    public record BilleDessinee(double taille, double hauteur, double hauteurPiste, double rayonPiste, double rayonCase) {
    }

    /** Une rotation, un quaternion unitaire (x, y, z, w). */
    public record Rotation(double x, double y, double z, double w) {
    }

    /**
     * La pièce que SHCasino dessine au-dessus d'une table de Pile ou Face (elle n'est pas dans le fichier BDC). Centre, échelle
     * et axe en pixels du modèle comme les autres repères ; le repos dans le repère du fichier BDC (blocs, avant le lacet de
     * pose), tel que casino_pile_ou_face.casino.json le donne.
     *
     * @param texture        valeur de texture de la tête peinte (compte SHSkins)
     * @param centre         centre de la pièce posée à plat sur le plateau à ressort (pixels)
     * @param echelle        échelle de la tête (1 = une tête d'un demi-bloc) ; la tête pend sous sa translation de echelle.y / 4
     * @param repos          rotation gauche de la pièce posée, quaternion unitaire
     * @param dessus         « face » ou « pile » : le côté que montre le dessus avec {@code repos}
     * @param axe            axe autour duquel la pièce se retourne (pixels, longueur 1)
     * @param hauteurVol     hauteur du haut du vol au-dessus de {@code centre}, en pixels
     * @param lancementTicks instant de l'animation de clic où le plateau saute et où la pièce part, en ticks
     */
    public record PieceDessinee(String texture, Vecteur centre, Vecteur echelle, Rotation repos, String dessus, Vecteur axe,
                                double hauteurVol, int lancementTicks) {
    }
}
