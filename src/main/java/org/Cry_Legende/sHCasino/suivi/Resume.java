package org.Cry_Legende.sHCasino.suivi;

import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.donnees.Lectures;
import org.Cry_Legende.sHCasino.prix.Prix;

import java.util.Map;

/**
 * La ligne du résumé à la connexion, à partir de ce que les parties de l'île ont rapporté pendant l'absence : rien quand
 * personne n'a joué, « a gagné » quand la caisse a gagné, « a perdu » sinon. Pur : ne touche ni la base ni le serveur.
 */
public record Resume(String cle, Map<String, String> variables) {

    /** Gain de la caisse ({@link Lectures.Statistiques#benefice}) : les mises moins la taxe moins les gains versés. */
    public static Resume de(Lectures.Statistiques parties, Messages messages) {
        if (parties.parties() <= 0) {
            return null;
        }
        long benefice = parties.benefice();
        String base = benefice >= 0 ? "info.resume-connexion" : "info.resume-connexion-perte";
        return new Resume(messages.accord(base, parties.parties()), Map.of("parties", Prix.ecrireEntier(parties.parties()),
                "montant", Prix.ecrire(Math.abs(benefice))));
    }
}
