package org.Cry_Legende.sHCasino;

import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.Cry_Legende.sHCasino.jeux.sous.ChargeurSous;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** La partie pure de /shcasino reload : tout est lu et vérifié avant le moindre changement. */
class ReloadTest {

    @Test
    void unRechargementValideRendUnEnsembleNeufSansRedemarrage(@TempDir File dossier) throws Exception {
        ContenuTest.copierLivres(dossier);
        Rechargeur.Bilan premier = Rechargeur.construire(dossier, ContenuTest::jar, null, null);
        Rechargeur.Bilan second = Rechargeur.construire(dossier, ContenuTest::jar, premier.contenu().settings().serveur(),
                premier.contenu().settings().base());
        assertTrue(second.redemarrage().isEmpty());
        assertEquals(premier.contenu().settings().taxePourcent(), second.contenu().settings().taxePourcent());
    }

    /** Le retour maximum passe à 90 : le profil livré (93,3 %) est refusé avec son fichier et son nom, l'ensemble en place reste. */
    @Test
    void unRetourMaximumTropBasRefuseLeProfilEtGardeLAncienEnsemble(@TempDir File dossier) throws Exception {
        ContenuTest.copierLivres(dossier);
        Contenu enPlace = Rechargeur.construire(dossier, ContenuTest::jar, null, null).contenu();
        ContenuTest.remplacer(dossier, "config.yml", "maximum: 97.5", "maximum: 90");
        // le Pile ou Face contre la caisse (×1,9 = 95 %) se règle sous le nouveau maximum : c'est bien le profil qui refuse
        ContenuTest.remplacer(dossier, "config.yml", "paie: 1.9", "paie: 1.7");
        ProfilInvalide e = assertThrows(ProfilInvalide.class, () -> Rechargeur.construire(dossier, ContenuTest::jar,
                enPlace.settings().serveur(), enPlace.settings().base()));
        assertEquals(ChargeurSous.FICHIER, e.fichier());
        assertEquals("classique", e.profil());
        assertTrue(e.getMessage().contains(ChargeurSous.FICHIER) && e.getMessage().contains("classique"), e.getMessage());
        // l'appelant n'a rien reçu à mettre en place : son ensemble est toujours celui d'avant, profil compris
        assertEquals(97.5, enPlace.settings().retourMaximum().doubleValue());
        assertTrue(enPlace.profilsSous().containsKey("classique"));
    }

    @Test
    void unFichierIllisibleNommeSonFichier(@TempDir File dossier) throws Exception {
        ContenuTest.copierLivres(dossier);
        Files.writeString(new File(dossier, "config.yml").toPath(), "serveur: [pas fermé\n");
        Exception e = assertThrows(Exception.class, () -> Rechargeur.construire(dossier, ContenuTest::jar, null, null));
        assertTrue(e.getMessage().contains("config.yml"), e.getMessage());
    }

    @Test
    void laBaseEtLeServeurChangesDemandentUnRedemarrage(@TempDir File dossier) throws Exception {
        ContenuTest.copierLivres(dossier);
        Contenu enPlace = Rechargeur.construire(dossier, ContenuTest::jar, null, null).contenu();
        ContenuTest.remplacer(dossier, "config.yml", "hote: localhost", "hote: autre");
        Rechargeur.Bilan b = Rechargeur.construire(dossier, ContenuTest::jar, enPlace.settings().serveur(), enPlace.settings().base());
        assertEquals(java.util.List.of("base-de-donnees"), b.redemarrage());
        ContenuTest.remplacer(dossier, "config.yml", "serveur: survie", "serveur: autre");
        b = Rechargeur.construire(dossier, ContenuTest::jar, enPlace.settings().serveur(), enPlace.settings().base());
        assertEquals(java.util.List.of("serveur", "base-de-donnees"), b.redemarrage());
    }
}
