package org.Cry_Legende.sHCasino.machines;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Les jeux qui ont un moteur, par nom. Un modèle dont le jeu n'est pas ici reste une décoration. Un jeu s'enregistre ici,
 * mais il lui faut aussi un modèle dans modeles.yml qui le nomme (et son nom dans {@link Modeles#JEUX}) pour que des machines
 * puissent le jouer. Sûr depuis plusieurs fils à la fois.
 */
public final class Jeux {

    private final ConcurrentHashMap<String, Jeu> parId = new ConcurrentHashMap<>();

    /** Enregistre un jeu ; IllegalArgumentException si son nom est vide ou déjà pris. */
    public void enregistrer(Jeu jeu) {
        String id = jeu.id();
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("un jeu doit avoir un nom");
        }
        if (this.parId.putIfAbsent(id, jeu) != null) {
            throw new IllegalArgumentException("le jeu « " + id + " » est déjà enregistré");
        }
    }

    /** Oublie tous les jeux : le plugin s'arrête, et la même instance rallumée les réenregistre. */
    public void vider() {
        this.parId.clear();
    }

    public Optional<Jeu> de(String id) {
        return id == null ? Optional.empty() : Optional.ofNullable(this.parId.get(id));
    }

    public Collection<Jeu> tous() {
        return List.copyOf(this.parId.values());
    }
}
