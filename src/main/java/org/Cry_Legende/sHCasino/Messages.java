package org.Cry_Legende.sHCasino;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Textes de messages.yml. Le fichier livré dans le jar sert de valeurs par défaut : une clé absente du fichier du
 * serveur reprend le texte livré, une chaîne vide rend le message muet. Les messages de chat sont rangés par type
 * (succes, info, alerte, erreur) et le préfixe prend la couleur du type.
 */
public final class Messages {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private final YamlConfiguration fichier;

    private Messages(YamlConfiguration fichier) {
        this.fichier = fichier;
    }

    /** Lit le fichier du serveur avec la copie du jar en valeurs par défaut ; lève une exception si le YAML est illisible. */
    public static Messages charger(File fichierServeur, InputStream copieJar) throws Exception {
        YamlConfiguration serveur = new YamlConfiguration();
        serveur.load(fichierServeur);
        if (copieJar != null) {
            try (InputStreamReader lecteur = new InputStreamReader(copieJar, StandardCharsets.UTF_8)) {
                serveur.setDefaults(YamlConfiguration.loadConfiguration(lecteur));
            }
        }
        return new Messages(serveur);
    }

    /** Clé à employer pour un nombre : « clé-un » quand il vaut 1 et que cette clé existe (singulier), sinon la clé. */
    public String accord(String cle, long n) {
        return n == 1 && this.fichier.contains(cle + "-un") ? cle + "-un" : cle;
    }

    /** Texte d'une clé, variables remplacées, codes & laissés tels quels ("" si la clé n'existe nulle part). */
    public String brut(String cle, Map<String, String> variables) {
        String texte = this.fichier.getString(cle);
        return texte == null ? "" : remplacer(texte, variables);
    }

    /** Message de chat : préfixe dans la couleur du type (premier segment de la clé), puis le texte. Vide = muet. */
    public Component chat(String cle, Map<String, String> variables) {
        String texte = brut(cle, variables);
        if (texte.isEmpty()) {
            return Component.empty();
        }
        String type = cle.contains(".") ? cle.substring(0, cle.indexOf('.')) : "info";
        String couleur = this.fichier.getString("couleurs." + type);
        String modele = this.fichier.getString("prefixe");
        String prefixe = modele == null ? "" : remplacer(modele, Map.of("couleur", couleur == null ? "e" : couleur));
        return LEGACY.deserialize(prefixe + texte);
    }

    /** Texte sans préfixe (menus, étiquettes, fenêtres), jamais en italique par défaut (noms et descriptions d'objets). */
    public Component texte(String cle, Map<String, String> variables) {
        return droit(LEGACY.deserialize(brut(cle, variables)));
    }

    /**
     * Texte sans préfixe où {nom} devient un texte déjà coloré (le nom d'un objet avec ses couleurs) ; le texte autour
     * garde ses propres codes &.
     */
    public Component texteAvec(String cle, Map<String, String> variables, String nom, Component valeur) {
        Component texte = LEGACY.deserialize(brut(cle, variables));
        return droit(texte.replaceText(net.kyori.adventure.text.TextReplacementConfig.builder()
                .matchLiteral("{" + nom + "}").replacement(valeur).build()));
    }

    private static Component droit(Component texte) {
        return texte.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    /** Largeur des lignes coupées d'une infobulle, en caractères visibles. */
    public static final int LARGEUR_INFOBULLE = 36;

    /**
     * Un texte coupé aux espaces en lignes d'au plus {@code largeur} caractères visibles, pour une infobulle où une phrase
     * longue sortirait de l'écran. Chaque ligne reprend la couleur et le style en cours à la fin de la précédente.
     */
    public List<Component> texteCoupe(String cle, Map<String, String> variables, int largeur) {
        return couper(brut(cle, variables), largeur).stream().map(Messages::depuisTexte).toList();
    }

    static List<String> couper(String texte, int largeur) {
        List<String> lignes = new ArrayList<>();
        if (texte.isEmpty()) {
            return lignes;
        }
        StringBuilder ligne = new StringBuilder();
        int visibles = 0;
        boolean vide = true;
        String enCours = "";
        for (String mot : texte.split(" ", -1)) {
            int n = visibles(mot);
            if (!vide && visibles + 1 + n > largeur) {
                lignes.add(ligne.toString());
                ligne = new StringBuilder(enCours);
                visibles = 0;
                vide = true;
            }
            if (!vide) {
                ligne.append(' ');
                visibles++;
            }
            ligne.append(mot);
            visibles += n;
            vide = false;
            enCours = codes(enCours, mot);
        }
        if (!vide) {
            lignes.add(ligne.toString());
        }
        return lignes;
    }

    /** Les codes & en cours après ce morceau : une couleur efface les styles d'avant, un style s'ajoute, &r efface tout. */
    private static String codes(String enCours, String morceau) {
        String codes = enCours;
        for (int i = 0; i + 1 < morceau.length(); i++) {
            if (morceau.charAt(i) != '&') {
                continue;
            }
            char c = Character.toLowerCase(morceau.charAt(i + 1));
            if ("0123456789abcdef".indexOf(c) >= 0) {
                codes = "&" + c;
                i++;
            } else if ("klmno".indexOf(c) >= 0) {
                codes = codes + "&" + c;
                i++;
            } else if (c == 'r') {
                codes = "";
                i++;
            }
        }
        return codes;
    }

    private static int visibles(String morceau) {
        int n = 0;
        for (int i = 0; i < morceau.length(); i++) {
            if (morceau.charAt(i) == '&' && i + 1 < morceau.length()
                    && "0123456789abcdefklmnor".indexOf(Character.toLowerCase(morceau.charAt(i + 1))) >= 0) {
                i++;
                continue;
            }
            n++;
        }
        return n;
    }

    /** Texte déjà rempli avec ses codes &, jamais en italique. */
    public static Component depuisTexte(String texte) {
        return droit(LEGACY.deserialize(texte));
    }

    /** Le même texte en gris, sans gras ni couleurs (bouton impossible pour l'instant). */
    public static Component gris(Component texte) {
        return Component.text(PlainTextComponentSerializer.plainText().serialize(texte), NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false);
    }

    /** Lignes sans préfixe (description d'un objet de menu). */
    public List<Component> lignes(String cle, Map<String, String> variables) {
        List<Component> lignes = new ArrayList<>();
        for (String ligne : this.fichier.getStringList(cle)) {
            lignes.add(droit(LEGACY.deserialize(remplacer(ligne, variables))));
        }
        return lignes;
    }

    /**
     * Comme {@link #lignes}, sauf qu'une ligne que ses variables vident (rien que des codes &amp; ou des espaces une fois
     * remplie) ne se montre pas : une ligne {@code {barre}} hors d'une attente ne laisse pas de trou. Une ligne vide dans le
     * fichier reste.
     */
    public List<Component> lignesSansVides(String cle, Map<String, String> variables) {
        List<Component> lignes = new ArrayList<>();
        for (String ligne : this.fichier.getStringList(cle)) {
            String remplie = remplacer(ligne, variables);
            if (sansTexte(remplie) && !sansTexte(ligne)) {
                continue;
            }
            lignes.add(droit(LEGACY.deserialize(remplie)));
        }
        return lignes;
    }

    /** Vrai quand il ne reste rien à lire une fois les codes &amp; de couleur et les espaces enlevés. */
    private static boolean sansTexte(String texte) {
        return texte.replaceAll("(?i)&[0-9a-fk-or]", "").isBlank();
    }

    /** Lignes brutes d'une liste (codes & laissés tels quels). */
    public List<String> liste(String cle) {
        return List.copyOf(this.fichier.getStringList(cle));
    }

    /** Envoie un message de chat, sauf s'il est vide. */
    public void envoyer(CommandSender destinataire, String cle, Map<String, String> variables) {
        if (!brut(cle, variables).isEmpty()) {
            destinataire.sendMessage(chat(cle, variables));
        }
    }

    public void envoyer(CommandSender destinataire, String cle) {
        envoyer(destinataire, cle, Map.of());
    }

    /** Remplace chaque {nom} connu par sa valeur ; une accolade inconnue ou sans fin reste telle quelle. */
    static String remplacer(String texte, Map<String, String> variables) {
        if (variables.isEmpty() || texte.indexOf('{') < 0) {
            return texte;
        }
        StringBuilder sortie = new StringBuilder(texte.length() + 16);
        int i = 0;
        while (i < texte.length()) {
            char c = texte.charAt(i);
            if (c == '{') {
                int fin = texte.indexOf('}', i + 1);
                if (fin > i) {
                    String valeur = variables.get(texte.substring(i + 1, fin));
                    if (valeur != null) {
                        sortie.append(valeur);
                        i = fin + 1;
                        continue;
                    }
                }
            }
            sortie.append(c);
            i++;
        }
        return sortie.toString();
    }
}
