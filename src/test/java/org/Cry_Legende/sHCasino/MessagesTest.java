package org.Cry_Legende.sHCasino;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.Cry_Legende.sHCasino.parties.Refus;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.prix.PrixInvalide;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessagesTest {

    private static Messages depuis(File dossier, String contenuServeur) throws Exception {
        File fichier = new File(dossier, "messages.yml");
        Files.writeString(fichier.toPath(), contenuServeur, StandardCharsets.UTF_8);
        try (InputStream copie = MessagesTest.class.getResourceAsStream("/messages.yml")) {
            return Messages.charger(fichier, copie);
        }
    }

    /** Un fichier livré illisible rendrait tous les messages vides sans autre signe. */
    @Test
    void lesFichiersLivresSontLisibles() throws Exception {
        for (String fichier : List.of("/messages.yml", "/config.yml", "/plugin.yml")) {
            String texte = new String(MessagesTest.class.getResourceAsStream(fichier).readAllBytes(), StandardCharsets.UTF_8);
            new YamlConfiguration().loadFromString(texte);
        }
    }

    /** Chaque refus que Prix.lire peut lever a son texte dans le fichier livré, sinon le joueur ne lit rien. */
    @Test
    void chaqueRefusDePrixATonTexteLivre(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "{}\n");
        Set<String> cles = new TreeSet<>();
        for (String saisie : List.of("", "-5", "abc", "1,005", "0,001")) {
            try {
                Prix.lire(saisie);
            } catch (PrixInvalide e) {
                cles.add(e.cleMessage());
            }
        }
        assertEquals(Set.of("erreur.prix-vide", "erreur.prix-negatif", "erreur.prix-invalide", "erreur.prix-decimales"), cles);
        for (String cle : cles) {
            assertFalse(messages.brut(cle, Map.of("saisie", "abc")).isEmpty(), cle);
        }
    }

    @Test
    void uneCleAbsenteReprendLeTexteLivreEtUneChaineVideReste(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "erreur:\n  prix-vide: \"\"\n");
        assertEquals("", messages.brut("erreur.prix-vide", Map.of()));
        assertFalse(messages.brut("erreur.prix-negatif", Map.of()).isEmpty());
    }

    @Test
    void lePrefixeVientDuFichierLivre(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "{}\n");
        String texte = PlainTextComponentSerializer.plainText().serialize(messages.chat("erreur.prix-negatif", Map.of()));
        assertTrue(texte.startsWith("« SH » "), texte);
        assertEquals("", PlainTextComponentSerializer.plainText().serialize(messages.chat("erreur.inconnue", Map.of())));
    }

    /** Chaque ligne que le démarrage écrit à la console est livrée, variables remplacées. */
    @Test
    void lesLignesDeConsoleDuDemarrageSontLivrees(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "{}\n");
        Map<String, String> valeurs = Map.of("machines", "3", "caisses", "2", "gains", "1", "detail", "refus", "tables", "casino_",
                "base", "mc_casino_Opale", "verrou", "casino_mc_casino_Opale", "connexion", "42", "id", "7");
        for (String cle : List.of("console.pret", "console.pret-sans-base", "console.base-impossible", "console.base-occupee",
                "console.lecture-impossible", "console.economie", "console.economie-absente", "console.machine-illisible",
                "console.verrou-perdu", "console.verrou-repris")) {
            String texte = messages.brut(cle, valeurs);
            assertFalse(texte.isEmpty(), cle);
            assertFalse(texte.contains("{"), cle + " : " + texte);
        }
        String occupee = messages.brut("console.base-occupee", valeurs);
        assertTrue(occupee.contains("casino_mc_casino_Opale") && occupee.contains("42") && occupee.contains("mc_casino_Opale"), occupee);
    }

    /** Les deux lignes qu'une île supprimée écrit à la console sont livrées, variables remplacées. */
    @Test
    void lesLignesDeConsoleDUneIleSupprimeeSontLivrees(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "{}\n");
        Map<String, String> valeurs = Map.of("ile", "11111111-1111-1111-1111-111111111111", "machines", "2", "montant", "1 000",
                "chef", "22222222-2222-2222-2222-222222222222");
        for (String cle : List.of("console.ile-supprimee", "console.ile-supprimee-sans-base")) {
            String texte = messages.brut(cle, valeurs);
            assertFalse(texte.isEmpty(), cle);
            assertFalse(texte.contains("{"), cle + " : " + texte);
            assertTrue(texte.contains("11111111-1111-1111-1111-111111111111"), texte);
        }
        String rendue = messages.brut("console.ile-supprimee", valeurs);
        assertTrue(rendue.contains("2 machine") && rendue.contains("1 000") && rendue.contains("22222222-2222"), rendue);
    }

    @Test
    void chaqueRefusASonTexteLivre(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "{}\n");
        for (Refus r : Refus.values()) {
            if (r.muet()) {
                continue;
            }
            assertFalse(messages.brut(r.cle(), Map.of("mise", "5 000")).isEmpty(), r.cle());
        }
        assertTrue(messages.brut(Refus.A_CONFIRMER.cle(), Map.of("mise", "5 000")).contains("5 000"));
        assertTrue(messages.brut(Refus.SOLDE.cle(), Map.of("mise", "5 000")).contains("5 000"));
    }

    /** Le refus d'un clic maintenu ne se montre pas : il n'a pas de texte, il est ignoré. */
    @Test
    void seulLeClicMaintenuEstMuet() {
        for (Refus r : Refus.values()) {
            assertEquals(r == Refus.MAINTENU, r.muet(), r.name());
        }
        assertEquals("refus.tour-en-cours", Refus.TOUR_EN_COURS.cle());
        assertEquals("refus.a-confirmer", Refus.A_CONFIRMER.cle());
    }

    @Test
    void remplaceLesVariablesConnuesEtLaisseLesAutres() {
        assertEquals("Mise 1 500", Messages.remplacer("Mise {mise}", Map.of("mise", "1 500")));
        assertEquals("Texte {inconnu} reste", Messages.remplacer("Texte {inconnu} reste", Map.of("mise", "1")));
    }
}
