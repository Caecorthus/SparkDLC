package dev.caecorthus.sparkdlc.role.civilian.professor;

import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;

import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.item.handcuffs.HandcuffsService;
import dev.caecorthus.sparkdlc.replay.role.RoleKitReplayFormatters;
import dev.caecorthus.sparkdlc.role.civilian.coroner.CoronerService;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.entity.projectile.ProjectileUtil;
import org.agmas.noellesroles.Noellesroles;
import org.agmas.noellesroles.taotie.SwallowedPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/**
 * 教授试剂的服务端中心逻辑。
 *
 * <p>所有入口都必须走这里：右键、背包远程投喂和未来可能的命令/调试入口。
 * 这样“只有存活的持有者能用”“目标必须存活”“回放事件怎么写”等规则只维护一份。</p>
 *
 * <p>Owner 2026-11-30: use never reads the role. Whoever holds a serum can feed it by hand ({@link #useHeldSerum},
 * {@link #useHeldSerumOnTarget}). The backpack remote feed ({@link #tryRemoteFeed}) is not a use of the held item but
 * the Professor's own skill, with its own cooldown, shop refresh and backpack row, and stays with the role.
 * owner 2026-11-30：使用从不读取身份。谁持有试剂谁就能手持投喂（{@link #useHeldSerum}、{@link #useHeldSerumOnTarget}）。
 * 背包远程投喂（{@link #tryRemoteFeed}）不是对手持物品的使用，而是教授自己的技能，有独立的冷却、商店刷新与背包栏，仍只属于该身份。</p>
 */
public final class ProfessorSerumService {
    /**
     * Player-affect action id of a serum feed. Every feed entry asks the guard with it first, so local and remote
     * feeds at a protected target end before serum inventory is consumed.
     * 喂药的玩家影响行为 id。每个喂药入口都先以它询问守卫，因此对受保护目标的近程与远程喂药都在消耗血清物品之前结束。
     */
    private static final Identifier SERUM_ACTION = Identifier.of("sparkdlc", "professor_serum");

    private ProfessorSerumService() {
    }

    public static boolean useHeldSerum(ServerPlayerEntity professor, ItemStack stack, ProfessorSerumType type) {
        // Asked for the player the feed would reach: the authoritative local-target resolver below, else the Professor.
        // 针对这次喂药会到达的玩家询问：下方权威的近程目标解析结果，否则为教授本人。
        ServerPlayerEntity guardedTarget = findLookedAtTarget(professor);
        if (guardedTarget == null) {
            guardedTarget = professor;
        }
        if (!SparkFactionApi.allowsPlayerAction(professor, guardedTarget, SERUM_ACTION)) {
            return false;
        }
        if (!canUseSerum(professor)) {
            return false;
        }

        ServerPlayerEntity target = findLookedAtTarget(professor);
        if (target == null) {
            target = professor;
        }
        if (!isValidFeedTarget(target)) {
            return false;
        }

        consumeHeldSerumAndApply(professor, target, stack, type);
        return true;
    }

    public static boolean useHeldSerumOnTarget(
            ServerPlayerEntity professor,
            ServerPlayerEntity target,
            ItemStack stack,
            ProfessorSerumType type
    ) {
        if (!DirectSkillTargeting.allows(professor, target) || !SparkFactionApi.allowsPlayerAction(professor, target, SERUM_ACTION)) {
            return false;
        }
        if (!canUseSerum(professor) || !isValidFeedTarget(target)) {
            return false;
        }
        consumeHeldSerumAndApply(professor, target, stack, type);
        return true;
    }

    private static void consumeHeldSerumAndApply(
            ServerPlayerEntity professor,
            ServerPlayerEntity target,
            ItemStack stack,
            ProfessorSerumType type
    ) {
        applySerum(professor, target, type);
        if (!professor.isCreative()) {
            stack.decrement(1);
        }
    }

    public static void tryRemoteFeed(ServerPlayerEntity professor, UUID targetUuid, ProfessorSerumType type) {
        // Before the cooldown check and the failure cooldown: a protected online target costs nothing.
        // 在冷却检查与失败冷却之前：受保护的在线目标不产生任何代价。
        ServerPlayerEntity guardedTarget =
                targetUuid == null ? null : professor.getServer().getPlayerManager().getPlayer(targetUuid);
        if (guardedTarget != null && !SparkFactionApi.allowsPlayerAction(professor, guardedTarget, SERUM_ACTION)) {
            return;
        }
        if (targetUuid == null || type == null) {
            return;
        }
        if (!canRemoteFeed(professor)) {
            return;
        }
        // The serum button in the inventory is a click that spends an item. / 背包里的血清按钮是一次消耗物品的点击。
        if (HandcuffsService.refusesHands(professor)) {
            return;
        }

        ProfessorSerumUserComponent userComponent = ProfessorSerumUserComponent.KEY.get(professor);
        if (userComponent.isOnCooldown()) {
            return;
        }

        ServerPlayerEntity target = professor.getServer().getPlayerManager().getPlayer(targetUuid);
        if (!isValidFeedTarget(target)) {
            failRemoteFeed(professor, userComponent);
            return;
        }
        if (!consumeSerumFromInventory(professor, type)) {
            failRemoteFeed(professor, userComponent);
            return;
        }

        applySerum(professor, target, type);
        userComponent.setCooldownTicks(ProfessorSerumRules.REMOTE_SUCCESS_COOLDOWN_TICKS);
        professor.getWorld().playSound(
                null,
                professor.getBlockPos(),
                WatheSounds.UI_SHOP_BUY,
                SoundCategory.PLAYERS,
                1.0F,
                1.0F
        );
    }

    /**
     * Hand-use gate of a held serum: a living, in-round, survival holder who is not swallowed. Owner 2026-11-30: use
     * never reads the role (nor the Coroner's disguise), so a serum works for whoever holds it.
     * 手持试剂的使用判定：存活、在局内、处于生存模式且未被吞噬的持有者。owner 2026-11-30：使用从不读取身份（也不读取验尸官的伪装），
     * 谁持有试剂谁就能用。
     */
    public static boolean canUseSerum(ServerPlayerEntity player) {
        return GameFunctions.isPlayerPlayingAndAlive(player)
                && GameFunctions.isPlayerAliveAndSurvival(player)
                && !SwallowedPlayerComponent.isPlayerSwallowed(player);
    }

    /**
     * Gate of the backpack remote feed. That entry is the Professor's skill rather than the item's own use: its row is
     * drawn only in a Professor's backpack (it shares the place of every other role's backpack row), its cooldown is
     * the Professor's and the Professor's shop sells its refresh. So it keeps the role test it always had (the
     * Professor, or a Coroner disguised as one) on top of the holder gate.
     * 背包远程投喂的判定。该入口是教授的技能，而非物品自身的使用：其按钮栏只画在教授的背包里（与其他身份的背包栏共用同一位置），
     * 冷却属于教授，刷新由教授商店出售。因此它在持有者判定之上保留一直以来的身份判定（教授，或伪装成教授的验尸官）。
     */
    private static boolean canRemoteFeed(ServerPlayerEntity player) {
        GameWorldComponent gameWorld = GameWorldComponent.KEY.get(player.getWorld());
        return (ProfessorSerumRules.isProfessor(gameWorld.getRole(player)) || CoronerService.hasProfessorDisguise(player))
                && canUseSerum(player);
    }

    public static boolean isValidFeedTarget(@Nullable ServerPlayerEntity target) {
        return target != null
                && GameFunctions.isPlayerPlayingAndAlive(target)
                && GameFunctions.isPlayerAliveAndSurvival(target)
                && !SwallowedPlayerComponent.isPlayerSwallowed(target);
    }

    private static @Nullable ServerPlayerEntity findLookedAtTarget(ServerPlayerEntity professor) {
        HitResult hitResult = ProjectileUtil.getCollision(
                professor,
                entity -> entity instanceof ServerPlayerEntity target
                        && target != professor
                        && isValidFeedTarget(target),
                ProfessorSerumRules.FEED_RANGE
        );
        if (hitResult instanceof EntityHitResult entityHitResult
                && entityHitResult.getEntity() instanceof ServerPlayerEntity target) {
            return target;
        }
        return null;
    }

    private static boolean consumeSerumFromInventory(ServerPlayerEntity professor, ProfessorSerumType type) {
        if (professor.isCreative()) {
            return true;
        }

        for (int slot = 0; slot < professor.getInventory().size(); slot++) {
            ItemStack stack = professor.getInventory().getStack(slot);
            if (stack.isOf(type.item())) {
                stack.decrement(1);
                return true;
            }
        }
        return false;
    }

    private static void failRemoteFeed(ServerPlayerEntity professor, ProfessorSerumUserComponent userComponent) {
        userComponent.setCooldownTicks(ProfessorSerumRules.REMOTE_FAIL_COOLDOWN_TICKS);
        professor.sendMessage(
                Text.translatable("message.sparkdlc.professor.remote_feed_failed").formatted(Formatting.RED),
                true
        );
    }

    private static void applySerum(ServerPlayerEntity professor, ServerPlayerEntity target, ProfessorSerumType type) {
        recordFeed(professor, target, type);
        target.getWorld().playSound(
                null,
                target.getBlockPos(),
                SoundEvents.ENTITY_GENERIC_DRINK,
                SoundCategory.PLAYERS,
                1.0F,
                1.0F
        );

        ProfessorSerumTargetComponent targetComponent = ProfessorSerumTargetComponent.KEY.get(target);
        switch (type) {
            case INVISIBILITY -> {
                target.addStatusEffect(new StatusEffectInstance(
                        StatusEffects.INVISIBILITY,
                        ProfessorSerumRules.INVISIBILITY_DURATION_TICKS,
                        0,
                        false,
                        false,
                        true
                ));
                targetComponent.apply(type);
            }
            case DOORPASSING, SEDATIVE -> targetComponent.apply(type);
            case TRUTH -> revealTruth(target);
        }
    }

    private static void revealTruth(ServerPlayerEntity target) {
        GameWorldComponent gameWorld = GameWorldComponent.KEY.get(target.getWorld());
        var role = gameWorld.getRole(target);
        Text roleName = role != null
                ? Text.translatable("announcement.role." + role.identifier().getPath()).withColor(role.color())
                : Text.literal("未知身份").formatted(Formatting.WHITE);

        Text targetText = Text.literal(target.getGameProfile().getName());
        Text otherMessage = Text.translatable(
                "message.sparkdlc.professor.truth.other",
                targetText,
                roleName
        ).withColor(Noellesroles.PROFESSOR.color());
        Text selfMessage = Text.translatable("message.sparkdlc.professor.truth.self")
                .withColor(Noellesroles.PROFESSOR.color());

        // 用户已确认“所有人”按在线玩家处理：除目标本人外，所有在线玩家都收到公开身份动作栏。
        for (ServerPlayerEntity player : target.getServer().getPlayerManager().getPlayerList()) {
            player.sendMessage(player == target ? selfMessage : otherMessage, true);
        }

        if (target.getWorld() instanceof ServerWorld serverWorld) {
            GameRecordManager.recordGlobalEvent(
                    serverWorld,
                    RoleKitReplayFormatters.PROFESSOR_TRUTH_REVEALED,
                    target,
                    null
            );
        }
    }

    private static void recordFeed(ServerPlayerEntity professor, ServerPlayerEntity target, ProfessorSerumType type) {
        if (!(professor.getWorld() instanceof ServerWorld serverWorld)) {
            return;
        }

        ItemStack stack = type.defaultStack();
        NbtCompound extra = new NbtCompound();
        extra.putUuid("target", target.getUuid());
        extra.putString("item", Registries.ITEM.getId(stack.getItem()).toString());
        extra.putString("item_name", Text.Serialization.toJsonString(stack.getName(), professor.getRegistryManager()));
        GameRecordManager.recordGlobalEvent(
                serverWorld,
                RoleKitReplayFormatters.PROFESSOR_SERUM_FED,
                professor,
                extra
        );
    }
}
