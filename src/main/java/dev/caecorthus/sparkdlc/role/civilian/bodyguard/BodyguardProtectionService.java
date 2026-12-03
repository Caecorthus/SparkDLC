package dev.caecorthus.sparkdlc.role.civilian.bodyguard;

import dev.caecorthus.sparkdlc.attack.api.Attack;
import dev.caecorthus.sparkdlc.attack.api.Protections;
import dev.caecorthus.sparkdlc.SparkDLC;
import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.health.BodyDamageService;
import dev.caecorthus.sparkdlc.health.BodyHit;
import dev.caecorthus.sparkdlc.attack.api.ProtectionAnswer;
import dev.caecorthus.sparkdlc.attack.api.AttackOutcome;
import dev.caecorthus.sparkdlc.attack.api.AttackScope;
import dev.caecorthus.sparkdlc.health.VanillaHit;
import dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi;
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
 * Decides whether the Bodyguard's Democracy Shield or vest stops a kill. Runs at the head of GameFunctions.killPlayer,
 * so the shield and vest are spent before NoellesRoles' Iron Man / whiskey shield and Wathe's psycho armour
 * (owner order: shield, then vest, then everything else). Forced kills are never blocked or charged. The USEC's
 * AXMC (owner 2026-10-07, through {@link SparkRoleApi}, failing closed): the vest is one pierceable layer, while the
 * shield is never pierced and costs 10 points per FMJ round and 25 per AP round.
 *
 * <p>Body-health mode (owner 2026-11-30), for a victim the pool covers ({@link BodyDamageService#applies}):</p>
 * <ul>
 *     <li>the Democracy Shield is also a shield on the body-health pool ({@link #answerHit}, registered first of all
 *     shields): a raised shield facing the hit blocks it whole for the table's flat stamina price, a 0.1 click
 *     included; the kill of a hit it has already been asked about finds it "not mine" ({@link AttackScope});</li>
 *     <li>a vanilla frontal hit that vanilla itself blocks with the raised shield, which used to be free, costs the
 *     same flat price and counts as a hit the shield took ({@link #onVanillaShieldBlock});</li>
 *     <li>the vest is armour only: it no longer stops a kill and breaks, so it is no shield layer to the AXMC and no
 *     half of the Second Strike mirror either. With health mode off, or for a victim outside the pool, it is what it
 *     always was.</li>
 * </ul>
 * 判定保镖的民主盾牌或防弹衣能否挡下一次击杀。在 GameFunctions.killPlayer 开头执行，因此盾与防弹衣先于
 * NoellesRoles 的铁人药水/威士忌护盾与 Wathe 疯魔护甲结算（所有者顺序：盾 → 防弹衣 → 其他）。强制击杀从不阻挡、也不消耗。
 * USEC 的 AXMC（所有者 2026-10-07，经 {@link SparkRoleApi}，失败时关闭）：防弹衣是一层可击穿的护盾，盾牌则从不被
 * 击穿，每发 FMJ 消耗 10 点体力，每发 AP 消耗 25 点。
 *
 * <p>部位血量模式（所有者 2026-11-30），对血量池覆盖的受害者（{@link BodyDamageService#applies}）：</p>
 * <ul>
 *     <li>民主盾牌同时也是部位血量池上的护盾（{@link #answerHit}，在所有护盾中最先注册）：举起且朝向这一击的盾以表中固定的
 *     体力代价把它整个挡下，0.1 的左键也不例外；已经就某次受击询问过它之后，该受击的击杀会发现它“与我无关”
 *     （{@link AttackScope}）；</li>
 *     <li>原版自身用举起的盾挡下的正面原版受击，以往不花任何代价，现在付出同样的固定代价，并算作盾承受的一击
 *     （{@link #onVanillaShieldBlock}）；</li>
 *     <li>防弹衣只是护甲：不再挡下一次击杀后报废，因此对 AXMC 而言不再是一层护盾，也不再是二次打击模拟的一半。血量模式关闭时、
 *     或受害者不在血量池覆盖范围内时，它保持原样。</li>
 * </ul>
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
     * Registers the Democracy Shield as a shield on the body-health pool ({@link #answerHit}). Called once, from
     * {@code SparkDLC#registerProtections}, which decides its place in the order.
     * 把民主盾牌注册为部位血量池上的护盾（{@link #answerHit}）。只由 {@code SparkDLC#registerProtections} 调用一次，由它决定其
     * 在顺序中的位置。
     */
    public static void registerHitShield() {
        Protections.registerShield(DEMOCRACY_SHIELD_PROTECTION, BodyguardProtectionService::answerHit);
    }

    /**
     * The Democracy Shield's answer to a hit on the body-health pool: {@code blocked} (a barrier: no pierce budget
     * gets through it, an AXMC round included) when the shield is raised for blocking, the hit's death reason is in
     * the shield's table ({@link BodyguardProtectionRules}, the same table and the same blast-scope rule as the kill)
     * and the shield faces where the hit comes from; the block has then been paid exactly as a blocked kill is (sound,
     * {@code shield_blocked} record, the table's flat stamina points, the AXMC's 10 / 25, a break at zero stamina),
     * whatever the size of the hit. Otherwise {@code pass}, with nothing spent. One settlement per ask: the kill's
     * Second Strike mirror and the Savior's same-tick memo are kill-time matters and are not replayed here; on the
     * pool Second Strike is a repeat of the whole hit ({@code attack.api.AttackRepeat}), which asks this again.
     *
     * <p>Direction: from {@link BodyHit#origin()} when the hit has one (the striker's eyes, the puppet's eyes, the
     * blast centre), whatever the table's source; the melee distance rule exists only to tell a remote knife kill
     * from a blow in front and is not needed when the blow says where it came from. With no origin it is what the
     * kill path does with no origin scope open: the killer's position (a melee reason only within
     * {@link BodyguardRules#MELEE_MAX_DISTANCE}), and no block at all without a killer.</p>
     * 民主盾牌对部位血量池上一次受击的答复：当盾已举起可格挡、这一击的死因在盾的表中（{@link BodyguardProtectionRules}，与击杀
     * 使用同一张表与同一条爆炸作用域规则）、且盾朝向这一击的来处时，答复 {@code blocked}（屏障：任何穿透额度都穿不过它，AXMC
     * 子弹也不例外）；此时格挡已按挡下击杀时完全相同的方式付清（音效、{@code shield_blocked} 记录、表中固定的体力点数、AXMC 的
     * 10 / 25 点、体力耗尽时破盾），与这一击的大小无关。否则答复 {@code pass}，不消耗任何东西。每次询问只结算一次：击杀时的二次打击
     * 模拟与救世主同刻记忆属于击杀，不在此重放；在血量池上，二次打击是整次受击的重复（{@code attack.api.AttackRepeat}），会再次
     * 询问这里。
     *
     * <p>方向：这一击带有 {@link BodyHit#origin()} 时以它为准（出手者的眼睛、皮套的眼睛、爆心），与表中的来源无关；近战距离规则
     * 只是用来区分远程刀杀与面前的一击，当这一击自己说明了来处时就不需要它。没有来源位置时，与击杀路径在没有来源作用域时的做法
     * 一致：取凶手的位置（近战死因只在 {@link BodyguardRules#MELEE_MAX_DISTANCE} 以内），没有凶手则完全不格挡。</p>
     */
    public static ProtectionAnswer answerHit(Attack hit) {
        ServerPlayerEntity victim = hit.victim();
        Identifier deathReason = hit.deathReason();
        BodyguardProtectionRules.Protection protection =
                BodyguardProtectionRules.forReason(deathReason, AttackOriginScope.currentBlast() != null);
        if (!protection.shieldBlocks() || !BodyguardShieldService.isRaisedForBlocking(victim)) {
            return ProtectionAnswer.pass();
        }
        ServerPlayerEntity killer = hit.killer();
        Vec3d origin = hit.origin();
        boolean faces = origin != null
                ? inFront(victim, origin)
                : shieldFaces(victim, killer, protection.source(), null);
        if (!faces) {
            return ProtectionAnswer.pass();
        }
        int points = BodyguardProtectionRules.shieldPoints(protection,
                SparkRoleApi.piercingShotAmmoId(victim, killer, deathReason));
        blockWithShield(victim, killer, points, deathReason.toString());
        return ProtectionAnswer.blocked();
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
     * @return true to cancel the kill / 返回 true 取消本次击杀
     */
    public static boolean tryBlockKill(
            ServerPlayerEntity victim,
            @Nullable ServerPlayerEntity killer,
            Identifier deathReason,
            boolean force
    ) {
        if (force || victim == null || !GameFunctions.isPlayerPlayingAndAlive(victim)) {
            return false;
        }
        // Body-health mode: the shield already answered the hit whose kill this is (one ask per hit), and the vest is
        // armour only for a victim the pool covers (owner 2026-11-30). Both stay as they were everywhere else.
        // 部位血量模式：这次击杀所属的受击已经问过盾（每次受击只问一次）；对血量池覆盖的受害者，防弹衣只是护甲（所有者
        // 2026-11-30）。其余情况两者均保持原样。
        boolean shieldAnswered = AttackScope.answered(victim, AttackScope.Stage.SHIELDS);
        // The Savior settles one hit with up to ten killPlayer retries in the same tick (SaviorRules.settleKill,
        // SparkWitch PR #200). Once the shield has blocked that hit, the retries are the same hit: blocked again with no
        // stamina, sound or record, even if that block broke the shield. Other reasons never take this path.
        // 救世主在同一刻内以最多 10 次 killPlayer 重试结算一击（SaviorRules.settleKill，SparkWitch PR #200）。
        // 盾挡下这一击后，这些重试仍是同一击：再次挡下，不耗体力、不响音效、不记录，即使那次格挡已经破盾。其他死因不走此路径。
        BodyguardSettlementMemo.Key settlement = BodyguardProtectionRules.settlesOncePerTick(deathReason)
                ? new BodyguardSettlementMemo.Key(victim.getUuid(), killer == null ? null : killer.getUuid(),
                        deathReason, victim.getServer().getTicks())
                : null;
        if (settlement != null && !shieldAnswered && SETTLEMENTS.wasBlocked(settlement)) {
            return true;
        }
        Vec3d blast = AttackOriginScope.currentBlast();
        BodyguardProtectionRules.Protection protection = BodyguardProtectionRules.forReason(deathReason, blast != null);
        boolean shieldBlocks = protection.shieldBlocks() && !shieldAnswered;
        boolean vestStops = protection.vest() && vestStopsKills(victim);
        if (!shieldBlocks && !vestStops) {
            return false;
        }
        boolean shieldApplies = shieldBlocks && shieldFaces(victim, killer, protection.source(), blast);
        if (!shieldApplies && !(vestStops && BodyguardVestService.isWorn(victim))) {
            return false;
        }

        // The Second Strike trait re-settles a shielded attack once, but its snapshot does not know this gear, so it
        // is mirrored here: two settlements, each stopped by the shield if still up, else by the vest, else the kill
        // goes on to the remaining protections.
        // 二次打击特质会让被护盾挡下的攻击再结算一次，但它的快照不认识这套装备，所以在这里模拟：共两次结算，
        // 每次先由仍举着的盾挡，否则由防弹衣挡，都挡不住时击杀继续交给其余保护。
        int settlements = killer != null && killer != victim
                && SparkTraitsApi.hasActiveTrait(killer, BodyguardRules.SECOND_STRIKE_TRAIT_ID) ? 2 : 1;
        boolean shieldBlocked = false;
        for (; settlements > 0; settlements--) {
            if (shieldApplies && BodyguardShieldService.isRaisedForBlocking(victim)) {
                // The AXMC never pierces the shield; only the stamina it costs depends on the round (owner 2026-10-07).
                // AXMC 从不击穿盾牌；只有体力消耗取决于弹种（所有者 2026-10-07）。
                int points = BodyguardProtectionRules.shieldPoints(protection,
                        SparkRoleApi.piercingShotAmmoId(victim, killer, deathReason));
                blockWithShield(victim, killer, points, deathReason.toString());
                shieldBlocked = true;
            } else if (vestStops && BodyguardVestService.isWorn(victim)) {
                // The vest is one shield layer to the USEC's AXMC (owner 2026-10-07): a shot with pierce budget left
                // spends it like a pierced whiskey layer, and this same killPlayer goes on to the remaining protections
                // with one pierce fewer. A spent vest is never worn again, so no retry or replay re-checks it.
                // 对 USEC 的 AXMC 而言防弹衣是一层护盾（所有者 2026-10-07）：仍有穿透预算的子弹会像击穿一层威士忌
                // 那样把它报废，同一次 killPlayer 带着少一次的穿透继续交给其余保护。报废的防弹衣不会再穿上，因此任何重试或
                // 重放都不会再检查它。
                boolean pierced = SparkRoleApi.tryPierceShieldLayer(victim, killer, deathReason);
                breakVest(victim, killer, deathReason);
                if (pierced) {
                    return false;
                }
            } else {
                return false;
            }
        }
        if (settlement != null && shieldBlocked) {
            SETTLEMENTS.rememberBlock(settlement);
        }
        return true;
    }

    /**
     * Whether the worn vest still stops one kill and breaks: always, except for a victim the body-health pool covers,
     * for whom it is armour only (owner 2026-11-30). / 穿着的防弹衣是否仍会挡下一次击杀并报废：总是如此，除非受害者被部位
     * 血量池覆盖——对其而言它只是护甲（所有者 2026-11-30）。
     */
    public static boolean vestStopsKills(ServerPlayerEntity wearer) {
        return !BodyDamageService.applies(wearer);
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
                && shieldFaces(target, gunner, BodyguardProtectionRules.Source.ATTACKER, null)) {
            return ShouldPunishGunShooter.PunishResult.cancel();
        }
        return null;
    }

    private static boolean shieldFaces(
            ServerPlayerEntity victim,
            @Nullable ServerPlayerEntity killer,
            BodyguardProtectionRules.Source source,
            @Nullable Vec3d blast
    ) {
        if (!BodyguardShieldService.isRaisedForBlocking(victim)) {
            return false;
        }
        Vec3d origin;
        if (source == BodyguardProtectionRules.Source.BLAST && blast != null) {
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
