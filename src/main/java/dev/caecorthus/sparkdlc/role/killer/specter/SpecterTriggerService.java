package dev.caecorthus.sparkdlc.role.killer.specter;

import dev.caecorthus.sparkdlc.role.special.wraith.WraithStateService;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import java.util.UUID;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Ghost trigger effect, server-authoritative:
 * <ul>
 *   <li>Drains 30 sanity from a victim with an effective real bar ({@link SpecterRules#hasRealSanity}). It is a plain
 *       subtraction like {@code AbyssSuppression.drainSanity}: a bar already below 0 is never raised, and reaching
 *       Wathe's -100% floor is a normal (unattributed) mental breakdown.</li>
 *   <li>Sets the placer's skill one (mark and shriek) ready at once, never the Otherworld (owner 2026-12-14). Then,
 *       if the placer is still a living Specter who could cast skill one now and it is ready (no active mark), marks
 *       the victim for the normal 10 s through the shriek target gate and the faction core. Pressing G then shrieks
 *       exactly as after a manual mark. A running mark is kept and the victim is not marked. A placer of another role
 *       (owner 2026-11-30: whoever holds the trigger can place it) has no such skill, so neither step does anything
 *       for them; every other effect here is the same for any placer. Stepping on one's own trigger refreshes but never
 *       marks oneself.</li>
 *   <li>Grants cowardice to living, non-Wraith participants outside the killer team (non-Conscience killers +
 *       Impostors) that have no effective real bar, and to the Savior.</li>
 *   <li>A kind trigger (owner 2026-12-15, the item a Specter holding Conscience buys) keeps only the second step. In
 *       place of the others it restores 30 sanity, gives Night Vision and Speed I for 10 s, and makes the victim
 *       Brave ({@link SpecterEffects}); a Specter is healed but never becomes Brave, since the braves are what feeds
 *       and hunts her. Which of the two it is comes with the item, never from the placer.</li>
 * </ul>
 * 鬼魂触发器效果，服务端权威：对拥有有效真实理智条（{@link SpecterRules#hasRealSanity}）的踩中者扣除 30 理智，与
 * {@code AbyssSuppression.drainSanity} 一样是单纯相减：已低于 0 的理智绝不会被抬高，降至 Wathe 的 -100% 下限即为正常的
 * （不记功）精神崩溃。放置者的技能一（标记与尖啸）立即就绪，里世界不刷新（所有者 2026-12-14）；随后若放置者仍是存活且
 * 此刻能施放技能一的幽魂，并且技能一可用（没有进行中的标记），经尖啸目标门槛与阵营核心按正常 10 秒标记该玩家，之后按 G
 * 即正常尖啸；进行中的标记保持不变，踩中者不被标记。其他身份的放置者（所有者 2026-11-30：谁持有触发器谁就能放置）没有这项
 * 技能，两步对其都不起作用；这里的其余效果对任何放置者都相同。踩中自己的触发器会刷新，但绝不标记自己。杀手队（非善良杀手 + 内鬼）以外、没有有效真实理智条的存活
 * 非冤魂参与者获得怯懦，救世主同样获得怯懦。善良鬼魂触发器（所有者 2026-12-15，持有善良的幽魂购买的那一种）只保留技能一那一步，
 * 其余改为：恢复 30 理智，给予 10 秒夜视与速度 I，并让踩中者变得勇敢（{@link SpecterEffects}）；幽魂踩中只会被治愈，不会变得勇敢，
 * 因为勇敢者正是为她提供护盾并追猎她的人。是哪一种由物品决定，从不读取放置者。
 */
public final class SpecterTriggerService {
    private SpecterTriggerService() {
    }

    public static void applyTrigger(ServerPlayerEntity victim, @Nullable UUID ownerUuid, boolean kind) {
        if (kind) {
            applyKindness(victim);
            applyOwnerSkill(victim, ownerUuid);
            return;
        }
        drainSanity(victim);
        applyOwnerSkill(victim, ownerUuid);
        applyCowardice(victim);
        applyHallucination(victim);
    }

    private static void applyKindness(ServerPlayerEntity victim) {
        SpecterRules.restoreSanity(victim, SpecterRules.KIND_TRIGGER_SANITY);
        int ticks = SpecterRules.KIND_TRIGGER_EFFECT_TICKS;
        victim.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, ticks, 0, true, false, true));
        victim.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, ticks, 0, true, false, true));
        if (GameFunctions.isPlayerPlayingAndAlive(victim)
                && !WraithStateService.isActive(victim)
                && !SpecterRules.isSpecter(GameWorldComponent.KEY.get(victim.getServerWorld()).getRole(victim))) {
            SpecterEffects.grantBrave(victim);
        }
    }

    private static void drainSanity(ServerPlayerEntity victim) {
        if (!SpecterRules.hasRealSanity(victim)) {
            return;
        }
        // Never raises a negative bar (Wathe allows -100%). / 绝不抬高已为负的理智（Wathe 允许 -100%）。
        PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(victim);
        mood.setMood(mood.getMood() - SpecterRules.TRIGGER_SANITY_DRAIN / 100.0F);
    }

    private static void applyOwnerSkill(ServerPlayerEntity victim, @Nullable UUID ownerUuid) {
        if (ownerUuid == null || victim.getServer() == null) {
            return;
        }
        ServerPlayerEntity owner = victim.getServer().getPlayerManager().getPlayer(ownerUuid);
        if (owner == null) {
            return;
        }
        // Every firing refreshes, also on the placer's own step (owner 2026-12-14, taken literally: she paid for it and
        // suffers it); first, so the mark below finds skill one ready. / 每次触发都刷新，放置者自己踩中也一样（所有者
        // 2026-12-14，按字面执行：触发器是她买的，效果她也承受）；先刷新，下面的标记才会看到技能一已就绪。
        SpecterSkillService.refreshFromTrigger(owner);
        // The Specter stepping on their own trigger never marks themselves. / 幽魂踩自己的触发器不标记自己。
        if (owner != victim) {
            SpecterSkillService.markFromTrigger(owner, victim);
        }
    }

    private static void applyCowardice(ServerPlayerEntity victim) {
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getServerWorld());
        Role role = game.getRole(victim);
        if (role == null
                || !GameFunctions.isPlayerPlayingAndAlive(victim)
                || WraithStateService.isActive(victim)
                || SpecterRules.isEffectiveKiller(victim)) {
            return;
        }
        if (!SpecterRules.hasRealSanity(victim) || isSaviorRole(role)) {
            SpecterCowardiceComponent.KEY.get(victim).grant();
        }
    }

    /**
     * Role-id check for the Savior ({@code sparkdlc:savior}), written while that role only existed in the then-open
     * PR #200 (feat/savior-role): matching by id kept the Specter code free of the Savior class and failed closed
     * while the role was not registered (the id never matched, so nobody gained cowardice through this branch).
     * 救世主（{@code sparkdlc:savior}）的职业 ID 判定，写于该职业仍只存在于当时未合并的 PR #200（feat/savior-role）时：
     * 按 ID 匹配使幽魂代码不依赖救世主类，并在该职业未注册时失败关闭（ID 永不匹配，没有人会经此分支获得怯懦）。
     */
    private static boolean isSaviorRole(@Nullable Role role) {
        return role != null && Identifier.of("sparkdlc", "savior").equals(role.identifier());
    }

    /** Two seconds of blindness and Slowness II, a private cave sound, and the floating visage in front. / 2 秒失明与缓慢 II、仅本人可闻的洞穴音、面前浮空幻影。 */
    private static void applyHallucination(ServerPlayerEntity victim) {
        victim.addStatusEffect(new StatusEffectInstance(
                StatusEffects.BLINDNESS,
                GhostVisageEntity.LIFETIME_TICKS,
                0,
                true,
                false,
                true
        ));
        victim.addStatusEffect(new StatusEffectInstance(
                StatusEffects.SLOWNESS,
                GhostVisageEntity.LIFETIME_TICKS,
                1,
                true,
                false,
                true
        ));
        // AMBIENT_CAVE picks one of the vanilla cave sounds at random. Player-only packet. / 随机洞穴音，仅本人收包。
        victim.playSoundToPlayer(SoundEvents.AMBIENT_CAVE.value(), SoundCategory.AMBIENT, 1.0F, 1.0F);
        spawnVisage(victim);
    }

    private static void spawnVisage(ServerPlayerEntity victim) {
        ServerWorld world = victim.getServerWorld();
        float yaw = victim.getYaw();
        double x = victim.getX() - Math.sin(Math.toRadians(yaw)) * 2.0D;
        double z = victim.getZ() + Math.cos(Math.toRadians(yaw)) * 2.0D;
        GhostVisageEntity visage = new GhostVisageEntity(SpecterEntities.ghostVisage(), world);
        visage.setViewer(victim);
        // Spawned at the player's feet height; the visage keeps gravity and block collision, so it stands on the floor.
        // 在玩家脚部高度生成；幻影保留重力与方块碰撞，因此会站在地面上。
        visage.refreshPositionAndAngles(
                x,
                victim.getY(),
                z,
                GhostVisageEntity.facingYaw(yaw),
                0.0F
        );
        world.spawnEntity(visage);
    }
}
