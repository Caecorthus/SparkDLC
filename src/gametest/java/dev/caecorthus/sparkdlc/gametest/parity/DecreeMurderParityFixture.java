package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.SparkDlcRoles;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decree;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeDomainService;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.DecreeMurderProtection;
import dev.caecorthus.sparkdlc.role.civilian.decreemage.Decrees;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.entity.Entity;
import net.minecraft.server.PlayerManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.UUID;

/**
 * The Decree Mage's 禁止杀人: the attacker is made a Decree Mage who is online and in the world (a domain lives only
 * around such a caster; call after the round's roles are set, the round puts the roles back) and opens a 禁止杀人
 * domain, which binds its own caster. The bound attacker's knife attack is voided in both modes, and the rule, which
 * is the domain around the attacker, stands. Closing ends the domain and takes the attacker out of the world again.
 * 律令法师的“禁止杀人”：攻击者被设为在线且身处世界中的律令法师（领域只存在于这样的施法者周围；在对局职业设置之后调用，对局会恢复
 * 职业），并展开一个约束施法者自己的“禁止杀人”领域。被约束的攻击者的一次小刀攻击在两种模式下都被判无效，而规则（即攻击者周围的
 * 领域）仍在。关闭时结束领域，并把攻击者重新移出世界。
 */
public final class DecreeMurderParityFixture implements ProtectionParityFixture, AutoCloseable {
    private @Nullable ServerPlayerEntity bound;

    @Override
    public Identifier protection() {
        return DecreeMurderProtection.PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        if (attacker == null) {
            throw new IllegalArgumentException("the rule answers a bound attacker's attack");
        }
        ServerWorld world = attacker.getServerWorld();
        GameWorldComponent.KEY.get(world).addRole(attacker, SparkDlcRoles.decreeMage());
        onlinePlayers(world).put(attacker.getUuid(), attacker);
        if (!world.spawnEntity(attacker)) {
            throw new GameTestException("the attacker did not enter the world");
        }
        bound = attacker;
        DecreeDomainService.open(attacker, Decree.MURDER, world.getTime() + Decree.MURDER.durationTicks());
        if (!Decrees.isRestricted(attacker, Decree.MURDER)) {
            throw new GameTestException("the attacker is not bound by the domain it opened");
        }
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return bound != null && Decrees.isRestricted(bound, Decree.MURDER);
    }

    @Override
    public void close() {
        ServerPlayerEntity attacker = bound;
        bound = null;
        if (attacker == null) {
            return;
        }
        ServerWorld world = attacker.getServerWorld();
        DecreeDomainService.end(attacker.getUuid());
        // Frees who the domain bound while they are still in the world. / 在被约束者仍在世界中时解除约束。
        DecreeDomainService.tick(world);
        onlinePlayers(world).remove(attacker.getUuid(), attacker);
        attacker.remove(Entity.RemovalReason.DISCARDED);
    }

    @SuppressWarnings("unchecked")
    private static Map<UUID, ServerPlayerEntity> onlinePlayers(ServerWorld world) {
        try {
            Field field = PlayerManager.class.getDeclaredField("playerMap");
            field.setAccessible(true);
            return (Map<UUID, ServerPlayerEntity>) field.get(world.getServer().getPlayerManager());
        } catch (ReflectiveOperationException e) {
            throw new GameTestException("the player manager has no player map: " + e);
        }
    }
}
