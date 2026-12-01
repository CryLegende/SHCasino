package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.Cry_Legende.sHCasino.jeux.sous.ProfilSous;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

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

    /** Le jeu porte l'identifiant que modeles.yml donne aux machines à sous : c'est ce qui le relie à leurs modèles. */
    @Test void leJeuEstCeluiDesMachinesASous() {
        assertEquals(Modeles.MACHINE_A_SOUS, new JeuMachineASous(null).id());
    }
}
