package com.eventos;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.UUID;

/** Corazones extra de Lifesteal: modificador permanente de vida máxima (se guarda con el jugador). */
public class Hearts {
    public static final UUID HEART_ID = UUID.fromString("5c1d2e3a-7b4f-4c6a-9d8e-1f2a3b4c5d6e");

    public static void addHeart(ServerPlayer p) {
        AttributeInstance inst = p.getAttribute(Attributes.MAX_HEALTH);
        if (inst == null) return;
        AttributeModifier old = inst.getModifier(HEART_ID);
        double amount = (old == null ? 0.0 : old.getAmount()) + 2.0; // 2 de vida = 1 corazón
        inst.removeModifier(HEART_ID);
        inst.addPermanentModifier(new AttributeModifier(HEART_ID, "eventosmod_lifesteal_hearts",
                amount, AttributeModifier.Operation.ADDITION));
        p.setHealth(Math.min(p.getMaxHealth(), p.getHealth() + 2.0F));
    }

    public static double getBonus(ServerPlayer p) {
        AttributeInstance inst = p.getAttribute(Attributes.MAX_HEALTH);
        if (inst == null) return 0;
        AttributeModifier m = inst.getModifier(HEART_ID);
        return m == null ? 0 : m.getAmount();
    }

    public static void setBonus(ServerPlayer p, double amount) {
        AttributeInstance inst = p.getAttribute(Attributes.MAX_HEALTH);
        if (inst == null) return;
        inst.removeModifier(HEART_ID);
        if (amount > 0) {
            inst.addPermanentModifier(new AttributeModifier(HEART_ID, "eventosmod_lifesteal_hearts",
                    amount, AttributeModifier.Operation.ADDITION));
        }
    }
}
