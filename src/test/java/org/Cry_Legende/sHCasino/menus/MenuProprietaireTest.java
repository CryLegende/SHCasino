package org.Cry_Legende.sHCasino.menus;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MenuProprietaireTest {

    private static String plat(net.kyori.adventure.text.Component texte) {
        return PlainTextComponentSerializer.plainText().serialize(texte);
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
}
