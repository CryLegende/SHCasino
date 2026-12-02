package org.Cry_Legende.sHCasino.commandes;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SousCommandeTest {

    private static List<String> noms(List<SousCommande> l) {
        return l.stream().map(SousCommande::nom).toList();
    }

    @Test
    void chaqueSousCommandeALaPermissionDeSonNomEtLaCommandeNaPasDAide() {
        assertEquals(List.of("reload", "info", "cashbox", "close", "pause", "resume", "fete", "accueil"), noms(List.of(SousCommande.values())));
        for (SousCommande s : SousCommande.values()) {
            assertEquals("shcasino.admin." + s.nom(), s.permission());
        }
        assertNull(SousCommande.depuis("help"));
        assertEquals(SousCommande.CASHBOX, SousCommande.depuis("CashBox"));
    }

    @Test
    void laLigneDEmploiEtLaCompletionNeMontrentQueCeQueLOnPeut() {
        Set<String> droits = Set.of("shcasino.admin.info", "shcasino.admin.pause");
        assertEquals(List.of("info", "pause"), noms(SousCommande.permises(droits::contains)));
        assertEquals("info|pause", SousCommande.liste(SousCommande.permises(droits::contains)));
        assertEquals(List.of("info", "pause"), SousCommande.completer(droits::contains, new String[]{""}, List.of()));
        assertEquals(List.of("pause"), SousCommande.completer(droits::contains, new String[]{"PA"}, List.of()));
        assertEquals(List.of(), SousCommande.completer(s -> false, new String[]{""}, List.of()));
    }

    @Test
    void cashboxCompleteLesJoueursPuisLesDeuxGestes() {
        List<String> joueurs = List.of("Nina", "Noa", "Luc");
        assertEquals(List.of("Nina", "Noa"), SousCommande.completer(s -> true, new String[]{"cashbox", "N"}, joueurs));
        assertEquals(List.of("add", "remove"), SousCommande.completer(s -> true, new String[]{"cashbox", "Nina", ""}, joueurs));
        assertEquals(List.of("remove"), SousCommande.completer(s -> true, new String[]{"cashbox", "Nina", "re"}, joueurs));
        assertEquals(List.of(), SousCommande.completer(s -> true, new String[]{"cashbox", "Nina", "add", ""}, joueurs));
        // sans la permission de cashbox, ses mots ne se proposent pas
        assertEquals(List.of(), SousCommande.completer(s -> !s.endsWith("cashbox"), new String[]{"cashbox", "N"}, joueurs));
        assertEquals(List.of(), SousCommande.completer(s -> true, new String[]{"info", "N"}, joueurs));
    }

    @Test
    void accueilCompleteLesJoueursSeulementAvecSaPermission() {
        List<String> joueurs = List.of("Nina", "Noa", "Luc");
        assertEquals(List.of("Nina", "Noa"), SousCommande.completer(s -> true, new String[]{"accueil", "N"}, joueurs));
        assertEquals(List.of(), SousCommande.completer(s -> true, new String[]{"accueil", "Nina", ""}, joueurs));
        assertEquals(List.of(), SousCommande.completer(s -> !s.endsWith("accueil"), new String[]{"accueil", "N"}, joueurs));
    }
}
