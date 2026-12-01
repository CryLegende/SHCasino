package org.Cry_Legende.sHCasino.jeux;

import java.security.SecureRandom;

/** Le tirage de production : un SecureRandom partagé, dont nextInt est sûr entre plusieurs fils. */
final class TirageSecurise implements Tirage {

    static final TirageSecurise UNIQUE = new TirageSecurise();

    private final SecureRandom hasard = new SecureRandom();

    private TirageSecurise() {
    }

    @Override
    public int entier(int borne) {
        return hasard.nextInt(borne);
    }
}
