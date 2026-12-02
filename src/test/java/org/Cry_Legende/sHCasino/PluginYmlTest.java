package org.Cry_Legende.sHCasino;

import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.PluginDescriptionFile;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PluginYmlTest {

    private static PluginDescriptionFile description() throws Exception {
        return new PluginDescriptionFile(PluginYmlTest.class.getResourceAsStream("/plugin.yml"));
    }

    @Test
    void identiteDuPlugin() throws Exception {
        PluginDescriptionFile d = description();
        assertEquals("SHCasino", d.getName());
        assertEquals("1.1.0", d.getVersion());
        assertEquals(SHCasino.class.getName(), d.getMain());
        assertEquals("Machines à sous, roulettes, Pile ou Face et Cascades en décorations, jouées par les visiteurs des îles.", d.getDescription());
        assertEquals(List.of("SuperiorSkyblock2", "BlockDisplayCreator", "Vault", "SHLogs", "PlaceholderAPI"), d.getSoftDepend());
        assertTrue(d.getCommands().containsKey("shcasino"));
        assertEquals(1, d.getCommands().size());
        assertTrue(Class.forName(d.getMain()).getSuperclass().getName().endsWith("JavaPlugin"));
    }

    /** Chaque permission est déclarée avec le défaut réel, et l'administration a une permission par sous-commande. */
    @Test
    void permissionsDeclareesAvecLeurDefaut() throws Exception {
        Map<String, Permission> permissions = description().getPermissions().stream()
                .collect(Collectors.toMap(Permission::getName, p -> p));
        assertEquals(PermissionDefault.TRUE, permissions.get(Permissions.JOUER).getDefault());
        assertEquals(PermissionDefault.OP, permissions.get(Permissions.ADMIN).getDefault());
        for (String sous : List.of("reload", "info", "cashbox", "close", "pause", "resume", "fete", "accueil")) {
            Permission p = permissions.get(Permissions.ADMIN + "." + sous);
            assertEquals(PermissionDefault.OP, p.getDefault(), sous);
            assertTrue(permissions.get(Permissions.ADMIN).getChildren().containsKey(p.getName()), sous);
        }
        assertEquals(10, permissions.size());
    }
}
