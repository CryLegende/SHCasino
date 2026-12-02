package org.Cry_Legende.sHCasino.parties;

import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.Permissions;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.bdc.Animation;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.Roue;
import org.Cry_Legende.sHCasino.machines.Jeu;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.menus.MenuTapis;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.roulette.Tour;
import org.Cry_Legende.sHCasino.roulette.ToursRoulette;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * La roulette jouée par les visiteurs. Un clic sur une table ouverte passe la permission de jouer, la porte du temps de jeu
 * et la garde du clic maintenu, puis ouvre au joueur son tapis de mise ({@link MenuTapis}), où chaque jeton passe par
 * {@link ToursRoulette}. Les étapes d'une manche arrivent ici ({@link ToursRoulette.Suites}) et deviennent ce que les
 * joueurs voient et lisent : tapis redessinés, tapis fermés à « Rien ne va plus », animation de la roue et son, la bille,
 * l'étiquette et le numéro sorti ({@link org.Cry_Legende.sHCasino.rendu.RenduRoulette}), le résultat sous le viseur de chaque
 * joueur, lignes de chat. Rien ici ne touche à l'argent. Fil du serveur.
 */
public final class JeuRoulette implements Jeu, ToursRoulette.Suites {

    /** La couleur d'un numéro sorti quand le règlement de sa manche n'est plus là (la manche est revenue au repos). */
    private static final Roue EUROPEENNE = Roue.europeenne();

    private final SHCasino plugin;
    /**
     * Les tapis ouverts, par table puis par joueur. Aucun écouteur de fermeture : un tapis que son joueur n'a plus devant lui
     * part au passage suivant sur sa table.
     */
    private final Map<Long, Map<UUID, MenuTapis>> tapis = new HashMap<>();

    public JeuRoulette(SHCasino plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return Modeles.ROULETTE;
    }

    /**
     * Un visiteur sur une table ouverte : permission, porte du temps de jeu, clic maintenu ignoré, « Rien ne va plus »
     * pendant la bille et le numéro sorti ; sinon son tapis s'ouvre, au profil de la manche en cours de mises, ou à celui de
     * la table. Un modèle sans roue ni bille (son jeu a changé dans modeles.yml) n'est pas disponible.
     */
    @Override
    public void clic(Player joueur, Machine table, Modele modele) {
        Map<String, String> mise = Map.of("mise", Prix.ecrire(table.mise()));
        if (!joueur.hasPermission(Permissions.JOUER)) {
            this.plugin.retours().refus(joueur, Refus.PERMISSION, mise);
            return;
        }
        Settings settings = this.plugin.settings();
        String porte = settings.permissionJouer();
        if (!porte.isEmpty() && !joueur.hasPermission(porte)) {
            this.plugin.retours().refus(joueur, Refus.PORTE, mise);
            return;
        }
        if (!this.plugin.confirmations().compte(joueur.getUniqueId(), table.id(), settings.clicMaintenuMs(), settings.relacheMs())) {
            return;
        }
        ProfilRoulette profilTable = profil(this.plugin.profilsRoulette(), modele, table.profil(), settings.profilRouletteParDefaut());
        ToursRoulette tours = this.plugin.tours();
        if (profilTable == null || modele.bille() == null || tours == null) {
            this.plugin.retours().refus(joueur, Refus.INDISPONIBLE, mise);
            return;
        }
        Tour tour = tours.de(table).orElse(null);
        Tour.Phase phase = tour == null ? Tour.Phase.ATTENTE : tour.phase();
        if (phase == Tour.Phase.TIRAGE || phase == Tour.Phase.RESULTAT) {
            this.plugin.retours().refus(joueur, Refus.MISES_FERMEES, mise);
            return;
        }
        ProfilRoulette profil = phase == Tour.Phase.MISES ? tour.profil() : profilTable;
        MenuTapis menu = new MenuTapis(this.plugin, table, modele, profil, joueur.getUniqueId());
        this.tapis.computeIfAbsent(table.id(), id -> new HashMap<>()).put(joueur.getUniqueId(), menu);
        menu.ouvrir(joueur);
        this.plugin.sons().jouer(joueur, "navigation");
    }

    /** La table s'en va : sa manche en cours de mises rend ses jetons ({@link ToursRoulette#retrait}), ses tapis se ferment. */
    @Override
    public void retrait(Machine table) {
        ToursRoulette tours = this.plugin.tours();
        if (tours != null) {
            tours.retrait(table);
        }
        fermerTapis(table);
    }

    /** Ferme chaque tapis ouvert sur cette table (table fermée, « Rien ne va plus », table partie). */
    public void fermerTapis(Machine table) {
        Map<UUID, MenuTapis> ouverts = this.tapis.remove(table.id());
        if (ouverts == null) {
            return;
        }
        for (Map.Entry<UUID, MenuTapis> ouvert : ouverts.entrySet()) {
            Player joueur = this.plugin.getServer().getPlayer(ouvert.getKey());
            if (joueur == null || !devant(joueur, ouvert.getValue())) {
                continue;
            }
            try {
                joueur.closeInventory();
            } catch (RuntimeException e) {
                this.plugin.getLogger().log(Level.WARNING, "tapis de " + joueur.getName() + " sur la table " + table.id()
                        + " pas fermé", e);
            }
        }
    }

    /** Un réglage vient d'être fait sur cette table : ses tapis ouverts se redessinent aux réglages d'à présent. */
    public void redessinerTapis(Machine table) {
        for (MenuTapis menu : ouverts(table)) {
            menu.dessiner();
        }
    }

    /** Un rechargement vient de relire les fichiers : tous les tapis ouverts se redessinent aux réglages relus. */
    public void redessinerTousLesTapis() {
        List<Machine> tables = this.tapis.values().stream().flatMap(parJoueur -> parJoueur.values().stream())
                .map(MenuTapis::table).distinct().toList();
        for (Machine table : tables) {
            redessinerTapis(table);
        }
    }

    /**
     * Le profil de la table s'il existe et tient sur la roue de son modèle ({@link Modeles#profilsPossibles}), sinon celui
     * par défaut s'il y tient ; null quand aucun ne tient (un modèle sans roue n'en a aucun).
     */
    public static ProfilRoulette profil(Map<String, ProfilRoulette> profils, Modele modele, String demande, String defaut) {
        if (modele == null) {
            return null;
        }
        List<String> possibles = Modeles.profilsPossibles(modele, profils);
        if (possibles.contains(demande)) {
            return profils.get(demande);
        }
        return possibles.contains(defaut) ? profils.get(defaut) : null;
    }

    /** De « Rien ne va plus » à la bille tombée (R2) : l'animation BDC de la roue, puis le roulement de la bille. */
    public static int dureeTirage(Modele modele, Settings.Bille bille) {
        return modele.dureeAnimationTicks() + bille.roulementTicks();
    }

    /** « 17 noir », « 0 vert » : le numéro et le mot de sa couleur (messages.yml, noms.couleurs ; vide, le numéro seul). */
    static String numeroLisible(Messages messages, Roue.Couleur couleur, String numero) {
        String mot = messages.brut("noms.couleurs." + couleur.name().toLowerCase(Locale.ROOT), Map.of());
        return mot.isEmpty() ? numero : numero + " " + mot;
    }

    // --- ce qui se montre d'une manche ---------------------------------------------------------------------------------

    /**
     * Un jeton posé ou repris : le tapis de ce joueur se redessine, les autres tapis de la table relisent leur en-tête ; la
     * caisse a réservé ou rendu sa part, les étiquettes de l'île se relisent (la table elle-même : son décompte).
     */
    @Override
    public void mises(Tour tour, UUID joueur) {
        for (MenuTapis menu : ouverts(tour.table())) {
            if (menu.joueur().equals(joueur)) {
                menu.dessiner();
            } else {
                menu.entete();
            }
        }
        this.plugin.caisseChangee(tour.table().ile());
        // le premier jeton ouvre la manche : son décompte en grand et la barre d'objets du joueur n'attendent pas la première seconde
        this.plugin.renduRoulette().mises(tour.table(), tour, joueur);
    }

    /**
     * Une seconde de moins : l'en-tête des tapis, l'étiquette de la table, le décompte en grand au-dessus de la roue, la barre
     * d'objets des joueurs de la manche (où qu'ils soient) et des joueurs proches, le tic des dernières secondes.
     */
    @Override
    public void seconde(Tour tour) {
        for (MenuTapis menu : ouverts(tour.table())) {
            menu.entete();
        }
        this.plugin.renduRoulette().seconde(tour.table(), tour);
    }

    /**
     * « Rien ne va plus » : les tapis se ferment, la roue tourne, ceux qui sont près l'entendent, la bille part à contre-sens
     * et l'étiquette le dit. Le numéro, lui, ne se montre qu'à la chute de la bille.
     */
    @Override
    public void tirage(Tour tour) {
        Machine table = tour.table();
        fermerTapis(table);
        Modele modele = this.plugin.modeles().get(table.modele());
        if (modele != null) {
            Animation.partie(table.bloc(), modele, cle -> this.plugin.getLogger().warning(this.plugin.messages().brut(cle,
                    Map.of("modele", modele.id(), "animation", modele.animation()))),
                    e -> this.plugin.getLogger().log(Level.WARNING, "animation de la roue de " + modele.id()
                            + " pas jouée par BlockDisplayCreator, la manche se joue sans (signalé une seule fois)", e));
        }
        for (Player proche : this.plugin.spectateurs().proches(table.bloc(), this.plugin.settings().distanceRendu())) {
            this.plugin.sons().jouer(proche, "rien-ne-va-plus");
        }
        this.plugin.renduRoulette().lancer(table, tour, modele);
        this.plugin.renduRoulette().tableChangee(table);
    }

    /**
     * La bille est tombée : le numéro se montre en grand ; chaque joueur de la manche lit son résultat sous le viseur (seul le
     * plus gros gagnant, s'il bat le record de la table, lit « Nouveau record »), ceux qui ne gagnent rien leur ligne de chat
     * (muette par défaut) ; puis les étiquettes de l'île se relisent : la caisse réglée à « Rien ne va plus » se montre.
     */
    @Override
    public void resultat(Tour tour) {
        Machine table = tour.table();
        this.plugin.renduRoulette().resultat(table, tour);
        ToursRoulette.Reglement reglement = tour.reglement();
        if (reglement == null) {
            return;
        }
        String numero = numeroLisible(this.plugin.messages(), reglement.couleur(), reglement.numero());
        Map<String, String> v = Map.of("numero", numero);
        for (Map.Entry<UUID, Long> mise : reglement.mises().entrySet()) {
            UUID joueur = mise.getKey();
            long gain = reglement.gains().getOrDefault(joueur, 0L);
            Player present = gain > 0 ? null : this.plugin.getServer().getPlayer(joueur);
            if (present != null) {
                this.plugin.messages().envoyer(present, "info.manche-perdue", v);
            }
            this.plugin.effets().resultatRoulette(table, joueur, numero, mise.getValue(), gain,
                    recordAvant(reglement, joueur));
        }
        if (!table.retiree()) {
            this.plugin.caisseChangee(table.ile());
        }
    }

    /** Le record d'avant pour qui l'a battu ; {@link Long#MAX_VALUE} pour les autres : eux ne lisent jamais « Nouveau record ». */
    static long recordAvant(ToursRoulette.Reglement reglement, UUID joueur) {
        return joueur.equals(reglement.recordJoueur()) ? reglement.recordAvant() : Long.MAX_VALUE;
    }

    /** Le gain d'un gagnant, versé ou gardé pour sa prochaine connexion. */
    @Override
    public void versement(Tour tour, UUID joueur, long gain, boolean verse) {
        Player present = this.plugin.getServer().getPlayer(joueur);
        if (present != null) {
            this.plugin.messages().envoyer(present, verse ? "succes.manche-gagnee" : "alerte.manche-gain-garde",
                    Map.of("numero", dernierNumero(tour), "gain", Prix.ecrire(gain)));
        }
    }

    /** Des jetons rendus : la ligne « Manche annulée » pour une manche annulée, et ce qui est gardé pour la connexion. */
    @Override
    public void rendus(Tour tour, UUID joueur, long verse, long garde, boolean annulee) {
        Player present = this.plugin.getServer().getPlayer(joueur);
        if (present == null) {
            return;
        }
        if (annulee && verse > 0) {
            this.plugin.messages().envoyer(present, "info.jetons-rendus", Map.of("montant", Prix.ecrire(verse)));
        }
        if (garde > 0) {
            this.plugin.messages().envoyer(present, "alerte.jetons-gardes", Map.of("montant", Prix.ecrire(garde)));
        }
    }

    /**
     * Retour au repos. Les tapis encore ouverts (dernier jeton repris, manche annulée par une panne) se redessinent : leur
     * en-tête ne reste pas sur un décompte arrêté, leurs jetons rendus ne s'y montrent plus. Le numéro sorti s'en va, les
     * étiquettes de l'île se relisent.
     */
    @Override
    public void attente(Tour tour) {
        for (MenuTapis menu : ouverts(tour.table())) {
            menu.dessiner();
        }
        Machine table = tour.table();
        this.plugin.renduRoulette().attente(table, tour);
        if (!table.retiree()) {
            // la table n'est plus occupée : une manche annulée a rendu sa réserve, tout se relit
            this.plugin.caisseChangee(table.ile());
        }
    }

    // --- outils --------------------------------------------------------------------------------------------------------

    /** Les tapis de cette table que leur joueur a encore devant lui ; les autres partent au passage. */
    private List<MenuTapis> ouverts(Machine table) {
        Map<UUID, MenuTapis> parJoueur = this.tapis.get(table.id());
        if (parJoueur == null) {
            return List.of();
        }
        List<MenuTapis> devant = new ArrayList<>(parJoueur.size());
        Iterator<Map.Entry<UUID, MenuTapis>> tous = parJoueur.entrySet().iterator();
        while (tous.hasNext()) {
            Map.Entry<UUID, MenuTapis> ouvert = tous.next();
            Player joueur = this.plugin.getServer().getPlayer(ouvert.getKey());
            if (joueur != null && devant(joueur, ouvert.getValue())) {
                devant.add(ouvert.getValue());
            } else {
                tous.remove();
            }
        }
        if (parJoueur.isEmpty()) {
            this.tapis.remove(table.id());
        }
        return devant;
    }

    private static boolean devant(Player joueur, MenuTapis menu) {
        return joueur.getOpenInventory().getTopInventory().getHolder(false) == menu;
    }

    /**
     * Le dernier numéro sorti sur la table, lisible. Un versement arrive une fois l'écriture faite, parfois après le retour
     * au repos qui oublie le règlement ; les derniers numéros, eux, restent jusqu'au numéro suivant.
     */
    private String dernierNumero(Tour tour) {
        List<String> derniers = tour.derniers();
        if (derniers.isEmpty()) {
            return "";
        }
        String numero = derniers.getFirst();
        try {
            return numeroLisible(this.plugin.messages(), EUROPEENNE.couleur(numero), numero);
        } catch (IllegalArgumentException horsDeLaRoue) {
            return numero;
        }
    }
}
