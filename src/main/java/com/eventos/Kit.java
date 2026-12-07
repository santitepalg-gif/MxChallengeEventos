package com.eventos;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Kit del evento (basado en la imagen). EDITA AQUÍ para ajustar items/cantidades/slots.
 * Slots: 0-8 = hotbar, 9-35 = inventario principal (9-17 fila de arriba).
 */
public class Kit {

    public static void give(ServerPlayer p, boolean uhc) {
        Inventory inv = p.getInventory();
        inv.clearContent();

        // Armadura de diamante completa
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND_HELMET));
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.DIAMOND_CHESTPLATE));
        p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.DIAMOND_LEGGINGS));
        p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.DIAMOND_BOOTS));

        // Solo UHC: escudo en la mano izquierda
        if (uhc) p.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));

        // Hotbar
        inv.setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        inv.setItem(1, new ItemStack(Items.BOW));
        inv.setItem(2, new ItemStack(Items.DIAMOND_AXE));
        inv.setItem(3, new ItemStack(Items.GOLDEN_APPLE, 12));
        inv.setItem(4, new ItemStack(Items.LAVA_BUCKET));
        inv.setItem(5, new ItemStack(Items.WATER_BUCKET));
        inv.setItem(6, new ItemStack(Items.COBBLESTONE, 64));
        inv.setItem(7, new ItemStack(Items.OAK_PLANKS, 64));
        inv.setItem(8, new ItemStack(Items.COBWEB, 8));

        // Inventario principal
        inv.setItem(9, new ItemStack(Items.ARROW, 15));
        inv.setItem(11, new ItemStack(Items.WATER_BUCKET));
        inv.setItem(13, new ItemStack(Items.DIAMOND_PICKAXE));
        inv.setItem(17, new ItemStack(Items.COOKED_BEEF, 64));
        inv.setItem(20, new ItemStack(Items.WATER_BUCKET));
        inv.setItem(29, new ItemStack(Items.LAVA_BUCKET));
    }
}
