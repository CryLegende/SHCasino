package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.jeux.roulette.ChargeurRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.Roue;
import org.Cry_Legende.sHCasino.jeux.roulette.TypeMise;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class JeuRouletteTest {

    private static YamlConfiguration livre(String nom) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.load(new InputStreamReader(JeuRouletteTest.class.getResourceAsStream("/" + nom), StandardCharsets.UTF_8));
        return y;
    }

    private static ProfilRoulette europeenne() throws Exception {
        return ChargeurRoulette.charger(livre(ChargeurRoulette.FICHIER), new BigDecimal("85"), new BigDecimal("97.5")).get("europeenne");
    }

    private static Map<String, Modele> modeles(ProfilRoulette europeenne) throws Exception {
        return Modeles.charger(livre(Modeles.FICHIER), Map.of("europeenne", europeenne));
    }

    /** Un profil sur une roue de 38 cases (0 à 37) : le 37 n'est peint sur aucun modèle livré. */
    private static ProfilRoulette surTrenteHuitCases() throws Exception {
        List<String> cases = new ArrayList<>();
        for (int i = 0; i <= 37; i++) {
            cases.add(Integer.toString(i));
        }
        Roue roue = new Roue(cases);
        TypeMise rouge = new TypeMise("rouge", "Rouge", roue.numeros(Roue.Couleur.ROUGE), 2);
        return ProfilRoulette.creer("grande", "Grande", roue, List.of(rouge), new BigDecimal("85"), new BigDecimal("97.5"));
    }

    @Test
    void leJeuEstCeluiDesRoulettes() {
        assertEquals(Modeles.ROULETTE, new JeuRoulette(null).id());
    }

    @Test
    void unProfilQuiNeTientPasSurLaRouePrendCeluiParDefaut() throws Exception {
        ProfilRoulette europeenne = europeenne();
        Map<String, ProfilRoulette> profils = new LinkedHashMap<>();
        profils.put("europeenne", europeenne);
        profils.put("grande", surTrenteHuitCases());
        Modele table = modeles(europeenne).get("casino_table_roulette");
        assertSame(europeenne, JeuRoulette.profil(profils, table, "grande", "europeenne"));
        assertSame(europeenne, JeuRoulette.profil(profils, table, "europeenne", "europeenne"));
    }

    @Test
    void unProfilDisparuPrendCeluiParDefaut() throws Exception {
        ProfilRoulette europeenne = europeenne();
        Modele table = modeles(europeenne).get("casino_roulette_seule");
        assertSame(europeenne, JeuRoulette.profil(Map.of("europeenne", europeenne), table, "fantome", "europeenne"));
        assertNull(JeuRoulette.profil(Map.of("europeenne", europeenne), table, "fantome", "absent"), "ni l'un ni l'autre");
    }

    /** Un modèle sans roue (une machine à sous gardée sous le jeu roulette, modèle rechargé à chaud) ne joue pas. */
    @Test
    void unModeleSansRoueNAPasDeProfil() throws Exception {
        ProfilRoulette europeenne = europeenne();
        Modele machine = modeles(europeenne).get("casino_machine_classique");
        assertNull(JeuRoulette.profil(Map.of("europeenne", europeenne), machine, "europeenne", "europeenne"));
        assertNull(JeuRoulette.profil(Map.of("europeenne", europeenne), null, "europeenne", "europeenne"), "un modèle retiré");
    }

    @Test
    void laBilleDureLAnimationPuisSonRoulement() throws Exception {
        Modele table = modeles(europeenne()).get("casino_table_roulette");
        assertEquals(48, table.dureeAnimationTicks());
        Settings.Bille bille = new Settings.Bille("minecraft:snowball", 1.6, 4, 30, 20, 3, 0.8, 1);
        assertEquals(78, JeuRoulette.dureeTirage(table, bille));
    }

    @Test
    void leNumeroSeLitAvecSaCouleur(@TempDir File dossier) throws Exception {
        File fichier = new File(dossier, "messages.yml");
        Files.writeString(fichier.toPath(), "{}\n", StandardCharsets.UTF_8);
        Messages messages;
        try (InputStream copie = JeuRouletteTest.class.getResourceAsStream("/messages.yml")) {
            messages = Messages.charger(fichier, copie);
        }
        assertEquals("17 noir", JeuRoulette.numeroLisible(messages, Roue.Couleur.NOIR, "17"));
        assertEquals("0 vert", JeuRoulette.numeroLisible(messages, Roue.Couleur.VERT, "0"));
        assertEquals("1 rouge", JeuRoulette.numeroLisible(messages, Roue.Couleur.ROUGE, "1"));
    }
}
