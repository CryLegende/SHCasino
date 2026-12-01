package org.Cry_Legende.sHCasino.ile;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.caisse.Caisse;
import org.Cry_Legende.sHCasino.caisse.Caisses;
import org.Cry_Legende.sHCasino.donnees.Ecrivain;
import org.Cry_Legende.sHCasino.donnees.Identifiants;
import org.Cry_Legende.sHCasino.donnees.Operation;
import org.Cry_Legende.sHCasino.gains.GainsDus;
import org.Cry_Legende.sHCasino.machines.Machine;
import org.Cry_Legende.sHCasino.machines.Registre;
import org.Cry_Legende.sHCasino.prix.Prix;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Ce qui se passe quand une île est supprimée : ses machines quittent le registre, sa caisse revient à son chef, une seule
 * fois. La caisse est d'abord inscrite comme gain dû au chef, dans le même groupe d'écriture que son mouvement et que la
 * suppression de l'île : la base a tout ou rien, et un arrêt du serveur entre l'écriture et le versement laisse un gain dû,
 * payé à la connexion suivante du chef (voir {@link GainsDus}).
 *
 * <p>Une île sans chef n'a personne à qui rendre sa caisse : la sortie de la caisse s'écrit quand même, sans joueur, dans le
 * même groupe que la suppression de l'île, pour que l'historique des mouvements reste complet.
 *
 * <p>Rejouer la fermeture d'une île déjà fermée ne rend rien de plus : ses machines et sa caisse n'existent plus. Une île
 * qui n'a jamais eu ni machine ni caisse (la plupart des îles supprimées) n'écrit rien non plus : la base n'a rien à effacer.
 * Ne sert que sur le fil du serveur.
 */
public final class FermetureIle {

    /** Raison du gain dû et du mouvement de caisse. */
    public static final String RAISON = "ile-supprimee";
    /** Raison du gain dû et du mouvement quand la caisse d'une île qui n'existe plus est rendue au démarrage. */
    public static final String RAISON_ORPHELINE = "caisse-orpheline";

    /** Ce que la fermeture a fait : machines retirées, et centimes rendus au chef. */
    public record Bilan(int machines, long rendu) {
    }

    private final Registre registre;
    private final Caisses caisses;
    private final GainsDus gains;
    private final Ecrivain ecrivain;
    private final Consumer<Machine> avantRetrait;
    private final LongSupplier horloge;
    private final Consumer<String> journal;

    /**
     * @param avantRetrait appelé pour chaque machine, encore dans le registre, juste avant qu'elle en sorte : ce qu'elle
     *                     retient (jeu en cours, confirmations) s'oublie ici ; une exception levée ici est journalisée et
     *                     n'arrête pas la fermeture
     * @param horloge      millisecondes
     */
    public FermetureIle(Registre registre, Caisses caisses, GainsDus gains, Ecrivain ecrivain, Consumer<Machine> avantRetrait,
                        LongSupplier horloge, Consumer<String> journal) {
        this.registre = Objects.requireNonNull(registre, "registre");
        this.caisses = Objects.requireNonNull(caisses, "caisses");
        this.gains = Objects.requireNonNull(gains, "gains");
        this.ecrivain = Objects.requireNonNull(ecrivain, "ecrivain");
        this.avantRetrait = Objects.requireNonNull(avantRetrait, "avantRetrait");
        this.horloge = Objects.requireNonNull(horloge, "horloge");
        this.journal = Objects.requireNonNull(journal, "journal");
    }

    /**
     * Retire les machines de l'île, rend sa caisse à son chef et écrit la suppression de l'île en base (ses machines et sa
     * caisse y disparaissent, l'historique des parties reste) ; une île sans machine ni caisse n'écrit rien. Sans chef, la
     * caisse n'a personne à qui revenir : elle part avec l'île, la console le dit. Le versement attend la connexion du chef
     * s'il est hors ligne. Une caisse qui tient encore une réserve (une partie de roulette en cours) est rendue en entier
     * avec le reste, et la console le dit : un jeu qui garde des mises doit les rendre à ses joueurs dans
     * {@code avantRetrait}, avant cet appel.
     */
    public Bilan fermer(UUID ile, UUID chef) {
        return fermer(ile, chef, RAISON);
    }

    /** Comme {@link #fermer(UUID, UUID)}, avec la raison qui s'écrit dans le gain dû et le mouvement (16 caractères au plus). */
    public Bilan fermer(UUID ile, UUID chef, String raison) {
        FilPrincipal.verifier("île supprimée");
        List<Machine> machines = List.copyOf(this.registre.deLIle(ile));
        for (Machine m : machines) {
            try {
                this.avantRetrait.accept(m);
            } catch (RuntimeException e) {
                this.journal.accept("machine " + m.id() + " de l'île supprimée " + ile + ", son jeu n'a pas pu s'arrêter (" + e + ")");
            }
            this.registre.retirer(m);
        }
        Caisse caisse = this.caisses.retirerIle(ile);
        if (machines.isEmpty() && caisse == null) {
            // aucune trace de casino sur cette île, ni en mémoire ni donc en base : rien à effacer, rien à écrire
            return new Bilan(0, 0);
        }
        long solde = caisse == null ? 0 : caisse.solde();
        long reserve = caisse == null ? 0 : caisse.reserve();
        if (reserve > 0) {
            this.journal.accept("île " + ile + " supprimée alors que sa caisse tenait encore " + Prix.ecrire(reserve) + " de réserve pour des"
                    + " parties en cours : elle est comptée avec le reste de la caisse (" + Prix.ecrire(solde) + "), " + (chef != null
                    ? "rendue au chef " + chef : "sans chef à qui la rendre"));
        }
        Operation suppression = new Operation.IleSupprimee(ile);
        if (solde > 0 && chef != null) {
            GainsDus.GainDu du = this.gains.creer(chef, solde, raison, null, List.of(
                    new Operation.MouvementCaisse(Identifiants.prochain(), ile, chef, -solde, 0, raison, this.horloge.getAsLong(),
                            chef),
                    suppression));
            this.gains.solder(du.id(), verse -> { });
            return new Bilan(machines.size(), solde);
        }
        if (solde > 0) {
            this.journal.accept("île " + ile + " supprimée sans chef, sa caisse de " + Prix.ecrire(solde) + " n'a personne à qui revenir");
            this.ecrivain.ajouter(List.of(
                    new Operation.MouvementCaisse(Identifiants.prochain(), ile, null, -solde, 0, raison, this.horloge.getAsLong()),
                    suppression), null);
        } else {
            this.ecrivain.ajouter(suppression);
        }
        return new Bilan(machines.size(), 0);
    }
}
