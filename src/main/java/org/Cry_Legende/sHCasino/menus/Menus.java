package org.Cry_Legende.sHCasino.menus;

import org.bukkit.event.EventHandler;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Fait suivre les clics vers les menus du plugin ; aucun objet ne bouge jamais dans un menu. Un bouton ne réagit qu'à
 * un clic simple (gauche, droit, avec ou sans Maj), et pas deux fois en 250 ms : un double clic n'achète ni n'améliore deux fois.
 * Le départ d'un joueur oublie son dernier clic.
 */
public final class Menus implements Listener {

    private static final long ECART_MS = 250;

    private final GardeDoubleClic garde = new GardeDoubleClic(ECART_MS);

    @EventHandler(priority = EventPriority.LOWEST)
    public void clic(InventoryClickEvent evenement) {
        if (!(evenement.getView().getTopInventory().getHolder(false) instanceof Menu menu)) {
            return;
        }
        evenement.setCancelled(true);
        if (evenement.getClickedInventory() == null) {
            return;
        }
        ClickType type = evenement.getClick();
        if (type != ClickType.LEFT && type != ClickType.RIGHT && type != ClickType.SHIFT_LEFT && type != ClickType.SHIFT_RIGHT) {
            return;
        }
        // même bouton recliqué trop vite : un double clic ; deux boutons différents passent tous les deux
        if (!this.garde.laisserPasser(evenement.getWhoClicked().getUniqueId(), evenement.getRawSlot(), System.currentTimeMillis())) {
            return;
        }
        if (evenement.getClickedInventory() == evenement.getView().getTopInventory()) {
            menu.clicEnHaut(evenement);
        } else {
            menu.clicEnBas(evenement);
        }
    }

    /** Le joueur s'en va : la garde oublie son dernier clic (sinon elle garderait une ligne par joueur venu cliquer un menu). */
    @EventHandler(priority = EventPriority.MONITOR)
    public void depart(PlayerQuitEvent evenement) {
        this.garde.oublier(evenement.getPlayer().getUniqueId());
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void glisser(InventoryDragEvent evenement) {
        if (evenement.getView().getTopInventory().getHolder(false) instanceof Menu) {
            evenement.setCancelled(true);
        }
    }
}
