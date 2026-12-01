package org.Cry_Legende.sHCasino;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Le temps de l'arrêt est compté : le chien de garde du serveur agit à 60 s, et les plugins arrêtés après celui-ci en dépendent. */
class ArretTest {

    /**
     * La somme de tout ce qui peut attendre la base à l'arrêt (écrivain, verrou rendu, pool fermé) tient dans les 45 s que
     * dit la documentation, avec de la marge sous les 60 s du chien de garde.
     */
    @Test
    void lePireArretTientSousLeChienDeGarde() {
        assertTrue(SHCasino.PIRE_ARRET.compareTo(Duration.ofSeconds(45)) <= 0, SHCasino.PIRE_ARRET.toString());
        assertTrue(SHCasino.PIRE_ARRET.compareTo(Duration.ofSeconds(60)) < 0);
    }
}
