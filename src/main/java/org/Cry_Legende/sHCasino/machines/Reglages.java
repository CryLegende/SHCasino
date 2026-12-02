package org.Cry_Legende.sHCasino.machines;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Les réglages qu'un propriétaire change sur sa machine : l'ouvrir ou la fermer, et choisir sa mise. Chaque changement
 * est fait en mémoire puis écrit en base (la machine entière, d'un seul coup).
 *
 * <p>Ne sert que sur le fil du serveur. Celui qui appelle (le menu du propriétaire) a déjà vérifié que le casino est
 * prêt et que le joueur a le droit de régler la machine ; une machine déjà retirée du registre est refusée ici aussi, pour
 * qu'un réglage tardif ne réécrive pas en base une machine supprimée. L'écriture d'une machine ne se refuse jamais quand la
 * base est lente : si l'écrivain est arrêté, il journalise la ligne perdue et le réglage ne vaut que jusqu'au prochain
 * redémarrage.
 *
 * <p>Après chaque réglage fait (jamais après un refus), {@code apresReglage} reçoit la machine : son étiquette se relit.
 */
public final class Reglages {

    /** Pourquoi un réglage est refusé ; chaque raison a son message dans messages.yml. */
    public enum Echec {
        /** L'île a déjà autant de machines ouvertes que le serveur le permet. */
        MAX_OUVERTES,
        /** Une partie tourne sur la machine : on n'y touche pas avant sa fin. */
        PARTIE_EN_COURS,
        /** Le jeu de la machine n'a pas de moteur : elle reste fermée. */
        JEU_INDISPONIBLE,
        /** La machine n'est plus posée (cassée, île supprimée) : rien n'est changé ni écrit. */
        RETIREE,
        /** Pile ou Face : éteindre la dernière mise permise, il en faut au moins une. */
        DERNIERE_MISE
    }

    /**
     * Le résultat d'un réglage : {@code echec} est null quand il est fait. {@code ouvertes} et {@code max} ne servent que pour
     * {@link Echec#MAX_OUVERTES} (les machines déjà ouvertes sur l'île, et le plus qu'elle puisse en ouvrir).
     */
    public record Issue(Echec echec, int ouvertes, int max) {

        public boolean ok() {
            return this.echec == null;
        }
    }

    private static final Issue FAIT = new Issue(null, 0, 0);

    private final Registre registre;
    private final Ecrivain ecrivain;
    private final String serveur;
    private final Consumer<Machine> apresReglage;

    /** @param serveur nom du serveur, écrit avec chaque machine */
    public Reglages(Registre registre, Ecrivain ecrivain, String serveur) {
        this(registre, ecrivain, serveur, m -> { });
    }

    /**
     * apresReglage runs after each setting done (never after a refusal); what it throws is caught, the setting stays.
     *
     * @param serveur nom du serveur, écrit avec chaque machine
     */
    public Reglages(Registre registre, Ecrivain ecrivain, String serveur, Consumer<Machine> apresReglage) {
        this.registre = Objects.requireNonNull(registre, "registre");
        this.ecrivain = Objects.requireNonNull(ecrivain, "ecrivain");
        this.serveur = Objects.requireNonNull(serveur, "serveur");
        this.apresReglage = Objects.requireNonNull(apresReglage, "apresReglage");
    }

    /**
     * Ouvre la machine si elle est fermée, la ferme si elle est ouverte. Fermer reste toujours possible hors partie ; ouvrir
     * demande un jeu qui a un moteur et une île qui n'a pas déjà {@code maxOuvertes} machines ouvertes. Une machine retirée
     * est refusée.
     *
     * @param jeuDisponible vrai quand le jeu du modèle de la machine a un moteur ({@link Jeux})
     */
    public Issue basculer(Machine m, int maxOuvertes, boolean jeuDisponible) {
        FilPrincipal.verifier("ouverture d'une machine");
        if (m.retiree()) {
            return new Issue(Echec.RETIREE, 0, 0);
        }
        if (m.occupee()) {
            return new Issue(Echec.PARTIE_EN_COURS, 0, 0);
        }
        if (!m.ouverte()) {
            if (!jeuDisponible) {
                return new Issue(Echec.JEU_INDISPONIBLE, 0, 0);
            }
            int ouvertes = this.registre.ouvertes(m.ile());
            if (ouvertes >= maxOuvertes) {
                return new Issue(Echec.MAX_OUVERTES, ouvertes, maxOuvertes);
            }
        }
        m.ouverte(!m.ouverte());
        this.ecrivain.ajouter(m.instantane(this.serveur));
        prevenir(m);
        return FAIT;
    }

    /**
     * Passe à la mise d'à côté dans {@code mises} (triée, de la plus petite à la plus grande), en boucle : après la plus
     * grande vient la plus petite. Refusé pendant une partie, et pour une machine retirée.
     *
     * @param precedente vrai pour la mise plus petite, faux pour la plus grande
     */
    public Issue changerMise(Machine m, List<Long> mises, boolean precedente) {
        FilPrincipal.verifier("mise d'une machine");
        if (m.retiree()) {
            return new Issue(Echec.RETIREE, 0, 0);
        }
        if (m.occupee()) {
            return new Issue(Echec.PARTIE_EN_COURS, 0, 0);
        }
        m.mise(voisine(mises, m.mise(), precedente));
        this.ecrivain.ajouter(m.instantane(this.serveur));
        prevenir(m);
        return FAIT;
    }

    /**
     * Pile ou Face : éteint cette mise si la table l'autorise, l'allume sinon (une table sans choix autorise toutes celles de
     * {@code toutes}). Une liste qui redevient {@code toutes} s'écrit vide. Refusé pour une machine retirée, pendant un duel
     * (occupée), et pour la dernière mise permise.
     *
     * @param toutes les mises du jeu (pile-ou-face.mises), de la plus petite à la plus grande
     */
    public Issue basculerMise(Machine m, long mise, List<Long> toutes) {
        FilPrincipal.verifier("mises d'une table de duel");
        if (m.retiree()) {
            return new Issue(Echec.RETIREE, 0, 0);
        }
        if (m.occupee()) {
            return new Issue(Echec.PARTIE_EN_COURS, 0, 0);
        }
        if (!toutes.contains(mise)) {
            return FAIT;
        }
        List<Long> choisies = toutes.stream().filter(m.mises()::contains).toList();
        List<Long> permises = choisies.isEmpty() ? toutes : choisies;
        List<Long> suite;
        if (permises.contains(mise)) {
            suite = permises.stream().filter(p -> p != mise).toList();
            if (suite.isEmpty()) {
                return new Issue(Echec.DERNIERE_MISE, 0, 0);
            }
        } else {
            suite = toutes.stream().filter(p -> p == mise || permises.contains(p)).toList();
        }
        m.mises(suite.equals(toutes) ? List.of() : suite);
        this.ecrivain.ajouter(m.instantane(this.serveur));
        prevenir(m);
        return FAIT;
    }

    /**
     * Pile ou Face : passe à la commission d'à côté dans {@code commissions} (triée), en boucle ; elle s'écrit dans le profil
     * de la table. Une table dont le profil n'est pas une de ces commissions prend la plus proche du bon côté, ou la première
     * (suivante) ou la dernière (précédente) quand il ne se lit pas. Refusé comme {@link #changerMise}.
     */
    public Issue changerCommission(Machine m, List<Integer> commissions, boolean precedente) {
        FilPrincipal.verifier("commission d'une table de duel");
        if (m.retiree()) {
            return new Issue(Echec.RETIREE, 0, 0);
        }
        if (m.occupee()) {
            return new Issue(Echec.PARTIE_EN_COURS, 0, 0);
        }
        long actuelle;
        try {
            actuelle = Long.parseLong(m.profil().trim());
        } catch (NumberFormatException illisible) {
            actuelle = precedente ? Long.MAX_VALUE : Long.MIN_VALUE;
        }
        long suivante = voisine(commissions.stream().map(Integer::longValue).toList(), actuelle, precedente);
        m.profil(String.valueOf(suivante));
        this.ecrivain.ajouter(m.instantane(this.serveur));
        prevenir(m);
        return FAIT;
    }

    /**
     * Passe au profil d'à côté dans {@code profils} (les identifiants permis pour cette machine, dans l'ordre de leur fichier),
     * en boucle ; une machine dont le profil n'y est plus (retiré du fichier) prend le premier. Refusé pendant une partie, et
     * pour une machine retirée. Rien ne bouge avec moins de deux profils : le réglage est « fait » sans écriture.
     */
    public Issue changerProfil(Machine m, List<String> profils) {
        FilPrincipal.verifier("profil d'une machine");
        if (m.retiree()) {
            return new Issue(Echec.RETIREE, 0, 0);
        }
        if (m.occupee()) {
            return new Issue(Echec.PARTIE_EN_COURS, 0, 0);
        }
        if (profils.isEmpty()) {
            return FAIT;
        }
        int actuel = profils.indexOf(m.profil());
        String suivant = profils.get((actuel + 1) % profils.size());
        if (suivant.equals(m.profil())) {
            return FAIT;
        }
        m.profil(suivant);
        this.ecrivain.ajouter(m.instantane(this.serveur));
        prevenir(m);
        return FAIT;
    }

    /**
     * Donne un nom à la machine ({@code nom} null : elle reprend celui de son modèle). Le nom est déjà vérifié par celui qui
     * appelle ({@link org.Cry_Legende.sHCasino.menus.NomMachine}). Refusé comme {@link #changerProfil}.
     */
    public Issue renommer(Machine m, String nom) {
        FilPrincipal.verifier("nom d'une machine");
        if (m.retiree()) {
            return new Issue(Echec.RETIREE, 0, 0);
        }
        if (m.occupee()) {
            return new Issue(Echec.PARTIE_EN_COURS, 0, 0);
        }
        m.nom(nom);
        this.ecrivain.ajouter(m.instantane(this.serveur));
        prevenir(m);
        return FAIT;
    }

    /** Le réglage est fait et écrit : ce qui le suit ne peut plus le défaire (l'affichage dit lui-même ses pannes). */
    /**
     * Pile ou Face : allume ou éteint le jeu contre la caisse de cette table, écrit dans ses options ({@code option}, « oui » ou
     * « non ») ; {@code actif} dit ce qu'il est avant le clic (son option, ou le réglage par défaut du serveur). Refusé comme
     * {@link #changerMise}.
     */
    public Issue basculerOption(Machine m, String option, boolean actif) {
        FilPrincipal.verifier("option d'une table");
        if (m.retiree()) {
            return new Issue(Echec.RETIREE, 0, 0);
        }
        if (m.occupee()) {
            return new Issue(Echec.PARTIE_EN_COURS, 0, 0);
        }
        m.option(option, actif ? "non" : "oui");
        this.ecrivain.ajouter(m.instantane(this.serveur));
        prevenir(m);
        return FAIT;
    }

    private void prevenir(Machine m) {
        try {
            this.apresReglage.accept(m);
        } catch (RuntimeException e) {
            // le réglage reste fait : une étiquette pas relue se rattrape au réglage ou à la partie suivante
        }
    }

    /**
     * La mise d'à côté dans la liste triée, en boucle ; une mise que le staff a retirée de la liste rejoint la plus proche du
     * bon côté.
     */
    static long voisine(List<Long> mises, long actuelle, boolean precedente) {
        if (precedente) {
            for (int i = mises.size() - 1; i >= 0; i--) {
                if (mises.get(i) < actuelle) {
                    return mises.get(i);
                }
            }
            return mises.get(mises.size() - 1);
        }
        for (long mise : mises) {
            if (mise > actuelle) {
                return mise;
            }
        }
        return mises.get(0);
    }
}
