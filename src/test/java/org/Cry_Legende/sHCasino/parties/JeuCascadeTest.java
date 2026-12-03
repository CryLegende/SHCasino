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
        int fin = JeuCascade.duree(neon, JeuCascade.trajet(neon, normale, centre, s));
        assertEquals(JeuCascade.trajet(neon, normale, centre, s).fin(), fin);
        assertTrue(fin > neon.dureeAnimationTicks(), "la bille tombe bien plus longtemps que le clic du modèle");
        Modele court = new Modele(neon.id(), neon.jeu(), neon.animation(), 500, neon.etiquetteHauteur(), List.of(), null, null, null,
                null, neon.animationsFete(), neon.animationsTension(), neon.cascade());
        assertEquals(500, JeuCascade.duree(court, JeuCascade.trajet(court, normale, centre, s)), "l'animation du modèle dure plus");
        // la tension rallonge la partie : un chemin qui reste au bord dure plus qu'un chemin qui oscille
        ProfilCascade risquee = TrajetCascadeTest.profil("risquee");
        ResultatCascade bord = TrajetCascadeTest.partie(risquee, new boolean[8]);
        ResultatCascade oscille = TrajetCascadeTest.partie(risquee, true, false, true, false, true, false, true, false);
        assertTrue(JeuCascade.duree(neon, JeuCascade.trajet(neon, risquee, bord, s))
                > JeuCascade.duree(neon, JeuCascade.trajet(neon, risquee, oscille, s)) + 20);
    }

    /** L'aperçu du staff : une bille qui tombe dans un bac dont le gain atteint ce palier de fête, par un chemin au hasard. */
    @Test void unApercuDePalierChoisitUnBacDeCePalierEtUnCheminQuiYMene() throws Exception {
        Settings s = TrajetCascadeTest.reglages();
        ProfilCascade risquee = TrajetCascadeTest.profil("risquee");
        java.util.Random hasard = new java.util.Random(7);
        for (int i = 0; i < 200; i++) {
            ResultatCascade gros = JeuCascade.tiragePourPalier(risquee, s.fete(), "gros", hasard::nextInt).orElseThrow();
            assertTrue(gros.bac() == 0 || gros.bac() == 8, "×27 est dans le palier gros (de ×20 à ×50)");
            assertEquals(2700, gros.multiplicateurCentiemes());
            // le chemin mène bien à ce bac : huit rebonds, autant à droite que son rang
            int droites = 0;
            for (boolean d : gros.droites()) {
                droites += d ? 1 : 0;
            }
            assertEquals(gros.bac(), droites);
        }
        // le palier petit (de ×1 à ×5 exclu) : le bac le plus probable qui rend au moins la mise, ×1,1 (chance 10,94 %) avant ×4,3
        ResultatCascade petit = JeuCascade.tiragePourPalier(risquee, s.fete(), "petit", hasard::nextInt).orElseThrow();
        assertEquals(110, petit.multiplicateurCentiemes());
        // un bac qui rend moins que la mise n'est jamais un palier ; aucun bac de la risquée dans beau (×5 à ×20)
        assertTrue(JeuCascade.tiragePourPalier(risquee, s.fete(), "beau", hasard::nextInt).isEmpty());
        assertTrue(JeuCascade.tiragePourPalier(risquee, s.fete(), "jackpot", hasard::nextInt).isEmpty());
        assertTrue(JeuCascade.tiragePourPalier(risquee, s.fete(), "inconnu", hasard::nextInt).isEmpty());
        // la normale (×11 au bord) a un beau gain
        assertEquals(1100, JeuCascade.tiragePourPalier(TrajetCascadeTest.profil("normale"), s.fete(), "beau", hasard::nextInt)
                .orElseThrow().multiplicateurCentiemes());
    }

    /** Le son de la bille d'une rafale monte avec le multiplicateur de son bac : du plus bas du profil au plus haut. */
    @Test void leSonDUneBilleDeRafaleMonteAvecLeMultiplicateurDeSonBac() throws Exception {
        for (String id : List.of("douce", "normale", "risquee")) {
            ProfilCascade profil = TrajetCascadeTest.profil(id);
            float dernier = -1;
            java.util.TreeMap<Integer, Float> parMultiplicateur = new java.util.TreeMap<>();
            for (int bac = 0; bac < 9; bac++) {
                float h = JeuCascade.hauteurDuBac(profil, bac, 0.7f, 1.9f);
                assertTrue(h >= 0.7f && h <= 1.9f, id + " bac " + bac + " : " + h);
                // deux bacs qui paient pareil sonnent pareil
                Float deja = parMultiplicateur.put(profil.multiplicateurCentiemes(bac), h);
                assertTrue(deja == null || deja == h, id + " bac " + bac);
            }
            for (float h : parMultiplicateur.values()) {
                assertTrue(h > dernier, id + " : plus le bac paie, plus le son est aigu " + parMultiplicateur);
                dernier = h;
            }
            assertEquals(0.7f, parMultiplicateur.firstEntry().getValue(), "le bac qui paie le moins");
            assertEquals(1.9f, parMultiplicateur.lastEntry().getValue(), "le bac qui paie le plus");
        }
        ProfilCascade normale = TrajetCascadeTest.profil("normale");
        assertEquals(1.9f, JeuCascade.hauteurDuBac(normale, 0, 0.7f, 1.9f), "×11 au bord");
        assertEquals(0.7f, JeuCascade.hauteurDuBac(normale, 4, 0.7f, 1.9f), "×0,4 au centre");
        assertEquals(1.2f, JeuCascade.hauteurDuBac(normale, 2, 1.2f, 1.2f), "un son qui ne monte pas");
    }

    /** La bille d'une rafale se compte dans la barre d'action et le résultat, avec les textes de messages.yml. */
    @Test void laRafaleALaBarreDActionEtSonResultatEtSaLigneDeChat() throws Exception {
        Messages m = messages();
        Map<String, String> v = Map.of("billes", "7", "mise", "35 000", "gain", "31 200", "gardes", "5 000");
        assertEquals("7 billes • misé 35 000 • gagné 31 200", plat(m.texte("rafale.barre", v)));
        for (String issue : List.of("perdu", "rendu", "gagne")) {
            String cle = "resultat-rafale." + issue;
            assertEquals("", plat(m.texte(cle + ".titre", v)), "un seul résultat : une ligne, sans titre");
            String ligne = plat(m.texte(cle + ".sous-titre", v));
            assertTrue(ligne.contains("7 billes") && ligne.contains("misé 35 000"), ligne);
            assertFalse(ligne.contains("{") || ligne.contains("}"), ligne);
        }
        assertTrue(plat(m.texte("resultat-rafale.gagne.sous-titre", v)).contains("+31 200 Monnaie (/money)"));
        assertTrue(plat(m.texte("resultat-rafale.rendu.sous-titre", v)).contains("+31 200 Monnaie rendus"));
        assertTrue(plat(m.texte("resultat-rafale.perdu.sous-titre", v)).contains("perdu"));
        assertTrue(plat(m.chat("succes.cascade-rafale-gagnee", v)).contains("+31 200 Monnaie (/money)"), "comme les autres lignes de gain");
        assertTrue(plat(m.chat("succes.cascade-rafale-rendue", v)).contains("+31 200 Monnaie rendus (/money)"));
        assertTrue(plat(m.chat("alerte.cascade-rafale-garde", v)).contains("dont 5 000 gardés pour vous"));
        assertEquals("", plat(m.chat("info.cascade-rafale-perdue", v)), "livrée muette : la perte se lit sous le viseur");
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
