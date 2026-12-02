package org.Cry_Legende.sHCasino.donnees;

import java.util.List;

/**
 * Tout le texte SQL du plugin, au même endroit : les tables, les écritures et les lectures, avec le préfixe de table de la
 * configuration. L'ordre des {@code ?} de chaque requête est celui que lisent {@link BaseDeDonnees} (écritures) et
 * {@link Lectures} (lectures).
 *
 * <p>Les écritures sont toutes des {@code INSERT … ON DUPLICATE KEY UPDATE} ou des {@code DELETE} : les rejouer après une
 * réponse perdue de la base ne change rien.
 */
final class Sql {

    /** Même jeu de caractères et même tri pour toutes les tables : une jointure avec une table d'un autre plugin reste possible. */
    static final String OPTIONS_TABLE = " ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci";

    // largeurs des colonnes de texte (une valeur plus longue est coupée avant l'écriture, jamais refusée par la base)
    static final int LARGEUR_SERVEUR = 32;
    static final int LARGEUR_MONDE = 64;
    static final int LARGEUR_MODELE = 64;
    static final int LARGEUR_PROFIL = 32;
    static final int LARGEUR_NOM = 48;
    static final int LARGEUR_JEU = 16;
    static final int LARGEUR_RESULTAT = 64;
    static final int LARGEUR_RAISON = 16;
    static final int LARGEUR_MISES = 255;
    static final int LARGEUR_OPTIONS = 128;

    final String machines;
    final String caisses;
    final String parties;
    final String gainsDus;
    final String mouvements;
    final String achats;
    final String accueil;

    final String ecrireMachine;
    final String supprimerMachine;
    final String supprimerMachinesDeIle;
    final String ecrireCaisse;
    final String supprimerCaisse;
    final String ecrirePartie;
    final String ecrireGainDu;
    final String supprimerGainDu;
    final String ecrireMouvement;
    final String ecrireAchat;
    final String ecrireAccueil;

    final String lireMachines;
    final String lireCaisses;
    final String lireGainsDus;
    final String totauxIle;
    final String totauxMachine;
    final String plusGrosGainIle;
    final String plusGrosGainMachine;
    final String plusGrandNumero;
    final String dernierChefCaisse;
    final String lireAchats;
    final String lireAccueil;

    // verrou « un seul serveur par jeu de tables » (verrous nommés de MariaDB, tenus par une connexion)
    final String prendreVerrou = "SELECT GET_LOCK(?, 0)";
    final String detenteurVerrou = "SELECT IS_USED_LOCK(?)";
    final String libererVerrou = "SELECT RELEASE_LOCK(?)";
    /** Le numéro MariaDB de la connexion, celui que rend IS_USED_LOCK pour la connexion qui tient le verrou. */
    final String numeroConnexion = "SELECT CONNECTION_ID()";
    /** La connexion qui tient le verrou ne fait rien de toute la vie du plugin : MariaDB ne doit pas la couper (un an, son maximum). */
    final String garderConnexion = "SET SESSION wait_timeout = 31536000";

    Sql(String prefixe) {
        this.machines = prefixe + "machines";
        this.caisses = prefixe + "caisses";
        this.parties = prefixe + "parties";
        this.gainsDus = prefixe + "gains_dus";
        this.mouvements = prefixe + "mouvements";
        this.achats = prefixe + "achats";
        this.accueil = prefixe + "accueil";

        this.ecrireMachine = "INSERT INTO " + this.machines + " (id, serveur, monde, x, y, z, modele, ile, ouverte, mise, "
                + "profil, nom, record_gain, record_joueur, record_date, pose, mises, options) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) "
                + "ON DUPLICATE KEY UPDATE id = VALUES(id), serveur = VALUES(serveur), monde = VALUES(monde), "
                + "x = VALUES(x), y = VALUES(y), z = VALUES(z), modele = VALUES(modele), ile = VALUES(ile), "
                + "ouverte = VALUES(ouverte), mise = VALUES(mise), profil = VALUES(profil), nom = VALUES(nom), "
                + "record_gain = VALUES(record_gain), record_joueur = VALUES(record_joueur), "
                + "record_date = VALUES(record_date), pose = VALUES(pose), mises = VALUES(mises), options = VALUES(options)";
        this.supprimerMachine = "DELETE FROM " + this.machines + " WHERE id = ?";
        this.supprimerMachinesDeIle = "DELETE FROM " + this.machines + " WHERE ile = ?";
        this.ecrireCaisse = "INSERT INTO " + this.caisses + " (ile, solde, maj) VALUES (?,?,?) "
                + "ON DUPLICATE KEY UPDATE solde = VALUES(solde), maj = VALUES(maj)";
        this.supprimerCaisse = "DELETE FROM " + this.caisses + " WHERE ile = ?";
        this.ecrirePartie = "INSERT INTO " + this.parties + " (id, machine, ile, joueur, jeu, mise, taxe, gain, resultat, date) "
                + "VALUES (?,?,?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE machine = VALUES(machine), ile = VALUES(ile), "
                + "joueur = VALUES(joueur), jeu = VALUES(jeu), mise = VALUES(mise), taxe = VALUES(taxe), "
                + "gain = VALUES(gain), resultat = VALUES(resultat), date = VALUES(date)";
        this.ecrireGainDu = "INSERT INTO " + this.gainsDus + " (id, joueur, montant, raison, partie, cree) VALUES (?,?,?,?,?,?) "
                + "ON DUPLICATE KEY UPDATE joueur = VALUES(joueur), montant = VALUES(montant), raison = VALUES(raison), "
                + "partie = VALUES(partie), cree = VALUES(cree)";
        this.supprimerGainDu = "DELETE FROM " + this.gainsDus + " WHERE id = ?";
        this.ecrireMouvement = "INSERT INTO " + this.mouvements + " (id, ile, joueur, montant, solde_apres, raison, date, chef) "
                + "VALUES (?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE ile = VALUES(ile), joueur = VALUES(joueur), "
                + "montant = VALUES(montant), solde_apres = VALUES(solde_apres), raison = VALUES(raison), date = VALUES(date), "
                + "chef = VALUES(chef)";
        this.ecrireAchat = "INSERT INTO " + this.achats + " (id, joueur, ile, modele, argent, points, eclats, date) "
                + "VALUES (?,?,?,?,?,?,?,?) ON DUPLICATE KEY UPDATE joueur = VALUES(joueur), ile = VALUES(ile), "
                + "modele = VALUES(modele), argent = VALUES(argent), points = VALUES(points), eclats = VALUES(eclats), "
                + "date = VALUES(date)";
        this.ecrireAccueil = "INSERT INTO " + this.accueil + " (joueur, date) VALUES (?,?) "
                + "ON DUPLICATE KEY UPDATE date = VALUES(date)";

        this.lireMachines = "SELECT id, serveur, monde, x, y, z, modele, ile, ouverte, mise, profil, nom, record_gain, "
                + "record_joueur, record_date, pose, mises, options FROM " + this.machines + " WHERE serveur = ? ORDER BY id";
        this.lireCaisses = "SELECT ile, solde FROM " + this.caisses;
        this.lireGainsDus = "SELECT id, joueur, montant, raison, partie, cree FROM " + this.gainsDus + " ORDER BY id";
        String totaux = "SELECT COUNT(*), COALESCE(SUM(mise), 0), COALESCE(SUM(gain), 0), COALESCE(SUM(taxe), 0), "
                + "COUNT(DISTINCT joueur) FROM " + this.parties + " WHERE ";
        this.totauxIle = totaux + "ile = ? AND date >= ?";
        this.totauxMachine = totaux + "machine = ? AND date >= ?";
        String gros = "SELECT gain, joueur, date FROM " + this.parties + " WHERE ";
        String ordre = " AND gain > 0 ORDER BY gain DESC, date DESC LIMIT 1";
        this.plusGrosGainIle = gros + "ile = ? AND date >= ?" + ordre;
        this.plusGrosGainMachine = gros + "machine = ? AND date >= ?" + ordre;
        // le plus grand numéro de mouvement de chaque île qui a un chef écrit : les numéros ne font que monter
        this.dernierChefCaisse = "SELECT ile, chef FROM " + this.mouvements + " WHERE id IN (SELECT MAX(id) FROM "
                + this.mouvements + " WHERE chef IS NOT NULL GROUP BY ile)";
        // les achats de la boutique datent d'au plus la durée la plus longue que la limite accepte : plus vieux, ils ne comptent plus
        this.lireAchats = "SELECT id, joueur, ile, modele, argent, points, eclats, date FROM " + this.achats
                + " WHERE date >= ? ORDER BY date, id";
        this.lireAccueil = "SELECT joueur FROM " + this.accueil;
        this.plusGrandNumero = "SELECT GREATEST(" + plusGrand(this.machines) + ", " + plusGrand(this.parties) + ", "
                + plusGrand(this.gainsDus) + ", " + plusGrand(this.mouvements) + ", " + plusGrand(this.achats) + ")";
    }

    private static String plusGrand(String table) {
        return "(SELECT COALESCE(MAX(id), 0) FROM " + table + ")";
    }

    /**
     * Ce qui se joue après {@link #schema()} : les colonnes que les tables créées par une version plus ancienne n'ont pas
     * encore. Chaque requête se rejoue sans danger.
     */
    List<String> miseAJour() {
        return List.of("ALTER TABLE " + this.machines + " ADD COLUMN IF NOT EXISTS mises VARCHAR(" + LARGEUR_MISES + ") NULL",
                "ALTER TABLE " + this.machines + " ADD COLUMN IF NOT EXISTS options VARCHAR(" + LARGEUR_OPTIONS + ") NULL",
                "ALTER TABLE " + this.mouvements + " ADD COLUMN IF NOT EXISTS chef CHAR(36) NULL");
    }

    /** Les sept tables du plugin, dans l'ordre où elles se créent. */
    List<String> schema() {
        return List.of(
                "CREATE TABLE IF NOT EXISTS " + this.machines + " (id BIGINT PRIMARY KEY, serveur VARCHAR(" + LARGEUR_SERVEUR
                        + ") NOT NULL, monde VARCHAR(" + LARGEUR_MONDE + ") NOT NULL, x INT NOT NULL, y INT NOT NULL, "
                        + "z INT NOT NULL, modele VARCHAR(" + LARGEUR_MODELE + ") NOT NULL, ile CHAR(36) NULL, "
                        + "ouverte BOOLEAN NOT NULL DEFAULT FALSE, mise BIGINT NOT NULL, profil VARCHAR(" + LARGEUR_PROFIL
                        + ") NOT NULL, nom VARCHAR(" + LARGEUR_NOM + ") NULL, record_gain BIGINT NOT NULL DEFAULT 0, "
                        + "record_joueur CHAR(36) NULL, record_date BIGINT NULL, pose BIGINT NOT NULL, "
                        + "mises VARCHAR(" + LARGEUR_MISES + ") NULL, options VARCHAR(" + LARGEUR_OPTIONS + ") NULL, "
                        + "UNIQUE KEY bloc (serveur, monde, x, y, z))" + OPTIONS_TABLE,
                "CREATE TABLE IF NOT EXISTS " + this.caisses + " (ile CHAR(36) PRIMARY KEY, solde BIGINT NOT NULL, "
                        + "maj BIGINT NOT NULL)" + OPTIONS_TABLE,
                "CREATE TABLE IF NOT EXISTS " + this.parties + " (id BIGINT PRIMARY KEY, machine BIGINT NOT NULL, "
                        + "ile CHAR(36) NOT NULL, joueur CHAR(36) NOT NULL, jeu VARCHAR(" + LARGEUR_JEU + ") NOT NULL, "
                        + "mise BIGINT NOT NULL, taxe BIGINT NOT NULL, gain BIGINT NOT NULL, resultat VARCHAR("
                        + LARGEUR_RESULTAT + ") NOT NULL, date BIGINT NOT NULL, KEY par_machine (machine, date), "
                        + "KEY par_ile (ile, date))" + OPTIONS_TABLE,
                "CREATE TABLE IF NOT EXISTS " + this.gainsDus + " (id BIGINT PRIMARY KEY, joueur CHAR(36) NOT NULL, "
                        + "montant BIGINT NOT NULL, raison VARCHAR(" + LARGEUR_RAISON + ") NOT NULL, partie BIGINT NULL, "
                        + "cree BIGINT NOT NULL, KEY par_joueur (joueur))" + OPTIONS_TABLE,
                "CREATE TABLE IF NOT EXISTS " + this.mouvements + " (id BIGINT PRIMARY KEY, ile CHAR(36) NOT NULL, "
                        + "joueur CHAR(36) NULL, montant BIGINT NOT NULL, solde_apres BIGINT NOT NULL, raison VARCHAR("
                        + LARGEUR_RAISON + ") NOT NULL, date BIGINT NOT NULL, chef CHAR(36) NULL, KEY par_ile (ile, date))" + OPTIONS_TABLE,
                // les noms d'index portent celui de la table : H2 les veut uniques dans toute la base
                "CREATE TABLE IF NOT EXISTS " + this.achats + " (id BIGINT PRIMARY KEY, joueur CHAR(36) NOT NULL, "
                        + "ile CHAR(36) NOT NULL, modele VARCHAR(" + LARGEUR_MODELE + ") NOT NULL, argent BIGINT NOT NULL, "
                        + "points BIGINT NOT NULL, eclats INT NOT NULL, date BIGINT NOT NULL, KEY achats_par_joueur (joueur, date), "
                        + "KEY achats_par_ile (ile, date))" + OPTIONS_TABLE,
                "CREATE TABLE IF NOT EXISTS " + this.accueil + " (joueur CHAR(36) PRIMARY KEY, date BIGINT NOT NULL)" + OPTIONS_TABLE);
    }
}
