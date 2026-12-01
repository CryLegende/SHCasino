package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Reperes;
import org.Cry_Legende.sHCasino.machines.Vecteur;

import java.util.ArrayList;
import java.util.List;

/**
 * Le chemin de la bille d'une roulette, calculé une fois à « Rien ne va plus » : elle sort de la case où elle reposait,
 * monte sur la piste, court à contre-sens de la roue en ralentissant, puis, une fois la roue arrêtée, glisse dans la case du
 * numéro tiré en faisant deux petits rebonds. Les angles sont en degrés depuis l'angle 0 de la roue, sans jamais être
 * ramenés à un tour (ils montent ou descendent tout du long) ; rayons et hauteurs en pixels du modèle. Pur.
 */
public final class Bille {

    private Bille() {
    }

    /** At {@code tick} (from « Rien ne va plus »), the ball is at {@code angle} degrees from the wheel's angle-0, {@code rayon} pixels from its centre, {@code hauteur} pixels above its top (the pocket surface). */
    public record Point(int tick, double angle, double rayon, double hauteur) { }

    /** The ball resting in the pocket of this number: angleDe(numero), rayonCase, hauteur. */
    public static Point repos(Modele.RoueDessinee roue, Modele.BilleDessinee bille, String numero) {
        return new Point(0, roue.angleDe(numero), bille.rayonCase(), bille.hauteur());
    }

    /**
     * The ball's path, one point every reglages.pasTicks() ticks from 0 to T = dureeRoueTicks + reglages.roulementTicks()
     * (the last point always at T): from the pocket of {@code depart} it climbs to the track (rayonPiste, hauteurPiste) over
     * lancerTicks, runs AGAINST the wheel (rotationInverse: toward angle-90, increasing angles; else decreasing) with a cubic
     * ease-out over reglages.tours() turns plus the way to its pocket, and during the last chuteTicks (after the wheel has
     * stopped, roulementTicks >= chuteTicks) slides to rayonCase / hauteur with two hops (rebond, then rebond / 2), ending
     * exactly on repos(numero).
     */
    public static List<Point> chemin(Modele.RoueDessinee roue, Modele.BilleDessinee bille, String depart, String numero,
                                     int dureeRoueTicks, Settings.Bille reglages) {
        double debut = roue.angleDe(depart);
        double arrivee = roue.angleDe(numero);
        int sens = roue.rotationInverse() ? 1 : -1;
        double parcours = reglages.tours() * 360.0 + ((sens * (arrivee - debut)) % 360 + 360) % 360;
        int total = dureeRoueTicks + reglages.roulementTicks();
        int chute = Math.min(reglages.chuteTicks(), total);
        int debutChute = total - chute;
        // une montée plus longue que le temps avant la chute s'arrête là où la chute commence
        int lancer = Math.min(reglages.lancerTicks(), debutChute);
        int pas = Math.max(1, reglages.pasTicks());
        List<Point> points = new ArrayList<>(total / pas + 2);
        for (int t = 0; t < total; t += pas) {
            points.add(point(t, total, lancer, debutChute, chute, debut, sens * parcours, bille, reglages.rebond()));
        }
        points.add(point(total, total, lancer, debutChute, chute, debut, sens * parcours, bille, reglages.rebond()));
        return List.copyOf(points);
    }

    /** Le point au tick {@code t} ; {@code parcours} est signé (le sens de la bille). */
    private static Point point(int t, int total, int lancer, int debutChute, int chute, double debut, double parcours,
                               Modele.BilleDessinee bille, double rebond) {
        double u = (double) t / total;
        double reste = 1 - u;
        double angle = debut + parcours * (1 - reste * reste * reste);
        double rayon;
        double hauteur;
        if (t <= lancer) {
            double s = lancer == 0 ? 0 : lisse((double) t / lancer);
            rayon = melange(bille.rayonCase(), bille.rayonPiste(), s);
            hauteur = melange(bille.hauteur(), bille.hauteurPiste(), s);
        } else if (t <= debutChute) {
            rayon = bille.rayonPiste();
            hauteur = bille.hauteurPiste();
        } else {
            double v = (double) (t - debutChute) / chute;
            double s = lisse(v);
            rayon = melange(bille.rayonPiste(), bille.rayonCase(), s);
            hauteur = melange(bille.hauteurPiste(), bille.hauteur(), s) + rebond(v, rebond);
        }
        return new Point(t, angle, rayon, hauteur);
    }

    /** Les deux rebonds de la chute : {@code rebond} sur sa première moitié, la moitié sur la seconde ; 0 aux deux bouts. */
    static double rebond(double v, double rebond) {
        if (v <= 0 || v >= 1 || v == 0.5) {
            return 0;
        }
        return v < 0.5 ? rebond * Math.sin(2 * Math.PI * v) : rebond / 2 * Math.sin(2 * Math.PI * (v - 0.5));
    }

    /** Départ et arrivée en douceur : 0 à 0, 1 à 1, sans à-coup aux deux bouts. */
    private static double lisse(double x) {
        return x * x * (3 - 2 * x);
    }

    /** De {@code a} (s = 0) à {@code b} (s = 1), exactement {@code a} et {@code b} aux deux bouts. */
    private static double melange(double a, double b, double s) {
        return a * (1 - s) + b * s;
    }

    /** Offset in blocks of the point from the wheel centre, the machine turned by lacet: versMonde(surLaRoue(point) − centre, lacet). */
    public static Vecteur decalage(Modele.RoueDessinee roue, Point point, double lacet) {
        Vecteur pixels = Reperes.surLaRoue(roue, point.angle(), point.rayon(), point.hauteur()).moins(roue.centre());
        return Reperes.versMonde(pixels, lacet);
    }
}
