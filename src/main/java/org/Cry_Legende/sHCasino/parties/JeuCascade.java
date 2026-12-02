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
import org.Cry_Legende.sHCasino.rendu.TrajetCascade;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.Optional;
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
 */
public final class JeuCascade implements Jeu {

    /** Les clés de messages.yml des résultats d'une Cascade (resultat-cascade.perdu, .rendu, .gagne, .record, .&lt;palier&gt;). */
    public static final String RESULTATS = "resultat-cascade";

    private final SHCasino plugin;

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
        // la partie finit quand la bille est posée et que son bac a fini de pulser (la tension la rallonge), ou avec l'animation
        ServiceParties.Resultat r = this.plugin.parties().jouer(joueur.getUniqueId(), machine, profil,
                ServiceParties.Regles.de(settings), tirage -> duree(modele, trajet(modele, profil, tirage, settings)),
                suites(recordAvant));
        if (!r.accepte()) {
            this.plugin.retours().refus(joueur, r.refus(), mise);
            return;
        }
        this.plugin.effets().lancement(joueur);
        Animation.partie(machine.bloc(), modele, cle -> this.plugin.getLogger().warning(this.plugin.messages().brut(cle,
                Map.of("modele", modele.id(), "animation", modele.animation()))),
                e -> this.plugin.getLogger().log(Level.WARNING, "animation de partie de " + modele.id()
                        + " pas jouée par BlockDisplayCreator, la partie se joue sans (signalé une seule fois)", e));
        ResultatCascade tire = (ResultatCascade) r.tirage();
        TrajetCascade.Trajet trajet = trajet(modele, profil, tire, settings);
        this.plugin.renduCascade().lancer(machine, modele, profil, tire, trajet, rang -> {
            TrajetCascade.Tension tension = trajet.tension();
            if (tension != null && rang == tension.rangee()) {
                // la bille peut encore gagner gros : le cœur bat et le modèle s'agite jusqu'à ce qu'elle n'en ait plus la chance
                Location lieu = this.plugin.renduCascade().pointDeLaBille(machine).orElse(null);
                this.plugin.fete().tension(machine, modele, tension.palier(), Math.max(1, tension.fin() - tension.debut()), lieu);
            }
        });
    }

    /** Le trajet de la bille de cette partie : calculé au clic pour sa durée, puis pour l'animer (le même, rien n'est tiré). */
    public static TrajetCascade.Trajet trajet(Modele modele, ProfilCascade profil, ResultatCascade tirage, Settings settings) {
        return TrajetCascade.calculer(modele.cascade(), tirage, profil, settings.cascade(), settings.tension());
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
            @Override
            public void fin(ServiceParties.Fin fin) {
                JeuMachineASous.finir(fin, () -> {
                    // le résultat sous le viseur, son son, et la fête d'un gain : les pièces sortent du bac où la bille est tombée
                    ResultatCascade tirage = fin.tirage(ResultatCascade.class);
                    plugin.effets().resultat(fin, recordAvant, RESULTATS, variables(fin),
                            () -> plugin.renduCascade().lieuDeFete(fin.machine(), tirage.bac()).orElse(null));
                    Player joueur = plugin.getServer().getPlayer(fin.joueur());
                    if (fin.gain() == 0 && joueur != null) {
                        plugin.messages().envoyer(joueur, "info.cascade-perdue", variables(fin));
                    }
                }, ile -> plugin.caisseChangee(ile));
            }

            @Override
            public void versement(ServiceParties.Fin fin, boolean verse) {
                Player joueur = plugin.getServer().getPlayer(fin.joueur());
                if (joueur == null) {
                    return;
                }
                String cle = !verse ? "alerte.cascade-gain-garde"
                        : Effets.gagne(fin.gain(), fin.mise()) ? "succes.cascade-gagnee" : "succes.cascade-rendue";
                plugin.messages().envoyer(joueur, cle, variables(fin));
            }
        };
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
