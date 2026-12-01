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
import java.util.function.LongSupplier;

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
 * <p>Refusés tant que l'écriture en base n'est pas saine (R24) : un mouvement d'argent qui ne peut pas s'écrire ne part
 * pas. Ne sert que sur le fil du serveur. Le droit du joueur sur la caisse (chef de l'île ou privilège CASINO) est vérifié
 * par celui qui appelle.
 */
public final class Guichet {

    public static final String RAISON_DEPOT = "depot";
    public static final String RAISON_RETRAIT = "retrait";

    /** Pourquoi une opération est refusée ; chaque raison a son message dans messages.yml. */
    public enum Echec {
        /** Le montant n'est pas positif. */
        MONTANT_NUL,
        /** Le joueur n'a pas assez d'argent, ou l'économie a refusé de le prendre. */
        SOLDE_JOUEUR,
        /** Rien n'est disponible dans la caisse (elle n'existe pas, est vide, ou tout est réservé par des parties). */
        CAISSE_VIDE,
        /** L'écriture en base n'est pas saine : rien n'a bougé. */
        ECRITURE
    }

    /**
     * Le résultat : {@code echec} est null quand c'est fait. {@code montant} est ce qui a vraiment bougé (un retrait peut
     * être plus petit que demandé), {@code soldeCaisse} le solde de la caisse après (ou avant, pour un refus de caisse vide).
     */
    public record Issue(Echec echec, long montant, long soldeCaisse) {

        public boolean ok() {
            return this.echec == null;
        }
    }

    private final Caisses caisses;
    private final PorteMonnaie argent;
    private final GainsDus gains;
    private final Ecrivain ecrivain;
    private final LongSupplier horloge;
    private final BooleanSupplier ecritureSaine;
    private final Consumer<String> journal;

    /** Sans journal : voir {@link #Guichet(Caisses, PorteMonnaie, GainsDus, Ecrivain, LongSupplier, BooleanSupplier, Consumer)}. */
    public Guichet(Caisses caisses, PorteMonnaie argent, GainsDus gains, Ecrivain ecrivain, LongSupplier horloge,
                   BooleanSupplier ecritureSaine) {
        this(caisses, argent, gains, ecrivain, horloge, ecritureSaine, ligne -> { });
    }

    /**
     * @param horloge       millisecondes : date des lignes
     * @param ecritureSaine faux quand un mouvement ne pourrait pas s'écrire (il est alors refusé avant tout)
     * @param journal       lignes pour la console (le joueur n'en voit rien)
     */
    public Guichet(Caisses caisses, PorteMonnaie argent, GainsDus gains, Ecrivain ecrivain, LongSupplier horloge,
                   BooleanSupplier ecritureSaine, Consumer<String> journal) {
        this.caisses = Objects.requireNonNull(caisses, "caisses");
        this.argent = Objects.requireNonNull(argent, "argent");
        this.gains = Objects.requireNonNull(gains, "gains");
        this.ecrivain = Objects.requireNonNull(ecrivain, "ecrivain");
        this.horloge = Objects.requireNonNull(horloge, "horloge");
        this.ecritureSaine = Objects.requireNonNull(ecritureSaine, "ecritureSaine");
        this.journal = Objects.requireNonNull(journal, "journal");
    }

    /** Met {@code montant} de l'argent du joueur dans la caisse de l'île, en une seule transaction. */
    public Issue deposer(UUID joueur, UUID ile, long montant) {
        FilPrincipal.verifier("dépôt dans une caisse");
        if (montant <= 0) {
            return new Issue(Echec.MONTANT_NUL, 0, 0);
        }
        if (!this.ecritureSaine.getAsBoolean()) {
            return new Issue(Echec.ECRITURE, 0, 0);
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
        try {
            if (!this.ecrivain.ajouter(List.of(
                    new Operation.MouvementCaisse(Identifiants.prochain(), ile, joueur, montant, caisse.solde(), RAISON_DEPOT, date),
                    new Operation.SoldeCaisse(ile, caisse.solde(), date)), null)) {
                dire("dépôt de " + Prix.ecrire(montant) + " de " + joueur + " dans la caisse de l'île " + ile
                        + " pas écrit, l'écriture est arrêtée : la caisse ne l'a qu'en mémoire jusqu'à l'arrêt");
            }
        } catch (RuntimeException e) {
            // l'argent est dans la caisse : le dépôt est fait, seule sa ligne manque (le solde se réécrit au prochain mouvement)
            dire("dépôt de " + Prix.ecrire(montant) + " de " + joueur + " dans la caisse de l'île " + ile
                    + " fait, mais son écriture a levé (" + e + ") : la caisse l'a en mémoire");
        }
        return new Issue(null, montant, caisse.solde());
    }

    /**
     * Retire au plus {@code demande} de la caisse de l'île, et au plus ce qui est disponible : l'argent réservé par les
     * parties en cours reste. Il revient au joueur par un gain dû, versé tout de suite s'il est là, sinon à sa connexion.
     *
     * @param apresVersement reçoit vrai quand le joueur a été payé, faux quand l'argent lui reste dû (versé à sa prochaine
     *                       connexion) ; appelé au plus une fois, peut l'être avant le retour de cette méthode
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
        long date = this.horloge.getAsLong();
        Rappel rappel = new Rappel(apresVersement);
        int dusAvant = this.gains.enAttente();
        GainsDus.GainDu du;
        try {
            du = this.gains.creer(joueur, montant, RAISON_RETRAIT, null, List.of(
                    new Operation.MouvementCaisse(Identifiants.prochain(), ile, joueur, -montant, caisse.solde(), RAISON_RETRAIT,
                            date),
                    new Operation.SoldeCaisse(ile, caisse.solde(), date)));
        } catch (RuntimeException e) {
            return gainNonInscrit(e, joueur, ile, caisse, montant, dusAvant, rappel);
        }
        try {
            this.gains.solder(du.id(), rappel);
        } catch (RuntimeException e) {
            // le versement n'est pas parti (écriture en base qui lève) : le gain reste dû et le joueur est payé à sa connexion
            dire("retrait de " + Prix.ecrire(montant) + " de " + joueur + " dans la caisse de l'île " + ile + " non versé tout de"
                    + " suite (" + e + ") : gain dû " + du.id() + " gardé, versé à la prochaine connexion du joueur, rien à"
                    + " rendre à la main");
            rappel.accept(false);
        }
        return new Issue(null, montant, caisse.solde());
    }

    /**
     * {@link GainsDus#creer} a levé après que la caisse a payé. Si le gain dû est quand même inscrit en mémoire (seule son
     * écriture en base a levé), l'argent est dû au joueur, versé à sa prochaine connexion. Sinon rien n'est dû à personne :
     * la caisse reprend son argent et le retrait est refusé.
     */
    private Issue gainNonInscrit(RuntimeException e, UUID joueur, UUID ile, Caisse caisse, long montant, int dusAvant,
                                 Rappel rappel) {
        String retrait = "retrait de " + Prix.ecrire(montant) + " de " + joueur + " dans la caisse de l'île " + ile;
        if (this.gains.enAttente() > dusAvant) {
            dire(retrait + " : le gain dû est inscrit en mémoire mais son écriture en base a levé (" + e + "), l'argent reste dû"
                    + " et sera versé à la prochaine connexion du joueur, rien à rendre à la main");
            rappel.accept(false);
            return new Issue(null, montant, caisse.solde());
        }
        caisse.deposer(montant);
        dire(retrait + " annulé, le gain dû n'a pas pu s'inscrire (" + e + ") : l'argent est revenu dans la caisse");
        return new Issue(Echec.ECRITURE, 0, caisse.solde());
    }

    /** Le rappel du joueur, une seule fois, quoi qu'il arrive entre le paiement et le retour de la méthode. */
    private static final class Rappel implements Consumer<Boolean> {
        private final Consumer<Boolean> suite;
        private boolean fait;

        Rappel(Consumer<Boolean> suite) {
            this.suite = suite;
        }

        @Override
        public void accept(Boolean verse) {
            if (!this.fait) {
                this.fait = true;
                this.suite.accept(verse);
            }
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
