package org.Cry_Legende.sHCasino.donnees;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Un jeu de tables (un préfixe dans une base) ne sert qu'à un seul serveur. Deux serveurs sur les mêmes tables
 * chargeraient chacun toutes les caisses et tous les gains dus : un joueur connecté aux deux serait payé deux fois, et
 * chacun écraserait les soldes de l'autre.
 *
 * <p>Au démarrage, le plugin prend un verrou nommé de MariaDB ({@code GET_LOCK}) sur une connexion du pool qu'il garde
 * jusqu'à l'arrêt. Un deuxième serveur sur les mêmes tables ne l'obtient pas ({@link Occupe}) et n'ouvre aucune partie.
 * Le verrou se libère à l'arrêt ({@link #close()}), ou tout seul si le processus meurt, puisque sa connexion tombe avec
 * lui.
 */
public final class VerrouTables implements AutoCloseable {

    /** Le plus long nom de verrou que MariaDB accepte. */
    static final int LONGUEUR_MAX = 64;

    /** Un autre processus tient déjà le verrou de ces tables. */
    public static final class Occupe extends Exception {
        private final String verrou;
        private final Long detenteur;

        Occupe(String verrou, Long detenteur) {
            super("verrou " + verrou + " déjà tenu par la connexion " + (detenteur == null ? "inconnue" : detenteur));
            this.verrou = verrou;
            this.detenteur = detenteur;
        }

        public String verrou() {
            return this.verrou;
        }

        /** Le numéro de la connexion MariaDB qui le tient ({@code SHOW PROCESSLIST} en donne l'hôte), absent s'il vient d'être rendu. */
        public Long detenteur() {
            return this.detenteur;
        }
    }

    private final Connection connexion;
    private final Sql sql;
    private final String nom;
    private final Consumer<Connection> jeter;
    private final AtomicBoolean ferme = new AtomicBoolean();

    private VerrouTables(Connection connexion, Sql sql, String nom, Consumer<Connection> jeter) {
        this.connexion = connexion;
        this.sql = sql;
        this.nom = nom;
        this.jeter = jeter;
    }

    /**
     * Le nom du verrou de ce jeu de tables : le préfixe suivi du nom de la base. Les verrous de MariaDB valent pour tout le
     * serveur MariaDB, toutes bases confondues ; un nom trop long garde son début et finit par une empreinte du tout.
     */
    public static String nom(String prefixe, String base) {
        String nom = prefixe + base;
        if (nom.length() <= LONGUEUR_MAX) {
            return nom;
        }
        String empreinte = String.format("~%08x", nom.hashCode());
        return nom.substring(0, LONGUEUR_MAX - empreinte.length()) + empreinte;
    }

    /**
     * Prend le verrou sur {@code connexion}, qui reste alors à lui jusqu'à {@link #close()}. Sans attendre : si un autre
     * le tient, lève {@link Occupe} ; la connexion est alors rendue, comme après toute erreur.
     */
    static VerrouTables prendre(Connection connexion, Sql sql, String nom, Consumer<Connection> jeter)
            throws SQLException, Occupe {
        Objects.requireNonNull(nom, "nom");
        boolean garde = false;
        try {
            Long obtenu = nombre(connexion, sql.prendreVerrou, nom);
            if (obtenu == null) {
                throw new SQLException("MariaDB n'a pas pu poser le verrou " + nom);
            }
            if (obtenu != 1) {
                throw new Occupe(nom, nombre(connexion, sql.detenteurVerrou, nom));
            }
            try (Statement s = connexion.createStatement()) {
                s.execute(sql.garderConnexion);
            }
            garde = true;
            return new VerrouTables(connexion, sql, nom, jeter);
        } finally {
            if (!garde) {
                // la connexion a pu prendre le verrou avant l'erreur : elle ne retourne pas au pool, elle est fermée
                jeterEtFermer(connexion, jeter);
            }
        }
    }

    public String nom() {
        return this.nom;
    }

    /** Rend le verrou et ferme sa connexion ; un deuxième appel ne fait rien. */
    @Override
    public void close() {
        if (!this.ferme.compareAndSet(false, true)) {
            return;
        }
        try {
            nombre(this.connexion, this.sql.libererVerrou, this.nom);
        } catch (SQLException | RuntimeException ignoree) {
            // la connexion fermée juste après rend le verrou de toute façon
        } finally {
            jeterEtFermer(this.connexion, this.jeter);
        }
    }

    private static Long nombre(Connection connexion, String requete, String nom) throws SQLException {
        try (PreparedStatement s = connexion.prepareStatement(requete)) {
            s.setString(1, nom);
            try (ResultSet r = s.executeQuery()) {
                if (!r.next()) {
                    return null;
                }
                long valeur = r.getLong(1);
                return r.wasNull() ? null : valeur;
            }
        }
    }

    private static void jeterEtFermer(Connection connexion, Consumer<Connection> jeter) {
        try {
            jeter.accept(connexion);
        } catch (RuntimeException ignoree) {
            // fermée juste après de toute façon
        }
        try {
            connexion.close();
        } catch (SQLException | RuntimeException ignoree) {
            // une connexion jetée peut se plaindre en se fermant : elle ne sert plus
        }
    }
}
