package org.Cry_Legende.sHCasino.donnees;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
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
 *
 * <p>Si sa connexion tombe pendant que le plugin tourne (MariaDB redémarrée, connexion coupée), MariaDB rend le verrou
 * et un autre serveur pourrait le prendre : {@link #toujoursTenu()} le voit, {@link #reprendre()} le reprend si personne
 * ne l'a pris entre-temps. Ces deux appels font des requêtes : jamais sur le fil du serveur ({@link SanteVerrou} les lance
 * ailleurs).
 *
 * <p>À l'arrêt, rendre le verrou ne retient pas le serveur : si MariaDB ne répond plus, au bout de {@link #DELAI_RENDU} la
 * connexion est coupée, sur un fil à part que l'arrêt n'attend pas, et MariaDB rend le verrou à la fin de la session.
 */
public final class VerrouTables implements AutoCloseable, SanteVerrou.Verrou {

    /** Le plus long nom de verrou que MariaDB accepte. */
    static final int LONGUEUR_MAX = 64;

    /** Temps laissé à la connexion du verrou pour dire qu'elle est vivante, et à MariaDB pour dire qui tient le verrou. */
    private static final int DELAI_CONTROLE_SECONDES = 2;

    /** Temps laissé à l'arrêt pour que MariaDB rende le verrou ; au-delà, la connexion est coupée sans attendre sa réponse. */
    public static final Duration DELAI_RENDU = Duration.ofSeconds(2);

    /** D'où vient une connexion neuve (le pool de la base). */
    @FunctionalInterface
    interface Connexions {
        Connection ouvrir() throws SQLException;
    }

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

    private final Connexions connexions;
    private final Sql sql;
    private final String nom;
    private final Consumer<Connection> jeter;
    private final AtomicBoolean ferme = new AtomicBoolean();
    /**
     * La connexion qui tient le verrou et son numéro MariaDB ; changent seulement quand le verrou est repris. La connexion se
     * lit aussi sans le moniteur, par l'arrêt, qui ne fait pas la queue derrière un contrôle en cours.
     */
    private volatile Connection connexion;
    private long numero;

    private VerrouTables(Connexions connexions, Connection connexion, long numero, Sql sql, String nom,
                         Consumer<Connection> jeter) {
        this.connexions = connexions;
        this.connexion = connexion;
        this.numero = numero;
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
     * Prend le verrou sur une connexion de {@code connexions}, qui reste alors à lui jusqu'à {@link #close()}. Sans
     * attendre : si un autre le tient, lève {@link Occupe} ; la connexion est alors rendue, comme après toute erreur.
     */
    static VerrouTables prendre(Connexions connexions, Sql sql, String nom, Consumer<Connection> jeter)
            throws SQLException, Occupe {
        Objects.requireNonNull(nom, "nom");
        Connection connexion = connexions.ouvrir();
        long numero = poser(connexion, sql, nom, jeter);
        return new VerrouTables(connexions, connexion, numero, sql, nom, jeter);
    }

    /**
     * Pose le verrou sur {@code connexion} et rend son numéro MariaDB. En cas d'échec (occupé, erreur), la connexion est
     * jetée et fermée : elle a pu prendre le verrou avant l'erreur.
     */
    private static long poser(Connection connexion, Sql sql, String nom, Consumer<Connection> jeter) throws SQLException, Occupe {
        boolean garde = false;
        try {
            Long obtenu = nombre(connexion, sql.prendreVerrou, nom, 0);
            if (obtenu == null) {
                throw new SQLException("MariaDB n'a pas pu poser le verrou " + nom);
            }
            if (obtenu != 1) {
                throw new Occupe(nom, nombre(connexion, sql.detenteurVerrou, nom, 0));
            }
            try (Statement s = connexion.createStatement()) {
                s.execute(sql.garderConnexion);
            }
            Long numero = nombre(connexion, sql.numeroConnexion, null, 0);
            if (numero == null) {
                throw new SQLException("MariaDB n'a pas donné le numéro de la connexion du verrou " + nom);
            }
            garde = true;
            return numero;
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

    /**
     * Vrai si la connexion du verrou est vivante et que MariaDB dit que c'est bien elle qui le tient. Faux sinon, après
     * {@link #close()}, et aussi quand la question elle-même échoue : sans réponse sûre, le verrou compte comme perdu.
     * Fait des requêtes : hors du fil du serveur.
     */
    @Override
    public synchronized boolean toujoursTenu() {
        if (this.ferme.get()) {
            return false;
        }
        try {
            if (!this.connexion.isValid(DELAI_CONTROLE_SECONDES)) {
                return false;
            }
            Long detenteur = nombre(this.connexion, this.sql.detenteurVerrou, this.nom, DELAI_CONTROLE_SECONDES);
            return detenteur != null && detenteur == this.numero;
        } catch (SQLException | RuntimeException e) {
            return false;
        }
    }

    /**
     * Le verrou est perdu : le reprend, sans attendre, sur sa connexion si elle vit encore, sinon sur une connexion neuve
     * (l'ancienne est alors jetée). Vrai s'il est repris ; faux si un autre le tient, si la base ne répond pas, ou après
     * {@link #close()}. Fait des requêtes : hors du fil du serveur.
     */
    @Override
    public synchronized boolean reprendre() {
        if (this.ferme.get()) {
            return false;
        }
        try {
            if (this.connexion.isValid(DELAI_CONTROLE_SECONDES)
                    && Long.valueOf(1).equals(nombre(this.connexion, this.sql.prendreVerrou, this.nom, 0))) {
                return true;
            }
        } catch (SQLException | RuntimeException ignoree) {
            // l'ancienne connexion ne répond plus : une neuve est essayée
        }
        Connection neuve;
        long numeroNeuf;
        try {
            neuve = this.connexions.ouvrir();
        } catch (SQLException | RuntimeException e) {
            return false;
        }
        try {
            numeroNeuf = poser(neuve, this.sql, this.nom, this.jeter);
        } catch (SQLException | Occupe | RuntimeException e) {
            return false;
        }
        if (this.ferme.get()) {
            // l'arrêt est passé pendant la reprise : il a déjà rendu l'ancienne connexion, la neuve ne reste pas tenue
            jeterEtFermer(neuve, this.jeter);
            return false;
        }
        Connection ancienne = this.connexion;
        this.connexion = neuve;
        this.numero = numeroNeuf;
        jeterEtFermer(ancienne, this.jeter);
        if (this.ferme.get()) {
            // l'arrêt est passé entre ce contrôle et l'échange : il a pu ne voir que l'ancienne connexion
            jeterEtFermer(neuve, this.jeter);
            return false;
        }
        return true;
    }

    /** Rend le verrou et ferme sa connexion, sans attendre plus de {@link #DELAI_RENDU} ; un deuxième appel ne fait rien. */
    @Override
    public void close() {
        fermer(DELAI_RENDU);
    }

    /**
     * Rend le verrou et ferme sa connexion, sans attendre plus de {@code delai} la réponse de MariaDB, et sans faire la
     * queue derrière un contrôle ou une reprise en cours (ils s'arrêtent avec la connexion). Quand MariaDB ne répond pas à
     * temps, la connexion est coupée sur un fil à part, sans l'attendre : MariaDB rend le verrou à la fin de la session. Rend vrai si le verrou a été rendu à
     * temps, faux s'il a fallu couper ; un deuxième appel ne fait rien et rend vrai.
     */
    public boolean fermer(Duration delai) {
        if (!this.ferme.compareAndSet(false, true)) {
            return true;
        }
        Connection tenante = this.connexion;
        boolean rendu = TravailBorne.executer("SHCasino-verrou-rendu", delai, () -> {
            try {
                nombre(tenante, this.sql.libererVerrou, this.nom, 0);
            } catch (SQLException | RuntimeException ignoree) {
                // la connexion fermée juste après rend le verrou de toute façon
            } finally {
                jeterEtFermer(tenante, this.jeter);
            }
        });
        if (!rendu) {
            couper(tenante);
        }
        return rendu;
    }

    /**
     * Coupe la connexion sans attendre ce qu'elle fait : un fil bloqué en lecture sur elle repart en erreur. La coupure se
     * fait sur un fil à part, que personne n'attend : devant un mysqld figé, le pilote MariaDB ouvre une connexion neuve pour
     * tuer l'ancienne et peut y passer son délai de connexion (30 s), qui ferait dépasser à l'arrêt son budget.
     */
    private void couper(Connection tenante) {
        TravailBorne.lancer("SHCasino-verrou-coupure", () -> {
            try {
                tenante.abort(Runnable::run);
            } catch (SQLException | RuntimeException e) {
                jeterEtFermer(tenante, this.jeter);
            }
        });
    }

    /** Le nombre que rend la requête ({@code nom} en paramètre s'il est donné), null si elle ne rend rien ; délai 0 = aucun. */
    private static Long nombre(Connection connexion, String requete, String nom, int delaiSecondes) throws SQLException {
        try (PreparedStatement s = connexion.prepareStatement(requete)) {
            if (nom != null) {
                s.setString(1, nom);
            }
            if (delaiSecondes > 0) {
                s.setQueryTimeout(delaiSecondes);
            }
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
