package dev.caecorthus.sparkdlc.role.killer.specter;

import dev.caecorthus.sparkdlc.skill.api.DirectSkillTargeting;

import dev.caecorthus.sparkdlc.faction.api.FactionIds;
import dev.caecorthus.sparkdlc.faction.api.SparkFactionApi;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesSilenceBridge;
import dev.caecorthus.sparkdlc.compat.noellesroles.NoellesTaotieSeekerBridge;
import dev.caecorthus.sparkdlc.health.hitbox.PlayerHitVolumes;
import dev.caecorthus.sparkdlc.trait.api.TraitIds;
import dev.caecorthus.sparkdlc.role.killer.ninja.NinjaGrappleService;
import dev.caecorthus.sparkdlc.role.special.wraith.WraithStateService;
import dev.caecorthus.sparkdlc.role.witch.abysslistener.AbyssSuppression;
import dev.doctor4t.wathe.api.Role;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameFunctions;
import net.minecraft.server.network.ServerPlayerEntity;
import java.util.Optional;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * Specter (幽魂) tuning, role predicate, the shared caster gate and the side-neutral mark target filter.
 * 幽魂的数值、职业判定、共用的施放者门槛，以及两端通用的标记目标过滤。
 */
public final class SpecterRules {
    public static final Identifier ROLE_ID = SparkDLC.id("specter");
    // Dried blood: dark red with reduced saturation. / 干涸血迹：低饱和暗红。
    public static final int COLOR = 0x8A4236;
    // Sanity-band outline colours: low band deep purple #51217A (PR #30; it was the owner's 25.png blue #485FAD),
    // mid band #05AC99 from the owner's 50.png.
    // 理智区间描边颜色：低理智为深紫色 #51217A（PR #30；此前为所有者 25.png 的蓝色 #485FAD），中间区间 #05AC99 取自所有者的 50.png。
    public static final float LOW_SANITY_THRESHOLD = 35.0F;
    public static final float MID_SANITY_THRESHOLD = 50.0F;
    public static final float KILL_BOUNTY_SANITY_THRESHOLD = 50.0F;
    public static final int LOW_SANITY_KILL_BOUNTY = 75;
    public static final int LOW_SANITY_COLOR = 0x51217A;
    public static final int MID_SANITY_COLOR = 0x05AC99;
    public static final int OUTLINE_PRIORITY = 300;
    // Low-sanity players see the invisible Specter in the role colour; outrank generic faction outlines.
    // 低理智玩家看到的隐身幽魂使用职业色描边，优先级高于通用阵营描边。
    public static final int LOW_SANITY_SPECTER_OUTLINE_PRIORITY = 900;
    // Cowardice: blue-purple outline in the Specter's view, between the mark and the sanity bands.
    // 怯懦：幽魂视角的蓝紫色描边，优先级在标记与理智区间之间。
    public static final int COWARDICE_COLOR = 0x6A5ACD;
    public static final int COWARDICE_OUTLINE_PRIORITY = 500;
    // The marked target's outline uses the role colour and outranks the sanity bands.
    // 被标记者描边使用职业色，优先级高于理智区间。
    public static final int MARK_OUTLINE_PRIORITY = 1_000;
    public static final double MARK_RANGE = 3.0D;
    // Owner decision: 10 s mark, 45 s initial cooldown, 45 s cooldown after the shriek; an expired mark costs nothing.
    // 所有者决定：标记 10 秒，开局冷却 45 秒，尖啸后冷却 45 秒；标记自然过期不进入冷却。
    public static final int MARK_DURATION_TICKS = 10 * 20;
    public static final int INITIAL_COOLDOWN_TICKS = 45 * 20;
    public static final int SHRIEK_COOLDOWN_TICKS = 45 * 20;
    /**
     * Replay skill ids, also the {@code canAffectPlayer} action ids of the mark (manual or by a ghost
     * trigger) and the shriek, so Wraith, Vendetta, Rift occupant and Knight duel policies answer them.
     * 回放技能 id，同时也是标记（手动或经鬼魂触发器）与尖啸的 {@code canAffectPlayer} 行为 id，
     * 使冤魂、仇杀客、裂隙门内与骑士决斗策略可以作答。
     */
    public static final Identifier MARK_SKILL_ID = SparkDLC.id("specter_mark");
    public static final Identifier SHRIEK_SKILL_ID = SparkDLC.id("specter_shriek");
    /**
     * {@code canAffectPlayer} action id for the fear levels a shriek spreads around the marked player.
     * 尖啸向被标记者周围施加恐惧层数时使用的 {@code canAffectPlayer} 行为 id。
     */
    public static final Identifier FEAR_ACTION_ID = SparkDLC.id("specter_fear");
    public static final Identifier OTHERWORLD_SKILL_ID = SparkDLC.id("specter_otherworld_skill");
    // Fear: up to 3 levels; level 1/2 drain every 10 s, level 3 every 5 s; one level decays every 60 s; sanity floor 5.
    // 恐惧：最多 3 层；1/2 层每 10 秒扣 san，3 层每 5 秒；每 60 秒掉 1 层；理智最低扣到 5。
    public static final int FEAR_MAX_LEVEL = 3;
    // Ghost trigger: -30 sanity, then cowardice for non-killer fake-mood roles and the Savior.
    // 鬼魂触发器：扣 30 理智；非杀手队的虚假理智职业与救世主获得怯懦。
    public static final float TRIGGER_SANITY_DRAIN = 30.0F;
    // Kind ghost trigger (owner 2026-12-15): +30 sanity, then Night Vision and Speed I for 10 s, and Brave.
    // 善良鬼魂触发器（所有者 2026-12-15）：回 30 理智，给予 10 秒夜视与速度 I，以及勇敢。
    public static final float KIND_TRIGGER_SANITY = 30.0F;
    public static final int KIND_TRIGGER_EFFECT_TICKS = 10 * 20;
    public static final int FEAR_DECAY_TICKS = 60 * 20;
    public static final float FEAR_MIN_SANITY = 5.0F;
    // Skill two (Otherworld): unlock 120 s after role assignment, 30 s active, 120 s cooldown counted from the end.
    // 技能二（里世界）：分配职业后 120 秒解锁，持续 30 秒，冷却 120 秒从结束时开始算。
    public static final int SECOND_SKILL_UNLOCK_TICKS = 120 * 20;
    public static final int SECOND_SKILL_DURATION_TICKS = 30 * 20;
    public static final int SECOND_SKILL_COOLDOWN_TICKS = 120 * 20;
    // Speed II equivalent as a movement-speed attribute modifier (+40%), removed when the window ends.
    // 速度 II 用移速属性修饰符实现（+40%），窗口结束时移除。
    public static final Identifier SECOND_SKILL_SPEED_MODIFIER_ID = SparkDLC.id("specter_otherworld_speed");
    public static final double SECOND_SKILL_SPEED_BONUS = 0.40D;
    // Opening shields: 3 layers per alive low-sanity player. Shields clear with the window.
    // 开启护盾：每个存活的低理智玩家提供 3 层，窗口结束时清空。
    public static final int SECOND_SKILL_SHIELD_PER_LOW_SANITY = 3;
    // The kind Otherworld (owner 2026-12-15): 2 layers per living Brave player instead, 20 sanity to each of them every
    // 5 s, and everyone else sees its Specter within 10 blocks.
    // 善良里世界（所有者 2026-12-15）：改为每个存活的勇敢玩家 2 层护盾，每 5 秒给他们各回 20 理智，其他人能看到 10 格内的幽魂。
    public static final int KIND_SHIELD_PER_BRAVE = 2;
    public static final int KIND_RESTORE_INTERVAL_TICKS = 5 * 20;
    public static final float KIND_RESTORE_SANITY = 20.0F;
    public static final double KIND_OUTLINE_RANGE = 10.0D;
    /**
     * One of the Peachwood Sword's four cuts on the body-health pool, vanilla points (owner's damage sheet,
     * 2026-11-30: {@code peachwood_sword.hit = 5}, 50 body points; owner 2026-11-30: four cuts per full-charge hit,
     * each its own hit, each first taken by an Otherworld layer if one is left): the sword's attack-damage attribute,
     * read from the stack ({@code health.MeleeAttackDamage}). / 部位血量池上桃木剑四刀中的一刀，原版点数
     * （所有者伤害表，2026-11-30：{@code peachwood_sword.hit = 5}，即 50 部位点；所有者 2026-11-30：每次满蓄力攻击四刀，每刀是
     * 单独的一次受击，若还有里世界护盾层则先被一层接下）：即桃木剑的攻击伤害属性，从物品堆读取（{@code health.MeleeAttackDamage}）。
     */
    public static final float PEACHWOOD_CUT_DAMAGE = 5.0F;
    // The HUD colour was chosen so that blending it 1:1 with 0x2F2F2F gave the old role colour 0x6B2F2F; the role colour
    // moved to 0x8A4236 on 2026-12-07 (too close to NoellesRoles' Serial Killer), the HUD colour stayed.
    // HUD 颜色原本按与 0x2F2F2F 1:1 平均正好得到旧职业色 0x6B2F2F；2026-12-07 职业色改为 0x8A4236（与 NoellesRoles
    // 连环杀手过近），HUD 颜色未变。
    public static final int PRIMARY_HUD_COLOR = 0xA72F2F;

    private SpecterRules() {
    }

    public static boolean isSpecter(@Nullable Role role) {
        return role != null && ROLE_ID.equals(role.identifier());
    }

    /**
     * A Specter holding Conscience (owner 2026-12-15): it heals where the plain one harms. Conscience is synced only to
     * its owner, so a client may ask this only about the local player; for anyone else it reads
     * {@code SpecterOtherworldComponent.isKind}.
     * 持有善良的幽魂（所有者 2026-12-15）：普通幽魂伤害人的地方，它改为治愈。善良只同步给本人，因此客户端只能就本地玩家询问；
     * 对其他人改读 {@code SpecterOtherworldComponent.isKind}。
     */
    public static boolean isKind(PlayerEntity specter) {
        return isSpecter(GameWorldComponent.KEY.get(specter.getWorld()).getRole(specter))
                && SparkTraitsApi.hasActiveTrait(specter, TraitIds.CONSCIENCE);
    }

    /**
     * Whether a held Peachwood Sword is kept and may strike (owner 2026-12-01, an item is never bound to a role):
     * the Otherworld window is open and the holder is a living participant. Nothing about who the holder is (role,
     * faction, cowardice, sanity) is asked; those decide only who the window hands a sword to
     * ({@code SpecterPeachwoodService.earnsSword}). The sword's target rule is unchanged: only the Specter.
     * 手中的桃木剑是否得以保留并可以出击（所有者 2026-12-01，物品永远不绑定角色）：里世界窗口开启，且持有者是存活的参与者。
     * 不询问持有者是谁（职业、阵营、怯懦、理智）；这些只决定窗口把剑发给谁（{@code SpecterPeachwoodService.earnsSword}）。
     * 桃木剑的目标规则不变：只能命中幽魂。
     */
    public static boolean peachwoodSwordWorks(boolean otherworldOpen, boolean livingHolder) {
        return otherworldOpen && livingHolder;
    }

    /**
     * Server caster gate shared by skill one and the Otherworld (Dominator {@code mayCast} pattern): an ACTIVE round,
     * the raw Specter role, alive and playing, not spectating/creative, not swallowed, not
     * held (Ninja hook, Kidnapper, stun, Last Escape/Stand, Hunter root, Seeker session), not silenced, and not
     * role-skill-blocked by a trait. Callers then apply the Grand Witch Fear re-check themselves. The ghost trigger
     * item has the same gate without the role ({@link #mayPlaceGhostTrigger}); a trigger's skill-one mark still asks
     * this one of its placer.
     * 技能一与里世界共用的服务端施放门槛（支配者 {@code mayCast} 模式）：回合处于 ACTIVE、真实身份为幽魂、
     * 存活且参与对局、非旁观/创造、未被吞下、未被控制（忍者钩爪、绑匪、眩晕、脱险/背水、猎人定身、搜寻者会话）、未被沉默，
     * 且未被词条封锁职业技能。调用方随后自行再检查大魔女恐惧。鬼魂触发器物品使用同一门槛但不含身份
     * （见 {@link #mayPlaceGhostTrigger}）；触发器的技能一标记仍向放置者询问本门槛。
     */
    public static boolean mayCast(ServerPlayerEntity caster) {
        GameWorldComponent game = GameWorldComponent.KEY.get(caster.getWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && isSpecter(game.getRole(caster))
                && GameFunctions.isPlayerPlayingAndAlive(caster)
                && !caster.isSpectator()
                && !GameFunctions.isPlayerSpectatingOrCreative(caster)
                && !NoellesTaotieSeekerBridge.isSwallowed(caster)
                && !NinjaGrappleService.isHeld(caster)
                && !NoellesSilenceBridge.isSilenced(caster)
                && !SparkTraitsApi.isRoleSkillBlocked(caster);
    }

    /**
     * Server gate of the ghost trigger item: every condition of {@link #mayCast} except the role (owner 2026-11-30:
     * use never reads the role, whoever holds the trigger can place it). The caller then applies the Grand Witch Fear
     * re-check, as before.
     * 鬼魂触发器物品的服务端门槛：{@link #mayCast} 中除身份以外的全部条件（所有者 2026-11-30：使用不再读取身份，
     * 谁持有触发器谁就能放置）。调用方随后照旧再检查大魔女恐惧。
     */
    public static boolean mayPlaceGhostTrigger(ServerPlayerEntity user) {
        GameWorldComponent game = GameWorldComponent.KEY.get(user.getWorld());
        return game.getGameStatus() == GameWorldComponent.GameStatus.ACTIVE
                && GameFunctions.isPlayerPlayingAndAlive(user)
                && !user.isSpectator()
                && !GameFunctions.isPlayerSpectatingOrCreative(user)
                && !NoellesTaotieSeekerBridge.isSwallowed(user)
                && !NinjaGrappleService.isHeld(user)
                && !NoellesSilenceBridge.isSilenced(user)
                && !SparkTraitsApi.isRoleSkillBlocked(user);
    }

    /**
     * Effective "has a real sanity bar" for every Specter sanity rule: the traits' effective mood type (Conscience
     * makes a killer REAL, Impostor makes a civilian FAKE, an active Wraith never counts), via the shared
     * {@link AbyssSuppression#hasRealSanity} rule rather than the raw {@code Role.getMoodType()}.
     * 幽魂所有理智规则使用的“拥有真实理智条”判定：词条的有效理智类型（善良让杀手变为真实，内鬼让平民变为虚假，
     * 活跃冤魂从不计入），复用共享的 {@link AbyssSuppression#hasRealSanity} 规则，而非原始 {@code Role.getMoodType()}。
     */
    public static boolean hasRealSanity(ServerPlayerEntity player) {
        return AbyssSuppression.hasRealSanity(player);
    }

    /**
     * Side-neutral copy of {@link #hasRealSanity} for client presentation (the low-sanity viewer outline): the same
     * public reads ({@code SparkTraitsApi.hasActiveTrait} for Conscience and Impostor, raw role mood type,
     * {@link WraithStateService#isActive}) and the same combination as {@code AbyssSuppression.effectiveRealSanity}.
     * On a client it is only meaningful for the local player, whose own traits and mood are synced to it.
     * Server rules must keep using {@link #hasRealSanity}.
     * {@link #hasRealSanity} 的两端通用副本，供客户端表现使用（低理智观察者描边）：读取相同的公共数据（
     * 针对良知与内鬼的 {@code SparkTraitsApi.hasActiveTrait}、原始职业理智类型、{@link WraithStateService#isActive}），
     * 组合方式与 {@code AbyssSuppression.effectiveRealSanity} 相同。在客户端只对本地玩家有意义，因为只有本人的词条与理智会同步给
     * 本人。服务端规则必须继续使用 {@link #hasRealSanity}。
     */
    public static boolean hasRealSanityEitherSide(@Nullable PlayerEntity player) {
        if (player == null || WraithStateService.isActive(player)) {
            return false;
        }
        if (player instanceof ServerPlayerEntity serverPlayer) {
            return hasRealSanity(serverPlayer);
        }
        if (SparkTraitsApi.hasActiveTrait(player, TraitIds.CONSCIENCE)) {
            return true;
        }
        Role role = GameWorldComponent.KEY.get(player.getWorld()).getRole(player);
        return role != null
                && role.getMoodType() == Role.MoodType.REAL
                && !SparkTraitsApi.hasActiveTrait(player, TraitIds.IMPOSTOR);
    }

    /** Effective real sanity at or below {@link #LOW_SANITY_THRESHOLD}. / 有效真实理智且不高于 {@link #LOW_SANITY_THRESHOLD}。 */
    public static boolean isLowSanity(ServerPlayerEntity player) {
        return hasRealSanity(player)
                && PlayerMoodComponent.KEY.get(player).getMood() * 100.0F <= LOW_SANITY_THRESHOLD;
    }

    /** Gives real sanity back, up to the player's own cap (Steady holds more than 100). / 恢复真实理智，至多到该玩家自身的上限（沉稳可超过 100）。 */
    static void restoreSanity(ServerPlayerEntity player, float sanity) {
        if (hasRealSanity(player)) {
            PlayerMoodComponent mood = PlayerMoodComponent.KEY.get(player);
            mood.setMood(mood.getMood() + sanity / 100.0F);
        }
    }

    /** Faction-core effective killer faction (non-Conscience killers, Impostors). / 阵营核心的有效杀手阵营（非善良杀手、内鬼）。 */
    public static boolean isEffectiveKiller(ServerPlayerEntity player) {
        GameWorldComponent game = GameWorldComponent.KEY.get(player.getWorld());
        return FactionIds.KILLER.equals(SparkFactionApi.resolveEffectiveFaction(player, game));
    }

    /** Ticks between two sanity drains (or restores) at the given fear level. / 指定恐惧层数的扣（回）san 间隔（tick）。 */
    public static int fearDrainIntervalTicks(int level) {
        return level >= FEAR_MAX_LEVEL ? 5 * 20 : 10 * 20;
    }

    /**
     * Ticks until all fear is gone, {@code sinceDecayReset} ticks after the decay timer last restarted at this level; at
     * least 1 while the server has not yet taken the level off.
     * 掉级计时在该层数上次重置 {@code sinceDecayReset} 刻之后，全部恐惧消失所剩的刻数；服务端尚未掉级前至少为 1。
     */
    public static int fearTicksLeft(int level, long sinceDecayReset) {
        return (level - 1) * FEAR_DECAY_TICKS + Math.clamp(FEAR_DECAY_TICKS - sinceDecayReset, 1, FEAR_DECAY_TICKS);
    }

    /** Sanity lost (or given back) per interval at the given fear level. / 指定恐惧层数每次扣除（或恢复）的 san。 */
    public static float fearDrainSanity(int level) {
        return switch (level) {
            case 1 -> 5.0F;
            case 2 -> 10.0F;
            default -> level >= FEAR_MAX_LEVEL ? 20.0F : 0.0F;
        };
    }

    /** Low sanity uses deep purple and the next band uses teal. / 低理智使用深紫色描边，下一档使用青绿色。 */
    public static @Nullable Integer sanityHighlightColor(float sanityPercent) {
        if (sanityPercent <= LOW_SANITY_THRESHOLD) {
            return LOW_SANITY_COLOR;
        }
        if (sanityPercent <= MID_SANITY_THRESHOLD) {
            return MID_SANITY_COLOR;
        }
        return null;
    }

    /**
     * Side-neutral mark filter, shared by the client HUD and the server ({@code DominatorRules.isMarkable} pattern):
     * never the caster; a living, non-spectator, non-creative Wathe participant (so never a Rift Gate occupant or a
     * swallowed player, both living spectators); not invisible (the flag also covers the traits Last Escape and Last
     * Stand pending) and not invisible to the caster; not swallowed; not an active Wraith; not hidden from the caster's
     * instinct by a trait ({@link #isInstinctHidden}). The server additionally asks the faction core's
     * {@code canAffectPlayer} in {@code SpecterSkillService}; that check is server-only and never runs here.
     * 两端通用的标记过滤，客户端 HUD 与服务端共用（{@code DominatorRules.isMarkable} 模式）：不是施放者本人；在 Wathe 中存活、
     * 非旁观、非创造的参与者（因此不会是裂隙门内或被吞下的玩家，二者都是活体旁观者）；未隐身（隐身标记也覆盖脱险与
     * 背水一战待定词条），且对施放者不隐身；未被吞下；不是激活冤魂；未被词条对施放者本能隐藏。服务端在
     * {@code SpecterSkillService} 中另行询问阵营核心的 {@code canAffectPlayer}；该检查仅在服务端进行，从不在此运行。
     */
    public static boolean isMarkable(PlayerEntity caster, @Nullable PlayerEntity target) {
        return target != null
                && target != caster
                && !target.isSpectator()
                && !target.isCreative()
                && GameFunctions.isPlayerPlayingAndAlive(target)
                && !target.isInvisible()
                && !target.isInvisibleTo(caster)
                && !NoellesTaotieSeekerBridge.isSwallowed(target)
                && !WraithStateService.isActive(target)
                && !isInstinctHidden(caster, target);
    }

    /**
     * Trait seam: the Specter's own read of the trait API's
     * side-neutral {@code SparkTraitsApi.isInstinctHidden(viewer, target)} (Going Dark and other instinct
     * hiding), as the Dominator keeps one. The marked body is outlined through walls, an instinct-like sight, so a
     * target hidden from the caster's instinct is neither marked by the server nor named on the HUD.
     * 词条接缝：幽魂自有的一份对词条 API 两端通用的
     * {@code SparkTraitsApi.isInstinctHidden(viewer, target)} 的读取（隐匿等本能隐藏），与支配者各自保留一份相同。被标记者
     * 会被穿墙描边，属于类本能视野，因此对施放者本能隐藏的目标既不会被服务端标记，也不会在 HUD 上被点名。
     */
    private static boolean isInstinctHidden(PlayerEntity viewer, PlayerEntity target) {
        return SparkTraitsApi.isInstinctHidden(viewer, target);
    }

    /**
     * Nearest {@link #isMarkable} player hit by the crosshair ray within {@link #MARK_RANGE} blocks, requiring line of
     * sight. Side-neutral: the HUD names exactly this player, and the server marks exactly this player after its own
     * faction-core check (a refused target is not skipped for the one behind it, so the HUD never names someone the
     * server would not pick). The ray tests each player's hit volumes ({@link PlayerHitVolumes}: the vanilla box, or
     * with health mode on the body-part boxes) on both sides alike. The one exception is the side-neutral selection
     * veto ({@code DirectSkillTargeting}, a camouflaged Stowaway): both sides skip such a player like an unmarkable
     * one, so the HUD never names it.
     * 准星射线 {@link #MARK_RANGE} 格内最近的 {@link #isMarkable} 玩家，并要求视线可见。两端通用：HUD 点名的正是该玩家，
     * 服务端在自身的阵营核心检查后标记的也正是该玩家（被拒绝的目标不会让射线改选其身后的玩家，因此 HUD 不会点名服务端
     * 不会选中的人）。射线在两端同样检测每名玩家的命中体积（{@link PlayerHitVolumes}：原版碰撞箱；健康模式开启时为身体部位
     * 箱体）。唯一的例外是两端通用的选择否决（{@code DirectSkillTargeting}，已变色的偷渡客）：两端都像跳过不可标记者一样
     * 跳过该玩家，因此 HUD 从不点名它。
     */
    public static @Nullable PlayerEntity findMarkTarget(PlayerEntity caster) {
        Vec3d start = caster.getEyePos();
        Vec3d end = start.add(caster.getRotationVec(1.0F).multiply(MARK_RANGE));
        PlayerEntity nearest = null;
        double nearestSquared = MARK_RANGE * MARK_RANGE;
        for (PlayerEntity target : caster.getWorld().getPlayers()) {
            if (!isMarkable(caster, target) || !caster.canSee(target) || !DirectSkillTargeting.allows(caster, target)) {
                continue;
            }
            Optional<Vec3d> hit = PlayerHitVolumes.raycast(target, start, end, target.getTargetingMargin());
            if (hit.isEmpty()) {
                continue;
            }
            double hitSquared = hit.get().squaredDistanceTo(start);
            if (hitSquared <= nearestSquared) {
                nearestSquared = hitSquared;
                nearest = target;
            }
        }
        return nearest;
    }
}
