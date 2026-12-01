package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.ile.Role;

/**
 * Ce que devient un clic droit sur un modèle du casino, d'après la situation seule (sans effet, sans état) :
 * <ul>
 *   <li>casino pas prêt : « indisponible » sous le viseur ;</li>
 *   <li>pas une machine, ou son île n'existe plus : une simple décoration ;</li>
 *   <li>le chef ou un membre qui gère le casino : le menu de la machine, ouverte ou fermée ; accroupi devant une machine
 *       ouverte, la fiche des gains ;</li>
 *   <li>machine fermée : une décoration pour tous les autres ;</li>
 *   <li>machine ouverte : refus pour un membre de l'île, partie pour un visiteur (la fiche des gains s'il est accroupi),
 *       décoration tant que son jeu n'a pas de moteur.</li>
 * </ul>
 */
public final class Routage {

    private Routage() {
    }

    public enum Action {
        INDISPONIBLE,
        DECORATION,
        MENU_PROPRIETAIRE,
        REFUS_MEMBRE,
        JOUER,
        FICHE_GAINS
    }

    /**
     * @param pret       le casino est prêt
     * @param machine    le bloc cliqué est une machine enregistrée, dont le modèle est encore dans modeles.yml
     * @param role       ce que le joueur est pour l'île de la machine ; null quand cette île n'existe plus
     * @param ouverte    la machine est ouverte aux visiteurs
     * @param jeuPresent le jeu du modèle a un moteur
     * @param accroupi   le joueur est accroupi
     */
    public record Situation(boolean pret, boolean machine, Role role, boolean ouverte, boolean jeuPresent, boolean accroupi) {
    }

    public static Action decider(Situation s) {
        if (!s.pret()) {
            return Action.INDISPONIBLE;
        }
        if (!s.machine() || s.role() == null) {
            return Action.DECORATION;
        }
        if (s.role() == Role.GESTIONNAIRE) {
            // accroupi sur une machine ouverte, le propriétaire lit la fiche des gains comme ses visiteurs ; sinon son menu
            return s.accroupi() && s.ouverte() && s.jeuPresent() ? Action.FICHE_GAINS : Action.MENU_PROPRIETAIRE;
        }
        if (!s.ouverte()) {
            return Action.DECORATION;
        }
        if (s.role() == Role.MEMBRE) {
            return Action.REFUS_MEMBRE;
        }
        if (!s.jeuPresent()) {
            return Action.DECORATION;
        }
        return s.accroupi() ? Action.FICHE_GAINS : Action.JOUER;
    }
}
