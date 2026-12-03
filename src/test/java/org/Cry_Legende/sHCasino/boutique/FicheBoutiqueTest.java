package org.Cry_Legende.sHCasino.boutique;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.boutique.Boutique.Refus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ce que la boutique écrit : le prix en vert ou en rouge, sans ce que le joueur a ni ce qui lui manque, le temps avant le
 * prochain achat, le texte de chaque refus. */
class FicheBoutiqueTest {

    static final long MINUTE = 60_000L, HEURE = 60 * MINUTE, JOUR = 24 * HEURE;
    static final PrixBoutique PRIX = new PrixBoutique(1_000_000_000L, 500, 3);

    Messages m;

    @BeforeEach void messages(@TempDir File dossier) throws Exception {
        File fichier = new File(dossier, "messages.yml");
        Files.writeString(fichier.toPath(), "{}\n", StandardCharsets.UTF_8);
        try (InputStream copie = FicheBoutiqueTest.class.getResourceAsStream("/messages.yml")) {
            m = Messages.charger(fichier, copie);
        }
    }

    static String plat(Component c) {
        return PlainTextComponentSerializer.plainText().serialize(c);
    }

    static String codes(Component c) {
        return LegacyComponentSerializer.legacyAmpersand().serialize(c);
    }

    // ---- le prix ----

    @Test void unPaiementQuiSuffitSeLitEnVertSansCeQueLeJoueurA() {
        List<Component> lignes = FicheBoutique.prix(m, PRIX, new PrixBoutique.Possession(1_200_000_000L, OptionalLong.of(800), 5));
        assertEquals(3, lignes.size());
        assertEquals("• 10 000 000 SHCoins", plat(lignes.get(0)));
        assertEquals("• 500 JobsPoints ☀", plat(lignes.get(1)));
        assertEquals("• 3 éclats d'écho", plat(lignes.get(2)));
        for (Component ligne : lignes) {
            assertTrue(codes(ligne).contains("&a"), codes(ligne));
            assertFalse(codes(ligne).contains("&c"), codes(ligne));
        }
    }

    @Test void unPaiementQuiManqueSeLitEnRougeSansCeQuiManque() {
        List<Component> lignes = FicheBoutique.prix(m, PRIX, new PrixBoutique.Possession(1_200_000_000L, OptionalLong.of(120), 1));
        assertTrue(codes(lignes.get(0)).contains("&a"));
        assertEquals("• 500 JobsPoints ☀", plat(lignes.get(1)));
        assertEquals("• 3 éclats d'écho", plat(lignes.get(2)));
        assertTrue(codes(lignes.get(1)).contains("&c"), codes(lignes.get(1)));
        assertTrue(codes(lignes.get(2)).contains("&c"), codes(lignes.get(2)));
    }

    @Test void lesUnitesSAccordentAuPrix() {
        PrixBoutique un = new PrixBoutique(0, 1, 1);
        List<Component> lignes = FicheBoutique.prix(m, un, new PrixBoutique.Possession(0, OptionalLong.of(0), 0));
        assertEquals("• 1 JobsPoint ☀", plat(lignes.get(0)));
        assertEquals("• 1 éclat d'écho", plat(lignes.get(1)));
    }

    @Test void desPointsIllisiblesSeDisentEnRouge() {
        List<Component> lignes = FicheBoutique.prix(m, new PrixBoutique(0, 500, 0), new PrixBoutique.Possession(0, OptionalLong.empty(), 0));
        assertEquals(1, lignes.size());
        assertEquals("• 500 JobsPoints ☀", plat(lignes.get(0)));
        assertTrue(codes(lignes.get(0)).contains("&c"));
    }

    @Test void unPrixSansPaiementNAPasDeLignesNiDeTitreDePrix() {
        assertTrue(FicheBoutique.prix(m, new PrixBoutique(0, 0, 0), new PrixBoutique.Possession(0, OptionalLong.empty(), 0)).isEmpty());
        List<String> article = FicheBoutique.article(m, "casino_pile_ou_face", new PrixBoutique(0, 0, 0),
                new PrixBoutique.Possession(0, OptionalLong.empty(), 0)).stream().map(FicheBoutiqueTest::plat).toList();
        assertFalse(article.contains("Coûte"), article.toString());
    }

    @Test void unArticleDitCeQueCEstLePrixPuisDeCliquer() {
        List<String> lignes = FicheBoutique.article(m, "casino_pile_ou_face", PRIX,
                new PrixBoutique.Possession(1_200_000_000L, OptionalLong.of(800), 5)).stream().map(FicheBoutiqueTest::plat).toList();
        assertEquals("", lignes.get(0));
        assertEquals("« Table de duel, deux joueurs", lignes.get(1));
        assertEquals("misent sur Pile ou sur Face. »", lignes.get(2));
        assertEquals(List.of("", "Coûte", "• 10 000 000 SHCoins", "• 500 JobsPoints ☀", "• 3 éclats d'écho", ""),
                lignes.subList(3, 9));
        assertEquals("(( Cliquez pour l'acheter ))", lignes.get(lignes.size() - 1));
        assertFalse(lignes.stream().anyMatch(l -> l.contains("vous en avez") || l.contains("manque")), lignes.toString());
    }

    @Test void chaqueModeleDuCasinoALeNomEtLaDescriptionDansLeFichierLivre() {
        for (String modele : List.of("casino_machine_classique", "casino_machine_compacte", "casino_table_roulette", "casino_roulette_seule",
                "casino_pile_ou_face", "casino_cascade_a", "casino_cascade_b")) {
            assertNotEquals(modele, FicheBoutique.nom(m, modele));
            assertFalse(m.lignes("menus.boutique.articles." + modele, Map.of()).isEmpty(), modele);
        }
        assertEquals("casino_inconnu", FicheBoutique.nom(m, "casino_inconnu"));
    }

    private static void assertNotEquals(String interdit, String lu) {
        assertFalse(interdit.equals(lu), lu);
    }

    // ---- le temps avant le prochain achat ----

    @Test void leTempsSEcritEnJoursEtHeuresEnHeuresEtMinutesOuEnMinutes() {
        assertEquals("3 j 4 h", FicheBoutique.delai(m, 3 * JOUR + 3 * HEURE + 20 * MINUTE));
        assertEquals("7 j", FicheBoutique.delai(m, 7 * JOUR));
        assertEquals("1 j", FicheBoutique.delai(m, JOUR));
        assertEquals("23 h 59 min", FicheBoutique.delai(m, JOUR - MINUTE));
        assertEquals("2 h 15 min", FicheBoutique.delai(m, 2 * HEURE + 15 * MINUTE));
        assertEquals("5 h", FicheBoutique.delai(m, 5 * HEURE));
        assertEquals("12 min", FicheBoutique.delai(m, 12 * MINUTE));
        assertEquals("moins d'une minute", FicheBoutique.delai(m, 59_999));
        assertEquals("maintenant", FicheBoutique.delai(m, 0));
        assertEquals("maintenant", FicheBoutique.delai(m, -5));
    }

    @Test void leTempsSArrondiVersLeHautPourNeJamaisPromettreTropTot() {
        assertEquals("3 j 4 h", FicheBoutique.delai(m, 3 * JOUR + 3 * HEURE + 1));
        assertEquals("1 j 1 h", FicheBoutique.delai(m, JOUR + 1));
        assertEquals("1 h 2 min", FicheBoutique.delai(m, HEURE + MINUTE + 1));
        assertEquals("1 min", FicheBoutique.delai(m, MINUTE));
        assertEquals("2 min", FicheBoutique.delai(m, MINUTE + 1));
    }

    // ---- les refus ----

    @Test void chaqueRefusALeTexteQueSaCleDit() {
        for (Refus refus : Refus.values()) {
            String texte = m.brut(refus.cle(), Map.of("manque", "2", "delai", "3 j", "periode", "7 j"));
            assertFalse(texte.isEmpty(), refus.name());
            assertFalse(texte.contains("{"), refus + " : " + texte);
            assertTrue(refus.cle().startsWith("erreur.boutique-"), refus.cle());
        }
    }

    @Test void unRefusDeLimiteDitQuandLaLimiteSOuvre() {
        Boutique.Issue limite = new Boutique.Issue(Refus.LIMITE_JOUEUR, 1_000 + 3 * JOUR + 3 * HEURE, 0);
        Component texte = FicheBoutique.refus(m, limite, 1_000, 7 * JOUR);
        assertEquals("Vous avez déjà acheté une décoration, la prochaine se débloque dans 3 j 3 h.", plat(texte));
        Boutique.Issue ile = new Boutique.Issue(Refus.LIMITE_ILE, 1_000 + JOUR, 0);
        assertEquals("Votre île a déjà acheté une décoration, la prochaine se débloque dans 1 j.", plat(FicheBoutique.refus(m, ile, 1_000, 7 * JOUR)));
    }

    @Test void unRefusDePaiementDitCeQuiManqueAuSingulierOuAuPluriel() {
        assertEquals("Il vous manque 2 éclats d'écho.", plat(FicheBoutique.refus(m, new Boutique.Issue(Refus.ECLATS, 0, 2), 0, 1)));
        assertEquals("Il vous manque 1 éclat d'écho.", plat(FicheBoutique.refus(m, new Boutique.Issue(Refus.ECLATS, 0, 1), 0, 1)));
        assertEquals("Il vous manque 380 JobsPoints ☀.", plat(FicheBoutique.refus(m, new Boutique.Issue(Refus.POINTS, 0, 380), 0, 1)));
        assertEquals("Il vous manque 1 JobsPoint ☀.", plat(FicheBoutique.refus(m, new Boutique.Issue(Refus.POINTS, 0, 1), 0, 1)));
        assertEquals("Il vous manque 2 500 SHCoins.", plat(FicheBoutique.refus(m, new Boutique.Issue(Refus.ARGENT, 0, 250_000), 0, 1)));
    }

    @Test void unAchatPermisNAPasDeTexteDeRefus() {
        assertNull(FicheBoutique.refus(m, Boutique.Issue.OK, 0, 1));
    }
}
