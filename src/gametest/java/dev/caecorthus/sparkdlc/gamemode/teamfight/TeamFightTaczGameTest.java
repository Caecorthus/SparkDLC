package dev.caecorthus.sparkdlc.gamemode.teamfight;

import com.mojang.authlib.GameProfile;
import dev.caecorthus.sparkdlc.compat.tacz.TaczGuns;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GearItem;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunCatalog;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunChoice;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.GunSlot;
import dev.caecorthus.sparkdlc.gamemode.teamfight.loadout.Loadout;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.GameTest;
import net.minecraft.test.GameTestException;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * The gun half of the team fight mode against a real TACZ Refabricated. TACZ is an optional mod that Loom cannot put
 * on the dev runtime by itself, so this class passes without doing anything when TACZ is absent (it says so in the
 * log) and checks the catalog, the guns handed out and both refills when a developer has put TACZ there.
 * 针对真实 TACZ Refabricated 的团队战枪械部分。TACZ 是可选模组，Loom 无法自行把它放进开发运行环境，因此 TACZ 不在时本类不做任何事
 * 直接通过（并在日志中说明）；开发者把 TACZ 放进运行环境后，它检查目录、发放的枪械与两种补充。
 */
public final class TeamFightTaczGameTest implements FabricGameTest {
    private static final Logger LOGGER = LoggerFactory.getLogger("sparkdlc_gametest");

    private static final Identifier M4A1 = Identifier.of("tacz", "m4a1");
    private static final Identifier GLOCK = Identifier.of("tacz", "glock_17");
    private static final Identifier RPG7 = Identifier.of("tacz", "rpg7");
    private static final Identifier M320 = Identifier.of("tacz", "m320");
    private static final Identifier HE_AMMO = Identifier.of("tacz", "ammo_mod_he");

    // TACZ's keys in a gun's custom data (GunItemDataAccessor). / TACZ 在枪械自定义数据中的键（GunItemDataAccessor）。
    private static final String AMMO_KEY = "GunCurrentAmmoCount";
    private static final String RESERVE_KEY = "DummyAmmo";
    private static final String LOCK_KEY = "AttachmentLock";

    @GameTest(templateName = EMPTY_STRUCTURE)
    public void taczCatalogKitAndRefills(TestContext context) {
        if (!TaczGuns.isLoaded()) {
            LOGGER.info("TeamFightTaczGameTest: TACZ is not on this runtime, nothing checked");
            context.complete();
            return;
        }
        GunCatalog catalog = TeamFightLoadouts.catalog();
        Set<String> types = new TreeSet<>();
        for (GunCatalog.GunEntry gun : catalog.guns()) {
            types.add(gun.type());
            require(!TeamFightLoadouts.LAUNCHER_TYPE.equals(gun.type()), gun.id() + " is a launcher in the catalog");
        }
        LOGGER.info("TeamFightTaczGameTest: {} guns of types {}, {} attachments", catalog.guns().size(), types,
                catalog.attachments().size());
        require(!catalog.guns().isEmpty(), "TACZ is loaded but the catalog has no gun");
        require(catalog.gun(RPG7) == null, "the RPG-7 is in the catalog");
        require(catalog.gun(M320) == null, "the M320 is in the catalog");
        for (GunCatalog.AttachmentEntry attachment : catalog.attachments()) {
            require(!attachment.id().equals(HE_AMMO), "the HE ammunition mod is in the catalog");
        }

        GunCatalog.GunEntry rifle = catalog.gun(M4A1);
        GunCatalog.GunEntry pistol = catalog.gun(GLOCK);
        require(rifle != null && "rifle".equals(rifle.type()), "tacz:m4a1 should be a rifle of the catalog");
        require(pistol != null && pistol.secondary(), "tacz:glock_17 should be a pistol of the catalog");
        require(rifle.reserve() == 180, "a rifle's reserve should be 180, is " + rifle.reserve());
        LOGGER.info("TeamFightTaczGameTest: m4a1 {} + {}, glock_17 {} + {}", rifle.magazine(), rifle.reserve(),
                pistol.magazine(), pistol.reserve());

        // The default loadout, and what sanitizing does to a loadout no screen would send.
        // 默认配装，以及校正如何处理任何界面都不会发出的配装。
        Loadout byDefault = TeamFightLoadouts.orDefault(null, catalog, List.of());
        require(byDefault.primary().map(GunChoice::gunId).equals(Optional.of(M4A1)), "default primary: " + byDefault);
        require(byDefault.secondary().map(GunChoice::gunId).equals(Optional.of(GLOCK)),
                "default secondary: " + byDefault);
        Loadout crossed = TeamFightLoadouts.sanitize(new Loadout(Optional.of(GunChoice.bare(GLOCK)),
                Optional.of(GunChoice.bare(M4A1)), GearItem.ALL_MASK, "no such set"), catalog, List.of());
        require(crossed.primary().isEmpty() && crossed.secondary().isEmpty() && crossed.armorSet().isEmpty(),
                "a pistol as primary, a rifle as secondary and an unknown set should all be dropped: " + crossed);
        Loadout launcher = TeamFightLoadouts.sanitize(new Loadout(Optional.of(GunChoice.bare(RPG7)),
                Optional.empty(), 0, ""), catalog, List.of());
        require(launcher.primary().isEmpty(), "the RPG-7 should be dropped from a loadout");

        // One attachment per slot the rifle takes, plus one it does not take in a slot of its own.
        // 步枪每个可用槽位各装一个配件，另加一个它不接受的配件。
        Map<GunSlot, Identifier> fitted = new EnumMap<>(GunSlot.class);
        for (GunSlot slot : GunSlot.values()) {
            List<GunCatalog.AttachmentEntry> fitting = catalog.attachmentsFor(rifle, slot);
            if (!fitting.isEmpty()) {
                fitted.put(slot, fitting.getFirst().id());
            }
        }
        require(!fitted.isEmpty(), "the M4A1 should take at least one attachment");
        Map<GunSlot, Identifier> wished = new EnumMap<>(fitted);
        wished.put(GunSlot.SCOPE, HE_AMMO);
        Loadout wish = new Loadout(Optional.of(new GunChoice(M4A1, wished)), Optional.of(GunChoice.bare(GLOCK)),
                GearItem.KNIFE.bit(), "");
        Loadout loadout = TeamFightLoadouts.sanitize(wish, catalog, List.of());
        require(!HE_AMMO.equals(loadout.primary().orElseThrow().attachments().get(GunSlot.SCOPE)),
                "an attachment the catalog does not list for the gun should be dropped");
        // What the rifle really carries: the fitted attachments, minus the scope the wish replaced with a forbidden one.
        // 步枪实际携带的配件：已选配件，去掉被愿望替换成禁用配件的瞄具。
        loadout = loadout.withPrimary(Optional.of(new GunChoice(M4A1, fitted)));

        ServerPlayerEntity player = FakePlayer.get(context.getWorld(),
                new GameProfile(UUID.randomUUID(), "tf_tacz"));
        player.getInventory().clear();
        try {
            TeamFightKit.give(player, loadout, List.of());
            List<ItemStack> guns = guns(player);
            require(guns.size() == 2, "two guns should be handed out, found " + guns.size());
            ItemStack primary = gun(guns, M4A1);
            ItemStack secondary = gun(guns, GLOCK);
            int magazine = TaczGuns.magazineOf(primary);
            require(magazine >= rifle.magazine(), "magazine with attachments " + magazine + " < bare "
                    + rifle.magazine());
            require(data(primary).getInt(AMMO_KEY) == magazine, "the primary should start with a full magazine: "
                    + data(primary));
            require(data(primary).getInt(RESERVE_KEY) == 180, "the primary's reserve: " + data(primary));
            require(data(primary).getBoolean(LOCK_KEY), "the primary's attachments should be locked");
            require(data(secondary).getInt(RESERVE_KEY) == pistol.reserve(), "the secondary's reserve: "
                    + data(secondary));
            LOGGER.info("TeamFightTaczGameTest: handed out {} with {} attachments, data {}", M4A1, fitted.size(),
                    data(primary));

            // Shoot both dry, then buy the refill. / 把两把枪打空，再购买补充。
            for (ItemStack gun : guns) {
                NbtComponent.set(DataComponentTypes.CUSTOM_DATA, gun, tag -> {
                    tag.putInt(AMMO_KEY, 0);
                    tag.putInt(RESERVE_KEY, 0);
                });
            }
            require(TeamFightKit.refillAmmo(player), "refillAmmo should report the guns it filled");
            require(data(primary).getInt(AMMO_KEY) == magazine && data(primary).getInt(RESERVE_KEY) == 180,
                    "the refill should restore magazine and reserve: " + data(primary));
            require(data(secondary).getInt(RESERVE_KEY) == pistol.reserve(), "the refill of the secondary: "
                    + data(secondary));

            TeamFightKit.strip(player);
            require(guns(player).isEmpty(), "strip should take every gun back");
            require(!TeamFightKit.refillAmmo(player), "refillAmmo without a gun should refuse");
        } finally {
            player.getInventory().clear();
        }
        context.complete();
    }

    private static List<ItemStack> guns(ServerPlayerEntity player) {
        List<ItemStack> guns = new ArrayList<>();
        for (int slot = 0; slot < player.getInventory().size(); slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (!stack.isEmpty() && TaczGuns.isGun(stack)) {
                guns.add(stack);
            }
        }
        return guns;
    }

    private static ItemStack gun(List<ItemStack> guns, Identifier id) {
        for (ItemStack gun : guns) {
            if (id.equals(TaczGuns.gunIdOf(gun))) {
                return gun;
            }
        }
        throw new GameTestException("no " + id + " among the guns handed out");
    }

    private static NbtCompound data(ItemStack stack) {
        return stack.getOrDefault(DataComponentTypes.CUSTOM_DATA, NbtComponent.DEFAULT).copyNbt();
    }

    private static void require(boolean value, String description) {
        if (!value) {
            throw new GameTestException(description);
        }
    }
}
