package org.Cry_Legende.sHCasino.caisse;

import org.Cry_Legende.sHCasino.argent.ComptesFactices;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GuichetTest {
    static final UUID ILE = new UUID(1, 1), CHEF = new UUID(3, 1);
    final List<List<Operation>> lots = new ArrayList<>();
    final List<String> journal = new ArrayList<>();
    final ComptesFactices comptes = new ComptesFactices();
    final Caisses caisses = new Caisses();
    boolean ecritureSaine = true;
    GainsDus gains;
    Guichet guichet;

    @BeforeEach void preparer() {
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lots::add);
        gains = new GainsDus(ecrivain, comptes, () -> 7L, m -> { });
        guichet = new Guichet(caisses, comptes, gains, ecrivain, () -> 7L, () -> ecritureSaine);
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
            this.guichet = new Guichet(caisses, comptes, gains, ecrivain, () -> 7L, () -> true, journal::add);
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
        assertTrue(journal.stream().anyMatch(l -> l.contains("son écriture a levé") && l.contains(CHEF.toString())), journal.toString());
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
        assertTrue(journal.stream().anyMatch(l -> l.contains("rien à rendre à la main") && l.contains("inscrit en mémoire")),
                journal.toString());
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
        Guichet g = new Guichet(caisses, comptes, dus, ecrivain, () -> 7L, () -> saine[0], journal::add);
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
}
