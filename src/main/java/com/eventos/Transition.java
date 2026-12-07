package com.eventos;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * Transición antes del TP (estilo "manzana"): beacon + manzana dorada que crece frente a la cara +
 * partículas verdes/amarillas, y al final explota y se hace el tp. Dura 2 segundos (40 ticks).
 * Ajusta las constantes de abajo para cambiar duración/tamaño.
 */
public class Transition {
    public static final int TOTAL_TICKS = 40;   // duración total (20 ticks = 1 s)
    public static final int BURST_TICK = 28;    // cuándo explota la manzana
    public static final float START_SCALE = 0.2F;
    public static final float MAX_SCALE = 1.1F;

    private static final DustParticleOptions GREEN = new DustParticleOptions(new Vector3f(0.35F, 0.85F, 0.10F), 3.0F);
    private static final DustParticleOptions YELLOW = new DustParticleOptions(new Vector3f(0.85F, 0.85F, 0.05F), 3.0F);

    private static class Entry {
        final UUID id;
        final BlockPos dest;
        final String type;
        int tick = 0;
        Display.ItemDisplay disp;

        Entry(UUID id, BlockPos dest, String type) {
            this.id = id;
            this.dest = dest;
            this.type = type;
        }
    }

    private static final List<Entry> ENTRIES = new ArrayList<>();

    public static void begin(ServerPlayer p, BlockPos dest, String type) {
        ENTRIES.add(new Entry(p.getUUID(), dest, type));
    }

    public static void cancelAll(MinecraftServer server) {
        for (Entry e : ENTRIES) cleanup(server, e);
        ENTRIES.clear();
    }

    public static void tick(MinecraftServer server) {
        if (ENTRIES.isEmpty()) return;
        EventData data = EventData.get(server);

        Iterator<Entry> it = ENTRIES.iterator();
        while (it.hasNext()) {
            Entry e = it.next();
            ServerPlayer p = server.getPlayerList().getPlayer(e.id);
            if (p == null || !data.isActive() || !data.type.equals(e.type)) {
                cleanup(server, e);
                it.remove();
                continue;
            }

            e.tick++;
            ServerLevel lvl = p.serverLevel();

            if (e.tick == 1) {
                startFx(p, lvl, e);
            } else if (e.tick < BURST_TICK) {
                ambientFx(p, lvl);
                if (e.tick == 3 && e.disp != null) applyData(e.disp, MAX_SCALE, BURST_TICK - 4, false);
            } else if (e.tick == BURST_TICK) {
                burstFx(p, lvl);
                if (e.disp != null) applyData(e.disp, 0.05F, TOTAL_TICKS - BURST_TICK, false);
            }

            if (e.tick >= TOTAL_TICKS) {
                finish(server, data, p, e);
                it.remove();
            }
        }
    }

    // ------------------------------------------------------------------ efectos
    private static void startFx(ServerPlayer p, ServerLevel lvl, Entry e) {
        // Congelar e invulnerabilizar durante la animación
        p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, TOTAL_TICKS + 10, 255, false, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.JUMP, TOTAL_TICKS + 10, 128, false, false, false));
        p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, TOTAL_TICKS + 10, 10, false, false, false));

        // Sonido de beacon
        lvl.playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.0F);

        // Título
        String name = e.type.equals("UHC") ? "UHC" : "LIFESTEAL";
        p.connection.send(new ClientboundSetTitlesAnimationPacket(5, 30, 10));
        p.connection.send(new ClientboundSetTitleTextPacket(Component.literal("§a§l¡EVENTO " + name + "!")));
        p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal("§eEvento encontrado")));

        // Manzana dorada frente a la cara
        Vec3 pos = p.getEyePosition().add(p.getLookAngle().scale(1.3));
        Display.ItemDisplay d = EntityType.ITEM_DISPLAY.create(lvl);
        if (d != null) {
            d.setPos(pos.x, pos.y, pos.z);
            applyData(d, START_SCALE, 0, true);
            lvl.addFreshEntity(d);
            e.disp = d;
        }
        ambientFx(p, lvl);
    }

    private static void ambientFx(ServerPlayer p, ServerLevel lvl) {
        Vec3 c = p.getEyePosition().add(p.getLookAngle().scale(1.0));
        lvl.sendParticles(ParticleTypes.HAPPY_VILLAGER, c.x, c.y, c.z, 4, 0.9, 0.6, 0.9, 0.0);
        lvl.sendParticles(GREEN, c.x, c.y, c.z, 3, 0.8, 0.5, 0.8, 0.0);
        lvl.sendParticles(YELLOW, c.x, c.y, c.z, 2, 0.8, 0.5, 0.8, 0.0);
    }

    private static void burstFx(ServerPlayer p, ServerLevel lvl) {
        Vec3 c = p.getEyePosition().add(p.getLookAngle().scale(1.0));
        lvl.sendParticles(GREEN, c.x, c.y, c.z, 50, 1.0, 0.8, 1.0, 0.05);
        lvl.sendParticles(YELLOW, c.x, c.y, c.z, 50, 1.0, 0.8, 1.0, 0.05);
        lvl.sendParticles(ParticleTypes.HAPPY_VILLAGER, c.x, c.y, c.z, 30, 1.2, 0.9, 1.2, 0.0);
    }

    // ------------------------------------------------------------------ final
    private static void finish(MinecraftServer server, EventData data, ServerPlayer p, Entry e) {
        cleanup(server, e);
        if (p.isSpectator()) return;

        // Foto del jugador JUSTO antes del kit/tp
        data.players.put(p.getUUID(), EventData.Snapshot.capture(p));
        data.setDirty();

        ServerLevel overworld = server.overworld();
        EventManager.enter(p, overworld, e.dest, e.type.equals("UHC"));

        // Llegada: sonido + chispas en el destino
        overworld.playSound(null, e.dest, SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1.0F, 1.0F);
        overworld.sendParticles(GREEN, e.dest.getX() + 0.5, e.dest.getY() + 1.0, e.dest.getZ() + 0.5, 25, 0.6, 0.8, 0.6, 0.05);
        overworld.sendParticles(ParticleTypes.HAPPY_VILLAGER, e.dest.getX() + 0.5, e.dest.getY() + 1.0, e.dest.getZ() + 0.5, 20, 0.8, 1.0, 0.8, 0.0);
    }

    private static void cleanup(MinecraftServer server, Entry e) {
        if (e.disp != null) {
            e.disp.discard();
            e.disp = null;
        }
        ServerPlayer p = server.getPlayerList().getPlayer(e.id);
        if (p != null) {
            p.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            p.removeEffect(MobEffects.JUMP);
            p.removeEffect(MobEffects.DAMAGE_RESISTANCE);
        }
    }

    // ------------------------------------------------------------------ item_display por NBT (igual que /data merge)
    private static void applyData(Display.ItemDisplay d, float scale, int duration, boolean first) {
        CompoundTag t = new CompoundTag();
        d.saveWithoutId(t);
        if (first) {
            CompoundTag item = new CompoundTag();
            item.putString("id", "minecraft:golden_apple");
            item.putByte("Count", (byte) 1);
            t.put("item", item);
            t.putString("billboard", "center");
        }
        CompoundTag tr = new CompoundTag();
        tr.put("translation", floats(0, 0, 0));
        tr.put("scale", floats(scale, scale, scale));
        tr.put("left_rotation", floats(0, 0, 0, 1));
        tr.put("right_rotation", floats(0, 0, 0, 1));
        t.put("transformation", tr);
        t.putInt("interpolation_duration", duration);
        t.putInt("start_interpolation", 0);
        d.load(t);
    }

    private static ListTag floats(float... v) {
        ListTag l = new ListTag();
        for (float f : v) l.add(FloatTag.valueOf(f));
        return l;
    }
}
