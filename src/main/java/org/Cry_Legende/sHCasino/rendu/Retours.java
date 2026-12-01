package org.Cry_Legende.sHCasino.rendu;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.parties.Refus;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Ce que voit et entend le joueur qui regarde une machine : une ligne sous le viseur (le sous-titre), jamais dans le chat,
 * puis le son de la charte. Un refus donne toujours sa raison au même endroit ; seul le refus d'un clic maintenu ne montre
 * rien. Un même refus ne se remontre au même joueur qu'une fois passé {@code jouer.refus-intervalle-ms} : le texte est
 * encore à l'écran, et un clic droit maintenu ou des clics rapides ne rejouent pas le son à chaque clic. Ne sert que sur le
 * fil du serveur : un clic reçu sur le fil d'une région passe d'abord par le fil du serveur.
 */
public final class Retours {

    private static final Title.Times RAPIDE = Title.Times.times(Duration.ZERO, Duration.ofMillis(1200), Duration.ofMillis(300));

    /** Le dernier refus montré à un joueur (sa clé de messages.yml) et quand, en millisecondes. */
    private record Montre(String cle, long quand) {
    }

    private final Supplier<Messages> messages;
    private final Sons sons;
    private final LongSupplier horloge;
    private final IntSupplier intervalleMs;
    private final Map<UUID, Montre> montres = new HashMap<>();

    /**
     * @param horloge      millisecondes
     * @param intervalleMs temps avant qu'un même refus se remontre au même joueur (relu à chaque refus : suit les rechargements)
     */
    public Retours(Supplier<Messages> messages, Sons sons, LongSupplier horloge, IntSupplier intervalleMs) {
        this.messages = messages;
        this.sons = sons;
        this.horloge = horloge;
        this.intervalleMs = intervalleMs;
    }

    /** Montre le texte de messages.yml à cette clé sous le viseur du joueur. */
    public void sousTitre(Player joueur, String cle, Map<String, String> variables) {
        joueur.showTitle(Title.title(Component.empty(), this.messages.get().texte(cle, variables), RAPIDE));
    }

    /**
     * Montre la raison d'un refus sous le viseur et joue le son « refus » (« clic » pour le premier clic à confirmer, qui
     * n'est pas un échec). Un refus muet (le clic maintenu) ne montre rien et ne joue rien ; le même refus déjà montré à ce
     * joueur il y a moins de l'intervalle non plus.
     */
    public void refus(Player joueur, Refus refus, Map<String, String> variables) {
        if (refus.muet() || !aMontrer(joueur, refus.cle())) {
            return;
        }
        sousTitre(joueur, refus.cle(), variables);
        this.sons.jouer(joueur, refus == Refus.A_CONFIRMER ? "clic" : "refus");
    }

    /**
     * Comme un refus, pour un texte de messages.yml qui n'en est pas un (une décoration qui ne peut pas devenir une machine,
     * une machine qu'on ne gère plus) : sous le viseur avec le son « refus », pas plus souvent que l'intervalle.
     */
    public void avertir(Player joueur, String cle, Map<String, String> variables) {
        if (!aMontrer(joueur, cle)) {
            return;
        }
        sousTitre(joueur, cle, variables);
        this.sons.jouer(joueur, "refus");
    }

    /** Le joueur s'en va : on oublie ce qu'on lui a montré. */
    public void oublier(UUID joueur) {
        this.montres.remove(joueur);
    }

    /** Vrai si ce texte peut se montrer maintenant : un autre que le dernier, ou le même une fois l'intervalle passé. */
    private boolean aMontrer(Player joueur, String cle) {
        long maintenant = this.horloge.getAsLong();
        UUID id = joueur.getUniqueId();
        Montre avant = this.montres.get(id);
        if (avant != null && avant.cle().equals(cle) && maintenant - avant.quand() < this.intervalleMs.getAsInt()) {
            return false;
        }
        this.montres.put(id, new Montre(cle, maintenant));
        return true;
    }
}
