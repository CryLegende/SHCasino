package org.Cry_Legende.sHCasino;

import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.Cry_Legende.sHCasino.jeux.cascade.ChargeurCascade;
import org.Cry_Legende.sHCasino.jeux.roulette.ChargeurRoulette;
import org.Cry_Legende.sHCasino.jeux.sous.ChargeurSous;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.menus.ConfigPileOuFace;
import org.Cry_Legende.sHCasino.menus.MenuProprietaire;
import org.Cry_Legende.sHCasino.menus.MenuTapis;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les fichiers livrés dans le jar, copiés dans un dossier comme au premier démarrage, se lisent d'un seul coup. */
class ContenuTest {

    static final List<String> FICHIERS = List.of("config.yml", "messages.yml", ChargeurSous.FICHIER, ChargeurRoulette.FICHIER, ChargeurCascade.FICHIER, Modeles.FICHIER,
            MenuProprietaire.FICHIER, MenuTapis.FICHIER, ConfigPileOuFace.FICHIER,
            org.Cry_Legende.sHCasino.menus.ConfigGains.FICHIER, org.Cry_Legende.sHCasino.menus.ConfigBoutique.FICHIER);

    static InputStream jar(String nom) {
        return ContenuTest.class.getResourceAsStream("/" + nom);
    }

    static void copierLivres(File dossier) throws Exception {
        for (String nom : FICHIERS) {
            File cible = new File(dossier, nom);
            cible.getParentFile().mkdirs();
            try (InputStream source = jar(nom)) {
                Files.write(cible.toPath(), source.readAllBytes());
            }
        }
    }

    static void remplacer(File dossier, String nom, String avant, String apres) throws Exception {
        File fichier = new File(dossier, nom);
        String texte = Files.readString(fichier.toPath(), StandardCharsets.UTF_8);
        assertTrue(texte.contains(avant), nom + " ne contient pas " + avant);
        Files.writeString(fichier.toPath(), texte.replace(avant, apres), StandardCharsets.UTF_8);
    }

    @Test
    void lesFichiersLivresSeLisentEnsemble(@TempDir File dossier) throws Exception {
        copierLivres(dossier);
        Contenu contenu = Contenu.lire(dossier, ContenuTest::jar);
        assertTrue(contenu.profilsSous().containsKey(contenu.settings().profilSousParDefaut()));
        assertTrue(contenu.profilsRoulette().containsKey(contenu.settings().profilRouletteParDefaut()));
        assertEquals(3, contenu.repos().size());
        assertEquals(7, contenu.modeles().size());
        assertTrue(contenu.profilsCascade().containsKey(contenu.settings().profilCascadeParDefaut()));
        assertEquals(40, contenu.menuProprietaire().caseDe("boutique"));
        assertEquals(-1, contenu.menuProprietaire().caseDe("fermer"));
        assertEquals(4, contenu.tapis().menu().caseDe("entete"));
        assertEquals(29, contenu.pileOuFace().duel().caseDe("pile"));
        assertTrue(contenu.messages().brut("console.pret", java.util.Map.of("machines", "0", "caisses", "0", "gains", "0"))
                .contains("base : oui, machines : 0, caisses : 0, gains dus : 0"));
    }

    @Test
    void unProfilRefuseNommeLeFichierEtLeProfil(@TempDir File dossier) throws Exception {
        copierLivres(dossier);
        remplacer(dossier, ChargeurSous.FICHIER, "diamant: 5", "diamant: 5000");
        ProfilInvalide e = assertThrows(ProfilInvalide.class, () -> Contenu.lire(dossier, ContenuTest::jar));
        assertEquals(ChargeurSous.FICHIER, e.fichier());
        assertEquals("classique", e.profil());
        assertTrue(e.getMessage().contains(ChargeurSous.FICHIER) && e.getMessage().contains("classique"), e.getMessage());
    }

    @Test
    void uneRouletteSurUnNumeroAbsentDeLaRoueNommeSonFichier(@TempDir File dossier) throws Exception {
        copierLivres(dossier);
        remplacer(dossier, ChargeurRoulette.FICHIER, "europeenne: \"0-36\"", "europeenne: \"0-35\"");
        ProfilInvalide e = assertThrows(ProfilInvalide.class, () -> Contenu.lire(dossier, ContenuTest::jar));
        assertEquals(ChargeurRoulette.FICHIER, e.fichier());
        assertEquals("europeenne", e.profil());
    }

    @Test
    void unProfilParDefautQuiNExistePasEstRefuseAvecSonFichier(@TempDir File dossier) throws Exception {
        copierLivres(dossier);
        remplacer(dossier, "config.yml", "profil-machine-a-sous: classique", "profil-machine-a-sous: fantome");
        ProfilInvalide e = assertThrows(ProfilInvalide.class, () -> Contenu.lire(dossier, ContenuTest::jar));
        assertEquals(ChargeurSous.FICHIER, e.fichier());
        assertEquals("fantome", e.profil());
        assertTrue(e.getMessage().contains("machines.profil-machine-a-sous"), e.getMessage());

        copierLivres(dossier);
        remplacer(dossier, "config.yml", "profil-roulette: europeenne", "profil-roulette: fantome");
        e = assertThrows(ProfilInvalide.class, () -> Contenu.lire(dossier, ContenuTest::jar));
        assertEquals(ChargeurRoulette.FICHIER, e.fichier());
        assertEquals("fantome", e.profil());
    }

    @Test
    void unFichierDeJeuIllisibleOuAbsentNommeLeFichier(@TempDir File dossier) throws Exception {
        copierLivres(dossier);
        Files.writeString(new File(dossier, ChargeurSous.FICHIER).toPath(), "symboles: [", StandardCharsets.UTF_8);
        ProfilInvalide e = assertThrows(ProfilInvalide.class, () -> Contenu.lire(dossier, ContenuTest::jar));
        assertEquals(ChargeurSous.FICHIER, e.fichier());
        assertTrue(e.getMessage().contains("illisible"), e.getMessage());

        copierLivres(dossier);
        assertTrue(new File(dossier, ChargeurRoulette.FICHIER).delete());
        e = assertThrows(ProfilInvalide.class, () -> Contenu.lire(dossier, ContenuTest::jar));
        assertEquals(ChargeurRoulette.FICHIER, e.fichier());
    }

    @Test
    void unModeleRefuseNommeModelesYml(@TempDir File dossier) throws Exception {
        copierLivres(dossier);
        remplacer(dossier, Modeles.FICHIER, "jeu: machine-a-sous", "jeu: poker");
        ProfilInvalide e = assertThrows(ProfilInvalide.class, () -> Contenu.lire(dossier, ContenuTest::jar));
        assertEquals(Modeles.FICHIER, e.fichier());
    }

    /**
     * Un second profil de roulette sur 13 cases, et un modèle dont la roue n'a que ces 13 cases : le profil européen (celui
     * de config.yml) y manque de cases, alors qu'un profil existe bien pour ce modèle.
     */
    private static void ajouterUneRoueDeTreizeCases(File dossier) throws Exception {
        File roulette = new File(dossier, ChargeurRoulette.FICHIER);
        YamlConfiguration jeu = YamlConfiguration.loadConfiguration(roulette);
        jeu.set("types.treize.nom", "Treize");
        jeu.set("types.treize.numeros", "0");
        jeu.set("types.treize.multiplicateur", 12);
        jeu.set("profils.petite.nom", "Petite");
        jeu.set("profils.petite.cases", "petite");
        jeu.set("profils.petite.types", List.of("treize"));
        jeu.set("cases.petite", "0-12");
        jeu.save(roulette);
        File modeles = new File(dossier, Modeles.FICHIER);
        YamlConfiguration decrits = YamlConfiguration.loadConfiguration(modeles);
        decrits.set("casino_roulette_seule.roue.cases", "0 1 2 3 4 5 6 7 8 9 10 11 12");
        decrits.save(modeles);
    }

    @Test
    void leProfilDeRouletteParDefautDoitTenirSurLaRoueDeChaqueModele(@TempDir File dossier) throws Exception {
        copierLivres(dossier);
        ajouterUneRoueDeTreizeCases(dossier);
        ProfilInvalide e = assertThrows(ProfilInvalide.class, () -> Contenu.lire(dossier, ContenuTest::jar));
        assertEquals(Modeles.FICHIER, e.fichier());
        assertTrue(e.getMessage().contains("casino_roulette_seule") && e.getMessage().contains("europeenne"), e.getMessage());
        assertTrue(e.getMessage().contains("machines.profil-roulette"), e.getMessage());
    }

    @Test
    void unProfilParDefautQuiTientSurToutesLesRouesEstAccepte(@TempDir File dossier) throws Exception {
        copierLivres(dossier);
        ajouterUneRoueDeTreizeCases(dossier);
        remplacer(dossier, "config.yml", "profil-roulette: europeenne", "profil-roulette: petite");
        Contenu contenu = Contenu.lire(dossier, ContenuTest::jar);
        assertEquals("petite", contenu.settings().profilRouletteParDefaut());
        assertEquals(7, contenu.modeles().size());
    }

    @Test
    void unMenuIllisibleNommeSonFichier(@TempDir File dossier) throws Exception {
        copierLivres(dossier);
        remplacer(dossier, MenuProprietaire.FICHIER, "case: 22", "case: 24");
        Exception e = assertThrows(Exception.class, () -> Contenu.lire(dossier, ContenuTest::jar));
        assertTrue(e.getMessage().contains(MenuProprietaire.FICHIER), e.getMessage());
        assertTrue(e.getMessage().contains("boutons.mise.case"), e.getMessage());
    }

    @Test
    void unTapisIllisibleNommeSonFichier(@TempDir File dossier) throws Exception {
        copierLivres(dossier);
        remplacer(dossier, MenuTapis.FICHIER, "case: 24", "case: 20");
        Exception e = assertThrows(Exception.class, () -> Contenu.lire(dossier, ContenuTest::jar));
        assertTrue(e.getMessage().contains(MenuTapis.FICHIER) && e.getMessage().contains("mises.noir.case"), e.getMessage());
    }

    /** Le menu du serveur auquel il manque un bouton (écrit avant que le jar ne l'ajoute) le reprend de la copie livrée. */
    @Test
    void unBoutonAbsentDuMenuDuServeurVientDuJar(@TempDir File dossier) throws Exception {
        copierLivres(dossier);
        File menu = new File(dossier, MenuProprietaire.FICHIER);
        YamlConfiguration ecrit = YamlConfiguration.loadConfiguration(menu);
        ecrit.set("boutons.caisse", null);
        ecrit.save(menu);
        assertEquals(20, Contenu.lire(dossier, ContenuTest::jar).menuProprietaire().caseDe("caisse"));
    }

    @Test
    void unMenuAbsentDuDossierNommeSonFichier(@TempDir File dossier) throws Exception {
        copierLivres(dossier);
        assertTrue(new File(dossier, MenuProprietaire.FICHIER).delete());
        Exception e = assertThrows(Exception.class, () -> Contenu.lire(dossier, ContenuTest::jar));
        assertTrue(e.getMessage().contains(MenuProprietaire.FICHIER), e.getMessage());
    }

    @Test
    void uneConfigurationIllisibleNommeLeFichier(@TempDir File dossier) throws Exception {
        copierLivres(dossier);
        remplacer(dossier, "config.yml", "pourcent: 2", "pourcent: beaucoup");
        Exception e = assertThrows(Exception.class, () -> Contenu.lire(dossier, ContenuTest::jar));
        assertTrue(e.getMessage().contains("config.yml") && e.getMessage().contains("taxe.pourcent"), e.getMessage());
    }

    /**
     * Un serveur mis à jour : son config.yml n'a ni boutique ni accueil, ses menus du propriétaire et des gains n'ont pas les
     * nouveaux boutons, son menu de la boutique n'existait pas. Tout vient de la copie livrée, sans rien casser.
     */
    @Test
    void unServeurDAvantLaBoutiqueReprendLesNouveautesDuJar(@TempDir File dossier) throws Exception {
        copierLivres(dossier);
        File config = new File(dossier, "config.yml");
        YamlConfiguration ancienne = YamlConfiguration.loadConfiguration(config);
        ancienne.set("boutique", null);
        ancienne.set("accueil", null);
        ancienne.save(config);
        File proprietaire = new File(dossier, MenuProprietaire.FICHIER);
        YamlConfiguration menu = YamlConfiguration.loadConfiguration(proprietaire);
        menu.set("boutons.aide", null);
        menu.set("boutons.boutique", null);
        menu.save(proprietaire);
        File gains = new File(dossier, org.Cry_Legende.sHCasino.menus.ConfigGains.FICHIER);
        YamlConfiguration fiche = YamlConfiguration.loadConfiguration(gains);
        fiche.set("boutons.boutique", null);
        fiche.save(gains);
        Contenu contenu = Contenu.lire(dossier, ContenuTest::jar);
        assertEquals(500, contenu.settings().boutique().prix().points());
        assertEquals(10, contenu.settings().accueil().delaiPoseTicks());
        assertEquals(13, contenu.menuProprietaire().caseDe("aide"));
        assertEquals(40, contenu.menuProprietaire().caseDe("boutique"));
        assertEquals(44, contenu.gains().menu().caseDe("boutique"));
        assertEquals(7, contenu.boutique().casesArticles().size());
        assertTrue(contenu.messages().brut("menus.boutique.titre", java.util.Map.of()).contains("Boutique"));
    }

    @Test
    void laBoutiqueDuServeurAvecUnObjetDeModeleInconnuNommeSonFichier(@TempDir File dossier) throws Exception {
        copierLivres(dossier);
        remplacer(dossier, org.Cry_Legende.sHCasino.menus.ConfigBoutique.FICHIER, "casino_pile_ou_face: GOLD_NUGGET",
                "casino_pile_ou_face: PIECE_D_OR");
        Exception e = assertThrows(Exception.class, () -> Contenu.lire(dossier, ContenuTest::jar));
        assertTrue(e.getMessage().contains("menus/boutique.yml") && e.getMessage().contains("objets-articles.casino_pile_ou_face"), e.getMessage());
    }
}
