package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.FilPrincipal;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Les séries de billes d'une Cascade : ce qu'un joueur a lâché d'affilée sur une machine, pour lui dire son total et lui montrer
 * UN résultat à la fin, au lieu d'un par bille. Une machine n'a qu'une série à la fois, celle du joueur qui la tient.
 *
 * <p>Une série naît à sa première bille et compte ses billes lâchées, ce qu'elles ont coûté et ce que rendent celles qui sont
 * tombées (ce qu'une bille en route rendra ne se dit jamais avant son bac). Une bille qui tombe seule, sans qu'aucune autre ait été
 * lâchée pendant sa chute, referme la série tout de suite : c'est une partie ordinaire, avec son résultat habituel. Dès qu'une
 * seconde bille a été lâchée, la série est une rafale : chaque bille qui tombe se compte sans parler, et la série finit quand sa
 * dernière bille est posée et qu'aucune autre n'est lâchée pendant {@code fin-serie-ticks} ({@link #verifier}).
 *
 * <p>Ne sert que sur le fil du serveur ; ne connaît ni joueur ni écran : le jeu lit ses totaux pour les montrer.
 */
public final class Rafales {

    /** Ce qu'un joueur a lâché d'affilée sur une machine. */
    public static final class Serie {
        private final UUID joueur;
        private final long machine;
        private int billes;
        private long mise;
        private long gagne;
        private long gardes;
        private int enVol;
        private int version;
        private long titreJusqua;
        private boolean terminee;
        private Refus dernierRefus;
        private long animationJusqua;

        private Serie(UUID joueur, long machine) {
            this.joueur = joueur;
            this.machine = machine;
        }

        public UUID joueur() {
            return this.joueur;
        }

        public long machine() {
            return this.machine;
        }

        /** Les billes lâchées depuis le début de la série. */
        public int billes() {
            return this.billes;
        }

        /** Ce que les billes lâchées ont coûté. */
        public long mise() {
            return this.mise;
        }

        /** Ce que rendent les billes déjà tombées. */
        public long gagne() {
            return this.gagne;
        }

        /** La part de ce gain que l'économie n'a pas pu verser tout de suite (il est gardé pour la prochaine connexion). */
        public long gardes() {
            return this.gardes;
        }

        /** Les billes qui roulent encore. */
        public int enVol() {
            return this.enVol;
        }

        /** Vrai dès qu'une seconde bille a été lâchée : la série est une rafale, ses billes ne parlent plus une à une. */
        public boolean rafale() {
            return this.billes > 1;
        }

        /** Vrai une fois son résultat dit (ou sa série reprise par un autre joueur) : plus rien ne s'y compte. */
        public boolean terminee() {
            return this.terminee;
        }

        /** Jusqu'à quand (millisecondes) l'animation de clic lancée par une bille de la série joue encore sur le modèle ; 0 sinon. */
        public long animationJusqua() {
            return this.animationJusqua;
        }

        public void animationJusqua(long ms) {
            this.animationJusqua = ms;
        }

        /** Un gain que l'économie n'a pas versé tout de suite : il est dû, gardé pour la prochaine connexion du joueur. */
        public void garder(long gain) {
            this.gardes += gain;
        }

        /**
         * Ce joueur a-t-il déjà lu ce refus depuis sa dernière bille lâchée ? Faux la première fois (le refus est alors noté),
         * vrai ensuite : une caisse vide ou un solde trop bas se dit une seule fois, pas à chaque clic que le jeu répète.
         */
        public boolean refusDit(Refus refus) {
            if (refus == this.dernierRefus) {
                return true;
            }
            this.dernierRefus = refus;
            return false;
        }

        /** Le résultat de la série attend ce moment (millisecondes) : un titre de fête s'y lit encore. */
        public void attendreJusqua(long ms) {
            this.titreJusqua = Math.max(this.titreJusqua, ms);
        }
    }

    /** Le total d'une série finie. */
    public record Bilan(UUID joueur, long machine, int billes, long mise, long gagne, long gardes) {

        /** Ce que dit le résultat : rien rendu, une part de la mise, ou au moins la mise. */
        public Issue issue() {
            return this.gagne <= 0 ? Issue.PERDU : this.gagne < this.mise ? Issue.RENDU : Issue.GAGNE;
        }
    }

    public enum Issue {
        PERDU,
        RENDU,
        GAGNE;

        /** « perdu », « rendu » ou « gagne » : le nom de la clé de messages.yml (resultat-rafale.&lt;issue&gt;). */
        public String cle() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * Une bille est lâchée.
     *
     * @param serie     la série de la bille
     * @param precedent la série qu'un autre joueur avait encore sur cette machine (sa dernière bille est posée, son résultat pas
     *                  encore dit) : elle finit ici, son bilan est à dire tout de suite ; null le plus souvent
     */
    public record Lancement(Serie serie, Bilan precedent) {
    }

    /**
     * Une bille est posée.
     *
     * @param serie la série de la bille ; null quand le jeu n'en connaît pas (rechargé en cours de partie) : la bille est seule
     * @param seule vrai quand la bille est tombée seule : c'est une partie ordinaire, la série est refermée
     */
    public record Posee(Serie serie, boolean seule) {
    }

    /**
     * Ce que {@link #verifier} dit d'une série dont on contrôle la fin.
     *
     * @param bilan   le total quand la série finit ici ; null sinon
     * @param attendre quand rien ne finit encore mais que seule l'attente d'un titre reste : le nombre de ticks à attendre avant
     *                 de contrôler de nouveau ; 0 sinon
     */
    public record Controle(Bilan bilan, int attendre) {

        static final Controle RIEN = new Controle(null, 0);
    }

    private final Map<Long, Serie> series = new HashMap<>();
    private final LongSupplier horloge;
    /** Le dernier numéro de contrôle donné : jamais deux séries, ni deux moments d'une série, avec le même. */
    private int versions;

    /** @param horloge millisecondes */
    public Rafales(LongSupplier horloge) {
        this.horloge = Objects.requireNonNull(horloge, "horloge");
    }

    /** La série en cours sur cette machine ; null quand il n'y en a pas. */
    public Serie de(long machine) {
        FilPrincipal.verifier("séries de billes");
        return this.series.get(machine);
    }

    /** Vrai quand la série en cours sur cette machine est une rafale : ses billes se posent sans parler. */
    public boolean enRafale(long machine) {
        Serie serie = de(machine);
        return serie != null && serie.rafale();
    }

    /** Une bille de {@code mise} part : elle rejoint la série de ce joueur sur cette machine, ou en ouvre une. */
    public Lancement lancer(UUID joueur, long machine, long mise) {
        FilPrincipal.verifier("séries de billes");
        Serie serie = this.series.get(machine);
        Bilan precedent = null;
        if (serie != null && !serie.joueur.equals(joueur)) {
            // la machine est libre, un autre joueur la prend : la série d'avant finit ici
            precedent = clore(serie);
            serie = null;
        }
        if (serie == null) {
            serie = new Serie(joueur, machine);
            this.series.put(machine, serie);
        }
        serie.billes++;
        serie.mise += mise;
        serie.enVol++;
        serie.version = ++this.versions;
        serie.dernierRefus = null;
        return new Lancement(serie, precedent);
    }

    /**
     * Une bille est posée et son gain compté. Seule (aucune autre lâchée dans la série, aucune en route), la série est refermée :
     * le jeu dit son résultat comme celui d'une partie ordinaire.
     */
    public Posee poser(UUID joueur, long machine, long gain) {
        FilPrincipal.verifier("séries de billes");
        Serie serie = this.series.get(machine);
        if (serie == null || !serie.joueur.equals(joueur)) {
            return new Posee(null, true);
        }
        serie.enVol = Math.max(0, serie.enVol - 1);
        serie.gagne += gain;
        serie.version = ++this.versions;
        if (serie.billes == 1 && serie.enVol == 0) {
            clore(serie);
            return new Posee(serie, true);
        }
        return new Posee(serie, false);
    }

    /** Le numéro à garder pour {@link #verifier} : il change à chaque bille lâchée ou posée. */
    public int version(Serie serie) {
        return serie.version;
    }

    /**
     * Contrôle la fin d'une rafale, {@code fin-serie-ticks} après sa dernière bille posée. Rien quand une bille a été lâchée ou
     * posée depuis ({@code version} a changé : le contrôle de cette dernière viendra) ou qu'une bille roule encore ; l'attente
     * d'un titre de fête qui se lit encore la reporte ; sinon la série finit, son bilan est rendu.
     */
    public Controle verifier(long machine, int version) {
        FilPrincipal.verifier("séries de billes");
        Serie serie = this.series.get(machine);
        if (serie == null || serie.version != version || serie.enVol > 0) {
            return Controle.RIEN;
        }
        long reste = serie.titreJusqua - this.horloge.getAsLong();
        if (reste > 0) {
            return new Controle(null, (int) Math.max(1, (reste + 49) / 50));
        }
        return new Controle(clore(serie), 0);
    }

    private Bilan clore(Serie serie) {
        this.series.remove(serie.machine, serie);
        serie.terminee = true;
        return new Bilan(serie.joueur, serie.machine, serie.billes, serie.mise, serie.gagne, serie.gardes);
    }
}
