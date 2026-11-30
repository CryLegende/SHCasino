package org.Cry_Legende.sHCasino.prix;

/** Saisie de prix refusée ; la clé de messages.yml dit pourquoi au joueur. */
public final class PrixInvalide extends RuntimeException {

    private final String cleMessage;

    public PrixInvalide(String cleMessage) {
        super(cleMessage, null, false, false);
        this.cleMessage = cleMessage;
    }

    public String cleMessage() {
        return this.cleMessage;
    }
}
