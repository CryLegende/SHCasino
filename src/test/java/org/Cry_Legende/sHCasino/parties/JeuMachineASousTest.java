package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.Cry_Legende.sHCasino.jeux.sous.ProfilSous;
import org.Cry_Legende.sHCasino.jeux.sous.ResultatSous;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.machines.Registre;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JeuMachineASousTest {

    static ProfilSous classique() throws ProfilInvalide {
        return ServicePartiesTest.classique();
    }

    @Test void unProfilDisparuDuFichierPrendCeluiParDefaut() throws Exception {
        ProfilSous c = classique();
        Map<String, ProfilSous> profils = Map.of("classique", c);
        assertSame(c, JeuMachineASous.profil(profils, "prudente", "classique"));
        assertSame(c, JeuMachineASous.profil(profils, "classique", "classique"));
    }

    /** Sans le profil de la machine ni celui par défaut (impossible avec une configuration chargée) : aucun profil, pas d'erreur. */
    @Test void sansAucunProfilIlNYEnAPas() throws Exception {
        assertNull(JeuMachineASous.profil(Map.of("classique", classique()), "prudente", "absente"));
    }

    @Test void lesSymbolesSAffichentParLeurNom() throws Exception {
        ProfilSous c = classique();
        assertEquals("Charbon Fer Étoile du Nether", JeuMachineASous.symboles(c, c.tirer(Tirage.suite(0, 40, 99))));
    }

    @Test void leMultiplicateurSEcritALaFrancaise() {
        assertEquals("1,5", JeuMachineASous.multiplicateur(150));
        assertEquals("5", JeuMachineASous.multiplicateur(500));
    }

    /** La partie finit quand le dernier rouleau est posé, ou à la fin de l'animation du modèle si elle dure plus (R30). */
    @Test void laFinAttendLeDernierRouleau() {
        Settings.Rouleaux rythme = new Settings.Rouleaux(0.02, 0.9, 2, List.of(30, 40, 50), 12, 3, 0.15);
        Modele court = new Modele("casino_machine_classique", Modeles.MACHINE_A_SOUS, "partie", 28, 2.4, List.of(), null, null);
        Modele lent = new Modele("casino_machine_lente", Modeles.MACHINE_A_SOUS, "partie", 80, 2.4, List.of(), null, null);
        ResultatSous perdu = new ResultatSous(new int[]{0, 1, 0}, 0, "rien");
        ResultatSous suspense = new ResultatSous(new int[]{1, 1, 0}, 200, "deux:diamant");
        assertEquals(53, JeuMachineASous.duree(court, perdu, rythme));
        assertEquals(65, JeuMachineASous.duree(court, suspense, rythme));
        assertEquals(80, JeuMachineASous.duree(lent, perdu, rythme));
        assertEquals(80, JeuMachineASous.duree(lent, suspense, rythme));
    }

    /**
     * Une machine cassée pendant sa partie : sa fin relit quand même l'île. C'était peut-être la dernière qui tournait, et la
     * couverture des autres machines de l'île resterait figée.
     */
    @Test void uneMachineRetireePendantSaPartieRelitQuandMemeSonIle() throws Exception {
        Registre registre = new Registre();
        Machine m = ServicePartiesTest.machine(1);
        registre.ajouter(m);
        registre.retirer(m);
        assertTrue(m.retiree());
        List<String> ordre = new ArrayList<>();
        JeuMachineASous.finir(fin(m), () -> ordre.add("retour"), ile -> ordre.add("île " + ile));
        assertEquals(List.of("retour", "île " + ServicePartiesTest.ILE), ordre);
    }

    /** Un retour au joueur qui lève n'empêche pas de relire l'île (l'exception repart ensuite). */
    @Test void unRetourQuiLeveRelitQuandMemeLIle() throws Exception {
        List<UUID> relues = new ArrayList<>();
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> JeuMachineASous.finir(
                fin(ServicePartiesTest.machine(1)), () -> { throw new IllegalStateException("titre"); }, relues::add));
        assertEquals("titre", e.getMessage());
        assertEquals(List.of(ServicePartiesTest.ILE), relues);
    }

    private static ServiceParties.Fin fin(Machine m) throws ProfilInvalide {
        return new ServiceParties.Fin(ServicePartiesTest.A, m, classique(), new ResultatSous(new int[]{0, 1, 0}, 0, "rien"),
                500_000, 0, 1);
    }

    /** Le jeu porte l'identifiant que modeles.yml donne aux machines à sous : c'est ce qui le relie à leurs modèles. */
    @Test void leJeuEstCeluiDesMachinesASous() {
        assertEquals(Modeles.MACHINE_A_SOUS, new JeuMachineASous(null).id());
    }
}
