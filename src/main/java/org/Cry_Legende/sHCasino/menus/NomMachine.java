package org.Cry_Legende.sHCasino.menus;

/**
 * Le nom qu'un propriétaire donne à sa machine, tapé dans une fenêtre : sans codes de couleur ni de style, de 3 à 24
 * caractères ; rien du tout rend à la machine le nom de son modèle. Pur : ne touche ni le serveur ni la base.
 */
public final class NomMachine {

    public static final int MIN = 3;
    public static final int MAX = 24;

    /**
     * Ce que la saisie donne : {@code nom} (null = reprendre le nom du modèle) ou {@code refus} (clé de messages.yml ; rien ne
     * change). {@code nom} et {@code refus} ne sont jamais tous deux renseignés.
     */
    public record Lecture(String nom, String refus) {
        public boolean ok() {
            return this.refus == null;
        }
    }

    private NomMachine() {
    }

    public static Lecture lire(String saisie) {
        String propre = saisie == null ? "" : MenuProprietaire.sansCodes(saisie);
        if (propre.isEmpty()) {
            return new Lecture(null, null);
        }
        int longueur = propre.codePointCount(0, propre.length());
        if (longueur < MIN) {
            return new Lecture(null, "erreur.nom-trop-court");
        }
        if (longueur > MAX) {
            return new Lecture(null, "erreur.nom-trop-long");
        }
        return new Lecture(propre, null);
    }
}
