package org.Cry_Legende.sHCasino.ile;

import com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI;
import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.IslandPrivilege;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Logger;

/**
 * Les îles vues par le casino : l'île d'un lieu, ce qu'un joueur y est (chef, membre qui gère le casino, simple membre,
 * visiteur), et qui s'y trouve. Le droit d'île « Gérer le casino » se nomme {@value #PRIVILEGE} dans SuperiorSkyblock2 ; le chef l'a toujours,
 * un membre l'a quand le menu des permissions de l'île le lui donne. Sans SuperiorSkyblock2 il n'y a pas d'île : toute
 * réponse est vide et les décorations du casino restent des décorations. Ne sert que sur le fil du serveur.
 */
public final class AccesIle {

    /** Nom du droit d'île enregistré auprès de SuperiorSkyblock2. */
    public static final String PRIVILEGE = "CASINO";

    /** Une île : son numéro et son chef (absent quand l'île n'en a pas). */
    public record Ile(UUID id, UUID chef) {
    }

    private final boolean superiorSkyblock;
    private final Consumer<String> avertir;

    /**
     * @param avertir reçoit une ligne pour la console quand le droit CASINO est inconnu de SuperiorSkyblock2 (une fois)
     */
    public AccesIle(Server serveur, Consumer<String> avertir) {
        this.superiorSkyblock = serveur.getPluginManager().isPluginEnabled("SuperiorSkyblock2");
        this.avertir = Objects.requireNonNull(avertir, "avertir");
    }

    /**
     * Enregistre le droit CASINO auprès de SuperiorSkyblock2, à faire dans {@code onLoad} : le plugin lit les droits de ses
     * îles à son démarrage et doit déjà connaître celui-ci. Un droit déjà enregistré (chargement à chaud) n'est pas une
     * erreur. Rend faux, sans erreur, quand SuperiorSkyblock2 n'est pas là.
     */
    public static boolean enregistrerPrivilege(Logger log) {
        try {
            Ssb.enregistrer();
            log.info("Droit d'île CASINO enregistré auprès de SuperiorSkyblock2.");
            return true;
        } catch (NoClassDefFoundError absent) {
            log.info("SuperiorSkyblock2 n'est pas là, les décorations du casino restent de simples décorations.");
            return false;
        }
    }

    /** Vrai quand SuperiorSkyblock2 est là : sinon aucune île, aucune machine. */
    public boolean disponible() {
        return this.superiorSkyblock;
    }

    /** L'île de ce lieu, le spawn exclu ; vide hors d'une île. */
    public Optional<Ile> ileA(Location lieu) {
        return this.superiorSkyblock ? Ssb.ileA(lieu) : Optional.empty();
    }

    /**
     * Ce que ce joueur est pour cette île ; vide quand l'île n'existe plus. Le chef gère toujours ; un membre gère s'il a le
     * droit CASINO, sinon il n'est que membre ; un coop, un visiteur et tout autre joueur sont des visiteurs.
     */
    public Optional<Role> role(Player joueur, UUID ile) {
        return this.superiorSkyblock ? Ssb.role(joueur, ile, this.avertir) : Optional.empty();
    }

    /**
     * Les joueurs en ligne sur cette île (SuperiorSkyblock2 suit qui y entre et qui en sort) ; vide sans SuperiorSkyblock2 ou
     * quand l'île n'existe plus.
     */
    public List<UUID> joueursDans(UUID ile) {
        return this.superiorSkyblock ? Ssb.joueursDans(ile) : List.of();
    }

    /** L'île de ce joueur (même hors ligne) ; vide sans SuperiorSkyblock2 ou quand il n'en a pas. */
    public Optional<Ile> ileDe(UUID joueur) {
        return this.superiorSkyblock ? Ssb.ileDe(joueur) : Optional.empty();
    }

    /** Le chef que cette île a maintenant ; vide sans SuperiorSkyblock2, quand l'île n'existe plus ou quand elle n'a pas de chef. */
    public Optional<UUID> chefDe(UUID ile) {
        return this.superiorSkyblock ? Ssb.chefDe(ile) : Optional.empty();
    }

    /**
     * Vrai quand SuperiorSkyblock2 connaît cette île. Faux aussi bien pour une île supprimée que pour un SuperiorSkyblock2
     * qui n'a pas fini de charger : à n'employer qu'avec {@link #ilesConnues()}.
     */
    public boolean ileExiste(UUID ile) {
        return this.superiorSkyblock && Ssb.existe(ile);
    }

    /** Le nombre d'îles que SuperiorSkyblock2 a chargées (0 sans lui, ou tant qu'il charge). */
    public int ilesConnues() {
        return this.superiorSkyblock ? Ssb.nombre() : 0;
    }

    /**
     * La banque de l'île vue par ce joueur, pour le guichet de la caisse : sortir de l'argent demande son droit de retrait de
     * banque (WITHDRAW_MONEY), en mettre son droit de dépôt (DEPOSIT_MONEY) et la place sous le plafond de la banque. Les
     * virements passent par les opérations d'administration de la banque (rien ne passe par le porte-monnaie du joueur) et se
     * lisent dans son historique au nom du joueur. Fil du serveur.
     */
    public org.Cry_Legende.sHCasino.caisse.Guichet.Banque banque(Player joueur, UUID ile) {
        if (!this.superiorSkyblock) {
            return new org.Cry_Legende.sHCasino.caisse.Guichet.Banque() {
                public org.Cry_Legende.sHCasino.caisse.Guichet.Echec retirer(long montant) {
                    return org.Cry_Legende.sHCasino.caisse.Guichet.Echec.BANQUE_INDISPONIBLE;
                }

                public org.Cry_Legende.sHCasino.caisse.Guichet.Echec peutRecevoir(long montant) {
                    return org.Cry_Legende.sHCasino.caisse.Guichet.Echec.BANQUE_INDISPONIBLE;
                }

                public org.Cry_Legende.sHCasino.caisse.Guichet.Echec deposer(long montant) {
                    return org.Cry_Legende.sHCasino.caisse.Guichet.Echec.BANQUE_INDISPONIBLE;
                }
            };
        }
        return Ssb.banque(joueur, ile);
    }

    /** Le solde de la banque de l'île, en centimes ; vide sans SuperiorSkyblock2 ou quand l'île n'existe plus. */
    public java.util.OptionalLong soldeBanque(UUID ile) {
        return this.superiorSkyblock ? Ssb.soldeBanque(ile) : java.util.OptionalLong.empty();
    }

    /** Appels à SuperiorSkyblock2, dans une classe à part chargée seulement quand le plugin est là. */
    private static final class Ssb {

        private static volatile IslandPrivilege casino;
        private static volatile boolean signale;

        static void enregistrer() {
            try {
                IslandPrivilege.register(PRIVILEGE);
            } catch (IllegalArgumentException | IllegalStateException deja) {
                // déjà enregistré : chargement à chaud
            }
        }

        static Optional<Ile> ileA(Location lieu) {
            Island ile = SuperiorSkyblockAPI.getIslandAt(lieu);
            if (ile == null || ile.isSpawn()) {
                return Optional.empty();
            }
            SuperiorPlayer chef = ile.getOwner();
            return Optional.of(new Ile(ile.getUniqueId(), chef == null ? null : chef.getUniqueId()));
        }

        static Optional<Ile> ileDe(UUID joueur) {
            SuperiorPlayer membre = SuperiorSkyblockAPI.getPlayer(joueur);
            Island ile = membre == null ? null : membre.getIsland();
            if (ile == null) {
                return Optional.empty();
            }
            SuperiorPlayer chef = ile.getOwner();
            return Optional.of(new Ile(ile.getUniqueId(), chef == null ? null : chef.getUniqueId()));
        }

        static Optional<UUID> chefDe(UUID id) {
            Island ile = SuperiorSkyblockAPI.getIslandByUUID(id);
            SuperiorPlayer chef = ile == null ? null : ile.getOwner();
            return chef == null ? Optional.empty() : Optional.of(chef.getUniqueId());
        }

        static boolean existe(UUID id) {
            return SuperiorSkyblockAPI.getIslandByUUID(id) != null;
        }

        static java.util.OptionalLong soldeBanque(UUID id) {
            Island ile = SuperiorSkyblockAPI.getIslandByUUID(id);
            if (ile == null) {
                return java.util.OptionalLong.empty();
            }
            return java.util.OptionalLong.of(ile.getIslandBank().getBalance().movePointRight(2)
                    .setScale(0, java.math.RoundingMode.DOWN).longValue());
        }

        static org.Cry_Legende.sHCasino.caisse.Guichet.Banque banque(Player joueur, UUID id) {
            return new org.Cry_Legende.sHCasino.caisse.Guichet.Banque() {
                public org.Cry_Legende.sHCasino.caisse.Guichet.Echec retirer(long montant) {
                    Island ile = SuperiorSkyblockAPI.getIslandByUUID(id);
                    if (ile == null) {
                        return org.Cry_Legende.sHCasino.caisse.Guichet.Echec.BANQUE_INDISPONIBLE;
                    }
                    if (!droit(ile, joueur, "WITHDRAW_MONEY")) {
                        return org.Cry_Legende.sHCasino.caisse.Guichet.Echec.BANQUE_DROIT;
                    }
                    java.math.BigDecimal somme = java.math.BigDecimal.valueOf(montant, 2);
                    if (ile.getIslandBank().getBalance().compareTo(somme) < 0) {
                        return org.Cry_Legende.sHCasino.caisse.Guichet.Echec.BANQUE_INSUFFISANTE;
                    }
                    String refus = ile.getIslandBank().withdrawAdminMoney(joueur, somme).getFailureReason();
                    return refus == null || refus.isEmpty() ? null : org.Cry_Legende.sHCasino.caisse.Guichet.Echec.BANQUE_INSUFFISANTE;
                }

                public org.Cry_Legende.sHCasino.caisse.Guichet.Echec peutRecevoir(long montant) {
                    Island ile = SuperiorSkyblockAPI.getIslandByUUID(id);
                    if (ile == null) {
                        return org.Cry_Legende.sHCasino.caisse.Guichet.Echec.BANQUE_INDISPONIBLE;
                    }
                    if (!droit(ile, joueur, "DEPOSIT_MONEY")) {
                        return org.Cry_Legende.sHCasino.caisse.Guichet.Echec.BANQUE_DROIT;
                    }
                    return ile.getIslandBank().canDepositMoney(java.math.BigDecimal.valueOf(montant, 2)) ? null
                            : org.Cry_Legende.sHCasino.caisse.Guichet.Echec.BANQUE_PLEINE;
                }

                public org.Cry_Legende.sHCasino.caisse.Guichet.Echec deposer(long montant) {
                    org.Cry_Legende.sHCasino.caisse.Guichet.Echec possible = peutRecevoir(montant);
                    if (possible != null) {
                        return possible;
                    }
                    Island ile = SuperiorSkyblockAPI.getIslandByUUID(id);
                    String refus = ile.getIslandBank().depositAdminMoney(joueur, java.math.BigDecimal.valueOf(montant, 2)).getFailureReason();
                    return refus == null || refus.isEmpty() ? null : org.Cry_Legende.sHCasino.caisse.Guichet.Echec.BANQUE_PLEINE;
                }
            };
        }

        /** Le chef a tous les droits ; un membre, ceux que son rang lui donne ; un droit inconnu ne se donne à personne. */
        private static boolean droit(Island ile, Player joueur, String nom) {
            SuperiorPlayer qui = SuperiorSkyblockAPI.getPlayer(joueur);
            if (qui == null) {
                return false;
            }
            SuperiorPlayer chef = ile.getOwner();
            if (chef != null && chef.getUniqueId().equals(joueur.getUniqueId())) {
                return true;
            }
            try {
                IslandPrivilege privilege = IslandPrivilege.getByName(nom);
                return privilege != null && ile.hasPermission(qui, privilege);
            } catch (RuntimeException inconnu) {
                return false;
            }
        }

        static int nombre() {
            return SuperiorSkyblockAPI.getGrid().getIslands().size();
        }

        static Optional<Role> role(Player joueur, UUID id, Consumer<String> avertir) {
            Island ile = SuperiorSkyblockAPI.getIslandByUUID(id);
            if (ile == null) {
                return Optional.empty();
            }
            SuperiorPlayer chef = ile.getOwner();
            if (chef != null && chef.getUniqueId().equals(joueur.getUniqueId())) {
                return Optional.of(Role.GESTIONNAIRE);
            }
            SuperiorPlayer membre = SuperiorSkyblockAPI.getPlayer(joueur);
            if (membre == null || !ile.isMember(membre)) {
                return Optional.of(Role.VISITEUR);
            }
            IslandPrivilege privilege = privilege(avertir);
            return Optional.of(privilege != null && ile.hasPermission(membre, privilege) ? Role.GESTIONNAIRE : Role.MEMBRE);
        }

        static List<UUID> joueursDans(UUID id) {
            Island ile = SuperiorSkyblockAPI.getIslandByUUID(id);
            if (ile == null) {
                return List.of();
            }
            List<UUID> dedans = new ArrayList<>();
            for (SuperiorPlayer joueur : ile.getAllPlayersInside()) {
                dedans.add(joueur.getUniqueId());
            }
            return dedans;
        }

        /** Le droit CASINO ; sans lui (enregistrement raté), seul le chef gère, et la console le dit une fois. */
        static IslandPrivilege privilege(Consumer<String> avertir) {
            IslandPrivilege p = casino;
            if (p == null) {
                try {
                    p = IslandPrivilege.getByName(PRIVILEGE);
                    casino = p;
                } catch (RuntimeException e) {
                    if (!signale) {
                        signale = true;
                        avertir.accept("Le droit d'île CASINO est inconnu de SuperiorSkyblock2, seul le chef gère ses machines ("
                                + e.getMessage() + ").");
                    }
                }
            }
            return p;
        }
    }
}
