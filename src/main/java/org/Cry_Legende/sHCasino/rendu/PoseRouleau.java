package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Reperes;
import org.Cry_Legende.sHCasino.machines.Vecteur;

/**
 * Où se tient le symbole d'un rouleau : au centre de sa fenêtre, un peu devant la façade, tourné comme la machine.
 *
 * @param x       position dans le monde, en blocs
 * @param y       position dans le monde, en blocs
 * @param z       position dans le monde, en blocs
 * @param yaw     lacet de la machine, en degrés
 * @param echelle taille de l'objet montré (1 = un bloc)
 */
public record PoseRouleau(double x, double y, double z, float yaw, float echelle) {

    /**
     * La pose du symbole de cette fenêtre : centre du bloc au sol, plus le centre de la fenêtre tourné de {@code lacet}, plus
     * {@code decollement} blocs devant la façade ; sa taille est la plus petite des deux côtés de la fenêtre (pixels / 16)
     * fois {@code remplissage}.
     */
    public static PoseRouleau de(CleBloc bloc, Modele.FenetreRouleau fenetre, double lacet, double decollement,
                                 double remplissage) {
        Vecteur centre = Reperes.versMonde(fenetre.centre(), lacet).plus(Reperes.devant(lacet).fois(decollement));
        double echelle = Math.min(fenetre.largeur(), fenetre.hauteur()) / 16 * remplissage;
        return new PoseRouleau(bloc.x() + 0.5 + centre.x(), bloc.y() + centre.y(), bloc.z() + 0.5 + centre.z(), (float) lacet,
                (float) echelle);
    }
}
