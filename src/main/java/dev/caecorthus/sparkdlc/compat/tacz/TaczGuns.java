package dev.caecorthus.sparkdlc.compat.tacz;

import dev.caecorthus.sparkdlc.SparkDLC;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The guns and attachments of TACZ Refabricated ({@value #MOD_ID}), for both sides: what the loaded gun packs hold,
 * which attachment fits which gun, a ready-to-fire gun stack, and its ammunition.
 *
 * <p>TACZ is optional and is not on the compile classpath, so every TACZ class and method is reached by reflection.
 * The handles are resolved once, on first use, and fail-safe: without TACZ, or with a TACZ whose seams moved, one
 * warning is logged and every method answers as if TACZ were absent (empty list, {@link ItemStack#EMPTY},
 * {@code false}, {@code 0}, {@code null}). Nothing here throws to its caller; a call that fails later is logged once
 * per operation and answers the same way.</p>
 *
 * <p><b>TACZ's API, never its NBT.</b> A gun keeps its state in vanilla custom data ({@code GunId},
 * {@code GunCurrentAmmoCount}, {@code DummyAmmo}, {@code Attachment<SLOT>} holding a saved attachment stack, …), but
 * nothing here reads or writes those keys. Every operation goes through {@code TimelessAPI}, {@code GunItemBuilder},
 * {@code AttachmentItemBuilder}, {@code IGun} and {@code AttachmentDataUtils}, because their side effects are the
 * behaviour wanted: the builder picks the item class from the gun's index and installs attachments through
 * {@code IGun.installAttachment} (allow-list tags, slot adapters, the registry-aware stack codec); the magazine size
 * with an extended magazine comes from the gun's own per-level table and its exclusive attachment data; the gun id
 * falls back to TACZ's placeholder. The price is that all of them must resolve, or the adapter is off as a whole.</p>
 *
 * <p>The lists reflect TACZ's index at the moment of the call: packs reload, and a multiplayer client only has the
 * index its server sent after joining. Call from the game thread of the side (TACZ's index maps are plain maps).</p>
 *
 * <p><b>Refit.</b> A loadout gun is refitted in TACZ's own refit screen, on a preview gun the server lends
 * ({@link #refitPreviewGun}, {@link #installVirtual}, {@link #attachmentsOf}, {@link #refitChanged}). Those four also
 * need {@code VirtualOemAttachment}, {@code AttachmentPropertyManager} and TACZ's refresh message, which are outside
 * its api package: they resolve as a group of their own, and without them only the refit is off.</p>
 *
 * TACZ Refabricated（{@value #MOD_ID}）的枪械与配件，双端通用：已加载枪包里有什么、哪个配件能装在哪把枪上、一把可直接开火
 * 的枪械物品，以及它的弹药。
 *
 * <p>TACZ 是可选模组，不在编译类路径上，因此所有 TACZ 的类与方法都通过反射访问。句柄在首次使用时解析一次，并且失败即安全：
 * 没有 TACZ，或 TACZ 的接缝发生变动时，只记录一次警告，所有方法都按 TACZ 不存在来回答（空列表、{@link ItemStack#EMPTY}、
 * {@code false}、{@code 0}、{@code null}）。这里不会向调用方抛出异常；之后某次调用失败时，每种操作只记录一次，并同样按不存在回答。</p>
 *
 * <p><b>只用 TACZ 的 API，不碰它的 NBT。</b>枪械的状态存放在原版自定义数据里（{@code GunId}、{@code GunCurrentAmmoCount}、
 * {@code DummyAmmo}、保存着配件物品的 {@code Attachment<SLOT>} 等），但这里不读写这些键。所有操作都经由 {@code TimelessAPI}、
 * {@code GunItemBuilder}、{@code AttachmentItemBuilder}、{@code IGun} 与 {@code AttachmentDataUtils}，因为它们的副作用正是所需
 * 的行为：构建器按枪械索引选择物品类，并通过 {@code IGun.installAttachment} 安装配件（允许列表标签、槽位适配器、带注册表的
 * 物品编解码）；装了扩容弹匣后的弹匣容量来自枪械自身的分级表及其专属配件数据；枪械 id 会回退到 TACZ 的占位值。代价是它们必须
 * 全部解析成功，否则整个适配器关闭。</p>
 *
 * <p>列表反映调用当时 TACZ 的索引：枪包会重载，多人游戏的客户端只有加入后服务器发来的索引。请在所在端的游戏线程调用
 * （TACZ 的索引表是普通 Map）。</p>
 *
 * <p><b>改装。</b>配装中的枪在 TACZ 自己的改枪界面里改装，对象是服务端借出的预览枪（{@link #refitPreviewGun}、
 * {@link #installVirtual}、{@link #attachmentsOf}、{@link #refitChanged}）。这四个方法还需要 {@code VirtualOemAttachment}、
 * {@code AttachmentPropertyManager} 与 TACZ 的刷新消息，它们不在 TACZ 的 api 包内：它们自成一组解析，缺失时只是无法改装。</p>
 */
public final class TaczGuns {
    public static final String MOD_ID = "tacz";
    /** Custom-data key (a boolean) that marks a refit preview gun. / 标记改装预览枪的自定义数据键（布尔值）。 */
    public static final String REFIT_PREVIEW_KEY = "SparkDlcRefitPreview";

    // TACZ's placeholder for a gun item without an id (DefaultAssets.EMPTY_GUN_ID).
    // TACZ 给没有 id 的枪械物品用的占位值（DefaultAssets.EMPTY_GUN_ID）。
    private static final Identifier EMPTY_GUN_ID = Identifier.of(MOD_ID, "empty");
    // What IGun.getAttachmentId answers for an empty slot (DefaultAssets.EMPTY_ATTACHMENT_ID).
    // IGun.getAttachmentId 对空槽位的回答（DefaultAssets.EMPTY_ATTACHMENT_ID）。
    private static final Identifier EMPTY_ATTACHMENT_ID = Identifier.of(MOD_ID, "empty");
    // AttachmentType.NONE: "not an attachment". / AttachmentType.NONE：表示“不是配件”。
    private static final String NO_SLOT = "NONE";
    private static final String OPEN_BOLT = "OPEN_BOLT";
    // The modifier id of TACZ's ExplosionModifier (GunProperties.EXPLOSION).
    // TACZ 的 ExplosionModifier 的修改器 id（GunProperties.EXPLOSION）。
    private static final String EXPLOSION_MODIFIER = "explosion";

    // Identifier's own order is path first; the lists are by namespace, then path.
    // Identifier 自身的顺序是路径优先；这里的列表按命名空间、再按路径排序。
    private static final Comparator<Identifier> BY_ID =
            Comparator.comparing(Identifier::getNamespace).thenComparing(Identifier::getPath);

    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    /**
     * One gun of the loaded gun packs. {@code type} is TACZ's lower-case tab type ({@code pistol}, {@code sniper},
     * {@code rifle}, {@code shotgun}, {@code smg}, {@code rpg}, {@code mg}, {@code dmr}) exactly as the pack wrote it;
     * {@code magazine} is the capacity without attachments; {@code explosive} is the gun's own bullet exploding.
     * 已加载枪包中的一把枪。{@code type} 是 TACZ 的小写标签页类型（{@code pistol}、{@code sniper}、{@code rifle}、
     * {@code shotgun}、{@code smg}、{@code rpg}、{@code mg}、{@code dmr}），原样取自枪包；{@code magazine} 是不带配件的容量；
     * {@code explosive} 表示这把枪自身的子弹会爆炸。
     */
    public record Gun(Identifier id, String type, Identifier ammoId, int magazine, boolean openBolt,
                      boolean explosive) {
    }

    /**
     * One attachment. {@code slot} is the name of TACZ's {@code AttachmentType}: {@code SCOPE}, {@code MUZZLE},
     * {@code STOCK}, {@code GRIP}, {@code LASER}, {@code EXTENDED_MAG}. {@code hidden} is the pack keeping it out of
     * TACZ's creative tab; {@code explosive} is its data carrying an explosion modifier (the default pack's
     * {@code tacz:ammo_mod_he}, which sits in the {@code EXTENDED_MAG} slot).
     * 一个配件。{@code slot} 是 TACZ 的 {@code AttachmentType} 名称：{@code SCOPE}、{@code MUZZLE}、{@code STOCK}、
     * {@code GRIP}、{@code LASER}、{@code EXTENDED_MAG}。{@code hidden} 表示枪包不让它出现在 TACZ 的创造标签页；
     * {@code explosive} 表示它的数据带有爆炸修改器（默认枪包的 {@code tacz:ammo_mod_he}，它占用 {@code EXTENDED_MAG} 槽位）。
     */
    public record Attachment(Identifier id, String slot, boolean hidden, boolean explosive) {
    }

    private TaczGuns() {
    }

    /**
     * Whether TACZ is installed and every handle resolved. The first call resolves them.
     * TACZ 是否已安装且所有句柄都解析成功。首次调用时进行解析。
     */
    public static boolean isLoaded() {
        return Handles.INSTANCE != null;
    }

    /**
     * Every gun of TACZ's current index, by id (namespace, then path). Never null; unmodifiable.
     * TACZ 当前索引中的全部枪械，按 id 排序（先命名空间，后路径）。不会为 null；不可修改。
     */
    public static List<Gun> guns() {
        Handles h = Handles.INSTANCE;
        if (h == null) {
            return List.of();
        }
        try {
            Set<?> entries = (Set<?>) h.allGuns.invoke();
            List<Gun> guns = new ArrayList<>(entries.size());
            for (Object entry : entries) {
                if (entry instanceof Map.Entry<?, ?> pair && pair.getKey() instanceof Identifier id) {
                    Gun gun = describeGun(h, id, pair.getValue());
                    if (gun != null) {
                        guns.add(gun);
                    }
                }
            }
            guns.sort(Comparator.comparing(Gun::id, BY_ID));
            return List.copyOf(guns);
        } catch (Throwable failure) {
            return failed("gun list", failure, List.of());
        }
    }

    /**
     * Every attachment of TACZ's current index, by id; an entry of type {@code NONE} is left out. Hidden ones are
     * listed, marked {@link Attachment#hidden}. Never null; unmodifiable.
     * TACZ 当前索引中的全部配件，按 id 排序；类型为 {@code NONE} 的条目被略去。隐藏的配件仍会列出，并以
     * {@link Attachment#hidden} 标记。不会为 null；不可修改。
     */
    public static List<Attachment> attachments() {
        Handles h = Handles.INSTANCE;
        if (h == null) {
            return List.of();
        }
        try {
            Set<?> entries = (Set<?>) h.allAttachments.invoke();
            List<Attachment> attachments = new ArrayList<>(entries.size());
            for (Object entry : entries) {
                if (!(entry instanceof Map.Entry<?, ?> pair) || !(pair.getKey() instanceof Identifier id)
                        || pair.getValue() == null) {
                    continue;
                }
                Object index = pair.getValue();
                String slot = slotName(h.attachmentSlot.invoke(index));
                if (slot == null) {
                    continue;
                }
                Object pojo = h.attachmentPojo.invoke(index);
                boolean hidden = pojo != null && (boolean) h.pojoHidden.invoke(pojo);
                Object data = h.attachmentData.invoke(index);
                Map<?, ?> modifiers = data == null ? null : (Map<?, ?>) h.dataModifiers.invoke(data);
                boolean explosive = modifiers != null && modifiers.containsKey(EXPLOSION_MODIFIER);
                attachments.add(new Attachment(id, slot, hidden, explosive));
            }
            attachments.sort(Comparator.comparing(Attachment::id, BY_ID));
            return List.copyOf(attachments);
        } catch (Throwable failure) {
            return failed("attachment list", failure, List.of());
        }
    }

    /**
     * Whether the gun takes the attachment: the gun has that slot ({@code IGun.allowAttachmentType}) and TACZ's own
     * check ({@code IGun.allowAttachment}) passes, both asked on throwaway stacks. The slot is asked too because TACZ
     * reads nothing back from a slot the gun does not have.
     * 这把枪是否接受该配件：枪有这个槽位（{@code IGun.allowAttachmentType}），且 TACZ 自身的检查
     * （{@code IGun.allowAttachment}）通过，两者都在一次性物品上询问。之所以也问槽位，是因为 TACZ 不会从枪没有的槽位读回任何东西。
     */
    public static boolean allows(Identifier gunId, Identifier attachmentId) {
        Handles h = Handles.INSTANCE;
        if (h == null || gunId == null || attachmentId == null) {
            return false;
        }
        try {
            ItemStack gun = bareGun(h, gunId);
            return !gun.isEmpty() && allowedSlot(h, gun, attachmentId) != null;
        } catch (Throwable failure) {
            return failed("attachment check", failure, false);
        }
    }

    /**
     * A ready gun: full magazine for the given attachments (extended mag counted), a round in the barrel unless the
     * gun is open bolt, its first fire mode and its built-in default attachments exactly as TACZ's creative tab picks
     * them, every attachment of the map that the gun allows installed (map key = slot name as in
     * {@link Attachment#slot}; an unknown or disallowed entry, or one filed under another slot than its own, is
     * skipped), and the attachment lock set so TACZ's own refit screen cannot strip it. No reserve is set: until
     * {@link #refill} the gun reloads from ammo items. {@link ItemStack#EMPTY} when unknown or not loaded.
     * {@code registries} may be null (TACZ then uses its own).
     * 一把就绪的枪：按给定配件装满弹匣（计入扩容弹匣），非开膛待击的枪膛内有一发，射击模式与内置默认配件完全按 TACZ 创造标签页
     * 的选法，映射中这把枪允许的配件全部装上（键为 {@link Attachment#slot} 的槽位名；未知或不允许的条目、以及归错槽位的条目会被
     * 跳过），并设置配件锁，使 TACZ 自己的改装界面无法拆卸。不设置备弹：在 {@link #refill} 之前，这把枪从弹药物品换弹。
     * 未知或未加载时返回 {@link ItemStack#EMPTY}。{@code registries} 可以为 null（此时 TACZ 用它自己的）。
     */
    public static ItemStack gunStack(Identifier gunId, Map<String, Identifier> attachments,
                                     RegistryWrapper.WrapperLookup registries) {
        Handles h = Handles.INSTANCE;
        if (h == null || gunId == null) {
            return ItemStack.EMPTY;
        }
        try {
            Object data = gunData(h, gunId);
            if (data == null) {
                return ItemStack.EMPTY;
            }
            List<?> fireModes = (List<?>) h.dataFireModes.invoke(data);
            if (fireModes == null || fireModes.isEmpty()) {
                return ItemStack.EMPTY;
            }
            Object builder = h.gunBuilder.invoke();
            h.gunBuilderId.invoke(builder, gunId);
            h.gunBuilderFireMode.invoke(builder, fireModes.get(0));
            h.gunBuilderAmmo.invoke(builder, (int) h.dataAmmoAmount.invoke(data));
            h.gunBuilderBarrel.invoke(builder, !isOpenBolt(h, data));
            if (h.defaultAttachments != null) {
                h.gunBuilderDefaults.invoke(builder, (EnumMap<?, ?>) h.defaultAttachments.invoke(gunId));
            }
            if (attachments != null && !attachments.isEmpty()) {
                ItemStack probe = bareGun(h, gunId);
                for (Map.Entry<String, Identifier> wanted : attachments.entrySet()) {
                    if (probe.isEmpty() || wanted.getKey() == null || wanted.getValue() == null) {
                        continue;
                    }
                    Object slot = allowedSlot(h, probe, wanted.getValue());
                    if (slot != null && wanted.getKey().equals(slotName(slot))) {
                        h.gunBuilderAttachment.invoke(builder, slot, wanted.getValue());
                    }
                }
            }
            ItemStack gun = (ItemStack) h.gunBuilderBuild.invoke(builder, registries);
            if (gun == null || gun.isEmpty() || !h.gunType.isInstance(gun.getItem())) {
                return ItemStack.EMPTY;
            }
            // The builder loads the base magazine before it installs anything; the real capacity is known only now.
            // 构建器在安装任何配件之前就装入了基础弹匣；真正的容量此时才知道。
            h.gunSetAmmo.invoke(gun.getItem(), gun, (int) h.magazine.invoke(gun, data));
            h.gunSetLock.invoke(gun.getItem(), gun, true);
            return gun;
        } catch (Throwable failure) {
            return failed("gun stack", failure, ItemStack.EMPTY);
        }
    }

    /**
     * A stack of TACZ's attachment item for that id, for display and for TACZ's own install path.
     * {@link ItemStack#EMPTY} when the id is not in the index or TACZ is not loaded.
     * 该 id 对应的 TACZ 配件物品，用于显示，也可走 TACZ 自己的安装流程。id 不在索引中或 TACZ 未加载时返回
     * {@link ItemStack#EMPTY}。
     */
    public static ItemStack attachmentStack(Identifier attachmentId) {
        Handles h = Handles.INSTANCE;
        if (h == null || attachmentId == null) {
            return ItemStack.EMPTY;
        }
        try {
            if (((Optional<?>) h.findAttachment.invoke(attachmentId)).isEmpty()) {
                return ItemStack.EMPTY;
            }
            return buildAttachment(h, attachmentId);
        } catch (Throwable failure) {
            return failed("attachment stack", failure, ItemStack.EMPTY);
        }
    }

    /**
     * Whether the stack is the preview gun of a team fight refit: a gun the server lends for the time TACZ's refit
     * screen is open, told by {@link #REFIT_PREVIEW_KEY} in its custom data. Needs no TACZ to answer.
     * 该物品堆是否为团队战改装用的预览枪：服务端在 TACZ 改枪界面打开期间借出的枪，以其自定义数据中的 {@link #REFIT_PREVIEW_KEY}
     * 识别。回答这个问题不需要 TACZ。
     */
    public static boolean isRefitPreview(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        NbtComponent data = stack.get(DataComponentTypes.CUSTOM_DATA);
        return data != null && data.contains(REFIT_PREVIEW_KEY);
    }

    /**
     * The gun TACZ's refit screen works on while a loadout gun is refitted: the gun with its built-in default
     * attachments and the given ones (keys and skipping as in {@link #gunStack}), every one of them marked as a TACZ
     * "virtual OEM" attachment, so TACZ's own unload message hands the player no attachment item and needs no free
     * slot. As TACZ's builder leaves it, the gun has no attachment lock, an empty magazine, no round in the barrel and
     * no dummy ammo, so unloading an extended magazine ({@code IGun.dropAllAmmo}) finds nothing to give back either.
     * {@link #REFIT_PREVIEW_KEY} is set on it. {@link ItemStack#EMPTY} when the gun is unknown, {@code registries} is
     * null (attachments are saved through it), or TACZ or its refit seams are missing.
     * 改装配装枪械期间供 TACZ 改枪界面操作的枪：带有内置默认配件与给定配件（键与跳过规则同 {@link #gunStack}），且每个配件都标记为
     * TACZ 的“虚拟原厂”配件，因此 TACZ 自己的卸载消息不会给玩家任何配件物品，也不需要空栏位。按 TACZ 构建器的默认结果，这把枪没有
     * 配件锁、弹匣为空、膛内无弹、没有虚拟备弹，所以卸下扩容弹匣（{@code IGun.dropAllAmmo}）同样无物可退。枪上设有
     * {@link #REFIT_PREVIEW_KEY}。枪械未知、{@code registries} 为 null（配件经由它保存）、或 TACZ 及其改装接缝缺失时返回
     * {@link ItemStack#EMPTY}。
     */
    public static ItemStack refitPreviewGun(Identifier gunId, Map<String, Identifier> attachments,
                                            RegistryWrapper.WrapperLookup registries) {
        Handles h = Handles.INSTANCE;
        Handles.Refit r = h == null ? null : h.refit;
        if (r == null || gunId == null || registries == null) {
            return ItemStack.EMPTY;
        }
        try {
            Object data = gunData(h, gunId);
            if (data == null) {
                return ItemStack.EMPTY;
            }
            List<?> fireModes = (List<?>) h.dataFireModes.invoke(data);
            if (fireModes == null || fireModes.isEmpty()) {
                return ItemStack.EMPTY;
            }
            Object builder = h.gunBuilder.invoke();
            h.gunBuilderId.invoke(builder, gunId);
            h.gunBuilderFireMode.invoke(builder, fireModes.get(0));
            // The builder marks what it installs from this map. / 构建器会标记它从这张表安装的配件。
            if (h.defaultAttachments != null) {
                h.gunBuilderDefaults.invoke(builder, (EnumMap<?, ?>) h.defaultAttachments.invoke(gunId));
            }
            ItemStack gun = (ItemStack) h.gunBuilderBuild.invoke(builder, registries);
            if (gun == null || gun.isEmpty() || !h.gunType.isInstance(gun.getItem())) {
                return ItemStack.EMPTY;
            }
            if (attachments != null) {
                for (Map.Entry<String, Identifier> wanted : attachments.entrySet()) {
                    if (wanted.getKey() == null || wanted.getValue() == null) {
                        continue;
                    }
                    Object slot = allowedSlot(h, gun, wanted.getValue());
                    if (slot != null && wanted.getKey().equals(slotName(slot))) {
                        putVirtual(h, r, gun, wanted.getValue(), registries);
                    }
                }
            }
            NbtComponent.set(DataComponentTypes.CUSTOM_DATA, gun, tag -> tag.putBoolean(REFIT_PREVIEW_KEY, true));
            return gun;
        } catch (Throwable failure) {
            return failed("refit preview gun", failure, ItemStack.EMPTY);
        }
    }

    /**
     * Installs the attachment on the gun stack as a marked "virtual OEM" one, in the attachment's own slot, replacing
     * what is there; nothing is handed back. False, with the gun untouched, when the gun does not take it
     * ({@code IGun.allowAttachment} on this very stack), the id is unknown, {@code registries} is null, or TACZ or
     * its refit seams are missing. The caller tells the client with {@link #refitChanged}.
     * 把配件作为带标记的“虚拟原厂”配件装到这把枪上，位于配件自身的槽位，替换原有配件；不返还任何东西。这把枪不接受它（就在这个
     * 物品堆上询问 {@code IGun.allowAttachment}）、id 未知、{@code registries} 为 null、或 TACZ 及其改装接缝缺失时返回 false，
     * 枪保持不变。由调用方用 {@link #refitChanged} 通知客户端。
     */
    public static boolean installVirtual(ItemStack gun, Identifier attachmentId,
                                         RegistryWrapper.WrapperLookup registries) {
        Handles h = Handles.INSTANCE;
        Handles.Refit r = h == null ? null : h.refit;
        if (r == null || attachmentId == null || registries == null || !isGun(gun)) {
            return false;
        }
        try {
            Object slot = allowedSlot(h, gun, attachmentId);
            if (slot == null) {
                return false;
            }
            putVirtual(h, r, gun, attachmentId, registries);
            return attachmentId.equals((Identifier) r.gunAttachmentId.invoke(gun.getItem(), gun, slot));
        } catch (Throwable failure) {
            return failed("attachment install", failure, false);
        }
    }

    /**
     * The attachments on the gun stack, slot name (as in {@link Attachment#slot}) to attachment id, in TACZ's slot
     * order; an empty slot has no entry, and a built-in default attachment that is installed is listed like any
     * other. Never null; unmodifiable; empty when the stack is not a gun or TACZ or its refit seams are missing.
     * 这把枪上的配件：槽位名（同 {@link Attachment#slot}）到配件 id，按 TACZ 的槽位顺序；空槽位没有条目，已安装的内置默认配件与
     * 其他配件一样列出。不会为 null；不可修改；物品不是枪、或 TACZ 及其改装接缝缺失时为空。
     */
    public static Map<String, Identifier> attachmentsOf(ItemStack gun) {
        Handles h = Handles.INSTANCE;
        Handles.Refit r = h == null ? null : h.refit;
        if (r == null || !isGun(gun)) {
            return Map.of();
        }
        try {
            Map<String, Identifier> fitted = new LinkedHashMap<>();
            for (Object slot : r.slotType.getEnumConstants()) {
                String name = slotName(slot);
                if (name == null) {
                    continue;
                }
                Identifier id = (Identifier) r.gunAttachmentId.invoke(gun.getItem(), gun, slot);
                if (id != null && !EMPTY_ATTACHMENT_ID.equals(id)) {
                    fitted.put(name, id);
                }
            }
            return Collections.unmodifiableMap(fitted);
        } catch (Throwable failure) {
            return failed("attachment read", failure, Map.of());
        }
    }

    /**
     * Server side, after the attachments of a gun in {@code player}'s inventory changed: what TACZ's own refit
     * messages do, in their order. TACZ recomputes the holder's cached gun properties
     * ({@code AttachmentPropertyManager.postChangeEvent}), the inventory is synced, and only then TACZ's refresh
     * message is sent, which makes an open refit screen rebuild itself from the stack the client now has. The message
     * goes only to a client that listens for it.
     * 服务端，在 {@code player} 物品栏中某把枪的配件变化之后：按 TACZ 自身改装消息的顺序做同样的事。TACZ 重新计算持枪者缓存的
     * 枪械属性（{@code AttachmentPropertyManager.postChangeEvent}），同步物品栏，然后才发送 TACZ 的刷新消息，使打开着的改枪界面
     * 依据客户端此刻持有的物品堆重建。该消息只发给监听它的客户端。
     */
    public static void refitChanged(ServerPlayerEntity player, ItemStack gun) {
        Handles h = Handles.INSTANCE;
        Handles.Refit r = h == null ? null : h.refit;
        if (r == null || player == null || !isGun(gun)) {
            return;
        }
        try {
            r.postChange.invoke(player, gun);
        } catch (Throwable failure) {
            failed("gun property refresh", failure, null);
        }
        player.playerScreenHandler.sendContentUpdates();
        try {
            CustomPayload refresh = (CustomPayload) r.refreshScreen.invoke();
            if (ServerPlayNetworking.canSend(player, refresh.getId())) {
                ServerPlayNetworking.send(player, refresh);
            }
        } catch (Throwable failure) {
            failed("refit refresh", failure, null);
        }
    }

    /**
     * Whether the stack's item is a TACZ gun ({@code IGun}), whatever gun id it carries.
     * 该物品是否为 TACZ 枪械（{@code IGun}），不论它带着哪个枪械 id。
     */
    public static boolean isGun(ItemStack stack) {
        Handles h = Handles.INSTANCE;
        return h != null && stack != null && !stack.isEmpty() && h.gunType.isInstance(stack.getItem());
    }

    /**
     * The gun id on the stack; null when it is not a gun or carries no id (TACZ's {@code tacz:empty}). The id may be
     * one no loaded pack knows; {@link #gunOf} tells.
     * 物品上的枪械 id；不是枪或没有 id（TACZ 的 {@code tacz:empty}）时为 null。该 id 可能不属于任何已加载的枪包，
     * 由 {@link #gunOf} 判断。
     */
    public static @Nullable Identifier gunIdOf(ItemStack stack) {
        Handles h = Handles.INSTANCE;
        if (h == null || !isGun(stack)) {
            return null;
        }
        try {
            Identifier id = (Identifier) h.gunId.invoke(stack.getItem(), stack);
            return id == null || EMPTY_GUN_ID.equals(id) ? null : id;
        } catch (Throwable failure) {
            return failed("gun id", failure, null);
        }
    }

    /**
     * The catalog entry of the stack's gun; null when it is not a gun or its id is not in the index.
     * 该物品所属枪械的目录条目；不是枪或其 id 不在索引中时为 null。
     */
    public static @Nullable Gun gunOf(ItemStack stack) {
        Handles h = Handles.INSTANCE;
        Identifier id = gunIdOf(stack);
        if (h == null || id == null) {
            return null;
        }
        try {
            return describeGun(h, id, ((Optional<?>) h.findGun.invoke(id)).orElse(null));
        } catch (Throwable failure) {
            return failed("gun lookup", failure, null);
        }
    }

    /**
     * Magazine capacity with the stack's attachments; 0 when it is not a gun of the index.
     * 计入物品上配件后的弹匣容量；不是索引中的枪时为 0。
     */
    public static int magazineOf(ItemStack gunStack) {
        Handles h = Handles.INSTANCE;
        Identifier id = gunIdOf(gunStack);
        if (h == null || id == null) {
            return 0;
        }
        try {
            Object data = gunData(h, id);
            return data == null ? 0 : (int) h.magazine.invoke(gunStack, data);
        } catch (Throwable failure) {
            return failed("magazine size", failure, 0);
        }
    }

    /**
     * Full magazine (plus the barrel round unless open bolt) and exactly {@code reserve} rounds of dummy ammo on the
     * stack. Dummy ammo is TACZ's reserve carried by the gun itself: once the stack has it, even at 0, reloads draw
     * from it and never from ammo items, and unloading returns rounds to it. No cap ({@code MaxDummyAmmo}) is set.
     * Does nothing to a stack that is not a gun of the index, and nothing to a refit preview gun, which stays empty.
     * 装满弹匣（非开膛待击时外加膛内一发），并让物品上恰好有 {@code reserve} 发虚拟备弹。虚拟备弹是 TACZ 由枪自身携带的备弹：
     * 物品一旦带有它（即使为 0），换弹就只从它扣除、不再消耗弹药物品，退弹也会退回其中。不设置上限（{@code MaxDummyAmmo}）。
     * 对不是索引中枪械的物品不做任何事；对改装预览枪也不做任何事，它始终是空枪。
     */
    public static void refill(ItemStack gunStack, int reserve) {
        Handles h = Handles.INSTANCE;
        Identifier id = gunIdOf(gunStack);
        if (h == null || id == null || isRefitPreview(gunStack)) {
            return;
        }
        try {
            Object data = gunData(h, id);
            if (data == null) {
                return;
            }
            h.gunSetAmmo.invoke(gunStack.getItem(), gunStack, (int) h.magazine.invoke(gunStack, data));
            h.gunSetBarrel.invoke(gunStack.getItem(), gunStack, !isOpenBolt(h, data));
            h.gunSetReserve.invoke(gunStack.getItem(), gunStack, Math.max(0, reserve));
        } catch (Throwable failure) {
            failed("refill", failure, null);
        }
    }

    private static @Nullable Gun describeGun(Handles h, Identifier id, @Nullable Object index) throws Throwable {
        Object data = index == null ? null : h.indexData.invoke(index);
        if (data == null) {
            return null;
        }
        Identifier ammoId = (Identifier) h.dataAmmoId.invoke(data);
        if (ammoId == null) {
            return null;
        }
        String type = (String) h.indexType.invoke(index);
        Object bullet = h.dataBullet.invoke(data);
        Object explosion = bullet == null ? null : h.bulletExplosion.invoke(bullet);
        boolean explosive = explosion != null && (boolean) h.explosionExplodes.invoke(explosion);
        return new Gun(id, type == null ? "" : type, ammoId, (int) h.dataAmmoAmount.invoke(data),
                isOpenBolt(h, data), explosive);
    }

    /** The gun's data from the index, null when unknown. / 索引中的枪械数据，未知时为 null。 */
    private static @Nullable Object gunData(Handles h, Identifier gunId) throws Throwable {
        Object index = ((Optional<?>) h.findGun.invoke(gunId)).orElse(null);
        return index == null ? null : h.indexData.invoke(index);
    }

    private static boolean isOpenBolt(Handles h, Object gunData) throws Throwable {
        return h.dataBolt.invoke(gunData) instanceof Enum<?> bolt && OPEN_BOLT.equals(bolt.name());
    }

    /** The slot's name, null for no slot. / 槽位名称，没有槽位时为 null。 */
    private static @Nullable String slotName(@Nullable Object attachmentType) {
        return attachmentType instanceof Enum<?> slot && !NO_SLOT.equals(slot.name()) ? slot.name() : null;
    }

    /**
     * A gun stack with nothing but its id, to ask TACZ's checks on. EMPTY when the id is unknown.
     * 只带 id 的枪械物品，用来向 TACZ 询问检查。id 未知时为 EMPTY。
     */
    private static ItemStack bareGun(Handles h, Identifier gunId) throws Throwable {
        Object builder = h.gunBuilder.invoke();
        h.gunBuilderId.invoke(builder, gunId);
        // No attachment is put, so the builder never touches the registries. / 没有放入配件，构建器不会用到注册表。
        ItemStack gun = (ItemStack) h.gunBuilderBuild.invoke(builder, (RegistryWrapper.WrapperLookup) null);
        return gun == null ? ItemStack.EMPTY : gun;
    }

    private static ItemStack buildAttachment(Handles h, Identifier attachmentId) throws Throwable {
        Object builder = h.attachmentBuilder.invoke();
        h.attachmentBuilderId.invoke(builder, attachmentId);
        ItemStack attachment = (ItemStack) h.attachmentBuilderBuild.invoke(builder);
        return attachment == null ? ItemStack.EMPTY : attachment;
    }

    /**
     * The attachment's {@code AttachmentType} when the gun takes it, else null.
     * 这把枪接受该配件时返回它的 {@code AttachmentType}，否则为 null。
     */
    private static @Nullable Object allowedSlot(Handles h, ItemStack gun, Identifier attachmentId) throws Throwable {
        Object index = ((Optional<?>) h.findAttachment.invoke(attachmentId)).orElse(null);
        Object slot = index == null ? null : h.attachmentSlot.invoke(index);
        if (slotName(slot) == null || !h.gunType.isInstance(gun.getItem())
                || !(boolean) h.gunAllowsSlot.invoke(gun.getItem(), gun, slot)) {
            return null;
        }
        ItemStack attachment = buildAttachment(h, attachmentId);
        return !attachment.isEmpty() && (boolean) h.gunAllows.invoke(gun.getItem(), gun, attachment) ? slot : null;
    }

    /**
     * Installs a marked "virtual OEM" stack of the attachment; TACZ itself skips one the gun does not allow.
     * 安装该配件的带标记“虚拟原厂”物品堆；这把枪不允许的配件由 TACZ 自己跳过。
     */
    private static void putVirtual(Handles h, Handles.Refit r, ItemStack gun, Identifier attachmentId,
                                   RegistryWrapper.WrapperLookup registries) throws Throwable {
        ItemStack attachment = buildAttachment(h, attachmentId);
        r.markVirtual.invoke(attachment);
        r.gunInstall.invoke(gun.getItem(), registries, gun, attachment);
    }

    private static <T> T failed(String operation, Throwable failure, T fallback) {
        if (WARNED.add(operation)) {
            SparkDLC.LOGGER.warn("TACZ {} failed; answering as if TACZ were absent", operation, failure);
        }
        return fallback;
    }

    /**
     * Every TACZ seam, resolved when this class is first touched. Handles keep TACZ's own types and are called with
     * {@code invoke}, which casts the untyped arguments.
     * 全部 TACZ 接缝，在首次触及本类时解析。句柄保留 TACZ 自身的类型，以 {@code invoke} 调用，由它转换无类型的参数。
     */
    private static final class Handles {
        static final @Nullable Handles INSTANCE = resolve();

        // IGun: the item of every gun stack. / IGun：所有枪械物品的 Item。
        final Class<?> gunType;

        final MethodHandle allGuns;
        final MethodHandle allAttachments;
        final MethodHandle findGun;
        final MethodHandle findAttachment;

        final MethodHandle indexType;
        final MethodHandle indexData;
        final MethodHandle dataAmmoId;
        final MethodHandle dataAmmoAmount;
        final MethodHandle dataBolt;
        final MethodHandle dataBullet;
        final MethodHandle dataFireModes;
        final MethodHandle bulletExplosion;
        final MethodHandle explosionExplodes;

        final MethodHandle attachmentSlot;
        final MethodHandle attachmentData;
        final MethodHandle attachmentPojo;
        final MethodHandle dataModifiers;
        final MethodHandle pojoHidden;

        final MethodHandle gunBuilder;
        final MethodHandle gunBuilderId;
        final MethodHandle gunBuilderAmmo;
        final MethodHandle gunBuilderFireMode;
        final MethodHandle gunBuilderBarrel;
        final MethodHandle gunBuilderAttachment;
        final MethodHandle gunBuilderDefaults;
        final MethodHandle gunBuilderBuild;
        final MethodHandle attachmentBuilder;
        final MethodHandle attachmentBuilderId;
        final MethodHandle attachmentBuilderBuild;

        final MethodHandle gunId;
        final MethodHandle gunSetAmmo;
        final MethodHandle gunSetBarrel;
        final MethodHandle gunSetReserve;
        final MethodHandle gunSetLock;
        final MethodHandle gunAllows;
        final MethodHandle gunAllowsSlot;

        final MethodHandle magazine;
        // A gun's built-in default attachments; a helper outside TACZ's api package, so its absence only costs them.
        // 枪械的内置默认配件；这个辅助类不在 TACZ 的 api 包内，缺失时只是少了这些配件。
        final @Nullable MethodHandle defaultAttachments;
        // The seams of the refit; null when one of them is missing, which only costs the refit.
        // 改装用的接缝；缺少其中任何一个时为 null，代价只是无法改装。
        final @Nullable Refit refit;

        private Handles() throws ReflectiveOperationException {
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            Class<?> api = type("com.tacz.guns.api.TimelessAPI");
            Class<?> gunIndex = type("com.tacz.guns.resource.index.CommonGunIndex");
            Class<?> gunData = type("com.tacz.guns.resource.pojo.data.gun.GunData");
            Class<?> bolt = type("com.tacz.guns.resource.pojo.data.gun.Bolt");
            Class<?> bulletData = type("com.tacz.guns.resource.pojo.data.gun.BulletData");
            Class<?> explosionData = type("com.tacz.guns.resource.pojo.data.gun.ExplosionData");
            Class<?> attachmentIndex = type("com.tacz.guns.resource.index.CommonAttachmentIndex");
            Class<?> attachmentData = type("com.tacz.guns.resource.pojo.data.attachment.AttachmentData");
            Class<?> attachmentPojo = type("com.tacz.guns.resource.pojo.AttachmentIndexPOJO");
            Class<?> attachmentType = type("com.tacz.guns.api.item.attachment.AttachmentType");
            Class<?> fireMode = type("com.tacz.guns.api.item.gun.FireMode");
            Class<?> gunBuilder = type("com.tacz.guns.api.item.builder.GunItemBuilder");
            Class<?> attachmentBuilder = type("com.tacz.guns.api.item.builder.AttachmentItemBuilder");
            Class<?> gun = type("com.tacz.guns.api.item.IGun");
            Class<?> attachmentDataUtils = type("com.tacz.guns.util.AttachmentDataUtils");

            this.gunType = gun;

            this.allGuns = lookup.findStatic(api, "getAllCommonGunIndex", MethodType.methodType(Set.class));
            this.allAttachments = lookup.findStatic(api, "getAllCommonAttachmentIndex",
                    MethodType.methodType(Set.class));
            this.findGun = lookup.findStatic(api, "getCommonGunIndex",
                    MethodType.methodType(Optional.class, Identifier.class));
            this.findAttachment = lookup.findStatic(api, "getCommonAttachmentIndex",
                    MethodType.methodType(Optional.class, Identifier.class));

            this.indexType = lookup.findVirtual(gunIndex, "getType", MethodType.methodType(String.class));
            this.indexData = lookup.findVirtual(gunIndex, "getGunData", MethodType.methodType(gunData));
            this.dataAmmoId = lookup.findVirtual(gunData, "getAmmoId", MethodType.methodType(Identifier.class));
            this.dataAmmoAmount = lookup.findVirtual(gunData, "getAmmoAmount", MethodType.methodType(int.class));
            this.dataBolt = lookup.findVirtual(gunData, "getBolt", MethodType.methodType(bolt));
            this.dataBullet = lookup.findVirtual(gunData, "getBulletData", MethodType.methodType(bulletData));
            this.dataFireModes = lookup.findVirtual(gunData, "getFireModeSet", MethodType.methodType(List.class));
            this.bulletExplosion = lookup.findVirtual(bulletData, "getExplosionData",
                    MethodType.methodType(explosionData));
            this.explosionExplodes = lookup.findVirtual(explosionData, "isExplode",
                    MethodType.methodType(boolean.class));

            this.attachmentSlot = lookup.findVirtual(attachmentIndex, "getType",
                    MethodType.methodType(attachmentType));
            this.attachmentData = lookup.findVirtual(attachmentIndex, "getData",
                    MethodType.methodType(attachmentData));
            this.attachmentPojo = lookup.findVirtual(attachmentIndex, "getPojo",
                    MethodType.methodType(attachmentPojo));
            this.dataModifiers = lookup.findVirtual(attachmentData, "getModifier", MethodType.methodType(Map.class));
            this.pojoHidden = lookup.findVirtual(attachmentPojo, "isHidden", MethodType.methodType(boolean.class));

            this.gunBuilder = lookup.findStatic(gunBuilder, "create", MethodType.methodType(gunBuilder));
            this.gunBuilderId = lookup.findVirtual(gunBuilder, "setId",
                    MethodType.methodType(gunBuilder, Identifier.class));
            this.gunBuilderAmmo = lookup.findVirtual(gunBuilder, "setAmmoCount",
                    MethodType.methodType(gunBuilder, int.class));
            this.gunBuilderFireMode = lookup.findVirtual(gunBuilder, "setFireMode",
                    MethodType.methodType(gunBuilder, fireMode));
            this.gunBuilderBarrel = lookup.findVirtual(gunBuilder, "setAmmoInBarrel",
                    MethodType.methodType(gunBuilder, boolean.class));
            this.gunBuilderAttachment = lookup.findVirtual(gunBuilder, "putAttachment",
                    MethodType.methodType(gunBuilder, attachmentType, Identifier.class));
            this.gunBuilderDefaults = lookup.findVirtual(gunBuilder, "putAllVirtualAttachment",
                    MethodType.methodType(gunBuilder, EnumMap.class));
            this.gunBuilderBuild = lookup.findVirtual(gunBuilder, "build",
                    MethodType.methodType(ItemStack.class, RegistryWrapper.WrapperLookup.class));
            this.attachmentBuilder = lookup.findStatic(attachmentBuilder, "create",
                    MethodType.methodType(attachmentBuilder));
            this.attachmentBuilderId = lookup.findVirtual(attachmentBuilder, "setId",
                    MethodType.methodType(attachmentBuilder, Identifier.class));
            this.attachmentBuilderBuild = lookup.findVirtual(attachmentBuilder, "build",
                    MethodType.methodType(ItemStack.class));

            this.gunId = lookup.findVirtual(gun, "getGunId", MethodType.methodType(Identifier.class, ItemStack.class));
            this.gunSetAmmo = lookup.findVirtual(gun, "setCurrentAmmoCount",
                    MethodType.methodType(void.class, ItemStack.class, int.class));
            this.gunSetBarrel = lookup.findVirtual(gun, "setBulletInBarrel",
                    MethodType.methodType(void.class, ItemStack.class, boolean.class));
            this.gunSetReserve = lookup.findVirtual(gun, "setDummyAmmoAmount",
                    MethodType.methodType(void.class, ItemStack.class, int.class));
            this.gunSetLock = lookup.findVirtual(gun, "setAttachmentLock",
                    MethodType.methodType(void.class, ItemStack.class, boolean.class));
            this.gunAllows = lookup.findVirtual(gun, "allowAttachment",
                    MethodType.methodType(boolean.class, ItemStack.class, ItemStack.class));
            this.gunAllowsSlot = lookup.findVirtual(gun, "allowAttachmentType",
                    MethodType.methodType(boolean.class, ItemStack.class, attachmentType));

            this.magazine = lookup.findStatic(attachmentDataUtils, "getAmmoCountWithAttachment",
                    MethodType.methodType(int.class, ItemStack.class, gunData));

            MethodHandle defaults = null;
            try {
                defaults = lookup.findStatic(type("com.tacz.guns.util.DefaultGunAttachments"), "defaults",
                        MethodType.methodType(EnumMap.class, Identifier.class));
            } catch (ReflectiveOperationException | LinkageError failure) {
                SparkDLC.LOGGER.warn("TACZ default gun attachments not found; guns are built without their "
                        + "built-in default attachments", failure);
            }
            this.defaultAttachments = defaults;

            Refit refit = null;
            try {
                refit = new Refit(lookup, gun, attachmentType);
            } catch (ReflectiveOperationException | LinkageError failure) {
                SparkDLC.LOGGER.warn("TACZ refit seams not found; guns cannot be refitted in TACZ's refit screen",
                        failure);
            }
            this.refit = refit;
        }

        private static @Nullable Handles resolve() {
            // Nothing may escape a static initialiser: the class would be unusable for good.
            // 静态初始化不能漏出任何异常，否则这个类将永久不可用。
            try {
                return FabricLoader.getInstance().isModLoaded(MOD_ID) ? new Handles() : null;
            } catch (Throwable failure) {
                SparkDLC.LOGGER.warn("TACZ gun seams not found; TACZ guns are treated as absent", failure);
                return null;
            }
        }

        // Not initialised here: finding a handle needs the class, not its static state.
        // 这里不做初始化：查找句柄只需要类本身，不需要它的静态状态。
        private static Class<?> type(String name) throws ClassNotFoundException {
            return Class.forName(name, false, TaczGuns.class.getClassLoader());
        }

        /**
         * What refitting a gun in TACZ's own refit screen needs beyond the handles above. Three of the classes are
         * outside TACZ's api package, so the group resolves on its own.
         * 在 TACZ 自己的改枪界面中改装枪械时，除上面的句柄之外还需要的接缝。其中三个类不在 TACZ 的 api 包内，因此这一组单独解析。
         */
        private static final class Refit {
            // AttachmentType, an enum: its constants are every slot, and NONE. / AttachmentType 枚举：其常量即全部槽位，外加 NONE。
            final Class<?> slotType;
            final MethodHandle gunInstall;
            final MethodHandle gunAttachmentId;
            final MethodHandle markVirtual;
            final MethodHandle postChange;
            // Getter of ServerMessageRefreshRefitScreen.INSTANCE, a vanilla custom payload.
            // ServerMessageRefreshRefitScreen.INSTANCE 的取值句柄，它是一个原版自定义载荷。
            final MethodHandle refreshScreen;

            Refit(MethodHandles.Lookup lookup, Class<?> gun, Class<?> attachmentType)
                    throws ReflectiveOperationException {
                Class<?> virtualOem = type("com.tacz.guns.util.VirtualOemAttachment");
                Class<?> propertyManager = type("com.tacz.guns.resource.modifier.AttachmentPropertyManager");
                Class<?> refresh = type("com.tacz.guns.network.message.ServerMessageRefreshRefitScreen");
                if (!attachmentType.isEnum() || !CustomPayload.class.isAssignableFrom(refresh)) {
                    throw new ClassNotFoundException("TACZ's attachment types or refresh message changed shape");
                }

                this.slotType = attachmentType;
                this.gunInstall = lookup.findVirtual(gun, "installAttachment", MethodType.methodType(void.class,
                        RegistryWrapper.WrapperLookup.class, ItemStack.class, ItemStack.class));
                this.gunAttachmentId = lookup.findVirtual(gun, "getAttachmentId",
                        MethodType.methodType(Identifier.class, ItemStack.class, attachmentType));
                this.markVirtual = lookup.findStatic(virtualOem, "mark",
                        MethodType.methodType(void.class, ItemStack.class));
                this.postChange = lookup.findStatic(propertyManager, "postChangeEvent",
                        MethodType.methodType(void.class, LivingEntity.class, ItemStack.class));
                this.refreshScreen = lookup.findStaticGetter(refresh, "INSTANCE", refresh);
            }
        }
    }
}
