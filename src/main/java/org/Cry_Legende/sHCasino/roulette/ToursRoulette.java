package org.Cry_Legende.sHCasino.roulette;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.Planificateur;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.argent.PorteMonnaie;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.caisse.Taxe;
import org.Cry_Legende.sHCasino.donnees.Identifiants;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.Cry_Legende.sHCasino.jeux.roulette.Manche;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.Roue;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.parties.Refus;
import org.Cry_Legende.sHCasino.parties.ServiceParties;
import org.Cry_Legende.sHCasino.prix.Prix;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Les manches de roulette de toutes les tables, côté argent. Fil du serveur seulement.
 *
 * <ul>
 *   <li><b>Jeton</b> : la caisse de l'île réserve d'abord ce que ce jeton ajoute au pire numéro de la manche, puis le jeton
 *       est pris au joueur et aussitôt tenu en gain dû ({@link GainsDus#tenir}) : un arrêt brutal le rend à la connexion
 *       suivante, une fois. Le premier jeton ouvre le décompte ; aucun n'est accepté tant que l'écriture en base ne suit
 *       pas.</li>
 *   <li><b>« Rien ne va plus »</b> : le numéro est tiré et toute la manche est réglée en UN groupe d'écriture
 *       ({@link GainsDus#regler}) : jetons tenus supprimés, gains dus créés, une partie par joueur, le solde de la caisse, le
 *       record de la table. La manche est alors soit entièrement remboursable, soit entièrement réglée. Les gains sont versés
 *       quand la bille tombe, ou à la connexion du joueur.</li>
 *   <li><b>Annulation</b> : pendant les mises seulement (table fermée ou cassée, île supprimée, plugin arrêté, tirage en
 *       panne), chaque jeton est rendu une fois ({@link GainsDus#rendre} : sa ligne supprimée en base, puis l'argent ; hors
 *       ligne, payé à la connexion) et la réserve revient à la caisse. Dès « Rien ne va plus », rien n'annule plus la
 *       manche.</li>
 * </ul>
 *
 * <p>La réserve de la caisse vaut toujours le pire numéro de la manche ({@link Manche#pireCas()}) : la caisse paie
 * n'importe quel numéro, et un retrait du propriétaire est plafonné par {@link Caisse#disponible()}. Aucune tâche ne se
 * répète : une seconde de décompte est un appel planifié, la suivante se planifie seulement s'il le faut.
 */
public final class ToursRoulette {

    /** Raison des gains dus qui tiennent les jetons posés. */
    public static final String RAISON_JETON = "jeton";
    /** Pourquoi une manche en cours de mises est annulée (lignes de console). */
    public static final String FERMEE = "table fermée", RETIREE = "table retirée", ARRET = "plugin arrêté", PANNE = "tirage en panne";
    /** Le décompte d'une manche n'a pas pu se planifier (le serveur ne planifie plus rien : plugin en arrêt). */
    private static final String PLANIFICATION = "décompte impossible à planifier";
    /** Les derniers numéros sortis gardés par table. */
    public static final int DERNIERS = 8;

    private static final int TICKS_PAR_SECONDE = 20;

    /** Les règles du serveur au premier jeton ; une manche garde les siennes jusqu'au bout. */
    public record Regles(BigDecimal taxePourcent, int decompteSecondes, int jetonsMax, int resultatSecondes) {

        public Regles {
            Objects.requireNonNull(taxePourcent, "taxePourcent");
        }

        public static Regles de(Settings s) {
            return new Regles(s.taxePourcent(), s.decompteRouletteSecondes(), s.jetonsMaxParJoueur(), s.resultatRouletteSecondes());
        }
    }

    /** Ce qu'une manche prend à son premier jeton et garde jusqu'au bout. */
    public record Ouverture(ProfilRoulette profil, long jeton, Regles regles, int dureeTirageTicks) {

        public Ouverture {
            Objects.requireNonNull(profil, "profil");
            Objects.requireNonNull(regles, "regles");
            if (jeton <= 0) {
                throw new IllegalArgumentException("la valeur d'un jeton doit être positive (" + jeton + " donné)");
            }
        }
    }

    /**
     * Le numéro tiré et la manche réglée, montants en centimes, par joueur dans l'ordre de leur premier jeton ; un joueur qui
     * ne gagne rien n'est pas dans {@code gains}. {@code recordAvant} est le record de la table avant la manche,
     * {@code recordJoueur} le joueur qui l'a battu (null si personne).
     */
    public record Reglement(String numero, Roue.Couleur couleur, Map<UUID, Long> mises, Map<UUID, Long> taxes,
                            Map<UUID, Long> gains, long recordAvant, UUID recordJoueur) {

        public Reglement {
            Objects.requireNonNull(numero, "numero");
            Objects.requireNonNull(couleur, "couleur");
            mises = figer(mises);
            taxes = figer(taxes);
            gains = figer(gains);
        }

        private static Map<UUID, Long> figer(Map<UUID, Long> montants) {
            return Collections.unmodifiableMap(new LinkedHashMap<>(montants));
        }
    }

    /** Ce qui se montre et se dit d'une manche ; fil du serveur ; ce qu'une méthode lève est journalisé et ne change rien. */
    public interface Suites {
        /** Un jeton posé ou repris (le premier ouvre le décompte, le dernier repris le ferme). */
        void mises(Tour tour, UUID joueur);

        /** Une seconde du décompte est passée ({@code tour.secondesRestantes() > 0}). */
        void seconde(Tour tour);

        /** « Rien ne va plus » : tiré et réglé ({@code tour.reglement()}), l'animation part maintenant. */
        void tirage(Tour tour);

        /** La bille est tombée : le numéro se montre ; versement suit pour chaque gagnant. */
        void resultat(Tour tour);

        /**
         * Le gain d'un gagnant une fois que GainsDus a répondu ({@code verse} faux : gardé pour sa prochaine connexion). Un
         * gagnant revenu pendant la bille a été payé par sa connexion : il reçoit {@code verse} vrai sans second versement.
         */
        void versement(Tour tour, UUID joueur, long gain, boolean verse);

        /**
         * Des jetons rendus à un joueur (un repris, ou {@code annulee} : la manche est annulée) : {@code verse} payé
         * maintenant, {@code garde} gardé pour sa connexion. Une seule fois par joueur et par annulation.
         */
        void rendus(Tour tour, UUID joueur, long verse, long garde, boolean annulee);

        /** Retour au repos (fin du résultat, dernier jeton repris, manche annulée). */
        void attente(Tour tour);
    }

    private final Caisses caisses;
    private final PorteMonnaie argent;
    private final GainsDus gains;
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
    private final Suites suites;
    private final Consumer<String> journal;
    /** Le tour de chaque table, par numéro de machine. */
    private final Map<Long, Tour> tours = new LinkedHashMap<>();
    private boolean arrete;

    /**
     * @param horloge       millisecondes : dates des lignes
     * @param ecritureSaine faux quand un jeton ne pourrait pas s'écrire (il est alors refusé avant tout) : le même que celui
     *                      des machines à sous
     * @param serveur       nom du serveur, écrit avec la table quand son record change
     * @param journal       lignes pour la console (le joueur n'en voit rien)
     */
    public ToursRoulette(Caisses caisses, PorteMonnaie argent, GainsDus gains, Planificateur planificateur, Tirage tirage,
                         LongSupplier horloge, BooleanSupplier ecritureSaine, String serveur, Suites suites,
                         Consumer<String> journal) {
        this.caisses = Objects.requireNonNull(caisses, "caisses");
        this.argent = Objects.requireNonNull(argent, "argent");
        this.gains = Objects.requireNonNull(gains, "gains");
        this.planificateur = Objects.requireNonNull(planificateur, "planificateur");
        this.tirage = Objects.requireNonNull(tirage, "tirage");
        this.horloge = Objects.requireNonNull(horloge, "horloge");
        this.ecritureSaine = Objects.requireNonNull(ecritureSaine, "ecritureSaine");
        this.serveur = Objects.requireNonNull(serveur, "serveur");
        this.suites = Objects.requireNonNull(suites, "suites");
        this.journal = Objects.requireNonNull(journal, "journal");
    }

    /** Le tour de la table, créé au repos s'il n'existe pas (jamais gardé pour une table retirée : un tour au repos neuf). */
    public Tour tour(Machine table) {
        FilPrincipal.verifier("manche de roulette");
        Tour tour = this.tours.get(table.id());
        if (tour != null) {
            return tour;
        }
        Tour neuf = new Tour(table);
        if (!table.retiree()) {
            this.tours.put(table.id(), neuf);
        }
        return neuf;
    }

    public Optional<Tour> de(Machine table) {
        FilPrincipal.verifier("manche de roulette");
        return Optional.ofNullable(this.tours.get(table.id()));
    }

    /**
     * Un jeton du joueur sur ce type de mise ; null quand il est posé, sinon le refus (rien n'a bougé). Au repos, la manche
     * prend {@code ouverture} ; pendant les mises, elle garde celle de son premier jeton.
     *
     * @throws RuntimeException ou {@link Error} seulement si le jeton ne peut pas être tenu en gain dû : il est alors rendu au
     *                          joueur et sa réserve à la caisse avant que l'erreur reparte
     */
    public Refus poser(UUID joueur, Machine table, String typeId, Ouverture ouverture) {
        FilPrincipal.verifier("jeton de roulette");
        Objects.requireNonNull(joueur, "joueur");
        Objects.requireNonNull(ouverture, "ouverture");
        if (this.pause.getAsBoolean()) {
            return Refus.PAUSE;
        }
        if (!this.ecritureSaine.getAsBoolean()) {
            return Refus.BASE;
        }
        if (this.arrete || table.retiree() || !table.ouverte()) {
            return Refus.INDISPONIBLE;
        }
        Tour tour = tour(table);
        if (tour.phase() == Tour.Phase.TIRAGE || tour.phase() == Tour.Phase.RESULTAT) {
            return Refus.MISES_FERMEES;
        }
        boolean ouvre = tour.phase() == Tour.Phase.ATTENTE;
        Ouverture ouvertureTour = ouvre ? ouverture : tour.ouverture();
        if (!Tour.aLeType(ouvertureTour.profil(), typeId)) {
            return Refus.INDISPONIBLE;
        }
        // au repos, la manche est préparée ici ; elle ne devient celle de la table qu'une fois le jeton tenu
        Manche manche = ouvre ? new Manche(ouvertureTour.profil(), ouvertureTour.jeton()) : tour.mancheEnCours();
        if (manche.jetons(joueur) >= ouvertureTour.regles().jetonsMax()) {
            return Refus.JETONS_MAX;
        }
        Caisse caisse = this.caisses.existante(table.ile()).orElse(null);
        if (caisse == null) {
            return Refus.CAISSE;
        }
        long enPlus;
        try {
            enPlus = Math.max(0, Math.subtractExact(manche.pireCasAvec(typeId), tour.reserve()));
        } catch (ArithmeticException e) {
            return Refus.CAISSE;
        }
        if (enPlus > 0 && !caisse.reserver(enPlus)) {
            return Refus.CAISSE;
        }
        long jeton = ouvertureTour.jeton();
        if (!assez(joueur, jeton, table) || !prendre(joueur, jeton, table)) {
            caisse.liberer(enPlus);
            return Refus.SOLDE;
        }
        GainsDus.GainDu tenu;
        try {
            tenu = this.gains.tenir(joueur, jeton, RAISON_JETON);
        } catch (RuntimeException | Error e) {
            // tenir ne lève qu'avant que sa ligne existe : rien en base à payer deux fois, le jeton revient tel quel
            rendreLeJeton(joueur, jeton, table, e);
            caisse.liberer(enPlus);
            throw e;
        }
        manche.poser(joueur, typeId);
        tour.tenir(joueur, tenu.id(), enPlus);
        if (ouvre) {
            tour.ouvrir(manche, ouvertureTour);
            int numero = tour.numero();
            if (!planifier(TICKS_PAR_SECONDE, () -> seconde(tour, numero), tour)) {
                // plus rien ne se planifie (plugin en arrêt) : la manche qui vient de s'ouvrir rend son jeton tout de suite ;
                // jamais annoncée, elle part sans rien montrer, le joueur ne lit que le refus de son jeton
                annuler(tour, PLANIFICATION, false);
                return Refus.INDISPONIBLE;
            }
        }
        prevenir(tour, "mises", () -> this.suites.mises(tour, joueur));
        return null;
    }

    /**
     * Reprend un jeton du joueur sur ce type de mise (pendant les mises seulement) : son dernier jeton tenu quitte la manche
     * et lui est rendu, la réserve redescend au nouveau pire numéro. Faux quand il n'en a pas là.
     */
    public boolean reprendre(UUID joueur, Machine table, String typeId) {
        FilPrincipal.verifier("jeton de roulette repris");
        if (this.arrete) {
            return false;
        }
        Tour tour = this.tours.get(table.id());
        if (tour == null || tour.phase() != Tour.Phase.MISES || !tour.aLeType(typeId)
                || !tour.mancheEnCours().retirer(joueur, typeId)) {
            return false;
        }
        Long id = tour.reprendre(joueur);
        long jeton = tour.jeton();
        long pire = tour.mancheEnCours().pireCas();
        liberer(table, tour.reserve() - pire);
        tour.reserve(pire);
        boolean vide = tour.mancheEnCours().vide();
        if (vide) {
            // la seconde déjà planifiée meurt avec la manche
            tour.oublierLaManche();
        }
        if (id == null) {
            dire("jeton repris sur la table " + table.id() + " par " + joueur + " sans jeton tenu à rendre");
        } else {
            rendre(table, id, verse -> prevenir(tour, "rendus",
                    () -> this.suites.rendus(tour, joueur, verse ? jeton : 0, verse ? 0 : jeton, false)));
        }
        if (vide) {
            prevenir(tour, "attente", () -> this.suites.attente(tour));
        } else {
            prevenir(tour, "mises", () -> this.suites.mises(tour, joueur));
        }
        return true;
    }

    /** Pendant les mises : chaque jeton rendu une fois, la réserve libérée, retour au repos, vrai. Dans toute autre phase : rien, faux. */
    public boolean annuler(Machine table, String raison) {
        FilPrincipal.verifier("manche de roulette annulée");
        Tour tour = this.tours.get(table.id());
        return tour != null && annuler(tour, raison);
    }

    /**
     * La table s'en va ({@code Jeu.retrait}) : pendant les mises, la manche est annulée ({@link #RETIREE}) ; pendant la bille
     * ou le numéro sorti, les gains sont versés quand même à la fin de la bille. Le tour est ensuite oublié.
     */
    public void retrait(Machine table) {
        FilPrincipal.verifier("table de roulette retirée");
        if (this.arrete) {
            return;
        }
        Tour tour = this.tours.get(table.id());
        if (tour == null) {
            return;
        }
        switch (tour.phase()) {
            case MISES -> {
                annuler(tour, RETIREE);
                this.tours.remove(table.id(), tour);
            }
            case ATTENTE -> this.tours.remove(table.id(), tour);
            case TIRAGE, RESULTAT -> tour.marquerRetiree();
        }
    }

    /**
     * Arrêt du plugin : chaque manche en cours de mises est annulée ({@link #ARRET}) ; les appels suivants et les étapes
     * planifiées ne font plus rien. Une manche déjà réglée garde ses gains dus en base, payés à la connexion après le
     * redémarrage.
     */
    public void arreter() {
        FilPrincipal.verifier("arrêt des manches de roulette");
        if (this.arrete) {
            return;
        }
        this.arrete = true;
        for (Tour tour : List.copyOf(this.tours.values())) {
            try {
                annuler(tour, ARRET);
            } catch (RuntimeException e) {
                dire("manche de la table " + tour.table().id() + " pas annulée à l'arrêt (" + e + ") : ses jetons encore tenus"
                        + " sont rendus à la connexion après le redémarrage");
            }
        }
    }

    // --- étapes planifiées -------------------------------------------------------------------------------------------

    private void seconde(Tour tour, int numero) {
        if (this.arrete || tour.numero() != numero || tour.phase() != Tour.Phase.MISES) {
            return;
        }
        if (tour.decompter() > 0) {
            if (!planifier(TICKS_PAR_SECONDE, () -> seconde(tour, numero), tour)) {
                annuler(tour, PLANIFICATION);
                return;
            }
            prevenir(tour, "seconde", () -> this.suites.seconde(tour));
            return;
        }
        tirer(tour);
    }

    /** Les chiffres d'une manche au numéro tiré, calculés avant que rien ne bouge. */
    private record Chiffres(Caisse caisse, Roue.Couleur couleur, Map<UUID, Long> mises, Map<UUID, Long> taxes,
                            Map<UUID, Long> gains, long sommeGains, long sommeNettes, long soldeApres) {
    }

    /** « Rien ne va plus » : le numéro est tiré et toute la manche réglée tout de suite, en un seul groupe d'écriture. */
    private void tirer(Tour tour) {
        Machine table = tour.table();
        Ouverture ouverture = tour.ouverture();
        String numero;
        try {
            numero = ouverture.profil().roue().tirer(this.tirage);
        } catch (RuntimeException e) {
            annuler(tour, PANNE);
            dire("le numéro de la table " + table.id() + " n'a pas pu être tiré (" + e + ")");
            return;
        }
        Chiffres chiffres;
        try {
            chiffres = chiffres(tour, numero);
        } catch (RuntimeException e) {
            annuler(tour, PANNE);
            dire("la manche de la table " + table.id() + " n'a pas pu se compter au numéro " + numero + " (" + e + ")");
            return;
        }
        long date = this.horloge.getAsLong();
        Machine.RecordGain avant = table.record();
        UUID recordJoueur = null;
        long plusGros = avant.gain();
        for (Map.Entry<UUID, Long> gain : chiffres.gains().entrySet()) {
            if (gain.getValue() > plusGros) {
                plusGros = gain.getValue();
                recordJoueur = gain.getKey();
            }
        }
        if (recordJoueur != null) {
            table.record(new Machine.RecordGain(plusGros, recordJoueur, date));
        }
        String resultat = numero + " " + mot(chiffres.couleur());
        List<Operation> avec = new ArrayList<>();
        List<GainsDus.Nouveau> nouveaux = new ArrayList<>();
        List<UUID> gagnants = new ArrayList<>();
        for (Map.Entry<UUID, Long> mise : chiffres.mises().entrySet()) {
            UUID joueur = mise.getKey();
            long partie = Identifiants.prochain();
            long gain = chiffres.gains().getOrDefault(joueur, 0L);
            avec.add(new Operation.PartieJouee(partie, table.id(), table.ile(), joueur, Modeles.ROULETTE, mise.getValue(),
                    chiffres.taxes().get(joueur), gain, resultat, date));
            if (gain > 0) {
                nouveaux.add(new GainsDus.Nouveau(joueur, gain, ServiceParties.RAISON_PARTIE, partie));
                gagnants.add(joueur);
            }
        }
        avec.add(new Operation.SoldeCaisse(table.ile(), chiffres.soldeApres(), date));
        if (recordJoueur != null) {
            avec.add(table.instantane(this.serveur));
        }
        List<Long> tenus = new ArrayList<>();
        tour.tenus().values().forEach(tenus::addAll);
        List<GainsDus.GainDu> nes;
        try {
            nes = this.gains.regler(tenus, nouveaux, avec);
        } catch (RuntimeException e) {
            // regler ne change rien quand il lève : les jetons sont toujours tenus, la manche les rend
            table.record(avant);
            annuler(tour, PANNE);
            dire("la manche de la table " + table.id() + " n'a pas pu se régler (" + e + ")");
            return;
        }
        Caisse caisse = chiffres.caisse();
        try {
            caisse.payerSurReserve(tour.reserve(), chiffres.sommeGains());
            if (chiffres.sommeNettes() > 0) {
                caisse.encaisser(chiffres.sommeNettes());
            }
            if (caisse.solde() != chiffres.soldeApres()) {
                dire("caisse de l'île " + table.ile() + " à " + Prix.ecrire(caisse.solde()) + " après la manche de la table "
                        + table.id() + ", " + Prix.ecrire(chiffres.soldeApres()) + " écrit en base");
            }
        } catch (RuntimeException e) {
            // chiffres a vérifié la réserve et les montants avant que rien ne s'écrive : ceci ne devrait jamais arriver
            dire("caisse de l'île " + table.ile() + " pas réglée en mémoire après la manche de la table " + table.id() + " (" + e
                    + ") : la base a reçu un solde de " + Prix.ecrire(chiffres.soldeApres()) + " que la mémoire n'a pas, la"
                    + " prochaine écriture de cette caisse le remplacera");
        }
        Map<UUID, Long> aVerser = new LinkedHashMap<>();
        for (int i = 0; i < gagnants.size(); i++) {
            aVerser.put(gagnants.get(i), nes.get(i).id());
        }
        tour.regler(new Reglement(numero, chiffres.couleur(), chiffres.mises(), chiffres.taxes(), chiffres.gains(), avant.gain(),
                recordJoueur), aVerser);
        // casse et réglages du propriétaire refusés jusqu'au repos
        table.occupee(true);
        int etape = tour.numero();
        boolean planifie = planifier(ouverture.dureeTirageTicks(), () -> resultat(tour, etape), tour);
        prevenir(tour, "tirage", () -> this.suites.tirage(tour));
        if (!planifie) {
            resultat(tour, etape);
        }
    }

    /**
     * Les montants de la manche au numéro tiré ; lève, sans rien changer, si quelque chose ne tient pas : la caisse doit
     * encore tenir toute la réserve de la manche, qui couvre ses gains, pour que son solde en mémoire suive celui écrit.
     */
    private Chiffres chiffres(Tour tour, String numero) {
        Machine table = tour.table();
        Caisse caisse = this.caisses.existante(table.ile())
                .orElseThrow(() -> new IllegalStateException("l'île " + table.ile() + " n'a plus de caisse"));
        if (caisse.reserve() < tour.reserve()) {
            throw new IllegalStateException("la caisse de l'île " + table.ile() + " ne réserve plus que " + caisse.reserve()
                    + " pour les " + tour.reserve() + " de la manche");
        }
        Roue.Couleur couleur = tour.profil().roue().couleur(numero);
        Map<UUID, Long> gains = tour.mancheEnCours().gains(numero);
        Map<UUID, Long> mises = tour.mancheEnCours().mises();
        Map<UUID, Long> taxes = new LinkedHashMap<>();
        long sommeGains = 0;
        long sommeNettes = 0;
        for (Map.Entry<UUID, Long> mise : mises.entrySet()) {
            // la taxe de chaque joueur sur sa propre mise : chaque partie porte la sienne et leur somme est exacte
            long taxe = Taxe.sur(mise.getValue(), tour.ouverture().regles().taxePourcent());
            taxes.put(mise.getKey(), taxe);
            sommeNettes = Math.addExact(sommeNettes, Math.subtractExact(mise.getValue(), taxe));
        }
        for (long gain : gains.values()) {
            sommeGains = Math.addExact(sommeGains, gain);
        }
        if (sommeGains > tour.reserve()) {
            throw new IllegalStateException("les gains (" + sommeGains + ") dépassent la réserve de la manche (" + tour.reserve() + ")");
        }
        long soldeApres = Math.addExact(Math.subtractExact(caisse.solde(), sommeGains), sommeNettes);
        return new Chiffres(caisse, couleur, mises, taxes, gains, sommeGains, sommeNettes, soldeApres);
    }

    /** La bille est tombée : le numéro se montre et chaque gain part, sans que la manche attende les versements. */
    private void resultat(Tour tour, int numero) {
        if (this.arrete || tour.numero() != numero || tour.phase() != Tour.Phase.TIRAGE) {
            return;
        }
        Reglement reglement = tour.reglement();
        tour.montrer(reglement.numero());
        prevenir(tour, "résultat", () -> this.suites.resultat(tour));
        for (Map.Entry<UUID, Long> du : tour.aVerser().entrySet()) {
            UUID joueur = du.getKey();
            long id = du.getValue();
            long gain = reglement.gains().get(joueur);
            Consumer<Boolean> reponse = verse -> prevenir(tour, "versement", () -> this.suites.versement(tour, joueur, gain, verse));
            try {
                if (!this.gains.du(id)) {
                    // revenu pendant la bille : sa connexion l'a déjà payé, rien ne le paie une deuxième fois
                    reponse.accept(true);
                    continue;
                }
                // déjà dans l'historique des parties : pas de ligne de console par gain versé (un versement refusé en a une)
                this.gains.solder(id, false, reponse);
            } catch (RuntimeException e) {
                dire("gain dû " + id + " de " + joueur + " sur la table " + tour.table().id() + " pas payé à la fin de la bille ("
                        + e + "), il reste dû jusqu'à la prochaine connexion");
            }
        }
        int ticks = tour.ouverture().regles().resultatSecondes() * TICKS_PAR_SECONDE;
        if (!planifier(ticks, () -> attente(tour, numero), tour)) {
            attente(tour, numero);
        }
    }

    /** Fin du numéro sorti : retour au repos ; le tour d'une table retirée pendant la bille s'oublie ici. */
    private void attente(Tour tour, int numero) {
        if (this.arrete || tour.numero() != numero || tour.phase() != Tour.Phase.RESULTAT) {
            return;
        }
        tour.reposer();
        tour.table().occupee(false);
        prevenir(tour, "attente", () -> this.suites.attente(tour));
        if (tour.retiree()) {
            this.tours.remove(tour.table().id(), tour);
        }
    }

    // --- annulation ----------------------------------------------------------------------------------------------------

    private boolean annuler(Tour tour, String raison) {
        return annuler(tour, raison, true);
    }

    /**
     * Pendant les mises : la manche est oubliée (ce qui était planifié pour elle ne fait plus rien), la réserve revient à la
     * caisse, chaque jeton tenu est rendu une fois, puis une ligne de console et le retour au repos. Faux dans toute autre
     * phase, sans rien faire. {@code annoncee} faux pour une manche que les suites n'ont jamais vue s'ouvrir (son premier
     * jeton n'a pas pu planifier le décompte) : rien ne se montre, le jeton revient quand même.
     */
    private boolean annuler(Tour tour, String raison, boolean annoncee) {
        if (tour.phase() != Tour.Phase.MISES) {
            return false;
        }
        Machine table = tour.table();
        Map<UUID, List<Long>> tenus = tour.tenus();
        long jeton = tour.jeton();
        long reserve = tour.reserve();
        tour.oublierLaManche();
        liberer(table, reserve);
        int rendus = 0;
        for (Map.Entry<UUID, List<Long>> siens : tenus.entrySet()) {
            Consumer<Boolean> retour = annoncee ? new Retour(tour, siens.getKey(), jeton, siens.getValue().size()) : verse -> { };
            for (long id : siens.getValue()) {
                rendre(table, id, retour);
                rendus++;
            }
        }
        if (!annoncee) {
            dire("manche de la table " + table.id() + " pas ouverte (" + raison + "), " + rendus + " jeton rendu");
            return true;
        }
        dire("manche annulée sur la table " + table.id() + " (" + raison + "), " + rendus + " jetons rendus");
        prevenir(tour, "attente", () -> this.suites.attente(tour));
        return true;
    }

    /** Les réponses des jetons rendus d'un joueur, comptées : un seul {@link Suites#rendus} quand toutes sont là. */
    private final class Retour implements Consumer<Boolean> {
        private final Tour tour;
        private final UUID joueur;
        private final long jeton;
        private final int attendus;
        private int verses;
        private int gardes;

        Retour(Tour tour, UUID joueur, long jeton, int attendus) {
            this.tour = tour;
            this.joueur = joueur;
            this.jeton = jeton;
            this.attendus = attendus;
        }

        @Override
        public void accept(Boolean verse) {
            if (this.verses + this.gardes >= this.attendus) {
                return;
            }
            if (verse) {
                this.verses++;
            } else {
                this.gardes++;
            }
            if (this.verses + this.gardes == this.attendus) {
                prevenir(this.tour, "rendus", () -> suites.rendus(this.tour, this.joueur, this.verses * this.jeton,
                        this.gardes * this.jeton, true));
            }
        }
    }

    /** Rend un jeton tenu ; s'il ne part pas tout de suite, il reste dû et la réponse dit « gardé ». */
    private void rendre(Machine table, long id, Consumer<Boolean> apres) {
        try {
            this.gains.rendre(id, apres);
        } catch (RuntimeException e) {
            // GainsDus l'a remis dû : payé à la prochaine connexion du joueur
            dire("jeton " + id + " de la table " + table.id() + " pas rendu tout de suite (" + e + "), gardé pour la prochaine"
                    + " connexion");
            apres.accept(false);
        }
    }

    // --- outils --------------------------------------------------------------------------------------------------------

    /** Le joueur a-t-il le jeton ? Une économie qui lève vaut « non » : rien n'a bougé. */
    private boolean assez(UUID joueur, long jeton, Machine table) {
        try {
            return this.argent.solde(joueur) >= jeton;
        } catch (RuntimeException e) {
            dire("solde de " + joueur + " illisible sur la table " + table.id() + ", l'économie a levé " + e);
            return false;
        }
    }

    /** Une exception de l'économie veut dire qu'aucun argent n'a bougé (contrat de PorteMonnaie) : le jeton est refusé. */
    private boolean prendre(UUID joueur, long jeton, Machine table) {
        try {
            return this.argent.retirer(joueur, jeton);
        } catch (RuntimeException e) {
            dire("jeton de " + Prix.ecrire(jeton) + " non pris à " + joueur + " sur la table " + table.id() + ", l'économie a levé "
                    + e);
            return false;
        }
    }

    /** Le jeton est pris mais n'a pas pu être tenu : il revient tout de suite au joueur, rien en base ne le doit. */
    private void rendreLeJeton(UUID joueur, long jeton, Machine table, Throwable cause) {
        String rendu;
        try {
            rendu = this.argent.deposer(joueur, jeton) ? "rendu" : "PAS rendu, l'économie a refusé : à rendre au joueur à la main";
        } catch (RuntimeException e) {
            rendu = "PAS rendu, l'économie a levé " + e + " : à rendre au joueur à la main";
        }
        dire("jeton de " + Prix.ecrire(jeton) + " de " + joueur + " sur la table " + table.id() + " pas tenu en gain dû (" + cause
                + "), " + rendu);
    }

    /** Rend à la caisse de l'île une réserve dont la manche n'a plus besoin. */
    private void liberer(Machine table, long montant) {
        if (montant <= 0) {
            return;
        }
        try {
            Caisse caisse = this.caisses.existante(table.ile()).orElse(null);
            if (caisse == null) {
                dire("réserve de " + Prix.ecrire(montant) + " de la table " + table.id() + " sans caisse à qui revenir");
                return;
            }
            caisse.liberer(montant);
        } catch (RuntimeException e) {
            dire("réserve de " + Prix.ecrire(montant) + " de la table " + table.id() + " pas rendue à la caisse (" + e + ")");
        }
    }

    /** Vrai quand l'étape est planifiée ; faux quand le serveur ne planifie plus rien (plugin en arrêt), ce qui est dit. */
    private boolean planifier(int ticks, Runnable etape, Tour tour) {
        try {
            this.planificateur.apres(ticks, etape);
            return true;
        } catch (RuntimeException e) {
            dire("étape de la manche de la table " + tour.table().id() + " impossible à planifier (" + e + ")");
            return false;
        }
    }

    /** Ce qui se montre ne change jamais l'argent : une suite qui lève est dite à la console, et la manche continue. */
    private void prevenir(Tour tour, String quoi, Runnable appel) {
        try {
            appel.run();
        } catch (RuntimeException e) {
            dire("table " + tour.table().id() + ", ce qui se montre (" + quoi + ") a levé " + e + ", l'argent n'en dépend pas");
        }
    }

    /** Le mot de la couleur dans le résultat écrit en base : « 17 noir », « 0 vert ». */
    static String mot(Roue.Couleur couleur) {
        return switch (couleur) {
            case VERT -> "vert";
            case ROUGE -> "rouge";
            case NOIR -> "noir";
        };
    }

    private void dire(String message) {
        try {
            this.journal.accept(message);
        } catch (RuntimeException ignoree) {
            // un journal qui échoue ne doit pas défaire une manche
        }
    }
}
