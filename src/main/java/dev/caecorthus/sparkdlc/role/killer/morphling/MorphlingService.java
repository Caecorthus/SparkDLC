package dev.caecorthus.sparkdlc.role.killer.morphling;

import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeEntryGates;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.killer.morphling.MorphBodyDisguiseWorldComponent;
import dev.caecorthus.sparkdlc.role.killer.morphling.MorphMarkPlayerComponent;
import dev.caecorthus.sparkdlc.role.killer.partyanimal.PartygoerCorpseComponent;
import dev.caecorthus.sparkdlc.replay.role.RoleKitReplayFormatters;
import com.mojang.authlib.GameProfile;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.ShouldPunishGunShooter;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerShopComponent;
import dev.doctor4t.wathe.entity.PlayerBodyEntity;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.TypedActionResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import org.agmas.noellesroles.morphling.MorphlingPlayerComponent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * 变形怪增强的服务端主逻辑。
 *
 * <p>物品右键、商店、开局发放、死亡奖励、枪惩罚豁免和语音插件都只调用这里的公共方法。
 * 这样所有职业校验和“只奖励一份”的边界条件集中维护，避免后续改某个入口时漏掉另一条入口。</p>
 *
 * <p>Owner 2026-11-30: use never reads the role. Whoever holds the Morph Reagent can sample and mark, and whoever
 * holds the Morph Remote triggers the marks that player placed; a mark is keyed by its marker's UUID and lives on the
 * marked player, so the disguise starts, runs and ends the same for any holder. The shop entry, the starting remote
 * and the 30 / 60 coin bounty for killing while self-morphed stay with the Morphling.
 * 所有者 2026-11-30：使用不再读取身份。谁持有变形试剂谁就能采样与标记，谁持有变形遥控谁就能触发自己放下的标记；标记按
 * 标记者 UUID 记在被标记玩家身上，因此伪装的开始、持续与结束对任何持有者都一样。商店条目、开局遥控器以及自我变形期间击杀的
 * 30 / 60 金币赏金仍归变形怪。</p>
 */
public final class MorphlingService {
    /**
     * Renamed from its former-mod name on 2026-11-20 (owner: "就数据可以改"); a stack saved with the old name is
     * renamed on load (legacy.LegacyDataNames).
     * 2026-11-20 起不再使用旧模组名（所有者：“就数据可以改”）；以旧名字保存的物品堆在载入时改名（legacy.LegacyDataNames）。
     */
    private static final String ROOT_KEY = "SparkDlcMorphReagent";
    private static final String SAMPLE_UUID_KEY = "SampleUuid";
    private static final String SAMPLE_NAME_KEY = "SampleName";
    private static final Set<UUID> WAITING_FOR_REAGENT_RELEASE = new HashSet<>();
    private static boolean registered;

    private MorphlingService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ShouldPunishGunShooter.EVENT.register(MorphlingService::shouldPunishGunShooter);
    }

    public static void assignForRole(ServerPlayerEntity player, Role role) {
        if (!MorphlingRules.isMorphling(role) || hasMorphDevice(player)) {
            return;
        }
        player.giveItemStack(new ItemStack(SparkDlcItems.morphDevice()));
    }

    /**
     * An active morph decree ends the Morphling's current look, including a corpse or active reagent disguise.
     * Only a running native morph starts its normal recovery. Pending marks and other roles are untouched.
     * 禁止变身解除变形者当前的外观，包括装尸与已生效的试剂伪装。只有进行中的原生变形进入正常冷却，保留待触发标记和其他职业。
     */
    public static void revertForDecree(ServerPlayerEntity player) {
        if (!MorphlingRules.isMorphling(GameWorldComponent.KEY.get(player.getWorld()).getRole(player))) {
            return;
        }
        MorphlingPlayerComponent morph = MorphlingPlayerComponent.KEY.get(player);
        if (morph.getMorphTicks() > 0) {
            morph.disguise = null;
            morph.corpseMode = false;
            morph.stopMorph();
        } else if (morph.corpseMode) {
            morph.toggleCorpseMode();
        }
        MorphMarkPlayerComponent mark = MorphMarkPlayerComponent.KEY.get(player);
        if (mark.isActive()) {
            mark.clear();
        }
    }

    public static void reset(ServerPlayerEntity player) {
        MorphMarkPlayerComponent.KEY.get(player).clear();
        clearReagentReleaseGate(player);
    }

    public static void clearReagentReleaseGate(ServerPlayerEntity player) {
        WAITING_FOR_REAGENT_RELEASE.remove(player.getUuid());
    }

    public static TypedActionResult<ItemStack> useReagent(
            ServerPlayerEntity morphling,
            ItemStack stack,
            @Nullable Entity explicitTarget
    ) {
        if (!canUseMorphItem(morphling)) {
            return TypedActionResult.fail(stack);
        }

        if (WAITING_FOR_REAGENT_RELEASE.contains(morphling.getUuid())) {
            /*
             * 采样成功后，同一次右键按住期间客户端/服务端都可能继续收到 use/useOnEntity。
             * 这些包不能进入“已有采样 -> 标记”的下一阶段，必须等 onStoppedUsing 证明玩家松开鼠标后才放行。
             */
            return TypedActionResult.success(stack);
        }

        Optional<SampleData> sample = getSample(stack);
        if (sample.isEmpty()) {
            if (PartygoerCorpseComponent.isPartygoerCorpse(explicitTarget)) {
                /*
                 * A Partygoer corpse cannot be sampled (owner 2026-10-21): clicking one does nothing, so the reagent is
                 * not silently filled with the Morphling's own sample. The look-at search and the client crosshair skip
                 * it as well.
                 * 派对客尸体不能采样（所有者 2026-10-21）：点击它什么也不发生，试剂不会被悄悄装入变形者自己的样本。
                 * 视线查找与客户端准心同样跳过它。
                 */
                return TypedActionResult.fail(stack);
            }
            SampleData sampled = sampleTarget(morphling, explicitTarget);
            setSample(stack, sampled);
            WAITING_FOR_REAGENT_RELEASE.add(morphling.getUuid());
            sendMorphlingMessage(morphling, "message.sparkdlc.morphling.sampled", sampled.name());
            recordSample(morphling, sampled);
            return TypedActionResult.success(stack);
        }

        ServerPlayerEntity markTarget = findMarkTargetOrSelf(morphling, explicitTarget);
        if (sample.get().uuid().equals(markTarget.getUuid())) {
            sendMorphlingMessage(morphling, "message.sparkdlc.morphling.same_target");
            return TypedActionResult.fail(stack);
        }

        MorphMarkPlayerComponent.KEY.get(markTarget).setPending(
                morphling,
                sample.get().uuid(),
                sample.get().name(),
                markTarget.getGameProfile().getName()
        );
        sendMorphlingMessage(morphling, "message.sparkdlc.morphling.marked", markTarget.getGameProfile().getName());
        recordMark(morphling, markTarget, sample.get());

        if (!morphling.isCreative()) {
            stack.decrement(1);
        }
        return TypedActionResult.success(stack);
    }

    public static TypedActionResult<ItemStack> useDevice(ServerPlayerEntity morphling, ItemStack stack) {
        if (!canUseMorphItem(morphling)) {
            return TypedActionResult.fail(stack);
        }

        // Decree Mage 禁止变身: the Remote starts the morphs, so a bound user cannot press it, and a marked player who
        // is bound keeps the mark and is not morphed by this press. Read from where the user and the marked player
        // stand, never from a role. / 律令法师“禁止变身”：遥控器负责开始变形，因此受约束的使用者不能按下它；受约束的被标记玩家保留
        // 标记，这次按下不会让其变形。只读取使用者与被标记玩家所处的位置，从不读取职业。
        if (DecreeEntryGates.refuseMorph(morphling)) {
            return TypedActionResult.fail(stack);
        }
        int activated = 0;
        boolean forbidden = false;
        for (ServerPlayerEntity target : morphling.getServer().getPlayerManager().getPlayerList()) {
            MorphMarkPlayerComponent component = MorphMarkPlayerComponent.KEY.get(target);
            if (!component.isPending() || !component.isMarkedBy(morphling.getUuid())) {
                continue;
            }
            if (!GameFunctions.isPlayerPlayingAndAlive(target)
                    || !GameFunctions.isPlayerAliveAndSurvival(target)
                    || target.getUuid().equals(component.sampleUuid())) {
                component.clear();
                continue;
            }
            if (DecreeEntryGates.blocksMorph(target)) {
                forbidden = true;
                continue;
            }
            if (component.activate()) {
                activated++;
                recordTrigger(target, component);
            }
        }

        if (activated <= 0 && forbidden) {
            Decrees.notifyBlocked(morphling);
            return TypedActionResult.fail(stack);
        }
        if (activated <= 0) {
            sendMorphlingMessage(morphling, "message.sparkdlc.morphling.no_marks");
            return TypedActionResult.fail(stack);
        }

        sendMorphlingMessage(morphling, "message.sparkdlc.morphling.triggered");
        return TypedActionResult.success(stack);
    }

    public static void afterKill(
            ServerPlayerEntity victim,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason
    ) {
        recordBodyDisguiseIfNeeded(victim);
        rewardSelfMorphKill(victim, killer);
        rewardMarkedPlayerEvent(victim, killer);
        MorphMarkPlayerComponent.KEY.get(victim).clear();
    }

    public static List<ServerPlayerEntity> findActivePlayersDisguisedAs(ServerPlayerEntity samplePlayer) {
        List<ServerPlayerEntity> result = new ArrayList<>();
        if (!GameFunctions.isPlayerPlayingAndAlive(samplePlayer)
                || !GameFunctions.isPlayerAliveAndSurvival(samplePlayer)) {
            /*
             * 语音伪装只允许“仍然存活的采样玩家”驱动。
             * 如果采样来源是尸体或采样玩家之后死亡，旁观/死亡玩家说话不能再借活着的伪装者传进局内，
             * 否则会绕过局内信息隔离，把死亡玩家知道的内容泄露给存活玩家。
             */
            return result;
        }
        MinecraftServer server = samplePlayer.getServer();
        for (ServerPlayerEntity possibleDisguised : server.getPlayerManager().getPlayerList()) {
            MorphMarkPlayerComponent component = MorphMarkPlayerComponent.KEY.get(possibleDisguised);
            if (component.isActive()
                    && samplePlayer.getUuid().equals(component.sampleUuid())
                    && GameFunctions.isPlayerPlayingAndAlive(possibleDisguised)
                    && GameFunctions.isPlayerAliveAndSurvival(possibleDisguised)) {
                result.add(possibleDisguised);
            }
        }
        return result;
    }

    public static boolean hasSample(ItemStack stack) {
        return getSample(stack).isPresent();
    }

    public static Optional<UUID> sampleUuid(ItemStack stack) {
        return getSample(stack).map(SampleData::uuid);
    }

    public static String sampleNameForTooltip(ItemStack stack) {
        return getSample(stack).map(SampleData::name).orElse("");
    }

    /**
     * The one gate of the Morph Reagent and the Morph Remote: a living player in the round, whatever the role
     * (owner 2026-11-30: use never reads the role).
     * 变形试剂与变形遥控共用的唯一门槛：对局中存活的玩家，不论身份（所有者 2026-11-30：使用不再读取身份）。
     */
    private static boolean canUseMorphItem(ServerPlayerEntity player) {
        return GameFunctions.isPlayerPlayingAndAlive(player)
                && GameFunctions.isPlayerAliveAndSurvival(player);
    }

    private static boolean hasMorphDevice(ServerPlayerEntity player) {
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            if (player.getInventory().getStack(slot).isOf(SparkDlcItems.morphDevice())) {
                return true;
            }
        }
        return false;
    }

    private static SampleData sampleTarget(ServerPlayerEntity morphling, @Nullable Entity explicitTarget) {
        Entity target = explicitTarget != null ? explicitTarget : findLookedAtSampleTarget(morphling);
        if (target instanceof ServerPlayerEntity playerTarget && isValidLivingTarget(morphling, playerTarget)) {
            return new SampleData(playerTarget.getUuid(), playerTarget.getGameProfile().getName());
        }
        if (target instanceof PlayerBodyEntity body && !PartygoerCorpseComponent.isPartygoerCorpse(body)) {
            UUID bodyOwner = body.getPlayerUuid();
            return new SampleData(bodyOwner, resolvePlayerName(morphling.getServer(), bodyOwner));
        }
        return new SampleData(morphling.getUuid(), morphling.getGameProfile().getName());
    }

    private static ServerPlayerEntity findMarkTargetOrSelf(ServerPlayerEntity morphling, @Nullable Entity explicitTarget) {
        Entity target = explicitTarget != null ? explicitTarget : findLookedAtMarkTarget(morphling);
        if (target instanceof ServerPlayerEntity playerTarget && isValidLivingTarget(morphling, playerTarget)) {
            return playerTarget;
        }
        return morphling;
    }

    private static @Nullable Entity findLookedAtSampleTarget(ServerPlayerEntity morphling) {
        HitResult hitResult = ProjectileUtil.getCollision(
                morphling,
                entity -> (entity instanceof ServerPlayerEntity target && isValidLivingTarget(morphling, target))
                        || (entity instanceof PlayerBodyEntity && !PartygoerCorpseComponent.isPartygoerCorpse(entity)),
                MorphlingRules.REAGENT_TARGET_RANGE
        );
        return hitResult instanceof EntityHitResult entityHitResult ? entityHitResult.getEntity() : null;
    }

    private static @Nullable Entity findLookedAtMarkTarget(ServerPlayerEntity morphling) {
        HitResult hitResult = ProjectileUtil.getCollision(
                morphling,
                entity -> entity instanceof ServerPlayerEntity target && isValidLivingTarget(morphling, target),
                MorphlingRules.REAGENT_TARGET_RANGE
        );
        return hitResult instanceof EntityHitResult entityHitResult ? entityHitResult.getEntity() : null;
    }

    private static boolean isValidLivingTarget(ServerPlayerEntity morphling, ServerPlayerEntity target) {
        return target != morphling && DirectSkillTargeting.allows(morphling, target)
                && GameFunctions.isPlayerPlayingAndAlive(target)
                && GameFunctions.isPlayerAliveAndSurvival(target);
    }

    private static void rewardSelfMorphKill(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer) {
        if (killer == null || killer.getUuid().equals(victim.getUuid())) {
            return;
        }

        GameWorldComponent game = GameWorldComponent.KEY.get(killer.getWorld());
        if (!MorphlingRules.isMorphling(game.getRole(killer))) {
            return;
        }

        UUID currentDisguise = currentSelfDisguise(killer);
        if (currentDisguise == null) {
            return;
        }

        int reward = victim.getUuid().equals(currentDisguise)
                ? MorphlingRules.SELF_MORPH_TARGET_KILL_REWARD
                : MorphlingRules.SELF_MORPH_KILL_REWARD;
        PlayerShopComponent.KEY.get(killer).addToBalance(reward);
    }

    private static @Nullable UUID currentSelfDisguise(ServerPlayerEntity morphling) {
        MorphlingPlayerComponent originalMorph = MorphlingPlayerComponent.KEY.get(morphling);
        if (originalMorph.getMorphTicks() > 0 && originalMorph.disguise != null) {
            return originalMorph.disguise;
        }

        MorphMarkPlayerComponent reagentMorph = MorphMarkPlayerComponent.KEY.get(morphling);
        if (reagentMorph.isActive()) {
            return reagentMorph.sampleUuid();
        }
        return null;
    }

    private static void rewardMarkedPlayerEvent(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer) {
        if (killer != null && !killer.getUuid().equals(victim.getUuid())) {
            rewardMarkerForActivePlayer(killer);
        }
        rewardMarkerForActivePlayer(victim);
    }

    private static void rewardMarkerForActivePlayer(ServerPlayerEntity activePlayer) {
        MorphMarkPlayerComponent component = MorphMarkPlayerComponent.KEY.get(activePlayer);
        UUID markerUuid = component.markerUuid();
        if (!component.isActive() || markerUuid == null || markerUuid.equals(activePlayer.getUuid())) {
            // 试剂作用在 Morphling 自己身上时，只走“自我变形击杀奖励”，不再触发 +50 的旁路奖励。
            return;
        }

        ServerPlayerEntity marker = activePlayer.getServer().getPlayerManager().getPlayer(markerUuid);
        // The bounty is the Morphling's economy, like the self-morph bounty: another role that marks with a looted
        // reagent gets the morph, not the coins (owner 2026-11-30: the item works for any holder, the role keeps its pay).
        // 这笔奖励属于变形者的经济，与自我变形击杀奖励相同：其他身份用捡来的试剂标记只得到变形效果，得不到金币
        // （所有者 2026-11-30：物品谁持有谁能用，报酬仍归该身份）。
        if (marker != null && GameFunctions.isPlayerPlayingAndAlive(marker)
                && MorphlingRules.isMorphling(GameWorldComponent.KEY.get(marker.getWorld()).getRole(marker))) {
            PlayerShopComponent.KEY.get(marker).addToBalance(MorphlingRules.OTHER_MARK_EVENT_REWARD);
        }
    }

    private static void recordBodyDisguiseIfNeeded(ServerPlayerEntity victim) {
        MorphMarkPlayerComponent component = MorphMarkPlayerComponent.KEY.get(victim);
        if (!component.isActive() || component.sampleUuid() == null) {
            return;
        }
        MorphBodyDisguiseWorldComponent.KEY.get(victim.getServerWorld())
                .recordBodyDisguise(victim.getUuid(), component.sampleUuid(), component.sampleName());
    }

    private static @Nullable ShouldPunishGunShooter.PunishResult shouldPunishGunShooter(
            PlayerEntity shooter,
            PlayerEntity victim
    ) {
        MorphMarkPlayerComponent component = MorphMarkPlayerComponent.KEY.get(victim);
        if (!component.isActive()) {
            return null;
        }

        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        Role victimRole = game.getRole(victim);
        if (victimRole != null && victimRole.isInnocent()) {
            return ShouldPunishGunShooter.PunishResult.cancel();
        }
        return null;
    }

    private static Optional<SampleData> getSample(ItemStack stack) {
        NbtCompound root = root(stack);
        if (!root.containsUuid(SAMPLE_UUID_KEY)) {
            return Optional.empty();
        }
        String name = root.getString(SAMPLE_NAME_KEY);
        if (name == null || name.isBlank()) {
            name = root.getUuid(SAMPLE_UUID_KEY).toString().substring(0, 8);
        }
        return Optional.of(new SampleData(root.getUuid(SAMPLE_UUID_KEY), name));
    }

    private static void setSample(ItemStack stack, SampleData sample) {
        NbtCompound root = new NbtCompound();
        root.putUuid(SAMPLE_UUID_KEY, sample.uuid());
        root.putString(SAMPLE_NAME_KEY, sample.name());

        NbtCompound customData = new NbtCompound();
        customData.put(ROOT_KEY, root);
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(customData));
    }

    private static NbtCompound root(ItemStack stack) {
        NbtComponent component = stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT);
        NbtCompound data = component.copyNbt();
        return data.contains(ROOT_KEY, NbtElement.COMPOUND_TYPE) ? data.getCompound(ROOT_KEY) : new NbtCompound();
    }

    private static void sendMorphlingMessage(ServerPlayerEntity morphling, String key, Object... args) {
        Role role = GameWorldComponent.KEY.get(morphling.getWorld()).getRole(morphling);
        int color = role != null ? role.color() : 0xAA023D;
        morphling.sendMessage(Text.translatable(key, args).withColor(color), true);
    }

    private static String resolvePlayerName(MinecraftServer server, UUID uuid) {
        ServerPlayerEntity online = server.getPlayerManager().getPlayer(uuid);
        if (online != null) {
            return online.getGameProfile().getName();
        }
        return server.getUserCache()
                .getByUuid(uuid)
                .map(GameProfile::getName)
                .orElse(uuid.toString().substring(0, 8));
    }

    private static void recordSample(ServerPlayerEntity morphling, SampleData sample) {
        if (!(morphling.getWorld() instanceof ServerWorld serverWorld)) {
            return;
        }
        NbtCompound extra = new NbtCompound();
        extra.putUuid("sample", sample.uuid());
        extra.putString("sample_name", sample.name());
        GameRecordManager.recordGlobalEvent(
                serverWorld,
                RoleKitReplayFormatters.MORPH_REAGENT_SAMPLED,
                morphling,
                extra
        );
    }

    private static void recordMark(ServerPlayerEntity morphling, ServerPlayerEntity target, SampleData sample) {
        if (!(morphling.getWorld() instanceof ServerWorld serverWorld)) {
            return;
        }
        NbtCompound extra = new NbtCompound();
        extra.putUuid("sample", sample.uuid());
        extra.putString("sample_name", sample.name());
        extra.putUuid("target", target.getUuid());
        GameRecordManager.recordGlobalEvent(
                serverWorld,
                RoleKitReplayFormatters.MORPH_REAGENT_MARKED,
                morphling,
                extra
        );
    }

    private static void recordTrigger(ServerPlayerEntity target, MorphMarkPlayerComponent component) {
        if (!(target.getWorld() instanceof ServerWorld serverWorld) || component.sampleUuid() == null) {
            return;
        }
        NbtCompound extra = new NbtCompound();
        extra.putUuid("sample", component.sampleUuid());
        extra.putString("sample_name", component.sampleName());
        GameRecordManager.recordGlobalEvent(
                serverWorld,
                RoleKitReplayFormatters.MORPH_MARK_TRIGGERED,
                target,
                extra
        );
    }

    public record SampleData(UUID uuid, String name) {
    }
}
