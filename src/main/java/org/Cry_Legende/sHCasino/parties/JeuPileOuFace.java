package org.Cry_Legende.sHCasino.parties;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.Permissions;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.bdc.Animation;
import org.Cry_Legende.sHCasino.duel.Duel;
import org.Cry_Legende.sHCasino.duel.Duels;
import org.Cry_Legende.sHCasino.machines.Jeu;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.menus.MenuPileOuFace;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.rendu.Etiquette;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Le Pile ou Face joué par les visiteurs. Un clic sur une table ouverte passe la permission de jouer, la porte du temps de jeu
 * et la garde du clic maintenu, puis ouvre au joueur son menu ({@link MenuPileOuFace}), où chaque mise passe par {@link Duels}.
 * Les étapes d'un duel arrivent ici ({@link Duels.Suites}) et deviennent ce que les joueurs voient et lisent : menus redessinés
 * et fermés au lancer, animation de la table et son, le résultat sous le viseur de chaque joueur, lignes de chat. Rien ici ne
 * touche à l'argent. Fil du serveur.
 */
public final class JeuPileOuFace implements Jeu, Duels.Suites {

    /** Ce que le versement du gain doit dire d'un duel dont la table est déjà revenue au repos. */
    record Dernier(UUID gagnant, String perdant, Duel.Cote sortie, long gain) {

        /** Le gagnant, le nom de celui qu'il a battu (jamais le sien), le côté sorti et ce qu'il gagne. */
        static Dernier de(UUID gagnant, boolean challengerGagne, String nomChallenger, String nomAdversaire, Duel.Cote sortie, long gain) {
            return new Dernier(gagnant, challengerGagne ? nomAdversaire : nomChallenger, sortie, gain);
        }
    }

    private final SHCasino plugin;
    /**
     * Les menus ouverts, par table puis par joueur. Aucun écouteur de fermeture : un menu que son joueur n'a plus devant lui
     * part au passage suivant sur sa table.
     */
    private final Map<Long, Map<UUID, MenuPileOuFace>> menus = new HashMap<>();
    /** Le dernier duel réglé de chaque table, jusqu'au versement de son gain (le duel est vidé au repos, le versement peut venir après). */
    private final Map<Long, Dernier> derniers = new HashMap<>();
    private boolean attenteSignalee;

    public JeuPileOuFace(SHCasino plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return Modeles.PILE_OU_FACE;
    }

    /**
     * Un visiteur sur une table ouverte : permission, porte du temps de jeu, clic maintenu ignoré, « Machine occupée » pendant
     * la pièce en l'air et le résultat, « Tu as déjà un duel en cours » s'il en a un ailleurs ; sinon son menu s'ouvre.
     */
    @Override
    public void clic(Player joueur, Machine table, Modele modele) {
        Settings settings = this.plugin.settings();
        Map<String, String> mise = Map.of("mise", Prix.ecrire(misesPermises(table, settings.pileOuFace()).get(0)));
        if (!joueur.hasPermission(Permissions.JOUER)) {
            this.plugin.retours().refus(joueur, Refus.PERMISSION, mise);
            return;
        }
        String porte = settings.permissionJouer();
        if (!porte.isEmpty() && !joueur.hasPermission(porte)) {
            this.plugin.retours().refus(joueur, Refus.PORTE, mise);
            return;
        }
        if (!this.plugin.confirmations().compte(joueur.getUniqueId(), table.id(), settings.clicMaintenuMs(), settings.relacheMs())) {
            return;
        }
        Duels duels = this.plugin.duels();
        if (duels == null || modele.piece() == null) {
            this.plugin.retours().refus(joueur, Refus.INDISPONIBLE, mise);
            return;
        }
        Duel duel = duels.de(table).orElse(null);
        Duel.Phase phase = duel == null ? Duel.Phase.REPOS : duel.phase();
        if (phase == Duel.Phase.LANCER || phase == Duel.Phase.RESULTAT) {
            this.plugin.retours().refus(joueur, Refus.OCCUPEE, mise);
            return;
        }
        if (phase == Duel.Phase.REPOS && duels.duJoueur(joueur.getUniqueId()).isPresent()) {
            this.plugin.retours().refus(joueur, Refus.DUEL_EN_COURS, mise);
            return;
        }
        MenuPileOuFace menu = new MenuPileOuFace(this.plugin, table, joueur.getUniqueId());
        this.menus.computeIfAbsent(table.id(), id -> new HashMap<>()).put(joueur.getUniqueId(), menu);
        menu.ouvrir(joueur);
        this.plugin.sons().jouer(joueur, "navigation");
    }

    /** La table s'en va : son duel ouvert rend sa mise ({@link Duels#retrait}), ses menus se ferment. */
    @Override
    public void retrait(Machine table) {
        Duels duels = this.plugin.duels();
        if (duels != null) {
            duels.retrait(table);
        }
        fermerMenus(table);
        this.derniers.remove(table.id());
    }

    /** Ferme chaque menu ouvert sur cette table (table fermée, pièce lancée, table partie). */
    public void fermerMenus(Machine table) {
        Map<UUID, MenuPileOuFace> ouverts = this.menus.remove(table.id());
        if (ouverts == null) {
            return;
        }
        for (Map.Entry<UUID, MenuPileOuFace> ouvert : ouverts.entrySet()) {
            Player joueur = this.plugin.getServer().getPlayer(ouvert.getKey());
            if (joueur == null || !devant(joueur, ouvert.getValue())) {
                continue;
            }
            try {
                joueur.closeInventory();
            } catch (RuntimeException e) {
                this.plugin.getLogger().log(Level.WARNING, "menu de " + joueur.getName() + " sur la table " + table.id()
                        + " pas fermé", e);
            }
        }
    }

    /** Un réglage vient d'être fait sur cette table : ses menus ouverts se redessinent aux réglages d'à présent. */
    public void redessiner(Machine table) {
        for (MenuPileOuFace menu : ouverts(table)) {
            menu.dessiner();
        }
    }

    /** Un rechargement vient de relire les fichiers : tous les menus ouverts se redessinent aux réglages relus. */
    public void redessinerTout() {
        List<Machine> tables = this.menus.values().stream().flatMap(parJoueur -> parJoueur.values().stream())
                .map(MenuPileOuFace::table).distinct().toList();
        for (Machine table : tables) {
            redessiner(table);
        }
    }

    // --- règles pures ----------------------------------------------------------------------------------------------------

    /** L'option d'une table qui dit si elle propose le jeu contre la caisse (« oui » ou « non »). */
    public static final String OPTION_CAISSE = "caisse";

    /** Vrai quand la table propose le jeu contre la caisse : son réglage, sinon pile-ou-face.contre-la-caisse.actif-par-defaut. */
    public static boolean contreCaisseActif(Machine table, Settings.PileOuFace reglages) {
        String option = table.option(OPTION_CAISSE);
        return option == null ? reglages.contreCaisse().actifParDefaut() : "oui".equals(option);
    }

    /** Les mises qu'un visiteur peut prendre sur cette table : le choix de son propriétaire, ou toutes celles du serveur. */
    public static List<Long> misesPermises(Machine table, Settings.PileOuFace reglages) {
        return Duels.misesPermises(table.mises(), reglages.mises());
    }

    /** La commission de cette table, en pourcent : celle écrite dans son profil, sinon celle par défaut du serveur. */
    public static int commission(Machine table, Settings.PileOuFace reglages) {
        return Duels.commission(table.profil(), reglages.commissions(), reglages.commissionParDefaut());
    }

    /** Ticks de l'acceptation à l'atterrissage : le départ de la pièce dans l'animation, son vol et son rebond. */
    public static int dureeLancer(Modele modele, Settings.Vol vol) {
        int lancement = modele.piece() == null ? 0 : modele.piece().lancementTicks();
        return lancement + vol.enLAir() + vol.rebondTicks();
    }

    /** « Pile » ou « Face », tel que messages.yml l'écrit (noms.cotes). */
    public static String cote(Messages messages, Duel.Cote cote) {
        String nom = messages.brut("noms.cotes." + cote.id(), Map.of());
        return nom.isEmpty() ? cote.id() : nom;
    }

    // --- ce qui se montre d'un duel --------------------------------------------------------------------------------------

    /**
     * Un duel ouvert : celui qui l'a ouvert lit sa mise prise ; les autres menus de la table passent de « choisir » à
     * « relever ».
     */
    @Override
    public void ouvert(Duel duel) {
        Player challenger = this.plugin.getServer().getPlayer(duel.challenger());
        if (challenger != null) {
            this.plugin.messages().envoyer(challenger, "info.duel-ouvert", Map.of("cote", cote(this.plugin.messages(), duel.cote()),
                    "mise", Prix.ecrire(duel.mise()), "secondes", String.valueOf(duel.secondesRestantes())));
        }
        redessiner(duel.table());
        this.plugin.renduPileOuFace().tableChangee(duel.table());
        // la pièce monte et flotte, et celui qui défie lit sa barre d'objets tout de suite
        this.plugin.renduPileOuFace().attendre(duel.table(), duel);
        attenteDuChallenger(duel, false);
    }

    /**
     * Une seconde de moins : l'en-tête des menus de la table, son étiquette, la barre d'objets de celui qui a ouvert le duel (où
     * qu'il soit) et le tic des dernières secondes.
     */
    @Override
    public void seconde(Duel duel) {
        for (MenuPileOuFace menu : ouverts(duel.table())) {
            menu.entete();
        }
        this.plugin.renduPileOuFace().seconde(duel.table(), duel);
        attenteDuChallenger(duel, true);
    }

    /**
     * La barre d'objets de celui qui a ouvert le duel, {@code barre.duel-attente} (un texte vide la coupe), et, quand {@code tic} et
     * dans les dernières {@code pile-ou-face.tic-dernieres-secondes}, le son {@code tic}. Une panne ne touche jamais au duel : dite
     * une fois à la console.
     */
    private void attenteDuChallenger(Duel duel, boolean tic) {
        try {
            Player challenger = this.plugin.getServer().getPlayer(duel.challenger());
            if (challenger == null) {
                return;
            }
            Messages messages = this.plugin.messages();
            Settings settings = this.plugin.settings();
            int secondes = duel.secondesRestantes();
            Map<String, String> v = Map.of("secondes", String.valueOf(secondes),
                    "barre", Etiquette.barre(settings.attente().barre(), secondes, duel.attenteTotale()));
            if (!messages.brut("barre.duel-attente", v).isEmpty()) {
                challenger.sendActionBar(messages.texte("barre.duel-attente", v));
            }
            int ticSecondes = settings.pileOuFace().ticDernieresSecondes();
            if (tic && ticSecondes > 0 && secondes > 0 && secondes <= ticSecondes) {
                this.plugin.sons().jouer(challenger, "tic");
            }
        } catch (RuntimeException e) {
            if (!this.attenteSignalee) {
                this.attenteSignalee = true;
                this.plugin.getLogger().log(Level.WARNING, "barre d'objets du duel de la table " + duel.table().id()
                        + " pas montrée, le duel se joue quand même (signalé une seule fois)", e);
            }
        }
    }

    /** L'attente est finie (duel relevé, expiré ou annulé) : la barre d'objets de celui qui avait ouvert le duel s'efface. */
    private void effacerAttente(UUID joueur) {
        Player present = this.plugin.getServer().getPlayer(joueur);
        if (present != null && !this.plugin.messages().brut("barre.duel-attente", Map.of("secondes", "0", "barre", "")).isEmpty()) {
            present.sendActionBar(Component.empty());
        }
    }

    /**
     * Le duel est tiré et réglé : les menus se ferment, la table joue son animation, les deux joueurs l'entendent et lisent
     * sous leur viseur qui a relevé le défi. Le côté sorti, lui, ne se montre qu'à l'atterrissage.
     */
    @Override
    public void accepte(Duel duel) {
        Machine table = duel.table();
        fermerMenus(table);
        effacerAttente(duel.challenger());
        Modele modele = this.plugin.modeles().get(table.modele());
        if (modele != null) {
            Animation.partie(table.bloc(), modele, cle -> this.plugin.getLogger().warning(this.plugin.messages().brut(cle,
                    Map.of("modele", modele.id(), "animation", modele.animation()))),
                    e -> this.plugin.getLogger().log(Level.WARNING, "animation de la table " + modele.id()
                            + " pas jouée par BlockDisplayCreator, le duel se joue sans (signalé une seule fois)", e));
        }
        // la pièce part avec le plateau : sa première image est due au tick où l'animation le fait sauter
        this.plugin.renduPileOuFace().lancer(table, duel, modele);
        this.plugin.renduPileOuFace().tableChangee(table);
        Player challenger = this.plugin.getServer().getPlayer(duel.challenger());
        Player adversaire = this.plugin.getServer().getPlayer(duel.adversaire());
        Duels.Reglement lance = duel.reglement();
        if (challenger != null && lance != null && lance.contreLaCaisse()) {
            this.plugin.sons().jouer(challenger, "lancement");
            this.plugin.retours().resultat(challenger, Component.empty(), this.plugin.messages().texte("sous-titres.caisse-lancee",
                    Map.of("cote", cote(this.plugin.messages(), duel.cote()), "gain", Prix.ecrire(lance.partage().gain()))));
        } else if (challenger != null) {
            this.plugin.sons().jouer(challenger, "lancement");
            this.plugin.retours().resultat(challenger, Component.empty(), this.plugin.messages().texte("sous-titres.duel-accepte",
                    Map.of("adversaire", duel.nomAdversaire())));
        }
        if (adversaire != null) {
            this.plugin.sons().jouer(adversaire, "lancement");
            this.plugin.retours().resultat(adversaire, Component.empty(), this.plugin.messages().texte("sous-titres.duel-releve",
                    Map.of("joueur", duel.nomChallenger())));
        }
    }

    /**
     * La pièce est retombée : ceux qui sont près l'entendent, chaque joueur lit son résultat sous le viseur (gagné ou perdu)
     * avec son son, le perdant sa ligne de chat (muette par défaut), puis les étiquettes de l'île se relisent.
     */
    @Override
    public void atterri(Duel duel) {
        Machine table = duel.table();
        Duels.Reglement r = duel.reglement();
        Messages messages = this.plugin.messages();
        this.plugin.renduPileOuFace().atterri(table, duel);
        for (Player proche : this.plugin.spectateurs().proches(table.bloc(), this.plugin.settings().distanceRendu())) {
            this.plugin.sons().jouer(proche, "piece");
        }
        boolean challengerGagne = r.gagnant().equals(duel.challenger());
        String nomGagnant = challengerGagne ? duel.nomChallenger() : duel.nomAdversaire();
        String nomPerdant = challengerGagne ? duel.nomAdversaire() : duel.nomChallenger();
        long gain = r.gainAffiche();
        this.derniers.put(table.id(), Dernier.de(r.gagnant(), challengerGagne, duel.nomChallenger(), duel.nomAdversaire(), r.sortie(), gain));
        String cote = cote(messages, r.sortie());
        resultat(r.gagnant(), "gagne", Map.of("cote", cote, "gain", Prix.ecrire(gain), "adversaire", nomPerdant), "gain");
        Map<String, String> perdu = Map.of("cote", cote, "gain", Prix.ecrire(gain), "adversaire", nomGagnant);
        resultat(r.perdant(), "perdu", perdu, "perte");
        Player perdant = this.plugin.getServer().getPlayer(r.perdant());
        if (perdant != null) {
            messages.envoyer(perdant, "info.duel-perdu", perdu);
        }
        if (!table.retiree()) {
            this.plugin.caisseChangee(table.ile());
        }
    }

    /** Le résultat d'un duel sous le viseur d'un joueur, avec son son ; un joueur parti ne lit rien. */
    private void resultat(UUID joueur, String issue, Map<String, String> variables, String son) {
        Player present = this.plugin.getServer().getPlayer(joueur);
        if (present == null) {
            return;
        }
        Messages messages = this.plugin.messages();
        this.plugin.retours().resultat(present, messages.texte("resultat-pile-ou-face." + issue + ".titre", variables),
                messages.texte("resultat-pile-ou-face." + issue + ".sous-titre", variables));
        this.plugin.sons().jouer(present, son);
    }

    /** Le gain du gagnant, versé ou gardé pour sa prochaine connexion. */
    @Override
    public void versement(Duel duel, boolean verse) {
        Dernier dernier = this.derniers.remove(duel.table().id());
        if (dernier == null) {
            return;
        }
        Player gagnant = this.plugin.getServer().getPlayer(dernier.gagnant());
        if (gagnant != null) {
            this.plugin.messages().envoyer(gagnant, verse ? "succes.duel-gagne" : "alerte.duel-gain-garde", Map.of(
                    "cote", cote(this.plugin.messages(), dernier.sortie()), "adversaire", dernier.perdant(),
                    "gain", Prix.ecrire(dernier.gain())));
        }
    }

    /**
     * La mise de celui qui avait ouvert le duel lui revient : la ligne de chat de sa raison pour ce qui est versé, celle de ce
     * qui est gardé pour sa connexion ; puis les menus de la table se redessinent.
     */
    @Override
    public void rendu(Duel duel, UUID joueur, long verse, long garde, String raison) {
        effacerAttente(joueur);
        Player present = this.plugin.getServer().getPlayer(joueur);
        if (present != null) {
            Messages messages = this.plugin.messages();
            if (verse > 0) {
                String cle = Duels.EXPIRE.equals(raison) ? "info.duel-expire" : Duels.ANNULE.equals(raison) ? "info.duel-annule"
                        : "info.duel-ferme";
                messages.envoyer(present, cle, Map.of("montant", Prix.ecrire(verse)));
            }
            if (garde > 0) {
                messages.envoyer(present, "alerte.duel-mise-gardee", Map.of("montant", Prix.ecrire(garde)));
            }
        }
        redessiner(duel.table());
    }

    /** Retour au repos : les menus encore ouverts se redessinent (ils proposent de nouveau le choix d'une mise). */
    @Override
    public void repos(Duel duel) {
        redessiner(duel.table());
        this.plugin.renduPileOuFace().repos(duel.table(), duel);
    }

    // --- outils --------------------------------------------------------------------------------------------------------

    /** Les menus de cette table que leur joueur a encore devant lui ; les autres partent au passage. */
    private List<MenuPileOuFace> ouverts(Machine table) {
        Map<UUID, MenuPileOuFace> parJoueur = this.menus.get(table.id());
        if (parJoueur == null) {
            return List.of();
        }
        List<MenuPileOuFace> devant = new ArrayList<>(parJoueur.size());
        Iterator<Map.Entry<UUID, MenuPileOuFace>> tous = parJoueur.entrySet().iterator();
        while (tous.hasNext()) {
            Map.Entry<UUID, MenuPileOuFace> ouvert = tous.next();
            Player joueur = this.plugin.getServer().getPlayer(ouvert.getKey());
            if (joueur != null && devant(joueur, ouvert.getValue())) {
                devant.add(ouvert.getValue());
            } else {
                tous.remove();
            }
        }
        if (parJoueur.isEmpty()) {
            this.menus.remove(table.id());
        }
        return devant;
    }

    private static boolean devant(Player joueur, MenuPileOuFace menu) {
        return joueur.getOpenInventory().getTopInventory().getHolder(false) == menu;
    }
}
