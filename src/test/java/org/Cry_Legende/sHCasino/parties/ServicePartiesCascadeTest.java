package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.Planificateur;
import org.Cry_Legende.sHCasino.argent.ComptesFactices;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.Cry_Legende.sHCasino.jeux.cascade.ChargeurCascade;
import org.Cry_Legende.sHCasino.jeux.cascade.ProfilCascade;
import org.Cry_Legende.sHCasino.jeux.cascade.ResultatCascade;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Une partie de Cascade passe par le même service que la machine à sous : réserve, mise, gain dû, record, ligne de base. */
class ServicePartiesCascadeTest {

    static final ServiceParties.Regles REGLES = ServicePartiesTest.SANS_CONFIRMATION;
    static final boolean[] TOUT_A_GAUCHE = new boolean[8];
    /** Quatre rebonds à droite sur huit : le bac du centre, ×0,4 de la normale. */
    static final int[] CENTRE = {1, 0, 1, 0, 1, 0, 1, 0};
    static final int[] BORD = {0, 0, 0, 0, 0, 0, 0, 0};

    final List<List<Operation>> lots = new ArrayList<>();
    final ComptesFactices comptes = new ComptesFactices();
    final Caisses caisses = new Caisses();
    final ServicePartiesTest.Horloge horloge = new ServicePartiesTest.Horloge();
    GainsDus gains;

    static ProfilCascade normale() throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.load(new InputStreamReader(ServicePartiesCascadeTest.class.getResourceAsStream("/" + ChargeurCascade.FICHIER), StandardCharsets.UTF_8));
        return ChargeurCascade.charger(y, new BigDecimal("85"), new BigDecimal("97.5")).get("normale");
    }

    ServiceParties service(int... tirages) {
        Ecrivain ecrivain = Ecrivain.synchronePourTests(lots::add);
        gains = new GainsDus(ecrivain, comptes, () -> horloge.ms, m -> { });
        return new ServiceParties(caisses, comptes, gains, ecrivain, new Verrous(), new Confirmations(() -> horloge.ms), horloge,
                Tirage.suite(tirages), () -> horloge.ms, () -> true, "opale", m -> { });
    }

    static Machine cascade(long id, long mise) {
        return new Machine(id, new CleBloc("superiorworld", (int) id, 64, 0), "casino_cascade_a", ServicePartiesTest.ILE, true, mise,
                "normale", null, Machine.RecordGain.AUCUN, 0L, Modeles.CASCADE);
    }

    Caisse caisse() {
        return caisses.existante(ServicePartiesTest.ILE).orElseThrow();
    }

    /** La caisse doit couvrir la mise fois le plus gros multiplicateur du profil (×11 pour la normale), pas un centime de moins. */
    @Test void laCaisseDoitCouvrirLaMiseFoisLePlusGrosMultiplicateur() throws Exception {
        comptes.soldes.put(ServicePartiesTest.A, 10_000_000L);
        caisses.de(ServicePartiesTest.ILE).deposer(5_499_999);
        Machine m = cascade(1, 500_000);
        assertEquals(Refus.CAISSE, service(CENTRE).jouer(ServicePartiesTest.A, m, normale(), REGLES, 70, new ServicePartiesTest.Suivi()).refus());
        assertEquals(10_000_000L, comptes.solde(ServicePartiesTest.A), "refusée avant la mise");
        assertEquals(0, caisse().reserve());
        assertFalse(m.occupee());
        caisse().deposer(1);
        ServiceParties.Resultat r = service(CENTRE).jouer(ServicePartiesTest.A, m, normale(), REGLES, 70, new ServicePartiesTest.Suivi());
        assertTrue(r.accepte(), "5 500 000 = 11 × 500 000 : la caisse couvre juste");
    }

    @Test void unBacQuiPaieLeGrosLotEstEcritAvecSonNumeroEtSonJeu() throws Exception {
        comptes.soldes.put(ServicePartiesTest.A, 1_000_000L);
        caisses.de(ServicePartiesTest.ILE).deposer(100_000_000);
        Machine m = cascade(1, 500_000);
        ServicePartiesTest.Suivi suivi = new ServicePartiesTest.Suivi();
        ServiceParties.Resultat r = service(BORD).jouer(ServicePartiesTest.A, m, normale(), REGLES, 70, suivi);
        assertTrue(r.accepte());
        assertEquals(5_500_000, r.gain(), "×11 sur 5 000");
        assertEquals("cascade:1", r.tirage().combinaison());
        List<Operation> groupe = lots.get(0);
        assertEquals(4, groupe.size(), "gain dû, partie, caisse, nouveau record");
        Operation.PartieJouee partie = (Operation.PartieJouee) groupe.get(1);
        assertEquals(Modeles.CASCADE, partie.jeu());
        assertEquals("cascade:1", partie.resultat());
        assertEquals(500_000, partie.mise());
        assertEquals(10_000, partie.taxe(), "2 % de la mise, comme à la machine à sous");
        assertEquals(5_500_000, ((Operation.MachineEcrite) groupe.get(3)).recordGain());
        horloge.toutFinir();
        assertEquals(1_000_000 - 500_000 + 5_500_000, comptes.solde(ServicePartiesTest.A));
        assertEquals(List.of(true), suivi.versements);
        assertEquals(0, caisse().reserve());
    }

    /** Un bac sous ×1 rend une part de la mise : elle est payée comme un gain, mais ce n'est pas un gain, donc aucun record. */
    @Test void unBacSousLaMiseRendUnePartSansBattreDeRecord() throws Exception {
        comptes.soldes.put(ServicePartiesTest.A, 1_000_000L);
        caisses.de(ServicePartiesTest.ILE).deposer(100_000_000);
        Machine m = cascade(1, 500_000);
        ServicePartiesTest.Suivi suivi = new ServicePartiesTest.Suivi();
        ServiceParties.Resultat r = service(CENTRE).jouer(ServicePartiesTest.A, m, normale(), REGLES, 70, suivi);
        assertEquals(200_000, r.gain(), "×0,4 sur 5 000 : 2 000 reviennent");
        assertEquals("cascade:5", r.tirage().combinaison());
        List<Operation> groupe = lots.get(0);
        assertEquals(3, groupe.size(), "gain dû, partie, caisse : pas de machine réécrite");
        assertEquals(Machine.RecordGain.AUCUN, m.record(), "une part de la mise ne bat aucun record");
        horloge.toutFinir();
        assertEquals(1_000_000 - 500_000 + 200_000, comptes.solde(ServicePartiesTest.A), "la part est versée à la fin");
        assertEquals(List.of(true), suivi.versements);
        assertEquals(0, (700_000 - 1_000_000) + (caisse().solde() - 100_000_000) + 10_000, "joueur + caisse + taxe = 0");
    }

    @Test void leGainEgalAUneMiseEstUnGainEtBatLeRecordDUneMachineNeuve() throws Exception {
        comptes.soldes.put(ServicePartiesTest.A, 1_000_000L);
        caisses.de(ServicePartiesTest.ILE).deposer(100_000_000);
        Machine m = cascade(1, 500_000);
        // ×1,2 de la normale (bac 3, deux rebonds à droite) : au moins la mise
        ServiceParties.Resultat r = service(1, 1, 0, 0, 0, 0, 0, 0).jouer(ServicePartiesTest.A, m, normale(), REGLES, 70,
                new ServicePartiesTest.Suivi());
        assertEquals(600_000, r.gain());
        assertEquals(600_000, m.record().gain());
    }

    @Test void laDureeSeCalculeSurLeTirageDeLaPartie() throws Exception {
        comptes.soldes.put(ServicePartiesTest.A, 1_000_000L);
        caisses.de(ServicePartiesTest.ILE).deposer(100_000_000);
        List<Integer> vus = new ArrayList<>();
        service(BORD).jouer(ServicePartiesTest.A, cascade(1, 500_000), normale(), REGLES, (ResultatCascade t) -> {
            vus.add(t.bac());
            return 55 + t.bac();
        }, new ServicePartiesTest.Suivi());
        assertEquals(List.of(0), vus);
        assertEquals(List.of(55), horloge.delais);
    }
}
