package org.Cry_Legende.sHCasino;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsTest {

    private static YamlConfiguration jar() throws Exception {
        YamlConfiguration c = new YamlConfiguration();
        c.load(new InputStreamReader(SettingsTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        return c;
    }

    private static void egaux(String attendu, BigDecimal lu) {
        assertEquals(0, new BigDecimal(attendu).compareTo(lu), attendu + " attendu, " + lu + " lu");
    }

    private static String refus(YamlConfiguration c) {
        return assertThrows(IllegalArgumentException.class, () -> Settings.lire(c)).getMessage();
    }

    @Test
    void valeursLivrees() throws Exception {
        Settings s = Settings.lire(jar());
        assertEquals("survie", s.serveur());
        assertEquals(new Settings.BaseConfig("localhost", 3306, "minecraft", "minecraft", "CHANGE_ME", "casino_"), s.base());
        assertEquals("", s.permissionJouer());
        assertTrue(s.confirmationPremierClic());
        assertEquals(5, s.confirmationSecondes());
        assertEquals(250, s.clicMaintenuMs());
        assertEquals(300, s.relacheMs());
        assertEquals(12, s.maxOuvertesParIle());
        assertEquals(List.of(100_000L, 500_000L, 2_500_000L, 12_500_000L, 50_000_000L), s.mises());
        assertEquals(500_000L, s.miseParDefaut());
        assertEquals("classique", s.profilSousParDefaut());
        assertEquals("europeenne", s.profilRouletteParDefaut());
        egaux("2", s.taxePourcent());
        egaux("85", s.retourMinimum());
        egaux("97.5", s.retourMaximum());
        assertEquals(20, s.grosGainMultiplicateur());
        assertEquals(20, s.decompteRouletteSecondes());
        assertEquals(10, s.jetonsMaxParJoueur());
        assertEquals(3, s.resultatRouletteSecondes());
        assertEquals(24, s.distanceRendu());
        assertEquals(32, s.distanceSymboles());
        assertEquals(12, s.distanceEtiquette());
        assertEquals(0.5, s.echelleEtiquette(), 1e-9);
        assertEquals(100, s.delaiGainsDusTicks());
        assertTrue(s.reconciliation());
        assertEquals(600, s.delaiReconciliationTicks());
        assertEquals(10, s.refusBaseSecondes());
        assertEquals(60, s.verificationVerrouSecondes());
        assertEquals(15, s.reessaiBaseSecondes());
        assertEquals(300, s.reessaiBasePlafondSecondes());
        assertTrue(s.aveuglerPendantDialogues());
        assertEquals(new Settings.Rouleaux(0.02, 0.9, 2, List.of(30, 40, 50), 12, 3, 0.08), s.rouleaux());
        assertEquals(new Settings.Roulette(8, new Settings.Bille("minecraft:snowball", 1.6, 4, 30, 20, 3, 0.8, 1),
                new Settings.NumeroSorti(0.9, 2.5, 0xC8B02E26, 0xC81D1D21, 0xC85E7C16),
                new Settings.DecompteGeant(true, 1.6, 0x80000000, 5), 5), s.roulette());
        assertEquals(new Settings.PileOuFace(List.of(100_000L, 500_000L, 2_500_000L, 12_500_000L, 50_000_000L), List.of(2, 5, 10), 5,
                60, 3, new Settings.Vol(10, 36, 10, 4, 0.8, 5, 2), new Settings.PieceEnAttente(true, 4.5, 40, 10), 5, true,
                new Settings.ContreCaisse(190, true)), s.pileOuFace());
        assertEquals(new Settings.Attente(new Settings.Barre(20, "|", "&a", "&e", "&c", "&8")), s.attente());
        assertEquals(56, s.pileOuFace().vol().enLAir());
    }

    /** Chaque réglage du rendu de la roulette hors de ses bornes est refusé, en nommant sa clé. */
    @Test
    void laRouletteSeVerifie() throws Exception {
        YamlConfiguration chuteLongue = jar();
        chuteLongue.set("roulette.bille.chute-ticks", 31);
        String refus = refus(chuteLongue);
        assertTrue(refus.contains("roulette.bille.chute-ticks") && refus.contains("roulette.bille.roulement-ticks"), refus);
        chuteLongue.set("roulette.bille.chute-ticks", 30);
        assertEquals(30, Settings.lire(chuteLongue).roulette().bille().chuteTicks());
        for (var valeur : List.of(new Object[]{"bille.tours", 0}, new Object[]{"bille.pas-ticks", 0},
                new Object[]{"bille.grossissement", 0}, new Object[]{"distance-barre", 0},
                new Object[]{"numero-sorti.fond-rouge", "rouge"}, new Object[]{"bille.grossissement", 11},
                new Object[]{"bille.roulement-ticks", 0}, new Object[]{"bille.chute-ticks", 0}, new Object[]{"bille.lancer-ticks", -1},
                new Object[]{"bille.rebond", 4.5}, new Object[]{"bille.objet", " "}, new Object[]{"numero-sorti.hauteur", 5},
                new Object[]{"numero-sorti.taille", 0}, new Object[]{"numero-sorti.fond-vert", "#C85E7C"},
                new Object[]{"numero-sorti.fond-noir", "#C81D1D2G"})) {
            YamlConfiguration c = jar();
            String cle = "roulette." + valeur[0];
            c.set(cle, valeur[1]);
            assertTrue(refus(c).contains(cle), cle + " = " + valeur[1]);
        }
    }

    /** Chaque réglage des rouleaux hors de ses bornes est refusé, en nommant sa clé. */
    @Test
    void lesRouleauxSeVerifient() throws Exception {
        YamlConfiguration desordre = jar();
        desordre.set("animation.rouleaux.arrets-ticks", List.of(40, 30, 50));
        assertTrue(refus(desordre).contains("animation.rouleaux.arrets-ticks"));
        YamlConfiguration deux = jar();
        deux.set("animation.rouleaux.arrets-ticks", List.of(30, 40));
        assertTrue(refus(deux).contains("animation.rouleaux.arrets-ticks"));
        YamlConfiguration egaux = jar();
        egaux.set("animation.rouleaux.arrets-ticks", List.of(30, 30, 50));
        assertTrue(refus(egaux).contains("animation.rouleaux.arrets-ticks"));
        YamlConfiguration illisible = jar();
        illisible.set("animation.rouleaux.arrets-ticks", List.of(30, "bientôt", 50));
        assertTrue(refus(illisible).contains("animation.rouleaux.arrets-ticks"));
        YamlConfiguration tropTot = jar();
        tropTot.set("animation.rouleaux.pas-ticks", 4);
        tropTot.set("animation.rouleaux.arrets-ticks", List.of(3, 40, 50));
        String refus = refus(tropTot);
        assertTrue(refus.contains("animation.rouleaux.arrets-ticks") && refus.contains("animation.rouleaux.pas-ticks"), refus);
        tropTot.set("animation.rouleaux.arrets-ticks", List.of(4, 40, 50));
        assertEquals(List.of(4, 40, 50), Settings.lire(tropTot).rouleaux().arretsTicks());
        for (var valeur : List.of(new Object[]{"pas-ticks", 0}, new Object[]{"remplissage", 1.5}, new Object[]{"remplissage", 0},
                new Object[]{"decalage", 0.6}, new Object[]{"decollement", -0.1}, new Object[]{"decollement", 0.3},
                new Object[]{"suspense-ticks", -1}, new Object[]{"fixation-ticks", -1}, new Object[]{"decalage", "beaucoup"})) {
            YamlConfiguration c = jar();
            String cle = "animation.rouleaux." + valeur[0];
            c.set(cle, valeur[1]);
            assertTrue(refus(c).contains(cle), cle + " = " + valeur[1]);
        }
        YamlConfiguration bornes = jar();
        bornes.set("animation.rouleaux.decollement", 0);
        bornes.set("animation.rouleaux.remplissage", 1);
        bornes.set("animation.rouleaux.decalage", 0.5);
        bornes.set("animation.rouleaux.suspense-ticks", 0);
        bornes.set("animation.rouleaux.fixation-ticks", 0);
        assertEquals(new Settings.Rouleaux(0, 1, 2, List.of(30, 40, 50), 0, 0, 0.5), Settings.lire(bornes).rouleaux());
    }

    @Test
    void aveuglerPendantLesDialoguesSeCoupeEtRefuseLeReste() throws Exception {
        YamlConfiguration coupe = jar();
        coupe.set("aveugler-pendant-dialogues", false);
        assertFalse(Settings.lire(coupe).aveuglerPendantDialogues());
        YamlConfiguration flou = jar();
        flou.set("aveugler-pendant-dialogues", "peut-être");
        assertTrue(refus(flou).contains("aveugler-pendant-dialogues"));
        YamlConfiguration absente = new YamlConfiguration();
        absente.set("serveur", "autre");
        absente.setDefaults(jar());
        assertTrue(Settings.lire(absente).aveuglerPendantDialogues(), "une clé absente reprend la valeur du jar");
    }

    @Test
    void sonsLivres() throws Exception {
        var sons = Settings.lire(jar()).sons();
        assertEquals(Set.of("lancement", "arret-rouleau", "gain", "gros-gain", "perte", "refus", "jeton",
                "rien-ne-va-plus", "tic", "piece", "validation", "clic", "navigation", "rendu"), sons.keySet());
        assertEquals(new Settings.Son("BLOCK_NOTE_BLOCK_HAT", 0.6f, 1.6f), sons.get("tic"));
        assertEquals(new Settings.Son("ENTITY_PLAYER_LEVELUP", 0.7f, 1.2f), sons.get("gain"));
        assertEquals(new Settings.Son("ENTITY_VILLAGER_NO", 0.6f, 1.0f), sons.get("refus"));
        assertEquals(new Settings.Son("entity.experience_orb.pickup", 0.35f, 1.2f), sons.get("validation"));
        assertEquals(new Settings.Son("ui.button.click", 0.25f, 1.0f), sons.get("clic"));
        assertEquals(new Settings.Son("item.book.page_turn", 0.8f, 1.0f), sons.get("navigation"));
        assertEquals(new Settings.Son("BLOCK_ANVIL_LAND", 0.35f, 2.0f), sons.get("piece"));
    }

    @Test
    void miseParDefautHorsListeRefusee() throws Exception {
        YamlConfiguration c = jar();
        c.set("machines.mise-par-defaut", "7 000");
        assertTrue(refus(c).contains("machines.mise-par-defaut"));
    }

    @Test
    void misesRangeesParOrdreCroissant() throws Exception {
        YamlConfiguration c = jar();
        c.set("machines.mises", List.of("25 000", "1 000", "5 000"));
        assertEquals(List.of(100_000L, 500_000L, 2_500_000L), Settings.lire(c).mises());
    }

    @Test
    void misesEnDoubleIllisiblesOuVidesRefusees() throws Exception {
        for (List<String> mises : List.of(List.of("1 000", "5 000", "1000"), List.of("1 000", "beaucoup"), List.<String>of(),
                List.of("0", "5 000"))) {
            YamlConfiguration c = jar();
            c.set("machines.mises", mises);
            assertTrue(refus(c).contains("machines.mises"), mises.toString());
        }
    }

    @Test
    void retourMinimumAuDessusDuMaximumRefuse() throws Exception {
        YamlConfiguration c = jar();
        c.set("retour.minimum", 99);
        assertTrue(refus(c).contains("retour.minimum"));
    }

    @Test
    void retourHorsZeroCentRefuse() throws Exception {
        YamlConfiguration trop = jar();
        trop.set("retour.maximum", 101);
        assertTrue(refus(trop).contains("retour.maximum"));
        YamlConfiguration negatif = jar();
        negatif.set("retour.minimum", -1);
        assertTrue(refus(negatif).contains("retour.minimum"));
    }

    @Test
    void taxeDecimaleLueSansArrondiEtTaxeHorsBornesRefusee() throws Exception {
        YamlConfiguration c = jar();
        // une commission de duel n'est jamais plus petite que la taxe, qui est prise dessus
        c.set("pile-ou-face.commissions", List.of(5, 10));
        c.set("taxe.pourcent", 2.5);
        egaux("2.5", Settings.lire(c).taxePourcent());
        for (Object invalide : List.of("beaucoup", 100, -1)) {
            c.set("taxe.pourcent", invalide);
            assertTrue(refus(c).contains("taxe.pourcent"), invalide.toString());
        }
    }

    @Test
    void sonIllisibleRefuse() throws Exception {
        YamlConfiguration c = jar();
        c.set("sons.gain", "ENTITY_PLAYER_LEVELUP;fort");
        assertTrue(refus(c).contains("sons.gain"));
    }

    @Test
    void sonAuxValeursHorsBornesRefuse() throws Exception {
        for (String son : List.of("ENTITY_PLAYER_LEVELUP;-1;1.0", "ENTITY_PLAYER_LEVELUP;1;0.1", "ENTITY_PLAYER_LEVELUP;1;2.5",
                ";1;1", "ENTITY_PLAYER_LEVELUP;1;1;1", "ENTITY PLAYER;1;1")) {
            YamlConfiguration c = jar();
            c.set("sons.perte", son);
            assertTrue(refus(c).contains("sons.perte"), son);
        }
    }

    @Test
    void valeursIncoherentesNommentLaCle() throws Exception {
        for (String cle : List.of("base-de-donnees.port", "jouer.confirmation-secondes", "machines.max-ouvertes-par-ile",
                "gros-gain.multiplicateur", "roulette.decompte-secondes", "roulette.jetons-max-par-joueur",
                "roulette.resultat-secondes", "rendu.distance", "rendu.distance-symboles", "rendu.distance-etiquette",
                "base.refus-apres-secondes",
                "base.verification-verrou-secondes", "base.reessai-secondes", "base.reessai-plafond-secondes")) {
            YamlConfiguration c = jar();
            c.set(cle, 0);
            assertTrue(refus(c).contains(cle), cle);
        }
        for (Object mauvaise : List.of(0, -1, 5, "grand")) {
            YamlConfiguration echelle = jar();
            echelle.set("etiquette.echelle", mauvaise);
            assertTrue(refus(echelle).contains("etiquette.echelle"), String.valueOf(mauvaise));
        }
        YamlConfiguration petite = jar();
        petite.set("etiquette.echelle", "0.25");
        assertEquals(0.25, Settings.lire(petite).echelleEtiquette(), 1e-9);
        YamlConfiguration delai = jar();
        delai.set("gains-dus.delai-connexion-ticks", -1);
        assertTrue(refus(delai).contains("gains-dus.delai-connexion-ticks"));
        YamlConfiguration prefixe = jar();
        prefixe.set("base-de-donnees.prefixe", "Casino-");
        assertTrue(refus(prefixe).contains("base-de-donnees.prefixe"));
        YamlConfiguration profil = jar();
        profil.set("machines.profil-roulette", " ");
        assertTrue(refus(profil).contains("machines.profil-roulette"));
    }

    /** Le plafond des essais de démarrage ne descend jamais sous le premier délai. */
    @Test
    void lePlafondDesEssaisDeDemarrageNeDescendPasSousLePremierDelai() throws Exception {
        YamlConfiguration c = jar();
        c.set("base.reessai-secondes", 60);
        c.set("base.reessai-plafond-secondes", 30);
        String refus = refus(c);
        assertTrue(refus.contains("base.reessai-plafond-secondes") && refus.contains("base.reessai-secondes"), refus);
        c.set("base.reessai-plafond-secondes", 60);
        assertEquals(60, Settings.lire(c).reessaiBasePlafondSecondes());
    }

    /** Le clic maintenu peut se couper (0) ; le temps de relâche ne descend jamais sous lui. */
    @Test
    void lesTempsDuClicMaintenuSeVerifient() throws Exception {
        YamlConfiguration coupe = jar();
        coupe.set("jouer.clic-maintenu-ms", 0);
        coupe.set("jouer.relache-ms", 0);
        assertEquals(0, Settings.lire(coupe).clicMaintenuMs());
        YamlConfiguration negatif = jar();
        negatif.set("jouer.clic-maintenu-ms", -1);
        assertTrue(refus(negatif).contains("jouer.clic-maintenu-ms"));
        YamlConfiguration court = jar();
        court.set("jouer.relache-ms", 200);
        String refus = refus(court);
        assertTrue(refus.contains("jouer.relache-ms") && refus.contains("jouer.clic-maintenu-ms"), refus);
    }

    @Test
    void uneCleAbsenteReprendLaValeurDuJar() throws Exception {
        YamlConfiguration serveur = new YamlConfiguration();
        serveur.set("taxe.pourcent", 5);
        serveur.set("pile-ou-face.commissions", List.of(5, 10));
        serveur.set("sons.refus", "ENTITY_VILLAGER_NO;1;1");
        serveur.setDefaults(jar());
        Settings s = Settings.lire(serveur);
        egaux("5", s.taxePourcent());
        assertEquals(12, s.maxOuvertesParIle());
        assertEquals(List.of(100_000L, 500_000L, 2_500_000L, 12_500_000L, 50_000_000L), s.mises());
        assertEquals(new Settings.Son("ENTITY_VILLAGER_NO", 1.0f, 1.0f), s.sons().get("refus"));
        assertEquals(new Settings.Son("ENTITY_PLAYER_LEVELUP", 0.7f, 1.2f), s.sons().get("gain"));
        assertEquals(32, s.distanceSymboles());
        assertEquals(new Settings.Rouleaux(0.02, 0.9, 2, List.of(30, 40, 50), 12, 3, 0.08), s.rouleaux());
    }

    /** Chaque réglage des attentes (barre, décompte en grand, tics, pièce qui flotte) hors de ses bornes est refusé, en nommant sa clé. */
    @Test
    void lesAttentesSeVerifient() throws Exception {
        for (var valeur : List.of(new Object[]{"attente.barre.segments", 0}, new Object[]{"attente.barre.segments", 101},
                new Object[]{"attente.barre.segments", "vingt"}, new Object[]{"attente.barre.caractere", ""},
                new Object[]{"attente.barre.caractere", "||"}, new Object[]{"attente.barre.caractere", " "},
                new Object[]{"attente.barre.caractere", "&"}, new Object[]{"attente.barre.caractere", "{"},
                new Object[]{"attente.barre.couleur-haute", "vert"}, new Object[]{"attente.barre.couleur-moyenne", ""},
                new Object[]{"attente.barre.couleur-basse", "&z"}, new Object[]{"attente.barre.couleur-vide", "&a|"},
                new Object[]{"roulette.decompte-geant.actif", "peut-être"}, new Object[]{"roulette.decompte-geant.taille", 0},
                new Object[]{"roulette.decompte-geant.taille", 11}, new Object[]{"roulette.decompte-geant.fond", "#80000"},
                new Object[]{"roulette.decompte-geant.fond", "noir"}, new Object[]{"roulette.decompte-geant.fin-secondes", -1},
                new Object[]{"roulette.tic-dernieres-secondes", -1}, new Object[]{"pile-ou-face.tic-dernieres-secondes", -1},
                new Object[]{"pile-ou-face.attente.actif", "non"}, new Object[]{"pile-ou-face.attente.hauteur", -1},
                new Object[]{"pile-ou-face.attente.hauteur", 17}, new Object[]{"pile-ou-face.attente.tour-ticks", 0},
                new Object[]{"pile-ou-face.attente.pas-ticks", 0})) {
            YamlConfiguration c = jar();
            c.set((String) valeur[0], valeur[1]);
            assertTrue(refus(c).contains((String) valeur[0]), valeur[0] + " = " + valeur[1]);
        }
        // un pas qui fait tourner la pièce de 150 degrés ou plus est refusé, en nommant les deux clés
        YamlConfiguration trop = jar();
        trop.set("pile-ou-face.attente.pas-ticks", 17);
        String refus = refus(trop);
        assertTrue(refus.contains("pile-ou-face.attente.tour-ticks") && refus.contains("pile-ou-face.attente.pas-ticks"), refus);
        assertFalse(refus.contains(" : "), refus);
        trop.set("pile-ou-face.attente.pas-ticks", 16);
        assertEquals(16, Settings.lire(trop).pileOuFace().attente().pasTicks());
        // les bornes permises
        YamlConfiguration bornes = jar();
        bornes.set("attente.barre.segments", 1);
        bornes.set("attente.barre.caractere", "█");
        bornes.set("attente.barre.couleur-haute", "&a&l");
        bornes.set("roulette.decompte-geant.fin-secondes", 0);
        bornes.set("roulette.tic-dernieres-secondes", 0);
        bornes.set("pile-ou-face.tic-dernieres-secondes", 0);
        bornes.set("pile-ou-face.attente.hauteur", 16);
        Settings s = Settings.lire(bornes);
        assertEquals(new Settings.Barre(1, "█", "&a&l", "&e", "&c", "&8"), s.attente().barre());
        assertEquals(0, s.roulette().decompteGeant().finSecondes());
        assertEquals(0, s.roulette().ticDernieresSecondes());
        assertEquals(0, s.pileOuFace().ticDernieresSecondes());
        assertEquals(16, s.pileOuFace().attente().hauteur());
        // le décompte en grand et la pièce qui flotte se coupent
        YamlConfiguration coupes = jar();
        coupes.set("roulette.decompte-geant.actif", false);
        coupes.set("pile-ou-face.attente.actif", false);
        assertFalse(Settings.lire(coupes).roulette().decompteGeant().actif());
        assertFalse(Settings.lire(coupes).pileOuFace().attente().actif());
        // un fichier de serveur qui ne les écrit pas reprend ceux du jar
        YamlConfiguration ancien = new YamlConfiguration();
        ancien.set("serveur", "autre");
        ancien.setDefaults(jar());
        assertEquals(new Settings.Attente(new Settings.Barre(20, "|", "&a", "&e", "&c", "&8")), Settings.lire(ancien).attente());
        assertEquals(new Settings.PieceEnAttente(true, 4.5, 40, 10), Settings.lire(ancien).pileOuFace().attente());
        assertEquals(new Settings.Son("BLOCK_NOTE_BLOCK_HAT", 0.6f, 1.6f), Settings.lire(ancien).sons().get("tic"));
    }

    @Test
    void uneCleSansValeurNiDefautRefusee() {
        assertTrue(refus(new YamlConfiguration()).contains("serveur"));
    }

    private static void refusDuPileOuFace(java.util.function.Consumer<YamlConfiguration> casse, String... cles) throws Exception {
        YamlConfiguration c = jar();
        casse.accept(c);
        String message = refus(c);
        for (String cle : cles) {
            assertTrue(message.contains(cle), message);
        }
        assertFalse(message.contains(" : "), message);
    }

    @Test
    void lePileOuFaceSeVerifie() throws Exception {
        refusDuPileOuFace(c -> c.set("pile-ou-face.commissions", List.of(1, 5)), "pile-ou-face.commissions", "taxe.pourcent");
        refusDuPileOuFace(c -> c.set("pile-ou-face.commission-par-defaut", 7), "pile-ou-face.commission-par-defaut");
        refusDuPileOuFace(c -> c.set("pile-ou-face.mises", List.of("1 000", "2 000", "3 000", "4 000", "5 000", "6 000", "7 000", "8 000")),
                "pile-ou-face.mises");
        refusDuPileOuFace(c -> c.set("pile-ou-face.mises", List.of("1 000", "1 000")), "pile-ou-face.mises");
        refusDuPileOuFace(c -> c.set("pile-ou-face.commissions", List.of(2, 2)), "pile-ou-face.commissions");
        refusDuPileOuFace(c -> c.set("pile-ou-face.commissions", List.of(2, 51)), "pile-ou-face.commissions");
        refusDuPileOuFace(c -> c.set("pile-ou-face.attente-secondes", 5), "pile-ou-face.attente-secondes");
        refusDuPileOuFace(c -> c.set("pile-ou-face.resultat-secondes", 0), "pile-ou-face.resultat-secondes");
        refusDuPileOuFace(c -> c.set("pile-ou-face.vol.montee-ticks", 0), "pile-ou-face.vol.montee-ticks");
        refusDuPileOuFace(c -> {
            c.set("pile-ou-face.vol.tours", 10);
            c.set("pile-ou-face.vol.pas-ticks", 4);
        }, "pile-ou-face.vol.tours", "pile-ou-face.vol.pas-ticks");
        refusDuPileOuFace(c -> c.set("pile-ou-face.vol.rebond", 5), "pile-ou-face.vol.rebond");
        refusDuPileOuFace(c -> c.set("pile-ou-face.vol.chute-ticks", 0), "pile-ou-face.vol.chute-ticks");
        refusDuPileOuFace(c -> c.set("pile-ou-face.vol.tours", 11), "pile-ou-face.vol.tours");
        YamlConfiguration cinq = jar();
        cinq.set("taxe.pourcent", 5);
        cinq.set("pile-ou-face.commissions", List.of(5, 10));
        assertEquals(List.of(5, 10), Settings.lire(cinq).pileOuFace().commissions());
    }

    // ---- Cascade ----

    @Test
    void laCascadeLivreeSeLit() throws Exception {
        Settings s = Settings.lire(jar());
        assertEquals("normale", s.profilCascadeParDefaut());
        Settings.Cascade c = s.cascade();
        assertEquals("minecraft:snowball", c.bille().objet());
        assertEquals(1.6, c.bille().grossissement(), 1e-9);
        assertEquals(4, c.chute().tremieTicks());
        assertEquals(3, c.chute().lacherTicks());
        assertEquals(5, c.chute().rebondTicks());
        assertEquals(1.1, c.chute().rebondHauteur(), 1e-9);
        assertEquals(1, c.chute().pasTicks());
        assertEquals(new Settings.Son("BLOCK_NOTE_BLOCK_HAT", 0.5f, 0.9f), c.chute().rebondSon());
        assertEquals(1.6f, c.chute().rebondHauteurFin());
        assertEquals(new Settings.Son("BLOCK_NOTE_BLOCK_BELL", 0.8f, 1.0f), c.chute().bacSon());
        assertEquals(0.36, c.bacs().taille(), 1e-9);
        // à la verticale, le × en haut, sans fond
        assertEquals(-90, c.bacs().rotation(), 1e-9);
        assertEquals(0, c.bacs().fond());
        assertEquals(8, c.bacs().distance());
        assertEquals(List.of(0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xFFFFFF), c.bacs().couleurs());
        assertTrue(c.bacs().ombre());
        assertEquals(3, c.bacs().pulsations());
        assertEquals(6, c.bacs().pulsationTicks());
        assertEquals(5, c.tensionRangee());
    }

    /** Le texte d'un bac prend la couleur de sa distance au centre, la même des deux côtés. */
    @Test
    void laCouleurDUnBacSuitSaDistanceAuCentre() {
        Settings.Cascade.Bacs bacs = new Settings.Cascade.Bacs(0.36, 8, List.of(0x38C24C, 0xA2D62E, 0xF7C81C, 0xF5801F, 0xE2333A),
                0, 0xFFFFFF, 0, 3, 1.3, 6, -90, true);
        assertEquals(0x38C24C, bacs.couleur(4));
        assertEquals(0xA2D62E, bacs.couleur(3));
        assertEquals(bacs.couleur(3), bacs.couleur(5));
        assertEquals(0xE2333A, bacs.couleur(0));
        assertEquals(0xE2333A, bacs.couleur(8));
        assertEquals(0xF5801F, bacs.couleur(1));
    }

    @Test
    void uneCascadeMalReglee() throws Exception {
        for (String[] faux : new String[][]{
                {"cascade.chute.rebond-ticks", "0", "cascade.chute.rebond-ticks"},
                {"cascade.chute.rebond-ticks", "41", "cascade.chute.rebond-ticks"},
                {"cascade.chute.lacher-ticks", "0", "cascade.chute.lacher-ticks"},
                {"cascade.chute.tremie-ticks", "-1", "cascade.chute.tremie-ticks"},
                {"cascade.chute.pas-ticks", "11", "cascade.chute.pas-ticks"},
                {"cascade.chute.rebond-hauteur", "9", "cascade.chute.rebond-hauteur"},
                {"cascade.bille.grossissement", "0", "cascade.bille.grossissement"},
                {"cascade.bille.objet", " ", "cascade.bille.objet"},
                {"cascade.sons.rebond", "BLOCK_NOTE_BLOCK_HAT", "cascade.sons.rebond"},
                {"cascade.sons.rebond-hauteur-fin", "3", "cascade.sons.rebond-hauteur-fin"},
                {"cascade.bacs.taille", "0", "cascade.bacs.taille"},
                {"cascade.bacs.distance", "0", "cascade.bacs.distance"},
                {"cascade.bacs.fond", "noir", "cascade.bacs.fond"},
                {"cascade.bacs.couleur-gagnant", "#FFF", "cascade.bacs.couleur-gagnant"},
                {"cascade.bacs.pulsations", "11", "cascade.bacs.pulsations"},
                {"cascade.bacs.pulsation-echelle", "0.5", "cascade.bacs.pulsation-echelle"},
                {"cascade.bacs.pulsation-ticks", "1", "cascade.bacs.pulsation-ticks"},
                {"cascade.tension.rangee", "8", "cascade.tension.rangee"},
                {"cascade.tension.rangee", "-1", "cascade.tension.rangee"},
                {"machines.profil-cascade", " ", "machines.profil-cascade"}}) {
            YamlConfiguration c = jar();
            c.set(faux[0], faux[1].matches("-?\\d+(\\.\\d+)?") ? (Object) Double.valueOf(faux[1]).doubleValue() : faux[1]);
            String message = refus(c);
            assertTrue(message.contains(faux[2]), faux[0] + " = " + faux[1] + " : " + message);
        }
    }

    @Test
    void lesCouleursDesBacsSontCinqEtLisibles() throws Exception {
        YamlConfiguration quatre = jar();
        quatre.set("cascade.bacs.couleurs", List.of("#38C24C", "#A2D62E", "#F7C81C", "#F5801F"));
        assertTrue(refus(quatre).contains("cascade.bacs.couleurs") && refus(quatre).contains("5 couleurs"), refus(quatre));
        YamlConfiguration illisible = jar();
        illisible.set("cascade.bacs.couleurs", List.of("#38C24C", "#A2D62E", "jaune", "#F5801F", "#E2333A"));
        assertTrue(refus(illisible).contains("cascade.bacs.couleurs") && refus(illisible).contains("#RRGGBB"), refus(illisible));
    }

    // ---- la rafale de la Cascade ----

    @Test
    void laRafaleLivreeSeLit() throws Exception {
        Settings.Cascade.Rafale r = Settings.lire(jar()).cascade().rafale();
        assertTrue(r.actif());
        assertEquals(4, r.intervalleTicks(), "le rythme du client pour un clic droit maintenu");
        assertEquals(10, r.billesMax());
        assertEquals(20, r.finSerieTicks());
        assertEquals(2, r.pasTicks());
        assertEquals("beau", r.feteAPartirDe());
        assertEquals(new Settings.Son("BLOCK_NOTE_BLOCK_CHIME", 0.6f, 0.7f), r.bacSon());
        assertEquals(1.9f, r.bacHauteurFin());
        assertEquals(2, r.rebondSonIntervalleTicks());
        assertEquals(12, r.bacAllumeTicks());
        assertEquals(24, r.piecesMax());
    }

    @Test
    void uneRafaleMalReglee() throws Exception {
        for (String[] faux : new String[][]{
                {"cascade.rafale.actif", "peut-être", "cascade.rafale.actif"},
                {"cascade.rafale.intervalle-ticks", "0", "cascade.rafale.intervalle-ticks"},
                {"cascade.rafale.intervalle-ticks", "21", "cascade.rafale.intervalle-ticks"},
                {"cascade.rafale.billes-max", "0", "cascade.rafale.billes-max"},
                {"cascade.rafale.billes-max", "21", "cascade.rafale.billes-max"},
                {"cascade.rafale.fin-serie-ticks", "-1", "cascade.rafale.fin-serie-ticks"},
                {"cascade.rafale.fin-serie-ticks", "201", "cascade.rafale.fin-serie-ticks"},
                {"cascade.rafale.pas-ticks", "0", "cascade.rafale.pas-ticks"},
                {"cascade.rafale.pas-ticks", "11", "cascade.rafale.pas-ticks"},
                {"cascade.rafale.fete-a-partir-de", " ", "cascade.rafale.fete-a-partir-de"},
                {"cascade.rafale.son-bac", "BLOCK_NOTE_BLOCK_CHIME", "cascade.rafale.son-bac"},
                {"cascade.rafale.son-bac", "BLOCK_NOTE_BLOCK_CHIME;0.6;3", "cascade.rafale.son-bac"},
                {"cascade.rafale.son-bac-hauteur-fin", "2.5", "cascade.rafale.son-bac-hauteur-fin"},
                {"cascade.rafale.son-bac-hauteur-fin", "0.4", "cascade.rafale.son-bac-hauteur-fin"},
                {"cascade.rafale.rebond-son-intervalle-ticks", "-1", "cascade.rafale.rebond-son-intervalle-ticks"},
                {"cascade.rafale.bac-allume-ticks", "201", "cascade.rafale.bac-allume-ticks"},
                {"cascade.rafale.pieces-max", "-1", "cascade.rafale.pieces-max"},
                {"cascade.rafale.pieces-max", "201", "cascade.rafale.pieces-max"}}) {
            YamlConfiguration c = jar();
            c.set(faux[0], faux[1].matches("-?\\d+(\\.\\d+)?") ? (Object) Double.valueOf(faux[1]).doubleValue() : faux[1]);
            String message = refus(c);
            assertTrue(message.contains(faux[2]), faux[0] + " = " + faux[1] + " : " + message);
        }
    }

    /** Le palier de la fête d'une rafale est un palier qui existe, et un palier retiré par l'équipe est dit à son nom. */
    @Test
    void laFeteDeLaRafaleSeFaitAUnPalierQuiExiste() throws Exception {
        YamlConfiguration inconnu = jar();
        inconnu.set("cascade.rafale.fete-a-partir-de", "legendaire");
        String message = refus(inconnu);
        assertTrue(message.contains("cascade.rafale.fete-a-partir-de") && message.contains("legendaire")
                && message.contains("petit, beau, gros, jackpot"), message);
        YamlConfiguration gros = jar();
        gros.set("cascade.rafale.fete-a-partir-de", "gros");
        assertEquals("gros", Settings.lire(gros).cascade().rafale().feteAPartirDe());
        // un palier retiré de fete.paliers laisse le réglage sans palier : refusé
        YamlConfiguration retire = jar();
        retire.set("fete.paliers.beau", null);
        assertTrue(refus(retire).contains("cascade.rafale.fete-a-partir-de"), refus(retire));
    }

    /** Le son de la bille qui tombe monte avec le multiplicateur : sa hauteur de fin n'est jamais sous celle de départ. */
    @Test
    void leSonDuBacDeLaRafaleMonteAvecLeMultiplicateur() throws Exception {
        YamlConfiguration c = jar();
        c.set("cascade.rafale.son-bac", "BLOCK_NOTE_BLOCK_CHIME;0.6;1.5");
        c.set("cascade.rafale.son-bac-hauteur-fin", 1.2);
        String message = refus(c);
        assertTrue(message.contains("cascade.rafale.son-bac-hauteur-fin") && message.contains("monte"), message);
        c.set("cascade.rafale.son-bac-hauteur-fin", 1.5);
        assertEquals(1.5f, Settings.lire(c).cascade().rafale().bacHauteurFin(), "égales : un son qui ne monte pas, permis");
    }

    @Test
    void uneRafaleEteinteOuAbsenteDuFichierDuServeur() throws Exception {
        YamlConfiguration eteinte = jar();
        eteinte.set("cascade.rafale.actif", false);
        assertFalse(Settings.lire(eteinte).cascade().rafale().actif());
        YamlConfiguration serveur = new YamlConfiguration();
        serveur.setDefaults(jar());
        assertEquals(10, Settings.lire(serveur).cascade().rafale().billesMax(), "un serveur sans la section reprend celle du jar");
    }

    @Test
    void uneCascadeAbsenteDuFichierDuServeurReprendLaCopieDuJar() throws Exception {
        YamlConfiguration serveur = new YamlConfiguration();
        serveur.setDefaults(jar());
        assertEquals(5, Settings.lire(serveur).cascade().chute().rebondTicks());
        assertEquals("normale", Settings.lire(serveur).profilCascadeParDefaut());
    }

    // ---- boutique du casino ----

    @Test
    void laBoutiqueLivreeVautDixMillionsCinqCentsPointsEtTroisEclats() throws Exception {
        Settings.Boutique b = Settings.lire(jar()).boutique();
        assertTrue(b.actif());
        assertEquals(1_000_000_000L, b.prix().argent());
        assertEquals(500, b.prix().points());
        assertEquals(3, b.prix().eclats());
        assertEquals(org.bukkit.Material.ECHO_SHARD, b.eclat());
        assertEquals(168L * 3_600_000L, b.limite().dureeMs());
        assertEquals(1, b.limite().parJoueur());
        assertEquals(1, b.limite().parIle());
        assertEquals("%shjobs_player_points%", b.points().placeholder());
        assertEquals("shjobsadmin points remove {joueur} {points}", b.points().commande());
        assertEquals("shjobsadmin points give {joueur} {points}", b.points().remboursement());
        assertEquals("blockdisplaycreator custom-block give {modele} {joueur} 1 silent", b.livraison());
    }

    @Test
    void unPrixAZeroRetireSonPaiementEtUnPrixNegatifOuIllisibleEstRefuse() throws Exception {
        YamlConfiguration gratuit = jar();
        gratuit.set("boutique.prix.argent", "0");
        gratuit.set("boutique.prix.points", 0);
        gratuit.set("boutique.prix.eclats", 0);
        assertTrue(Settings.lire(gratuit).boutique().prix().gratuit());
        YamlConfiguration sansMonnaie = jar();
        sansMonnaie.set("boutique.prix.argent", 0);
        assertEquals(0, Settings.lire(sansMonnaie).boutique().prix().argent());
        assertEquals(500, Settings.lire(sansMonnaie).boutique().prix().points());

        YamlConfiguration negatif = jar();
        negatif.set("boutique.prix.argent", "-5");
        assertTrue(refus(negatif).startsWith("boutique.prix.argent"), refus(negatif));
        YamlConfiguration illisible = jar();
        illisible.set("boutique.prix.argent", "beaucoup");
        assertTrue(refus(illisible).startsWith("boutique.prix.argent"), refus(illisible));
        YamlConfiguration points = jar();
        points.set("boutique.prix.points", -1);
        assertTrue(refus(points).startsWith("boutique.prix.points"), refus(points));
        YamlConfiguration eclats = jar();
        eclats.set("boutique.prix.eclats", Settings.ECLATS_MAX + 1);
        assertTrue(refus(eclats).startsWith("boutique.prix.eclats"), refus(eclats));
        eclats.set("boutique.prix.eclats", Settings.ECLATS_MAX);
        assertEquals(Settings.ECLATS_MAX, Settings.lire(eclats).boutique().prix().eclats());
    }

    @Test
    void lObjetDesEclatsDoitExister() throws Exception {
        YamlConfiguration autre = jar();
        autre.set("boutique.eclat.objet", "minecraft:amethyst_shard");
        assertEquals(org.bukkit.Material.AMETHYST_SHARD, Settings.lire(autre).boutique().eclat());
        YamlConfiguration inconnu = jar();
        inconnu.set("boutique.eclat.objet", "ECLAT_DE_REVE");
        assertEquals("boutique.eclat.objet écrit un objet inconnu « ECLAT_DE_REVE »", refus(inconnu));
        YamlConfiguration air = jar();
        air.set("boutique.eclat.objet", "AIR");
        assertTrue(refus(air).startsWith("boutique.eclat.objet"), refus(air));
        YamlConfiguration vide = jar();
        vide.set("boutique.eclat.objet", "");
        assertEquals("boutique.eclat.objet ne peut pas être vide", refus(vide));
    }

    @Test
    void laLimiteSeLitEnHeuresEtChaqueNombreADesBornes() throws Exception {
        YamlConfiguration deux = jar();
        deux.set("boutique.limite.duree-heures", 24);
        deux.set("boutique.limite.par-joueur", 2);
        deux.set("boutique.limite.par-ile", 0);
        Settings.Boutique b = Settings.lire(deux).boutique();
        assertEquals(24L * 3_600_000L, b.limite().dureeMs());
        assertEquals(2, b.limite().parJoueur());
        assertEquals(0, b.limite().parIle());
        for (String cle : List.of("duree-heures", "par-joueur", "par-ile")) {
            YamlConfiguration trop = jar();
            trop.set("boutique.limite." + cle, cle.equals("duree-heures") ? 8_761 : Settings.ACHATS_MAX + 1);
            assertTrue(refus(trop).startsWith("boutique.limite." + cle), refus(trop));
            YamlConfiguration negatif = jar();
            negatif.set("boutique.limite." + cle, -1);
            assertTrue(refus(negatif).startsWith("boutique.limite." + cle), refus(negatif));
        }
        YamlConfiguration sansDuree = jar();
        sansDuree.set("boutique.limite.duree-heures", 0);
        assertTrue(refus(sansDuree).startsWith("boutique.limite.duree-heures"), refus(sansDuree));
    }

    @Test
    void lesCommandesDoiventPorterLesVariablesQuiLesRendentUtiles() throws Exception {
        YamlConfiguration sansJoueur = jar();
        sansJoueur.set("boutique.livraison.commande", "blockdisplaycreator custom-block give {modele} nina 1 silent");
        assertEquals("boutique.livraison.commande doit contenir {joueur} (« blockdisplaycreator custom-block give {modele} nina 1 silent » lu)",
                refus(sansJoueur));
        YamlConfiguration sansModele = jar();
        sansModele.set("boutique.livraison.commande", "give {joueur} diamond");
        assertTrue(refus(sansModele).startsWith("boutique.livraison.commande doit contenir {modele}"), refus(sansModele));
        YamlConfiguration sansPoints = jar();
        sansPoints.set("boutique.points.commande", "shjobsadmin points remove {joueur} 500");
        assertTrue(refus(sansPoints).startsWith("boutique.points.commande doit contenir {points}"), refus(sansPoints));
        YamlConfiguration sansRemboursement = jar();
        sansRemboursement.set("boutique.points.remboursement", "");
        assertEquals("boutique.points.remboursement ne peut pas être vide", refus(sansRemboursement));
        YamlConfiguration sansPlaceholder = jar();
        sansPlaceholder.set("boutique.points.placeholder", " ");
        assertEquals("boutique.points.placeholder ne peut pas être vide", refus(sansPlaceholder));
        // une barre oblique de tête, comme on tape une commande, est enlevée
        YamlConfiguration barre = jar();
        barre.set("boutique.livraison.commande", "/give {joueur} diamond 1 {modele}");
        assertEquals("give {joueur} diamond 1 {modele}", Settings.lire(barre).boutique().livraison());
    }

    @Test
    void sansPointsAPayerLesCommandesDePointsNeSontPasExigees() throws Exception {
        YamlConfiguration c = jar();
        c.set("boutique.prix.points", 0);
        c.set("boutique.points.placeholder", "");
        c.set("boutique.points.commande", "");
        c.set("boutique.points.remboursement", "");
        Settings.Boutique b = Settings.lire(c).boutique();
        assertEquals(0, b.prix().points());
        assertEquals("", b.points().commande());
    }

    @Test
    void laVerificationDesPointsEtLExplicationOntLeursBornes() throws Exception {
        YamlConfiguration verification = jar();
        verification.set("boutique.points.verification-ticks", 0);
        assertTrue(refus(verification).startsWith("boutique.points.verification-ticks"), refus(verification));
        YamlConfiguration pose = jar();
        pose.set("accueil.delai-pose-ticks", 201);
        assertTrue(refus(pose).startsWith("accueil.delai-pose-ticks"), refus(pose));
        YamlConfiguration lien = jar();
        lien.set("accueil.lien-heures", 0);
        assertTrue(refus(lien).startsWith("accueil.lien-heures"), refus(lien));
        assertEquals(10, Settings.lire(jar()).accueil().delaiPoseTicks());
        assertEquals(24, Settings.lire(jar()).accueil().lienHeures());
    }

    @Test
    void unServeurSansLaBoutiqueReprendLaCopieDuJar() throws Exception {
        YamlConfiguration serveur = new YamlConfiguration();
        serveur.setDefaults(jar());
        assertEquals(1_000_000_000L, Settings.lire(serveur).boutique().prix().argent());
        assertEquals(500, Settings.lire(serveur).boutique().prix().points());
    }
}
