package org.Cry_Legende.sHCasino.dialogues;

import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHCasino.Messages;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Une fenêtre de texte avec des boutons : des lignes, quelques boutons qui font quelque chose, puis un bouton du bas qui ferme
 * (Échap fait de même). Elle sert à la confirmation d'un achat de la boutique et à l'explication du casino. Comme
 * {@link DialogueMontant}, un bouton ne vaut qu'une fois et que pour la fenêtre qui vient de s'ouvrir, et le bouton d'une
 * fenêtre ouverte avant un rechargement du plugin répond au joueur au lieu de ne rien faire.
 */
public final class DialogueChoix implements Listener {

    private static final String GENRE = "choix";
    private static final int LARGEUR = 300;
    private static final int LARGEUR_BOUTON = 200;

    /** Un bouton qui fait quelque chose : son texte, et ce qu'il lance sur le fil du serveur quand le joueur clique. */
    public record Bouton(Component texte, Consumer<Player> action) {
    }

    private record Attente(String jeton, List<Bouton> boutons) {
    }

    private final DialogBlindness aveuglement;
    private final Supplier<Messages> messages;
    private final Consumer<Runnable> surLeFilDuServeur;
    private final Jetons jetons = new Jetons();
    private final Map<UUID, Attente> attentes = new ConcurrentHashMap<>();

    public DialogueChoix(DialogBlindness aveuglement, Supplier<Messages> messages, Consumer<Runnable> surLeFilDuServeur) {
        this.aveuglement = aveuglement;
        this.messages = messages;
        this.surLeFilDuServeur = surLeFilDuServeur;
    }

    /**
     * Ouvre la fenêtre.
     *
     * @param lignes  les lignes du texte, sous un titre vide
     * @param boutons les boutons qui lancent une action, de haut en bas (aucun : seul le bouton du bas)
     * @param sortie  le texte du bouton du bas, qui ferme la fenêtre
     */
    public void ouvrir(Player joueur, List<Component> lignes, List<Bouton> boutons, Component sortie) {
        String jeton = this.jetons.nouveau();
        this.attentes.put(joueur.getUniqueId(), new Attente(jeton, List.copyOf(boutons)));
        List<DialogBody> corps = new ArrayList<>();
        for (Component ligne : lignes) {
            corps.add(DialogBody.plainMessage(ligne, LARGEUR));
        }
        List<ActionButton> actions = new ArrayList<>();
        for (int i = 0; i < boutons.size(); i++) {
            actions.add(ActionButton.builder(boutons.get(i).texte()).width(LARGEUR_BOUTON)
                    .action(DialogAction.customClick(Key.key(DialogueMontant.NAMESPACE, GENRE + "/" + jeton + "/" + i), null)).build());
        }
        ActionButton fermer = ActionButton.builder(sortie).width(LARGEUR_BOUTON).action(DialogBlindness.closeAction()).build();
        DialogBase base = DialogBlindness.stayOpen(DialogBase.builder(Component.empty())).canCloseWithEscape(true).body(corps).build();
        this.aveuglement.show(joueur, Dialog.create(f -> f.empty().base(base).type(DialogType.multiAction(actions, fermer, 1))));
    }

    /** Ferme la fenêtre du joueur tout de suite et lui rend la vue. */
    public void fermer(Player joueur) {
        this.attentes.remove(joueur.getUniqueId());
        this.aveuglement.close(joueur);
    }

    /** Le bouton que porte cette clé de clic pour la fenêtre de ce jeton ; -1 pour tout autre jeton ou clé. */
    static int bouton(String valeurDeCle, String jeton, int nombre) {
        String debut = GENRE + "/" + jeton + "/";
        if (!valeurDeCle.startsWith(debut)) {
            return -1;
        }
        try {
            int index = Integer.parseInt(valeurDeCle.substring(debut.length()));
            return index >= 0 && index < nombre ? index : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @EventHandler
    public void clic(PlayerCustomClickEvent evenement) {
        Key cle = evenement.getIdentifier();
        if (!DialogueMontant.NAMESPACE.equals(cle.namespace()) || !cle.value().startsWith(GENRE + "/")
                || !(evenement.getCommonConnection() instanceof PlayerGameConnection connexion)) {
            return;
        }
        Player joueur = connexion.getPlayer();
        if (this.jetons.dUnAutreChargement(cle.value(), GENRE)) {
            this.surLeFilDuServeur.accept(() -> {
                this.messages.get().envoyer(joueur, "erreur.casino-recharge");
                this.aveuglement.close(joueur);
            });
            return;
        }
        Attente attente = this.attentes.get(joueur.getUniqueId());
        if (attente == null) {
            return;
        }
        int index = bouton(cle.value(), attente.jeton(), attente.boutons().size());
        if (index < 0 || !this.attentes.remove(joueur.getUniqueId(), attente)) {
            return;
        }
        Bouton choisi = attente.boutons().get(index);
        this.surLeFilDuServeur.accept(() -> choisi.action().accept(joueur));
    }

    @EventHandler
    public void depart(PlayerQuitEvent evenement) {
        this.attentes.remove(evenement.getPlayer().getUniqueId());
    }
}
