package org.Cry_Legende.sHCasino.boutique;

import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.ile.Role;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

/**
 * Un joueur du serveur vu comme acheteur de la boutique : son île et son droit sur le casino par SuperiorSkyblock2, ses
 * points de métier par PlaceholderAPI, et ses éclats d'écho dans son inventaire (les cases du sac, pas l'armure ni la main
 * gauche). Fil du serveur.
 */
public final class AcheteurBukkit implements Acheteur {

    /** Une case du sac qui porte l'objet des éclats ; une écriture dans la pile se fait aussitôt dans l'inventaire. */
    private static final class PileDuSac implements Eclats.Pile {
        private final PlayerInventory sac;
        private final int caseSac;
        private final ItemStack objet;
        private final boolean simple;
        private int nombre;

        PileDuSac(PlayerInventory sac, int caseSac, ItemStack objet, boolean simple) {
            this.sac = sac;
            this.caseSac = caseSac;
            this.objet = objet;
            this.simple = simple;
            this.nombre = objet.getAmount();
        }

        @Override
        public Material type() {
            return this.objet.getType();
        }

        @Override
        public boolean simple() {
            return this.simple;
        }

        @Override
        public int nombre() {
            return this.nombre;
        }

        @Override
        public void nombre(int nombre) {
            this.nombre = Math.max(0, nombre);
            this.sac.setItem(this.caseSac, this.nombre == 0 ? null : this.objet.asQuantity(this.nombre));
        }
    }

    private final SHCasino plugin;
    private final Player joueur;

    public AcheteurBukkit(SHCasino plugin, Player joueur) {
        this.plugin = plugin;
        this.joueur = joueur;
    }

    @Override
    public UUID id() {
        return this.joueur.getUniqueId();
    }

    @Override
    public String nom() {
        return this.joueur.getName();
    }

    @Override
    public Optional<UUID> ile() {
        return this.plugin.acces().ileDe(id()).map(ile -> ile.id());
    }

    @Override
    public boolean gereLeCasino(UUID ile) {
        return this.plugin.acces().role(this.joueur, ile).orElse(Role.VISITEUR) == Role.GESTIONNAIRE;
    }

    @Override
    public OptionalLong points() {
        return PointsMetier.lire(this.plugin, this.joueur, this.plugin.settings().boutique().points().placeholder());
    }

    @Override
    public int eclats() {
        return Eclats.compter(piles(), this.plugin.settings().boutique().eclat());
    }

    @Override
    public boolean placeLibre() {
        return this.joueur.getInventory().firstEmpty() != -1;
    }

    @Override
    public boolean retirerEclats(int nombre) {
        return Eclats.retirer(piles(), this.plugin.settings().boutique().eclat(), nombre);
    }

    @Override
    public void rendreEclats(int nombre) {
        Material eclat = this.plugin.settings().boutique().eclat();
        int reste = nombre;
        while (reste > 0) {
            ItemStack lot = ItemStack.of(eclat, Math.min(reste, eclat.getMaxStackSize()));
            reste -= lot.getAmount();
            for (ItemStack tombe : this.joueur.getInventory().addItem(lot).values()) {
                this.joueur.getWorld().dropItemNaturally(this.joueur.getLocation(), tombe);
            }
        }
    }

    /** Les cases du sac qui portent l'objet des éclats ; sert à compter et à retirer, jamais aux autres objets. */
    private List<PileDuSac> piles() {
        Material eclat = this.plugin.settings().boutique().eclat();
        PlayerInventory sac = this.joueur.getInventory();
        ItemStack[] cases = sac.getStorageContents();
        List<PileDuSac> piles = new ArrayList<>();
        for (int i = 0; i < cases.length; i++) {
            ItemStack objet = cases[i];
            if (objet != null && objet.getType() == eclat && objet.getAmount() > 0) {
                // un objet simple est celui que le jeu donne : tout ce qu'un nom, une description, un modèle ou un plugin y
                // ajoute le rend différent d'un objet neuf
                piles.add(new PileDuSac(sac, i, objet, objet.isSimilar(ItemStack.of(eclat))));
            }
        }
        return piles;
    }
}
