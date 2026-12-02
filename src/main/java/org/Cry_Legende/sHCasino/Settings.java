package org.Cry_Legende.sHCasino;

import org.Cry_Legende.sHCasino.boutique.LimitesAchats;
import org.Cry_Legende.sHCasino.boutique.PrixBoutique;
import org.Cry_Legende.sHCasino.jeux.cascade.Chemin;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.prix.PrixInvalide;
import org.bukkit.Material;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Vue figée de config.yml. Reconstruite à chaque rechargement ; une valeur incohérente lève une
 * IllegalArgumentException dont le message nomme la clé à corriger (l'ancienne vue reste alors en place). Les montants
 * sont en centimes de Monnaie, les pourcentages en BigDecimal tels qu'écrits.
 *
 * @param permissionJouer permission qu'il faut pour jouer, vide quand il n'en faut aucune
 * @param clicMaintenuMs  deux clics d'un joueur sur la même machine à moins de ce temps (millisecondes) viennent d'un clic
 *                        droit maintenu : le second ne compte pas (0 = tous les clics comptent)
 * @param relacheMs       après un clic maintenu, temps sans aucun clic (millisecondes) avant qu'un clic compte de nouveau ;
 *                        jamais plus petit que {@code clicMaintenuMs}
 * @param refusIntervalleMs un même refus ne se remontre à un joueur (texte sous le viseur et son) qu'après ce temps, en
 *                          millisecondes : un clic droit maintenu ou des clics rapides ne le répètent pas à chaque clic
 * @param mises           mises proposées, en centimes, de la plus petite à la plus grande
 * @param refusBaseSecondes une nouvelle partie est refusée quand la plus ancienne écriture en base attend depuis plus
 *                          longtemps que ça (ou dès qu'une écriture échoue)
 * @param verificationVerrouSecondes temps minimum entre deux contrôles du verrou des tables, lancés par les parties
 * @param reessaiBaseSecondes temps avant le deuxième essai de démarrage quand la base ne répond pas ; il double à chaque échec
 * @param reessaiBasePlafondSecondes le plus long temps entre deux essais de démarrage (jamais plus petit que
 *                                   {@code reessaiBaseSecondes})
 * @param aveuglerPendantDialogues vrai pour aveugler le joueur tant qu'une fenêtre de dialogue est affichée (le texte se lit
 *                                 sur fond noir)
 * @param distanceRendu   distance en blocs à laquelle un joueur voit tourner une machine et entend ses rouleaux
 * @param distanceSymboles distance en blocs à laquelle les symboles d'une machine au repos s'affichent (la portée de leurs
 *                         affichages, qui ne coûte aucun paquet)
 * @param distanceEtiquette distance en blocs à laquelle l'étiquette d'une machine s'affiche
 * @param echelleEtiquette taille du texte des étiquettes, 1 = la taille d'un nom de joueur
 * @param sons            sons du plugin par nom, le nom du son de Minecraft restant du texte jusqu'au moment de le jouer
 * @param rouleaux        les rouleaux des machines à sous : où se posent leurs symboles et à quel rythme ils tournent
 * @param roulette        ce qui se voit d'une roulette : le décompte sur la barre d'objets, la bille, le numéro sorti et le
 *                        décompte en grand
 * @param pileOuFace      les duels de Pile ou Face : mises, commissions, temps d'attente, vol de la pièce et pièce qui flotte
 * @param fete            la fête d'une partie gagnée à la machine à sous, par palier de gain
 * @param reconciliation  vrai quand le casino rend, au démarrage, la caisse des îles que SuperiorSkyblock2 ne connaît plus
 * @param delaiReconciliationTicks attente après la mise en route avant cette remise en ordre, en ticks
 * @param attente         ce que les deux attentes (mises de la roulette, duel de Pile ou Face) ont en commun : la barre qui se vide
 * @param tension         la tension d'une machine à sous quand ses deux premiers rouleaux sont pareils, par gain possible
 * @param cascade         ce qui se voit et s'entend d'une Cascade : la bille, ses rebonds, les multiplicateurs sous les bacs
 * @param profilCascadeParDefaut le profil d'une Cascade neuve (jeux/cascade.yml)
 * @param boutique        la boutique du casino : prix, limite par semaine, points de métier et livraison
 * @param accueil         l'explication du casino que lit un nouveau propriétaire de machine
 */
public record Settings(String serveur, BaseConfig base, String permissionJouer, boolean confirmationPremierClic,
                       int confirmationSecondes, int clicMaintenuMs, int relacheMs, int refusIntervalleMs, int maxOuvertesParIle, List<Long> mises, long miseParDefaut,
                       String profilSousParDefaut, String profilRouletteParDefaut, String profilCascadeParDefaut, BigDecimal taxePourcent,
                       BigDecimal retourMinimum, BigDecimal retourMaximum, int grosGainMultiplicateur,
                       int decompteRouletteSecondes, int jetonsMaxParJoueur, int resultatRouletteSecondes,
                       int distanceRendu, int distanceSymboles, int distanceEtiquette, double echelleEtiquette, int delaiGainsDusTicks,
                       int refusBaseSecondes, int verificationVerrouSecondes, int reessaiBaseSecondes,
                       int reessaiBasePlafondSecondes, boolean aveuglerPendantDialogues, Map<String, Son> sons, Rouleaux rouleaux,
                       Roulette roulette, PileOuFace pileOuFace, Fete fete, boolean reconciliation, int delaiReconciliationTicks,
                       Attente attente, Tension tension, Cascade cascade, Boutique boutique, Accueil accueil) {

    public record BaseConfig(String hote, int port, String nom, String utilisateur, String motDePasse, String prefixe) {
    }

    /** Un son écrit « NOM;volume;hauteur ». */
    public record Son(String cle, float volume, float hauteur) {
    }

    /**
     * La boutique du casino (section boutique) : les sept décorations s'y achètent d'un seul prix.
     *
     * @param actif    faux : la boutique s'ouvre mais ne vend rien
     * @param prix     ce que coûte une décoration
     * @param eclat    l'objet que les éclats du prix sont pris dans l'inventaire (un objet simple, sans nom ni description)
     * @param limite   combien d'achats par joueur et par île, sur combien de temps
     * @param points   les points de métier : comment les lire, les prendre et les rendre
     * @param livraison la commande de la console qui donne la décoration ({modele} et {joueur})
     */
    public record Boutique(boolean actif, PrixBoutique prix, Material eclat, LimitesAchats.Fenetre limite, Points points,
                           String livraison) {
    }

    /**
     * Les points de métier de SHJobs (section boutique.points), lus par PlaceholderAPI et pris par une commande de la console :
     * le casino ne dépend pas du code de SHJobs.
     *
     * @param placeholder        le placeholder qui rend les points du joueur
     * @param commande           la commande qui retire des points ({joueur} et {points})
     * @param remboursement      la commande qui les rend quand l'achat n'aboutit pas ({joueur} et {points})
     * @param verificationTicks  temps après lequel le casino relit les points pour dire à la console si la commande les a pris
     */
    public record Points(String placeholder, String commande, String remboursement, int verificationTicks) {
    }

    /**
     * L'explication du casino (section accueil).
     *
     * @param delaiPoseTicks temps entre la première machine posée par un joueur et l'ouverture de l'explication
     * @param lienHeures     temps pendant lequel le lien « Comment ça marche » du chat reste cliquable
     */
    public record Accueil(int delaiPoseTicks, int lienHeures) {
    }

    /**
     * Les rouleaux des machines à sous (section animation.rouleaux).
     *
     * @param decollement   distance entre la façade et ses symboles, en blocs
     * @param remplissage   part de sa fenêtre que remplit un symbole, de plus de 0 à 1
     * @param pasTicks      un rouleau qui tourne change de symbole tous les ce nombre de ticks
     * @param arretsTicks   tick de l'arrêt de chaque rouleau, de gauche à droite, compté depuis le clic ; trois nombres qui
     *                      montent, le premier jamais avant {@code pasTicks}
     * @param suspenseTicks attente de plus avant l'arrêt du troisième rouleau quand les deux premiers sont pareils
     * @param fixationTicks temps que met un symbole arrêté à se poser au milieu de sa fenêtre
     * @param decalage      glissement vertical d'un symbole qui tourne, en part de la hauteur de sa fenêtre
     */
    public record Rouleaux(double decollement, double remplissage, int pasTicks, List<Integer> arretsTicks, int suspenseTicks,
                           int fixationTicks, double decalage) {

        public Rouleaux {
            arretsTicks = List.copyOf(arretsTicks);
        }
    }

    /**
     * Ce qui se voit d'une roulette (section roulette de config.yml, en dehors des règles de la manche).
     *
     * @param distanceBarre distance en blocs à laquelle un joueur lit le décompte au-dessus de sa barre d'objets
     * @param decompteGeant le décompte des mises montré en grand au-dessus de la roue
     * @param ticDernieresSecondes un tic chaque seconde de ces dernières secondes des mises, pour les joueurs qui ont posé un
     *                             jeton (0 = aucun)
     */
    public record Roulette(int distanceBarre, Bille bille, NumeroSorti numeroSorti, DecompteGeant decompteGeant,
                           int ticDernieresSecondes) {
    }

    /**
     * Le décompte des mises en grand, au même endroit que le numéro sorti (section roulette.decompte-geant).
     *
     * @param actif       faux pour ne rien montrer au-dessus de la roue pendant les mises
     * @param taille      taille du texte, de plus de 0 à 10
     * @param fond        fond du texte, en ARGB (#AARRGGBB dans le fichier)
     * @param finSecondes à partir de ces dernières secondes le décompte prend le texte {@code decompte-geant-fin} (0 = jamais)
     */
    public record DecompteGeant(boolean actif, double taille, int fond, int finSecondes) {
    }

    /**
     * Ce que les attentes ont en commun (section attente).
     *
     * @param barre la barre qui se vide, la même sur l'étiquette, la barre d'objets et les menus
     */
    public record Attente(Barre barre) {
    }

    /**
     * La barre qui se vide (section attente.barre) : {@code segments} fois {@code caractere} en gras, la part qui reste dans la
     * couleur de ce qui reste (au-dessus de la moitié : haute, au-dessus du quart : moyenne, sinon basse), le reste en
     * {@code couleurVide}. Les couleurs sont des codes &amp; (par exemple &amp;a).
     */
    public record Barre(int segments, String caractere, String couleurHaute, String couleurMoyenne, String couleurBasse,
                        String couleurVide) {
    }

    /**
     * La bille que SHCasino fait rouler (section roulette.bille).
     *
     * @param objet          l'objet de Minecraft qu'elle montre
     * @param grossissement  sa taille, en multiple de bille.taille de modeles.yml, de plus de 0 à 10
     * @param lancerTicks    temps pour sortir de sa case et monter sur la piste
     * @param roulementTicks temps qu'elle roule encore après l'arrêt de la roue, sa chute comprise
     * @param chuteTicks     durée de sa chute dans la case, à la fin du roulement (jamais plus que {@code roulementTicks})
     * @param tours          tours qu'elle fait en plus du chemin jusqu'à sa case
     * @param rebond         hauteur du premier rebond dans la case, en pixels du modèle, de 0 à 4
     * @param pasTicks       elle change de place tous les ce nombre de ticks
     */
    public record Bille(String objet, double grossissement, int lancerTicks, int roulementTicks, int chuteTicks, int tours,
                        double rebond, int pasTicks) {
    }

    /**
     * Le numéro sorti, montré en grand (section roulette.numero-sorti).
     *
     * @param hauteur  hauteur au-dessus du centre de la roue, en blocs, de 0 à 4
     * @param taille   taille du texte, de plus de 0 à 10
     * @param fondRouge fond d'un numéro rouge, en ARGB (#AARRGGBB dans le fichier)
     * @param fondNoir  fond d'un numéro noir, en ARGB
     * @param fondVert  fond du zéro, en ARGB
     */
    public record NumeroSorti(double hauteur, double taille, int fondRouge, int fondNoir, int fondVert) {
    }

    /**
     * Les duels de Pile ou Face (section pile-ou-face).
     *
     * @param mises               les mises qu'un propriétaire peut activer, en centimes, de la plus petite à la plus grande (7 au plus)
     * @param commissions         les commissions qu'il peut choisir, en pourcent des deux mises, chacune au moins la taxe du serveur
     * @param commissionParDefaut la commission d'une table neuve, une de {@code commissions}
     * @param attenteSecondes     temps qu'un duel ouvert attend un adversaire avant d'être annulé
     * @param resultatSecondes    temps du résultat avant qu'un nouveau duel puisse s'ouvrir
     * @param vol                 le vol de la pièce
     * @param attente             la pièce qui flotte pendant qu'un duel ouvert attend un adversaire
     * @param ticDernieresSecondes un tic chaque seconde de ces dernières secondes d'attente, pour celui qui a ouvert le duel
     *                             (0 = aucun)
     * @param membresJouent       les membres de l'île, le chef compris, défient et relèvent les duels des tables de leur île
     * @param contreCaisse        le jeu contre la caisse de l'île, à côté du duel
     */
    public record PileOuFace(List<Long> mises, List<Integer> commissions, int commissionParDefaut, int attenteSecondes,
                             int resultatSecondes, Vol vol, PieceEnAttente attente, int ticDernieresSecondes, boolean membresJouent,
                             ContreCaisse contreCaisse) {

        /** Le plus de mises qu'un propriétaire peut avoir à activer (les cases de son menu). */
        public static final int MISES_MAX = 7;
    }

    /**
     * La pièce qui flotte pendant l'attente d'un adversaire (section pile-ou-face.attente) : elle monte de {@code hauteur}
     * pixels du modèle, montre d'abord le côté de celui qui défie et tourne lentement autour de son axe de retournement.
     *
     * @param actif     faux pour laisser la pièce posée sur la table
     * @param hauteur   hauteur au-dessus de sa pose, en pixels du modèle, de 0 à 16
     * @param tourTicks temps d'un tour entier
     * @param pasTicks  la pièce change de position tous les ce nombre de ticks (le client glisse de l'une à l'autre)
     */
    public record PieceEnAttente(boolean actif, double hauteur, int tourTicks, int pasTicks) {
    }

    /**
     * Le Pile ou Face contre la caisse (section pile-ou-face.contre-la-caisse).
     *
     * @param paieCentiemes  ce que la caisse paie quand le côté du joueur sort, en centièmes de sa mise (190 = ×1,9)
     * @param actifParDefaut une table que son propriétaire n'a jamais réglée le propose
     */
    public record ContreCaisse(int paieCentiemes, boolean actifParDefaut) {
    }

    /**
     * Le vol de la pièce (section pile-ou-face.vol), en ticks à partir du lancer ; le rebond en pixels du modèle.
     *
     * @param monteeTicks  montée jusqu'en haut du vol
     * @param suspensTicks temps que la pièce tourne en haut
     * @param chuteTicks   chute sur le plateau
     * @param rebondTicks  petit rebond de la pièce posée (0 = aucun)
     * @param rebond       hauteur de ce rebond
     * @param tours        tours entiers en l'air
     * @param pasTicks     la pièce change de position tous les ce nombre de ticks
     */
    public record Vol(int monteeTicks, int suspensTicks, int chuteTicks, int rebondTicks, double rebond, int tours, int pasTicks) {

        /** Ticks en l'air : montée, suspens et chute. */
        public int enLAir() {
            return this.monteeTicks + this.suspensTicks + this.chuteTicks;
        }
    }

    /**
     * La fête d'une partie gagnée à la machine à sous (section fete).
     *
     * @param distance         distance en blocs à laquelle les joueurs voient et entendent la fête
     * @param paliers          les paliers, du plus petit seuil au plus grand
     * @param pulsationEchelle taille d'un symbole gagnant au plus fort d'une pulsation, en multiple de sa taille
     * @param pulsationTicks   durée d'une pulsation (grossir puis revenir), en ticks, au moins 2
     * @param bandeau          le gain écrit en grand au-dessus de la machine
     * @param compteur         le compte du gain sur le bandeau
     * @param pieces           les pièces qui jaillissent de la machine
     * @param feux             les feux d'artifice
     */
    public record Fete(int distance, List<Palier> paliers, double pulsationEchelle, int pulsationTicks, Bandeau bandeau,
                       Compteur compteur, Pieces pieces, Feux feux) {

        public Fete {
            paliers = List.copyOf(paliers);
        }

        /** Le plus haut palier que ce gain atteint (un multiple de la mise, en centièmes) ; null quand il n'en atteint aucun. */
        public Palier palier(int multiplicateurCentiemes) {
            Palier atteint = null;
            for (Palier palier : this.paliers) {
                if (multiplicateurCentiemes >= palier.aPartirDeCentiemes()) {
                    atteint = palier;
                }
            }
            return atteint;
        }
    }

    /**
     * Un palier de la fête (section fete.paliers.&lt;id&gt;).
     *
     * @param id                 son nom dans config.yml, qui nomme aussi ses textes de messages.yml
     * @param aPartirDeCentiemes le multiple de la mise à partir duquel il vaut, en centièmes
     * @param pulsations         combien de fois les symboles gagnants grossissent puis reviennent
     * @param lueur              le contour lumineux des symboles gagnants en RGB ; null sans contour
     * @param bandeau            la taille du bandeau ; 0 sans bandeau
     * @param compteurTicks      le temps que met le gain du bandeau à compter jusqu'au gain
     * @param pieces             les pièces qui jaillissent
     * @param feux               les feux d'artifice
     * @param annonceIle         la ligne info.gros-gain-ile aux joueurs de l'île
     * @param particules         les particules aux symboles gagnants
     * @param sons               les sons, chacun à son tick
     * @param titreApresTicks    le titre du gagnant n'arrive qu'après ce temps (les symboles qui brillent et la machine qui
     *                           réagit se voient d'abord) ; 0 tout de suite
     */
    public record Palier(String id, int aPartirDeCentiemes, int pulsations, Integer lueur, double bandeau, int compteurTicks,
                         int pieces, int feux, boolean annonceIle, List<Particules> particules, List<SonDate> sons,
                         int titreApresTicks) {

        public Palier {
            particules = List.copyOf(particules);
            sons = List.copyOf(sons);
        }

        /** Un palier dont le titre arrive tout de suite. */
        public Palier(String id, int aPartirDeCentiemes, int pulsations, Integer lueur, double bandeau, int compteurTicks,
                      int pieces, int feux, boolean annonceIle, List<Particules> particules, List<SonDate> sons) {
            this(id, aPartirDeCentiemes, pulsations, lueur, bandeau, compteurTicks, pieces, feux, annonceIle, particules, sons, 0);
        }
    }

    /** Des particules, écrites « NOM;nombre;écart x;écart y;écart z;vitesse ». */
    public record Particules(String nom, int nombre, double ecartX, double ecartY, double ecartZ, double vitesse) {
    }

    /** Un son à son tick, écrit « tick:NOM;volume;hauteur ». */
    public record SonDate(int tick, Son son) {
    }

    /**
     * Le bandeau de la fête (section fete.bandeau).
     *
     * @param hauteur    hauteur au-dessus de l'étiquette de la machine, en blocs
     * @param tenueTicks temps qu'il reste une fois le gain compté
     * @param fond       son fond, en ARGB
     */
    public record Bandeau(double hauteur, int tenueTicks, int fond) {
    }

    /**
     * Le compte du gain sur le bandeau (section fete.compteur).
     *
     * @param pasTicks   le gain change tous les ce nombre de ticks
     * @param son        le son de chaque pas, au gagnant seul
     * @param hauteurFin la hauteur du son au dernier pas
     */
    public record Compteur(int pasTicks, Son son, float hauteurFin) {
    }

    /**
     * Les pièces de la fête (section fete.pieces), en ticks et en blocs.
     *
     * @param objet          l'objet de Minecraft que montre une pièce
     * @param taille         sa taille, 1 = un bloc
     * @param etalementTicks les pièces sortent une à une pendant ce temps
     * @param sautTicks      temps du saut, de la machine au sol
     * @param elan           élan vers l'avant, en blocs par tick
     * @param montee         élan vers le haut, en blocs par tick
     * @param ecart          écart sur les côtés au plus, en blocs par tick
     * @param poseTicks      temps de pose au sol au plus
     * @param volTicks       temps du vol jusqu'au gagnant
     * @param pasTicks       une pièce change de place tous les ce nombre de ticks
     * @param son            le son d'une pièce qui arrive au gagnant
     */
    public record Pieces(String objet, double taille, int etalementTicks, int sautTicks, double elan, double montee, double ecart,
                         int poseTicks, int volTicks, int pasTicks, Son son) {
    }

    /**
     * Les feux d'artifice de la fête (section fete.feux).
     *
     * @param forme         BALL, BALL_LARGE, STAR, BURST ou CREEPER
     * @param couleurs      les couleurs des étoiles, en RGB (au moins une)
     * @param fondus        les couleurs vers lesquelles elles s'éteignent, en RGB
     * @param traine        une traînée derrière chaque étoile
     * @param scintillement les étoiles scintillent
     * @param ecartTicks    écart entre deux feux
     * @param hauteur       hauteur au-dessus de l'étiquette de la machine, en blocs
     * @param ecart         écart des feux de part et d'autre de la machine, en blocs au plus
     */
    public record Feux(String forme, List<Integer> couleurs, List<Integer> fondus, boolean traine, boolean scintillement,
                       int ecartTicks, double hauteur, double ecart) {

        public Feux {
            couleurs = List.copyOf(couleurs);
            fondus = List.copyOf(fondus);
        }
    }

    /**
     * La tension d'une machine à sous (section tension) : quand les deux premiers rouleaux sont pareils, le palier atteint
     * par le gain possible (trois fois ce symbole).
     *
     * @param paliers   les paliers, du plus petit seuil au plus grand
     * @param battement le son d'un battement de cœur
     */
    public record Tension(List<PalierTension> paliers, Son battement) {

        public Tension {
            paliers = List.copyOf(paliers);
        }

        /** Le plus haut palier qu'atteint ce gain possible (en centièmes de la mise) ; null quand il n'en atteint aucun. */
        public PalierTension palier(int potentielCentiemes) {
            PalierTension atteint = null;
            for (PalierTension palier : this.paliers) {
                if (potentielCentiemes >= palier.aPartirDeCentiemes()) {
                    atteint = palier;
                }
            }
            return atteint;
        }
    }

    /**
     * Un palier de tension (section tension.paliers.&lt;id&gt;).
     *
     * @param id                  son nom, qui nomme aussi l'animation du modèle (modeles.yml, animations-tension)
     * @param aPartirDeCentiemes  le gain possible à partir duquel il vaut, en centièmes de la mise
     * @param ticks               l'attente de plus avant l'arrêt du troisième rouleau
     * @param ralentiPasTicks     le pas du troisième rouleau à son arrêt (il ralentit jusque-là)
     * @param lueur               le contour des deux premiers symboles, en RGB ; null sans contour
     * @param battementDebutTicks l'écart entre deux battements au début de l'attente (0 = aucun battement)
     * @param battementFinTicks   l'écart à la fin de l'attente
     */
    public record PalierTension(String id, int aPartirDeCentiemes, int ticks, int ralentiPasTicks, Integer lueur,
                                int battementDebutTicks, int battementFinTicks) {
    }

    /**
     * La Cascade (section cascade) : une bille lâchée de la trémie rebondit de picot en picot jusque dans un bac.
     *
     * @param bille   la bille que SHCasino dessine
     * @param chute   le rythme et les sons de sa chute
     * @param bacs    les multiplicateurs écrits sous les bacs
     * @param tensionRangee la rangée de picots (0 en haut, 7 en bas) à partir de laquelle la tension se joue quand la bille peut
     *                encore atteindre un bac qui paie un palier de tension.paliers
     * @param rafale  de quoi lâcher beaucoup de billes d'affilée
     */
    public record Cascade(Bille bille, Chute chute, Bacs bacs, int tensionRangee, Rafale rafale) {

        /**
         * La rafale (section cascade.rafale) : une fois la mise confirmée, chaque clic lâche une bille tout de suite, même quand
         * d'autres roulent encore, et un clic droit maintenu en lâche une tous les {@code intervalleTicks}. Chaque bille est une
         * partie à part (sa mise, sa ligne, son gain dû, son versement) ; pendant la rafale le joueur lit une barre d'action,
         * puis un seul résultat.
         *
         * @param actif          faux : une seule bille à la fois par machine, un clic droit maintenu ne joue pas
         * @param intervalleTicks un clic droit maintenu lâche une bille tous les ce nombre de ticks
         * @param billesMax      billes en route en même temps sur une machine ; au-delà, un clic est ignoré sans rien dire
         * @param finSerieTicks  temps sans nouvelle bille, la dernière posée, avant que la série dise son résultat
         * @param pasTicks       une bille lâchée alors qu'une autre roule change de place tous les ce nombre de ticks
         * @param feteAPartirDe  le palier de {@code fete.paliers} à partir duquel une bille de la rafale fait sa fête entière
         * @param bacSon         le son d'une bille qui tombe dans son bac pendant une rafale ; sa hauteur est celle du bac qui
         *                       paie le moins
         * @param bacHauteurFin  la hauteur de ce son pour le bac qui paie le plus (elle monte avec le multiplicateur)
         * @param rebondSonIntervalleTicks deux sons de rebond sur une même machine sont séparés de ce nombre de ticks au moins
         *                       (0 : chaque rebond sonne)
         * @param bacAllumeTicks un bac allumé par une bille de la rafale s'éteint ce nombre de ticks après sa dernière
         *                       pulsation, et la bille avec lui
         * @param piecesMax      pièces de fête en vol en même temps sur une machine
         */
        public record Rafale(boolean actif, int intervalleTicks, int billesMax, int finSerieTicks, int pasTicks, String feteAPartirDe,
                             Son bacSon, float bacHauteurFin, int rebondSonIntervalleTicks, int bacAllumeTicks, int piecesMax) {
        }

        /**
         * @param objet         l'objet de Minecraft que montre la bille, toujours tourné vers celui qui la regarde
         * @param grossissement sa taille, en multiple du côté de son cube dans modeles.yml, de plus de 0 à 10
         */
        public record Bille(String objet, double grossissement) {
        }

        /**
         * @param tremieTicks     temps que met la bille à descendre de l'entrée à la gorge de la trémie
         * @param lacherTicks     temps de sa chute du lâcher jusqu'au premier picot
         * @param rebondTicks     temps d'un rebond, d'un picot au suivant
         * @param rebondHauteur   hauteur de l'arc d'un rebond, en pixels du modèle
         * @param pasTicks        la bille change de place tous les ce nombre de ticks, le client glisse de l'une à l'autre
         * @param rebondSon       le son de chaque rebond, entendu depuis la machine
         * @param rebondHauteurFin la hauteur du son au dernier rebond (elle monte d'un rebond à l'autre)
         * @param bacSon          le son de la bille qui tombe dans son bac
         */
        public record Chute(int tremieTicks, int lacherTicks, int rebondTicks, double rebondHauteur, int pasTicks, Son rebondSon,
                            float rebondHauteurFin, Son bacSon) {
        }

        /**
         * @param taille            taille du texte d'un multiplicateur (1 = la taille du nom d'un joueur)
         * @param distance          distance en blocs à laquelle il se lit
         * @param couleurs          ses couleurs en RGB, du bac du centre à ceux du bord (cinq, comme les gains d'un profil)
         * @param fond              le fond du texte, en ARGB
         * @param couleurGagnant    la couleur du texte du bac où la bille est tombée, en RGB
         * @param fondGagnant       son fond, en ARGB
         * @param pulsations        combien de fois il grossit puis revient quand la bille y tombe
         * @param pulsationEchelle  sa taille au plus fort d'une pulsation, en multiple de sa taille
         * @param pulsationTicks    durée d'une pulsation, en ticks, au moins 2
         */
        public record Bacs(double taille, int distance, List<Integer> couleurs, int fond, int couleurGagnant, int fondGagnant,
                           int pulsations, double pulsationEchelle, int pulsationTicks, double rotation, boolean ombre) {

            public Bacs {
                couleurs = List.copyOf(couleurs);
            }

            /** Des multiplicateurs écrits à l'horizontale. */
            public Bacs(double taille, int distance, List<Integer> couleurs, int fond, int couleurGagnant, int fondGagnant,
                        int pulsations, double pulsationEchelle, int pulsationTicks) {
                this(taille, distance, couleurs, fond, couleurGagnant, fondGagnant, pulsations, pulsationEchelle, pulsationTicks, 0,
                        false);
            }

            /** La couleur du texte du bac {@code bac} (de 0 à 8) : selon sa distance au centre. */
            public int couleur(int bac) {
                int centre = (Chemin.BACS - 1) / 2;
                return this.couleurs.get(Math.abs(bac - centre));
            }
        }
    }

    /** Les formes de feu d'artifice qu'un fichier peut écrire (FireworkEffect.Type). */
    public static final Set<String> FORMES_FEUX = Set.of("BALL", "BALL_LARGE", "STAR", "BURST", "CREEPER");

    private static final BigDecimal CENT = BigDecimal.valueOf(100);

    public static Settings lire(ConfigurationSection c) {
        String serveur = nonVide(c, "serveur");
        BaseConfig base = base(c);
        List<Long> mises = mises(c, "machines.mises");
        long miseParDefaut = montant(c, "machines.mise-par-defaut");
        if (!mises.contains(miseParDefaut)) {
            throw new IllegalArgumentException("machines.mise-par-defaut doit être une des mises de machines.mises ("
                    + texte(c, "machines.mise-par-defaut") + " lu)");
        }
        BigDecimal taxe = nombre(c, "taxe.pourcent");
        if (taxe.signum() < 0 || taxe.compareTo(CENT) >= 0) {
            throw new IllegalArgumentException("taxe.pourcent doit aller de 0 à moins de 100 (" + taxe.toPlainString() + " lu)");
        }
        BigDecimal retourMinimum = pourcent(c, "retour.minimum");
        BigDecimal retourMaximum = pourcent(c, "retour.maximum");
        if (retourMinimum.compareTo(retourMaximum) > 0) {
            throw new IllegalArgumentException("retour.minimum (" + retourMinimum.toPlainString()
                    + ") ne peut pas dépasser retour.maximum (" + retourMaximum.toPlainString() + ")");
        }
        int clicMaintenu = entier(c, "jouer.clic-maintenu-ms", 0);
        int relache = entier(c, "jouer.relache-ms", 0);
        if (relache < clicMaintenu) {
            throw new IllegalArgumentException("jouer.relache-ms (" + relache + ") ne peut pas être plus petit que "
                    + "jouer.clic-maintenu-ms (" + clicMaintenu + ")");
        }
        Fete fete = fete(c);
        int reessai = entier(c, "base.reessai-secondes", 1);
        int reessaiPlafond = entier(c, "base.reessai-plafond-secondes", 1);
        if (reessaiPlafond < reessai) {
            throw new IllegalArgumentException("base.reessai-plafond-secondes (" + reessaiPlafond + ") ne peut pas être plus petit "
                    + "que base.reessai-secondes (" + reessai + ")");
        }
        return new Settings(serveur, base, texte(c, "jouer.permission").trim(),
                booleen(c, "jouer.confirmation-premier-clic"),
                entier(c, "jouer.confirmation-secondes", 1),
                clicMaintenu, relache,
                entier(c, "jouer.refus-intervalle-ms", 0),
                entier(c, "machines.max-ouvertes-par-ile", 1),
                mises, miseParDefaut,
                nonVide(c, "machines.profil-machine-a-sous"), nonVide(c, "machines.profil-roulette"),
                nonVide(c, "machines.profil-cascade"), taxe, retourMinimum, retourMaximum,
                entier(c, "gros-gain.multiplicateur", 1),
                entier(c, "roulette.decompte-secondes", 1),
                entier(c, "roulette.jetons-max-par-joueur", 1),
                entier(c, "roulette.resultat-secondes", 1),
                entier(c, "rendu.distance", 1),
                entier(c, "rendu.distance-symboles", 1),
                entier(c, "rendu.distance-etiquette", 1),
                plusQueZero(c, "etiquette.echelle", 4),
                entier(c, "gains-dus.delai-connexion-ticks", 0),
                entier(c, "base.refus-apres-secondes", 1),
                entier(c, "base.verification-verrou-secondes", 1),
                reessai, reessaiPlafond,
                booleen(c, "aveugler-pendant-dialogues"),
                sons(c), rouleaux(c), roulette(c), pileOuFace(c, taxe, retourMinimum, retourMaximum), fete,
                booleen(c, "suivi.reconciliation"), entier(c, "suivi.reconciliation-delai-ticks", 0), attente(c), tension(c),
                cascade(c, fete), boutique(c), new Accueil(entier(c, "accueil.delai-pose-ticks", 0, 200),
                        entier(c, "accueil.lien-heures", 1, 720)));
    }

    /** Les fragments qu'une commande de la boutique doit contenir pour que le casino y mette le joueur, les points ou le modèle. */
    private static String commande(ConfigurationSection c, String cle, String... variables) {
        String commande = texte(c, cle).trim();
        if (commande.startsWith("/")) {
            commande = commande.substring(1).trim();
        }
        if (commande.isEmpty()) {
            throw new IllegalArgumentException(cle + " ne peut pas être vide");
        }
        for (String variable : variables) {
            if (!commande.contains("{" + variable + "}")) {
                throw new IllegalArgumentException(cle + " doit contenir {" + variable + "} (« " + commande + " » lu)");
            }
        }
        return commande;
    }

    /**
     * La section boutique : chaque nombre a ses bornes et la clé fautive est nommée. Un prix à 0 retire ce paiement ; les
     * commandes des points de métier ne sont lues que si le prix en demande.
     */
    private static Boutique boutique(ConfigurationSection c) {
        String b = "boutique.";
        PrixBoutique prix = new PrixBoutique(montantOuZero(c, b + "prix.argent"), entier(c, b + "prix.points", 0),
                entier(c, b + "prix.eclats", 0, ECLATS_MAX));
        String ecrit = nonVide(c, b + "eclat.objet");
        Material eclat = Material.matchMaterial(ecrit);
        if (eclat == null || eclat == Material.AIR) {
            throw new IllegalArgumentException(b + "eclat.objet écrit un objet inconnu « " + ecrit + " »");
        }
        LimitesAchats.Fenetre limite = new LimitesAchats.Fenetre(
                entier(c, b + "limite.duree-heures", 1, LimitesAchats.DUREE_MAX_HEURES) * 3_600_000L,
                entier(c, b + "limite.par-joueur", 0, ACHATS_MAX), entier(c, b + "limite.par-ile", 0, ACHATS_MAX));
        int verification = entier(c, b + "points.verification-ticks", 1, 200);
        Points points;
        if (prix.points() > 0) {
            points = new Points(nonVide(c, b + "points.placeholder"),
                    commande(c, b + "points.commande", "joueur", "points"),
                    commande(c, b + "points.remboursement", "joueur", "points"), verification);
        } else {
            points = new Points(texte(c, b + "points.placeholder").trim(), texte(c, b + "points.commande").trim(),
                    texte(c, b + "points.remboursement").trim(), verification);
        }
        return new Boutique(booleen(c, b + "actif"), prix, eclat, limite, points,
                commande(c, b + "livraison.commande", "modele", "joueur"));
    }

    /** Le plus d'éclats qu'un prix peut demander : un inventaire plein (36 cases de 64). */
    public static final int ECLATS_MAX = 2_304;
    /** Le plus d'achats par joueur ou par île que la limite peut permettre. */
    public static final int ACHATS_MAX = 1_000;

    /** La section cascade : rythme, sons et textes sous les bacs ; chaque nombre a ses bornes, la clé fautive est nommée. */
    private static Cascade cascade(ConfigurationSection c, Fete fete) {
        String bille = "cascade.bille.";
        String chute = "cascade.chute.";
        int rebond = entier(c, chute + "rebond-ticks", 1, 40);
        int pas = entier(c, chute + "pas-ticks", 1, 10);
        Cascade.Chute rythme = new Cascade.Chute(entier(c, chute + "tremie-ticks", 0, 40), entier(c, chute + "lacher-ticks", 1, 40),
                rebond, decimal(c, chute + "rebond-hauteur", 0, 8), pas, son(c, "cascade.sons.rebond"),
                (float) decimal(c, "cascade.sons.rebond-hauteur-fin", 0.5, 2), son(c, "cascade.sons.bac"));
        String bacs = "cascade.bacs.";
        List<Integer> couleurs = couleursRgb(c, bacs + "couleurs");
        if (couleurs.size() != (Chemin.BACS - 1) / 2 + 1) {
            throw new IllegalArgumentException(bacs + "couleurs veut " + ((Chemin.BACS - 1) / 2 + 1) + " couleurs #RRGGBB, du bac du centre"
                    + " vers ceux du bord (" + couleurs.size() + " lues)");
        }
        int pulsationTicks = entier(c, bacs + "pulsation-ticks", 2, 40);
        Cascade.Bacs textes = new Cascade.Bacs(plusQueZero(c, bacs + "taille", 2), entier(c, bacs + "distance", 1, 64), couleurs,
                couleur(c, bacs + "fond"), rgb(bacs + "couleur-gagnant", texte(c, bacs + "couleur-gagnant").trim()),
                couleur(c, bacs + "fond-gagnant"), entier(c, bacs + "pulsations", 0, 10),
                decimal(c, bacs + "pulsation-echelle", 1, 3), pulsationTicks,
                // absent (un fichier d'avant) : à l'horizontale
                c.contains(bacs + "rotation") ? decimal(c, bacs + "rotation", -180, 180) : 0,
                c.contains(bacs + "ombre") && booleen(c, bacs + "ombre"));
        return new Cascade(new Cascade.Bille(nonVide(c, bille + "objet"), plusQueZero(c, bille + "grossissement", 10)), rythme, textes,
                entier(c, "cascade.tension.rangee", 0, Chemin.RANGEES - 1), rafale(c, fete));
    }

    /** La section cascade.rafale : chaque nombre a ses bornes, le palier de fête doit exister, le son monte avec le multiplicateur. */
    private static Cascade.Rafale rafale(ConfigurationSection c, Fete fete) {
        String r = "cascade.rafale.";
        String palier = nonVide(c, r + "fete-a-partir-de");
        if (fete.paliers().stream().noneMatch(p -> p.id().equals(palier))) {
            throw new IllegalArgumentException(r + "fete-a-partir-de écrit « " + palier + " », qui n'est pas un palier de fete.paliers ("
                    + String.join(", ", fete.paliers().stream().map(Palier::id).toList()) + ")");
        }
        Son bac = son(c, r + "son-bac");
        float fin = (float) decimal(c, r + "son-bac-hauteur-fin", 0.5, 2);
        if (fin < bac.hauteur()) {
            throw new IllegalArgumentException(r + "son-bac-hauteur-fin (" + ecrit(fin) + ") ne peut pas être plus petite que la hauteur de "
                    + r + "son-bac (" + ecrit(bac.hauteur()) + ") : le son monte avec le multiplicateur");
        }
        return new Cascade.Rafale(booleen(c, r + "actif"), entier(c, r + "intervalle-ticks", 1, 20), entier(c, r + "billes-max", 1, 20),
                entier(c, r + "fin-serie-ticks", 0, 200), entier(c, r + "pas-ticks", 1, 10), palier, bac, fin,
                entier(c, r + "rebond-son-intervalle-ticks", 0, 20), entier(c, r + "bac-allume-ticks", 0, 200),
                entier(c, r + "pieces-max", 0, 200));
    }

    private static PileOuFace pileOuFace(ConfigurationSection c, BigDecimal taxe, BigDecimal retourMinimum, BigDecimal retourMaximum) {
        List<Long> mises = mises(c, "pile-ou-face.mises");
        if (mises.size() > PileOuFace.MISES_MAX) {
            throw new IllegalArgumentException("pile-ou-face.mises propose " + mises.size() + " mises, " + PileOuFace.MISES_MAX
                    + " au plus");
        }
        List<Integer> commissions = commissions(c, taxe);
        int parDefaut = entier(c, "pile-ou-face.commission-par-defaut", 0);
        if (!commissions.contains(parDefaut)) {
            throw new IllegalArgumentException("pile-ou-face.commission-par-defaut doit être une des commissions de "
                    + "pile-ou-face.commissions (" + parDefaut + " lu)");
        }
        int attente = entier(c, "pile-ou-face.attente-secondes", 10);
        int resultat = entier(c, "pile-ou-face.resultat-secondes", 1);
        Vol vol = new Vol(entier(c, "pile-ou-face.vol.montee-ticks", 1), entier(c, "pile-ou-face.vol.suspens-ticks", 0),
                entier(c, "pile-ou-face.vol.chute-ticks", 1), entier(c, "pile-ou-face.vol.rebond-ticks", 0),
                decimal(c, "pile-ou-face.vol.rebond", 0, 4), entier(c, "pile-ou-face.vol.tours", 1),
                entier(c, "pile-ou-face.vol.pas-ticks", 1));
        if (vol.tours() > 10) {
            throw new IllegalArgumentException("pile-ou-face.vol.tours doit aller de 1 à 10 (" + vol.tours() + " lu)");
        }
        double parImage = (vol.tours() * 360.0 + 180) * vol.pasTicks() / vol.enLAir();
        if (parImage >= 150) {
            throw new IllegalArgumentException("pile-ou-face.vol.tours (" + vol.tours() + ") et pile-ou-face.vol.pas-ticks ("
                    + vol.pasTicks() + ") font tourner la pièce de " + ecrit(Math.round(parImage)) + " degrés à chaque image, il en faut"
                    + " moins de 150 pour que le client la voie tourner dans le bon sens");
        }
        return new PileOuFace(mises, commissions, parDefaut, attente, resultat, vol, pieceEnAttente(c),
                entier(c, "pile-ou-face.tic-dernieres-secondes", 0), booleen(c, "pile-ou-face.membres-jouent"),
                contreCaisse(c, retourMinimum, retourMaximum));
    }

    /**
     * Contre la caisse : la caisse paie de plus d'une fois à moins de deux fois la mise (deux décimales au plus), et ce que le
     * jeu rend aux joueurs (la moitié de ce qu'elle paie, une chance sur deux) reste entre retour.minimum et retour.maximum.
     */
    private static ContreCaisse contreCaisse(ConfigurationSection c, BigDecimal retourMinimum, BigDecimal retourMaximum) {
        String cle = "pile-ou-face.contre-la-caisse.";
        BigDecimal paie = nombre(c, cle + "paie");
        if (paie.scale() > 2 || paie.compareTo(BigDecimal.ONE) <= 0 || paie.compareTo(BigDecimal.valueOf(2)) >= 0) {
            throw new IllegalArgumentException(cle + "paie doit aller de plus de 1 à moins de 2, deux décimales au plus ("
                    + paie.toPlainString() + " lu)");
        }
        BigDecimal retour = paie.multiply(BigDecimal.valueOf(50));
        if (retour.compareTo(retourMinimum) < 0 || retour.compareTo(retourMaximum) > 0) {
            throw new IllegalArgumentException(cle + "paie (" + paie.toPlainString() + ") rend " + retour.stripTrailingZeros()
                    .toPlainString() + " % aux joueurs, hors de retour.minimum (" + retourMinimum.toPlainString()
                    + ") et retour.maximum (" + retourMaximum.toPlainString() + ")");
        }
        return new ContreCaisse(paie.movePointRight(2).intValueExact(), booleen(c, cle + "actif-par-defaut"));
    }

    /** La pièce qui flotte : chaque pas tourne de moins de 150 degrés, pour que le client la voie tourner dans le bon sens. */
    private static PieceEnAttente pieceEnAttente(ConfigurationSection c) {
        String section = "pile-ou-face.attente.";
        PieceEnAttente attente = new PieceEnAttente(booleen(c, section + "actif"), decimal(c, section + "hauteur", 0, 16),
                entier(c, section + "tour-ticks", 1), entier(c, section + "pas-ticks", 1));
        double parImage = 360.0 * attente.pasTicks() / attente.tourTicks();
        if (parImage >= 150) {
            throw new IllegalArgumentException(section + "tour-ticks (" + attente.tourTicks() + ") et " + section + "pas-ticks ("
                    + attente.pasTicks() + ") font tourner la pièce de " + ecrit(Math.round(parImage)) + " degrés à chaque image, il"
                    + " en faut moins de 150 pour que le client la voie tourner dans le bon sens");
        }
        return attente;
    }

    /** Ce que les attentes ont en commun : la barre qui se vide. */
    private static Attente attente(ConfigurationSection c) {
        String barre = "attente.barre.";
        String caractere = texte(c, barre + "caractere");
        if (caractere.codePointCount(0, caractere.length()) != 1 || Character.isWhitespace(caractere.codePointAt(0))
                || caractere.equals("&") || caractere.equals("{") || caractere.equals("}")) {
            throw new IllegalArgumentException(barre + "caractere doit être un seul caractère visible, ni &, ni { ni } (« "
                    + caractere + " » lu)");
        }
        return new Attente(new Barre(entier(c, barre + "segments", 1, 100), caractere, codesCouleur(c, barre + "couleur-haute"),
                codesCouleur(c, barre + "couleur-moyenne"), codesCouleur(c, barre + "couleur-basse"),
                codesCouleur(c, barre + "couleur-vide")));
    }

    /** Un ou plusieurs codes & de couleur ou de style (&a, &e&l) : rien d'autre, ils se collent tels quels dans le texte. */
    private static String codesCouleur(ConfigurationSection c, String cle) {
        String valeur = texte(c, cle).trim();
        if (!valeur.matches("(?i)(&[0-9a-fk-or])+")) {
            throw new IllegalArgumentException(cle + " s'écrit avec des codes & de Minecraft, par exemple &a ou &e&l (« " + valeur
                    + " » lu)");
        }
        return valeur;
    }

    private static Fete fete(ConfigurationSection c) {
        // les paliers du fichier du serveur quand il en écrit (l'équipe peut en retirer), sinon ceux de la copie du jar ; get rend
        // la section de la copie quand le fichier n'a pas la clé, sans rien créer dans le fichier
        Set<String> ids = c.get("fete.paliers") instanceof ConfigurationSection section ? section.getKeys(false) : Set.of();
        if (ids.isEmpty()) {
            throw new IllegalArgumentException("fete.paliers doit écrire au moins un palier");
        }
        List<Palier> paliers = new ArrayList<>();
        Set<Integer> seuils = new LinkedHashSet<>();
        for (String id : ids) {
            if (!id.matches("[a-z0-9-]+")) {
                throw new IllegalArgumentException("fete.paliers." + id + " : un nom de palier s'écrit en minuscules, chiffres et -");
            }
            String cle = "fete.paliers." + id + ".";
            BigDecimal seuil = nombre(c, cle + "a-partir-de");
            if (seuil.signum() < 0 || seuil.scale() > 2 || seuil.compareTo(BigDecimal.valueOf(100_000)) > 0) {
                throw new IllegalArgumentException(cle + "a-partir-de doit aller de 0 à 100000, deux décimales au plus ("
                        + seuil.toPlainString() + " lu)");
            }
            int centiemes = seuil.movePointRight(2).intValueExact();
            if (!seuils.add(centiemes)) {
                throw new IllegalArgumentException(cle + "a-partir-de est déjà le seuil d'un autre palier (" + seuil.toPlainString() + ")");
            }
            String lueur = texte(c, cle + "lueur").trim();
            Integer rgb = lueur.isEmpty() ? null : rgb(cle + "lueur", lueur);
            int pulsations = entier(c, cle + "pulsations", 0);
            if (pulsations > 20) {
                throw new IllegalArgumentException(cle + "pulsations doit aller de 0 à 20 (" + pulsations + " lu)");
            }
            int pieces = entier(c, cle + "pieces", 0);
            if (pieces > 64) {
                throw new IllegalArgumentException(cle + "pieces doit aller de 0 à 64 (" + pieces + " lu)");
            }
            int feux = entier(c, cle + "feux", 0);
            if (feux > 10) {
                throw new IllegalArgumentException(cle + "feux doit aller de 0 à 10 (" + feux + " lu)");
            }
            int compteur = entier(c, cle + "compteur-ticks", 0);
            if (compteur > 200) {
                throw new IllegalArgumentException(cle + "compteur-ticks doit aller de 0 à 200 (" + compteur + " lu)");
            }
            // absent (un palier ajouté sans cette clé) : le titre arrive tout de suite
            int titreApres = c.contains(cle + "titre-apres-ticks") ? entier(c, cle + "titre-apres-ticks", 0, 200) : 0;
            paliers.add(new Palier(id, centiemes, pulsations, rgb, decimal(c, cle + "bandeau", 0, 4), compteur, pieces, feux,
                    booleen(c, cle + "annonce-ile"), particules(c, cle + "particules"), sonsDates(c, cle + "sons"), titreApres));
        }
        paliers.sort(java.util.Comparator.comparingInt(Palier::aPartirDeCentiemes));
        int pulsationTicks = entier(c, "fete.pulsation-ticks", 2);
        Bandeau bandeau = new Bandeau(decimal(c, "fete.bandeau.hauteur", 0, 4), entier(c, "fete.bandeau.tenue-ticks", 0),
                couleur(c, "fete.bandeau.fond"));
        Compteur compteur = new Compteur(entier(c, "fete.compteur.pas-ticks", 1), son(c, "fete.compteur.son"),
                (float) decimal(c, "fete.compteur.hauteur-fin", 0.5, 2));
        String p = "fete.pieces.";
        Pieces pieces = new Pieces(nonVide(c, p + "objet"), plusQueZero(c, p + "taille", 2), entier(c, p + "etalement-ticks", 0),
                entier(c, p + "saut-ticks", 2), decimal(c, p + "elan", 0, 1), decimal(c, p + "montee", 0, 1),
                decimal(c, p + "ecart", 0, 1), entier(c, p + "pose-ticks", 0), entier(c, p + "vol-ticks", 1),
                entier(c, p + "pas-ticks", 1), son(c, p + "son"));
        if (pieces.pasTicks() > 10) {
            throw new IllegalArgumentException(p + "pas-ticks doit aller de 1 à 10 (" + pieces.pasTicks() + " lu)");
        }
        String f = "fete.feux.";
        String forme = nonVide(c, f + "forme").toUpperCase(java.util.Locale.ROOT);
        if (!FORMES_FEUX.contains(forme)) {
            throw new IllegalArgumentException(f + "forme doit être BALL, BALL_LARGE, STAR, BURST ou CREEPER (« " + forme + " » lu)");
        }
        List<Integer> couleurs = couleursRgb(c, f + "couleurs");
        if (couleurs.isEmpty()) {
            throw new IllegalArgumentException(f + "couleurs doit écrire au moins une couleur");
        }
        Feux lesFeux = new Feux(forme, couleurs, couleursRgb(c, f + "fondus"), booleen(c, f + "traine"),
                booleen(c, f + "scintillement"), entier(c, f + "ecart-ticks", 1), decimal(c, f + "hauteur", 0, 8),
                decimal(c, f + "ecart", 0, 4));
        return new Fete(entier(c, "fete.distance", 1), paliers, decimal(c, "fete.pulsation-echelle", 1, 2), pulsationTicks,
                bandeau, compteur, pieces, lesFeux);
    }

    private static Tension tension(ConfigurationSection c) {
        Set<String> ids = c.get("tension.paliers") instanceof ConfigurationSection section ? section.getKeys(false) : Set.of();
        List<PalierTension> paliers = new ArrayList<>();
        Set<Integer> seuils = new LinkedHashSet<>();
        for (String id : ids) {
            String cle = "tension.paliers." + id + ".";
            BigDecimal seuil = nombre(c, cle + "a-partir-de");
            if (seuil.signum() <= 0 || seuil.scale() > 2 || seuil.compareTo(BigDecimal.valueOf(100_000)) > 0) {
                throw new IllegalArgumentException(cle + "a-partir-de doit aller de plus de 0 à 100000, deux décimales au plus ("
                        + seuil.toPlainString() + " lu)");
            }
            int centiemes = seuil.movePointRight(2).intValueExact();
            if (!seuils.add(centiemes)) {
                throw new IllegalArgumentException(cle + "a-partir-de est déjà le seuil d'un autre palier (" + seuil.toPlainString() + ")");
            }
            int ticks = entier(c, cle + "ticks", 0);
            if (ticks > 200) {
                throw new IllegalArgumentException(cle + "ticks doit aller de 0 à 200 (" + ticks + " lu)");
            }
            int ralenti = entier(c, cle + "ralenti-pas-ticks", 1);
            if (ralenti > 20) {
                throw new IllegalArgumentException(cle + "ralenti-pas-ticks doit aller de 1 à 20 (" + ralenti + " lu)");
            }
            String lueur = texte(c, cle + "lueur").trim();
            int debut = entier(c, cle + "battement-debut-ticks", 0);
            int fin = entier(c, cle + "battement-fin-ticks", 0);
            if ((debut == 0) != (fin == 0)) {
                throw new IllegalArgumentException(cle + "battement-debut-ticks et battement-fin-ticks valent 0 ensemble, ou aucun des deux");
            }
            paliers.add(new PalierTension(id, centiemes, ticks, ralenti, lueur.isEmpty() ? null : rgb(cle + "lueur", lueur), debut, fin));
        }
        paliers.sort(java.util.Comparator.comparingInt(PalierTension::aPartirDeCentiemes));
        return new Tension(paliers, son(c, "tension.battement"));
    }

    /** Une couleur écrite #RRGGBB, rendue en RGB. */
    private static int rgb(String cle, String valeur) {
        if (!valeur.matches("#[0-9A-Fa-f]{6}")) {
            throw new IllegalArgumentException(cle + " s'écrit #RRGGBB, un # et six chiffres hexadécimaux (« " + valeur + " » lu)");
        }
        return Integer.parseInt(valeur.substring(1), 16);
    }

    /** Une liste de couleurs #RRGGBB ; vide quand la clé est une liste vide. */
    private static List<Integer> couleursRgb(ConfigurationSection c, String cle) {
        if (!c.isList(cle)) {
            throw new IllegalArgumentException(cle + " doit être une liste de couleurs #RRGGBB");
        }
        List<Integer> couleurs = new ArrayList<>();
        for (String ecrite : c.getStringList(cle)) {
            couleurs.add(rgb(cle, ecrite.trim()));
        }
        return List.copyOf(couleurs);
    }

    /** Les particules « NOM;nombre;écart x;écart y;écart z;vitesse » d'une liste ; seulement celles qui ne demandent rien d'autre. */
    private static List<Particules> particules(ConfigurationSection c, String cle) {
        if (!c.isList(cle)) {
            throw new IllegalArgumentException(cle + " doit être une liste (vide pour aucune particule)");
        }
        List<Particules> liste = new ArrayList<>();
        for (String ecrite : c.getStringList(cle)) {
            String[] m = ecrite.split(";", -1);
            String attendu = cle + " s'écrit « NOM;nombre;écart x;écart y;écart z;vitesse » (« " + ecrite + " » lu)";
            if (m.length != 6) {
                throw new IllegalArgumentException(attendu);
            }
            String nom = m[0].trim().toUpperCase(java.util.Locale.ROOT);
            org.bukkit.Particle particule;
            try {
                particule = org.bukkit.Particle.valueOf(nom);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(cle + " écrit la particule « " + nom + " », que Minecraft ne connaît pas");
            }
            if (particule.getDataType() != Void.class) {
                throw new IllegalArgumentException(cle + " écrit la particule « " + nom + " », qui demande une couleur ou un objet :"
                        + " prends-en une qui ne demande rien");
            }
            try {
                int nombre = Integer.parseInt(m[1].trim());
                double x = Double.parseDouble(m[2].trim());
                double y = Double.parseDouble(m[3].trim());
                double z = Double.parseDouble(m[4].trim());
                double vitesse = Double.parseDouble(m[5].trim());
                if (nombre < 1 || nombre > 200 || x < 0 || y < 0 || z < 0 || x > 4 || y > 4 || z > 4 || vitesse < 0 || vitesse > 2) {
                    throw new IllegalArgumentException(cle + " : de 1 à 200 particules, des écarts de 0 à 4 et une vitesse de 0 à 2 (« "
                            + ecrite + " » lu)");
                }
                liste.add(new Particules(nom, nombre, x, y, z, vitesse));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(attendu);
            }
        }
        return List.copyOf(liste);
    }

    /** Les sons « tick:NOM;volume;hauteur » d'une liste, rangés par tick. */
    private static List<SonDate> sonsDates(ConfigurationSection c, String cle) {
        if (!c.isList(cle)) {
            throw new IllegalArgumentException(cle + " doit être une liste (vide pour aucun son)");
        }
        List<SonDate> sons = new ArrayList<>();
        for (String ecrit : c.getStringList(cle)) {
            int deuxPoints = ecrit.indexOf(':');
            if (deuxPoints <= 0) {
                throw new IllegalArgumentException(cle + " s'écrit « tick:NOM;volume;hauteur » (« " + ecrit + " » lu)");
            }
            int tick;
            try {
                tick = Integer.parseInt(ecrit.substring(0, deuxPoints).trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(cle + " s'écrit « tick:NOM;volume;hauteur » (« " + ecrit + " » lu)");
            }
            if (tick < 0 || tick > 200) {
                throw new IllegalArgumentException(cle + " : le tick d'un son va de 0 à 200 (« " + ecrit + " » lu)");
            }
            sons.add(new SonDate(tick, sonEcrit(cle, ecrit.substring(deuxPoints + 1))));
        }
        sons.sort(java.util.Comparator.comparingInt(SonDate::tick));
        return List.copyOf(sons);
    }

    /** Les commissions : 1 à 6 entiers distincts de 1 à 50, rangés du plus petit au plus grand, chacun au moins la taxe du serveur. */
    private static List<Integer> commissions(ConfigurationSection c, BigDecimal taxe) {
        List<?> ecrites = c.getList("pile-ou-face.commissions");
        if (ecrites == null || ecrites.isEmpty() || ecrites.size() > 6) {
            throw new IllegalArgumentException("pile-ou-face.commissions doit proposer de 1 à 6 commissions");
        }
        List<Integer> commissions = new ArrayList<>(ecrites.size());
        for (Object ecrite : ecrites) {
            int commission;
            try {
                commission = Integer.parseInt(String.valueOf(ecrite).trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("pile-ou-face.commissions doit être une liste de nombres entiers (« " + ecrite
                        + " » lu)");
            }
            if (commission < 1 || commission > 50) {
                throw new IllegalArgumentException("pile-ou-face.commissions doit aller de 1 à 50 (" + commission + " lu)");
            }
            if (BigDecimal.valueOf(commission).compareTo(taxe) < 0) {
                throw new IllegalArgumentException("pile-ou-face.commissions écrit " + commission + ", moins que taxe.pourcent ("
                        + taxe.toPlainString() + "), or la taxe est prise sur la commission");
            }
            if (commissions.contains(commission)) {
                throw new IllegalArgumentException("pile-ou-face.commissions écrit deux fois la commission " + commission);
            }
            commissions.add(commission);
        }
        Collections.sort(commissions);
        return List.copyOf(commissions);
    }

    private static Roulette roulette(ConfigurationSection c) {
        String bille = "roulette.bille.";
        int roulement = entier(c, bille + "roulement-ticks", 1);
        int chute = entier(c, bille + "chute-ticks", 1);
        if (chute > roulement) {
            throw new IllegalArgumentException(bille + "chute-ticks (" + chute + ") ne peut pas dépasser " + bille
                    + "roulement-ticks (" + roulement + "), la bille ne tombe qu'une fois la roue arrêtée");
        }
        Bille b = new Bille(nonVide(c, bille + "objet"), plusQueZero(c, bille + "grossissement", 10),
                entier(c, bille + "lancer-ticks", 0), roulement, chute, entier(c, bille + "tours", 1),
                decimal(c, bille + "rebond", 0, 4), entier(c, bille + "pas-ticks", 1));
        String numero = "roulette.numero-sorti.";
        NumeroSorti n = new NumeroSorti(decimal(c, numero + "hauteur", 0, 4), plusQueZero(c, numero + "taille", 10),
                couleur(c, numero + "fond-rouge"), couleur(c, numero + "fond-noir"), couleur(c, numero + "fond-vert"));
        String geant = "roulette.decompte-geant.";
        DecompteGeant g = new DecompteGeant(booleen(c, geant + "actif"), plusQueZero(c, geant + "taille", 10),
                couleur(c, geant + "fond"), entier(c, geant + "fin-secondes", 0));
        return new Roulette(entier(c, "roulette.distance-barre", 1), b, n, g, entier(c, "roulette.tic-dernieres-secondes", 0));
    }

    private static Rouleaux rouleaux(ConfigurationSection c) {
        String section = "animation.rouleaux.";
        double decollement = decimal(c, section + "decollement", 0, 0.2);
        double remplissage = decimal(c, section + "remplissage", 0, 1);
        if (remplissage <= 0) {
            throw new IllegalArgumentException(section + "remplissage doit être plus grand que 0 (" + ecrit(remplissage) + " lu)");
        }
        int pas = entier(c, section + "pas-ticks", 1);
        List<Integer> arrets = arrets(c, section + "arrets-ticks");
        if (arrets.getFirst() < pas) {
            throw new IllegalArgumentException(section + "arrets-ticks ne peut pas arrêter le premier rouleau (" + arrets.getFirst()
                    + ") avant son premier pas, " + section + "pas-ticks (" + pas + ")");
        }
        return new Rouleaux(decollement, remplissage, pas, arrets, entier(c, section + "suspense-ticks", 0),
                entier(c, section + "fixation-ticks", 0), decimal(c, section + "decalage", 0, 0.5));
    }

    /** Trois nombres entiers de 0 ou plus, qui montent strictement. */
    private static List<Integer> arrets(ConfigurationSection c, String cle) {
        List<?> ecrits = c.getList(cle);
        if (ecrits == null) {
            throw new IllegalArgumentException(cle + " est absente");
        }
        String attendu = cle + " veut trois nombres entiers qui montent, un par rouleau de gauche à droite (" + ecrits + " lu)";
        if (ecrits.size() != 3) {
            throw new IllegalArgumentException(attendu);
        }
        List<Integer> arrets = new ArrayList<>(3);
        for (Object ecrit : ecrits) {
            int tick;
            try {
                tick = Integer.parseInt(String.valueOf(ecrit).trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(attendu);
            }
            if (tick < 0 || (!arrets.isEmpty() && tick <= arrets.getLast())) {
                throw new IllegalArgumentException(attendu);
            }
            arrets.add(tick);
        }
        return List.copyOf(arrets);
    }

    private static BaseConfig base(ConfigurationSection c) {
        BaseConfig base = new BaseConfig(nonVide(c, "base-de-donnees.hote"), entier(c, "base-de-donnees.port", 1),
                nonVide(c, "base-de-donnees.nom"), nonVide(c, "base-de-donnees.utilisateur"),
                texte(c, "base-de-donnees.mot-de-passe"), texte(c, "base-de-donnees.prefixe"));
        if (base.port() > 65_535) {
            throw new IllegalArgumentException("base-de-donnees.port ne peut pas dépasser 65535 (" + base.port() + " lu)");
        }
        if (!base.prefixe().matches("[a-z0-9_]{0,32}")) {
            throw new IllegalArgumentException("base-de-donnees.prefixe accepte des lettres minuscules, des chiffres et _ (32 au plus)");
        }
        return base;
    }

    /** Mises lues avec Prix.lire sous {@code cle}, rangées de la plus petite à la plus grande ; une mise nulle ou écrite deux fois est refusée. */
    private static List<Long> mises(ConfigurationSection c, String cle) {
        List<String> saisies = c.getStringList(cle);
        if (saisies.isEmpty()) {
            throw new IllegalArgumentException(cle + " doit proposer au moins une mise");
        }
        List<Long> mises = new ArrayList<>(saisies.size());
        for (String saisie : saisies) {
            long mise = montant(cle, saisie);
            if (mises.contains(mise)) {
                throw new IllegalArgumentException(cle + " écrit deux fois la mise « " + saisie + " »");
            }
            mises.add(mise);
        }
        Collections.sort(mises);
        return List.copyOf(mises);
    }

    private static long montant(ConfigurationSection c, String cle) {
        return montant(cle, texte(c, cle));
    }

    /** Comme {@link #montant(ConfigurationSection, String)}, mais 0 est permis : le prix n'a alors pas ce paiement. */
    private static long montantOuZero(ConfigurationSection c, String cle) {
        String saisie = texte(c, cle);
        long centimes;
        try {
            centimes = Prix.lire(saisie);
        } catch (PrixInvalide e) {
            throw new IllegalArgumentException(cle + " doit être un montant valable (« " + saisie + " » lu)");
        }
        return centimes;
    }

    private static long montant(String cle, String saisie) {
        long centimes;
        try {
            centimes = Prix.lire(saisie);
        } catch (PrixInvalide e) {
            throw new IllegalArgumentException(cle + " doit être un montant valable (« " + saisie + " » lu)");
        }
        if (centimes <= 0) {
            throw new IllegalArgumentException(cle + " doit être plus grand que 0 (« " + saisie + " » lu)");
        }
        return centimes;
    }

    /**
     * Les sons du fichier du serveur et ceux de la copie du jar : un son que le fichier du serveur n'écrit pas reprend celui
     * du jar, un son qu'il ajoute est gardé.
     */
    private static Map<String, Son> sons(ConfigurationSection c) {
        Set<String> noms = new LinkedHashSet<>();
        if (c.get("sons") instanceof ConfigurationSection ecrits) {
            noms.addAll(ecrits.getKeys(false));
        }
        Configuration defauts = c.getRoot() == null ? null : c.getRoot().getDefaults();
        if (defauts != null && defauts.get("sons") instanceof ConfigurationSection livres) {
            noms.addAll(livres.getKeys(false));
        }
        Map<String, Son> sons = new LinkedHashMap<>();
        for (String nom : noms) {
            sons.put(nom, son(c, "sons." + nom));
        }
        return Collections.unmodifiableMap(sons);
    }

    private static Son son(ConfigurationSection c, String cle) {
        return sonEcrit(cle, texte(c, cle));
    }

    /** Un son écrit « NOM;volume;hauteur » sous {@code cle}. */
    private static Son sonEcrit(String cle, String texte) {
        String[] morceaux = texte.split(";", -1);
        String attendu = cle + " s'écrit « NOM;volume;hauteur » (« " + texte + " » lu)";
        if (morceaux.length != 3 || !morceaux[0].trim().matches("[A-Za-z0-9_.:/-]+")) {
            throw new IllegalArgumentException(attendu);
        }
        float volume;
        float hauteur;
        try {
            volume = Float.parseFloat(morceaux[1].trim());
            hauteur = Float.parseFloat(morceaux[2].trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(attendu);
        }
        if (!(volume >= 0) || Float.isInfinite(volume)) {
            throw new IllegalArgumentException(cle + " veut un volume de 0 ou plus (« " + texte + " » lu)");
        }
        if (!(hauteur >= 0.5f && hauteur <= 2f)) {
            throw new IllegalArgumentException(cle + " veut une hauteur de 0.5 à 2 (« " + texte + " » lu)");
        }
        return new Son(morceaux[0].trim(), volume, hauteur);
    }

    /** Les valeurs absentes du fichier du serveur viennent de la copie du jar (valeurs par défaut) : jamais de défaut ici. */
    private static String texte(ConfigurationSection c, String cle) {
        String valeur = c.getString(cle);
        if (valeur == null) {
            throw new IllegalArgumentException(cle + " est absente");
        }
        return valeur;
    }

    private static String nonVide(ConfigurationSection c, String cle) {
        String valeur = texte(c, cle).trim();
        if (valeur.isEmpty()) {
            throw new IllegalArgumentException(cle + " ne peut pas être vide");
        }
        return valeur;
    }

    private static boolean booleen(ConfigurationSection c, String cle) {
        String valeur = texte(c, cle).trim();
        if (valeur.equalsIgnoreCase("true")) {
            return true;
        }
        if (valeur.equalsIgnoreCase("false")) {
            return false;
        }
        throw new IllegalArgumentException(cle + " doit être true ou false (« " + valeur + " » lu)");
    }

    private static int entier(ConfigurationSection c, String cle, int minimum) {
        String valeur = texte(c, cle).trim();
        int nombre;
        try {
            nombre = Integer.parseInt(valeur);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(cle + " doit être un nombre entier (« " + valeur + " » lu)");
        }
        if (nombre < minimum) {
            throw new IllegalArgumentException(minimum == 0 ? cle + " ne peut pas être négatif (" + nombre + " lu)"
                    : cle + " doit être plus grand que " + (minimum - 1) + " (" + nombre + " lu)");
        }
        return nombre;
    }

    /** Un nombre entier de {@code minimum} à {@code maximum}, bornes comprises. */
    private static int entier(ConfigurationSection c, String cle, int minimum, int maximum) {
        int nombre = entier(c, cle, minimum);
        if (nombre > maximum) {
            throw new IllegalArgumentException(cle + " doit aller de " + minimum + " à " + maximum + " (" + nombre + " lu)");
        }
        return nombre;
    }

    /** Un nombre décimal de {@code min} à {@code max}, bornes comprises. */
    private static double decimal(ConfigurationSection c, String cle, double min, double max) {
        String valeur = texte(c, cle).trim();
        double nombre;
        try {
            nombre = Double.parseDouble(valeur);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(cle + " doit être un nombre (« " + valeur + " » lu)");
        }
        if (!(nombre >= min && nombre <= max)) {
            throw new IllegalArgumentException(cle + " doit aller de " + ecrit(min) + " à " + ecrit(max) + " (" + valeur + " lu)");
        }
        return nombre;
    }

    /** Un nombre décimal de plus de 0 à {@code max}, borne haute comprise. */
    private static double plusQueZero(ConfigurationSection c, String cle, double max) {
        double nombre = decimal(c, cle, 0, max);
        if (nombre <= 0) {
            throw new IllegalArgumentException(cle + " doit être plus grand que 0 (" + ecrit(nombre) + " lu)");
        }
        return nombre;
    }

    /** Une couleur écrite #AARRGGBB (opacité, rouge, vert, bleu), rendue en ARGB. */
    private static int couleur(ConfigurationSection c, String cle) {
        String valeur = texte(c, cle).trim();
        if (!valeur.matches("#[0-9A-Fa-f]{8}")) {
            throw new IllegalArgumentException(cle + " s'écrit #AARRGGBB, un # et huit chiffres hexadécimaux (« " + valeur + " » lu)");
        }
        return (int) Long.parseLong(valeur.substring(1), 16);
    }

    /** Un nombre tel qu'on l'écrit dans config.yml : 0 et non 0.0. */
    private static String ecrit(double nombre) {
        return BigDecimal.valueOf(nombre).stripTrailingZeros().toPlainString();
    }

    /** Un nombre décimal gardé tel qu'il est écrit : 2 reste 2, 97.5 reste 97.5. */
    private static BigDecimal nombre(ConfigurationSection c, String cle) {
        String valeur = texte(c, cle).trim();
        try {
            return new BigDecimal(valeur);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(cle + " doit être un nombre (« " + valeur + " » lu)");
        }
    }

    private static BigDecimal pourcent(ConfigurationSection c, String cle) {
        BigDecimal valeur = nombre(c, cle);
        if (valeur.signum() < 0 || valeur.compareTo(CENT) > 0) {
            throw new IllegalArgumentException(cle + " doit aller de 0 à 100 (" + valeur.toPlainString() + " lu)");
        }
        return valeur;
    }
}
