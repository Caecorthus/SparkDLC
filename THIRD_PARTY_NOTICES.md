# Third-Party Notices

## NoellesRoles Saint bell

`src/main/resources/assets/sparkdlc/sounds/ambient/saint_bell.ogg` is redistributed from
[Caecorthus/NoellesRoles](https://github.com/Caecorthus/NoellesRoles) commit
`45934af010561e22251cbfcfbc022f87ad581a36`.

The upstream repository licenses this work under LGPL-3.0-or-later. A copy of that license is
included at `licenses/NoellesRoles-LGPL-3.0-or-later.txt`.

## NoellesRoles Hunter and Orthopedist

The Hunter and Orthopedist role implementations, item and effect artwork, and placed-trap model
were copied or adapted from
[Caecorthus/NoellesRoles](https://github.com/Caecorthus/NoellesRoles) commit
`45934af010561e22251cbfcfbc022f87ad581a36`.

The adapted implementation is primarily under:

- `src/main/java/dev/caecorthus/sparkdlc/role/killer/hunter/`
- `src/main/java/dev/caecorthus/sparkdlc/role/civilian/orthopedist/`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/hunter/`
- `src/client/java/dev/caecorthus/sparkdlc/client/hooks/HunterTrapClientHooks.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/render/entity/HunterTrapEntityRenderer.java`

Copied or namespace-adapted assets include the Hunter trap, double-barrel shotgun, shell, Fracture,
and Bone Setting models, textures, and icons under `src/main/resources/assets/sparkdlc/`.

SparkWitch's 2026-07-14 modifications use `sparkwitch` identifiers, integrate Wathe's native role,
shop, death, replay, and component contracts, pair random Hunter assignment with one Orthopedist,
and apply the project-specific balance and visibility rules documented by SparkWitch.

The upstream repository licenses this work under LGPL-3.0-or-later. A copy of that license is
included at `licenses/NoellesRoles-LGPL-3.0-or-later.txt`.

## StarRailExpress Ninja

The Ninja role mechanics, shop/loadout design, weapon implementation, and item models were
adapted or copied from
[catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at commit
`220d03ede335fc7971fcffbc302bc68bb91b0209`, credited upstream to the Catmoon Train Team
and commit author `wifi-left`.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/role/killer/ninja/`, primarily from
  `src/main/java/org/agmas/noellesroles/game/roles/killer/ninja/NinjaPlayerComponent.java`,
  `src/main/java/org/agmas/noellesroles/init/RoleInitialItems.java`, and
  `src/main/java/org/agmas/noellesroles/init/RoleShopHandler.java`
- `src/main/java/dev/caecorthus/sparkdlc/item/ninja/NinjaKnifeItem.java`, from
  `src/main/java/org/agmas/noellesroles/content/item/NinjaKnifeItem.java`
- `src/main/java/dev/caecorthus/sparkdlc/item/ninja/NinjaShurikenItem.java`, from
  `src/main/java/org/agmas/noellesroles/content/item/NinjaShurikenItem.java`
- `src/main/java/dev/caecorthus/sparkdlc/entity/NinjaShurikenEntity.java`, from
  `src/main/java/org/agmas/noellesroles/content/entity/ThrowingKnifeEntity.java`

The following files are copied item models with namespace-only changes:

- `src/main/resources/assets/sparkdlc/models/item/ninja_knife.json`
- `src/main/resources/assets/sparkdlc/models/item/ninja_shuriken.json`

On 2026-09-25, SparkWitch replaced the upstream `ninja_knife.png` and `ninja_shuriken.png` item
textures with new 16x16 artwork. The upstream item textures are no longer included in SparkWitch
builds from that change onward.

SparkWitch's 2026-07-14 modifications port the code to Minecraft 1.21.1 Yarn/Fabric APIs,
replace the upstream custom throw packet with server-authoritative vanilla item release,
integrate Wathe's kill/replay event pipeline, use SparkWitch identifiers, and render the
projectile from the shuriken item model instead of the generic throwing-knife texture.

The upstream README and root license declare GPL-3.0-only, while its Fabric metadata says
LGPL-3.0. This distribution follows the stricter GPL-3.0-only declaration. The upstream-derived
portion remains covered by GPL-3.0-only; SparkWitch's AGPL-3.0-only work is combined with it under
GPLv3 section 13. A verbatim copy of the upstream license is included at
`licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress Magic Apprentice

The Apprentice Wand's spells, charge and mana rules and its item texture and model were adapted or
copied from [catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at
commit `9912b45c7dd76bc62b0a7f3bda3f95d993d2e484`, credited upstream to the Catmoon Train Team.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/item/apprenticewand/`, primarily from
  `src/main/java/org/agmas/noellesroles/content/item/ApprenticeWandItem.java`,
  `src/main/java/org/agmas/noellesroles/role_data/vigilante/MagicApprenticeRoleData.java`, and
  `src/main/java/org/agmas/noellesroles/game/roles/vigilante/magic_apprentice/MagicApprenticeRole.java`

The following files are copied unchanged:

- `src/main/resources/assets/sparkdlc/textures/item/apprentice_wand.png`, from
  `src/main/resources/assets/noellesroles/textures/item/apprentice_wand.png`
- `src/client/resources/assets/sparkdlc/textures/gui/sprites/hud/mana_potion_icon.png` (the mana bar's icon), from
  `src/main/resources/assets/noellesroles/textures/gui/sprites/stamina/mana_potion_icon.png`

The following file is a copied item model with the namespace changed:

- `src/main/resources/assets/sparkdlc/models/item/apprentice_wand.json`, from
  `src/main/resources/assets/noellesroles/models/item/apprentice_wand.json`

SparkDLC's 2026-12-08 modifications port the code to Minecraft 1.21.1 Yarn/Fabric APIs, keep the
wand's mana, unlocked spells and selection on the item stack instead of the role's player data (so
the wand works for whoever holds it), route the Fireball and Fire field kills through SparkDLC's
attack protocol, pick ray targets against lag-compensated hitboxes, use Wathe's poison and replay
pipelines, and use SparkDLC identifiers.

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion remains
covered by GPL-3.0-only; SparkDLC's AGPL-3.0-only work is combined with it under GPLv3 section 13.
A verbatim copy of the upstream license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress Maid Sakuya items

The Throwing Knife and 十四夜 (Shisiye), with their item textures, the knife's item models and the thrown
knife's texture, were adapted or copied from [catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress)
at commit `398b503c46e278a11b310343c47264121cebacea`, credited upstream to the Catmoon Train Team.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/item/throwingknife/ThrowingKnifeItem.java`, from
  `src/main/java/org/agmas/noellesroles/content/item/ThrowingKnife.java`
- `src/main/java/dev/caecorthus/sparkdlc/item/throwingknife/ThrowingKnifeRules.java` and
  `src/main/java/dev/caecorthus/sparkdlc/item/throwingknife/ThrowingKnifeThrows.java`, from
  `src/main/java/org/agmas/noellesroles/content/item/ThrowingKnife.java` and the `TryThrowItemPacket`
  receiver in `src/main/java/org/agmas/noellesroles/init/ModPacketsReciever.java`
- `src/main/java/dev/caecorthus/sparkdlc/entity/ThrowingKnifeEntity.java`, from
  `src/main/java/org/agmas/noellesroles/content/entity/ThrowingKnifeEntity.java`
- `src/main/java/dev/caecorthus/sparkdlc/item/shisiye/ShisiyeItem.java`, from
  `src/main/java/org/agmas/noellesroles/content/item/ShisiyeItem.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/render/entity/ThrowingKnifeEntityRenderer.java`, from
  `src/main/java/org/agmas/noellesroles/client/renderer/ThrowingKnifeRenderer.java`

The following files are copied unchanged:

- `src/main/resources/assets/sparkdlc/textures/item/throwing_knife.png` (the plain knife),
  `src/main/resources/assets/sparkdlc/textures/item/throwing_knife_sakuya.png` (the Maid Sakuya's look, custom
  model data 1) and `src/main/resources/assets/sparkdlc/textures/entity/throwing_knife.png` (the knife in flight),
  from the files of the same names in `src/main/resources/assets/noellesroles/textures/item/` and
  `src/main/resources/assets/noellesroles/textures/entity/`
- `src/main/resources/assets/sparkdlc/textures/item/shisiye.png`, from
  `src/main/resources/assets/noellesroles/textures/item/shisiye.png`

The following files are copied item models with the namespace changed:

- `src/main/resources/assets/sparkdlc/models/item/throwing_knife.json` and `throwing_knife_sakuya.json`, from the
  files of the same names in `src/main/resources/assets/noellesroles/models/item/`

SparkDLC's 2026-12-08 modifications port the code to Minecraft 1.21.1 Yarn/Fabric APIs, make both items
work for whoever holds them, throw the knife on the vanilla drop action instead of a custom packet, route
the knife's hit through SparkDLC's attack protocol (an outright kill in classic mode, part damage in
health mode), give the knife the ninja shuriken's Seeker, Magician, Raven Form and Vendetta seams, and
use SparkDLC identifiers.

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion remains
covered by GPL-3.0-only; SparkDLC's AGPL-3.0-only work is combined with it under GPLv3 section 13.
A verbatim copy of the upstream license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress area grenades

The Slime Grenade (粘液弹) and the Incendiary Grenade (燃烧弹), with their item textures and item models, were
adapted or copied from [catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress)
at commit `018097da624ab5f1e1f5511d259eb7cdb501aacd`, credited upstream to the Catmoon Train Team.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/item/areagrenade/AreaGrenadeItem.java`, from
  `src/main/java/org/agmas/noellesroles/content/item/SlimeGrenadeItem.java` and
  `src/main/java/org/agmas/noellesroles/content/item/IncendiaryGrenadeItem.java`
- `src/main/java/dev/caecorthus/sparkdlc/item/areagrenade/AreaGrenadeEntity.java`, from
  `src/main/java/org/agmas/noellesroles/content/entity/SlimeGrenadeEntity.java` and
  `src/main/java/org/agmas/noellesroles/content/entity/IncendiaryGrenadeEntity.java`
- `src/main/java/dev/caecorthus/sparkdlc/item/areagrenade/AreaGrenadeAreas.java`,
  `src/main/java/dev/caecorthus/sparkdlc/item/areagrenade/AreaGrenadeEffects.java`,
  `src/main/java/dev/caecorthus/sparkdlc/item/areagrenade/AreaGrenadeKind.java` and
  `src/main/java/dev/caecorthus/sparkdlc/item/areagrenade/AreaGrenadeRules.java`, from
  `src/main/java/org/agmas/noellesroles/content/entity/ServerGrenadeAreaManager.java` and the files above

The following files are copied unchanged:

- `src/main/resources/assets/sparkdlc/textures/item/slime_grenade.png`, from
  `src/main/resources/assets/noellesroles/textures/item/slime_grenade.png`
- `src/main/resources/assets/sparkdlc/textures/item/incendiary_grenade.png`, from
  `src/main/resources/assets/noellesroles/textures/item/incendiary_grenade.png`

The following files are copied item models with the namespace changed:

- `src/main/resources/assets/sparkdlc/models/item/slime_grenade.json`, from
  `src/main/resources/assets/noellesroles/models/item/slime_grenade.json`
- `src/main/resources/assets/sparkdlc/models/item/incendiary_grenade.json`, from
  `src/main/resources/assets/noellesroles/models/item/incendiary_grenade.json`

SparkDLC's 2026-12-08 modifications port the code to Minecraft 1.21.1 Yarn/Fabric APIs, make both items
work for whoever holds them, ask SparkDLC's faction core about every player an area would touch instead of
a role check, never touch the thrower with his own area, route the incendiary's burn through SparkDLC's
attack protocol (a kill after 2 s in classic mode, whole-body burns in health mode), replace the jump
effect with a `generic.jump_strength` modifier, pause the areas while the world's ticks are frozen, and
use SparkDLC identifiers.

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion remains
covered by GPL-3.0-only; SparkDLC's AGPL-3.0-only work is combined with it under GPLv3 section 13.
A verbatim copy of the upstream license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress Maid Sakuya

The Maid Sakuya role (its numbers, starter revolver, starting coins, shop rows, time-stop skill and cooldown line)
was adapted from [catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at commit
`398b503c46e278a11b310343c47264121cebacea`, credited upstream to the Catmoon Train Team.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/role/civilian/maidsakuya/`, primarily from
  `src/main/java/org/agmas/noellesroles/role/touhou/THRedHouseRoles.java`,
  `src/main/java/org/agmas/noellesroles/init/ModRolesInitialEventRegister.java`,
  `src/main/java/org/agmas/noellesroles/init/RoleInitialItems.java`, and
  `src/main/java/org/agmas/noellesroles/init/RoleShopHandler.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/civilian/maidsakuya/`, primarily from
  `src/main/java/org/agmas/noellesroles/client/hud/CommonClientHudRenderer.java`

SparkDLC's 2026-12-08 modifications port the code to Minecraft 1.21.1 Yarn/Fabric APIs, draw the role through the
shared Vigilante slots, sell the shop items at the owner's prices (Throwing Knife 150, 十四夜 250), keep the
cooldown in a SparkDLC component behind the mod's forced-cooldown machinery, call the time stop through SparkDLC's
own `timestop.api.TimeStops` contract, and use SparkDLC identifiers.

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion remains
covered by GPL-3.0-only; SparkDLC's AGPL-3.0-only work is combined with it under GPLv3 section 13.
A verbatim copy of the upstream license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress Rival Blades

The Rival Blades role (对立双刃: the duel of two rivals, its numbers, the longblade's combo, block, blade clash,
dodge and heavy strike, the shields, the time unlocks, the combat item grants, the out-of-combat drain, 「角争」 and
the winner's faction choice) and the Rival Longblade were adapted from
[catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at commit
`018097da624ab5f1e1f5511d259eb7cdb501aacd`, credited upstream to the Catmoon Train Team.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/role/neutral/rivalblades/`, primarily from
  `src/main/java/org/agmas/noellesroles/game/roles/neutral/rival_blades/` and
  `src/main/java/org/agmas/noellesroles/role_data/neutral/RivalBladesRoleData.java`
- `src/main/java/dev/caecorthus/sparkdlc/item/rivallongblade/`, from
  `src/main/java/org/agmas/noellesroles/content/item/RivalLongbladeItem.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/neutral/rivalblades/` and
  `src/client/java/dev/caecorthus/sparkdlc/client/mixin/role/neutral/rivalblades/` (outlines, cloak, HUD, intro
  camera path, combat and victory effects, faction screen, duel music), from
  `src/main/java/org/agmas/noellesroles/game/roles/neutral/rival_blades/client/`,
  `src/main/java/org/agmas/noellesroles/game/roles/neutral/rival_blades/RivalBladeFx.java` and
  `src/main/java/org/agmas/noellesroles/mixin/client/rival_blades/` (cape and camera shake)

The following files are copied unchanged:

- `src/main/resources/assets/sparkdlc/textures/item/rival_longblade.png`, from
  `src/main/resources/assets/noellesroles/textures/item/rival_longblade.png`
- `src/main/resources/assets/sparkdlc/sounds/rival_blades/sword_parry_1.ogg` and `sword_parry_2.ogg`, from
  `src/main/resources/assets/noellesroles/sounds/sword_parry_1.ogg` and `sword_parry_2.ogg`

The following file is a copied item model with the namespace changed:

- `src/main/resources/assets/sparkdlc/models/item/rival_longblade.json`, from
  `src/main/resources/assets/noellesroles/models/item/rival_longblade.json`

SparkDLC's 2026-12-08 modifications port the code to Minecraft 1.21.1 Yarn/Fabric APIs, hold the duel on the train
instead of in a generated arena, keep the duellists' health in SparkDLC's body-part pool instead of a virtual health
bar, make the Rival Longblade work for whoever holds it (its duel moves land only between the two duellists of a
pair), and use SparkDLC identifiers.

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion remains
covered by GPL-3.0-only; SparkDLC's AGPL-3.0-only work is combined with it under GPLv3 section 13.
A verbatim copy of the upstream license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress Lone Walker and Refugee

The Lone Walker (孤行者, StarRailExpress's 亡命徒 `loose_end`), the Refugee trait (难民), the Lone Walker Moment with its
rewind, and the Outlaw Knife and Outlaw Gun were adapted from
[catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at commit
`2c262c2f1a9eb2c005eb5dba39afe5b9c9fd5944`, credited upstream to the Catmoon Train Team; contributed to SparkDLC in
PR #53.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/role/neutral/lonewalker/RefugeeComponent.java`,
  `LoneWalkerMomentManager.java`, `LoneWalkerMomentRules.java` and `LoneWalkerMomentInterrupts.java`, from
  `src/main/java/pro/fazeclan/river/stupid_express/modifier/refugee/cca/RefugeeComponent.java` and
  `src/main/java/org/agmas/noellesroles/game/moment/MomentManager.java`
- `src/main/java/dev/caecorthus/sparkdlc/role/neutral/lonewalker/PlayerStatsBeforeRefugee.java`, from
  `src/main/java/pro/fazeclan/river/stupid_express/modifier/refugee/cca/PlayerStatsBeforeRefugee.java`
- `src/main/java/dev/caecorthus/sparkdlc/role/neutral/lonewalker/RefugeeDesperadoFx.java`, from
  `src/main/java/org/agmas/noellesroles/game/modifier/refugee/RefugeeDesperadoFx.java`
- `src/main/java/dev/caecorthus/sparkdlc/role/neutral/lonewalker/LoneWalkerService.java` and `LoneWalkerRules.java`,
  from `src/main/java/io/wifi/starrailexpress/api/LooseEndRole.java` and its registration in
  `src/main/java/io/wifi/starrailexpress/api/TMMRoles.java`
- `src/main/java/dev/caecorthus/sparkdlc/role/neutral/lonewalker/OutlawKnifeItem.java` and `OutlawGunItem.java`, from
  `src/main/java/org/agmas/noellesroles/content/item/DesperadoKnifeItem.java` and
  `src/main/java/org/agmas/noellesroles/content/item/DesperadoGunItem.java`

`src/client/resources/assets/sparkdlc/textures/gui/sprites/hud/mood_flag/lone_walker.png` (the Lone Walker's mood
flag) is copied unchanged from
`src/main/resources/assets/noellesroles/textures/gui/sprites/hud/mood_loose_end.png`. The two weapons have no texture
of their own: as upstream's `desperado_knife` and `desperado_gun` models do, theirs inherit Wathe's knife and
derringer models.

SparkDLC's 2026-12-08 modifications port the code to Minecraft 1.21.1 Yarn/Fabric APIs, rename the role so it does not
clash with Wathe's Loose End, give the Refugee trait SparkDLC's hidden-civilian eligibility, make both weapons work for
whoever holds them and route their hits through SparkDLC's attack protocol, use NoellesRoles' whiskey layers as the
shield, block role skills through SparkDLC's skill gate during the Moment, rewind through SparkDLC's revival path, and
use SparkDLC identifiers.

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion remains
covered by GPL-3.0-only; SparkDLC's AGPL-3.0-only work is combined with it under GPLv3 section 13.
A verbatim copy of the upstream license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress Lone Walker Moment music

`src/main/resources/assets/sparkdlc/sounds/music/lone_walker.ogg`, the music of the Lone Walker Moment (sound event
`sparkdlc:music.lone_walker`), is StarRailExpress's 亡命徒时刻 ("Hour of the Loose End") music, copied unchanged
(SHA-256 `6151865ce497ecfdad9c2acca08be82ea73465a88f3deebd28c0a7fff38e0e0f`, about 3 min 35 s) from
`src/main/resources/assets/stupid_express/sounds/refugee_music.ogg` (sound event `stupid_express:refugee.music`) of the
StarRailExpress library mod srelib, [catmoon-train/sre-resources](https://github.com/catmoon-train/sre-resources),
credited upstream to the Catmoon Train Team.

srelib licenses its resources under the Creative Commons Attribution-NonCommercial 4.0 International license
([CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/legalcode)); this file stays under that license, and
may not be used for commercial purposes. SparkDLC is distributed free of charge.

## StarRailExpress Cat Necromancer and Cat Killer

The Cat Necromancer and Cat Killer roles (猫娘召唤师 / 猫娘杀手: the corpse revival, its shared pool and cooldown,
the Cat Killer's psycho start, death when the psycho mode ends and protection of the Necromancer, the lockpick-only
shops, the revival HUD line and the Cat Killer's psycho skin) were adapted from
[catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at commit
`eaabe9d95ea1073b6eab97c9ec0d1a0dcb25ceff`, credited upstream to the Catmoon Train Team. The revival and the pool
came into StarRailExpress from StupidExpress, which StarRailExpress incorporates.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/role/killer/catnecromancer/` and
  `src/main/java/dev/caecorthus/sparkdlc/role/killer/catkiller/`, primarily from
  `src/main/java/org/agmas/noellesroles/role/bouns/BounsRoles.java`,
  `src/main/java/pro/fazeclan/river/stupid_express/role/necromancer/RevivalSelectionHandler.java`,
  `src/main/java/pro/fazeclan/river/stupid_express/StupidEventRegister.java`, and
  `src/main/java/org/agmas/noellesroles/init/RoleShopHandler.java`
- `src/main/java/dev/caecorthus/sparkdlc/role/BodyRevival.java` (the standing up of the revived player, moved out of
  the Cat Necromancer's revival and shared with Remilia's Servant), from the same revival code
- `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/catnecromancer/`, from
  `src/main/java/org/agmas/noellesroles/client/hud/roles/NecromancerHud.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/psychoskin/` and
  `src/client/java/dev/caecorthus/sparkdlc/client/mixin/role/killer/psychoskin/` (the role psycho skin, shared with
  Remilia), from the Cat Killer's `getPsychoSkin` in
  `src/main/java/org/agmas/noellesroles/role/bouns/BounsRoles.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/music/RolePsychoMusic.java` and
  `src/client/java/dev/caecorthus/sparkdlc/client/mixin/role/killer/music/WatheClientPsychoDroneMixin.java`
  (the psycho music's playback in place of Wathe's psycho drone), from StarRailExpress's
  `NoellesrolesClientAmbientSounds`

The following file is copied unchanged:

- `src/main/resources/assets/sparkdlc/textures/entity/custom_psycho/cat_killer.png`, from
  `src/main/resources/assets/starrailexpress/textures/entity/custom_psycho/cat_killer.png`

SparkDLC's 2026-12-09 modifications port the code to Minecraft 1.21.1 Yarn/Fabric APIs, keep the revival pool and
cooldown in SparkDLC components, draw the Cat Killer's skin through Wathe's psycho skin hooks, play the Cat Killer's psycho
music as a ratatouille background ambience that replaces Wathe's psycho drone, and use SparkDLC identifiers.

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion remains
covered by GPL-3.0-only; SparkDLC's AGPL-3.0-only work is combined with it under GPLv3 section 13.
A verbatim copy of the upstream license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress Cat Killer psycho music

`src/main/resources/assets/sparkdlc/sounds/ambient/cat_killer_psycho_music.ogg`, the Cat Killer's psycho music (sound
event `sparkdlc:ambient.cat_killer_psycho_music`, an arrangement of Nyan Cat, about 37 s), is copied unchanged from
`assets/noellesroles/sounds/nyan_cat.ogg` (sound event `noellesroles:noellesroles.nyan_cat`) of the StarRailExpress
library mod srelib ([sre-lib on Modrinth](https://modrinth.com/mod/sre-lib) version 1.0.4, jar `sre-lib-1.0.3.jar`, mod
id `sre_resource`, by wifi-left, catmoon and haiman233), added at the owner's request on 2026-12-09.

srelib licenses its code under the Business Source License 1.1 and its resources under the Creative Commons
Attribution-NonCommercial 4.0 International license
([CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/legalcode)); this file stays under that license, and
may not be used for commercial purposes. No srelib code is used. A verbatim copy of srelib's license file is included
at `licenses/sre-lib-LICENSE.txt`.

## StarRailExpress Remilia, Remilia's Servant and the Devil's Sister

The roles Remilia (蕾米莉亚, StarRailExpress's 吸血鬼大小姐 `th_redhouse:remilia`), Remilia's Servant (大小姐的仆从,
`th_redhouse:remilia_blood_servant`) and the Devil's Sister (恶魔之妹, `th_redhouse:furandoru`) — the corpse's
death-cause change, the conversion of a killed player into a servant with its cooldown, the servant's lifetime, its
fear of water and light, its rule never to kill Remilia and its shop, the Devil's Sister's win, her faster crowbar,
her derringer, her clock cut with the glow, her shop and her instinct rules, the HUD lines and Remilia's psycho skin
— were adapted from [catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at commit
`eaabe9d95ea1073b6eab97c9ec0d1a0dcb25ceff`, credited upstream to the Catmoon Train Team. The characters come from the
Touhou Project by Team Shanghai Alice.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/role/killer/remilia/` and
  `src/main/java/dev/caecorthus/sparkdlc/role/killer/remiliaservant/`, primarily from
  `src/main/java/org/agmas/noellesroles/role/touhou/THRedHouseRoles.java`,
  `src/main/java/org/agmas/noellesroles/role/touhou/roles/THRemiliaRole.java`,
  `src/main/java/org/agmas/noellesroles/role/touhou/roles/THRemiliaServantRole.java`,
  `src/main/java/org/agmas/noellesroles/role_data/neutral/RemiliaBloodServantRoleData.java`, and
  `src/main/java/org/agmas/noellesroles/handler/TouhouHandlers.java`
- `src/main/java/dev/caecorthus/sparkdlc/role/BodyRevival.java` is shared with the Cat Necromancer's revival and
  listed in that section
- `src/main/java/dev/caecorthus/sparkdlc/role/neutral/furandoru/`, primarily from
  `src/main/java/org/agmas/noellesroles/role/touhou/THRedHouseRoles.java`,
  `src/main/java/org/agmas/noellesroles/role_data/innocence/GhostRoleData.java`,
  `src/main/java/org/agmas/noellesroles/CustomWinnerClass.java`,
  `src/main/java/org/agmas/noellesroles/init/RoleShopHandler.java`,
  `src/main/java/org/agmas/noellesroles/client/RoleInstinctRegister.java`,
  `src/main/java/org/agmas/noellesroles/client/utils/InstinctManager.java`, and StarRailExpress's `RoleInitialItems`
  (the starter crowbar)
- `src/main/java/dev/caecorthus/sparkdlc/item/crowbar/DestructionCrowbarItem.java` (the Devil's Sister's 10 s
  crowbar as an item of its own), from the role's crowbar cooldown in
  `src/main/java/io/wifi/starrailexpress/content/item/CrowbarItem.java`
- `src/main/java/dev/caecorthus/sparkdlc/item/gun/DestructionDerringer.java`,
  `src/client/java/dev/caecorthus/sparkdlc/client/mixin/item/gun/DestructionDerringerAimMixin.java` and
  `src/client/java/dev/caecorthus/sparkdlc/client/mixin/item/gun/DestructionDerringerCrosshairMixin.java` (the
  derringer's 20-block reach and its refill on a hit, as a marked derringer of its own), from `getGunTarget` in
  `src/main/java/io/wifi/starrailexpress/content/item/RevolverItem.java` (shared by `DerringerItem`) and the
  derringer refill in `killPlayer` in `src/main/java/io/wifi/starrailexpress/api/GameMode.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/remilia/`,
  `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/remiliaservant/`,
  `src/client/java/dev/caecorthus/sparkdlc/client/mixin/role/killer/remiliaservant/`,
  `src/client/java/dev/caecorthus/sparkdlc/client/role/neutral/furandoru/` and
  `src/client/java/dev/caecorthus/sparkdlc/client/mixin/role/neutral/furandoru/`, from
  `src/main/java/org/agmas/noellesroles/client/hud/CommonClientHudRenderer.java`,
  `src/main/java/org/agmas/noellesroles/client/TouhouInstincts.java`,
  `src/main/java/org/agmas/noellesroles/client/RoleInstinctRegister.java`,
  `src/main/java/org/agmas/noellesroles/client/utils/InstinctManager.java`, and
  `src/main/java/org/agmas/noellesroles/role/touhou/THRedHouseRoles.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/psychoskin/` and
  `src/client/java/dev/caecorthus/sparkdlc/client/mixin/role/killer/psychoskin/` (Remilia's row of the role psycho
  skin, shared with the Cat Killer), from `getPsychoSkin` in
  `src/main/java/org/agmas/noellesroles/role/touhou/roles/THRemiliaRole.java`

The following file is copied unchanged:

- `src/main/resources/assets/sparkdlc/textures/entity/custom_psycho/remilia.png`, from
  `src/main/resources/assets/starrailexpress/textures/entity/custom_psycho/remilia.png`

`src/client/resources/assets/sparkdlc/textures/gui/sprites/hud/mood_flag/furandoru.png` (the Devil's Sister's mood
flag) is copied unchanged from
`src/main/resources/assets/noellesroles/textures/gui/sprites/hud/mood_furandoru.png`.

SparkDLC's 2026-12-09 modifications port the code to Minecraft 1.21.1 Yarn/Fabric APIs, make the servant a killer
(SparkDLC has no "neutral for the killers"), drop every Patchouli clause (that role is not ported), ask the killed
player before the conversion, make the faster crowbar an item of its own, leave out the Devil's Sister's fake
revolver row (no such item exists here), keep the state in SparkDLC components, and use SparkDLC identifiers.
StarRailExpress's music for these roles is not included.

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion remains
covered by GPL-3.0-only; SparkDLC's AGPL-3.0-only work is combined with it under GPLv3 section 13.
A verbatim copy of the upstream license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress Sack Ghost

The Sack Ghost (布袋鬼, StarRailExpress's `noellesroles:ma_chen_xu`) and its eight ghost arts (诡物) — the stages
and their fear thresholds, the erosion, the sanity drain, the draw and its pool, the realm, the substitute death, the
arts' numbers and the names and parameters of the role's world effects — are being adapted from
[catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at commit
`0b90bbfdc5e942873045db1d8da532369792826f`, credited upstream to the Catmoon Train Team.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/role/killer/sackghost/SackGhostRules.java` and `GhostArt.java`, from
  `src/main/java/org/agmas/noellesroles/game/roles/killer/ma_chen_xu/SackGhostRules.java`,
  `src/main/java/org/agmas/noellesroles/game/roles/killer/ma_chen_xu/GhostArt.java`,
  `src/main/java/org/agmas/noellesroles/game/roles/killer/ma_chen_xu/SackGhostRole.java`, and
  `src/main/java/org/agmas/noellesroles/role_data/killer/MaChenXuRoleData.java`
- `src/main/java/dev/caecorthus/sparkdlc/role/killer/sackghost/SackGhostRealmService.java` (the realm: opening, bed
  search, upkeep, melee, marks and the two ends) and `SackGhostEscape.java` (the substitute death), from
  `src/main/java/org/agmas/noellesroles/role_data/killer/MaChenXuRoleData.java` and
  `src/main/java/org/agmas/noellesroles/game/roles/killer/ma_chen_xu/SackGhostActors.java`
- `src/main/java/dev/caecorthus/sparkdlc/role/killer/magician/MagicianPuppetBodySize.java` (`lyingBox`, the lying
  body's box), from `src/main/java/org/agmas/noellesroles/content/entity/PuppeteerBodyEntity.java`
- `src/main/java/dev/caecorthus/sparkdlc/role/killer/sackghost/SackGhostEffect.java` (the effect names and their
  parameters), from `src/main/java/org/agmas/noellesroles/role_data/killer/MaChenXuRoleData.java` and
  `src/main/java/org/agmas/noellesroles/client/SackGhostEffects.java`
- the world effects and the private screen feedback, in
  `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/sackghost/fx/`:
  `SackGhostWorldEffects.java` (the effect store and the geometry of the twelve effects), `SackGhostInk.java` (rings,
  shards, the ground face, mist puffs, the ghost and hand draws), `SackGhostFxRules.java` (limits, budgets, cull
  distances, lifetimes, parameter layout) and `SackGhostScreenFeedback.java` (claw marks, edge bands), from
  `src/main/java/org/agmas/noellesroles/client/SackGhostEffects.java`, `SackGhostMist.java` (`puff`, `cloud`) and
  `SackGhostRenderer.java` (`draw`); `SackGhostFxClock.java`, from `SackGhostClient.java` (`playable`, `clockRunning`,
  `visualPartial`, `visualTime`); `SackGhostModel.java` and `SackGhostHandModel.java`, from the files of the same
  names; `SackGhostSkinFigure.java` and `SackGhostEffigyLunge.java`, from `SackGhostEffigyRenderer.java`; the wave
  of the pressured view's sway (`SackGhostFxRules.shakeYaw` / `shakePitch`), from
  `src/main/java/org/agmas/noellesroles/game/roles/killer/dream/client/DreamClientHandler.java` (the tremble)
- `src/main/java/dev/caecorthus/sparkdlc/role/killer/sackghost/SackGhostService.java` (the role's ticker, the
  erosion, the stage announcements, the draw, the soul devour and the target line), `SackGhostThreat.java` (the gun
  warning) and `SackGhostLoadoutService.java` (the starting kit), from
  `src/main/java/org/agmas/noellesroles/role_data/killer/MaChenXuRoleData.java` and
  `src/main/java/org/agmas/noellesroles/mixin/roles/stalker/StalkerLeftClickKillMixin.java`
- `src/main/java/dev/caecorthus/sparkdlc/role/killer/sackghost/SackGhostShopService.java` (the lockpick-only shop),
  from `src/main/java/org/agmas/noellesroles/init/RoleShopHandler.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/sackghost/realm/SackGhostRealmFx.java`, from
  `src/main/java/org/agmas/noellesroles/client/SackGhostRealmFx.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/sackghost/realm/SackGhostRealmShader.java`, from
  `src/main/java/org/agmas/noellesroles/client/OtherworldShader.java` and
  `src/main/java/org/agmas/noellesroles/mixin/client/roles/ma_chen_xu/OtherworldShaderMixin.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/sackghost/realm/SackGhostRealmGlyphs.java`, from
  `src/main/java/org/agmas/noellesroles/client/OtherworldSceneManager.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/sackghost/realm/SackGhostBlockChanges.java` and
  `src/client/java/dev/caecorthus/sparkdlc/client/mixin/role/killer/sackghost/SackGhostBlockUpdateMixin.java`, from
  `src/main/java/org/agmas/noellesroles/client/SackGhostBlockChanges.java` and
  `src/main/java/org/agmas/noellesroles/mixin/client/roles/ma_chen_xu/SackGhostBlockUpdateMixin.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/sackghost/realm/SackGhostRealmOutline.java` (the
  same-realm outline and its colour), from
  `src/main/java/org/agmas/noellesroles/mixin/client/general/BackworldOutlineGlowMixin.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/sackghost/realm/SackGhostRealmFog.java` (the realm's
  fog distances for non-killers), from
  `src/main/java/io/wifi/starrailexpress/mixin/client/scenery/WorldRendererMixin.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/sackghost/realm/SackGhostRealmMusic.java` (the realm
  music's volume, fades and condition), from
  `src/main/java/org/agmas/noellesroles/client/NoellesrolesClientAmbientSounds.java`
- `src/client/resources/assets/minecraft/shaders/program/sparkdlc_sack_ghost_realm.fsh`, from
  `src/main/resources/assets/minecraft/shaders/program/otherworld.fsh` (comments, and the time uniform `Time` renamed
  `RealmTime` so that vanilla's post pass does not overwrite it)
- `src/client/resources/assets/minecraft/shaders/program/sparkdlc_sack_ghost_realm.json`, from
  `src/main/resources/assets/minecraft/shaders/program/otherworld.json` (the fragment shader's name and that uniform)
- `src/main/java/dev/caecorthus/sparkdlc/role/killer/sackghost/art/GhostArtCasting.java`, `GhostArtGeometry.java`,
  `GhostArtMotions.java`, `GhostArtShroud.java` and `GhostArtUpkeep.java` (the arts' cast path, their effects, the
  landing and path checks, the forced movements and the per-tick upkeep), from
  `src/main/java/org/agmas/noellesroles/role_data/killer/MaChenXuRoleData.java` and
  `src/main/java/org/agmas/noellesroles/game/roles/killer/ma_chen_xu/SackGhostActions.java`
- `src/main/java/dev/caecorthus/sparkdlc/role/killer/sackghost/art/GhostArtEffigy.java` (the effigy's hunt and
  pounce), from `src/main/java/org/agmas/noellesroles/content/entity/SackGhostEffigyEntity.java` and
  `src/main/java/org/agmas/noellesroles/role_data/killer/MaChenXuRoleData.java`
- (client, UI) `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/sackghost/SackGhostHudRules.java` and
  `SackGhostHud.java` (the status panel, the gun warning and the Veil's hands), from
  `src/main/java/org/agmas/noellesroles/client/SackGhostClient.java` and
  `src/main/java/org/agmas/noellesroles/client/SackGhostEffects.java`
- (client, UI) `SackGhostFormRules.java`, `SackGhostFormRenderer.java` and `SackGhostMist.java` (the mist body's
  eyes and trail; its puffs are drawn by `fx/SackGhostInk.java`, above) in the same package, and `SackGhostPlayerRendererMixin.java`, `SackGhostGameRendererMixin.java` and
  `SackGhostEdgeMistHudMixin.java` in
  `src/client/java/dev/caecorthus/sparkdlc/client/mixin/role/killer/sackghost/`, from
  `src/main/java/org/agmas/noellesroles/client/SackGhostMist.java`,
  `src/main/java/org/agmas/noellesroles/client/SackGhostRenderer.java`,
  `src/main/java/org/agmas/noellesroles/mixin/client/roles/ma_chen_xu/SackGhostPlayerRenderMixin.java` and
  `src/main/java/org/agmas/noellesroles/mixin/client/roles/ma_chen_xu/SackGhostHandRenderMixin.java`
- (client, UI) `SackGhostEffigyEntityRenderer.java` in the same package, from
  `src/main/java/org/agmas/noellesroles/client/SackGhostEffigyRenderer.java`
- (client, UI) `SackGhostInstinctRules.java`, `SackGhostInstinct.java` and
  `client/mixin/role/killer/sackghost/SackGhostRealmInstinctMixin.java`, from
  `src/main/java/org/agmas/noellesroles/client/utils/InstinctManager.java`
- (client, UI) `GhostArtHandVisibility.java`, from `src/main/java/org/agmas/noellesroles/client/InvisbleHandItem.java`;
  `GhostArtFirstPersonMixin.java`, `GhostArtThirdPersonMixin.java` and `GhostArtArmPoseMixin.java` in
  `client/mixin/role/killer/sackghost/`, from
  `src/main/java/io/wifi/starrailexpress/mixin/client/ItemInHandRendererMixin.java`,
  `src/main/java/io/wifi/starrailexpress/mixin/client/items/HeldItemFeatureRendererMixin.java` and
  `src/main/java/io/wifi/starrailexpress/mixin/client/PlayerEntityRendererMixin.java`

The following files are copied unchanged:

- `src/main/resources/assets/sparkdlc/textures/entity/sack_ghost.png`, from
  `src/main/resources/assets/noellesroles/textures/entity/sack_ghost.png`
- `src/main/resources/assets/sparkdlc/textures/item/ghost_art_echo.png`, `ghost_art_effigy.png`,
  `ghost_art_parasite.png`, `ghost_art_push.png`, `ghost_art_seize.png`, `ghost_art_veil.png` and
  `ghost_art_wail.png`, from the files of the same names in
  `src/main/resources/assets/noellesroles/textures/item/`

`src/main/resources/assets/sparkdlc/textures/item/ghost_art_shroud.png` is copied unchanged from
`src/main/resources/assets/noellesroles/textures/item/doremy_ghost.png`, the texture upstream's
`models/item/ghost_art_shroud.json` draws for that art (upstream has no texture named after it).

`src/main/resources/assets/sparkdlc/sounds/ambient/sack_ghost_realm_music.ogg` (the realm's looped music, sound event
`sparkdlc:ambient.sack_ghost_realm_music`) is copied unchanged from `assets/noellesroles/sounds/clock.ogg` (sound
event `noellesroles:noellesroles.clock`, which StarRailExpress loops in the realm) of the StarRailExpress library mod srelib
([sre-lib on Modrinth](https://modrinth.com/mod/sre-lib) version 1.0.4, jar `sre-lib-1.0.3.jar`, mod id
`sre_resource`, by wifi-left, catmoon and haiman233). srelib licenses its code under the Business Source License 1.1
and its resources under
[Creative Commons Attribution-NonCommercial 4.0 International](https://creativecommons.org/licenses/by-nc/4.0/)
(CC BY-NC 4.0); this file stays under that license, and may not be used for commercial purposes. No srelib code is
used. A verbatim copy of srelib's license file is included at `licenses/sre-lib-LICENSE.txt`.

SparkDLC's 2026-12-09 modifications port the code to Minecraft 1.21.1 Yarn/Fabric APIs, drop the companion role 诡客
with its relic and ward, the 游客 swap, the time rewind and the Glitch Robot rule, make every ghost art an item that
works for whoever holds it, never let a drain cause a breakdown, keep the state in SparkDLC components, and use
SparkDLC identifiers. The realm's presentation is driven by SparkDLC's synced realm state instead of mob effects,
runs its shader through SparkDLC's shared post-effect hook (standing down for the Blind and under Iris, with a HUD
fallback), drops the relic's rescue line from the timer panel, makes the same-realm outline a fill-absence fallback
of Wathe's instinct highlight instead of vanilla glowing, and plays the music on the ambient category with its own
volume group.

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion remains
covered by GPL-3.0-only; SparkDLC's AGPL-3.0-only work is combined with it under GPLv3 section 13.
A verbatim copy of the upstream license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress Barbarian

The Barbarian role (野人, StarRailExpress's `barbarian`) — its numbers, the berserk form a killer's attack starts
while it holds 150 coins, the form's Speed, blade and death at its end, the gun-pickup ban, Smoke Breath with its
smoke ball, blindness and instinct block, and the psycho skin — and the Barbarian Blade (野人利刃) were adapted or
copied from [catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at commit
`0b90bbfdc5e942873045db1d8da532369792826f`, credited upstream to the Catmoon Train Team.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/role/civilian/barbarian/` and
  `src/main/java/dev/caecorthus/sparkdlc/mixin/role/civilian/barbarian/`, primarily from
  `src/main/java/org/agmas/noellesroles/role_data/innocence/BarbarianRoleData.java`,
  `src/main/java/org/agmas/noellesroles/role/bouns/roles/BarbarianRole.java`,
  `src/main/java/org/agmas/noellesroles/role/ModRoles.java`,
  `src/main/java/org/agmas/noellesroles/init/ModRolesInitialEventRegister.java`, and, for
  `BarbarianSmokeEntity.java` and `BarbarianSmokeRules.java`, the Barbarian's branch of
  `src/main/java/org/agmas/noellesroles/content/entity/YouluSmokeBallEntity.java`
- `src/main/java/dev/caecorthus/sparkdlc/item/barbarianknife/`,
  `src/main/java/dev/caecorthus/sparkdlc/mixin/item/barbarianknife/` and
  `src/client/java/dev/caecorthus/sparkdlc/client/item/barbarianknife/`, from
  `src/main/java/org/agmas/noellesroles/content/item/BarbarianKnifeItem.java` and `onUseKnifeHit` in
  `src/main/java/org/agmas/noellesroles/role/bouns/roles/BarbarianRole.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/civilian/barbarian/BarbarianSmokeRenderer.java` and
  `BarbarianSmokeRenderRules.java` in the same directory, from
  `src/main/java/org/agmas/noellesroles/client/renderer/YouluSmokeBallRenderer.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/civilian/barbarian/SmokeSphereMesh.java`, from
  `src/main/java/org/agmas/noellesroles/client/renderer/SphereRenderHelper.java`
- the rest of `src/client/java/dev/caecorthus/sparkdlc/client/role/civilian/barbarian/` and
  `src/client/java/dev/caecorthus/sparkdlc/client/mixin/role/civilian/barbarian/` (the cooldown line, the blade kept
  in hand, the form's instinct light and the smoke's instinct block), from the role's rules in
  `src/main/java/org/agmas/noellesroles/role_data/innocence/BarbarianRoleData.java` and
  `src/main/java/org/agmas/noellesroles/role/bouns/roles/BarbarianRole.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/psychoskin/` (the Barbarian's row of the role psycho
  skin, shared with the Cat Killer and Remilia), from the role's psycho skin in
  `src/main/java/org/agmas/noellesroles/role/bouns/roles/BarbarianRole.java`

The following file is copied unchanged:

- `src/main/resources/assets/sparkdlc/textures/entity/custom_psycho/barbarian.png`, from
  `src/main/resources/assets/starrailexpress/textures/entity/custom_psycho/barbarian.png`

SparkDLC's 2026-12-09 modifications port the code to Minecraft 1.21.1 Yarn/Fabric APIs, make the stopped attack a
rule of SparkDLC's attack protocol in both damage modes, run the form on Wathe's psycho mode without the bat, make
the Barbarian Blade an item of its own that works for whoever holds it and stabs through SparkDLC's blade mechanic
with its own death reason, give the smoke ball an entity of its own without the other role's solid core and with
the Vendetta, Last Escape and spectator rules of SparkDLC, keep the state in a SparkDLC component behind the mod's
forced-cooldown machinery, and use SparkDLC identifiers.

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion remains
covered by GPL-3.0-only; SparkDLC's AGPL-3.0-only work is combined with it under GPLv3 section 13.
A verbatim copy of the upstream license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress Priest

The Priest role (神父, StarRailExpress's `noellesroles:priest`) — its numbers, the conversion of the Time Keeper who
holds the trait 神的使命 (`gods_mission`), the fifteen lines of the chant and how a typed line is compared, the phases
of the sequence (chant, time acceleration, finale) with their lengths, sync cadence, cues, titles and the clock's
ease-out curve, the state packet and the speed ramp — was adapted from
[catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at commit
`0b90bbfdc5e942873045db1d8da532369792826f`, credited upstream to the Catmoon Train Team.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/role/civilian/priest/` (`PriestRules`, `PriestLyrics`, `PriestMobility`,
  `PriestConversion`, `PriestHeavenService`, `PriestHeavenStateS2CPacket`) and
  `src/main/java/dev/caecorthus/sparkdlc/mixin/role/civilian/priest/PriestSpeedMixin.java`, primarily from
  `src/main/java/org/agmas/noellesroles/game/roles/neutral/priest/PriestHeavenManager.java`,
  `PriestLyrics.java`, `PriestRole.java` and `PriestEventHandler.java` in the same directory,
  `src/main/java/org/agmas/noellesroles/role_data/neutral/PriestRoleData.java`,
  `src/main/java/org/agmas/noellesroles/packet/PriestHeavenStateS2CPacket.java`,
  `src/main/java/org/agmas/noellesroles/packet/PriestChantC2SPacket.java`,
  `src/main/java/org/agmas/noellesroles/mixin/roles/priest/PriestSpeedMixin.java`, and
  `src/main/java/org/agmas/noellesroles/role/ModRoles.java`
- `src/main/java/dev/caecorthus/sparkdlc/trait/civilian/godsmission/GodsMissionTrait.java`, from the `gods_mission`
  modifier's registration and roll in StarRailExpress
- `src/client/java/dev/caecorthus/sparkdlc/client/role/civilian/priest/` (`PriestHeavenViewRules`,
  `PriestHeavenClient`, `PriestHeavenHud`, `PriestHeavenShader`, `PriestChantScreen`) and
  `src/client/java/dev/caecorthus/sparkdlc/client/mixin/role/civilian/priest/` (`PriestHeavenCameraMixin`,
  `PriestHeavenHandMixin`), from `src/main/java/org/agmas/noellesroles/client/PriestHeavenClient.java`,
  `src/main/java/org/agmas/noellesroles/client/screen/PriestChantScreen.java`,
  `src/main/java/org/agmas/noellesroles/client/ImmersiveFilterShader.java` (the `made_in_heaven` pass),
  `src/main/java/org/agmas/noellesroles/client/hud/roles/BroadcasterHud.java` (the top broadcast's box, as the
  banner of `PriestHeavenHud`) and
  `src/main/java/org/agmas/noellesroles/mixin/client/roles/priest/` (`PriestHeavenCameraMixin`,
  `PriestHeavenHandMixin`, `PriestLocalPlayerMixin`, `PriestChantInputMixin`)
- `src/client/resources/assets/minecraft/shaders/program/sparkdlc_priest_heaven.fsh` and `.json` and
  `src/client/resources/assets/sparkdlc/shaders/post/priest_heaven.json`, from
  `src/main/resources/assets/minecraft/shaders/program/made_in_heaven.fsh` and `.json`
- The chant lines and the title, broadcast and HUD texts under the `screen.sparkdlc.priest.*`, `message.sparkdlc.priest.*`
  and `hud.sparkdlc.priest.*` keys of `src/main/resources/assets/sparkdlc/lang/`, from
  `src/main/resources/assets/noellesroles/lang/`

The upstream project is licensed under GPL-3.0-only. SparkDLC's adaptations are licensed under AGPL-3.0-only.
A verbatim copy of the upstream license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress Tomato Head

The Tomato Head role (特码头, StarRailExpress's `noellesroles:tomato_head`) — its numbers, the knockback any
player's left click gives it, the tomato form (the forced third-person view, the dropped-item look, the bans on
moving, using items and opening the inventory, the small box without collision, the trip of whoever steps on it) and
the tomato dropped at its death — and the Tomato (西红柿: the throw on the drop key, the landing as a dropped item,
the trip and pickup of whoever walks over it, the shared cooldown, and the hit that hands the tomato over and covers
the screen in tomato sauce) were adapted or copied from
[catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at commit
`0b90bbfdc5e942873045db1d8da532369792826f`, credited upstream to the Catmoon Train Team.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/role/civilian/tomatohead/` and
  `src/main/java/dev/caecorthus/sparkdlc/mixin/role/civilian/tomatohead/`, primarily from
  `src/main/java/org/agmas/noellesroles/role_data/innocence/TomatoHeadRoleData.java`,
  `src/main/java/org/agmas/noellesroles/content/effects/TomatoFormMobEffect.java`, and
  `src/main/java/org/agmas/noellesroles/role/ModRoles.java`
- `src/main/java/dev/caecorthus/sparkdlc/item/tomato/`,
  `src/main/java/dev/caecorthus/sparkdlc/mixin/item/tomato/` and
  `src/main/java/dev/caecorthus/sparkdlc/entity/TomatoProjectileEntity.java`, from
  `src/main/java/org/agmas/noellesroles/content/item/TomatoItem.java`,
  `src/main/java/org/agmas/noellesroles/content/entity/TomatoProjectileEntity.java`,
  `src/main/java/org/agmas/noellesroles/mixin/roles/tomato_head/TomatoItemEntityPickupMixin.java`,
  `src/main/java/org/agmas/noellesroles/mixin/roles/tomato_head/SwimPoseEffectMixin.java`, the trip and the tomato
  sauce of `src/main/java/org/agmas/noellesroles/role_data/innocence/TomatoHeadRoleData.java`, and the tomato's
  branch of `src/main/java/org/agmas/noellesroles/mixin/client/general/ThrowItemMixin.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/civilian/tomatohead/` and
  `src/client/java/dev/caecorthus/sparkdlc/client/mixin/role/civilian/tomatohead/` (the forced view, the tomato drawn
  in place of the player and the instinct rule), from
  `src/main/java/org/agmas/noellesroles/client/TomatoHeadClientHandle.java`,
  `src/main/java/org/agmas/noellesroles/client/TomatoHeadDisguiseRenderer.java`, the tomato's branch of
  `src/main/java/org/agmas/noellesroles/mixin/client/entity/EntityDisguisePlayerRenderMixin.java`, and the Tomato
  Head's rule in `src/main/java/org/agmas/noellesroles/client/RoleInstinctRegister.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/item/tomato/TomatoSauceOverlay.java` and `TomatoSauceRules.java`
  (the tomato sauce over the screen), from
  `src/main/java/org/agmas/noellesroles/client/hud/roles/TomatoSauceHud.java`

The following files are copied unchanged:

- `src/main/resources/assets/sparkdlc/textures/item/tomato.png`, from
  `src/main/resources/assets/noellesroles/textures/item/tomato.png`
- `src/main/resources/assets/sparkdlc/textures/gui/tomato_sauce.png`, from
  `src/main/resources/assets/noellesroles/textures/gui/tomato_sauce.png`
- `src/main/resources/assets/sparkdlc/sounds/item/tomato_splat.ogg`, from
  `src/main/resources/assets/noellesroles/sounds/noellesroles/tomato_splat.ogg`

`src/main/resources/assets/sparkdlc/models/item/tomato.json` is
`src/main/resources/assets/noellesroles/models/item/tomato.json` with the texture's SparkDLC identifier.

SparkDLC's 2026-12-09 modifications port the code to Minecraft 1.21.1 Yarn/Fabric APIs, put the skill on the role
skill key behind the mod's cooldown machinery, keep the state in SparkDLC components, make the Tomato an item that
works for whoever holds it, and use SparkDLC identifiers.

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion, the copied textures and
sound included, remains covered by GPL-3.0-only; SparkDLC's AGPL-3.0-only work is combined with it under GPLv3
section 13. A verbatim copy of the upstream license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress Dio and Jotaro

The Dio role (迪奥, StarRailExpress's `dio`) and the Jotaro role (承太郎, StarRailExpress's `jojo`) — their identity
colours and role flags and the rule that Dio is only dealt together with a Jotaro — and the Ora Fist (欧拉一拳,
StarRailExpress's `bowen_badge`) and the Ripple (波纹之力, StarRailExpress's `hamoon`) were adapted or copied from
[catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at commit
`0b90bbfdc5e942873045db1d8da532369792826f`, credited upstream to the Catmoon Train Team.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/role/killer/dio/` and
  `src/main/java/dev/caecorthus/sparkdlc/role/civilian/jotaro/`, primarily from
  `src/main/java/org/agmas/noellesroles/role/ModRoles.java`
- `src/main/java/dev/caecorthus/sparkdlc/role/DioJotaroPairingRules.java` and `DioJotaroPairingService.java` in the
  same directory (the rule only; the dealing code is SparkDLC's), from the companion binding in
  `src/main/java/org/agmas/noellesroles/init/InitModRolesMax.java`
- `src/main/java/dev/caecorthus/sparkdlc/item/orafist/`, from
  `src/main/java/org/agmas/noellesroles/content/item/BowenBadgeItem.java` and
  `src/main/java/org/agmas/noellesroles/content/item/ora/OraPunchManager.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/item/orafist/` and
  `src/client/java/dev/caecorthus/sparkdlc/client/mixin/item/orafist/`, from
  `src/main/java/org/agmas/noellesroles/client/OraGoldArmRenderer.java`, `OraGoldArmFeatureRenderer.java` in the same
  directory and `src/main/java/org/agmas/noellesroles/mixin/client/roles/jojo/`
- `src/main/java/dev/caecorthus/sparkdlc/item/ripple/`, from
  `src/main/java/org/agmas/noellesroles/content/item/HamoonItem.java` and
  `src/main/java/org/agmas/noellesroles/client/HamoonClientFx.java`
- Jotaro's services in `src/main/java/dev/caecorthus/sparkdlc/role/civilian/jotaro/` (start kit, shop, time stop, gun
  cooldown, revolver drop) also draw on `RoleInitialItems`, `RoleShopHandler`, `ModRolesInitialEventRegister`,
  `NRCombatEvents` and `NRDeathEvents` of the same upstream tree
- Dio's skills in `src/main/java/dev/caecorthus/sparkdlc/role/killer/dio/` (`DioRules.java`, `DioComponent.java`,
  `DioFeedService.java`, `DioTimeStopService.java`, `DioSunlightService.java`, `DioCarnival.java`,
  `DioShopService.java`), `src/main/java/dev/caecorthus/sparkdlc/mixin/role/killer/dio/PlayerEntityDioFeedMixin.java`
  and `src/client/java/dev/caecorthus/sparkdlc/client/role/killer/dio/` (the corner lines and the feed hint), from
  `src/main/java/org/agmas/noellesroles/role_data/killer/DIORoleData.java`, the corpse branch of
  `src/main/java/org/agmas/noellesroles/register/RiceEventRegister.java`,
  `src/main/java/org/agmas/noellesroles/mixin/time_stop/DioSwimPoseMixin.java`, the DIO shop in
  `RoleShopHandler.java` and the DIO lines of `CommonClientHudRenderer.java` and `PlayerBodyHud.java`

The following files are copied unchanged:

- `src/main/resources/assets/sparkdlc/textures/item/ora_fist.png`, from
  `src/main/resources/assets/noellesroles/textures/item/bowen_badge.png`
- `src/main/resources/assets/sparkdlc/textures/item/ripple.png`, from
  `src/main/resources/assets/noellesroles/textures/item/hamoon.png`

SparkDLC's 2026-12-09 modifications port the code to Minecraft 1.21.1 Yarn/Fabric APIs, give Dio one killer slot
instead of two, deal Jotaro on a seat that would otherwise be a civilian's at SparkDLC's pre-civilian pairing seam,
make the Ora Fist and the Ripple items that work for whoever holds them, and use SparkDLC identifiers. For Dio's
skills they make the daylight burn and the Final Carnival's end attacks and deaths of SparkDLC's attack protocol in
both damage modes with reasons of their own, run the time stop on SparkDLC's time-stop core, keep the state in
SparkDLC components behind the mod's forced-cooldown machinery, and leave out the Road Roller and the mutual
instinct block. The round-start sound was added on 2026-12-11:
`src/main/java/dev/caecorthus/sparkdlc/role/killer/dio/DioEntrance.java` adapts the `hasDio` branch of the
game-start listener in `src/main/java/org/agmas/noellesroles/init/events/NRGameStateEvents.java` of the same
upstream commit to SparkDLC's round events (see the next section for its audio).

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion remains
covered by GPL-3.0-only; SparkDLC's AGPL-3.0-only work is combined with it under GPLv3 section 13.
A verbatim copy of the upstream license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress Dio entrance clip

`src/main/resources/assets/sparkdlc/sounds/ambient/dio_entrance.ogg`, the clip every player hears 8 s into a round
that has a Dio (sound event `sparkdlc:ambient.dio_entrance`, an exchange between Dio and Jotaro, about 27 s), is
copied unchanged (SHA-256 `1544dea9f59702070a8dbe7ad787f2cc79ab77b8fa873a7e32ded45aa92c164b`) from
`assets/noellesroles/sounds/dio_spawn.ogg` (sound event `noellesroles:noellesroles.dio_spawn`) of the
StarRailExpress library mod srelib ([sre-lib on Modrinth](https://modrinth.com/mod/sre-lib) version 1.0.4, jar
`sre-lib-1.0.3.jar`, mod id `sre_resource`, by wifi-left, catmoon and haiman233), added at the owner's request on
2026-12-11. It is the file srelib's repository [catmoon-train/sre-resources](https://github.com/catmoon-train/sre-resources)
keeps (Git LFS) at `src/main/resources/assets/noellesroles/sounds/dio_spawn.ogg` as of commit
`626440f6fb626046ab336af62f5226ab963fa4f4`; that repository's later, recompressed copy is not used.

srelib licenses its code under the Business Source License 1.1 and its resources under the Creative Commons
Attribution-NonCommercial 4.0 International license
([CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/legalcode)); this file stays under that license, and
may not be used for commercial purposes. No srelib code is used. A verbatim copy of srelib's license file is included
at `licenses/sre-lib-LICENSE.txt`.

## StarRailExpress Decree Mage

The Decree Mage role (律令法师, StarRailExpress's `noellesroles:decree_mage`) — its word list with the prices and
durations, the cooldowns and the once-per-round rule, the 15-block domain that moves with its caster and binds
whoever stands in it (the caster too, 禁止光明 excepted), the short leases of status effects that give back what a
player had before, and 禁止盲视 beating 禁止光明 — was adapted from
[catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at commit
`0b90bbfdc5e942873045db1d8da532369792826f`, credited upstream to the Catmoon Train Team.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/role/civilian/decreemage/`, primarily from
  `src/main/java/org/agmas/noellesroles/game/roles/innocence/decree/Decree.java`,
  `src/main/java/org/agmas/noellesroles/game/roles/innocence/decree/DecreeEffects.java`,
  `src/main/java/org/agmas/noellesroles/game/roles/innocence/decree/DecreeService.java`,
  `src/main/java/org/agmas/noellesroles/game/roles/innocence/decree/DecreeMageRole.java`,
  `src/main/java/org/agmas/noellesroles/role_data/innocence/DecreeMageRoleData.java`, and
  `src/main/java/org/agmas/noellesroles/packet/DecreeC2SPacket.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/role/civilian/decreemage/` (the word list screen, the domain
  banners, the cast's flash, sound and voice, the domain outlines), primarily from
  `src/main/java/org/agmas/noellesroles/client/screen/DecreeScreen.java`,
  `src/main/java/org/agmas/noellesroles/client/decree/DecreeClient.java` and
  `src/main/java/org/agmas/noellesroles/client/decree/DecreeVoice.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/mixin/role/civilian/decreemage/DecreeCameraPressureMixin.java`,
  from `src/main/java/org/agmas/noellesroles/mixin/client/decree/DecreeCameraMixin.java`

The following file is copied unchanged:

- `src/main/resources/assets/sparkdlc/textures/mob_effect/decree_range.png`, from
  `src/main/resources/assets/noellesroles/textures/mob_effect/decree_range.png`

SparkDLC's 2026-12-09 modifications port the code to Minecraft 1.21.1 Yarn/Fabric APIs, keep the mage's state and
the domains a player stands in in SparkDLC components (the second one synced to its owner, so both sides read one
state), put the cast behind the mod's cooldown machinery and payload policy, lengthen the effect leases, bind living
participants only, and use SparkDLC identifiers.

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion, the copied texture
included, remains covered by GPL-3.0-only; SparkDLC's AGPL-3.0-only work is combined with it under GPLv3
section 13. A verbatim copy of the upstream license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress Perception grayscale

`src/client/resources/assets/minecraft/shaders/program/sparkdlc_perception.fsh` adapts the
desaturation pass from SparkTraits commit `2f1c5adc4d1bc75e1bc6f4b8ec9d9123b2b96328`. That
shader was itself adapted from
[catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) `insanity.fsh`
at commit `f8d84137e36e08349a10542438944ef2f010ec37`.

SparkWitch removes the spread transformation and keeps a configurable grayscale pass. Black Raven
Perception uses full BT.709 grayscale at 0.85 luminance, matching NoellesRoles Spiritualist's visual
treatment while retaining SparkWitch's processor lifecycle and final outline recomposition. The adapted
shader remains covered by GPL-3.0-only; the existing copy is included at
`licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress time stop

The time stop ("The World": the server-wide freeze, the packet blocking of frozen players, the frozen
look of other players, the mouse suppression and the grey time-stop screen shader) was adapted from
[catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at commit
`398b503c46e278a11b310343c47264121cebacea`, credited upstream to the Catmoon Train Team.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/timestop/TimeStopService.java`, from
  `src/main/java/org/agmas/noellesroles/content/effects/TimeStopEffect.java`
- `src/main/java/dev/caecorthus/sparkdlc/mixin/timestop/TimeStopNetworkHandlerMixin.java`, from
  `src/main/java/org/agmas/noellesroles/mixin/time_stop/ServerPacketBlocker.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/timestop/TimeStopClient.java`, from
  `src/main/java/org/agmas/noellesroles/content/effects/TimeStopEffect.java` (client state) and
  `src/main/java/org/agmas/noellesroles/mixin/client/time_stop/CantControlMixin.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/timestop/TimeStopScreenFilter.java`, from
  `src/main/java/org/agmas/noellesroles/client/TimeStopShader.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/mixin/timestop/TimeStopMouseMixin.java`, from
  `src/main/java/org/agmas/noellesroles/mixin/client/time_stop/MouseHandleSuppressMixin.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/mixin/timestop/TimeStopFrozenPlayerMixin.java`, from
  `src/main/java/org/agmas/noellesroles/mixin/client/time_stop/EntityCantUpdatePositionMixin.java` and
  `src/main/java/org/agmas/noellesroles/mixin/client/time_stop/PlayerAnimationStopMixin.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/mixin/timestop/TimeStopPlayerRenderMixin.java`, from
  `src/main/java/org/agmas/noellesroles/mixin/client/time_stop/PlayerAnimationStopMixin.java`

The following shader files are copied with only comments and the program name changed:

- `src/client/resources/assets/minecraft/shaders/program/sparkdlc_time_stop.fsh`, from
  `src/main/resources/assets/minecraft/shaders/program/timestop.fsh`
- `src/client/resources/assets/minecraft/shaders/program/sparkdlc_time_stop.json`, from
  `src/main/resources/assets/minecraft/shaders/program/timestop.json`

SparkDLC's 2026-12-08 modifications port the code to Minecraft 1.21.1 Yarn/Fabric APIs, make the
stop a role-free shared service with mover rules, follow Wathe rounds (only in an active round,
ended with the round or its owner), hold Wathe's round clock still instead of extending it, put back
the tick manager's earlier frozen state, refuse the frozen players' interactions and role payloads
through SparkDLC's interaction lock and payload policy, mute frozen players in Simple Voice Chat,
draw the shader through SparkDLC's post-effect lifecycle with a plain overlay under Iris, and use
SparkDLC identifiers. The upstream time-stop sound events have no audio in the upstream repository,
so the sounds `sparkdlc:time_stop` and `sparkdlc:time_start` use vanilla sounds; no upstream audio
is included.

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion remains
covered by GPL-3.0-only; SparkDLC's AGPL-3.0-only work is combined with it under GPLv3 section 13.
A verbatim copy of the upstream license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## NoellesRoles master-key model transforms (Spare Key)

The `display` transforms (`thirdperson_righthand`, `firstperson_righthand`) in
`src/main/resources/assets/sparkdlc/models/item/spare_key.json` are copied from
`assets/noellesroles/models/item/master_key.json` in
[Caecorthus/NoellesRoles](https://github.com/Caecorthus/NoellesRoles) commit
`45934af010561e22251cbfcfbc022f87ad581a36`. SparkWitch keeps the transforms unchanged and points the
model at its own texture.

The upstream repository licenses this work under LGPL-3.0-or-later. A copy of that license is
included at `licenses/NoellesRoles-LGPL-3.0-or-later.txt`.

The 16x16 item texture `src/main/resources/assets/sparkdlc/textures/item/spare_key.png` is not
the NoellesRoles master-key texture: it was contributed by Ranmeng-Someya in
[Caecorthus/SparkWitch#189](https://github.com/Caecorthus/SparkWitch/pull/189) and is covered by
`LICENSE-TEXTURES.md`.

## NoellesRoles defense vial texture (Defense Vial)

`src/main/resources/assets/sparkdlc/textures/item/defense_vial.png` is redistributed unchanged from
`assets/noellesroles/textures/item/defense_vial.png` in
[Caecorthus/NoellesRoles](https://github.com/Caecorthus/NoellesRoles) commit
`45934af010561e22251cbfcfbc022f87ad581a36`.

The upstream repository licenses this work under LGPL-3.0-or-later. A copy of that license is
included at `licenses/NoellesRoles-LGPL-3.0-or-later.txt`.

## StarRailExpress Depression grayscale

The following files adapt the `insanity` shader program from
[catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at commit
`f8d84137e36e08349a10542438944ef2f010ec37`, credited upstream to the Catmoon Train Team:

- `src/client/resources/assets/minecraft/shaders/program/sparkdlc_depression_insanity.fsh`, from
  `src/main/resources/assets/minecraft/shaders/program/insanity.fsh`
- `src/client/resources/assets/minecraft/shaders/program/sparkdlc_depression_insanity.json`, from
  `src/main/resources/assets/minecraft/shaders/program/insanity.json`

SparkTraits renames the program to its own identifier, replaces the fixed 1.2 output multiplier
with a `Brightness` uniform, and drives the desaturation from the Depression trait's sanity level.

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion remains
covered by GPL-3.0-only; SparkTraits' AGPL-3.0-only work is combined with it under GPLv3 section 13.
A verbatim copy of the upstream license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## Wathe Extended Guidebook Reference

The SparkAssist Guidebook UI is a clean reimplementation based on Wathe
Extended, pinned to commit
`cf3c5c51f3dbc173778597bfb628a7b8e09ccadc`:

https://github.com/rezelyn/Wathe-Extended/tree/cf3c5c51f3dbc173778597bfb628a7b8e09ccadc

No upstream source code was copied.

Wathe Extended identifies Rezelyn as the upstream author and distributes the
referenced version under GNU General Public License version 3. A verbatim copy
of that license is included at
`META-INF/licenses/WATHE_EXTENDED_GPL-3.0.txt` for attribution and reference.

## Wathe Visual Assets

Selected Wathe visual assets are © 2024 doctor4t. Wathe source code is
not copied or modified.

Wathe source and license reference:

https://github.com/XruiDD/TrainMurderMystery

The selected visual assets remain subject to their original copyright.

## NoellesRoles source shown in the guidebook

The guidebook's "查看源码" (view source) option shows unmodified NoellesRoles source files next to SparkDLC's own.
They are copied verbatim from [XruiDD/NoellesRoles](https://github.com/XruiDD/NoellesRoles) commit
`b58fa5fa749c349171efa8b87bce8216c9ca1020` (version 1.7.6-h1.5.6-spark), kept at
`tools/guidebook-source/upstream/noellesroles/` and packaged inside
`assets/sparkdlc/guidebook_source/sources.zip`. These files remain under LGPL-3.0-or-later; the upstream
`LICENSE.txt` is kept beside them and packaged in the same archive under `licenses/noellesroles/`.

Wathe's source is All Rights Reserved and is not included.

## zstd-jni and Zstandard (map template compression)

The mod jar bundles the unmodified library `com.github.luben:zstd-jni:1.5.7-28`
([luben/zstd-jni](https://github.com/luben/zstd-jni)) at `META-INF/jars/zstd-jni-1.5.7-28.jar`. Map
templates (`.sparkmap` files) are compressed and read with it. No source code of either project below
was copied into SparkDLC.

- zstd-jni, the Java binding, is Copyright (c) 2015-present, Luben Karavelov, under the BSD 2-Clause
  License. A copy of that license is included at `licenses/zstd-jni-BSD-2-Clause.txt`.
- The bundled jar carries native builds of [Zstandard](https://github.com/facebook/zstd) 1.5.7, which is
  Copyright (c) Meta Platforms, Inc. and affiliates, used here under its BSD 3-Clause License. A copy of
  that license is included at `licenses/Zstandard-BSD-3-Clause.txt`.

Both license texts are packaged in the mod jar and the sources jar under `META-INF/licenses/`.

## StarRailExpress historical map fixtures

The behavior ports in `dev.caecorthus.sparkdlc.compat.mapcontent` reference
[catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress), with source snapshot
`fe25b8564e09803fa199490820260a1708426d52`. The referenced source includes the
`org.agmas.noellesroles.content.block` / `block_entity` scene fixtures and the
`io.wifi.starrailexpress.content.block` / `block_entity` historical TMM fixtures:
plush blocks and their payloads, mountable blocks and seats, camera, toilet, security monitor,
breaking bridge/fake block, flamethrower, incinerator, laser strike center, kill panels, manholes,
transport points, vending machines and water pumps. These behavior ports retain their upstream
GPL-3.0 source attribution. The license text is included at
`licenses/StarRailExpress-GPL-3.0-only.txt` and packaged under `META-INF/licenses/`.

The ports use SparkDLC's existing payment, inventory, match and map-editing boundaries; they retain
historical block-state and payload field names. The camera-view session and marker protocol are
original SparkDLC implementations. The linked maps use the supplied StarRailExpress blockstates,
models, textures and translations in the noellesroles, trainmurdermystery and starrailexpress
namespaces, with renderer adaptations for the linked fixtures. These come from the same Catmoon
Train Team revision as the vending machine below. The missing empty_syringe model descriptor
was assembled from the original antidote transforms and empty_syringe texture.
The plush base class is provided by the existing Ratatouille dependency rather than copied here.

The vending machine assets are copied unchanged from
[catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at commit
`0b90bbfdc5e942873045db1d8da532369792826f` (git blob SHA-1 in parentheses), verified byte-identical
against the upstream blobs, and remain covered by GPL-3.0-only:

- `src/main/resources/assets/noellesroles/blockstates/vending_machines.json`
  (`d272ac6661bba638bf1d151c2d19703648ba83de`)
- `src/main/resources/assets/noellesroles/models/block/vending_machines.json`
  (`c288f18ca1503fde88997d27f1329cb20ab37d7f`)
- `src/main/resources/assets/noellesroles/models/block/vending_machines_top.json`
  (`727adf63bee431539059122ed68860f31e537ae1`)
- `src/main/resources/assets/noellesroles/models/item/vending_machines.json`
  (`6b939ec43b0d5b3576ed3624f8f8ec90f5fad2ec`)
- `src/main/resources/assets/noellesroles/textures/block/vending_machines_tex.png`
  (`4942e4b56356fe3d820e302f6a9d93915eb43ae3`)

The linked maps also use the following collaborator-supplied resources and behavior adaptations:

- `catmoon-train/Wathe-Extended` at `6a0463e0c6817a501567a4a43909bd98aca419c5`: cabinets and music disc box, see `licenses/Wathe-Extended-linked.txt`.
- `catmoon-train/wathe-extra-items-1.21.1` at `f5924af050b33cedf2bca008e6ff951bb6aa9483`: radio and map items, see `licenses/wathe-extra-items-1.21.1-linked.txt`.
- `catmoon-train/WathExtras` at `6612164144c8085c566888353b692f841f44e1d2`: black moquette, maroon riveted hull small wall and map item assets supplied for this collaboration. Artwork remains reserved to its rightsholders, see `licenses/WathExtras-linked.txt`.

## StarRailExpress mood tasks

The eight non-scene mood tasks (reading at a lectern, exercise, meditating, bathing, the toilet, sitting down, playing a
note block and being alone) were adapted from
[catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at commit
`3dba73fa6eeaa2692561c7646d783269d1ac6f70`, credited upstream to the Catmoon Train Team.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/moodtask/ExtraMoodTaskKind.java` and `ExtraTrainTask.java`, from the
  `ReadBookTask`, `ExerciseTask`, `MeditateTask`, `BatheTask`, `ToiletTask`, `ChairTask`, `NoteBlockTask` and
  `BeAloneTask` classes of `src/main/java/io/wifi/starrailexpress/cca/SREPlayerTaskComponent.java`, with their
  durations from `src/main/java/io/wifi/starrailexpress/game/GameConstants.java`

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion remains covered by
GPL-3.0-only; SparkDLC's AGPL-3.0-only work is combined with it under GPLv3 section 13. A verbatim copy of the upstream
license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress scene fixture tasks

The stove, bush and hay-mat scene tasks and the five Jiangnan folk task fixtures were adapted from
[catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at commit
`3dba73fa6eeaa2692561c7646d783269d1ac6f70`, credited upstream to the Catmoon Train Team.

The following files contain adapted code:

- `src/main/java/dev/caecorthus/sparkdlc/compat/mapcontent/SceneTaskBlocks.java`, from
  `src/main/java/org/agmas/noellesroles/content/block/scene/StoveBlock.java`, `BushBlock.java` and `CropBlock.java`,
  `src/main/java/org/agmas/noellesroles/content/block_entity/scene/CropBlockEntity.java`, and
  `src/main/java/io/wifi/starrailexpress/jiangnan/block/JiangnanFolkTaskBlock.java` and
  `JiangnanFolkTaskBlockEntity.java`
- `src/main/java/dev/caecorthus/sparkdlc/compat/mapcontent/task/MapTaskService.java` (the stove, hay-mat and one-use
  fixture rules), from `src/main/java/org/agmas/noellesroles/client/scene/SceneTaskManager.java`
- `src/client/java/dev/caecorthus/sparkdlc/client/compat/mapcontent/SceneFolkTaskRenderer.java`, from the `FolkTask`
  renderer of `src/main/java/io/wifi/starrailexpress/jiangnan/client/renderer/JiangnanInteractiveRenderers.java` and
  the helpers of `src/main/java/io/wifi/starrailexpress/jiangnan/client/mesh/JiangnanMeshPrimitives.java` and
  `JiangnanMeshGeometry.java`
- the blockstates and models of `scene_stove`, `scene_bush`, `scene_crop` and the five `jiangnan_*` fixtures under
  `src/main/resources/assets/noellesroles/` and `src/main/resources/assets/starrailexpress/`

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion remains covered by
GPL-3.0-only; SparkDLC's AGPL-3.0-only work is combined with it under GPLv3 section 13. A verbatim copy of the upstream
license is included at `licenses/StarRailExpress-GPL-3.0-only.txt`.

## StarRailExpress map fallback block visuals

`dev.caecorthus.sparkdlc.compat.SreMapBlocks` registers the twelve `starrailexpress` block IDs used by
imported maps as data-compatible fallbacks. States and private block-entity payloads survive, and
SparkDLC handles the supported map minigames. The dynamic block/text displays and original door
animations are not reproduced. The registration mirrors
the block layouts of [catmoon-train/StarRailExpress](https://github.com/catmoon-train/StarRailExpress) at
commit `0f1e464a2738cd3d9ed9460b81ec0ffe0f2935a9`, credited upstream to the Catmoon Train Team.

The following files are copied unchanged from `src/main/resources/assets/starrailexpress/textures/item/`
of that commit (git blob SHA-1 in parentheses):

- `src/main/resources/assets/starrailexpress/textures/item/block_display_block.png`
  (`889c2860acde9a27d5b5cd3e4fe6afb7ab9f7cf6`)
- `src/main/resources/assets/starrailexpress/textures/item/text_display_block.png`
  (`185d851d294918741c54c77e89230540e52df4ed`)
- `src/main/resources/assets/starrailexpress/textures/item/minigame_quest_block.png`
  (`2adfd44f643694af6efb48d41de01f286c5abc7f`)

The blockstates and models under `src/main/resources/assets/starrailexpress/` are SparkDLC-adapted from
the upstream definitions of the same paths: the three display blocks keep their upstream `cube_all`
models textured by the copied icons, the train torches use the vanilla torch texture only while lit and
active and the vanilla unlit redstone-torch texture otherwise, the sea lantern and the lantern reference
the vanilla lantern textures, and the invisible train light references the vanilla light models. The door
blocks and the reinforced glass are original SparkDLC geometry textured by Wathe's small door atlas and
the vanilla tinted glass.

The upstream README and root license declare GPL-3.0-only. The upstream-derived portion, the copied
textures included, remains covered by GPL-3.0-only; SparkDLC's AGPL-3.0-only work is combined with it
under GPLv3 section 13. A verbatim copy of the upstream license is included at
`licenses/StarRailExpress-GPL-3.0-only.txt`.
