package org.Cry_Legende.sHCasino.parties;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.jeux.cascade.ChargeurCascade;
import org.Cry_Legende.sHCasino.jeux.cascade.ProfilCascade;
import org.Cry_Legende.sHCasino.jeux.cascade.ResultatCascade;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.rendu.TrajetCascadeTest;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ce que la Cascade décide sans serveur : son profil, sa durée, et les textes que le joueur lit. */
class JeuCascadeTest {

    static Messages messages() throws Exception {
        java.io.File fichier = java.io.File.createTempFile("messages", ".yml");
        fichier.deleteOnExit();
        try (InputStream copie = JeuCascadeTest.class.getResourceAsStream("/messages.yml")) {
            return Messages.charger(fichier, copie);
        }
    }

    static String plat(net.kyori.adventure.text.Component c) {
        return PlainTextComponentSerializer.plainText().serialize(c);
    }

    @Test void leProfilDeLaMachineOuCeluiParDefautQuandLEquipeLAEnleve() throws Exception {
        Map<String, ProfilCascade> profils = ChargeurCascade.charger(TrajetCascadeTest.livre(ChargeurCascade.FICHIER),
                new BigDecimal("85"), new BigDecimal("97.5"));
        assertEquals("risquee", JeuCascade.profil(profils, "risquee", "normale").id());
        assertEquals("normale", JeuCascade.profil(profils, "fantome", "normale").id(), "un profil retiré du fichier : celui par défaut");
        assertNull(JeuCascade.profil(profils, "fantome", "autre"), "ni l'un ni l'autre : pas de partie");
        assertSame(profils.get("douce"), JeuCascade.profil(profils, "douce", "normale"));
    }

    /** La partie finit quand la bille est posée et son bac pulsé, ou avec l'animation du modèle si elle dure plus. */
    @Test void laDureeEstCelleDuTrajetOuDeLAnimationDuModele() throws Exception {
        Settings s = TrajetCascadeTest.reglages();
        ProfilCascade normale = TrajetCascadeTest.profil("normale");
        Modele neon = TrajetCascadeTest.modeles().get("casino_cascade_a");
        ResultatCascade centre = TrajetCascadeTest.partie(normale, true, false, true, false, true, false, true, false);
        int fin = JeuCascade.dureeEssai(neon, normale, centre, s);
        assertEquals(JeuCascade.trajet(neon, normale, centre, s).fin(), fin);
        assertTrue(fin > neon.dureeAnimationTicks(), "la bille tombe bien plus longtemps que le clic du modèle");
        Modele court = new Modele(neon.id(), neon.jeu(), neon.animation(), 500, neon.etiquetteHauteur(), List.of(), null, null, null,
                null, neon.animationsFete(), neon.animationsTension(), neon.cascade());
        assertEquals(500, JeuCascade.duree(court, JeuCascade.trajet(court, normale, centre, s)), "l'animation du modèle dure plus");
        // la tension rallonge la partie : un chemin qui reste au bord dure plus qu'un chemin qui oscille
        ProfilCascade risquee = TrajetCascadeTest.profil("risquee");
        ResultatCascade bord = TrajetCascadeTest.partie(risquee, new boolean[8]);
        ResultatCascade oscille = TrajetCascadeTest.partie(risquee, true, false, true, false, true, false, true, false);
        assertTrue(JeuCascade.dureeEssai(neon, risquee, bord, s) > JeuCascade.dureeEssai(neon, risquee, oscille, s) + 20);
    }

    @Test void lesMultiplicateursSEcriventALaFrancaise() {
        assertEquals("27", JeuCascade.multiplicateur(2700));
        assertEquals("4,3", JeuCascade.multiplicateur(430));
        assertEquals("0,4", JeuCascade.multiplicateur(40));
        assertEquals("1", JeuCascade.multiplicateur(100));
    }

    // ---- les textes ----

    private static final Map<String, String> VARIABLES = Map.of("bac", "5", "gain", "2 000", "mise", "5 000", "multiplicateur", "0,4");

    /** Chaque issue d'une Cascade a son titre et sa ligne, variables remplacées, sans accolade restante. */
    @Test void chaqueIssueATonTexteSousLeViseur() throws Exception {
        Messages m = messages();
        for (String issue : List.of("perdu", "rendu", "gagne", "record", "petit", "beau", "gros", "jackpot")) {
            String cle = JeuCascade.RESULTATS + "." + issue;
            String ligne = plat(m.texte(cle + ".sous-titre", VARIABLES));
            assertFalse(ligne.isEmpty(), cle);
            assertFalse(ligne.contains("{") || ligne.contains("}"), cle + " : " + ligne);
            assertTrue(ligne.contains("Bac 5") && ligne.contains("×0,4"), cle + " : " + ligne);
        }
    }

    /** Un bac sous la mise dit combien revient, sur combien : la perte se lit. */
    @Test void laLigneDeLaPartieQuiRendUnePartDitCombienRevient() throws Exception {
        String ligne = plat(messages().texte("resultat-cascade.rendu.sous-titre", VARIABLES));
        assertTrue(ligne.contains("2 000") && ligne.contains("rendus sur 5 000"), ligne);
        assertEquals("", plat(messages().texte("resultat-cascade.rendu.titre", VARIABLES)), "seulement la ligne, pas de « Gagné »");
        assertTrue(plat(messages().texte("resultat-cascade.gagne.titre", VARIABLES)).contains("Gagné"));
        assertTrue(plat(messages().texte("resultat-cascade.gros.titre", VARIABLES)).contains("Gros gain"));
    }

    @Test void leChatDitLeGainVerseOuLaPartRenduEtGardeSiLeVersementEchoue() throws Exception {
        Messages m = messages();
        assertTrue(plat(m.chat("succes.cascade-gagnee", VARIABLES)).contains("+2 000 Monnaie"));
        assertTrue(plat(m.chat("succes.cascade-rendue", VARIABLES)).contains("rendus sur 5 000"));
        assertTrue(plat(m.chat("alerte.cascade-gain-garde", VARIABLES)).contains("prochaine connexion"));
        assertEquals("", plat(m.chat("info.cascade-perdue", VARIABLES)), "livrée muette : la perte se lit sous le viseur");
    }

    @Test void lesNomsDesDeuxModelesEtLeMultiplicateurSousUnBacSontLivres() throws Exception {
        Messages m = messages();
        assertEquals("Cascade Néon", m.brut("noms.modeles.casino_cascade_a", Map.of()));
        assertEquals("Cascade Foraine", m.brut("noms.modeles.casino_cascade_b", Map.of()));
        assertEquals("Cascade", m.brut("noms.cascade", Map.of()));
        assertEquals("×27", plat(m.texte("etiquette.cascade-bac", Map.of("multiplicateur", "27"))));
        assertFalse(m.brut("console.bille-cascade-inconnue", Map.of("objet", "x")).isEmpty());
    }
}
