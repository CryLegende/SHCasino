package org.Cry_Legende.sHCasino;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.menus.ConfigGains;
import org.Cry_Legende.sHCasino.menus.FicheGains;
import org.Cry_Legende.sHCasino.suivi.Gagnants;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La fiche des gains construite sur les fichiers livrés : ce qu'un visiteur y lit. */
class FicheGainsTest {
    Contenu contenu;

    @BeforeEach
    void lire(@TempDir File dossier) throws Exception {
        ContenuTest.copierLivres(dossier);
        contenu = Contenu.lire(dossier, ContenuTest::jar);
    }

    static String plat(Component c) {
        return PlainTextComponentSerializer.plainText().serialize(c).replace(' ', ' ');
    }

    static String plat(List<Component> lignes) {
        return String.join("\n", lignes.stream().map(FicheGainsTest::plat).toList());
    }

    @Test void laMachineASousMontreSesLignesLaPlusGrosseDAbordAvecLeurChance() {
        FicheGains.Fiche f = FicheGains.sous(contenu.messages(), contenu.profilsSous().get("classique"));
        String entete = plat(f.description());
        assertTrue(entete.contains("Rend 92,5 %") && entete.contains("1 partie sur 2 rapporte"), entete);
        assertEquals(contenu.profilsSous().get("classique").lignes().size(), f.entrees().size());
        assertTrue(plat(f.entrees().get(0).nom()).contains("Diamant · Diamant · Diamant"), plat(f.entrees().get(0).nom()));
        assertTrue(plat(f.entrees().get(0).nom()).contains("×5"), plat(f.entrees().get(0).nom()));
        assertEquals("minecraft:diamond", f.entrees().get(0).objet());
        for (FicheGains.Entree e : f.entrees()) {
            String texte = plat(e.nom()) + plat(e.description());
            assertTrue(texte.contains("1 partie sur "), texte);
            assertFalse(texte.contains("{") || texte.contains(" : "), texte);
        }
        assertTrue(f.entrees().stream().anyMatch(e -> plat(e.description()).contains("troisième différent")));
    }

    @Test void laRouletteMontreChaqueTypeDeMiseAvecNumerosMultipleEtRetour() {
        var profil = contenu.profilsRoulette().get("europeenne");
        FicheGains.Fiche f = FicheGains.roulette(contenu.messages(), profil);
        assertEquals(profil.types().size(), f.entrees().size());
        assertTrue(plat(f.description()).contains("Rend jusqu'à"), plat(f.description()));
        String tout = f.entrees().stream().map(e -> plat(e.nom()) + " " + plat(e.description())).reduce("", (a, b) -> a + "\n" + b);
        assertTrue(tout.contains("×36") && tout.contains("97,2 %"), tout);
        assertFalse(tout.contains("{") || tout.contains(" : "), tout);
    }

    @Test void leDuelMontreCeQueLeGagnantRecoitPourChaqueMisePermise() throws Exception {
        Machine table = new Machine(3, new CleBloc("w", 0, 0, 0), "casino_pile_ou_face", new UUID(1, 1), true, 100_000, "5", null,
                Machine.RecordGain.AUCUN, 0L);
        FicheGains.Fiche f = FicheGains.duel(contenu.messages(), contenu.settings(), table);
        assertEquals(contenu.settings().pileOuFace().mises().size(), f.entrees().size());
        assertTrue(plat(f.description()).contains("5 %"), plat(f.description()));
        // une mise de 1 000 : 2 000 de pot moins 5 % = 1 900
        assertTrue(plat(f.entrees().get(0).description()).contains("1 900"), plat(f.entrees().get(0).description()));
        table.mises(List.of(100_000L));
        assertEquals(1, FicheGains.duel(contenu.messages(), contenu.settings(), table).entrees().size());
    }

    @Test void lesDerniersGainsDisentIlYACombienDeTemps() {
        var m = contenu.messages();
        assertEquals("à l'instant", FicheGains.ilYA(m, 3_000));
        assertEquals("il y a 45 s", FicheGains.ilYA(m, 45_000));
        assertEquals("il y a 3 min", FicheGains.ilYA(m, 3 * 60_000L + 5_000));
        assertEquals("il y a 2 h", FicheGains.ilYA(m, 2 * 3_600_000L));
        assertEquals("il y a 4 j", FicheGains.ilYA(m, 4 * 86_400_000L));
        assertEquals("à l'instant", FicheGains.ilYA(m, -5));
        assertTrue(plat(FicheGains.dernieres(m, List.of(), 0)).contains("Aucun gain"));
        String lignes = plat(FicheGains.dernieres(m, List.of(new Gagnants.Gain("LAPRAI", 25_000_000L, 0)), 3 * 60_000L));
        assertEquals("\n• LAPRAI +250 000 SHCoins • il y a 3 min", lignes);
    }

    @Test void leFichierDesGainsSeLitEtRefuseLesPlagesFausses() throws Exception {
        ConfigGains c = contenu.gains();
        assertEquals(21, c.casesLignes().size());
        assertEquals(10, c.casesLignes().get(0));
        assertEquals(List.of(10, 11, 12, 13, 14, 15, 16), c.casesLignes().subList(0, 7));
        assertEquals(19, c.casesLignes().get(7));
        assertEquals(34, c.casesLignes().get(20));
        String livre = new String(ContenuTest.jar(ConfigGains.FICHIER).readAllBytes(), StandardCharsets.UTF_8);
        for (String faux : List.of("\"9-45\"", "\"20-40\"", "\"abc\"", "\"35-9\"")) {
            YamlConfiguration y = new YamlConfiguration();
            y.loadFromString(livre.replace("\"10-16, 19-25, 28-34\"", faux));
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> ConfigGains.lire(y), faux);
            assertTrue(e.getMessage().contains("cases-lignes"), e.getMessage());
        }
    }

    @Test void lesTextesDeLaFicheSontLivres() {
        for (String cle : List.of("menus.gains.titre", "menus.gains.entete.nom", "menus.gains.dernieres.nom", "menus.gains.precedent.nom",
                "menus.gains.suivant.nom", "menus.gains.boutique.nom", "menus.gains.liaison-symboles")) {
            assertFalse(contenu.messages().brut(cle, Map.of("nom", "X", "page", "1", "pages", "2")).isEmpty(), cle);
        }
    }

    // ---- Cascade ----

    private static List<String> objetsCascade(Contenu contenu) {
        return contenu.gains().objetsCascade().stream().map(Enum::name).toList();
    }

    /** La fiche d'une Cascade : un bac par entrée, de gauche à droite, avec son gain et sa chance en pourcent. */
    @Test void laCascadeMontreSesNeufBacsAvecLeurGainEtLeurChance() {
        var profil = contenu.profilsCascade().get("normale");
        FicheGains.Fiche f = FicheGains.cascade(contenu.messages(), profil, objetsCascade(contenu));
        assertEquals(9, f.entrees().size());
        List<String> noms = f.entrees().stream().map(e -> plat(e.nom())).toList();
        assertEquals(List.of("Bac 1 • ×11", "Bac 2 • ×3", "Bac 3 • ×1,2", "Bac 4 • ×0,7", "Bac 5 • ×0,4", "Bac 6 • ×0,7", "Bac 7 • ×1,2",
                "Bac 8 • ×3", "Bac 9 • ×11"), noms);
        List<String> chances = f.entrees().stream().map(e -> plat(e.description())).toList();
        assertTrue(chances.get(0).contains("0,39 %") && chances.get(0).contains("1 bille sur 256"), chances.get(0));
        assertTrue(chances.get(1).contains("3,13 %") && chances.get(1).contains("1 bille sur 32"), chances.get(1));
        assertTrue(chances.get(2).contains("10,94 %"), chances.get(2));
        assertTrue(chances.get(3).contains("21,88 %"), chances.get(3));
        assertTrue(chances.get(4).contains("27,34 %") && chances.get(4).contains("1 bille sur 4"), chances.get(4));
        assertEquals(chances.get(0), chances.get(8), "les bacs se répondent de part et d'autre du centre");
        assertEquals(chances.get(3), chances.get(5));
    }

    /** Un bac qui paie moins que la mise le dit : il rend une part, ce n'est pas un gain. */
    @Test void unBacSousLaMiseDitQuIlNeRendQuUnePart() {
        FicheGains.Fiche f = FicheGains.cascade(contenu.messages(), contenu.profilsCascade().get("normale"), objetsCascade(contenu));
        for (int bac = 0; bac < 9; bac++) {
            boolean sous = contenu.profilsCascade().get("normale").multiplicateurCentiemes(bac) < 100;
            assertEquals(sous, plat(f.entrees().get(bac).description()).contains("Rend une part de la mise"), "bac " + (bac + 1));
        }
    }

    @Test void lEnteteDeLaCascadeDitLeRetourLaChanceDeGagnerEtLePlusGrosGain() {
        FicheGains.Fiche f = FicheGains.cascade(contenu.messages(), contenu.profilsCascade().get("risquee"), objetsCascade(contenu));
        String entete = plat(f.description());
        assertTrue(entete.contains("Rend 95 %"), entete);
        assertTrue(entete.contains("1 bille sur 3 rend au moins la mise"), entete);
        assertTrue(entete.contains("Plus gros gain ×27"), entete);
        assertTrue(plat(f.nom()).contains("Risquée"), plat(f.nom()));
        String tout = f.entrees().stream().map(e -> plat(e.nom()) + " " + plat(e.description())).reduce("", (a, b) -> a + "\n" + b);
        assertFalse(tout.contains("{") || tout.contains(" : "), tout);
    }

    /** Chaque bac montre l'objet de sa couleur : du centre au bord, vert, jaune, rouge, des deux côtés. */
    @Test void lesBacsPrennentLObjetDeLeurDistanceAuCentre() {
        FicheGains.Fiche f = FicheGains.cascade(contenu.messages(), contenu.profilsCascade().get("douce"), objetsCascade(contenu));
        assertEquals("RED_CONCRETE", f.entrees().get(0).objet());
        assertEquals("RED_CONCRETE", f.entrees().get(8).objet());
        assertEquals("GREEN_CONCRETE", f.entrees().get(4).objet());
        assertEquals("YELLOW_CONCRETE", f.entrees().get(2).objet());
        assertEquals(contenu.gains().objetDuBac(5), org.bukkit.Material.LIME_CONCRETE);
    }

    @Test void leFichierDesGainsRefuseUneListeDObjetsDeCascadeIncomplete() throws Exception {
        String livre = new String(ContenuTest.jar(ConfigGains.FICHIER).readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        YamlConfiguration court = new YamlConfiguration();
        court.loadFromString(livre.replace("  - RED_CONCRETE\n", ""));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> ConfigGains.lire(court));
        assertTrue(e.getMessage().contains("objets-cascade") && e.getMessage().contains("5 objets"), e.getMessage());
        YamlConfiguration inconnu = new YamlConfiguration();
        inconnu.loadFromString(livre.replace("  - RED_CONCRETE", "  - BOULE_ROUGE"));
        e = assertThrows(IllegalArgumentException.class, () -> ConfigGains.lire(inconnu));
        assertTrue(e.getMessage().contains("objets-cascade") && e.getMessage().contains("BOULE_ROUGE"), e.getMessage());
    }

    @Test void lesChancesSEcriventALaFrancaise() {
        assertEquals("0,39 %", FicheGains.pourcentChance(1.0 / 256));
        assertEquals("3,13 %", FicheGains.pourcentChance(8.0 / 256));
        assertEquals("27,34 %", FicheGains.pourcentChance(70.0 / 256));
        assertEquals("50 %", FicheGains.pourcentChance(0.5));
        assertEquals("100 %", FicheGains.pourcentChance(1));
    }
}
