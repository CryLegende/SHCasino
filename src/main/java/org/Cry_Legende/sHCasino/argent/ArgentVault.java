package org.Cry_Legende.sHCasino.argent;

import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.bukkit.OfflinePlayer;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * L'argent des joueurs par Vault : leur compte pour les mises, et le versement des gains dus. Un refus rend faux, une
 * panne de Vault remonte ; dans les deux cas rien n'a bougé. Rien ne s'exécute après l'échange avec Vault qui puisse lever :
 * l'appelant tient une exception pour « argent pas bougé » et recompterait un gain dû déjà versé.
 */
public final class ArgentVault implements PorteMonnaie, GainsDus.Versement {

    private final Economie economie;
    private final Function<UUID, OfflinePlayer> comptes;
    private final Predicate<UUID> enLigne;

    /**
     * @param comptes le compte Vault d'un joueur, en ligne ou non
     * @param enLigne vrai si le joueur est connecté au serveur en ce moment
     */
    public ArgentVault(Economie economie, Function<UUID, OfflinePlayer> comptes, Predicate<UUID> enLigne) {
        this.economie = Objects.requireNonNull(economie, "economie");
        this.comptes = Objects.requireNonNull(comptes, "comptes");
        this.enLigne = Objects.requireNonNull(enLigne, "enLigne");
    }

    @Override
    public long solde(UUID joueur) {
        return this.economie.solde(this.comptes.apply(joueur));
    }

    @Override
    public boolean retirer(UUID joueur, long centimes) {
        positif(centimes);
        return this.economie.retirer(this.comptes.apply(joueur), centimes);
    }

    /** Rien ne suit le dépôt de Vault : une exception levée ici voudrait dire « payé » et rendrait le gain dû une 2e fois. */
    @Override
    public boolean deposer(UUID joueur, long centimes) {
        positif(centimes);
        return this.economie.deposer(this.comptes.apply(joueur), centimes);
    }

    @Override
    public boolean enLigne(UUID joueur) {
        return this.enLigne.test(joueur);
    }

    /** Un montant négatif ferait l'échange inverse chez Vault : refusé avant tout échange. */
    private static void positif(long centimes) {
        if (centimes < 0) {
            throw new IllegalArgumentException("un montant ne peut pas être négatif (" + centimes + " centimes)");
        }
    }
}
