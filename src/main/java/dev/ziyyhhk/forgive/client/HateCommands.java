package dev.ziyyhhk.forgive.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.ziyyhhk.forgive.Forgive;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client-side test/event command: /hate events &lt;name&gt;.
 * Registered as a client command so it works in singleplayer without
 * cheats enabled.
 */
@Mod.EventBusSubscriber(modid = Forgive.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class HateCommands {
    private HateCommands() {
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("hate")
                .then(Commands.literal("events")
                        .then(Commands.argument("event", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        new String[]{"window_shake", "window_shrink", "minimize"}, builder))
                                .executes(context -> {
                                    String name = StringArgumentType.getString(context, "event");
                                    if ("window_shrink".equalsIgnoreCase(name) || "minimize".equalsIgnoreCase(name)) {
                                        WindowShrinkEvent.start();
                                        context.getSource().sendSuccess(
                                                () -> Component.literal("Hate event: window_shrink"),
                                                false);
                                        return 1;
                                    }
                                    if ("window_shake".equalsIgnoreCase(name)) {
                                        WindowShakeEvent.start();
                                        context.getSource().sendSuccess(
                                                () -> Component.literal("Hate event: window_shake"),
                                                false);
                                        return 1;
                                    }
                                    context.getSource().sendFailure(
                                            Component.literal("Unknown Hate event: " + name));
                                    return 0;
                                }))));
    }
}
