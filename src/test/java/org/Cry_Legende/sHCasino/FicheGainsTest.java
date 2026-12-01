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
            assertTrue(texte.contains("1 sur "), texte);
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
        assertEquals("LAPRAI +250 000 • il y a 3 min", lignes);
    }

    @Test void leFichierDesGainsSeLitEtRefuseLesPlagesFausses() throws Exception {
        ConfigGains c = contenu.gains();
        assertEquals(27, c.casesLignes().size());
        assertEquals(9, c.casesLignes().get(0));
        assertEquals(35, c.casesLignes().get(26));
        String livre = new String(ContenuTest.jar(ConfigGains.FICHIER).readAllBytes(), StandardCharsets.UTF_8);
        for (String faux : List.of("\"9-45\"", "\"20-40\"", "\"abc\"", "\"35-9\"")) {
            YamlConfiguration y = new YamlConfiguration();
            y.loadFromString(livre.replace("\"9-35\"", faux));
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> ConfigGains.lire(y), faux);
            assertTrue(e.getMessage().contains("cases-lignes"), e.getMessage());
        }
    }

    @Test void lesTextesDeLaFicheSontLivresEtTutoient() {
        for (String cle : List.of("menus.gains.titre", "menus.gains.entete.nom", "menus.gains.dernieres.nom", "menus.gains.precedent.nom",
                "menus.gains.suivant.nom", "menus.gains.fermer.nom", "menus.gains.liaison-symboles")) {
            assertFalse(contenu.messages().brut(cle, Map.of("nom", "X", "page", "1", "pages", "2")).isEmpty(), cle);
        }
    }
}
