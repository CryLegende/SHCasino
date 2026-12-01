package org.Cry_Legende.sHCasino.argent;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.Cry_Legende.sHCasino.FilPrincipal;
import org.bukkit.OfflinePlayer;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArgentVaultTest {

    static final UUID J = new UUID(2, 1);

    /** Vault factice : un seul compte, chaque appel noté. */
    static final class Banque implements InvocationHandler {
        double solde;
        EconomyResponse.ResponseType reponse = EconomyResponse.ResponseType.SUCCESS;
        boolean plante;
        /** Vrai : Vault rend une réponse absente (null). */
        boolean sansReponse;
        /** Si positif ou nul : le montant que la réponse annonce, à la place de celui demandé. */
        double montantAnnonce = -1;
        final List<String> appels = new ArrayList<>();

        @Override
        public Object invoke(Object proxy, Method m, Object[] a) {
            appels.add(m.getName());
            switch (m.getName()) {
                case "getBalance":
                    return solde;
                case "withdrawPlayer": {
                    if (plante) {
                        throw new IllegalStateException("panne");
                    }
                    double v = (double) a[1];
                    if (reponse == EconomyResponse.ResponseType.SUCCESS) {
                        solde -= v;
                    }
                    return sansReponse ? null : new EconomyResponse(montantAnnonce >= 0 ? montantAnnonce : v, solde, reponse, "");
                }
                case "depositPlayer": {
                    if (plante) {
                        throw new IllegalStateException("panne");
                    }
                    double v = (double) a[1];
                    if (reponse == EconomyResponse.ResponseType.SUCCESS) {
                        solde += v;
                    }
                    return sansReponse ? null : new EconomyResponse(montantAnnonce >= 0 ? montantAnnonce : v, solde, reponse, "");
                }
                default:
                    throw new UnsupportedOperationException(m.getName());
            }
        }
    }

    final Banque banque = new Banque();
    final Set<UUID> enLigne = new HashSet<>();

    ArgentVault argent(boolean avecEconomie) {
        Economy vault = (Economy) Proxy.newProxyInstance(Economy.class.getClassLoader(), new Class<?>[]{Economy.class}, banque);
        OfflinePlayer compte = (OfflinePlayer) Proxy.newProxyInstance(OfflinePlayer.class.getClassLoader(),
                new Class<?>[]{OfflinePlayer.class}, (p, m, a) -> m.getName().equals("getUniqueId") ? J : null);
        return new ArgentVault(Economie.pour(avecEconomie ? vault : null), id -> compte, enLigne::contains);
    }

    @Test
    void depotReussi() {
        assertTrue(argent(true).deposer(J, 123_456));
        assertEquals(1234.56, banque.solde, 1e-9);
    }

    @Test
    void depotRefuseParVaultRendFauxSansArgent() {
        banque.reponse = EconomyResponse.ResponseType.FAILURE;
        assertFalse(argent(true).deposer(J, 100));
        assertEquals(0, banque.solde, 1e-9);
    }

    @Test
    void sansEconomieToutEstRefuse() {
        ArgentVault a = argent(false);
        assertFalse(a.deposer(J, 100));
        assertFalse(a.retirer(J, 100));
        assertEquals(0, a.solde(J));
        assertTrue(banque.appels.isEmpty());
    }

    @Test
    void retraitAuDelaDuSoldeNAppellePasVault() {
        banque.solde = 10.0;
        assertFalse(argent(true).retirer(J, 1_500));
        assertFalse(banque.appels.contains("withdrawPlayer"));
        assertTrue(argent(true).retirer(J, 1_000));
        assertEquals(0, banque.solde, 1e-9);
    }

    @Test
    void retraitRefuseParVaultRendFauxSansArgent() {
        banque.solde = 10.0;
        banque.reponse = EconomyResponse.ResponseType.FAILURE;
        assertFalse(argent(true).retirer(J, 500));
        assertEquals(10.0, banque.solde, 1e-9);
    }

    @Test
    void leSoldeSeLitEnCentimesArrondiAuCentimeInferieur() {
        banque.solde = 12.349;
        assertEquals(1_234, argent(true).solde(J));
    }

    /** Une panne de Vault remonte : c'est le contrat « exception = aucun argent n'a bougé » de PorteMonnaie. */
    @Test
    void unePanneDeVaultRemonteSansArgentBouge() {
        banque.solde = 10.0;
        banque.plante = true;
        assertThrows(IllegalStateException.class, () -> argent(true).retirer(J, 500));
        assertEquals(10.0, banque.solde, 1e-9);
    }

    @Test
    void unePanneAuDepotRemonteSansArgentBouge() {
        banque.plante = true;
        assertThrows(IllegalStateException.class, () -> argent(true).deposer(J, 500));
        assertEquals(0, banque.solde, 1e-9);
    }

    /** Un montant négatif ferait l'échange inverse chez Vault : il est refusé avant d'y toucher. */
    @Test
    void unMontantNegatifEstRefuseAvantToutEchange() {
        banque.solde = 10.0;
        ArgentVault a = argent(true);
        assertThrows(IllegalArgumentException.class, () -> a.retirer(J, -500));
        assertThrows(IllegalArgumentException.class, () -> a.deposer(J, -500));
        assertTrue(banque.appels.isEmpty());
        assertEquals(10.0, banque.solde, 1e-9);
    }

    @Test
    void enLigneSuitLeServeur() {
        ArgentVault a = argent(true);
        assertFalse(a.enLigne(J));
        enLigne.add(J);
        assertTrue(a.enLigne(J));
    }

    /**
     * Seul le type de la réponse compte : SUCCESS veut dire fait, même si la réponse annonce un montant plus petit que
     * celui demandé. Le compter comme refusé remettrait dû un gain déjà versé, qui serait payé deux fois.
     */
    @Test
    void unSuccesQuiAnnonceUnMontantPlusPetitCompteCommeFait() {
        banque.solde = 10.0;
        banque.montantAnnonce = 0.5;
        ArgentVault a = argent(true);
        assertTrue(a.deposer(J, 300));
        assertTrue(a.retirer(J, 300));
    }

    /** Une réponse sans type (fournisseur mal écrit) ne lève pas : c'est un refus. */
    @Test
    void uneReponseSansTypeEstUnRefusSansLever() {
        banque.solde = 10.0;
        banque.reponse = null;
        ArgentVault a = argent(true);
        assertFalse(a.deposer(J, 300));
        assertFalse(a.retirer(J, 300));
        assertEquals(10.0, banque.solde, 1e-9);
    }

    @Test
    void uneReponseAbsenteEstUnRefus() {
        banque.solde = 10.0;
        banque.reponse = EconomyResponse.ResponseType.FAILURE;
        banque.sansReponse = true;
        ArgentVault a = argent(true);
        assertFalse(a.deposer(J, 300));
        assertFalse(a.retirer(J, 300));
    }

    @Test
    void unNonGereEstUnRefus() {
        banque.reponse = EconomyResponse.ResponseType.NOT_IMPLEMENTED;
        assertFalse(argent(true).deposer(J, 300));
        assertEquals(0, banque.solde, 1e-9);
    }

    /** Hors du fil du serveur, rien n'est échangé : la vérification passe avant tout appel à Vault. */
    @Test
    void horsDuFilDuServeurVaultNEstPasAppele() throws Exception {
        Field retenu = FilPrincipal.class.getDeclaredField("fil");
        retenu.setAccessible(true);
        banque.solde = 10.0;
        ArgentVault a = argent(true);
        retenu.set(null, new Thread(() -> { }));
        try {
            assertThrows(IllegalStateException.class, () -> a.retirer(J, 300));
            assertThrows(IllegalStateException.class, () -> a.deposer(J, 300));
        } finally {
            retenu.set(null, null);
        }
        assertTrue(banque.appels.isEmpty(), banque.appels.toString());
        assertEquals(10.0, banque.solde, 1e-9);
    }
}
