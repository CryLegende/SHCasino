package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.argent.ComptesFactices;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.Cry_Legende.sHCasino.jeux.cascade.ProfilCascade;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.rendu.TrajetCascadeTest;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * La rafale de la Cascade au niveau du service des parties : plusieurs billes en route sur une machine, chacune une partie à part
 * (sa mise, sa ligne, son gain dû, son versement), un clic maintenu qui lâche une bille par intervalle, une machine qui reste à
 * son joueur jusqu'à sa dernière bille.
 */
class ServicePartiesRafaleTest {

    static final UUID A = ServicePartiesTest.A, B = ServicePartiesTest.B, ILE = ServicePartiesTest.ILE;
    static final ServiceParties.Rafale RAFALE = new ServiceParties.Rafale(4, 10);
    static final ServiceParties.Regles SANS_CONFIRMATION = regles(false, RAFALE);
    static final ServiceParties.Regles AVEC_CONFIRMATION = regles(true, RAFALE);
    static final int[] BORD = ServicePartiesCascadeTest.BORD, CENTRE = ServicePartiesCascadeTest.CENTRE;
    /** La mise des billes de ces tests : ×11 au bord de la normale, ×0,4 au centre. */
    static final long MISE = 100_000;

    static ProfilCascade normale;

    final List<List<Operation>> lots = new ArrayList<>();
    final ComptesFactices comptes = new ComptesFactices();
    final Caisses caisses = new Caisses();
    final ServicePartiesTest.Horloge horloge = new ServicePartiesTest.Horloge();
    final Verrous verrous = new Verrous();
    final Confirmations confirmations = new Confirmations(() -> horloge.ms);

    static ServiceParties.Regles regles(boolean confirmation, ServiceParties.Rafale rafale) {
        return new ServiceParties.Regles(new BigDecimal("2"), confirmation, 5, 250, 300, rafale);
    }

    static ProfilCascade normale() throws Exception {
        if (normale == null) {
            normale = ServicePartiesCascadeTest.normale();
        }
        return normale;
    }

    ServiceParties service(int... tirages) {
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lots::add);
        GainsDus gains = new GainsDus(ecrivain, comptes, () -> horloge.ms, m -> { });
        return new ServiceParties(caisses, comptes, gains, ecrivain, verrous, confirmations, horloge, Tirage.suite(tirages),
                () -> horloge.ms, () -> true, "opale", m -> { });
    }

    static int[] suite(int[]... parties) {
        return ServicePartiesTest.suite(parties);
    }

    Caisse caisse() {
        return caisses.existante(ILE).orElseThrow();
    }

    /** Un clic frais (le précédent date de plus d'une seconde) de {@code joueur}. */
    ServiceParties.Resultat clic(ServiceParties s, UUID joueur, Machine m, ServiceParties.Regles regles, ServicePartiesTest.Suivi suivi)
            throws Exception {
        horloge.ms += 1_000;
        return s.jouer(joueur, m, normale(), regles, 70, suivi);
    }

    /** Un clic maintenu : le client répète le clic tous les 4 ticks, 200 ms après le précédent. */
    ServiceParties.Resultat maintenu(ServiceParties s, UUID joueur, Machine m, ServiceParties.Regles regles, ServicePartiesTest.Suivi suivi)
            throws Exception {
        horloge.ms += 200;
        return s.jouer(joueur, m, normale(), regles, 70, suivi);
    }

    // ---- plusieurs billes en route ----

    @Test void plusieursBillesRoulentEnMemeTempsChacuneAvecSaMiseSonGainEtSaLigne() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 2_000_000L);
        ServiceParties s = service(suite(BORD, CENTRE, CENTRE));
        Machine m = ServicePartiesCascadeTest.cascade(1, MISE);
        ServicePartiesTest.Suivi suivi = new ServicePartiesTest.Suivi();

        ServiceParties.Resultat un = clic(s, A, m, SANS_CONFIRMATION, suivi);
        ServiceParties.Resultat deux = clic(s, A, m, SANS_CONFIRMATION, suivi);
        ServiceParties.Resultat trois = clic(s, A, m, SANS_CONFIRMATION, suivi);

        assertTrue(un.accepte() && deux.accepte() && trois.accepte(), "chaque clic lâche une bille, même quand d'autres roulent");
        assertEquals(List.of(1_100_000L, 40_000L, 40_000L), List.of(un.gain(), deux.gain(), trois.gain()));
        assertEquals(3, new HashSet<>(List.of(un.partieId(), deux.partieId(), trois.partieId())).size(), "une partie par bille");
        assertEquals(3, verrous.enCours(m), "trois billes tiennent la machine");
        assertTrue(m.occupee());
        assertEquals(List.of(70, 70, 70), horloge.delais, "chaque bille a sa propre fin");
        // chaque bille a pris sa mise, rien n'est versé avant que sa bille tombe
        assertEquals(2_000_000L - 3 * MISE, comptes.solde(A));
        assertEquals(0, caisse().reserve(), "chaque bille réserve son plus gros gain le temps de son règlement, rien ne reste réservé");
        assertEquals(100_000_000L + 3 * MISE - 3 * 2_000 - 1_180_000L, caisse().solde(), "mises moins taxes moins gains, bille par bille");
        // une ligne de base par bille, dans son propre groupe
        assertEquals(3, lots.size());
        assertEquals(4, lots.get(0).size(), "gain dû, partie, caisse, record de la machine");
        assertEquals(3, lots.get(1).size());
        assertEquals(3, lots.get(2).size());
        for (List<Operation> groupe : lots) {
            Operation.PartieJouee partie = groupe.stream().filter(Operation.PartieJouee.class::isInstance)
                    .map(Operation.PartieJouee.class::cast).findFirst().orElseThrow();
            assertEquals(MISE, partie.mise());
            assertEquals(2_000, partie.taxe(), "2 % de chaque mise, bille par bille");
        }
        Set<Long> gainsDus = new HashSet<>();
        lots.forEach(g -> g.stream().filter(Operation.GainDuCree.class::isInstance)
                .forEach(o -> gainsDus.add(((Operation.GainDuCree) o).id())));
        assertEquals(3, gainsDus.size(), "un gain dû par bille");

        // les billes tombent : chaque versement arrive, la machine se libère avec la dernière
        horloge.toutFinir();
        assertEquals(2_000_000L - 3 * MISE + 1_180_000L, comptes.solde(A));
        assertEquals(List.of(true, true, true), suivi.versements);
        assertEquals(3, suivi.fins.size());
        assertEquals(0, verrous.enCours(m));
        assertFalse(m.occupee());
    }

    @Test void laMachineResteAuJoueurJusquALaDerniereBille() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 2_000_000L);
        comptes.soldes.put(B, 2_000_000L);
        ServiceParties s = service(suite(CENTRE, CENTRE, CENTRE));
        Machine m = ServicePartiesCascadeTest.cascade(1, MISE);
        Machine autre = ServicePartiesCascadeTest.cascade(2, MISE);
        ServicePartiesTest.Suivi suivi = new ServicePartiesTest.Suivi();
        assertTrue(clic(s, A, m, SANS_CONFIRMATION, suivi).accepte());
        assertTrue(clic(s, A, m, SANS_CONFIRMATION, suivi).accepte());

        ServiceParties.Resultat autreJoueur = clic(s, B, m, SANS_CONFIRMATION, suivi);
        assertEquals(Refus.OCCUPEE, autreJoueur.refus(), "un autre joueur lit « machine occupée » tant qu'une bille roule");
        assertFalse(autreJoueur.refus().muet());
        assertEquals(Refus.TOUR_EN_COURS, clic(s, A, autre, SANS_CONFIRMATION, suivi).refus(), "et le joueur n'a qu'une machine à la fois");
        assertEquals(2_000_000L, comptes.solde(B), "rien n'est pris à qui est refusé");

        // la première bille tombe, la seconde roule encore : la machine est toujours à A
        horloge.taches.removeFirst().run();
        assertTrue(m.occupee());
        assertEquals(1, verrous.enCours(m));
        assertEquals(Refus.OCCUPEE, clic(s, B, m, SANS_CONFIRMATION, suivi).refus());
        // la dernière tombe : la machine est libre
        horloge.toutFinir();
        assertFalse(m.occupee());
        assertTrue(clic(s, B, m, SANS_CONFIRMATION, suivi).accepte(), "libre pour un autre joueur");
    }

    // ---- la caisse et le solde ----

    @Test void laCaisseDoitCouvrirLePlusGrosGainDeChaqueBilleEtLeRefusNeToucheAucuneBilleEnRoute() throws Exception {
        // 11 × la mise : la caisse couvre juste une bille
        caisses.de(ILE).deposer(11 * MISE);
        comptes.soldes.put(A, 2_000_000L);
        ServiceParties s = service(suite(BORD, CENTRE, CENTRE));
        Machine m = ServicePartiesCascadeTest.cascade(1, MISE);
        ServicePartiesTest.Suivi suivi = new ServicePartiesTest.Suivi();
        ServiceParties.Resultat un = clic(s, A, m, SANS_CONFIRMATION, suivi);
        assertTrue(un.accepte());
        assertEquals(1_100_000L, un.gain(), "la première bille vide la caisse de son gain : 98 000 restent");
        assertEquals(98_000L, caisse().solde());

        // la seconde bille doit pouvoir être payée de son plus gros gain (×11) : la caisse ne le couvre plus
        ServiceParties.Resultat deux = clic(s, A, m, SANS_CONFIRMATION, suivi);
        assertEquals(Refus.CAISSE, deux.refus());
        assertFalse(deux.refus().muet(), "le refus de la caisse se dit");
        assertEquals(2_000_000L - MISE, comptes.solde(A), "aucune mise prise pour la bille refusée");
        assertEquals(1, verrous.enCours(m), "la première bille tient toujours la machine");
        assertEquals(1, lots.size());
        assertEquals(98_000L, caisse().solde());
        assertEquals(0, caisse().reserve());

        // le propriétaire remplit la caisse : la bille suivante part, la première n'a rien perdu
        caisse().deposer(1_100_000L);
        assertTrue(clic(s, A, m, SANS_CONFIRMATION, suivi).accepte());
        assertEquals(2, verrous.enCours(m));
        horloge.toutFinir();
        assertEquals(List.of(true, true), suivi.versements);
        assertEquals(2_000_000L - 2 * MISE + 1_100_000L + 40_000L, comptes.solde(A));
    }

    @Test void unSoldeTropBasRefuseLaBilleSuivanteSansToucherCellesQuiRoulent() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 150_000L);
        ServiceParties s = service(suite(CENTRE, CENTRE));
        Machine m = ServicePartiesCascadeTest.cascade(1, MISE);
        ServicePartiesTest.Suivi suivi = new ServicePartiesTest.Suivi();
        assertTrue(clic(s, A, m, SANS_CONFIRMATION, suivi).accepte());
        ServiceParties.Resultat refus = clic(s, A, m, SANS_CONFIRMATION, suivi);
        assertEquals(Refus.SOLDE, refus.refus());
        assertFalse(refus.refus().muet());
        assertEquals(50_000L, comptes.solde(A));
        assertEquals(1, verrous.enCours(m));
        assertEquals(1, lots.size());
        horloge.toutFinir();
        assertEquals(50_000L + 40_000L, comptes.solde(A), "la bille qui roulait est payée");
    }

    @Test void uneBilleInterrompueRendSonVerrouEtSaMiseSansLacherLesAutres() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 2_000_000L);
        // le tirage de la deuxième bille s'épuise en route : l'interruption remonte, après avoir tout rendu
        ServiceParties s = service(CENTRE);
        Machine m = ServicePartiesCascadeTest.cascade(1, MISE);
        ServicePartiesTest.Suivi suivi = new ServicePartiesTest.Suivi();
        assertTrue(clic(s, A, m, SANS_CONFIRMATION, suivi).accepte());
        assertThrows(IllegalStateException.class, () -> clic(s, A, m, SANS_CONFIRMATION, suivi));
        assertEquals(1, verrous.enCours(m), "seul le verrou de la bille interrompue est rendu");
        assertTrue(m.occupee());
        assertEquals(0, caisse().reserve());
        horloge.toutFinir();
        assertFalse(m.occupee());
        assertEquals(0, verrous.enCours(m));
    }

    // ---- le clic maintenu ----

    /**
     * Le premier clic demande de recliquer ; un clic maintenu ne confirme jamais ; une fois la mise confirmée, un clic maintenu lâche
     * une bille tous les 4 ticks, pas plus vite.
     */
    @Test void unClicMaintenuLacheUneBilleParIntervalleSansJamaisConfirmerLaMise() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 2_000_000L);
        ServiceParties s = service(suite(CENTRE, CENTRE, CENTRE, CENTRE));
        Machine m = ServicePartiesCascadeTest.cascade(1, MISE);
        ServicePartiesTest.Suivi suivi = new ServicePartiesTest.Suivi();
        assertEquals(Refus.A_CONFIRMER, clic(s, A, m, AVEC_CONFIRMATION, suivi).refus());
        ServiceParties.Resultat tenu = maintenu(s, A, m, AVEC_CONFIRMATION, suivi);
        assertEquals(Refus.MAINTENU, tenu.refus(), "un clic maintenu ne confirme pas la mise");
        assertTrue(tenu.refus().muet());
        assertEquals(2_000_000L, comptes.solde(A));
        assertFalse(m.occupee());
        // relâché puis recliqué : la mise est confirmée, la première bille part
        horloge.ms += 300;
        assertTrue(s.jouer(A, m, normale(), AVEC_CONFIRMATION, 70, suivi).accepte());
        // maintenu : 200 ms plus tard, 4 ticks, une bille part ; 100 ms plus tard (2 ticks) rien ; 100 ms encore, elle repart
        assertTrue(maintenu(s, A, m, AVEC_CONFIRMATION, suivi).accepte());
        assertTrue(maintenu(s, A, m, AVEC_CONFIRMATION, suivi).accepte());
        horloge.ms += 100;
        ServiceParties.Resultat tropTot = s.jouer(A, m, normale(), AVEC_CONFIRMATION, 70, suivi);
        assertEquals(Refus.CADENCE, tropTot.refus(), "deux ticks seulement depuis la dernière bille");
        assertTrue(tropTot.refus().muet(), "rien n'est montré, le jeu répète le clic");
        assertEquals(3, verrous.enCours(m));
        assertEquals(2_000_000L - 3 * MISE, comptes.solde(A), "aucune mise pour le clic ignoré");
        horloge.ms += 100;
        assertTrue(s.jouer(A, m, normale(), AVEC_CONFIRMATION, 70, suivi).accepte(), "la bille suivante part à l'intervalle");
        assertEquals(4, verrous.enCours(m));
    }

    /** La cadence se compte en ticks entiers : le fil du serveur lit les clics à un tick près, un clic répété tous les 4 ticks passe. */
    @Test void laCadenceSupporteLaGigueDUnTick() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 20_000_000L);
        ServiceParties s = service(suite(CENTRE, CENTRE, CENTRE, CENTRE, CENTRE, CENTRE));
        Machine m = ServicePartiesCascadeTest.cascade(1, MISE);
        ServicePartiesTest.Suivi suivi = new ServicePartiesTest.Suivi();
        assertTrue(clic(s, A, m, SANS_CONFIRMATION, suivi).accepte());
        for (long ecart : new long[]{196, 204, 175, 224, 200}) {
            horloge.ms += ecart;
            assertTrue(s.jouer(A, m, normale(), SANS_CONFIRMATION, 70, suivi).accepte(), ecart + " ms = 4 ticks");
        }
        horloge.ms += 174;
        assertEquals(Refus.CADENCE, s.jouer(A, m, normale(), SANS_CONFIRMATION, 70, suivi).refus(), "174 ms = 3 ticks");
    }

    /** Un clic qui compte (relâché puis recliqué) lâche toujours sa bille, même si l'intervalle réglé est long. */
    @Test void unClicFraisLacheSaBilleQuelQueSoitLIntervalle() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 2_000_000L);
        ServiceParties.Regles lent = regles(false, new ServiceParties.Rafale(20, 10));
        ServiceParties s = service(suite(CENTRE, CENTRE, CENTRE));
        Machine m = ServicePartiesCascadeTest.cascade(1, MISE);
        ServicePartiesTest.Suivi suivi = new ServicePartiesTest.Suivi();
        assertTrue(clic(s, A, m, lent, suivi).accepte());
        horloge.ms += 300;
        assertTrue(s.jouer(A, m, normale(), lent, 70, suivi).accepte(), "chaque clic lâche une bille tout de suite");
        assertEquals(Refus.CADENCE, maintenu(s, A, m, lent, suivi).refus(), "un clic maintenu attend 20 ticks, lui");
    }

    @Test void unClicMaintenuNeDemarreJamaisUneRafaleNiNeFaitDireMachineOccupee() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 2_000_000L);
        comptes.soldes.put(B, 2_000_000L);
        ServiceParties s = service(suite(CENTRE, CENTRE));
        Machine m = ServicePartiesCascadeTest.cascade(1, MISE);
        ServicePartiesTest.Suivi suivi = new ServicePartiesTest.Suivi();
        // la mise de B est confirmée par un vrai clic : seul un clic maintenu lui manque
        assertTrue(clic(s, B, m, SANS_CONFIRMATION, suivi).accepte());
        horloge.toutFinir();
        assertFalse(m.occupee());
        // aucune bille de B ne roule : son clic maintenu ne joue pas
        ServiceParties.Resultat tenu = maintenu(s, B, m, SANS_CONFIRMATION, suivi);
        assertEquals(Refus.MAINTENU, tenu.refus());
        // A tient la machine : B lit « machine occupée » sur un vrai clic, et son clic maintenu ensuite ne le répète pas
        assertTrue(clic(s, A, m, SANS_CONFIRMATION, suivi).accepte());
        assertEquals(Refus.OCCUPEE, clic(s, B, m, SANS_CONFIRMATION, suivi).refus());
        for (int i = 0; i < 3; i++) {
            ServiceParties.Resultat toujoursTenu = maintenu(s, B, m, SANS_CONFIRMATION, suivi);
            assertEquals(Refus.MAINTENU, toujoursTenu.refus(), "répétition " + i);
            assertTrue(toujoursTenu.refus().muet());
        }
    }

    /** La Cascade seule tient le clic maintenu : les règles d'une machine à sous n'ont pas de rafale, elles l'ignorent toujours. */
    @Test void lesMachinesASousGardentLeurClicMaintenuRefuse() throws Exception {
        Settings s = TrajetCascadeTest.reglages();
        assertNull(ServiceParties.Regles.de(s).rafale(), "les règles des machines à sous");
        assertEquals(new ServiceParties.Rafale(4, 10), ServiceParties.Regles.deCascade(s).rafale(), "celles de la Cascade, livrées");
        YamlConfiguration eteinte = TrajetCascadeTest.livre("config.yml");
        eteinte.set("cascade.rafale.actif", false);
        assertNull(ServiceParties.Regles.deCascade(Settings.lire(eteinte)).rafale(), "rafale éteinte : la Cascade redevient une partie à la fois");

        // sur le service : sans rafale, un clic maintenu est refusé et un second clic quand la première bille roule aussi
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 2_000_000L);
        ServiceParties service = service(suite(CENTRE, CENTRE));
        Machine m = ServicePartiesCascadeTest.cascade(1, MISE);
        ServicePartiesTest.Suivi suivi = new ServicePartiesTest.Suivi();
        ServiceParties.Regles classique = ServiceParties.Regles.de(s);
        assertEquals(Refus.A_CONFIRMER, clic(service, A, m, classique, suivi).refus());
        assertEquals(Refus.MAINTENU, maintenu(service, A, m, classique, suivi).refus());
        horloge.ms += 300;
        assertTrue(service.jouer(A, m, normale(), classique, 70, suivi).accepte());
        assertEquals(Refus.MAINTENU, maintenu(service, A, m, classique, suivi).refus(), "un clic maintenu ne joue pas");
        assertEquals(Refus.TOUR_EN_COURS, clic(service, A, m, classique, suivi).refus(), "une bille à la fois");
        assertEquals(1, verrous.enCours(m));
    }

    @Test void auDelaDuNombreDeBillesMaxUnClicEstIgnoreSansRienDire() throws Exception {
        caisses.de(ILE).deposer(100_000_000);
        comptes.soldes.put(A, 2_000_000L);
        ServiceParties.Regles deux = regles(false, new ServiceParties.Rafale(4, 2));
        ServiceParties s = service(suite(CENTRE, CENTRE, CENTRE));
        Machine m = ServicePartiesCascadeTest.cascade(1, MISE);
        ServicePartiesTest.Suivi suivi = new ServicePartiesTest.Suivi();
        assertTrue(clic(s, A, m, deux, suivi).accepte());
        assertTrue(clic(s, A, m, deux, suivi).accepte());
        ServiceParties.Resultat plein = clic(s, A, m, deux, suivi);
        assertEquals(Refus.BILLES_MAX, plein.refus());
        assertTrue(plein.refus().muet());
        assertEquals(2_000_000L - 2 * MISE, comptes.solde(A));
        assertEquals(2, lots.size());
        // une bille tombe : une place se libère
        horloge.taches.removeFirst().run();
        assertTrue(clic(s, A, m, deux, suivi).accepte());
        assertEquals(2, verrous.enCours(m));
    }
}
