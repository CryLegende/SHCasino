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
 * La fenêtre de la caisse : un champ pour un montant et deux boutons, déposer et retirer, puis Annuler. Le joueur tape son
 * montant, choisit ce qu'il en fait, et la suite reçoit le texte tel qu'il l'a tapé avec le bouton choisi ; ce que vaut ce
 * texte (un montant, ou pas) est jugé par celui qui reçoit. La fenêtre reste à l'écran après le clic : la suite la remplace
 * (la même avec la raison d'un refus, ou le menu), sinon elle se ferme d'elle-même. Un bouton ne vaut qu'une fois et que pour la fenêtre qui vient
 * de s'ouvrir : un bouton d'une fenêtre plus ancienne n'a plus d'effet.
 */
public final class DialogueMontant implements Listener {

    /** Espace de noms des clics de ce plugin. */
    static final String NAMESPACE = "shcasino";
    private static final int LARGEUR = 300;

    /** Ce que le joueur veut faire de son montant. */
    public enum Sens {
        DEPOT,
        RETRAIT,
        /** De la banque de l'île vers la caisse. */
        DEPUIS_BANQUE,
        /** De la caisse vers la banque de l'île. */
        VERS_BANQUE
    }

    /** Le choix du joueur : le bouton cliqué et le texte du champ, sans espaces autour (vide si rien n'a été tapé). */
    public record Saisie(Sens sens, String texte) {
    }

    private record Attente(String jeton, BiConsumer<Player, Saisie> suite) {
    }

    private final DialogBlindness aveuglement;
    private final Supplier<Messages> messages;
    private final Consumer<Runnable> surLeFilDuServeur;
    private final Jetons jetons = new Jetons();
    private final Map<UUID, Attente> attentes = new ConcurrentHashMap<>();

    /**
     * @param surLeFilDuServeur lance une action sur le fil du serveur : le clic d'un bouton arrive sur un autre fil
     */
    public DialogueMontant(DialogBlindness aveuglement, Supplier<Messages> messages, Consumer<Runnable> surLeFilDuServeur) {
        this.aveuglement = aveuglement;
        this.messages = messages;
        this.surLeFilDuServeur = surLeFilDuServeur;
    }

    /**
     * Ouvre la fenêtre. {@code lignes} s'affichent d'abord (deux lignes de titre, puis l'état de la caisse) : le titre de la
     * fenêtre reste vide. {@code suite} est lancée sur le fil du serveur, fenêtre encore à l'écran, quand le joueur dépose ou
     * retire ; Annuler et Échap ne la lancent pas.
     */
    public void ouvrir(Player joueur, List<Component> lignes, BiConsumer<Player, Saisie> suite) {
        String jeton = this.jetons.nouveau();
        this.attentes.put(joueur.getUniqueId(), new Attente(jeton, suite));
        Messages t = this.messages.get();
        List<DialogBody> corps = new ArrayList<>();
        for (Component ligne : lignes) {
            corps.add(DialogBody.plainMessage(ligne, LARGEUR));
        }
        ActionButton deposer = ActionButton.builder(t.texte("dialogue.caisse.deposer", Map.of())).width(150)
                .action(DialogAction.customClick(Key.key(NAMESPACE, "caisse/" + jeton + "/depot"), null)).build();
        ActionButton retirer = ActionButton.builder(t.texte("dialogue.caisse.retirer", Map.of())).width(150)
                .action(DialogAction.customClick(Key.key(NAMESPACE, "caisse/" + jeton + "/retrait"), null)).build();
        ActionButton depuisBanque = ActionButton.builder(t.texte("dialogue.caisse.depuis-banque", Map.of())).width(150)
                .action(DialogAction.customClick(Key.key(NAMESPACE, "caisse/" + jeton + "/depuis-banque"), null)).build();
        ActionButton versBanque = ActionButton.builder(t.texte("dialogue.caisse.vers-banque", Map.of())).width(150)
                .action(DialogAction.customClick(Key.key(NAMESPACE, "caisse/" + jeton + "/vers-banque"), null)).build();
        ActionButton annuler = ActionButton.builder(t.texte("dialogue.caisse.annuler", Map.of())).width(150)
                .action(DialogBlindness.closeAction()).build();
        // gardée à l'écran après un clic : un montant refusé la remplace par la même fenêtre avec sa raison, sans clignoter
        DialogBase base = DialogBlindness.stayOpen(DialogBase.builder(Component.empty())).canCloseWithEscape(true).body(corps)
                .inputs(List.of(DialogInput.text("montant", t.texte("dialogue.caisse.champ", Map.of())).width(LARGEUR)
                        .maxLength(24).build()))
                .build();
        this.aveuglement.show(joueur, Dialog.create(f -> f.empty().base(base).type(DialogType.multiAction(
                List.of(deposer, retirer, depuisBanque, versBanque), annuler, 2))));
    }

    @EventHandler
    public void clic(PlayerCustomClickEvent evenement) {
        Key cle = evenement.getIdentifier();
        if (!NAMESPACE.equals(cle.namespace()) || !cle.value().startsWith("caisse/")
                || !(evenement.getCommonConnection() instanceof PlayerGameConnection connexion)) {
            return;
        }
        Player joueur = connexion.getPlayer();
        if (this.jetons.dUnAutreChargement(cle.value(), "caisse")) {
            // la fenêtre date d'avant un rechargement du plugin : le joueur lit pourquoi rien ne se passe, elle se ferme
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
        Sens sens = sens(cle.value(), attente.jeton());
        if (sens == null || !this.attentes.remove(joueur.getUniqueId(), attente)) {
            return;
        }
        String texte;
        try {
            texte = evenement.getDialogResponseView() == null ? "" : evenement.getDialogResponseView().getText("montant");
        } catch (RuntimeException e) {
            texte = "";
        }
        Saisie saisie = new Saisie(sens, texte == null ? "" : texte.trim());
        this.surLeFilDuServeur.accept(() -> attente.suite().accept(joueur, saisie));
    }

    /** Le bouton que porte cette clé de clic pour la fenêtre de ce jeton ; null pour tout autre jeton ou bouton. */
    static Sens sens(String valeurDeCle, String jeton) {
        String base = "caisse/" + jeton + "/";
        if (valeurDeCle.equals(base + "depot")) {
            return Sens.DEPOT;
        }
        if (valeurDeCle.equals(base + "depuis-banque")) {
            return Sens.DEPUIS_BANQUE;
        }
        if (valeurDeCle.equals(base + "vers-banque")) {
            return Sens.VERS_BANQUE;
        }
        return valeurDeCle.equals(base + "retrait") ? Sens.RETRAIT : null;
    }

    @EventHandler
    public void depart(PlayerQuitEvent evenement) {
        this.attentes.remove(evenement.getPlayer().getUniqueId());
    }
}
