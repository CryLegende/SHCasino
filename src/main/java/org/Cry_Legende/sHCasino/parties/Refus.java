package org.Cry_Legende.sHCasino.parties;

import java.util.Locale;

/**
 * Pourquoi un clic sur une machine ne lance pas de partie. Chaque raison a son texte dans messages.yml (section
 * {@code refus}), montré sous le viseur ; {@link #MAINTENU}, {@link #CADENCE} et {@link #BILLES_MAX} ne montrent rien
 * (voir {@link #muet()}).
 */
public enum Refus {
    /** L'écriture en base ne suit pas : casino pas prêt, écriture en échec ou en retard, verrou des tables perdu. */
    BASE,
    /** Le jeu de la machine n'a pas de moteur, ou son profil ne se trouve plus. */
    INDISPONIBLE,
    /** Le joueur n'a pas la permission de jouer. */
    PERMISSION,
    /** Le joueur n'a pas encore assez de temps de jeu. */
    PORTE,
    /** Un membre de l'île ne joue pas contre la caisse de sa propre île. */
    MEMBRE,
    /** La machine tourne pour un autre joueur. */
    OCCUPEE,
    /** Le joueur a déjà une partie en cours, sur cette machine ou une autre. */
    TOUR_EN_COURS,
    /** Premier clic : il faut recliquer pour miser. */
    A_CONFIRMER,
    /** Le joueur n'a pas de quoi payer la mise, ou l'économie a refusé de la prendre. */
    SOLDE,
    /** La caisse de l'île ne couvre pas le plus gros gain possible. */
    CAISSE,
    /** Roulette : le joueur a déjà posé sur cette manche tous les jetons permis (roulette.jetons-max-par-joueur). */
    JETONS_MAX,
    /** Roulette : « Rien ne va plus », la bille tourne ou le numéro sorti se montre ; les mises reprennent à la manche suivante. */
    MISES_FERMEES,
    /** Pile ou Face : le joueur a déjà un duel ouvert ou une pièce en l'air, ici ou sur une autre table, ou veut relever le sien. */
    DUEL_EN_COURS,
    /** Pile ou Face : le duel qu'il a vu n'est plus ouvert (pris, expiré, annulé) ou un autre s'est ouvert entre-temps. */
    DUEL_PRIS,
    /** Pile ou Face : le propriétaire vient d'éteindre cette mise. */
    MISE_RETIREE,
    /** Le staff a coupé toutes les parties du serveur (/shcasino pause) ; celles en cours se terminent. */
    PAUSE,
    /**
     * Le clic vient d'un clic droit maintenu (le jeu répète le clic tout seul tant que le bouton est enfoncé) : il ne
     * compte pas, et rien n'est montré, ni texte ni son.
     */
    MAINTENU,
    /**
     * Cascade : un clic maintenu qui vient moins de {@code cascade.rafale.intervalle-ticks} après la dernière bille lâchée. Rien
     * n'est montré : la bille suivante part au prochain clic que le jeu répète.
     */
    CADENCE,
    /** Cascade : {@code cascade.rafale.billes-max} billes roulent déjà sur la machine. Rien n'est montré, le clic est ignoré. */
    BILLES_MAX;

    /** Clé de messages.yml du texte montré sous le viseur. */
    public String cle() {
        return "refus." + name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** Vrai quand le refus ne se montre pas du tout au joueur (ni texte, ni son) : le clic est simplement ignoré. */
    public boolean muet() {
        return this == MAINTENU || this == CADENCE || this == BILLES_MAX;
    }
}
