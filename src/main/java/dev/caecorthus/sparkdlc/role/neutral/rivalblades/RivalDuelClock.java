/*
 * Derived from StarRailExpress RivalBladesRole (tickDueling, tickCombatItemRewards, the tier announcements) and
 * RivalBladeSwapGuard at commit 018097da624ab5f1e1f5511d259eb7cdb501aacd (GPL-3.0-only).
 * SparkDLC adaptations are AGPL-3.0-only; see THIRD_PARTY_NOTICES.md.
 */
package dev.caecorthus.sparkdlc.role.neutral.rivalblades;

import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcDeathReasons;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.component.AntiFastRoundComponent;
import dev.caecorthus.sparkdlc.timestop.api.TimeStops;
import dev.caecorthus.sparkdlc.util.ExactItemCooldowns;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.index.WatheItems;
import dev.doctor4t.wathe.index.tag.WatheItemTags;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * One DUELING duellist's tick (spec §2.10, §3.1, §4.4, the owner's text): the duel clock, which stands still while the
 * round's safe time runs or the duellist is frozen by a time stop; the five tiers it unlocks (a gold chat line and the
 * level-up sound; the attack-speed bonus of tiers II and V as one attribute modifier); the tactical items a pair that
 * keeps fighting earns (slime and incendiary grenades in the duel's rolled order, Wathe's grenade, Wathe's revolver,
 * then one missing item every 45 s of further combat); the out-of-combat drain; the 0.3 s gun-swap passive. Everything
 * here acts on a DUELING duellist only.
 *
 * <p>The drain (lead's call from the owner's text): counted only after 2 min of duel time; once the pair has not
 * exchanged a blow for 30 s, every 10 s costs two shields, and with fewer than two the duellist dies
 * ({@code sparkdlc:rival_out_of_combat}, a terminal reason no saver answers). StarRailExpress's "40 points of virtual
 * damage" is exactly two of its 20-point shields; SparkDLC's shields are not health, so the drain spends the shields
 * and lands no pool damage.</p>
 *
 * 一名决斗中的决斗者的每刻处理（规格 §2.10、§3.1、§4.4 与所有者原文）：决斗时钟，在本局安全时间内或决斗者被时停冻结时停走；
 * 它解锁的五个阶位（金色聊天提示与升级音效；阶位 II 与 V 的攻速加成作为一个属性修饰符）；持续交战的一对决斗者获得的战术道具
 * （按本场掷出的顺序给粘液弹与燃烧弹、Wathe 手雷、Wathe 左轮，之后每再交战 45 秒补一件缺少的道具）；脱战惩罚；0.3 秒切枪被动。
 * 这里的一切都只作用于决斗中的决斗者。
 *
 * <p>脱战惩罚（负责人依据所有者原文的决定）：决斗满 2 分钟后才开始计数；双方 30 秒没有交锋后，每 10 秒扣两层护盾，不足两层则
 * 死亡（{@code sparkdlc:rival_out_of_combat}，任何拯救都不回应的终结死因）。StarRailExpress 的“40 点虚拟伤害”恰好是其两层 20 点
 * 护盾；SparkDLC 的护盾不是血量，因此惩罚只扣护盾，不在血量池上造成伤害。</p>
 */
public final class RivalDuelClock {
    /** The tier attack-speed bonus (ADD_MULTIPLIED_BASE). / 阶位攻速加成（ADD_MULTIPLIED_BASE）。 */
    public static final Identifier ATTACK_SPEED_MODIFIER_ID = SparkDLC.id("rival_blades_attack_speed");
    static final String TIER_KEY_PREFIX = "message.sparkdlc.rival_blades.tier.";
    static final String GRANT_SLIME_KEY = "message.sparkdlc.rival_blades.grant_slime";
    static final String GRANT_INCENDIARY_KEY = "message.sparkdlc.rival_blades.grant_incendiary";
    static final String GRANT_GRENADE_KEY = "message.sparkdlc.rival_blades.grant_grenade";
    static final String GRANT_GUN_KEY = "message.sparkdlc.rival_blades.grant_gun";
    static final String GRANT_REPLENISH_KEY = "message.sparkdlc.rival_blades.grant_replenish";
    static final String DRAIN_SOON_KEY = "message.sparkdlc.rival_blades.drain_soon";
    static final String DRAIN_KEY = "message.sparkdlc.rival_blades.drain";

    /** Server: the main-hand item each duellist held last tick, for the gun-swap passive. / 服务端：切枪被动用的上一刻主手物品。 */
    private static final Map<UUID, Item> LAST_MAIN_HAND = new ConcurrentHashMap<>();
    /**
     * Server: the world time at which each duellist's clock last ran, so a drain can tell whether the rival's clock has
     * run yet on this tick. / 服务端：每名决斗者时钟上次运行时的世界时间，让惩罚能判断宿敌的时钟本刻是否已运行。
     */
    private static final Map<UUID, Long> CLOCKED_AT = new ConcurrentHashMap<>();

    private RivalDuelClock() {
    }

    /**
     * Server, every tick of a living DUELING duellist. Syncs the component once a second, and at once when something
     * the owner sees changed (a tier, a grant, a drain). / 服务端，存活的决斗中决斗者每刻调用。每秒同步一次组件；本人可见的变化
     * （阶位、发放、惩罚）立即同步。
     */
    static void tick(ServerWorld world, ServerPlayerEntity player) {
        RivalBladesPlayerComponent state = RivalBladesPlayerComponent.KEY.get(player);
        long now = world.getTime();
        gunSwap(player);
        if (paused(world, player)) {
            return;
        }
        CLOCKED_AT.put(player.getUuid(), now);
        boolean changed = false;
        int elapsed = state.duelElapsedTicks() + 1;
        state.setDuelElapsedTicks(elapsed);
        int tier = RivalBladesRules.tierAt(elapsed);
        if (tier != state.tier()) {
            state.setTier(tier);
            applyAttackSpeed(player, tier);
            player.sendMessage(Text.translatable(TIER_KEY_PREFIX + tier).formatted(Formatting.GOLD), false);
            player.playSoundToPlayer(SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.8F, 1.25F);
            changed = true;
        }
        if (state.inCombat(now)) {
            state.setCombatActiveTicks(state.combatActiveTicks() + 1);
            changed |= grantItems(player, state);
        }
        // The counter is "ticks since the last exchange" (markCombat zeroes it), counted only after the grace and
        // never during a clash. / 计数即“距上次交锋的刻数”（markCombat 会将其归零），只在宽限之后、且不在拼刀中时计数。
        if (elapsed >= RivalBladesRules.DRAIN_GRACE_TICKS && !state.inClash()) {
            int out = state.outOfCombatTicks() + 1;
            state.setOutOfCombatTicks(out);
            if (RivalBladesRules.drainWarningNow(elapsed, out)) {
                player.sendMessage(Text.translatable(DRAIN_SOON_KEY).formatted(Formatting.RED), true);
            }
            if (RivalBladesRules.drainsNow(elapsed, out)) {
                if (drain(world, player, state)) {
                    return;
                }
                changed = true;
            }
        }
        if (changed || now % 20 == 0) {
            state.sync();
        }
    }

    /**
     * The duel clock stands still in the round's safe time and while a time stop freezes the duellist.
     * 本局安全时间内与时停冻结决斗者时，决斗时钟停走。
     */
    static boolean paused(ServerWorld world, ServerPlayerEntity player) {
        AntiFastRoundComponent safeTime = AntiFastRoundComponent.KEY.get(world.getScoreboard());
        return safeTime.hasOpenWindow() && world.getTime() < safeTime.getWindowEnd() || TimeStops.isFrozen(player);
    }

    /** One drain: two shields, or the death; true when the duellist died. / 一次惩罚：两层护盾，或死亡；死亡时返回 true。 */
    private static boolean drain(ServerWorld world, ServerPlayerEntity player, RivalBladesPlayerComponent state) {
        int shields = state.shields();
        player.sendMessage(Text.translatable(DRAIN_KEY).formatted(Formatting.DARK_RED), true);
        if (shields < RivalBladesRules.DRAIN_SHIELDS) {
            // A pair that never fights drains in step: if the rival's drain kills it on this same tick, both die and
            // nobody wins (seat order must not pick the winner). / 从不交战的一对会同步受罚：若宿敌本刻的惩罚同样致死，
            // 两人都死且无人胜出（不能由座位顺序决定胜者）。
            ServerPlayerEntity rival = lethalDrainPartner(world, player);
            if (rival != null) {
                rival.sendMessage(Text.translatable(DRAIN_KEY).formatted(Formatting.DARK_RED), true);
                RivalDuelService.endWithoutWinner(world, player, rival);
                GameFunctions.killPlayer(rival, true, null, SparkDlcDeathReasons.RIVAL_OUT_OF_COMBAT, true);
            }
            GameFunctions.killPlayer(player, true, null, SparkDlcDeathReasons.RIVAL_OUT_OF_COMBAT, true);
            return !GameFunctions.isPlayerPlayingAndAlive(player);
        }
        state.setShields(shields - RivalBladesRules.DRAIN_SHIELDS);
        RivalDuelShields.breakFeedback(player, RivalBladesRules.DRAIN_SHIELDS, state.shields());
        return false;
    }

    /**
     * The DUELING rival whose own clock, still to run on this tick, would drain it to death now; null otherwise.
     * 本刻时钟尚未运行、且此刻的惩罚会致其死亡的决斗中宿敌；否则为 null。
     */
    private static @Nullable ServerPlayerEntity lethalDrainPartner(ServerWorld world, ServerPlayerEntity player) {
        RivalDuelWorldComponent.Duellist row = RivalDuelWorldComponent.KEY.get(world).get(player.getUuid());
        if (row == null || row.rival() == null
                || !(world.getPlayerByUuid(row.rival()) instanceof ServerPlayerEntity rival)
                || !RivalDuelWorldComponent.isDueling(rival) || !GameFunctions.isPlayerPlayingAndAlive(rival)) {
            return null;
        }
        RivalDuelWorldComponent.Duellist other = RivalDuelWorldComponent.KEY.get(world).get(rival.getUuid());
        if (other == null || !player.getUuid().equals(other.rival())
                || Long.valueOf(world.getTime()).equals(CLOCKED_AT.get(rival.getUuid())) || paused(world, rival)) {
            return null;
        }
        RivalBladesPlayerComponent state = RivalBladesPlayerComponent.KEY.get(rival);
        return !state.inClash() && state.shields() < RivalBladesRules.DRAIN_SHIELDS
                && RivalBladesRules.drainsNow(state.duelElapsedTicks() + 1, state.outOfCombatTicks() + 1)
                ? rival : null;
    }

    /**
     * Grants what the combat clock has reached; true when anything was granted (spec §3.1).
     * 发放交战时钟已到达的道具；发放了任何东西时返回 true（规格 §3.1）。
     */
    private static boolean grantItems(ServerPlayerEntity player, RivalBladesPlayerComponent state) {
        int stage = state.itemGrantStage();
        int due = dueTicks(stage);
        if (state.combatActiveTicks() < due) {
            return false;
        }
        state.setItemGrantStage(stage + 1);
        List<Item> order = tacticalOrder(state.slimeFirst());
        if (stage < order.size()) {
            give(player, order.get(stage), grantKey(order.get(stage)));
            return true;
        }
        for (Item item : order) {
            if (!player.getInventory().contains(stack -> stack.isOf(item))) {
                give(player, item, GRANT_REPLENISH_KEY);
                return true;
            }
        }
        return true;
    }

    /**
     * Pure: the combat time at which grant {@code stage} is due: the four scripted stages, then one every
     * {@link RivalBladesRules#ITEM_REPLENISH_TICKS} after the last. / 纯规则：第 {@code stage} 次发放到期的交战时间：四个脚本阶段，
     * 之后每隔 ITEM_REPLENISH_TICKS 一次。
     */
    public static int dueTicks(int stage) {
        int scripted = RivalBladesRules.nextItemGrantTicks(stage);
        if (scripted >= 0) {
            return scripted;
        }
        int last = RivalBladesRules.ITEM_GRANT_TICKS[RivalBladesRules.ITEM_GRANT_TICKS.length - 1];
        return last + (stage - RivalBladesRules.ITEM_GRANT_TICKS.length + 1) * RivalBladesRules.ITEM_REPLENISH_TICKS;
    }

    /** The grant order: the two area grenades in the rolled order, the grenade, the revolver. / 发放顺序。 */
    static List<Item> tacticalOrder(boolean slimeFirst) {
        Item slime = SparkDlcItems.slimeGrenade();
        Item incendiary = SparkDlcItems.incendiaryGrenade();
        return slimeFirst
                ? List.of(slime, incendiary, WatheItems.GRENADE, WatheItems.REVOLVER)
                : List.of(incendiary, slime, WatheItems.GRENADE, WatheItems.REVOLVER);
    }

    private static String grantKey(Item item) {
        if (item == SparkDlcItems.slimeGrenade()) {
            return GRANT_SLIME_KEY;
        }
        if (item == SparkDlcItems.incendiaryGrenade()) {
            return GRANT_INCENDIARY_KEY;
        }
        return item == WatheItems.GRENADE ? GRANT_GRENADE_KEY : GRANT_GUN_KEY;
    }

    private static void give(ServerPlayerEntity player, Item item, String key) {
        player.getInventory().offerOrDrop(new ItemStack(item));
        player.currentScreenHandler.sendContentUpdates();
        player.playSoundToPlayer(SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.9F, 1.2F);
        player.sendMessage(Text.translatable(key).formatted(Formatting.GOLD), true);
    }

    /**
     * The tier's attack-speed bonus as one modifier on the attack-speed attribute (none below tier II).
     * 阶位的攻速加成，作为攻速属性上的一个修饰符（阶位 II 以下没有）。
     */
    static void applyAttackSpeed(ServerPlayerEntity player, int tier) {
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_SPEED);
        if (speed == null) {
            return;
        }
        speed.removeModifier(ATTACK_SPEED_MODIFIER_ID);
        double bonus = RivalBladesRules.attackSpeedBonus(tier);
        if (bonus > 0.0) {
            speed.addTemporaryModifier(new EntityAttributeModifier(ATTACK_SPEED_MODIFIER_ID, bonus,
                    EntityAttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
    }

    /** Takes the tier bonus off (end of the duel, round end, reset). / 移除阶位加成（决斗结束、对局结束、重置）。 */
    static void clearAttackSpeed(ServerPlayerEntity player) {
        EntityAttributeInstance speed = player.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_SPEED);
        if (speed != null) {
            speed.removeModifier(ATTACK_SPEED_MODIFIER_ID);
        }
        LAST_MAIN_HAND.remove(player.getUuid());
        CLOCKED_AT.remove(player.getUuid());
    }

    /**
     * The owner's "把左轮手枪切到主手会进入0.3秒冷却": when a DUELING duellist's main hand changes to an item of
     * {@code wathe:guns}, that gun gets a 6-tick cooldown unless a longer one already runs. A duel-state passive: the gun
     * itself is untouched for everyone else (items are never bound to a role).
     * 所有者原文“把左轮手枪切到主手会进入0.3秒冷却”：决斗者的主手换成 {@code wathe:guns} 中的物品时，该枪获得 6 刻冷却，已有更长
     * 冷却时不变。这是决斗状态的被动：枪本身对其他人毫无改变（物品永远不绑定角色）。
     */
    private static void gunSwap(ServerPlayerEntity player) {
        ItemStack main = player.getMainHandStack();
        Item item = main.isEmpty() ? null : main.getItem();
        Item before = item == null ? LAST_MAIN_HAND.remove(player.getUuid()) : LAST_MAIN_HAND.put(player.getUuid(), item);
        if (item == null || item == before || !main.isIn(WatheItemTags.GUNS)) {
            return;
        }
        if (ExactItemCooldowns.remainingTicks(player, item) < RivalBladesRules.GUN_SWAP_COOLDOWN_TICKS) {
            player.getItemCooldownManager().set(item, RivalBladesRules.GUN_SWAP_COOLDOWN_TICKS);
        }
    }
}
