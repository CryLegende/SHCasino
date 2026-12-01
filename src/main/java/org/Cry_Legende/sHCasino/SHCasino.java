package org.Cry_Legende.sHCasino;

import org.Cry_Legende.sHCasino.argent.Economie;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.donnees.BaseDeDonnees;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Lectures;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.Cry_Legende.sHCasino.jeux.roulette.ChargeurRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.Cry_Legende.sHCasino.jeux.sous.ChargeurSous;
import org.Cry_Legende.sHCasino.jeux.sous.ProfilSous;
import org.Cry_Legende.sHCasino.jeux.sous.Symbole;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.SQLException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/** Machines à sous et roulettes en décorations, jouées par les visiteurs des îles. */
public final class SHCasino extends JavaPlugin {

    /** Fichiers de contenu livrés dans le jar et copiés au premier démarrage (config.yml l'est par saveDefaultConfig). */
    private static final List<String> FICHIERS = List.of("messages.yml", ChargeurSous.FICHIER, ChargeurRoulette.FICHIER);

    /**
     * Temps laissé à l'écrivain pour vider sa file à l'arrêt. Au pire, 10 s plus les 35 s d'attente du lot en route
     * ({@code Ecrivain.GRACE_ARRET}) : 45 s, sous les 60 s du chien de garde du serveur.
     */
    private static final Duration ATTENTE_ARRET = Duration.ofSeconds(10);

    private static SHCasino instance;

    private volatile Contenu contenu;
    private Economie economie;
    private BaseDeDonnees base;
    private Ecrivain ecrivain;
    private Caisses caisses;
    private GainsDus gains;
    /** Vrai quand la base, les caisses et les gains dus sont en place : aucune partie ne démarre avant. */
    private volatile boolean pret;

    public static SHCasino instance() {
        return instance;
    }

    public Settings settings() {
        return this.contenu.settings();
    }

    public Messages messages() {
        return this.contenu.messages();
    }

    /** Profils de machine à sous du fichier jeux/machine-a-sous.yml, dans l'ordre où il les écrit. */
    public Map<String, ProfilSous> profilsSous() {
        return this.contenu.profilsSous();
    }

    /** Les trois symboles d'une machine à sous au repos, de gauche à droite. */
    public List<Symbole> reposSous() {
        return this.contenu.repos();
    }

    /** Profils de roulette du fichier jeux/roulette.yml, dans l'ordre où il les écrit. */
    public Map<String, ProfilRoulette> profilsRoulette() {
        return this.contenu.profilsRoulette();
    }

    public Economie economie() {
        return this.economie;
    }

    /** Vrai quand la base a répondu et créé ses tables ; faux, le plugin n'accepte aucune partie. */
    public boolean baseOuverte() {
        return this.base != null;
    }

    public BaseDeDonnees base() {
        return this.base;
    }

    public Ecrivain ecrivain() {
        return this.ecrivain;
    }

    /** Les caisses des îles ; ne se touche que sur le fil du serveur. */
    public Caisses caisses() {
        return this.caisses;
    }

    /** Les gains dus ; ne se touche que sur le fil du serveur. */
    public GainsDus gains() {
        return this.gains;
    }

    /**
     * Vrai quand les caisses et les gains dus sont chargés et que les joueurs déjà en ligne ont été payés de ce qu'on leur
     * devait. Une partie ne démarre jamais avant.
     */
    public boolean pret() {
        return this.pret;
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
        } catch (ProfilInvalide e) {
            getLogger().severe(e.getMessage() + " Le plugin s'arrête.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Configuration illisible, le plugin s'arrête : " + e.getMessage(), e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        this.economie = Economie.depuis(getServer());
        getLogger().info(messages().brut(this.economie.disponible() ? "console.economie" : "console.economie-absente", Map.of()));
        demarrerBase();
    }

    @Override
    public void onDisable() {
        this.pret = false;
        if (this.ecrivain != null) {
            this.ecrivain.vider(ATTENTE_ARRET);
        }
        if (this.base != null) {
            this.base.close();
        }
    }

    /**
     * Relit config.yml, messages.yml et les deux fichiers de jeu, la copie du jar servant de valeurs par défaut. Rien n'est
     * échangé tant que tout n'est pas lu : un fichier illisible lève une exception qui le nomme, un profil de jeu refusé
     * lève {@link ProfilInvalide} qui nomme le fichier et le profil, et la configuration en place reste alors active. La
     * section base-de-donnees ne se relit qu'au démarrage.
     */
    public void recharger() throws Exception {
        this.contenu = Contenu.lire(getDataFolder(), this::getResource);
    }

    /**
     * Recharge pour quelqu'un du staff : même chose que {@link #recharger()}, mais l'erreur ne se lève pas, elle part à la
     * console et, par messages.yml, à celui qui a demandé. Rend vrai si la nouvelle configuration est en place.
     */
    public boolean recharger(CommandSender demandeur) {
        try {
            recharger();
        } catch (Exception e) {
            String detail = e.getMessage();
            getLogger().warning(detail + " La configuration en place reste active.");
            if (!(demandeur instanceof ConsoleCommandSender)) {
                messages().envoyer(demandeur, "erreur.rechargement-refuse", Map.of("detail", detail));
            }
            return false;
        }
        messages().envoyer(demandeur, "succes.recharge");
        return true;
    }

    /**
     * Ouvre la base et crée les tables (sur le fil du serveur, une seule fois au démarrage), met l'écrivain en route, puis
     * lit les caisses et les gains dus sur un autre fil. Sans base, le plugin reste allumé mais {@link #pret()} reste faux.
     */
    private void demarrerBase() {
        BaseDeDonnees ouverte = null;
        try {
            ouverte = BaseDeDonnees.ouvrir(settings().base());
            ouverte.creerTables();
        } catch (Exception | LinkageError e) {
            if (ouverte != null) {
                ouverte.close();
            }
            getLogger().severe(messages().brut("console.base-impossible", Map.of("detail", cause(e))));
            getLogger().info(messages().brut("console.pret-sans-base", Map.of()));
            return;
        }
        this.base = ouverte;
        this.caisses = new Caisses();
        this.ecrivain = new Ecrivain(ouverte.cible(), tache -> getServer().getScheduler().runTask(this, tache),
                getLogger()::warning);
        this.gains = new GainsDus(this.ecrivain, new VersementVault(), System::currentTimeMillis, getLogger()::info);
        this.ecrivain.demarrer();
        Lectures lectures = new Lectures(ouverte);
        getServer().getScheduler().runTaskAsynchronously(this, () -> lire(lectures));
    }

    /** Fil à part : la base se lit ici (Lectures attend sa réponse), le résultat est donné au fil du serveur. */
    private void lire(Lectures lectures) {
        Map<UUID, Long> soldes;
        List<Lectures.GainDuLu> dus;
        try {
            soldes = lectures.caisses();
            dus = lectures.gainsDus();
        } catch (SQLException | RuntimeException e) {
            if (isEnabled()) {
                getLogger().severe(messages().brut("console.lecture-impossible", Map.of("detail", cause(e))));
            }
            return;
        }
        try {
            getServer().getScheduler().runTask(this, () -> appliquer(soldes, dus));
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête avant la fin de la lecture : il n'y a plus rien à mettre en place
        }
    }

    /** Fil du serveur : les caisses et les gains dus prennent leur place, les joueurs déjà en ligne sont payés, puis le jeu s'ouvre. */
    private void appliquer(Map<UUID, Long> soldes, List<Lectures.GainDuLu> dus) {
        if (!isEnabled()) {
            return;
        }
        try {
            this.caisses.charger(soldes);
            this.gains.charger(dus);
        } catch (RuntimeException e) {
            getLogger().severe(messages().brut("console.lecture-impossible", Map.of("detail", cause(e))));
            return;
        }
        for (Player joueur : getServer().getOnlinePlayers()) {
            try {
                this.gains.connexion(joueur.getUniqueId());
            } catch (RuntimeException e) {
                getLogger().warning("gains dus de " + joueur.getName() + " pas payés à la mise en route (" + e + ")");
            }
        }
        this.pret = true;
        getLogger().info(messages().brut("console.pret", Map.of("caisses", String.valueOf(this.caisses.toutes().size()),
                "gains", String.valueOf(this.gains.enAttente()))));
    }

    /** Ce que la base dit de son refus, sans la pile : la dernière cause, sur une seule ligne. */
    private static String cause(Throwable e) {
        Throwable racine = e;
        while (racine.getCause() != null && racine.getCause() != racine) {
            racine = racine.getCause();
        }
        String message = racine.getMessage() == null ? racine.getClass().getSimpleName() : racine.getMessage();
        return message.lines().findFirst().orElse(message).trim();
    }

    /** L'argent des gains dus passe par Vault, sur le fil du serveur. */
    private final class VersementVault implements GainsDus.Versement {

        @Override
        public boolean deposer(UUID joueur, long montant) {
            return economie().deposer(getServer().getOfflinePlayer(joueur), montant);
        }

        @Override
        public boolean enLigne(UUID joueur) {
            return getServer().getPlayer(joueur) != null;
        }
    }
}
