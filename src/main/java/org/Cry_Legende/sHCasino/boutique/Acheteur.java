package org.Cry_Legende.sHCasino.boutique;

import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

/**
 * Le joueur qui achète, tel que la boutique le voit : son île, son droit sur le casino de cette île, ses points de métier et son
 * inventaire. Une interface pour que la boutique se vérifie sans serveur ; {@code AcheteurBukkit} la remplit dans le jeu. Ne
 * sert que sur le fil du serveur.
 */
public interface Acheteur {

    UUID id();

    /** Son nom de joueur, celui que les commandes de la console reçoivent. */
    String nom();

    /** L'île du joueur ; vide quand il n'en a pas. */
    Optional<UUID> ile();

    /** Vrai quand le joueur gère le casino de cette île : il en est le chef, ou il a le droit d'île « Gérer le casino ». */
    boolean gereLeCasino(UUID ile);

    /** Ses points de métier ; vide quand ils ne se lisent pas (PlaceholderAPI ou son placeholder absent). */
    OptionalLong points();

    /** Ses éclats d'écho simples (voir {@link Eclats}). */
    int eclats();

    /** Vrai quand son inventaire a au moins une case libre pour recevoir la décoration. */
    boolean placeLibre();

    /** Prend exactement ce nombre d'éclats simples, ou rien : faux quand il n'y en a pas assez. */
    boolean retirerEclats(int nombre);

    /** Rend ces éclats (un achat qui n'a pas abouti) ; ce qui ne tient pas dans l'inventaire tombe à ses pieds. */
    void rendreEclats(int nombre);
}
