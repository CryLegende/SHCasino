package org.Cry_Legende.sHCasino.machines;

import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.Cry_Legende.sHCasino.jeux.roulette.ChargeurRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelesTest {

    static final BigDecimal MIN = new BigDecimal("85");
    static final BigDecimal MAX = new BigDecimal("97.5");

    static YamlConfiguration livre(String nom) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.load(new InputStreamReader(ModelesTest.class.getResourceAsStream("/" + nom), StandardCharsets.UTF_8));
        return y;
    }

    static Map<String, ProfilRoulette> roulettes() throws Exception {
        return ChargeurRoulette.charger(livre(ChargeurRoulette.FICHIER), MIN, MAX);
    }

    static ProfilInvalide refus(YamlConfiguration y) {
        return assertThrows(ProfilInvalide.class, () -> Modeles.charger(y, roulettes()));
    }

    @Test
    void leFichierLivreDecritLesQuatreModeles() throws Exception {
        Map<String, Modele> m = Modeles.charger(livre(Modeles.FICHIER), roulettes());
        assertEquals(List.of("casino_machine_classique", "casino_machine_compacte", "casino_table_roulette", "casino_roulette_seule"),
                List.copyOf(m.keySet()));
        Modele classique = m.get("casino_machine_classique");
        assertEquals(Modeles.MACHINE_A_SOUS, classique.jeu());
        assertEquals("clic", classique.animation());
        assertEquals(28, classique.dureeAnimationTicks());
        assertEquals(3, classique.rouleaux().size());
        assertEquals(new Vecteur(3.55, 21.4, -4.3), classique.rouleaux().get(0).centre());
        assertEquals(new Vecteur(-3.55, 21.4, -4.3), classique.rouleaux().get(2).centre());
        assertEquals(3.2, classique.rouleaux().get(0).largeur());
        assertEquals(5.6, classique.rouleaux().get(0).hauteur());
        assertNull(classique.roue());
        assertNull(classique.bille());
        assertEquals(32, m.get("casino_machine_compacte").dureeAnimationTicks());
        Modele table = m.get("casino_table_roulette");
        assertEquals(Modeles.ROULETTE, table.jeu());
        assertTrue(table.rouleaux().isEmpty());
        assertEquals(37, table.roue().cases().size());
        assertEquals(List.of("0", "32", "15"), table.roue().cases().subList(0, 3));
        assertTrue(table.roue().rotationInverse());
        assertEquals(3.5625, table.bille().rayonCase());
        assertEquals(8 * 360.0 / 37, table.roue().angleDe("17"), 1e-12);
        Modele seule = m.get("casino_roulette_seule");
        assertEquals(0.9061064737663689, seule.roue().axe().y(), 1e-12, "axe ramené à une longueur de 1");
        assertEquals(1.0, seule.roue().axe().longueur(), 1e-12);
        assertEquals(10.9, seule.bille().rayonPiste());
        assertEquals(0.48, seule.bille().hauteurPiste());
    }

    @Test
    void lesModelesLusSontFiges() throws Exception {
        Map<String, Modele> m = Modeles.charger(livre(Modeles.FICHIER), roulettes());
        assertThrows(UnsupportedOperationException.class, () -> m.remove("casino_machine_classique"));
        assertThrows(UnsupportedOperationException.class, () -> m.get("casino_machine_classique").rouleaux().clear());
        assertThrows(UnsupportedOperationException.class, () -> m.get("casino_table_roulette").roue().cases().clear());
    }

    @Test
    void angleDUneCaseQuiNEstPasSurLaRoue() throws Exception {
        Modele table = Modeles.charger(livre(Modeles.FICHIER), roulettes()).get("casino_table_roulette");
        assertEquals(0.0, table.roue().angleDe("0"), 1e-12);
        assertThrows(IllegalArgumentException.class, () -> table.roue().angleDe("37"));
    }

    @Test
    void profilsPossibles() throws Exception {
        Map<String, Modele> m = Modeles.charger(livre(Modeles.FICHIER), roulettes());
        assertEquals(List.of("europeenne"), Modeles.profilsPossibles(m.get("casino_table_roulette"), roulettes()));
        assertEquals(List.of(), Modeles.profilsPossibles(m.get("casino_machine_classique"), roulettes()));
    }

    @Test
    void uneMachineASousSansSesTroisRouleauxEstRefusee() throws Exception {
        YamlConfiguration y = livre(Modeles.FICHIER);
        y.set("casino_machine_classique.rouleaux.droite", null);
        ProfilInvalide e = refus(y);
        assertEquals(Modeles.FICHIER, e.fichier());
        assertTrue(e.getMessage().contains("casino_machine_classique"), e.getMessage());
    }

    @Test
    void unRouleauEnTropEstRefuse() throws Exception {
        YamlConfiguration y = livre(Modeles.FICHIER);
        y.set("casino_machine_classique.rouleaux.quatrieme.largeur", 1);
        assertTrue(refus(y).getMessage().contains("casino_machine_classique"));
    }

    @Test
    void unJeuInconnuEstRefuse() throws Exception {
        YamlConfiguration y = livre(Modeles.FICHIER);
        y.set("casino_machine_compacte.jeu", "poker");
        assertTrue(refus(y).getMessage().contains("poker"));
    }

    @Test
    void unModeleSansDescriptionEstRefuse() throws Exception {
        YamlConfiguration y = livre(Modeles.FICHIER);
        y.set("casino_vide", "rien");
        ProfilInvalide e = refus(y);
        assertEquals(Modeles.FICHIER, e.fichier());
        assertTrue(e.getMessage().contains("casino_vide"), e.getMessage());
    }

    @Test
    void uneRoueAvecUneCaseEnDoubleEstRefusee() throws Exception {
        YamlConfiguration y = livre(Modeles.FICHIER);
        y.set("casino_table_roulette.roue.cases", "0 1 1");
        assertTrue(refus(y).getMessage().contains("casino_table_roulette"));
    }

    @Test
    void uneRoueOuAucunProfilNeTientEstRefusee() throws Exception {
        YamlConfiguration y = livre(Modeles.FICHIER);
        y.set("casino_roulette_seule.roue.cases", "0 1 2");
        ProfilInvalide e = refus(y);
        assertTrue(e.getMessage().contains("casino_roulette_seule") && e.getMessage().contains("jeux/roulette.yml"), e.getMessage());
    }

    @Test
    void uneDureeNulleEstRefusee() throws Exception {
        YamlConfiguration y = livre(Modeles.FICHIER);
        y.set("casino_machine_classique.duree-animation-ticks", 0);
        assertTrue(refus(y).getMessage().contains("duree-animation-ticks"));
    }

    @Test
    void uneDureeIllisibleOuFractionnaireEstRefusee() throws Exception {
        YamlConfiguration y = livre(Modeles.FICHIER);
        y.set("casino_machine_classique.duree-animation-ticks", "longtemps");
        assertTrue(refus(y).getMessage().contains("duree-animation-ticks"));
        y.set("casino_machine_classique.duree-animation-ticks", 28.5);
        assertTrue(refus(y).getMessage().contains("duree-animation-ticks"));
    }

    @Test
    void unRepereIllisibleEstRefuse() throws Exception {
        YamlConfiguration y = livre(Modeles.FICHIER);
        y.set("casino_machine_classique.rouleaux.gauche.centre.x", "loin");
        assertTrue(refus(y).getMessage().contains("rouleaux.gauche.centre"));
    }

    @Test
    void unAxeNulEstRefuse() throws Exception {
        YamlConfiguration y = livre(Modeles.FICHIER);
        y.set("casino_table_roulette.roue.axe.y", 0);
        assertTrue(refus(y).getMessage().contains("roue.axe"));
    }

    @Test
    void uneTailleOuUneRotationInvalideEstRefusee() throws Exception {
        YamlConfiguration y = livre(Modeles.FICHIER);
        y.set("casino_machine_compacte.rouleaux.milieu.largeur", -1);
        assertTrue(refus(y).getMessage().contains("rouleaux.milieu.largeur"));

        y = livre(Modeles.FICHIER);
        y.set("casino_table_roulette.bille.rayon-case", 0);
        assertTrue(refus(y).getMessage().contains("bille.rayon-case"));

        y = livre(Modeles.FICHIER);
        y.set("casino_table_roulette.roue.rotation", "en-biais");
        assertTrue(refus(y).getMessage().contains("en-biais"));
    }

    @Test
    void leProfilDUneMachineNeuveSuitSonJeu() throws Exception {
        Settings s = Settings.lire(livre("config.yml"));
        assertEquals(s.profilSousParDefaut(), Modeles.profilParDefaut(Modeles.MACHINE_A_SOUS, s));
        assertEquals(s.profilRouletteParDefaut(), Modeles.profilParDefaut(Modeles.ROULETTE, s));
        assertThrows(IllegalArgumentException.class, () -> Modeles.profilParDefaut("poker", s));
    }
}
