package org.Cry_Legende.sHCasino.machines;

/** Un point ou une direction, en pixels du modèle ou en blocs du monde selon l'usage. Immuable. */
public record Vecteur(double x, double y, double z) {

    public Vecteur plus(Vecteur v) {
        return new Vecteur(x + v.x, y + v.y, z + v.z);
    }

    public Vecteur moins(Vecteur v) {
        return new Vecteur(x - v.x, y - v.y, z - v.z);
    }

    public Vecteur fois(double k) {
        return new Vecteur(x * k, y * k, z * k);
    }

    public double longueur() {
        return Math.sqrt(x * x + y * y + z * z);
    }

    /** Le même vecteur ramené à une longueur de 1 ; un vecteur nul n'a pas de direction et est refusé. */
    public Vecteur unitaire() {
        double l = longueur();
        if (!(l > 0)) {
            throw new IllegalArgumentException("un vecteur nul n'a pas de direction");
        }
        return fois(1 / l);
    }
}
