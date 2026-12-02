package org.Cry_Legende.sHCasino.menus;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.duel.Duel;
import org.Cry_Legende.sHCasino.duel.Duels;
import org.Cry_Legende.sHCasino.duel.Partage;
import org.Cry_Legende.sHCasino.ile.Role;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.parties.JeuMachineASous;
import org.Cry_Legende.sHCasino.parties.JeuPileOuFace;
import org.Cry_Legende.sHCasino.parties.Refus;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.rendu.Etiquette;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.IllegalPluginAccessException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Le menu d'un joueur sur une table de Pile ou Face, un par joueur qui le regarde (menus/pile-ou-face.yml, textes dans
 * messages.yml, menus.pile-ou-face). Il suit le duel de la table, relu à chaque dessin : au repos (CHOIX) il propose les mises
 * que le propriétaire a activées et les deux côtés ; devant le duel ouvert d'un autre (ACCEPTER) il propose de le relever ;
 * devant son propre duel (MIEN) il propose de l'annuler. Qui gère le casino de l'île y trouve en plus le bouton « Gérer la
 * table », vers le menu de la table. Un clic refusé écrit sa raison en tête de l'infobulle du bouton cliqué,
 * jusqu'au clic suivant ; un duel pris entre-temps redessine le menu dans son nouveau mode, la raison sur l'en-tête.
 *
 * <p>Les clics passent d'abord sur le fil du serveur : l'argent et les duels ne se touchent que là. Chaque clic revérifie
 * que le casino est prêt et que la table est encore posée ; le rôle du joueur sur l'île est relu par {@link Duels} lui-même.
 */
public final class MenuPileOuFace extends Menu {

    /** Ce que le menu montre : le choix d'une mise et d'un côté, le duel d'un autre à relever, son propre duel. */
    public enum Mode { CHOIX, ACCEPTER, MIEN }

    private static final String ENTETE = "entete";

    private final SHCasino plugin;
    private final Machine table;
    private final UUID joueur;
    private Mode mode;
    /** La mise choisie (au repos) ; la plus petite permise tant que le joueur n'en a pas choisi. Un dessin ne la change jamais. */
    private long choisie;
    /**
     * Ce que le joueur a pu lire : la mise et la commission à l'ouverture, puis celles du dernier refus pour réglages changés
     * (la mise qu'il choisit lui-même s'y ajoute). Un dessin n'y touche pas : un réglage changé redessine le menu, mais la
     * première mise qui suit est refusée une fois.
     */
    private ReglagesLus.PileOuFace lu;
    /** Le numéro du duel tel que le menu l'a dessiné : celui que le clic « relever » porte. */
    private long numeroVu;
    /** Le bouton dont le dernier clic a été refusé, et la raison qu'il montre jusqu'au clic suivant ; null sinon. */
    private String boutonRefuse;
    private Component raison;
    /** Nombre de fois que le menu a été dessiné en entier : dit si un clic l'a déjà redessiné. */
    private int dessins;
    /** Au repos : vrai quand le joueur a choisi de jouer contre la caisse plutôt qu'en duel. */
    private boolean contreCaisse;
    /** Ce que la caisse paie, en centièmes de la mise, tel que les boutons l'ont écrit (un rechargement qui le change refuse une fois). */
    private int paieVue;

    public MenuPileOuFace(SHCasino plugin, Machine table, UUID joueur) {
        super(plugin.menuPileOuFace().duel().lignes(), plugin.messages().texte("menus.pile-ou-face.titre",
                Map.of("nom", MenuProprietaire.nom(plugin, table))));
        this.plugin = plugin;
        this.table = table;
        this.joueur = joueur;
        Settings.PileOuFace reglages = plugin.settings().pileOuFace();
        List<Long> permises = JeuPileOuFace.misesPermises(table, reglages);
        this.choisie = permises.get(0);
        this.lu = ReglagesLus.PileOuFace.maintenant(this.choisie, permises, JeuPileOuFace.commission(table, reglages));
        this.mode = lireMode();
        dessiner();
    }

    public Machine table() {
        return this.table;
    }

    public UUID joueur() {
        return this.joueur;
    }

    public Mode mode() {
        return this.mode;
    }

    /** Le duel de la table ; null quand elle n'en a pas encore ou que le casino n'est pas prêt (dessiné au repos). */
    private Duel duel() {
        Duels duels = this.plugin.duels();
        return duels == null ? null : duels.de(this.table).orElse(null);
    }

    private Mode lireMode() {
        Duel duel = duel();
        if (duel == null || duel.phase() != Duel.Phase.OUVERT) {
            return Mode.CHOIX;
        }
        return this.joueur.equals(duel.challenger()) ? Mode.MIEN : Mode.ACCEPTER;
    }

    /**
     * Pure : les variables d'un bouton de côté. {@code gain} est ce que reçoit le gagnant, les deux mises moins la commission ;
     * « ? » quand la mise et la commission ne se partagent pas (la mise du bouton n'est alors pas jouable).
     */
    static Map<String, String> variablesCote(String cote, long mise, int commission, BigDecimal taxePourcent) {
        String gain;
        try {
            gain = Prix.ecrire(Partage.de(mise, commission, taxePourcent).gain());
        } catch (RuntimeException e) {
            gain = "?";
        }
        return Map.of("cote", cote, "mise", Prix.ecrire(mise), "gain", gain, "commission", Duels.pourcent(commission));
    }

    // --- dessin ----------------------------------------------------------------------------------------------------------

    /** Tout le menu depuis le duel de la table, le mode relu : un duel ouvert, pris, expiré ou annulé entre-temps le change. */
    public void dessiner() {
        this.dessins++;
        this.mode = lireMode();
        ConfigPileOuFace config = this.plugin.menuPileOuFace();
        ConfigMenu c = config.duel();
        Messages t = this.plugin.messages();
        Settings s = this.plugin.settings();
        Duel duel = duel();
        vider();
        ItemStack fond = objetSimple(c.fond(), Component.text(" "), List.of());
        for (int i = 0; i < c.lignes() * 9; i++) {
            poser(i, fond, null);
        }
        poserEntete(duel);
        switch (this.mode) {
            case CHOIX -> dessinerChoix(config, c, t, s);
            case ACCEPTER -> dessinerAccepter(c, t, s, duel);
            case MIEN -> dessinerMien(c, t, s, duel);
        }
        poser(c.caseDe("fermer"), objetSimple(c.objet("fermer", "objet"), t.texte("menus.pile-ou-face.fermer.nom", Map.of()),
                List.of()), e -> e.getWhoClicked().closeInventory());
        if (gere()) {
            poser(c.caseDe("gerer"), objetSimple(c.objet("gerer", "objet"), t.texte("menus.pile-ou-face.gerer.nom", Map.of()),
                    t.lignes("menus.pile-ou-face.gerer.description", Map.of())), e -> gerer((Player) e.getWhoClicked()));
        }
    }

    /** Vrai quand celui qui regarde ce menu gère le casino de l'île de la table (le chef, ou un membre qui en a le droit). */
    private boolean gere() {
        Player present = this.plugin.getServer().getPlayer(this.joueur);
        return present != null && this.plugin.acces().role(present, this.table.ile()).orElse(null) == Role.GESTIONNAIRE;
    }

    /** Bouton « Gérer la table » : le menu de la table, s'il la gère encore ; sinon ce menu se redessine sans le bouton. */
    private void gerer(Player cliqueur) {
        if (!this.plugin.pret() || this.table.retiree()) {
            cliqueur.closeInventory();
            return;
        }
        if (!gere()) {
            dessiner();
            return;
        }
        this.plugin.ouvrirMenuProprietaire(cliqueur, this.table);
    }

    /** L'en-tête seul : une seconde du décompte de plus. Un changement de mode redessine tout. */
    public void entete() {
        if (lireMode() != this.mode) {
            dessiner();
            return;
        }
        poserEntete(duel());
    }

    private void poserEntete(Duel duel) {
        ConfigMenu c = this.plugin.menuPileOuFace().duel();
        Messages t = this.plugin.messages();
        Settings.PileOuFace reglages = this.plugin.settings().pileOuFace();
        Map<String, String> v = new HashMap<>();
        v.put("nom", MenuProprietaire.nom(this.plugin, this.table));
        v.put("commission", Duels.pourcent(JeuPileOuFace.commission(this.table, reglages)));
        v.put("attente", String.valueOf(reglages.attenteSecondes()));
        // la barre qui se vide n'existe que pendant l'attente d'un duel ouvert : ailleurs sa ligne ne se montre pas
        v.put("barre", "");
        String nom;
        String description;
        switch (this.mode) {
            case ACCEPTER -> {
                nom = "menus.pile-ou-face.entete.nom-accepter";
                description = "menus.pile-ou-face.entete.description-accepter";
                variablesDuel(v, duel);
            }
            case MIEN -> {
                nom = "menus.pile-ou-face.entete.nom-mien";
                description = "menus.pile-ou-face.entete.description-mien";
                variablesDuel(v, duel);
            }
            default -> {
                boolean caisse = this.contreCaisse && JeuPileOuFace.contreCaisseActif(this.table, reglages);
                nom = caisse ? "menus.pile-ou-face.entete.nom-caisse" : "menus.pile-ou-face.entete.nom-choix";
                description = caisse ? "menus.pile-ou-face.entete.description-caisse" : "menus.pile-ou-face.entete.description-choix";
                v.put("paie", JeuMachineASous.multiplicateur(reglages.contreCaisse().paieCentiemes()));
            }
        }
        poser(c.caseDe(ENTETE), objetSimple(c.objet(ENTETE, "objet"), t.texte(nom, v), avecRaison(ENTETE, t.lignesSansVides(description, v))), null);
    }

    /** Ce que dit un duel ouvert : qui l'a ouvert, son côté et le côté libre, la mise, le gain, le temps qui reste. */
    private void variablesDuel(Map<String, String> v, Duel duel) {
        if (duel == null || duel.challenger() == null) {
            return;
        }
        Messages t = this.plugin.messages();
        v.putAll(variablesCote(JeuPileOuFace.cote(t, duel.cote().autre()), duel.mise(), duel.commission(),
                this.plugin.settings().taxePourcent()));
        v.put("joueur", duel.nomChallenger());
        v.put("cote", JeuPileOuFace.cote(t, duel.cote()));
        v.put("autre", JeuPileOuFace.cote(t, duel.cote().autre()));
        v.put("secondes", String.valueOf(duel.secondesRestantes()));
        v.put("barre", Etiquette.barre(this.plugin.settings().attente().barre(), duel.secondesRestantes(), duel.attenteTotale()));
    }

    private void dessinerChoix(ConfigPileOuFace config, ConfigMenu c, Messages t, Settings s) {
        Settings.PileOuFace reglages = s.pileOuFace();
        List<Long> permises = JeuPileOuFace.misesPermises(this.table, reglages);
        // une mise éteinte depuis se montre remplacée par la plus petite, sans que le choix du joueur ne change : sa mise reste refusée
        long affichee = permises.contains(this.choisie) ? this.choisie : permises.get(0);
        int commission = JeuPileOuFace.commission(this.table, reglages);
        List<Long> toutes = reglages.mises();
        int rang = 0;
        for (long mise : toutes) {
            if (!permises.contains(mise)) {
                continue;
            }
            if (rang >= config.casesMises().size()) {
                break;
            }
            boolean choisie = mise == affichee;
            Map<String, String> v = Map.of("mise", Prix.ecrire(mise));
            ItemStack objet = objetSimple(config.objetMise(), t.texte(choisie ? "menus.pile-ou-face.mise.nom-choisie"
                            : "menus.pile-ou-face.mise.nom", v),
                    t.lignes(choisie ? "menus.pile-ou-face.mise.description-choisie" : "menus.pile-ou-face.mise.description", v));
            if (choisie) {
                ItemMeta meta = objet.getItemMeta();
                meta.setEnchantmentGlintOverride(true);
                objet.setItemMeta(meta);
            }
            poser(config.casesMises().get(rang++), objet, e -> choisir((Player) e.getWhoClicked(), mise));
        }
        boolean caisseOfferte = JeuPileOuFace.contreCaisseActif(this.table, reglages);
        if (!caisseOfferte) {
            this.contreCaisse = false;
        }
        int paie = reglages.contreCaisse().paieCentiemes();
        this.paieVue = paie;
        if (caisseOfferte) {
            Map<String, String> vm = Map.of("paie", JeuMachineASous.multiplicateur(paie));
            poserMode(c, t, "mode-duel", !this.contreCaisse, vm, false);
            poserMode(c, t, "mode-caisse", this.contreCaisse, vm, true);
        }
        for (Duel.Cote cote : Duel.Cote.values()) {
            if (this.contreCaisse) {
                Map<String, String> v = variablesCaisse(JeuPileOuFace.cote(t, cote), affichee, paie);
                poser(c.caseDe(cote.id()), objetSimple(c.objet(cote.id(), "objet"), t.texte("menus.pile-ou-face.cote.nom", v),
                        avecRaison(cote.id(), t.lignes("menus.pile-ou-face.cote.description-caisse", v))),
                        e -> jouerContreCaisse((Player) e.getWhoClicked(), cote));
                continue;
            }
            Map<String, String> v = variablesCote(JeuPileOuFace.cote(t, cote), affichee, commission, s.taxePourcent());
            poser(c.caseDe(cote.id()), objetSimple(c.objet(cote.id(), "objet"), t.texte("menus.pile-ou-face.cote.nom", v),
                    avecRaison(cote.id(), t.lignes("menus.pile-ou-face.cote.description", v))),
                    e -> ouvrirDuel((Player) e.getWhoClicked(), cote));
        }
    }

    /** Un des deux boutons de mode (duel ou contre la caisse) : le mode choisi brille. */
    private void poserMode(ConfigMenu c, Messages t, String bouton, boolean choisi, Map<String, String> v, boolean caisse) {
        String cle = "menus.pile-ou-face." + bouton + ".";
        ItemStack objet = objetSimple(c.objet(bouton, "objet"), t.texte(cle + (choisi ? "nom-choisi" : "nom"), v),
                t.lignes(cle + "description", v));
        if (choisi) {
            ItemMeta meta = objet.getItemMeta();
            meta.setEnchantmentGlintOverride(true);
            objet.setItemMeta(meta);
        }
        poser(c.caseDe(bouton), objet, e -> choisirMode((Player) e.getWhoClicked(), caisse));
    }

    /** Pure : les variables d'un côté contre la caisse, {@code gain} = ce que la caisse paie si ce côté sort. */
    static Map<String, String> variablesCaisse(String cote, long mise, int paieCentiemes) {
        String gain;
        try {
            gain = Prix.ecrire(Math.multiplyExact(mise, (long) paieCentiemes) / 100);
        } catch (ArithmeticException e) {
            gain = "?";
        }
        return Map.of("cote", cote, "mise", Prix.ecrire(mise), "gain", gain, "paie", JeuMachineASous.multiplicateur(paieCentiemes));
    }

    private void dessinerAccepter(ConfigMenu c, Messages t, Settings s, Duel duel) {
        if (duel == null) {
            return;
        }
        this.numeroVu = duel.numero();
        for (Duel.Cote cote : Duel.Cote.values()) {
            Map<String, String> v = new HashMap<>(variablesCote(JeuPileOuFace.cote(t, cote), duel.mise(), duel.commission(),
                    s.taxePourcent()));
            v.put("joueur", duel.nomChallenger());
            if (cote == duel.cote()) {
                poser(c.caseDe(cote.id()), objetSimple(c.objet(cote.id(), "objet"), t.texte("menus.pile-ou-face.cote.nom-pris", v),
                        avecRaison(cote.id(), List.of())), e -> this.plugin.sons().jouer((Player) e.getWhoClicked(), "refus"));
            } else {
                poser(c.caseDe(cote.id()), objetSimple(c.objet(cote.id(), "objet"), t.texte("menus.pile-ou-face.cote.nom", v),
                        avecRaison(cote.id(), t.lignes("menus.pile-ou-face.cote.description-accepter", v))),
                        e -> accepterDuel((Player) e.getWhoClicked()));
            }
        }
    }

    private void dessinerMien(ConfigMenu c, Messages t, Settings s, Duel duel) {
        if (duel == null) {
            return;
        }
        this.numeroVu = duel.numero();
        for (Duel.Cote cote : Duel.Cote.values()) {
            Map<String, String> v = variablesCote(JeuPileOuFace.cote(t, cote), duel.mise(), duel.commission(), s.taxePourcent());
            poser(c.caseDe(cote.id()), objetSimple(c.objet(cote.id(), "objet"),
                    t.texte(cote == duel.cote() ? "menus.pile-ou-face.cote.nom-mien" : "menus.pile-ou-face.cote.nom-libre", v),
                    List.of()), null);
        }
        Map<String, String> v = Map.of("mise", Prix.ecrire(duel.mise()));
        poser(c.caseDe("annuler"), objetSimple(c.objet("annuler", "objet"), t.texte("menus.pile-ou-face.annuler.nom", v),
                avecRaison("annuler", t.lignes("menus.pile-ou-face.annuler.description", v))),
                e -> annulerDuel((Player) e.getWhoClicked()));
    }

    /** La description d'un bouton, précédée de la raison de son dernier refus s'il vient d'être refusé. */
    private List<Component> avecRaison(String bouton, List<Component> lignes) {
        if (this.raison == null || !bouton.equals(this.boutonRefuse)) {
            return lignes;
        }
        List<Component> toutes = new ArrayList<>(lignes.size() + 1);
        toutes.add(this.raison);
        toutes.addAll(lignes);
        return toutes;
    }

    // --- clics ---------------------------------------------------------------------------------------------------------

    @Override
    void clicEnHaut(InventoryClickEvent evenement) {
        surLeFil(evenement, () -> super.clicEnHaut(evenement));
    }

    /** Un clic dans l'inventaire du joueur ne fait rien, sinon effacer la raison du dernier refus. */
    @Override
    protected void clicEnBas(InventoryClickEvent evenement) {
        surLeFil(evenement, () -> { });
    }

    /** Le clic passe sur le fil du serveur avant de toucher à quoi que ce soit (il arrive parfois sur le fil d'une région). */
    private void surLeFil(InventoryClickEvent evenement, Runnable bouton) {
        if (!(evenement.getWhoClicked() instanceof Player cliqueur)) {
            return;
        }
        try {
            this.plugin.surLeFilDuServeur(() -> apresClic(cliqueur, bouton));
        } catch (IllegalPluginAccessException arret) {
            // le plugin s'arrête : ses menus se ferment, le clic ne compte pas
        }
    }

    /**
     * Fil du serveur. Un menu fermé entre le clic et ce moment ne fait rien. Le clic efface la raison du dernier refus ; s'il
     * ne redessine pas le menu lui-même, le menu se redessine sans elle.
     */
    private void apresClic(Player cliqueur, Runnable bouton) {
        if (!devant(cliqueur)) {
            return;
        }
        boolean affichee = this.raison != null;
        this.raison = null;
        this.boutonRefuse = null;
        int avant = this.dessins;
        if (!this.plugin.pret() || this.table.retiree()) {
            cliqueur.closeInventory();
            this.plugin.retours().avertir(cliqueur, "sous-titres.machine-retiree", Map.of());
            return;
        }
        bouton.run();
        if (affichee && this.dessins == avant && devant(cliqueur)) {
            dessiner();
        }
    }

    private void choisirMode(Player cliqueur, boolean caisse) {
        this.contreCaisse = caisse;
        this.plugin.sons().jouer(cliqueur, "clic");
        dessiner();
    }

    /**
     * Un côté contre la caisse : la pièce part tout de suite avec la mise choisie, aux réglages que le joueur a lus (mise
     * encore permise, jeu encore proposé, même paie) ; sinon rien ne bouge et la raison s'écrit sur le bouton.
     */
    private void jouerContreCaisse(Player cliqueur, Duel.Cote cote) {
        Settings s = this.plugin.settings();
        Settings.PileOuFace reglages = s.pileOuFace();
        List<Long> permises = JeuPileOuFace.misesPermises(this.table, reglages);
        int paie = reglages.contreCaisse().paieCentiemes();
        if (!permises.contains(this.choisie) || !JeuPileOuFace.contreCaisseActif(this.table, reglages) || paie != this.paieVue) {
            reglagesChanges(cliqueur, cote.id(), permises, JeuPileOuFace.commission(this.table, reglages));
            return;
        }
        Modele modele = this.plugin.modeles().get(this.table.modele());
        if (modele == null || modele.piece() == null) {
            refuser(cliqueur, cote.id(), Refus.INDISPONIBLE, this.choisie);
            return;
        }
        long mise = this.choisie;
        Refus refus;
        try {
            refus = this.plugin.duels().contreLaCaisse(this.joueur, cliqueur.getName(),
                    this.plugin.messages().brut("noms.caisse", Map.of()), this.table,
                    new Duels.Pari(mise, cote, permises, paie, Duels.Regles.de(s)), JeuPileOuFace.dureeLancer(modele, reglages.vol()));
        } catch (RuntimeException e) {
            // la réserve et la mise sont rendues avant que l'erreur ne remonte
            this.plugin.getLogger().log(Level.WARNING, "partie contre la caisse de " + cliqueur.getName() + " sur la table "
                    + this.table.id() + " pas jouée, sa mise lui est rendue", e);
            refus = Refus.BASE;
        }
        if (refus == null) {
            // les suites ferment les menus de la table et lancent la pièce
            this.plugin.sons().jouer(cliqueur, "validation");
            return;
        }
        refuser(cliqueur, cote.id(), refus, mise);
    }

    private void choisir(Player cliqueur, long mise) {
        this.choisie = mise;
        this.lu = this.lu.avecMise(mise);
        this.plugin.sons().jouer(cliqueur, "clic");
        dessiner();
    }

    /**
     * Un côté au repos : le duel s'ouvre avec la mise choisie, la commission et les règles de maintenant, mais seulement aux
     * réglages que le joueur a lus. Une mise plus permise, ou une commission changée, refuse sans bouger d'argent : la mise
     * n'est jamais remplacée par une autre.
     */
    private void ouvrirDuel(Player cliqueur, Duel.Cote cote) {
        Duels duels = this.plugin.duels();
        Settings s = this.plugin.settings();
        List<Long> permises = JeuPileOuFace.misesPermises(this.table, s.pileOuFace());
        int commission = JeuPileOuFace.commission(this.table, s.pileOuFace());
        if (!this.lu.accepte(ReglagesLus.PileOuFace.maintenant(this.choisie, permises, commission))) {
            reglagesChanges(cliqueur, cote.id(), permises, commission);
            return;
        }
        long mise = this.choisie;
        Refus refus;
        try {
            refus = duels.ouvrir(this.joueur, cliqueur.getName(), this.table, new Duels.Ouverture(mise, cote, permises,
                    commission, Duels.Regles.de(s)));
        } catch (RuntimeException e) {
            // la mise est déjà rendue au joueur avant que l'erreur ne remonte
            this.plugin.getLogger().log(Level.WARNING, "duel de " + cliqueur.getName() + " sur la table " + this.table.id()
                    + " pas ouvert, sa mise lui est rendue", e);
            refus = Refus.BASE;
        }
        if (refus == null) {
            this.plugin.sons().jouer(cliqueur, "validation");
            cliqueur.closeInventory();
            return;
        }
        refuser(cliqueur, cote.id(), refus, mise);
    }

    /**
     * Une mise demandée aux réglages que le joueur n'a pas lus : rien ne bouge. Le menu garde sa mise si elle est encore
     * permise, sinon prend la plus petite, qu'il montre déjà ; les réglages d'à présent sont lus d'un coup (la prochaine mise
     * est prise à ceux-là), la raison s'écrit en tête du bouton cliqué, avec le son « refus ».
     */
    private void reglagesChanges(Player cliqueur, String bouton, List<Long> permises, int commission) {
        if (!permises.contains(this.choisie)) {
            this.choisie = permises.get(0);
        }
        this.lu = ReglagesLus.PileOuFace.maintenant(this.choisie, permises, commission);
        this.boutonRefuse = bouton;
        this.raison = this.plugin.messages().texte("menus.pile-ou-face.refus-reglages", Map.of());
        dessiner();
        this.plugin.sons().jouer(cliqueur, "refus");
    }

    /** « Relever » : le duel que le menu a dessiné, sa durée de lancer prise sur le modèle de la table. */
    private void accepterDuel(Player cliqueur) {
        Modele modele = this.plugin.modeles().get(this.table.modele());
        Duel duel = duel();
        long mise = duel == null ? 0 : duel.mise();
        if (modele == null || modele.piece() == null) {
            refuser(cliqueur, ENTETE, Refus.INDISPONIBLE, mise);
            return;
        }
        Refus refus;
        try {
            refus = this.plugin.duels().accepter(this.joueur, cliqueur.getName(), this.table, this.numeroVu,
                    JeuPileOuFace.dureeLancer(modele, this.plugin.settings().pileOuFace().vol()));
        } catch (RuntimeException e) {
            // sa mise est rendue avant que l'erreur ne remonte, le duel reste ouvert
            this.plugin.getLogger().log(Level.WARNING, "duel de la table " + this.table.id() + " pas relevé par " + cliqueur.getName()
                    + ", sa mise lui est rendue", e);
            refus = Refus.BASE;
        }
        if (refus == null) {
            // les suites ferment les menus de la table et lancent la pièce
            return;
        }
        refuser(cliqueur, seCote(duel), refus, mise);
    }

    /** Le côté libre du duel : le bouton que le joueur vient de cliquer. */
    private static String seCote(Duel duel) {
        return duel == null || duel.cote() == null ? ENTETE : duel.cote().autre().id();
    }

    private void annulerDuel(Player cliqueur) {
        if (this.plugin.duels().annuler(this.joueur, this.table)) {
            cliqueur.closeInventory();
            return;
        }
        // le duel n'est plus le sien (pris, expiré) : le menu se redessine dans son nouveau mode
        dessiner();
    }

    /**
     * Un clic refusé : la raison s'écrit en tête du bouton cliqué, avec le son « refus ». Un duel qui n'est plus libre
     * redessine le menu dans son nouveau mode, la raison sur l'en-tête. Un joueur devenu membre de l'île voit le menu se fermer.
     */
    private void refuser(Player cliqueur, String bouton, Refus refus, long mise) {
        if (refus.muet()) {
            return;
        }
        if (refus == Refus.MEMBRE) {
            cliqueur.closeInventory();
            this.plugin.retours().refus(cliqueur, Refus.MEMBRE, Map.of());
            return;
        }
        // un duel qui n'est plus libre change le menu entier : sa raison se lit sur l'en-tête, pas sur un bouton qui a changé
        this.boutonRefuse = refus == Refus.DUEL_PRIS ? ENTETE : bouton;
        this.raison = this.plugin.messages().texte(refus.cle(), Map.of("mise", Prix.ecrire(mise)));
        dessiner();
        this.plugin.sons().jouer(cliqueur, "refus");
    }

    private boolean devant(Player cliqueur) {
        return cliqueur.getOpenInventory().getTopInventory().getHolder(false) == this;
    }
}
