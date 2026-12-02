package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.ile.Role;
import org.Cry_Legende.sHCasino.jeux.roulette.ChargeurRoulette;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Jeu;
import org.Cry_Legende.sHCasino.machines.Jeux;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Où va un clic sur une Cascade : le jeu est celui des modèles livrés, et nul ne joue depuis sa propre île. */
class RoutageCascadeTest {

    static YamlConfiguration livre(String nom) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.load(new InputStreamReader(RoutageCascadeTest.class.getResourceAsStream("/" + nom), StandardCharsets.UTF_8));
        return y;
    }

    static Map<String, Modele> modeles() throws Exception {
        return Modeles.charger(livre(Modeles.FICHIER), ChargeurRoulette.charger(livre(ChargeurRoulette.FICHIER), new BigDecimal("85"),
                new BigDecimal("97.5")));
    }

    static Machine machine(String modele, String jeu) {
        return new Machine(1, new CleBloc("w", 0, 64, 0), modele, new UUID(1, 1), true, 500_000, "normale", null,
                Machine.RecordGain.AUCUN, 0L, jeu);
    }

    /** Un jeu qui ne fait rien : seul compte l'identifiant sous lequel il se déclare. */
    static Jeu jeu(String id) {
        return new Jeu() {
            public String id() { return id; }
            public void clic(Player joueur, Machine machine, Modele modele) { }
            public void retrait(Machine machine) { }
        };
    }

    /** Les deux modèles livrés portent le jeu que JeuCascade déclare : c'est ce qui les relie, une machine posée est jouée. */
    @Test void lesDeuxModelesLivresTrouventLeJeuDeLaCascade() throws Exception {
        assertEquals(Modeles.CASCADE, new JeuCascade(null).id());
        Jeux jeux = new Jeux();
        jeux.enregistrer(jeu(new JeuCascade(null).id()));
        for (String id : new String[]{"casino_cascade_a", "casino_cascade_b"}) {
            Modele modele = modeles().get(id);
            assertEquals(Modeles.CASCADE, modele.jeu());
            assertTrue(jeux.du(machine(id, modele.jeu()), modele.jeu()).isPresent(), id);
            assertTrue(jeux.du(machine(id, null), modele.jeu()).isPresent(), "une machine qui ne connaît pas son jeu prend celui du modèle");
        }
        assertFalse(jeux.du(machine("casino_machine_classique", Modeles.MACHINE_A_SOUS), Modeles.MACHINE_A_SOUS).isPresent());
    }

    @Test void leVisiteurJoueLeMembreEtLePropreProprietaireNeJouentPas() {
        assertEquals(Routage.Action.JOUER, Routage.decider(new Routage.Situation(true, true, Role.VISITEUR, true, true, false, false)));
        assertEquals(Routage.Action.FICHE_GAINS, Routage.decider(new Routage.Situation(true, true, Role.VISITEUR, true, true, true, false)),
                "accroupi : la fiche des gains, les neuf multiplicateurs et leur chance");
        assertEquals(Routage.Action.REFUS_MEMBRE, Routage.decider(new Routage.Situation(true, true, Role.MEMBRE, true, true, false, false)));
        assertEquals(Routage.Action.MENU_PROPRIETAIRE, Routage.decider(new Routage.Situation(true, true, Role.GESTIONNAIRE, true, true, false, false)));
        assertEquals(Routage.Action.DECORATION, Routage.decider(new Routage.Situation(true, true, Role.VISITEUR, false, true, false, false)),
                "fermée : une décoration");
    }

    @Test void lesMembresNeJouentJamaisALaCascadeMemeQuandIlsJouentAuPileOuFace() throws Exception {
        YamlConfiguration config = livre("config.yml");
        config.set("pile-ou-face.membres-jouent", true);
        Settings s = Settings.lire(config);
        assertTrue(Aiguillage.membresJouent(modeles().get("casino_pile_ou_face"), s));
        assertFalse(Aiguillage.membresJouent(modeles().get("casino_cascade_a"), s));
        assertFalse(Aiguillage.membresJouent(modeles().get("casino_cascade_b"), s));
        assertFalse(Aiguillage.membresJouent(modeles().get("casino_machine_classique"), s));
        assertFalse(Aiguillage.membresJouent(null, s));
    }
}
