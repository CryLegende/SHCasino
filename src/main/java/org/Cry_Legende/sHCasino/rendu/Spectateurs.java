package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Qui voit une machine : les joueurs qui ont reçu son chunk, et ceux d'entre eux qui sont près d'elle. Sans état : le
 * serveur sait déjà quels chunks il a envoyés à qui. Fil du serveur.
 */
public final class Spectateurs {

    private final Server serveur;

    public Spectateurs(Server serveur) {
        this.serveur = serveur;
    }

    /** Les joueurs qui ont reçu le chunk de ce bloc ; vide quand le monde n'existe pas ou que le serveur lève. */
    public Collection<Player> duChunk(CleBloc bloc) {
        World monde = this.serveur.getWorld(bloc.monde());
        if (monde == null) {
            return List.of();
        }
        try {
            return monde.getPlayersSeeingChunk(bloc.x() >> 4, bloc.z() >> 4);
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    /** Ceux qui ont reçu le chunk de ce bloc et se tiennent à {@code distance} blocs au plus de son centre. */
    public List<Player> proches(CleBloc bloc, int distance) {
        Collection<Player> chunk = duChunk(bloc);
        List<Player> proches = new ArrayList<>(chunk.size());
        for (Player joueur : chunk) {
            Location lieu = joueur.getLocation();
            if (aPortee(lieu.getWorld().getName(), lieu.getX(), lieu.getY(), lieu.getZ(), bloc, distance)) {
                proches.add(joueur);
            }
        }
        return proches;
    }

    /** Même monde, et le point est à {@code distance} blocs au plus du centre du bloc (bord compris). */
    static boolean aPortee(String mondeJoueur, double x, double y, double z, CleBloc bloc, int distance) {
        if (!bloc.monde().equals(mondeJoueur)) {
            return false;
        }
        double dx = x - (bloc.x() + 0.5);
        double dy = y - (bloc.y() + 0.5);
        double dz = z - (bloc.z() + 0.5);
        return dx * dx + dy * dy + dz * dz <= (double) distance * distance;
    }
}
