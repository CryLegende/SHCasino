package org.Cry_Legende.sHCasino.menus;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Un bouton de menu ne réagit pas deux fois à un double clic : le même bouton recliqué en moins de {@code ecartMs} ne compte
 * pas, deux boutons différents comptent tous les deux. Retient le dernier clic de chaque joueur, jusqu'à son départ
 * ({@link #oublier}) : une ligne par joueur qui a cliqué un menu, pas une de plus.
 */
final class GardeDoubleClic {

    private record Clic(int caseMenu, long quand) {
    }

    private final long ecartMs;
    private final Map<UUID, Clic> derniers = new ConcurrentHashMap<>();

    GardeDoubleClic(long ecartMs) {
        this.ecartMs = ecartMs;
    }

    /**
     * Note ce clic comme le dernier du joueur. Faux quand c'est le même bouton que son clic précédent et qu'il vient moins de
     * {@code ecartMs} après lui : un double clic, qui ne doit rien déclencher.
     */
    boolean laisserPasser(UUID joueur, int caseMenu, long maintenantMs) {
        Clic precedent = this.derniers.put(joueur, new Clic(caseMenu, maintenantMs));
        return precedent == null || precedent.caseMenu() != caseMenu || maintenantMs - precedent.quand() >= this.ecartMs;
    }

    /** Le joueur s'en va : son dernier clic ne sert plus. */
    void oublier(UUID joueur) {
        this.derniers.remove(joueur);
    }

    /** Le nombre de joueurs dont un dernier clic est retenu. */
    int suivis() {
        return this.derniers.size();
    }
}
