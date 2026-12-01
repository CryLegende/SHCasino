package org.Cry_Legende.sHCasino.jeux.roulette;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Un type de mise : les numéros qu'il couvre et ce que rend un jeton quand l'un d'eux sort.
 *
 * @param id              identifiant dans {@code jeux/roulette.yml}
 * @param nom             nom lisible
 * @param numeros         les numéros couverts
 * @param multiplicateur  total rendu par jeton gagnant, mise comprise : 2 rend le jeton et un jeton de gain
 */
public record TypeMise(String id, String nom, Set<String> numeros, int multiplicateur) {

    public TypeMise {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(nom, "nom");
        numeros = Collections.unmodifiableSet(new LinkedHashSet<>(numeros));
    }
}
