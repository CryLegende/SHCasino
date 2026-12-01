package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.menus.MenuProprietaire;
import org.Cry_Legende.sHCasino.parties.JeuMachineASous;
import org.Cry_Legende.sHCasino.parties.ServiceParties;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.logging.Level;

/**
 * Ce que fait une partie de machine à sous en plus de se payer : les sons de la charte, le résultat sous le viseur de qui
 * joue, et pour un gros gain la fête à la machine (particules et son aux joueurs proches) et une ligne aux joueurs de l'île.
 * Le son du lancement ne va qu'au joueur (le levier BDC sonne déjà pour tous) ; l'arrêt de chaque rouleau s'entend jusqu'à
 * {@code rendu.distance} blocs ; le gain et la perte, le joueur seul. La fin d'une manche de roulette fait de même pour
 * chaque joueur qui a misé ({@link #resultatRoulette}), avec ses propres textes et la fête à la bille. Fil du serveur. Une
 * panne ne remonte jamais jusqu'au jeu : la partie est déjà réglée.
 */
public final class Effets {

    /** Les particules d'un gros gain, devant le rouleau du milieu : un paquet de chaque sorte par joueur proche. */
    private static final int TOTEMS = 60;
    private static final int ETINCELLES = 30;

    /** Les clés de messages.yml du titre et de la ligne dessous, la catégorie de son, et si c'est un gros gain. */
    public record Spectacle(String titre, String sousTitre, String son, boolean grosGain) {
    }

    private static final Spectacle PERDU = new Spectacle("resultat.perdu.titre", "resultat.perdu.sous-titre", "perte", false);
    private static final Spectacle GROS_GAIN = new Spectacle("resultat.gros-gain.titre", "resultat.gros-gain.sous-titre",
            "gros-gain", true);
    private static final Spectacle RECORD = new Spectacle("resultat.record.titre", "resultat.record.sous-titre", "gain", false);
    private static final Spectacle GAGNE = new Spectacle("resultat.gagne.titre", "resultat.gagne.sous-titre", "gain", false);

    private final SHCasino plugin;
    private final Spectateurs spectateurs;
    private boolean panneSignalee;

    public Effets(SHCasino plugin, Spectateurs spectateurs) {
        this.plugin = plugin;
        this.spectateurs = spectateurs;
    }

    /**
     * Ce que montre la fin d'une partie. Rien gagné : « perdu », son « perte ». Un multiple d'au moins
     * {@code gros-gain.multiplicateur} : gros gain, son « gros-gain ». Sinon un gain au-dessus du record d'avant : « Nouveau
     * record » ; sinon « Gagné », son « gain ». Le premier gain d'une machine neuve n'est pas annoncé comme un record (sinon
     * chaque machine l'annoncerait une fois pour rien) ; son étiquette le montre quand même.
     *
     * @param multiplicateurCentiemes le multiple de la mise, en centièmes
     * @param recordAvant             le plus gros gain de la machine avant cette partie (0 sans record)
     * @param grosGainMultiplicateur  le seuil du gros gain, en multiples entiers de la mise
     */
    public static Spectacle spectacle(long gain, int multiplicateurCentiemes, long recordAvant, int grosGainMultiplicateur) {
        if (gain <= 0) {
            return PERDU;
        }
        if (multiplicateurCentiemes >= grosGainMultiplicateur * 100L) {
            return GROS_GAIN;
        }
        return recordAvant > 0 && gain > recordAvant ? RECORD : GAGNE;
    }

    /** "resultat.gagne.titre" → "resultat-roulette.gagne.titre": the same variants, the roulette's texts. */
    static String cleRoulette(String cleMachine) {
        return cleMachine.startsWith("resultat.") ? "resultat-roulette." + cleMachine.substring("resultat.".length()) : cleMachine;
    }

    /**
     * Le gain en centièmes de la mise (jetons compris : un plein gagnant à ×36 fait 3 600) ; 0 sans gain ou sans mise, et
     * jamais plus que {@link Integer#MAX_VALUE}.
     */
    static int centiemes(long gain, long mise) {
        if (gain <= 0 || mise <= 0) {
            return 0;
        }
        try {
            return (int) Math.min(Integer.MAX_VALUE, Math.multiplyExact(gain, 100L) / mise);
        } catch (ArithmeticException tropGrand) {
            return Integer.MAX_VALUE;
        }
    }

    /** Le son du lancement, au joueur seul (l'animation du levier BDC sonne déjà pour tous). */
    public void lancement(Player joueur) {
        FilPrincipal.verifier("son du lancement d'une partie");
        this.plugin.sons().jouer(joueur, "lancement");
    }

    /** Le son de l'arrêt d'un rouleau, aux joueurs à {@code rendu.distance} blocs au plus de la machine. */
    public void arretRouleau(Machine machine, int rouleau) {
        FilPrincipal.verifier("son de l'arrêt d'un rouleau");
        try {
            for (Player proche : this.spectateurs.proches(machine.bloc(), this.plugin.settings().distanceRendu())) {
                this.plugin.sons().jouer(proche, "arret-rouleau");
            }
        } catch (RuntimeException e) {
            signaler("son de l'arrêt du rouleau " + rouleau + " de la machine " + machine.id(), e);
        }
    }

    /**
     * La fin d'une partie, son dernier rouleau posé. Au joueur s'il est en ligne : le titre et la ligne de son résultat sous
     * le viseur, et son son. Pour un gros gain, à la machine : les particules à tous les joueurs proches, lui compris, et le
     * son « gros-gain » aux autres (il l'a déjà) ; puis {@code info.gros-gain-ile} aux joueurs présents sur l'île, sauf lui.
     * Rien à la machine ni sur l'île quand la machine a été retirée pendant la partie.
     *
     * @param recordAvant le plus gros gain de la machine avant cette partie (le record est réglé au clic)
     */
    public void resultat(ServiceParties.Fin fin, long recordAvant) {
        FilPrincipal.verifier("résultat d'une partie");
        Machine machine = fin.machine();
        int centiemes = fin.tirage().multiplicateurCentiemes();
        Spectacle spectacle;
        Map<String, String> variables;
        try {
            spectacle = spectacle(fin.gain(), centiemes, recordAvant, this.plugin.settings().grosGainMultiplicateur());
            variables = Map.of("symboles", JeuMachineASous.symboles(fin.profil(), fin.tirage()), "gain", Prix.ecrire(fin.gain()),
                    "multiplicateur", JeuMachineASous.multiplicateur(centiemes));
        } catch (RuntimeException e) {
            signaler("résultat de la partie " + fin.partieId(), e);
            return;
        }
        Player joueur = this.plugin.getServer().getPlayer(fin.joueur());
        if (joueur != null) {
            try {
                Messages messages = this.plugin.messages();
                this.plugin.retours().resultat(joueur, messages.texte(spectacle.titre(), variables),
                        messages.texte(spectacle.sousTitre(), variables));
                this.plugin.sons().jouer(joueur, spectacle.son());
            } catch (RuntimeException e) {
                signaler("résultat de la partie " + fin.partieId() + " montré au joueur", e);
            }
        }
        if (!spectacle.grosGain() || machine.retiree()) {
            return;
        }
        grosGain(machine, fin.joueur(), () -> this.plugin.affichage().pointDesRouleaux(machine), variables.get("gain"),
                variables.get("multiplicateur"), "de la partie " + fin.partieId());
    }

    /**
     * End of a round for one player: title + line at his crosshair if online (Retours.resultat), his sound (spectacle with
     * multiplicateurCentiemes = gain × 100 / mise); a big win also gives the particles at RenduRoulette.pointDeLaBille (or the
     * block centre + 1 up), the « gros-gain » sound to proches and info.gros-gain-ile to the island; nothing at the table when retired.
     *
     * @param numero      le numéro sorti, lisible (« 17 noir »)
     * @param mise        tout ce que le joueur a misé sur la manche
     * @param gain        ce qu'il gagne, jetons compris (0 : perdu)
     * @param recordAvant le record de la table avant la manche pour qui l'a battu ; {@link Long#MAX_VALUE} pour les autres
     *                    (seul le plus gros gagnant lit « Nouveau record »)
     */
    public void resultatRoulette(Machine table, UUID joueur, String numero, long mise, long gain, long recordAvant) {
        FilPrincipal.verifier("résultat d'une manche de roulette");
        int centiemes;
        Spectacle spectacle;
        Map<String, String> variables;
        try {
            centiemes = centiemes(gain, mise);
            spectacle = spectacle(gain, centiemes, recordAvant, this.plugin.settings().grosGainMultiplicateur());
            variables = Map.of("numero", numero, "gain", Prix.ecrire(gain));
        } catch (RuntimeException e) {
            signaler("résultat de la manche de la table " + table.id() + " pour " + joueur, e);
            return;
        }
        Player present = this.plugin.getServer().getPlayer(joueur);
        if (present != null) {
            try {
                Messages messages = this.plugin.messages();
                this.plugin.retours().resultat(present, messages.texte(cleRoulette(spectacle.titre()), variables),
                        messages.texte(cleRoulette(spectacle.sousTitre()), variables));
                this.plugin.sons().jouer(present, spectacle.son());
            } catch (RuntimeException e) {
                signaler("résultat de la manche de la table " + table.id() + " montré à " + present.getName(), e);
            }
        }
        if (!spectacle.grosGain() || table.retiree()) {
            return;
        }
        grosGain(table, joueur, () -> this.plugin.renduRoulette().pointDeLaBille(table), variables.get("gain"),
                JeuMachineASous.multiplicateur(centiemes), "de la manche de la table " + table.id());
    }

    /**
     * La fête d'un gros gain, pour les deux jeux : les particules au {@code point} (sinon au-dessus du bloc) et le son
     * « gros-gain » aux joueurs proches, puis la ligne de l'île. Chaque moitié est gardée à part.
     */
    private void grosGain(Machine machine, UUID gagnant, Supplier<Optional<Location>> point, String gain, String multiplicateur,
                          String quoi) {
        try {
            feter(machine, gagnant, point.get().or(() -> centre(machine.bloc())));
        } catch (RuntimeException e) {
            signaler("gros gain " + quoi + " à la machine", e);
        }
        try {
            annoncerALIle(machine, gagnant, gain, multiplicateur);
        } catch (RuntimeException e) {
            signaler("gros gain " + quoi + " annoncé sur l'île", e);
        }
    }

    /** Les particules à tous les joueurs proches de la machine, le gagnant compris ; le son « gros-gain » aux autres. */
    private void feter(Machine machine, UUID gagnant, Optional<Location> point) {
        Settings settings = this.plugin.settings();
        for (Player proche : this.spectateurs.proches(machine.bloc(), settings.distanceRendu())) {
            point.ifPresent(lieu -> {
                proche.spawnParticle(Particle.TOTEM_OF_UNDYING, lieu, TOTEMS, 0.4, 0.6, 0.4, 0.3);
                proche.spawnParticle(Particle.FIREWORK, lieu, ETINCELLES, 0.3, 0.5, 0.3, 0.05);
            });
            if (!proche.getUniqueId().equals(gagnant)) {
                this.plugin.sons().jouer(proche, "gros-gain");
            }
        }
    }

    /** {@code info.gros-gain-ile} aux joueurs en ligne sur l'île de la machine, sauf le gagnant (il a son titre). */
    private void annoncerALIle(Machine machine, UUID gagnant, String gain, String multiplicateur) {
        String nom = this.plugin.getServer().getOfflinePlayer(gagnant).getName();
        if (nom == null) {
            // le serveur ne connaît pas le nom du gagnant (il vient pourtant de jouer) : pas de ligne qui ne dirait pas qui
            return;
        }
        Map<String, String> variables = Map.of("joueur", nom, "gain", gain, "multiplicateur", multiplicateur,
                "machine", MenuProprietaire.nom(this.plugin, machine));
        for (UUID id : this.plugin.acces().joueursDans(machine.ile())) {
            Player present = id.equals(gagnant) ? null : this.plugin.getServer().getPlayer(id);
            if (present != null) {
                this.plugin.messages().envoyer(present, "info.gros-gain-ile", variables);
            }
        }
    }

    /** Le centre du bloc de la machine, un bloc plus haut : là où vont les particules quand la machine n'a pas de vue. */
    private Optional<Location> centre(CleBloc bloc) {
        World monde = this.plugin.getServer().getWorld(bloc.monde());
        return monde == null ? Optional.empty() : Optional.of(new Location(monde, bloc.x() + 0.5, bloc.y() + 1.5, bloc.z() + 0.5));
    }

    private void signaler(String quoi, RuntimeException e) {
        if (!this.panneSignalee) {
            this.panneSignalee = true;
            this.plugin.getLogger().log(Level.WARNING, quoi + " pas fait, la partie est réglée quand même (signalé une seule fois)", e);
        }
    }
}
