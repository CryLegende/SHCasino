package org.Cry_Legende.sHCasino.caisse;

import org.Cry_Legende.sHCasino.FilPrincipal;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Les caisses des îles, une par île. Ne sert que sur le fil principal du serveur. Les soldes que la base garde se chargent
 * une seule fois ({@link #charger}), au démarrage, avant tout autre usage.
 */
public final class Caisses {

    private final Map<UUID, Caisse> parIle = new HashMap<>();
    private boolean charge;

    /** La caisse de l'île, créée vide si elle n'existe pas encore. */
    public Caisse de(UUID ile) {
        FilPrincipal.verifier("registre des caisses");
        Objects.requireNonNull(ile, "ile");
        return parIle.computeIfAbsent(ile, id -> new Caisse(id, 0));
    }

    /** La caisse de l'île si elle existe, sans en créer. */
    public Optional<Caisse> existante(UUID ile) {
        FilPrincipal.verifier("registre des caisses");
        return Optional.ofNullable(parIle.get(ile));
    }

    /** Une copie des caisses : on peut en retirer pendant qu'on la parcourt. */
    public Collection<Caisse> toutes() {
        FilPrincipal.verifier("registre des caisses");
        return List.copyOf(new ArrayList<>(parIle.values()));
    }

    /**
     * Met en place les caisses lues en base (île, solde en centimes). Une seule fois, sur un registre neuf : une caisse
     * déjà servie (une partie en cours, un dépôt) serait détachée et son solde écrasé par la lecture. Si un solde est
     * négatif, aucune caisse n'est mise en place.
     *
     * @throws IllegalStateException    si les caisses sont déjà chargées, ou si une caisse a déjà servi
     * @throws IllegalArgumentException si un solde est négatif
     */
    public void charger(Map<UUID, Long> soldes) {
        FilPrincipal.verifier("chargement des caisses");
        if (this.charge || !this.parIle.isEmpty()) {
            throw new IllegalStateException("les caisses se chargent une seule fois, au démarrage, avant tout autre usage");
        }
        this.charge = true;
        Map<UUID, Caisse> lues = new HashMap<>();
        for (Map.Entry<UUID, Long> entree : soldes.entrySet()) {
            lues.put(entree.getKey(), new Caisse(entree.getKey(), entree.getValue()));
        }
        parIle.putAll(lues);
    }

    /** Retire la caisse d'une île supprimée ; renvoie la caisse retirée, ou {@code null} si l'île n'en avait pas. */
    public Caisse retirerIle(UUID ile) {
        FilPrincipal.verifier("registre des caisses");
        return parIle.remove(ile);
    }
}
