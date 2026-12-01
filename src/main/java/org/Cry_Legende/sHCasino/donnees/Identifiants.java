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
 *
 * <p>Au démarrage, {@link #auDessusDe} part du plus grand numéro déjà en base : après un redémarrage, même avec une
 * horloge revenue en arrière, aucun numéro déjà écrit n'est redonné. Un seul serveur écrit dans un jeu de tables
 * ({@link VerrouTables}), il n'y a donc personne d'autre pour en donner.
 */
public final class Identifiants {

    private static final int BITS_COMPTEUR = 12;
    private static final int COMPTEUR_MAX = (1 << BITS_COMPTEUR) - 1;
    /** La plus grande milliseconde qui donne encore un numéro positif. */
    private static final long MS_MAX = Long.MAX_VALUE >>> BITS_COMPTEUR;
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

    /**
     * Les numéros donnés ensuite sont tous plus grands que {@code numero} (le plus grand lu en base au démarrage) : ils
     * partent de la milliseconde d'après la sienne, ou de l'heure si elle est déjà plus loin.
     *
     * @throws IllegalStateException si {@code numero} est si grand qu'il ne reste aucun numéro au-dessus
     */
    public static void auDessusDe(long numero) {
        PARTAGE.plancher(numero);
    }

    synchronized void plancher(long numero) {
        if (numero < 0) {
            return;
        }
        long ms = numero >>> BITS_COMPTEUR;
        if (ms >= MS_MAX) {
            throw new IllegalStateException("numéro " + numero + " lu en base, trop grand : plus aucun numéro libre au-dessus");
        }
        if (ms >= this.derniereMs) {
            // compteur épuisé sur cette milliseconde : le prochain numéro prend la suivante
            this.derniereMs = ms;
            this.compteur = COMPTEUR_MAX;
        }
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
