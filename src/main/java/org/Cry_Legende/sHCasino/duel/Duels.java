package org.Cry_Legende.sHCasino.duel;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.Planificateur;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.argent.PorteMonnaie;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.donnees.Identifiants;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.parties.Refus;
import org.Cry_Legende.sHCasino.parties.ServiceParties;
import org.Cry_Legende.sHCasino.prix.Prix;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Les duels de Pile ou Face de toutes les tables, côté argent. Fil du serveur seulement.
 *
 * <ul>
 *   <li><b>Ouverture</b> : la mise de celui qui défie est prise puis aussitôt tenue en gain dû ({@link GainsDus#tenir}) : un
 *       arrêt brutal la rend à la connexion suivante, une fois. Aucune mise n'est acceptée tant que l'écriture en base ne
 *       suit pas.</li>
 *   <li><b>Acceptation</b> : la mise de l'adversaire est prise, le côté est tiré et tout est réglé en UN groupe d'écriture
 *       ({@link GainsDus#regler}) : mise tenue supprimée, gain du gagnant créé, une partie par joueur, le solde de la caisse.
 *       Un duel est soit entièrement remboursable, soit entièrement réglé. Le gain est versé quand la pièce retombe, ou à la
 *       connexion du gagnant.</li>
 *   <li><b>Annulation</b> : pendant l'attente seulement (annulée, expirée, table fermée ou retirée, plugin arrêté, tirage en
 *       panne), la mise tenue est rendue une fois ({@link GainsDus#rendre} : sa ligne supprimée en base, puis l'argent). Dès
 *       l'acceptation, rien n'annule plus le duel.</li>
 * </ul>
 *
 * <p>La caisse ne paie jamais un duel : elle reçoit seulement la part du propriétaire. Aucune tâche ne se répète : une
 * seconde de décompte est un appel planifié, la suivante se planifie seulement s'il le faut. Une étape planifiée, un clic
 * ou un menu qui tient un autre numéro de duel ne fait rien : l'acceptation, l'expiration et l'annulation qui arrivent dans
 * le même tick ne donnent qu'une seule issue.
 */
public final class Duels {

    /** Raison de la mise tenue (16 caractères au plus). */
    public static final String RAISON_MISE = "mise-duel";

    /** Pourquoi un duel ouvert finit sans pièce lancée : une ligne de console, et la ligne de chat de celui qui l'a ouvert. */
    public static final String EXPIRE = "personne n'a relevé le défi", ANNULE = "annulé par son joueur",
            FERMEE = "table fermée", RETIREE = "table retirée", ARRET = "plugin arrêté", PANNE = "tirage en panne";

    private static final int TICKS_PAR_SECONDE = 20;

    /** La caisse de l'île quand elle tient la place de l'adversaire (partie contre la caisse) : aucun joueur n'a ce numéro. */
    public static final UUID CAISSE = new UUID(0L, 0L);

    /** Ce que le joueur demande contre la caisse : sa mise et son côté, pris aux réglages qu'il a lus. */
    public record Pari(long mise, Duel.Cote cote, List<Long> permises, int paieCentiemes, Regles regles) {

        public Pari {
            Objects.requireNonNull(cote, "cote");
            Objects.requireNonNull(regles, "regles");
            permises = List.copyOf(permises);
        }
    }

    /** Ce que les règles du serveur disent d'un duel, pris à son ouverture et gardé jusqu'à sa fin. */
    public record Regles(BigDecimal taxePourcent, int attenteSecondes, int resultatSecondes) {

        public Regles {
            Objects.requireNonNull(taxePourcent, "taxePourcent");
        }

        public static Regles de(Settings s) {
            return new Regles(s.taxePourcent(), s.pileOuFace().attenteSecondes(), s.pileOuFace().resultatSecondes());
        }
    }

    /** Ce que celui qui défie ouvre, pris à l'ouverture et gardé jusqu'à la fin. */
    public record Ouverture(long mise, Duel.Cote cote, List<Long> permises, int commission, Regles regles) {

        public Ouverture {
            Objects.requireNonNull(cote, "cote");
            Objects.requireNonNull(regles, "regles");
            permises = List.copyOf(permises);
        }
    }

    /**
     * Le tirage réglé. {@code gainDu} : le numéro du gain dû du gagnant ; 0 quand aucun joueur n'est payé (la caisse a gagné).
     * Contre la caisse, {@link #CAISSE} tient la place de l'adversaire.
     */
    public record Reglement(Duel.Cote sortie, UUID gagnant, UUID perdant, Partage partage, long partieChallenger,
                            long partieAdversaire, long gainDu) {

        /** Vrai pour une partie contre la caisse. */
        public boolean contreLaCaisse() {
            return CAISSE.equals(this.gagnant) || CAISSE.equals(this.perdant);
        }

        /** Ce que le gagnant reçoit : le gain du joueur, ou la mise que la caisse garde quand elle gagne. */
        public long gainAffiche() {
            return CAISSE.equals(this.gagnant) ? this.partage.mise() : this.partage.gain();
        }
    }

    /** Ce que les joueurs voient et lisent d'un duel. Fil du serveur ; ce qui est levé ici est journalisé et ne change aucun argent. */
    public interface Suites {
        /** OUVERT : la mise est tenue. */
        void ouvert(Duel duel);

        /** Une seconde du décompte de passée ({@code secondesRestantes() > 0}). */
        void seconde(Duel duel);

        /** LANCER : tiré et réglé, l'animation part maintenant. */
        void accepte(Duel duel);

        /** RESULTAT : la pièce est retombée ; le versement suit. */
        void atterri(Duel duel);

        /** Le gain du gagnant une fois {@link GainsDus#solder} répondu ({@code verse} faux : gardé pour sa connexion). */
        void versement(Duel duel, boolean verse);

        /** La mise de celui qui défie rendue : {@code verse} payé maintenant, {@code garde} gardé pour sa connexion ; {@code raison} : une des constantes. */
        void rendu(Duel duel, UUID joueur, long verse, long garde, String raison);

        /** Retour au repos (après le résultat, ou après une mise rendue). */
        void repos(Duel duel);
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
    private final BiPredicate<UUID, UUID> visiteur;
    private final Suites suites;
    private final Consumer<String> journal;
    /** Le duel de chaque table, par numéro de machine. */
    private final Map<Long, Duel> duels = new LinkedHashMap<>();
    /** Le duel de chaque joueur : OUVERT pour celui qui défie, LANCER et RESULTAT pour les deux. */
    private final Map<UUID, Duel> parJoueur = new HashMap<>();
    private boolean arrete;

    /**
     * @param ecritureSaine faux quand une mise ne pourrait pas s'écrire (elle est alors refusée avant tout) : le même que celui
     *                      des machines à sous
     * @param visiteur      (joueur, île) : vrai quand le joueur peut jouer là (un visiteur, ou un membre de l'île quand
     *                      pile-ou-face.membres-jouent le permet) ; relu à chaque ouverture et à chaque acceptation
     * @param journal       lignes pour la console (le joueur n'en voit rien)
     */
    public Duels(Caisses caisses, PorteMonnaie argent, GainsDus gains, Planificateur planificateur, Tirage tirage,
                 LongSupplier horloge, BooleanSupplier ecritureSaine, BiPredicate<UUID, UUID> visiteur, Suites suites,
                 Consumer<String> journal) {
        this.caisses = Objects.requireNonNull(caisses, "caisses");
        this.argent = Objects.requireNonNull(argent, "argent");
        this.gains = Objects.requireNonNull(gains, "gains");
        this.planificateur = Objects.requireNonNull(planificateur, "planificateur");
        this.tirage = Objects.requireNonNull(tirage, "tirage");
        this.horloge = Objects.requireNonNull(horloge, "horloge");
        this.ecritureSaine = Objects.requireNonNull(ecritureSaine, "ecritureSaine");
        this.visiteur = Objects.requireNonNull(visiteur, "visiteur");
        this.suites = Objects.requireNonNull(suites, "suites");
        this.journal = Objects.requireNonNull(journal, "journal");
    }

    /** Le duel de la table, créé au repos s'il n'existe pas (jamais gardé pour une table retirée : un duel au repos neuf). */
    public Duel duel(Machine table) {
        FilPrincipal.verifier("duel de Pile ou Face");
        Duel duel = this.duels.get(table.id());
        if (duel != null) {
            return duel;
        }
        Duel neuf = new Duel(table, Duel.Cote.FACE);
        if (!table.retiree()) {
            this.duels.put(table.id(), neuf);
        }
        return neuf;
    }

    public Optional<Duel> de(Machine table) {
        FilPrincipal.verifier("duel de Pile ou Face");
        return Optional.ofNullable(this.duels.get(table.id()));
    }

    /** Le duel de ce joueur : OUVERT pour celui qui défie, LANCER et RESULTAT pour les deux. */
    public Optional<Duel> duJoueur(UUID joueur) {
        FilPrincipal.verifier("duel de Pile ou Face");
        return Optional.ofNullable(this.parJoueur.get(joueur));
    }

    // --- ouverture et acceptation --------------------------------------------------------------------------------------

    /**
     * Ouvre un duel : null quand il est ouvert, sinon le refus (rien n'a bougé). La mise est prise puis tenue en gain dû.
     *
     * @throws RuntimeException ou {@link Error} seulement si la mise ne peut pas être tenue : elle est alors rendue au joueur
     *                          avant que l'erreur reparte
     */
    public Refus ouvrir(UUID joueur, String nom, Machine table, Ouverture ouverture) {
        FilPrincipal.verifier("ouverture d'un duel");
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
        Duel duel = duel(table);
        switch (duel.phase()) {
            case OUVERT -> {
                return Refus.DUEL_PRIS;
            }
            case LANCER, RESULTAT -> {
                return Refus.OCCUPEE;
            }
            default -> { }
        }
        if (!this.visiteur.test(joueur, table.ile())) {
            return Refus.MEMBRE;
        }
        if (this.parJoueur.containsKey(joueur)) {
            return Refus.DUEL_EN_COURS;
        }
        long mise = ouverture.mise();
        if (!ouverture.permises().contains(mise)) {
            return Refus.MISE_RETIREE;
        }
        try {
            Partage.de(mise, ouverture.commission(), ouverture.regles().taxePourcent());
        } catch (RuntimeException e) {
            dire("duel refusé sur la table " + table.id() + ", sa mise de " + Prix.ecrire(mise) + " et sa commission de "
                    + ouverture.commission() + " % ne se partagent pas (" + e + ")");
            return Refus.INDISPONIBLE;
        }
        if (!assez(joueur, mise, table) || !prendre(joueur, mise, table)) {
            return Refus.SOLDE;
        }
        GainsDus.GainDu tenu;
        try {
            tenu = this.gains.tenir(joueur, mise, RAISON_MISE);
        } catch (RuntimeException | Error e) {
            // tenir ne lève qu'avant que sa ligne existe : rien en base à payer deux fois, la mise revient telle quelle
            rendreLaMise(joueur, mise, table, e);
            throw e;
        }
        duel.ouvrir(joueur, nom, ouverture.cote(), mise, ouverture.commission(), ouverture.regles(), tenu.id());
        this.parJoueur.put(joueur, duel);
        long numero = duel.numero();
        if (!planifier(TICKS_PAR_SECONDE, () -> seconde(duel, numero), duel)) {
            // plus rien ne se planifie (plugin en arrêt) : la mise revient tout de suite, sans rien montrer
            rendre(duel, ARRET, false);
            return Refus.INDISPONIBLE;
        }
        prevenir(duel, "ouvert", () -> this.suites.ouvert(duel));
        return null;
    }

    /**
     * Relève le duel ouvert numéroté {@code numero} (celui que le joueur a vu) : null quand il est réglé, sinon le refus
     * (rien n'a bougé). La mise de l'adversaire n'est jamais une ligne : elle fait partie du règlement, écrit dans le même
     * tick.
     *
     * @throws RuntimeException ou {@link Error} seulement si le règlement n'a pas pu s'écrire : la mise est alors rendue au
     *                          joueur avant que l'erreur reparte, le duel reste ouvert
     */
    public Refus accepter(UUID joueur, String nom, Machine table, long numero, int dureeLancerTicks) {
        FilPrincipal.verifier("acceptation d'un duel");
        Objects.requireNonNull(joueur, "joueur");
        if (this.pause.getAsBoolean()) {
            return Refus.PAUSE;
        }
        if (!this.ecritureSaine.getAsBoolean()) {
            return Refus.BASE;
        }
        if (this.arrete || table.retiree() || !table.ouverte()) {
            return Refus.INDISPONIBLE;
        }
        Duel duel = this.duels.get(table.id());
        if (duel == null || duel.phase() != Duel.Phase.OUVERT || duel.numero() != numero) {
            return Refus.DUEL_PRIS;
        }
        if (!this.visiteur.test(joueur, table.ile())) {
            return Refus.MEMBRE;
        }
        if (joueur.equals(duel.challenger()) || this.parJoueur.containsKey(joueur)) {
            return Refus.DUEL_EN_COURS;
        }
        long mise = duel.mise();
        Partage partage;
        try {
            partage = Partage.de(mise, duel.commission(), duel.regles().taxePourcent());
        } catch (RuntimeException e) {
            dire("duel de la table " + table.id() + " pas relevé, il ne se partage pas (" + e + ")");
            return Refus.INDISPONIBLE;
        }
        if (!assez(joueur, mise, table) || !prendre(joueur, mise, table)) {
            return Refus.SOLDE;
        }
        Duel.Cote sortie;
        try {
            sortie = this.tirage.entier(2) == 0 ? Duel.Cote.PILE : Duel.Cote.FACE;
        } catch (RuntimeException e) {
            // rien n'est réglé : la mise de l'adversaire revient tout de suite (aucune ligne), celle du défi par rendre
            rendreLaMise(joueur, mise, table, e);
            fermer(table, PANNE);
            dire("le côté du duel de la table " + table.id() + " n'a pas pu être tiré (" + e + ")");
            return Refus.INDISPONIBLE;
        }
        UUID challenger = duel.challenger();
        UUID gagnant = sortie == duel.cote() ? challenger : joueur;
        UUID perdant = gagnant.equals(challenger) ? joueur : challenger;
        long partieChallenger = Identifiants.prochain();
        long partieAdversaire = Identifiants.prochain();
        long date = this.horloge.getAsLong();
        Caisse caisse;
        long soldeApres;
        List<GainsDus.GainDu> nes;
        try {
            caisse = this.caisses.de(table.ile());
            soldeApres = Math.addExact(caisse.solde(), partage.part());
            long gain = partage.gain();
            List<Operation> avec = new ArrayList<>(3);
            avec.add(new Operation.PartieJouee(partieChallenger, table.id(), table.ile(), challenger, Modeles.PILE_OU_FACE, mise,
                    partage.taxeChallenger(), challenger.equals(gagnant) ? gain : 0, sortie.id(), date));
            avec.add(new Operation.PartieJouee(partieAdversaire, table.id(), table.ile(), joueur, Modeles.PILE_OU_FACE, mise,
                    partage.taxeAdversaire(), joueur.equals(gagnant) ? gain : 0, sortie.id(), date));
            avec.add(new Operation.SoldeCaisse(table.ile(), soldeApres, date));
            long partieGagnant = gagnant.equals(challenger) ? partieChallenger : partieAdversaire;
            nes = this.gains.regler(List.of(duel.tenu()),
                    List.of(new GainsDus.Nouveau(gagnant, gain, ServiceParties.RAISON_PARTIE, partieGagnant)), avec);
        } catch (RuntimeException | Error e) {
            // regler valide avant de rien changer : le duel reste ouvert, la mise de l'adversaire lui revient
            rendreLaMise(joueur, mise, table, e);
            dire("le duel de la table " + table.id() + " n'a pas pu se régler (" + e + ")");
            throw e;
        }
        try {
            if (partage.part() > 0) {
                caisse.encaisser(partage.part());
            }
            if (caisse.solde() != soldeApres) {
                dire("caisse de l'île " + table.ile() + " à " + Prix.ecrire(caisse.solde()) + " après le duel de la table "
                        + table.id() + ", " + Prix.ecrire(soldeApres) + " écrit en base");
            }
        } catch (RuntimeException e) {
            dire("caisse de l'île " + table.ile() + " pas réglée en mémoire après le duel de la table " + table.id() + " (" + e
                    + ") : la base a reçu un solde de " + Prix.ecrire(soldeApres) + " que la mémoire n'a pas, la prochaine"
                    + " écriture de cette caisse le remplacera");
        }
        duel.lancer(joueur, nom, new Reglement(sortie, gagnant, perdant, partage, partieChallenger, partieAdversaire,
                nes.getFirst().id()), dureeLancerTicks);
        this.parJoueur.put(joueur, duel);
        // casse, fermeture et réglages du propriétaire refusés jusqu'au repos
        table.occupee(true);
        long numeroLance = duel.numero();
        boolean planifie = planifier(dureeLancerTicks, () -> atterrir(duel, numeroLance), duel);
        prevenir(duel, "accepté", () -> this.suites.accepte(duel));
        if (!planifie) {
            atterrir(duel, numeroLance);
        }
        return null;
    }

    // --- contre la caisse -----------------------------------------------------------------------------------------------

    /**
     * Contre la caisse, sur une table au repos : la caisse réserve le gain, la mise du joueur est prise, le côté tiré, et tout
     * est réglé en UN groupe d'écriture ({@link GainsDus#regler}) : la partie, le gain dû s'il gagne, le solde de la caisse. La
     * pièce part comme pour un duel relevé, la caisse tenant la place de l'adversaire ({@link #CAISSE}, sous {@code nomCaisse}).
     * La taxe du serveur est prise sur ce que la caisse reçoit. Null quand la pièce part, sinon le refus (rien n'a bougé).
     *
     * @throws RuntimeException ou {@link Error} seulement si le règlement n'a pas pu s'écrire : la réserve est rendue à la
     *                          caisse et la mise au joueur avant que l'erreur reparte
     */
    public Refus contreLaCaisse(UUID joueur, String nom, String nomCaisse, Machine table, Pari pari, int dureeLancerTicks) {
        FilPrincipal.verifier("partie contre la caisse");
        Objects.requireNonNull(joueur, "joueur");
        Objects.requireNonNull(pari, "pari");
        if (this.pause.getAsBoolean()) {
            return Refus.PAUSE;
        }
        if (!this.ecritureSaine.getAsBoolean()) {
            return Refus.BASE;
        }
        if (this.arrete || table.retiree() || !table.ouverte()) {
            return Refus.INDISPONIBLE;
        }
        Duel duel = duel(table);
        if (duel.phase() != Duel.Phase.REPOS) {
            // un duel attend, ou une pièce est en l'air : une seule pièce par table
            return Refus.OCCUPEE;
        }
        if (!this.visiteur.test(joueur, table.ile())) {
            return Refus.MEMBRE;
        }
        if (this.parJoueur.containsKey(joueur)) {
            return Refus.DUEL_EN_COURS;
        }
        long mise = pari.mise();
        if (!pari.permises().contains(mise)) {
            return Refus.MISE_RETIREE;
        }
        Partage partage;
        try {
            partage = Partage.contreLaCaisse(mise, pari.paieCentiemes(), pari.regles().taxePourcent());
        } catch (RuntimeException e) {
            dire("partie contre la caisse refusée sur la table " + table.id() + ", sa mise de " + Prix.ecrire(mise)
                    + " ne se partage pas (" + e + ")");
            return Refus.INDISPONIBLE;
        }
        long gain = partage.gain();
        Caisse caisse = this.caisses.existante(table.ile()).orElse(null);
        if (caisse == null || caisse.disponible() < gain) {
            return Refus.CAISSE;
        }
        if (!assez(joueur, mise, table)) {
            return Refus.SOLDE;
        }
        if (!caisse.reserver(gain)) {
            return Refus.CAISSE;
        }
        if (!prendre(joueur, mise, table)) {
            caisse.liberer(gain);
            return Refus.SOLDE;
        }
        Duel.Cote sortie;
        try {
            sortie = this.tirage.entier(2) == 0 ? Duel.Cote.PILE : Duel.Cote.FACE;
        } catch (RuntimeException e) {
            caisse.liberer(gain);
            rendreLaMise(joueur, mise, table, e);
            dire("le côté de la partie contre la caisse de la table " + table.id() + " n'a pas pu être tiré (" + e + ")");
            return Refus.INDISPONIBLE;
        }
        boolean gagne = sortie == pari.cote();
        long paye = gagne ? gain : 0;
        long partie = Identifiants.prochain();
        long date = this.horloge.getAsLong();
        long soldeApres;
        List<GainsDus.GainDu> nes;
        try {
            soldeApres = Math.addExact(Math.subtractExact(caisse.solde(), paye), partage.part());
            List<Operation> avec = List.of(
                    new Operation.PartieJouee(partie, table.id(), table.ile(), joueur, Modeles.PILE_OU_FACE, mise,
                            partage.taxeChallenger(), paye, "caisse:" + sortie.id(), date),
                    new Operation.SoldeCaisse(table.ile(), soldeApres, date));
            nes = this.gains.regler(List.of(), gagne
                    ? List.of(new GainsDus.Nouveau(joueur, gain, ServiceParties.RAISON_PARTIE, partie)) : List.of(), avec);
        } catch (RuntimeException | Error e) {
            // regler valide avant de rien changer : la réserve revient à la caisse, la mise au joueur
            caisse.liberer(gain);
            rendreLaMise(joueur, mise, table, e);
            dire("la partie contre la caisse de la table " + table.id() + " n'a pas pu se régler (" + e + ")");
            throw e;
        }
        try {
            caisse.payerSurReserve(gain, paye);
            caisse.encaisser(partage.part());
            if (caisse.solde() != soldeApres) {
                dire("caisse de l'île " + table.ile() + " à " + Prix.ecrire(caisse.solde()) + " après la partie contre la caisse"
                        + " de la table " + table.id() + ", " + Prix.ecrire(soldeApres) + " écrit en base");
            }
        } catch (RuntimeException e) {
            dire("caisse de l'île " + table.ile() + " pas réglée en mémoire après la partie contre la caisse de la table "
                    + table.id() + " (" + e + ") : la base a reçu un solde de " + Prix.ecrire(soldeApres)
                    + " que la mémoire n'a pas, la prochaine écriture de cette caisse le remplacera");
        }
        // le duel passe par son ouverture sans la montrer (rien n'est tenu), puis la pièce part
        duel.ouvrir(joueur, nom, pari.cote(), mise, 0, pari.regles(), 0);
        duel.lancer(CAISSE, nomCaisse, new Reglement(sortie, gagne ? joueur : CAISSE, gagne ? CAISSE : joueur, partage, partie,
                0, gagne ? nes.getFirst().id() : 0), dureeLancerTicks);
        this.parJoueur.put(joueur, duel);
        table.occupee(true);
        long numeroLance = duel.numero();
        boolean planifie = planifier(dureeLancerTicks, () -> atterrir(duel, numeroLance), duel);
        prevenir(duel, "lancé contre la caisse", () -> this.suites.accepte(duel));
        if (!planifie) {
            atterrir(duel, numeroLance);
        }
        return null;
    }

    // --- annulation ----------------------------------------------------------------------------------------------------

    /** Celui qui a ouvert son duel l'annule : sa mise lui revient une fois, vrai. Tout autre cas : faux, rien. */
    public boolean annuler(UUID joueur, Machine table) {
        FilPrincipal.verifier("duel annulé");
        Duel duel = this.duels.get(table.id());
        if (duel == null || duel.phase() != Duel.Phase.OUVERT || !Objects.equals(duel.challenger(), joueur)) {
            return false;
        }
        rendre(duel, ANNULE, true);
        return true;
    }

    /** OUVERT : la mise est rendue ({@code raison}), retour au repos, vrai. Toute autre phase : faux, rien. */
    public boolean fermer(Machine table, String raison) {
        FilPrincipal.verifier("duel fermé");
        Duel duel = this.duels.get(table.id());
        if (duel == null || duel.phase() != Duel.Phase.OUVERT) {
            return false;
        }
        rendre(duel, raison, true);
        return true;
    }

    /**
     * La table s'en va ({@code Jeu.retrait}) : un duel ouvert rend sa mise ({@link #RETIREE}) ; pendant la pièce en l'air ou
     * le résultat, le gain est versé quand même à l'atterrissage. Le duel est ensuite oublié.
     */
    public void retrait(Machine table) {
        FilPrincipal.verifier("table de Pile ou Face retirée");
        if (this.arrete) {
            return;
        }
        Duel duel = this.duels.get(table.id());
        if (duel == null) {
            return;
        }
        if (duel.phase() == Duel.Phase.OUVERT) {
            rendre(duel, RETIREE, true);
        }
        if (duel.phase() == Duel.Phase.REPOS) {
            this.duels.remove(table.id(), duel);
        } else {
            duel.marquerRetiree();
        }
    }

    /**
     * Arrêt du plugin : chaque duel ouvert rend sa mise ({@link #ARRET}) ; les appels suivants et les étapes planifiées ne font
     * plus rien. Un duel déjà réglé garde son gain dû en base, payé à la connexion après le redémarrage.
     */
    public void arreter() {
        FilPrincipal.verifier("arrêt des duels");
        if (this.arrete) {
            return;
        }
        for (Duel duel : List.copyOf(this.duels.values())) {
            try {
                if (duel.phase() == Duel.Phase.OUVERT) {
                    rendre(duel, ARRET, true);
                }
            } catch (RuntimeException e) {
                dire("duel de la table " + duel.table().id() + " pas rendu à l'arrêt (" + e + ") : sa mise encore tenue est rendue"
                        + " à la connexion après le redémarrage");
            }
        }
        this.arrete = true;
    }

    // --- étapes planifiées ---------------------------------------------------------------------------------------------

    private void seconde(Duel duel, long numero) {
        if (this.arrete || duel.numero() != numero || duel.phase() != Duel.Phase.OUVERT) {
            return;
        }
        if (duel.decompter() > 0) {
            if (!planifier(TICKS_PAR_SECONDE, () -> seconde(duel, numero), duel)) {
                rendre(duel, ARRET, true);
                return;
            }
            prevenir(duel, "seconde", () -> this.suites.seconde(duel));
            return;
        }
        rendre(duel, EXPIRE, true);
    }

    /** La pièce est retombée : le côté se montre et le gain part, sans que le duel attende le versement. */
    private void atterrir(Duel duel, long numero) {
        if (this.arrete || duel.numero() != numero || duel.phase() != Duel.Phase.LANCER) {
            return;
        }
        Reglement reglement = duel.reglement();
        duel.atterrir();
        prevenir(duel, "atterri", () -> this.suites.atterri(duel));
        long id = reglement.gainDu();
        Consumer<Boolean> reponse = verse -> prevenir(duel, "versement", () -> this.suites.versement(duel, verse));
        try {
            if (id <= 0) {
                // la caisse a gagné : aucun joueur à payer
                reponse.accept(true);
            } else if (!this.gains.du(id)) {
                // revenu pendant la pièce en l'air : sa connexion l'a déjà payé, rien ne le paie une deuxième fois
                reponse.accept(true);
            } else {
                // déjà dans l'historique des parties : pas de ligne de console par gain versé (un versement refusé en a une)
                this.gains.solder(id, false, reponse);
            }
        } catch (RuntimeException e) {
            dire("gain dû " + id + " de " + reglement.gagnant() + " sur la table " + duel.table().id() + " pas payé à"
                    + " l'atterrissage (" + e + "), il reste dû jusqu'à la prochaine connexion");
        }
        int ticks = duel.regles().resultatSecondes() * TICKS_PAR_SECONDE;
        if (!planifier(ticks, () -> reposer(duel, numero), duel)) {
            reposer(duel, numero);
        }
    }

    /** Fin du résultat : retour au repos ; le duel d'une table retirée pendant la pièce s'oublie ici. */
    private void reposer(Duel duel, long numero) {
        if (this.arrete || duel.numero() != numero || duel.phase() != Duel.Phase.RESULTAT) {
            return;
        }
        Reglement reglement = duel.reglement();
        this.parJoueur.remove(reglement.gagnant(), duel);
        this.parJoueur.remove(reglement.perdant(), duel);
        duel.reposer();
        duel.table().occupee(false);
        prevenir(duel, "repos", () -> this.suites.repos(duel));
        if (duel.retiree()) {
            this.duels.remove(duel.table().id(), duel);
        }
    }

    // --- rendre une mise -------------------------------------------------------------------------------------------------

    /**
     * La mise tenue est rendue une fois : le duel revient au repos tout de suite (ce qui était planifié pour lui ne fait plus
     * rien, une autre issue du même tick ne trouve plus rien à faire), sa ligne est supprimée en base puis l'argent versé ; hors
     * ligne, la ligne reste et la connexion la paie.
     */
    private void rendre(Duel duel, String raison, boolean annonce) {
        Machine table = duel.table();
        UUID challenger = duel.challenger();
        long mise = duel.mise();
        long tenu = duel.tenu();
        this.parJoueur.remove(challenger, duel);
        duel.reposer();
        Consumer<Boolean> retour = verse -> {
            if (annonce) {
                prevenir(duel, "rendu", () -> this.suites.rendu(duel, challenger, verse ? mise : 0, verse ? 0 : mise, raison));
            }
        };
        try {
            this.gains.rendre(tenu, retour);
        } catch (RuntimeException e) {
            // GainsDus l'a remis dû : payé à la prochaine connexion du joueur
            dire("mise " + tenu + " du duel de la table " + table.id() + " pas rendue tout de suite (" + e + "), gardée pour la"
                    + " prochaine connexion");
            retour.accept(false);
        }
        dire("duel de la table " + table.id() + " annulé (" + raison + "), mise de " + Prix.ecrire(mise) + " rendue à " + challenger);
        if (annonce) {
            prevenir(duel, "repos", () -> this.suites.repos(duel));
        }
    }

    // --- outils ----------------------------------------------------------------------------------------------------------

    /** Le joueur a-t-il la mise ? Une économie qui lève vaut « non » : rien n'a bougé. */
    private boolean assez(UUID joueur, long mise, Machine table) {
        try {
            return this.argent.solde(joueur) >= mise;
        } catch (RuntimeException e) {
            dire("solde de " + joueur + " illisible sur la table " + table.id() + ", l'économie a levé " + e);
            return false;
        }
    }

    /** Une exception de l'économie veut dire qu'aucun argent n'a bougé (contrat de PorteMonnaie) : la mise est refusée. */
    private boolean prendre(UUID joueur, long mise, Machine table) {
        try {
            return this.argent.retirer(joueur, mise);
        } catch (RuntimeException e) {
            dire("mise de " + Prix.ecrire(mise) + " non prise à " + joueur + " sur la table " + table.id() + ", l'économie a levé " + e);
            return false;
        }
    }

    /** La mise est prise mais le duel n'avance pas : elle revient tout de suite au joueur, rien en base ne la doit. */
    private void rendreLaMise(UUID joueur, long mise, Machine table, Throwable cause) {
        String rendu;
        try {
            rendu = this.argent.deposer(joueur, mise) ? "rendue" : "PAS rendue, l'économie a refusé : à rendre au joueur à la main";
        } catch (RuntimeException e) {
            rendu = "PAS rendue, l'économie a levé " + e + " : à rendre au joueur à la main";
        }
        dire("mise de " + Prix.ecrire(mise) + " de " + joueur + " sur la table " + table.id() + " pas gardée pour le duel (" + cause
                + "), " + rendu);
    }

    /** Vrai quand l'étape est planifiée ; faux quand le serveur ne planifie plus rien (plugin en arrêt), ce qui est dit. */
    private boolean planifier(int ticks, Runnable etape, Duel duel) {
        try {
            this.planificateur.apres(ticks, etape);
            return true;
        } catch (RuntimeException e) {
            dire("étape du duel de la table " + duel.table().id() + " impossible à planifier (" + e + ")");
            return false;
        }
    }

    /** Ce qui se montre ne change jamais l'argent : une suite qui lève est dite à la console, et le duel continue. */
    private void prevenir(Duel duel, String quoi, Runnable appel) {
        try {
            appel.run();
        } catch (RuntimeException e) {
            dire("table " + duel.table().id() + ", ce qui se montre (" + quoi + ") a levé " + e + ", l'argent n'en dépend pas");
        }
    }

    private void dire(String message) {
        try {
            this.journal.accept(message);
        } catch (RuntimeException ignoree) {
            // un journal qui échoue ne doit pas défaire un duel
        }
    }

    // --- règles pures ----------------------------------------------------------------------------------------------------

    /**
     * Les mises qu'un visiteur peut prendre : le choix du propriétaire, dans l'ordre de {@code proposees} ; toutes celles de
     * {@code proposees} quand il n'a rien choisi ou qu'aucune de ses mises n'y est plus.
     */
    public static List<Long> misesPermises(List<Long> choisies, List<Long> proposees) {
        List<Long> permises = new ArrayList<>(proposees.size());
        for (long proposee : proposees) {
            if (choisies.contains(proposee)) {
                permises.add(proposee);
            }
        }
        return permises.isEmpty() ? List.copyOf(proposees) : List.copyOf(permises);
    }

    /** La commission d'une table : son profil lu comme un nombre entier quand c'en est une de {@code commissions}, sinon {@code parDefaut}. */
    public static int commission(String profil, List<Integer> commissions, int parDefaut) {
        try {
            int lue = Integer.parseInt(profil.trim());
            return commissions.contains(lue) ? lue : parDefaut;
        } catch (NumberFormatException e) {
            return parDefaut;
        }
    }

    /** « 5 % », avec l'espace insécable devant le signe. */
    public static String pourcent(int pourcent) {
        return pourcent + " %";
    }
}
