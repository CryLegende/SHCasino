package org.Cry_Legende.sHCasino;

import org.Cry_Legende.sHCasino.accueil.Accueil;
import org.Cry_Legende.sHCasino.accueil.RegistreAccueil;
import org.Cry_Legende.sHCasino.argent.ArgentVault;
import org.Cry_Legende.sHCasino.argent.Economie;
import org.Cry_Legende.sHCasino.bdc.PontBdc;
import org.Cry_Legende.sHCasino.boutique.Boutique;
import org.Cry_Legende.sHCasino.boutique.LimitesAchats;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.commandes.CommandeAdmin;
import org.Cry_Legende.sHCasino.caisse.Guichet;
import org.Cry_Legende.sHCasino.donnees.BaseDeDonnees;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Identifiants;
import org.Cry_Legende.sHCasino.donnees.Lectures;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.donnees.Recul;
import org.Cry_Legende.sHCasino.donnees.SanteVerrou;
import org.Cry_Legende.sHCasino.donnees.VerrouTables;
import org.Cry_Legende.sHCasino.dialogues.DialogBlindness;
import org.Cry_Legende.sHCasino.dialogues.DialogueChoix;
import org.Cry_Legende.sHCasino.dialogues.DialogueMontant;
import org.Cry_Legende.sHCasino.dialogues.DialogueNom;
import org.Cry_Legende.sHCasino.duel.Duels;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.Cry_Legende.sHCasino.gains.PaiementConnexion;
import org.Cry_Legende.sHCasino.ile.AccesIle;
import org.Cry_Legende.sHCasino.ile.FermetureIle;
import org.Cry_Legende.sHCasino.ile.Role;
import org.Cry_Legende.sHCasino.ile.SuppressionIle;
import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.Cry_Legende.sHCasino.jeux.roulette.ChargeurRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.Cry_Legende.sHCasino.jeux.sous.ChargeurSous;
import org.Cry_Legende.sHCasino.jeux.cascade.ChargeurCascade;
import org.Cry_Legende.sHCasino.jeux.cascade.ProfilCascade;
import org.Cry_Legende.sHCasino.jeux.sous.ProfilSous;
import org.Cry_Legende.sHCasino.jeux.sous.Symbole;
import org.Cry_Legende.sHCasino.machines.Jeu;
import org.Cry_Legende.sHCasino.machines.Jeux;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.machines.Registre;
import org.Cry_Legende.sHCasino.machines.Reglages;
import org.Cry_Legende.sHCasino.menus.ConfigBoutique;
import org.Cry_Legende.sHCasino.menus.ConfigGains;
import org.Cry_Legende.sHCasino.menus.ConfigMenu;
import org.Cry_Legende.sHCasino.menus.ConfigPileOuFace;
import org.Cry_Legende.sHCasino.menus.ConfigTapis;
import org.Cry_Legende.sHCasino.menus.Menu;
import org.Cry_Legende.sHCasino.menus.MenuProprietaire;
import org.Cry_Legende.sHCasino.menus.MenuTapis;
import org.Cry_Legende.sHCasino.menus.Menus;
import org.Cry_Legende.sHCasino.parties.Aiguillage;
import org.Cry_Legende.sHCasino.parties.Confirmations;
import org.Cry_Legende.sHCasino.parties.JeuCascade;
import org.Cry_Legende.sHCasino.parties.JeuMachineASous;
import org.Cry_Legende.sHCasino.parties.JeuPileOuFace;
import org.Cry_Legende.sHCasino.parties.JeuRoulette;
import org.Cry_Legende.sHCasino.parties.ServiceParties;
import org.Cry_Legende.sHCasino.parties.Verrous;
import org.Cry_Legende.sHCasino.rendu.Affichage;
import org.Cry_Legende.sHCasino.rendu.Effets;
import org.Cry_Legende.sHCasino.rendu.Fete;
import org.Cry_Legende.sHCasino.rendu.RenduCascade;
import org.Cry_Legende.sHCasino.rendu.RenduPileOuFace;
import org.Cry_Legende.sHCasino.rendu.RenduRoulette;
import org.Cry_Legende.sHCasino.rendu.Retours;
import org.Cry_Legende.sHCasino.rendu.Sons;
import org.Cry_Legende.sHCasino.rendu.Spectateurs;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.roulette.ToursRoulette;
import org.Cry_Legende.sHCasino.suivi.Gagnants;
import org.Cry_Legende.sHCasino.suivi.Journal;
import org.Cry_Legende.sHCasino.suivi.Reconciliation;
import org.Cry_Legende.sHCasino.suivi.ResumeConnexion;
import org.Cry_Legende.sHCasino.suivi.Suivi;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.logging.Level;

/** Machines à sous et roulettes en décorations, jouées par les visiteurs des îles. */
public final class SHCasino extends JavaPlugin {

    /** Fichiers de contenu livrés dans le jar et copiés au premier démarrage (config.yml l'est par saveDefaultConfig). */
    private static final List<String> FICHIERS = List.of("messages.yml", ChargeurSous.FICHIER, ChargeurRoulette.FICHIER, ChargeurCascade.FICHIER, Modeles.FICHIER,
            MenuProprietaire.FICHIER, MenuTapis.FICHIER, ConfigPileOuFace.FICHIER, ConfigGains.FICHIER, ConfigBoutique.FICHIER);

    /**
     * Temps laissé à l'écrivain pour vider sa file à l'arrêt, avant d'attendre encore le lot en route
     * ({@code Ecrivain.GRACE_ARRET}).
     */
    private static final Duration ATTENTE_ARRET = Duration.ofSeconds(5);

    /**
     * Le plus long arrêt, base bloquée comprise : l'écrivain (5 s plus les 35 s d'attente du lot en route), le verrou des
     * tables rendu (2 s, puis sa connexion est coupée sur un fil à part que l'arrêt n'attend pas) et la fermeture du pool
     * (3 s) font 45 s, sous les 60 s du chien de garde du serveur. Le reste de l'arrêt ne fait aucune requête.
     */
    static final Duration PIRE_ARRET = ATTENTE_ARRET.plus(Ecrivain.GRACE_ARRET).plus(VerrouTables.DELAI_RENDU)
            .plus(BaseDeDonnees.DELAI_FERMETURE);

    private static SHCasino instance;

    private volatile Contenu contenu;
    private Economie economie;
    /** L'argent des joueurs par Vault ; créé au démarrage avec l'économie, avant la base. */
    private ArgentVault argent;
    /** Lance une action plus tard sur le fil du serveur (le planificateur de Bukkit, délai négatif ramené à 0). */
    private final Planificateur planificateur =
            (ticks, action) -> getServer().getScheduler().runTaskLater(this, action, Math.max(0, ticks));
    /**
     * La base, son verrou et l'écrivain : en place dès que la base a répondu (parfois sur un fil à part, au nouvel essai de
     * démarrage), fermés à l'arrêt ; seul pret() les montre.
     */
    private volatile BaseDeDonnees base;
    private volatile VerrouTables verrou;
    private volatile Ecrivain ecrivain;
    /** Le nom de ce serveur dans la base et l'adresse de la base : lus dans config.yml une seule fois, au démarrage. */
    private volatile String serveur;
    private volatile Settings.BaseConfig configBase;
    /**
     * Les cycles d'activation : chaque essai de démarrage n'agit que pour le sien. Un essai qui finit après l'arrêt, ou après
     * un rallumage de la même instance, ne laisse rien d'ouvert et ne touche à rien du nouveau cycle.
     */
    private final Allumages allumages = new Allumages();
    /** Pourquoi le casino n'est pas prêt : démarrage ordinaire, base qui ne répond pas, ou fermé jusqu'au prochain démarrage. */
    private volatile Attente attente = Attente.DEMARRAGE;
    /** Les essais de démarrage ratés de suite, pour attendre plus longtemps à chaque fois ; un seul essai tourne à la fois. */
    private volatile int echecsDemarrage;
    /** Le contrôle du verrou des tables pendant que l'on joue ; créé avec le verrou. */
    private volatile SanteVerrou santeVerrou;
    /** Créés par appliquer(), une fois la base lue, juste avant que pret passe à vrai ; jamais avant. */
    private Caisses caisses;
    private GainsDus gains;
    /** Les machines posées ; publié avec les caisses et les gains dus, avant que pret passe à vrai ; jamais avant. */
    private volatile Registre registre;
    /** Les parties de machine à sous et leurs verrous et clics ; créés par appliquer() avec les caisses, jamais avant. */
    private volatile Verrous verrous;
    private volatile Confirmations confirmations;
    private volatile ServiceParties parties;
    /** La roulette : son jeu (tapis, ce qui se montre d'une manche), créé au démarrage ; ses manches, créées par appliquer(). */
    private volatile JeuRoulette jeuRoulette;
    private volatile ToursRoulette tours;
    /** Le Pile ou Face : son jeu (menus, ce qui se montre d'un duel), créé au démarrage ; ses duels, créés par appliquer(). */
    private volatile JeuPileOuFace jeuPileOuFace;
    private volatile Duels duels;
    /** L'ouverture et la mise des machines, et le guichet de la caisse ; créés par appliquer() avec le reste, jamais avant. */
    private volatile Reglages reglages;
    private volatile Guichet guichet;
    /** Les îles vues par SuperiorSkyblock2 (leur chef, leurs membres, le droit CASINO) ; créé au démarrage, avant la base. */
    private volatile AccesIle acces;
    /** Ce qui se passe quand une île est supprimée ; créé par appliquer() avec le reste, jamais avant. */
    private volatile FermetureIle fermeture;
    /** Les jeux qui ont un moteur, enregistrés au démarrage ; un modèle dont le jeu n'y est pas reste une décoration. */
    private final Jeux jeux = new Jeux();
    /** Sons, textes sous le viseur et fenêtres de dialogue, créés au démarrage une fois la configuration lue, avant la base. */
    private volatile Sons sons;
    private volatile Retours retours;
    /** Qui voit une machine, et ce qu'il en voit par paquets (ses symboles) ; créés au démarrage avec les retours. */
    private volatile Spectateurs spectateurs;
    private volatile Affichage affichage;
    /** La fête des parties gagnées aux machines à sous. */
    private volatile Fete fete;
    /** La bille, l'étiquette et le numéro sorti des roulettes, par les paquets d'{@link #affichage} ; créé juste après lui. */
    private volatile RenduRoulette renduRoulette;
    /** La pièce et l'étiquette des tables de Pile ou Face, dessinées par paquets ; créé au démarrage. */
    private volatile RenduPileOuFace renduPileOuFace;
    /** La bille, l'étiquette et les multiplicateurs des Cascades, dessinés par paquets ; créé au démarrage. */
    private volatile RenduCascade renduCascade;
    /** Sons d'une partie, résultat sous le viseur et fête d'un gros gain ; créé au démarrage avec l'accès aux îles. */
    private volatile Effets effets;
    private DialogBlindness aveuglement;
    private volatile DialogueMontant dialogueMontant;
    private volatile DialogueNom dialogueNom;
    /** La fenêtre de texte à boutons (confirmation d'un achat, explication du casino) ; créée au démarrage. */
    private volatile DialogueChoix dialogueChoix;
    /** La boutique du casino et l'explication d'un nouveau propriétaire ; créées par appliquer() avec le reste, jamais avant. */
    private volatile Boutique boutique;
    private volatile Accueil accueil;
    /** Où va un clic sur un modèle du casino ; créé au démarrage, avant la base. */
    private volatile Aiguillage aiguillage;
    /** Le pont avec BlockDisplayCreator ; null quand BDC n'est pas là (aucune décoration ne devient alors une machine). */
    private volatile PontBdc pont;
    /** Vrai quand la base, les caisses et les gains dus sont en place : aucune partie ne démarre avant. */
    private volatile boolean pret;
    /** Vrai quand le staff a coupé toutes les parties (/shcasino pause) : rien de nouveau ne démarre, ce qui tourne se termine. */
    private final AtomicBoolean pause = new AtomicBoolean();
    private Journal journal;
    private Suivi suivi;
    private Gagnants gagnants;

    public static SHCasino instance() {
        return instance;
    }

    public Settings settings() {
        return this.contenu.settings();
    }

    /**
     * Le nom de ce serveur dans la base : lu dans config.yml au démarrage et jamais relu, pour que toutes les écritures et la
     * lecture des machines se fassent sous le même nom ; un rechargement ne le change pas.
     */
    public String serveur() {
        return this.serveur;
    }

    /** Pourquoi le casino n'est pas prêt, pour dire la vérité à qui se voit refuser quelque chose. */
    public enum Attente {
        /** Le démarrage ordinaire, qui ne dure que quelques secondes. */
        DEMARRAGE,
        /** La base ne répond pas : le démarrage est réessayé en arrière-plan. */
        BASE_INJOIGNABLE,
        /** La base a répondu, mais ses tables servent à un autre serveur ou n'ont pas pu se lire : fermé jusqu'au prochain démarrage. */
        FERME
    }

    /**
     * Pourquoi le casino n'est pas prêt quand {@link #pret()} est faux : {@link Attente#DEMARRAGE} pendant un démarrage
     * ordinaire, {@link Attente#BASE_INJOIGNABLE} quand la base ne répond pas (réessayé), {@link Attente#FERME} quand ses
     * tables servent à un autre serveur ou n'ont pas pu se lire (rien avant le prochain démarrage). Sur n'importe quel fil.
     */
    public Attente attente() {
        return this.attente;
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

    /** Profils de Cascade du fichier jeux/cascade.yml, dans l'ordre où il les écrit. */
    public Map<String, ProfilCascade> profilsCascade() {
        return this.contenu.profilsCascade();
    }

    /** Profils de roulette du fichier jeux/roulette.yml, dans l'ordre où il les écrit. */
    public Map<String, ProfilRoulette> profilsRoulette() {
        return this.contenu.profilsRoulette();
    }

    /** Les modèles BDC qui sont des jeux (modeles.yml), dans l'ordre où il les écrit ; sans danger sur n'importe quel fil. */
    public Map<String, Modele> modeles() {
        return this.contenu.modeles();
    }

    /** Disposition du menu d'une machine pour qui la gère (menus/proprietaire.yml) ; sans danger sur n'importe quel fil. */
    public ConfigMenu menuProprietaire() {
        return this.contenu.menuProprietaire();
    }

    /** Disposition du tapis de mise d'une roulette (menus/tapis.yml) ; sans danger sur n'importe quel fil. */
    public ConfigTapis menuTapis() {
        return this.contenu.tapis();
    }

    /** Disposition des deux menus du Pile ou Face (menus/pile-ou-face.yml) ; sans danger sur n'importe quel fil. */
    /** La disposition de la fiche des gains (menus/gains.yml). */
    public ConfigGains menuGains() {
        return this.contenu.gains();
    }

    /** Disposition du menu de la boutique du casino (menus/boutique.yml) ; sans danger sur n'importe quel fil. */
    public ConfigBoutique menuBoutique() {
        return this.contenu.boutique();
    }

    /** Les 10 derniers gains de chaque machine, depuis le démarrage ; en place dès le démarrage. */
    public Gagnants gagnants() {
        return this.gagnants;
    }

    public ConfigPileOuFace menuPileOuFace() {
        return this.contenu.pileOuFace();
    }

    public Economie economie() {
        return this.economie;
    }

    /** Les sons de config.yml, joués à un joueur seul ; toujours disponible, ne lève jamais. */
    public Sons sons() {
        return this.sons;
    }

    /** Ce que le joueur voit sous son viseur et entend après un clic sur une machine ; toujours disponible. Fil du serveur. */
    public Retours retours() {
        return this.retours;
    }

    /** Les joueurs qui voient une machine ; toujours disponible. Fil du serveur. */
    public Spectateurs spectateurs() {
        return this.spectateurs;
    }

    /** Les symboles des machines, montrés par paquets ; toujours disponible. Fil du serveur, sauf ses écouteurs. */
    public Affichage affichage() {
        return this.affichage;
    }

    /** La bille, l'étiquette et le numéro sorti des roulettes ; toujours disponible. Fil du serveur, sauf ses écouteurs. */
    public RenduPileOuFace renduPileOuFace() {
        return this.renduPileOuFace;
    }

    public RenduRoulette renduRoulette() {
        return this.renduRoulette;
    }

    /** La bille, l'étiquette et les multiplicateurs des Cascades ; toujours disponible. Fil du serveur, sauf ses écouteurs. */
    public RenduCascade renduCascade() {
        return this.renduCascade;
    }

    /**
     * Server thread: slot labels and roulette labels of the island re-read (owner deposit/withdrawal, end of a spin, chips).
     * Les étiquettes des roulettes se relisent même si celles des machines à sous lèvent.
     */
    public void caisseChangee(UUID ile) {
        FilPrincipal.verifier("étiquettes d'une île");
        try {
            this.affichage.caisseChangee(ile);
        } finally {
            try {
                this.renduRoulette.caisseChangee(ile);
            } finally {
                this.renduCascade.caisseChangee(ile);
            }
        }
    }

    /** Les sons d'une partie, son résultat sous le viseur et la fête d'un gros gain ; toujours disponible. Fil du serveur. */
    public Effets effets() {
        return this.effets;
    }

    /** La fête des parties gagnées aux machines à sous ; toujours disponible. Fil du serveur. */
    public Fete fete() {
        return this.fete;
    }

    /** La fenêtre de dialogue de la caisse ; toujours disponible. Fil du serveur. */
    public DialogueMontant dialogueMontant() {
        return this.dialogueMontant;
    }

    /** La fenêtre du nom d'une machine. */
    public DialogueNom dialogueNom() {
        return this.dialogueNom;
    }

    /** La fenêtre de texte à boutons (confirmation d'un achat, explication du casino) ; toujours disponible. Fil du serveur. */
    public DialogueChoix dialogueChoix() {
        return this.dialogueChoix;
    }

    /** La boutique du casino. Valable seulement quand pret() est vrai, null avant ; fil du serveur. */
    public Boutique boutique() {
        return this.pret ? this.boutique : null;
    }

    /** L'explication du casino et sa ligne de bienvenue. Valable seulement quand pret() est vrai, null avant ; fil du serveur. */
    public Accueil accueil() {
        return this.pret ? this.accueil : null;
    }

    /** Où va un clic sur un modèle du casino ; toujours disponible. Fil du serveur. */
    public Aiguillage aiguillage() {
        return this.aiguillage;
    }

    /** Le pont avec BlockDisplayCreator ; null quand BDC n'est pas là (aucun clic sur un modèle n'arrive alors). */
    public PontBdc pont() {
        return this.pont;
    }

    /**
     * L'argent des joueurs (leur compte Vault, en centimes) ; ne s'utilise que sur le fil du serveur. En place dès le
     * démarrage, même si le casino n'est pas encore prêt : sans économie, tous ses échanges sont refusés.
     */
    public ArgentVault argent() {
        return this.argent;
    }

    /** Lance une action plus tard sur le fil du serveur ; toujours disponible. */
    public Planificateur planificateur() {
        return this.planificateur;
    }

    /** La base (lectures des statistiques) ; null tant que pret() est faux. */
    public BaseDeDonnees base() {
        return this.pret ? this.base : null;
    }

    /** La file d'écriture en base ; null tant que pret() est faux. */
    public Ecrivain ecrivain() {
        return this.pret ? this.ecrivain : null;
    }

    /** Les caisses des îles, chargées une fois ; ne se touche que sur le fil du serveur ; null tant que pret() est faux. */
    public Caisses caisses() {
        return this.pret ? this.caisses : null;
    }

    /** Les gains dus, chargés une fois ; ne se touche que sur le fil du serveur ; null tant que pret() est faux. */
    public GainsDus gains() {
        return this.pret ? this.gains : null;
    }

    /**
     * Les machines posées. Valable seulement quand pret() est vrai, null avant. Se lit sur n'importe quel fil ; ajouter et
     * retirer une machine ne se fait que sur le fil du serveur.
     */
    public Registre registre() {
        return this.pret ? this.registre : null;
    }

    /** Une partie à la fois par machine et par joueur. Valable seulement quand pret() est vrai, null avant ; fil du serveur. */
    public Verrous verrous() {
        return this.pret ? this.verrous : null;
    }

    /**
     * Les clics maintenus et les premiers clics à confirmer, par joueur et par machine. Valable seulement quand pret() est
     * vrai, null avant ; fil du serveur.
     */
    public Confirmations confirmations() {
        return this.pret ? this.confirmations : null;
    }

    /** Les parties de machine à sous. Valable seulement quand pret() est vrai, null avant ; fil du serveur. */
    public ServiceParties parties() {
        return this.pret ? this.parties : null;
    }

    /** Les manches de roulette de toutes les tables. Valable seulement quand pret() est vrai, null avant ; fil du serveur. */
    public ToursRoulette tours() {
        return this.pret ? this.tours : null;
    }

    /** Les duels de Pile ou Face de toutes les tables. Valable seulement quand pret() est vrai, null avant ; fil du serveur. */
    public Duels duels() {
        return this.pret ? this.duels : null;
    }

    /** Le jeu du Pile ou Face, créé au démarrage. */
    public JeuPileOuFace jeuPileOuFace() {
        return this.jeuPileOuFace;
    }

    /**
     * L'ouverture, la fermeture et la mise des machines d'un propriétaire. Valable seulement quand pret() est vrai, null
     * avant ; fil du serveur. Qui a le droit de les régler se vérifie avant de l'appeler.
     */
    public Reglages reglages() {
        return this.pret ? this.reglages : null;
    }

    /**
     * Dépôt et retrait dans la caisse d'une île. Valable seulement quand pret() est vrai, null avant ; fil du serveur. Qui a le
     * droit d'y toucher se vérifie avant de l'appeler.
     */
    public Guichet guichet() {
        return this.pret ? this.guichet : null;
    }

    /**
     * Vrai quand une partie (ou un mouvement de caisse) peut s'écrire : casino prêt, écriture pas en échec, rien n'attend
     * depuis plus de base.refus-apres-secondes, et verrou des tables toujours tenu. Chaque demande peut lancer un contrôle
     * du verrou (au plus un par base.verification-verrou-secondes, sur un autre fil, sans l'attendre) : son résultat sert aux demandes suivantes.
     */
    public boolean ecritureSaine() {
        Ecrivain e = this.ecrivain;
        SanteVerrou sante = this.santeVerrou;
        if (!this.pret || e == null || sante == null) {
            return false;
        }
        boolean verrouTenu = sante.sain();
        return verrouTenu && !e.enEchec()
                && e.ageAttenteMax().compareTo(Duration.ofSeconds(settings().refusBaseSecondes())) <= 0;
    }

    /**
     * Les îles : l'île d'un lieu, et ce qu'un joueur y est. En place dès le démarrage, même si le casino n'est pas encore
     * prêt ; sans SuperiorSkyblock2 il ne connaît aucune île. Fil du serveur.
     */
    public AccesIle acces() {
        return this.acces;
    }

    /**
     * La fermeture d'une île supprimée : ses machines partent, sa caisse revient à son chef. Valable seulement quand pret()
     * est vrai, null avant ; fil du serveur.
     */
    public FermetureIle fermeture() {
        return this.pret ? this.fermeture : null;
    }

    /** Les jeux qui ont un moteur ; toujours disponible, sur n'importe quel fil. */
    public Jeux jeux() {
        return this.jeux;
    }

    /**
     * Vrai quand les caisses et les gains dus sont chargés et que les joueurs déjà en ligne ont été payés de ce qu'on leur
     * devait ; faux avant, sans base, si la lecture a échoué, et dès le début de l'arrêt. C'est le seul feu vert : une
     * partie ne démarre jamais avant, et base(), ecrivain(), caisses(), gains(), registre(), verrous(), confirmations(),
     * parties(), tours(), reglages() et guichet() restent null tant qu'il est faux.
     */
    public boolean pret() {
        return this.pret;
    }

    /** Le journal des parties et de la caisse (SHLogs, ou la console sans lui) ; en place dès le démarrage, sur tout fil. */
    public Journal journal() {
        return this.journal;
    }

    /** Vrai quand le staff a coupé les parties ; n'existe qu'en mémoire, un redémarrage rouvre. */
    public boolean enPause() {
        return this.pause.get();
    }

    /** Coupe ou rouvre les parties ; rend vrai quand cela a changé quelque chose. */
    public boolean pause(boolean coupee) {
        return this.pause.getAndSet(coupee) != coupee;
    }

    /** Le droit d'île CASINO doit exister avant que SuperiorSkyblock2 lise les droits de ses îles. */
    @Override
    public void onLoad() {
        AccesIle.enregistrerPrivilege(getLogger());
    }

    @Override
    public void onEnable() {
        // la même instance peut être arrêtée puis rallumée (gestionnaire de plugins) : elle repart comme au premier démarrage,
        // et un essai de démarrage du cycle d'avant qui finirait maintenant ne touche à rien de celui-ci
        int cycle = this.allumages.allumer();
        this.echecsDemarrage = 0;
        this.attente = Attente.DEMARRAGE;
        instance = this;
        this.pause.set(false);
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
        // lus une fois : un rechargement ne change ni le nom du serveur, ni l'adresse de la base
        this.serveur = settings().serveur();
        this.configBase = settings().base();
        this.journal = new Journal(Journal.shLogs(this), getLogger()::info);
        this.suivi = new Suivi(this.journal, this::messages, id -> {
            String nom = getServer().getOfflinePlayer(id).getName();
            return nom == null ? id.toString() : nom;
        });
        this.gagnants = new Gagnants(id -> getServer().getOfflinePlayer(id).getName());
        getServer().getPluginManager().registerEvents(new ResumeConnexion(this), this);
        this.sons = new Sons(this::settings, (nom, cle) -> getLogger().warning(messages().brut("console.son-inconnu",
                Map.of("nom", nom, "son", cle))));
        this.retours = new Retours(this::messages, this.sons, System::currentTimeMillis, () -> settings().refusIntervalleMs());
        this.spectateurs = new Spectateurs(getServer());
        this.affichage = new Affichage(this, this.spectateurs);
        getServer().getPluginManager().registerEvents(this.affichage, this);
        this.fete = new Fete(this, this.spectateurs, this.affichage);
        this.renduRoulette = new RenduRoulette(this, this.spectateurs, this.affichage);
        getServer().getPluginManager().registerEvents(this.renduRoulette, this);
        this.renduPileOuFace = new RenduPileOuFace(this, this.spectateurs, this.affichage);
        getServer().getPluginManager().registerEvents(this.renduPileOuFace, this);
        this.renduCascade = new RenduCascade(this, this.spectateurs, this.affichage);
        getServer().getPluginManager().registerEvents(this.renduCascade, this);
        // l'aveuglement enregistre lui-même ses écouteurs
        this.aveuglement = new DialogBlindness(this, settings().aveuglerPendantDialogues());
        this.dialogueMontant = new DialogueMontant(this.aveuglement, this::messages, this::surLeFilDuServeur);
        getServer().getPluginManager().registerEvents(this.dialogueMontant, this);
        this.dialogueNom = new DialogueNom(this.aveuglement, this::messages, this::surLeFilDuServeur);
        getServer().getPluginManager().registerEvents(this.dialogueNom, this);
        this.dialogueChoix = new DialogueChoix(this.aveuglement, this::messages, this::surLeFilDuServeur);
        getServer().getPluginManager().registerEvents(this.dialogueChoix, this);
        getServer().getPluginManager().registerEvents(new Menus(), this);
        this.economie = Economie.depuis(getServer());
        getLogger().info(messages().brut(this.economie.disponible() ? "console.economie" : "console.economie-absente", Map.of()));
        this.argent = new ArgentVault(this.economie, getServer()::getOfflinePlayer, id -> getServer().getPlayer(id) != null);
        this.acces = new AccesIle(getServer(), getLogger()::warning);
        this.effets = new Effets(this, this.spectateurs);
        if (this.acces.disponible()) {
            getServer().getPluginManager().registerEvents(new SuppressionIle(this), this);
        }
        // les joueurs déjà en ligne sont payés par appliquer() ; ceux qui arrivent ensuite, par cet écouteur
        getServer().getPluginManager().registerEvents(new PaiementConnexion(this::pret, this::gains, this.planificateur,
                () -> settings().delaiGainsDusTicks(), getLogger()::warning), this);
        this.jeux.enregistrer(new JeuMachineASous(this));
        this.jeuRoulette = new JeuRoulette(this);
        this.jeux.enregistrer(this.jeuRoulette);
        this.jeuPileOuFace = new JeuPileOuFace(this);
        this.jeux.enregistrer(this.jeuPileOuFace);
        this.jeux.enregistrer(new JeuCascade(this));
        this.aiguillage = new Aiguillage(this);
        getServer().getPluginManager().registerEvents(this.aiguillage, this);
        if (getServer().getPluginManager().isPluginEnabled("BlockDisplayCreator")) {
            this.pont = new PontBdc(this);
            getServer().getPluginManager().registerEvents(this.pont, this);
        } else {
            getLogger().warning(messages().brut("console.bdc-absent", Map.of()));
        }
        PluginCommand admin = getCommand("shcasino");
        if (admin != null) {
            CommandeAdmin commande = new CommandeAdmin(this);
            admin.setExecutor(commande);
            admin.setTabCompleter(commande);
        }
        demarrerBase(cycle);
    }

    @Override
    public void onDisable() {
        this.allumages.eteindre();
        this.pret = false;
        try {
            try {
                // d'abord les manches de roulette en cours de mises : chaque jeton est rendu, la suppression de sa ligne part dans
                // l'écrivain, qui l'écrit en se vidant plus bas puis verse l'argent sur ce fil (une manche déjà tirée garde ses
                // gains dus en base, payés à la connexion)
                ToursRoulette roulette = this.tours;
                if (roulette != null) {
                    roulette.arreter();
                }
            } finally {
                // puis les duels de Pile ou Face ouverts : leur mise tenue est rendue de même (un duel déjà accepté garde son gain
                // dû en base, payé à la connexion)
                Duels ouverts = this.duels;
                if (ouverts != null) {
                    ouverts.arreter();
                }
            }
        } finally {
            try {
                // aucun menu ne reste ouvert sans le plugin pour annuler les clics : ses objets ne se prendraient plus
                fermerLesMenus();
            } finally {
                try {
                    try {
                        // les bandeaux et les pièces des fêtes partent de chez les joueurs, puis les symboles des machines : un
                        // plugin rechargé les renvoie sous d'autres numéros (null si onEnable s'est arrêté avant de les créer)
                        try {
                            if (this.fete != null) {
                                this.fete.arreter();
                            }
                        } finally {
                            if (this.affichage != null) {
                                this.affichage.arreter();
                            }
                        }
                    } finally {
                        try {
                            // la bille, l'étiquette et le numéro des roulettes aussi, et la bille qui roulait s'arrête
                            if (this.renduRoulette != null) {
                                this.renduRoulette.arreter();
                            }
                        } finally {
                            try {
                                // la pièce et l'étiquette des tables de Pile ou Face aussi, et la pièce qui volait s'arrête
                                if (this.renduPileOuFace != null) {
                                    this.renduPileOuFace.arreter();
                                }
                            } finally {
                                // la bille, l'étiquette et les multiplicateurs des Cascades aussi, et la bille qui tombait s'arrête
                                if (this.renduCascade != null) {
                                    this.renduCascade.arreter();
                                }
                            }
                        }
                    }
                } finally {
                    try {
                        // les joueurs aveuglés par une fenêtre ouverte retrouvent la vue (null si onEnable s'est arrêté avant
                        // de le créer)
                        if (this.aveuglement != null) {
                            this.aveuglement.shutdown();
                        }
                    } finally {
                        try {
                            Ecrivain ecrivain = this.ecrivain;
                            if (ecrivain != null) {
                                ecrivain.vider(ATTENTE_ARRET);
                            }
                        } finally {
                            try {
                                rendreLeVerrou();
                            } finally {
                                try {
                                    fermerLaBase();
                                } finally {
                                    // la même instance rallumée réenregistre ses jeux comme au premier démarrage
                                    this.jeux.vider();
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /**
     * Rend le verrou des tables, sans attendre MariaDB plus que son délai : si elle ne répond pas, la connexion est coupée et
     * MariaDB rend le verrou à la fin de la session.
     */
    private void rendreLeVerrou() {
        VerrouTables pris = this.verrou;
        if (pris != null && !pris.fermer(VerrouTables.DELAI_RENDU)) {
            getLogger().warning("verrou " + pris.nom() + " des tables pas rendu en " + VerrouTables.DELAI_RENDU.toSeconds()
                    + " s, la base ne répond pas : sa connexion est coupée, MariaDB le rend à la fin de la session");
        }
    }

    /** Ferme le pool, sans attendre plus que son délai ; il finit seul, en arrière-plan, s'il traîne. */
    private void fermerLaBase() {
        BaseDeDonnees ouverte = this.base;
        if (ouverte != null && !ouverte.fermer(BaseDeDonnees.DELAI_FERMETURE)) {
            getLogger().warning("pool de la base pas fermé en " + BaseDeDonnees.DELAI_FERMETURE.toSeconds()
                    + " s, la base ne répond pas : l'arrêt continue sans l'attendre");
        }
    }

    /** Ferme chez chaque joueur en ligne le menu du plugin qu'il a ouvert ; un joueur dont la fermeture lève n'arrête pas les autres. */
    private void fermerLesMenus() {
        for (Player joueur : getServer().getOnlinePlayers()) {
            try {
                if (joueur.getOpenInventory().getTopInventory().getHolder(false) instanceof Menu) {
                    joueur.closeInventory();
                }
            } catch (RuntimeException e) {
                getLogger().log(Level.WARNING, "menu de " + joueur.getName() + " pas fermé à l'arrêt", e);
            }
        }
    }

    /**
     * Relit config.yml, messages.yml, les deux fichiers de jeu et modeles.yml, la copie du jar servant de valeurs par
     * défaut. Rien n'est échangé tant que tout n'est pas lu : un fichier illisible lève une exception qui le nomme, un
     * profil de jeu ou un modèle refusé lève {@link ProfilInvalide} qui nomme le fichier et le profil ou le modèle, et la
     * configuration en place reste alors active. Le nom du serveur (serveur) et la section base-de-donnees ne se lisent
     * qu'au démarrage.
     */
    public void recharger() throws Exception {
        this.contenu = Rechargeur.construire(getDataFolder(), this::getResource, this.serveur, this.configBase).contenu();
    }

    /**
     * Recharge pour quelqu'un du staff : même chose que {@link #recharger()}, mais l'erreur ne se lève pas, elle part à la
     * console et, par messages.yml, à celui qui a demandé. Rend vrai si la nouvelle configuration est en place.
     */
    public boolean recharger(CommandSender demandeur) {
        Rechargeur.Bilan bilan;
        try {
            bilan = Rechargeur.construire(getDataFolder(), this::getResource, this.serveur, this.configBase);
        } catch (Exception e) {
            String detail = detail(e);
            getLogger().warning(detail + " La configuration en place reste active.");
            if (!(demandeur instanceof ConsoleCommandSender)) {
                messages().envoyer(demandeur, "erreur.rechargement-refuse", Map.of("detail", detail));
            }
            return false;
        }
        // tout est lu et valide : l'ensemble neuf prend la place de l'ancien d'un seul coup
        this.contenu = bilan.contenu();
        redessinerMenusOuverts();
        DialogBlindness aveugle = this.aveuglement;
        if (aveugle != null) {
            aveugle.setEnabled(settings().aveuglerPendantDialogues());
        }
        messages().envoyer(demandeur, "succes.recharge");
        if (!bilan.redemarrage().isEmpty()) {
            messages().envoyer(demandeur, "alerte.recharge-redemarrage", Map.of("cles", String.join(", ", bilan.redemarrage())));
        }
        return true;
    }

    /**
     * Après un rechargement réussi, sur le fil du serveur : les tapis et les menus de Pile ou Face ouverts se redessinent aux
     * réglages relus (profils, mises, commissions), et la première mise qui suit est refusée une fois. Une erreur n'arrête pas
     * le rechargement, qui est fait.
     */
    private void redessinerMenusOuverts() {
        surLeFilDuServeur(() -> {
            try {
                JeuRoulette roulette = this.jeuRoulette;
                if (roulette != null) {
                    roulette.redessinerTousLesTapis();
                }
                JeuPileOuFace pileOuFace = this.jeuPileOuFace;
                if (pileOuFace != null) {
                    pileOuFace.redessinerTout();
                }
            } catch (RuntimeException e) {
                getLogger().log(Level.WARNING, "tapis et menus ouverts pas redessinés après le rechargement", e);
            }
        });
    }

    /**
     * Ouvre la base, prend le verrou de ses tables et crée les tables (sur le fil du serveur au démarrage), met l'écrivain
     * en route, puis lit les caisses et les gains dus sur un autre fil. Si la base ne répond pas, le plugin reste allumé,
     * {@link #pret()} reste faux et le démarrage est réessayé en arrière-plan, de plus en plus lentement jusqu'à un plafond
     * ({@link #echecDeBase}). Si un autre serveur tient déjà ces tables, rien n'est réessayé. Chaque essai appartient au
     * cycle d'activation qui l'a lancé ({@link Allumages}).
     */
    private void demarrerBase(int cycle) {
        essayerDemarrage(cycle);
    }

    /**
     * Un essai de démarrage de la base, sur le fil qui l'appelle (celui du serveur au démarrage, un fil à part ensuite). Une
     * base qui ne répond pas prépare l'essai suivant. Ce qu'il a ouvert ne prend sa place que si son cycle est toujours en
     * cours, d'un bloc avec l'arrêt : l'arrêt qui suit le voit et le ferme. Un essai d'un cycle fini (plugin arrêté, ou
     * rallumé depuis) referme ce qu'il a ouvert et ne fait rien d'autre.
     */
    private void essayerDemarrage(int cycle) {
        Settings.BaseConfig config = this.configBase;
        BaseDeDonnees ouverte = null;
        VerrouTables pris = null;
        try {
            ouverte = BaseDeDonnees.ouvrir(config);
            pris = ouverte.verrouiller(VerrouTables.nom(config.prefixe(), config.nom()));
            ouverte.creerTables();
        } catch (VerrouTables.Occupe occupe) {
            ouverte.close();
            this.allumages.pourLeCycle(cycle, () -> {
                this.attente = Attente.FERME;
                getLogger().severe(messages().brut("console.base-occupee", Map.of("tables", config.prefixe(), "base", config.nom(),
                        "verrou", occupe.verrou(), "connexion", occupe.detenteur() == null ? "inconnue" : occupe.detenteur().toString())));
                // la base a répondu : « base : non » serait faux
                getLogger().info(messages().brut("console.pret-ferme", Map.of()));
            });
            return;
        } catch (Exception | LinkageError e) {
            if (pris != null) {
                pris.close();
            }
            if (ouverte != null) {
                ouverte.close();
            }
            echecDeBase(cycle, e);
            return;
        }
        String nomVerrou = pris.nom();
        // les lignes ne se disent que pendant le jeu : un contrôle qui croise l'arrêt (verrou rendu) ne dit rien
        // horloge qui ne recule pas, intervalle relu à chaque demande : base.verification-verrou-secondes suit les rechargements
        SanteVerrou sante = new SanteVerrou(pris, SanteVerrou::maintenantMs,
                tache -> getServer().getScheduler().runTaskAsynchronously(this, tache),
                () -> Duration.ofSeconds(settings().verificationVerrouSecondes()).toMillis(),
                () -> {
                    if (this.pret) {
                        getLogger().severe(messages().brut("console.verrou-perdu", Map.of("verrou", nomVerrou)));
                    }
                },
                () -> {
                    if (this.pret) {
                        getLogger().info(messages().brut("console.verrou-repris", Map.of("verrou", nomVerrou)));
                    }
                });
        Ecrivain ecrire = new Ecrivain(ouverte.cible(), tache -> getServer().getScheduler().runTask(this, tache),
                getLogger()::warning);
        ecrire.observer(op -> {
            this.suivi.accept(op);
            this.gagnants.accept(op);
        });
        BaseDeDonnees base = ouverte;
        VerrouTables verrou = pris;
        if (!this.allumages.pourLeCycle(cycle, () -> mettreEnPlace(cycle, base, verrou, sante, ecrire))) {
            // le plugin s'est arrêté pendant l'essai, ou a été rallumé depuis : l'arrêt n'a pas vu ce qui vient de s'ouvrir,
            // et le nouveau cycle a ses propres essais
            pris.close();
            ouverte.close();
        }
    }

    /**
     * Pour le cycle en cours, sans arrêt possible pendant : la base, son verrou et l'écrivain prennent leur place, l'écrivain
     * se met en route, puis les caisses et les gains dus se lisent sur un autre fil.
     */
    private void mettreEnPlace(int cycle, BaseDeDonnees ouverte, VerrouTables pris, SanteVerrou sante, Ecrivain ecrire) {
        this.base = ouverte;
        this.verrou = pris;
        this.santeVerrou = sante;
        this.ecrivain = ecrire;
        ecrire.demarrer();
        if (this.echecsDemarrage > 0) {
            getLogger().info(messages().brut("console.base-revenue", Map.of("essais", String.valueOf(this.echecsDemarrage + 1))));
        }
        this.echecsDemarrage = 0;
        this.attente = Attente.DEMARRAGE;
        Lectures lectures = new Lectures(ouverte);
        try {
            getServer().getScheduler().runTaskAsynchronously(this, () -> lire(cycle, lectures));
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête : l'arrêt ferme ce qui vient de s'ouvrir
        }
    }

    /**
     * La base ne répond pas au démarrage : le casino reste fermé, l'échec est dit à la console (en entier la première fois, en
     * une ligne ensuite) et un nouvel essai est lancé en arrière-plan après {@code base.reessai-secondes}, doublé à chaque
     * échec jusqu'à {@code base.reessai-plafond-secondes}. Un seul essai à la fois, chacun lancé une seule fois par le
     * précédent : aucune tâche qui se répète, aucune attente active, et plus rien une fois démarré. L'échec d'un essai d'un
     * cycle fini ne dit rien et ne relance rien.
     */
    private void echecDeBase(int cycle, Throwable e) {
        this.allumages.pourLeCycle(cycle, () -> {
            this.attente = Attente.BASE_INJOIGNABLE;
            int echecs = this.echecsDemarrage + 1;
            this.echecsDemarrage = echecs;
            Duration delai = Recul.delai(echecs, Duration.ofSeconds(settings().reessaiBaseSecondes()),
                    Duration.ofSeconds(settings().reessaiBasePlafondSecondes()));
            Map<String, String> valeurs = Map.of("detail", cause(e), "essai", String.valueOf(echecs),
                    "secondes", String.valueOf(delai.toSeconds()));
            if (echecs == 1) {
                getLogger().severe(messages().brut("console.base-impossible", valeurs));
                getLogger().info(messages().brut("console.pret-sans-base", Map.of()));
            } else {
                getLogger().warning(messages().brut("console.base-toujours-impossible", valeurs));
            }
            try {
                getServer().getScheduler().runTaskLaterAsynchronously(this, () -> nouvelEssai(cycle),
                        Math.max(1, delai.toMillis() / 50));
            } catch (IllegalPluginAccessException arret) {
                // le plugin s'arrête : plus d'essai
            }
        });
    }

    /** Fil à part, une fois par échec : un nouvel essai de démarrage, sauf si son cycle est fini ou le casino déjà prêt. */
    private void nouvelEssai(int cycle) {
        if (!this.allumages.enCours(cycle) || this.pret) {
            return;
        }
        essayerDemarrage(cycle);
    }

    /**
     * Fil à part : la base se lit ici (Lectures attend sa réponse), le résultat est donné au fil du serveur. Les numéros
     * des nouvelles lignes partent au-dessus du plus grand déjà écrit, avant que quoi que ce soit n'en demande un. La lecture
     * d'un cycle fini ne dit rien et ne met rien en place.
     */
    private void lire(int cycle, Lectures lectures) {
        Map<UUID, Long> soldes;
        List<Lectures.GainDuLu> dus;
        List<Operation.MachineEcrite> machines;
        Map<UUID, UUID> chefs;
        List<Operation.AchatBoutique> achats;
        Set<UUID> accueilVus;
        try {
            Identifiants.auDessusDe(lectures.plusGrandNumero());
            machines = lectures.machines(this.serveur);
            soldes = lectures.caisses();
            dus = lectures.gainsDus();
            chefs = lectures.derniersChefsDeCaisse();
            achats = lectures.achats(System.currentTimeMillis() - LimitesAchats.DUREE_MAX_MS);
            accueilVus = lectures.accueilVus();
        } catch (SQLException | RuntimeException e) {
            this.allumages.pourLeCycle(cycle, () -> {
                this.attente = Attente.FERME;
                getLogger().severe(messages().brut("console.lecture-impossible", Map.of("detail", cause(e))));
            });
            return;
        }
        try {
            getServer().getScheduler().runTask(this, () -> appliquer(cycle, soldes, dus, machines, chefs, achats, accueilVus));
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête avant la fin de la lecture : il n'y a plus rien à mettre en place
        }
    }

    /**
     * Fil du serveur : le registre des machines, des caisses et des gains dus neufs sont créés et chargés une fois, ils
     * prennent leur place avec les parties de machine à sous, les joueurs déjà en ligne sont payés, puis le jeu s'ouvre.
     * Une lecture refusée ne met rien en place ; une machine illisible est ignorée, avec une ligne à la console. Rien pour
     * une lecture d'un cycle fini (le plugin s'est arrêté, ou a été rallumé depuis).
     */
    private void appliquer(int cycle, Map<UUID, Long> soldes, List<Lectures.GainDuLu> dus, List<Operation.MachineEcrite> machines,
                           Map<UUID, UUID> chefs, List<Operation.AchatBoutique> achats, Set<UUID> accueilVus) {
        if (!this.allumages.enCours(cycle)) {
            return;
        }
        Caisses lues = new Caisses();
        GainsDus aPayer = new GainsDus(this.ecrivain, this.argent, System::currentTimeMillis, getLogger()::info);
        aPayer.versements(this.suivi::versement);
        try {
            lues.charger(soldes);
            aPayer.charger(dus);
        } catch (RuntimeException e) {
            this.attente = Attente.FERME;
            getLogger().severe(messages().brut("console.lecture-impossible", Map.of("detail", cause(e))));
            return;
        }
        Registre posees = machinesLues(machines);
        Verrous tours = new Verrous();
        Confirmations clics = new Confirmations(System::currentTimeMillis);
        ServiceParties service = new ServiceParties(lues, this.argent, aPayer, this.ecrivain, tours, clics, this.planificateur,
                Tirage.securise(), System::currentTimeMillis, this::ecritureSaine, this.serveur, getLogger()::warning);
        ToursRoulette manches = new ToursRoulette(lues, this.argent, aPayer, this.planificateur, Tirage.securise(),
                System::currentTimeMillis, this::ecritureSaine, this.serveur, this.jeuRoulette, getLogger()::warning);
        Duels paires = new Duels(lues, this.argent, aPayer, this.planificateur, Tirage.securise(), System::currentTimeMillis,
                this::ecritureSaine, this::visiteur, this.jeuPileOuFace, getLogger()::warning);
        service.pause(this::enPause);
        manches.pause(this::enPause);
        paires.pause(this::enPause);
        this.caisses = lues;
        this.gains = aPayer;
        this.registre = posees;
        this.verrous = tours;
        this.confirmations = clics;
        this.parties = service;
        this.tours = manches;
        this.duels = paires;
        this.reglages = new Reglages(posees, this.ecrivain, this.serveur, this::apresReglage);
        this.guichet = new Guichet(lues, this.argent, aPayer, this.ecrivain, System::currentTimeMillis, this::ecritureSaine,
                ile -> !posees.deLIle(ile).isEmpty(), getLogger()::warning,
                ile -> this.acces.chefDe(ile).orElse(null));
        this.fermeture = new FermetureIle(posees, lues, aPayer, this.ecrivain, this::avantRetrait, System::currentTimeMillis,
                getLogger()::warning);
        LimitesAchats limites = new LimitesAchats();
        limites.charger(achats);
        this.boutique = new Boutique(() -> settings().boutique(), modele -> modeles().containsKey(modele), this.argent,
                commande -> getServer().dispatchCommand(getServer().getConsoleSender(), commande), this.planificateur,
                System::currentTimeMillis, this::ecritureSaine, this.ecrivain, limites, getLogger()::warning);
        RegistreAccueil vus = new RegistreAccueil(this.ecrivain, System::currentTimeMillis, getLogger()::warning);
        vus.charger(accueilVus);
        this.accueil = new Accueil(this, vus);
        for (Player joueur : getServer().getOnlinePlayers()) {
            try {
                aPayer.connexion(joueur.getUniqueId());
            } catch (RuntimeException e) {
                getLogger().warning("gains dus de " + joueur.getName() + " pas payés à la mise en route (" + e + ")");
            }
        }
        this.pret = true;
        reconcilierPlusTard(cycle, chefs);
        getLogger().info(messages().brut("console.pret", Map.of("machines", String.valueOf(posees.toutes().size()),
                "caisses", String.valueOf(lues.toutes().size()), "gains", String.valueOf(aPayer.enAttente()))));
        if (this.pont != null) {
            // les chunks déjà chargés n'auront pas de ChunkLoadEvent : une machine dont le bloc a disparu part ici
            try {
                this.pont.verifierChunksCharges();
            } catch (RuntimeException e) {
                getLogger().log(Level.WARNING, "machines des chunks déjà chargés pas vérifiées au démarrage", e);
            }
        }
        try {
            this.affichage.demarrer();
        } catch (RuntimeException e) {
            getLogger().log(Level.WARNING, "symboles des machines pas dessinés au démarrage", e);
        }
        try {
            this.renduRoulette.demarrer();
        } catch (RuntimeException e) {
            getLogger().log(Level.WARNING, "roulettes pas dessinées au démarrage", e);
        }
        try {
            this.renduPileOuFace.demarrer();
        } catch (RuntimeException e) {
            getLogger().log(Level.WARNING, "tables de Pile ou Face pas dessinées au démarrage", e);
        }
        try {
            this.renduCascade.demarrer();
        } catch (RuntimeException e) {
            getLogger().log(Level.WARNING, "Cascades pas dessinées au démarrage", e);
        }
    }

    /**
     * Une fois SuperiorSkyblock2 sûrement prêt, les îles qu'il ne connaît plus rendent leur caisse
     * ({@link Reconciliation}). Rien n'est fait sans SuperiorSkyblock2, tant qu'il n'a chargé aucune île (il charge encore :
     * toutes les îles passeraient pour supprimées) ou si config.yml l'éteint. Un cycle fini ne fait rien.
     */
    private void reconcilierPlusTard(int cycle, Map<UUID, UUID> chefs) {
        if (!settings().reconciliation() || !this.acces.disponible()) {
            return;
        }
        try {
            this.planificateur.apres(Math.max(0, settings().delaiReconciliationTicks()), () -> reconcilier(cycle, chefs));
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête : la prochaine mise en route recommence
        }
    }

    private void reconcilier(int cycle, Map<UUID, UUID> chefs) {
        if (!this.allumages.enCours(cycle) || !this.pret || this.acces.ilesConnues() == 0) {
            return;
        }
        try {
            Reconciliation.Bilan bilan = Reconciliation.lancer(this.caisses, this.registre, this.fermeture, this.acces::ileExiste,
                    chefs, new Reconciliation.Rapport() {
                        @Override
                        public void rendue(UUID ile, UUID chef, int machines, long montant) {
                            journal().caisse(messages().brut("journal.reconciliation", Map.of("ile", ile.toString(),
                                    "chef", chef == null ? "personne" : chef.toString(), "machines", String.valueOf(machines),
                                    "montant", Prix.ecrire(montant))));
                        }

                        @Override
                        public void sansChef(UUID ile, long montant) {
                            journal().caisse(messages().brut("journal.reconciliation-sans-chef",
                                    Map.of("ile", ile.toString(), "montant", Prix.ecrire(montant))));
                            getLogger().warning(messages().brut("journal.reconciliation-sans-chef",
                                    Map.of("ile", ile.toString(), "montant", Prix.ecrire(montant))));
                        }
                    });
            if (bilan.fermees() > 0 || bilan.sansChef() > 0) {
                getLogger().info(messages().brut("console.reconciliation", Map.of("fermees", String.valueOf(bilan.fermees()),
                        "sans-chef", String.valueOf(bilan.sansChef()), "montant", Prix.ecrire(bilan.rendu()))));
            }
        } catch (RuntimeException e) {
            getLogger().log(Level.WARNING, "remise en ordre des caisses des îles disparues interrompue", e);
        }
    }

    /**
     * Le registre des machines lues en base. Une ligne illisible (sans île, mise nulle…) est ignorée, une ligne par machine
     * à la console : les autres machines se chargent. Par prudence, une ligne dont le bloc est déjà pris par une machine lue
     * avant elle l'est aussi ; la base a une clé unique sur le bloc, donc cela ne devrait pas arriver. Chaque machine garde
     * le jeu que son modèle a dans modeles.yml maintenant : une manche ne survit pas à un redémarrage, ce jeu-là suffit.
     */
    private Registre machinesLues(List<Operation.MachineEcrite> lignes) {
        Registre posees = new Registre();
        List<Machine> lues = new ArrayList<>(lignes.size());
        for (Operation.MachineEcrite ligne : lignes) {
            try {
                lues.add(Machine.depuis(ligne, jeuDu(ligne.modele())));
            } catch (RuntimeException e) {
                getLogger().warning(messages().brut("console.machine-illisible",
                        Map.of("id", String.valueOf(ligne.id()), "detail", String.valueOf(e.getMessage()))));
            }
        }
        if (posees.charger(lues) < lues.size()) {
            // défensif : la clé unique de la table interdit deux lignes sur le même bloc, ceci ne sert qu'à ne pas y perdre le démarrage
            for (Machine machine : lues) {
                if (posees.parId(machine.id()).filter(presente -> presente == machine).isEmpty()) {
                    getLogger().warning(messages().brut("console.machine-illisible", Map.of("id", String.valueOf(machine.id()),
                            "detail", "une autre machine occupe déjà le bloc " + machine.bloc().x() + " " + machine.bloc().y() + " "
                                    + machine.bloc().z() + " de " + machine.bloc().monde())));
                }
            }
        }
        return posees;
    }

    /**
     * Fil du serveur, après chaque réglage fait (rappel de {@link Reglages}) : une table qui vient de fermer annule sa manche
     * en cours de mises (chaque jeton rendu) et ferme ses tapis ; une table qui reste ouverte redessine ses tapis et ses menus
     * ouverts ; puis l'étiquette de la machine (ou de la table) se relit.
     * Pendant la bille et le numéro sorti, Reglages refuse déjà de la fermer.
     */
    private void apresReglage(Machine machine) {
        try {
            ToursRoulette manches = this.tours;
            if (!machine.ouverte() && manches != null) {
                manches.annuler(machine, ToursRoulette.FERMEE);
                this.jeuRoulette.fermerTapis(machine);
            }
            Duels paires = this.duels;
            if (!machine.ouverte() && paires != null) {
                paires.fermer(machine, Duels.FERMEE);
                this.jeuPileOuFace.fermerMenus(machine);
            }
            // une table qui reste ouverte garde ses tapis et menus ouverts : ils montrent les réglages d'à présent, et la
            // première mise qui suit est refusée une fois (MenuTapis, MenuPileOuFace)
            this.jeuRoulette.redessinerTapis(machine);
            this.jeuPileOuFace.redessiner(machine);
        } finally {
            try {
                this.affichage.machineChangee(machine);
            } finally {
                try {
                    this.renduRoulette.tableChangee(machine);
                } finally {
                    try {
                        this.renduPileOuFace.tableChangee(machine);
                    } finally {
                        this.renduCascade.machineChangee(machine);
                    }
                }
            }
        }
    }

    /**
     * Ce joueur peut-il jouer au Pile ou Face sur cette île : il est en ligne, et il est visiteur de l'île, ou membre quand
     * pile-ou-face.membres-jouent le permet (relu à chaque fois) ; faux quand il est parti ou que l'île n'existe plus.
     */
    private boolean visiteur(UUID joueur, UUID ile) {
        Player present = getServer().getPlayer(joueur);
        boolean membresJouent = settings().pileOuFace().membresJouent();
        return present != null && this.acces.role(present, ile).filter(role -> role == Role.VISITEUR || membresJouent).isPresent();
    }

    /** Le jeu de ce modèle dans modeles.yml, null quand le modèle n'y est pas. */
    private String jeuDu(String nomModele) {
        Modele modele = nomModele == null ? null : modeles().get(nomModele);
        return modele == null ? null : modele.jeu();
    }

    /**
     * Fil du serveur : la machine quitte le registre et la base (cassée, ou son bloc a disparu) ; son jeu et ses
     * confirmations l'oublient d'abord. Un jeu qui lève en l'oubliant est journalisé et n'empêche pas le retrait. Sans
     * effet quand le casino n'est pas prêt ou que la machine est déjà retirée.
     */
    public void retirerMachine(Machine machine) {
        FilPrincipal.verifier("retrait d'une machine");
        if (!this.pret || machine.retiree()) {
            return;
        }
        try {
            avantRetrait(machine);
        } catch (RuntimeException e) {
            getLogger().log(Level.WARNING, "machine " + machine.id() + " retirée, son jeu n'a pas pu s'arrêter", e);
        }
        this.registre.retirer(machine);
        this.gagnants.oublier(machine.id());
        if (!this.ecrivain.ajouter(new Operation.MachineSupprimee(machine.id()))) {
            getLogger().warning("machine " + machine.id() + " retirée sans être effacée de la base, l'écriture est arrêtée");
        }
    }

    /**
     * Fil du serveur : ce qu'une machine doit oublier avant de quitter le registre ; ses symboles (ou la bille, l'étiquette et
     * le numéro d'une table) partent de chez les joueurs et le jeu qui l'anime s'y arrête aussi. Le jeu est celui gardé sur
     * la machine, pas celui de modeles.yml aujourd'hui : un modèle retiré ou renommé par l'équipe n'empêche pas de rendre les
     * jetons d'une manche. Chaque étape est gardée à part (voir {@link #retraitGarde}) : rien ne lève d'ici. Les machines à
     * sous et les roulettes s'effacent dans la même étape, l'une même si l'autre lève.
     */
    void avantRetrait(Machine machine) {
        retraitGarde(machine, () -> {
            try {
                try {
                    this.fete.retirer(machine);
                } finally {
                    this.affichage.retirer(machine);
                }
            } finally {
                try {
                    this.renduRoulette.retirer(machine);
                } finally {
                    try {
                        this.renduPileOuFace.retirer(machine);
                    } finally {
                        this.renduCascade.retirer(machine);
                    }
                }
            }
        }, () -> this.confirmations.oublierMachine(machine.id()), this.jeux,
                (ligne, e) -> getLogger().log(Level.WARNING, ligne, e));
    }

    /**
     * Les étapes du retrait d'une machine, chacune gardée à part : l'effacement de ses symboles, l'oubli de ses confirmations,
     * puis le retrait de chacun de ses jeux ({@link #jeuxDuRetrait}). Une étape qui lève (exception, ou classe introuvable
     * après un échange de jar) est dite une fois dans {@code journal} et n'empêche pas les suivantes : ni l'affichage ni un
     * autre jeu ne retiennent les jetons qu'un jeu doit rendre.
     */
    static void retraitGarde(Machine machine, Runnable affichage, Runnable confirmations, Jeux jeux,
                             BiConsumer<String, Throwable> journal) {
        garde(machine, "l'effacement de ses symboles", affichage, journal);
        garde(machine, "l'oubli de ses confirmations", confirmations, journal);
        for (Jeu jeu : jeuxDuRetrait(machine, jeux)) {
            garde(machine, "le retrait du jeu « " + jeu.id() + " »", () -> jeu.retrait(machine), journal);
        }
    }

    private static void garde(Machine machine, String etape, Runnable action, BiConsumer<String, Throwable> journal) {
        try {
            action.run();
        } catch (RuntimeException | LinkageError e) {
            try {
                journal.accept("machine " + machine.id() + " retirée, " + etape + " a échoué, la suite du retrait continue", e);
            } catch (RuntimeException ignoree) {
                // un journal qui échoue n'arrête pas le retrait
            }
        }
    }

    /**
     * Les jeux dont le retrait doit tourner pour cette machine : le jeu gardé sur la machine s'il est enregistré ; tous les
     * jeux enregistrés quand la machine ne connaît pas le sien (chacun ignore une machine qu'il ne fait pas tourner) ; aucun
     * pour un jeu sans moteur.
     */
    static Collection<Jeu> jeuxDuRetrait(Machine machine, Jeux jeux) {
        String jeu = machine.jeu();
        if (jeu == null) {
            return jeux.tous();
        }
        return jeux.de(jeu).<Collection<Jeu>>map(List::of).orElse(List.of());
    }

    /**
     * Ouvre à ce joueur le menu de la machine (ouverture, mise, caisse) avec le son de navigation. Fil du serveur. Celui qui
     * appelle a déjà vérifié que le joueur gère la machine ; le menu le revérifie à chaque clic. Rien ne s'ouvre quand le
     * casino n'est pas prêt ou que la machine n'est plus posée.
     */
    public void ouvrirMenuProprietaire(Player joueur, Machine machine) {
        FilPrincipal.verifier("ouverture du menu d'une machine");
        if (!this.pret || machine.retiree()) {
            return;
        }
        new MenuProprietaire(this, machine).ouvrir(joueur);
        this.sons.jouer(joueur, "navigation");
    }

    /** Lance l'action sur le fil du serveur : tout de suite si l'on y est déjà, au prochain tick sinon (fil d'une région). */
    public void surLeFilDuServeur(Runnable action) {
        if (FilPrincipal.ici()) {
            action.run();
        } else {
            getServer().getScheduler().runTask(this, action);
        }
    }

    /** Ce que dit une erreur de rechargement : son message, ou son nom quand elle n'en a pas. */
    static String detail(Throwable e) {
        return e.getMessage() == null ? e.toString() : e.getMessage();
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
}
