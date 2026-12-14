package dev.caecorthus.sparkdlc.gamemode.selfselect;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.doctor4t.wathe.api.GameMode;
import dev.doctor4t.wathe.api.WatheGameModes;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;

/**
 * The self-select game mode ({@code sparkdlc:self_select_murder}, owner 2026-12-14): a classic murder round whose
 * start is held for {@link SelfSelectComponent#TOTAL_TICKS} behind Wathe's black fade while every player sits in a
 * black screen. The killers, the Conscience killers, the Witch faction and Team Jiahao pick their role from the roles
 * offered to their group; everyone else reads the guide of the role and traits they were dealt.
 * 自选模式（{@code sparkdlc:self_select_murder}，所有者 2026-12-14）：一局经典谋杀，开局在 Wathe 的黑屏之后被按住
 * {@link SelfSelectComponent#TOTAL_TICKS} 刻，期间所有玩家停在一个全黑界面里。杀手、善良杀手、魔女阵营与嘉豪阵营从本分组可选的
 * 身份中自选；其余玩家阅读自己发到的身份与词条的指南。
 */
public final class SelfSelectService {

    /** The mode id. / 模式 id。 */
    public static final Identifier MODE_ID = SparkDLC.id("self_select_murder");

    private static GameMode mode;

    private SelfSelectService() {
    }

    public static void register() {
        mode = WatheGameModes.registerGameMode(MODE_ID, new SelfSelectGameMode(MODE_ID));
        PayloadTypeRegistry.playC2S().register(SelfSelectChoiceC2SPayload.ID, SelfSelectChoiceC2SPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SelfSelectChatC2SPayload.ID, SelfSelectChatC2SPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(SelfSelectChatS2CPayload.ID, SelfSelectChatS2CPayload.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(SelfSelectChoiceC2SPayload.ID, (payload, context) ->
                choose(context.player(), payload.index()));
        ServerPlayNetworking.registerGlobalReceiver(SelfSelectChatC2SPayload.ID, (payload, context) ->
                SelfSelectComms.onChat(context.player(), payload.text()));
    }

    /** Whether the round of this world is (or is about to be) a self-select round. / 该世界的对局是否为（或即将成为）自选局。 */
    public static boolean isSelfSelectRound(GameWorldComponent game) {
        return mode != null && game.getGameMode() == mode;
    }

    /**
     * Called at the head of every {@code GameFunctions.initializeGame}; returns whether this start attempt is held.
     * 在每次 {@code GameFunctions.initializeGame} 开头调用；返回本次开局尝试是否被按住。
     */
    public static boolean holdStart(ServerWorld world) {
        // Implemented with the server slice. / 随服务端部分实现。
        return false;
    }

    private static void choose(ServerPlayerEntity player, int index) {
        // Implemented with the server slice. / 随服务端部分实现。
    }

    static SelfSelectComponent board(MinecraftServer server) {
        return SelfSelectComponent.KEY.get(server.getScoreboard());
    }
}
