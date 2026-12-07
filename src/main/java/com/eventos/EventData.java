package com.eventos;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Estado del evento guardado en disco (sobrevive a reinicios/crasheos del server). */
public class EventData extends SavedData {
    private static final String NAME = "eventosmod_data";

    /** "" = ningún evento, "UHC" o "LIFESTEAL" */
    public String type = "";
    public boolean prevRegen = true;
    /** Borde del mundo anterior al evento (se restaura al terminar) */
    public boolean hasPrevBorder = false;
    public double prevBorderSize, prevBorderX, prevBorderZ;
    public final Map<UUID, Snapshot> players = new LinkedHashMap<>();

    public boolean isActive() {
        return !type.isEmpty();
    }

    public static EventData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(EventData::load, EventData::new, NAME);
    }

    public static EventData load(CompoundTag tag) {
        EventData d = new EventData();
        d.type = tag.getString("type");
        d.prevRegen = !tag.contains("prevRegen") || tag.getBoolean("prevRegen");
        d.hasPrevBorder = tag.getBoolean("hasPrevBorder");
        d.prevBorderSize = tag.getDouble("prevBorderSize");
        d.prevBorderX = tag.getDouble("prevBorderX");
        d.prevBorderZ = tag.getDouble("prevBorderZ");
        ListTag list = tag.getList("players", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag t = list.getCompound(i);
            d.players.put(t.getUUID("uuid"), Snapshot.load(t));
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putString("type", type);
        tag.putBoolean("prevRegen", prevRegen);
        tag.putBoolean("hasPrevBorder", hasPrevBorder);
        tag.putDouble("prevBorderSize", prevBorderSize);
        tag.putDouble("prevBorderX", prevBorderX);
        tag.putDouble("prevBorderZ", prevBorderZ);
        ListTag list = new ListTag();
        for (Map.Entry<UUID, Snapshot> e : players.entrySet()) {
            list.add(e.getValue().save(e.getKey()));
        }
        tag.put("players", list);
        return tag;
    }

    /** Foto del jugador antes del evento + progreso dentro del evento. */
    public static class Snapshot {
        public String name = "";
        public ListTag inv = new ListTag();
        public int xpLevel, xpTotal;
        public float xpProgress;
        public float health;
        public int food;
        public float sat;
        public double x, y, z;
        public float yRot, xRot;
        public String dim = "minecraft:overworld";
        public int gameMode;
        public int kills;
        public boolean alive = true;
        /** true = el evento ya terminó y falta restaurarlo (estaba desconectado) */
        public boolean pending = false;

        public static Snapshot capture(ServerPlayer p) {
            Snapshot s = new Snapshot();
            s.name = p.getGameProfile().getName();
            p.getInventory().save(s.inv);
            s.xpLevel = p.experienceLevel;
            s.xpTotal = p.totalExperience;
            s.xpProgress = p.experienceProgress;
            s.health = p.getHealth();
            s.food = p.getFoodData().getFoodLevel();
            s.sat = p.getFoodData().getSaturationLevel();
            s.x = p.getX();
            s.y = p.getY();
            s.z = p.getZ();
            s.yRot = p.getYRot();
            s.xRot = p.getXRot();
            s.dim = p.level().dimension().location().toString();
            s.gameMode = p.gameMode.getGameModeForPlayer().getId();
            return s;
        }

        public CompoundTag save(UUID id) {
            CompoundTag t = new CompoundTag();
            t.putUUID("uuid", id);
            t.putString("name", name);
            t.put("inv", inv);
            t.putInt("xpLevel", xpLevel);
            t.putInt("xpTotal", xpTotal);
            t.putFloat("xpProgress", xpProgress);
            t.putFloat("health", health);
            t.putInt("food", food);
            t.putFloat("sat", sat);
            t.putDouble("x", x);
            t.putDouble("y", y);
            t.putDouble("z", z);
            t.putFloat("yRot", yRot);
            t.putFloat("xRot", xRot);
            t.putString("dim", dim);
            t.putInt("gameMode", gameMode);
            t.putInt("kills", kills);
            t.putBoolean("alive", alive);
            t.putBoolean("pending", pending);
            return t;
        }

        public static Snapshot load(CompoundTag t) {
            Snapshot s = new Snapshot();
            s.name = t.getString("name");
            s.inv = t.getList("inv", Tag.TAG_COMPOUND);
            s.xpLevel = t.getInt("xpLevel");
            s.xpTotal = t.getInt("xpTotal");
            s.xpProgress = t.getFloat("xpProgress");
            s.health = t.getFloat("health");
            s.food = t.getInt("food");
            s.sat = t.getFloat("sat");
            s.x = t.getDouble("x");
            s.y = t.getDouble("y");
            s.z = t.getDouble("z");
            s.yRot = t.getFloat("yRot");
            s.xRot = t.getFloat("xRot");
            s.dim = t.getString("dim");
            s.gameMode = t.getInt("gameMode");
            s.kills = t.getInt("kills");
            s.alive = t.getBoolean("alive");
            s.pending = t.getBoolean("pending");
            return s;
        }
    }
}
