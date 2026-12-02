package org.Cry_Legende.sHCasino.boutique;

import org.bukkit.Material;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Seuls les éclats d'écho simples comptent et se prennent : jamais un éclat renommé, décrit ou marqué. */
class EclatsTest {

    static final class Pile implements Eclats.Pile {
        final Material type;
        final boolean simple;
        int nombre;

        Pile(Material type, boolean simple, int nombre) {
            this.type = type;
            this.simple = simple;
            this.nombre = nombre;
        }

        @Override public Material type() { return type; }
        @Override public boolean simple() { return simple; }
        @Override public int nombre() { return nombre; }
        @Override public void nombre(int nombre) { this.nombre = nombre; }
    }

    static Pile eclats(int n) {
        return new Pile(Material.ECHO_SHARD, true, n);
    }

    static Pile eclatsRenommes(int n) {
        return new Pile(Material.ECHO_SHARD, false, n);
    }

    @Test void seulsLesEclatsSimplesSontComptesToutesPilesEnsemble() {
        List<Pile> sac = List.of(eclats(2), eclatsRenommes(10), new Pile(Material.DIAMOND, true, 30), eclats(5), eclats(0));
        assertEquals(7, Eclats.compter(sac, Material.ECHO_SHARD));
        assertEquals(30, Eclats.compter(sac, Material.DIAMOND));
        assertEquals(0, Eclats.compter(List.of(), Material.ECHO_SHARD));
    }

    @Test void unEclatRenommeOuDecritNeComptePasMemeSiLeSacNenAQuuneSorte() {
        assertEquals(0, Eclats.compter(List.of(eclatsRenommes(64)), Material.ECHO_SHARD));
    }

    @Test void prendreDesEclatsLesPrendPileApresPileEtLaisseLesAutresIntacts() {
        Pile premiere = eclats(2);
        Pile renommee = eclatsRenommes(10);
        Pile diamants = new Pile(Material.DIAMOND, true, 30);
        Pile derniere = eclats(5);
        List<Pile> sac = new ArrayList<>(List.of(premiere, renommee, diamants, derniere));
        assertTrue(Eclats.retirer(sac, Material.ECHO_SHARD, 3));
        assertEquals(0, premiere.nombre);
        assertEquals(4, derniere.nombre);
        assertEquals(10, renommee.nombre, "un éclat renommé n'est jamais pris");
        assertEquals(30, diamants.nombre);
        assertEquals(4, Eclats.compter(sac, Material.ECHO_SHARD));
    }

    @Test void pasAssezDEclatsSimplesNeTouchePasAuSac() {
        Pile a = eclats(2);
        Pile renommes = eclatsRenommes(50);
        assertFalse(Eclats.retirer(List.of(a, renommes), Material.ECHO_SHARD, 3));
        assertEquals(2, a.nombre);
        assertEquals(50, renommes.nombre);
    }

    @Test void prendreExactementCeQuIlFautVideLaPileSansRienDeTrop() {
        Pile a = eclats(3);
        assertTrue(Eclats.retirer(List.of(a), Material.ECHO_SHARD, 3));
        assertEquals(0, a.nombre);
        assertTrue(Eclats.retirer(List.of(a), Material.ECHO_SHARD, 0));
        assertTrue(Eclats.retirer(List.of(a), Material.ECHO_SHARD, -4));
        assertFalse(Eclats.retirer(List.of(a), Material.ECHO_SHARD, 1));
    }
}
