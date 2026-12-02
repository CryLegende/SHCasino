package org.Cry_Legende.sHCasino.boutique;

import org.Cry_Legende.sHCasino.donnees.Operation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Les achats de la boutique que la limite compte : une liste de dates par joueur et une par île, relues en base au démarrage.
 * La limite est glissante : un achat compte pendant {@code duree} après sa date, et le suivant est permis à la milliseconde où
 * le plus ancien achat compté sort de la fenêtre (à la date de l'achat plus la durée, pas une milliseconde avant). Un joueur
 * et une île ont chacun leur limite, la plus lointaine des deux décide. Ne sert que sur le fil du serveur.
 */
public final class LimitesAchats {

    /** La plus longue durée de limite qu'un fichier peut écrire, en heures : plus vieux, un achat ne compte plus jamais. */
    public static final int DUREE_MAX_HEURES = 8_760;
    /** La même durée, en millisecondes : ce qu'il faut relire en base au démarrage, et ce que la mémoire garde. */
    public static final long DUREE_MAX_MS = DUREE_MAX_HEURES * 3_600_000L;

    /**
     * La limite, telle que le fichier l'écrit.
     *
     * @param dureeMs  durée de la fenêtre glissante, en millisecondes
     * @param parJoueur achats permis à un joueur dans la fenêtre (0 = aucune limite)
     * @param parIle   achats permis à une île dans la fenêtre (0 = aucune limite)
     */
    public record Fenetre(long dureeMs, int parJoueur, int parIle) {
        public Fenetre {
            if (dureeMs <= 0 || parJoueur < 0 || parIle < 0) {
                throw new IllegalArgumentException("une limite veut une durée positive et des nombres d'achats d'au moins 0");
            }
        }
    }

    /** Ce qui retient un achat. */
    public enum Cause {
        /** Rien : l'achat est permis. */
        AUCUNE,
        /** Le joueur a déjà acheté autant que la limite le permet. */
        JOUEUR,
        /** L'île du joueur a déjà acheté autant que la limite le permet (un autre membre, ou lui). */
        ILE
    }

    /**
     * @param cause  ce qui retient l'achat
     * @param jusqua la milliseconde à partir de laquelle il est permis (0 quand rien ne le retient)
     */
    public record Attente(Cause cause, long jusqua) {

        public static final Attente LIBRE = new Attente(Cause.AUCUNE, 0);

        public boolean libre() {
            return this.cause == Cause.AUCUNE;
        }
    }

    private final Map<UUID, List<Long>> joueurs = new HashMap<>();
    private final Map<UUID, List<Long>> iles = new HashMap<>();

    /** Reprend les achats lus en base ; ceux de plus de {@link #DUREE_MAX_MS} avant le plus récent ne comptent plus. */
    public void charger(Collection<Operation.AchatBoutique> achats) {
        for (Operation.AchatBoutique achat : achats) {
            enregistrer(achat.joueur(), achat.ile(), achat.date());
        }
    }

    /** Un achat vient d'être fait. */
    public void enregistrer(UUID joueur, UUID ile, long date) {
        ajouter(this.joueurs, joueur, date);
        ajouter(this.iles, ile, date);
    }

    private static void ajouter(Map<UUID, List<Long>> dates, UUID cle, long date) {
        List<Long> liste = dates.computeIfAbsent(cle, k -> new ArrayList<>());
        int place = liste.size();
        while (place > 0 && liste.get(place - 1) > date) {
            place--;
        }
        liste.add(place, date);
        long plusRecent = liste.get(liste.size() - 1);
        liste.removeIf(ancien -> ancien < plusRecent - DUREE_MAX_MS);
    }

    /**
     * Quand ce joueur, sur cette île, peut acheter : {@link Attente#LIBRE} tout de suite, sinon la cause et la milliseconde
     * à partir de laquelle l'achat est permis (la plus lointaine du joueur et de l'île ; le joueur en cas d'égalité).
     */
    public Attente attente(UUID joueur, UUID ile, long maintenant, Fenetre fenetre) {
        long duJoueur = prochain(this.joueurs.get(joueur), maintenant, fenetre.dureeMs(), fenetre.parJoueur());
        long deLIle = prochain(this.iles.get(ile), maintenant, fenetre.dureeMs(), fenetre.parIle());
        if (duJoueur == 0 && deLIle == 0) {
            return Attente.LIBRE;
        }
        return deLIle > duJoueur ? new Attente(Cause.ILE, deLIle) : new Attente(Cause.JOUEUR, duJoueur);
    }

    /** 0 quand l'achat est permis ; sinon la milliseconde où le plus ancien achat compté sort de la fenêtre et libère une place. */
    private static long prochain(List<Long> dates, long maintenant, long duree, int limite) {
        if (limite == 0 || dates == null) {
            return 0;
        }
        List<Long> comptes = dates.stream().filter(date -> date + duree > maintenant).toList();
        if (comptes.size() < limite) {
            return 0;
        }
        return comptes.get(comptes.size() - limite) + duree;
    }
}
