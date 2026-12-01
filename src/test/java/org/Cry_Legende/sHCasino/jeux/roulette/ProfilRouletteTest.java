package org.Cry_Legende.sHCasino.jeux.roulette;

import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProfilRouletteTest {

    static final BigDecimal MIN = new BigDecimal("85"), MAX = new BigDecimal("97.5");
    static final String FICHIER = "jeux/roulette.yml";

    @Test void retours() throws Exception {
        Map<String, ProfilRoulette> p = ChargeurRoulette.charger(livre(), MIN, MAX);
        assertEquals(36.0 / 37, p.get("europeenne").retour(p.get("europeenne").type("rouge")), 1e-12);
        assertEquals(36.0 / 37, p.get("europeenne").retour(p.get("europeenne").type("zero")), 1e-12);
        assertEquals(36.0 / 37, p.get("europeenne").retour(p.get("europeenne").type("douzaine-1")), 1e-12);
        assertEquals(18, p.get("europeenne").type("pair").numeros().size());
        assertFalse(p.get("europeenne").type("pair").numeros().contains("0"));
    }

    @Test void leFichierLivreEstLaRoueEuropeenne() throws Exception {
        Map<String, ProfilRoulette> p = ChargeurRoulette.charger(livre(), MIN, MAX);
        assertEquals(Set.of("europeenne"), p.keySet());
        ProfilRoulette e = p.get("europeenne");
        assertEquals("Européenne", e.nom());
        assertEquals(Roue.europeenne().cases(), e.roue().cases());
        assertEquals(List.of("rouge", "noir", "pair", "impair", "manque", "passe", "douzaine-1", "douzaine-2", "douzaine-3", "zero"),
                e.types().stream().map(TypeMise::id).toList());
        for (TypeMise t : e.types()) {
            assertEquals(36.0 / 37, e.retour(t), 1e-12, t.id() + " rend 36/37");
            assertTrue(e.roue().cases().containsAll(t.numeros()), t.id());
        }
        assertEquals(36.0 / 37, e.retourMax(), 1e-12);
        assertEquals(36, e.multiplicateurMax());
    }

    @Test void numerosEtMultiplicateursDuFichierLivre() throws Exception {
        ProfilRoulette e = ChargeurRoulette.charger(livre(), MIN, MAX).get("europeenne");
        assertEquals(e.roue().numeros(Roue.Couleur.ROUGE), e.type("rouge").numeros());
        assertEquals(e.roue().numeros(Roue.Couleur.NOIR), e.type("noir").numeros());
        assertEquals(18, e.type("impair").numeros().size());
        assertFalse(e.type("impair").numeros().contains("0"));
        assertEquals(18, e.type("manque").numeros().size());
        assertEquals(18, e.type("passe").numeros().size());
        assertTrue(e.type("manque").numeros().contains("1") && e.type("manque").numeros().contains("18") && !e.type("manque").numeros().contains("19"));
        assertTrue(e.type("passe").numeros().contains("19") && e.type("passe").numeros().contains("36"));
        for (String d : List.of("douzaine-1", "douzaine-2", "douzaine-3")) {
            assertEquals(12, e.type(d).numeros().size());
            assertEquals(3, e.type(d).multiplicateur());
        }
        assertEquals(Set.of("0"), e.type("zero").numeros());
        assertEquals(36, e.type("zero").multiplicateur());
        assertEquals(2, e.type("rouge").multiplicateur());
        assertEquals("1 à 12", e.type("douzaine-1").nom());
    }

    @Test void leProfilParDefautDeLaConfigExisteDansLeFichierLivre() throws Exception {
        Settings s = Settings.lire(jar("/config.yml"));
        assertTrue(ChargeurRoulette.charger(livre(), s.retourMinimum(), s.retourMaximum()).containsKey(s.profilRouletteParDefaut()),
                "config.yml machines.profil-roulette nomme un profil de jeux/roulette.yml");
    }

    @Test void typeInconnuDuProfilRefuse() throws Exception {
        ProfilRoulette e = ChargeurRoulette.charger(livre(), MIN, MAX).get("europeenne");
        assertThrows(IllegalArgumentException.class, () -> e.type("inconnu"));
    }

    @Test void numeroAbsentDeLaRoueRefuse() {
        TypeMise trente7 = new TypeMise("plein-37", "Trente-sept", Set.of("37"), 36);
        ProfilInvalide e = assertThrows(ProfilInvalide.class, () -> ProfilRoulette.creer("x", "X", Roue.europeenne(), List.of(trente7), MIN, MAX));
        nomme(e, "x", "plein-37", "37");
        TypeMise melange = new TypeMise("melange", "Mélange", Set.of("1", "2", "99"), 12);
        nomme(assertThrows(ProfilInvalide.class, () -> ProfilRoulette.creer("x", "X", Roue.europeenne(), List.of(melange), MIN, MAX)),
                "x", "melange", "99");
    }

    @Test void retourTropGenereuxRefuse() {
        TypeMise rouge = new TypeMise("rouge", "Rouge", Roue.europeenne().numeros(Roue.Couleur.ROUGE), 3);
        ProfilInvalide e = assertThrows(ProfilInvalide.class, () -> ProfilRoulette.creer("folle", "Folle", Roue.europeenne(), List.of(rouge), MIN, MAX));
        assertTrue(e.getMessage().contains("folle") && e.getMessage().contains("rouge"));
        nomme(e, "97,5", "145,946");
    }

    @Test void retourTropBasRefuse() {
        TypeMise rouge = new TypeMise("rouge", "Rouge", Roue.europeenne().numeros(Roue.Couleur.ROUGE), 1);
        ProfilInvalide e = assertThrows(ProfilInvalide.class, () -> ProfilRoulette.creer("avare", "Avare", Roue.europeenne(), List.of(rouge), MIN, MAX));
        nomme(e, "avare", "rouge", "85", "48,6486");
    }

    @Test void retourSurLaBorneEstAccepte() throws Exception {
        // dix cases, trois numéros rendus trois fois : 9/10 = 90 % pile
        Roue dix = new Roue(List.of("0", "1", "2", "3", "4", "5", "6", "7", "8", "9"));
        TypeMise t = new TypeMise("trio", "Trio", Set.of("1", "2", "3"), 3);
        ProfilRoulette pile = ProfilRoulette.creer("x", "X", dix, List.of(t), new BigDecimal("90"), new BigDecimal("90"));
        assertEquals(0.9, pile.retour(t), 1e-12);
        assertThrows(ProfilInvalide.class, () -> ProfilRoulette.creer("x", "X", dix, List.of(t), MIN, new BigDecimal("89.999999999999")));
        assertThrows(ProfilInvalide.class, () -> ProfilRoulette.creer("x", "X", dix, List.of(t), new BigDecimal("90.000000000001"), MAX));
    }

    @Test void multiplicateurNulOuNegatifRefuse() {
        for (int m : new int[]{0, -1, -2}) {
            TypeMise rouge = new TypeMise("rouge", "Rouge", Roue.europeenne().numeros(Roue.Couleur.ROUGE), m);
            ProfilInvalide e = assertThrows(ProfilInvalide.class, () -> ProfilRoulette.creer("negatif", "Négatif", Roue.europeenne(), List.of(rouge), MIN, MAX));
            nomme(e, "negatif", "rouge", "multiplicateur", Integer.toString(m));
        }
    }

    @Test void typesIncoherentsRefuses() {
        Roue r = Roue.europeenne();
        TypeMise rouge = new TypeMise("rouge", "Rouge", r.numeros(Roue.Couleur.ROUGE), 2);
        nomme(assertThrows(ProfilInvalide.class, () -> ProfilRoulette.creer("x", "X", r, List.of(), MIN, MAX)), "x");
        nomme(assertThrows(ProfilInvalide.class, () -> ProfilRoulette.creer("x", "X", r, List.of(rouge, rouge), MIN, MAX)), "x", "rouge");
        TypeMise vide = new TypeMise("vide", "Vide", Set.of(), 2);
        nomme(assertThrows(ProfilInvalide.class, () -> ProfilRoulette.creer("x", "X", r, List.of(vide), MIN, MAX)), "x", "vide");
    }

    @Test void lesTypesDuProfilNeBougentPlus() throws Exception {
        Roue r = Roue.europeenne();
        TypeMise zero = new TypeMise("zero", "Zéro", Set.of("0"), 36);
        List<TypeMise> source = new ArrayList<>(List.of(zero));
        ProfilRoulette p = ProfilRoulette.creer("x", "X", r, source, MIN, MAX);
        source.add(new TypeMise("autre", "Autre", Set.of("1"), 36));
        assertEquals(1, p.types().size());
        assertThrows(UnsupportedOperationException.class, () -> p.types().clear());
        assertThrows(UnsupportedOperationException.class, () -> p.type("zero").numeros().add("1"));
    }

    // ---- chargeur ----

    @Test void numerosEnListeEnPlageEtEnNombreSeul() throws Exception {
        YamlConfiguration y = livre();
        y.set("types.liste.nom", "Liste");
        y.set("types.liste.numeros", "1,3,5-7");
        y.set("types.liste.multiplicateur", 7);
        y.set("types.nombre.nom", "Zéro écrit en nombre");
        y.set("types.nombre.numeros", 0);
        y.set("types.nombre.multiplicateur", 36);
        y.set("types.melange.nom", "Rouge avec doublons");
        y.set("types.melange.numeros", "rouge, 1, 3");
        y.set("types.melange.multiplicateur", 2);
        y.set("types.suite.nom", "Zéro puis une plage");
        y.set("types.suite.numeros", "0,1-17");
        y.set("types.suite.multiplicateur", 2);
        y.set("profils.europeenne.types", List.of("liste", "nombre", "melange", "suite"));
        ProfilRoulette p = ChargeurRoulette.charger(y, MIN, MAX).get("europeenne");
        assertEquals(List.of("1", "3", "5", "6", "7"), List.copyOf(p.type("liste").numeros()));
        assertEquals(Set.of("0"), p.type("nombre").numeros());
        assertEquals(p.roue().numeros(Roue.Couleur.ROUGE), p.type("melange").numeros(), "1 et 3 sont déjà rouges : un seul exemplaire chacun");
        assertEquals(18, p.type("suite").numeros().size());
        assertEquals("0", p.type("suite").numeros().iterator().next());
        assertTrue(p.type("suite").numeros().contains("17") && !p.type("suite").numeros().contains("18"));
    }

    @Test void chargeurRefuseUnNumeroInconnu() throws Exception {
        YamlConfiguration plein = livre();
        plein.set("types.zero.numeros", "37");
        nomme(refus(plein), FICHIER, "europeenne", "zero", "37");
        YamlConfiguration plage = livre();
        plage.set("types.passe.numeros", "19-37");
        nomme(refus(plage), FICHIER, "europeenne", "passe", "37");
    }

    @Test void chargeurRefuseUnMultiplicateurNulOuNegatif() throws Exception {
        for (int m : new int[]{0, -2}) {
            YamlConfiguration y = livre();
            y.set("types.rouge.multiplicateur", m);
            ProfilInvalide e = refus(y);
            nomme(e, FICHIER, "europeenne", "rouge", "multiplicateur");
            assertEquals("europeenne", e.profil());
            assertEquals(FICHIER, e.fichier());
        }
    }

    @Test void chargeurRefuseUnRetourHorsDesBornes() throws Exception {
        YamlConfiguration trop = livre();
        trop.set("types.rouge.multiplicateur", 3);
        nomme(refus(trop), FICHIER, "europeenne", "rouge", "97,5");
        YamlConfiguration pasAssez = livre();
        pasAssez.set("types.zero.multiplicateur", 2);
        nomme(refus(pasAssez), FICHIER, "europeenne", "zero", "85");
    }

    @Test void chargeurNommeLeFichierEtLeProfilFautifSeulement() throws Exception {
        YamlConfiguration y = livre();
        y.set("types.folle-rouge.nom", "Rouge généreux");
        y.set("types.folle-rouge.numeros", "rouge");
        y.set("types.folle-rouge.multiplicateur", 3);
        y.set("profils.folle.nom", "Folle");
        y.set("profils.folle.cases", "europeenne");
        y.set("profils.folle.types", List.of("folle-rouge"));
        ProfilInvalide e = refus(y);
        nomme(e, FICHIER, "folle", "folle-rouge", "97,5");
        assertEquals("folle", e.profil());
        assertEquals(FICHIER, e.fichier());
        assertFalse(e.getMessage().contains("europeenne"), "seul le profil fautif est nommé : " + e.getMessage());
    }

    @Test void chargeurRefuseUnTypeOuUneRoueInconnus() throws Exception {
        YamlConfiguration type = livre();
        type.set("profils.europeenne.types", List.of("rouge", "inconnu"));
        nomme(refus(type), FICHIER, "europeenne", "inconnu");
        YamlConfiguration roue = livre();
        roue.set("profils.europeenne.cases", "inconnue");
        nomme(refus(roue), FICHIER, "europeenne", "inconnue");
        YamlConfiguration sansCases = livre();
        sansCases.set("profils.europeenne.cases", null);
        nomme(refus(sansCases), FICHIER, "europeenne", "cases");
        YamlConfiguration sansTypes = livre();
        sansTypes.set("profils.europeenne.types", List.of());
        nomme(refus(sansTypes), FICHIER, "europeenne", "types");
        YamlConfiguration sansNom = livre();
        sansNom.set("profils.europeenne.nom", null);
        nomme(refus(sansNom), FICHIER, "europeenne", "nom");
    }

    @Test void chargeurRefuseUneRoueMalEcrite() throws Exception {
        YamlConfiguration doublon = livre();
        doublon.set("cases.europeenne", "0-36,5");
        nomme(refus(doublon), FICHIER, "europeenne", "« 5 »");
        YamlConfiguration rebours = livre();
        rebours.set("cases.europeenne", "36-0");
        nomme(refus(rebours), FICHIER, "europeenne", "36-0");
        YamlConfiguration mot = livre();
        mot.set("cases.europeenne", "rouge");
        nomme(refus(mot), FICHIER, "europeenne", "rouge");
        YamlConfiguration vide = livre();
        vide.set("cases.europeenne", null);
        nomme(refus(vide), FICHIER, "cases");
    }

    @Test void chargeurRefuseDesNumerosOuUnMultiplicateurMalEcrits() throws Exception {
        for (String mauvais : List.of("1-", "a-b", ",", "1,,2", "01", "1000", "rouge-noir")) {
            YamlConfiguration y = livre();
            y.set("types.rouge.numeros", mauvais);
            nomme(refus(y), FICHIER, "rouge");
        }
        YamlConfiguration decimal = livre();
        decimal.set("types.rouge.multiplicateur", 2.5);
        nomme(refus(decimal), FICHIER, "rouge", "multiplicateur");
        YamlConfiguration texte = livre();
        texte.set("types.rouge.multiplicateur", "beaucoup");
        nomme(refus(texte), FICHIER, "rouge", "multiplicateur");
        YamlConfiguration absent = livre();
        absent.set("types.rouge.multiplicateur", null);
        nomme(refus(absent), FICHIER, "rouge", "multiplicateur");
    }

    @Test void chargeurRefuseDesSectionsAbsentes() throws Exception {
        for (String section : List.of("types", "profils", "cases")) {
            YamlConfiguration y = livre();
            y.set(section, null);
            nomme(refus(y), FICHIER, section);
        }
    }

    @Test void chargeurVerifieAussiUnTypeQueAucunProfilNeNomme() throws Exception {
        YamlConfiguration y = livre();
        y.set("types.orphelin.nom", "Orphelin");
        y.set("types.orphelin.numeros", "1-");
        y.set("types.orphelin.multiplicateur", 2);
        nomme(refus(y), FICHIER, "orphelin");
    }

    // ---- aides ----

    private static ProfilInvalide refus(YamlConfiguration y) {
        return assertThrows(ProfilInvalide.class, () -> ChargeurRoulette.charger(y, MIN, MAX));
    }

    private static void nomme(ProfilInvalide e, String... textes) {
        for (String texte : textes) {
            assertTrue(e.getMessage().contains(texte), "« " + texte + " » absent de : " + e.getMessage());
        }
    }

    private static YamlConfiguration jar(String ressource) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.load(new InputStreamReader(ProfilRouletteTest.class.getResourceAsStream(ressource), StandardCharsets.UTF_8));
        return y;
    }

    static YamlConfiguration livre() throws Exception {
        return jar("/jeux/roulette.yml");
    }
}
