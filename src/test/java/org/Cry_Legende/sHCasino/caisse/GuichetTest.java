package org.Cry_Legende.sHCasino.caisse;

import org.Cry_Legende.sHCasino.argent.ComptesFactices;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuichetTest {
    static final UUID ILE = new UUID(1, 1), CHEF = new UUID(3, 1);
    final List<List<Operation>> lots = new ArrayList<>();
    final List<String> journal = new ArrayList<>();
    final ComptesFactices comptes = new ComptesFactices();
    final Caisses caisses = new Caisses();
    boolean ecritureSaine = true;
    /** Les îles qui ont encore une machine posée ; un dépôt dans une autre île sans caisse est refusé. */
    final Set<UUID> ilesAvecMachines = new HashSet<>(List.of(ILE));
    GainsDus gains;
    Guichet guichet;

    @BeforeEach void preparer() {
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lots::add);
        gains = new GainsDus(ecrivain, comptes, () -> 7L, m -> { });
        guichet = new Guichet(caisses, comptes, gains, ecrivain, () -> 7L, () -> ecritureSaine, ilesAvecMachines::contains);
    }

    @Test void depotDuJoueurVersLaCaisseEnUnSeulGroupe() {
        comptes.soldes.put(CHEF, 10_000_000L);
        Guichet.Issue i = guichet.deposer(CHEF, ILE, 4_000_000);
        assertTrue(i.ok());
        assertEquals(4_000_000, i.montant());
        assertEquals(4_000_000, i.soldeCaisse());
        assertEquals(6_000_000L, comptes.solde(CHEF));
        assertEquals(1, lots.size());
        Operation.MouvementCaisse mvt = (Operation.MouvementCaisse) lots.get(0).get(0);
        assertEquals(new Operation.MouvementCaisse(mvt.id(), ILE, CHEF, 4_000_000, 4_000_000, "depot", 7L), mvt);
        assertEquals(new Operation.SoldeCaisse(ILE, 4_000_000, 7L), lots.get(0).get(1));
    }

    /** Chaque mouvement de caisse écrit le chef de l'île du moment, pas le joueur qui a déposé, retiré ou réglé : un membre qui dépose ne devient pas celui à qui la caisse reviendra. */
    @Test void chaqueMouvementEcritLeChefDeLIleEtNonLeJoueur() {
        UUID membre = new UUID(3, 2);
        Guichet duChef = new Guichet(caisses, comptes, gains, Ecrivain.synchronePourTests(lots::add), () -> 7L, () -> ecritureSaine,
                ilesAvecMachines::contains, l -> { }, ile -> ile.equals(ILE) ? CHEF : null);
        comptes.soldes.put(membre, 10_000_000L);
        assertTrue(duChef.deposer(membre, ILE, 4_000_000).ok());
        assertTrue(duChef.retirer(membre, ILE, 1_000_000, verse -> { }).ok());
        assertTrue(duChef.ajuster(membre, ILE, 250_000, true).ok());
        List<Operation.MouvementCaisse> mouvements = lots.stream().flatMap(List::stream).filter(Operation.MouvementCaisse.class::isInstance)
                .map(Operation.MouvementCaisse.class::cast).toList();
        assertEquals(3, mouvements.size(), lots.toString());
        for (Operation.MouvementCaisse m : mouvements) {
            assertEquals(membre, m.joueur());
            assertEquals(CHEF, m.chef(), m.raison());
        }
    }

    /** Un chef qu'on ne sait pas lire n'empêche pas le mouvement : il s'écrit sans chef. */
    @Test void unChefIntrouvableNeBloquePasLeMouvement() {
        Guichet panne = new Guichet(caisses, comptes, gains, Ecrivain.synchronePourTests(lots::add), () -> 7L, () -> ecritureSaine,
                ilesAvecMachines::contains, l -> { }, ile -> {
                    throw new IllegalStateException("SuperiorSkyblock2 ne répond pas");
                });
        comptes.soldes.put(CHEF, 10_000_000L);
        assertTrue(panne.deposer(CHEF, ILE, 4_000_000).ok());
        assertNull(((Operation.MouvementCaisse) lots.get(0).get(0)).chef());
    }

    @Test void depotSansLArgentNeCreeRien() {
        comptes.soldes.put(CHEF, 1_000L);
        assertEquals(Guichet.Echec.SOLDE_JOUEUR, guichet.deposer(CHEF, ILE, 4_000_000).echec());
        comptes.planteRetrait = true;
        assertEquals(Guichet.Echec.SOLDE_JOUEUR, guichet.deposer(CHEF, ILE, 500).echec());
        assertTrue(caisses.existante(ILE).isEmpty());
        assertTrue(lots.isEmpty());
    }

    @Test void retraitPlafonneParLesPartiesEnCours() {
        Caisse c = caisses.de(ILE);
        c.deposer(100_000);
        c.reserver(80_000);
        List<Boolean> verses = new ArrayList<>();
        Guichet.Issue i = guichet.retirer(CHEF, ILE, 50_000, verses::add);
        assertTrue(i.ok());
        assertEquals(20_000, i.montant());
        assertEquals(80_000, c.solde());
        assertEquals(20_000L, comptes.solde(CHEF));
        assertEquals(List.of(true), verses);
        List<Operation> groupe = lots.get(0);
        assertEquals("retrait", ((Operation.GainDuCree) groupe.get(0)).raison());
        Operation.MouvementCaisse mvt = (Operation.MouvementCaisse) groupe.get(1);
        assertEquals(-20_000, mvt.montant());
        assertEquals(80_000, mvt.soldeApres());
        assertEquals(new Operation.SoldeCaisse(ILE, 80_000, 7L), groupe.get(2));
        assertInstanceOf(Operation.GainDuSolde.class, lots.get(1).get(0));
        assertEquals(80_000, i.reserve(), "le résultat dit ce que les parties en cours retiennent");
        assertEquals(Guichet.Plafond.RESERVE, i.plafond(50_000));
    }

    /** Rien n'est en cours : si la caisse donne moins que demandé, c'est qu'elle n'avait pas plus, pas qu'une partie le tient. */
    @Test void retraitPlafonneParLeSoldeSansPartieEnCours() {
        caisses.de(ILE).deposer(10_000);
        Guichet.Issue i = guichet.retirer(CHEF, ILE, 50_000, ok -> { });
        assertTrue(i.ok());
        assertEquals(10_000, i.montant());
        assertEquals(0, i.reserve());
        assertEquals(Guichet.Plafond.SOLDE, i.plafond(50_000));
    }

    /** Un retrait qui donne tout ce qui est demandé n'est pas plafonné, avec ou sans réserve. */
    @Test void unRetraitCompletNEstPasPlafonne() {
        Caisse c = caisses.de(ILE);
        c.deposer(100_000);
        c.reserver(30_000);
        Guichet.Issue i = guichet.retirer(CHEF, ILE, 40_000, ok -> { });
        assertEquals(40_000, i.montant());
        assertEquals(30_000, i.reserve());
        assertEquals(Guichet.Plafond.AUCUN, i.plafond(40_000));
        assertEquals(Guichet.Plafond.AUCUN, new Guichet.Issue(Guichet.Echec.CAISSE_VIDE, 0, 0).plafond(10),
                "un refus n'est pas un plafond : il a son propre message");
    }

    @Test void retraitDUnJoueurPartiEstPayeUneFoisALaConnexion() {
        caisses.de(ILE).deposer(100_000);
        comptes.horsLigne.add(CHEF);
        List<Boolean> verses = new ArrayList<>();
        guichet.retirer(CHEF, ILE, 30_000, verses::add);
        assertEquals(List.of(false), verses);
        assertEquals(0L, comptes.solde(CHEF));
        assertEquals(70_000, caisses.existante(ILE).orElseThrow().solde());
        comptes.horsLigne.remove(CHEF);
        gains.connexion(CHEF);
        gains.connexion(CHEF);
        assertEquals(30_000L, comptes.solde(CHEF));
    }

    @Test void rienDeDisponible() {
        assertEquals(Guichet.Echec.CAISSE_VIDE, guichet.retirer(CHEF, ILE, 10, ok -> { }).echec());
        assertTrue(caisses.existante(ILE).isEmpty(), "pas de caisse créée pour un retrait");
        Caisse c = caisses.de(ILE);
        c.deposer(100);
        c.reserver(100);
        assertEquals(Guichet.Echec.CAISSE_VIDE, guichet.retirer(CHEF, ILE, 10, ok -> { }).echec());
        assertTrue(lots.isEmpty());
    }

    @Test void montantNul() {
        assertEquals(Guichet.Echec.MONTANT_NUL, guichet.deposer(CHEF, ILE, 0).echec());
        assertEquals(Guichet.Echec.MONTANT_NUL, guichet.retirer(CHEF, ILE, -5, ok -> { }).echec());
    }

    @Test void ecritureEnPanneNeBougeRien() {
        comptes.soldes.put(CHEF, 10_000_000L);
        caisses.de(ILE).deposer(100);
        ecritureSaine = false;
        assertEquals(Guichet.Echec.ECRITURE, guichet.deposer(CHEF, ILE, 1_000).echec());
        assertEquals(Guichet.Echec.ECRITURE, guichet.retirer(CHEF, ILE, 50, ok -> { }).echec());
        assertEquals(10_000_000L, comptes.solde(CHEF));
        assertEquals(100, caisses.existante(ILE).orElseThrow().solde());
        assertTrue(lots.isEmpty());
    }

    // --- au-delà du brief --------------------------------------------------------------------------------------------

    /** Un guichet dont l'écriture en base lève pour les groupes que {@code leve} désigne. */
    private final class Casse {
        final List<String> journalGains = new ArrayList<>();
        boolean leveTout;
        boolean leveLesSoldes;
        final Guichet guichet;
        final GainsDus gains;

        Casse(boolean horlogeDesGainsEnPanne) {
            Ecrivain ecrivain = Ecrivain.synchronePourTests(lot -> {
                boolean solde = lot.get(0) instanceof Operation.GainDuSolde;
                if (leveTout || (leveLesSoldes && solde)) {
                    throw new IllegalStateException("base absente");
                }
                lots.add(lot);
            });
            this.gains = new GainsDus(ecrivain, comptes, horlogeDesGainsEnPanne ? () -> {
                throw new IllegalStateException("horloge en panne");
            } : () -> 7L, journalGains::add);
            this.guichet = new Guichet(caisses, comptes, gains, ecrivain, () -> 7L, () -> true, ile -> true, journal::add);
        }
    }

    @Test void depotDontLEcritureLeveEstFaitQuandMemeEtJournalise() {
        comptes.soldes.put(CHEF, 1_000_000L);
        Casse casse = new Casse(false);
        casse.leveTout = true;
        Guichet.Issue i = casse.guichet.deposer(CHEF, ILE, 400_000);
        assertTrue(i.ok(), "l'argent est dans la caisse, seule sa ligne manque");
        assertEquals(600_000L, comptes.solde(CHEF));
        assertEquals(400_000, caisses.existante(ILE).orElseThrow().solde());
        assertTrue(journal.stream().anyMatch(l -> l.contains("son écriture a levé") && l.contains(CHEF.toString())
                && l.contains("à rendre au joueur à la main")), journal.toString());
    }

    /** Une écriture arrêtée : le dépôt n'est qu'en mémoire, et la ligne dit qu'il faut le rendre à la main. */
    @Test void unDepotPasEcritDitQuIlFautLeRendreALaMain() {
        comptes.soldes.put(CHEF, 1_000_000L);
        Ecrivain arrete = new Ecrivain(lot -> { }, Runnable::run, message -> { });
        arrete.vider(Duration.ZERO);
        GainsDus dus = new GainsDus(arrete, comptes, () -> 7L, m -> { });
        Guichet g = new Guichet(caisses, comptes, dus, arrete, () -> 7L, () -> true, ile -> true, journal::add);
        assertTrue(g.deposer(CHEF, ILE, 400_000).ok());
        assertEquals(400_000, caisses.existante(ILE).orElseThrow().solde());
        assertTrue(journal.stream().anyMatch(l -> l.contains("pas écrit") && l.contains("perdu à l'arrêt du serveur")
                && l.contains("à rendre au joueur à la main")), journal.toString());
    }

    /** Une île sans caisse ni machine (supprimée, inconnue) ne retrouve pas de caisse, et le joueur garde son argent. */
    @Test void unDepotDansUneIleFermeeNeRecreePasDeCaisse() {
        UUID fermee = new UUID(1, 9);
        comptes.soldes.put(CHEF, 1_000_000L);
        Guichet.Issue i = guichet.deposer(CHEF, fermee, 400_000);
        assertEquals(Guichet.Echec.ILE_FERMEE, i.echec());
        assertEquals(0, i.montant());
        assertEquals(1_000_000L, comptes.solde(CHEF), "rien n'est pris");
        assertTrue(caisses.existante(fermee).isEmpty(), "aucune caisse recréée");
        assertTrue(lots.isEmpty());
        // une île qui a une machine peut recevoir sa première caisse ; une île qui a déjà une caisse garde le droit d'y déposer
        assertTrue(guichet.deposer(CHEF, ILE, 100_000).ok());
        ilesAvecMachines.clear();
        assertTrue(guichet.deposer(CHEF, ILE, 100_000).ok(), "sa caisse existe encore");
        assertEquals(200_000, caisses.existante(ILE).orElseThrow().solde());
    }

    /** Une erreur au dépôt ou au retrait repart telle quelle, après avoir rendu ce qui n'est dû à personne. */
    @Test void uneErreurAuRetraitRendALaCaisseJournaliseEtRepart() {
        caisses.de(ILE).deposer(100_000);
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lots::add);
        NoClassDefFoundError erreur = new NoClassDefFoundError("org/Cry_Legende/sHCasino/Absente");
        GainsDus casse = new GainsDus(ecrivain, comptes, () -> {
            throw erreur;
        }, m -> { });
        Guichet g = new Guichet(caisses, comptes, casse, ecrivain, () -> 7L, () -> true, ile -> true, journal::add);
        List<Boolean> verses = new ArrayList<>();
        assertSame(erreur, assertThrows(NoClassDefFoundError.class, () -> g.retirer(CHEF, ILE, 30_000, verses::add)));
        assertEquals(100_000, caisses.existante(ILE).orElseThrow().solde(), "personne n'est payé : la caisse reprend son argent");
        assertEquals(0, casse.enAttente());
        assertTrue(verses.isEmpty());
        assertTrue(journal.stream().anyMatch(l -> l.contains("revenu dans la caisse") && l.contains("NoClassDefFoundError")),
                journal.toString());
    }

    /** Le gain dû est inscrit puis une erreur frappe l'écriture : il reste dû, le rappel dit « gardé », l'erreur repart. */
    @Test void uneErreurDeLEcritureDuRetraitGardeLeGainDuEtRepart() {
        caisses.de(ILE).deposer(100_000);
        NoClassDefFoundError erreur = new NoClassDefFoundError("com/mysql/cj/jdbc/Driver");
        Ecrivain casse = Ecrivain.synchronePourTests(lot -> {
            throw erreur;
        });
        GainsDus dus = new GainsDus(casse, comptes, () -> 7L, m -> { });
        Guichet g = new Guichet(caisses, comptes, dus, casse, () -> 7L, () -> true, ile -> true, journal::add);
        List<Boolean> verses = new ArrayList<>();
        assertSame(erreur, assertThrows(NoClassDefFoundError.class, () -> g.retirer(CHEF, ILE, 30_000, verses::add)));
        assertEquals(70_000, caisses.existante(ILE).orElseThrow().solde());
        assertEquals(30_000, dus.totalDu(CHEF), "dû au joueur, en mémoire");
        assertEquals(List.of(false), verses);
        assertTrue(journal.stream().anyMatch(l -> l.contains("inscrit en mémoire mais pas en base") && l.contains("à rendre au joueur à la main")),
                journal.toString());
    }

    /** La réponse au joueur lève : le retrait n'est pas défait, le journal le dit, l'appelant reçoit son résultat. */
    @Test void unRappelQuiLeveNeDefaitPasLeRetrait() {
        caisses.de(ILE).deposer(100_000);
        Guichet.Issue i = new Casse(false).guichet.retirer(CHEF, ILE, 30_000, verse -> {
            throw new IllegalStateException("message cassé");
        });
        assertTrue(i.ok());
        assertEquals(30_000L, comptes.solde(CHEF));
        assertEquals(70_000, caisses.existante(ILE).orElseThrow().solde());
        assertTrue(journal.stream().anyMatch(l -> l.contains("réponse au joueur a levé") && l.contains("message cassé")), journal.toString());
    }

    @Test void uneEconomieQuiLeveAuDepotEstJournalisee() {
        comptes.soldes.put(CHEF, 1_000_000L);
        comptes.planteRetrait = true;
        Casse casse = new Casse(false);
        assertEquals(Guichet.Echec.SOLDE_JOUEUR, casse.guichet.deposer(CHEF, ILE, 400_000).echec());
        assertEquals(1, journal.size(), journal.toString());
        assertTrue(journal.get(0).contains("économie en panne"), journal.toString());
        assertEquals(1_000_000L, comptes.solde(CHEF));
        assertTrue(caisses.existante(ILE).isEmpty());
    }

    @Test void deuxDepotsEtUnRetraitDeToutLeDisponible() {
        comptes.soldes.put(CHEF, 10_000_000L);
        assertEquals(1_000_000, guichet.deposer(CHEF, ILE, 1_000_000).soldeCaisse());
        assertEquals(3_500_000, guichet.deposer(CHEF, ILE, 2_500_000).soldeCaisse());
        List<Boolean> verses = new ArrayList<>();
        Guichet.Issue i = guichet.retirer(CHEF, ILE, Long.MAX_VALUE, verses::add);
        assertTrue(i.ok());
        assertEquals(3_500_000, i.montant(), "tout ce qui est disponible");
        assertEquals(0, i.soldeCaisse());
        assertEquals(10_000_000L, comptes.solde(CHEF));
        assertEquals(List.of(true), verses);
        assertEquals(0, caisses.existante(ILE).orElseThrow().solde());
        assertEquals(Guichet.Echec.CAISSE_VIDE, guichet.retirer(CHEF, ILE, 1, ok -> { }).echec());
    }

    @Test void unRefusNAppellePasLeRappel() {
        List<Boolean> verses = new ArrayList<>();
        guichet.retirer(CHEF, ILE, 100, verses::add);
        guichet.retirer(CHEF, ILE, 0, verses::add);
        ecritureSaine = false;
        guichet.retirer(CHEF, ILE, 100, verses::add);
        assertTrue(verses.isEmpty());
    }

    @Test void uneEconomieQuiRefuseLeVersementGardeLArgentDuJusquALaConnexion() {
        caisses.de(ILE).deposer(100_000);
        comptes.refuseDepot = true;
        List<Boolean> verses = new ArrayList<>();
        Guichet.Issue i = guichet.retirer(CHEF, ILE, 30_000, verses::add);
        assertTrue(i.ok());
        assertEquals(30_000, i.montant());
        assertEquals(List.of(false), verses);
        assertEquals(30_000, gains.totalDu(CHEF), "dû au joueur, pas perdu");
        assertEquals(70_000, caisses.existante(ILE).orElseThrow().solde());
        comptes.refuseDepot = false;
        gains.connexion(CHEF);
        assertEquals(30_000L, comptes.solde(CHEF));
        assertEquals(0, gains.totalDu(CHEF));
        assertEquals(1, verses.size(), "le rappel n'est appelé qu'une fois");
    }

    /** La ligne du gain part en base mais sa suppression lève : l'argent est dû, le retrait est fait, le rappel dit « pas versé ». */
    @Test void unRetraitDontLaSuppressionDuGainLeveResteDu() {
        caisses.de(ILE).deposer(100_000);
        Casse casse = new Casse(false);
        casse.leveLesSoldes = true;
        List<Boolean> verses = new ArrayList<>();
        Guichet.Issue i = casse.guichet.retirer(CHEF, ILE, 30_000, verses::add);
        assertTrue(i.ok());
        assertEquals(70_000, i.soldeCaisse());
        assertEquals(List.of(false), verses);
        assertEquals(30_000, casse.gains.totalDu(CHEF));
        assertEquals(0L, comptes.solde(CHEF));
        assertTrue(journal.stream().anyMatch(l -> l.contains("rien à rendre à la main") && l.contains("prochaine connexion")),
                journal.toString());
        casse.leveLesSoldes = false;
        casse.gains.connexion(CHEF);
        assertEquals(30_000L, comptes.solde(CHEF));
        assertEquals(0, casse.gains.totalDu(CHEF));
    }

    /** Le gain dû est inscrit en mémoire avant d'être écrit : si l'écriture lève, il reste dû et n'est pas rendu deux fois. */
    @Test void unRetraitDontLEcritureLeveResteDuSansEtrePerdu() {
        caisses.de(ILE).deposer(100_000);
        Casse casse = new Casse(false);
        casse.leveTout = true;
        List<Boolean> verses = new ArrayList<>();
        Guichet.Issue i = casse.guichet.retirer(CHEF, ILE, 30_000, verses::add);
        assertTrue(i.ok());
        assertEquals(30_000, i.montant());
        assertEquals(List.of(false), verses);
        assertEquals(70_000, caisses.existante(ILE).orElseThrow().solde());
        assertEquals(30_000, casse.gains.totalDu(CHEF));
        assertTrue(journal.stream().anyMatch(l -> l.contains("inscrit en mémoire mais pas en base") && l.contains("prochaine connexion")
                && l.contains("perdu à l'arrêt") && l.contains("à rendre au joueur à la main")), journal.toString());
        assertTrue(journal.stream().noneMatch(l -> l.contains("rien à rendre à la main")), journal.toString());
        casse.leveTout = false;
        casse.gains.connexion(CHEF);
        casse.gains.connexion(CHEF);
        assertEquals(30_000L, comptes.solde(CHEF), "payé une seule fois");
    }

    /** Aucun gain dû n'a pu naître : rien n'est dû à personne, la caisse reprend son argent. */
    @Test void unRetraitSansGainInscritRendLArgentALaCaisse() {
        caisses.de(ILE).deposer(100_000);
        Casse casse = new Casse(true);
        List<Boolean> verses = new ArrayList<>();
        Guichet.Issue i = casse.guichet.retirer(CHEF, ILE, 30_000, verses::add);
        assertEquals(Guichet.Echec.ECRITURE, i.echec());
        assertEquals(100_000, i.soldeCaisse());
        assertEquals(100_000, caisses.existante(ILE).orElseThrow().solde(), "la caisse a repris son argent");
        assertEquals(0, casse.gains.totalDu(CHEF));
        assertTrue(verses.isEmpty());
        assertTrue(lots.isEmpty());
        assertTrue(journal.stream().anyMatch(l -> l.contains("revenu dans la caisse")), journal.toString());
    }

    /**
     * L'argent ne se crée ni ne se perd : joueurs, caisse et gains dus font toujours la même somme, avec des économies qui
     * refusent ou lèvent, des écritures en base qui lèvent, une écriture jugée malsaine, des joueurs partis, et une réserve
     * de parties que les retraits ne touchent jamais.
     */
    @Test void lArgentNeSeCreeNiNeSePerdAuGuichetMemeAvecDesPannes() {
        Random hasard = new Random(20_261_201L);
        boolean[] ecritureEnPanne = {false};
        boolean[] saine = {true};
        int[] ecrituresRatees = {0};
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lot -> {
            if (ecritureEnPanne[0]) {
                ecrituresRatees[0]++;
                throw new IllegalStateException("base absente");
            }
            lots.add(lot);
        });
        GainsDus dus = new GainsDus(ecrivain, comptes, () -> 7L, m -> { });
        Guichet g = new Guichet(caisses, comptes, dus, ecrivain, () -> 7L, () -> saine[0], ile -> true, journal::add);
        UUID[] joueurs = {CHEF, new UUID(3, 2), new UUID(3, 3)};
        UUID[] iles = {ILE, new UUID(1, 2)};
        for (UUID j : joueurs) {
            comptes.soldes.put(j, 50_000_000L);
        }
        long total = 150_000_000L;
        int deposes = 0, retires = 0, retraitsPartiels = 0, refusEconomie = 0;
        for (int tour = 0; tour < 2_000; tour++) {
            comptes.refuseRetrait = hasard.nextInt(8) == 0;
            comptes.planteRetrait = hasard.nextInt(8) == 0;
            comptes.refuseDepot = hasard.nextInt(5) == 0;
            comptes.planteDepot = hasard.nextInt(5) == 0;
            ecritureEnPanne[0] = hasard.nextInt(6) == 0;
            saine[0] = hasard.nextInt(15) != 0;
            UUID joueur = joueurs[hasard.nextInt(joueurs.length)];
            UUID ile = iles[hasard.nextInt(iles.length)];
            if (hasard.nextInt(6) == 0) {
                comptes.horsLigne.add(joueur);
            } else if (hasard.nextInt(6) == 0) {
                comptes.horsLigne.remove(joueur);
            }
            // des parties qui réservent une partie de la caisse, puis la rendent
            Caisse caisse = caisses.existante(ile).orElse(null);
            if (caisse != null && hasard.nextInt(4) == 0) {
                caisse.liberer(caisse.reserve());
                caisse.reserver(hasard.nextLong(Math.max(1, caisse.solde() + 1)));
            }
            long reserveAvant = caisse == null ? 0 : caisse.reserve();
            long montant = 1 + hasard.nextLong(3_000_000);
            if (hasard.nextBoolean()) {
                Guichet.Issue i = g.deposer(joueur, ile, montant);
                if (i.ok()) {
                    deposes++;
                } else if (i.echec() == Guichet.Echec.SOLDE_JOUEUR) {
                    refusEconomie++;
                }
            } else {
                Guichet.Issue i = g.retirer(joueur, ile, montant, ok -> { });
                if (i.ok()) {
                    retires++;
                    retraitsPartiels += i.montant() < montant ? 1 : 0;
                    assertTrue(i.montant() <= montant, "jamais plus que demandé, au tour " + tour);
                }
            }
            Caisse apres = caisses.existante(ile).orElse(null);
            if (apres != null) {
                assertEquals(reserveAvant, apres.reserve(), "un mouvement ne touche pas la réserve, au tour " + tour);
                assertTrue(apres.solde() >= apres.reserve(), "la caisse couvre toujours sa réserve, au tour " + tour);
            }
            assertEquals(total, somme(dus, joueurs), "au tour " + tour);
        }
        comptes.refuseRetrait = false;
        comptes.planteRetrait = false;
        comptes.refuseDepot = false;
        comptes.planteDepot = false;
        ecritureEnPanne[0] = false;
        comptes.horsLigne.clear();
        for (UUID j : joueurs) {
            dus.connexion(j);
        }
        assertEquals(total, somme(dus, joueurs), "à la fin");
        assertEquals(0, dus.enAttente(), "tout ce qui était dû est payé");
        assertTrue(deposes > 100 && retires > 100 && retraitsPartiels > 5 && refusEconomie > 50,
                deposes + " dépôts, " + retires + " retraits, " + retraitsPartiels + " plafonnés, " + refusEconomie + " refus");
        assertTrue(ecrituresRatees[0] > 30, ecrituresRatees[0] + " écritures en panne");
        assertFalse(journal.isEmpty());
    }

    /** Ce que les joueurs ont, plus ce que les caisses gardent, plus ce qui est dû. */
    private long somme(GainsDus dus, UUID[] joueurs) {
        long somme = 0;
        for (UUID j : joueurs) {
            somme += comptes.solde(j) + dus.totalDu(j);
        }
        for (Caisse c : caisses.toutes()) {
            somme += c.solde();
        }
        return somme;
    }
    @Test void leStaffAjouteALaCaisseSansToucherAuJoueurEtLeJournalise() {
        Guichet.Issue i = guichet.ajuster(CHEF, ILE, 250_000, true);
        assertTrue(i.ok());
        assertEquals(250_000, caisses.de(ILE).solde());
        assertEquals(0L, comptes.solde(CHEF));
        Operation.MouvementCaisse mvt = (Operation.MouvementCaisse) lots.get(0).get(0);
        assertEquals(new Operation.MouvementCaisse(mvt.id(), ILE, CHEF, 250_000, 250_000, Guichet.RAISON_ADMIN_AJOUT, 7L), mvt);
        assertEquals(new Operation.SoldeCaisse(ILE, 250_000, 7L), lots.get(0).get(1));
    }

    @Test void leStaffNeRetireJamaisSousLaReserveEtRefuseEnEntier() {
        Caisse c = caisses.de(ILE);
        c.deposer(100_000);
        c.reserver(80_000);
        Guichet.Issue trop = guichet.ajuster(CHEF, ILE, 30_000, false);
        assertEquals(Guichet.Echec.CAISSE_VIDE, trop.echec());
        assertEquals(100_000, c.solde(), "refusé en entier : rien n'a bougé");
        assertTrue(lots.isEmpty());
        Guichet.Issue ok = guichet.ajuster(CHEF, ILE, 20_000, false);
        assertTrue(ok.ok());
        assertEquals(80_000, c.solde());
        assertEquals(80_000, c.reserve());
        assertEquals(-20_000, ((Operation.MouvementCaisse) lots.get(0).get(0)).montant());
        assertEquals(Guichet.RAISON_ADMIN_RETRAIT, ((Operation.MouvementCaisse) lots.get(0).get(0)).raison());
        assertEquals(0L, comptes.solde(CHEF), "l'argent retiré ne va à personne");
    }

    @Test void leStaffNeCreePasLaCaisseDUneIleSansMachineEtRefuseSansEcritureSaine() {
        UUID autre = new UUID(9, 9);
        assertEquals(Guichet.Echec.ILE_FERMEE, guichet.ajuster(CHEF, autre, 100, true).echec());
        assertTrue(caisses.existante(autre).isEmpty());
        assertEquals(Guichet.Echec.MONTANT_NUL, guichet.ajuster(CHEF, ILE, 0, true).echec());
        ecritureSaine = false;
        assertEquals(Guichet.Echec.ECRITURE, guichet.ajuster(CHEF, ILE, 100, true).echec());
        assertTrue(lots.isEmpty());
        assertTrue(caisses.existante(ILE).isEmpty());
    }

    // --- banque de l'île -------------------------------------------------------------------------------------------------

    /** Une banque d'île des tests : un solde, un plafond, des droits, et une panne au dépôt si on la demande. */
    static final class BanqueFactice implements Guichet.Banque {
        long solde;
        long plafond = Long.MAX_VALUE;
        boolean droitRetrait = true, droitDepot = true, refuseAuDepot;

        public Guichet.Echec retirer(long montant) {
            if (!droitRetrait) {
                return Guichet.Echec.BANQUE_DROIT;
            }
            if (solde < montant) {
                return Guichet.Echec.BANQUE_INSUFFISANTE;
            }
            solde -= montant;
            return null;
        }

        public Guichet.Echec peutRecevoir(long montant) {
            if (!droitDepot) {
                return Guichet.Echec.BANQUE_DROIT;
            }
            return solde + montant > plafond ? Guichet.Echec.BANQUE_PLEINE : null;
        }

        public Guichet.Echec deposer(long montant) {
            if (refuseAuDepot) {
                return Guichet.Echec.BANQUE_PLEINE;
            }
            solde += montant;
            return null;
        }
    }

    final BanqueFactice banque = new BanqueFactice();

    List<Operation.MouvementCaisse> mouvements() {
        return lots.stream().flatMap(List::stream).filter(Operation.MouvementCaisse.class::isInstance)
                .map(Operation.MouvementCaisse.class::cast).toList();
    }

    @Test void depuisLaBanqueRemplitLaCaisse() {
        banque.solde = 10_000_000;
        Guichet.Issue i = guichet.depuisLaBanque(CHEF, ILE, 4_000_000, banque);
        assertTrue(i.ok());
        assertEquals(6_000_000, banque.solde);
        assertEquals(4_000_000, caisses.existante(ILE).orElseThrow().solde());
        assertEquals(1, mouvements().size());
        assertEquals(4_000_000, mouvements().get(0).montant());
        assertEquals(Guichet.RAISON_DEPUIS_BANQUE, mouvements().get(0).raison());
    }

    @Test void depuisLaBanqueSansDroitOuSansArgentRienNeBouge() {
        banque.solde = 1_000_000;
        assertEquals(Guichet.Echec.BANQUE_INSUFFISANTE, guichet.depuisLaBanque(CHEF, ILE, 4_000_000, banque).echec());
        banque.droitRetrait = false;
        banque.solde = 10_000_000;
        assertEquals(Guichet.Echec.BANQUE_DROIT, guichet.depuisLaBanque(CHEF, ILE, 4_000_000, banque).echec());
        assertEquals(10_000_000, banque.solde);
        assertTrue(caisses.existante(ILE).isEmpty());
        assertTrue(lots.isEmpty());
    }

    @Test void versLaBanqueVideLaCaisseHorsDeLaReserve() {
        caisses.de(ILE).deposer(5_000_000);
        assertTrue(caisses.de(ILE).reserver(2_000_000));
        Guichet.Issue i = guichet.versLaBanque(CHEF, ILE, 9_000_000, banque);
        assertTrue(i.ok());
        assertEquals(3_000_000, i.montant(), "la réserve des parties en cours reste dans la caisse");
        assertEquals(Guichet.Plafond.RESERVE, i.plafond(9_000_000));
        assertEquals(3_000_000, banque.solde);
        assertEquals(2_000_000, caisses.de(ILE).solde());
        assertEquals(-3_000_000, mouvements().get(0).montant());
        assertEquals(Guichet.RAISON_VERS_BANQUE, mouvements().get(0).raison());
    }

    @Test void versUneBanquePleineOuSansDroitRienNeBouge() {
        caisses.de(ILE).deposer(5_000_000);
        banque.plafond = 1_000_000;
        assertEquals(Guichet.Echec.BANQUE_PLEINE, guichet.versLaBanque(CHEF, ILE, 4_000_000, banque).echec());
        banque.plafond = Long.MAX_VALUE;
        banque.droitDepot = false;
        assertEquals(Guichet.Echec.BANQUE_DROIT, guichet.versLaBanque(CHEF, ILE, 4_000_000, banque).echec());
        assertEquals(5_000_000, caisses.de(ILE).solde());
        assertEquals(0, banque.solde);
        assertTrue(lots.isEmpty());
    }

    @Test void uneBanqueQuiRefuseAuDernierMomentRendLArgentALaCaisse() {
        caisses.de(ILE).deposer(5_000_000);
        banque.refuseAuDepot = true;
        assertEquals(Guichet.Echec.BANQUE_PLEINE, guichet.versLaBanque(CHEF, ILE, 4_000_000, banque).echec());
        assertEquals(5_000_000, caisses.de(ILE).solde());
        assertEquals(0, banque.solde);
        assertEquals(List.of(-4_000_000L, 4_000_000L), mouvements().stream().map(Operation.MouvementCaisse::montant).toList(),
                "la sortie et son retour, chacun avec sa ligne");
    }

    @Test void uneBanqueQuiLeveNeFaitRienBouger() {
        banque.solde = 10_000_000;
        Guichet.Banque panne = new Guichet.Banque() {
            public Guichet.Echec retirer(long montant) { throw new IllegalStateException("SuperiorSkyblock2 en panne"); }
            public Guichet.Echec peutRecevoir(long montant) { throw new IllegalStateException("SuperiorSkyblock2 en panne"); }
            public Guichet.Echec deposer(long montant) { throw new IllegalStateException("SuperiorSkyblock2 en panne"); }
        };
        assertEquals(Guichet.Echec.BANQUE_INDISPONIBLE, guichet.depuisLaBanque(CHEF, ILE, 1_000_000, panne).echec());
        caisses.de(ILE).deposer(5_000_000);
        assertEquals(Guichet.Echec.BANQUE_INDISPONIBLE, guichet.versLaBanque(CHEF, ILE, 1_000_000, panne).echec());
        assertEquals(5_000_000, caisses.de(ILE).solde());
        assertTrue(lots.isEmpty());
    }
}
