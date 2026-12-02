package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.jeux.cascade.Chemin;
import org.Cry_Legende.sHCasino.jeux.cascade.ProfilCascade;
import org.Cry_Legende.sHCasino.jeux.cascade.ResultatCascade;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Vecteur;

import java.util.ArrayList;
import java.util.List;

/**
 * Le trajet d'une bille de Cascade, calculé une fois au clic et sans serveur : elle apparaît dans la trémie, attend à sa gorge,
 * est lâchée, touche le picot central de la rangée 0, puis rebondit de picot en picot (un demi-pas à gauche ou à droite à chaque
 * rangée, des arcs courts) jusqu'au bac où elle reste. Les places sont des repères du modèle, en pixels, une tous les
 * {@code pas-ticks} ; les temps sont en ticks depuis le clic.
 *
 * <p>La tension : à partir de la rangée {@code cascade.tension.rangee}, tant que la bille peut encore atteindre un bac qui paie le
 * seuil d'un palier de {@code tension.paliers}, son rebond suivant dure plus longtemps, de plus en plus (le dernier est le plus
 * lent, comme le troisième rouleau d'une machine à sous), de l'attente de ce palier en tout.
 */
public final class TrajetCascade {

    private TrajetCascade() {
    }

    /** Une place de la bille : le tick où le client doit l'y avoir amenée, son repère en pixels du modèle. */
    public record Place(int tick, Vecteur lieu) {
    }

    /**
     * La tension d'un trajet : son palier (celui de la première rangée où la bille peut encore gagner gros), la rangée et le tick de
     * son rebond où elle commence, le tick où la bille n'est plus en danger de gagner gros.
     */
    public record Tension(Settings.PalierTension palier, int rangee, int debut, int fin) {
    }

    /**
     * @param places     les places de la bille, du tick 0 (dans la trémie) à son arrivée dans le bac, les ticks qui montent
     * @param rebonds    le tick où la bille touche le picot de chaque rangée, 8 ticks
     * @param bac        le tick où la bille arrive dans son bac
     * @param fin        le tick où tout est fini : la bille arrivée, l'étiquette de son bac a fini de pulser
     * @param tension    la tension de ce trajet ; null quand la bille ne peut jamais gagner assez gros pour en avoir
     * @param pas        l'écart en ticks entre deux places de la bille : le temps que le client met à glisser de l'une à l'autre
     */
    public record Trajet(List<Place> places, int[] rebonds, int bac, int fin, Tension tension, int pas) {

        public Trajet {
            places = List.copyOf(places);
            rebonds = rebonds.clone();
        }

        @Override
        public int[] rebonds() {
            return this.rebonds.clone();
        }
    }

    /**
     * Le trajet de cette partie sur ce modèle.
     *
     * @param tension les paliers de tension du serveur (le gain possible qui en déclenche un)
     */
    public static Trajet calculer(Modele.CascadeDessinee geo, ResultatCascade resultat, ProfilCascade profil,
                                  Settings.Cascade reglages, Settings.Tension tension) {
        return calculer(geo, resultat, profil, reglages, tension, reglages.chute().pasTicks());
    }

    /**
     * Comme {@link #calculer(Modele.CascadeDessinee, ResultatCascade, ProfilCascade, Settings.Cascade, Settings.Tension)}, la
     * bille changeant de place tous les {@code pas} ticks : une bille lâchée pendant qu'une autre roule en prend plus
     * ({@code cascade.rafale.pas-ticks}) pour envoyer moins de paquets. Les rebonds, l'arrivée et la tension ne changent pas.
     */
    public static Trajet calculer(Modele.CascadeDessinee geo, ResultatCascade resultat, ProfilCascade profil,
                                  Settings.Cascade reglages, Settings.Tension tension, int pas) {
        Settings.Cascade.Chute chute = reglages.chute();
        boolean[] droites = resultat.droites();
        List<Place> places = new ArrayList<>();

        // la trémie : la bille apparaît à l'entrée, descend à la gorge, attend que la trémie s'ouvre
        Vecteur attente = geo.entree();
        places.add(new Place(0, attente));
        int lacher = geo.lacherTicks();
        if (geo.gorge() != null && chute.tremieTicks() > 0 && lacher > 0) {
            int descente = Math.min(chute.tremieTicks(), lacher);
            segment(places, 0, descente, attente, geo.gorge(), 0, true, pas);
            attente = geo.gorge();
        }
        // la trémie s'ouvre : la bille tombe sur le picot central de la rangée 0, son premier rebond
        int[] rebonds = new int[Chemin.RANGEES];
        rebonds[0] = lacher + chute.lacherTicks();
        segment(places, lacher, chute.lacherTicks(), attente, geo.depart(), 0, true, pas);

        // les huit rebonds, le dernier jusqu'au bac ; la tension ralentit ceux d'après sa rangée
        int rangeeTension = reglages.tensionRangee();
        int restants = Chemin.RANGEES - rangeeTension;
        int poidsTotal = restants * (restants + 1) / 2;
        Tension plan = null;
        Settings.PalierTension debut = null;
        int dernierDanger = -1;
        int t = rebonds[0];
        for (int rang = 0; rang < Chemin.RANGEES; rang++) {
            Settings.PalierTension palier = rang < rangeeTension ? null
                    : tension.palier(Chemin.potentiel(profil, droites, rang));
            int extra = palier == null ? 0 : Math.round((float) palier.ticks() * (rang - rangeeTension + 1) / poidsTotal);
            int duree = chute.rebondTicks() + extra;
            if (palier != null) {
                if (debut == null) {
                    debut = palier;
                    plan = new Tension(palier, rang, t, t);
                }
                dernierDanger = rang;
            }
            Vecteur de = geo.surLePicot(rang, Chemin.demiPas(droites, rang));
            Vecteur vers = rang + 1 < Chemin.RANGEES ? geo.surLePicot(rang + 1, Chemin.demiPas(droites, rang + 1))
                    : geo.bacs().get(resultat.bac()).centre();
            // un rebond plus long saute plus haut : la bille a le temps de monter
            double arc = chute.rebondHauteur() * duree / chute.rebondTicks();
            segment(places, t, duree, de, vers, arc, false, pas);
            t += duree;
            if (rang + 1 < Chemin.RANGEES) {
                rebonds[rang + 1] = t;
            }
            if (plan != null && rang == dernierDanger) {
                plan = new Tension(plan.palier(), plan.rangee(), plan.debut(), t);
            }
        }
        int bac = t;
        Settings.Cascade.Bacs bacs = reglages.bacs();
        int fin = bac + bacs.pulsations() * bacs.pulsationTicks();
        return new Trajet(places, rebonds, bac, fin, plan, pas);
    }

    /**
     * Les places d'un déplacement de {@code duree} ticks depuis le tick {@code debut}, une tous les {@code pas} ticks, la dernière
     * exactement à l'arrivée. {@code arc} : la hauteur d'un saut au milieu du déplacement (pixels) ; {@code chute} : la descente
     * accélère comme une bille qui tombe, sinon elle suit la ligne droite.
     */
    private static void segment(List<Place> places, int debut, int duree, Vecteur de, Vecteur vers, double arc, boolean chute, int pas) {
        for (int j = pas; ; j += pas) {
            int ecoule = Math.min(j, duree);
            double u = (double) ecoule / duree;
            double descente = chute || arc > 0 ? u * u : u;
            double saut = 4 * arc * u * (1 - u);
            places.add(new Place(debut + ecoule, new Vecteur(
                    de.x() + (vers.x() - de.x()) * u,
                    de.y() + (vers.y() - de.y()) * descente + saut,
                    de.z() + (vers.z() - de.z()) * u)));
            if (ecoule == duree) {
                return;
            }
        }
    }
}
