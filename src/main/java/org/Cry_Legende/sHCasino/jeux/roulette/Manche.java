package org.Cry_Legende.sHCasino.jeux.roulette;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Les mises d'un tour de roulette : des jetons de même valeur posés par les joueurs sur des types de mise. Calcule ce que
 * le tour peut coûter au plus (pour que la caisse le garde en réserve), ce que chaque joueur gagne quand un numéro sort et
 * ce que chacun a misé (pour rembourser). Les montants sont en centimes.
 *
 * <p>Une manche n'est pas sûre entre les fils : elle ne sert que sur le fil principal du serveur.
 */
public final class Manche {

    private final ProfilRoulette profil;
    private final long jeton;
    private final List<TypeMise> types;
    private final Map<String, Integer> rang = new HashMap<>();
    /** Pour chaque case de la roue, quels types de mise la couvrent. */
    private final Map<String, boolean[]> couverture = new HashMap<>();
    /** Jetons de chaque joueur par type de mise, dans l'ordre où les joueurs ont misé pour la première fois. */
    private final Map<UUID, int[]> paris = new LinkedHashMap<>();
    /** Jetons posés par tous les joueurs sur chaque type de mise. */
    private final int[] parType;
    private long totalJetons;
    private final Lecture lecture = new Lecture();

    /** Une manche vide ; {@code jeton} est la valeur d'un jeton, en centimes, et doit être positive. */
    public Manche(ProfilRoulette profil, long jeton) {
        if (jeton <= 0) {
            throw new IllegalArgumentException("la valeur d'un jeton doit être positive (" + jeton + " donné)");
        }
        this.profil = Objects.requireNonNull(profil, "profil");
        this.jeton = jeton;
        this.types = profil.types();
        this.parType = new int[types.size()];
        for (int i = 0; i < types.size(); i++) {
            rang.put(types.get(i).id(), i);
        }
        for (String numero : profil.roue().cases()) {
            boolean[] couvre = new boolean[types.size()];
            for (int i = 0; i < types.size(); i++) {
                couvre[i] = types.get(i).numeros().contains(numero);
            }
            couverture.put(numero, couvre);
        }
    }

    /** Pose un jeton du joueur sur ce type de mise ; IllegalArgumentException si le profil n'a pas ce type. */
    public void poser(UUID joueur, String typeId) {
        Objects.requireNonNull(joueur, "joueur");
        int t = rang(typeId);
        paris.computeIfAbsent(joueur, j -> new int[types.size()])[t]++;
        parType[t]++;
        totalJetons++;
    }

    /** Reprend un jeton du joueur sur ce type de mise ; faux s'il n'en avait pas. */
    public boolean retirer(UUID joueur, String typeId) {
        int t = rang(typeId);
        int[] jetons = paris.get(joueur);
        if (jetons == null || jetons[t] == 0) {
            return false;
        }
        jetons[t]--;
        parType[t]--;
        totalJetons--;
        if (jetonsDe(jetons) == 0) {
            paris.remove(joueur);
        }
        return true;
    }

    /** Tous les jetons du joueur. */
    public int jetons(UUID joueur) {
        int[] jetons = paris.get(joueur);
        return jetons == null ? 0 : jetonsDe(jetons);
    }

    /** Les jetons du joueur sur ce type de mise. */
    public int jetons(UUID joueur, String typeId) {
        int t = rang(typeId);
        int[] jetons = paris.get(joueur);
        return jetons == null ? 0 : jetons[t];
    }

    /** Tout ce qui est misé, tous joueurs ensemble. */
    public long totalMises() {
        return Math.multiplyExact(totalJetons, jeton);
    }

    /**
     * Le plus que le tour puisse verser : le total rendu (mises comprises) au numéro de la roue qui coûte le plus. C'est
     * ce que la caisse doit avoir en réserve.
     */
    public long pireCas() {
        return pire(-1);
    }

    /** Le même pire cas si un jeton de plus était posé sur ce type de mise ; la manche ne change pas. */
    public long pireCasAvec(String typeId) {
        return pire(rang(typeId));
    }

    /**
     * Ce que chaque joueur reçoit quand ce numéro sort, mise comprise, en centimes. Les joueurs qui ne gagnent rien n'y
     * sont pas ; IllegalArgumentException si le numéro n'est pas sur la roue.
     */
    public Map<UUID, Long> gains(String numero) {
        boolean[] couvre = couverture.get(numero);
        if (couvre == null) {
            throw new IllegalArgumentException("le numéro « " + numero + " » n'est pas sur la roue du profil « " + profil.id() + " »");
        }
        Map<UUID, Long> sortie = new LinkedHashMap<>();
        for (Map.Entry<UUID, int[]> e : paris.entrySet()) {
            long gain = 0;
            for (int t = 0; t < types.size(); t++) {
                if (couvre[t]) {
                    gain = Math.addExact(gain, versement(e.getValue()[t], t));
                }
            }
            if (gain > 0) {
                sortie.put(e.getKey(), gain);
            }
        }
        return Collections.unmodifiableMap(sortie);
    }

    /** Ce que chaque joueur a misé, en centimes : de quoi le rembourser. */
    public Map<UUID, Long> mises() {
        Map<UUID, Long> sortie = new LinkedHashMap<>();
        for (Map.Entry<UUID, int[]> e : paris.entrySet()) {
            sortie.put(e.getKey(), Math.multiplyExact((long) jetonsDe(e.getValue()), jeton));
        }
        return Collections.unmodifiableMap(sortie);
    }

    /** Vrai quand personne n'a posé de jeton. */
    public boolean vide() {
        return totalJetons == 0;
    }

    /** La valeur d'un jeton, en centimes. */
    public long jeton() {
        return jeton;
    }

    /** Cette manche en lecture seule, pour qui la montre (menus, rendu) : la vue suit la manche, rien ne la change par elle. */
    public Lecture lecture() {
        return lecture;
    }

    /** Une manche vue sans pouvoir la changer : ses jetons, ses mises et ce qu'elle peut coûter. */
    public final class Lecture {

        private Lecture() {
        }

        /** Tous les jetons du joueur. */
        public int jetons(UUID joueur) {
            return Manche.this.jetons(joueur);
        }

        /** Les jetons du joueur sur ce type de mise ; IllegalArgumentException si le profil n'a pas ce type. */
        public int jetons(UUID joueur, String typeId) {
            return Manche.this.jetons(joueur, typeId);
        }

        /** Tout ce qui est misé, tous joueurs ensemble. */
        public long totalMises() {
            return Manche.this.totalMises();
        }

        /** Le plus que la manche puisse verser, ce que la caisse tient en réserve. */
        public long pireCas() {
            return Manche.this.pireCas();
        }

        /** Ce que chaque joueur reçoit quand ce numéro sort, mise comprise. */
        public Map<UUID, Long> gains(String numero) {
            return Manche.this.gains(numero);
        }

        /** Ce que chaque joueur a misé. */
        public Map<UUID, Long> mises() {
            return Manche.this.mises();
        }

        /** Vrai quand personne n'a posé de jeton. */
        public boolean vide() {
            return Manche.this.vide();
        }

        /** La valeur d'un jeton, en centimes. */
        public long jeton() {
            return Manche.this.jeton();
        }
    }

    private long pire(int typeEnPlus) {
        long pire = 0;
        for (boolean[] couvre : couverture.values()) {
            long total = 0;
            for (int t = 0; t < types.size(); t++) {
                if (couvre[t]) {
                    total = Math.addExact(total, versement(parType[t] + (t == typeEnPlus ? 1 : 0), t));
                }
            }
            pire = Math.max(pire, total);
        }
        return pire;
    }

    /** Ce que rendent {@code nombre} jetons gagnants du type {@code t}, mise comprise. */
    private long versement(int nombre, int t) {
        return Math.multiplyExact(Math.multiplyExact((long) nombre, jeton), (long) types.get(t).multiplicateur());
    }

    private int rang(String typeId) {
        Integer t = typeId == null ? null : rang.get(typeId);
        if (t == null) {
            throw new IllegalArgumentException("le profil « " + profil.id() + " » n'a pas de type de mise « " + typeId + " »");
        }
        return t;
    }

    private static int jetonsDe(int[] parType) {
        int somme = 0;
        for (int n : parType) {
            somme += n;
        }
        return somme;
    }
}
