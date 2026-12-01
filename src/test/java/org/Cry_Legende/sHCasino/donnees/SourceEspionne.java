package org.Cry_Legende.sHCasino.donnees;

import javax.sql.DataSource;
import java.io.PrintWriter;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Statement;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Logger;

/**
 * Une source H2 dont les connexions notent ce qu'on leur demande (auto-commit, annulation, fermeture, réglages de session),
 * dont on peut faire échouer l'annulation, et qui joue les {@code SET SESSION} de MariaDB que H2 ne connaît pas (notés,
 * pas envoyés).
 */
final class SourceEspionne implements DataSource {

    private final DataSource vraie;
    /** Vrai : {@code rollback()} lève sans rien annuler, comme une connexion qui vient de tomber. */
    volatile boolean annulationImpossible;
    /** Non nul : {@code rollback()} lève cette Error (pilote cassé) sans rien annuler. */
    volatile Error erreurAnnulation;
    /** Vrai : les connexions déjà ouvertes se disent mortes ({@code isValid} rend faux), comme après un redémarrage de MariaDB. */
    volatile boolean connexionsMortes;
    /** Vrai : plus aucune connexion ne s'ouvre, comme quand MariaDB ne répond plus. */
    volatile boolean baseInjoignable;
    final List<String> appels = new CopyOnWriteArrayList<>();

    SourceEspionne(DataSource vraie) {
        this.vraie = vraie;
    }

    @Override
    public Connection getConnection() throws SQLException {
        if (this.baseInjoignable) {
            throw new SQLException("base injoignable", "08S01");
        }
        Connection c = this.vraie.getConnection();
        boolean neeApresLaPanne = this.connexionsMortes;
        return (Connection) Proxy.newProxyInstance(SourceEspionne.class.getClassLoader(), new Class<?>[]{Connection.class},
                (proxy, m, args) -> {
                    switch (m.getName()) {
                        case "rollback" -> {
                            if (args == null && this.erreurAnnulation != null) {
                                this.appels.add("rollback en erreur");
                                throw this.erreurAnnulation;
                            }
                            if (args == null && this.annulationImpossible) {
                                this.appels.add("rollback refusé");
                                throw new SQLException("annulation impossible, connexion perdue", "08S01");
                            }
                            this.appels.add("rollback");
                        }
                        case "isValid" -> {
                            // une connexion ouverte avant la panne meurt avec elle ; celles d'après sont neuves
                            if (this.connexionsMortes && !neeApresLaPanne) {
                                return false;
                            }
                        }
                        case "setAutoCommit" -> this.appels.add("setAutoCommit(" + args[0] + ")");
                        case "commit" -> this.appels.add("commit");
                        case "close" -> this.appels.add("close");
                        case "createStatement" -> {
                            if (args == null) {
                                return instruction(c.createStatement());
                            }
                        }
                        default -> {
                        }
                    }
                    return appeler(m, c, args);
                });
    }

    /** Une instruction qui note les {@code SET SESSION} au lieu de les envoyer à H2. */
    private Statement instruction(Statement vraie) {
        return (Statement) Proxy.newProxyInstance(SourceEspionne.class.getClassLoader(), new Class<?>[]{Statement.class},
                (proxy, m, args) -> {
                    if (m.getName().equals("execute") && args != null && args.length == 1
                            && args[0] instanceof String sql && sql.startsWith("SET SESSION")) {
                        this.appels.add(sql);
                        return false;
                    }
                    return appeler(m, vraie, args);
                });
    }

    private static Object appeler(Method m, Object cible, Object[] args) throws Throwable {
        try {
            return m.invoke(cible, args);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    @Override
    public Connection getConnection(String utilisateur, String motDePasse) throws SQLException {
        throw new SQLFeatureNotSupportedException();
    }

    @Override
    public PrintWriter getLogWriter() throws SQLException {
        return this.vraie.getLogWriter();
    }

    @Override
    public void setLogWriter(PrintWriter out) throws SQLException {
        this.vraie.setLogWriter(out);
    }

    @Override
    public void setLoginTimeout(int secondes) throws SQLException {
        this.vraie.setLoginTimeout(secondes);
    }

    @Override
    public int getLoginTimeout() throws SQLException {
        return this.vraie.getLoginTimeout();
    }

    @Override
    public Logger getParentLogger() throws SQLFeatureNotSupportedException {
        throw new SQLFeatureNotSupportedException();
    }

    @Override
    public <T> T unwrap(Class<T> iface) throws SQLException {
        throw new SQLException("pas d'enveloppe");
    }

    @Override
    public boolean isWrapperFor(Class<?> iface) {
        return false;
    }
}
