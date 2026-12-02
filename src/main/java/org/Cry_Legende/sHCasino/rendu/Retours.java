package org.Cry_Legende.sHCasino.rendu;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.parties.Refus;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Ce que voit et entend le joueur qui regarde une machine : une ligne sous le viseur (le sous-titre), jamais dans le chat,
 * puis le son de la charte ; à la fin d'une partie, son résultat au même endroit ({@link #resultat}). Un refus donne toujours
 * sa raison au même endroit ; seul le refus d'un clic maintenu ne montre
 * rien. Un texte exactement pareil au dernier montré à ce joueur (même raison, mêmes valeurs) ne se remontre qu'une fois
 * passé {@code jouer.refus-intervalle-ms} : il est encore à l'écran, et des clics rapides ne rejouent pas le son à chaque
 * clic. Un texte différent se montre toujours tout de suite, et la mise à confirmer (« Clique encore pour miser … »)
 * toujours : le joueur doit lire la mise qu'il va payer. Ne sert que sur le fil du serveur : un clic reçu sur le fil d'une
 * région passe d'abord par le fil du serveur.
 */
public final class Retours {

    private static final Title.Times RAPIDE = Title.Times.times(Duration.ZERO, Duration.ofMillis(1200), Duration.ofMillis(300));
    /** Le résultat d'une partie reste plus longtemps qu'un refus : le joueur lit ses symboles et son gain. */
    private static final Title.Times RESULTAT = Title.Times.times(Duration.ZERO, Duration.ofMillis(2500), Duration.ofMillis(500));
    /** Combien de ticks un résultat reste à l'écran, de son apparition à sa disparition (le temps de le lire). */
    public static final int DUREE_RESULTAT_TICKS = (int) ((2500 + 500) / 50);

    /** Le dernier texte montré à un joueur (sa clé de messages.yml et ses valeurs) et quand, en millisecondes. */
    private record Montre(String texte, long quand) {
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

    /**
     * Montre le texte de messages.yml à cette clé sous le viseur du joueur, sans rien noter. Seuls {@link #refus} et
     * {@link #avertir} s'en servent : ils notent ce que le joueur lit, pour ne pas le remontrer ni cacher le suivant.
     */
    void sousTitre(Player joueur, String cle, Map<String, String> variables) {
        joueur.showTitle(Title.title(Component.empty(), this.messages.get().texte(cle, variables), RAPIDE));
    }

    /**
     * Montre la raison d'un refus sous le viseur et joue le son « refus » (« clic » pour le premier clic à confirmer, qui
     * n'est pas un échec). Un refus muet (le clic maintenu) ne montre rien et ne joue rien ; le même refus déjà montré à ce
     * joueur il y a moins de l'intervalle non plus.
     */
    public void refus(Player joueur, Refus refus, Map<String, String> variables) {
        FilPrincipal.verifier("refus montré à un joueur");
        if (refus.muet()) {
            return;
        }
        boolean aMontrer = aMontrer(joueur, refus.cle(), variables);
        if (!aMontrer && refus != Refus.A_CONFIRMER) {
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
        FilPrincipal.verifier("avertissement montré à un joueur");
        if (!aMontrer(joueur, cle, variables)) {
            return;
        }
        sousTitre(joueur, cle, variables);
        this.sons.jouer(joueur, "refus");
    }

    /**
     * Le résultat d'une partie sous le viseur du joueur : un titre (vide, seule la ligne se montre) et la ligne dessous,
     * plus longtemps qu'un refus. Ne joue aucun son, le jeu joue celui du résultat. Le dernier refus n'est plus à l'écran :
     * le même, juste après, se montre de nouveau.
     */
    public void resultat(Player joueur, Component titre, Component sousTitre) {
        FilPrincipal.verifier("résultat montré à un joueur");
        joueur.showTitle(Title.title(titre, sousTitre, RESULTAT));
        this.montres.remove(joueur.getUniqueId());
    }

    /**
     * Une ligne dans la barre d'action du joueur (au-dessus de sa barre d'objets) : le compte d'une rafale de billes, qu'un
     * résultat sous le viseur ne couvre pas. Ne joue aucun son et ne change pas ce que le joueur a lu sous le viseur.
     */
    public void barre(Player joueur, Component texte) {
        FilPrincipal.verifier("barre d'action montrée à un joueur");
        joueur.sendActionBar(texte);
    }

    /** Le joueur s'en va : on oublie ce qu'on lui a montré. */
    public void oublier(UUID joueur) {
        FilPrincipal.verifier("oubli des refus d'un joueur");
        this.montres.remove(joueur);
    }

    /**
     * Vrai si ce texte peut se montrer maintenant : un autre que le dernier (clé ou valeurs), ou le même une fois
     * l'intervalle passé. Le texte rendu vrai devient le dernier montré.
     */
    private boolean aMontrer(Player joueur, String cle, Map<String, String> variables) {
        long maintenant = this.horloge.getAsLong();
        UUID id = joueur.getUniqueId();
        String texte = texte(cle, variables);
        Montre avant = this.montres.get(id);
        if (avant != null && avant.texte().equals(texte) && maintenant - avant.quand() < this.intervalleMs.getAsInt()) {
            return false;
        }
        this.montres.put(id, new Montre(texte, maintenant));
        return true;
    }

    /** La clé et ses valeurs, rangées par nom : deux textes pareils donnent la même chaîne, deux textes différents non. */
    static String texte(String cle, Map<String, String> variables) {
        StringBuilder texte = new StringBuilder(cle);
        new TreeMap<>(variables).forEach((nom, valeur) -> texte.append('\u0000').append(nom).append('=').append(valeur));
        return texte.toString();
    }
}
