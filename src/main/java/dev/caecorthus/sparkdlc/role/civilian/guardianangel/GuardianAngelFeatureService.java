package dev.caecorthus.sparkdlc.role.civilian.guardianangel;

import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.item.ceremonialsword.CeremonialSwordProtectionPolicy;
import dev.caecorthus.sparkdlc.item.rope.RopeShieldPolicy;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.component.WraithPlayerComponent;
import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.ClassicProtection;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.util.ServerDisconnectCleanup;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.api.event.BlackoutEffect;
import dev.doctor4t.wathe.api.event.KillPlayer;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.index.WatheSounds;
import dev.doctor4t.wathe.record.GameRecordEvent;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.replay.ReplayGenerator;
import dev.doctor4t.wathe.record.replay.ReplayRegistry;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server authority for Guardian Angel promotion, targeting, shielding, protection, and replay.
 * 守护天使晋升、瞄准、护盾、保护与回放的服务端权威入口。
 */
public final class GuardianAngelFeatureService {
    public static final Identifier SHIELD_ACTIVATED_EVENT = SparkDLC.id("guardian_shield_activated");
    /**
     * The shield as a protection (a shield of {@code attack.api.Protections}). Not saved, not on the wire.
     * 护盾作为一项保护（{@code attack.api.Protections} 的护盾）。不保存，也不上线路。
     */
    public static final Identifier SHIELD_PROTECTION = SparkDLC.id("guardian_angel_shield");

    private static final Map<UUID, UUID> SHIELD_OWNERS_BY_TARGET = new ConcurrentHashMap<>();
    private static boolean registered;

    private GuardianAngelFeatureService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        BlackoutEffect.BEFORE.register(GuardianAngelFeatureService::beforeBlackout);
        // The shield's classic kill hook, in its old place among the BEFORE listeners: the rule below, asked through the
        // classic adapter. / 护盾在原模式下的击杀钩子，位于 BEFORE 监听中原来的位置：经原模式适配器询问下方的规则。
        KillPlayer.BEFORE.register(ClassicProtection.before(SHIELD_PROTECTION));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> clearReconnectedTarget(handler.player));
        ServerDisconnectCleanup.register((player, server) -> clearDisconnectedTarget(player));
        ReplayRegistry.registerSkillFormatter(GuardianAngelRules.SKILL_ID, GuardianAngelFeatureService::formatSkillUse);
        ReplayRegistry.registerGlobalEventFormatter(
                SHIELD_ACTIVATED_EVENT,
                GuardianAngelFeatureService::formatShieldActivation
        );
    }

    public static void initializeForPromotion(ServerPlayerEntity player, Role role) {
        detachPlayer(player);
        if (!GuardianAngelRules.isGuardianAngel(role)) {
            return;
        }
        GuardianAngelPlayerComponent.KEY.get(player).initializeForPromotion();
        player.removeStatusEffect(StatusEffects.BLINDNESS);
    }

    /** Clears owner state on role exit while an applied target effect finishes independently. / 身份退出时清除持有者状态，但已施加的目标效果独立结束。 */
    public static void detachPlayer(ServerPlayerEntity player) {
        GuardianAngelPlayerComponent component = GuardianAngelPlayerComponent.KEY.get(player);
        UUID targetUuid = component.getShieldTargetUuid();
        if (targetUuid != null) {
            SHIELD_OWNERS_BY_TARGET.put(targetUuid, player.getUuid());
        }
        component.clear();
    }

    /** Round cleanup removes both detached shields and still-owned shields. / 回合清理会移除已脱离和仍由持有者追踪的全部护盾。 */
    public static void clearRoundPlayer(ServerPlayerEntity player) {
        UUID playerUuid = player.getUuid();
        GuardianAngelPlayerComponent component = GuardianAngelPlayerComponent.KEY.get(player);
        UUID trackedTargetUuid = component.getShieldTargetUuid();
        if (trackedTargetUuid != null) {
            removeTargetEffect(player, trackedTargetUuid);
        }
        for (Map.Entry<UUID, UUID> entry : new ArrayList<>(SHIELD_OWNERS_BY_TARGET.entrySet())) {
            if (playerUuid.equals(entry.getValue())) {
                removeTargetEffect(player, entry.getKey());
                SHIELD_OWNERS_BY_TARGET.remove(entry.getKey(), playerUuid);
            }
        }
        if (player.hasStatusEffect(GuardianAngelEffects.guardianShield())) {
            player.removeStatusEffect(GuardianAngelEffects.guardianShield());
        }
        SHIELD_OWNERS_BY_TARGET.remove(playerUuid);
        component.clear();
    }

    /**
     * Keeps the target mapping while either endpoint is offline; the shield remains a target-owned ten-second effect.
     * 任一端离线时保留目标映射；护盾仍由目标身上的十秒效果独立维持。
     */
    static void validateShieldTarget(
            ServerPlayerEntity owner,
            GuardianAngelPlayerComponent component
    ) {
        UUID targetUuid = component.getShieldTargetUuid();
        if (targetUuid == null) {
            return;
        }
        ServerPlayerEntity target = owner.getServer().getPlayerManager().getPlayer(targetUuid);
        if (target == null) {
            SHIELD_OWNERS_BY_TARGET.put(targetUuid, owner.getUuid());
            return;
        }
        if (!target.hasStatusEffect(GuardianAngelEffects.guardianShield())) {
            component.clearShieldTarget(targetUuid);
            SHIELD_OWNERS_BY_TARGET.remove(targetUuid, owner.getUuid());
            return;
        }
        SHIELD_OWNERS_BY_TARGET.put(targetUuid, owner.getUuid());
    }

    /** Packet payload is empty; all role, cooldown, and raycast decisions are recomputed here. / 数据包为空；身份、冷却与射线均在此重新判定。 */
    public static void use(ServerPlayerEntity caster) {
        GameWorldComponent game = GameWorldComponent.KEY.get(caster.getServerWorld());
        WraithPlayerComponent wraith = WraithPlayerComponent.KEY.get(caster);
        GuardianAngelPlayerComponent component = GuardianAngelPlayerComponent.KEY.get(caster);
        if (!GuardianAngelRules.canUse(
                game.isRunning(),
                wraith.isActive(),
                wraith.isPromoted(),
                game.getRole(caster),
                component.getCooldownTicks()
        ) || component.hasActiveShieldTarget()) {
            return;
        }

        ServerPlayerEntity target = GuardianAngelTargeting.findAimedPlayer(caster);
        if (target == null) {
            return;
        }
        if (target.hasStatusEffect(GuardianAngelEffects.guardianShield())) {
            caster.sendMessage(Text.translatable("message.sparkdlc.guardian_angel.already_shielded"), true);
            return;
        }
        if (!GuardianAngelTargeting.isValidDirectTarget(caster, target)) {
            return;
        }

        target.addStatusEffect(new StatusEffectInstance(
                GuardianAngelEffects.guardianShield(),
                GuardianAngelRules.SHIELD_DURATION_TICKS,
                0,
                false,
                false,
                false
        ));
        if (!component.assignShield(target.getUuid())) {
            target.removeStatusEffect(GuardianAngelEffects.guardianShield());
            return;
        }
        SHIELD_OWNERS_BY_TARGET.put(target.getUuid(), caster.getUuid());
        GameRecordManager.recordSkillUse(caster, GuardianAngelRules.SKILL_ID, target, null);
    }

    private static @Nullable BlackoutEffect.BlackoutResult beforeBlackout(
            ServerPlayerEntity player,
            int durationTicks
    ) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getServerWorld());
        WraithPlayerComponent wraith = WraithPlayerComponent.KEY.get(player);
        return GuardianAngelRules.blocksBlackout(
                game.isRunning(),
                wraith.isActive(),
                wraith.isPromoted(),
                GuardianAngelRules.isGuardianAngel(game.getRole(player))
        ) ? BlackoutEffect.BlackoutResult.cancel() : null;
    }

    /**
     * Registers the Guardian Angel's shield as a protection ({@link #answer}). Called once, from
     * {@code SparkDLC#registerProtections}, which decides its place in the order.
     * 把守护天使的护盾注册为一项保护（{@link #answer}）。只由 {@code SparkDLC#registerProtections} 调用一次，由它决定其在顺序中的
     * 位置。
     */
    public static void registerShield() {
        Protections.registerShield(SHIELD_PROTECTION, GuardianAngelFeatureService::answer);
    }

    /**
     * The shield's answer to an attack, the same in both damage modes (owner 2026-11-30: a shield takes one whole
     * attack, whatever its size): {@code absorbed} once {@link #absorb} has spent it, otherwise {@code pass}. One
     * layer, which a piercing attack gets through (the AXMC, the Dream's brewed strength, one of the Savior's
     * settlements); the Ceremonial Sword spends it and goes on: {@code spent}. On the pool the landing asks it before
     * the hit lands; in classic mode its {@code KillPlayer.BEFORE} hook asks it through {@link ClassicProtection}, which
     * stands down in the kill of an attack already answered and does the piercing.
     * 护盾对一次攻击的答复，两种伤害模式相同（所有者 2026-11-30：护盾承受一整次攻击，无论大小）：{@link #absorb} 将其消耗后答复
     * {@code absorbed}，否则答复 {@code pass}。它只有一层，带穿透的攻击可以穿过（AXMC、巨幕的药水力量、救世主的一次结算）；
     * 仪礼剑消耗它后继续：答复 {@code spent}。血量池在受击落下前询问它；原模式下其 {@code KillPlayer.BEFORE} 钩子经
     * {@link ClassicProtection} 询问它，适配器会在已作答攻击的击杀中让位，并负责穿透。
     */
    public static ProtectionAnswer answer(Attack attack) {
        if (!absorb(attack.victim(), attack.killer(), attack.deathReason())) {
            return ProtectionAnswer.pass();
        }
        return CeremonialSwordProtectionPolicy.pierces(attack.deathReason()) ? ProtectionAnswer.spent()
                : ProtectionAnswer.absorbed();
    }

    /**
     * The shield's absorb, what its rule spends: when {@code victim} carries the shield and
     * {@code deathReason} is one it blocks ({@link GuardianAngelRules#shouldBlockDeath}), the effect is removed, the
     * owner's target entry cleared, the psycho-armour sound played to everyone near and the activation recorded;
     * true. False, with nothing spent, during the victim's Last Escape window and for the rope ("不破盾").
     * 护盾的吸收逻辑，即其规则所消耗的：{@code victim} 带有护盾且 {@code deathReason} 是它能挡的死因
     * （{@link GuardianAngelRules#shouldBlockDeath}）时，移除效果、清除持有者的目标条目、向附近所有人播放疯魔护甲音效并记录触发；
     * 返回 true。受害者处于绝境逃生窗口时以及对绳索（「不破盾」）返回 false，不消耗任何东西。
     */
    private static boolean absorb(ServerPlayerEntity victim, @Nullable ServerPlayerEntity killer, Identifier deathReason) {
        if (SparkTraitsApi.isLastEscapeActive(victim)) {
            return false;
        }
        // Rope seam ("不破盾"): the strangle passes this shield without spending it. / 绳索接缝（「不破盾」）：勒杀穿过该护盾且不消耗它。
        if (RopeShieldPolicy.passesShields(deathReason)) {
            return false;
        }
        if (!victim.hasStatusEffect(GuardianAngelEffects.guardianShield())
                || !GuardianAngelRules.shouldBlockDeath(deathReason)) {
            return false;
        }

        victim.removeStatusEffect(GuardianAngelEffects.guardianShield());
        UUID ownerUuid = findOwnerUuid(victim);
        ServerPlayerEntity owner = ownerUuid == null
                ? null
                : victim.getServer().getPlayerManager().getPlayer(ownerUuid);
        if (owner != null) {
            GuardianAngelPlayerComponent.KEY.get(owner).clearShieldTarget(victim.getUuid());
        }
        SHIELD_OWNERS_BY_TARGET.remove(victim.getUuid());

        victim.getServerWorld().playSound(
                null,
                victim.getBlockPos(),
                WatheSounds.ITEM_PSYCHO_ARMOUR,
                SoundCategory.MASTER,
                5.0F,
                1.0F
        );
        recordShieldActivation(victim, owner, ownerUuid, deathReason);
        return true;
    }

    private static @Nullable UUID findOwnerUuid(ServerPlayerEntity victim) {
        UUID mapped = SHIELD_OWNERS_BY_TARGET.get(victim.getUuid());
        if (mapped != null) {
            return mapped;
        }
        for (ServerPlayerEntity candidate : victim.getServer().getPlayerManager().getPlayerList()) {
            if (victim.getUuid().equals(GuardianAngelPlayerComponent.KEY.get(candidate).getShieldTargetUuid())) {
                return candidate.getUuid();
            }
        }
        return null;
    }

    private static void recordShieldActivation(
            ServerPlayerEntity victim,
            @Nullable ServerPlayerEntity owner,
            @Nullable UUID ownerUuid,
            Identifier deathReason
    ) {
        NbtCompound data = new NbtCompound();
        if (ownerUuid != null) {
            data.putUuid("actor", ownerUuid);
        }
        data.putUuid("target", victim.getUuid());
        data.putString("death_reason", deathReason.toString());
        GameRecordManager.recordGlobalEvent(victim.getServerWorld(), SHIELD_ACTIVATED_EVENT, owner, data);
    }

    private static void clearDisconnectedTarget(ServerPlayerEntity player) {
        if (player.hasStatusEffect(GuardianAngelEffects.guardianShield())) {
            clearTargetShield(player);
        }
    }

    private static void clearReconnectedTarget(ServerPlayerEntity player) {
        // Status-effect durations pause while offline; never let reconnect extend a ten-second shield.
        // 状态效果离线时会暂停计时；重连不得延长十秒护盾。
        if (player.hasStatusEffect(GuardianAngelEffects.guardianShield())) {
            clearTargetShield(player);
        }
    }

    private static void clearTargetShield(ServerPlayerEntity target) {
        target.removeStatusEffect(GuardianAngelEffects.guardianShield());
        UUID ownerUuid = SHIELD_OWNERS_BY_TARGET.remove(target.getUuid());
        if (ownerUuid == null) {
            return;
        }
        ServerPlayerEntity owner = target.getServer().getPlayerManager().getPlayer(ownerUuid);
        if (owner != null) {
            GuardianAngelPlayerComponent.KEY.get(owner).clearShieldTarget(target.getUuid());
        }
    }

    private static void removeTargetEffect(ServerPlayerEntity owner, UUID targetUuid) {
        ServerPlayerEntity target = owner.getServer().getPlayerManager().getPlayer(targetUuid);
        if (target != null) {
            target.removeStatusEffect(GuardianAngelEffects.guardianShield());
        }
    }

    private static @Nullable Text formatSkillUse(
            GameRecordEvent event,
            GameRecordManager.MatchRecord match,
            ServerWorld world
    ) {
        NbtCompound data = event.data();
        if (!data.containsUuid("actor") || !data.containsUuid("target")) {
            return null;
        }
        var playerInfo = ReplayGenerator.getPlayerInfoCache(match);
        return Text.translatable(
                "replay.skill.sparkdlc.guardian_angel.guardian",
                ReplayGenerator.formatPlayerName(data.getUuid("actor"), playerInfo),
                ReplayGenerator.formatPlayerName(data.getUuid("target"), playerInfo)
        );
    }

    private static @Nullable Text formatShieldActivation(
            GameRecordEvent event,
            GameRecordManager.MatchRecord match,
            ServerWorld world
    ) {
        NbtCompound data = event.data();
        if (!data.containsUuid("target")) {
            return null;
        }
        var playerInfo = ReplayGenerator.getPlayerInfoCache(match);
        Text target = ReplayGenerator.formatPlayerName(data.getUuid("target"), playerInfo);
        if (!data.containsUuid("actor")) {
            return Text.translatable("replay.global.sparkdlc.guardian_shield_activated.no_owner", target);
        }
        return Text.translatable(
                "replay.global.sparkdlc.guardian_shield_activated",
                ReplayGenerator.formatPlayerName(data.getUuid("actor"), playerInfo),
                target
        );
    }
}
