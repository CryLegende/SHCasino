package org.Cry_Legende.sHCasino.menus;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.jeux.roulette.ChargeurRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.Cry_Legende.sHCasino.rendu.Etiquette;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MenuProprietaireTest {

    private static final UUID ILE = new UUID(1, 1);

    private static String plat(net.kyori.adventure.text.Component texte) {
        return PlainTextComponentSerializer.plainText().serialize(texte);
    }

    private static Messages messages(File dossier, String contenuServeur) throws Exception {
        File fichier = new File(dossier, "messages.yml");
        Files.writeString(fichier.toPath(), contenuServeur, StandardCharsets.UTF_8);
        try (InputStream copie = MenuProprietaireTest.class.getResourceAsStream("/messages.yml")) {
            return Messages.charger(fichier, copie);
        }
    }

    /** Ce qu'un joueur a tapé se montre tel quel, et pas plus long qu'un champ de la fenêtre (un paquet trafiqué peut l'être). */
    @Test void unTexteTapeSeMontreTelQuelEtCoupe() {
        assertEquals("&k&l12abc", plat(MenuProprietaire.saisie("&k&l12abc")));
        assertEquals("a".repeat(24) + "…", plat(MenuProprietaire.saisie("a".repeat(300))));
        assertEquals("a".repeat(24), plat(MenuProprietaire.saisie("a".repeat(24))));
    }

    /** Un nom donné par un joueur ne colore pas le titre du menu ; un « & » qui n'est pas un code reste. */
    @Test void unNomDonneSePrendSansSesCodes() {
        assertEquals("Ma machine", MenuProprietaire.sansCodes("&aMa &lmachine"));
        assertEquals("Ma machine", MenuProprietaire.sansCodes("§kMa machine&#12ab34"));
        assertEquals("Ma machine", MenuProprietaire.sansCodes("&&aaMa machine"));
        assertEquals("Pile & Face", MenuProprietaire.sansCodes("Pile & Face"));
    }

    /**
     * Le bouton de la caisse dit ce qu'elle doit avoir pour que la machine joue à sa mise, et rougit exactement là où les
     * visiteurs lisent « Caisse vide » sur l'étiquette : au seuil elle joue, un centime dessous non, sans caisse non plus.
     */
    @Test void laCouvertureRougitAuMemeSeuilQueLEtiquette(@TempDir File dossier) throws Exception {
        Messages messages = messages(dossier, "{}\n");
        long mise = 500_000;
        int max = 500;
        long seuil = Etiquette.couverture(mise, max);
        Caisse pile = new Caisse(ILE, seuil), juste = new Caisse(ILE, seuil - 1);

        Component assez = MenuProprietaire.couverture(messages, pile, mise, max);
        assertEquals("Il faut 25 000 en caisse pour une mise de 5 000", plat(assez));
        assertTrue(Etiquette.couverte(pile, mise, max));
        assertFalse(rouge(assez), "au seuil, la machine joue : pas de rouge");

        Component manque = MenuProprietaire.couverture(messages, juste, mise, max);
        assertEquals("Il faut 25 000 en caisse pour une mise de 5 000", plat(manque));
        assertFalse(Etiquette.couverte(juste, mise, max));
        assertTrue(rouge(manque), "un centime dessous : rouge, comme « Caisse vide »");

        assertTrue(rouge(MenuProprietaire.couverture(messages, null, mise, max)), "une île sans caisse : rouge");
        assertTrue(plat(MenuProprietaire.couverture(messages, pile, 100_000_000, 1_000)).startsWith("Il faut 10 000 000 en caisse"),
                "les milliers groupés par une espace");
    }

    /** Une ligne que le staff a vidée ne s'affiche pas. */
    @Test void uneCouvertureVideeNeSAffichePas(@TempDir File dossier) throws Exception {
        Messages messages = messages(dossier, "menus:\n  proprietaire:\n    caisse:\n      couverture: \"\"\n");
        assertNull(MenuProprietaire.couverture(messages, new Caisse(ILE, 2_500_000), 500_000, 500));
        assertTrue(rouge(MenuProprietaire.couverture(messages, new Caisse(ILE, 0), 500_000, 500)));
    }

    /**
     * Pour une roulette : ce que la caisse doit avoir de disponible pour un jeton sur le type qui paie le plus (le zéro, ×36),
     * en rouge un centime dessous, comme un jeton refusé faute de caisse.
     */
    @Test void laCouvertureDeLaRouletteDitLeTypeQuiPaieLePlus(@TempDir File dossier) throws Exception {
        Messages messages = messages(dossier, "{}\n");
        YamlConfiguration jeu = new YamlConfiguration();
        jeu.load(new InputStreamReader(MenuProprietaireTest.class.getResourceAsStream("/" + ChargeurRoulette.FICHIER), StandardCharsets.UTF_8));
        ProfilRoulette europeenne = ChargeurRoulette.charger(jeu, new BigDecimal("85"), new BigDecimal("97.5")).get("europeenne");
        long jeton = 500_000;

        Component assez = MenuProprietaire.couvertureRoulette(messages, new Caisse(ILE, 36 * jeton), jeton, europeenne);
        assertEquals("Il faut 180 000 en caisse pour un jeton sur Zéro", plat(assez));
        assertFalse(rouge(assez), "au seuil, le jeton passe");

        Component manque = MenuProprietaire.couvertureRoulette(messages, new Caisse(ILE, 36 * jeton - 1), jeton, europeenne);
        assertEquals("Il faut 180 000 en caisse pour un jeton sur Zéro", plat(manque));
        assertTrue(rouge(manque), "un centime dessous : rouge");
        assertTrue(rouge(MenuProprietaire.couvertureRoulette(messages, null, jeton, europeenne)), "une île sans caisse : rouge");
    }

    private static boolean rouge(Component texte) {
        return LegacyComponentSerializer.legacyAmpersand().serialize(texte).startsWith("&c");
    }
}
