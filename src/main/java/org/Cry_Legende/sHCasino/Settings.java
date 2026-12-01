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
 * @param sons            sons du plugin par nom, le nom du son de Minecraft restant du texte jusqu'au moment de le jouer
 */
public record Settings(String serveur, BaseConfig base, String permissionJouer, boolean confirmationPremierClic,
                       int confirmationSecondes, int clicMaintenuMs, int relacheMs, int refusIntervalleMs, int maxOuvertesParIle, List<Long> mises, long miseParDefaut,
                       String profilSousParDefaut, String profilRouletteParDefaut, BigDecimal taxePourcent,
                       BigDecimal retourMinimum, BigDecimal retourMaximum, int grosGainMultiplicateur,
                       int decompteRouletteSecondes, int jetonsMaxParJoueur, int resultatRouletteSecondes,
                       int distanceRendu, int distanceEtiquette, int delaiGainsDusTicks, int refusBaseSecondes,
                       int verificationVerrouSecondes, int reessaiBaseSecondes, int reessaiBasePlafondSecondes,
                       boolean aveuglerPendantDialogues, Map<String, Son> sons) {

    public record BaseConfig(String hote, int port, String nom, String utilisateur, String motDePasse, String prefixe) {
    }

    /** Un son écrit « NOM;volume;hauteur ». */
    public record Son(String cle, float volume, float hauteur) {
    }

    private static final BigDecimal CENT = BigDecimal.valueOf(100);

    public static Settings lire(ConfigurationSection c) {
        String serveur = nonVide(c, "serveur");
        BaseConfig base = base(c);
        List<Long> mises = mises(c);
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
                entier(c, "rendu.distance-etiquette", 1),
                entier(c, "gains-dus.delai-connexion-ticks", 0),
                entier(c, "base.refus-apres-secondes", 1),
                entier(c, "base.verification-verrou-secondes", 1),
                reessai, reessaiPlafond,
                booleen(c, "aveugler-pendant-dialogues"),
                sons(c));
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

    /** Mises lues avec Prix.lire, rangées de la plus petite à la plus grande ; une mise nulle ou écrite deux fois est refusée. */
    private static List<Long> mises(ConfigurationSection c) {
        List<String> saisies = c.getStringList("machines.mises");
        if (saisies.isEmpty()) {
            throw new IllegalArgumentException("machines.mises doit proposer au moins une mise");
        }
        List<Long> mises = new ArrayList<>(saisies.size());
        for (String saisie : saisies) {
            long mise = montant("machines.mises", saisie);
            if (mises.contains(mise)) {
                throw new IllegalArgumentException("machines.mises écrit deux fois la mise « " + saisie + " »");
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
