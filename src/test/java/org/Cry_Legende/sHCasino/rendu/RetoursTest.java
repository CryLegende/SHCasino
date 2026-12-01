package org.Cry_Legende.sHCasino.rendu;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.title.Title;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.parties.Refus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RetoursTest {

    private static Messages messages(File dossier) throws Exception {
        File fichier = new File(dossier, "messages.yml");
        Files.writeString(fichier.toPath(), "{}\n", StandardCharsets.UTF_8);
        try (InputStream copie = RetoursTest.class.getResourceAsStream("/messages.yml")) {
            return Messages.charger(fichier, copie);
        }
    }

    private static String texte(Title titre) {
        return PlainTextComponentSerializer.plainText().serialize(titre.subtitle());
    }

    private record Fixture(Retours retours, FauxJoueur joueur) {
    }

    private static Fixture fixture(File dossier) throws Exception {
        Messages messages = messages(dossier);
        Settings settings = SonsTest.settings();
        FauxJoueur joueur = new FauxJoueur();
        Sons sons = new Sons(() -> settings, (nom, cle) -> { }, joueur::lecture);
        return new Fixture(new Retours(() -> messages, sons), joueur);
    }

    @Test void unSousTitreMontreLeTexteSousLeViseurSansTitreNiSon(@TempDir File dossier) throws Exception {
        Fixture f = fixture(dossier);
        f.retours().sousTitre(f.joueur().joueur, "refus.a-confirmer", Map.of("mise", "5 000"));
        assertEquals(1, f.joueur().titres.size());
        Title titre = f.joueur().titres.get(0);
        assertEquals("", PlainTextComponentSerializer.plainText().serialize(titre.title()));
        assertEquals("Clique encore pour miser 5 000", texte(titre));
        assertTrue(f.joueur().sons.isEmpty());
    }

    @Test void unRefusMontreSaRaisonEtJoueLeSonRefus(@TempDir File dossier) throws Exception {
        Fixture f = fixture(dossier);
        f.retours().refus(f.joueur().joueur, Refus.SOLDE, Map.of("mise", "5 000"));
        assertEquals("Il te faut 5 000 Monnaie pour jouer", texte(f.joueur().titres.get(0)));
        assertEquals(List.of("ENTITY_VILLAGER_NO"), f.joueur().sons.stream().map(FauxJoueur.Entendu::son).toList());
    }

    /** Le premier clic à confirmer n'est pas un échec : le son est celui d'un clic. */
    @Test void leClicAConfirmerJoueLeSonClic(@TempDir File dossier) throws Exception {
        Fixture f = fixture(dossier);
        f.retours().refus(f.joueur().joueur, Refus.A_CONFIRMER, Map.of("mise", "1 000"));
        assertEquals(1, f.joueur().titres.size());
        assertEquals(List.of("ui.button.click"), f.joueur().sons.stream().map(FauxJoueur.Entendu::son).toList());
    }

    /** Un clic maintenu est ignoré sans un mot ni un son, quel que soit l'état du joueur. */
    @Test void leClicMaintenuNeMontreRienEtNeJoueRien(@TempDir File dossier) throws Exception {
        Fixture f = fixture(dossier);
        f.retours().refus(f.joueur().joueur, Refus.MAINTENU, Map.of());
        assertTrue(f.joueur().titres.isEmpty());
        assertTrue(f.joueur().sons.isEmpty());
    }

    @Test void chaqueRefusQuiSeMontreADonneUnTexteEtUnSon(@TempDir File dossier) throws Exception {
        for (Refus refus : Refus.values()) {
            if (refus.muet()) {
                continue;
            }
            Fixture f = fixture(dossier);
            f.retours().refus(f.joueur().joueur, refus, Map.of("mise", "5 000"));
            assertEquals(1, f.joueur().titres.size(), refus.name());
            assertTrue(!texte(f.joueur().titres.get(0)).isEmpty(), refus.name());
            assertEquals(1, f.joueur().sons.size(), refus.name());
        }
    }
}
