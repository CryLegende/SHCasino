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
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.Cry_Legende.sHCasino.jeux.sous.ProfilSous;
import org.Cry_Legende.sHCasino.jeux.sous.ResultatSous;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.prix.Prix;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Les parties de machine à sous. Une partie se règle entièrement au clic, sur le fil du serveur :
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
 * la réserve rend la réserve et les verrous ; une mise déjà prise revient par un gain dû « remboursement ».
 */
public final class ServiceParties {

    public static final String RAISON_PARTIE = "partie";
    public static final String RAISON_REMBOURSEMENT = "remboursement";

    /**
     * Les règles du serveur au moment du clic ; une partie garde celles de son clic jusqu'au bout.
     *
     * @param maintienMs deux clics à moins de ce temps viennent d'un clic maintenu ({@link Confirmations#compte})
     * @param relacheMs  temps sans clic après un clic maintenu avant qu'un clic compte de nouveau
     */
    public record Regles(BigDecimal taxePourcent, boolean confirmation, int confirmationSecondes, int maintienMs,
                         int relacheMs) {

        public Regles {
            Objects.requireNonNull(taxePourcent, "taxePourcent");
        }

        public static Regles de(Settings s) {
            return new Regles(s.taxePourcent(), s.confirmationPremierClic(), s.confirmationSecondes(), s.clicMaintenuMs(),
                    s.relacheMs());
        }
    }

    /** Ce que devient un clic : refus (avec sa raison) ou partie acceptée, déjà tirée et réglée. */
    public record Resultat(Refus refus, ResultatSous tirage, long mise, long gain, long partieId) {

        static Resultat refuse(Refus refus) {
            return new Resultat(refus, null, 0, 0, 0);
        }

        public boolean accepte() {
            return this.refus == null;
        }
    }

    /** Une partie à la fin de son animation : tout ce qu'il faut pour le dire au joueur. */
    public record Fin(UUID joueur, Machine machine, ProfilSous profil, ResultatSous tirage, long mise, long gain,
                      long partieId) {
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
     * @throws RuntimeException seulement si le tirage échoue : la réserve et les verrous sont alors rendus, et la mise, déjà
     *                          prise, revient au joueur par un gain dû « remboursement »
     */
    public Resultat jouer(UUID joueur, Machine machine, ProfilSous profil, Regles regles, int dureeTicks, Suites suites) {
        FilPrincipal.verifier("partie de machine à sous");
        Objects.requireNonNull(suites, "suites");
        if (!this.confirmations.compte(joueur, machine.id(), regles.maintienMs(), regles.relacheMs())) {
            return Resultat.refuse(Refus.MAINTENU);
        }
        if (!this.ecritureSaine.getAsBoolean()) {
            return Resultat.refuse(Refus.BASE);
        }
        Refus verrou = this.verrous.libre(joueur, machine);
        if (verrou != null) {
            return Resultat.refuse(verrou);
        }
        // tout ce qui peut lever sur des valeurs incohérentes le fait ici, avant que l'argent bouge
        long mise = machine.mise();
        long gainMax = ProfilSous.gain(mise, profil.multiplicateurMaxCentiemes());
        long taxe = Taxe.sur(mise, regles.taxePourcent());
        Caisse caisse = this.caisses.existante(machine.ile()).orElse(null);
        if (caisse == null || caisse.disponible() < gainMax) {
            return Resultat.refuse(Refus.CAISSE);
        }
        if (!assez(joueur, mise, machine)) {
            return Resultat.refuse(Refus.SOLDE);
        }
        if (regles.confirmation()
                && !this.confirmations.confirmer(joueur, machine.id(), mise, regles.confirmationSecondes() * 1000L)) {
            return Resultat.refuse(Refus.A_CONFIRMER);
        }
        // l'argent va bouger : la machine et le joueur sont pris d'abord, et rendus sur tout chemin qui s'arrête en route
        this.verrous.prendre(joueur, machine);
        if (!caisse.reserver(gainMax)) {
            this.verrous.rendre(joueur, machine);
            return Resultat.refuse(Refus.CAISSE);
        }
        if (!prendreLaMise(joueur, mise, machine)) {
            caisse.liberer(gainMax);
            this.verrous.rendre(joueur, machine);
            return Resultat.refuse(Refus.SOLDE);
        }
        ResultatSous tire;
        long gain;
        Operation.PartieJouee partie;
        try {
            tire = profil.tirer(this.tirage);
            gain = ProfilSous.gain(mise, tire.multiplicateurCentiemes());
            if (gain > gainMax) {
                throw new IllegalStateException("gain de " + gain + " au-dessus du plus gros possible (" + gainMax + ")");
            }
            long id = Identifiants.prochain();
            partie = new Operation.PartieJouee(id, machine.id(), machine.ile(), joueur, Modeles.MACHINE_A_SOUS, mise, taxe,
                    gain, resultat(profil, tire), this.horloge.getAsLong());
        } catch (RuntimeException e) {
            annuler(joueur, machine, caisse, gainMax, mise, e);
            throw e;
        }
        caisse.payerSurReserve(gainMax, gain);
        caisse.encaisser(mise - taxe);
        List<Operation> lignes = new ArrayList<>(3);
        lignes.add(partie);
        lignes.add(new Operation.SoldeCaisse(machine.ile(), caisse.solde(), partie.date()));
        if (gain > machine.record().gain()) {
            machine.record(new Machine.RecordGain(gain, joueur, partie.date()));
            lignes.add(machine.instantane(this.serveur));
        }
        Long gainDu = ecrire(joueur, gain, partie.id(), lignes);
        Fin fin = new Fin(joueur, machine, profil, tire, mise, gain, partie.id());
        try {
            this.planificateur.apres(dureeTicks, () -> finir(fin, gainDu, suites));
        } catch (RuntimeException e) {
            // le serveur ne planifie plus rien (plugin en arrêt) : la partie est réglée et écrite, les verrous se rendent
            // tout de suite et le gain reste dû, payé à la prochaine connexion
            this.verrous.rendre(joueur, machine);
            dire("fin de la partie " + partie.id() + " impossible à planifier (" + e + "), verrous rendus"
                    + (gainDu == null ? "" : ", gain dû " + gainDu + " gardé pour la prochaine connexion"));
        }
        return new Resultat(null, tire, mise, gain, partie.id());
    }

    /** « trois:charbon charbon charbon charbon » : la combinaison puis les symboles des trois rouleaux. */
    static String resultat(ProfilSous profil, ResultatSous tirage) {
        StringBuilder texte = new StringBuilder(tirage.combinaison());
        for (int i : tirage.rouleaux()) {
            texte.append(' ').append(profil.symboles().get(i).id());
        }
        return texte.toString();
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
        try {
            if (gain > 0) {
                return this.gains.creer(joueur, gain, RAISON_PARTIE, partie, lignes).id();
            }
            if (!this.ecrivain.ajouter(lignes, null)) {
                dire("partie " + partie + " jouée mais pas écrite, l'écriture est arrêtée");
            }
        } catch (RuntimeException e) {
            dire("partie " + partie + " de " + joueur + " réglée mais son écriture a levé (" + e + ")"
                    + (gain > 0 ? ", gain de " + Prix.ecrire(gain) + " à vérifier dans les gains dus" : ""));
        }
        return null;
    }

    /** La mise est prise mais la partie ne peut pas se tirer : la réserve, la mise et les verrous sont rendus. */
    private void annuler(UUID joueur, Machine machine, Caisse caisse, long gainMax, long mise, RuntimeException cause) {
        try {
            caisse.liberer(gainMax);
        } catch (RuntimeException e) {
            cause.addSuppressed(e);
        }
        rembourser(joueur, mise, machine, cause);
        this.verrous.rendre(joueur, machine);
    }

    /** La mise revient par un gain dû, payé tout de suite si le joueur est là (sans l'attendre), sinon à sa connexion. */
    private void rembourser(UUID joueur, long mise, Machine machine, RuntimeException cause) {
        String partie = "partie annulée sur la machine " + machine.id() + " pour " + joueur + " (" + cause + "), mise de "
                + Prix.ecrire(mise);
        GainsDus.GainDu du;
        try {
            du = this.gains.creer(joueur, mise, RAISON_REMBOURSEMENT, null);
        } catch (RuntimeException e) {
            cause.addSuppressed(e);
            dire(partie + " PAS rendue, son remboursement n'a pas pu s'inscrire (" + e + ") : à rendre à la main");
            return;
        }
        try {
            this.gains.solder(du.id(), verse -> { });
        } catch (RuntimeException e) {
            cause.addSuppressed(e);
            dire(partie + " gardée en gain dû " + du.id() + " (" + e + "), versée à la prochaine connexion");
            return;
        }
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
                this.gains.solder(gainDu, verse -> suites.versement(fin, verse));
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
