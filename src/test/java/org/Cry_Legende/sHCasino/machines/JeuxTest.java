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

    /**
     * La même instance du plugin arrêtée puis rallumée réenregistre ses jeux : vidés à l'arrêt, ils se réenregistrent sans
     * lever, et le jeu en place est le nouveau.
     */
    @Test
    void desJeuxVidesSeReenregistrent() {
        Jeux jeux = new Jeux();
        jeux.enregistrer(jeu(Modeles.MACHINE_A_SOUS));
        jeux.vider();
        assertTrue(jeux.tous().isEmpty());
        assertTrue(jeux.de(Modeles.MACHINE_A_SOUS).isEmpty(), "plugin arrêté : plus de moteur");
        Jeu nouveau = jeu(Modeles.MACHINE_A_SOUS);
        jeux.enregistrer(nouveau);
        assertSame(nouveau, jeux.de(Modeles.MACHINE_A_SOUS).orElseThrow());
        assertThrows(IllegalArgumentException.class, () -> jeux.enregistrer(jeu(Modeles.MACHINE_A_SOUS)),
                "deux fois dans la même vie du plugin reste refusé");
    }

    @Test
    void unJeuSansIdentifiantEstRefuse() {
        Jeux jeux = new Jeux();
        assertThrows(IllegalArgumentException.class, () -> jeux.enregistrer(jeu("")));
        assertThrows(IllegalArgumentException.class, () -> jeux.enregistrer(jeu(null)));
    }

    /**
     * Un clic joue le jeu gardé sur la machine, le même que son retrait : un modèle dont l'équipe change le jeu à chaud ne
     * sépare pas la partie du remboursement. Le jeu du modèle ne sert qu'à une machine qui ne connaît pas le sien.
     */
    @Test
    void unClicJoueLeJeuGardeSurLaMachine() {
        Jeux jeux = new Jeux();
        Jeu sous = jeu(Modeles.MACHINE_A_SOUS);
        Jeu roulette = jeu(Modeles.ROULETTE);
        jeux.enregistrer(sous);
        jeux.enregistrer(roulette);
        assertSame(roulette, jeux.du(machine(Modeles.ROULETTE), Modeles.MACHINE_A_SOUS).orElseThrow());
        assertSame(sous, jeux.du(machine(null), Modeles.MACHINE_A_SOUS).orElseThrow());
        assertTrue(jeux.du(machine(null), null).isEmpty());
        assertTrue(jeux.du(machine("duel"), Modeles.ROULETTE).isEmpty(), "un jeu gardé sans moteur reste une décoration");
    }

    static Machine machine(String jeu) {
        return new Machine(4, new CleBloc("superiorworld", 4, 64, 0), "casino_table_roulette", new java.util.UUID(1, 1), true,
                500_000, "europeenne", null, Machine.RecordGain.AUCUN, 0L, jeu);
    }
}
