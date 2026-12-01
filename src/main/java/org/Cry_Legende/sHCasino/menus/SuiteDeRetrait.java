package org.Cry_Legende.sHCasino.menus;

import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Le rappel que le guichet de la caisse donne pour un retrait, et le message que le joueur en lit. Le guichet dit si le
 * joueur est payé (le rappel) tantôt après le retour de {@code retirer}, tantôt avant (joueur hors ligne, écrivain arrêté),
 * alors que ce qui a vraiment été retiré ne se sait qu'au retour : le message part quand les deux sont connus, dans l'un ou
 * l'autre ordre, une seule fois. Un message qui lève est journalisé et ne défait rien : le retrait est fait.
 */
final class SuiteDeRetrait implements Consumer<Boolean> {

    private final BiConsumer<Boolean, Long> envoyer;
    private final Consumer<RuntimeException> enCasDePanne;
    private Boolean verse;
    private Long montant;
    private boolean fait;

    /**
     * @param envoyer      reçoit (versé ou gardé pour la prochaine connexion, montant retiré) ; appelé au plus une fois
     * @param enCasDePanne reçoit l'exception que {@code envoyer} a levée
     */
    SuiteDeRetrait(BiConsumer<Boolean, Long> envoyer, Consumer<RuntimeException> enCasDePanne) {
        this.envoyer = envoyer;
        this.enCasDePanne = enCasDePanne;
    }

    /** Le guichet a payé le joueur (vrai) ou lui doit l'argent pour sa prochaine connexion (faux). */
    @Override
    public void accept(Boolean verse) {
        this.verse = verse;
        essayer();
    }

    /** Ce que le guichet a retiré de la caisse, connu au retour de {@code retirer}. */
    void montant(long montant) {
        this.montant = montant;
        essayer();
    }

    private void essayer() {
        if (this.fait || this.verse == null || this.montant == null) {
            return;
        }
        this.fait = true;
        try {
            this.envoyer.accept(this.verse, this.montant);
        } catch (RuntimeException e) {
            this.enCasDePanne.accept(e);
        }
    }
}
