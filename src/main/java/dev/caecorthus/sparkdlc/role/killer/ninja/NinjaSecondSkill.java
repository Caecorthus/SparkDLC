package dev.caecorthus.sparkdlc.role.killer.ninja;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesSilenceBridge;
import dev.caecorthus.sparkdlc.component.WitchPlayerComponent;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStatusComponent;
import dev.caecorthus.sparkdlc.role.civilian.controlexpert.ControlExpertStun;
import dev.caecorthus.sparkdlc.role.witch.grandwitch.GrandWitchFearService;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.doctor4t.wathe.api.event.ResetPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The Ninja's second skill, Focus, sent by its own C2S key payload. Ready 60 s after the role is assigned, then on a
 * 45 s cooldown from each use. Refused while stunned, held by a grapple, silenced, role-skill blocked or feared. Using
 * it drops the grapple hook and the item in use and holds the Ninja in place for 10 s (the shared Control Expert input
 * lock on the client, a position anchor on the server). When the hold ends it clears the parry window, the parry
 * cooldown and the kunai cooldown and grants Speed V for 10 s. Leaving the round, dying, losing the role or
 * disconnecting releases the hold without the reward.
 * 忍者的第二技能“专注”，由其专属的 C2S 按键负载触发。获得职业 60 秒后可用，此后每次使用后冷却 45 秒。被眩晕、被钩索拉住、
 * 被沉默、职业技能被封锁或处于恐惧时无法使用。使用时收回钩索、中断正在使用的物品，并将忍者定身 10 秒（客户端用控制专家共享的
 * 输入锁，服务端用位置锚点）。定身结束时清除格挡窗口、格挡冷却与苦无冷却，并给予 10 秒速度 V。离开对局、死亡、失去职业或
 * 断线都会解除定身且不给奖励。
 */
public final class NinjaSecondSkill {
    private static final int HOLD_TICKS = 200;
    private static final Map<UUID, State> STATES = new HashMap<>();

    private record State(long ready, long until, Vec3d position) {}

    public record Status(long readyAt, long heldUntil) implements CustomPayload {
        public static final Id<Status> ID = new Id<>(SparkDLC.id("ninja_focus_status"));
        public static final PacketCodec<RegistryByteBuf, Status> CODEC = PacketCodec.tuple(
                PacketCodecs.VAR_LONG, Status::readyAt, PacketCodecs.VAR_LONG, Status::heldUntil, Status::new);

        @Override public Id<Status> getId() { return ID; }
    }

    private NinjaSecondSkill() {}

    public static void register() {
        PayloadTypeRegistry.playC2S().register(UseNinjaSecondSkillC2SPacket.ID, UseNinjaSecondSkillC2SPacket.CODEC);
        PayloadTypeRegistry.playS2C().register(Status.ID, Status.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(UseNinjaSecondSkillC2SPacket.ID,
                (payload, context) -> use(context.player()));
    }

    static void registerLifecycle() {
        ResetPlayer.EVENT.register(player -> assign(player, false));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            State state = STATES.get(handler.player.getUuid());
            if (state != null) sendStatus(handler.player, state);
        });
        dev.doctor4t.wathe.api.event.GameEvents.ON_FINISH_FINALIZE.register((world, game) ->
                world.getPlayers().forEach(player -> {
                    if (player instanceof ServerPlayerEntity serverPlayer) assign(serverPlayer, false);
                }));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server -> STATES.clear());
        dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup.register((player, server) -> {
            State state = STATES.get(player.getUuid());
            if (state != null && state.until() != 0) {
                STATES.put(player.getUuid(), new State(state.ready(), 0, null));
            }
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            for (var world : server.getWorlds()) {
                for (ServerPlayerEntity player : world.getPlayers()) {
                    tick(player);
                }
            }
        });
    }

    static void assign(ServerPlayerEntity player, boolean ninja) {
        STATES.remove(player.getUuid());
        ControlExpertStatusComponent.KEY.get(player).setInputHold(false);
        State state = ninja ? new State(player.getWorld().getTime() + 1200, 0, null) : null;
        if (state != null) STATES.put(player.getUuid(), state);
        sendStatus(player, state);
    }

    private static void sendStatus(ServerPlayerEntity player, State state) {
        if (player.networkHandler != null && ServerPlayNetworking.canSend(player, Status.ID)) {
            ServerPlayNetworking.send(player, state == null ? new Status(0, 0) : new Status(state.ready(), state.until()));
        }
    }

    private static void use(ServerPlayerEntity player) {
        long now = player.getWorld().getTime();
        State state = STATES.get(player.getUuid());
        if (!eligible(player) || state == null
                || ControlExpertStun.isStunned(player) || NinjaGrappleService.isHeld(player)
                || NoellesSilenceBridge.isSilenced(player) || SparkTraitsApi.isRoleSkillBlocked(player)
                || GrandWitchFearService.denyRoleSkillIfFeared(player)) {
            return;
        }
        if (state.ready() > now) {
            player.sendMessage(Text.translatable("message.sparkdlc.ninja.focus_cooldown",
                    (state.ready() - now + 19) / 20), true);
            return;
        }
        NinjaGrappleService.discardHook(player);
        player.clearActiveItem();
        player.setVelocity(Vec3d.ZERO);
        State holding = new State(now + 900, now + HOLD_TICKS, player.getPos());
        STATES.put(player.getUuid(), holding);
        ControlExpertStatusComponent.KEY.get(player).setInputHold(true);
        sendStatus(player, holding);
        player.sendMessage(Text.translatable("message.sparkdlc.ninja.focus"), true);
    }

    private static void tick(ServerPlayerEntity player) {
        State state = STATES.get(player.getUuid());
        if (state == null || state.until() == 0) {
            return;
        }
        if (!eligible(player)) {
            assign(player, false);
            return;
        }
        if (player.getWorld().getTime() < state.until()) {
            // The input lock handles the client; the anchor is authoritative for server movement.
            // 输入锁负责客户端，服务端用锚点约束实际位置。
            if (player.getPos().squaredDistanceTo(state.position()) > 0.01) {
                Vec3d pos = state.position();
                player.networkHandler.requestTeleport(pos.x, pos.y, pos.z, player.getYaw(), player.getPitch());
            }
            player.setVelocity(Vec3d.ZERO);
            return;
        }
        State recovering = new State(state.ready(), 0, null);
        STATES.put(player.getUuid(), recovering);
        ControlExpertStatusComponent.KEY.get(player).setInputHold(false);
        sendStatus(player, recovering);
        WitchPlayerComponent witch = WitchPlayerComponent.KEY.get(player);
        witch.clearNinjaParryWindow();
        witch.setCooldownTicks(0);
        player.getItemCooldownManager().remove(SparkDlcItems.ninjaKnife());
        player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 200, 4));
        player.sendMessage(Text.translatable("message.sparkdlc.ninja.focus_ready"), true);
    }

    private static boolean eligible(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && NinjaRules.isNinja(game.getRole(player)) && GameFunctions.isPlayerPlayingAndAlive(player);
    }
}
