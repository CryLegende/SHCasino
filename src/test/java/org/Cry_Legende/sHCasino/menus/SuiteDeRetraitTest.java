package org.Cry_Legende.sHCasino.menus;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SuiteDeRetraitTest {

    final List<String> messages = new ArrayList<>();
    final List<RuntimeException> pannes = new ArrayList<>();
    final SuiteDeRetrait suite = new SuiteDeRetrait((verse, montant) -> messages.add(verse + ":" + montant), pannes::add);

    /** Le cas courant : le guichet répond après le retour de retirer(), quand le montant retiré est déjà connu. */
    @Test void leMessageAttendLeRappelQuandLeMontantEstConnu() {
        suite.montant(20_000);
        assertTrue(messages.isEmpty(), "pas encore de réponse du guichet");
        suite.accept(true);
        assertEquals(List.of("true:20000"), messages);
    }

    /** Joueur hors ligne ou écrivain arrêté : le guichet répond avant de rendre la main, le montant n'est pas encore connu. */
    @Test void unRappelArriveAvantLeRetourDuGuichetMontreQuandMeme() {
        suite.accept(false);
        assertTrue(messages.isEmpty(), "le montant n'est pas encore connu");
        suite.montant(20_000);
        assertEquals(List.of("false:20000"), messages, "le montant vient du résultat du guichet, pas du rappel");
    }

    @Test void leMessageNePartQuUneFois() {
        suite.accept(true);
        suite.montant(5);
        suite.accept(true);
        suite.montant(6);
        assertEquals(List.of("true:5"), messages);
    }

    /** Un retrait refusé n'appelle jamais le rappel : aucun message de versement. */
    @Test void sansRappelRienNePart() {
        suite.montant(0);
        assertTrue(messages.isEmpty());
    }

    @Test void unMessageQuiLeveEstJournaliseEtNeSePropagePas() {
        IllegalStateException panne = new IllegalStateException("joueur parti");
        SuiteDeRetrait cassee = new SuiteDeRetrait((verse, montant) -> {
            throw panne;
        }, pannes::add);
        cassee.accept(true);
        cassee.montant(1);
        assertEquals(List.of(panne), pannes);
        cassee.accept(true);
        assertEquals(1, pannes.size(), "pas de seconde tentative");
    }
}
