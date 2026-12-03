package org.Cry_Legende.sHCasino.duel;

import org.Cry_Legende.sHCasino.Planificateur;
import org.Cry_Legende.sHCasino.argent.ComptesFactices;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Lectures;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.Cry_Legende.sHCasino.ile.FermetureIle;
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Registre;
import org.Cry_Legende.sHCasino.parties.Refus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les duels de Pile ou Face côté argent : la mise de celui qui défie est prise puis tenue en gain dû, l'acceptation règle tout
 * en un seul groupe, l'expiration et l'annulation rendent la mise une fois, et un duel accepté ne se défait plus.
 */
class DuelsTest {

    static final UUID ILE = new UUID(1, 1), A = new UUID(2, 1), B = new UUID(2, 2), C = new UUID(2, 3), CHEF = new UUID(3, 1);
    /** La mise : 5 000 SHCoins. */
    static final long M = 500_000;
    static final long DEPART = 100_000_000;
    static final List<Long> PERMISES = List.of(100_000L, 500_000L, 2_500_000L);
    static final Duels.Regles REGLES = new Duels.Regles(new BigDecimal("2"), 60, 3);
    static final int DUREE = 66;

    /** Le planificateur des tests : il note chaque délai et lance les actions à la main. */
    static final class Horloge implements Planificateur {
        final List<Runnable> taches = new ArrayList<>();
        final List<Integer> delais = new ArrayList<>();

        public void apres(int ticks, Runnable action) {
            delais.add(ticks);
            taches.add(action);
        }

        /** Lance ce qui est planifié maintenant (pas ce que ces actions planifient à leur tour). */
        void toutFinir() {
            List<Runnable> l = List.copyOf(taches);
            taches.clear();
            l.forEach(Runnable::run);
        }
    }

    static final class Suivi implements Duels.Suites {
        record Rendu(UUID joueur, long verse, long garde, String raison) { }

        final List<Rendu> rendus = new ArrayList<>();
        final List<Boolean> versements = new ArrayList<>();
        int ouverts, secondes, acceptes, atterris, repos;
        boolean lever;

        private void peutLever() {
            if (lever) {
                throw new IllegalStateException("suite en panne");
            }
        }

        public void ouvert(Duel duel) { ouverts++; peutLever(); }
        public void seconde(Duel duel) { secondes++; peutLever(); }
        public void accepte(Duel duel) { acceptes++; peutLever(); }
        public void atterri(Duel duel) { atterris++; peutLever(); }
        public void versement(Duel duel, boolean verse) { versements.add(verse); peutLever(); }
        public void rendu(Duel duel, UUID joueur, long verse, long garde, String raison) {
            rendus.add(new Rendu(joueur, verse, garde, raison));
            peutLever();
        }
        public void repos(Duel duel) { repos++; peutLever(); }
    }

    final List<List<Operation>> lots = new ArrayList<>();
    final ComptesFactices comptes = new ComptesFactices();
    final Horloge horloge = new Horloge();
    final Caisses caisses = new Caisses();
    final List<String> journal = new ArrayList<>();
    final Suivi suivi = new Suivi();
    final Ecrivain ecrivain = Ecrivain.synchronePourTests(lots::add);
    final GainsDus gains = new GainsDus(ecrivain, comptes, () -> 1000L, m -> { });
    final Duels.Ouverture ouverture = new Duels.Ouverture(M, Duel.Cote.FACE, PERMISES, 5, REGLES);
    final Set<UUID> membres = new HashSet<>();
    final Machine table = table(1);
    boolean ecritureSaine = true;

    DuelsTest() {
        for (UUID j : List.of(A, B, C)) {
            comptes.soldes.put(j, DEPART);
        }
    }

    static Machine table(long id) {
        return new Machine(id, new CleBloc("superiorworld", (int) id, 64, 0), "casino_pile_ou_face", ILE, true, 500_000, "5", null,
                Machine.RecordGain.AUCUN, 0L, "pile-ou-face");
    }

    Duels duels(int... tirages) {
        return duels(Tirage.suite(tirages));
    }

    Duels duels(Tirage tirage) {
        return new Duels(caisses, comptes, gains, horloge, tirage, () -> 1000L, () -> ecritureSaine,
                (joueur, ile) -> !membres.contains(joueur), suivi, journal::add);
    }

    Caisse caisse() {
        return caisses.existante(ILE).orElseThrow();
    }

    <T> List<T> ecrites(Class<T> type) {
        return lots.stream().flatMap(List::stream).filter(type::isInstance).map(type::cast).toList();
    }

    /** Tout l'argent du monde de ce test : comptes, caisse, gains dus (tenus compris) et taxes disparues. */
    long total() {
        long total = 0;
        for (UUID j : List.of(A, B, C, CHEF)) {
            total += comptes.soldes.getOrDefault(j, 0L) + gains.totalDu(j);
        }
        for (Operation.PartieJouee partie : ecrites(Operation.PartieJouee.class)) {
            total += partie.taxe();
        }
        return total + caisses.existante(ILE).map(Caisse::solde).orElse(0L);
    }

    void ouvrirA(Duels d) {
        assertNull(d.ouvrir(A, "LAPRAI", table, ouverture));
    }

    /** B relève le duel ouvert tel qu'il le voit. */
    Refus accepterB(Duels d) {
        return d.accepter(B, "BOB", table, d.duel(table).numero(), DUREE);
    }

    /** Les lignes de gains dus écrites et pas supprimées depuis : ce que la base garde. */
    List<Lectures.GainDuLu> survivantes(int jusqueLot) {
        Set<Long> supprimes = new HashSet<>();
        List<Operation.GainDuCree> crees = new ArrayList<>();
        for (List<Operation> lot : lots.subList(0, jusqueLot)) {
            for (Operation op : lot) {
                if (op instanceof Operation.GainDuCree g) {
                    crees.add(g);
                } else if (op instanceof Operation.GainDuSolde s) {
                    supprimes.add(s.id());
                }
            }
        }
        return crees.stream().filter(g -> !supprimes.contains(g.id()))
                .map(g -> new Lectures.GainDuLu(g.id(), g.joueur(), g.montant(), g.raison(), g.partie(), g.date())).toList();
    }

    GainsDus rechargee(List<Lectures.GainDuLu> lus) {
        GainsDus frais = new GainsDus(Ecrivain.synchronePourTests(l -> { }), comptes, () -> 2000L, m -> { });
        frais.charger(lus);
        return frais;
    }

    // --- ouverture -----------------------------------------------------------------------------------------------------

    @Test
    void ouvrirTientLaMiseEnGainDu() {
        Duels d = duels();
        long avant = total();
        ouvrirA(d);
        assertEquals(DEPART - M, comptes.solde(A));
        Duel duel = d.duel(table);
        assertEquals(Duel.Phase.OUVERT, duel.phase());
        assertEquals(60, duel.secondesRestantes());
        assertEquals(60, duel.attenteTotale(), "l'attente entière que la barre vide");
        assertEquals(List.of(20), horloge.delais);
        assertEquals(1, lots.size());
        assertEquals(1, lots.get(0).size());
        Operation.GainDuCree du = (Operation.GainDuCree) lots.get(0).get(0);
        assertEquals(new Operation.GainDuCree(du.id(), A, M, "mise-duel", null, 1000L), du);
        assertTrue(d.duJoueur(A).isPresent());
        assertEquals(1, suivi.ouverts);
        assertTrue(caisses.existante(ILE).isEmpty());
        assertEquals(Duel.Cote.FACE, duel.cote());
        assertEquals("LAPRAI", duel.nomChallenger());
        assertEquals(avant, total());
    }

    @Test
    void unChallengerQuiSeReconnecteNEstPasRembourse() {
        Duels d = duels();
        ouvrirA(d);
        long tenu = ((Operation.GainDuCree) lots.get(0).get(0)).id();
        gains.connexion(A);
        gains.solder(tenu, v -> { });
        assertEquals(DEPART - M, comptes.solde(A));
        assertEquals(1, lots.size());
    }

    // --- acceptation -----------------------------------------------------------------------------------------------------

    @Test
    void accepterRegleToutEnUnGroupe() {
        Duels d = duels(1);
        ouvrirA(d);
        long tenu = ((Operation.GainDuCree) lots.get(0).get(0)).id();
        long avant = total();
        assertNull(accepterB(d));
        assertEquals(DEPART - M, comptes.solde(B));
        assertEquals(2, lots.size());
        List<Operation> groupe = lots.get(1);
        assertEquals(5, groupe.size());
        assertEquals(new Operation.GainDuSolde(tenu), groupe.get(0));
        Operation.GainDuCree gain = (Operation.GainDuCree) groupe.get(1);
        long partieA = ((Operation.PartieJouee) groupe.get(2)).id();
        long partieB = ((Operation.PartieJouee) groupe.get(3)).id();
        assertEquals(new Operation.GainDuCree(gain.id(), A, 950_000, "partie", partieA, 1000L), gain);
        assertEquals(new Operation.PartieJouee(partieA, 1, ILE, A, "pile-ou-face", M, 10_000, 950_000, "face", 1000L), groupe.get(2));
        assertEquals(new Operation.PartieJouee(partieB, 1, ILE, B, "pile-ou-face", M, 10_000, 0, "face", 1000L), groupe.get(3));
        assertEquals(new Operation.SoldeCaisse(ILE, 30_000, 1000L), groupe.get(4));
        assertEquals(30_000, caisse().solde());
        assertTrue(table.occupee());
        Duel duel = d.duel(table);
        assertEquals(Duel.Phase.LANCER, duel.phase());
        assertEquals(DUREE, horloge.delais.get(horloge.delais.size() - 1));
        assertEquals(B, duel.adversaire());
        assertEquals("BOB", duel.nomAdversaire());
        assertEquals(Duel.Cote.FACE, duel.reglement().sortie());
        assertEquals(A, duel.reglement().gagnant());
        assertEquals(gain.id(), duel.reglement().gainDu());
        assertEquals(1, suivi.acceptes);
        assertEquals(avant, total());
        assertEquals(1_000_000, 950_000 + 20_000 + 30_000);
    }

    @Test
    void leGagnantEstPayeALAtterrissage() {
        Duels d = duels(1);
        ouvrirA(d);
        accepterB(d);
        long avant = total();
        long numero = d.duel(table).numero();
        horloge.toutFinir(); // la seconde du décompte morte, puis l'atterrissage
        // les secondes planifiées à l'ouverture ne font plus rien ; l'atterrissage est la tâche planifiée avec DUREE
        assertEquals(Duel.Phase.RESULTAT, d.duel(table).phase());
        assertEquals(DEPART - M + 950_000, comptes.solde(A));
        assertEquals(List.of(true), suivi.versements);
        assertEquals(1, suivi.atterris);
        assertEquals(Duel.Cote.FACE, d.duel(table).repos());
        assertTrue(table.occupee());
        assertEquals(avant, total());
        horloge.toutFinir();
        Duel duel = d.duel(table);
        assertEquals(Duel.Phase.REPOS, duel.phase());
        assertFalse(table.occupee());
        assertTrue(d.duJoueur(A).isEmpty());
        assertTrue(d.duJoueur(B).isEmpty());
        assertTrue(duel.numero() > numero);
        assertEquals(1, suivi.repos);
        assertEquals(DEPART - M + 950_000, comptes.solde(A), "payé une seule fois");
    }

    @Test
    void pileSortLAdversaireGagne() {
        Duels d = duels(0);
        ouvrirA(d);
        accepterB(d);
        List<Operation> groupe = lots.get(1);
        Operation.GainDuCree gain = (Operation.GainDuCree) groupe.get(1);
        assertEquals(B, gain.joueur());
        assertEquals(950_000, gain.montant());
        assertEquals(0, ((Operation.PartieJouee) groupe.get(2)).gain());
        assertEquals(950_000, ((Operation.PartieJouee) groupe.get(3)).gain());
        assertEquals("pile", ((Operation.PartieJouee) groupe.get(2)).resultat());
        assertEquals(gain.partie(), ((Operation.PartieJouee) groupe.get(3)).id());
        horloge.toutFinir();
        assertEquals(DEPART - M + 950_000, comptes.solde(B));
        assertEquals(DEPART - M, comptes.solde(A));
        assertEquals(Duel.Cote.PILE, d.duel(table).repos());
    }

    @Test
    void unGagnantHorsLigneEstPayeASaConnexion() {
        Duels d = duels(1);
        ouvrirA(d);
        accepterB(d);
        comptes.horsLigne.add(A);
        horloge.toutFinir();
        assertEquals(List.of(false), suivi.versements);
        assertEquals(DEPART - M, comptes.solde(A));
        assertEquals(950_000, gains.totalDu(A));
        comptes.horsLigne.remove(A);
        gains.connexion(A);
        assertEquals(DEPART - M + 950_000, comptes.solde(A));
        gains.connexion(A);
        assertEquals(DEPART - M + 950_000, comptes.solde(A), "une seule fois");
    }

    @Test
    void unGagnantRevenuAvantLAtterrissageNEstPasPayeDeuxFois() {
        Duels d = duels(1);
        ouvrirA(d);
        accepterB(d);
        gains.connexion(A);
        assertEquals(DEPART - M + 950_000, comptes.solde(A));
        horloge.toutFinir();
        assertEquals(DEPART - M + 950_000, comptes.solde(A));
        assertEquals(List.of(true), suivi.versements);
    }

    // --- partage ---------------------------------------------------------------------------------------------------------

    @Test
    void partageArrondiAuCentime() {
        BigDecimal taxe = new BigDecimal("2");
        assertEquals(new Partage(500_000, 1_000_000, 50_000, 10_000, 10_000, 950_000, 30_000), Partage.de(500_000, 5, taxe));
        assertEquals(new Partage(3_333, 6_666, 133, 66, 66, 6_533, 1), Partage.de(3_333, 2, taxe));
        assertEquals(new Partage(75, 150, 3, 1, 1, 147, 1), Partage.de(75, 2, taxe));
        assertEquals(new Partage(50, 100, 2, 1, 1, 98, 0), Partage.de(50, 2, taxe));
        assertEquals(new Partage(1, 2, 0, 0, 0, 2, 0), Partage.de(1, 10, taxe));
        assertEquals(new Partage(12_345_678, 24_691_356, 2_469_135, 246_913, 246_913, 22_222_221, 1_975_309),
                Partage.de(12_345_678, 10, taxe));
    }

    @Test
    void laPartDuProprietaireNEstJamaisNegative() {
        BigDecimal taxe = new BigDecimal("2");
        for (long mise = 1; mise <= 20_000; mise++) {
            for (int commission : new int[] {2, 5, 10}) {
                Partage p = Partage.de(mise, commission, taxe);
                assertTrue(p.part() >= 0, mise + " à " + commission);
                assertEquals(p.pot(), p.gain() + p.taxeChallenger() + p.taxeAdversaire() + p.part(), mise + " à " + commission);
            }
        }
        assertThrows(IllegalArgumentException.class, () -> Partage.de(100, 1, taxe));
        assertThrows(IllegalArgumentException.class, () -> Partage.de(0, 5, taxe));
        assertThrows(IllegalArgumentException.class, () -> Partage.de(100, 101, taxe));
        assertThrows(ArithmeticException.class, () -> Partage.de(Long.MAX_VALUE, 5, taxe));
    }

    @Test
    void unePartNulleEcritQuandMemeLeSolde() {
        Duels d = duels(1);
        Duels.Ouverture petite = new Duels.Ouverture(50, Duel.Cote.FACE, List.of(50L), 2, REGLES);
        assertNull(d.ouvrir(A, "LAPRAI", table, petite));
        assertNull(d.accepter(B, "BOB", table, d.duel(table).numero(), DUREE));
        assertEquals(new Operation.SoldeCaisse(ILE, 0, 1000L), lots.get(1).get(4));
        assertEquals(0, caisse().solde());
    }

    // --- le même tick ----------------------------------------------------------------------------------------------------

    @Test
    void accepterEtExpirerDansLeMemeTick() {
        // (a) les soixante secondes passent, puis B accepte avec le numéro qu'il avait vu
        Duels d = duels(1);
        ouvrirA(d);
        long vu = d.duel(table).numero();
        long avant = total();
        for (int i = 0; i < 60; i++) {
            horloge.toutFinir();
        }
        assertEquals(DEPART, comptes.solde(A), "mise rendue une fois");
        assertEquals(List.of(new Suivi.Rendu(A, M, 0, Duels.EXPIRE)), suivi.rendus);
        assertEquals(Refus.DUEL_PRIS, d.accepter(B, "BOB", table, vu, DUREE));
        assertEquals(DEPART, comptes.solde(B));
        assertTrue(ecrites(Operation.PartieJouee.class).isEmpty());
        assertEquals(avant, total());
        // (b) B accepte d'abord, la seconde périmée passe ensuite
        DuelsTest autre = new DuelsTest();
        Duels e = autre.duels(1);
        autre.ouvrirA(e);
        assertNull(autre.accepterB(e));
        int lots = autre.lots.size();
        autre.horloge.taches.get(0).run();
        assertEquals(lots, autre.lots.size());
        assertEquals(Duel.Phase.LANCER, e.duel(autre.table).phase());
        assertTrue(autre.suivi.rendus.isEmpty());
    }

    @Test
    void accepterEtAnnulerDansLeMemeTick() {
        Duels d = duels(1);
        ouvrirA(d);
        long vu = d.duel(table).numero();
        assertTrue(d.annuler(A, table));
        assertEquals(Refus.DUEL_PRIS, d.accepter(B, "BOB", table, vu, DUREE));
        assertEquals(DEPART, comptes.solde(A));
        assertEquals(DEPART, comptes.solde(B));
        assertEquals(List.of(new Suivi.Rendu(A, M, 0, Duels.ANNULE)), suivi.rendus);
        DuelsTest autre = new DuelsTest();
        Duels e = autre.duels(1);
        autre.ouvrirA(e);
        assertNull(autre.accepterB(e));
        assertFalse(e.annuler(A, autre.table));
        assertEquals(Duel.Phase.LANCER, e.duel(autre.table).phase());
        assertEquals(autre.comptes.solde(A), DEPART - M);
        assertTrue(autre.suivi.rendus.isEmpty());
    }

    @Test
    void deuxAccepteursDansLeMemeTickDepuisDeuxRegions() throws Exception {
        for (int tour = 0; tour < 100; tour++) {
            DuelsTest f = new DuelsTest();
            Duels d = f.duels(1);
            f.ouvrirA(d);
            long numero = d.duel(f.table).numero();
            int lotsAvant = f.lots.size();
            Queue<Runnable> serveur = new ConcurrentLinkedQueue<>();
            Map<UUID, Refus> resultats = new ConcurrentHashMap<>();
            Refus pris = Refus.OCCUPEE;
            CountDownLatch depart = new CountDownLatch(1);
            List<Thread> fils = new ArrayList<>();
            int rang = 1;
            for (UUID joueur : List.of(B, C)) {
                Thread fil = new Thread(() -> {
                    try {
                        depart.await();
                    } catch (InterruptedException e) {
                        return;
                    }
                    serveur.add(() -> resultats.put(joueur, orPris(d.accepter(joueur, "J", f.table, numero, DUREE), pris)));
                }, "Region Ticking-" + rang++);
                fil.start();
                fils.add(fil);
            }
            depart.countDown();
            for (Thread fil : fils) {
                fil.join();
            }
            assertEquals(lotsAvant, f.lots.size(), "rien ne bouge avant le tick du serveur");
            assertEquals(DEPART, f.comptes.solde(B));
            assertEquals(DEPART, f.comptes.solde(C));
            assertEquals(Duel.Phase.OUVERT, d.duel(f.table).phase());
            Runnable action;
            while ((action = serveur.poll()) != null) {
                action.run();
            }
            assertEquals(2, resultats.size());
            long pris1 = resultats.values().stream().filter(r -> r == pris).count();
            long refuses = resultats.values().stream().filter(r -> r == Refus.DUEL_PRIS).count();
            assertEquals(1, pris1, "un seul accepte");
            assertEquals(1, refuses);
            long debites = List.of(B, C).stream().filter(j -> f.comptes.solde(j) == DEPART - M).count();
            assertEquals(1, debites);
            assertEquals(lotsAvant + 1, f.lots.size(), "un seul règlement");
        }
    }

    /** null (accepté) devient {@code accepte} pour que la table des résultats puisse le garder. */
    private static Refus orPris(Refus refus, Refus accepte) {
        return refus == null ? accepte : refus;
    }

    // --- arrêt brutal ----------------------------------------------------------------------------------------------------

    @Test
    void unCrashEntreAcceptationEtVersementPaieUneFois() {
        Duels d = duels(1);
        ouvrirA(d);
        accepterB(d);
        List<Lectures.GainDuLu> lus = survivantes(lots.size());
        assertEquals(1, lus.size());
        assertEquals("partie", lus.get(0).raison());
        assertTrue(lus.stream().noneMatch(g -> g.raison().equals("mise-duel")), "la mise tenue est effacée");
        List<Operation.SoldeCaisse> soldes = ecrites(Operation.SoldeCaisse.class);
        Caisses fraiches = new Caisses();
        fraiches.charger(Map.of(ILE, soldes.get(soldes.size() - 1).solde()));
        assertEquals(30_000, fraiches.existante(ILE).orElseThrow().solde());
        GainsDus frais = rechargee(lus);
        frais.connexion(A);
        frais.connexion(A);
        frais.connexion(B);
        assertEquals(DEPART - M + 950_000, comptes.solde(A));
        assertEquals(DEPART - M, comptes.solde(B));
    }

    @Test
    void unCrashPendantLAttenteRendLaMiseALaConnexion() {
        Duels d = duels();
        ouvrirA(d);
        GainsDus frais = rechargee(survivantes(lots.size()));
        frais.connexion(A);
        frais.connexion(A);
        assertEquals(DEPART, comptes.solde(A));
    }

    @Test
    void unCrashAvantLeReglementRendLaMiseDuChallenger() {
        Duels d = duels(1);
        ouvrirA(d);
        accepterB(d);
        // R5, documenté : seul le lot de la mise tenue est parti ; B a perdu sa mise dans cette fenêtre, A retrouve la sienne
        GainsDus frais = rechargee(survivantes(1));
        frais.connexion(A);
        frais.connexion(B);
        assertEquals(DEPART, comptes.solde(A));
        assertEquals(0, frais.totalDu(B));
    }

    // --- table qui s'en va -----------------------------------------------------------------------------------------------

    private FermetureIle fermeture(Duels d, Registre registre) {
        return new FermetureIle(registre, caisses, gains, ecrivain, d::retrait, () -> 1000L, journal::add);
    }

    @Test
    void uneIleSupprimeePendantLAttenteRendLaMiseAvantLaCaisse() {
        Duels d = duels();
        Registre registre = new Registre();
        registre.ajouter(table);
        caisses.de(ILE).deposer(10_000_000);
        comptes.soldes.put(CHEF, 0L);
        ouvrirA(d);
        long tenu = ((Operation.GainDuCree) lots.get(0).get(0)).id();
        int avant = lots.size();
        fermeture(d, registre).fermer(ILE, CHEF);
        assertEquals(DEPART, comptes.solde(A));
        assertEquals(List.of(new Suivi.Rendu(A, M, 0, Duels.RETIREE)), suivi.rendus);
        assertEquals(10_000_000, comptes.solde(CHEF));
        int rendu = -1;
        int suppression = -1;
        for (int i = avant; i < lots.size(); i++) {
            if (lots.get(i).equals(List.of(new Operation.GainDuSolde(tenu)))) {
                rendu = i;
            }
            if (lots.get(i).contains(new Operation.IleSupprimee(ILE))) {
                suppression = i;
            }
        }
        assertTrue(rendu >= 0 && suppression > rendu, "mise rendue avant la caisse");
        assertTrue(journal.stream().noneMatch(l -> l.contains("tenait encore")), journal.toString());
        assertTrue(d.de(table).isEmpty());
    }

    @Test
    void uneIleSupprimeePendantLeVolPaieLeGagnant() {
        Duels d = duels(1);
        Registre registre = new Registre();
        registre.ajouter(table);
        caisses.de(ILE).deposer(10_000_000);
        ouvrirA(d);
        accepterB(d);
        assertEquals(10_030_000, caisse().solde());
        fermeture(d, registre).fermer(ILE, CHEF);
        assertEquals(10_030_000, comptes.solde(CHEF));
        assertTrue(journal.stream().noneMatch(l -> l.contains("tenait encore")), journal.toString());
        assertEquals(DEPART - M, comptes.solde(A));
        horloge.toutFinir();
        assertEquals(DEPART - M + 950_000, comptes.solde(A));
        assertEquals(List.of(true), suivi.versements);
        horloge.toutFinir();
        assertTrue(d.de(table).isEmpty());
        assertFalse(table.occupee());
    }

    @Test
    void fermerLaTablePendantLAttenteRendUneFois() {
        Duels d = duels();
        ouvrirA(d);
        assertTrue(d.fermer(table, Duels.FERMEE));
        assertEquals(DEPART, comptes.solde(A));
        assertEquals(List.of(new Suivi.Rendu(A, M, 0, Duels.FERMEE)), suivi.rendus);
        assertEquals(Duel.Phase.REPOS, d.duel(table).phase());
        assertTrue(d.duJoueur(A).isEmpty());
        assertFalse(d.fermer(table, Duels.FERMEE));
        assertEquals(DEPART, comptes.solde(A));
        assertEquals(1, suivi.rendus.size());
        assertEquals(1, suivi.repos);
    }

    @Test
    void retraitPendantLeVolPaieQuandMeme() {
        Duels d = duels(1);
        ouvrirA(d);
        accepterB(d);
        d.retrait(table);
        assertEquals(Duel.Phase.LANCER, d.duel(table).phase());
        horloge.toutFinir();
        assertEquals(DEPART - M + 950_000, comptes.solde(A));
        horloge.toutFinir();
        assertTrue(d.de(table).isEmpty());
    }

    @Test
    void arreterRendLesDuelsOuvertsEtLaisseLesGainsDus() {
        Duels d = duels(1);
        Machine deux = table(2);
        ouvrirA(d);
        assertNull(d.ouvrir(C, "CAT", deux, ouverture));
        // la table 2 : A ne peut pas, mais B relève le duel de C
        assertNull(d.accepter(B, "BOB", deux, d.duel(deux).numero(), DUREE));
        d.arreter();
        assertEquals(DEPART, comptes.solde(A));
        assertEquals(new Suivi.Rendu(A, M, 0, Duels.ARRET), suivi.rendus.get(0));
        assertEquals(1, suivi.rendus.size());
        int lots = this.lots.size();
        horloge.toutFinir();
        horloge.toutFinir();
        assertEquals(lots, this.lots.size(), "les étapes planifiées ne font plus rien");
        assertEquals(Duel.Phase.LANCER, d.duel(deux).phase());
        long du = gains.totalDu(C) + gains.totalDu(B);
        assertEquals(950_000, du);
        UUID gagnant = gains.totalDu(C) > 0 ? C : B;
        gains.connexion(gagnant);
        assertEquals(DEPART - M + 950_000, comptes.solde(gagnant));
        assertEquals(Refus.INDISPONIBLE, d.ouvrir(A, "LAPRAI", table, ouverture));
    }

    // --- refus -----------------------------------------------------------------------------------------------------------

    @Test
    void pasDeDuelContreSoiMeme() {
        Duels d = duels(1);
        ouvrirA(d);
        long avant = total();
        assertEquals(Refus.DUEL_EN_COURS, d.accepter(A, "LAPRAI", table, d.duel(table).numero(), DUREE));
        assertEquals(DEPART - M, comptes.solde(A));
        assertEquals(1, lots.size());
        assertEquals(avant, total());
    }

    @Test
    void unJoueurNeTientQuUnDuel() {
        Duels d = duels(1);
        Machine deux = table(2);
        ouvrirA(d);
        assertEquals(Refus.DUEL_EN_COURS, d.ouvrir(A, "LAPRAI", deux, ouverture));
        assertNull(d.ouvrir(C, "CAT", deux, ouverture));
        assertEquals(Refus.DUEL_EN_COURS, d.accepter(A, "LAPRAI", deux, d.duel(deux).numero(), DUREE));
        assertEquals(DEPART - M, comptes.solde(A));
        assertEquals(2, lots.size());
    }

    @Test
    void unMembreDeLIleNeJouePas() {
        Duels d = duels(1);
        membres.add(A);
        assertEquals(Refus.MEMBRE, d.ouvrir(A, "LAPRAI", table, ouverture));
        assertEquals(DEPART, comptes.solde(A));
        membres.remove(A);
        ouvrirA(d);
        membres.add(B);
        assertEquals(Refus.MEMBRE, accepterB(d));
        assertEquals(DEPART, comptes.solde(B));
        assertEquals(1, lots.size());
    }

    @Test
    void uneMisePlusPermiseEstRefusee() {
        Duels d = duels();
        Duels.Ouverture eteinte = new Duels.Ouverture(M, Duel.Cote.PILE, List.of(100_000L), 5, REGLES);
        assertEquals(Refus.MISE_RETIREE, d.ouvrir(A, "LAPRAI", table, eteinte));
        assertEquals(DEPART, comptes.solde(A));
        assertTrue(lots.isEmpty());
    }

    @Test
    void unSoldeInsuffisantNeBougeRien() {
        Duels d = duels(1);
        comptes.soldes.put(A, M - 1);
        assertEquals(Refus.SOLDE, d.ouvrir(A, "LAPRAI", table, ouverture));
        assertTrue(lots.isEmpty());
        assertTrue(d.duJoueur(A).isEmpty());
        comptes.soldes.put(A, DEPART);
        ouvrirA(d);
        comptes.soldes.put(B, M - 1);
        assertEquals(Refus.SOLDE, accepterB(d));
        assertEquals(M - 1, comptes.solde(B));
        assertEquals(1, lots.size());
        assertEquals(Duel.Phase.OUVERT, d.duel(table).phase());
        comptes.planteSolde = true;
        assertEquals(Refus.SOLDE, accepterB(d));
    }

    @Test
    void uneEcritureMalsaineRefuse() {
        Duels d = duels(1);
        ecritureSaine = false;
        assertEquals(Refus.BASE, d.ouvrir(A, "LAPRAI", table, ouverture));
        assertEquals(DEPART, comptes.solde(A));
        assertTrue(lots.isEmpty());
        ecritureSaine = true;
        ouvrirA(d);
        ecritureSaine = false;
        assertEquals(Refus.BASE, accepterB(d));
        assertEquals(DEPART, comptes.solde(B));
        assertEquals(1, lots.size());
    }

    @Test
    void laPauseDuStaffRefuseOuvertureEtAcceptationMaisLeDuelOuvertVaJusquAuBout() {
        Duels d = duels(1);
        d.pause(() -> true);
        assertEquals(Refus.PAUSE, d.ouvrir(A, "LAPRAI", table, ouverture));
        assertEquals(DEPART, comptes.solde(A));
        assertTrue(lots.isEmpty());
        d.pause(() -> false);
        ouvrirA(d);
        d.pause(() -> true);
        assertEquals(Refus.PAUSE, accepterB(d));
        assertEquals(DEPART, comptes.solde(B));
        assertTrue(d.de(table).isPresent(), "le duel ouvert reste jusqu'à son expiration");
    }

    @Test
    void uneTableFermeeOuRetireeRefuse() {
        Duels d = duels(1);
        table.ouverte(false);
        assertEquals(Refus.INDISPONIBLE, d.ouvrir(A, "LAPRAI", table, ouverture));
        assertTrue(d.de(table).isEmpty());
        table.ouverte(true);
        Registre registre = new Registre();
        Machine retiree = table(5);
        registre.ajouter(retiree);
        registre.retirer(retiree);
        assertTrue(retiree.retiree());
        assertEquals(Refus.INDISPONIBLE, d.ouvrir(A, "LAPRAI", retiree, ouverture));
        assertTrue(d.de(retiree).isEmpty());
        assertEquals(DEPART, comptes.solde(A));
        assertTrue(lots.isEmpty());
    }

    @Test
    void pendantLeVolLaTableRefuse() {
        Duels d = duels(1);
        ouvrirA(d);
        accepterB(d);
        long numero = d.duel(table).numero();
        long avant = comptes.solde(C);
        assertEquals(Refus.OCCUPEE, d.ouvrir(C, "CAT", table, ouverture));
        assertEquals(Refus.DUEL_PRIS, d.accepter(C, "CAT", table, numero, DUREE));
        assertEquals(avant, comptes.solde(C));
        assertEquals(2, lots.size());
    }

    // --- pannes ----------------------------------------------------------------------------------------------------------

    @Test
    void unTirageEnPanneRendLesDeuxMises() {
        Duels d = duels();
        ouvrirA(d);
        long avant = total();
        assertEquals(Refus.INDISPONIBLE, accepterB(d));
        assertEquals(DEPART, comptes.solde(B));
        assertEquals(DEPART, comptes.solde(A));
        assertEquals(Duel.Phase.REPOS, d.duel(table).phase());
        assertEquals(1, journal.stream().filter(l -> l.contains("tirage en panne")).count(), journal.toString());
        assertEquals(List.of(new Suivi.Rendu(A, M, 0, Duels.PANNE)), suivi.rendus);
        assertTrue(ecrites(Operation.PartieJouee.class).isEmpty());
        assertEquals(avant, total());
    }

    @Test
    void unReglementQuiLeveRendLaMiseDeLAdversaireEtLaisseLeDuelOuvert() {
        Duels d = duels(1);
        ouvrirA(d);
        // GainsDus.regler refuse, avant que rien ne change, une mise qui n'est plus tenue : on la libère par un autre chemin
        gains.rendre(((Operation.GainDuCree) lots.get(0).get(0)).id(), v -> { });
        int lots = this.lots.size();
        assertThrows(IllegalStateException.class, () -> accepterB(d));
        assertEquals(DEPART, comptes.solde(B), "la mise de l'adversaire revient");
        assertEquals(lots, this.lots.size(), "aucun règlement écrit");
        assertEquals(Duel.Phase.OUVERT, d.duel(table).phase());
        assertFalse(table.occupee());
    }

    @Test
    void leDuelExpireApresSoixanteSecondes() {
        Duels d = duels();
        ouvrirA(d);
        for (int i = 0; i < 59; i++) {
            horloge.toutFinir();
        }
        assertEquals(Duel.Phase.OUVERT, d.duel(table).phase());
        assertEquals(59, suivi.secondes);
        assertEquals(1, d.duel(table).secondesRestantes());
        assertTrue(suivi.rendus.isEmpty());
        horloge.toutFinir();
        assertEquals(List.of(new Suivi.Rendu(A, M, 0, Duels.EXPIRE)), suivi.rendus);
        assertEquals(Duel.Phase.REPOS, d.duel(table).phase());
        assertEquals(DEPART, comptes.solde(A));
        assertEquals(59, suivi.secondes);
    }

    @Test
    void unChallengerHorsLigneALaFinDeLAttenteGardeSaMise() {
        Duels d = duels();
        ouvrirA(d);
        comptes.horsLigne.add(A);
        assertTrue(d.annuler(A, table));
        assertEquals(List.of(new Suivi.Rendu(A, 0, M, Duels.ANNULE)), suivi.rendus);
        assertEquals(DEPART - M, comptes.solde(A));
        comptes.horsLigne.remove(A);
        gains.connexion(A);
        assertEquals(DEPART, comptes.solde(A));
    }

    @Test
    void unSuitesQuiLeveNeDefaitPasLArgent() {
        suivi.lever = true;
        Duels d = duels(1);
        ouvrirA(d);
        long avant = total();
        assertNull(accepterB(d));
        assertEquals(2, lots.size());
        assertEquals(30_000, caisse().solde());
        horloge.toutFinir();
        assertEquals(DEPART - M + 950_000, comptes.solde(A));
        horloge.toutFinir();
        assertEquals(avant, total());
        assertEquals(Duel.Phase.REPOS, d.duel(table).phase());
        assertTrue(journal.stream().anyMatch(l -> l.contains("suite en panne")), journal.toString());
        assertEquals(5, journal.stream().filter(l -> l.contains("suite en panne")).count(), journal.toString());
    }

    // --- règles pures ----------------------------------------------------------------------------------------------------

    @Test
    void lesMisesPermisesEtLaCommissionDUneTable() {
        List<Long> p = List.of(100_000L, 500_000L);
        assertEquals(p, Duels.misesPermises(List.of(), p));
        assertEquals(List.of(500_000L), Duels.misesPermises(List.of(500_000L, 999L), p));
        assertEquals(p, Duels.misesPermises(List.of(999L), p));
        assertEquals(List.of(100_000L, 500_000L), Duels.misesPermises(List.of(500_000L, 100_000L), p), "dans l'ordre des mises proposées");
        assertEquals(10, Duels.commission("10", List.of(2, 5, 10), 5));
        assertEquals(5, Duels.commission("7", List.of(2, 5, 10), 5));
        assertEquals(5, Duels.commission("x", List.of(2, 5, 10), 5));
        assertEquals("5 %", Duels.pourcent(5));
        assertEquals(Duel.Cote.PILE, Duel.Cote.de("pile"));
        assertEquals(Duel.Cote.FACE, Duel.Cote.PILE.autre());
        assertThrows(IllegalArgumentException.class, () -> Duel.Cote.de("tranche"));
    }

    // --- contre la caisse ------------------------------------------------------------------------------------------------

    /** Face, ×1,9 : une mise de 5 000 rapporte 9 500, la caisse reçoit 4 900 (la mise moins la taxe de 2 %). */
    final Duels.Pari pari = new Duels.Pari(M, Duel.Cote.FACE, PERMISES, 190, REGLES);

    @Test
    void contreLaCaisseGagneeEstPayeeALAtterrissage() {
        Duels d = duels(1);
        caisses.de(ILE).deposer(10_000_000);
        long avant = total();
        assertNull(d.contreLaCaisse(A, "LAPRAI", "la caisse", table, pari, DUREE));
        assertEquals(DEPART - M, comptes.solde(A));
        Operation.PartieJouee partie = ecrites(Operation.PartieJouee.class).getLast();
        assertEquals(950_000, partie.gain());
        assertEquals(10_000, partie.taxe());
        assertEquals("caisse:face", partie.resultat());
        assertEquals(1, ecrites(Operation.GainDuCree.class).size());
        assertEquals(10_000_000 - 950_000 + 490_000, caisse().solde());
        assertEquals(0, caisse().reserve());
        Duel duel = d.duel(table);
        assertEquals(Duel.Phase.LANCER, duel.phase());
        assertTrue(duel.reglement().contreLaCaisse());
        assertEquals(A, duel.reglement().gagnant());
        assertEquals(950_000, duel.reglement().gainAffiche());
        assertEquals("la caisse", duel.nomAdversaire());
        assertTrue(table.occupee());
        assertEquals(1, suivi.acceptes);
        assertEquals(avant, total());
        horloge.toutFinir();
        assertEquals(DEPART - M + 950_000, comptes.solde(A));
        assertEquals(List.of(true), suivi.versements);
        assertEquals(avant, total());
        horloge.toutFinir();
        assertEquals(Duel.Phase.REPOS, d.duel(table).phase());
        assertTrue(d.duJoueur(A).isEmpty());
        assertFalse(table.occupee());
    }

    @Test
    void contreLaCaissePerdueLaCaisseGardeLaMise() {
        Duels d = duels(0);
        caisses.de(ILE).deposer(10_000_000);
        long avant = total();
        assertNull(d.contreLaCaisse(A, "LAPRAI", "la caisse", table, pari, DUREE));
        assertEquals(DEPART - M, comptes.solde(A));
        assertEquals(10_000_000 + 490_000, caisse().solde());
        assertEquals(0, caisse().reserve());
        assertTrue(ecrites(Operation.GainDuCree.class).isEmpty());
        assertEquals(0, ecrites(Operation.PartieJouee.class).getLast().gain());
        assertEquals(Duels.CAISSE, d.duel(table).reglement().gagnant());
        assertEquals(M, d.duel(table).reglement().gainAffiche());
        horloge.toutFinir();
        assertEquals(List.of(true), suivi.versements);
        assertEquals(DEPART - M, comptes.solde(A));
        assertEquals(avant, total());
        horloge.toutFinir();
        assertEquals(Duel.Phase.REPOS, d.duel(table).phase());
    }

    @Test
    void contreUneCaisseQuiNeCouvrePasLeGainRienNeBouge() {
        Duels d = duels(1);
        caisses.de(ILE).deposer(900_000);
        assertEquals(Refus.CAISSE, d.contreLaCaisse(A, "LAPRAI", "la caisse", table, pari, DUREE));
        assertEquals(DEPART, comptes.solde(A));
        assertTrue(lots.isEmpty());
        assertEquals(0, caisse().reserve());
        assertEquals(Duel.Phase.REPOS, d.duel(table).phase());
    }

    @Test
    void contreLaCaissePendantUnDuelOuvertEstRefuse() {
        Duels d = duels(1);
        caisses.de(ILE).deposer(10_000_000);
        ouvrirA(d);
        assertEquals(Refus.OCCUPEE, d.contreLaCaisse(B, "BOB", "la caisse", table, pari, DUREE));
        assertEquals(DEPART, comptes.solde(B));
        assertEquals(0, caisse().reserve());
    }

    @Test
    void contreLaCaisseUneMiseRetireeOuUnMembreSontRefuses() {
        Duels d = duels(1);
        caisses.de(ILE).deposer(10_000_000);
        assertEquals(Refus.MISE_RETIREE, d.contreLaCaisse(A, "LAPRAI", "la caisse", table,
                new Duels.Pari(7_000_000, Duel.Cote.FACE, PERMISES, 190, REGLES), DUREE));
        membres.add(A);
        assertEquals(Refus.MEMBRE, d.contreLaCaisse(A, "LAPRAI", "la caisse", table, pari, DUREE));
        assertEquals(DEPART, comptes.solde(A));
        assertTrue(lots.isEmpty());
    }

    @Test
    void lePartageContreLaCaisse() {
        Partage p = Partage.contreLaCaisse(500_000, 190, new BigDecimal("2"));
        assertEquals(new Partage(500_000, 950_000, 0, 10_000, 0, 950_000, 490_000), p);
        assertThrows(IllegalArgumentException.class, () -> Partage.contreLaCaisse(500_000, 100, new BigDecimal("2")));
        assertThrows(IllegalArgumentException.class, () -> Partage.contreLaCaisse(0, 190, new BigDecimal("2")));
    }
}
