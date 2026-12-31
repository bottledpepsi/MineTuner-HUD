package bottled.minetuner.command;

import bottled.minetuner.core.TimeText;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import java.util.concurrent.CompletableFuture;
import java.util.Locale;
import java.util.List;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import bottled.minetuner.gui.WhatIfScreen;
import bottled.minetuner.core.BenchmarkTimer;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.benchmark.BenchmarkSession;
import bottled.minetuner.gui.BenchmarkGuiScreen;
import bottled.minetuner.gui.MineTunerGuiScreen;
import bottled.minetuner.gui.SettingsScreen;
import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public class MineTunerCommand {

    public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        dispatcher.register(literal("minetuner")
                // Root with no subcommand: print the subcommand list instead of the
                // default bare "unknown command" silence a typo'd invocation got.
                .executes(ctx -> {
                    ctx.getSource().sendFeedback(
                            Component.translatable("minetuner.cmd.help"));
                    return 1;
                })
                // Opens the custom HUD editor. The screen itself is the feedback.
                .then(literal("gui").executes(ctx -> {
                    Minecraft.getInstance().schedule(() ->
                            Minecraft.getInstance().gui.setScreen(new MineTunerGuiScreen()));
                    return 1;
                }))
                .then(literal("whatif").executes(ctx -> {
                    Minecraft.getInstance().schedule(() ->
                            Minecraft.getInstance().gui.setScreen(new WhatIfScreen()));
                    return 1;
                }))
                // Shows or hides the whole overlay, or one list by name.
                .then(literal("toggle")
                        .executes(ctx -> {
                            MineTunerConfig config = MineTunerConfig.getInstance();
                            config.overlayEnabled = !config.overlayEnabled;
                            config.save();
                            ctx.getSource().sendFeedback(Component.translatable(
                                    config.overlayEnabled ? "minetuner.toggle.on" : "minetuner.toggle.off"));
                            return 1;
                        })
                        .then(argument("list", StringArgumentType.greedyString())
                                .suggests((ctx, builder) -> suggest(builder, MineTunerConfig.getInstance().lists.stream()
                                        .map(MineTunerConfig.StatListConfig::displayName).distinct().toList()))
                                .executes(ctx -> toggleList(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "list")))))
                .then(literal("profile")
                        // With no name: which profile is on, and what else there is.
                        .executes(ctx -> listProfiles(ctx.getSource()))
                        .then(argument("name", StringArgumentType.greedyString())
                                .suggests((ctx, builder) ->
                                        suggest(builder, MineTunerConfig.getInstance().profileNames()))
                                .executes(ctx -> switchProfile(ctx.getSource(),
                                        StringArgumentType.getString(ctx, "name")))))
                // Opens the global settings.
                .then(literal("config").executes(ctx -> {
                    Minecraft.getInstance().schedule(() -> {
                        var mc = Minecraft.getInstance();
                        mc.gui.setScreen(new SettingsScreen(mc.gui.screen()));
                    });
                    return 1;
                }))
                // Opens the dedicated Benchmark GUI.
                .then(literal("benchmark").executes(ctx -> {
                            Minecraft.getInstance().schedule(() ->
                                    Minecraft.getInstance().gui.setScreen(new BenchmarkGuiScreen()));
                            return 1;
                        })
                        // Scriptable benchmark control, mirroring the keybinds' overlay-message
                        // feedback (including the "only say Stopped if this stopped something"
                        // rule from MineTunerClient's Stop handler).
                        .then(literal("start")
                                .executes(ctx -> start(ctx.getSource(), 0))
                                .then(argument("seconds", IntegerArgumentType.integer(1))
                                        .executes(ctx -> start(ctx.getSource(),
                                                IntegerArgumentType.getInteger(ctx, "seconds")))))
                        .then(literal("stop").executes(ctx -> {
                            boolean wasRecording = BenchmarkSession.isRecording();
                            BenchmarkSession.stop();
                            if (!wasRecording) {
                                ctx.getSource().sendError(
                                        Component.translatable("minetuner.cmd.benchmark.not_recording"));
                                return 0;
                            } else {
                                String avgFps = String.format(java.util.Locale.ROOT, "%.1f",
                                        BenchmarkSession.finalAvgFps());
                                ctx.getSource().sendFeedback(
                                        Component.translatable("minetuner.benchmark.stopped", avgFps));
                            }
                            return 1;
                        }))
                        .then(literal("save").executes(ctx -> {
                            if (!BenchmarkSession.hasFrozenResult()) {
                                ctx.getSource().sendError(
                                        Component.translatable("minetuner.cmd.benchmark.nothing_to_save"));
                                return 0;
                            }
                            if (BenchmarkSession.saveState() == BenchmarkSession.SaveState.SAVING) {
                                ctx.getSource().sendFeedback(
                                        Component.translatable("minetuner.benchmark.saving"));
                                return 1;
                            }
                            BenchmarkSession.saveToFolderAsync();
                            ctx.getSource().sendFeedback(
                                    Component.translatable("minetuner.benchmark.saving"));
                            return 1;
                        })))
        );
    }

    private static int toggleList(FabricClientCommandSource source, String name) {
        MineTunerConfig config = MineTunerConfig.getInstance();
        Boolean on = config.toggleListsNamed(name);
        if (on == null) {
            source.sendError(Component.translatable("minetuner.cmd.no_list", name));
            return 0;
        }
        config.save();
        source.sendFeedback(Component.translatable(on ? "minetuner.cmd.list_on" : "minetuner.cmd.list_off", name));
        // Otherwise switching a list on would seem to do nothing.
        if (on && !config.overlayEnabled) {
            source.sendFeedback(Component.translatable("minetuner.cmd.overlay_off"));
        }
        return 1;
    }

    private static int listProfiles(FabricClientCommandSource source) {
        MineTunerConfig config = MineTunerConfig.getInstance();
        source.sendFeedback(Component.translatable("minetuner.cmd.profiles",
                config.profileNames().get(config.activeProfile), String.join(", ", config.profileNames())));
        return 1;
    }

    private static int switchProfile(FabricClientCommandSource source, String name) {
        MineTunerConfig config = MineTunerConfig.getInstance();
        int found = config.findProfile(name);
        if (found < 0) {
            source.sendError(Component.translatable("minetuner.cmd.no_profile", name));
            return 0;
        }
        config.switchProfile(found);
        config.save();
        source.sendFeedback(Component.translatable("minetuner.cmd.profile", config.profileNames().get(found)));
        return 1;
    }

    /** {@code seconds} 0 runs until stopped. */
    private static int start(FabricClientCommandSource source, int seconds) {
        if (seconds > BenchmarkTimer.MAX_SECONDS) {
            source.sendError(Component.translatable("gui.minetuner.benchmark.limit_too_long",
                    BenchmarkTimer.MAX_SECONDS));
            return 0;
        }
        BenchmarkSession.start(seconds);
        source.sendFeedback(seconds > 0
                ? Component.translatable("minetuner.cmd.benchmark.started_timed", TimeText.duration(seconds))
                : Component.translatable("minetuner.benchmark.started"));
        return 1;
    }

    /** The names that begin with what has been typed. */
    private static CompletableFuture<Suggestions> suggest(SuggestionsBuilder builder, List<String> names) {
        String typed = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (String name : names) {
            if (name.toLowerCase(Locale.ROOT).startsWith(typed)) builder.suggest(name);
        }
        return builder.buildFuture();
    }
}
