package org.Cry_Legende.sHCasino.commandes;

import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.accueil.Accueil;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.caisse.Guichet;
import org.Cry_Legende.sHCasino.ile.AccesIle;
import org.Cry_Legende.sHCasino.jeux.Tirage;
import org.Cry_Legende.sHCasino.jeux.cascade.ProfilCascade;
import org.Cry_Legende.sHCasino.jeux.cascade.ResultatCascade;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.machines.Reglages;
import org.Cry_Legende.sHCasino.machines.Vecteur;
import org.Cry_Legende.sHCasino.menus.MenuProprietaire;
import org.Cry_Legende.sHCasino.parties.JeuCascade;
import org.Cry_Legende.sHCasino.parties.JeuMachineASous;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.prix.PrixInvalide;
import org.Cry_Legende.sHCasino.rendu.TrajetCascade;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * {@code /shcasino}, la commande du staff : reload, info, cashbox, close, pause, resume, fete, accueil. Utilisable depuis la console
 * (info, close et fete demandent un joueur, qui vise la machine). Chaque sous-commande a sa permission
 * ({@link SousCommande#permission()}), la ligne d'emploi et la complétion ne montrent que celles que l'on a. Tout tourne sur
 * le fil du serveur, comme toute commande.
 */
public final class CommandeAdmin implements CommandExecutor, TabCompleter {

    private final SHCasino plugin;

    public CommandeAdmin(SHCasino plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender expediteur, @NotNull Command commande, @NotNull String label,
                             @NotNull String[] args) {
        Messages messages = this.plugin.messages();
        List<SousCommande> permises = SousCommande.permises(expediteur::hasPermission);
        SousCommande sous = args.length == 0 ? null : SousCommande.depuis(args[0]);
        if (permises.isEmpty()) {
            messages.envoyer(expediteur, "erreur.commande-permission");
            return true;
        }
        if (sous == null) {
            messages.envoyer(expediteur, "info.commande-emploi", Map.of("liste", SousCommande.liste(permises)));
            return true;
        }
        if (!permises.contains(sous)) {
            messages.envoyer(expediteur, "erreur.commande-permission");
            return true;
        }
        switch (sous) {
            case RELOAD -> this.plugin.recharger(expediteur);
            case PAUSE -> basculerPause(expediteur, true);
            case RESUME -> basculerPause(expediteur, false);
            case INFO, CLOSE, CASHBOX, FETE, ACCUEIL -> {
                if (!this.plugin.pret()) {
                    messages.envoyer(expediteur, "erreur.commande-pas-pret");
                } else if (sous == SousCommande.ACCUEIL) {
                    accueil(expediteur, args);
                } else if (sous == SousCommande.CASHBOX) {
                    caisse(expediteur, args);
                } else if (sous == SousCommande.FETE) {
                    fete(expediteur, args);
                } else {
                    sousUneMachine(expediteur, sous);
                }
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender expediteur, @NotNull Command commande, @NotNull String alias,
                                      @NotNull String[] args) {
        List<String> joueurs = args.length == 2 ? Bukkit.getOnlinePlayers().stream().map(Player::getName).toList() : List.of();
        List<String> paliers = this.plugin.settings().fete().paliers().stream().map(Settings.Palier::id).toList();
        return SousCommande.completer(expediteur::hasPermission, args, joueurs, paliers);
    }

    private void basculerPause(CommandSender expediteur, boolean pause) {
        boolean change = this.plugin.pause(pause);
        String cle = pause ? (change ? "succes.commande-pause" : "info.commande-deja-en-pause")
                : (change ? "succes.commande-reprise" : "info.commande-deja-ouvert");
        this.plugin.messages().envoyer(expediteur, cle);
        if (change) {
            this.plugin.getLogger().info(this.plugin.messages().brut(pause ? "console.pause" : "console.reprise",
                    Map.of("qui", expediteur.getName())));
        }
    }

    /**
     * fete &lt;palier&gt; : une partie d'essai sur la machine à sous visée, sans argent, sans record et sans ligne à l'île : les
     * rouleaux tournent vers une combinaison du profil de la machine dont le gain tombe dans ce palier (sa tension comprise),
     * puis la fête du palier se montre aux joueurs proches comme après une vraie partie. Sans combinaison dans ce palier, la
     * fête seule, au seuil du palier (une mise et demie au moins).
     */
    private void fete(CommandSender expediteur, String[] args) {
        Messages messages = this.plugin.messages();
        List<Settings.Palier> paliers = this.plugin.settings().fete().paliers();
        String liste = String.join("|", paliers.stream().map(Settings.Palier::id).toList());
        if (args.length != 2) {
            messages.envoyer(expediteur, "info.commande-emploi-fete", Map.of("paliers", liste));
            return;
        }
        Settings.Palier palier = paliers.stream().filter(p -> p.id().equalsIgnoreCase(args[1])).findFirst().orElse(null);
        if (palier == null) {
            messages.envoyer(expediteur, "erreur.commande-palier-inconnu", Map.of("palier", args[1], "paliers", liste));
            return;
        }
        if (!(expediteur instanceof Player joueur)) {
            messages.envoyer(expediteur, "erreur.commande-joueur-seulement");
            return;
        }
        Machine machine = visee(joueur).orElse(null);
        Modele modele = machine == null ? null : this.plugin.modeles().get(machine.modele());
        if (machine != null && modele != null && Modeles.CASCADE.equals(modele.jeu())) {
            feteCascade(expediteur, joueur, machine, modele, palier);
            return;
        }
        if (machine == null || modele == null || !Modeles.MACHINE_A_SOUS.equals(modele.jeu())) {
            messages.envoyer(expediteur, "erreur.commande-pas-machine-a-sous");
            return;
        }
        if (machine.occupee()) {
            messages.envoyer(expediteur, "erreur.partie-en-cours");
            return;
        }
        Settings settings = this.plugin.settings();
        org.Cry_Legende.sHCasino.jeux.sous.ProfilSous profil = JeuMachineASous.profil(this.plugin.profilsSous(), machine.profil(),
                settings.profilSousParDefaut());
        java.util.Optional<org.Cry_Legende.sHCasino.jeux.sous.ResultatSous> tirage = profil == null ? java.util.Optional.empty()
                : JeuMachineASous.tiragePourPalier(profil, settings.fete(), palier.id());
        int centiemes = tirage.map(org.Cry_Legende.sHCasino.jeux.sous.ResultatSous::multiplicateurCentiemes)
                .orElse(Math.max(150, palier.aPartirDeCentiemes()));
        long gain = Math.multiplyExact(machine.mise(), (long) centiemes) / 100;
        Map<String, String> v = Map.of("symboles", tirage.isPresent() ? JeuMachineASous.symboles(profil, tirage.get())
                        : messages.brut("commande.apercu-symboles", Map.of()), "gain", Prix.ecrire(gain),
                "multiplicateur", JeuMachineASous.multiplicateur(centiemes));
        String cle = messages.brut("resultat." + palier.id() + ".sous-titre", Map.of()).isEmpty() ? "resultat.gagne" : "resultat." + palier.id();
        Runnable fete = () -> {
            machine.occupee(false);
            if (machine.retiree()) {
                return;
            }
            // comme une vraie partie : le titre attend le tick titre-apres-ticks de son palier
            Runnable titre = () -> {
                Player present = this.plugin.getServer().getPlayer(joueur.getUniqueId());
                if (present != null) {
                    this.plugin.retours().resultat(present, messages.texte(cle + ".titre", v), messages.texte(cle + ".sous-titre", v));
                }
            };
            if (palier.titreApresTicks() <= 0) {
                titre.run();
            }
            this.plugin.fete().lancer(machine, modele, joueur.getUniqueId(), palier, gain,
                    tirage.map(org.Cry_Legende.sHCasino.jeux.sous.ResultatSous::combinaison).orElse("trois:apercu"),
                    palier.titreApresTicks() > 0 ? titre : null);
        };
        messages.envoyer(expediteur, "succes.commande-fete", Map.of("palier", palier.id(), "machine",
                MenuProprietaire.nom(this.plugin, machine)));
        if (tirage.isEmpty()) {
            fete.run();
            return;
        }
        // les rouleaux tournent comme pour une partie : tension comprise, la fête vient à leur arrêt
        Settings.PalierTension tension = JeuMachineASous.tension(profil, tirage.get(), settings.tension());
        int[] rouleaux = tirage.get().rouleaux();
        machine.occupee(true);
        org.Cry_Legende.sHCasino.bdc.Animation.partie(machine.bloc(), modele, cle2 -> { }, e -> { });
        this.plugin.affichage().lancer(machine, profil, tirage.get(), tension, rouleau -> {
            this.plugin.effets().arretRouleau(machine, rouleau);
            if (rouleau == 1 && tension != null) {
                this.plugin.fete().tension(machine, modele, tension, org.Cry_Legende.sHCasino.rendu.SequenceRouleaux.arret(2, rouleaux,
                        settings.rouleaux(), tension) - org.Cry_Legende.sHCasino.rendu.SequenceRouleaux.arret(1, rouleaux,
                        settings.rouleaux(), tension));
            }
        });
        try {
            this.plugin.planificateur().apres(JeuMachineASous.dureeEssai(modele, tirage.get(), settings.rouleaux(), tension), fete);
        } catch (RuntimeException e) {
            machine.occupee(false);
        }
    }

    /**
     * fete &lt;palier&gt; sur une Cascade : une bille d'essai, sans argent, sans record et sans ligne à l'île, qui tombe dans un
     * bac dont le gain tombe dans ce palier (sa tension comprise) ; la fête du palier sort du bac à son arrivée. Sans bac dans
     * ce palier, la fête seule, au seuil du palier (une mise et demie au moins), devant le premier bac.
     */
    private void feteCascade(CommandSender expediteur, Player joueur, Machine machine, Modele modele, Settings.Palier palier) {
        Messages messages = this.plugin.messages();
        if (machine.occupee()) {
            messages.envoyer(expediteur, "erreur.partie-en-cours");
            return;
        }
        Settings settings = this.plugin.settings();
        ProfilCascade profil = JeuCascade.profil(this.plugin.profilsCascade(), machine.profil(), settings.profilCascadeParDefaut());
        Optional<ResultatCascade> tirage = profil == null || modele.cascade() == null ? Optional.empty()
                : JeuCascade.tiragePourPalier(profil, settings.fete(), palier.id(), Tirage.securise());
        int centiemes = tirage.map(ResultatCascade::multiplicateurCentiemes).orElse(Math.max(150, palier.aPartirDeCentiemes()));
        long gain = Math.multiplyExact(machine.mise(), (long) centiemes) / 100;
        int bac = tirage.map(ResultatCascade::bac).orElse(0);
        Map<String, String> v = Map.of("bac", String.valueOf(bac + 1), "gain", Prix.ecrire(gain), "mise", Prix.ecrire(machine.mise()),
                "multiplicateur", JeuCascade.multiplicateur(centiemes));
        String cle = messages.brut(JeuCascade.RESULTATS + "." + palier.id() + ".sous-titre", Map.of()).isEmpty()
                ? JeuCascade.RESULTATS + ".gagne" : JeuCascade.RESULTATS + "." + palier.id();
        Runnable fete = () -> {
            machine.occupee(false);
            if (machine.retiree()) {
                return;
            }
            // comme une vraie partie : le titre attend le tick titre-apres-ticks de son palier
            Runnable titre = () -> {
                Player present = this.plugin.getServer().getPlayer(joueur.getUniqueId());
                if (present != null) {
                    this.plugin.retours().resultat(present, messages.texte(cle + ".titre", v), messages.texte(cle + ".sous-titre", v));
                }
            };
            if (palier.titreApresTicks() <= 0) {
                titre.run();
            }
            this.plugin.fete().lancer(machine, modele, joueur.getUniqueId(), palier, gain,
                    tirage.map(ResultatCascade::combinaison).orElse("cascade:apercu"), palier.titreApresTicks() > 0 ? titre : null,
                    this.plugin.renduCascade().lieuDeFete(machine, bac).orElse(null));
        };
        messages.envoyer(expediteur, "succes.commande-fete", Map.of("palier", palier.id(), "machine",
                MenuProprietaire.nom(this.plugin, machine)));
        if (tirage.isEmpty()) {
            fete.run();
            return;
        }
        // la bille tombe comme pour une partie : tension comprise, la fête vient à son arrivée
        TrajetCascade.Trajet trajet = JeuCascade.trajet(modele, profil, tirage.get(), settings);
        machine.occupee(true);
        org.Cry_Legende.sHCasino.bdc.Animation.partie(machine.bloc(), modele, cle2 -> { }, e -> { });
        this.plugin.renduCascade().lancer(machine, modele, profil, tirage.get(), trajet, (rang, lieu) -> {
            TrajetCascade.Tension tension = trajet.tension();
            if (tension != null && rang == tension.rangee()) {
                this.plugin.fete().tension(machine, modele, tension.palier(), Math.max(1, tension.fin() - tension.debut()), lieu);
            }
        });
        try {
            this.plugin.planificateur().apres(JeuCascade.duree(modele, trajet), fete);
        } catch (RuntimeException e) {
            machine.occupee(false);
        }
    }

    /** La machine que ce joueur regarde. */
    private Optional<Machine> visee(Player joueur) {
        Location oeil = joueur.getEyeLocation();
        Vecteur direction = new Vecteur(oeil.getDirection().getX(), oeil.getDirection().getY(), oeil.getDirection().getZ());
        return Visee.machine(joueur.getWorld().getName(), new Vecteur(oeil.getX(), oeil.getY(), oeil.getZ()), direction,
                this.plugin.registre().toutes());
    }

    /**
     * accueil &lt;joueur&gt; : la ligne qui dit à un joueur qu'il a une machine de casino, avec le lien « Comment ça marche »,
     * quand il n'a jamais lu l'explication. À lancer depuis la console après avoir donné une machine (lot d'enchère, don du staff).
     */
    private void accueil(CommandSender expediteur, String[] args) {
        Messages messages = this.plugin.messages();
        if (args.length != 2) {
            messages.envoyer(expediteur, "info.commande-emploi-accueil");
            return;
        }
        Player cible = this.plugin.getServer().getPlayerExact(args[1]);
        if (cible == null) {
            messages.envoyer(expediteur, "erreur.commande-joueur-hors-ligne", Map.of("joueur", args[1]));
            return;
        }
        Accueil.Resultat resultat = this.plugin.accueil().bienvenue(cible);
        messages.envoyer(expediteur, resultat == Accueil.Resultat.ENVOYE ? "succes.commande-accueil" : "info.commande-accueil-deja",
                Map.of("joueur", cible.getName()));
    }

    /** info et close : la machine que le joueur regarde. */
    private void sousUneMachine(CommandSender expediteur, SousCommande sous) {
        Messages messages = this.plugin.messages();
        if (!(expediteur instanceof Player joueur)) {
            messages.envoyer(expediteur, "erreur.commande-joueur-seulement");
            return;
        }
        Optional<Machine> visee = visee(joueur);
        if (visee.isEmpty()) {
            messages.envoyer(expediteur, "erreur.commande-aucune-machine");
            return;
        }
        Machine machine = visee.get();
        if (sous == SousCommande.INFO) {
            fiche(expediteur, machine);
        } else {
            fermer(expediteur, machine);
        }
    }

    private void fiche(CommandSender expediteur, Machine machine) {
        Messages messages = this.plugin.messages();
        Map<String, String> v = new HashMap<>();
        v.put("id", String.valueOf(machine.id()));
        v.put("ile", String.valueOf(machine.ile()));
        v.put("nom", MenuProprietaire.nom(this.plugin, machine));
        v.put("modele", machine.modele());
        v.put("etat", messages.brut(machine.ouverte() ? "commande.etat-ouverte" : "commande.etat-fermee", Map.of()));
        v.put("mise", Prix.ecrire(machine.mise()));
        v.put("profil", machine.profil());
        Caisse caisse = this.plugin.caisses().existante(machine.ile()).orElse(null);
        v.put("caisse", caisse == null ? Prix.ecrire(0) : Prix.ecrire(caisse.solde()));
        v.put("disponible", caisse == null ? Prix.ecrire(0) : Prix.ecrire(caisse.disponible()));
        v.put("record", machine.record().gain() <= 0 ? messages.brut("commande.aucun-record", Map.of())
                : Prix.ecrire(machine.record().gain()));
        messages.lignes("commande.fiche", v).forEach(expediteur::sendMessage);
    }

    private void fermer(CommandSender expediteur, Machine machine) {
        Messages messages = this.plugin.messages();
        if (!machine.ouverte()) {
            messages.envoyer(expediteur, "info.commande-deja-fermee");
            return;
        }
        // la machine est ouverte : basculer la ferme ; une roulette en mises rend ses jetons, un duel ouvert sa mise
        // (SHCasino#apresReglage), une partie qui tourne refuse
        Reglages.Issue issue = this.plugin.reglages().basculer(machine, this.plugin.settings().maxOuvertesParIle(), true);
        if (issue.ok()) {
            messages.envoyer(expediteur, "succes.commande-fermee", Map.of("id", String.valueOf(machine.id())));
        } else {
            messages.envoyer(expediteur, issue.echec() == Reglages.Echec.RETIREE ? "erreur.commande-machine-retiree"
                    : "erreur.partie-en-cours");
        }
    }

    /** cashbox <joueur> [add|remove <montant>] */
    private void caisse(CommandSender expediteur, String[] args) {
        Messages messages = this.plugin.messages();
        if (args.length != 2 && args.length != 4) {
            messages.envoyer(expediteur, "info.commande-emploi-caisse");
            return;
        }
        OfflinePlayer cible = Bukkit.getOfflinePlayerIfCached(args[1]);
        if (cible == null) {
            messages.envoyer(expediteur, "erreur.commande-joueur-inconnu", Map.of("joueur", args[1]));
            return;
        }
        UUID joueur = cible.getUniqueId();
        String nom = cible.getName() == null ? args[1] : cible.getName();
        Optional<AccesIle.Ile> ile = this.plugin.acces().ileDe(joueur);
        if (ile.isEmpty()) {
            messages.envoyer(expediteur, "erreur.commande-sans-ile", Map.of("joueur", nom));
            return;
        }
        UUID id = ile.get().id();
        if (args.length == 2) {
            Caisse caisse = this.plugin.caisses().existante(id).orElse(null);
            messages.envoyer(expediteur, "info.commande-caisse", Map.of("joueur", nom,
                    "solde", Prix.ecrire(caisse == null ? 0 : caisse.solde()),
                    "reserve", Prix.ecrire(caisse == null ? 0 : caisse.reserve()),
                    "disponible", Prix.ecrire(caisse == null ? 0 : caisse.disponible())));
            return;
        }
        boolean ajout = args[2].equalsIgnoreCase("add");
        if (!ajout && !args[2].equalsIgnoreCase("remove")) {
            messages.envoyer(expediteur, "info.commande-emploi-caisse");
            return;
        }
        long montant;
        try {
            montant = Prix.lire(args[3]);
        } catch (PrixInvalide e) {
            messages.envoyer(expediteur, e.cleMessage(), Map.of("saisie", args[3]));
            return;
        }
        Guichet.Issue issue = this.plugin.guichet().ajuster(joueur, id, montant, ajout);
        if (issue.ok()) {
            messages.envoyer(expediteur, ajout ? "succes.commande-caisse-ajoutee" : "succes.commande-caisse-retiree",
                    Map.of("joueur", nom, "montant", Prix.ecrire(issue.montant()), "solde", Prix.ecrire(issue.soldeCaisse())));
            this.plugin.journal().caisse(messages.brut(ajout ? "journal.admin-ajout" : "journal.admin-retrait",
                    Map.of("qui", expediteur.getName(), "joueur", nom, "ile", id.toString(),
                            "montant", Prix.ecrire(issue.montant()), "solde", Prix.ecrire(issue.soldeCaisse()))));
            return;
        }
        String cle = switch (issue.echec()) {
            case MONTANT_NUL -> "erreur.montant-nul";
            case CAISSE_VIDE -> "erreur.commande-caisse-insuffisante";
            case ILE_FERMEE -> "erreur.commande-caisse-ile-fermee";
            default -> "erreur.base";
        };
        messages.envoyer(expediteur, cle, Map.of("joueur", nom, "montant", Prix.ecrire(montant),
                "disponible", Prix.ecrire(Math.max(0, issue.soldeCaisse() - issue.reserve()))));
    }
}
