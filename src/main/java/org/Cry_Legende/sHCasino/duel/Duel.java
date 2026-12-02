package org.Cry_Legende.sHCasino.duel;

import org.Cry_Legende.sHCasino.machines.Machine;

import java.util.Locale;
import java.util.UUID;

/**
 * Le duel d'une table de Pile ou Face. Lu par les menus, l'étiquette et le rendu ; changé par {@link Duels} seulement, sur
 * le fil du serveur.
 */
public final class Duel {

    /** Au repos, en attente d'un adversaire, la pièce en l'air, le résultat affiché. */
    public enum Phase { REPOS, OUVERT, LANCER, RESULTAT }

    /** Les deux côtés de la pièce. */
    public enum Cote {
        PILE, FACE;

        public Cote autre() {
            return this == PILE ? FACE : PILE;
        }

        /** « pile » ou « face » : le mot écrit dans casino_parties.resultat et la clé de noms.cotes. */
        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Cote de(String id) {
            if (id != null) {
                for (Cote cote : values()) {
                    if (cote.id().equals(id)) {
                        return cote;
                    }
                }
            }
            throw new IllegalArgumentException("le côté « " + id + " » n'existe pas (pile, face)");
        }
    }

    private final Machine table;
    private Phase phase = Phase.REPOS;
    private long numero;
    private UUID challenger;
    private String nomChallenger;
    private Cote cote;
    private long mise;
    private int commission;
    private Duels.Regles regles;
    private long tenu;
    private int secondes;
    private UUID adversaire;
    private String nomAdversaire;
    private Duels.Reglement reglement;
    private Cote repos;
    private int dureeLancerTicks;
    private boolean retiree;

    Duel(Machine table, Cote repos) {
        this.table = table;
        this.repos = repos;
    }

    public Machine table() {
        return this.table;
    }

    public Phase phase() {
        return this.phase;
    }

    /** Grandit à chaque ouverture et à chaque retour au repos : une étape planifiée ou un menu qui tient un autre numéro ne fait rien. */
    public long numero() {
        return this.numero;
    }

    /** À partir de OUVERT : qui l'a ouvert (null au repos). */
    public UUID challenger() {
        return this.challenger;
    }

    public String nomChallenger() {
        return this.nomChallenger;
    }

    /** Son côté. */
    public Cote cote() {
        return this.cote;
    }

    /** La mise, en centimes, figée à l'ouverture. */
    public long mise() {
        return this.mise;
    }

    /** La commission en pourcent, figée à l'ouverture. */
    public int commission() {
        return this.commission;
    }

    /** OUVERT : les secondes avant l'expiration ; 0 sinon. */
    public int secondesRestantes() {
        return this.phase == Phase.OUVERT ? this.secondes : 0;
    }

    /** Le temps d'attente entier que le duel a pris à son ouverture, en secondes ; 0 au repos. */
    public int attenteTotale() {
        return this.regles == null ? 0 : this.regles.attenteSecondes();
    }

    /** LANCER et RESULTAT : qui a relevé le défi. */
    public UUID adversaire() {
        return this.adversaire;
    }

    public String nomAdversaire() {
        return this.nomAdversaire;
    }

    /** LANCER et RESULTAT : le tirage réglé ; null sinon. */
    public Duels.Reglement reglement() {
        return this.reglement;
    }

    /** Le côté que montre la pièce au repos : le dernier tiré (en mémoire seulement), le dessus du modèle après un redémarrage. */
    public Cote repos() {
        return this.repos;
    }

    /** Ticks de l'acceptation à l'atterrissage. */
    public int dureeLancerTicks() {
        return this.dureeLancerTicks;
    }

    // --- Duels seulement ---------------------------------------------------------------------------------------------

    void ouvrir(UUID challenger, String nom, Cote cote, long mise, int commission, Duels.Regles regles, long tenu) {
        this.numero++;
        this.phase = Phase.OUVERT;
        this.challenger = challenger;
        this.nomChallenger = nom;
        this.cote = cote;
        this.mise = mise;
        this.commission = commission;
        this.regles = regles;
        this.tenu = tenu;
        this.secondes = regles.attenteSecondes();
    }

    Duels.Regles regles() {
        return this.regles;
    }

    long tenu() {
        return this.tenu;
    }

    /** Une seconde de moins ; ce qui reste. */
    int decompter() {
        return --this.secondes;
    }

    void lancer(UUID adversaire, String nom, Duels.Reglement reglement, int dureeLancerTicks) {
        this.phase = Phase.LANCER;
        this.adversaire = adversaire;
        this.nomAdversaire = nom;
        this.reglement = reglement;
        this.dureeLancerTicks = dureeLancerTicks;
    }

    void atterrir() {
        this.phase = Phase.RESULTAT;
        this.repos = this.reglement.sortie();
    }

    /** Retour au repos : tout s'efface sauf le côté de la pièce ; le numéro grandit. */
    void reposer() {
        this.phase = Phase.REPOS;
        this.numero++;
        this.challenger = null;
        this.nomChallenger = null;
        this.cote = null;
        this.mise = 0;
        this.commission = 0;
        this.regles = null;
        this.tenu = 0;
        this.secondes = 0;
        this.adversaire = null;
        this.nomAdversaire = null;
        this.reglement = null;
        this.dureeLancerTicks = 0;
    }

    void marquerRetiree() {
        this.retiree = true;
    }

    boolean retiree() {
        return this.retiree;
    }
}
