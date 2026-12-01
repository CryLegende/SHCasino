package org.Cry_Legende.sHCasino.donnees;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le verrou « un seul serveur par jeu de tables » joué contre H2, où GET_LOCK, IS_USED_LOCK et RELEASE_LOCK de MariaDB
 * sont refaits en Java : un verrou par nom, tenu par une session (comme MariaDB, où il appartient à la connexion).
 */
public class VerrouTablesTest {

    static final AtomicInteger NUMERO = new AtomicInteger();
    /** Nom du verrou → session H2 qui le tient. */
    static final Map<String, Integer> TENUS = new ConcurrentHashMap<>();

    SourceEspionne source;
    List<Connection> jetees;
    BaseDeDonnees base;

    @BeforeEach void ouvrir() throws SQLException {
        TENUS.clear();
        JdbcDataSource h2 = new JdbcDataSource();
        h2.setURL("jdbc:h2:mem:verrou" + NUMERO.incrementAndGet() + ";MODE=MariaDB;DB_CLOSE_DELAY=-1");
        h2.setUser("sa");
        try (Connection c = h2.getConnection(); Statement s = c.createStatement()) {
            String ici = VerrouTablesTest.class.getName();
            s.execute("CREATE ALIAS GET_LOCK FOR '" + ici + ".getLock'");
            s.execute("CREATE ALIAS IS_USED_LOCK FOR '" + ici + ".isUsedLock'");
            s.execute("CREATE ALIAS RELEASE_LOCK FOR '" + ici + ".releaseLock'");
            s.execute("CREATE ALIAS CONNECTION_ID FOR '" + ici + ".connectionId'");
        }
        this.source = new SourceEspionne(h2);
        this.jetees = new CopyOnWriteArrayList<>();
        this.base = BaseDeDonnees.surSource(this.source, "casino_", this.jetees::add);
    }

    @AfterEach void fermer() throws SQLException {
        try (Connection c = this.base.connexion(); Statement s = c.createStatement()) {
            s.execute("DROP ALL OBJECTS");
        }
    }

    private static int session(Connection c) throws SQLException {
        try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("SELECT SESSION_ID()")) {
            r.next();
            return r.getInt(1);
        }
    }

    /** GET_LOCK(nom, attente) : 1 pris (ou déjà à cette session), 0 tenu par une autre. */
    public static Long getLock(Connection c, String nom, int attente) throws SQLException {
        int ici = session(c);
        Integer tenu = TENUS.putIfAbsent(nom, ici);
        return tenu == null || tenu == ici ? 1L : 0L;
    }

    /** IS_USED_LOCK(nom) : la session qui le tient, ou NULL. */
    public static Long isUsedLock(Connection c, String nom) {
        Integer tenu = TENUS.get(nom);
        return tenu == null ? null : tenu.longValue();
    }

    /** CONNECTION_ID() : le numéro de la session, celui que rend IS_USED_LOCK pour elle. */
    public static Long connectionId(Connection c) throws SQLException {
        return (long) session(c);
    }

    /** RELEASE_LOCK(nom) : 1 rendu, 0 tenu par une autre, NULL inconnu. */
    public static Long releaseLock(Connection c, String nom) throws SQLException {
        int ici = session(c);
        Integer tenu = TENUS.get(nom);
        if (tenu == null) {
            return null;
        }
        return TENUS.remove(nom, ici) ? 1L : 0L;
    }

    @Test void unSeulServeurObtientLeVerrouDesTables() throws Exception {
        VerrouTables premier = this.base.verrouiller("casino_minecraft");
        assertTrue(TENUS.containsKey("casino_minecraft"));
        BaseDeDonnees autreServeur = BaseDeDonnees.surSource(this.source, "casino_", this.jetees::add);
        VerrouTables.Occupe refus = assertThrows(VerrouTables.Occupe.class, () -> autreServeur.verrouiller("casino_minecraft"));
        assertEquals("casino_minecraft", refus.verrou());
        assertEquals(TENUS.get("casino_minecraft").longValue(), refus.detenteur(), "la connexion qui le tient est nommée");
        assertTrue(refus.getMessage().contains("casino_minecraft"), refus.getMessage());
        assertEquals(1, this.jetees.size(), "la connexion du refus est fermée, pas gardée");
        premier.close();
    }

    @Test void leVerrouGardeSaConnexionEnViePourToutLeTempsDuPlugin() throws Exception {
        VerrouTables verrou = this.base.verrouiller("casino_minecraft");
        assertTrue(this.source.appels.contains("SET SESSION wait_timeout = 31536000"), this.source.appels.toString());
        assertTrue(this.source.appels.stream().noneMatch("close"::equals), "la connexion du verrou reste ouverte");
        assertTrue(this.jetees.isEmpty());
        verrou.close();
        assertTrue(this.source.appels.contains("close"));
        assertEquals(1, this.jetees.size(), "à l'arrêt elle est sortie du pool, pas rendue avec ses réglages");
    }

    @Test void unVerrouRenduSeReprendAuDemarrageSuivant() throws Exception {
        VerrouTables avant = this.base.verrouiller("casino_minecraft");
        avant.close();
        avant.close();
        assertNull(TENUS.get("casino_minecraft"), "rendu à l'arrêt");
        BaseDeDonnees apresRedemarrage = BaseDeDonnees.surSource(this.source, "casino_", this.jetees::add);
        VerrouTables apres = apresRedemarrage.verrouiller("casino_minecraft");
        assertTrue(TENUS.containsKey("casino_minecraft"));
        apres.close();
    }

    @Test void deuxJeuxDeTablesOntDeuxVerrous() throws Exception {
        VerrouTables casino = this.base.verrouiller(VerrouTables.nom("casino_", "minecraft"));
        VerrouTables autre = this.base.verrouiller(VerrouTables.nom("essai_", "minecraft"));
        assertEquals(2, TENUS.size());
        casino.close();
        autre.close();
    }

    @Test void leNomDuVerrouEstLePrefixePuisLaBaseEtTientDansSoixanteQuatreCaracteres() {
        assertEquals("casino_mc_casino_Opale", VerrouTables.nom("casino_", "mc_casino_Opale"));
        String prefixe = "p".repeat(32);
        String longue = VerrouTables.nom(prefixe, "b".repeat(64));
        assertEquals(VerrouTables.LONGUEUR_MAX, longue.length());
        assertTrue(longue.startsWith(prefixe), longue);
        String autre = VerrouTables.nom(prefixe, "b".repeat(63) + "c");
        assertEquals(VerrouTables.LONGUEUR_MAX, autre.length());
        assertTrue(!longue.equals(autre), "deux bases longues qui ne diffèrent qu'à la fin gardent deux verrous");
    }

    // --- verrou perdu pendant que le plugin tourne (ruling Q8) -----------------------------------------------------

    @Test void unVerrouTenuSeVoitTenu() throws Exception {
        VerrouTables verrou = this.base.verrouiller("casino_minecraft");
        assertTrue(verrou.toujoursTenu());
        assertTrue(verrou.toujoursTenu(), "le contrôle ne change rien");
        verrou.close();
    }

    /** Un autre a le verrou (le nôtre a été rendu entre-temps) : perdu, et il ne se reprend pas tant que l'autre le tient. */
    @Test void unVerrouPrisParUnAutreEstPerduEtNeSeReprendPas() throws Exception {
        VerrouTables verrou = this.base.verrouiller("casino_minecraft");
        Integer nous = TENUS.get("casino_minecraft");
        TENUS.put("casino_minecraft", 99_999);
        assertFalse(verrou.toujoursTenu());
        assertFalse(verrou.reprendre(), "l'autre serveur le tient");
        assertEquals(99_999, TENUS.get("casino_minecraft"));
        assertFalse(verrou.toujoursTenu());
        TENUS.remove("casino_minecraft");
        assertTrue(verrou.reprendre(), "rendu par l'autre : repris sur la connexion du verrou, toujours vivante");
        assertTrue(verrou.toujoursTenu());
        assertEquals(nous, TENUS.get("casino_minecraft"), "repris par la connexion du verrou, gardée");
        assertEquals(1, this.jetees.size(), "seule la connexion neuve de l'essai refusé est sortie du pool");
        verrou.close();
    }

    /**
     * La connexion du verrou tombe (MariaDB redémarrée) : MariaDB a rendu le verrou. Le contrôle le voit perdu, la reprise
     * le pose sur une connexion neuve et jette l'ancienne, et le contrôle suivant le voit tenu par la neuve.
     */
    @Test void uneConnexionTombeeEstRemplaceeEtLeVerrouRepris() throws Exception {
        VerrouTables verrou = this.base.verrouiller("casino_minecraft");
        Integer avant = TENUS.get("casino_minecraft");
        this.source.connexionsMortes = true;
        TENUS.remove("casino_minecraft");
        assertFalse(verrou.toujoursTenu());
        assertTrue(verrou.reprendre());
        assertEquals(1, this.jetees.size(), "l'ancienne connexion est sortie du pool");
        assertTrue(TENUS.containsKey("casino_minecraft"));
        assertNotEquals(avant, TENUS.get("casino_minecraft"), "tenu par la connexion neuve");
        assertTrue(verrou.toujoursTenu());
        verrou.close();
        assertNull(TENUS.get("casino_minecraft"), "rendu à l'arrêt par la connexion neuve");
    }

    @Test void uneBaseInjoignableNeReprendRienEtNeLevePas() throws Exception {
        VerrouTables verrou = this.base.verrouiller("casino_minecraft");
        this.source.connexionsMortes = true;
        this.source.baseInjoignable = true;
        TENUS.remove("casino_minecraft");
        assertFalse(verrou.toujoursTenu());
        assertFalse(verrou.reprendre());
        assertFalse(TENUS.containsKey("casino_minecraft"));
        this.source.baseInjoignable = false;
        assertTrue(verrou.reprendre(), "la base revient : repris");
        verrou.close();
    }

    // --- l'arrêt quand MariaDB ne répond plus (le temps de l'arrêt est compté) --------------------------------------

    /**
     * MariaDB ne répond plus au moment de rendre le verrou (disque plein, verrou de métadonnées) : la requête ne revient pas.
     * L'arrêt n'attend que son délai, puis coupe la connexion ; MariaDB rend le verrou à la fin de la session.
     */
    @Test void unMariaDbQuiNeRepondPlusNeRetientPasLArret() throws Exception {
        VerrouTables verrou = this.base.verrouiller("casino_minecraft");
        this.source.bloquer("RELEASE_LOCK");
        long debut = System.nanoTime();
        boolean rendu = verrou.fermer(Duration.ofMillis(300));
        long ms = Duration.ofNanos(System.nanoTime() - debut).toMillis();
        assertFalse(rendu, "le verrou n'a pas pu être rendu dans le délai");
        assertTrue(ms < 3_000, "l'arrêt n'attend pas la base : " + ms + " ms");
        assertTrue(this.source.attendreLAppel("abort"), "la connexion est coupée : " + this.source.appels);
        assertFalse(verrou.toujoursTenu());
        assertFalse(verrou.reprendre());
    }

    /**
     * mysqld figé : il accepte les connexions mais ne répond plus. Le pilote coupe alors en ouvrant une connexion neuve pour
     * tuer l'ancienne, ce qui peut durer son délai de connexion (30 s). La coupure se fait sur un fil à part : l'arrêt
     * n'attend que le délai du rendu, et reste dans son budget.
     */
    @Test void uneCoupureQuiTraineNeRetientPasLArret() throws Exception {
        VerrouTables verrou = this.base.verrouiller("casino_minecraft");
        this.source.bloquer("RELEASE_LOCK");
        this.source.ralentirLaCoupure();
        try {
            long debut = System.nanoTime();
            boolean rendu = verrou.fermer(Duration.ofMillis(300));
            long ms = Duration.ofNanos(System.nanoTime() - debut).toMillis();
            assertFalse(rendu);
            assertTrue(ms < 2_000, "l'arrêt n'attend pas la coupure : " + ms + " ms");
            assertTrue(this.source.attendreLAppel("abort"), "la coupure est quand même lancée : " + this.source.appels);
        } finally {
            this.source.debloquerLaCoupure();
            this.source.debloquer();
        }
    }

    /** Une base qui répond rend le verrou tout de suite, sans coupure : le chemin ordinaire ne change pas. */
    @Test void uneBaseQuiRepondRendLeVerrouSansCoupure() throws Exception {
        VerrouTables verrou = this.base.verrouiller("casino_minecraft");
        assertTrue(verrou.fermer(Duration.ofSeconds(5)));
        assertNull(TENUS.get("casino_minecraft"));
        assertFalse(this.source.appels.contains("abort"));
        assertEquals(1, this.jetees.size());
    }

    /**
     * Un contrôle du verrou est en route et attend la base : l'arrêt ne fait pas la queue derrière lui. La connexion coupée
     * le libère aussi.
     */
    @Test void unControleBloqueNeRetientPasLArret() throws Exception {
        VerrouTables verrou = this.base.verrouiller("casino_minecraft");
        this.source.bloquer("isValid");
        boolean[] tenu = {true};
        Thread controle = new Thread(() -> tenu[0] = verrou.toujoursTenu(), "controle-test");
        controle.start();
        assertTrue(this.source.attendreUnAppelBloque(), "le contrôle attend la base");
        long debut = System.nanoTime();
        verrou.fermer(Duration.ofMillis(500));
        long ms = Duration.ofNanos(System.nanoTime() - debut).toMillis();
        assertTrue(ms < 3_000, "l'arrêt n'attend pas le contrôle : " + ms + " ms");
        controle.join(5_000);
        assertFalse(controle.isAlive(), "la coupure de la connexion libère le contrôle");
        assertFalse(tenu[0], "un contrôle coupé compte le verrou pour perdu");
        assertNull(TENUS.get("casino_minecraft"));
    }

    /**
     * Une reprise du verrou est en route quand l'arrêt passe : la connexion neuve qu'elle prend ensuite ne reste pas tenue
     * (le verrou serait perdu pour le démarrage suivant d'un rechargement à chaud).
     */
    @Test void uneRepriseEnRouteALArretNeLaisseAucuneConnexionTenue() throws Exception {
        VerrouTables verrou = this.base.verrouiller("casino_minecraft");
        this.source.connexionsMortes = true;
        TENUS.remove("casino_minecraft");
        this.source.bloquer("GET_LOCK");
        boolean[] repris = {true};
        Thread reprise = new Thread(() -> repris[0] = verrou.reprendre(), "reprise-test");
        reprise.start();
        assertTrue(this.source.attendreUnAppelBloque(), "la reprise attend la base sur sa connexion neuve");
        assertTrue(verrou.fermer(Duration.ofSeconds(5)), "l'arrêt passe sans attendre la reprise");
        this.source.debloquer();
        reprise.join(5_000);
        assertFalse(reprise.isAlive());
        assertFalse(repris[0], "la reprise ne rend pas vrai un verrou qu'on vient de rendre");
        assertEquals(2, this.jetees.size(), "l'ancienne connexion et la neuve sont toutes deux jetées : aucune ne reste ouverte");
    }

    @Test void apresLArretRienNeSeControleNiNeSeReprend() throws Exception {
        VerrouTables verrou = this.base.verrouiller("casino_minecraft");
        verrou.close();
        assertFalse(verrou.toujoursTenu());
        assertFalse(verrou.reprendre());
        assertNull(TENUS.get("casino_minecraft"), "pas repris après l'arrêt");
    }
}
