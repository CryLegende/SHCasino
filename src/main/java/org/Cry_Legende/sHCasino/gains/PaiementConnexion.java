package org.Cry_Legende.sHCasino.gains;

import org.Cry_Legende.sHCasino.Planificateur;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.UUID;
import java.util.function.BooleanSupplier;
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

    /**
     * @param pret       vrai quand le casino est prêt (caisses et gains dus chargés) ; lu au moment de payer, pas avant
     * @param gains      les gains dus ; peut rendre null tant que le casino n'est pas prêt, ce qui n'est lu qu'après {@code pret}
     * @param delaiTicks le délai entre l'arrivée du joueur et son paiement ; relu à chaque arrivée, un négatif vaut 0
     */
    public PaiementConnexion(BooleanSupplier pret, Supplier<GainsDus> gains, Planificateur planificateur, IntSupplier delaiTicks) {
        this.pret = pret;
        this.gains = gains;
        this.planificateur = planificateur;
        this.delaiTicks = delaiTicks;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void connexion(PlayerJoinEvent evenement) {
        planifier(evenement.getPlayer().getUniqueId());
    }

    /**
     * Après le délai, sur le fil du serveur : les gains dus du joueur, si le casino est prêt à ce moment-là et si le
     * joueur est encore là (GainsDus le vérifie).
     */
    void planifier(UUID joueur) {
        this.planificateur.apres(Math.max(0, this.delaiTicks.getAsInt()), () -> {
            if (!this.pret.getAsBoolean()) {
                return;
            }
            GainsDus dus = this.gains.get();
            if (dus != null) {
                dus.connexion(joueur);
            }
        });
    }
}
