package org.Cry_Legende.sHCasino.rendu;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.duel.Duel;
import org.Cry_Legende.sHCasino.jeux.roulette.ChargeurRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.Roue;
import org.Cry_Legende.sHCasino.jeux.sous.ProfilSous;
import org.Cry_Legende.sHCasino.jeux.sous.Symbole;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.roulette.Tour;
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
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EtiquetteTest {

    private static final String INSECABLE = " ";
    private static final UUID ILE = new UUID(1, 1);
    private static final UUID LAPRAI = new UUID(7, 7);

    private static Messages messages(File dossier) throws Exception {
        File fichier = new File(dossier, "messages.yml");
        Files.writeString(fichier.toPath(), "{}\n", StandardCharsets.UTF_8);
        try (InputStream copie = EtiquetteTest.class.getResourceAsStream("/messages.yml")) {
            return Messages.charger(fichier, copie);
        }
    }

    private static List<String> lignes(Messages messages, Etiquette.Etat etat) {
        return List.of(PlainTextComponentSerializer.plainText().serialize(Etiquette.texte(messages, etat)).split("\n", -1));
    }

    private static Etiquette.Etat etat(String nom, boolean couverte) {
        return new Etiquette.Etat(true, nom, 500_000, 500, couverte);
    }

    /** Le profil classique livré : charbon 2 et diamant 1, trois pareils ×1,5 et ×5, deux premiers ×1 et ×2. */
    private static ProfilSous classique() throws Exception {
        return ProfilSous.creer("classique", "Classique", List.of(new Symbole("charbon", "minecraft:coal", "Charbon"),
                        new Symbole("diamant", "minecraft:diamond", "Diamant")), new int[]{2, 1}, new int[]{150, 500},
                new int[]{100, 200}, BigDecimal.valueOf(85), new BigDecimal("97.5"));
    }

    /** Sans nom donné par le propriétaire : la mise, le plus gros multiple, puis « Clic droit », rien d'autre. */
    @Test void uneMachineSansNomDonneSePresenteEnTroisLignes(@TempDir File dossier) throws Exception {
        assertEquals(List.of("Mise 5" + INSECABLE + "000", "jusqu'à ×5", "Clic droit"),
                lignes(messages(dossier), etat(null, true)));
        assertEquals(List.of("Mise 5" + INSECABLE + "000", "jusqu'à ×5", "Clic droit"),
                lignes(messages(dossier), etat("  ", true)), "un nom vide n'est pas un nom");
    }

    @Test void unNomDonneSeMetAuDessus(@TempDir File dossier) throws Exception {
        assertEquals(List.of("La Chance", "Mise 5" + INSECABLE + "000", "jusqu'à ×5", "Clic droit"),
                lignes(messages(dossier), etat("La Chance", true)));
    }

    @Test void uneCaisseQuiNeCouvrePasDitCaisseVide(@TempDir File dossier) throws Exception {
        List<String> lignes = lignes(messages(dossier), etat(null, false));
        assertEquals("Caisse vide", lignes.get(lignes.size() - 1));
        assertFalse(lignes.contains("Clic droit"));
    }

    /** La part rendue et le record sont sur la fiche des gains : l'étiquette d'une machine ne les dit plus. */
    @Test void lEtiquetteNeDitNiLaPartRendueNiLeRecord(@TempDir File dossier) throws Exception {
        for (Etiquette.Etat etat : List.of(etat(null, true), etat("La Chance", false))) {
            for (String ligne : lignes(messages(dossier), etat)) {
                assertFalse(ligne.startsWith("Rend") || ligne.startsWith("Record"), ligne);
                assertFalse(ligne.contains("%"), ligne);
            }
        }
    }

    /** Aucune ligne ne dépasse ce qui tient sur une machine d'un bloc de large à l'échelle 0,5 (rangée de machines côte à côte). */
    @Test void lesLignesSontCourtes(@TempDir File dossier) throws Exception {
        for (String ligne : lignes(messages(dossier), etat("Machine à sous Classique", true))) {
            assertTrue(ligne.length() <= 24, ligne);
        }
    }

    @Test void leRetourNeSArronditJamaisVersLeHaut() {
        assertEquals("93,3" + INSECABLE + "%", Etiquette.pourcent(0.933236));
        assertEquals("95" + INSECABLE + "%", Etiquette.pourcent(0.95));
        assertEquals("97,4" + INSECABLE + "%", Etiquette.pourcent(0.97499));
        assertEquals("92,5" + INSECABLE + "%", Etiquette.pourcent(25 / 27.0 - 0.000_9), "0,9250… reste à 92,5");
        assertEquals("100" + INSECABLE + "%", Etiquette.pourcent(1));
    }

    @Test void aucuneLigneNEstUnLabelDeuxPoints(@TempDir File dossier) throws Exception {
        Messages messages = messages(dossier);
        for (Etiquette.Etat etat : List.of(etat(null, true), etat(null, false), etat("La Chance", true), etat("La Chance", false))) {
            for (String ligne : lignes(messages, etat)) {
                assertFalse(ligne.isBlank(), etat.toString());
                assertFalse(ligne.contains(":"), "pas de « label : texte » : " + ligne);
                assertFalse(ligne.contains("{"), "variable pas remplacée : " + ligne);
            }
        }
    }

    // --- au-delà du brief --------------------------------------------------------------------------------------------

    /**
     * La caisse couvre une machine quand ce qu'elle a de disponible paie le plus gros gain à sa mise, le test même de
     * ServiceParties.jouer : au seuil elle joue, un centime dessous non, et la réserve des parties en cours ne compte pas.
     */
    @Test void laCouvertureEstLePlusGrosGainALaMise() {
        long seuil = Etiquette.couverture(500_000, 500);
        assertEquals(ProfilSous.gain(500_000, 500), seuil);
        assertEquals(2_500_000, seuil);
        assertTrue(Etiquette.couverte(new Caisse(ILE, seuil), 500_000, 500));
        assertFalse(Etiquette.couverte(new Caisse(ILE, seuil - 1), 500_000, 500));
        assertFalse(Etiquette.couverte(null, 500_000, 500), "une île sans caisse ne joue pas");
        Caisse reservee = new Caisse(ILE, seuil);
        assertTrue(reservee.reserver(1));
        assertFalse(Etiquette.couverte(reservee, 500_000, 500), "la réserve d'une partie en cours n'est pas disponible");
    }

    /** L'état se lit sur la machine, son profil et la caisse de son île ; « Caisse vide » au même seuil que la partie. */
    @Test void lEtatSeLitSurLaMachineSonProfilEtSaCaisse() throws Exception {
        ProfilSous profil = classique();
        Machine machine = new Machine(3, new CleBloc("superiorworld", 1, 64, 1), "casino_machine_classique", ILE, true, 500_000,
                "classique", null, new Machine.RecordGain(1_500_000, LAPRAI, 99L), 0L);
        Etiquette.Etat etat = Etiquette.etat(machine, "La Chance", profil, new Caisse(ILE, 2_500_000));
        assertEquals(new Etiquette.Etat(true, "La Chance", 500_000, 500, true), etat);
        assertFalse(Etiquette.etat(machine, "La Chance", profil, new Caisse(ILE, 2_499_999)).couverte());
        assertFalse(Etiquette.etat(machine, "La Chance", profil, null).couverte());
        assertFalse(Etiquette.etat(machine, "La Chance", null, new Caisse(ILE, 99_000_000)).couverte(),
                "sans profil, la machine ne joue pas");
        assertEquals(etat, Etiquette.etat(machine, "La Chance", profil, new Caisse(ILE, 2_500_000)),
                "un état relu sans changement est égal : aucun paquet");
    }

    // --- tables de roulette ------------------------------------------------------------------------------------------

    private static final Roue EUROPEENNE = Roue.europeenne();

    private static ProfilRoulette europeenne() throws Exception {
        YamlConfiguration jeu = new YamlConfiguration();
        jeu.load(new InputStreamReader(EtiquetteTest.class.getResourceAsStream("/" + ChargeurRoulette.FICHIER), StandardCharsets.UTF_8));
        return ChargeurRoulette.charger(jeu, new BigDecimal("85"), new BigDecimal("97.5")).get("europeenne");
    }

    private static Etiquette.EtatTable table(Tour.Phase phase, int secondes, List<String> derniers, boolean couverte) {
        return new Etiquette.EtatTable(true, "Table de roulette", 500_000, 36 / 37.0, phase, secondes, derniers, couverte);
    }

    private static Component texteTable(Messages messages, Etiquette.EtatTable etat) {
        return Etiquette.texteTable(messages, etat, EUROPEENNE::couleur);
    }

    private static List<String> lignesTable(Messages messages, Etiquette.EtatTable etat) {
        return List.of(PlainTextComponentSerializer.plainText().serialize(texteTable(messages, etat)).split("\n", -1));
    }

    /** Chaque morceau de texte et sa couleur (la sienne, sinon celle de son parent), dans l'ordre de lecture. */
    private static void morceaux(Component composant, TextColor herite, Map<Integer, Object[]> sortie) {
        TextColor couleur = composant.color() != null ? composant.color() : herite;
        if (composant instanceof TextComponent texte && !texte.content().isEmpty()) {
            sortie.put(sortie.size(), new Object[]{texte.content(), couleur});
        }
        for (Component enfant : composant.children()) {
            morceaux(enfant, couleur, sortie);
        }
    }

    @Test void uneTableEnMisesDitSonDecompte(@TempDir File dossier) throws Exception {
        assertEquals(List.of("Table de roulette", "Jeton 5" + INSECABLE + "000 · rend 97,2" + INSECABLE + "%",
                        "Mises ouvertes 14 s", "Clic droit pour miser"),
                lignesTable(messages(dossier), table(Tour.Phase.MISES, 14, List.of("17"), true)));
    }

    @Test void rienNeVaPlusPendantLeTirage(@TempDir File dossier) throws Exception {
        List<String> lignes = lignesTable(messages(dossier), table(Tour.Phase.TIRAGE, 0, List.of("17", "4"), true));
        assertEquals("Rien ne va plus", lignes.get(2));
        assertEquals(4, lignes.size(), lignes.toString());
        assertTrue(lignes.stream().noneMatch(l -> l.startsWith("Derniers")), "pas de derniers numéros pendant la bille");
    }

    @Test void lesDerniersNumerosSontEnCouleur(@TempDir File dossier) throws Exception {
        Messages messages = messages(dossier);
        for (Tour.Phase phase : List.of(Tour.Phase.ATTENTE, Tour.Phase.RESULTAT)) {
            Etiquette.EtatTable etat = table(phase, 0, List.of("17", "4", "0"), true);
            assertEquals("Derniers 17 4 0", lignesTable(messages, etat).get(2), phase.name());
            Map<Integer, Object[]> morceaux = new LinkedHashMap<>();
            morceaux(texteTable(messages, etat), null, morceaux);
            List<TextColor> couleurs = new ArrayList<>();
            for (Object[] morceau : morceaux.values()) {
                if (List.of("17", "4", "0").contains(((String) morceau[0]).trim())) {
                    couleurs.add((TextColor) morceau[1]);
                }
            }
            assertEquals(List.of(NamedTextColor.DARK_GRAY, NamedTextColor.DARK_GRAY, NamedTextColor.GREEN), couleurs,
                    "&8 noir, &8 noir, &a vert");
        }
        assertEquals("&7Derniers &c1 &817 &a0", messages.brut("etiquette.derniers", Map.of("numeros",
                Etiquette.numeros(messages, List.of("1", "17", "0"), EUROPEENNE::couleur))));
    }

    @Test void uneTableSansNumeroNAPasDeLigneDerniers(@TempDir File dossier) throws Exception {
        assertEquals(List.of("Table de roulette", "Jeton 5" + INSECABLE + "000 · rend 97,2" + INSECABLE + "%",
                "Clic droit pour miser"), lignesTable(messages(dossier), table(Tour.Phase.ATTENTE, 0, List.of(), true)));
    }

    /** Un jeton de plus doit tenir quelque part : la caisse couvre au moins le plus petit multiplicateur (rouge, ×2). */
    @Test void uneCaisseQuiNeCouvrePasUnJetonDitCaisseVide(@TempDir File dossier) throws Exception {
        ProfilRoulette europeenne = europeenne();
        assertFalse(Etiquette.couvre(999_999, 500_000, europeenne));
        assertTrue(Etiquette.couvre(1_000_000, 500_000, europeenne));
        assertFalse(Etiquette.couvre(1_000_000, 500_000, null), "sans profil, aucun jeton ne tient");
        List<String> lignes = lignesTable(messages(dossier), table(Tour.Phase.ATTENTE, 0, List.of("5"), false));
        assertEquals("Caisse vide", lignes.getLast());
        assertFalse(lignes.contains("Clic droit pour miser"));
    }

    @Test void aucuneLigneDeTableNEstUnLabelDeuxPoints(@TempDir File dossier) throws Exception {
        Messages messages = messages(dossier);
        for (Tour.Phase phase : Tour.Phase.values()) {
            for (boolean couverte : new boolean[]{true, false}) {
                for (String ligne : lignesTable(messages, table(phase, 7, List.of("32", "0"), couverte))) {
                    assertFalse(ligne.isBlank(), phase + " " + couverte);
                    assertFalse(ligne.contains(":"), "pas de « label : texte » : " + ligne);
                    assertFalse(ligne.contains("{"), "variable pas remplacée : " + ligne);
                }
            }
        }
    }

    /** Au repos, l'étiquette d'une table montre sa mise, le meilleur retour de son profil et si un jeton tient en caisse. */
    @Test void lEtatDUneTableAuReposSeLitSurLaTable() throws Exception {
        ProfilRoulette europeenne = europeenne();
        Machine table = new Machine(4, new CleBloc("superiorworld", 1, 64, 1), "casino_table_roulette", ILE, true, 500_000,
                "europeenne", null, Machine.RecordGain.AUCUN, 0L, "roulette");
        Etiquette.EtatTable etat = Etiquette.etatTable(table, "Table de roulette", europeenne, new Caisse(ILE, 1_000_000), null);
        assertEquals(new Etiquette.EtatTable(true, "Table de roulette", 500_000, europeenne.retourMax(), Tour.Phase.ATTENTE, 0,
                List.of(), true), etat);
        assertFalse(Etiquette.etatTable(table, "Table de roulette", europeenne, new Caisse(ILE, 999_999), null).couverte());
        assertFalse(Etiquette.etatTable(table, "Table de roulette", europeenne, null, null).couverte(), "sans caisse");
        assertFalse(Etiquette.etatTable(table, "Table de roulette", null, new Caisse(ILE, 99_000_000), null).couverte(),
                "sans profil, la table ne joue pas");
        assertEquals(etat, Etiquette.etatTable(table, "Table de roulette", europeenne, new Caisse(ILE, 1_000_000), null),
                "un état relu sans changement est égal : aucun paquet");
    }

    // --- Pile ou Face ---------------------------------------------------------------------------------------------------

    private static String duel(Messages messages, Etiquette.EtatDuel etat) {
        return PlainTextComponentSerializer.plainText().serialize(Etiquette.texteDuel(messages, etat));
    }

    private static Etiquette.EtatDuel repos(long min, long max) {
        return new Etiquette.EtatDuel(true, "Pile ou Face", Duel.Phase.REPOS, min, max, 5, null, null, 0, 0, null, 0, null, null, 0);
    }

    @Test void auReposLesMisesEtLaCommission(@TempDir File dossier) throws Exception {
        assertEquals("Pile ou Face\nMises 1\u00A0000 à 500\u00A0000 · commission 5\u00A0%\nClic droit pour défier",
                duel(messages(dossier), repos(100_000, 50_000_000)));
    }

    @Test void uneSeuleMiseSEcritSeule(@TempDir File dossier) throws Exception {
        assertEquals("Pile ou Face\nMise 5\u00A0000 · commission 5\u00A0%\nClic droit pour défier",
                duel(messages(dossier), repos(500_000, 500_000)));
    }

    @Test void unDuelOuvertDitQuiAttendEtLeTempsQuiReste(@TempDir File dossier) throws Exception {
        Etiquette.EtatDuel ouvert = new Etiquette.EtatDuel(true, "Pile ou Face", Duel.Phase.OUVERT, 0, 0, 0, "LAPRAI", Duel.Cote.FACE,
                500_000, 42, null, 0, null, null, 0);
        assertEquals("Pile ou Face\nLAPRAI prend Face · mise 5\u00A0000\nClic droit pour prendre Pile · 42 s", duel(messages(dossier), ouvert));
    }

    /** La pièce en l'air ne dit rien du côté tiré : l'état lu pendant le vol n'en porte rien, et l'étiquette dit que la pièce tourne. */
    @Test void pendantLeVolLeResultatNeSeLitPas(@TempDir File dossier) throws Exception {
        Etiquette.EtatDuel vol = new Etiquette.EtatDuel(true, "Pile ou Face", Duel.Phase.LANCER, 0, 0, 0, "LAPRAI", null, 0, 0, "BOB",
                1_000_000, null, null, 0);
        assertEquals("Pile ou Face\nLAPRAI contre BOB · pot 10\u00A0000\nLa pièce tourne", duel(messages(dossier), vol));
        // même si un état portait un résultat, la phase du vol ne le montre pas
        Etiquette.EtatDuel tricheur = new Etiquette.EtatDuel(true, "Pile ou Face", Duel.Phase.LANCER, 0, 0, 0, "LAPRAI", null, 0, 0,
                "BOB", 1_000_000, Duel.Cote.PILE, "BOB", 950_000);
        assertEquals(duel(messages(dossier), vol), duel(messages(dossier), tricheur));
    }

    @Test void leResultatDitLeCoteEtLeGagnant(@TempDir File dossier) throws Exception {
        Etiquette.EtatDuel resultat = new Etiquette.EtatDuel(true, "Pile ou Face", Duel.Phase.RESULTAT, 0, 0, 0, "LAPRAI", null, 0, 0,
                "BOB", 1_000_000, Duel.Cote.FACE, "LAPRAI", 950_000);
        assertEquals("Pile ou Face\nLAPRAI contre BOB · pot 10\u00A0000\nFace · LAPRAI gagne 9\u00A0500", duel(messages(dossier), resultat));
    }

    @Test void aucuneLigneDuDuelNEstUnLabelDeuxPoints(@TempDir File dossier) throws Exception {
        Messages messages = messages(dossier);
        for (String cle : List.of("etiquette.duel-mises", "etiquette.duel-mise", "etiquette.defier", "etiquette.duel-ouvert",
                "etiquette.duel-prendre", "etiquette.duel-lance", "etiquette.piece-en-l-air", "etiquette.duel-resultat")) {
            String texte = messages.brut(cle, Map.of());
            assertFalse(texte.isEmpty(), cle);
            assertFalse(texte.contains(":"), cle + " : " + texte);
            assertFalse(texte.toLowerCase(java.util.Locale.ROOT).contains("vous"), cle);
        }
    }

    // --- la barre qui se vide -------------------------------------------------------------------------------------------

    private static final Settings.Barre BARRE = new Settings.Barre(20, "|", "&a", "&e", "&c", "&8");

    private static String pleine(String couleur, int n, String vide, int m) {
        return (n > 0 ? couleur + "&l" + "|".repeat(n) : "") + (m > 0 ? vide + "&l" + "|".repeat(m) : "");
    }

    /** Plus de la moitié du temps : verte ; plus du quart : jaune ; sinon rouge ; le reste de la barre en gris foncé. */
    @Test void laBarreChangeDeCouleurAuxSeuils() {
        assertEquals(pleine("&a", 20, "&8", 0), Etiquette.barre(BARRE, 20, 20));
        assertEquals(pleine("&a", 11, "&8", 9), Etiquette.barre(BARRE, 11, 20), "juste plus de la moitié : verte");
        assertEquals(pleine("&e", 10, "&8", 10), Etiquette.barre(BARRE, 10, 20), "la moitié pile : jaune");
        assertEquals(pleine("&e", 6, "&8", 14), Etiquette.barre(BARRE, 6, 20), "juste plus du quart : jaune");
        assertEquals(pleine("&c", 5, "&8", 15), Etiquette.barre(BARRE, 5, 20), "le quart pile : rouge");
        assertEquals(pleine("&c", 1, "&8", 19), Etiquette.barre(BARRE, 1, 20));
        assertEquals(pleine("&c", 0, "&8", 20), Etiquette.barre(BARRE, 0, 20), "plus rien : toute la barre est vide");
    }

    /** Chaque part de la barre est une couleur, le gras, puis ses caractères : toujours {@code segments} en tout. */
    @Test void laBarreADesSegmentsEnGras() {
        for (int total : new int[]{1, 7, 20, 60, 61}) {
            for (int restant = 0; restant <= total; restant++) {
                String barre = Etiquette.barre(BARRE, restant, total);
                assertEquals(20, barre.chars().filter(c -> c == '|').count(), total + " / " + restant + " : " + barre);
                assertTrue(barre.matches("(&[a-f0-9]&l\\|+){1,2}"), barre);
            }
        }
    }

    /** La part qui reste est arrondie vers le haut : une seconde qui reste garde un segment, une barre pleine n'a pas de vide. */
    @Test void laBarreSArrondiVersLeHaut() {
        assertEquals(pleine("&a", 20, "&8", 0), Etiquette.barre(BARRE, 59, 60), "20 × 59 ÷ 60 = 19,7 : 20 segments");
        assertEquals(pleine("&e", 10, "&8", 10), Etiquette.barre(BARRE, 30, 60));
        assertEquals(pleine("&c", 1, "&8", 19), Etiquette.barre(BARRE, 1, 60), "20 × 1 ÷ 60 = 0,3 : 1 segment");
        assertEquals(pleine("&c", 4, "&8", 16), Etiquette.barre(BARRE, 12, 60), "le quart pile, 20 × 12 ÷ 60 = 4");
        assertEquals(pleine("&a", 2, "&8", 0), Etiquette.barre(new Settings.Barre(2, "|", "&a", "&e", "&c", "&8"), 14, 20));
    }

    @Test void laBarreRamenneUnResteHorsBornesEtNeDitRienSansTemps() {
        assertEquals(Etiquette.barre(BARRE, 20, 20), Etiquette.barre(BARRE, 35, 20), "un reste plus long que le total : barre pleine");
        assertEquals(Etiquette.barre(BARRE, 0, 20), Etiquette.barre(BARRE, -4, 20));
        assertEquals("", Etiquette.barre(BARRE, 5, 0), "sans temps total (au repos), pas de barre");
        assertEquals("", Etiquette.barre(BARRE, 0, 0));
    }

    @Test void laBarreSeCompteAvecSonCaractereEtSesCouleurs() {
        Settings.Barre autre = new Settings.Barre(4, "█", "&b", "&6&n", "&4", "&7");
        assertEquals("&b&l███&7&l█", Etiquette.barre(autre, 8, 12));
        assertEquals("&6&n&l██&7&l██", Etiquette.barre(autre, 6, 12));
        assertEquals("&4&l█&7&l███", Etiquette.barre(autre, 3, 12));
    }

    /** La barre est une ligne de l'étiquette, sous le décompte, seulement pendant les mises. */
    @Test void laBarreSeMontreSousLeDecompteDeLaRoulette(@TempDir File dossier) throws Exception {
        Messages messages = messages(dossier);
        Etiquette.EtatTable mises = table(Tour.Phase.MISES, 14, List.of("17"), true).avecBarre(Etiquette.barre(BARRE, 14, 20));
        List<String> lignes = lignesTable(messages, mises);
        assertEquals(List.of("Table de roulette", "Jeton 5" + INSECABLE + "000 · rend 97,2" + INSECABLE + "%", "Mises ouvertes 14 s",
                "|".repeat(20), "Clic droit pour miser"), lignes);
        // vert pour les 14 segments qui restent, gris foncé pour les 6 écoulés
        Map<Integer, Object[]> morceaux = new LinkedHashMap<>();
        morceaux(texteTable(messages, mises), null, morceaux);
        List<Object> barre = new ArrayList<>();
        for (Object[] morceau : morceaux.values()) {
            if (((String) morceau[0]).startsWith("|")) {
                barre.add(((String) morceau[0]).length());
                barre.add(morceau[1]);
            }
        }
        assertEquals(List.of(14, NamedTextColor.GREEN, 6, NamedTextColor.DARK_GRAY), barre);
        // hors des mises, ou sans barre, aucune ligne en plus
        for (Tour.Phase phase : List.of(Tour.Phase.ATTENTE, Tour.Phase.TIRAGE, Tour.Phase.RESULTAT)) {
            assertFalse(lignesTable(messages, table(phase, 0, List.of("17"), true).avecBarre("&a&l|||")).contains("|||"), phase.name());
        }
        assertEquals(4, lignesTable(messages, table(Tour.Phase.MISES, 14, List.of("17"), true)).size(), "sans barre : la ligne ne se montre pas");
    }

    @Test void laBarreSeMontreSousLeTempsDuDuel(@TempDir File dossier) throws Exception {
        Messages messages = messages(dossier);
        Etiquette.EtatDuel ouvert = new Etiquette.EtatDuel(true, "Pile ou Face", Duel.Phase.OUVERT, 0, 0, 0, "LAPRAI", Duel.Cote.FACE,
                500_000, 42, null, 0, null, null, 0, Etiquette.barre(BARRE, 42, 60));
        assertEquals("Pile ou Face\nLAPRAI prend Face · mise 5\u00A0000\nClic droit pour prendre Pile · 42 s\n" + "|".repeat(20), duel(messages, ouvert));
        Etiquette.EtatDuel sans = new Etiquette.EtatDuel(true, "Pile ou Face", Duel.Phase.OUVERT, 0, 0, 0, "LAPRAI", Duel.Cote.FACE,
                500_000, 42, null, 0, null, null, 0);
        assertEquals(3, duel(messages, sans).split("\n").length, "sans barre : la ligne ne se montre pas");
        assertEquals("", sans.barre());
        assertFalse(ouvert.equals(sans), "la barre change : un nouveau paquet");
        // la barre ne se montre qu'à l'attente : un autre état qui en porterait une ne la montre pas
        Etiquette.EtatDuel vol = new Etiquette.EtatDuel(true, "Pile ou Face", Duel.Phase.LANCER, 0, 0, 0, "LAPRAI", null, 0, 0, "BOB",
                1_000_000, null, null, 0, "&a&l|||");
        assertFalse(duel(messages, vol).contains("|||"));
    }
}
