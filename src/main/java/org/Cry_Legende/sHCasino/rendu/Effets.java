package org.Cry_Legende.sHCasino.rendu;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.jeux.sous.ProfilSous;
import org.Cry_Legende.sHCasino.jeux.sous.ResultatSous;
import org.Cry_Legende.sHCasino.machines.CleBloc;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.menus.MenuProprietaire;
import org.Cry_Legende.sHCasino.parties.JeuMachineASous;
import org.Cry_Legende.sHCasino.parties.Rafales;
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
 * joue, et pour une partie gagnée la fête de son palier à la machine ({@link Fete}) et, aux paliers annoncés, une ligne aux
 * joueurs de l'île.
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
     * La clé de messages.yml du résultat d'une partie gagnée à la machine à sous : {@code resultat.record} pour un nouveau
     * record de la machine quand le palier n'est pas annoncé à l'île ; sinon {@code resultat.<palier>} quand messages.yml
     * l'écrit ({@code ecrit} dit si sa ligne existe) ; sinon {@code resultat.gagne}. Sans palier : le record ou
     * {@code resultat.gagne}.
     */
    static String cleGain(Settings.Palier palier, long gain, long recordAvant, java.util.function.Predicate<String> ecrit) {
        return cleGain("resultat", palier, gain, recordAvant, ecrit);
    }

    /** Comme {@link #cleGain(Settings.Palier, long, long, java.util.function.Predicate)}, pour les textes d'un jeu : {@code prefixe}.record, .gagne, .<palier>. */
    static String cleGain(String prefixe, Settings.Palier palier, long gain, long recordAvant, java.util.function.Predicate<String> ecrit) {
        boolean record = recordAvant > 0 && gain > recordAvant;
        if (record && (palier == null || !palier.annonceIle())) {
            return prefixe + ".record";
        }
        if (palier != null && ecrit.test(prefixe + "." + palier.id() + ".sous-titre")) {
            return prefixe + "." + palier.id();
        }
        return prefixe + ".gagne";
    }

    /**
     * Une partie gagnée : elle rend au moins la mise. Un gain plus petit, la part d'une mise qu'un bac de la Cascade rend, n'est
     * pas un gain : ni fête, ni record, ni « Gagné » ; une machine à sous ne paie jamais moins que sa mise.
     */
    public static boolean gagne(long gain, long mise) {
        return gain > 0 && gain >= mise;
    }

    /**
     * La fin d'une partie, son dernier rouleau posé. Au joueur s'il est en ligne : le titre et la ligne de son résultat sous
     * le viseur (perdu, le palier de son gain, ou un nouveau record) ; perdu, le son « perte ». Gagnée, la fête de son palier
     * à la machine ({@link Fete}), avec ses sons, et {@code info.gros-gain-ile} aux joueurs présents sur l'île, sauf lui, pour
     * un palier annoncé. Rien à la machine ni sur l'île quand la machine a été retirée pendant la partie.
     *
     * @param recordAvant le plus gros gain de la machine avant cette partie (le record est réglé au clic)
     */
    public void resultat(ServiceParties.Fin fin, long recordAvant) {
        Map<String, String> variables;
        try {
            variables = Map.of("symboles", JeuMachineASous.symboles(fin.profil(ProfilSous.class), fin.tirage(ResultatSous.class)),
                    "gain", Prix.ecrire(fin.gain()), "multiplicateur",
                    JeuMachineASous.multiplicateur(fin.tirage().multiplicateurCentiemes()));
        } catch (RuntimeException e) {
            signaler("résultat de la partie " + fin.partieId(), e);
            return;
        }
        resultat(fin, recordAvant, "resultat", variables, null);
    }

    /**
     * La fin d'une partie de n'importe quel jeu à profil : comme {@link #resultat(ServiceParties.Fin, long)}, avec les textes de
     * {@code prefixe} dans messages.yml ({@code prefixe}.perdu, .rendu, .gagne, .record, .&lt;palier&gt;) et leurs {@code variables}.
     * Une partie qui rend une part de la mise sans la rendre toute dit {@code prefixe}.rendu : ni fête, ni record, ni gain à l'île.
     *
     * @param lieu d'où la fête part quand ce n'est pas une machine à sous ; null pour les rouleaux de la machine
     */
    public void resultat(ServiceParties.Fin fin, long recordAvant, String prefixe, Map<String, String> variables,
                         Supplier<Fete.Lieu> lieu) {
        resultat(fin, recordAvant, prefixe, variables, lieu, null);
    }

    /**
     * Comme {@link #resultat(ServiceParties.Fin, long, String, Map, Supplier)}, pour une bille d'une rafale ({@code rafale} non
     * nulle) : seule la tension de cette bille s'arrête, et sa fête ne coupe pas une plus grande qui tient la machine.
     */
    public void resultat(ServiceParties.Fin fin, long recordAvant, String prefixe, Map<String, String> variables,
                         Supplier<Fete.Lieu> lieu, Fete.Rafale rafale) {
        FilPrincipal.verifier("résultat d'une partie");
        Machine machine = fin.machine();
        int centiemes = fin.tirage().multiplicateurCentiemes();
        boolean gagne = gagne(fin.gain(), fin.mise());
        boolean rendu = fin.gain() > 0 && !gagne;
        Settings.Palier palier;
        String cle;
        try {
            Messages messages = this.plugin.messages();
            palier = gagne ? this.plugin.settings().fete().palier(centiemes) : null;
            cle = fin.gain() <= 0 ? prefixe + ".perdu" : rendu ? prefixe + ".rendu"
                    : cleGain(prefixe, palier, fin.gain(), recordAvant, ligne -> !messages.brut(ligne, Map.of()).isEmpty());
        } catch (RuntimeException e) {
            signaler("résultat de la partie " + fin.partieId(), e);
            return;
        }
        Player joueur = this.plugin.getServer().getPlayer(fin.joueur());
        // le titre d'un palier qui le fait attendre (titre-apres-ticks) : la fête le montre à son tick
        Runnable titreAttendu = null;
        if (joueur != null) {
            try {
                Messages messages = this.plugin.messages();
                net.kyori.adventure.text.Component titre = messages.texte(cle + ".titre", variables);
                net.kyori.adventure.text.Component sousTitre = messages.texte(cle + ".sous-titre", variables);
                if (gagne && palier != null && palier.titreApresTicks() > 0 && !machine.retiree()) {
                    java.util.UUID id = joueur.getUniqueId();
                    titreAttendu = () -> {
                        Player present = this.plugin.getServer().getPlayer(id);
                        if (present != null) {
                            this.plugin.retours().resultat(present, titre, sousTitre);
                        }
                    };
                } else {
                    this.plugin.retours().resultat(joueur, titre, sousTitre);
                }
                if (fin.gain() <= 0) {
                    this.plugin.sons().jouer(joueur, "perte");
                } else if (rendu) {
                    this.plugin.sons().jouer(joueur, "rendu");
                } else if (palier == null || palier.sons().isEmpty()) {
                    // sans son de palier, le son d'une partie gagnée
                    this.plugin.sons().jouer(joueur, "gain");
                }
            } catch (RuntimeException e) {
                signaler("résultat de la partie " + fin.partieId() + " montré au joueur", e);
            }
        }
        if (!gagne || palier == null || machine.retiree()) {
            // aucune fête ne reprend les symboles : la tension, s'il y en avait une, s'éteint ici
            finirTension(machine, rafale);
            return;
        }
        try {
            this.plugin.fete().lancer(machine, this.plugin.modeles().get(machine.modele()), fin.joueur(), palier, fin.gain(),
                    fin.tirage().combinaison(), titreAttendu, lieu == null ? null : lieu.get(), rafale);
        } catch (RuntimeException e) {
            signaler("fête de la partie " + fin.partieId(), e);
        }
        if (palier.annonceIle()) {
            try {
                annoncerALIle(machine, fin.joueur(), variables.get("gain"), variables.get("multiplicateur"));
            } catch (RuntimeException e) {
                signaler("gain de la partie " + fin.partieId() + " annoncé sur l'île", e);
            }
        }
    }

    private void finirTension(Machine machine, Fete.Rafale rafale) {
        if (rafale == null) {
            this.plugin.fete().finirTension(machine.id(), true);
        } else {
            this.plugin.fete().finirTension(machine.id(), true, rafale.proprietaireTension());
        }
    }

    /**
     * Le palier de fête d'un gain de cette bille d'une rafale ; null quand elle ne gagne pas (un bac sous la mise n'est pas un gain).
     */
    public static Settings.Palier palierDeLaBille(Settings.Fete fete, long gain, long mise, int centiemes) {
        return gagne(gain, mise) ? fete.palier(centiemes) : null;
    }

    /**
     * Vrai quand la bille d'une rafale fait sa fête entière : elle gagne et son palier est au moins {@code plancher}
     * ({@code cascade.rafale.fete-a-partir-de}). Dessous, elle n'a que son bac allumé et son son.
     */
    public static boolean feteEntiere(Settings.Palier palier, Settings.Palier plancher) {
        return palier != null && plancher != null && palier.aPartirDeCentiemes() >= plancher.aPartirDeCentiemes();
    }

    /**
     * La fin d'une bille d'une rafale. Une bille qui gagne au moins {@code plancher} fait sa fête entière, avec son titre
     * ({@link #resultat(ServiceParties.Fin, long, String, Map, Supplier, Fete.Rafale)}) ; toute autre n'ajoute rien à son bac
     * allumé et à son son (ni titre, ni ligne, ni son de résultat) : sa tension, s'il y en avait une, s'éteint. Son gain est
     * compté dans le total de la série, qu'{@link #bilanRafale} dit à la fin.
     *
     * @return vrai quand la fête entière est lancée
     */
    public boolean billeDeRafale(ServiceParties.Fin fin, long recordAvant, String prefixe, Map<String, String> variables,
                                 Supplier<Fete.Lieu> lieu, Fete.Rafale rafale, Settings.Palier plancher) {
        FilPrincipal.verifier("bille d'une rafale");
        Settings.Palier palier;
        try {
            palier = palierDeLaBille(this.plugin.settings().fete(), fin.gain(), fin.mise(), fin.tirage().multiplicateurCentiemes());
        } catch (RuntimeException e) {
            signaler("résultat de la bille " + fin.partieId(), e);
            return false;
        }
        if (!feteEntiere(palier, plancher)) {
            try {
                finirTension(fin.machine(), rafale);
            } catch (RuntimeException e) {
                signaler("tension de la bille " + fin.partieId(), e);
            }
            return false;
        }
        resultat(fin, recordAvant, prefixe, variables, lieu, rafale);
        return true;
    }

    /**
     * Le résultat d'une rafale, dit UNE fois : une ligne sous le viseur (sans titre) avec son total, la barre d'action qui le
     * comptait vidée, le son de son issue (perte, part rendue, gain) et une ligne dans le chat avec le gain et « (/money) » comme les
     * autres lignes de gain ; un gain que l'économie n'a pas versé tout de suite le dit. Rien quand le joueur est parti. Une rafale
     * perdue ne dit rien dans le chat (le résultat se lit sous le viseur), comme une bille perdue seule.
     */
    public void bilanRafale(Rafales.Bilan bilan) {
        FilPrincipal.verifier("résultat d'une rafale");
        Player joueur = this.plugin.getServer().getPlayer(bilan.joueur());
        if (joueur == null) {
            return;
        }
        try {
            Messages messages = this.plugin.messages();
            Rafales.Issue issue = bilan.issue();
            Map<String, String> variables = Map.of("billes", String.valueOf(bilan.billes()), "mise", Prix.ecrire(bilan.mise()),
                    "gain", Prix.ecrire(bilan.gagne()), "gardes", Prix.ecrire(bilan.gardes()));
            String cle = "resultat-rafale." + issue.cle();
            this.plugin.retours().barre(joueur, net.kyori.adventure.text.Component.empty());
            this.plugin.retours().resultat(joueur, messages.texte(cle + ".titre", variables), messages.texte(cle + ".sous-titre", variables));
            this.plugin.sons().jouer(joueur, switch (issue) {
                case PERDU -> "perte";
                case RENDU -> "rendu";
                case GAGNE -> "gain";
            });
            String chat = bilan.gardes() > 0 ? "alerte.cascade-rafale-garde" : switch (issue) {
                case PERDU -> "info.cascade-rafale-perdue";
                case RENDU -> "succes.cascade-rafale-rendue";
                case GAGNE -> "succes.cascade-rafale-gagnee";
            };
            messages.envoyer(joueur, chat, variables);
        } catch (RuntimeException e) {
            signaler("résultat de la rafale de " + bilan.joueur() + " sur la machine " + bilan.machine(), e);
        }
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
