package org.Cry_Legende.sHCasino.menus;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.donnees.Lectures;
import org.Cry_Legende.sHCasino.prix.Prix;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * Les statistiques d'une machine que le menu de son propriétaire montre sur un seul bouton : ses parties sur les 7 derniers
 * jours, puis depuis sa pose. Une seule lecture de la base (sur un autre fil) donne les deux périodes ; le texte se compose
 * ensuite sur le fil du serveur à partir de valeurs qui ne bougent plus.
 */
public final class StatsMachine {

    /** Sept jours, en millisecondes. */
    public static final long SEMAINE_MS = 7L * 24 * 60 * 60 * 1000;

    /** Les deux périodes lues d'un coup. */
    public record Bilan(Lectures.Statistiques semaine, Lectures.Statistiques depuisLaPose) {
    }

    private StatsMachine() {
    }

    /** Fil à part : lit les 7 derniers jours (jusqu'à {@code maintenant}) et ce qui s'est joué depuis la pose. */
    public static Bilan lire(Lectures lectures, long machine, long pose, long maintenant) throws SQLException {
        return new Bilan(lectures.statistiquesMachine(machine, Math.max(pose, maintenant - SEMAINE_MS)),
                lectures.statistiquesMachine(machine, pose));
    }

    /**
     * La description du bouton : pour chaque période son nombre de parties, ce qui a été misé et reversé, le bénéfice (ou la
     * perte) de la caisse et le plus gros gain.
     *
     * @param nom le nom d'un joueur (son identifiant à défaut)
     */
    public static List<Component> lignes(Messages messages, Bilan bilan, Function<UUID, String> nom) {
        List<Component> lignes = new ArrayList<>(messages.lignes("menus.proprietaire.stats.description", Map.of()));
        periode(lignes, messages, "menus.proprietaire.stats.entete-semaine", bilan.semaine(), nom);
        lignes.add(Component.empty());
        periode(lignes, messages, "menus.proprietaire.stats.entete-pose", bilan.depuisLaPose(), nom);
        lignes.addAll(messages.lignes("menus.proprietaire.stats.pied", Map.of()));
        return lignes;
    }

    private static void periode(List<Component> lignes, Messages messages, String entete, Lectures.Statistiques s,
                                Function<UUID, String> nom) {
        lignes.add(messages.texte(entete, Map.of()));
        if (s.parties() == 0) {
            lignes.add(messages.texte("menus.proprietaire.stats.aucune-partie", Map.of()));
            return;
        }
        lignes.add(messages.texte(messages.accord("menus.proprietaire.stats.parties", s.parties()),
                Map.of("parties", Prix.ecrireEntier(s.parties()), "mise", Prix.ecrire(s.mises()))));
        long benefice = s.benefice();
        lignes.add(messages.texte(benefice >= 0 ? "menus.proprietaire.stats.bilan-gagne" : "menus.proprietaire.stats.bilan-perdu",
                Map.of("gains", Prix.ecrire(s.gains()), "benefice", Prix.ecrire(Math.abs(benefice)))));
        if (s.plusGrosGain() == null) {
            lignes.add(messages.texte("menus.proprietaire.stats.aucun-gain", Map.of()));
        } else {
            String joueur = nom.apply(s.plusGrosGain().joueur());
            lignes.add(messages.texte("menus.proprietaire.stats.gros-gain", Map.of("gain", Prix.ecrire(s.plusGrosGain().gain()),
                    "joueur", joueur == null ? s.plusGrosGain().joueur().toString() : joueur)));
        }
    }
}
