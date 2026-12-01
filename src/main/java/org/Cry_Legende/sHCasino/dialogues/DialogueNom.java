package org.Cry_Legende.sHCasino.dialogues;

import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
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
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * La fenêtre du nom d'une machine : un champ de texte, Valider et Annuler. La suite reçoit le texte tel que le joueur l'a
 * tapé ; ce qu'il vaut (longueur, codes de couleur) est jugé par celui qui reçoit. Comme {@link DialogueMontant}, la fenêtre
 * reste à l'écran après le clic (la suite la remplace par la même avec une raison, ou par le menu, sinon elle se ferme), un
 * bouton ne vaut qu'une fois, et le bouton d'une fenêtre ouverte avant un rechargement du plugin répond au joueur.
 */
public final class DialogueNom implements Listener {

    private static final String GENRE = "nom";
    private static final int LARGEUR = 300;

    private record Attente(String jeton, BiConsumer<Player, String> suite) {
    }

    private final DialogBlindness aveuglement;
    private final Supplier<Messages> messages;
    private final Consumer<Runnable> surLeFilDuServeur;
    private final Jetons jetons = new Jetons();
    private final Map<UUID, Attente> attentes = new ConcurrentHashMap<>();

    public DialogueNom(DialogBlindness aveuglement, Supplier<Messages> messages, Consumer<Runnable> surLeFilDuServeur) {
        this.aveuglement = aveuglement;
        this.messages = messages;
        this.surLeFilDuServeur = surLeFilDuServeur;
    }

    /**
     * @param lignes  s'affichent d'abord (deux lignes de titre, puis la raison du dernier refus) ; le titre reste vide
     * @param actuel  le nom que le champ montre au départ (vide pour une machine qui garde le nom de son modèle)
     * @param suite   lancée sur le fil du serveur, fenêtre encore à l'écran, quand le joueur valide ; Annuler et Échap ne la lancent pas
     */
    public void ouvrir(Player joueur, List<Component> lignes, String actuel, BiConsumer<Player, String> suite) {
        String jeton = this.jetons.nouveau();
        this.attentes.put(joueur.getUniqueId(), new Attente(jeton, suite));
        Messages t = this.messages.get();
        List<DialogBody> corps = new ArrayList<>();
        for (Component ligne : lignes) {
            corps.add(DialogBody.plainMessage(ligne, LARGEUR));
        }
        ActionButton valider = ActionButton.builder(t.texte("dialogue.nom.valider", Map.of())).width(150)
                .action(DialogAction.customClick(Key.key(DialogueMontant.NAMESPACE, GENRE + "/" + jeton + "/valider"), null)).build();
        ActionButton annuler = ActionButton.builder(t.texte("dialogue.nom.annuler", Map.of())).width(150)
                .action(DialogBlindness.closeAction()).build();
        DialogBase base = DialogBlindness.stayOpen(DialogBase.builder(Component.empty())).canCloseWithEscape(true).body(corps)
                .inputs(List.of(DialogInput.text("nom", t.texte("dialogue.nom.champ", Map.of())).width(LARGEUR)
                        .initial(actuel == null ? "" : actuel).maxLength(48).build()))
                .build();
        this.aveuglement.show(joueur, Dialog.create(f -> f.empty().base(base).type(DialogType.multiAction(
                List.of(valider), annuler, 1))));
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
        if (attente == null || !cle.value().equals(GENRE + "/" + attente.jeton() + "/valider")
                || !this.attentes.remove(joueur.getUniqueId(), attente)) {
            return;
        }
        String texte;
        try {
            texte = evenement.getDialogResponseView() == null ? "" : evenement.getDialogResponseView().getText("nom");
        } catch (RuntimeException e) {
            texte = "";
        }
        String saisie = texte == null ? "" : texte.trim();
        this.surLeFilDuServeur.accept(() -> attente.suite().accept(joueur, saisie));
    }

    @EventHandler
    public void depart(PlayerQuitEvent evenement) {
        this.attentes.remove(evenement.getPlayer().getUniqueId());
    }
}
