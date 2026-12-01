package org.Cry_Legende.sHCasino.suivi;

import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.donnees.BaseDeDonnees;
import org.Cry_Legende.sHCasino.donnees.Lectures;
import org.Cry_Legende.sHCasino.ile.AccesIle;
import org.Cry_Legende.sHCasino.ile.Role;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.IllegalPluginAccessException;

import java.sql.SQLException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * À la connexion du chef d'une île, ou d'un membre qui a le droit CASINO : une ligne de chat quand des parties se sont jouées
 * sur son casino depuis sa dernière visite. La dernière visite se lit avant qu'il entre ({@link AsyncPlayerPreLoginEvent}),
 * quand le serveur la connaît encore ; la base se lit sur un autre fil, et seule la ligne revient au fil du serveur.
 */
public final class ResumeConnexion implements Listener {

    private final SHCasino plugin;
    /** Moment (millisecondes) où le joueur qui se connecte a été vu pour la dernière fois, gardé jusqu'à son arrivée. */
    private final Map<UUID, Long> visites = new ConcurrentHashMap<>();

    public ResumeConnexion(SHCasino plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void avantConnexion(AsyncPlayerPreLoginEvent evenement) {
        if (evenement.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return;
        }
        try {
            long vu = this.plugin.getServer().getOfflinePlayer(evenement.getUniqueId()).getLastSeen();
            if (vu > 0) {
                this.visites.put(evenement.getUniqueId(), vu);
            }
        } catch (RuntimeException e) {
            // pas de dernière visite connue : pas de résumé
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void connexion(PlayerJoinEvent evenement) {
        UUID id = evenement.getPlayer().getUniqueId();
        Long depuis = this.visites.remove(id);
        if (depuis == null) {
            return;
        }
        try {
            this.plugin.planificateur().apres(Math.max(0, this.plugin.settings().delaiGainsDusTicks()), () -> resumer(id, depuis));
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête : pas de résumé
        }
    }

    @EventHandler
    public void depart(PlayerQuitEvent evenement) {
        this.visites.remove(evenement.getPlayer().getUniqueId());
    }

    /** Sur le fil du serveur, après le délai : qui gère un casino se voit résumer son absence. */
    private void resumer(UUID id, long depuis) {
        Player joueur = this.plugin.getServer().getPlayer(id);
        BaseDeDonnees base = this.plugin.base();
        if (joueur == null || !this.plugin.pret() || base == null) {
            return;
        }
        AccesIle acces = this.plugin.acces();
        AccesIle.Ile ile = acces.ileDe(id).orElse(null);
        if (ile == null || acces.role(joueur, ile.id()).orElse(Role.VISITEUR) != Role.GESTIONNAIRE) {
            return;
        }
        try {
            this.plugin.getServer().getScheduler().runTaskAsynchronously(this.plugin, () -> lire(base, id, ile.id(), depuis));
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête
        }
    }

    /** Fil à part : la base est lue ici, seul un enregistrement qui ne bouge plus repart vers le fil du serveur. */
    private void lire(BaseDeDonnees base, UUID id, UUID ile, long depuis) {
        Lectures.Statistiques parties;
        try {
            parties = new Lectures(base).statistiquesIle(ile, depuis);
        } catch (SQLException | RuntimeException e) {
            this.plugin.getLogger().log(Level.WARNING, "résumé de connexion de " + id + " impossible, la base n'a pas répondu", e);
            return;
        }
        try {
            this.plugin.getServer().getScheduler().runTask(this.plugin, () -> dire(id, parties));
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête
        }
    }

    private void dire(UUID id, Lectures.Statistiques parties) {
        Player joueur = this.plugin.getServer().getPlayer(id);
        Resume resume = Resume.de(parties, this.plugin.messages());
        if (joueur != null && resume != null) {
            this.plugin.messages().envoyer(joueur, resume.cle(), resume.variables());
        }
    }
}
