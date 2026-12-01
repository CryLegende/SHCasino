package org.Cry_Legende.sHCasino.machines;

import me.general_breddok.blockdisplaycreator.rotation.snapper.YawSnapper;
import org.bukkit.block.BlockFace;

/** Le passage des repères d'un modèle (pixels) aux points du monde (blocs), avec la règle de rotation de BDC. */
public final class Reperes {

    private Reperes() {
    }

    /**
     * Décalage en blocs, depuis le centre du bloc au sol, d'un repère en pixels du modèle, la machine tournée de
     * {@code yaw} degrés. Le fichier BDC est écrit tourné vers +z, d'où le changement de signe de x et de z ; la
     * rotation est celle de BDC (rotationY(-yaw) de JOML).
     */
    public static Vecteur versMonde(Vecteur pixels, double yaw) {
        double x = -pixels.x() / 16;
        double y = pixels.y() / 16;
        double z = -pixels.z() / 16;
        double a = -Math.toRadians(yaw);
        double cos = Math.cos(a);
        double sin = Math.sin(a);
        return new Vecteur(x * cos + z * sin, y, -x * sin + z * cos);
    }

    /**
     * La direction, longueur 1 en blocs, que regarde la façade d'une machine tournée de {@code yaw} degrés : le repère
     * (0, 0, -16) de modeles.yml, dont la façade est vers -z, passé au monde.
     */
    public static Vecteur devant(double yaw) {
        return versMonde(new Vecteur(0, 0, -16), yaw);
    }

    /** Point de la roue, en pixels : à {@code angleDegres} de l'angle 0, à {@code rayon} du centre, à {@code hauteur} au-dessus du dessus. */
    public static Vecteur surLaRoue(Modele.RoueDessinee roue, double angleDegres, double rayon, double hauteur) {
        double t = Math.toRadians(angleDegres);
        return roue.centre()
                .plus(roue.angle0().fois(rayon * Math.cos(t)))
                .plus(roue.angle90().fois(rayon * Math.sin(t)))
                .plus(roue.axe().fois(hauteur));
    }

    /** Le lacet que BDC donne à un bloc posé au sol : la direction du joueur ramenée au plus proche des {@code cotes} côtés. */
    public static float yaw(short cotes, float direction) {
        return new YawSnapper(cotes).getClosestAngle(direction);
    }

    /** Seul un modèle posé sur le dessus d'un bloc devient une machine. */
    public static boolean auSol(BlockFace face) {
        return face == BlockFace.UP;
    }

    /**
     * La face d'un modèle que gère l'île clique sans que le casino l'ait enregistré : BDC ne donne pas toujours la face
     * (aucune rotation), et sans elle le modèle est pris pour posé au sol. À la pose, au contraire, une face absente n'est pas
     * le sol : {@link #auSol(BlockFace)} la refuse.
     */
    public static BlockFace faceDAdoption(BlockFace face) {
        return face == null ? BlockFace.UP : face;
    }
}
