package org.Cry_Legende.sHCasino.dialogues;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Les jetons des boutons d'une fenêtre : chacun porte l'identifiant de ce chargement du plugin. Un bouton resté à l'écran
 * d'un chargement précédent (le plugin a été rechargé pendant que la fenêtre était ouverte) se reconnaît ainsi : le joueur
 * en reçoit une réponse au lieu d'un clic sans effet.
 */
final class Jetons {

    private final String instance = Long.toHexString(ThreadLocalRandom.current().nextLong());

    /** Un jeton neuf pour une fenêtre : « instance.hasard », des caractères permis dans une clé de clic. */
    String nouveau() {
        return this.instance + "." + Long.toHexString(ThreadLocalRandom.current().nextLong());
    }

    /**
     * Vrai quand {@code valeurDeCle} (« genre/jeton/geste ») est le bouton d'une fenêtre de ce genre ouverte par un autre
     * chargement du plugin : un jeton sans l'identifiant de celui-ci. Faux pour tout autre genre de clic, et pour un jeton de
     * ce chargement (même vieux : un double clic ne se prend pas pour un rechargement).
     */
    boolean dUnAutreChargement(String valeurDeCle, String genre) {
        String debut = genre + "/";
        if (!valeurDeCle.startsWith(debut)) {
            return false;
        }
        int fin = valeurDeCle.indexOf('/', debut.length());
        if (fin < 0) {
            return false;
        }
        return !valeurDeCle.substring(debut.length(), fin).startsWith(this.instance + ".");
    }
}
