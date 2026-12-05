package dev.caecorthus.sparkdlc.gametest.parity;

import dev.caecorthus.sparkdlc.trait.api.TraitAssignmentReason;
import dev.caecorthus.sparkdlc.trait.api.TraitRemovalReason;
import dev.caecorthus.sparkdlc.trait.component.TraitPlayerComponent;
import dev.caecorthus.sparkdlc.trait.global.StandsFirmService;
import dev.caecorthus.sparkdlc.trait.global.StandsFirmTrait;
import dev.doctor4t.wathe.api.WatheRoles;
import dev.doctor4t.wathe.cca.GameWorldComponent;
import dev.doctor4t.wathe.game.GameConstants;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Stands Firm: the victim and the attacker are made civilians (call after the round's roles are set) and the victim
 * stands firm; the attacker's knife attack, one of the holder's own faction, is voided in both modes and the trait
 * stays. {@link #close} takes the trait off again.
 * 立场坚定：受害者与攻击者被设为平民（在对局职业设置之后调用），受害者持有立场坚定；攻击者的小刀攻击（持有者同阵营的攻击）在两种
 * 模式下都被判无效，词条保留。{@link #close} 再次移除该词条。
 */
public final class StandsFirmParityFixture implements ProtectionParityFixture, AutoCloseable {
    private final List<ServerPlayerEntity> armed = new ArrayList<>();

    @Override
    public Identifier protection() {
        return StandsFirmService.PROTECTION;
    }

    @Override
    public void arm(TestContext context, ServerPlayerEntity victim, @Nullable ServerPlayerEntity attacker) {
        Objects.requireNonNull(attacker, "Stands Firm judges an attacker of the holder's faction");
        GameWorldComponent game = GameWorldComponent.KEY.get(victim.getWorld());
        game.addRole(victim, WatheRoles.CIVILIAN);
        game.addRole(attacker, WatheRoles.CIVILIAN);
        TraitPlayerComponent.KEY.get(victim).setActiveTraits(List.of(StandsFirmTrait.ID), TraitAssignmentReason.INTERNAL);
        armed.add(victim);
    }

    @Override
    public Identifier probeReason() {
        return GameConstants.DeathReasons.KNIFE;
    }

    @Override
    public boolean standing(ServerPlayerEntity victim) {
        return TraitPlayerComponent.KEY.get(victim).hasActiveTrait(StandsFirmTrait.ID);
    }

    @Override
    public void close() {
        for (ServerPlayerEntity victim : armed) {
            TraitPlayerComponent.KEY.get(victim).clearActiveTraits(TraitRemovalReason.INTERNAL);
        }
        armed.clear();
    }
}
