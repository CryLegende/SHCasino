package org.Cry_Legende.sHCasino.argent;

import org.Cry_Legende.sHCasino.gains.GainsDus;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Les comptes des joueurs pour les tests : la mise en sort, les gains dus y entrent, un joueur peut être hors ligne. */
public final class ComptesFactices implements PorteMonnaie, GainsDus.Versement {

    public final Map<UUID, Long> soldes = new HashMap<>();
    public final Set<UUID> horsLigne = new HashSet<>();
    public boolean refuseRetrait;
    public boolean planteRetrait;

    @Override
    public long solde(UUID joueur) {
        return soldes.getOrDefault(joueur, 0L);
    }

    @Override
    public boolean retirer(UUID joueur, long centimes) {
        if (planteRetrait) {
            throw new IllegalStateException("économie en panne");
        }
        if (refuseRetrait || solde(joueur) < centimes) {
            return false;
        }
        soldes.merge(joueur, -centimes, Long::sum);
        return true;
    }

    @Override
    public boolean deposer(UUID joueur, long centimes) {
        soldes.merge(joueur, centimes, Long::sum);
        return true;
    }

    @Override
    public boolean enLigne(UUID joueur) {
        return !horsLigne.contains(joueur);
    }
}
