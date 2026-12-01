package org.Cry_Legende.sHCasino.jeux.roulette;

import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Un profil de roulette : une roue et les types de mise qu'on y propose. Le retour au joueur de chaque type est exact
 * (numéros couverts x multiplicateur / cases de la roue) : un profil dont un type sort de {@code retour.minimum} /
 * {@code retour.maximum} n'existe pas. Un profil est immuable et se partage entre les fils.
 */
public final class ProfilRoulette {

    private static final BigDecimal CENT = BigDecimal.valueOf(100);

    private final String id;
    private final String nom;
    private final Roue roue;
    private final List<TypeMise> types;
    private final double retourMax;
    private final int multiplicateurMax;

    private ProfilRoulette(String id, String nom, Roue roue, List<TypeMise> types) {
        this.id = id;
        this.nom = nom;
        this.roue = roue;
        this.types = types;
        double retour = 0;
        int multiplicateur = 0;
        for (TypeMise t : types) {
            retour = Math.max(retour, retour(roue, t));
            multiplicateur = Math.max(multiplicateur, t.multiplicateur());
        }
        this.retourMax = retour;
        this.multiplicateurMax = multiplicateur;
    }

    /**
     * Construit un profil ; refuse, en nommant le profil et le type de mise, un type sans numéro, un numéro qui n'est
     * pas sur la roue, un multiplicateur qui n'est pas d'au moins 1, deux types de même identifiant, ou un retour hors
     * de {@code retourMin} / {@code retourMax} (en pourcent des mises).
     */
    public static ProfilRoulette creer(String id, String nom, Roue roue, List<TypeMise> types, BigDecimal retourMin,
                                       BigDecimal retourMax) throws ProfilInvalide {
        if (types.isEmpty()) {
            throw new ProfilInvalide(id, "il n'a aucun type de mise");
        }
        BigDecimal cases = BigDecimal.valueOf(roue.cases().size());
        Set<String> vus = new HashSet<>();
        for (TypeMise t : types) {
            if (!vus.add(t.id())) {
                throw new ProfilInvalide(id, "le type de mise « " + t.id() + " » est écrit deux fois");
            }
            if (t.numeros().isEmpty()) {
                throw new ProfilInvalide(id, "le type de mise « " + t.id() + " » ne couvre aucun numéro");
            }
            for (String numero : t.numeros()) {
                if (!roue.contient(numero)) {
                    throw new ProfilInvalide(id, "le type de mise « " + t.id() + " » couvre le numéro « " + numero
                            + " » qui n'est pas sur la roue");
                }
            }
            if (t.multiplicateur() < 1) {
                throw new ProfilInvalide(id, "le type de mise « " + t.id() + " » a un multiplicateur de "
                        + t.multiplicateur() + ", il doit valoir au moins 1");
            }
            // retour en pourcent = numéros x multiplicateur x 100 / cases : comparé sans division, donc sans arrondi
            BigDecimal gain = BigDecimal.valueOf((long) t.numeros().size() * t.multiplicateur()).multiply(CENT);
            if (gain.compareTo(retourMax.multiply(cases)) > 0) {
                BigDecimal vu = gain.divide(cases, 4, RoundingMode.UP);
                throw new ProfilInvalide(id, "le retour de " + ProfilInvalide.nombre(vu) + " % du type de mise « " + t.id()
                        + " » dépasse le maximum de " + ProfilInvalide.nombre(retourMax) + " % (retour.maximum de config.yml)");
            }
            if (gain.compareTo(retourMin.multiply(cases)) < 0) {
                BigDecimal vu = gain.divide(cases, 4, RoundingMode.DOWN);
                throw new ProfilInvalide(id, "le retour de " + ProfilInvalide.nombre(vu) + " % du type de mise « " + t.id()
                        + " » est sous le minimum de " + ProfilInvalide.nombre(retourMin) + " % (retour.minimum de config.yml)");
            }
        }
        return new ProfilRoulette(id, nom, roue, List.copyOf(new ArrayList<>(types)));
    }

    private static double retour(Roue roue, TypeMise type) {
        return (double) ((long) type.numeros().size() * type.multiplicateur()) / roue.cases().size();
    }

    public String id() {
        return id;
    }

    public String nom() {
        return nom;
    }

    public Roue roue() {
        return roue;
    }

    /** Les types de mise, dans l'ordre où le fichier les nomme. */
    public List<TypeMise> types() {
        return types;
    }

    /** Le type de mise de cet identifiant ; IllegalArgumentException s'il n'y en a pas. */
    public TypeMise type(String id) {
        for (TypeMise t : types) {
            if (t.id().equals(id)) {
                return t;
            }
        }
        throw new IllegalArgumentException("le profil « " + this.id + " » n'a pas de type de mise « " + id + " »");
    }

    /** Part d'une mise rendue en moyenne par ce type, de 0 à 1 (36/37 = 0,973 pour un plein). */
    public double retour(TypeMise type) {
        return retour(roue, type);
    }

    /** Le meilleur retour des types du profil, de 0 à 1. */
    public double retourMax() {
        return retourMax;
    }

    /** Le plus gros multiplicateur des types du profil. */
    public int multiplicateurMax() {
        return multiplicateurMax;
    }
}
