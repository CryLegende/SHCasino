package org.Cry_Legende.sHCasino.gains;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Identifiants;
import org.Cry_Legende.sHCasino.donnees.Lectures;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.prix.Prix;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Les gains que les joueurs n'ont pas encore reçus. Une mise est prise dès le clic ; le gain, lui, est d'abord inscrit
 * en base comme « dû », puis payé une seule fois, et seulement après que cette ligne a disparu de la base.
 *
 * <p>Pour chaque gain, trois états : <b>dû</b> (en base et en mémoire, personne ne le paie), <b>en cours</b> (la ligne
 * est en train d'être supprimée en base, le versement suit dès que c'est validé), puis <b>payé</b> (il n'existe plus
 * nulle part). Un gain en cours est ignoré par tout autre appel : deux connexions rapprochées ou deux {@link #solder}
 * du même numéro ne le paient donc jamais deux fois.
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

    private enum Etat { DU, EN_COURS }

    private static final class Ligne {
        final GainDu gain;
        Etat etat = Etat.DU;

        Ligne(GainDu gain) {
            this.gain = gain;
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
        long id = this.numeros.getAsLong();
        while (this.lignes.containsKey(id)) {
            dire("numéro " + id + " déjà pris par un gain dû, un autre est donné");
            id = this.numeros.getAsLong();
        }
        GainDu gain = new GainDu(id, joueur, montant, raison, partie, this.horloge.getAsLong());
        this.lignes.put(gain.id(), new Ligne(gain));
        List<Operation> groupe = new ArrayList<>(1 + suite.size());
        groupe.add(ligneDe(gain));
        groupe.addAll(suite);
        if (!this.ecrivain.ajouter(groupe, null)) {
            dire("gain dû " + gain.id() + " pas inscrit en base pour " + gain.joueur() + ", " + Prix.ecrire(gain.montant())
                    + " pour " + gain.raison() + ", l'écriture est arrêtée : il n'existe qu'en mémoire et sera perdu à l'arrêt");
        }
        return gain;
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
                dire("gain dû " + gain.id() + " versé à " + gain.joueur() + ", " + Prix.ecrire(gain.montant()) + " pour "
                        + gain.raison());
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
