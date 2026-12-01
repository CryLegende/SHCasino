package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.Settings;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Les sons du plugin, par catégorie de la section {@code sons} de config.yml (clic, refus, validation…), joués au joueur
 * seul. Un son ne casse jamais ce qui le demande : un nom que Minecraft ne connaît pas reste muet, la console le dit une
 * fois par nom, et une catégorie que le fichier n'écrit pas ne joue rien.
 */
public final class Sons {

    /** Un son de Minecraft prêt à être joué à un joueur. */
    @FunctionalInterface
    interface Lecture {
        void jouer(Player joueur, float volume, float hauteur);
    }

    private final Supplier<Settings> settings;
    private final BiConsumer<String, String> sonInconnu;
    private final Function<String, Lecture> resolution;
    /** Chaque nom de son écrit dans config.yml, résolu une seule fois ; vide quand Minecraft ne le connaît pas. */
    private final Map<String, Optional<Lecture>> resolus = new ConcurrentHashMap<>();

    /**
     * @param settings   la configuration en place (relue à chaque son : un rechargement change les sons tout de suite)
     * @param sonInconnu reçoit (catégorie, nom écrit) la première fois qu'un nom de son n'est pas reconnu
     */
    public Sons(Supplier<Settings> settings, BiConsumer<String, String> sonInconnu) {
        this(settings, sonInconnu, Sons::lectureDeMinecraft);
    }

    /** Pour les tests : la résolution d'un nom en son est donnée (elle lève ou rend null pour un nom inconnu). */
    Sons(Supplier<Settings> settings, BiConsumer<String, String> sonInconnu, Function<String, Lecture> resolution) {
        this.settings = settings;
        this.sonInconnu = sonInconnu;
        this.resolution = resolution;
    }

    /** ENTITY_VILLAGER_NO et entity.villager.no s'écrivent tous deux ; lève ou rend null pour un nom que Minecraft ne connaît pas. */
    @SuppressWarnings("deprecation")
    private static Lecture lectureDeMinecraft(String cle) {
        Sound son = Sound.valueOf(cle);
        return son == null ? null : (joueur, volume, hauteur) ->
                joueur.playSound(joueur.getLocation(), son, SoundCategory.MASTER, volume, hauteur);
    }

    /** Joue le son de cette catégorie à ce joueur, à l'endroit où il est. Ne lève jamais. */
    public void jouer(Player joueur, String nom) {
        try {
            Settings.Son son = this.settings.get().sons().get(nom);
            if (son == null) {
                return;
            }
            Optional<Lecture> resolu = this.resolus.computeIfAbsent(son.cle(), cle -> {
                try {
                    Lecture trouve = this.resolution.apply(cle);
                    if (trouve != null) {
                        return Optional.of(trouve);
                    }
                } catch (RuntimeException inconnu) {
                    // nom inconnu : dit plus bas
                }
                try {
                    this.sonInconnu.accept(nom, cle);
                } catch (RuntimeException ignoree) {
                    // la console qui échoue ne change rien : le son reste muet
                }
                return Optional.empty();
            });
            resolu.ifPresent(lecture -> lecture.jouer(joueur, son.volume(), son.hauteur()));
        } catch (RuntimeException e) {
            // un son ne casse jamais ce qui l'a demandé (une partie déjà payée, un menu)
        }
    }
}
