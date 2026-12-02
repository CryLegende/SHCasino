package org.Cry_Legende.sHCasino.menus;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.ile.Role;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.TypeMise;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Modele;
import org.Cry_Legende.sHCasino.parties.JeuRoulette;
import org.Cry_Legende.sHCasino.parties.Refus;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.rendu.Etiquette;
import org.Cry_Legende.sHCasino.roulette.Tour;
import org.Cry_Legende.sHCasino.roulette.ToursRoulette;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.IllegalPluginAccessException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

/**
 * Le tapis de mise d'une roulette, un par joueur qui le regarde (menus/tapis.yml, textes dans messages.yml, menus.tapis).
 * L'en-tête dit le décompte de la manche, la valeur d'un jeton et les jetons posés ; chaque type de mise du profil a sa case,
 * avec les jetons du joueur dessus (en nombre d'objets, et brillant dès le premier). Un clic gauche pose un jeton, un clic
 * droit le reprend. Un jeton refusé écrit sa raison en tête de la description du bouton cliqué, jusqu'au clic suivant.
 *
 * <p>Les clics passent d'abord sur le fil du serveur : l'argent et les manches ne se touchent que là. Chaque clic revérifie
 * que le casino est prêt, que la table est encore posée et que le joueur n'est pas devenu membre de son île.
 */
public final class MenuTapis extends Menu {

    /** Disposition du tapis (cases, objets), dans le dossier du plugin ; les textes sont dans messages.yml. */
    public static final String FICHIER = "menus/tapis.yml";

    private final SHCasino plugin;
    private final Machine table;
    /** Le modèle et le profil que le tapis montre : relus de la table à chaque dessin, jamais figés à l'ouverture. */
    private Modele modele;
    private ProfilRoulette profil;
    private final UUID joueur;
    /**
     * Ce que le joueur a pu lire : la valeur d'un jeton et le profil à l'ouverture, puis ceux du dernier refus pour réglages
     * changés. Un dessin n'y touche pas : un réglage changé redessine le tapis, mais le premier jeton qui suit est refusé une fois.
     */
    private ReglagesLus.Tapis lu;
    /** Le type de mise dont le dernier jeton a été refusé, et la raison qu'il montre jusqu'au clic suivant ; null sinon. */
    private String typeRefuse;
    private Component raison;
    /** Nombre de fois que le tapis a été dessiné en entier : dit si un clic l'a déjà redessiné. */
    private int dessins;

    /**
     * @param modele le modèle de la table au clic (la durée de sa roue fait celle de la bille)
     * @param profil le profil des jetons posés ici : celui de la manche en cours de mises, sinon celui de la table
     */
    public MenuTapis(SHCasino plugin, Machine table, Modele modele, ProfilRoulette profil, UUID joueur) {
        super(plugin.menuTapis().menu().lignes(), plugin.messages().texte("menus.tapis.titre",
                Map.of("nom", MenuProprietaire.nom(plugin, table))));
        this.plugin = plugin;
        this.table = table;
        this.modele = modele;
        this.profil = profil;
        this.joueur = joueur;
        this.lu = new ReglagesLus.Tapis(jeton(tour()), profil.id());
        dessiner();
    }

    public Machine table() {
        return this.table;
    }

    public UUID joueur() {
        return this.joueur;
    }

    /** Tout le tapis depuis la manche de la table : après un jeton de ce joueur, ou un refus écrit sur un bouton. */
    public void dessiner() {
        this.dessins++;
        ConfigTapis config = this.plugin.menuTapis();
        ConfigMenu c = config.menu();
        Messages t = this.plugin.messages();
        Tour tour = tour();
        Etat maintenant = maintenant(tour);
        if (maintenant.profil() != null) {
            this.modele = maintenant.modele();
            this.profil = maintenant.profil();
        }
        vider();
        ItemStack fond = objetSimple(c.fond(), Component.text(" "), List.of());
        for (int i = 0; i < c.lignes() * 9; i++) {
            poser(i, fond, null);
        }
        poserEntete(tour);
        long jeton = jeton(tour);
        List<String> types = new ArrayList<>(this.profil.types().size());
        this.profil.types().forEach(type -> types.add(type.id()));
        for (TypeMise type : this.profil.types()) {
            int caseMenu = config.caseDe(type.id(), types);
            if (caseMenu < 0) {
                continue;
            }
            int jetons = tour == null ? 0 : tour.jetons(this.joueur, type.id());
            Map<String, String> v = variablesMise(type, jeton, jetons);
            List<Component> lignes = t.lignes(jetons == 0 ? "menus.tapis.mise.description" : "menus.tapis.mise.description-jetons", v);
            if (this.raison != null && type.id().equals(this.typeRefuse)) {
                List<Component> avecRaison = new ArrayList<>(lignes.size() + 1);
                avecRaison.add(this.raison);
                avecRaison.addAll(lignes);
                lignes = avecRaison;
            }
            ItemStack objet = objetSimple(config.objetDe(type.id()), t.texte("menus.tapis.mise.nom", v), lignes);
            objet.setAmount(Math.max(1, Math.min(jetons, objet.getMaxStackSize())));
            if (jetons > 0) {
                ItemMeta meta = objet.getItemMeta();
                meta.setEnchantmentGlintOverride(true);
                objet.setItemMeta(meta);
            }
            String id = type.id();
            poser(caseMenu, objet, e -> miser((Player) e.getWhoClicked(), id, e.isRightClick()));
        }
        poser(c.caseDe("fermer"), objetSimple(c.objet("fermer", "objet"), t.texte("menus.tapis.fermer.nom", Map.of()), List.of()),
                e -> e.getWhoClicked().closeInventory());
    }

    /** L'en-tête seul : une seconde du décompte, ou un jeton d'un autre joueur. */
    public void entete() {
        poserEntete(tour());
    }

    private void poserEntete(Tour tour) {
        ConfigMenu c = this.plugin.menuTapis().menu();
        Messages t = this.plugin.messages();
        boolean mises = tour != null && tour.phase() == Tour.Phase.MISES;
        Map<String, String> v = Map.of("nom", MenuProprietaire.nom(this.plugin, this.table),
                "secondes", String.valueOf(tour == null ? 0 : tour.secondesRestantes()),
                "jeton", Prix.ecrire(jeton(tour)),
                "jetons", Prix.ecrireEntier(tour == null ? 0 : tour.jetons(this.joueur)),
                "max", Prix.ecrireEntier(this.plugin.settings().jetonsMaxParJoueur()),
                "jetons-table", Prix.ecrireEntier(tour == null ? 0 : tour.totalJetons()),
                // la barre qui se vide n'existe que pendant les mises : au repos sa ligne ne se montre pas
                "barre", mises ? Etiquette.barre(this.plugin.settings().attente().barre(), tour.secondesRestantes(),
                        tour.decompteTotal()) : "");
        poser(c.caseDe("entete"), objetSimple(c.objet("entete", "objet"),
                t.texte(mises ? "menus.tapis.entete.nom-mises" : "menus.tapis.entete.nom-attente", v),
                t.lignesSansVides("menus.tapis.entete.description", v)), null);
    }

    /**
     * Pure : les variables d'un type de mise sur le tapis. {@code gain} est ce que rendent {@code jetons} jetons de
     * {@code jeton} centimes quand un numéro du type sort, jeton compris.
     */
    static Map<String, String> variablesMise(TypeMise type, long jeton, int jetons) {
        long gain = Math.multiplyExact(Math.multiplyExact((long) jetons, jeton), (long) type.multiplicateur());
        return Map.of("type", type.nom(), "multiplicateur", String.valueOf(type.multiplicateur()), "jetons", Prix.ecrireEntier(jetons),
                "gain", Prix.ecrire(gain));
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
     * Fil du serveur. Un tapis fermé entre le clic et ce moment ne fait rien. Le clic efface la raison du dernier refus ; s'il
     * ne redessine pas le tapis lui-même, le tapis se redessine sans elle.
     */
    private void apresClic(Player cliqueur, Runnable bouton) {
        if (!devant(cliqueur)) {
            return;
        }
        boolean affichee = this.raison != null;
        this.raison = null;
        this.typeRefuse = null;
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

    /** Clic gauche : un jeton sur ce type ; clic droit : le dernier jeton du joueur sur ce type lui revient. */
    private void miser(Player cliqueur, String typeId, boolean reprendre) {
        Role role = this.plugin.acces().role(cliqueur, this.table.ile()).orElse(null);
        if (role == Role.MEMBRE || role == Role.GESTIONNAIRE) {
            // devenu membre de l'île tapis ouvert : il ne joue pas contre la caisse de son île
            cliqueur.closeInventory();
            this.plugin.retours().refus(cliqueur, Refus.MEMBRE, Map.of());
            return;
        }
        ToursRoulette tours = this.plugin.tours();
        int avant = this.dessins;
        if (reprendre) {
            if (tours.reprendre(this.joueur, this.table, typeId)) {
                this.plugin.sons().jouer(cliqueur, "jeton");
                redessinerSiBesoin(avant);
            }
            return;
        }
        Etat maintenant = maintenant(tour());
        if (maintenant.profil() == null) {
            refuser(cliqueur, typeId, Refus.INDISPONIBLE);
            return;
        }
        if (!this.lu.accepte(maintenant.lu())) {
            reglagesChanges(cliqueur, typeId, maintenant);
            return;
        }
        Refus refus;
        try {
            refus = tours.poser(this.joueur, this.table, typeId, ouverture(maintenant));
        } catch (RuntimeException e) {
            // le jeton est déjà rendu au joueur, et la réserve à la caisse, avant que l'erreur ne remonte
            this.plugin.getLogger().log(Level.WARNING, "jeton de " + cliqueur.getName() + " sur la table " + this.table.id()
                    + " pas tenu en gain dû, il lui est rendu", e);
            refus = Refus.BASE;
        }
        if (refus == null) {
            this.plugin.sons().jouer(cliqueur, "jeton");
            redessinerSiBesoin(avant);
            return;
        }
        refuser(cliqueur, typeId, refus);
    }

    /** La manche redessine ce tapis après un jeton ; s'il n'y est pas (elle ne le suit plus), il se redessine ici. */
    private void redessinerSiBesoin(int avant) {
        if (this.dessins == avant) {
            dessiner();
        }
    }

    /** Un jeton refusé : sa raison s'écrit en tête du bouton cliqué, avec le son « refus ». */
    private void refuser(Player cliqueur, String typeId, Refus refus) {
        if (refus.muet()) {
            return;
        }
        String cle = refus == Refus.CAISSE ? "menus.tapis.refus-caisse" : refus.cle();
        this.typeRefuse = typeId;
        this.raison = this.plugin.messages().texte(cle, Map.of("mise", Prix.ecrire(jeton(tour()))));
        dessiner();
        this.plugin.sons().jouer(cliqueur, "refus");
    }

    /**
     * Un jeton demandé aux réglages que le joueur n'a pas lus : rien ne bouge, les réglages d'à présent sont lus d'un coup
     * (le prochain jeton est pris à ceux-là), la raison s'écrit en tête du bouton cliqué, avec le son « refus ».
     */
    private void reglagesChanges(Player cliqueur, String typeId, Etat maintenant) {
        this.lu = maintenant.lu();
        this.modele = maintenant.modele();
        this.profil = maintenant.profil();
        this.typeRefuse = typeId;
        this.raison = this.plugin.messages().texte("menus.tapis.refus-reglages", Map.of());
        dessiner();
        this.plugin.sons().jouer(cliqueur, "refus");
    }

    /** Les réglages d'une table à cet instant : ce que le tapis montre, et ce que le premier jeton prendrait. */
    private record Etat(Modele modele, ProfilRoulette profil, long jeton) {

        /** Ce que le joueur lirait s'il regardait maintenant ; le profil manque quand la table n'en a plus. */
        ReglagesLus.Tapis lu() {
            return new ReglagesLus.Tapis(this.jeton, this.profil == null ? null : this.profil.id());
        }
    }

    /**
     * Les réglages d'à présent : ceux de la manche en cours de mises (elle garde les siens), sinon ceux de la table, relus
     * de la configuration et de ses modèles. Le profil est null quand le modèle n'a plus de roue ni de bille.
     */
    private Etat maintenant(Tour tour) {
        Modele courant = this.plugin.modeles().get(this.table.modele());
        if (tour != null && tour.phase() == Tour.Phase.MISES) {
            return new Etat(courant != null ? courant : this.modele, tour.profil(), tour.jeton());
        }
        ProfilRoulette profil = courant == null || courant.bille() == null ? null
                : JeuRoulette.profil(this.plugin.profilsRoulette(), courant, this.table.profil(),
                this.plugin.settings().profilRouletteParDefaut());
        return new Etat(courant, profil, this.table.mise());
    }

    /** Ce qu'une manche prend à son premier jeton ; une manche déjà en cours de mises garde la sienne. */
    private ToursRoulette.Ouverture ouverture(Etat maintenant) {
        Settings s = this.plugin.settings();
        return new ToursRoulette.Ouverture(maintenant.profil(), maintenant.jeton(), ToursRoulette.Regles.de(s),
                JeuRoulette.dureeTirage(maintenant.modele(), s.roulette().bille()));
    }

    /** La manche de la table ; null quand elle n'en a pas encore ou que le casino n'est pas prêt (dessinée au repos). */
    private Tour tour() {
        ToursRoulette tours = this.plugin.tours();
        return tours == null ? null : tours.de(this.table).orElse(null);
    }

    /** La valeur d'un jeton : celle de la manche en cours de mises, sinon la mise de la table (celle du prochain premier jeton). */
    private long jeton(Tour tour) {
        return tour != null && tour.phase() == Tour.Phase.MISES ? tour.jeton() : this.table.mise();
    }

    private boolean devant(Player cliqueur) {
        return cliqueur.getOpenInventory().getTopInventory().getHolder(false) == this;
    }
}
