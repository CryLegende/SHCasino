package org.Cry_Legende.sHCasino;

import org.Cry_Legende.sHCasino.argent.Economie;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

/** Machines à sous et roulettes en décorations, jouées par les visiteurs des îles. */
public final class SHCasino extends JavaPlugin {

    /** Fichiers de contenu livrés dans le jar et copiés au premier démarrage. */
    private static final List<String> FICHIERS = List.of("messages.yml");

    private static SHCasino instance;

    private volatile Settings settings;
    private volatile Messages messages;
    private Economie economie;

    public static SHCasino instance() {
        return instance;
    }

    public Settings settings() {
        return this.settings;
    }

    public Messages messages() {
        return this.messages;
    }

    public Economie economie() {
        return this.economie;
    }

    @Override
    public void onEnable() {
        instance = this;
        FilPrincipal.retenir();
        Permissions.enregistrerManquantes(this);
        saveDefaultConfig();
        for (String fichier : FICHIERS) {
            if (!new File(getDataFolder(), fichier).exists()) {
                saveResource(fichier, false);
            }
        }
        try {
            recharger();
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Configuration illisible, le plugin s'arrête : " + e.getMessage(), e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        this.economie = Economie.depuis(getServer());
        Settings.BaseConfig base = this.settings.base();
        getLogger().info(this.messages.brut("console.pret", Map.of("base",
                base.hote() + ":" + base.port() + "/" + base.nom() + ", préfixe " + base.prefixe())));
    }

    /**
     * Relit config.yml et messages.yml avec la copie du jar en valeurs par défaut. Un fichier illisible lève une exception
     * qui le nomme ; la configuration en place reste alors active.
     */
    public void recharger() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        Settings nouveauxReglages;
        try (InputStream copie = getResource("config.yml")) {
            config.load(new File(getDataFolder(), "config.yml"));
            if (copie != null) {
                config.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(copie, StandardCharsets.UTF_8)));
            }
            nouveauxReglages = Settings.lire(config);
        } catch (Exception e) {
            throw new Exception("config.yml : " + e.getMessage(), e);
        }
        Messages nouveauxMessages;
        try (InputStream copie = getResource("messages.yml")) {
            nouveauxMessages = Messages.charger(new File(getDataFolder(), "messages.yml"), copie);
        } catch (Exception e) {
            throw new Exception("messages.yml : " + e.getMessage(), e);
        }
        this.settings = nouveauxReglages;
        this.messages = nouveauxMessages;
    }
}
