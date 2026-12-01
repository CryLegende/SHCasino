package org.Cry_Legende.sHCasino.donnees;

import java.util.function.LongSupplier;

/**
 * Numéros pour les lignes de la base, donnés avant l'écriture : une partie, un gain dû ou une machine se référence par
 * son numéro dès sa création, sans attendre que la base en donne un.
 *
 * <p>Un numéro, c'est l'heure en millisecondes décalée de 12 bits, plus un compteur de 12 bits : 4 096 numéros au plus
 * par milliseconde. Quand le compteur est épuisé, le suivant attend la milliseconde d'après. Les numéros croissent
 * toujours strictement, même si l'horloge recule (le numéro prend alors une milliseconde d'avance sur elle), et le
 * même numéro n'est jamais donné deux fois, d'où qu'on le demande.
 */
public final class Identifiants {

    private static final int BITS_COMPTEUR = 12;
    private static final int COMPTEUR_MAX = (1 << BITS_COMPTEUR) - 1;
    private static final Identifiants PARTAGE = new Identifiants(System::currentTimeMillis);

    private final LongSupplier horloge;
    private long derniereMs;
    private int compteur;

    Identifiants(LongSupplier horloge) {
        this.horloge = horloge;
    }

    /** Le numéro suivant, sûr entre les fils. */
    public static long prochain() {
        return PARTAGE.suivant();
    }

    synchronized long suivant() {
        long ms = this.horloge.getAsLong();
        if (ms > this.derniereMs) {
            this.derniereMs = ms;
            this.compteur = 0;
        } else if (this.compteur < COMPTEUR_MAX) {
            this.compteur++;
        } else {
            // 4 096 numéros déjà donnés pour cette milliseconde : on attend la suivante
            while (ms == this.derniereMs) {
                Thread.onSpinWait();
                ms = this.horloge.getAsLong();
            }
            // horloge reculée : on ne l'attend pas, on avance d'une milliseconde de notre côté
            this.derniereMs = ms > this.derniereMs ? ms : this.derniereMs + 1;
            this.compteur = 0;
        }
        return (this.derniereMs << BITS_COMPTEUR) | this.compteur;
    }
}
