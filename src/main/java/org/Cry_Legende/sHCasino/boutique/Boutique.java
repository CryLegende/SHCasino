package org.Cry_Legende.sHCasino.boutique;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.Planificateur;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.argent.PorteMonnaie;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Identifiants;
import org.Cry_Legende.sHCasino.donnees.Operation;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * La boutique du casino : un joueur y achète une des décorations du casino contre de la Monnaie, des points de métier et des
 * éclats d'écho, à raison d'un achat par joueur et par île sur une fenêtre glissante.
 *
 * <p><b>Avant de rien prendre</b>, tout est vérifié ({@link #verifier}) : la boutique est ouverte, le modèle est un modèle du
 * casino, le joueur a une île et gère son casino, la limite est ouverte, l'inventaire a une case libre, le prix est payable
 * (chaque paiement manquant se dit). <b>Ensuite</b> tout se paie, ou rien : les éclats, la Monnaie, les points (une commande
 * de la console), puis la décoration est donnée (une commande de la console). Un paiement ou une livraison qui échoue rend
 * tout ce qui a déjà été pris, points compris par leur commande de remboursement. Les points de métier sont retirés par une
 * commande qui s'exécute un tick plus tard : le casino les relit après {@code points.verification-ticks} et dit à la console
 * si la commande ne les a pas pris, et tant qu'il attend le joueur ne peut pas acheter de nouveau (ses points seraient lus
 * avant la commande).
 *
 * <p>Chaque achat est écrit en base (la limite le relit au démarrage), tombe dans le journal, et compte tout de suite dans la
 * limite. Ne sert que sur le fil du serveur.
 */
public final class Boutique {

    /** Pourquoi un achat est refusé ; chaque raison a son message dans messages.yml ({@link #cle()}). */
    public enum Refus {
        /** La boutique est fermée par le fichier. */
        FERMEE("erreur.boutique-fermee"),
        MODELE_INCONNU("erreur.boutique-modele-inconnu"),
        SANS_ILE("erreur.boutique-sans-ile"),
        SANS_DROIT("erreur.boutique-sans-droit"),
        /** Le joueur a déjà acheté autant que la limite le permet. */
        LIMITE_JOUEUR("erreur.boutique-limite-joueur"),
        /** L'île du joueur a déjà acheté autant que la limite le permet. */
        LIMITE_ILE("erreur.boutique-limite-ile"),
        /** Un achat de ce joueur attend encore la relecture de ses points. */
        EN_COURS("erreur.boutique-en-cours"),
        /** L'écriture en base n'est pas saine : un achat qui ne peut pas s'écrire échapperait à la limite. */
        ECRITURE("erreur.boutique-base"),
        INVENTAIRE_PLEIN("erreur.boutique-inventaire-plein"),
        ARGENT("erreur.boutique-argent"),
        POINTS("erreur.boutique-points"),
        /** Les points ne se lisent pas : PlaceholderAPI ou son placeholder est absent. */
        POINTS_ILLISIBLES("erreur.boutique-points-illisibles"),
        ECLATS("erreur.boutique-eclats"),
        /** Le paiement a échoué après les vérifications (économie qui refuse, commande inconnue) : tout est rendu. */
        PAIEMENT("erreur.boutique-paiement"),
        /** La décoration n'a pas pu être donnée : tout est rendu. */
        LIVRAISON("erreur.boutique-livraison");

        private final String cle;

        Refus(String cle) {
            this.cle = cle;
        }

        /** La clé de messages.yml qui dit ce refus. */
        public String cle() {
            return this.cle;
        }
    }

    /**
     * Le résultat d'une vérification ou d'un achat : {@code refus} est null quand c'est bon. {@code jusqua} est la milliseconde
     * où la limite s'ouvre (pour les refus de limite), {@code manque} ce qui manque au paiement refusé.
     */
    public record Issue(Refus refus, long jusqua, long manque) {

        static final Issue OK = new Issue(null, 0, 0);

        static Issue de(Refus refus) {
            return new Issue(refus, 0, 0);
        }

        public boolean ok() {
            return this.refus == null;
        }
    }

    private final Supplier<Settings.Boutique> reglages;
    private final Predicate<String> modeleVendu;
    private final PorteMonnaie argent;
    private final Commandes commandes;
    private final Planificateur planificateur;
    private final LongSupplier horloge;
    private final BooleanSupplier ecritureSaine;
    private final Ecrivain ecrivain;
    private final LimitesAchats limites;
    private final Consumer<String> avertir;
    /** Les joueurs dont l'achat attend la relecture de ses points. */
    private final Set<UUID> enAttente = new HashSet<>();

    /**
     * @param reglages relu à chaque demande : un rechargement de config.yml change les prix et la limite tout de suite
     * @param modeleVendu vrai pour un modèle du casino (modeles.yml, relu à chaque demande) : la boutique vend ceux-là
     * @param avertir  reçoit une ligne pour la console quand un achat ne s'est pas passé comme prévu
     */
    public Boutique(Supplier<Settings.Boutique> reglages, Predicate<String> modeleVendu, PorteMonnaie argent,
                    Commandes commandes, Planificateur planificateur, LongSupplier horloge, BooleanSupplier ecritureSaine,
                    Ecrivain ecrivain, LimitesAchats limites, Consumer<String> avertir) {
        this.reglages = Objects.requireNonNull(reglages, "reglages");
        this.modeleVendu = Objects.requireNonNull(modeleVendu, "modeleVendu");
        this.argent = Objects.requireNonNull(argent, "argent");
        this.commandes = Objects.requireNonNull(commandes, "commandes");
        this.planificateur = Objects.requireNonNull(planificateur, "planificateur");
        this.horloge = Objects.requireNonNull(horloge, "horloge");
        this.ecritureSaine = Objects.requireNonNull(ecritureSaine, "ecritureSaine");
        this.ecrivain = Objects.requireNonNull(ecrivain, "ecrivain");
        this.limites = Objects.requireNonNull(limites, "limites");
        this.avertir = Objects.requireNonNull(avertir, "avertir");
    }

    /** Les réglages de la boutique tels que le fichier les écrit maintenant. */
    public Settings.Boutique reglages() {
        return this.reglages.get();
    }

    /** Ce que le joueur a pour payer : sa Monnaie, ses points de métier (vides quand ils ne se lisent pas) et ses éclats. */
    public PrixBoutique.Possession possession(Acheteur acheteur) {
        long monnaie;
        try {
            monnaie = this.argent.solde(acheteur.id());
        } catch (RuntimeException e) {
            monnaie = 0;
        }
        OptionalLong points;
        try {
            points = acheteur.points();
        } catch (RuntimeException e) {
            points = OptionalLong.empty();
        }
        return new PrixBoutique.Possession(monnaie, points, acheteur.eclats());
    }

    /** Quand ce joueur peut acheter, d'après la limite ; libre quand il n'a pas d'île. */
    public LimitesAchats.Attente attente(Acheteur acheteur) {
        Optional<UUID> ile = acheteur.ile();
        if (ile.isEmpty()) {
            return LimitesAchats.Attente.LIBRE;
        }
        return this.limites.attente(acheteur.id(), ile.get(), this.horloge.getAsLong(), reglages().limite());
    }

    /**
     * Ce qui empêche ce joueur d'acheter ce modèle maintenant, sans rien prendre : le premier obstacle dans l'ordre boutique
     * fermée, modèle inconnu, pas d'île, pas le droit, limite, achat en cours, écriture en base, inventaire plein, paiement
     * manquant (Monnaie, points, éclats). {@link Issue#ok()} quand l'achat peut se faire.
     */
    public Issue verifier(Acheteur acheteur, String modele) {
        Settings.Boutique r = reglages();
        if (!r.actif()) {
            return Issue.de(Refus.FERMEE);
        }
        if (modele == null || !this.modeleVendu.test(modele)) {
            return Issue.de(Refus.MODELE_INCONNU);
        }
        Optional<UUID> ile = acheteur.ile();
        if (ile.isEmpty()) {
            return Issue.de(Refus.SANS_ILE);
        }
        if (!acheteur.gereLeCasino(ile.get())) {
            return Issue.de(Refus.SANS_DROIT);
        }
        LimitesAchats.Attente attente = attente(acheteur);
        if (!attente.libre()) {
            return new Issue(attente.cause() == LimitesAchats.Cause.ILE ? Refus.LIMITE_ILE : Refus.LIMITE_JOUEUR, attente.jusqua(), 0);
        }
        if (this.enAttente.contains(acheteur.id())) {
            return Issue.de(Refus.EN_COURS);
        }
        if (!this.ecritureSaine.getAsBoolean()) {
            return Issue.de(Refus.ECRITURE);
        }
        if (!acheteur.placeLibre()) {
            return Issue.de(Refus.INVENTAIRE_PLEIN);
        }
        List<PrixBoutique.Ligne> manques = r.prix().manques(possession(acheteur));
        if (!manques.isEmpty()) {
            PrixBoutique.Ligne premier = manques.get(0);
            Refus refus = switch (premier.composant()) {
                case ARGENT -> Refus.ARGENT;
                case POINTS -> premier.illisible() ? Refus.POINTS_ILLISIBLES : Refus.POINTS;
                case ECLATS -> Refus.ECLATS;
            };
            return new Issue(refus, 0, premier.manque());
        }
        return Issue.OK;
    }

    /**
     * Achète ce modèle : vérifie tout, puis paie tout et donne la décoration, ou ne prend rien. Rend {@link Issue#ok()} quand la
     * décoration est donnée ; sinon le refus, et ce que le joueur avait lui a été rendu.
     */
    public Issue acheter(Acheteur acheteur, String modele) {
        FilPrincipal.verifier("achat dans la boutique");
        Issue verification = verifier(acheteur, modele);
        if (!verification.ok()) {
            return verification;
        }
        Settings.Boutique r = reglages();
        PrixBoutique prix = r.prix();
        UUID joueur = acheteur.id();
        UUID ile = acheteur.ile().orElseThrow();
        long maintenant = this.horloge.getAsLong();

        boolean eclatsPris = false;
        boolean argentPris = false;
        boolean pointsPris = false;
        OptionalLong pointsAvant = OptionalLong.empty();
        try {
            if (prix.eclats() > 0) {
                if (!acheteur.retirerEclats(prix.eclats())) {
                    return Issue.de(Refus.ECLATS);
                }
                eclatsPris = true;
            }
            if (prix.argent() > 0) {
                if (!this.argent.retirer(joueur, prix.argent())) {
                    rendre(acheteur, prix, eclatsPris, false, false);
                    return Issue.de(Refus.PAIEMENT);
                }
                argentPris = true;
            }
            if (prix.points() > 0) {
                pointsAvant = acheteur.points();
                if (!lancer(r.points().commande(), acheteur, prix.points(), modele)) {
                    rendre(acheteur, prix, eclatsPris, argentPris, false);
                    return Issue.de(Refus.PAIEMENT);
                }
                pointsPris = true;
            }
            if (!lancer(r.livraison(), acheteur, prix.points(), modele)) {
                this.avertir.accept("achat de " + acheteur.nom() + " : la commande de livraison de " + modele + " a échoué, tout est rendu");
                rendre(acheteur, prix, eclatsPris, argentPris, pointsPris);
                return Issue.de(Refus.LIVRAISON);
            }
        } catch (RuntimeException e) {
            // un paiement qui lève (économie en panne…) ne laisse rien de pris : ce qui l'a été est rendu
            this.avertir.accept("achat de " + acheteur.nom() + " : " + e + ", tout est rendu");
            rendre(acheteur, prix, eclatsPris, argentPris, pointsPris);
            return Issue.de(Refus.PAIEMENT);
        }

        // la décoration est donnée : plus rien ne se défait, même si la suite lève
        this.limites.enregistrer(joueur, ile, maintenant);
        Operation.AchatBoutique achat = new Operation.AchatBoutique(Identifiants.prochain(), joueur, ile, modele, prix.argent(),
                prix.points(), prix.eclats(), maintenant);
        if (!this.ecrivain.ajouter(achat)) {
            this.avertir.accept("achat " + achat.id() + " de " + acheteur.nom() + " (" + modele + ") fait sans être écrit, l'écriture est arrêtée");
        }
        if (prix.points() > 0) {
            surveillerPoints(acheteur, prix.points(), pointsAvant, r.points().verificationTicks());
        }
        return Issue.OK;
    }

    /**
     * Tant que la commande des points n'a pas eu son tick, le joueur ne peut pas acheter de nouveau ; puis ses points sont
     * relus, et la console le sait quand ils n'ont pas baissé du prix (la commande a pu être refusée par SHJobs).
     */
    private void surveillerPoints(Acheteur acheteur, long prix, OptionalLong avant, int ticks) {
        this.enAttente.add(acheteur.id());
        try {
            this.planificateur.apres(ticks, () -> {
                this.enAttente.remove(acheteur.id());
                OptionalLong apres;
                try {
                    apres = acheteur.points();
                } catch (RuntimeException e) {
                    return;
                }
                if (avant.isPresent() && apres.isPresent() && apres.getAsLong() > avant.getAsLong() - prix) {
                    this.avertir.accept("achat de " + acheteur.nom() + " : ses points sont passés de " + avant.getAsLong() + " à "
                            + apres.getAsLong() + ", la commande n'en a peut-être pas retiré " + prix);
                }
            });
        } catch (RuntimeException e) {
            // le plugin s'arrête : plus rien à attendre
            this.enAttente.remove(acheteur.id());
        }
    }

    /** Rend ce qui a été pris : la Monnaie, les éclats, et les points par la commande de remboursement. */
    private void rendre(Acheteur acheteur, PrixBoutique prix, boolean eclats, boolean argent, boolean points) {
        if (argent) {
            boolean rendu;
            try {
                rendu = this.argent.deposer(acheteur.id(), prix.argent());
            } catch (RuntimeException e) {
                rendu = false;
            }
            if (!rendu) {
                this.avertir.accept("achat de " + acheteur.nom() + " : " + prix.argent() + " centimes pas rendus, l'économie refuse");
            }
        }
        if (eclats) {
            acheteur.rendreEclats(prix.eclats());
        }
        if (points && !lancer(reglages().points().remboursement(), acheteur, prix.points(), "")) {
            this.avertir.accept("achat de " + acheteur.nom() + " : " + prix.points() + " points de métier pas rendus, la commande a échoué");
        }
    }

    /** Lance une commande de la console, ses variables remplies ; une commande qui lève vaut une commande refusée. */
    private boolean lancer(String modele, Acheteur acheteur, long points, String decoration) {
        String commande = modele.replace("{joueur}", acheteur.nom()).replace("{points}", String.valueOf(points))
                .replace("{modele}", decoration);
        try {
            return this.commandes.lancer(commande);
        } catch (RuntimeException e) {
            this.avertir.accept("commande « " + commande + " » refusée (" + e + ")");
            return false;
        }
    }
}
