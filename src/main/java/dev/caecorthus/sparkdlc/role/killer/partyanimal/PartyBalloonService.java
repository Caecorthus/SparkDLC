package dev.caecorthus.sparkdlc.role.killer.partyanimal;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartyBalloonMarkComponent;
import dev.caecorthus.sparkdlc.replay.role.RoleKitReplayFormatters;
import dev.caecorthus.sparkdlc.util.SparkPlayers;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;

/**
 * Server side of the Party Balloon (派对气球). Rules live in {@link PartyBalloonRules}; this class reads the world,
 * applies the mark and tells only the giver. The recipient gets no message, sound or item. The giver's role is never
 * read (owner 2026-11-30): whoever holds a balloon can give it.
 * 派对气球的服务端逻辑。规则位于 {@link PartyBalloonRules}；这里读取世界状态、写入标记并只通知塞气球的人。
 * 被塞气球的人不会收到任何消息、声音或物品。从不读取塞气球者的身份（所有者 2026-11-30）：谁持有气球谁就能塞。
 */
public final class PartyBalloonService {
    /** {@code canAffectPlayer} action id for giving a balloon. / 塞气球的 {@code canAffectPlayer} 行为 id。 */
    public static final Identifier BALLOON_ACTION_ID = SparkFactionApi.directPlayerSkill(SparkDLC.id("party_balloon"));

    private static final float SQUEAK_VOLUME = 0.35F;
    private static final float SQUEAK_PITCH = 1.6F;

    private PartyBalloonService() {
    }

    /**
     * Server only: tries to give {@code target} a balloon; true when it was given (the caller consumes one).
     * 仅服务端：尝试把气球塞给 {@code target}；成功时返回 true（由调用方消耗一个）。
     */
    public static boolean giveBalloon(ServerPlayerEntity user, ServerPlayerEntity target) {
        GameWorldComponent game = GameWorldComponent.KEY.get(user.getWorld());
        boolean userIsLivingParticipant = game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && SparkPlayers.isLivingParticipant(user);
        PartyBalloonRules.Verdict verdict = PartyBalloonRules.verdict(
                userIsLivingParticipant,
                SwallowedPlayerComponent.isPlayerSwallowed(user),
                target != user && SparkPlayers.isLivingParticipant(target),
                SwallowedPlayerComponent.isPlayerSwallowed(target),
                SparkFactionApi.canAffectPlayer(user, target, BALLOON_ACTION_ID),
                PartyBalloonMarkComponent.isMarked(target),
                // Reach to the box the click was aimed at: the vanilla box, or with health mode on the whole drawn body
                // (PlayerHitVolumes#envelope), as the server's own interaction reach check measures it.
                // 量到点击所瞄准的箱体：原版碰撞箱，健康模式开启时为整个绘制身体（PlayerHitVolumes#envelope），与服务端自身
                // 的交互距离检查一致。
                PlayerHitVolumes.envelope(target).squaredMagnitude(user.getEyePos()),
                user.canSee(target)
        );
        switch (verdict) {
            case UNAVAILABLE -> {
                user.sendMessage(Text.translatable("message.sparkdlc.party_balloon.unavailable"), true);
                return false;
            }
            case ALREADY_MARKED -> {
                user.sendMessage(Text.translatable("message.sparkdlc.party_balloon.already_marked"), true);
                return false;
            }
            case OUT_OF_RANGE -> {
                user.sendMessage(Text.translatable("message.sparkdlc.party_balloon.out_of_range"), true);
                return false;
            }
            case OK -> {
            }
        }

        PartyBalloonMarkComponent.KEY.get(target).mark(user.getUuid());
        // A soft pop for the giver only; the recipient must not hear a thing. / 只有塞气球的人听到轻轻一声，对方毫无察觉。
        user.playSoundToPlayer(SoundEvents.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, SQUEAK_VOLUME, SQUEAK_PITCH);
        user.sendMessage(Text.translatable("message.sparkdlc.party_balloon.given", target.getDisplayName()), true);
        NbtCompound extra = new NbtCompound();
        extra.putUuid("target", target.getUuid());
        GameRecordManager.recordGlobalEvent(user.getServerWorld(), RoleKitReplayFormatters.PARTY_BALLOON_GIVEN,
                user, extra);
        return true;
    }

    /** Death, reset and round end. / 死亡、重置与局末。 */
    public static void clearPlayer(PlayerEntity player) {
        PartyBalloonMarkComponent.KEY.get(player).clear();
    }
}
