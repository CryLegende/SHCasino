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
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Les animations BDC d'une machine, jouées par SHCasino : celle du clic quand la machine n'est qu'une décoration, celle de
 * la partie quand une partie est acceptée. Fil du serveur. Sans BlockDisplayCreator, rien ne se joue.
 */
public final class Animation {

    static final String ABSENTE = "console.animation-absente";
    static final String SANS_BLOC = "console.animation-sans-bloc";

    /** « modèle/raison » déjà signalés à la console (une fois chacun). */
    private static final Set<String> SIGNALES = ConcurrentHashMap.newKeySet();
    /** Une panne de BDC pendant l'animation d'une décoration, déjà signalée (une fois). */
    private static final AtomicBoolean PANNE_DECORATION = new AtomicBoolean();
    /** Les modèles dont l'animation de partie a fait lever BDC, déjà signalés (une fois chacun). */
    private static final Set<String> PANNES_PARTIE = ConcurrentHashMap.newKeySet();

    private Animation() {
    }

    /**
     * Comme un clic sans casino : l'animation de clic BDC de cette zone cliquable, qui ne repart pas si elle joue déjà. Le
     * casino annule tous les clics sur ses modèles ; une machine qui n'est qu'une décoration bouge ainsi comme les autres.
     * Une panne de BDC (modèle qu'il n'a pas su lire…) ne remonte pas jusqu'au clic : {@code avertir} la reçoit une fois.
     */
    public static void decoration(CleBloc bloc, String interaction, Consumer<RuntimeException> avertir) {
        DisplayRenderer rendu = rendu();
        Block b = bloc(bloc);
        if (rendu == null || b == null) {
            return;
        }
        try {
            rendu.clicked(b, interaction);
        } catch (RuntimeException e) {
            if (PANNE_DECORATION.compareAndSet(false, true)) {
                avertir.accept(e);
            }
        }
    }

    /**
     * L'animation nommée du modèle (son {@code animation} de modeles.yml) depuis son début, pour tous ceux qui voient la
     * machine. Rend faux quand BDC ne la joue pas. {@code avertir} reçoit alors la clé de messages.yml de la ligne de
     * console à écrire, une seule fois par modèle et par raison : {@code console.animation-absente} quand le modèle n'a
     * pas cette animation (ou qu'elle tourne en boucle), {@code console.animation-sans-bloc} quand BDC ne dessine pas ce
     * bloc (pas dessiné par paquets, ou rendu éteint). Une panne de BDC ne remonte pas : la partie est déjà réglée, elle
     * se joue sans animation, et {@code panne} reçoit l'exception une fois par modèle.
     */
    public static boolean partie(CleBloc bloc, Modele modele, Consumer<String> avertir, Consumer<RuntimeException> panne) {
        DisplayRenderer rendu = rendu();
        Block b = bloc(bloc);
        return jouer(rendu == null || b == null ? null : () -> seule(rendu, b, modele.animation()), modele.id(), avertir, panne);
    }

    /**
     * Une autre animation nommée du modèle (une animation de tension ou de fête), comme {@link #partie} : depuis son début,
     * pour tous ceux qui voient la machine ; mêmes avertissements, une fois par modèle et par raison.
     */
    public static boolean nommee(CleBloc bloc, String modele, String animation, Consumer<String> avertir,
                                 Consumer<RuntimeException> panne) {
        DisplayRenderer rendu = rendu();
        Block b = bloc(bloc);
        return jouer(rendu == null || b == null ? null : () -> seule(rendu, b, animation), modele + "/" + animation, avertir,
                panne);
    }

    /**
     * Joue cette animation seule : celle qui jouait encore (le levier, une tension, une fête) remet d'abord ses pièces au
     * repos d'un coup. BDC ne coupe pas une animation qui joue quand une autre part : les deux se disputeraient les mêmes
     * pièces et le modèle tremblerait entre leurs deux poses.
     */
    private static DisplayRenderer.PlayResult seule(DisplayRenderer rendu, Block b, String animation) {
        try {
            rendu.stop(b, null);
        } catch (RuntimeException | LinkageError ancienBdc) {
            // un BDC sans arrêt : l'animation part quand même
        }
        return rendu.play(b, animation, null);
    }

    /**
     * Le cœur de {@link #partie}, sans serveur : {@code lancer} joue l'animation (null : pas de rendu ou pas de bloc).
     * Rend vrai si elle joue ; ne lève jamais.
     */
    static boolean jouer(Supplier<DisplayRenderer.PlayResult> lancer, String modele, Consumer<String> avertir,
                         Consumer<RuntimeException> panne) {
        String raison;
        if (lancer == null) {
            raison = SANS_BLOC;
        } else {
            DisplayRenderer.PlayResult r;
            try {
                r = lancer.get();
            } catch (RuntimeException e) {
                if (PANNES_PARTIE.add(modele)) {
                    panne.accept(e);
                }
                return false;
            }
            if (r == DisplayRenderer.PlayResult.PLAYED) {
                return true;
            }
            raison = r == DisplayRenderer.PlayResult.NO_BLOCK ? SANS_BLOC : ABSENTE;
        }
        if (SIGNALES.add(modele + "/" + raison)) {
            avertir.accept(raison);
        }
        return false;
    }

    /**
     * Vrai quand le rendu de BDC dessine encore un bloc à cet endroit : une seconde preuve, prise dans son index, avant de
     * retirer une machine dont le bloc semble avoir disparu. Faux quand BDC ne le sait pas (rendu éteint, bloc pas dessiné
     * par paquets).
     */
    public static boolean dessinee(CleBloc bloc) {
        DisplayRenderer rendu = rendu();
        Block b = bloc(bloc);
        if (rendu == null || b == null) {
            return false;
        }
        try {
            return rendu.animations(b) != null;
        } catch (RuntimeException e) {
            return false;
        }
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
