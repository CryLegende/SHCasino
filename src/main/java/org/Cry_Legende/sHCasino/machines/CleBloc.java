package org.Cry_Legende.sHCasino.machines;

import org.bukkit.Location;

/** Position d'un bloc : monde et coordonnées entières. */
public record CleBloc(String monde, int x, int y, int z) {

    /** Le bloc d'un lieu ; ne lit que ses coordonnées, sans danger sur le fil d'une région. */
    public static CleBloc de(Location lieu) {
        return new CleBloc(lieu.getWorld().getName(), lieu.getBlockX(), lieu.getBlockY(), lieu.getBlockZ());
    }

    public CleChunk chunk() {
        return new CleChunk(this.monde, this.x >> 4, this.z >> 4);
    }
}
