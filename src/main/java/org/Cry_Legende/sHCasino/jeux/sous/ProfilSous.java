package org.Cry_Legende.sHCasino.jeux.sous;

import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.Cry_Legende.sHCasino.jeux.ProfilJeu;
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.Cry_Legende.sHCasino.machines.Modeles;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Un profil de machine à sous : trois rouleaux qui tirent chacun un symbole selon des poids, et deux sortes de gains.
 * Trois symboles pareils paient {@code trois-identiques} du symbole ; deux pareils sur les deux premiers rouleaux et un
 * autre sur le troisième paient {@code deux-premiers} du symbole. Les gains sont en centièmes de la mise (150 = une
 * mise et demie).
 *
 * <p>Le retour au joueur est calculé exactement sur les combinaisons de trois symboles, en entiers : un profil hors
 * de {@code retour.minimum} / {@code retour.maximum} n'existe pas. Un profil est immuable et se partage entre les fils.
 */
public final class ProfilSous implements ProfilJeu<ResultatSous> {

    private static final int ROULEAUX = 3;
    private static final BigDecimal CENT = BigDecimal.valueOf(100);
    private static final Comparator<LigneGain> TABLEAU = Comparator
            .comparingInt(LigneGain::multiplicateurCentiemes).reversed()
            .thenComparingDouble(LigneGain::chance)
            .thenComparing(LigneGain::combinaison);

    private final String id;
    private final String nom;
    private final List<Symbole> symboles;
    private final int[] cumul;
    private final int total;
    private final int[] trois;
    private final int[] deux;
    private final double retour;
    private final double chanceGain;
    private final int multiplicateurMax;
    private final List<LigneGain> lignes;

    private ProfilSous(String id, String nom, List<Symbole> symboles, int[] cumul, int[] trois, int[] deux,
                       double retour, double chanceGain, List<LigneGain> lignes) {
        this.id = id;
        this.nom = nom;
        this.symboles = symboles;
        this.cumul = cumul;
        this.total = cumul[cumul.length - 1];
        this.trois = trois;
        this.deux = deux;
        this.retour = retour;
        this.chanceGain = chanceGain;
        this.lignes = lignes;
        this.multiplicateurMax = lignes.stream().mapToInt(LigneGain::multiplicateurCentiemes).max().orElse(0);
    }

    /**
     * Construit un profil ; refuse, en nommant le profil, des poids ou des gains incohérents, ou un retour hors de
     * {@code retourMin} / {@code retourMax} (en pourcent des mises).
     *
     * @param poids                 poids de tirage de chaque symbole, dans l'ordre de {@code symboles}
     * @param troisCentiemes        gain de trois symboles pareils, en centièmes de mise, par symbole
     * @param deuxPremiersCentiemes gain de deux symboles pareils sur les deux premiers rouleaux, par symbole
     */
    public static ProfilSous creer(String id, String nom, List<Symbole> symboles, int[] poids, int[] troisCentiemes,
                                   int[] deuxPremiersCentiemes, BigDecimal retourMin, BigDecimal retourMax) throws ProfilInvalide {
        int n = symboles.size();
        if (n == 0) {
            throw new ProfilInvalide(id, "il n'y a aucun symbole");
        }
        Set<String> vus = new HashSet<>();
        for (Symbole s : symboles) {
            if (!vus.add(s.id())) {
                throw new ProfilInvalide(id, "le symbole « " + s.id() + " » est écrit deux fois");
            }
        }
        longueur(id, "poids", poids, n);
        longueur(id, "trois-identiques", troisCentiemes, n);
        longueur(id, "deux-premiers", deuxPremiersCentiemes, n);
        long somme = 0;
        for (int i = 0; i < n; i++) {
            if (poids[i] < 0) {
                throw new ProfilInvalide(id, "le poids de « " + symboles.get(i).id() + " » est négatif (" + poids[i] + ")");
            }
            somme += poids[i];
        }
        if (somme == 0) {
            throw new ProfilInvalide(id, "la somme des poids vaut 0, aucun symbole ne pourrait sortir");
        }
        if (somme > Integer.MAX_VALUE) {
            throw new ProfilInvalide(id, "la somme des poids dépasse " + Integer.MAX_VALUE);
        }
        for (int i = 0; i < n; i++) {
            negatif(id, "trois-identiques", symboles.get(i), troisCentiemes[i]);
            negatif(id, "deux-premiers", symboles.get(i), deuxPremiersCentiemes[i]);
        }

        // N = somme, sur les triplets de symboles, de (poids a x poids b x poids c) x gain : le retour en pourcent des mises
        // vaut N / total^3. Tout est en entiers, la comparaison aux bornes n'a aucune erreur d'arrondi.
        BigInteger pt = BigInteger.valueOf(somme);
        BigInteger cube = pt.pow(ROULEAUX);
        BigInteger n3 = BigInteger.ZERO;
        BigInteger gagnants = BigInteger.ZERO;
        List<LigneGain> lignes = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            BigInteger w = BigInteger.valueOf(poids[i]);
            BigInteger chanceTrois = w.pow(3);
            BigInteger chanceDeux = w.pow(2).multiply(pt.subtract(w));
            n3 = n3.add(chanceTrois.multiply(BigInteger.valueOf(troisCentiemes[i])))
                    .add(chanceDeux.multiply(BigInteger.valueOf(deuxPremiersCentiemes[i])));
            Symbole s = symboles.get(i);
            if (troisCentiemes[i] > 0 && chanceTrois.signum() > 0) {
                lignes.add(new LigneGain("trois:" + s.id(), List.of(s, s, s), troisCentiemes[i], fraction(chanceTrois, cube)));
                gagnants = gagnants.add(chanceTrois);
            }
            if (deuxPremiersCentiemes[i] > 0 && chanceDeux.signum() > 0) {
                lignes.add(new LigneGain("deux:" + s.id(), List.of(s, s), deuxPremiersCentiemes[i], fraction(chanceDeux, cube)));
                gagnants = gagnants.add(chanceDeux);
            }
        }
        BigDecimal n3Decimal = new BigDecimal(n3);
        BigDecimal cubeDecimal = new BigDecimal(cube);
        if (n3Decimal.compareTo(retourMax.multiply(cubeDecimal)) > 0) {
            BigDecimal vu = n3Decimal.divide(cubeDecimal, 4, RoundingMode.UP);
            throw new ProfilInvalide(id, "son retour de " + ProfilInvalide.nombre(vu) + " % dépasse le maximum de "
                    + ProfilInvalide.nombre(retourMax) + " % (retour.maximum de config.yml)");
        }
        if (n3Decimal.compareTo(retourMin.multiply(cubeDecimal)) < 0) {
            BigDecimal vu = n3Decimal.divide(cubeDecimal, 4, RoundingMode.DOWN);
            throw new ProfilInvalide(id, "son retour de " + ProfilInvalide.nombre(vu) + " % est sous le minimum de "
                    + ProfilInvalide.nombre(retourMin) + " % (retour.minimum de config.yml)");
        }
        lignes.sort(TABLEAU);

        int[] cumul = new int[n];
        int courant = 0;
        for (int i = 0; i < n; i++) {
            courant += poids[i];
            cumul[i] = courant;
        }
        double retour = n3Decimal.divide(cubeDecimal.multiply(CENT), MathContext.DECIMAL64).doubleValue();
        return new ProfilSous(id, nom, List.copyOf(symboles), cumul, troisCentiemes.clone(), deuxPremiersCentiemes.clone(),
                retour, fraction(gagnants, cube), List.copyOf(lignes));
    }

    private static void longueur(String profil, String section, int[] valeurs, int attendu) throws ProfilInvalide {
        if (valeurs.length != attendu) {
            throw new ProfilInvalide(profil, "il faut une valeur de " + section + " pour chacun des " + attendu
                    + " symboles (" + valeurs.length + " donnée" + (valeurs.length > 1 ? "s" : "") + ")");
        }
    }

    private static void negatif(String profil, String section, Symbole symbole, int centiemes) throws ProfilInvalide {
        if (centiemes < 0) {
            throw new ProfilInvalide(profil, "le gain de " + section + " pour « " + symbole.id() + " » est négatif ("
                    + ProfilInvalide.nombre(BigDecimal.valueOf(centiemes, 2)) + ")");
        }
    }

    private static double fraction(BigInteger numerateur, BigInteger denominateur) {
        return new BigDecimal(numerateur).divide(new BigDecimal(denominateur), MathContext.DECIMAL64).doubleValue();
    }

    @Override
    public String id() {
        return id;
    }

    @Override
    public String nom() {
        return nom;
    }

    @Override
    public String jeu() {
        return Modeles.MACHINE_A_SOUS;
    }

    public List<Symbole> symboles() {
        return symboles;
    }

    /** Part des mises rendue aux joueurs en moyenne, de 0 à 1 (0,933236 = 93,3236 %). */
    public double retour() {
        return retour;
    }

    /** Chance qu'une partie rapporte quelque chose, de 0 à 1. */
    public double chanceGain() {
        return chanceGain;
    }

    /** Le plus gros gain que le profil puisse verser, en centièmes de mise (0 si rien ne peut gagner). */
    /** Le gain de ce symbole sur les deux premiers rouleaux seulement, en centièmes de la mise. */
    public int deuxCentiemes(int symbole) {
        return this.deux[symbole];
    }

    /** Le gain de trois fois ce symbole (son indice dans {@link #symboles()}), en centièmes de la mise. */
    public int troisCentiemes(int symbole) {
        return this.trois[symbole];
    }

    @Override
    public int multiplicateurMaxCentiemes() {
        return multiplicateurMax;
    }

    /** Les gains possibles, du plus gros au plus petit, à gain égal les plus rares d'abord. */
    public List<LigneGain> lignes() {
        return lignes;
    }

    /** Tire une partie : un symbole par rouleau, selon les poids, puis le gain de la combinaison. */
    @Override
    public ResultatSous tirer(Tirage tirage) {
        int[] rouleaux = new int[ROULEAUX];
        for (int i = 0; i < ROULEAUX; i++) {
            rouleaux[i] = symboleDe(tirage.entier(total));
        }
        int a = rouleaux[0];
        if (a == rouleaux[1]) {
            if (a == rouleaux[2]) {
                return new ResultatSous(rouleaux, trois[a], "trois:" + symboles.get(a).id());
            }
            return new ResultatSous(rouleaux, deux[a], "deux:" + symboles.get(a).id());
        }
        return new ResultatSous(rouleaux, 0, "rien");
    }

    /** Le premier symbole dont le poids cumulé dépasse la cible. */
    private int symboleDe(int cible) {
        if (cible < 0 || cible >= total) {
            throw new IllegalStateException("le tirage a rendu " + cible + ", hors de 0 à " + (total - 1));
        }
        for (int i = 0; i < cumul.length; i++) {
            if (cible < cumul[i]) {
                return i;
            }
        }
        throw new IllegalStateException("aucun symbole pour la cible " + cible);
    }

    /** « trois:charbon charbon charbon charbon » : la combinaison puis les symboles des trois rouleaux. */
    @Override
    public String ecrire(ResultatSous resultat) {
        StringBuilder texte = new StringBuilder(resultat.combinaison());
        for (int i : resultat.rouleaux()) {
            texte.append(' ').append(this.symboles.get(i).id());
        }
        return texte.toString();
    }

    /** Gain d'une mise pour un gain en centièmes de mise, arrondi au centime inférieur. */
    public static long gain(long miseCentimes, int multiplicateurCentiemes) {
        return ProfilJeu.gain(miseCentimes, multiplicateurCentiemes);
    }
}
