package org.Cry_Legende.sHCasino.jeux.cascade;

import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.Cry_Legende.sHCasino.jeux.ProfilJeu;
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.Cry_Legende.sHCasino.machines.Modeles;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;

/**
 * Un profil de Cascade : ce que paie chacun des neuf bacs, en centièmes de la mise (150 = une mise et demie). Les gains sont
 * symétriques, le bac 0 vaut le bac 8 : un profil s'écrit avec cinq valeurs, du bord vers le centre. La bille a huit rebonds
 * à pile ou face, donc le bac k a C(8, k) chances sur 256.
 *
 * <p>Le retour au joueur est calculé exactement, en entiers : il vaut la somme des chances sur 256 de chaque bac fois son
 * gain, en pourcent des mises. Un profil hors de {@code retour.minimum} / {@code retour.maximum} n'existe pas. Un profil est
 * immuable et se partage entre les fils.
 */
public final class ProfilCascade implements ProfilJeu<ResultatCascade> {

    /** Valeurs écrites d'un profil : du bord (bacs 0 et 8) au centre (bac 4). */
    public static final int VALEURS = Chemin.BACS / 2 + 1;

    private final String id;
    private final String nom;
    private final int[] multiplicateurs;
    private final BigInteger total;
    private final int multiplicateurMax;

    private ProfilCascade(String id, String nom, int[] multiplicateurs, BigInteger total) {
        this.id = id;
        this.nom = nom;
        this.multiplicateurs = multiplicateurs;
        this.total = total;
        int max = 0;
        for (int m : multiplicateurs) {
            max = Math.max(max, m);
        }
        this.multiplicateurMax = max;
    }

    /**
     * Construit un profil ; refuse, en nommant le profil, des gains incohérents, ou un retour hors de {@code retourMin} /
     * {@code retourMax} (en pourcent des mises).
     *
     * @param bordVersCentre les gains en centièmes de la mise : bacs 0 et 8, bacs 1 et 7, bacs 2 et 6, bacs 3 et 5, bac 4
     */
    public static ProfilCascade creer(String id, String nom, int[] bordVersCentre, BigDecimal retourMin, BigDecimal retourMax)
            throws ProfilInvalide {
        if (bordVersCentre.length != VALEURS) {
            throw new ProfilInvalide(id, "il faut " + VALEURS + " gains, du bord vers le centre (" + bordVersCentre.length
                    + " donnés)");
        }
        for (int i = 0; i < VALEURS; i++) {
            if (bordVersCentre[i] < 0) {
                throw new ProfilInvalide(id, "le gain du bac " + (i + 1) + " est négatif ("
                        + ProfilJeu.ecrireMultiplicateur(bordVersCentre[i]) + ")");
            }
        }
        int[] tous = new int[Chemin.BACS];
        for (int bac = 0; bac < Chemin.BACS; bac++) {
            tous[bac] = bordVersCentre[Math.min(bac, Chemin.BACS - 1 - bac)];
        }
        // N = somme, sur les bacs, de (chemins du bac) x gain : le retour en pourcent des mises vaut N / 256
        BigInteger n = BigInteger.ZERO;
        for (int bac = 0; bac < Chemin.BACS; bac++) {
            n = n.add(BigInteger.valueOf(Chemin.chemins(bac)).multiply(BigInteger.valueOf(tous[bac])));
        }
        BigDecimal retour = retourExact(n);
        if (retour.compareTo(retourMax) > 0) {
            throw new ProfilInvalide(id, "son retour de " + ProfilInvalide.nombre(retour) + " % dépasse le maximum de "
                    + ProfilInvalide.nombre(retourMax) + " % (retour.maximum de config.yml)");
        }
        if (retour.compareTo(retourMin) < 0) {
            throw new ProfilInvalide(id, "son retour de " + ProfilInvalide.nombre(retour) + " % est sous le minimum de "
                    + ProfilInvalide.nombre(retourMin) + " % (retour.minimum de config.yml)");
        }
        return new ProfilCascade(id, nom, tous, n);
    }

    /** N / 256, exact : 256 est une puissance de 2, l'écriture décimale s'arrête. */
    private static BigDecimal retourExact(BigInteger n) {
        return new BigDecimal(n).divide(BigDecimal.valueOf(Chemin.CHEMINS));
    }

    @Override
    public String id() {
        return this.id;
    }

    @Override
    public String nom() {
        return this.nom;
    }

    @Override
    public String jeu() {
        return Modeles.CASCADE;
    }

    /** Le gain du bac (de 0 à 8), en centièmes de la mise. */
    public int multiplicateurCentiemes(int bac) {
        Chemin.verifierBac(bac);
        return this.multiplicateurs[bac];
    }

    /** Les gains des neuf bacs, de gauche à droite du joueur, en centièmes de la mise. */
    public List<Integer> multiplicateurs() {
        List<Integer> liste = new ArrayList<>(Chemin.BACS);
        for (int m : this.multiplicateurs) {
            liste.add(m);
        }
        return List.copyOf(liste);
    }

    @Override
    public int multiplicateurMaxCentiemes() {
        return this.multiplicateurMax;
    }

    /** La chance que la bille tombe dans ce bac, de 0 à 1 : C(8, bac) sur 256. */
    public double chance(int bac) {
        return (double) Chemin.chemins(bac) / Chemin.CHEMINS;
    }

    /** Part des mises rendue aux joueurs en moyenne, en pourcent, exacte (95,15625). */
    public BigDecimal retourPourcent() {
        return retourExact(this.total);
    }

    /** Part des mises rendue aux joueurs en moyenne, de 0 à 1 (0,9515625 = 95,15625 %). */
    public double retour() {
        return retourPourcent().movePointLeft(2).doubleValue();
    }

    /** Chance qu'une partie rende au moins la mise (un gain d'au moins ×1), de 0 à 1. */
    public double chanceGain() {
        int chemins = 0;
        for (int bac = 0; bac < Chemin.BACS; bac++) {
            if (this.multiplicateurs[bac] >= 100) {
                chemins += Chemin.chemins(bac);
            }
        }
        return (double) chemins / Chemin.CHEMINS;
    }

    /** Tire une partie : huit rebonds à pile ou face, puis le bac où la bille tombe et son gain. */
    @Override
    public ResultatCascade tirer(Tirage tirage) {
        boolean[] droites = new boolean[Chemin.RANGEES];
        for (int i = 0; i < droites.length; i++) {
            droites[i] = tirage.entier(2) == 1;
        }
        int bac = Chemin.bac(droites);
        return new ResultatCascade(droites, bac, this.multiplicateurs[bac]);
    }

    /** « cascade:3 » : le bac où la bille est tombée. */
    @Override
    public String ecrire(ResultatCascade resultat) {
        return resultat.combinaison();
    }
}
