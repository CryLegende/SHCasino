package org.Cry_Legende.sHCasino.ile;

import com.bgsoftware.superiorskyblock.api.events.IslandDisbandEvent;
import com.bgsoftware.superiorskyblock.api.island.Island;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.IllegalPluginAccessException;

import java.util.Map;
import java.util.UUID;

/**
 * Une île est supprimée : ses machines s'en vont et sa caisse revient à son chef. Enregistrée seulement quand
 * SuperiorSkyblock2 est là. L'évènement arrive sur le fil de la région de l'île : seuls le numéro de l'île et celui de son
 * chef y sont lus, tout le reste se fait sur le fil du serveur.
 */
public final class SuppressionIle implements Listener {

    private final SHCasino plugin;

    public SuppressionIle(SHCasino plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void suppression(IslandDisbandEvent evenement) {
        Island ile = evenement.getIsland();
        UUID id = ile.getUniqueId();
        UUID chef = ile.getOwner() == null ? null : ile.getOwner().getUniqueId();
        try {
            this.plugin.surLeFilDuServeur(() -> fermer(id, chef));
        } catch (IllegalPluginAccessException arret) {
            pasPret(id, chef);
        }
    }

    /**
     * Le casino ne peut pas dire si cette île avait des machines ou une caisse (il démarre, sa base ne répond pas, ses
     * tables servent à un autre serveur, ou il s'arrête) : une seule ligne d'information, pas un avertissement pour chaque
     * île supprimée.
     */
    private void pasPret(UUID id, UUID chef) {
        this.plugin.getLogger().info(this.plugin.messages().brut("console.ile-supprimee-sans-base",
                Map.of("ile", id.toString(), "chef", nomDuChef(chef))));
    }

    /** Le chef tel que la console le dit : son identifiant, ou « aucun chef » pour une île qui n'en a pas. */
    static String nomDuChef(UUID chef) {
        return chef == null ? "aucun chef" : chef.toString();
    }

    private void fermer(UUID id, UUID chef) {
        if (!this.plugin.pret()) {
            pasPret(id, chef);
            return;
        }
        FermetureIle.Bilan b = this.plugin.fermeture().fermer(id, chef);
        if (b.machines() > 0 || b.rendu() > 0) {
            this.plugin.getLogger().info(this.plugin.messages().brut("console.ile-supprimee", Map.of("ile", id.toString(),
                    "machines", String.valueOf(b.machines()), "montant", Prix.ecrire(b.rendu()), "chef", nomDuChef(chef))));
        }
    }
}
