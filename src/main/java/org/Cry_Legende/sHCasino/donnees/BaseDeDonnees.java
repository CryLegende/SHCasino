package org.Cry_Legende.sHCasino.donnees;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.Cry_Legende.sHCasino.Settings;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Connexion MariaDB du plugin (petit pool), verrou « un seul serveur par jeu de tables », création des tables au
 * démarrage et écriture des opérations.
 *
 * <p>Le texte SQL est tout dans {@link Sql}. L'écriture des opérations ({@link #cible()}) tourne sur le fil d'écriture de
 * {@link Ecrivain}, jamais sur celui du serveur.
 */
public final class BaseDeDonnees implements AutoCloseable {

    /** Temps laissé à l'arrêt pour fermer le pool ; au-delà, la fermeture finit seule en arrière-plan. */
    public static final Duration DELAI_FERMETURE = Duration.ofSeconds(3);

    private final DataSource source;
    private final AutoCloseable fermeture;
    /** Sort une connexion du pool pour de bon (elle est fermée, jamais rendue) : celle dont l'annulation a échoué, celle du verrou. */
    private final Consumer<Connection> jeter;
    private final String prefixe;
    private final Sql sql;

    private BaseDeDonnees(DataSource source, AutoCloseable fermeture, Consumer<Connection> jeter, String prefixe) {
        this.source = source;
        this.fermeture = fermeture;
        this.jeter = jeter;
        this.prefixe = prefixe;
        this.sql = new Sql(prefixe);
    }

    /**
     * Ouvre le pool. Hikari essaie une première connexion tout de suite : si la base ne répond pas ou refuse le mot de
     * passe, l'appel lève l'erreur de Hikari ({@code RuntimeException}). Une des connexions reste au verrou
     * ({@link #verrouiller}) toute la vie du plugin, les autres servent à l'écriture et aux lectures.
     */
    public static BaseDeDonnees ouvrir(Settings.BaseConfig config) {
        HikariConfig hikari = new HikariConfig();
        // Sans pilote nommé, Hikari ne trouve que celui qu'un autre plugin a déjà enregistré
        hikari.setDriverClassName("org.mariadb.jdbc.Driver");
        hikari.setJdbcUrl(url(config));
        hikari.setUsername(config.utilisateur());
        hikari.setPassword(config.motDePasse());
        hikari.setPoolName("SHCasino");
        hikari.setMinimumIdle(1);
        hikari.setMaximumPoolSize(4);
        hikari.setConnectionTimeout(5_000);
        HikariDataSource pool = new HikariDataSource(hikari);
        return new BaseDeDonnees(pool, pool, pool::evictConnection, config.prefixe());
    }

    /** Une base déjà ouverte, pour les tests qui jouent le SQL sans MariaDB. */
    static BaseDeDonnees surSource(DataSource source, String prefixe) {
        return surSource(source, prefixe, connexion -> { });
    }

    /** Comme {@link #surSource(DataSource, String)}, avec ce qui sort une connexion du pool (les tests le regardent). */
    static BaseDeDonnees surSource(DataSource source, String prefixe, Consumer<Connection> jeter) {
        return new BaseDeDonnees(source, () -> { }, jeter, prefixe);
    }

    /** Comme le précédent, avec ce qui ferme le pool (les tests en font un qui ne revient pas). */
    static BaseDeDonnees surSource(DataSource source, String prefixe, Consumer<Connection> jeter, AutoCloseable fermeture) {
        return new BaseDeDonnees(source, fermeture, jeter, prefixe);
    }

    /** Adresse de la base ; une requête bloquée (disque plein…) finit en erreur après 30 s au lieu d'attendre toujours. */
    static String url(Settings.BaseConfig config) {
        return "jdbc:mariadb://" + config.hote() + ":" + config.port() + "/" + config.nom()
                + "?useUnicode=true&characterEncoding=utf8&socketTimeout=30000";
    }

    public Connection connexion() throws SQLException {
        return this.source.getConnection();
    }

    public String table(String nom) {
        return this.prefixe + nom;
    }

    Sql sql() {
        return this.sql;
    }

    /**
     * Prend le verrou de ce jeu de tables ({@link VerrouTables#nom}) sur une connexion gardée jusqu'à sa fermeture. Lève
     * {@link VerrouTables.Occupe} si un autre processus le tient déjà : un autre serveur se sert de ces tables.
     */
    public VerrouTables verrouiller(String nom) throws SQLException, VerrouTables.Occupe {
        return VerrouTables.prendre(this::connexion, this.sql, nom, this.jeter);
    }

    public void creerTables() throws SQLException {
        executer(this.sql.schema());
        executer(this.sql.miseAJour());
    }

    void executer(List<String> requetes) throws SQLException {
        try (Connection c = connexion(); Statement s = c.createStatement()) {
            for (String requete : requetes) {
                s.execute(requete);
            }
        }
    }

    /** L'écriture réelle, pour {@link Ecrivain} : un lot = une transaction, les opérations dans l'ordre. */
    public Ecrivain.Cible cible() {
        return new EcritureSql();
    }

    @Override
    public void close() {
        try {
            this.fermeture.close();
        } catch (Exception ignoree) {
            // un pool qui ne se ferme pas bien n'a plus rien à nous dire
        }
    }

    /**
     * Ferme le pool sans attendre plus de {@code delai} : quand MariaDB ne répond plus, la fermeture d'un pool peut attendre
     * ses connexions pendant des dizaines de secondes, et l'arrêt du serveur est compté. Rend faux si elle n'est pas finie à
     * temps ; elle continue alors seule, sur un fil à part qui ne retient pas la machine virtuelle.
     */
    public boolean fermer(Duration delai) {
        return TravailBorne.executer("SHCasino-fermeture-base", delai, this::close);
    }

    private final class EcritureSql implements Ecrivain.Cible {

        /**
         * Tout le lot dans une transaction. Si elle échoue, elle est annulée ; si même l'annulation échoue, de quelque façon
         * que ce soit (exception ou Error du pilote), la connexion est jetée hors du pool sans repasser en auto-commit (ce
         * qui validerait la moitié du lot déjà envoyée) : en la perdant, MariaDB annule ce qui n'est pas validé. Dans tous
         * les cas la connexion est fermée, donc jamais perdue pour le pool. Une connexion saine retourne au pool, qui remet
         * lui-même l'auto-commit.
         */
        @Override
        public void ecrire(List<Operation> lot) throws SQLException {
            Connection c = connexion();
            try {
                c.setAutoCommit(false);
                Map<String, PreparedStatement> requetes = new HashMap<>();
                try {
                    for (Operation op : lot) {
                        executer(c, requetes, op);
                    }
                } finally {
                    for (PreparedStatement requete : requetes.values()) {
                        requete.close();
                    }
                }
                c.commit();
            } catch (Throwable e) {
                boolean annulee;
                try {
                    c.rollback();
                    annulee = true;
                } catch (Throwable deuxieme) {
                    // même une Error : la connexion doit encore être jetée et fermée, sinon le pool la perd
                    e.addSuppressed(deuxieme);
                    annulee = false;
                }
                if (!annulee) {
                    try {
                        jeter.accept(c);
                    } catch (Throwable troisieme) {
                        e.addSuppressed(troisieme);
                    }
                }
                try {
                    c.close();
                } catch (Throwable quatrieme) {
                    e.addSuppressed(quatrieme);
                }
                throw e;
            }
            c.close();
        }

        private void executer(Connection c, Map<String, PreparedStatement> requetes, Operation op) throws SQLException {
            switch (op) {
                case Operation.PartieJouee p -> {
                    PreparedStatement s = requete(c, requetes, sql.ecrirePartie);
                    s.setLong(1, p.id());
                    s.setLong(2, p.machine());
                    s.setString(3, p.ile().toString());
                    s.setString(4, p.joueur().toString());
                    s.setString(5, couper(p.jeu(), Sql.LARGEUR_JEU));
                    s.setLong(6, p.mise());
                    s.setLong(7, p.taxe());
                    s.setLong(8, p.gain());
                    s.setString(9, couper(p.resultat(), Sql.LARGEUR_RESULTAT));
                    s.setLong(10, p.date());
                    s.executeUpdate();
                }
                case Operation.SoldeCaisse s0 -> {
                    PreparedStatement s = requete(c, requetes, sql.ecrireCaisse);
                    s.setString(1, s0.ile().toString());
                    s.setLong(2, s0.solde());
                    s.setLong(3, s0.date());
                    s.executeUpdate();
                }
                case Operation.GainDuCree g -> {
                    PreparedStatement s = requete(c, requetes, sql.ecrireGainDu);
                    s.setLong(1, g.id());
                    s.setString(2, g.joueur().toString());
                    s.setLong(3, g.montant());
                    s.setString(4, couper(g.raison(), Sql.LARGEUR_RAISON));
                    longOuNul(s, 5, g.partie());
                    s.setLong(6, g.date());
                    s.executeUpdate();
                }
                case Operation.GainDuSolde g -> {
                    PreparedStatement s = requete(c, requetes, sql.supprimerGainDu);
                    s.setLong(1, g.id());
                    s.executeUpdate();
                }
                case Operation.MouvementCaisse m -> {
                    PreparedStatement s = requete(c, requetes, sql.ecrireMouvement);
                    s.setLong(1, m.id());
                    s.setString(2, m.ile().toString());
                    uuidOuNul(s, 3, m.joueur());
                    s.setLong(4, m.montant());
                    s.setLong(5, m.soldeApres());
                    s.setString(6, couper(m.raison(), Sql.LARGEUR_RAISON));
                    s.setLong(7, m.date());
                    uuidOuNul(s, 8, m.chef());
                    s.executeUpdate();
                }
                case Operation.MachineEcrite m -> {
                    PreparedStatement s = requete(c, requetes, sql.ecrireMachine);
                    s.setLong(1, m.id());
                    s.setString(2, couper(m.serveur(), Sql.LARGEUR_SERVEUR));
                    s.setString(3, couper(m.monde(), Sql.LARGEUR_MONDE));
                    s.setInt(4, m.x());
                    s.setInt(5, m.y());
                    s.setInt(6, m.z());
                    s.setString(7, couper(m.modele(), Sql.LARGEUR_MODELE));
                    uuidOuNul(s, 8, m.ile());
                    s.setBoolean(9, m.ouverte());
                    s.setLong(10, m.mise());
                    s.setString(11, couper(m.profil(), Sql.LARGEUR_PROFIL));
                    if (m.nom() == null) {
                        s.setNull(12, Types.VARCHAR);
                    } else {
                        s.setString(12, couper(m.nom(), Sql.LARGEUR_NOM));
                    }
                    s.setLong(13, m.recordGain());
                    uuidOuNul(s, 14, m.recordJoueur());
                    longOuNul(s, 15, m.recordDate());
                    s.setLong(16, m.pose());
                    if (m.mises() == null) {
                        s.setNull(17, Types.VARCHAR);
                    } else {
                        s.setString(17, couper(m.mises(), Sql.LARGEUR_MISES));
                    }
                    if (m.options() == null) {
                        s.setNull(18, Types.VARCHAR);
                    } else {
                        s.setString(18, couper(m.options(), Sql.LARGEUR_OPTIONS));
                    }
                    s.executeUpdate();
                }
                case Operation.AchatBoutique a -> {
                    PreparedStatement s = requete(c, requetes, sql.ecrireAchat);
                    s.setLong(1, a.id());
                    s.setString(2, a.joueur().toString());
                    s.setString(3, a.ile().toString());
                    s.setString(4, couper(a.modele(), Sql.LARGEUR_MODELE));
                    s.setLong(5, a.argent());
                    s.setLong(6, a.points());
                    s.setInt(7, a.eclats());
                    s.setLong(8, a.date());
                    s.executeUpdate();
                }
                case Operation.AccueilVu a -> {
                    PreparedStatement s = requete(c, requetes, sql.ecrireAccueil);
                    s.setString(1, a.joueur().toString());
                    s.setLong(2, a.date());
                    s.executeUpdate();
                }
                case Operation.MachineSupprimee m -> {
                    PreparedStatement s = requete(c, requetes, sql.supprimerMachine);
                    s.setLong(1, m.id());
                    s.executeUpdate();
                }
                case Operation.IleSupprimee i -> {
                    PreparedStatement machines = requete(c, requetes, sql.supprimerMachinesDeIle);
                    machines.setString(1, i.ile().toString());
                    machines.executeUpdate();
                    PreparedStatement caisse = requete(c, requetes, sql.supprimerCaisse);
                    caisse.setString(1, i.ile().toString());
                    caisse.executeUpdate();
                }
            }
        }

        private PreparedStatement requete(Connection c, Map<String, PreparedStatement> requetes, String texte)
                throws SQLException {
            PreparedStatement requete = requetes.get(texte);
            if (requete == null) {
                requete = c.prepareStatement(texte);
                requetes.put(texte, requete);
            }
            return requete;
        }
    }

    private static void uuidOuNul(PreparedStatement s, int index, UUID valeur) throws SQLException {
        if (valeur == null) {
            s.setNull(index, Types.CHAR);
        } else {
            s.setString(index, valeur.toString());
        }
    }

    private static void longOuNul(PreparedStatement s, int index, Long valeur) throws SQLException {
        if (valeur == null) {
            s.setNull(index, Types.BIGINT);
        } else {
            s.setLong(index, valeur);
        }
    }

    /** Coupe un texte à la largeur de sa colonne : une valeur trop longue ferait refuser la ligne, et la file avec elle. */
    static String couper(String texte, int largeur) {
        if (texte.length() <= largeur) {
            return texte;
        }
        int fin = largeur;
        if (Character.isHighSurrogate(texte.charAt(fin - 1))) {
            fin--;
        }
        return texte.substring(0, fin);
    }
}
