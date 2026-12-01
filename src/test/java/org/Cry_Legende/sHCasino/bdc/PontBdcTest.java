package org.Cry_Legende.sHCasino.bdc;

import org.bukkit.inventory.EquipmentSlot;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PontBdcTest {

    /** BDC lance l'évènement pour chaque main : une seule compte, sinon un clic confirmerait sa propre confirmation. */
    @Test
    void seuleLaMainPrincipaleCompte() {
        assertTrue(PontBdc.mainRetenue(EquipmentSlot.HAND));
        assertFalse(PontBdc.mainRetenue(EquipmentSlot.OFF_HAND));
    }
}
