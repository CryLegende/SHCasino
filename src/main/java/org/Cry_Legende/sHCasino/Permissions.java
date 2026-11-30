package org.Cry_Legende.sHCasino;

import org.bukkit.permissions.Permission;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.java.JavaPlugin;

/** Les permissions du plugin, et celles de plugin.yml que le serveur ne connaît pas encore (chargement à chaud). */
public final class Permissions {

    /** Jouer aux machines à sous et aux roulettes. */
    public static final String JOUER = "shcasino.play";
    /** Parent de toutes les sous-commandes d'administration, une par permission shcasino.admin.&lt;sous-commande&gt;. */
    public static final String ADMIN = "shcasino.admin";

    private Permissions() {
    }

    @SuppressWarnings("UnstableApiUsage")
    static void enregistrerManquantes(JavaPlugin plugin) {
        PluginManager gestionnaire = plugin.getServer().getPluginManager();
        for (Permission permission : plugin.getPluginMeta().getPermissions()) {
            if (gestionnaire.getPermission(permission.getName()) == null) {
                gestionnaire.addPermission(permission);
            }
        }
    }
}
