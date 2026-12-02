package org.Cry_Legende.sHCasino.boutique;

/** Lance une commande depuis la console du serveur ; une interface pour que les tests notent les commandes au lieu de les lancer. */
@FunctionalInterface
public interface Commandes {

    /** Lance la commande (sans « / ») ; vrai quand le serveur l'a exécutée, faux quand elle est inconnue ou refusée. Fil du serveur. */
    boolean lancer(String commande);
}
