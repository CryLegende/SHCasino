package org.Cry_Legende.sHCasino.ile;

import org.Cry_Legende.sHCasino.argent.ComptesFactices;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Registre;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FermetureIleTest {
    static final UUID ILE = new UUID(1, 1), AUTRE = new UUID(1, 2), CHEF = new UUID(3, 1);
    final Registre registre = new Registre();
    final Caisses caisses = new Caisses();
    final List<List<Operation>> lots = new ArrayList<>();
    final ComptesFactices comptes = new ComptesFactices();
    final List<Machine> arretees = new ArrayList<>();
    final List<String> journal = new ArrayList<>();
    GainsDus gains;
    FermetureIle fermeture;

    @BeforeEach
    void preparer() {
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lots::add);
        gains = new GainsDus(ecrivain, comptes, () -> 9L, m -> { });
        fermeture = new FermetureIle(registre, caisses, gains, ecrivain, arretees::add, () -> 9L, journal::add);
    }

    Machine poser(long id, UUID ile) {
        Machine machine = new Machine(id, new CleBloc("superiorworld", (int) id * 5, 64, 0), "casino_machine_classique", ile, true,
                500_000, "classique", null, Machine.RecordGain.AUCUN, 0L);
        registre.ajouter(machine);
        return machine;
    }

    @Test
    void laCaisseRevientAuChefUneSeuleFoisEtLesMachinesPartent() {
        poser(1, ILE);
        poser(2, ILE);
        poser(3, AUTRE);
        caisses.de(ILE).deposer(1_000_000);
        caisses.de(AUTRE).deposer(5);
        FermetureIle.Bilan b = fermeture.fermer(ILE, CHEF);
        assertEquals(new FermetureIle.Bilan(2, 1_000_000), b);
        assertEquals(2, arretees.size(), "les jeux de chaque machine sont prévenus avant qu'elle parte");
        assertTrue(registre.deLIle(ILE).isEmpty());
        assertEquals(1, registre.deLIle(AUTRE).size());
        assertTrue(caisses.existante(ILE).isEmpty());
        assertTrue(caisses.existante(AUTRE).isPresent());
        assertEquals(1_000_000L, comptes.solde(CHEF));
        List<Operation> groupe = lots.get(0);
        Operation.GainDuCree du = (Operation.GainDuCree) groupe.get(0);
        assertEquals("ile-supprimee", du.raison());
        assertEquals(CHEF, du.joueur());
        Operation.MouvementCaisse mvt = (Operation.MouvementCaisse) groupe.get(1);
        assertEquals(new Operation.MouvementCaisse(mvt.id(), ILE, CHEF, -1_000_000, 0, "ile-supprimee", 9L, CHEF), mvt);
        assertEquals(new Operation.IleSupprimee(ILE), groupe.get(2));
        assertInstanceOf(Operation.GainDuSolde.class, lots.get(1).get(0));
        gains.connexion(CHEF);
        assertEquals(1_000_000L, comptes.solde(CHEF));
    }

    @Test
    void chefHorsLignePayeUneFoisALaConnexion() {
        poser(1, ILE);
        caisses.de(ILE).deposer(250_000);
        comptes.horsLigne.add(CHEF);
        fermeture.fermer(ILE, CHEF);
        assertEquals(0L, comptes.solde(CHEF));
        comptes.horsLigne.remove(CHEF);
        gains.connexion(CHEF);
        gains.connexion(CHEF);
        assertEquals(250_000L, comptes.solde(CHEF));
    }

    @Test
    void ileSansCaisseOuCaisseVide() {
        poser(1, ILE);
        assertEquals(new FermetureIle.Bilan(1, 0), fermeture.fermer(ILE, CHEF));
        assertEquals(List.of(List.of(new Operation.IleSupprimee(ILE))), lots);
        lots.clear();
        caisses.de(AUTRE);
        assertEquals(new FermetureIle.Bilan(0, 0), fermeture.fermer(AUTRE, CHEF));
        assertTrue(caisses.existante(AUTRE).isEmpty());
        assertEquals(List.of(List.of(new Operation.IleSupprimee(AUTRE))), lots);
        assertEquals(0L, comptes.solde(CHEF));
    }

    /**
     * Une île qui n'a jamais eu de casino (ni machine, ni caisse) est supprimée : la base n'a rien à effacer, donc rien
     * n'est écrit, et la console n'a rien à dire. Les autres îles ne bougent pas.
     */
    @Test
    void uneIleSansCasinoNEcritRienEtNeDitRien() {
        poser(1, AUTRE);
        caisses.de(AUTRE).deposer(5);
        assertEquals(new FermetureIle.Bilan(0, 0), fermeture.fermer(ILE, CHEF));
        assertTrue(lots.isEmpty(), lots.toString());
        assertTrue(journal.isEmpty(), journal.toString());
        assertTrue(arretees.isEmpty());
        assertEquals(1, registre.deLIle(AUTRE).size());
        assertTrue(caisses.existante(AUTRE).isPresent());
        assertEquals(0, gains.enAttente());
    }

    /** Une île qui n'a qu'une machine, sans caisse, écrit sa suppression : la base a une ligne à effacer. */
    @Test
    void uneIleAvecUneSeuleMachineEcritSaSuppression() {
        poser(1, ILE);
        assertEquals(new FermetureIle.Bilan(1, 0), fermeture.fermer(ILE, null));
        assertEquals(List.of(List.of(new Operation.IleSupprimee(ILE))), lots);
    }

    /** L'évènement de SuperiorSkyblock2 peut arriver deux fois pour la même île : la caisse n'est rendue qu'une fois. */
    @Test
    void unEvenementRejoueNePayePasDeuxFois() {
        poser(1, ILE);
        caisses.de(ILE).deposer(1_000_000);
        fermeture.fermer(ILE, CHEF);
        int ecrits = lots.size();
        assertEquals(new FermetureIle.Bilan(0, 0), fermeture.fermer(ILE, CHEF));
        assertEquals(ecrits, lots.size(), "rejouée, la fermeture n'écrit plus rien");
        gains.connexion(CHEF);
        assertEquals(1_000_000L, comptes.solde(CHEF));
        assertTrue(caisses.existante(ILE).isEmpty());
    }

    /** Un arrêt entre l'écriture du gain dû et son versement : la ligne reste dans la base, le chef est payé à sa connexion. */
    @Test
    void leGainDuEtLeMouvementPartentEnUnSeulGroupeAvantLeVersement() {
        poser(1, ILE);
        caisses.de(ILE).deposer(300_000);
        comptes.horsLigne.add(CHEF);
        fermeture.fermer(ILE, CHEF);
        assertEquals(1, lots.size(), "hors ligne, seul le groupe d'écriture est parti : rien n'est versé ni supprimé");
        assertEquals(3, lots.get(0).size());
        assertEquals(300_000L, gains.totalDu(CHEF));
    }

    /**
     * Sans chef, personne ne reçoit la caisse : sa sortie s'écrit quand même, sans joueur, dans le même groupe que la
     * suppression de l'île (tout ou rien), et la console le dit.
     */
    @Test
    void uneIleSansChefEcritLaSortieDeSaCaisseSansJoueurAvecLaSuppression() {
        poser(1, ILE);
        caisses.de(ILE).deposer(75_000);
        assertEquals(new FermetureIle.Bilan(1, 0), fermeture.fermer(ILE, null));
        assertEquals(1, lots.size(), "un seul groupe");
        List<Operation> groupe = lots.get(0);
        assertEquals(2, groupe.size());
        Operation.MouvementCaisse mvt = (Operation.MouvementCaisse) groupe.get(0);
        assertEquals(new Operation.MouvementCaisse(mvt.id(), ILE, null, -75_000, 0, "ile-supprimee", 9L), mvt);
        assertEquals(new Operation.IleSupprimee(ILE), groupe.get(1));
        assertEquals(1, journal.size());
        assertTrue(journal.get(0).contains("75"), journal.get(0));
        assertEquals(0, gains.enAttente());
        assertTrue(caisses.existante(ILE).isEmpty());
    }

    /** Une île sans chef et sans argent n'écrit que sa suppression. */
    @Test
    void uneIleSansChefNiArgentNEcritQueSaSuppression() {
        poser(1, ILE);
        caisses.de(ILE);
        fermeture.fermer(ILE, null);
        assertEquals(List.of(List.of(new Operation.IleSupprimee(ILE))), lots);
        assertTrue(journal.isEmpty());
    }

    /**
     * Une caisse qui tient une réserve (une manche en cours) est rendue en entier avec le reste, et la console le dit : le jeu
     * qui garde des mises doit les avoir rendues avant.
     */
    @Test
    void uneReserveEncoreTenueALaFermetureEstDiteALaConsole() {
        poser(1, ILE);
        Caisse caisse = caisses.de(ILE);
        caisse.deposer(1_000_000);
        assertTrue(caisse.reserver(400_000));
        assertEquals(new FermetureIle.Bilan(1, 1_000_000), fermeture.fermer(ILE, CHEF));
        assertEquals(1_000_000L, comptes.solde(CHEF), "la réserve fait partie de la caisse rendue");
        assertEquals(1, journal.size(), journal.toString());
        assertTrue(journal.get(0).contains(ILE.toString()) && journal.get(0).contains("réserve") && journal.get(0).contains(Prix.ecrire(400_000))
                && journal.get(0).contains(CHEF.toString()), journal.get(0));
    }

    /** Sans réserve (une partie de machine à sous n'en garde pas), la fermeture ne dit rien de plus. */
    @Test
    void sansReserveLaConsoleNeDitRien() {
        poser(1, ILE);
        caisses.de(ILE).deposer(1_000_000);
        fermeture.fermer(ILE, CHEF);
        assertTrue(journal.isEmpty(), journal.toString());
    }

    /** Un jeu qui n'arrive pas à s'arrêter ne retient ni la machine, ni les suivantes, ni la caisse. */
    @Test
    void unJeuQuiNeSArretePasNeBloquePasLaFermeture() {
        Machine premiere = poser(1, ILE);
        poser(2, ILE);
        caisses.de(ILE).deposer(10_000);
        FermetureIle bancale = new FermetureIle(registre, caisses, gains, Ecrivain.synchronePourTests(lots::add), m -> {
            if (m == premiere) {
                throw new IllegalStateException("jeu planté");
            }
            arretees.add(m);
        }, () -> 9L, journal::add);
        assertEquals(new FermetureIle.Bilan(2, 10_000), bancale.fermer(ILE, CHEF));
        assertTrue(registre.deLIle(ILE).isEmpty());
        assertTrue(premiere.retiree());
        assertEquals(1, arretees.size());
        assertEquals(1, journal.size());
        assertTrue(journal.get(0).contains("jeu planté"), journal.get(0));
        assertEquals(10_000L, comptes.solde(CHEF));
    }

    /** Le jeu est prévenu pendant que la machine est encore là : il peut encore lire ce qu'il en sait. */
    @Test
    void laMachineEstEncoreAuRegistreQuandSonJeuEstPrevenu() {
        Machine machine = poser(1, ILE);
        List<Boolean> presentes = new ArrayList<>();
        FermetureIle controle = new FermetureIle(registre, caisses, gains, Ecrivain.synchronePourTests(lots::add),
                m -> presentes.add(registre.a(m.bloc()).isPresent() && !m.retiree()), () -> 9L, journal::add);
        controle.fermer(ILE, CHEF);
        assertEquals(List.of(true), presentes);
        assertTrue(machine.retiree());
    }
}
