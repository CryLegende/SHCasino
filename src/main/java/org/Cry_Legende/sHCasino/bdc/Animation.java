package org.Cry_Legende.sHCasino.bdc;

import me.general_breddok.blockdisplaycreator.BlockDisplayCreator;
import me.general_breddok.blockdisplaycreator.render.DisplayRenderer;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Les animations BDC d'une machine, jouées par SHCasino : celle du clic quand la machine n'est qu'une décoration, celle de
 * la partie quand une partie est acceptée. Fil du serveur. Sans BlockDisplayCreator, rien ne se joue.
 */
public final class Animation {

    /** Les modèles dont l'animation de partie manque, déjà signalés à la console (une fois chacun). */
    private static final Set<String> SIGNALES = ConcurrentHashMap.newKeySet();

    private Animation() {
    }

    /**
     * Comme un clic sans casino : l'animation de clic BDC de cette zone cliquable, qui ne repart pas si elle joue déjà. Le
     * casino annule tous les clics sur ses modèles ; une machine qui n'est qu'une décoration bouge ainsi comme les autres.
     */
    public static void decoration(CleBloc bloc, String interaction) {
        DisplayRenderer rendu = rendu();
        Block b = bloc(bloc);
        if (rendu != null && b != null) {
            rendu.clicked(b, interaction);
        }
    }

    /**
     * L'animation nommée du modèle (son {@code animation} de modeles.yml) depuis son début, pour tous ceux qui voient la
     * machine. Rend faux quand BDC ne la joue pas (bloc absent, animation inconnue ou en boucle) ; {@code avertir} reçoit
     * alors le nom du modèle, une seule fois par modèle.
     */
    public static boolean partie(CleBloc bloc, Modele modele, Consumer<String> avertir) {
        DisplayRenderer rendu = rendu();
        Block b = bloc(bloc);
        DisplayRenderer.PlayResult r = rendu == null || b == null ? DisplayRenderer.PlayResult.NO_BLOCK
                : rendu.play(b, modele.animation(), null);
        if (r != DisplayRenderer.PlayResult.PLAYED && SIGNALES.add(modele.id())) {
            avertir.accept(modele.id());
        }
        return r == DisplayRenderer.PlayResult.PLAYED;
    }

    private static DisplayRenderer rendu() {
        BlockDisplayCreator bdc = BlockDisplayCreator.getInstance();
        return bdc == null || !bdc.isEnabled() ? null : bdc.getDisplayRenderer();
    }

    private static Block bloc(CleBloc bloc) {
        World monde = Bukkit.getWorld(bloc.monde());
        return monde == null ? null : monde.getBlockAt(bloc.x(), bloc.y(), bloc.z());
    }
}
