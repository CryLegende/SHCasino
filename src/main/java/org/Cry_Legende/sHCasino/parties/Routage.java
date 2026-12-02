package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.ile.Role;

/**
 * Ce que devient un clic droit sur un modèle du casino, d'après la situation seule (sans effet, sans état) :
 * <ul>
 *   <li>casino pas prêt : « indisponible » sous le viseur ;</li>
 *   <li>pas une machine, ou son île n'existe plus : une simple décoration ;</li>
 *   <li>le chef ou un membre qui gère le casino : le menu de la machine, ouverte ou fermée ; accroupi devant une machine
 *       ouverte, la fiche des gains. Sur un jeu ouvert où les membres jouent (le Pile ou Face), il joue comme les autres :
 *       son menu de joueur mène au menu de la machine ;</li>
 *   <li>machine fermée : une décoration pour tous les autres ;</li>
 *   <li>machine ouverte : refus pour un membre de l'île, sauf sur un jeu où les membres jouent ; partie pour un visiteur
 *       (la fiche des gains s'il est accroupi), décoration tant que son jeu n'a pas de moteur.</li>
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
     * @param membresJouent les membres de l'île jouent à ce jeu sur leurs propres machines (le Pile ou Face, quand
     *                      pile-ou-face.membres-jouent de config.yml le permet)
     */
    public record Situation(boolean pret, boolean machine, Role role, boolean ouverte, boolean jeuPresent, boolean accroupi,
                            boolean membresJouent) {

        /** Un jeu où les membres de l'île ne jouent pas. */
        public Situation(boolean pret, boolean machine, Role role, boolean ouverte, boolean jeuPresent, boolean accroupi) {
            this(pret, machine, role, ouverte, jeuPresent, accroupi, false);
        }
    }

    public static Action decider(Situation s) {
        if (!s.pret()) {
            return Action.INDISPONIBLE;
        }
        if (!s.machine() || s.role() == null) {
            return Action.DECORATION;
        }
        boolean jouable = s.ouverte() && s.jeuPresent();
        if (s.role() == Role.GESTIONNAIRE) {
            if (jouable && s.membresJouent()) {
                // il joue comme ses visiteurs ; le menu du jeu le mène au menu de la machine
                return s.accroupi() ? Action.FICHE_GAINS : Action.JOUER;
            }
            // accroupi sur une machine ouverte, le propriétaire lit la fiche des gains comme ses visiteurs ; sinon son menu
            return s.accroupi() && jouable ? Action.FICHE_GAINS : Action.MENU_PROPRIETAIRE;
        }
        if (!s.ouverte()) {
            return Action.DECORATION;
        }
        if (s.role() == Role.MEMBRE && !s.membresJouent()) {
            return Action.REFUS_MEMBRE;
        }
        if (!s.jeuPresent()) {
            return Action.DECORATION;
        }
        return s.accroupi() ? Action.FICHE_GAINS : Action.JOUER;
    }
}
