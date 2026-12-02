package org.Cry_Legende.sHCasino.rendu;

import net.kyori.adventure.title.Title;
import org.bukkit.entity.Player;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Un joueur qui note les titres qu'on lui montre et les sons qu'on lui joue, sans serveur ; tout le reste ne fait rien. */
final class FauxJoueur {

    /** (nom du son, volume, hauteur) tels que les a joués {@link Sons} par le faux joueur. */
    record Entendu(String son, float volume, float hauteur) {
    }

    final List<Title> titres = new ArrayList<>();
    final List<Entendu> sons = new ArrayList<>();
    final Player joueur;
    final UUID id = UUID.randomUUID();

    FauxJoueur() {
        this.joueur = (Player) Proxy.newProxyInstance(FauxJoueur.class.getClassLoader(), new Class<?>[]{Player.class},
                (proxy, methode, args) -> {
                    if (methode.getName().equals("showTitle") && args != null && args.length == 1) {
                        titres.add((Title) args[0]);
                        return null;
                    }
                    if (methode.getName().equals("getUniqueId")) {
                        return id;
                    }
                    Class<?> type = methode.getReturnType();
                    if (type == boolean.class) {
                        return false;
                    }
                    if (type == int.class) {
                        return 0;
                    }
                    if (type == long.class) {
                        return 0L;
                    }
                    if (type == float.class) {
                        return 0f;
                    }
                    if (type == double.class) {
                        return 0d;
                    }
                    return null;
                });
    }

    /** La lecture qui note dans ce faux joueur le son demandé : à donner à {@link Sons} à la place de celle de Minecraft. */
    Sons.Lecture lecture(String son) {
        return (j, lieu, volume, hauteur) -> {
            if (j == this.joueur) {
                this.sons.add(new Entendu(son, volume, hauteur));
            }
        };
    }
}
