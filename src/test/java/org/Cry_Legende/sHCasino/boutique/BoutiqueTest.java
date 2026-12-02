package org.Cry_Legende.sHCasino.boutique;

import org.Cry_Legende.sHCasino.Planificateur;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.argent.ComptesFactices;
import org.Cry_Legende.sHCasino.boutique.Boutique.Refus;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.bukkit.Material;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * La boutique : tout est vérifié avant de rien prendre, puis tout est payé ou rien, et ce qui a été pris est rendu quand la suite
 * échoue.
 */
class BoutiqueTest {

    static final UUID NINA = new UUID(2, 1), ILE = new UUID(1, 1), LUC = new UUID(2, 2);
    static final long HEURE = 3_600_000L;
    static final String MODELE = "casino_machine_classique";
    static final long DIX_MILLIONS = 1_000_000_000L;

    /** Un joueur dont l'inventaire, l'île et les points sont des champs. */
    static final class AcheteurFactice implements Acheteur {
        final UUID id;
        final String nom;
        UUID ile = ILE;
        boolean gere = true;
        OptionalLong points = OptionalLong.of(600);
        int eclats = 3;
        boolean placeLibre = true;
        int eclatsRendus;
        /** Les lectures de points qui réussissent avant que la suivante ne lève (-1 : aucune ne lève). */
        int lecturesAvantPanne = -1;

        AcheteurFactice(UUID id, String nom) {
            this.id = id;
            this.nom = nom;
        }

        @Override public UUID id() { return id; }
        @Override public String nom() { return nom; }
        @Override public Optional<UUID> ile() { return Optional.ofNullable(ile); }
        @Override public boolean gereLeCasino(UUID ile) { return gere; }
        @Override public OptionalLong points() {
            if (lecturesAvantPanne == 0) {
                throw new IllegalStateException("PlaceholderAPI en panne");
            }
            if (lecturesAvantPanne > 0) {
                lecturesAvantPanne--;
            }
            return points;
        }
        @Override public int eclats() { return eclats; }
        @Override public boolean placeLibre() { return placeLibre; }

        @Override public boolean retirerEclats(int nombre) {
            if (eclats < nombre) {
                return false;
            }
            eclats -= nombre;
            return true;
        }

        @Override public void rendreEclats(int nombre) {
            eclats += nombre;
            eclatsRendus += nombre;
        }
    }

    /** La console : note chaque commande, et rend faux celles que le test refuse. */
    static final class Console implements Commandes {
        final List<String> lancees = new ArrayList<>();
        Predicate<String> refuse = commande -> false;

        @Override public boolean lancer(String commande) {
            lancees.add(commande);
            return !refuse.test(commande);
        }
    }

    static final class Horloge implements Planificateur {
        final List<Runnable> actions = new ArrayList<>();
        final List<Integer> delais = new ArrayList<>();

        @Override public void apres(int ticks, Runnable action) {
            delais.add(ticks);
            actions.add(action);
        }

        void tout() {
            List<Runnable> a = new ArrayList<>(actions);
            actions.clear();
            a.forEach(Runnable::run);
        }
    }

    final List<Operation> ecrites = new ArrayList<>();
    final List<String> avertissements = new ArrayList<>();
    final ComptesFactices comptes = new ComptesFactices();
    final Console console = new Console();
    final Horloge planificateur = new Horloge();
    final AtomicLong maintenant = new AtomicLong(1_700_000_000_000L);
    final AtomicBoolean ecritureSaine = new AtomicBoolean(true);
    final LimitesAchats limites = new LimitesAchats();
    final Set<String> modeles = new HashSet<>(Set.of(MODELE, "casino_pile_ou_face"));
    Settings.Boutique reglages;
    AcheteurFactice nina;
    Boutique boutique;

    static Settings.Boutique reglages(PrixBoutique prix, LimitesAchats.Fenetre fenetre, boolean actif) {
        return new Settings.Boutique(actif, prix, Material.ECHO_SHARD, fenetre,
                new Settings.Points("%shjobs_player_points%", "shjobsadmin points remove {joueur} {points}",
                        "shjobsadmin points give {joueur} {points}", 5),
                "blockdisplaycreator custom-block give {modele} {joueur} 1 silent");
    }

    @BeforeEach void preparer() {
        reglages = reglages(new PrixBoutique(DIX_MILLIONS, 500, 3), new LimitesAchats.Fenetre(168 * HEURE, 1, 1), true);
        nina = new AcheteurFactice(NINA, "Nina");
        comptes.soldes.put(NINA, 1_200_000_000L);
        boutique = new Boutique(() -> reglages, modeles::contains, comptes, console, planificateur, maintenant::get,
                ecritureSaine::get, Ecrivain.synchronePourTests(ecrites::addAll), limites, avertissements::add);
    }

    // ---- ce qui est vérifié avant de rien prendre ----

    private void rienNEstPris(Refus attendu, Boutique.Issue issue) {
        assertEquals(attendu, issue.refus());
        assertEquals(1_200_000_000L, comptes.soldes.get(NINA), "la Monnaie est intacte");
        assertEquals(3, nina.eclats, "les éclats sont intacts");
        assertEquals(OptionalLong.of(600), nina.points);
        assertTrue(console.lancees.isEmpty(), "aucune commande lancée : " + console.lancees);
        assertTrue(ecrites.isEmpty(), "aucun achat écrit");
    }

    @Test void unAchatCompletPrendToutEtDonneLaDecoration() {
        Boutique.Issue issue = boutique.acheter(nina, MODELE);
        assertTrue(issue.ok(), String.valueOf(issue));
        assertEquals(200_000_000L, comptes.soldes.get(NINA));
        assertEquals(0, nina.eclats);
        assertEquals(List.of("shjobsadmin points remove Nina 500", "blockdisplaycreator custom-block give casino_machine_classique Nina 1 silent"),
                console.lancees);
    }

    @Test void lAchatEstEcritEnBaseAvecSesTroisPrixEtCompteToutDeSuiteDansLaLimite() {
        boutique.acheter(nina, MODELE);
        assertEquals(1, ecrites.size());
        Operation.AchatBoutique achat = (Operation.AchatBoutique) ecrites.get(0);
        assertEquals(NINA, achat.joueur());
        assertEquals(ILE, achat.ile());
        assertEquals(MODELE, achat.modele());
        assertEquals(DIX_MILLIONS, achat.argent());
        assertEquals(500, achat.points());
        assertEquals(3, achat.eclats());
        assertEquals(maintenant.get(), achat.date());
        // l'île et le joueur sont retenus tout de suite
        assertFalse(limites.attente(NINA, ILE, maintenant.get() + 1, reglages.limite()).libre());
    }

    @Test void sansIleRienNEstPris() {
        nina.ile = null;
        rienNEstPris(Refus.SANS_ILE, boutique.acheter(nina, MODELE));
    }

    @Test void sansLeDroitDeGererLeCasinoDeSonIleRienNEstPris() {
        nina.gere = false;
        rienNEstPris(Refus.SANS_DROIT, boutique.acheter(nina, MODELE));
    }

    @Test void sansCaseLibreRienNEstPris() {
        nina.placeLibre = false;
        rienNEstPris(Refus.INVENTAIRE_PLEIN, boutique.acheter(nina, MODELE));
    }

    @Test void unModeleQuiNEstPasDuCasinoNEstPasVendu() {
        rienNEstPris(Refus.MODELE_INCONNU, boutique.acheter(nina, "casino_inconnu"));
        rienNEstPris(Refus.MODELE_INCONNU, boutique.acheter(nina, null));
    }

    @Test void uneBoutiqueFermeeParLeFichierNeVendRien() {
        reglages = reglages(reglages.prix(), reglages.limite(), false);
        rienNEstPris(Refus.FERMEE, boutique.acheter(nina, MODELE));
    }

    @Test void uneEcritureEnBaseMalSaineRefuseAvantDePrendre() {
        ecritureSaine.set(false);
        rienNEstPris(Refus.ECRITURE, boutique.acheter(nina, MODELE));
    }

    // ---- tout ou rien : un paiement qui manque ne fait rien prendre des autres ----

    @Test void sansAssezDeMonnaieLesPointsEtLesEclatsRestentAuJoueur() {
        comptes.soldes.put(NINA, DIX_MILLIONS - 1);
        Boutique.Issue issue = boutique.acheter(nina, MODELE);
        assertEquals(Refus.ARGENT, issue.refus());
        assertEquals(1, issue.manque());
        assertEquals(DIX_MILLIONS - 1, comptes.soldes.get(NINA));
        assertEquals(3, nina.eclats);
        assertTrue(console.lancees.isEmpty());
        assertTrue(ecrites.isEmpty());
    }

    @Test void sansAssezDePointsLaMonnaieEtLesEclatsRestentAuJoueur() {
        nina.points = OptionalLong.of(499);
        Boutique.Issue issue = boutique.acheter(nina, MODELE);
        assertEquals(Refus.POINTS, issue.refus());
        assertEquals(1, issue.manque());
        assertEquals(1_200_000_000L, comptes.soldes.get(NINA));
        assertEquals(3, nina.eclats);
        assertTrue(console.lancees.isEmpty());
    }

    @Test void sansAssezDEclatsLaMonnaieEtLesPointsRestentAuJoueur() {
        nina.eclats = 2;
        Boutique.Issue issue = boutique.acheter(nina, MODELE);
        assertEquals(Refus.ECLATS, issue.refus());
        assertEquals(1, issue.manque());
        assertEquals(1_200_000_000L, comptes.soldes.get(NINA));
        assertEquals(2, nina.eclats);
        assertTrue(console.lancees.isEmpty());
    }

    @Test void despointsQuiNeSeLisentPasComptentCommeManquantsMemeAvecBeaucoupDeMonnaie() {
        nina.points = OptionalLong.empty();
        Boutique.Issue issue = boutique.acheter(nina, MODELE);
        assertEquals(Refus.POINTS_ILLISIBLES, issue.refus());
        assertEquals(1_200_000_000L, comptes.soldes.get(NINA));
        assertTrue(console.lancees.isEmpty());
    }

    @Test void leRefusNommeLePremierPaiementManquantDansLOrdreDuPrix() {
        nina.points = OptionalLong.of(0);
        nina.eclats = 0;
        comptes.soldes.put(NINA, 0L);
        assertEquals(Refus.ARGENT, boutique.verifier(nina, MODELE).refus());
        comptes.soldes.put(NINA, DIX_MILLIONS);
        assertEquals(Refus.POINTS, boutique.verifier(nina, MODELE).refus());
        nina.points = OptionalLong.of(500);
        assertEquals(Refus.ECLATS, boutique.verifier(nina, MODELE).refus());
    }

    @Test void unPrixSansPointsNeLitNiNeTouchePointsNiCommande() {
        reglages = reglages(new PrixBoutique(DIX_MILLIONS, 0, 3), reglages.limite(), true);
        nina.points = OptionalLong.empty();
        assertTrue(boutique.acheter(nina, MODELE).ok());
        assertEquals(List.of("blockdisplaycreator custom-block give casino_machine_classique Nina 1 silent"), console.lancees);
        assertTrue(planificateur.actions.isEmpty(), "aucune relecture de points à attendre");
    }

    @Test void unPrixSansMonnaieNiEclatsNeTouchePasAuCompteNiAuSac() {
        reglages = reglages(new PrixBoutique(0, 500, 0), reglages.limite(), true);
        comptes.planteRetrait = true;
        nina.eclats = 0;
        comptes.soldes.put(NINA, 0L);
        assertTrue(boutique.acheter(nina, MODELE).ok());
        assertEquals(0L, comptes.soldes.get(NINA));
        assertEquals(0, nina.eclatsRendus);
    }

    // ---- ce qui est rendu quand le paiement ou la livraison échoue ----

    @Test void uneEconomieQuiRefuseApresLesVerificationsRendLesEclats() {
        comptes.refuseRetrait = true;
        Boutique.Issue issue = boutique.acheter(nina, MODELE);
        assertEquals(Refus.PAIEMENT, issue.refus());
        assertEquals(3, nina.eclats, "les éclats pris sont rendus");
        assertEquals(1_200_000_000L, comptes.soldes.get(NINA));
        assertTrue(console.lancees.isEmpty());
        assertTrue(ecrites.isEmpty());
        assertTrue(limites.attente(NINA, ILE, maintenant.get() + 1, reglages.limite()).libre(), "aucun achat compté");
    }

    @Test void uneEconomieEnPanneRendLesEclatsEtLeDitALaConsole() {
        comptes.planteRetrait = true;
        assertEquals(Refus.PAIEMENT, boutique.acheter(nina, MODELE).refus());
        assertEquals(3, nina.eclats);
        assertEquals(1, avertissements.size());
    }

    @Test void uneCommandeDePointsRefuseeRendLaMonnaieEtLesEclats() {
        console.refuse = commande -> commande.startsWith("shjobsadmin points remove");
        Boutique.Issue issue = boutique.acheter(nina, MODELE);
        assertEquals(Refus.PAIEMENT, issue.refus());
        assertEquals(1_200_000_000L, comptes.soldes.get(NINA));
        assertEquals(3, nina.eclats);
        assertEquals(List.of("shjobsadmin points remove Nina 500"), console.lancees, "la décoration n'est pas donnée");
        assertTrue(ecrites.isEmpty());
    }

    @Test void uneLivraisonRefuseeRendToutPointsCompris() {
        console.refuse = commande -> commande.startsWith("blockdisplaycreator");
        Boutique.Issue issue = boutique.acheter(nina, MODELE);
        assertEquals(Refus.LIVRAISON, issue.refus());
        assertEquals(1_200_000_000L, comptes.soldes.get(NINA));
        assertEquals(3, nina.eclats);
        assertEquals(List.of("shjobsadmin points remove Nina 500", "blockdisplaycreator custom-block give casino_machine_classique Nina 1 silent",
                "shjobsadmin points give Nina 500"), console.lancees);
        assertTrue(ecrites.isEmpty());
        assertTrue(limites.attente(NINA, ILE, maintenant.get() + 1, reglages.limite()).libre());
    }

    @Test void uneLectureDePointsQuiLeveApresLesPaiementsRendToutDeSuite() {
        // la vérification lit les points une fois ; la lecture d'avant la commande, après la Monnaie et les éclats pris, lève
        nina.lecturesAvantPanne = 1;
        Boutique.Issue issue = boutique.acheter(nina, MODELE);
        assertEquals(Refus.PAIEMENT, issue.refus());
        assertEquals(1_200_000_000L, comptes.soldes.get(NINA), "la Monnaie est rendue");
        assertEquals(3, nina.eclats, "les éclats sont rendus");
        assertTrue(console.lancees.isEmpty(), "ni points retirés ni décoration donnée");
        assertTrue(ecrites.isEmpty());
        assertEquals(1, avertissements.size());
        assertTrue(limites.attente(NINA, ILE, maintenant.get() + 1, reglages.limite()).libre());
    }

    @Test void uneCommandeQuiLeveEstTraiteeCommeRefusee() {
        Commandes quiLeve = commande -> {
            throw new IllegalStateException("commande cassée");
        };
        Boutique cassee = new Boutique(() -> reglages, modeles::contains, comptes, quiLeve, planificateur, maintenant::get,
                ecritureSaine::get, Ecrivain.synchronePourTests(ecrites::addAll), limites, avertissements::add);
        assertEquals(Refus.PAIEMENT, cassee.acheter(nina, MODELE).refus());
        assertEquals(1_200_000_000L, comptes.soldes.get(NINA));
        assertEquals(3, nina.eclats);
        assertFalse(avertissements.isEmpty());
    }

    // ---- la limite par joueur et par île ----

    @Test void unSecondAchatDuMemeJoueurEstRefuseJusquAuMomentExactDeLaFinDeSaSemaine() {
        long t = maintenant.get();
        assertTrue(boutique.acheter(nina, MODELE).ok());
        nina.eclats = 3;
        nina.points = OptionalLong.of(600);
        comptes.soldes.put(NINA, 1_200_000_000L);
        planificateur.tout();
        console.lancees.clear();

        maintenant.set(t + 168 * HEURE - 1);
        Boutique.Issue trop = boutique.acheter(nina, MODELE);
        assertEquals(Refus.LIMITE_JOUEUR, trop.refus());
        assertEquals(t + 168 * HEURE, trop.jusqua());
        assertTrue(console.lancees.isEmpty());
        assertEquals(1_200_000_000L, comptes.soldes.get(NINA));

        maintenant.set(t + 168 * HEURE);
        assertTrue(boutique.acheter(nina, MODELE).ok());
    }

    @Test void unAutreMembreDeLIleNeAchetePasPendantLaSemaineDeLIle() {
        long t = maintenant.get();
        assertTrue(boutique.acheter(nina, MODELE).ok());
        planificateur.tout();
        AcheteurFactice luc = new AcheteurFactice(LUC, "Luc");
        comptes.soldes.put(LUC, 5_000_000_000L);
        maintenant.set(t + 24 * HEURE);
        Boutique.Issue issue = boutique.acheter(luc, MODELE);
        assertEquals(Refus.LIMITE_ILE, issue.refus());
        assertEquals(t + 168 * HEURE, issue.jusqua());
        assertEquals(5_000_000_000L, comptes.soldes.get(LUC));
        assertEquals(3, luc.eclats);
        // une île qui n'a rien acheté n'est pas retenue
        luc.ile = new UUID(1, 7);
        assertTrue(boutique.acheter(luc, MODELE).ok());
    }

    @Test void laLimiteSeRelitAChaqueDemandeDuFichier() {
        assertTrue(boutique.acheter(nina, MODELE).ok());
        planificateur.tout();
        nina.eclats = 3;
        nina.points = OptionalLong.of(600);
        comptes.soldes.put(NINA, 1_200_000_000L);
        assertEquals(Refus.LIMITE_JOUEUR, boutique.verifier(nina, MODELE).refus());
        reglages = reglages(reglages.prix(), new LimitesAchats.Fenetre(168 * HEURE, 0, 0), true);
        assertTrue(boutique.verifier(nina, MODELE).ok());
    }

    // ---- la relecture des points ----

    @Test void tantQueLesPointsAttendentLeurTickLeJoueurNePeutPasRacheter() {
        reglages = reglages(reglages.prix(), new LimitesAchats.Fenetre(168 * HEURE, 0, 0), true);
        assertTrue(boutique.acheter(nina, MODELE).ok());
        assertEquals(List.of(5), planificateur.delais);
        nina.eclats = 3;
        comptes.soldes.put(NINA, 1_200_000_000L);
        assertEquals(Refus.EN_COURS, boutique.verifier(nina, MODELE).refus());
        nina.points = OptionalLong.of(100);
        planificateur.tout();
        nina.points = OptionalLong.of(600);
        assertTrue(boutique.verifier(nina, MODELE).ok());
    }

    @Test void siLesPointsNOntPasBaisseLaConsoleLeSait() {
        assertTrue(boutique.acheter(nina, MODELE).ok());
        assertTrue(avertissements.isEmpty());
        // SHJobs n'a rien retiré : les points sont toujours 600 au tick de la relecture
        planificateur.tout();
        assertEquals(1, avertissements.size());
        assertTrue(avertissements.get(0).contains("Nina") && avertissements.get(0).contains("500"), avertissements.get(0));
    }

    @Test void siLesPointsOntBaisseLaConsoleNeDitRien() {
        assertTrue(boutique.acheter(nina, MODELE).ok());
        nina.points = OptionalLong.of(100);
        planificateur.tout();
        assertTrue(avertissements.isEmpty(), avertissements.toString());
    }

    @Test void lAchatNeLitPasLesPointsDesJoueursQuiNeLesPayentPas() {
        reglages = reglages(new PrixBoutique(DIX_MILLIONS, 0, 0), reglages.limite(), true);
        nina.points = OptionalLong.empty();
        assertNull(boutique.acheter(nina, MODELE).refus());
    }
}
