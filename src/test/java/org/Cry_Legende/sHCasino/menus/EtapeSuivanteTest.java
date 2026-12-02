package org.Cry_Legende.sHCasino.menus;

import org.junit.jupiter.api.Test;

import static org.Cry_Legende.sHCasino.menus.EtapeSuivante.AUCUNE;
import static org.Cry_Legende.sHCasino.menus.EtapeSuivante.CAISSE;
import static org.Cry_Legende.sHCasino.menus.EtapeSuivante.OUVERTURE;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Le menu d'une machine met en avant ce qui reste à faire : la caisse d'abord, puis l'ouverture. */
class EtapeSuivanteTest {

    @Test void uneCaisseQuiNeCouvrePasLaMachineSeRemplitAvantTout() {
        assertEquals(CAISSE, EtapeSuivante.de(false, false));
        // une machine ouverte sans caisse suffisante montre « Caisse vide » aux visiteurs : la caisse reste la prochaine étape
        assertEquals(CAISSE, EtapeSuivante.de(false, true));
    }

    @Test void laCaisseRempliePuisLaMachineFermeeSOuvre() {
        assertEquals(OUVERTURE, EtapeSuivante.de(true, false));
    }

    @Test void toutEstFaitQuandLaCaisseCouvreEtQueLaMachineEstOuverte() {
        assertEquals(AUCUNE, EtapeSuivante.de(true, true));
    }

    @Test void unDuelQuiNePaieRienDeLaCaisseNAPasDEtapeCaisse() {
        assertEquals(OUVERTURE, EtapeSuivante.de(null, false));
        assertEquals(AUCUNE, EtapeSuivante.de(null, true));
    }
}
