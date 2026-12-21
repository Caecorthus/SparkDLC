/*
 * Derived from StarRailExpress RevivalSelectionHandler (the revival's stand-up sequence) at commit eaabe9d
 * (GPL-3.0-only). SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.mixin.compat.noellesroles.HiddenBodiesWorldComponentAccessor;
import dev.caecorthus.sparkdlc.mixin.wathe.GameWorldComponentAccessor;
import dev.caecorthus.sparkdlc.replay.api.SparkReplayApi;
import dev.caecorthus.sparkdlc.role.killer.morphling.MorphBodyDisguiseWorldComponent;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.voice.WatheVoiceGroups;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.RoleAssigned;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerPoisonComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.util.AnnounceWelcomePayload;
import dev.doctor4t.wathe.util.ShopUtils;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import org.agmas.noellesroles.scavenger.HiddenBodiesWorldComponent;
import org.jetbrains.annotations.Nullable;

import java.util.Set;
import java.util.UUID;

/**
 * A dead player stands up at their own corpse as another role: the one body of the revivals that turn the dead into a
 * role made for them (the Cat Necromancer's Cat Killer, Remilia's servant). Each caller does its own gates, spending,
 * messages and follow-up; this is only the standing up, taken unchanged from the Cat Necromancer's revival, so both
 * stay the same revival.
 * 死者在自己的尸体处以另一个身份站起：把死者变成专属身份的那些复活（猫娘召唤师的猫娘杀手、蕾米莉亚的仆从）共用的唯一实现。各调用方
 * 自行负责门槛、花费、提示与后续；这里只有“站起来”，原样取自猫娘召唤师的复活，因此两者始终是同一种复活。
 */
public final class BodyRevival {
    private BodyRevival() {
    }

    /**
     * Server only. As in a T-Virus revive: off Wathe's dead list, own camera, adventure, effects cleared,
     * full health and air, back to the body, poison reset, the per-owner death traces forgotten, inventory cleared,
     * the former life's trait snapshots forgotten;
     * then {@code role} (recorded in the replay under {@code replayCause}) announced through {@code RoleAssigned},
     * {@code balance} set and the shop rebuilt for the role; then the body is discarded, the voice group reset and the
     * welcome announcement of the new role sent. {@code world} is the body's world, which the
     * caller has checked is the owner's too; {@code label} names the caller in the log lines.
     * 仅服务端。与 T病毒复活一样：移出 Wathe 死亡名单、取回自己的镜头、冒险模式、清除效果、回满生命与氧气、回到尸体处、重置中毒、
     * 遗忘按尸体主人记录的死亡痕迹、清空背包、遗忘上一条命的词条快照；然后是 {@code role}（在回放中以 {@code replayCause} 为原因记录），经
     * {@code RoleAssigned} 通知，设置 {@code balance} 并按职业重建商店；随后移除尸体、重置语音分组并发送新身份的欢迎播报。
     * {@code world} 是尸体所在的世界，调用方已确认它也是
     * 尸体主人所在的世界；{@code label} 是日志中对调用方的称呼。
     */
    public static void standUpAs(ServerWorld world, ServerPlayerEntity owner, PlayerBodyEntity body, Role role,
                                 Identifier replayCause, int balance, String label) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        UUID ownerId = owner.getUuid();

        backToLife(world, owner, body.getPos(), body.getYaw(), owner.getPitch());
        owner.getInventory().clear();
        SparkTraitsApi.forgetFormerLifeTraits(owner);
        takeRole(world, owner, role, replayCause, balance, label);

        body.discard();
        WatheVoiceGroups.resetPlayer(ownerId, "Unable to reset the voice chat group after a " + label);

        int killers = game.getStartingKillerCount();
        ServerPlayNetworking.send(owner, new AnnounceWelcomePayload(
                role.identifier().toString(),
                killers,
                Math.max(0, game.getAllPlayers().size() - killers)
        ));
    }

    /**
     * The life half of a revival, without any role, item or coin: off Wathe's dead list, own camera, adventure, effects
     * cleared, full health and air, to {@code pos} in {@code world}, poison reset, the per-owner death traces
     * forgotten. The voice group is the caller's last step, after whatever else it does. Server only.
     * 复活中“恢复生命”的那一半，不涉及身份、物品与金币：移出 Wathe 死亡名单、取回自己的镜头、冒险模式、清除效果、回满生命与氧气、
     * 来到 {@code world} 中的 {@code pos}、重置中毒、遗忘按尸体主人记录的死亡痕迹。语音分组由调用方在做完其余事情之后重置。仅服务端。
     */
    public static void backToLife(ServerWorld world, ServerPlayerEntity player, Vec3d pos, float yaw, float pitch) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        // Alive again, exactly like the T-Virus (and Last Stand). / 与 T病毒（及背水一战）一样恢复存活。
        ((GameWorldComponentAccessor) game).sparkdlc$getDeadPlayers().remove(player.getUuid());
        game.sync();
        player.setCameraEntity(player);
        player.changeGameMode(GameMode.ADVENTURE);
        player.clearStatusEffects();
        player.setHealth(player.getMaxHealth());
        player.setAir(player.getMaxAir());
        player.fallDistance = 0.0F;
        player.teleport(world, pos.x, pos.y, pos.z, Set.of(), yaw, pitch);
        PlayerPoisonComponent.KEY.get(player).reset();
        forgetDeathTraces(world, player.getUuid());
    }

    /**
     * The role half of a revival: {@code role} (recorded in the replay under {@code replayCause}) announced through
     * {@code RoleAssigned}, {@code balance} set and the shop rebuilt for the role. Server only.
     * 复活中“获得身份”的那一半：{@code role}（在回放中以 {@code replayCause} 为原因记录）经 {@code RoleAssigned} 通知，设置
     * {@code balance} 并按职业重建商店。仅服务端。
     */
    public static void takeRole(ServerWorld world, ServerPlayerEntity owner, Role role, Identifier replayCause,
                                int balance, String label) {
        GameWorldComponent game = GameWorldComponent.KEY.get(world);
        SparkReplayApi.withRoleChangeCause(replayCause, (UUID) null, () -> game.addRole(owner, role));
        PlayerShopComponent shop = PlayerShopComponent.KEY.get(owner);
        try {
            // The other listeners reset their role state. / 其他监听器重置各自的身份状态。
            RoleAssigned.EVENT.invoker().assignRole(owner, role);
        } catch (RuntimeException exception) {
            // The role is committed: log the listener failure, never undo. / 身份已提交：记录监听器故障，绝不撤销。
            SparkDLC.LOGGER.error("{} committed but a role-assignment listener failed for {}", label, owner.getUuid(),
                    exception);
        } finally {
            // A grant, not income: setBalance never reaches the killer team purse (KillerTeamShopMixin wraps only
            // addToBalance). / 这是发放而不是收入：setBalance 不会进入杀手团队资金（KillerTeamShopMixin 只包装 addToBalance）。
            shop.setBalance(balance);
            shop.initializeShop(ShopUtils.getShopEntriesForPlayer(owner));
            shop.sync();
            game.sync();
        }
    }

    /**
     * Only the owner's newest corpse may be revived; an older one is just a leftover from an earlier death.
     * 只能复活尸体主人最新的一具尸体；更早的尸体只是之前死亡的残留。
     */
    public static boolean isNewestBody(ServerWorld world, PlayerBodyEntity body, UUID ownerId) {
        for (Entity entity : world.iterateEntities()) {
            if (entity != body
                    && entity instanceof PlayerBodyEntity other
                    && !other.isRemoved()
                    && ownerId.equals(other.getPlayerUuid())
                    && other.getDeathGameTime() > body.getDeathGameTime()) {
                return false;
            }
        }
        return true;
    }

    /**
     * The owner's newest corpse in {@code world}, or null when there is none (bagged, eaten, never left).
     * {@code world} 中该玩家最新的一具尸体；没有时（被装袋、被吃掉、从未留下）为 null。
     */
    public static @Nullable PlayerBodyEntity newestBodyOf(ServerWorld world, UUID ownerId) {
        PlayerBodyEntity newest = null;
        for (Entity entity : world.iterateEntities()) {
            if (entity instanceof PlayerBodyEntity body
                    && !body.isRemoved()
                    && ownerId.equals(body.getPlayerUuid())
                    && (newest == null || body.getDeathGameTime() > newest.getDeathGameTime())) {
                newest = body;
            }
        }
        return newest;
    }

    /**
     * Per-owner death state keyed by UUID that would otherwise follow the revived player into its next death.
     * 按 UUID 记录、否则会跟随复活玩家进入下一次死亡的尸体状态。
     */
    private static void forgetDeathTraces(ServerWorld world, UUID ownerId) {
        HiddenBodiesWorldComponent hidden = HiddenBodiesWorldComponent.KEY.get(world);
        if (((HiddenBodiesWorldComponentAccessor) hidden).sparkdlc$getHiddenBodies().remove(ownerId)) {
            HiddenBodiesWorldComponent.KEY.sync(world);
        }
        MorphBodyDisguiseWorldComponent.KEY.get(world).clearBodyDisguise(ownerId);
    }
}
