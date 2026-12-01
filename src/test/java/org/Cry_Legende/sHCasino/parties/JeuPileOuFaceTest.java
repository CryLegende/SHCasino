package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.duel.Duel;
import org.Cry_Legende.sHCasino.jeux.roulette.ChargeurRoulette;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Machine;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JeuPileOuFaceTest {

    static final UUID ILE = new UUID(1, 1);

    private static YamlConfiguration livre(String nom) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.load(new InputStreamReader(JeuPileOuFaceTest.class.getResourceAsStream("/" + nom), StandardCharsets.UTF_8));
        return y;
    }

    private static Machine table(String profil, List<Long> mises) {
        return new Machine(1, new CleBloc("superiorworld", 1, 64, 0), "casino_pile_ou_face", ILE, true, 500_000, profil, null,
                Machine.RecordGain.AUCUN, 0L, "pile-ou-face", mises);
    }

    @Test
    void leJeuEstCeluiDuPileOuFace() {
        assertEquals(Modeles.PILE_OU_FACE, new JeuPileOuFace(null).id());
    }

    @Test
    void lesMisesPermisesSuiventLaListeDuServeur() throws Exception {
        Settings.PileOuFace reglages = Settings.lire(livre("config.yml")).pileOuFace();
        assertEquals(reglages.mises(), JeuPileOuFace.misesPermises(table("5", List.of()), reglages));
        assertEquals(List.of(500_000L), JeuPileOuFace.misesPermises(table("5", List.of(500_000L)), reglages));
        assertEquals(List.of(100_000L, 500_000L), JeuPileOuFace.misesPermises(table("5", List.of(500_000L, 100_000L)), reglages));
        assertEquals(reglages.mises(), JeuPileOuFace.misesPermises(table("5", List.of(999L)), reglages),
                "une mise que le serveur ne propose plus n'en laisse aucune : toutes reviennent");
    }

    @Test
    void uneCommissionInconnuePrendCelleParDefaut() throws Exception {
        Settings.PileOuFace reglages = Settings.lire(livre("config.yml")).pileOuFace();
        assertEquals(10, JeuPileOuFace.commission(table("10", List.of()), reglages));
        assertEquals(5, JeuPileOuFace.commission(table("7", List.of()), reglages));
        assertEquals(5, JeuPileOuFace.commission(table("classique", List.of()), reglages));
    }

    /** 6 ticks avant que la pièce parte, 56 en l'air, 4 de rebond : 66. */
    @Test
    void laDureeDuLancerEstLeLancementPlusLeVol() throws Exception {
        Map<String, Modele> modeles = Modeles.charger(livre(Modeles.FICHIER), ChargeurRoulette.charger(livre(ChargeurRoulette.FICHIER),
                new BigDecimal("85"), new BigDecimal("97.5")));
        Modele modele = modeles.get("casino_pile_ou_face");
        Settings.Vol vol = Settings.lire(livre("config.yml")).pileOuFace().vol();
        assertEquals(66, JeuPileOuFace.dureeLancer(modele, vol));
    }

    @Test
    void leCoteSeLitDansMessages(@TempDir File dossier) throws Exception {
        File fichier = new File(dossier, "messages.yml");
        Files.writeString(fichier.toPath(), "{}\n", StandardCharsets.UTF_8);
        try (InputStream copie = JeuPileOuFaceTest.class.getResourceAsStream("/messages.yml")) {
            Messages messages = Messages.charger(fichier, copie);
            assertEquals("Pile", JeuPileOuFace.cote(messages, Duel.Cote.PILE));
            assertEquals("Face", JeuPileOuFace.cote(messages, Duel.Cote.FACE));
        }
    }

    /** Le gagnant lit contre qui il a gagné : le nom de celui qu'il a battu, jamais le sien, que ce soit celui qui a ouvert ou celui qui a relevé. */
    @Test void leGagnantLitLeNomDeCeluiQuIlABattu() {
        UUID a = new UUID(2, 1), b = new UUID(2, 2);
        assertEquals("BOB", JeuPileOuFace.Dernier.de(a, true, "ALICE", "BOB", Duel.Cote.PILE, 950_000).perdant());
        assertEquals("ALICE", JeuPileOuFace.Dernier.de(b, false, "ALICE", "BOB", Duel.Cote.FACE, 950_000).perdant());
        assertEquals(a, JeuPileOuFace.Dernier.de(a, true, "ALICE", "BOB", Duel.Cote.PILE, 950_000).gagnant());
    }
}
