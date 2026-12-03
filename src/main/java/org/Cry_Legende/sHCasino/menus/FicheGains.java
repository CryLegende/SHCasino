package org.Cry_Legende.sHCasino.menus;

import net.kyori.adventure.text.Component;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.duel.Duels;
import org.Cry_Legende.sHCasino.duel.Partage;
import org.Cry_Legende.sHCasino.jeux.cascade.Chemin;
import org.Cry_Legende.sHCasino.jeux.cascade.ProfilCascade;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.TypeMise;
import org.Cry_Legende.sHCasino.jeux.sous.LigneGain;
import org.Cry_Legende.sHCasino.jeux.sous.ProfilSous;
import org.Cry_Legende.sHCasino.jeux.sous.Symbole;
import org.Cry_Legende.sHCasino.parties.JeuPileOuFace;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.rendu.Etiquette;
import org.Cry_Legende.sHCasino.suivi.Gagnants;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Ce que la fiche des gains dit d'une machine : l'en-tête, puis une entrée par ligne de gain (machine à sous), par type de
 * mise (roulette) ou par mise permise (Pile ou Face), et la liste des derniers gains. Textes composés par {@link Messages} ;
 * ne touche ni le serveur ni la base, donc se vérifie sans eux.
 */
public final class FicheGains {

    /**
     * Une entrée : l'objet à montrer ({@code objet} : celui d'un symbole, « minecraft:diamond » ; null pour l'objet du jeu
     * écrit dans gains.yml), son nom et sa description.
     */
    public record Entree(String objet, Component nom, List<Component> description) {
    }

    /** L'en-tête et les entrées d'une fiche. */
    public record Fiche(Component nom, List<Component> description, List<Entree> entrees) {
    }

    private FicheGains() {
    }

    /** Machine à sous : chaque ligne du tableau des gains, la plus grosse d'abord. */
    public static Fiche sous(Messages m, ProfilSous profil) {
        int sur = surCombien(profil.chanceGain());
        List<LigneGain> lignes = new ArrayList<>(profil.lignes());
        lignes.sort(Comparator.comparingInt(LigneGain::multiplicateurCentiemes).reversed());
        List<Entree> entrees = new ArrayList<>();
        for (LigneGain ligne : lignes) {
            Map<String, String> v = Map.of("symboles", symboles(ligne.symboles(), m), "multiple", multiple(ligne.multiplicateurCentiemes()),
                    "sur", Prix.ecrireEntier(surCombien(ligne.chance())));
            String cle = ligne.symboles().size() == 2 ? "menus.gains.ligne-sous-deux" : "menus.gains.ligne-sous";
            entrees.add(new Entree(ligne.symboles().get(0).objet(), m.texte(cle + ".nom", v), m.lignes(cle + ".description", v)));
        }
        return new Fiche(m.texte("menus.gains.entete.nom", Map.of("nom", profil.nom())),
                m.lignes("menus.gains.entete.description-sous", Map.of("retour", Etiquette.pourcent(profil.retour()),
                        "sur", Prix.ecrireEntier(sur))), List.copyOf(entrees));
    }

    /**
     * Cascade : chacun des neuf bacs, de la gauche à la droite du joueur, avec son gain et sa chance en pourcent. Un bac qui paie
     * moins que la mise le dit : il rend une part, ce n'est pas un gain.
     *
     * @param objets l'objet de chaque bac, du bac du centre vers ceux du bord (un nom de matériau de Minecraft)
     */
    public static Fiche cascade(Messages m, ProfilCascade profil, List<String> objets) {
        List<Entree> entrees = new ArrayList<>();
        for (int bac = 0; bac < Chemin.BACS; bac++) {
            int centiemes = profil.multiplicateurCentiemes(bac);
            Map<String, String> v = Map.of("bac", String.valueOf(bac + 1), "multiple", multiple(centiemes),
                    "chance", pourcentChance(profil.chance(bac)), "sur", Prix.ecrireEntier(surCombien(profil.chance(bac))));
            String cle = centiemes >= 100 ? "menus.gains.ligne-cascade" : "menus.gains.ligne-cascade-rendu";
            String objet = objets.get(Math.abs(bac - (Chemin.BACS - 1) / 2));
            entrees.add(new Entree(objet, m.texte(cle + ".nom", v), m.lignes(cle + ".description", v)));
        }
        return new Fiche(m.texte("menus.gains.entete.nom", Map.of("nom", profil.nom())),
                m.lignes("menus.gains.entete.description-cascade", Map.of("retour", Etiquette.pourcent(profil.retour()),
                        "sur", Prix.ecrireEntier(surCombien(profil.chanceGain())), "max", multiple(profil.multiplicateurMaxCentiemes()))),
                List.copyOf(entrees));
    }

    /** Une chance en pourcent à la française, deux décimales au plus et sans zéros inutiles : 0,39 %, 3,13 %, 27,34 %. */
    public static String pourcentChance(double chance) {
        BigDecimal pourcent = BigDecimal.valueOf(chance).movePointRight(2).setScale(2, RoundingMode.HALF_UP);
        return pourcent.stripTrailingZeros().toPlainString().replace('.', ',') + " %";
    }

    /** Roulette : chaque type de mise avec ses numéros, ce qu'il paie et ce qu'il rend. */
    public static Fiche roulette(Messages m, ProfilRoulette profil) {
        List<Entree> entrees = new ArrayList<>();
        for (TypeMise type : profil.types()) {
            Map<String, String> v = Map.of("type", type.nom(), "multiplicateur", String.valueOf(type.multiplicateur()),
                    "numeros", numeros(type, m), "retour", Etiquette.pourcent(profil.retour(type)));
            entrees.add(new Entree(null, m.texte("menus.gains.ligne-roulette.nom", v),
                    m.lignes("menus.gains.ligne-roulette.description", v)));
        }
        return new Fiche(m.texte("menus.gains.entete.nom", Map.of("nom", profil.nom())),
                m.lignes("menus.gains.entete.description-roulette", Map.of("retour", Etiquette.pourcent(profil.retourMax()))),
                List.copyOf(entrees));
    }

    /** Pile ou Face : la commission de la table, et pour chaque mise permise ce que le gagnant reçoit. */
    public static Fiche duel(Messages m, Settings s, Machine table) {
        int commission = JeuPileOuFace.commission(table, s.pileOuFace());
        List<Entree> entrees = new ArrayList<>();
        for (long mise : JeuPileOuFace.misesPermises(table, s.pileOuFace())) {
            Partage partage;
            try {
                partage = Partage.de(mise, commission, s.taxePourcent());
            } catch (IllegalArgumentException refusee) {
                // une mise que la commission ne couvre pas ne se joue pas : elle n'a rien à montrer
                continue;
            }
            Map<String, String> v = Map.of("mise", Prix.ecrire(mise), "gain", Prix.ecrire(partage.gain()),
                    "commission", Duels.pourcent(commission));
            entrees.add(new Entree(null, m.texte("menus.gains.ligne-duel.nom", v), m.lignes("menus.gains.ligne-duel.description", v)));
        }
        return new Fiche(m.texte("menus.gains.entete.nom", Map.of("nom", m.brut("noms.pile-ou-face", Map.of()))),
                m.lignes("menus.gains.entete.description-duel", Map.of("commission", Duels.pourcent(commission))),
                List.copyOf(entrees));
    }

    /** La description du bouton des derniers gains : un par ligne, le plus récent d'abord, avec il y a combien de temps. */
    public static List<Component> dernieres(Messages m, List<Gagnants.Gain> gains, long maintenant) {
        if (gains.isEmpty()) {
            return m.lignes("menus.gains.dernieres.aucun", Map.of());
        }
        List<Component> lignes = new ArrayList<>(m.lignes("menus.gains.dernieres.description", Map.of()));
        for (Gagnants.Gain gain : gains) {
            lignes.add(m.texte("menus.gains.dernieres.ligne", Map.of("joueur", gain.joueur(), "gain", Prix.ecrire(gain.gain()),
                    "depuis", ilYA(m, maintenant - gain.date()))));
        }
        return lignes;
    }

    /** « il y a 3 min » : le temps écoulé en secondes, minutes, heures ou jours. */
    public static String ilYA(Messages m, long ecouleMs) {
        long secondes = Math.max(0, ecouleMs) / 1000;
        if (secondes < 10) {
            return m.brut("menus.gains.depuis.maintenant", Map.of());
        }
        if (secondes < 60) {
            return m.brut("menus.gains.depuis.secondes", Map.of("n", String.valueOf(secondes)));
        }
        long minutes = secondes / 60;
        if (minutes < 60) {
            return m.brut("menus.gains.depuis.minutes", Map.of("n", String.valueOf(minutes)));
        }
        long heures = minutes / 60;
        if (heures < 24) {
            return m.brut("menus.gains.depuis.heures", Map.of("n", String.valueOf(heures)));
        }
        return m.brut("menus.gains.depuis.jours", Map.of("n", String.valueOf(heures / 24)));
    }

    /** « 1 sur N » : N, la partie gagnante qui revient tous les N tirages en moyenne (au moins 1). */
    static int surCombien(double chance) {
        return chance > 0 ? (int) Math.max(1, Math.min(Integer.MAX_VALUE, Math.round(1.0 / chance))) : 0;
    }

    /** Le multiple de la mise écrit à la française : 100, 1,5, 2,25. */
    static String multiple(int centiemes) {
        return BigDecimal.valueOf(centiemes, 2).stripTrailingZeros().toPlainString().replace('.', ',');
    }

    private static String symboles(List<Symbole> symboles, Messages m) {
        String liaison = m.brut("menus.gains.liaison-symboles", Map.of());
        return String.join(liaison, symboles.stream().map(Symbole::nom).toList());
    }

    /** Les numéros d'un type de mise, tous quand ils tiennent sur une ligne, sinon leur nombre. */
    private static String numeros(TypeMise type, Messages m) {
        if (type.numeros().size() <= 8) {
            return String.join(", ", type.numeros());
        }
        return m.brut("menus.gains.numeros-nombre", Map.of("n", String.valueOf(type.numeros().size())));
    }
}
