package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.IllegalPluginAccessException;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.Vector3f;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Les parties en train de tourner, montrées image par image. Un seul minuteur, sur le fil du serveur, qui n'existe que
 * pendant qu'au moins une partie tourne : lancé par la première, arrêté après le dernier arrêt de la dernière. Une image qui
 * tourne ne part qu'aux joueurs proches ({@code rendu.distance}) et ne porte que ce qui change ; l'arrêt d'un rouleau part,
 * en entier, à tous ceux qui ont le chunk de la machine, pour que personne ne garde un ancien symbole. Fil du serveur.
 */
final class Rouleaux {

    /** One spin being played: the Vue's three work entities and their ids, each window's height in blocks, the images, the item of each symbol index. */
    record Defilement(long machine, CleBloc bloc, ItemDisplay[] entites, int[] ids, double[] hauteursBlocs,
                      List<SequenceRouleaux.Image> images, List<ItemStack> objets, IntConsumer apresArret,
                      Runnable apresDernierArret) {
    }

    /** Une partie qui tourne : son déroulé, le tick du minuteur où elle a commencé, sa prochaine image et le symbole posé sur chaque rouleau. */
    private static final class EnCours {
        final Defilement defilement;
        final long debut;
        int prochaine;
        final int[] poses = {-1, -1, -1};

        EnCours(Defilement defilement, long debut) {
            this.defilement = defilement;
            this.debut = debut;
        }
    }

    private final Plugin plugin;
    private final Paquets paquets;
    private final Spectateurs spectateurs;
    private final Supplier<Settings> settings;
    private final Map<Long, EnCours> enCours = new LinkedHashMap<>();
    /** Les ticks comptés par le minuteur ; une partie compte ses images depuis la valeur qu'il avait à son départ. */
    private long horloge;
    private BukkitTask minuteur;
    private boolean panneSignalee;
    private boolean rappelSignale;
    private boolean envoiSignale;

    Rouleaux(Plugin plugin, Paquets paquets, Spectateurs spectateurs, Supplier<Settings> settings) {
        this.plugin = plugin;
        this.paquets = paquets;
        this.spectateurs = spectateurs;
        this.settings = settings;
    }

    /**
     * Une partie se met à tourner : ses images du tick 0 partent tout de suite (au clic), les suivantes à chaque tick ; le
     * minuteur démarre s'il dormait. Une partie encore en route sur la même machine est abandonnée.
     */
    void ajouter(Defilement defilement) {
        EnCours partie = new EnCours(defilement, this.horloge);
        this.enCours.put(defilement.machine(), partie);
        if (avancer(partie)) {
            dormirSiRienNeTourne();
            return;
        }
        if (this.minuteur == null) {
            try {
                this.minuteur = this.plugin.getServer().getScheduler().runTaskTimer(this.plugin, this::tick, 1, 1);
            } catch (IllegalPluginAccessException arret) {
                // le plugin s'arrête : plus rien ne tourne
                this.enCours.clear();
            }
        }
    }

    /** A machine removed mid-spin: its spin is dropped, nothing more is sent. */
    void arreter(long machine) {
        this.enCours.remove(machine);
        dormirSiRienNeTourne();
    }

    /** Plugin stopping: timer cancelled, every spin dropped. */
    void toutArreter() {
        this.enCours.clear();
        dormirSiRienNeTourne();
    }

    private void tick() {
        this.horloge++;
        for (EnCours partie : List.copyOf(this.enCours.values())) {
            // une partie retirée par un rappel d'une autre ne se joue plus
            if (this.enCours.get(partie.defilement.machine()) == partie) {
                avancer(partie);
            }
        }
        dormirSiRienNeTourne();
    }

    /**
     * Montre les images dues de cette partie ; quand son dernier arrêt est montré, elle est oubliée et sa vue prévenue. Une
     * panne l'abandonne (dite une fois à la console) sans jamais remonter jusqu'au jeu. Rend vrai quand elle n'est plus en
     * route.
     */
    private boolean avancer(EnCours partie) {
        Defilement d = partie.defilement;
        try {
            montrer(partie, this.horloge - partie.debut);
        } catch (RuntimeException e) {
            this.enCours.remove(d.machine(), partie);
            if (!this.panneSignalee) {
                this.panneSignalee = true;
                this.plugin.getLogger().log(Level.WARNING, "rouleaux de la machine " + d.machine()
                        + " arrêtés en route, la partie se joue sans (signalé une seule fois)", e);
            }
            return true;
        }
        if (partie.prochaine < d.images().size()) {
            return false;
        }
        this.enCours.remove(d.machine(), partie);
        rappeler(() -> d.apresDernierArret().run());
        return true;
    }

    /**
     * Les images de cette partie dues à {@code ecoule} ticks de son départ : l'affichage de travail du rouleau prend le
     * symbole, son glissement et le temps de ce glissement ; puis l'image part. Les proches ne se cherchent qu'une fois par
     * tick, et seulement si une image tourne.
     */
    private void montrer(EnCours partie, long ecoule) {
        Defilement d = partie.defilement;
        Collection<Player> proches = null;
        while (partie.prochaine < d.images().size() && d.images().get(partie.prochaine).tick() <= ecoule) {
            SequenceRouleaux.Image image = d.images().get(partie.prochaine++);
            int r = image.rouleau();
            ItemDisplay entite = d.entites()[r];
            if (partie.poses[r] != image.symbole()) {
                // un objet posé change toujours de valeur pour le serveur : seulement quand le symbole change
                entite.setItemStack(d.objets().get(image.symbole()));
                partie.poses[r] = image.symbole();
            }
            Transformation actuelle = entite.getTransformation();
            entite.setTransformation(new Transformation(new Vector3f(0f, (float) (image.decalage() * d.hauteursBlocs()[r]), 0f),
                    actuelle.getLeftRotation(), actuelle.getScale(), actuelle.getRightRotation()));
            entite.setInterpolationDelay(0);
            entite.setInterpolationDuration(image.interpolationTicks());
            if (image.arret()) {
                // en entier : son objet peut être celui de la dernière image, et ceux qui sont loin n'ont rien reçu d'autre
                Object donnees = this.paquets.donnees(entite, d.ids()[r]);
                for (Player joueur : this.spectateurs.duChunk(d.bloc())) {
                    envoyer(joueur, donnees);
                }
                rappeler(() -> d.apresArret().accept(r));
            } else {
                Object changements = this.paquets.changements(entite, d.ids()[r]);
                if (changements != null) {
                    if (proches == null) {
                        proches = this.spectateurs.proches(d.bloc(), this.settings.get().distanceRendu());
                    }
                    for (Player joueur : proches) {
                        envoyer(joueur, changements);
                    }
                }
            }
        }
    }

    private void dormirSiRienNeTourne() {
        if (this.enCours.isEmpty() && this.minuteur != null) {
            this.minuteur.cancel();
            this.minuteur = null;
        }
    }

    /**
     * Un rappel de la vue ou du jeu (son d'arrêt, symboles posés) : sa panne est dite une fois à la console et n'arrête pas
     * les rouleaux.
     */
    private void rappeler(Runnable rappel) {
        try {
            rappel.run();
        } catch (RuntimeException e) {
            if (!this.rappelSignale) {
                this.rappelSignale = true;
                this.plugin.getLogger().log(Level.WARNING, "suite d'un arrêt de rouleau en panne (signalé une seule fois)", e);
            }
        }
    }

    private void envoyer(Player joueur, Object paquet) {
        try {
            this.paquets.envoyer(joueur, paquet);
        } catch (RuntimeException e) {
            if (!this.envoiSignale) {
                this.envoiSignale = true;
                this.plugin.getLogger().log(Level.WARNING, "rouleaux des machines pas envoyés à " + joueur.getName(), e);
            }
        }
    }
}
