package org.Cry_Legende.sHCasino.donnees;

import org.Cry_Legende.sHCasino.Settings;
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
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Joue le vrai SQL du plugin (même texte que sur MariaDB) contre H2 en mode MariaDB : les colonnes, l'ordre des
 * paramètres, les écritures rejouables, la transaction d'un lot, les lectures et les statistiques.
 */
class BaseDeDonneesTest {

    static final AtomicInteger NUMERO = new AtomicInteger();
    static final UUID ILE = new UUID(1, 1);
    static final UUID AUTRE_ILE = new UUID(1, 2);
    static final UUID JOUEUR = new UUID(2, 1);
    static final UUID JOUEUSE = new UUID(2, 2);

    BaseDeDonnees base;

    @BeforeEach void ouvrir() throws SQLException {
        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:casino" + NUMERO.incrementAndGet() + ";MODE=MariaDB;DB_CLOSE_DELAY=-1");
        source.setUser("sa");
        this.base = BaseDeDonnees.surSource(source, "casino_");
        this.base.executer(schemaPourH2());
    }

    /**
     * Le schéma du plugin tel quel, sauf le nom d'un index : H2 veut des noms d'index uniques dans toute la base, MariaDB
     * seulement dans chaque table, et les tables {@code parties} et {@code mouvements} ont chacune un {@code par_ile}.
     */
    static List<String> schemaPourH2() {
        return new Sql("casino_").schema().stream()
                .map(r -> r.startsWith("CREATE TABLE IF NOT EXISTS casino_mouvements")
                        ? r.replace("KEY par_ile", "KEY mouvements_par_ile") : r)
                .toList();
    }

    @AfterEach void fermer() throws SQLException {
        try (Connection c = this.base.connexion(); Statement s = c.createStatement()) {
            s.execute("DROP ALL OBJECTS");
        }
        this.base.close();
    }

    static Operation.MachineEcrite machine(long id, int x, UUID ile) {
        return new Operation.MachineEcrite(id, "opale", "ile_monde", x, 64, -12, "casino_machine_classique", ile, true,
                500_000, "classique", "La Rouge", 12_500_000, JOUEUR, 1_700_000_000_000L, 1_699_000_000_000L);
    }

    static Operation.PartieJouee partie(long id, long machine, UUID ile, UUID joueur, long mise, long gain, long date) {
        return new Operation.PartieJouee(id, machine, ile, joueur, "machine", mise, mise / 50, gain, "trois:etoile", date);
    }

    long compter(String table) throws SQLException {
        try (Connection c = this.base.connexion(); Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT COUNT(*) FROM " + this.base.table(table))) {
            r.next();
            return r.getLong(1);
        }
    }

    // --- schéma ---------------------------------------------------------------------------------------------------

    @Test void chaqueTableSeTermineParLesOptionsDuServeur() {
        List<String> schema = new Sql("casino_").schema();
        assertEquals(7, schema.size());
        for (String requete : schema) {
            assertTrue(requete.endsWith(" ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci"), requete);
            assertTrue(requete.startsWith("CREATE TABLE IF NOT EXISTS casino_"), requete);
        }
        assertEquals(List.of("machines", "caisses", "parties", "gains_dus", "mouvements", "achats", "accueil"),
                schema.stream().map(r -> r.substring("CREATE TABLE IF NOT EXISTS casino_".length()).split(" ")[0]).toList());
    }

    @Test void lePrefixeSAjouteATouteLesTables() throws SQLException {
        assertEquals("casino_parties", this.base.table("parties"));
        for (String table : List.of("machines", "caisses", "parties", "gains_dus", "mouvements", "achats", "accueil")) {
            assertEquals(0, compter(table));
        }
    }

    @Test void creerLesTablesDeuxFoisNeCasseRien() throws SQLException {
        this.base.executer(schemaPourH2());
        this.base.executer(schemaPourH2());
        assertEquals(0, compter("machines"));
    }

    @Test void lAdresseDeLaBaseFixeLeTempsMaxDUneRequete() {
        Settings.BaseConfig config = new Settings.BaseConfig("127.0.0.1", 3306, "casino", "u", "p", "casino_");
        assertEquals("jdbc:mariadb://127.0.0.1:3306/casino?useUnicode=true&characterEncoding=utf8&socketTimeout=30000",
                BaseDeDonnees.url(config));
    }

    // --- écritures ------------------------------------------------------------------------------------------------

    @Test void uneMachineSEcritEtSeRelitAvecSesValeursAbsentes() throws SQLException {
        Operation.MachineEcrite complete = machine(1, 10, ILE);
        Operation.MachineEcrite vide = new Operation.MachineEcrite(2, "opale", "ile_monde", 11, 64, -12, "casino_roulette_seule",
                null, false, 100_000, "europeenne", null, 0, null, null, 1_699_000_000_000L);
        Operation.MachineEcrite ailleurs = new Operation.MachineEcrite(3, "lobby", "spawn", 0, 0, 0, "m", ILE, true, 1, "p",
                null, 0, null, null, 1);
        this.base.cible().ecrire(List.of(complete, vide, ailleurs));
        List<Operation.MachineEcrite> lues = new Lectures(this.base).machines("opale");
        assertEquals(List.of(complete, vide), lues);
        assertNull(lues.get(1).ile());
        assertNull(lues.get(1).nom());
        assertNull(lues.get(1).recordJoueur());
        assertNull(lues.get(1).recordDate());
    }

    @Test void lesMisesDUneTableSEcriventEtSeRelisent() throws SQLException {
        Operation.MachineEcrite avec = new Operation.MachineEcrite(5, "opale", "ile_monde", 20, 64, 0, "casino_pile_ou_face", ILE, true,
                500_000, "5", null, 0, null, null, 1_699_000_000_000L, "100000,500000");
        Operation.MachineEcrite sans = new Operation.MachineEcrite(6, "opale", "ile_monde", 21, 64, 0, "casino_pile_ou_face", ILE, true,
                500_000, "5", null, 0, null, null, 1_699_000_000_000L, null);
        this.base.cible().ecrire(List.of(avec, sans));
        assertEquals(List.of(avec, sans), new Lectures(this.base).machines("opale"));
        assertEquals("100000,500000", new Lectures(this.base).machines("opale").get(0).mises());
        assertNull(new Lectures(this.base).machines("opale").get(1).mises());
        this.base.cible().ecrire(List.of(new Operation.MachineEcrite(5, "opale", "ile_monde", 20, 64, 0, "casino_pile_ou_face", ILE,
                true, 500_000, "5", null, 0, null, null, 1_699_000_000_000L, null)));
        assertNull(new Lectures(this.base).machines("opale").get(0).mises(), "toutes les mises : la colonne revient à null");
    }

    /** Une base créée avant les mises reçoit la colonne au démarrage, sans rien perdre, et un deuxième démarrage ne change rien. */
    @Test void uneTableCreeeAvantLesMisesLesRecoit() throws SQLException {
        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:ancienne" + NUMERO.incrementAndGet() + ";MODE=MariaDB;DB_CLOSE_DELAY=-1");
        source.setUser("sa");
        BaseDeDonnees ancienne = BaseDeDonnees.surSource(source, "casino_");
        Sql sql = new Sql("casino_");
        List<String> vieux = schemaPourH2().stream()
                .map(r -> r.startsWith("CREATE TABLE IF NOT EXISTS casino_machines")
                        ? r.replace("mises VARCHAR(255) NULL, ", "")
                        : r.startsWith("CREATE TABLE IF NOT EXISTS casino_mouvements") ? r.replace("chef CHAR(36) NULL, ", "") : r).toList();
        assertFalse(vieux.get(0).contains("mises"));
        assertFalse(String.join(" ", vieux).contains("chef"), "la base d'avant n'a pas la colonne du chef");
        ancienne.executer(vieux);
        ancienne.executer(List.of("INSERT INTO casino_machines (id, serveur, monde, x, y, z, modele, ile, ouverte, mise, profil, nom, "
                + "record_gain, record_joueur, record_date, pose) VALUES (1, 'opale', 'ile_monde', 10, 64, -12, "
                + "'casino_machine_classique', '" + ILE + "', TRUE, 500000, 'classique', 'La Rouge', 12500000, '" + JOUEUR
                + "', 1700000000000, 1699000000000)"));
        assertEquals(3, sql.miseAJour().size(), "mises, options et chef");
        ancienne.executer(sql.miseAJour());
        ancienne.executer(sql.miseAJour());
        Operation.MachineEcrite avec = new Operation.MachineEcrite(2, "opale", "ile_monde", 11, 64, 0, "casino_pile_ou_face", ILE,
                true, 500_000, "5", null, 0, null, null, 1L, "100000,2500000");
        ancienne.cible().ecrire(List.of(avec));
        ancienne.cible().ecrire(List.of(new Operation.MouvementCaisse(1, ILE, JOUEUSE, 5, 5, "depot", 1, JOUEUR)));
        assertEquals(Map.of(ILE, JOUEUR), new Lectures(ancienne).derniersChefsDeCaisse(), "la colonne du chef est ajoutée aux mouvements");
        List<Operation.MachineEcrite> lues = new Lectures(ancienne).machines("opale");
        assertEquals(List.of(machine(1, 10, ILE), avec), lues);
        ancienne.close();
    }

    @Test void uneMachineEcriteDeNouveauEstMiseAJour() throws SQLException {
        Operation.MachineEcrite avant = machine(1, 10, ILE);
        Operation.MachineEcrite apres = new Operation.MachineEcrite(1, "opale", "ile_monde", 10, 64, -12,
                "casino_machine_classique", ILE, false, 2_500_000, "prudente", "Renommée", 99, JOUEUSE, 5L, 1_699_000_000_000L);
        this.base.cible().ecrire(List.of(avant));
        this.base.cible().ecrire(List.of(apres));
        assertEquals(List.of(apres), new Lectures(this.base).machines("opale"));
    }

    @Test void uneNouvelleMachineAuMemeBlocRemplaceLAncienne() throws SQLException {
        this.base.cible().ecrire(List.of(machine(1, 10, ILE)));
        this.base.cible().ecrire(List.of(machine(2, 10, ILE)));
        assertEquals(List.of(machine(2, 10, ILE)), new Lectures(this.base).machines("opale"),
                "une seule ligne, avec le nouveau numéro");
    }

    @Test void uneMachineSupprimeeDisparait() throws SQLException {
        this.base.cible().ecrire(List.of(machine(1, 10, ILE), machine(2, 11, ILE), new Operation.MachineSupprimee(1)));
        assertEquals(List.of(machine(2, 11, ILE)), new Lectures(this.base).machines("opale"));
    }

    @Test void leSoldeDeLaCaisseSEcraseEtLaDerniereEcritureGagne() throws SQLException {
        this.base.cible().ecrire(List.of(new Operation.SoldeCaisse(ILE, 1_000, 1), new Operation.SoldeCaisse(AUTRE_ILE, 7, 1),
                new Operation.SoldeCaisse(ILE, 300, 2)));
        this.base.cible().ecrire(List.of(new Operation.SoldeCaisse(ILE, 450, 3)));
        assertEquals(Map.of(ILE, 450L, AUTRE_ILE, 7L), new Lectures(this.base).caisses());
    }

    @Test void uneIleSupprimeeEmporteSaCaisseEtSesMachinesMaisGardeLHistorique() throws SQLException {
        this.base.cible().ecrire(List.of(
                new Operation.SoldeCaisse(ILE, 1_000, 1), new Operation.SoldeCaisse(AUTRE_ILE, 7, 1),
                machine(1, 10, ILE), machine(2, 11, AUTRE_ILE),
                partie(100, 1, ILE, JOUEUR, 100_000, 0, 5), new Operation.MouvementCaisse(200, ILE, null, 500, 1_500, "depot", 6),
                new Operation.IleSupprimee(ILE)));
        assertEquals(Map.of(AUTRE_ILE, 7L), new Lectures(this.base).caisses());
        assertEquals(List.of(machine(2, 11, AUTRE_ILE)), new Lectures(this.base).machines("opale"));
        assertEquals(1, compter("parties"));
        assertEquals(1, compter("mouvements"));
    }

    @Test void unePartieEtUnMouvementSEcriventChampParChamp() throws SQLException {
        this.base.cible().ecrire(List.of(
                new Operation.PartieJouee(11, 7, ILE, JOUEUR, "roulette", 300_000, 6_000, 1_200_000, "numero:17", 1_700_000_000_123L),
                new Operation.MouvementCaisse(12, ILE, JOUEUSE, -250_000, 4_750_000, "retrait", 1_700_000_000_456L)));
        try (Connection c = this.base.connexion(); Statement s = c.createStatement()) {
            try (ResultSet r = s.executeQuery("SELECT id, machine, ile, joueur, jeu, mise, taxe, gain, resultat, date FROM casino_parties")) {
                assertTrue(r.next());
                assertEquals(11, r.getLong(1));
                assertEquals(7, r.getLong(2));
                assertEquals(ILE.toString(), r.getString(3));
                assertEquals(JOUEUR.toString(), r.getString(4));
                assertEquals("roulette", r.getString(5));
                assertEquals(300_000, r.getLong(6));
                assertEquals(6_000, r.getLong(7));
                assertEquals(1_200_000, r.getLong(8));
                assertEquals("numero:17", r.getString(9));
                assertEquals(1_700_000_000_123L, r.getLong(10));
            }
            try (ResultSet r = s.executeQuery("SELECT id, ile, joueur, montant, solde_apres, raison, date FROM casino_mouvements")) {
                assertTrue(r.next());
                assertEquals(12, r.getLong(1));
                assertEquals(ILE.toString(), r.getString(2));
                assertEquals(JOUEUSE.toString(), r.getString(3));
                assertEquals(-250_000, r.getLong(4));
                assertEquals(4_750_000, r.getLong(5));
                assertEquals("retrait", r.getString(6));
                assertEquals(1_700_000_000_456L, r.getLong(7));
            }
        }
    }

    @Test void unMouvementSansJoueurSEcritAvecUnNul() throws SQLException {
        this.base.cible().ecrire(List.of(new Operation.MouvementCaisse(1, ILE, null, 10, 10, "depot", 1)));
        try (Connection c = this.base.connexion(); Statement s = c.createStatement();
             ResultSet r = s.executeQuery("SELECT joueur FROM casino_mouvements")) {
            assertTrue(r.next());
            assertNull(r.getString(1));
        }
    }

    @Test void unGainDuSeCreeSeRelitAvecSaPartieEtSaDateEtSeSolde() throws SQLException {
        this.base.cible().ecrire(List.of(
                new Operation.GainDuCree(5, JOUEUR, 750_000, "partie", 42L, 1_700_000_000_000L),
                new Operation.GainDuCree(6, JOUEUR, 200_000, "remboursement", null, 1_700_000_000_500L),
                new Operation.GainDuCree(4, JOUEUSE, 10, "partie", 1L, 1)));
        assertEquals(List.of(
                new Lectures.GainDuLu(4, JOUEUSE, 10, "partie", 1L, 1),
                new Lectures.GainDuLu(5, JOUEUR, 750_000, "partie", 42L, 1_700_000_000_000L),
                new Lectures.GainDuLu(6, JOUEUR, 200_000, "remboursement", null, 1_700_000_000_500L)),
                new Lectures(this.base).gainsDus());
        this.base.cible().ecrire(List.of(new Operation.GainDuSolde(5)));
        assertEquals(List.of(4L, 6L), new Lectures(this.base).gainsDus().stream().map(Lectures.GainDuLu::id).toList());
    }

    @Test void unGainDuSupprimeEtRecreeAvecLeMemeNumeroGardeSesChamps() throws SQLException {
        Operation.GainDuCree gain = new Operation.GainDuCree(5, JOUEUR, 750_000, "partie", 42L, 1_700_000_000_000L);
        this.base.cible().ecrire(List.of(gain, new Operation.GainDuSolde(5), gain));
        assertEquals(List.of(new Lectures.GainDuLu(5, JOUEUR, 750_000, "partie", 42L, 1_700_000_000_000L)),
                new Lectures(this.base).gainsDus());
    }

    @Test void rejouerUnLotApresUneReponsePerdueNeChangeRien() throws SQLException {
        List<Operation> lot = List.of(
                machine(1, 10, ILE), new Operation.SoldeCaisse(ILE, 1_000, 1),
                partie(100, 1, ILE, JOUEUR, 100_000, 0, 5), new Operation.MouvementCaisse(200, ILE, JOUEUR, 500, 1_500, "mise", 6),
                new Operation.GainDuCree(5, JOUEUR, 750_000, "partie", 42L, 7), new Operation.GainDuSolde(99),
                new Operation.MachineSupprimee(98), new Operation.IleSupprimee(AUTRE_ILE));
        this.base.cible().ecrire(lot);
        this.base.cible().ecrire(lot);
        assertEquals(1, compter("machines"));
        assertEquals(1, compter("caisses"));
        assertEquals(1, compter("parties"));
        assertEquals(1, compter("mouvements"));
        assertEquals(1, compter("gains_dus"));
    }

    @Test void unLotEnEchecEstAnnuleEnEntier() throws SQLException {
        try (Connection c = this.base.connexion(); Statement s = c.createStatement()) {
            s.execute("DROP TABLE casino_gains_dus");
        }
        assertThrows(SQLException.class, () -> this.base.cible().ecrire(List.of(
                new Operation.SoldeCaisse(ILE, 1_000, 1),
                new Operation.GainDuCree(5, JOUEUR, 750_000, "partie", 42L, 7))));
        assertEquals(0, compter("caisses"), "la caisse écrite avant l'échec est annulée avec le lot");
        // et la connexion est rendue en état de servir
        this.base.cible().ecrire(List.of(new Operation.SoldeCaisse(ILE, 5, 1)));
        assertEquals(1, compter("caisses"));
    }

    /**
     * #23 : la transaction échoue, puis même son annulation. Repasser la connexion en auto-commit validerait la caisse
     * déjà écrite (la moitié du lot) ; elle est jetée hors du pool à la place, et la base n'a rien du lot.
     */
    @Test void uneAnnulationQuiEchoueNeValideJamaisLaMoitieDuLot() throws SQLException {
        SourceEspionne source = new SourceEspionne(sourceH2());
        List<Connection> jetees = new CopyOnWriteArrayList<>();
        BaseDeDonnees espionnee = BaseDeDonnees.surSource(source, "casino_", jetees::add);
        try (Connection c = this.base.connexion(); Statement s = c.createStatement()) {
            s.execute("DROP TABLE casino_gains_dus");
        }
        source.annulationImpossible = true;
        SQLException refus = assertThrows(SQLException.class, () -> espionnee.cible().ecrire(List.of(
                new Operation.SoldeCaisse(ILE, 1_000, 1),
                new Operation.GainDuCree(5, JOUEUR, 750_000, "partie", 42L, 7))));
        assertTrue(java.util.Arrays.stream(refus.getSuppressed()).anyMatch(t -> t.getMessage().contains("annulation impossible")),
                "l'échec de l'annulation reste attaché à l'erreur");
        assertEquals(List.of("setAutoCommit(false)", "rollback refusé", "close"), source.appels,
                "jamais de setAutoCommit(true) après une annulation ratée");
        assertEquals(1, jetees.size(), "la connexion est sortie du pool");
        assertEquals(0, compter("caisses"), "la caisse écrite avant l'échec n'est pas validée");
    }

    /**
     * N2 : l'annulation lève une Error (pilote cassé). La connexion est quand même jetée hors du pool et fermée, jamais
     * perdue pour lui, et l'erreur de départ remonte avec celle de l'annulation attachée.
     */
    @Test void uneErrorPendantLAnnulationJetteEtFermeQuandMemeLaConnexion() throws SQLException {
        SourceEspionne source = new SourceEspionne(sourceH2());
        List<Connection> jetees = new CopyOnWriteArrayList<>();
        BaseDeDonnees espionnee = BaseDeDonnees.surSource(source, "casino_", jetees::add);
        try (Connection c = this.base.connexion(); Statement s = c.createStatement()) {
            s.execute("DROP TABLE casino_gains_dus");
        }
        source.erreurAnnulation = new NoClassDefFoundError("org/mariadb/jdbc/Annulation");
        SQLException refus = assertThrows(SQLException.class, () -> espionnee.cible().ecrire(List.of(
                new Operation.SoldeCaisse(ILE, 1_000, 1),
                new Operation.GainDuCree(5, JOUEUR, 750_000, "partie", 42L, 7))));
        assertTrue(java.util.Arrays.stream(refus.getSuppressed()).anyMatch(t -> t instanceof NoClassDefFoundError),
                "l'Error de l'annulation reste attachée à l'erreur");
        assertEquals(List.of("setAutoCommit(false)", "rollback en erreur", "close"), source.appels);
        assertEquals(1, jetees.size(), "la connexion est sortie du pool");
        assertEquals(0, compter("caisses"), "la caisse écrite avant l'échec n'est pas validée");
    }

    @Test void uneTransactionReussieRendSaConnexionAuPoolSansLaJeter() throws SQLException {
        SourceEspionne source = new SourceEspionne(sourceH2());
        List<Connection> jetees = new CopyOnWriteArrayList<>();
        BaseDeDonnees espionnee = BaseDeDonnees.surSource(source, "casino_", jetees::add);
        espionnee.cible().ecrire(List.of(new Operation.SoldeCaisse(ILE, 1_000, 1)));
        assertEquals(List.of("setAutoCommit(false)", "commit", "close"), source.appels, "le pool remet l'auto-commit lui-même");
        assertTrue(jetees.isEmpty());
        assertEquals(1, compter("caisses"));
    }

    @Test void uneTransactionAnnuleeProprementRendSaConnexionAuPool() throws SQLException {
        SourceEspionne source = new SourceEspionne(sourceH2());
        List<Connection> jetees = new CopyOnWriteArrayList<>();
        BaseDeDonnees espionnee = BaseDeDonnees.surSource(source, "casino_", jetees::add);
        try (Connection c = this.base.connexion(); Statement s = c.createStatement()) {
            s.execute("DROP TABLE casino_gains_dus");
        }
        assertThrows(SQLException.class, () -> espionnee.cible().ecrire(List.of(
                new Operation.SoldeCaisse(ILE, 1_000, 1), new Operation.GainDuCree(5, JOUEUR, 1, "partie", null, 7))));
        assertEquals(List.of("setAutoCommit(false)", "rollback", "close"), source.appels);
        assertTrue(jetees.isEmpty(), "une connexion bien annulée reste bonne");
        assertEquals(0, compter("caisses"));
    }

    /** La même base H2 que {@link #base}, pour une autre façon d'y accéder. */
    JdbcDataSource sourceH2() {
        JdbcDataSource source = new JdbcDataSource();
        source.setURL("jdbc:h2:mem:casino" + NUMERO.get() + ";MODE=MariaDB;DB_CLOSE_DELAY=-1");
        source.setUser("sa");
        return source;
    }

    @Test void lePlusGrandNumeroCouvreLesTablesNumerotees() throws SQLException {
        Lectures lectures = new Lectures(this.base);
        assertEquals(0, lectures.plusGrandNumero(), "tout est vide");
        this.base.cible().ecrire(List.of(machine(40, 10, ILE), partie(30, 40, ILE, JOUEUR, 1, 0, 1)));
        assertEquals(40, lectures.plusGrandNumero());
        this.base.cible().ecrire(List.of(new Operation.GainDuCree(70, JOUEUR, 1, "partie", null, 1)));
        assertEquals(70, lectures.plusGrandNumero());
        this.base.cible().ecrire(List.of(new Operation.MouvementCaisse(9_000_000_000_000L, ILE, null, 1, 1, "depot", 1)));
        assertEquals(9_000_000_000_000L, lectures.plusGrandNumero());
        this.base.cible().ecrire(List.of(new Operation.GainDuSolde(70)));
        assertEquals(9_000_000_000_000L, lectures.plusGrandNumero(), "le plus grand de toutes les tables");
    }

    // --- boutique et accueil ---------------------------------------------------------------------------------------

    static Operation.AchatBoutique achat(long id, UUID joueur, UUID ile, long date) {
        return new Operation.AchatBoutique(id, joueur, ile, "casino_machine_classique", 1_000_000_000L, 500, 3, date);
    }

    @Test void unAchatSEcritEtSeRelitAvecSesTroisPrix() throws SQLException {
        this.base.cible().ecrire(List.of(achat(1, JOUEUR, ILE, 1_700_000_000_000L)));
        assertEquals(List.of(achat(1, JOUEUR, ILE, 1_700_000_000_000L)), new Lectures(this.base).achats(0));
    }

    @Test void lesAchatsSeRelisentDepuisUneDateDuPlusAncienAuPlusRecentEtUnAchatRejoueResteUnSeul() throws SQLException {
        this.base.cible().ecrire(List.of(achat(3, JOUEUSE, AUTRE_ILE, 3_000), achat(1, JOUEUR, ILE, 1_000), achat(2, JOUEUR, ILE, 2_000)));
        this.base.cible().ecrire(List.of(achat(2, JOUEUR, ILE, 2_000)));
        Lectures lectures = new Lectures(this.base);
        assertEquals(List.of(1L, 2L, 3L), lectures.achats(0).stream().map(Operation.AchatBoutique::id).toList());
        assertEquals(List.of(2L, 3L), lectures.achats(2_000).stream().map(Operation.AchatBoutique::id).toList(), "la date de départ est comprise");
        assertEquals(List.of(), lectures.achats(3_001));
        assertEquals(3, compter("achats"));
    }

    @Test void lesAchatsCompteLesNumerosDejaDonnes() throws SQLException {
        this.base.cible().ecrire(List.of(achat(5_000_000_000_000L, JOUEUR, ILE, 1)));
        assertEquals(5_000_000_000_000L, new Lectures(this.base).plusGrandNumero());
    }

    @Test void unNomDeDecorationTropLongEstCoupeAvantLEcritureSansFaireRefuserLaLigne() throws SQLException {
        String long_ = "casino_" + "x".repeat(100);
        this.base.cible().ecrire(List.of(new Operation.AchatBoutique(1, JOUEUR, ILE, long_, 0, 0, 0, 5)));
        assertEquals(Sql.LARGEUR_MODELE, new Lectures(this.base).achats(0).get(0).modele().length());
    }

    @Test void lExplicationLueSeNoteUneFoisParJoueurEtSeRelit() throws SQLException {
        this.base.cible().ecrire(List.of(new Operation.AccueilVu(JOUEUR, 10), new Operation.AccueilVu(JOUEUSE, 20)));
        this.base.cible().ecrire(List.of(new Operation.AccueilVu(JOUEUR, 30)));
        assertEquals(java.util.Set.of(JOUEUR, JOUEUSE), new Lectures(this.base).accueilVus());
        assertEquals(2, compter("accueil"));
    }

    /**
     * I1 avec le vrai SQL : une partie (historique, caisse, gain dû) donnée en un groupe n'arrive en base qu'entière. Tant
     * qu'une de ses lignes est refusée, aucune n'y est ; l'écriture est signalée en échec.
     */
    @Test void unePartieDonneeEnGroupeArriveEntiereOuPasDuTout() throws Exception {
        try (Connection c = this.base.connexion(); Statement s = c.createStatement()) {
            s.execute("DROP TABLE casino_gains_dus");
        }
        AtomicInteger apres = new AtomicInteger();
        Ecrivain ecrivain = new Ecrivain(this.base.cible(), r -> { throw new IllegalStateException("arrêt"); }, m -> { },
                EcrivainTest.VITE);
        ecrivain.demarrer();
        ecrivain.ajouter(List.of(partie(100, 1, ILE, JOUEUR, 100_000, 750_000, 5), new Operation.SoldeCaisse(ILE, 350_000, 5),
                new Operation.GainDuCree(101, JOUEUR, 750_000, "partie", 100L, 5)), apres::incrementAndGet);
        EcrivainTest.attendre(ecrivain::enEchec, "le gain dû est refusé, le groupe avec lui");
        assertEquals(0, compter("parties"), "ni la partie");
        assertEquals(0, compter("caisses"), "ni la caisse");
        this.base.executer(schemaPourH2().stream().filter(r -> r.contains("casino_gains_dus")).toList());
        ecrivain.vider(Duration.ofSeconds(10));
        assertEquals(1, compter("parties"));
        assertEquals(1, compter("caisses"));
        assertEquals(1, compter("gains_dus"));
        assertEquals(1, apres.get());
    }

    @Test void lesTextesTropLongsSontCoupesAvantLEcriture() throws SQLException {
        String long200 = "x".repeat(200);
        this.base.cible().ecrire(List.of(
                new Operation.PartieJouee(1, 1, ILE, JOUEUR, long200, 1, 0, 0, long200, 1),
                new Operation.GainDuCree(2, JOUEUR, 1, long200, null, 1),
                new Operation.MouvementCaisse(3, ILE, null, 1, 1, long200, 1),
                new Operation.MachineEcrite(4, long200, long200, 0, 0, 0, long200, null, false, 1, long200, long200, 0, null, null, 1)));
        try (Connection c = this.base.connexion(); Statement s = c.createStatement()) {
            try (ResultSet r = s.executeQuery("SELECT jeu, resultat FROM casino_parties")) {
                assertTrue(r.next());
                assertEquals(16, r.getString(1).length());
                assertEquals(64, r.getString(2).length());
            }
            try (ResultSet r = s.executeQuery("SELECT nom, profil, modele, monde, serveur FROM casino_machines")) {
                assertTrue(r.next());
                assertEquals(48, r.getString(1).length());
                assertEquals(32, r.getString(2).length());
                assertEquals(64, r.getString(3).length());
                assertEquals(64, r.getString(4).length());
                assertEquals(32, r.getString(5).length());
            }
        }
        assertEquals("x".repeat(15), BaseDeDonnees.couper("x".repeat(15) + "🎰", 16),
                "une paire de substituts n'est jamais coupée en deux");
    }

    @Test void uneOperationSansChampObligatoireEstRefuseeTouteDeSuite() {
        assertThrows(NullPointerException.class, () -> new Operation.GainDuCree(1, null, 1, "partie", null, 1));
        assertThrows(NullPointerException.class, () -> new Operation.PartieJouee(1, 1, ILE, JOUEUR, null, 1, 0, 0, "x", 1));
        assertThrows(NullPointerException.class, () -> new Operation.SoldeCaisse(null, 1, 1));
        assertThrows(NullPointerException.class, () -> new Operation.IleSupprimee(null));
    }

    // --- lectures -------------------------------------------------------------------------------------------------

    @Test void lesMachinesSeLisentParServeur() throws SQLException {
        this.base.cible().ecrire(List.of(machine(1, 10, ILE),
                new Operation.MachineEcrite(2, "lobby", "w", 0, 0, 0, "m", null, false, 1, "p", null, 0, null, null, 1)));
        assertEquals(1, new Lectures(this.base).machines("opale").size());
        assertEquals(1, new Lectures(this.base).machines("lobby").size());
        assertEquals(0, new Lectures(this.base).machines("inconnu").size());
    }

    @Test void lesLecturesRendentDesValeursQuiNeBougentPas() throws SQLException {
        this.base.cible().ecrire(List.of(machine(1, 10, ILE), new Operation.SoldeCaisse(ILE, 5, 1),
                new Operation.GainDuCree(5, JOUEUR, 1, "partie", null, 1)));
        Lectures lectures = new Lectures(this.base);
        assertThrows(UnsupportedOperationException.class, () -> lectures.machines("opale").clear());
        assertThrows(UnsupportedOperationException.class, () -> lectures.caisses().clear());
        assertThrows(UnsupportedOperationException.class, () -> lectures.gainsDus().clear());
    }

    /**
     * La caisse d'une île disparue revient au chef écrit sur son dernier mouvement qui en a un, jamais au joueur du mouvement :
     * un membre qui dépose ne devient pas celui à qui la caisse reviendra, et une ligne sans chef (écrite avant la colonne, ou
     * île sans chef) ne l'efface pas.
     */
    @Test void leDernierChefDeChaqueCaisseEstCeluiDuDernierMouvementQuiEnEcritUn() throws SQLException {
        this.base.cible().ecrire(List.of(
                new Operation.MouvementCaisse(1, ILE, JOUEUR, 500, 500, "depot", 1, JOUEUR),
                new Operation.MouvementCaisse(2, ILE, JOUEUSE, 300, 800, "depot", 2, JOUEUR),
                new Operation.MouvementCaisse(3, ILE, JOUEUSE, 100, 900, "depot", 3),
                new Operation.MouvementCaisse(4, AUTRE_ILE, JOUEUR, 9, 9, "depot", 4)));
        assertEquals(Map.of(ILE, JOUEUR), new Lectures(this.base).derniersChefsDeCaisse(),
                "le chef écrit, pas JOUEUSE qui a déposé en dernier ; AUTRE_ILE n'a aucun chef écrit : elle n'y est pas");
    }

    @Test void lesStatistiquesDUneMachineSurSeptJoursEtDepuisSaPose() throws SQLException {
        long jour = 24L * 60 * 60 * 1000;
        long maintenant = 100 * jour;
        this.base.cible().ecrire(List.of(
                partie(1, 7, ILE, JOUEUR, 100_000, 0, maintenant - 20 * jour),
                partie(2, 7, ILE, JOUEUR, 100_000, 400_000, maintenant - 3 * jour),
                partie(3, 7, ILE, JOUEUSE, 500_000, 0, maintenant - jour),
                partie(4, 8, ILE, JOUEUSE, 500_000, 0, maintenant - jour)));
        org.Cry_Legende.sHCasino.menus.StatsMachine.Bilan bilan = org.Cry_Legende.sHCasino.menus.StatsMachine.lire(
                new Lectures(this.base), 7, maintenant - 30 * jour, maintenant);
        assertEquals(2, bilan.semaine().parties());
        assertEquals(600_000, bilan.semaine().mises());
        assertEquals(3, bilan.depuisLaPose().parties());
        assertEquals(new Lectures.GrosGain(400_000, JOUEUR, maintenant - 3 * jour), bilan.depuisLaPose().plusGrosGain());
        org.Cry_Legende.sHCasino.menus.StatsMachine.Bilan recente = org.Cry_Legende.sHCasino.menus.StatsMachine.lire(
                new Lectures(this.base), 7, maintenant - 2 * jour, maintenant);
        assertEquals(1, recente.semaine().parties(), "la semaine ne remonte jamais avant la pose");
        assertEquals(1, recente.depuisLaPose().parties());
    }

    @Test void lesStatistiquesDUneIleEtDUneMachine() throws SQLException {
        this.base.cible().ecrire(List.of(
                partie(1, 7, ILE, JOUEUR, 100_000, 0, 1_000),
                partie(2, 7, ILE, JOUEUR, 100_000, 400_000, 2_000),
                partie(3, 8, ILE, JOUEUSE, 500_000, 2_500_000, 3_000),
                partie(4, 8, ILE, JOUEUSE, 500_000, 0, 4_000),
                partie(5, 9, AUTRE_ILE, JOUEUR, 100_000, 999_999_999, 5_000)));
        Lectures lectures = new Lectures(this.base);

        Lectures.Statistiques ile = lectures.statistiquesIle(ILE, 0);
        assertEquals(4, ile.parties());
        assertEquals(1_200_000, ile.mises());
        assertEquals(2 * 2_000 + 2 * 10_000, ile.taxes());
        assertEquals(2_900_000, ile.gains());
        assertEquals(2, ile.joueursDifferents());
        assertEquals(new Lectures.GrosGain(2_500_000, JOUEUSE, 3_000), ile.plusGrosGain());
        assertEquals(1_200_000 - 24_000 - 2_900_000, ile.benefice());

        Lectures.Statistiques machine = lectures.statistiquesMachine(7, 0);
        assertEquals(2, machine.parties());
        assertEquals(200_000, machine.mises());
        assertEquals(1, machine.joueursDifferents());
        assertEquals(new Lectures.GrosGain(400_000, JOUEUR, 2_000), machine.plusGrosGain());

        Lectures.Statistiques semaine = lectures.statistiquesIle(ILE, 2_500);
        assertEquals(2, semaine.parties());
        assertEquals(new Lectures.GrosGain(2_500_000, JOUEUSE, 3_000), semaine.plusGrosGain());
    }

    @Test void lesStatistiquesSansPartieSontAZero() throws SQLException {
        Lectures.Statistiques vide = new Lectures(this.base).statistiquesIle(ILE, 0);
        assertEquals(new Lectures.Statistiques(0, 0, 0, 0, 0, null), vide);
        assertEquals(0, vide.benefice());
        this.base.cible().ecrire(List.of(partie(1, 7, ILE, JOUEUR, 100_000, 0, 1_000)));
        assertNull(new Lectures(this.base).statistiquesIle(ILE, 0).plusGrosGain(), "personne n'a gagné");
        assertEquals(0, new Lectures(this.base).statistiquesMachine(99, 0).parties());
    }

    // --- avec la file d'écriture ----------------------------------------------------------------------------------

    @Test void laFileEcritDansLaBaseDansLOrdreEtRappelleApres() throws Exception {
        List<String> avertissements = new CopyOnWriteArrayList<>();
        AtomicInteger apres = new AtomicInteger();
        Ecrivain ecrivain = new Ecrivain(this.base.cible(), r -> { throw new IllegalStateException("arrêt"); },
                avertissements::add);
        ecrivain.demarrer();
        Operation.GainDuCree gain = new Operation.GainDuCree(Identifiants.prochain(), JOUEUR, 750_000, "partie", 42L, 7);
        ecrivain.ajouter(gain);
        ecrivain.ajouter(new Operation.GainDuSolde(gain.id()), () -> {
            try {
                assertEquals(0, compter("gains_dus"), "la ligne est supprimée avant le versement");
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
            apres.incrementAndGet();
        });
        ecrivain.ajouter(new Operation.SoldeCaisse(ILE, 123, 8));
        ecrivain.vider(Duration.ofSeconds(10));
        assertEquals(1, apres.get());
        assertEquals(Map.of(ILE, 123L), new Lectures(this.base).caisses());
        assertEquals(List.of(), new Lectures(this.base).gainsDus());
        assertEquals(List.of(), avertissements);
    }

    /** Un pool qui se ferme vite se ferme à temps ; un pool qui n'en finit pas (MariaDB bloquée) ne retient l'arrêt que son délai. */
    @Test void lArretNAttendPasUnPoolQuiNeSeFermePas() throws Exception {
        assertTrue(this.base.fermer(Duration.ofSeconds(5)));
        CountDownLatch jamais = new CountDownLatch(1);
        try {
            BaseDeDonnees bloquee = BaseDeDonnees.surSource(new JdbcDataSource(), "casino_", c -> { }, jamais::await);
            long debut = System.nanoTime();
            assertFalse(bloquee.fermer(Duration.ofMillis(200)));
            long ms = Duration.ofNanos(System.nanoTime() - debut).toMillis();
            assertTrue(ms < 3_000, "l'arrêt n'attend pas la fermeture : " + ms + " ms");
        } finally {
            jamais.countDown();
        }
    }
}
