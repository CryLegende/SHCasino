package org.Cry_Legende.sHCasino.argent;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.OfflinePlayer;
import org.bukkit.Server;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Argent des échanges, par Vault (EssentialsX sur Opale), en centimes. Un solde se lit arrondi au centime inférieur :
 * on ne compte jamais plus d'argent qu'il n'y en a.
 */
public final class Economie {

    private final Economy vault;

    private Economie(Economy vault) {
        this.vault = vault;
    }

    /** Fournisseur Vault du serveur, ou une économie indisponible (tous les échanges refusés) s'il n'y en a pas. */
    public static Economie depuis(Server serveur) {
        if (serveur.getPluginManager().getPlugin("Vault") == null) {
            return new Economie(null);
        }
        RegisteredServiceProvider<Economy> fournisseur = serveur.getServicesManager().getRegistration(Economy.class);
        return new Economie(fournisseur == null ? null : fournisseur.getProvider());
    }

    /** Une économie sur ce fournisseur Vault, null pour une économie indisponible : l'entrée des tests, sans serveur. */
    static Economie pour(Economy vault) {
        return new Economie(vault);
    }

    public boolean disponible() {
        return this.vault != null;
    }

    public long solde(OfflinePlayer joueur) {
        return this.vault == null ? 0 : versCentimes(this.vault.getBalance(joueur));
    }

    /**
     * Prend {@code centimes} au joueur. Vrai quand Vault répond {@code SUCCESS} ; faux sans appeler Vault quand il n'y a pas
     * d'économie ou que le solde ne suffit pas, et faux pour toute autre réponse (refus, non géré, réponse absente ou sans
     * type), sans jamais lever pour une réponse mal formée. Une panne du fournisseur (exception) remonte telle quelle.
     */
    public boolean retirer(OfflinePlayer joueur, long centimes) {
        if (centimes == 0) {
            return true;
        }
        if (this.vault == null || solde(joueur) < centimes) {
            return false;
        }
        return reussi(this.vault.withdrawPlayer(joueur, versMontant(centimes)));
    }

    /**
     * Ajoute {@code centimes} au joueur. Vrai quand Vault répond {@code SUCCESS} ; faux sans appeler Vault quand il n'y a
     * pas d'économie, et faux pour toute autre réponse (refus, non géré, réponse absente ou sans type), sans jamais lever
     * pour une réponse mal formée. Une panne du fournisseur (exception) remonte telle quelle.
     */
    public boolean deposer(OfflinePlayer joueur, long centimes) {
        if (centimes == 0) {
            return true;
        }
        if (this.vault == null) {
            return false;
        }
        return reussi(this.vault.depositPlayer(joueur, versMontant(centimes)));
    }

    /**
     * Seul le type de la réponse compte : {@code SUCCESS} veut dire « fait », même si le montant qu'elle annonce est plus
     * petit que celui demandé (un fournisseur qui arrondit). Le compter comme refusé referait le versement d'un gain dû
     * déjà parti, donc le paierait deux fois. Pas de {@code transactionSuccess()} : il lève sur une réponse sans type.
     */
    private static boolean reussi(EconomyResponse reponse) {
        return reponse != null && reponse.type == EconomyResponse.ResponseType.SUCCESS;
    }

    static double versMontant(long centimes) {
        return BigDecimal.valueOf(centimes).movePointLeft(2).doubleValue();
    }

    static long versCentimes(double montant) {
        if (!(montant > 0)) {
            return 0;
        }
        return BigDecimal.valueOf(montant).setScale(2, RoundingMode.DOWN).movePointRight(2).longValueExact();
    }
}
