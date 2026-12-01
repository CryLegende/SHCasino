package org.Cry_Legende.sHCasino;

import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Jeu;
import org.Cry_Legende.sHCasino.machines.Jeux;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le retrait d'une machine (cassée, île supprimée) appelle le jeu gardé sur la machine, pas celui que modeles.yml nomme
 * ce jour-là : un modèle retiré ou renommé par l'équipe ne fait plus sauter le remboursement des jetons (phase 2, Minor 4).
 */
class RetraitTest {

    static final UUID ILE = new UUID(1, 1);

    static Jeu jeu(String id) {
        return new Jeu() {
            public String id() { return id; }
            public void clic(Player joueur, Machine machine, Modele modele) { }
            public void retrait(Machine machine) { }
        };
    }

    /** Une table de roulette posée ; son modèle n'est dans aucun modeles.yml ici. */
    static Machine table(String jeu) {
        return new Machine(9, new CleBloc("superiorworld", 0, 64, 0), "casino_table_roulette", ILE, true, 500_000, "europeenne",
                null, Machine.RecordGain.AUCUN, 0L, jeu);
    }

    final Jeu sous = jeu(Modeles.MACHINE_A_SOUS);
    final Jeu roulette = jeu(Modeles.ROULETTE);
    final Jeux jeux = new Jeux();

    RetraitTest() {
        jeux.enregistrer(sous);
        jeux.enregistrer(roulette);
    }

    @Test
    void unModeleRetireNEmpechePasLeRetraitDuJeu() {
        assertEquals(List.of(roulette), List.copyOf(SHCasino.jeuxDuRetrait(table(Modeles.ROULETTE), jeux)));
    }

    /** Une machine qui ne connaît pas son jeu passe par tous : chacun ignore une machine qu'il ne fait pas tourner. */
    @Test
    void unJeuInconnuAppelleTousLesJeux() {
        assertEquals(Set.of(sous, roulette), Set.copyOf(SHCasino.jeuxDuRetrait(table(null), jeux)));
        assertEquals(2, SHCasino.jeuxDuRetrait(table(null), jeux).size(), "chaque jeu une seule fois");
    }

    @Test
    void unJeuSansMoteurNAppellePersonne() {
        assertTrue(SHCasino.jeuxDuRetrait(table("duel"), jeux).isEmpty());
    }
}
