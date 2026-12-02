package org.Cry_Legende.sHCasino.machines;

import org.Cry_Legende.sHCasino.FilPrincipal;
import org.Cry_Legende.sHCasino.donnees.Operation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;
import java.util.UUID;

/**
 * Une machine à sous ou une roulette posée : son bloc, son modèle, son jeu, son île et ses réglages. Le numéro, le bloc, le
 * modèle, le jeu, l'île et la date de pose ne changent jamais. Les réglages ne changent que sur le fil du serveur ; les fils
 * des régions ne lisent que {@link #occupee()}, {@link #ouverte()} et {@link #retiree()}, qui sont faits pour ça.
 */
public final class Machine {

    /** Le plus gros gain de la machine : son montant en centièmes, qui l'a gagné et quand (millisecondes). */
    public record RecordGain(long gain, UUID joueur, Long date) {

        /** Aucun gain encore. */
        public static final RecordGain AUCUN = new RecordGain(0, null, null);
    }

    private final long id;
    private final CleBloc bloc;
    private final String modele;
    private final UUID ile;
    private final long pose;
    private final String jeu;

    private volatile boolean ouverte;
    private long mise;
    private String profil;
    private String nom;
    private List<Long> mises;
    /** Les réglages sans colonne à eux (« caisse » → « non »), dans l'ordre de leur pose ; fil du serveur. */
    private Map<String, String> options = Map.of();
    private RecordGain record;
    private volatile boolean occupee;
    /** Lu et écrit sous {@code synchronized (this)} seulement, avec l'ajout et le retrait du registre. */
    private boolean retiree;

    /** Une machine dont le jeu n'est pas connu ({@link #jeu()} null). */
    public Machine(long id, CleBloc bloc, String modele, UUID ile, boolean ouverte, long mise, String profil, String nom,
                   RecordGain record, long pose) {
        this(id, bloc, modele, ile, ouverte, mise, profil, nom, record, pose, null);
    }

    /**
     * @param nom null quand la machine n'a pas de nom
     * @param jeu le jeu de son modèle quand la machine est posée ou chargée (modeles.yml à ce moment-là), null s'il n'est pas connu
     * @throws NullPointerException     quand le bloc, le modèle, l'île, le profil ou le record manque
     * @throws IllegalArgumentException quand la mise n'est pas positive
     */
    public Machine(long id, CleBloc bloc, String modele, UUID ile, boolean ouverte, long mise, String profil, String nom,
                   RecordGain record, long pose, String jeu) {
        this(id, bloc, modele, ile, ouverte, mise, profil, nom, record, pose, jeu, List.of());
    }

    /**
     * @param mises les mises que le propriétaire autorise (Pile ou Face), en centimes ; vide = toutes celles du jeu ; copiées,
     *              rangées, sans doublon ni valeur qui n'est pas positive
     */
    public Machine(long id, CleBloc bloc, String modele, UUID ile, boolean ouverte, long mise, String profil, String nom,
                   RecordGain record, long pose, String jeu, List<Long> mises) {
        this.id = id;
        this.bloc = Objects.requireNonNull(bloc, "bloc");
        this.modele = Objects.requireNonNull(modele, "modele");
        this.ile = Objects.requireNonNull(ile, "ile");
        this.ouverte = ouverte;
        this.mise = positive(mise);
        this.profil = Objects.requireNonNull(profil, "profil");
        this.nom = nom;
        this.record = Objects.requireNonNull(record, "record");
        this.pose = pose;
        this.jeu = jeu;
        this.mises = propres(mises);
    }

    /** La machine d'une ligne de la base, sans son jeu ; voir {@link #depuis(Operation.MachineEcrite, String)}. */
    public static Machine depuis(Operation.MachineEcrite lue) {
        return depuis(lue, null);
    }

    /**
     * La machine d'une ligne de la base, avec le jeu que son modèle a dans modeles.yml au chargement (null quand le modèle n'y
     * est plus) : la base ne garde pas le jeu. Refusée quand la ligne n'a pas d'île ou n'est pas valable.
     */
    public static Machine depuis(Operation.MachineEcrite lue, String jeu) {
        if (lue.ile() == null) {
            throw new IllegalArgumentException("la machine " + lue.id() + " n'est sur aucune île");
        }
        RecordGain record = lue.recordGain() > 0 ? new RecordGain(lue.recordGain(), lue.recordJoueur(), lue.recordDate()) : RecordGain.AUCUN;
        Machine machine = new Machine(lue.id(), new CleBloc(lue.monde(), lue.x(), lue.y(), lue.z()), lue.modele(), lue.ile(),
                lue.ouverte(), lue.mise(), lue.profil(), lue.nom(), record, lue.pose(), jeu, misesLues(lue.mises()));
        machine.options = optionsLues(lue.options());
        return machine;
    }

    /** Les options écrites « clé=valeur;clé=valeur » ; ce qui ne se lit pas est laissé de côté, jamais la machine. */
    static Map<String, String> optionsLues(String ecrit) {
        if (ecrit == null || ecrit.isBlank()) {
            return Map.of();
        }
        Map<String, String> lues = new LinkedHashMap<>();
        for (String morceau : ecrit.split(";")) {
            int egal = morceau.indexOf('=');
            if (egal > 0 && egal < morceau.length() - 1) {
                lues.put(morceau.substring(0, egal).trim(), morceau.substring(egal + 1).trim());
            }
        }
        return Collections.unmodifiableMap(lues);
    }

    /** Les options écrites comme la base les garde ; null sans option. */
    static String optionsEcrites(Map<String, String> options) {
        if (options.isEmpty()) {
            return null;
        }
        StringJoiner texte = new StringJoiner(";");
        options.forEach((cle, valeur) -> texte.add(cle + "=" + valeur));
        return texte.toString();
    }

    /** La valeur de cette option ; null quand la machine ne l'a pas. */
    public String option(String cle) {
        return this.options.get(cle);
    }

    /** Pose (ou retire, avec null) une option ; fil du serveur, comme les autres réglages. */
    public void option(String cle, String valeur) {
        Map<String, String> suite = new LinkedHashMap<>(this.options);
        if (valeur == null) {
            suite.remove(cle);
        } else {
            suite.put(cle, valeur);
        }
        this.options = Collections.unmodifiableMap(suite);
    }

    /** Les mises écrites « 100000,500000 » ; ce qui ne se lit pas est laissé de côté, jamais la machine. */
    private static List<Long> misesLues(String ecrit) {
        if (ecrit == null || ecrit.isBlank()) {
            return List.of();
        }
        List<Long> lues = new ArrayList<>();
        for (String morceau : ecrit.split(",")) {
            try {
                lues.add(Long.parseLong(morceau.trim()));
            } catch (NumberFormatException illisible) {
                // une mise qui ne se lit pas est ignorée
            }
        }
        return propres(lues);
    }

    private static List<Long> propres(List<Long> mises) {
        return mises.stream().filter(m -> m != null && m > 0).distinct().sorted().toList();
    }

    /** L'état de la machine tel qu'il s'écrit en base ; à prendre sur le fil du serveur, d'où partent les écritures. */
    public Operation.MachineEcrite instantane(String serveur) {
        return new Operation.MachineEcrite(this.id, serveur, this.bloc.monde(), this.bloc.x(), this.bloc.y(), this.bloc.z(),
                this.modele, this.ile, this.ouverte, this.mise, this.profil, this.nom, this.record.gain(), this.record.joueur(),
                this.record.date(), this.pose, this.mises.isEmpty() ? null
                : String.join(",", this.mises.stream().map(String::valueOf).toList()), optionsEcrites(this.options));
    }

    public long id() {
        return this.id;
    }

    public CleBloc bloc() {
        return this.bloc;
    }

    public String modele() {
        return this.modele;
    }

    public UUID ile() {
        return this.ile;
    }

    /** Date de pose, en millisecondes. */
    public long pose() {
        return this.pose;
    }

    /**
     * Le jeu de son modèle quand la machine a été posée ou chargée (modeles.yml à ce moment-là) ; null quand il n'est pas
     * connu. Ne change jamais : un modèle retiré ou renommé ensuite ne change pas le jeu qui doit la retirer.
     */
    public String jeu() {
        return this.jeu;
    }

    /** Vrai quand la machine est ouverte aux visiteurs ; se lit sur n'importe quel fil. */
    public boolean ouverte() {
        return this.ouverte;
    }

    /** Mise de la machine, en centièmes. */
    public long mise() {
        return this.mise;
    }

    public String profil() {
        return this.profil;
    }

    /** Le nom donné par le propriétaire, ou null. */
    public String nom() {
        return this.nom;
    }

    public RecordGain record() {
        return this.record;
    }

    /** Les mises que le propriétaire autorise (Pile ou Face), en centimes, de la plus petite à la plus grande ; vide = toutes celles du jeu. */
    public List<Long> mises() {
        return this.mises;
    }

    public void mises(List<Long> mises) {
        FilPrincipal.verifier("réglage d'une machine");
        this.mises = propres(mises);
    }

    /** Vrai pendant qu'une partie tourne sur la machine ; se lit sur n'importe quel fil. */
    public boolean occupee() {
        return this.occupee;
    }

    /** Vrai une fois la machine retirée du registre ; elle n'y revient jamais. */
    public synchronized boolean retiree() {
        return this.retiree;
    }

    public void ouverte(boolean ouverte) {
        FilPrincipal.verifier("réglage d'une machine");
        this.ouverte = ouverte;
    }

    public void mise(long mise) {
        FilPrincipal.verifier("réglage d'une machine");
        this.mise = positive(mise);
    }

    public void profil(String profil) {
        FilPrincipal.verifier("réglage d'une machine");
        this.profil = Objects.requireNonNull(profil, "profil");
    }

    public void nom(String nom) {
        FilPrincipal.verifier("réglage d'une machine");
        this.nom = nom;
    }

    public void record(RecordGain record) {
        FilPrincipal.verifier("réglage d'une machine");
        this.record = Objects.requireNonNull(record, "record");
    }

    public void occupee(boolean occupee) {
        FilPrincipal.verifier("réglage d'une machine");
        this.occupee = occupee;
    }

    /** Pour {@link Registre} seul : la machine ne peut plus y entrer. */
    synchronized void marquerRetiree() {
        this.retiree = true;
    }

    private static long positive(long mise) {
        if (mise <= 0) {
            throw new IllegalArgumentException("la mise d'une machine doit être positive (" + mise + ")");
        }
        return mise;
    }
}
