package org.Cry_Legende.sHCasino.menus;

import org.bukkit.event.EventHandler;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

/**
 * Fait suivre les clics vers les menus du plugin ; aucun objet ne bouge jamais dans un menu. Un bouton ne réagit qu'à
 * un clic simple (gauche, droit, avec ou sans Maj), et pas deux fois en 250 ms : un double clic n'achète ni n'améliore deux fois.
 */
public final class Menus implements Listener {

    private static final long ECART_MS = 250;
    private record Clic(int caseMenu, long quand) {
    }

    private final java.util.Map<java.util.UUID, Clic> derniers = new java.util.concurrent.ConcurrentHashMap<>();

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
        long maintenant = System.currentTimeMillis();
        Clic precedent = this.derniers.put(evenement.getWhoClicked().getUniqueId(), new Clic(evenement.getRawSlot(), maintenant));
        if (precedent != null && precedent.caseMenu() == evenement.getRawSlot() && maintenant - precedent.quand() < ECART_MS) {
            return;
        }
        if (evenement.getClickedInventory() == evenement.getView().getTopInventory()) {
            menu.clicEnHaut(evenement);
        } else {
            menu.clicEnBas(evenement);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void glisser(InventoryDragEvent evenement) {
        if (evenement.getView().getTopInventory().getHolder(false) instanceof Menu) {
            evenement.setCancelled(true);
        }
    }
}
