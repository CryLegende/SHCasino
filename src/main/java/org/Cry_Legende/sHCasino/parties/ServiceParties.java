package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.Planificateur;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.argent.PorteMonnaie;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.caisse.Taxe;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Identifiants;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.Cry_Legende.sHCasino.jeux.ProfilJeu;
import org.Cry_Legende.sHCasino.jeux.ResultatJeu;
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.prix.Prix;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.ToIntFunction;

/**
 * Les parties de machine à sous et de Cascade (tout jeu à {@link ProfilJeu}). Une partie se règle entièrement au clic, sur le fil du serveur :
 *
 * <ol>
 *   <li>refus sans rien toucher : clic maintenu, écriture en base pas saine, verrous, caisse qui ne couvre pas le plus
 *       gros gain, solde du joueur, premier clic à confirmer ;</li>
 *   <li>le verrou de la machine et du joueur est pris, le plus gros gain est réservé dans la caisse, la mise est prise au
 *       joueur ;</li>
 *   <li>le tirage, puis la caisse paie le gain sur la réserve et encaisse la mise moins la taxe ;</li>
 *   <li>les lignes de la partie partent en UN groupe, donc une transaction : {@code [GainDuCree?, PartieJouee, SoldeCaisse,
 *       MachineEcrite?]} (le gain dû et la machine seulement s'il y a un gain, et un nouveau record).</li>
 * </ol>
 *
 * <p>Rien n'est réservé pendant l'animation : seul le gain dû attend sa fin, où il est payé ({@link GainsDus#solder}, sans
 * jamais l'attendre), ou à la prochaine connexion si le joueur est parti. Tout chemin qui refuse ou annule une partie après
 * la prise des verrous rend la réserve et les verrous ; une mise déjà prise revient par un gain dû « remboursement ». Cela
 * vaut aussi pour une {@link Error} (fournisseur d'économie cassé, classe introuvable…) : rien ne reste coincé, puis l'erreur
 * repart telle quelle, une {@link VirtualMachineError} comprise.
 */
public final class ServiceParties {

    public static final String RAISON_PARTIE = "partie";
    public static final String RAISON_REMBOURSEMENT = "remboursement";

    /**
     * Les règles du serveur au moment du clic ; une partie garde celles de son clic jusqu'au bout.
     *
     * @param maintienMs deux clics à moins de ce temps viennent d'un clic maintenu ({@link Confirmations#compte})
     * @param relacheMs  temps sans clic après un clic maintenu avant qu'un clic compte de nouveau
     * @param rafale     null : une partie à la fois par machine, un clic maintenu ne joue jamais (machine à sous) ; sinon les
     *                   règles de la rafale de la Cascade
     */
    public record Regles(BigDecimal taxePourcent, boolean confirmation, int confirmationSecondes, int maintienMs, int relacheMs,
                         Rafale rafale) {

        public Regles {
            Objects.requireNonNull(taxePourcent, "taxePourcent");
        }

        /** Des règles sans rafale. */
        public Regles(BigDecimal taxePourcent, boolean confirmation, int confirmationSecondes, int maintienMs, int relacheMs) {
            this(taxePourcent, confirmation, confirmationSecondes, maintienMs, relacheMs, null);
        }

        public static Regles de(Settings s) {
            return new Regles(s.taxePourcent(), s.confirmationPremierClic(), s.confirmationSecondes(), s.clicMaintenuMs(),
                    s.relacheMs());
        }

        /** Les règles d'une partie de Cascade : celles de {@link #de}, et la rafale quand {@code cascade.rafale.actif} le veut. */
        public static Regles deCascade(Settings s) {
            Settings.Cascade.Rafale r = s.cascade().rafale();
            return new Regles(s.taxePourcent(), s.confirmationPremierClic(), s.confirmationSecondes(), s.clicMaintenuMs(),
                    s.relacheMs(), r.actif() ? new Rafale(r.intervalleTicks(), r.billesMax()) : null);
        }
    }

    /**
     * La rafale d'une Cascade : une fois la mise confirmée, chaque clic lâche une bille, même quand d'autres roulent encore,
     * et un clic maintenu en lâche une tous les {@code intervalleTicks} ticks.
     *
     * @param billesMax les billes qui roulent en même temps sur une machine, au plus
     */
    public record Rafale(int intervalleTicks, int billesMax) {

        public Rafale {
            if (intervalleTicks < 1 || billesMax < 1) {
                throw new IllegalArgumentException("une rafale veut un intervalle et un nombre de billes d'au moins 1 ("
                        + intervalleTicks + ", " + billesMax + ")");
            }
        }
    }

    /** Ce que devient un clic : refus (avec sa raison) ou partie acceptée, déjà tirée et réglée. */
    public record Resultat(Refus refus, ResultatJeu tirage, long mise, long gain, long partieId) {

        static Resultat refuse(Refus refus) {
            return new Resultat(refus, null, 0, 0, 0);
        }

        public boolean accepte() {
            return this.refus == null;
        }
    }

    /** Une partie à la fin de son animation : tout ce qu'il faut pour le dire au joueur. */
    public record Fin(UUID joueur, Machine machine, ProfilJeu<?> profil, ResultatJeu tirage, long mise, long gain,
                      long partieId) {

        /** Ce que la partie a tiré, sous le type que le jeu qui l'a lancée connaît ; ClassCastException pour un autre jeu. */
        public <R extends ResultatJeu> R tirage(Class<R> type) {
            return type.cast(this.tirage);
        }

        /** Le profil de la partie, sous le type que le jeu qui l'a lancée connaît ; ClassCastException pour un autre jeu. */
        public <P extends ProfilJeu<?>> P profil(Class<P> type) {
            return type.cast(this.profil);
        }
    }

    /** Ce que le jeu fait à la fin : fin() toujours, versement() seulement pour un gain, quand GainsDus répond. */
    public interface Suites {
        void fin(Fin fin);

        void versement(Fin fin, boolean verse);
    }

    private final Caisses caisses;
    private final PorteMonnaie argent;
    private final GainsDus gains;
    private final Ecrivain ecrivain;
    private final Verrous verrous;
    private final Confirmations confirmations;
    private final Planificateur planificateur;
    private final Tirage tirage;
    private final LongSupplier horloge;
    private final BooleanSupplier ecritureSaine;

    /** Vrai tant que le staff a coupé les parties (/shcasino pause) : rien de nouveau ne s'ouvre, ce qui tourne se termine. */
    private volatile BooleanSupplier pause = () -> false;

    /** Branche la pause du staff ; sans appel, jamais en pause. */
    public void pause(BooleanSupplier pause) {
        this.pause = Objects.requireNonNull(pause, "pause");
    }
    private final String serveur;
    private final Consumer<String> journal;

    /**
     * @param horloge       millisecondes : dates des lignes, clics maintenus et confirmations
     * @param ecritureSaine faux quand une partie ne pourrait pas s'écrire (la partie est alors refusée avant tout)
     * @param serveur       nom du serveur, écrit avec la machine quand son record change
     * @param journal       lignes pour la console (le joueur n'en voit rien)
     */
    public ServiceParties(Caisses caisses, PorteMonnaie argent, GainsDus gains, Ecrivain ecrivain, Verrous verrous,
                          Confirmations confirmations, Planificateur planificateur, Tirage tirage, LongSupplier horloge,
                          BooleanSupplier ecritureSaine, String serveur, Consumer<String> journal) {
        this.caisses = Objects.requireNonNull(caisses, "caisses");
        this.argent = Objects.requireNonNull(argent, "argent");
        this.gains = Objects.requireNonNull(gains, "gains");
        this.ecrivain = Objects.requireNonNull(ecrivain, "ecrivain");
        this.verrous = Objects.requireNonNull(verrous, "verrous");
        this.confirmations = Objects.requireNonNull(confirmations, "confirmations");
        this.planificateur = Objects.requireNonNull(planificateur, "planificateur");
        this.tirage = Objects.requireNonNull(tirage, "tirage");
        this.horloge = Objects.requireNonNull(horloge, "horloge");
        this.ecritureSaine = Objects.requireNonNull(ecritureSaine, "ecritureSaine");
        this.serveur = Objects.requireNonNull(serveur, "serveur");
        this.journal = Objects.requireNonNull(journal, "journal");
    }

    /**
     * Un clic de {@code joueur} sur {@code machine} : refus, ou partie tirée et réglée tout de suite, dont la fin (verrous
     * rendus, retour au joueur, versement du gain) part dans {@code dureeTicks} ticks par {@code suites}.
     *
     * @throws RuntimeException ou {@link Error} si la partie est interrompue après la prise des verrous (le tirage échoue,
     *                          une erreur vient d'ailleurs) : la réserve et les verrous sont rendus, et la mise, si elle est
     *                          déjà prise et pas encore réglée dans la caisse, revient au joueur par un gain dû
     *                          « remboursement » ; l'exception ou l'erreur est ensuite relancée telle quelle
     */
    public <R extends ResultatJeu> Resultat jouer(UUID joueur, Machine machine, ProfilJeu<R> profil, Regles regles, int dureeTicks,
                                                   Suites suites) {
        return jouer(joueur, machine, profil, regles, tirage -> dureeTicks, suites);
    }

    /**
     * Comme {@link #jouer(UUID, Machine, ProfilJeu, Regles, int, Suites)}, mais la fin part dans le nombre de ticks que
     * {@code dureeTicks} donne pour le tirage obtenu (les rouleaux d'un suspense tournent plus longtemps). La durée se
     * calcule juste après le tirage, la mise prise : une durée qui lève rend la réserve et la mise comme un tirage en panne.
     */
    public <R extends ResultatJeu> Resultat jouer(UUID joueur, Machine machine, ProfilJeu<R> profil, Regles regles,
                                                   ToIntFunction<R> dureeTicks, Suites suites) {
        FilPrincipal.verifier("partie de machine à sous");
        Objects.requireNonNull(dureeTicks, "dureeTicks");
        Objects.requireNonNull(suites, "suites");
        Rafale rafale = regles.rafale();
        boolean frais = this.confirmations.compte(joueur, machine.id(), regles.maintienMs(), regles.relacheMs());
        if (!frais && (rafale == null || !joueur.equals(this.verrous.tenuePar(machine)))) {
            // un clic maintenu ne joue jamais, sauf à la Cascade pour le joueur dont la rafale tient déjà la machine : il ne
            // démarre jamais une partie de lui-même, ne confirme jamais une mise et ne fait jamais dire « machine occupée »
            return Resultat.refuse(Refus.MAINTENU);
        }
        if (this.pause.getAsBoolean()) {
            return Resultat.refuse(Refus.PAUSE);
        }
        if (!this.ecritureSaine.getAsBoolean()) {
            return Resultat.refuse(Refus.BASE);
        }
        Refus verrou = rafale == null ? this.verrous.libre(joueur, machine) : this.verrous.libreEnRafale(joueur, machine);
        if (verrou != null) {
            return Resultat.refuse(verrou);
        }
        if (rafale != null) {
            if (this.verrous.enCours(machine) >= rafale.billesMax()) {
                return Resultat.refuse(Refus.BILLES_MAX);
            }
            if (!frais && !this.confirmations.cadence(joueur, machine.id(), rafale.intervalleTicks())) {
                return Resultat.refuse(Refus.CADENCE);
            }
        }
        // tout ce qui peut lever sur des valeurs incohérentes le fait ici, avant que l'argent bouge
        long mise = machine.mise();
        long gainMax = ProfilJeu.gain(mise, profil.multiplicateurMaxCentiemes());
        long taxe = Taxe.sur(mise, regles.taxePourcent());
        Caisse caisse = this.caisses.existante(machine.ile()).orElse(null);
        if (caisse == null || caisse.disponible() < gainMax) {
            return Resultat.refuse(Refus.CAISSE);
        }
        if (!assez(joueur, mise, machine)) {
            return Resultat.refuse(Refus.SOLDE);
        }
        if (regles.confirmation()) {
            // un clic maintenu ne confirme jamais : il joue seulement une mise que son joueur a déjà confirmée
            boolean confirmee = frais
                    ? this.confirmations.confirmer(joueur, machine.id(), mise, regles.confirmationSecondes() * 1000L)
                    : this.confirmations.confirmee(joueur, machine.id(), mise);
            if (!confirmee) {
                return Resultat.refuse(frais ? Refus.A_CONFIRMER : Refus.MAINTENU);
            }
        }
        // l'argent va bouger : la machine et le joueur sont pris d'abord, et rendus sur tout chemin qui s'arrête en route
        if (rafale == null) {
            this.verrous.prendre(joueur, machine);
        } else {
            this.verrous.prendreEnRafale(joueur, machine);
        }
        Avancement avancement = new Avancement();
        try {
            if (!caisse.reserver(gainMax)) {
                this.verrous.rendre(joueur, machine);
                return Resultat.refuse(Refus.CAISSE);
            }
            avancement.etape = Etape.RESERVEE;
            if (!prendreLaMise(joueur, mise, machine)) {
                caisse.liberer(gainMax);
                avancement.etape = Etape.VERROUILLEE;
                this.verrous.rendre(joueur, machine);
                return Resultat.refuse(Refus.SOLDE);
            }
            avancement.etape = Etape.MISE_PRISE;
            R tire = profil.tirer(this.tirage);
            int duree = dureeTicks.applyAsInt(tire);
            long gain = ProfilJeu.gain(mise, tire.multiplicateurCentiemes());
            if (gain > gainMax) {
                throw new IllegalStateException("gain de " + gain + " au-dessus du plus gros possible (" + gainMax + ")");
            }
            long id = Identifiants.prochain();
            Operation.PartieJouee partie = new Operation.PartieJouee(id, machine.id(), machine.ile(), joueur,
                    profil.jeu(), mise, taxe, gain, profil.ecrire(tire), this.horloge.getAsLong());
            caisse.payerSurReserve(gainMax, gain);
            // les gains dus déjà là se comptent avec l'étape : rien de ce qui suit (encaisser, lignes, machine) ne peut les fausser
            avancement.gain = gain;
            avancement.dusAvant = this.gains.enAttente();
            avancement.etape = Etape.REGLEE;   // la réserve est rendue et le gain sorti de la caisse : rien de la caisse ne se défait plus
            caisse.encaisser(mise - taxe);
            List<Operation> lignes = new ArrayList<>(3);
            lignes.add(partie);
            lignes.add(new Operation.SoldeCaisse(machine.ile(), caisse.solde(), partie.date()));
            // un gain sous la mise n'est pas un gain (un bac de la Cascade qui rend une part) : il ne bat aucun record
            if (gain >= mise && gain > machine.record().gain()) {
                machine.record(new Machine.RecordGain(gain, joueur, partie.date()));
                lignes.add(machine.instantane(this.serveur));
            }
            Long gainDu = ecrire(joueur, gain, partie.id(), lignes);
            Fin fin = new Fin(joueur, machine, profil, tire, mise, gain, partie.id());
            try {
                this.planificateur.apres(duree, () -> finir(fin, gainDu, suites));
            } catch (RuntimeException e) {
                // le serveur ne planifie plus rien (plugin en arrêt) : la partie est réglée et écrite, les verrous se rendent
                // tout de suite et le gain reste dû, payé à la prochaine connexion
                this.verrous.rendre(joueur, machine);
                dire("fin de la partie " + partie.id() + " impossible à planifier (" + e + "), verrous rendus"
                        + (gainDu == null ? "" : ", gain dû " + gainDu + " gardé pour la prochaine connexion"));
            }
            if (rafale != null) {
                this.confirmations.lancer(joueur, machine.id());
            }
            return new Resultat(null, tire, mise, gain, partie.id());
        } catch (Throwable interruption) {
            // exception ou erreur : rien ne doit rester coincé (verrous, réserve, mise), puis elle repart telle quelle
            rattraper(interruption, avancement, joueur, machine, caisse, gainMax, mise);
            throw interruption;
        }
    }

    /** Où en est une partie dont les verrous sont pris, c'est-à-dire ce qu'il y a à rendre si elle s'arrête là. */
    private enum Etape {
        /** Seuls les verrous sont pris. */
        VERROUILLEE,
        /** Le plus gros gain est réservé dans la caisse. */
        RESERVEE,
        /** La mise est prise au joueur, la réserve tient encore. */
        MISE_PRISE,
        /** La caisse a payé le gain sur la réserve : seuls les verrous sont encore à rendre. */
        REGLEE
    }

    /**
     * Ce qu'une partie a déjà fait et ce que son rattrapage a rendu, pour que la ligne de console d'une partie interrompue
     * dise exactement ce qui est rendu et ce qui ne l'est pas.
     */
    private static final class Avancement {
        Etape etape = Etape.VERROUILLEE;
        /** Gain sorti de la caisse (valable dès {@code REGLEE}). */
        long gain;
        /** Nombre de gains dus déjà inscrits quand la caisse a payé le gain (valable dès {@code REGLEE}). */
        int dusAvant;
        boolean reserveRendue;
        boolean verrousRendus;
        /** Où en est la mise : vide tant qu'aucun remboursement n'a été tenté. */
        String mise = "";
    }

    /** Le joueur a-t-il la mise ? Une économie qui lève vaut « non » : rien n'a bougé. */
    private boolean assez(UUID joueur, long mise, Machine machine) {
        try {
            return this.argent.solde(joueur) >= mise;
        } catch (RuntimeException e) {
            dire("solde de " + joueur + " illisible sur la machine " + machine.id() + ", l'économie a levé " + e);
            return false;
        }
    }

    /** Une exception de l'économie veut dire qu'aucun argent n'a bougé (contrat de PorteMonnaie) : la partie est refusée. */
    private boolean prendreLaMise(UUID joueur, long mise, Machine machine) {
        try {
            return this.argent.retirer(joueur, mise);
        } catch (RuntimeException e) {
            dire("mise de " + Prix.ecrire(mise) + " non prise à " + joueur + " sur la machine " + machine.id()
                    + ", l'économie a levé " + e);
            return false;
        }
    }

    /**
     * Les lignes de la partie en un seul groupe, avec le gain dû en tête s'il y a un gain ; rend le numéro du gain dû. Une
     * écriture qui lève ne défait pas la partie, déjà réglée : elle est journalisée et la fin se joue quand même, pour
     * rendre les verrous.
     */
    private Long ecrire(UUID joueur, long gain, long partie, List<Operation> lignes) {
        int dusAvant = gain > 0 ? this.gains.enAttente() : 0;
        try {
            if (gain > 0) {
                return this.gains.creer(joueur, gain, RAISON_PARTIE, partie, lignes).id();
            }
            if (!this.ecrivain.ajouter(lignes, null)) {
                dire("partie " + partie + " jouée mais pas écrite, l'écriture est arrêtée");
            }
        } catch (RuntimeException e) {
            String gainDit = "";
            if (gain > 0) {
                // le gain dû se met en mémoire avant son écriture : si seule l'écriture a levé, il existe et sera payé
                gainDit = this.gains.enAttente() > dusAvant
                        ? ", son gain de " + Prix.ecrire(gain) + " reste dû en mémoire seulement (pas en base) : versé à la"
                        + " prochaine connexion du joueur s'il revient avant l'arrêt du serveur, perdu à l'arrêt, à rendre au"
                        + " joueur à la main"
                        : ", son gain de " + Prix.ecrire(gain) + " n'a PAS pu s'inscrire dans les gains dus : à rendre à la main";
            }
            dire("partie " + partie + " de " + joueur + " réglée mais son écriture a levé (" + e + ")" + gainDit);
        }
        return null;
    }

    /**
     * Une exception ou une erreur interrompt la partie : ce qui est encore à rendre l'est, la réserve, la mise (par un gain dû
     * « remboursement ») puis les verrous, chaque étape sans empêcher les suivantes. L'appelant relance ensuite l'erreur ;
     * même une {@link VirtualMachineError} qui frapperait pendant ce rattrapage laisse les verrous se rendre, et part avec
     * l'erreur d'origine en suppressed. Une seule ligne de console dit ce qui a vraiment été rendu.
     */
    private void rattraper(Throwable cause, Avancement avancement, UUID joueur, Machine machine, Caisse caisse, long gainMax,
                           long mise) {
        Etape etape = avancement.etape;
        boolean reserveTenue = etape == Etape.RESERVEE || etape == Etape.MISE_PRISE;
        try {
            if (reserveTenue) {
                essayer(cause, () -> {
                    caisse.liberer(gainMax);
                    avancement.reserveRendue = true;
                });
            }
            if (etape == Etape.MISE_PRISE) {
                avancement.mise = "mise de " + Prix.ecrire(mise) + " PAS rendue, son remboursement a été interrompu avant d'avoir"
                        + " pu s'inscrire : à rendre à la main";
                essayer(cause, () -> rembourser(joueur, mise, machine, cause, avancement));
            }
        } finally {
            try {
                essayer(cause, () -> {
                    this.verrous.rendre(joueur, machine);
                    avancement.verrousRendus = true;
                });
            } finally {
                dire("partie de " + joueur + " sur la machine " + machine.id() + " interrompue par " + cause + " : "
                        + (reserveTenue ? (avancement.reserveRendue ? "réserve rendue (" + Prix.ecrire(gainMax) + "), "
                        : "réserve de " + Prix.ecrire(gainMax) + " PAS rendue à la caisse, ") : "")
                        + (etape == Etape.MISE_PRISE ? avancement.mise + ", " : "")
                        + (avancement.verrousRendus ? "verrous rendus" : "verrous PAS rendus")
                        + (etape == Etape.REGLEE ? " ; " + etatDuReglement(avancement) : ""));
            }
        }
    }

    /** Ce que la ligne de console dit d'une partie interrompue après le règlement de la caisse : le gain est inscrit ou non. */
    private String etatDuReglement(Avancement avancement) {
        String caisse = "la caisse est déjà réglée et rien n'en est défait";
        if (avancement.gain <= 0) {
            return caisse + ", la partie n'avait aucun gain à verser";
        }
        return this.gains.enAttente() > avancement.dusAvant
                ? caisse + ", le gain de " + Prix.ecrire(avancement.gain) + " est inscrit dans les gains dus (en mémoire, et en base"
                + " si son groupe est parti) : versé à la prochaine connexion du joueur"
                : caisse + ", le gain de " + Prix.ecrire(avancement.gain) + " n'est PAS inscrit dans les gains dus : à rendre au"
                + " joueur à la main";
    }

    /**
     * Une étape du rattrapage : sa panne est gardée avec l'erreur d'origine et n'arrête pas les suivantes. Sauf mémoire
     * épuisée : l'erreur repart, avec l'erreur d'origine en suppressed pour ne pas la perdre.
     */
    private static void essayer(Throwable cause, Runnable travail) {
        try {
            travail.run();
        } catch (VirtualMachineError e) {
            if (e != cause) {
                e.addSuppressed(cause);
            }
            throw e;
        } catch (Throwable e) {
            garder(cause, e);
        }
    }

    private static void garder(Throwable cause, Throwable autre) {
        if (autre != cause) {
            cause.addSuppressed(autre);
        }
    }

    /**
     * La mise revient par un gain dû, payé tout de suite si le joueur est là (sans l'attendre), sinon à sa connexion. Si
     * l'inscription lève, la ligne dit si le gain dû existe quand même en mémoire (c'est le cas quand seule l'écriture en base
     * a levé : il est versé à la prochaine connexion du joueur s'il revient avant l'arrêt du serveur, perdu à l'arrêt) ou si
     * le joueur n'a rien (à rendre à la main). Ce qu'il en est se retient dans {@code avancement}.
     */
    private void rembourser(UUID joueur, long mise, Machine machine, Throwable cause, Avancement avancement) {
        String partie = "partie annulée sur la machine " + machine.id() + " pour " + joueur + " (" + cause + "), mise de "
                + Prix.ecrire(mise);
        int dusAvant = this.gains.enAttente();
        GainsDus.GainDu du;
        try {
            du = this.gains.creer(joueur, mise, RAISON_REMBOURSEMENT, null);
        } catch (Throwable e) {
            garder(cause, e);
            if (this.gains.enAttente() > dusAvant) {
                avancement.mise = "mise de " + Prix.ecrire(mise) + " due en mémoire seulement (pas en base), perdue à l'arrêt du"
                        + " serveur si le joueur ne se reconnecte pas avant";
                dire(partie + " reste due en mémoire seulement, son remboursement est inscrit mais son écriture en base a levé ("
                        + e + ") : versée à la prochaine connexion du joueur s'il revient avant l'arrêt du serveur, perdue à"
                        + " l'arrêt, à rendre au joueur à la main");
            } else {
                avancement.mise = "mise de " + Prix.ecrire(mise) + " PAS rendue, son remboursement n'a pas pu s'inscrire : à rendre"
                        + " à la main";
                dire(partie + " PAS rendue, son remboursement n'a pas pu s'inscrire (" + e + ") : à rendre à la main");
            }
            if (e instanceof VirtualMachineError erreur) {
                throw erreur;
            }
            return;
        }
        avancement.mise = "mise de " + Prix.ecrire(mise) + " inscrite en gain dû " + du.id() + ", versée à la prochaine connexion";
        try {
            this.gains.solder(du.id(), verse -> { });
        } catch (RuntimeException e) {
            garder(cause, e);
            avancement.mise = "mise de " + Prix.ecrire(mise) + " gardée en gain dû " + du.id() + ", versée à la prochaine connexion";
            dire(partie + " gardée en gain dû " + du.id() + " (" + e + "), versée à la prochaine connexion");
            return;
        }
        avancement.mise = "mise de " + Prix.ecrire(mise) + " rendue par le gain dû " + du.id();
        dire(partie + " rendue par le gain dû " + du.id());
    }

    /** Fin de l'animation : les verrous d'abord, puis le retour au joueur, puis le versement (sans jamais l'attendre). */
    private void finir(Fin fin, Long gainDu, Suites suites) {
        this.verrous.rendre(fin.joueur(), fin.machine());
        try {
            suites.fin(fin);
        } catch (RuntimeException e) {
            dire("fin de la partie " + fin.partieId() + " sans retour au joueur (" + e + ")");
        }
        if (gainDu != null) {
            try {
                // déjà dans l'historique des parties : pas de ligne de console par partie gagnée (un versement refusé en a une)
                this.gains.solder(gainDu, false, verse -> suites.versement(fin, verse));
            } catch (RuntimeException e) {
                dire("gain dû " + gainDu + " de la partie " + fin.partieId() + " pas payé à la fin (" + e
                        + "), il reste dû jusqu'à la prochaine connexion");
            }
        }
    }

    private void dire(String message) {
        try {
            this.journal.accept(message);
        } catch (RuntimeException ignoree) {
            // un journal qui échoue ne doit pas défaire une partie
        }
    }
}
