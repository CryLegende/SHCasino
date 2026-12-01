package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.Planificateur;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.argent.ComptesFactices;
import org.Cry_Legende.sHCasino.argent.PorteMonnaie;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.caisse.Taxe;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.Cry_Legende.sHCasino.ile.FermetureIle;
import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.Cry_Legende.sHCasino.jeux.sous.ProfilSous;
import org.Cry_Legende.sHCasino.jeux.sous.Symbole;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.machines.Registre;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServicePartiesTest {

    static final UUID ILE = new UUID(1, 1), A = new UUID(2, 1), B = new UUID(2, 2);
    static final ServiceParties.Regles SANS_CONFIRMATION = new ServiceParties.Regles(new BigDecimal("2"), false, 5, 250, 300);
    static final ServiceParties.Regles AVEC_CONFIRMATION = new ServiceParties.Regles(new BigDecimal("2"), true, 5, 250, 300);
    static final List<Symbole> S = List.of(new Symbole("charbon", "minecraft:coal", "Charbon"), new Symbole("fer", "minecraft:iron_ingot", "Fer"),
            new Symbole("or", "minecraft:gold_ingot", "Or"), new Symbole("diamant", "minecraft:diamond", "Diamant"),
            new Symbole("etoile", "minecraft:nether_star", "Étoile du Nether"));
    // poids cumulés : charbon 0-31, fer 32-57, or 58-77, diamant 78-91, étoile 92-99 ; gain maximum ×100
    static final int[] GAGNE_X5 = {0, 10, 31}, PERDU = {0, 40, 99};

    static ProfilSous classique() throws ProfilInvalide {
        return ProfilSous.creer("classique", "Classique", S, new int[]{32, 26, 20, 14, 8}, new int[]{500, 1000, 2000, 4000, 10000},
                new int[]{100, 150, 150, 300, 500}, new BigDecimal("85"), new BigDecimal("97.5"));
    }

    static final class Horloge implements Planificateur {
        final List<Runnable> taches = new ArrayList<>();
        final List<Integer> delais = new ArrayList<>();
        long ms = 1_000;
        public void apres(int ticks, Runnable action) { delais.add(ticks); taches.add(action); }
        void toutFinir() { List<Runnable> l = List.copyOf(taches); taches.clear(); l.forEach(Runnable::run); }
    }

    static final class Suivi implements ServiceParties.Suites {
        final List<ServiceParties.Fin> fins = new ArrayList<>();
        final List<Boolean> versements = new ArrayList<>();
        public void fin(ServiceParties.Fin f) { fins.add(f); }
        public void versement(ServiceParties.Fin f, boolean verse) { versements.add(verse); }
    }

    final List<List<Operation>> lots = new ArrayList<>();
    final ComptesFactices comptes = new ComptesFactices();
    final Horloge horloge = new Horloge();
    final Caisses caisses = new Caisses();
    final Verrous verrous = new Verrous();
    final Confirmations confirmations = new Confirmations(() -> horloge.ms);
    final List<String> journal = new ArrayList<>();
    boolean ecritureSaine = true;
    GainsDus gains;

    ServiceParties service(int... tirages) {
        return service(Tirage.suite(tirages));
    }

    ServiceParties service(Tirage tirage) {
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lots::add);
        gains = new GainsDus(ecrivain, comptes, () -> horloge.ms, m -> { });
        return new ServiceParties(caisses, comptes, gains, ecrivain, verrous, confirmations, horloge, tirage,
                () -> horloge.ms, () -> ecritureSaine, "opale", journal::add);
    }

    static Machine machine(long id) {
        return machine(id, 500_000);
    }

    static Machine machine(long id, long mise) {
        return new Machine(id, new CleBloc("superiorworld", (int) id, 64, 0), "casino_machine_classique", ILE, true, mise,
                "classique", null, Machine.RecordGain.AUCUN, 0L);
    }

    static int[] suite(int[]... parties) {
        return Arrays.stream(parties).flatMapToInt(Arrays::stream).toArray();
    }

    Caisse caisse() { return caisses.existante(ILE).orElseThrow(); }

    /** Toutes les lignes écrites, dans l'ordre. */
    List<Operation> ecrites() {
        return lots.stream().flatMap(List::stream).toList();
    }

    @Test void unePartieGagneeEstRegleeAuClicEtPayeeALaFin() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Machine m = machine(1);
        Suivi suivi = new Suivi();
        ServiceParties.Resultat r = service(GAGNE_X5).jouer(A, m, classique(), SANS_CONFIRMATION, 28, suivi);
        assertTrue(r.accepte());
        assertEquals(2_500_000, r.gain());
        assertEquals(100_000_000 - 2_500_000 + 490_000, caisse().solde());
        assertEquals(0, caisse().reserve(), "rien n'est réservé pendant l'animation");
        assertEquals(500_000L, comptes.solde(A), "mise prise, gain pas encore versé");
        assertTrue(m.occupee());
        assertEquals(List.of(28), horloge.delais);
        assertEquals(1, lots.size(), "une partie = un seul groupe");
        List<Operation> groupe = lots.get(0);
        assertEquals(4, groupe.size());
        Operation.GainDuCree du = (Operation.GainDuCree) groupe.get(0);
        assertEquals(new Operation.GainDuCree(du.id(), A, 2_500_000, "partie", r.partieId(), 1_000L), du);
        assertEquals(new Operation.PartieJouee(r.partieId(), 1, ILE, A, Modeles.MACHINE_A_SOUS, 500_000, 10_000, 2_500_000,
                "trois:charbon charbon charbon charbon", 1_000L), groupe.get(1));
        assertEquals(new Operation.SoldeCaisse(ILE, caisse().solde(), 1_000L), groupe.get(2));
        assertEquals(2_500_000, ((Operation.MachineEcrite) groupe.get(3)).recordGain());
        horloge.toutFinir();
        assertFalse(m.occupee());
        assertEquals(3_000_000L, comptes.solde(A));
        assertEquals(List.of(true), suivi.versements);
        assertEquals(1, suivi.fins.size());
        assertEquals(List.of(new Operation.GainDuSolde(du.id())), lots.get(1));
        assertEquals(0, (3_000_000 - 1_000_000) + (caisse().solde() - 100_000_000) + 10_000, "joueur + caisse + taxe = 0");
    }

    /** Les règles d'une partie viennent de config.yml : taxe, confirmation et temps du clic maintenu. */
    @Test void lesReglesViennentDeLaConfiguration() throws Exception {
        YamlConfiguration c = new YamlConfiguration();
        c.load(new InputStreamReader(ServicePartiesTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        assertEquals(new ServiceParties.Regles(new BigDecimal("2"), true, 5, 250, 300), ServiceParties.Regles.de(Settings.lire(c)));
    }

    @Test void unePartiePerdueVaALaCaisseMoinsLaTaxe() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Suivi suivi = new Suivi();
        ServiceParties.Resultat r = service(PERDU).jouer(A, machine(1), classique(), SANS_CONFIRMATION, 28, suivi);
        assertEquals(0, r.gain());
        assertEquals(100_490_000, caisse().solde());
        assertEquals(500_000L, comptes.solde(A));
        assertEquals(1, lots.size());
        assertEquals(2, lots.get(0).size(), "la partie et la caisse : ni gain dû, ni record");
        horloge.toutFinir();
        assertEquals(List.of(), suivi.versements);
        assertEquals(1, suivi.fins.size());
    }

    @Test void unGainPlusPetitQueLeRecordNEcritPasLaMachine() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Machine m = machine(1);
        m.record(new Machine.RecordGain(50_000_000, B, 5L));
        service(GAGNE_X5).jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi());
        assertEquals(3, lots.get(0).size());
        assertEquals(50_000_000, m.record().gain());
    }

    @Test void caisseTropPetiteRefuseSansRienToucher() throws Exception {
        caisses.de(ILE).deposer(49_999_999);
        comptes.soldes.put(A, 1_000_000L);
        Machine m = machine(1);
        assertEquals(Refus.CAISSE, service().jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).refus());
        assertEquals(49_999_999, caisse().solde());
        assertEquals(0, caisse().reserve());
        assertEquals(1_000_000L, comptes.solde(A));
        assertTrue(lots.isEmpty());
        assertFalse(m.occupee());
    }

    @Test void caisseQuiCouvreJusteLeGainMaximumAccepte() throws Exception {
        caisses.de(ILE).deposer(50_000_000);
        comptes.soldes.put(A, 1_000_000L);
        assertTrue(service(PERDU).jouer(A, machine(1), classique(), SANS_CONFIRMATION, 28, new Suivi()).accepte());
    }

    @Test void ileSansCaisseRefuseSansEnCreer() throws Exception {
        comptes.soldes.put(A, 1_000_000L);
        assertEquals(Refus.CAISSE, service().jouer(A, machine(1), classique(), SANS_CONFIRMATION, 28, new Suivi()).refus());
        assertTrue(caisses.existante(ILE).isEmpty());
    }

    @Test void soldeTropPetitRefuseSansReserve() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 499_999L);
        assertEquals(Refus.SOLDE, service().jouer(A, machine(1), classique(), SANS_CONFIRMATION, 28, new Suivi()).refus());
        assertEquals(0, caisse().reserve());
        assertEquals(499_999L, comptes.solde(A));
    }

    /** L'économie lève en lisant le solde : rien n'a bougé, la partie est refusée sans réserve ni verrou. */
    @Test void soldeIllisibleRefuseSansReserve() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        comptes.planteSolde = true;
        Machine m = machine(1);
        assertEquals(Refus.SOLDE, service().jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).refus());
        assertEquals(0, caisse().reserve());
        assertFalse(m.occupee());
        assertTrue(lots.isEmpty());
        assertEquals(1, journal.size(), journal.toString());
    }

    @Test void premierClicDemandeConfirmationSansRienPrendre() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 2_000_000L);
        ServiceParties s = service(suite(PERDU, PERDU));
        Machine m = machine(1);
        assertEquals(Refus.A_CONFIRMER, s.jouer(A, m, classique(), AVEC_CONFIRMATION, 28, new Suivi()).refus());
        assertEquals(0, caisse().reserve());
        assertEquals(2_000_000L, comptes.solde(A));
        assertTrue(lots.isEmpty());
        assertFalse(m.occupee());
        horloge.ms += 4_000;
        assertTrue(s.jouer(A, m, classique(), AVEC_CONFIRMATION, 28, new Suivi()).accepte(), "second clic dans les 5 s");
        horloge.toutFinir();
        horloge.ms += 60_000;
        assertTrue(s.jouer(A, m, classique(), AVEC_CONFIRMATION, 28, new Suivi()).accepte(), "déjà confirmée, chaque clic joue");
    }

    /**
     * Le même tick : B sur la machine de A voit « Machine occupée » ; le second clic de A au même instant est le même clic
     * répété (clic maintenu ou double évènement) et ne se montre pas ; un vrai second clic de A pendant sa partie voit
     * « Tour en cours ». Personne ne paie rien de plus, rien n'est réservé.
     */
    @Test void deuxClicsMemeTick() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        comptes.soldes.put(B, 1_000_000L);
        ServiceParties s = service(suite(PERDU, PERDU));
        Machine m = machine(1);
        assertTrue(s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).accepte());
        assertEquals(Refus.OCCUPEE, s.jouer(B, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).refus());
        assertEquals(1_000_000L, comptes.solde(B));
        assertEquals(Refus.MAINTENU, s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).refus());
        horloge.ms += 400;
        assertEquals(Refus.TOUR_EN_COURS, s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).refus());
        assertEquals(500_000L, comptes.solde(A), "une seule mise prise");
        assertEquals(0, caisse().reserve());
        assertEquals(1, lots.size());
        horloge.toutFinir();
        assertTrue(s.jouer(B, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).accepte());
    }

    @Test void unSeulTourParJoueur() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        ServiceParties s = service(PERDU);
        assertTrue(s.jouer(A, machine(1), classique(), SANS_CONFIRMATION, 28, new Suivi()).accepte());
        assertEquals(Refus.TOUR_EN_COURS, s.jouer(A, machine(2), classique(), SANS_CONFIRMATION, 28, new Suivi()).refus());
        assertEquals(500_000L, comptes.solde(A));
    }

    @Test void retraitRefuseRendLaReserve() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        comptes.refuseRetrait = true;
        Machine m = machine(1);
        assertEquals(Refus.SOLDE, service().jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).refus());
        assertEquals(0, caisse().reserve());
        assertEquals(100_000_000, caisse().solde());
        assertEquals(1_000_000L, comptes.solde(A), "rien n'est pris au joueur");
        assertFalse(m.occupee());
        assertTrue(lots.isEmpty());
    }

    @Test void retraitQuiLeveRendLaReserve() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        comptes.planteRetrait = true;
        Machine m = machine(1);
        assertEquals(Refus.SOLDE, service().jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).refus());
        assertEquals(0, caisse().reserve());
        assertEquals(100_000_000, caisse().solde());
        assertEquals(1_000_000L, comptes.solde(A), "rien n'est pris au joueur");
        assertEquals(1, journal.size());
        assertTrue(lots.isEmpty());
        assertFalse(m.occupee());
        assertFalse(verrous.joue(A), "le joueur peut rejouer");
    }

    @Test void tirageEnPanneRendLaReserveEtLaMise() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Machine m = machine(1);
        ServiceParties s = service();   // aucune valeur : le tirage lève
        assertThrows(IllegalStateException.class, () -> s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()));
        assertEquals(0, caisse().reserve());
        assertEquals(100_000_000, caisse().solde());
        assertEquals(1_000_000L, comptes.solde(A), "mise rendue par un gain dû « remboursement »");
        assertEquals("remboursement", ((Operation.GainDuCree) lots.get(0).get(0)).raison());
        assertEquals(List.of(List.of(new Operation.GainDuSolde(((Operation.GainDuCree) lots.get(0).get(0)).id()))), lots.subList(1, 2));
        assertTrue(ecrites().stream().noneMatch(op -> op instanceof Operation.PartieJouee), "aucune ligne de partie");
        assertFalse(m.occupee());
        assertFalse(verrous.joue(A));
        assertEquals(0, gains.totalDu(A));
    }

    /** La fin de la partie attend le temps que demande son tirage (les rouleaux du suspense durent plus longtemps). */
    @Test void laFinSuitLaDureeDuTirage() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Machine m = machine(1);
        Suivi suivi = new Suivi();
        ServiceParties.Resultat r = service(GAGNE_X5).jouer(A, m, classique(), SANS_CONFIRMATION,
                t -> t.combinaison().startsWith("trois:") ? 40 : 10, suivi);
        assertTrue(r.accepte());
        assertEquals(List.of(40), horloge.delais);
        assertTrue(m.occupee(), "la machine reste prise jusqu'à la fin");
        horloge.toutFinir();
        assertFalse(m.occupee());
        assertEquals(1, suivi.fins.size());
    }

    /** Une durée qui lève, juste après le tirage, rend la réserve et la mise comme un tirage en panne. */
    @Test void uneDureeQuiLeveRendLaReserveEtLaMise() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Machine m = machine(1);
        ServiceParties s = service(GAGNE_X5);
        IllegalStateException panne = new IllegalStateException("durée illisible");
        assertSame(panne, assertThrows(IllegalStateException.class, () -> s.jouer(A, m, classique(), SANS_CONFIRMATION, t -> {
            throw panne;
        }, new Suivi())));
        assertEquals(0, caisse().reserve());
        assertEquals(100_000_000, caisse().solde());
        assertEquals(1_000_000L, comptes.solde(A), "mise rendue par un gain dû « remboursement »");
        assertEquals("remboursement", ((Operation.GainDuCree) lots.get(0).get(0)).raison());
        assertTrue(ecrites().stream().noneMatch(op -> op instanceof Operation.PartieJouee), "aucune ligne de partie");
        assertTrue(horloge.delais.isEmpty(), "aucune fin planifiée");
        assertFalse(m.occupee());
        assertFalse(verrous.joue(A));
        assertEquals(0, gains.totalDu(A));
    }

    /** Le joueur ne peut pas recevoir son remboursement tout de suite : il reste dû, en base, jusqu'à sa connexion. */
    @Test void tirageEnPanneAvecVersementRefuseGardeLeRemboursementDu() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        comptes.refuseDepot = true;
        ServiceParties s = service();
        assertThrows(IllegalStateException.class, () -> s.jouer(A, machine(1), classique(), SANS_CONFIRMATION, 28, new Suivi()));
        assertEquals(0, caisse().reserve());
        assertEquals(500_000L, comptes.solde(A));
        assertEquals(500_000, gains.totalDu(A), "la mise est due au joueur");
        assertInstanceOf(Operation.GainDuCree.class, ecrites().get(ecrites().size() - 1), "sa ligne est remise en base");
        comptes.refuseDepot = false;
        gains.connexion(A);
        assertEquals(1_000_000L, comptes.solde(A));
        assertEquals(0, gains.totalDu(A));
    }

    @Test void laPauseDuStaffRefuseAvantToutSansToucherALArgent() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Machine m = machine(1);
        ServiceParties s = service();
        s.pause(() -> true);
        assertEquals(Refus.PAUSE, s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).refus());
        assertEquals(1_000_000L, comptes.solde(A));
        assertTrue(lots.isEmpty());
        assertFalse(m.occupee());
        s.pause(() -> false);
        assertNotEquals(Refus.PAUSE, s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).refus());
    }

    @Test void ecritureEnPanneRefuseAvantTout() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        ecritureSaine = false;
        Machine m = machine(1);
        assertEquals(Refus.BASE, service().jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).refus());
        assertEquals(0, caisse().reserve());
        assertEquals(1_000_000L, comptes.solde(A));
        assertTrue(lots.isEmpty());
        assertFalse(m.occupee());
    }

    @Test void joueurPartiPendantLeTourEstPayeUneFoisALaConnexion() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Machine m = machine(1);
        Suivi suivi = new Suivi();
        service(GAGNE_X5).jouer(A, m, classique(), SANS_CONFIRMATION, 28, suivi);
        comptes.horsLigne.add(A);
        horloge.toutFinir();
        assertEquals(List.of(false), suivi.versements);
        assertEquals(500_000L, comptes.solde(A));
        assertFalse(m.occupee());
        comptes.horsLigne.remove(A);
        gains.connexion(A);
        gains.connexion(A);
        assertEquals(3_000_000L, comptes.solde(A));
    }

    /**
     * Partie gagnée dont le versement est refusé à la fin, puis lève à la connexion suivante : le gain reste dû, sans
     * jamais être versé ni perdu, puis il est payé une seule fois.
     */
    @Test void unGainDontLeVersementEchoueResteDuEtNEstPayeQuUneFois() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Machine m = machine(1);
        Suivi suivi = new Suivi();
        service(GAGNE_X5).jouer(A, m, classique(), SANS_CONFIRMATION, 28, suivi);
        comptes.refuseDepot = true;
        horloge.toutFinir();
        assertEquals(List.of(false), suivi.versements);
        assertFalse(m.occupee());
        assertEquals(500_000L, comptes.solde(A));
        assertEquals(2_500_000, gains.totalDu(A));
        comptes.refuseDepot = false;
        comptes.planteDepot = true;
        gains.connexion(A);
        assertEquals(500_000L, comptes.solde(A));
        assertEquals(2_500_000, gains.totalDu(A), "l'économie a levé : toujours dû");
        comptes.planteDepot = false;
        gains.connexion(A);
        gains.connexion(A);
        assertEquals(3_000_000L, comptes.solde(A));
        assertEquals(0, gains.totalDu(A));
        assertEquals(0, (3_000_000 - 1_000_000) + (caisse().solde() - 100_000_000) + 10_000, "joueur + caisse + taxe = 0");
    }

    /** solder() ne fait rien pour un gain déjà payé : la fin rend quand même les verrous (ledger phase 1). */
    @Test void gainDejaPayeALaConnexionNeBloquePasLaFin() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Machine m = machine(1);
        Suivi suivi = new Suivi();
        service(GAGNE_X5).jouer(A, m, classique(), SANS_CONFIRMATION, 28, suivi);
        gains.connexion(A);
        assertEquals(3_000_000L, comptes.solde(A));
        horloge.toutFinir();
        assertFalse(m.occupee());
        assertEquals(1, suivi.fins.size());
        assertEquals(List.of(), suivi.versements);
        assertEquals(3_000_000L, comptes.solde(A));
    }

    /**
     * La fin n'attend jamais le versement : avec le vrai écrivain, la suppression du gain dû attend son tour en base, et
     * pendant ce temps la machine est déjà rendue et le joueur a son résultat. Le versement arrive ensuite, une fois.
     */
    @Test void laFinNAttendPasLeVersement() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        List<Operation> base = new java.util.concurrent.CopyOnWriteArrayList<>();
        Ecrivain lent = new Ecrivain(base::addAll, r -> { }, m -> { });   // pas démarré : rien ne s'écrit encore
        gains = new GainsDus(lent, comptes, () -> horloge.ms, m -> { });
        ServiceParties s = new ServiceParties(caisses, comptes, gains, lent, verrous, confirmations, horloge,
                Tirage.suite(GAGNE_X5), () -> horloge.ms, () -> true, "opale", journal::add);
        Machine m = machine(1);
        Suivi suivi = new Suivi();
        assertTrue(s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, suivi).accepte());
        horloge.toutFinir();
        assertFalse(m.occupee(), "la machine est rendue sans attendre la base");
        assertEquals(1, suivi.fins.size());
        assertEquals(List.of(), suivi.versements, "le versement attend la suppression de sa ligne");
        assertEquals(500_000L, comptes.solde(A));
        lent.demarrer();
        lent.vider(Duration.ofSeconds(5));   // écrit tout, puis lance ici les rappels
        assertEquals(List.of(true), suivi.versements);
        assertEquals(3_000_000L, comptes.solde(A));
        assertInstanceOf(Operation.GainDuSolde.class, base.get(base.size() - 1));
    }

    /**
     * Le serveur refuse de planifier la fin (plugin en arrêt) : la partie, déjà réglée et écrite, rend ses verrous tout de
     * suite et son gain reste dû, payé à la prochaine connexion.
     */
    @Test void uneFinImpossibleAPlanifierRendLesVerrousEtGardeLeGainDu() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lots::add);
        gains = new GainsDus(ecrivain, comptes, () -> horloge.ms, m -> { });
        Planificateur refuse = (ticks, action) -> {
            throw new IllegalStateException("plugin désactivé");
        };
        ServiceParties s = new ServiceParties(caisses, comptes, gains, ecrivain, verrous, confirmations, refuse,
                Tirage.suite(GAGNE_X5), () -> horloge.ms, () -> true, "opale", journal::add);
        Machine m = machine(1);
        assertTrue(s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).accepte());
        assertFalse(m.occupee());
        assertFalse(verrous.joue(A));
        assertEquals(0, caisse().reserve());
        assertEquals(2_500_000, gains.totalDu(A));
        assertTrue(journal.stream().anyMatch(l -> l.contains("impossible à planifier")), journal.toString());
        gains.connexion(A);
        assertEquals(3_000_000L, comptes.solde(A));
    }

    /** L'écriture de la partie lève : la partie est réglée, la machine n'est pas bloquée pour autant, le journal le dit. */
    @Test void uneEcritureQuiLeveNeLaissePasLaMachineOccupee() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Ecrivain casse = Ecrivain.synchronePourTests(lot -> {
            throw new IllegalStateException("base absente");
        });
        gains = new GainsDus(casse, comptes, () -> horloge.ms, m -> { });
        ServiceParties s = new ServiceParties(caisses, comptes, gains, casse, verrous, confirmations, horloge,
                Tirage.suite(PERDU), () -> horloge.ms, () -> true, "opale", journal::add);
        Machine m = machine(1);
        assertTrue(s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).accepte());
        assertTrue(journal.stream().anyMatch(l -> l.contains("son écriture a levé")), journal.toString());
        horloge.toutFinir();
        assertFalse(m.occupee());
        assertEquals(0, caisse().reserve());
    }

    // --- clic maintenu (ruling Q1) ----------------------------------------------------------------------------------

    /**
     * Clic droit maintenu sur une machine pas encore confirmée : le premier clic demande la confirmation, les répétitions
     * (toutes les 200 ms) ne confirment pas et ne prennent rien. Relâcher puis recliquer confirme et joue.
     */
    @Test void unClicMaintenuNeConfirmePas() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        ServiceParties s = service(PERDU);
        Machine m = machine(1);
        assertEquals(Refus.A_CONFIRMER, s.jouer(A, m, classique(), AVEC_CONFIRMATION, 28, new Suivi()).refus());
        for (int i = 0; i < 5; i++) {
            horloge.ms += 200;
            ServiceParties.Resultat r = s.jouer(A, m, classique(), AVEC_CONFIRMATION, 28, new Suivi());
            assertEquals(Refus.MAINTENU, r.refus(), "répétition " + i);
            assertTrue(r.refus().muet(), "rien n'est montré au joueur");
        }
        assertEquals(1_000_000L, comptes.solde(A));
        assertEquals(0, caisse().reserve());
        assertTrue(lots.isEmpty());
        assertFalse(m.occupee());
        horloge.ms += 300;
        assertTrue(s.jouer(A, m, classique(), AVEC_CONFIRMATION, 28, new Suivi()).accepte(), "relâché puis recliqué");
        assertEquals(500_000L, comptes.solde(A));
    }

    /**
     * Pas de partie automatique : un clic maintenu lance une seule partie, même une fois l'animation finie ; il faut
     * relâcher puis recliquer pour rejouer.
     */
    @Test void unClicMaintenuNeRelancePasDePartie() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 2_000_000L);
        ServiceParties s = service(suite(PERDU, PERDU));
        Machine m = machine(1);
        assertTrue(s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).accepte());
        for (int i = 0; i < 20; i++) {
            horloge.ms += 200;
            if (i == 7) {
                horloge.toutFinir();   // l'animation (1,4 s) se termine pendant que le bouton reste enfoncé
                assertFalse(m.occupee());
            }
            assertEquals(Refus.MAINTENU, s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).refus(), "répétition " + i);
        }
        assertEquals(1, lots.size(), "une seule partie pendant tout le clic maintenu");
        assertEquals(1_500_000L, comptes.solde(A));
        horloge.ms += 300;
        assertTrue(s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).accepte(), "relâché puis recliqué : rejoue");
        assertEquals(2, lots.size());
    }

    // --- une erreur ne laisse rien de coincé -----------------------------------------------------------------------

    /** Une partie dont les verrous sont pris et que {@code erreur} interrompt au tirage : tout est rendu, l'erreur repart. */
    private void erreurAuTirage(Error erreur) throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Machine m = machine(1);
        ServiceParties s = service(borne -> {
            throw erreur;
        });
        Error levee = assertThrows(erreur.getClass(), () -> s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()));
        assertSame(erreur, levee, "l'erreur repart telle quelle");
        assertEquals(0, caisse().reserve(), "la réserve est rendue");
        assertEquals(100_000_000, caisse().solde());
        assertEquals(1_000_000L, comptes.solde(A), "la mise est rendue par un gain dû « remboursement »");
        assertEquals("remboursement", ((Operation.GainDuCree) lots.get(0).get(0)).raison());
        assertTrue(ecrites().stream().noneMatch(op -> op instanceof Operation.PartieJouee), "aucune ligne de partie");
        assertFalse(m.occupee(), "la machine est libre");
        assertFalse(verrous.joue(A), "le joueur peut rejouer");
        assertEquals(0, gains.totalDu(A));
        assertTrue(journal.stream().anyMatch(l -> l.contains("interrompue par") && l.contains(erreur.toString())
                && l.contains("réserve rendue") && l.contains("mise de " + Prix.ecrire(500_000) + " rendue par le gain dû")
                && l.contains("verrous rendus")), journal.toString());
        assertTrue(journal.stream().noneMatch(l -> l.contains("PAS rendu")), journal.toString());
        horloge.ms += 1_000;   // le clic suivant n'est pas un clic maintenu
        assertTrue(service(PERDU).jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()).accepte(), "la machine rejoue");
    }

    @Test void uneAssertionAuTirageRendTout() throws Exception {
        erreurAuTirage(new AssertionError("tirage cassé"));
    }

    @Test void uneClasseIntrouvableAuTirageRendTout() throws Exception {
        erreurAuTirage(new NoClassDefFoundError("org/Cry_Legende/sHCasino/Absente"));
    }

    @Test void uneMemoireEpuiseeAuTirageRendToutPuisRepart() throws Exception {
        erreurAuTirage(new OutOfMemoryError("tas plein"));
    }

    /** L'économie lève une Error au retrait de la mise : rien n'est pris, mais la réserve et les verrous étaient déjà pris. */
    @Test void uneErreurAuRetraitDeLaMiseRendLaReserveEtLesVerrous() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        PorteMonnaie cassee = new PorteMonnaie() {
            public long solde(UUID joueur) { return comptes.solde(joueur); }
            public boolean retirer(UUID joueur, long centimes) { throw new NoClassDefFoundError("net/milkbowl/vault/economy/Economy"); }
            public boolean deposer(UUID joueur, long centimes) { return comptes.deposer(joueur, centimes); }
        };
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lots::add);
        gains = new GainsDus(ecrivain, comptes, () -> horloge.ms, m -> { });
        ServiceParties s = new ServiceParties(caisses, cassee, gains, ecrivain, verrous, confirmations, horloge,
                Tirage.suite(PERDU), () -> horloge.ms, () -> true, "opale", journal::add);
        Machine m = machine(1);
        assertThrows(NoClassDefFoundError.class, () -> s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()));
        assertEquals(0, caisse().reserve());
        assertEquals(100_000_000, caisse().solde());
        assertEquals(1_000_000L, comptes.solde(A), "rien n'est pris au joueur");
        assertTrue(lots.isEmpty(), "rien à rembourser, rien d'écrit");
        assertFalse(m.occupee());
        assertFalse(verrous.joue(A));
        assertTrue(journal.stream().anyMatch(l -> l.contains("interrompue par") && l.contains("réserve rendue")), journal.toString());
    }

    /** La caisse est réglée quand le serveur refuse de planifier la fin avec une Error : les verrous se rendent, le gain reste dû. */
    @Test void uneErreurApresLeReglementRendLesVerrousEtGardeLeGainDu() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lots::add);
        gains = new GainsDus(ecrivain, comptes, () -> horloge.ms, m -> { });
        Planificateur refuse = (ticks, action) -> {
            throw new NoClassDefFoundError("org/bukkit/scheduler/BukkitRunnable");
        };
        ServiceParties s = new ServiceParties(caisses, comptes, gains, ecrivain, verrous, confirmations, refuse,
                Tirage.suite(GAGNE_X5), () -> horloge.ms, () -> true, "opale", journal::add);
        Machine m = machine(1);
        assertThrows(NoClassDefFoundError.class, () -> s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()));
        assertFalse(m.occupee());
        assertFalse(verrous.joue(A));
        assertEquals(0, caisse().reserve());
        assertEquals(100_000_000 - 2_500_000 + 490_000, caisse().solde(), "la caisse est réglée, rien n'en est défait");
        assertEquals(500_000L, comptes.solde(A), "la mise est prise, le gain est dû");
        assertEquals(2_500_000, gains.totalDu(A));
        assertTrue(journal.stream().anyMatch(l -> l.contains("la caisse est déjà réglée") && l.contains("verrous rendus")
                && l.contains("le gain de " + Prix.ecrire(2_500_000) + " est inscrit dans les gains dus")
                && l.contains("prochaine connexion")), journal.toString());
        gains.connexion(A);
        assertEquals(3_000_000L, comptes.solde(A));
        assertEquals(0, gains.totalDu(A));
    }

    /**
     * Le gain d'une partie interrompue après le règlement de la caisse n'est dit inscrit que s'il l'est vraiment : le gain dû
     * d'un autre joueur, déjà là, ne compte pas pour lui. Ici l'inscription du gain lève une Error, la ligne de console doit
     * dire qu'il est à rendre à la main.
     */
    @Test void ceQuUnAutreJoueurDoitDejaNeFaitPasPasserLeGainPourInscrit() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lots::add);
        NoClassDefFoundError erreur = new NoClassDefFoundError("org/Cry_Legende/sHCasino/gains/GainDuLigne");
        int[] appels = {0};
        gains = new GainsDus(ecrivain, comptes, () -> {
            if (appels[0]++ > 0) {
                throw erreur;
            }
            return 1L;
        }, m -> { });
        gains.creer(B, 700_000, "partie", null);
        assertEquals(1, gains.enAttente(), "un gain dû d'un autre joueur est déjà là");
        ServiceParties s = new ServiceParties(caisses, comptes, gains, ecrivain, verrous, confirmations, horloge,
                Tirage.suite(GAGNE_X5), () -> horloge.ms, () -> true, "opale", journal::add);
        Machine m = machine(1);
        assertSame(erreur, assertThrows(NoClassDefFoundError.class,
                () -> s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi())));
        assertEquals(0, gains.totalDu(A), "le gain du joueur n'est inscrit nulle part");
        assertEquals(1, gains.enAttente());
        assertEquals(500_000L, comptes.solde(A));
        assertFalse(m.occupee());
        assertFalse(verrous.joue(A));
        assertTrue(journal.stream().anyMatch(l -> l.contains("la caisse est déjà réglée") && l.contains("verrous rendus")
                && l.contains("le gain de " + Prix.ecrire(2_500_000) + " n'est PAS inscrit dans les gains dus")
                && l.contains("à rendre au joueur à la main")), journal.toString());
        assertTrue(journal.stream().noneMatch(l -> l.contains("est inscrit dans les gains dus")), journal.toString());
    }

    /** Une Error de l'écrivain pendant l'écriture d'une partie gagnée : le gain dû est déjà en mémoire, les verrous se rendent. */
    @Test void uneErreurDeLEcritureApresLeReglementRendLesVerrous() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Ecrivain casse = Ecrivain.synchronePourTests(lot -> {
            throw new NoClassDefFoundError("com/mysql/cj/jdbc/Driver");
        });
        gains = new GainsDus(casse, comptes, () -> horloge.ms, m -> { });
        ServiceParties s = new ServiceParties(caisses, comptes, gains, casse, verrous, confirmations, horloge,
                Tirage.suite(GAGNE_X5), () -> horloge.ms, () -> true, "opale", journal::add);
        Machine m = machine(1);
        assertThrows(NoClassDefFoundError.class, () -> s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()));
        assertFalse(m.occupee());
        assertFalse(verrous.joue(A));
        assertEquals(0, caisse().reserve());
        assertEquals(2_500_000, gains.totalDu(A), "le gain est dû, en mémoire");
    }

    /** L'erreur du tirage et celle du remboursement : les deux sont gardées, la réserve et les verrous sont rendus quand même. */
    @Test void uneErreurDuRemboursementNEmpechePasDeRendreLesVerrous() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Ecrivain casse = Ecrivain.synchronePourTests(lot -> {
            throw new NoClassDefFoundError("com/mysql/cj/jdbc/Driver");
        });
        gains = new GainsDus(casse, comptes, () -> horloge.ms, m -> { });
        AssertionError tirage = new AssertionError("tirage cassé");
        ServiceParties s = new ServiceParties(caisses, comptes, gains, casse, verrous, confirmations, horloge,
                borne -> {
                    throw tirage;
                }, () -> horloge.ms, () -> true, "opale", journal::add);
        Machine m = machine(1);
        assertSame(tirage, assertThrows(AssertionError.class, () -> s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi())));
        assertEquals(1, tirage.getSuppressed().length);
        assertInstanceOf(NoClassDefFoundError.class, tirage.getSuppressed()[0]);
        assertEquals(0, caisse().reserve());
        assertFalse(m.occupee());
        assertFalse(verrous.joue(A));
        assertEquals(500_000, gains.totalDu(A), "le remboursement est inscrit en mémoire, dû au joueur");
    }

    // --- les lignes de la console ne disent « à rendre à la main » que d'un argent que personne ne doit ------------------

    /** Le remboursement est inscrit en mémoire, seule son écriture lève : il reste dû, versé à la connexion, rien à rendre à la main. */
    @Test void unRemboursementInscritMaisPasEcritResteDuEtLaLigneLeDit() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        boolean[] enPanne = {true};
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lot -> {
            if (enPanne[0]) {
                throw new IllegalStateException("base absente");
            }
            lots.add(lot);
        });
        gains = new GainsDus(ecrivain, comptes, () -> horloge.ms, m -> { });
        ServiceParties s = new ServiceParties(caisses, comptes, gains, ecrivain, verrous, confirmations, horloge,
                Tirage.suite(), () -> horloge.ms, () -> true, "opale", journal::add);   // aucun tirage : il lève
        Machine m = machine(1);
        assertThrows(IllegalStateException.class, () -> s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()));
        assertEquals(500_000, gains.totalDu(A), "la mise est due au joueur");
        assertTrue(journal.stream().anyMatch(l -> l.contains("reste due en mémoire seulement") && l.contains("prochaine connexion")
                && l.contains("perdue à l'arrêt") && l.contains("à rendre au joueur à la main")), journal.toString());
        assertTrue(journal.stream().noneMatch(l -> l.contains("rien à rendre à la main")), journal.toString());
        assertTrue(journal.stream().noneMatch(l -> l.contains("PAS rendue")), journal.toString());
        assertTrue(journal.stream().anyMatch(l -> l.contains("interrompue par") && l.contains("due en mémoire seulement")
                && l.contains("verrous rendus")), journal.toString());
        enPanne[0] = false;
        gains.connexion(A);
        assertEquals(1_000_000L, comptes.solde(A), "payée à la connexion");
        assertEquals(0, gains.totalDu(A));
    }

    /** Le remboursement n'a pas pu s'inscrire du tout : personne ne doit rien au joueur, c'est bien à rendre à la main. */
    @Test void unRemboursementPasInscritEstADonnerALaMain() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lots::add);
        gains = new GainsDus(ecrivain, comptes, () -> {
            throw new IllegalStateException("horloge en panne");
        }, m -> { });
        ServiceParties s = new ServiceParties(caisses, comptes, gains, ecrivain, verrous, confirmations, horloge,
                Tirage.suite(), () -> horloge.ms, () -> true, "opale", journal::add);
        Machine m = machine(1);
        assertThrows(IllegalStateException.class, () -> s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()));
        assertEquals(0, gains.totalDu(A));
        assertEquals(500_000L, comptes.solde(A));
        assertTrue(journal.stream().anyMatch(l -> l.contains("PAS rendue") && l.contains("à rendre à la main")), journal.toString());
        assertTrue(journal.stream().anyMatch(l -> l.contains("interrompue par") && l.contains("réserve rendue")
                && l.contains("mise de " + Prix.ecrire(500_000) + " PAS rendue") && l.contains("verrous rendus")), journal.toString());
        assertFalse(m.occupee());
        assertEquals(0, caisse().reserve());
    }

    /** Une partie gagnée dont seule l'écriture lève : le gain dû est en mémoire, versé à la prochaine connexion. */
    @Test void unGainInscritMaisPasEcritResteDuEtLaLigneLeDit() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Ecrivain casse = Ecrivain.synchronePourTests(lot -> {
            throw new IllegalStateException("base absente");
        });
        gains = new GainsDus(casse, comptes, () -> horloge.ms, m -> { });
        ServiceParties s = new ServiceParties(caisses, comptes, gains, casse, verrous, confirmations, horloge,
                Tirage.suite(GAGNE_X5), () -> horloge.ms, () -> true, "opale", journal::add);
        assertTrue(s.jouer(A, machine(1), classique(), SANS_CONFIRMATION, 28, new Suivi()).accepte());
        assertEquals(2_500_000, gains.totalDu(A));
        assertTrue(journal.stream().anyMatch(l -> l.contains("son écriture a levé") && l.contains("reste dû en mémoire seulement")
                && l.contains("prochaine connexion") && l.contains("perdu à l'arrêt") && l.contains("à rendre au joueur à la main")),
                journal.toString());
        assertTrue(journal.stream().noneMatch(l -> l.contains("rien à rendre à la main")), journal.toString());
        assertTrue(journal.stream().noneMatch(l -> l.contains("n'a PAS pu s'inscrire")), journal.toString());
    }

    /** Le gain n'a pas pu s'inscrire du tout : c'est à rendre à la main, et la ligne le dit. */
    @Test void unGainPasInscritEstADonnerALaMain() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lots::add);
        gains = new GainsDus(ecrivain, comptes, () -> {
            throw new IllegalStateException("horloge en panne");
        }, m -> { });
        ServiceParties s = new ServiceParties(caisses, comptes, gains, ecrivain, verrous, confirmations, horloge,
                Tirage.suite(GAGNE_X5), () -> horloge.ms, () -> true, "opale", journal::add);
        assertTrue(s.jouer(A, machine(1), classique(), SANS_CONFIRMATION, 28, new Suivi()).accepte());
        assertEquals(0, gains.totalDu(A));
        assertTrue(journal.stream().anyMatch(l -> l.contains("n'a PAS pu s'inscrire") && l.contains("à rendre à la main")),
                journal.toString());
    }

    /**
     * Une mémoire épuisée frappe le remboursement lui-même : l'erreur repart à la place de l'erreur d'origine, qui n'est pas
     * perdue pour autant (elle est en suppressed), et les verrous sont rendus, la ligne dit ce qui l'est et ce qui ne l'est pas.
     */
    @Test void uneMemoireEpuiseePendantLeRattrapageGardeLErreurDOrigine() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lots::add);
        OutOfMemoryError memoire = new OutOfMemoryError("tas plein");
        gains = new GainsDus(ecrivain, comptes, () -> {
            throw memoire;
        }, m -> { });
        AssertionError tirage = new AssertionError("tirage cassé");
        ServiceParties s = new ServiceParties(caisses, comptes, gains, ecrivain, verrous, confirmations, horloge,
                borne -> {
                    throw tirage;
                }, () -> horloge.ms, () -> true, "opale", journal::add);
        Machine m = machine(1);
        OutOfMemoryError levee = assertThrows(OutOfMemoryError.class,
                () -> s.jouer(A, m, classique(), SANS_CONFIRMATION, 28, new Suivi()));
        assertSame(memoire, levee);
        assertTrue(Arrays.asList(levee.getSuppressed()).contains(tirage), "l'erreur d'origine reste attachée");
        assertEquals(0, caisse().reserve(), "la réserve est rendue avant la mise");
        assertFalse(m.occupee());
        assertFalse(verrous.joue(A));
        assertEquals(500_000L, comptes.solde(A), "la mise est prise et n'a pas pu être rendue");
        assertTrue(journal.stream().anyMatch(l -> l.contains("interrompue par") && l.contains(tirage.toString())
                && l.contains("réserve rendue") && l.contains("mise de " + Prix.ecrire(500_000) + " PAS rendue")
                && l.contains("à rendre à la main") && l.contains("verrous rendus")), journal.toString());
    }

    /**
     * L'île est supprimée pendant l'animation : la caisse, déjà réglée, revient au chef en entier, le gagnant est payé une
     * seule fois à la fin, les verrous sont rendus et la somme de l'argent ne bouge pas (à la taxe près). La caisse ne tient
     * aucune réserve pendant l'animation, la console n'a donc rien à dire.
     */
    @Test void uneIleFermeePendantUneAnimationPayeLeGagnantUneFoisEtLeChefLeReste() throws Exception {
        UUID chef = new UUID(3, 1);
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 1_000_000L);
        Machine m = machine(1);
        Registre registre = new Registre();
        registre.ajouter(m);
        Suivi suivi = new Suivi();
        assertTrue(service(GAGNE_X5).jouer(A, m, classique(), SANS_CONFIRMATION, 28, suivi).accepte());
        assertTrue(m.occupee());
        assertEquals(97_990_000, caisse().solde());
        assertEquals(0, caisse().reserve());
        List<String> consoleIle = new ArrayList<>();
        FermetureIle fermeture = new FermetureIle(registre, caisses, gains, Ecrivain.synchronePourTests(lots::add),
                machine -> confirmations.oublierMachine(machine.id()), () -> horloge.ms, consoleIle::add);
        assertEquals(new FermetureIle.Bilan(1, 97_990_000), fermeture.fermer(ILE, chef));
        assertTrue(consoleIle.isEmpty(), "aucune réserve tenue : " + consoleIle);
        assertTrue(registre.toutes().isEmpty());
        assertTrue(m.retiree());
        assertTrue(caisses.existante(ILE).isEmpty());
        assertEquals(97_990_000L, comptes.solde(chef), "le chef reçoit le reste de la caisse");
        assertEquals(500_000L, comptes.solde(A), "le gain n'est pas encore versé");
        horloge.toutFinir();
        assertEquals(3_000_000L, comptes.solde(A), "le gagnant est payé à la fin");
        assertEquals(List.of(true), suivi.versements);
        assertFalse(m.occupee());
        assertFalse(verrous.joue(A), "les verrous sont rendus");
        assertEquals(0, gains.enAttente());
        gains.connexion(A);
        gains.connexion(chef);
        assertEquals(3_000_000L, comptes.solde(A), "payé une seule fois");
        assertEquals(97_990_000L, comptes.solde(chef), "payé une seule fois");
        assertEquals(1_000_000 + 100_000_000, comptes.solde(A) + comptes.solde(chef) + 10_000, "joueur + chef + taxe = départ");
        assertEquals(1, ecrites().stream().filter(op -> op instanceof Operation.IleSupprimee).count());
        assertEquals(2, ecrites().stream().filter(op -> op instanceof Operation.GainDuSolde).count(),
                "le gagnant et le chef, une fois chacun");
        List<Operation> apres = ecrites().subList(ecrites().indexOf(ecrites().stream()
                .filter(op -> op instanceof Operation.IleSupprimee).findFirst().orElseThrow()), ecrites().size());
        assertTrue(apres.stream().noneMatch(op -> op instanceof Operation.MachineEcrite),
                "la fin de la partie d'une machine retirée n'écrit pas la machine : " + apres);
    }

    // --- l'argent ne se crée ni ne se perd, même en panne ----------------------------------------------------------

    static final BigDecimal TAXE = new BigDecimal("2");

    /**
     * 3 000 actions au hasard (quatre joueurs, deux mises, des joueurs qui partent et reviennent, des parties qui se
     * terminent, une caisse qui s'épuise), et à chaque action des pannes tirées au hasard : retrait de la mise refusé
     * (10 %) ou qui lève (10 %), versement refusé (1/6) ou qui lève (1/6), tirage qui lève (1/15), écriture en base qui
     * lève (1/12). Après chaque action, ce que les joueurs ont gagné ou perdu, plus ce que la caisse a gagné ou perdu, plus
     * la taxe des parties acceptées, plus les gains encore dus, font zéro, et rien n'est réservé dans la caisse. À la fin,
     * pannes coupées et tout le monde revenu : tout est payé, aucune machine n'est occupée, aucun joueur n'est pris.
     */
    @Test void lArgentNeSeCreeNiNeSePerdMemeAvecDesPannes() throws Exception {
        Random hasard = new Random(20_261_201L);
        boolean[] tirageEnPanne = {false};
        boolean[] ecritureEnPanne = {false};
        int[] ecrituresRatees = {0};
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lot -> {
            if (ecritureEnPanne[0]) {
                ecrituresRatees[0]++;
                throw new IllegalStateException("base absente");
            }
            lots.add(lot);
        });
        List<String> journalGains = new ArrayList<>();
        gains = new GainsDus(ecrivain, comptes, () -> horloge.ms, journalGains::add);
        Tirage tirage = borne -> {
            if (tirageEnPanne[0]) {
                throw new IllegalStateException("tirage en panne");
            }
            return hasard.nextInt(borne);
        };
        ServiceParties s = new ServiceParties(caisses, comptes, gains, ecrivain, verrous, confirmations, horloge, tirage,
                () -> horloge.ms, () -> true, "opale", journal::add);
        ProfilSous profil = classique();
        UUID[] joueurs = {A, B, new UUID(2, 3), new UUID(2, 4)};
        Map<UUID, Long> depart = new HashMap<>();
        for (UUID j : joueurs) {
            comptes.soldes.put(j, 5_000_000L);
            depart.put(j, 5_000_000L);
        }
        caisses.de(ILE).deposer(12_000_000);
        long caisseDepart = 12_000_000;
        Machine[] machines = {machine(1, 10_000), machine(2, 10_000), machine(3, 100_000)};
        Map<Refus, Integer> refus = new EnumMap<>(Refus.class);
        long taxes = 0;
        int acceptees = 0, gagnees = 0, tiragesRates = 0, misesRefusees = 0;
        for (int tour = 0; tour < 3_000; tour++) {
            horloge.ms += 100 + hasard.nextInt(400);
            comptes.refuseRetrait = hasard.nextInt(10) == 0;
            comptes.planteRetrait = hasard.nextInt(10) == 0;
            comptes.refuseDepot = hasard.nextInt(6) == 0;
            comptes.planteDepot = hasard.nextInt(6) == 0;
            tirageEnPanne[0] = hasard.nextInt(15) == 0;
            ecritureEnPanne[0] = hasard.nextInt(12) == 0;
            UUID joueur = joueurs[hasard.nextInt(joueurs.length)];
            int action = hasard.nextInt(20);
            if (action == 0) {
                comptes.horsLigne.add(joueur);
            } else if (action == 1) {
                comptes.horsLigne.remove(joueur);
                connecter(joueur);
            } else if (action < 6) {
                horloge.toutFinir();
            } else {
                Machine m = machines[hasard.nextInt(machines.length)];
                long avant = comptes.solde(joueur);
                boolean retraitEnPanne = comptes.refuseRetrait || comptes.planteRetrait;
                try {
                    ServiceParties.Resultat r = s.jouer(joueur, m, profil, SANS_CONFIRMATION, 28, new Suivi());
                    if (r.accepte()) {
                        acceptees++;
                        gagnees += r.gain() > 0 ? 1 : 0;
                        taxes += Taxe.sur(r.mise(), TAXE);
                    } else {
                        refus.merge(r.refus(), 1, Integer::sum);
                        assertEquals(avant, comptes.solde(joueur), "un refus ne prend rien, au tour " + tour);
                        if (r.refus() == Refus.SOLDE && retraitEnPanne && avant >= m.mise()) {
                            misesRefusees++;
                        }
                    }
                } catch (IllegalStateException e) {
                    assertEquals("tirage en panne", e.getMessage());
                    tiragesRates++;
                }
            }
            assertEquals(0, bilan(joueurs, depart, caisseDepart, taxes), "au tour " + tour);
            assertEquals(0, caisse().reserve(), "au tour " + tour);
        }
        comptes.refuseRetrait = false;
        comptes.planteRetrait = false;
        comptes.refuseDepot = false;
        comptes.planteDepot = false;
        tirageEnPanne[0] = false;
        ecritureEnPanne[0] = false;
        horloge.toutFinir();
        for (UUID j : joueurs) {
            comptes.horsLigne.remove(j);
            gains.connexion(j);
        }
        assertEquals(0, bilan(joueurs, depart, caisseDepart, taxes), "à la fin");
        assertEquals(0, caisse().reserve(), "aucune réserve ne reste");
        assertEquals(0, gains.enAttente(), "tout est payé");
        for (UUID j : joueurs) {
            assertEquals(0, gains.totalDu(j), "tout est payé");
            assertFalse(verrous.joue(j), "aucun joueur ne reste pris");
        }
        for (Machine m : machines) {
            assertFalse(m.occupee(), "aucune machine ne reste occupée");
        }
        // les pannes ont bien eu lieu, et sur les parties
        assertTrue(acceptees > 300 && gagnees > 30 && gagnees < acceptees, acceptees + " parties, " + gagnees + " gagnées");
        assertTrue(tiragesRates > 10, tiragesRates + " tirages en panne");
        assertTrue(misesRefusees > 10, misesRefusees + " mises refusées ou en panne");
        assertTrue(ecrituresRatees[0] > 10, ecrituresRatees[0] + " écritures en panne");
        assertTrue(journalGains.stream().filter(l -> l.contains("non versé")).count() > 5, journalGains.toString());
        assertTrue(journalGains.stream().anyMatch(l -> l.contains("non versé") && l.contains("économie en panne")),
                "des versements ont levé");
        assertTrue(journal.stream().anyMatch(l -> l.contains("son écriture a levé")), "des parties gagnées ou perdues sans écriture");
        assertTrue(refus.containsKey(Refus.TOUR_EN_COURS) && refus.containsKey(Refus.OCCUPEE), refus.toString());
        assertTrue(refus.containsKey(Refus.MAINTENU), refus.toString());
    }

    /** La connexion d'un joueur pendant une panne d'écriture lève (rien n'est payé, tout reste dû) : c'est une panne attendue. */
    void connecter(UUID joueur) {
        try {
            gains.connexion(joueur);
        } catch (IllegalStateException e) {
            assertEquals("base absente", e.getMessage());
        }
    }

    /**
     * Joueurs + caisse + taxes des parties acceptées + gains dus, chacun depuis le départ : zéro si l'argent ne s'est ni
     * créé ni perdu. La taxe vient des parties acceptées, pas des lignes écrites : une écriture en panne n'y change rien.
     */
    long bilan(UUID[] joueurs, Map<UUID, Long> depart, long caisseDepart, long taxes) {
        long total = caisse().solde() - caisseDepart + taxes;
        for (UUID j : joueurs) {
            total += comptes.solde(j) - depart.get(j) + gains.totalDu(j);
        }
        return total;
    }
}
