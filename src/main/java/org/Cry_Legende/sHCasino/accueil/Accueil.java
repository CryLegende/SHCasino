package org.Cry_Legende.sHCasino.accueil;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextReplacementConfig;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.dialogues.DialogueChoix;
import org.Cry_Legende.sHCasino.ile.Role;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * L'accueil d'un nouveau propriétaire de machine : la fenêtre qui explique le casino en quatre étapes (remplir la caisse,
 * choisir la mise et le profil, ouvrir la machine, faire venir des joueurs), la ligne de chat qui y mène, et son ouverture
 * automatique à la première machine posée. Le joueur qui l'a lue est noté en base ({@link RegistreAccueil}) : elle ne
 * s'ouvre plus d'elle-même et la ligne ne lui est plus dite. Ne sert que sur le fil du serveur.
 */
public final class Accueil {

    /** Ce que {@link #bienvenue} a fait. */
    public enum Resultat {
        /** La ligne de chat est partie. */
        ENVOYE,
        /** Le joueur a déjà lu l'explication : rien n'est dit. */
        DEJA_VU
    }

    private final SHCasino plugin;
    private final RegistreAccueil registre;

    public Accueil(SHCasino plugin, RegistreAccueil registre) {
        this.plugin = plugin;
        this.registre = registre;
    }

    /** Vrai quand ce joueur a déjà lu l'explication. */
    public boolean dejaVu(UUID joueur) {
        return this.registre.dejaVu(joueur);
    }

    /**
     * Dit à ce joueur, dans le chat, qu'il a une machine de casino, avec le lien « Comment ça marche » qui ouvre l'explication.
     * Rien quand il l'a déjà lue.
     */
    public Resultat bienvenue(Player joueur) {
        FilPrincipal.verifier("ligne d'accueil du casino");
        if (this.registre.dejaVu(joueur.getUniqueId())) {
            return Resultat.DEJA_VU;
        }
        Messages m = this.plugin.messages();
        Component lien = m.texte("info.accueil-lien", Map.of())
                .hoverEvent(HoverEvent.showText(m.texte("info.accueil-lien-survol", Map.of())))
                .clickEvent(ClickEvent.callback(audience -> {
                    if (audience instanceof Player cliqueur) {
                        this.plugin.surLeFilDuServeur(() -> expliquer(cliqueur, null));
                    }
                }, options -> options.uses(ClickCallback.UNLIMITED_USES)
                        .lifetime(Duration.ofHours(this.plugin.settings().accueil().lienHeures()))));
        if (!m.brut("info.accueil-ligne", Map.of()).isEmpty()) {
            joueur.sendMessage(m.chat("info.accueil-ligne", Map.of()).replaceText(TextReplacementConfig.builder()
                    .matchLiteral("{lien}").replacement(lien).build()));
        }
        m.envoyer(joueur, "info.accueil-ligne-suite");
        return Resultat.ENVOYE;
    }

    /** Une décoration vient d'être achetée dans la boutique : la ligne d'accueil, comme pour un don du staff. */
    public void apresAchat(Player joueur) {
        bienvenue(joueur);
    }

    /**
     * Ouvre l'explication à ce joueur, et le note : elle ne s'ouvrira plus d'elle-même. Avec une machine, le bouton
     * « Configurer la machine » ouvre son menu (si le joueur la gère encore à ce moment-là).
     */
    public void expliquer(Player joueur, Machine machine) {
        FilPrincipal.verifier("explication du casino");
        this.registre.marquer(joueur.getUniqueId());
        Messages m = this.plugin.messages();
        List<Component> lignes = new ArrayList<>(m.lignes("dialogue.accueil.titre", Map.of()));
        lignes.addAll(m.lignes("dialogue.accueil.etapes", Map.of()));
        List<DialogueChoix.Bouton> boutons = new ArrayList<>();
        if (machine != null) {
            boutons.add(new DialogueChoix.Bouton(m.texte("dialogue.accueil.configurer", Map.of()), cliqueur -> configurer(cliqueur, machine)));
        }
        this.plugin.dialogueChoix().ouvrir(joueur, lignes, boutons, m.texte("dialogue.accueil.compris", Map.of()));
    }

    /** Le bouton « Configurer la machine » : le menu de la machine, si elle existe encore et que le joueur la gère toujours. */
    private void configurer(Player joueur, Machine machine) {
        if (!this.plugin.pret() || machine.retiree()
                || this.plugin.acces().role(joueur, machine.ile()).orElse(Role.VISITEUR) != Role.GESTIONNAIRE) {
            this.plugin.dialogueChoix().fermer(joueur);
            return;
        }
        this.plugin.ouvrirMenuProprietaire(joueur, machine);
    }

    /**
     * Le joueur vient de poser une machine : si c'est la première fois qu'il lit l'explication et qu'il gère l'île de la machine,
     * elle s'ouvre toute seule après {@code accueil.delai-pose-ticks} (le temps que la pose se termine).
     */
    public void apresPose(Player joueur, Machine machine) {
        FilPrincipal.verifier("explication à la première machine posée");
        UUID id = joueur.getUniqueId();
        if (this.registre.dejaVu(id)
                || this.plugin.acces().role(joueur, machine.ile()).orElse(Role.VISITEUR) != Role.GESTIONNAIRE) {
            return;
        }
        this.plugin.planificateur().apres(this.plugin.settings().accueil().delaiPoseTicks(), () -> {
            Player present = this.plugin.getServer().getPlayer(id);
            if (present != null && !this.registre.dejaVu(id) && this.plugin.pret()) {
                expliquer(present, machine.retiree() ? null : machine);
            }
        });
    }
}
