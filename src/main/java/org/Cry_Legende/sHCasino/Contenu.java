package org.Cry_Legende.sHCasino;

import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.Cry_Legende.sHCasino.jeux.cascade.ChargeurCascade;
import org.Cry_Legende.sHCasino.jeux.cascade.ProfilCascade;
import org.Cry_Legende.sHCasino.jeux.roulette.ChargeurRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.Cry_Legende.sHCasino.jeux.sous.ChargeurSous;
import org.Cry_Legende.sHCasino.jeux.sous.ProfilSous;
import org.Cry_Legende.sHCasino.jeux.sous.Symbole;
import org.Cry_Legende.sHCasino.menus.ConfigBoutique;
import org.Cry_Legende.sHCasino.menus.ConfigGains;
import org.Cry_Legende.sHCasino.menus.ConfigMenu;
import org.Cry_Legende.sHCasino.menus.ConfigPileOuFace;
import org.Cry_Legende.sHCasino.menus.ConfigTapis;
import org.Cry_Legende.sHCasino.menus.MenuProprietaire;
import org.Cry_Legende.sHCasino.menus.MenuTapis;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Tout ce que les fichiers du dossier du plugin décrivent, lu d'un seul coup : config.yml, messages.yml, les trois
 * fichiers de jeu, modeles.yml, le menu du propriétaire, le tapis de la roulette et les menus du Pile ou Face. Rien n'est gardé à moitié : une erreur
 * dans un seul fichier lève une exception et le plugin continue avec ce qu'il avait (c'est {@link SHCasino#recharger()} qui
 * n'échange la configuration qu'une fois tout lu).
 *
 * @param repos   symboles montrés par une machine à sous au repos, de gauche à droite
 * @param modeles les modèles BDC qui sont des jeux, par identifiant, dans l'ordre de modeles.yml ; le profil de roulette par
 *                défaut de config.yml tient sur la roue de chacun de ceux qui sont des roulettes
 * @param menuProprietaire disposition du menu d'une machine pour qui la gère (menus/proprietaire.yml)
 * @param tapis   disposition du tapis de mise d'une roulette (menus/tapis.yml)
 * @param pileOuFace disposition des deux menus du Pile ou Face (menus/pile-ou-face.yml)
 * @param gains      disposition de la fiche des gains (menus/gains.yml)
 * @param profilsCascade profils de la Cascade, dans l'ordre de jeux/cascade.yml
 * @param boutique   disposition du menu de la boutique du casino (menus/boutique.yml)
 */
record Contenu(Settings settings, Messages messages, Map<String, ProfilSous> profilsSous, List<Symbole> repos,
               Map<String, ProfilRoulette> profilsRoulette, Map<String, Modele> modeles, ConfigMenu menuProprietaire,
               ConfigTapis tapis, ConfigPileOuFace pileOuFace, ConfigGains gains, Map<String, ProfilCascade> profilsCascade,
               ConfigBoutique boutique) {

    /**
     * Lit les dix fichiers de {@code dossier}, la copie du jar de config.yml, de messages.yml et des menus servant de valeurs
     * par défaut ({@code ressource} rend ce fichier du jar, ou {@code null}). Un profil de jeu refusé, un fichier de jeu
     * illisible ou un profil par défaut qui n'existe pas lève {@link ProfilInvalide}, dont le message nomme le fichier et
     * le profil, comme un profil de roulette par défaut qui ne tient pas sur la roue d'un modèle (le message nomme alors
     * modeles.yml et le modèle) ; les autres erreurs lèvent une exception qui nomme le fichier.
     */
    static Contenu lire(File dossier, Function<String, InputStream> ressource) throws Exception {
        Settings settings;
        try (InputStream copie = ressource.apply("config.yml")) {
            YamlConfiguration config = new YamlConfiguration();
            config.load(new File(dossier, "config.yml"));
            if (copie != null) {
                config.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(copie, StandardCharsets.UTF_8)));
            }
            settings = Settings.lire(config);
        } catch (Exception e) {
            throw new Exception("lecture de config.yml impossible, " + e.getMessage(), e);
        }
        Messages messages;
        try (InputStream copie = ressource.apply("messages.yml")) {
            messages = Messages.charger(new File(dossier, "messages.yml"), copie);
        } catch (Exception e) {
            throw new Exception("lecture de messages.yml impossible, " + e.getMessage(), e);
        }

        YamlConfiguration fichierSous = fichierDeJeu(dossier, ChargeurSous.FICHIER);
        Map<String, ProfilSous> profilsSous = ChargeurSous.charger(fichierSous, settings.retourMinimum(), settings.retourMaximum());
        List<Symbole> repos = ChargeurSous.repos(fichierSous);
        exiger(profilsSous.containsKey(settings.profilSousParDefaut()), ChargeurSous.FICHIER, settings.profilSousParDefaut(),
                "machines.profil-machine-a-sous de config.yml le demande et le fichier ne l'écrit pas");

        YamlConfiguration fichierRoulette = fichierDeJeu(dossier, ChargeurRoulette.FICHIER);
        Map<String, ProfilRoulette> profilsRoulette = ChargeurRoulette.charger(fichierRoulette, settings.retourMinimum(),
                settings.retourMaximum());
        exiger(profilsRoulette.containsKey(settings.profilRouletteParDefaut()), ChargeurRoulette.FICHIER,
                settings.profilRouletteParDefaut(), "machines.profil-roulette de config.yml le demande et le fichier ne l'écrit pas");

        YamlConfiguration fichierCascade = fichierDeJeu(dossier, ChargeurCascade.FICHIER);
        Map<String, ProfilCascade> profilsCascade = ChargeurCascade.charger(fichierCascade, settings.retourMinimum(),
                settings.retourMaximum());
        exiger(profilsCascade.containsKey(settings.profilCascadeParDefaut()), ChargeurCascade.FICHIER,
                settings.profilCascadeParDefaut(), "machines.profil-cascade de config.yml le demande et le fichier ne l'écrit pas");

        YamlConfiguration fichierModeles = fichierDeJeu(dossier, Modeles.FICHIER);
        Map<String, Modele> modeles = Modeles.charger(fichierModeles, profilsRoulette);
        Modeles.exigerProfilParDefaut(modeles, profilsRoulette, settings.profilRouletteParDefaut());

        ConfigMenu menuProprietaire = menu(dossier, ressource, MenuProprietaire.FICHIER,
                fichier -> ConfigMenu.lire(fichier, MenuProprietaire.BOUTONS));
        ConfigTapis tapis = menu(dossier, ressource, MenuTapis.FICHIER, ConfigTapis::lire);

        ConfigPileOuFace pileOuFace = menu(dossier, ressource, ConfigPileOuFace.FICHIER, ConfigPileOuFace::lire);

        ConfigGains gains = menu(dossier, ressource, ConfigGains.FICHIER, ConfigGains::lire);

        ConfigBoutique boutique = menu(dossier, ressource, ConfigBoutique.FICHIER, ConfigBoutique::lire);

        return new Contenu(settings, messages, profilsSous, repos, profilsRoulette, modeles, menuProprietaire, tapis, pileOuFace,
                gains, profilsCascade, boutique);
    }

    /** Un fichier de menu du dossier, avec la copie du jar en valeurs par défaut ; une erreur lève une exception qui le nomme. */
    private static <T> T menu(File dossier, Function<String, InputStream> ressource, String nom,
                              Function<YamlConfiguration, T> lire) throws Exception {
        try (InputStream copie = ressource.apply(nom)) {
            YamlConfiguration menu = new YamlConfiguration();
            menu.load(new File(dossier, nom));
            if (copie != null) {
                menu.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(copie, StandardCharsets.UTF_8)));
            }
            return lire.apply(menu);
        } catch (Exception e) {
            throw new Exception("lecture de " + nom + " impossible, " + e.getMessage(), e);
        }
    }

    private static YamlConfiguration fichierDeJeu(File dossier, String nom) throws ProfilInvalide {
        YamlConfiguration fichier = new YamlConfiguration();
        try {
            fichier.load(new File(dossier, nom));
        } catch (Exception e) {
            String cause = String.valueOf(e.getMessage()).lines().findFirst().orElse("").trim();
            throw ProfilInvalide.duFichier(nom, "le fichier est illisible (" + cause + ")");
        }
        return fichier;
    }

    private static void exiger(boolean present, String fichier, String profil, String raison) throws ProfilInvalide {
        if (!present) {
            throw new ProfilInvalide(profil, raison).dansFichier(fichier);
        }
    }
}
