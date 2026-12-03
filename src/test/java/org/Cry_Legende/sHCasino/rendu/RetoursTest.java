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

    private record Fixture(Retours retours, FauxJoueur joueur, long[] ms) {
    }

    private static Fixture fixture(File dossier) throws Exception {
        Messages messages = messages(dossier);
        Settings settings = SonsTest.settings();
        FauxJoueur joueur = new FauxJoueur();
        Sons sons = new Sons(() -> settings, (nom, cle) -> { }, joueur::lecture);
        long[] ms = {10_000};
        return new Fixture(new Retours(() -> messages, sons, () -> ms[0], settings::refusIntervalleMs), joueur, ms);
    }

    @Test void unSousTitreMontreLeTexteSousLeViseurSansTitreNiSon(@TempDir File dossier) throws Exception {
        Fixture f = fixture(dossier);
        f.retours().sousTitre(f.joueur().joueur, "refus.a-confirmer", Map.of("mise", "5 000"));
        assertEquals(1, f.joueur().titres.size());
        Title titre = f.joueur().titres.get(0);
        assertEquals("", PlainTextComponentSerializer.plainText().serialize(titre.title()));
        assertEquals("Cliquez encore pour miser 5 000", texte(titre));
        assertTrue(f.joueur().sons.isEmpty());
    }

    @Test void unRefusMontreSaRaisonEtJoueLeSonRefus(@TempDir File dossier) throws Exception {
        Fixture f = fixture(dossier);
        f.retours().refus(f.joueur().joueur, Refus.SOLDE, Map.of("mise", "5 000"));
        assertEquals("Il vous faut 5 000 Monnaie pour jouer", texte(f.joueur().titres.get(0)));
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

    /**
     * Un clic droit maintenu par un membre (un clic tous les 4 ticks) ne rejoue pas le texte et le son du refus à chaque
     * clic : une fois par intervalle livré (1,5 s).
     */
    @Test void unMemeRefusNeSeRemontreQuApresLIntervalle(@TempDir File dossier) throws Exception {
        Fixture f = fixture(dossier);
        assertEquals(1500, SonsTest.settings().refusIntervalleMs());
        for (int i = 0; i < 10; i++) {
            f.retours().refus(f.joueur().joueur, Refus.MEMBRE, Map.of());
            f.ms()[0] += 200;
        }
        // clics à 0, 200 … 1 800 ms : montré à 0 et à 1 600 ms
        assertEquals(2, f.joueur().titres.size());
        assertEquals(2, f.joueur().sons.size());
    }

    /** Un autre refus se montre tout de suite : c'est une autre raison, le joueur doit la lire. */
    @Test void unAutreRefusSeMontreToutDeSuite(@TempDir File dossier) throws Exception {
        Fixture f = fixture(dossier);
        f.retours().refus(f.joueur().joueur, Refus.A_CONFIRMER, Map.of("mise", "5 000"));
        f.ms()[0] += 100;
        f.retours().refus(f.joueur().joueur, Refus.TOUR_EN_COURS, Map.of());
        assertEquals(2, f.joueur().titres.size());
        assertEquals("Tour en cours", texte(f.joueur().titres.get(1)));
    }

    /** Un joueur qui revient après son départ revoit tout de suite le refus. */
    @Test void leDepartOublieLeDernierRefus(@TempDir File dossier) throws Exception {
        Fixture f = fixture(dossier);
        f.retours().refus(f.joueur().joueur, Refus.CAISSE, Map.of());
        f.retours().oublier(f.joueur().id);
        f.retours().refus(f.joueur().joueur, Refus.CAISSE, Map.of());
        assertEquals(2, f.joueur().titres.size());
    }

    /** Un avertissement qui n'est pas un refus de partie suit la même règle, avec le son « refus ». */
    @Test void unAvertissementSuitLaMemeRegle(@TempDir File dossier) throws Exception {
        Fixture f = fixture(dossier);
        f.retours().avertir(f.joueur().joueur, "sous-titres.plus-gestionnaire", Map.of());
        f.retours().avertir(f.joueur().joueur, "sous-titres.plus-gestionnaire", Map.of());
        assertEquals(1, f.joueur().titres.size());
        assertEquals(List.of("ENTITY_VILLAGER_NO"), f.joueur().sons.stream().map(FauxJoueur.Entendu::son).toList());
    }

    /**
     * Un refus, puis un avertissement du pont (« Attendez la fin de la partie »), puis le même refus dans l'intervalle : le
     * deuxième refus se montre, car l'écran dit autre chose depuis. Le pont montre ses textes par {@code avertir}, qui note
     * ce que le joueur lit, comme les refus.
     */
    @Test void unRefusApresUnAvertissementDuPontSeMontreDeNouveau(@TempDir File dossier) throws Exception {
        Fixture f = fixture(dossier);
        f.retours().refus(f.joueur().joueur, Refus.CAISSE, Map.of());
        f.ms()[0] += 100;
        f.retours().avertir(f.joueur().joueur, "sous-titres.casse-en-cours", Map.of());
        f.ms()[0] += 100;
        f.retours().refus(f.joueur().joueur, Refus.CAISSE, Map.of());
        assertEquals(3, f.joueur().titres.size());
        assertEquals("Attendez la fin de la partie", texte(f.joueur().titres.get(1)));
        assertEquals("Caisse vide, la machine ne peut plus payer", texte(f.joueur().titres.get(2)));
    }

    /**
     * Même raison, autre mise, 100 ms plus tard : c'est un autre texte, il se montre (le joueur doit lire la mise du moment,
     * par exemple quand le propriétaire vient de la changer ou d'une machine à l'autre).
     */
    @Test void laMemeRaisonAvecUneAutreMiseSeMontre(@TempDir File dossier) throws Exception {
        Fixture f = fixture(dossier);
        f.retours().refus(f.joueur().joueur, Refus.SOLDE, Map.of("mise", "5 000"));
        f.ms()[0] += 100;
        f.retours().refus(f.joueur().joueur, Refus.SOLDE, Map.of("mise", "25 000"));
        assertEquals(2, f.joueur().titres.size());
        assertEquals("Il vous faut 25 000 Monnaie pour jouer", texte(f.joueur().titres.get(1)));
        f.ms()[0] += 100;
        f.retours().refus(f.joueur().joueur, Refus.SOLDE, Map.of("mise", "25 000"));
        assertEquals(2, f.joueur().titres.size(), "le même texte, encore à l'écran, ne se remontre pas");
    }

    /**
     * La mise à confirmer se montre toujours, même texte compris : deux machines à la même mise, 100 ms d'écart, ou une
     * machine à 5 000 puis une à 25 000 ; chaque fois avec le son « clic ».
     */
    @Test void laMiseAConfirmerSeMontreToujoursDUneMachineALAutre(@TempDir File dossier) throws Exception {
        Fixture f = fixture(dossier);
        f.retours().refus(f.joueur().joueur, Refus.A_CONFIRMER, Map.of("mise", "5 000"));   // machine A
        f.ms()[0] += 100;
        f.retours().refus(f.joueur().joueur, Refus.A_CONFIRMER, Map.of("mise", "5 000"));   // machine B, même mise
        f.ms()[0] += 100;
        f.retours().refus(f.joueur().joueur, Refus.A_CONFIRMER, Map.of("mise", "25 000"));  // machine C
        assertEquals(3, f.joueur().titres.size());
        assertEquals("Cliquez encore pour miser 25 000", texte(f.joueur().titres.get(2)));
        assertEquals(List.of("ui.button.click", "ui.button.click", "ui.button.click"),
                f.joueur().sons.stream().map(FauxJoueur.Entendu::son).toList());
    }

    /**
     * Le résultat d'une partie se lit plus longtemps qu'un refus (0 / 2,5 s / 0,5 s), titre et ligne tels qu'on les donne ;
     * il ne joue aucun son (le jeu joue celui du résultat).
     */
    @Test void unResultatResteAffichePlusLongtempsQuUnRefus(@TempDir File dossier) throws Exception {
        Fixture f = fixture(dossier);
        f.retours().resultat(f.joueur().joueur, net.kyori.adventure.text.Component.text("Gagné"),
                net.kyori.adventure.text.Component.text("Diamant Diamant Diamant • ×5 • +25 000 Monnaie (/money)"));
        assertEquals(1, f.joueur().titres.size());
        Title titre = f.joueur().titres.get(0);
        assertEquals("Gagné", PlainTextComponentSerializer.plainText().serialize(titre.title()));
        assertEquals("Diamant Diamant Diamant • ×5 • +25 000 Monnaie (/money)", texte(titre));
        assertEquals(java.time.Duration.ZERO, titre.times().fadeIn());
        assertEquals(java.time.Duration.ofMillis(2500), titre.times().stay());
        assertEquals(java.time.Duration.ofMillis(500), titre.times().fadeOut());
        assertTrue(f.joueur().sons.isEmpty());
    }

    /** Le résultat a remplacé le refus à l'écran : le même refus, juste après, se montre de nouveau. */
    @Test void unRefusApresUnResultatSeMontreDeNouveau(@TempDir File dossier) throws Exception {
        Fixture f = fixture(dossier);
        f.retours().refus(f.joueur().joueur, Refus.TOUR_EN_COURS, Map.of());
        f.ms()[0] += 300;
        f.retours().resultat(f.joueur().joueur, net.kyori.adventure.text.Component.empty(),
                net.kyori.adventure.text.Component.text("Charbon Diamant Charbon • perdu"));
        f.ms()[0] += 300;
        f.retours().refus(f.joueur().joueur, Refus.TOUR_EN_COURS, Map.of());
        assertEquals(3, f.joueur().titres.size());
        assertEquals("Tour en cours", texte(f.joueur().titres.get(2)));
    }

    /** Deux textes pareils donnent la même clé de comparaison, quel que soit l'ordre des valeurs ; deux textes différents non. */
    @Test void leTexteComparéTientCompteDesValeurs() {
        assertEquals(Retours.texte("refus.solde", Map.of("mise", "5 000", "x", "1")),
                Retours.texte("refus.solde", new java.util.LinkedHashMap<>(java.util.Map.of("x", "1", "mise", "5 000"))));
        org.junit.jupiter.api.Assertions.assertNotEquals(Retours.texte("refus.solde", Map.of("mise", "5 000")),
                Retours.texte("refus.solde", Map.of("mise", "25 000")));
        org.junit.jupiter.api.Assertions.assertNotEquals(Retours.texte("refus.solde", Map.of()), Retours.texte("refus.caisse", Map.of()));
    }
}
