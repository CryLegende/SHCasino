package org.Cry_Legende.sHCasino.commandes;

import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Vecteur;

import java.util.Collection;
import java.util.Optional;

/**
 * La machine que quelqu'un regarde : parmi celles du même monde, la plus proche de son regard, dans une portée et à moins
 * d'une tolérance du rayon (une machine est plus large qu'un bloc). Calcul pur, sans serveur.
 */
public final class Visee {

    /** Distance la plus lointaine à laquelle une machine se vise, en blocs. */
    public static final double PORTEE = 8;
    /** Écart le plus grand entre le rayon du regard et le centre de la machine, en blocs. */
    public static final double TOLERANCE = 1.6;

    private Visee() {
    }

    /**
     * @param monde     monde de celui qui regarde
     * @param oeil      position de ses yeux
     * @param direction direction de son regard (pas besoin qu'elle soit de longueur 1, jamais nulle)
     */
    public static Optional<Machine> machine(String monde, Vecteur oeil, Vecteur direction, Collection<Machine> machines) {
        Vecteur sens = direction.unitaire();
        Machine meilleure = null;
        double ecartMeilleur = Double.MAX_VALUE;
        for (Machine m : machines) {
            if (!m.bloc().monde().equals(monde)) {
                continue;
            }
            Vecteur vers = new Vecteur(m.bloc().x() + 0.5, m.bloc().y() + 0.5, m.bloc().z() + 0.5).moins(oeil);
            double avance = vers.x() * sens.x() + vers.y() * sens.y() + vers.z() * sens.z();
            if (avance < 0 || avance > PORTEE) {
                continue;
            }
            double ecart = vers.moins(sens.fois(avance)).longueur();
            if (ecart <= TOLERANCE && ecart < ecartMeilleur) {
                meilleure = m;
                ecartMeilleur = ecart;
            }
        }
        return Optional.ofNullable(meilleure);
    }
}
