package org.Cry_Legende.sHCasino.gains;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHCasino.argent.ComptesFactices;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Lectures;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaiementConnexionTest {

    static final UUID J = new UUID(2, 2);
    final ComptesFactices comptes = new ComptesFactices();
    final List<Integer> delais = new ArrayList<>();
    final List<Runnable> taches = new ArrayList<>();
    final List<String> avertissements = new ArrayList<>();

    GainsDus gainsAvecUnDu() {
        GainsDus gains = new GainsDus(Ecrivain.synchronePourTests(l -> { }), comptes, () -> 1L, m -> { });
        gains.charger(List.of(new Lectures.GainDuLu(5L, J, 300, "partie", null, 1L)));
        return gains;
    }

    @Test
    void lesGainsDusSontPayesApresLeDelaiQuandLeCasinoEstPret() {
        GainsDus gains = gainsAvecUnDu();
        PaiementConnexion p = new PaiementConnexion(() -> true, () -> gains, (t, a) -> { delais.add(t); taches.add(a); }, () -> 100, avertissements::add);
        p.planifier(J);
        assertEquals(List.of(100), delais);
        assertEquals(0L, comptes.solde(J), "rien avant le délai");
        taches.forEach(Runnable::run);
        assertEquals(300L, comptes.solde(J));
    }

    @Test
    void rienQuandLeCasinoNEstPasPret() {
        PaiementConnexion p = new PaiementConnexion(() -> false, () -> { throw new AssertionError("gains lus avant pret()"); },
                (t, a) -> taches.add(a), () -> 100, avertissements::add);
        p.planifier(J);
        taches.forEach(Runnable::run);
        assertEquals(0L, comptes.solde(J));
    }

    /** Le casino peut devenir prêt pendant le délai : c'est au moment de payer qu'on regarde, pas à l'arrivée. */
    @Test
    void pretEstLuAuMomentDePayerPasALArrivee() {
        GainsDus gains = gainsAvecUnDu();
        AtomicBoolean pret = new AtomicBoolean();
        PaiementConnexion p = new PaiementConnexion(pret::get, () -> pret.get() ? gains : null, (t, a) -> taches.add(a), () -> 100, avertissements::add);
        p.planifier(J);
        pret.set(true);
        taches.forEach(Runnable::run);
        assertEquals(300L, comptes.solde(J));
    }

    /** Prêt puis plus prêt (arrêt) ou des gains qui ne sont plus là : on ne paie pas, sans erreur. */
    @Test
    void desGainsAbsentsNeFontPasPlanter() {
        PaiementConnexion p = new PaiementConnexion(() -> true, () -> null, (t, a) -> taches.add(a), () -> 100, avertissements::add);
        p.planifier(J);
        taches.forEach(Runnable::run);
        assertEquals(0L, comptes.solde(J));
    }

    @Test
    void unDelaiNegatifVautZero() {
        PaiementConnexion p = new PaiementConnexion(() -> true, this::gainsAvecUnDu, (t, a) -> delais.add(t), () -> -20, avertissements::add);
        p.planifier(J);
        assertEquals(List.of(0), delais);
    }

    @Test
    void leDelaiEstReluAChaqueArrivee() {
        int[] delai = {100};
        PaiementConnexion p = new PaiementConnexion(() -> true, this::gainsAvecUnDu, (t, a) -> delais.add(t), () -> delai[0], avertissements::add);
        p.planifier(J);
        delai[0] = 40;
        p.planifier(J);
        assertEquals(List.of(100, 40), delais);
    }

    /** Parti avant la fin du délai : GainsDus ne paie pas un joueur absent, le gain reste dû pour sa prochaine connexion. */
    @Test
    void unJoueurPartiPendantLeDelaiNEstPasPaye() {
        GainsDus gains = gainsAvecUnDu();
        PaiementConnexion p = new PaiementConnexion(() -> true, () -> gains, (t, a) -> taches.add(a), () -> 100, avertissements::add);
        p.planifier(J);
        comptes.horsLigne.add(J);
        taches.forEach(Runnable::run);
        assertEquals(0L, comptes.solde(J));
        assertEquals(300L, gains.totalDu(J));
    }

    @Test
    void deuxConnexionsRapprocheesNePayentQuUneFois() {
        GainsDus gains = gainsAvecUnDu();
        PaiementConnexion p = new PaiementConnexion(() -> true, () -> gains, (t, a) -> taches.add(a), () -> 100, avertissements::add);
        p.planifier(J);
        p.planifier(J);
        taches.forEach(Runnable::run);
        assertEquals(300L, comptes.solde(J));
    }

    @Test
    void laConnexionPlanifieLePaiementDuJoueurQuiArrive() {
        GainsDus gains = gainsAvecUnDu();
        PaiementConnexion p = new PaiementConnexion(() -> true, () -> gains, (t, a) -> { delais.add(t); taches.add(a); }, () -> 100, avertissements::add);
        Player joueur = (Player) Proxy.newProxyInstance(Player.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, m, a) -> m.getName().equals("getUniqueId") ? J : null);
        p.connexion(new PlayerJoinEvent(joueur, (Component) null));
        assertEquals(List.of(100), delais);
        taches.forEach(Runnable::run);
        assertEquals(300L, comptes.solde(J));
    }

    /** MONITOR : le paiement est planifié une fois que les autres plugins ont fini de traiter l'arrivée. */
    @Test
    void lEcouteurEstAuNiveauMonitor() throws NoSuchMethodException {
        EventHandler gestionnaire = PaiementConnexion.class.getMethod("connexion", PlayerJoinEvent.class)
                .getAnnotation(EventHandler.class);
        assertTrue(gestionnaire != null && gestionnaire.priority() == EventPriority.MONITOR);
    }

    /** Le paiement lève (écriture refusée) : une seule ligne à la console, rien ne remonte au planificateur, le gain reste dû. */
    @Test
    void unPaiementQuiLeveDonneUneLigneEtNeRemontePas() {
        Ecrivain refuse = Ecrivain.synchronePourTests(lot -> {
            if (lot.get(0) instanceof Operation.GainDuSolde) {
                throw new IllegalStateException("base absente");
            }
        });
        GainsDus gains = new GainsDus(refuse, comptes, () -> 1L, m -> { });
        gains.charger(List.of(new Lectures.GainDuLu(5L, J, 300, "partie", null, 1L)));
        PaiementConnexion p = new PaiementConnexion(() -> true, () -> gains, (t, a) -> taches.add(a), () -> 100, avertissements::add);
        p.planifier(J);
        taches.forEach(Runnable::run);
        assertEquals(1, avertissements.size(), avertissements.toString());
        assertTrue(avertissements.get(0).contains(J.toString()) && avertissements.get(0).contains("base absente"),
                avertissements.get(0));
        assertEquals(0L, comptes.solde(J));
        assertEquals(300L, gains.totalDu(J));
    }

    /** Un joueur arrive pendant l'arrêt du plugin : le planificateur refuse, rien ne lève, son gain attend en base. */
    @Test
    void uneArriveePendantLArretNeLevePas() {
        GainsDus gains = gainsAvecUnDu();
        PaiementConnexion p = new PaiementConnexion(() -> true, () -> gains, (t, a) -> {
            throw new IllegalPluginAccessException("Plugin attempted to register task while disabled");
        }, () -> 100, avertissements::add);
        p.planifier(J);
        assertEquals(300L, gains.totalDu(J));
        assertTrue(avertissements.isEmpty());
    }
}
