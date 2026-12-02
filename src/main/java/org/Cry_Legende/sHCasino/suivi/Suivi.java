package org.Cry_Legende.sHCasino.suivi;

import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.caisse.Guichet;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.Cry_Legende.sHCasino.ile.FermetureIle;
import org.Cry_Legende.sHCasino.prix.Prix;

import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Ce que le casino écrit dans son journal : une ligne par partie et par joueur (« parties »), une par mouvement de caisse
 * et par gain dû versé. Il lit les opérations au moment où elles entrent dans la file d'écriture ({@link
 * org.Cry_Legende.sHCasino.donnees.Ecrivain#observer}), donc à chaque partie réglée, sans que les jeux aient à le savoir.
 */
public final class Suivi implements Consumer<Operation> {

    /** Les raisons de gain dû qui sont des parties : leur versement va dans « parties », les autres dans « caisse ». */
    private static final Set<String> RAISONS_DE_PARTIE = Set.of("partie", "remboursement", "jeton", "mise-duel");
    /** Mouvements dont le journal a déjà une ligne plus complète (le staff qui l'a fait, l'île supprimée). */
    private static final Set<String> MOUVEMENTS_DEJA_DITS = Set.of(Guichet.RAISON_ADMIN_AJOUT, Guichet.RAISON_ADMIN_RETRAIT,
            FermetureIle.RAISON);

    private final Journal journal;
    private final Supplier<Messages> messages;
    private final Function<UUID, String> nom;

    /**
     * @param messages relu à chaque ligne : un rechargement de messages.yml change les lignes suivantes
     * @param nom      le nom d'un joueur (son identifiant à défaut)
     */
    public Suivi(Journal journal, Supplier<Messages> messages, Function<UUID, String> nom) {
        this.journal = Objects.requireNonNull(journal, "journal");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.nom = Objects.requireNonNull(nom, "nom");
    }

    @Override
    public void accept(Operation op) {
        switch (op) {
            case Operation.PartieJouee p -> this.journal.parties(this.messages.get().brut("journal.partie", Map.of(
                    "joueur", nom(p.joueur()), "ile", p.ile().toString(), "machine", String.valueOf(p.machine()), "jeu", p.jeu(),
                    "mise", Prix.ecrire(p.mise()), "resultat", p.resultat(), "gain", Prix.ecrire(p.gain()))));
            case Operation.MouvementCaisse m -> {
                if (!MOUVEMENTS_DEJA_DITS.contains(m.raison())) {
                    this.journal.caisse(this.messages.get().brut("journal.mouvement", Map.of("raison", m.raison(),
                            "ile", m.ile().toString(), "joueur", m.joueur() == null ? "personne" : nom(m.joueur()),
                            "montant", signe(m.montant()), "solde", Prix.ecrire(m.soldeApres()))));
                }
            }
            case Operation.AchatBoutique a -> this.journal.achats(this.messages.get().brut("journal.achat", Map.of(
                    "joueur", nom(a.joueur()), "ile", a.ile().toString(), "modele", a.modele(), "argent", Prix.ecrire(a.argent()),
                    "points", String.valueOf(a.points()), "eclats", String.valueOf(a.eclats()), "id", String.valueOf(a.id()))));
            default -> {
            }
        }
    }

    /** Un gain dû vient d'être versé (sortie de {@link GainsDus#versements}). */
    public void versement(GainsDus.GainDu gain) {
        String ligne = this.messages.get().brut("journal.versement", Map.of("id", String.valueOf(gain.id()),
                "joueur", nom(gain.joueur()), "montant", Prix.ecrire(gain.montant()), "raison", gain.raison()));
        if (RAISONS_DE_PARTIE.contains(gain.raison())) {
            this.journal.parties(ligne);
        } else {
            this.journal.caisse(ligne);
        }
    }

    private String nom(UUID joueur) {
        String nom = this.nom.apply(joueur);
        return nom == null ? joueur.toString() : nom;
    }

    private static String signe(long centimes) {
        return (centimes > 0 ? "+" : "") + Prix.ecrire(centimes);
    }
}
