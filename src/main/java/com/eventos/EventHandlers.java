package com.eventos;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.server.ServerLifecycleHooks;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = EventosMod.MODID)
public class EventHandlers {

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        EventCommand.register(e.getDispatcher());
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) Transition.tick(server);
    }

    /** El PvP del servidor queda "abierto" y lo controla este mod (solo dentro del evento). */
    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent e) {
        e.getServer().setPvpAllowed(true);
    }

    // ---------------------------------------------------------------- PvP solo en evento
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer victim)) return;
        if (!(e.getSource().getEntity() instanceof ServerPlayer attacker)) return;
        if (attacker == victim) return;

        MinecraftServer server = victim.getServer();
        if (server == null) return;
        EventData data = EventData.get(server);

        boolean allowed = data.isActive() && isAlive(data, attacker) && isAlive(data, victim);
        if (!allowed) e.setCanceled(true);
    }

    private static boolean isAlive(EventData data, ServerPlayer p) {
        EventData.Snapshot s = data.players.get(p.getUUID());
        return s != null && !s.pending && s.alive;
    }

    // ---------------------------------------------------------------- Muerte = espectador (sin permakill)
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onDeath(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer victim)) return;
        MinecraftServer server = victim.getServer();
        if (server == null) return;
        EventData data = EventData.get(server);
        if (!data.isActive()) return;

        EventData.Snapshot vs = data.players.get(victim.getUUID());
        if (vs == null || vs.pending || !vs.alive) return;

        // Cancelamos la muerte real -> no hay baneo de Hardcore
        e.setCanceled(true);
        vs.alive = false;

        // Asesino (jugador directo o último que lo golpeó)
        ServerPlayer killer = null;
        if (e.getSource().getEntity() instanceof ServerPlayer sp && sp != victim) {
            killer = sp;
        } else {
            LivingEntity credit = victim.getKillCredit();
            if (credit instanceof ServerPlayer sp2 && sp2 != victim) killer = sp2;
        }

        server.getPlayerList().broadcastSystemMessage(e.getSource().getLocalizedDeathMessage(victim), false);

        if (killer != null) {
            EventData.Snapshot ks = data.players.get(killer.getUUID());
            if (ks != null && !ks.pending && ks.alive) {
                ks.kills++;
                if (data.type.equals("LIFESTEAL")) {
                    Hearts.addHeart(killer); // 1 kill = 1 corazón extra
                    killer.sendSystemMessage(Component.literal("§c+1 ❤ §7por eliminar a " + victim.getGameProfile().getName()));
                }
            }
        }

        // Limpiar y pasar a espectador
        victim.getInventory().clearContent();
        victim.removeAllEffects();
        victim.clearFire();
        victim.fallDistance = 0;
        victim.setHealth(victim.getMaxHealth());
        if (victim.getY() < victim.level().getMinBuildHeight()) {
            victim.teleportTo(victim.serverLevel(), victim.getX(), 100, victim.getZ(), victim.getYRot(), victim.getXRot());
        }
        victim.setGameMode(GameType.SPECTATOR);
        victim.sendSystemMessage(Component.literal("§cHas sido eliminado. §7Serás espectador hasta que termine el evento."));

        data.setDirty();
        EventManager.checkWinner(server, data);
    }

    // ---------------------------------------------------------------- Jugadores desconectados al terminar el evento
    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        MinecraftServer server = p.getServer();
        if (server == null) return;
        EventData data = EventData.get(server);
        EventData.Snapshot s = data.players.get(p.getUUID());
        if (s != null && s.pending) {
            EventManager.restore(p, s);
            data.players.remove(p.getUUID());
            data.setDirty();
        }
    }

    // ---------------------------------------------------------------- Mantener corazones extra al clonar jugador
    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone e) {
        if (!(e.getEntity() instanceof ServerPlayer np)) return;
        AttributeInstance old = e.getOriginal().getAttribute(Attributes.MAX_HEALTH);
        if (old == null) return;
        AttributeModifier m = old.getModifier(Hearts.HEART_ID);
        if (m != null) Hearts.setBonus(np, m.getAmount());
    }
}
