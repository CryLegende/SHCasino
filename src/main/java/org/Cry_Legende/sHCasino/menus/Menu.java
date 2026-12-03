package org.Cry_Legende.sHCasino.menus;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Un menu du plugin : un inventaire dont chaque case peut porter une action. Tous les clics sont annulés (rien ne se
 * prend ni ne se pose) ; un clic dans l'inventaire du joueur, en bas, est passé à {@link #clicEnBas}.
 */
public abstract class Menu implements InventoryHolder {

    private final Inventory inventaire;
    private final Map<Integer, Consumer<InventoryClickEvent>> actions = new HashMap<>();

    protected Menu(int lignes, Component titre) {
        this.inventaire = Bukkit.createInventory(this, lignes * 9, titre);
    }

    @Override
    public @NotNull Inventory getInventory() {
        return this.inventaire;
    }

    protected void poser(int caseMenu, ItemStack objet, Consumer<InventoryClickEvent> action) {
        if (caseMenu < 0 || caseMenu >= this.inventaire.getSize()) {
            return;
        }
        this.inventaire.setItem(caseMenu, objet);
        if (action == null) {
            this.actions.remove(caseMenu);
        } else {
            this.actions.put(caseMenu, action);
        }
    }

    /**
     * Les objets montrés gardent leur vrai nombre au-delà de 64 (le jeu affiche le nombre envoyé) : seulement pour des
     * vitrines, aucun clic ne prend ni ne pose rien dans un menu.
     */
    protected void nombresReels() {
        this.inventaire.setMaxStackSize(Integer.MAX_VALUE);
    }

    protected void vider() {
        this.inventaire.clear();
        this.actions.clear();
    }

    /**
     * Le cadre des menus du serveur : la vitre du fond sur tout le tour du menu, celle d'accent sur ses cases d'accent, le
     * reste vide. Les boutons posés ensuite recouvrent les vitres de leur case. Les vitres n'ont pas d'infobulle.
     */
    protected void poserCadre(ConfigMenu config) {
        ItemStack bord = vitre(config.fond());
        int lignes = config.lignes();
        for (int i = 0; i < lignes * 9; i++) {
            int ligne = i / 9;
            int colonne = i % 9;
            if (ligne == 0 || ligne == lignes - 1 || colonne == 0 || colonne == 8) {
                poser(i, bord, null);
            }
        }
        ItemStack accent = vitre(config.accent());
        for (int i : config.casesAccents()) {
            poser(i, accent, null);
        }
    }

    /** Une vitre de décor : sans nom ni infobulle. */
    public static ItemStack vitre(org.bukkit.Material materiau) {
        ItemStack vitre = ItemStack.of(materiau);
        vitre.setData(io.papermc.paper.datacomponent.DataComponentTypes.TOOLTIP_DISPLAY,
                io.papermc.paper.datacomponent.item.TooltipDisplay.tooltipDisplay().hideTooltip(true).build());
        return vitre;
    }

    /** Une liste montre 4 lignes de contenu, une ligne de vitre, puis la ligne des boutons. */
    public static final int PAR_PAGE = 36;

    /** La ligne de vitre (cases 36 à 44) et le fond de la ligne des boutons (45 à 53) d'une liste. */
    protected void poserCadreDeListe(ConfigMenu config) {
        ItemStack vitre = objetSimple(config.separateur(), Component.text(" "), List.of());
        ItemStack fond = objetSimple(config.fond(), Component.text(" "), List.of());
        for (int i = PAR_PAGE; i < PAR_PAGE + 9; i++) {
            poser(i, vitre, null);
        }
        for (int i = PAR_PAGE + 9; i < this.inventaire.getSize(); i++) {
            poser(i, fond, null);
        }
    }

    /**
     * Nom d'un objet montré dans un menu : posé comme nom donné, non italique. Le nom de l'objet (item_name) ne suffit
     * pas : sur une tête de joueur, le jeu affiche « X's Head » à sa place.
     */
    public static void nommer(org.bukkit.inventory.meta.ItemMeta meta, Component nom) {
        meta.customName(nom.decorationIfAbsent(net.kyori.adventure.text.format.TextDecoration.ITALIC,
                net.kyori.adventure.text.format.TextDecoration.State.FALSE));
    }

    /** La description de l'objet lui-même (objet SkyHand, objet renommé), une ligne vide, puis ces lignes. */
    public static List<Component> avecSaDescription(ItemStack objet, List<Component> lignes) {
        List<Component> toutes = new ArrayList<>();
        org.bukkit.inventory.meta.ItemMeta meta = objet.getItemMeta();
        if (meta != null && meta.hasLore() && meta.lore() != null && !meta.lore().isEmpty()) {
            toutes.addAll(meta.lore());
            toutes.add(Component.empty());
        }
        toutes.addAll(lignes);
        return toutes;
    }

    /** Un objet à l'infobulle masquée ou à la description cachée cacherait aussi ce que le menu ajoute : elles redeviennent visibles. */
    public static void montrerDescription(ItemStack vitrine) {
        io.papermc.paper.datacomponent.item.TooltipDisplay affichage =
                vitrine.getData(io.papermc.paper.datacomponent.DataComponentTypes.TOOLTIP_DISPLAY);
        if (affichage == null || (!affichage.hideTooltip()
                && !affichage.hiddenComponents().contains(io.papermc.paper.datacomponent.DataComponentTypes.LORE))) {
            return;
        }
        java.util.Set<io.papermc.paper.datacomponent.DataComponentType> caches = new java.util.HashSet<>(affichage.hiddenComponents());
        caches.remove(io.papermc.paper.datacomponent.DataComponentTypes.LORE);
        vitrine.setData(io.papermc.paper.datacomponent.DataComponentTypes.TOOLTIP_DISPLAY,
                io.papermc.paper.datacomponent.item.TooltipDisplay.tooltipDisplay().hiddenComponents(caches).build());
    }

    /**
     * L'objet d'un shop montré dans une liste : son nom, sa propre description puis ces lignes, toujours visibles,
     * à la quantité donnée.
     */
    public static ItemStack vitrine(ItemStack modele, Component nom, List<Component> lignes, int quantite) {
        ItemStack icone = modele.clone();
        icone.setAmount(Math.max(1, Math.min(quantite, icone.getMaxStackSize())));
        org.bukkit.inventory.meta.ItemMeta meta = icone.getItemMeta();
        List<Component> description = avecSaDescription(icone, lignes);
        nommer(meta, nom);
        meta.lore(description);
        icone.setItemMeta(meta);
        montrerDescription(icone);
        return icone;
    }

    /** Bouton ou vitre : un objet du jeu avec ce nom et cette description. */
    public static ItemStack objetSimple(org.bukkit.Material materiau, Component nom, List<Component> description) {
        ItemStack objet = ItemStack.of(materiau);
        org.bukkit.inventory.meta.ItemMeta meta = objet.getItemMeta();
        meta.itemName(nom);
        meta.lore(description);
        objet.setItemMeta(meta);
        return objet;
    }

    /** Un objet qui brille comme un objet enchanté, sans enchantement : il montre la prochaine étape d'un menu. */
    public static ItemStack brillant(ItemStack objet) {
        org.bukkit.inventory.meta.ItemMeta meta = objet.getItemMeta();
        meta.setEnchantmentGlintOverride(true);
        objet.setItemMeta(meta);
        return objet;
    }

    public void ouvrir(Player joueur) {
        joueur.openInventory(this.inventaire);
    }

    /** Clic dans le menu (en haut). */
    void clicEnHaut(InventoryClickEvent evenement) {
        Consumer<InventoryClickEvent> action = this.actions.get(evenement.getRawSlot());
        if (action != null) {
            action.accept(evenement);
        }
    }

    /** Clic dans l'inventaire du joueur, sous le menu ; rien par défaut. */
    protected void clicEnBas(InventoryClickEvent evenement) {
    }
}
