package org.Cry_Legende.sHCasino.suivi;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JournalTest {

    @Test
    void uneLigneVaDansLeFichierDeSHLogsSansPasserParLaConsole() {
        List<String> fichiers = new ArrayList<>();
        List<String> console = new ArrayList<>();
        Journal journal = new Journal((f, l) -> fichiers.add(f + "|" + l), console::add);
        journal.parties("Nina gagne");
        journal.caisse("dépôt");
        assertEquals(List.of("parties|Nina gagne", "caisse|dépôt"), fichiers);
        assertEquals(List.of(), console);
    }

    @Test
    void sansSHLogsOuQuandIlLeveLaConsolePrendLeRelais() {
        List<String> console = new ArrayList<>();
        new Journal((f, l) -> false, console::add).parties("une partie");
        new Journal((f, l) -> {
            throw new IllegalStateException("SHLogs en panne");
        }, console::add).caisse("un retrait");
        new Journal((f, l) -> {
            throw new NoClassDefFoundError("org/Cry_Legende/sHLogs/api/SHLogsAPI");
        }, console::add).caisse("un dépôt");
        assertEquals(List.of("[parties] une partie", "[caisse] un retrait", "[caisse] un dépôt"), console);
    }

    @Test
    void uneLigneVideEstIgnoreeEtUneConsoleQuiLeveNeChangeRien() {
        List<String> console = new ArrayList<>();
        Journal journal = new Journal((f, l) -> false, console::add);
        journal.parties("");
        journal.caisse(null);
        assertEquals(List.of(), console);
        new Journal((f, l) -> false, l -> {
            throw new IllegalStateException();
        }).parties("rien ne remonte");
    }
}
