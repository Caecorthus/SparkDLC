package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.health.BodyHealthComponent;
import dev.caecorthus.sparkdlc.health.BodyPart;
import dev.caecorthus.sparkdlc.role.killer.dio.DioCarnival;
import dev.caecorthus.sparkdlc.role.killer.dio.DioComponent;
import dev.caecorthus.sparkdlc.role.killer.dio.DioRules;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The save of Dio's Final Carnival (owner 2026-12-09): the victim is made a Dio with 8 feeds (call after the round's
 * roles are set), and every part of its pool is put at 1 so that the probe would kill it on the pool too (the save
 * answers only an attack that would kill, as every classic attack would, the Charon's pardon's precedent); the
 * attacker's knife attack is blocked in both modes, piercing or not, and starts the Carnival, after which the save is
 * spent. {@link #close} drops the Carnival without a death and puts the pool back.
 * 迪奥「最后的狂欢」的保命（所有者 2026-12-09）：把受害者设为已吸食 8 次的迪奥（须在本局身份设置之后调用），并把其血量池每个部位
 * 设为 1，使探测攻击在血量池上同样致命（保命只回应会致死的攻击，原模式的每次攻击都是如此，沿用卡戎宽恕的先例）；攻击者的小刀攻击
 * 在两种模式下、无论是否穿透都被挡下并开启狂欢，此后保命即已用掉。{@link #close} 不附带死亡地解除狂欢并恢复血量池。
 */
public final class DioCarnivalSaveParityFixture implements ProtectionParityFixture, AutoCloseable {
    private final List<ServerPlayerEntity> armed = new ArrayList<>();

    @Override
    public Identifier protection() {
        return DioCarnival.SAVE_PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        GameWorldComponent.KEY.get(victim.getWorld()).addRole(victim, SparkDlcRoles.dio());
        DioComponent state = DioComponent.KEY.get(victim);
        state.clearAll();
        for (int feed = 0; feed < DioRules.CARNIVAL_FEEDS; feed++) {
            state.recordFeed();
        }
        BodyHealthComponent pool = BodyHealthComponent.KEY.get(victim);
        for (BodyPart part : BodyPart.values()) {
            pool.setHealth(part, 1);
        }
        armed.add(victim);
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return DioComponent.KEY.get(victim).carnivalReady();
    }

    @Override
    public void close() {
        for (ServerPlayerEntity victim : armed) {
            DioComponent.KEY.get(victim).clearAll();
            EntityAttributeInstance speed = victim.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
            if (speed != null) {
                speed.removeModifier(DioRules.CARNIVAL_SPEED_MODIFIER_ID);
            }
            BodyHealthComponent.KEY.get(victim).restoreAll();
        }
        armed.clear();
    }
}
