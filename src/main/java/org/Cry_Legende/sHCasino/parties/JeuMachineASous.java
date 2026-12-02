package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.Permissions;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.bdc.Animation;
import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.Cry_Legende.sHCasino.jeux.sous.ProfilSous;
import org.Cry_Legende.sHCasino.jeux.sous.ResultatSous;
import org.Cry_Legende.sHCasino.machines.Jeu;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.rendu.SequenceRouleaux;
import org.bukkit.entity.Player;

import java.math.BigDecimal;
import java.util.Map;
import java.util.StringJoiner;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * La machine à sous jouée par un visiteur. Un clic passe la permission de jouer et la porte du temps de jeu
 * ({@code jouer.permission}), puis {@link ServiceParties} règle la partie tout entière ; une partie acceptée sonne au
 * joueur, lance l'animation du modèle et fait tourner les rouleaux, chaque arrêt sonnant aux joueurs proches. Quand le
 * dernier rouleau est posé, le joueur lit son résultat sous le viseur ({@link org.Cry_Legende.sHCasino.rendu.Effets}), un
 * gros gain se fête à la machine et sur l'île ; dans le chat, son gain une fois versé, ou le gain gardé pour sa prochaine
 * connexion (la ligne d'une partie perdue est livrée muette). Fil du serveur.
 *
 * <p>La fin n'écrit rien en base : une machine retirée pendant sa partie (île supprimée) paie quand même son gain, par
 * {@link ServiceParties}, et son joueur a sa ligne. Elle relit les étiquettes des machines de l'île (le record et la caisse
 * réglés au clic ne s'y montrent qu'à ce moment).
 */
public final class JeuMachineASous implements Jeu {

    private final SHCasino plugin;

    public JeuMachineASous(SHCasino plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return Modeles.MACHINE_A_SOUS;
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
        ProfilSous profil = profil(this.plugin.profilsSous(), machine.profil(), this.plugin.settings().profilSousParDefaut());
        if (profil == null) {
            // ne se voit pas : le profil par défaut est exigé au chargement de la configuration
            this.plugin.retours().refus(joueur, Refus.INDISPONIBLE, mise);
            return;
        }
        // le record d'avant la partie : la partie le règle au clic, sa fin dit s'il est battu
        long recordAvant = machine.record().gain();
        Settings settings = this.plugin.settings();
        // la partie finit quand le dernier rouleau est posé (la tension la rallonge), ou avec l'animation si elle dure plus
        ServiceParties.Resultat r = this.plugin.parties().jouer(joueur.getUniqueId(), machine, profil,
                ServiceParties.Regles.de(settings), tirage -> duree(modele, tirage, settings.rouleaux(),
                        tension(profil, tirage, settings.tension())), suites(recordAvant));
        if (!r.accepte()) {
            this.plugin.retours().refus(joueur, r.refus(), mise);
            return;
        }
        this.plugin.effets().lancement(joueur);
        Animation.partie(machine.bloc(), modele, cle -> this.plugin.getLogger().warning(this.plugin.messages().brut(cle,
                Map.of("modele", modele.id(), "animation", modele.animation()))),
                e -> this.plugin.getLogger().log(Level.WARNING, "animation de partie de " + modele.id()
                        + " pas jouée par BlockDisplayCreator, la partie se joue sans (signalé une seule fois)", e));
        ResultatSous tire = (ResultatSous) r.tirage();
        Settings.PalierTension tension = tension(profil, tire, settings.tension());
        int[] rouleaux = tire.rouleaux();
        this.plugin.affichage().lancer(machine, profil, tire, tension, rouleau -> {
            this.plugin.effets().arretRouleau(machine, rouleau);
            if (rouleau == 1 && tension != null) {
                // les deux premiers sont pareils et trois valent gros : la tension dure jusqu'à l'arrêt du troisième
                this.plugin.fete().tension(machine, modele, tension, SequenceRouleaux.arret(2, rouleaux, settings.rouleaux(), tension)
                        - SequenceRouleaux.arret(1, rouleaux, settings.rouleaux(), tension));
            }
        });
    }

    /**
     * Un tirage de ce profil dont le gain tombe dans ce palier de fête (pour l'aperçu du staff) : trois pareils d'abord, puis
     * deux pareils suivis d'un autre ; vide quand aucune combinaison du profil n'y tombe.
     */
    public static java.util.Optional<ResultatSous> tiragePourPalier(ProfilSous profil, Settings.Fete fete, String palier) {
        int n = profil.symboles().size();
        for (int s = 0; s < n; s++) {
            Settings.Palier atteint = fete.palier(profil.troisCentiemes(s));
            if (profil.troisCentiemes(s) > 0 && atteint != null && atteint.id().equals(palier)) {
                return java.util.Optional.of(new ResultatSous(new int[]{s, s, s}, profil.troisCentiemes(s),
                        "trois:" + profil.symboles().get(s).id()));
            }
        }
        for (int s = 0; s < n && n > 1; s++) {
            Settings.Palier atteint = fete.palier(profil.deuxCentiemes(s));
            if (profil.deuxCentiemes(s) > 0 && atteint != null && atteint.id().equals(palier)) {
                return java.util.Optional.of(new ResultatSous(new int[]{s, s, (s + 1) % n}, profil.deuxCentiemes(s),
                        "deux:" + profil.symboles().get(s).id()));
            }
        }
        return java.util.Optional.empty();
    }

    /**
     * Le palier de tension de ce tirage : les deux premiers rouleaux pareils, et trois de ce symbole valent au moins le premier
     * palier de tension (le gain possible) ; null sinon.
     */
    public static Settings.PalierTension tension(ProfilSous profil, ResultatSous tirage, Settings.Tension tension) {
        int[] rouleaux = tirage.rouleaux();
        if (rouleaux[0] != rouleaux[1]) {
            return null;
        }
        return tension.palier(profil.troisCentiemes(rouleaux[0]));
    }

    @Override
    public void retrait(Machine machine) {
        // une partie de machine à sous est réglée au clic : il n'y a rien à rendre, le gain dû suit son cours (R22)
    }

    /** @param recordAvant le plus gros gain de la machine avant la partie */
    private ServiceParties.Suites suites(long recordAvant) {
        return new ServiceParties.Suites() {
            @Override
            public void fin(ServiceParties.Fin fin) {
                finir(fin, () -> {
                    // le résultat sous le viseur, son son, et la fête d'un gros gain
                    plugin.effets().resultat(fin, recordAvant);
                    Player joueur = plugin.getServer().getPlayer(fin.joueur());
                    if (fin.gain() == 0 && joueur != null) {
                        plugin.messages().envoyer(joueur, "info.partie-perdue", variables(fin));
                    }
                }, ile -> plugin.caisseChangee(ile));
            }

            @Override
            public void versement(ServiceParties.Fin fin, boolean verse) {
                Player joueur = plugin.getServer().getPlayer(fin.joueur());
                if (joueur != null) {
                    plugin.messages().envoyer(joueur, verse ? "succes.partie-gagnee" : "alerte.gain-garde", variables(fin));
                }
            }
        };
    }

    /**
     * La fin d'une partie : le retour au joueur, puis les étiquettes de l'île relues (le record de la machine et la caisse,
     * réglés au clic, ne se montrent qu'une fois les rouleaux posés). L'île est relue même quand la machine a été retirée
     * pendant sa partie, et même si le retour au joueur lève : c'était peut-être la dernière machine qui tournait sur l'île,
     * et la couverture des autres resterait figée jusqu'à la fin d'une autre partie. La machine retirée n'est plus dans le
     * registre de l'île et n'a plus de vue : rien ne se dessine pour elle.
     */
    static void finir(ServiceParties.Fin fin, Runnable retour, Consumer<UUID> relireIle) {
        try {
            retour.run();
        } finally {
            relireIle.accept(fin.machine().ile());
        }
    }

    private static Map<String, String> variables(ServiceParties.Fin fin) {
        return Map.of("symboles", symboles(fin.profil(ProfilSous.class), fin.tirage(ResultatSous.class)), "gain", Prix.ecrire(fin.gain()),
                "multiplicateur", multiplicateur(fin.tirage().multiplicateurCentiemes()));
    }

    /**
     * Le profil de la machine, ou celui par défaut de son jeu quand l'équipe l'a retiré du fichier (R32) ; null quand
     * aucun des deux n'existe.
     */
    public static ProfilSous profil(Map<String, ProfilSous> profils, String demande, String defaut) {
        ProfilSous p = profils.get(demande);
        return p != null ? p : profils.get(defaut);
    }

    /**
     * La durée d'une partie, du clic à sa fin : le dernier rouleau posé ({@link SequenceRouleaux#duree}), ou la fin de
     * l'animation du modèle si elle dure plus (R30).
     */
    static int duree(Modele modele, ResultatSous tirage, Settings.Rouleaux rythme) {
        return duree(modele, tirage, rythme, null);
    }

    /** La durée d'une partie d'essai du staff (/shcasino fete) : celle d'une vraie partie pour ce tirage. */
    public static int dureeEssai(Modele modele, ResultatSous tirage, Settings.Rouleaux rythme, Settings.PalierTension tension) {
        return duree(modele, tirage, rythme, tension);
    }

    /** Comme {@link #duree(Modele, ResultatSous, Settings.Rouleaux)}, la tension du tirage rallongeant le troisième rouleau. */
    static int duree(Modele modele, ResultatSous tirage, Settings.Rouleaux rythme, Settings.PalierTension tension) {
        return Math.max(modele.dureeAnimationTicks(), SequenceRouleaux.duree(tirage.rouleaux(), rythme, tension));
    }

    /** Les noms des symboles des trois rouleaux, de gauche à droite. */
    public static String symboles(ProfilSous profil, ResultatSous tirage) {
        StringJoiner noms = new StringJoiner(" ");
        for (int i : tirage.rouleaux()) {
            noms.add(profil.symboles().get(i).nom());
        }
        return noms.toString();
    }

    /** Un multiplicateur en centièmes écrit à la française, sans zéros inutiles : 150 → « 1,5 », 500 → « 5 ». */
    public static String multiplicateur(int centiemes) {
        return ProfilInvalide.nombre(BigDecimal.valueOf(centiemes, 2));
    }
}
