package org.Cry_Legende.sHCasino.rendu;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.parties.Refus;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Ce que voit et entend le joueur qui regarde une machine : une ligne sous le viseur (le sous-titre), jamais dans le chat,
 * puis le son de la charte. Un refus donne toujours sa raison au même endroit ; seul le refus d'un clic maintenu ne montre
 * rien. Ne sert que sur le fil du serveur : un clic reçu sur le fil d'une région passe d'abord par le fil du serveur.
 */
public final class Retours {

    private static final Title.Times RAPIDE = Title.Times.times(Duration.ZERO, Duration.ofMillis(1200), Duration.ofMillis(300));

    private final Supplier<Messages> messages;
    private final Sons sons;

    public Retours(Supplier<Messages> messages, Sons sons) {
        this.messages = messages;
        this.sons = sons;
    }

    /** Montre le texte de messages.yml à cette clé sous le viseur du joueur. */
    public void sousTitre(Player joueur, String cle, Map<String, String> variables) {
        joueur.showTitle(Title.title(Component.empty(), this.messages.get().texte(cle, variables), RAPIDE));
    }

    /**
     * Montre la raison d'un refus sous le viseur et joue le son « refus » (« clic » pour le premier clic à confirmer, qui
     * n'est pas un échec). Un refus muet (le clic maintenu) ne montre rien et ne joue rien.
     */
    public void refus(Player joueur, Refus refus, Map<String, String> variables) {
        if (refus.muet()) {
            return;
        }
        sousTitre(joueur, refus.cle(), variables);
        this.sons.jouer(joueur, refus == Refus.A_CONFIRMER ? "clic" : "refus");
    }
}
