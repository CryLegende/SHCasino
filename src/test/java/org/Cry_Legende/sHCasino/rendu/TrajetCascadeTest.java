package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.jeux.cascade.ChargeurCascade;
import org.Cry_Legende.sHCasino.jeux.cascade.Chemin;
import org.Cry_Legende.sHCasino.jeux.cascade.ProfilCascade;
import org.Cry_Legende.sHCasino.jeux.cascade.ResultatCascade;
import org.Cry_Legende.sHCasino.jeux.roulette.ChargeurRoulette;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.machines.Vecteur;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le trajet d'une bille : un rebond par picot, le bac d'arrivée, le temps de chaque rebond, la tension des dernières rangées. */
public class TrajetCascadeTest {

    static final BigDecimal MIN = new BigDecimal("85"), MAX = new BigDecimal("97.5");

    public static YamlConfiguration livre(String nom) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.load(new InputStreamReader(TrajetCascadeTest.class.getResourceAsStream("/" + nom), StandardCharsets.UTF_8));
        return y;
    }

    public static Map<String, Modele> modeles() throws Exception {
        return Modeles.charger(livre(Modeles.FICHIER), ChargeurRoulette.charger(livre(ChargeurRoulette.FICHIER), MIN, MAX));
    }

    public static ProfilCascade profil(String id) throws Exception {
        return ChargeurCascade.charger(livre(ChargeurCascade.FICHIER), MIN, MAX).get(id);
    }

    public static Settings reglages() throws Exception {
        return Settings.lire(livre("config.yml"));
    }

    public static ResultatCascade partie(ProfilCascade profil, boolean... droites) {
        return new ResultatCascade(droites, Chemin.bac(droites), profil.multiplicateurCentiemes(Chemin.bac(droites)));
    }

    /** Le chemin numéro n : le bit i de n dit si le rebond i va à droite. */
    static boolean[] chemin(int n) {
        boolean[] droites = new boolean[Chemin.RANGEES];
        for (int i = 0; i < droites.length; i++) {
            droites[i] = (n >> i & 1) == 1;
        }
        return droites;
    }

    static TrajetCascade.Place placeAuTick(TrajetCascade.Trajet t, int tick) {
        return t.places().stream().filter(p -> p.tick() == tick).findFirst().orElseThrow(() -> new AssertionError("aucune place au tick " + tick));
    }

    /** Pour chacun des 256 chemins, sur les deux modèles : un rebond au bon picot de chaque rangée, puis le centre du bon bac. */
    @Test void laBilleToucheLePicotDeChaqueRangeeEtFinitDansLeCentreDeSonBac() throws Exception {
        Settings s = reglages();
        ProfilCascade normale = profil("normale");
        for (Modele modele : List.of(modeles().get("casino_cascade_a"), modeles().get("casino_cascade_b"))) {
            Modele.CascadeDessinee geo = modele.cascade();
            for (int n = 0; n < Chemin.CHEMINS; n++) {
                boolean[] droites = chemin(n);
                TrajetCascade.Trajet t = TrajetCascade.calculer(geo, partie(normale, droites), normale, s.cascade(), s.tension());
                String quoi = modele.id() + " chemin " + n;
                int[] rebonds = t.rebonds();
                for (int rang = 0; rang < Chemin.RANGEES; rang++) {
                    Vecteur attendu = geo.surLePicot(rang, Chemin.demiPas(droites, rang));
                    assertEquals(attendu, placeAuTick(t, rebonds[rang]).lieu(), quoi + " rangée " + rang);
                    if (rang > 0) {
                        assertTrue(rebonds[rang] > rebonds[rang - 1], quoi);
                    }
                }
                assertEquals(geo.bacs().get(Chemin.bac(droites)).centre(), placeAuTick(t, t.bac()).lieu(), quoi + " : le bac");
                assertEquals(t.places().getLast().lieu(), geo.bacs().get(Chemin.bac(droites)).centre(), quoi);
                for (TrajetCascade.Place place : t.places()) {
                    double x = place.lieu().x();
                    assertTrue(x >= geo.xMin() && x <= geo.xMax(), quoi + " x = " + x + " hors du cadre");
                }
                for (int i = 1; i < t.places().size(); i++) {
                    assertTrue(t.places().get(i).tick() > t.places().get(i - 1).tick(), quoi + " : les ticks montent");
                }
            }
        }
    }

    /** La bille d'abord dans la trémie, la Néon par sa gorge ; son premier rebond est le picot central de la rangée 0. */
    @Test void laBilleApparaitDansLaTremieAttendEtEstLacheeAuTickDuModele() throws Exception {
        Settings s = reglages();
        ProfilCascade normale = profil("normale");
        Modele neon = modeles().get("casino_cascade_a");
        TrajetCascade.Trajet t = TrajetCascade.calculer(neon.cascade(), partie(normale, chemin(0)), normale, s.cascade(), s.tension());
        assertEquals(new TrajetCascade.Place(0, neon.cascade().entree()), t.places().getFirst());
        assertEquals(neon.cascade().gorge(), placeAuTick(t, s.cascade().chute().tremieTicks()).lieu(), "elle attend à la gorge, trémie fermée");
        int lacher = neon.cascade().lacherTicks();
        for (TrajetCascade.Place p : t.places()) {
            if (p.tick() > s.cascade().chute().tremieTicks() && p.tick() <= lacher) {
                throw new AssertionError("la bille bouge avant le lâcher : tick " + p.tick());
            }
        }
        assertEquals(lacher + s.cascade().chute().lacherTicks(), t.rebonds()[0], "premier rebond, la bille arrive sur le picot central");
        assertEquals(neon.cascade().depart(), placeAuTick(t, t.rebonds()[0]).lieu());

        Modele foraine = modeles().get("casino_cascade_b");
        TrajetCascade.Trajet f = TrajetCascade.calculer(foraine.cascade(), partie(normale, chemin(0)), normale, s.cascade(), s.tension());
        assertEquals(foraine.cascade().entree(), f.places().getFirst().lieu(), "la Foraine n'a pas de gorge : elle attend à l'entrée du bol");
        assertEquals(foraine.cascade().depart(), placeAuTick(f, f.rebonds()[0]).lieu());
    }

    @Test void sansTensionChaqueRebondDureLeMemeTempsEtLaPartieFaitTroisAQuatreSecondes() throws Exception {
        Settings s = reglages();
        ProfilCascade normale = profil("normale");
        Modele neon = modeles().get("casino_cascade_a");
        // un chemin qui oscille : jamais près d'un gros bac
        boolean[] oscille = {true, false, true, false, true, false, true, false};
        TrajetCascade.Trajet t = TrajetCascade.calculer(neon.cascade(), partie(normale, oscille), normale, s.cascade(), s.tension());
        assertNull(t.tension());
        int[] rebonds = t.rebonds();
        for (int rang = 1; rang < Chemin.RANGEES; rang++) {
            assertEquals(s.cascade().chute().rebondTicks(), rebonds[rang] - rebonds[rang - 1], "rangée " + rang);
        }
        assertEquals(s.cascade().chute().rebondTicks(), t.bac() - rebonds[7], "le dernier rebond tombe dans le bac");
        Settings.Cascade.Bacs bacs = s.cascade().bacs();
        assertEquals(t.bac() + bacs.pulsations() * bacs.pulsationTicks(), t.fin());
        assertTrue(t.fin() >= 60 && t.fin() <= 80, "environ 3 à 4 secondes, " + t.fin() + " ticks");
    }

    // ---- la tension ----

    @Test void uneBilleQuiPeutEncoreGagnerGrosRalentitSesDernieresRangees() throws Exception {
        Settings s = reglages();
        ProfilCascade risquee = profil("risquee");
        Modele neon = modeles().get("casino_cascade_a");
        // tout à gauche : le bac du bord à ×27 reste atteignable jusqu'au bout
        TrajetCascade.Trajet t = TrajetCascade.calculer(neon.cascade(), partie(risquee, chemin(0)), risquee, s.cascade(), s.tension());
        TrajetCascade.Tension tension = t.tension();
        assertNotNull(tension);
        assertEquals("gros", tension.palier().id(), "×27 atteint le palier gros (×20), pas jackpot (×50)");
        assertEquals(5, tension.rangee(), "elle commence à cascade.tension.rangee");
        assertEquals(t.rebonds()[5], tension.debut());
        assertEquals(t.bac(), tension.fin(), "la bille est restée en danger jusqu'au bac");
        int[] rebonds = t.rebonds();
        int rebond = s.cascade().chute().rebondTicks();
        int[] durees = {rebonds[6] - rebonds[5], rebonds[7] - rebonds[6], t.bac() - rebonds[7]};
        int extra = 0;
        for (int i = 0; i < 3; i++) {
            assertTrue(durees[i] > rebond, "rebond " + (5 + i) + " ralenti");
            extra += durees[i] - rebond;
            if (i > 0) {
                assertTrue(durees[i] > durees[i - 1], "de plus en plus lent, comme le troisième rouleau");
            }
        }
        assertEquals(tension.palier().ticks(), extra, "l'attente du palier, répartie sur les rebonds qui restent");
        assertEquals(rebond, rebonds[5] - rebonds[4], "avant la rangée de la tension, rien ne ralentit");
    }

    @Test void laTensionFinitQuandLaBilleNEstPlusEnDanger() throws Exception {
        Settings s = reglages();
        ProfilCascade risquee = profil("risquee");
        Modele neon = modeles().get("casino_cascade_a");
        // six rebonds à gauche, puis un à droite : le bord à ×27 n'est plus atteignable à la rangée 7
        boolean[] rate = {false, false, false, false, false, false, true, false};
        TrajetCascade.Trajet t = TrajetCascade.calculer(neon.cascade(), partie(risquee, rate), risquee, s.cascade(), s.tension());
        assertNotNull(t.tension());
        assertEquals(t.rebonds()[7], t.tension().fin(), "elle finit quand la bille rebondit sur la rangée 7, hors de danger");
        int rebond = s.cascade().chute().rebondTicks();
        assertEquals(rebond, t.bac() - t.rebonds()[7], "le dernier rebond n'est plus ralenti");
        assertTrue(t.rebonds()[7] - t.rebonds()[6] > rebond, "celui d'avant l'était");
    }

    @Test void unPalierPlusBasSeDeclencheSurUnProfilQuiPaieMoins() throws Exception {
        Settings s = reglages();
        // la normale ne paie que ×11 : le palier beau (×5) se déclenche, pas gros (×20)
        ProfilCascade normale = profil("normale");
        Modele neon = modeles().get("casino_cascade_a");
        TrajetCascade.Trajet t = TrajetCascade.calculer(neon.cascade(), partie(normale, chemin(255)), normale, s.cascade(), s.tension());
        assertEquals("beau", t.tension().palier().id());
        // la douce paie ×5 : le bord atteint tout juste le seuil du palier beau
        ProfilCascade douce = profil("douce");
        assertEquals("beau", TrajetCascade.calculer(neon.cascade(), partie(douce, chemin(0)), douce, s.cascade(), s.tension())
                .tension().palier().id());
    }

    @Test void uneBilleQuiNeVisePasUnBacAssezGrosNAJamaisDeTension() throws Exception {
        Settings s = reglages();
        ProfilCascade risquee = profil("risquee");
        Modele neon = modeles().get("casino_cascade_a");
        // l'écart de la bille à ×27 est déjà fait à la rangée 5 : un seul rebond à droite sur cinq lui laisse ×4,3 au mieux, sous ×5
        boolean[] chemin = {true, false, false, false, false, false, false, false};
        TrajetCascade.Trajet t = TrajetCascade.calculer(neon.cascade(), partie(risquee, chemin), risquee, s.cascade(), s.tension());
        assertNull(t.tension());
        int rebond = s.cascade().chute().rebondTicks();
        for (int rang = 1; rang < Chemin.RANGEES; rang++) {
            assertEquals(rebond, t.rebonds()[rang] - t.rebonds()[rang - 1]);
        }
    }

    @Test void laTensionSeDeclencheALaRangeeDeLaConfiguration() throws Exception {
        YamlConfiguration y = livre("config.yml");
        y.set("cascade.tension.rangee", 3);
        Settings s = Settings.lire(y);
        ProfilCascade risquee = profil("risquee");
        TrajetCascade.Trajet t = TrajetCascade.calculer(modeles().get("casino_cascade_a").cascade(), partie(risquee, chemin(0)),
                risquee, s.cascade(), s.tension());
        assertEquals(3, t.tension().rangee());
        assertEquals(t.rebonds()[3], t.tension().debut());
        int extra = 0;
        for (int rang = 3; rang < Chemin.RANGEES; rang++) {
            int fin = rang == 7 ? t.bac() : t.rebonds()[rang + 1];
            extra += fin - t.rebonds()[rang] - s.cascade().chute().rebondTicks();
        }
        assertEquals(t.tension().palier().ticks(), extra, "toute l'attente du palier, sur les cinq rebonds qui restent");
    }

    // ---- le rythme ----

    @Test void unePlaceTousLesPasTicksEtLaDerniereExactementALArrivee() throws Exception {
        YamlConfiguration y = livre("config.yml");
        y.set("cascade.chute.pas-ticks", 2);
        Settings s = Settings.lire(y);
        ProfilCascade normale = profil("normale");
        Modele neon = modeles().get("casino_cascade_a");
        TrajetCascade.Trajet t = TrajetCascade.calculer(neon.cascade(), partie(normale, chemin(5)), normale, s.cascade(), s.tension());
        int rebond = s.cascade().chute().rebondTicks();
        // un rebond de 5 ticks à un pas de 2 : places à +2, +4 et l'arrivée à +5
        int debut = t.rebonds()[2];
        assertEquals(List.of(debut + 2, debut + 4, debut + 5), t.places().stream().map(TrajetCascade.Place::tick)
                .filter(tick -> tick > debut && tick <= debut + rebond).toList());
        assertEquals(t.bac(), t.places().getLast().tick());
    }

    @Test void unRebondSauteAuDessusDeSesDeuxPicotsEtRetombeDessus() throws Exception {
        Settings s = reglages();
        ProfilCascade normale = profil("normale");
        Modele neon = modeles().get("casino_cascade_a");
        TrajetCascade.Trajet t = TrajetCascade.calculer(neon.cascade(), partie(normale, chemin(0)), normale, s.cascade(), s.tension());
        int debut = t.rebonds()[3];
        int fin = t.rebonds()[4];
        double haut = Math.max(placeAuTick(t, debut).lieu().y(), placeAuTick(t, fin).lieu().y());
        double sommet = t.places().stream().filter(p -> p.tick() > debut && p.tick() < fin).mapToDouble(p -> p.lieu().y()).max().orElseThrow();
        assertTrue(sommet > placeAuTick(t, debut).lieu().y(), "la bille monte d'abord un peu, le rebond");
        assertTrue(sommet <= haut + s.cascade().chute().rebondHauteur() + 1e-9, "sans dépasser la hauteur de l'arc");
        assertTrue(placeAuTick(t, fin).lieu().y() < placeAuTick(t, debut).lieu().y(), "puis elle retombe sur le picot plus bas");
    }

    /**
     * Une bille lâchée pendant qu'une autre roule change de place moins souvent : mêmes rebonds, même arrivée, même tension, même
     * fin, moitié moins de places (moitié moins de paquets) ; la dernière est toujours exactement à l'arrivée.
     */
    @Test void uneBilleDeRafaleAMoinsDePlacesEtLesMemesTemps() throws Exception {
        Settings s = reglages();
        ProfilCascade risquee = profil("risquee");
        Modele neon = modeles().get("casino_cascade_a");
        for (int n : new int[]{0, 85, 255}) {
            ResultatCascade partie = partie(risquee, chemin(n));
            TrajetCascade.Trajet seule = TrajetCascade.calculer(neon.cascade(), partie, risquee, s.cascade(), s.tension());
            TrajetCascade.Trajet rafale = TrajetCascade.calculer(neon.cascade(), partie, risquee, s.cascade(), s.tension(),
                    s.cascade().rafale().pasTicks());
            assertEquals(s.cascade().chute().pasTicks(), seule.pas(), "sans pas donné, celui de cascade.chute");
            assertEquals(s.cascade().rafale().pasTicks(), rafale.pas());
            assertEquals(java.util.Arrays.toString(seule.rebonds()), java.util.Arrays.toString(rafale.rebonds()), "chemin " + n);
            assertEquals(seule.bac(), rafale.bac());
            assertEquals(seule.fin(), rafale.fin());
            assertEquals(seule.tension(), rafale.tension());
            assertTrue(rafale.places().size() < seule.places().size() * 0.65,
                    "chemin " + n + " : " + rafale.places().size() + " places contre " + seule.places().size());
            assertEquals(seule.places().getLast(), rafale.places().getLast(), "la même arrivée, au même tick");
            assertEquals(seule.places().getFirst(), rafale.places().getFirst());
            // chaque rebond reste exactement sur son picot
            for (int rang = 0; rang < Chemin.RANGEES; rang++) {
                assertEquals(placeAuTick(seule, seule.rebonds()[rang]).lieu(), placeAuTick(rafale, rafale.rebonds()[rang]).lieu());
            }
        }
    }

    /** Un multiplicateur tourné d'un quart de tour garde le centre de sa ligne là où il était à l'horizontale. */
    @org.junit.jupiter.api.Test
    void unMultiplicateurVerticalResteCentre() {
        float e = 0.42f;
        org.bukkit.util.Transformation t = RenduCascade.transformation(e, -90);
        org.joml.Vector3f centre = new org.joml.Vector3f(0, RenduCascade.HAUTEUR_LIGNE * e / 2, 0);
        org.joml.Vector3f tourne = t.getLeftRotation().transform(new org.joml.Vector3f(centre)).add(t.getTranslation());
        org.junit.jupiter.api.Assertions.assertEquals(centre.x, tourne.x, 1e-6);
        org.junit.jupiter.api.Assertions.assertEquals(centre.y, tourne.y, 1e-6);
        // le début du texte (le ×, à gauche) part vers le haut
        org.joml.Vector3f debut = t.getLeftRotation().transform(new org.joml.Vector3f(-1, 0, 0));
        org.junit.jupiter.api.Assertions.assertTrue(debut.y > 0.99f, "le début du texte va en haut : " + debut);
    }
}
