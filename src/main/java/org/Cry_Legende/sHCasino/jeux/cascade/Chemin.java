package org.Cry_Legende.sHCasino.jeux.cascade;

/**
 * Les règles du chemin de la bille de la Cascade, sans profil ni serveur : huit rebonds, chacun à gauche ou à droite à pile ou
 * face, neuf bacs. « Gauche » et « droite » sont ceux du joueur qui regarde la machine ; le bac 0 est le premier à sa gauche.
 * La bille qui part du picot central de la rangée 0 est déviée à chaque rangée d'un demi-pas vers la gauche ou la droite, et
 * tombe dans le bac dont le rang est le nombre de ses rebonds vers la droite. Chaque chemin a donc une chance sur 256, et le
 * bac k en a C(8, k) sur 256.
 */
public final class Chemin {

    /** Rangées de picots, donc rebonds d'une bille. */
    public static final int RANGEES = 8;
    /** Bacs d'arrivée : un de plus que de rangées. */
    public static final int BACS = RANGEES + 1;
    /** Chemins possibles : deux issues par rebond. */
    public static final int CHEMINS = 1 << RANGEES;

    private static final int[] COEFFICIENTS = coefficients();

    private Chemin() {
    }

    private static int[] coefficients() {
        int[] c = new int[BACS];
        c[0] = 1;
        for (int ligne = 1; ligne <= RANGEES; ligne++) {
            for (int k = ligne; k >= 1; k--) {
                c[k] += c[k - 1];
            }
        }
        return c;
    }

    /** Le nombre de chemins qui finissent dans ce bac, C(8, bac) : 1, 8, 28, 56, 70, 56, 28, 8, 1. */
    public static int chemins(int bac) {
        verifierBac(bac);
        return COEFFICIENTS[bac];
    }

    /** Le bac où tombe un chemin : son nombre de rebonds vers la droite. Un chemin compte huit rebonds. */
    public static int bac(boolean[] droites) {
        if (droites.length != RANGEES) {
            throw new IllegalArgumentException("un chemin compte " + RANGEES + " rebonds (" + droites.length + " donnés)");
        }
        return droitesApres(droites, RANGEES);
    }

    /** Combien des {@code rebonds} premiers rebonds de ce chemin vont vers la droite. */
    public static int droitesApres(boolean[] droites, int rebonds) {
        if (rebonds < 0 || rebonds > droites.length) {
            throw new IllegalArgumentException("il n'y a pas " + rebonds + " rebonds dans ce chemin de " + droites.length);
        }
        int n = 0;
        for (int i = 0; i < rebonds; i++) {
            if (droites[i]) {
                n++;
            }
        }
        return n;
    }

    /**
     * Où se tient la bille après {@code rebonds} rebonds, en demi-pas depuis le centre, vers la gauche du joueur quand c'est
     * positif : rebonds à gauche moins rebonds à droite. À huit rebonds, c'est la place du bac (4 - bac) × 2.
     */
    public static int demiPas(boolean[] droites, int rebonds) {
        return rebonds - 2 * droitesApres(droites, rebonds);
    }

    /**
     * Les bacs que la bille peut encore atteindre quand elle a fait {@code rebonds} rebonds dont {@code droites} vers la droite :
     * du bac {@code droites} (tout le reste à gauche) au bac {@code droites} plus les rebonds qui restent (tout à droite).
     *
     * @return {premier bac, dernier bac}
     */
    public static int[] bacsAtteignables(int droites, int rebonds) {
        if (rebonds < 0 || rebonds > RANGEES || droites < 0 || droites > rebonds) {
            throw new IllegalArgumentException(droites + " rebonds à droite sur " + rebonds + " ne se peut pas");
        }
        return new int[]{droites, droites + RANGEES - rebonds};
    }

    /**
     * Le plus gros gain, en centièmes de la mise, que la bille peut encore atteindre quand elle a fait {@code rebonds} rebonds
     * dont {@code droites} vers la droite : le plus grand multiplicateur des bacs qu'il lui reste à atteindre. À huit rebonds,
     * c'est celui de son bac.
     */
    public static int potentiel(ProfilCascade profil, int droites, int rebonds) {
        int[] atteignables = bacsAtteignables(droites, rebonds);
        int meilleur = 0;
        for (int bac = atteignables[0]; bac <= atteignables[1]; bac++) {
            meilleur = Math.max(meilleur, profil.multiplicateurCentiemes(bac));
        }
        return meilleur;
    }

    /** Le potentiel de la bille d'un chemin juste après son {@code rebonds}-ième rebond. */
    public static int potentiel(ProfilCascade profil, boolean[] droites, int rebonds) {
        return potentiel(profil, droitesApres(droites, rebonds), rebonds);
    }

    static void verifierBac(int bac) {
        if (bac < 0 || bac >= BACS) {
            throw new IllegalArgumentException("le bac " + bac + " n'existe pas (de 0 à " + (BACS - 1) + ")");
        }
    }
}
