package org.Cry_Legende.sHCasino.gains;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Identifiants;
import org.Cry_Legende.sHCasino.donnees.Lectures;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.prix.Prix;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Les gains que les joueurs n'ont pas encore reçus. Une mise est prise dès le clic ; le gain, lui, est d'abord inscrit
 * en base comme « dû », puis payé une seule fois, et seulement après que cette ligne a disparu de la base.
 *
 * <p>Pour chaque gain, quatre états : <b>tenu</b> (un jeton de roulette encore sur la table, voir plus bas : personne ne le
 * paie), <b>dû</b> (en base et en mémoire, personne ne le paie encore), <b>en cours</b> (la ligne est en train d'être
 * supprimée en base, le versement suit dès que c'est validé), puis <b>payé</b> (il n'existe plus nulle part). Un gain en
 * cours est ignoré par tout autre appel : deux connexions rapprochées ou deux {@link #solder} du même numéro ne le paient
 * donc jamais deux fois.
 *
 * <p>Un jeton de roulette posé pendant qu'une manche est ouverte est un gain <b>tenu</b> ({@link #tenir}) : en base, une
 * ligne de gain dû ordinaire ; en mémoire, ni la connexion ni {@link #solder} ne le paient, il est encore sur la table. La
 * manche le rend ({@link #rendre} : il redevient dû et se paie) ou le règle ({@link #regler} : il disparaît, les gains de
 * la manche naissent, le tout dans une seule transaction). Après un arrêt brutal, sa ligne relue est un gain dû ordinaire,
 * payé à la connexion suivante : un jeton revient une fois, jamais deux, jamais zéro.
 *
 * <p>L'ordre qui protège l'argent est celui de l'écrivain : {@link Operation.GainDuSolde} est écrit et validé, puis
 * seulement le versement part, sur le fil du serveur. Un arrêt brutal entre les deux perd au plus ce versement ; il ne
 * le fait jamais payer deux fois. Si le versement échoue, la ligne est réécrite avec le même numéro, la même partie et
 * la même date, et le gain reste dû jusqu'à la prochaine tentative (la prochaine connexion du joueur).
 *
 * <p>Ne sert que sur le fil du serveur : l'argent et l'état des gains ne se touchent pas ailleurs. Les gains que la base
 * garde se chargent une seule fois ({@link #charger}), au démarrage, avant tout autre usage.
 */
public final class GainsDus {

    /** Ce que le plugin sait faire de l'argent d'un joueur : l'ajouter à son compte, savoir s'il est là. */
    public interface Versement {
        /** Ajoute {@code montant} (centimes) au compte du joueur ; faux si l'économie refuse ou si le joueur doit être en ligne et ne l'est plus. */
        boolean deposer(UUID joueur, long montant);

        boolean enLigne(UUID joueur);
    }

    /**
     * Un gain dû. {@code partie} est la partie qui l'a fait naître (absente pour un remboursement), {@code cree} la date de sa
     * création en millisecondes ; ils survivent aux versements refusés.
     */
    public record GainDu(long id, UUID joueur, long montant, String raison, Long partie, long cree) {
        public GainDu {
            Objects.requireNonNull(joueur, "joueur");
            Objects.requireNonNull(raison, "raison");
            if (montant <= 0) {
                throw new IllegalArgumentException("un gain dû doit être positif (" + montant + " centimes lus)");
            }
        }
    }

    /** Un gain dû à faire naître dans un règlement ({@link #regler}). {@code partie} peut être absent. */
    public record Nouveau(UUID joueur, long montant, String raison, Long partie) { }

    /** {@code TENU} : un jeton de roulette sur une table dont la manche est ouverte, que rien ne paie tant qu'il y est. */
    private enum Etat { DU, EN_COURS, TENU }

    private static final class Ligne {
        final GainDu gain;
        Etat etat;

        Ligne(GainDu gain, Etat etat) {
            this.gain = gain;
            this.etat = etat;
        }

        Ligne(GainDu gain) {
            this(gain, Etat.DU);
        }
    }

    private final Ecrivain ecrivain;
    private final Versement versement;
    private final LongSupplier horloge;
    private final Consumer<String> journal;
    private final LongSupplier numeros;
    /** Les gains pas encore payés, du plus ancien numéro au plus récent (c'est l'ordre dans lequel on les paie). */
    private final Map<Long, Ligne> lignes = new TreeMap<>();
    private boolean charge;
    /**
     * Reçoit chaque gain dû qui vient d'être versé, pour le journal du casino. Sans cette sortie, la ligne de versement part
     * dans {@code journal} avec les anomalies.
     */
    private volatile Consumer<GainDu> versements;

    /** Branche la sortie des versements réussis (le journal du casino) : elle remplace la ligne de versement de la console. */
    public void versements(Consumer<GainDu> sortie) {
        this.versements = sortie;
    }

    public GainsDus(Ecrivain ecrivain, Versement versement, LongSupplier horloge, Consumer<String> journal) {
        this(ecrivain, versement, horloge, journal, Identifiants::prochain);
    }

    /** Comme le constructeur public, avec la source des numéros (les tests en donnent un déjà pris). */
    GainsDus(Ecrivain ecrivain, Versement versement, LongSupplier horloge, Consumer<String> journal, LongSupplier numeros) {
        this.ecrivain = Objects.requireNonNull(ecrivain, "ecrivain");
        this.versement = Objects.requireNonNull(versement, "versement");
        this.horloge = Objects.requireNonNull(horloge, "horloge");
        this.journal = Objects.requireNonNull(journal, "journal");
        this.numeros = Objects.requireNonNull(numeros, "numeros");
    }

    /**
     * Inscrit un gain dû : il est gardé en mémoire et sa ligne part en base. {@code partie} peut être absent. Son numéro
     * n'est jamais celui d'un gain déjà connu : la ligne d'un autre joueur serait écrasée en base et en mémoire.
     */
    public GainDu creer(UUID joueur, long montant, String raison, Long partie) {
        return creer(joueur, montant, raison, partie, List.of());
    }

    /**
     * Inscrit un gain dû et l'écrit avec ces lignes, dans le même groupe donc la même transaction (la ligne du gain
     * d'abord) : la base a le gain et les lignes qui l'expliquent (la partie, le solde de la caisse), ou n'a rien. Même
     * règle des numéros que {@link #creer(UUID, long, String, Long)}.
     */
    public GainDu creer(UUID joueur, long montant, String raison, Long partie, List<Operation> avec) {
        FilPrincipal.verifier("création d'un gain dû");
        List<Operation> suite = List.copyOf(avec);   // une ligne absente est refusée ici, avant que le gain existe
        return inscrire(joueur, montant, raison, partie, suite, Etat.DU);
    }

    /**
     * Inscrit un gain TENU : en base c'est un gain dû ordinaire (une ligne GainDuCree, seule dans son groupe), en mémoire il
     * n'est payé ni par connexion ni par solder tant qu'il est tenu ; rendre le libère et le paie, regler le fait disparaître.
     * Après un arrêt brutal, la ligne relue par charger est un gain dû ordinaire, payé à la connexion suivante. Même règle des
     * numéros que creer. Ne lève qu'avant que la ligne existe (mauvais fil, montant pas positif).
     */
    public GainDu tenir(UUID joueur, long montant, String raison) {
        FilPrincipal.verifier("jeton tenu");
        return inscrire(joueur, montant, raison, null, List.of(), Etat.TENU);
    }

    /**
     * Le gain tenu redevient dû et se paie comme {@link #solder(long, Consumer)} : sa ligne est supprimée en base, puis l'argent
     * versé ; joueur hors ligne : apres(false), la ligne reste, payée à sa connexion. Un numéro qui n'est pas tenu ne fait rien
     * et {@code apres} n'est pas appelé.
     */
    public void rendre(long id, Consumer<Boolean> apres) {
        FilPrincipal.verifier("jeton rendu");
        Objects.requireNonNull(apres, "apres");
        Ligne ligne = this.lignes.get(id);
        if (ligne == null || ligne.etat != Etat.TENU) {
            return;
        }
        // dû dès maintenant : si le versement ne se fait pas tout de suite, la connexion suivante le paie
        ligne.etat = Etat.DU;
        solder(id, apres);
    }

    /**
     * Règle des gains tenus (les jetons d'une manche) : ils disparaissent de la mémoire (plus jamais payés), les nouveaux gains
     * dus naissent, et tout part en UN groupe donc une transaction : [GainDuSolde de chaque tenu, GainDuCree de chaque
     * nouveau, puis {@code avec}]. Un numéro de {@code tenus} qui n'est pas TENU lève IllegalStateException avant que rien ne
     * change. Rend les nouveaux gains, dans l'ordre de {@code nouveaux}. Écriture arrêtée : journalisé comme creer.
     *
     * <p>Un nouveau gain refusé (montant pas positif, joueur absent) lève aussi avant que rien ne change. Le groupe est remis à
     * l'écrivain avant que la mémoire change : s'il lève, les jetons sont toujours tenus et aucun gain n'est né.
     */
    public List<GainDu> regler(Collection<Long> tenus, List<Nouveau> nouveaux, List<Operation> avec) {
        FilPrincipal.verifier("règlement de jetons tenus");
        List<Long> ids = List.copyOf(tenus);
        List<Nouveau> neufs = List.copyOf(nouveaux);
        List<Operation> suite = List.copyOf(avec);
        for (long id : ids) {
            Ligne ligne = this.lignes.get(id);
            if (ligne == null || ligne.etat != Etat.TENU) {
                throw new IllegalStateException("le gain " + id + " n'est pas un jeton tenu ("
                        + (ligne == null ? "inconnu" : ligne.etat) + "), rien n'est réglé");
            }
        }
        long cree = this.horloge.getAsLong();
        Set<Long> donnes = new HashSet<>();
        List<GainDu> gains = new ArrayList<>(neufs.size());
        for (Nouveau neuf : neufs) {
            long id = numeroLibre(donnes);
            donnes.add(id);
            gains.add(new GainDu(id, neuf.joueur(), neuf.montant(), neuf.raison(), neuf.partie(), cree));
        }
        List<Operation> groupe = new ArrayList<>(ids.size() + gains.size() + suite.size());
        for (long id : ids) {
            groupe.add(new Operation.GainDuSolde(id));
        }
        for (GainDu gain : gains) {
            groupe.add(ligneDe(gain));
        }
        groupe.addAll(suite);
        if (groupe.isEmpty()) {
            return List.of();
        }
        boolean ecrit = this.ecrivain.ajouter(groupe, null);
        for (long id : ids) {
            this.lignes.remove(id);
        }
        for (GainDu gain : gains) {
            this.lignes.put(gain.id(), new Ligne(gain));
        }
        if (!ecrit) {
            if (!ids.isEmpty()) {
                dire("jetons tenus " + ids + " réglés sans que le règlement soit inscrit en base, l'écriture est arrêtée : leurs"
                        + " lignes, si elles ont été écrites, restent en base, ils seront rendus à la connexion après le"
                        + " redémarrage");
            }
            for (GainDu gain : gains) {
                direPasInscrit(gain);
            }
        }
        return List.copyOf(gains);
    }

    /** Le gain gardé en mémoire et sa ligne écrite avec {@code suite}, dans un seul groupe (la ligne du gain d'abord). */
    private GainDu inscrire(UUID joueur, long montant, String raison, Long partie, List<Operation> suite, Etat etat) {
        GainDu gain = new GainDu(numeroLibre(Set.of()), joueur, montant, raison, partie, this.horloge.getAsLong());
        this.lignes.put(gain.id(), new Ligne(gain, etat));
        List<Operation> groupe = new ArrayList<>(1 + suite.size());
        groupe.add(ligneDe(gain));
        groupe.addAll(suite);
        if (!this.ecrivain.ajouter(groupe, null)) {
            direPasInscrit(gain);
        }
        return gain;
    }

    /**
     * Un numéro qui n'est ni celui d'un gain connu ni l'un de {@code donnes} : la ligne d'un autre joueur serait écrasée en
     * base et en mémoire.
     */
    private long numeroLibre(Set<Long> donnes) {
        long id = this.numeros.getAsLong();
        while (this.lignes.containsKey(id) || donnes.contains(id)) {
            dire("numéro " + id + " déjà pris par un gain dû, un autre est donné");
            id = this.numeros.getAsLong();
        }
        return id;
    }

    private void direPasInscrit(GainDu gain) {
        dire("gain dû " + gain.id() + " pas inscrit en base pour " + gain.joueur() + ", " + Prix.ecrire(gain.montant())
                + " pour " + gain.raison() + ", l'écriture est arrêtée : il n'existe qu'en mémoire et sera perdu à l'arrêt");
    }

    /**
     * Paie le gain : sa ligne est supprimée en base, puis, une fois la suppression validée et sur le fil du serveur,
     * l'argent est versé. {@code apres} reçoit vrai si le joueur a bien été payé, faux si le gain reste dû (versement
     * refusé, ou joueur absent : il sera payé à sa prochaine connexion).
     *
     * <p>Un numéro inconnu, déjà payé ou en cours de paiement ne fait rien, et {@code apres} n'est pas appelé : seul l'appel
     * qui lance le paiement est rappelé. Le versement fait écrit une ligne à la console.
     */
    public void solder(long id, Consumer<Boolean> apres) {
        solder(id, true, apres);
    }

    /**
     * Comme {@link #solder(long, Consumer)} ; {@code ligneSiVerse} faux : un versement fait n'écrit pas de ligne à la console
     * (le gain d'une partie payé à la fin de son animation, déjà dans l'historique des parties). Un versement refusé ou en
     * panne écrit toujours la sienne.
     */
    public void solder(long id, boolean ligneSiVerse, Consumer<Boolean> apres) {
        FilPrincipal.verifier("paiement d'un gain dû");
        Objects.requireNonNull(apres, "apres");
        Ligne ligne = this.lignes.get(id);
        if (ligne == null || ligne.etat != Etat.DU) {
            return;
        }
        if (!this.versement.enLigne(ligne.gain.joueur())) {
            // la ligne reste en base : le joueur sera payé quand il se reconnectera
            rappeler(apres, false);
            return;
        }
        ligne.etat = Etat.EN_COURS;
        try {
            if (!this.ecrivain.ajouter(new Operation.GainDuSolde(id), () -> verser(ligne, ligneSiVerse, apres))) {
                // l'écriture est arrêtée : la suppression n'est pas partie, la ligne reste en base et le gain reste dû
                ligne.etat = Etat.DU;
                dire("gain dû " + id + " non payé à " + ligne.gain.joueur() + ", " + Prix.ecrire(ligne.gain.montant())
                        + " pour " + ligne.gain.raison() + ", l'écriture est arrêtée : sa ligne reste en base, il sera payé à la"
                        + " prochaine connexion après un redémarrage");
                rappeler(apres, false);
            }
        } catch (RuntimeException | Error e) {
            // la suppression n'est pas partie : le gain est toujours dû, tel quel
            if (this.lignes.get(id) == ligne && ligne.etat == Etat.EN_COURS) {
                ligne.etat = Etat.DU;
            }
            throw e;
        }
    }

    /**
     * Reprend les gains que la base garde, au démarrage, avant que quiconque joue. Une seule fois, sur un registre neuf :
     * une lecture faite avant un paiement remettrait « dû » un gain déjà versé, qui serait payé deux fois. Une ligne
     * illisible est journalisée et ignorée, sans bloquer les autres.
     *
     * @throws IllegalStateException si les gains sont déjà chargés, ou si un gain a déjà été créé
     */
    public void charger(List<Lectures.GainDuLu> lus) {
        FilPrincipal.verifier("chargement des gains dus");
        if (this.charge || !this.lignes.isEmpty()) {
            throw new IllegalStateException("les gains dus se chargent une seule fois, au démarrage, avant tout autre gain");
        }
        this.charge = true;
        for (Lectures.GainDuLu lu : lus) {
            if (this.lignes.containsKey(lu.id())) {
                continue;
            }
            try {
                this.lignes.put(lu.id(), new Ligne(new GainDu(lu.id(), lu.joueur(), lu.montant(), lu.raison(), lu.partie(), lu.cree())));
            } catch (RuntimeException e) {
                dire("gain dû " + lu.id() + " illisible, ignoré (" + e.getMessage() + ")");
            }
        }
    }

    /** Paie tout ce que le joueur attend, du plus ancien gain au plus récent ; ce qui est déjà en cours de paiement est laissé. */
    public void connexion(UUID joueur) {
        FilPrincipal.verifier("gains dus à la connexion");
        Objects.requireNonNull(joueur, "joueur");
        if (!this.versement.enLigne(joueur)) {
            return;
        }
        List<Long> aPayer = new ArrayList<>();
        for (Ligne ligne : this.lignes.values()) {
            if (ligne.etat == Etat.DU && ligne.gain.joueur().equals(joueur)) {
                aPayer.add(ligne.gain.id());
            }
        }
        for (long id : aPayer) {
            solder(id, ok -> { });
        }
    }

    /** Ce que le joueur attend encore, en centimes (ce qui est en cours de paiement compte jusqu'à son versement). */
    public long totalDu(UUID joueur) {
        FilPrincipal.verifier("total des gains dus");
        long total = 0;
        for (Ligne ligne : this.lignes.values()) {
            if (ligne.gain.joueur().equals(joueur)) {
                total += ligne.gain.montant();
            }
        }
        return total;
    }

    /**
     * Vrai tant que ce gain n'est pas versé : tenu, dû ou en cours de paiement. Faux une fois versé, ou pour un numéro
     * inconnu. Une manche de roulette s'en sert à la fin de la bille : un gagnant revenu pendant qu'elle roulait a déjà été
     * payé par sa connexion.
     */
    public boolean du(long id) {
        FilPrincipal.verifier("lecture d'un gain dû");
        return this.lignes.containsKey(id);
    }

    /** Le nombre de gains pas encore payés, tous joueurs confondus. */
    public int enAttente() {
        FilPrincipal.verifier("nombre de gains dus");
        return this.lignes.size();
    }

    /**
     * La suppression de la ligne est validée : on verse. Un versement qui échoue, de quelque façon que ce soit (refus,
     * exception, Error d'un fournisseur d'économie cassé), remet le gain dû, ou le journalise PERDU si sa ligne ne peut
     * plus être réécrite : jamais de gain coincé « en cours » sans trace. Une {@link VirtualMachineError} (mémoire
     * épuisée…) est traitée de même, puis repart.
     */
    private void verser(Ligne ligne, boolean ligneSiVerse, Consumer<Boolean> apres) {
        GainDu gain = ligne.gain;
        boolean verse = false;
        String cause = "";
        VirtualMachineError fatale = null;
        try {
            FilPrincipal.verifier("versement d'un gain dû");
            verse = this.versement.deposer(gain.joueur(), gain.montant());
        } catch (VirtualMachineError e) {
            fatale = e;
            cause = " (" + e + ")";
        } catch (Throwable e) {
            cause = " (" + e + ")";
        }
        if (verse) {
            this.lignes.remove(gain.id());
            if (ligneSiVerse) {
                Consumer<GainDu> sortie = this.versements;
                if (sortie == null) {
                    dire("gain dû " + gain.id() + " versé à " + gain.joueur() + ", " + Prix.ecrire(gain.montant()) + " pour "
                            + gain.raison());
                } else {
                    try {
                        sortie.accept(gain);
                    } catch (RuntimeException ignoree) {
                        // un journal qui échoue ne défait pas un paiement
                    }
                }
            }
        } else {
            ligne.etat = Etat.DU;
            String valeur = Prix.ecrire(gain.montant()) + " pour " + gain.raison() + cause;
            try {
                if (ecrire(gain)) {
                    dire("gain dû " + gain.id() + " non versé à " + gain.joueur() + ", " + valeur
                            + ", il reste dû jusqu'à la prochaine connexion");
                } else {
                    // la ligne a été supprimée en base et personne ne peut la réécrire : l'argent n'existe plus nulle part
                    dire("gain dû " + gain.id() + " PERDU pour " + gain.joueur() + ", " + valeur
                            + ", sa ligne est déjà supprimée en base et l'écriture est arrêtée : à rendre au joueur à la main");
                }
            } catch (RuntimeException | LinkageError e) {
                dire("gain dû " + gain.id() + " non versé à " + gain.joueur() + ", " + valeur + ", pas remis en base (" + e
                        + "), gardé en mémoire jusqu'au prochain arrêt");
            }
        }
        rappeler(apres, verse);
        if (fatale != null) {
            throw fatale;
        }
    }

    /** Vrai si la ligne est partie dans la file d'écriture, faux si l'écriture est arrêtée (l'écrivain l'a alors journalisé). */
    private boolean ecrire(GainDu gain) {
        return this.ecrivain.ajouter(ligneDe(gain));
    }

    private static Operation.GainDuCree ligneDe(GainDu gain) {
        return new Operation.GainDuCree(gain.id(), gain.joueur(), gain.montant(), gain.raison(), gain.partie(), gain.cree());
    }

    private void rappeler(Consumer<Boolean> apres, boolean verse) {
        try {
            apres.accept(verse);
        } catch (VirtualMachineError e) {
            dire("un rappel après paiement d'un gain dû a échoué : " + e);
            throw e;
        } catch (Throwable e) {
            dire("un rappel après paiement d'un gain dû a échoué : " + e);
        }
    }

    private void dire(String message) {
        try {
            this.journal.accept(message);
        } catch (RuntimeException ignoree) {
            // un journal qui échoue ne doit pas défaire un paiement
        }
    }
}
