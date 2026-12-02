package org.Cry_Legende.sHCasino.caisse;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.argent.PorteMonnaie;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Identifiants;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.Cry_Legende.sHCasino.prix.Prix;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/**
 * Le guichet de la caisse d'une île : le propriétaire y met de l'argent ou en retire. Chaque opération est une seule
 * transaction en base, avec la ligne du mouvement et le nouveau solde de la caisse.
 *
 * <ul>
 *   <li><b>Dépôt</b> : l'argent est pris au joueur d'abord (rien n'est créé s'il ne l'a pas), puis la caisse le reçoit, et
 *       {@code [MouvementCaisse, SoldeCaisse]} part en un groupe.</li>
 *   <li><b>Retrait</b> : au plus ce qui est disponible, jamais ce que les parties en cours peuvent encore devoir. L'argent
 *       sort de la caisse et revient au joueur par un gain dû ({@link GainsDus#creer}), écrit dans le même groupe que le
 *       mouvement, puis supprimé et versé ({@link GainsDus#solder}) : jamais perdu, jamais payé deux fois, même si le joueur
 *       part ou si l'économie refuse (il est alors payé à sa prochaine connexion).</li>
 * </ul>
 *
 * <p>Refusés tant que l'écriture en base n'est pas saine : un mouvement d'argent qui ne peut pas s'écrire ne part pas.
 * Un dépôt ne crée pas la caisse d'une île qui n'a plus de machine ni de caisse (île supprimée, île inconnue). Ne sert que
 * sur le fil du serveur. Le droit du joueur sur la caisse (chef de l'île ou privilège CASINO) est vérifié par celui qui
 * appelle.
 */
public final class Guichet {

    public static final String RAISON_DEPOT = "depot";
    public static final String RAISON_RETRAIT = "retrait";
    /** Le staff a ajouté de la Monnaie à une caisse (/shcasino cashbox ... add). */
    public static final String RAISON_ADMIN_AJOUT = "admin-ajout";
    /** Le staff a retiré de la Monnaie d'une caisse (/shcasino cashbox ... remove). */
    public static final String RAISON_ADMIN_RETRAIT = "admin-retrait";

    /** Pourquoi une opération est refusée ; chaque raison a son message dans messages.yml. */
    public enum Echec {
        /** Le montant n'est pas positif. */
        MONTANT_NUL,
        /** Le joueur n'a pas assez d'argent, ou l'économie a refusé de le prendre. */
        SOLDE_JOUEUR,
        /** Rien n'est disponible dans la caisse (elle n'existe pas, est vide, ou tout est réservé par des parties). */
        CAISSE_VIDE,
        /** L'écriture en base n'est pas saine : rien n'a bougé. */
        ECRITURE,
        /** L'île n'a ni caisse ni machine (supprimée, ou inconnue) : un dépôt n'en crée pas la caisse, rien n'a bougé. */
        ILE_FERMEE,
        /** Le joueur n'a pas le droit de banque de l'île qu'il faut (retirer, ou déposer) : rien n'a bougé. */
        BANQUE_DROIT,
        /** La banque de l'île n'a pas ce montant : rien n'a bougé. */
        BANQUE_INSUFFISANTE,
        /** La banque de l'île ne peut pas recevoir ce montant (son plafond) : rien n'a bougé. */
        BANQUE_PLEINE,
        /** La banque de l'île ne répond pas (île disparue, SuperiorSkyblock2 absent ou qui refuse) : rien n'a bougé. */
        BANQUE_INDISPONIBLE
    }

    /**
     * La banque de l'île vue par le guichet, pour un joueur : chaque appel vérifie ses droits et rend l'issue. Fil du serveur.
     * Une banque qui lève vaut {@link Echec#BANQUE_INDISPONIBLE} et n'a rien fait (contrat).
     */
    public interface Banque {
        /** Sort ce montant (centimes) de la banque, vers nulle part : null quand c'est fait, sinon l'échec (rien n'a bougé). */
        Echec retirer(long montant);

        /** Null quand la banque peut recevoir ce montant maintenant (droit et plafond), sinon l'échec. */
        Echec peutRecevoir(long montant);

        /** Met ce montant dans la banque : null quand c'est fait, sinon l'échec (rien n'a bougé). */
        Echec deposer(long montant);
    }

    /** Raison du mouvement de caisse d'un virement depuis la banque de l'île (16 caractères au plus). */
    public static final String RAISON_DEPUIS_BANQUE = "depuis-banque";
    /** Raison du mouvement de caisse d'un virement vers la banque de l'île. */
    public static final String RAISON_VERS_BANQUE = "vers-banque";

    /** Pourquoi un retrait a donné moins que demandé : la caisse n'avait pas plus, ou des parties en cours en retiennent une part. */
    public enum Plafond {
        /** Il a donné tout ce qui était demandé (ou ce n'est pas un retrait fait). */
        AUCUN,
        /** La caisse n'avait pas plus, et aucune partie n'en retient. */
        SOLDE,
        /** Une réserve de parties en cours retient une part de la caisse. */
        RESERVE
    }

    /**
     * Le résultat : {@code echec} est null quand c'est fait. {@code montant} est ce qui a vraiment bougé (un retrait peut
     * être plus petit que demandé), {@code soldeCaisse} le solde de la caisse après (ou avant, pour un refus de caisse vide),
     * {@code reserve} ce que les parties en cours retenaient dans la caisse au moment du retrait (0 quand rien ne tourne).
     */
    public record Issue(Echec echec, long montant, long soldeCaisse, long reserve) {

        public Issue(Echec echec, long montant, long soldeCaisse) {
            this(echec, montant, soldeCaisse, 0);
        }

        public boolean ok() {
            return this.echec == null;
        }

        /**
         * Pourquoi ce retrait, fait, a donné moins que les {@code demande} demandés : {@link Plafond#RESERVE} si une réserve
         * retenait de l'argent, {@link Plafond#SOLDE} si la caisse n'avait simplement pas assez, {@link Plafond#AUCUN} s'il a
         * tout donné ou s'il a été refusé.
         */
        public Plafond plafond(long demande) {
            if (!ok() || this.montant >= demande) {
                return Plafond.AUCUN;
            }
            return this.reserve > 0 ? Plafond.RESERVE : Plafond.SOLDE;
        }
    }

    private final Caisses caisses;
    private final PorteMonnaie argent;
    private final GainsDus gains;
    private final Ecrivain ecrivain;
    private final LongSupplier horloge;
    private final BooleanSupplier ecritureSaine;
    private final Predicate<UUID> ileAvecMachines;
    private final Consumer<String> journal;
    private final Function<UUID, UUID> chefDe;

    /** Sans journal : voir {@link #Guichet(Caisses, PorteMonnaie, GainsDus, Ecrivain, LongSupplier, BooleanSupplier, Predicate, Consumer)}. */
    public Guichet(Caisses caisses, PorteMonnaie argent, GainsDus gains, Ecrivain ecrivain, LongSupplier horloge,
                   BooleanSupplier ecritureSaine, Predicate<UUID> ileAvecMachines) {
        this(caisses, argent, gains, ecrivain, horloge, ecritureSaine, ileAvecMachines, ligne -> { });
    }

    /**
     * @param horloge         millisecondes : date des lignes
     * @param ecritureSaine   faux quand un mouvement ne pourrait pas s'écrire (il est alors refusé avant tout)
     * @param ileAvecMachines vrai quand l'île a encore une machine posée : une île qui n'en a plus et n'a pas de caisse est
     *                        fermée ou inconnue, et un dépôt n'y recrée pas de caisse
     * @param journal         lignes pour la console (le joueur n'en voit rien)
     */
    public Guichet(Caisses caisses, PorteMonnaie argent, GainsDus gains, Ecrivain ecrivain, LongSupplier horloge,
                   BooleanSupplier ecritureSaine, Predicate<UUID> ileAvecMachines, Consumer<String> journal) {
        this(caisses, argent, gains, ecrivain, horloge, ecritureSaine, ileAvecMachines, journal, ile -> null);
    }

    /**
     * @param chefDe          le chef que l'île a maintenant (null quand elle n'en a pas ou qu'on ne le sait pas) : écrit sur chaque
     *                        mouvement de caisse, c'est à lui que reviendra la caisse d'une île qui disparaît sans que le casino
     *                        l'ait vu. Lu sur le fil du serveur
     */
    public Guichet(Caisses caisses, PorteMonnaie argent, GainsDus gains, Ecrivain ecrivain, LongSupplier horloge,
                   BooleanSupplier ecritureSaine, Predicate<UUID> ileAvecMachines, Consumer<String> journal,
                   Function<UUID, UUID> chefDe) {
        this.caisses = Objects.requireNonNull(caisses, "caisses");
        this.argent = Objects.requireNonNull(argent, "argent");
        this.gains = Objects.requireNonNull(gains, "gains");
        this.ecrivain = Objects.requireNonNull(ecrivain, "ecrivain");
        this.horloge = Objects.requireNonNull(horloge, "horloge");
        this.ecritureSaine = Objects.requireNonNull(ecritureSaine, "ecritureSaine");
        this.ileAvecMachines = Objects.requireNonNull(ileAvecMachines, "ileAvecMachines");
        this.journal = Objects.requireNonNull(journal, "journal");
        this.chefDe = Objects.requireNonNull(chefDe, "chefDe");
    }

    /**
     * Met {@code montant} de l'argent du joueur dans la caisse de l'île, en une seule transaction. Refusé, sans rien
     * prendre, quand l'île n'a ni caisse ni machine : une île supprimée ne retrouve pas de caisse.
     */
    public Issue deposer(UUID joueur, UUID ile, long montant) {
        FilPrincipal.verifier("dépôt dans une caisse");
        if (montant <= 0) {
            return new Issue(Echec.MONTANT_NUL, 0, 0);
        }
        if (!this.ecritureSaine.getAsBoolean()) {
            return new Issue(Echec.ECRITURE, 0, 0);
        }
        if (this.caisses.existante(ile).isEmpty() && !this.ileAvecMachines.test(ile)) {
            return new Issue(Echec.ILE_FERMEE, 0, 0);
        }
        boolean pris;
        try {
            pris = this.argent.retirer(joueur, montant);
        } catch (RuntimeException e) {
            // contrat de PorteMonnaie : une exception veut dire qu'aucun argent n'a bougé
            dire("dépôt de " + Prix.ecrire(montant) + " de " + joueur + " dans la caisse de l'île " + ile
                    + " refusé, l'économie a levé " + e);
            pris = false;
        }
        if (!pris) {
            return new Issue(Echec.SOLDE_JOUEUR, 0, 0);
        }
        Caisse caisse = this.caisses.de(ile);
        caisse.deposer(montant);
        long date = this.horloge.getAsLong();
        String depot = "dépôt de " + Prix.ecrire(montant) + " de " + joueur + " dans la caisse de l'île " + ile;
        try {
            if (!this.ecrivain.ajouter(List.of(
                    new Operation.MouvementCaisse(Identifiants.prochain(), ile, joueur, montant, caisse.solde(), RAISON_DEPOT, date,
                            chef(ile)),
                    new Operation.SoldeCaisse(ile, caisse.solde(), date)), null)) {
                dire(depot + " pas écrit, l'écriture est arrêtée : la caisse ne l'a qu'en mémoire, perdu à l'arrêt du serveur si"
                        + " aucun autre mouvement de cette caisse ne s'écrit avant, à rendre au joueur à la main");
            }
        } catch (Throwable e) {
            // l'argent est dans la caisse : le dépôt est fait, seule sa ligne manque (le solde se réécrit au prochain mouvement)
            dire(depot + " fait, mais son écriture a levé (" + e + ") : la caisse l'a en mémoire seulement, perdu à l'arrêt du"
                    + " serveur si aucun autre mouvement de cette caisse ne s'écrit avant, à rendre au joueur à la main");
            relancerSiErreur(e);
        }
        return new Issue(null, montant, caisse.solde());
    }

    /**
     * Remplit la caisse de l'île depuis sa banque d'île : le montant sort d'abord de la banque (droit de retrait du joueur,
     * solde de la banque), puis entre dans la caisse avec sa ligne de mouvement. Rien ne bouge sur un refus.
     */
    public Issue depuisLaBanque(UUID joueur, UUID ile, long montant, Banque banque) {
        FilPrincipal.verifier("virement de la banque d'île vers la caisse");
        Objects.requireNonNull(banque, "banque");
        if (montant <= 0) {
            return new Issue(Echec.MONTANT_NUL, 0, 0);
        }
        if (!this.ecritureSaine.getAsBoolean()) {
            return new Issue(Echec.ECRITURE, 0, 0);
        }
        if (this.caisses.existante(ile).isEmpty() && !this.ileAvecMachines.test(ile)) {
            return new Issue(Echec.ILE_FERMEE, 0, 0);
        }
        Echec sortie;
        try {
            sortie = banque.retirer(montant);
        } catch (RuntimeException e) {
            dire("virement de " + Prix.ecrire(montant) + " de la banque de l'île " + ile + " vers sa caisse refusé, la banque a levé " + e);
            sortie = Echec.BANQUE_INDISPONIBLE;
        }
        if (sortie != null) {
            return new Issue(sortie, 0, 0);
        }
        Caisse caisse = this.caisses.de(ile);
        caisse.deposer(montant);
        ecrireMouvement(joueur, ile, montant, caisse, RAISON_DEPUIS_BANQUE, "virement de " + Prix.ecrire(montant)
                + " de la banque de l'île " + ile + " vers sa caisse par " + joueur);
        return new Issue(null, montant, caisse.solde());
    }

    /**
     * Verse dans la banque de l'île au plus {@code demande} de la caisse, et au plus ce qui est disponible (la réserve des
     * parties en cours reste) : la banque doit pouvoir le recevoir (droit de dépôt du joueur, plafond), le montant sort de la
     * caisse avec sa ligne de mouvement, puis entre dans la banque. Si la banque refuse au dernier moment, il revient dans la
     * caisse, avec sa ligne.
     */
    public Issue versLaBanque(UUID joueur, UUID ile, long demande, Banque banque) {
        FilPrincipal.verifier("virement de la caisse vers la banque d'île");
        Objects.requireNonNull(banque, "banque");
        if (demande <= 0) {
            return new Issue(Echec.MONTANT_NUL, 0, 0);
        }
        if (!this.ecritureSaine.getAsBoolean()) {
            return new Issue(Echec.ECRITURE, 0, 0);
        }
        Caisse caisse = this.caisses.existante(ile).orElse(null);
        long montant = caisse == null ? 0 : Math.min(demande, caisse.disponible());
        if (montant <= 0) {
            return new Issue(Echec.CAISSE_VIDE, 0, caisse == null ? 0 : caisse.solde());
        }
        Echec possible;
        try {
            possible = banque.peutRecevoir(montant);
        } catch (RuntimeException e) {
            dire("virement de " + Prix.ecrire(montant) + " de la caisse de l'île " + ile + " vers sa banque refusé, la banque a levé " + e);
            possible = Echec.BANQUE_INDISPONIBLE;
        }
        if (possible != null) {
            return new Issue(possible, 0, caisse.solde());
        }
        long reserve = caisse.reserve();
        if (!caisse.retirer(montant)) {
            return new Issue(Echec.CAISSE_VIDE, 0, caisse.solde());
        }
        String quoi = "virement de " + Prix.ecrire(montant) + " de la caisse de l'île " + ile + " vers sa banque par " + joueur;
        ecrireMouvement(joueur, ile, -montant, caisse, RAISON_VERS_BANQUE, quoi);
        Echec entree;
        try {
            entree = banque.deposer(montant);
        } catch (RuntimeException e) {
            dire(quoi + " : la banque a levé " + e);
            entree = Echec.BANQUE_INDISPONIBLE;
        }
        if (entree != null) {
            // la banque a refusé après la sortie de la caisse : l'argent y revient, avec sa ligne
            caisse.deposer(montant);
            ecrireMouvement(joueur, ile, montant, caisse, RAISON_DEPUIS_BANQUE, quoi + " refusé par la banque, rendu à la caisse");
            return new Issue(entree, 0, caisse.solde());
        }
        return new Issue(null, montant, caisse.solde(), reserve);
    }

    /** La ligne de mouvement d'un virement et le solde de la caisse, en un groupe ; une écriture qui échoue est dite à la console. */
    private void ecrireMouvement(UUID joueur, UUID ile, long montant, Caisse caisse, String raison, String quoi) {
        long date = this.horloge.getAsLong();
        try {
            if (!this.ecrivain.ajouter(List.of(
                    new Operation.MouvementCaisse(Identifiants.prochain(), ile, joueur, montant, caisse.solde(), raison, date, chef(ile)),
                    new Operation.SoldeCaisse(ile, caisse.solde(), date)), null)) {
                dire(quoi + " pas écrit, l'écriture est arrêtée : la caisse ne l'a qu'en mémoire, le solde se réécrit au prochain"
                        + " mouvement de cette caisse");
            }
        } catch (Throwable e) {
            dire(quoi + " fait, mais son écriture a levé (" + e + ") : la caisse l'a en mémoire seulement, le solde se réécrit au"
                    + " prochain mouvement de cette caisse");
            relancerSiErreur(e);
        }
    }

    /**
     * Retire au plus {@code demande} de la caisse de l'île, et au plus ce qui est disponible : l'argent réservé par les
     * parties en cours reste. Il revient au joueur par un gain dû, versé tout de suite s'il est là, sinon à sa connexion.
     * Une {@link Error} qui frappe en route rend d'abord à la caisse ce qui n'est dû à personne, journalise, puis repart
     * telle quelle.
     *
     * @param apresVersement reçoit vrai quand le joueur a été payé, faux quand l'argent lui reste dû (versé à sa prochaine
     *                       connexion) ; appelé au plus une fois, peut l'être avant le retour de cette méthode, et une
     *                       exception qu'il lève est journalisée sans défaire le retrait
     */
    public Issue retirer(UUID joueur, UUID ile, long demande, Consumer<Boolean> apresVersement) {
        FilPrincipal.verifier("retrait d'une caisse");
        Objects.requireNonNull(apresVersement, "apresVersement");
        if (demande <= 0) {
            return new Issue(Echec.MONTANT_NUL, 0, 0);
        }
        if (!this.ecritureSaine.getAsBoolean()) {
            return new Issue(Echec.ECRITURE, 0, 0);
        }
        Caisse caisse = this.caisses.existante(ile).orElse(null);
        long montant = caisse == null ? 0 : Math.min(demande, caisse.disponible());
        if (montant <= 0 || !caisse.retirer(montant)) {
            return new Issue(Echec.CAISSE_VIDE, 0, caisse == null ? 0 : caisse.solde());
        }
        long reserve = caisse.reserve();
        long date = this.horloge.getAsLong();
        Rappel rappel = new Rappel(apresVersement);
        int dusAvant = this.gains.enAttente();
        GainsDus.GainDu du;
        try {
            du = this.gains.creer(joueur, montant, RAISON_RETRAIT, null, List.of(
                    new Operation.MouvementCaisse(Identifiants.prochain(), ile, joueur, -montant, caisse.solde(), RAISON_RETRAIT,
                            date, chef(ile)),
                    new Operation.SoldeCaisse(ile, caisse.solde(), date)));
        } catch (Throwable e) {
            return gainNonInscrit(e, joueur, ile, caisse, montant, reserve, dusAvant, rappel);
        }
        try {
            this.gains.solder(du.id(), rappel);
        } catch (Throwable e) {
            // le versement n'est pas parti (écriture en base qui lève) : le gain reste dû et le joueur est payé à sa connexion
            dire("retrait de " + Prix.ecrire(montant) + " de " + joueur + " dans la caisse de l'île " + ile + " non versé tout de"
                    + " suite (" + e + ") : gain dû " + du.id() + " gardé, versé à la prochaine connexion du joueur, rien à"
                    + " rendre à la main");
            rappel.accept(false);
            relancerSiErreur(e);
        }
        return new Issue(null, montant, caisse.solde(), reserve);
    }

    /**
     * Réglage du staff : {@code montant} ajouté à la caisse de l'île, ou retiré. L'argent ne vient d'aucun joueur et ne va à
     * personne : seule la caisse change, avec sa ligne de mouvement (au nom de {@code joueur}, le joueur visé par la commande)
     * et son nouveau solde, en un seul groupe d'écriture. Un retrait ne touche jamais à la réserve des parties en cours : il
     * est refusé en entier s'il dépasse ce qui est disponible. Si l'écriture est arrêtée, la caisse revient comme avant.
     */
    public Issue ajuster(UUID joueur, UUID ile, long montant, boolean ajout) {
        FilPrincipal.verifier("réglage de caisse du staff");
        if (montant <= 0) {
            return new Issue(Echec.MONTANT_NUL, 0, 0);
        }
        if (!this.ecritureSaine.getAsBoolean()) {
            return new Issue(Echec.ECRITURE, 0, 0);
        }
        Caisse caisse;
        if (ajout) {
            if (this.caisses.existante(ile).isEmpty() && !this.ileAvecMachines.test(ile)) {
                return new Issue(Echec.ILE_FERMEE, 0, 0);
            }
            caisse = this.caisses.de(ile);
            caisse.deposer(montant);
        } else {
            caisse = this.caisses.existante(ile).orElse(null);
            if (caisse == null || montant > caisse.disponible()) {
                return new Issue(Echec.CAISSE_VIDE, 0, caisse == null ? 0 : caisse.solde(), caisse == null ? 0 : caisse.reserve());
            }
            caisse.retirer(montant);
        }
        long date = this.horloge.getAsLong();
        long signe = ajout ? montant : -montant;
        boolean ecrit;
        try {
            ecrit = this.ecrivain.ajouter(List.of(
                    new Operation.MouvementCaisse(Identifiants.prochain(), ile, joueur, signe, caisse.solde(),
                            ajout ? RAISON_ADMIN_AJOUT : RAISON_ADMIN_RETRAIT, date, chef(ile)),
                    new Operation.SoldeCaisse(ile, caisse.solde(), date)), null);
        } catch (RuntimeException e) {
            dire("réglage du staff de " + Prix.ecrire(signe) + " sur la caisse de l'île " + ile + " pas écrit (" + e + "), annulé");
            ecrit = false;
        }
        if (!ecrit) {
            // rien n'est parti en base : la caisse reprend son solde d'avant, sinon elle ne le garderait qu'en mémoire
            if (ajout) {
                caisse.retirer(montant);
            } else {
                caisse.deposer(montant);
            }
            return new Issue(Echec.ECRITURE, 0, caisse.solde());
        }
        return new Issue(null, montant, caisse.solde(), caisse.reserve());
    }

    /**
     * {@link GainsDus#creer} a levé après que la caisse a payé. Si le gain dû est quand même inscrit en mémoire (seule son
     * écriture en base a levé), l'argent est dû au joueur, mais seulement en mémoire : versé à sa prochaine connexion s'il
     * revient avant l'arrêt du serveur, perdu à l'arrêt, donc à rendre à la main. Sinon rien n'est dû à personne : la caisse
     * reprend son argent et le retrait est refusé. Une {@link Error} repart après cela, telle quelle.
     */
    private Issue gainNonInscrit(Throwable e, UUID joueur, UUID ile, Caisse caisse, long montant, long reserve, int dusAvant,
                                 Rappel rappel) {
        String retrait = "retrait de " + Prix.ecrire(montant) + " de " + joueur + " dans la caisse de l'île " + ile;
        if (this.gains.enAttente() > dusAvant) {
            dire(retrait + " : le gain dû est inscrit en mémoire mais pas en base, son écriture a levé (" + e + ") : versé à la"
                    + " prochaine connexion du joueur s'il revient avant l'arrêt du serveur, perdu à l'arrêt, à rendre au joueur"
                    + " à la main");
            rappel.accept(false);
            relancerSiErreur(e);
            return new Issue(null, montant, caisse.solde(), reserve);
        }
        caisse.deposer(montant);
        dire(retrait + " annulé, le gain dû n'a pas pu s'inscrire (" + e + ") : l'argent est revenu dans la caisse");
        relancerSiErreur(e);
        return new Issue(Echec.ECRITURE, 0, caisse.solde());
    }

    /** Une exception ordinaire a été traitée ; une erreur (mémoire, classe introuvable…) repart telle quelle. */
    private static void relancerSiErreur(Throwable e) {
        if (e instanceof Error erreur) {
            throw erreur;
        }
    }

    /** Le rappel du joueur, une seule fois, quoi qu'il arrive entre le paiement et le retour de la méthode. */
    private final class Rappel implements Consumer<Boolean> {
        private final Consumer<Boolean> suite;
        private boolean fait;

        Rappel(Consumer<Boolean> suite) {
            this.suite = suite;
        }

        @Override
        public void accept(Boolean verse) {
            if (!this.fait) {
                this.fait = true;
                try {
                    this.suite.accept(verse);
                } catch (RuntimeException e) {
                    // le retrait est fait, payé ou dû : une réponse au joueur qui lève ne le défait pas
                    dire("retrait " + (verse ? "versé" : "gardé pour la prochaine connexion") + ", mais la réponse au joueur a levé ("
                            + e + ")");
                }
            }
        }
    }

    /** Le chef que l'île a maintenant, pour l'écrire sur le mouvement ; null quand on ne le sait pas (la recherche qui échoue ne défait rien). */
    private UUID chef(UUID ile) {
        try {
            return this.chefDe.apply(ile);
        } catch (RuntimeException inconnu) {
            return null;
        }
    }

    private void dire(String message) {
        try {
            this.journal.accept(message);
        } catch (RuntimeException ignoree) {
            // un journal qui échoue ne doit pas défaire un mouvement d'argent
        }
    }
}
