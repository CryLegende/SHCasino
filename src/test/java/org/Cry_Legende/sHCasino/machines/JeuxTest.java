package org.Cry_Legende.sHCasino.machines;

import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JeuxTest {
    static Jeu jeu(String id) {
        return new Jeu() {
            public String id() { return id; }
            public void clic(Player joueur, Machine machine, Modele modele) { }
            public void retrait(Machine machine) { }
        };
    }

    @Test
    void enregistrerPuisRetrouver() {
        Jeux jeux = new Jeux();
        Jeu sous = jeu(Modeles.MACHINE_A_SOUS);
        jeux.enregistrer(sous);
        assertSame(sous, jeux.de(Modeles.MACHINE_A_SOUS).orElseThrow());
        assertTrue(jeux.de(Modeles.ROULETTE).isEmpty(), "un jeu sans moteur : ses machines restent des décorations");
    }

    @Test
    void deuxJeuxDuMemeNomSontRefuses() {
        Jeux jeux = new Jeux();
        jeux.enregistrer(jeu("roulette"));
        assertThrows(IllegalArgumentException.class, () -> jeux.enregistrer(jeu("roulette")));
    }

    @Test
    void unJeuDePlusSAjouteSansToucherAuxAutres() {
        Jeux jeux = new Jeux();
        Jeu sous = jeu(Modeles.MACHINE_A_SOUS);
        Jeu roulette = jeu(Modeles.ROULETTE);
        Jeu duel = jeu("duel");
        jeux.enregistrer(sous);
        jeux.enregistrer(roulette);
        jeux.enregistrer(duel);
        assertSame(duel, jeux.de("duel").orElseThrow());
        assertEquals(3, jeux.tous().size());
        assertTrue(List.copyOf(jeux.tous()).containsAll(List.of(sous, roulette, duel)));
    }

    @Test
    void unJeuSansIdentifiantEstRefuse() {
        Jeux jeux = new Jeux();
        assertThrows(IllegalArgumentException.class, () -> jeux.enregistrer(jeu("")));
        assertThrows(IllegalArgumentException.class, () -> jeux.enregistrer(jeu(null)));
    }
}
