package dev.caecorthus.sparkdlc.role.civilian.bodyguard;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.Attacks;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.health.VanillaHit;
import dev.caecorthus.sparkdlc.skill.api.SparkRoleApi;
import dev.doctor4t.wathe.api.event.ShouldPunishGunShooter;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.game.GameConstants;
import dev.doctor4t.wathe.game.GameFunctions;
import dev.doctor4t.wathe.record.GameRecordManager;
import dev.doctor4t.wathe.record.GameRecordTypes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import org.jetbrains.annotations.Nullable;

/**
 * The Bodyguard's Democracy Shield and vest as one protection, written once for both damage modes ({@link #answerHit}).
 * In classic mode its kill hook runs at the head of GameFunctions.killPlayer ({@code BodyguardGearKillGuardMixin},
 * through {@code ClassicProtection}), so the shield and vest are spent before NoellesRoles' Iron Man / whiskey shield
 * and Wathe's psycho armour (owner order: shield, then vest, then everything else); on the pool it is the first shield
 * the landing asks. Forced kills are never blocked or charged. The USEC's AXMC (owner 2026-10-07, through
 * {@link SparkRoleApi}, failing closed): the vest is one pierceable layer, while the shield is never pierced and costs
 * 10 points per FMJ round and 25 per AP round.
 *
 * <p>Body-health mode (owner 2026-11-30), for a victim the pool covers:</p>
 * <ul>
 *     <li>a raised shield facing the hit blocks it whole for the table's flat stamina price, a 0.1 click included;</li>
 *     <li>a vanilla frontal hit that vanilla itself blocks with the raised shield, which used to be free, costs the
 *     same flat price and counts as a hit the shield took ({@link #onVanillaShieldBlock});</li>
 *     <li>the vest is armour only: it no longer stops an attack and breaks, so it is no shield layer to the AXMC. With
 *     health mode off, or for a classic attack on a victim outside the pool, it is what it always was.</li>
 * </ul>
 * 保镖的民主盾牌与防弹衣作为一项保护，两种伤害模式只写一次（{@link #answerHit}）。原模式下其击杀钩子在 GameFunctions.killPlayer
 * 开头执行（{@code BodyguardGearKillGuardMixin}，经 {@code ClassicProtection}），因此盾与防弹衣先于 NoellesRoles 的铁人药水/威士忌
 * 护盾与 Wathe 疯魔护甲结算（所有者顺序：盾 → 防弹衣 → 其他）；血量池上它是落点询问的第一个护盾。强制击杀从不阻挡、也不消耗。
 * USEC 的 AXMC（所有者 2026-10-07，经 {@link SparkRoleApi}，失败时关闭）：防弹衣是一层可击穿的护盾，盾牌则从不被击穿，每发 FMJ
 * 消耗 10 点体力，每发 AP 消耗 25 点。
 *
 * <p>部位血量模式（所有者 2026-11-30），对血量池覆盖的受害者：举起且朝向这一击的盾以表中固定的体力代价把它整个挡下，0.1 的左键
 * 也不例外；原版自身用举起的盾挡下的正面原版受击，以往不花任何代价，现在付出同样的固定代价，并算作盾承受的一击
 * （{@link #onVanillaShieldBlock}）；防弹衣只是护甲：不再挡下一次攻击后报废，因此对 AXMC 而言不再是一层护盾。血量模式关闭时、
 * 或对不在血量池覆盖范围内的受害者的原模式攻击，它保持原样。</p>
 */
public final class BodyguardProtectionService {
    /** The Democracy Shield as a protection (a shield). Not saved, not on the wire. / 民主盾牌作为一项保护（护盾）。不保存，也不上线路。 */
    public static final Identifier DEMOCRACY_SHIELD_PROTECTION = SparkDLC.id("democracy_shield");

    public static final String SHIELD_SOURCE = "sparkdlc:democracy_shield";
    public static final String VEST_SOURCE = "sparkdlc:bodyguard_vest";
    private static final BodyguardSettlementMemo SETTLEMENTS = new BodyguardSettlementMemo();
    private static boolean registered;

    private BodyguardProtectionService() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        registered = true;
        ShouldPunishGunShooter.EVENT.register(BodyguardProtectionService::shouldPunishGunShooter);
    }

    /**
     * Registers the Democracy Shield and the vest as a protection ({@link #answerHit}). Called once, from
     * {@code SparkDLC#registerProtections}, which decides its place in the order.
     * 把民主盾牌与防弹衣注册为一项保护（{@link #answerHit}）。只由 {@code SparkDLC#registerProtections} 调用一次，由它决定其
     * 在顺序中的位置。
     */
    public static void registerHitShield() {
        Protections.registerShield(DEMOCRACY_SHIELD_PROTECTION, BodyguardProtectionService::answerHit);
    }

    /**
     * The Democracy Shield's and the vest's answer to an attack, the same in both damage modes. Nothing for a forced
     * kill or a victim who is not playing and alive.
     * <ul>
     *     <li>The shield: {@code blocked} (a barrier: no pierce budget gets through it, an AXMC round included) when it
     *     is raised for blocking, the attack's death reason is in the shield's table ({@link BodyguardProtectionRules},
     *     with its blast-scope rule) and the shield faces where the attack comes from; the block has then been paid
     *     (sound, {@code shield_blocked} record, the table's flat stamina points, the AXMC's 10 / 25, a break at zero
     *     stamina), whatever the size of the attack.</li>
     *     <li>The vest, for a classic attack on a victim the pool does not cover ({@link #vestStopsKills}): worn, it
     *     breaks and answers {@code absorbed}, one layer a piercing attack gets through (the AXMC, owner 2026-10-07).
     *     On the pool it is armour only and never answers.</li>
     * </ul>
     * Otherwise {@code pass}, with nothing spent. One settlement per ask; the Second Strike trait repeats an attack the
     * shield or the vest took whole as it does after any shield ({@code attack.api.AttackRepeat}), which asks this
     * again (the kill-time mirror of two settlements in one ask is gone, 2026-12-03). The Savior's same-tick retries
     * of one classic hit ({@code SaviorRules.settleKill}) find a shield that has blocked that hit blocking again for
     * free ({@link BodyguardSettlementMemo}); a pool hit is one ask and never retried that way.
     *
     * <p>Direction: from the attack's {@link Attack#origin()} when it has one (the striker's eyes, the puppet's eyes,
     * the blast centre), whatever the table's source; the melee distance rule exists only to tell a remote knife kill
     * from a blow in front and is not needed when the blow says where it came from. With no origin: the blast centre
     * of an open blast scope for a blast reason, else the killer's position (a melee reason only within
     * {@link BodyguardRules#MELEE_MAX_DISTANCE}), and no block at all without a killer.</p>
     * 民主盾牌与防弹衣对一次攻击的答复，两种伤害模式相同。强制击杀或不在局中存活的受害者一概不作答。盾：当盾已举起可格挡、攻击的
     * 死因在盾的表中（{@link BodyguardProtectionRules}，含爆炸作用域规则）、且盾朝向攻击的来处时，答复 {@code blocked}（屏障：任何穿透
     * 额度都穿不过它，AXMC 子弹也不例外）；此时格挡已付清（音效、{@code shield_blocked} 记录、表中固定的体力点数、AXMC 的 10 / 25
     * 点、体力耗尽时破盾），与攻击的大小无关。防弹衣，对血量池不覆盖的受害者的原模式攻击（{@link #vestStopsKills}）：穿着时报废并答复
     * {@code absorbed}，是带穿透的攻击可以穿过的一层（AXMC，所有者 2026-10-07）；在血量池上它只是护甲，从不作答。否则答复
     * {@code pass}，不消耗任何东西。每次询问只结算一次；二次打击词条与任何护盾之后一样，让被盾或防弹衣整个接下的攻击再落一次
     * （{@code attack.api.AttackRepeat}），会再次询问这里（击杀时在一次询问中模拟两次结算的做法已于 2026-12-03 移除）。救世主对同一次
     * 原模式命中的同刻重试（{@code SaviorRules.settleKill}）会发现已挡下这一击的盾再次免费挡下（{@link BodyguardSettlementMemo}）；
     * 血量池受击只询问一次，从不以这种方式重试。
     *
     * <p>方向：攻击带有 {@link Attack#origin()} 时以它为准（出手者的眼睛、皮套的眼睛、爆心），与表中的来源无关；近战距离规则只是用来
     * 区分远程刀杀与面前的一击，当这一击自己说明了来处时就不需要它。没有来源位置时：爆炸死因取打开的爆炸作用域的爆心，否则取凶手的
     * 位置（近战死因只在 {@link BodyguardRules#MELEE_MAX_DISTANCE} 以内），没有凶手则完全不格挡。</p>
     */
    public static ProtectionAnswer answerHit(Attack attack) {
        ServerPlayerEntity victim = attack.victim();
        if (attack.forced() || !GameFunctions.isPlayerPlayingAndAlive(victim)) {
            return ProtectionAnswer.pass();
        }
        ServerPlayerEntity killer = attack.killer();
        Identifier deathReason = attack.deathReason();
        // The Savior settles one classic hit with up to ten kill calls in the same tick (SaviorRules.settleKill,
        // SparkWitch PR #200). Once the shield has blocked that hit, the retries are the same hit: blocked again with no
        // stamina, sound or record, even if that block broke the shield. Other reasons and pool hits never take this
        // path. / 救世主在同一刻内以最多 10 次击杀调用结算一次原模式命中（SaviorRules.settleKill，SparkWitch PR #200）。盾挡下
        // 这一击后，这些重试仍是同一击：再次挡下，不耗体力、不响音效、不记录，即使那次格挡已经破盾。其他死因与血量池受击不走此路径。
        BodyguardSettlementMemo.Key settlement = attack.classic()
                && BodyguardProtectionRules.settlesOncePerTick(deathReason)
                ? new BodyguardSettlementMemo.Key(victim.getUuid(), killer == null ? null : killer.getUuid(),
                        deathReason, victim.getServer().getTicks())
                : null;
        if (settlement != null && SETTLEMENTS.wasBlocked(settlement)) {
            return ProtectionAnswer.blocked();
        }
        Vec3d blast = AttackOriginScope.currentBlast();
        BodyguardProtectionRules.Protection protection = BodyguardProtectionRules.forReason(deathReason, blast != null);
        if (protection.shieldBlocks() && shieldFaces(victim, killer, protection.source(), blast, attack.origin())) {
            // The AXMC never pierces the shield; only the stamina it costs depends on the round (owner 2026-10-07).
            // AXMC 从不击穿盾牌；只有体力消耗取决于弹种（所有者 2026-10-07）。
            int points = BodyguardProtectionRules.shieldPoints(protection,
                    SparkRoleApi.piercingShotAmmoId(victim, killer, deathReason));
            blockWithShield(victim, killer, points, deathReason.toString());
            if (settlement != null) {
                SETTLEMENTS.rememberBlock(settlement);
            }
            return ProtectionAnswer.blocked();
        }
        // The vest is one shield layer to a classic attack (owner 2026-10-07: the AXMC pierces it): spent, it is never
        // worn again, so no repeat or replay re-checks it. / 对原模式攻击而言防弹衣是一层护盾（所有者 2026-10-07：AXMC 可击穿
        // 它）：报废后不会再穿上，因此任何重复或重放都不会再检查它。
        if (attack.classic() && protection.vest() && vestStopsKills(victim) && BodyguardVestService.isWorn(victim)) {
            breakVest(victim, killer, deathReason);
            return ProtectionAnswer.absorbed();
        }
        return ProtectionAnswer.pass();
    }

    /**
     * Called by {@code mixin.role.civilian.bodyguard.DemocracyShieldVanillaBlockMixin} where vanilla itself blocks a
     * hit with a raised shield ({@code LivingEntity.damage}, at its {@code damageShield} call: the use action is
     * {@code BLOCK}, the source is in front by vanilla's own rule). With health mode off, for a victim outside the
     * pool, for any other shield item and for a hit that would not be offered to shields (no player answers for it
     * and no {@code VanillaHitRule} names it) nothing changes: vanilla's block is free, as it always was. Otherwise
     * the block is a hit the Democracy Shield took (owner 2026-11-30: a flat price per blocked hit), so it costs the
     * stamina points of the hit's death reason in the shield's table (the base {@link BodyguardRules#SHIELD_BLOCK_POINTS}
     * for a reason the table does not price, such as an unnamed punch's {@code wathe:vanilla_death}) and writes the
     * same record, without a second sound (vanilla has played its own block). A swing inside the holder's hurt
     * cooldown, which vanilla would discard even unblocked, is no hit and costs nothing. A hit a {@code VanillaHitRule} names is
     * also told it was absorbed ({@link VanillaHit#landed}), so the weapon pays what an absorbed hit costs (the knife's
     * cooldown and stance), as it does for a stab the shield blocks.
     * 由 {@code mixin.role.civilian.bodyguard.DemocracyShieldVanillaBlockMixin} 在原版自身用举起的盾挡下一击处调用
     * （{@code LivingEntity.damage} 中调用 {@code damageShield} 的位置：使用动作为 {@code BLOCK}，来源按原版自己的规则位于前方）。
     * 血量模式关闭、受害者不在血量池覆盖范围内、其他盾类物品，以及不会交给护盾的受击（无玩家负责且没有 {@code VanillaHitRule}
     * 为之命名）时一切照旧：原版格挡照旧免费。否则这次格挡就是民主盾牌承受的一击（所有者 2026-11-30：每挡下一击付出固定代价），
     * 按这一击的死因在盾的表中的体力点数扣除（表中未定价的死因，例如未命名拳击的 {@code wathe:vanilla_death}，按基础的
     * {@link BodyguardRules#SHIELD_BLOCK_POINTS}），并写入同样的记录，但不再播放第二次音效（原版已经播放了自己的格挡音效）。
     * 持盾者受击冷却期内的挥击即便未被格挡也会被原版丢弃，不算一次受击，不收取代价。
     * 由 {@code VanillaHitRule} 命名的受击还会被告知它已被吸收（{@link VanillaHit#landed}），从而让武器付出被吸收的一击应付的
     * 代价（小刀的冷却与架势），与盾挡下一次刺击时相同。
     */
    public static void onVanillaShieldBlock(ServerPlayerEntity holder, DamageSource source, float amount) {
        if (!holder.getActiveItem().isOf(SparkDlcItems.democracyShield()) || !BodyDamageService.applies(holder)) {
            return;
        }
        // Vanilla takes a block before its hurt cooldown, so it blocks every swing; inside the cooldown that swing
        // would have been discarded anyway, so it is not a hit and costs nothing: one price per hit vanilla would land.
        // 原版在受击冷却之前就处理格挡，因此每一次挥击都会被格挡；冷却期内的挥击本来就会被丢弃，算不上一次受击，不收取代价：
        // 只为原版会让其落下的受击各付一次。
        if (holder.timeUntilRegen > 10 && !source.isIn(DamageTypeTags.BYPASSES_COOLDOWN)) {
            return;
        }
        ServerPlayerEntity attacker = source.getAttacker() instanceof ServerPlayerEntity player && player != holder
                ? player : null;
        VanillaHit named = BodyDamageService.vanillaHitOf(holder, source);
        if (attacker == null && named == null) {
            return;
        }
        Identifier deathReason = named == null ? GameConstants.DeathReasons.VANILLA_DEATH : named.deathReason();
        BodyguardProtectionRules.Protection protection =
                BodyguardProtectionRules.forReason(deathReason, AttackOriginScope.currentBlast() != null);
        int points = protection.shieldBlocks() ? protection.shieldPoints() : BodyguardRules.SHIELD_BLOCK_POINTS;
        if (named != null) {
            named.beforeLanding();
        }
        payForBlock(holder, attacker, points, deathReason.toString());
        // A shield took the hit whole, so a repeat (the Second Strike trait) lands the same blow once more; the shield,
        // if still up, is asked again like any other. / 盾整个接下了这一击，因此重复规则（二次打击词条）让同一击再落一次；
        // 盾若仍举着，会与其他护盾一样被再次询问。
        AttackOutcome outcome = BodyDamageService.landAfterVanillaBlock(holder, source, amount);
        if (named != null) {
            named.landed(outcome);
        }
    }

    /**
     * Whether the worn vest still stops one kill and breaks: always, except for a victim the body-health pool covers,
     * for whom it is armour only (owner 2026-11-30). / 穿着的防弹衣是否仍会挡下一次击杀并报废：总是如此，除非受害者被部位
     * 血量池覆盖——对其而言它只是护甲（所有者 2026-11-30）。
     */
    public static boolean vestStopsKills(ServerPlayerEntity wearer) {
        return !Attacks.landsOnPool(wearer);
    }

    /**
     * Taotie's swallow is not a kill; NoellesRoles calls this right before its Iron Man check.
     * 饕餮吞噬不是击杀；NoellesRoles 在铁人药水检查前调用这里。
     */
    public static boolean tryBlockSwallow(ServerPlayerEntity target, ServerPlayerEntity taotie) {
        if (!BodyguardShieldService.isRaisedForBlocking(target) || !inFront(target, taotie.getPos())) {
            return false;
        }
        blockWithShield(target, taotie, BodyguardRules.SHIELD_SWALLOW_POINTS, "noellesroles:swallow");
        return true;
    }

    /**
     * A revolver shot the shield will stop costs no shooter anything, killer or civilian (owner rule): no gun drop,
     * no backfire, no shot-innocent death. Uses the same check as the kill itself, which follows in the same call.
     * 会被盾挡下的左轮射击不惩罚射手，杀手与平民都一样（所有者规则）：不掉枪、不走火、不因误杀而死。
     * 与随后同一调用中的击杀判定使用相同条件。
     */
    private static @Nullable ShouldPunishGunShooter.PunishResult shouldPunishGunShooter(PlayerEntity shooter, PlayerEntity victim) {
        if (victim instanceof ServerPlayerEntity target && shooter instanceof ServerPlayerEntity gunner
                && GameFunctions.isPlayerPlayingAndAlive(target)
                && BodyguardProtectionRules.forReason(GameConstants.DeathReasons.GUN, false).shieldBlocks()
                && shieldFaces(target, gunner, BodyguardProtectionRules.Source.ATTACKER, null, null)) {
            return ShouldPunishGunShooter.PunishResult.cancel();
        }
        return null;
    }

    /**
     * Whether the raised shield faces where an attack comes from: {@code attackOrigin} when the attack names one, else
     * by the table's {@code source} (see {@link #answerHit}). / 举起的盾是否朝向攻击的来处：攻击指明了来源位置时为
     * {@code attackOrigin}，否则按表中的 {@code source}（见 {@link #answerHit}）。
     */
    private static boolean shieldFaces(
            ServerPlayerEntity victim,
            @Nullable ServerPlayerEntity killer,
            BodyguardProtectionRules.Source source,
            @Nullable Vec3d blast,
            @Nullable Vec3d attackOrigin
    ) {
        if (!BodyguardShieldService.isRaisedForBlocking(victim)) {
            return false;
        }
        Vec3d origin;
        if (attackOrigin != null) {
            origin = attackOrigin;
        } else if (source == BodyguardProtectionRules.Source.BLAST && blast != null) {
            origin = blast;
        } else if (killer == null) {
            return false;
        } else if (source == BodyguardProtectionRules.Source.MELEE
                && victim.distanceTo(killer) > BodyguardRules.MELEE_MAX_DISTANCE) {
            // A knife kill from afar is a Black Raven mark or a Magician puppet: nobody is in front. / 远处的刀杀是黑鸦标记或魔术师傀儡：面前没有人。
            return false;
        } else {
            origin = killer.getPos();
        }
        return inFront(victim, origin);
    }

    private static boolean inFront(ServerPlayerEntity holder, Vec3d origin) {
        return BodyguardRules.isInFront(holder.getHeadYaw(), holder.getX(), holder.getZ(), origin.x, origin.z);
    }

    private static void blockWithShield(
            ServerPlayerEntity holder,
            @Nullable ServerPlayerEntity attacker,
            int points,
            String deathReason
    ) {
        holder.getServerWorld().playSound(null, holder.getX(), holder.getY(), holder.getZ(),
                SoundEvents.ITEM_SHIELD_BLOCK, SoundCategory.PLAYERS, 1.0F, 0.8F + holder.getRandom().nextFloat() * 0.4F);
        payForBlock(holder, attacker, points, deathReason);
    }

    /**
     * What a block costs, without its sound: the record, then the stamina points, breaking the shield at zero.
     * 一次格挡的代价（不含音效）：记录，然后扣除体力点数，体力耗尽时破盾。
     */
    private static void payForBlock(
            ServerPlayerEntity holder,
            @Nullable ServerPlayerEntity attacker,
            int points,
            String deathReason
    ) {
        recordBlock(holder, attacker, SHIELD_SOURCE, deathReason);

        PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(holder);
        if (stamina.isInfiniteStamina()) {
            return;
        }
        // Even a block the stamina cannot pay for still lands (owner rule); the shield then breaks.
        // 即使体力不够也照样挡下（所有者规则），随后破盾。
        float left = stamina.getSprintingTicks() - BodyguardRules.staminaCostTicks(points);
        if (left > 0.0F) {
            stamina.setSprintingTicks(left);
            stamina.sync();
            return;
        }
        stamina.setSprintingTicks(0.0F);
        stamina.setExhausted(true);
        stamina.sync();
        BodyguardShieldService.breakShield(holder);
    }

    private static void breakVest(
            ServerPlayerEntity wearer,
            @Nullable ServerPlayerEntity attacker,
            Identifier deathReason
    ) {
        BodyguardVestService.breakWorn(wearer);
        recordBlock(wearer, attacker, VEST_SOURCE, deathReason.toString());
    }

    private static void recordBlock(
            ServerPlayerEntity holder,
            @Nullable ServerPlayerEntity attacker,
            String source,
            String deathReason
    ) {
        // Wathe's shield_blocked formatter turns the source into replay.shield_blocked.<ns>.<path>[.by].
        // Wathe 的 shield_blocked 格式化器把 source 转成 replay.shield_blocked.<命名空间>.<路径>[.by]。
        GameRecordManager.EventBuilder event = GameRecordManager.event(GameRecordTypes.SHIELD_BLOCKED)
                .actor(holder)
                .put("source", source)
                .put("death_reason", deathReason);
        if (attacker != null && attacker != holder) {
            event.target(attacker);
        }
        event.record();
    }
}
