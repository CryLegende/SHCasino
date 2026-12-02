package org.Cry_Legende.sHCasino.accueil;

import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** L'explication du casino ne s'ouvre d'elle-même qu'une fois par joueur, et ce drapeau survit au redémarrage. */
class RegistreAccueilTest {

    static final UUID NINA = new UUID(2, 1), LUC = new UUID(2, 2);

    final List<Operation> ecrites = new ArrayList<>();
    final List<String> avertissements = new ArrayList<>();
    long maintenant = 1_700_000_000_000L;
    final RegistreAccueil registre = new RegistreAccueil(Ecrivain.synchronePourTests(ecrites::addAll), () -> maintenant, avertissements::add);

    @Test void unJoueurNAJamaisRienLu() {
        assertFalse(registre.dejaVu(NINA));
    }

    @Test void lePremierMarquageEstVraiEtEcritUneLigneLesSuivantsNeFontRien() {
        assertTrue(registre.marquer(NINA));
        assertTrue(registre.dejaVu(NINA));
        maintenant += 1_000;
        assertFalse(registre.marquer(NINA));
        assertFalse(registre.marquer(NINA));
        assertEquals(List.of(new Operation.AccueilVu(NINA, 1_700_000_000_000L)), ecrites);
    }

    @Test void chaqueJoueurALeSien() {
        assertTrue(registre.marquer(NINA));
        assertFalse(registre.dejaVu(LUC));
        assertTrue(registre.marquer(LUC));
        assertEquals(2, ecrites.size());
    }

    @Test void lesJoueursLusEnBaseAuDemarrageNeSontPlusMarquesNiReecrits() {
        registre.charger(Set.of(NINA));
        assertTrue(registre.dejaVu(NINA));
        assertFalse(registre.marquer(NINA));
        assertTrue(ecrites.isEmpty());
        assertTrue(registre.marquer(LUC));
    }

    @Test void uneEcritureArreteeEstDiteALaConsoleMaisLeDrapeauRestePose() {
        Ecrivain arrete = new Ecrivain(lot -> { }, Runnable::run, avertissements::add);
        arrete.vider(java.time.Duration.ofMillis(50));
        RegistreAccueil sansBase = new RegistreAccueil(arrete, () -> maintenant, avertissements::add);
        assertTrue(sansBase.marquer(NINA));
        assertTrue(sansBase.dejaVu(NINA));
        assertTrue(avertissements.stream().anyMatch(ligne -> ligne.contains(NINA.toString())), avertissements.toString());
        assertFalse(sansBase.marquer(NINA), "pas deux fois dans la même vie du plugin");
    }
}
