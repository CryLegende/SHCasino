package org.Cry_Legende.sHCasino.roulette;

import org.Cry_Legende.sHCasino.Planificateur;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.argent.ComptesFactices;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.caisse.Guichet;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Lectures;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.Cry_Legende.sHCasino.ile.FermetureIle;
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.Cry_Legende.sHCasino.jeux.roulette.ChargeurRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.Roue;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.machines.Registre;
import org.Cry_Legende.sHCasino.parties.Refus;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Les manches de roulette côté argent : chaque jeton est pris puis tenu en gain dû, la caisse réserve le pire numéro au fil
 * des jetons, « Rien ne va plus » règle toute la manche en un seul groupe, une manche annulée pendant les mises rend chaque
 * jeton une fois.
 */
class ToursRouletteTest {

    static final UUID ILE = new UUID(1, 1), A = new UUID(2, 1), B = new UUID(2, 2), C = new UUID(2, 3), CHEF = new UUID(3, 1);
    /** La valeur d'un jeton : 5 000 Monnaie. */
    static final long J = 500_000;
    static final ToursRoulette.Regles REGLES = new ToursRoulette.Regles(new BigDecimal("2"), 20, 10, 3);
    static final ProfilRoulette EUROPEENNE = europeenne();

    static ProfilRoulette europeenne() {
        try (InputStreamReader lu = new InputStreamReader(ToursRouletteTest.class.getResourceAsStream("/jeux/roulette.yml"),
                StandardCharsets.UTF_8)) {
            YamlConfiguration y = new YamlConfiguration();
            y.load(lu);
            return ChargeurRoulette.charger(y, new BigDecimal("85"), new BigDecimal("97.5")).get("europeenne");
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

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

    static final class Suivi implements ToursRoulette.Suites {
        record Rendus(UUID joueur, long verse, long garde, boolean annulee) { }
        record Versement(UUID joueur, long gain, boolean verse) { }

        final List<UUID> mises = new ArrayList<>();
        final List<Integer> secondes = new ArrayList<>();
        final List<Rendus> rendus = new ArrayList<>();
        final List<Versement> versements = new ArrayList<>();
        int tirages, resultats, attentes;
        boolean lever;

        private void peutLever() {
            if (lever) {
                throw new IllegalStateException("suite en panne");
            }
        }

        public void mises(Tour tour, UUID joueur) { mises.add(joueur); peutLever(); }
        public void seconde(Tour tour) { secondes.add(tour.secondesRestantes()); peutLever(); }
        public void tirage(Tour tour) { tirages++; peutLever(); }
        public void resultat(Tour tour) { resultats++; peutLever(); }
        public void versement(Tour tour, UUID joueur, long gain, boolean verse) { versements.add(new Versement(joueur, gain, verse)); peutLever(); }
        public void rendus(Tour tour, UUID joueur, long verse, long garde, boolean annulee) {
            rendus.add(new Rendus(joueur, verse, garde, annulee));
            peutLever();
        }
        public void attente(Tour tour) { attentes++; peutLever(); }
    }

    final List<List<Operation>> lots = new ArrayList<>();
    final ComptesFactices comptes = new ComptesFactices();
    final Horloge horloge = new Horloge();
    final Caisses caisses = new Caisses();
    final List<String> journal = new ArrayList<>();
    final Suivi suivi = new Suivi();
    final Ecrivain ecrivain = Ecrivain.synchronePourTests(lots::add);
    final GainsDus gains = new GainsDus(ecrivain, comptes, () -> 1000L, m -> { });
    final ToursRoulette.Ouverture ouverture = new ToursRoulette.Ouverture(EUROPEENNE, J, REGLES, 78);
    final Machine table = table(1);
    boolean ecritureSaine = true;

    static Machine table(long id) {
        return new Machine(id, new CleBloc("superiorworld", (int) id, 64, 0), "casino_table_roulette", ILE, true, 500_000,
                "europeenne", null, Machine.RecordGain.AUCUN, 0L, Modeles.ROULETTE);
    }

    ToursRoulette tours(int... tirages) {
        return tours(Tirage.suite(tirages));
    }

    ToursRoulette tours(Tirage tirage) {
        return new ToursRoulette(caisses, comptes, gains, horloge, tirage, () -> 1000L, () -> ecritureSaine, "opale", suivi,
                journal::add);
    }

    Caisse caisse() {
        return caisses.existante(ILE).orElseThrow();
    }

    void poser(ToursRoulette t, UUID joueur, String... types) {
        for (String type : types) {
            assertNull(t.poser(joueur, table, type, ouverture), type);
        }
    }

    /** Lance les secondes du décompte une par une. */
    void secondes(int n) {
        for (int i = 0; i < n; i++) {
            horloge.toutFinir();
        }
    }

    <T> List<T> ecrites(Class<T> type) {
        return lots.stream().flatMap(List::stream).filter(type::isInstance).map(type::cast).toList();
    }

    /** Les jetons tenus écrits, dans l'ordre où ils ont été posés. */
    List<Long> jetonsEcrits() {
        return ecrites(Operation.GainDuCree.class).stream().filter(g -> g.raison().equals("jeton")).map(Operation.GainDuCree::id).toList();
    }

    /** La manche des tests : A rouge ×2 et zéro, B noir, C 1 à 12 (pire numéro « 0 » à 36 jetons). */
    void troisJoueurs(ToursRoulette t) {
        caisses.de(ILE).deposer(100 * J);
        for (UUID j : List.of(A, B, C)) {
            comptes.soldes.put(j, 10 * J);
        }
        poser(t, A, "rouge", "rouge", "zero");
        poser(t, B, "noir");
        poser(t, C, "douzaine-1");
    }

    @Test
    void lesReglesViennentDeLaConfiguration() throws Exception {
        YamlConfiguration c = new YamlConfiguration();
        c.load(new InputStreamReader(ToursRouletteTest.class.getResourceAsStream("/config.yml"), StandardCharsets.UTF_8));
        assertEquals(new ToursRoulette.Regles(new BigDecimal("2"), 20, 10, 3), ToursRoulette.Regles.de(Settings.lire(c)));
    }

    @Test
    void lePremierJetonOuvreLeDecompte() {
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        ToursRoulette t = tours();
        assertNull(t.poser(A, table, "rouge", ouverture));
        Tour tour = t.de(table).orElseThrow();
        assertSame(tour, t.tour(table));
        assertEquals(Tour.Phase.MISES, tour.phase());
        assertEquals(20, tour.secondesRestantes());
        assertEquals(20, tour.decompteTotal(), "le décompte entier que la barre vide");
        assertEquals(List.of(20), horloge.delais);
        assertEquals(9 * J, comptes.solde(A));
        assertEquals(2 * J, tour.reserve());
        assertEquals(2 * J, caisse().reserve());
        assertEquals(100 * J, caisse().solde(), "un jeton ne va pas dans la caisse avant le règlement");
        assertEquals(1, lots.size());
        assertEquals(1, lots.get(0).size());
        Operation.GainDuCree du = (Operation.GainDuCree) lots.get(0).get(0);
        assertEquals(new Operation.GainDuCree(du.id(), A, J, "jeton", null, 1000L), du);
        assertEquals(List.of(A), suivi.mises);
        assertSame(EUROPEENNE, tour.profil());
        assertEquals(J, tour.jeton());
        assertEquals(1, tour.jetons(A));
        assertEquals(1, tour.jetons(A, "rouge"));
        assertEquals(0, tour.jetons(A, "noir"));
        assertEquals(List.of(A), tour.joueurs());
        assertEquals(1, tour.totalJetons());
        assertEquals(78, tour.dureeTirageTicks());
        assertNull(tour.reglement());
        assertEquals(1, tour.manche().jetons(A, "rouge"), "la manche se lit");
        assertEquals(2 * J, tour.manche().pireCas());
        assertTrue(java.util.Arrays.stream(tour.manche().getClass().getMethods()).map(java.lang.reflect.Method::getName)
                .noneMatch(n -> n.equals("poser") || n.equals("retirer")), "rien ne change la manche hors de ToursRoulette");
    }

    @Test
    void unTourAuReposNAOuvertureNiManche() {
        Tour tour = tours().tour(table);
        assertEquals(Tour.Phase.ATTENTE, tour.phase());
        assertNull(tour.profil());
        assertNull(tour.manche());
        assertNull(tour.reglement());
        assertEquals(0, tour.jeton());
        assertEquals(0, tour.reserve());
        assertEquals(0, tour.secondesRestantes());
        assertEquals(0, tour.decompteTotal());
        assertEquals(0, tour.jetons(A));
        assertEquals(0, tour.jetons(A, "rouge"));
        assertEquals(List.of(), tour.joueurs());
        assertEquals(0, tour.totalJetons());
        assertEquals(List.of(), tour.derniers());
        assertSame(table, tour.table());
    }

    @Test
    void troisJoueursMisent() {
        ToursRoulette t = tours();
        caisses.de(ILE).deposer(100 * J);
        for (UUID j : List.of(A, B, C)) {
            comptes.soldes.put(j, 10 * J);
        }
        long[] reserves = {2 * J, 4 * J, 36 * J};
        String[] typesA = {"rouge", "rouge", "zero"};
        for (int i = 0; i < 3; i++) {
            assertNull(t.poser(A, table, typesA[i], ouverture));
            Tour tour = t.de(table).orElseThrow();
            assertEquals(reserves[i], tour.reserve());
            assertEquals(tour.manche().pireCas(), tour.reserve(), "la réserve est toujours le pire numéro de la manche");
        }
        poser(t, B, "noir");
        poser(t, C, "douzaine-1");
        Tour tour = t.de(table).orElseThrow();
        // zéro paie 36 jetons ; le 1 en paie 4 + 3 ; le 2 en paie 2 + 3
        assertEquals(36 * J, tour.reserve());
        assertEquals(tour.manche().pireCas(), tour.reserve());
        assertEquals(36 * J, caisse().reserve());
        assertEquals(5, jetonsEcrits().size());
        assertEquals(5, gains.enAttente());
        assertEquals(3, tour.jetons(A));
        assertEquals(2, tour.jetons(A, "rouge"));
        assertEquals(List.of(A, B, C), tour.joueurs());
        assertEquals(5, tour.totalJetons());
        assertEquals(List.of(A, A, A, B, C), suivi.mises);
        assertEquals(List.of(20), horloge.delais, "un seul décompte par manche");
    }

    @Test
    void uneCaisseQuiNeCouvrePasRefuseLeJeton() {
        ToursRoulette t = tours();
        caisses.de(ILE).deposer(72 * J);
        comptes.soldes.put(A, 10 * J);
        comptes.soldes.put(B, 10 * J);
        poser(t, A, "zero", "zero");
        assertEquals(72 * J, caisse().reserve());
        assertEquals(0, caisse().disponible());
        assertEquals(Refus.CAISSE, t.poser(A, table, "zero", ouverture));
        assertEquals(8 * J, comptes.solde(A));
        assertEquals(2, lots.size());
        assertEquals(72 * J, t.de(table).orElseThrow().reserve());
        assertEquals(72 * J, caisse().reserve());
        // le pire numéro reste « 0 » à 72 jetons : un jeton qui ne le monte pas n'a besoin de rien de plus dans la caisse
        assertNull(t.poser(B, table, "rouge", ouverture));
        assertEquals(72 * J, caisse().reserve());
        assertEquals(9 * J, comptes.solde(B));
    }

    @Test
    void sansCaisseLeJetonEstRefuse() {
        ToursRoulette t = tours();
        comptes.soldes.put(A, 10 * J);
        assertEquals(Refus.CAISSE, t.poser(A, table, "rouge", ouverture));
        assertEquals(10 * J, comptes.solde(A));
        assertTrue(lots.isEmpty());
        assertEquals(Tour.Phase.ATTENTE, t.tour(table).phase());
    }

    @Test
    void dixJetonsAuPlusParJoueur() {
        ToursRoulette t = tours();
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 20 * J);
        for (int i = 0; i < 10; i++) {
            poser(t, A, "rouge");
        }
        assertEquals(Refus.JETONS_MAX, t.poser(A, table, "rouge", ouverture));
        assertEquals(Refus.JETONS_MAX, t.poser(A, table, "noir", ouverture));
        assertEquals(10 * J, comptes.solde(A));
        assertEquals(10, lots.size());
        assertEquals(20 * J, caisse().reserve());
        assertEquals(10, t.de(table).orElseThrow().jetons(A));
    }

    @Test
    void unSoldeInsuffisantRendLaReserve() {
        ToursRoulette t = tours();
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, J / 2);
        comptes.soldes.put(B, 10 * J);
        // au repos : rien n'est réservé, aucune manche ne s'ouvre
        assertEquals(Refus.SOLDE, t.poser(A, table, "zero", ouverture));
        assertEquals(0, caisse().reserve());
        assertEquals(Tour.Phase.ATTENTE, t.tour(table).phase());
        assertTrue(horloge.delais.isEmpty());
        poser(t, B, "rouge");
        assertEquals(Refus.SOLDE, t.poser(A, table, "zero", ouverture));
        assertEquals(2 * J, caisse().reserve());
        assertEquals(2 * J, t.de(table).orElseThrow().reserve());
        assertEquals(J / 2, comptes.solde(A));
        // l'économie qui refuse ou qui lève : même refus, rien ne bouge
        comptes.soldes.put(A, 10 * J);
        comptes.refuseRetrait = true;
        assertEquals(Refus.SOLDE, t.poser(A, table, "zero", ouverture));
        comptes.refuseRetrait = false;
        comptes.planteSolde = true;
        assertEquals(Refus.SOLDE, t.poser(A, table, "zero", ouverture));
        comptes.planteSolde = false;
        comptes.planteRetrait = true;
        assertEquals(Refus.SOLDE, t.poser(A, table, "zero", ouverture));
        comptes.planteRetrait = false;
        assertEquals(2 * J, caisse().reserve());
        assertEquals(10 * J, comptes.solde(A));
        assertEquals(1, lots.size(), "seul le jeton de B est écrit");
    }

    @Test
    void reprendreUnJetonLeRendEtBaisseLaReserve() {
        ToursRoulette t = tours();
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        poser(t, A, "zero", "rouge");
        assertEquals(36 * J, caisse().reserve());
        List<Long> tenus = jetonsEcrits();
        assertTrue(t.reprendre(A, table, "zero"));
        assertEquals(List.of(new Operation.GainDuSolde(tenus.get(1))), lots.get(lots.size() - 1), "le dernier jeton tenu du joueur");
        assertEquals(9 * J, comptes.solde(A));
        Tour tour = t.de(table).orElseThrow();
        assertEquals(2 * J, tour.reserve());
        assertEquals(2 * J, caisse().reserve());
        assertEquals(List.of(new Suivi.Rendus(A, J, 0, false)), suivi.rendus);
        assertFalse(t.reprendre(A, table, "zero"), "plus de jeton sur zéro");
        assertFalse(t.reprendre(B, table, "rouge"), "B n'a rien posé");
        assertFalse(t.reprendre(A, table, "inconnu"), "un type que le profil n'a pas");
        assertTrue(t.reprendre(A, table, "rouge"));
        assertEquals(Tour.Phase.ATTENTE, tour.phase());
        assertEquals(0, tour.reserve());
        assertEquals(0, caisse().reserve());
        assertEquals(10 * J, comptes.solde(A));
        assertEquals(1, suivi.attentes);
        assertEquals(0, gains.enAttente());
        int ecrits = lots.size();
        // la seconde planifiée par la manche finie ne fait plus rien
        horloge.toutFinir();
        assertEquals(Tour.Phase.ATTENTE, tour.phase());
        assertEquals(ecrits, lots.size());
        assertEquals(List.of(20), horloge.delais);
        assertTrue(suivi.secondes.isEmpty());
    }

    /** Un jeton repris quitte la manche : le règlement ne voit que les jetons encore tenus. */
    @Test
    void unJetonReprisNeBloquePasLeReglement() {
        ToursRoulette t = tours(1);
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        poser(t, A, "rouge", "zero", "noir");
        assertTrue(t.reprendre(A, table, "zero"));
        secondes(20);
        Tour tour = t.de(table).orElseThrow();
        assertEquals(Tour.Phase.TIRAGE, tour.phase());
        List<Operation> regle = lots.get(lots.size() - 1);
        assertEquals(2, regle.stream().filter(Operation.GainDuSolde.class::isInstance).count());
        assertEquals(1, ecrites(Operation.PartieJouee.class).size());
        assertEquals(2 * J, ecrites(Operation.PartieJouee.class).get(0).mise());
    }

    @Test
    void leDecompteTireAZeroEtRegleToutEnUnGroupe() {
        ToursRoulette t = tours(1);
        troisJoueurs(t);
        List<Long> tenus = jetonsEcrits();
        secondes(19);
        Tour tour = t.de(table).orElseThrow();
        assertEquals(Tour.Phase.MISES, tour.phase());
        assertEquals(1, tour.secondesRestantes());
        assertEquals(List.of(19, 18, 17, 16, 15, 14, 13, 12, 11, 10, 9, 8, 7, 6, 5, 4, 3, 2, 1), suivi.secondes);
        secondes(1);
        assertEquals(Tour.Phase.TIRAGE, tour.phase());
        assertTrue(table.occupee(), "casse et réglages refusés jusqu'au repos");
        assertEquals(1, suivi.tirages);
        List<Operation> groupe = lots.get(lots.size() - 1);
        assertEquals(12, groupe.size());
        for (int i = 0; i < 5; i++) {
            assertEquals(new Operation.GainDuSolde(tenus.get(i)), groupe.get(i));
        }
        Operation.GainDuCree gainA = (Operation.GainDuCree) groupe.get(5);
        Operation.GainDuCree gainC = (Operation.GainDuCree) groupe.get(6);
        Operation.PartieJouee partieA = (Operation.PartieJouee) groupe.get(7);
        Operation.PartieJouee partieB = (Operation.PartieJouee) groupe.get(8);
        Operation.PartieJouee partieC = (Operation.PartieJouee) groupe.get(9);
        assertEquals(new Operation.GainDuCree(gainA.id(), A, 4 * J, "partie", partieA.id(), 1000L), gainA);
        assertEquals(new Operation.GainDuCree(gainC.id(), C, 3 * J, "partie", partieC.id(), 1000L), gainC);
        assertEquals(new Operation.PartieJouee(partieA.id(), 1, ILE, A, "roulette", 3 * J, 30_000, 4 * J, "1 rouge", 1000L), partieA);
        assertEquals(new Operation.PartieJouee(partieB.id(), 1, ILE, B, "roulette", J, 10_000, 0, "1 rouge", 1000L), partieB);
        assertEquals(new Operation.PartieJouee(partieC.id(), 1, ILE, C, "roulette", J, 10_000, 3 * J, "1 rouge", 1000L), partieC);
        assertEquals(3, List.of(partieA.id(), partieB.id(), partieC.id()).stream().distinct().count());
        assertEquals(new Operation.SoldeCaisse(ILE, 100 * J - 7 * J + 5 * J - 50_000, 1000L), groupe.get(10));
        Operation.MachineEcrite machine = (Operation.MachineEcrite) groupe.get(11);
        assertEquals(4 * J, machine.recordGain());
        assertEquals(A, machine.recordJoueur());
        assertEquals(new Machine.RecordGain(4 * J, A, 1000L), table.record());
        // mises = gains + taxes + ce que la caisse a perdu
        long deltaCaisse = caisse().solde() - 100 * J;
        assertEquals(-1_050_000, deltaCaisse);
        assertEquals(2_500_000, 3_500_000 + 50_000 + deltaCaisse);
        assertEquals(0, tour.reserve());
        assertEquals(0, caisse().reserve());
        assertEquals(78, horloge.delais.get(horloge.delais.size() - 1));
        ToursRoulette.Reglement r = tour.reglement();
        assertEquals("1", r.numero());
        assertEquals(Roue.Couleur.ROUGE, r.couleur());
        assertEquals(Map.of(A, 3 * J, B, J, C, J), r.mises());
        assertEquals(Map.of(A, 30_000L, B, 10_000L, C, 10_000L), r.taxes());
        assertEquals(Map.of(A, 4 * J, C, 3 * J), r.gains());
        assertEquals(0, r.recordAvant());
        assertEquals(A, r.recordJoueur());
        assertEquals(List.of(A, B, C), tour.joueurs(), "la manche reste lisible pendant la bille");
        assertEquals(0, gains.totalDu(B));
        assertEquals(4 * J, gains.totalDu(A), "le gain est dû, pas encore versé");
        assertEquals(7 * J, comptes.solde(A));
    }

    @Test
    void unNumeroSansGagnantEcritLesPartiesEtLaCaisse() {
        ToursRoulette t = tours(0);
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        poser(t, A, "rouge");
        secondes(20);
        List<Operation> groupe = lots.get(lots.size() - 1);
        assertEquals(3, groupe.size());
        assertEquals(new Operation.GainDuSolde(jetonsEcrits().get(0)), groupe.get(0));
        Operation.PartieJouee partie = (Operation.PartieJouee) groupe.get(1);
        assertEquals("0 vert", partie.resultat());
        assertEquals(0, partie.gain());
        assertEquals(new Operation.SoldeCaisse(ILE, 100 * J + J - 10_000, 1000L), groupe.get(2));
        assertEquals(Machine.RecordGain.AUCUN, table.record());
        assertNull(t.de(table).orElseThrow().reglement().recordJoueur());
    }

    @Test
    void lesGainsSontVersesALaFinDeLaBille() {
        ToursRoulette t = tours(1);
        troisJoueurs(t);
        secondes(20);
        List<Long> dusC = ecrites(Operation.GainDuCree.class).stream().filter(g -> g.joueur().equals(C) && g.raison().equals("partie"))
                .map(Operation.GainDuCree::id).toList();
        comptes.horsLigne.add(C);
        horloge.toutFinir();
        Tour tour = t.de(table).orElseThrow();
        assertEquals(Tour.Phase.RESULTAT, tour.phase());
        assertEquals(1, suivi.resultats);
        assertEquals(11 * J, comptes.solde(A));
        assertEquals(List.of(new Suivi.Versement(A, 4 * J, true), new Suivi.Versement(C, 3 * J, false)), suivi.versements);
        assertEquals(3 * J, gains.totalDu(C), "la ligne de C reste");
        assertEquals(1, dusC.size());
        assertEquals(List.of("1"), tour.derniers());
        assertEquals(60, horloge.delais.get(horloge.delais.size() - 1));
        comptes.horsLigne.remove(C);
        gains.connexion(C);
        gains.connexion(C);
        assertEquals(12 * J, comptes.solde(C), "payé une fois");
        horloge.toutFinir();
        assertEquals(Tour.Phase.ATTENTE, tour.phase());
        assertFalse(table.occupee());
        assertNull(tour.manche());
        assertNull(tour.reglement());
        assertNull(tour.profil());
        assertEquals(1, suivi.attentes);
        assertEquals(List.of("1"), tour.derniers());
        assertEquals(9 * J, comptes.solde(B), "B a perdu son jeton noir");
        assertEquals(0, gains.enAttente(), "plus rien n'est dû");
    }

    /** Un gagnant revenu pendant la bille est payé à sa connexion ; la fin de la bille ne le paie pas une deuxième fois. */
    @Test
    void unGagnantRevenuPendantLaBilleEstPayeUneFois() {
        ToursRoulette t = tours(1);
        troisJoueurs(t);
        comptes.horsLigne.add(C);
        secondes(20);
        comptes.horsLigne.remove(C);
        gains.connexion(C);
        assertEquals(12 * J, comptes.solde(C));
        horloge.toutFinir();
        assertEquals(12 * J, comptes.solde(C), "jamais deux fois");
        assertEquals(List.of(new Suivi.Versement(A, 4 * J, true), new Suivi.Versement(C, 3 * J, true)), suivi.versements);
        horloge.toutFinir();
        assertEquals(Tour.Phase.ATTENTE, t.de(table).orElseThrow().phase(), "la manche n'attend pas le versement");
    }

    @Test
    void lesDerniersNumerosSontHuitAuPlus() {
        ToursRoulette t = tours(0, 1, 2, 3, 4, 5, 6, 7, 8);
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 100 * J);
        for (int i = 0; i < 9; i++) {
            poser(t, A, "rouge");
            secondes(20);
            horloge.toutFinir();
            horloge.toutFinir();
        }
        assertEquals(List.of("8", "7", "6", "5", "4", "3", "2", "1"), t.de(table).orElseThrow().derniers());
        assertEquals(ToursRoulette.DERNIERS, t.de(table).orElseThrow().derniers().size());
    }

    @Test
    void annulerPendantLesMisesRendChaqueJetonUneFois() {
        ToursRoulette t = tours();
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        comptes.soldes.put(B, 10 * J);
        poser(t, A, "rouge", "noir");
        poser(t, B, "zero");
        comptes.horsLigne.add(B);
        assertTrue(t.annuler(table, ToursRoulette.FERMEE));
        assertEquals(10 * J, comptes.solde(A));
        assertEquals(List.of(new Suivi.Rendus(A, 2 * J, 0, true), new Suivi.Rendus(B, 0, J, true)), suivi.rendus);
        assertEquals(J, gains.totalDu(B), "la ligne de B reste, payée à sa connexion");
        assertEquals(9 * J, comptes.solde(B));
        assertTrue(journal.contains("manche annulée sur la table 1 (table fermée), 3 jetons rendus"), journal.toString());
        Tour tour = t.de(table).orElseThrow();
        assertEquals(Tour.Phase.ATTENTE, tour.phase());
        assertEquals(1, suivi.attentes);
        comptes.horsLigne.remove(B);
        gains.connexion(B);
        gains.connexion(B);
        assertEquals(10 * J, comptes.solde(B));
        int ecrits = lots.size();
        assertFalse(t.annuler(table, ToursRoulette.FERMEE));
        assertEquals(ecrits, lots.size());
        assertEquals(2, suivi.rendus.size());
        assertEquals(100 * J, caisse().solde(), "la caisse est exactement comme avant le premier jeton");
        assertEquals(0, caisse().reserve());
        assertEquals(0, tour.reserve());
        horloge.toutFinir();
        assertEquals(Tour.Phase.ATTENTE, tour.phase(), "le décompte de la manche annulée ne tire rien");
        assertEquals(ecrits, lots.size());
        assertEquals(0, gains.enAttente());
    }

    @Test
    void annulerApresRienNeVaPlusNeChangeRien() {
        ToursRoulette t = tours(1);
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        poser(t, A, "rouge");
        secondes(20);
        int ecrits = lots.size();
        assertFalse(t.annuler(table, ToursRoulette.FERMEE));
        assertEquals(ecrits, lots.size());
        assertEquals(Tour.Phase.TIRAGE, t.de(table).orElseThrow().phase());
        assertTrue(suivi.rendus.isEmpty());
        horloge.toutFinir();
        assertEquals(11 * J, comptes.solde(A));
        assertFalse(t.annuler(table, ToursRoulette.FERMEE), "ni pendant le numéro sorti");
    }

    @Test
    void annulerUneTableSansMancheNeFaitRien() {
        ToursRoulette t = tours();
        assertFalse(t.annuler(table, ToursRoulette.FERMEE));
        assertTrue(t.de(table).isEmpty());
        assertTrue(journal.isEmpty());
    }

    @Test
    void retraitPendantLeTiragePaieQuandMeme() {
        ToursRoulette t = tours(1);
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        poser(t, A, "rouge");
        secondes(20);
        t.retrait(table);
        assertTrue(t.de(table).isPresent());
        horloge.toutFinir();
        assertEquals(11 * J, comptes.solde(A));
        assertTrue(t.de(table).isPresent());
        horloge.toutFinir();
        assertTrue(t.de(table).isEmpty(), "le tour d'une table retirée s'oublie au repos");
        assertFalse(table.occupee());
    }

    @Test
    void retraitPendantLesMisesRendLesJetonsEtOublieLaTable() {
        ToursRoulette t = tours();
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        poser(t, A, "rouge", "zero");
        t.retrait(table);
        assertEquals(10 * J, comptes.solde(A));
        assertEquals(0, caisse().reserve());
        assertTrue(t.de(table).isEmpty());
        assertTrue(journal.contains("manche annulée sur la table 1 (table retirée), 2 jetons rendus"), journal.toString());
        t.retrait(table);
        assertEquals(10 * J, comptes.solde(A));
        assertEquals(List.of(new Suivi.Rendus(A, 2 * J, 0, true)), suivi.rendus);
    }

    @Test
    void rienNeVaPlusRefuseLesJetons() {
        ToursRoulette t = tours(1);
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        comptes.soldes.put(B, 10 * J);
        poser(t, A, "rouge");
        secondes(20);
        int ecrits = lots.size();
        assertEquals(Refus.MISES_FERMEES, t.poser(B, table, "noir", ouverture));
        assertEquals(Refus.MISES_FERMEES, t.poser(A, table, "rouge", ouverture));
        assertFalse(t.reprendre(A, table, "rouge"));
        assertEquals(ecrits, lots.size());
        assertEquals(9 * J, comptes.solde(A));
        assertEquals(10 * J, comptes.solde(B));
        horloge.toutFinir();
        assertEquals(Tour.Phase.RESULTAT, t.de(table).orElseThrow().phase());
        ecrits = lots.size();
        assertEquals(Refus.MISES_FERMEES, t.poser(B, table, "noir", ouverture));
        assertFalse(t.reprendre(A, table, "rouge"));
        assertEquals(ecrits, lots.size());
        assertEquals(11 * J, comptes.solde(A));
        assertEquals(10 * J, comptes.solde(B));
        assertEquals(0, caisse().reserve());
    }

    @Test
    void unRetraitDuProprietairePendantLesMisesEstPlafonne() {
        ToursRoulette t = tours(0);
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        poser(t, A, "zero");
        assertEquals(36 * J, caisse().reserve());
        Guichet guichet = new Guichet(caisses, comptes, gains, ecrivain, () -> 1000L, () -> true, ile -> true);
        Guichet.Issue issue = guichet.retirer(CHEF, ILE, 100 * J, verse -> { });
        assertTrue(issue.ok());
        assertEquals(64 * J, issue.montant());
        assertEquals(Guichet.Plafond.RESERVE, issue.plafond(100 * J));
        assertEquals(64 * J, comptes.solde(CHEF));
        assertEquals(36 * J, caisse().solde());
        secondes(20);
        horloge.toutFinir();
        assertEquals(10 * J - J + 36 * J, comptes.solde(A));
        assertEquals(490_000, caisse().solde(), "36 jetons payés sur la réserve, la mise moins la taxe encaissée");
        assertTrue(caisse().solde() >= 0);
        assertEquals(0, caisse().reserve());
    }

    @Test
    void uneIleFermeePendantLesMisesRendLesJetonsAvantLaCaisse() {
        ToursRoulette t = tours();
        Registre registre = new Registre();
        registre.ajouter(table);
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        comptes.soldes.put(B, 10 * J);
        poser(t, A, "rouge", "zero");
        poser(t, B, "noir");
        comptes.horsLigne.add(B);
        List<Long> tenusA = jetonsEcrits().subList(0, 2);
        int avant = lots.size();
        new FermetureIle(registre, caisses, gains, ecrivain, t::retrait, () -> 1000L, journal::add).fermer(ILE, CHEF);
        assertEquals(10 * J, comptes.solde(A), "rendu tout de suite");
        assertEquals(J, gains.totalDu(B), "la ligne de B reste, payée à sa connexion");
        assertEquals(100 * J, comptes.solde(CHEF));
        assertTrue(journal.stream().noneMatch(l -> l.contains("tenait encore")), journal.toString());
        int suppression = -1;
        List<Integer> rendusA = new ArrayList<>();
        for (int i = avant; i < lots.size(); i++) {
            List<Operation> lot = lots.get(i);
            if (lot.contains(new Operation.IleSupprimee(ILE))) {
                suppression = i;
                Operation.GainDuCree chef = (Operation.GainDuCree) lot.get(0);
                assertEquals(CHEF, chef.joueur());
                assertEquals(100 * J, chef.montant(), "la caisse entière : la réserve est déjà rendue");
            }
            if (lot.size() == 1 && lot.get(0) instanceof Operation.GainDuSolde s && tenusA.contains(s.id())) {
                rendusA.add(i);
            }
        }
        assertTrue(suppression > 0);
        assertEquals(2, rendusA.size());
        assertTrue(rendusA.get(1) < suppression, "les jetons sont rendus avant la caisse");
        assertTrue(t.de(table).isEmpty());
        assertTrue(table.retiree());
    }

    @Test
    void unCrashPendantLesMisesRembourseALaConnexion() {
        ToursRoulette t = tours();
        comptes.soldes.put(CHEF, 100 * J);
        new Guichet(caisses, comptes, gains, ecrivain, () -> 1000L, () -> true, ile -> true).deposer(CHEF, ILE, 100 * J);
        comptes.soldes.put(A, 10 * J);
        poser(t, A, "rouge", "zero");
        assertEquals(8 * J, comptes.solde(A));
        // le serveur s'arrête net : ce que la base a gardé est relu par un plugin neuf
        List<Operation.SoldeCaisse> soldes = ecrites(Operation.SoldeCaisse.class);
        assertEquals(1, soldes.size(), "aucun solde de caisse n'est écrit pendant les mises");
        Caisses fraiches = new Caisses();
        fraiches.charger(Map.of(ILE, soldes.get(0).solde()));
        assertEquals(100 * J, fraiches.existante(ILE).orElseThrow().solde());
        assertEquals(0, fraiches.existante(ILE).orElseThrow().reserve());
        List<Lectures.GainDuLu> lus = ecrites(Operation.GainDuCree.class).stream()
                .map(g -> new Lectures.GainDuLu(g.id(), g.joueur(), g.montant(), g.raison(), g.partie(), g.date())).toList();
        assertEquals(2, lus.size());
        GainsDus frais = new GainsDus(Ecrivain.synchronePourTests(l -> { }), comptes, () -> 2000L, m -> { });
        frais.charger(lus);
        frais.connexion(A);
        frais.connexion(A);
        assertEquals(10 * J, comptes.solde(A), "chaque jeton revient une fois");
    }

    @Test
    void uneEcritureMalsaineRefuse() {
        ToursRoulette t = tours();
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        ecritureSaine = false;
        assertEquals(Refus.BASE, t.poser(A, table, "rouge", ouverture));
        assertTrue(lots.isEmpty());
        assertEquals(10 * J, comptes.solde(A));
        assertEquals(0, caisse().reserve());
        assertTrue(t.de(table).isEmpty());
        assertTrue(horloge.delais.isEmpty());
        assertTrue(suivi.mises.isEmpty());
        // pendant la manche aussi : un jeton ne vit qu'une fois sa ligne écrite
        ecritureSaine = true;
        poser(t, A, "rouge");
        ecritureSaine = false;
        assertEquals(Refus.BASE, t.poser(A, table, "noir", ouverture));
        assertEquals(9 * J, comptes.solde(A));
        assertEquals(1, lots.size());
    }

    @Test
    void laPauseDuStaffRefuseUnNouveauJetonMaisLaMancheEnCoursSeTermine() {
        ToursRoulette t = tours();
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        poser(t, A, "rouge");
        t.pause(() -> true);
        assertEquals(Refus.PAUSE, t.poser(A, table, "noir", ouverture));
        assertEquals(9 * J, comptes.solde(A));
        assertTrue(t.de(table).isPresent(), "la manche déjà ouverte reste");
        t.pause(() -> false);
        poser(t, A, "noir");
        assertEquals(8 * J, comptes.solde(A));
    }

    @Test
    void unTirageEnPanneRendLesJetons() {
        ToursRoulette t = tours(Tirage.suite());
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        comptes.soldes.put(B, 10 * J);
        poser(t, A, "rouge", "zero");
        poser(t, B, "noir");
        secondes(20);
        Tour tour = t.de(table).orElseThrow();
        assertEquals(Tour.Phase.ATTENTE, tour.phase());
        assertEquals(10 * J, comptes.solde(A));
        assertEquals(10 * J, comptes.solde(B));
        assertEquals(0, tour.reserve());
        assertEquals(0, caisse().reserve());
        assertEquals(100 * J, caisse().solde());
        assertFalse(table.occupee());
        assertEquals(1, journal.stream().filter(l -> l.contains("tirage en panne")).count(), journal.toString());
        assertTrue(ecrites(Operation.PartieJouee.class).isEmpty());
        assertEquals(0, suivi.tirages);
        assertEquals(0, gains.enAttente());
    }

    @Test
    void uneTableFermeeOuRetireeRefuse() {
        ToursRoulette t = tours();
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        table.ouverte(false);
        assertEquals(Refus.INDISPONIBLE, t.poser(A, table, "rouge", ouverture));
        Machine retiree = table(2);
        Registre registre = new Registre();
        registre.ajouter(retiree);
        registre.retirer(retiree);
        assertEquals(Refus.INDISPONIBLE, t.poser(A, retiree, "rouge", ouverture));
        assertTrue(t.de(retiree).isEmpty());
        assertEquals(Tour.Phase.ATTENTE, t.tour(retiree).phase());
        assertTrue(t.de(retiree).isEmpty(), "le tour d'une table retirée n'est pas gardé");
        assertEquals(Refus.INDISPONIBLE, t.poser(A, table(3), "inconnu", ouverture), "un type que le profil n'a pas");
        assertEquals(10 * J, comptes.solde(A));
        assertTrue(lots.isEmpty());
        assertEquals(0, caisse().reserve());
    }

    @Test
    void arreterAnnuleLesMisesEtPlusRienNeTourne() {
        ToursRoulette t = tours(1);
        Machine autre = table(2);
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        comptes.soldes.put(B, 10 * J);
        comptes.soldes.put(C, 10 * J);
        assertNull(t.poser(A, autre, "rouge", ouverture));
        secondes(20);
        assertEquals(Tour.Phase.TIRAGE, t.de(autre).orElseThrow().phase());
        poser(t, B, "rouge");
        t.arreter();
        assertEquals(10 * J, comptes.solde(B));
        assertEquals(List.of(new Suivi.Rendus(B, J, 0, true)), suivi.rendus);
        assertEquals(Tour.Phase.ATTENTE, t.de(table).orElseThrow().phase());
        assertTrue(journal.contains("manche annulée sur la table 1 (plugin arrêté), 1 jetons rendus"), journal.toString());
        int ecrits = lots.size();
        secondes(3);
        assertEquals(9 * J, comptes.solde(A), "le gain n'est pas versé après l'arrêt");
        assertEquals(2 * J, gains.totalDu(A), "il reste dû, payé à la connexion après le redémarrage");
        assertEquals(Tour.Phase.TIRAGE, t.de(autre).orElseThrow().phase());
        assertEquals(ecrits, lots.size());
        assertEquals(Refus.INDISPONIBLE, t.poser(C, table, "rouge", ouverture));
        assertFalse(t.reprendre(B, table, "rouge"));
        assertEquals(10 * J, comptes.solde(C));
        assertEquals(ecrits, lots.size());
    }

    /** Ce qui se montre peut lever : c'est journalisé, l'argent ne bouge pas autrement. */
    @Test
    void uneSuiteQuiLeveNeChangeRienALArgent() {
        ToursRoulette t = tours(1);
        suivi.lever = true;
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        assertNull(t.poser(A, table, "rouge", ouverture));
        assertEquals(9 * J, comptes.solde(A));
        assertFalse(journal.isEmpty());
        secondes(20);
        assertEquals(Tour.Phase.TIRAGE, t.de(table).orElseThrow().phase());
        horloge.toutFinir();
        assertEquals(11 * J, comptes.solde(A));
        horloge.toutFinir();
        assertEquals(Tour.Phase.ATTENTE, t.de(table).orElseThrow().phase());
        assertFalse(table.occupee());
    }

    /** Un planificateur qui ne planifie plus (plugin en arrêt) : la manche qui s'ouvre est rendue tout de suite. */
    @Test
    void unDecompteImpossibleAPlanifierRendLeJeton() {
        Planificateur arrete = (ticks, action) -> {
            throw new IllegalStateException("plugin désactivé");
        };
        ToursRoulette t = new ToursRoulette(caisses, comptes, gains, arrete, Tirage.suite(), () -> 1000L, () -> true, "opale", suivi,
                journal::add);
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        assertEquals(Refus.INDISPONIBLE, t.poser(A, table, "rouge", ouverture));
        assertEquals(10 * J, comptes.solde(A));
        assertEquals(0, caisse().reserve());
        assertEquals(0, gains.enAttente());
        assertEquals(Tour.Phase.ATTENTE, t.de(table).orElseThrow().phase());
        assertEquals(Collections.emptyList(), suivi.mises);
        // une manche jamais annoncée : le joueur ne lit que le refus, pas aussi « Manche annulée »
        assertEquals(Collections.emptyList(), suivi.rendus);
        assertEquals(0, suivi.attentes);
        assertTrue(journal.stream().noneMatch(l -> l.contains("manche annulée")), journal.toString());
        assertTrue(journal.stream().anyMatch(l -> l.contains("pas ouverte") && l.contains("rendu")), journal.toString());
    }

    /** La fin de la bille ne peut pas se planifier (plugin en arrêt) : la manche est réglée, ses gains partent tout de suite. */
    @Test
    void uneBilleImpossibleAPlanifierPaieToutDeSuite() {
        Planificateur sansBille = (ticks, action) -> {
            if (ticks == 78) {
                throw new IllegalStateException("plugin désactivé");
            }
            horloge.apres(ticks, action);
        };
        ToursRoulette t = new ToursRoulette(caisses, comptes, gains, sansBille, Tirage.suite(1), () -> 1000L, () -> true, "opale",
                suivi, journal::add);
        troisJoueurs(t);
        secondes(20);
        Tour tour = t.de(table).orElseThrow();
        assertEquals(Tour.Phase.RESULTAT, tour.phase(), "la bille tombe aussitôt");
        assertEquals(1, suivi.tirages);
        assertEquals(1, suivi.resultats);
        assertEquals(11 * J, comptes.solde(A));
        assertEquals(12 * J, comptes.solde(C));
        assertEquals(List.of(new Suivi.Versement(A, 4 * J, true), new Suivi.Versement(C, 3 * J, true)), suivi.versements);
        assertEquals(0, gains.enAttente(), "chaque gain payé une fois");
        horloge.toutFinir();
        assertEquals(Tour.Phase.ATTENTE, tour.phase());
        assertFalse(table.occupee());
    }

    /**
     * Un invariant cassé (la caisse tient moins que la réserve de la manche) se voit avant que rien ne s'écrive : la manche est
     * annulée et chaque jeton rendu, au lieu d'écrire en base un solde que la mémoire n'aurait pas.
     */
    @Test
    void uneCaisseQuiNeTientPlusLaReserveAnnuleAvantToutEcrit() {
        ToursRoulette t = tours(1);
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        poser(t, A, "rouge");
        caisse().liberer(J);
        secondes(20);
        Tour tour = t.de(table).orElseThrow();
        assertEquals(Tour.Phase.ATTENTE, tour.phase());
        assertTrue(ecrites(Operation.PartieJouee.class).isEmpty(), "rien d'écrit pour la manche");
        assertTrue(ecrites(Operation.SoldeCaisse.class).isEmpty());
        assertEquals(10 * J, comptes.solde(A), "le jeton revient");
        assertEquals(100 * J, caisse().solde());
        assertEquals(0, suivi.tirages);
        assertFalse(table.occupee());
        assertEquals(1, journal.stream().filter(l -> l.contains("tirage en panne")).count(), journal.toString());
    }

    /** Le dernier jeton repris puis un jeton reposé aussitôt : la seconde de l'ancienne manche, encore planifiée, ne compte pas. */
    @Test
    void uneMancheRouverteApresLeDernierJetonReprisNeDecompteQuUneFois() {
        ToursRoulette t = tours(1);
        caisses.de(ILE).deposer(100 * J);
        comptes.soldes.put(A, 10 * J);
        poser(t, A, "rouge");
        assertTrue(t.reprendre(A, table, "rouge"));
        poser(t, A, "noir");
        Tour tour = t.de(table).orElseThrow();
        assertEquals(Tour.Phase.MISES, tour.phase());
        assertEquals(List.of(20, 20), horloge.delais, "l'ancienne seconde est encore planifiée");
        secondes(1);
        assertEquals(19, tour.secondesRestantes(), "une seule seconde comptée");
        assertEquals(List.of(19), suivi.secondes);
        secondes(19);
        assertEquals(Tour.Phase.TIRAGE, tour.phase());
        assertEquals(1, suivi.tirages);
        assertEquals(1, ecrites(Operation.PartieJouee.class).size());
        assertEquals(J, ecrites(Operation.PartieJouee.class).get(0).mise());
    }
}
