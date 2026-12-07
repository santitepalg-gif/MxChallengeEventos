package com.eventos;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetExperiencePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class EventManager {

    /** Borde fijo del evento: 5000 x 5000 bloques, centrado en 0,0 */
    public static final double BORDER_SIZE = 5000.0;
    public static final int DEFAULT_RADIUS = 2400; // dentro del borde (±2500)

    // ------------------------------------------------------------------ INICIAR
    /** @return mensaje de error o null si todo salió bien */
    public static String start(MinecraftServer server, boolean lifesteal, int radius) {
        EventData data = EventData.get(server);
        if (data.isActive()) return "Ya hay un evento activo (" + data.type + "). Usa /evento terminar.";

        List<ServerPlayer> targets = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!p.isSpectator()) targets.add(p); // los que están en espectador (admins mirando) no participan
        }
        if (targets.isEmpty()) return "No hay jugadores disponibles para el evento.";

        data.type = lifesteal ? "LIFESTEAL" : "UHC";
        GameRules.BooleanValue regen = server.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION);
        data.prevRegen = regen.get();
        if (!lifesteal) regen.set(false, server); // UHC: sin regeneración natural

        ServerLevel level = server.overworld();

        // Borde del evento (se guarda el anterior para restaurarlo al terminar)
        net.minecraft.world.level.border.WorldBorder wb = level.getWorldBorder();
        data.hasPrevBorder = true;
        data.prevBorderSize = wb.getSize();
        data.prevBorderX = wb.getCenterX();
        data.prevBorderZ = wb.getCenterZ();
        wb.setCenter(0, 0);
        wb.setSize(BORDER_SIZE);
        data.setDirty();

        List<BlockPos> used = new ArrayList<>();
        for (ServerPlayer p : targets) {
            BlockPos spot = findSpot(level, radius, used, p.getRandom());
            used.add(spot);
            // Animación (manzana + beacon). Al terminar llama a enter(): snapshot, kit y tp.
            Transition.begin(p, spot, data.type);
        }

        server.getPlayerList().broadcastSystemMessage(
                Component.literal("§6§l¡EVENTO " + data.type + " INICIADO! §e" + targets.size()
                        + " jugadores. §7Borde: 5000x5000. Si mueres pasas a espectador hasta que termine."), false);
        return null;
    }

    /** Se llama al terminar la transición: kit, estado limpio y tp aleatorio. */
    public static void enter(ServerPlayer p, ServerLevel level, BlockPos spot, boolean uhc) {
        p.stopRiding();
        Kit.give(p, uhc);
        p.removeAllEffects();
        p.clearFire();
        p.fallDistance = 0;
        p.setGameMode(GameType.SURVIVAL);
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20);
        p.getFoodData().setSaturation(20.0F);
        p.experienceLevel = 0;
        p.experienceProgress = 0;
        p.totalExperience = 0;
        p.connection.send(new ClientboundSetExperiencePacket(0, 0, 0));
        p.teleportTo(level, spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, p.getYRot(), p.getXRot());
        p.inventoryMenu.broadcastChanges();
    }

    // ------------------------------------------------------------------ TERMINAR
    public static String end(MinecraftServer server) {
        EventData data = EventData.get(server);
        if (!data.isActive()) return "No hay ningún evento activo.";

        String type = data.type;
        Transition.cancelAll(server); // por si terminan el evento durante la animación

        // Resumen de kills
        StringBuilder sb = new StringBuilder();
        for (EventData.Snapshot s : data.players.values()) {
            if (!s.pending && s.kills > 0) sb.append("§e").append(s.name).append("§7: ").append(s.kills).append("  ");
        }

        if (type.equals("UHC")) {
            server.getGameRules().getRule(GameRules.RULE_NATURAL_REGENERATION).set(data.prevRegen, server);
        }
        data.type = "";

        // Restaurar el borde anterior ANTES de devolver a los jugadores
        if (data.hasPrevBorder) {
            net.minecraft.world.level.border.WorldBorder wb = server.overworld().getWorldBorder();
            wb.setCenter(data.prevBorderX, data.prevBorderZ);
            wb.setSize(data.prevBorderSize);
            data.hasPrevBorder = false;
        }

        for (Map.Entry<UUID, EventData.Snapshot> e : new ArrayList<>(data.players.entrySet())) {
            EventData.Snapshot s = e.getValue();
            if (s.pending) continue; // ya estaba esperando de un evento anterior
            s.pending = true;
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p != null) {
                restore(p, s);
                data.players.remove(e.getKey());
            }
        }
        data.setDirty();

        server.getPlayerList().broadcastSystemMessage(
                Component.literal("§6§lEvento " + type + " terminado."
                        + (type.equals("LIFESTEAL") && sb.length() > 0 ? " §7Kills: " + sb : "")), false);
        return null;
    }

    // ------------------------------------------------------------------ RESTAURAR
    public static void restore(ServerPlayer p, EventData.Snapshot s) {
        MinecraftServer server = p.getServer();
        p.stopRiding();
        p.removeAllEffects();
        p.clearFire();
        p.fallDistance = 0;

        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(s.dim));
        ServerLevel lvl = server.getLevel(key);
        if (lvl == null) lvl = server.overworld();
        p.teleportTo(lvl, s.x, s.y, s.z, s.yRot, s.xRot);

        p.setGameMode(GameType.byId(s.gameMode));

        // Inventario original (Inventory.load vacía el actual y carga items + armadura + mano izquierda)
        p.getInventory().load(s.inv);
        p.inventoryMenu.broadcastChanges();
        p.containerMenu.broadcastChanges();

        p.experienceLevel = s.xpLevel;
        p.experienceProgress = s.xpProgress;
        p.totalExperience = s.xpTotal;
        p.connection.send(new ClientboundSetExperiencePacket(s.xpProgress, s.xpTotal, s.xpLevel));

        p.getFoodData().setFoodLevel(s.food);
        p.getFoodData().setSaturation(s.sat);
        // Los corazones extra ganados en Lifesteal se quedan (modificador permanente).
        // Quien murió sin matar nunca recibió corazones, así que conserva su vida base de antes.
        p.setHealth(Math.max(1.0F, Math.min(s.health, p.getMaxHealth())));

        p.sendSystemMessage(Component.literal("§aTu inventario y posición anteriores fueron restaurados."));
    }

    // ------------------------------------------------------------------ GANADOR
    public static void checkWinner(MinecraftServer server, EventData data) {
        int alive = 0;
        String last = "";
        for (EventData.Snapshot s : data.players.values()) {
            if (!s.pending && s.alive) {
                alive++;
                last = s.name;
            }
        }
        if (alive == 1) {
            server.getPlayerList().broadcastSystemMessage(
                    Component.literal("§6§l¡" + last + " es el último en pie! §7Usa /evento terminar cuando quieras cerrar el evento."), false);
        } else if (alive == 0) {
            server.getPlayerList().broadcastSystemMessage(
                    Component.literal("§6§lNadie sobrevivió. §7Usa /evento terminar."), false);
        }
    }

    // ------------------------------------------------------------------ TP ALEATORIO
    public static BlockPos findSpot(ServerLevel level, int radius, List<BlockPos> used, RandomSource rnd) {
        double cx = level.getWorldBorder().getCenterX();
        double cz = level.getWorldBorder().getCenterZ();
        int r = (int) Math.max(50, Math.min(radius, level.getWorldBorder().getSize() / 2.0 - 16));

        for (int attempt = 0; attempt < 60; attempt++) {
            int x = (int) cx + rnd.nextInt(2 * r + 1) - r;
            int z = (int) cz + rnd.nextInt(2 * r + 1) - r;
            level.getChunk(x >> 4, z >> 4); // fuerza carga del chunk

            BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
            if (top.getY() <= level.getMinBuildHeight() + 1) continue;
            BlockPos ground = top.below();
            BlockState bs = level.getBlockState(ground);
            if (!bs.getFluidState().isEmpty()) continue; // agua/lava
            if (bs.is(Blocks.MAGMA_BLOCK) || bs.is(Blocks.CACTUS) || bs.is(Blocks.FIRE)
                    || bs.is(Blocks.SOUL_FIRE) || bs.is(Blocks.SWEET_BERRY_BUSH) || bs.is(Blocks.POWDER_SNOW)) continue;
            if (!level.getWorldBorder().isWithinBounds(top)) continue;

            // separar jugadores (relaja la distancia si cuesta encontrar sitio)
            double minDist = attempt < 30 ? 60 : 0;
            boolean ok = true;
            for (BlockPos u : used) {
                if (Math.sqrt(u.distSqr(top)) < minDist) { ok = false; break; }
            }
            if (ok) return top;
        }
        return level.getSharedSpawnPos();
    }
}
