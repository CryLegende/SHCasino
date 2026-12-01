package org.Cry_Legende.sHCasino;

import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Le rechargement des fichiers de configuration, sans serveur : tout est lu et vérifié dans un nouvel ensemble
 * ({@link Contenu}) avant que quoi que ce soit change. Un fichier illisible, un profil refusé ou un modèle refusé lève une
 * exception qui nomme le fichier et le profil, et celui qui appelle garde alors l'ensemble qu'il avait.
 */
final class Rechargeur {

    /**
     * Ce qu'un rechargement réussi a lu.
     *
     * @param contenu     le nouvel ensemble, à mettre en place d'un coup
     * @param redemarrage les réglages que ce fichier change mais que seul un redémarrage prend en compte (serveur,
     *                    base-de-donnees), vide quand il n'y en a pas
     */
    record Bilan(Contenu contenu, List<String> redemarrage) {
    }

    private Rechargeur() {
    }

    /**
     * Lit les fichiers de {@code dossier} (la copie du jar en valeurs par défaut) et les compare à ce qui tourne.
     *
     * @param serveurEnPlace nom du serveur lu au démarrage, null au premier chargement
     * @param baseEnPlace    adresse de la base lue au démarrage, null au premier chargement
     * @throws Exception rien n'est changé : le fichier ou le profil refusé est nommé dans le message
     */
    static Bilan construire(File dossier, Function<String, InputStream> ressource, String serveurEnPlace,
                            Settings.BaseConfig baseEnPlace) throws Exception {
        Contenu neuf = Contenu.lire(dossier, ressource);
        List<String> redemarrage = new ArrayList<>();
        if (serveurEnPlace != null && !serveurEnPlace.equals(neuf.settings().serveur())) {
            redemarrage.add("serveur");
        }
        if (baseEnPlace != null && !baseEnPlace.equals(neuf.settings().base())) {
            redemarrage.add("base-de-donnees");
        }
        return new Bilan(neuf, List.copyOf(redemarrage));
    }
}
