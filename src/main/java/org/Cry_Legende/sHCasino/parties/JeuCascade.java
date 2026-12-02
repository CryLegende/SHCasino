package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.Permissions;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.bdc.Animation;
import org.Cry_Legende.sHCasino.jeux.ProfilJeu;
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.Cry_Legende.sHCasino.jeux.cascade.Chemin;
import org.Cry_Legende.sHCasino.jeux.cascade.ProfilCascade;
import org.Cry_Legende.sHCasino.jeux.cascade.ResultatCascade;
import org.Cry_Legende.sHCasino.machines.Jeu;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.rendu.Effets;
import org.Cry_Legende.sHCasino.rendu.Fete;
import org.Cry_Legende.sHCasino.rendu.RenduCascade;
import org.Cry_Legende.sHCasino.rendu.Retours;
import org.Cry_Legende.sHCasino.rendu.TrajetCascade;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;
import java.util.logging.Level;

/**
 * La Cascade jouée par un visiteur. Un clic passe la permission de jouer et la porte du temps de jeu ({@code jouer.permission}),
 * puis {@link ServiceParties} règle la partie tout entière : la bille et son bac sont tirés au clic, la mise prise et le gain dû
 * écrits d'un seul groupe. Une partie acceptée sonne au joueur, lance l'animation du modèle et lâche la bille, qui rebondit
 * jusqu'à son bac (sa tension rallonge les derniers rebonds). Quand elle est posée et que son bac a pulsé, le joueur lit son
 * résultat sous le viseur ({@link Effets}) : une partie qui rend moins que la mise dit ce qui revient, sans fête ; à partir de la
 * mise, la fête du palier du gain sort du bac. Dans le chat, son gain une fois versé, ou le gain gardé pour sa prochaine
 * connexion. Fil du serveur.
 *
 * <p>La fin n'écrit rien en base : une machine retirée pendant sa partie (île supprimée) paie quand même son gain, par
 * {@link ServiceParties}, et son joueur a sa ligne. Elle relit les étiquettes des machines de l'île.
 *
 * <p>En rafale ({@code cascade.rafale}) chaque clic lâche une bille tout de suite, même quand d'autres roulent encore, et un clic
 * maintenu en lâche une tous les {@code intervalle-ticks} : chaque bille est une partie à part de {@link ServiceParties}, mais
 * le joueur ne lit pas un résultat par bille. Une bille qui tombe alors que d'autres ont été lâchées allume son bac et sonne ; une
 * barre d'action compte les billes, la mise et le gain ; seule une bille qui gagne au moins {@code fete-a-partir-de} fait sa fête
 * entière ; la série finit {@code fin-serie-ticks} après sa dernière bille posée et dit alors son résultat une seule fois
 * ({@link Rafales}). Une bille qui tombe seule se joue exactement comme avant.
 */
public final class JeuCascade implements Jeu {

    /** Les clés de messages.yml des résultats d'une Cascade (resultat-cascade.perdu, .rendu, .gagne, .record, .&lt;palier&gt;). */
    public static final String RESULTATS = "resultat-cascade";

    private final SHCasino plugin;
    private final Rafales rafales = new Rafales(System::currentTimeMillis);

    public JeuCascade(SHCasino plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return Modeles.CASCADE;
    }

    @Override
    public void clic(Player joueur, Machine machine, Modele modele) {
        Map<String, String> mise = Map.of("mise", Prix.ecrire(machine.mise()));
        if (!joueur.hasPermission(Permissions.JOUER)) {
            this.plugin.retours().refus(joueur, Refus.PERMISSION, mise);
            return;
        }
        String porte = this.plugin.settings().permissionJouer();
        if (!porte.isEmpty() && !joueur.hasPermission(porte)) {
            this.plugin.retours().refus(joueur, Refus.PORTE, mise);
            return;
        }
        ProfilCascade profil = profil(this.plugin.profilsCascade(), machine.profil(), this.plugin.settings().profilCascadeParDefaut());
        if (profil == null || modele.cascade() == null) {
            // ne se voit pas : le profil par défaut est exigé au chargement de la configuration, le champ au chargement du modèle
            this.plugin.retours().refus(joueur, Refus.INDISPONIBLE, mise);
            return;
        }
        // le record d'avant la partie : la partie le règle au clic, sa fin dit s'il est battu
        long recordAvant = machine.record().gain();
        Settings settings = this.plugin.settings();
        Settings.Cascade.Rafale reglagesRafale = settings.cascade().rafale();
        UUID id = joueur.getUniqueId();
        // la série de ce joueur, quand une de ses billes roule encore : cette bille s'y ajoute
        Rafales.Serie avant = this.rafales.de(machine.id());
        boolean suite = reglagesRafale.actif() && avant != null && avant.joueur().equals(id) && avant.enVol() > 0;
        int pas = suite ? reglagesRafale.pasTicks() : settings.cascade().chute().pasTicks();
        TrajetCascade.Trajet[] trajets = new TrajetCascade.Trajet[1];
        // la partie finit quand la bille est posée et que son bac a fini de pulser (la tension la rallonge), ou avec l'animation
        ServiceParties.Resultat r = this.plugin.parties().jouer(id, machine, profil, ServiceParties.Regles.deCascade(settings),
                tirage -> duree(modele, trajets[0] = trajet(modele, profil, tirage, settings, pas)), suites(recordAvant));
        if (!r.accepte()) {
            refuser(joueur, r.refus(), mise, avant);
            return;
        }
        this.plugin.effets().lancement(joueur);
        Rafales.Lancement lancement = this.rafales.lancer(id, machine.id(), r.mise());
        if (lancement.precedent() != null) {
            // la machine était libre et un autre joueur la prend : le résultat de celui d'avant se dit tout de suite
            this.plugin.effets().bilanRafale(lancement.precedent());
        }
        Rafales.Serie serie = lancement.serie();
        animer(machine, modele, serie, suite);
        ResultatCascade tire = (ResultatCascade) r.tirage();
        TrajetCascade.Trajet trajet = trajets[0];
        long partie = r.partieId();
        this.plugin.renduCascade().lancer(machine, modele, profil, tire, trajet, (rang, lieu) -> {
            TrajetCascade.Tension tension = trajet.tension();
            if (tension != null && rang == tension.rangee()) {
                // la bille peut encore gagner gros : le cœur bat et le modèle s'agite jusqu'à ce qu'elle n'en ait plus la chance ;
                // une seule tension à la fois sur la machine, que cette bille tient ou rejoint
                this.plugin.fete().tension(machine, modele, tension.palier(), Math.max(1, tension.fin() - tension.debut()), lieu, partie);
            }
        }, new RenduCascade.Lacher(() -> this.rafales.enRafale(machine.id()),
                hauteurDuBac(profil, tire.bac(), reglagesRafale.bacSon().hauteur(), reglagesRafale.bacHauteurFin())));
        if (serie.rafale()) {
            barre(joueur, serie);
        }
    }

    /**
     * L'animation de clic du modèle (le levier, le bouton). Une bille qui part seule la joue toujours, comme avant, et coupe celle
     * d'une fête ou d'une tension qui jouait encore. Une bille lâchée pendant qu'une autre roule ne la rejoue que quand le modèle
     * n'en joue plus aucune : ni le clic précédent, ni une fête, ni une tension n'est coupé.
     */
    private void animer(Machine machine, Modele modele, Rafales.Serie serie, boolean suite) {
        long maintenant = System.currentTimeMillis();
        if (suite && (serie.animationJusqua() > maintenant || this.plugin.fete().animationEnCours(machine.id()))) {
            return;
        }
        boolean joue = Animation.partie(machine.bloc(), modele, cle -> this.plugin.getLogger().warning(this.plugin.messages().brut(cle,
                Map.of("modele", modele.id(), "animation", modele.animation()))),
                e -> this.plugin.getLogger().log(Level.WARNING, "animation de partie de " + modele.id()
                        + " pas jouée par BlockDisplayCreator, la partie se joue sans (signalé une seule fois)", e));
        if (joue) {
            serie.animationJusqua(maintenant + modele.dureeAnimationTicks() * 50L);
            this.plugin.fete().animationRemplacee(machine.id());
        }
    }

    /**
     * Un clic refusé. Pendant la rafale de ce joueur, un refus qu'il a déjà lu depuis sa dernière bille (la caisse vide, son solde
     * trop bas) ne se remontre pas, quel que soit le nombre de clics que le jeu répète : une seule fois.
     */
    private void refuser(Player joueur, Refus refus, Map<String, String> mise, Rafales.Serie serie) {
        if (!refus.muet() && serie != null && serie.joueur().equals(joueur.getUniqueId()) && serie.refusDit(refus)) {
            return;
        }
        this.plugin.retours().refus(joueur, refus, mise);
    }

    /** La barre d'action de la rafale : « 7 billes • misé 35 000 • gagné 31 200 ». */
    private void barre(Player joueur, Rafales.Serie serie) {
        this.plugin.retours().barre(joueur, this.plugin.messages().texte("rafale.barre", Map.of("billes", String.valueOf(serie.billes()),
                "mise", Prix.ecrire(serie.mise()), "gain", Prix.ecrire(serie.gagne()))));
    }

    /**
     * Contrôle la fin de la rafale de cette machine ({@code fin-serie-ticks} après sa dernière bille posée) : son résultat se dit
     * une seule fois quand plus rien ne roule, qu'aucune bille n'est venue depuis et que le titre d'une fête a fini de se lire.
     */
    private void controler(long machine, int version) {
        Rafales.Controle controle = this.rafales.verifier(machine, version);
        if (controle.bilan() != null) {
            this.plugin.effets().bilanRafale(controle.bilan());
        } else if (controle.attendre() > 0) {
            planifier(controle.attendre(), () -> controler(machine, version));
        }
    }

    private void planifier(int ticks, Runnable action) {
        try {
            this.plugin.planificateur().apres(ticks, action);
        } catch (RuntimeException arret) {
            // le plugin s'arrête : le résultat de la rafale ne se dira pas, ses billes sont réglées et payées
        }
    }

    /** Le trajet de la bille de cette partie : calculé au clic pour sa durée, puis pour l'animer (le même, rien n'est tiré). */
    public static TrajetCascade.Trajet trajet(Modele modele, ProfilCascade profil, ResultatCascade tirage, Settings settings) {
        return trajet(modele, profil, tirage, settings, settings.cascade().chute().pasTicks());
    }

    /** Comme {@link #trajet(Modele, ProfilCascade, ResultatCascade, Settings)}, la bille changeant de place tous les {@code pas} ticks. */
    public static TrajetCascade.Trajet trajet(Modele modele, ProfilCascade profil, ResultatCascade tirage, Settings settings, int pas) {
        return TrajetCascade.calculer(modele.cascade(), tirage, profil, settings.cascade(), settings.tension(), pas);
    }

    /**
     * La hauteur du son d'une bille qui tombe dans ce bac pendant une rafale : elle monte avec le multiplicateur du bac, de
     * {@code min} pour celui qui paie le moins à {@code max} pour celui qui paie le plus, d'un pas égal entre deux multiplicateurs
     * différents du profil (les bacs d'un même multiplicateur sonnent pareil).
     */
    public static float hauteurDuBac(ProfilCascade profil, int bac, float min, float max) {
        TreeSet<Integer> distincts = new TreeSet<>(profil.multiplicateurs());
        if (distincts.size() < 2) {
            return min;
        }
        int rang = distincts.headSet(profil.multiplicateurCentiemes(bac)).size();
        return (float) Math.min(max, min + (double) (max - min) * rang / (distincts.size() - 1));
    }

    /** La durée d'une partie, du clic à sa fin : la bille posée et son bac pulsé, ou la fin de l'animation du modèle si elle dure plus. */
    public static int duree(Modele modele, TrajetCascade.Trajet trajet) {
        return Math.max(modele.dureeAnimationTicks(), trajet.fin());
    }

    /**
     * Le profil de la machine, ou celui par défaut de son jeu quand l'équipe l'a retiré du fichier ; null quand aucun des deux
     * n'existe.
     */
    public static ProfilCascade profil(Map<String, ProfilCascade> profils, String demande, String defaut) {
        ProfilCascade p = profils.get(demande);
        return p != null ? p : profils.get(defaut);
    }

    /**
     * Une partie de ce profil dont le gain tombe dans ce palier de fête (pour l'aperçu du staff) : le bac le plus probable parmi
     * ceux qui rendent au moins la mise et atteignent ce palier et pas le suivant, et un chemin au hasard qui y mène ; vide quand
     * aucun bac du profil n'y tombe.
     */
    public static Optional<ResultatCascade> tiragePourPalier(ProfilCascade profil, Settings.Fete fete, String palier, Tirage tirage) {
        int meilleur = -1;
        for (int bac = 0; bac < Chemin.BACS; bac++) {
            int centiemes = profil.multiplicateurCentiemes(bac);
            Settings.Palier atteint = centiemes >= 100 ? fete.palier(centiemes) : null;
            if (atteint != null && atteint.id().equals(palier) && (meilleur < 0 || profil.chance(bac) > profil.chance(meilleur))) {
                meilleur = bac;
            }
        }
        if (meilleur < 0) {
            return Optional.empty();
        }
        // les rebonds à droite posés en tête, puis mélangés : chaque chemin du bac a la même chance
        boolean[] droites = new boolean[Chemin.RANGEES];
        for (int i = 0; i < meilleur; i++) {
            droites[i] = true;
        }
        for (int i = droites.length - 1; i > 0; i--) {
            int j = tirage.entier(i + 1);
            boolean garde = droites[i];
            droites[i] = droites[j];
            droites[j] = garde;
        }
        return Optional.of(new ResultatCascade(droites, meilleur, profil.multiplicateurCentiemes(meilleur)));
    }

    @Override
    public void retrait(Machine machine) {
        // une partie de Cascade est réglée au clic : il n'y a rien à rendre, le gain dû suit son cours
    }

    /** @param recordAvant le plus gros gain de la machine avant la partie */
    private ServiceParties.Suites suites(long recordAvant) {
        return new ServiceParties.Suites() {
            /** La série de cette bille quand elle tombe pendant une rafale ; null quand elle tombe seule. */
            private Rafales.Serie rafale;

            @Override
            public void fin(ServiceParties.Fin fin) {
                JeuMachineASous.finir(fin, () -> {
                    Rafales.Posee posee = rafales.poser(fin.joueur(), fin.machine().id(), fin.gain());
                    if (posee.seule()) {
                        finSeule(fin, recordAvant);
                    } else {
                        this.rafale = posee.serie();
                        finEnRafale(fin, recordAvant, posee.serie());
                    }
                }, ile -> plugin.caisseChangee(ile));
            }

            @Override
            public void versement(ServiceParties.Fin fin, boolean verse) {
                Player joueur = plugin.getServer().getPlayer(fin.joueur());
                if (joueur == null) {
                    return;
                }
                if (this.rafale != null && verse) {
                    // le gain est compté dans le résultat de la rafale, qui le dit une seule fois
                    return;
                }
                if (this.rafale != null && !this.rafale.terminee()) {
                    // la rafale dira qu'une part du gain est gardée pour la prochaine connexion
                    this.rafale.garder(fin.gain());
                    return;
                }
                String cle = !verse ? "alerte.cascade-gain-garde"
                        : Effets.gagne(fin.gain(), fin.mise()) ? "succes.cascade-gagnee" : "succes.cascade-rendue";
                plugin.messages().envoyer(joueur, cle, variables(fin));
            }
        };
    }

    /** Une bille tombée seule : sous le viseur son résultat, son son, la fête d'un gain ; dans le chat, comme avant. */
    private void finSeule(ServiceParties.Fin fin, long recordAvant) {
        // le résultat sous le viseur, son son, et la fête d'un gain : les pièces sortent du bac où la bille est tombée
        ResultatCascade tirage = fin.tirage(ResultatCascade.class);
        plugin.effets().resultat(fin, recordAvant, RESULTATS, variables(fin),
                () -> plugin.renduCascade().lieuDeFete(fin.machine(), tirage.bac()).orElse(null));
        Player joueur = plugin.getServer().getPlayer(fin.joueur());
        if (fin.gain() == 0 && joueur != null) {
            plugin.messages().envoyer(joueur, "info.cascade-perdue", variables(fin));
        }
    }

    /**
     * Une bille tombée pendant une rafale : rien sous le viseur ni dans le chat, son bac s'est allumé et a sonné ; sa fête entière
     * seulement quand elle gagne au moins {@code fete-a-partir-de}. Son gain entre dans le total de la barre d'action, et la fin de
     * la rafale se contrôle {@code fin-serie-ticks} plus tard.
     */
    private void finEnRafale(ServiceParties.Fin fin, long recordAvant, Rafales.Serie serie) {
        Settings settings = plugin.settings();
        Settings.Cascade.Rafale reglages = settings.cascade().rafale();
        ResultatCascade tirage = fin.tirage(ResultatCascade.class);
        Settings.Palier plancher = settings.fete().paliers().stream().filter(p -> p.id().equals(reglages.feteAPartirDe()))
                .findFirst().orElse(null);
        try {
            boolean fete = plugin.effets().billeDeRafale(fin, recordAvant, RESULTATS, variables(fin),
                    () -> plugin.renduCascade().lieuDeFete(fin.machine(), tirage.bac()).orElse(null),
                    new Fete.Rafale(fin.partieId(), reglages.piecesMax()), plancher);
            if (fete) {
                // la rafale ne dit pas son résultat par-dessus le titre de cette fête : elle attend qu'il ait fini de se lire
                Settings.Palier palier = Effets.palierDeLaBille(settings.fete(), fin.gain(), fin.mise(),
                        fin.tirage().multiplicateurCentiemes());
                serie.attendreJusqua(System.currentTimeMillis() + (palier.titreApresTicks() + Retours.DUREE_RESULTAT_TICKS) * 50L);
            }
        } finally {
            Player joueur = plugin.getServer().getPlayer(fin.joueur());
            if (joueur != null) {
                barre(joueur, serie);
            }
            int version = rafales.version(serie);
            long machine = fin.machine().id();
            planifier(reglages.finSerieTicks(), () -> controler(machine, version));
        }
    }

    /** {bac} de 1 à 9, {gain} ce que la partie rend, {multiplicateur} le gain du bac en multiple de la mise, {mise}. */
    private static Map<String, String> variables(ServiceParties.Fin fin) {
        ResultatCascade tirage = fin.tirage(ResultatCascade.class);
        return Map.of("bac", String.valueOf(tirage.bac() + 1), "gain", Prix.ecrire(fin.gain()), "mise", Prix.ecrire(fin.mise()),
                "multiplicateur", multiplicateur(tirage.multiplicateurCentiemes()));
    }

    /** Un multiplicateur en centièmes écrit à la française, sans zéros inutiles : 30 → « 0,3 », 1100 → « 11 ». */
    public static String multiplicateur(int centiemes) {
        return ProfilJeu.ecrireMultiplicateur(centiemes);
    }
}
