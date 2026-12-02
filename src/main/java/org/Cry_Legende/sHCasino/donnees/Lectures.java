package org.Cry_Legende.sHCasino.donnees;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Lectures de la base : le chargement au démarrage et les statistiques. Chaque appel attend la base : on l'appelle sur
 * un fil à part (jamais celui du serveur), et il rend des valeurs qui ne bougent plus, à donner ensuite au fil du serveur.
 */
public final class Lectures {

    /** Un gain dû relu en base : {@code partie} est la partie qui l'a fait naître (absente pour un remboursement), {@code cree} sa date. */
    public record GainDuLu(long id, UUID joueur, long montant, String raison, Long partie, long cree) {
    }

    /** Une partie gagnée, la plus grosse d'une période. */
    public record GrosGain(long gain, UUID joueur, long date) {
    }

    /**
     * Ce que les parties d'une période ont rapporté, en centimes : {@code mises} reçues, {@code taxes} prises dessus,
     * {@code gains} versés aux joueurs. {@code plusGrosGain} est absent quand personne n'a gagné.
     */
    public record Statistiques(long parties, long mises, long taxes, long gains, long joueursDifferents,
                               GrosGain plusGrosGain) {
        /** Ce qui reste au propriétaire : les mises moins la taxe moins les gains (négatif quand la machine a perdu). */
        public long benefice() {
            return this.mises - this.taxes - this.gains;
        }
    }

    private final BaseDeDonnees base;
    private final Sql sql;

    public Lectures(BaseDeDonnees base) {
        this.base = base;
        this.sql = base.sql();
    }

    /** Les machines et roulettes posées sur ce serveur. */
    public List<Operation.MachineEcrite> machines(String serveur) throws SQLException {
        List<Operation.MachineEcrite> machines = new ArrayList<>();
        try (Connection c = this.base.connexion(); PreparedStatement s = c.prepareStatement(this.sql.lireMachines)) {
            s.setString(1, serveur);
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) {
                    long recordDate = r.getLong(15);
                    Long recordDateLue = r.wasNull() ? null : recordDate;
                    machines.add(new Operation.MachineEcrite(r.getLong(1), r.getString(2), r.getString(3), r.getInt(4),
                            r.getInt(5), r.getInt(6), r.getString(7), uuid(r.getString(8)), r.getBoolean(9), r.getLong(10),
                            r.getString(11), r.getString(12), r.getLong(13), uuid(r.getString(14)), recordDateLue,
                            r.getLong(16), r.getString(17), r.getString(18)));
                }
            }
        }
        return List.copyOf(machines);
    }

    /** Le solde de la caisse de chaque île qui en a une. */
    public Map<UUID, Long> caisses() throws SQLException {
        Map<UUID, Long> caisses = new HashMap<>();
        try (Connection c = this.base.connexion(); PreparedStatement s = c.prepareStatement(this.sql.lireCaisses);
             ResultSet r = s.executeQuery()) {
            while (r.next()) {
                caisses.put(UUID.fromString(r.getString(1)), r.getLong(2));
            }
        }
        return Map.copyOf(caisses);
    }

    /**
     * Le chef de chaque île tel que son dernier mouvement de caisse l'a écrit (le chef du moment, pas le joueur du mouvement) ;
     * une île dont aucun mouvement n'a de chef écrit n'y est pas. Sert à rendre une caisse dont l'île a disparu.
     */
    public Map<UUID, UUID> derniersChefsDeCaisse() throws SQLException {
        Map<UUID, UUID> derniers = new HashMap<>();
        try (Connection c = this.base.connexion(); PreparedStatement s = c.prepareStatement(this.sql.dernierChefCaisse);
             ResultSet r = s.executeQuery()) {
            while (r.next()) {
                derniers.put(UUID.fromString(r.getString(1)), UUID.fromString(r.getString(2)));
            }
        }
        return Map.copyOf(derniers);
    }

    /** Les achats de la boutique faits depuis {@code depuis} (millisecondes, inclus), du plus ancien au plus récent. */
    public List<Operation.AchatBoutique> achats(long depuis) throws SQLException {
        List<Operation.AchatBoutique> achats = new ArrayList<>();
        try (Connection c = this.base.connexion(); PreparedStatement s = c.prepareStatement(this.sql.lireAchats)) {
            s.setLong(1, depuis);
            try (ResultSet r = s.executeQuery()) {
                while (r.next()) {
                    achats.add(new Operation.AchatBoutique(r.getLong(1), UUID.fromString(r.getString(2)),
                            UUID.fromString(r.getString(3)), r.getString(4), r.getLong(5), r.getLong(6), r.getInt(7), r.getLong(8)));
                }
            }
        }
        return List.copyOf(achats);
    }

    /** Les joueurs qui ont déjà lu l'explication du casino. */
    public Set<UUID> accueilVus() throws SQLException {
        Set<UUID> vus = new HashSet<>();
        try (Connection c = this.base.connexion(); PreparedStatement s = c.prepareStatement(this.sql.lireAccueil);
             ResultSet r = s.executeQuery()) {
            while (r.next()) {
                vus.add(UUID.fromString(r.getString(1)));
            }
        }
        return Set.copyOf(vus);
    }

    /** Les gains que les joueurs n'ont pas encore reçus, du plus ancien numéro au plus récent. */
    public List<GainDuLu> gainsDus() throws SQLException {
        List<GainDuLu> gains = new ArrayList<>();
        try (Connection c = this.base.connexion(); PreparedStatement s = c.prepareStatement(this.sql.lireGainsDus);
             ResultSet r = s.executeQuery()) {
            while (r.next()) {
                long partie = r.getLong(5);
                Long partieLue = r.wasNull() ? null : partie;
                gains.add(new GainDuLu(r.getLong(1), UUID.fromString(r.getString(2)), r.getLong(3), r.getString(4),
                        partieLue, r.getLong(6)));
            }
        }
        return List.copyOf(gains);
    }

    /**
     * Le plus grand numéro déjà donné à une ligne (machines, parties, gains dus, mouvements), 0 quand tout est vide : les
     * numéros donnés ensuite partent au-dessus ({@link Identifiants#auDessusDe}).
     */
    public long plusGrandNumero() throws SQLException {
        try (Connection c = this.base.connexion(); PreparedStatement s = c.prepareStatement(this.sql.plusGrandNumero);
             ResultSet r = s.executeQuery()) {
            r.next();
            return r.getLong(1);
        }
    }

    /** Les parties jouées sur une île depuis {@code depuis} (millisecondes, inclus). */
    public Statistiques statistiquesIle(UUID ile, long depuis) throws SQLException {
        return statistiques(this.sql.totauxIle, this.sql.plusGrosGainIle, ile.toString(), depuis);
    }

    /** Les parties jouées sur une machine ou une roulette depuis {@code depuis} (millisecondes, inclus). */
    public Statistiques statistiquesMachine(long machine, long depuis) throws SQLException {
        return statistiques(this.sql.totauxMachine, this.sql.plusGrosGainMachine, machine, depuis);
    }

    private Statistiques statistiques(String totaux, String plusGros, Object cle, long depuis) throws SQLException {
        try (Connection c = this.base.connexion()) {
            long parties;
            long mises;
            long taxes;
            long gains;
            long joueurs;
            try (PreparedStatement s = c.prepareStatement(totaux)) {
                s.setObject(1, cle);
                s.setLong(2, depuis);
                try (ResultSet r = s.executeQuery()) {
                    r.next();
                    parties = r.getLong(1);
                    mises = r.getLong(2);
                    gains = r.getLong(3);
                    taxes = r.getLong(4);
                    joueurs = r.getLong(5);
                }
            }
            GrosGain gros = null;
            if (gains > 0) {
                try (PreparedStatement s = c.prepareStatement(plusGros)) {
                    s.setObject(1, cle);
                    s.setLong(2, depuis);
                    try (ResultSet r = s.executeQuery()) {
                        if (r.next()) {
                            gros = new GrosGain(r.getLong(1), UUID.fromString(r.getString(2)), r.getLong(3));
                        }
                    }
                }
            }
            return new Statistiques(parties, mises, taxes, gains, joueurs, gros);
        }
    }

    private static UUID uuid(String texte) {
        return texte == null ? null : UUID.fromString(texte);
    }
}
