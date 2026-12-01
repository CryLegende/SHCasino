package org.Cry_Legende.sHCasino.jeux.sous;

import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfilSousTest {

    static final List<Symbole> S = List.of(new Symbole("charbon", "minecraft:coal", "Charbon"), new Symbole("fer", "minecraft:iron_ingot", "Fer"),
            new Symbole("or", "minecraft:gold_ingot", "Or"), new Symbole("diamant", "minecraft:diamond", "Diamant"),
            new Symbole("etoile", "minecraft:nether_star", "Étoile du Nether"));
    static final BigDecimal MIN = new BigDecimal("85"), MAX = new BigDecimal("97.5");
    static final String FICHIER = "jeux/machine-a-sous.yml";

    static ProfilSous classique() throws ProfilInvalide {
        return ProfilSous.creer("classique", "Classique", S, new int[]{32, 26, 20, 14, 8},
                new int[]{500, 1000, 2000, 4000, 10000}, new int[]{100, 150, 150, 300, 500}, MIN, MAX);
    }

    @Test void retourExact() throws Exception {
        assertEquals(0.933236, classique().retour(), 1e-9);
        assertEquals(0.236, classique().chanceGain(), 1e-9);
        ProfilSous prudente = ProfilSous.creer("prudente", "Prudente", S, new int[]{32, 26, 20, 14, 8},
                new int[]{500, 1000, 2000, 4000, 10000}, new int[]{150, 150, 150, 300, 500}, MIN, MAX);
        assertEquals(0.968052, prudente.retour(), 1e-9);
        ProfilSous gros = ProfilSous.creer("gros-lots", "Gros lots", S, new int[]{34, 28, 20, 12, 6},
                new int[]{400, 800, 2000, 8000, 10000}, new int[]{100, 100, 150, 300, 600}, MIN, MAX);
        assertEquals(0.891736, gros.retour(), 1e-9);
        assertEquals(10000, gros.multiplicateurMaxCentiemes());
    }

    @Test void tirageScripte() throws Exception {
        ProfilSous p = classique();               // poids cumulés : charbon 0-31, fer 32-57, or 58-77, diamant 78-91, étoile 92-99
        ResultatSous trois = p.tirer(Tirage.suite(0, 10, 31));
        assertArrayEquals(new int[]{0, 0, 0}, trois.rouleaux()); assertEquals(500, trois.multiplicateurCentiemes()); assertEquals("trois:charbon", trois.combinaison());
        ResultatSous deux = p.tirer(Tirage.suite(99, 92, 0));
        assertEquals("deux:etoile", deux.combinaison()); assertEquals(500, deux.multiplicateurCentiemes());
        ResultatSous rien = p.tirer(Tirage.suite(0, 40, 99));
        assertEquals("rien", rien.combinaison()); assertEquals(0, rien.multiplicateurCentiemes());
        ResultatSous pasLesDeuxPremiers = p.tirer(Tirage.suite(0, 40, 0));
        assertEquals("rien", pasLesDeuxPremiers.combinaison());
    }

    @Test void bornesDesPoidsCumules() throws Exception {
        ProfilSous p = classique();
        int[][] premiersEtDerniers = {{0, 31}, {32, 57}, {58, 77}, {78, 91}, {92, 99}};
        for (int symbole = 0; symbole < 5; symbole++) {
            for (int cible : premiersEtDerniers[symbole]) {
                assertArrayEquals(new int[]{symbole, symbole, symbole}, p.tirer(Tirage.suite(cible, cible, cible)).rouleaux(),
                        "cible " + cible + " donne le symbole " + symbole);
            }
        }
    }

    @Test void gainArrondiAuCentimeInferieur() {
        assertEquals(750_000, ProfilSous.gain(500_000, 150));
        assertEquals(1, ProfilSous.gain(1, 150));
        assertEquals(0, ProfilSous.gain(500_000, 0));
    }

    @Test void lignesDuTableau() throws Exception {
        List<LigneGain> l = classique().lignes();
        assertEquals(10, l.size());
        LigneGain etoiles = l.stream().filter(x -> x.combinaison().equals("trois:etoile")).findFirst().orElseThrow();
        assertEquals(0.000512, etoiles.chance(), 1e-12);
        assertEquals(l.stream().mapToInt(LigneGain::multiplicateurCentiemes).max().orElseThrow(), l.get(0).multiplicateurCentiemes(), "plus gros gain en premier");
    }

    @Test void lignesTrieesEtComplete() throws Exception {
        List<LigneGain> l = classique().lignes();
        for (int i = 1; i < l.size(); i++) {
            LigneGain avant = l.get(i - 1), apres = l.get(i);
            assertTrue(avant.multiplicateurCentiemes() > apres.multiplicateurCentiemes()
                    || (avant.multiplicateurCentiemes() == apres.multiplicateurCentiemes() && avant.chance() <= apres.chance()),
                    "gain décroissant puis chance croissante : " + avant.combinaison() + " avant " + apres.combinaison());
        }
        LigneGain trois = l.stream().filter(x -> x.combinaison().equals("trois:or")).findFirst().orElseThrow();
        assertEquals(List.of(S.get(2), S.get(2), S.get(2)), trois.symboles());
        LigneGain deux = l.stream().filter(x -> x.combinaison().equals("deux:or")).findFirst().orElseThrow();
        assertEquals(List.of(S.get(2), S.get(2)), deux.symboles(), "deux symboles montrés, le troisième est un autre");
        assertEquals(0.04 * 0.8, deux.chance(), 1e-12);
        assertEquals(l.stream().mapToDouble(LigneGain::chance).sum(), classique().chanceGain(), 1e-12);
    }

    @Test void lignesSansGainNiCombinaisonImpossible() throws Exception {
        // le fer ne paie jamais deux pareils, le diamant ne sort jamais
        ProfilSous p = ProfilSous.creer("x", "X", S.subList(0, 3), new int[]{3, 2, 0},
                new int[]{600, 1000, 2000}, new int[]{100, 0, 150}, MIN, new BigDecimal("500"));
        assertEquals(List.of("trois:fer", "trois:charbon", "deux:charbon"),
                p.lignes().stream().map(LigneGain::combinaison).toList());
        assertEquals(1000, p.multiplicateurMaxCentiemes(), "le gros gain d'un symbole qui ne sort jamais ne compte pas");
    }

    @Test void tirageEtRetourExactSontCoherents() throws Exception {
        // les 100 x 100 x 100 combinaisons de cibles, chacune une fois : la moyenne des gains est le retour exact
        ProfilSous p = classique();
        long somme = 0, gagnantes = 0;
        for (int a = 0; a < 100; a++) {
            for (int b = 0; b < 100; b++) {
                for (int c = 0; c < 100; c++) {
                    int m = p.tirer(Tirage.suite(a, b, c)).multiplicateurCentiemes();
                    somme += m;
                    if (m > 0) {
                        gagnantes++;
                    }
                }
            }
        }
        assertEquals(p.retour(), somme / (1_000_000.0 * 100), 1e-12);
        assertEquals(p.chanceGain(), gagnantes / 1_000_000.0, 1e-12);
    }

    @Test void profilsRefuses() {
        assertThrows(ProfilInvalide.class, () -> ProfilSous.creer("x", "X", S, new int[]{0, 0, 0, 0, 0}, new int[]{500, 1000, 2000, 4000, 10000}, new int[]{100, 150, 150, 300, 500}, MIN, MAX));
        assertThrows(ProfilInvalide.class, () -> ProfilSous.creer("x", "X", S, new int[]{32, -1, 20, 14, 8}, new int[]{500, 1000, 2000, 4000, 10000}, new int[]{100, 150, 150, 300, 500}, MIN, MAX));
        assertThrows(ProfilInvalide.class, () -> ProfilSous.creer("x", "X", S, new int[]{32, 26, 20, 14}, new int[]{500, 1000, 2000, 4000, 10000}, new int[]{100, 150, 150, 300, 500}, MIN, MAX));
        ProfilInvalide trop = assertThrows(ProfilInvalide.class, () -> ProfilSous.creer("genereuse", "Généreuse", S, new int[]{32, 26, 20, 14, 8}, new int[]{500, 1000, 2000, 4000, 10000}, new int[]{200, 200, 200, 300, 500}, MIN, MAX));
        assertTrue(trop.getMessage().contains("genereuse") && trop.getMessage().contains("97,5"));
    }

    @Test void retourTropBasRefuse() {
        ProfilInvalide bas = assertThrows(ProfilInvalide.class, () -> ProfilSous.creer("avare", "Avare", S, new int[]{32, 26, 20, 14, 8},
                new int[]{100, 100, 100, 100, 100}, new int[]{0, 0, 0, 0, 0}, MIN, MAX));
        assertTrue(bas.getMessage().contains("avare") && bas.getMessage().contains("85"), bas.getMessage());
    }

    @Test void retourSurLaBorneEstAccepte() throws Exception {
        // deux symboles de poids 1 : retour = (200 + 300 + 100 + 120) / 8 centièmes = 90 % pile
        List<Symbole> deux = S.subList(0, 2);
        int[] poids = {1, 1}, trois = {200, 300}, paires = {100, 120};
        ProfilSous pile = ProfilSous.creer("x", "X", deux, poids, trois, paires, new BigDecimal("90"), new BigDecimal("90"));
        assertEquals(0.9, pile.retour(), 1e-12);
        assertThrows(ProfilInvalide.class, () -> ProfilSous.creer("x", "X", deux, poids, trois, paires, MIN, new BigDecimal("89.999999999999")));
        assertThrows(ProfilInvalide.class, () -> ProfilSous.creer("x", "X", deux, poids, trois, paires, new BigDecimal("90.000000000001"), MAX));
    }

    @Test void multiplicateurNegatifRefuse() {
        ProfilInvalide trois = assertThrows(ProfilInvalide.class, () -> ProfilSous.creer("negatif", "Négatif", S, new int[]{32, 26, 20, 14, 8},
                new int[]{500, 1000, -2000, 4000, 10000}, new int[]{100, 150, 150, 300, 500}, MIN, MAX));
        assertTrue(trois.getMessage().contains("negatif") && trois.getMessage().contains("« or »"), trois.getMessage());
        ProfilInvalide deux = assertThrows(ProfilInvalide.class, () -> ProfilSous.creer("negatif", "Négatif", S, new int[]{32, 26, 20, 14, 8},
                new int[]{500, 1000, 2000, 4000, 10000}, new int[]{100, 150, 150, -300, 500}, MIN, MAX));
        assertTrue(deux.getMessage().contains("negatif") && deux.getMessage().contains("« diamant »"), deux.getMessage());
    }

    @Test void symbolesEtTableauxIncoherents() {
        assertThrows(ProfilInvalide.class, () -> ProfilSous.creer("x", "X", List.of(), new int[]{}, new int[]{}, new int[]{}, MIN, MAX));
        List<Symbole> doublon = List.of(S.get(0), S.get(0));
        assertThrows(ProfilInvalide.class, () -> ProfilSous.creer("x", "X", doublon, new int[]{1, 1}, new int[]{500, 500}, new int[]{100, 100}, MIN, MAX));
        assertThrows(ProfilInvalide.class, () -> ProfilSous.creer("x", "X", S, new int[]{32, 26, 20, 14, 8}, new int[]{500, 1000, 2000, 4000}, new int[]{100, 150, 150, 300, 500}, MIN, MAX));
        assertThrows(ProfilInvalide.class, () -> ProfilSous.creer("x", "X", S, new int[]{32, 26, 20, 14, 8}, new int[]{500, 1000, 2000, 4000, 10000}, new int[]{100, 150}, MIN, MAX));
        assertThrows(ProfilInvalide.class, () -> ProfilSous.creer("x", "X", S, new int[]{Integer.MAX_VALUE, 1, 0, 0, 0}, new int[]{500, 1000, 2000, 4000, 10000}, new int[]{100, 150, 150, 300, 500}, MIN, MAX),
                "la somme des poids doit tenir dans un int");
    }

    // ---- fichier livré et chargeur ----

    private static YamlConfiguration jar(String ressource) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.load(new InputStreamReader(ProfilSousTest.class.getResourceAsStream(ressource), StandardCharsets.UTF_8));
        return y;
    }

    @Test void chargeurLitLeFichierLivre() throws Exception {
        YamlConfiguration y = jar("/jeux/machine-a-sous.yml");
        Map<String, ProfilSous> p = ChargeurSous.charger(y, MIN, MAX);
        assertTrue(p.containsKey("classique"), "le profil classique est livré");
        for (ProfilSous profil : p.values()) {
            double pourcent = profil.retour() * 100;
            assertTrue(pourcent >= MIN.doubleValue() && pourcent <= MAX.doubleValue(), profil.id() + " rend " + pourcent + " %");
            assertTrue(profil.chanceGain() > 0 && !profil.lignes().isEmpty());
        }
        assertEquals(3, ChargeurSous.repos(y).size(), "trois symboles pour une machine au repos");
        assertEquals(Set.of("classique"), p.keySet());
    }

    @Test void leProfilParDefautDeLaConfigExisteDansLeFichierLivre() throws Exception {
        Settings s = Settings.lire(jar("/config.yml"));
        assertTrue(ChargeurSous.charger(jar("/jeux/machine-a-sous.yml"), s.retourMinimum(), s.retourMaximum()).containsKey(s.profilSousParDefaut()),
                "config.yml machines.profil-machine-a-sous nomme un profil de jeux/machine-a-sous.yml");
    }

    private static final String PROD = """
            symboles:
              charbon:
                objet: minecraft:coal
                nom: "Charbon"
              fer:
                objet: minecraft:iron_ingot
                nom: "Fer"
              or:
                objet: minecraft:gold_ingot
                nom: "Or"
              diamant:
                objet: minecraft:diamond
                nom: "Diamant"
              etoile:
                objet: minecraft:nether_star
                nom: "Étoile du Nether"
            repos:
              - etoile
              - etoile
              - etoile
            profils:
              prudente:
                nom: "Prudente"
                poids:
                  charbon: 32
                  fer: 26
                  or: 20
                  diamant: 14
                  etoile: 8
                trois-identiques:
                  charbon: 5
                  fer: 10
                  or: 20
                  diamant: 40
                  etoile: 100
                deux-premiers:
                  charbon: 1.5
                  fer: 1.5
                  or: 1.5
                  diamant: 3
                  etoile: 5
              classique:
                nom: "Classique"
                poids:
                  charbon: 32
                  fer: 26
                  or: 20
                  diamant: 14
                  etoile: 8
                trois-identiques:
                  charbon: 5
                  fer: 10
                  or: 20
                  diamant: 40
                  etoile: 100
                deux-premiers:
                  charbon: 1
                  fer: 1.5
                  or: 1.5
                  diamant: 3
                  etoile: 5
              gros-lots:
                nom: "Gros lots"
                poids:
                  charbon: 34
                  fer: 28
                  or: 20
                  diamant: 12
                  etoile: 6
                trois-identiques:
                  charbon: 4
                  fer: 8
                  or: 20
                  diamant: 80
                  etoile: 100
                deux-premiers:
                  charbon: 1
                  fer: 1
                  or: 1.5
                  diamant: 3
                  etoile: 6
            """;

    @Test void chargeurLitUnFichierAvecCinqSymbolesEtTroisProfils() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.loadFromString(PROD);
        Map<String, ProfilSous> p = ChargeurSous.charger(y, MIN, MAX);
        assertEquals(List.of("prudente", "classique", "gros-lots"), List.copyOf(p.keySet()), "ordre du fichier");
        assertEquals(0.968052, p.get("prudente").retour(), 1e-9);
        assertEquals(0.933236, p.get("classique").retour(), 1e-9);
        assertEquals(0.891736, p.get("gros-lots").retour(), 1e-9);
        assertEquals("Gros lots", p.get("gros-lots").nom());
        assertEquals(S, p.get("classique").symboles());
        assertEquals(10000, p.get("gros-lots").multiplicateurMaxCentiemes());
        assertEquals(List.of(S.get(4), S.get(4), S.get(4)), ChargeurSous.repos(y));
        assertEquals("deux:etoile", p.get("classique").tirer(Tirage.suite(99, 92, 0)).combinaison());
    }

    /** Un fichier valide à deux symboles et un profil, que chaque test abîme d'une seule façon. */
    private static YamlConfiguration valide() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("symboles.charbon.objet", "minecraft:coal");
        y.set("symboles.charbon.nom", "Charbon");
        y.set("symboles.diamant.objet", "minecraft:diamond");
        y.set("symboles.diamant.nom", "Diamant");
        y.set("repos", List.of("diamant", "diamant", "diamant"));
        y.set("profils.classique.nom", "Classique");
        y.set("profils.classique.poids.charbon", 2);
        y.set("profils.classique.poids.diamant", 1);
        y.set("profils.classique.trois-identiques.charbon", 1.5);
        y.set("profils.classique.trois-identiques.diamant", 5);
        y.set("profils.classique.deux-premiers.charbon", 1);
        y.set("profils.classique.deux-premiers.diamant", 2);
        return y;
    }

    private static ProfilInvalide refus(YamlConfiguration y) {
        return assertThrows(ProfilInvalide.class, () -> ChargeurSous.charger(y, MIN, MAX));
    }

    private static void nomme(ProfilInvalide e, String... textes) {
        for (String texte : textes) {
            assertTrue(e.getMessage().contains(texte), "« " + texte + " » absent de : " + e.getMessage());
        }
    }

    @Test void fichierDeBaseDesTests() throws Exception {
        ProfilSous p = ChargeurSous.charger(valide(), MIN, MAX).get("classique");
        assertEquals(25.0 / 27, p.retour(), 1e-12);
    }

    @Test void chargeurRefuseUnMultiplicateurNegatif() {
        YamlConfiguration trois = valide();
        trois.set("profils.classique.trois-identiques.diamant", -5);
        nomme(refus(trois), FICHIER, "classique", "« diamant »");
        YamlConfiguration deux = valide();
        deux.set("profils.classique.deux-premiers.charbon", -0.5);
        nomme(refus(deux), FICHIER, "classique", "« charbon »");
    }

    @Test void chargeurRefuseUnSymboleInconnu() {
        for (String section : List.of("poids", "trois-identiques", "deux-premiers")) {
            YamlConfiguration y = valide();
            y.set("profils.classique." + section + ".diamnt", 1);
            ProfilInvalide e = refus(y);
            nomme(e, FICHIER, "classique", "diamnt", section);
        }
        YamlConfiguration repos = valide();
        repos.set("repos", List.of("diamant", "diamnt", "diamant"));
        ProfilInvalide e = refus(repos);
        nomme(e, FICHIER, "diamnt", "repos");
        assertThrows(ProfilInvalide.class, () -> ChargeurSous.repos(repos));
    }

    @Test void chargeurRefuseUneValeurAbsente() {
        for (String section : List.of("poids", "trois-identiques", "deux-premiers")) {
            YamlConfiguration y = valide();
            y.set("profils.classique." + section + ".diamant", null);
            nomme(refus(y), FICHIER, "classique", "« diamant »", section);
        }
        YamlConfiguration sansSection = valide();
        sansSection.set("profils.classique.deux-premiers", null);
        nomme(refus(sansSection), FICHIER, "classique", "deux-premiers");
    }

    @Test void chargeurNommeLeFichierEtLeProfil() {
        YamlConfiguration y = valide();
        y.set("profils.genereuse.nom", "Généreuse");
        y.set("profils.genereuse.poids.charbon", 2);
        y.set("profils.genereuse.poids.diamant", 1);
        y.set("profils.genereuse.trois-identiques.charbon", 3);
        y.set("profils.genereuse.trois-identiques.diamant", 10);
        y.set("profils.genereuse.deux-premiers.charbon", 2);
        y.set("profils.genereuse.deux-premiers.diamant", 3);
        ProfilInvalide e = refus(y);
        nomme(e, FICHIER, "genereuse", "97,5");
        assertEquals("genereuse", e.profil());
        assertEquals(FICHIER, e.fichier());
        assertTrue(!e.getMessage().contains("classique"), "seul le profil fautif est nommé : " + e.getMessage());
    }

    @Test void chargeurRefuseDesPoidsNuls() {
        YamlConfiguration y = valide();
        y.set("profils.classique.poids.charbon", 0);
        y.set("profils.classique.poids.diamant", 0);
        nomme(refus(y), FICHIER, "classique");
    }

    @Test void chargeurRefuseUnPoidsOuUnGainMalForme() {
        YamlConfiguration decimal = valide();
        decimal.set("profils.classique.poids.charbon", 2.5);
        nomme(refus(decimal), FICHIER, "classique", "« charbon »");
        YamlConfiguration texte = valide();
        texte.set("profils.classique.poids.charbon", "beaucoup");
        nomme(refus(texte), FICHIER, "classique", "« charbon »");
        YamlConfiguration troisDecimales = valide();
        troisDecimales.set("profils.classique.trois-identiques.charbon", 1.505);
        nomme(refus(troisDecimales), FICHIER, "classique", "« charbon »");
        YamlConfiguration enorme = valide();
        enorme.set("profils.classique.trois-identiques.charbon", 99_999_999_999.0);
        nomme(refus(enorme), FICHIER, "classique", "« charbon »");
    }

    @Test void chargeurAccepteUnGainEcritEntreGuillemets() throws Exception {
        YamlConfiguration y = valide();
        y.set("profils.classique.trois-identiques.charbon", "1.5");
        assertEquals(25.0 / 27, ChargeurSous.charger(y, MIN, MAX).get("classique").retour(), 1e-12);
    }

    @Test void chargeurRefuseUnFichierIncomplet() {
        YamlConfiguration sansSymboles = valide();
        sansSymboles.set("symboles", null);
        nomme(refus(sansSymboles), FICHIER, "symboles");
        YamlConfiguration sansObjet = valide();
        sansObjet.set("symboles.charbon.objet", null);
        nomme(refus(sansObjet), FICHIER, "charbon", "objet");
        YamlConfiguration sansNom = valide();
        sansNom.set("symboles.charbon.nom", "");
        nomme(refus(sansNom), FICHIER, "charbon", "nom");
        YamlConfiguration sansProfil = valide();
        sansProfil.set("profils", null);
        nomme(refus(sansProfil), FICHIER, "profils");
        YamlConfiguration sansNomDeProfil = valide();
        sansNomDeProfil.set("profils.classique.nom", null);
        nomme(refus(sansNomDeProfil), FICHIER, "classique", "nom");
        YamlConfiguration sansRepos = valide();
        sansRepos.set("repos", null);
        nomme(refus(sansRepos), FICHIER, "repos");
        YamlConfiguration reposCourt = valide();
        reposCourt.set("repos", List.of("diamant", "diamant"));
        nomme(refus(reposCourt), FICHIER, "repos", "3");
    }

    @Test void objetDeLaMachineDoitRessemblerAUnObjetDuJeu() {
        YamlConfiguration y = valide();
        y.set("symboles.charbon.objet", "coal");
        nomme(refus(y), FICHIER, "charbon", "coal");
    }
}
