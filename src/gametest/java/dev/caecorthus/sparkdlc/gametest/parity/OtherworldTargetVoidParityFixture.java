package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterOtherworldComponent;
import dev.caecorthus.sparkdlc.role.killer.specter.SpecterOtherworldService;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.cca.PlayerMoodComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * The Otherworld target void: the attacker is made the Specter and the victim a sane civilian (call after the round's
 * roles are set), and the Otherworld is open for 200 ticks; the Specter's knife attack on that non-target is voided in
 * both modes and the Otherworld stays open. {@link #close} closes it if it was closed before.
 * 里世界索敌作废：攻击者被设为幽魂、受害者被设为理智正常的平民（在对局职业设置之后调用），里世界开启 200 刻；幽魂对这名非目标的
 * 小刀攻击在两种模式下都被判无效，里世界保持开启。{@link #close} 在里世界原本关闭时关闭它。
 */
public final class OtherworldTargetVoidParityFixture implements ProtectionParityFixture, AutoCloseable {
    private @Nullable ServerWorld world;
    private boolean wasOpen;

    @Override
    public Identifier protection() {
        return SpecterOtherworldService.TARGET_VOID_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        Objects.requireNonNull(attacker, "the void judges a Specter's attack");
        ServerWorld armedIn = victim.getServerWorld();
        GameWorldComponent game = GameWorldComponent.KEY.get(armedIn);
        game.addRole(attacker, SparkDlcRoles.specter());
        game.addRole(victim, WatheRoles.CIVILIAN);
        PlayerMoodComponent.KEY.get(victim).setMood(1.0F);
        SpecterOtherworldComponent otherworld = SpecterOtherworldComponent.KEY.get(armedIn);
        if (world == null) {
            wasOpen = otherworld.isActive();
        }
        world = armedIn;
        otherworld.start(200, null);
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return SpecterOtherworldComponent.KEY.get(victim.getServerWorld()).isActive();
    }

    @Override
    public void close() {
        if (world != null && !wasOpen) {
            SpecterOtherworldComponent.KEY.get(world).clear();
        }
        world = null;
    }
}
