package org.Cry_Legende.sHCasino.jeux.roulette;

import org.Cry_Legende.sHCasino.jeux.Tirage;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Les cases d'une roue de roulette, chacune nommée par son numéro (« 0 », « 1 », … « 36 »). Chaque case a la même chance
 * de sortir. Une roue est immuable et se partage entre les fils.
 */
public final class Roue {

    /** Couleur d'une case : le 0 est vert, les autres numéros rouges ou noirs. */
    public enum Couleur { VERT, ROUGE, NOIR }

    private static final Set<String> ROUGES = Set.of("1", "3", "5", "7", "9", "12", "14", "16", "18", "19", "21", "23", "25",
            "27", "30", "32", "34", "36");
    private static final int PLUS_GRAND_NUMERO = 36;
    private static final Set<String> NOIRS = IntStream.rangeClosed(1, PLUS_GRAND_NUMERO).mapToObj(Integer::toString)
            .filter(n -> !ROUGES.contains(n)).collect(Collectors.toUnmodifiableSet());

    private final List<String> cases;
    private final Set<String> ensemble;

    /** Une roue de ces cases, dans cet ordre ; une case en double, vide ou une roue sans case est refusée. */
    public Roue(List<String> cases) {
        if (cases == null || cases.isEmpty()) {
            throw new IllegalArgumentException("une roue a au moins une case");
        }
        Set<String> vus = new HashSet<>();
        for (String c : cases) {
            if (c == null || c.isBlank()) {
                throw new IllegalArgumentException("une case de la roue n'a pas de numéro");
            }
            if (!vus.add(c)) {
                throw new IllegalArgumentException("la case « " + c + " » est écrite deux fois sur la roue");
            }
        }
        this.cases = List.copyOf(cases);
        this.ensemble = Set.copyOf(vus);
    }

    /** La roue européenne : un seul zéro puis les numéros de 1 à 36, soit 37 cases. */
    public static Roue europeenne() {
        List<String> cases = new ArrayList<>();
        for (int i = 0; i <= PLUS_GRAND_NUMERO; i++) {
            cases.add(Integer.toString(i));
        }
        return new Roue(cases);
    }

    /** Les cases, dans l'ordre de la roue. */
    public List<String> cases() {
        return cases;
    }

    /** Vrai quand ce numéro est une case de la roue. */
    public boolean contient(String numero) {
        return numero != null && ensemble.contains(numero);
    }

    /**
     * Couleur d'une case : « 0 » est vert, 1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34 et 36 sont
     * rouges, les autres numéros de 1 à 36 noirs. Une case qui n'est pas sur la roue, ou qui n'est pas un numéro de 0 à
     * 36, n'a pas de couleur et lève IllegalArgumentException.
     */
    public Couleur couleur(String numero) {
        if (!contient(numero)) {
            throw new IllegalArgumentException("la case « " + numero + " » n'est pas sur la roue");
        }
        Couleur couleur = couleurOuNull(numero);
        if (couleur == null) {
            throw new IllegalArgumentException("la case « " + numero + " » n'a pas de couleur");
        }
        return couleur;
    }

    /** Les cases de cette couleur, dans l'ordre de la roue. */
    public Set<String> numeros(Couleur couleur) {
        Set<String> sortie = new LinkedHashSet<>();
        for (String c : cases) {
            if (couleurOuNull(c) == couleur) {
                sortie.add(c);
            }
        }
        return Collections.unmodifiableSet(sortie);
    }

    /** Tire une case, chacune avec la même chance. */
    public String tirer(Tirage tirage) {
        return cases.get(tirage.entier(cases.size()));
    }

    private static Couleur couleurOuNull(String numero) {
        if (numero.equals("0")) {
            return Couleur.VERT;
        }
        if (ROUGES.contains(numero)) {
            return Couleur.ROUGE;
        }
        return NOIRS.contains(numero) ? Couleur.NOIR : null;
    }
}
