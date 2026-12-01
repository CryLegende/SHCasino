package org.Cry_Legende.sHCasino.machines;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Toutes les machines du serveur en mémoire, retrouvées par numéro, par bloc, par chunk et par île. Sûr depuis plusieurs
 * fils à la fois (les clics arrivent sur les fils des régions) : chaque index se modifie par une opération atomique sur sa
 * clé, et une machine retirée ne peut plus revenir dans un index. Ajouter et retirer se font sur le fil du serveur.
 *
 * <p>Les index ne se changent pas d'un seul coup : une lecture faite pendant un ajout ou un retrait peut voir la machine
 * dans l'un et pas encore dans l'autre, et les listes rendues ({@link #duChunk}, {@link #deLIle}, {@link #toutes}) sont des
 * copies de l'instant où elles ont été prises. Celui qui agit sur une machine depuis le fil du serveur, après avoir lu l'un
 * de ces index sur un autre fil, vérifie encore {@link Machine#retiree()} avant d'y toucher.
 */
public final class Registre {

    private final ConcurrentHashMap<Long, Machine> parId = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<CleBloc, Machine> parBloc = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<CleChunk, Set<Machine>> parChunk = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, Set<Machine>> parIle = new ConcurrentHashMap<>();

    /** Ajoute une machine ; refuse (rend false, rien n'est ajouté) si son bloc est déjà pris ou si elle a été retirée. */
    public boolean ajouter(Machine m) {
        synchronized (m) {
            if (m.retiree() || this.parBloc.putIfAbsent(m.bloc(), m) != null) {
                return false;
            }
            this.parId.put(m.id(), m);
            inserer(this.parChunk, m.bloc().chunk(), m);
            inserer(this.parIle, m.ile(), m);
            return true;
        }
    }

    /** Retire une machine de tous les index ; elle est marquée retirée et ne peut plus y revenir. */
    public void retirer(Machine m) {
        synchronized (m) {
            m.marquerRetiree();
            this.parId.remove(m.id(), m);
            this.parBloc.remove(m.bloc(), m);
            enlever(this.parChunk, m.bloc().chunk(), m);
            enlever(this.parIle, m.ile(), m);
        }
    }

    public Optional<Machine> a(CleBloc bloc) {
        return Optional.ofNullable(this.parBloc.get(bloc));
    }

    public Optional<Machine> parId(long id) {
        return Optional.ofNullable(this.parId.get(id));
    }

    public Collection<Machine> duChunk(CleChunk chunk) {
        Set<Machine> machines = this.parChunk.get(chunk);
        return machines == null ? List.of() : List.copyOf(machines);
    }

    public Collection<Machine> deLIle(UUID ile) {
        Set<Machine> machines = this.parIle.get(ile);
        return machines == null ? List.of() : List.copyOf(machines);
    }

    public Collection<Machine> toutes() {
        return List.copyOf(this.parId.values());
    }

    /** Nombre de machines ouvertes de cette île. */
    public int ouvertes(UUID ile) {
        int n = 0;
        for (Machine m : deLIle(ile)) {
            if (m.ouverte()) {
                n++;
            }
        }
        return n;
    }

    /** Ajoute les machines lues en base ; rend le nombre de celles qui sont restées (un bloc déjà pris en refuse une). */
    public int charger(Collection<Machine> machines) {
        int gardees = 0;
        for (Machine m : machines) {
            if (ajouter(m)) {
                gardees++;
            }
        }
        return gardees;
    }

    /** Ajout atomique : l'ensemble ne peut pas être enlevé de l'index entre sa lecture et l'ajout. */
    private static <K> void inserer(ConcurrentHashMap<K, Set<Machine>> index, K cle, Machine m) {
        index.compute(cle, (k, machines) -> {
            Set<Machine> ensemble = machines == null ? ConcurrentHashMap.newKeySet() : machines;
            ensemble.add(m);
            return ensemble;
        });
    }

    private static <K> void enlever(ConcurrentHashMap<K, Set<Machine>> index, K cle, Machine m) {
        index.computeIfPresent(cle, (k, machines) -> {
            machines.remove(m);
            return machines.isEmpty() ? null : machines;
        });
    }
}
