package dev.caecorthus.sparkdlc.command.admin;

import dev.caecorthus.sparkdlc.command.SparkDlcPermissions;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.mojang.brigadier.arguments.FloatArgumentType;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import net.minecraft.command.argument.EntityArgumentType;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

import java.util.Collection;
import java.util.List;

public final class SanityCommand {
    private SanityCommand() {
    }

    public static void register(LiteralCommandNode<ServerCommandSource> sparkdlc) {
        sparkdlc.addChild(CommandManager.literal("setSanity")
                .requires(SparkDlcPermissions.admin())
                .then(CommandManager.argument("value", FloatArgumentType.floatArg(-100.0f, 125.0f))
                        .executes(context -> setSanity(
                                context.getSource(),
                                List.of(context.getSource().getPlayerOrThrow()),
                                FloatArgumentType.getFloat(context, "value")
                        ))
                        .then(CommandManager.argument("targets", EntityArgumentType.players())
                                .executes(context -> setSanity(
                                        context.getSource(),
                                        EntityArgumentType.getPlayers(context, "targets"),
                                        FloatArgumentType.getFloat(context, "value")
                                )))).build());
    }

    private static int setSanity(ServerCommandSource source, Collection<ServerPlayerEntity> targets, float sanityPercent) {
        float moodValue = sanityPercentToMood(sanityPercent);
        for (ServerPlayerEntity target : targets) {
            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(target);
            mood.setMood(moodValue);
            mood.sync();
        }
        source.sendFeedback(() -> Text.literal(
                "Requested sanity " + sanityPercent + "% for " + targets.size() + " player(s)."
        ), true);
        return targets.size();
    }

    static float sanityPercentToMood(float sanityPercent) {
        return sanityPercent / 100.0f;
    }
}
