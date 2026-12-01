package org.Cry_Legende.sHCasino;

import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Jeu;
import org.Cry_Legende.sHCasino.machines.Jeux;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Le retrait d'une machine (cassée, île supprimée) appelle le jeu gardé sur la machine, pas celui que modeles.yml nomme
 * ce jour-là : un modèle retiré ou renommé par l'équipe ne fait plus sauter le remboursement des jetons (phase 2, Minor 4).
 */
class RetraitTest {

    static final UUID ILE = new UUID(1, 1);

    static Jeu jeu(String id) {
        return jeu(id, machine -> { });
    }

    static Jeu jeu(String id, Consumer<Machine> retrait) {
        return new Jeu() {
            public String id() { return id; }
            public void clic(Player joueur, Machine machine, Modele modele) { }
            public void retrait(Machine machine) { retrait.accept(machine); }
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

    /** Un jeu qui lève en oubliant sa machine n'empêche pas un autre de rendre ses jetons ; la panne est dite une fois. */
    @Test
    void unJeuQuiLeveNEmpechePasLesAutres() {
        List<Machine> rendues = new ArrayList<>();
        Jeux deux = new Jeux();
        deux.enregistrer(jeu("casse", machine -> { throw new IllegalStateException("panne du jeu"); }));
        deux.enregistrer(jeu(Modeles.ROULETTE, rendues::add));
        List<String> journal = new ArrayList<>();
        Machine table = table(null);
        SHCasino.retraitGarde(table, () -> { }, () -> { }, deux, (ligne, e) -> journal.add(ligne + " / " + e.getMessage()));
        assertEquals(List.of(table), rendues);
        assertEquals(1, journal.size(), journal.toString());
        assertTrue(journal.get(0).contains("casse") && journal.get(0).contains("panne du jeu") && journal.get(0).contains("9"),
                journal.get(0));
    }

    /** L'affichage et les confirmations qui lèvent n'empêchent pas le jeu de rendre ses jetons (le rendu ne bloque jamais un jeu). */
    @Test
    void lAffichageQuiLeveNEmpechePasLeRemboursement() {
        List<Machine> rendues = new ArrayList<>();
        Jeux un = new Jeux();
        un.enregistrer(jeu(Modeles.ROULETTE, rendues::add));
        List<String> journal = new ArrayList<>();
        Machine table = table(Modeles.ROULETTE);
        SHCasino.retraitGarde(table, () -> { throw new IllegalStateException("paquets"); },
                () -> { throw new NoClassDefFoundError("Confirmations"); }, un, (ligne, e) -> journal.add(ligne));
        assertEquals(List.of(table), rendues);
        assertEquals(2, journal.size(), journal.toString());
    }
}
