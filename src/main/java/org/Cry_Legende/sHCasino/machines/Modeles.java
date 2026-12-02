package org.Cry_Legende.sHCasino.machines;

import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.Cry_Legende.sHCasino.jeux.cascade.Chemin;
import org.Cry_Legende.sHCasino.jeux.roulette.ChargeurRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.Roue;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lecture de modeles.yml : quels modèles BDC sont des jeux, et où sont leurs repères. Un fichier qui se contredit est
 * refusé en entier, en nommant le modèle fautif ; le rechargement garde alors l'ancienne configuration.
 */
public final class Modeles {

    /** Nom du fichier, dans le dossier du plugin et dans le jar. */
    public static final String FICHIER = "modeles.yml";

    public static final String MACHINE_A_SOUS = "machine-a-sous";
    public static final String ROULETTE = "roulette";
    public static final String PILE_OU_FACE = "pile-ou-face";
    public static final String CASCADE = "cascade";

    /** Les jeux qu'un modèle peut porter. */
    public static final List<String> JEUX = List.of(MACHINE_A_SOUS, ROULETTE, PILE_OU_FACE, CASCADE);

    private static final List<String> POSITIONS = List.of("gauche", "milieu", "droite");
    private static final String SENS_INVERSE = "sens-inverse";
    private static final String MEME_SENS = "meme-sens";

    private Modeles() {
    }

    /**
     * Lit tous les modèles du fichier, dans l'ordre où il les écrit. Un modèle refusé (jeu inconnu, durée nulle, repère
     * illisible, rouleaux absents, roue qui se contredit, roue sur laquelle aucun profil de {@code profilsRoulette} ne
     * tient) lève {@link ProfilInvalide}, dont le message nomme le fichier et le modèle.
     */
    public static Map<String, Modele> charger(YamlConfiguration fichier, Map<String, ProfilRoulette> profilsRoulette)
            throws ProfilInvalide {
        Map<String, Modele> modeles = new LinkedHashMap<>();
        for (String id : fichier.getKeys(false)) {
            ConfigurationSection s = fichier.getConfigurationSection(id);
            if (s == null) {
                throw refus(id, "n'est pas décrit");
            }
            String jeu = texte(s, id, "jeu");
            if (!JEUX.contains(jeu)) {
                throw refus(id, "a le jeu « " + jeu + " », qui n'existe pas (" + String.join(", ", JEUX) + ")");
            }
            String animation = texte(s, id, "animation");
            int duree = duree(s, id);
            double etiquette = positif(s, id, "etiquette-hauteur");
            List<Modele.FenetreRouleau> rouleaux = jeu.equals(MACHINE_A_SOUS) ? rouleaux(s, id) : List.of();
            Modele.RoueDessinee roue = jeu.equals(ROULETTE) ? roue(s, id) : null;
            Modele.BilleDessinee bille = jeu.equals(ROULETTE) ? bille(s, id) : null;
            Modele.PieceDessinee piece = jeu.equals(PILE_OU_FACE) ? piece(s, id, duree) : null;
            Vecteur bac = jeu.equals(MACHINE_A_SOUS) && s.isConfigurationSection("bac") ? vecteur(s, id, "bac") : null;
            // la fête et la tension se jouent aussi sur le modèle d'une Cascade
            boolean fete = jeu.equals(MACHINE_A_SOUS) || jeu.equals(CASCADE);
            java.util.Map<String, String> animationsFete = fete ? animationsParPalier(s, "animations-fete") : java.util.Map.of();
            java.util.Map<String, String> animationsTension = fete ? animationsParPalier(s, "animations-tension")
                    : java.util.Map.of();
            Modele.CascadeDessinee cascade = jeu.equals(CASCADE) ? cascade(s, id, duree) : null;
            Modele modele = new Modele(id, jeu, animation, duree, etiquette, rouleaux, roue, bille, piece, bac, animationsFete,
                    animationsTension, cascade);
            if (roue != null && profilsPossibles(modele, profilsRoulette).isEmpty()) {
                throw refus(id, "a une roue sur laquelle aucun profil de " + ChargeurRoulette.FICHIER + " ne tient");
            }
            modeles.put(id, modele);
        }
        return Collections.unmodifiableMap(modeles);
    }

    /**
     * Les identifiants des profils de roulette (dans l'ordre de leur fichier) dont toutes les cases sont peintes sur la
     * roue de ce modèle ; vide pour un modèle sans roue.
     */
    public static List<String> profilsPossibles(Modele modele, Map<String, ProfilRoulette> profilsRoulette) {
        if (modele.roue() == null) {
            return List.of();
        }
        Set<String> peintes = Set.copyOf(modele.roue().cases());
        List<String> possibles = new ArrayList<>();
        for (ProfilRoulette profil : profilsRoulette.values()) {
            if (peintes.containsAll(profil.roue().cases())) {
                possibles.add(profil.id());
            }
        }
        return List.copyOf(possibles);
    }

    /**
     * Une roulette neuve reçoit le profil par défaut de config.yml, quel que soit son modèle : ce profil doit donc tenir sur
     * la roue de chaque modèle de roulette. Lève {@link ProfilInvalide}, dont le message nomme le fichier et le premier
     * modèle sur lequel il ne tient pas, sinon.
     */
    public static void exigerProfilParDefaut(Map<String, Modele> modeles, Map<String, ProfilRoulette> profilsRoulette,
                                             String profilParDefaut) throws ProfilInvalide {
        ProfilRoulette profil = profilsRoulette.get(profilParDefaut);
        if (profil == null) {
            throw ProfilInvalide.duFichier(ChargeurRoulette.FICHIER, "le profil par défaut « " + profilParDefaut + " » n'existe pas");
        }
        for (Modele modele : modeles.values()) {
            if (modele.roue() == null) {
                continue;
            }
            Set<String> peintes = Set.copyOf(modele.roue().cases());
            for (String numero : profil.roue().cases()) {
                if (!peintes.contains(numero)) {
                    throw refus(modele.id(), "a une roue qui ne peint pas la case « " + numero + " » du profil de roulette par défaut « "
                            + profilParDefaut + " » (machines.profil-roulette de config.yml), une roulette neuve de ce modèle"
                            + " n'aurait aucun profil");
                }
            }
        }
    }

    /** Le profil que reçoit une machine neuve de ce jeu, d'après config.yml ; IllegalArgumentException pour un jeu inconnu. */
    public static String profilParDefaut(String jeu, Settings settings) {
        if (MACHINE_A_SOUS.equals(jeu)) {
            return settings.profilSousParDefaut();
        }
        if (ROULETTE.equals(jeu)) {
            return settings.profilRouletteParDefaut();
        }
        if (PILE_OU_FACE.equals(jeu)) {
            return String.valueOf(settings.pileOuFace().commissionParDefaut());
        }
        if (CASCADE.equals(jeu)) {
            return settings.profilCascadeParDefaut();
        }
        throw new IllegalArgumentException("le jeu « " + jeu + " » n'existe pas (" + String.join(", ", JEUX) + ")");
    }

    private static List<Modele.FenetreRouleau> rouleaux(ConfigurationSection s, String id) throws ProfilInvalide {
        ConfigurationSection section = s.getConfigurationSection("rouleaux");
        if (section == null || !section.getKeys(false).equals(Set.copyOf(POSITIONS))) {
            throw refus(id, "doit décrire ses rouleaux gauche, milieu et droite");
        }
        List<Modele.FenetreRouleau> fenetres = new ArrayList<>();
        for (String position : POSITIONS) {
            String base = "rouleaux." + position;
            fenetres.add(new Modele.FenetreRouleau(vecteur(s, id, base + ".centre"), positif(s, id, base + ".largeur"),
                    positif(s, id, base + ".hauteur")));
        }
        return fenetres;
    }

    private static Modele.RoueDessinee roue(ConfigurationSection s, String id) throws ProfilInvalide {
        if (s.getConfigurationSection("roue") == null) {
            throw refus(id, "doit décrire sa roue");
        }
        Vecteur centre = vecteur(s, id, "roue.centre");
        Vecteur axe = direction(s, id, "roue.axe").unitaire();
        Vecteur angle0 = direction(s, id, "roue.angle-0");
        Vecteur angle90 = direction(s, id, "roue.angle-90");
        String ecrit = s.getString("roue.cases");
        if (ecrit == null || ecrit.isBlank()) {
            throw refus(id, "n'a pas de roue.cases");
        }
        List<String> cases = List.of(ecrit.trim().split("\\s+"));
        try {
            new Roue(cases);
        } catch (IllegalArgumentException e) {
            throw refus(id, "a des roue.cases refusées, " + e.getMessage());
        }
        Double premiere = nombreOuNull(s, "roue.angle-premiere-case");
        if (premiere == null) {
            throw refus(id, "a pour roue.angle-premiere-case une valeur illisible (un nombre attendu)");
        }
        String rotation = texte(s, id, "roue.rotation");
        boolean inverse;
        if (rotation.equals(SENS_INVERSE)) {
            inverse = true;
        } else if (rotation.equals(MEME_SENS)) {
            inverse = false;
        } else {
            throw refus(id, "a la roue.rotation « " + rotation + " », qui n'existe pas (" + SENS_INVERSE + ", " + MEME_SENS + ")");
        }
        return new Modele.RoueDessinee(centre, axe, angle0, angle90, cases, premiere, inverse);
    }

    private static Modele.BilleDessinee bille(ConfigurationSection s, String id) throws ProfilInvalide {
        if (s.getConfigurationSection("bille") == null) {
            throw refus(id, "doit décrire sa bille");
        }
        return new Modele.BilleDessinee(positif(s, id, "bille.taille"), positif(s, id, "bille.hauteur"),
                positif(s, id, "bille.hauteur-piste"), positif(s, id, "bille.rayon-piste"), positif(s, id, "bille.rayon-case"));
    }

    private static Modele.PieceDessinee piece(ConfigurationSection s, String id, int dureeAnimation) throws ProfilInvalide {
        if (s.getConfigurationSection("piece") == null) {
            throw refus(id, "doit décrire sa pièce");
        }
        String texture = texte(s, id, "piece.texture");
        Vecteur centre = vecteur(s, id, "piece.centre");
        Vecteur echelle = vecteur(s, id, "piece.echelle");
        for (double composante : new double[] {echelle.x(), echelle.y(), echelle.z()}) {
            if (composante <= 0) {
                throw refus(id, "a pour piece.echelle une composante de " + ProfilInvalide.nombre(BigDecimal.valueOf(composante))
                        + ", il faut des nombres supérieurs à 0");
            }
        }
        Vecteur axe = direction(s, id, "piece.axe").unitaire();
        Double x = nombreOuNull(s, "piece.rotation-repos.x");
        Double y = nombreOuNull(s, "piece.rotation-repos.y");
        Double z = nombreOuNull(s, "piece.rotation-repos.z");
        Double w = nombreOuNull(s, "piece.rotation-repos.w");
        if (x == null || y == null || z == null || w == null) {
            throw refus(id, "a une piece.rotation-repos illisible (x, y, z et w attendus)");
        }
        double longueur = Math.sqrt(x * x + y * y + z * z + w * w);
        if (Math.abs(longueur - 1) > 0.001) {
            throw refus(id, "a une piece.rotation-repos qui n'est pas unitaire (longueur " + ProfilInvalide.nombre(BigDecimal.valueOf(longueur))
                    + ", il en faut une de 1)");
        }
        Modele.Rotation repos = new Modele.Rotation(x / longueur, y / longueur, z / longueur, w / longueur);
        String dessus = texte(s, id, "piece.dessus");
        if (!dessus.equals("pile") && !dessus.equals("face")) {
            throw refus(id, "a le piece.dessus « " + dessus + " », qui n'existe pas (pile, face)");
        }
        double hauteurVol = positif(s, id, "piece.hauteur-vol");
        Double lancement = nombreOuNull(s, "piece.lancement-ticks");
        if (lancement == null || lancement != Math.rint(lancement) || lancement < 0 || lancement > dureeAnimation) {
            throw refus(id, "a pour piece.lancement-ticks une valeur qui n'est pas un nombre entier de 0 à " + dureeAnimation
                    + " (la pièce part pendant l'animation de clic)");
        }
        return new Modele.PieceDessinee(texture, centre, echelle, repos, dessus, axe, hauteurVol, lancement.intValue());
    }

    /**
     * Le champ de picots d'une Cascade : le plan de la bille, la trémie, les huit rangées de picots et les neuf bacs. Le jeu en
     * fixe le nombre (huit rebonds, neuf bacs) ; le modèle en donne les repères, qui doivent s'accorder : le centre de chaque bac
     * est où la bille arrive après ses rebonds, à l'écart de picots près.
     */
    private static Modele.CascadeDessinee cascade(ConfigurationSection s, String id, int dureeAnimation) throws ProfilInvalide {
        if (s.getConfigurationSection("cascade") == null) {
            throw refus(id, "doit décrire sa cascade");
        }
        double planZ = nombre(s, id, "cascade.plan.z");
        double xMin = nombre(s, id, "cascade.plan.x-min");
        double xMax = nombre(s, id, "cascade.plan.x-max");
        if (xMin >= xMax) {
            throw refus(id, "a un cascade.plan.x-min (" + ProfilInvalide.nombre(BigDecimal.valueOf(xMin))
                    + ") qui n'est pas plus petit que cascade.plan.x-max (" + ProfilInvalide.nombre(BigDecimal.valueOf(xMax)) + ")");
        }
        double cote = positif(s, id, "cascade.bille-cote");
        Vecteur entree = vecteur(s, id, "cascade.tremie.entree");
        Vecteur gorge = s.isConfigurationSection("cascade.tremie.gorge") ? vecteur(s, id, "cascade.tremie.gorge") : null;
        Vecteur depart = vecteur(s, id, "cascade.tremie.depart");
        Double lacher = nombreOuNull(s, "cascade.tremie.lacher-ticks");
        if (lacher == null || lacher != Math.rint(lacher) || lacher < 0 || lacher > dureeAnimation) {
            throw refus(id, "a pour cascade.tremie.lacher-ticks une valeur qui n'est pas un nombre entier de 0 à " + dureeAnimation
                    + " (la trémie lâche la bille pendant l'animation de clic)");
        }
        double pasX = positif(s, id, "cascade.picots.pas-x");
        double rayonPicot = positif(s, id, "cascade.picots.rayon");
        List<?> ecrites = s.getList("cascade.picots.hauteurs");
        if (ecrites == null || ecrites.size() != Chemin.RANGEES) {
            throw refus(id, "doit écrire cascade.picots.hauteurs, la hauteur du picot de chacune de ses " + Chemin.RANGEES
                    + " rangées" + (ecrites == null ? "" : " (" + ecrites.size() + " données)"));
        }
        List<Double> hauteurs = new ArrayList<>(Chemin.RANGEES);
        for (Object ecrite : ecrites) {
            if (!(ecrite instanceof Number n) || !Double.isFinite(n.doubleValue())) {
                throw refus(id, "a pour cascade.picots.hauteurs une valeur illisible (« " + ecrite + " », un nombre attendu)");
            }
            hauteurs.add(n.doubleValue());
        }
        ConfigurationSection bacsEcrits = s.getConfigurationSection("cascade.bacs");
        if (bacsEcrits == null || bacsEcrits.getKeys(false).size() != Chemin.BACS) {
            throw refus(id, "doit décrire ses " + Chemin.BACS + " bacs, de 1 (le premier à gauche du joueur) à " + Chemin.BACS
                    + " dans cascade.bacs");
        }
        List<Modele.Bac> bacs = new ArrayList<>(Chemin.BACS);
        for (int k = 0; k < Chemin.BACS; k++) {
            String cle = "cascade.bacs." + (k + 1);
            if (!s.isConfigurationSection(cle)) {
                throw refus(id, "n'a pas de bac " + (k + 1) + " dans cascade.bacs");
            }
            Vecteur centre = vecteur(s, id, cle + ".centre");
            Vecteur etiquette = vecteur(s, id, cle + ".etiquette");
            double attendu = depart.x() + (Chemin.BACS / 2 - k) * pasX;
            if (Math.abs(centre.x() - attendu) > 0.05) {
                throw refus(id, "a un bac " + (k + 1) + " centré en x = " + ProfilInvalide.nombre(BigDecimal.valueOf(centre.x()))
                        + " quand la bille y arrive en x = " + ProfilInvalide.nombre(BigDecimal.valueOf(attendu))
                        + " (le départ de la trémie et cascade.picots.pas-x)");
            }
            if (centre.x() < xMin || centre.x() > xMax) {
                throw refus(id, "a un bac " + (k + 1) + " hors de cascade.plan (x-min à x-max)");
            }
            bacs.add(new Modele.Bac(centre, etiquette));
        }
        return new Modele.CascadeDessinee(planZ, xMin, xMax, cote, entree, gorge, depart, lacher.intValue(), pasX, rayonPicot,
                hauteurs, bacs);
    }

    /** Un nombre fini sous {@code cle}, négatif ou non. */
    private static double nombre(ConfigurationSection s, String id, String cle) throws ProfilInvalide {
        Double valeur = nombreOuNull(s, cle);
        if (valeur == null) {
            throw refus(id, "a pour " + cle + " une valeur illisible (un nombre attendu)");
        }
        return valeur;
    }

    private static int duree(ConfigurationSection s, String id) throws ProfilInvalide {
        Double lu = nombreOuNull(s, "duree-animation-ticks");
        if (lu == null || lu != Math.rint(lu) || Math.abs(lu) > Integer.MAX_VALUE) {
            throw refus(id, "a pour duree-animation-ticks une valeur illisible (un nombre entier attendu)");
        }
        int duree = lu.intValue();
        if (duree < 1) {
            throw refus(id, "a une duree-animation-ticks de " + duree + ", il en faut au moins 1");
        }
        return duree;
    }

    /** Palier → nom d'animation BDC sous {@code cle} ; vide quand la section manque, une valeur vide est laissée de côté. */
    private static java.util.Map<String, String> animationsParPalier(ConfigurationSection s, String cle) {
        java.util.Map<String, String> animations = new java.util.LinkedHashMap<>();
        if (s.isConfigurationSection(cle)) {
            ConfigurationSection section = s.getConfigurationSection(cle);
            for (String palier : section.getKeys(false)) {
                String nom = section.getString(palier, "").trim();
                if (!nom.isEmpty()) {
                    animations.put(palier, nom);
                }
            }
        }
        return animations;
    }

    /** Un repère de trois nombres (x, y, z) sous {@code cle}. */
    private static Vecteur vecteur(ConfigurationSection s, String id, String cle) throws ProfilInvalide {
        Double x = nombreOuNull(s, cle + ".x");
        Double y = nombreOuNull(s, cle + ".y");
        Double z = nombreOuNull(s, cle + ".z");
        if (x == null || y == null || z == null) {
            throw refus(id, "a un repère " + cle + " illisible (x, y et z attendus)");
        }
        return new Vecteur(x, y, z);
    }

    /** Une direction : un repère qui n'est pas nul. */
    private static Vecteur direction(ConfigurationSection s, String id, String cle) throws ProfilInvalide {
        Vecteur v = vecteur(s, id, cle);
        if (!(v.longueur() > 0)) {
            throw refus(id, "a un repère " + cle + " nul, il lui faut une direction");
        }
        return v;
    }

    private static String texte(ConfigurationSection s, String id, String cle) throws ProfilInvalide {
        String valeur = s.getString(cle);
        if (valeur == null || valeur.isBlank()) {
            throw refus(id, "n'a pas de " + cle);
        }
        return valeur.trim();
    }

    private static double positif(ConfigurationSection s, String id, String cle) throws ProfilInvalide {
        Double valeur = nombreOuNull(s, cle);
        if (valeur == null) {
            throw refus(id, "a pour " + cle + " une valeur illisible (un nombre attendu)");
        }
        if (valeur <= 0) {
            throw refus(id, "a pour " + cle + " " + ProfilInvalide.nombre(BigDecimal.valueOf(valeur))
                    + ", il faut un nombre supérieur à 0");
        }
        return valeur;
    }

    /** Le nombre écrit sous {@code cle}, ou null quand il manque, n'est pas un nombre ou n'est pas fini. */
    private static Double nombreOuNull(ConfigurationSection s, String cle) {
        return s.get(cle) instanceof Number n && Double.isFinite(n.doubleValue()) ? n.doubleValue() : null;
    }

    private static ProfilInvalide refus(String id, String detail) {
        return ProfilInvalide.duFichier(FICHIER, "le modèle « " + id + " » " + detail);
    }
}
