package org.Cry_Legende.sHCasino.boutique;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.prix.Prix;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ce que la boutique dit : le nom et la description d'une décoration, les lignes du prix (en vert quand le joueur peut payer,
 * en rouge sinon), le temps avant le prochain achat et le texte de chaque refus. Les textes sont dans
 * messages.yml ; ne touche ni le serveur ni la base, donc se vérifie sans eux.
 */
public final class FicheBoutique {

    private FicheBoutique() {
    }

    /** Le nom d'une décoration dans messages.yml (noms.modeles), son identifiant quand il n'y est pas. */
    public static String nom(Messages m, String modele) {
        String nom = m.brut("noms.modeles." + modele, Map.of());
        return nom.isEmpty() ? modele : nom;
    }

    /**
     * Les lignes du prix : une par paiement que le prix demande, « 10 000 000 SHCoins » en vert quand le joueur peut le payer, en
     * rouge sinon (des points qui ne se lisent pas aussi). Les textes reçoivent aussi {possede} et {manque}.
     */
    public static List<Component> prix(Messages m, PrixBoutique prix, PrixBoutique.Possession possession) {
        List<Component> lignes = new ArrayList<>();
        for (PrixBoutique.Ligne ligne : prix.lignes(possession)) {
            String cle = ligne.illisible() ? "menus.boutique.prix.illisible" : ligne.suffisant() ? "menus.boutique.prix.ok"
                    : "menus.boutique.prix.manque";
            lignes.add(m.texte(cle, Map.of("prix", nombre(ligne.composant(), ligne.prix()),
                    "possede", nombre(ligne.composant(), ligne.possede()), "manque", nombre(ligne.composant(), ligne.manque()),
                    "unite", unite(m, ligne.composant(), ligne.prix()))));
        }
        return lignes;
    }

    /** L'unité d'un paiement, accordée à son nombre : « Monnaie », « point de métier », « points de métier », « éclat d'écho »… */
    static String unite(Messages m, PrixBoutique.Composant composant, long nombre) {
        String cle = switch (composant) {
            case ARGENT -> "argent";
            case POINTS -> nombre == 1 ? "point" : "points";
            case ECLATS -> nombre == 1 ? "eclat" : "eclats";
        };
        return m.brut("menus.boutique.unites." + cle, Map.of());
    }

    private static String nombre(PrixBoutique.Composant composant, long valeur) {
        return composant == PrixBoutique.Composant.ARGENT ? Prix.ecrire(valeur) : Prix.ecrireEntier(valeur);
    }

    /**
     * Le lore d'un article : sa description (messages.yml, menus.boutique.articles.&lt;modèle&gt;, une ligne ou une liste, rien
     * quand elle n'y est pas), le prix, puis ce que fait le clic ; une ligne vide avant chaque partie.
     */
    public static List<Component> article(Messages m, String modele, PrixBoutique prix, PrixBoutique.Possession possession) {
        List<Component> lignes = new ArrayList<>();
        String cle = "menus.boutique.articles." + modele;
        List<Component> description = m.lignes(cle, Map.of());
        if (description.isEmpty() && !m.brut(cle, Map.of()).isEmpty()) {
            description = List.of(m.texte(cle, Map.of()));
        }
        if (!description.isEmpty()) {
            lignes.add(Component.empty());
            lignes.addAll(description);
        }
        List<Component> lignesPrix = prix(m, prix, possession);
        if (!lignesPrix.isEmpty()) {
            lignes.add(Component.empty());
            lignes.addAll(m.lignes("menus.boutique.prix.titre", Map.of()));
            lignes.addAll(lignesPrix);
        }
        lignes.add(Component.empty());
        lignes.addAll(m.lignes("menus.boutique.article.pied", Map.of()));
        return List.copyOf(lignes);
    }

    /**
     * Le temps qui reste, arrondi vers le haut à ce que le texte montre (on ne promet jamais trop tôt) : « 3 j 4 h »,
     * « 2 h 15 min », « 12 min », « moins d'une minute ». Les unités et leur disposition sont dans messages.yml
     * (menus.boutique.delai).
     */
    public static String delai(Messages m, long restantMs) {
        if (restantMs <= 0) {
            return m.brut("menus.boutique.delai.maintenant", Map.of());
        }
        if (restantMs < 60_000) {
            return m.brut("menus.boutique.delai.moins-d-une-minute", Map.of());
        }
        long minutes = (restantMs + 59_999) / 60_000;
        if (minutes >= 1_440) {
            long heures = (minutes + 59) / 60;
            long jours = heures / 24;
            long h = heures % 24;
            return m.brut(h == 0 ? "menus.boutique.delai.jours" : "menus.boutique.delai.jours-heures",
                    Map.of("j", String.valueOf(jours), "h", String.valueOf(h)));
        }
        if (minutes >= 60) {
            long m60 = minutes % 60;
            return m.brut(m60 == 0 ? "menus.boutique.delai.heures" : "menus.boutique.delai.heures-minutes",
                    Map.of("h", String.valueOf(minutes / 60), "m", String.valueOf(m60)));
        }
        return m.brut("menus.boutique.delai.minutes", Map.of("m", String.valueOf(minutes)));
    }

    /** La clé du texte d'un refus, accordée à ce qui manque (« points » devient « point » pour 1). */
    public static String cle(Messages m, Boutique.Issue issue) {
        String cle = issue.refus().cle();
        boolean compte = issue.refus() == Boutique.Refus.POINTS || issue.refus() == Boutique.Refus.ECLATS;
        return compte ? m.accord(cle, issue.manque()) : cle;
    }

    /**
     * Les variables du texte d'un refus : {@code manque} (ce qui manque au paiement), {@code delai} (le temps avant que la
     * limite s'ouvre) et {@code periode} (la durée de la limite).
     *
     * @param maintenant la milliseconde du moment
     * @param fenetreMs  la durée de la limite du fichier
     */
    public static Map<String, String> variables(Messages m, Boutique.Issue issue, long maintenant, long fenetreMs) {
        Map<String, String> v = new HashMap<>();
        v.put("manque", issue.refus() == Boutique.Refus.ARGENT ? Prix.ecrire(issue.manque()) : Prix.ecrireEntier(issue.manque()));
        v.put("delai", delai(m, issue.jusqua() - maintenant));
        v.put("periode", delai(m, fenetreMs));
        return v;
    }

    /** Le texte d'un refus, sans préfixe (menus), ou null pour un achat permis. */
    public static Component refus(Messages m, Boutique.Issue issue, long maintenant, long fenetreMs) {
        return issue.ok() ? null : m.texte(cle(m, issue), variables(m, issue, maintenant, fenetreMs));
    }
}
