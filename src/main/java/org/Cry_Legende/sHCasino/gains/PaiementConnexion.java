package org.Cry_Legende.sHCasino.gains;

import org.Cry_Legende.sHCasino.Planificateur;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.IllegalPluginAccessException;

import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Paie les gains dus d'un joueur quand il se connecte, un peu après son arrivée (le délai est dans config.yml) : ce qu'il
 * n'a pas reçu parce qu'il était parti quand sa partie s'est finie. Les joueurs déjà là au démarrage sont payés par la
 * mise en route du plugin, ceux qui arrivent ensuite par cet écouteur.
 */
public final class PaiementConnexion implements Listener {

    private final BooleanSupplier pret;
    private final Supplier<GainsDus> gains;
    private final Planificateur planificateur;
    private final IntSupplier delaiTicks;
    private final Consumer<String> avertir;

    /**
     * @param pret       vrai quand le casino est prêt (caisses et gains dus chargés) ; lu au moment de payer, pas avant
     * @param gains      les gains dus ; peut rendre null tant que le casino n'est pas prêt, ce qui n'est lu qu'après {@code pret}
     * @param delaiTicks le délai entre l'arrivée du joueur et son paiement ; relu à chaque arrivée, un négatif vaut 0
     * @param avertir    une ligne pour la console quand le paiement échoue
     */
    public PaiementConnexion(BooleanSupplier pret, Supplier<GainsDus> gains, Planificateur planificateur, IntSupplier delaiTicks,
                             Consumer<String> avertir) {
        this.pret = pret;
        this.gains = gains;
        this.planificateur = planificateur;
        this.delaiTicks = delaiTicks;
        this.avertir = avertir;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void connexion(PlayerJoinEvent evenement) {
        planifier(evenement.getPlayer().getUniqueId());
    }

    /**
     * Après le délai, sur le fil du serveur : les gains dus du joueur, si le casino est prêt à ce moment-là et si le
     * joueur est encore là (GainsDus le vérifie). Un joueur qui arrive pendant l'arrêt du plugin n'est pas planifié : ses
     * gains dus restent en base, payés à sa prochaine connexion.
     */
    void planifier(UUID joueur) {
        try {
            this.planificateur.apres(Math.max(0, this.delaiTicks.getAsInt()), () -> payer(joueur));
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête : plus rien ne se planifie, les gains dus attendent la prochaine connexion
        }
    }

    /** Un paiement qui lève ne remonte pas au planificateur : une ligne le dit, et les gains restent dus (GainsDus le garantit). */
    private void payer(UUID joueur) {
        if (!this.pret.getAsBoolean()) {
            return;
        }
        GainsDus dus = this.gains.get();
        if (dus == null) {
            return;
        }
        try {
            dus.connexion(joueur);
        } catch (RuntimeException e) {
            try {
                this.avertir.accept("gains dus de " + joueur + " pas payés à la connexion (" + e
                        + "), ils restent dus jusqu'à la prochaine connexion");
            } catch (RuntimeException ignoree) {
                // un journal qui échoue ne change rien aux gains dus
            }
        }
    }
}
