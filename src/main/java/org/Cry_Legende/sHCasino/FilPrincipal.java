package org.Cry_Legende.sHCasino;

/**
 * Le fil du serveur, retenu au démarrage du plugin. Sur Opale, les régions du monde tournent sur d'autres fils en même
 * temps ; les stocks et les échanges ne se touchent que depuis ce fil, qui ne tourne jamais en même temps qu'elles.
 */
public final class FilPrincipal {

    private static volatile Thread fil;

    private FilPrincipal() {
    }

    static void retenir() {
        fil = Thread.currentThread();
    }

    /** Vrai sur le fil du serveur (et dans les tests, où aucun fil n'est retenu). */
    public static boolean ici() {
        Thread retenu = fil;
        return retenu == null || retenu == Thread.currentThread();
    }

    public static void verifier(String action) {
        if (!ici()) {
            throw new IllegalStateException(action + " hors du fil du serveur (" + Thread.currentThread().getName() + ")");
        }
    }
}
