package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.Settings;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SonsTest {

    static YamlConfiguration livre() throws Exception {
        YamlConfiguration c = new YamlConfiguration();
        c.load(new InputStreamReader(SonsTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        return c;
    }

    static Settings settings() throws Exception {
        return Settings.lire(livre());
    }

    @Test void unSonConnuSeJoueAuJoueurAvecSonVolumeEtSaHauteur() throws Exception {
        List<String> inconnus = new ArrayList<>();
        FauxJoueur j = new FauxJoueur();
        Settings s = settings();
        Sons sons = new Sons(() -> s, (nom, cle) -> inconnus.add(nom + "=" + cle), j::lecture);
        sons.jouer(j.joueur, "refus");
        sons.jouer(j.joueur, "clic");
        assertEquals(List.of(new FauxJoueur.Entendu("ENTITY_VILLAGER_NO", 0.6f, 1.0f),
                new FauxJoueur.Entendu("ui.button.click", 0.25f, 1.0f)), j.sons);
        assertTrue(inconnus.isEmpty());
    }

    /** Un nom que Minecraft ne connaît pas reste muet et n'est signalé qu'une fois, quel que soit le nombre de sons. */
    @Test void unNomInconnuResteMuetEtNEstSignaleQuUneFois() throws Exception {
        List<String> inconnus = new ArrayList<>();
        FauxJoueur j = new FauxJoueur();
        Settings s = settings();
        Function<String, Sons.Lecture> resolution = cle -> {
            if (cle.equals("ENTITY_VILLAGER_NO")) {
                throw new IllegalArgumentException("inconnu");
            }
            return cle.equals("ui.button.click") ? null : j.lecture(cle);
        };
        Sons sons = new Sons(() -> s, (nom, cle) -> inconnus.add(nom + "=" + cle), resolution);
        for (int i = 0; i < 3; i++) {
            sons.jouer(j.joueur, "refus");
            sons.jouer(j.joueur, "clic");
        }
        sons.jouer(j.joueur, "validation");
        assertEquals(List.of("refus=ENTITY_VILLAGER_NO", "clic=ui.button.click"), inconnus);
        assertEquals(List.of(new FauxJoueur.Entendu("entity.experience_orb.pickup", 0.35f, 1.2f)), j.sons,
                "seule la validation, connue, est jouée");
    }

    @Test void uneCategorieNonEcriteNeJoueRienEtNeSignaleRien() throws Exception {
        List<String> inconnus = new ArrayList<>();
        FauxJoueur j = new FauxJoueur();
        Settings s = settings();
        Sons sons = new Sons(() -> s, (nom, cle) -> inconnus.add(nom), j::lecture);
        sons.jouer(j.joueur, "n-existe-pas");
        assertTrue(j.sons.isEmpty());
        assertTrue(inconnus.isEmpty());
    }

    /** Un son ne casse jamais ce qui le demande : configuration en panne, console en panne, lecture qui lève. */
    @Test void unSonNeLevePasMeme() throws Exception {
        Settings s = settings();
        FauxJoueur j = new FauxJoueur();
        assertDoesNotThrow(() -> new Sons(() -> {
            throw new IllegalStateException("configuration absente");
        }, (nom, cle) -> { }, j::lecture).jouer(j.joueur, "clic"));
        assertDoesNotThrow(() -> new Sons(() -> s, (nom, cle) -> {
            throw new IllegalStateException("console en panne");
        }, cle -> null).jouer(j.joueur, "clic"));
        assertDoesNotThrow(() -> new Sons(() -> s, (nom, cle) -> { }, cle -> (joueur, lieu, volume, hauteur) -> {
            throw new IllegalStateException("joueur parti");
        }).jouer(j.joueur, "clic"));
        assertDoesNotThrow(() -> new Sons(() -> s, (nom, cle) -> { }, j::lecture).jouer(null, "clic"));
        assertTrue(j.sons.isEmpty());
    }

    /** Un rechargement qui change le nom d'un son est pris tout de suite (la configuration est relue à chaque son). */
    @Test void unRechargementChangeLeSonTout() throws Exception {
        Settings avant = settings();
        YamlConfiguration c = livre();
        c.set("sons.clic", "BLOCK_LEVER_CLICK;1;1");
        Settings apres = Settings.lire(c);
        Settings[] courante = {avant};
        FauxJoueur j = new FauxJoueur();
        Sons sons = new Sons(() -> courante[0], (nom, cle) -> { }, j::lecture);
        sons.jouer(j.joueur, "clic");
        courante[0] = apres;
        sons.jouer(j.joueur, "clic");
        assertEquals(List.of(new FauxJoueur.Entendu("ui.button.click", 0.25f, 1.0f),
                new FauxJoueur.Entendu("BLOCK_LEVER_CLICK", 1f, 1f)), j.sons);
    }
}
