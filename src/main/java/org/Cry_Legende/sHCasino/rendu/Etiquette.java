package org.Cry_Legende.sHCasino.rendu;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import org.Cry_Legende.sHCasino.Messages;
import org.Cry_Legende.sHCasino.SHCasino;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.jeux.ProfilInvalide;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.Roue;
import org.Cry_Legende.sHCasino.jeux.roulette.TypeMise;
import org.Cry_Legende.sHCasino.jeux.sous.ProfilSous;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.menus.MenuProprietaire;
import org.Cry_Legende.sHCasino.parties.JeuMachineASous;
import org.Cry_Legende.sHCasino.parties.JeuRoulette;
import org.Cry_Legende.sHCasino.prix.Prix;
import org.Cry_Legende.sHCasino.roulette.Tour;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

/**
 * L'étiquette au-dessus d'une machine à sous ouverte : son nom, sa mise et le plus gros multiple qu'elle paie, la part des
 * mises qu'elle rend, son record, et si elle peut jouer (« Caisse vide » quand la caisse de l'île ne couvre pas son plus
 * gros gain, au même seuil que la partie). Ce qu'elle montre se lit d'abord en valeurs brutes ({@link Etat}), comparées avant
 * tout paquet : une étiquette qui ne change pas n'envoie rien.
 *
 * <p>Au-dessus d'une table de roulette ouverte ({@link EtatTable}) : son nom, la valeur d'un jeton et la meilleure part des
 * mises qu'elle rend, puis où en est sa manche (le décompte des mises, « Rien ne va plus » pendant la bille, sinon les
 * derniers numéros sortis), et si un jeton de plus tient dans la caisse.
 */
public final class Etiquette {

    private Etiquette() {
    }

    /** What the label shows, raw values only (compared before any packet). */
    public record Etat(boolean ouverte, String nom, long mise, int multiplicateurMaxCentiemes, double retour, long recordGain,
                       UUID recordJoueur, boolean couverte) { }

    /**
     * Server thread: nom = MenuProprietaire.nom(plugin, machine); profile = JeuMachineASous.profil(plugin.profilsSous(),
     * machine.profil(), plugin.settings().profilSousParDefaut()); couverte = the island's caisse exists and its disponible()
     * >= ProfilSous.gain(mise, multiplicateurMaxCentiemes) (the same test as ServiceParties.jouer).
     */
    public static Etat etat(SHCasino plugin, Machine machine) {
        ProfilSous profil = JeuMachineASous.profil(plugin.profilsSous(), machine.profil(),
                plugin.settings().profilSousParDefaut());
        Caisses caisses = plugin.caisses();
        Caisse caisse = caisses == null ? null : caisses.existante(machine.ile()).orElse(null);
        return etat(machine, MenuProprietaire.nom(plugin, machine), profil, caisse);
    }

    /** L'état d'une machine sous ce nom, avec ce profil (null : aucun, elle ne joue pas) et la caisse de son île (null : aucune). */
    static Etat etat(Machine machine, String nom, ProfilSous profil, Caisse caisse) {
        int max = profil == null ? 0 : profil.multiplicateurMaxCentiemes();
        Machine.RecordGain record = machine.record();
        return new Etat(machine.ouverte(), nom, machine.mise(), max, profil == null ? 0 : profil.retour(), record.gain(),
                record.joueur(), profil != null && couverte(caisse, machine.mise(), max));
    }

    /** Ce que la caisse doit avoir de disponible pour qu'une partie se joue à cette mise : son plus gros gain possible. */
    public static long couverture(long mise, int multiplicateurMaxCentiemes) {
        return ProfilSous.gain(mise, multiplicateurMaxCentiemes);
    }

    /**
     * Vrai quand la caisse (null : l'île n'en a pas) peut payer le plus gros gain d'une partie à cette mise, le test même de
     * ServiceParties.jouer : ce qui est réservé pour les parties en cours ne compte pas. Fil du serveur.
     */
    public static boolean couverte(Caisse caisse, long mise, int multiplicateurMaxCentiemes) {
        return caisse != null && caisse.disponible() >= couverture(mise, multiplicateurMaxCentiemes);
    }

    /** Pure: the lines joined by newlines; nomRecord null when the record holder's name is unknown. */
    public static Component texte(Messages messages, Etat etat, String nomRecord) {
        List<Component> lignes = new ArrayList<>(5);
        ajouter(lignes, messages, "etiquette.nom", Map.of("nom", etat.nom()));
        ajouter(lignes, messages, "etiquette.mise", Map.of("mise", Prix.ecrireInsecable(etat.mise()),
                "max", JeuMachineASous.multiplicateur(etat.multiplicateurMaxCentiemes())));
        ajouter(lignes, messages, "etiquette.retour", Map.of("retour", pourcent(etat.retour())));
        if (etat.recordGain() > 0) {
            String gain = Prix.ecrireInsecable(etat.recordGain());
            if (nomRecord != null) {
                ajouter(lignes, messages, "etiquette.record", Map.of("gain", gain, "joueur", nomRecord));
            } else {
                ajouter(lignes, messages, "etiquette.record-sans-nom", Map.of("gain", gain));
            }
        }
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

    // --- tables de roulette ------------------------------------------------------------------------------------------

    /** A roulette table's label, raw values only (compared before any packet). */
    public record EtatTable(boolean ouverte, String nom, long jeton, double retour, Tour.Phase phase, int secondes,
                            List<String> derniers, boolean couverte) {

        public EtatTable {
            derniers = List.copyOf(derniers);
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
        return etatTable(table, MenuProprietaire.nom(plugin, table), profil, caisse, tour);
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
            case MISES -> ajouter(lignes, messages, "etiquette.decompte", Map.of("secondes", String.valueOf(etat.secondes())));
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
}
