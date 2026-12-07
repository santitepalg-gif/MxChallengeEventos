package com.eventos;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

import java.util.List;

public class EventCommand {

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("evento")
                .requires(s -> s.hasPermission(2))
                // /evento <lifesteal|UHC> iniciar [radio]  (acepta mayúsculas o minúsculas)
                .then(Commands.argument("tipo", StringArgumentType.word())
                        .suggests((ctx, b) -> SharedSuggestionProvider.suggest(List.of("lifesteal", "UHC"), b))
                        .then(Commands.literal("iniciar")
                                .executes(c -> start(c, EventManager.DEFAULT_RADIUS))
                                .then(Commands.argument("radio", IntegerArgumentType.integer(100, 29999984))
                                        .executes(c -> start(c, IntegerArgumentType.getInteger(c, "radio"))))))
                // /evento terminar
                .then(Commands.literal("terminar").executes(c -> {
                    String err = EventManager.end(c.getSource().getServer());
                    if (err != null) {
                        c.getSource().sendFailure(Component.literal(err));
                        return 0;
                    }
                    return 1;
                })));
    }

    private static int start(CommandContext<CommandSourceStack> c, int radius) {
        String tipo = StringArgumentType.getString(c, "tipo");
        boolean lifesteal;
        if (tipo.equalsIgnoreCase("lifesteal")) lifesteal = true;
        else if (tipo.equalsIgnoreCase("uhc")) lifesteal = false;
        else {
            c.getSource().sendFailure(Component.literal("Tipo inválido. Usa: lifesteal o UHC"));
            return 0;
        }
        String err = EventManager.start(c.getSource().getServer(), lifesteal, radius);
        if (err != null) {
            c.getSource().sendFailure(Component.literal(err));
            return 0;
        }
        return 1;
    }
}
