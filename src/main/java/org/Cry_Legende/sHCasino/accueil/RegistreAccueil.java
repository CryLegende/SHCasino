package org.Cry_Legende.sHCasino.accueil;

import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Operation;

import java.util.Collection;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Les joueurs qui ont lu l'explication du casino : un drapeau par joueur, relu en base au démarrage et écrit dès qu'il est
 * posé. L'explication ne s'ouvre d'elle-même qu'une fois par joueur, et la ligne de bienvenue ne se dit qu'à ceux qui ne l'ont
 * jamais lue. Ne sert que sur le fil du serveur.
 */
public final class RegistreAccueil {

    private final Set<UUID> vus = new HashSet<>();
    private final Ecrivain ecrivain;
    private final LongSupplier horloge;
    private final Consumer<String> avertir;

    public RegistreAccueil(Ecrivain ecrivain, LongSupplier horloge, Consumer<String> avertir) {
        this.ecrivain = Objects.requireNonNull(ecrivain, "ecrivain");
        this.horloge = Objects.requireNonNull(horloge, "horloge");
        this.avertir = Objects.requireNonNull(avertir, "avertir");
    }

    /** Reprend les joueurs lus en base. */
    public void charger(Collection<UUID> joueurs) {
        this.vus.addAll(joueurs);
    }

    /** Vrai quand ce joueur a déjà lu l'explication. */
    public boolean dejaVu(UUID joueur) {
        return this.vus.contains(joueur);
    }

    /**
     * Ce joueur lit l'explication : le drapeau se pose et s'écrit en base. Rend vrai la première fois seulement, faux ensuite
     * (rien n'est alors réécrit).
     */
    public boolean marquer(UUID joueur) {
        if (!this.vus.add(joueur)) {
            return false;
        }
        if (!this.ecrivain.ajouter(new Operation.AccueilVu(joueur, this.horloge.getAsLong()))) {
            this.avertir.accept("explication du casino lue par " + joueur + " sans être écrite, l'écriture est arrêtée : elle se rouvrira au prochain démarrage");
        }
        return true;
    }
}
