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
 */
public record Modele(String id, String jeu, String animation, int dureeAnimationTicks, double etiquetteHauteur,
                     List<FenetreRouleau> rouleaux, RoueDessinee roue, BilleDessinee bille) {

    public Modele {
        rouleaux = List.copyOf(rouleaux);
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
}
