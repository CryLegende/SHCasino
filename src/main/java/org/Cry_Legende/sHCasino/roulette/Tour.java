package org.Cry_Legende.sHCasino.roulette;

import org.Cry_Legende.sHCasino.jeux.roulette.Manche;
import org.Cry_Legende.sHCasino.jeux.roulette.ProfilRoulette;
import org.Cry_Legende.sHCasino.jeux.roulette.TypeMise;
import org.Cry_Legende.sHCasino.machines.Machine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * La manche d'une table de roulette : où elle en est, son décompte, ses jetons, ce que la caisse tient pour elle et les
 * derniers numéros sortis. Lue par les menus et le rendu, changée seulement par {@link ToursRoulette}, sur le fil du
 * serveur.
 *
 * <ul>
 *   <li>{@link Phase#ATTENTE} : la table est au repos, le premier jeton ouvre une manche ;</li>
 *   <li>{@link Phase#MISES} : le décompte tourne, les joueurs posent et reprennent leurs jetons ;</li>
 *   <li>{@link Phase#TIRAGE} : « Rien ne va plus », le numéro est tiré et la manche réglée, la bille roule ;</li>
 *   <li>{@link Phase#RESULTAT} : la bille est tombée, le numéro se montre, les gains sont versés.</li>
 * </ul>
 */
public final class Tour {

    public enum Phase { ATTENTE, MISES, TIRAGE, RESULTAT }

    private final Machine table;
    private Phase phase = Phase.ATTENTE;
    private int secondesRestantes;
    private ToursRoulette.Ouverture ouverture;
    private Manche manche;
    private long reserve;
    /** Les jetons tenus (numéros de gains dus) de chaque joueur, dans l'ordre de son premier jeton, le dernier posé à la fin. */
    private final Map<UUID, List<Long>> tenus = new LinkedHashMap<>();
    /** Le gain dû de chaque gagnant, né au règlement et payé à la fin de la bille. */
    private final Map<UUID, Long> aVerser = new LinkedHashMap<>();
    private ToursRoulette.Reglement reglement;
    private final ArrayDeque<String> derniers = new ArrayDeque<>();
    /** Change à chaque manche ouverte ou finie : une étape planifiée pour une autre manche ne fait plus rien. */
    private int numero;
    /** La table est retirée pendant la bille : le tour s'oublie quand la manche se termine. */
    private boolean retiree;

    Tour(Machine table) {
        this.table = table;
    }

    public Machine table() {
        return this.table;
    }

    public Phase phase() {
        return this.phase;
    }

    /** MISES : les secondes avant « Rien ne va plus » ; 0 sinon. */
    public int secondesRestantes() {
        return this.phase == Phase.MISES ? this.secondesRestantes : 0;
    }

    /** Le décompte entier que la manche a pris à son premier jeton, en secondes ; 0 au repos. */
    public int decompteTotal() {
        return this.ouverture == null ? 0 : this.ouverture.regles().decompteSecondes();
    }

    /** Le profil de la manche, pris à son premier jeton ; null au repos. */
    public ProfilRoulette profil() {
        return this.ouverture == null ? null : this.ouverture.profil();
    }

    /** La valeur d'un jeton de la manche, prise à son premier jeton, en centimes ; 0 au repos. */
    public long jeton() {
        return this.ouverture == null ? 0 : this.ouverture.jeton();
    }

    /** Les mises de la manche, en lecture seule (seul {@link ToursRoulette} les change) ; null au repos. */
    public Manche.Lecture manche() {
        return this.manche == null ? null : this.manche.lecture();
    }

    /** Ce que la caisse tient pour cette manche : le pire numéro pendant les mises, 0 sinon. */
    public long reserve() {
        return this.reserve;
    }

    /** Tous les jetons du joueur sur la manche. */
    public int jetons(UUID joueur) {
        return this.manche == null ? 0 : this.manche.jetons(joueur);
    }

    /** Les jetons du joueur sur ce type de mise ; 0 pour un type que le profil de la manche n'a pas. */
    public int jetons(UUID joueur, String typeId) {
        return this.manche == null || !aLeType(typeId) ? 0 : this.manche.jetons(joueur, typeId);
    }

    /** Les joueurs qui ont au moins un jeton, dans l'ordre de leur premier jeton. */
    public List<UUID> joueurs() {
        return this.manche == null ? List.of() : List.copyOf(this.manche.mises().keySet());
    }

    /** Le nombre de jetons de la manche, tous joueurs ensemble. */
    public long totalJetons() {
        return this.manche == null ? 0 : this.manche.totalMises() / this.manche.jeton();
    }

    /** TIRAGE et RESULTAT : le numéro tiré et la manche réglée ; null sinon. */
    public ToursRoulette.Reglement reglement() {
        return this.reglement;
    }

    /** Les ticks de « Rien ne va plus » à la bille tombée (pris à l'ouverture de la manche) ; 0 au repos. */
    public int dureeTirageTicks() {
        return this.ouverture == null ? 0 : this.ouverture.dureeTirageTicks();
    }

    /** Les derniers numéros sortis sur cette table, le plus récent d'abord, {@link ToursRoulette#DERNIERS} au plus (mémoire seulement). */
    public List<String> derniers() {
        return List.copyOf(this.derniers);
    }

    // --- changé par ToursRoulette seulement ---------------------------------------------------------------------------

    ToursRoulette.Ouverture ouverture() {
        return this.ouverture;
    }

    /** Les mises de la manche, à changer ; null au repos. */
    Manche mancheEnCours() {
        return this.manche;
    }

    int numero() {
        return this.numero;
    }

    boolean retiree() {
        return this.retiree;
    }

    void marquerRetiree() {
        this.retiree = true;
    }

    /** Vrai quand le profil de la manche propose ce type de mise. */
    boolean aLeType(String typeId) {
        return aLeType(profil(), typeId);
    }

    static boolean aLeType(ProfilRoulette profil, String typeId) {
        if (profil == null || typeId == null) {
            return false;
        }
        for (TypeMise type : profil.types()) {
            if (type.id().equals(typeId)) {
                return true;
            }
        }
        return false;
    }

    /** Le premier jeton : la manche et ce qu'elle garde jusqu'au bout deviennent les siens, le décompte part. */
    void ouvrir(Manche manche, ToursRoulette.Ouverture ouverture) {
        this.manche = manche;
        this.ouverture = ouverture;
        this.phase = Phase.MISES;
        this.secondesRestantes = ouverture.regles().decompteSecondes();
        this.numero++;
    }

    void tenir(UUID joueur, long id, long reserveEnPlus) {
        this.tenus.computeIfAbsent(joueur, j -> new ArrayList<>()).add(id);
        this.reserve += reserveEnPlus;
    }

    /** Retire le dernier jeton tenu du joueur et rend son numéro ; null s'il n'en a pas. */
    Long reprendre(UUID joueur) {
        List<Long> siens = this.tenus.get(joueur);
        if (siens == null || siens.isEmpty()) {
            return null;
        }
        Long id = siens.remove(siens.size() - 1);
        if (siens.isEmpty()) {
            this.tenus.remove(joueur);
        }
        return id;
    }

    /** Une copie des jetons tenus, par joueur dans l'ordre de leur premier jeton. */
    Map<UUID, List<Long>> tenus() {
        Map<UUID, List<Long>> copie = new LinkedHashMap<>();
        this.tenus.forEach((joueur, ids) -> copie.put(joueur, List.copyOf(ids)));
        return copie;
    }

    void reserve(long reserve) {
        this.reserve = reserve;
    }

    int decompter() {
        return --this.secondesRestantes;
    }

    /** « Rien ne va plus » : la manche est réglée, ses jetons ne sont plus tenus, ses gains attendent la bille. */
    void regler(ToursRoulette.Reglement reglement, Map<UUID, Long> aVerser) {
        this.reglement = reglement;
        this.tenus.clear();
        this.aVerser.clear();
        this.aVerser.putAll(aVerser);
        this.reserve = 0;
        this.secondesRestantes = 0;
        this.phase = Phase.TIRAGE;
    }

    Map<UUID, Long> aVerser() {
        return new LinkedHashMap<>(this.aVerser);
    }

    /** La bille est tombée : le numéro rejoint les derniers sortis. */
    void montrer(String numero) {
        this.phase = Phase.RESULTAT;
        this.derniers.addFirst(numero);
        while (this.derniers.size() > ToursRoulette.DERNIERS) {
            this.derniers.removeLast();
        }
    }

    /** Retour au repos : la manche, son profil et son règlement s'oublient ; les derniers numéros restent. */
    void reposer() {
        this.phase = Phase.ATTENTE;
        this.manche = null;
        this.ouverture = null;
        this.reglement = null;
        this.tenus.clear();
        this.aVerser.clear();
        this.reserve = 0;
        this.secondesRestantes = 0;
    }

    /** Une manche finie avant son terme (dernier jeton repris, annulée) : ce qui était planifié pour elle ne fait plus rien. */
    void oublierLaManche() {
        reposer();
        this.numero++;
    }
}
