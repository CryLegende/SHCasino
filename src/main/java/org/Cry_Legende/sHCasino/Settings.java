package org.Cry_Legende.sHCasino;

import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.prix.PrixInvalide;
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
 * @param reconciliation  vrai quand le casino rend, au démarrage, la caisse des îles que SuperiorSkyblock2 ne connaît plus
 * @param delaiReconciliationTicks attente après la mise en route avant cette remise en ordre, en ticks
 * @param attente         ce que les deux attentes (mises de la roulette, duel de Pile ou Face) ont en commun : la barre qui se vide
 */
public record Settings(String serveur, BaseConfig base, String permissionJouer, boolean confirmationPremierClic,
                       int confirmationSecondes, int clicMaintenuMs, int relacheMs, int refusIntervalleMs, int maxOuvertesParIle, List<Long> mises, long miseParDefaut,
                       String profilSousParDefaut, String profilRouletteParDefaut, BigDecimal taxePourcent,
                       BigDecimal retourMinimum, BigDecimal retourMaximum, int grosGainMultiplicateur,
                       int decompteRouletteSecondes, int jetonsMaxParJoueur, int resultatRouletteSecondes,
                       int distanceRendu, int distanceSymboles, int distanceEtiquette, double echelleEtiquette, int delaiGainsDusTicks,
                       int refusBaseSecondes, int verificationVerrouSecondes, int reessaiBaseSecondes,
                       int reessaiBasePlafondSecondes, boolean aveuglerPendantDialogues, Map<String, Son> sons, Rouleaux rouleaux,
                       Roulette roulette, PileOuFace pileOuFace, boolean reconciliation, int delaiReconciliationTicks,
                       Attente attente) {

    public record BaseConfig(String hote, int port, String nom, String utilisateur, String motDePasse, String prefixe) {
    }

    /** Un son écrit « NOM;volume;hauteur ». */
    public record Son(String cle, float volume, float hauteur) {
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
     */
    public record PileOuFace(List<Long> mises, List<Integer> commissions, int commissionParDefaut, int attenteSecondes,
                             int resultatSecondes, Vol vol, PieceEnAttente attente, int ticDernieresSecondes) {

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
                taxe, retourMinimum, retourMaximum,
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
                sons(c), rouleaux(c), roulette(c), pileOuFace(c, taxe),
                booleen(c, "suivi.reconciliation"), entier(c, "suivi.reconciliation-delai-ticks", 0), attente(c));
    }

    private static PileOuFace pileOuFace(ConfigurationSection c, BigDecimal taxe) {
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
                entier(c, "pile-ou-face.tic-dernieres-secondes", 0));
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
        String texte = texte(c, cle);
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
