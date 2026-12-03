package org.Cry_Legende.sHCasino;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.Cry_Legende.sHCasino.parties.Refus;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.prix.PrixInvalide;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MessagesTest {

    private static Messages depuis(File dossier, String contenuServeur) throws Exception {
        File fichier = new File(dossier, "messages.yml");
        Files.writeString(fichier.toPath(), contenuServeur, StandardCharsets.UTF_8);
        try (InputStream copie = MessagesTest.class.getResourceAsStream("/messages.yml")) {
            return Messages.charger(fichier, copie);
        }
    }

    /** Un fichier livré illisible rendrait tous les messages vides sans autre signe. */
    @Test
    void lesFichiersLivresSontLisibles() throws Exception {
        for (String fichier : List.of("/messages.yml", "/config.yml", "/plugin.yml")) {
            String texte = new String(MessagesTest.class.getResourceAsStream(fichier).readAllBytes(), StandardCharsets.UTF_8);
            new YamlConfiguration().loadFromString(texte);
        }
    }

    /** Chaque refus que Prix.lire peut lever a son texte dans le fichier livré, sinon le joueur ne lit rien. */
    @Test
    void chaqueRefusDePrixATonTexteLivre(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "{}\n");
        Set<String> cles = new TreeSet<>();
        for (String saisie : List.of("", "-5", "abc", "1,005", "0,001")) {
            try {
                Prix.lire(saisie);
            } catch (PrixInvalide e) {
                cles.add(e.cleMessage());
            }
        }
        assertEquals(Set.of("erreur.prix-vide", "erreur.prix-negatif", "erreur.prix-invalide", "erreur.prix-decimales"), cles);
        for (String cle : cles) {
            assertFalse(messages.brut(cle, Map.of("saisie", "abc")).isEmpty(), cle);
        }
    }

    @Test
    void uneCleAbsenteReprendLeTexteLivreEtUneChaineVideReste(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "erreur:\n  prix-vide: \"\"\n");
        assertEquals("", messages.brut("erreur.prix-vide", Map.of()));
        assertFalse(messages.brut("erreur.prix-negatif", Map.of()).isEmpty());
    }

    @Test
    void lePrefixeVientDuFichierLivre(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "{}\n");
        String texte = PlainTextComponentSerializer.plainText().serialize(messages.chat("erreur.prix-negatif", Map.of()));
        assertTrue(texte.startsWith("« SH » "), texte);
        assertEquals("", PlainTextComponentSerializer.plainText().serialize(messages.chat("erreur.inconnue", Map.of())));
    }

    /** Chaque ligne que le démarrage écrit à la console est livrée, variables remplacées. */
    @Test
    void lesLignesDeConsoleDuDemarrageSontLivrees(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "{}\n");
        Map<String, String> valeurs = new java.util.HashMap<>(Map.of("machines", "3", "caisses", "2", "gains", "1", "detail", "refus",
                "tables", "casino_", "base", "mc_casino_Opale", "verrou", "casino_mc_casino_Opale", "connexion", "42", "id", "7"));
        valeurs.putAll(Map.of("secondes", "30", "essai", "2", "essais", "3"));
        for (String cle : List.of("console.pret", "console.pret-sans-base", "console.pret-ferme", "console.base-impossible", "console.base-toujours-impossible",
                "console.base-revenue", "console.base-occupee", "console.lecture-impossible", "console.economie",
                "console.economie-absente", "console.machine-illisible", "console.verrou-perdu", "console.verrou-repris")) {
            String texte = messages.brut(cle, valeurs);
            assertFalse(texte.isEmpty(), cle);
            assertFalse(texte.contains("{"), cle + " : " + texte);
        }
        String occupee = messages.brut("console.base-occupee", valeurs);
        assertTrue(occupee.contains("casino_mc_casino_Opale") && occupee.contains("42") && occupee.contains("mc_casino_Opale"), occupee);
    }

    /** Les deux lignes du dessin des machines (paquets absents, symbole dont l'objet n'existe pas) sont livrées, variables remplacées. */
    @Test
    void lesLignesDeConsoleDuRenduSontLivrees(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "{}\n");
        Map<String, String> valeurs = Map.of("detail", "ClientboundBundlePacket introuvable", "symbole", "etoile",
                "objet", "minecraft:etoile_filante");
        for (String cle : List.of("console.rendu-absent", "console.symbole-inconnu")) {
            String texte = messages.brut(cle, valeurs);
            assertFalse(texte.isEmpty(), cle);
            assertFalse(texte.contains("{"), cle + " : " + texte);
        }
        String absent = messages.brut("console.rendu-absent", valeurs);
        assertTrue(absent.contains("ClientboundBundlePacket introuvable"), absent);
        String inconnu = messages.brut("console.symbole-inconnu", valeurs);
        assertTrue(inconnu.contains("etoile") && inconnu.contains("minecraft:etoile_filante"), inconnu);
    }

    /** Les lignes de l'étiquette d'une machine ouverte sont livrées, sans « label : texte », variables remplacées. */
    @Test
    void lesLignesDeLEtiquetteSontLivrees(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "{}\n");
        Map<String, String> valeurs = Map.of("nom", "La Chance", "mise", "5 000", "max", "5");
        for (String cle : List.of("etiquette.nom", "etiquette.mise", "etiquette.jusqua", "etiquette.jouer", "etiquette.caisse-vide")) {
            String texte = messages.brut(cle, valeurs);
            assertFalse(texte.isEmpty(), cle);
            assertFalse(texte.contains("{"), cle + " : " + texte);
            assertFalse(texte.contains(":"), "pas de « label : texte » dans " + cle + " : " + texte);
        }
        assertTrue(messages.brut("etiquette.nom", valeurs).contains("La Chance"));
        assertTrue(messages.brut("etiquette.mise", valeurs).contains("5 000"));
        assertTrue(messages.brut("etiquette.jusqua", valeurs).contains("×5"));
        assertTrue(messages.brut("etiquette.jouer", valeurs).startsWith("&a"), "« Clic droit » en vert");
        assertTrue(messages.brut("etiquette.caisse-vide", valeurs).startsWith("&c"), "« Caisse vide » en rouge");
    }

    /**
     * Le bouton de la caisse dit ce qu'elle doit avoir pour que la machine joue à sa mise, livré en deux textes (assez, ou
     * pas assez), sans « label : texte », variables remplacées.
     */
    @Test
    void laCouvertureDuBoutonDeLaCaisseEstLivree(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "{}\n");
        Map<String, String> valeurs = Map.of("couverture", "25 000", "mise", "5 000");
        for (String cle : List.of("menus.proprietaire.caisse.couverture", "menus.proprietaire.caisse.couverture-manque")) {
            String texte = messages.brut(cle, valeurs);
            assertFalse(texte.isEmpty(), cle);
            assertFalse(texte.contains("{"), cle + " : " + texte);
            assertFalse(texte.contains(":"), "pas de « label : texte » dans " + cle + " : " + texte);
            assertTrue(texte.contains("25 000") && texte.contains("5 000"), texte);
        }
        assertTrue(messages.brut("menus.proprietaire.caisse.couverture-manque", valeurs).startsWith("&c"), "en rouge");
    }

    /** Les deux lignes qu'une île supprimée écrit à la console sont livrées, variables remplacées. */
    @Test
    void lesLignesDeConsoleDUneIleSupprimeeSontLivrees(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "{}\n");
        Map<String, String> valeurs = Map.of("ile", "11111111-1111-1111-1111-111111111111", "machines", "2", "montant", "1 000",
                "chef", "22222222-2222-2222-2222-222222222222");
        for (String cle : List.of("console.ile-supprimee", "console.ile-supprimee-sans-base")) {
            String texte = messages.brut(cle, valeurs);
            assertFalse(texte.isEmpty(), cle);
            assertFalse(texte.contains("{"), cle + " : " + texte);
            assertTrue(texte.contains("11111111-1111-1111-1111-111111111111"), texte);
        }
        assertTrue(messages.brut("console.ile-supprimee-sans-base", valeurs).contains("22222222-2222-2222-2222-222222222222"),
                "le chef est nommé : personne ne lui rend sa caisse");
        assertFalse(messages.brut("console.ile-supprimee-sans-base", valeurs).contains("injoignable"),
                "le casino peut ne pas être prêt sans que la base soit injoignable (démarrage, tables d'un autre serveur, arrêt)");
        String rendue = messages.brut("console.ile-supprimee", valeurs);
        assertTrue(rendue.contains("2 machine") && rendue.contains("1 000") && rendue.contains("22222222-2222"), rendue);
    }

    /** Le texte livré d'une machine sans nom, d'un menu, d'une fenêtre et des retours de la caisse est là, sans « label : texte ». */
    @Test
    void lesTextesDuMenuEtDuDialogueSontLivres(@TempDir File dossier) throws Exception {
        Messages m = depuis(dossier, "{}\n");
        Map<String, String> v = Map.of("nom", "Machine à sous", "jeu", "Machine à sous", "mise", "5 000", "solde", "12 500",
                "disponible", "10 000", "ouvertes", "3", "max", "12", "montant", "1 000", "son", "ENTITY_VILLAGER_NO",
                "reserve", "4 000");
        for (String cle : List.of("noms.machine-a-sous", "noms.roulette", "noms.machine", "menus.proprietaire.titre",
                "menus.proprietaire.infos.nom", "menus.proprietaire.ouverture.nom-ouverte", "menus.proprietaire.ouverture.nom-fermee",
                "menus.proprietaire.mise.nom", "menus.proprietaire.caisse.nom", "menus.proprietaire.boutique.nom",
                "dialogue.caisse.champ", "dialogue.caisse.deposer", "dialogue.caisse.retirer", "dialogue.caisse.annuler",
                "succes.depot", "succes.retrait", "alerte.retrait-plafonne", "alerte.retrait-plafonne-reserve", "alerte.retrait-garde",
                "erreur.max-ouvertes",
                "erreur.partie-en-cours", "erreur.jeu-indisponible", "erreur.solde-joueur", "erreur.caisse-vide",
                "erreur.montant-nul", "erreur.base", "console.son-inconnu")) {
            String texte = m.brut(cle, v);
            assertFalse(texte.isEmpty(), cle);
            assertFalse(texte.contains("{"), cle + " : " + texte);
            if (!cle.startsWith("console.")) {
                assertFalse(texte.contains(" : "), "pas de « label : texte » dans " + cle + " : " + texte);
            }
        }
        for (String liste : List.of("menus.proprietaire.infos.description", "menus.proprietaire.ouverture.description-ouverte",
                "menus.proprietaire.ouverture.description-fermee", "menus.proprietaire.mise.description",
                "menus.proprietaire.caisse.description", "dialogue.caisse.titre")) {
            assertFalse(m.liste(liste).isEmpty(), liste);
            assertFalse(m.lignes(liste, v).isEmpty(), liste);
            for (String ligne : m.liste(liste)) {
                assertFalse(ligne.contains(" : "), "pas de « label : texte » dans " + liste + " : " + ligne);
            }
        }
    }

    /**
     * Un retrait qui donne moins que demandé dit la vraie raison : « parties en cours » seulement quand une réserve en tient
     * (sinon rien ne tourne, et le texte serait faux).
     */
    @Test
    void leRetraitPlafonneNeParleDesPartiesEnCoursQuAvecUneReserve(@TempDir File dossier) throws Exception {
        Messages m = depuis(dossier, "{}\n");
        Map<String, String> v = Map.of("montant", "10 000", "reserve", "4 000");
        String parLeSolde = m.brut("alerte.retrait-plafonne", v);
        assertTrue(parLeSolde.contains("10 000"), parLeSolde);
        assertFalse(parLeSolde.contains("en cours") || parLeSolde.contains("reste") || parLeSolde.contains("réserve"), parLeSolde);
        String parLaReserve = m.brut("alerte.retrait-plafonne-reserve", v);
        assertTrue(parLaReserve.contains("10 000") && parLaReserve.contains("4 000") && parLaReserve.contains("parties en cours"),
                parLaReserve);
    }

    /**
     * Quand la base est injoignable, la pose refusée le dit (« indisponible », « injoignable ») au lieu de promettre un
     * démarrage « dans un instant » ; les lignes de la console sur les essais de démarrage nomment la cause, l'essai et l'attente.
     */
    @Test
    void laPoseSansBaseDitLaVeriteEtLaConsoleDitLesEssais(@TempDir File dossier) throws Exception {
        Messages m = depuis(dossier, "{}\n");
        String sansBase = m.brut("sous-titres.pose-impossible-sans-base", Map.of());
        assertTrue(sansBase.contains("indisponible") && sansBase.contains("injoignable"), sansBase);
        assertFalse(sansBase.contains("instant"), sansBase);
        assertTrue(m.brut("sous-titres.pose-impossible", Map.of()).contains("instant"), "le démarrage ordinaire reste « dans un instant »");
        // tables d'un autre serveur ou lecture impossible : la base a répondu, ni « injoignable » ni « dans un instant »
        String ferme = m.brut("sous-titres.pose-impossible-ferme", Map.of());
        assertTrue(ferme.contains("fermé") && ferme.contains("prochain redémarrage"), ferme);
        assertFalse(ferme.contains("injoignable") || ferme.contains("instant"), ferme);
        String pretFerme = m.brut("console.pret-ferme", Map.of());
        assertTrue(pretFerme.contains("prochain démarrage") && !pretFerme.contains("base : non"), pretFerme);
        Map<String, String> v = Map.of("detail", "Connection refused", "essai", "3", "secondes", "60", "essais", "4");
        String premier = m.brut("console.base-impossible", v);
        assertTrue(premier.contains("Connection refused") && premier.contains("60 s"), premier);
        assertFalse(premier.contains("prochain démarrage"), "un nouvel essai est prévu : « prochain démarrage » serait faux : " + premier);
        String suivant = m.brut("console.base-toujours-impossible", v);
        assertTrue(suivant.contains("Connection refused") && suivant.contains("essai 3") && suivant.contains("60 s"), suivant);
        String revenue = m.brut("console.base-revenue", v);
        assertTrue(revenue.contains("4 essais"), revenue);
        assertFalse(suivant.contains("{") || revenue.contains("{") || premier.contains("{"));
    }

    /** Les retours de la pose et de la casse d'une machine, et les lignes de console du pont avec BlockDisplayCreator. */
    @Test
    void lesTextesDuPontAvecBlockDisplayCreatorSontLivres(@TempDir File dossier) throws Exception {
        Messages m = depuis(dossier, "{}\n");
        Map<String, String> v = Map.of("id", "42", "modele", "casino_machine_classique", "monde", "SuperiorWorld", "x", "10",
                "y", "65", "z", "-3", "animation", "partie");
        for (String cle : List.of("sous-titres.pose-impossible", "sous-titres.pose-impossible-sans-base", "sous-titres.pose-impossible-ferme",
                "sous-titres.casse-en-cours", "console.machine-retiree",
                "console.animation-absente", "console.bdc-absent")) {
            String texte = m.brut(cle, v);
            assertFalse(texte.isEmpty(), cle);
            assertFalse(texte.contains("{"), cle + " : " + texte);
            if (!cle.startsWith("console.")) {
                assertFalse(texte.contains(" : "), "pas de « label : texte » dans " + cle + " : " + texte);
            }
        }
        String retiree = m.brut("console.machine-retiree", v);
        assertTrue(retiree.contains("42") && retiree.contains("casino_machine_classique") && retiree.contains("SuperiorWorld 10 65 -3"),
                retiree);
        String absente = m.brut("console.animation-absente", v);
        assertTrue(absente.contains("casino_machine_classique") && absente.contains("partie"), absente);
    }

    /** Un interrupteur dit son état en toutes lettres et en couleur : ACTIVÉ en vert, ÉTEINT en rouge. */
    @Test
    void lInterrupteurDOuvertureDitSonEtatEnCouleur(@TempDir File dossier) throws Exception {
        Messages m = depuis(dossier, "{}\n");
        assertEquals("&a&lACTIVÉE", m.liste("menus.proprietaire.ouverture.description-ouverte").get(4));
        assertEquals("&c&lÉTEINTE", m.liste("menus.proprietaire.ouverture.description-fermee").get(4));
    }

    @Test
    void chaqueRefusASonTexteLivre(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "{}\n");
        for (Refus r : Refus.values()) {
            if (r.muet()) {
                continue;
            }
            assertFalse(messages.brut(r.cle(), Map.of("mise", "5 000")).isEmpty(), r.cle());
        }
        assertTrue(messages.brut(Refus.A_CONFIRMER.cle(), Map.of("mise", "5 000")).contains("5 000"));
        assertTrue(messages.brut(Refus.SOLDE.cle(), Map.of("mise", "5 000")).contains("5 000"));
    }

    /** Les trois refus du Pile ou Face sont livrés, sans « label : texte ». */
    @Test
    void lesRefusDuPileOuFaceSontLivres(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "{}\n");
        assertEquals("refus.duel-en-cours", Refus.DUEL_EN_COURS.cle());
        assertEquals("refus.duel-pris", Refus.DUEL_PRIS.cle());
        assertEquals("refus.mise-retiree", Refus.MISE_RETIREE.cle());
        for (Refus r : List.of(Refus.DUEL_EN_COURS, Refus.DUEL_PRIS, Refus.MISE_RETIREE)) {
            String texte = messages.brut(r.cle(), Map.of());
            assertFalse(texte.isEmpty(), r.cle());
            assertFalse(texte.contains(":"), r.cle() + " : " + texte);
        }
    }

    /** Les deux refus de la roulette sont livrés, sans « label : texte ». */
    @Test
    void lesRefusDeLaRouletteSontLivres(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "{}\n");
        assertEquals("refus.jetons-max", Refus.JETONS_MAX.cle());
        assertEquals("refus.mises-fermees", Refus.MISES_FERMEES.cle());
        for (Refus r : List.of(Refus.JETONS_MAX, Refus.MISES_FERMEES)) {
            String texte = messages.brut(r.cle(), Map.of());
            assertFalse(texte.isEmpty(), r.cle());
            assertFalse(texte.contains(":"), r.cle() + " : " + texte);
            assertFalse(r.muet(), r.cle());
        }
    }

    /**
     * Les textes de la roulette (couleurs, fins de manche, jetons rendus, menu du propriétaire, tapis) sont livrés ; seule la
     * manche perdue est muette. Les gains finissent au format du serveur, et le tapis ne dit jamais « label : texte ».
     */
    @Test
    void lesTextesDeLaRouletteSontLivres(@TempDir File dossier) throws Exception {
        Messages m = depuis(dossier, "{}\n");
        Map<String, String> v = Map.of("numero", "17 noir", "gain", "25 000", "montant", "25 000");
        for (String cle : List.of("noms.couleurs.rouge", "noms.couleurs.noir", "noms.couleurs.vert", "succes.manche-gagnee",
                "info.jetons-rendus", "alerte.manche-gain-garde", "alerte.jetons-gardes", "menus.proprietaire.mise.nom-roulette",
                "menus.proprietaire.caisse.couverture-roulette", "menus.proprietaire.caisse.couverture-roulette-manque",
                "menus.tapis.titre", "menus.tapis.entete.nom-attente", "menus.tapis.entete.nom-mises", "menus.tapis.mise.nom",
                "menus.tapis.refus-caisse", "menus.tapis.refus-reglages")) {
            String texte = m.brut(cle, v);
            assertFalse(texte.isEmpty(), cle);
            assertFalse(texte.contains(" : "), "pas de « label : texte » dans " + cle + " : " + texte);
        }
        for (String cle : List.of("menus.proprietaire.mise.description-roulette", "menus.tapis.entete.description",
                "menus.tapis.mise.description", "menus.tapis.mise.description-jetons")) {
            assertFalse(m.liste(cle).isEmpty(), cle);
        }
        assertEquals("", m.brut("info.manche-perdue", v), "la manche perdue se lit sous le viseur, pas dans le chat");
        assertTrue(m.brut("succes.manche-gagnee", v).endsWith("&8• &a+25 000 SHCoins &7(/money)"), m.brut("succes.manche-gagnee", v));
        assertTrue(m.brut("succes.manche-gagnee", v).contains("17 noir"));
        assertTrue(m.brut("info.jetons-rendus", v).endsWith("&8• &a+25 000 SHCoins &7(/money)"), m.brut("info.jetons-rendus", v));
        assertTrue(m.brut("menus.proprietaire.mise.nom-roulette", Map.of("mise", "5 000")).contains("Jeton"));
        String couverture = m.brut("menus.proprietaire.caisse.couverture-roulette", Map.of("couverture", "180 000", "type", "Zéro"));
        assertTrue(couverture.contains("180 000") && couverture.contains("Zéro"), couverture);

        YamlConfiguration livre = new YamlConfiguration();
        livre.loadFromString(new String(MessagesTest.class.getResourceAsStream("/messages.yml").readAllBytes(), StandardCharsets.UTF_8));
        List<String> textes = new java.util.ArrayList<>();
        for (String cle : livre.getConfigurationSection("menus.tapis").getKeys(true)) {
            Object valeur = livre.get("menus.tapis." + cle);
            if (valeur instanceof String texte) {
                textes.add(texte);
            } else if (valeur instanceof List<?> lignes) {
                lignes.forEach(ligne -> textes.add(String.valueOf(ligne)));
            }
        }
        assertTrue(textes.size() > 10, textes.toString());
        for (String texte : textes) {
            assertFalse(texte.contains(":"), "pas de « : » dans le tapis : " + texte);
        }
    }

    /**
     * Ce que montre une table de roulette : son étiquette (jeton, décompte, « Rien ne va plus », derniers numéros, numéro
     * sorti), la barre d'objets pendant les mises, le résultat sous le viseur et la ligne de console de la bille. Tout est
     * livré, sauf le titre d'une manche perdue (seule la ligne se montre) ; chaque gain finit au format du serveur ; aucun
     * « label : texte ».
     */
    @Test
    void lesTextesDuRenduDeLaRouletteSontLivres(@TempDir File dossier) throws Exception {
        YamlConfiguration livre = new YamlConfiguration();
        livre.loadFromString(new String(MessagesTest.class.getResourceAsStream("/messages.yml").readAllBytes(), StandardCharsets.UTF_8));
        Messages m = depuis(dossier, "{}\n");
        Map<String, String> v = Map.of("jeton", "5 000", "retour", "97,2 %", "secondes", "14", "numeros", "&817 &a0",
                "numero", "17 noir", "gain", "25 000", "objet", "minecraft:boule", "jetons", "3", "barre", "&a&l|||&8&l|||");
        List<String> cles = new java.util.ArrayList<>(List.of("etiquette.jeton", "etiquette.decompte", "etiquette.rien-ne-va-plus",
                "etiquette.decompte-barre", "etiquette.decompte-geant", "etiquette.decompte-geant-fin", "barre.mises-joueur",
                "etiquette.derniers", "etiquette.numero-rouge", "etiquette.numero-noir", "etiquette.numero-vert",
                "etiquette.miser", "etiquette.numero-sorti", "barre.mises", "console.bille-inconnue"));
        for (String issue : List.of("perdu", "gagne", "record", "gros-gain")) {
            cles.add("resultat-roulette." + issue + ".titre");
            cles.add("resultat-roulette." + issue + ".sous-titre");
        }
        for (String cle : cles) {
            assertTrue(livre.isString(cle), cle + " livrée");
            String texte = m.brut(cle, v);
            assertEquals(cle.equals("resultat-roulette.perdu.titre"), texte.isEmpty(), cle + " : " + texte);
            assertFalse(texte.contains("{"), cle + " : " + texte);
            if (!cle.startsWith("console.")) {
                assertFalse(texte.contains(":"), "pas de « label : texte » dans " + cle + " : " + texte);
            }
        }
        for (String issue : List.of("gagne", "record", "gros-gain")) {
            String ligne = m.brut("resultat-roulette." + issue + ".sous-titre", v);
            assertTrue(ligne.endsWith("&8• &a+25 000 SHCoins &7(/money)"), ligne);
            assertEquals(ligne.indexOf("(/money)"), ligne.lastIndexOf("(/money)"), "une seule fois : " + ligne);
            assertTrue(ligne.contains("17 noir"), ligne);
        }
        assertEquals("Le 17 noir sort • perdu",
                PlainTextComponentSerializer.plainText().serialize(m.texte("resultat-roulette.perdu.sous-titre", v)));
        assertTrue(m.brut("barre.mises", v).contains("14") && m.brut("barre.mises", v).contains("5 000"));
        // la barre qui se vide est sur la barre d'objets de tous : ceux qui ont misé, ceux qui regardent, celui qui défie
        for (String cle : List.of("barre.mises", "barre.mises-joueur", "barre.duel-attente", "etiquette.decompte-barre",
                "etiquette.duel-barre")) {
            assertTrue(m.brut(cle, v).contains("&a&l|||&8&l|||"), cle);
        }
        assertTrue(m.brut("barre.mises-joueur", v).contains("3") && m.brut("barre.mises-joueur", v).contains("14"));
        assertEquals("14", PlainTextComponentSerializer.plainText().serialize(m.texte("etiquette.decompte-geant", v)));
        assertEquals("14", PlainTextComponentSerializer.plainText().serialize(m.texte("etiquette.decompte-geant-fin", v)));
        assertTrue(m.brut("etiquette.decompte-geant", v).contains("&e") && m.brut("etiquette.decompte-geant-fin", v).contains("&c"),
                "jaune puis rouge pour les dernières secondes");
        assertTrue(m.brut("console.bille-inconnue", v).contains("minecraft:boule"));
    }

    /** Le refus d'un clic maintenu, d'une bille trop tôt ou d'une machine pleine ne se montre pas : sans texte, ignoré. */
    @Test
    void seulsLesClicsIgnoresSontMuets() {
        for (Refus r : Refus.values()) {
            assertEquals(r == Refus.MAINTENU || r == Refus.CADENCE || r == Refus.BILLES_MAX, r.muet(), r.name());
        }
        assertEquals("refus.tour-en-cours", Refus.TOUR_EN_COURS.cle());
        assertEquals("refus.a-confirmer", Refus.A_CONFIRMER.cle());
    }

    @Test
    void remplaceLesVariablesConnuesEtLaisseLesAutres() {
        assertEquals("Mise 1 500", Messages.remplacer("Mise {mise}", Map.of("mise", "1 500")));
        assertEquals("Texte {inconnu} reste", Messages.remplacer("Texte {inconnu} reste", Map.of("mise", "1")));
    }

    /**
     * Les lignes de chat de fin d'une partie de machine à sous, au format des gains du serveur, variables remplacées. Celle
     * d'une partie perdue est livrée muette (la perte se lit sous le viseur, une ligne par partie perdue noierait le chat) ;
     * un texte de l'équipe la ramène.
     */
    @Test
    void lesLignesDeFinDePartieSontLivrees(@TempDir File dossier) throws Exception {
        Messages m = depuis(dossier, "{}\n");
        Map<String, String> v = Map.of("symboles", "Or Or Or", "gain", "25 000", "multiplicateur", "5");
        for (String cle : List.of("succes.partie-gagnee", "alerte.gain-garde")) {
            String texte = m.brut(cle, v);
            assertFalse(texte.isEmpty(), cle);
            assertFalse(texte.contains("{"), cle + " : " + texte);
            assertFalse(texte.contains(" : "), "pas de « label : texte » dans " + cle + " : " + texte);
            assertTrue(texte.contains("Or Or Or"), cle + " : " + texte);
        }
        assertTrue(m.brut("succes.partie-gagnee", v).endsWith("&8• &a+25 000 SHCoins &7(/money)"), m.brut("succes.partie-gagnee", v));
        assertEquals("", m.brut("info.partie-perdue", v), "livrée muette");
        assertEquals("", PlainTextComponentSerializer.plainText().serialize(m.chat("info.partie-perdue", v)));
        Messages ramenee = depuis(dossier, "info:\n  partie-perdue: \"&7{symboles} &8• &7perdu\"\n");
        assertEquals("« SH » Or Or Or • perdu", PlainTextComponentSerializer.plainText().serialize(ramenee.chat("info.partie-perdue", v)));
    }

    /**
     * Le résultat d'une partie sous le viseur : un titre et une ligne pour chaque issue (perdu, gagné, record, gros gain), le
     * titre d'une partie perdue vide (seule la ligne se montre), la ligne d'un gain au format des gains du serveur. La ligne
     * de l'île pour un gros gain parle du gain d'un autre : pas de « (/money) ». Aucun « label : texte ».
     */
    @Test
    void lesResultatsSontLivres(@TempDir File dossier) throws Exception {
        YamlConfiguration livre = new YamlConfiguration();
        livre.loadFromString(new String(MessagesTest.class.getResourceAsStream("/messages.yml").readAllBytes(), StandardCharsets.UTF_8));
        Messages m = depuis(dossier, "{}\n");
        Map<String, String> v = Map.of("symboles", "Diamant Diamant Diamant", "multiplicateur", "5", "gain", "25 000",
                "joueur", "LAPRAI", "machine", "La Chance");
        for (String issue : List.of("perdu", "gagne", "record", "petit", "beau", "gros", "jackpot")) {
            for (String partie : List.of("titre", "sous-titre")) {
                String cle = "resultat." + issue + "." + partie;
                assertTrue(livre.isString(cle), cle + " livrée");
                String texte = m.brut(cle, v);
                assertFalse(texte.contains("{"), cle + " : " + texte);
                assertFalse(texte.contains(":"), "pas de « label : texte » dans " + cle + " : " + texte);
            }
            String ligne = m.brut("resultat." + issue + ".sous-titre", v);
            assertTrue(ligne.startsWith("&7Diamant Diamant Diamant"), ligne);
            if (!issue.equals("perdu")) {
                // petit et beau ne montrent que leur ligne : le gain s'écrit en grand au-dessus de la machine
                assertEquals(issue.equals("petit") || issue.equals("beau"), m.brut("resultat." + issue + ".titre", v).isEmpty(), issue);
                assertTrue(ligne.endsWith("&8• &a+25 000 SHCoins &7(/money)"), ligne);
            }
        }
        assertEquals("", m.brut("resultat.perdu.titre", v), "une partie perdue ne montre que sa ligne");
        assertEquals("Diamant Diamant Diamant • perdu",
                PlainTextComponentSerializer.plainText().serialize(m.texte("resultat.perdu.sous-titre", v)));
        assertTrue(livre.isString("info.gros-gain-ile"), "info.gros-gain-ile livrée");
        String ile = m.brut("info.gros-gain-ile", v);
        assertTrue(ile.contains("LAPRAI") && ile.contains("25 000") && ile.contains("La Chance") && ile.contains("×5"), ile);
        assertFalse(ile.contains("{") || ile.contains(":") || ile.contains("/money"), ile);
    }

    /** Une machine sans nom donné porte le nom de son modèle, ceux que Cry a choisis. */
    @Test
    void lesModelesOntLeursNoms(@TempDir File dossier) throws Exception {
        Messages m = depuis(dossier, "{}\n");
        assertEquals("Machine à sous Classique", m.brut("noms.modeles.casino_machine_classique", Map.of()));
        assertEquals("Machine à sous Compacte", m.brut("noms.modeles.casino_machine_compacte", Map.of()));
        assertEquals("Table de roulette", m.brut("noms.modeles.casino_table_roulette", Map.of()));
        assertEquals("Roulette", m.brut("noms.modeles.casino_roulette_seule", Map.of()));
    }

    /** Ce qu'on montre sous le viseur quand une décoration ne devient pas une machine ou qu'un menu se ferme tout seul. */
    @Test
    void lesRaisonsSousLeViseurSontLivrees(@TempDir File dossier) throws Exception {
        Messages m = depuis(dossier, "{}\n");
        for (String cle : List.of("sous-titres.pas-au-sol", "sous-titres.machine-retiree", "sous-titres.plus-gestionnaire",
                "console.animation-sans-bloc")) {
            String texte = m.brut(cle, Map.of("modele", "casino_machine_classique"));
            assertFalse(texte.isEmpty(), cle);
            assertFalse(texte.contains("{"), cle + " : " + texte);
            if (!cle.startsWith("console.")) {
                assertFalse(texte.contains(" : "), "pas de « label : texte » dans " + cle + " : " + texte);
            }
        }
    }

    /** Les codes couleur (&7) et les {variables} ne sont pas du texte lu : on les retire avant de chercher un « tu ». */
    private static final Pattern CODES_ET_VARIABLES = Pattern.compile("&[0-9a-fk-orA-FK-OR]|\\{[^}]*\\}");

    /** « tu », « ton », « ta », « tes », « toi », « te », « t' » et les « -toi », « -te » collés à un verbe (« approche-toi »). */
    private static final Pattern PRONOMS_TU = Pattern.compile(
            "(?<![\\p{L}\\p{N}_'’-])(?:tu|ton|ta|tes|toi|te)(?![\\p{L}\\p{N}_'’-])"
                    + "|(?<![\\p{L}])t['’]\\p{L}"
                    + "|\\p{L}-(?:toi|tu|te)(?![\\p{L}])", Pattern.CASE_INSENSITIVE);

    /** Les impératifs au tutoiement, en début de phrase ou après une virgule (« Clique encore », « …, ferme-en une d'abord »). */
    private static final Pattern IMPERATIFS_TU = Pattern.compile(
            "(?:^|[,;.!?•·]\\s+)(?:clique|choisis|attends|réessaie|vise|approche|rouvre|regarde|indique|libère|prends"
                    + "|ouvre|vérifie|dépose|retire|essaie|patiente|pose|ferme|garde|reprends|lis|mise la)(?![\\p{L}\\p{N}_])",
            Pattern.CASE_INSENSITIVE);

    /**
     * Le joueur est vouvoyé partout, sans exception : aucun texte du casino (messages.yml, clé par clé, listes comprises, puis les
     * autres fichiers livrés) n'emploie « tu », « ton », « ta », « tes », « toi », « te », « t' » ni un impératif au tutoiement
     * (« Clique », « Choisis », « Attends », « Réessaie »…).
     */
    @Test
    void personneNEstTutoye() throws Exception {
        int lus = 0;
        List<String> fautes = new java.util.ArrayList<>();
        for (String fichier : List.of("/messages.yml", "/config.yml", "/modeles.yml", "/jeux/cascade.yml", "/jeux/machine-a-sous.yml",
                "/jeux/roulette.yml", "/menus/boutique.yml", "/menus/gains.yml", "/menus/pile-ou-face.yml", "/menus/proprietaire.yml",
                "/menus/tapis.yml")) {
            try (InputStream flux = MessagesTest.class.getResourceAsStream(fichier)) {
                assertTrue(flux != null, fichier + " livré");
                YamlConfiguration livre = new YamlConfiguration();
                livre.loadFromString(new String(flux.readAllBytes(), StandardCharsets.UTF_8));
                for (String cle : livre.getKeys(true)) {
                    Object valeur = livre.get(cle);
                    List<String> textes = new java.util.ArrayList<>();
                    if (valeur instanceof String texte) {
                        textes.add(texte);
                    } else if (valeur instanceof List<?> lignes) {
                        lignes.forEach(ligne -> textes.add(String.valueOf(ligne)));
                    }
                    for (String texte : textes) {
                        lus++;
                        String lu = CODES_ET_VARIABLES.matcher(texte).replaceAll("");
                        if (PRONOMS_TU.matcher(lu).find() || IMPERATIFS_TU.matcher(lu).find()) {
                            fautes.add(fichier + " " + cle + " : " + texte);
                        }
                    }
                }
            }
        }
        assertTrue(lus > 500, "les textes du casino se lisent : " + lus);
        assertEquals(List.of(), fautes, "des textes tutoient encore le joueur");
    }

    /** Le vouvoiement se lit vraiment dans des textes qu'on tutoyait avant : refus, erreurs, menus, fenêtre de la caisse. */
    /** Une phrase longue d'infobulle se coupe aux espaces, sans dépasser la largeur, et chaque ligne garde la couleur en cours. */
    @Test
    void unTexteCoupeGardeSaCouleurEtNeDepassePasLaLargeur() {
        assertEquals(List.of("&7Il vous faut une île pour acheter", "&7une décoration du casino."),
                Messages.couper("&7Il vous faut une île pour acheter une décoration du casino.", 36));
        assertEquals(List.of("&7Vous avez déjà acheté une", "&7décoration, la prochaine se", "&7débloque &edans 6 j 23 h&7."),
                Messages.couper("&7Vous avez déjà acheté une décoration, la prochaine se débloque &edans 6 j 23 h&7.", 30));
        assertEquals(List.of("&aCourt."), Messages.couper("&aCourt.", 36));
        assertEquals(List.of("&7un &edeux", "&etrois"), Messages.couper("&7un &edeux trois", 8));
        assertEquals(List.of(), Messages.couper("", 36));
    }

    @Test
    void lesTextesDuCasinoVouvoient(@TempDir File dossier) throws Exception {
        Messages m = depuis(dossier, "{}\n");
        assertTrue(m.brut(Refus.A_CONFIRMER.cle(), Map.of("mise", "5 000")).contains("Cliquez encore pour miser"));
        assertTrue(m.brut("refus.solde", Map.of()).startsWith("&7Il vous faut"));
        assertTrue(m.brut("refus.jetons-max", Map.of()).contains("Vous avez déjà posé tous vos jetons"));
        assertTrue(m.brut("erreur.commande-permission", Map.of()).startsWith("&7Vous n'avez pas"));
        assertTrue(m.brut("erreur.commande-aucune-machine", Map.of()).contains("approchez-vous et regardez-la"));
        assertTrue(m.brut("succes.duel-gagne", Map.of()).contains("vous gagnez contre"));
        assertTrue(m.brut("info.resume-connexion", Map.of()).contains("Pendant votre absence"));
        assertTrue(m.brut("alerte.retrait-garde", Map.of()).contains("gardé pour vous, versé à votre prochaine connexion"));
        assertTrue(m.brut("sous-titres.pas-au-sol", Map.of()).contains("Posez-la au sol"));
        assertTrue(m.liste("menus.pile-ou-face.entete.description-choix").get(1).contains("Choisissez votre mise, puis votre"));
        assertTrue(m.liste("menus.tapis.mise.description-jetons").get(2).contains("Vos jetons"));
        assertTrue(m.liste("dialogue.caisse.titre").get(1).contains("toutes vos machines"));
    }

    /** Un texte tapé par le joueur, repris dans la raison d'un refus, se montre tel quel : ses codes & ne colorent rien. */
    @Test
    void unTexteTapeNePassePasParLesCodesDeCouleur(@TempDir File dossier) throws Exception {
        Messages m = depuis(dossier, "{}\n");
        net.kyori.adventure.text.Component raison = m.texteAvec("erreur.prix-invalide", Map.of(), "saisie",
                net.kyori.adventure.text.Component.text("&k&l12abc"));
        String plat = PlainTextComponentSerializer.plainText().serialize(raison);
        assertTrue(plat.startsWith("&k&l12abc n'est pas un montant valable"), plat);
        assertFalse(net.kyori.adventure.text.serializer.gson.GsonComponentSerializer.gson().serialize(raison).contains("obfuscated\":true"),
                "le texte tapé n'est pas brouillé");
    }

    /** Les textes du Pile ou Face : livrés, sans « label : texte », les gains finissant par la ligne de la monnaie. */
    @Test
    void lesTextesDuPileOuFaceSontLivres(@TempDir File dossier) throws Exception {
        Messages messages = depuis(dossier, "{}\n");
        List<String> cles = List.of("noms.modeles.casino_pile_ou_face", "noms.pile-ou-face", "noms.cotes.pile", "noms.cotes.face",
                "succes.duel-gagne", "info.duel-ouvert", "info.duel-expire", "info.duel-annule", "info.duel-ferme",
                "alerte.duel-gain-garde", "alerte.duel-mise-gardee", "erreur.derniere-mise", "sous-titres.duel-accepte",
                "sous-titres.duel-releve", "resultat-pile-ou-face.gagne.titre", "resultat-pile-ou-face.gagne.sous-titre",
                "resultat-pile-ou-face.perdu.sous-titre", "menus.proprietaire.mise.nom-pile-ou-face",
                "menus.proprietaire.caisse.commission-pile-ou-face", "menus.pile-ou-face.titre", "menus.pile-ou-face.entete.nom-choix",
                "menus.pile-ou-face.entete.nom-accepter", "menus.pile-ou-face.entete.nom-mien", "menus.pile-ou-face.mise.nom",
                "menus.pile-ou-face.mise.nom-choisie", "menus.pile-ou-face.cote.nom", "menus.pile-ou-face.cote.nom-pris",
                "menus.pile-ou-face.cote.nom-mien", "menus.pile-ou-face.cote.nom-libre", "menus.pile-ou-face.annuler.nom",
                "menus.pile-ou-face.refus-reglages", "menus.reglages-pile-ou-face.titre", "menus.reglages-pile-ou-face.entete.nom",
                "menus.reglages-pile-ou-face.mise.nom-activee", "menus.reglages-pile-ou-face.mise.nom-eteinte",
                "menus.reglages-pile-ou-face.commission.nom", "menus.reglages-pile-ou-face.retour.nom");
        for (String cle : cles) {
            String texte = messages.brut(cle, Map.of());
            assertFalse(texte.isEmpty(), cle);
            assertFalse(texte.contains(":"), cle + " : " + texte);
        }
        for (String cle : List.of("menus.proprietaire.mise.description-pile-ou-face", "menus.pile-ou-face.entete.description-choix",
                "menus.pile-ou-face.entete.description-accepter", "menus.pile-ou-face.entete.description-mien",
                "menus.pile-ou-face.mise.description", "menus.pile-ou-face.mise.description-choisie",
                "menus.pile-ou-face.cote.description", "menus.pile-ou-face.cote.description-accepter",
                "menus.pile-ou-face.annuler.description", "menus.reglages-pile-ou-face.entete.description",
                "menus.reglages-pile-ou-face.mise.description-activee", "menus.reglages-pile-ou-face.mise.description-eteinte",
                "menus.reglages-pile-ou-face.commission.description")) {
            List<String> lignes = messages.liste(cle);
            assertFalse(lignes.isEmpty(), cle);
            for (String ligne : lignes) {
                assertFalse(ligne.contains(":"), cle + " : " + ligne);
            }
        }
        // vides à dessein : rien dans le chat du perdant, pas de titre au perdant
        assertEquals("", messages.brut("info.duel-perdu", Map.of()));
        assertEquals("", messages.brut("resultat-pile-ou-face.perdu.titre", Map.of()));
        // un gain finit par la ligne de la monnaie, une seule fois
        String fin = "&8• &a+25 000 SHCoins &7(/money)";
        for (String cle : List.of("succes.duel-gagne", "info.duel-expire", "info.duel-annule", "info.duel-ferme",
                "resultat-pile-ou-face.gagne.sous-titre")) {
            Map<String, String> v = Map.of("gain", "25 000", "montant", "25 000", "cote", "Face", "adversaire", "BOB");
            String texte = messages.brut(cle, v);
            assertTrue(texte.endsWith(fin), cle + " : " + texte);
            assertEquals(texte.indexOf(fin), texte.lastIndexOf(fin), cle);
        }
        // les interrupteurs : vert « ACTIVÉE », rouge « ÉTEINTE » (une mise)
        assertTrue(messages.liste("menus.reglages-pile-ou-face.mise.description-activee").get(1).equals("&a&lACTIVÉE"));
        assertTrue(messages.liste("menus.reglages-pile-ou-face.mise.description-eteinte").get(1).equals("&c&lÉTEINTE"));
        assertTrue(messages.brut("menus.reglages-pile-ou-face.mise.nom-activee", Map.of("mise", "5 000")).startsWith("§a")
                || messages.brut("menus.reglages-pile-ou-face.mise.nom-activee", Map.of("mise", "5 000")).startsWith("&a"));
        assertTrue(messages.brut("menus.reglages-pile-ou-face.mise.nom-eteinte", Map.of("mise", "5 000")).startsWith("&c")
                || messages.brut("menus.reglages-pile-ou-face.mise.nom-eteinte", Map.of("mise", "5 000")).startsWith("§c"));
    }

    /**
     * Une ligne que ses variables vident ne se montre pas : la ligne {barre} d'un en-tête hors d'une attente ne laisse pas de
     * trou. Une ligne vide écrite à dessein, elle, reste.
     */
    @Test
    void uneLigneQueSesVariablesVidentNeSeMontrePas(@TempDir File dossier) throws Exception {
        Messages m = depuis(dossier, "liste:\n  - \"&7Un\"\n  - \"{barre}\"\n  - \"&c{barre}\"\n  - \"\"\n  - \"&7Deux\"\n");
        List<String> sans = m.lignesSansVides("liste", Map.of("barre", "")).stream()
                .map(l -> PlainTextComponentSerializer.plainText().serialize(l)).toList();
        assertEquals(List.of("Un", "", "Deux"), sans, "les deux lignes vidées partent, la ligne vide du fichier reste");
        List<String> avec = m.lignesSansVides("liste", Map.of("barre", "|||")).stream()
                .map(l -> PlainTextComponentSerializer.plainText().serialize(l)).toList();
        assertEquals(List.of("Un", "|||", "|||", "", "Deux"), avec);
        assertEquals(5, m.lignes("liste", Map.of("barre", "")).size(), "lignes() garde toutes les lignes");
        // l'en-tête livré du tapis : sa ligne de barre se montre pendant les mises, jamais au repos
        Messages livre = depuis(dossier, "{}\n");
        Map<String, String> mises = Map.of("jeton", "5 000", "jetons", "2", "max", "10", "jetons-table", "4", "barre", "&a&l|||");
        Map<String, String> repos = Map.of("jeton", "5 000", "jetons", "0", "max", "10", "jetons-table", "0", "barre", "");
        assertEquals(livre.lignes("menus.tapis.entete.description", mises).size() - 1,
                livre.lignesSansVides("menus.tapis.entete.description", repos).size(), "au repos : une ligne de moins");
        assertEquals(livre.lignes("menus.tapis.entete.description", mises).size(),
                livre.lignesSansVides("menus.tapis.entete.description", mises).size(), "pendant les mises : toutes les lignes");
        assertTrue(livre.liste("menus.tapis.entete.description").contains("{barre}"));
        assertTrue(livre.liste("menus.pile-ou-face.entete.description-mien").contains("{barre}"));
        assertTrue(livre.liste("menus.pile-ou-face.entete.description-accepter").contains("{barre}"));
    }
}
