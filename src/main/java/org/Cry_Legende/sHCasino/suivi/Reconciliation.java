package org.Cry_Legende.sHCasino.suivi;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.ile.FermetureIle;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Registre;

import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Au démarrage : les îles que SuperiorSkyblock2 ne connaît plus (supprimées sans que le casino ait vu l'évènement : arrêt,
 * base absente, plugin retiré) rendent leur caisse. La caisse de chacune est rendue une seule fois, par la même fermeture
 * que celle d'une île supprimée ({@link FermetureIle}) : un gain dû au chef de l'île, celui que le dernier mouvement de
 * sa caisse a écrit (jamais le joueur du mouvement), écrit dans le même groupe que la suppression de la caisse. Relancée après un redémarrage, elle ne trouve
 * plus rien à rendre. Une caisse qui a de l'argent mais aucun chef écrit reste telle quelle (rien n'est jeté), la console
 * le dit à chaque démarrage. Fil du serveur.
 */
public final class Reconciliation {

    /** Ce que la remise en ordre a fait, pour la console. */
    public interface Rapport {
        /** Une île disparue a rendu sa caisse (ou seulement ses machines, {@code montant} 0). */
        void rendue(UUID ile, UUID chef, int machines, long montant);

        /** Une caisse n'a personne à qui revenir : elle reste. */
        void sansChef(UUID ile, long montant);
    }

    /** Îles fermées, caisses laissées faute de chef, centimes rendus. */
    public record Bilan(int fermees, int sansChef, long rendu) {
    }

    private Reconciliation() {
    }

    /**
     * @param ileExiste vrai quand SuperiorSkyblock2 connaît l'île ; à n'appeler qu'une fois ses îles chargées
     * @param chefs     le dernier chef écrit sur les mouvements de chaque caisse, lu en base (jamais modifié)
     */
    public static Bilan lancer(Caisses caisses, Registre registre, FermetureIle fermeture, Predicate<UUID> ileExiste,
                               Map<UUID, UUID> chefs, Rapport rapport) {
        FilPrincipal.verifier("remise en ordre des caisses");
        Objects.requireNonNull(caisses, "caisses");
        Objects.requireNonNull(registre, "registre");
        Objects.requireNonNull(fermeture, "fermeture");
        Objects.requireNonNull(ileExiste, "ileExiste");
        Objects.requireNonNull(chefs, "chefs");
        Objects.requireNonNull(rapport, "rapport");
        // l'ordre des numéros d'île rend le passage reproductible
        TreeSet<UUID> iles = new TreeSet<>();
        for (Caisse c : caisses.toutes()) {
            iles.add(c.ile());
        }
        for (Machine m : registre.toutes()) {
            if (m.ile() != null) {
                iles.add(m.ile());
            }
        }
        int fermees = 0;
        int sansChef = 0;
        long rendu = 0;
        for (UUID ile : iles) {
            if (ileExiste.test(ile)) {
                continue;
            }
            long solde = caisses.existante(ile).map(Caisse::solde).orElse(0L);
            UUID chef = chefs.get(ile);
            if (solde > 0 && chef == null) {
                sansChef++;
                rapport.sansChef(ile, solde);
                continue;
            }
            FermetureIle.Bilan b = fermeture.fermer(ile, chef, FermetureIle.RAISON_ORPHELINE);
            fermees++;
            rendu += b.rendu();
            rapport.rendue(ile, chef, b.machines(), b.rendu());
        }
        return new Bilan(fermees, sansChef, rendu);
    }
}
