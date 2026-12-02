package org.Cry_Legende.sHCasino.rendu;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.Settings;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.duel.Duel;
import org.Cry_Legende.sHCasino.duel.Duels;
import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.Roue;
import org.Cry_Legende.sHCasino.jeux.ProfilJeu;
import org.Cry_Legende.sHCasino.jeux.cascade.ProfilCascade;
import org.Cry_Legende.sHCasino.jeux.roulette.TypeMise;
import org.Cry_Legende.sHCasino.jeux.sous.ProfilSous;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.menus.MenuProprietaire;
import org.Cry_Legende.sHCasino.parties.JeuCascade;
import org.Cry_Legende.sHCasino.parties.JeuMachineASous;
import org.Cry_Legende.sHCasino.parties.JeuPileOuFace;
import org.Cry_Legende.sHCasino.parties.JeuRoulette;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.roulette.Tour;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * L'étiquette au-dessus d'une machine à sous ouverte : son nom quand le propriétaire en a donné un, sa mise, le plus gros
 * multiple qu'elle paie, et si elle peut jouer (« Caisse vide » quand la caisse de l'île ne couvre pas son plus gros gain, au
 * même seuil que la partie). Ce qu'elle montre se lit d'abord en valeurs brutes ({@link Etat}), comparées avant
 * tout paquet : une étiquette qui ne change pas n'envoie rien.
 *
 * <p>Au-dessus d'une table de roulette ouverte ({@link EtatTable}) : son nom, la valeur d'un jeton et la meilleure part des
 * mises qu'elle rend, puis où en est sa manche (le décompte des mises, « Rien ne va plus » pendant la bille, sinon les
 * derniers numéros sortis), et si un jeton de plus tient dans la caisse.
 */
public final class Etiquette {

    private Etiquette() {
    }

    /**
     * What the label shows, raw values only (compared before any packet). {@code nom} : le nom que le propriétaire a donné à
     * la machine, null quand il n'en a pas donné (la ligne du nom ne se montre alors pas).
     */
    public record Etat(boolean ouverte, String nom, long mise, int multiplicateurMaxCentiemes, boolean couverte) { }

    /**
     * Server thread: nom = MenuProprietaire.nomDonne(machine); profile = JeuMachineASous.profil(plugin.profilsSous(),
     * machine.profil(), plugin.settings().profilSousParDefaut()); couverte = the island's caisse exists and its disponible()
     * >= ProfilSous.gain(mise, multiplicateurMaxCentiemes) (the same test as ServiceParties.jouer).
     */
    public static Etat etat(SHCasino plugin, Machine machine) {
        ProfilSous profil = JeuMachineASous.profil(plugin.profilsSous(), machine.profil(),
                plugin.settings().profilSousParDefaut());
        Caisses caisses = plugin.caisses();
        Caisse caisse = caisses == null ? null : caisses.existante(machine.ile()).orElse(null);
        return etat(machine, MenuProprietaire.nomDonne(machine), profil, caisse);
    }

    /**
     * Server thread: comme {@link #etat(SHCasino, Machine)}, pour une Cascade : son profil vient de
     * {@link JeuCascade#profil}, son plus gros multiple est celui de son profil.
     */
    public static Etat etatCascade(SHCasino plugin, Machine machine) {
        ProfilCascade profil = JeuCascade.profil(plugin.profilsCascade(), machine.profil(),
                plugin.settings().profilCascadeParDefaut());
        Caisses caisses = plugin.caisses();
        Caisse caisse = caisses == null ? null : caisses.existante(machine.ile()).orElse(null);
        return etat(machine, MenuProprietaire.nomDonne(machine), profil, caisse);
    }

    /**
     * L'état d'une machine sous ce nom (null : aucun donné), avec ce profil (null : aucun, elle ne joue pas) et la caisse de
     * son île (null : aucune).
     */
    static Etat etat(Machine machine, String nom, ProfilJeu<?> profil, Caisse caisse) {
        int max = profil == null ? 0 : profil.multiplicateurMaxCentiemes();
        return new Etat(machine.ouverte(), nom, machine.mise(), max, profil != null && couverte(caisse, machine.mise(), max));
    }

    /** Ce que la caisse doit avoir de disponible pour qu'une partie se joue à cette mise : son plus gros gain possible. */
    public static long couverture(long mise, int multiplicateurMaxCentiemes) {
        return ProfilJeu.gain(mise, multiplicateurMaxCentiemes);
    }

    /**
     * Vrai quand la caisse (null : l'île n'en a pas) peut payer le plus gros gain d'une partie à cette mise, le test même de
     * ServiceParties.jouer : ce qui est réservé pour les parties en cours ne compte pas. Fil du serveur.
     */
    public static boolean couverte(Caisse caisse, long mise, int multiplicateurMaxCentiemes) {
        return caisse != null && caisse.disponible() >= couverture(mise, multiplicateurMaxCentiemes);
    }

    /**
     * Pure: the lines joined by newlines, courtes pour tenir sur la largeur d'une rangée de machines côte à côte : le nom
     * donné par le propriétaire (rien quand il n'en a pas donné), la mise, le plus gros multiple, puis « Clic droit » ou
     * « Caisse vide ». La part rendue et le record sont sur la fiche des gains.
     */
    public static Component texte(Messages messages, Etat etat) {
        List<Component> lignes = new ArrayList<>(4);
        if (etat.nom() != null && !etat.nom().isBlank()) {
            ajouter(lignes, messages, "etiquette.nom", Map.of("nom", etat.nom()));
        }
        ajouter(lignes, messages, "etiquette.mise", Map.of("mise", Prix.ecrireInsecable(etat.mise())));
        ajouter(lignes, messages, "etiquette.jusqua", Map.of("max", JeuMachineASous.multiplicateur(etat.multiplicateurMaxCentiemes())));
        ajouter(lignes, messages, etat.couverte() ? "etiquette.jouer" : "etiquette.caisse-vide", Map.of());
        return Component.join(JoinConfiguration.newlines(), lignes);
    }

    /** Une ligne que le staff a vidée ne se montre pas. */
    private static void ajouter(List<Component> lignes, Messages messages, String cle, Map<String, String> variables) {
        if (!messages.brut(cle, variables).isEmpty()) {
            lignes.add(messages.texte(cle, variables));
        }
    }

    /** « 93,3 % »: rounded DOWN to a tenth, no trailing zero, U+00A0 before %. */
    public static String pourcent(double retour) {
        // depuis l'écriture décimale du double (0.95 reste 0,95, jamais 0,9499…) : la part n'est jamais montrée plus haute
        BigDecimal dixiemes = BigDecimal.valueOf(retour).movePointRight(2).setScale(1, RoundingMode.DOWN);
        return ProfilInvalide.nombre(dixiemes) + " %";
    }

    // --- la barre qui se vide ----------------------------------------------------------------------------------------

    /**
     * Pure : la barre qui se vide, {@code segments} fois le caractère en gras. La part qui reste (arrondie vers le haut : tant
     * qu'il reste une seconde, un segment reste) prend la couleur de ce qui reste, plus de la moitié du temps haute, plus du
     * quart moyenne, sinon basse ; le reste de la barre est de la couleur du vide. Écrite avec des codes &amp;, comme
     * messages.yml, pour se glisser dans {@code {barre}}. Vide sans temps total ; un reste hors de 0 à {@code total} est ramené
     * dans ces bornes.
     */
    public static String barre(Settings.Barre reglages, int restant, int total) {
        if (total <= 0) {
            return "";
        }
        int reste = Math.max(0, Math.min(restant, total));
        int segments = reglages.segments();
        int pleins = (int) (((long) segments * reste + total - 1) / total);
        String couleur = reste * 2L > total ? reglages.couleurHaute() : reste * 4L > total ? reglages.couleurMoyenne()
                : reglages.couleurBasse();
        StringBuilder barre = new StringBuilder();
        if (pleins > 0) {
            barre.append(couleur).append("&l").append(reglages.caractere().repeat(pleins));
        }
        if (pleins < segments) {
            barre.append(reglages.couleurVide()).append("&l").append(reglages.caractere().repeat(segments - pleins));
        }
        return barre.toString();
    }

    // --- tables de roulette ------------------------------------------------------------------------------------------

    /**
     * A roulette table's label, raw values only (compared before any packet). {@code barre} : la barre qui se vide sous le
     * décompte, déjà écrite avec ses codes &amp; (vide hors des mises : la ligne ne se montre pas).
     */
    public record EtatTable(boolean ouverte, String nom, long jeton, double retour, Tour.Phase phase, int secondes,
                            List<String> derniers, boolean couverte, String barre) {

        public EtatTable {
            derniers = List.copyOf(derniers);
            barre = barre == null ? "" : barre;
        }

        /** Un état sans barre. */
        public EtatTable(boolean ouverte, String nom, long jeton, double retour, Tour.Phase phase, int secondes,
                         List<String> derniers, boolean couverte) {
            this(ouverte, nom, jeton, retour, phase, secondes, derniers, couverte, "");
        }

        /** Le même état avec cette barre. */
        EtatTable avecBarre(String barre) {
            return new EtatTable(this.ouverte, this.nom, this.jeton, this.retour, this.phase, this.secondes, this.derniers,
                    this.couverte, barre);
        }
    }

    /**
     * Server thread: nom = MenuProprietaire.nom; jeton/phase/secondes from the tour (table.mise() at rest); retour =
     * profil.retourMax(); couverte = couvre(...). Le profil est celui de la manche pendant qu'elle se joue, sinon celui de la
     * table ({@link JeuRoulette#profil}) ; {@code tour} null : la table n'a jamais joué depuis le démarrage.
     */
    public static EtatTable etatTable(SHCasino plugin, Machine table, Tour tour) {
        ProfilRoulette profil = tour == null ? null : tour.profil();
        if (profil == null) {
            profil = JeuRoulette.profil(plugin.profilsRoulette(), plugin.modeles().get(table.modele()), table.profil(),
                    plugin.settings().profilRouletteParDefaut());
        }
        Caisses caisses = plugin.caisses();
        Caisse caisse = caisses == null ? null : caisses.existante(table.ile()).orElse(null);
        EtatTable etat = etatTable(table, MenuProprietaire.nom(plugin, table), profil, caisse, tour);
        if (tour != null && etat.phase() == Tour.Phase.MISES) {
            // la barre se vide : le décompte total est celui que la manche a pris à son premier jeton
            return etat.avecBarre(barre(plugin.settings().attente().barre(), etat.secondes(), tour.decompteTotal()));
        }
        return etat;
    }

    /** L'état d'une table sous ce nom, avec ce profil (null : aucun, elle ne joue pas), sa caisse (null : aucune) et son tour. */
    static EtatTable etatTable(Machine table, String nom, ProfilRoulette profil, Caisse caisse, Tour tour) {
        Tour.Phase phase = tour == null ? Tour.Phase.ATTENTE : tour.phase();
        long jeton = phase == Tour.Phase.ATTENTE || tour.jeton() <= 0 ? table.mise() : tour.jeton();
        return new EtatTable(table.ouverte(), nom, jeton, profil == null ? 0 : profil.retourMax(), phase,
                tour == null ? 0 : tour.secondesRestantes(), tour == null ? List.of() : tour.derniers(),
                caisse != null && couvre(caisse.disponible(), jeton, profil));
    }

    /**
     * Pure: nom; jeton; MISES → decompte, TIRAGE → rien-ne-va-plus, ATTENTE/RESULTAT with numbers → derniers; last miser or
     * caisse-vide. {@code couleur} dit la couleur d'un numéro sorti ; un numéro qu'il ne connaît pas (il lève) s'écrit sans
     * couleur.
     */
    public static Component texteTable(Messages messages, EtatTable etat, Function<String, Roue.Couleur> couleur) {
        List<Component> lignes = new ArrayList<>(4);
        ajouter(lignes, messages, "etiquette.nom", Map.of("nom", etat.nom()));
        ajouter(lignes, messages, "etiquette.jeton", Map.of("jeton", Prix.ecrireInsecable(etat.jeton()),
                "retour", pourcent(etat.retour())));
        switch (etat.phase()) {
            case MISES -> {
                ajouter(lignes, messages, "etiquette.decompte", Map.of("secondes", String.valueOf(etat.secondes())));
                ajouter(lignes, messages, "etiquette.decompte-barre", Map.of("barre", etat.barre()));
            }
            case TIRAGE -> ajouter(lignes, messages, "etiquette.rien-ne-va-plus", Map.of());
            case ATTENTE, RESULTAT -> {
                if (!etat.derniers().isEmpty()) {
                    ajouter(lignes, messages, "etiquette.derniers", Map.of("numeros", numeros(messages, etat.derniers(), couleur)));
                }
            }
        }
        ajouter(lignes, messages, etat.couverte() ? "etiquette.miser" : "etiquette.caisse-vide", Map.of());
        return Component.join(JoinConfiguration.newlines(), lignes);
    }

    /** Les numéros, le plus récent d'abord, chacun écrit par etiquette.numero-rouge, numero-noir ou numero-vert, séparés d'une espace. */
    public static String numeros(Messages messages, List<String> numeros, Function<String, Roue.Couleur> couleur) {
        StringBuilder texte = new StringBuilder();
        for (String numero : numeros) {
            Roue.Couleur c;
            try {
                c = couleur.apply(numero);
            } catch (IllegalArgumentException horsDeLaRoue) {
                c = null;
            }
            String ecrit = c == null ? numero
                    : messages.brut("etiquette.numero-" + c.name().toLowerCase(Locale.ROOT), Map.of("numero", numero));
            if (!texte.isEmpty()) {
                texte.append(' ');
            }
            texte.append(ecrit.isEmpty() ? numero : ecrit);
        }
        return texte.toString();
    }

    /**
     * Pure: one more chip fits somewhere: disponible >= jeton × the smallest multiplier of the profile (un jeton sur ce type
     * demande à la caisse de tenir son gain, jeton compris). Faux sans profil.
     */
    public static boolean couvre(long disponible, long jeton, ProfilRoulette profil) {
        if (profil == null || profil.types().isEmpty()) {
            return false;
        }
        int plusPetit = Integer.MAX_VALUE;
        for (TypeMise type : profil.types()) {
            plusPetit = Math.min(plusPetit, type.multiplicateur());
        }
        try {
            return disponible >= Math.multiplyExact(jeton, (long) plusPetit);
        } catch (ArithmeticException tropGrand) {
            return false;
        }
    }

    // --- tables de Pile ou Face --------------------------------------------------------------------------------------

    /**
     * A duel table's label, raw values only (compared before any packet); names and amounts as they will be written. Ce que la
     * phase ne montre pas est laissé à zéro ou à null : un changement invisible ne refait aucun paquet. {@code barre} : la
     * barre qui se vide pendant l'attente, déjà écrite avec ses codes &amp; (vide sinon : la ligne ne se montre pas).
     */
    public record EtatDuel(boolean ouverte, String nom, Duel.Phase phase, long miseMin, long miseMax, int commission,
                           String joueur, Duel.Cote cote, long mise, int secondes, String adversaire, long pot,
                           Duel.Cote sortie, String gagnant, long gain, String barre, boolean caisse) {

        public EtatDuel {
            barre = barre == null ? "" : barre;
        }

        /** Un état d'une table qui ne propose pas le jeu contre la caisse ({@code caisse} : au repos, la table le propose). */
        public EtatDuel(boolean ouverte, String nom, Duel.Phase phase, long miseMin, long miseMax, int commission, String joueur,
                        Duel.Cote cote, long mise, int secondes, String adversaire, long pot, Duel.Cote sortie, String gagnant,
                        long gain, String barre) {
            this(ouverte, nom, phase, miseMin, miseMax, commission, joueur, cote, mise, secondes, adversaire, pot, sortie,
                    gagnant, gain, barre, false);
        }

        /** Un état sans barre. */
        public EtatDuel(boolean ouverte, String nom, Duel.Phase phase, long miseMin, long miseMax, int commission, String joueur,
                        Duel.Cote cote, long mise, int secondes, String adversaire, long pot, Duel.Cote sortie, String gagnant,
                        long gain) {
            this(ouverte, nom, phase, miseMin, miseMax, commission, joueur, cote, mise, secondes, adversaire, pot, sortie,
                    gagnant, gain, "");
        }
    }

    /**
     * Server thread: from the table and its duel ({@code duel} null : rien n'a encore joué depuis le démarrage). Les mises
     * permises et la commission au repos ; qui défie, son côté, sa mise et le temps qui reste pendant l'attente ; les deux
     * joueurs et le pot pendant la pièce en l'air et le résultat ; le côté sorti, le gagnant et son gain seulement au résultat,
     * jamais pendant le vol. Pendant l'attente, la barre qui se vide.
     */
    public static EtatDuel etatDuel(SHCasino plugin, Machine table, Duel duel) {
        Settings.PileOuFace reglages = plugin.settings().pileOuFace();
        Duel.Phase phase = duel == null ? Duel.Phase.REPOS : duel.phase();
        String nom = MenuProprietaire.nom(plugin, table);
        switch (phase) {
            case OUVERT -> {
                return new EtatDuel(table.ouverte(), nom, phase, 0, 0, 0, duel.nomChallenger(), duel.cote(), duel.mise(),
                        duel.secondesRestantes(), null, 0, null, null, 0,
                        barre(plugin.settings().attente().barre(), duel.secondesRestantes(), duel.attenteTotale()));
            }
            case LANCER, RESULTAT -> {
                Duels.Reglement r = duel.reglement();
                boolean resultat = phase == Duel.Phase.RESULTAT && r != null;
                boolean challengerGagne = resultat && r.gagnant().equals(duel.challenger());
                return new EtatDuel(table.ouverte(), nom, phase, 0, 0, 0, duel.nomChallenger(), null, 0, 0, duel.nomAdversaire(),
                        r == null ? 0 : r.partage().pot(), resultat ? r.sortie() : null,
                        resultat ? (challengerGagne ? duel.nomChallenger() : duel.nomAdversaire()) : null,
                        resultat ? r.gainAffiche() : 0);
            }
            default -> {
                List<Long> permises = JeuPileOuFace.misesPermises(table, reglages);
                return new EtatDuel(table.ouverte(), nom, Duel.Phase.REPOS, permises.get(0), permises.get(permises.size() - 1),
                        JeuPileOuFace.commission(table, reglages), null, null, 0, 0, null, 0, null, null, 0, "",
                        JeuPileOuFace.contreCaisseActif(table, reglages));
            }
        }
    }

    /**
     * Pure: nom; REPOS → mises (or mise when min = max) + defier; OUVERT → duel-ouvert + duel-prendre; LANCER → duel-lance +
     * piece-en-l-air; RESULTAT → duel-lance + duel-resultat. Sides through noms.cotes, amounts with U+00A0.
     */
    public static Component texteDuel(Messages messages, EtatDuel etat) {
        List<Component> lignes = new ArrayList<>(3);
        ajouter(lignes, messages, "etiquette.nom", Map.of("nom", etat.nom()));
        switch (etat.phase()) {
            case REPOS -> {
                Map<String, String> v = Map.of("min", Prix.ecrireInsecable(etat.miseMin()), "max", Prix.ecrireInsecable(etat.miseMax()),
                        "commission", Duels.pourcent(etat.commission()));
                ajouter(lignes, messages, etat.miseMin() == etat.miseMax() ? "etiquette.duel-mise" : "etiquette.duel-mises", v);
                ajouter(lignes, messages, etat.caisse() ? "etiquette.jouer-caisse" : "etiquette.defier", Map.of());
            }
            case OUVERT -> {
                ajouter(lignes, messages, "etiquette.duel-ouvert", Map.of("joueur", etat.joueur(),
                        "cote", cote(messages, etat.cote()), "mise", Prix.ecrireInsecable(etat.mise())));
                ajouter(lignes, messages, "etiquette.duel-prendre", Map.of("autre", cote(messages, etat.cote().autre()),
                        "secondes", String.valueOf(etat.secondes())));
                ajouter(lignes, messages, "etiquette.duel-barre", Map.of("barre", etat.barre()));
            }
            case LANCER, RESULTAT -> {
                ajouter(lignes, messages, "etiquette.duel-lance", Map.of("joueur", etat.joueur(), "adversaire", etat.adversaire(),
                        "pot", Prix.ecrireInsecable(etat.pot())));
                if (etat.phase() == Duel.Phase.RESULTAT && etat.sortie() != null) {
                    ajouter(lignes, messages, "etiquette.duel-resultat", Map.of("cote", cote(messages, etat.sortie()),
                            "gagnant", etat.gagnant(), "gain", Prix.ecrireInsecable(etat.gain())));
                } else {
                    ajouter(lignes, messages, "etiquette.piece-en-l-air", Map.of());
                }
            }
        }
        return Component.join(JoinConfiguration.newlines(), lignes);
    }

    /** « Pile » ou « Face », tel que messages.yml l'écrit (noms.cotes). */
    private static String cote(Messages messages, Duel.Cote cote) {
        String nom = messages.brut("noms.cotes." + cote.id(), Map.of());
        return nom.isEmpty() ? cote.id() : nom;
    }
}
