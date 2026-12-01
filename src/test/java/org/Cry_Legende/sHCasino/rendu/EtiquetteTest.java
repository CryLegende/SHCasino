package org.Cry_Legende.sHCasino.rendu;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.jeux.sous.ProfilSous;
import org.Cry_Legende.sHCasino.jeux.sous.Symbole;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EtiquetteTest {

    private static final String INSECABLE = " ";
    private static final UUID ILE = new UUID(1, 1);
    private static final UUID LAPRAI = new UUID(7, 7);

    private static Messages messages(File dossier) throws Exception {
        File fichier = new File(dossier, "messages.yml");
        Files.writeString(fichier.toPath(), "{}\n", StandardCharsets.UTF_8);
        try (InputStream copie = EtiquetteTest.class.getResourceAsStream("/messages.yml")) {
            return Messages.charger(fichier, copie);
        }
    }

    private static List<String> lignes(Messages messages, Etiquette.Etat etat, String nomRecord) {
        return List.of(PlainTextComponentSerializer.plainText().serialize(Etiquette.texte(messages, etat, nomRecord)).split("\n", -1));
    }

    private static Etiquette.Etat etat(long recordGain, UUID recordJoueur, boolean couverte) {
        return new Etiquette.Etat(true, "Machine à sous Classique", 500_000, 500, 0.933236, recordGain, recordJoueur, couverte);
    }

    /** Le profil classique livré : charbon 2 et diamant 1, trois pareils ×1,5 et ×5, deux premiers ×1 et ×2. */
    private static ProfilSous classique() throws Exception {
        return ProfilSous.creer("classique", "Classique", List.of(new Symbole("charbon", "minecraft:coal", "Charbon"),
                        new Symbole("diamant", "minecraft:diamond", "Diamant")), new int[]{2, 1}, new int[]{150, 500},
                new int[]{100, 200}, BigDecimal.valueOf(85), new BigDecimal("97.5"));
    }

    @Test void uneMachineOuverteSePresente(@TempDir File dossier) throws Exception {
        assertEquals(List.of("Machine à sous Classique", "Mise 5" + INSECABLE + "000 · jusqu'à ×5",
                        "Rend 93,3" + INSECABLE + "% des mises", "Clic droit pour jouer"),
                lignes(messages(dossier), etat(0, null, true), null));
    }

    @Test void uneCaisseQuiNeCouvrePasDitCaisseVide(@TempDir File dossier) throws Exception {
        List<String> lignes = lignes(messages(dossier), etat(0, null, false), null);
        assertEquals("Caisse vide", lignes.get(lignes.size() - 1));
        assertFalse(lignes.contains("Clic droit pour jouer"));
    }

    @Test void leRecordDitSonGagnant(@TempDir File dossier) throws Exception {
        List<String> lignes = lignes(messages(dossier), etat(25_000_000, LAPRAI, true), "LAPRAI");
        assertEquals(5, lignes.size(), lignes.toString());
        assertEquals("Record 250" + INSECABLE + "000 par LAPRAI", lignes.get(3), "juste avant la dernière ligne");
        assertEquals("Clic droit pour jouer", lignes.get(4));
    }

    /** Le nom du gagnant inconnu du serveur : le record se dit sans lui. */
    @Test void unRecordSansNomSeDitSeul(@TempDir File dossier) throws Exception {
        List<String> lignes = lignes(messages(dossier), etat(25_000_000, LAPRAI, false), null);
        assertEquals(List.of("Machine à sous Classique", "Mise 5" + INSECABLE + "000 · jusqu'à ×5",
                "Rend 93,3" + INSECABLE + "% des mises", "Record 250" + INSECABLE + "000", "Caisse vide"), lignes);
    }

    @Test void sansRecordPasDeLigne(@TempDir File dossier) throws Exception {
        List<String> lignes = lignes(messages(dossier), etat(0, null, true), "LAPRAI");
        assertEquals(4, lignes.size(), lignes.toString());
        assertTrue(lignes.stream().noneMatch(l -> l.startsWith("Record")), lignes.toString());
    }

    @Test void leRetourNeSArronditJamaisVersLeHaut() {
        assertEquals("93,3" + INSECABLE + "%", Etiquette.pourcent(0.933236));
        assertEquals("95" + INSECABLE + "%", Etiquette.pourcent(0.95));
        assertEquals("97,4" + INSECABLE + "%", Etiquette.pourcent(0.97499));
        assertEquals("92,5" + INSECABLE + "%", Etiquette.pourcent(25 / 27.0 - 0.000_9), "0,9250… reste à 92,5");
        assertEquals("100" + INSECABLE + "%", Etiquette.pourcent(1));
    }

    @Test void aucuneLigneNEstUnLabelDeuxPoints(@TempDir File dossier) throws Exception {
        Messages messages = messages(dossier);
        for (Etiquette.Etat etat : List.of(etat(0, null, true), etat(0, null, false), etat(25_000_000, LAPRAI, true),
                etat(25_000_000, LAPRAI, false))) {
            for (String ligne : lignes(messages, etat, etat.recordGain() > 0 && etat.couverte() ? "LAPRAI" : null)) {
                assertFalse(ligne.isBlank(), etat.toString());
                assertFalse(ligne.contains(":"), "pas de « label : texte » : " + ligne);
                assertFalse(ligne.contains("{"), "variable pas remplacée : " + ligne);
            }
        }
    }

    // --- au-delà du brief --------------------------------------------------------------------------------------------

    /**
     * La caisse couvre une machine quand ce qu'elle a de disponible paie le plus gros gain à sa mise, le test même de
     * ServiceParties.jouer : au seuil elle joue, un centime dessous non, et la réserve des parties en cours ne compte pas.
     */
    @Test void laCouvertureEstLePlusGrosGainALaMise() {
        long seuil = Etiquette.couverture(500_000, 500);
        assertEquals(ProfilSous.gain(500_000, 500), seuil);
        assertEquals(2_500_000, seuil);
        assertTrue(Etiquette.couverte(new Caisse(ILE, seuil), 500_000, 500));
        assertFalse(Etiquette.couverte(new Caisse(ILE, seuil - 1), 500_000, 500));
        assertFalse(Etiquette.couverte(null, 500_000, 500), "une île sans caisse ne joue pas");
        Caisse reservee = new Caisse(ILE, seuil);
        assertTrue(reservee.reserver(1));
        assertFalse(Etiquette.couverte(reservee, 500_000, 500), "la réserve d'une partie en cours n'est pas disponible");
    }

    /** L'état se lit sur la machine, son profil et la caisse de son île ; « Caisse vide » au même seuil que la partie. */
    @Test void lEtatSeLitSurLaMachineSonProfilEtSaCaisse() throws Exception {
        ProfilSous profil = classique();
        Machine machine = new Machine(3, new CleBloc("superiorworld", 1, 64, 1), "casino_machine_classique", ILE, true, 500_000,
                "classique", null, new Machine.RecordGain(1_500_000, LAPRAI, 99L), 0L);
        Etiquette.Etat etat = Etiquette.etat(machine, "La Chance", profil, new Caisse(ILE, 2_500_000));
        assertEquals(new Etiquette.Etat(true, "La Chance", 500_000, 500, profil.retour(), 1_500_000, LAPRAI, true), etat);
        assertFalse(Etiquette.etat(machine, "La Chance", profil, new Caisse(ILE, 2_499_999)).couverte());
        assertFalse(Etiquette.etat(machine, "La Chance", profil, null).couverte());
        assertFalse(Etiquette.etat(machine, "La Chance", null, new Caisse(ILE, 99_000_000)).couverte(),
                "sans profil, la machine ne joue pas");
        assertEquals(etat, Etiquette.etat(machine, "La Chance", profil, new Caisse(ILE, 2_500_000)),
                "un état relu sans changement est égal : aucun paquet");
    }
}
