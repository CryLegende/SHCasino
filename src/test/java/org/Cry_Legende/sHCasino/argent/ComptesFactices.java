package org.Cry_Legende.sHCasino.argent;

import org.Cry_Legende.sHCasino.gains.GainsDus;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Les comptes des joueurs pour les tests : la mise en sort, les gains dus y entrent, un joueur peut être hors ligne. Comme
 * {@link ArgentVault}, un montant négatif lève avant tout échange ; un refus ou une panne ne bouge jamais d'argent.
 */
public final class ComptesFactices implements PorteMonnaie, GainsDus.Versement {

    public final Map<UUID, Long> soldes = new HashMap<>();
    public final Set<UUID> horsLigne = new HashSet<>();
    public boolean refuseRetrait;
    public boolean planteRetrait;
    public boolean refuseDepot;
    public boolean planteDepot;
    public boolean planteSolde;

    @Override
    public long solde(UUID joueur) {
        if (planteSolde) {
            throw new IllegalStateException("économie en panne");
        }
        return soldes.getOrDefault(joueur, 0L);
    }

    @Override
    public boolean retirer(UUID joueur, long centimes) {
        positif(centimes);
        if (planteRetrait) {
            throw new IllegalStateException("économie en panne");
        }
        if (refuseRetrait || soldes.getOrDefault(joueur, 0L) < centimes) {
            return false;
        }
        soldes.merge(joueur, -centimes, Long::sum);
        return true;
    }

    @Override
    public boolean deposer(UUID joueur, long centimes) {
        positif(centimes);
        if (planteDepot) {
            throw new IllegalStateException("économie en panne");
        }
        if (refuseDepot) {
            return false;
        }
        soldes.merge(joueur, centimes, Long::sum);
        return true;
    }

    @Override
    public boolean enLigne(UUID joueur) {
        return !horsLigne.contains(joueur);
    }

    private static void positif(long centimes) {
        if (centimes < 0) {
            throw new IllegalArgumentException("un montant ne peut pas être négatif (" + centimes + " centimes)");
        }
    }
}
