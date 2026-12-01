package org.Cry_Legende.sHCasino.bdc;

import org.Cry_Legende.sHCasino.SHCasino;
import org.bukkit.inventory.EquipmentSlot;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PontBdcTest {

    /** BDC lance l'évènement pour chaque main : une seule compte, sinon un clic confirmerait sa propre confirmation. */
    @Test
    void seuleLaMainPrincipaleCompte() {
        assertTrue(PontBdc.mainRetenue(EquipmentSlot.HAND));
        assertFalse(PontBdc.mainRetenue(EquipmentSlot.OFF_HAND));
    }

    /**
     * Une pose refusée avant que le casino soit prêt dit pourquoi : il démarre, sa base ne répond pas, ou il est fermé
     * jusqu'au prochain démarrage (tables d'un autre serveur, lecture impossible), sans parler d'une base injoignable.
     */
    @Test
    void laPoseRefuseeDitPourquoiLeCasinoNEstPasPret() {
        assertEquals("sous-titres.pose-impossible", PontBdc.clePoseImpossible(SHCasino.Attente.DEMARRAGE));
        assertEquals("sous-titres.pose-impossible-sans-base", PontBdc.clePoseImpossible(SHCasino.Attente.BASE_INJOIGNABLE));
        assertEquals("sous-titres.pose-impossible-ferme", PontBdc.clePoseImpossible(SHCasino.Attente.FERME));
    }
}
