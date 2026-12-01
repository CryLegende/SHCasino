package org.Cry_Legende.sHCasino.suivi;

import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.donnees.Lectures;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.junit.jupiter.api.BeforeEach;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SuiviTest {
    static final UUID ILE = new UUID(1, 1), NINA = new UUID(2, 1), CHEF = new UUID(3, 1);
    final List<String> parties = new ArrayList<>();
    final List<String> caisse = new ArrayList<>();
    Messages messages;
    Suivi suivi;

    @BeforeEach
    void preparer(@TempDir File dossier) throws Exception {
        File fichier = new File(dossier, "messages.yml");
        Files.writeString(fichier.toPath(), "{}\n", StandardCharsets.UTF_8);
        try (InputStream copie = SuiviTest.class.getResourceAsStream("/messages.yml")) {
            messages = Messages.charger(fichier, copie);
        }
        Journal journal = new Journal((f, l) -> (f.equals(Journal.PARTIES) ? parties : caisse).add(l), l -> { });
        suivi = new Suivi(journal, () -> messages, id -> id.equals(NINA) ? "Nina" : null);
    }

    @Test
    void uneLigneParPartieAvecJoueurIleMachineMiseResultatEtGain() {
        suivi.accept(new Operation.PartieJouee(10, 7, ILE, NINA, "machine-a-sous", 500_000, 10_000, 2_500_000, "trois diamants", 5));
        assertEquals(1, parties.size());
        String ligne = parties.get(0);
        for (String attendu : List.of("Nina", ILE.toString(), "machine 7", "machine-a-sous", "5 000", "trois diamants", "25 000")) {
            assertTrue(ligne.contains(attendu), attendu + " dans " + ligne);
        }
        assertFalse(ligne.contains("{"), ligne);
        assertTrue(caisse.isEmpty());
    }

    @Test
    void unJoueurSansNomEstDitParSonIdentifiant() {
        suivi.accept(new Operation.PartieJouee(10, 7, ILE, CHEF, "roulette", 100, 0, 0, "17 noir", 5));
        assertTrue(parties.get(0).contains(CHEF.toString()), parties.get(0));
    }

    @Test
    void lesMouvementsDeCaisseVontDansLeFichierCaisseSauceuxDejaDitsParAilleurs() {
        suivi.accept(new Operation.MouvementCaisse(1, ILE, NINA, 400_000, 400_000, "depot", 5));
        suivi.accept(new Operation.MouvementCaisse(2, ILE, NINA, -100_000, 300_000, "retrait", 6));
        suivi.accept(new Operation.MouvementCaisse(3, ILE, NINA, 100, 300_100, "admin-ajout", 7));
        suivi.accept(new Operation.MouvementCaisse(4, ILE, CHEF, -300_100, 0, "ile-supprimee", 8));
        suivi.accept(new Operation.SoldeCaisse(ILE, 5, 5));
        assertEquals(2, caisse.size());
        assertTrue(caisse.get(0).contains("depot") && caisse.get(0).contains("+4 000") && caisse.get(0).contains("Nina"), caisse.get(0));
        assertTrue(caisse.get(1).contains("retrait") && caisse.get(1).contains("-1 000"), caisse.get(1));
        assertTrue(parties.isEmpty());
    }

    @Test
    void unVersementVaDansLeFichierDeSaRaison() {
        suivi.versement(new GainsDus.GainDu(5, NINA, 700_000, "partie", 9L, 1));
        suivi.versement(new GainsDus.GainDu(6, NINA, 300_000, "retrait", null, 1));
        assertEquals(1, parties.size());
        assertEquals(1, caisse.size());
        assertTrue(parties.get(0).contains("Nina") && parties.get(0).contains("7 000") && parties.get(0).contains("partie"));
        assertTrue(caisse.get(0).contains("retrait"));
    }

    @Test
    void leResumeDeConnexionDitGagneOuPerduEtSeTait() {
        assertNull(Resume.de(new Lectures.Statistiques(0, 0, 0, 0, 0, null), messages));
        Resume gagne = Resume.de(new Lectures.Statistiques(42, 1_000_000, 20_000, 860_000, 5, null), messages);
        assertEquals("info.resume-connexion", gagne.cle());
        assertEquals("42", gagne.variables().get("parties"));
        assertEquals("1 200", gagne.variables().get("montant"));
        Resume perdu = Resume.de(new Lectures.Statistiques(3, 100_000, 2_000, 400_000, 2, null), messages);
        assertEquals("info.resume-connexion-perte", perdu.cle());
        assertEquals("3 020", perdu.variables().get("montant"));
        assertEquals("info.resume-connexion-un", Resume.de(new Lectures.Statistiques(1, 100, 0, 0, 1, null), messages).cle());
        assertEquals("info.resume-connexion-perte-un", Resume.de(new Lectures.Statistiques(1, 100, 0, 500, 1, null), messages).cle());
        for (String cle : List.of("info.resume-connexion", "info.resume-connexion-un", "info.resume-connexion-perte",
                "info.resume-connexion-perte-un")) {
            String texte = messages.brut(cle, java.util.Map.of("parties", "42", "montant", "120 000"));
            assertTrue(texte.contains("120 000") && !texte.contains("{") && !texte.contains(" : "), texte);
        }
    }
}
