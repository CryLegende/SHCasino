package org.Cry_Legende.sHCasino.suivi;

import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Chaque achat de la boutique tombe dans le fichier « achats » du journal, avec ce qu'il a coûté. */
class SuiviAchatsTest {

    static final UUID ILE = new UUID(1, 1), NINA = new UUID(2, 1);

    @Test
    void unAchatEstUneLigneDuFichierAchatsAvecSesTroisPrix(@TempDir File dossier) throws Exception {
        File fichier = new File(dossier, "messages.yml");
        Files.writeString(fichier.toPath(), "{}\n", StandardCharsets.UTF_8);
        Messages messages;
        try (InputStream copie = SuiviAchatsTest.class.getResourceAsStream("/messages.yml")) {
            messages = Messages.charger(fichier, copie);
        }
        List<String> fichiers = new ArrayList<>();
        List<String> lignes = new ArrayList<>();
        Suivi suivi = new Suivi(new Journal((f, l) -> {
            fichiers.add(f);
            lignes.add(l);
            return true;
        }, l -> { }), () -> messages, id -> "Nina");
        suivi.accept(new Operation.AchatBoutique(42, NINA, ILE, "casino_cascade_a", 1_000_000_000L, 500, 3, 5));
        assertEquals(List.of("achats"), fichiers);
        String ligne = lignes.get(0);
        for (String attendu : List.of("Nina", ILE.toString(), "casino_cascade_a", "10 000 000", "500 points de métier", "3 éclats d'écho", "42")) {
            assertTrue(ligne.contains(attendu), attendu + " dans " + ligne);
        }
        assertFalse(ligne.contains("{"), ligne);
        // ni la lecture de l'explication ni les autres écritures n'entrent dans ce fichier
        suivi.accept(new Operation.AccueilVu(NINA, 1));
        assertEquals(1, lignes.size());
    }
}
