package org.Cry_Legende.sHCasino.menus;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.caisse.Guichet;
import org.Cry_Legende.sHCasino.dialogues.DialogueMontant;
import org.Cry_Legende.sHCasino.donnees.BaseDeDonnees;
import org.Cry_Legende.sHCasino.donnees.Lectures;
import org.Cry_Legende.sHCasino.duel.Duels;
import org.Cry_Legende.sHCasino.ile.Role;
import org.Cry_Legende.sHCasino.jeux.cascade.ProfilCascade;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.TypeMise;
import org.Cry_Legende.sHCasino.jeux.sous.ProfilSous;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.machines.Modeles;
import org.Cry_Legende.sHCasino.machines.Registre;
import org.Cry_Legende.sHCasino.machines.Reglages;
import org.Cry_Legende.sHCasino.parties.JeuCascade;
import org.Cry_Legende.sHCasino.parties.JeuMachineASous;
import org.Cry_Legende.sHCasino.parties.JeuPileOuFace;
import org.Cry_Legende.sHCasino.parties.JeuRoulette;
import org.Cry_Legende.sHCasino.parties.Refus;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.prix.PrixInvalide;
import org.Cry_Legende.sHCasino.rendu.Etiquette;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.IllegalPluginAccessException;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.regex.Pattern;

/**
 * Le menu d'une machine pour qui la gère (le chef de l'île, ou un membre qui a le droit d'île « Gérer le casino ») : son
 * ouverture, sa mise (la valeur d'un jeton pour une roulette), et la caisse de l'île. Un réglage qui change redessine le menu
 * sans le fermer. Chaque clic revérifie que le casino est prêt, que la machine est toujours posée et que le joueur la gère
 * encore ; sinon le menu se ferme et le joueur lit pourquoi sous son viseur. Un réglage refusé dit sa raison sur le bouton cliqué, là où le joueur regarde ;
 * un montant refusé rouvre la fenêtre de la caisse avec sa raison sous l'état de la caisse. Fil du serveur.
 */
public final class MenuProprietaire extends Menu {

    /** Disposition du menu (cases, objets), dans le dossier du plugin ; les textes sont dans messages.yml. */
    public static final String FICHIER = "menus/proprietaire.yml";
    /** Les boutons que le fichier doit écrire. */
    public static final List<String> BOUTONS = List.of("infos", "ouverture", "mise", "caisse", "profil", "nom", "stats", "aide", "boutique",
            "fermer");

    /** Un code de couleur ou de style écrit par un joueur (&a, &l, &#12ab34, §k…). */
    private static final Pattern CODE_COULEUR = Pattern.compile("(?i)[&§](?:#[0-9a-f]{6}|[0-9a-fk-orx])");
    /** Longueur montrée au plus d'un texte tapé par le joueur, repris dans la raison d'un refus. */
    private static final int SAISIE_MONTREE = 24;

    private final SHCasino plugin;
    private final Machine machine;
    /** Le bouton dont le dernier clic a été refusé, et la raison qu'il montre jusqu'au clic suivant dans le menu ; null sinon. */
    private String boutonRefuse;
    private Component raison;
    /** Nombre de fois que le menu a été dessiné : dit si un clic l'a déjà redessiné. */
    private int dessins;
    /** Celui qui regarde le menu : les statistiques lues sur un autre fil s'y dessinent à leur retour. */
    private Player spectateur;
    /** Les statistiques de la machine, quand la base les a données ; null avant, ou si elle n'a pas répondu. */
    private StatsMachine.Bilan stats;
    private boolean statsEnCours;

    public MenuProprietaire(SHCasino plugin, Machine machine) {
        super(plugin.menuProprietaire().lignes(), plugin.messages().texte("menus.proprietaire.titre",
                Map.of("nom", nom(plugin, machine))));
        this.plugin = plugin;
        this.machine = machine;
        dessiner();
    }

    /** Le nom que le propriétaire a donné à la machine, sans ses codes &, ou null quand il n'en a pas donné. */
    public static String nomDonne(Machine machine) {
        if (machine.nom() == null || machine.nom().isBlank()) {
            return null;
        }
        String nom = sansCodes(machine.nom());
        return nom.isEmpty() ? null : nom;
    }

    /**
     * Le nom donné à la machine, sinon celui de son modèle, sinon celui de son jeu (messages.yml, section noms). Le nom
     * donné par un joueur est rendu sans ses codes & : il ne colore pas le titre (ni l'étiquette au-dessus de la machine).
     */
    public static String nom(SHCasino plugin, Machine machine) {
        if (machine.nom() != null && !machine.nom().isBlank()) {
            return sansCodes(machine.nom());
        }
        String duModele = plugin.messages().brut("noms.modeles." + machine.modele(), Map.of());
        return duModele.isEmpty() ? nomDuJeu(plugin, plugin.modeles().get(machine.modele())) : duModele;
    }

    /** Un texte tapé par un joueur, sans ses codes de couleur (& ou § suivi d'un code) : il se montre tel quel. */
    static String sansCodes(String texte) {
        String avant;
        String apres = texte;
        do {
            avant = apres;
            apres = CODE_COULEUR.matcher(avant).replaceAll("");
        } while (!apres.equals(avant));
        return apres.strip();
    }

    /** Un texte tapé par un joueur, tel quel et pas plus long que ce qu'un champ de la fenêtre accepte. */
    static Component saisie(String texte) {
        String court = texte.length() <= SAISIE_MONTREE ? texte : texte.substring(0, SAISIE_MONTREE) + "…";
        return Component.text(court);
    }

    private static String nomDuJeu(SHCasino plugin, Modele modele) {
        Messages messages = plugin.messages();
        String nom = modele == null ? "" : messages.brut("noms." + modele.jeu(), Map.of());
        return nom.isEmpty() ? messages.brut("noms.machine", Map.of()) : nom;
    }

    /** Pose chaque bouton depuis l'état actuel : un réglage change, le menu se redessine sans se fermer. */
    private void dessiner() {
        this.dessins++;
        ConfigMenu c = this.plugin.menuProprietaire();
        Messages t = this.plugin.messages();
        Map<String, String> v = variables();
        vider();
        ItemStack fond = objetSimple(c.fond(), Component.text(" "), List.of());
        for (int i = 0; i < c.lignes() * 9; i++) {
            poser(i, fond, null);
        }
        boolean ouverte = this.machine.ouverte();
        // ce qu'il reste à faire pour que la machine joue : remplir la caisse, puis l'ouvrir
        EtapeSuivante etape = EtapeSuivante.de(caisseCouverte(), ouverte);
        List<Component> infos = new ArrayList<>(t.lignes("menus.proprietaire.infos.description", v));
        if (ouverte && !membresJouent()) {
            // le propriétaire qui clique sa machine ouverte lit pourquoi il n'y joue pas
            infos.addAll(t.lignes("menus.proprietaire.infos.proprietaire-ne-joue-pas", v));
        }
        poser(c.caseDe("infos"), objetSimple(c.objet("infos", "objet"), t.texte("menus.proprietaire.infos.nom", v), infos), null);
        poser(c.caseDe("ouverture"), brillerSi(etape == EtapeSuivante.OUVERTURE, objetSimple(c.objet("ouverture", ouverte ? "objet-active" : "objet-eteint"),
                t.texte(ouverte ? "menus.proprietaire.ouverture.nom-ouverte" : "menus.proprietaire.ouverture.nom-fermee", v),
                avecEtape(etape == EtapeSuivante.OUVERTURE, avecRaison("ouverture", t.lignes(ouverte ? "menus.proprietaire.ouverture.description-ouverte"
                        : "menus.proprietaire.ouverture.description-fermee", v))))),
                e -> basculer((Player) e.getWhoClicked()));
        // pour une roulette, la mise est la valeur d'un jeton ; pour le Pile ou Face, elle se règle dans un menu à part avec
        // la commission
        boolean duel = Modeles.PILE_OU_FACE.equals(jeu());
        String mise = Modeles.ROULETTE.equals(jeu()) ? "-roulette" : duel ? "-pile-ou-face" : "";
        poser(c.caseDe("mise"), objetSimple(c.objet("mise", "objet"), t.texte("menus.proprietaire.mise.nom" + mise, v),
                avecRaison("mise", t.lignes("menus.proprietaire.mise.description" + mise, v))),
                duel ? e -> reglagesDuel((Player) e.getWhoClicked()) : e -> changerMise((Player) e.getWhoClicked(), e.isRightClick()));
        poser(c.caseDe("caisse"), brillerSi(etape == EtapeSuivante.CAISSE, objetSimple(c.objet("caisse", "objet"),
                t.texte("menus.proprietaire.caisse.nom", v),
                avecEtape(etape == EtapeSuivante.CAISSE, descriptionCaisse(t.lignes("menus.proprietaire.caisse.description", v))))),
                e -> caisse((Player) e.getWhoClicked()));
        List<String> permis = profilsPermis();
        if (!permis.isEmpty()) {
            poser(c.caseDe("profil"), objetSimple(c.objet("profil", "objet"), t.texte("menus.proprietaire.profil.nom", v),
                    avecRaison("profil", descriptionProfil(permis))), e -> changerProfil((Player) e.getWhoClicked()));
        }
        poser(c.caseDe("nom"), objetSimple(c.objet("nom", "objet"), t.texte("menus.proprietaire.nom.nom", v),
                avecRaison("nom", t.lignes("menus.proprietaire.nom.description", v))), e -> renommer((Player) e.getWhoClicked()));
        poser(c.caseDe("stats"), objetSimple(c.objet("stats", "objet"), t.texte("menus.proprietaire.stats.nom", v),
                descriptionStats()), e -> relireStats((Player) e.getWhoClicked()));
        poser(c.caseDe("aide"), objetSimple(c.objet("aide", "objet"), t.texte("menus.proprietaire.aide.nom", v),
                t.lignes("menus.proprietaire.aide.description", v)), e -> aide((Player) e.getWhoClicked()));
        poser(c.caseDe("boutique"), objetSimple(c.objet("boutique", "objet"), t.texte("menus.proprietaire.boutique.nom", v),
                t.lignes("menus.proprietaire.boutique.description", v)), e -> boutique((Player) e.getWhoClicked()));
        poser(c.caseDe("fermer"), objetSimple(c.objet("fermer", "objet"), t.texte("menus.proprietaire.fermer.nom", v), List.of()),
                e -> e.getWhoClicked().closeInventory());
    }

    /** Les lignes d'un bouton, précédées de « Étape suivante » quand c'est lui qui est à faire. */
    private List<Component> avecEtape(boolean suivante, List<Component> lignes) {
        if (!suivante) {
            return lignes;
        }
        List<Component> toutes = new ArrayList<>(lignes.size() + 1);
        toutes.add(this.plugin.messages().texte("menus.proprietaire.etape-suivante", Map.of()));
        toutes.addAll(lignes);
        return toutes;
    }

    /** Le bouton de l'étape suivante brille ; les autres restent tels quels. */
    private static ItemStack brillerSi(boolean suivante, ItemStack bouton) {
        return suivante ? brillant(bouton) : bouton;
    }

    /**
     * Vrai quand les membres de l'île jouent sur cette machine (le Pile ou Face, quand pile-ou-face.membres-jouent le permet) :
     * son propriétaire y joue alors comme les autres.
     */
    private boolean membresJouent() {
        return Modeles.PILE_OU_FACE.equals(jeu()) && this.plugin.settings().pileOuFace().membresJouent();
    }

    /**
     * Ce que la caisse de l'île couvre pour cette machine ({@code true} : elle peut payer le plus gros gain à sa mise, ou son
     * premier jeton), le test même qui écrit « Caisse vide » sur la machine ; null quand la machine ne paie rien de la caisse
     * (le duel de Pile ou Face), donc que la caisse n'est pas une étape.
     */
    private Boolean caisseCouverte() {
        String jeu = jeu();
        Caisse caisse = caisseDeLIle();
        if (Modeles.MACHINE_A_SOUS.equals(jeu)) {
            ProfilSous profil = JeuMachineASous.profil(this.plugin.profilsSous(), this.machine.profil(),
                    this.plugin.settings().profilSousParDefaut());
            return profil != null && Etiquette.couverte(caisse, this.machine.mise(), profil.multiplicateurMaxCentiemes());
        }
        if (Modeles.CASCADE.equals(jeu)) {
            ProfilCascade profil = JeuCascade.profil(this.plugin.profilsCascade(), this.machine.profil(),
                    this.plugin.settings().profilCascadeParDefaut());
            return profil != null && Etiquette.couverte(caisse, this.machine.mise(), profil.multiplicateurMaxCentiemes());
        }
        if (Modeles.ROULETTE.equals(jeu)) {
            ProfilRoulette profil = JeuRoulette.profil(this.plugin.profilsRoulette(), this.plugin.modeles().get(this.machine.modele()),
                    this.machine.profil(), this.plugin.settings().profilRouletteParDefaut());
            return profil != null && caisse != null
                    && caisse.disponible() >= Math.multiplyExact(this.machine.mise(), (long) profil.multiplicateurMax());
        }
        return null;
    }

    /** Clic sur « Comment ça marche » : l'explication du casino s'ouvre, avec le bouton qui revient régler cette machine. */
    private void aide(Player joueur) {
        if (!gere(joueur) || this.plugin.accueil() == null) {
            return;
        }
        this.plugin.sons().jouer(joueur, "navigation");
        joueur.closeInventory();
        this.plugin.accueil().expliquer(joueur, this.machine);
    }

    /** Clic sur « Boutique du casino » : la boutique, dont le bouton retour rouvre ce menu. */
    private void boutique(Player joueur) {
        if (!gere(joueur)) {
            return;
        }
        if (this.plugin.boutique() == null) {
            this.plugin.retours().avertir(joueur, Refus.INDISPONIBLE.cle(), Map.of());
            return;
        }
        this.plugin.sons().jouer(joueur, "navigation");
        new MenuBoutique(this.plugin, joueur, this::rouvrir).ouvrir(joueur);
    }

    @Override
    public void ouvrir(Player joueur) {
        this.spectateur = joueur;
        super.ouvrir(joueur);
        lireStats();
    }

    /**
     * Lance la lecture des statistiques sur un autre fil (une seule à la fois) ; seul un enregistrement qui ne bouge plus
     * revient au fil du serveur, qui redessine le menu s'il est encore ouvert. Sans base, le bouton le dit.
     */
    private void lireStats() {
        BaseDeDonnees base = this.plugin.base();
        if (base == null || this.statsEnCours) {
            return;
        }
        this.statsEnCours = true;
        long id = this.machine.id();
        long pose = this.machine.pose();
        long maintenant = System.currentTimeMillis();
        try {
            this.plugin.getServer().getScheduler().runTaskAsynchronously(this.plugin, () -> {
                StatsMachine.Bilan bilan = null;
                try {
                    bilan = StatsMachine.lire(new Lectures(base), id, pose, maintenant);
                } catch (SQLException | RuntimeException e) {
                    this.plugin.getLogger().log(Level.WARNING, "statistiques de la machine " + id + " illisibles", e);
                }
                StatsMachine.Bilan lu = bilan;
                try {
                    this.plugin.getServer().getScheduler().runTask(this.plugin, () -> statsLues(lu));
                } catch (IllegalPluginAccessException arret) {
                    // le plugin s'arrête : le menu se ferme avec lui
                }
            });
        } catch (IllegalPluginAccessException arret) {
            this.statsEnCours = false;
        }
    }

    /** Fil du serveur : le menu reprend les statistiques lues, et se redessine s'il est encore sous les yeux du joueur. */
    private void statsLues(StatsMachine.Bilan bilan) {
        this.statsEnCours = false;
        this.stats = bilan;
        Player joueur = this.spectateur;
        if (joueur != null && joueur.isOnline()
                && joueur.getOpenInventory().getTopInventory().getHolder(false) == this) {
            dessiner();
        }
    }

    /** Clic sur le bouton des statistiques : elles se relisent. */
    private void relireStats(Player joueur) {
        if (!gere(joueur)) {
            return;
        }
        this.plugin.sons().jouer(joueur, "clic");
        this.stats = null;
        lireStats();
        dessiner();
    }

    /** Les profils que cette machine peut prendre, dans l'ordre de leur fichier ; vide pour un jeu qui n'en a pas. */
    private List<String> profilsPermis() {
        String jeu = jeu();
        if (Modeles.MACHINE_A_SOUS.equals(jeu)) {
            return List.copyOf(this.plugin.profilsSous().keySet());
        }
        if (Modeles.CASCADE.equals(jeu)) {
            return List.copyOf(this.plugin.profilsCascade().keySet());
        }
        if (Modeles.ROULETTE.equals(jeu)) {
            Modele modele = this.plugin.modeles().get(this.machine.modele());
            return modele == null ? List.of() : Modeles.profilsPossibles(modele, this.plugin.profilsRoulette());
        }
        return List.of();
    }

    /**
     * La description du bouton du profil : une ligne par profil permis, avec ce qu'il rend aux joueurs et, pour une machine à
     * sous, une partie gagnante sur combien ; le profil de la machine est marqué.
     */
    private List<Component> descriptionProfil(List<String> permis) {
        Messages t = this.plugin.messages();
        List<Component> lignes = new ArrayList<>(t.lignes("menus.proprietaire.profil.description", variables()));
        boolean machine = Modeles.MACHINE_A_SOUS.equals(jeu());
        boolean cascade = Modeles.CASCADE.equals(jeu());
        for (String id : permis) {
            String nom;
            double retour;
            String sur = "";
            String max = "";
            if (cascade) {
                ProfilCascade profil = this.plugin.profilsCascade().get(id);
                nom = profil.nom();
                retour = profil.retour();
                max = JeuCascade.multiplicateur(profil.multiplicateurMaxCentiemes());
            } else if (machine) {
                ProfilSous profil = this.plugin.profilsSous().get(id);
                nom = profil.nom();
                retour = profil.retour();
                sur = profil.chanceGain() > 0 ? String.valueOf(Math.max(1, Math.round(1.0 / profil.chanceGain()))) : "0";
            } else {
                ProfilRoulette profil = this.plugin.profilsRoulette().get(id);
                nom = profil.nom();
                retour = profil.retourMax();
            }
            String cle = "menus.proprietaire.profil.ligne" + (cascade ? "-cascade" : machine ? "" : "-roulette")
                    + (id.equals(this.machine.profil()) ? "-actuel" : "");
            lignes.add(t.texte(cle, Map.of("profil", nom, "retour", Etiquette.pourcent(retour), "sur", sur, "max", max)));
        }
        return lignes;
    }

    /** Les lignes du bouton des statistiques : celles lues, ou ce qui les attend. */
    private List<Component> descriptionStats() {
        Messages t = this.plugin.messages();
        if (this.stats != null) {
            return StatsMachine.lignes(t, this.stats, id -> this.plugin.getServer().getOfflinePlayer(id).getName());
        }
        return t.lignes(this.statsEnCours ? "menus.proprietaire.stats.chargement" : "menus.proprietaire.stats.indisponible", Map.of());
    }

    private void changerProfil(Player joueur) {
        if (!gere(joueur)) {
            return;
        }
        retour(joueur, "profil", this.plugin.reglages().changerProfil(this.machine, profilsPermis()));
    }

    /** Le nom de la machine se tape dans une fenêtre ; refusé tant qu'une partie tourne, comme la mise. */
    private void renommer(Player joueur) {
        if (!gere(joueur)) {
            return;
        }
        if (this.machine.occupee()) {
            retour(joueur, "nom", new Reglages.Issue(Reglages.Echec.PARTIE_EN_COURS, 0, 0));
            return;
        }
        this.plugin.sons().jouer(joueur, "navigation");
        joueur.closeInventory();
        ouvrirFenetreNom(joueur, null);
    }

    /** La fenêtre du nom, avec sous ses lignes de titre la raison du nom qui vient d'être refusé (null : aucune). */
    private void ouvrirFenetreNom(Player joueur, Component raisonDuRefus) {
        List<Component> lignes = new ArrayList<>(this.plugin.messages().lignes("dialogue.nom.titre", variables()));
        if (raisonDuRefus != null) {
            lignes.add(raisonDuRefus);
        }
        this.plugin.dialogueNom().ouvrir(joueur, lignes, this.machine.nom() == null ? "" : sansCodes(this.machine.nom()),
                this::apresNom);
    }

    /** Fil du serveur, bouton Valider : le nom tapé est jugé, puis donné à la machine, puis le menu rouvert à jour. */
    private void apresNom(Player joueur, String saisie) {
        if (!gere(joueur)) {
            return;
        }
        NomMachine.Lecture lecture = NomMachine.lire(saisie);
        if (!lecture.ok()) {
            this.plugin.sons().jouer(joueur, "refus");
            ouvrirFenetreNom(joueur, this.plugin.messages().texte(lecture.refus(),
                    Map.of("min", String.valueOf(NomMachine.MIN), "max", String.valueOf(NomMachine.MAX))));
            return;
        }
        Reglages.Issue issue = this.plugin.reglages().renommer(this.machine, lecture.nom());
        if (issue.ok()) {
            this.plugin.sons().jouer(joueur, "validation");
        } else {
            this.plugin.sons().jouer(joueur, "refus");
            this.plugin.messages().envoyer(joueur, "erreur.partie-en-cours");
        }
        rouvrir(joueur);
    }

    /** Un clic dans le menu, en haut. */
    @Override
    void clicEnHaut(InventoryClickEvent evenement) {
        effacerRaison(evenement, () -> super.clicEnHaut(evenement));
    }

    /** Un clic dans l'inventaire du joueur, sous le menu. */
    @Override
    protected void clicEnBas(InventoryClickEvent evenement) {
        effacerRaison(evenement, () -> super.clicEnBas(evenement));
    }

    /**
     * Le clic suivant, où qu'il soit dans le menu, efface la raison du dernier refus : elle ne reste pas sur le bouton une
     * fois lue. Si ce clic ne redessine pas le menu lui-même (ou pose une nouvelle raison), le menu se redessine sans elle.
     */
    private void effacerRaison(InventoryClickEvent evenement, Runnable clic) {
        boolean affichee = this.raison != null;
        this.raison = null;
        this.boutonRefuse = null;
        int avant = this.dessins;
        clic.run();
        if (affichee && this.dessins == avant
                && evenement.getWhoClicked().getOpenInventory().getTopInventory().getHolder(false) == this) {
            dessiner();
        }
    }

    /**
     * La description d'un bouton, précédée de la raison de son dernier refus s'il vient d'être refusé : le joueur la lit
     * dans l'infobulle du bouton qu'il vient de cliquer.
     */
    private List<Component> avecRaison(String bouton, List<Component> lignes) {
        if (this.raison == null || !bouton.equals(this.boutonRefuse)) {
            return lignes;
        }
        List<Component> toutes = new ArrayList<>(lignes.size() + 1);
        toutes.add(this.raison);
        toutes.addAll(lignes);
        return toutes;
    }

    /**
     * Le jeu de la machine : celui gardé sur elle, sinon celui que son modèle a dans modeles.yml (null : aucun), le même
     * qui la fait jouer et la retire.
     */
    private String jeu() {
        if (this.machine.jeu() != null) {
            return this.machine.jeu();
        }
        Modele modele = this.plugin.modeles().get(this.machine.modele());
        return modele == null ? null : modele.jeu();
    }

    /**
     * La description du bouton de la caisse, avec sous sa première ligne (« Disponible ») ce que la caisse doit avoir pour
     * que cette machine à sous joue à sa mise, ou pour qu'un jeton se pose sur cette roulette.
     */
    private List<Component> descriptionCaisse(List<Component> lignes) {
        Component couverture = null;
        String jeu = jeu();
        if (Modeles.MACHINE_A_SOUS.equals(jeu)) {
            ProfilSous profil = JeuMachineASous.profil(this.plugin.profilsSous(), this.machine.profil(),
                    this.plugin.settings().profilSousParDefaut());
            couverture = profil == null ? null
                    : couverture(this.plugin.messages(), caisseDeLIle(), this.machine.mise(), profil.multiplicateurMaxCentiemes());
        } else if (Modeles.CASCADE.equals(jeu)) {
            ProfilCascade profil = JeuCascade.profil(this.plugin.profilsCascade(), this.machine.profil(),
                    this.plugin.settings().profilCascadeParDefaut());
            couverture = profil == null ? null
                    : couverture(this.plugin.messages(), caisseDeLIle(), this.machine.mise(), profil.multiplicateurMaxCentiemes());
        } else if (Modeles.ROULETTE.equals(jeu)) {
            ProfilRoulette profil = JeuRoulette.profil(this.plugin.profilsRoulette(), this.plugin.modeles().get(this.machine.modele()),
                    this.machine.profil(), this.plugin.settings().profilRouletteParDefaut());
            couverture = profil == null ? null : couvertureRoulette(this.plugin.messages(), caisseDeLIle(), this.machine.mise(), profil);
        } else if (Modeles.PILE_OU_FACE.equals(jeu)) {
            // la caisse ne paie jamais un duel : pas de ligne de couverture, seulement ce qu'elle reçoit
            String ligne = this.plugin.messages().brut("menus.proprietaire.caisse.commission-pile-ou-face", Map.of());
            couverture = ligne.isEmpty() ? null : this.plugin.messages().texte("menus.proprietaire.caisse.commission-pile-ou-face", Map.of());
        }
        if (couverture == null) {
            return lignes;
        }
        List<Component> toutes = new ArrayList<>(lignes);
        toutes.add(Math.min(1, toutes.size()), couverture);
        return toutes;
    }

    /**
     * « Il faut 25 000 en caisse pour une mise de 5 000 » : ce que la caisse (null : l'île n'en a pas) doit avoir de
     * disponible pour qu'une partie se joue à cette mise, en rouge quand elle ne l'a pas, au seuil même où les visiteurs
     * lisent « Caisse vide » sur l'étiquette ({@link Etiquette#couverte}). Null quand le staff a vidé le texte.
     */
    static Component couverture(Messages messages, Caisse caisse, long mise, int multiplicateurMaxCentiemes) {
        String cle = Etiquette.couverte(caisse, mise, multiplicateurMaxCentiemes) ? "menus.proprietaire.caisse.couverture"
                : "menus.proprietaire.caisse.couverture-manque";
        Map<String, String> v = Map.of("couverture", Prix.ecrire(Etiquette.couverture(mise, multiplicateurMaxCentiemes)),
                "mise", Prix.ecrire(mise));
        return messages.brut(cle, v).isEmpty() ? null : messages.texte(cle, v);
    }

    /**
     * « Il faut 180 000 en caisse pour un jeton sur Zéro » : ce que la caisse (null : l'île n'en a pas) doit avoir de
     * disponible pour qu'un premier jeton se pose sur le type qui paie le plus, en rouge quand elle ne l'a pas (ce jeton est
     * alors refusé). Null quand le staff a vidé le texte.
     */
    static Component couvertureRoulette(Messages messages, Caisse caisse, long jeton, ProfilRoulette profil) {
        long couverture = Math.multiplyExact(jeton, (long) profil.multiplicateurMax());
        boolean couverte = caisse != null && caisse.disponible() >= couverture;
        String cle = couverte ? "menus.proprietaire.caisse.couverture-roulette"
                : "menus.proprietaire.caisse.couverture-roulette-manque";
        String type = profil.types().stream().filter(t -> t.multiplicateur() == profil.multiplicateurMax()).map(TypeMise::nom)
                .findFirst().orElse("");
        Map<String, String> v = Map.of("couverture", Prix.ecrire(couverture), "type", type);
        return messages.brut(cle, v).isEmpty() ? null : messages.texte(cle, v);
    }

    /** La caisse de l'île de la machine ; null quand elle n'en a pas encore, ou que le casino n'est pas prêt. */
    private Caisse caisseDeLIle() {
        Caisses caisses = this.plugin.caisses();
        return caisses == null ? null : caisses.existante(this.machine.ile()).orElse(null);
    }

    /** Ce que les textes du menu et de la fenêtre de la caisse peuvent dire de la machine et de la caisse de son île. */
    private Map<String, String> variables() {
        Registre registre = this.plugin.registre();
        Caisse caisse = caisseDeLIle();
        Map<String, String> v = new HashMap<>(Map.of("nom", nom(this.plugin, this.machine),
                "jeu", nomDuJeu(this.plugin, this.plugin.modeles().get(this.machine.modele())),
                "mise", Prix.ecrire(this.machine.mise()),
                "solde", Prix.ecrire(caisse == null ? 0 : caisse.solde()),
                "disponible", Prix.ecrire(caisse == null ? 0 : caisse.disponible()),
                "ouvertes", String.valueOf(registre == null ? 0 : registre.ouvertes(this.machine.ile())),
                "max", String.valueOf(this.plugin.settings().maxOuvertesParIle())));
        if (Modeles.PILE_OU_FACE.equals(jeu())) {
            Settings.PileOuFace duel = this.plugin.settings().pileOuFace();
            List<Long> permises = JeuPileOuFace.misesPermises(this.machine, duel);
            v.put("min", Prix.ecrire(permises.get(0)));
            v.put("max-mise", Prix.ecrire(permises.get(permises.size() - 1)));
            v.put("nombre", String.valueOf(permises.size()));
            v.put("total", String.valueOf(duel.mises().size()));
            v.put("commission", Duels.pourcent(JeuPileOuFace.commission(this.machine, duel)));
        }
        return v;
    }

    /**
     * Chaque clic revérifie : casino prêt, machine toujours là, joueur toujours chef ou titulaire du droit CASINO. Sinon
     * le menu se ferme et le joueur lit pourquoi sous son viseur, avec le son « refus ».
     */
    private boolean gere(Player joueur) {
        return gere(this.plugin, this.machine, joueur);
    }

    /** Le même contrôle pour le menu de réglages d'une table de duel, qui s'ouvre d'ici : même comportement. */
    static boolean gere(SHCasino plugin, Machine machine, Player joueur) {
        String perdu = !plugin.pret() ? Refus.INDISPONIBLE.cle()
                : machine.retiree() ? "sous-titres.machine-retiree"
                : plugin.acces().role(joueur, machine.ile()).orElse(Role.VISITEUR) != Role.GESTIONNAIRE
                ? "sous-titres.plus-gestionnaire" : null;
        if (perdu == null) {
            return true;
        }
        joueur.closeInventory();
        plugin.retours().avertir(joueur, perdu, Map.of());
        return false;
    }

    /** Pile ou Face : le bouton des mises ouvre le menu des mises activées et de la commission. */
    private void reglagesDuel(Player joueur) {
        if (!gere(joueur)) {
            return;
        }
        this.plugin.sons().jouer(joueur, "navigation");
        new MenuReglagesDuel(this.plugin, this.machine).ouvrir(joueur);
    }

    private void basculer(Player joueur) {
        if (!gere(joueur)) {
            return;
        }
        // le jeu gardé sur la machine, comme pour la jouer et la retirer ; son modèle doit encore être dans modeles.yml
        Modele modele = this.plugin.modeles().get(this.machine.modele());
        retour(joueur, "ouverture", this.plugin.reglages().basculer(this.machine, this.plugin.settings().maxOuvertesParIle(),
                modele != null && this.plugin.jeux().du(this.machine, modele.jeu()).isPresent()));
    }

    private void changerMise(Player joueur, boolean precedente) {
        if (!gere(joueur)) {
            return;
        }
        retour(joueur, "mise", this.plugin.reglages().changerMise(this.machine, this.plugin.settings().mises(), precedente));
    }

    /**
     * Un réglage fait redessine le menu ; un réglage refusé montre sa raison sur le bouton cliqué, avec le son « refus »,
     * jusqu'au clic suivant dans le menu.
     */
    private void retour(Player joueur, String bouton, Reglages.Issue issue) {
        if (issue.ok()) {
            this.plugin.sons().jouer(joueur, "clic");
            dessiner();
            return;
        }
        String cle = switch (issue.echec()) {
            case MAX_OUVERTES -> "erreur.max-ouvertes";
            case PARTIE_EN_COURS -> "erreur.partie-en-cours";
            case JEU_INDISPONIBLE -> "erreur.jeu-indisponible";
            case DERNIERE_MISE -> "erreur.derniere-mise";
            case RETIREE -> null;
        };
        if (cle == null) {
            // la machine vient de disparaître sous la main du joueur : plus rien à régler, le menu se ferme
            gere(joueur);
            return;
        }
        this.boutonRefuse = bouton;
        this.raison = this.plugin.messages().texte(cle, Map.of("ouvertes", String.valueOf(issue.ouvertes()),
                "max", String.valueOf(issue.max())));
        dessiner();
        this.plugin.sons().jouer(joueur, "refus");
    }

    private void caisse(Player joueur) {
        if (!gere(joueur)) {
            return;
        }
        this.plugin.sons().jouer(joueur, "navigation");
        joueur.closeInventory();
        ouvrirFenetre(joueur, null);
    }

    /** La fenêtre de la caisse, avec sous l'état de la caisse la raison du montant qui vient d'être refusé (null : aucune). */
    private void ouvrirFenetre(Player joueur, Component raisonDuRefus) {
        List<Component> lignes = new ArrayList<>(this.plugin.messages().lignes("dialogue.caisse.titre", variables()));
        java.util.OptionalLong banque = this.plugin.acces().soldeBanque(this.machine.ile());
        if (banque.isPresent() && !this.plugin.messages().brut("dialogue.caisse.banque", Map.of()).isEmpty()) {
            lignes.add(this.plugin.messages().texte("dialogue.caisse.banque", Map.of("banque", Prix.ecrire(banque.getAsLong()))));
        }
        if (raisonDuRefus != null) {
            lignes.add(raisonDuRefus);
        }
        this.plugin.dialogueMontant().ouvrir(joueur, lignes, this::apresSaisie);
    }

    /** Un montant refusé : la fenêtre revient avec sa raison, et le son « refus ». */
    private void refuserMontant(Player joueur, Component raisonDuRefus) {
        this.plugin.sons().jouer(joueur, "refus");
        ouvrirFenetre(joueur, raisonDuRefus);
    }

    /**
     * Fil du serveur, bouton cliqué : le montant tapé, puis le guichet, puis le menu rouvert à jour ; un montant refusé
     * rouvre la fenêtre avec sa raison. Le texte tapé ne passe jamais par les codes & : il se montre tel quel.
     */
    private void apresSaisie(Player joueur, DialogueMontant.Saisie saisie) {
        if (!gere(joueur)) {
            return;
        }
        long montant;
        try {
            montant = Prix.lire(saisie.texte());
        } catch (PrixInvalide e) {
            refuserMontant(joueur, this.plugin.messages().texteAvec(e.cleMessage(), Map.of(), "saisie", saisie(saisie.texte())));
            return;
        }
        Guichet.Issue issue;
        // le versement d'un retrait est rappelé après l'écriture en base, donc le plus souvent après le retour de retirer() ;
        // la suite attend les deux (ce qui est retiré, et si c'est versé) pour dire le montant vraiment retiré, plafonné ou non
        SuiteDeRetrait suite = new SuiteDeRetrait((verse, retire) -> this.plugin.messages().envoyer(joueur,
                verse ? "succes.retrait" : "alerte.retrait-garde", Map.of("montant", Prix.ecrire(retire))),
                e -> this.plugin.getLogger().log(Level.WARNING, "message de retrait de " + joueur.getName() + " pas envoyé", e));
        try {
            UUID id = joueur.getUniqueId();
            issue = switch (saisie.sens()) {
                case DEPOT -> this.plugin.guichet().deposer(id, this.machine.ile(), montant);
                case RETRAIT -> this.plugin.guichet().retirer(id, this.machine.ile(), montant, suite);
                case DEPUIS_BANQUE -> this.plugin.guichet().depuisLaBanque(id, this.machine.ile(), montant,
                        this.plugin.acces().banque(joueur, this.machine.ile()));
                case VERS_BANQUE -> this.plugin.guichet().versLaBanque(id, this.machine.ile(), montant,
                        this.plugin.acces().banque(joueur, this.machine.ile()));
            };
        } catch (RuntimeException e) {
            this.plugin.getLogger().log(Level.WARNING, "caisse de l'île " + this.machine.ile() + " : opération de "
                    + joueur.getName() + " interrompue", e);
            refuserMontant(joueur, this.plugin.messages().texte("erreur.base", Map.of()));
            return;
        }
        if (!issue.ok()) {
            String cle = switch (issue.echec()) {
                case MONTANT_NUL -> "erreur.montant-nul";
                case SOLDE_JOUEUR -> "erreur.solde-joueur";
                case CAISSE_VIDE -> "erreur.caisse-vide";
                case ECRITURE -> "erreur.base";
                case BANQUE_DROIT -> saisie.sens() == DialogueMontant.Sens.DEPUIS_BANQUE ? "erreur.banque-droit-retrait"
                        : "erreur.banque-droit-depot";
                case BANQUE_INSUFFISANTE -> "erreur.banque-insuffisante";
                case BANQUE_PLEINE -> "erreur.banque-pleine";
                case BANQUE_INDISPONIBLE -> "erreur.banque-indisponible";
                case ILE_FERMEE -> null;
            };
            if (cle == null) {
                // l'île n'existe plus : plus de caisse à remplir, la fenêtre se ferme et le joueur lit pourquoi
                this.plugin.retours().avertir(joueur, "sous-titres.machine-retiree", Map.of());
                return;
            }
            refuserMontant(joueur, this.plugin.messages().texte(cle, Map.of("montant", Prix.ecrire(montant))));
            return;
        }
        if (saisie.sens() == DialogueMontant.Sens.DEPOT || saisie.sens() == DialogueMontant.Sens.DEPUIS_BANQUE) {
            this.plugin.messages().envoyer(joueur, saisie.sens() == DialogueMontant.Sens.DEPOT ? "succes.depot" : "succes.depuis-banque",
                    Map.of("montant", Prix.ecrire(issue.montant()), "solde", Prix.ecrire(issue.soldeCaisse())));
            this.plugin.sons().jouer(joueur, "validation");
        } else if (saisie.sens() == DialogueMontant.Sens.VERS_BANQUE) {
            if (issue.plafond(montant) != Guichet.Plafond.AUCUN) {
                this.plugin.messages().envoyer(joueur, issue.plafond(montant) == Guichet.Plafond.RESERVE
                        ? "alerte.retrait-plafonne-reserve" : "alerte.retrait-plafonne",
                        Map.of("montant", Prix.ecrire(issue.montant()), "reserve", Prix.ecrire(issue.reserve())));
            }
            this.plugin.messages().envoyer(joueur, "succes.vers-banque",
                    Map.of("montant", Prix.ecrire(issue.montant()), "solde", Prix.ecrire(issue.soldeCaisse())));
            this.plugin.sons().jouer(joueur, "validation");
        } else {
            switch (issue.plafond(montant)) {
                case SOLDE -> this.plugin.messages().envoyer(joueur, "alerte.retrait-plafonne",
                        Map.of("montant", Prix.ecrire(issue.montant())));
                case RESERVE -> this.plugin.messages().envoyer(joueur, "alerte.retrait-plafonne-reserve",
                        Map.of("montant", Prix.ecrire(issue.montant()), "reserve", Prix.ecrire(issue.reserve())));
                case AUCUN -> { }
            }
            suite.montant(issue.montant());
            this.plugin.sons().jouer(joueur, "validation");
        }
        // « Caisse vide » ou « Clic droit pour jouer » (« pour miser ») sur les machines et les tables de l'île
        this.plugin.caisseChangee(this.machine.ile());
        rouvrir(joueur);
    }

    private void rouvrir(Player joueur) {
        if (gere(joueur)) {
            new MenuProprietaire(this.plugin, this.machine).ouvrir(joueur);
        }
    }
}
