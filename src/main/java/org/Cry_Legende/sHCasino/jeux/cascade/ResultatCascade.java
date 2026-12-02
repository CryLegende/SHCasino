package org.Cry_Legende.sHCasino.jeux.cascade;

import org.Cry_Legende.sHCasino.jeux.ResultatJeu;

/**
 * Une partie de Cascade tirée : les huit rebonds de la bille (vrai = vers la droite du joueur), le bac où elle tombe (de 0, le
 * premier à gauche, à 8) et le gain de ce bac en centièmes de la mise. Le chemin n'est que l'animation : seul le bac compte
 * pour le gain.
 */
public record ResultatCascade(boolean[] droites, int bac, int multiplicateurCentiemes) implements ResultatJeu {

    public ResultatCascade {
        droites = droites.clone();
        if (Chemin.bac(droites) != bac) {
            throw new IllegalArgumentException("un chemin de " + Chemin.bac(droites) + " rebonds à droite ne tombe pas dans le bac " + bac);
        }
    }

    @Override
    public boolean[] droites() {
        return this.droites.clone();
    }

    /** « cascade:3 » : le numéro du bac, de 1 (le premier à gauche du joueur) à 9. */
    @Override
    public String combinaison() {
        return "cascade:" + (this.bac + 1);
    }
}
