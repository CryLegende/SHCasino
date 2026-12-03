package org.Cry_Legende.sHCasino.menus;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.donnees.Lectures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StatsMachineTest {
    static final UUID NINA = new UUID(2, 1);
    Messages messages;

    @BeforeEach
    void preparer(@TempDir File dossier) throws Exception {
        File fichier = new File(dossier, "messages.yml");
        Files.writeString(fichier.toPath(), "{}\n", StandardCharsets.UTF_8);
        try (InputStream copie = StatsMachineTest.class.getResourceAsStream("/messages.yml")) {
            messages = Messages.charger(fichier, copie);
        }
    }

    static String plat(List<Component> lignes) {
        return String.join("\n", lignes.stream().map(l -> PlainTextComponentSerializer.plainText().serialize(l)).toList());
    }

    @Test void lesDeuxPeriodesMontrentPartiesMiseReverseBeneficeEtPlusGrosGain() {
        Lectures.Statistiques semaine = new Lectures.Statistiques(12, 1_000_000, 20_000, 400_000, 3,
                new Lectures.GrosGain(250_000, NINA, 5));
        Lectures.Statistiques pose = new Lectures.Statistiques(40, 4_000_000, 80_000, 4_500_000, 6, null);
        String texte = plat(StatsMachine.lignes(messages, new StatsMachine.Bilan(semaine, pose), id -> "Nina"));
        for (String attendu : List.of("7 derniers jours", "Depuis la pose", "12 parties", "10 000", "4 000", "+5 800", "2 500",
                "Nina", "40 parties", "-5 800", "Aucun gain", "Cliquez pour les relire")) {
            assertTrue(texte.contains(attendu), attendu + " dans\n" + texte);
        }
        assertFalse(texte.contains("{") || texte.contains(" : "), texte);
    }

    @Test void uneMachineSansPartieLeDitEtUneSeuleSeDitAuSingulier() {
        Lectures.Statistiques rien = new Lectures.Statistiques(0, 0, 0, 0, 0, null);
        Lectures.Statistiques une = new Lectures.Statistiques(1, 100_000, 2_000, 0, 1, null);
        String texte = plat(StatsMachine.lignes(messages, new StatsMachine.Bilan(rien, une), id -> null));
        assertTrue(texte.contains("Aucune partie"), texte);
        assertTrue(texte.contains("1 partie,") && !texte.contains("1 parties"), texte);
        assertEquals(1, texte.split("Aucune partie", -1).length - 1);
    }

    @Test void lesTextesDuMenuDuProprietaireCompletSontLivres() {
        for (String cle : List.of("menus.proprietaire.profil.nom", "menus.proprietaire.nom.nom", "menus.proprietaire.stats.nom",
                "menus.proprietaire.profil.ligne", "menus.proprietaire.profil.ligne-actuel",
                "menus.proprietaire.profil.ligne-roulette", "menus.proprietaire.profil.ligne-roulette-actuel",
                "erreur.nom-trop-court", "erreur.nom-trop-long", "erreur.casino-recharge", "dialogue.nom.valider",
                "dialogue.nom.annuler", "dialogue.nom.champ")) {
            String texte = messages.brut(cle, java.util.Map.of("profil", "Prudente", "retour", "95,2 %", "sur", "4", "min", "3",
                    "max", "24"));
            assertFalse(texte.isEmpty(), cle);
            assertFalse(texte.contains("{") || texte.contains(" : "), cle + " : " + texte);
        }
        assertEquals(3, messages.liste("dialogue.nom.titre").size());
        assertEquals("&8• &7Prudente, rend &a95,2 %&7, gagne 1 partie sur &e4", messages.brut(
                "menus.proprietaire.profil.ligne", java.util.Map.of("profil", "Prudente", "retour", "95,2 %", "sur", "4")));
    }
}
