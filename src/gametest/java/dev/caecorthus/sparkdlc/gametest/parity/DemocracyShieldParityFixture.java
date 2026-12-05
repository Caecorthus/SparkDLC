package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.SparkDlcItems;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardProtectionService;
import dev.caecorthus.sparkdlc.role.civilian.bodyguard.BodyguardShieldService;
import dev.doctor4t.wathe.cca.PlayerStaminaComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.Objects;

/**
 * The Bodyguard's Democracy Shield: raised in the victim's main hand long enough to block, with a full stamina bar,
 * the victim turned to face the attacker where it stands when armed. The probe is a revolver shot, whose table source
 * is the attacker (no melee distance rule). The shield is not consumed: it stands while it is still raised for
 * blocking (a block that empties the bar breaks it). The vest is armour only on the pool and is not armed here.
 * 保镖的民主盾牌：举在受害者主手中、举起足够久可格挡、体力条满，受害者转身面向布置时攻击者所在的位置。探测攻击是一发左轮射击，
 * 其表中来源为攻击者（不适用近战距离规则）。盾不会被消耗：只要仍举着可格挡就算仍在（耗尽体力条的格挡会使其破碎）。防弹衣在血量池
 * 上只是护甲，此处不布置。
 */
public final class DemocracyShieldParityFixture implements ProtectionParityFixture {
    /** Stamina ticks the holder starts with. / 持盾者开始时的体力刻数。 */
    private static final float STAMINA = 200.0F;
    /** Ticks the shield has been raised: past the blocking raise. / 盾已举起的刻数：超过可格挡的举起时间。 */
    private static final int RAISED_TICKS = 10;

    @Override
    public Identifier protection() {
        return BodyguardProtectionService.DEMOCRACY_SHIELD_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        Objects.requireNonNull(attacker, "the Democracy Shield faces an attacker");
        float yaw = (float) Math.toDegrees(Math.atan2(attacker.getZ() - victim.getZ(), attacker.getX() - victim.getX()))
                - 90.0F;
        victim.setYaw(yaw);
        victim.setHeadYaw(yaw);
        victim.bodyYaw = yaw;
        if (victim.isUsingItem()) {
            victim.clearActiveItem();
        }
        victim.getInventory().selectedSlot = 0;
        victim.getInventory().setStack(0, new ItemStack(SparkDlcItems.democracyShield()));
        victim.setCurrentHand(Hand.MAIN_HAND);
        try {
            Field left = LivingEntity.class.getDeclaredField("itemUseTimeLeft");
            left.setAccessible(true);
            left.setInt(victim, victim.getActiveItem().getMaxUseTime(victim) - RAISED_TICKS);
        } catch (ReflectiveOperationException failure) {
            throw new GameTestException("cannot age the raise of the Democracy Shield: " + failure);
        }
        PlayerStaminaComponent stamina = PlayerStaminaComponent.KEY.get(victim);
        stamina.setMaxSprintTime((int) STAMINA);
        stamina.setSprintingTicks(STAMINA);
        stamina.setExhausted(false);
        if (!BodyguardShieldService.isRaisedForBlocking(victim)) {
            throw new GameTestException("the Democracy Shield is not raised for blocking");
        }
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.GUN;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return BodyguardShieldService.isRaisedForBlocking(victim);
    }
}
