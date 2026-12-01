package org.Cry_Legende.sHCasino;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** #35 : le détail d'un rechargement refusé n'est jamais absent (il part dans messages.yml par Map.of, qui refuse null). */
class RechargementTest {

    @Test
    void leDetailDUneErreurSansMessageEstSonNom() {
        assertEquals("java.lang.NullPointerException", SHCasino.detail(new NullPointerException()));
        assertEquals("config.yml illisible", SHCasino.detail(new IllegalArgumentException("config.yml illisible")));
    }
}
