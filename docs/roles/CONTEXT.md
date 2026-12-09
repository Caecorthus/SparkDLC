# SparkDLC Roles Context: Roles, Skills, Items and Client Presentation

This is a live routing map.

## Product Boundary

SparkWitch adds Grand Witch, Accomplice, Apprentice Witch, Murderous Witch, Pig
God, Prophet, Saint, Perfumer, Tarot Reader, Ninja, Kidnapper, Black Raven, Bell Ringer,
Time Stealer, and Angler (`sparkdlc:fisher`) gameplay to Wathe.
It also adds the Control Expert, a non-lethal police variant that shares the Vigilante slots,
and the Seeker, a police variant with a remote car and wall cameras that shares the same slots.
It also adds USEC (`sparkdlc:usec`), a police variant with the AXMC bolt-action sniper rifle that shares the
Vigilante slots.
The Black Raven (`sparkdlc:black_raven`, 黑羽鸦) is a police variant too since 2026-10-21 (plan
`docs/plans/2026-10-21-black-raven-police.md`): it shares the Vigilante slots, carries a revolver and the Feather
Blade, keeps its Raven Mask disguise, and never counts as alive for round settlement.
The Knight (`sparkdlc:knight`, 骑士, contributed in PR #169 and reworked 2026-10-30) is a police variant that shares
the Vigilante slots and spends 150 coins on the shared ability key (G) to duel one living player.
The Savior (`sparkdlc:savior`, 救世主, contributed in PR #200) is a police variant that shares the Vigilante slots,
keeps full sanity, carries a revolver-like pistol and a lightsaber whose kills use terminal death reasons, and opens a
15-block domain with the shared ability key (G).
The Magic Apprentice (`sparkdlc:magic_apprentice`, 魔法学徒, 2026-12-08) is a crossover role adapted from
StarRailExpress (残月): a police variant that shares the Vigilante slots and casts six spells from the Apprentice Wand
with the wand's own mana; `/wathe:gameSettings listRoles` lists it in its own 【联动-残月】 section.
The Maid Sakuya (`sparkdlc:maid_sakuya`, 女仆长咲夜, 2026-12-08) is the second StarRailExpress crossover: a police
variant that shares the Vigilante slots, carries a revolver, buys the Throwing Knife and 十四夜 with coins, and stops
time for 5 s with the shared ability key (G); listRoles lists her in 【联动-残月】 after the Magic Apprentice.
The Rival Blades (`sparkdlc:rival_blades`, 对立双刃, 2026-12-08) is the third StarRailExpress crossover: a neutral
dealt as a pair from 12 players up; the two rivals duel on the train with the Rival Longblade until one kills the
other, and the winner then picks the civilian, killer or neutral side to win with.
The Lone Walker (`sparkdlc:lone_walker`, 孤行者, PR #53, 2026-12-08) is the fourth StarRailExpress crossover, its
亡命徒 renamed so it does not clash with Wathe's Loose End: a neutral never dealt, made only by the hidden civilian trait
难民 Refugee (`sparkdlc:refugee`) two minutes after its holder's death; it must kill everyone else, and its death or the
150 s timeout rewinds the round to its return. listRoles lists it in 【联动-残月】, and that toggle also stops the trait.
The Cat Necromancer (`sparkdlc:cat_necromancer`, 猫娘召唤师, 2026-12-09) and the Cat Killer (`sparkdlc:cat_killer`,
猫娘杀手) are the fifth StarRailExpress crossover, a killer pair: from 12 players up the Necromancer may be dealt as a
killer whose shop sells only the lockpick; each killer death gives her one revival, and an empty-handed right-click on
a corpse raises its owner, if they accept, as a Cat Killer in psycho mode who dies when the psycho mode ends and can
never kill her. The Cat Killer is never dealt.
The Recruit (`sparkdlc:recruit`, 新兵, contributed in PR #176) is an ordinary civilian that takes no police slot,
gets Wathe's knife after its first task, and may pick up one ground gun per round.
The Athlete (`sparkdlc:athlete`, 运动员, contributed in PR #191) is an ordinary civilian with unlimited stamina whose
shared ability key (G) dashes up to 5 blocks forward along the ground, with a 15 s cooldown.
The Discoverer (`sparkdlc:discoverer`, 探索者, contributed in PR #189) is an ordinary civilian that gets Speed II
under open sky, sprints with 25% less stamina drain, and earns 50 coins per task to spend on a spyglass; its shared
ability key (G) gives 15 s of Night Vision in a dark place (PR #12).
SparkWitch also gives the NoellesRoles Attendant (`noellesroles:attendant`, 乘务员) one Spare Key
(`sparkdlc:spare_key`, 备用钥匙) at round start; it opens train doors and room-locked doors for durability.
It also adds two map-maker beds (contributed in PR #239 and reworked in review), both Wathe trimmed beds: the Stained
Bed (`sparkdlc:grey_dirty_bed`, 污渍的床) can never be slept in, and the Strange Bed (`sparkdlc:green_strange_bed`,
奇怪的床) sleeps like Wathe's bed but gives 5 s Slowness I and Nausea to whoever finishes the sleep task in it.
Map makers also get ten yellowed wallpaper blocks (泛黄墙纸, contributed in PR #1): one with a skirting board
(`sparkdlc:yellowed_wallpaper_skirting`), one plain (`sparkdlc:yellowed_wallpaper_plain`) and eight with a direction
arrow (`sparkdlc:yellowed_wallpaper_arrow_<n|ne|e|se|s|sw|w|nw>`).
The Shining Neon Pillar (`sparkdlc:shining_neon_pillar`, 闪烁霓虹灯柱, contributed in PR #2 and reworked in review) is
Wathe's neon pillar that a creative-mode operator can make blink: sneak-right-click with an empty hand opens a screen
for the lit and dark durations (1-600 s) or a random mode (3-8 s per phase).
The Vending Machine (`sparkdlc:vending_machine`, 售货机, owner 2026-12-01) is a two-block-tall map-maker machine with as
many slots as its editor fills, in pages of 15: a creative-mode operator sneak-right-clicks it to set each slot's goods, currency (coins, mana, Time Stamps,
traffic or hao) and price, and players right-click it to buy during a round; the goods show behind its glass. As in
vanilla, a creative-mode Ctrl + pick block on either half copies the goods onto the item, and an operator who places
that item gets a machine with the same goods.
城崎诺亚 Noa Jogasaki (`sparkdlc:noa`, contributed in PR #186 and reworked in review) is a civilian painter whose
sanity never drains on its own and never returns from tasks, and whose shared ability key (G) paints a random reward
from one of two tables chosen by her sanity, with a 60 s cooldown.
The Ragpicker (`sparkdlc:ragpicker`, 拾荒者, contributed in PR #184) is an ordinary civilian that sees dropped items
through walls and takes one item from a corpse with the shared ability key (G).
The Accountant (`sparkdlc:accountant`, 会计, contributed in PR #195) is an ordinary task civilian with no active skill
that earns coins from tasks and over time and keeps them in a shop-bought passbook (存折).
BEAR (`sparkdlc:bear`, 2026-11-05) is an ordinary civilian (never a police variant) with USEC's stamina and coins that
fires smoke-only 40 mm rounds from an M32A1 launcher anyone may use, and buys a ricocheting Rys-T helmet and CENS
earplugs worn in a fifth "headset" slot; every BEAR item is deleted when its holder dies.
The Medium (`sparkdlc:medium`, 通灵师, contributed in PR #209) is an ordinary task civilian that earns coins from
tasks and spends them on 通灵 (ability key G: a yes/no question the dead answer from a vote screen), 幽灵的加护
(Ghost's Blessing, Role Skill 2: the dead vote which of four blessings the Medium receives) and 招魂 (picked in the
inventory screen: a secretly bound player's vote weighs 3).
远野汉娜 Tono Hanna (`sparkdlc:hanna`, contributed in PR #212 and reworked in review) is a task civilian with a mana
pool that only tasks refill (40 at the deal, +20 per task), whose shared ability key (G) spends 40 mana on a 10 s float
(Speed II, silent for others, hidden from every instinct) that another living player's touch ends with a 10 s sanity
drain, and whose shop sells a parasol and a handkerchief that any holder can use.
橘雪莉 (`sparkdlc:sherry`, Tachibana Sherry, contributed in PR #206) is a task civilian with real sanity and 1.5x
stamina that earns coins and mana, deduces killers next to a corpse (推演, ability key G: a correct pick lights that
killer up for her for 5 s every 20 s, any other pick costs sanity), carries her own 巨力魔法 (Role Skill 2) and hands
out detective badges whose holder's killer lights up for 5 s every 40 s.
规划大师 Master Planner (`sparkdlc:planner_master`, contributed in PR #219 and rebuilt in review) is an ordinary task
civilian that earns 75 coins per task, spends 25 coins on the shared ability key (G) to add one native Wathe task to
the player under the crosshair within 32 blocks and in sight (or to itself), which never drains sanity, pays its
finisher 50 coins (25 outside the civilian faction) and 0.75 sanity and disappears after 60 s, sees the seconds until
its own next task, and sells a task slip that rerolls a player's tasks for whoever holds it.
It also adds the Fiend (`sparkdlc:fiend`), a neutral drawn only in rounds with 18+ players that only a
train fall can kill, that feigns death for 5 s 60 s after the round start and after each revival (and for 20 s after
any blocked kill) until it buys a timed Fiend Moment, and that a Vulture can kill by eating its fake corpse.
It also adds the Charon (`sparkdlc:charon`, 卡戎, PR #202), a neutral drawn from 8 players up that starts with
nothing: another player's lethal hit (never a forced kill, a train fall, a disconnect, a vanilla death or drowning)
opens a 1.5 s window instead of killing, and an ability-key press inside it refuses the death and, 1.5 s later, marks
the attacker with 瞥视 (dark red, seen through walls); the pardon is armed 60 s after the round starts and 5 s after
each block, and a press with nothing to refuse is a whiff that costs 15 s (PR #232). A
marked attacker's next lethal hit spends the mark and drops them into 10 s of feign death behind a fake corpse that
shows a civilian and an ordinary death. Its secondary key ferries a real corpse that died within 60 s, within 4 blocks
and in sight, for 50 gold and a 怜悯 mark (pale blue); a ferried body that is later bagged or eaten pays a second share
and marks whoever took it. A controlled Charon (stun, Fear, daze, Rift Gate) uses neither key, and a Knight duel blocks
the pardon. Its shop sells a 25 gold crowbar and, for 250 gold, the Soul Moment: the ferried dead whose ferried body is
still on the field are first asked whether they want to come back, and of those who accept, up to one per 6 players
comes back beside the Charon as a Lost Soul (`sparkdlc:lost_soul`, 迷失的灵魂, never drawn) in soul-fire particles,
with an empty derringer (reloads on a kill), a crowbar and a knife; nothing is charged if nobody accepts. The lights of the Charon's carriage go out for
3 s, the Charon and the souls see in the dark for the whole moment, and no instinct outlines a Lost Soul. The moment blocks every faction win until no player outside
it is alive, the Charon and the souls die together, and a round whose train clock runs out settles normally.
It also adds the Insider, a Team Jiahao member dealt beside the NoellesRoles Corrupt Cop when Team Jiahao is the
round's third faction and its member cap is at least 2 (the second seat is drawn uniformly from the enabled Insider,
狮身豪 and Sniper); the Corrupt Cop and that partner form Team Jiahao (嘉豪阵营, `sparkdlc:jiahao`) and win together.
It also adds 狮身豪 Sphinx Hao (`sparkdlc:sphinx_hao`, owner spec 2026-11-17), the other Team Jiahao partner: it
wins, co-wins and blocks wins exactly as the Insider does, has fake tasks and no coins, and pays and earns only 豪度值
(hao). It starts with a neutral master key and an empty "手"枪 (spring-fist hand gun); its shared ability key (G)
infects the player in its crosshair within 3 blocks (嘉豪病毒: 60 s opening cooldown, 10 s after each infection; the
victim privately reads 「你感觉自己有点豪」 15–25 s later), and its secondary key (N) opens 豪气冲天 (90 s opening
cooldown, then 30 s from the window's end): for 10 s it and every living infected player crawl on land, hidden from
every instinct, while 《Fade》 plays for every client; it earns (infected crawlers + 1) x 5 hao, and the window's end clears
every infection. Its shop sells 拳头子弹 for 10 hao; a loaded gun fires one fist 25 blocks whose hit is an ordinary
kill (a kill gives 3 s Glowing and 10 s Speed I; anything else +5 hao and 3 s Speed III).
It also adds the Sniper (`sparkdlc:sniper`, 狙击手, contributed in PR #245 and reworked in review), a further Team
Jiahao member that wins, co-wins and blocks wins as the Insider does. A drawn or forced Sniper occupies the team's
partner seat beside the Corrupt Cop. It starts with 0 coins, earns 50
per task, sells .30-06 rounds (25, unlimited) and a crowbar (25, one per round), gets SparkStrength's police tablet,
and carries the M1903A4: a five-round bolt-action rifle (60 s opening cooldown, 10 s after a shot) that raises a 1×–4×
scope while right-click is held and fires on left-click (owner 2026-12-05; until then it was a bow whose release
fired): one server-authoritative 50-block hitscan with Wathe's gunshot death reason.
Since 2026-11-04 the witch faction (`sparkdlc:witch`) and Team Jiahao (`sparkdlc:jiahao`) are real Wathe
`Faction` constants (WITCH, JIAHAO), declared in `fabric.mod.json` under
`custom."sparkdlc:native_wathe_factions"` and appended by SparkFactionAPI `0.1.6.0`; they are no longer
disguised as Wathe `NEUTRAL`. See "Native Wathe factions" under Runtime Invariants.
Since 2026-11-16 they form SparkFactionAPI's `third_faction` category: at most one of them per round, drawn before
Wathe's neutral pass and dealt from SparkWitch's lineups (the Murderous Witch stays a Wathe neutral). See
"Third-faction draw" under Runtime Invariants.
It also adds the Stowaway (`sparkdlc:stowaway`, 偷渡客, contributed in PR #178), a neutral drawn at any player count
that can buy a lockpick, disguise itself with a block texture, and whistle for coins. It never counts as alive
for a win and joins the winning side if it is alive at round end.
It also adds Schrödinger's Cat (`sparkdlc:schrodingers_cat`, 薛定谔之猫, contributed in PR #182), a neutral drawn at
any player count that never wins or blocks a win; the first death that really commits on it (after every protection)
turns it, 3 s later and where it fell, into its killer's side: Bewitched, Insider, plain killer or a random police role.
It also adds 泽渡可可 Sawatari Koko (`sparkdlc:koko`, contributed in PR #223, rebuilt in review and reworked on the
owner spec of 2026-12-04), a neutral streamer drawn at any player count with fake tasks, a mana pool on the Murderous
Witch's regeneration (+20 per task), 50 coins per task and one neutral master key: her tablet's LIVE section or her
shared ability key (G) spends 60 mana on a stream, one random server-run minigame (snake, pong or crossing) that pays
traffic per living Split Screen holder (50 each on success, 100 when the single-use lightstick made it hard, 25 on
failure, halved by the owner on 2026-12-05; success also lets her held instinct key show everyone for 15 s); a right-click on a corpse streams it once
(the body glows for everyone for 50 s, +100 traffic, +20 mana); her shop sells the Split Screen (25 coins; holders
watch her streams in a small window and her instinct key outlines them) and the lightstick (200 traffic); half the
win threshold unlocks a Speed III she switches with Role Skill 2, and she wins alone, live or not, while alive with
players / 4 × 100 + 500 traffic. She blocks nobody else's win.
It also adds the Magician (`sparkdlc:magician`, 魔术师, merged from main), a killer whose recorded puppet replays
its actions disguised as a chosen player.
It also adds the Dominator (`sparkdlc:dominator`, 支配者, contributed in PR #192), a killer whose shared ability key
(G) marks a player through walls and then forces that player to fire one shot along their own aim.
It also adds 夏目安安 Natsume Anan (`sparkdlc:natsume_anan`, contributed in PR #194, reworked in PR #21 and on
2026-12-04), a killer who earns hypnosis charges from four special tasks; her ability key spends one to hypnotise the
player under her crosshair or one picked in her inventory (blinded, no items or skills, losing sanity), her Role Skill
2 key spends 60 mana on Book Fangs, a 15-block wave of snapping books that hypnotises and slows whoever it bites and
then hands them her purple tasks, and her shop sells the 捣蛋鬼 (Mischief) pencil, a one-shot wall trap.
It also adds the Specter (`sparkdlc:specter`, 幽魂, contributed in PR #207), a killer whose ability key (G) marks a
player within 3 blocks and then makes them shriek (fear), and whose Role Skill 2 key opens the world-wide 30 s
Otherworld (里世界), in which its kills (any weapon) only land on low-sanity or cowardly non-killers and low-sanity
players get a Peachwood Sword that can hurt it.
It also adds 二阶堂希罗 Nikaido Hiro (`sparkdlc:nikaido_hiro`, 2026-11-11), a
killer whose ability key (G) casts 死亡回归 (Return by Death, 100 mana, first use 90 s in, 45 s cooldown from its
end): it records her position for 15 s; everyone she kills in that window only feigns death for 15 s each and then
dies for real, unless another player attacks her first, which revives them; an attack inside the window is cancelled
and returns her to the record point with 75 coins (none from a fellow killer), 5 s Glowing and a 10 s all-item
cooldown; whose passive
魔女化 (Witchification) grants a witch factor, Speed II and a derringer after enough kills; and whose shop replaces
the killer shop with a knife, lockpick, crowbar, Fire Poker, the Rope (`sparkdlc:rope`, a strangle from behind) and
the Noose (`sparkdlc:noose`, 2026-12-04, a trap hung under a block that lifts and strangles whoever walks under it).
She is a mana role on the Witch Maiden's numbers, never a Witch-skill role.
It also adds the Blind (`sparkdlc:blind`), a civilian whose screen stays black but for dim line art of the map's
blocks and who perceives people and things through sounds, helped by a White Cane, the Attune skill and a ComTac VIII
headset.
It also adds the Abyss Listener (`sparkdlc:abyss_listener`, 聆渊者), a witch-faction special accomplice that only a
Bewitched promotion (through the special-accomplice pool) or an admin force assigns; it is never drawn naturally.
It also adds the Potion Gunner (`sparkdlc:potion_gunner`), a witch-faction special accomplice that only a Bewitched
promotion (or an admin force) assigns; it fires four kinds of potion shell from a bound anti-tank launcher.
It also adds the Riftwalker (`sparkdlc:riftwalker`, 隙行者), a witch-faction special accomplice that only a Bewitched
promotion or an admin force assigns; its Rift Gates let the witches hide and travel between gates.
It also adds the Bewitched (`sparkdlc:bewitched`, 魔化使), a witch-faction member dealt at round start beside the
Grand Witch when the witch faction is the round's third faction, on every member-cap slot after hers (it replaces
Grand Witch recruitment); after 2 completed tasks it is promoted to an accomplice rolled from the special-accomplice
pool.
SparkFactionAPI owns shared faction contracts;
SparkTraits and NoellesRoles integrations stay behind compatibility Adapters.
SparkStrength and SparkAssist do not own SparkWitch gameplay.
Round-start subtitles are one short sentence per role (owner, 2026-10-25): Wathe shows `announcement.goal.<role>`
with one killer and `announcement.goals.<role>` with more, so both keys carry the same line; rules, costs and
cooldowns go in letters, skill descriptions and the SparkAssist guidebook (`roles/RoleGoalSubtitleTest` caps them).
The Seeker's console is the tablet (`sparkdlc:tablet`), matched as the registered item (`SparkDlcItems.tablet()`). The tablet is registered by
this mod itself, so the former "Seeker availability requires the tablet item" draw condition and the car-as-console
fallback are gone (they were constant in one mod); SparkStrength owns no Seeker gameplay. SparkWitch never sells or grants the tablet: SparkStrength
issues it free at round start to every tablet-eligible player (SparkWitch's `PoliceRoles` members and the witch
faction included) and, through a mid-round reconciliation pass, to players who become eligible later.

Current build baseline:

- Minecraft `1.21.1`
- Java `21`
- SparkWitch `2.0.0` (owner 2026-11-12: all five Spark mods share one version number)
- SparkFactionAPI floor `2.0.0` (native Wathe factions: the `sparkdlc:native_wathe_factions` declaration,
  `bindRoleFaction`, `FactionDefinition.neutralAligned` / `dealtInWatheNeutralPool`, first shipped as `0.1.6.0`; the
  third-faction draw, `FactionCategory.THIRD_FACTION`, `registerThirdFactionLineup` and the third-faction settings,
  in the 2.0.0 jar rebuilt on 2026-11-16; re-pinned 2026-11-18 in `build.gradle` `compatibilityBaselines`, sha256
  `6eac3fc345a7…`, built from SparkFactionAPI `633126a`: the 狮身豪 payload-policy rows plus Fabric Loader 0.17.2,
  so its `fabric.mod.json` asks for `fabricloader >=0.17.2`). Every `0.1.5.13`+ feature (two-row limited inventory,
  `inventory/LimitedInventoryRows`, settlement exclusions) is therefore present, so SparkWitch no longer detects the
  inventory version and registers settlement exclusions directly.

## Read Order

1. `CONTEXT.md`
2. The live owning Module and its direct callers

## Current Ownership

- `api/`: the only public downstream SparkWitch Interface.
  - The former `client/api/SecondarySkillKeyApi` facade (2026-10-07; dissolved in stage 3, its callers register a lambda handler through `client/skill/SecondaryAbilityRegistry.register` and use `SecondaryAbilityController.secondaryKeyText`) was the cross-mod seam onto Role Skill 2
    (key N): `static boolean register(Identifier roleId, Runnable onPressed)` (false, no throw, when the role already
    has a handler; null arguments throw NPE) and `static Text boundKeyText()`. It adapts the Runnable into
    `client/skill/SecondaryAbilityRegistry.tryRegister`, so a press fires on the client thread only while the local
    player's raw Wathe role id matches on a confirmed SparkWitch server; the caller's server validates. SparkStrength
    reaches it by reflection (FQCN and both signatures are frozen) for the NoellesRoles Vulture's Super Curse
    (秃鹫超级骂), whose C2S id `sparkdlc:vulture_super_curse` sits next to `sparkdlc:demon_hunter_sniff` on
    the Control Expert stun, Seeker session, Riftwalker session and Grand Witch Fear deny-lists (Fear blocks every
    SparkStrength role skill since the owner's 2026-10-07 decision, the Sniff included). The NoellesRoles
    Spiritualist's Wraith possession (灵界行者附身冤魂) is its second consumer: its start id
    `sparkdlc:spirit_possess` sits on the same four deny-lists, while `sparkdlc:spirit_possess_exit` stays
    allowed everywhere.
  - The former `client/api/WraithViewerApi` facade (2026-10-07; dissolved in stage 3, its caller uses `client/render/WraithViewerGates.add`) was the cross-mod seam that reveals Wraiths to
    add-on viewers: `static void addViewerGate(BiPredicate<PlayerEntity, PlayerEntity>)` (gates are OR'd, a throwing
    gate is dropped, null throws NPE). `client/render/WraithViewerGates.revealsBody` asks the gates only for an active
    Wraith (promoted ones included) other than the viewer itself, and `WraithEntityInvisibilityMixin` then draws that
    body translucent like a spectator's view. It reveals the body only: held items, outlines, instinct colour, name
    tags and aim pass-through keep the ordinary-viewer rules. SparkStrength reaches it by reflection (FQCN and the
    JDK-only signature are frozen) so a living NoellesRoles Spiritualist sees every active Wraith.
  - The former `client/api/BlindViewApi` facade (2026-10-18; dissolved in stage 3, its caller uses `BlindSeeThroughOutlines.add`) was the cross-mod seam for see-through outlines
    the Blind should see: `static void addSeeThroughOutlines(Consumer<ObjIntConsumer<Box>>)` (null throws NPE;
    sources are never removed, except one that throws, which is dropped with that frame's boxes after one warning).
    `client/role/civilian/blind/render/BlindSeeThroughOutlines` calls every source once per frame (until the cap is reached) on the
    render thread, only while
    the local Blind's echo frame is actually shown (never on the black fallback, never for other players). Sources
    report world-space boxes as `(box, 0xAARRGGBB)` and only write to the sink while called (later writes are
    dropped); null boxes, non-finite coordinates and alpha 0 are skipped, with at most 512 boxes per frame.
    SparkStrength reaches it by reflection (FQCN and the erased JDK-only signature are frozen) for its repair-mode
    tripped breakers and engine-sabotage units, which it otherwise draws at `WorldRenderEvents.LAST`, under the echo
    pass; it never reports the saboteur junction boxes or the admin configurator view.
  - `client/scope/ScopeSettingsEditor` (2026-10-19; the former `client/api/ScopeSettingsApi`, moved into the scope feature in stage 3 with the same members) is the seam for SparkAssist's
    SparkDLC settings screen, which draws the three scope settings with its own widgets. JDK-only, all static: mode
    (`scopeMode()`, `setScopeMode(String)`, `scopeModes()`, `defaultScopeMode()`, serialized names), lens resolution
    (`lensResolutionPercent()`, `setLensResolutionPercent(int)`, `int[] lensResolutionChoices()`,
    `defaultLensResolutionPercent()`), scoped sensitivity (`scopedSensitivityPercent()`,
    `setScopedSensitivityPercent(int)`, `scopedSensitivityMin/Max/Step()`, `defaultScopedSensitivityPercent()`),
    `pictureInPictureSuppressed()` (PiP selected but `ScopeClient.effectiveMode()` renders Full-Screen Zoom) and
    `save()`. It drives the same `ScopeSettingsStore` value as Options → Accessibility; setters are live-only
    (`ScopeSettingsStore.apply*`), clamp and snap like the file, and ignore an unknown mode or lens step; only `save()`
    writes the file. The first call loads the file, so it is safe before `ScopeClient.register()`. SparkAssist reaches
    it by reflection (FQCN and signatures are frozen).
  - The former `client/api/MiniWitherSkinSettingsApi` facade (2026-11-02; never called, removed in stage 3: use `MiniWitherSkinUi` / `MiniWitherSkinScreen`) was the cross-mod seam for a later
    SparkAssist SparkDLC page over the Mini Wither skins (not wired in SparkAssist yet). JDK-only, all static:
    `skinIds()` (first `""` = vanilla), `skinDisplayName(String)`, `selectedSkin()`, `selectSkin(String)` (applies and
    saves at once; only `""` or a listed id), `reloadSkins()`, `openSkinsFolder()`, `statusText()` (translated) and
    `Object createScreen(Object parent)` (the `MiniWitherSkinScreen`, parent a `Screen` or null). FQCN and signatures
    are frozen once shipped.
  - Add-on gun world hits (2026-10-07, frozen names and signatures, called directly by the Serial
    Killer pistols, which extend Wathe's `RevolverItem` but fire through
    `sparkdlc:serial_pistol_shoot`): client `SparkRoleApi.preferNearerGunWorldTarget(PlayerEntity, HitResult,
    double)` adds the Seeker device step that `mixin/seeker/SeekerGunTargetMixin` wraps inside `RevolverItem#use`
    (the Wraith pass-through and Magician puppet pick already sit on `RevolverItem.getGunTarget` itself); server
    `SparkRoleApi.hitGunWorldTarget(ServerPlayerEntity, Entity, ItemStack, double)` runs the gun's non-player
    target where Wathe's receiver records the shot, through `MagicianPuppetHits.onAddonGunShot` and
    `SeekerDeviceHits.onAddonGunShot` (revolver rules with the caller's range, capped at 65; a device break is
    recorded as `REVOLVER`). The caller finishes such a shot as a miss. `SparkRoleApi.isBoundKillerTargetingVendetta(
    PlayerEntity, PlayerEntity)` (`VendettaInteractionService`'s rule) lets the pistols' own alive check accept the
    shooter's bound active Vendetta, so `killPlayer` resolves its terminal death as under a revolver shot.
  - Shield pierce seam (2026-10-07, frozen names and signatures, server thread only):
    `SparkRoleApi.tryPierceShieldLayer(PlayerEntity, PlayerEntity, Identifier)` is for a shield layer of another mod
    about to stop a kill: true spends one pierce of the classic attack running on that victim, the attack's one
    budget, which every layer of this mod spends too (`ClassicProtection.pierceNativeLayer`: the attack's own pierce,
    such as the AXMC's round, raised by the pierce floors, such as the Dream's strength); the caller then spends its
    layer and lets the same kill go on. Its killer and reason are no longer compared (2026-12-03: one budget per
    attack), and this mod's own layers no longer call it. `SparkRoleApi.piercingShotAmmoId(PlayerEntity, PlayerEntity,
    Identifier)` returns the round id of the AXMC shot being settled against exactly that victim, shooter and
    `wathe:gun_shot` (`"fmj"` or `"ap"`, `UsecAmmoType.id()`, read from the round's `UsecShieldPierce` scope, which
    only names the round) and spends nothing; null for every other kill. Both fail closed (false / null) for nulls,
    outside a classic attack and outside the exact scope. The facade exposes the round, not a price: the Democracy
    Shield's 10 / 25 points live in `BodyguardRules`, next to its sword and TR shell costs.
  - Raven Form crow seam (2026-10-21, frozen names and signatures, called directly by the knives,
    the tomahawk and the bomb drone; plan v2 §2.5): `SparkRoleApi.isBlackRavenCrow(Entity)` (side-neutral, lets a client gate that
    accepts only players send the attack); server `SparkRoleApi.crowMeleeStandIn(ServerPlayerEntity, Entity, double
    reach)` returns the owner of a crow the attacker may hit within reach + 0.5 (lag-compensated, clear line) and arms
    the owner substitution (`BlackRavenCrowHits.addonMeleeStandIn`), so the add-on runs its own player path on the
    Black Raven without its own body-distance check; null otherwise, also when SparkFactionAPI shields the owner from
    the attacker for `wathe:knife` (the frozen signature has no action; callers still check their own). `SparkRoleApi.killCrowsInBlast(ServerWorld,
    Vec3d, double radius, ServerPlayerEntity killer, Identifier deathReason)` kills the owner of every crow in the
    closed sphere that the shared blast cover reaches from the centre (`BlackRavenCrowHits.onBlast`, the M67 measure,
    `GrenadeBlastService.targetCover` since 2026-11-27; the reason passed through as the same instance; an owner
    SparkFactionAPI shields from `killer` for that reason is skipped) and returns the count. Not an API:
    `BlackRavenCrowTargets.deviceSquared(ServerPlayerEntity, Vec3d, Vec3d)` lowers its
    own device distance to the nearest Bomber drone (`DroneWeaponHits.nearestDroneSquared`; a direct call since stage 3,
    before that SparkStrength's `@Pseudo` `DroneSparkWitchCrowTargetsMixin` at RETURN).
- `role/civilian/apprentice/`: Apprentice instinct and ability runtime, plus the 2026-10-06 buff (owner decisions
  D1–D10, numbers in each ability class):
  - Dealing (owner, 2026-11-11): no 24-player minimum and no 1-per-8 quota. Her appearance condition is always false,
    so she is never one of Wathe's once-each special civilian picks; `mixin/role/civilian/apprentice/ApprenticeCivilianPoolMixin` wraps every
    `addRole` in `ScoreboardRoleSelectorComponent.assignCivilians` and `ApprenticeCivilianPool.chooseSeatRole` turns
    each plain-Civilian fallback seat (every special civilian already dealt, or a group seat Wathe gave up) into an
    Apprentice on a 50/50 coin while she is enabled (a disabled Apprentice draws no random number). She can appear
    several times; no witch dealing pass deals her (the old `WitchRoleAssignmentService` / `WitchRoleCounts` are gone
    since 2026-11-16, and the witch third-faction lineup never names her). `/wathe:forceRole` still works.
  - `ApprenticePlayerComponent` (`sparkdlc:apprentice_player`, `NEVER_COPY`, appended last in the CCA list) keeps the
    buff's state out of the frozen `sparkdlc:player` packet. Only the Clairvoyance exposure timer syncs to everyone;
    tasks toward graduation, the Purify cooldown, the two Swift Step recharge timers, the Mighty Force forfeit flag and
    the Healing fear ward sync to the owner only: a write to them sends its packet to the owner alone
    (`syncPrivate()`, 2026-11 review pass; a broadcast carrying zeros still told every tracking client who is the
    Apprentice and whom her Healing aura warded), and only the exposure timer's own changes broadcast. While an
    exposure runs, owner-only syncs still go to everyone. Apprentice-only fields clear themselves once the role changes;
    `ApprenticeFeatureService` clears everything on role assignment, `ResetPlayer` and round finalize.
  - Graduation (D2): the second completed task as Apprentice (`TaskComplete`) raises her natural mana to cap 150 and
    1 per 2 s through the graduated overloads of `WitchManaRules` (the role-only signatures are unchanged), widens
    Murder Sense to 30 blocks, and unlocks Purify.
  - Purify (D3, `abilities/purify/PurifyAbility`): the secondary key (`client/role/civilian/apprentice/ApprenticeClientModule`)
    sends the empty `sparkdlc:use_apprentice_purify` (`net/UseApprenticePurifyC2SPayload`, registered by
    `ApprenticeFeatureService`, in the Control Expert stun, Seeker session and Rift session deny-lists, not in Fear's).
    It is not in `WitchSkillRegistry`, so the random draw never deals it. 30 mana, 20 s own cooldown
    (`cooldown/provider/RoleForcedCooldowns#apprenticePurify`, appended last), aim within 6 blocks
    (`GrandWitchTargeting.findTarget(caster, requested, range)`), else herself if she carries a factor.
    `WitchFactorService.purify` removes the factor without refunding quota; success pays her 30 mana.
  - Spell-proof (D4/D8): `GrandWitchFearService.isPlayerFeared` = `isPlayerUnderFear` minus
    `ApprenticeFearExemption` (the Apprentice, or anyone with a Healing fear ward); the shop keeps
    `isPlayerUnderFear`, and Fear's sanity drain is unchanged. Client outline suppression drops Fear for exempt
    viewers and Obscure for the Apprentice; `WitchInstinctPolicy` answers her own skill outlines before Obscure.
  - Magic Resonance (D1, `ApprenticeResonance`): skill-use success in `WitchSkillUseService`, Grand Witch shop spells,
    Rift Gate placement, entry and exit report casts; a living witch-faction member or Murderous Witch within 24
    blocks of a living, non-spectator Apprentice gives her a private purple ripple and resonance sound there.
  - Mighty Force misfire (D5): pre-hit faction snapshots like the Swordfish stab; Wathe `KILL_SHOOTER` kills her with
    `wathe:shot_innocent` (no killer), `PREVENT_GUN_PICKUP` forfeits Mighty Force for the round.
  - Mighty Force inside a Taotie (2026-10-30): Fabric's `AttackEntityCallback` fires before vanilla's spectator check,
    so the strike gate (`hasLiveMightyForce`, shared by the player and Partygoer paths) refuses a spectator or
    Taotie-swallowed Apprentice; activation also refuses while swallowed (`message.sparkdlc.skill.unavailable`, no
    mana spent). A window started before the swallow keeps ticking and works again once she is released.
  - Swift Step (D6) has two charges with independent 20 s recharges and registers no cooldown; the shared cooldown is
    set only when no charge is left. Clairvoyance (D9) exposes her to every living viewer for 10 s.
- `role/civilian/piggod/`: Pig God chase, psycho, sound, economy, and rules.
- `role/civilian/prophet/`: passive Death Sense (world-wide corpse pulse every 60 s; skips Scavenger-hidden bodies and,
  per owner decision, SparkTraits Depression fake-death bodies via `SparkTraitsApi.isFakeDeathBody` and Magician
  decoys via `MagicianDecoyBodies`; a pulse that skipped a decoy says so on its action-bar line, 2026-10-07 D8), the
  owner-only `sparkdlc:prophet_player` component (permanent highlight set, necrology,
  Prophecy records), the Prophecy skill registration, and economy. The client outline
  lives in `client/hooks/ProphetCorpseHighlightClientHooks`.
  - The bound Necrology (`sparkdlc:prophet_necrology`): `ProphetNecrologyItem`, the binding rules
    `ProphetNecrologyRules`, and the lifecycle `ProphetNecrologyLoadoutService` (grant on assignment,
    one-copy restore from `ProphetRuntime.tick`, deletion on death, reset, round end, and the Prophet's stale
    match; since 2026-12-01 never on role loss). Its mixins live in `mixin/role/civilian/prophet/` (death drop, item drop, slot click, decorated pot), parallel to
    the Black Raven ledger's; a Fabric `UseEntityCallback` refuses handing it to item frames, armor stands and
    allays, and `DecoratedPotBlockProphetNecrologyMixin` makes a decorated pot answer
    `SKIP_DEFAULT_BLOCK_INTERACTION` so the pot never takes it and the book still opens; hand hiding is the
    NoellesHiddenEquipmentRegistry registration. The empty
    `net/OpenProphetNecrologyS2CPacket` opens the read-only two-tab book
    `client/role/civilian/prophet/ProphetNecrologyBookScreen`, which reads only `sparkdlc:prophet_player`.
  - Prophecy flow: the ability key's Prophet branch (`client/role/civilian/prophet/ProphetClientModule`, before the
    generic fallback) sends `net/RequestProphecyC2SPacket`; `ProphetProphecyService` checks role, life,
    Fear and the shared skill cooldown, opens a nonce/match-bound `ProphetProphecySessions` entry and
    sends `net/OpenProphecyS2CPacket` (dead names only); `client/role/civilian/prophet/ProphetProphecyScreen` answers
    with `net/ConfirmProphecyC2SPacket`, which the server re-validates (`ProphetProphecyRules`), records on
    the owner-only component, then charges 50 coins and cools down 30 s. The answer is one of the 11 fixed
    `ProphetDeathCauseGroup` groups; its table maps death-reason ids by string and sends unknown ids to OTHER. Every
    `sparkdlc:` death reason needs an owner-picked entry: the local `ProphetDeathCauseGroupTest` collects them from
    `SparkDlcDeathReasons`, the `death_reason.sparkdlc.*` lang keys and every `*DEATH_REASON*` constant, and fails
    on a missing one. The responsible player is the Judge attribution's actor, else the killer; a self-kill counts as
    no killer. Each ledger death carries a serial;
    a Prophecy record made against an earlier death of the same victim (revived, then killed again) is
    treated as fresh. Never in the Witch skill panel;
    both C2S ids are in the Control Expert stun and Seeker remote-view deny-lists.
- `role/civilian/saint/`: the Saint (`sparkdlc:saint`, 圣徒), rebalanced by the owner on 2026-11-28; every number is
  in `SaintRules`. She has no active skill and no key any more (she left `SparkDlcRoleRegistry.isRegisteredSkillRole`,
  the shared skill packet and `WitchPlayerComponent.serverTick`; the forced-cooldown store `sparkdlc:saint_hellfire`
  is gone).
  - Protection: only Voodoo (`noellesroles:voodoo`) is refused, at HEAD of Wathe's 5-arg `killPlayer`
    (`mixin/role/civilian/saint/GameFunctionsSaintProtectionMixin`, default priority and order, with its pass-through
    cases unchanged). Kills by good players are no longer refused.
  - Passive Hellfire (`SaintFeatureService.afterKill` on `KillPlayer.AFTER`): any other player who kills her, of any
    faction, burns for `coins / 50 + 5` seconds (`SaintRules.hellfireTicks`); the Grand Witch is immune
    (`SaintRules.isKarmaImmune`); no killer, nobody burns. The coins are read in a phase ordered before the default
    phase of that event (`sparkdlc:saint_death_balance`), because the Plunderer trait's listener, registered earlier,
    takes coins from the victim. It fires on every `KillPlayer.AFTER` of a Saint, a death Last Stand then intercepts
    included. The lock itself is still called Karma in code: `SaintKarmaService.inflict` starts it once (a longer one
    already running is kept), rings the bell, sends `message.sparkdlc.saint.hellfire.received` and returns false only
    for an immune role; `SaintKarmaState` (world component, by UUID, round-scoped) holds the ticks left and drops the
    entry when they run out; `SaintKarmaRuntime` keeps every carried item on cooldown through
    `SaintKarmaCooldownService` and mirrors the countdown to the owner (`SaintPlayerState`). Nothing re-triggers it:
    the round-long mark and its triggers (later kills, poison-needle hits, bomb passes, the Bomber's longer value) are
    removed. `SaintPlayerState` keeps the layout of the shared player sync packet (the two former Hellfire timers are
    written as 0 and skipped on read); its NBT keys `SaintHellfireCooldownTicks` / `SaintHellfireActiveTicks` were
    round-scoped and are no longer written or read.
  - Guns: she is no longer added to Wathe's gun-pickup ban, so Wathe's ordinary rule for an innocent applies. Her
    bullet never kills (`SaintGunShotService`): a kill credited to her raw role with a bullet's death reason
    (`wathe:gun_shot`, which every gun of `wathe:guns` and the rifles use, or `noellesroles:demon_hunter_shot`) is
    cancelled on the alive branch's `changeGameMode(SPECTATOR)` call of the 5-arg `killPlayer`
    (`mixin/role/civilian/saint/GameFunctionsSaintGunShotMixin`, `@Inject` `order = 1050`, pinned in
    `verifyUpstreamMixinSelectors`), and the victim is rooted for 60 ticks (`HunterPlayerComponent.applyRoot`: the
    trap's root alone, no fracture, Bone Setting untouched, the longer root wins) and gets vanilla Glowing for 200
    ticks. The place is the contract: every `@WrapMethod` pre-call, HEAD veto, `KillPlayer.BEFORE` listener, psycho
    armour, the Specter shield, Tofana (one instruction earlier) and Last Escape (default order) run first, so what
    would have stopped the kill stops the shot too and pays what it always pays; the Cat's takeover (order 1100) and
    Hiro's fake death (order 1200) come after and never see it, because they act only on a death that commits. The
    same mixin wraps both `stopPsycho()` calls so a victim in psycho mode keeps it. The shot the Dominator forces
    (`DominatorForcedShotScope.isFiring`) is the Dominator's kill and stays lethal. In Wathe's gun receiver
    (`SaintGunShotReceiverMixin`, chaining `@WrapOperation`s like the Judge's and the Dominator's)
    `ShouldPunishGunShooter` answers cancel for a Saint shooter without asking the listeners (no backfire, no
    innocent-shot punishment, no custom punishment) and the mood loss is skipped; the receiver's HEAD vetoes, the
    click, record, derringer state, sound, muzzle flash and cooldown are untouched. The shotgun and the Demon Hunter
    pistol never punish their shooter; the Serial Killer pistols and the Bandit revolver only fire for their own role.
  - Dropping (`SaintGunDropService`): a living Saint in a running round can throw the selected stack when it is in
    `wathe:guns` (never the Dominator's marked forced-shot revolver), with the drop key only. Server:
    `mixin/role/civilian/saint/ServerPlayNetworkHandlerSaintGunDropMixin`, a `@WrapMethod` on `onPlayerAction` with
    priority 1100, outside Wathe's default-priority wrapper that swallows drops while the train HUD is on and inside
    the Last Escape click lock (2000); it performs `ServerPlayerEntity#dropSelectedItem` itself, so the item entity
    keeps the stack's components and names her as thrower, and Wathe's pickup rule keeps her from taking it back; a
    drop the server will not perform (Dominator sequence, carried by the Partygoer) resyncs the inventory. Client:
    `client/role/civilian/saint/SaintGunDropClient` answers Wathe's `ShouldAllowSuppressedKey` for the drop key, with
    no screen open. Inventory-screen drops (Q over a slot, dragging out) stay refused by Wathe.
  - HUD (`client/hud/SaintHudRenderer`, drawn by `RoleHudDispatcher`): the Saint sees the seconds her killer would
    burn now (`hud.sparkdlc.saint.hellfire.passive`, from her own synced coins); a burning player sees the countdown
    (`hud.sparkdlc.saint.hellfire.burning`).
  - Economy and shop (`SaintEconomyService`, `SaintShopService`): unchanged, 0 coins at the start, +50 per task, the
    Holy Flash.
  - `flash/`: the Holy Flash (`sparkdlc:holy_flash`) item, thrown entity,
    owner-only component, victim targeting, inventory rules, and lifecycle;
    its no-drop mixin lives in `mixin/role/civilian/saint/`.
- `role/civilian/perfumer/`: private scent marks, cologne healing, corpse mood,
  outlines, shop, and economy. Its five items (Perfume Essence, Cologne, Cooling Oil, Aroma Orb, Zephyr Perfume)
  work for whoever holds them (owner 2026-11-30): the use gates read no role, and the essence's mark, its promotion
  and both player outlines follow the player who applied it; the corpse outline, the corpse sanity drain and the shop
  stay the Perfumer's.
- `role/civilian/orthopedist/`: Bone Setting (`OrthopedistSkillService`, `OrthopedistRules`, the 25% cheaper sprint
  drain in `mixin/role/civilian/orthopedist/`), the per-player `OrthopedistPlayerComponent` (`sparkdlc:orthopedist`,
  on every player), and since the owner's 2026-11-28 buff an economy and a shop.
  - Economy (`OrthopedistEconomyService`, wired in `event/RoleEvents` next to the Perfumer's): `CanSeeMoney` ALLOW for
    the raw role, balance 0 on assignment, +50 per finished task. Unlike the Perfumer it pays no Impostor trait holder
    (that trait pays its holder's task income itself, the rule of the newer role economies).
  - Shop (`OrthopedistShopService`, a `BuildShopEntries` listener gated on the widened `isRole`): one entry,
    `orthopedist_exoskeleton`, the Exoskeleton (`sparkdlc:exoskeleton`, 外骨骼) for 75 coins, no stock limit, through
    the Charisma discount. The item is hidden in other players' hands (`NoellesHiddenEquipmentRegistry`), like the
    Cologne.
  - Exoskeleton (`ExoskeletonItem`, `ExoskeletonService`, `ExoskeletonRules`), leg equipment since 2026-12-04 (owner:
    "外骨骼改为腿部装备。穿戴一次即可获得全部效果", then "耐久为 100，护甲为 3 点"; until then it fitted up to 2 invisible
    layers). A legs-slot `Equipment`, not an `ArmorItem`, so nothing of it is drawn on the body. Right-click in hand wears
    it (vanilla's equip swap, which also swaps out whatever the legs slot held), and the inventory's legs slot takes it
    like any leggings. Right-clicking another player within 3 blocks and in sight puts it on that player's legs
    (`ExoskeletonService.fit`): user and target must be playing, alive and not spectator or creative, and a target who
    already wears one, or wears anything else on the legs, is refused (nothing is ever taken off them); every refusal
    spends nothing and tells the user why. Any holder may use it.
    - Armour: 3 vanilla leg armour, no toughness, durability 100 (`ExoskeletonRules.ARMOR` / `DURABILITY`, the item's
      default attribute modifiers under its own id, set in `SparkDlcItems`), so for the body-health pool it is leg
      armour for both legs; `WornOnlyByBodyDamage`, so only body damage wears it, and a worn-out one breaks.
    - Effect: `ExoskeletonService.takesEffect` = an Exoskeleton in the legs slot of a playing, living player
      (`GameFunctions.isPlayerPlayingAndAlive`; Wathe's kill leaves the inventory, so a dead spectator still wearing one
      gets nothing). It reads the item and the round, never the role. A Last Stand survivor simply keeps wearing it.
    - Stamina: one temporary modifier `sparkdlc:exoskeleton_stamina` on Wathe's tracked `max_sprint_time`,
      `ADD_MULTIPLIED_BASE` 2 (`ExoskeletonRules.STAMINA_BONUS`: three times the role's base maximum, what two layers
      gave before; the Excellent Physique total multiplier applies on top). `OrthopedistPlayerComponent`'s server tick
      rewrites it whenever `takesEffect` changes (put on, taken off, broken, death, round end, after a load); taking it
      off also lowers a finite maximum and clamps the live stamina. A role with infinite stamina carries it without
      effect, as Wathe never reads the attribute then. The component no longer holds any Exoskeleton state; the former
      saved `ExoskeletonLayers` key is ignored.
    - Fracture: `HunterPlayerComponent.serverTick` passes `ExoskeletonRules.fractureTickStep(takesEffect)` to
      `HunterInjuryState.tick(int)`, so a wearer's fracture layers lose 2 ticks per tick (a 60 s layer lasts 30 s, and
      layers gained before it was put on run down at double speed from then on). The root is not shortened.
      With health mode on a trap adds no layer (it fractures a leg and the foot on its side, see Body conditions in
      `CONTEXT.md`) and limb fractures do not heal by time, so this is inert there; the skill then counts and heals
      limb fractures, feet included, legs first, then feet, then arms (`OrthopedistFractures`).
    - The Undercover's blackout look (`UndercoverService.maintainBlackoutLook`) replaces the legs slot with its leather
      while it lasts and gives the saved piece back afterwards, so a worn Exoskeleton pauses for that time (the cap
      drops and stamina above it is lost, as when it is taken off). Effects that empty a whole inventory (the Final
      Moment / Loose End conversion, `WraithConversion`, `DualFacedService`, `PathogenReviveService`) take it like any
      other item.
    - A right-click that hits no player (a miss, a corpse, a replay figure) falls through to `use` and puts it on the
      user; that spends nothing, and it can be taken off in the inventory.
  - Black Raven disguise (`OrthopedistDisguiseAdapter`): money visible, shop whitelist `orthopedist_exoskeleton`
    (native entry only), task income `OWN_ROLE`.
- `role/civilian/demonhunter/`: the NoellesRoles Demon Hunter (`noellesroles:demon_hunter`, 猎魔人). NoellesRoles
  owns the role, the pistol item (`noellesroles:demon_hunter_pistol`, bullets in `noellesroles:bullets`), the shot
  receiver and the frenzy list (`DemonHunterPlayerComponent`, the through-wall highlight); the mod adds the Sniff
  skill (`DemonHunterSniff*`, `sparkdlc:demon_hunter_sniff`) and, since the owner's 2026-11-28 spec, reworks the
  pistol (`DemonHunterPistolRules` pure decisions, `DemonHunterPistolService`, mixins in
  `mixin/role/civilian/demonhunter/`). "Frenzy" (疯魔) is any Wathe psycho: `DemonHunterPistolService.isAnyoneFrenzied`
  (a living player of the round with psycho ticks left) is the one definition, because `isPsychoActive` counts the
  public psycho only.
  - Carried all round. `assignForRole` (the `RoleAssigned` listener in `event/RoleKitEvents`, round start and
    mid-round alike) puts a pistol with 0 bullets in the first free hotbar slot unless one is carried, and takes it
    back from a player the role map moves away from the Demon Hunter (it remembers who was assigned; cleared in
    `PlayerRoundReset`). Nothing else removes it before the round reset: for a player whose raw role is the Demon
    Hunter, `DemonHunterPistolShotMixin` keeps the stack at 0 bullets where NoellesRoles removed it after the last
    bullet, and `DemonHunterFrenzyListenerMixin` (`ON_PSYCHO_END`, `lambda$registerEvents$12`) and
    `DemonHunterComponentTickMixin` (`DemonHunterPlayerComponent#serverTick`) skip NoellesRoles' `removePistol`.
    NoellesRoles' `ResetPlayer` listener still removes it. Leftover bullets stay.
  - Ammunition comes only from a frenzy start: NoellesRoles' `ON_PSYCHO_START` listener adds 2 bullets to a carried
    pistol (a hunter without one and without another gun still gets a fresh pistol with 2). A frenzy already running
    when the role is assigned adds nothing.
  - No cooldown during a frenzy. The receiver's 10 s is skipped when anyone was frenzied at the shot (read before the
    kill, so the shot that kills the last frenzied player counts), and the 5 s NoellesRoles puts on a pistol it
    hands out at a frenzy start is skipped (`lambda$registerEvents$10`). A shot with nobody frenzied keeps the 10 s;
    a cooldown already running when a frenzy starts is not cleared.
  - Frenzied hit: a shot whose player target has psycho ticks left gives its bullet back, into the stack that fired
    (so the last bullet leaves 1, not an empty pistol). A Jester target is left to NoellesRoles' own Jester refund,
    so a shot never returns two bullets. A Magician puppet is not a player: only the Jester puppet refund
    (`MagicianDemonHunterRefundMixin`) exists.
  - The shot rules (cooldown, refund) apply to whoever fires; the keep rules only to the raw Demon Hunter role. A
    Coroner's loaned pistol (`CoronerLoanedGear`) keeps its own grant / take-back lifecycle; a refunded bullet goes
    into the loaned stack and leaves with it.
  - Ground guns. The pistol is in `wathe:guns`, and Wathe's pickup rule refuses a gun to a player who has one.
    `DemonHunterGunPickupMixin` (`@WrapMethod` around `ItemEntity#onPlayerCollision`, so Wathe's HEAD handler and
    every HEAD veto of the mod run inside it) opens a window for a Demon Hunter touching a gun other than the
    pistol, in which `DemonHunterHeldGunMixin` hides that hunter's pistols from `PlayerInventory#contains(Predicate)`.
    A second real gun, a pistol held on the cursor and every other condition refuse as before. A hunter can
    therefore hold the pistol and a revolver; Wathe's client gun-drop notice (`GunDropPayload`) removes the first
    `wathe:guns` stack locally while the server drops the revolver only, so
    `client/mixin/role/civilian/demonhunter/GunDropKeepsDemonHunterPistolMixin` makes that client removal skip the
    pistol.
  - Text: the pistol's tooltip lines the rework made wrong are pointed at `tip.sparkdlc.demon_hunter_pistol.*`
    (`DemonHunterPistolTooltipMixin`), and the welcome goal line at `announcement.goal(s).sparkdlc.demon_hunter`
    (`util/UpstreamTextKeys`); NoellesRoles' own keys are never redefined.
- `role/civilian/tarotreader/`: divination shop, one-shot selection sessions,
  faction-count snapshots, purchaser-only reading results, and economy. Client
  presentation (faction-count HUD, reading slip, reading log, selector ledger)
  lives in `client/role/civilian/tarotreader/`, `client/hud/Tarot*`, and `client/role/civilian/tarotreader/`.
  - Five count buckets in HUD order (`TarotReaderRules.FactionBucket`): Civilian, Killer, Neutral, Witch
    (`sparkdlc:witch`) and Jiahao (`sparkdlc:jiahao`: Insider and Corrupt Cop, owner D5 2026-11-04; 狮身豪 too
    since 2026-11-17, by its faction id).
    `classifyFaction` buckets by SFA faction id first and falls back only to the built-in Wathe constants,
    compared by identity: never a `switch` over `Faction`, whose WITCH/JIAHAO constants SFA appends at runtime;
    any other constant has no bucket. `staticBucket` (selector grouping) still reads only the registered base faction.
  - `tarot_divination_snapshot` is five VarInts in that order (jiahao appended last), so client and server jars
    must match. The HUD table has five rows; the identity selector has six jump tabs (Jiahao before Special). Team
    Jiahao's colour comes from SFA, falling back to `InsiderRules.TEAM_JIAHAO_COLOR` (0xFFC125) when unregistered.
- `role/killer/ninja/`: parry, dark-kill bounty, shop, and death cleanup. The parry is the shield
  `sparkdlc:ninja_parry` of the attack core (`NinjaFeatureService.answerHit`, one rule in both damage modes, asked in
  classic mode by its `KillPlayer.BEFORE` slot through `ClassicProtection.before`). The dark-kill bounty is judged at
  the attack: for a bleed-out, whether the Ninja was in the dark when the wound was dealt (`WoundFacts`), not at the death.
  - Focus (专注, the second skill, PR #21, owner design; `NinjaSecondSkill`): the Role Skill 2 key (a
    `SecondaryAbilityRegistry` handler in `SparkDLCClient`) sends the empty C2S `sparkdlc:use_ninja_second_skill`.
    Ready 60 s after the Ninja role is assigned, then a 45 s cooldown counted from each use (the hold included).
    Refused for a non-Ninja, outside an ACTIVE round, dead, stunned (`ControlExpertStun.isStunned`), held
    (`NinjaGrappleService.isHeld`), NoellesRoles-silenced or SparkTraits role-skill blocked (all silent), then by
    Fear (`GrandWitchFearService.denyRoleSkillIfFeared`); on cooldown it says the seconds left. Use discards the grappling hook and the active item and holds the Ninja in place for
    10 s: the client through the shared Control Expert input lock (`ControlExpertStatusComponent.inputHold`, so
    `isStunned` answers true and every stun consumer, the Ninja's own skills included, treats the hold as a stun),
    the server by pulling the player back to the anchor each tick. When the hold ends it clears the parry window, the
    parry cooldown and the kunai item cooldown and grants Speed V for 10 s. Leaving the round, death or losing the role
    releases the hold without the reward; a disconnect ends the hold. State is a static per-player map, cleared on
    role (re)assignment, `ResetPlayer`, round finalize and server stop. The payload is on the safe-time, stun,
    Seeker, Rift, Fear and Taotie daze lists and allowed in the Knight duel (skill-key-2 rule). S2C
    `sparkdlc:ninja_focus_status` (`NinjaSecondSkill.Status(readyAt, heldUntil)`, absolute world ticks; sent by every
    `assign`, zeros for a non-Ninja, at Focus start and end, and on join) feeds `client/role/killer/ninja/NinjaFocusHud`:
    a bottom-right line one row above the shared witch skill line (`FiendDashHudRules` layout, lifted above the hotbar
    when it would reach it; `hud.sparkdlc.ninja.focus.holding` / `.cooldown` / `.ready`, with the
    Role Skill 2 key) for the local living Ninja in an ACTIVE round on a confirmed server.
  - Grappling Hook (`sparkdlc:ninja_grappling_hook`, 钩爪, owner 2026-10-07): a 100-coin, stock-1 shop TOOL,
    role-agnostic like the Kunai and removed on death with the other Ninja items. `NinjaGrappleService` (server only)
    keeps one active hook per player, throws it (`NinjaGrappleService.mayGrapple` / `NinjaRules.mayGrapple`: a match
    participant, `OffMatchUse.isMatchParticipant`, must be Wathe playing+alive and alive+survival; everyone else — no
    match, STARTING, a lobby player during a match — is a free holder who only needs to be alive and not a spectator,
    creative included, fix 2026-10-08; refused for Fabric fake players such as Magician replay stand-ins, and during
    SparkTraits Last Escape through `isKillerInteractionBlocked`, never the weapon gate) and discards it silently on
    death, ResetPlayer, role assignment and round finalize.
    `entity/NinjaGrapplingHookEntity` is a plain `Entity` (never a `ProjectileEntity`, so projectile hooks never see it;
    not saved, not summonable): the server flies it 48 blocks (5 blocks per tick) on a block-only COLLIDER ray (it passes through every
    entity), latches on the first block (vanilla barriers and Wathe barrier panels / light barriers are a miss),
    auto-retracts after 5 s or when the latched block stops holding the hook point (a door opens, a block goes), and
    breaks the chain when the owner is over 60 blocks away, stops holding it in either hand, no longer passes
    `mayGrapple`, or is held (`NinjaGrappleService.isHeld`: the Rift session's private list, deliberately copied —
    Taotie swallow, Last Stand, Last Escape, Kidnapper control, Control Expert stun, Seeker session, foreign camera —
    plus a Hunter root; a held player can neither throw nor pull). A second right-click on a latched hook starts the
    pull: the server syncs the feet target (`NinjaRules.grappleFeetTarget`, floor/wall/ceiling) as tracked data and the
    owner's client (`client/role/killer/ninja/NinjaGrappleClientPull`, START_CLIENT_TICK) sets its own velocity toward it (2.8 blocks per tick), so walls
    and doors stop it through client physics and latency cannot overshoot; the server keeps fall distance at zero and
    ends the pull on arrival, stall or a 2 s timeout by zeroing the velocity. The item has no cooldown while a hook is
    out (holding right-click therefore throws and then reels in on its own); every cycle end writes the 10 s cooldown
    unless a longer forced cooldown is already running (`ForcedCooldowns.itemRemainingTicks`), and Ninja assignment
    locks it for 90 s. Vanilla chain sounds only, never a `.step` id. The state (FLYING, LATCHED, PULLING) is tracked
    data and the owner id rides the spawn packet for the client `client/render/entity/NinjaGrapplingHookEntityRenderer`: a
    3D grapnel head (standalone model `models/item/projectile/ninja_grappling_hook.json`, block-atlas texture
    `textures/item/projectile/ninja_grappling_hook.png`, drawn through `ProjectileModels`; hidden for its first ticks
    next to the camera) whose pivot is the crown tip, placed at the hook position itself (the exact hit point once
    LATCHED) with its four claws pointing along its velocity while FLYING and along hand→hook once LATCHED or PULLING
    (each falls back to the other, then the owner's look; `NinjaGrapplingHeadPose`), and a leash-style steel chain from the head's ring
    (`NinjaGrapplingHeadPose.RING_DISTANCE`, tied to the model) to the hand holding the hook (vanilla bobber hand
    anchor; geometry in `NinjaGrapplingChainGeometry`), taut unless FLYING, and nothing at all for an owner invisible
    to the viewer. The old billboard `textures/entity/ninja_grappling_hook.png` is no longer drawn in game but stays
    because SparkAssist's ponder scene draws it by id.
    `BlindClientGates.hidesEntity` hides a hook whose owner is hidden, like the fishing bobber, and otherwise draws it
    only where the Blind's echo reveals it, like every non-player entity.
- `role/killer/phantom/`: the NoellesRoles Phantom (`noellesroles:phantom`, 幽灵). The backpack invisibility for
  another living player (`PhantomBackpackService`, its own 90 s cooldown) and, since 2026-12-04 (owner), the invisible
  Phantom buff in `PhantomInvisibilityRules`. "Invisible Phantom" is a playing, living Phantom with the vanilla
  invisibility flag, whatever gave it (its own ability key or another Phantom's backpack); roles and the flag are
  synced, so both sides ask `isInvisiblePhantom` alike.
  - Speed III (`PhantomInvisibilitySpeedService`, END_WORLD_TICK, ACTIVE rounds): 40-tick grants without particles,
    renewed at 20 left and never longer than the invisibility left, so the speed ends with it and is never removed
    actively; a stronger or endless Speed is left alone, a weaker one returns as vanilla's hidden effect.
  - No highlight of any kind outside the Final Moment (`suppressesHighlight`, `SparkTraitsApi.isFinalMomentActive`),
    for every viewer, fellow killers and spectators included: `client/mixin/role/killer/phantom/PhantomOutlineVetoMixin`
    (outermost `@WrapMethod` on `MinecraftClient.hasOutline`, priority 3000, above the Undercover veto) turns off every
    outline (instinct colours, vanilla Glowing, the spectator highlight key), and `PhantomInstinctVetoMixin`
    (outermost on `WatheClient.getInstinctHighlight`, priority 3100, above the Black Raven veto) keeps every other
    reader of the instinct colour at -1. The two renderers that draw player silhouettes themselves skip it too: the
    Undercover thermal view (`UndercoverThermalRenderer`) and the Blind echo (`BlindEchoView.drawsBody`, as
    unperceivable like an active Wraith). Server-side Glowing is still applied; it simply never shows.
- `role/killer/kidnapper/`: corpse targeting, dragging, positioning, and cleanup. `KidnapperFalseBodyPolicy` refuses
  SparkTraits fake bodies, camera-bound bodies, Magician decoys and Fiend feign-death corpses; a deliberate drag on a
  decoy tells the Kidnapper.
  - Knockout Drug use (owner 2026-11-30, "谁持有谁能用"): `KnockoutDrugItem` asks no role. Any living player in the
    round who holds a bottle can drug a target (the item cooldown, the refusal while sneaking, target alive and not
    already controlled, and the creative / spectator bypass are unchanged); the control state is
    `KidnapperControlComponent` on the target and names its controller by UUID. Only the 100-coin bounty for killing
    one's own captive reads the role (`KidnapperKnockoutService.earnsControlledKillReward`: Kidnapper, or a Coroner
    disguised as one), with the starting bottle and the shop entry.
  - Knockout Drug control lock (2026-11 review pass): the client lock (`client/mixin/role/killer/kidnapper/*`: attack key, use
    key, hotbar keys and scroll, plus the black HUD) is backed by the server. `KidnapperControlGuards` fails the five
    Fabric player callbacks in its own phase before the default one (both sides, no empty-hand exception) and
    `mixin/role/killer/kidnapper/KidnapperControlPayloadGuardMixin` drops payloads, both only while the acting player is
    `isControlled()` and alive in survival (the client's own predicate). Owner decision 2026-11: a controlled player
    also uses no role skill and buys nothing, so the dropped set is the whole stun deny-list
    (`ControlExpertStunRules.isBlockedPayload`: Wathe knife, gun and `wathe:storebuy`, the only purchase path, plus
    every classified role-skill payload), reused, not copied, and dropped silently. The client lock still leaves the
    ability keys and the inventory open; those presses simply do nothing. Hotbar selection stays a client-side lock
    only (owner 2026-11).
- `role/killer/blackraven/`: the Black Raven, a police variant since 2026-10-21 (the package keeps its old
  `killer` path; moving it needs owner approval). Feather Blade marks, owner-private Perception state,
  bound ledger, and lifecycle cleanup. It has no shop of its own, like the Vigilante (the killer shop
  `BlackRavenShopService` is gone; the disguise shop seams M2-M4 stay).
  - Task pay (owner, 2026-10-25): `BlackRavenEconomyService` pays +50 (`BlackRavenPoliceRules.TASK_MONEY_REWARD`) per
    completed task, the Judge/Seeker/Control Expert amount, to an ACTIVE, playing, alive, survival raw Raven that is not
    a restricted Wraith and not a SparkTraits Impostor, disguised or not. It lands in
    the Raven's own wallet (see "Per-identity inventories and wallets") and its `CanSeeMoney` listener shows the
    balance while undisguised. The coins have nothing to buy yet.
  - Police rules are in `BlackRavenPoliceRules`: gun parity, the starting revolver, and Feather Blade friendly
    fire. `BlackRavenLoadoutService.assignForRole` (the `RoleAssigned` route) also inserts a Wathe revolver, but
    only when none is held in the live inventory or on the cursor. At round start that runs before Wathe's
    per-Item 60 s revolver cooldown, and the plain `insertStack` keeps SparkTraits' Impostor free-gun refusal.
  - `BlackRavenMarkRuntime` snapshots the marker's and the victim's SparkFactionAPI effective factions and
    `deadBefore` before the mark's kill. `BlackRavenMarkPunishment` then applies the Swordfish gate:
    civilian on civilian, really dead, not SparkTraits-intercepted, not a non-final kill, and the marker
    online, playing, alive and in survival. Wathe's `ShootInnocentPunishment` picks the kind: `KILL_SHOOTER`
    kills the marker with `wathe:shot_innocent`; `PREVENT_GUN_PICKUP` drops its revolvers like Wathe's gun
    receiver (the live inventory, the cursor and every disguise stash, through
    `BlackRavenStashedDeathDrops.takeFromStashes`, so a revert never returns one), sets sanity to 0 and bans gun
    pickup. A mark still kills after its Raven died, unpunished.
  - `BlackRavenSettlement` is the raw-role settlement exclusion (Runtime Invariants, "Black Raven settlement
    exclusion"); its Wathe and NoellesRoles seams live in `mixin/role/killer/blackraven/`.
  - The bound ledger and Raven Mask
  (`BlackRavenInventoryRules`) never drop, never leave their owner's inventory slots, and are
  refused by a `UseEntityCallback` veto for item frames, armor stands and allays; a decorated pot
  answers `SKIP_DEFAULT_BLOCK_INTERACTION` for them through
  `mixin/role/killer/blackraven/DecoratedPotBlockBlackRavenItemMixin`, so it never takes them (not even through a
  Wathe ornament hung on it) and the ledger or mask still opens there.
  - Perception and the x-ray (owner, 2026-10-21; police rework plan §3.2/§3.5). Perception has no opening cooldown
    (`PERCEPTION_INITIAL_COOLDOWN_TICKS = 0`); the 15 s window, 10 s accumulation within 8 blocks and 90 s cooldown
    stay. A completed Perception no longer reveals a role: `BlackRavenIdentitySnapshot` is only `(targetUuid,
    playerName)`, and the `sparkdlc:black_raven_perception` NBT and owner sync carry only those (old `RoleId` /
    `RoleColor` NBT keys are ignored, not migrated: the state is match-bound). There is no N-key instinct switch, no
    sensed HUD line and no role text under name tags any more; the N slot for `sparkdlc:black_raven` in
    `SecondaryAbilityRegistry` is free (the crow skill takes it).
    - Held-instinct x-ray (`client/role/killer/blackraven/BlackRavenInstinctClientHooks`): while the local player whose RAW role
      (`getRole`) is the Black Raven, alive and playing, holds the instinct key (`WatheClient.isInstinctEnabled()`),
      every living perceived player within 8 blocks of the camera entity (`MinecraftClient.getCameraEntity()`, the
      player when null; `BlackRavenRules.XRAY_RADIUS_SQUARED`, inclusive) is outlined in the single
      `BlackRavenRules.XRAY_COLOR` `0x9D8BC2` (the ledger's feather-violet `SHEEN`); a Feather-marked target keeps
      `COLOR`. It only adds outlines (unperceived players are never answered), works while disguised (no disguise
      gate), honours explicit `skip` results and the `isPubliclyVisible` hard hides, and is off during Perception's
      own window (`BlackRavenInstinctGateMixin` closes the instinct gates) and whenever the key gate reads false
      (Grand Witch Fear, the USEC cloak). Wiring: `BlackRavenInstinctPriorityMixin` (HEAD, priority 2000) and
      `BlackRavenInstinctResolverMixin` (RETURN, priority 400). SparkTraits' reflective
      the trait instinct mixin (`WatheClientMixin`) calls the `public static Integer
      resolvePrioritySensedHighlight(Entity)` before its Conscience branch (`null` = not answered). The Judge
      sentence and factor/Emma RETURN fallbacks hide for the Raven only during Perception's window; the x-ray is
      per-target and only fills perceived players, so it needs no viewer-wide hide there.
    - Hidden from instinct while disguised as a civilian (`client/role/killer/blackraven/BlackRavenInstinctVeto`;
      PR #21 narrowed the old "never visible"): an undisguised Raven is highlighted and outlined like anyone else. Only
      while the Raven Mask disguise is bound to an acting role whose base faction is civilian
      (`BlackRavenDisguiseComponent.hidesSkillOutline`, the one bit every client receives) is a living player whose
      RAW role is the Black Raven vetoed, for every viewer except itself and viewers who may see spectator
      information (`seesSpectatorInformation`, Wathe's `canSeeSpectatorInformation` per viewer: spectator or creative
      AND not `isPlayerPlayingAndAlive` — dead spectators, spectating non-participants, creative admins; plan §2.2).
      Living participants in spectator mode (Rift Gate occupants, a feign-dead Fiend) keep their living instinct and
      are vetoed like anyone else. Wathe syncs the whole role map to every client, so
      `getRole` is the raw role there; an unconfirmed server, a missing viewer or an unknown role never vetoes.
      `client/mixin/role/killer/blackraven/BlackRavenInstinctVetoMixin` (`@WrapMethod` on `WatheClient.getInstinctHighlight`,
      priority 3000, pinned in `watheClientMixinContracts`) returns -1 without `original.call()`, so every event
      result, HEAD answer and RETURN fallback (killer instinct, Judge sentence, Seeker/Emma/factor marks, tablet
      suspects, Fiend and Final Moment, Vendetta) drops; `BlackRavenOutlineVetoMixin` (`@WrapMethod` on
      `MinecraftClient#hasOutline`, priority 1900, inside the Blind's priority-2000 gate) is the final guarantee for
      skill and instinct outlines but keeps server GLOWING on a vetoed Raven (answers `isGlowing()`); a Raven Form body
      or crow still gets no outline at all. Both only veto, so their nesting with the other wrappers does not matter.
      A Magician puppet copying the Raven re-asks the method for its stand-in, so it follows the same rule.
  - `disguise/`: the Black Raven disguise. It owns the acting-role overlay
    (`BlackRavenActingRole`), the `BlackRavenDisguiseComponent` (details sync to the owner only; every other client
    gets just the outline-veto bit) and its sync codec, the
    Tab B pool snapshot, the bound Raven Mask (`sparkdlc:black_raven_mask`), one-shot open
    sessions, the server-authoritative switch transaction with per-identity inventory and wallet
    stashes (`BlackRavenDisguiseService`, `BlackRavenInventorySwap`), the disguise shop
    whitelist, disguise task income and killer-income routing (`BlackRavenDisguiseEconomy`), and the stashed
    death drop (`BlackRavenStashedDeathDrops`).
  - `disguise/adapter/`: one adapter per shipped disguise role, holding its kit, shop spec, task
    reward policy, first-entry cooldowns, and enter/exit hooks. Batch 1 ships Conductor,
    Attendant, Awesome Binglus, Mermaid, Time Keeper, Waiter, Reporter, Tarot Reader, and
    Orthopedist. Every other allowed role is listed as unsupported.
  - Its mixins live in `mixin/role/killer/blackraven/`: M1 `GameWorldComponentActingRoleMixin`, M2
    `ShopUtilsBlackRavenDisguiseMixin`, M3 `KillerShopBuilderBlackRavenDisguiseMixin`, M4
    `PlayerShopComponentBlackRavenDisguiseMixin`, the death-index, swap-guard, swap-remainder and
    wallet mixins, and the optional SparkStrength purse seam.
  - Its client presentation lives in `client/role/killer/blackraven/`: `BlackRavenLedgerBookScreen` (the
    code-drawn ledger panel: Tab A is a ruled 3 x 7 grid of perceived players' faces and names (no role), Tab B a
    sectioned, scrolling disguise list with a footer revert button), `BlackRavenLedgerLayout`
    (its pure geometry and hit-testing), `BlackRavenLedgerPaint` (its role-local "raven noir"
    palette and fill primitives), `BlackRavenDisguiseClientState` (synced view,
    acting-role change cleanup, mask tooltip, `CanSeeMoney` phase), `BlackRavenDisguiseClientRules`,
    `BlackRavenDisguiseInstinctClientHooks`, and the disguise HUD line in `BlackRavenHudRenderer`.
  - Its packets are `net/OpenBlackRavenDisguiseS2CPacket` and `net/SelectBlackRavenDisguiseC2SPacket`.
  - Its cross-mod seams go through `SparkTraitsApi` and
    `role/civilian/attendant/AttendantFlashlightService` (the Attendant kit's flashlight).
  - `crow/`: Raven Form (化鸦, plan `docs/plans/2026-10-21-black-raven-police.md` §3.6), the Black Raven's
    key-2 skill. This package is the server core and the shared contract; see the "Black Raven Raven Form" paragraph
    under Runtime Invariants. Its streaming mixins are
    `mixin/blackraven/BlackRavenCrow{ChunkView,ChunkBatch,EntityTracker}Mixin`, its client entry is
    `client/role/killer/blackraven/crow/BlackRavenCrowClient` (pilot view, crow renderer, HUD, boundary indicator; client mixins
    in `client/mixin/role/killer/blackraven/crow/`). `BlackRavenPerceptionCenter` (one level up)
    is the Perception distance centre that Raven Form overrides. Weapon hits on the crow live in `crow/hit/`
    (`BlackRavenCrowHits` entries, `BlackRavenCrowTargets` queries and owner substitution, `BlackRavenCrowHitRules`,
    the lag-compensation `BlackRavenCrowHitboxHistory`, the bat `BlackRavenCrowAttackHandlers`), their mixins are
    `mixin/blackraven/BlackRavenCrow{KillLink,GunReceiver,KnifeReceiver,Grenade,ThrowingAxe}Mixin` and the client
    picks `client/role/killer/blackraven/crow/BlackRavenCrowAim` with `client/mixin/blackraven/BlackRavenCrow{RevolverAim,
    DerringerAim,KnifeAim,GunCrosshair}Mixin`.
- `role/killer/bellringer/`: Echo skill (game-time cost, forced Echo tasks,
  deadline penalty), owner-private Echo/hint/toll state, bound bell and toll kill,
  restricted native shop, and lifecycle cleanup; its mixins live in
  `mixin/role/killer/bellringer/` and `client/mixin/role/killer/bellringer/`, client presentation in
  `client/role/killer/bellringer/`. The bell cannot be handed to a world target: a `UseEntityCallback` veto in
  `BellRingerFeatureService` refuses item frames, armor stands and allays, and
  `mixin/role/killer/bellringer/DecoratedPotBlockTollBellMixin` makes a decorated pot answer
  `SKIP_DEFAULT_BLOCK_INTERACTION`, so the per-tick restore never mints a second bell.
  PR #21 (owner design; every number below stays as designed) added:
  - Shop (`BellRingerShopService`, both sides): after the native filter the `revolver` row is rebuilt at 200 coins
    (stock, cooldowns and `onBuy` kept), and a `sparkdlc:placed_bell` TOOL row (150 coins) is appended.
  - Placed bell (`PlacedBell`, item `sparkdlc:placed_bell`, 放置钟): only a living Bell Ringer can set it, as a real
    vanilla bell in an air block above a solid block. Each Bell Ringer has one bell, keyed by placer in the world
    component `PlacedBellWorldComponent` (`sparkdlc:placed_bells`, saved; an `AutoSyncedComponent` that sends clients
    only the bell positions, synced on place, destroy, vanish and clear); placing again replaces only their own. Every 10 s a standing bell drains 0.10 sanity from living players within 15 blocks who are not of the
    effective killer faction and have real sanity (`AbyssSuppression.hasRealSanity`; `canAffectPlayer` with the Echo
    skill id while the placer is in that world), with the action-bar line `message.sparkdlc.placed_bell.heard`; it keeps
    working after the placer dies. Any living player may right-click it to ring it for 75 coins
    (`PlacedBell.RING_COST`; short of coins, `message.sparkdlc.placed_bell.poor` on the action bar): every living
    non-killer within 15 blocks gets Slowness II for 10 s, without particles (icon kept for the slowed player; PR #29),
    so the swirl no longer singles out who is not of the killer faction. `BellRingerClient` draws
    `hud.sparkdlc.placed_bell.ring` (use key, cost) under the crosshair for any living, non-spectating player looking at
    a synced placed bell. A living player's attack (the client answers it only on a synced placed bell) or the shared
    gun trace
    (`RealityAnchorHits` → `PlacedBell.gunHit`, only when no entity was hit first) breaks it. All bells go at round
    start, round finalize, server start and server stop; the saved positions let a bell left by a crash be cleaned up
    at the next server or round start (only if the block there is still a bell).
  - Buffs (`BellRingerBuffs`, registered from `BellRingerFeatureService`): casting Echo starts a 10 s aura that, once a
    second, drains 0.05 sanity from living non-killers with real sanity within 5 blocks of the ringer whom the Echo
    skill may affect. Every 5 ticks each living Bell Ringer gets, through the owner-only `sparkdlc:bell_echo` sync,
    the other living players below 50 real sanity; `BellRingerClient` highlights them (`0xC57AE6`, keyed instinct,
    `PRIORITY_DEFAULT + 1`). A confirmed kill of such a player (the shared
    `mixin/role/GameFunctionsConfirmedRoleKillMixin` snapshots the victim's low sanity at `killPlayer` HEAD in an
    ACTIVE round and reads it at the bounty capture) pays 50 coins on top of the normal kill money and, since PR #29,
    tells the ringer on the action bar (`message.sparkdlc.low_sanity_kill_bonus`, the balance change actually credited,
    nothing when it was frozen, as for a shot the Dominator forces); the second one
    in a round grants a one-time shield that `GameFunctionsBellRingerShieldMixin` spends on the next non-forced kill
    at Wathe's psycho-armour step (psycho armour sound; USEC-style shield piercing still kills through it), never
    restored. The kill count and the earned shield live in `BellEchoPlayerComponent` (`lowSanityKills`,
    `earnedShield`; the owner sync appends the shield flag; NBT `LowSanityKills`, `EarnedShield`) and go with its
    `clear` (a new match id at round start, `ResetPlayer`, round finalize). `BellEchoHintHud` shows
    `hud.sparkdlc.bell_ringer.shield` under the Echo hint for a Bell Ringer holding it.
  - The Echo wins over 夏目安安's purple tasks (owner 2026-12-04; until then a purple task had taken precedence): an
    Echo cast on a purple holder first drops the purple tasks and a pending "purple tasks when the hypnosis ends" flag
    silently (`NatsumePurpleTasks.dropForEcho`, in `BellRingerEchoService`), a player holding an Echo gets no purple
    tasks (`NatsumePurpleTasks.assign`), an Echo row is styled before a purple one, and the Echo drain scale wins over
    the purple one. A hypnosis no longer touches an Echo.
- `role/killer/timestealer/`: Time Stealer (`sparkdlc:time_stealer`) Clock use gates and server
  ray targeting, the victim-side Time Theft curse and its piercing settle, physical Time Stamps
  (binding, grants, balance, purchases), the restricted native shop, the Timekeeper counter policy
  (`TimekeeperCounter`, AFTER-only), replay formatters, and lifecycle cleanup; its mixins live in
  `mixin/role/killer/timestealer/` and `client/mixin/role/killer/timestealer/`, client presentation (stamp HUD, stamp price
  label, Clock crosshair) in `client/role/killer/timestealer/`. Cross-mod seams go through
  `compat/noellesroles/NoellesTimekeeperPurchase` (the NoellesRoles reduce-time item identity),
  `compat/noellesroles/NoellesSilenceBridge` (NoellesRoles silence), and the `noellesroles:time_keeper` id
  (`TIMEKEEPER`) in `compat/noellesroles/NoellesRoleIds`. Naming: the item is 时间怀表 / Time Pocket Watch
  (`sparkdlc:time_stealer_pocket_watch`, own texture and own pocket-watch curse sounds, kept apart
  from the Bell Ringer's bell); "Clock" stays only as the Java code name (`ClockReadyAt`, class and
  constant names). The Clock and stamps cannot be handed to a world target: a `UseEntityCallback` veto in
  `TimeStealerFeatureService` refuses item frames, armor stands and allays, and
  `mixin/role/killer/timestealer/DecoratedPotBlockTimeStealerItemMixin` makes a decorated pot answer
  `SKIP_DEFAULT_BLOCK_INTERACTION`, so the per-tick restore never mints a second Clock and the Clock's own
  use still runs at a pot.
- `role/killer/witchmaiden/`: Witch Maiden (`sparkdlc:witch_maiden`, 巫女) Focused Footsteps, poison apple, shop,
  and Voodoo immunity. A NoellesRoles Voodoo may still bind her and start the 5 s countdown; only the final
  `noellesroles:voodoo` kill (not forced) is cancelled, by `mixin/role/killer/witchmaiden/GameFunctionsWitchMaidenVoodooMixin` at
  the head of Wathe's five-argument `killPlayer` (fix 2026-10-09). It was a `KillPlayer.BEFORE` listener, which
  NoellesRoles' earlier `allowWithoutBody()` for a Taotie-swallowed victim skipped. The cancel comes before every
  BEFORE listener, psycho armour and Tofana, so nothing (Last Stand, Tofana) reacts to or pays for it.
  - `role/killer/witchmaiden/wither/`: her second skill, the Mini Wither (owner 2026-10-20, plan
    `docs/plans/2026-10-20-witch-maiden-mini-wither.md`). Two of her own completed tasks (`TaskComplete`) unlock it and
    grant the bound Wither Gohei (`sparkdlc:wither_gohei`); key 2 (`mini_wither_toggle`) summons or dismisses it with
    a shared 10 s cooldown. State lives in `MiniWitherPlayerComponent` (`sparkdlc:mini_wither`, appended last: the
    active flag for everyone, tasks and cooldown for the owner). No Wither entity exists: `MiniWitherAnchor` places it
    behind the main-hand shoulder for both the server (skull origin, quiet ambient call) and the client
    (`client/role/killer/witchmaiden/MiniWitherRenderer`, a player feature plus a first-person world draw; its hand-posed vanilla
    Wither model, drawn when no skin is selected, is built from vanilla's model data so animation packs cannot re-pose
    it, entity render protocol). Every 5 s it fires a
    `MiniWitherSkullEntity` at the visible target nearest her look within 24 blocks; the 2x2x2 burst
    (`MiniWitherBurstService`, no vanilla explosion, so no knockback) gives non-killers Slowness II for 2 s. "Killer"
    is the SparkFactionAPI effective faction (the Impostor trait counts) plus the NoellesRoles Undercover. A
    Conscience owner fires at anyone and her bursts give Speed I. The Gohei's left-click (`fire_crimson_skull`) spends
    75 mana (she is a mana role from round start: 1 per second, natural cap 250) for a crimson skull aimed at the
    player under her crosshair, picked from the lag-compensated `PlayerHitboxHistory.hitVolumes` and aimed at their
    current box (`MiniWitherRules.crimsonAimOnTarget`, fix 2026-10-25: a current-box pick missed moving targets), that
    kills the first player it hits through a normal non-forced `killPlayer` with her as the killer
    (`sparkdlc:crimson_wither_skull`, a gunshot for the Prophet), then a 15 s Gohei item cooldown. Both payloads are
    on the Control Expert stun, Seeker session, Riftwalker session and Fear deny-lists; the crimson skull breaks Seeker
    devices (`SeekerBreakSource.CRIMSON_SKULL`) and ends Magician puppets.
    - Sounds (2026-11-02): every Mini Wither sound is its own event `sparkdlc:mini_wither.<key>`
      (`MiniWitherSoundSlot`: idle, shoot, summon, dismiss, unlock, crimson_shoot, crimson_hit, burst; registered in
      `SparkDlcSounds`, looked up by `SparkDlcSounds.miniWither(slot)`). Each defaults in sounds.json to exactly the
      vanilla files and subtitle it replaced, and the call sites keep their category, volume and pitch, so a resource
      pack or a client skin can change the Mini Wither alone. The Blind keeps the burst as a one-shot sound
      (`BlindSoundRules`, formerly via `minecraft:entity.generic.explode`).
    - Skins (owner 2026-11-02, plan `docs/plans/2026-11-02-mini-wither-skins.md`): `client/role/killer/witchmaiden/skin/` lets a
      player replace the model and sounds of every Mini Wither and its skulls **on their own client only** (nothing
      synced or sent). One folder per skin under `config/sparkdlc/mini_wither/<id>/` (`MiniWitherSkinFolder`, a
      bilingual README is written there; optional `skin.json`); the selection is `miniWitherSkin` in
      `config/sparkdlc.json`, the one client settings file (`MiniWitherSkinSettings` through `SparkDlcConfigManager`;
      until stage 3 it was in `config/sparkdlc-client.json`, folded in by `LegacyClientSettingsFold`).
      `MiniWitherSkinManager` loads it (preloaded at client start; textures as `sparkdlc:dynamic/mini_wither_skin/...`,
      replaced per load) and never throws: failures show in `status()` and draw vanilla; a draw that throws calls
      `markBroken` until the next reload. Bodies and skulls are Bedrock geometry (`client/render/bedrock/`), auto-fitted
      (`MiniWitherSkinFit`, owner: no user scale) so their longest side matches the vanilla Mini Wither's / skull's
      longest side (`envelope`: the cube on the vanilla box's centre), allowed at most 1.25× that cube per animated
      frame, so no skin reaches past vanilla's largest extent. `MiniWitherSkinAnimator` plays idle/move loops
      and summon/shoot/crimson one-shots from state the client already has (the synced active flag, a skull appearing
      within 3 blocks of its owner's anchor, its synced kind) and adds the synced aim to the head bone. A custom skull
      replaces only the kinds it has textures for (blessed/crimson without one stay vanilla), so the kinds never look
      alike. Glow bones (`glowPrefix`) glow only in the settings preview; world draws pass the world light as the glow
      light, so a skin never makes a Mini Wither easier to spot in the dark. The renderers keep every gate and frame; only the
      model inside changes. Sounds: `skin/sound/MiniWitherSoundOverrides` + `client/mixin/witchmaiden/
      MiniWitherSkinSound{Manager,Loader}Mixin` swap our 8 event ids for the skin's ogg files (downmixed to mono so
      they stay positional, 60 s cap; the server's position, volume, pitch and timing unchanged). UI:
      `skin/screen/MiniWitherSkinScreen` (owner pick 2026-11-02: mockup A "暗夜面板", own flat `ClickableWidget`s in
      SparkAssist's palette with Witch Maiden magenta as the only accent over the vanilla translucent background; skin
      list, status pill, drag-to-rotate preview at in-game size, sound preview grid, open folder, reload), opened from vanilla Options → Skin Customization (`MiniWitherSkinOptionsMixin`) and later from
      SparkAssist through the former `client/api/MiniWitherSkinSettingsApi` (never called, removed in stage 3).
- `role/killer/magician/`: Magician (`sparkdlc:magician`, 魔术师), an ordinary killer merged from main (#99,
  collaborator Huankings, who may keep editing these files upstream: keep v2-side edits minimal). It records 30 s of
  its own actions, then a puppet disguised as a chosen player replays them; the 2026-10-07 audit fix applies owner
  decisions D1–D8 (`MAGICIAN-AUDIT.md` in the merge-all-2026-10-07 archive).
  - State: `MagicianAbility` (the shared ability key's four-stage machine; server debounce on server ticks; the
    Control Expert stun, the NoellesRoles silence, the SparkTraits role-skill block and Fear all refuse it) and
    `MagicianPlayerComponent` (`sparkdlc:magician`, synced to its owner only: stage, cooldown, chosen disguise and
    the round roster). `MagicianRoster` (D7) captures every round participant when the round starts or a player
    becomes the Magician; the disguise list and the target packet accept any roster member, alive or dead, so a pick
    never reveals a death. `client/role/killer/magician/MagicianKeyRepeatGuard` drops key-repeat presses (one stage step per
    physical press). The shared `RoleAssigned` listener resets the component for a new Magician and, since the
    2026-11 review pass, also for anyone re-roled away while `holdsMagicianState()` (a live puppet, a recording, a
    cooldown, the roster): the playback tick watches only the owner's life, so a Magician who died and converted
    into a Wraith in the same tick used to keep the puppet replaying.
  - Recording only records accepted actions: gun shots and knife stabs at Wathe's `recordItemUse` anchor
    (`mixin/role/killer/magician/MagicianGunShootPayloadReceiverMixin`, `mixin/role/killer/magician/MagicianKnifeStabPayloadReceiverMixin`), full-charge bat
    kills at Wathe's `killPlayer(..., BAT)` (`mixin/role/killer/magician/MagicianRecordBatKillMixin`); the other `MagicianRecord*Mixin`s
    capture movement-side interactions. A rejected, parried or out-of-range action never replays. One recording
    stores at most `MagicianConstants.MAX_RECORDED_ACTIONS` actions (a safety bound far above legitimate use: swing
    and slot packets are not rate-limited), and playback walks the tick-ordered list with a cursor
    (`MagicianPlaybackManager.runDueActions`) instead of rescanning it every tick.
  - Replay: `MagicianPlaybackManager` alone owns live puppets (spawn, per-tick frames, the replay proxy, round-end
    `clearAll`, disconnect cleanup, discarding a finished puppet even when its owner is offline).
    `MagicianPlaybackActionExecutor` replays through a `FakePlayer` proxy that carries the owner's UUID; weapon
    targets are picked like Wathe's own (`ProjectileUtil.getCollision`, cut by blocks) and never the owner; a
    recorded left-click replays as a punch, a knife stab needs the knife in hand, a bat kill needs `BAT_HIT`.
    In body-health mode every accepted stance stab is recorded, lethal or not, and each replays as the knife's blow
    (`item.knife.WatheKnife.strikeFrom`: 7 on the part the puppet's look strikes, the owner as attacker, no stance
    asked; the old kill where the pool does not apply or a crow stood in), with the proxy's cooldown written only
    after a blow that costs a kill.
    A recorded SparkStrength M67 throw replays through SparkStrength's own session
    (`role/killer/magician/MagicianM67Replay`, forum T-0015, 2026-10-25): the replayed use first lets SparkStrength note
    the proxy's M67 and drops its equip lock, an unchanged hand M67 keeps its stack object across frames
    (`MagicianReplayFrame`), and the recorded release runs inside SparkStrength's release scope. SparkStrength's round,
    charge and cooldown rules still decide (an under-charged release never throws); the grenade's thrower is the
    Magician, so its blast kills are theirs, as with a replayed Wathe grenade; the puppet throws its recorded copy, never
    the Magician's own stack.
    `MagicianPlaybackEntity` (`sparkdlc:magician_playback`, `disableSaving`, `disableSummon`) tracks only the
    copied player's UUID and name; its owner UUID is a server-only field, never synced.
  - Ending a puppet: `MagicianPuppetHits` has one entry per damage source on the Seeker-device pattern
    (`SeekerDeviceHits`): revolver/derringer at the `recordItemUse` anchor, the knife at HEAD priority 2300 after the
    SparkTraits guards, blasts as a sphere with the shared blast cover (`GrenadeBlastService.targetCover`, since
    2026-11-27); every entry validates weapon, reach, aim and line of sight, refuses the Magician's own puppet and
    spectators, and costs the attacker what a real hit costs without the innocent-shot punishment or mood loss (D3).
    All entries end in `MagicianPlaybackManager.endPuppet`, which leaves
    a decoy body stamped with the Civilian cover role through the Wraith death-role seam and SparkStrength's Coroner
    snapshot (`CoronerService.recordBodyRole`, 2026-10-16) (D1), registers it in the
    server-only `MagicianDecoyBodies` (D2) and pays the Magician 50 coins when anyone other than the Magician ended
    it, blasts included (D4).
  - Other weapons (D5) end a puppet through their own `MagicianPuppetHits` entry, placed next to each weapon's Seeker
    hook (a nearer puppet wins over the player and over a breakable device): Hunter shotgun (read-only
    `shotgunPuppetOnRay` per pellet ray, then `endShotgunPuppet` once per puppet), NoellesRoles Demon
    Hunter pistol (only when the copied player would die to it; `mixin/role/killer/magician/MagicianDemonHunterRefundMixin` pays the
    Jester refund), Death Ray (pierces), Wathe bat (`MagicianPuppetAttackHandlers`, full charge), Swordfish,
    Ceremonial Sword strike and dash, ninja shuriken, NoellesRoles throwing axe, Potion Gunner shell and backblast,
    the SparkStrength M67 blast, the USEC rifle (`onUsecRifleFired`, by path distance along the bullet), and the
    狮身豪 "手"枪 (2026-11-17: read-only `sphinxHaoFistPuppetOnRay` on the block-clipped eye ray, box +0.2, then
    `endSphinxHaoFistPuppet` with `sparkdlc:sphinx_hao_fist`; the shot counts as no kill for the shooter).
    Non-lethal tools still pass through puppets. The SparkStrength Serial Killer
    pistols end one through `SparkRoleApi.hitGunWorldTarget` (`onAddonGunShot`, revolver rules with the caller's range).
  - Presentation (D6): `client/role/killer/magician/MagicianPuppetStandIn` answers every skin, name-label and instinct-glow
    question for a puppet with a stand-in player (the copied player when loaded, else a detached client-only copy
    that is never spawned), so each viewer's existing rules apply unchanged (`MagicianPuppetAppearance`,
    `MagicianPuppetNameTags`, `client/mixin/role/killer/magician/MagicianPlaybackRoleNameMixin`, `MagicianPlaybackInstinctMixin`). The
    stand-in copy cache is dropped on every connection edge (login INIT/DISCONNECT, play DISCONNECT, JOIN) by
    `SparkDLCClient.releaseClosedWorldPlayers`, which also clears Wathe's never-cleared `WatheClient.particleMap` on
    the client thread (2026-10-22). The Blind never sees puppets. Client aim (`MagicianPuppetAim`) wraps Wathe's revolver, derringer, knife and crosshair
    target methods and returns a puppet only when it is strictly nearer than the original result.
  - Psycho is not mirrored (forum T-0016, 2026-10-25): a puppet never shows the copied player's live Wathe psycho
    (any psycho type, the Pig God chase included). `client/role/killer/magician/MagicianPuppetPsychoMask`, through the
    client-only `client/mixin/role/killer/magician/MagicianPuppetPsychoMaskMixin` on `PlayerPsychoComponent#getPsychoTicks`, makes the
    stand-in's psycho read 0 while the puppet's look resolves. `MagicianPlaybackRoleNameMixin` leaves Wathe's psycho
    name scramble off a puppet label. The replay records no psycho, so the Magician's own psycho never shows either.
  - Size (forum T-0013, 2026-10-25): at spawn the server-side `MagicianPuppetBodySize` copies SparkTraits' Childish
    `generic.scale` modifier onto the puppet. It takes the copied player's live modifier when they are playing and
    alive; otherwise it reads `SparkTraitsApi.getRoundEndTraitIds`, so a dead player's puppet keeps their size (D7).
    It fails closed, and vanilla attribute sync then scales the model, shadow and hitbox for every viewer.
    `MagicianPlaybackEntityRenderer` scales its ground offset by the puppet's scale.
  - Animation packs (2026-10-25): measured under EMF 3.3.12 with Fresh Animations 1.11.1 and its Player add-on 1.1,
    every Fresh Animations state of a puppet matches the copied player's for walk, idle, sneak and a held item; only
    the per-entity random idle phase differs, as it does between any two players. A seated replay frame stood up,
    because the pack reads `is_riding` from `Entity#hasVehicle`, not the model's `riding` flag, so the renderer sets
    `MagicianPlaybackEntity#setDrawnSeated` for its own draw and the puppet reads seated there only. SparkTraits (branch
    `fix/magician-puppet-traits-look`) draws the big-head Childish model and its fill scale for any non-player with a
    `PlayerEntityModel` and that modifier, so the puppet matches; older SparkTraits draws a small adult model. Its
    Depression grey psycho skin also needs Wathe psycho ticks, so the psycho mask hides it on puppets too.
  - Decoys (D2): the Prophet's Death Sense, the Kidnapper's drag and the NoellesRoles Vulture's eat
    (`mixin/role/neutral/vulture/NoellesVultureMealBodiesMixin` through `compat/noellesroles/NoellesVultureDecoyGuard`) ignore decoy bodies and
    tell that player; Wraith conversion never takes a decoy for the real body. Other body readers (Perfumer, Coroner,
    SparkStrength) still treat a decoy as a body.
  - The ability cooldown is the `sparkdlc:magician` store in `cooldown/provider/RoleForcedCooldowns#magician` (appended
    last; nominal = the 15 s playback cooldown; raise-only). Forced cooldowns land in every stage and only delay the
    next start (owner decision 2026-10-09): the ready HUD line then shows the remaining seconds
    (`hud.sparkdlc.magician.ready_cooldown`), and a press or start button refused for it gets the shared
    `message.sparkdlc.skill.cooldown` action-bar line (`MagicianAbility.startsRecordingOrPlayback`); stopping a
    recording or playback never waits. Client presentation lives in `client/role/killer/magician/` and
    `client/mixin/Magician*`; HUD, button and replay texts are lang keys (`hud.sparkdlc.magician.*`,
    `ui.sparkdlc.magician.*`, `replay.global.sparkdlc.magician_*`).
- `role/killer/dominator/`: the Dominator (`sparkdlc:dominator`, 支配者, color `0x00843C`), contributed in PR #192
  and fixed in review (2026-11-04); every number lives in `DominatorRules`. Mixins in `mixin/role/killer/dominator/`, client in
  `client/role/killer/dominator/` plus `client/hud/DominatorHudRenderer` and `client/mixin/role/killer/dominator/`.
  - Registration: a SparkFactionAPI killer (Wathe-native killer, FAKE mood, unlimited sprint, round clock, the default
    one-player spawn group) registered after the Ragpicker, before the Accountant, 夏目安安 and the Insider, and
    guessed in the killer block right after the Magician, with 夏目安安 next (NoellesRoles sends identifiers, so the
    order is presentation only). No witch skill,
    never in the `gui.sparkdlc.skills` panel, never a Black Raven disguise target.
  - State: `DominatorPlayerComponent` (`sparkdlc:dominator`, `NEVER_COPY`, owner-synced: uses, mark target and
    ticks, G cooldown) and the server-only `DominatorForcedShotComponent` (`sparkdlc:dominator_forced_shot`,
    `ALWAYS_COPY`, but only the "active" flag is saved or copied: a loaded or respawn-copied sequence never resumes,
    it purges leftover tagged guns on its next tick and keeps no stash), appended after the Ragpicker's in the CCA
    list and in `fabric.mod.json`, with 夏目安安's after them. Timers sync
    when the shown second changes; the client counts down to the first tick of the shown second only (the
    Kidnapper/Magician floor), so READY, the G send and the mark's end wait for the server's zero.
  - Uses and cooldowns (owner decisions): 0 uses at role assignment, +1 per kill the Dominator makes personally (never
    for a forced-shot kill), capped at 2. G needs at least one use; marking costs none, a release costs one. G cools
    down 45 s at role assignment and 10 s after every mark ends (expired, invalidated or released). The cooldown is
    the SparkFactionAPI role-skill store `sparkdlc:dominator_skill` (`cooldown/provider/RoleForcedCooldowns`,
    appended after the Ragpicker Search with 夏目安安's next, exact setter, nominal 10 s), never forced while a mark
    runs; the admin `clearCooldown` (held item only) does not reach it.
  - Mark (`DominatorSkillService`, empty C2S `sparkdlc:use_dominator_skill`): the caster must pass
    `DominatorRules.isActiveCaster` (alive, not spectating, not swallowed) plus the server gates in `mayCast` (ACTIVE
    round, role, not held by another mechanic, not silenced, not SparkTraits role-skill blocked) and Fear last. The
    target is the nearest player on the crosshair ray within 150 blocks, through walls and without line of sight
    (owner decision), filtered by `DominatorRules.isMarkable` (participant, alive, not spectating, not invisible or
    invisible to the caster, not swallowed, not hidden from the caster's instinct by SparkTraits
    `SparkTraitsApi.isInstinctHidden`, fail closed); disguises are not filtered. The mark lasts 30 s and ends when the target
    dies, leaves, changes world or spectates. The payload is classified on the Fear, Control Expert stun, Seeker
    session, Rift occupant and Knight duel deny lists. Replays: `sparkdlc:dominator_mark` / `dominator_release`.
  - Release: G during the mark. If the marked player could not fire on their own right now
    (`DominatorReleaseGate`: spectator, swallowed, Rift occupant, Control Expert stun, Taotie head daze and Engineer
    capture stun / Jester Moment freeze (both since owner 2026-11-20, on the daze list), Seeker remote view, Raven
    Form, Last Escape, Knight duel, Kidnapper control, Partygoer carry, a foreign camera, Vendetta isolation; not yet
    the opening safe time), the press is refused with `message.sparkdlc.dominator.target_unforceable` and the
    mark, use and cooldown stay. Otherwise one use is spent and `DominatorForcedShotService` runs the forced shot:
    the marked player's selected hotbar stack is stashed, a revolver tagged with the `sparkdlc:forced_shot_gun` data
    component (`SparkDlcDataComponents.FORCED_SHOT_GUN`) fires once along the marked player's own aim, then only
    the tagged stack is confiscated and the stash restored after 1 s.
    - Aim (`DominatorForcedShotAim`, shared with `DominatorReleaseGate`): Wathe's 30-block revolver ray (range traits
      apply) with the server-decidable parts of the client gun-target seams mirrored: hidden Wraith pass-through
      (except the exact Vendetta pair), Magician puppet, Raven Form crow (resolves to its owner), Seeker device.
      SparkStrength's drone and Partygoer balloon picks are client-only and not mirrored. SparkFactionAPI
      `canAffectPlayer` is asked directly.
    - Cooldown: inside the forced shot only, Wathe's receiver reads the gun as ready and skips its final cooldown
      write; the exact pre-shot cooldown entry is snapshotted and written back, so the marked player's own revolver
      cooldown and SparkFactionAPI forced locks are untouched.
    - Hand shots: every `wathe:gunshoot` the marked player fires by hand while the tagged gun is held or the sequence
      runs is refused (`DominatorForcedShotGuns.refusesHandShot`).
    - World use: item frames, armor stands and allays refuse the tagged gun (`UseEntityCallback` FAIL), decorated pots
      answer `SKIP_DEFAULT_BLOCK_INTERACTION`, the server refuses `openHandledScreen` and closes an open container at
      the start, the client lock covers every `HandledScreen`, and confiscation also scans the open screen, cursor and
      crafting grid.
    - Lifecycle (`DominatorForcedShotLifecycle`): on a committed death (`GameFunctionsForcedShotDeathMixin`, right after
      `markPlayerDead`) the tagged gun is taken and the stash put back before Wathe's death-drop loop, so Wathe drops or
      keeps it exactly as without the sequence; a SparkTraits-intercepted death is skipped. Reset and round finalize
      discard the stash; a mid-round role change gives it back; disconnect settles in a DISCONNECT phase before
      Wathe's.
    - The `sparkdlc:dominator_forced_shot_lock` S2C closes and locks the shooter's inventory screens for the
      sequence; particles orbit the shooter.
  - Protection and reward: everything is keyed on `DominatorForcedShotScope` (the synchronous forced shot plus Wathe
    `Scheduler` tasks queued during it, `SchedulerForcedShotConsequenceMixin`), never on the 1 s window. The kill is
    attributed to the forced shooter, who gets no innocent-shot punishment, backfire, gun drop or mood loss for it
    and can never die of `wathe:shot_innocent` (小脑) from it (`DominatorForcedShotGunMixin`,
    `GameFunctionsForcedShotProtectionMixin`). The shooter reads as not sneaking inside the shot
    (`EntityForcedShotSneakMixin`), so SparkTraits' Niko burst never starts from it (SparkTraits has no public veto).
    Only the forced shooter's own balance is frozen (`addToBalance` and `setBalance`); every other player, killer
    teammates' pool share included, settles normally (owner decision). A forced shot that commits a death of any
    player, teammates included, pays the Dominator 100 coins (`FORCED_SHOT_KILL_REWARD`); a SparkTraits-intercepted
    death pays nothing.
  - Psycho gaze (`DominatorPsychoGazeService`, END_SERVER_TICK): while the Dominator is in psycho, every other living
    non-spectator, non-Wraith participant within 1 block (teammates included) is forced to look up (pitch -89, own
    yaw kept). The server re-forces only when the victim's reported pitch drops below -85, so a victim already
    looking up gets no packet; the server entity is rotated too, for fake players and observers.
  - Client (presentation only): `DominatorClientModule` draws the owner-only mark outline (`always`, priority 95 like
    the Seeker mark, below `skip()`) and gives the HUD its aimed player through the same ray with client-only gates
    (creative target, swallowed viewer) on top of `isMarkable`. The HUD names the player as
    other viewers see them (owner decision "按别人看到的来": Wathe psycho scramble, then `client/role/civilian/emma/EmmaVisibleName`).
    `DominatorHudRenderer` (`HudRenderCallback`, hidden with F1 and Wathe's train HUD) draws one always-on green
    bottom-right line in the shared corner slot: no uses, cooldown, release hint, no target or mark hint, each with
    the remaining uses. `SaintHudLayoutRules.ownsCornerSkillLine` reserves that slot so the Karma line stacks above
    it. The G branch of `SparkDLCClient` sends nothing without a use, on cooldown or outside `isActiveCaster`.
  - Letter: Wathe's killer letter with Dominator `tooltip3` / `tooltip4`, recoloured by
    `mixin/role/killer/dominator/GameFunctionsDominatorLetterMixin` from the `.a`-`.e` segments, which concatenate to the plain
    lines. Lang: `hud.sparkdlc.dominator.*`, `tip.letter.dominator.*`, one-sentence `announcement.goal(s)`.
- `role/killer/natsume/`: 夏目安安 Natsume Anan (`sparkdlc:natsume_anan`, color `0xC5B4FF`), a killer hypnotist with
  real sanity and fixed Close Quarters, contributed in PR #194, fixed in review (2026-11-04), reworked in PR #21,
  changed in PR #26 (2026-12-03) and reworked again on 2026-12-04 (owner): her special tasks and hypnosis charges stay,
  skill 1 is the pre-PR-#21 hypnosis again (PR #21 had turned it into a 20 s task with a 15 s item lock), and she gained
  mana, Book Fangs (Role Skill 2), the purple tasks its victims get, and the 捣蛋鬼 (Mischief) pencil in her shop.
  `NatsumeRules` keeps the ids, colour and every skill number and pure gate; the Mischief numbers are in
  `NatsumeShopRules`; the special-task, charge and mania numbers are literals in `NatsumeTasks` and `NatsumeComponent`.
  Mixins in `mixin/role/killer/natsume/`, client in `client/role/killer/natsume/` plus `client/hud/NatsumeHudRenderer`
  and `client/mixin/role/killer/natsume/`. Game tests: `NatsumeSavedDataGameTest`, `NatsumeBookFangsGameTest`,
  `NatsumeMischiefGameTest`, and her cases in `RoleTuningGameTest`.
  - Registration: a SparkFactionAPI killer (Wathe-native killer, REAL mood, unlimited stamina, round clock, the
    default one-player spawn group) registered after the Dominator and the Accountant, right before the Insider (the
    fork also put it after the Accountant), and guessed in the killer block right after the Dominator, before the
    Murderous Witch. A mana role but no witch skill (not in `isRegisteredSkillRole`), never in the `gui.sparkdlc.skills`
    panel, never a Black Raven disguise target. The accessor is `SparkDlcRoleRegistry.natsumeAnan()`; `SparkDlcRoles`
    has none.
  - Close Quarters: trait assignment forces the killer trait Close Quarters onto her through the `trait.api`
    required-trait hook (`SparkTraitsApi.registerRoleRequiredTrait(NatsumeRules::isNatsume, TraitIds.CLOSE_QUARTERS)`
    in `NatsumeService.register`; applied by `TraitAssignmentService.forceRoleRequiredTraits` after the Pig God's
    Pig as a forced random trait), which is skipped when the trait is disabled in the world or when her admin-locked
    traits conflict with it or fill every slot; a locked trait is never removed for it.
  - Special tasks (`NatsumeTasks`, server): she never gets ordinary Wathe tasks. On Wathe's own task timer the
    Bell Ringer's `generateTask` wrap (`PlayerMoodComponentBellEchoMixin`, which asks `NatsumePurpleTasks.hasPurple`
    and `NatsumeService.isNatsume`) hands her instead one random special task she neither holds nor completed this
    cycle (`NatsumeTasks.generateSpecialTask`; nothing while an Echo or purple tasks hold generation or while manic),
    so she holds none at role assignment. `PlayerMoodNatsumeTasksMixin` adds her active special tasks to the task count
    of Wathe's next-task interval (`@ModifyExpressionValue` on the second `Map#size` in `serverTick`) and, for her
    alone, halves that interval (`@ModifyArg` on the first argument of `serverTick`'s only `Math.max`,
    `NatsumeRules.taskInterval`): Wathe's random 30-60 s + 10 s per held task becomes 15-30 s + 5 s per held task
    (owner 2026-12-04; Wathe's 2-tick floor stays). The four: watch one real corpse of a dead player for 5 s (a
    4.5-block look ray, line of sight, never a fake or feigned body), land ten left-click knife strikes on living
    players, stay 10 blocks from every other living player for 5 s, and use a poison vial once
    (`NatsumePoisonTaskMixin`, HEAD of Wathe's `recordItemUse` for `wathe:poison_vial`). Only active (handed-out,
    unfinished) tasks make progress, and each drains one `MOOD_DRAIN` per tick; a completion moves the task from the
    active to the completed mask and gives +0.5 sanity; every second completion earns a hypnosis charge (none at role
    assignment, cap 2, `MAX_CHARGES`), which skill 1 spends; once all four are completed the cycle resets. Progress
    freezes during mania.
  - State: `NatsumeComponent` (`sparkdlc:natsume_anan_player`, `NEVER_COPY`, appended last in the CCA list and in
    `fabric.mod.json`) on every player, server-authoritative, every deadline an absolute world tick: on any hypnotised
    player the window (end tick, caster, world, and two flags that are sticky for the window: `blindWholeWindow` and
    `purpleOnEnd`); on any player the purple-task mask (bit `1 << ordinal` of Wathe's `PlayerMoodComponent.Task`); on
    her the completed and active special-task masks (`taskMask`, `activeTaskMask`), knife count, the remainder towards
    the next charge, charges, the mania end and both cooldown ready ticks. The owner alone receives, in this order, the
    shown hypnosis-cooldown, Book Fangs-cooldown and hypnosis seconds, the purple mask, charges, both task masks, knife
    count and the mania flag; the client never predicts them, and `isHypnotised()` / `isLocked()` read the shown
    hypnosis second on both sides. NBT keeps `CooldownReadyTick`, `FangsCooldownReadyTick`, `PurpleTasks` (a list of
    Wathe task constant names; the PR #21 single `PurpleTask`, a name or an int ordinal, still reads as a one-bit mask
    and is never written), `ManiaUntil`, `SpecialTasks`, `ActiveSpecialTasks`, `KnifeHits`, `HypnosisCharges` and
    `TaskRemainder`; the hypnosis window and its flags are never saved (a relog never resumes a hypnosis, and a
    disconnect ends it through `ServerDisconnectCleanup`), and the PR #21 `ItemLockUntil` / `PurpleUntil` keys are
    ignored. Role assignment, Wathe's `ResetPlayer`, a committed death (not one SparkTraits Last Stand intercepted) and
    round finalize clear everything (`NatsumePurpleTasks.clear` first takes the purple tasks out of Wathe's task map).
    No static per-player state (the blocked-notice throttle is a transient component field; Book Fangs waves are
    per-world server state).
  - Cooldowns: hypnosis 60 s at role assignment and 90 s after each cast (`INITIAL_COOLDOWN_TICKS`,
    `COOLDOWN_TICKS`); Book Fangs 90 s at role assignment and 30 s after each cast (`FANGS_INITIAL_COOLDOWN_TICKS`,
    `FANGS_COOLDOWN_TICKS`). Both are SparkFactionAPI role-skill stores in `cooldown/provider/RoleForcedCooldowns`
    (`RAISED_READY_TICK`, raw role in an ACTIVE round): `sparkdlc:natsume_hypnosis` (store 18) and
    `sparkdlc:natsume_book_fangs` (store 37, appended last). A forced cooldown never grants or spends a charge. Neither
    skill has an item, so the admin `clearCooldown` (held item only) reaches neither.
  - Hypnosis cast (skill 1, `NatsumeService.cast`; C2S `sparkdlc:confirm_natsume_target`, the target UUID only): the
    caster gate `NatsumeRules.casterVerdict` in the Dominator's order (raw role, exactly ACTIVE round, alive, not
    spectating, not swallowed, not held by a Ninja hook or Control Expert-stunned, not NoellesRoles-silenced, not
    SparkTraits role-skill blocked, not hypnotised herself, ready: the hypnosis cooldown done and at least one charge),
    with Fear last (the Grand Witch "skill blocked" line); every other refusal is silent and free. The target passes
    `isTargetable`: herself always (owner: self-target allowed); anyone else a living participant, not spectating, in
    her world, not swallowed, not inside a Rift Gate, then `DirectSkillTargeting.allows` and SparkFactionAPI
    `canAffectPlayer` with `sparkdlc:natsume_hypnosis`. The server checks no range or line of sight (the client picks
    the target). A cast starts the 90 s cooldown, spends a charge and hypnotises the target for `durationTicksFor`
    with blindness for the whole window.
  - Hypnosis (`NatsumeService.hypnotise(caster, victim, ticks, blindWholeWindow, purpleOnEnd)`, the one seam both
    skills use; a victim not active in an ACTIVE round is ignored): starts or extends, never shortens, the victim's
    window; the caster of record is the latest one. Skill 1's length: 12 s for a non-police civilian, 8 s for everyone
    else (`durationTicksFor`: Loose End `wathe:loose_end` and police by raw role, police meaning a `PoliceRoles` member
    whose base faction is civilian, so the Insider and Corrupt Cop are not police; otherwise SparkFactionAPI's
    effective faction, so a SparkTraits Impostor civilian reads as a killer; neutrals, witches and Jiahao take 8 s as a
    coordinator default). A whole-window hypnosis keeps Blindness on for exactly the rest of the window, refreshed each
    tick (no particles or icon; a longer blindness is kept); a Book Fangs window does not (its hit gives 3 s), until a
    later skill-1 cast on the same victim makes it whole-window. The cast stops what is running, like a Control Expert
    stun: `clearActiveItem`, the Seeker remote session (`BLOCKED`) and the Black Raven crow session (`STUNNED`). An
    amethyst chime at the victim (a world sound), her `cast` line, the victim's `hypnotised` line, a warden roar every
    2 s that only the victim hears (`playSoundToPlayer`, owner), a per-second `remaining` line and an `ended` line on
    natural expiry. Sanity: each time the shown second drops (exactly 12 drains in a 12 s window), a REAL-mood victim
    loses 0.04 (`SANITY_PER_SECOND`), floored at -1; FAKE-mood victims are not drained. A REAL-mood victim at -1 inside
    the window is killed after the world loop with Wathe's own `killPlayer(victim, true, caster, MENTAL_BREAKDOWN,
    true)`, credited to the caster when online (owner); a self-hypnosis breakdown has no killer, like Wathe's own. The
    window ends early and silently when the round leaves ACTIVE or the victim dies, spectates, changes world,
    disconnects or is reset; an early end hands nothing over and removes a Blindness no longer than what was left of
    the window (another source's longer one stays). A natural expiry of a `purpleOnEnd` window (Book Fangs) calls
    `NatsumePurpleTasks.assign`.
  - Lock (owner decision: every hypnotised player, whatever their faction): `NatsumeHypnosisGuards` registers the five
    Fabric player callbacks in its own `sparkdlc:natsume_hypnosis` phase ordered before the default phase, on both
    sides (a client FAIL predicts and sends nothing; the server is the authority). Item use and entity attacks always
    fail (a bare-hand strike can be a role skill, e.g. Mighty Force); block use, entity use and block attacks fail only
    with something in the acting hand, so an empty hand still opens doors.
    `mixin/role/killer/natsume/NatsumeHypnosisPayloadGuardMixin` (common config; wraps `ServerPlayNetworkAddon#receive`'s
    `MinecraftServer#execute` like the crow-body guard) drops, on the server thread, every Control Expert stun-listed
    payload (Wathe knife, gun and shop, every classified role skill) plus the `HYPNOSIS_EXTRA` column (her two ids,
    `cross_sword_stab`, `swordfish_stab`, the Commander pair and `detective_deduction_submit`); on Netty it reads ids
    only. Refusals show `message.sparkdlc.natsume.blocked` at most once per second; the crow pose stream
    (`HYPNOSIS_SILENT`) is dropped silently. The rope's user gate also refuses a hypnotised player. (The PR #21 lock that
    raised every inventory item cooldown is gone.)
  - Mana (owner 2026-12-04): a mana role in `skill/mana/WitchManaRules` (`isManaRole`, by exact role) on the Witch
    Maiden's numbers: 0 at role assignment, 1 per second, natural cap 250, no kill or task reward; the shared top-right
    mana row shows it. It pays only for Book Fangs.
  - Book Fangs (skill 2, `NatsumeFangsService`; the Role Skill 2 key sends the empty C2S
    `sparkdlc:use_natsume_book_fangs`): the same caster gate with the Book Fangs cooldown as "ready" and no charge
    (`NatsumeService.mayUseFangs`), then `WitchPlayerComponent.spendMana(60)` (short: the action-bar line
    `message.sparkdlc.natsume.book_fangs.no_mana`, nothing spent, no cooldown), then the 30 s cooldown, the replay
    record and the wave. The wave runs along her horizontal facing from her feet: `FANGS_LENGTH` 15 rows, row `i`
    centred `i + 1` blocks ahead (1-block spacing, not the evoker's 1.25), three books per row at lateral -1, 0 and +1.
    Every book is spawned at the cast (`NatsumeBookFangEntity`, below) standing on the floor found like vanilla
    `conjureFangs` (from one block above her feet down to two below; no floor, no book); row `i` rises for
    `NatsumeBookFangEntity.RISE_TICKS` (8) and snaps shut `RISE_TICKS + i` ticks after the cast, and the service
    resolves that row's hits one tick later (`FIRST_HIT_DELAY`), so the wave takes about 23 ticks. A row bites every
    player whose feet are `[i + 0.5, i + 1.5)` blocks ahead, at most `FANGS_HALF_WIDTH` 1.5 to either side and within 2
    blocks of the row's floor (her feet when none was found) who passes `isFangsVictim` (anyone but her, any faction: a
    living participant, not spectating, in her world, not swallowed, not inside a Rift Gate, and SparkFactionAPI
    `canAffectPlayer` with `sparkdlc:natsume_book_fangs`); each player at most once per cast. Waves are per-world
    server state ticked at the end of the world tick, and stop when she dies, leaves, stops being an active Natsume, or
    the round finalizes (also on world unload and server stop). A bitten player: where the pool covers the attack
    (`Attacks.landsOnPool`), one unarmoured `BodyHit` of 20 points on each leg and foot
    (`BodyHit.Builder#unarmoredOnEachPart`, `FANGS_PART_DAMAGE`; indirect-magic source; credited to her), its kill her
    own `killPlayer` with the death reason `sparkdlc:natsume_book_fangs` (the skill id; `death_reason.sparkdlc.*`
    "Bitten by Book Fangs", Prophecy group SUPERNATURAL, wound kind SHARP) handed to `Attacks.strike`; in classic mode
    the fangs deal no damage. A victim still alive is then hypnotised for 15 s (`hypnotise(caster, victim,
    FANGS_HYPNOSIS_TICKS, false, true)`: the skill-1 lock, drain, breakdown and client effects, but not its
    whole-window blindness) and gets Slowness III for 8 s and Blindness for 3 s (no particles, icon shown).
  - Purple tasks (the "安安特殊任务", `NatsumePurpleTasks`): when a Book Fangs window runs out naturally, `assign`
    clears every Wathe task of the victim (paid nothing; `timesGotten` untouched, Bell Ringer Echo precedent) and puts
    in all four Wathe task types at once (sleep, go outside, eat, drink), the mask synced before the mood. They have no
    time limit. While any is pending, nothing adds a task: Wathe's generation (the Bell Ringer `generateTask` wrap),
    SparkTraits Minimalism's refresh (`mixin/trait/PlayerMoodComponentMixin`) and the Planner's recommendation and
    slips (`PlannerTasks.isLocked`) all leave the map alone. Completing one keeps Wathe's arrow and
    `TaskCompletePayload` but swaps the `TaskComplete` invoker for a no-op (no money, no listener; the Bell Ringer
    wrap asks `NatsumePurpleTasks.consumeCompletion` after the Echo, which clears the bit), and restores only
    `PURPLE_SANITY_REWARD` 0.25 of Wathe's +0.5 (`@ModifyExpressionValue` on `serverTick`'s `0.5F` constant in the same
    mixin, a `min`, so it chains with Noa's lock). A purple holder drains `PURPLE_DRAIN_MULTIPLIER` 1.25 times Wathe's
    per-task drain on both sides (the Echo scale wins). Every server world tick `NatsumePurpleTasks.tick` drops the
    mask of a holder no longer active and the bit of a purple task that left the map some other way. Owner 2026-12-04:
    the Bell Ringer's Echo wins: an Echo landing on a purple holder silently drops the purple tasks and a pending
    `purpleOnEnd` (`dropForEcho`), and `assign` gives none to a player holding an Echo. Cleared silently on role
    assignment, `ResetPlayer`, death and round end.
  - Mania: when her sanity drops below 0 in an ACTIVE round, she gets a self-made Witch Factor
    (`WitchFactorService.grantSelfMade`), shows her role colour to factor viewers (`exposeRoleColor`, concealed again
    on clear) and enters a 20 s mania: sanity is held above the -1 breakdown, and her Wathe knife cooldown is waived
    (removed each tick, and the forced-melee floor and exact cooldown writes are skipped) through the `trait.api`
    cooldown-waiver hook (`SparkTraitsApi.registerItemCooldownWaiver`, read by `ExactItemCooldownMixin` and
    `ForcedMeleeCooldownService` via `ItemCooldownWaivers`). Mania also runs Wathe's own PUBLIC psycho as presentation
    (`NatsumeTasks.startPsychoPresentation`: psycho skin and music, a 400-tick timer, no psycho armour; a running psycho
    is stopped first, it restarts if it ends while mania still runs, and clearing her state resets it).
    `mixin/role/killer/natsume/NatsumePsychoMixin` skips Wathe's bat grant for a manic Natsume, keeps her hotbar free in
    `clientTick` and keeps a bat she already had on `stopPsycho`. A batless psycho (a manic Natsume, the Commander)
    changes hotbar slots on the server through the shared `mixin/inventory/PsychoHotbarServerMixin` (priority 1100,
    `@WrapMethod` on `ServerPlayNetworkHandler#onUpdateSelectedSlot`, outside Wathe's bat-slot check) with
    `inventory/PsychoHotbarSelection` and `mixin/inventory/PsychoHotbarComponentMixin`, which skip only Wathe's first
    `getPsychoTicks` read. Expiry force-kills her with `sparkdlc:natsume_mania` (Mania Expired), a SparkTraits terminal
    death reason.
  - Low sanity: `PlayerMoodNatsumeTasksMixin` answers Wathe's `isLowerThanMid` / `isLowerThanDepressed` with false for
    her (server and confirmed client), so the effects that read them (Wathe's psychosis items, skeleton bodies and
    depressed sprint block, NoellesRoles' `insaneSeesMorphs` name scramble) never reach her. The client
    `client/mixin/role/killer/natsume/NatsumeCameraShakeMixin` (`MapEnhancementsWorldComponent#getCameraShakeConfig`
    RETURN) divides the train camera-shake amplitudes by Wathe's (2 - mood) factor for the local non-spectator Natsume
    in an ACTIVE round on a confirmed server, so low sanity does not amplify the shake.
  - Shop (`NatsumeShopRules`, applied on both sides through `BuildShopEntries`): exact plain Wathe ids only. Seven rows
    go: `grenade` (which also drops the M67, appended only while a grenade row sells), `psycho_mode`, `scorpion`,
    `note`, `crowbar`, `firecracker` and the dead `blackout`. `poison_vial` is repriced to 25 coins with every other
    Builder field kept; all other rows are untouched. Her own Mischief row is appended last
    (`NatsumeMischiefService.addShopEntry`, built from ids and constants only, so both sides agree on its index): entry
    `mischief_pencil`, 15 coins, `TOOL`, no stock limit, no cooldown. Only her shop sells it.
  - 捣蛋鬼 Mischief (owner 2026-12-04; one id `sparkdlc:mischief_pencil` for the item, the entity, the death reason and
    the SparkFactionAPI action): the item (`NatsumeMischiefPencilItem`, stacks of 16, `AdventureUsable`, three tooltip
    lines) is placed by right-clicking any block face, which spawns `NatsumeMischiefPencilEntity` (0.4-block box,
    never saved, not summonable) against the face, its tip along the face normal (`FACING`, synced for the renderer);
    whoever places it owns it (placer UUID and match id; the UUID is also synced, `guestPlacerUuid`), and a failed
    spawn keeps the item. Each tick of an ACTIVE round (never once it is STOPPING) it looks for the nearest target by distance from the tip to the body centre: a living round participant
    (`RoundParticipants.MINI_WITHER_TARGET`) who is not a 夏目安安, of any faction, within 15 blocks, with one sight point
    (body centre, eye, feet: the Mini Wither's order) inside the 90° cone around the tip (`MISCHIEF_HALF_ANGLE_DEGREES`
    45, `NatsumeShopRules.mischiefReaches`) and a clear COLLIDER line from the tip; while the placer is playing and alive also
    `canAffectPlayer(placer, target, sparkdlc:mischief_pencil)` and `DirectSkillTargeting.allows`. It strikes once and
    vanishes. On the pool: one `Attacks.strike` of `BodyHit.unarmored` 5 points on the part the tip-to-target line
    enters (`BodyHitboxes.resolve`), from the tip, its kill (only on a lethal pool) `killPlayer` with
    `SparkDlcDeathReasons.MISCHIEF_PENCIL`, non-forced, credited to the placer while she is playing and alive (Prophecy group BLADE, wound kind
    SHARP, replay `replay.death.sparkdlc.mischief_pencil.killed` / `.died`); a `WOUNDED` outcome also gives 5 s of
    timed Pain (`BodyConditions.causePain`) and at least minor bleeding on that part (`BodyConditions.ensureBleeding`,
    credited the same way). In classic mode it never kills: only vanilla's hurt
    (`sendEntityDamage`). A survivor then gets a 0.4 knockback away from the tip and Slowness II for 2 s. With the
    placer dead or out of the round it still strikes, crediting nobody, with a plain `THROWN` source. Breaking: it is a guest Seeker device
    (`SeekerDeviceEntity.isGuestDevice`, Seeker section), so every weapon that breaks the Seeker's car breaks it the
    same way through `SeekerDamageRules.mayBreak` with the placer as the proxy target (the placer cannot break their
    own pencil, nor pick it on her own client: `SeekerDeviceRaycast.isOwnDevice` reads the synced `guestPlacerUuid`);
    `breakAsGuest` plays a wood crack with item particles
    and discards it. It removes itself when the round stops running, its match is over or its placer goes offline
    (`passesServerSelfCheck`; owner decision 2026-12-04, as an offline placer's pencil was armed and unbreakable),
    and the Seeker's round sweep and `NatsumeMischiefService`'s `ResetPlayer` sweep of the reset player's pencils take
    it too.
  - Deny lists: both C2S ids, `confirm_natsume_target` and `use_natsume_book_fangs`, are denied on the safe-time,
    Control Expert stun (so also the Raven Form body), Grand Witch Fear, Seeker session, Rift occupant, Knight duel G,
    hypnosis-extra and Taotie daze columns of the payload policy table.
  - Replay (`NatsumeReplay`): `skill_use` events under her role id: `action` `hypnosis` with `target`, rendered as
    `replay.skill.sparkdlc.natsume.effect`, and `action` `book_fangs` with no target, rendered as
    `replay.skill.sparkdlc.natsume.book_fangs`.
  - Client (presentation only; the server decides every cast, hit, task, lock and timer):
    - Skill 1 key: the raw-role branch of `SparkDLCClient`'s ability-key dispatch (right before Noa's) calls
      `NatsumeClientModule.onAbilityKey`. A refusal her own synced copy already shows (hypnotised, cooldown, no charge;
      `hypnosisRefusal`) goes to the action bar; otherwise it sends the UUID of the player under her crosshair
      (`NatsumeTargeting`: a 64-block `AIM_RANGE` eye ray clipped at the first block collider, the nearest candidate it
      enters, through the box grown by its targeting margin or, with health mode on, its body-part volumes
      `PlayerHitVolumes`; candidates are not her, not spectators, playing and alive, not invisible to her), or shows
      `hud.sparkdlc.natsume.no_target`. A 10-tick guard sends a double press or click once.
    - Inventory target list (背包技能, owner 2026-12-04): `NatsumeInventoryUi`, attached by
      `NatsumeInventoryScreenMixin` at every return of Wathe's `LimitedInventoryScreen#init` (the Witch Maiden's seam;
      its `render` HEAD refreshes the roster, since a hidden widget's own render is skipped) and drawn the NoellesRoles
      way, like the Witch Maiden's Focused Footsteps head row (the two never show together on that shared row): one
      centred row of heads under the hotbar at `PlayerPageLayout.getPlayerRowY` (`(H-32)/2 + 80`), 36 px apart, ten a
      page, with its own `PlayerPageSwitchWidget` previous / next buttons at the row's ends (the page is remembered
      across reopening). Candidates: herself first, then every other online player with a role in the round who is not
      dead (`FocusedFootstepsInventoryRules.candidates`). A `NatsumeTargetWidget` head (the Witch Maiden's look: Wathe's
      shop slot under the head, the purple hover highlight, `InventoryWidgetPaint`) casts on a click with no range or
      sight limit; it is greyed (with the cooldown seconds) and inert while her synced copy refuses skill 1 or a request
      is pending, and its tooltip names the player and, while refused, the reason.
    - Skill 2 key: a `SecondaryAbilityRegistry` handler for her role sends the empty Book Fangs request only when her
      synced Book Fangs cooldown is 0, she is not hypnotised and her synced mana covers the 60. When only the mana is
      short it sends nothing and shows the server's own `message.sparkdlc.natsume.book_fangs.no_mana` line on the
      action bar locally (`NatsumeClientModule.onlyManaShort`).
    - Purple task rows: `MoodRendererTaskRendererBellEchoMixin` restyles an Echo row first and otherwise calls the
      Natsume-owned `NatsumePurpleTaskLine`, which draws a purple task's name in her role colour with no seconds.
    - Special-task rows (owner 2026-12-05: in the top-left task list like Wathe's): `NatsumeTaskRows` draws her active
      special tasks (light purple, the knife count, `hud.sparkdlc.natsume.task.*`) as rows under Wathe's rows and the
      Abyss Listener's pseudo line through `client/mixin/hud/MoodRendererTaskTailMixin` (`TaskListTail` carries the
      list's bottom from line to line and re-targets the mood bar, breakdown warning and pinned lines at it). Each row
      fades like a Wathe row; `NatsumeClientModule` settles the fades every HUD frame and drops them on disconnect and
      join. Display only: never in Wathe's task map.
    - Mood icon: `NatsumeMoodRendererMixin` (`@WrapOperation` on `MoodRenderer.renderCivilian`'s only icon draw, the
      call Noa's mixin wraps too) swaps Wathe's three icons for the `sparkdlc:hud/natsume_mood_*` sketchbook sprites
      for the local living Natsume on a confirmed server.
    - HUD layer: `RoleHudDispatcher.renderNatsume` (a `renderTail` layer right before the Saboteur's; confirmed
      server, living local player) draws `NatsumeHudRenderer`: in the bottom-right corner two right-aligned rows in the
      Fiend Dash layout that lift together above the hotbar (`SaintHudLayoutRules.ownsTwoCornerRows` reserves both):
      hypnosis below (hypnotised seconds, cooldown
      seconds, `hud.sparkdlc.natsume.no_charges`, or the ready hint with the ability key; then `charges n/2`) and Book
      Fangs above (cooldown seconds, `fangs.no_mana` with mana and cost, or the ready hint with the Role Skill 2 key and
      the cost), in her colour when ready, else the Fiend Dash cooldown colour. Hidden with F1 or a screen open; every
      line is a `hud.sparkdlc.natsume.*` key, so it stays readable under the garble when she hypnotised herself.
    - Instinct gate (restored from before PR #21): `client/mixin/role/killer/natsume/NatsumeInstinctGateMixin`
      (`@WrapMethod` on `WatheClient`'s `getInstinctHighlight`, `isInstinctEnabled` and `isInstinctEnabledAndIsKiller`,
      pinned in `gradle/verify/upstream-selectors.gradle`) answers -1 / false while `NatsumeClientState.bindsLocalPlayer`
      holds (confirmed server, living participant, own synced hypnosis), so the instinct light and every key-gated
      highlight go; vanilla server GLOWING stays.
    - HUD garble (restored from before PR #21): `NatsumeHudGarbleScopeMixin` scopes it to `InGameHud.render` and
      suspends it for `renderChat` and `renderHeldItemTooltip`; `NatsumeGarbleMixin` swaps the `Text` and `String`
      arguments of `DrawContext.drawText` at HEAD (`@ModifyVariable`) and suspends for `drawItemInSlot`. Nothing is
      garbled with a screen open, and her own `message.sparkdlc.natsume.*` / `hud.sparkdlc.natsume.*` keys are exempt
      by translation key. The garble (`NatsumeHudGarble`) is stable per 5-tick bucket and keeps styles and glyph widths.
      In the client mixin config the garble pair and the instinct gate sit right before `NatsumeMoodRendererMixin`, and
      `NatsumeInventoryScreenMixin` right after `NatsumeCameraShakeMixin`.
    - Book fang (`sparkdlc:natsume_book_fang`, appended to `SparkDlcEntities` after the banana peel; 0.5 x 0.8 like
      the evoker fang, never saved, not summonable, no collision, visual only): the server sends the bite status at
      the end of its warmup and discards it 22 ticks later; the client plays the evoker fang sound on the one book per
      row spawned with it and puts four enchanting glyphs into every closing book. `NatsumeBookFangRenderer` draws the
      enchanting-table `BookModel` (`EntityModelLayers.BOOK`) standing in the floor like a pair of jaws: it rises and
      opens over the 8 ticks before the bite, snaps shut in two ticks with a small hop, lingers, sinks and, past 0.9 of
      its animation, shrinks away as vanilla's fang renderer does.
    - Mischief pencil: `NatsumeMischiefClient.register` (from `SparkDLCClient.registerEntityRenderers`) registers
      `NatsumeMischiefPencilRenderer` (the standalone model `models/item/projectile/mischief_pencil.json`, the
      `ProjectileModels` contract, eraser on the face and tip along the synced normal, scaled to the box) and its
      instinct outline: a keyed `GetInstinctHighlight` answer in her colour at
      `WitchInstinctSuppressionClientHooks.SUPPRESSION_PRIORITY - 1` (the Seeker device and Hunter trap slot) for a
      viewer with killer instinct (`WatheClient.isKiller`, Impostor holders included) or spectator information, so
      every placed pencil is seen through walls; the Seeker's own device outline skips guest devices.
  - Owner decisions: self-target allowed; the lock applies to every victim and Noa has no immunity; neither the M67
    nor the blackout is in her shop; the Bell Ringer's Echo wins over purple tasks (2026-12-04).
  - Open: the target list shows real profile names (no disguise or Emma visible-name mapping); a hypnosis does not end
    SparkStrength drone or Spiritualist sessions or an already summoned Mini Wither (the lock only refuses new
    actions); the 8 s for neutrals, witches and Jiahao is a coordinator default (`NatsumeRules.durationTicks` is the
    single switch).
- `role/killer/commander/`: the Commander (`sparkdlc:commander`, 指挥官, color `0x969696`), contributed in PR #21,
  fixed in review (2026-12-01) and changed in PR #26 (2026-12-03). Mixins in `mixin/role/killer/commander/`, client in `client/role/killer/commander/`.
  - Threats: after a 50 s opening lock the ability key (`sparkdlc:request_commander_menu` /
    `sparkdlc:select_commander_threat`, token-checked) marks a living player who is neither he nor an effective killer
    (`CommanderRole.isMarkable`); at most two, a third replaces the oldest. The menu's head tiles are
    `client/role/killer/commander/CommanderTargetButton` (once 夏目安安's target-menu tile, moved here when her menu was
    removed on 2026-12-04). `sparkdlc:commander_status` shows them to
    every living effective killer (instinct colour `0xFF9B36`). A threat killed by an effective killer pays the killer
    purse `(living killers + 1) * 25` (`KillerTeamEconomyService.creditBonus`), halves the killer's weapon cooldown
    (`SparkTraitsApi.halveKillWeaponCooldown`, knife named by `CommanderThreatKnifeMixin`) and locks marking for 30 s.
    S2C `sparkdlc:commander_cooldown` (`CommanderPackets.Cooldown(int seconds)`, sent from the per-tick round sync to a
    living Commander when the shown second changes) feeds `CommanderClient.renderHud` (the `RoleHudDispatcher`
    `renderTail` layer after the Saboteur's): a bottom-right (`FiendDashHudRules` row) `hud.sparkdlc.commander.ready` / `.cooldown` line with
    the ability key for the local living Commander in an ACTIVE round on a confirmed server, hidden with F1.
  - Last killer (counted from the round's death record, offline killers included): grenade and psycho mode join his
    shop (appended, indices stable), revolver cooldowns -30% and, in psycho (`CommanderPsychoMixin`: Wathe's timer,
    shield and music, no bat), revolver and knife cooldowns capped at 5 s, both through the role-neutral
    `SparkTraitsApi.registerItemCooldownModifier` (ordinary writes only, before the forced melee floor). Starting his
    psycho clears the revolver, knife and grenade cooldowns (`CommanderShop.refreshPsychoCooldowns`, from
    `CommanderPsychoMixin`), `CommanderPsychoGrenadeMixin` skips Wathe's grenade throw cooldown while it runs, and the
    shared `PsychoHotbarServerMixin` (夏目安安's Mania) lets the batless psycho change hotbar slots on the server. His
    shop drops the M67 through `M67ShopService.registerExclusion`.
  - Fixed Master Saboteur (`SparkTraitsApi.registerRoleRequiredTrait`: skipped when the trait is disabled or his locks
    conflict or fill the slots); never Conscience or Paranoid (`SparkTraitsApi.registerRoleExcludedTraits`). Learns Conscience traitors' roles at the start and hears of
    traitor and Undercover deaths as private notices in the killer tablet channel
    (`TabletStateService.sendPrivateNotice(recipient, TabletChannel.KILLER, text)`); the Commander-death notice (living
    effective killers and Undercovers) and the threat-cleared notice (living killers) go the same way, while the
    threat-marked line stays on the action bar. In the killer tablet channel an unlinked Commander reads as his role name, through
    the role-neutral `tablet.TabletAnonymousAliases`.
  - Private notices (tablet; the Commander is the only caller): `TabletWorldComponent` keeps round-scoped
    per-recipient notices (channel, text, time; at most `TabletChannelRules.CHAT_HISTORY_LIMIT` per recipient,
    cleared with `clearRoundState`). `sendPrivateNotice` stores one only for a faction channel the recipient holds by
    identity (`TabletChannelResolver.identityChannels`) and pushes the snapshot and the chat notification only while
    the tablet is carried (`TabletAccess.carriesTablet`). `TabletStateService.chatRows` merges the viewer's notices into that faction channel's
    rows by time as `TabletSnapshot.ChatRow.systemNotice` rows (null sender, sender name `tablet.sparkdlc.chat.system`,
    the text as JSON in `message`), which `TabletChatView` and `TabletHeldHud` render localised.
  - Lang: `hud.sparkdlc.commander.*`, `tip.letter.commander.tooltip1`, `announcement.title.sparkdlc.commander` and
    one-sentence `announcement.goal(s)`.
- `role/killer/specter/`: the Specter (`sparkdlc:specter`, 幽魂, color `0x8A4236`), contributed in PR #207 and
  fixed in review (2026-11-09); every number and shared gate lives in `SpecterRules`. Mixins in `mixin/role/killer/specter/`,
  client in `client/role/killer/specter/`, `client/hud/SpecterHudRenderer` and `client/mixin/role/killer/specter/`
  (the Otherworld filter asks `DepressionScreenEffects.drawsDepressionGrayscale` of the trait feature directly).
  - Registration: a SparkFactionAPI killer (Wathe-native KILLER, FAKE mood, unlimited sprint, round clock) registered
    after BEAR (only the Medium, PR #209, the Charon with its Lost Soul, PR #202, Tono Hanna, PR #212, and 橘雪莉,
    PR #206, sit between it
    and the Insider),
    and guessed in the killer block right after 夏目安安, before the Murderous
    Witch. No witch skill (not in `isRegisteredSkillRole`), never in the `gui.sparkdlc.skills` panel, never a
    Black Raven disguise target; code reads the raw role.
  - State (all `NEVER_COPY`, appended after the headset in the CCA list and `fabric.mod.json`; only the Savior's
    `sparkdlc:savior`, PR #200, then the Medium's two ids, PR #209, the Charon's four, PR #202,
    `sparkdlc:hanna_player`, PR #212, and `sparkdlc:sherry`, PR #206, follow):
    `SpecterPlayerComponent`
    (`sparkdlc:specter`, owner-synced: mark target and ticks, skill-one cooldown, the server-resolved sanity-band
    outline map), `SpecterFearComponent` (`sparkdlc:specter_fear`), `SpecterSecondSkillComponent`
    (`sparkdlc:specter_second_skill`, owner-synced: unlock, window, cooldown, Specter-owned shield layers),
    `SpecterCowardiceComponent` (`sparkdlc:specter_cowardice`, synced only to its owner and to raw-role Specters) and
    the world `SpecterOtherworldComponent` (`sparkdlc:specter_otherworld`: window ticks and the BGM variant, synced to
    everyone). Fear, cowardice and the second skill clear on a committed death (gated on
    `SparkTraitsApi.isLastStandDeathIntercepted`), reset and round end; fear freezes while SparkTraits Last Stand is
    pending.
  - Caster gate (`SpecterRules.mayCast`, Dominator pattern): ACTIVE round, raw role, alive, not spectating/creative, not
    swallowed, not held (`NinjaGrappleService.isHeld`), not silenced, not SparkTraits role-skill-blocked; then
    `GrandWitchFearService.denyRoleSkillIfFeared`. The Ghost Trigger item has its own gate,
    `SpecterRules.mayPlaceGhostTrigger`: the same set without the raw role (owner 2026-11-30), then the same Fear
    check. Effective sanity everywhere is `SpecterRules.hasRealSanity`
    (`AbyssSuppression.hasRealSanity`: SparkTraits Conscience/Impostor/Wraith aware); low sanity is ≤35.
  - Skill one (`SpecterSkillService`, empty C2S `sparkdlc:use_specter_skill`, G): marks the crosshair player within
    3 blocks with line of sight (`SpecterRules.isMarkable`: not invisible to the caster, not swallowed, not an active
    Wraith, not SparkTraits instinct-hidden, not creative; then SparkFactionAPI `canAffectPlayer` with
    `sparkdlc:specter_mark`) for 10 s; the next press makes the marked player shriek (same world, same gates,
    `sparkdlc:specter_shriek`), giving fear to effective-real-sanity players in the sound's broadcast range (+2 to the target,
    `sparkdlc:specter_fear`). 45 s opening cooldown and 45 s after a shriek; an expired mark costs nothing.
    PR #21 (d12ef36e3, owner design) widened the fear from the old 5 blocks (`FEAR_SHRIEK_RADIUS`, removed) to the
    shriek sound's own reach: `SoundEvents.BLOCK_SCULK_SHRIEKER_SHRIEK.getDistanceToTravel(SHRIEK_VOLUME)` at volume
    1.0, measured from the marked player (strictly inside), with the same sanity and `canAffectPlayer` gates; it also
    raised `LOW_SANITY_THRESHOLD` from 25 to 35, which moves every low-sanity rule below (outlines, Otherworld
    kills, peachwood sword, shield layers) together.
  - Kill bounty (PR #21, `SpecterRules.LOW_SANITY_KILL_BOUNTY` 75, `KILL_BOUNTY_SANITY_THRESHOLD` 50): the Specter gains
    75 coins on a confirmed kill of a player whose effective real sanity was below 50 before Wathe reset it. The hook
    is the shared `mixin/role/GameFunctionsConfirmedRoleKillMixin` (also the Bell Ringer, Detective, Dream and
    Commander kill hooks): it snapshots the eligible actor at Wathe's `PlayerMoodComponent.reset()` call inside
    `killPlayer`, using `JudgeKillAttribution.committedResponsible` (else the killer; never a self-kill), and pays at
    `killPlayer` TAIL only if the victim is still dead and SparkTraits Last Stand did not intercept the death. Since
    PR #29 the Specter reads the credited amount on its action bar (`message.sparkdlc.low_sanity_kill_bonus`, shared
    with the Bell Ringer; the balance change, so a balance the Dominator's forced shot froze shows nothing).
  - Otherworld (`SpecterSecondSkillService`, empty C2S `sparkdlc:use_specter_second_skill`, Role Skill 2): unlocks
    120 s after role assignment, lasts 30 s, 120 s cooldown from the end. The window is world-level and outlives the
    Specter's death. The Specter gets invisibility, +40 % speed and a Specter-owned shield of 3 layers per alive
    low-sanity player, absorbed in `mixin/role/killer/specter/GameFunctionsSpecterShieldMixin` at Wathe psycho armour's position
    (after every `KillPlayer.BEFORE` listener, honouring `force` and `ShouldPiercePsychoArmour`, recording
    `shield_blocked` with source `sparkdlc:specter_otherworld`); it never touches Wathe psycho state (borrowing it
    froze the server-side hotbar and corrupted `psychosActive`). In health mode it is also a shield on a hit
    (`SpecterSecondSkillService.answerHit`, one layer per hit; Shields in health mode). Non-killers get Slowness I for the window
    (`SpecterOtherworldService`, every 10 ticks).
  - Otherworld knife: the knife's natural cooldown is cleared with SparkFactionAPI
    `ForcedCooldowns.clearItemKeepingForced`, so forced penalties still lock it.
  - Otherworld targeting rule (`SpecterOtherworldService.blocksKill`, PR #233: every weapon, not only the knife):
    `GameFunctionsSpecterOtherworldTargetMixin` (`killPlayer` HEAD priority 1040, pinned in
    `watheCommonMixinContracts`) voids any non-forced kill credited to a Specter during the window on effective
    killers and on players who are neither cowardly nor low-sanity, before any protection of the victim is spent.
    It is judged when the kill resolves (a grenade or poison follows the window state at that moment). Not judged:
    forced kills, self-kills, `fell_out_of_train` / `escaped` / `drowned` / `mental_breakdown`, NoellesRoles
    `bodyguard_sacrifice` (voiding it would make the protected valid target unkillable), the Tofana retaliation, a
    shot the Dominator forces out of a Specter (`DominatorForcedShotScope.isFiring`) and a Charon pardon replay
    (`FerrymanPardonService.isReplayingHeldKill`). A new death reason that credits a player who did not attack the
    victim must join `NON_ATTACK_REASONS`. In body-health mode the same test voids a hit on such a victim before it
    lands (`SpecterOtherworldService.answerHit`, an immunity of the pool), so a blast wounds a rejected target no
    more than it could kill one.
    `SpecterOtherworldKnifeMixin` and `SpecterOtherworldGunMixin` (Wathe knife / gun receiver HEAD, priority 900) only
    drop a stab or shot that rule would void, with no side effects (no record, cooldown, Veteran use, spent derringer
    or shot-an-innocent revolver loss); every other stab or shot runs Wathe's receiver and all its guards (SparkTraits,
    SparkStrength, Knight duel). Thrown and delayed weapons (grenade, M67, poison, other mods' projectiles) have no
    such seam: they are spent as usual and only the kill is voided. Raven Form: a kill the rule voids never ends the
    crow session (`BlackRavenCrowTargets.killCanLand`), and the two receiver seams resolve a crow to its owner.
  - Ghost Trigger (`GhostTriggerItem` / `GhostTriggerEntity`, Specter shop 50 coins, POISON frame, registered in the
    DEFAULT `BuildShopEntries` phase so Charisma applies; placed by whoever holds it since 2026-11-30, gate
    `SpecterRules.mayPlaceGhostTrigger`, no role on the server or in the client swing predictor): one per support
    block, arms after 0.5 s; victims follow
    `HunterTrapEntity.canCatch` (owner and killer teammates included, Wraiths only for their bound killer) plus a role.
    Effect (`SpecterTriggerService`): −30 effective real sanity (never raises a negative bar), blindness and Slowness II
    for 2 s, a private cave sound, a viewer-only `GhostVisageEntity` (not hittable, `canBeSpectated` viewer only), an
    automatic mark when the owner's skill one is ready and passes `mayCast` (so only for a placer who is a Specter:
    the mark is the Specter's skill), and cowardice for non-killer fake-mood
    roles and the Savior (`sparkdlc:savior`, a role from the still-open PR #200; the id check fails closed). Triggers
    stamp the Wathe match id, discard themselves outside an ACTIVE round or on a mismatch, and are swept on
    `ON_WIN_DETERMINED` and `ON_FINISH_FINALIZE`.
  - Shop removals (`SpecterShopService`, same listener, before the Ghost Trigger insert; owner decision 2026-11-10):
    the Specter's shop has no Psycho Mode, Poison Vial or Scorpion (native ids `psycho_mode`, `poison_vial`,
    `scorpion`). Role-scoped on purpose — never filter `ShopUtils.getShopEntriesForPlayer` globally by these ids: the
    Grand Witch, Witch Maiden, 夏目安安, Bell Ringer, Hunter and the Time Stealer's stamp Psycho sell entries under
    them, and SparkTraits (Paranoid / Manic gate) and SparkStrength (Demon Hunter sniff) read `psycho_mode` in the
    final list. For the Specter those two readers correctly answer "cannot go psycho".
  - Peachwood Sword (`SpecterPeachwoodService`, every 10 ticks): during the window every alive, non-killer,
    low-sanity or cowardly player (never the Specter) is handed one (`earnsSword`, the mechanic's grant), inserted only
    into the hotbar or the SparkFactionAPI second row. Holding and using one read nothing about the holder (owner
    2026-12-01, `SpecterRules.peachwoodSwordWorks(otherworldOpen, livingHolder)`): while the window is open any living
    participant keeps the copies it holds and may strike, also after its sanity recovered; everyone loses every copy
    when the window ends, and so does a participant who is no longer playing and alive. A full-charge hit on the Specter (attack
    ticks reset on every swing; SparkTraits `blocksWeaponAction` / `shouldCancelMeleeAttack`) settles 4 sequential
    `wathe:knife` kills, each spending a shield layer. Item frames, armor stands, allays (`UseEntityCallback` FAIL) and
    decorated pots (`DecoratedPotBlockPeachwoodSwordMixin`) refuse it.
  - Deny lists: both payloads are on the Control Expert stun (so also the Raven Form body), Seeker remote, Rift
    occupant and Grand Witch Fear lists; only `use_specter_skill` is on the Knight duel lock (skill-key-2 rule).
    Companion lists: SparkFactionAPI `AntiFastRoundRules` and SparkStrength `TaotieHeadRules`. Forced-cooldown stores
    19 `sparkdlc:specter_skill` and 20 `sparkdlc:specter_otherworld`.
  - Client (presentation only): `SpecterFeatureService` instinct policy (always-on sanity-band outlines from the
    owner-only map, mark outline, cowardice outline; low-sanity or cowardly viewers see an invisible Specter);
    `SpecterHudRenderer` draws two bottom-right rows (skill one below, Otherworld above; while the window runs the
    Otherworld row shows its seconds and, since PR #29, the shield layers left, 0 included, from the owner-synced
    `SpecterSecondSkillComponent`, which re-syncs on every spent layer), and `SaintHudLayoutRules`
    reserves two rows for the role. `SpecterOtherworldScreenEffects` (post chain `sparkdlc:shaders/post/otherworld`,
    `GameRenderer#render` before `beginWrite`) draws the "Yin realm" look for living participants (owner pick
    2026-11-11, replacing the saturation/contrast ramp and red vignette): a ghost-fire teal split-tone that keeps only
    vivid reds, teal-black fog by view distance, edge double vision and a slow breathing warp (scaled by vanilla's
    Distortion Effects option), and an opening wave that sweeps outward through depth in the first ~1.3 s. Vanilla
    clears the main depth before the hand, so the filter copies the world depth at
    `WorldRenderEvents.AFTER_TRANSLUCENT` (`LAST` as a fallback) into the chain's `otherworld_depth` target, never in
    a `SecondaryWorldPass`: from main while it is the bound target, or from the particles target in Fabulous!, whose
    transparency composite overwrites the main depth before `LAST`. It reads `minecraft:main:depth` to treat the hand
    as distance 0; a frame without the copy draws the look with no wave and
    no fog. It fades out over 5 s, steps aside for Wraith/Vendetta/Black Raven perception
    (`BlackRavenPerceptionScreenEffects.isActiveFor`, sharing one resolver with its own render), Blind, Rift
    occupants, the Seeker camera, `ScopeClient.isScoped()`, Iris packs, any vanilla post processor (NoellesRoles'
    included) and a drawn SparkTraits Depression grayscale, and releases its processor when
    idle, on join/disconnect/stop and resource reload. `ClientWorldOtherworldSkyMixin` tints the sky/fog colour dark
    ghost-green over the first 1.5 s (Wathe skips the sky dome while the train moves). `SpecterOtherworldParticles`
    spawns, in air blocks near the local player only, a few soul-fire flames and falling joss paper: the particle
    type `sparkdlc:joss_paper` is registered in common init by `SpecterParticles` and drawn by
    `client/role/killer/specter/JossPaperParticle` (three sprites, presentation only). A play-once BGM (one of three variants
    chosen by the server), ghost-trigger particles at Wathe's poison cadence for players who see poison, item
    tooltips. Lang: `hud.sparkdlc.specter.*`, one-sentence `announcement.goal(s)`, replay keys for mark, shriek, Otherworld, trigger
    placement and trigger, peachwood hits and the shield.
- `role/killer/hiro/`: 二阶堂希罗 Nikaido Hiro (`sparkdlc:nikaido_hiro`, placeholder color `0xEA2478`, owner has not
  picked one), added 2026-11-11. She is a Witch Trial girl (`OtherWitchRoles`, owner
  2026-11-11): the Grand Witch's held instinct shows her in `OTHER_WITCH_INSTINCT_COLOR` before and after 魔女化,
  and the witchified role-colour view below still only fills when no instinct colour answered (key not held).
  Every role number lives in `HiroRules`: `RETURN_WINDOW_TICKS` 300, `VICTIM_FEIGN_TICKS` 300,
  `OPENING_COOLDOWN_TICKS` 1800 (90 s), `RETURN_COOLDOWN_TICKS` 900 (45 s, from the moment the skill ends),
  `RETURN_MANA_COST` 100, `RETURN_REWARD_COINS` 75, `RETURN_GLOW_TICKS` 100, `RETURN_ITEM_LOCK_TICKS` 200,
  `requiredKills(players) = players / 6 + 1`, the raw-role predicates `isHiro` / `isLivingHiro` and the stable skill
  id `RETURN_SKILL_ID` (`sparkdlc:nikaido_hiro_return`). Every Rope number lives in `item/rope/RopeRules`: `RANGE`
  2.0, `BACK_HALF_ARC_DEGREES` 60, `CHANNEL_TICKS` 60, `HIT_INTERVAL_TICKS` 20, `INTERRUPT_COOLDOWN_TICKS` 200,
  `PRICE` 50.
  - Registration: a SparkFactionAPI killer with the Specter's profile (Wathe-native KILLER, FAKE mood, unlimited
    sprint, round clock), one killer slot, no appearance condition, registered after 橘雪莉 (PR #206) and right
    before the Insider, and guessed in the killer block right after the Specter, before the Murderous Witch. No witch skill
    (not in `isRegisteredSkillRole`), never in the `gui.sparkdlc.skills` panel; code reads the raw role.
  - Mana (owner 2026-11-11): exactly the Witch Maiden's system through `skill/mana/WitchManaRules` (`isManaRole`,
    `naturalCap` 250, 20-tick regeneration; 0 at role assignment, no kill or task rewards). Nothing else is
    role-specific: `WitchManaService.assignForRole`, the component sync, `/sparkdlc:setMana`, the top-right
    `WitchManaHudRenderer` row (stacked under SparkStrength's killer team purse) and every `hasManaSystem` reader
    are role-neutral. So the Fire Poker's debuff branch (20 mana) applies to her like to any mana holder (owner
    2026-11-11); `FirePokerCombatService` is unchanged.
  - `returning/` (死亡回归, complete 2026-11-11; pure rules in `HiroReturnRules`):
    - State: `HiroReturnComponent` (`sparkdlc:nikaido_hiro_return`, `NEVER_COPY`, owner-synced, everything a HUD
      needs: counting-down cooldown, absolute `windowEndTick`, nullable `RecordPoint`, `feignedVictimCount()`). A
      window that ends un-attacked closes itself in `serverTick` and starts the 45 s cooldown. Forced-cooldown store
      28 `sparkdlc:nikaido_hiro_return` (ACTIVE round, raw role, no running window; nominal 45 s).
    - Cast: `HiroReturnService.use` from the empty C2S `UseHiroSkillC2SPacket` (`sparkdlc:use_hiro_skill`, G; on
      the Control Expert stun, Seeker session, Rift occupant, Grand Witch Fear and Knight duel lists; SparkStrength's
      daze list and SparkFactionAPI's safe-time list do not list it yet). Order: `mayCast` (ACTIVE, living raw role,
      not swallowed / held / silenced / SparkTraits-blocked / in a Rift Gate; silent), running window, cooldown (both
      tell her), Fear last, then `spendMana(100)`; a refusal costs nothing. Success opens the 15 s window at
      `RecordPoint.of(caster)` with a private line and sound and a `RETURN_SKILL_ID` replay record.
    - Victims: `HiroVictimFeignService` + server-only `HiroFakeBodies`. A kill credited to her (the `killer` argument
      or `JudgeKillAttribution.attemptResponsible`) that reaches the commit point of Wathe's `killPlayer` while her
      window runs becomes a fake death: the victim stays alive in Wathe (counted alive by every win check, including
      NoellesRoles' moment counter), is a spectator locked on a fake corpse laid exactly like the real one (real death
      reason and role), keeps its inventory, is muted, cannot act (the Rift occupant payload list), be swapped or be
      killed again. Never feigned: Hiro herself, a death without a corpse, a train fall / disconnect / vanilla death /
      drowning, a victim another session holds (swallowed, Rift Gate, Kidnapper control, Raven Form, Seeker session).
      Each victim runs its own 15 s timer; on expiry (or its disconnect) it is restored and the kill is replayed
      forced with Hiro as the killer, so rewards, records and `KillPlayer.AFTER` happen only then. The replay is
      never refused because of what Hiro became meanwhile: the Judge's kill-ban check skips it
      (`HiroVictimFeignService.isSettling` in `JudgeKillAttribution.attempt`), and a Hiro who is offline, dead, an
      active Wraith or otherwise refused by SparkFactionAPI's affect veto is not passed as the killer (null `killer`
      inside the Judge attribution scope of her UUID, so `committedResponsible` still names her). A late protection of
      the victim itself still lets it live. Round end or a reset just clears. `HiroReturnService.isFeignedVictim` is the
      Rope's seam.
    - Fake corpse contract: every corpse consumer leaves a `HiroFakeBodies.isFake` body alone, silently (Vulture eat,
      body bag, Kidnapper drag, Ragpicker search, Charon ferry, Prophet pulse, Wraith death body). SparkStrength's
      Coroner already ignores a corpse whose owner is alive in Wathe.
    - Attacked: `HiroReturnService.answer`, the immunity `sparkdlc:hiro_return` of the attack core, third in
      `SparkDLC#registerProtections` and the same rule in both damage modes (owner ruling 3, 2026-12-03, "这个也改": in
      classic mode every kill call through its HEAD hook, on the pool every hit, lethal or not, before it lands). An
      attack is another player's (`killer` or the Judge-attributed cause), never an environment death or her own
      action, and not gated on stun or control. Any attack revives her fake-dead victims, also after the window and
      when it kills her. Inside the window a cancellable attack (not forced, not SparkTraits- or Savior-terminal, she
      is not a Knight duelist) is cancelled before any shield is spent and the Return fires once: +75 coins (0 from an attacker whose
      SparkFactionAPI effective faction is killer: an Impostor ally pays nothing, a Conscience killer pays),
      teleport to the record point (skipped in another dimension, when swallowed, in a Rift Gate, Kidnapper-controlled
      or in a Seeker session), 5 s Glowing, 10 s all-item cooldown at `END_SERVER_TICK`
      (`ForcedCooldowns.raiseAll`, `ITEM`), `RopeStrangleService.interruptUser`, window closed, 45 s cooldown.
      Current behaviour: a retaliation kill on Hiro that her own attack caused (e.g. the Tofana backlash, killer =
      the elixir holder) is an attack like any other and fires the Return; the hook runs before SparkFactionAPI's
      structural veto, so an attacker who could not have affected her still triggers it ("blocked or not").
    - Mixins (`mixin/role/killer/hiro/`): `GameFunctionsHiroReturnMixin` (HEAD `order = 0` fake-dead victim untouchable, HEAD
      `order = 900` attack on Hiro before every default-order HEAD guard, one `ClassicProtection.cancels` call,
      `changeGameMode` call `order = 1200` after Tofana / Last Escape / the Cat), `ServerPlayerEntityHiroFeignMixin` and
      `ServerPlayNetworkHandlerHiroFeignMixin` (camera possession, spectator teleport), `HiroFeignPayloadGuardMixin`,
      `NoellesSwapperHiroFeignMixin`, `vulture/NoellesVultureMealBodiesMixin` (shared body-lookup wrapper), `NoellesRolesHiroFeignAliveCountMixin`.
      Lifecycle: a role assignment or reset clears Hiro's own state; a re-roled or offline Hiro keeps her fake-dead
      victims (own timers, die credited to her, still revive when that player is attacked).
  - `witchification/` (魔女化, complete 2026-11-11): `HiroWitchificationComponent`
    (`sparkdlc:nikaido_hiro_witchification`, `NEVER_COPY`, owner-synced: `kills`, `required`, `witchified`; plus the
    server-only saved `DerringerOwed`), pure `HiroWitchificationRules`, `HiroWitchificationService` and
    `HiroWitchificationReplay`. Kills: `KillPlayer.AFTER` with the killer, else
    `JudgeKillAttribution.committedResponsible`, as the responsible player; it counts for a raw-role Hiro who is not
    dead in Wathe (`isPlayerPlayingAndAlive`, so also while she is an alive spectator: swallowed by a Taotie or inside
    a Rift Gate) in an ACTIVE round, never a self-kill or a SparkTraits-intercepted death, whatever the victim's role
    (a 死亡回归 fake death counts when it becomes a real kill). A threshold reached while she is out of her body is
    counted at once but the moment below stays pending (`HiroWitchificationRules.isPending`: kills at the threshold,
    `witchified` still false) until the tick finds her a living Hiro in her own body again. Threshold `HiroRules.requiredKills(game.getAllPlayers().size())`, written at
    `RoleAssigned` and again at `ON_FINISH_INITIALIZE`. Reaching it, once per round (the `witchified` flag latches until
    a role change or reset): `WitchFactorService.exposeRoleColor`, `WitchFactorService.grantSelfMade` (no-op when she
    already holds a factor; registered after `GrandWitchFeatureService`, so a threshold kill of a factor holder first
    inherits that factor), infinite Speed II (Wind Spirit pattern; removal compares the granted instance and its exact
    shape, Emma precedent, and an effect of that shape on a witchified Hiro is adopted after a relog or restart), one
    loaded `wathe:derringer` (`USED` unset) through `insertStack(slot, …)` into the first empty shown slot (hotbar,
    then 27-35 while the second row is shown), a private chat line (`message.sparkdlc.nikaido_hiro.witchified`) and
    a witch cackle only she hears, and the replay global event `sparkdlc:nikaido_hiro_witchified`
    (`replay.global.sparkdlc.nikaido_hiro_witchified`). The derringer never drops (Wathe refuses gun pickups by
    non-innocents): with no shown slot free it stays owed and is delivered by the tick as soon as one frees. The tick
    (`END_WORLD_TICK`, ACTIVE rounds) re-asserts Speed and the role colour for a living witchified Hiro; both end at
    her real death (`KillPlayer.AFTER`, not a Last Stand one), a role change, `ResetPlayer` and `ON_FINISH_FINALIZE`,
    and resume if she is ever revived as Hiro. The factor is never removed by this role.
  - `shop/` (complete): `HiroShopService` clears the killer shop for the raw role and adds the six
    `HiroShopRules` rows: knife 100 (stock 1), lockpick 50 (stock 1), crowbar 25 (stock 1), Fire Poker 50 (stock 1),
    Rope 50 (unlimited, Wathe shop opening cooldown `ROPE_OPENING_COOLDOWN_TICKS` 45 s, owner 2026-12-08), Noose 25
    (TOOL, unlimited, 2026-12-04), with the Murderous Witch shop's entry ids and frames.
  - `item/rope/` (绳索, complete 2026-11-11; no role gate, anyone holding the rope may use it): `RopeItem` (stack of
    1, three tooltip lines; `use` is only the request, the client returns `consume` and predicts nothing), registered last
    in `SparkDlcItems`, in the killer block of the creative tab after the Specter's items, with a 200-tick nominal in
    `RoleItemCooldownNominals`; 2D art (`models/item/rope.json`, `textures/item/rope.png`: a hemp coil, owner
    pick A). Death reason `sparkdlc:strangled` (窒息), Prophecy group BLUNT, on `KnightDuelInterference.HUMAN_LETHAL_REASONS`.
    - `RopeRules` (pure): the numbers above plus `TARGET_BOX_EXPANSION` 0.2, `CHOKE_SOUND_RANGE` 8,
      `DRIFT_THRESHOLD` 0.25, `DISPLACEMENT_TOLERANCE` 1.0, `REACH_MARGIN` 0.5, `PAIR_BREAK_MARGIN` 1.5;
      `rearOffsetDegrees` / `isBehind` (the user stands within 60 degrees of straight behind the target's head yaw,
      boundary included), `distanceSquaredToBox` (the reach metric: user's eye to the target's body box),
      `confirmsGrab` (current positions: within `RANGE + REACH_MARGIN` and in sight), `pairSeparated` (different
      worlds or further than `RANGE + PAIR_BREAK_MARGIN`), `refusal`, `isHitTick` (20/40/60), `isComplete`,
      `secondsLeft`, `holdStep(dx, dy, dz, breaksWhenDisplaced)` (KEEP / FOLLOW_FALL / PULL_BACK, then beyond the
      tolerance DISPLACED for the strangler and RETURN for the victim), `interrupt` (no victim-position input),
      `interruptCoolsDown`, `outcome`.
    - `RopeTargeting` (server): the user gate (ACTIVE round, `RoundParticipants.ROLE_HOLDER`, in no strangle, not
      controlled: Taser stun, Raven landing hold, Grand Witch Fear, hypnosis, Kidnapper, forced shot, SparkStrength's
      `engineer_stunned` lock (capture device and Jester Moment freeze, through
      `RiftwalkerStatusProbes.isCaptureStunned`), the Taotie head daze (`TaotieHeadDaze.isDazed`; owner 2026-11-20, a
      dazed strangler lets go), swallowed, Last Stand/Escape, Seeker session, foreign camera, any feign, Cat spectre, Rift, Raven Form,
      active Vendetta, Knight duelist), the target gate (another `ROLE_HOLDER` in the same world, `SparkFactionApi.canAffectPlayer` with the
      action id `sparkdlc:strangled`, not Last Escape/Stand, swallowed, carried, feigned incl.
      `HiroReturnService.isFeignedVictim`, spectre, Rift, Raven Form, and in no strangle) and the pick:
      `ControlExpertTaserTargeting.findTarget` (eye ray cut at the first block, lag-compensated
      `PlayerHitboxHistory` volumes) at `RANGE`, which must then also hold on CURRENT server positions
      (`isInReachNow`: `RopeRules.confirmsGrab` of the eye-to-body distance and vanilla `canSee`), so a volume left
      behind by a sprint or a teleport picks nobody; the back check already reads current positions.
    - `RopeStrangleService` (server authority, in-memory sessions keyed by strangler and by victim): stable seams
      `interruptUser(ServerPlayerEntity)`, `isStrangling(PlayerEntity)` (both sides).
      `tryStart`: SparkTraits `blocksWeaponAction` (silent), the gates, then SparkTraits `shouldCancelMeleeAttack`
      (Close Quarters); a refusal costs nothing (action-bar `message.sparkdlc.rope.blocked` / `.no_target` /
      `.not_behind`). A start records `recordItemUse` (replay line `replay.item_use.sparkdlc.rope` through
      `RopeReplayFormatter`, registered from `RopeStrangleService.register()`; until 2026-11-13 no formatter existed
      and Wathe dropped the line), sets the rope's item cooldown (`INITIAL_COOLDOWN_TICKS` 45 s on the user's first grab of the round, `USE_COOLDOWN_TICKS` 30 s on every later one; `HAS_GRABBED`, forgotten on `ResetPlayer` and `ON_FINISH_FINALIZE`, PR #8; a kill consumes the rope, so the next rope inherits it, and an interrupt or a protected victim overwrites it with the 200-tick cooldown), snaps both players to anchors and holds them for 60 ticks (every
      hold teleport passes the player's own yaw/pitch: in 1.21.1 `requestTeleport`'s rotation is absolute and `ROT`
      only sends its difference from the server's, so zeros would turn the camera to yaw 0 / pitch 0); at
      ticks 20/40/60 the victim shows one vanilla hurt through `ServerWorld.sendEntityDamage` with the attacker-less
      `generic` source (the server damage pipeline is never entered, so no `damage()` hook, health, invulnerability
      frame or attacker is touched) plus a fixed-range (8 blocks) `entity.player.hurt_drown` choke; at tick 60 a
      non-forced `killPlayer(victim, true, user, STRANGLED)`. The rope is consumed only when `RopeRules.outcome` says
      so (victim dead in Wathe and not Last Stand pending, or `HiroReturnService.isFeignedVictim`); otherwise it is
      kept, cools down 200 ticks and the user reads `.protected`. Interrupts (victim released, rope kept, 200-tick
      vanilla cooldown, `.interrupted` / `.released`): a kill attempt on the user by another player
      (`mixin/item/rope/GameFunctionsRopeStrangleInterruptMixin`, HEAD of `killPlayer`, priority 1030: after the
      default-1000 structural guards, before every shield and immunity), `RopeTargeting.isControlled`, the rope leaving
      both hands, the USER displaced beyond `DISPLACEMENT_TOLERANCE` (falling never counts; our own pull-backs land on
      the anchor), the pair apart after the pull-backs (`RopeRules.pairSeparated`: a fall, a moving seat), either
      player dying, leaving, changing world or no longer eligible, or `interruptUser` (called by 死亡回归 and by
      `FirePokerCombatService` when its push lands on a strangler, because the per-tick pull-back would swallow the
      push). The VICTIM never breaks it by moving: beyond the tolerance it is returned to its exact anchor
      (`HoldStep.RETURN`), so a modified client cannot walk out and hand the strangler the cooldown. Silent release on
      `ResetPlayer`, `ON_FINISH_FINALIZE` and server stop. `KillPlayer.AFTER` deletes every rope the dead player
      carries (inventory, personal crafting grid, cursor; Ninja precedent).
    - Hold: `RopeStrangleHold.isHeld` is read by `ControlExpertStun.isStunned` (Raven landing-hold precedent), so the
      stun's interaction guards, payload deny-list, role refusals and the client key lock apply to both players
      without Blindness/Slowness; mouse look and voice stay free. The owner-synced, never-saved
      `RopeHoldComponent` (`sparkdlc:rope_hold`, `Side` NONE / STRANGLER / STRANGLED, registered beside the stun
      status) is what the owner's client reads; the server reads the session table.
    - Shields ("不破盾"): the rope's one attack (`RopeStrangleService.strike`, through `Attacks.strike` in both damage
      modes) ignores shields (`BodyHit.Builder.ignoringShields`), so the attack core offers it to no shield: the
      Guardian Angel shield, the Ninja's parry, the Democracy Shield and every other registered shield step aside
      unspent. The layers this mod does not own read the same flag from the attack running on the victim
      (`RopeShieldPolicy.attackPassesShields`): NoellesRoles Iron Man and whiskey
      (`mixin/item/rope/NoellesRopeShieldPassMixin`, two `@ModifyExpressionValue` in the pinned BEFORE lambda), Wathe
      psycho armour and, behind the same answer, the Specter's Otherworld shield, the Two-Faced curtain and the Bell
      Ringer's layer (a `ShouldPiercePsychoArmour` listener). The Pig God's chase freeze, an immunity, steps aside by
      the reason (`RopeShieldPolicy.passesShields`). Still stopping it: the traits (Last Stand, Last Escape, Stands
      Firm, Depression), the Fiend, the Charon's pardon, the faction vetoes, Tofana, the Cat, NoellesRoles moment
      immunities and Jester stasis.
  - `item/noose/` (套绳, 2026-12-04; no role gate, anyone holding it may hang or throw it, sold only in her shop):
    numbers and pure rules in `NooseRules` (price 25, at most `MAX_ACTIVE_PER_OWNER` 2 per placer, 0.3 box, reach 4.5,
    clearance 1.8, spacing 1.5, trigger column 0.35 half-wide and 3.5 deep, strangle 15 s, head damage 3/s from 5 s,
    rescue 7 s, press timeout 12 ticks, throw speed 1.2 / divergence 1.0 / cooldown 10 ticks / 100-tick flight,
    `isSpared`). `NooseItem` (stack of 16, `AdventureUsable`, four tooltip lines; on a block the client returns
    CONSUME, in the air it swings and predicts nothing), registered last in `SparkDlcItems`, in the creative tab after
    the Rope; entities `sparkdlc:noose` then `sparkdlc:noose_projectile` registered last in
    `SparkDlcEntities.registerRoleEntities` (never saved or summoned); 2D icon `models/item/noose.json` /
    `textures/item/noose.png`.
    - Entity: `NooseEntity` extends `SeekerDeviceEntity` (kind `SeekerDeviceKind.NOOSE`) only to borrow the Seeker
      break pipeline: every Seeker hit entry (bare-hand melee included) gates it with `SeekerDamageRules.mayBreak`
      (the placer as proxy target, so she cannot break her own) and `SeekerDeviceService.breakDevice` hands it to
      `NooseService.breakNoose` before any Seeker state, mark, cooldown, tablet suspect or owner message
      (`isReferenced` and `sessionShows` answer false for it). It overrides the Seeker self-check with
      `NooseService.passesSelfCheck` (round running, same match id, placer online and alive in Wathe). The victim
      RIDES the noose (`updatePassengerForDismount` puts a released victim back at its catch height under the knot);
      `mixin/item/noose/PlayerEntityNooseDismountMixin` (last entry of `sparkdlc.mixins.json`) stops sneaking from
      dismounting it. After a strangle death the victim's Wathe `PlayerBodyEntity` rides it in the same seat
      (`canAddPassenger` takes a player or a body; `corpse()` / `holdsCorpse()` / `hanged()`; owner 2026-12-05), synced
      by vanilla's passenger packets, no payload of ours; a corpse is let go where it hangs and falls.
    - Placement (`NoosePlacement`, server only): DOWN face only, the Seeker camera's checks (reach 4.5, server
      OUTLINE ray from the eye through the reported hit meets that block's DOWN face first, play area, empty box)
      plus the support, the clearance column, the spacing, an ACTIVE round with a free living participant, and the
      per-placer cap. The noose is tied where that ray struck (`hangPosition(faceHit)`: the knot's top on the struck
      point, like the static rope's anchor), so a slab's or trim's underside off the block's bottom works. The support
      is the static rope's rule (owner 2026-12-05; the former hanging-lantern rule, `sideCoversSmallSquare`, still
      refused Wathe's train ceilings): `NoosePlacement.holdsNoose` takes any block but air and an invisible map wall
      (`StaticRopeEntity.isMapWall`: barrier, Wathe barrier panel, light barrier) whose outline or collision shape
      still reaches the knot's top (within `NooseRules.SUPPORT_PROBE` 0.02); the block is stored on the entity
      (`setSupport`, server only, not saved) and the upkeep asks the same test every 10 ticks, so a noose falls with
      its block or an opened trapdoor. The clearance is 1.8 under the knot's top (a standing player; owner fix
      2026-12-04: on a real map the former full-square bottom and 2.5 clearance refused every train ceiling).
      Refusals are action-bar lines `message.sparkdlc.noose.{blocked,no_support,no_room,invalid_spot,limit}`
      (`no_support` now only names a map wall; `no_room` names the clearance; `invalid_spot` is reach, sight, play
      area, an occupied box or the spacing). A placement records
      `recordItemUse` (line `replay.item_use.sparkdlc.noose`). The spot rules shared with a throw are
      `NoosePlacement.hangSpotProblem` / `isValidHangSpot` (support, clearance, play area, empty box, spacing) and the
      spawn is `NoosePlacement.hang` (owner, current match id, replay item use, knot sound). Under a ceiling barely a
      player high the victim is held where it stands (`NooseRules.hangFeetY` never goes below the catch height).
    - Throw (`NooseThrow`, owner 2026-12-04, server only; no payload, vanilla item use): `NooseItem.use` runs only for
      a right-click no block took, so aiming at a block still places (or refuses) and never throws. Same gate as a
      placement (`mayPlace`, else `blocked`), the cap counts hanging nooses plus the thrower's in-flight throws (else
      `limit`); one consumed (not in creative), `ENTITY_FISHING_BOBBER_THROW`, item cooldown 10 ticks, launched like a
      snowball (`setVelocity(user, pitch, yaw, 0, 1.2, 1.0)`). `NooseProjectileEntity` (`ThrownItemEntity`, the
      thrower's uuid server-only) never hits an entity (`canHit` false: it flies through players). Its first block
      decides: a DOWN face with a valid hang spot (tied at the struck point, the static rope's thrown core's way), a
      thrower still online and a living participant of an ACTIVE round
      and fewer than the cap hanging spawns the noose through `NoosePlacement.hang` (action bar `placed`); anything
      else (another face, a bad spot, a gone thrower, the cap reached in flight, a failed spawn) and a flight over 100
      ticks drop one noose `ItemEntity` 0.15 outside the struck face, no random toss, normal pickup delay. Reach and
      sight do not apply to a landing; a stun at landing time does not matter. In-flight throws are discarded without a
      drop on the thrower's `ResetPlayer` and on `ON_FINISH_FINALIZE`.
    - Catch (`NooseService.tick`): the nearest player in the trigger column whom the knot sees (COLLIDER ray) and
      `NooseTargeting.mayCatch` lets through: a connected living role holder other than the placer, not spared (the
      effective killer faction incl. the Impostor, the real Undercover; an unknown faction is spared), standing free
      (no vehicle, not sleeping), `RopeTargeting.staysVictim` (no Last Escape / Stand, swallow, Kidnapper control,
      feign incl. 死亡回归's victims, Cat spectre, Rift, Raven Form, active Vendetta), no Rope strangle, no Seeker
      session or foreign camera, no Knight duel, and `SparkFactionApi.canAffectPlayer(placer, victim,
      sparkdlc:noose_catch)`. A catch clears (never releases) a raised item and records `sparkdlc:noose_caught`.
    - Hold: `NooseHold.isHeld` (the vehicle, both sides) is read by `ControlExpertStun.isStunned`,
      `RopeTargeting.isControlled` / `staysVictim` (a hanged player neither ropes nor is roped) and the Partygoer's
      prey gate; `NooseService.isHanged` (a concurrent set) mutes voice (`blockWraithSpeaker`) and the tablet public
      chat.
    - Strangle: one tick per server tick while no rescue runs. Every hurt is the noose's one attack
      (`NooseService.strike`, `Attacks.strike` in the Rope's shape: `sparkdlc:strangled`, the placer or null, from the
      knot, `ignoringShields`, so every shield steps aside unspent and immunities still answer). Where the attack
      lands on the pool (`Attacks.landsOnPool`), each second from 5 s is one unarmoured HEAD hit of 3, the kill
      running at once if it leaves the pool lethal; at 15 s the same attack made `outright` (the kill in both modes)
      lets the victim down and runs a non-forced `killPlayer(victim, true, placer or null, sparkdlc:strangled)`. If
      the victim is then dead, `NooseService.hangCorpse` takes the youngest unmounted body of that uuid within 2.5 of
      the knot (the one Wathe just spawned), moves it to the hang height under the knot and mounts it (owner
      2026-12-05: "希罗吊死的人就挂在套绳上吧（但看得出来已经死了）"); a protected victim lives, or no body was left,
      and the noose is gone. Other kills make their bodies as before.
    - Rescue: a `UseEntityCallback` in its own phase `sparkdlc:noose_rescue` (before DEFAULT) answers SUCCESS on both
      sides for any living non-spectator but the victim who right-clicks the victim or the occupied knot (a client
      PASS would use the held item; Hunter dismantle precedent). The server keeps one rescuer (`RESCUER_ID`), each
      press floors the rescuer's carried items for 13 ticks (`ForcedCooldowns.raiseAll`), and the channel ends after
      12 ticks without a press, out of 4.5 blocks or when the rescuer is no longer free; the strangle clock stands
      still while it runs. At 7 s the victim is let down alive (`sparkdlc:noose_rescued`).
    - A noose catches once. It goes on a break (`sparkdlc:noose_broken`, the placer told privately without the
      breaker), a lost support block, its self-check, the death or departure of its victim or placer, `ResetPlayer`,
      `ON_FINISH_FINALIZE` and server stop; every removal lets a victim down first. An occupied knot cannot be hit
      (`NooseEntity.canHit`, also asked by `SeekerDeviceHits`' break gate, and `breakNoose` refuses it): the victim's
      head hangs right under it, so a shot at the victim must never strike the knot and free it.
    - A noose holding a corpse is spent: it never catches again, no longer counts toward the cap
      (`NoosePlacement.activeCount`), skips the self-check (`passesSelfCheck`) and survives its placer's death,
      departure or reset (`discardOwnedBy` spares it), so the corpse hangs for the rest of the round. It goes on a hit
      (it can be hit again, `canHit`; one hit as for an empty noose), a lost support, `ON_FINISH_FINALIZE` / server
      stop, or when the corpse leaves it (body bag, Vulture eat or anything else that removes the body: `tick`
      discards an occupied noose with no passenger); `onRemoved` dismounts the corpse first, which falls where it
      hung. Coroner, Koko and other readers of bodies see an ordinary body; the Kidnapper cannot drag it while it
      hangs (`KidnapperDragService` refuses a body with a vehicle). Its hit box (1 x 0.25) is at the hanging feet.
    - Client (`client/item/noose/`, presentation only, one `NooseClientModule.register()` appended last in
      `registerOwnRoleClient`): `NooseEntityRenderer` draws the knot, rope and loop procedurally
      (`textures/entity/noose_rope.png`), idle or tight around the victim's neck: the occupied loop is drawn in the
      drooping head's frame (pivot 24 px x 15/16 above the feet, the body's yaw, the fixed
      `NooseClientRules.HANGED_HEAD_PITCH` droop), just under the jaw, so it tilts with the head and never crosses the
      mouth; a thrown noose in flight is the vanilla `FlyingItemEntityRenderer` of its item; `NooseInstinctClientHooks` outlines
      nooses with the instinct key for effective killers (`SparkTraitsApi.isEffectiveKiller`) and spectator viewers in
      Hiro's colour (the Seeker instinct hook answers null for `NOOSE`); `NooseStrangleView` fades in the post effect
      `post/noose_strangle.json` (program `sparkdlc_noose_strangle`: luminance unsharp mask, then desaturation) with
      the strangle progress, called from `WorldPostEffectsMixin` between the Jester grayscale and the Cooling Oil
      blur, with a grey HUD fallback (`NooseStrangleHudFallbackMixin`) under an Iris shader pack; `NooseHud` shows the
      victim its seconds left and the rescuer a Hunter-style bar (`hud.sparkdlc.noose.*`). Client mixins in
      `client/mixin/item/noose/`: `NooseHangedPoseMixin` (the victim drawn standing instead of seated, the head at the fixed
      `HANGED_HEAD_PITCH` and zero yaw relative to the body, whatever the victim looks at),
      `NooseMountMessageMixin` (no "press Shift to dismount" line), and `NooseHangedBodyPoseMixin` (last entry of
      `sparkdlc.client.mixins.json`; on Wathe's `PlayerBodyEntityRenderer`, only for a body whose vehicle is a noose):
      the corpse is drawn upright (its `setupTransforms` replaced by the body yaw plus `NooseClientRules.corpseTwist`,
      a slow 12-degree twist phased by the noose's id), legs straight (the skin model's `riding` write, chained with
      `KidnapperBodyPoseMixin`'s), the head lolling at `CORPSE_HEAD_PITCH` 38, and without Wathe's decomposition sink
      (it turns to the skeleton when decomposition ends); the renderer draws the loop with the same twist and droop. `./gradlew runHudSnapshot -PhudSnapshotMode=noose`
      (dev only, gametest `hudsnapshot/NooseSnapshot*` plus `item/noose/NooseSnapshotAccess` for the package-private
      mutators) shoots real screenshots of an idle noose, a hanged stand-in player (front and side), the victim's view
      early and late, the rescuer's bar and the instinct outline.
  - Client (presentation only): `client/role/killer/hiro/HiroClientModule` registers `client/hud/HiroHudRenderer`, two
    right-aligned corner rows like the Specter's (pure layout and state in `client/hud/HiroHudRules`;
    `SaintHudLayoutRules.ownsTwoCornerRows` reserves both): 死亡回归 below (key hint, `魔力不足` under
    `RETURN_MANA_COST`, cooldown seconds, or the running window's seconds; only the `HiroReturnComponent` getters
    `isWindowActive`, `windowRemainingTicks`, `isOnCooldown`, `getCooldownTicks`) and 魔女化 above (`kills/required`
    or `已魔女化`). Lang `hud.sparkdlc.nikaido_hiro.hud.return.*` and `hud.sparkdlc.nikaido_hiro.witchification.*`.
    Her role colour in the witch-factor network view is drawn by the shared `client/role/witch/grandwitch/factor` fallback. The ability-key
    branch in `SparkDLCClient` follows the Specter's. Lang seeds: `hud.sparkdlc.nikaido_hiro.return.ready`,
    `message.sparkdlc.nikaido_hiro.return.recorded`, `message.sparkdlc.nikaido_hiro.witchified`,
    `message.sparkdlc.rope.no_target`.
- `client/render/bedrock/` (2026-11-02): a role-neutral Bedrock model runtime for player-supplied files, first used by the
  Mini Wither skins. `geo/`: `BedrockGeometryParser` (format 1.12+ `minecraft:geometry`, also inside a Java item-model
  shell, and legacy 1.8; box and per-face UV, mirror, inflate, bone/cube pivots and rotations, glow bones by name
  prefix, limits, readable `BedrockModelException`s) and `BedrockModelRenderer` (GeckoLib's frame: a Bedrock point
  (x, y, z) px draws at (-x, y, z) / 16, y up, facing -z; box-UV cubes match vanilla `ModelPart.Cuboid` exactly,
  pinned by tests; no per-frame allocation). `anim/` + `molang/`: Bedrock `.animation.json` playback (keyframes with
  linear/catmullrom/step, loop/once/hold, `blend_weight`, `override_previous_animation`, `anim_time_update`) and a
  compiled, allocation-free Molang subset (unknown names read 0, evaluation never throws). `BedrockPose` carries a
  frame's extra rotation/position/scale per bone; `BedrockBounds` is a render-frame box.
- `client/skill/`: generic configurable skill-key-2 registration and role-id
  dispatch only; concrete roles own their handlers. `register` throws on a duplicate role; `tryRegister` (its non-throwing form) returns false
  and keeps the first handler.
- `client/input/` (2026-10-09): neutral pure client input rules only, no state and no Minecraft types.
  `MacControlClickRules.keepsLeftPress` is vanilla's macOS Ctrl-click remap rule (a left press with Ctrl becomes a
  counted right press; sprint is Left Ctrl), shared by all three left-click weapons: the AXMC
  (`UsecFireInput.keepsMacLeftPress`), the launcher (`PotionFireInput.keepsMacLeftPress`) and the Death Ray
  (`DeathRayClientHooks.keepsMacLeftPress`). Left-click weapons added later ask the same rule, the Sniper's M1903A4
  among them since owner 2026-12-05 (`M1903A4FireInput.keepsMacLeftPress`, `M1903A4MacControlClickMixin`). Each weapon
  owns its own `@ModifyExpressionValue` on the single `IS_SYSTEM_MAC` read in `Mouse.onMouseButton` and answers only
  for itself, so the hooks chain.
  `client/mixin/input/SelectedSlotFlushInvoker` (`sparkdlc$flushSelectedSlot`) is the only invoker of
  `ClientPlayerInteractionManager.syncSelectedSlot` (two invokers adding one name to one class clash); the AXMC, the
  launcher and the M1903A4 flush through it right before their fire packet, and the Death Ray needs none (its server
  never reads the held item). The AXMC's former copies (`UsecInputRules.skipsMacControlClickRemap`, `UsecSelectedSlotSyncInvoker`) were
  folded into these seams on 2026-10-11 (owner-approved, no behaviour change).
- `client/hud/moodflag/` (2026-11-05, owner art "Extra faction icons"): faction mood flags, recolours of Wathe's top-left
  mood flag. `MoodFlags` holds the rules and the sprites (`sparkdlc:hud/mood_flag/*`, GUI atlas, 14x17, no
  `.mcmeta`).
  - Role flags (`ROLE_FLAGS`, by role id): Grand Witch only (owner: the other witch roles keep Wathe's flag until their
    art exists), Bewitched, Murderous Witch, Insider, NoellesRoles Corrupt Cop, Fiend, and NoellesRoles Jester,
    Pathogen, Taotie and Vulture (literal ids, no class reference). The Shadow Jester has no flag.
  - Trait flags, through `SparkTraitsApi` (public `SparkTraitsApi.hasActiveTrait` only; absent or
    failing reads as false): Conscience (owner art `Kindness`) on `renderCivilian`'s icon, Impostor on
    `renderKiller`'s. A role flag wins over a trait flag; Natsume's and Noa's role-owned icons win over Conscience.
  - No sanity (owner pick): an effective `MoodType.NONE` (Curser, Guardian Angel, Wind Spirit, Vendetta, Saboteur,
    Wraith, NoellesRoles Undercover, a Conscience Wraith…) gets `no_sanity` (or its role flag) at the killer flag's
    spot, with no bar. Wathe itself draws nothing for NONE.
  - `client/mixin/hud/MoodFlagRendererMixin` (five entries in `watheClientMixinContracts`): `@WrapOperation`s
    on the only icon `drawGuiTexture` in `renderKiller` and in `renderCivilian` swap only Wathe's own sprites, so
    NoellesRoles Stimulation and the Natsume/Noa wraps pass through in any order. Two `@Inject`s before
    `renderHud`'s `renderKiller`/`renderCivilian` calls mark the dispatch in a `@Share`d local, and the TAIL
    `@Inject` (normal end only; the not-playing and Psycho early returns skip it) draws the NONE flag. The dispatch
    is read after SparkTraits' effective-mood `@Redirect`. Confirmed SparkWitch server, local player, display only.
- `client/render/entity/` (2026-10-25): the entity render protocol, which keeps SparkWitch effects working with
  Entity Model Features (EMF), Entity Texture Features (ETF), animation resource packs (Fresh Animations and its
  Player Extension) and other model mods. EMF 3.3 animates a model while it renders, from the per-entity state ETF
  mounts at `EntityRenderDispatcher#render` HEAD, and its `frame_time` is the client's global last-frame duration. So a
  model drawn outside that entry gets no state or the last-mounted entity's, and an entity drawn twice in one frame
  advances its animation twice. Three tools, all render-thread only:
  - `EntityRedraw.draw(dispatcher, entity, tickDelta, camera, provider, light)` is the only way to draw an entity again
    outside the world's entity loop. It goes through `EntityRenderDispatcher#render`, placed like
    `WorldRenderer#renderEntity`; `client/mixin/render/EntityRenderProtocolDispatcherMixin` skips shadow, fire and
    hitbox while `isActive()`. Feature, label and look gates stay with the caller. EntityCulling cancels
    `WorldRenderer#renderEntity`, never the dispatcher, so it does not stop a redraw.
  - `EntityModelCapture` lends the exact body geometry the world pass drew. A `Recorder` opened at
    `WorldRenderEvents.START` receives, through `EntityModelCaptureMixin` (the single `EntityModel#render` call in
    `LivingEntityRenderer#render`, priority 2100, outside the Blind gate's 2000), the body model's vertices in
    camera-relative world space for each entity it wants, keyed on the outermost `EntityRenderDispatcher#render`
    entity (so a replaced body drawn under it counts); they go through vanilla `VertexConsumers.union`. Feature layers,
    shadows and labels are never recorded, nor anything inside a redraw or a secondary pass. An entity the world pass
    did not draw (frustum, Sodium or EntityCulling culling) is not recorded; redraw it. Never redraw an entity the
    world pass drew in the same frame.
  - `SecondaryWorldPass.run` wraps every second `WorldRenderer#render` in a frame (today the scope picture-in-picture).
    While it runs, `SecondaryWorldPassFrameClockMixin` makes `RenderTickCounter.Dynamic#getLastFrameDuration` report
    `FROZEN_FRAME_TICKS` (2e-8 ticks, never 0, because packs divide by `frame_time`), so frame-time animation evaluates
    the frame's state again instead of playing at double speed. Inside a vanilla world render that value only feeds the
    entity-outline and Fabulous! post processors' time. Recorders and the Blind's world hooks ignore such a pass.
  - `EmfVanillaModel.when(condition)` is an optional, reflective bridge to EMF's
    `EMFAnimationApi#registerVanillaModelCondition`: while a condition holds for an entity, EMF draws it with its
    vanilla model and vanilla pose (no pack geometry or animation). A condition that throws counts as true; without EMF
    or its API nothing is registered. Today only the Blind uses it (other players while the view is active).
  `verifyEntityRenderProtocol` scans `src/main/java` and `src/client/java` (comments stripped) and fails on an
  `EntityRenderer#render` or `EntityRenderDispatcher#render` call outside `EntityRedraw`, on a
  `worldRenderer.render(` call that is not inside `SecondaryWorldPass.run(`, and on any `getEntityModelLoader()` call.
  Rules for new roles and features:
  - Pose through vanilla inputs (`getArmPose`/`ArmPose`, sneaking, riding, `setAngles` arguments), never by writing
    `ModelPart` angles after `setAngles`: EMF animates after `setAngles` and overwrites every part a pack animates,
    while Fresh Animations reads the vanilla rotation and blends to it for an arm "action" (crossbow hold, bow).
  - Packs also read entity state that no vanilla pose input carries. Fresh Animations' player add-on raises the arm
    of anyone whose hand holds an item (`is_holding_item_right/left`), sits on `Entity#hasVehicle` (`is_riding`), and
    reads held-item NBT for maps and shields. An effect that must show vanilla poses whatever the pack registers an
    `EmfVanillaModel.when` condition (the Blind). A non-player drawn as a player reports what a player in that pose
    would through vanilla state, for its own draw only (the Magician puppet's seated frames, measured 2026-10-25).
  - A model posed by hand outside its own entity's render (the Mini Wither) is built from its `TexturedModelData`,
    never from `EntityModelLoader#getModelPart` (hence the `getEntityModelLoader()` guard): EMF replaces and animates
    models handed out there with whatever entity is mounted (the owner), so a pack animation would overwrite the pose.
    A model taken from `EntityRendererFactory.Context#getPart` for an entity's own renderer is fine.
  - Hide a model part with `visible = false`, never `hidden`: an EMF part with `attach: false` has no cubes of its own.
    ETF's villager nose and coat copy only the pose and ignore both.
  - Change a player's skin at `AbstractClientPlayerEntity#getSkinTextures`. A swap only at
    `PlayerEntityRenderer#getTexture` can run after ETF's RETURN hook, which then draws the real skin's features.
  - A consumer or provider handed to a renderer in a secondary draw must go dead after it (PatPat 1.3 keeps them, see
    the Blind).
- `role/neutral/fiend/`: Fiend rules (`FiendRules`), side-safe predicates (`FiendParticipation`), the
  `sparkdlc:fiend_moment` world component and its pure state, dormant immunity and hit reactions, cooldown
  aura, bomb-pass ledger, swallow block, last-one-standing exclusion (`FiendWinExclusion`), the Fiend Moment
  shop, economy, win listener, lifecycle and owned effects, the moment-only Dash (`FiendDashRules`,
  `FiendDashService`, `FiendNetworking`, `net/UseFiendDashC2SPayload`), and the dormant feign death
  (`FiendFeignRules`, `FiendFeignState`, the owner-only `sparkdlc:fiend_feign` player component
  `FiendFeignComponent`, `FiendFeignService`, the server-only fake-corpse registry `FiendFakeBodies`). Its mixins live
  in `mixin/role/neutral/fiend/` and `client/mixin/role/neutral/fiend/`; client presentation (countdown HUD, Dash HUD, feign HUD, outline
  decision) in `client/role/neutral/fiend/`.
- `role/neutral/ferryman/`: the Charon (`sparkdlc:charon`, 卡戎, PR #202) and its Lost Souls (`sparkdlc:lost_soul`,
  never drawn; only the Soul Moment assigns it). Both register right before the Insider; in the assassin-guess order the
  Lost Soul follows the Charon. Rules and the side-safe predicate (`FerrymanRules`, `FerrymanParticipation`); the
  owner-only `sparkdlc:ferryman` player component (`FerrymanPlayerComponent`: pardon and ferry cooldowns, which the
  owner's client counts down locally, the server-only pending window and pending 瞥视 mark, the 瞥视 id set and the 怜悯
  marks, which map each dead player to the body entity that was ferried, the body id staying on the server (the owner's
  client receives only the dead players, so the sync format is unchanged); `RoleAssigned` and
  `ResetPlayer` give a Charon the 60 s round-start pardon cooldown) and the server-only `sparkdlc:ferryman_feign`
  component (`FerrymanFeignComponent`).
  - Pardon (`FerrymanPardonService.answer`, the immunity `sparkdlc:charon_pardon` of the attack core, tenth in
    `SparkDLC#registerProtections`, asked before every shield in both damage modes; owner ruling 3, 2026-12-03): its
    classic hook `mixin/role/neutral/ferryman/GameFunctionsFerrymanPardonMixin` is a cancellable HEAD guard on Wathe's
    5-arg `killPlayer` at priority 1200 (pinned in `watheCommonMixinContracts`), never a `KillPlayer.BEFORE` listener,
    so it sees `force` and keeps `spawnBody`; on the pool it holds only a hit that would kill
    (`BodyDamageService.wouldBeLethal`), and any other hit lands. It holds nothing for a forced kill, a
    SparkTraits-terminal reason or a Savior weapon reason (`SaviorRules.isTerminalKill`), a kill without an attacker or by the Charon itself, `wathe:fell_out_of_train`,
    `wathe:escaped`, `wathe:vanilla_death`, `wathe:drowned` (`FerrymanRules.UNHELD_DEATH_REASONS`, `mayHoldKill`), its
    own replay, or a Charon that is not playing and alive or is swallowed. A marked attacker's lethal hit is answered
    by the gaze feign first, and 瞥视 is consumed when the feign starts (an attacker that cannot feign keeps the mark
    and the hit falls through to the pardon). Otherwise a ready Charon with no open window gets a 1.5 s window
    (`PARDON_WINDOW_TICKS` 30, PR #232); a second lethal hit inside it kills normally. A press closes the window,
    re-arms 5 s and schedules the attacker's 瞥视 1.5 s later (`GAZE_MARK_DELAY_TICKS`, one server-only pending mark on
    the component, never synced or saved): until it lands the attacker's next lethal hit meets no gaze and a running
    cooldown, so it kills. The mark lands only while the Charon is still playing and alive, and any committed death of
    the Charon, a re-role or a reset drops it. `onPress` outside a window (PR #232): a running cooldown only reports
    its remaining seconds (`message.sparkdlc.ferryman.pardon.cooling`) and is never extended; otherwise the press is
    a whiff that starts `PARDON_WHIFF_COOLDOWN_TICKS` (15 s), except for a swallowed or spectating Charon, whose press
    does nothing. A lapsed
    window replays the held attack unchanged (killer, reason, `spawnBody`, not forced, its pierce and shield flags)
    only while the Charon is still playing and alive, in either mode as an ordinary kill call through
    `AttackScope.replayHeld`, which asks only the protections after the pardon (no protection answers one attack
    twice); any committed death of the Charon (`KillPlayer.AFTER`) closes the window.
    Three cues carry the pardon to the Charon's ears (owner 2026-12-06): `sparkdlc:entity.warden.heartbeat` when
    the window opens, `sparkdlc:item.shield.block` when a press refuses the held death, and
    `sparkdlc:role.ferryman.pardon_failed` (vanilla redstone-torch burnout) for a whiff and for a lapsed window (duller);
    each is played to him alone through `ServerPlayerEntity#playSoundToPlayer` plus a quieter copy to everyone nearby, and
    all three are vanilla-event aliases in `assets/sparkdlc/sounds.json`, so re-voicing them is a resource change. They
    and the feign heartbeat below form the `ferryman_pardon` event volume group (`EventSoundGroup.FERRYMAN_PARDON`, one
    row under the neutral roles of the audio page).
  - A destroyed ferried body is reported by Wathe's own body bag (`BodyBagItemFerrymanFeignMixin`), the Vulture
    (`FerrymanFeignService#onBodyDevoured`) and the coroner's bag (`CoronerBodyBagItem`, owner 2026-12-06, which pays the
    second share and marks the bagger exactly as the vanilla bag does).
  - Feign (`FerrymanFeignService`, 10 s; `FerrymanRules.canFeign` copies the Fiend's start gate: ACTIVE round,
    attacker playing and alive in the world, not already feigning, not swallowed, not in a Rift session, Kidnapper
    control, Raven Form or Seeker session): the attacker becomes a living spectator pinned to a fake corpse at its feet
    with a civilian cover role (`WraithBodyRoleAccess` plus SparkStrength's coroner record) and a random common Wathe
    reason (`FEIGN_CORPSE_REASONS`: knife, gun, poison, bat). Side doors are closed by
    `mixin/role/neutral/ferryman/ServerPlayerEntityFerrymanFeignMixin` (cancels spectator `attack`, vetoes every camera but the
    corpse and itself), `ServerPlayNetworkHandlerFerrymanFeignMixin` (drops spectator-menu teleports),
    `NoellesSwapperFerrymanFeignMixin` (drops a Swapper request naming a feigning player at HEAD, before its
    cooldown), the voice plugin (muted, still hears) and `BodyBagItemFerrymanFeignMixin` (refuses the fake corpse with
    FAIL and resyncs the bagger's client: body spawn packets, screen handler, cooldown). The player gets up in place
    with the saved game mode and facing; `FerrymanInstinctVeilComponent` (`sparkdlc:ferryman_feign_veil`, the one
    component synced to every client) then hides them from every instinct outline for 5 s through a hide result at
    priority 300 in `FerrymanClientHighlights` (the Fisher / SparkStrength hide), cleared on `ResetPlayer`. A Vulture
    that eats the fake corpse (`NoellesVultureFerrymanFakeBodyMixin`, after the eat receiver's `recordSkillUse`) kills
    the feigner with `sparkdlc:ferryman_feign` (forced, no body, registered SparkTraits-terminal at server start); the
    fake corpse itself never shows that reason. A real death, round reset or disconnect mid-feign drops the corpse (a
    disconnect gets the player up first). For the whole feign the feigning player hears `sparkdlc:entity.warden.heartbeat`
    every `FerrymanRules.FEIGN_HEARTBEAT_INTERVAL_TICKS` (30 ticks, owner 2026-12-06), played to them alone and cut with a
    `StopSoundS2CPacket` the moment the feign ends; it belongs to the `ferryman_pardon` volume group.
  - Ferry (`FerrymanFerryService`, secondary key, `net/FerrymanFerryC2SPayload` carrying the body's entity id): an
    active, non-spectator, unswallowed Charon off its 5 s ferry cooldown, and a real corpse whose owner Wathe holds dead
    (a Charon feign, Fiend, Magician decoy or SparkTraits fake body is refused like an untargetable one), passing
    `CanTargetBody`, not ferried yet, fresh (`isFreshBody`, 60 s), within 4 blocks feet to body and in line of sight;
    pays 50 gold and adds the 怜悯 mark. `FerrymanMercyService`: a ferried body that is bagged or eaten pays a
    still-active Charon 50 more and marks the destroyer, once; the Charon's own destruction pays nothing.
  - Shop (`FerrymanShopService`): crowbar 25 (refused on a full inventory) and the stock-1 Soul Moment 250 (refused and
    uncharged when no soul rises; a click is first answered by `FerrymanMomentService.requestPurchase` on
    `ShopPurchase.BEFORE`, see the consent step below; its description is two LORE lines, `shop.sparkdlc.ferryman.moment.description` and
    `.description.line2`, because vanilla tooltips never wrap and one line overflowed 1080p at the default GUI scale).
  - Soul Moment (`FerrymanMomentWorldComponent` + `FerrymanMomentRules` + `FerrymanMomentService` +
    `FerrymanWinService`): eligible souls are online ferried participants Wathe holds dead whose ferried body is still
    on the field (`FerrymanBodies.isFerriedBodyOnField`, owner 2026-12-06, "设定上应该是存在于场上且被摆渡的尸体才能复活":
    the 怜悯 mark records that corpse by entity id and owner, a bagged, eaten, revived-away or discarded body drops the
    mark and its soul with it, and both the offer and the raising ask again, so a body destroyed between the answer and
    the purchase refuses the purchase), that are not a Charon, whose death no pending SparkTraits Last Stand holds, and
    that are not an active Wraith. Consent step (PR #33): the
    Charon's click, checked for an active Charon, no running moment and enough gold, sends every eligible soul a
    revival offer (`round.revive.RevivalOffers`, 15 s; one per world at a time) and is denied with
    `message.sparkdlc.revive_offer.pending`, so no gold or stock is spent. Once as many as the soul target have
    accepted, or nobody is left waiting, and the round is still ACTIVE with the same active Charon online, the
    service replays the purchase through `PlayerShopComponent.tryBuy`, which re-checks stock, price and every other
    `ShopPurchase.BEFORE` listener, and `tryStart` raises only the accepted souls that are still eligible; nobody
    accepting tells the Charon `message.sparkdlc.revive_offer.denied`, the Charon dying, leaving or the round
    boundary withdraws the open offers. Up to one per 6 round participants rises (Wathe's
    `deadPlayers` entry removed by reflection, role written under the SparkFactionAPI replay cause
    `sparkdlc:ferryman_moment_revive`) in ADVENTURE with health, air and food restored, at the Charon, with a cleared
    inventory and then an empty derringer (`USED = true`; Wathe's reload-on-kill unchanged), a crowbar and a knife; its
    bodies are discarded and it leaves every voice group. Every third tick the server spawns soul-fire particles around
    each living, visible soul; nobody gets GLOWING. The win listener runs in phase `sparkdlc:ferryman_moment_win`,
    ordered after the Fiend's `sparkdlc:fiend_moment_win` and before `Event.DEFAULT_PHASE`: it steps aside on `TIME`
    (owner 2026-11-09: when the train clock runs out the round settles normally; the moment only blocks faction wins),
    blocks every other win while an outsider is alive (counted through `FiendWinExclusion.countsAsAlive`, owner D1),
    and otherwise wins neutral with the souls as co-winners. Two lists answer two different questions: the win gate
    counts the souls still STANDING (`FerrymanWinService.standingSouls`), so a moment whose souls are all down blocks
    its own tick instead of handing the Charon a win of his own, and the moment's tick then ends it the way the design
    asks for (the Charon follows the souls); the winners are every soul the moment raised that is still online and
    still holds the Lost Soul role (`FerrymanWinService.coWinners` over `FerrymanMomentWorldComponent.raisedSouls`, a
    transient roster the tick's prune of fallen souls from the members never touches), the souls that fell in that
    fight included (owner 2026-12-05: a soul that died winning the moment still wins with it; a soul re-roled by
    another system or gone from the server is not named). At the start (PR #33) the lit Wathe lamps of the Charon's
    carriage (`FerrymanCarriageLights`: a flood fill of the roofed interior from his feet that stops at
    train doors and passes other doors) go dark for 3 s under local leases of the shared lamp ledger
    (`SaboteurLightOutageService.darken`), which restores them after any overlapping Wathe blackout, lights sabotage
    or Sabotage skill and at the round boundary; nothing happens while a Wathe blackout is running. The Charon and
    every living soul keep an infinite, particle-free Night Vision for the whole moment (given back each tick if
    something clears it, removed when the moment or that soul ends, unless something else replaced it). At the same
    time `util/MomentTitle.show` (clears titles, 10/100/10 fade, subtitle, then title; the Shadow Jester showdown uses
    it too) shows everyone in the world `title.sparkdlc.ferryman.moment` (dark aqua, bold) over a subtitle: the red
    kill order `title.sparkdlc.lost_soul.warcry` for revived souls, the start message
    (`message.sparkdlc.ferryman.moment.start`, also sent in chat) for everyone else. Settlement exclusion (`FerrymanSettlement`,
    PR #232): a Charon that does not own a running moment with at least one soul is not alive for win determination,
    through `mixin/role/neutral/ferryman/GameFunctionsFerrymanSettlementMixin` (HEAD of `GameFunctions.isPlayerPlayingAndAlive`
    inside `StowawayWinScope`, so every `CheckWinCondition` listener, the Witch and Murderous Witch counts included)
    and through `FiendWinExclusion.countsAsAlive` (NoellesRoles moment triggers and head counts, the Taotie, the
    moment's own outsider count). The rule is conditional, so it is not in SparkFactionAPI's unconditional role-id
    set; `SparkDlcRoleRegistry.registerCharonConditionalSettlementExclusion` registers it as a conditional role
    (`SettlementExclusions.registerConditionalRole(FERRYMAN_ID, FerrymanSettlement::isExcluded)`), which
    `SettlementExclusions.isExcluded(game, uuid)` asks on server worlds for holders of the raw Charon role only. That
    reaches the counts SparkTraits makes outside Wathe's win dispatch with no SparkTraits change: the Final Moment
    trigger injected right before the dispatch (a soul-less Charon is no opposing faction, so no Final Moment starts
    against him alone and the round settles through the normal win check) and the round-end finalization check at
    `onWinDetermined` (he no longer keeps a sole surviving Loose End's win from being finalized). SparkTraits'
    other readers are no-ops for a neutral (Last Stand's civilian population gate, the killer-win `isInnocent`
    redirect, the Impostor cleanup, role-level Last Stand eligibility), and SparkStrength's only reader, the Shadow
    Jester showdown `livingOthers` count, is a `CheckWinCondition` listener that the win scope already covered. All
    souls dead kills the Charon and the Charon gone
    kills every soul, both forced with `sparkdlc:ferryman_moment_lost` (SparkTraits-terminal); round boundaries and a
    server stop end the moment silently.
  - Death reasons `sparkdlc:pardon_expired` (replay fallback for a held kill without a reason),
    `sparkdlc:ferryman_feign` and `sparkdlc:ferryman_moment_lost` are all Prophet group SUPERNATURAL. Deny lists
    (owner 2026-11-09: a controlled Charon uses neither key): `sparkdlc:ferryman_pardon` and `sparkdlc:ferryman_ferry`
    are on the Control Expert stun, Grand Witch Fear, Riftwalker session and Seeker session lists; only the pardon is on
    the Knight duel lock (skill-key-2 rule). Companion lists: SparkFactionAPI `AntiFastRoundRules` and SparkStrength
    `TaotieHeadRules` (daze). Forced-cooldown stores 23 `sparkdlc:ferryman_pardon` (nominal 5 s, the block cooldown, never forced while
    a window is open) and 24 `sparkdlc:ferryman_ferry` (nominal 5 s) in `RoleForcedCooldowns`, after the
    Medium's store 22. The Charon and then the Lost Soul (owner 2026-11-09) close the neutral block of the
    assassin-guess list, after Schrödinger's Cat and before the promotion tail; both roles register after the Medium
    and before the Insider (only Tono Hanna, PR #212, and 橘雪莉, PR #206, sit between them and the Insider), and
    their four components are appended after the Medium's two (only `sparkdlc:hanna_player` and
    `sparkdlc:sherry` follow).
  - Wiring: `FerrymanFeatureService.register()` (from `RoleEvents`) registers `FerrymanNetworking` (both
    payloads), the shop, pardon, feign, moment and win services, and a `CanSeeMoney` answer for the Charon.
  - Client (`client/role/neutral/ferryman/`, presentation and request trimming only): `FerrymanClient` (the G-key pardon request;
    the secondary-key ferry with its own body-only ray of 4 blocks plus the eye height, since the vanilla crosshair stops
    at 3; `isActiveLocalCharon` mirrors the server's acting gate), `FerrymanClientHighlights` (瞥视 only on marked
    attackers that are playing, alive and not spectating; amber only on fresh, targetable, unferried bodies, never
    reading fake-body state; pale blue on ferried bodies; a living Lost Soul, `isActiveLocalLostSoul`, sees the whole
    lobby at any distance, the Charon grey and everyone else red, PR #232, under the 瞥视 liveness rule, so a fallen
    soul keeps Wathe's spectator instinct and dead, feigning, swallowed or creative targets draw nothing; the veil
    hide; since PR #33 no viewer outlines a Lost Soul: PR #232's cyan marks of the souls for the Charon and for
    fellow souls are gone, and `client/mixin/role/neutral/ferryman/LostSoulInstinctMixin` wraps
    `WatheClient.getInstinctHighlight` so a Lost Soul target of a running round returns -1 for every viewer), `FerrymanHud` + `FerrymanHudRules` (pardon row above the ferry row in the shared
    bottom-right slot with the Fiend Dash layout and hotbar lift; `SaintHudLayoutRules` reserves both rows, as for the
    Specter), `LostSoulOrderHud` (PR #232: the red `hud.sparkdlc.ferryman.soul_order` line for a living Lost Soul at
    x 5, y `FiendMomentHudRules.MOOD_BLOCK_MAX_BOTTOM + 2`, under Wathe's FAKE-mood block, with the `showsHud` view
    gates) and `client/mixin/role/neutral/ferryman/FerrymanCohortRoleNameMixin` (PR #232: `game.tip.sparkdlc.lost_soul_cohort`
    in the souls' cyan under a Lost Soul's name tag for the Charon and for fellow souls, the third sibling of
    `WitchCohortRoleNameMixin` and `InsiderCohortRoleNameMixin`, pinned in `watheClientMixinContracts`).
- `role/neutral/murderouswitch/`: Murderous Witch feature, Death Ray, shop,
  and win rules.
- `role/jiahao/insider/`: Insider (`sparkdlc:insider`) rules, Team Jiahao membership predicates,
  the Team Jiahao third-faction lineup (`JiahaoThirdFactionLineup`, pure `JiahaoThirdFactionLineupRules`),
  task-money economy, shop, neutral master key doors, gun-punishment exemption, and Team Jiahao win seams. Its mixins live in `mixin/role/jiahao/insider/`; client presentation
  (instinct outlines, the "嘉豪同伙" label, the Team Jiahao end title) lives in
  `client/role/jiahao/insider/` and `client/mixin/role/jiahao/insider/`, registered once by `InsiderClient.init()`.
  - Partner generalisation (狮身豪, 2026-11-17): a SparkWitch partner is an Insider or a 狮身豪
    (`InsiderParticipation.isPartnerRole`; `isTeamRole` = partner or Corrupt Cop, `isSphinxHaoRole` by exact id). The
    lineup, the co-win rules (`JiahaoTeamWinRules.Kind` CORRUPT_COP < INSIDER < SPHINX_HAO, the tie order), the round-end
    rows, the end title, the cohort label and the Team Jiahao instinct views take any partner; a round with Insiders
    only behaves byte-for-byte as before. Insider-only features (kit, doors, shop, task money, `PoliceRoles`) keep
    `isInsiderRole` / `isInsider`; 狮身豪's own live in `role/jiahao/sphinxhao/`.
  - The Sniper (PR #245) is a Team Jiahao member but not a partner: `isTeamRole` includes it, `isPartnerRole` stays
    Insider or 狮身豪, and every place that should treat it like a partner asks `isSniperRole` too (instinct views,
    the cohort label, killer-style instinct light). `JiahaoTeamWinRules.Kind.SNIPER.partner()` is true, so a Sniper
    alone turns the team rules on; the tie order is CORRUPT_COP < INSIDER < SPHINX_HAO < SNIPER, so a living Insider
    or 狮身豪 outranks it as the primary winner. `JiahaoThirdFactionLineup.rolesFor` counts a pre-round forced Sniper
    as the present partner (SparkFactionAPI already counts it toward the faction cap), so `MAX_MEMBERS = 2` holds and
    the draw only adds the Corrupt Cop.
- `role/neutral/stowaway/`: Stowaway (`sparkdlc:stowaway`) rules, the opening loadout (`StowawayLoadoutService`),
  the settlement exclusion and round-end row rule (`StowawaySettlement`, `StowawayWinScope`), camouflage, whistle and
  heartbeat (`StowawaySkills`, `StowawayPlayerComponent`, `StowawaySkillC2SPacket`), and the kill reward and earned
  shield (`StowawayKillRewardService`). Its mixins live in `mixin/role/neutral/stowaway/`; client presentation (senses,
  the Survival Master instinct rule and the camouflage outline override, the camouflage skin, the skill HUD, the
  round-start "不欢迎登车" line) lives in `client/role/neutral/stowaway/` and `client/mixin/role/neutral/stowaway/`.
- `role/neutral/cat/`: Schrödinger's Cat (`sparkdlc:schrodingers_cat`) rules (`SchrodingersCatRules`: the killer's
  side and the transform gate), the spectre and transformation (`SchrodingersCatService`) and the settlement exclusion
  (`SchrodingersCatSettlement`). Its mixins live in `mixin/role/neutral/cat/`; the trait swap asks
  `SparkTraitsApi.replaceTraitsIneligibleForCurrentRole` directly. No client code.
- `role/neutral/koko/`: 泽渡可可 Sawatari Koko (`sparkdlc:koko`, color `0xA296CC`), contributed in PR #223, rebuilt
  in review on the Hanna model (owner spec and decisions 2026-11-13) and reworked on the owner spec of 2026-12-04 (the
  stream became a server-run minigame paid per Split Screen holder, the win no longer needs a stream, Speed III became
  a switch, coins and the Split Screen were added, the lightstick became single use); every number lives in
  `KokoRules`, the minigames' in `live/KokoLiveRules`.
  - Registration: a SparkFactionAPI neutral (Wathe-native NEUTRAL, FAKE mood so she has fake tasks, 10 s
    `maxSprintTime`, no round clock, no appearance condition) registered after 二阶堂希罗, before 规划大师 and the
    Insider (which stays last), and guessed in the neutral block after the Lost Soul. Drawn by Wathe's neutral pass;
    she is not settlement-excluded, so she counts as a living neutral for every other win. `SparkDlcRoles` exposes `KOKO_ID`
    and `koko()`. She is a Witch Trial girl (`OtherWitchRoles`), so the Grand Witch's held instinct shows her in the
    other-witch colour.
  - Mana without witch skills: a mana role in `WitchManaRules` (`isManaRole`) on the Murderous Witch's natural
    regeneration (owner 2026-11-13): 0 at the deal, 1 per 40 ticks, natural cap 150, `killReward` 0; since 2026-12-04
    `taskReward` is `KokoRules.TASK_MANA` (20 per completed fake task, like Hanna; like every task reward it may pass
    the natural cap). She is not in `isRegisteredSkillRole`, never gets an active witch skill and never appears in the
    `gui.sparkdlc.skills` panel; the shared mana HUD row shows her pool because it reads only `hasManaSystem()`.
  - Coins (`KokoEconomyService`, 2026-12-04): Wathe's `TaskComplete` fires for her fake tasks and pays
    `KokoRules.TASK_COINS` (50) through `PlayerShopComponent.addToBalance` (so the income record and the Snowball trait
    see ordinary income), only to a living Koko of an ACTIVE round in survival who is not a restricted Wraith and not
    an Impostor (the Impostor trait pays its holder's task income itself; #189: no double pay). It is her only coin
    income: she is not a `RoleEconomyRules` money role and, as a Wathe-native neutral, gets neither the killer passive
    income nor the custom-faction compensation. `CanSeeMoney` (`KokoShopService.moneyVisibility`) answers ALLOW for a
    living Koko and DENY for any other Koko (dead, or outside a running round), so Wathe's fallback never shows coins
    through her shop (the Saint, Noa and Hanna precedent); everyone else gets no answer.
  - Hub (`KokoFeatureService`, from `RoleEvents`): registers the four C2S payloads (`use_koko_stream`,
    `koko_live_input`, `koko_live_close`, `koko_speed_toggle`; receivers act on the server thread) and the three S2C
    types (`koko_live_open`, `koko_live_frame`, `koko_live_end`; the client registers their receivers), then, in order,
    the replay formatter, shop, economy, key, win, live sessions and the corpse / world-tick service. `RoleAssigned`
    runs `KokoStreamService.clear` (abort her session, clear the component, take back her Speed III) and starts the
    60 s opening stream cooldown (`INITIAL_COOLDOWN_TICKS`) for a drawn Koko; Wathe's `ResetPlayer` runs the same clear
    without the cooldown.
  - Live stream (`KokoLiveService`; sessions in memory, one per streamer UUID with a wrapping int session id, dropped
    at `SERVER_STOPPING`): the tablet's LIVE section and her shared ability key (G) both send the empty
    `use_koko_stream`. `tryGoLive` gates through the pure `KokoRules.streamVerdict` (real role, ACTIVE round, alive and
    not spectating, not swallowed, stunned or role-skill blocked (`KokoStreamService.isControlled`), not live (component
    flag or a session), stream cooldown ready, all silent; then Fear, which sends Grand Witch's "skill blocked" line;
    then 60 mana, else `message.sparkdlc.koko.no_mana`). A client that cannot receive `koko_live_open` is refused
    before anything is spent; `spendMana` re-checks the balance. Start: hard = her cheered mark, consumed by
    `KokoComponent.startLive`; a uniformly random `KokoLiveGameKind` from her RNG; `KokoLiveGame.create(kind, hard,
    seed)`; `koko_live_open` (session id, first frame) to her only; a beacon cue only she hears (going live no longer
    exposes her); replay `stream_start`. Input (`koko_live_input`) counts only from the session's own streamer with the
    matching id: both masks cut to `KokoLiveInput.ALL`, the latest held mask kept, pressed edges ORed until the next
    tick applies them once. `END_SERVER_TICK`, per session: ABORTED when the round is not ACTIVE, she is dead, no
    longer a Koko, swallowed, an alive spectator (pulled into a Rift Gate), or her component names another session
    (`mayContinue`); else apply the input, `serverTick()`, and send `koko_live_frame` to her and every viewer (each
    send gated by `canSend`). A game still RUNNING after `KokoRules.STREAM_MAX_TICKS` (120 s; coordinator
    2026-12-04, so she cannot hold a Crossing stream open on the sidewalk) counts as a FAILURE. An outcome other than
    RUNNING settles: `KokoRules.trafficFor(outcome, n, hard)` with n = split-screen holders alive at
    settlement pays n × 50 on SUCCESS (n × 100 when hard, `HARD_SUCCESS_MULTIPLIER`) and n × 25 on FAILURE (hard does
    not change it), so a stream with no holder pays nothing; SUCCESS also opens the 15 s "see everyone" window
    (`startInstinctAll`, `INSTINCT_ALL_TICKS`); a level-up or bass cue for her; the Speed III unlock check.
    `koko_live_close` from her matching session ends it as CLOSED; a disconnect (`ServerPlayConnectionEvents.DISCONNECT`,
    run on the server thread) ends it as ABORTED for the viewers only; a streamer missing from the player list is the
    ABORTED backstop. `finish` is the one end path: drop the session, `endLive` (the 30 s `COOLDOWN_TICKS` from that
    tick, a later forced ready tick kept), an action-bar line to her
    (`message.sparkdlc.koko.live.success|failure|closed|aborted`), `koko_live_end` (result byte `RESULT_SUCCESS` 0,
    `RESULT_FAILURE` 1, `RESULT_CLOSED` 2, `RESULT_ABORTED` 3, and the traffic paid) to her and that tick's viewers,
    replay `stream_end`. One chance per stream: the first failure ends it. CLOSED and ABORTED pay nothing; all four
    ends start the cooldown. While live she cannot corpse-stream or use a lightstick.
  - Viewers (`KokoLiveService.viewers`, recomputed every tick from the streamer's world): every living split-screen
    holder (`KokoSplitScreenService.isHolder`) and every spectator that is not a living participant
    (`isSpectator() && !isPlayerPlayingAndAlive`: a dead participant or a spectator-mode player), never the streamer
    herself (she has the full screen). A holder who loses the item stops receiving frames on the next tick. Viewers get
    only the frame and end packets, never her component.
  - Minigames (`live/`, common, pure Java with no world access; `KokoLiveGame` draws every random choice from a
    `SplittableRandom` seed, so a seed replays the same game): 20 sim ticks per second; normal advances 1 sim tick
    per server tick, HARD 3 every 2 (an accumulator: `NORMAL_ACCUMULATION` 2, `HARD_ACCUMULATION` 3, 2 per sim tick),
    so everything, the move cooldown included, runs 1.5x; a 30-sim-tick warm-up before the snake moves or the first
    serve. `KokoSnakeGame`: 8x8 grid, length 4 heading right, one step per 6 sim ticks, a 2-turn buffer (a reversal
    is ignored), one bean on a random free cell, +1 length and progress per bean, goal 12 (hard 18); wall or self =
    FAILURE, a full grid = SUCCESS. `KokoPongGame`: a 64 x 80 field, her paddle at the bottom (held LEFT / RIGHT), a
    slower top opponent that reacts late and aims with a random error; the serve leaves the centre downwards at 18-38
    degrees from vertical (past a paddle left in the middle), the hit position sets the bounce (up to 55 degrees), each
    hit speeds the ball 5% up to 2.4; past the top = +1 and a new serve after 20 sim ticks, past the bottom = FAILURE;
    goal 3 (hard 5). `KokoCrossingGame`: 7 lanes between the start sidewalk (row 8) and the far one (row 0), each a
    ring of 24 cells over a 15-cell road with its own random direction, speed (0.05-0.12 cells per sim tick) and 1-3
    cars, every gap long enough to keep her column free for 24 sim ticks (no lane is ever closed); UP / DOWN moves one
    row, then 10 sim ticks (0.5 s, normal) before the next move, presses in between dropped; the far sidewalk = +1
    and back to the start; a car over her column in her lane = FAILURE; goal 2 (hard 3). Contract types:
    `KokoLiveGameKind` (SNAKE 0, PONG 1, CROSSING 2, explicit wire ids, never `ordinal()`; `translationKey()` =
    `hud.sparkdlc.koko.live.game.<name>`), `KokoLiveInput` (UP 1, DOWN 2, LEFT 4, RIGHT 8, ALL 15),
    `KokoLiveOutcome` (RUNNING, SUCCESS, FAILURE), and the sealed `KokoLiveFrame` (one record per kind; wire: kind
    byte, hard, progress byte, goal byte, then the kind's fields, velocities included for client extrapolation;
    `read` throws a `DecoderException` on an unknown kind or an out-of-range field, which drops the connection).
  - Split Screen (`KokoSplitScreenItem`, `sparkdlc:koko_split_screen`, `maxCount(1)`; registered in `SparkDlcItems`
    after every existing item so earlier raw ids keep their order, accessor `kokoSplitScreen()`, listed after the
    lightstick in the creative tab, model and texture `item/koko_split_screen`; `SparkDLC` puts both Koko items in
    NoellesRoles' hidden equipment registry, so neither shows in hand). `KokoSplitScreenService`: a holder is a living
    participant (`SparkPlayers.isLivingParticipant`) other than a Koko with the item anywhere in the inventory (main,
    armour, off hand); holders multiply her stream's payout, watch it and are outlined by her instinct key.
    `useOnEntity` on a player: the client answers CONSUME (no swing, no prediction); the server runs `give`:
    `KokoRules.giveVerdict` (the giver a living, unswallowed participant of an ACTIVE round, any holder, Koko or not,
    else a silent refusal; the target a different living, unswallowed participant, not a Koko, not already holding
    one, with a free slot among the first 9). Every target refusal shows the giver the same
    `message.sparkdlc.koko.split_screen.refused`, so it never says which. On GIVE one copy goes to a free hotbar slot
    (`ShopEntry.insertStackInFreeSlot`), the giver's stack shrinks, the giver alone hears a soft pickup cue and reads
    `split_screen.given` with the target's name, the target reads only the anonymous `split_screen.received`, replay
    `split_screen`; the server answers CONSUME too, so nobody sees an arm swing.
  - Holders and the keyed instinct: the world tick (`KokoStreamService.tick`, `END_WORLD_TICK` every
    `SPLIT_SCREEN_REFRESH_TICKS` = 10) counts the holders once per world and only when a living Koko is in it, stores
    them on each living Koko's component (synced only on change) and empties them for anyone else; for a living Koko
    it also checks the Speed III unlock and re-applies Speed III while it is on; it drops a live flag no session backs
    any more (a server restart, a lost session). `idle()` lets it skip everyone without Koko state. The client
    `KokoInstinctHooks` answers `withKeybind(OUTLINE_COLOR, OUTLINE_PRIORITY)` (90), never `always`, for every target in
    `splitScreenHolders()` while she is a living, unswallowed Koko, and for every other living player while
    `isInstinctAll` (15 s after a success); target gates: alive, not spectating or creative, not invisible (to her), not
    swallowed, not trait-hidden (`SparkTraitsApi.isInstinctHidden`). It is an ordinary keyed instinct, so Fear, the
    Control Expert Disruptor, the instinct toggle and every `skip()` or higher answer still hide it; nobody sees her
    through walls because of her stream.
  - Lightstick (`KokoLightstickItem`, `sparkdlc:koko_lightstick`, `maxCount(1)`, hidden equipment, single use since
    2026-12-04): a right-click by a living Koko of an ACTIVE round who is not live and not yet cheered
    (`KokoRules.lightstickUseDenial`, applied on both sides to synced state so her client never swings for a refused
    use; refusals `message.sparkdlc.koko.lightstick.unavailable|live|already_cheered`) consumes it
    (`decrementUnlessCreative`) and sets the cheered mark (`KokoComponent.cheer`), with a pling only she hears,
    `lightstick.cheered` and replay `lightstick`. The mark makes her next stream hard (doubled success traffic, the
    1.5x clock and the higher goals) and is consumed when that stream starts. Nobody else can use it. Tooltips
    `item.sparkdlc.koko_lightstick.tooltip.usage` and `.single_use`.
  - Corpse stream (`KokoStreamService`, `UseEntityCallback` in phase `sparkdlc:koko_corpse_stream` after the default
    phase, so every lock guard has already refused a locked player; main hand, a Wathe `PlayerBodyEntity`): no mana
    spent; only the clicked body gets vanilla Glowing for 50 s (everyone sees it); she gains +20 mana
    (`KokoRules.corpseManaGain`: never past her natural cap `WitchManaRules.naturalCap`, nothing at or above it) and
    +100 traffic, and the corpse stream's own 30 s cooldown starts (`CORPSE_COOLDOWN_TICKS` on `corpseReadyTick`,
    independent of the stream cooldown and of the forced-cooldown store; ready at the deal). Once per dead player per
    Koko (`corpseKey`: the body's player UUID, kept in her component, so a repeated feigned death pays once).
    `KokoRules.corpseVerdict`: role, round, control and aim gates (`canHit`, which NoellesRoles turns off for a
    Scavenger-hidden body, `CanTargetBody` and line of sight; vanilla checked the range) pass the click on; Fear, a
    running stream (`message.sparkdlc.koko.corpse.live`), the corpse cooldown (`corpse.cooldown`) and an already
    streamed corpse (`corpse.already`) each refuse with their own action-bar line, and a refusal still consumes the
    click. A fake body is streamed like a real one, so the stream never reveals a feigned death. On success the players
    around her hear a cue, she reads `corpse.streamed` (traffic and mana gained), replay `corpse_stream`, and the Speed
    III unlock is checked. Her own client answers SUCCESS for a body so the same click never also uses the held item;
    it predicts nothing else.
  - Speed and win: both thresholds come from the synced round roster (`GameWorldComponent.getAllPlayers`, PR #9), so
    the server and her HUD agree: `KokoRules.winTraffic` = players / 4 (integer division) × 100 + 500 (PR #10; 700
    with 8 players, 800 with 12), `speedTraffic` = half of it. Holding `speedTraffic` unlocks Speed III for the rest
    of the round (`KokoComponent.unlockSpeed`, `message.sparkdlc.koko.speed.unlocked`; spending traffic never locks it
    again), checked by the world tick, after every stream settlement and corpse stream, and before a toggle. It starts
    off: her Role Skill 2 key (N, `SecondaryAbilityRegistry` in `KokoClient`) sends the empty `koko_speed_toggle`,
    which `KokoSpeedService.toggle` gates through `KokoRules.speedToggleVerdict` (a living, uncontrolled real Koko in
    an ACTIVE round, silent; then Fear; then the unlock, else `speed.locked` with the threshold) and flips: on = an
    infinite ambient Speed III (amplifier 2, no particles, icon shown; skipped when she already has an infinite Speed of
    at least that level), off = `removePermanentSpeed`, which removes only that exact effect (infinite, amplifier 2,
    ambient), so a Speed from anything else is left alone: vanilla keeps a weaker-but-longer Speed as a hidden layer and
    `removeStatusEffect` drops the whole stack, so it reads the stack back through the effect's NBT (`hidden_effect`),
    takes her layer out wherever it sits and re-adds the others weakest first; `speed.on` / `speed.off` on the action bar.
    `KokoStreamService.clear` (role assignment, `ResetPlayer`) removes it too, and Wathe's reset clears every effect
    at the round's end. `KokoWinService` runs in phase `sparkdlc:koko_stream_win`, ordered after the Fiend's and the
    Charon's phases and before `Event.DEFAULT_PHASE` (a default-phase `block()` from the Murderous Witch or the witch
    faction would otherwise hide it): alive, not swallowed or spectating (a Rift Gate occupant) and `winTraffic`
    (`KokoRules.wins`; live or not since 2026-12-04) is `neutralWin(koko)`; anything else is `null`, so she never
    blocks another side.
  - Removed on 2026-12-04, with nothing left behind: the 10 s vanilla Glowing on going live, the 20 s stream with its
    10 traffic per second (`KokoRules.pulseDue`), the instinct showing everyone for the whole stream, the half sprint
    drain while live (`KokoStaminaService` and `mixin/role/neutral/koko/KokoSprintDrainMixin`, whose
    `sparkdlc.mixins.json` entry went with it), the corpse cluster (`corpseCluster`, up to 3 bodies within 5 blocks),
    the cooldown shared by both streams (45 s), and the reusable lightstick (Speed II and doubled traffic for 10 s, a
    30 s item cooldown that had a `RoleItemCooldownNominals` entry). Her 10 s `maxSprintTime` stays.
  - Shop (`KokoShopService`): rebuilt on both sides from the exact synced role (`KokoParticipation.isKoko`), SparkTraits
    entries captured first and restored after (`TraitShopEntries`). Two entries: the Split Screen, a normal Wathe coin
    `TOOL` row for `SPLIT_SCREEN_PRICE` (25) through the Charisma discount (`SparkTraitsApi.discountShopEntryForCharisma`),
    no stock limit, Wathe's default purchase into a free hotbar slot, else the second row; and the lightstick, a 0-coin `TOOL` row whose
    `onBuy` (`buyLightstick`) charges `LIGHTSTICK_PRICE` (200) traffic on the server (the Riftwalker Rift Gate pattern;
    refunded when the insert into a shown slot fails, `LimitedInventoryDelivery`), with a deny-only `ShopPurchase.BEFORE` for the readable refusal
    (`KokoRules.lightstickDenial`, in order: not a living participant, already cheered, already holding a lightstick,
    full hotbar, not enough traffic; `shop.error.sparkdlc.koko.*`). `client/text/ShopCurrencyTexts` labels the
    lightstick's price (`gui.sparkdlc.shop.traffic_price`); Wathe labels the Split Screen. No knife and no lockpick
    (owner 2026-11-13); kills pay nothing.
  - Key (`KokoKeyService`): one `noellesroles:neutral_master_key` per living final Koko at `ON_FINISH_INITIALIZE`, and
    a SparkWitch-owned `DoorInteraction` listener on both sides (train doors and key-locked room doors, 10 s key
    cooldown) that reuses `InsiderDoorRules.masterKeyDoorResult`, so her doors do not depend on SparkStrength.
  - State: `KokoComponent` (`sparkdlc:koko_player`, `NEVER_COPY`, in the CCA list after 二阶堂希罗's two and before
    the Criminal Reasoner's). Server state: traffic; the live flag and session id (`KokoLiveService` owns the session
    itself); three absolute world ticks (stream ready, corpse-stream ready, end of the "see everyone" window); the
    cheered mark; the Speed III unlock and its switch; the holder set last counted; the streamed corpses (server only).
    Sync is owner-only (`shouldSyncWith` = her) and carries everything but the streamed corpses (traffic, live, session
    id, the three ticks, cheered, unlocked, on, the holder UUIDs, at most 256; `applySyncPacket` rejects a larger
    count); her HUD, tablet LIVE page and instinct outline read the getters and count the ticks down against the
    client world clock (the Noa precedent). NBT keeps traffic, the three ticks, cheered, unlocked, on and the streamed
    corpses; not the live flag or session id (a disconnect aborts the session) nor the holders (recounted within half
    a second). The forced-cooldown store `sparkdlc:koko_stream` (store 30) only moves the stream ready tick later.
  - Payloads and policy (records in `role/neutral/koko/net/`; rows in `config/payload-policy/actions.tsv`, generated
    into `net/policy/GeneratedPayloadPolicy`): `use_koko_stream` keeps Tono Hanna's cells (denied under the opening safe
    time, the stun, a Seeker session, a Rift Gate, Fear, the Knight duel's primary and the Taotie daze);
    `koko_speed_toggle` (owner 2026-12-04) has the same cells except DUEL_PRIMARY, which allows skill key 2 (N) by that
    column's rule; `koko_live_input` (`sessionId`, `held`, `pressed` bytes) and `koko_live_close` (`sessionId`) are
    allowed in every profile (closing must always work; input only reaches her own running session, which ends on
    death, a role change, the round's end or a swallow). The S2C `koko_live_open` (session id, first frame; streamer
    only), `koko_live_frame` (session id, frame; every server tick) and `koko_live_end` (session id, result byte,
    traffic) are not in the C2S table. Neither names the streamer: a living Split Screen holder must not learn from the
    wire who Koko is; her own client recognises its session id from `koko_live_open`
    (`KokoLiveClientState.isOwnSession`). The corpse stream and the Split Screen hand-over have
    no payload: they are vanilla right-clicks.
  - Tablet LIVE section (owner spec 2026-12-04): `TabletFeature.LIVE` (`"live"`, wire 5, after CAMERAS' 4), granted by
    `TabletChannelResolver.features` to an alive player whose real round role is Koko (a disguise never counts), and
    `TabletUiSession.Section.LIVE` (`screen.sparkdlc.tablet.tab.live`, no meeting features) appended last so the older
    sections keep their rail slots. The bit rides the existing feature mask, so the `TabletSnapshot` wire format did
    not change. She still gets SparkStrength's free tablet like every round role, and channels still come from identity
    on the server, so she reaches only the public proximity channel (owner 2026-11-13: no channel she has no right
    to). Client: `client/tablet/screen/TabletLivePage` (registered in `TabletScreen`) and the stateless
    `TabletLivePainter`: a status card (mana against 60, the stream's state, the cheered mark, the split-screen viewer
    count) read from her owner-synced component and shared mana every tick and frame (nothing from the snapshot but the
    bit), the three games with their normal and hard goals (`KokoLiveGame.create(...).goal()`), the payout rule, and a
    start button that sends `UseKokoStreamC2SPayload`, the ability key's request; it looks disabled while she is live,
    cooling or short of mana, shows "going live" for 1 s after a press, and the server re-checks everything. On
    success `koko_live_open` replaces the tablet screen with her live screen. Rail glyph `TabletIcons.broadcast`, accent
    `TabletTheme.LIVE` (her lavender over a deeper violet).
  - Replay (`KokoReplay`, skill events under her role id with plain data only, so each viewer reads their own
    language): `stream_start` (game wire id and hard: `stream_start` / `stream_start_hard`, `stream_start_unknown`
    without a known game), `stream_end` (result byte and traffic: `stream_success` / `stream_failure` /
    `stream_closed` / `stream_aborted`; an event without a result, recorded before the rework, reads as the plain
    `stream_end`), `corpse_stream` (the dead player's UUID in the data; `corpse_stream_unknown` without one),
    `lightstick`, and `split_screen` (whoever gave it as the actor, the receiver as Wathe's target;
    `split_screen_unknown` without one; under her role id because it is her item).
  - Client (`client/role/neutral/koko/`, presentation only; `KokoClient.init` from `SparkDLCClient`): one
    confirmed-server `HudRenderCallback` draws `KokoStreamHud` (pure `KokoStreamHudRules`: owner-only bottom-right
    rows in the Fiend Dash corner layout, top to bottom: traffic against `winTraffic`; the stream (live · game,
    cooling, needs 60 mana, ready with the G key); cheered; the "see everyone" countdown; the corpse stream (cooling,
    ready); split-screen viewers; Speed III (locked until N traffic, off / on with the N key)) and
    `live/KokoLiveViewerHud` (a 120 x 96 game window on the right edge, vertically centred, under
    `hud.sparkdlc.koko.live.viewer.title` with a blinking red dot; hidden with F1 and never for her own stream; moved
    left of the held tablet card through `TabletHeldHud.visible` / `occupiedWidth`, public for it). The three S2C
    receivers go through `live/KokoLiveClientState` (her own session's game for the HUD row; the latest frame of the
    one watched stream, dropped on its end packet or after `VIEWER_TIMEOUT_TICKS` (20) client ticks without a frame;
    reset on disconnect; the client tick counter used for extrapolation): `koko_live_open` opens `live/KokoLiveScreen`
    (replacing whatever is open, the tablet included), `koko_live_frame` feeds her screen or the viewer window,
    `koko_live_end` closes her screen without a close request back (`endByServer`) or the window. `KokoLiveScreen`:
    the game (up to 300 x 210) with LIVE / HARD tags, the game's one-line description, the controls and the close hint,
    and an End stream button; arrow keys, WASD and her movement bindings become `KokoLiveInput` bits
    (`live/KokoLiveHeldKeys`: two keys may share a bit, key repeat is not a new press), sent as `koko_live_input` on
    every press or held-mask change; leaving it any way but the end packet (Esc, the button, another screen, a
    disconnect) sends one `koko_live_close`; focus loss releases held keys; the game never pauses.
    `live/KokoLiveRenderer` paints a frame with plain fills inside a rect, for her screen and the viewer window alike:
    border, "progress / goal", the field fitted with its aspect kept, a slight red tint when hard, moving things
    extrapolated from the frame's velocities. Plus `KokoInstinctHooks` (above), the ability key (`onAbilityKey`, from
    `SparkDLCClient`'s ability chain) sending `use_koko_stream` with no prediction, the N key handler, and the mood flag
    `hud/mood_flag/koko.png`.
  - Lang: `role`/`announcement`/`game.win` keys for `koko` and `sparkdlc.koko`, `role.desc.koko`,
    `tip.letter.koko.tooltip1`-`6`, `hud.sparkdlc.koko.*` (corner rows, `live.viewer.title`, `live.progress`,
    `live.game.snake|pong|crossing`), `screen.sparkdlc.koko.live.*` (her live screen),
    `screen.sparkdlc.tablet.tab.live[.short]` and `screen.sparkdlc.tablet.live.*` (the tablet page),
    `message.sparkdlc.koko.*` (no mana, corpse, live results, lightstick, split screen, speed),
    `gui.sparkdlc.shop.traffic_price`, `shop.error.sparkdlc.koko.*`, the lightstick and Split Screen names and
    tooltips, and the thirteen `replay.skill.sparkdlc.koko.*` keys. The guidebook page is
    `guidebook/roles/sparkdlc/koko.json` (Chinese).
  - Game tests: `KokoRulesGameTest` (pure rules: the payout per holder, the win without a stream, the Speed III
    unlock, the go-live, corpse, speed-toggle and give verdicts, the lightstick denials) and `KokoLiveGamesGameTest`
    (fixed seeds: the frame wire round trip, goals per mode, the snake's wall, self and beans up to a win, Pong's idle
    loss and a tracking win, Crossing's safe sidewalk, move cooldown and the 1.5x hard clock), both listed in the
    gametest `fabric.mod.json`.
- `role/neutral/criminalreasoner/`: 犯罪推理学家 Criminal Reasoner (`sparkdlc:criminal_reasoner`, color `0x704B4B`),
  contributed in PR #228 (ported from the Parox NoellesRoles build) and fixed in review; every number lives in
  `CriminalReasonerRules`.
  - Registration: a SparkFactionAPI neutral (Wathe-native NEUTRAL, FAKE mood so he has fake tasks, 10 s
    `maxSprintTime`, no round clock, no appearance condition) registered after 泽渡可可 and right before the Insider
    (which stays last), and guessed in the neutral block right after 泽渡可可. Drawn by Wathe's neutral pass, not
    settlement-excluded. Not in `isRegisteredSkillRole` (that list hands out witch skills), never in the
    `gui.sparkdlc.skills` panel. `SparkDlcRoles` exposes `CRIMINAL_REASONER_ID` and `criminalReasoner()`.
  - Kit (`CriminalReasonerRuntime`): `RoleAssigned` resets his component and blocks revolver pickup; at
    `ON_FINISH_INITIALIZE` each living final Reasoner without one gets one `noellesroles:neutral_master_key` (Koko
    pattern) and a SparkWitch-owned `DoorInteraction` listener on both sides opens train doors and key-locked room
    doors through `InsiderDoorRules.masterKeyDoorResult` with the 10 s key cooldown.
  - Attribution: `KillPlayer.AFTER` records victim → killer for every Reasoner in the round (server-only answer key in
    `CriminalReasonerComponent`, never synced). A death with no killer counts as self-inflicted only for
    fell-out-of-train, shot-innocent, mental breakdown and escaped; any other killer-less death is never recorded and
    never offered. A SparkTraits Last Stand interception is not a death.
  - Reasoning (shared ability key, `request_criminal_reasoner` → S2C `open_criminal_reasoner_s2c` roster →
    `confirm_criminal_reasoner`): the roster lists only recorded, unsolved dead victims and every other round player
    as a suspect (≤ 64 each), bound to a 30 s server session. Right: +1 solved victim, +1 invisibility charge, 5 s
    cooldown, and 5 s later every living police role (`PoliceRoles`, `CriminalReasonerRules.receivesNotice`; owner
    2026-11-20, before that everyone but him) reads the anonymous "有人看穿了列车上的命案" notice; with no living police
    nobody does. Wrong: 60 s cooldown.
    The opening cooldown is 45 s. All three timers read one clock, `MinecraftServer#getTicks()`; the cooldown is a
    static per-player deadline mirrored to the owner's component in whole seconds, cleared at round start and on
    Wathe's `ResetPlayer`.
  - Invisibility (secondary ability key, `criminal_reasoner_invisibility`): one charge → 20 s vanilla Invisibility
    (no particles, icon shown); refused while already invisible. While a Reasoner is invisible every client hides his
    instinct outline (`CriminalReasonerClientModule`, colour -1 at priority 1100, above the Specter mark's 1000);
    other invisible players are untouched.
  - Gates: every payload re-checks the exact role, an ACTIVE round, alive and not spectating, not swallowed, not
    stunned, not SparkTraits role-skill-blocked, and Grand Witch Fear (with its own line). The three ids have rows in
    SparkFactionAPI's payload policy table (G pair like 橘雪莉's 推演 pair; the invisibility like the other key-N skills,
    allowed in a Knight duel).
  - Win: own early phase `sparkdlc:criminal_reasoner_win`, ordered after the Fiend, Charon and Koko phases and before
    the default (a default-phase `block()` would hide it): a living, non-spectating, unswallowed Reasoner with
    `floor(round players / 3)` (min 1) solved victims wins alone (`neutralWin`); otherwise `null`. A Reasoner forced in
    mid-round gets his threshold at `RoleAssigned`.
  - Forced cooldown: store 31 `sparkdlc:criminal_reasoner_reasoning` (nominal 60 s).
  - Replay (`CriminalReasonerReplay`, skill events under the role id): success / fail with victim and suspect.
  - Client (`client/role/neutral/criminalreasoner/`, `client/hud/CriminalReasonerHudRenderer`, presentation only): the reasoning
    menu (victim grid, then alive / dead suspects), three bottom-right HUD rows (key or cooldown, progress, charges or
    invisibility countdown) reserved in `SaintHudLayoutRules`, and the key handlers, which drop presses a dead,
    spectating or swallowed Reasoner makes.
  - Lang: `role`/`announcement` keys for `criminal_reasoner` and `sparkdlc.criminal_reasoner`, the win subtitle
    `game.win.criminal_reasoner` (PR #23; Wathe's round-end screen reads `game.win.<path of the first winner's role>`
    on a neutral win), `screen.sparkdlc.criminal_reasoner.*`, `tip.sparkdlc.criminal_reasoner.*`, `hud.sparkdlc.criminal_reasoner.*`
    and the two `replay.skill.sparkdlc.criminal_reasoner.*` keys.
- `role/neutral/rivalblades/`: the Rival Blades (`sparkdlc:rival_blades`, 对立双刃), owner 2026-12-08: a crossover
  role adapted from StarRailExpress's `rival_blades` (`THIRD_PARTY_NOTICES.md`, "StarRailExpress Rival Blades"); the
  owner's pasted Chinese text is the spec where it differs from the upstream code (shields = starting player count,
  the winner keeps 1 shield, +1 shield for the civilian or neutral choice, the duel on the train with no arena, the
  body-part pool instead of virtual health).
  - `RivalBladesRules`: ids, colours (role colour, crimson / azure side colours, gold after the duel), every number
    (tiers, combo, parry, clash, dodge, heavy strike, item grants, out-of-combat drain, 「角争」) and the pure predicates.
  - `RivalDuelWorldComponent` (world CCA `sparkdlc:rival_duel`, auto-synced to every client): the pair table
    `Duellist(id, rival, side, phase, chosen, cloak)`, `Phase {DUELING, WON_PENDING, WON_DECIDED}`,
    `Choice {NONE, CIVILIAN, KILLER, NEUTRAL}`. Its static helpers answer on both sides: `isDueling`, `isDuelPair`,
    `rivalOf`, `side`, `phase`, `seesAll`. Everything else that asks "is this a duel" reads these, never the role.
  - `RivalBladesPlayerComponent` (player CCA `sparkdlc:rival_blades_player`, `NEVER_COPY`): the server-authoritative
    duel and combat state (shields, tier, duel clock, combat clock, item grant stage, combo, parry, stagger, dodge
    frames, clash); never saved across rounds.
  - `RivalBladesFeatureService` is the one hub line; it registers the services below.
  - `RivalDuelService`: Wathe deals the role as a spawn group of two in one neutral slot (as the 双面怜人); at round
    start the dealt Rival Blades are paired, an odd one out turns one plain Civilian seat into its rival (replay cause
    `sparkdlc:rival_blades_partner`, message `message.sparkdlc.rival_blades.partner_seat`), and a lone one with nobody
    to take wins the duel at once (`message.sparkdlc.rival_blades.no_rival`). Each duellist starts with as many shields
    as the round's starting player count and an awakened Rival Longblade; everyone hears
    `message.sparkdlc.rival_blades.entry` as a title and a chat line. A Rival Blades made mid-round (`RoleAssigned`
    while ACTIVE) waits for another one and pairs with it, or wins alone after `SOLO_GRACE_TICKS`. While DUELING:
    one `BodyPoolCoverage` rule and one `BodyConditions` exemption (id `sparkdlc:rival_blades_duel`, both read the
    synced row) put the duellist on the pool, ×5 (`scaleMaxAndFill`) with no conditions; one `PlayerAffectPolicy`
    seals the pair off (a DUELING player affects and is affected by its rival only, every action); a body wound
    between the pair and every rival death marks combat (`markCombat`, public: the combat stream calls it). A
    duellist's death (`KillPlayer.AFTER`, damage-parity "bookkeeping"), disconnect (`ServerDisconnectCleanup`, before
    Wathe's ESCAPED kill), role loss or a rival gone makes the other win. The drain reason is registered terminal.
    Round end and `ResetPlayer` also restore the pool and drop the attack-speed modifier. Doors: a DUELING player
    walks through closed doors (`mixin/role/neutral/rivalblades/RivalDuelDoorPassingMixin`, the Knight duel's twin).
  - `RivalDuelShields`: the one death-saver (`KillPlayer.BEFORE` in its own phase before the default one,
    damage-parity "death-saver"). DUELING: the rival's kill (by `DeathCause`) costs shields (a pool kill past zero
    breaks one more shield for each further full maximum of overflow on the struck part, the rest lands on the
    refilled part; a classic kill costs one), the pool is refilled and the death cancelled; with too few shields the
    death goes through; anyone else's kill is cancelled for free (not terminal reasons, not forced kills). A train
    fall or drowning is a rescue: room spawn (`WraithRoomDestination`, else beside the rival), one shield (free at
    none), refill. After the duel the winner's shields save deaths the same way, except a bleed-out and the 小脑
    punishment. A broken shield: action bar, Wathe's psycho-armour sound, `RivalBladesPresentation.shieldBreak`.
  - `RivalDuelClock`: the duel clock (paused in the safe time and a time stop), tiers with a chat line, the level-up
    sound and the attack-speed modifier `sparkdlc:rival_blades_attack_speed` (tier 2 +35 %, tier 5 +50 %), the
    tactical items by combat time (slime / incendiary in a rolled order, Wathe grenade, Wathe revolver, then one
    missing item every 45 s), the drain (2 min grace, then 30 s without an exchange and every 10 s after: 2 shields,
    or a forced `sparkdlc:rival_out_of_combat` death below 2, damage-parity "directKills"), and the 0.3 s gun-swap
    cooldown (`wathe:guns` into the main hand).
  - `RivalDuelVictory`: the win (inventory cleared to a blank longblade, 1 shield, glow and attack speed gone, pool
    back to base and uncovered, WON_PENDING, a title + chat line + toast sound to everyone,
    `RivalBladesPresentation.victory`, the faction screen opened and its counts refreshed every second); the pick
    (CIVILIAN or NEUTRAL +1 shield; KILLER = a real Wathe Killer under replay cause `sparkdlc:rival_blades_killer`,
    Schrödinger's Cat steps, balance 150; no timeout, NONE refused); 「角争」 (any winner, gates of a role skill,
    Glowing 5 s on every living player, bell, 45 s). Cooldown stores 39–41 in `RoleForcedCooldowns` (dodge, heavy,
    「角争」, gated on the duel row).
  - `RivalBladesFactions`: `SettlementExclusions` for the role; an effective-faction resolver (civilian pick →
    civilians, so the Savior and every effective-faction reader treat him as good); a gun-punishment policy (civilian
    pick shoots an innocent → Wathe's gun 小脑); `punishesFriendlyFire(PlayerEntity)` and
    `innocentKillPunishment(attacker, victim)` for melee weapons (the blank longblade); a `FactionCoWinnerRule` that
    adds neutral picks to custom-faction wins; and the round-end rows, completed at the HEAD of
    `GameRoundEndComponent.sync()` by `mixin/role/neutral/rivalblades/GameRoundEndComponentRivalBladesWinnerMixin`
    (priority 510, after the Stowaway's): civilian pick wins on PASSENGERS / TIME, neutral pick on NEUTRAL /
    LOOSE_END beside another winner, undecided never; the killer pick is a Killer row.
  - Client keys (`client/role/neutral/rivalblades/RivalBladesSkillKeys`, by the duel row): G = dodge in a duel,
    「角争」 after it; Role Skill 2 = heavy strike in a duel, the faction screen while pending.
  - Payloads (records and their registration in `net/`; rows in `config/payload-policy/actions.tsv`): S2C `sparkdlc:rival_blades_combat_fx`,
    `sparkdlc:rival_blades_fx`, `sparkdlc:rival_blades_clash_state`, `sparkdlc:rival_blades_open_faction`; C2S
    `sparkdlc:rival_blades_clash_input`, `sparkdlc:rival_blades_choose_faction`, and the role-skill requests
    `sparkdlc:use_rival_blades_dodge`, `sparkdlc:use_rival_blades_heavy`, `sparkdlc:use_rival_blades_jiao_zheng`,
    `sparkdlc:use_rival_blades_faction`.
    The C2S receivers hand the request to `RivalBladesCombatInputs` (clash press, dodge, heavy strike) and
    `RivalBladesVictoryInputs` (faction pick, 「角争」, reopening the faction screen), which re-check everything on the
    server.
  - The longblade's form is the stack's data component `sparkdlc:rival_longblade_form` (`RivalLongbladeForm`, awakened
    by default, blank after the win). Role colour #E63946, StarRailExpress's own (a crossover role keeps its StarRailExpress colour, owner 2026-12-08, though
    it is ΔE00 7.9 from Wathe's Killer; it was #DC624E before that).
  - Death reasons: `sparkdlc:rival_longblade` (the longblade's blows, both forms) and `sparkdlc:rival_out_of_combat`
    (the out-of-combat drain). The Rival Longblade itself lives in `item/rivallongblade/` (see "Any-holder items").
    Guide page: `guidebook/roles/sparkdlc/rival_blades.json` (no plate).
  - Presentation, server half: `RivalBladesPresentation` sends the effects (`introCue(self, rival)` at round start,
    `victory`, `winnerFirework`, `hit`, `shieldBreak`, `parryTo`, `combatFx`) and answers `tracksMapWide`: a glowing
    duellist (`glows`: dueling, or wearing the cloak after the win) stays tracked by every player of its world
    (`mixin/role/neutral/rivalblades/RivalDuelTrackingMixin` on the entity tracker; `refreshTracking` after a change).
    The intro cue carries the rival in `actor` (its eye in `origin`, its facing in `dir`, the length in `arg`); the
    cue's actor equal to the receiver means "no rival".
  - Presentation, client half (`client/role/neutral/rivalblades/`, hub `RivalBladesClient`, mixins in
    `client/mixin/role/neutral/rivalblades/`): `RivalBladesGlow` (side-coloured always-on outline of a glowing duellist,
    exempt from the Fear veto in `WatheClientFearInstinctMixin`, drawn past the player render distance; key-held gold
    see-all for `seesAll`; a duellist in a live duel has no keyed instinct), `RivalBladesCloakFeature` (cloak layer,
    vanilla cape hidden), `RivalBladesHud` (duel lines above the moodle row, pick-a-side hint, clash bar),
    `RivalBladesIntro` + `RivalBladesIntroPath` (client-driven 96-tick camera path and the 战斗开始 words),
    `RivalBladesFxClient` / `RivalBladesCombatFxClient` (particles, victory words, fireworks), `RivalBladesFeedback`
    (view shake, crosshair punch, edge flash, fade), `RivalBladesFactionScreen` (sends
    `RivalBladesChooseFactionC2SPayload`) and `RivalBladesMusic` (`supplementaries:music_disc.heave_ho` on loop while
    dueling when that sound exists; vanilla music held meanwhile).
  - `combat/` (the duel's combat, by the pair's duel state only): `RivalBladeCombat` (the four-step combo on the
    vanilla attack: 6 / 7 / lunge 8 / 10 vanilla points, +2 at tier 5, a 3 s window, the 0.85 charge gate, no windup on
    the server; air swings and the step-3 lunge from `mixin/item/rivallongblade/ServerPlayNetworkHandlerRivalLongbladeSwingMixin`
    (`onHandSwing` TAIL); the parry window on the item's use (16 t, perfect 8, re-press extends, 6 t buffer); dodge
    (tier I) and heavy strike (tier IV) from `RivalBladesCombatInputs`, cooldowns in the component's
    `dodgeReadyTick` / `heavyReadyTick`), `RivalBladeHits` (every duel blow is one `BodyHit.onLook(attacker, points)`
    through `Attacks.strike`, kill `killPlayer(victim, true, attacker, sparkdlc:rival_longblade)`; one StarRailExpress
    virtual point = one vanilla point = 10 pool points on the struck part), `RivalBladeClashes` (the A/B clash: a blow
    or heavy strike into a parry, two swings within 6 t, or a rival's gun shot into a parry; gauge from A's view, 2.5 s,
    the loser takes 14 and a stagger, 8 s cooldown; held while either side is time-stopped), `RivalBladeEvasion` (immunity
    16, `sparkdlc:rival_blades_evasion`: a rival's `wathe:gun` shot into the dodge i-frames is voided, into an open
    parry it starts a clash and is blocked; parity fixture `RivalBladesEvasionParityFixture`) and
    `RivalBladesCombatService` (lunges and clashes each world tick, the evasion's classic hook, cleanup at death,
    disconnect, round end and stop). Effects go to `RivalBladesPresentation` (`hit`, `parryTo`, `combatFx`); the
    client's swing and dodge-roll animations start from `client.item.rivallongblade.RivalLongbladeAnimations.onCombatFx`.
    `RivalBladesCombatGameTest` covers the steps on the pool, the window, parry into clash and its outcome, the dodge,
    the heavy strike's tier, the gun clash, the blade outside a pair and the blank blade in a Civilian's hand.
- `role/neutral/lonewalker/`: the Lone Walker (`sparkdlc:lone_walker`, 孤行者, colour StarRailExpress's `0x9F0000`) and
  the Refugee's revival, PR #53 by Ranmeng-Someya, reviewed 2026-12-08: adapted from StarRailExpress's `loose_end` and
  its `stupid_express` Refugee modifier (`THIRD_PARTY_NOTICES.md`, "StarRailExpress Lone Walker and Refugee"). The owner's
  pasted text is the spec; StarRailExpress's code gives the numbers.
  - The trait is `trait/civilian/refugee/RefugeeTrait` (hidden, unique, civilians only, Last Stand's eligibility with
    three threats, never with Last Stand, never while the role is switched off). This package reaches it only through
    `trait.api` (`TraitIds.REFUGEE`, `SparkTraitsApi.heldTraitAtDeath`).
  - `LoneWalkerRules`: ids and the role's numbers (Speed II, Water Breathing, Dolphin's Grace; shields
    `clamp(livingOthers / 6, 1, 3)`; knife dash and gun beam). `LoneWalkerMomentRules`: the revival and Moment numbers
    (120 s delay, 150 s Moment, +120 s on the round clock, 3 s camera focus, 5 min glow).
  - `LoneWalkerService.promote` makes the Lone Walker (role through `RoleAssigned`, the kit once, buffs, round-long
    NoellesRoles whiskey layers as its shield, so no protection of its own); a keyed instinct policy shows everyone in
    the role colour; its win rule makes a lone living Lone Walker the winner and blocks every other win but TIME while
    one lives. Its `KillPlayer.AFTER` kill effect is a bookkeeping hook in `damage-parity.gradle`.
  - `RefugeeComponent` (world CCA `sparkdlc:refugee`, synced: pending countdowns and the Moment window, ticked by CCA):
    a dead Refugee is queued (also deaths that never reach `killPlayer`), revived through the house path (Last Stand's
    `revive`: dead list, adventure, body pool reset, voice group), promoted, and the Moment starts
    (`LoneWalkerMomentManager`: blackout, glow, darkness / night vision, titles, camera focus, the AMBIENT music on the
    client while the window is open). `PlayerStatsBeforeRefugee` snapshots every other living player (position,
    inventory, money, mood, health, effects, role and the whole CCA container except the trait component and the crow
    form). The last Lone Walker's death, or the Moment's forced timeout kill (`sparkdlc:lone_walker_timeout`, a direct
    kill listed in `damage-parity.gradle`), rewinds: clock back, snapshotted players restored or revived, their bodies
    from the Moment removed, roles restored through `withRoleChangeCause` (`sparkdlc:lone_walker_rewind`).
  - While the Moment runs, `SparkTraitsApi.registerRoleSkillBlock` makes `isRoleSkillBlocked` true for everyone, which
    also closes the NoellesRoles skill packets (`NoellesRolesPacketMixin`). The Outlaw items do not ask it.
  - `LoneWalkerMomentGameTest` and `LoneWalkerCombatGameTest` cover the trait gate, revival, clock, skill block, rewind,
    timeout, shields, win and both items in both damage modes.
- `role/killer/catnecromancer/` and `role/killer/catkiller/`: the Cat Necromancer (`sparkdlc:cat_necromancer`,
  猫娘召唤师, color `0xFFAEC9`) and the Cat Killer (`sparkdlc:cat_killer`, 猫娘杀手, color `0xFF508C`), owner 2026-12-09:
  crossover killers adapted from StarRailExpress's `cat_necromancer` / `cat_killer` (`THIRD_PARTY_NOTICES.md`), both
  StarRailExpress colours (a crossover keeps them). Every number and every pure decision lives in
  `CatNecromancerRules` / `CatKillerRules`.
  - Registration (`SparkDlcRoleRegistry`, after the Lone Walker): Wathe-native killers (FAKE mood, unlimited sprint,
    `canSeeTime`). The Necromancer appears from 12 players (`MIN_PLAYERS`); the Cat Killer's appearance is always
    false, so no deal and no mid-round random pick makes one: only the revival does. Hubs `CatNecromancerFeatureService`
    and `CatKillerFeatureService` are the two lines in `RoleEvents` after the Rival Blades'; both assign
    `RoleListCategories.CROSSOVER_STARRAIL` (【联动-残月】, after the Rival Blades). The Necromancer starts with Wathe's
    normal killer coins; both are ordinary killer-team members of the killer purse (no `WalletRule`).
  - Revival (`CatNecromancerReviveService`): a vanilla right-click with an empty main hand on a `PlayerBodyEntity`
    (`UseEntityCallback`, own phase `sparkdlc:cat_necromancer_revive` after the default one, so every lock guard has
    refused a locked player first). The client answers SUCCESS for a living Necromancer's click in an ACTIVE round (Koko
    precedent), so only the `interactAt` packet goes out; the server acts on that one (hit result set) and passes the
    plain `interact`, so one click never asks twice. `CatNecromancerRules.reviveVerdict` in order: not hers / not ACTIVE
    / not a living participant / swallowed / Control Expert stunned / role-skill blocked pass silently; then the cooldown
    (`message.sparkdlc.cat_necromancer.revive.cooldown`), an empty pool (`.no_revives`), no free killer slot (living
    killer-side players, raw `role.canUseKiller()`, not below `getStartingKillerCount()`: `.no_slot`), Fear
    (`GrandWitchFearService.sendSkillBlocked`), and last the corpse (`revivableBody`: owner online in the same world, in
    the round, dead and spectating, not the user, the owner's newest body, not a fake-death body, not hidden by the
    Scavenger, not taken by Last Stand) with one generic line (`.failed`) that says nothing about the owner. Then the
    dead is asked through `RevivalOffers`; nothing is spent before the answer, and the accepted callback runs every gate
    again plus the T-Virus reach check (interaction range + 1 block). On acceptance: one pool revival and the 120 s
    cooldown are spent, and the dead stands up exactly as a T-Virus revive (dead set, adventure, health, air, teleport to
    the body, inventory cleared, poison reset, hidden-body and Morphling disguise rows forgotten, body discarded, voice
    group reset) as a Cat Killer (`game.addRole` under the replay cause `sparkdlc:cat_necromancer_revived`, then
    `RoleAssigned`), balance set to 200 (`setBalance`: a grant, never purse income), shop rebuilt; the welcome
    announcement, `message.sparkdlc.cat_necromancer.revived` to the raised, a totem sound and the dark red action-bar
    line `message.sparkdlc.cat_necromancer.broadcast` to every player of the world, and the replay global event
    `sparkdlc:cat_necromancer_revived` (target uuid). Last, Wathe's `startPsycho(PUBLIC)` (its bat into a free slot)
    and `setPsychoTicks(CatKillerRules.psychoTicks(PSYCHO_TIMER))` (× 1.1).
  - Pool and cooldown: `CatReviveWorldComponent` (`sparkdlc:cat_necromancer_revives`, synced) gains one in a
    `KillPlayer.AFTER` listener for every death of a killer-side player (raw `canUseKiller()`) in an ACTIVE round, a Cat
    Killer's own included, and is cleared at `ON_FINISH_INITIALIZE` and `ON_FINISH_FINALIZE` (listed in
    `damage-parity.gradle` as bookkeeping). `CatNecromancerComponent` (`sparkdlc:cat_necromancer_player`, owner-synced
    absolute ready tick) is cleared on `RoleAssigned` and `ResetPlayer`; no opening cooldown. Forced-cooldown store
    `sparkdlc:cat_necromancer_revive` (store 42, after 「角争」) only raises it.
  - Cat Killer expiry (`CatKillerExpiryService`): `PsychoModeEvents.ON_PSYCHO_END` only notes a Cat Killer;
    `END_SERVER_TICK` kills a noted player that is still a living Cat Killer of an ACTIVE round with no psycho running
    (`CatKillerRules.expires`): `killPlayer(player, true, null, sparkdlc:cat_killer_expired, true)`, forced, its reason a
    SparkTraits terminal death reason (the Natsume mania precedent), listed in `damage-parity.gradle` as a role rule.
    Wathe stops the psycho inside `killPlayer` before the victim is marked dead and on every reset, which is why the
    death waits for the tick end: a psycho ended by the Cat Killer's own death or a round reset never kills twice. The
    Prophet groups the reason with PENALTY (with the Jester timeout).
  - Protection (`CatKillerProtection`, immunity 17, `sparkdlc:cat_killer_spares_necromancer`, after the Rival Blades'
    evasion, before vanilla Resistance): an attack whose attacker's raw role is the Cat Killer on a victim whose raw
    role is the Cat Necromancer is voided, any weapon, both modes; every other pair passes. Classic hook: a
    `KillPlayer.BEFORE` `ClassicProtection.before` line in `CatKillerFeatureService` (roles' step, after the Rival
    Blades'); parity fixture `CatKillerProtectionParityFixture`.
  - Shops (`CatNecromancerShopService`, `CatKillerShopService`, both sides): in the default `BuildShopEntries` phase
    the shop is cleared down to Wathe's `lockpick` row repriced under its own id (`sparkdlc_cat_necromancer_lockpick`,
    Wathe's price + 20; `sparkdlc_cat_killer_lockpick`, Wathe's price × 1.25 rounded, 63 for 50), keeping Wathe's
    stock of one and its callbacks; no row when Wathe built no lockpick row (no killer-shop access). The static rope
    deployer, which `FinalShopEntriesMixin` appends to every killer shop, is kept out through
    `StaticRopeService.registerExclusion` (new, the M67's twin); the Charisma discount still applies.
  - Client, Cat Necromancer (`client/role/killer/catnecromancer/`): `CatNecromancerClientModule.init()`, appended last
    in the client roles step after `RivalBladesClient.init()`, registers one confirmed-server-gated `HudRenderCallback`;
    `CatNecromancerReviveHud` draws the owner-only bottom-right line with the Maid Sakuya line's gates (real role,
    playing and alive, ACTIVE round after the fade, Wathe train HUD on, F1 off, not swallowed by a Taotie) and the
    Fiend Dash layout. `CatNecromancerReviveHudRules.line(cooldownTicks, available)`: "复活冷却：Ns" (grey) while
    `CatNecromancerComponent.reviveCooldownRemaining(worldTime)` > 0, else "没有可用的复活次数" (grey) when
    `CatReviveWorldComponent.available()` is 0, else "可复活 N 次：右键尸体" (role colour). It never promises a revival
    (free killer seat, body, owner's answer are the server's). No crosshair hint on bodies (no SparkDLC precedent; the
    corner line says "右键尸体", as the Koko's corpse line does). The client sends nothing: the revival is the server's
    right-click handler.
  - Client, Cat Killer psycho skin (`client/role/killer/catkiller/CatKillerPsychoSkin`, mixins
    `client/mixin/role/killer/catkiller/`, appended last in `sparkdlc.client.mixins.json`): while a player whose real
    synced role is the Cat Killer has `PlayerPsychoComponent.getPsychoTicks()` > 0, `CatKillerPsychoSkinMixin` (HEAD of
    `PlayerEntityRenderer#getTexture`, cancellable, priority 450) returns `CatKillerRules.PSYCHO_SKIN` for every viewer,
    and `CatKillerPsychoArmSkinMixin` (`renderArm` STORE, priority 1600) does the same for the owner's first-person
    arm. Same shape as the Depression trait's grey psycho skin (500 / 1500), ordered so the role skin wins over the
    trait's on both. It answers only where Wathe's own psycho HEAD (1000) would, so everything Wathe's psycho skin
    already overrides or skips is unchanged; reading the getter (not the field) keeps a Magician puppet that copied a
    Cat Killer off it (`MagicianPuppetPsychoMask`). One 64x64 texture for both arm models, as in StarRailExpress.
    Texture: `assets/sparkdlc/textures/entity/custom_psycho/cat_killer.png` (copied from StarRailExpress eaabe9d).
  - Client, Cat Killer psycho music (owner 2026-12-09: "这是改编版没有版权问题", bundle it): StarRailExpress's Nyan
    Cat arrangement, copied from sre-lib (`assets/noellesroles/sounds/nyan_cat.ogg`, CC BY-NC 4.0, not under the
    mod's AGPL; `THIRD_PARTY_NOTICES.md`, `licenses/sre-lib-LICENSE.txt`) to
    `sounds/ambient/cat_killer_psycho_music.ogg`, event `sparkdlc:ambient.cat_killer_psycho_music` (streamed,
    `SparkDlcSounds.CAT_KILLER_PSYCHO_MUSIC`, its own volume group `cat_killer_psycho_music` in the killer section of
    the event volume page). `client/role/killer/catkiller/CatKillerPsychoMusic` registers it as a ratatouille
    background ambience (fade 20, Wathe's own) that plays on every client of the world while any player whose real
    synced role is the Cat Killer has psycho ticks left. Ratatouille plays every ambience whose predicate holds, so
    `WatheClientCatKillerPsychoDroneMixin` (`@WrapOperation` of the `new BackgroundAmbience(SoundEvent,
    PlayPredicate, int)` calls in `WatheClient#onInitializeClient`, appended last in `sparkdlc.client.mixins.json`)
    wraps only the `AMBIENT_PSYCHO_DRONE` registration's predicate with "and no Cat Killer music": the drone fades out
    while the music plays and comes back after, as StarRailExpress's priority list did.
  - Guide pages: `guidebook/roles/sparkdlc/cat_necromancer.json` (order 474) and `cat_killer.json` (475), listed in
    `GuidebookNavigation`'s SparkDLC killer group; source rows in `tools/guidebook-source/map.tsv`; letter lines
    `tip.letter.cat_necromancer.tooltip1-4` and `tip.letter.cat_killer.tooltip1-4`.
  - Tests: `CatNecromancerGameTest` (registration, the pure rules, the accepted revival through the private accepted
    branch, refusals, other roles' clicks, pool, store, expiry once, the classic protection, both shops),
    `ModeParityGameTest` (two modes), `ImmunityParityGameTest` (order), `ApprenticeWandGameTest` (listRoles section).
  - Open (my calls, not confirmed by the owner): the revival needs an empty main hand (StarRailExpress took any hand
    item; the Detective's precedent, so no item use on a body is swallowed); the dead is asked first, as every revival of
    the mod (StarRailExpress revived at once); the refusal order (cooldown, pool, slot, Fear, corpse) and the generic
    corpse line; the killer slot counts raw `canUseKiller()` roles against Wathe's starting killer count; the pool
    counts every killer-side death, a Cat Killer's included, also deaths of a killer-side role the Necromancer never
    saw; the 200 coins are a grant outside the team purse; the shop row keeps Wathe's stock of one; the expiry is
    forced and terminal (no death-saver), PENALTY in the Prophet's groups; no opening cooldown; the Cat Killer gets no
    other loadout than Wathe's psycho bat.
- `role/jiahao/sphinxhao/`: 狮身豪 Sphinx Hao (`sparkdlc:sphinx_hao`, color `0xFF7F50`, the toy pistol's coral), a
  Team Jiahao partner (owner spec and answers Q1–Q4 2026-11-17); every number and id lives in `SphinxHaoRules`. Server
  services here, the 「“手”枪」 in `gun/`, the two empty C2S records in `net/`; mixins in `mixin/role/jiahao/sphinxhao/`; client
  presentation in `client/role/jiahao/sphinxhao/`, `client/mixin/role/jiahao/sphinxhao/` and `client/renderer/SphinxHaoFist*`; the visual
  entity in `entity/SphinxHaoFistEntity`.
  - Registration: a SparkFactionAPI role under `SparkDlcFactions.JIAHAO` with the Insider's profile (FAKE mood, so
    fake tasks; 10 s `maxSprintTime`; `canSeeTime(true)`; no `nativeWatheFaction` bucket;
    `appearanceCondition(context -> false)`), registered after 规划大师 and right before the Insider (which stays
    last), and guessed in the neutral block right after the Insider, before the Stowaway. No Wathe pass draws it; only
    the Team Jiahao lineup (see "Third-faction draw") or a force deals it. `SparkDlcRoles` exposes `SPHINX_HAO_ID`
    and `sphinxHao()`. Not in SFA `PoliceRoles` (unlike the Insider: no police channel, never a meeting elector), not
    in `isRegisteredSkillRole`, never in the `gui.sparkdlc.skills` panel, not a Witch Trial girl.
  - Hub: `SphinxHaoFeatureService` is the only Sphinx Hao feature line in `RoleEvents` (after 规划大师's hub,
    before USEC, which stays last); the payload types are additionally registered once earlier through the idempotent
    `net/SphinxHaoPayloads.registerTypes()` right after `CriminalReasonerRuntime.register()` (the
    `KokoRegistrationContractTest` sequence). The hub, in order: the types again, both server receivers, the kit, the
    shop, the skills, the gun hub `gun/SphinxHaoGunFeatureService`, `RoleAssigned` (`assignForRole(now)`: 0 hao,
    嘉豪病毒 ready at now + 60 s, 豪气冲天 at now + 90 s; everyone else `clear()`; the world view is re-synced only
    while infections exist), `ResetPlayer` and `KillPlayer.AFTER`.
  - Team Jiahao: an Insider-equivalent partner through `InsiderParticipation.isPartnerRole` (see the Insider rules
    under Runtime Invariants): co-wins dead or alive, a living one blocks killer and passenger wins, a 狮身豪-led end
    title still reads 「嘉豪胜利！」 over `game.win.sphinx_hao` (the team line), the 「嘉豪同伙」 cohort label, the Team
    Jiahao instinct view (`InsiderHighlightRules.Viewer.SPHINX_HAO`) and killer-style instinct light. Its kill turns
    Schrödinger's Cat into an Insider; it never becomes a Wraith (faction-based). Its kit's `ShouldPunishGunShooter`
    listener cancels the innocent-shot punishment when it fires a Wathe gun it picked up (Insider parity; its own
    hand gun never reaches that event).
  - Kit and doors (`SphinxHaoKitService`, owner Q3): at `ON_FINISH_INITIALIZE`, on final roles, each living
    狮身豪 without one gets one `noellesroles:neutral_master_key` and one EMPTY hand gun (looked up by
    `Registries.ITEM.get(HAND_GUN_ID)`; its default stack is unloaded), `offerOrDrop`; never taken back on a role
    change. A SparkWitch-owned `DoorInteraction` listener on both sides opens train doors and key-locked room doors
    through `InsiderDoorRules.masterKeyDoorResult` with the 10 s key cooldown. 0 hao at the deal.
  - Economy and shop (`SphinxHaoShopService`, pure `SphinxHaoShopRules`): `CanSeeMoney` DENY always (it earns and holds
    no coins; Koko model). The shop is rebuilt on both sides from the exact synced role, `sparkdlc:*` entries
    preserved: one 0-coin `WEAPON` entry `sparkdlc:sphinx_hao_fist_ammo` (name `shop.sparkdlc.sphinx_hao_fist_ammo`,
    one grey lore line `.description`), unlimited stock; its `onBuy` checks a living participant, then a free shown
    slot (hotbar or second row), then 10 hao, spends and inserts (refund when the insert fails); a deny-only `ShopPurchase.BEFORE` explains a
    refusal (`shop.error.sparkdlc.sphinx_hao.*`). `client/text/ShopCurrencyTexts` labels the price
    (`gui.sparkdlc.shop.hao_price`). Hao is paid only by 豪气冲天 and the gun's no-kill branch, always through
    `SphinxHaoPlayerComponent.addHao`.
  - Skill gate (`SphinxHaoSkillService.mayCast`, silent): an ACTIVE round, the raw role, playing and alive, not
    spectating or creative, not swallowed, not held by a Ninja hook, not NoellesRoles-silenced, not SparkTraits
    role-skill blocked.
  - 嘉豪病毒 (shared ability key G, empty `sparkdlc:use_sphinx_hao_infect`), guard order in
    `SphinxHaoSkillRules.infectOutcome`: cooling (action-bar line) → a 豪气冲天 window running in the world
    (`ROAR_RUNNING`, coordinator 2026-11-17: refused with `message.sparkdlc.sphinx_hao.infect.during_roar` and no
    cooldown, since the window's end would clear it) → the side-neutral `SphinxHaoTargeting.findInfectTarget` (nearest
    player on the crosshair ray within 3 blocks, `canSee`, `SpecterRules.isMarkable`; a refused target is never swapped
    for the one behind it) → already infected (line, no cooldown) → SFA `canAffectPlayer(…, sparkdlc:sphinx_hao_infect)`
    (silent veto, no cooldown) → Grand Witch Fear → infect with a notice tick now + 300..500 → 10 s cooldown →
    `recordSkillUse`.
  - 豪气冲天 (secondary key N, empty `sparkdlc:use_sphinx_hao_roar`): cooling → one window per world (`BUSY`, a
    forced second 狮身豪) → Fear → crawlers = the caster plus every infected player online in that world, playing and
    alive, not spectating or creative (so no Rift Gate occupant) and not swallowed → (infected crawlers + 1) x 5 hao (`roarHao`,
    owner 2026-11-18; the caster never counts as a crawler, owner Q4, and the +1 is its share, so 0 infected still casts
    and pays 5) → `startRoar(endTick = now + 200)`, the roar ready tick set to
    end + 600 → pending notices shown now → `recordSkillUse` with the count and hao.
  - Window lifecycle (`END_WORLD_TICK`, `SphinxHaoSkillRules.roarEnd`): the round leaving ACTIVE or the caster going
    offline, dying or losing the role ends it early (ready = now + 600); the full 200 ticks end it at its end tick
    (ready = end + 600, the Hanna/Koko house rule). Every end releases every pose and clears ALL infections in the
    world. Otherwise crawlers that went offline, died, became spectators (Rift Gate) or were swallowed are released.
    `KillPlayer.AFTER` (only a victim on Wathe's dead list) and `ResetPlayer` drop the player's infection, release its
    crawl and end its own window; a death re-syncs the world view so the new spectator reads the infected set. The
    world state is cleared at `ON_FINISH_INITIALIZE` and `ON_FINISH_FINALIZE`.
  - Notice: while ACTIVE, a due notice shows a living victim 「你感觉自己有点豪」 (`message.sparkdlc.sphinx_hao.notice`,
    private action bar) once; an online non-living victim is marked silently, an offline one stays pending.
  - Components (both appended last): `SphinxHaoPlayerComponent` (`sparkdlc:sphinx_hao_player`, `NEVER_COPY`, after
    规划大师's in the CCA list): hao and two absolute ready ticks, owner-only sync counted down against the client
    world clock, saved across a relog. `SphinxHaoWorldComponent` (`sparkdlc:sphinx_hao_world`, after the Charon's
    Soul Moment): server truth victim → (infector, notice tick, noticed) in infection order, and the window (caster,
    crawler set with the caster, absolute end tick). Its per-recipient `writeSyncPacket` sends the window to everyone
    and the infected UUID set only to a 狮身豪 (raw role), a spectator or a creative player
    (`mayKnowInfections`), else an empty set; the noticed flags never leave the server.
  - Forced cooldowns: stores 33 `sparkdlc:sphinx_hao_infect` and 34 `sparkdlc:sphinx_hao_roar`.
  - Deny lists: both C2S ids have rows in SparkFactionAPI's payload policy table (denied under the opening safe time,
    the stun, a Seeker session, a Rift Gate, Fear and SparkStrength's Taotie daze; the Knight duel locks G but allows
    N; allowed for silent Fear, the duel weapon, hypnosis, carry and Vendetta targeting).
  - Gun items (`gun/`): `SphinxHaoHandGunItem` (`sparkdlc:sphinx_hao_hand_gun`, 「“手”枪」, `maxCount(1)`) and
    `SphinxHaoFistAmmoItem` (`sparkdlc:sphinx_hao_fist_ammo`, 「拳头子弹」, stacks of 16), registered last in
    `SparkDlcItems` (after 规划大师's task slip) and listed after the Koko lightstick and Split Screen in the creative tab. The loaded
    flag is the stable data component `sparkdlc:sphinx_hao_loaded` (`SparkDlcDataComponents.SPHINX_HAO_LOADED`,
    Boolean, persistent and synced, absent = empty, written only by the server's use);
    `allowComponentsUpdateAnimation` is false. Outside `wathe:guns`: no Wathe gun packet, pickup, drop, mood cost or
    innocent-shot punishment. On `MurderSenseAbility.DANGEROUS_ITEM_IDS`; item-cooldown nominal 20 ticks.
  - Gun use (`SphinxHaoGunService`, vanilla `use()` like the Taser, so no C2S payload): the client predicts only the
    playing-and-alive gate and kicks a loaded shot's local pitch up 3° after vanilla captured the aim. Server
    (`SphinxHaoGunRules.decide`): REFUSED (not a playing, living, non-spectator holder, whatever the role since
    2026-12-01, or held: Control Expert stun,
    Seeker remote view, Kidnapper control, active Wraith; PASS, nothing spent); LOAD (empty with a fist in the
    inventory: one consumed, none in creative, 20-tick cooldown, shooter-only crossbow-loading sound); DRY (empty, no
    ammo: shooter-only dispenser click and `message.sparkdlc.sphinx_hao_hand_gun.no_ammo`); FIRE.
  - Fire path: SparkTraits `blocksWeaponAction` first (a blocked shot costs nothing); then unload and the 100-tick (5 s,
    owner 2026-11-18) cooldown; the rewound eye ray `ControlExpertTaserTargeting.findTarget` (25 blocks, cut at the first collider block,
    `PlayerHitboxHistory.hitVolumes` grown by `HIT_MARGIN` 0.2) over eligible players only (never the shooter,
    `RoundParticipants.ROLE_HOLDER`, SFA `canAffectPlayer(…, sparkdlc:sphinx_hao_fist)`, not Last Escape, Vendetta
    isolation; ineligible players are transparent). Targets (`resolve`, the Hunter shotgun's centre-ray order, reads
    first, one write): a Raven Form crow strictly nearer than the player, every puppet and every breakable device
    (`BlackRavenCrowHits.onSphinxHaoFistFired`) substitutes its owner as the victim; else a nearer Magician puppet ends
    (NO_KILL); else the frozen Seeker seam `SeekerDeviceHits.onSphinxHaoFistFired(shooter, picked, 25.0)`, called
    exactly once per shot (a nearer device breaks; SparkStrength's Partygoer and drone hook its HEAD; null = something
    took the fist, NO_KILL), with `sphinxHaoFistAbsorber` read first for the visual's stop point. Then the public
    piston-extend (pitch 1.6) and crossbow-shoot sounds at the eye, `RangedSmokeCarve.ray` (BEAR smoke), the fist
    entity, the item-use replay record (before the kill), and ONE non-forced
    `GameFunctions.killPlayer(victim, true, shooter, SparkDlcDeathReasons.SPHINX_HAO_FIST)`.
  - Outcomes (`SphinxHaoGunRules.outcome` / `effects`, applied only while the shooter is still a living participant):
    KILL only for a victim alive before, on Wathe's dead list after and not intercepted
    (`SparkTraitsApi.isLastStandDeathIntercepted`, Emma semantics: an intercepted death means NO_KILL) →
    Glowing 60 ticks and Speed I 200 ticks; NO_KILL (miss, absorbed, shield, block, interception, Stands Firm) → +5
    hao (paid to a 狮身豪 shooter only), Speed III 60 ticks and 「嘉豪击中了敌人身后的恶灵」 on the action bar. Effects show
    no particles.
  - Death reason `sparkdlc:sphinx_hao_fist` (`SparkDlcDeathReasons.SPHINX_HAO_FIST` = `SphinxHaoRules.DEATH_REASON`;
    SparkStrength reads the field by name): Prophet GUNSHOT, `BearRicochetRules.RANGED_REASONS`,
    `KnightDuelInterference.HUMAN_LETHAL_REASONS`, `FiendRules.classify` GUN (owner D5: every gun), SparkStrength
    Bodyguard PHYSICAL; deliberately not in the Specter's `NON_ATTACK_REASONS`. `SeekerBreakSource.SPHINX_HAO_FIST`
    (RAY) is appended last. Lang `death_reason.sparkdlc.sphinx_hao_fist`, `replay.death.sparkdlc.sphinx_hao_fist.*`.
  - Gun lifecycle (`SphinxHaoGunInventory`, by class; BEAR/USEC model): the gun and its ammo never become item entities
    (a refused cursor return is handed back to a living holder), obey the strict `BoundItemRules` slot policy, never
    go into an item frame, armor stand or allay (`UseEntityCallback` FAIL on both sides) or a decorated pot, and skip
    Wathe's death drops. `KillPlayer.AFTER` deletes every copy any victim holds unless
    `SparkTraitsApi.isLastStandDeathIntercepted`; a live-round disconnect strips before the save. Guard mixins:
    `GameFunctionsSphinxHaoGunDropMixin` (`shouldDropOnDeath` HEAD), `PlayerEntitySphinxHaoGunMixin` (`dropItem`),
    `ServerPlayerEntitySphinxHaoGunDropMixin` (Q), `ScreenHandlerSphinxHaoGunMixin` (strict clicks),
    `DecoratedPotBlockSphinxHaoGunMixin`. Replay `SphinxHaoGunReplay`
    (`replay.item_use.sparkdlc.sphinx_hao_hand_gun.hit` / `.miss`).
  - Fist visual: `entity/SphinxHaoFistEntity` (`sparkdlc:sphinx_hao_fist`, registered in `SparkDlcEntities` after
    the Ninja's grappling hook, not saved, not summonable): a plain `Entity` like the grappling hook, never a
    projectile, never hit, pushed or moved; spawned at the shooter's eye with the shot's end as a tracked `VECTOR3F` offset and the shooter id in the
    spawn packet. `SphinxHaoFistMotion` (pure, both sides): full reach from age 0 (no travel; owner 2026-11-17), hold 4,
    back 5 (linear); the server plays the hit thump (attack knockback + strong) on the first tick when a player, crow
    or puppet was struck,
    the piston-contract (1.6) at `RETRACT_AGE`, and discards it at `END_AGE` or when the shooter is gone. Client
    `client/role/jiahao/sphinxhao/SphinxHaoGunClient` (from `SparkDLCClient#registerEntityRenderers`): the model predicate
    `sparkdlc:sphinx_hao_loaded` (0 → `sphinx_hao_hand_gun_empty`, so a fired gun shows no second fist), the
    standalone `models/item/projectile/sphinx_hao_fist.json`, and `client/render/entity/SphinxHaoFistEntityRenderer` (the
    fist via `ProjectileModels` at the held scale 0.5; a scissor lattice of textured boxes from the gun atlas swatches,
    cell count fixed per shot; geometry and the 1st/3rd-person muzzle anchor in the pure `SphinxHaoLatticeGeometry`,
    the first-person anchor reading the world FOV through `ScopeGameRendererInvoker`). Client mixins
    `SphinxHaoGunArmPoseMixin` (Wathe straight-arm hold, Savior copy) and `SphinxHaoGunEquipMixin` (no re-equip swing
    on use), appended at the end of `sparkdlc.client.mixins.json`.
  - Forced crawl (陆泳): `SphinxHaoCrawlPose` and the common `mixin/role/jiahao/sphinxhao/PlayerEntitySphinxHaoCrawlMixin` (listed
    right after `role.civilian.discoverer.DiscovererSprintDrainMixin`, since 泽渡可可's sprint-drain mixin that stood
    between them was removed on 2026-12-04): `PlayerEntity#updatePose` HEAD sets SWIMMING and cancels while
    `SphinxHaoWorldComponent.isCrawling(uuid, world time)`, on the server and the crawler's own client (observers see
    the server-synced pose: vanilla `OtherClientPlayerEntity#updatePose` is an empty override), so pose and hitbox
    agree with no packet; vanilla crawling slows input to sneak speed so no sprint starts, a running
    sprint is cleared at `tickMovement` HEAD and `jump` HEAD is cancelled. Riders, sleepers and spectators keep
    vanilla's pose; release is immediate on the local clock. A Pig keeps pig dimensions.
  - Crawler instinct veto (`client/role/jiahao/sphinxhao/SphinxHaoInstinctVeto`, `client/mixin/role/jiahao/sphinxhao/SphinxHaoInstinctVetoMixin`,
    Tono Hanna pattern): `@WrapMethod` on `WatheClient#getInstinctHighlight` at priority 2900 returns -1 for a crawler
    without `original.call()`, except for the crawler's own client, a living raw-role 狮身豪 viewer (coordinator
    2026-11-17) and spectator-information viewers (spectator or creative and not a living participant); fails closed
    off a confirmed server. Pinned in `watheClientMixinContracts` after Hanna's entry and listed after
    `role.civilian.hanna.HannaPresenceFootstepsVolumeMixin`.
  - Infected outline (`client/role/jiahao/sphinxhao/SphinxHaoInstinctHooks`, pure `SphinxHaoInstinctRules`): a living, unswallowed
    raw-role 狮身豪 holding the instinct key sees every player in the synced infected set in Team Jiahao gold
    `0xFFC125`, `withKeybind` at priority 90 (Koko's level: above the Insider view 65 and the tablet suspect mark 80,
    below the Seeker mark 95 and `skip()`), only while `WatheClient.isInstinctEnabled()`; Koko's target gates
    (SparkTraits `isInstinctHidden` through its own `OptionalStaticMethod`, fail closed). Spectators receive the set but
    never outline it.
  - 《Fade》: `SparkDlcSounds.SPHINX_HAO_FADE` (`sparkdlc:music.sphinx_hao_fade`, after the Mini Wither events),
    `sounds.json` stream `sparkdlc:music/sphinx_hao_fade` (10 s), subtitle `subtitles.sparkdlc.music.sphinx_hao_fade`.
    `client/role/jiahao/sphinxhao/SphinxHaoFadeBgm` + pure `SphinxHaoFadeBgmRules`: every client (alive, dead or spectating, owner
    Q2) on a confirmed server with a running round plays it once per window, keyed by the synced end tick (a resync
    never restarts it), relative, `AttenuationType.NONE`, AMBIENT (Wathe locks MUSIC), full volume from the first
    tick, a 10-tick fade-out (`FADE_OUT_TICKS`) once its window is gone; JOIN and DISCONNECT forget the played window.
  - HUD and keys (`client/role/jiahao/sphinxhao/`): `SphinxHaoHud` + pure `SphinxHaoHudRules`, one confirmed-server
    `HudRenderCallback`: four bottom-right rows, bottom to top 嘉豪病毒, 豪气冲天 (陆泳中 / cooldown / ready), the
    infected count (gold) and 豪度值 (coral), in the Koko/Fiend corner layout; not in `SaintHudLayoutRules` (Koko
    precedent). G is a branch right after the Athlete's in `SparkDLCClient`'s ability chain
    (`SphinxHaoClient.onAbilityKey`); N is `SecondaryAbilityRegistry.register` in `SphinxHaoClient.init()` (right after
    `KokoClient.init()`). `SphinxHaoKeyRules` trims presses (not a living, unswallowed raw-role 狮身豪: nothing;
    cooling, crawling, or G during a running 豪气冲天 window (the server refuses infecting then; the HUD row reads
    「嘉豪病毒：豪气冲天期间不可用」): a local action-bar hint; else send if `canSend`); nothing is predicted.
  - Replay: `replay.skill.sparkdlc.sphinx_hao.infect` (actor, target) and `.roar` (actor, count), plus the gun's
    item-use and death keys.
  - Lang: `role`/`announcement` (title, goal, goals, win) keys for `sphinx_hao` and `sparkdlc.sphinx_hao`,
    `game.win.sphinx_hao`, `tip.letter.sphinx_hao.tooltip1`-`7`, `message.sparkdlc.sphinx_hao.*`,
    `message.sparkdlc.sphinx_hao_hand_gun.*`, `shop.sparkdlc.sphinx_hao_fist_ammo[.description]`,
    `shop.error.sparkdlc.sphinx_hao.*`, `gui.sparkdlc.shop.hao_price`, the seven `hud.sparkdlc.sphinx_hao.*`,
    the subtitle, item and entity names and tooltips, and the replay keys.
  - Cross-mod seams: SparkStrength (id-only) adds `CorruptCopRules.SPHINX_HAO_ID` / `isCorruptCopTeammate` (Insider
    or 狮身豪) to the Arrogant ASF concealment pairing, the blackout sabotage team x-ray and the Partygoer role instinct
    key; `BodyguardProtectionRules` maps the fist to PHYSICAL (vest + 5-point shield);
    `SeekerDeviceHits.onSphinxHaoFistFired` first asks the Partygoer and the drone (a nearer Partygoer dies through
    `PartygoerWeaponHits.onSphinxHaoFist`, else a nearer drone breaks; then null); its key rule opens train
    doors for any neutral-aligned role and its free round-start tablet reaches only the public channel. SparkTraits:
    see the Insider paragraph under its optional seams. SparkAssist: guide page
    `guidebook/roles/sparkdlc/sphinx_hao.json` (after the Insider), plate, emblem, the Jiahao faction page and nav,
    and the `EventSoundGroup.SPHINX_HAO_FADE` volume row (Team Jiahao section, AMBIENT sample, shown only when the
    sound id is registered).
  - Tests (local): `roles/neutral/sphinxhao/SphinxHaoSkillRulesTest`, `SphinxHaoCrawlPoseTest`,
    `SphinxHaoRegistrationContractTest`, `gun/SphinxHaoGunRulesTest`, `gun/SphinxHaoFistMotionTest`,
    `gun/SphinxHaoGunContractTest`, `client/sphinxhao/SphinxHaoInstinctTest`, `SphinxHaoHudRulesTest`,
    `SphinxHaoFadeBgmTest`, `client/renderer/SphinxHaoLatticeGeometryTest`. `SphinxHaoWorldComponent` cannot be
    constructed in unit tests (its static CCA key needs a bootstrap), so window reads are pinned in source.
  - Open: no mood flag sprite (`MoodFlags.ROLE_FLAGS` has no entry, so Wathe's flag shows); nothing of it (crawl pose,
    veto, 《Fade》, HUD, the gun's `display`, arm pose and lattice) has been seen in a real client yet.
- `role/jiahao/sniper/` + `item/m1903a4/`: the Sniper (`sparkdlc:sniper`, color `0xA5B382`, PR #245) and its
  M1903A4 rifle; numbers and ids in `SniperRules` and `M1903A4Rules`. Client presentation in `client/item/m1903a4/` and
  `client/mixin/item/m1903a4/`.
  - Registration: right before the Insider (which stays last) and guessed right after 狮身豪; JIAHAO faction, Corrupt
    Cop profile, `appearanceCondition` false for Wathe draws (the Jiahao lineup deals him),
    and `PoliceRoles.register(SNIPER_ID)` like the Insider (D4:
    SparkStrength police channel, chat, elector and identity reveal; it never takes a cop slot and is not innocent,
    so SparkTraits police traits never apply). Never a Witch-skill role.
  - Hub: `SniperFeatureService` is the only Sniper line in `RoleEvents` (after 狮身豪's hub, before USEC, which
    stays last) and registers, in order, `SniperLoadoutService`, `SniperEconomyService` (with `SniperShopService`),
    `M1903A4Gunplay`, `M1903A4Replay`, `M1903A4FireService` (the fire payload's type and receiver, no listener; owner
    2026-12-05), and a `ShouldPunishGunShooter` cancel (Insider D5 parity for a picked-up revolver).
  - Kit, economy, shop: `ON_FINISH_INITIALIZE` gives each living Sniper one M1903A4 (offer or drop) and writes the 60 s
    opening lock on the holder; no master key. `RoleAssigned` sets 0 coins, `TaskComplete` pays 50, `CanSeeMoney`
    ALLOW while alive. The shop (SparkTraits entries preserved) sells `sparkdlc:ammo_3006` (25, weapon frame,
    unlimited, bought through `UsecShopPurchase.buyRound` so rounds top up an existing stack) and a Wathe crowbar (25,
    tool frame, stock 1).
  - Rifle (`M1903A4Item`, a `BowItem`): five rounds in CUSTOM_DATA `LoadedRounds`, `maxCount(1)`,
    `allowComponentsUpdateAnimation` false. Loading (`tryReload`, server-authoritative): right-click the rifle with
    rounds in the inventory, or use rounds in the main hand with the rifle in the off hand; each load records an
    item_use (`action=reload`). Since owner 2026-12-05 holding right-click only raises the rifle to its scope and
    left-click fires (until then it was a bow: hold to charge, any release fired). `use` asks no gate and only starts
    the use state, main hand only (an off-hand rifle passes, so a failed load never falls through into raising it), so
    an empty rifle raises too; it also raises during every cooldown, because `M1903A4Item` joined the AXMC and the
    M32A1 in the `interactItem` cooldown exemption on both sides (see the USEC rifle:
    `ServerPlayerInteractionManagerUsecScopeMixin`, client `UsecRifleUseCooldownMixin`). `onStoppedUsing` does nothing
    and never calls `super` (`BowItem` would loose an arrow for a creative holder): lowering the scope fires nothing
    and spends nothing. The item stays a `BowItem` for the two-armed third-person pose while raised and its `item/bow`
    model parent. The Engineer stun and the Taotie daze still clear the active item when they start, which now only
    lowers the scope.
  - Fire intent (`M1903A4FireService`, owner 2026-12-05): C2S `sparkdlc:fire_m1903a4` (`net.M1903A4FireC2SPayload`:
    `yaw, pitch` at press time, because the attack key is handled before that tick's rotation packet; decoding is
    tolerant like the AXMC's, a payload without aim reads NaN). `M1903A4FireService.register()` registers the type and
    the receiver, and its row in `config/payload-policy/actions.tsv` has the cells of `sparkdlc:fire_usec_rifle`
    (SAFE_TIME, STUN, SEEKER, RIFT, DAZE and DUEL_WEAPON deny, the rest allow: the states that refused the old item
    use, with Fear blocking neither). Raising the scope is still the item use and has no payload. The rifle need not
    be raised: a shot from the hip is a shot. The rifle must be the main-hand stack and
    `M1903A4Combat.decide`, the rifle's one gate, must say FIRE; a refusal is silent and spends nothing: not a MATCH
    (`OffMatchUse`), spectator, held (Control Expert stun, Engineer capture stun with the Jester Moment freeze, Taotie
    head daze (those two since owner 2026-11-20), Seeker remote lock, Kidnapper control, active Wraith, Dominator
    forced-shot sequence), SparkTraits `blocksWeaponAction`, cooling down (covers the Knight seal and every forced
    cooldown), or empty. An accepted shot first turns the shooter's server rotation to the payload's aim (yaw wrapped,
    head yaw too, pitch clamped to ±90°; the aim is trusted for direction only, and a payload without one fires along
    the server's own rotation), then spends the round, writes the 10 s cooldown, spawns Wathe's gunshot particle at the
    muzzle and calls `M1903A4Gunplay.onFired` and `M1903A4Combat.fire`, the order the bow release ran.
  - Shot (`M1903A4Combat.fire`, the 狮身豪 fist structure), after the round and the 10 s cooldown: one eye ray of
    50 blocks cut at the first collider block, the nearest eligible player (`RoundParticipants.ROLE_HOLDER`, SFA
    `canAffectPlayer(…, wathe:gun_shot)`, not Last Escape, Vendetta isolation) on lag-compensated volumes
    (`PlayerHitboxHistory`, margin 0.1), then nearest wins against a Raven Form crow
    (`BlackRavenCrowHits.onM1903A4Fired`, owner substituted), a Magician puppet (`m1903a4PuppetOnRay` /
    `endM1903A4Puppet`, Wathe gun reason, the shot is no kill) and the frozen Seeker seam
    `SeekerDeviceHits.onM1903A4Fired(shooter, picked, 50.0)` (which first asks Partygoers and Bomber
    drones; `m1903a4Absorber` is the read-only preview). `RangedSmokeCarve.ray` cuts a BEAR smoke tunnel and white
    smoke marks the path. One non-forced `killPlayer(victim, true, shooter, GameConstants.DeathReasons.GUN)`, so BEAR
    ricochet, the Bodyguard vest, Knight duel rules and every killPlayer veto apply. The ray, the muzzle and every seam
    read the shooter's rotation, which the fire service has just set from the payload, so no direction is threaded
    through them and nothing is sent back. No sleeper fallback. Inherited from
    the fist's seams, not resolved here: the player is picked on rewound volumes while the puppet and device steps
    measure current boxes, a crow is taken before the owner's eligibility is asked, and SparkStrength's HEAD hook on
    `onM1903A4Fired` (Partygoer, drone) runs before SparkWitch's own nearer device, ending the smoke at the ray's end.
    The shared path `M1903A4Combat.fireRifle` also takes an optional target rule, which only the condemned-only M16A4
    passes (see `item/m16a4/`); the M1903A4 never does.
  - Replay and sounds: the shot is recorded before the kill (`hit` flag; `replay.item_use.sparkdlc.m1903a4.shot` /
    `.miss` / `.reload`). `M1903A4Gunplay` (server only) plays open bolt on the first load, the seat sound 0.8 s per
    round, the closing bolt when a 2 s reload window lapses, the shot (mono, positional) and the bolt 1 s later; its
    state clears on disconnect, death, Wathe `ResetPlayer` and server stop. The kill confirmation plays only to the
    shooter and only for a real terminal death (`M1903A4Rules.confirmsKill`, SparkTraits interception included).
  - Cooldowns (`M1903A4Cooldowns`, `UsecCooldowns` model): every write is `max(existing, ticks)` through
    SparkTraits' exact setter, so a reload's 2 s floor never shortens a Fiend aura, Abyss suppression, AC shell or
    Saint penalty. Nominal 200 ticks (the shot) in `RoleItemCooldownNominals`; the opening lock is a round-start
    write, the reload floor is not a nominal.
  - Other lists: the rifle is on `MurderSenseAbility.DANGEROUS_ITEM_IDS` and is a foreign gun for
    `SaviorGunPickupRules` (any holder can fire it, like the AXMC). It is not bound: it stays in a dead Sniper's
    inventory and a Ragpicker can loot it with its rounds.
  - Client (`M1903A4Client`, called from `SparkDLCClient` right after the M16A4's registrar; presentation and intent
    only): it registers the scope provider, then one end-of-tick hook (re-arm the fire input, watch for a new round,
    settle the zoom while not scoped) and a reset on disconnect, join and off a confirmed server.
    - Scope (owner 2026-12-05): `M1903A4ScopeProfile` is a provider of the shared `client/scope` module, offered while
      the local player holds use with the rifle in the main hand (`isRaised`); the module's view gate decides whether
      the frame is scoped. Lens drawn and hand hidden (the defaults); zoom, look sensitivity and the Full-Screen Zoom
      periphery blur (`ScopeRules.peripheryBlurFor`) follow the shown magnification of `M1903A4ZoomState`, a
      `ScopeVariableZoom` of 1×–4× (`M1903A4Rules.ZOOM_MIN/MAX_MAGNIFICATION`; `ZOOM_NOTCHES_END_TO_END` = 8, so a
      notch is 4^(1/8) ≈ 1.19, about the AXMC's share). While scoped the profile consumes every wheel event, so the
      hotbar never changes. The scope reopens at the last magnification (releases, death and respawn keep it) and
      goes back to `ZOOM_ROUND_START_MAGNIFICATION` (2.5×) when the client sees a Wathe round begin
      (`M1903A4InputRules.beginsRound`, the AXMC's rule on the rifle's own state, so a mid-round join starts there
      too) and when the connection changes; there is no Shift jump. Nothing about the scope is sent: no scoped flag,
      no glint, and the server never learns the magnification. Scope View, Lens Resolution and Scoped Sensitivity are
      the module's shared settings.
    - Reticle (`M1903A4ReticleGeometry`, `M1903A4ReticleRenderer`): code-drawn in framebuffer pixels, a copy of the
      real rifle's M73B1 (Weaver 330C) telescope: a plain fine crosshair, two wires from rim to rim with no dot, posts
      or range marks, `round(H / 1080)` device pixels thick (at least 1) at every magnification and GUI scale, each
      flanked by the AXMC reticle's faint halo. The real scope was a fixed 2.5×, hence the round-start value; the
      1×–4× range is the owner's choice.
    - Fire input (`M1903A4FireInput`, pure rules in `M1903A4InputRules`; `M1903A4InputMixin` is the M16A4's and the
      AXMC's seam gated on this rifle): while the main hand holds the rifle (no spectator), `doAttack` and
      `handleBlockBreaking` are swallowed, so a left click never punches, mines or swings, and each fresh attack press
      taken from vanilla's own `wasPressed` reads in `handleInputEvents` (the item-in-use drain while raised, the
      `doAttack` loop from the hip: one path) sends one `sparkdlc:fire_m1903a4` with the press-time yaw and pitch,
      after flushing a same-tick hotbar slot through `SelectedSlotFlushInvoker`. A press with a screen open, a foreign
      camera, a running item cooldown or an empty rifle is swallowed without a packet (`sendsFire`; the server would
      refuse it anyway). A held key never repeats (the keyboard auto-repeat latch re-arms at a tick end that sees the
      key up). `M1903A4MacControlClickMixin` keeps Ctrl + left-click a left press on macOS
      (`MacControlClickRules.keepsLeftPress`), so it fires instead of raising the scope.
    - Target crosshair: `M1903A4CrosshairMixin` (`@ModifyExpressionValue` on Wathe's `CROSSHAIR` read, like the
      sibling hints) asks `M1903A4CrosshairTargeting`. Since owner 2026-12-05 it lights whenever a left click would
      fire (`M1903A4CrosshairRules.readyToFire`: rifle in the main hand, no spectator, a round loaded, no item
      cooldown; until then only during the charge), on the block-clipped 50-block ray, for the nearest visible living
      non-Wraith player or live puppet, boxes grown by the shot's margin, then `SmokeTargetOcclusion`. While the frame
      is scoped the reticle draws in the crosshair's place, so the hint shows from the hip and where a raised rifle is
      not scoped (third person).
    - First-person pose: `M1903A4ChargeWobbleMixin` wraps only the bow-sway translate (slice from the bow case's
      `20.0F`, dropped once the rifle is fully up, `M1903A4FirstPersonRules.RAISE_TICKS` = 20) and
      `M1903A4AimPoseMixin` shifts the main-hand rifle while it is the active hand. Both date from the bow and key on
      the rifle being the item in use, which is now the raised rifle; the scope hides the first-person hand on every
      scoped frame, so they are seen only where a raised rifle's hand is still drawn (a screen open).
- `item/m16a4/`: the M16A4 burst rifle (`sparkdlc:m16a4`, PR #15), an easter egg bound to no role: the creative tab
  and commands give it, and so does the Judge's death sentence, one marked condemned-only, to the Judge who passed it
  (`role/civilian/judge/`, owner 2026-12-07); no shop, loot table, loadout or Ragpicker / Junker pool names it. Numbers
  and the timing rules in `M16A4Rules`. Client in `client/item/m16a4/` and `client/mixin/item/m16a4/`.
  - Item (`M16A4Item`, a `BowItem` with `UseAction.NONE`): `maxCount(1)`; CUSTOM_DATA `Ammo` (31, absent = full),
    `Burst` (rounds left in the burst window, 3) and, on the death sentence's rifle only, `CondemnedOnly`
    (`M16A4Item.condemnedOnly` writes it, `isCondemnedOnly` reads it, and the tooltip adds the red
    `item.sparkdlc.m16a4.tooltip.condemned_only` line). One right-click is one trigger pull: it refills an empty
    window, enters the use state and fires while the button is down; the window is spent, not refilled, by an early
    release or a reload, and the use state stays idle until the release, so a held button never starts a second
    burst. The trigger state is per shooter in `M16A4Service` (server only, cleared on disconnect and server stop):
    the deadline of the next round and the stack the trigger was pulled on. Every round, the first of a pull
    included, goes through `fireWhenDue`: `M16A4Rules.roundDue` (the shooter's deadline; this is what caps the rate
    at 15 rounds/s whatever the client sends and however many rifles it carries) and a fresh `M16A4Combat.decide`;
    `usageTick` fires only the pulled stack. Rounds leave on ticks 0, 2, 3 of a burst (`nextDeadline` carries the
    fraction of 20/15). A gate that refuses mid-pull spends the window. Holding the trigger slows the shooter like a
    drawn bow (vanilla use state).
  - Gate and shot (`M16A4Combat`): the M1903A4's gate through `M1903A4Combat.decideForOpenGun` (main hand, spectator,
    the held states, `blocksWeaponAction`, the rifle's item cooldown, a round), except that an `OffMatchUse`
    PRESENTATION use fires; only a dead participant is refused. A MATCH shooter's round runs
    `M1903A4Combat.fireRifle` with 40 blocks, no white trace and no kill sound; everything else (eligibility, crow /
    puppet / Seeker / Partygoer / drone seams, the BEAR smoke tunnel, the item-use record of every round, one
    non-forced `killPlayer` with Wathe's `GUN` reason) is the M1903A4's code. A condemned-only stack also hands
    `fireRifle` a target rule (the `onlyTargets` overload, `JudgeRuntime.isCondemned` of the candidate): every player
    the rule refuses is filtered before the nearest pick, transparent like an ineligible one, and no crow, puppet,
    Seeker device, Partygoer or drone seam runs, so the round touches only a condemned player or stops at the ray's
    end; the reality-anchor break and the BEAR smoke tunnel along the ray, the record and the strike are unchanged.
    The rule reads the stack and the target, never the holder's role (see "Any-holder items"). The replay prints only the rounds that
    hit a player (`M16A4Replay`, `replay.item_use.sparkdlc.m16a4.shot`); a miss is recorded without a line, and the
    record still spends Ragpicker loot, so a looted rifle fires one round. A presentation round only plays the sound,
    the flash and the recoil and spends the round.
  - Reload (`M16A4Service`): left-click sends `sparkdlc:m16a4_reload` (no content; row in the payload policy table).
    The server asks `M16A4Combat.mayReload` (the fire gate without the magazine), starts a timer bound to that stack
    object (tactical 44 ticks to 31, empty 60 ticks to 30) and spends the window; the magazine is written only when
    the timer ends, and the timer is dropped when the stack is no longer the main-hand stack, on death, Wathe
    `ResetPlayer`, disconnect and server stop. No round leaves while it runs. `sparkdlc:m16a4_shot` (S2C, shooter
    only) kicks the view 4 degrees per round.
  - Other lists: on `MurderSenseAbility.DANGEROUS_ITEM_IDS` and a foreign gun for `SaviorGunPickupRules`, like the
    M1903A4. Not in `wathe:guns` (Wathe's `gunshoot` receiver fires any tagged gun), not bound, no cooldown nominal.
  - Client: `M16A4InputMixin` + `M16A4ReloadInput` are the launcher's left-click layer with a reload for a shot
    (`doAttack` and `handleBlockBreaking` swallowed, the press edge taken from vanilla's own `wasPressed` reads, a
    keyboard auto-repeat latch); `M16A4MacControlClickMixin` keeps Ctrl + left-click a left press on macOS;
    `M16A4AimPoseMixin` holds the main-hand rifle in the M1903A4's raised first-person frame at all times;
    `M16A4ArmPoseMixin` (priority 1600, the M32A1's wrapper) answers `BOW_AND_ARROW` for the shown main-hand rifle;
    `M16A4EquipMixin` skips the equip animation on a pull, as Wathe does for its guns.
- The five house drinks (`sparkdlc:abyss_champagne`, `crimson_martini`, `sunset_whiskey`, `polar_mint`,
  `blackberry_dream`, PR #17), of no role: only the creative tab or a command gives them, for map makers to put on
  drink trays. They have no class of their own: `SparkDlcItems.registerHouseDrink` registers each as a Wathe
  `CocktailItem` with Wathe's cocktail settings (`maxCount(1)`, the honey bottle's food component), last in
  `registerRoleItems`. So they behave exactly like a martini (40 ticks, emptied when drunk, drink task, no status
  effect) and every `instanceof CocktailItem` rule of Wathe, NoellesRoles and this mod covers them.
- `role/civilian/fruitvendor/`: the Fruit Vendor (`sparkdlc:fruit_vendor`, 水果贩, color `0xC0F07E`), contributed in
  PR #16 by Rins_ZeroX and reworked in review (2026-11-28); every number lives in `FruitVendorRules`.
  - Registration: a SparkFactionAPI civilian role with the Master Planner's profile (Wathe-native civilian, REAL
    mood, 10 s `maxSprintTime`, no round clock, no appearance condition), drawn by Wathe's civilian pass, registered
    after the Sniper and right before the Insider. Never a police variant or a Witch-skill role. No payload, no
    component, no skill key. `FruitVendorFeatureService` (from `RoleEvents`, after the Sniper's hub, before USEC)
    registers `FruitVendorService`, then `BananaPeelService`.
  - Shop and coins (`FruitVendorService`, the Planner's pattern): `BuildShopEntries` for a living Fruit Vendor only,
    every row through the Charisma discount: a random fruit (`sparkdlc:fruit_crate`, 75, 60 s cooldown; a fixed apple
    display stack named by `shop.sparkdlc.fruit_vendor.random_fruit`, the real fruit, apple / sweet berries / melon
    slice / glow berries, rolled by the server in `onBuy`, because Wathe builds the list on both sides), banana 125,
    orange 75, enlightenment berry 100. `CanSeeMoney`: ALLOW while playing and alive, DENY otherwise, no answer for
    any other role. +50 per task (`TaskComplete`; not for an Impostor holder, whose trait pays the task income) and
    +100 per kill (`KillPlayer.AFTER`, a killer other than the victim), both through `addToBalance` and both only in
    an ACTIVE round for a living, survival, not Wraith-restricted Fruit Vendor. The kill reward does not look at the
    victim's faction, and an Impostor holder also keeps the trait's own kill coins.
  - Fruit (`item/fruit/`, registered in `SparkDlcItems.registerRoleItems` right before the medical items, which come last): banana (4 / 0.4), orange (3 / 0.3),
    enlightenment berry (2 / 0.2), all always edible. They are real food, so for anyone who eats one Wathe's
    `eatFood` hook completes the eat task, as platter food does. `BananaItem` hands the eater a banana peel (inventory,
    else dropped); `EffectFruitItem` adds Speed II for 8 s (orange) or vanilla Glowing for 12 s (berry), which every
    client draws through walls.
  - Banana peel: `BananaPeelItem.use` (its own raycast and the Hunter trap's floor search, no cooldown) drops a
    `BananaPeelEntity` (`sparkdlc:banana_peel`, registered last in `registerRoleEntities`, never saved, 0.6 x 0.06, no
    collision) on the block top under the crosshair, refused where a peel already lies. The entity is server logic
    only: gone after five minutes, and until then each tick the first player overlapping it who passes
    `BananaPeelService.canSlip` (playing and alive in the running game, survival or adventure, not an active Wraith:
    the Hunter trap's gates plus the round gate) slips and uses the peel up. There is no arming delay (owner
    2026-11-28): a peel is live from the tick it lands, so one dropped under a player's feet, the Fruit Vendor's own
    included, slips them at once. The Fruit Vendor herself and her faction are not exempt.
  - Slip (`BananaPeelService`, per-player map keyed by UUID, server tick clock): a random horizontal direction, a
    0.85 shove damped by 0.82 a tick (sent only while the player is on the ground, and no more once it has died
    down, so a fall is never held up), and Slowness 255 for a random 20 to 170 ticks in steps of 10, so the player
    cannot steer. It ends early, and takes that Slowness back, when the player stops passing `canSlip` (Wathe's kill
    makes the victim a spectator), on `ResetPlayer`, on a disconnect, on server stop and at both edges of a round
    (`ON_FINISH_INITIALIZE` / `ON_FINISH_FINALIZE`), which also discard every peel of that world. Damage does not
    end it.
  - Client: `client/render/entity/BananaPeelRenderer` draws the peel item flat on the floor. Lang: the role's
    announcement, letter and `role.desc` keys, the four items, the entity, the shop row and
    `message.sparkdlc.fruit_vendor.slipped`.
  - Open (owner calls, left as contributed): the fruit is not in the hidden-equipment list, so fruit in hand shows; a
    peel is not removed when its support block goes; neither the peel nor the slip writes a replay line.
  - Guidebook: `guidebook/roles/sparkdlc/fruit_vendor.json` (2026-11-28), filed under the civilian group in
    `GuidebookNavigation` and listed on the civilian faction page; no hand-made plate yet. The contributed `FruitPlatterService` (fruit onto Wathe platters) was never registered and is removed: a
    platter hands out copies for ever, so one banana would have become an endless supply.
- `role/witch/`: rules shared by Grand Witch and Accomplice.
  - Other-witch roles (owner 2026-11-13): `OtherWitchRoles` is the one list of roles the Grand Witch's instinct
    specially recognises, by role id: the Apprentice Witch, the Murderous Witch and the Witch Trial girls (魔裁,
    owner 2026-11-11, the 魔法少女的魔女裁判 character roles: Emma, Noa, Hanna, Natsume Anan, Tachibana Sherry,
    Nikaido Hiro, Sawatari Koko). Ask it through `contains` / `isWitchTrialGirl` (Role or id) and `ids()`;
    `WitchFactionRules.isOtherWitchRole` / `isWitchTrialGirl` delegate to it.
    The Grand Witch's instinct shows them in
    `OTHER_WITCH_INSTINCT_COLOR` (`OtherWitchRoles.INSTINCT_COLOR`), whatever their own faction;
    accomplices and the Curser still see them in the non-witch colour. It is an instinct class only: no Witch
    faction membership, mana, factor or kill-mana bonus, Rift Gate access, trait pool or `gui.sparkdlc.skills`
    panel. A new 魔裁 role adds its id to `OtherWitchRoles.WITCH_TRIAL_GIRL_IDS`.
- `role/witch/accomplice/variant/`: the special-accomplice pool (`AccompliceVariants`, the promotion roll
  `AccompliceVariantRoll`, the `sparkdlc:accomplice_variant_round` ledger, and the per-variant hooks: the
  post-promotion callback and the variant's own skills for the `gui.sparkdlc.skills` panel).
- `role/witch/potiongunner/`: Potion Gunner (`sparkdlc:potion_gunner`) rules and constants (`PotionGunnerRules`,
  `PotionShellType`, `PotionBallistics`), pool registration, shop, loadout, bound-item rules and lifecycle.
  Subpackages: `launcher/` (the launcher item, inventory loading, the server-authoritative fire service, the backblast)
  and `shell/` (the shell items and entity, flat flight, blast targeting and falloff, rewards) with `shell/effect/`
  (GW-DK, GW-AC, GW-MR, TR, harmless burning). Its mixins live in `mixin/role/witch/potiongunner/` and
  `client/mixin/role/witch/potiongunner/`; client presentation (the scope profile and reticle on the shared `client/scope`
  module, fire input, HUD, two-handed pose, the in-flight shell model) in `client/role/witch/potiongunner/`. Its packet is
  `net/FirePotionLauncherC2SPacket`.
- `role/witch/grandwitch/`: Grand-Witch-private permanent sword reward, spells and fear;
  `GrandWitchFeatureService` also owns the round lifecycle of the special-accomplice ledger (seed at
  `ON_FINISH_INITIALIZE`, clear at `ON_FINISH_FINALIZE`). Its `factor/` ledger is shared: cumulative world-wide
  quota, delayed private network views, source-independent income, and persistent provenance.
  Two entries serve 二阶堂希罗's 魔女化 (2026-11-11) and need no Grand Witch or Emma (the ledger opens at every
  `ON_FINISH_INITIALIZE` whatever the roles are). `WitchFactorService.grantSelfMade(holder)`: a quota-free factor
  for a living eligible carrier without one, mature at once, owner = the holder herself; it spends nothing, ignores an
  exhausted quota (NBT `SelfMade` keeps the reload floor from counting it) and is otherwise an ordinary factor (Grand
  Witch mana, mood drain for REAL-mood roles, Purify, inheritance, Emma's kill reward, the network view) with one
  exception: it never counts toward Emma's Speed threshold. `Factor.selfMade` (per-entry NBT `SelfMade`, written only
  when set; an older entry is self-made when owner == holder) stays on every copy, an heir's inherited one included,
  and the tick counts only `Factor.countsTowardSpeed` (mature and spread) into `observeMatureCarriers`. `exposeRoleColor` /
  `concealRoleColor`: a server set of players shown in their own role colour instead of the factor violet, with or
  without a factor; it is not saved (its writer re-asserts it every tick), ends with the player's death or role, and
  travels only in the per-recipient `View` (`View.sanitized`: an unauthorized recipient gets no id; living targets
  only), appended after the two view bits, so the older packet layout still reads.
  Its client presentation lives in `client/role/witch/grandwitch/`. The held sword's cooldowns (owner pick A2 + B2, 2026-10-05)
  are drawn by `GrandWitchSwordHud`, with pure layout in `GrandWitchSwordHudRules`. `GrandWitchSwordCrosshairMixin`
  draws a kill glyph left of Wathe's crosshair, dash chevrons right of it, and the attack bar under it.
  `GrandWitchSwordCooldownMixin` draws a slot badge (kill seconds plus five dash pips) above whichever hotbar or
  off-hand slot holds the sword. While the sword is held, the badge replaces Wathe's own cooldown number. The
  bottom-right role lines no longer show the kill or dash timers.
  Both mixins belong to the item and ask no role (owner 2026-12-01, "仪礼剑对非大魔女没有显示 cd UI"; until then both
  also asked `GrandWitchClientPresentation.isGrandWitch`, so another holder saw neither the kill cooldown nor the
  marks): their gates are the confirmed server and `GameFunctions.isPlayerPlayingAndAlive` (the crosshair also first
  person, HUD shown, sword in the main hand). Where the badge is not drawn (no round, a dead holder) Wathe's number
  is not cancelled either. The timers they read are the holder's own whatever the role: the 30 s kill cooldown in
  `sparkdlc:grand_witch_runtime` (registered for every player, ticked on both sides, `shouldSyncWith` the player
  alone) and the sword's vanilla item cooldown for the dash. What stays the Grand Witch's is her grant: the
  bottom-right "未解锁 (n/2任务)" line (`GrandWitchClientPresentation.renderHud`, behind `isGrandWitch`) and the sword
  row of her inventory skill card (`OwnerInventoryPresenter`, unlock progress and kill / dash seconds). Server:
  `WitchFactionFeatureService.assignForRole` no longer deletes the sword of a player assigned another role (it
  retires only the legacy sword window and its music); death, reset and round end still delete it
  (`clearPlayerRuntime`). Game test `MeleeBodyHitGameTest#theCeremonialSwordServesAHolderWhoIsNoGrandWitch`.
- `role/witch/abysslistener/`: Abyss Listener (`sparkdlc:abyss_listener`, 聆渊者) frozen tuning constants and pure
  predicates (`AbyssListenerRules`), the role definition (`AbyssListenerRole`), its special-accomplice pool entry and
  feature wiring (`AbyssListenerFeatureService`), the role-owned shop (`AbyssListenerShopService`), replay formatters
  (`AbyssListenerReplayFormatters`), and `AbyssSuppression`, the only place the skill, the gun, and the zone decide
  eligibility and write suppression state. Its trait reads (Conscience, Impostor) ask
  `SparkTraitsApi.hasActiveTrait` directly.
  - `shriek/`: `WardensShriekService`, the Warden's Shriek handler on the shared Witch-skill path.
  - `gun/`: the Shriek Gun: `ShriekGunItem` (the `Item#use` entry), `ShriekGunService` (server fire mode, match
    beam, hit, presentation, record, and the off-match presentation shot), `ShriekGunRules` (pure fire mode, ally/enemy
    hit plan, sync-capped knockback vector, particle spacing, Vendetta rule), and `ShriekGunTargeting` (side-neutral
    beam geometry shared by the server hit and the client crosshair).
  - `loadout/`: the bound gun: `AbyssListenerInventoryRules` (pure binding matrix, the role's own-gun entitlement,
    the drop return for a holder no sweep decides, round-start gate), `AbyssListenerGunSweep` (participant-only sweep
    gate, the three-way sweep action, pure reconcile decisions, staggered cadence, full-hotbar displacement slot), and
    `AbyssListenerLoadout` (grants, the sweep, the drop return, death/reset/finalize removal).
  - `zone/`: the Deep Dark Spore Flask (item, thrown entity, and its registration in `AbyssListenerEntities`); the Deep
    Dark Zone terrain: flood-fill shape and landing cell (`DeepDarkZoneShape`), eligibility and palette
    (`DeepDarkZoneEligibility`), timeline (`DeepDarkZoneSchedule`), in-memory registry (`DeepDarkZoneState`), section
    grouping (`DeepDarkZoneSections`), read-only world adapter (`DeepDarkZoneBlocks`), chunk-delta sender
    (`DeepDarkZoneSync`), per-section delivery bookkeeping (`DeepDarkZoneDelivery`), sampled vanilla cues (`DeepDarkZoneCues`), and the runtime with its lifecycle
    (`DeepDarkZoneService`); standing effects, exposure, and drain operands (`DeepDarkZoneStandingRules`,
    `DeepDarkZoneStandingService`, `DeepDarkZoneStandingDrain`); and the owner-only `AbyssZoneExposureComponent`.
  - Its mixins live in `mixin/role/witch/abysslistener/` (the five Shriek Gun guards and the zone mood drain) and
    `client/mixin/role/witch/abysslistener/` (`ShriekGunCrosshairMixin`); the pseudo task line is drawn through the shared
    `client/mixin/hud/MoodRendererTaskTailMixin` and its read-only row accessor `MoodRendererTaskRowAccessor`.
  - Its client presentation lives in `client/role/witch/abysslistener/`, registered once by `AbyssListenerClient.init()`: the
    crosshair hint `ShriekGunClientTargeting` and the pseudo task line `AbyssZoneExposureTaskLine` (with its
    `AbyssZoneExposureTaskLineRules`).
- `item/firepoker/FirePokerFallAttributionService` (historical name kept): the shared train-fall push ledger for every
  pushing weapon (Fire Poker and Shriek Gun), not only the Fire Poker.
- `role/witch/riftwalker/`: Riftwalker (`sparkdlc:riftwalker`, 隙行者) role definition, rules, gate-user
  classification (`RiftGateUser`, `RiftGateUsers`), shared status probes (`RiftwalkerStatusProbes`), special-accomplice
  pool entry, feature wiring, and shop. Subpackages: `gate/` (Rift Gate item, entity, placement, lifecycle, the
  gate registry, and the operator-only Rift Gate Remover), `session/` (server-authoritative in-gate sessions, guards, and the occupant affect policy),
  `projectile/` (projectiles through gates), `sabbath/` (Witches' Sabbath), `tablet/` (the tablet gate console),
  `swapper/` (the NoellesRoles Swapper crush), and `net/` (payloads and `RiftwalkerNetworking`). Its mixins live in
  `mixin/role/witch/riftwalker/` and `client/mixin/role/witch/riftwalker/`; client presentation (gate renderer and outline, in-gate input
  lock, grey view and HUD, console screen) lives in `client/role/witch/riftwalker/` (`gate/`, `session/`, `tablet/`, `swapper/`).
- `role/witch/bewitched/`: Bewitched (`sparkdlc:bewitched`, 魔化使) role definition (`BewitchedRole`), constants
  and pure predicates (`BewitchedRules`: task threshold, money visibility, queue decision), the pure promotion role
  choice and lock rules (`BewitchedPromotionRules`), the owner-synced task counter (`BewitchedPlayerComponent`,
  `sparkdlc:bewitched`), the end-of-tick promotion queue (`BewitchedPromotionQueue`), the promotion transaction
  (`BewitchedPromotionService`), the empty shop and balance visibility (`BewitchedShopService`) and the wiring
  (`BewitchedFeatureService`). Its round-start dealing is the witch third-faction lineup
  (`faction/witch/WitchThirdFactionLineup`, pure `faction/witch/WitchThirdFactionLineupRules`); the forced lock lives in `WitchWorldComponent` (`component/ForcedAccompliceRoleLocks`)
  and `command/ForceAccompliceRoleCommand`. Client presentation (the `n/2` HUD line) lives in
  `client/role/witch/bewitched/BewitchedClientPresentation`, registered once from `SparkDLCClient`.
- `role/civilian/emma/`: unique cop claim, role-owned mana skill, delayed backlash,
  speed latch, and one reward per gun cycle.
- `role/civilian/judge/`: the Judge (`sparkdlc:judge`, 法官, color `0xDFA94F`), a police variant on the shared
  Vigilante slots (`PoliceSlotAssignmentService`, below) with Wathe's revolver at the deal
  (`JudgeRuntime.grantLateLoadout` for a late Judge), 0 coins and 50 per task (`JudgeEconomyService`). The ability key
  opens a selection of the living participants `DirectSkillTargeting` allows (`JudgeRuntime.openSelection`, a 30 s
  nonce session in `JudgeSelectionSessions`; Grand Witch Fear refuses it), and the confirmed pick is one judgment
  (`JudgeRuntime.confirmSelection`, `JudgeRoundState.judge`; owner 2026-12-07). It costs 50 coins
  (`JudgeRules.JUDGMENT_COST`), charged on ACQUITTED and SENTENCED, never on INVALID, ALREADY_SENTENCED (a target still
  revealed, banned or condemned) or INSUFFICIENT_MONEY. The sentence follows the defendant's committed kills this
  round (`JudgeRoundState.kills`: deaths `JudgeKillAttribution.committed` credits to a responsible participant, never a
  self-kill) through `JudgeRules.sentenceFor`: 0 acquitted; 1 revealed to everyone for 10 s; 2–3 revealed 20 s and
  unable to kill for 5 s; 4–7 revealed 30 s and unable to kill for 30 s; 8 or more condemned (死囚): revealed until
  the round ends, no kill ban, the title 「本庭宣判X死刑」 (`title.sparkdlc.judge.death_sentence`) for every player in
  the world, and the Judge receives an M16A4 marked condemned-only (`M16A4Item.condemnedOnly`, into the inventory or
  dropped at the feet; see `item/m16a4/` and "Any-holder items"). Every guilty verdict plays vanilla's anvil landing
  (pitch 0.8) to every player in the world through `playSoundToPlayer` and sends the defendant a red chat notice
  (`message.sparkdlc.judge.defendant.sentenced` / `sentenced_ban` / `condemned`); the Judge reads the outcome on the
  action bar, and nothing else is announced in chat.
  - Kill ban: `JudgeWorldComponent.isSentenced` is the server-side ban alone (a client always reads false). It is the
    attacker-side immunity `sparkdlc:judge_sentence` (`JudgeKillAttribution.answer` through `JudgeRuntime.blocksKill`,
    which the gun outcome, assassin, vanilla-damage and train-fall hooks ask too), bound to the responsible UUID even
    while offline or dead. A reveal blocks nothing.
  - State and wire: `JudgeRoundState` keeps the round's participants, kills, reveal and ban expiries and the condemned
    set; `JudgeWorldComponent.isRevealed` / `isCondemned` answer on both sides. The sync carries only what everyone
    sees and goes only to a living participant of an ACTIVE round who is neither spectator nor creative: the timed
    reveals (remaining ticks, at most `JudgeRules.MAX_TIMED_TICKS`, 30 s), then the condemned set; the ban is never
    synced. NBT per player: `Kills`, `RevealExpiry`, `BanExpiry`, `Condemned`. A round saved before 2026-12-07 has
    only `SentenceExpiry` per player (its one sentence was outline and kill ban at once), read as both reveal and ban;
    its world-level `OpeningParticipants` is no longer read and is removed on the next write.
  - Client: `JudgeClientHooks` (`WatheClientJudgeOutlineMixin`) fills an absent instinct highlight of a revealed
    player in orange (`JudgeRules.OUTLINE_COLOR`) for a timed reveal and in red (`CONDEMNED_COLOR`) for the condemned,
    behind explicit `skip` results and the hard hides (invisibility, trait instinct hides, morph corpse mode, Wraith
    views, witch instinct suppression, the Black Raven's Perception window). The HUD line is under
    `client/role/civilian/judge/` below; the record is W13 under `record/AchievementRecords`.
- `role/civilian/controlexpert/`: Control Expert round-start loadout, task-money economy,
  restricted shop, Disruptor, Taser, thrown Shock Device, owner-only status, stun application
  with owned-effect tracking, and lifecycle cleanup; its mixins live in `mixin/role/civilian/controlexpert/`
  and `client/mixin/role/civilian/controlexpert/`, client presentation (status HUD, stun input lock, Taser
  crosshair) in `client/role/civilian/controlexpert/`.
  Since PR #14 (2026-11-27) the shop's first entry sells the reality stabilization anchor instead of the Disruptor
  (same 100 coins, no stock limit); the Disruptor item, its cooldown and its instinct gate remain, but no shop sells
  it. The anchor itself is not a Control Expert class: `item/RealityAnchorItem`, `entity/RealityAnchorEntity`,
  `entity/RealityAnchorAuraService`, `entity/RealityAnchorHits`, `client/hooks/RealityAnchorClientHooks`,
  `client/render/entity/RealityAnchorEntityRenderer` and `BlockbenchRotatedModel`.
  `ControlExpertStun.isStunned` (both sides) is the one "controlled" read for some 45 calling classes (interaction
  guards, the stun payload deny-list and its derived guards, role-skill refusals, the client key lock with free mouse
  look). Besides a real Taser stun it answers true for the Raven landing hold, the rope strangle hold, the Noose hold
  (`NooseHold`, a player riding a `NooseEntity`, 2026-12-04) and, since PR #21, the Ninja's Focus self-hold: `ControlExpertStatusComponent.inputHold` (owner-synced, never saved) is set by
  `NinjaSecondSkill` and read only through `isStunned`, so every consumer treats the self-hold as a Control Expert
  stun (owner design). It brings no Taser Blindness or Slowness, and readers of the component's own
  `isStunned()` (the status HUD) do not see it.
- `role/civilian/seeker/`: Seeker (`sparkdlc:seeker`) role rules, loadout, economy, shop,
  owner-private `SeekerStatusComponent`, targeting predicates (`SeekerTargeting`), and lifecycle
  cleanup. Subpackages: `device/` (car and camera entities, placement, battery, cooldowns, shared
  car physics, sounds), `remote/` (server-authoritative remote-view sessions and the owner-simulated
  car move validator), `hit/` (every device-break source, the single `SeekerDamageRules.mayBreak`
  gate, nearest-wins raycasts, the breaker mark), `net/` (payloads), `console/` (tablet console
  service), and `taotie/` (NoellesRoles Taotie swallow seam). Its mixins live in `mixin/role/civilian/seeker/`
  and `client/mixin/role/civilian/seeker/`; client presentation (console screen, remote view and car driver,
  device renderers) in `client/role/civilian/seeker/`. Cross-mod seams go through `SparkTraitsApi` (asked directly),
  `role/civilian/controlexpert/ControlExpertStunCounter`, `compat/noellesroles/NoellesTaotieSeekerBridge`,
  `tablet/TabletItemLookup`, and `item/m67/M67MatchBlastHits`.
  - Guest devices (2026-12-04, owner: "破坏是同搜查者小车的破坏机制"): a placed device of another feature may extend
    `device/SeekerDeviceEntity` only to be broken exactly as the remote car is. It answers `isGuestDevice()` true,
    replaces the Seeker self-check (`passesServerSelfCheck`, protected) with its own, and is broken through its
    `breakAsGuest(source, breaker)`: `SeekerDeviceService.breakDevice` hands it over before any Seeker bookkeeping
    (session, state, replay, mark, chat, break sound), and its `kind()` is never read for that bookkeeping. Every
    `SeekerDeviceHits` entry, the client nearest-wins wrappers (`SeekerDeviceRaycast`) and every other weapon that
    weighs Seeker devices on its line reach it with the same `SeekerDamageRules.mayBreak` gate (its `ownerUuid()` the
    proxy target) and geometry; `SeekerInstinctClientHooks` never outlines a guest. A guest syncs its placer
    (`guestPlacerUuid()`, null for Seeker devices), which `SeekerDeviceRaycast.isOwnDevice` reads on the client so the
    placer's own weapons pass through it there as on the server. The only guest is 夏目安安's
    Mischief pencil (`role/killer/natsume/NatsumeMischiefPencilEntity`).
- `role/civilian/usec/`: USEC (`sparkdlc:usec`), the fifth police variant. Its only weapon is the AXMC bolt-action
  sniper rifle (`sparkdlc:axmc`; the owner named it AXMC on 2026-10-07 and changed the item id from
  `sparkdlc:usec_rifle` on 2026-12-04, the old id being an alias in `tools/unify/legacy-ids.tsv`; the classes, the
  role name and the rifle's sound, payload and replay ids stay "USEC" / `usec_rifle`). Qn/Dn/Sn are the owner
  decisions in `docs/plans/2026-10-07-usec.md` (all answered).
  - Owner decisions: the round starts with one empty rifle (no magazine, empty chamber, no suppressor), 0 coins and a
    60 s rifle lock (Q1, D10). The shop sells a 5-round magazine for 25, one .338 FMJ round for 50 and one .338 AP round
    for 150 (all unlimited), and a suppressor for 50 (stock 1) (Q1, D11). Income is +50 per task plus +5 every 10 s with
    no cap (Q1+). The stamina cap is 20 s and regeneration is doubled, both stacking with traits. Death drops one Wathe
    revolver and deletes the rifle and its parts (Q2). Right-click scopes, left-click fires, and hip fire is as accurate
    (Q15). Grand Witch Fear blocks neither the shot nor the attachments (Q14).
    Any holder (owner, 2026-11-05: "AXMC 用不了是个 Bug", "只是死后不掉落罢了"; same rule as the BEAR M32A1): whoever
    holds the rifle and its parts may use them with the full effect (fire, attachments, cursor loading, shield
    piercing, the scope glint and scope-in sound, the ammo HUD), in a round or off-match (presentation-only there,
    `util/OffMatchUse`); Wathe's own rules decide every drop, nothing strips them from a holder, and they vanish
    instead of dropping when any holder dies. The shop, the stamina, the income and the instinct cloak stay the USEC's.
    Passive (owner, 2026-10-08): while scoped, a USEC is hidden from the keyed instinct x-ray of every living viewer
    within 12 blocks; spectators, Rift occupants and active Wraiths still see it, and always-on highlights stay (see
    `client/role/civilian/usec/` instinct cloak). Other holders are never cloaked.
  - Registration: a SparkFactionAPI civilian role (Wathe-native civilian, REAL mood, 20 s `maxSprintTime`, no appearance
    condition) registered right before the Insider in `registerOwnRoles` and right after the Seeker in the
    assassin-guess order. It is drawn only through the shared Vigilante slots
    (`PoliceSlotAssignmentService.VARIANT_IDS`; a slot never draws a variant someone already holds).
    `PoliceRoles.register` gives it the SparkTraits police traits and the free SparkStrength tablet; it is in the Black
    Raven `POLICE_IDS`, is not in `isRegisteredSkillRole` or `WitchSkillRegistry`, and never renders in the
    `gui.sparkdlc.skills` panel.
  - Foundation: `UsecRules` holds every owner number and literal id (both sides read it; nothing redefines it).
    `UsecAmmoType` is FMJ or AP; its `id()` is the stable serialized id. `UsecMagazineContents` is immutable and ordered
    bottom to top: LIFO, mixed loading allowed, and a magazine's name lists its rounds in firing order, e.g.
    `弹匣 [AP·FMJ·FMJ]`. `UsecRifleState` (chamber, inserted magazine, suppressor) lives only in vanilla `CUSTOM_DATA`
    under the stable key `UsecRifle`; a list under `Magazine` (even an empty one) means a magazine is inserted.
    `UsecBallistics` is the pure energy and drop model shared by the server tracer and the client reticle. The five
    items are the rifle, the magazine, the FMJ and AP rounds and the suppressor. Payload types register only in
    `net/UsecNetworking` (from `SparkDlcPackets`): C2S `sparkdlc:fire_usec_rifle`, `sparkdlc:usec_attachment` and
    `sparkdlc:usec_scope`, S2C `sparkdlc:usec_bullet_impacts`; each owning service registers its own receiver.
    `UsecPlayerComponent` (`sparkdlc:usec_player`, `NEVER_COPY`, appended last in the CCA list, never saved) holds
    only the `scoped` flag, synced to everyone for the scope glint. `UsecFeatureService` (the single line appended last
    in `RoleEvents`) and `client/role/civilian/usec/UsecClientModule` (the single line appended last in `SparkDLCClient`) fix
    the registration order, which is the listener order within each event. `UsecCooldowns` is the single max + exact
    writer of the rifle cooldown (the 60 s lock and the bolt): SparkTraits' exact write, never
    shortening a longer running cooldown (Saint Karma, the Fiend aura). It is also the one shared classifier
    (`UsecCooldowns.read` / `classify`): remaining and total ticks from the vanilla entry's start and end ticks; an entry
    is a bolt only with the caller's evidence and a total of at most 40 ticks (Fast Reload's 28 included), anything else
    another lock for its whole length. The length alone never makes a bolt: SparkFactionAPI's exact forced writer (the
    Shriek Gun's 40 ticks, the AC shell's up to 8) restarts the entry, so a forced lock on a ready rifle has a bolt's
    total. The evidence comes from the client's `UsecBoltWatch` (see `client/role/civilian/usec/`); the ammo HUD, the attachment
    screen and the bolt sway all read the classifier through `UsecBoltWatchClient.status`, and the server reads only
    `remainingTicks`. The cooldown never stops the scope:
    `mixin/role/civilian/usec/ServerPlayerInteractionManagerUsecScopeMixin` and `client/mixin/role/civilian/usec/UsecRifleUseCooldownMixin` wrap the
    one `isCoolingDown` call of server `interactItem` and of the client `interactItem` lambda `method_41929` so it reads
    "not cooling" for `UsecRifleItem`, so `use` (which only scopes, and Shift jumps the zoom) runs during the lock
    and the bolt; firing stays cooldown-gated in `UsecFireRules`. The same two wraps exempt the two other items whose
    `use` only aims: the M32A1 and, since owner 2026-12-05, the Sniper's `M1903A4Item` (its fire payload stays
    cooldown-gated in `M1903A4Combat.decide`); every other item keeps vanilla's check. The `axmc` nominal is the
    40-tick bolt (the lock is not a nominal), and no `RoleItemCooldownReleases` case exists because only the vanilla cooldown
    gates the rifle. The rifle asks `SparkTraitsApi` directly (Marksman, Fast Reload); a missing player reads as no
    trait.
  - Economy (`UsecEconomyService`): its own `ON_FINISH_INITIALIZE` phase `sparkdlc:usec_economy_finish_initialize`
    (after the default phase) sets each living final USEC's balance to 0; the loadout never writes the balance. Each
    task pays +50, never to a SparkTraits Impostor (`SparkTraitsApi.hasActiveTrait`, facade only).
    Wathe's passive-money ticks (`getTime() % 200 == 0`, `END_WORLD_TICK`) pay +5 with no cap to an ACTIVE, playing,
    alive, survival, exact USEC that is not a restricted Wraith. `CanSeeMoney` allows a living USEC and answers DENY
    for a dead one (Insider model, 2026-11-10; no answer while STARTING, so Wathe's role-only shop fallback no longer
    shows a dead USEC its coins).
  - Shop (`UsecShopService`, `UsecShopRules`): rebuilt on both sides for the exact role (a role-only gate, because Wathe
    caches stock limits while STARTING), keeping `sparkdlc:*` entries and applying the Charisma discount. A bought
    round (`UsecShopPurchase`) first tops up a shown same-item stack with room for the whole purchase (hotbar 0-8, then
    27-35 only when `LimitedInventoryRows.isSecondRowShown()`, never hidden storage); otherwise it runs a handler-less
    twin entry's default `onBuy`, so SparkFactionAPI's second-row fallback applies and a full inventory fails uncharged.
    The magazine (sold empty) and the suppressor keep the default `onBuy`. Bought rounds are never auto-loaded, and the
    tablet is never sold.
  - Stamina: the 20 s cap is the role's `maxSprintTime`, which SparkTraits Excellent Physique doubles again.
    `mixin/role/civilian/usec/UsecStaminaRegenMixin` (common config, priority 1500) captures stamina at `PlayerEntity.tickMovement`
    HEAD with `order = 0`, before Wathe's `wathe$limitSprint`. At TAIL, after the Excellent Physique bonus and on real
    regeneration ticks only, `UsecStaminaService` sets `prev + 2 × (cur − prev)`, clamped to the cap: a deliberate ×4
    with Excellent Physique. The server copy is authoritative; the local client applies the same boost to its own
    prediction only. The boosted roles are `UsecStaminaRules.boostsRole`: USEC, BEAR and, since PR #21 (owner design),
    the NoellesRoles Detective (`noellesroles:detective`), whose 20 s cap comes from
    `mixin/role/civilian/detective/DetectiveStaminaMixin` (`Role.getMaxSprintTime` HEAD → `UsecRules.MAX_SPRINT_TICKS`).
  - Lifecycle (`UsecLifecycleService`, `UsecLoadoutService`): in the `sparkdlc:usec_finish_initialize` phase of
    `GameEvents.ON_FINISH_INITIALIZE`, ordered after `Event.DEFAULT_PHASE` (the Seeker pattern; the round is still
    STARTING), each living final USEC gets one empty rifle through `insertStack` plus the 60 s lock. The rifle is
    outside `wathe:guns`, so the SparkTraits Impostor gun rule never refuses it. A playing, alive player who becomes
    USEC while the round is ACTIVE gets the same grant once per round (`UsecLoadoutService.isGranted`). Nothing
    re-grants, so a confiscated rifle stays gone. A role change away from USEC changes nothing: the former USEC keeps
    the rifle and the grant record (no second grant or lock in the same round).
  - Bound items (owner, 2026-11-05; the BEAR M32A1 answer "直接走 wathe 的机制……不应该到别人的包里就被收走"): the five
    items, identified by class in `UsecInventoryRules`, are bound to the holder's life only. They move like every other
    item under Wathe's own rules: in a live round (train HUD, alive, survival) Wathe already refuses Q, Drop All, the
    offhand swap, in-screen THROW and click-outside drops and puts a closing screen's cursor back into the inventory;
    containers, item frames and off-match drops are vanilla. No sweep, role change or round end strips them from a
    holder, USEC or not (an AXMC in someone else's inventory got there on purpose, e.g. an admin's `/give`, which now
    yields exactly the requested count without any `GiveCommandDropScope` handling). They never drop on death:
    `mixin/role/civilian/usec/GameFunctionsUsecItemDropMixin` (HEAD of Wathe's `shouldDropOnDeath`) keeps them out of Wathe's
    death-drop loop, `UsecDeathDrops` deletes every copy a victim still carries (below), and the HEAD of
    `mixin/role/civilian/usec/PlayerEntityUsecItemMixin` cancels a dead player's `dropItem` of one (vanilla's death drop when
    KEEP_INVENTORY is off, a dead player's cursor), so it vanishes. The other strips are the terminal exits: Wathe's
    `ResetPlayer` (it clears the inventory; the strip also clears the cursor and the 2x2 crafting grid) and a
    disconnect while Wathe `isPlayerPlayingAndAlive` (Wathe turns it into an ESCAPED death after the player is saved,
    so the items are stripped before the save); a free holder keeps them across a relog. Finalize only unscopes and
    forgets grants. A strip never touches a container the player has open.
  - No guns (owner O2, 2026-10-07; `UsecGunRules`): a player whose live role is exactly USEC never picks up or receives
    a `wathe:guns` item (the AXMC is outside the tag). Server only, creative exempt (the Wathe and SparkTraits Impostor
    precedent): `mixin/role/civilian/usec/ItemEntityUsecGunMixin` cancels `ItemEntity.onPlayerCollision` at HEAD,
    `mixin/role/civilian/usec/PlayerInventoryUsecGunMixin` answers false at HEAD of both `PlayerInventory.insertStack` overloads (gives
    and offers fall back to their drop), and `ScreenHandlerUsecItemMixin` also refuses PICKUP, QUICK_MOVE, SWAP and
    PICKUP_ALL of a gun in a foreign slot. A former USEC is free again, and the death revolver is a `dropItem` for others.
    A SparkTraits Last Stand revive's `ensureRevolver` therefore drops that revolver at the USEC's feet.
  - Death (`UsecDeathDrops`, `KillPlayer.AFTER`): unless SparkTraits intercepted the death
    (`SparkTraitsApi.isLastStandDeathIntercepted`, as for the Seeker), every bound item is deleted (inventory, offhand,
    cursor, the player's own 2x2 crafting grid; never a container they have open, which may now store one), the
    component is cleared, and a USEC victim drops exactly one `WatheItems.REVOLVER` with
    `dropItem(stack, true, false)`, so normal Wathe pickup rules apply. Wathe's drop loop runs before
    `KillPlayer.AFTER`, so `PlayerEntityUsecItemMixin` records at RETURN every revolver item entity created for a USEC;
    a revolver that left the USEC in the same world tick (a carried one dropped by Wathe's loop, or Wathe's misfire
    throw) is that revolver, and no second one spawns.
  - Fire (`UsecRifleFireService`, pure rules in `UsecFireRules`): the client sends `sparkdlc:fire_usec_rifle` with its
    click-time yaw and pitch, trusted for direction only (Death Ray rule; without an aim the server rotation is used).
    Use never checks the role (`util/OffMatchUse`). `UsecFireRules.decide` re-checks, in order: the mode (a dead
    participant of an ACTIVE round is refused), the rifle in the main hand, not a spectator, not stunned, no Seeker
    session, not under Kidnapper control, not an active Wraith, no SparkTraits weapon block, the rifle cooldown, and a
    chambered round; with none, the shooter alone hears a dry click and gets `message.sparkdlc.usec.chamber_empty`.
    Every other refusal is silent and costs nothing. A shot consumes the chambered round, chambers the inserted
    magazine's top round (LIFO), and always writes the stack (`UsecRifleState.write`) and the bolt
    (`UsecCooldowns.bolt`: 2 s, 1.4 s with SparkTraits Fast Reload), even with nothing to chamber. The shot is a public
    `ServerWorld.playSound` at the eye: `item.usec_rifle.shoot` (volume 12, pitch 1 ± 0.03) or
    `item.usec_rifle.shoot_suppressed` (volume 4, pitch 1.0: the .ogg is rendered at final pitch; louder re-master
    2026-10-08, both mono). The bolt sound plays 10 ticks later, only when a round
    was chambered and nothing changed since the shot (`UsecFireRules.boltSoundDue`): the shooter is online in that world
    and not a spectator, holds that very rifle stack in the main hand with the post-shot state (an attachment action in
    between, such as UNLOAD_CHAMBER, plays its own bolt and is never doubled), and the use mode and Wathe game status are
    unchanged. Muzzle smoke always plays; a small flame flash only without the suppressor.
  - Ballistics (`UsecTracer`, pure over a `BlockProbe`; the server probe is `UsecTracerWorldProbe`): steps of at most
    one block flown along the aim. FMJ flies straight to `fmjRange` (50, or 65 with Marksman) and stops at the first
    block. AP spends 0.5% of its energy per block flown (÷ Marksman: 200 open blocks, 260 at ×1.3) and 37.5% per pierced
    block; each step bends world-down by `UsecBallistics.sinkAfter`, so an open shot matches the reticle's `apDropAt`. A
    pierced block counts once (the exit is the last face of its ray shape in the cell), and energy running out inside a
    block stops the round there. The vanilla barrier and Wathe `barrier_panel` stop every round (the light barrier has
    no collision). Block queries are COLLIDER, fluid-less `RaycastContext`s cast by the shooter (`RaycastShapeScope`
    keeps doors solid); the trace stops before any segment that touches an unloaded chunk and never loads one.
  - Match hits: nearest wins, all on one scale, the path distance along `UsecShotPath`. The player candidate is the
    nearest eligible player (`UsecShotTargets`) on `PlayerHitboxHistory.hitVolumes` grown by 0.1; the shooter,
    spectators (Rift Gate occupants included), creative players, players not playing and alive in Wathe, active Wraiths
    and Last Escape players are excluded, and Vendetta exact-pair isolation applies (the Shriek Gun's
    `vendettaAllows`; an active Vendetta is an active Wraith, so there is no bound-killer exception). Sleepers
    (revolver parity, 2026-10-09; pure rule `UsecShotBeds`, glue `UsecShotTargets.withSleeperOnBed`): a sleeper's box
    is only a 0.2 cube in the bed's head cell, so when the first block the round met is a bed (the stop block when
    nothing was pierced, FMJ always, or AP's first pierced block at its entry; never a bed reached after piercing
    another block), Wathe's own `RevolverItem.findSleepingPlayerOnBed` names the sleeper, the same eligibility
    applies, and that sleeper replaces the box pick when strictly nearer along the path. It is then an ordinary player
    hit (kill, punishment, pierce budget, replay line, cracks cut at the hit): a bed the round stopped at still cracks,
    while a bed AP hit through cracks nothing and counts as 0 pierced blocks. Sleep state is the server's current one,
    not lag-rewound like the box pick (known gap).
    Then `MagicianPuppetHits.onUsecRifleFired` ends a puppet strictly nearer than that player and every breakable device
    (`gun_shot`); else `SeekerDeviceHits.onUsecRifleFired` breaks a device strictly nearer than the player as
    `USEC_RIFLE` (AP reaches devices behind pierced walls); else the single attack, `UsecFirePunishment.killAndPunish`. The bullet
    stops at whatever it hit. Presentation shots trace blocks only (sound, particles, cracks): they never hit a player,
    device or puppet and record no replay.
  - Shield piercing (owner O3, 2026-10-07; since 2026-12-03 the attack's own pierce, the same in both damage modes):
    the round is ONE attack (`UsecFirePunishment.killAndPunish`, through `Attacks.strike`; in classic mode its kill is
    ONE `killPlayer(victim, true, shooter, wathe:gun_shot)`) that pierces the round's budget, declared on the attack:
    FMJ 2 shield layers, AP 5 (`UsecAmmoType.shieldPierce`, `UsecShieldPierce.budget`), +1 when
    `SparkTraitsApi.isHeavyArtilleryGunShot(ServerPlayerEntity, ServerPlayerEntity)` (asked before the kill, false for
    a missing player) says it is a Heavy Artillery shot. The attack core spends it layer by layer by one arithmetic
    (`attack.ProtectionDispatch`): only shield layers can be pierced, and nested kills (Bodyguard, deaths in AFTER,
    Tofana retaliation) are attacks of their own that never spend it. The strike runs inside the round's
    `UsecShieldPierce` scope (a server-thread `ThreadLocal` restored in `finally`), which holds no budget: it only
    names the round (`UsecShieldPierce.scopedAmmo`) for exactly that victim, shooter and `wathe:gun_shot`. Layers the
    round gets through, each spent: Iron Man and whiskey levels (the pinned NoellesRoles BEFORE listener
    `lambda$registerEvents$5`, re-invoked by `mixin/role/civilian/usec/NoellesUsecShieldPierceMixin` while each cancel
    spent exactly one layer and a pierce of the attack is paid, `ClassicProtection.pierceNativeLayer`, with layers read
    by `compat/noellesroles/NoellesShieldLayersCompat`; its earlier non-shield branches such as the Jester stasis and
    fake death still run first), the Guardian Angel shield, the Bell Ringer's layer and Wathe psycho armour,
    Jester-moment armour included (`mixin/role/civilian/usec/GameFunctionsUsecPsychoArmourMixin` at Wathe's armour
    read, each stripped layer recorded as `shield_blocked` with source `sparkdlc:axmc`); the layer that finds
    the budget empty takes the round whole. Barriers no pierce gets through: the Ninja's parry, the Specter's
    Otherworld shield (one layer spent) and the Two-Faced curtain, which recognise the AXMC by its scope. The
    Bodyguard vest is one layer for a victim outside the pool (owner 2026-10-07) and armour only on the pool (owner
    2026-11-30), so the AXMC spends no pierce on it there. The Democracy Shield is NOT a layer (owner 2026-10-07: the
    shield is too strong): a raised shield facing the shot blocks the AXMC before the vest, spends no budget and leaves
    the vest alone, and only its stamina cost depends on the round, read through the frozen
    `SparkRoleApi.piercingShotAmmoId`: 10 stamina points for FMJ, 25 for AP (10 ticks each, a base bar of 20;
    `BodyguardRules` owns the numbers), instead of the default 5, so an AP block breaks even a full shield. Revolvers
    and every other weapon get no round id and keep the vest and the 5-point shield. A shield that takes the round
    whole lets the Second Strike trait repeat it, as after any shield. An innocent shot the shield stops is never
    punished (the Bodyguard's `ShouldPunishGunShooter` cancel, asked before the kill as for the revolver); a vest stop
    or a pierced vest is punished like the revolver's vest stop. Every other protection (Judge, the faction veto,
    Fiend, Pig God, Last Stand, Last Escape, Depression, Tofana) answers once and is never pierced; KillPlayer.BEFORE
    fires once and AFTER at most once. Known quirk: a layer earlier in the shield order (the vest, Iron Man, whiskey)
    than a later parry is pierced and spent, then the parry still blocks. The death reason stays `wathe:gun_shot`, and
    the Ceremonial Sword path is unchanged.
  - Hit punishment (`UsecFirePunishment`, Q8 and owner O1 2026-10-07, Wathe's revolver receiver): Wathe's
    `ShouldPunishGunShooter` is asked for every player hit, before the kill, and the punishment is decided on the hit,
    whether or not the victim dies (a shield, Last Stand or Judge denial does not spare the USEC). A listener's
    custom result runs 4 ticks later for any hit. Otherwise only an innocent shot (shooter and victim both
    SparkFactionAPI civilians before the shot) by a non-creative shooter that no listener cancelled is punished, also 4
    ticks later and only while the shooter still carries a USEC rifle (inventory, offhand or cursor; Wathe: still
    carries a gun): every rifle is confiscated, mood drops to 0, `addToPreventGunPickup`, and `KILL_SHOOTER` (Wathe's
    default) also kills the USEC (`wathe:shot_innocent`) while `PREVENT_GUN_PICKUP` stops there. Loose magazines, rounds
    and the suppressor stay, and nothing re-grants the rifle. There is no backfire roll (Wathe's backfire chance
    defaults to 0). The kill is the single `UsecFirePunishment.kill` call.
  - Cracks (`UsecImpactRules`, visual only): every block pierced before the stop, plus the stop block (never an
    invisible map wall), cracks at stage 9 up to 25 blocks from the eye, then one stage less per further 25 blocks
    (minimum 2). One `sparkdlc:usec_bullet_impacts` packet goes to every player within 64 blocks of any impact, and
    the server spawns block debris at entries and exits.
  - Replay (`UsecReplay`, record id `sparkdlc:usec_rifle_fire`, match shots only): a fire line (round, blocks pierced,
    the target on a player hit) is recorded before the kill, followed by a `punished` or `confiscated` line; the lines
    name the AXMC. The death line still comes from `killPlayer`, and a device break or puppet end records its own line.
  - Deny lists: `sparkdlc:fire_usec_rifle` and `sparkdlc:usec_attachment` are on the Control Expert stun
    (`ControlExpertStunRules.BLOCKED_PAYLOADS`), Seeker session (`SeekerRemoteRules.BLOCKED_WHILE_VIEWING`) and Rift
    occupant (`RiftSessionRules.BLOCKED_WHILE_INSIDE`) lists; `sparkdlc:usec_scope` is deliberately on none. Grand
    Witch Fear blocks none of them. The stun closes gameplay screens only on the client, so the stun list is the
    server's refusal of `usec_attachment`. The AXMC is on the Apprentice Murder Sense dangerous-item list
    (`MurderSenseAbility.DANGEROUS_ITEM_IDS`, by id, since it is outside `wathe:guns`).
  - Attachments: `UsecAttachmentRules` is the pure state machine shared by server and client: the magazine swap; the
    owner's bolt rule (an action that leaves the chamber empty while the inserted magazine has rounds chambers the top
    round and reports `bolted`); single-round chambering, which always bolts; LIFO mixed loading; the player gate and
    the slot shape. `UsecAttachmentService` receives `sparkdlc:usec_attachment` (a `net/UsecAttachmentAction`, whose
    wire id is its ordinal, so actions are only appended, and two slots). Before any write it re-checks the slots (0-35,
    40) and item types; the gate (a dead participant through `util/OffMatchUse`, not alive, spectator, Control Expert
    stun, Seeker session; Fear never blocks and the role is never read); and inventory room. It writes in place with
    `UsecRifleState.write` / `UsecMagazineItem.setContents`, releases items only to shown slots
    (`UsecAttachmentRules.releaseSlot`, `UsecShopPurchase`'s order: a shown same-item stack that takes it whole, hotbar
    0-8 then 27-35 only while `LimitedInventoryRows.isSecondRowShown()`, else the first empty shown slot, else the empty
    offhand; otherwise "no room", never hidden 9-26; the screen predicts room with the same rule), plays public
    `ServerWorld#playSound` cues, and calls `UsecCooldowns.bolt` on a bolt. Chambering a round stays allowed while the
    bolt cycles, so the screen never locks 上膛 for it.
    `UsecAttachmentCursorLoading` backs `onClicked` on the magazine and the rifle: a right-click with rounds on the
    cursor loads one round into that magazine, or into the rifle's inserted magazine, or into its empty chamber when no
    magazine is inserted; a right-click on the rifle with one magazine on the cursor (owner, 2026-10-24) is the screen's
    magazine swap with the cursor as the magazine's slot: the inserted magazine, if any, is rewritten onto the cursor
    stack, otherwise the cursor empties, and the bolt rule applies (magazine cue, bolt cooldown on the server). Every
    side that resolves the click claims it, so it never swaps, and exactly one side writes
    (`UsecAttachmentCursorLoading.writer`): the server for every click it resolves (survival, adventure, and any
    container click, a creative player's included; the client only claims the click, the shotgun's `onClicked` pattern),
    and the client only
    for a creative player's click in the vanilla creative inventory screen (owner, 2026-10-07). That screen resolves
    slot clicks on the client (`PlayerScreenHandler.onSlotClick` on its inventory tab, its own handler for the other
    tabs' hotbar row) and syncs whole stacks with creative packets, so the server never sees the click; the client
    applies the same pure rule, plays the cues locally, writes no bolt cooldown, and the creative stack sync carries
    the result. `UsecAttachmentClient.register` installs that screen probe
    (`UsecAttachmentCursorLoading.installCreativeScreenProbe`); a dedicated server keeps the default "never".
  - Scope (`UsecScopeService`): the only writer of `UsecPlayerComponent.scoped`. The `sparkdlc:usec_scope` receiver
    stores true for any holder who may use the rifle (owner, 2026-11-05: the role is never read; `OffMatchUse.mode` not
    REFUSED, so off-match holders qualify and dead participants do not), alive, non-spectator, non-Wraith, using the
    rifle in the main hand, and a per-tick sweep clears anyone who stops qualifying. The receiver only stores the
    flag; that sweep is also the single place it is synced (`UsecPlayerComponent.flushScoped`, at most once per player
    per tick and only when it differs from the value last sent, 2026-11 review pass), so a flood of toggles is not
    multiplied into broadcasts and the glint follows at most one tick later. The glint and the scope-in sound
    follow the flag for every holder; only the instinct cloak also checks the target's role. The payload is harmless
    and on no deny-list. When the flag turns on, a subtle `item.usec_rifle.scope` plays through the public
    `ServerWorld#playSound` at the shooter's eye
    (owner, 2026-10-07): a fixed `SCOPE_SOUND_RANGE` (8-block) broadcast at volume 0.8, so the shooter and nearby
    players hear it and the Blind perceives it as an ordinary sound; at most once per `SCOPE_SOUND_MIN_INTERVAL_TICKS`
    per player, and scoping out is silent.
  - Cross-mod seams: `SeekerDeviceHits.onUsecRifleFired` first asks the Partygoer and the drone entries, so Bomber
    drones absorb the shot like a device, and mirrors `sparkdlc:fire_usec_rifle` and `sparkdlc:usec_attachment` in
    its Taotie daze list. SparkTraits excludes USEC from Niko by role id (`PoliceRoleCategory.canReceiveNikoTrait`).
    Heavy Artillery's repeat (the attack core's `sparkdlc:heavy_artillery`) is asked only about a Wathe gun shot
    struck through `VigilanteVeteranTraitService.strikeGunShot`; the AXMC instead asks the public
    `SparkTraitsApi.isHeavyArtilleryGunShot` facade for one extra shield layer (O3, see shield piercing). SparkAssist
    owns the guidebook page.
- `role/civilian/knight/`: the Knight (`sparkdlc:knight`, 骑士), a police variant. The owner spec and the
  2026-10-30 review answers are the source of truth; every number lives in `KnightRules` and `duel/KnightDuelRules`.
  - Registration: a SparkFactionAPI civilian role (Wathe-native civilian, REAL mood, 10 s `maxSprintTime`, no
    appearance condition) registered right before the Insider and right after USEC in the assassin-guess order. It is
    drawn only through the shared Vigilante slots (`PoliceSlotAssignmentService.VARIANT_IDS`); `PoliceRoles.register`
    gives it the SparkTraits police traits and the free SparkStrength tablet. It is not a witch-skill role and never
    renders in the `gui.sparkdlc.skills` panel.
  - Loadout and economy: `KnightFeatureService` grants a revolver, a spent derringer and the cross sword at
    `ON_FINISH_INITIALIZE`; `KnightEconomyService` starts it at 0 coins, pays +50 per task and always shows money.
  - "Good" for every Knight rule is `KnightRules.isGoodForKnight`: SparkFactionAPI effective faction CIVILIAN (Impostor
    out, Conscience in). Neutrals are not good (owner, 2026-10-30).
  - Kills (`KnightKillService`): a kill pays nothing (PR #21 removed the old +100 for a non-good victim; tasks are
    the Knight's only income); pushing a good player off the train kills the Knight
    with Wathe's own `shot_innocent` ("小脑" in zh_cn, non-forced; PR #176 moved it off `sparkdlc:cerebellum`, which
    nothing produces now, so shields that spare Wathe's penalty death no longer block it).
    `mixin/role/civilian/knight/KnightPoliceGunMixin` OR-wraps Wathe's four gun `isRole` reads (Vigilante parity) and charges -1.0 mood
    only for a derringer shot that kills a good player; `mixin/role/civilian/knight/KnightDerringerCooldownMixin` pins the Knight's derringer cooldown to 20 ticks;
    `mixin/role/civilian/knight/KnightDerringerReloadMixin` stops Wathe's kill reload of every derringer when a Knight kills a good
    player with any weapon.
  - Duel (`duel/`): `KnightDuelWorldComponent` (`sparkdlc:knight_duel`, world, auto-synced to every client, appended
    last in `fabric.mod.json`) is the single duel state; clients read nothing else. `KnightDuelService` validates the
    C2S `sparkdlc:knight_duel_target` (Fear, stun and skill blocks refuse it; the cost is charged only when a duel
    starts). A good pick force-kills the Knight with `sparkdlc:duel_suicide` (自裁); a third-party kill of a duelist
    just ends the duel and kills neither the other duelist (owner 2026-10-31) nor anyone else, except the interference
    rules below; while the duel is active, a non-duelist player who
    kills a duelist with a reason in `KnightDuelInterference#HUMAN_LETHAL_REASONS` is force-killed with
    `sparkdlc:duel_interference` (破坏决斗规则). That set is Wathe weapon damage (knife, gun, bat, grenade, poison,
    generic), every player-caused SparkWitch reason (ceremonial blade, mighty force, death ray, ninja knife/shuriken,
    bell toll, time stolen, swordfish, potion shell/backblast, fiend devoured, crimson skull, 狮身豪 fist), the
    SparkStrength kills (`tomahawk`, `partygoer_eaten`, `partygoer_kicked`), and the NoellesRoles attacks reachable in
    this pack (`bomb`, `throwing_axe`, `demon_hunter_shot`, `assassinated`). Self
    penalties, duel-rule deaths and environment reasons stay out; ordinary non-lethal hits never trigger it, and the
    victim's damage still resolves (`KnightDuelInterference` + the `killPlayer` HEAD mixin). Since 2026-12-03 (owner
    ruling 3) the interference is the never-voiding immunity `sparkdlc:knight_duel_interference` of the attack core,
    asked in both damage modes before any shield: a third party's attack on a duelist with such a reason (on the pool
    any hit, lethal or not) punishes its attacker even when a shield then stops it, and a duelist's bleed-out from a
    third party's wound counts as that weapon's kill (`DeathCause`, judged at the kill call's HEAD); the 120 s
    timeout force-kills both with `duel_failed`; a disconnect or round end just ends it. `duel_suicide`, `duel_failed` and `duel_interference`
    are SparkTraits terminal death reasons. Prophecy groups the three duel reasons, Wathe's `shot_innocent` and the
    legacy `sparkdlc:cerebellum` (kept for older records) as PENALTY.
    When that interferer is good for the Knight and kills his target, the Knight also dies, with
    `sparkdlc:duel_target_stolen` (决斗目标被夺; handled like `duel_interference`: forced, trait-terminal, PENALTY).
  - Seal (`duel/KnightDuelSeal`): every carried non-whitelisted item of BOTH duelists (the Knight's revolver included;
    knife, derringer, cross sword, the SparkStrength tablet, letters, keys, lockpick, crowbar, cocktails and master keys
    are whitelisted) is raised through SparkFactionAPI `ForcedCooldowns` every 10 ticks. Guards cover paths that skip
    the cooldown check: UseItem, UseEntity, main-hand Attack, and UseBlock only on Wathe `FoodPlatterBlock` /
    `TrimmedBedBlock` (doors and buttons stay usable). Payload weapons (`KnightDuelSkillLock.SEALED_WEAPON_PAYLOADS`:
    Death Ray, crimson skull, launcher, AXMC, M32A1, Demon Hunter, Serial Killer and Savior pistols, Vendetta knife,
    Swordfish, drone fire) are dropped for duelists; `wathe:gunshoot`, `wathe:knifestab` and `sparkdlc:cross_sword_stab` never are.
    At the end only sealed items are written back to their pre-duel remaining time (a longer cooldown someone else
    raised during the duel is kept), never through `ItemCooldownManager.remove`.
  - Knives (`duel/KnightDuelKnives`): a target with no knife in reach gets one marked with the `sparkdlc:duel_knife`
    data component; only that marked knife is limited to stabbing the Knight (`mixin/knight/KnightDuelKnife*Mixin`), own
    knives are never limited. The UI lock leaves only the hotbar and off hand reachable, so the issued knife always goes
    into the hotbar, and the target's own knife and the Knight's cross sword are swapped down from an upper row at the
    start. The target's knife cooldown is cleared at the start; marked knives are confiscated everywhere (inventories,
    cursor, open containers, item entities) at the end.
  - Cross sword (`CrossSwordItem`, `CrossSwordStabService`, `CrossSwordRules`): 11-tick hold (the same strict
    threshold as Wathe's knife), the client picks its target (`client/role/civilian/knight/CrossSwordClientStab.aimedDuelOpponent`: a
    3-block ray that considers only the other duelist of the duel the holder is in; null for a holder who is no
    duelist) and sends `sparkdlc:cross_sword_stab`; the server matches it to the release and checks the living holder,
    the main-hand sword, the duel, the living target and 3 blocks. It works only between the two duelists of a duel
    (owner 2026-12-02, "只在双方决斗有效"; see "Any-holder items"): the stab, and in health mode the plain click as a
    hit, land only as a duel blow (`CrossSwordStabService.isDuelBlow`: attacker and victim are the two duelists of the
    active duel, either direction), which reads the duel and never a role or a seat, so a duel target who holds a
    sword stabs the Knight with it. A duel blow has no cooldown, no trait lock and no parry. Any other blow harms
    nobody and costs nothing: the stab is refused (a third player's at anyone, a duelist's at a third party), and the
    left click (`CrossSwordStabService.mayPunch`, the sword's `AllowPlayerPunching` answer on both sides) is the
    knife's shove where the body pool does not cover the victim (health mode off) and is refused where it does. In
    health mode any living holder may still raise the stance; outside a duel blow its press finds no target and is a
    pure miss. Nothing writes a cooldown on the sword. The crosshair
    mixin (`CrossSwordWatheCrosshairMixin`) runs the cross sword through Wathe's own knife
    branch as soon as the other duelist is in that 3-block reach (no hold gate) and forces the
    shared knife-cooldown read off, so it draws the same knife target reticle as the vanilla knife. It is exempt from
    SparkFactionAPI forced raises. Three gray tooltip lines (`item.sparkdlc.cross_sword.tooltip.line1..3`). It is
    kept out of every creative tab (`SparkDlcItemGroups.creativeHiddenItems`, 2026-11-02); the Knight loadout and
    `/give` still hand it out.
  - Duelists: Speed II and glowing colour teams for the Knight (aqua) and the target (red).
    `KnightDuelBodyCollision` with `mixin/role/civilian/knight/KnightDuelEntityCollisionMixin` (priority 1100, outside Wathe's
    `collidesWith` wrap) and `KnightDuelLivingEntityCollisionMixin` lets duelists pass through every player both ways
    from the synced duel state. Both also receive a hidden NoellesRoles `noellesroles:no_collision` effect (no
    icon/particles) for the duel duration, which adds non-player entities and pushing through SparkFactionAPI's
    entity-collision exemption; that effect alone is one-sided, because other clients may not know it.
    `mixin/role/civilian/knight/KnightDuelDoorPassingMixin` clears the collision shape of Wathe `DoorPartBlock` and vanilla `DoorBlock`
    doors (never trapdoors or gates, like the Glimmerfish, since a living player would fall through a closed floor
    trapdoor) for a duelist's own movement only; rays inside `RaycastShapeScope` still stop at the door, and other block
    shapes are untouched.
    `KnightDuelSkillLock` with `mixin/role/civilian/knight/KnightDuelSkillPayloadGuardMixin` drops the shared-ability-key (G) skill
    payloads of both duelists on the server; key-N skills and weapons stay allowed.
  - Client (`client/role/civilian/knight/`): no own key binding; the Knight branch of the shared ability dispatch in
    `SparkDLCClient` opens `KnightDuelScreen`, and `KnightDuelClient` draws the HUD and stops the duel track on
    `sparkdlc:knight_duel_stop_sound`. The server sends `sparkdlc:knight_duel_ui_lock` to both duelists at duel
    start; `KnightDuelUiLock` closes an open `InventoryScreen`/Wathe `LimitedInventoryScreen` (the latter carries the
    shop and the `gui.sparkdlc.skills` panel) through `closeHandledScreen`, so the server returns a cursor stack to the
    inventory, and `client/mixin/role/civilian/knight/KnightDuelInventoryLockMixin` cancels every `MinecraftClient.setScreen` of those
    screens while the synced duel state marks the local player as a duelist, so E is unavailable until the duel ends.
    The lock is client presentation, not a server check, and needs no unlock packet. Guide page:
    `guidebook/roles/sparkdlc/knight.json` (no plate yet).
- `role/civilian/savior/`: the Savior (`sparkdlc:savior`, 救世主, color `0x18EADE`), contributed in PR #200 by
  ray7245 and fixed in review (2026-11-09); every number lives in `SaviorRules`.
  - Registration: a SparkFactionAPI civilian role (Wathe-native civilian, REAL mood, 10 s `maxSprintTime`, no
    appearance condition) drawn only through the shared Vigilante slots (`PoliceSlotAssignmentService.VARIANT_IDS`,
    last); `PoliceRoles.register` gives it the SparkTraits police traits and the free SparkStrength tablet. It closes
    the police block of the assassin-guess order (after the Knight), but `client/mixin/role/civilian/savior/AssassinSaviorGuessMixin` hides
    it from the NoellesRoles Assassin panel and `mixin/role/civilian/savior/NoellesAssassinSaviorGuessMixin` drops a guess that names
    the Savior on a real Savior before `canGuess` is spent. It is not a witch-skill role and never renders in the
    `gui.sparkdlc.skills` panel.
  - Loadout (`SaviorLoadoutService`): one grant per player per round, at `ON_FINISH_INITIALIZE` in the after-default
    phase `savior_finish_initialize` or on a `RoleAssigned` to the Savior in an ACTIVE round (admin change,
    Schrödinger's Cat via `SchrodingersCatLoadouts`). Hotbar: Wathe key 0, letter 1, SparkStrength tablet 2, pistol 3,
    lightsaber 4; a Wathe revolver is planted in the hidden main row (slot 9) for Wathe's death drop and the
    innocent-kill punishment. Opening cooldowns: pistol 60 s, lightsaber 45 s. Every kit item is placed with
    `setStack`, and `addToPreventGunPickup` is set for the round. Any holder may use the weapons (owner 2026-11-09,
    the AXMC precedent), and they vanish with whoever holds them on a terminal death (not one SparkTraits intercepts)
    and on a live-round disconnect, so a corpse never hands them on; Wathe still drops the hidden revolver. A role
    change away strips nothing.
  - Weapons (`SaviorPistolService`, `SaviorLightsaberCombatService`): while a game runs they work for any living
    holder (`SaviorRules.mayUseWeapons`). The pistol (`sparkdlc:savior_pistol_shoot`) copies Wathe's
    revolver receiver (client pick through `RevolverItem.getGunTarget` + `SparkRoleApi.preferNearerGunWorldTarget`,
    65-block server tolerance, 10 s after every shot) with the USEC shooter gates (SparkTraits weapon action, stun,
    Seeker lock, Kidnapper control, Wraith, Dominator hand-shot refusal) and an SFA `canAffectPlayer` pre-veto for
    both `wathe:gun` and its death reason; crows resolve through `BlackRavenCrowHits.onGunTargetLookup`, puppets and
    Seeker devices through their `onAddonGunShot`, Partygoers through `PartygoerWeaponTarget`. SparkTraits
    Niko covers the pistol like the revolver, without the burst (owner 2026-11-09): a sneaking Niko holder of another
    police role picks at 300 blocks on the client (`RevolverItem.getGunTarget`), so the player-target tolerance comes
    from `SparkTraitsApi.getServerGunTargetRange` (widen-only: the base 65, or 300 for a sneaking Niko holder),
    and SparkTraits pins that shot's cooldown to 60 s through the vanilla
    write. Crows, puppets, devices and Partygoers keep the 65-block cap. The Savior role itself never has Niko.
    The lightsaber
    kills from an `AttackEntityCallback` on a full charge (bat attributes), behind SparkTraits `blocksWeaponAction` /
    `shouldCancelMeleeAttack`, the Vendetta target rule and the SFA veto, and costs 30 s only after a kill (or a
    puppet/Partygoer hit). A strike that passed every gate spawns one vanilla `flash` particle (PR #230) at the body
    centre of the entity the blade struck: the raw callback target, so a Raven Form crow flashes at the crow, not at
    its owner's body (Fabric's server callback has no hit result). The player branch flashes before the kill settles,
    so a blocked or feigned kill looks the same; the puppet/Partygoer branches flash only after their kill succeeded.
    The pistol shot file `item/savior_pistol_shoot.ogg` is stereo like Wathe's `revolver_shoot.ogg`, so at the copied
    volume 5.0 it is non-positional (no direction, no falloff inside the 80-block packet range); only the Hunter
    shotgun spatializes a stereo shot (`DoubleBarrelShotAudio`). Kills use the SparkWitch-terminal reasons
    `sparkdlc:savior_pistol_kill` (Prophecy GUNSHOT) and `sparkdlc:lightsaber_kill` (BLADE,
    `SaviorRules.isTerminalKill`), each hit one attack through `Attacks.strike` that pierces
    `SaviorRules.SHIELD_LAYERS_PIERCED` (9) shield layers in both damage modes, with one ordinary kill call (until
    2026-12-03 `SaviorRules.settleKill` retried `killPlayer` up to 10 times, each retry able to spend one layer).
    They are deliberately NOT registered SparkTraits-terminal (owner 2026-11-16: a Last Escape killer
    died to one pistol shot), so Last Escape (trigger and escape phase), Last Stand, Depression and Stands Firm answer
    them like a Wathe gun or bat. They pierce psycho armour, the Saint and NoellesRoles Iron Man / whiskey / Jester
    mixins let them through (the swallowed no-body rule still applies; the Jester stasis too on the pool since
    2026-12-03, `JesterMomentService.answerStasis`, as classic skips that listener for them), and
    the Charon never pardons them and the Hiro Return never cancels them (both OR `SaviorRules.isTerminalKill`). Both are Knight-duel interference reasons; the Fiend's D5 hit reward counts the
    pistol as GUN and the lightsaber as BAT; the Rys-T may deflect the pistol (ranged set; one shot is one attack and
    one roll).
  - Innocent kill (SparkFactionAPI effective faction CIVILIAN, the Knight/Recruit rule): Wathe's policy 4 ticks later,
    only while the shooter is still alive in the round: the used weapon is taken; a killer-feature shooter loses only
    that; otherwise a Savior's hidden revolver moves into the selected hotbar slot (`SaviorRules.swapInRevolver`, owner
    2026-11-16, PR #234: nothing drops and no revolver is created; a stack still in the hand goes to the first free
    reachable slot, hotbar then 27–35, and takes the revolver's old slot only when none is free; the revolver inherits
    the cooldown still running on the confiscated weapon through `SaviorCooldowns.carryOver`), mood 0, gun pickup
    blocked, `KILL_SHOOTER` kills a good shooter with `shot_innocent`; the pistol also rolls Wathe's backfire for a
    good shooter. The punished Savior goes on with that plain Wathe revolver. The gun-pickup rules (`SaviorGunPickupRules` + three mixins) veto only foreign guns (Wathe `guns`, Hunter
    shotgun, AXMC, Shriek Gun, M1903A4) and refuse server-side every click, swap or pick-from-inventory that would move the
    hidden revolver out of rows 9–26. Only the punishment moves it; once in the hotbar it is an ordinary item, and
    `SaviorGunPickupRules.blocksInsert` lets it back into the inventory (cursor stack on screen close or disconnect)
    while the Savior carries no other revolver. Ground pickup of any gun stays refused. Wathe fires that revolver
    under its native Vigilante rule (10 s, no −0.35 mood per gun kill) through `mixin/role/civilian/savior/SaviorPoliceGunMixin`
    (`SaviorRules.countsAsNativeVigilanteForGun`; owner 2026-11-16: police roles keep 10 s, everyone else 15 s), an
    additive OR-wrap like the other police wrappers.
  - Domain (G, `use_savior_skill`, `SaviorDomainService`): ACTIVE round, living, not spectating or swallowed, not
    SparkTraits skill-blocked, not Feared; 10 s around the Savior, 15 blocks: night vision and blindness removal for
    everyone inside, Slowness I for everyone but the Savior; 60 s opening and post-use cooldown in
    `SaviorPlayerComponent` (`sparkdlc:savior`, owner-synced, `NEVER_COPY`, appended after the Specter's in the CCA
    list; only the Medium's and the Charon's follow) and the forced-cooldown store `sparkdlc:savior_domain`.
    `client/role/civilian/savior/SaviorDomainClient` outlines domain members
    without the instinct key at priority 95 (below `skip()`), skipping players an ordinary viewer cannot see.
  - Passives: `SaviorSanityService` pins mood at full; `SaviorBlackoutService` gives night vision instead of the
    blackout blindness (Veteran parity); when a player inside the Savior's 64-block, 120° view is killed by another
    player (intercepted deaths and the Savior's own kills excluded), `SaviorObservationService` takes half of each
    weapon's own effective cooldown length off its own remaining cooldown (never a forced remainder,
    `SaviorCooldowns`). The view is sampled once per kill attempt (owner 2026-11), not every tick:
    `mixin/role/civilian/savior/GameFunctionsSaviorObservationMixin` wraps Wathe's five-argument `killPlayer`
    (`@WrapMethod` with `finally`, like the Judge's and SparkFactionAPI's kill snapshot), so the sample is taken while
    the victim's pre-kill state is intact, read by `KillPlayer.AFTER`, and dropped when the attempt returns. The
    filters are the old snapshot's: a victim that already was a spectator or Wathe-dead (a Hiro feign's delayed
    death, a swallowed player) is seen by nobody. A vanilla death outside `killPlayer` is sampled on the spot.
  - Payload lists: `use_savior_skill` is on the stun (and so the crow body), Fear, Seeker, Rift and Knight G
    lists; `savior_pistol_shoot` on stun, Seeker, Rift, the Knight seal and the Vendetta guard, not Fear; the
    lightsaber swing/ignite sound intents are deliberately on none (`SaviorPayloadClassificationTest`).
  - Client: `client/role/civilian/savior/` (pistol shot, muzzle tracker, lightsaber draw/ignite/hum animation, third-person poses,
    crosshair) and the optional LambDynamicLights light (`SaviorDynamicLightsInitializer`, compile-only from
    `maven.gegy.dev`, entrypoints `lambdynlights:initializer` and `dynamiclights`, never bundled). The G line owns
    the bottom-right corner in `SaintHudLayoutRules` and hides with F1.
  - Open (owner calls): SparkStrength Bodyguard shield and taotie daze / SFA safe-time lists do not know the Savior
    ids yet; the Fiend hit reward (`FiendRules`) and the Rys-T ricochet (`BearRicochetRules.RANGED_REASONS`, pistol
    only: the lightsaber is melee) do recognise the custom reasons, other rules keyed on `wathe:gun_shot` /
    `wathe:bat_hit` still ignore them (SparkTraits PR #76 makes Heavy Artillery count
    `sparkdlc:savior_pistol_kill`); Niko's burst never
    fires the pistol; a punished Savior keeps the other weapon and G; the domain strips every
    blindness source. Guide page: `guidebook/roles/sparkdlc/savior.json` (no plate yet).
- `role/civilian/magicapprentice/`: the Magic Apprentice (`sparkdlc:magic_apprentice`, 魔法学徒, color `0x3E8FD2`,
  StarRailExpress's own; a crossover role keeps its StarRailExpress colour, owner 2026-12-08, though it is ΔE00 2.6
  from the Vigilante; it was `0x305DA2` before that), owner 2026-12-08: a crossover role adapted from
  StarRailExpress's special vigilante (`THIRD_PARTY_NOTICES.md`, "StarRailExpress Magic Apprentice"), with the owner's
  adjusted numbers. Every role number lives in `MagicApprenticeRules`, every wand number in
  `item/apprenticewand/ApprenticeWandRules`.
  - Registration: the Savior's civilian police profile, registered right after the Savior and before the Stowaway, no
    appearance condition (drawn only through `PoliceSlotAssignmentService.VARIANT_IDS`), `PoliceRoles` right after the
    Savior, assassin-guess order right after the Savior; not a witch-skill role. `PoliceRoleCategory` keeps it out of
    the four gun police traits (Marksman, Fast Reload, Heavy Artillery, Niko): the kit has no gun.
  - `MagicApprenticeFeatureService` is the one hub line in `RoleEvents`: it assigns the role to
    `command/settings/RoleListCategories.CROSSOVER_STARRAIL` (owner: listed under 【联动-残月】, never in the civilian
    section; `GameSettingsCommandRules.roleListSections` appends one toggleable section per category after the faction
    sections and before the special section, and the category registry names no role), then registers the loadout,
    economy and shop services.
  - Loadout (`MagicApprenticeLoadoutService`): one Apprentice Wand at `ON_FINISH_INITIALIZE` (own after-default phase
    `magic_apprentice_finish_initialize`) and on a `RoleAssigned` to the role in an ACTIVE round (admin change,
    Schrödinger's Cat drawing the police slot); only when the player carries no wand, never a strip.
  - Economy (`MagicApprenticeEconomyService`, the USEC model, owner "保留金币"): coins visible while alive, start 0,
    +50 per task (not for the Impostor trait), +5 every 200 ticks through `RolePassiveIncome`, no cap.
  - Shop (`MagicApprenticeShopService` / `MagicApprenticeShopRules`): five rows that sell no item but unlock a spell on
    a wand the buyer carries (the main-hand wand, else the first one), priced in coins at StarRailExpress's prices
    (Frostball 50, Poison 150, Knockback 150, Fire field 250, Ice field 150; owner "金币买，残月价"), trait rows and the
    Charisma discount kept. No wand, or the spell already on it: `onBuy` refuses and nothing is charged; a deny-only
    `ShopPurchase.BEFORE` gives the reason.
  - The wand (`item/apprenticewand/`): state on the stack (`ApprenticeWandState`, component `sparkdlc:apprentice_wand`:
    mana 0..100 starting full, unlocked mask with the Fireball always set, selection; `WandSpell` ordinals are a saved
    contract). Hold 0.3 s and release to cast (`ApprenticeWandCasting`); only a cast that happens spends mana and sets
    the 12 s vanilla item cooldown. Ray spells (Fireball 20 blocks, Frostball 40, Poison 20 through walls) pick the first
    eligible player on lag-compensated hitboxes with the M1903A4's eligibility and cost mana even on a miss; the
    Fireball is an `outright()` attack (`sparkdlc:apprentice_fireball`), Frostball and Poison apply effects /
    Wathe poison (source `sparkdlc:apprentice_poison`) with the caster as source. The Knockback gust pushes every
    eligible player in clear sight in a 15-block cone about 4 blocks (recorded with `FirePokerFallAttributionService`)
    and costs nothing when nobody is in it. Fields (`ApprenticeWandFields`, 12 blocks, radius 2, 5 s; centred on the
    first player on the ray, else the block surface; nothing in reach costs nothing) affect every living participant but
    the caster: the fire field sets visible, harmless fire through `PotionShellBurn` and kills after 100 ticks inside
    with an `outright()` attack (`sparkdlc:apprentice_fire_field`, killer credited only while the caster is alive in the
    round); the ice field refreshes Slowness III. +15 mana every 30 s of world time while a living participant carries
    it. The spell switch is the shared ability key (G) with a wand in the main hand, for any holder: the client predicts
    `cycle()` and sends `sparkdlc:apprentice_wand_switch`; a refused switch re-sends the slots. On a holder's death (Last
    Stand interceptions excepted) or live-round disconnect, every wand becomes one dropped Wathe revolver
    (`ApprenticeWandService`). Replay: `ApprenticeWandReplay` item-use lines.
  - Client: `client/item/apprenticewand/` (bottom-right HUD of the held wand: spell, mana bar, switch hint; hidden
    with F1; the wand's 12 s item cooldown is on its hotbar slot only since 2026-12-09, see "Corner HUD"), the
    `ChargeItems` ring.
  - Open (owner calls): the Fireball and the fire field kill `outright()` in health mode until they get pool damage; the
    spells do not join the other ray hooks (Black Raven crows, Magician puppets, Seeker / Partygoer / drone devices,
    the Reality Anchor, the BEAR smoke carve); the two death reasons are not in the Knight's `HUMAN_LETHAL_REASONS` or
    BEAR's `RANGED_REASONS`. Guide page: `guidebook/roles/sparkdlc/magic_apprentice.json` (no plate).
- `role/civilian/maidsakuya/`: the Maid Sakuya (`sparkdlc:maid_sakuya`, 女仆长咲夜, color `0xA4ADC1`, StarRailExpress's
  own; a crossover role keeps its StarRailExpress colour, owner 2026-12-08, though it is ΔE00 6.2 from the NoellesRoles
  Demon Hunter and 8.2 from the Blind), owner 2026-12-08: a crossover role adapted from
  StarRailExpress's 十六夜咲夜 (`THIRD_PARTY_NOTICES.md`, "StarRailExpress Maid Sakuya"), with the owner's prices. Every
  role number and every pure decision of its services lives in `MaidSakuyaRules`.
  - Registration: a civilian police profile (REAL mood, twice the civilian sprint = 20 s, `canSeeTime(true)`, no
    appearance condition), registered right after the Magic Apprentice and before the Stowaway; drawn only through
    `PoliceSlotAssignmentService.VARIANT_IDS`; `PoliceRoles` and the assassin-guess order right after the Magic
    Apprentice; not a witch-skill role. Unlike the Apprentice she carries a revolver, so `PoliceRoleCategory` keeps her
    in all four gun police traits (Marksman, Fast Reload, Heavy Artillery, Niko).
  - `MaidSakuyaFeatureService` is the one hub line in `RoleEvents` (right after the Magic Apprentice's): it assigns the
    role to `RoleListCategories.CROSSOVER_STARRAIL` (【联动-残月】, after the Apprentice), then registers the loadout,
    economy, shop and time-stop services.
  - Loadout (`MaidSakuyaLoadoutService`): one Wathe revolver at `ON_FINISH_INITIALIZE` (own after-default phase
    `maid_sakuya_finish_initialize`) and on a `RoleAssigned` to the role in an ACTIVE round; only when she carries no
    revolver, never a strip.
  - Economy (`MaidSakuyaEconomyService`, the Apprentice's model): coins visible while alive, start 100 (StarRailExpress),
    +50 per task (not for the Impostor trait), +5 every 200 ticks through `RolePassiveIncome`, no cap.
  - Shop (`MaidSakuyaShopService`): the Throwing Knife (`sparkdlc:throwing_knife`, 150) then 十四夜 (`sparkdlc:shisiye`,
    250), owner "飞刀 价格下调为150 十四夜价格下调为250" (StarRailExpress: 325 and 440); real items with Wathe's
    default buy, no stock limit, trait rows and the Charisma discount kept. Shop ids
    `sparkdlc_maid_sakuya_throwing_knife`, `sparkdlc_maid_sakuya_shisiye`. The items are items of no role.
  - Time stop 符卡：幻世「The World」 (`MaidSakuyaTimeStopService`, the Discoverer's Night Vision pattern): the empty C2S
    `sparkdlc:use_maid_sakuya_time_stop` (classified like `discoverer_night_vision` in
    `config/payload-policy/actions.tsv`) is gated by `MaidSakuyaRules.timeStopVerdict` (real role, ACTIVE round,
    playing, alive and not a spectator, not swallowed, not Control Expert stunned, not role-skill blocked; then the
    cooldown with a hint; Fear last), then asks the core `TimeStops.start(player, 100, title)` with the gold bold
    title `title.sparkdlc.maid_sakuya.timestopper`. Only a time stop that started spends the 240 s cooldown; a refused
    start (one already running) says so and costs nothing. No opening cooldown (StarRailExpress sets none; the safe
    time drops the payload). `MaidSakuyaComponent` (`sparkdlc:maid_sakuya_player`, `NEVER_COPY`, appended last in the
    CCA list) keeps the absolute ready tick synced to the owner; `RoleAssigned` and `ResetPlayer` clear it; the
    forced-cooldown store `sparkdlc:maid_sakuya_time_stop` (store 38) only raises it.
  - Mover rule: at start-up `TimeStops.registerMoverRule` admits every Maid Sakuya (raw role) in any time stop.
  - Kill penalty ("当你在时停时击杀他人后，你也会进入时停状态", owner confirmed 2026-12-08: "对，就这样"): a `KillPlayer.AFTER`
    listener resolves `DeathCause.of(victim, reason).attacker()`; when that is a Maid Sakuya other than the victim
    (`MaidSakuyaRules.killCanCostMovement`, checked before the core is asked anything) and a time stop runs, it calls
    `TimeStops.revokeMovement` on her. A knife thrown during a stop lands after it, so that kill costs nothing.
  - Client (`client/role/civilian/maidsakuya/`): `SparkDLCClient`'s G-key branch right after the Savior's sends the
    request; `MaidSakuyaTimeStopHud` draws the owner-only bottom-right ready / cooldown line with the Discoverer line's
    gates and layout. Guide page: `guidebook/roles/sparkdlc/maid_sakuya.json` (no plate).
  - Open (owner calls): no replay line of its own for the time stop (the core's);
    StarRailExpress sold its own knife model variant (custom model data 1) in her shop, SparkDLC sells the plain item.
- `role/civilian/recruit/`: the Recruit (`sparkdlc:recruit`, 新兵, color `0x608A30`), contributed in PR #176; the
  PR description is the spec, every number lives in `RecruitRules`.
  - Registration: a SparkFactionAPI civilian role (Wathe-native civilian, REAL mood, 10 s `maxSprintTime`, no
    appearance condition) registered before the Athlete, the Discoverer, Noa, the Ragpicker and the Insider, and in
    the civilian block of the assassin-guess order (between the Perfumer and the Athlete). Wathe's civilian pass draws
    it like the Fisher and the Blind; it is not a police variant
    (`PoliceRoles`, `PoliceSlotAssignmentService.VARIANT_IDS`) and never takes a cop slot. It has no coins, shop or
    economy service, owns no witch skill (not in `isRegisteredSkillRole`) and never renders in the
    `gui.sparkdlc.skills` panel.
  - State: `RecruitPlayerComponent` (`sparkdlc:recruit`, `NEVER_COPY`, appended last in the CCA list) keeps the task
    count and the knife-granted flag (synced to the owner only) and the server-only "ground gun used" flag; NBT keeps
    all three across a relog, and `RoleAssigned` and Wathe's `ResetPlayer` clear them.
  - Knife (`RecruitRuntime`): the first completed task grants Wathe's knife into the hotbar (a full hotbar swaps it
    into the selected slot; the displaced item goes to a free slot, an empty off hand or the floor, never deleted) and
    records the global replay event `sparkdlc:recruit_knife_granted`. Until then
    `client/role/civilian/recruit/RecruitClientPresentation` draws the role-owned bottom-right line `n/1`.
  - Kills (`KillPlayer.AFTER`): every `wathe:knife` kill costs 0.35 mood (35 sanity); a knife kill of a good player
    (SparkFactionAPI effective faction CIVILIAN: Impostor out, Conscience in, neutrals not good) or a train-fall kill
    of one credited to the Recruit kills it with Wathe's `shot_innocent` (non-forced). An active SparkTraits Impostor
    trait (`SparkTraitsApi`, public facade only, fails closed to "not Impostor") lifts both.
    Revolver kills cost no mood (`mixin/role/civilian/recruit/RecruitGunSanityMixin`, role spec PR #176), but the Recruit is not a
    police role, so its revolver stays on Wathe's 15 s passenger cooldown (owner 2026-11-16); Wathe's own
    innocent-shot punishment still applies.
  - Ground guns: Wathe's own `ItemEntityMixin` decides the first pickup (an innocent with no gun, not its own throw,
    no misfire ban; the SparkTraits Impostor refusal stays). `mixin/role/civilian/recruit/ItemEntityRecruitGunMixin` marks the
    round's one pickup at vanilla's `sendPickup` (reached only after a successful insert) and vetoes any later
    `wathe:guns` pickup at HEAD; guns from a shop or a command are not pickups.
  - Open (owner calls, unchanged by review): the push-off penalty applies with or without the knife (Knight
    precedent); a Last Stand victim who revives still costs sanity or the Recruit's life; the Black Raven disguise
    pool has no Recruit entry yet. Guide page: `guidebook/roles/sparkdlc/recruit.json` (no plate yet).
- `role/civilian/athlete/`: the Athlete (`sparkdlc:athlete`, 运动员, color `0x6FD08C`), contributed in PR #191 and
  reworked in review (owner answers 2026-11-03); every gameplay number lives in `AthleteRules`.
  - Registration: a SparkFactionAPI civilian role (Wathe-native civilian, REAL mood, `maxSprintTime(-1)` = unlimited
    stamina, no appearance condition) registered after the Recruit, before the Discoverer, Noa and the Insider, and in
    the civilian block of the assassin-guess order (right after the Recruit). Drawn by Wathe's civilian pass, never a police slot; no coins or
    shop, no witch skill (not in `isRegisteredSkillRole`), never in the `gui.sparkdlc.skills` panel. Real role
    only: the Black Raven disguise `DENYLIST` lists it.
  - Dash (`AthleteFeatureService` registers the empty C2S `sparkdlc:use_athlete_dash`, the replay formatter and the
    lifecycle): `AthleteDashService.tryUse` gates through the pure `AthleteDashRules.verdict` (ACTIVE round, playing,
    alive and not a spectator, not held — swallowed, Last Stand, Last Escape, Kidnapper control, Control Expert stun,
    Seeker session, borrowed camera, Hunter root —, not riding or sleeping, not SparkTraits role-skill blocked, ready;
    Fear last, which sends Grand Witch's "skill blocked" line). `AthleteDashPath` then moves the whole bounding box
    forward in 1/16 steps with vanilla collision and the player's own shape context (an entity already overlapping
    the start box never blocks, like walking): flat first, else the smallest 1/16 rise up to the step height that
    clears (carpets, slabs, stair steps, with walking's headroom); a drop deeper than 0.6 is a ledge; an airborne start
    uses the floor up to 1.3 below; a dash aimed within 30° of a block axis slides along a wall on that axis (narrow
    corridors), a steeper one stops. The destination is the farthest accepted box whose four bottom corners all have
    floor within 0.6, so the dash never ends inside a wall, door or panel, never passes a corner a walk cannot, and
    never leaves the player hanging over a ledge. Under 0.5 blocks of path, or no floor, refuses and costs nothing. The teleport keeps the
    client's rotation (relative flags, zero delta) and zeroes velocity (no leftover momentum), plays the riptide sound,
    records the skill replay `sparkdlc:athlete_dash` (success only) and restarts the cooldown.
  - Cooldown: `AthleteComponent` (`sparkdlc:athlete`, `NEVER_COPY`, appended last in the CCA list) keeps an absolute
    ready tick synced to the owner only; `RoleAssigned` clears it and starts the 15 s opening cooldown for a drawn
    Athlete, Wathe's `ResetPlayer` clears it, NBT keeps it across a relog. The forced-cooldown store
    `sparkdlc:athlete_dash` (appended last in `RoleForcedCooldowns`) only raises it.
  - Deny lists: `use_athlete_dash` is classified next to the Fiend Dash in the Control Expert stun, Knight duel,
    Seeker session, Riftwalker session and Grand Witch Fear lists. SparkStrength's Taotie daze list
    (`feat/athlete-dash-daze`) and SparkFactionAPI's opening safe-time list (`feat/athlete-dash-safe-time`) add it on
    their own branches; until those merge, a dazed Athlete can still dash.
  - Client (`client/role/civilian/athlete/`): `SparkDLCClient`'s G-key dispatch sends the request through `AthleteDashClient`
    (no N-key handler, no client cooldown); `AthleteDashHud` (from `AthleteClient`'s confirmed-server HUD callback)
    draws the owner-only bottom-right ready/cooldown line from the synced component, with the Fiend Dash line's gates
    and layout. Guide page: `guidebook/roles/sparkdlc/athlete.json` (no plate yet).
- `role/civilian/discoverer/`: the Discoverer (`sparkdlc:discoverer`, 探索者, color `0xA28436`), contributed in
  PR #189 and fixed in review (owner decisions 2026-11-03); every number lives in `DiscovererRules`.
  - Registration: a SparkFactionAPI civilian role (Wathe-native civilian, REAL mood, plain 10 s `maxSprintTime`, no
    appearance condition) registered after the Athlete, before Noa and the Insider, and right after the Athlete in the
    civilian block of the assassin-guess order. Wathe's civilian pass draws it; it is not a police variant, owns no
    witch skill and never renders in the `gui.sparkdlc.skills` panel. `SparkDlcRoles` exposes `DISCOVERER_ID`.
  - Gate (`DiscovererService.canUsePassives`, the USEC/Control Expert `canEarn` shape): round ACTIVE, playing and
    alive, the exact role, not spectator or creative (so a Taotie-swallowed or dead Discoverer gets nothing), not a
    restricted Wraith.
  - Open air: an `END_WORLD_TICK` loop (early return unless ACTIVE) gives Speed II for 40 ticks, refreshed at 20 or
    below, while `Wathe.isSkyVisibleAdjacent` holds (Wathe's own outside-task test, so glass roofs count). It never
    removes Speed, so a weaker hidden Speed from another source survives; a stronger or infinite one is left alone.
  - Stamina: `mixin/role/civilian/discoverer/DiscovererSprintDrainMixin` (`tickMovement` HEAD, `order = 0` capture before Wathe's
    `wathe$limitSprint`, `order = 1500` rewrite right after it) turns Wathe's 1-per-sprinting-tick drain into 0.75
    through `DiscovererStaminaService`; the cap and Wathe's flat 0.25 regen are unchanged, so a full bar lasts 267
    instead of 200 ticks. It only touches sprinting ticks, so the TAIL regen hooks (SparkTraits Excellent Physique,
    Depression, USEC) never overlap it; jump costs are not reduced.
  - Economy: no passive income and a 0 starting balance (owner OK). Each `TaskComplete` pays +50 through
    `addToBalance` (so SparkFactionAPI income records and SparkTraits Snowball see it), never to a SparkTraits
    Impostor (`SparkTraitsApi`: SparkTraits absent → pay, confirmed non-Impostor → pay, unknown →
    no pay), because SparkTraits pays an Impostor's task income itself.
  - Shop (`DiscovererShopService`, both sides via `BuildShopEntries`): only the vanilla spyglass (`discoverer_spyglass`,
    150, stock 1), priced through `SparkTraitsApi.discountShopEntryForCharisma`. The PR's conductor key is no longer sold here; it became
    the Attendant's Spare Key below.
  - Night Vision (PR #12, owner 2026-11-26; reworked in review): `DiscovererNightVisionService` registers the empty
    C2S `sparkdlc:discoverer_night_vision` and gates each request with `DiscovererRules.nightVisionVerdict`, Noa's
    painting set (real role, ACTIVE round, playing, alive and not a spectator, not swallowed, not Control Expert
    stunned, not role-skill blocked), then, each with an action-bar hint and at no cost: the cooldown, the light, a
    Night Vision already running that is infinite or has 15 s or more left, and Fear last. The light is the server's
    effective level at the feet block (`world.getLightLevel(pos)`: block light, or sky light less the ambient
    darkness) and must be 8 or lower: open air is 15 at Wathe's DAY, 10 at SUNDOWN and 4 at NIGHT, so only a night
    map allows it outdoors; raw sky light would refuse open air at any hour. A grant is plain Night Vision for 300
    ticks with the flags of the mod's other grants, so vanilla merges it and never shortens another source. Not
    immune to a blackout: Wathe blinds the Discoverer during one and removes every player's Night Vision when it
    ends, as does the Engineer's repair. No replay line.
  - Night Vision cooldown: `DiscovererComponent` (`sparkdlc:discoverer_player`, `NEVER_COPY`, appended last in the
    CCA list) keeps an absolute ready tick synced to the owner only and a server-only used-this-round flag: 60 s
    after the first activation of a round, 75 s after every later one, no opening cooldown. `RoleAssigned` and
    Wathe's `ResetPlayer` clear both; NBT keeps them across a relog. The forced-cooldown store
    `sparkdlc:discoverer_night_vision` (store 35) only raises the ready tick. The owner's corner line
    (`client/role/civilian/discoverer`, the Athlete line's layout) shows "ready: press G" or the seconds left; the
    key branch in `SparkDLCClient` sits right after the Athlete's.
  - Deny lists: `discoverer_night_vision` is classified like `use_athlete_dash` in
    `config/payload-policy/actions.tsv` (safe time, Control Expert stun, Seeker and Riftwalker sessions, Fear, Knight
    duel, Taotie daze).
  - Open: no Black Raven disguise entry yet. Guide page: `guidebook/roles/sparkdlc/discoverer.json` (no plate yet).
- `block/` + `SparkDlcBlocks` (PR #239, reworked in review): the two map-maker beds, the only SparkWitch
  blocks. `SparkBedBlock` extends Wathe's `TrimmedBedBlock` with Wathe's bed settings, and `SparkDlcBlocks` adds both
  beds to Wathe's own `wathe:trimmed_bed` block entity type (Fabric `addSupportedBlock`), so they create Wathe's
  `TrimmedBedBlockEntity`: Wathe's scorpion and its particles, SparkTraits' blue scorpion, SparkStrength's timed bomb
  and the Knight duel seal treat them as ordinary trimmed beds. Registered from `SparkDlcItems.registerRoleItems()` after every
  item; the BlockItems join the SparkWitch tab through its namespace sweep.
  - Stained Bed (`grey_dirty_bed`): `onUse` answers before Wathe's (so no sleep, scorpion or trap ever lands): Wathe's
    knife/revolver/derringer PASS like on Wathe's beds, anything else shows `block.sparkdlc.grey_dirty_bed.too_dirty`.
    SparkStrength's connected-bed search still walks through it.
  - Strange Bed (`green_strange_bed`): Wathe's `onUse` unchanged. `block/SparkBedService` (registered by
    `SparkDlcBlocks.registerBeds()`, not `RoleEvents`) listens to
    `TaskComplete`: a SLEEP completion whose `getSleepingPosition()` is this bed gives 5 s Slowness I and 5 s Nausea
    (the timer adds up across beds; an admin completion while lying in it counts).
  - Resources: models parent Wathe's `template_trimmed_bed_*`; textures are Wathe's white bed with only the bedding
    repainted (wood, trim and alpha byte-identical); loot drops the head half like Wathe; `minecraft:beds` and
    `minecraft:mineable/axe` list both. No render layer entry: every sampled texel is opaque.
- `SparkDlcBlocks.registerWallpaper()` (PR #1, reworked in review): the ten yellowed wallpaper blocks, plain
  `Block`s with `WHITE_WOOL` settings and `MapColor.PALE_YELLOW`, a `cube_all` model each, a self-drop loot table each
  (like Wathe's decorative blocks), no tags and no render layer entry (every texel is opaque). Registered last in
  `SparkDlcItems.registerRoleItems()`, after the M1903A4 and its rounds; the BlockItems join the tab through its
  namespace sweep. The PR's ids `yellow_wallpaper`, `yellow_wallpaper_plain` and `yellowed_wallpaper_<dir>` were
  renamed to one `yellowed_wallpaper_*` family before they were ever published, so they have no legacy rows. An
  arrow's direction is the one it points on the top face (north = texture up). The skirting texture uses a warmer,
  darker paper than the plain and arrow sheets (the PR's art, kept as is).
- `block/ShiningNeonPillar*` + `SparkDlcBlocks.registerShiningNeonPillar()` + `SparkDlcBlockEntities` (PR #2, reworked
  in review): the Shining Neon Pillar. `ShiningNeonPillarBlock` extends Wathe's `NeonPillarBlock` with
  `Settings.copy(WatheBlocks.NEON_PILLAR)`, so right-click toggles the column, light follows `lit` and `active`, and
  Wathe's blackout darkens it like any lamp; it is placed lit. Registered from `SparkDlcItems.registerRoleItems()`
  after the Sniper's rounds, so it joins the creative tab through the registration-order sweep.
  - Who: `ShiningNeonPillarService.mayConfigure` is `isCreativeLevelTwoOp()` (creative + permission level 2, the
    command-block rule), on both sides; anyone else's sneak-right-click passes like on Wathe's pillar.
  - Settings (`NeonBlinkSettings`, clamped in the record's constructor to 20-12000 ticks, so a decoded packet or a
    saved block entity is always in bounds) live in the column's driver: the `sparkdlc:shining_neon_pillar` block
    entity of the column's lowest block along its axis when they were applied (`blink_on_ticks`, `blink_off_ticks`,
    `blink_random`); every other block entity of the column is cleared. Saved with the chunk, copied by the lobby map
    reset; the next flip time is transient.
  - Flip: a server-side block entity ticker on the driver (others return at once). While `active` is false or
    Wathe's blackout runs it only forgets its phase (a blackout, the lights sabotage and Saboteur outages restore
    each lamp on its own timer, so an earlier flip would be overwritten). A fresh phase (also after a load or a map
    reset copy) first sets the column to the driver's state; a flip sets every block of the column (same axis, at
    most 64 down and 129 in all, loaded chunks only) to the driver's opposite state with a quiet lever click. A
    second driver met in the walk (two joined columns) is cleared.
  - Payloads: `open_neon_pillar_settings` (S2C, sent from `onUse`) and `apply_neon_pillar_settings` (C2S), registered
    by `block/ShiningNeonPillarPackets` from `SparkDlcPackets.registerItemsAndSystems` (policy row `role_kit`, allowed
    everywhere). The receiver re-checks permission, loaded chunk, reach (`canInteractWithBlockAt(pos, 1.0)`) and the
    block; turning blinking off leaves the column lit. Client: `client.block.ShiningNeonPillarClient` (called at the
    end of `SparkDLCClient.registerOwnRoleClient`) opens `ShiningNeonPillarScreen`.
  - Resources: blockstate is Wathe's `neon_pillar` variants on Wathe's models; item model Wathe's unlit pillar; loot
    drops itself; `minecraft:mineable/pickaxe` lists it, like Wathe's pillar.
- `block/vending/` + `SparkDlcBlocks.registerVendingMachine()` + `SparkDlcBlockEntities` (owner 2026-12-01): the Vending
  Machine. `VendingMachineBlock` is two blocks tall (`facing`, `half`, door-like: one half without the other turns to
  air), a fixture like the sabotage blocks (unbreakable outside creative, no drops, `nonOpaque`). Registered last in
  `SparkDlcItems.registerRoleItems()`, after the Fruit Vendor's fruit.
  - Goods: the lower half's `sparkdlc:vending_machine` block entity keeps a list of `VendingOffer`s (stack with count
    and components, `VendingCurrency`, price 0-9,999,999 = `MAX_PRICE`, an int in NBT and a VarInt on the wire; the
    editor's price field takes its digits), unlimited (owner 2026-12-01: "货位不限"; `MAX_OFFERS` = 900 is
    only a safety bound), gaps kept and trailing empty slots dropped. Pages of 15 (`PAGE_SIZE`: 3 columns × 5
    shelves, slot = page × 15 + row × 3 + column, row 0 the top shelf, column 0 the viewer's left); the window shows
    page 1, the editor and the shop page through them. Saved under `offers` (only non-empty slots, each with its `slot`; the currency by its
    saved name, an unknown one reads as coins), copied by the lobby map reset and sent to clients with the chunk and on
    every save, because the window shows them. Buying never changes them: stock is unlimited.
  - Copying (owner 2026-12-04, "像原版 MC 一样"): vanilla's creative Ctrl + pick block puts the block entity data on
    the item (`minecraft:block_entity_data`, with the lower half's position, from which the server re-reads its own
    machine when the creative slot packet arrives), and `BlockItem.writeNbtToBlockEntity` stocks the placed machine
    with it. `copyItemDataRequiresOperator()` is true, so only a creative-mode level-2 operator (the editor's
    `mayEdit`) places a stocked copy; anyone else places an empty machine. The client mixin
    `client.mixin.block.vending.VendingMachinePickMixin` (last in the client config) points `doItemPick`'s one block
    entity lookup at the lower half, so picking the upper half copies too. The item's tooltip
    (`block.sparkdlc.vending_machine.stocked`) counts the filled slots it carries (`stockedSlots`).
  - Who: editing is `isCreativeLevelTwoOp()` with a sneak-right-click (empty hand), like the neon pillar; anyone else's
    right-click on either half opens the shop. Buying needs `GameFunctions.isPlayerPlayingAndAlive`, no spectator and
    no restricted wraith; a creative-mode player buys for free (testing outside a round).
  - Payment (`VendingPayment`): coins follow Wathe's shop through `KillerTeamEconomyService` (`availableForPurchase`,
    then `personalBalanceAfterPurchase` after delivery, so a killer spends the team purse after their own coins and
    the wallet rules apply); mana through `WitchPlayerComponent`; Time Stamps through
    `TimeStealerStampService.purchase` (entry id `sparkdlc:vending_machine`, so the stamp purchase record names it);
    traffic through the Koko component and hao through the Sphinx Hao component, each only for its own role (anyone
    else holds none and cannot buy those offers). Every charge is atomic with the delivery,
    `LimitedInventoryDelivery.insertInShownSlot` (hotbar, then the second row): no free shown slot, nothing charged (notice `no_room`); a payment that
    refuses before the delivery is tried (stamps bound to another match) says `failed`, not `no_room`.
  - Payloads: `vending_machine_view` (S2C: open shop, refresh the open shop after a purchase with balances and the
    result line, or open the editor), `vending_machine_buy` and `vending_machine_save` (C2S; one packet per page, `start` / `total` / up to 15 offers,
    because a client payload is limited to 32 KiB), registered by
    `block/vending/VendingMachinePackets` from `SparkDlcPackets.registerItemsAndSystems`. Policy rows `role_kit`: the
    buy row copies `wathe:storebuy`, the save row is allowed everywhere. The receivers re-check reach
    (`canInteractWithBlockAt(pos, 1.0)` for either half), the block, the permission, and for a purchase that the slot
    still holds the offer the buyer saw.
  - Client: `client.block.vending.VendingMachineClient` (called at the end of `SparkDLCClient.registerOwnRoleClient`)
    opens `VendingShopScreen` / `VendingEditorScreen` (the shop closes itself when the machine is gone or out of
    reach, or the player is dead or a spectator, `isUsable`), registers the translucent render layer (glass) and
    `VendingMachineBlockEntityRenderer`, which stands the goods on the five shelves behind the glass.
- `tablet/TabletMedicalShop*` (owner 2026-12-05, "平板给所有人开一个医疗商城（仅血量模式）"): the tablet's medical shop,
  where every living round player buys any of the fifteen medical items (`health.medical`) for coins while health mode
  is on, whatever their role or faction. `TabletMedicalShopRules` (pure, both sides) holds the catalogue
  (`MedicalKind` order), the prices (25 band-aid; 40 tourniquet; 50 bandage, hemostatic, splint, tranquilizer; 60
  concentrated sedative; 75 stimulant, experimental hemostatic, field surgery kit; 100 AFAK; 125 R-03, professional
  surgery kit; 150 regeneration injector, professional medkit; the owner's range is 25 to 150) and `isOpen` (health
  mode on, playing and alive). `TabletFeature.MEDICAL` (`"medical"`, wire 6, after LIVE's 5) is granted by
  `TabletChannelResolver.features` on that rule, and `TabletUiSession.Section.MEDICAL`
  (`screen.sparkdlc.tablet.tab.medical`) is appended last so every older section keeps its rail slot; the bit rides
  the existing feature mask, so the snapshot wire format did not change. The page's Buy button sends C2S
  `sparkdlc:tablet_medical_buy` (`BuyTabletMedicalC2SPacket`, the kind's published id, never an ordinal; policy row
  like `vending_machine_buy`), and `TabletMedicalShopService.buy` re-checks the tablet, the feature and the Wraith
  restriction, then charges through `VendingPayment` (COIN: personal coins, then the killer team purse, exactly as
  Wathe's shop) with `LimitedInventoryDelivery.insertInShownSlot` (hotbar, then the second row) as the delivery, so a
  full inventory costs nothing; creative
  buys for free. The outcome is an action-bar line (`message.sparkdlc.tablet.medical.*`). No Wathe `ShopPurchase`
  event fires, as for the vending machine. Client: `client/tablet/screen/TabletMedicalShopPage` and
  `TabletMedicalShopPainter` (one row per item: icon, name, effect line, price, Buy, scrolling), the spendable
  balance only when Wathe's `CanSeeMoney` allows it, the personal balance plus the shown killer team purse
  (`KillerTeamEconomyClientHooks.shownTeamBalance`), rail glyph `TabletIcons.medical`, accent `TabletTheme.MEDICAL`.
- `tablet/TabletAccess.carriesTablet` (owner 2026-12-05, "平板放到第二行就能在警频道里消失"): a player holds the tablet for
  every tablet roster, push, chat, meeting and page action when it is in either shown row of the limited inventory, the
  hotbar (0-8) or the second row (27-35, `LimitedInventoryRows`). It used to be the hotbar alone (`hasTabletInHotbar`),
  so moving the tablet up a row took its holder off every channel, the police channel's member list included. The
  hidden main rows 9-26 still do not count. The console features (Seeker, Rift Gate) keep their own any-slot lookup
  (`TabletItemLookup`).
- `SparkDlcBlocks.registerDampCarpets()` (PR #3, reworked in review): two map-maker props, pure decoration. The Damp
  Carpet (`sparkdlc:damp_carpet`, 潮湿的地毯) is vanilla's `CarpetBlock` and the Damp Carpet (Full Block)
  (`sparkdlc:damp_carpet_block`, 潮湿的地毯（完整方块）) a plain `Block`, with brown carpet / wool settings (map colour,
  strength, piston behaviour) and one quieter, lower wool sound group (volume 0.6, pitch 0.55). The thin carpet is in
  `minecraft:combination_step_sound_blocks`, which is what makes a carpet's step sound play at all (an entity's step
  and landing position is the floor under it). Not flammable (no `FlammableBlockRegistry` entry). Each drops itself.
  Registered from `SparkDlcItems.registerRoleItems()` right after the .30-06 rounds; the BlockItems join the creative
  tab through its namespace sweep. Models parent vanilla `block/carpet` and `block/cube_all`; textures are opaque.
- `item/sparekey/`: the Spare Key (`sparkdlc:spare_key`, 备用钥匙), the PR #189 conductor key renamed and given to
  the NoellesRoles Attendant (owner decisions 2026-11-03); numbers live in `SpareKeyRules`.
  - Grant (`SpareKeyAttendantKit`): once per round from an own `ON_FINISH_INITIALIZE` phase after Wathe's default
    phase (Fisher rod / Blind kit precedent), to every living player whose real role is `noellesroles:attendant`
    (`compat/noellesroles/NoellesRoleIds.ATTENDANT`) and who holds none; a full inventory drops it at their feet. It never listens
    to `RoleAssigned`, so a used-up key is never re-granted and a mid-round Attendant gets none. A SparkStrength Coroner
    or a Black Raven disguised as an Attendant gets no key.
  - Doors (`SpareKeyDoors` on Wathe's `DoorInteraction.EVENT`, shaped like `FisherKeyFishDoors`): only while a round
    is running, on a closed, unblasted, unjammed (paired leaf included) TRAIN_DOOR (3 points) or a `requiresKey()`
    small door (1 point), out of 7. Too few points → DENY on both sides with an actionbar line, nothing spent. Otherwise
    the server answers HANDLED, toggles the door itself and charges only once the whole doorway is open (Wathe ignores
    a same-tick second toggle); 0 points removes the stack. Each opening starts a 5 s vanilla item cooldown (also its
    SparkFactionAPI nominal in `cooldown/provider/RoleItemCooldownNominals`); a cooling key PASSes. Creative and
    spectator PASS to Wathe.
  - Hands: any holder may use it (no role gate). The main-hand key is read from the event's hand item, so the Seeker
    car and Black Raven crow (which dispatch with an empty hand and the body as player) never spend it. The off-hand
    key acts only when the event hand and the real main hand are both empty (any main-hand door tool wins), the body is
    not locked by a Seeker session or crow, and the body can reach the door itself.
  - It never drops on death. Replay: `recordItemUse`, rendered by `SpareKeyReplayFormatter` (registered from
    `SpareKeyDoors.register`) with `replay.item_use.sparkdlc.spare_key`.
    The model's display transforms come from NoellesRoles `master_key.json` (`THIRD_PARTY_NOTICES.md`); the texture
    was contributed in PR #189.
  - SparkStrength's Attendant door log (`DoorLogService`) classifies openings by the main-hand item id only, so until
    SparkStrength lists `sparkdlc:spare_key` in `DoorLogRules`' universal keys and also reads an off-hand Spare Key
    (main hand empty), Spare Key openings log as FORCED.
- `item/defense/`: the Defense Vial (`sparkdlc:defense_vial`, 防御药剂, PR #240), the pre-2026 NoellesRoles bartender
  vial brought back as a SparkWitch item; numbers live in `DefenseVialRules`. No role, shop, loadout or loot hands it
  out yet (creative tab and `/give` only), and NoellesRoles still registers its own inert `noellesroles:defense_vial`.
  - Drink: any holder who is a living participant of an ACTIVE round holds right-click 2.5 s (`UseAction.DRINK`).
    Vanilla completes the hold in `DefenseVialItem#finishUsing` (never `onStoppedUsing`, which only reports an early
    release): +1 round-long whiskey layer, a 30 s vanilla item cooldown (its SparkFactionAPI nominal in
    `cooldown/provider/RoleItemCooldownNominals`), the vial is used up (kept in creative).
  - Layers: one level of NoellesRoles `WHISKEY_SHIELD` (layers = amplifier + 1), rebuilt with an infinite duration like
    the Medium blessing, so layers already there become round-long too. NoellesRoles' `KillPlayer.BEFORE` spends it on
    any blocked non-forced kill, Wathe poison included.
  - Pour (`mixin/item/defense/FoodPlatterBlockDefenseVialPourMixin`, HEAD of `FoodPlatterBlock#onUse`, acts only while
    the vial is held): during a running round a participant pours the vial into a tray; a second vial is refused while
    one waits. A pour is a use: refused while the vial cools down, and it starts the same 30 s cooldown, so a tray never
    bypasses the drink's cooldown (`finishUsing` also re-checks the cooldown). `DefenseVialTrays` keys waiting vials by
    dimension, position and match id (a chunk reload keeps them), and clears them at `ON_FINISH_INITIALIZE` /
    `ON_FINISH_FINALIZE`; it is never saved.
  - Take (`mixin/item/defense/GameRecordManagerDefenseVialTakeMixin`, TAIL of the 5-arg
    `GameRecordManager#recordPlatterTake`): every take path (Wathe, NoellesRoles fine drink / base spirit / Waiter,
    SparkStrength timed bomb / Coroner Waiter, SparkTraits conscience poison) records one platter take, several of them
    after cancelling `onUse` at HEAD. The next living participant to take anything from the tray gets the layer (private
    cue) and the tray is clean again: one vial, one serving, like Wathe's poison.
  - Replay (`DefenseVialRuntime`): `recordItemUse` with `action` drink / pour / tray_shield (the pourer in `pourer`),
    rendered with `replay.item_use.sparkdlc.defense_vial.<action>`. The texture is NoellesRoles' original
    `defense_vial.png` (`THIRD_PARTY_NOTICES.md`).
  - Knight duelists cannot drink it (not on `KnightDuelSeal`'s whitelist), nor can restricted Wraiths
    (`WraithParticipation` lets them use only food and cocktails).
- `item/crowbar/` (`CrowbarRules`) and `mixin/item/crowbar/`: Wathe's crowbar as this mod plays it (owner 2026-12-05).
  - Cooldown: 30 s after every successful use instead of Wathe's 10 s: a door pry and a vent hatch through the two
    `mixin/trait` redirects (`CrowbarItemMixin`, `VentHatchBlockMixin`, which also apply Conscience's two minutes), a
    window below; its nominal in `cooldown/provider/RoleItemCooldownNominals`. The Fiend Moment's exact 5 s still lands
    last on doors and vents. A client on a server without the mod keeps Wathe's values.
  - Windows (`data/sparkdlc/tags/block/crowbar_breakable_windows.json`: `#c:glass_blocks`, `#c:glass_panes` and
    Wathe's hull, rhombus, rhombus hull, golden panel, privacy panel and culling glass) are mined with the crowbar in
    the main hand while it is off cooldown: `PlayerEntityCrowbarWindowMixin` lifts the adventure-mode refusal,
    `AbstractBlockCrowbarWindowMixin` sets the progress to vanilla glass under an iron pickaxe (the player's breaking
    speed / glass hardness / 30; an iron pickaxe gets no bonus on glass), whatever the window's own hardness, and
    `ServerPlayerInteractionManagerCrowbarWindowMixin` breaks it without drops and writes the cooldown (none in
    creative). Right-click on a window is Wathe's (nothing). Wathe's train reset
    (`GameFunctions.tryResetTrain`, a copy of the map's reset template area) puts broken windows back.
- `item/throwingknife/`, `entity/ThrowingKnifeEntity` and `item/shisiye/`: the Maid Sakuya's two shop items (owner
  2026-12-08), adapted from StarRailExpress (`THIRD_PARTY_NOTICES.md`, "StarRailExpress Maid Sakuya items"); both
  work for whoever holds them (see "Any-holder items"). Prices and the shop rows belong to the role.
  - Throwing Knife (`sparkdlc:throwing_knife`, 飞刀; numbers in `ThrowingKnifeRules`): one per stack, no cooldown
    (StarRailExpress dropped it so that several knives fly in one time stop). Two triggers, one server path
    (`ThrowingKnifeThrows.throwKnife`): raise it (use key, `UseAction.SPEAR`) and let go after more than 8 held ticks
    (`MIN_CHARGE_TICKS` 9, StarRailExpress's `remainingUseTicks < getUseDuration - 8`; a throwable in
    `sparkdlc:throwables`, so Herculean Strength shortens it, and a `ChargeItems` ring), or press the drop key with it in
    the main hand. The drop key uses the Saint's gun-drop seam, no payload of the mod's: the client lets Wathe's
    suppressed key through (`client/item/throwingknife/ThrowingKnifeClient`, `ShouldAllowSuppressedKey`, no screen
    open) and predicts the drop; `mixin/item/throwingknife/ServerPlayNetworkHandlerThrowingKnifeDropMixin` (a
    priority-1100 `@WrapMethod` on `onPlayerAction`, outside Wathe's drop refusal) throws instead of calling on, after
    `throwOnDropKey` has asked Fabric's `UseItemCallback` (the shared lock listeners must answer PASS, the drop action
    reaching none of them by itself) and refused a player a Partygoer carries; a declined throw resyncs the handler.
    Outside an ACTIVE round the key drops the knife as any item. Every throw asks `ThrowingKnifeRules.mayThrow` (a knife,
    `THROWER` = a living survivor of an ACTIVE round who is no active Wraith, no trait weapon lock): the knife leaves
    from the eyes at 1.3 with divergence 1.0, the hand loses it, vanilla's trident throw sounds. The entity flies
    straight (no gravity, no drag in water), is never picked up (`PickupPermission.DISALLOWED`; a thrown knife is
    spent) and is gone 8 s after the throw or at its hit. A hit is one attack through `Attacks.strike`
    (`sparkdlc:throwing_knife`, credited to the thrower): classic mode kills outright, health mode lands
    `ThrowingKnifeRules.DAMAGE` 8.5 (the shuriken's number) on the part the flight enters; a Raven Form crow's owner
    dies outright as by the shuriken. It carries the shuriken's seams: the Seeker device sweep
    (`SeekerDeviceHits.onThrowingKnifeSweep`, `SeekerBreakSource.THROWING_KNIFE` appended last), Magician puppets
    (`MagicianPuppetHits.onThrowingKnifeHit`), Raven Form crows, the Vendetta target rule, `RangedOriginScope`, the
    drone and Partygoer projectile tags. Its reason is in the Prophet's THROWN group, `BodyWoundKinds` SHARP, the
    Bodyguard's PHYSICAL row, the Knight's `HUMAN_LETHAL_REASONS` and BEAR's `RANGED_REASONS`. Rendered as its item
    sprite (`FlyingItemEntityRenderer`, as the shuriken). During a time stop it freezes with the world and flies on
    after it; no code of its own for that.
  - 十四夜 (`sparkdlc:shisiye`, Shisiye): a Wathe `CocktailItem` with Wathe's cocktail settings (one per stack, the
    honey bottle's food values), so it counts as a drink everywhere a cocktail does; drinking it gives Speed X
    (amplifier 9) for 400 ticks (owner "速度10，持续20s").
  - `ThrowingKnifeGameTest`: a Civilian and a Killer drink 十四夜 and throw the knife (release, both modes), a Civilian
    throws it with the drop key, the leg wound and head kill in health mode, nothing thrown outside a round.
  - Open: StarRailExpress's knife extended its knife item and stabbed a target in reach on release; here a release
    always throws. No replay item-use line for a throw (the kill has its death line).
- `item/areagrenade/`: the Slime Grenade (`sparkdlc:slime_grenade`, 粘液弹) and the Incendiary Grenade
  (`sparkdlc:incendiary_grenade`, 燃烧弹), 2026-12-08, adapted from StarRailExpress (`THIRD_PARTY_NOTICES.md`,
  "StarRailExpress area grenades"); items of no role (see "Any-holder items"), made for the Rival Blades' grants. One
  item class and one entity class for both (`AreaGrenadeKind`; two entity types of the same ids), numbers in
  `AreaGrenadeRules`, start-up in `AreaGrenadeService` (appended last in `SparkDLC.onInitialize`).
  - Throw: raise (use key, `UseAction.BOW`, 8 per stack, no cooldown) and let go; any release throws, at
    `0.4 + 0.75 × charge / 20` (full speed after 1 s; a throwable in `sparkdlc:throwables`, so Herculean Strength
    shortens it, and a `ChargeItems` gauge). `AreaGrenadeRules.mayThrow`: the stack, `THROWER` (a living survivor of an
    ACTIVE round who is no active Wraith) and the trait weapon lock. Wathe's grenade-throw sound.
  - Landing (`AreaGrenadeEntity`, a vanilla thrown item drawn by `FlyingItemEntityRenderer`, never saved, dropped when
    the round stops): the first block or role-holder impact in an ACTIVE round opens the area at the block hit point
    or under the struck player's feet (`AreaGrenadeAreas.open`), with StarRailExpress's sound and particle burst.
  - Areas (`AreaGrenadeAreas`, server only, one list per world, end of world tick): a cylinder of radius 4 from 1 below
    to 3 above the landing point. Slime 160 ticks: every 5 ticks Slowness III 20 ticks and `sparkdlc:slimed` 20 ticks
    (`AreaGrenadeEffects`: `generic.jump_strength` ×0, no icon). Incendiary 140 ticks: harmless visible fire
    (`PotionShellBurn`) and a count of each player's ticks inside without leaving; the burn is one `Attacks.strike`
    attack, `sparkdlc:incendiary_grenade`, with `Attacks.landsOnPool` as the only gate between its landings: on the
    pool every 5th tick lands `burnPoints` unarmoured on every part (each part loses its base maximum over 8 burns, so
    a full base pool dies at 2 s, a hurt one sooner, a raised one later; shields are asked per burn), in classic mode
    the 40th tick is the kill (then the count restarts, as in StarRailExpress). Areas stand still while the tick manager
    is frozen (a time stop), and go when the round is no longer ACTIVE, at finalize and at server stop.
  - Who is touched: every living role holder inside except the thrower (never his own area, both kinds); with the
    thrower alive and playing, `SparkFactionApi.allowsPlayerAction(thrower, target, kind.actionId())` (the slime's item
    id, the incendiary's death reason), then Last Escape and Vendetta isolation, as the Apprentice Wand's fields; a
    `PlayerAffectPolicy` (a duellist's items only on his rival) therefore applies with no code here. With the thrower
    dead or gone: no faction veto, no killer, the Judge credit kept by UUID.
  - The reason is in the Prophet's EXPLOSION group, `BodyWoundKinds` OTHER, the Knight's `HUMAN_LETHAL_REASONS`; the
    burn's health-mode tooltip line is `WeaponDamageTooltips` BURN.
  - `AreaGrenadeGameTest`: a Civilian and a Killer throw each; the slime slows and grounds a target, not the thrower;
    the incendiary kills a target standing 2 s in classic mode (not at 39 ticks) and burns the pool in health mode
    (one burn's points, dead at the 8th); a target outside the radius and one a faction policy shields are untouched.
- `item/staticrope/` and `entity/StaticRopeEntity`: static rope gear for every killer and Impostor (owner 2026-12-04).
  Numbers and pure geometry in `StaticRopeRules`, the server in `StaticRopeService`, the client in
  `client/item/staticrope/` (`PowerAscenderClient`, `StaticRopeEntityRenderer`).
  - Power Ascender (`sparkdlc:power_ascender`, 动力爬绳器): one free per round to every effective killer
    (`SparkTraitsApi.isEffectiveKiller`: killers without Conscience, and Impostors), from `ON_FINISH_INITIALIZE` like
    the Impostor pry tool; never sold. Held near a deployed rope (within 1.5 blocks of its axis), right-click clips the
    holder on; right-click again lets go (10-tick exact debounce cooldown). The server keeps the clipped set and lets go
    when the rope is gone, the ascender leaves the inventory (owner 2026-12-05: once clipped it need not stay in a
    hand, so the holder may switch to and use other items while hanging), the holder drifts over 3 blocks off the axis,
    or the
    grappling hook's gates fail (`NinjaGrappleService.mayGrapple` / `isHeld`); it also keeps fall distance at zero and,
    through `mixin/item/staticrope/ServerPlayNetworkHandlerStaticRopeMixin`, holds vanilla's floating-kick counter at
    zero. The S2C `sparkdlc:static_rope_ascender` (rope entity id, -1 on release) goes to the holder only; its client
    steers itself like the grappling hook pull (jump climbs 0.45, sneak descends 0.55 blocks per tick, otherwise it
    hangs 0.45 blocks beside the axis; the feet stop 1 block under the rope top; letting go with jump held gives a hop
    toward the core's anchor, not the look, onto the ledge). The client also lets go by itself and tells the server with
    the C2S `sparkdlc:static_rope_release` (allowed in every locked state, like a cancel packet): jump still held at the
    top pushes the player up (0.55) and toward the anchor, sneak still held on the ground or at the rope's end just lets
    go. While clipped, the client writes a client-only cooldown on the ascender every tick so the hotbar overlay stays
    full (a server cooldown would refuse the right-click that lets go).
  - Static Rope Deployer (`sparkdlc:static_rope_deployer`, 包芯静力绳放置器): a 25-coin TOOL row (Charisma applies) appended
    last to the final shop list (`FinalShopEntriesMixin`) of every killer by original role
    (`FactionShopAccessRules.canUseKillerShop`, asked through `SparkFactionApi`) without Conscience and with an open
    shop; Impostors do not get it. A shop that adds rows mid-round registers them with
    `StaticRopeService.registerLateRows` and the row goes before them, so no index moves under an open shop screen
    (Wathe buys by index): the Commander's grenade and psycho mode (`CommanderShop`). Right-click throws it (block-only
    flight in a straight line, 3 blocks per tick, breaks after 1 s); where it lands a 1-block steel core grows out of
    the face (a wall or ceiling: along the normal; a floor: back toward where it came from) and the rope hangs straight
    down from the core's end to the first block in the way, at most 30 blocks. Sneak + right-click on a block plants the
    core there and grows it one block forward along the user's horizontal facing (refused, deployer kept, on map walls
    or when under 1 block of rope would hang). Planting is the item's own right click with its own ray to the block
    under the crosshair, not `useOnBlock`, because vanilla refuses `useOnBlock` in adventure mode (Wathe rounds) for an
    item without a "can place on" list. Invisible map walls take no core. A deployed rope lasts 30 s, then breaks with
    the deployer's item particles along its length and the item-break sound; every rope is discarded at round start and
    end. The entity is a plain, unsaved, unsummonable `Entity` placed at the rope top.
- `role/civilian/noa/`: 城崎诺亚 Noa Jogasaki (`sparkdlc:noa`, color `0x9CC8FC`), contributed in PR #186 and
  reworked in review (owner answers 2026-11-04); every number lives in `NoaRules`.
  - Registration: a SparkFactionAPI civilian role (Wathe-native civilian, REAL mood, 10 s `maxSprintTime`, no
    appearance condition) registered after the Discoverer, before the Ragpicker and the Insider, and in the civilian block of the
    assassin-guess order (right after the Discoverer). Drawn by Wathe's civilian pass, never a police slot; no witch skill (not in
    `isRegisteredSkillRole`), never in the `gui.sparkdlc.skills` panel. The Black Raven disguise pool does not
    support it. SparkTraits never gives her the Impostor trait (its Impostor role block, owner 2026-11-04).
  - Sanity lock: `mixin/role/civilian/noa/PlayerMoodComponentNoaMoodLockMixin` (common config, decisions in `NoaMoodLock`) zeroes
    only Wathe's own operands for a Noa: the ordinal-0 `Map.size()` drain count in `serverTick` and `clientTick` (minus
    her real tasks; require/allow 2) and `serverTick`'s only `0.5F` task gain (require/allow 1), with
    `@ModifyExpressionValue` only. Every other `setMood` still lands (Fear, items, other roles, Wathe's gun-kill
    -0.35, Bell Echo failure), the Abyss zone's +1 pseudo task still drains her, Bell Echo and Perfumer `MOOD_DRAIN`
    scalers multiply zero, `TaskComplete` still fires, and `mood <= -1` still kills. Her sanity value is never shown:
    no percentage line (the re-laid top-left corner draws her flag without its percentage: `NoaClient` registers
    `NoaMoodIcon::isNoa` as a `TopLeftHud.MoodPercentVeto`, read from the synced role map), and painting messages
    name only the direction. Pinned by `NoaMoodLockContractTest`.
  - Painting (`NoaFeatureService` registers the empty C2S `sparkdlc:use_noa_paint`, the replay formatter, economy,
    kill rules and lifecycle): `NoaPaintService.tryUse` gates through the pure `NoaPaintRules.verdict` (ACTIVE round,
    playing and alive, not swallowed, not Control Expert stunned, not SparkTraits role-skill blocked, ready; Fear last,
    which sends Grand Witch's "skill blocked" line), restarts the 60 s cooldown and rolls `NoaPaintTable`: above 25%
    sanity the high table (big dog portrait, Speed II, lose 10-50%, key, spyglass, firecracker, Wathe note), otherwise
    the low table (knife, revolver, whiskey shield, lose 10-30%, Speed III, crowbar, regain 10-30%). Dynamic weights
    are clamped to [0.5, 25], so none is ever zero or negative. Key, spyglass, knife, revolver and crowbar are
    one-offs per round. Items go to the hotbar (Recruit precedent). The key is the Spare Key below
    (`sparkdlc:spare_key`, `SparkDlcItems.spareKey()`). The whiskey shield is NoellesRoles' own
    `WhiskeyShieldEffect.addShieldLayer` for 400 ticks (no mood bonus). The skill replay (role id) stores outcome
    names, item ids and amounts, formatted per viewer.
  - State: `NoaComponent` (`sparkdlc:noa_player`, `NEVER_COPY`, appended last in the CCA list) keeps the absolute
    paint ready tick (synced to the owner only) and the round's painted one-offs (server only); NBT keeps both across
    a relog; `RoleAssigned` clears both and starts the 50 s opening cooldown for a drawn Noa, Wathe's `ResetPlayer`
    (every round end) clears both. The forced-cooldown store `sparkdlc:noa_paint` (appended last in
    `RoleForcedCooldowns`) only raises it. No static per-player state.
  - Coins and shop (`NoaEconomyService`, all gated to a living Noa in an ACTIVE round, survival, not a restricted
    Wraith): +50 per task for a confirmed non-Impostor (`SparkTraitsApi`, public facade only), +5 on
    Wathe's 10 s passive-money ticks (`addToBalance`), two 50-coin rows restoring or spending 25% sanity (a row at the
    end of the bar refuses for free), and `CanSeeMoney` DENY once dead or outside a running round (Saint precedent).
  - Kills (`NoaKillWatch`, `KillPlayer.AFTER`): a Noa who kills a good player (SparkFactionAPI effective faction
    CIVILIAN) with `wathe:knife` dies with Wathe's `shot_innocent` (non-forced, owner 2026-11-04), skipped only for a
    confirmed Impostor; her revolver keeps Wathe's own innocent-shot punishment. Anyone except a Noa who kills within
    10 blocks of a player carrying `sparkdlc:big_dog_portrait` (main inventory or off hand; the carrier's role is never
    read, owner 2026-12-01: a living participant, or the victim at that moment, never the killer themself;
    `SparkFactionApi.canAffectPlayer` with `sparkdlc:noa_dog`) gets Slowness IV and
    Blindness for 5 s, a growl, and a skill replay line. The portrait is a plain, unbound item (`SparkDlcItems`,
    creative tab), so it stays in a dead Noa's inventory and can be dropped or picked up while she lives.
  - Deny lists: `use_noa_paint` is classified next to Blind Attune in the Control Expert stun, Knight duel, Seeker
    session, Riftwalker session and Grand Witch Fear lists, and in SparkStrength's Taotie daze list.
  - Client (`client/role/civilian/noa/`): `NoaClient` registers one confirmed-server `HudRenderCallback` drawing `NoaPaintHud`
    (bottom-right ready/cooldown line with the Fiend Dash gates and layout, from the owner-only ready tick vs the
    client world clock); `SparkDLCClient`'s G-key dispatch hands the real Noa's press to `NoaPaintClient` (no
    prediction). `client/mixin/role/civilian/noa/NoaMoodRendererMixin` (pinned `@WrapOperation` on `renderCivilian`'s only icon
    draw, in `watheClientMixinContracts`) swaps Wathe's mood icon for `sparkdlc:hud/noa_mood_*` while the displayed
    sanity is >= 0.
  - Open (owner calls): buying "spend 25%" near -75% can end in a breakdown; a Bell Echo task drains her nothing (it
    is a Wathe task) while its failure penalty lands. Guide page: `guidebook/roles/sparkdlc/noa.json` (no plate yet).
- `role/civilian/junker/`: the Ragpicker (`sparkdlc:ragpicker`, 拾荒者, color `0x91876E`; classes keep the Junker
  name of the NoellesRoles Parox original), contributed in PR #184 and fixed under owner decisions of 2026-11-04;
  every number lives in `JunkerRules`.
  - Registration: a SparkFactionAPI civilian (Wathe-native civilian, REAL mood, 10 s `maxSprintTime`, no appearance
    condition) registered after Noa, before the Dominator and the Insider, and guessed in the civilian block
    right before the Perfumer. Not police, no coins or shop, no witch skill, never in the `gui.sparkdlc.skills`
    panel.
  - State: `JunkerPlayerComponent` (`sparkdlc:ragpicker_player`, `NEVER_COPY`, owner-synced search progress and
    absolute ready tick) and the world component `JunkerLootWorldComponent` (`sparkdlc:ragpicker_loot`: death
    snapshots and searched corpses), appended last in the CCA list after Noa's.
  - Search (server authority: `JunkerService`, pure gates in `JunkerSearchRules`): G sends
    `sparkdlc:ragpicker_search` (body UUID only), a payload on the stun, Fear, Seeker-session, Rift-occupant and
    Knight-duel G lists. The server re-checks the raw role and every state gate, then needs the corpse within 3 blocks
    in block line of sight (no search through walls) for 5 s. Success transfers one stack from the dead owner's
    snapshot into a free hotbar slot (moved, never copied). The Tablet and Wathe's letter are never lootable
    (`JunkerLoot.isUseless`, PR #13), so a body that holds nothing else is an empty corpse. An empty corpse is marked searched at once; the owner
    accepts that instant "nothing on the body" line as a fake-corpse tell. A refusal costs nothing.
  - Cooldown: 45 s at round start and 60 s after a successful search, kept as the ready tick and exposed as the
    SparkFactionAPI role-skill store `sparkdlc:ragpicker_search` (`cooldown/provider/RoleForcedCooldowns`).
  - Loot (`JunkerLoot`, custom-data marker `sparkdlc:ragpicker_loot`): unspent loot blocks the next search and is
    spent only by a real use (`JunkerLootSpend`) or a sneak right-click destroy. Room keys, walkie-talkies and the
    NoellesRoles neutral master key never block a search; walkie-talkies and the master key are never spent, and a
    looted room key is spent when it opens a door.
  - Replay (`JunkerReplay`): Wathe `skill_use` records with `action` `search`/`found` and `victim`; `found` stores the
    item registry id and `count`, rendered as a translatable item name, never a server-language string.
  - Client (`client/role/civilian/junker/JunkerClientModule`, `client/hud/JunkerHudRenderer`): drops within 8 blocks glow through
    walls for the Ragpicker, the G branch of the shared dispatch sends the search, and the HUD shows ready, progress
    and cooldown. Presentation only.
- `role/civilian/accountant/`: the Accountant (`sparkdlc:accountant`, 会计, color `0xEAF6BA`), contributed in PR #195
  and rewritten in review (owner rules 2026-11-04); every number lives in `AccountantRules`.
  - Registration: a SparkFactionAPI civilian (Wathe-native civilian, REAL mood, 10 s `maxSprintTime`, no round clock,
    no appearance condition) registered after the Dominator, right before the Insider, and guessed in the civilian
    block right after Noa. Drawn by Wathe's civilian pass, never a police variant or slot; no active skill, no witch
    skill (not in `isRegisteredSkillRole`), never in the `gui.sparkdlc.skills` panel; like the Discoverer and
    the Ragpicker it is in neither Black Raven disguise list (so never claimable). `SparkDlcRoles` exposes
    `ACCOUNTANT_ID`.
  - Classes: `AccountantRules` (ids, numbers, the pure `canAct`/`canEarn` gates and the deposit/withdraw verdicts),
    `AccountantFeatureService` (the single idempotent server entry, registered from `RoleEvents` after the
    Discoverer), `AccountantEconomyService` (+50 per `TaskComplete`, never for a SparkTraits Impostor, and +5 every
    10 s, both through `addToBalance` and only while `canEarn` holds), `AccountantShopService` (one passbook entry:
    75 coins, unlimited stock, 30 s between purchases, Charisma discount through `SparkTraitsApi.discountShopEntryForCharisma`),
    `AccountantPassbookService` (deposit, withdraw, sneak drop, and the death drop through Wathe's
    `ShouldDropOnDeath`) and `AccountantReplay` (skill replays `sparkdlc:accountant_deposit` / `accountant_withdraw`).
  - Passbook (`sparkdlc:accountant_passbook`, 存折, `AccountantPassbookItem`, registered last in `SparkDlcItems`
    with `maxCount(1)`, since a stack would share one stored value): the coins live in the stack's
    `minecraft:custom_data` under `sparkdlc:stored_coins`, so they travel with the item. Owner rules: only the
    Accountant may deposit (right-click stores the whole balance); anyone holding it may withdraw everything with a
    left-click (the passbook is used up); sneak + right-click drops it; whoever carries it drops it on death.
    Deposits and withdrawals are transfers through `setBalance`, so SparkStrength's killer team purse (owner: the
    shared purse never takes passbook coins), SparkFactionAPI's income record and SparkTraits Snowball never count
    them; only the +50/+5 income uses `addToBalance`. Dropped passbooks never despawn (`ENTITY_LOAD`), and item
    frames, armor stands, allays (`UseEntityCallback` FAIL) and decorated pots
    (`mixin/role/civilian/accountant/DecoratedPotBlockAccountantPassbookMixin`) never take one, since they outlive the round reset.
  - Withdraw: `client/mixin/role/civilian/accountant/AccountantAirSwingMixin` (`MinecraftClient.doAttack` HEAD cancel, answer
    false, while the main hand holds the passbook; adventure mode never reaches the attack callbacks) flushes the
    selected hotbar slot (`SelectedSlotFlushInvoker`, like the launcher and USEC fire) and sends the empty
    C2S `sparkdlc:accountant_withdraw` (`net/AccountantWithdrawC2SPacket`), and
    `AccountantPassbookService.handleWithdrawRequest` re-checks every gate on the server thread. A held-item action,
    not a role skill: classified like the potion launcher fire, on the Control Expert stun (so also the Raven Form
    body), Seeker-session and Rift-occupant lists, and off the Grand Witch Fear and Knight duel lists.
  - Guide page: `guidebook/roles/sparkdlc/accountant.json` (no plate yet).
  - Open: SparkStrength's Taotie daze list and SparkFactionAPI's opening safe-time list
    have no `accountant_withdraw` entry yet.
- `role/civilian/bear/`: BEAR (`sparkdlc:bear`, olive `0x7E7E3C`; owner spec 2026-11-05 with coordinator defaults
  D1-D12). WP0 froze the contracts below; work packages add to them, never change them. Every number lives in
  `BearRules`.
  - Registration: a SparkFactionAPI civilian (Wathe-native CIVILIAN, REAL mood, `UsecRules.MAX_SPRINT_TICKS`, no round
    clock, no appearance condition) registered after 夏目安安, right before the Insider, and guessed in the civilian block
    right after the Accountant. Drawn by Wathe's civilian pass; not in `PoliceRoles` or the police `VARIANT_IDS` pool,
    not in `isRegisteredSkillRole`, never in the `gui.sparkdlc.skills` panel; in the Black Raven DENYLIST (never
    claimable, like USEC). `SparkDlcRoles` exposes `BEAR_ID` and `bear()`.
  - Hubs (all registered before USEC, which stays last; only the Medium's hubs, PR #209, sit between them and USEC
    in `RoleEvents` and `SparkDLCClient`): `BearFeatureService` in `RoleEvents`
    (`BearLifecycleService`, `BearEconomyService`, `BearShopService`, in that order), `bear.net.BearNetworking` in
    `SparkDlcPackets` (payload types), `client/role/civilian/bear/BearClientModule` in `SparkDLCClient` (plus
    `registerEntityRenderers()`); `headset.HeadsetLifecycle` sits before the BEAR hub in `RoleEvents`. Only
    `bear.*` mixins follow the Accountant's common mixin and the mood-flag client mixin (WP4's headset mixins are
    `bear.Headset*`).
  - Frozen contracts: `BearRules` (ids, numbers, `isBear(Role|PlayerEntity|World,UUID)`, `isBearItemType`);
    `BearItems` (`M32A1` `sparkdlc:m32a1` `launcher.M32A1Item`, `SMOKE_ROUND` `sparkdlc:smoke_round_40mm`
    `launcher.SmokeRoundItem` (stack 6), `RYS_T` `sparkdlc:rys_t` `helmet.RysTHelmetItem`, `EARPLUGS`
    `sparkdlc:cens_proflex_dx5` `headset.CensEarplugsItem`; registered on class init, forced by `BearItems.register()`
    right after `SparkDlcItems`; `isBearItem(ItemStack)` by class); data components in `SparkDlcDataComponents`:
    `sparkdlc:m32_cylinder` = `launcher.M32Cylinder(loadedMask, next)` (default on every launcher; the loaded
    chambers are always one run from `next`, so `unload()` removing the last loaded chamber in rotation is exactly the
    most recently loaded round, with no extra state) and `sparkdlc:rys_t_visor` = `helmet.RysTVisor(down, cracks)`
    with `helmet.VisorCrack(u, v, angle, style)` (default visor down, at most `MAX_VISOR_CRACKS`, oldest dropped);
    entity `sparkdlc:smoke_round_40mm` = `launcher.SmokeRoundEntity` (`launcher.BearEntities.SMOKE_ROUND`, never
    saved; flight and burst filled in by WP1, below); `hearing.BearHearingRules`
    (`factor(helmet, earplugs)` = max(0, 1 - 0.75·helmet + 0.5·earplugs), `factorFor(PlayerEntity)` reads the head and
    headset slots); the twelve `SparkDlcSounds.BEAR_*` events (`bear.m32.*`, `bear.smoke.burst`, `bear.rys_t.*`,
    `bear.earplugs.insert`; ricochet = helmet A, visor hit = visor B, tinnitus = tinnitus B, the other nine silent
    placeholders).
  - Shared seams added by WP0: `headset/` (`HeadsetComponent`, CCA `sparkdlc:headset`, NEVER_COPY, one saved stack
    synced to its owner, appended last; `HeadsetSlots` facade `get`/`set`/`accepts` (earplugs or ComTac VIII)/`wears`,
    `HANDLER_SLOT_ID = 46`; the Slot and screens are WP4, below), `util/hitscan/RangedOriginScope` (per-thread origin deque
    `call`/`run`/`current`, null or non-finite = unknown origin; WP3 pushes at the sources; since 2026-11-13 every scope
    is also one attack source, `currentSource()`, fresh per scope or the `source` passed to `call`/`run`),
    `SmokeCloudService.carveTunnel` (no-op until WP5), `SparkRoleApi.carveSmoke(ServerWorld, Vec3d, double)` and the
    client reads `SmokeVolumes.opticalDepth` and `SmokeClientState.isEmpty` (render thread; the former `client.api.BearSmokeViewApi` facade is dissolved).
  - Economy (`BearEconomyService`, USEC model): balance 0 in its own `ON_FINISH_INITIALIZE` phase, +50 per task
    (never for a SparkTraits Impostor, `SparkTraitsApi`), +5 every 200 world ticks with no cap, both through
    `addToBalance`; `CanSeeMoney` ALLOW for a living BEAR, DENY for a dead one (Insider model, 2026-11-10; no answer
    while STARTING). Stamina: the single USEC regen mixin boosts
    `UsecStaminaRules.boostsRole` (USEC, BEAR or, since PR #21, the NoellesRoles Detective).
  - Helmet (WP2, `bear/helmet/`, `client/role/civilian/bear/helmet/`): `RysTHelmetItem` is a head-slot vanilla `Equipment` (not an
    `ArmorItem`: no armor material; iron equip sound; 70 durability; vanilla head armour 2.5 / toughness 2 as its
    default attribute modifiers, owner 2026-12-01, which the body-health pool reads too; worn by body damage alone,
    `health.WornOnlyByBodyDamage`), so only the head armor slot takes it, right-click in hand and
    shift-click equip it, and vanilla `HeadFeatureRenderer` draws the art model (`display.head` scale 1.6; head box
    [4,12]^3, +x the wearer's right) for everyone; predicate `sparkdlc:visor_up` (`RysTModelPredicates`, 1 = raised)
    picks `item/rys_t_visor_up` (art v9 2026-11-11, owner call: a plain cube shell x 3..13, y 4..13, z 3..13 with no
    dome, the shield as dark as the shell, one 64 × 64 atlas at one texel per model unit; the eleven visor parts turn
    rigidly, no lift, 90° about +x around the temple pivots (8, 8.5, 7.5), `up = P + Rx(90°)·(down − P)`, baked as an
    exact axis permutation with no element rotations; lowered, the 8 × 3 glass (x 4..12, y 6..9, z 2.5) sits at the
    back of a half-unit frame (z 2..2.5) on the flat face plate (y 4..11, z 2.5..3) with one side arm each
    (x 2.5..3 / 13..13.5) back to the pivots; raised, the plate lies flat on the roof (y 13..13.5 over z 3..10, glass
    at y 13.5), nothing above y 14 or ahead of the shell front; `RysTVisorGeometry.UP_*`); the same 3-D
    model is the GUI/ground/item-frame look through its own `display` entries (no 2-D icon, owner call 2026-11-07). Visor toggle (H9, only way): `RysTVisorToggle` from
    `onClicked`, an empty-cursor right-click on the helmet in the player's own head slot (inventory index 39) in any
    screen; both sides claim, the server writes in place and plays `bear.rys_t.visor_up/down` publicly, the creative
    screen's client writes and plays it locally (USEC writer rule, probe from `RysTHelmetClient`); the inventory's
    装备 panel exempts that press from its `mayPickUp` gate (`RysTVisorClicks`, one hunk in
    `LimitedInventoryArmorSlotsMixin`). WP3 seams: `RysTVisorGeometry.glassPoint` /
    `nearestGlassPoint(incomingDir, headYaw, pitch)` (shot aimed through the eye onto the visor-down glass window
    x 4..12, y 6..9 (art v6: 8 × 3, eye row centred, above the mouth), face z 1.5; null off the glass / from the side
    or behind), `crackAt(point, Random)`,
    `RysTHelmetItem.addCrack(ServerPlayerEntity, VisorCrack)` (in place on the worn stack, synced by vanilla screen
    handler and equipment sync), `wornHelmet`/`wornVisor`. Client: `client/mixin/role/civilian/bear/RysTVisorHudMixin`
    (`InGameHud.render` HEAD → `RysTVisorOverlay`: rotated Tarkov-style crack decals (0.75 x screen height) placed in
    the option window and scissored to `crackClip` (that window ±0.10 screen height, full width), then the art overlay
    stretched full-screen over them so its soft frame fades them out; `RysTVisorOverlayLayout.OPTION` = `C1`
    (0.035, 0.270, 0.965, 0.750), the shipped
    `visor_overlay.png`; `C2` (0.035, 0.330, 0.965, 0.690) is the heavier art alternative, swapped with its texture;
    only the local wearer, visor down, own first-person camera, not spectator, not Blind view or Seeker remote view;
    survives F1, over the ricochet double vision, under the HUD and the Holy Flash) and `RysTHeadFeatureMixin` (HEAD cancel on a wearer whose body
    this viewer cannot see, D7; after the single `HeldItemRenderer#renderItem`, `RysTWornCracks` draws unrotated
    2.5-unit decals on the crack plane z 1.45, kept wholly inside the glass, following the plate through
    `applyRaisedPose` when raised). Crack `angle` is radians (frozen `VisorCrack`).
  - Shop (`BearShopRules`/`BearShopService`, USEC rebuild with SparkTraits entries preserved and the Charisma
    discount): Rys-T 100 (stock 1), earplugs 50 (stock 1), smoke round 75 (unlimited, tops up a shown stack). D9: the
    helmet lands on an empty head slot and the earplugs in an empty headset slot, else Wathe's default insertion; a
    second helmet or pair of earplugs is refused (`shop.error.sparkdlc.bear_owned`) while one is owned.
  - Items and death (`BearLoadoutService`/`BearLifecycleService`, the AXMC #199 model): an empty M32A1 once per
    assignment (round start or a mid-round ACTIVE assignment); BEAR items follow Wathe's own item rules (no sweep, no
    transfer guard, no role-change strip). Any holder's death (unless SparkTraits intercepts it) deletes every BEAR item
    from inventory 0..40, the cursor, `playerScreenHandler` slots and the headset slot, never an open container;
    `mixin/role/civilian/bear/GameFunctionsBearItemDropMixin` keeps them out of Wathe's death-drop loop and
    `mixin/role/civilian/bear/PlayerEntityBearItemMixin` cancels a dead player's drop (cancel-only, so no `GiveCommandDropScope`
    read). Wathe's reset
    and a disconnect from a live round strip too. `RoleItemCooldownNominals` lists the M32A1 (20 ticks).
  - Smoke (`bear/smoke/`, `client/role/civilian/bear/smoke/`): the finished volumetric smoke spike; `SmokeCloudService`
    (`spawn`, `carveHole`, `carveTunnel`, `clearAll`) is the only server entry and smoke never feeds a server rule.
  - Ricochet (WP3, `bear/ricochet/`, `client/role/civilian/bear/ricochet/`): `mixin/role/civilian/bear/RicochetKillPlayerMixin` (HEAD of Wathe's
    5-arg `killPlayer`, priority 1050: after every default-1000 immunity guard, before the Fiend at 1090 and the SparkStrength vest
    at 1100, the Charon's pardon guard at 1200, every `KillPlayer.BEFORE` listener, psycho armour, Tofana and the Cat)
    is one `ClassicProtection.cancels` call for `sparkdlc:rys_t_ricochet`, which asks the one rule of both damage
    modes, `BearRicochetService.answerHit` (2026-12-03): a non-forced kill of a living participant WEARING the Rys-T
    in the head slot
    (D1) by someone else for a reason in `BearRicochetRules.RANGED_REASONS` (D2; blasts in `BLAST_REASONS`) rolls
    `RICOCHET_CHANCE` once per attack source and wearer (owner 2026-11-13, "one source, one roll"; `RicochetMemo`, key
    wearer + `BearRicochetRules.AttackSource`): every further attempt of that source reuses the first answer whatever
    its reason or origin, silently (no second ping, crack, sparks or daze), and the first attempt's origin decides the
    front test and the presentation. The source is, in order: the innermost open `RangedOriginScope` (the grenade,
    throwing axe, shuriken and crimson skull pass their entity UUID, so the identity survives ticks; the TR shell one
    token per blast; the Magician puppet a fresh one per scope), plus SparkStrength's innermost blast centre so a blast
    it chains inside that scope (a bomb drone broken by a Wathe grenade) rolls apart; else SparkStrength's blast alone
    (centre + tick); else the call burst: the killer entity's network id + server tick (a kill call and its repeat by
    the attack core after a shield, Second Strike or Heavy Artillery; each Niko burst bullet is its own tick). The
    memo keeps an entry
    for 2400 ticks after its last use (the NoellesRoles axe's 120 s life), drops it when the tick runs backwards and
    evicts the least recently used beyond 512. A Charon's expired pardon replays its held kill up to 30 ticks later outside
    any scope; that replay never rolls (`FerrymanPardonService.isReplayingHeldKill`): the held kill already passed this
    hook un-deflected. Visor up + origin in the head-yaw front hemisphere (D3)
    never rolls. The rule keeps each mode's own semantics, so the parity fixtures list it apart: for a classic attack
    a deflection voids the kill whole (nothing happened and no shield took it, so no repeat follows), never for a
    forced kill, a victim the pool covers or a Charon replay. Health mode (owner 2026-11-30): for a victim the
    body-health pool covers (`Attacks.landsOnPool`) the roll belongs to the hit, the rule being the last shield of
    `SparkDLC#registerProtections`: only a hit that strikes the head rolls, once, by the same eligibility, memo, visor
    and front rules (origin: an open `RangedOriginScope`, else the hit's own origin such as the blast centre, else the
    fallbacks above; a blast landed outside any scope names its source by its centre), and a deflection lands the
    head's share at `BearRules.RICOCHET_HEAD_SHARE` (10 %) before armour, the helmet's own included, while every other
    part takes its damage whole; a hit still lethal kills. With health mode off nothing changed. A ricochet only cancels the kill: the shooter's innocent-shot punishment and mood loss (decided before
    `killPlayer` in Wathe's receiver and USEC's `killAndPunish`) stay, kill-time effects (Conscience, owner Q4 "吃不到") do not
    fire. TR survivor debuffs still apply; owner Q3 (2026-11-06) gave them a roll of their own, superseded 2026-11-13:
    `BearRicochetService.deflectsAfterEffect` from `TrShellEffect` is another attempt of the same shell (the token
    its kill was scoped with), so a deflected kill also deflects the debuff silently, a failed roll is not rolled
    again, and a survivor no kill attempt of that shell reached gets the shell's one roll there. Origin order (`BearRicochetRules.resolveOrigin`): an open
    `RangedOriginScope` (its unknown scope stays unknown, `isOpen()` added for this), else for blasts SparkStrength's
    `AttackOriginScope.currentBlast()` (`RoleKitBlastOrigin`, a direct call since the fusion; no blast = unknown), else for direct
    fire the killer's eye; unknown or within 0.3 blocks of the wearer is "not front". Scopes are pushed only where
    the origin is not the killer's eye: TR (blast centre), shuriken and crimson skull (position − velocity), the
    Magician puppet kill (puppet eye), the Wathe grenade (`GrenadeEntityOriginSmokeCarveMixin`, `@WrapMethod
    onCollision`) and the NR throwing axe (`ThrowingAxeRangedOriginMixin`); the revolver family, shotgun, USEC,
    Death Ray, Demon Hunter, the 狮身豪 fist (`sparkdlc:sphinx_hao_fist`, in `RANGED_REASONS` since 2026-11-17) and
    backblast (not in `BLAST_REASONS`) use the killer's eye, which is their muzzle. Effects: a glass hit (visor down + front, D4) writes a crack on the worn stack
    (`RysTVisorCracks`, delegating to WP2's `RysTVisorGeometry.nearestGlassPoint` + `RysTHelmetItem.addCrack`); the public `bear.rys_t.ricochet` or
    `bear.rys_t.visor_hit` at the helmet (volume 1.5 ≈ 24 blocks) with crit sparks (+ glass shards); S2C
    `sparkdlc:bear_rys_t_ricochet` (`RysTRicochetS2CPayload`: unit direction toward the origin or zero, glass flag)
    to the wearer only, which runs `RysTDazeClient`: a camera-only jolt away from the shot
    (`client/mixin/role/civilian/bear/RicochetDazeCameraMixin`, `tiltViewWhenHurt` RETURN) and a fading double-vision ghost of the
    world frame only (`RicochetDazeHudMixin`, `InGameHud.render` HEAD priority 900, before the default-1000
    `RysTVisorHudMixin`, so the visor frame and cracks stay crisp over it, all under the HUD and the TAIL Holy Flash;
    `RysTDazeGhostRenderer`, disables itself on any GL error), both scaled by vanilla Distortion Effects, no flash; listener-relative tinnitus
    and `BearHearingClient.muffle(MUFFLE_TICKS, MUFFLE_VOLUME)`.
  - Smoke carving at ranged sources (WP3, `RangedSmokeCarve`; visual only): `carveTunnel(…, 0.35)` on the revolver
    family (`GunShootPayloadSmokeCarveMixin` at the receiver's `recordItemUse`: eye to the entry on the target's
    lag-compensated boxes, or the server look ray clipped by blocks), the Demon Hunter (`DemonHunterShotSmokeCarveMixin`),
    the Magician puppet revolver, every shotgun pellet `Aim`, the AXMC polyline to its stop, the Death Ray and the
    backblast lane (r 0.5); `carveHole` at the Wathe grenade 3, firecracker 1.5 (`FirecrackerSmokeCarveMixin`, its
    only `discard()` in `tick`), NR bomb 3 at the carrier + 0.5 y (`BomberExplosionSmokeCarveMixin`, HEAD priority 900,
    before SparkTraits' Conscience-bomb cancel; no origin scope, so the bomb stays "at the victim"), potion shell
    `PotionBlastRings.half(size)`, Holy Flash 3, Mini Wither 1 and every vanilla `ServerWorld.createExplosion` = power
    (`ServerWorldExplosionSmokeCarveMixin`). SparkStrength's M67 and drone use `SparkRoleApi.carveSmoke`. The
    Wathe/NoellesRoles-facing selectors (and the 1050 / 900 priorities) are pinned on the shipped jar by
    `watheCommonMixinContracts` in `verifyUpstreamMixinSelectors`. The Savior pistol carves at its own `recordItemUse`
    with its shot tolerance. The Wathe receiver carves through `RangedSmokeCarve.widenedGunShot`: the target cap is the
    widen-only `SparkTraitsApi.getServerGunTargetRange` value (65, Niko 300), a widened cap is also the miss length,
    and a miss is block-clipped only up to `SmokeCloudService.tunnelReach` (2026-11-10).
  - Launcher (WP1, `bear/launcher/`, `client/role/civilian/bear/launcher/`, `client/mixin/bear/M32*`): anyone holding the M32A1 may
    use it (`OffMatchUse`; off-match shots fly and sound but never make a cloud). Use (main hand) only aims; the USEC
    scope-while-cooling wraps (`mixin/role/civilian/usec/ServerPlayerInteractionManagerUsecScopeMixin`, client
    `UsecRifleUseCooldownMixin`) also exempt the M32A1. Cursor loading `M32CursorLoading` (USEC Writer rule: the server
    writes every click it resolves, the client only creative-screen clicks through the probe `M32LauncherClient`
    installs): rounds on the cursor + right-click loads one (`M32Cylinder.load`), an empty cursor unloads the most
    recent one, a full cylinder answers FULL. Fire = C2S `sparkdlc:fire_m32a1` (`net.FireM32A1C2SPayload`, type in
    `BearNetworking`, receiver `M32FireService`; on the Control Expert stun, Seeker session, Rift occupant and Knight
    duel lists; cross-repo: SS `TaotieHeadRules`, SFA `AntiFastRoundRules`) with the click-time aim; the server
    validates `M32FireRules` (mode, holding, spectator, stun, Seeker, Kidnapper, Wraith, SparkTraits weapon block,
    cooldown, loaded), spawns the round from its own eye, then fires the cylinder (D8) and writes the 1 s cooldown
    through its exact floor writer `writeFloorExact`; empty = shooter-only dry click, no cooldown. `M32Ballistics`
    (pure, shared with the sight): 3.8 b/t (76 m/s), gravity 9.81/400, drag 0.998/tick, launch 0.1 below the eye; every
    scale mark (25-200 m) arrives before the 3 s fuse at level pitch (200 m in about 55 ticks). `SmokeRoundEntity` +
    `SmokeRoundFlight`: no damage and no vanilla hit handler (G1); arms after 4 blocks of path, an earlier impact
    bounces (damped, can come to rest), the first armed block/entity impact or the backup fuse bursts it through
    `SmokeCloudService.spawn` (stepped out of the surface) + `BEAR_SMOKE_BURST` + a puff; a match round is discarded
    unburst once the round leaves ACTIVE. `BearLifecycleService` sweeps loaded rounds at `ON_FINISH_FINALIZE`
    (`SmokeRoundEntity.discardAll`); a round alive more than fuse + 20 world ticks after launch
    (`SmokeRoundFlight.stale`, in memory only) missed ticks outside entity-ticking range and removes itself unburst.
    Client: `M32ScopeProfile` (M2A1 reflex: `drawsLens() == false` keeps the scope
    module from drawing a lens, PiP, rim or periphery; `hidesHeldItem() == false` keeps the hand pass; world zoom 0.8
    (1.25x) and look 0.8 in both scope modes; `drawReticle` is empty, so the crosshair is only hidden; the wheel is
    left to vanilla), the 3-D reflex
    aim (SIGHT-CONTRACT v2, 2026-11-06, owner rejected the 2-D reticle; TACZ technique, none of its GPL code; redone
    2026-11-11 at the owner's request: the round rail-shrouded M2A1 on a two-plate cradle, after the Milkor sight as
    Escape from Tarkov shows it, in the house pixel style. THE SIGHT STAYS AT THE SCREEN CENTRE AND THERE IS NO RANGE
    DIAL (owner 2026-11-11: "榴弹的刻度根本不需要调，直接让他们按刻度尺打就行", layout "中心直射＋下方刻度"): a round
    always leaves along the look, aimed or from the hip (`M32FireInput` sends the yaw and pitch at press time), the
    centre mark is that direction and the fixed range scale under it is the hold-over):
    `M32SightState` (aim progress p, 0→1 in 0.20 s while `M32ScopeProfile.isActive()`, 1→0 in 0.15 s, integrated over
    real frame time on every read, 0 at once with no launcher in the main hand, on a world change or disconnect),
    `M32SightPose` (pure maths: smoothstep ease, hand FOV lerp(vanilla, 32, ease), full aim `aimPose` = S·T(-E): the
    sight's axis is the view axis, the eye point the origin, scale 0.5, and the whole launcher shares that pose; eye
    (8, 21.5, 28.5) (a long eye relief, 24 behind the eyecup's rear face; at the 32° hand FOV the bore is a window of
    about 13 % of the aimed view's height, the eyepiece ring about 26 % and the three-eared rear plate about 44 %, and
    the world stays visible round it — owner 2026-11-06 "人家就是个红点"),
    window = the tube's open round bore (`WINDOW_SIDES` 16, inner apothem 1.25 = the 16 tube staves, z -4.0..4.5),
    reticle plane z -41.5 (70 from the eye), where the front aperture's image has apothem `RETICLE_WINDOW_APOTHEM`
    ≈ 2.69; reticle layout in model units from the axis: a 0.13 centre dot, left/right/top arms 0.22..0.55, stroke
    0.09, and the range scale: `scaleOffset(h, hand, world)` = 70·tan h·tan(hand/2)/tan(world/2) below the axis for a
    world-projection angle h, a tick 0.30 to the left of the stem and a label cell 0.30 high to its right (`tickRect`,
    `labelRect`, `stemRect`; `tickFits`/`labelFits` keep 0.04 to the bore's wall, and `markClear` drops a mark closer
    than a label cell plus a stroke to the one drawn above it, so a steep look thins the scale instead of stacking
    numbers); the blend lerps the anchor's image
    and the scale and slerps the rotation; the window test (`reticleInWindow`) projects the reticle's centre and the
    16 front-aperture corners through one clip matrix), `M32SightRenderer` and two client mixins after
    `M32ArmPoseMixin`. `client/mixin/role/civilian/bear/M32SightHeldItemMixin`: HEAD/TAIL of the first-person
    `HeldItemRenderer#renderItem(F…)` bracket the pass and capture the base `B` (hurt tilt + view bob; vanilla and Iris
    both call it), and a `@WrapOperation` on the single `ItemRenderer#renderItem(LivingEntity…)` call inside
    `renderItem(LivingEntity…)` (Wathe's AFTER hand-particle inject on that call, SparkTraits' Last Stand and
    SparkStrength's skateboard HEAD cancels keep working) answers only for the renderer's own `mainHand` reference; at
    p > 0 it draws `item/m32a1_body` and `item/m32a1_sight` at the one pose `blend(hipPre·D·T(-0.5), aim)`
    through the public `ItemRenderer#renderItem(…BakedModel)` in the vanilla first-person mode,
    the stack pre-multiplied by `hipPre⁻¹·target·T(0.5)·D_model⁻¹` (`hipPre = B⁻¹·S` at vanilla's draw), then the reticle:
    full-bright quads on `RenderLayer.getEntityTranslucentEmissive` from the one atlas
    (`textures/entity/bear/m2a1_reticle.png`, 128 × 128 with linear filtering and its colour baked in: a solid red
    patch for every bar and the eight labels "25".."200" as 5 × 7 pixel digits at 2x, cells per
    `M32SightPose.ATLAS_*`), depth tested, never depth written, alpha
    smoothstep(0.75, 1, p), skipped unless its centre's projection through the bound hand projection × model-view × `B`
    lies inside the projected front window: the centre mark, then for every `M32Ballistics.scaleMarks()` range
    (25..200 m, 25 m apart) whose tick fits the bore a tick and its label at
    `scaleOffset(M32Ballistics.holdoverRadians(interpolated look pitch, range), this pass's hand FOV, live world FOV
    (`ScopeGameRendererInvoker`))`, i.e. where the shooter sees the round at that range, so the scale is exact at any
    pitch and FOV option, and last the stem down to the lowest tick drawn. At the default FOV 70 the bore shows 25,
    50 and 75 m (0.84 / 1.58 / 2.39 units; 100 m at 3.22 is outside); FOV 90 adds 100 m and FOV 110 125 m, FOV 60
    shows 25 and 50 m and the minimum FOV 30 only 25 m; past the last mark the shooter raises by feel. Anything missing
    (either extra model, an unusable matrix, no base) declines before drawing and vanilla's call runs; p = 0 always
    runs vanilla's call unchanged. The server, which takes the payload's aim as the launch direction from its own
    eye, is unchanged.
    `client/mixin/role/civilian/bear/M32SightFovMixin` (`@ModifyReturnValue` on
    `GameRenderer#getFov`): `changingFov == false` (vanilla `renderHand`, Iris `HandRenderer.setupGlState`) becomes
    `M32SightState.handFov` (exactly the original at p = 0); the world projection passes through. The two halves are
    added in `M32LauncherClient`'s model plugin and fetched through `FabricBakedModelManager`; body ∪ sight ∪
    {`m2_lens`} equals the full model element for element (same textures and display block). Art (sight v7 and
    launcher v3, 2026-11-11; the owner found the first, 16 to 32 px per unit pass too realistic): HOUSE PIXEL STYLE,
    one texel per model unit with flat fills and single-pixel accents, like the USEC rifle; no lettering, bolts or
    fine rail teeth. The launcher's own elements use `#0` = `item/m32a1` (128 × 128): an olive-tan MSGL after the
    Tarkov/Milkor M32A1, i.e. six octagonal chambers at 60° round a core between octagonal front and rear plates (drum
    axis (8, 10.5), the 12 o'clock chamber on the bore (8, 13.5)), a handguard with striped rails and a ribbed
    foregrip, the round top tube carrying `top_rail` (x 7..9, y 16..17, z -2.5..3.5: the block the cradle clamps),
    receiver, trigger group and grip, and a black buffer tube with a collapsible stock; octagons are four slabs
    (flat, upright, ±45°) that draw only their flats and caps. Every `m2_*` part uses `#1` = `item/m32a1_m2a1`
    (128 × 128). `m32a1_body` = launcher + the fixed cradle (`m2_clamp`, the two rail jaws, the left and right side
    plates `m2_plate_*` with a riser and a dotted range scale on the rear edge, and the `m2_plunger`); `m32a1_sight` =
    the rest about the sight axis (8, 21.5) (the split dates from the removed range tilt; it stays because the aimed draw must not carry the lens): four 16-stave rings (`m2_tube_*` the bore, `m2_bell_*` the objective
    bell, `m2_ocular_*` the eyepiece, `m2_cup_*` the rubber eyecup), the 4 × 4 shroud with striped top/left/right
    rails and four `m2_shroud_corner_*` posts that close the corners between the round tube and the square shroud
    (seen along the axis nothing but the bore is see-through; owner 2026-11-11 spotted the gaps), the three ears round
    the eyepiece (`m2_ear_top`, `m2_ear_right`, `m2_ear_left`) with the `m2_nv_column` toggle under it, the battery
    cap, the keel between the plates with its `m2_pivot_lug` (under the pivot, 1/32 above the clamp, so the slot under
    the keel is not a tunnel along the axis) and the white range pointer on the left (its link stays 3/16 behind the
    left plate). Plain boxes carry all six faces (an omitted face that only abuts air shows the world through its box
    under perspective); `M32SightModelTest` pins no see-through silhouette holes but the bore and no floating element.
    `m2_lens`, the red objective, is one muzzle-facing quad that exists only in the full model (`item/m32a1`: the hip
    and every other 3-D draw), so nothing can ever sit in the aimed window.
    `M32Hud` (owner, 2026-11-06, option B 跟随枪身: the readout badge rides the held
    launcher in first person. `M32BadgeAnchor` holds the only two anchor points, in sight model space (hip = the top
    rail's top centre (8, 24, 0) on the v7 rail, aim = the sight's visible right silhouette at the eye height, on the v7 art
    the right ear's outer edge (11, 21.5, 3.25); UPDATE BOTH WHEN THE SIGHT MODEL CHANGES, the maths never
    names them); `M32SightRenderer` projects both points through the launcher's one pose
    with the hand pass's clip matrix (hand projection x model-view
    x base) at every main-hand draw, p = 0 included (`captureHipAnchor`), lerps the two by ease(p) and stamps the frame
    id that `WorldRenderEvents.START` advances, so `M32BadgeAnchor.current()` is never stale. `M32Hud` follows the
    anchor with a time-based exponential smoothing (`M32HudRules.follow`, τ 0.1 s; snap on the first frame or a jump
    over w/3), centred above it with its bottom 18 px up at the hip and 10 px right of it, vertically centred, at full
    aim (placement lerped by the same blend), clamped to a 4 px margin and above `h - 45` (`followBadge`), with a 1 px
    leader in the BEAR olive at 65 % from the badge's nearest edge midpoint to a 5x5 hollow ring on the anchor
    (`leader`). No anchor this frame (F5, hidden hand, the launcher not drawn, a declined aimed draw) falls back to the
    slot badge above the launcher's hotbar slot, only while it is in the main hand, like the Ceremonial Sword badge;
    the bottom-right corner row is gone, so no corner row stacks against it. The 6-chamber icon from
    `textures/gui/bear/m32_chambers.png`, then the count on one translucent dark plate `PLATE_COLOR` (2 px above the
    count down to the badge's bottom) with the cooldown bar under the count; there is no range line (owner 2026-11-11:
    no dial); pure layout `M32HudRules.badge`: centred on Wathe's slot centre `w/2 - 80 + 20·slot`, clamped, the text
    column is the count's width, bottom on the selection frame's top row `h - 23`, so the count sits on Wathe's cooldown-number line
    `h - 35` and the bar on the sword's pip row `h - 26`; lifted to `h - 41` above Wathe's stamina row only when that
    row is drawn under the badge, i.e. hotbar keys 5-9 with the vanilla font), `client/mixin/role/civilian/bear/M32CooldownNumberMixin`
    (`@WrapOperation` on the one `drawTextWithShadow` in Wathe's `CooldownRenderer#renderHud`: skipped exactly while
    `M32Hud.isShown`, since the badge shows the cooldown and the number would sit under the count; never cancels the
    method, so `GrandWitchSwordCooldownMixin`'s HEAD inject is unaffected; pinned in `verifyUpstreamMixinSelectors`),
    `M32FireInput` + `M32InputMixin`/`M32MacControlClickMixin` (the launcher's input scheme), `M32ArmPoseMixin`
    (CROSSBOW_HOLD at priority 1600 like the launcher; the art's hold lives in `m32a1.json` display transforms: the
    owner-approved first-pass art, restored 2026-11-06, with only its third-person entries re-solved so the pistol grip
    sits in the dominant fist, the butt on the shoulder beside the head, the bore level and toed in 5°, scale 0.5;
    the support fist stays ≈0.8 block short of the vertical foregrip, which no vanilla `ArmPose` reaches),
    `SmokeRoundEntityRenderer` (`ProjectileModels`, scale 0.6; launch hide = vanilla's age < 2 within 3.5 blocks, but
    measured camera to the interpolated round like the Ninja hook head, since a 3.8 b/t round leaves vanilla's
    feet-to-tick-position sphere on its first tick), `InventoryIconSwapModel` (2-D icon in GUI/ground/frames, shared with USEC).
  - Headset slot (WP4, E1, design A; `headset/`): `HeadsetSlot` is a real slot that
    `mixin/role/civilian/bear/HeadsetPlayerScreenHandlerMixin` appends to every `PlayerScreenHandler` on both sides (handler index
    46, after vanilla 0..45), backed by `HeadsetInventory` (a live one-stack view of `HeadsetSlots`, not a
    `PlayerInventory`, so SparkFactionAPI's two-row rows 27-35 and every 0..40 loop ignore it). `canInsert` =
    `HeadsetSlots.accepts`, max 1, empty sprite `sparkdlc:item/empty_slot_headset` (block atlas, art package); on the
    client it is enabled only on a confirmed SparkWitch server. Shift-click: the same mixin routes an accepted item from
    9..45 into the empty slot (`HeadsetQuickMove`); vanilla's last branch already moves 46 back to 9..44. Creative:
    `mixin/role/civilian/bear/HeadsetCreativeActionMixin` (TAIL, server thread only) applies a creative write to
    slot 46 when it clears it or holds one accepted item (vanilla accepts only 1..45). Right-click in hand
    (`HeadsetSlots.insertFromHand`, earplugs and ComTac `use`) moves one item into the EMPTY slot, server write only;
    the earplugs play `bear.earplugs.insert` to the wearer only, the ComTac stays silent. Screens: vanilla survival
    (77,44) and creative tab (127,20, `client/mixin/role/civilian/bear/HeadsetCreativeScreenMixin` moves the slot's
    `CreativeSlot`) draw a vanilla `container/slot` frame (`client/headset/HeadsetScreenFrames`); Wathe's limited
    inventory shows it, for every player, as a dark slot square in a grey outline showing that empty sprite at the bottom of
    the 装备 panel's slot column (`client/inventory/armor`). Round reset
    (`HeadsetLifecycle`), Wathe's join-time inventory wipe (`mixin/role/civilian/bear/HeadsetWatheInventoryWipeMixin`, right after
    the `PlayerInventory.clear()` in `GameFunctions.teleportPlayer`'s server-thread lambda; a living survival rejoin
    into a running round never reaches it) and BEAR death clean-up empty it. The creative write applies only when
    handler slot 46 is a `HeadsetSlot`. The ComTac keeps the Blind strip rule.
  - Hearing (WP4, `client/role/civilian/bear/hearing/`): `BearHearingClient.factor()` is the local player's gear factor (on a
    confirmed server) times the WP3 ricochet muffle envelope (`BearMuffleEnvelope`: longer/deeper call wins, 10-tick ease
    back, floor 0.05). `BearHearingSoundRules` scales every category, MASTER and MUSIC included (owner Q2 "全部");
    `EXEMPT_SOUND_IDS` are never scaled. `mixin/role/civilian/bear/HearingSoundSystemMixin` multiplies the gain at the Holy Flash seams
    (gain only, never range). It also raises `AL_MAX_GAIN` on scaled sources to 1.5 so the earplugs really amplify
    (owner Q1 "可以", proven by `BearHearingOpenAlTest` on OpenAL Soft 1.23.1), failing closed to a clamp at 1. The
    re-volume push is gain-only: while `BearHearingClient.isGainOnlyPush()` the mixin replaces vanilla's stop-at-0
    source action in `SoundSystem.method_19754`, so silent always-play loops are never stopped. Voice:
    `BearHearingVoiceReceiver`, reached through `voice/ClientVoiceReceivers` after Holy Flash, scales incoming
    Simple Voice Chat audio from a volatile per-tick snapshot, with a soft limiter above 1.
    Invisible barriers block smoke by their collision like any block (`WorldSmokeBlockView.BARRIERS_PASS_SMOKE`
    false, owner Q5 "挡").
  - Smoke tunnels (WP5): `carveTunnel(world, from, to, radius[, shooter UUID])` clips the segment to each live cloud
    box it crosses, grown by the radius plus `SmokeTunnels.CLIP_MARGIN` 2 (the visible warp band; one capsule per cloud,
    touching ones joined up to 95 blocks; nothing sent when it crosses none), merges a near-duplicate into a recent
    wider tunnel, allows 4 rays per shooter per 10 ticks (origin half-block when no shooter, so WP3 should pass the
    shooter's UUID) and 16 tunnels per world (oldest dropped, counted apart from the 32 blast holes). `SmokeHole` gained an end point (the
    6-argument constructor is the sphere; `isTunnel()`), and `sparkdlc:bear_smoke_hole` appends 3 doubles only for a
    tunnel, so blast holes keep their old bytes and an old body still decodes. Timeline (`SmokeTimeline`): a bullet
    tunnel lives 30 ticks (open 10, radius shrinks over 20, edge 0.2); radius ≥ `BLAST_LANE_RADIUS` 0.5 (the potion
    backblast) lives like a blast hole. Client: tunnels are never baked into the volumes (too thin for half-block
    cells, and no re-upload); `SmokeVolumes.tunnels()` hands the newest 16 live ones of the prepared tick to the visible
    march (applied at the unwarped sample point), the outline occlusion march (identical GLSL block, pinned by tests)
    and the CPU `opticalDepth`, each culling them per pixel or per query. While the billboard fallback runs (with or
    without a shader pack) the client drops tunnels (`SmokeVolumes.showTunnels`), so outlines stay as closed as the puffs look. Whole-tick hole
    ages are taken in `long` (`SmokeTimeline` long overloads), exact at any world time. Each volume cycles through 3
    textures so a per-tick upload never writes a texture an in-flight frame still reads. `SmokeCloudService.tunnelReach`
    (read-only) is the distance along a ray after which no live cloud can be carved. A cap eviction keeps every cell
    that still shows smoke, including open-sky cells inside their own fade; only cells whose fade ended are dropped.
  - Client hardening (audit 2026-11-10): both shader loaders (`render/SmokeProgram` for `shaders/bear_smoke/*`,
    `occlusion/SmokeGlProgram` for `shaders/smoke/*`) read from the mod container, never the resource manager, so a
    resource pack cannot replace a smoke shader. `SmokeViewTargets.bindComposite` attaches the world colour texture on
    every bind; never cache a framebuffer by a vanilla target's texture name, because a resize reuses the name.
    `SmokeNetworkClient` releases `SmokeVolumes` when a remove/clear packet leaves no cloud.
    `client/role/civilian/bear/smoke/SmokeTargetOcclusion` (owner 2026-11-10) is the one "does smoke hide this target from the local
    viewer" query for HUD target hints and SparkWitch's own label raycasts: players and corpses are answered by
    `occlusion/SmokeLabelOcclusion` (optical depth ≥ `HIDDEN_OPTICAL_DEPTH` to where the look ray enters the 0.3-grown
    box), a Magician puppet, Raven Form crow or Seeker device by the same rule; with no cloud it returns its input.
    `mixin/role/civilian/bear/SmokeCrosshairHintMixin` (three entries in `watheClientMixinContracts`) filters Wathe's gun, knife and
    bat hint reads in `renderCrosshair`; the AXMC, Hunter shotgun, Taser, Shriek Gun, Clock, Swordfish, M1903A4 and
    cross-sword hints and the witch / Team Jiahao cohort labels ask the same helper. `SmokeRoleNameRaycastMixin` runs at priority
    1100, after the puppet widening. Presentation only: never ask it from a selector a shot, stab or packet is built
    from. SparkStrength's own HEAD-cancelled crosshairs (Serial Killer pistol, Morphling reagent, Professor serum) are
    not covered.
  - Smoke a device cannot draw (2026-11-24: a phone player's GL translation layer over OpenGL ES drew no smoke and no
    outline mask, without one exception, so they saw through smoke, instinct included). Detection, in order:
    the Display-page setting `smokeRendering` (`SparkDlcClientConfig.SmokeRendering`: `auto` default, `volumetric`,
    `simple`); `auto` resolves to simple smoke on Android (`ANDROID_ROOT` or `/system/build.prop`) or when
    `GL_RENDERER` / `GL_VERSION` name a GLES layer or mobile GPU (`client.render.MobileGlProfile`), because
    there the march can fail with no GL error at all (Sodium requests a no-error context; an R32F `GL_LINEAR` target is
    silently incomplete without `OES_texture_float_linear`). Simple smoke skips the ray march, pack or not. Elsewhere
    every GPU smoke pass is bracketed by `SmokeGlErrors.drain()` / `check(stage)` until its first clean pass, and a
    density upload's GL error makes `SmokeVolumes.uploadFailed()` true until `releaseAll` (the ray march fails into its
    backoff; the outline occlusion fails that pass closed without marking itself broken). The billboard fallback
    (`shaderpack.SmokeBillboards`, vanilla `entity_translucent`) now also runs without a pack: `SmokeShaderPackWiring`
    latches it at each main-view START while simple smoke is on, under a pack while
    `SmokeShaderPackBridge.primaryHealthy()` is false, and without a pack until `SmokeRenderer.proven()` (a march and
    composite finished with no exception and no GL error since the last reset or failure; the first smoke frame of a
    session draws both). `SmokeEntityOcclusion` now runs with or without a pack: the per-tick `hasOutline` veto (all 5
    points at `HIDDEN_OPTICAL_DEPTH`, 3 of 5 while the fallback runs), and, only while the fallback runs, `hidesBody`
    (`SmokeBodyCullMixin` at `EntityRenderDispatcher#shouldRender` RETURN when vanilla said true, with the asking
    render's camera): a living entity or corpse whose 5 points are all at optical depth 4 or more
    (`SmokeVolumes.opticalDepthAtLeast`, early exit) is not drawn. Never beside the ray march, because the CPU depth
    ignores the march's noise erosion. CPU only; never asked for a shot, stab, packet or the server's line of sight.
  - Spectators see through smoke (2026-12-03): `client/role/civilian/bear/smoke/SmokeSpectatorSight` exempts a local
    player who sees spectator information (Wathe's `canSeeSpectatorInformation`: spectator or creative and not
    playing-and-alive, read through `LocalViewerSnapshot`) from every smoke occlusion: the `SmokeEntityOcclusion` sets
    stay empty and `hidesBody` answers false, `SmokeOutlineMask` does not arm (its coverage stays set for
    `SmokeHeatMask`), and `SmokeLabelOcclusion` returns its predicate, so labels and hints agree with the outlines.
    Living participants in spectator mode (Rift Gate occupants, a feign-dead Fiend) stay covered by the 2026-11-05
    rule. The smoke is still drawn for them.
  - Thermal heat mask (WP5, for SparkStrength's Undercover thermal, S4/Q6): `SmokeHeatMask` (the entries of the dissolved `client.api.BearSmokeViewApi`; called by `UndercoverThermalSmoke`)
    `maskHeatTarget(color, depth, w, h)`, `drawHeatHaze(color, depth, w, h, heat)` (`DEFAULT_HEAT_HAZE` 1.0: owner Q6 "一坨亮白", smoke as hot as a body) and
    `heatSmokeRect(w, h)`, called right after SS draws its bodies (body depth makes it exact, world depth fails
    closed). `occlusion/SmokeHeatMask` marches the whole smoke rectangle of the pass once (the outline mask only marches
    outline regions), then `smoke/heat_mask.fsh` scales the heat by the outline visibility at each pixel's depth
    (blend dst·v) or adds `heat·(1 − v)` with MAX, through a private framebuffer holding only the caller's colour
    texture; all GL state is restored. A false mask (bad arguments, outside a world render, GL failure) means SS must
    hide the heat inside `heatSmokeRect` (SparkWitch already tries to clear it); a failing haze only returns false. The
    whole heat texture must show the pass's whole view. Pure rules in `SmokeHeatMath`. `SmokeOcclusion.NEVER` is 32768
    (2^15): it must be exactly representable in the `GL_RGBA16F` occlusion texture, since the shaders test `>= Never`
    (65000 read back as 64992 and painted sky inside the smoke rectangle white).
  - Open: the cross-repo seams (WP6: SparkStrength thermal mask + M67/drone carve + Taotie list, SparkFactionAPI
    safe time, SparkAssist guide).
- `client/role/civilian/usec/`: the USEC rifle client, registered once by `UsecClientModule` in this order: `ScopeClient.register()`,
  `UsecHudClient`, `UsecAttachmentClient`, `UsecImpactClient`, `UsecRifleModels`, `UsecBoltSwayClient`,
  `UsecBoltWatchClient`. Presentation
  and intent only: the server decides every shot, attachment and scope flag.
  - Fire input (`UsecFireInput`, `UsecFireLatch`; `client/mixin/role/civilian/usec/UsecRifleInputMixin` copies the launcher seam): a
    fresh attack press with the rifle in the main hand sends `sparkdlc:fire_usec_rifle` with the press-time aim,
    scoped or from the hip. Attacking and mining are swallowed, and held keys never fire. The recoil kick is camera-only
    (`UsecRecoil`, `UsecRecoilCameraMixin` at every return of `GameRenderer.tiltViewWhenHurt`).
    Hip-fire gaps (2026-10-09): on macOS `UsecMacControlClickMixin` keeps a Ctrl + left press with the rifle (no
    screen) a left press, uncounted (releases stay vanilla's), and `requestFire` first flushes a same-tick hotbar slot,
    as `interactItem` does for Wathe's revolver. Both run on the neutral seams shared with the launcher and the Death Ray
    (2026-10-11, see `client/input/`): `UsecFireInput.keepsMacLeftPress` asks `MacControlClickRules.keepsLeftPress` with
    the rifle as owner, and the flush goes through `client/mixin/input/SelectedSlotFlushInvoker`. The mixin stays the
    AXMC's own chained hook.
  - Target crosshair (owner 2026-10-09, revolver parity): `client/mixin/role/civilian/usec/UsecCrosshairMixin` chains one more
    `@ModifyExpressionValue` on Wathe `CrosshairRenderer.CROSSHAIR`. Every rule lives in the pure `UsecCrosshairRules`
    (it mirrors the server pick, so a change there must follow); `UsecCrosshairTargeting` only gathers inputs. An armed
    AXMC at the hip (main hand, off cooldown, chambered, not scoped; no role gate) lights it when the server's aim ray,
    cut at the first block (round reach × Marksman, no penetration or drop), enters the current box, grown by
    `UsecRules.HIT_MARGIN`, of a visible player (never self or an active Wraith) or a live visible Magician puppet.
  - Scope (`UsecScopeInput`, `UsecZoomState`, owner 2026-10-08): a continuous 1×–6× variable scope on the generic
    `client/scope/ScopeVariableZoom` (`UsecRules.ZOOM_MIN/MAX_MAGNIFICATION`). While scoped every wheel event zooms
    (`UsecScopeProfile.onWheel` consumes it, so the hotbar never changes; unscoped the wheel is vanilla's): each notch
    multiplies the target by 6^(1/10) ≈ 1.196 (`ZOOM_NOTCHES_END_TO_END` = 10, geometric so every notch changes the view
    by the same share; fractional trackpad deltas move it proportionally), and the shown magnification eases toward it
    in log space with vanilla's 50 ms FOV half-life, frame-rate independently and without overshoot. Starting to raise
    the rifle while sneaking (Shift + right-click) jumps to the end more wheel notches away (≤ √6 ≈ 2.45× → 6×, above →
    1×); `client/mixin/role/civilian/usec/UsecScopeInputMixin` (`handleInputEvents` RETURN) applies it before `GameRenderer#tick`
    samples the zoom, and since the scope is only opening it lands at once and the scope-in ease shows it. The scope
    reopens at the last magnification (scope releases, death and respawn keep it); `UsecZoomState.observeRound` resets it
    to `ZOOM_ROUND_START_MAGNIFICATION` (4×) when the client sees Wathe's game leave INACTIVE (a round begins; the first
    observation of a connection counts as idle, so a mid-round join also starts at 4×) and on disconnect. Each change of
    the actually scoped state (`UsecScopeProfile.isActive()`: the `client/scope` view gate with the USEC profile, so
    never in third person or with a screen open) sends `sparkdlc:usec_scope`, which drives the glint; the
    magnification never leaves the client. `UsecScopeProfile` feeds `client/scope`; zoom (FOV × 1/magnification),
    sensitivity, the recoil scale and the Full-Screen Zoom periphery blur (`ScopeRules.peripheryBlurFor`: none at 1×,
    where an LPVO is used with both eyes open, full from 3× up; owner 2026-10-08) follow the shown magnification.
  - Reticle (`UsecReticleGeometry`, `UsecReticleRenderer`): code-drawn in framebuffer pixels. The owner's R2 tactical
    tree is the default (`UsecReticleStyle.DEFAULT` = `TACTICAL`); R1 `MIL_DOT` is calibrated at the top 6×. The AP
    holds (100-200 blocks) are atan(`UsecBallistics.apDropAt`/d) at the frame's real projection FOV, with the shooter's
    SparkTraits Marksman multiplier, so R2's marks stay at true angles at every magnification, mid-ease included.
    The trunk's hashes (1-16 mrad) cross the line like the top arm's (owner, 2026-11-11; the spec sheet's left-only
    hashes read as half missing).
    Low-magnification level of detail (2026-11-11, "1× 时很多点挤在一起"): R2 shrinks with the zoom while strokes and
    digits keep their pixel size (1 mrad is 0.77 px at 1×, 1080p, 70°), so a mark is drawn only where it clears its
    neighbours, by framebuffer pixels times the stroke scale and never by magnification: 1-mrad hashes from 2.5 px
    pitch and only the 5-mrad majors from 6 px per 5 mrad (`hashStepMrad`), a ladder bar 2 clear rows below the dot
    and 3.5 px from every bar that outranks it in `R2_LADDER_PRIORITY` (200, 150, 100, 175, 125; shown or not, so
    zooming in only ever adds bars), the ranging brackets from 9 px column pitch. A ladder label keeps its outlined
    digits off the wire's hashes and posts, the brackets and every other label (`Builder.keepOut` boxes): own side,
    then the other, then up to 2 px lower while it stays nearer its own bar than the next, else the bar stays bare.
    Label placement compares unrounded positions (`exact`, `floor(exact) == px`), never two rounded pixels, so a
    label cannot blink while the zoom or the FOV eases. At 1× that leaves the wire, posts, dot and the 150/200 bars;
    from about 3.5 px/mrad (4× at 1080p) the layout without Marksman is exactly the spec sheet one (with Marksman the
    first bar sits under the wire's hashes, so its label is lowered or left out instead of drawn over them). Hashes
    and bars never move, and the wire, posts and dot are never thinned.
  - Ammo HUD (`UsecAmmoHud`, `UsecAmmoHudRules`): a role-owned bottom-right `HudRenderCallback` line (chamber »
    [magazine] · 消音 and a magnification tag; no cooldown bar: owner 2026-12-09, item cooldowns left the bottom-right
    corner, which shows active-skill cooldowns only; the item's cooldown stays on its hotbar slot, so the 2 px bar
    under the chamber slot is gone and the line never shows the rifle's cooldown; the chamber slot's `拉栓中` is the
    chamber's state, not a cooldown readout, and stays; the tag shows the shown magnification to one decimal, `3.4×`,
    dropping `.0` for whole numbers, `4×`, and the row's placement reserves the widest form so it never jumps while the
    zoom eases), shown to any holder of the rifle in the main hand (owner, 2026-11-05; the role is never read): a
    live participant of an ACTIVE round while Wathe's HUD shows, an off-match holder (`OffMatchUse` PRESENTATION)
    always, a dead participant or spectator never; F1 hides it; never in the witch skill panel. `拉栓中` comes only from
    the `UsecCooldowns` classifier read through
    `UsecBoltWatchClient.status` (exact entry ticks plus bolt evidence), never from the interpolated cooldown share, so
    it cannot flicker, and a short forced lock keeps the chamber token. A shot's `拉栓中` waits for its
    slot update, up to about a server tick after the cooldown packet (the fired round shows until then).
  - Glint (`UsecScopeGlintRenderer`, `UsecGlintRules`): an `AFTER_TRANSLUCENT`, screen-blended S1 flare on other
    players, from the synced `UsecPlayerComponent.scoped`, with a 6–35° cosine smoothstep and block-raycast occlusion.
    It is hidden in the Blind view (`BlindClientGates.hidesEntity`) and for self, the camera entity, invisible, Wraith
    or spectating players.
    PiP draws it in both passes, sized via `ScopeClient.screenPixelsPerNdcY`, so the lens matches Full-Screen Zoom.
    It sits on the optic's objective lens where the pass actually drew it (`UsecScopeLensAnchors`, owner 2026-10-21),
    so it rides the walk bob, sneaking and body yaw. `client/mixin/role/civilian/usec/UsecScopeLensPlayerRenderMixin` opens a holder
    at `PlayerEntityRenderer#render` HEAD/RETURN for a scoped player. `UsecScopeLensItemRenderMixin` reads that
    player's own main-hand rifle matrix in a third-person hand mode, right after `ItemRenderer#renderItem`'s single
    −0.5 shift, and maps the lens face centre `UsecGlintRules.LENS_MODEL` (8, 14, 10) of every `axmc*` model
    back to the holder's render origin. Any outer pass transform cancels. `WorldRenderEvents.START` clears the map,
    so a rifle not drawn in this pass (culled, held items hidden, a substituted item) shows no glint. Move
    `LENS_MODEL` when the objective moves.
    - Look (owner 2026-10-21, look A "anamorphic"): one 128×128 premultiplied atlas whose cells are
      `UsecGlintRules.Cell`. FLARE holds a white-hot core the size of the lens glass (0.04 blocks, clamped to 2.8–7 px
      at 1080p) and a small warm halo with a faint violet coating ring; its quad is 2.8 cores. STREAK is one thin
      screen-horizontal ray. SPIKE is the screen-vertical ray, stored lying down and empty in A.
    - All three quads share one buffer and one draw. Rays run 26–36 px half length, longest on a far target (about
      70 px across at 64 blocks), so the glint stays readable far away and stays on the optic up close. Their quads are
      8:1 like their cells, so texels stay square. Every size comes from the projected px per block, so zoom reads as
      nearer and PiP keeps matching Full-Screen Zoom. The twinkle is 90–100 % brightness plus 88–100 % ray length.
    - Brightness rides the vertex RGB only, and the vertex alpha stays 255, because `position_tex_color` discards
      alpha < 0.1: a fading alpha cut a moving hard ring into the old halo. The texture's alpha is max(rgb), but at
      least 26 wherever any colour remains, so that discard edge only ever cuts black.
    - The generator `docs/plans/usec-glint/GlintTextures.java` is local and ignored. It writes look A into the
      resources and, given a folder, the four-point (B) and pixel-sparkle (C, `blur: false`) looks. Switching looks
      is a texture and mcmeta swap.
  - Pose: `UsecRifleArmPoseMixin` (priority 1600) gives `CROSSBOW_HOLD` both from the hip and while scoped (plan
    D15) whenever the shown stack is the rifle. The shown stack is the single `getStackInHand` result after Wathe's
    held-item substitution. A `@ModifyVariable` at the STORE of vanilla's only `ItemStack` local reads it into a
    `@Share` flag. An expression hook on the same call would sit inside Wathe's, because the later-applied handler
    is the inner one.
    - The answer comes from a `@WrapMethod` on `getArmPose`. It sits inside the Blind gate's priority-2000 wrapper,
      so Blind viewers still get EMPTY, and outside two cancellable TAIL injects: Wathe's bat pose (priority 1000)
      and NoellesRoles' Jester Moment pose (priority 1500). For the AXMC it replaces only vanilla's plain `ITEM`
      answer; a deliberate inner pose passes through, so during the viewer's Jester Moment the bat pose
      (`CROSSBOW_CHARGE`) wins and the USEC looks like everyone else (owner 2026-10-08, the same rule as the
      launcher). Any other item passes through unchanged.
    - Why a wrapper: the rifle's use action is NONE, so vanilla always ends at the final `return ITEM`. A
      `@ModifyReturnValue(RETURN)` is not woven there next to those TAIL injects (exported class, 2026-10-08), so the
      old hook never fired in game.
    - `PotionLauncherArmPoseMixin` uses the same wrapper and ITEM-only rule (Potion Gunner, third-person pose).
  - Model: `UsecModelPredicates` registers the rifle's
    `sparkdlc:usec_magazine` and `sparkdlc:usec_suppressor` predicates, and `sparkdlc:usec_loaded` on a loose
    magazine (owner, 2026-10-07): `models/item/usec_magazine.json` is the empty magazine and overrides to
    `item/usec_magazine_loaded` (brass round on top) once it holds a round. `UsecRifleModels` registers a
    ModelLoadingPlugin (Vendetta knife precedent) that wraps the top-level `sparkdlc:axmc#inventory` model and
    the three override targets (`item/axmc_no_mag`, `item/axmc_suppressed`,
    `item/axmc_suppressed_no_mag`) in the shared `client/render/model/InventoryIconSwapModel`.
    - GUI, ground and item frames draw the 2-D `item/axmc_icon` / `item/axmc_suppressed_icon`; every held
      context draws the 3-D AXMC element model.
    - The 3-D model (owner, 2026-10-08: "more faithful to the AXMC, and to a 1–6× scope") is the AXMC .338 LM with a
      1–6×24 LPVO after the EOTech Vudu, in the owner's tan colourway (tan chassis; black barrel, bolt, optic and
      furniture). At about 25.6 mm per unit it has:
      - an AI double-chamber brake or the 3×3 suppressor can;
      - a plain heavy barrel and a 15-unit octagonal forend tube with KeySlot slots;
      - a polymer handguard with a hand stop, and a continuous top rail;
      - a 5-round magazine, a 2.5-unit bolt knob and the bolt shroud;
      - a solid AX folding stock that folds to the right: knuckle on the right, cheek riser on posts, monopod rail,
        length-of-pull spacers.
      The 10-unit optic has a 2-unit tube, a 2.5-unit objective and a 3-unit ocular, low capped turrets with
      illumination on the left, and a magnification ring with a throw lever, on a one-piece cantilever mount.
      The grip (z 19..22), the forend's support-hand section (y 7.5..10.5 behind z -1) and every display transform
      are unchanged from the 2026-10-07 model; the tube only grew forward.
      The four variants, the 64×64 atlas and both icons are generated by the archived
      `usec-art-2026-10-07/art/rifle-axmc-lpvo/scripts/build_all.py`. Its `ui/rifle_art.py` and `ui/emit_java.py`
      write `UsecAttachmentRifleArt` on the U2 anchors.
    - `models/item/axmc.json` picks its variant from those two predicates. Its self-referencing override keeps the
      base for "magazine in, no suppressor".
    - The base resource `item/axmc` is never wrapped, and no model may use a wrapped id as `parent`.
    - A missing or non-`item/generated` icon falls back to the 3-D model.
  - Attachment screen (`UsecAttachmentScreen`): a plain `Screen` in the owner-picked U2 "field manual blueprint" style
    where magazines are changed (besides the cursor magazine swap above), with one button per `UsecAttachmentAction`
    (geometry `UsecAttachmentLayout`,
    400×260, scaled down only on small GUIs; paint `UsecAttachmentPaint`; rifle line art `UsecAttachmentRifleArt`;
    button predictions `UsecAttachmentModel`). It draws its parent inventory behind it, returns to that inventory on Esc
    or the inventory key, closes fully during a Wathe fade or on death, and names the rifle by its item display name
    (AXMC). `UsecAttachmentClient.tryOpen` opens it on an empty-cursor right press (PICKUP, button 1) on a rifle in the
    player's own inventory, resolved to the inventory index (0-35, 40) by `UsecAttachmentModel.ownInventoryIndex`: a
    `PlayerScreenHandler` slot, or (owner, 2026-10-07) a creative inventory-tab slot read through the player handler
    slot it wraps (`client/mixin/role/civilian/usec/UsecCreativeSlotAccessor` on `CreativeInventoryScreen$CreativeSlot.slot`; the
    wrapper's own index is its handler position, 36 for hotbar 0). Containers, the creative item list and the other
    creative tabs' hotbar row never open it: while the screen covers the creative screen, vanilla routes the server's
    non-hotbar slot updates (sync id 0) into the creative handler, whose inventory-tab slots delegate to the player
    inventory but whose other tabs hold the item grid. Actions still go through `sparkdlc:usec_attachment`, whose gate
    never reads creative. Callers: `client/mixin/role/civilian/usec/UsecLimitedInventoryRifleClickMixin`, a
    `@WrapOperation` on `onMouseClick` in Wathe's `LimitedHandledScreen.mouseClicked` that chains with the armor wrapper
    and is pinned in `watheClientMixinContracts`; and `UsecInventoryScreenRifleClickMixin`, the same call in vanilla
    `HandledScreen.mouseClicked`, which the creative screen's `mouseClicked` also reaches after its tab and scrollbar
    checks. The footer pill is `UsecAttachmentModel.boltStatus`: BOLTING for a proven bolt, LOCKED for any other
    cooldown (a short forced lock included). While the screen's own action waits for the inventory's answer
    (`pendingTicks`), a bolt-length entry that started after the press already reads BOLTING, because its proof (the
    rifle state change) comes with that answer a tick or two after the cooldown packet; so the pill does not flash
    LOCKED first (unless the answer takes longer than the 10-tick wait, or an unrelated inventory change ends it). The
    wait is not limited to actions predicted to bolt, so a forced lock landing during a non-bolting action shows
    BOLTING until the answer.
  - Cracks: `UsecImpactClient` receives `sparkdlc:usec_bullet_impacts` and feeds the pure `UsecCrackTracker`, which
    drives vanilla `WorldRenderer#setBlockBreakingInfo` under reserved fake breaker ids (`-0x55534543` down by up to
    255; entity ids are positive), one per cracked block. A repeat hit reuses the id, keeps the higher stage and
    restarts the hold. A crack holds `CRACK_HOLD_TICKS`, heals one stage every `CRACK_HEAL_STEP_TICKS`, and is cleared
    with -1 after stage 0 (14 s at most). At most 256 cracks are tracked; the least recently hit is evicted. Vanilla
    never clears breaking entries on a world change, so all cracks are cleared on a world change, on disconnect, and
    when Wathe's `isRunning` flips; vanilla draws them only within 32 blocks of the camera. The client never changes a
    block and never sends a packet.
  - Instinct cloak (owner, 2026-10-08; `UsecInstinctCloak`, pure `UsecInstinctCloakRules`, range
    `UsecRules.INSTINCT_CLOAK_RANGE`): a target with the synced `UsecPlayerComponent.scoped` flag whose synced Wathe
    role is exactly USEC (any holder sets it since 2026-11-05; other holders are never cloaked) is cloaked from the
    local viewer at a feet-to-feet distance of at most 12 blocks (`squaredDistanceTo`, inclusive, the Apprentice Murder
    Sense and Vendetta measure) on a confirmed server, never from itself and never from an exempt viewer
    (`UsecInstinctCloakRules.exemptViewer`, owner 2026-10-08), who keeps seeing a scoped USEC at any distance: the
    viewers SparkStrength's Corrupt Cop concealment exempts (not Wathe playing-and-alive, or spectating or creative:
    dead spectators, non-participants, creative players), plus active Wraiths (`WraithClientState.isActive`) and Rift
    Gate occupants (`RiftSessionService.isInside`) named through SparkWitch's own state.
    `client/mixin/role/civilian/usec/UsecInstinctCloakMixin` puts three `@WrapMethod`s on `WatheClient` (pinned in
    `watheClientMixinContracts`): for a cloaked target the whole `getInstinctHighlight` runs as a per-thread "cloaked
    evaluation" in which `isInstinctEnabled()` and `isInstinctEnabledAndIsKiller()` read false, exactly as if the
    viewer had released the instinct key for that target. Wathe then drops a keybind event result and its null-result
    killer/spectator default, and every HEAD answer, RETURN fallback and listener keyed on those gates drops too
    (SparkTraits Conscience/Impostor/effective-killer HEAD, Black Raven x-ray, the Insider's and SparkStrength
    Corrupt Cop's key-held `always`, NoellesRoles Shadow Jester, SparkFactionAPI and witch-faction policies), while
    key-free answers stay: `always` results, Feather marks, Fiend Moment, Final Moment, Judge sentence, factor and
    Emma fallbacks, Vendetta, Guardian Shield, tablet suspects, Corrupt Cop Moment window and other timed marks. A
    `skip()` listener was rejected because its priority 100 would also wipe always-on highlights, and filtering the
    event result alone would miss the HEAD answers and the key-held `always` listeners. The wrappers never answer by
    themselves, so their nesting with Fear, Control Expert and the SparkStrength wrappers does not matter. Not
    covered (not instinct): vanilla GLOWING from the server (SparkTraits Conscience bomb, SparkStrength Noisemaker),
    Blind echolocation (its `hasOutline` veto already hides every outline), Seeker cameras, and name tags.
  - Bolt sway (owner, 2026-10-08; pure `UsecBoltSway`, wiring `UsecBoltSwayClient`): while scoped with the AXMC, the
    bolt cycle after a shot shakes the view in step with `item.usec_rifle.bolt`. Visual only, like the recoil kick:
    `client/mixin/role/civilian/usec/UsecBoltSwayCameraMixin` appends yaw/pitch/roll at every return of
    `GameRenderer.tiltViewWhenHurt`, on top of the hurt tilt, the recoil kick, bobbing and FOV changes; the PiP lens
    pass reuses that main projection, so the lens shows the same rotation magnified. Trigger: `UsecFireInput` reports
    each sent request (`UsecBoltSwayClient.onShotSent`), which arms a 20-tick pending window only when the synced state
    chambers a new round (`UsecBoltSway.chambersRound`, i.e. `UsecFireRules.cycle(...).chambered()`, the server's
    bolt-sound condition); the first synced entry inside it that the bolt watch proves a bolt
    (`UsecBoltWatchClient.status(...).bolt()`) confirms the shot and anchors the timeline at the entry's start tick,
    which shares the one-way latency with the bolt sound. An empty click, the last round, other players' shots, a
    rejected shot, a long lock, a short forced lock landing on a rejected shot (no rifle state change, so no proof) and
    the attachment-screen bolts (no local shot; a screen also clears the pending shot) never sway. The feel follows Escape from Tarkov's scoped bolt cycling
    (owner, 2026-10-08): in world degrees, timed to the sound's four transients, the rifle cants (roll, which no zoom
    magnifies) to about -3.5° over the handle lift (20 ms) and the pull, the sight dips about 0.6° and drifts about 0.4°
    right, short yaw/pitch jolts (about 0.26° and, strongest, 0.39°, magnified by the scope) land on the rear (300 ms)
    and forward (605 ms) clacks, and the sight swings back across the lock (800 ms, done by 860 ms) with a small damped
    settle. Smooth quintic hand-motion ramps plus C1 damped rings; per-cycle ±15 % gains and ±15° jolt directions, never
    the timing. It ends at `min(natural end, bolt cooldown total)`, so Fast Reload's 28 ticks settle it 2.5 ticks after
    the lock and the view is at rest when the rifle can fire again. Shown only while `UsecScopeProfile.isActive()`
    (3-tick fade in, so scoping in mid-cycle shows the rest; 3-tick fade out); death, a screen, a dropped rifle, a
    cleared cooldown or a new shot release it with a 3-tick fade, never to resume. Scaled by the lower of vanilla
    Accessibility's Distortion Effects and Damage Tilt (the recoil kick follows neither). Nothing is sent or synced.
  - Bolt watch (2026-10-09 cooldown-display audit; pure `UsecBoltWatch`, wiring `UsecBoltWatchClient`): tells a real
    bolt from a short forced lock on the local rifle cooldown, which the entry length cannot (see `UsecCooldowns`).
    Every server bolt (`UsecCooldowns.bolt`: an accepted shot, an attachment action, a cursor load) is written in the
    same handler as a `UsecRifleState` change, and a forced lock never touches the rifle, so an entry is a bolt when the
    synced state of the rifles the player carries (main inventory, offhand, cursor; compared as a multiset, so moving
    the rifle is no change) changed within `EVIDENCE_WINDOW_TICKS` (6) of the entry's start, either way round: the
    cooldown packet goes out at once and the slot update with the next `sendContentUpdates`. All times are the local
    `ItemCooldownManager` clock; the END_CLIENT_TICK listener records a change at the clock it was handled at (the
    clock minus this tick's update), and `status` also counts a not-yet-ticked change at the current clock, so it
    answers live and the listener's place in the tick order shifts a change by at most one tick. A proven entry stays a bolt (latched by
    its start tick) whatever changes later; a forced lock that restarts a running bolt more than 6 ticks after its
    proof reads as a lock. The first observation (join, respawn: a new player entity resets it) is the baseline, never
    a change. Known edges, presentation only: an unrelated rifle change (a non-bolting attachment edit, a creative
    cursor load, a rifle gained or lost) within 6 ticks of a short forced lock makes it read as a bolt, and a slot update trailing its cooldown by more than 6 ticks (a server
    hitch) leaves a real bolt reading as a lock. Nothing is sent or synced; the server cooldown stays the only
    authority.
- `client/scope/`: the reusable client scope module, built for USEC and also carrying the Potion Gunner launcher
  (`client/role/witch/potiongunner/PotionScopeProfile`; the launcher's own `PotionScope*` mixins and mask texture were removed on
  2026-10-08), the M32A1's M2A1 sight (`M32ScopeProfile`) and, since owner 2026-12-05, the Sniper's M1903A4
  (`client/item/m1903a4/M1903A4ScopeProfile`, a 1×–4× variable scope). Presentation only; nothing here syncs.
  - Registration: `ScopeClient.register()` loads the settings and wires the lens resets. It is idempotent and every
    consumer calls it right before registering its provider (`PotionGunnerClient.init()`, then
    `UsecClientModule.register()` in `SparkDLCClient` order; `M1903A4Client.register()` since 2026-12-05), so the
    module registers exactly once whichever weapon initialises first. A weapon calls
    `ScopeClient.registerProvider(Supplier<@Nullable ScopeProfile>)` once at client init; the first non-null profile
    wins. Every provider answers only for its own item in use (the launcher via `PotionScopeClient.isUsingLauncher`,
    the AXMC via `UsecRifleClient.isUsingRifleInMainHand`, the M1903A4 via `M1903A4ScopeProfile.isRaised`), so at most
    one is ever non-null and their order changes nothing. Providers are asked only after the generic gate passes: local
    player, first person, the camera is the player, no screen open, not a spectator.
  - While a profile is active: `ScopeFovMixin` (`@ModifyExpressionValue` on the single `getFovMultiplier()` read in
    `GameRenderer#updateFovMultiplier`, before vanilla eases it and clamps it to [0.1, 1.5]) multiplies it by
    `fovMultiplier()` in Full-Screen Zoom; PiP keeps the main view at 1×. The call site runs after every player-side
    hook, so Wathe's cancellable RETURN `wathe$fovPulse` (which advances its poison pulse per call) can no longer skip
    the zoom; the view gate already requires the camera to be the local player. `ScopeMouseMixin` wraps the one
    `changeLookDirection` in `updateMouse` and always calls through, scaling by `sensitivityMultiplier()` × the
    player's Scoped Sensitivity (only SparkStrength's stunned Engineer cancels `updateMouse`; nothing redirects the
    call). `ScopeHeldItemRendererMixin` cancels HEAD of the first-person `HeldItemRenderer#renderItem(F…)` only (never
    the third-person overload), so `renderHand` and its in-wall/underwater/fire overlays always run; vanilla's
    `renderHand` and Iris's shader-pack `HandRenderer` both call that method, so hands hide with and without Iris. It
    cancels only while the active profile's `ScopeProfile.hidesHeldItem()` (default true; 2026-11-06) holds
    (`ScopeRuntime.hidesHand`); only the M32A1's M2A1 answers false, to draw its own aimed launcher in the hand pass.
    A lensless profile (`drawsLens() == false`) zooms the main view in both modes (`ScopeRuntime.fovMultiplier`; PiP
    has no lens for it), while lens-drawing profiles (USEC, the anti-tank launcher, the M1903A4) keep PiP at 1× as
    before.
    `ScopeInGameHudMixin`, a priority-1100 `@WrapMethod` on `renderCrosshair` outside Wathe's, draws, in order, the
    fallback ring when needed (Full-Screen Zoom only), the lens rim, then `drawReticle(ctx, ScopeFrame)` with the real
    projection FOV from `ScopeGameRendererInvoker` (PiP: the FOV Full-Screen Zoom would need to show the lens at its
    on-screen scale, `ScopeRules.equivalentFovDegrees`). `ScopeClient.lensDistorts(frame.mode())` tells a reticle
    whether this frame's lens picture is barrel-distorted (exactly when no fallback ring draws), and
    `ScopeLensGeometry.BARREL_DISTORTION` is the Java copy of both composites' `DISTORTION` (a test pins them equal);
    the launcher reticle uses both, USEC uses neither.
  - Variable zoom (2026-10-08, role-agnostic): `ScopeVariableZoom` is a reusable magnification state a profile may
    own: a target moved by wheel notches in geometric steps (`(max/min)^(1/notchesEndToEnd)` per notch, fractional
    deltas proportional, clamped to [min, max]), a shown value that eases toward it in log space with
    `ScopeRules.ZOOM_EASE_HALF_LIFE_SECONDS` as an exact exponential of wall time (frame-rate independent, never
    overshoots, lands within `SETTLE_LOG_EPSILON`), a jump to the end more notches away (`m² ≤ min·max` → max, else
    min) that lands at once while the scope is closed, `settle`/`reset`, and `fovMultiplier(m)` = 1/m (1× = 1, no
    zoom). `ScopeProfile.onWheel(notches)` (default false) lets the active profile take the wheel:
    `ScopeMouseScrollMixin` injects into vanilla `Mouse#onMouseScroll` at the first GETFIELD of
    `eventDeltaHorizontalWheel`, reached only for the game window with no overlay, no screen and a player, after every
    HEAD injector (the Control Expert stun, Seeker remote view, Rift session, Kidnapper control and SparkStrength's
    stunned Engineer HEAD cancels still win), offers `ScopeRuntime.onMouseWheel` the delta vanilla would accumulate
    (`ScopeRules.wheelNotches`: Discrete Scrolling's sign, × Mouse Wheel Sensitivity), and cancels only when the
    profile consumes it, so neither vanilla's accumulator, the spectator branch nor `scrollInHotbar` (and the
    SparkStrength M67/drone/Serial Killer and Wathe bat wrappers on it) see a consumed wheel. A vanilla target, so
    `verifyUpstreamMixinSelectors` needs no pin; `ScopeClientMixinTargetsTest` pins it against the named jar. USEC
    (1×–6×, 10 notches) and, since owner 2026-12-05, the Sniper's M1903A4 (`M1903A4ZoomState`: 1×–4×, 8 notches, 2.5×
    at the first raise of a round, no Shift jump) use it: the launcher's `PotionScopeProfile` keeps its fixed true 2.7×
    and never takes the wheel, so the wheel changes the hotbar as usual while the launcher is scoped. At 1× nothing degenerates: Full-Screen Zoom multiplies
    the FOV by 1, the PiP narrowing in `ScopeRules.lensClipScale` is exactly 1 (the lens pass only crops) and the
    `setupTerrain` projection swap still shows Sodium the main projection.
  - Settings: Scope View (Full-Screen Zoom, the default, or Picture-in-Picture), Lens Resolution beside it, and Scoped
    Sensitivity (10–200 % in 5 % steps, default 100 %) live on the scope page of the SparkDLC settings screen, which
    edits them through `client/scope/ScopeSettingsEditor` (vanilla Options → Accessibility shows no scope rows; the
    former `ScopeAccessibilityOptionsMixin`, `ScopeOptions` and `SparkDlcSettingsApi` only served the case without that
    screen and are gone). Lens Resolution (owner,
    2026-10-08) is a cycling button of 50 / 75 / 100 % of the native PiP lens size (default 100 %); it only matters in
    Picture-in-Picture, so its button is inactive (greyed) while Full-Screen Zoom is selected, follows the Scope View
    button at once, and its tooltip says so. Values persist
    in the one client settings file `config/sparkdlc.json` (`scopeMode`, `scopedSensitivityPercent`,
    `scopeLensResolutionPercent`) through `ScopeSettingsStore` and `SparkDlcConfigManager`, which keeps them beside the
    other settings (until stage 3 they were in `config/sparkdlc-client.json`, folded in by `LegacyClientSettingsFold`);
    a missing, unknown or non-step lens value loads as 100 %.
    `ScopeClient.effectiveMode()` reports what actually renders: Picture-in-Picture falls back to Full-Screen Zoom
    under an Iris shader pack, Fabulous! graphics, the Blind echo view, or while `ScopePictureInPicture` backs off
    after a failure (`ScopeRules.effectiveMode`).
  - Lens filter: `ScopeLensFilter` runs a private `PostEffectProcessor` on `sparkdlc:shaders/post/scope_lens.json`,
    never `GameRenderer.postProcessor`, before `GameRenderer#render`'s single `beginWrite(Z)` (the Seeker filter's
    point), so the HUD and reticle stay sharp. Passes: a half-resolution two-direction Gaussian blur
    (`sparkdlc_scope_blur`; the blur targets are re-halved after every `setupDimensions`, and the `sparkdlc_scope`
    vertex shader sizes by `OutSize`), the `sparkdlc_scope_lens` composite, and a copy back. Inside the lens (radius
    0.42 × the short side, `ScopeLensGeometry`) the composite adds barrel distortion, edge transmittance, coating tint,
    smudges, a reflection streak and the scope-shadow crescent; outside, the blurred periphery darkens toward a dark
    tube rim that is never black. Periphery blur (owner, 2026-10-08): the composite's `PeripheryBlur` uniform (0..1,
    JSON default 1) is `ScopeRuntime.peripheryBlur(profile)`, the active profile's `ScopeProfile.peripheryBlur()`
    clamped (unusable means 1). It fades both the blur and the `PERIPHERY_SHADE` darkening, never the tube rim, so 0
    is exactly PiP's periphery (sharp and undarkened past the same rim) and 1 today's look; the lens, rim ring and
    reticle never change. The default is 1, so the launcher looks as before; `ScopeRules.peripheryBlurFor(m)` is a
    ready curve for magnification-driven profiles (smoothstep over ln m / ln 3: 0 at 1×, about 0.69 at 2×, 1 from
    `PERIPHERY_BLUR_FULL_MAGNIFICATION` 3× up), and a profile that varies it must follow its eased magnification. The
    filter is released 2 s after scoping out, and on disconnect, login, client stop and resource reload; after a failure
    it retries after 2, 4, 8, 16, then 30 s. Under an Iris shader pack (`client.compat.iris.IrisShaderPacks`; an Iris error counts as a
    pack in use, for good), or while failing, the HUD draws a semi-transparent ring instead; its dark periphery fades with the
    same blur (below 1 it first clears over `ScopeLensGeometry.FALLBACK_RIM_FADE` past the tube rim,
    `fallbackPeripheryColor`), and at 1 it is the original single gradient.
  - Scope shadow: `ScopeShadow` is a smoothed exit-pupil offset driven by the camera's yaw/pitch rate plus a smaller
    share of camera motion, exposed as `ScopeFrame.shadowX/Y` (GUI axes, pointing the way the view swings); the crescent
    appears on the opposite edge.
  - Picture-in-Picture (WP4b, `ScopePictureInPicture`, `scope_pip.json`, `sparkdlc_scope_pip`): at the same point as
    the lens filter, only on frames whose main world pass ran, it calls `WorldRenderer#render` a second time with the
    same camera and the main frustum (`setupFrustum` is not called again; the lens is a narrower cone on the same axis)
    into the square `scope_lens_view` target (`ScopeRules.lensViewSize(W, H, percent)`: the player's Lens Resolution of
    the native size 2 × 1.1 × the lens radius, i.e. one texel per screen pixel at 100 %, rounded to the short side's
    parity so linear sampling lands on texel centres, within 64..2048 and never above the short side; 2048 is the
    smallest power of two over native 4K (1996 px), so 5K+ stays near the 4K cost. 1440p: 666 / 998 / 1330 px, 4K: 998 /
    1496 / 1996 px. The target is resized in place whenever that size changes (setting or window; the GUI scale does not
    change it), and the composite samples it linearly: crisp at 100 %, smooth below). The
    projection is the main pass's (captured at `render` HEAD by `ScopeWorldRendererMixin`, so bobbing, hurt tilt and
    USEC recoil carry over) narrowed in clip space by `ScopeRules.lensClipScale`, exactly what Full-Screen Zoom shows;
    the lens zoom eases with vanilla's half-life (`easeZoom`). For the pass, `MinecraftClient.framebuffer` points at the
    lens target (`MinecraftClientAccessor`, restored in `finally`) because vanilla re-binds
    `client.getFramebuffer()` mid-pass; `ScopeWorldRendererMixin` puts the viewport back on the lens after each
    `beginWrite(Z)` in `render` and shows `RenderSystem` the main projection around the `setupTerrain` INVOKE, so
    Sodium reuses its render lists (it rebuilds its graph whenever that projection changes) and nothing is rebuilt or
    re-sorted twice. No block outline; clouds and weather (`renderClouds`/`renderWeather` HEAD) and particles
    (`ScopeParticleManagerMixin`, which also catches Iris's opaque-particle call) are skipped; no hands. The pass then
    composites its own glowing/instinct outlines onto the lens and draws `InGameOverlayRenderer.renderOverlays`, so a
    scoped player inside a block cannot see through it. The composite keeps the 1× main view sharp outside a short dark
    tube rim and applies the same lens look (its "shared lens look" GLSL blocks are pinned identical to
    `sparkdlc_scope_lens.fsh`). Released 2 s after leaving PiP, on disconnect/login/stop and resource reload; failures
    back off like the lens filter. Fabric `WorldRenderEvents` fire again inside the lens pass;
    `ScopeClient.isRenderingLens()` lets a listener opt out. The lens pass runs inside
    `client/render/entity/SecondaryWorldPass.run`, so EMF animation packs evaluate the frame again instead of advancing
    twice (entity render protocol). Measured on an Apple M2 Pro at 2560×1440 (WP4b spike,
    2026-10-07), Full-Screen Zoom 4× vs PiP 4×: vanilla 201/191 → 131/130 FPS, Sodium 0.6.13 264/263 → 213/215 FPS,
    Iris 1.8.8 without a pack 310/317 → 231/235 FPS; with a pack it falls back to Full-Screen Zoom. Lens Resolution
    (2026-10-08, same machine, the spike's river view where the old 512² lens gave 98/97 FPS, two 10 s windows each,
    4×): vanilla Full-Screen Zoom 142/131, PiP 100 % 96/95, 75 % 99/99,
    50 % 100/98 FPS; Sodium 0.6.13 Full-Screen Zoom 257/238, PiP 100 % 209/198, 75 % 198/193, 50 % 187/188 FPS. On this
    GPU the PiP cost is the second world pass, not the lens fill (native costs about 0.35 ms in vanilla, nothing
    measurable in Sodium), hence the 100 % default; lower steps are for fill-rate-bound GPUs.
    The 1×–6× variable zoom (2026-10-08, same machine, vanilla, vsync off, a hill-top demo-world view, two 10 s windows
    each, other builds running) costs nothing extra at 1×: PiP 1× 106/111, PiP 6× 91/99, Full-Screen Zoom 1× 156/155,
    6× 151/163 FPS.
- `role/civilian/medium/`: the Medium (`sparkdlc:medium`, 通灵师, ghost-fire teal `0x0CAE72`), contributed in PR #209
  and fixed in review (owner decisions 2026-11-10); 幽灵的加护 and the inventory 招魂 follow the owner decisions of
  2026-11-13. Every number and the death-tier maths live in `MediumRules`. Client in `client/role/civilian/medium/`; one client mixin,
  `client/mixin/role/civilian/medium/MediumHauntInventoryScreenMixin`.
  - Registration: a SparkFactionAPI civilian (Wathe-native CIVILIAN, REAL mood, 10 s `maxSprintTime`, no round clock, no
    appearance condition) registered after the Specter, right before the Insider, and guessed in the civilian block
    right after BEAR. Drawn by Wathe's civilian pass, never a police variant or slot; no witch skill (not in
    `isRegisteredSkillRole`), never in the `gui.sparkdlc.skills` panel (招魂 is a role-owned drawer on the
    inventory screen, not that panel); in neither Black Raven disguise list (never claimable). `SparkDlcRoles` exposes
    `MEDIUM_ID` and `medium()`. The letter and title text still fall back to the Wathe civilian wording.
  - Hubs: `MediumFeatureService` in `RoleEvents` (economy, 通灵, 幽灵的加护, 招魂, in that order:
    `MediumEconomyService`, `MediumSkillService`, `MediumBlessingService`, `MediumSecondSkillService`) and
    `client/role/civilian/medium/MediumClientModule` in `SparkDLCClient`, both after the BEAR hub and before USEC, which stays last.
    Payload types and server receivers are in `role/civilian/medium/MediumPackets` (called from `net/SparkDlcPackets`): C2S `use_medium_skill`, `use_medium_blessing`,
    `submit_medium_seance`, `submit_medium_haunt_target` and `submit_medium_vote`; S2C `open_medium_seance_input` and
    `medium_seance_result`. There is no 招魂 key or menu payload. `submit_medium_vote` carries a choice index and
    `medium_seance_result` and both component sync packets carry the blessing fields, so client and server jars must
    match.
  - State: `MediumPlayerComponent` (`sparkdlc:medium`, owner-synced, `NEVER_COPY`, in the CCA list before the Charon's
    three: the 通灵 cooldown, the 加护 cooldown, the 招魂-bound targets in binding order and the corpse-sight set, i.e.
    the entity UUIDs of the corpses the 尸体透视 blessing outlines, unioned over repeated grants; NBT keys
    `SeanceCooldownTicks`, `BlessingCooldownTicks`, `BoundTargets`, `CorpseSight`; the owner packet is those four in
    that order, sent on every write and once per second while a cooldown runs, and the client counts both cooldowns down
    locally; `assignForRole` sets the opening cooldowns, which hold until the round is running; cleared on death unless
    SparkTraits Last Stand intercepted it, on reset, round end and role change; an alive spectator, swallowed or inside
    a Rift gate, keeps it and both cooldowns keep counting) and the world `MediumSeanceComponent`
    (`sparkdlc:medium_seance`, the world component before the Charon's Soul Moment: the one live vote window, of
    either `MediumWindowKind`, `QUESTION` for 通灵 or `BLESSING` for 加护, with its serial, question, disabled-blessing
    mask and caster). The window syncs per recipient, on start, on end and once per second: the content (the question,
    or a blessing window's disabled mask) goes only to the voters (`MediumRules.mayVote`) and to the caster
    (`isRevealed()` on their clients); another Medium gets the countdown, the window serial (`getWindowId`, real serials
    start at 1) and the kind; every other client receives no packet at all (`shouldSyncWith`; a recipient that stops
    being informed gets one resetting packet), and the caster's identity is never synced. Votes (voter to choice index,
    in casting order) and the frozen bindings are server-only and never persisted. The `MediumWindowKind` and
    `MediumBlessing` ordinals are the wire, NBT and replay indices (`SPEED` 0, `SHIELD` 1, `CORPSE_SIGHT` 2, `SANITY` 3;
    new entries only at the end).
  - Coins (`MediumEconomyService`, the USEC/Accountant task-pay model): balance overwritten with 0 for every living
    final Medium in its own `ON_FINISH_INITIALIZE` phase after the default one, +50 per completed task through
    `addToBalance` (never for a SparkTraits Impostor, `SparkTraitsApi`), no passive
    income; `CanSeeMoney` ALLOW for a living Medium.
  - Death tier: `tier = floor(deaths / max(1, roster / 6))` over Wathe's roster and dead set, read live. Prices are
    always read live: 通灵 300 − 50 per tier (floor 0), 加护 通灵's live price + 100 (`blessingPrice`, so never under
    100), 招魂 a flat 50. Cooldowns (owner 2026-11-13: two timers): any paid 通灵 or 加护 starts both through the single
    `MediumPlayerComponent.startCooldowns(tier)`, the tier read at that moment: 通灵 60 s − 10 s per tier (floor 0) and
    加护 that + 120 s (so never under 120 s); a timer that is already longer is kept (only a force-raised one can be), so
    a use of one skill never shortens the other's forced cooldown. The opening cooldowns are 180 s (通灵) and 300 s
    (加护). 招魂 has no cooldown.
  - Caster gate (`MediumSkillService.mayUse`, the Specter/Dominator `mayCast` set, shared by all three skills and their
    paid acts): ACTIVE round, raw role, alive, not spectating/creative, not swallowed, not held by a Ninja grapple, not
    silenced, not SparkTraits role-skill blocked; each entry then checks `GrandWitchFearService.denyRoleSkillIfFeared`
    last (`deniedByFear`). The four caster ids (`use_medium_skill`, `submit_medium_seance`, `use_medium_blessing`,
    `submit_medium_haunt_target`) are on the Grand Witch Fear, Rift occupant, Control Expert stun and Seeker remote
    lists; only the two 通灵 ids are on the Knight duel lock (`use_medium_blessing` by the skill-key-2 rule;
    `submit_medium_haunt_target` stays allowed there as an inventory-panel act). `submit_medium_vote` is deliberately on
    none of them: only a dead round member may send it and its handler checks that itself. Companion lists:
    SparkFactionAPI's opening safe-time list and SparkStrength's Taotie daze list deny the same four ids from the shared
    SparkFactionAPI payload-policy table (its SAFE_TIME and DAZE columns); for `use_medium_blessing` that requires the
    SparkFactionAPI build that carries the new table row.
  - 通灵 Séance (`MediumSkillService`, shared ability key G): the empty `use_medium_skill` makes the server send
    `open_medium_seance_input` with the live price (after the gate, no live window of either kind, the 通灵 cooldown,
    the balance and Fear); nothing is charged. The paid act is `submit_medium_seance` (question ≤ 20 code points,
    formatting codes stripped, `MediumRules.sanitizeQuestion`), which re-checks every gate, the cooldown, the price and
    that no window is live, then charges, starts both cooldowns, opens the 20 s world window (kind `QUESTION`) with the
    caster's bindings frozen and records `sparkdlc:medium_seance_skill` (the question is in the replay line). A 通灵
    with nobody dead still charges and returns "no response" (owner 2026-11-10: kept; a refusal would tell the Medium
    for free whether anyone has died).
  - Vote (both window kinds; owner 2026-11-10: a GUI, not chat): a dead round member (`MediumRules.mayVote`: running
    round, has a role, in Wathe's dead set, not a Wraith, restricted or promoted (owner 2026-11-10: a Wraith is back on
    the train and keeps the ability key for its own play), and not held by a SparkTraits Last Stand) answers with
    `submit_medium_vote` (window serial + choice index: `MediumRules.VOTE_NO` 0 / `VOTE_YES` 1 for a question, a
    `MediumBlessing` index for a blessing; `MediumSkillService.vote`). A serial that is not the live window's is
    dropped, and so is a choice the window does not offer (`MediumSeanceComponent.acceptsChoice`: out of range, or a
    disabled blessing), which leaves an earlier vote untouched. Each voter's latest choice counts, and a voter no longer
    in the dead set at the tally is dropped. At window end `onSeanceEnded` adds any binding bought during the window to
    the frozen ones and dispatches by kind. `MediumTally.count` is the one count for both: a bound voter weighs 3, and
    when several options share the highest total the last counted vote cast for one of those leaders decides (with two
    options that is the last vote cast). A question ends in `onQuestionEnded`, which sends the caster
    `medium_seance_result` (`kind`, `question`, `outcome`, `random`, `tie`, `boundAnswers`): the question and the answer
    always, the tie note and each bound dead voter's own choice (binding order, at most 64) only when the round's deaths
    are strictly over half (the server omits them otherwise). The window runs its full length even if the Medium dies or
    changes role (`clear()` hands the bindings it paid for to its live window, `retainBoundTargets`); an offline caster
    gets nothing.
  - 幽灵的加护 Ghost's Blessing (`MediumBlessingService`, Role Skill 2, owner 2026-11-13): the empty
    `use_medium_blessing` is the paid act itself (no input box, no menu). `use` checks the caster gate, no live window
    of either kind, the 加护 cooldown and the price, Fear last, then charges, starts both cooldowns, opens the 20 s
    world window in kind `BLESSING` with the bindings frozen and records `sparkdlc:medium_blessing_skill` (no extra
    data). The disabled mask is decided once at window start and frozen in the window: `SANITY` is disabled when the
    caster has no real sanity (`AbyssSuppression.hasRealSanity`, i.e. a SparkTraits Impostor; an unknown trait answer
    fails closed), so the dead see it greyed and the server drops a vote for it (owner). The dead choose among the four
    `MediumBlessing`s under the Vote rules above. `onWindowEnded` grants only to a caster who is online, still the
    Medium and playing and alive; otherwise nothing is granted and nothing is sent. It grants the tally winner or, with
    no counted vote, a random available blessing (owner; available means not disabled in this window, and `CORPSE_SIGHT`
    only while a real corpse exists). The grant records a second `sparkdlc:medium_blessing_skill` entry (`blessing`
    index, `random` flag) and sends `medium_seance_result` in kind `BLESSING`: the granted index
    (`OUTCOME_BLESSING_NONE` −1 when nothing could be granted) and the `random` flag always, the tie note and the bound
    dead voters' own picks only for a voted result with deaths strictly over half. Grants:
    - `SPEED`: Speed I for 40 s (not ambient, no particles, icon shown).
    - `SHIELD`: one NoellesRoles whiskey shield layer for the rest of the round (owner). The `ModEffects.WHISKEY_SHIELD`
      stack is rebuilt by hand with amplifier + 1 and an infinite duration, because NoellesRoles'
      `WhiskeyShieldEffect.addShieldLayer` keeps an existing stack's remaining time. The whole stack shares one
      duration, so layers already there and any whiskey drunk later become round-long too; Wathe clears status effects
      at the round edges.
    - `CORPSE_SIGHT`: the entity UUIDs of the REAL corpses existing at the grant (`realCorpses`) join the owner-synced
      corpse-sight set and stay outlined to the Medium alone until the component clears (owner: round-long, real corpses
      only; corpses that appear later are not added, a removed corpse just stops resolving). A real corpse is a Wathe
      `PlayerBodyEntity` in the caster's world whose owner is in Wathe's dead set (which drops any stand-in corpse of a
      living player) and that is not a NoellesRoles-hidden body, a SparkTraits fake-death body, a Fiend or Hiro fake
      corpse, a Charon feign corpse, a SparkStrength Partygoer corpse or a Magician decoy.
    - `SANITY`: `PlayerMoodComponent.setMood(2.0)`; the setter's own clamp lands on the true maximum (1.0, or 1.25 under
      SparkTraits Steady).
  - 招魂 Haunt (`MediumSecondSkillService`; no key and no server menu, owner 2026-11-13: it lives in the inventory
    screen): the client drawer builds the candidate list itself from the synced roster (`MediumRules.mayHaunt`: a round
    member other than the caster, alive or dead). The only payload, and the paid act, is `submit_medium_haunt_target`,
    fully re-validated because nothing the client sends is trusted: the caster gate, `mayHaunt`, not yet bound, target
    online in the caster's world, the price, Fear last. The target is never told; bindings last for the round, weigh 3
    in both window kinds and record `sparkdlc:medium_haunt_skill`.
  - Forced cooldowns: stores 22 `sparkdlc:medium_seance_skill` and 29 `sparkdlc:medium_blessing_skill` (see the
    store list below). Each writes its own timer alone, so a forced write never starts the other one.
  - Client (presentation only; the 2026-11-13 screens follow a mock the owner approved and have not yet been seen in
    game). `MediumClientModule` is the hub: the `open_medium_seance_input` receiver opens `MediumSeanceScreen`, the
    question box, only on a confirmed SparkWitch server for a local Medium and never over an open screen (the box closes
    when `MediumHudRenderer.isActiveMedium` turns false); the Role Skill 2 handler in `SecondaryAbilityRegistry` sends
    the empty `use_medium_blessing` while no screen is open; it also registers the result receiver, the tick and HUD
    callbacks and `MediumCorpseSightHighlights`.
    - Corner HUD: `MediumHudRenderer` draws two bottom-right rows from the pure `MediumHudRules` (通灵 above with the
      shared ability key, 加护 below with the Role Skill 2 key; `SaintHudLayoutRules` reserves two rows; both lift
      together above the hotbar column at narrow widths through `FiendDashHudRules.rowY`, measured with 99 s). Each row
      shows the first state that applies: its own window running (teal), its cooldown (grey), another live window (grey
      `hud.sparkdlc.medium.window.busy`), short of coins (grey, price with the coin glyph, which the renderer appends
      to the number, so neither `*.price` HUD key carries U+E781 itself), ready with its key (teal).
      Active-blessing chips (9 px icons) sit left of the lower row: corpse sight while the synced set is not empty, the
      shield while the local whiskey-shield effect is infinite, Speed with its seconds only for a Speed effect within
      43 s of a granted-Speed result. 招魂 has no corner row.
    - Vote: `MediumVoteClient` opens the window's screen once per window serial for a local voter (`canVote`: a revealed
      live window and `MediumRules.mayVote`), never over another open screen: `MediumVoteScreen` for a question (Harpy
      Express panel, `MediumPaint`; a click on 是 / 否 sends the vote and closes) or `MediumBlessingVoteScreen` for a
      blessing (the same panel with 2x2 cards in blessing order from the pure `MediumBlessingVoteLayout`: icon, name and
      the effect in at most two lines; a click on an offered card sends it and closes; a disabled card is a sunken,
      padlocked slot that ignores the mouse and whose effect line is the reason
      `screen.sparkdlc.medium.blessing.locked.impostor`, which names the Impostor trait). In both, Esc closes without
      voting and every other key is swallowed; a screen closes itself when its window ends or is replaced or the player
      may no longer vote. While a voter has no screen open, the shared ability key re-opens it
      (`MediumVoteClient.ownsAbilityKey`, the first branch of the ability-key chain in `SparkDLCClient`) and
      `MediumSeanceHudRenderer` shows the question or the blessing request, the prompt or the remembered choice, and the
      countdown.
    - Result (owner 2026-11-10: a HUD card, never a vanilla title, so an admin `/title` cannot collide with it):
      `MediumResultCard` draws the caster-only packet of either kind at the top centre for about 8 s, then fades; it
      never takes the mouse, needs no living player, and draws only what the server sent (a blessing result shows the
      granted blessing with its icon and effect line, and says so when the server drew it at random). A granted Speed
      also starts the Speed chip's timer.
    - Corpse sight: `MediumCorpseSightHighlights` answers `GetInstinctHighlight` with an `always` result in the role
      colour at `PRIORITY_DEFAULT + 40` (the Charon body-mark priority, below every `skip()`) for a `PlayerBodyEntity`
      whose entity UUID is in the local active Medium's synced set, on a confirmed server and independent of the
      instinct key; a NoellesRoles-hidden body stays hidden.
    - 招魂 drawer: `MediumHauntInventoryScreenMixin` on Wathe's `LimitedInventoryScreen` (`init` RETURN attaches the
      drawer, every return, so a Medium without shop entries gets it too; `render` HEAD calls `refresh()`; both pinned
      in `watheClientMixinContracts`) adds one `MediumHauntDrawer` widget when the local raw synced role is the Medium.
      It is shown and active only for an active Medium
      (`isActiveMedium`) in a running round, re-decided every frame. Candidates are the tab-list entries that pass
      `mayHaunt`, sorted by name and then UUID, never filtered, ordered or tinted by death (leak guard); bound faces
      stay listed, dimmed with the wisp badge, and inert. A click on a face only selects; the confirm button sends
      `submit_medium_haunt_target` once and stays disabled until the binding syncs back or 2 s pass, so a double click
      never pays twice. Every click inside the frame is consumed (only the left button acts) and the wheel turns pages.
      Geometry and hit tests live in the pure `MediumHauntLayout`. The frame is docked 6 px under the hotbar strip (top
      at `Y+38`) and centred, in the head-row band the NoellesRoles, Magician and Witch Maiden head rows use (the Medium
      owns no head row and no shop row): at least 236 px wide, wider when its columns need it (20 px face tiles on a
      22 px pitch, 8 px inset), never past an 8 px screen margin; `48 + 22 * rows` px tall with 1 to 4 rows (as many as
      fit above a 6 px bottom gap, fewer preferred), paged when the candidates do not fit. The footer holds the pager,
      the message and the confirm button. While the inventory's 装备 panel shows (it hangs left of the inventory block
      down into this band), the frame starts at least 4 px right of it (`MediumHauntDrawer.minLeft`). The drawer is one
      visible, active `ClickableWidget` (frame plus 1 px shadow); the info card routes around it as a visible widget
      child.
  - Lang: `role`/`announcement` keys for `medium` and `sparkdlc.medium`, `hud.sparkdlc.medium.*`,
    `screen.sparkdlc.medium.*` (`vote`, `blessing`, `seance`, `haunt`), the four `blessing.sparkdlc.medium.*` names
    the replay line uses, and the four replay keys (`replay.skill.sparkdlc.medium_seance_skill`,
    `replay.skill.sparkdlc.medium_haunt_skill`, `replay.skill.sparkdlc.medium_blessing_skill` and
    `replay.skill.sparkdlc.medium_blessing_skill.granted`).
- `role/civilian/hanna/`: 远野汉娜 Tono Hanna (`sparkdlc:hanna`, color `0xFFAF9F`), contributed in PR #212 and
  rebuilt in review on the Noa model (owner decisions 2026-11-11); every number lives in `HannaRules`.
  - Registration: a SparkFactionAPI civilian (Wathe-native CIVILIAN, REAL mood, 10 s `maxSprintTime`, no round clock,
    no appearance condition) registered after the Lost Soul and before the Insider (which stays last; only 橘雪莉,
    PR #206, 二阶堂希罗, 泽渡可可 and 规划大师 sit between them), and guessed in the civilian block right after the Medium (橘雪莉 follows her). Drawn by Wathe's civilian pass, never a police variant or slot.
    `SparkDlcRoles` exposes `HANNA_ID` and `hanna()`.
  - Mana without witch skills: she is a mana role in `WitchManaRules` (`isManaRole`), with `initialMana` 40 granted by
    `WitchManaService.assignForRole` right after `initializeMana()`, `taskReward` 20, no natural regeneration
    (`canRegenerateNaturally` is false for her only) and no kill reward. She is not in `isRegisteredSkillRole`,
    never gets an active witch skill and never appears in the `gui.sparkdlc.skills` panel; the shared mana HUD row
    shows her pool because it reads only `hasManaSystem()`.
  - Float (`HannaFeatureService` registers the empty C2S `sparkdlc:use_hanna_float`, the replay formatter, economy,
    the interruption hooks, the world tick and lifecycle): `HannaFloatService.tryUse` gates through the pure
    `HannaRules.floatVerdict` (real role, ACTIVE round, alive and not spectating, not swallowed, not stunned, not
    role-skill blocked, not already floating, ready; then Fear, which sends Grand Witch's "skill blocked" line; then
    40 mana, else `message.sparkdlc.hanna.no_mana`), spends the mana, starts the 10 s float and adds the transient
    `sparkdlc:hanna_float_speed` movement modifier (+0.4 `ADD_MULTIPLIED_TOTAL`, Speed II; never a status effect, so
    ending it strips nobody else's Speed). The 45 s cooldown starts when the float ends.
  - Interruption (`HannaFloatService.touch(target, toucher)`, the only entry): an attack on her, as the registered
    never-voiding immunity `sparkdlc:hanna_float_interrupt` (mode parity, 2026-12-03: a player's hit on the pool that
    only wounds her or that a later protection stops interrupts her as a classic kill attempt always did); its classic
    hook is `ClassicProtection.before` in Wathe's `KillPlayer.BEFORE` phase `sparkdlc:hanna_float_observe` before the
    default one (registered 12th, after the Charon's pardon and before NoellesRoles' Jester stasis; a Democracy Shield
    or Rys-T stop at HEAD still comes before it in classic only), Fabric's `AttackEntityCallback` and `UseEntityCallback` (server side, always PASS) and
    the projectile mixin in `mixin/role/civilian/hanna/`. `HannaRules.interrupts`: an unknown toucher (null) interrupts, she never
    interrupts herself, and only a living, non-spectator round participant counts otherwise. An interruption ends
    the float, restarts the cooldown, removes the modifier and starts 10 s of penalty (-5% sanity per second through
    `PlayerMoodComponent.setMood`, with an action-bar countdown).
  - State: `HannaComponent` (`sparkdlc:hanna_player`, `NEVER_COPY`, appended in the CCA list after the
    Charon's; `sparkdlc:sherry`, 二阶堂希罗's two and 泽渡可可's follow) keeps four absolute world ticks (float ready, float end, penalty end, handkerchief end) in NBT.
    Everyone receives only the float's remaining ticks (instinct is drawn per client); the owner also gets the ready
    and penalty ticks. The world tick skips `idle()` players, re-applies the modifier after a relog, and ends a float
    (no penalty) or a penalty when she is no longer a living Hanna in an ACTIVE round. `RoleAssigned` clears the
    component and starts the 40 s opening cooldown for a drawn Hanna; Wathe's `ResetPlayer` clears it. The
    forced-cooldown store `sparkdlc:hanna_float` (store 25) only moves the ready tick later.
  - Coins and shop (`HannaEconomyService`, gated to a living Hanna in an ACTIVE round, survival, not a restricted
    Wraith): +50 per task for a confirmed non-Impostor (`SparkTraitsApi`), +15 every 30 s of world
    time, `CanSeeMoney` ALLOW while alive and DENY otherwise, and two `TOOL` rows (parasol 150, handkerchief 100) that
    hand over the real items and pass through `SparkTraitsApi.discountShopEntryForCharisma`.
  - Items (owner: any holder can use them; uses are vanilla durability, `maxCount(1)`, nothing in custom data, no
    death drop): `HannaUmbrellaItem` (`sparkdlc:hanna_umbrella`, 25 durability) keeps Slow Falling II on while held
    in either hand by a living non-spectator (a 2 s effect refreshed in its last second), spends 1 durability per
    second of world time (not in creative) and disappears at 0; right-click gives 10 s of Slow Falling II with a 10 s
    item cooldown. `HannaHandkerchiefItem` (`sparkdlc:hanna_handkerchief`, 2 uses) is held for 1 s (`UseAction.NONE`,
    living participant of an ACTIVE round only; releasing early costs nothing), then starts 5 s of +6% sanity per
    second (REAL-mood roles only, pulsed by `HannaFloatService`), ends a float penalty and starts a 15 s item
    cooldown. Both cooldowns are in `RoleItemCooldownNominals`; both items follow the Accountant passbook in
    the creative tab. Their cues are private sounds.
  - Deny lists: `use_hanna_float` is classified right after `use_noa_paint` in the Control Expert stun, Knight duel,
    Seeker session, Riftwalker session and Grand Witch Fear lists; SparkStrength's Taotie daze list and
    SparkFactionAPI's opening safe-time list classify it on their own side.
  - Replay (`HannaReplay`, skill events under the role id): `float`, `interrupted` (the interrupter is the event
    target; none uses the plain `interrupted` key, one uses `interrupted_by`), `umbrella`, `handkerchief` and
    `handkerchief_clear`; item uses are recorded for whoever used them.
  - Client (`client/role/civilian/hanna/`, presentation only): the role-owned float HUD row, the instinct veto and the silence of
    a floating player all read `HannaComponent`; the ability key sends the empty payload with no prediction.
  - Lang: `role`/`announcement` keys for `hanna` and `sparkdlc.hanna`, `tip.letter.hanna.tooltip1`,
    `hud.sparkdlc.hanna.float.*`, `message.sparkdlc.hanna.*`, both item names and tooltips, and the six
    `replay.skill.sparkdlc.hanna.*` keys.
- `role/civilian/sherry/`: 橘雪莉 (`sparkdlc:sherry`, Tachibana Sherry, `0xA2E4FC`), contributed in PR #206 as 13
  unwired files and rewritten in review (owner decisions 2026-11-11); every number lives in `SherryRules`. Client in
  `client/role/civilian/sherry/`; one mixin, `mixin/role/civilian/sherry/PlayerMoodComponentSherryDimLightMixin`.
  - Owner rules 2026-11-11: no Mighty Force exclusivity with the Apprentice; a deduction succeeds only on a
    killer-faction target and every other target is a failure with the full penalty; successful targets and badge
    killers are all tracked at once and a wrong pick clears nothing; a badge holder's death gives a note with the dead
    holder's name only and reveals the killer every 40 s (never the killer's name or role); no mutual reveal with any
    other role (the PR's Hanna and Emma links are gone); her Mighty Force follows the Apprentice misfire rule.
  - Registration: a SparkFactionAPI civilian (Wathe-native CIVILIAN, REAL mood, 15 s `maxSprintTime`, no round clock,
    no appearance condition) registered after Tono Hanna, before 二阶堂希罗 and the Insider (which stays last), and
    guessed in the civilian block right after Tono Hanna (规划大师 follows her). Drawn by Wathe's civilian pass, never a police variant; no
    witch skill (not in `isRegisteredSkillRole`), never in the `gui.sparkdlc.skills` panel (AGENTS.md panel
    rule: being a mana role and owning a Mighty Force grants no panel access); in neither Black Raven disguise list.
    `SparkDlcRoles` exposes `SHERRY_ID` and `sherry()`. Companion: SparkTraits blocks her from the Impostor trait.
  - Hubs: `SherryFeatureService` in `RoleEvents` (economy, 推演, 巨力魔法, badge, in that order), after the
    Medium hub and before USEC, which stays last; `client/role/civilian/sherry/SherryClient` in `SparkDLCClient`. Payload types
    and server receivers are in `role/civilian/sherry/net/SherryPackets` (called from `net/SparkDlcPackets`).
  - State: `SherryComponent` (`sparkdlc:sherry`, owner-synced only, `NEVER_COPY`, appended in the CCA player
    list and `fabric.mod.json` after Hanna's, before 二阶堂希罗's two): 推演 cooldown, her Mighty Force window, cooldown and forfeit flag, the badge holders,
    and the reveal trackers (target, interval, ticks to the next window, ticks left of the current one). The server
    counts everything and syncs on every change and once per second; the client only counts down between syncs. It is
    assigned from `RoleAssigned` (45 s opening cooldown on both skills, everything else empty; cleared for every other
    role) and cleared on a real death, `ResetPlayer`, round end and role change; a SparkTraits Last Stand hold and an
    alive spectator keep it counting (Medium precedent). No static per-player maps.
  - Coins and mana: `SherryEconomyService` pays +5 coins every 10 s (driven by the component's server tick) and +50
    per completed task through `addToBalance` (never to a SparkTraits Impostor, `SparkTraitsApi`), behind
    the USEC/Medium `canEarn` gate; `CanSeeMoney` ALLOW for a living Sherry. Mana is `WitchManaRules`: a mana role
    from assignment (starts at 0), 1 per 5 s up to the default cap of 100, +10 per task, no kill reward.
  - Sanity: below light level 10 (`World.getLightLevel` at her feet) her task drain is halved by scaling Wathe's own
    `MOOD_DRAIN` read in `serverTick`/`clientTick` (`@ModifyExpressionValue`, `require = 2`, the Bell Echo scaler's
    seam; MixinExtras chains both). One-off `setMood` drops (Fear, gun penalties, her own failed deduction) are never
    halved.
  - Caster gate (`SherryDeductionService.mayUse`, the Medium `mayUse` set, shared by 推演, its paid confirmation and
    巨力魔法): ACTIVE round, raw role, alive, not spectating/creative, not swallowed, not held by a
    Ninja grapple, not silenced, not SparkTraits role-skill blocked (the badge hand-over asks the same set without the
    role, `mayAct`, owner 2026-12-01); each entry checks `GrandWitchFearService
    .denyRoleSkillIfFeared` last. `request_sherry_deduction`, `confirm_sherry_deduction` and
    `use_sherry_mighty_force` are on the Grand Witch Fear, Rift occupant, Control Expert stun and Seeker remote lists;
    only the two 推演 ids are on the Knight duel lock (skill-key-2 rule). Companion lists: SparkFactionAPI
    `AntiFastRoundRules` and SparkStrength `TaotieHeadRules` (daze).
  - 推演 (`SherryDeductionService`, G): the empty `request_sherry_deduction` is answered with `open_sherry_deduction`
    (other living, physically present round players within 60 blocks, at most 64, and the price) only when a visible
    corpse is in front of her (`SherryRules.aimsAtCorpse`: within 1.25 blocks of her feet, or within 3 blocks of her
    eyes inside a 60° cone; a block ray from her eyes to the body must be clear, so a corpse behind a wall never
    counts; hidden bodies and Partygoer corpses never count), the cooldown is over and she holds 100 coins; she is
    told which
    of the three failed. Nothing is charged. The paid act is `confirm_sherry_deduction`, which re-checks every gate
    and the target, then charges 100 coins and starts the 30 s cooldown whatever the outcome. Correct means the
    target's effective faction is KILLER (`SparkFactionApi.resolveEffectiveFaction`): the target is tracked on a 20 s
    cycle. Anything else: −0.20 sanity through `setMood`, Blindness and Slowness II for 3 s. Nobody is killed and the
    target is never told. Replay id `sparkdlc:sherry_deduction` (`outcome` right/wrong).
  - Reveals: a tracker's first 5 s window opens at once and re-opens every interval (20 s for a deduced killer, 40 s
    for a badge holder's killer); tracking a player twice keeps the shorter interval; at most 32 trackers; a dead
    target is dropped. Only the owner's client ever learns of them, and draws the outline itself.
  - 巨力魔法 (`SherryMightyForceService`, Role Skill 2): the Apprentice's numbers (`MightyForceAbility`: 60 mana, 10 s
    window, 45 s cooldown that starts when the window ends) with her own state in `SherryComponent`; it never touches
    `WitchPlayerComponent`'s active skill or cooldown. `MightyForceCombatService.hasLiveMightyForce` accepts the
    Apprentice's window or `SherryMightyForceService.hasLiveWindow`, `spendWindow` ends whichever allowed the strike,
    and the misfire rule stores a forfeit in her component. Strike, death reason, knockback, Partygoer seam and replay
    line are the Apprentice's.
  - 侦探徽章 (`SherryBadgeService`): shop entry `sparkdlc:sherry_badge` (50 coins, stock 2, Charisma discount) for
    the exact role on both sides. `sparkdlc:sherry_badge` is a plain item; `UseEntityCallback` hands it to another
    living player (PASS for everything else, the stack is spent only on success, a second badge on the same holder is
    refused; the giver's role is never read, see "Any-holder items"). In `KillPlayer.AFTER`, for a real death (not a
    Last Stand interception) of a holder, each living giver of the badge, whatever the role, gets a
    `sparkdlc:sherry_note` naming the dead holder (custom data `victim_name`, dropped at
    her feet when her inventory is full) and, when another living player killed the holder, tracks that killer on the
    40 s cycle. Replay id `sparkdlc:sherry_badge` (`action` handed/holder_died).
  - Forced cooldowns: stores 26 `sparkdlc:sherry_deduction` and 27 `sparkdlc:sherry_mighty_force`.
  - Client (presentation only, `client/role/civilian/sherry/`): `SherryClient` is the hub (candidate packet receiver that never
    replaces an open screen, Role Skill 2 handler, hooks, HUD) and owns `isActiveSherry`; the shared ability key
    branch in `SparkDLCClient` sits right after the Medium's. `SherryDeductionScreen` is a hand-drawn panel in the
    Harpy Express house grammar (owner redesign 2026-11-11, replacing the avatar-tile grid): title band with the
    price chip, a rule line, candidates as ruled rows (16 px face + name; two columns, three when the roster is
    long, paged), a select band, a status pill and house buttons. Pick a row, then Confirm, Enter or a second click
    sends the paid confirmation. A target on the 20 s cycle shows 追踪中 and cannot be picked; a badge killer on the
    40 s cycle shows 线索 and can. Geometry and hit-testing live in the pure `SherryDeductionLayout`; the palette
    (owner pick: material B 侦探徽章, sampled from the badge art: navy, gold trim, ice text, one orange gem) and the
    fill primitives in `SherryDeductionPaint`. `SherryHud` draws two bottom-right rows from `SherryHudRules` (推演
    above, 巨力魔法
    below; `SaintHudLayoutRules.ownsTwoCornerRows` reserves them). `SherryInstinctHooks` answers
    `GetInstinctHighlight` from her owner-synced component with `always` results at priority 96
    (`SherryHighlightRules`: above the 95 mark/domain slot and the 90 faction outlines, below `skip()`): a revealed
    target in her colour, otherwise a living badge holder in gold. Target gates are the Seeker/Dominator/Savior
    outline's (alive participant, not spectating/creative, not invisible, not swallowed, not SparkTraits
    instinct-hidden). No instinct key is needed; Fear/Obscure/swallow vetoes and any `skip()` still hide them.
  - Lang: `role`/`announcement` keys for `sherry` and `sparkdlc.sherry`, `item.sparkdlc.sherry_*`,
    `message.sparkdlc.sherry.*`, `hud.sparkdlc.sherry.*`, `screen.sparkdlc.sherry.*`, `tip.letter.sherry.*`
    and the four replay keys.
- `role/civilian/planner/`: 规划大师 Master Planner (`sparkdlc:planner_master`, color `0xC0C04E`), contributed in
  PR #219 as 13 unwired files and rebuilt in review (owner answers 2026-11-16: Q1 the 75 coins for every task the
  planner completes, `PlannerRules.OWN_TASK_COINS_FOR_EVERY_TASK`; Q2 self-recommendation with nothing aimed at, with
  the normal reward, `SELF_RECOMMEND_ALLOWED`); every number lives in `PlannerRules`.
  - Registration: a SparkFactionAPI civilian (Wathe-native CIVILIAN, REAL mood, 10 s `maxSprintTime`, no round clock,
    no appearance condition) registered after the Criminal Reasoner (PR #228) and before 狮身豪 and the Insider (which
    stays last), and guessed in the civilian block right after 橘雪莉. Drawn by Wathe's civilian pass with Wathe's 0 starting coins, never a
    police variant or slot; no witch skill (not in `isRegisteredSkillRole`), never in the `gui.sparkdlc.skills`
    panel; in neither Black Raven disguise list (Accountant/Hanna precedent: never claimable). `SparkDlcRoles`
    exposes `PLANNER_MASTER_ID` and `plannerMaster()`.
  - Hub: `PlannerFeatureService` in `RoleEvents` after 橘雪莉's and before USEC (which stays last): registers the
    C2S `sparkdlc:use_planner_recommend` (`net/UsePlannerRecommendC2SPayload(UUID target)`; the client's crosshair
    pick, its own UUID with nothing aimed at; only a hint) with a server receiver, the replay formatters, economy,
    the world tick, and `RoleAssigned` (silent drop of the player's recommendation, `clear()`, then the 45 s opening
    cooldown for a drawn planner) / `ResetPlayer` (`clear()`).
  - Recommend (`PlannerRecommendService.tryRecommend`, pure gate `PlannerRules.recommendVerdict` in the Hanna/Koko
    order): real role, ACTIVE round, alive and not spectating, not controlled (swallowed, stunned, SparkTraits
    role-skill blocked), ready, all silent; then Fear (Grand Witch "skill blocked" line); then, each with an action-bar
    line, the target (self, or a player of the planner's world who is a living present participant, not swallowed, not
    an active Wraith, not hidden from the planner (invisible or a NoellesRoles Morphling in corpse mode, the client
    pick's filter), within 32 blocks of the eyes measured to the box, and with eyes or centre visible from the eyes
    through no block: `PlannerTargeting`), 25 coins, no recommendation on the target, and a free task type (absent from
    the target's map and no Bell Ringer Echo holding it). A refusal never charges or starts the cooldown. `USE` puts a
    NATIVE Wathe task of a uniformly random absent type into the target's `PlayerMoodComponent.tasks`
    (`PlannerTasks`, Wathe's own durations, `timesGotten` untouched), marks it (marker before `mood.sync()`), charges
    through `addToBalance(-25)` and sets the 70 s cooldown; private page-turn cues for both players. Feedback to
    the caster never names the target (the client also sends the UUID of a player hidden in BEAR smoke).
    Intended: a recommendation to a NONE-mood player (Saboteur, Curser, Undercover, Loose End) is accepted and
    charged like any other; Wathe never ticks that player's tasks, so it simply expires after 60 s. Refusing it would
    reveal the role.
  - Lifecycle: the marked task is an ordinary task for Wathe and every `TaskComplete` listener (Wathe's +0.5
    included). `PlannerEconomyService`'s single `TaskComplete` listener first pays the planner's own +75 (living
    planner in an ACTIVE round, survival, not a restricted Wraith, confirmed non-Impostor via
    `SparkTraitsApi`), then, for a live recommendation, pays its holder 50 coins (Wathe faction CIVILIAN)
    or 25 (anyone else) through `addToBalance` and +0.75 through `setMood` (Wathe clamps; FAKE mood stays 1) and clears
    the marker; it never touches the task map (Wathe is iterating it). `PlannerLifecycleService` (END_WORLD_TICK)
    settles markers with `PlannerRules.markerAction`: a task map a Bell Ringer Echo or 夏目安安's purple tasks hold
    (`PlannerTasks.isLocked`, which also refuses a recommendation or slip for such a player;
    also after a relog, when matching falls back to the type) and a task gone or replaced (completed, rerolled,
    reset, another mod writing a fresh task of the same type) only clear the marker; a recommendation that would be
    expired on the next mood tick (`expiresBeforeNextMoodTick`: the world clock advances before entities tick, so the
    last tick it can complete and pay is `endTick - 1`) or whose holder is no longer a living participant is dropped
    with its task silently (no pay, no `TaskComplete`; Bell Ringer Echo precedent). A self-recommendation pays both
    the +75 and the reward.
  - Drain: `mixin/role/civilian/planner/PlayerMoodComponentPlannerDrainMixin` (common, `@ModifyExpressionValue` on the first
    `Map.size()` of `serverTick`/`clientTick`, `require = 2, allow = 2`, `remap = false`; chained with Noa's lock and
    the Abyss zone, never `@Redirect`; listed right after 橘雪莉's mood mixin) counts one task fewer while the marked
    task is held, floored at 0, and does nothing for a Noa-locked player. Not covered: the Perfumer's own corpse drain
    still scales with `tasks.size()`.
  - Next task: for a living planner in an ACTIVE round the world tick reads Wathe's private `nextTaskTimer` through
    the existing `mixin/wathe/PlayerMoodComponentAccessor` (read only, never written), learns the timer's real per-tick
    decrease from consecutive readings (`PlannerRules.nextTaskTimerRate`: an exponential average of the observed
    decreases, readings that jump up when Wathe re-arms the timer ignored, kept transient in the component; SparkTraits
    Anxiety makes it about 1.8) and publishes `ceil(timer / rate / 20)` seconds (`setNextTaskSeconds`, owner sync on
    change). It publishes -1 ("unknown") when no deal can happen (all four types held, or a Bell Ringer Echo or
    夏目安安's purple tasks holding generation: `canDealNextTask`) and for everyone else. Not detected: SparkTraits
    Minimalism's task cap.
  - State: `PlannerComponent` (`sparkdlc:planner_master_player`, `NEVER_COPY`, owner-only sync, appended in the
    CCA list after the Criminal Reasoner's; only 狮身豪's `sparkdlc:sphinx_hao_player` follows): the planner's ready tick (saved, so a mid-round relog keeps the cooldown) and next-task
    seconds (never saved), and on any player the recommended type and its end tick (at most one per player, saved). The server also keeps a transient reference to the
    exact Wathe task object it inserted (never saved or synced; a relog falls back to the type), and every reader
    (reward, lifecycle, drop, drain) goes through `isRecommendedTask` / `holdsRecommendation`, so a same-type
    replacement is never the recommendation. The forced-cooldown store `sparkdlc:planner_recommend` (store 32) only
    moves the ready tick later.
  - Coins and shop: `CanSeeMoney` ALLOW for a living planner, DENY otherwise (Hanna precedent); one `TOOL` row, the
    task slip for 50 (unlimited, Charisma discount).
  - Task slip (`PlannerTaskSlipItem` / `PlannerTaskSlipService`, `sparkdlc:planner_task_slip`, 任务单, `maxCount(1)`,
    registered in `SparkDlcItems` after 橘雪莉's items, followed only by 狮身豪's gun and ammo, listed after 橘雪莉's
    items; own 16x16 texture): any holder in an ACTIVE round,
    alive, present, not swallowed or stunned. Right-click rerolls the tasks of the targetable player under the
    crosshair within 32 blocks (server ray stopped by the first block; players hidden from the user, invisible or a
    Morphling corpse, are transparent like on the client; BEAR smoke hides nobody), or the user's own: the same count
    of distinct random native types, marker cleared. On another player the slip is always handed over and used up
    with the normal lines (`SlipVerdict.HAND_OVER`), even when nothing can be rerolled (no task, e.g. a NONE-mood
    role, or a Bell Ringer Echo holding the map; the reroll is then a no-op), so it is never a free role probe; only
    the user's own empty or held list refuses with a line and keeps it. The target's line
    (`message.sparkdlc.planner.task_slip`) names nobody, and neither does the user's (the user may be a disguised
    Morphling, invisible or in smoke); the replay keeps both. No item cooldown.
  - Replay (`PlannerReplay`): skill event `sparkdlc:planner_recommend` and item use `sparkdlc:planner_task_slip`,
    the other player as the event target; `replay.sparkdlc.planner_recommend[.self]` and
    `replay.sparkdlc.planner_task_slip[.self]`.
  - Deny lists: `use_planner_recommend` has its row in SparkFactionAPI's payload policy table with Tono Hanna's and
    泽渡可可's cells.
  - Client (`client/role/civilian/planner/`, presentation only): the shared ability key (G) branch in `SparkDLCClient` calls
    `PlannerClient.onAbilityKey` for the raw planner role and sends the payload with no prediction;
    `client/role/civilian/planner/PlannerTargeting` is the block-clipped 32-block pick shared by the key and the HUD (skips the
    viewer, spectators, the dead or non-participants, the invisible and Morphling corpses; BEAR smoke changes only the
    HUD hint, never the packet). `PlannerHud` / `PlannerHudRules` are a `RoleHudDispatcher` layer right after the
    Savior's (F1-hidden, confirmed server): two bottom-right rows, the next-task countdown (unknown at -1) and the
    recommendation line, which lift over the Saint's Karma line themselves (not in `SaintHudLayoutRules`).
    `client/mixin/role/civilian/planner/PlannerTaskRowMixin` (`MoodRenderer$TaskRenderer.tick` TAIL, `remap = false`, pinned in
    `watheClientMixinContracts`) restyles the local recommended task row (`PlannerTaskLine`,
    `task.planner_recommend.<type>`, planner colour, italic); a Bell Ringer Echo row wins (`PlannerTaskRowRules`).
  - Lang: `role`/`announcement` keys for `planner_master` and `sparkdlc.planner_master`,
    `tip.letter.planner_master.tooltip1`, the six client `hud.sparkdlc.planner.*` keys, `task.planner_recommend.*`
    (the target's task row, no format arguments), `message.sparkdlc.planner.*`, the slip's item name and tooltips,
    and the four replay keys.
- `role/civilian/fisher/`: Angler (`sparkdlc:fisher`, 钓鱼佬) rules and catch table, economy,
  bait shop, round-start rod, server-authoritative drink-tray fishing, transferable fish effects,
  Key Fish doors, tracked pufferfish, replay formatting, and lifecycle cleanup. Subpackages:
  `item/` (rod, bait, edible fish, Key Fish), `swordfish/` (the single-use Swordfish, its payload,
  server release pairing, consumption, and friendly-fire death), and `spirit/` (the Glimmerfish
  window, its `sparkdlc:fisher_spirit` component, door passing, collision exemption, owned
  invisibility, and safe door exit). Its mixins live in `mixin/role/civilian/fisher/` and
  `client/mixin/role/civilian/fisher/`; client presentation (Glimmerfish outlines and HUD, hidden hands,
  Swordfish crosshair and stab dispatch) in `client/role/civilian/fisher/`.
- `role/civilian/blind/`: the Blind (`sparkdlc:blind`, 盲人): `BlindRules` (ids and numbers), the
  owner-only `sparkdlc:blind` component (`BlindComponent` over the pure `BlindTimers`),
  `BlindParticipants` (shared real-role, ComTac and perception-range predicates), and
  `BlindFeatureService` (the single server wiring entry). Subpackages: `item/` (White Cane, ComTac
  VIII), `net/` (the `sparkdlc:blind_pulse` and `sparkdlc:use_blind_attune` payloads and the
  single `BlindPulseSender`), `perception/` (server sound and voice perception:
  `BlindPerceptionWiring` (events, the per-tick pass and cleanup), `BlindSoundPerception` (the mixin
  and voice entry points), the pure `BlindSoundRules` (filters, one-shots, radii) and
  `BlindSoundAttribution`, `BlindPulseFanout` (one source to every Blind in range),
  `BlindPerceptionTargets` (the listening Blinds), `BlindEmitterThrottle`, and `BlindVoiceInbox`
  (the voice-thread hand-off)), and `kit/` (cane, Attune, ComTac, economy, shop and lifecycle:
  `BlindKitWiring` (the kit's single server wiring: its own `sparkdlc:blind_finish_initialize`
  phase, `RoleAssigned`, `KillPlayer.AFTER`, `ResetPlayer`, `ON_FINISH_FINALIZE`, disconnect,
  `END_SERVER_TICK`, server stop, the item-frame and armor-stand use guards, and the blackout
  Blindness exemption),
  `BlindKitRules` (pure timing, gates, slots and money rules), `BlindLoadoutService` (grant,
  per-tick upkeep, strip), `BlindCaneService` (server-validated `Item#use` tap, public
  `sparkdlc:blind.cane_tap` sound, CANE pulse and in-window re-scan), `BlindAttuneService`
  (`sparkdlc:use_blind_attune`), `BlindShopService`, `BlindEconomyService`, `BlindInventoryRules`
  and `BlindItemDrops` (bound items), and `BlindSounds`). Its server mixins live in `mixin/role/civilian/blind/`
  (`ServerWorldBlindPerceptionMixin` and the bound-item `BlindKitDeathDropMixin`,
  `BlindKitDecoratedPotMixin`, `BlindKitPlayerDropMixin` and `BlindKitScreenHandlerMixin`); the
  optional Simple Voice Chat listener is `voice/BlindVoicePerceptionListener`, registered by `voice/SparkDlcVoiceChatPlugin`.
  Client presentation lives in `client/role/civilian/blind/`: `BlindClient` (module and pulse receiver),
  `BlindView` (the one activity predicate), `BlindPerceptionClientState` (pure pulse and
  perceived-player memory), `BlindClientStatus` (remaining-tick view of Attune for the HUD and the ducking),
  `BlindComTacHeadVisibility` (the in-round ComTac head hide), `render/` (the private echo post
  processor `BlindEchoView`, depth capture and fail-closed hint in `BlindRenderWiring`,
  `BlindEchoReveal` (where this frame's echo reveals non-player entities), the map-only depth `blind_map` (captured with
  the shared `client/render/BlockEntityDepthPass`), `BlindSilhouettePass`, the Iris check (`client.compat.iris.IrisShaderPacks#inUseOrUnknown`), the fog-culling guard
  `BlindTerrainFog`, and the outline overlay `BlindSeeThroughOutlines`, whose `add` other features call), `gate/` (`BlindClientGates` and the
  pure `BlindGateRules` behind the `BlindGate*` vetoes, client-only bumps, the plain
  `BlindCrosshair`, and the Attune ducking in `BlindAttuneDucking`) and `kit/` (the owner-only HUD, one Attune row,
  and the Attune key handler). Its client mixins live in `client/mixin/role/civilian/blind/`: the eleven
  `BlindGate*` vetoes, `BlindGameRendererMixin` (the end-of-frame pass), `BlindEchoSilhouetteMixin`,
  `BlindTerrainFogMixin`, `BlindDepthCaptureMixin` (the late depth copy), `BlindDoorDepthMixin` (the Wathe door
  depth seam), `BlindAttuneSoundSystemMixin`, and `BlindComTacHeadRenderMixin`.
- `client/inventory/armor/`: the four vanilla armor slots (`PlayerScreenHandler` 5..8) on Wathe's
  `LimitedInventoryScreen` for every player (D10), client presentation only, shown in the 装备 panel left of the
  inventory block (see `docs/core/CONTEXT.md` for the panel and its neighbours).
  `LimitedInventoryArmorLayout` (pure panel geometry, slot ids, the shift-click plan and the full-hotbar rule),
  `LimitedInventoryArmorSlots` (gate, `panelOf`, slots, shift-click and pick-up
  adapters) and `LimitedInventoryArmorPanel` (the panel as a visible, inactive `ClickableWidget`, and its look); BEAR
  WP4 adds the headset slot (rules below). Its one
  mixin, `client/mixin/inventory/LimitedInventoryArmorSlotsMixin`, has seven seams on Wathe's
  `LimitedHandledScreen`, each pinned in `watheClientMixinContracts`: `init` TAIL adds the panel widget (and one left
  of it that draws the body health figure there instead of the HUD corner and keeps the overlays off it),
  `render` TAIL hands an unset `focusedSlot` to a hovered armor slot (and, while the body figure shows, outlines the part of it under
  the mouse and, with an empty cursor, shows that part's tooltip), `getSlotAt` RETURN answers
  armor slots where no hotbar slot hit, `isClickOutsideBounds` RETURN keeps a Touchscreen tap on the
  装备 panel inside, a `@WrapOperation` on the `onMouseClick` call in `mouseClicked` turns an eligible
  shift + left press into one vanilla `SWAP`, and `close` HEAD plus the `tick` INVOKE before
  `closeHandledScreen` (Wathe's forced close during a fade or after death) run the close-time
  return below before the close packet. A hovered armour or headset slot gets vanilla's white slot highlight. Rules:
  - **Gate.** The panel is added at `init` only for `LimitedInventoryScreen` on a
    `PlayerScreenHandler` and a confirmed SparkDLC server; that gate is cached at `init`
    (`LimitedInventoryArmorSlots.Gate`), every other seam acts only while it is open, and the panel they all read is
    recomputed from it on each call (`sparkdlc$equipmentPanel`). Elsewhere Wathe's hotbar-only screen is untouched.
  - **Server.** Unchanged. Every move is a vanilla click (PICKUP, QUICK_CRAFT drag, PICKUP_ALL,
    number-key or shift `SWAP`) that the server checks with `ArmorSlot.canInsert` /
    `canTakeItems`. No packet, NBT or server mixin.
  - **Shift-click** (mouse mode, one `SWAP` either way). Hotbar item → its preferred armor slot when
    empty (as vanilla quick-move would); worn piece → first empty hotbar slot (Wathe hides the main
    inventory vanilla would fill). To and from the second row a `SWAP` cannot name the slot, so the
    move is PICKUP clicks on the source, then the destination (`planShiftMove`): a second-row item →
    its empty armor slot, else the empty headset slot that accepts it; a worn piece → first empty
    second-row slot when the hotbar is full. A destination that does not take all of it gets the rest
    clicked back into the source. Any other second-row item → first empty hotbar slot by one `SWAP`
    (`planSecondRowToHotbar`: vanilla's quick-move into the hotbar, which Wathe's screen never sends;
    the same packet as that hotbar slot's number key, so bound-item rules and the Psycho second-row
    freeze answer it unchanged; no top-up of a partial stack). Anything else, a second-row item with a
    full hotbar included, stays Wathe's PICKUP.
  - **No shown room** (mouse mode). Shown slots are the hotbar, plus the second row (inventory
    27-35) with SparkFactionAPI 0.1.5.13+, whose `getEmptySlot` fills that row before hidden 9-26.
    A worn piece cannot be picked onto an empty cursor while every shown slot is taken (a vanilla
    close puts it in the hidden main inventory); the press sends nothing, and number-key swaps
    still exchange it. Touchscreen release pick-ups are not guarded. In either mode, while every
    shown slot is taken a close first clicks a cursor armor piece back into its own empty armor slot
    (one vanilla PICKUP); with a free shown slot vanilla's close offer already lands there.
  - **Layout.** The 装备 panel (`LimitedInventoryArmorLayout.panel`, owner 2026-12-05; it replaced the 2026-11-30
    brass 装备 block, which had replaced the Wathe-bitmap 2x2 armour block and the separate headset cell): right edge
    `X-4`, centred on the 176x54 two-row block and kept between the second row's top and `Y+72` (clear of Wathe's
    shop row and the role head rows), below the top HUD band and the top-left HUD's flag row. The slot column head,
    chest, legs, feet on an 18 px pitch with the headset slot at the bottom sits 2 px inside the 22x94 panel, all five
    always; while the body health figure shows it is drawn 4 px left of the panel with no backdrop (owner
    2026-12-07; `Panel.figure`), not in the HUD corner. Drawing and hit-testing read the same squares; a square is the item cell plus Wathe's 1 px slot slack.
    Each is a dark square in a 1 px grey outline; an empty one (no item, no drag preview) shows the slot's own empty
    icon (`Slot.getBackgroundSprite`: vanilla's empty-armour sprites, the headset's `empty_slot_headset`); items,
    durability bars and cooldown sweeps are Wathe's `drawSlot`, translated into the square.
  - **Neighbours.** The info card and the guidebook route around the panel because it is a visible
    `ClickableWidget` child; being inactive, it never consumes a click.
  - **Headset slot** (BEAR WP4, E1). The real handler slot 46, which `HeadsetPlayerScreenHandlerMixin` appends to
    every `PlayerScreenHandler` on both sides, shown for every player whenever the 装备 panel is (owner decision
    2026-11-30: five slots always; it was shown only to players with an accepted item to wear or buy). The same seven
    seams hit-test, focus, shift-click (one `SWAP` between the hotbar and slot 46), guard the empty-cursor pick-up and
    return an accepted cursor item on close, exactly like an armor slot; the server checks `HeadsetSlot.canInsert`
    (only the earplugs and the ComTac, one at a time), so showing it changes no rule.
- `PoliceSlotAssignmentService` (`role/civilian/judge/`) with `mixin/role/civilian/judge/PoliceSlotAssignmentMixin`
  and `mixin/role/civilian/judge/PoliceRoleHistoryMixin`: police-slot ownership. Judge, Emma, the Control Expert, the
  Seeker, USEC and the Black Raven share the Vigilante slots uniformly through `VARIANT_IDS`; no variant owns a
  separate slot mixin. A Vigilante slot draws only from the eligible variants nobody holds yet; the
  plain Vigilante appears only once all of them are held (or none is eligible). The Veteran slot
  (every third police slot) is unchanged.
- Police gun parity: Wathe's server gun receiver gives innocent non-Vigilante shooters a 15 s
  cooldown and -0.35 mood per hit. Each SparkWitch police role has its own additive OR-wrap of all
  four `isRole` calls that also answers "Vigilante" for that role, so it gets the 10 s revolver
  cooldown and no mood penalty. Innocent-shot punishment is unchanged. The wraps are
  `mixin/role/civilian/judge/JudgePoliceGunMixin`, `mixin/role/civilian/emma/EmmaPoliceGunMixin`,
  `mixin/role/civilian/controlexpert/ControlExpertPoliceGunMixin`, `mixin/role/civilian/seeker/SeekerPoliceGunMixin` and
  `mixin/role/killer/blackraven/BlackRavenPoliceGunMixin` (raw role, so a disguised Raven keeps it; the M1 overlay wraps the callee), plus
  the Knight's `mixin/role/civilian/knight/KnightPoliceGunMixin` and the Savior's `mixin/role/civilian/savior/SaviorPoliceGunMixin` (its revolver only
  reaches the hand through the innocent-kill punishment). Owner rule 2026-11-16: police roles keep 10 s, everyone else
  15 s. A new police role needs its own wrap; registering in `PoliceRoles` is not enough. A non-police role gets no
  such wrap: the Recruit's `mixin/role/civilian/recruit/RecruitGunSanityMixin` answers only the first `isRole` read (ordinal 0, the
  mood check), so its gun kills cost no mood while its revolver stays at 15 s.
  USEC has no wrap because it carries no revolver: the AXMC fires through its own `sparkdlc:fire_usec_rifle` path,
  never Wathe's gun receiver.
- `client/role/witch/grandwitch/factor/`: low-priority fallback outlines after ordinary instincts and hiding: Emma pink, then the role
  colour of a self-made witch (the server-sanitized `isRoleColored` set, colour from Wathe's synced role map, no role
  dependency), then the factor violet.
- `client/role/civilian/emma/`: shared-key dispatch and role-owned target HUD; no witch inventory panel.
- `client/role/civilian/judge/`: primary-key selector and the role-owned bottom-right line (`JudgeHudRenderer`: "press key to
  judge, 50 coins" or the coin requirement below 50, both from `JudgeRules.JUDGMENT_COST`). `WitchSkillHudRenderer` dispatches it right after Emma,
  gated by `JudgeClientModule.ownsHud` (the selector gate minus Grand Witch Fear); no witch inventory panel.
- `mana/`: mana economy and natural-regeneration runtime.
- `component/`: CCA ids, stored fields, sync/NBT codecs, and narrow state
  operations used by the owning runtime Modules.
- `compat/`: optional or version-sensitive cross-mod Adapters.
- `inventory/LimitedInventoryRows` (was `bridge/witch/SparkFactionSecondRowCompat`): the two-row limited inventory gate. Every admitted
  SparkFactionAPI (floor 2.0.0; the row first shipped in 0.1.5.13) shows it, so `isSecondRowShown()` is always
  true and the old one-row version detection is gone: Wathe's in-round inventory also shows main slots
  27-35 directly above the hotbar, and `getEmptySlot` fills 0-8, 27-35, then 9-26. Callers: bound-item displacement (Blind cane, Time Stealer Clock and Gift Watch, Abyss Listener
  gun: a full-hotbar re-grant moves the displaced item into the slot a removed stray vacated, but
  never into hidden storage while the shown row has room), Potion Gunner launcher placement and
  keeper move, shell returns and surfacing, the Seeker's swallowed-car return, USEC round purchases
  (`UsecShopPurchase` tops up 27-35 only while the row is shown), the 装备 panel's armor slots, and the info card's reserved
  inventory block. Hotbar-only rules are unchanged: a bound item in 27-35
  is still a stray.
- `cooldown/provider/`: SparkWitch's registrations with the SparkFactionAPI forced-cooldown contract
  (`cooldown.api.ForcedCooldowns`): role-skill stores for SparkWitch and NoellesRoles counters, the SparkWitch item
  nominal-cooldown provider (the Seeker camera's 45 s is in it), and the Seeker car item exemption. `RoleForcedCooldowns.register()` runs once from
  `SparkDLC#registerOwnRoleGameplay`, right after `RoleEvents.register()`. `RoleItemCooldownReleases` releases the
  SparkWitch timers behind an item whose vanilla cooldown is removed (`mixin/cooldown/provider/RoleItemTimerReleaseMixin`). For the
  admin clear alone (its `afterAdminRemove`, an `AdminCooldownClear` listener registered by `RoleForcedCooldowns`), it also exempts the item from Saint Karma.
- `event/RoleEvents`: watch-only registration/lifecycle aggregator.
- `record/AchievementRecords` (W part, beside the S part of the role kits): the SparkWitch writers of the cross-mod achievement record contract (2026-10-09, W2-W7),
  match-record events that SparkAssist reads from SparkFactionAPI's round-end broadcast to award local hidden
  achievements. Event types and field names are frozen: `sparkdlc:wind_spirit_fall` (`actor` Wind Spirit, UUID
  when offline; `target` victim), `sparkdlc:sabotage` (`lamps`), `sparkdlc:curse` (`targets`),
  `sparkdlc:murder_sense` (`duration` ticks), `sparkdlc:black_raven_perceived` (`target`, `actor_faction`, `role`,
  `faction`) and `sparkdlc:holy_flash_burst` (`affected`, `affected_others`; owner UUID as `actor` when the thrower
  left). Each is written through Wathe's `GameRecordManager.event` builder after its feature's success checks, has
  no replay formatter (Wathe's replay skips it), and swallows a recording failure. W1 adds `distance` (player hit
  only) and `scoped` to the existing USEC `sparkdlc:usec_rifle_fire` item use (`UsecReplay.fireData`). Record only:
  no gameplay, balance or kill-credit change. Hooks: `SaboteurAbilityService.use` (the lamps
  `SaboteurLightOutageService.activate` turned off, lit and powered before), `CurserFeatureService.use` (after the
  cooldown and the confusion), the Murder Sense activation effect, `BlackRavenPerceptionService.tick` (a reveal; its
  `role` is the target's real role read from the game at that moment, since the snapshot holds no role),
  `HolyFlashEntity.burst` (`HolyFlashBurstTally`), and `role/civilian/windspirit/WindSpiritFallRecords`:
  `mixin/role/civilian/windspirit/WindSpiritKnockRecordMixin` (`ServerPlayerEntity#onExplodedBy`, TAIL, observe only) notes a promoted Wind
  Spirit's wind charge catching a living participant in `WindSpiritKnockLedger` (latest knock per victim, 10 s
  window, cleared by reset, any death and round end), and a `wathe:fell_out_of_train` death inside the window records
  the event from `KillPlayer.AFTER`, after Wathe's own `death` record.
  Batch 2026-10-14 (W8-W17, same rules; `target` is a UUID when that player is offline):
  `sparkdlc:ninja_parry` (`actor` Ninja, `target` attacker, `death_reason`, `weapon` = attacker main-hand item id;
  `NinjaFeatureService.parry`, from the kill hook or a hit in health mode, never for a Ceremonial Sword blow that
  pierces the parry),
  `sparkdlc:poison_apple_take` (`actor` placer, UUID when offline; `target` taker; `poisoned` only on the poisoned
  second serving; `PoisonApplePlateService.recordSuccessfulTake`, after the serving is marked),
  `sparkdlc:perfume_mark` (`PerfumeEssenceItem.useOnEntity`, after the mark and the essence spend),
  `sparkdlc:prophecy` (`target` dead victim, `guess` cause group id, `correct`, `attempt` 1-based on this death via
  `ProphetProphecyRules.attemptNumber`, `killer` + `killer_faction` only when a correct guess revealed someone;
  `ProphetProphecyService.confirmGuess`, after the charge and cooldown), `sparkdlc:saint_karma` (`actor` dead Saint,
  `target` killer; only when `SaintKarmaService.inflict` passed the immunity check, i.e. a killer who received Hellfire), `sparkdlc:judge_verdict`
  (`sentenced` = the defendant had killed this round, `kills`, `condemned` = a death sentence, `duration` = the longer
  of the reveal and the kill ban in ticks, `Integer.MAX_VALUE` for a death sentence, 0 when acquitted; every charged
  judgment in `JudgeRuntime.confirmSelection`; `condemned` replaced `required_kills` with the owner's sentence tiers of
  2026-12-07, and 法外狂徒张三, `SparkRoleRecordRules.killedWhileSentenced`, still reads `sentenced` and `duration`),
  `sparkdlc:emma_hunt_reward` (`target` Witch Factor holder; when
  `EmmaGunCycle.confirmKill` grants the reward), `sparkdlc:seeker_mark` (`target` breaker, `duration`; after
  `SeekerMarkService` applies the mark) and `sparkdlc:magician_puppet_kill` (`weapon` `wathe:knife`/`wathe:bat`/
  `wathe:revolver`, `disguise_player`, `disguise_dead` read before the kill; `MagicianPlaybackActionExecutor.puppetKill`,
  only when the target was alive before and dead after). W16 adds `bone_setting_absorbed` to the existing
  `sparkdlc:hunter_trap_triggered` global event: `HunterTrapEntity.trigger` now applies the injury first and records
  after it (the injury writes no record; the trigger record still precedes the trap poison's), every earlier field
  unchanged.
- `util/hitscan/`: server-side lag compensation for hitscan weapons. `PlayerHitboxHistory` keeps a
  one-second, server-thread-only ring buffer of player hitboxes (never saved, synced, or sent);
  `HitscanLagRules` owns the ping-based rewind window and swept volumes. Used by the Hunter
  double-barrel shotgun (to confirm its client aim claim, below), the Murderous Witch Death Ray, the Control Expert
  Taser, the Abyss Listener Shriek Gun, the USEC rifle (its whole bullet path against `hitVolumes` grown by 0.1), and
  the Black Raven Feather Blade (whose sight and feet-distance reach are taken at the rewound hit);
  client crosshair hints keep current volumes (`health.hitbox.PlayerHitVolumes.current`). With health mode on the
  volumes are the nine body-part boxes, not the vanilla box (owner 2026-12-03): one track per part, the current pose
  then the poses `health.hitbox.BodyPoseHistory` kept at the same ticks, each swept like the vanilla box (the
  hittable / connected cut-offs are still decided on the vanilla boxes). Known trade-off of a nearest pick over the whole window: against a running
  target the hit zone reaches from where the shooter saw it to where the server has it now (~2 blocks ahead at sprint
  and 100 ms), which players read as shots "offset by movement speed". The Potion Gunner shell's in-flight player
  check uses `projectileHitVolumes`, which rewinds only the ping-independent view delay: the gunner's client also
  simulates the shell, so the ping cancels.
- Hunter shotgun aim claim (revolver parity, 2026-10-21; `role/killer/hunter/HunterShotgunAim`,
  `HunterShotgunAimClaims`, `net/HunterNetworking`, client `client/role/killer/hunter/HunterShotgunAimClient` and
  `client/mixin/role/killer/hunter/DoubleBarrelAimClaimMixin`): at the head of the client's `interactItem`, whenever that hand holds
  the shotgun, the client sends stable C2S `sparkdlc:double_barrel_aim` (`rayCount:varint`, then per ray
  `count:varint, ids:varint[count]`; at most 9 rays of 8 ids; malformed → empty claim, 2026-10-29) with one list per ray
  of the shot its top shell will fire (`DoubleBarrelShotgunItem.shotAims`: 1 slug ray, 9 buckshot pellet rays), each
  naming every other player whose current client box (+0.1) that block-clipped ray enters, nearest first. Every use
  packet thus follows its claim, including the held-trigger repeat that vanilla sends without calling `use` while the
  client still predicts the 4-tick follow-up cooldown. The receiver stores it synchronously (Fabric queues payloads with
  vanilla packets, so it lands first); the server `fire` takes it once (fresh for one tick) and splits it per ray with
  `HunterShotgunAim.claimForRay`: an empty claim misses on every ray, and a claim with another ray count (the client
  still saw the other shell on top) is ignored like no claim. Per ray, `HunterShotgunAim.confirmAll` keeps every
  server-eligible claimed player whose `hitVolumes` grown by 0.5 meet the server's ray (pellets pierce players); the
  first eligible one that fails stops the ray (never passed through to a player behind); ineligible ones are
  transparent. Without a claim the server's nearest-first pick over rewound volumes runs per ray; a Magician puppet
  proxy (a `FakePlayer` sharing its owner's UUID) never reads one, so it cannot use up the owner's claim. The payload is
  on no deny-list: it fires nothing, and the shot stays on the guarded vanilla use path.
- Hunter shotgun shells (2026-10-29; `DoubleBarrelAmmoItem` with `DoubleBarrelShellItem` = 霰弹 buckshot, item id
  unchanged, 150 coins, and `DoubleBarrelSlugItem` = 独头弹 slug, 50 coins). The gun keeps a last-in-first-out stack in
  custom data `ShellStack` (digits `HunterRules.SHELL_BUCKSHOT` 0 / `SHELL_SLUG` 1, cleaned by `sanitizeShellStack`);
  `LoadedShells` still mirrors the count and an item with only that count reads as buckshot. A slug fires one centre
  ray at `SLUG_RANGE` 15 and kills its first victim (the old shot). Buckshot fires 9 pellet rays at `SHOTGUN_RANGE` 8,
  the vanilla look plus eight at ±`SHOTGUN_SPREAD_DEGREES` (3°, 2026-11-01; was 1°) in yaw/pitch, and kills
  `HunterRules.buckshotKillCount` = floor(hit rays / 3) of the nearest distinct victims (2026-11-01; was ceil): 1–2 hit
  rays kill nobody, 3–5 one, 6–8 two, 9 three, never more than the distinct victims. A Raven Form crow's rays count the
  same way for its owner, while a single pellet still ends a Magician puppet or breaks a Seeker device; a 1–2-ray graze
  records `hit` with no target. `DoubleBarrelShotgunItem.fire`
  resolves in three phases so no interceptor is written before every ray was read: (1) read-only per ray, the pierced
  players, then the crow (`BlackRavenCrowHits.onShotgunFired`, returns owner + entry), the puppet
  (`MagicianPuppetHits.shotgunPuppetOnRay`) and the Seeker device (`SeekerDeviceHits.shotgunDeviceOnRay`) against that
  ray's nearest player; (2) the frozen `SeekerDeviceHits.onShotgunFired(PlayerEntity, T, double)` once for the centre
  ray at the fired range (skipped when a crow or puppet took it): SparkStrength injects its Bomber drone and Partygoer
  steps there by name and promises "the caller hits nobody", so a drone or Partygoer that takes the centre ray in front
  of an aimed player (or in front of the centre ray's device, which then survives the call) absorbs the whole shot;
  (3) each absorbing puppet ends once (`endShotgunPuppet`), each absorbing device breaks once (`breakByShotgun`), then
  the kills, the junction box and the record (`hit_rays`, `victims`, target = first killed). The shot sound
  `sparkdlc:item.double_barrel.shot` plays from the shooter's eye; its stereo file is spatialized on the client
  (`client/role/killer/hunter/DoubleBarrelShotAudio`, `client/mixin/role/killer/hunter/DoubleBarrelShotSoundSystemMixin` wrapping the first
  setup `Channel$SourceManager#run` in `SoundSystem#play`, OpenAL Soft `AL_SOFT_source_spatialize`, fails closed to
  non-positional stereo) so it has a direction and fades out at its 16-block `attenuation_distance`.
- Hunter shotgun muzzle flash (PR #201, 2026-11-09; revolver parity, presentation only). The server branch of
  `DoubleBarrelShotgunItem.use` sends Wathe's `ShootMuzzleS2CPayload` to every tracking player and to the shooter
  (`sendMuzzleFlash`). The world flash (Wathe's yellow `GUNSHOT`) sits where Wathe's own `wathe:guns` held-item hook
  records it, with the revolver's offset (about one pixel off the shotgun's barrel tip): the shotgun is in that tag,
  and Wathe's hook translates the shared matrix without popping it, so no SparkWitch hook may record a second
  position there (the offsets would add). A Magician puppet proxy is never
  spawned, so it spawns a server `GUNSHOT` at its eye instead, like the puppet revolver replay. The shooter's
  first-person hand flash (`client/role/killer/hunter/DoubleBarrelMuzzleFlash`, Wathe's revolver flash shifted to the sprite's
  barrel tip, mirrored for the left hand, drawn only in the hand rendering the shotgun by
  `client/mixin/role/killer/hunter/DoubleBarrelHandFlashMixin`) is predicted through the `DoubleBarrelShotgunItem.installClientShot`
  seam, then paired with the shooter's own muzzle packet (`DoubleBarrelOwnMuzzlePacketMixin` at the head of Wathe's
  receiver, `DoubleBarrelMuzzlePredictions`, 40-tick window): a packet with no prediction is a shot the client did not
  predict (the held-trigger repeat), so the flash is shown then, once. Revolver-family packets for the shooter are
  ignored unless the shotgun is in the main hand, or in the off hand under a main hand without a `wathe:guns` item.
- `util/OffMatchUse`: the owner rule (2026-10-04) for heavy weapons any holder may use (Anti-Tank Launcher and shells,
  Shriek Gun, SparkStrength M67, and the USEC AXMC with its attachment actions). `mode` gives a living participant of
  an `ACTIVE` round a match shot, refuses a dead one, and gives anyone else a presentation-only shot;
  `isMatchParticipant` scopes the bound-item rules and splits the Ninja Grappling Hook gate (`NinjaRules.mayGrapple`).
  Since 2026-11-30 the Shriek Gun and the launcher with its shells are bound to the holder's life, not the role:
  their sweeps strip only a participant who is not playing and alive.
- `util/TickTime`: the shared tick-to-second roundings (`ceilSeconds` = 0 at or below zero, else rounded up;
  `ceilSecondsUnclamped` = `Math.ceil(t / 20.0)`; `ceilSecondsAtLeastOne`; `ceilSecondsRaw` = `(t + 19) / 20`). They
  differ only for zero and negative input; every call site keeps the variant it used before (2026-10-22).
- `util/StaggeredSweep.isDue(worldTime, entityId, interval)`: the per-player sweep offset
  `Math.floorMod(worldTime + entityId, interval) == 0`; each owner keeps its own interval constant.
- `util/RoundParticipants` (2026-10-22): the one living-round-participant predicate. Named `Profile`s are ordered
  `Gate` lists that all include Wathe `isPlayerPlayingAndAlive`; a null player never passes. Gates run in the declared
  order and stop at the first failure, so the SparkTraits gates (Last Stand pending via the Abyss bridge, Last Escape
  via the killer bridge) run last. `test(player)` reads the player's own world; `test(player, game)` reads the caller's
  component for `HAS_ROLE`/`STATUS_ACTIVE`. Profiles: `ROLE_HOLDER` (Control Expert, Bell Ringer Echo, Time Stealer
  targets), `CONNECTED_ROLE_HOLDER` (Witches' Sabbath, `SeekerTargeting.isRoundParticipant`), `LIVING_SURVIVOR`
  (`FisherParticipants`, Blind money; no Wraith or role gate), `SWORDFISH_TARGET` (status exactly ACTIVE, not an active
  Wraith), `ABYSS_TARGET`, `RIFT_ENTRANT` (no role gate), `JUDGE_ACTIVE`, `CROW_LANDING` (creative players and Wraiths
  pass) and `MINI_WITHER_TARGET` (Wraith checked on the server only, Last Escape before the role). The differences are
  each site's existing rule. `OffMatchUse.isMatchParticipant` and `SeekerTargeting.isActiveParticipant` stay separate.
- `util/GiveCommandDropScope`: marks, by stack identity and per thread, vanilla `/give`'s cosmetic pickup-animation drop
  (the shared count-1 template). `mixin/minecraft/GiveCommandDropScopeMixin` (common config) is the one `@WrapOperation` on
  `GiveCommand.execute`'s second `dropItem(ItemStack, boolean)` (ordinal 1); ordinal 0, the real remainder drop, stays
  outside. It is read by the drop guards that copy or empty a refused drop, each only cancelling the marked template:
  `PotionGunnerLoadoutService.interceptDrop` (launcher and shells),
  `BlindItemDrops.intercept` (ComTac), `TimeStealerItemDrops.intercept` (stamps) and, since 2026-12-01,
  `item/BoundItemRules.keepRefusedDrop` (Clock, Gift Watch, White Cane, Black Raven ledger and mask, Toll Bell, Prophet
  Necrology: a refused drop goes back to a living holder of any role). The other bound-item guards only cancel
  (Vendetta knife) or hand back only the cursor stack (Abyss Listener), which `/give` never drops, so they do not read it. The USEC items
  have no refused-drop guard since 2026-11-05 (only a dead player's drop vanishes), so `/give` of them is vanilla.

## Runtime Invariants

Identity colours (owner 2026-12-07: "所有角色的颜色过于相似了…甚至一模一样"). Every SparkDLC role's colour is at least
CIEDE2000 ΔE 10 from every other role's colour in the game: the other SparkDLC roles, the five Wathe roles and every
role of the pinned NoellesRoles jar (Wathe and NoellesRoles colours are never changed). 42 colours moved on that day,
each to the nearest colour that met the spacing, so most kept their hue. A new role, or a changed colour, is checked
against the same list before it lands. Themed UI accents that once copied a role colour (the Prophet's prophecy
screen gold, the Judge's selection panel, Koko's live page, the Black Raven ledger, the M32 HUD) kept their old
values: they are art, not identity. Crossover roles are the exception (owner 2026-12-08: "联动角色保持在残月的身份色好了"):
the Magic Apprentice (#3E8FD2), the Maid Sakuya (#A4ADC1), the Rival Blades (#E63946), the Cat Necromancer (#FFAEC9)
and the Cat Killer (#FF508C) keep their StarRailExpress colours even where they sit
closer than ΔE 10 to another role.
身份色（所有者 2026-12-07）。每个 SparkDLC 职业的颜色与游戏中其他所有职业颜色（其余 SparkDLC 职业、Wathe 的五个职业、
固定版本 NoellesRoles jar 中的全部职业；Wathe 与 NoellesRoles 的颜色从不修改）的 CIEDE2000 色差至少为 10。当天改了
42 个颜色，每个都换成满足间距的最近颜色，大多保持原色相。新职业或改色前要对照同一列表检查。曾照抄职业色的主题界面
点缀色（先知预言界面金色、法官选择面板、可可直播页、黑鸦账本、M32 HUD）保留旧值：它们是美术，不是身份。联动职业例外
（所有者 2026-12-08）：魔法学徒（#3E8FD2）、女仆长咲夜（#A4ADC1）、对立双刃（#E63946）、猫娘召唤师（#FFAEC9）与猫娘杀手（#FF508C）保留残月身份色，即使与其他职业的色差不足 10。

Blast cover (owner 2026-11-27). The player check shared by the Wathe grenade (radius 3), the M67 (5), the
Bomber's bomb drone (4) and the Perfumer's cooling oil (2.5), `item/grenade/GrenadeBlastService.filterVictims`, no
longer routes around obstacles. A player whose feet are inside the radius is hit when at least 9 of 27 points in their
box are reached in a straight line from the centre of the blast entity's box. The reach a ray uses is its length plus,
for every block collision box it crosses, the length inside times `reachPerBlock(hardness) - 1`, with
`reachPerBlock(h) = (5 + h) / (5 - h)` (`GrenadeBlastGeometry`): hardness 0.5 (Wathe furniture) uses 1.22 per block,
2 (marble, metal sheet) 2.33, 3 uses 4 and 4 uses 9. Hardness 5 or more, negative hardness (unbreakable: Wathe's steel,
wood panelling, hull and culling glass, train doors) and unloaded chunks stop the ray, so the train's walls, windows and
doors stop it. The mod's own yellowed wallpaper and damp carpet blocks copy wool (0.8, 1.38 per block) and give
little cover; thin glass panels and vent hatches (0.3, 1/16 thick) almost none. The boxes come from the same walk as
`getBlockCollisions`, with the blast entity as shape context, so player-only door passing never changes the cover.
Every other target of a sphere blast uses the same rays through `GrenadeBlastService.targetCover(world, center,
radius, context).reaches(reference, samples)`: Seeker devices (`SeekerDeviceHits.onBlast`: Wathe grenade, M67, Potion
Gunner shell), Magician puppets (`MagicianPuppetHits.onBlast` / `onM67Blast`), Black Raven crows
(`BlackRavenCrowHits.onBlast` / `onGrenadeBlast` / `onM67Blast`, `SparkRoleApi.killCrowsInBlast`), Bomber drones
(`DroneCombatService.breakDronesInBlast`, `DroneHitGeometry.caughtInBlast`) and Partygoers
(`PartygoerWeaponHits.onBlast` / `onGrenadeBlast`, `PartygoerHitGeometry.caughtInBlast`). Each keeps its own sphere
test on its reference point (box centre; a Partygoer the nearer of feet and body centre) and its own sample points,
and is caught when the ray to some sample adds, inside blocks, at most the reach left after the reference distance:
in open air this is the old plain sphere, a stopping block on every sample ray protects as a blocked line of sight
did, and soft blocks only shorten the reach. The walk's shape context is the blast entity for drones and Partygoers
and absent for the rest, as their old line of sight had it; the block snapshot is taken on the first `reaches` call,
so a blast with no target in range walks no blocks. The Potion Gunner's four shells use the same rays in cube form
since owner 2026-11-30: first the TR shell ("炸的范围不知道为什么奇小无比", which also grew its cube from 5 to 9; 10
since owner 2026-12-05, "爆炸范围扩大到半径为 5"), then
GW-DK, GW-AC and GW-MR ("剩下三种弹也改成手雷一样的射线"). Until then every shell's cube check needed a clear COLLIDER
line to one of 3 sight points, so any block with a collision box protected whoever stood behind it.
`role/witch/potiongunner/shell/PotionBlastCover` (`of(world, center, type)`, `catches(entity)`,
`reaches(cubeDistance, samples)`) has no per-type branch: it asks `targetCover` with half the cube edge as the radius
(N/2: 2.5 for GW-DK, 3.5 for GW-AC, 1.5 for GW-MR, 5 for TR) and no shape context. A target whose body overlaps the
N×N×N cube is caught when, for one of its three sight points (feet + 0.1, body centre, eyes), the ray from the blast
centre adds, inside blocks, at most the reach left: N/2 minus the Chebyshev distance from the centre to its box
(`PotionBlastRings.cubeDistance`, 0 when the centre is inside the box). In open air this is the plain cube; soft
blocks only shorten the reach; hardness 5 or more, unbreakable blocks and unloaded chunks still stop it. It is the
player rule of all four shells and the rule for what only the TR cube catches besides players: Raven Form crows
(`PotionBlastResolver.addCrows`), Magician puppets (`MagicianPuppetHits.onPotionShellBlast`) and Partygoers
(`PartygoerWeaponHits.onPotionShellBlast`, which keep their own measure, `PartygoerWeaponRules.shellCubeDistance`:
feet inside the horizontal square, body overlapping the vertical slab, samples feet, body centre and eyes).
Unchanged: where a shell that hits a body bursts (`PotionShellEntity.bodyBurst`, still clear COLLIDER segments), the
launcher backblast lanes, the Mini Wither burst, the Holy Flash, and melee and gun line of sight.

Blasts in health mode (owner 2026-11-30). With `sparkdlc:health_mode` on, a player the body-health pool covers
(`Attacks.landsOnPool`: playing and alive in the running round) is no longer judged by the player rules above
by the four damaging blasts: the Wathe grenade, the M67, the bomb drone and the TR shell. The blast casts 1000 rays
(`GrenadeBlastRules.BODY_RAY_COUNT`) from its centre, in the same evenly spread directions every time
(`item/grenade/BlastRayGeometry`, a Fibonacci sphere), at the seven body-part boxes of every covered player at their
current server-side pose (`health.hitbox`, nothing rewound). A ray damages the part it strikes first and stops at
that body: bodies shield what stands behind them, and a blast whose centre is inside a part box (an M67 at rest
between someone's feet) puts all 1000 rays into that part of that player and strikes nobody else. The ray keeps the
hardness rule of the blast cover: the reach it has used to the point it strikes plus what the crossed blocks add
must be within the blast's reach, a stopping block stops it, a centre inside a stopping block strikes nothing. Reach:
3 / 5 / 4 blocks of ray length for the grenade / M67 / drone, and for TR half its cube edge (5) measured as the
cube measures (the largest offset on one axis), so in open air a TR ray ends where it leaves the 10×10×10 cube. Damage
per ray, in vanilla points (10 body points each): grenade 3 (`GrenadeBlastRules.WATHE_RAY_DAMAGE`), M67 2
(`M67Rules.BLAST_RAY_DAMAGE`), drone 2 (`DroneRules.BOMB_BLAST_RAY_DAMAGE`), TR 5 (`PotionGunnerRules.TR_RAY_DAMAGE`).
Per victim all the rays of one blast are one hit through the victim's armour (`BlastBodyRays.strike`, one attack
through `Attacks.strike` from the blast centre; a victim the blast cast no rays at, or a Raven Form crow's owner
caught through the crow, is an outright attack, the blast's old kill), and only a victim the hit leaves lethal is
killed, by the blast's
original kill call: the same killer and the same death-reason object (`GameConstants.DeathReasons.GRENADE`,
`Noellesroles.DEATH_REASON_BOMB`, `SparkDlcDeathReasons.POTION_SHELL`) inside the same scopes and wrappers, so
shields, the Judge cause bridge, the bomb bounty, the weapon hint and the crow kill link behave as for any blast
kill. A survivor is wounded, shows a hurt, and reaches no kill call. In open air a standing player facing a blast on
the floor takes about 56 rays at 1 block, 21 at 2, 11 at 3, 5 at 4 and 3 at 5 (it varies a little with the bearing).
Only covered players' bodies stop or receive rays; a covered player in a Last Escape window neither. Players the pool
does not cover (health mode off, anyone outside the round) keep `filterVictims` / `PotionBlastCover` and the outright
kill, and so does every non-player target of every blast: those passes are untouched and still run after the
players. A Black Raven whose body was only wounded is therefore still killed through a crow the blast catches (the
grenade's crow pass skips only owners whose kill was attempted; the M67 and drone passes skip the dead; TR attaches
the caught crow to the body hit, `PotionBlastHit.crow`, and kills through it after the body damage). TR's survivor
fallback and its +15 reward are keyed as before, to a caught target that is still alive and to a caught target: in
health mode "caught" means struck by at least one ray. None of the four blasts has a friendly-fire punishment of its
own (Wathe's `shot_innocent` is for guns, and the mod's 小脑 rules name the knife, pushes and other weapons); what
follows a blast death comes from the kill listeners, which only see real deaths. The Perfumer's cooling oil is no
damaging blast and keeps `filterVictims`. The GW-DK, GW-AC and GW-MR shells deal no damage and never cast rays.
`BlastBodyDamageGameTest` covers it.

Protections in both damage modes (owner 2026-11-30 for the pool: a shield takes one whole hit, any size, in the
wearer's place and is consumed by it; 2026-12-03, mode parity: one protocol for both modes, `CONTEXT.md`, Attack
core). Each protection is one rule over an `attack.api.Attack`, registered under its id in
`SparkDLC#registerProtections` in the real classic order, asked by the pool before a hit lands and by its unchanged
classic kill hook through `ClassicProtection` during a kill call, on the attack's one pierce budget. Shields, in the
order they are spent: the Bodyguard's Democracy Shield and vest (`BodyguardProtectionService.answerHit`; the shield a
barrier, frontal by the attack's origin, else by the killer, never without either; the table's flat stamina per
blocked attack, AXMC 10 / 25; a vanilla frontal hit the raised shield blocks itself, free before, now costs the same
in health mode and counts as absorbed for the weapon, `mixin/role/civilian/bodyguard/DemocracyShieldVanillaBlockMixin`;
the vest one layer of a classic attack on a victim the pool does not cover and armour only on the pool,
`vestStopsKills`, so there it is no AXMC layer and no Partygoer layer, `PartygoerShieldLayers.count`), NoellesRoles'
Iron Man, else one whiskey level (`compat/noellesroles/NoellesShieldLayersCompat`, the one reading of NoellesRoles'
branch with its exemptions, which the Ceremonial Sword's compat also spends through; in classic mode NoellesRoles'
own listener, re-invoked per pierced layer), the Ninja's parry (`NinjaFeatureService.answerHit`, a barrier, any attack
a distinct player answers for inside the window; `spent` for the Ceremonial Sword, `absorbed` for the Savior's
weapons; the parry writes no `shield_blocked` record), the Guardian Angel's shield
(`GuardianAngelFeatureService.answer`),
the Specter's Otherworld shield (`SpecterSecondSkillService.answerHit`), the Two-Faced curtain shield
(`DualFacedService.answerCurtainHit`) and the Bell Ringer's earned layer (`BellRingerBuffs.answerHit`), these three at
Wathe's psycho-armour step and built on `WathePsychoArmourCompat.answerAtStep` (an attack that passes the step passes
them unspent; otherwise a layer is spent, and the Otherworld shield and the curtain are barriers to the AXMC's round),
Wathe's psycho armour (`compat/wathe/WathePsychoArmourCompat`; in classic mode Wathe's own step, whose armour read
`GameFunctionsUsecPsychoArmourMixin` strips one layer per pierce of the attack), and last the Rys-T ricochet (its two
modes differ by design, see the BEAR). The Close Quarters parry needs no rule: it cancels a stance stab on the
receiver (and in the Veteran / Silencer services) and a plain click at `PlayerEntity.damage` HEAD, both before any
damage. One ask per attack: in the kill of a pool hit the shields answered every protection's classic hook stands
down by itself, and the native layers' hooks read `AttackScope.answered(victim, SHIELDS)` (NoellesRoles through
`NoellesRopeShieldPassMixin`, psycho armour through a `ShouldPiercePsychoArmour` listener that answers true there).
Pierce is declared on the attack, the same in both modes: the AXMC's round (FMJ 2, AP 5, +1 on a Heavy Artillery
shot), the Savior's pistol and lightsaber (`SaviorRules.SHIELD_LAYERS_PIERCED`, 9: one strike instead of ten classic
kill calls), the Bandit's long barrel and PS12B (`piercing(hits - 1)` instead of one classic kill per hit), the
Ceremonial Sword (every layer); the Dream's brewed strength is a pierce floor of every unforced attack of his on
another player (owner ruling 4, 2026-12-03, "ok": classic now gets through one layer of the Otherworld shield and the
curtain too, whose hooks used to cancel without looking at any budget), except an AXMC round he fires, which keeps the
round's own pierce. The native layers of other mods spend the same classic budget through
`SparkRoleApi.tryPierceShieldLayer`. Repeats, the core's in both modes: the Second Strike trait lands an attack a
shield took whole once more (`KillerTraitService.repeatsShieldedHit`, owner 2026-11-30: after ANY shield, native layers
included, which classic's old kill-time retry did not know; never a forced kill, one nobody answers for or one on the
holder himself; its holder is an eligible killer or, since 2026-12-04 (owner), the Final Moment Loose End, whose
loadout carries it as it carries Thrust: `KillerTraitService.canUseOutlawKillerTrait`), and Heavy Artillery a Wathe gun shot within 5 blocks a shield took whole
(`VigilanteVeteranTraitService.repeatsShieldedHit`, the old classic second kill call); a second shield takes the
repeat whole again. Immunities answer before every shield. Owner ruling 3 (2026-12-03, "这个也改") put three of them
there on the pool as in classic: Hiro's Return fires on any attack by a player during her window before any shield
is spent; the Knight duel's interference punishes a third party's attack even when a shield then stops it; the
Charon's pardon is asked before the shields and its held attack, replayed, asks no protection that already answered
it. NoellesRoles' Jester stasis is an immunity of its own whose classic hook is NoellesRoles' listener; on the pool it
no longer voids the Ceremonial Sword and the Savior's weapons, which classic skips that listener for
(`JesterMomentService.answerStasis`), and the pool's Jester-moment check of Iron Man / whiskey asks the same rule as
classic (`SparkTraitsApi.triggersJesterMoment`). The rope's "不破盾" is its attack's `ignoresShields`. A bleed-out's
kill is no attack (owner ruling 1, "不能": shields cannot save a player from bleeding out): no shield or native layer
answers it, the immunities and death-savers do. `ShieldHitGameTest`, `SecondStrikeHitGameTest`,
`ImmunityParityGameTest` and the parity fixtures (`gametest/parity`) cover it.

Death causes (owner ruling 5, 2026-12-03: a bleed-out is the kill of the weapon that wounded). A consumer that judges a
death by weapon reads `DeathCause.of(victim, reason).weapon()` during the kill, or `DeathCause.last(victim)` later in
the round; only a consumer that means "bled out" (the Prophet's groups) reads the raw `sparkdlc:bleed_out`. What a
pool weapon owes is declared on its attack and paid at a bleed-out of its own wound (`BleedOutDebt`). A kill judged by
state read at the attack reads that state back from the wound (`health.condition.WoundFacts`): the Ninja's dark-kill
bounty asks whether the Ninja was in the dark when the wound was dealt, the Showman's reward counts the witnesses of
that moment, the fake-kill cooldowns (the Commander's threat halving, the Depression discount) take the weapon item the
wound was dealt with, and a Dancer's gun or blade stays non-lethal at a bleed-out of its wound: the bleed-out feigns
as the hit would have, while the Dancer can still hold a feign (`DualFacedWeapons`, `DancerDeathCommitMixin`);
otherwise it kills, since cancelling it would only roll the pool back and leave the victim bleeding without end. For a
death at once nothing changes (the kill is the attack). The protection tables (the Bodyguard's vest and shield, the
Rys-T's ranged set, `SaviorRules.isTerminalKill`) keep the attack's own reason on purpose: they answer attacks. A
bleed-out's death record also names its weapon (`weapon_reason`, `docs/core/CONTEXT.md`), which the achievements read.
`DeathCauseConsumersGameTest` and `BleedOutConsequenceGameTest` cover it.

Corner HUD (owner 2026-12-09, "物品类的冷却不要在角色的右下角显示了。右下角统一是主动技能的冷却"). The bottom-right
corner of the screen shows the cooldowns of active skills (key-bound abilities, and role abilities that have no item)
with their own states; it never shows the cooldown of an item. An item's cooldown is read where every item shows it:
the vanilla sweep on its hotbar slot and Wathe's number above the selected slot (or the item's own slot badge /
crosshair mark, as the Ceremonial Sword's and the M32A1's). Removed on that day, with nothing put in their place: the
Democracy Shield line (`BodyguardHud`: ready / raised seconds / cooldown), the skateboard line (`SkateboardHud`:
riding seconds / cooldown / ready; the Vulture's Super Curse line moved down from the third row to the second), the
Witch Maiden's crimson-skull row above her Mini Wither line (Gohei cooldown / mana / ready; a shot refused for mana is
still answered by `CrimsonSkullFireService` on the action bar), the cooldown beside the Apprentice Wand's spell name,
the Blind's White Cane row above the Attune row, the car's cooldown and ready states in the Seeker's device line, and
the cooldown bar under the AXMC's chamber slot. What stays in the corner although an item is involved, because it is
no item cooldown: ammo, mana, battery, camera count and other state of a held item (the AXMC line with its 拉栓中
chamber label, the wand block, the Seeker's device line), unlock progress toward a granted item, and the Black
Raven's disguise line: the Raven Mask never carries an item cooldown, and the lock and switch cooldown it shows are
the Raven's own (`BlackRavenDisguiseService`, only a Black Raven transforms). A new item gets no corner line for its
cooldown; a new active skill puts its cooldown there.

Any-holder items (owner 2026-11-30). The owner's report was "修复一下部分物品强制绑定身份才能使用的 bug", decided in
two halves: ordinary consumables and tools "改为谁持有谁能用，其余条件（存活、冷却、对局状态）不变", and gear that used
to be taken away "改为按 USEC/BEAR 的规则：不再从别人包里收走，谁持有谁能用". The rule for a covered item: its use never
reads the holder's role (exact role, role family or Coroner disguise), on the server or in the client half
(prediction, crosshair hint, HUD of the item's own state); every other gate stays as it was (round state, alive,
spectator, Wraith, stun, silence, trait locks, cooldowns, cost, hand, target rules, faction protection); and nothing
strips it from a living holder because of the holder's role. Other players come to hold these items through the
Ragpicker's loot, a mid-round role change (the inventory is kept), the Coroner's borrowed gear and `/give`. The
precedents are `util/OffMatchUse` (2026-10-04), the USEC items (2026-11-05), the Savior weapons, the Holy Flash and
the Ninja items.
Covered, each with what now decides its use: the Disruptor, Taser and Shock Device (`ControlExpertTargeting.canUse`;
the Taser hint in `TaserClientTargeting` asks `ControlExpertTargeting.isParticipant`); the Fishing Rod
(`FisherFishingService.fish`, `FisherParticipants.isLivingParticipant`); the Coroner Body Bag
(`CoronerService.collectBodyWithBag` gates on `canUseBodyBag`: playing, alive, survival); the Democracy Shield
(`BodyguardShieldService.canRaise`: playing and alive with stamina left; `tryStartRaise` has no "not a Bodyguard"
answer; the shield has had no HUD line since 2026-12-09 and the vest none since 2026-12-03, see "Corner HUD" below);
the Cooling Oil, Aroma Orb and Zephyr Perfume (`PerfumerKitService.canUse`); the Cologne and Perfume
Essence (`PerfumerRules.canApplyCologne` /
`canApplyPerfumeEssence`; `PerfumerRuntime.afterKill` promotes a marked killer in any marker's component and
`PerfumerFeatureService` draws both player outlines from the viewer's own marks); the four Professor serums used by
hand (`ProfessorSerumService.canUseSerum`); the Dying Watch (`TimekeeperWatchService.isUsableHolder` for the mode pick
and the use, `TimekeeperWatchClientHooks.isWatchModeSwitchAvailable` on the client); the Blue Vitriol
(`ToxicologistBlueItemRules.shouldHandleBlockUse` for the block use, `ToxicologistBlueVitriolService.canUseVitriol`
for the inventory click); the Knockout Drug (`KnockoutDrugItem`); the Morph Reagent and Morph Remote
(`MorphlingService.canUseMorphItem`; marks live on the marked player in `MorphMarkPlayerComponent` under the marker's
UUID, and `MorphlingClientHooks` outlines a marked player for whoever placed the mark, in that viewer's role colour);
the Party Balloon (`PartyBalloonService` with `PartyBalloonRules.verdict`: a living participant of an ACTIVE round;
`PartyBalloonMarkComponent` shows the mark to Party Animals and to its giver through `PartyBalloonRules.markShownTo`,
still one boolean per recipient, and because the client outline in `PartyBalloonClientHooks` and the balloon half of
`PartyAnimalInstinctClientHooks.ownKeylessHighlight` ask no role, the component's server tick sends every other
player's state again to a viewer who stops being a Party Animal); the Ghost Trigger
(`SpecterRules.mayPlaceGhostTrigger`); the Virus (`VirusService.useVirus` with `PathogenRules.virusVerdict`; the two refusals that name what the target
is, a Pathogen or already a carrier, keep their wording only for a user who may know it, `PathogenVisibility.isPathogen`
/ `seesCarriers`, and read "unavailable" for everyone else, so a looted Virus is no role test); the Rift
Gate (`RiftGatePlacementService.userFailure`); the Skateboard (`VultureSkateboardService.mayRide`; the lock
window follows whoever holds a board or is riding, and `SkateboardCooldownClient` draws it on the board's slot for
any living holder; the board has had no HUD line since 2026-12-09, see "Corner HUD" below); and the
Ceremonial Sword (owner 2026-12-01: its slash, dash, movement bonus and both cooldowns never read the role on the
server, and since that day neither do its slot badge and crosshair marks, `GrandWitchSwordCooldownMixin` /
`GrandWitchSwordCrosshairMixin`; a role change no longer deletes it; the 2-task unlock, the free grant and the
"未解锁" line stay the Grand Witch's).
Covered since 2026-12-01 (the owner's standing rule "凡是单独作为物品永远不绑定角色"), each with what decides its use:
the T-Virus (`PathogenReviveService.useTVirus` with `PathogenRules.reviveVerdict`: a living, unswallowed participant of
an ACTIVE round; the corpse rules are unchanged, the dead still becomes a converted Pathogen whoever held the vial, and
neither refusal names anything about the corpse's owner); the Detective's magnifier and case folder
(`DetectiveCaseService.canUseKit`: playing, alive, no spectator, asked by every server entry and by the client half,
which is the corpse click in `MagnifierItem`, `DetectiveMagnifierHudRenderer` and the keep-open test of both screens;
each holder files into their own owner-synced `DetectiveCasePlayerComponent`; `assignForRole` only grants, strips
nothing, and empties the folder only of a non-Detective who carries neither item); the Sherry badge
(`SherryDeductionService.mayAct`, her caster gate without the role, decides the hand-over in `SherryBadgeService`,
whose death hook serves every living giver; the badge ledger in `SherryComponent`, which is the holders and the reveals
of their killers per `SherryRules.isBadgeReveal`, is kept for any living participant of a running round and through a
role change inside it, and `SherryInstinctHooks` draws both outlines for `SherryClient.isActiveParticipant`); Noa's Big
Dog Portrait (`NoaKillWatch.watchWithDog`: any carrier who is a living participant or the victim, never the killer
themself); and the 狮身豪 hand gun (`SphinxHaoGunService.mayUse` with
`SphinxHaoGunRules.mayUse(playingAndAlive, spectator, held)`, on both sides). What stayed with the role for these five:
the Pathogen's shop entry and its one-per-round limit; the Detective's starter kit, mid-round grant, economy and
hidden-in-hand rule (`HiddenEquipmentHelperMixin` hides the kit only in a Detective's hand); Sherry's 推演 and 巨力魔法
(`SherryDeductionService.mayUse` keeps the role), their cooldowns, her income and every reveal faster than the badge's
40 s, which a non-Sherry's component drops; a killing Noa's immunity to every portrait (a rule about the killer) and
her knife punishment; the Sphinx Hao's starter gun, fist-ammo shop and hao (`SphinxHaoGunService.reward` gives Speed,
Glowing and the miss line to any shooter and pays hao only to a Sphinx Hao). The hand gun's bound-item guards and its
deletion on the holder's death (`SphinxHaoGunInventory`) read the item only and are unchanged.
`AnyHolderFiveItemsGameTest` covers the five.
Blades (owner 2026-12-01, "凡是单独作为物品永远不绑定角色"; `BladeWeaponsGameTest` and `MeleeBodyHitGameTest` have
one any-holder test each): the Cross Sword (`CrossSwordRules`; owner 2026-12-02, "只在双方决斗有效": its use is
decided by duel state alone, `CrossSwordStabService.isDuelBlow`, never by a role or a seat of the duel. The stab, and
in health mode the plain click as a hit, land only between the two duelists of the active duel, in either direction
and whoever of the two holds the sword, with no cooldown, trait lock or parry; any other blow deals no damage and
costs nothing, where the click is the knife's shove with health mode off and refused with it on, `mayPunch`; the
client pick and the crosshair are `CrossSwordClientStab.aimedDuelOpponent`); the
Vendetta knife (`VendettaKnifeRules.wields(livingHolder, activeVendetta, knifeAvailable, boundTarget)`: a living
participant stabs any living player once, under the knife's target rules, and the blow that costs a kill uses the
stack up; the stray sweep leaves a living holder alone, `keepsKnife`; `VendettaKnifeEquipmentFilter` hides only an
active Vendetta's knife; `VendettaKnifeService.mayPunch` gives any other holder the knife's click); the Peachwood
Sword (`SpecterRules.peachwoodSwordWorks(otherworldOpen, livingHolder)` for both the sweep and the hit); and the
Feather Blade's mark (`BlackRavenRules.canMark` has no role argument; the marker is shown its own marks through
`BlackRavenClientState.seesOwnMarks`; `BlackRavenLoadoutService.removeOwnedItems`, the role-loss strip, leaves the
blade, and `removeFeatherBlades` removes it at the holder's death, reset, finalize and the Raven's own re-grant).
What stays with the role there: the Knight's duel (its start, cost, seal, issued knife and the self-execution for a
good pick); the Vendetta's revenge, which is the one path that still reads her bond on the knife's use
(`activeVendetta` in `VendettaKnifeService.use`: Wathe records her dead, so the item's "alive" gate would refuse her;
her bond lets her stab her bound killer once per round, and refuses nobody else), with her grant, reconcile, HUD and
terminal outcomes; the Otherworld's grant of the Peachwood Sword and its take-back when the window closes (a
lifecycle of the mechanic, read from `SpecterOtherworldComponent`, never from the holder); the Black Raven's starter
blade with its 60 s opening cooldown, and the friendly-fire punishment of a mark, which reads the marker's faction
after the kill (`BlackRavenMarkPunishment`), not on the use.
The blade stance's price (owner 2026-12-03: three stabs a stance; 10 s after a stance without a stab, 33 % of the kill
cooldown per stab) reads no role of its own: it is priced from what a kill with the raised stack costs its holder
(`BladeProfile.killCooldownTicks`). For the Wathe knife that is the existing kill-cooldown formula
(`NonPlayerTargetWeapons.knifeStabCooldownTicks`), whose exemptions for the Veteran and an instant-knife Coroner
disguise (with creative and Loose Ends) predate the price and are the knife's kill cost, not a use gate; the owner
ruled that those holders pay no stance cooldown either. The Dancer and Oath blades of the Dual-Faced are priced from
their stack (`DualFacedWeapons.killSkipsNativeCooldown`): none, as their kills skip the native knife cooldown.
Gear that is no longer stripped: the Bandit revolver with its parts and rounds (`BanditRevolverService.reconcile`
only grants; `handleAction` and `BanditRevolverShotService.authorizedRevolver` ask playing-and-alive, creative
exempt); the serial pistols (`SerialPistolGuardService.mayHold` = playing and alive, asked by the per-tick sweep
(`SerialPistolGuardService.sweep`, `SerialPistolInventoryRules.sweeps`) and by
`SerialPistolShotService.authorizedPistol`, so the sweep and the shot never disagree; neither the role nor psycho is
read since 2026-12-02 (owner: "放开"), so a Serial Killer outside psycho keeps and fires any pistol it holds, one
bought at the Vending Machine, looted or given, like everyone else, where until then
`isEntitled(playingAndAlive, serialKiller, psychoTicks)` refused it; since 2026-12-01 either pistol fires from whichever hand holds it, `authorizedPistol` asking
only `SerialPistolItem.isSerialPistol` of the stack in the hand the client names: the Serial Killer's pair is seated
main pistol in the hotbar and left pistol in the off hand, but another holder's pistol lies where it was put, a
Vending Machine purchase in a hotbar slot, and the slot-click and hand-swap guards never let it change hands, so the
former "main pistol from the main hand, left pistol from the off hand" rule left a bought left pistol a dead item whose
client still showed the recoil; a dead holder loses them in `KillPlayer.AFTER` of `RoleKitEvents`, before
the Ragpicker's snapshot, also when the death is a disconnect); the CQCM
mask and Tactical Tomahawk (`UndercoverRoles.mayUseGear` = alive in a running round, asked by the tomahawk swing
(`UndercoverTomahawkService.onAttack`, the same listener on both sides, so the client predicts with the server's rule)
and by the door breach (`DoorBreachService.onDoorInteraction`, also on both sides, and `isStillValid`); the same
"living" decides the mask's blackout Speed I (`UndercoverRules.blackoutSpeed`) and the blackout cut of the kill
cooldown in `UndercoverService.tick`; neither the role nor the Undercover's stage is read since 2026-12-02 (owner:
"放开"), so a stage-1 Undercover who holds a tomahawk uses it like everyone else, where until then
`UndercoverRules.gearWorks(livingInRound, undercover, stage2)` kept it for stage 2; that tick strips neither item
and `CqcmMaskItem` has no `use` override, so vanilla's armour use puts the mask on anyone); the Shriek Gun (`AbyssListenerGunSweep.action`) and the Anti-Tank
Launcher with its four shells (`PotionGunnerLifecycle.sweepAction`, no `RoleAssigned` strip), whose use already went
through `util/OffMatchUse`: both sweeps strip only a participant who is not playing and alive and leave every other
living participant's copies alone.
Health mode adds no holder gate to any of this gear (checked 2026-12-01 against the body-health code, which the fix
above was written without). Where the pool covers the victim, the tomahawk swing is one hit of
`UndercoverRules.TOMAHAWK_HIT_DAMAGE` and a serial pistol or Bandit revolver shot one hit on the part the look strikes
(one attack through `Attacks.strike`, built by `GunBodyShot` for the guns), built after the same holder check as the
outright kill and with that kill as its lethal end; the immunities and shields that answer it are the victim's
(`SparkDLC.registerProtections`), and the one shooter the gun path names is the Saint, whose shot with any gun stays
her non-lethal kill call (the pool exclusion `sparkdlc:saint_gun_shot`). The mask is head body armour
(`sparkdlc:body_armor`) and the Bodyguard vest armour for
whoever wears them, the raised Democracy Shield a shield rule for whoever raises it
(`BodyguardProtectionService.answerHit`), and the reality stabilization anchor that replaced the Disruptor in the
Control Expert's shop asks nothing of its holder (`RealityAnchorItem.useOnBlock`). The client half holds no role read
either: no client class names the tomahawk (its charge is vanilla's attack indicator, its crosshair Wathe's plain
one), and the pistols' crosshair, off-hand fire and third-person arm (`client/mixin/role/killer/serialkiller/`) read
the stacks in the two hands; only the three hotbar-lock mixins ask `SerialPistolHotbar.locksHotbar`. Two things are
no use gate of the item and were left as they are: the tomahawk's 小脑 follows any holder (`InnocentKnifeKillRules`
reads the victim and the Impostor trait only, so a killer who kills an innocent with it dies as an Undercover would),
and a role's own gun ban covers the whole `wathe:guns` tag, where the pistols and the Bandit revolver sit: the
Recruit's one ground pickup, the Impostor trait's non-shop gun veto, and the stage-2 Undercover's ban (owner
2026-10-19: stage 2 hunts with the tomahawk and never holds a gun; `refusesStack` keeps guns out of its inventory, by
pickup or insertion, and `UndercoverService.dropGuns` drops at its feet, every tick, the ones it holds, for others to
take). That ban deletes nothing since 2026-12-02: a serial pistol, whose drop guard would swallow the stack, is not
dropped but left with its holder (`dropsAsGun`), so a stage-2 Undercover keeps and fires one it already held.
`AnyHolderGearGameTest` drives the gear on real server
players with health mode on and off: a civilian, a killer and a Serial Killer outside psycho fire both pistols (the
left one also from the main hand), keep them across the sweep and lose them at death; a civilian, a killer and a
stage-1 Undercover land the tomahawk through the whole `AttackEntityCallback` event, the last without entering stage
2; a civilian fires a loaded Bandit revolver and keeps it across `BanditRevolverService.tick`; a civilian wears the
mask and keeps it and the tomahawk across `UndercoverService.tick` without entering stage 2; the stage-2 gun ban drops
a revolver and leaves a serial pistol; and a Serial Killer's psycho, started and run out through Wathe's own
component, seats its pair and takes back that pair alone.
The round bows, the Dream axe and the Blade of Justice (owner ruling 2, 2026-12-03, "给一个伤害吧", made with the mode
parity; `BladeAttackGameTest` has a Civilian use each): they work for any holder playing and alive in an active round,
and on the body-health pool they stop killing outright and deal damage, each hit one attack through `Attacks.strike`;
classic mode is unchanged for them. A poison arrow of the Detective bow or the Dream bow (`item.roundbow.RoundBowItem`,
the Dream bow's cooldown lifted for a wearer of the Dream mask) deals `RoundBowItem.ARROW_DAMAGE` 8.5 on the part its
flight enters (`onProjectile`, the arrow handed in by `PersistentProjectilePoisonArrowMixin`), as the revolver; the
Detective's Impostor price and the bow cooldown follow the target's real death, a bleed-out included. The Dream axe:
the first hit of a pair only marks, in both modes, and the killing hit deals `DreamRole.AXE_DAMAGE` 9.0 on the part the
swinger's look strikes (`onLook`), as the tactical tomahawk; its three-kills cooldown is the axe's own consequence,
declared on the attack (it used to be read from the role's confirmed-kill hook). The Blade of Justice keeps "two hits
on the same player within 5 s": the first a plain `XiaKe.FIRST_HIT_DAMAGE` 0.5 (it kills only a body it leaves lethal,
so never in classic mode), the second within the window a `XiaKe.SECOND_HIT_DAMAGE` 7.0 stab (`onLook`); the slow and
the item lock stay in both modes, and its 30 s cooldown follows a real death, a bleed-out included. Every hit the
blade or the axe accepts, a mark, a protected victim and a kill included, shows vanilla's hurt in both modes (PR #44,
`util.NonlethalMeleeHit`: `health.BodyHurt.showSwing`, then the unchanged `ChargedMeleeKnockback`); it deals no damage
and never calls `LivingEntity.damage`, so it sets no invulnerability frames, lands nothing on the pool and asks no
protection, and an axe swing never disables a raised shield (the Democracy Shield included) ahead of its own kill. In
health mode the arrow carries the shot line, the blade a stab line and the axe a chop line (`WeaponDamageTooltips`). What stays with
the roles: the Detective's marks, arrow replenish and deduction (a non-Detective's shot creates no Detective state),
and the Dream's mask, brew, strength (a pierce floor of his attacks, see Protections) and mask kills.
The Apprentice Wand (`item/apprenticewand/`, 2026-12-08, the Magic Apprentice's starter item): its whole state (mana,
unlocked spells, selected spell) is the stack's `sparkdlc:apprentice_wand` component (`ApprenticeWands`), so a looted
wand keeps what was unlocked on it. The cast (`ApprenticeWandItem.onStoppedUsing` → `ApprenticeWandCasting.mayCast`:
`ApprenticeWandCasting.CASTER`, a living survivor of an ACTIVE round who is no active Wraith, the trait weapon lock and
the cooldown), the regeneration (`inventoryTick`, the same profile), the spell switch (`ApprenticeWandService.switchSpell`,
shared ability key G, main hand) and the death conversion (every wand of a dead holder, or of a living participant who disconnects, becomes
one dropped Wathe revolver, Last Stand interceptions excepted) read the stack and round state only. What stays with
the role: the starter grant, the shop rows that unlock spells on the wand, the coins.
The Maid Sakuya's Throwing Knife and 十四夜 (`item/throwingknife/`, `item/shisiye/`, 2026-12-08, her shop items):
the throw, by release or drop key (`ThrowingKnifeRules.mayThrow`: the stack, `ThrowingKnifeRules.THROWER` — a living
survivor of an ACTIVE round who is no active Wraith — and the trait weapon lock; the drop key also asks the
`UseItemCallback` locks and the Partygoer carry), the client's drop-key pass (the same rule) and the hit
(`entity/ThrowingKnifeEntity`, the thrower credited whatever his role) read no role; 十四夜 is a Wathe cocktail whose
Speed X goes to whoever drinks it. What stays with the role: the shop rows and their prices. `ThrowingKnifeGameTest`
has a Civilian and a Killer use both.
The Rival Longblade (`item/rivallongblade/`, 2026-12-08, the Rival Blades' starter item): the awakened form's combo,
block and blade clash land only between the two duellists of a pair while they are DUELING (`RivalDuelWorldComponent`:
the duel state of holder and target, never the role; the Cross Sword's precedent), and any other blow with it does
nothing; the blank form (白板长刀) is a plain melee hit for whoever holds it (`RivalLongbladeBlankStrike`: a 0.9-charge
main-hand blow of 7 vanilla points on the struck part through `Attacks.strike`, a 30 s item cooldown after a blow
that costs a kill; gates: alive in the round, sabotage stun, cooldown, charge, an ordinary living target, the faction
veto, the trait weapon gate and the Close Quarters parry). `RivalLongbladeService` routes the attack
(`AttackEntityCallback`: the server always answers FAIL for a longblade on a player, so vanilla damage never lands)
and deletes a dead holder's longblades and every longblade at round end; `PlayerEntityRivalLongbladeDropMixin` keeps
it from being dropped (the item, never the role). What stays with the duel and the role: the grant at round start, the
tier-5 damage and stagger scaling (the holder's duel state), dodge, heavy strike, 「角争」 and the faction choice.
`RivalBladesCombatGameTest.aCivilianKillsWithTheBlankBlade` has a Civilian kill a Killer with the blank blade.
The Slime Grenade and the Incendiary Grenade (`item/areagrenade/`, 2026-12-08, the Rival Blades' grants): the throw
(`AreaGrenadeRules.mayThrow`: the stack, `AreaGrenadeRules.THROWER`, the trait weapon lock) and the areas
(`AreaGrenadeAreas`: positions, the round, the faction core asked for the thrower against each target, the thrower's
own area never touching him) read no role. What stays with the role: when and which of them it is granted.
`AreaGrenadeGameTest` has a Civilian and a Killer throw both.
The Lone Walker's Outlaw Knife and Outlaw Gun (2026-12-08, PR #53; `LoneWalkerCombatGameTest` has an any-holder test
of each in both damage modes): the knife is a Wathe knife to the blade mechanic (`WatheKnife.PROFILE`, so its plain
stab, stance and three-stab price are the knife's, and the stab's cooldown goes on the stabbing knife,
`WatheKnife.knifeOf`), and its charged dash (`OutlawKnifeItem.onStoppedUsing`) strikes the first body in its path with
the knife's stab for any non-spectator holder who is playing and alive; the gun (`OutlawGunItem.use`, in
`sparkdlc:pistols`) fires the derringer's shot under Wathe's derringer ammo rule, one round reloaded by any kill of its
holder (`OutlawGunItem.reloadSpent`), and slows every living player near its beam. What stays with the role: the kit
handed out at the Lone Walker's promotion (`LoneWalkerService.promote`), his buffs, shield layers, instinct and win.
The former bound sets (owner 2026-12-01, "凡是单独作为物品永远不绑定角色"; now in `AGENTS.md`). Each is still bound to its
holder (never dropped, never moved out of the holder's own slots: the guards read the item), but to the holder's life,
not the role: no `RoleAssigned` strip, and every sweep strips only a match participant who is not playing and alive
(a free holder is not swept); a refused drop goes back to a living holder of any role
(`BoundItemRules.keepRefusedDrop` / `keepsRefusedDrop`, the Potion Gunner's move semantics, `/give`'s cosmetic copy
left alone). Per item, with what now decides its use:
the Toll Bell (`BellTollService.use`: an exactly ACTIVE round, playing and alive, not a spectator, the bell's cooldown,
the trait weapon lock; targets unchanged; the glint flag in `BellRingerEchoRuntime.refreshTollReady` follows a living
participant who holds a bell, `BellRingerLoadoutService.holdsBell`; the sweep is `stripsStray`);
the Time Stealer Clock and Gift Watch (`TimeStealerTargeting.canUseWhenReady` / `canUseGiftWhenReady`: no role and no
Conscience faction; the cooldowns are the user's own `ClockReadyAt` / `GiftReadyAt`, kept across a role change and
shown through `TimeStealerLoadoutService.tickOtherHolder`; a Clock kill is attributed to its online caster whatever
his role, `TimeStealerRules.settleActor(casterPresent, affectAllowed)`, which replaces the role half of Q7 (a caster
who went offline or died into a Wraith still leaves the kill unattributed); the crosshair hint
in `TimeStealerClientTargeting` asks a living participant of an ACTIVE round) and the Time Stamps as items (kept by any
living holder, re-delivered after a refused drop, counted by the `⌛ N` row for any living holder);
the Black Raven ledger and mask (`BlackRavenLedgerItem.mayOpen` / `BlackRavenMaskItem.mayOpen`; the book screen asks
`BlackRavenClientState.canReadLedger`; a holder who is not a bound Raven gets a reader binding,
`BlackRavenDisguiseService.bindReader`, a transient `BlackRavenDisguiseState.isReader` state that holds only the Absent
Good Roles list as it stands at the first use and never an acting role or a stash; the perceived players already
recorded stay with the holder across a role change inside their match, `BlackRavenPerceptionService.endForRoleLoss`
and `BlackRavenRules.shouldPreservePerceptionRoundState(stored, current)`; a ledger waiting in the Raven stash of a
disguised Raven is handed back before the stash goes);
the Wither Gohei (`CrimsonSkullFireService.verdict(witherUnlocked, witherActive, hasMana, mana)`, the holder's own
state: a holder whose own Mini Wither is unlocked must have it out and the skull leaves it, a holder with no Wither
fires the same skull from the same point at his side; the 75 mana is the cost for every holder, so one without a mana
pool cannot fire (owner 2026-12-01, a cost and not a role gate); the sweep is `WitherGoheiLoadoutService.sweepAction`);
the Prophet Necrology (`ProphetNecrologyItem.mayOpen`; the pages are the reader's own `ProphetPlayerComponent`: a
Prophet's are written by his Death Sense, any other reader's by the use itself, `ProphetRuntime.recordForReader`,
names only through the pulse's own body filter `sensedBodies`, with no sound, count or corpse highlight; pages already
written survive a role change inside their match, `ProphetPlayerState.endSense`);
the White Cane (`BlindKitRules.canUseCane(livingParticipant, roundActive, swallowed, psycho, stunned, caneReady)`,
`BlindParticipants.isLivingParticipant`, the cooldown of the holder's own `sparkdlc:blind` component; the server
answers with the same CANE pulse and a sighted client outlines the players it lists,
`BlindCaneOutlineClientHooks`, instead of drawing the echo view) and the ComTac (worn and kept by anyone; the sweep is
`BlindKitRules.stripsStray`, Last Stand intercept kept for any holder).
Stays with the role here: the Bell Ringer's grant, one-bell reconcile and Echo; the Time Stealer's grants, one-copy
reconcile, round-start cooldowns, shop, stamp income (`TimeStealerStampService.mayHold`: a Clock kill by another role
pays no stamp) and stamp spending, also at the Vending Machine (`VendingPayment`); the Black Raven's transformation
itself (`BlackRavenDisguiseService.isEligible` still asks the raw Black Raven: the acting overlay
`BlackRavenActingRole.widens`, the identity stashes and the wallets are built around the Raven as the one home
identity, so another role gets the mask's page read-only, session 0, with the line
`message.sparkdlc.black_raven.disguise.raven_only`), its Perception skill, instinct x-ray, mask tooltip and HUD; the
Witch Maiden's unlock, summon skill, auto-fire and her HUD's Mini Wither line; the Prophet's Death Sense (pulse, sound,
count, corpse highlight), Prophecy and one-book reconcile; the Blind's grant, one-cane reconcile, Attune, the sound
perception the ComTac multiplies (a ComTac does nothing for a wearer without it), the kit HUD and the blackout
exemption. `BoundSetAnyHolderGameTest` covers the six sets.
What deliberately stayed with the role: every shop entry, every starter or late grant and the role's own bounties and
passives. Per item: the Control Expert's loadout cooldowns and Vigilante gun exemption; the Coroner's disguise unlock
and proximity coins (`CoronerService.unlockBodyForCoroner`, exact Coroner only, so another holder never touches
`CoronerPlayerComponent`; `selectDisguise` keeps `canUseCoronerAbility`); the Professor's backpack remote feed
(`ProfessorSerumService.canRemoteFeed`: Professor, or a Coroner in that disguise) and serum sight
(`ProfessorSerumClientHooks`, the `ProfessorSerumTargetComponent` sync); the Perfumer's corpse outline and corpse
sanity drain, and every Perfumer's immunity to Cooling Oil (a target rule); the Timekeeper's 25-coin death reward; the
Toxicologist's blue passive and the Blue Belladonna's eater effect; the Kidnapper's 100-coin captive bounty
(`KidnapperKnockoutService.earnsControlledKillReward`); the Morphling's 30 / 60 coin self-morph kill bounty and the +50 paid to the marker when a marked player kills or
dies (`MorphlingService.rewardMarkerForActivePlayer`, a Morphling marker only); the Party
Animal's view of every balloon and its helium outline; the Specter's skill-one mark from a trigger
(`SpecterSkillService.markFromTrigger` keeps `SpecterRules.mayCast`); who sees Virus carriers
(`PathogenVisibility.seesCarriers`); travel through Rift Gates (`RiftGateUsers`), the tablet console and Magic
Resonance; the Vulture's starter board (`settleStarter`, behind `isActiveVulture`) and Super Curse; the plain Wathe
revolver a dead Bandit leaves; the Serial Killer's psycho lifecycle (in `SerialKillerPsychoMixin`, both for the Serial
Killer only: the grant at psycho start, which wants an empty off hand and a free hotbar slot and seats the main pistol
in that slot and the left pistol in the off hand, and the take-back at the HEAD of `stopPsycho`,
`SerialPistolGuardService.takeBackPsychoPair`, which since 2026-12-02 takes that seated pair and nothing else:
`SerialPistolInventoryRules.psychoPairSlots` names the off hand when it holds the left pistol and the hotbar slot the
psycho lock holds the main pistol in, `SerialPistolHotbar.findSerialPistolSlot`. The off-hand left pistol is the mark
that a pair is out, because the slot guards never let a pistol change slots and nothing else puts one there; so
Wathe's `stopPsycho` outside psycho, which every reset calls, takes nothing, and every other copy the Serial Killer
carries stays: any left pistol outside the off hand, any main pistol outside the hotbar, and of two main pistols in
the hotbar the one in the higher slot, the two being the same stack) and hotbar lock
(`SerialPistolHotbar.locksHotbar`, both sides); Undercover stage 2 (entered only by a living Undercover with the mask
on) and everything behind `UndercoverRoles.isStage2` / `isLivingStage2`; the Potion Gunner's +15 hit reward
(`PotionBlastService.payReward`); and, in the two witch sweeps, the reconcile of the role's own copy (one gun or one
launcher, re-grant, dedupe, shell surfacing). `HiddenEquipmentHelperMixin` still hides the Perfumer's three vials, the
serums and the Party Balloon in hand only for their own role. Unchanged for every holder: deletion on the holder's
death where the item already had it (Democracy Shield and vest, Bandit gear in `BanditRevolverService.afterKill`,
serial pistols, Shriek Gun, launcher and shells), the reset and finalize strips, and the drop, death-drop, slot-click,
hand-swap and container guards, which read the item and never the role.
Still read the holder's role after 2026-12-01, each waiting for the owner's decision (the owner ruled on three on
2026-12-02: the stage-1 Undercover's tomahawk and the Serial Killer's pistols outside psycho were opened, see the gear
clause above, and the tablet hack of a pried junction box was taken back for the sabotage page, see the junction-box
tools below): the Raven Mask's transformation
itself (`BlackRavenDisguiseService.isEligible`: the disguise framework is built around the Raven as the one home
identity; another holder gets the mask's page read-only); the Vendetta's own path of the Vendetta knife (`VendettaKnifeService.use`, which
refuses nobody else); the Accountant passbook's deposit (`AccountantPassbookService`, `NOT_ACCOUNTANT`); the sneak
reclaim of a Hunter trap by a placer who is no longer the Hunter (`HunterFeatureService`); the antidote on a
poisoned-apple plate (`PoisonApplePlateService`: an exact Toxicologist); and upstream NoellesRoles items the mod does
not widen (Poison Needle, Catalyst, Timed Bomb outside the Coroner's disguise).
Covered since 2026-12-01 (owner: "凡是单独作为物品永远不绑定角色"; these four were "not covered" or "unchanged" until then),
each with what now decides its use.
The Search Car and the Security Camera: `SeekerTargeting.canUseDevice` / `commonDenyReason` over `isActiveParticipant`
(an ACTIVE round; a living participant bound to the match, not spectating, creative or an active Wraith; not swallowed,
feared, role-skill-blocked, stunned, kidnapped; no other remote body, that is Raven Form, a rift, a piloted drone or a
possessed Wraith, which only matters now that the holder can be anybody; no Impostor trait, which is a trait lock and
so denies any holder), the item's own cooldown, no open session and the placement rules. `isOwnerOfRecord` asks "holds a round role", not which,
so the per-tick self-heal, the device self-check and the keep-alive tickets take nothing at a role change, and
`RoleAssigned` only closes an open view. A holder who never got the loadout adopts the car on the first use
(`SeekerState.adopt`: NONE to READY, no cooldown; the item carries the holder's own cooldown) and is bound to the match
on demand (`SeekerLifecycleService.bindToCurrentMatch`). Car, cameras, session, battery and breaker mark live in the
holder's own `sparkdlc:seeker_status`, which ticks and syncs for every player; the console
(`SeekerConsoleOpener.isLiveOperator`), the status line (`SeekerHudRules.visible`) and the mark outline
(`SeekerMarkClientHooks`) key on `SeekerClientState.holdsDeviceState`, never on the role. The status line
(`SeekerStatusHud`, segments in `SeekerHudRules.segments`) reports the car only while it is out (deployed with its
battery, or swallowed), the camera count and the mark countdown; a car in hand has no segment, ready or cooling down
(owner 2026-12-09: item cooldowns left the bottom-right corner, which shows active-skill cooldowns only; the item's
cooldown stays on its hotbar slot, and the console's car row still shows the seconds and the reason), and with no
segment left the line is not drawn. A camera is watched by its
owner and, only when that owner is on the police channel, by the channel (`SeekerTargeting.mayViewCameraOf`, applied by
every list and lookup of `SeekerSharedCameras`; `mayViewCameras` is the entitlement of a CAMERA view); the same rule
keeps the tablet suspect list to devices of owners on the channel (`SeekerMarkService`), so a camera placed by a holder
outside it gives the police no feed, no owner row and no suspect, and such a holder sees nobody else's camera. Stays
with the Seeker: the loadout and late loadout, the shop with the car service, the economy and the quick-connect key
(`SeekerQuickConnectHandler`, by role id).
The Bomber drones: `DroneService.mayOperateDrones` (alive and playing in survival) for placing, picking up and
receiving a returned grenade drone, `keepsDrones` (alive and playing) for control of placed drones and queued returns,
and `DronePilotService.refusal` / `endReason` without the Bomber test for piloting and firing; stun, the two trait
blocks, the opening lock, the tablet in hand, the one-bomb-drone cap and the owner check are as before. A drone is lost
with its owner's death or disconnect, not with a role change. `TabletChannelResolver.features` gives the DRONE page to
a living Bomber and to any living player with a drone of their own (`DroneService.holdsDrones`: an item, a placed drone
or a queued return), because the page is how a drone is piloted; it lists only the viewer's own drones. Stays with the
Bomber: the starter drone (`settleStarter`, behind `isRealBomber`), the drone shop and the tablet eligibility line.
The junction-box tools: `SabotageAccess.mayPry` (alive in an ACTIVE round) for the pry tool or Wathe lockpick, with
the action locks, the box state and the held item as before; no role and, since 2026-12-02, no Undercover stage is
read, so a stage-2 Undercover who holds one pries like anyone. The tablet hack of a pried box was open to every tablet
holder for one day (2026-12-01) and is the sabotage page's again (owner 2026-12-02, "不能黑入。剩下可以": every player
carries a tablet, so the hack is the role's ability and not an item): `JunctionBoxService.onHack` and the running hack
channel ask `SabotageAccess.canHack` (the page's holders, `canUse`, without a stage-2 Undercover,
`UndercoverRules.mayHack`: its own track needs no box), and `JunctionBoxBlock.interactionFor` takes a tablet click on
a pried box as a hack only for `SabotageAccess.hasSabotageIdentity`, on both sides, so anybody else's click opens the
tablet as on any other block. A player who pries without the hack is told the box is open without the "aim your
tablet" half (`message.sparkdlc.sabotage.box_pried.no_hack`, `box_already_open.no_hack`).
`SabotageAccess.mayRepairBox` (alive in the round) with the tool's cooldown for the repair tool on a
junction box; on a door, NoellesRoles' own listener still acts only for its Engineer, and
`CoronerEngineerService.doorInteraction` now gives the same three actions (repair, unjam, lock, with the tool's
cooldown) to every other living holder (`handlesDoorUse`; it took only a Coroner in the Engineer disguise before),
while the Engineer's door notices and highlight stay with the Engineer and that disguise. Stays
with the sabotage identity (`canUse` / `canHack` / `canTrigger`): the tablet page, the notices, the hack, the instinct
outline of the boxes, triggering, and a weapon hit that counts as prying (`JunctionBoxService.damageByWeapon`, the
Hunter's shotgun). The Impostor's starter pry tool and the Undercover's +100 hack reward stay with them.
`AnyHolderToolsGameTest` has a civilian and a stage-2 Undercover pry, the civilian repair, neither start a hack (the
civilian's tablet click falls through to the tablet), and a killer hack.
The capsule, capture device, antidote, Iron Man vial and base spirit in a Coroner's hands: the inverse disguise gate
(`CoronerDisguises.canUse*DisguiseItem`, `CoronerBaseSpiritItemMixin`, `CoronerIronManVialItemMixin`, two injections
of `ToxicologistAntidoteItemMixin`) is removed, so a Coroner uses them like every other role always did. The loan
lifecycle (`CoronerLoanedGear`) only ever takes back the stacks it marked (the lent antidote and vial among them) when
the disguise changes; the gate was what switched off unmarked copies, in practice the gear bought in a disguise shop,
and those now keep working after the disguise changes. The disguise shops, the loans and the disguise-only syncs
(poison, Iron Man and Bartender state for the matching disguise) stay with the disguise.
The Judge's condemned-only M16A4 (owner 2026-12-07, with the Judge's sentence tiers): an ordinary M16A4 with
CUSTOM_DATA `CondemnedOnly`, so whoever holds it fires it through the M16A4's own gate (`M16A4Combat.decide`), and what
decides whom it hits is a rule of the stack and the target: `M16A4Combat.fire` hands `M1903A4Combat.fireRifle`
`JudgeRuntime.isCondemned` of each candidate and never reads the shooter's role, so a looted or given copy hits the
condemned, and only them, for anyone. Like every M16A4 it is not bound (no sweep, no role-change strip). What stays
with the role: the grant, which only a death sentence in `JudgeRuntime.confirmSelection` makes, to the Judge who
passed it. `JudgeSentenceGameTest` hands the granted rifle to a Civilian and fires it in both damage modes.

Native Wathe factions (owner D1-D7, 2026-11-04). `fabric.mod.json` declares
`custom."sparkdlc:native_wathe_factions"` = `{"sparkdlc:jiahao": "JIAHAO", "sparkdlc:witch": "WITCH"}`;
SparkFactionAPI `0.1.6.0` reads it while Wathe's `Faction` class initializes and appends both constants (sorted by
id), so they are real Wathe factions rather than the old `NEUTRAL` disguise. `SparkDlcRoleRegistry.registerFactions`
builds the witch faction with `neutralAligned(true)` (D3: witch roles keep other mods' neutral perks through
`SparkFactionApi.isNeutralAligned`) and `dealtInWatheNeutralPool(false)` (D1: no Wathe pass draws them and they take no
neutral slot; only the third-faction draw below deals them). It then appends Team Jiahao
(`sparkdlc:jiahao`): `InsiderRules.TEAM_JIAHAO_COLOR`, prefix `faction.sparkdlc.jiahao`, capabilities copied from
SparkFactionAPI's built-in `wathe:neutral`, no win condition (Jiahao wins stay on NoellesRoles' Corrupt Cop branch),
`neutralAligned(true)` and, since 2026-11-16, `dealtInWatheNeutralPool(false)` (owner overturned D6: Wathe's neutral pass
no longer deals the Corrupt Cop; only the third-faction draw does, and SparkFactionAPI refuses a third-faction lineup on
a faction still dealt in the neutral pool). The Insider and (since 2026-11-17) 狮身豪 register under it and the Corrupt
Cop is bound to it (see the Insider rules).
At runtime witch roles read `Faction.WITCH`, the Insider, 狮身豪 and the Corrupt Cop `Faction.JIAHAO`, and `isNeutral()` is
false for all of them, so Wathe's rotation history counts them as civilian rounds (D4); wins stay
`WinStatus.NEUTRAL`; the Murderous Witch, Fiend, Stowaway and Schrödinger's Cat stay Wathe neutrals and the Apprentice
Witch stays civilian. SparkWitch gameplay compares SparkFactionAPI faction ids or exact role ids, never
`Faction.NEUTRAL`, so the Tarot Reader's fifth Jiahao bucket (D5) is the only new classification. The Insider's and
Corrupt Cop's effective faction is now `sparkdlc:jiahao` instead of `wathe:neutral`: `WraithRules.alignmentFor`
refuses it as before (neither ever becomes a Wraith), and SparkWitch match-record faction keys
(`record/AchievementRecords`, W part) carry it. Letters: SparkFactionAPI names their letter faction `sparkdlc.jiahao` /
`sparkdlc.witch`; like `neutral` before, no faction-specific `tip.letter.*` keys exist, so Wathe falls back to its
generic letter keys. Unit tests run without mixins: the local `testsupport/NativeWatheFactionsTestInstaller`
(auto-detected Jupiter extension) installs this declaration through SparkFactionAPI's production
`NativeWatheFactions.install`, and `Role#getFaction()` there stays Wathe's flag-based value.

Third-faction draw (owner 2026-11-16). SparkFactionAPI owns the `third_faction` category (`FactionCategory.THIRD_FACTION`,
`SparkFactionApi.isThirdFaction` / `thirdFactionIds`): every faction outside Wathe's civilian, neutral and killer forms,
today the witch faction and Team Jiahao (not the Murderous Witch, who stays a Wathe `NEUTRAL`). Before Wathe's neutral
pass it draws at most one of them per round, 50/50 between the drawable ones, only from
`SparkFactionApi.thirdFactionMinPlayers` players (default 18), with a member cap of `floor(players / dividend)`
(`thirdFactionDividend`, default 10), and deals the roles a SparkWitch lineup returns; forced members of that faction are
always kept, passed in as `presentMembers`, and count toward the cap (`remainingSlots()` = cap minus present).
`SparkDlcRoleRegistry.registerThirdFactionLineups` (after factions, the Corrupt Cop binding and all roles) registers two
pure lineups by method reference:
- Witch (`faction/witch/WitchThirdFactionLineup`, rules in `WitchThirdFactionLineupRules`): without a Grand Witch present,
  one Grand Witch (empty, so undrawable, when she is disabled) then Bewitched on every remaining slot while the
  Bewitched is enabled; with a forced Grand Witch, Bewitched only. Her appearance condition is always false and is not
  consulted: the draw's own minimum replaced `minPlayers(18)`.
- Team Jiahao (`role/jiahao/insider/JiahaoThirdFactionLineup`, rules in `JiahaoThirdFactionLineupRules`): the Corrupt
  Cop, found by exact id in `WatheRoles.ROLES` (empty without NoellesRoles or when it is disabled), plus one partner
  when a second slot is free: one of the enabled Insider, 狮身豪 or Sniper, selected uniformly with the draw world's
  `getRandom()::nextInt` (PR #24; before it the Sniper had no seat and the pick was a 50/50 `nextBoolean` coin
  between the Insider and 狮身豪, owner Q1 2026-11-17). With all three enabled each gets 1/3 of the partner seats
  (the Insider and 狮身豪 each had 1/2); the Corrupt Cop seat and the odds of Team Jiahao against the witch faction
  are unchanged. The index is read at most once, over the enabled candidates in the fixed order Insider, 狮身豪,
  Sniper, and only when a partner seat is dealt with at least two enabled, so the draw sequence is otherwise
  unchanged; with the Sniper disabled the odds are the old 50/50, but the read is `nextInt(2)` where it was
  `nextBoolean()`, so a seed no longer maps to the same partner. With one eligible candidate, it is dealt directly,
  and with none the Corrupt Cop alone. A forced member fills the corresponding seat, and a present Insider, 狮身豪
  or Sniper counts as the partner, so a round never gets two partners from the draw. The draw deals at most two
  members (`MAX_MEMBERS`) and has no killer-count condition; `appearanceCondition` stays false on all three partners
  so no Wathe pass deals them.
Admins set the minimum with `/sparkdlc:thirdFactionMinRequirement <players>` (`command/ThirdFactionSettingsCommand`,
permission `sparkdlc.command.thirdfactionminrequirement`, op level 2, `0` = no minimum; it writes
`SparkFactionApi.setThirdFactionMinPlayers` and applies next round, like the Wraith settings) and the dividend with
SparkFactionAPI's `/wathe:gameSettings set roleDividend third_faction <x>`; SparkWitch registers no dividend command.
Tests: `registry/WitchThirdFactionLineupRulesTest`, `roles/neutral/insider/JiahaoThirdFactionLineupRulesTest`,
`registry/ThirdFactionLineupContractTest`, `command/ThirdFactionSettingsCommandSourceTest`.

`WitchPlayerComponent.serverTick()` preserves this order:

1. Grand Witch ceremonial sword
2. Apprentice ability windows
3. Pig God chase
4. Murderous Witch Death Ray
5. Ninja parry window
6. shared cooldown
7. mana regeneration

(The Saint's ability tick was step 8 until her Hellfire became passive on 2026-11-28.)

The Prophet no longer ticks here; `sparkdlc:prophet_player` ticks itself.

Do not reorder these calls. The existing component ids remain `sparkdlc:player`
and `sparkdlc:witch_world`; packet field order and NBT keys must remain stable.
`sparkdlc:fire_death_ray` carries the caster's yaw and pitch at key press (the attack key
is handled before that tick's rotation packet); a payload without them still decodes and
falls back to the server rotation. The server still decides every Death Ray hit, and confirms every shotgun hit
(the shotgun's client names its target, see the Hunter shotgun aim claim).
On macOS a Ctrl + left press (sprint is Left Ctrl) with no screen stays a left press, uncounted, while the Death Ray
owns the attack exactly as `DeathRayClientHooks.tryFire` decides (`ownsAttack`: confirmed server, player, network
handler, active ray); releases keep vanilla's remap (`client/mixin/role/neutral/murderouswitch/DeathRayMacControlClickMixin`, `client/input`).
The ray's server never checks the held item, so it needs no slot flush.
So on macOS, while the ray is active, a Ctrl + click (sprinting or not) fires the ray instead of using the held item
(knife, revolver); a real right-click still uses it. A player who set the gun fire button to the left
(`client.item.pistol`) fires a pistol or the shotgun in the main hand on the left click, so for them a click fires both
the ray and the gun, as with the AXMC and the launcher.
Perfumer state uses the separate owner-only `sparkdlc:perfumer_player`
component so its target lists are never added to the shared player packet.
Prophet state lives in the separate owner-only `sparkdlc:prophet_player`
component (`NEVER_COPY`, match-id bound), never in the shared player packet. It
holds the Death Sense countdown, an only-growing set of highlighted body entity
UUIDs, the necrology, and Prophecy records. The old `DeathOmenTicks` and
`DeathOmenBodyUuids` NBT keys are no longer read or written.
Black Raven state never enters that shared schema. Victim marks use
`sparkdlc:black_raven_mark`; owner-only progress and completed perceived-player
snapshots (UUID and name, no role) use `sparkdlc:black_raven_perception`, both with `NEVER_COPY`.
Its role-owned active window is exposed to the shared cooldown/HUD path only
through `WitchSkillRegistry`'s stateless active-window provider.
The Feather Blade aim (`BlackRavenTargeting.findAimedPlayer`) treats spectators as transparent:
a Rift Gate occupant (an alive spectator, Riftwalker D3) is never marked, never starts the blade
cooldown, and never shields the player behind its gate. An active Vendetta is an adventure-mode
Wraith and stays a target of its bound killer.

Black Raven settlement exclusion (plan v2 §3.3; owner 2026-10-21, no special case): the Black Raven never counts as
a living player for round settlement, so every win, block, moment and time bonus comes out exactly as if it were not
in the round. Every check reads the raw role through `BlackRavenSettlement` (`getRole`, never `isRole`) and skips
the Raven on top of the host's own alive test:
- W1, Wathe's killer-win check: `mixin/role/killer/blackraven/MurderGameModeBlackRavenSettlementMixin` wraps only the first
  `isPlayerPlayingAndAlive` of `MurderGameMode.tickServerGameLoop` (ordinal 0, the `isInnocent`-guarded civilian
  loop; SparkTraits' `isInnocent` redirect is untouched; the killer-team passenger check stays raw). Raven +
  killers → KILLERS; killers dead with only the Raven and neutrals → whatever the neutrals' own wins give, never a
  PASSENGERS win caused by the Raven; only the Raven alive → KILLERS, Wathe's all-dead order.
- SparkWitch's own counts: `WitchWinConditions` (Witch win and the Shadow Jester showdown gate) and the Murderous
  Witch `checkWin` skip the Raven right after the dormant-Fiend skip.
- NoellesRoles: `FiendWinExclusion.countsAsAlive` also refuses a living raw Raven (class name kept), which reaches
  the Jester-moment and Corrupt Cop loops, `countAliveAndNotSwallowed` and Taotie `hasSwallowedEveryone`. The
  Pathogen's "every other living player is infected" loop (`lambda$registerEvents$14` alive-check ordinal 3) gets
  its own `mixin/role/killer/blackraven/NoellesRolesPathogenBlackRavenSettlementMixin`, which skips only the Raven (the dormant
  Fiend keeps the old Pathogen behaviour). Ordinals are pinned by `BlackRavenSettlementContractTest`.
- Wathe's civilian-death time bonus: `mixin/role/killer/blackraven/GameFunctionsBlackRavenTimeBonusMixin`.
- Other mods: `SparkDlcRoleRegistry` registers `sparkdlc:black_raven` at init directly into SparkFactionAPI's
  `round.settlement.SettlementExclusions.registerRole(Identifier)` (present in every admitted SparkFactionAPI).
  SparkTraits (Last Stand, Final Moment, its own win listener) and SparkStrength (Shadow Jester
  showdown) read that registry; SparkWitch's own seams never do. The same registry also holds the Charon as a
  conditional role (`registerConditionalRole`, see the Charon's settlement exclusion).

Stowaway rules (owner spec 2026-11-02, PR #178; camouflage, whistle, heartbeat and the new kill reward from PR #31).
Profile: Wathe-native neutral, FAKE mood with tasks (tasks pay nothing), infinite stamina (`maxSprintTime(-1)`), no
round clock, no appearance condition; registered right before the Insider and guessed right after it, 狮身豪 (which
follows the Insider since 2026-11-17) and the Sniper (which follows 狮身豪 since PR #245), before the promotion tail.
- Loadout: a SparkWitch `ON_FINISH_INITIALIZE` phase after the default one strips every room key and role letter
  (crafting grid included) and opens the round's state (`StowawayPlayerComponent.open`: both cooldowns at 60 s). A
  `BuildShopEntries` listener adds a lockpick for 200 coins to the Stowaway's shop; `CanSeeMoney` lets a living
  Stowaway see its coins. The Pig trait is excluded for the role (`SparkTraitsApi.registerRoleExcludedTraits`).
- Settlement: the Stowaway never counts as alive for any win, block or moment. Every `CheckWinCondition` listener
  runs inside `StowawayWinScope` (`mixin/role/neutral/stowaway/MurderGameModeStowawayWinScopeMixin` wraps Wathe's single dispatch),
  where `GameFunctions.isPlayerPlayingAndAlive` answers false for a raw Stowaway
  (`mixin/role/neutral/stowaway/GameFunctionsStowawaySettlementMixin`). Outside the dispatch, the NoellesRoles moment trigger and
  head counts skip it through `FiendWinExclusion.countsAsAlive`, and SparkTraits / SparkStrength through SparkFactionAPI's
  `SettlementExclusions` (registered beside the Black Raven; 0.1.5.16+). Wathe's own pre-dispatch checks already skip
  a neutral.
- Round end: every writer of the round-end rows (Wathe's two `setRoundEndData` overloads, SparkTraits' replacement of
  the team overload, which cancels Wathe's body at HEAD) ends in `GameRoundEndComponent.sync()`, so
  `mixin/role/neutral/stowaway/GameRoundEndComponentStowawayWinnerMixin` completes the rows at the server-side HEAD of `sync()`
  (`StowawaySettlement.completeRoundEndRows`): once there is a team result or any other winning row, every ALIVE
  Stowaway row becomes a winner (DEAD, LEFT, LEFT_DEAD lose), and winning Stowaway rows move last so Wathe's
  "first winning row" neutral title never names the Stowaway. A Stowaway row answers `didWin` with its own flag;
  SparkFactionAPI custom faction wins also collect a living Stowaway
  (`StowawaySettlement.register()` registers it as a `FactionCoWinnerRule`).
- State: `sparkdlc:stowaway_player` (`StowawayPlayerComponent`, every player, `NEVER_COPY`, saved). The camouflage
  (block state and face) and the exposure flag sync to everyone; the two cooldowns, the heartbeat and the earned
  shield layers sync to the owner only. It is cleared by `ResetPlayer` (every ready player at round start and every
  player at round end), by `ON_FINISH_FINALIZE`, on a committed death (`StowawayKillRewardService.afterConfirmedDeath`)
  and on its next server tick when the recorded match id no longer matches Wathe's current match (a player who left
  mid-round and comes back after it).
- Skills: one payload, `sparkdlc:use_stowaway_skill` (a boolean: whistle or camouflage), sent by the shared ability
  key (G, camouflage) and Role Skill 2 (N, whistle, `SecondaryAbilityRegistry`). The server re-checks the role, the
  round, life, the cooldown and every skill lock (Knight duel, Control Expert and Engineer stuns, Ninja grapple,
  swallow, silence, `SparkTraitsApi.isRoleSkillBlocked`, Fear) and raycasts the block itself; its payload-policy row
  denies it in SAFE_TIME, STUN, SEEKER, RIFT, FEAR, DUEL_PRIMARY and DAZE, so a dueling Stowaway cannot whistle by
  hand either (N included; the automatic whistle still runs).
- Camouflage: after a 60 s opening cooldown, the primary skill copies the aimed face of a full-cube block within
  interaction range; a failed aim spends nothing. The client renders that face as the player's skin
  (`StowawayCamouflageTextures`, built from the resource-pack sprite with transparency over white, animated frames
  and block tint included; `PlayerEntityRenderer` `getTexture` / `renderArm`), hides the outer skin layer and halves
  the model depth; the hitbox does not change. The effect lasts until death or round end, and using the skill again
  (60 s cooldown) changes the texture.
- Selection veto: a camouflaged Stowaway cannot be picked by another player's individual skill.
  `skill.api.DirectSkillTargeting.allows` asks only the selection vetoes registered there (the Stowaway's is
  `isCamouflaged(target)`), never the player-affect policy list, so for every other target each caller keeps its
  old answer; `canAffect` is the caller's own `canAffectPlayer` plus the veto. Callers: Commander, Natsume
  (hypnosis and the Mischief pencil), Specter (mark and shriek), Dominator, Judge, Guardian Angel, Orthopedist,
  Planner, Professor, Reporter, Medium, Noisemaker,
  狮身豪, Control Expert taser, Knight duel (server and screen), Time Stealer clock and gift
  watch, Mini Wither target pick (its burst and skull hits do not ask), Magician pick,
  Morphling, Phantom backpack, the Pathogen virus, witch skills (`WitchSkillUseService`), Grand Witch targeting, the
  Taotie swallow (`TaotieSwallowBodyguardMixin`) and NoellesRoles' Swapper, Morphling and Assassin packets
  (`mixin/role/neutral/stowaway/NoellesStowawayTargetingMixin`). An action id classified with
  `SparkFactionApi.directPlayerSkill` (today the Party Animal's balloon) is refused on a camouflaged Stowaway by the
  Stowaway's player-affect policy. Knives, guns, area effects and an attack already under way still land.
- Instinct ("同生存大师"): `StowawaySensesClient` registers a `GetInstinctHighlight` listener that returns `skip()`
  (priority 100, the Survival Master's) when a living viewer has no line of sight to a living Stowaway. Impostor
  viewers (owner 2026-11-03): `ImpostorKillerView` routes a living Impostor holding the instinct key through this
  event as a plain killer, so the same skip hides the Stowaway from it. On top of that,
  `client/mixin/role/neutral/stowaway/StowawayInstinctMixin` wraps `WatheClient.getInstinctHighlight` at priority
  2900 (outside every wrapper except the Black Raven veto at 3000; Hanna's and 狮身豪's vetoes share 2900 and are
  listed after it, so they wrap it): for a living viewer it returns -1 for a camouflaged Stowaway and the exposure
  colour for an exposed one in line of sight, before any inner veto or role answer runs.
- Senses: while a living Stowaway has another living role holder within 8 blocks, a local heartbeat (pitched bass
  drum) plays at 160 rpm at 0 blocks down to 80 rpm at 8, and the action bar shows "你感到一阵不安" only while the action
  bar is free or already shows that line (`client/mixin/role/neutral/stowaway/StowawayInGameHudOverlayAccessor`).
- Whistle and heartbeat: a living player within eight blocks adds one heartbeat per second. Alone, the Stowaway
  loses one heartbeat every two ticks. Reaching 100 outlines the Stowaway in light red (`0xFF9C9C`) to living viewers
  with line of sight. The whistle has a 60 s opening cooldown and a 30 s reuse cooldown, sounds within 12 blocks
  (`sparkdlc:player.stowaway_whistle`, fixed range), and pays 50 coins. At ten or more heartbeat, the whistle fires
  on the server tick when ready, even while the player is unable to use skills manually, and keeps the heartbeat.
- Kill reward: when a camouflaged Stowaway's death commits (`mixin/role/neutral/stowaway/GameFunctionsStowawayRewardMixin`
  reads the camouflage at the HEAD of Wathe's `killPlayer` and pays at its TAIL, only when the victim is recorded dead
  and Last Stand did not intercept), the committed responsible player (`JudgeKillAttribution.committedResponsible`,
  else the killer) gains, by effective faction: one earned shield layer as a civilian, 50 coins as a killer or a
  Jiahao, or 50 coins and 50 mana as a witch. Other neutrals gain nothing.
- Earned shield: kept on the holder's `StowawayPlayerComponent` until spent or the round ends, shown on the holder's
  HUD. The same mixin spends one layer at Wathe's first `getPsychoTicks()` call in `killPlayer` (after every
  `KillPlayer.BEFORE` listener, the force flag and `ShouldPiercePsychoArmour`, like the Specter, curtain and Bell
  Ringer shields; it is listed before them, so it is spent first) and cancels the kill, with Wathe's psycho-armour
  sound and a `shield_blocked` record (`sparkdlc:stowaway_earned_shield`). It never starts Psycho Mode. A USEC shot
  pierces it through `UsecShieldPierce.tryPierce` (the layer is spent and the kill goes on). Second Strike counts it
  through `SparkTraitsApi.registerSecondStrikeShield`.

Schrödinger's Cat rules (owner 2026-11-03/04, PR #182). Profile: Wathe-native neutral, REAL mood with tasks (+25
coins per task), passenger stamina, no round clock, no appearance condition; registered after the Stowaway and before
the Recruit (so before the Athlete, the Discoverer, Noa, the Ragpicker and the Insider), guessed right after the
Stowaway, before the promotion tail.
- Trigger: `mixin/role/neutral/cat/GameFunctionsSchrodingersCatMixin` injects on the alive branch's `changeGameMode(SPECTATOR)`
  call in `killPlayer` itself (no shift) with `order = 1100`: Tofana sits one instruction earlier (`shift = BEFORE`)
  and SparkTraits Last Escape on the same call with the default order, so the cat runs after both and after every
  `@WrapMethod` pre-call, HEAD veto, `KillPlayer.BEFORE` listener and psycho armour: protections are spent first
  (owner 2026-11-04) and only a death that really commits reaches the cat. Forced kills count (bell toll, time
  curse…). The cat dies normally when the round is not ACTIVE, there is no killer or the killer is the cat, the reason
  is `wathe:fell_out_of_train` or `noellesroles:voodoo`, it is swallowed by a Taotie (FiendFeign's guard), or the
  killer's side is none. Cancelling there skips the death mark, kill reward, corpse, drops and `KillPlayer.AFTER`, like
  Tofana; the takeover still resets the poison (Wathe's next step) and ends a Knight duel the cat is in
  (`KnightDuelService.endForTakenOverDeath`).
- Side (`SchrodingersCatRules.sideOf`): Corrupt Cop, Insider or 狮身豪 (`InsiderParticipation.isTeamRole`) → Insider;
  any `WitchFactionRules.isWitchFactionMember` killer (Grand Witch, every accomplice incl. the Bewitched and special
  accomplices, Curser) → Bewitched; otherwise the
  killer's SparkFactionAPI EFFECTIVE faction: KILLER → `wathe:killer` (an Impostor civilian counts), CIVILIAN → a random
  unheld police variant through `PoliceSlotAssignmentService.choose` (plain Vigilante only once every variant is held;
  an Emma whose one claim per round is taken is skipped, and a role a guard still refuses falls back to the Vigilante;
  the Apprentice Witch is an innocent role, so it gives police); anything else (Murderous Witch, Fiend, other
  neutrals) → the cat dies.
- Spectre (FiendFeign pattern): never marked dead; pinned spectator at its ground-snapped hit position for 3 s, own
  camera, every `killPlayer` on it refused at HEAD (`order = 0`); the `mixin/role/neutral/cat/` spectator guards drop NoellesRoles
  Swapper requests, spectator-menu teleports and camera possession, and the voice plugin mutes it. It then gets up at
  that spot in its saved game mode with zero velocity, the role is written under the
  `sparkdlc:schrodingers_cat_transform` replay cause, and `RoleAssigned` fires for the role's own kit and skills
  (Bewitched promotion pattern). Roles that equip only at the round start get their per-player late entry
  (`SchrodingersCatLoadouts`: Knight, Control Expert, Judge, Seeker, Black Raven, Insider master key). The higher of the
  old and new balance is kept, the shop is rebuilt, SparkTraits swaps ineligible traits through its facade, the totem
  sound plays and the role announcement replays. The round leaving ACTIVE, a role change or a death mark during the window only
  restores the body; so does a disconnect, in a `DISCONNECT` phase ordered before Wathe's and moved onto the server
  thread with `execute`, so Wathe's disconnect kill (no killer) then goes through. State is in memory, server thread only, cleared at every round boundary, reset and
  server stop.
- Settlement (`SchrodingersCatSettlement`): an untransformed cat never counts as alive for any win, block or moment —
  the Stowaway's seams (`StowawayWinScope` via `mixin/role/neutral/cat/GameFunctionsSchrodingersCatSettlementMixin`,
  `FiendWinExclusion.countsAsAlive`, SparkFactionAPI `SettlementExclusions`) — but unlike the Stowaway it never joins
  the winners: every row writer already gives a neutral row `isWinner=false`. A transformed cat holds another role id,
  so it counts and wins as that role.

Bell Ringer state never enters that shared schema either. `sparkdlc:bell_echo`
(`NEVER_COPY`, owner-only sync, match-id bound) holds the forced Echo task
marker and deadline, the red heard-hint window, and the ringer's server-computed
toll-target flag; the owner's client receives the Echo task type, the toll flag,
and remaining-tick counters, never absolute server ticks. A silent Echo drop
(role change, death, non-participation, lost real sanity) removes the marked
Wathe task with the marker, so it can never pay out as an ordinary task. Echo reaches
Wathe's mood loop through `mixin/role/killer/bellringer/PlayerMoodComponentBellEchoMixin`
(`remap = false`, no `@Redirect`): it holds normal task generation, keeps the
Echo completion out of `TaskComplete.EVENT` (Wathe's +0.5 mood and completion
arrow remain), and scales `MOOD_DRAIN` while the marker is active. The task
line is restyled only through `client/mixin/role/killer/bellringer/` on
`MoodRenderer$TaskRenderer`. Owner-approved exception: the bell toll
(`sparkdlc:bell_toll`) is a forced, terminal kill that pierces every role,
item, and trait protection (registered as SparkTraits-terminal); only
SparkFactionAPI's structural `canAffectPlayer` veto still applies. Guards that
ignore Wathe's `force` flag (currently only the Saint HEAD guard, which refuses Voodoo alone since 2026-11-28) opt out through
`BellRingerRules.piercesProtection`. As with sword piercing, protections that
run as `KillPlayer.BEFORE` listeners still pay their normal costs before the
forced kill proceeds. The Bell Ringer never renders in the
`gui.sparkdlc.skills` panel.

Time Stealer state never enters that shared schema either. The victim-owned `sparkdlc:time_theft`
(stealer UUID, match id, theft tick, last applied stage) and the stealer-owned
`sparkdlc:time_stealer` (authoritative `ClockReadyAt` tick, match id, and the `UndeliveredStamps`
retry counter) are both `NEVER_COPY`, never synced, and bound to the current Wathe match id (bound
in a SparkWitch `ON_FINISH_INITIALIZE` phase ordered after Wathe's default phase, and re-bound by a
holder's own tick if that was missed); a stale match clears a curse. The Clock is a plain `Item#use`
with a server-side ray (7.0 blocks, unexpanded-hitbox line of sight, ineligible players transparent)
and no custom packet. It ignores factions (owner decision 2026-10-05, replacing Q10): any exact Time
Stealer may use it, Conscience included, and any living participant other than the user is a target,
fellow killers included, so they are no longer transparent; the Last Escape, Vendetta, structural
`canAffectPlayer` and already-stolen vetoes still apply. A Conscience Time Stealer's curse kill
of a civilian-side player still triggers SparkTraits' own Conscience punishment. The 45 s cooldown (also at round start) is an authoritative server tick
written only after a committed theft (or a Seeker device absorb, below), so a refusal costs nothing.
The curse advances only from the victim's own component tick on absolute world ticks: silent for 15
s, then Slowness I-IV (no particles) and a chime sent to the victim alone at 15/20/25/30 s, and the
lethal fifth chime at 35 s. Second owner-approved exception: the Clock curse kill
(`sparkdlc:time_stolen`) is a forced, terminal kill (registered as SparkTraits-terminal when the
server starts) that settles exactly once, after the curse and its Slowness are cleared, and pierces
every role, item, and trait protection. Only a Timekeeper purchase lifts a curse before it settles;
curses keep running after the Time Stealer dies, changes role, or disconnects.
`TimeStealerRules.settleActor` picks the outcome: ATTRIBUTED when the stealer is online, still
exactly the Time Stealer, and SparkFactionAPI's structural `canAffectPlayer` allows the kill;
UNATTRIBUTED when the stealer is offline or no longer the Time Stealer, so the curse still kills
with no killer; VETOED when that structural veto refuses the attributed kill, so the curse is spent
and never turned into an unattributed kill. The kill always runs inside
`JudgeKillAttribution.runWith` for the Time Stealer's UUID, so a Judge kill ban on that UUID still
blocks it. A vetoed or blocked curse is spent, never retried, and changes neither the round time nor
the stamps. The Saint HEAD guard ignores Wathe's `force` flag and opts out through
`TimeStealerRules.piercesProtection`. As with the bell toll, protections that run as
`KillPlayer.BEFORE` listeners still pay their normal costs before the forced kill proceeds. Wathe's
civilian-death time bonus (+30 s) is suppressed only for `sparkdlc:time_stolen` through
`mixin/role/killer/timestealer/GameFunctionsTimeStolenClockMixin` (`@WrapOperation` on the single
`GameTimeComponent.addTime` call in the five-argument `killPlayer`, `require = 1`, `allow = 1`, no
`@Redirect`); every other death reason keeps it. (Separately, a dying Black Raven adds no time either: the settlement
exclusion's own wrap on the same call, `mixin/role/killer/blackraven/GameFunctionsBlackRavenTimeBonusMixin`.) Only a confirmed
death in the same `ACTIVE` match that SparkTraits did not intercept then sets the round time to exactly
`max(0, t - 600)` (it may drain to 0, and then the civilians win on time) and grants one stamp to a living exact
Time Stealer.
A Conscience Time Stealer also earns one stamp per completed task (owner decision 2026-10-05): the
role's own `TaskComplete` listener pays a living exact Time Stealer whose SparkFactionAPI effective
faction is known and not `wathe:killer` (`TimeStealerRules.earnsTaskStamp`), since Wathe fires
`TaskComplete` for a killer's fake tasks too; the grant keeps its usual holder and match gates.
The same Conscience Time Stealer also holds a second bound watch, the Gift Watch
(`sparkdlc:time_stealer_gift_watch`, owner decision 2026-10-05), the Clock in reverse. It is
granted lazily from the living holder's tick (`TimeGiftWatchLoadout`, because SparkTraits Conscience
settles after RoleAssigned) and kept in the hotbar next to the Clock without ever displacing it;
since 2026-12-01 nobody loses a copy for role or faction. It uses the Clock's ray and target vetoes (`canGift`), with its
own SparkFactionAPI action id `sparkdlc:time_gift` and "already gifted" in place of "already
stolen", and never the user; Seeker devices neither absorb nor block it. Its 45 s cooldown (also from the first grant of the round) is the
authoritative `GiftReadyAt` in `sparkdlc:time_stealer`, independent of `ClockReadyAt`, and written
only after a committed gift. The target-owned `sparkdlc:time_gift` (`NEVER_COPY`, never synced,
match-bound; giver, match, gift tick, stage) runs the curse's timeline in reverse: silent for 15 s,
Speed I-IV with a private chime at 15/20/25/30 s, and at 35 s Speed V for 5 s, full sanity
(`setMood(1)`) and a private actionbar line, after which the gift ends and its Speed runs out. No
effect is ever removed early, the Timekeeper never lifts a gift, a gift and a curse on the same
player run independently, and gifts keep running after the giver dies or leaves.
Removing the curse's Slowness is chain surgery (`SlownessChain`, `TimeTheftSlowness`): the live
effect is read through `StatusEffectInstance.CODEC`, only the curse's own node is taken out, and
foreign Slowness (a Control Expert stun, Grand Witch Heaviness) keeps its level and duration. Known
limitations: vanilla already discards a same-or-weaker, same-or-shorter effect that the curse fully
covered; a stage whose application left an existing same-level foreign node untouched (it already
lasted as long or longer) owns nothing and removes nothing, but a same-level foreign Slowness
applied after the chime that is indistinguishable from the curse's node (same flags, remainder
within one tick) is removed with it, and after a reload the curse conservatively owns no node (the
ownership flag is not persisted); and a changed chain is written back as a new effect instance, so a
role that tracks its own effect by identity (the Control Expert's owned-effect record) may not
recognise a restored foreign instance, which is harmless because Wathe clears every effect on reset.
The only rescue is the NoellesRoles Timekeeper counter: a committed `ShopPurchase.AFTER` purchase
whose display item is `noellesroles:timekeeper_reduce_time`, in an `ACTIVE` round, by a living
player whose current Wathe role is exactly `noellesroles:time_keeper` and whose SparkFactionAPI
effective faction is known and not `wathe:killer`, lifts every curse in the world, grace period
included, with no immunity window and no change to cooldowns, stamps, or time beyond the purchase
itself; a victim who was offline during the purge is lifted on their first tick back in the same
match. An Impostor Timekeeper (killer faction) and a SparkStrength Coroner disguised as a Timekeeper
(still the Coroner role) never count. The policy lives in
`TimeStealerRules.countsAsTimekeeperRescue` and `TimekeeperCounter`; SparkWitch never mixes into
`TimekeeperShopHandler$1` or its `addTime` call, registers no `ShopPurchase.BEFORE` listener for the
counter, and never measures the time change, and the AFTER listener catches its own exceptions so it
never throws back into `PlayerShopComponent.tryBuy`. Time Stamps (`sparkdlc:time_stamp`, stack of
64) are the role's physical currency; no component holds a stamp count. The balance is the stamps in
the holder's own `PlayerInventory` plus the open handler's cursor: the server computes it for
purchases, and the owner's client computes the same value from its synced inventory for the price
label and HUD. The Clock and stamps are bound items: they share `TimeStealerInventoryRules` (whose
click and world-target checks are the strict `item/BoundItemRules` policy) and the
three item-generic mixins in `mixin/role/killer/timestealer/`, never become item entities, never leave the
holder's own inventory slots, never death-drop, and are hidden from other living players' held-item
view through `NoellesHiddenEquipmentRegistry`; beyond the Bell Ringer's rules they also refuse shift-click
moves and offhand swaps, and a living holder keeps exactly one Clock in the hotbar. A stamp stack
caught by the `dropItem` guard is emptied in place (move semantics) and re-delivered only to a
living holder, so no drop path duplicates stamps. Vanilla `/give`'s cosmetic count-1 copy
(`util/GiveCommandDropScope`) is only cancelled, never emptied or re-delivered, so a give yields exactly
the requested stamps and its message keeps the item name. Only a living, playing, exact Time Stealer may
hold stamps (spectator mode does not count against it, so a Time Stealer swallowed by the
NoellesRoles Taotie keeps the Clock and stamps and still receives grants); everyone else is stripped
on role change, terminal death, reset, finalize, and a staggered 20-tick sweep. Grants go
hotbar-first (an existing stack, then an empty hotbar slot), then into hidden main slots or the
offhand, and only then into the server-only `UndeliveredStamps` counter, which purchases cannot
spend; stamps are merged into one stack each tick but never moved into a freed hotbar slot. Stamp
purchases run inside the 0-gold entry's `onBuy` on the server thread: they reserve (remove) the
cost, run the native effect, and undo the reservation into the exact slots if the effect fails, so
paying can free the hotbar slot a grenade or Psycho bat needs. There are no posthumous stamps: a
Clock kill that lands after the stealer's death, role change, or disconnect grants nothing. A
same-match re-assignment of the Time Stealer role keeps stamps and the cooldown without knowing the
previous role (a stray holder is swept within 20 ticks anyway). A
nearer Seeker device absorbs the Clock and breaks only when an eligible target stands behind it: the
break is recorded as `SeekerBreakSource.CLOCK`, nobody is stolen from, and the Clock goes on
cooldown; unlike the Taser and the Feather Blade, a Clock miss stays free and never breaks a device.
The shop is a role-gated deny-list rewrite of the native killer shop (`TimeStealerShopRules`, built
on both sides from the synced role): `poison_vial` and `scorpion` are removed, the native `grenade`
is replaced in place by the 3-stamp `sparkdlc_time_stealer_grenade` with the normal Wathe grenade
display (so SparkStrength still appends its own coin-priced M67), `psycho_mode` is replaced in place
under the same id (3 stamps, native cooldown kept), and the 1-stamp
`sparkdlc_time_stealer_add_time` (+60 s) follows it; every other entry keeps its price, stock,
cooldown, and callback, and the list is never cleared. The role's `ShopPurchase.BEFORE` listener
checks the exact role first and only ever denies, never `allow`s. The Time Stealer never renders in
the `gui.sparkdlc.skills` panel.

Control Expert state never enters that shared schema either.
`sparkdlc:control_expert_status` (`NEVER_COPY`, owner-only sync) holds only the Disruptor
and stun countdowns; the stun counter is never persisted, and the owner's client never unlocks
before the server's zero sync. Stun effects are attributed to the user of the item, and only
effects the stun itself introduced are removed on a terminal (not Last Stand-intercepted) death,
reset, finalize, or disconnect. The Control Expert is non-lethal: no item calls `killPlayer`,
the Taser never joins `wathe:guns` or `GunShootPayload`, and the Shock Device is a role-owned
entity, never Wathe's grenade. A Shock Device already thrown still stuns after its thrower died, left or stopped
participating mid-flight (T-0069, as the Holy Flash): targets are then judged by
`ControlExpertTargeting.canAffectWithoutActor` (no faction veto, Last Escape honoured, active Vendetta endpoints
untouched), the same rule decides who stops it, and the stun is credited to the owner while still present.
The Disruptor, Taser and Shock Device work for whoever holds them
(owner 2026-11-30, "谁持有谁能用"): `ControlExpertTargeting.canUse` reads no role (running round,
`ROLE_HOLDER` participant, not stunned, no trait role-skill block), and the Taser crosshair hint
(`TaserClientTargeting`) follows the same participant gate. The shop, loadout, economy and the
Vigilante gun exemption stay the Control Expert's. Wathe's
gun packet sees the Control Expert as its native Vigilante only through
`mixin/role/civilian/controlexpert/ControlExpertPoliceGunMixin` (OR-wrapped `isRole`, no `@Redirect`). The
stun's input lock is client-side; the server denies item use, interactions, and the listed C2S
payloads (`ControlExpertStunGuards`, `ControlExpertStunPayloadGuardMixin`). Add-on sessions those
guards cannot end read the stun through the public `SparkRoleApi.isControlExpertStunned(PlayerEntity)`
(2026-10-07, name and signature frozen): SparkStrength reflects it to refuse and end a Bomber drone pilot
session as STUNNED, since drone moves and exit stay off the deny-list. The SparkStrength Serial
Killer's psycho-pistol shot (`sparkdlc:serial_pistol_shoot`, 2026-10-07) is classified as a gun
shot: it sits on every list that holds `wathe:gunshoot` (stun, Seeker session, Rift occupant), and
`role/civilian/vendetta/VendettaTargetingPacketGuard` drops it like `wathe:gunshoot` when Vendetta
pair isolation refuses the target (target id read through the id's registered codec, no SparkStrength
class named). Unlike `wathe:gunshoot`, it is also on Grand Witch Fear's list, like the Demon Hunter
pistol (owner decision 2026-10-07). The Savior pistol shot (`sparkdlc:savior_pistol_shoot`, PR #200) is a gun shot
on the same lists and is dropped by that guard too; its target id is read directly from `SaviorPistolShootC2SPayload`
(a fixed INTEGER, not a VarInt). Like `wathe:gunshoot` and unlike the Serial Killer shot, it is not on Fear's list.
The Disruptor gates
keyed instinct only through `client/mixin/role/civilian/controlexpert/ControlExpertInstinctGateMixin`
(`@WrapMethod` on `WatheClient`). The Control Expert never renders in the
`gui.sparkdlc.skills` panel.

Reality stabilization anchor (`sparkdlc:reality_anchor`, PR #14). A saved, static entity that is never an obstacle:
`damage` always answers false, projectiles fly through it, explosions, fluids, pistons and portals ignore it. Every
break ends in `RealityAnchorEntity.destroy()` and comes from `entity/RealityAnchorHits`: a left-click
(`AttackEntityCallback`, default phase, so the stun / hypnosis / session-lock phases refuse first; reach is vanilla's,
line of sight is re-checked), the server ray of a gun (`gunShot` for the client-targeted ones: Wathe's receiver through
`mixin/entity/GunShootPayloadRealityAnchorMixin` at the `recordItemUse` anchor, the NoellesRoles Demon Hunter pistol
through `mixin/entity/DemonHunterShotRealityAnchorMixin` at its receiver's `recordItemUse` anchor (5-block pick range),
the Savior pistol, the Bandit revolver, the serial pistols; `destroyAlongRay` for the double barrel's pellets and the
shared rifle path of the M1903A4 and the M16A4, `M1903A4Combat.fireRifle`; `destroyAlongPath` for the AXMC's bullet
polyline up to where it stopped, match shots only, `UsecRifleFireService`, with no block test since the tracer already
decided which blocks the round pierced), and a blast (`onBlast`, sphere plus line of sight like the Seeker devices:
the Wathe grenade from the TAIL hook of `mixin/item/grenade/GrenadeBlastMixin`, the M67 in `M67GrenadeEntity.explode`,
which also covers the M67 a grenade drone drops, and the bomb drone in `DroneCombatService.detonate`, each after its
kills and with its own radius). The Demon Hunter pistol, the AXMC, the M67 and the drones were added by the owner on
2026-12-04. A ray breaks only the nearest anchor in front of the first COLLIDER block and of the entity the shot hit
or claimed; the anchor never stops a shot and no call site changes what the weapon does to players. Other weapons
(launchers, thrown items) do not break it.
The anchor glows by itself (owner 2026-12-04, "改成这个方块本身发光"): `RealityAnchorEntityRenderer` draws it at full
light (`LightmapTextureManager.MAX_LIGHT_COORDINATE`) and it lights nothing around it. Until then it lit its
surroundings through a level-15 `minecraft:light` block of its own; an anchor saved with one still reads that block's
position from its NBT (`LightPos`) and removes it on its first tick (or when it is removed for good before that),
only if it is still that exact block and without neighbour or shape updates. No anchor writes a new one. An anchor
placed while a Wathe match is active stores the match id (`Match`, `GameRecordManager`): `ON_FINISH_FINALIZE` discards
the loaded ones silently and one that loads later removes itself on its first tick. An anchor placed outside a match
stays until broken.
Night vision (`RealityAnchorAuraService`): players within 5 blocks get 60 s, refreshed every 20 ticks, removed within
20 ticks after leaving, on disconnect and at server stop. The service only ever removes an effect that still matches
its own grant (ambient, no particles, no icon, amplifier 0, expected remaining ticks ± 5); a player who already has
night vision is not touched, and an effect another source changed is handed over, never removed.
Instinct: within 15 blocks the local player's two keyed Wathe gates read false
(`client/mixin/entity/RealityAnchorInstinctGateMixin`, the Control Expert gate's scope: key-gated highlights and
instinct light, never the always-on outlines; spectating viewers are exempt). The check is the client's own, cached per
client tick. The placed model is `assets/sparkdlc/blockbench/reality_anchor.json`, outside `models/` because vanilla
would log it as a broken model; it is baked once per resource reload.

Fabric runs `ServerPlayNetworkAddon#receive` on the Netty thread (vanilla `onCustomPayload` has no
`forceMainThread`); only the Runnable it hands to `MinecraftServer#execute` runs on the server thread. Every
SparkWitch payload guard there (`mixin/faction/witch/ServerPlayNetworkAddonFearMixin` for Vendetta targets and Fear, plus the stun,
Seeker session, Rift session, crow-body, hypnosis, Knight duel, Hiro feign and Kidnapper control guards) is a
`@WrapOperation` on that single call, never an `@Inject`. On
Netty it only picks payloads by id from immutable sets; it reads the player, world and components inside the
scheduled Runnable, atomically with the handler (2026-10-22). The Fear/Vendetta wrapper has `priority = 900`: it is
applied first, so it sits innermost and judges Vendetta (silent) and then Fear before any other guard.

Those id sets (stun `ControlExpertStunRules.BLOCKED_PAYLOADS`, Seeker `SeekerRemoteRules.BLOCKED_WHILE_VIEWING`, Rift
`RiftSessionRules.BLOCKED_WHILE_INSIDE`, Fear's role-skill and silent sets in `GrandWitchFearService`, the Knight's two
lists in `KnightDuelSkillLock`, hypnosis extra and silent sets in `NatsumeHypnosisGuards`) are aliases of
`net/policy/GeneratedPayloadPolicy` (the one generated class of the mod), generated from `config/payload-policy/actions.tsv`: one row per
C2S payload id, an explicit allow/deny per lock, reasons in its note column (2026-11-13). Never list ids by hand: edit
that table and run `python3 tools/payload_policy.py generate --repo .`;
`check` with the same arguments fails on a stale generated file or on a registered C2S payload without a row.
`VendettaTargetingPacketGuard` keeps its typed target check; the table's VENDETTA_TARGET column records its five ids.
这些 id 集合（眩晕、搜寻者、裂隙、恐惧的技能与静默集合、骑士的两份名单、催眠的额外与静默集合）都是
`net/policy/GeneratedPayloadPolicy`（本模组唯一的生成类）的别名，由 `config/payload-policy/actions.tsv` 生成：每个 C2S
数据包 id 一行，每种锁一格显式的 allow/deny，理由写在 note 列。不要手写 id：修改该表后运行上面的 `generate` 命令；
同样参数的 `check` 会在生成文件过期或已注册的 C2S 数据包缺少表行时失败。`VendettaTargetingPacketGuard` 保留自己的
类型化目标判定，表中 VENDETTA_TARGET 列记录它判定的五个 id。

Role HUD panels draw through `client/hud/RoleHudDispatcher` (2026-10-22), behind two default-priority seams:
`client/mixin/hud/RoleHudRenderTailMixin` (`InGameHud.render` TAIL, which still runs under F1: Curser, Guardian Angel,
Orthopedist, Savior, Saint, Vendetta, Kidnapper control screen, Natsume, Saboteur, Commander) and
`RoleHudDispatcher.renderMainHudTail`, called last by the one main-HUD TAIL hook `client/mixin/hud/MainHudDispatchMixin`
(`renderMainHud` TAIL, hidden by F1: Witch mana with the tarot snapshot and slip, Witch skill, Magician, Black Raven). Since 2026-11-13 every text layer of the first seam returns on vanilla
`options.hudHidden` itself (`RoleHudDispatcher.hiddenByF1`; Savior, Natsume and Commander check it in their own gate); only the
Kidnapper control screen stays under F1, because its black fill is the drug's blindness. `HudRenderCallback` HUDs
(`HunterTrapDismantleHud`, the Blind view fallback hint in `BlindRenderWiring`, `BlackRavenCrowBoundaryOverlay`, the
corner lines) also fire under F1 and check `hudHidden` themselves; full-screen gameplay masks that F1 must not peel
off (Holy Flash, Rys-T visor, the Seeker remote-view panels) keep drawing.
The layer order is the draw order and matches the old per-role mixins' config order, so the group keeps its slot
relative to Fabric's `HudRenderCallback` and Wathe's own TAIL injects. Each layer owns its gate (the Vendetta,
Kidnapper and Magician layers have no confirmed-server check, as before); a new panel adds a layer, not another
`InGameHud` TAIL mixin. The Holy Flash overlay (priority 1100) stays its own mixin and draws after them. The mana
row and the Tarot divination table sit under Wathe's money, and move under SparkStrength's killer team-wallet row
while that row shows (a Witch Maiden on a killer team, or a Tarot Reader with the Impostor trait) through
`KillerTeamEconomyClientHooks.topRightHudBottom`, the seam the inventory card already uses. The table's title
y comes from `TarotDivinationHudLayout.headerY` and is part of the renderer's measure cache key, so
`backingBounds` (the selector's HUD nudge) follows the moved table.

Holy Flash state never enters that shared schema either. `sparkdlc:holy_flash` (`NEVER_COPY`,
owner-only sync, never saved) holds the flashed player's total and remaining ticks, the burst
position, and whether they faced it; it uses no vanilla Blindness, so Blindness cleanups never touch
it, and the client only draws the mask and plays the ringing. The Saint's only shop entry is the
re-buyable 75-coin Holy Flash (role-only gate, default buy handler, which needs a free hotbar slot
and never merges stacks). A deny-only `ShopPurchase.BEFORE` listener refuses a purchase when the buyer
already carries 3 or more (main, hotbar, offhand, crafting grid and cursor stack). Because the shop makes
`ShopUtils.canAccessShop` true for the Saint, `SaintEconomyService` answers `CanSeeMoney` DENY for a Saint that
is not playing and alive, keeping dead and STARTING-phase coin visibility (and SparkTraits money-trait
eligibility) unchanged. Throws, bursts and flashes exist only while Wathe's status is ACTIVE
(`HolyFlashRules.isActivePhase`), so the ringing never spills into STOPPING. Any participant may throw one; the
throw's `recordItemUse` shows as `replay.item_use.sparkdlc.holy_flash` through `HolyFlashReplayFormatter`
(registered from `HolyFlashFeatureService.register()` since 2026-11-13; before that Wathe dropped it).
The role-owned `HolyFlashEntity` (never Wathe's
grenade, so no grenade hook fires) bursts on its first block or entity hit with sound and particles
but no damage. It flashes every participant whose hitbox is within 6 blocks of the burst (nearest point
of the body, `HolyFlashTargeting.bodyDistance`) and whose eyes have line of sight to it; facing away keeps
3/4 of the duration (owner buff 2026-10-07, was 4 blocks to the eyes and halved). The thrower is included and needs only participation; everyone else must also pass
SparkFactionAPI's `sparkdlc:holy_flash` veto, Last Escape, and Vendetta isolation. If the thrower
died or left mid-flight, the burst still blinds without an actor: no faction veto, Last Escape still
honoured, active Vendetta endpoints untouched. `mixin/role/civilian/saint/GameFunctionsHolyFlashDropMixin` (HEAD guard on
`shouldDropOnDeath`) keeps flashes out of death drops, and a confirmed (not Last Stand-intercepted)
death removes them. Reset and finalize clear every flash and discard flashes still in flight.
The server tick ends a flash as soon as its holder stops being a participant (death, spectating,
creative, active Wraith). A Rift Gate occupant is the exception: it is an alive spectator
(Riftwalker D3), so entering a gate never cleanses a flash, which keeps counting down inside.
No new flash reaches an occupant, with or without a thrower: the victim filter requires a
participant first, and the `sparkdlc:holy_flash` veto denies occupants as well. The
Holy Flash never renders in the `gui.sparkdlc.skills` panel.
Client side lives in `client/role/civilian/saint/`: `HolyFlashOverlayRenderer` (via `client/mixin/role/civilian/saint/HolyFlashHudMixin`,
`InGameHud.render` TAIL, priority 1100) draws owner pick B — a bright spot at the projected burst, then
black held to 60% and eased out — above every HUD overlay, including the Seeker remote view;
`HolyFlashAudioClient` plays the `sparkdlc:skill.holy_flash_tinnitus` loop and drives
`client/mixin/role/civilian/saint/HolyFlashSoundSystemMixin`, which multiplies every other sound by a factor floored
at 0.1 (composes with SparkAssist); `voice/ClientVoiceReceivers` reaches `HolyFlashVoiceReceiver`
on the physical client only to scale incoming Simple Voice Chat PCM by the same factor.
The Blind takes only the audio side (owner decision Q12): the server flashes a Blind like any other
participant (same radius, sight, facing and duration rules, no role check), and the mask alone is skipped
while `BlindView.isActive` holds on that client, so nothing is layered over the echo view or its
fail-closed black; the tinnitus, the muffle and the voice muffle are not gated on the Blind view.

Seeker state never enters that shared schema either. `sparkdlc:seeker_status` (`NEVER_COPY`,
owner-only sync) holds the device holder's car, cameras, session, battery, cooldown-reason, and mark state
bound to the current Wathe match id; remote-session bookkeeping stays server-only and is never
synced or saved, and other players never see the battery or the mark. Every player has the component, and since
2026-12-01 the car and the camera work for whoever holds the items (Any-holder items under Runtime Invariants): the
Seeker is the role that starts with them, and "owner" below is the player whose devices they are, whatever the role. A
police-channel member who owns no device uses only its session fields, while watching a camera of the channel
(shared cameras, below). The remote view is a
client-only camera switch (`MinecraftClient#setCameraEntity` on the owner's client); the server
never calls `ServerPlayerEntity#setCameraEntity`, so server camera writers (Taotie, Last Stand,
Depression) keep working and the body stays in place. While the owner views the car or camera,
their own body is outlined through walls on the owner's client only
(`client/role/civilian/seeker/SeekerBodyClientHooks`, `SeekerRules.OWN_BODY_COLOR`), and the outline ends with
the view. The possession filter is a private
`PostEffectProcessor`, never `GameRenderer.postProcessor`. The Blind echo view is another private
processor; the shared `client/mixin/render/PostEffectProcessorAccessor` only reads a private processor's
pass list (for per-pass matrix and array uniforms, never adding or removing passes) and is used only
by `client/role/civilian/blind/render/BlindEchoView` and `client/sabotage/linesight/BlackoutLineSightView` (blackout
line vision). A placed camera's look (`LOOK_YAW`,
`LOOK_PITCH`) and `VIEWING` flag are public DataTracker state that every tracking client renders
(the head follows the view, the LED glows while anybody views, and an idle head holds its last look); a
viewing client sends `seeker_camera_look`, and the server accepts it only for the sender's own open
CAMERA session on that camera (the owner's, or any other police-channel viewer's) and clamps it into
that camera's cone (`SeekerCameraLookRules`; the latest look wins). Sessions are server-authoritative: the
client never predicts entry, and every exit except the owner's own Shift is detected on the server.
The owner's client only simulates the car it drives (`SeekerRules.CAR_SPEED` 0.375 blocks/tick, owner
decision 2026-10-04), and every move is validated against the shared `SeekerCarPhysics` (speed budget,
replay, a server-side fall model that never trusts the client's velocity, play-area clamp). Neither the
car nor a camera has a distance limit from the body (owner decision 2026-10-04): the Wathe play area is
the only spatial bound of open, the per-tick exit (`OUT_OF_RANGE`, a stable name that now means outside
the play area) and the car clamp; deploy and camera-place reach limit placement only. Console
availability, quick connect and camera cycling therefore read the owner-synced car state and camera
list (and, for other Seekers' cameras, the tablet snapshot's camera rows; `SeekerClientState.viewableCameras`),
never client entity presence (a far device is usually untracked until a session views it), and
the CCTV HUD shows the body distance without a range bar. The session lock (`LOCK_SCOPE = SESSION`) applies only while
the Seeker drives the car or views a camera: `mixin/role/civilian/seeker/SeekerSprintLockMixin` clears sprint on
both sides, `SeekerInteractionGuards` fail the Fabric player callbacks in the `seeker_session_lock`
phase, `mixin/role/civilian/seeker/SeekerSessionPayloadGuardMixin` drops the blocked C2S payloads on the server
thread, and inventory clicks and drops are denied. The body stays locked, but the driven car itself
may right-click whitelisted doors, trapdoors, fence gates, buttons, and levers through
`seeker_car_use`: the owner's client takes the use-key presses via
`SeekerRemoteKeyDrain#sparkdlc$takePresses` while the body's use stays locked, and
`remote/SeekerCarUseService` bypasses the body's use callbacks by design, re-validates the session,
reach, the car's forward cone, and line of sight from the car's eye, and acts with an empty hand,
so the body's held item is never used from the car. Device entities never save to disk and cannot be
summoned; every device is swept at game start and at finalize. The Seeker starts with one camera
(owner spec 2026-11-28, `SeekerLoadoutService`, also on the mid-round path) and may own any number of
cameras (150 each, no cap); the `seeker_camera` item cools down for 60 s from the loadout grant and for
45 s after each successful placement (exact + max writes of `SeekerCooldowns.writeCameraFloorExact`; one
vanilla cooldown for every camera stack; unlike the car the camera is an ordinary forced-cooldown slot
with a 45 s nominal). Each camera keeps a per-match label, the synced session focus names the viewed
camera, an untargeted camera open views the last-viewed usable camera (else the lowest label), and
while viewing, a fresh strafe-key press requests the previous or next camera by label as an atomic
switch (a held key cycles once and must be released after every session start or switch).
Final death, losing the round role altogether, and reset
end the session and clean up devices and state; a role change (2026-12-01) and a disconnect only end the session. A deployed car
starts at 100% battery and drains 1% every 10 ticks while driven and 1% every 60 ticks otherwise;
the drain runs on the server tick and the client only displays the synced value. At 0% the car shuts
down (`BATTERY_DEPLETED`) with the broken-car cooldown and no mark. Car cooldowns are exact + max
writes on the `seeker_car` item: 60 s at round start, 90 s (owner spec 2026-11-28, was 180 s) after a
break, a recall (physical or remote), or depletion, and 60 s after a Taotie return. The shop's second
entry, the car service (`seeker_car_service`, 50 coins, no stock limit, the car item as its icon), is a
consumable: its `onBuy` shortens the car cooldown running right now by 60 s (to zero when less is left)
through `SeekerCooldowns.shortenExact`, the one deliberate shortening write, and returns false, so
nothing is charged, when the car is not cooling down (a deny-only `ShopPurchase.BEFORE` explains the
refusal). The HUD and the console read the remaining time from the synced vanilla cooldown, so the
synced state layout is unchanged. Any other round participant may break a
device: the break gate `SeekerDamageRules.mayBreak` uses the role-agnostic
`SeekerTargeting.isRoundParticipant` (never the Seeker-only `isActiveParticipant`), with the owner
as SparkFactionAPI proxy target and Vendetta isolation. Break sources are bare hands and every
left-click melee (`AttackEntityCallback`, server reach and line-of-sight re-check), the Wathe
revolver and derringer, the SparkWitch double-barrel shotgun, the NoellesRoles Demon Hunter pistol,
the Control Expert Taser and Shock Device, the knife stab (every `KnifeItem.getKnifeTarget` caller),
the Angler Swordfish stab (`SWORDFISH`, its own payload and `SeekerDeviceHits.onSwordfishStab`),
the NoellesRoles throwing axe, the thrown Ninja shuriken, the Black Raven feather blade, the
Time Stealer Pocket Watch, the Murderous Witch Death Ray, the Wathe grenade (including the SparkTraits Bomb Maniac
grenade), the SparkStrength M67, the Abyss Listener Shriek Gun (`SHRIEK_GUN`, appended after the pre-existing
sources in `SeekerBreakSource` so earlier replay ids keep their values; a server ray through
`SeekerDeviceHits.onShriekGunFired`), the Potion Gunner (`POTION_SHELL`: the shell's in-flight sweep, its impact
blast, and the launcher backblast lane), and the USEC rifle (`USEC_RIFLE`, appended after `POTION_SHELL`: the server
bullet path through `SeekerDeviceHits.onUsecRifleFired`, called after the Magician puppet entry
`MagicianPuppetHits.onUsecRifleFired`; nearest wins by path distance, and an AP round reaches a device behind the
blocks it pierced), and the 狮身豪 "手"枪 fist (`SPHINX_HAO_FIST`, appended last after the Witch Maiden's
`CRIMSON_SKULL`, 2026-11-17: the server's rewound eye ray through the frozen `SeekerDeviceHits.onSphinxHaoFistFired`,
called once per shot after the crow and puppet steps; SparkStrength hooks its HEAD by name for the Partygoer and the
Bomber drone), and the Sniper's M1903A4 (`M1903A4`, appended last after `SPHINX_HAO_FIST`, PR #245: the same rewound
eye ray through the frozen `SeekerDeviceHits.onM1903A4Fired`, full 50-block range, also hooked by SparkStrength). A
client-picked gun hit (Wathe revolver and derringer, Demon Hunter pistol)
is accepted when the shooter's look ray meets the device box grown by its client targeting margin with
a clear line to a point of the device, else only through the 25° / 15-point-sample latency fallback
(`SeekerDamageRules.gunAimedAndVisible`); nothing breaks through walls. The SparkStrength Serial Killer pistols
break a device with that revolver rule (recorded as `REVOLVER`) through `SparkRoleApi.hitGunWorldTarget`. Rays and
projectiles are nearest-wins (a nearer device takes the hit, the player behind is not hit); blasts (Wathe grenade,
SparkStrength M67, Potion Gunner shell) break every device in a sphere that the shared blast cover reaches (Blast
cover under Runtime Invariants) and still kill players as before. An M67 breaks devices only when the round is ACTIVE
and its thrower holds a match role
(`item/m67/M67MatchBlastHits`, the `util/OffMatchUse` rule); SparkStrength's presentation-only M67s
(non-participants, or thrown during STARTING or STOPPING) break nothing. Sources with no hit or damage geometry never
break a device: the firecracker (sound only), the Bomber timed bomb (kills only its holder), and the
poison gas cloud (status effect). A breaker other than the owner is marked for the owner only (10 s,
newest replaces oldest) when the owner holds the tablet; recalls, depletion, and Taotie swallows
never mark. The same call (`SeekerMarkService.onDeviceBroken`, attributable sources only, so never a void
fall) also puts that breaker on the tablet's suspect list through `TabletStateService.markSuspect` (owner
spec 2026-11-28): it needs only a breaker other than the owner, not the owner's tablet, and a new
suspect is announced to the police channel by name with the kind of device
(`message.sparkdlc.seeker.suspect.car` / `.camera`). The Taotie path goes only through `compat/noellesroles/NoellesTaotieSeekerBridge` (pinned
NoellesRoles `b58fa5f`) and `role/civilian/seeker/taotie/`: the client predicts the Taotie's
swallow key on a car in its crosshair (`client/mixin/role/civilian/seeker/SeekerTaotieAbilityKeyMixin`) and sends
`seeker_car_swallow`, which the server re-validates; a swallow consumes the Taotie's swallow
cooldown, removes the car without a mark or the 90 s cooldown, and tells the owner without naming
the Taotie; the car returns (60 s cooldown) when that Taotie finally dies or loses the role, into its
original slot, else the first empty hotbar slot, else the shown second row (SparkFactionAPI
0.1.5.13+), else a main slot. The Seeker never renders in the `gui.sparkdlc.skills` panel.

Shared cameras (owner spec 2026-11-28: every player who can connect to the police channel can use the
monitors). Viewing a camera, and switching between cameras, is open to every living round participant who
belongs to the tablet's police network by identity and carries the tablet: `SeekerTargeting.canWatchCameras`
= `TabletChannelResolver.isPoliceNetworkMember` (police-network roles and Impostors; for a living holder the
same as `access(player).isMember(POLICE)`, read without that call's bookkeeping). Such a viewer sees every
camera of every owner who is on the police channel too (`SeekerTargeting.sharesCameras`; every Seeker is). Since
2026-12-01 a camera can be placed by any holder: an owner always watches their own cameras, and a camera of an owner
outside the channel is watched by nobody else (`mayViewCameraOf`). Everything else stays the owner's: the car (CAR
opens, moves, use, recall), placing, the breaker mark.
- Gate. `SeekerTargeting.sessionDenyReason(player, mode)` picks it: CAR keeps `commonDenyReason` (owner of
  record, no Impostor; no role since 2026-12-01). CAMERA uses `cameraViewDenyReason`, the same ordered gate with
  `mayViewCameras` (police membership, or a placed camera of one's own) as the entitlement, `isRoundParticipant`
  in place of the owner's participant rule, no Impostor denial (an Impostor may watch cameras, and still may not
  use devices), and `blocked` for a player who holds another remote body (Raven Form, a rift, a piloted drone, a
  possessed Wraith); the start payloads of those four are on the Seeker session deny-list,
  so the reverse order was already refused. Swallow, Fear, role-skill block, stun, kidnap, Last Stand, footing,
  busy, throttle, tablet and play area apply unchanged, at open and every tick.
- Where the session lives. In the viewer's own `sparkdlc:seeker_status`: the session fields
  (`SeekerState.openSession(mode, id, sharedCamera)` accepts a camera the state does not list) plus the
  server-only `SeekerSessionState`. Nothing of the camera owner's state is copied. The lock, the collision
  exemption, the payload guard, the streaming and the whole client view are therefore one code path for a
  Seeker and for any other viewer; the client mixins under `client/mixin/role/civilian/seeker` key on
  `SeekerRemoteViewClient.isActive()`, never on the role.
- Cleanup paths. The component tick cleans up a non-owner of record that holds owner state
  (`SeekerState.holdsOwnerState`: car, cameras, mark, a car owed by a Taotie) as before; one that holds only a
  session is a viewer, for whom only `SeekerRemoteSessionService.tick` runs. Its exit checks end the view:
  round not ACTIVE, police membership lost with no camera of one's own (`ROLE_CHANGED`), death, spectator, stun,
  kidnap, Fear, tablet gone (`CONSOLE_LOST`), body moved, focus gone or no longer viewable (`FOCUS_LOST`). Any
  `RoleAssigned`, a final death, reset, win, finalize and disconnect end a session through the lifecycle hooks.
- The camera. It still belongs to, and dies with, its owner (self-check, `discardAllFor`). The device service
  ends only the owner's own session; every other viewer of that camera ends on its next tick with `FOCUS_LOST`
  ("Signal lost"). Several players may view one camera at once; `VIEWING` is true while any player of the
  camera's world has a CAMERA session focused on it.
- The list. `SeekerSharedCameras.list(viewer)`: live cameras in the viewer's world that their owner of record
  still lists, the viewer's own first by label, then the other Seekers' by owner UUID and label; `find`
  validates one id, and an untargeted open walks that order after the last-viewed camera. It reaches clients
  in the per-viewer tablet snapshot (`sync_tablet_snapshot_v13`, `TabletSnapshot.CameraRow`: entity id, label,
  the owner's number among camera-owning Seekers, and the owner's name only when the police channel's
  identity rule reveals that member to this viewer; never a UUID) for holders of `TabletFeature.CAMERAS`
  (wire 4): a living police-network member while at least one camera stands in their world, so a round
  without cameras shows no extra tab and keeps its tab count. `TabletStateService.syncPoliceMembers` pushes it
  when a camera is placed or broken; the periodic sync covers every other change.
- Entry point. A device holder keeps the console (it opens for whoever has a car or camera of their own in play,
  `SeekerConsoleOpener.isLiveOperator`). Everybody else (and a device holder too, through the console's tablet button)
  uses the tablet's camera section (`TabletUiSession.Section.CAMERAS`, `client/tablet/screen/TabletCamerasPage`
  and `TabletCamerasPainter`): one card per camera, with whose camera it is when several Seekers own cameras,
  and a View button that sends the existing `seeker_remote_open` (CAMERA, explicit target), the request the
  A/D cycler sends. No C2S payload was added; the three rows of `config/payload-policy/actions.tsv` say who
  sends them now. The remote-view client closes the tablet when the session starts.
- Client. `SeekerClientState.viewableCameras()` merges the local Seeker's own cameras (owner-synced component,
  immediate, no hotbar tablet needed) with the snapshot's other rows; the cycler, the CCTV label (the owner
  appended when several Seekers own cameras) and the console's "View camera" availability use it, and
  `SeekerRemoteViewClient` resolves a CAMERA focus from the synced session focus alone, so a view never
  depends on the list.
- Looking around. Every viewer's picture is its own client viewpoint inside the cone, as the owner's always
  was; the head is the shared entity state and follows the latest look of anybody viewing. With several
  viewers `SeekerCameraLookSender` re-sends a quiet look only while the head was never seen at the last look
  it sent, so two idle viewers with different pictures do not turn the head back and forth.

Seeker remote streaming (unlimited range, owner decision 2026-10-04) is server-only and never moves
the body: `remote/SeekerRemoteStreaming#focusOf` names the device a live session shows (alive owner,
not a spectator, its own server camera, server bookkeeping matching the synced focus; "owner" is the
player whose session it is, so for a camera it may be a police-channel viewer watching another
Seeker's camera, while a car focus must be that player's own), and the three
`mixin/seeker/SeekerRemote*` mixins centre that owner's chunk view (`sendWatchPackets`), chunk batches
(`sendChunkBatches`) and entity tracking (`EntityTracker#updateTrackedStatus`: the focus is always
tracked, other entities are measured from it) on the device, chaining with SparkStrength's drone
mixins on the same calls. Player chunk tickets stay on the body's real section, so the body's chunks
stay loaded and ticking on the server. On `END_WORLD_TICK`, after every component tick, the service
refreshes an expiring `sparkdlc:seeker_remote` ticket (radius min(view, 8) + 2) around the focus
and calls `updatePosition` for the owner, then keeps re-evaluating for 40 ticks after the session
ends; a new or switched session streams at once from `SeekerRemoteSessionService#open`. While the
owner is the owner of record, every referenced device also holds an expiring
`sparkdlc:seeker_device` ticket (car radius 2, entity-ticking; camera radius 0, loaded only), so an
unsaved device never unloads under its owner; the game-start and finalize sweeps stop the refresh and
the tickets expire on their own (40-tick lifetime, never removed explicitly).

The owner's client follows that streaming without trusting entity or chunk presence.
`client/role/civilian/seeker/remote/SeekerRemoteViewClient` starts a session on the server's word and re-resolves the
focus by its synced id every tick (`SeekerRemoteViewRules#linkStep`): while the focus is missing (a
far open, an atomic switch to an untracked camera, a device re-tracked as a new instance) the session
stays locked, nothing is driven, looked at or cycled, and the CCTV overlay shows an opaque CONNECTING
panel (`hud.sparkdlc.seeker.view.connecting`) until the focus and its surrounding chunks are on the
client. A switch never ends the view; only `SeekerRules.ATTACH_TIMEOUT_TICKS` (100, shared with the
server's CAR attach deadline) without a focus gives up as "Signal lost" and sends close. A re-tracked
car of the same session keeps its move sequence (`SeekerCarClientDriver#retrack`), and the driven car
holds still until the chunks it stands on and could enter are loaded. The client view centres the
server's chunk view on the device, so the body's own chunks unload on the client:
`client/role/civilian/seeker/remote/SeekerBodyHold` with `client/mixin/role/civilian/seeker/SeekerBodyFreezeMixin`
(`ClientPlayerEntity#move` HEAD) freezes the body while its surroundings are missing from the
`ClientChunkManager` (`ClientWorld#isChunkLoaded` is always true in 1.21.1), during the session and
after it (capped at `SeekerRemoteViewRules.BODY_SETTLE_MAX_TICKS`, behind a RETURNING panel), so its
movement packets never report a fall. `client/mixin/role/civilian/seeker/SeekerRemoteTerrainGridMixin` centres the
vanilla terrain render grid on the viewed device; `client/SparkDlcClientMixinPlugin` skips it
when Sodium is loaded, because Sodium overwrites `WorldRenderer#setupTerrain` (an injection into an
overwritten method crashes even with `require = 0`) and already centres on the camera.

Angler state never enters that shared schema either. `sparkdlc:fisher_spirit` (`NEVER_COPY`,
never saved) holds only the Glimmerfish window; its sync packet is one VarInt: 0 inactive, 1 for
every observer while active, remaining ticks + 1 for the owner. Every client needs the flag
(two-sided collision exemption, hidden hands, instinct skip); the client countdown never clears it.
The window is 156 ticks, server-authoritative, restarted by another Glimmerfish, kept across role
changes, and ended on expiry, terminal death, reset, finalize, disconnect, or loss of participation.
`mixin/role/civilian/fisher/FisherDoorPassingMixin` empties the collision shape of Wathe `DoorPartBlock` and
vanilla `DoorBlock` doors (never trapdoors or gates) only for a glimmering player's entity context,
so client prediction and server validation agree; it skips the exemption inside the shared
`util/RaycastShapeScope`, so rays (sight, aiming, weapons) still see the door;
SparkFactionAPI's entity-collision exemption
reads the same flag on both sides (`noellesroles:no_collision` alone is one-sided). Glimmerfish
claims only the invisibility instance it created in an empty slot; any foreign merge gives up its
removal right. Expiry inside a door first tries to move the player to a validated safe spot (door
sides, lateral offsets, then the last safe position); if none validates it only logs and clears.
The rod, bait and edible fish are hidden in hand through `NoellesHiddenEquipmentRegistry`; the Key Fish and
Swordfish stay visible. Fishing is a Fabric `UseBlockCallback` in its own phase after the existing
interaction guards, for a main-hand rod on `wathe:drink_tray` only: the client answers SUCCESS (the
ordinary tray swing, identical to taking a drink), the server answers CONSUME on every handled
path, and before rolling reserves an empty hotbar slot (or the single-Bait slot this cast empties);
a no-room refusal only sets the 20-tick rod cooldown, never rolls or spends bait. Whoever holds the
rod may cast it (owner 2026-11-30; `FisherFishingService.fish` reads no role, only
`FisherParticipants.isLivingParticipant`, the rod cooldown, bait and the reserved slot), and the
catch goes to the caster. Catches go only
into the hotbar, tray contents and poison are never touched, and feedback and sounds are private. Fish use never calls vanilla food
completion, so Wathe's EAT and DRINK tasks never complete from a fish; fish use and the Glimmerfish
start share one living-participant check (`FisherParticipants`), and a Glimmerfish is consumed only
after its window really starts. The Key Fish opens a closed
locked cabin door or train door on Wathe's `DoorInteraction.EVENT`, never a jammed one, and is
consumed only after a real closed-to-open transition; locks and auto-close are unchanged. Pufferfish
are vanilla entities tagged and tracked by their caster (the rod's holder, an Angler or not): while
puffed they drain 0.1 sanity from any
living REAL-mood participant they touch (one shared two-second cooldown per player, SparkFactionAPI
veto for anyone but the caster, and no one but the caster while the caster is offline), carry an
empty loot table, and are discarded after ten seconds or
at lifecycle sweeps (the caster's death, reset, finalize, disconnect, and a `RoleAssigned` to any
role but the Angler). The Swordfish is an independent `Item` (never a `KnifeItem`, never the Wathe
knife payload, identity, tags, or cooldown): SPEAR charge, release after at least 11 held ticks
on the client (the server accepts 9 for packet timing), 3 blocks, its own `sparkdlc:swordfish_stab`
payload paired once with a five-tick server release bound to the exact main-hand stack. The server
validates the submitted target against its own block-clipped 3-block ray along the attacker's current
rotation (player boxes expanded by 0.25, device boxes by their targeting margin plus 0.25): a nearer
Seeker device intercepts, a different nearer player rejects the request. It also re-checks
participation, stun, Seeker session lock, Last Escape, and the SparkFactionAPI veto; an accepted hit
consumes the stack even when parried or protected; both effective factions are captured before the
non-forced `sparkdlc:swordfish_stab` kill, and only a confirmed terminal civilian-on-civilian
death (not Last Stand, not a fake death) also kills the attacker with `SHOT_INNOCENT` (an Impostor
attacker is exempt). The Angler never renders in the `gui.sparkdlc.skills` panel.
Fiend state never enters that shared schema either. `sparkdlc:fiend_moment` is a world component synced to
every player; its packet carries only a presence flag, the moment Fiend's UUID, remaining ticks and the remaining
Dash cooldown (the real value only to the moment Fiend, 0 to everyone else), never absolute server time or the match
id; clients count both down only for display, and it is never persisted. It also keeps a
server-only, never-synced spent ledger bound to the match id. A dormant Fiend (Fiend role, playing and alive, not
the moment Fiend, not spent) dies only to `wathe:fell_out_of_train`, `wathe:escaped`, `wathe:vanilla_death` and the
feign-death `sparkdlc:fiend_devoured` (below):
`mixin/role/neutral/fiend/GameFunctionsFiendImmunityMixin` is a cancellable HEAD guard on Wathe's 5-arg `killPlayer`
(priority 1090, so SparkFactionAPI's affect veto runs first, and the Bodyguard gear guard (Democracy Shield, vest) at 1100
and the Charon's pardon guard at 1200 run after it: owner 2026-11-20, a hit the immunity ignores spends no gear) that
ignores `force`, so the owner-approved piercing
kills (bell toll, time curse, portal crush) do not reach it either. Only a kill that guard cancelled pays a hit reaction, once
per attack: `wathe:gun_shot` (every gun; `FiendRules.classify` also counts the Demon Hunter and Savior pistols and,
since 2026-11-17, the 狮身豪 fist `sparkdlc:sphinx_hao_fist` as GUN) gives the Fiend +50 gold and Speed III 5 s
(deferred to the revival while it
feigns), and puts a 20 s item-cooldown
floor on every other participant within 8 blocks, queued at the hit and applied at END_SERVER_TICK through
SparkFactionAPI `ForcedCooldowns.raiseAll(player, CooldownKind.ITEM, …)` (exact, never shortened; role-skill counters
untouched; the registry's exemptions skip the Seeker car and NoellesRoles `timed_bomb`, whose cooldown is the Bomber
pass gate); a hand-held
stab, recognised only by `FiendStabScope` around Wathe's `KnifeStabPayload` receiver, +50 gold and 4 notes
(the immunity is one rule in both damage modes, `FiendImmunityService.answer`, `sparkdlc:dormant_fiend`, a barrier
among the immunities of `SparkDLC#registerProtections`; in body-health mode it answers every hit before it lands: the
hit does nothing, its attacker pays what a kill
costs, and the feign and the reaction fire once per blocked hit; a plain knife click, which settles outside that
receiver, counts as hand-held through `FiendStabScope.isKnifeClick`);
`wathe:bat_hit` and `sparkdlc:ceremonial_blade` +100 gold. A bomb the Fiend passed that kills its direct
recipient pays +50 only while the Fiend is still dormant (server-only `FiendBombLedger`). The Taotie cannot
swallow a dormant Fiend (SparkWitch guard on NoellesRoles `TaotiePlayerComponent.swallowPlayer`; SparkFactionAPI's
Taotie packet guard is live but runs only affect policies), and a dormant Fiend is never a Serial Killer target
(`SerialKillerPlayerComponentFiendTargetMixin` filters `getEligibleTargets` and `isTargetValid`; the Bodyguard
copies that target). A dormant Fiend counts as not alive in every last-one-standing count: `WitchWinConditions`
and Murderous Witch `checkWin` skip it directly, and NoellesRoles'
Jester-moment and Corrupt Cop loops (`lambda$registerEvents$14` alive-check ordinals 6 and 9),
`countAliveAndNotSwallowed` and Taotie `hasSwallowedEveryone` reach `FiendWinExclusion` through additive
`@WrapOperation`s pinned to b58fa5f. The Lone Dancer's curtain call (`DualFacedDancer.tryFinish`, PR #45) goes further:
it never waits for a Fiend at all, by the raw role, dormant, in its Moment or spent, so feigning everyone else finishes
it and the Fiend is left alive (`LoneDancerGameTest.fiendNeverHoldsUpTheSoloFinish`). The Fiend Moment is a 200-gold, stock-1 shop entry whose all-or-nothing
`onBuy` starts it (crowbar and Speed II for 2400 ticks, no shield; owner tuning 2026-10-04); the crowbar carries the
`sparkdlc:fiend_moment_crowbar` custom-data marker and every marked stack is taken back when the moment ends
without a win, and a disconnect (`wathe:escaped`) ends it as "ended", not "slain". `FiendWinService` runs in
phase `sparkdlc:fiend_moment_win`, ordered before `Event.DEFAULT_PHASE` on `CheckWinCondition`: no moment →
abstain; the moment Fiend offline, dead, swallowed, re-roled or the match changed → end the moment (a swallow
also marks it spent) and abstain; complete → `neutralWin`; otherwise `block()`, so every other win, `TIME`
included, waits. The moment Fiend's crowbar cooldown is written as exactly 5 s after a door pry or vent-hatch use,
without a second redirect. During the moment only, the moment Fiend has Dash on the shared NoellesRoles ability key
(owner decision 2026-10-04): the empty C2S `sparkdlc:use_fiend_dash` (`net/UseFiendDashC2SPayload`, registered on
both sides by `FiendNetworking` from `FiendFeatureService`) reaches `FiendDashService`, which re-checks against server
state, in `FiendDashRules.verdict` order, the role-gated moment Fiend, an ACTIVE round, a running moment (active and
not complete), playing and alive, not swallowed, not stunned, not SparkTraits role-skill blocked
(`SparkTraitsApi.isRoleSkillBlocked`; absent or failing SparkTraits means no block) and ready, with Grand
Witch Fear last (refused with the Fear skill message); every refusal costs nothing. A use grants Speed IV for 10 s
(`FiendMomentEffects.grantDash`; vanilla upgrades the moment's Speed II instance in place, so it falls back to
Speed II, and the moment end removes the owned instance at either level) and moves the absolute Dash ready tick to
30 s after the use. The ready tick lives in `sparkdlc:fiend_moment`: ready at the moment start and cleared with the
moment, so the cooldown dies with it. The id sits on the Control Expert stun, Seeker session, Riftwalker session and
Grand Witch Fear deny-lists, and forced cooldowns reach Dash only through the `sparkdlc:fiend_dash` store. The
client outline is a cancellable HEAD on `WatheClient.getInstinctHighlight`
(`remap = false`, priority 500; lower-priority HEADs run first, so it precedes SparkTraits, Wraith and Black
Raven): while a moment is active the moment Fiend sees every other playing, living, non-spectator player and every
other viewer sees the moment Fiend, both in `FiendRules.COLOR`; other pairs fall through. The Grand Witch
Obscure/Fear `@WrapMethod` veto (`WatheClientFearInstinctMixin`) exempts those moment pairs, like the Final Moment
(owner decision, 2026-09-30); its swallow veto still applies. The countdown HUD is a
`HudRenderCallback` line for every player, never the action bar. The Dash HUD is a role-owned bottom-right line
shown only to the moment Fiend (`client/role/neutral/fiend/FiendDashHud`, drawn from `FiendClient`'s HUD callback), and
`SparkDLCClient`'s ability-key dispatch sends the request through `client/role/neutral/fiend/FiendDashClient`.
The Fiend is absent from `isRegisteredSkillRole` and `WitchSkillRegistry` and never renders in the
`gui.sparkdlc.skills` panel.
Feign death (owner request 2026-10-16): a dormant Fiend fakes death for 5 s (`FiendRules.FEIGN_TICKS`) once 60 s
(`FEIGN_INTERVAL_TICKS`) have passed since its cycle was scheduled on the first ACTIVE tick of the match or since its
last revival, and every kill the dormant immunity cancels (any reason: lethal force, owner answer) starts one at once
that lasts 20 s (`LETHAL_FEIGN_TICKS`); `FiendImmunityService` calls `FiendFeignService.onBlockedKill` before the hit
reaction, and a Fiend already feigning or busy is left alone. A feign starts only for a dormant Fiend in an ACTIVE
round that stands in the world (not spectator or creative) and is not Taotie-swallowed (a safety net: D4 still keeps
the Taotie off a dormant Fiend), inside a Rift Gate or Kidnapper-controlled; a busy Fiend's periodic feign waits, and
so does a falling one (`FiendFeignRules.isFalling`, fall distance over 2), so a Fiend pushed off the train is never
frozen mid-air. A lethal hit that also launched the Fiend (velocity set that tick, `FiendFeignRules.isLaunched`;
Mighty Force knocks back, then kills) lets the push play out: its 20 s feign starts once the Fiend lands
(`launchSettled`, at most 3 s), so a push off the train still kills it. While it feigns,
`FirePokerFallAttributionService.resolveFallKill` leaves the push credit untouched for its real fall.
`FiendFeignService` (registered once from `FiendFeatureService`, driven at `END_SERVER_TICK`) spawns a Wathe
`PlayerBodyEntity` at the anchor: exactly where the Fiend stands (the Jester placement, so the spectating Fiend, which
vanilla moves onto its camera entity, is never carried through a wall), or on the floor right below it when it is
mid-air (floor within 3 blocks), with the Fiend as owner and a Civilian cover role (the Wraith body-role seam plus
SparkStrength's Coroner snapshot through `CoronerService.recordBodyRole`, Magician decoy precedent:
a real dormant Fiend leaves no corpse, so its live role would name the living Fiend), showing a random reason from
`FiendFeignRules.PERIODIC_REASONS` (Wathe knife, gun, poison, bat; owner pick) or the blocked kill's own reason, and
marks it in the server-only `FiendFakeBodies` (body entity UUIDs, never synced, cleared at round boundaries). The
Fiend then follows the SparkTraits Depression / NoellesRoles Jester pattern: spectator mode with its camera on the
corpse (on itself, pinned to the anchor every tick, once the corpse is gone or moved off the anchor), never marked
dead in Wathe (no invulnerable flag: a spectator already is) (a `wathe:fell_out_of_train` kill is blocked too while it
feigns, `FiendFeignRules.shieldsWhileFeigning`), so it stays dormant, immune and outside every last-one-standing count
while vanilla hides it from every living client. It cannot act, buy (`FiendMomentService.tryStart` refuses it), speak
(`SparkDlcVoiceChatPlugin` cancels its microphone and it never joins the dead players' group), spectator-teleport
(`mixin/role/neutral/fiend/ServerPlayNetworkHandlerFiendFeignMixin` drops the request after `forceMainThread`, like the Rift Gate
guard) or possess another entity's camera (`mixin/role/neutral/fiend/ServerPlayerEntityFiendFeignMixin` cancels `attack` and
refuses every camera but its corpse and itself), and a NoellesRoles Swapper request naming it is dropped at HEAD
before the Swapper's cooldown (`mixin/role/neutral/fiend/NoellesSwapperFiendFeignMixin`). At the end it revives at its anchor in
its saved game mode, the corpse is discarded, a deferred gun Speed III is applied, and the next periodic feign is due
60 s later. Hits during a feign never extend or restart it (an attacker's blocked hit still pays its reward). The
NoellesRoles Vulture may eat the fake corpse like any body (it counts toward the Vulture win):
`mixin/role/neutral/fiend/NoellesVultureFiendFakeBodyMixin` injects after the eat receiver's single `recordSkillUse` (`require =
1`) and hands the eaten body to `FiendFeignService.onBodyDevoured`, which kills a Fiend feigning on that corpse with
`sparkdlc:fiend_devoured` (`force = true`, no body, registered SparkTraits-terminal at server start; Prophet group
SUPERNATURAL); if another guard refuses that death the Fiend simply revives. Any other corpse removal (body bag) never
kills: the Fiend still revives on time. A corpse that could not be discarded (its chunk unloaded) keeps its fake mark
and is discarded at the end of the tick if it ever loads again (`ServerEntityEvents.ENTITY_LOAD`). The Prophet's Death
Sense and Necrology skip the fake corpse silently, `KidnapperFalseBodyPolicy` refuses to drag it, and Wraith
conversion never takes it for a real body. A real death, round reset or disconnect mid-feign restores the camera,
drops the corpse and the cycle (a disconnect revives first so no living player is saved in spectator mode); feigning
ends for good once the Fiend Moment starts. The `sparkdlc:fiend_feign` component (`NEVER_COPY`, appended last in the
CCA list, never saved) syncs only to its owner and carries a shown flag, a feigning flag and the remaining ticks;
`client/role/neutral/fiend/FiendFeignHud` draws that owner's bottom-right countdown line (next feign or revival) from
`FiendClient`'s HUD callback.
The Insider (`sparkdlc:insider`) has no component; every rule reads synced roles. It is registered under Team
Jiahao (`SparkDlcFactions.JIAHAO`, native Wathe constant JIAHAO, no explicit `nativeWatheFaction` bucket), and
`SparkDlcRoleRegistry.bindCorruptCopToTeamJiahao` binds `noellesroles:corrupt_cop` there with SparkFactionAPI
`bindRoleFaction` during common init on both sides, right after the factions register (owner D2: every round). Wathe never draws it
(`appearanceCondition(context -> false)`), and since 2026-11-16 no Wathe pass draws the Corrupt Cop either: both come
only from the Team Jiahao third-faction lineup (see "Third-faction draw"; the old `InsiderAssignmentService`,
`InsiderPairingRules` and the 4+ killers rule `InsiderRules.MIN_KILLERS` are gone). A forced Insider is never demoted
or re-paired.
At `ON_FINISH_INITIALIZE` each living Insider receives one NoellesRoles neutral master key (`offerOrDrop`, so a
full inventory drops it at its feet), never removed; SparkWitch's own `DoorInteraction` listener lets an Insider
holding it open train doors and key-locked doors (ALLOW, then a 200-tick key cooldown; DENY while cooling;
blasted, jammed and open doors PASS), so SparkStrength is not required. It never conflicts with NoellesRoles' or
SparkStrength's key listeners: for an Insider each of them answers PASS or the same ALLOW/DENY. The Corrupt Cop gets
the same doors only with SparkStrength: NoellesRoles alone opens only key-locked room doors for it, and its train
doors come from SparkStrength's any-neutral key rule. A `ShouldPunishGunShooter`
listener cancels the innocent-shot revolver punishment for an Insider, as NoellesRoles does for the Corrupt Cop.
SparkWitch owns all Insider money: 0 at `RoleAssigned`, +50 per task while ACTIVE and alive, never an Impostor
skip. Its `CanSeeMoney` answers ALLOW for a living Insider and DENY for a dead one (with no answer, Wathe's
`canAccessShop` fallback would keep the counter, because the shop is built from the role alone), with no
running-state gate, because SparkTraits rolls traits while STARTING and offers Task Master to this FAKE-mood role only
through that answer. The shop is rebuilt on both sides, gated on the exact role only: capture `sparkdlc:*`,
clear, revolver 150 and crowbar 50, each stock 1, then restore. The tablet is not sold: the Insider is in SFA
`PoliceRoles`, so SparkStrength issues it a free tablet at round start on the police channel. That also makes it a
SparkStrength police elector for meetings and votes (`TabletChannelResolver.isPoliceElector`).
Team Jiahao (every Corrupt Cop, every Insider and, since 2026-11-17, every 狮身豪, and since PR #245 every Sniper, by
current role) applies only in a round that has a SparkWitch team member other than the Corrupt Cop, an Insider, a 狮身豪
or a Sniper (`JiahaoTeamWinRules.Kind.partner()`: any role-map entry of such a kind, online or not, dead or alive; the
Sniper counts here although `InsiderParticipation.isPartnerRole` stays Insider or 狮身豪); without one, all three wraps below
return NoellesRoles' own value, so several forced Corrupt Cops behave exactly as in NoellesRoles (same single
winner); only the end title changed (owner D7, 2026-11-04, overturning that part of C13): a lone Corrupt Cop win also
reads "嘉豪胜利！", over NoellesRoles' own Corrupt Cop subtitle. With a partner it wins inside NoellesRoles' Corrupt Cop win branch, so NoellesRoles' win order stays Vulture > Survival Master > Pathogen > Jester > Taotie > Team Jiahao >
Shadow Jester. `mixin/role/jiahao/insider/NoellesRolesJiahaoTeamWinMixin` wraps three calls in `lambda$registerEvents$14`
(pinned NoellesRoles `b58fa5f`, ordinals fixed by `JiahaoTeamWinContractTest`): `getAllWithRole` ordinal 6 so the
living-cop lookup sees the whole team and any living member blocks killer and passenger wins;
`isPlayerPlayingAndAlive` ordinal 9 so the living team counts once; and the single-argument `neutralWin`
ordinal 5 so every online member co-wins, dead or alive, with the first living partner, else the first online partner, as primary (a `WinResult` can only name online
players; an Insider before a 狮身豪 on ties, the `JiahaoTeamWinRules.Kind` order CORRUPT_COP < INSIDER < SPHINX_HAO).
Decisions live in `JiahaoTeamWinRules`, world reads in `JiahaoTeamWinSeam`; the Corrupt Cop Moment count stays
NoellesRoles' own. Wathe titles a neutral win by the first winning round-end row in role-map order, so
`mixin/role/jiahao/insider/GameRoundEndComponentJiahaoTitleMixin`, just before the explicit-winner sync, handles a Team
Jiahao win (a winning team row in a round with a partner): it marks every other team row as a winner, offline
`LEFT` / `LEFT_DEAD` rows included, then moves a row of the lead partner's kind first (`JiahaoTeamWinRules.leadPartner`:
the primary's kind; with every partner offline, an Insider if the round has one, else 狮身豪, else a Sniper; the row
the win named, else any; the other partner kinds, in `Kind` order, only when none exists), so a round with Insiders
only still leads with an Insider row. The end
screen reads "嘉豪胜利！" over "整列列车的人都被嘉豪们豪完了", and Wathe's `didWin` and `GameRecordManager.endMatch`
read the same rows. Every other win keeps Wathe's rows. Team Jiahao has its own faction color,
`InsiderRules.TEAM_JIAHAO_COLOR` (tuhao gold `0xFFC125`), apart from the Insider's mint and the Corrupt Cop's navy:
`client/mixin/role/jiahao/insider/RoundTextRendererJiahaoTitleMixin` (`@ModifyExpressionValue` on the neutral title's
`RoleAnnouncementTexts.getForRole(Identifier)` lookup in `RoundTextRenderer.renderHud`) swaps the role text of a
title led by any Team Jiahao row, Insider, 狮身豪 or Corrupt Cop (`JiahaoWinTitleClient.isTeamJiahaoTitle`, D7, by
`JiahaoTeamWinRules.Kind.of`), for an
unregistered twin built with the Insider id in that gold, so the title key stays `announcement.win.insider` and the
Insider's own role announcement stays mint; Wathe reads the subtitle from the leading row's own id
(`game.win.insider`, `game.win.sphinx_hao` (the same team line), or NoellesRoles' `game.win.corrupt_cop` for a lone
Corrupt Cop win). SparkFactionAPI's
`@Redirect` on the `winText` read that follows still wins for a custom faction win.
Insider presentation is client-only. One `GetInstinctHighlight` listener answers `always` only while its condition
holds. At priority 65 (below SparkStrength's tablet suspect mark at 80, which keeps its color; SparkStrength no
longer outlines police-network members), a living Insider holding instinct sees every other living, visible player in
`0x00FFD0`; the Corrupt Cop is answered at 93 in `0x193264`, so the partner stays navy even under a tablet suspect
mark. At priority 93 (above SparkStrength's Corrupt Cop x-ray at 90, below the Seeker mark 95, `skip()` 100 and
suppression 102), a living Corrupt Cop sees the living, visible Insider in `0x00FFD0` while holding instinct or
during its Moment vision window. A living 狮身豪 gets the Insider's own view (`InsiderHighlightRules.Viewer.SPHINX_HAO`,
2026-11-17): the Corrupt Cop navy at 93, a partner in its own colour, everyone else in its coral `0xFF7F50` at 65; the
Corrupt Cop sees a 狮身豪 like the Insider but in coral. Wherever the mint stands for a partner, a 狮身豪 is coral, so
rounds without one answer as before. Targets hidden by SparkTraits' `isInstinctHidden` get no Insider answer.
Killers, SparkTraits Impostors included, get no Insider answer and no cohort line (owner 2026-10-05, replacing the
D3 Impostor disguise): Wathe's default paints the Insider green like any passenger, with no "杀手同伙".
`InsiderCohortRoleNameMixin` draws the `game.tip.sparkdlc.jiahao_cohort` label in the Team Jiahao gold between a
partner (Insider or 狮身豪) and any Team Jiahao member, both ways, with the witch cohort trigger (`InsiderCohortRules`;
Corrupt Cop to Corrupt Cop still draws none). Every partner shares killer-style instinct light through
`WitchInstinctClientHooks` (`usesKillerStyleInstinctLight`). Neither partner renders in the `gui.sparkdlc.skills`
panel.

Blind state never enters that shared schema either. `sparkdlc:blind` (`NEVER_COPY`, never saved)
holds the cane and Attune windows as absolute server world ticks plus a server-only match id and the
server-only match of the last ComTac purchase; its owner-only sync packet is four VarInts of remaining ticks (cane cooldown, cane active, Attune
cooldown, Attune active), never absolute ticks, and the client rebuilds them against its own world
time. Every Blind gate reads Wathe's real role (`getRole`), never the Black Raven acting overlay;
the Blind is on the Black Raven `DENYLIST`, is not police, and is not in
`isRegisteredSkillRole` or `WitchSkillRegistry`. `sparkdlc:blind_pulse` goes only to a
living Blind and carries a position, radius, duration, kind, an optional emitter entity id and an
optional list of entity ids, never a UUID, name or role. `sparkdlc:use_blind_attune` is empty and
sits on the Control Expert stun, Seeker session and Grand Witch Fear deny-lists. The black screen
never uses vanilla Blindness, and Wathe's blackout Blindness skips a living, real Blind (C7: a
`BlackoutEffect.BEFORE` cancel that leaves every other player to the other listeners).
The Blind never renders in the `gui.sparkdlc.skills` panel.

Blind perception is server-side and read-only. `mixin/role/civilian/blind/ServerWorldBlindPerceptionMixin`
observes `ServerWorld#playSound`, `#playSoundFromEntity` and `#createExplosion` through
non-cancellable HEAD injects that never change the call; private sounds (`playSoundToPlayer`, raw
sound packets, `syncWorldEvent`) are never perceived, so a sound a Blind must perceive has to go
through one of those three public calls. `BlindSoundRules` drops the AMBIENT, MUSIC and RECORDS
categories, every `*:ambient.*` id and `minecraft:intentionally_empty`; explosions skip these
filters. Objects light the environment only (an OBJECT pulse, never a player): Wathe's
`block.door.toggle` (always actorless, auto-close included), anything played from or exploded by a
non-player entity, and the Wathe light and no-power button toggles when no actor is named, which
are dropped instead while a Wathe blackout runs (its flicker is the same call).
`BlindSoundAttribution` credits any other sound to the named actor within 8 blocks, else to a player
source entity, else to the nearest playing, living player whose hitbox contains the sound or lies
within 0.3 blocks of it (an eye-level gunshot, a stab at the victim), else to an object (so
firecracker decoys and Seeker devices are objects). An active Wraith or a player swallowed by the
NoellesRoles Taotie is silent: its own sounds (named actor or source) are dropped, but it never wins
the hitbox search and never drops a sound merely near it; invisible players are perceived.
`BlindPulseFanout` sends one pulse (4-block reveal) to every living, playing, real, unswallowed
Blind in the same world within that Blind's range (10 blocks, x3 with a worn ComTac, x5 during Attune: 30/50/150)
times the source's range factor: SOUND or VOICE with the emitter's
entity id for another player, SELF for the Blind's own sounds, OBJECT otherwise. The range factor is x0.5 for a whisper
and, per sound id (`BlindSoundRules.SOUND_RANGE_FACTORS`, never the volume), x2 for the USEC shot
`sparkdlc:item.usec_rifle.shoot` (20/60/100/300) and x0.5 for `sparkdlc:item.usec_rifle.shoot_suppressed`
(5/15/25/75); every other sound, the Wathe revolver included, is x1. The sound id is read before the range pre-check,
which culls past 300 blocks. Each Blind
throttles each sound emitter to one pulse per 10 ticks; the one-shot sounds (the Wathe revolver,
grenade and door, both USEC rifle shots and the USEC bolt (`sparkdlc:item.usec_rifle.bolt`, played inside the
10-tick window after the shot), the SparkStrength M67, the NoellesRoles bomb, the generic explosion, the Mini Wither
burst (`sparkdlc:mini_wither.burst`), every vanilla
door, trapdoor and fence-gate open or close, and every `createExplosion`) bypass that throttle.
Voice needs the optional Simple Voice Chat (compile-only, never a dependency):
`voice/BlindVoicePerceptionListener` handles `MicrophonePacketEvent` at `Integer.MIN_VALUE`, after
SparkWitch's Wraith and Kidnapper speaker mute at `Integer.MAX_VALUE`, skips cancelled and empty
packets, and on the voice thread only records the speaker's UUID and whisper flag into
`BlindVoiceInbox`; the `END_SERVER_TICK` drain sends at most one VOICE pulse per speaker every 10
ticks, at half range for a whisper. Only proximity voice counts (no group, or an OPEN group), only
the speaker's own microphone frames count (a relayed copy never pulses at the relay point), a Blind
who cannot hear voice (NoellesRoles silenced, or Wathe psycho mode, which SparkTraits' Depression
psycho uses and mutes for its listener) gets none, and without Simple Voice Chat there are no voice
pulses.

Blind presentation is client-only. `BlindView.isActive` holds on a confirmed SparkWitch server while
a round runs for a real Blind (`getRole`) who is playing and alive in Wathe's sense (not marked
dead) or swallowed; the camera is not part of it, so a SparkTraits Last Stand or Depression fake
death keeps the view and every gate on (black) and only a real Wathe death ends it. Every gate
asks it per call; inside one world render pass the answer is memoized by `client/render/LocalViewerSnapshot`. `client/role/civilian/blind/render/BlindEchoView` is a private
`PostEffectProcessor` (`sparkdlc:shaders/post/blind_echo.json`, programs
`sparkdlc_blind_silmask`, `sparkdlc_blind_blur` and `sparkdlc_blind_echo`): the perceived bodies are picked at
`WorldRenderEvents.START`, the frame (projection, view rotation, camera) is recorded at
`WorldRenderEvents.BEFORE_DEBUG_RENDER`, and the world depth is
copied later, at the head of `ParticleManager#renderParticles` (`BlindDepthCaptureMixin`, method head rather than the
call site so a redirect of that call cannot break it): vanilla calls it once per graphics branch after the full entity
flush and translucent terrain, so glass and Wathe's translucent hull and privacy panels are walls and particles never
enter the line art. In Fabulous! the copy comes from the translucent target (seeded with main's depth), otherwise from
main; the framebuffer binding is restored for the particle draw, and only that copy marks the frame captured. A frame
whose particle draw never ran (a mod cancelling it) gets the same copy at `WorldRenderEvents.LAST` instead, particles
included, so it is not black for good; a frame with neither copy stays black. Water and other translucent terrain are
surfaces in the copy too (fluids never hide a body's line of sight), as are debug lines drawn by the debug renderer
(F3+G, F3+B). Wathe's small and train doors (`SmallDoorBlockEntityRenderer`, cutout, glass windows of alpha 0)
are drawn once more into vanilla's depth-only water-mask layer while the view is active (`BlindDoorDepthMixin`, TAIL,
pinned in `watheClientMixinContracts`), so a closed glass door is solid; other players' frames are unchanged. Cutout
glass (vanilla glass, Wathe `golden_glass_panel` and `culling_glass`) still has no depth in its clear texels. Body lines
of sight use camera shapes like vanilla's VISUAL raycast, except that a translucent-layer block with an empty camera
shape (the Wathe glass panels, stained glass) uses its collision shape, so translucent glass hides a body for the ripple
and blur too while cutout glass does not. The echo pass draws its edges
from `min(world depth, blind_sil depth)` while any body is perceived (`sceneDepth`), so a perceived body in plain view
always has line art even when a client mod keeps it out of the captured world: Iris, installed with its shader pack
off, defers every entity draw to its `translucent` profiler step, which made bodies visible only through walls
(playtest 2026-10-18). The silhouette mask still compares against the world depth alone. Iris only makes
`Immediate#draw(RenderLayer)` and `drawCurrentLayer` no-ops; its full `draw()` is a real flush, and vanilla's full
entity flush runs with main bound before the Fabulous! translucent seed and before the Fast/Fancy particle draw, so
Iris-batched corpses, items and the door depth reach the copy in every graphics mode (checked against Iris 1.8.8,
2026-10-19). Under Fabulous! only the few draws on the item-entity target (translucent-block items such as stained
glass, ice or slime, and line layers) stay out of the copy. `BlindSilhouettePass` draws the perceived players into a
private silhouette target on the entity render protocol (`client/render/entity/`, 2026-10-25): `BlindEchoView.beginFrame`
picks the bodies at `WorldRenderEvents.START` and opens an `EntityModelCapture` recorder, so a body the world pass draws
keeps exactly that geometry (re-rendering it under EMF and Fresh Animations made the silhouette twitch and double up
against the line art, playtest 2026-10-25); at the early capture only a body the world pass culled is drawn again,
through `EntityRedraw`, its features and labels stripped by `BlindEchoSilhouetteMixin`. The frame's white vertex
consumer drops every write once the frame ends, because PatPat 1.3 keeps the provider and draws through it at the next
frame's `AFTER_ENTITIES`. `client/mixin/role/civilian/blind/BlindGameRendererMixin` runs the pass after
`GameRenderer#render`'s `Framebuffer#beginWrite(Z)` with `shift = AFTER`, so it draws over the
Seeker and Black Raven filters injected at the same call, and the HUD is drawn on top. Outlines other mods draw at
`WorldRenderEvents.LAST` are consumed by the echo pass; other features register them through `BlindSeeThroughOutlines.add`
instead, and right after a successful echo pass (never the black fallback) `BlindSeeThroughOutlines.render` draws
them with the frame's captured projection, view rotation and camera, see-through (depth test off), fog-free, line
width 3.5, in the source's colours, restoring every RenderSystem matrix and state it changes before the HUD. The
echo pass draws two kinds of depth-edge line (owner 2026-12-02: the Blind sees the map's line art at any distance within
the render distance, so new players learn the map). Map lines come from a map-only depth, `blind_map`, captured by
`BlindEchoView.captureMap` at `WorldRenderEvents.BEFORE_ENTITIES` (main's depth then holds the solid, cutout-mipped and
cutout terrain and no entity) plus every block entity within the render distance and the frustum, drawn position-only
by the shared `client/render/BlockEntityDepthPass` (also used by the blackout line vision; the dispatcher still applies
each renderer's own render distance, vanilla 64 blocks); they show at `MAP_BRIGHTNESS` 0.5 everywhere, lifted towards
full white (`mix(MAP_BRIGHTNESS, 1.0, reveal)`) inside a live pulse's sphere and around a perceived body, with the old
distance thresholds and the 30-150 block fade. No entity is ever in that depth, so a corpse only grazed by a sound adds
no line outside the sphere and the terrain behind it stays continuous. Where the full world depth is nearer than the map
(`COVER_SLACK` 0.05 blocks: a revealed entity, a perceived body or translucent terrain), the map line behind fades out as
that point is revealed (`smoothstep(0, 0.5, reveal)`), so a lit corpse hides the floor under it. Echo lines keep the old
path: the full depth's edges times the reveal, computed only where the reveal is above 0.003, so revealed things fade
with the sound as before. Translucent terrain (glass, Wathe's hull and privacy panels) is not in the map depth: outside
an echo the map lines show the blocks behind it and the glass itself has no line; inside an echo it is a wall as before.
No line of either kind (nor the wave front) is drawn outside Wathe's play area (`MapVariablesWorldComponent#getPlayArea`,
widened by `BlindEchoUniforms.LINE_AREA_MARGIN` 1 block, uploaded camera-relative as `LineAreaMin` / `LineAreaMax` /
`LineAreaOn`; no play area draws everywhere): owner 2026-12-07, after the map lines showed the whole passing scenery
through the train's windows; he chose this over making glass a wall, so glass stays see-through inside the area.
A frame whose map capture did not run (a mod skipping `BEFORE_ENTITIES`) copies the full depth into `blind_map` at the
late depth copy instead. The per-entity veto stays as a safeguard: the `WorldRenderer#renderEntity` veto keeps every
non-player entity out of the world pass unless this frame's echo reveals it
(`render/BlindEchoReveal`, filled at `WorldRenderEvents.START` from the same pulses the shader gets, newest 16, and the
perceived body centres; an entity's visibility box must come within `PLAYER_REVEAL_RADIUS` 1.3 of a body or where the
shader's `pulseReveal` formula is above 0.003), so corpses, dropped items, notes, Seeker devices, Partygoers and other
entities never reach even the full depth unless a sound reveals them. Static map decoration is drawn like the
blocks in the world pass: `AbstractDecorationEntity` (paintings, item frames, leash knots) and `DisplayEntity` (block,
item and text displays); neither Wathe, NoellesRoles nor this mod spawns them in a round, and Wathe's seat entity draws
nothing. They are entities, so they reach only the full depth and show inside echoes, not among the map lines. Block
entities (Wathe doors, plates, beds) are blocks and always drawn. Wave fronts (`WAVE_BRIGHTNESS` 0.12,
`WAVE_SHARPNESS` 12) and body ripples (`RIPPLE_BRIGHTNESS` 0.4) are dim decoration under the depth-edge lines
(playtest 2026-10-18). The view
fails closed to black, never to the plain world: an Iris shader pack in use (reflective check; an
error counts as in use) paints black and shows `hud.sparkdlc.blind.view_unavailable` (turn shader
packs off); a load or render failure, or 20 consecutive missed depth captures, with no shader pack
paints black and shows `hud.sparkdlc.blind.view_failed` instead, never the shader-pack hint. A
failed pipeline is rebuilt after 2, 4, 8, 16, then every 30 s (`BlindEchoMode.retryDelaySeconds`;
reconnect and resource reload still reset it), and the first failure logs the stack with the GPU
renderer, vendor and OpenGL version. A swallowed, off-camera or fake-death spectator Blind sees black
with no line art. While the view is active,
`BlindTerrainFogMixin` lifts the terrain fog end to the render distance right before
`WorldRenderer#setupTerrain`, so Sodium's fog occlusion never culls sections, entities or block
entities out of the captured depth (Blindness, Darkness, Wathe train fog), and the map's line art reaches the render
distance. The `BlindGate*` vetoes:
`WorldRenderer#renderEntity` (priority 2000) skips every other player who is unperceived or a
spectator, a fishing bobber or Ninja hook whose owner is so hidden (its line is drawn to the owner's hand), and every
other non-player entity the echo does not reveal (above; map decoration excepted);
`LivingEntityRenderer` (priority 2000) skips features and name labels on every other player and
forces a perceived one visible unless it is a spectator or an active Wraith, and for that forced
player calls `getRenderLayer` (opaque layer) and the model's `render` (full alpha) directly, so
inner wraps there (today SparkTraits' Chameleon fade) do not apply to it;
`ArmorFeatureRenderer#renderArmor` is HEAD-cancelled for armor drawn outside the feature loop;
`PlayerEntityRenderer#getArmPose` (priority 2000, `EMPTY` for other players) and
`BipedEntityModel#positionRightArm` / `#positionLeftArm` (priority 2000, vanilla `EMPTY` branch
only, removing Wathe's gun hold) keep weapon stances out of the line art. Under Entity Model Features
other players keep EMF's vanilla model while the view is active (`BlindClientGateWiring` registers
`BlindClientGates::suppressesFeatures` with `client/render/entity/EmfVanillaModel`), because Fresh
Animations' player add-on raises an item holder's arm from the real hand stack, about 17° standing and
34° sneaking, with half the walk swing, whatever the arm pose (harness, 2026-10-25);
`MinecraftClient#hasOutline` (priority 2000) answers false, so no instinct, glow or role outline
reaches the Blind; `GameRenderer#renderHand` and `#shouldRenderBlockOutline` (priority 2000) hide
the hand and the block outline; `DebugHud#shouldShowDebugHud` (priority 2000) answers false (F3
blocked); `InGameHud#renderCrosshair` (priority 2100, above Wathe's 1000 and the Seeker's 1100)
draws the same plain reticle on the vanilla path; and the `@WrapMethod`s on Wathe's
`RoleNameRenderer.renderHud` (priority 2100, so it encloses every other injection there, the Wraith
name-tag and cohort-label seams included) and `CrosshairRenderer.renderCrosshair` (priority 2100,
Wathe's plain 3x3 reticle only, so no target pip, name, corpse info or note text) are pinned in
`watheClientMixinContracts`. Non-player entities (corpses, dropped items, Seeker devices) are
environment: they render where the echo reveals them, as above, except a hidden player's fishing bobber and Magician
puppets, which stay hidden like a never-perceived player. A body another mod draws in place of the
player model keeps its own shape (owner 2026-10-07). A perceived SparkTraits Pig, whose renderer cancels
`PlayerEntityRenderer#render` before `LivingEntityRenderer` runs, stays a pig outline in the line art and the
silhouette: the pig body and head, with the helmet cut by the armor veto. Feature-like extras drawn outside the feature
loop ask the public `SparkRoleApi.hidesFeaturesFromBlind`, installed by `BlindClientGateWiring`. It is true under
either Blind feature skip: the world frame (`BlindClientGates.suppressesFeatures`) or the silhouette pass. SparkStrength's
skateboard under a replaced body skips itself while it holds. Bumps are client-only (no
packet, no public sound): a hard wall bump, or a head bump with the space just above the head
blocked, adds a local SELF pulse and briefly perceives a bumped player with no block in the gap
between the two boxes; the 8-tick throttle is per contact (blocks, or one player), so a bump on a
different player is never dropped. The owner-only kit HUD (`BlindKitHud`, `BlindKitHudRules`) is one bottom-right
row, the Attune skill's ready / active / cooldown state. The White Cane has no row (owner 2026-12-09: item cooldowns
left the bottom-right corner, which shows active-skill cooldowns only; the item's cooldown stays on its hotbar slot),
and no client presentation reads the cane timers the component still syncs. The HUD hides during Wathe's round-start
fade (`GameWorldComponent.getFade() > 0`) and while swallowed, and lifts above the hotbar and stamina
row when its line would reach the hotbar column (`SeekerHudRules` precedent).
Attune ducking (`BlindAttuneSoundSystemMixin`,
`@ModifyExpressionValue` on the inner `getAdjustedVolume(F, SoundCategory)` call in
`SoundSystem#play` and `#getAdjustedVolume(SoundInstance)`) multiplies AMBIENT, MUSIC, RECORDS and
WEATHER sounds and every `wathe:ambient.*` id by 0.25 while the local Blind's Attune is active; it
composes with SparkAssist's volume seams on the same two methods and never writes options. A Blind hit
by a Holy Flash gets only its audio side (owner decision Q12): `HolyFlashOverlayRenderer` draws no mask
while `BlindView.isActive`, the client-only tinnitus loop (PLAYERS, never ducked by Attune) and the
Holy Flash muffle still apply, `HolyFlashSoundSystemMixin` and `BlindAttuneSoundSystemMixin` wrap the
same two calls and their factors multiply (0.1 x 0.25 at the lowest, never 0), and server perception
never reads `sparkdlc:holy_flash`, so a flashed Blind's pulses are unchanged. While a
Wathe round runs on a confirmed SparkWitch server, `BlindComTacHeadRenderMixin` (HEAD cancel on the
typed `HeadFeatureRenderer.render`, which draws only the head-slot item) skips a worn ComTac VIII on
every head for every viewer (D5/C15); other head items and all armor render normally, the ComTac
renders outside rounds, and the HEAD slot still syncs. Since 2026-11-05 (E1) the ComTac is worn in the headset slot
(`BlindParticipants.wearsComTac` reads `HeadsetSlots`; effects unchanged) and is no longer an `Equipment`, so only a
command can put it on a head and this hide is effectively dead code, kept until the owner approves removing it.

Blackout line vision is client-only presentation (owner 2026-12-02). During a Wathe blackout a player the server grants
it (the blackout's Blindness, or the dark of a lights-sabotage outage; who is granted is server-side sabotage code, read on the client only through
`client/sabotage/BlackoutSightClient.lineSightGranted()`) sees white edge lines of the BLOCKS within 8 blocks of the
camera, blended over the normal dark frame, which is never replaced. Blocks only: walls, doors, furniture blocks and
other block entities; other players, corpses, dropped items and every other entity never enter the line art, so an
invisible or faded player (the Chameleon fade) is never exposed. Code in `client/sabotage/linesight/`:
`BlackoutLineSightClientRules` (pure: gates, radius 8, peak brightness 0.7 up to 2 blocks fading to 0 at 8, fog lift,
block-entity reach 10, backoff), `BlackoutLineSightView` (a private `PostEffectProcessor`,
`sparkdlc:shaders/post/blackout_lines.json`, program `sparkdlc_blackout_lines` with the Blind echo pass's `edges()`
depth-crease detector), `BlackoutLineSightWiring`, and the shared `client/render/BlockEntityDepthPass` (also used by
the Blind's map depth; this view passes its 10-block reach and no frustum); the one mixin is
`client/mixin/sabotage/BlackoutLineSightFogMixin`. The client gates on top of the grant are decided once per frame at
`WorldRenderEvents.START` (`BlackoutLineSightClientRules.draws`): a round runs, the local player is playing, alive and not a
spectator, the camera entity is that player (no Seeker device, Spiritualist possession or Black Raven crow), the Blind
view is off (the Blind keeps its own view), the player has no Night Vision (killers and the Veteran get it in a
blackout; this also guards any other night-vision source), and no Iris shader pack is in use
(`IrisShaderPacks.inUseOrUnknownThisFrame`). A secondary world pass (scope picture-in-picture) is ignored by every
step. Render order in one frame: (1) right before `WorldRenderer#setupTerrain` the terrain fog end is lifted to at
least 24 (radius + 16) and right after it is put back (only if it still holds the lifted value), so Sodium's fog
occlusion, which reads the fog end only inside `setupTerrain` and searches sections up to `fogEnd + 0.5`, keeps the
sections in reach while the terrain layers and everything after them draw with the real Blindness fog; Sodium also
sees the same lifted value every frame, so its graph is not rebuilt per frame. This inject shares its call site with
`BlindTerrainFogMixin`, but the two never run together. (2) At `WorldRenderEvents.BEFORE_ENTITIES` (after the solid,
cutout-mipped and cutout terrain layers, before any entity) main's depth is copied into `blackout_depth`, then every
block entity within 10 blocks is drawn through the block entity render dispatcher into that depth only, with a
position-only vertex sink (colour masked, no texture, so the alpha-0 glass of Wathe's doors is solid; translucent and
non-quad layers such as sign text are dropped), and the framebuffer binding found is restored. Translucent terrain
(stained glass, Wathe's glass panels, water) is not in the depth: the lines show the blocks behind it. (3) At
`WorldRenderEvents.END` (right after `WorldRenderer#render` returns, so after Fabulous!'s transparency composite and
every `LAST` drawing) the edge pass writes white lines with their strength in alpha into `blackout_lines`, and that
target is blended onto main with vanilla's entity-outline blend (`SRC_ALPHA`, `ONE_MINUS_SRC_ALPHA`, alpha kept);
main's depth is never written. The hand (`GameRenderer#renderWorld`) and `WorldRenderer#drawEntityOutlinesFramebuffer`
(instinct, glowing and every other outline) are drawn afterwards, so they lie on top of the lines and are neither hidden
nor doubled: no entity is in the line depth, and Wathe's instinct lightmap boost applies only to killers, who have
night vision. Blend, depth test, blend function, shader colour, matrices and the framebuffer binding are restored. It
fails open, never black: a shader pack, a failed load or render, or a frame without a capture draws nothing (the dark
frame, no HUD message); a failure logs once with the GPU strings and the view is rebuilt after 2, 4, 8, 16, then every
30 s; the processor is released on every inactive frame and reset on login, join, disconnect and resource reload.
Tests (local): `client/sabotage/linesight/BlackoutLineSightClientRulesTest`.

The Blind kit is granted at round start in the `sparkdlc:blind_finish_initialize` phase of
`GameEvents.ON_FINISH_INITIALIZE`, ordered after `Event.DEFAULT_PHASE` (so SparkTraits' Conscience
compensation has settled final roles and Wathe has started the match record), and on a mid-round
`RoleAssigned` to a playing, alive Blind while ACTIVE (C11): one White Cane in the hotbar, a 30 s
cane and 90 s Attune initial cooldown, and the bound match id. The cane takes the selected hotbar
slot when empty, else the first empty one; with a full hotbar it displaces the last hotbar item (the
one before it when the last slot is selected) into the slot a misplaced cane vacated, else a main slot
or the offhand, preferring the shown second row (SparkFactionAPI 0.1.5.13+) over hidden storage, and
with no room at all nothing moves and the placement retries every tick. A same-match re-assignment keeps its
cooldowns; the per-tick upkeep (only while ACTIVE) re-grants a state bound to another match and
keeps exactly one cane in a living Blind's hotbar, except in Wathe psycho mode (SparkTraits'
Depression psycho keeps the inventory bat-only), where the cane waits until psycho mode ends.
The cane window lasts 5 s and Attune's 10 s;
their 10 s and 45 s cooldowns count from the end of the window (C2). The cane's hotbar cooldown is
raise-only and written through SparkTraits' exact facade (Fast Hands never shortens it).
The cane tap is public (`world.playSound` with the Blind as `except`, plus a
private copy for the Blind), and the CANE pulse (15-block environment radius) lists every other
playing, alive, non-spectator, non-Wraith, unswallowed player within 5 blocks, invisible ones
included; every 10 ticks inside the window, late entrants are sent as a zero-radius CANE pulse
lasting the rest of the window, which the client perceives for that duration only and does not store
as a pulse. A refused tap (swallowed, in psycho mode, stunned, cooling down, not a living participant)
costs nothing, and a swallowed Blind gets no re-scan pulse. Attune (the
shared NoellesRoles ability key sends `sparkdlc:use_blind_attune` while the view is active) is
refused silently while a Taotie has swallowed the Blind (C7), while stunned, skill-blocked or
cooling down, and with the Grand Witch Fear skill-blocked message while Feared; a refusal costs
nothing. Forced cooldowns reach Attune only through the `sparkdlc:blind_attune` store. The cane,
like every carried non-exempt item, is floored by `raiseAll`; its item nominal only sizes nominal-based
extensions such as GW-AC (see the SparkFactionAPI `ForcedCooldowns` registrations). The White Cane and the ComTac VIII are bound: never an item entity (drop, death drop),
never outside the holder's own slots (PlayerInventory slots plus their own headset slot, handler 46; QUICK_MOVE only
for the ComTac quick-equip from the hotbar into the empty headset slot; never the offhand (Wathe's server already
refuses the swap-hands action in a round), a container, the crafting grid, an item frame, an armor
stand, an allay or a decorated pot, where `BlindKitDecoratedPotMixin` answers `SKIP_DEFAULT_BLOCK_INTERACTION`
on both sides so the pot never takes it and the cane tap or ComTac equip still runs), hidden in hand
from other players through `NoellesHiddenEquipmentRegistry` (D9),
and stripped from inventory, headset slot, cursor and open screens on terminal death, reset, finalize and
disconnect, and by a staggered 20-tick sweep that takes them only from a match participant who is not playing and
alive and spares a SparkTraits-intercepted Last Stand death (since 2026-12-01 never for the holder's role). A
ComTac caught by the `dropItem` guard is emptied in place and re-delivered to a living holder of any role
(`BlindItemDrops`, `BoundItemRules.keepsRefusedDrop`); a refused cane goes back the same way. Vanilla `/give`'s cosmetic count-1 copy
(`util/GiveCommandDropScope`) is only cancelled, so a give never adds a second ComTac to the headset
slot and its message keeps the item name. The
ComTac goes in silently (right-click moves it into the empty headset slot, server write, no sound) and neither item's
`use` ever returns SUCCESS, so no arm swing is broadcast. The Blind's shop is role-gated (rebuilt for the exact
role, `sparkdlc:*` entries preserved) and sells one ComTac VIII for 100 coins, stock 1, shown with
the `shop.sparkdlc.comtac_viii` name and its "one per round" description (Fiend shop precedent),
refused with `shop.error.sparkdlc.comtac_owned` when the buyer already owns one or already bought
one in this match (also after a strip or for a role gained mid-round); it lands in the headset slot when
that is empty, else in the first empty hotbar slot, else the second row, and with no room the purchase fails
without charging. Money follows the Angler: visible to a living Blind, 0 on assignment, +50 per
task, no Impostor check. A role change away from the Blind strips nothing since 2026-12-01
(`BlindLoadoutService.onRoleAssigned`; see "Any-holder items").

Grand Witch rework state uses separate `sparkdlc:grand_witch_runtime` and
`sparkdlc:witch_factor_world` components; the existing shared packet and NBT layouts remain unchanged. Sword
kill readiness (30s) is independent of the item dash cooldown (5s). `sparkdlc:grand_witch_runtime` syncs and
saves only the sword kill cooldown (NBT `SwordKillCooldown`). Grand Witch recruitment is gone (owner, 2026-10-05; the
Bewitched below replaces it): the `sparkdlc:grand_witch_recruitment_round` world component, the runtime's
`RecruitmentCount` and `RoundParticipants` fields, Emma's `Revealed` list, the C2S payload
`sparkdlc:recruit_accomplice` and the replay cause `sparkdlc:grand_witch_recruitment` are no longer registered,
read or written. The Grand Witch has no secondary-key (key N) handler; her inventory card shows the Witch Factor and
the Ceremonial Sword rows only.
A placed Hunter trap is reclaimed only by its owner while still the real Hunter, so an ex-Hunter whose role changed
gets no trap back (the trap itself stays armed until it expires or the round ends).
A reclaimed poisoned trap returns as a stack carrying its poison and poisoner (custom data `Poisoned` + `Poisoner`,
`HunterTrapItem.poison`), and the next placement restores both, so its poison kill, credit and poisoner/placer rewards
are as if it had never moved (T-0011, 2026-10-25). An unpoisoned trap still returns as a plain stack.
Hunter trap rules (PR #213, 2026-11-11) split the players a trap deals with into two classes, both decided in
`HunterRules`. Class 1 (`isTrapPolice`) is every police role (the live SparkFactionAPI `PoliceRoles` registry plus a
fixed list that also names the NoellesRoles Engineer and Corrupt Cop, which the registry may not hold) and, checked by
the callers through the public SparkTraits facade and failing closed, any Impostor (内鬼) holder. Class 2
(`isTrapKiller`) is every `Faction.KILLER` role plus `wathe:loose_end` and `noellesroles:undercover`; class 2 wins when
a player is in both. Everyone else, the witch side included, can neither dismantle nor poison a trap.
Sight (`HunterRules.trapVisibility`, read by `client/role/killer/hunter/HunterTrapVisibilityHelper`): only a dead in-match spectator
sees traps through walls passively. Both classes need line of sight; a `Faction.KILLER` viewer gets the through-wall
view and outline only while the instinct key is held, the Loose End and the Undercover never do, and the witch-side
instinct viewers are unchanged.
Dismantling (`HunterRules.trapDismantle`, sneak-use with line of sight, after the owner reclaim): class 2 removes the
trap at once and touches no cooldown; class 1 channels for `DISMANTLE_CHANNEL_TICKS` (5 s) of held right-clicks. The
channel belongs to the trap and the server: `HunterTrapEntity.pressDismantle` keeps one dismantler, the tick it started
on and the last press, restarts after a gap over `DISMANTLE_PRESS_TIMEOUT_TICKS` (12), ignores another player's presses
while it lives, and a press on one trap drops the same player's channel on any other. The trap syncs the dismantler and
start tick as tracked data (never saved); `client/role/killer/hunter/HunterTrapDismantleHud` reads them once per client tick for the
dismantler's own progress bar and for the Hunter's outline of the dismantler (`HunterTrapClientHooks`, in the Hunter's
own colour `HunterRules.COLOR`, never the dismantler's role colour, above every other outline). `interactWithTrap` answers `SUCCESS` on both sides for either
class: a client `PASS` would let vanilla go on to use the held item, so no client listener may sit behind it.
A dead or spectating player (a swallowed one included) gets `PASS` before any branch: no reclaim, dismantle or poison.
Every accepted press except the finishing one floors the dismantler's carried items at
`DISMANTLE_HELD_ITEM_COOLDOWN_TICKS` (the press timeout + 1 = 13 ticks), so they stay locked exactly while the channel
can still be continued, with one write per press rather than per tick; a caught victim's carried items get a 3 s floor
once (`HunterFeatureService.forceCarriedItemCooldown`). Both go through
SparkFactionAPI `ForcedCooldowns.raiseAll(player, CooldownKind.ITEM, ticks)` and nowhere else: monotonic, exact (Fast
Hands, Stimulation and per-item rewrites cannot shorten it), and skipping the registered forced-cooldown exemptions
(NoellesRoles timed bomb, Seeker car, Knight cross sword). A victim who dies within `TRAP_KILL_REWARD_WINDOW_TICKS` (3 s) of the
catch, whatever the cause, pays the trap's placer `TRAP_KILL_REWARD` (30) once, unless the placer is the victim.
A Hunter shotgun shot that reaches the wall takes `HunterRules.SHOTGUN_JUNCTION_BOX_DAMAGE` (7000 in SparkStrength's
unit, 10000 = 100%, so 70%; owner, 2026-10-21) from the SparkStrength junction box (`sparkdlc:junction_box`) it
lands on, so two shots open a full box. Only the centre ray counts (the slug's ray at 15, buckshot's at 8;
`DoubleBarrelShotgunItem.wallHit` along the look, the block `aimAlong` clips the player pick and the client claim to),
and only when nothing took it: an eligible player it hit (pellets pierce players, but a hit player still keeps the
centre ray off the box), a Raven Form crow, a Magician puppet or a breakable Seeker device (all read before anything
breaks). A claimed eligible player the server cannot confirm also stops it: the ray misses that player and reaches
nothing behind, as the aim claim's "never passed through" rule. A SparkStrength Bomber drone absorbs inside
`onShotgunFired` without a signal when no player was aimed, so a drone between the Hunter and a box lets that shot hit
the box too (accepted). `DoubleBarrelShotgunItem` calls
`JunctionBoxService#damageByWeapon(ServerPlayerEntity, BlockPos, int)` (directly, no bridge) only after the block id matches;
SparkStrength owns every sabotage gate and opens a box that reaches 0 like a pry finished by the shooter. The cooldown
is unchanged; the record and sound changed with the shells (2026-10-29, see the aim-claim entry).
Sword piercing
applies to role/item shields, not trait protections such as Last Stand or Last
Escape; protection costs and retaliation keep their normal side effects.

Special accomplices (`role/witch/accomplice/variant/AccompliceVariants`) and the Bewitched inherit every basic
Accomplice rule through `WitchFactionRules.isAccompliceLike`, which is true for the plain Accomplice, a registered
variant, or the Bewitched (`WitchFactionRules.isBewitched`, exact). The Bewitched is never an `AccompliceVariants`
entry, so it is never rolled. Rules that use `isAccompliceLike`:
- witch-faction membership (`isWitchFactionMember`): win counts, blackout, Fear and Obscure immunity, the cohort
  label, and Curser visibility;
- killer-style instinct light, the dropped-item outline, and the hidden-Phantom skip;
- instinct colors: the Grand Witch and every accomplice see each accomplice (the Bewitched included) in that role's
  own color;
- passive, direct-kill and task money (+25 per task, see "Witch task money" below), accomplice starting money, and
  the Grand Witch's +25 team-kill share;
- Grand Witch mana for accomplice kills, and hidden poison vision;
- the witch factor: accomplices are never carriers and always see the network;
- Emma's fatal backlash;
- the Rift Gate instinct outline.

Rules keyed on role ids keep their fixed id sets, which list `sparkdlc:bewitched` explicitly, and also check
`WitchFactionRules.isAccompliceVariantId`. That method reads the live registry on every call and is false for the
Bewitched. These rules are `HunterRules.isInstinctTrapViewer` (`BEWITCHED_ROLE_ID`), `HunterTrapClientHooks`, and
`SeekerInstinctRules.isWitchInstinctRole` (`BEWITCHED_ID`).

`isAccomplice` stays exact, so the plain Accomplice shop (`AccompliceShopService`) never touches a variant or the
Bewitched. These never include variants merely for being variants, nor the Bewitched: `WitchManaRules.isManaRole`
(the Abyss Listener and the Riftwalker are added by exact role) and `SparkDlcRoleRegistry.isRegisteredSkillRole`
(the Abyss Listener and the Riftwalker are added by exact role, each for its shared skill).
`WitchManaRules.isManaRole` also holds roles outside the witch faction, each by exact role: the Witch Maiden
(crimson skull mana), the civilian Tono Hanna (PR #212), who starts at `initialMana` 40, gains 20 per task and is
the only mana role with `canRegenerateNaturally` false, the neutral 泽渡可可 (PR #223), who shares the Murderous
Witch's natural cap (150) and default 40-tick interval, gains 20 per task (owner 2026-12-04) and has no kill reward,
and the killers 二阶堂希罗 and 夏目安安 (owner 2026-12-04, for Book Fangs), both on the Witch Maiden's numbers; none
is in
`isRegisteredSkillRole` for it, and the other mana roles' numbers are unchanged.

Witch task money (owner request 2026-10-04, lowered from 50 to 25 on 2026-10-07): `WitchEconomyService.onTaskComplete`
pays `WitchFactionRules.WITCH_TASK_MONEY_REWARD` (+25) per completed task to the Grand Witch and every accomplice (plain or
special) while the round is ACTIVE and the player is playing, alive, not a spectator, not creative and not
Wraith-restricted (`WitchFactionRules.earnsTaskMoney`). It follows the Insider model: no Impostor skip, because witch
roles roll only UNIVERSAL SparkTraits (SparkTraits `TraitRoleEligibility`), and SparkTraits task bonuses stack on top.
Wathe, SparkStrength, NoellesRoles and SparkFactionAPI pay witch roles nothing per task (SparkFactionAPI's
`RewardKind.TASK` is never asked). Mana per task and the Grand Witch's sword task counter are unchanged; the Curser
(NONE mood, no tasks), the Apprentice Witch and the Murderous Witch earn nothing here.

The `gui.sparkdlc.skills` panel (`WitchSkillPresentationRules.shouldShowInventorySkillPanel`) belongs to the Grand
Witch, Apprentice Witch and Murderous Witch, plus accomplices (owner decision D13: plain and special, via
`WitchFactionRules.isAccompliceLike`); each shows only its own skills. An accomplice's own skills are exactly
`AccompliceVariants.hooks(role).ownSkillIds()` (`AccompliceVariantHooks`, default empty). The plain Accomplice and the
Bewitched (accomplice-like, not a variant) get `NONE` hooks, so they never show the panel; a variant that owns no
skill does not either. Registration in `WitchSkillRegistry`, the `sparkdlc` namespace, or shared dispatch, storage,
packets and cooldowns grants no access, and every other role stays excluded. The gate runs every client frame, so
`AccompliceVariants.hooks` reads the same lock-free snapshot as `isVariant` and `variants`. Mana in the panel (header
tail, cost line, "not enough mana" pill) stays gated by `WitchManaRules.isManaRole`.

A variant must register during common mod initialization, because client rules read the same registry. Hard-coded
`sparkdlc:accomplice` lists in other repos still need each variant and `sparkdlc:bewitched`, for example
SparkTraits `isBlockingTeamWinNeutral`.

Variants never appear naturally; the Bewitched promotion rolls the special-accomplice pool.
`BewitchedPromotionService.promote` picks the role once, before any mutation (`BewitchedPromotionRules.choose`):
1. **Lock.** The player's `/sparkdlc:forceAccompliceRole` lock wins: the plain Accomplice always; a special
   accomplice not used this round even when it is disabled; a used one (or an id no longer registered) is ignored and
   the roll runs.
2. **Roll.** The pure `AccompliceVariantRoll.pick` makes a uniform choice among the registered variants
   (`AccompliceVariants.variants()`, in registration order) that are enabled (`game.isRoleEnabled`), not used this
   round, and not reserved by another lock. Its `java.util.Random` is seeded from `world.getRandom().nextLong()`. When
   no variant is left, the player becomes the plain Accomplice (Bewitched D3). A variant counts as used when the round
   ledger records it or when the role map holds it (`!game.getAllWithRole(role).isEmpty()`). A lock reserves its role
   only while its holder is a living player (in the role map, not dead) whose real role is the Bewitched
   (`BewitchedPromotionRules.reservedByAnother`); a holder who dies before promoting frees the seat (Bewitched D4).

The round ledger is `sparkdlc:accomplice_variant_round` (`AccompliceVariantRoundComponent`, state in
`AccompliceVariantRoundState`), a never-synced world component whose only NBT key is `UsedVariants`, a list of role id
strings. It is appended to `custom.cardinal-components` after every earlier entry; only later role components follow
it (the special accomplices' `sparkdlc:abyss_zone_exposure`, `sparkdlc:rift_session` and `sparkdlc:rift_gates`,
then `sparkdlc:bewitched`). Its round lifecycle is owned by `GrandWitchFeatureService`:
- **Round start.** At `ON_FINISH_INITIALIZE` it resets the ledger and seeds it with every variant already in the role
  map (`!game.getAllWithRole(role).isEmpty()`), so a forced round-start variant stays used after it dies and becomes a
  Curser.
- **Promotion.** A promotion into a variant marks it used right after `game.addRole` (`ledger.markUsed`).
- **Round end.** `clearRound` empties the ledger at `ON_FINISH_FINALIZE`.

After a promotion into a variant commits, the shared transaction calls `AccompliceVariants.hooks(role)
.afterPromotionCommitted(player)` once, after the `finally` block that restores the balance, rebuilds the shop and
syncs, and before the announcement and the chat lines. A `RuntimeException` from the hook is logged and never undoes
the promotion. The inventory is kept, so a `RoleAssigned` grant is still present: hooks must be idempotent (the Abyss
Listener's `AbyssListenerLoadout.grantAfterPromotion` reconciles to one gun; the Potion Gunner's
`PotionGunnerLoadoutService.ensureLauncher` is idempotent).

`AccompliceShopRules.entriesWithout(ids...)` returns the plain Accomplice entries minus the given `PlannedEntry.id()`
values, in their original order. Variants call it from their own `BuildShopEntries` listeners. An unknown id throws.
The plain `AccompliceShopService` stays exact.

The Bewitched (`sparkdlc:bewitched`, 魔化使, color `0x8A6E99`) replaces Grand Witch recruitment (owner, 2026-10-05;
Dn/Cn below are the owner decisions in `docs/plans/bewitched/decisions.md`). It only does tasks, and after 2 completed
tasks it is promoted to an accomplice role through the pool above.
- **Registration.** `BewitchedRole.DEFINITION`: witch faction, the Accomplice profile (`MoodType.FAKE`, unlimited
  sprint, `canSeeTime(true)`), `appearanceCondition(context -> false)`. It is registered right after the Riftwalker and
  before the Wind Spirit in `registerOwnRoles` (the Abyss Listener stays right after the Accomplice, and
  nothing may follow the Insider), and it follows the Riftwalker in the assassin-guess order. It is not a Wathe
  special role, so `/wathe:forceRole` can force it. It is not in `isRegisteredSkillRole` (it owns no skill),
  never shows the witch skill panel, and stays out of the Black Raven disguise pool like the Accomplice (not
  civilian-base).
- **Dealing (D1, reworked 2026-11-16).** The witch third-faction lineup (`faction/witch/WitchThirdFactionLineup`) deals
  the Bewitched right after the Grand Witch, only in a round that has one (dealt or forced; no Wathe pass draws witch
  roles), on every member-cap slot left, while the Bewitched is enabled; forced Bewitched count toward the cap. This
  replaced the old `WitchRoleCounts.bewitched(n) = (n - 18) / 6` quota (owner 2026-10-06) and its
  `WitchRoleAssignmentService` pass; `HunterOrthopedistPairingMixin` now runs only the Hunter/Orthopedist pairing before
  `assignCivilians`. See "Third-faction draw" under Runtime Invariants.
- **Before promotion (D2).** A witch-faction member with teammate vision and accomplice money (starting money,
  passive, kill rewards, the Grand Witch's +25 share), but no shop. `BewitchedShopService` empties its shop on both
  sides from the exact synced role, in its own `BuildShopEntries` phase `sparkdlc:bewitched_shop_clear` ordered after
  the default phase (so no default-phase listener can add entries back, whatever the mod load order), and its
  `CanSeeMoney` listener returns `ALLOW` for a living Bewitched (an empty shop would hide the balance).
- **Task counter (C3).** `sparkdlc:bewitched` (`BewitchedPlayerComponent`, player, `NEVER_COPY`, synced to its owner
  only, NBT `PromotionTasks`) is the last `custom.cardinal-components` entry, after `sparkdlc:rift_gates`. The Wathe
  `TaskComplete` listener in `RoleEvents` (registered right after the Grand Witch's) counts only in an ACTIVE
  round (never once Wathe is STOPPING), for a playing and alive player whose real role is the Bewitched. On the 2nd
  task it enqueues the UUID and never changes the role, because Wathe is iterating the task map. Round start, round
  end and `ResetPlayer` clear the counter and the queue.
- **Queue.** `BewitchedPromotionQueue.finishPromotions` runs at `END_SERVER_TICK`, in enqueue order, and re-validates
  each entry (`BewitchedRules.queueAction`): offline → keep; round not ACTIVE, not alive, real role no longer the
  Bewitched or fewer than 2 tasks → drop; inside a Rift Gate (`RiftSessionService.isInside`), swallowed by a
  NoellesRoles Taotie (`NoellesTaotieSeekerBridge.isSwallowed`), hijacked by a Kidnapper
  (`KidnapperControlComponent.isControlled`) or afflicted by a Hunter trap (rooted, fractured or carrying trap-poison
  credit in `HunterPlayerComponent`) → keep and retry next tick; else promote. The Kidnapper and Hunter `RoleAssigned`
  listeners reset that victim-side state on any role change, so promoting then would end the hijack, heal the injury
  and drop the Hunter's poison credit; each state ends on its own. A throwing
  promotion is logged once and dropped; if the role never changed, the counter is rewound to 1 (`rewindForRetry`), so
  the next task queues it again.
- **Transaction (C4).** Choose the role (above) → capture the balance → `game.addRole` inside
  `SparkReplayApi.withRoleChangeCause(sparkdlc:bewitched_promotion, (UUID) null, …)` → mark a variant used →
  clear the player's lock and counter → `RoleAssigned` (try/catch: logged, never undone) → `finally`: restore the
  balance, `shop.initializeShop(ShopUtils.getShopEntriesForPlayer(player))`, `game.sync()`, `shop.sync()` → the
  variant hook → `WraithRoleAnnouncementService.announceCurrentRole` (public; the existing
  `WraithRoleAnnouncementS2CPacket`) → chat lines: `message.sparkdlc.bewitched.promoted` (role name) to the
  player and `message.sparkdlc.bewitched.promoted_grand_witch` (player name, role name) to every living Grand
  Witch. The inventory is never cleared.
- **Death before promotion (C6).** The normal witch death flow (Wraith → Curser); the ledger is untouched, and the
  seat of a lock the dead player held returns to the pool.
- **Forced lock (D4, C5).** `/sparkdlc:forceAccompliceRole <role> <players>` (`command/ForceAccompliceRoleCommand`,
  permission `sparkdlc.command.forceaccomplicerole`, default level 2, run through `Wathe.executeSupporterCommand`; a
  bare path resolves to the `sparkdlc` namespace; suggestions are `accomplice` plus every registered special
  accomplice). There is no round guard. The lock has the same lifetime as Wathe's forced roles (owner, 2026-10-10:
  "forceRole bewitched + lock" queued during one round used to reach the next round without its lock), decided per
  target by `BewitchedPromotionRules.appliesToCurrentRound`:
  - **Current round:** the target is a living Bewitched (`BewitchedPromotionService.isLivingBewitched`) of an ACTIVE
    round (read from the world where it runs, since map voting can move it off the overworld). Feedback
    `success.current_round`.
  - **Next round:** any other target (lobby, the start or end fade, a target who is not a living Bewitched now). It has
    no effect on the current round. Feedback `success.next_round`. At the next `ON_FINISH_INITIALIZE`, after dealing,
    `armPendingForcedAccompliceRoles` turns it into a current-round lock if the holder is then a Bewitched (dealt or
    `/wathe:forceRole`); otherwise it lapses.
  A player holds one lock at a time (the newest command wins). A special accomplice is locked to one player at a time
  per round, checked within the target's round: more than one target → `special_single_target`; another holder →
  `already_locked`, except that a current-round holder that is no longer a living Bewitched (the same test as the
  reservation) has its stale lock dropped. The plain Accomplice may be locked to many players. Locks are stored per UUID
  on the overworld `WitchWorldComponent`, never in the world sync packet: current-round locks under NBT
  `ForcedAccompliceRoles` and next-round locks under `PendingForcedAccompliceRoles` (each a list of `Player`/`Role`
  strings). Only current-round locks are read by the promotion, cleared by `clearRoundState` and, explicitly on the
  overworld store, by `BewitchedFeatureService` at `ON_FINISH_FINALIZE`, and cleared for the player when its
  promotion commits. Next-round locks survive round end and the stop Wathe runs on every world at server start
  (Wathe's forced roles are not saved, so re-run `/wathe:forceRole` after a restart). The command still runs through `Wathe.executeSupporterCommand`, so the console stores nothing (use `execute as`).
- **Client.** `client/role/witch/bewitched/BewitchedClientPresentation` draws `hud.sparkdlc.bewitched.progress` (`n/2`)
  bottom-right for a living Bewitched on a confirmed SparkWitch server through `HudRenderCallback` (hidden under F1 or
  without Wathe's train HUD).
- **Lang.** `announcement.role/title/goal/goals/win.bewitched`, `game.win.bewitched`,
  `announcement.role/goal/win.sparkdlc.bewitched`, the HUD line, the two promotion lines, the command feedback
  (`command.sparkdlc.force_accomplice_role.*`) and
  `replay.sparkdlc.role_changed.cause.sparkdlc.bewitched_promotion`. The shared texts
  `tip.letter.riftwalker.tooltip1/2` and `tip.letter.potion_gunner.tooltip1` describe the Bewitched promotion; these,
  the one-sentence `announcement.goals.grand_witch` / `announcement.goals.riftwalker` and
  `skill.sparkdlc.emma_factor.network` no longer mention recruitment in either language.
- **Local tests** under `src/test/java/dev/caecorthus/sparkdlc/`: `role/witch/bewitched/` (rules, promotion rules,
  registration, promotion source contracts, lang), `registry/BewitchedDealingContractTest`,
  `component/ForcedAccompliceRoleLocksTest`, `command/ForceAccompliceRoleCommandTest`, the Bewitched cases in
  `roles/witch/accomplice/variant/AccompliceLikeParityTest`, and the ledger lifecycle in
  `roles/witch/grandwitch/GrandWitchVariantLedgerLifecycleContractTest`.

Features that force a cooldown on another player (penalties, auras) go through SparkFactionAPI `ForcedCooldowns`
(floor 0.1.5.11), never through a counter directly; affect vetoes stay the caller's job (`canAffectPlayer`).
`cooldown/provider/RoleForcedCooldowns` registers these role-skill stores, in this observable order (it is the
`slots` order). Stores 1, 2, 5 and 6 keep their own classes (they override a SparkFactionAPI default or derive a
per-role nominal); stores 3, 4 and 7-18 are `SimpleRoleSkillCooldownStore` instances built by factory methods in
`RoleForcedCooldowns` (2026-10-22), each with an explicit round gate (`anyGameStatus` or `whileActive`) and write
kind (`EXACT`, `CLAMPED_AT_ZERO`, `RAISED_READY_TICK`); nominals are read lazily. The per-store differences below are
deliberate and kept:
1. `sparkdlc:witch_skill`: the shared `WitchPlayerComponent` cooldown, for any player with a skill (`hasSkill()`).
   Remaining time includes a pending deferred cooldown (`max(cooldown, window + deferred)`); the
   nominal is the active `WitchSkillDefinition.cooldownTicks`. Raises and extensions go through the additive
   `WitchPlayerComponent.raiseForcedCooldownFloors`, which floors the shared cooldown and, only while a deferred
   cooldown is already pending, that too, so a penalty during an active window survives the window end; it never
   shortens, never creates a deferred cooldown, and syncs once. Never forced while the Kidnapper's drag skill carries a
   body (the same counter gates the release press).
2. (removed 2026-11-28) `sparkdlc:saint_hellfire` was the Saint's Hellfire cooldown; her Hellfire is passive now and
   has no cooldown, so the store is gone and nothing is registered in its place.
3. `sparkdlc:orthopedist` and 4. `sparkdlc:saboteur`: their exact, syncing public setters. The Orthopedist gate is
   the widened `isRole` self gate, as in `OrthopedistSkillService.use`.
5. `noellesroles:ability` (`AbilityPlayerComponent`, always through `setCooldown`, the only syncing write), for the
   13 roles whose ability packet reads or writes it on the server: Voodoo, Morphling (gated only), Vulture, Swapper
   (write-only; its gate is client-side), Recaller, Phantom, Pathogen, Noisemaker, Reporter, Detective, Silencer,
   Party Animal and Spirit Walker (`noellesroles:spiritualist`). The nominal is the full post-use value the holder's
   current role writes: the Pathogen's dynamic `PathogenPlayerComponent.getBaseCooldownTicks`, else the literal
   mirrored in `NoellesAbilityNominals` (ticks: Voodoo 600, Vulture 100, Swapper 1200, Recaller 600 = the recall,
   placing the mark writes 200, Phantom 1800, Noisemaker 3600, Reporter 600, Detective 1800, Silencer 900, Party
   Animal 1200, Spirit Walker 1200); the Morphling, which only gates on the counter, has none. A contract test reads
   the pinned jar's bytecode, so a NoellesRoles bump that changes any write fails it.
   6. `noellesroles:taotie_swallow` (`setSwallowCooldown`; nominal = the private per-round
   `calculatedSwallowCooldown` every swallow writes, read through the cooldown-owned
   `TaotiePlayerComponentAccessor`; non-positive means unknown), 7. `noellesroles:assassin` (`setCooldown`;
   nominal `AssassinPlayerComponent.COOLDOWN_TICKS`). NoellesRoles gates use `isRole`, so these stores (and the
   nominal lookup) also match the acting role of a disguised Black Raven (`ForcedCooldownRoles`). All members are
   checked against the pinned NoellesRoles 1.7.6 jar.
8. `sparkdlc:blind_attune` (owner decision 2026-10-03, appended last so earlier slots keep their positions): the
   Blind's Attune, for a real, active Blind with a granted kit in an ACTIVE round (`BlindAttuneService`'s gate; the
   Blind is never a disguise target). Remaining time counts to the absolute ready tick, so it includes a running 10 s window, as the HUD
   shows; the nominal is the 45 s post-window cooldown (`BlindRules.ATTUNE_COOLDOWN_TICKS`, 900), as the witch-skill
   nominal leaves its window out. Every write only moves the ready tick later (`ForcedCooldownMath.raiseReadyTick`)
   through the owner-syncing `BlindComponent.setAttune`; it never touches the window and never shortens. Raise and
   extend are the SparkFactionAPI defaults.
9. `sparkdlc:fiend_dash` (`RoleForcedCooldowns#fiendDash`, coordinator default 2026-10-04 following the Blind,
   appended after it): the Fiend's Dash, for the role-gated moment Fiend in an ACTIVE round (`FiendDashService`'s
   role and round gates), so it exists only while a moment runs.
   Remaining time counts to the absolute Dash ready tick in `sparkdlc:fiend_moment`; the nominal is the 30 s
   post-use cooldown (`FiendRules.DASH_COOLDOWN_TICKS`, 600). Every write only moves the ready tick later
   (`ForcedCooldownMath.raiseReadyTick`) through the resyncing `FiendMomentWorldComponent.setDashReadyTick`; it never
   shortens, never touches a running Speed IV, and dies with the moment. Raise and extend are the SparkFactionAPI
   defaults.
10. to 17., each appended after the one before and described in its role's entry: `sparkdlc:apprentice_purify`,
   `sparkdlc:magician`, `sparkdlc:mini_wither_toggle`, `sparkdlc:black_raven_crow`, `sparkdlc:athlete_dash`,
   `sparkdlc:noa_paint`, `sparkdlc:ragpicker_search` and `sparkdlc:dominator_skill`.
18. `sparkdlc:natsume_hypnosis` (`RoleForcedCooldowns#natsumeHypnosis`, PR #194, appended after the Dominator
   key): 夏目安安's hypnosis, for the raw role in an ACTIVE round (`NatsumeService`'s role and round gates; she is never
   a disguise target). Remaining time counts to the absolute ready tick in `sparkdlc:natsume_anan_player`, so it
   includes the 60 s opening cooldown set at role assignment (PR #21 had none; restored 2026-12-04); the nominal is
   the 90 s post-cast cooldown (`NatsumeRules.COOLDOWN_TICKS`, 1800). Every write only moves the ready tick later
   through the owner-syncing `NatsumeComponent.setCooldownReadyTick`; it never grants or spends a hypnosis charge
   (a cast also needs one) and never touches a running hypnosis.
19. `sparkdlc:specter_skill` (`RoleForcedCooldowns#specterSkill`, PR #207, appended after 夏目安安): the
   Specter's mark/shriek key, for the raw role in an ACTIVE round and never while a mark is active (Dominator
   precedent). Remaining time is the counting-down tick total in `sparkdlc:specter`, so it includes the 45 s opening
   cooldown; the nominal is the 45 s post-shriek cooldown. The setter is exact (floored at 0) and owner-syncing.
20. `sparkdlc:specter_otherworld` (`RoleForcedCooldowns#specterOtherworld`, PR #207, appended after store 19):
   the Specter's Otherworld, for the raw role in an ACTIVE round. Remaining time includes the 120 s unlock and, during
   the 30 s window, the rest of the window plus the cooldown after it; the nominal is the 120 s post-window cooldown.
   Writes only lengthen; during a window the forced time is held as the pending post-window cooldown, so a running
   Otherworld is never cut short.
21. `sparkdlc:savior_domain` (`RoleForcedCooldowns#saviorDomain`, PR #200, appended after the Specter
   Otherworld): the Savior's G domain cooldown, for the raw role in an ACTIVE round with no domain running. Remaining
   time is `SaviorPlayerComponent` cooldown ticks (60 s opening cooldown included); the nominal is
   `SaviorRules.DOMAIN_COOLDOWN_TICKS` (1200), written through the owner-syncing `setCooldownTicks`.
22. `sparkdlc:medium_seance_skill` (`RoleForcedCooldowns#mediumSeance`, PR #209, appended after the Savior
   domain): the Medium's 通灵 cooldown, for the raw role in an ACTIVE round. Remaining time is `MediumPlayerComponent`
   séance cooldown ticks (180 s opening cooldown included); the nominal is the untiered
   `MediumRules.CD_AFTER_USE_TICKS` (1200), written exactly through the owner-syncing `startSeanceCooldown`, which
   writes the 通灵 cooldown alone (a real paid use of either skill starts both through `startCooldowns`). The cooldown
   starts at the paid act, so a forced write never touches a running vote window. 幽灵的加护 has its own cooldown
   and store 29; 招魂 has no cooldown and no store.
23. `sparkdlc:ferryman_pardon` (`RoleForcedCooldowns#ferrymanPardon`, PR #202, appended after the Medium's
   通灵): the Charon's pardon cooldown, for the raw role in an ACTIVE round with no pardon window open. Remaining time
   is `FerrymanPlayerComponent` cooldown ticks (60 s opening cooldown included); the nominal is
   `FerrymanRules.PARDON_COOLDOWN_TICKS` (100), written exactly through the owner-syncing `setCooldown`.
24. `sparkdlc:ferryman_ferry` (`RoleForcedCooldowns#ferrymanFerry`, PR #202, appended after the Charon's
   pardon): the Charon's ferry cooldown, for the raw role in an ACTIVE round. Remaining time is
   `FerrymanPlayerComponent` ferry cooldown ticks (0 at round start); the nominal is
   `FerrymanRules.FERRY_COOLDOWN_TICKS` (100), written exactly through the owner-syncing `setFerryCooldown`.
25. `sparkdlc:hanna_float` (`RoleForcedCooldowns#hannaFloat`, PR #212, appended after the Charon's ferry):
   Tono Hanna's float cooldown, for the raw role in an ACTIVE round (`HannaFloatService`'s role and round gates).
   Remaining time counts to the absolute ready tick in `HannaComponent`, so it includes the 40 s opening cooldown and,
   while she floats, the rest of the float; the nominal is `HannaRules.COOLDOWN_TICKS` (900). Every write only moves
   the ready tick later through the syncing `setFloatReadyTick`, so it never shortens and never ends a running float.
26. `sparkdlc:sherry_deduction` (`RoleForcedCooldowns#sherryDeduction`, PR #206, appended after Tono Hanna's
   float): 橘雪莉's 推演 cooldown, for the raw role in an ACTIVE round. Remaining time is `SherryComponent` deduction
   cooldown ticks (45 s opening cooldown included); the nominal is `SherryRules.DEDUCTION_COOLDOWN_TICKS` (600),
   written exactly through the owner-syncing `startDeductionCooldown`.
27. `sparkdlc:sherry_mighty_force` (`RoleForcedCooldowns#sherryMightyForce`, PR #206, appended after her
   推演): her own Mighty Force cooldown in the same component, for the raw role in an ACTIVE round. It counts down
   only once her window has ended; the nominal is `MightyForceAbility.COOLDOWN_TICKS` (900), written exactly through
   the owner-syncing `setMightyCooldownTicks`.
28. `sparkdlc:nikaido_hiro_return` (`RoleForcedCooldowns#hiroReturn`, 2026-11-11, appended after 橘雪莉's
   巨力魔法): 二阶堂希罗's 死亡回归 cooldown, for the raw role in an ACTIVE round with no window running (the cooldown is
   written when the window ends, so a running window is never forced). Remaining time is `HiroReturnComponent`
   cooldown ticks (90 s opening cooldown included); the nominal is `HiroRules.RETURN_COOLDOWN_TICKS` (900), written
   exactly through the owner-syncing `setCooldownTicks`.
29. `sparkdlc:medium_blessing_skill` (`RoleForcedCooldowns#mediumBlessing`, owner 2026-11-13, appended last,
   after 二阶堂希罗's 死亡回归, so earlier slots keep their positions): the Medium's 幽灵的加护 cooldown, for the raw
   role in an ACTIVE round (the same gate as store 22). Remaining time is `MediumPlayerComponent` blessing cooldown
   ticks (300 s opening cooldown included); the nominal is the untiered `MediumRules.blessingCooldownAfterUse(0)`
   (3600: the 60 s 通灵 cooldown + 120 s), written exactly through the owner-syncing `startBlessingCooldown`, which
   writes the 加护 cooldown alone. The cooldown starts at the paid act (`use_medium_blessing`), so a forced write
   never touches a running vote window. Like 通灵 it has no item, so SparkFactionAPI's admin `clearCooldown` (held
   item only) does not reach it.
30. `sparkdlc:koko_stream` (`RoleForcedCooldowns#kokoStream`, PR #223, appended after the Medium's 幽灵的加护):
   泽渡可可's stream cooldown (reworked 2026-12-04), for the raw role in an ACTIVE round (`KokoLiveService`'s role
   and round gates). Remaining time counts to the absolute ready tick in `KokoComponent`, so it includes the 60 s
   opening cooldown; while she is live it reads 0, because the cooldown starts when the stream ends. The nominal is
   `KokoRules.COOLDOWN_TICKS` (600, the 30 s after every end). Every write only moves the ready tick later through the
   syncing `setReadyTick`, and the end of a stream keeps a later ready tick, so a forced write never shortens and
   never ends a running stream. The corpse stream's own 30 s cooldown is not a store.
31. `sparkdlc:criminal_reasoner_reasoning` (`RoleForcedCooldowns#criminalReasonerReasoning`, PR #228, appended
   after 泽渡可可's streams): the Criminal Reasoner's reasoning cooldown, for the raw role in an ACTIVE round. Remaining
   time is the server-tick deadline `CriminalReasonerRuntime` keeps per player, so it includes the 45 s opening
   cooldown; the nominal is `CriminalReasonerRules.FAIL_COOLDOWN_TICKS` (1200). Writes are exact and refresh the owner's
   HUD second; 0 clears. The skill has no item, so the admin `clearCooldown` (held item only) does not reach it.
32. `sparkdlc:planner_recommend` (`RoleForcedCooldowns#plannerRecommend`, PR #219, appended after the
   Criminal Reasoner's reasoning): 规划大师's recommendation cooldown, for the raw role in an ACTIVE round. Remaining time counts to the
   absolute ready tick in `PlannerComponent`, so it includes the 45 s opening cooldown; the nominal is
   `PlannerRules.COOLDOWN_TICKS` (1400). Every write only moves the ready tick later through the syncing
   `setSkillReadyTick`.
33. `sparkdlc:sphinx_hao_infect` (`RoleForcedCooldowns#sphinxHaoInfect`, 2026-11-17, appended after 规划大师's
   recommendation): 狮身豪's 嘉豪病毒, for the raw role in an ACTIVE round. Remaining time counts to the absolute ready
   tick in `SphinxHaoPlayerComponent`, so it includes the 60 s opening cooldown; the nominal is
   `SphinxHaoRules.INFECT_COOLDOWN_TICKS` (200). Every write only moves the ready tick later through the owner-syncing
   `setInfectReadyTick`. No item, so the admin `clearCooldown` does not reach it.
34. `sparkdlc:sphinx_hao_roar` (`RoleForcedCooldowns#sphinxHaoRoar`, 2026-11-17, appended after its 嘉豪病毒):
   狮身豪's 豪气冲天, for the raw role in an ACTIVE round and never while its own window is open (the window's real end
   re-sets the cooldown; Dominator / Specter / Charon / 二阶堂希罗 precedent). Remaining time includes the 90 s opening
   cooldown; the nominal is `SphinxHaoRules.ROAR_COOLDOWN_TICKS` (600). Every write only moves the ready tick later
   through `setRoarReadyTick`.
35. `sparkdlc:discoverer_night_vision` (`RoleForcedCooldowns#discovererNightVision`, PR #12, appended after
   狮身豪's 豪气冲天): the Discoverer's Night Vision, for the raw role in an ACTIVE round. Remaining time counts to the
   absolute ready tick in `DiscovererComponent`; there is no opening cooldown, and the nominal is
   `DiscovererRules.NIGHT_VISION_COOLDOWN_TICKS` (1500, the cooldown after every activation but the first of a round).
   Every write only moves the ready tick later through the owner-syncing `setNightVisionReadyTick` and leaves the
   used-this-round flag alone. No item, so the admin `clearCooldown` does not reach it.
36. `sparkdlc:dual_faced_avenger` (an inline `SimpleRoleSkillCooldownStore` in `RoleForcedCooldowns`, appended after
   the Discoverer's Night Vision): the Dual-Faced Avenger's reveal, for the raw role in an ACTIVE round; the ready tick
   is `DualFacedPair.revealReady`, the nominal `DualFacedPair.REVEAL_COOLDOWN` (600).
37. `sparkdlc:natsume_book_fangs` (`RoleForcedCooldowns#natsumeBookFangs`, 2026-12-04, appended after the Dual-Faced
   Avenger's reveal): 夏目安安's Book Fangs (Role Skill 2), with store 18's gates (raw role, ACTIVE round).
   Remaining time counts to the absolute Book Fangs ready tick in `sparkdlc:natsume_anan_player`, so it includes the
   90 s opening cooldown; the nominal is the 30 s post-cast cooldown (`NatsumeRules.FANGS_COOLDOWN_TICKS`, 600). Every
   write only moves the ready tick later through the owner-syncing `NatsumeComponent.setFangsCooldownReadyTick`; it
   never spends mana. No item, so the admin `clearCooldown` does not reach it.
38. `sparkdlc:maid_sakuya_time_stop` (`RoleForcedCooldowns#maidSakuyaTimeStop`, 2026-12-08, appended after 夏目安安's
   Book Fangs, last): the Maid Sakuya's time stop, for the raw role in an ACTIVE round. Remaining time counts to the
   absolute ready tick in `MaidSakuyaComponent`; there is no opening cooldown, and the nominal is
   `MaidSakuyaRules.TIME_STOP_COOLDOWN_TICKS` (4800). Every write only moves the ready tick later through the
   owner-syncing `setTimeStopReadyTick`. No item, so the admin `clearCooldown` does not reach it.
`RoleItemCooldownNominals` supplies the full post-use cooldown of every SparkWitch item that writes one (Taser,
Disruptor, Shock Device, shotgun empty reload, Time Pocket Watch, toll bell, Angler rod and edible fish, Holy Flash,
White Cane (its tap writes the 5 s window plus the 10 s cooldown), Ninja shuriken, knife and Grappling Hook (the 10 s
written when a hook cycle ends), Feather Blade, Knockout Drug, Ceremonial Sword dash, Fire Poker, Shriek Gun,
USEC rifle (the 2 s bolt), the 狮身豪 hand gun (5 s after a shot, 1 s after a load, the longer of the two), and the 1 s
anti-repeat writes of the potion launcher and the Rift Gate, which no current
consumer reaches) and of NoellesRoles items with a public constant (Antidote, Repair Tool, Poison Needle) plus the
200-tick neutral master key; round-start cooldowns are not nominals, and Wathe items fall through to Wathe's own
table. The local `SparkWitchItemCooldownNominalsTest` scans every main source file for item cooldown writes (direct,
through a local `ItemCooldownManager`, or through a ticks-parameter helper) and requires each written constant, by its
qualified name, to be in the provider, unless it is listed as round-start, non-nominal, or a variable write with its
reason.
The Seeker car (`sparkdlc:seeker_car`) is registered as an item exemption: `SeekerCooldowns` stays its sole
"max + exact" writer and offers no write path to other features, so the Fiend gun-hit aura skips it too (owner
decision, 2026-10-02). Not registered (out of scope): Wathe shop-entry cooldowns, the Black Raven disguise switch,
the Curser and Guardian Angel, and SparkStrength components.
Removing an item cooldown releases SparkWitch's own timer behind the item (2026-10-05). The removal is
`ItemCooldownManager.remove` on the server. For these items it comes from SparkFactionAPI
`/sparkdlc:clearCooldown` (main hand), Wathe's round reset, or SparkTraits dropping a parry lock once its
holder is dead or the round ended. `RoleItemTimerReleaseMixin` runs at TAIL, so a `remove` that SparkTraits cancels at
HEAD (its forced melee floor) releases nothing, and expiry never calls `remove`. `RoleItemCooldownReleases`
then acts by item id:
- White Cane: the `BlindComponent` cane ready tick moves to now; a running window is kept.
- Clock: `ClockReadyAt` moves to now. Both ready ticks stay positive, since a positive tick is the "kit granted" /
  "same round" flag.
- Ceremonial Sword: the 30 s kill cooldown is zeroed.
- Any of the five edible fish: every cooling fish is removed, because any cooling fish refuses all of them.
Other items gate only on the vanilla entry, so the command already clears them fully.
The admin command alone also beats Saint Karma (owner decision, 2026-10-05). `RoleItemCooldownReleases.afterAdminRemove` runs after the
command's `remove` call (an `AdminCooldownClear` listener; it was a mixin wrapping that call while the command lived in another jar). When that call really
cleared the item, `SaintKarmaState` exempts the item for that player until the Karma ends or is inflicted again. The
exemption is transient and never saved. Role mechanics that remove a cooldown (NoellesRoles Catalyst, the Bomber pass)
do not come through the command, so Karma still re-covers those items. SparkTraits lifts its own forced melee floor
for the same command, as an `AdminCooldownClear` listener that runs before the `remove`. Not released: the Black Raven disguise switch, since
the mask never carries an item cooldown.
Saint Karma writes are exact (SparkTraits facade), so Fast Hands or Stimulation no longer leave a
write below the Karma that restarts the slot's bar every tick. The Time Stealer holder's tick rewrites the Clock's
display, exactly through SparkTraits only, whenever it shows more than one tick less than `ClockReadyAt` (for example
after Last Escape halving), so the slot never shows ready while the Clock is refused.

The Abyss Listener (`sparkdlc:abyss_listener`) is a special accomplice. Its own Warden's Shriek renders in the
`gui.sparkdlc.skills` panel (owner decision D13): its `AccompliceVariantHooks.ownSkillIds()` is exactly
`sparkdlc:wardens_shriek`, and no other skill ever shows there for it.
- **Registration.** It is registered right after the Accomplice in `registerOwnRoles` (nothing may follow the
  Insider, so like the Curser it sits mid-list), with the Accomplice's profile (`MoodType.FAKE`, unlimited sprint,
  `canSeeTime(true)`) and `appearanceCondition(context -> false)`, and it follows the Accomplice in the assassin-guess
  order. As a registered `AccompliceVariants` entry it reaches every basic Accomplice rule through
  `WitchFactionRules.isAccompliceLike`; `isAccomplice` stays exact. Its own shop (`AbyssListenerShopService`) is every
  plain Accomplice entry, then the Deep Dark Spore Flask (`sparkdlc:deep_dark_spore_flask`) at 75 coins with no
  stock limit and no purchase cooldown.
- **Skill and mana.** Warden's Shriek (`sparkdlc:wardens_shriek`) is a `WitchSkillDefinition` with an exact-role
  selector, registered right after the Bell Ringer's Echo. The role is in `isRegisteredSkillRole` only for that
  shared skill path; the skills panel reaches it only through its variant hooks (D13). It uses the Grand Witch's mana
  economy through `WitchManaRules.usesGrandWitchManaEconomy` (Grand Witch, exact Abyss Listener, or exact Riftwalker):
  it is a mana role (`isManaRole`), starts at 0 on every assignment (a mid-round promotion included), regenerates 1
  mana every 20 ticks up to the natural cap of 300, and earns 50 mana for a generic kill and 100 for a witch-mana-role
  victim. The Abyss Listener itself never counts as a witch-mana-role victim, so every other role's rewards are
  unchanged. The Grand-Witch-only bonus for an accomplice's kill pays living Grand Witches only, and the Abyss
  Listener's kills feed it. Its mana
  shows in the generic top-right `WitchManaHudRenderer` row (gated by `hasManaSystem`, not by the skills panel) and in
  the bottom-right skill line's "not enough mana" state. While the inventory is open, the skills panel card shows the
  Shriek with its 75-mana cost line, the "not enough mana" pill below 75, the cooldown gauge (60 s, or the 90 s
  initial cooldown), and the NoellesRoles ability key; the card's header mana tail then replaces the top-right mana
  row and the card replaces the bottom-right skill line, as for every panel mana role. A Fire Poker in its hand spends
  its mana like any mana holder's.
- **Suppression.** `AbyssSuppression` (server only) is shared by the shriek, the gun, and the zone:
  - `isParticipantTarget`: playing and alive, not spectating, not creative, not an active Wraith, has a role, not
    SparkTraits Last Stand pending, and not in SparkTraits Last Escape;
  - `isAlly`: the SparkFactionAPI effective faction is `sparkdlc:witch`;
  - `canAffect(actor, target, actionId)`: `isParticipantTarget(target)`, plus `SparkFactionApi.canAffectPlayer` when
    an actor is known. It excludes neither allies nor the actor and has no Vendetta rule, so each caller applies its
    own (only the gun adds Vendetta exact-pair isolation);
  - `hasRealSanity`: mirrors SparkTraits' effective mood type. An active Wraith never has real sanity; otherwise
    Conscience makes it REAL, or else a REAL base role proven not Impostor does. An unknown trait answer never grants
    it;
  - `drainSanity`: Wathe's `setMood(getMood() - amount)`, with no check of its own: Wathe's `setMood` already ignores
    non-REAL targets. A breakdown at −1 is allowed and unattributed;
  - `forceCooldowns`: only SparkFactionAPI `ForcedCooldowns.raiseAll` (exact and monotonic, role skills plus carried
    items), never a cooldown store directly;
  - `addEffect`: not ambient, no particles, icon shown, with the Abyss Listener as `source` so the Wraith
    status-effect rule applies.
- **Warden's Shriek.** Skill assignment applies the initial cooldown `SHRIEK_INITIAL_COOLDOWN_TICKS` (90 s). The shared
  `WitchSkillUseService` gate checks neither the exact role nor the skill block and never spends
  `WitchSkillDefinition.manaCost`. `shriek/WardensShriekService` therefore re-checks the exact role, a running game with
  a living non-spectator caster, and SparkTraits `isRoleSkillBlocked` (any failure refuses with
  `message.sparkdlc.skill.unavailable`), then spends `SHRIEK_MANA_COST` (75) itself; too little mana refuses with
  `message.sparkdlc.skill.not_enough_mana` and costs nothing, like the Death Ray. A paid cast hits every player in the
  caster's world within `SHRIEK_RADIUS` (8 blocks, feet-to-feet 3D distance, inclusive), except the caster, that passes
  `canAffect(caster, target, sparkdlc:abyss_listener_shriek)` and is not an ally; no line of sight is needed. Each
  target gets Slowness II for 5 s, −0.40 sanity, and forced cooldowns of at least 5 s. The cast syncs world event
  `SCULK_SHRIEKS` (3007) at the caster's block, plays a low `ENTITY_WARDEN_ROAR`, records
  `GameRecordManager.recordSkillUse(caster, sparkdlc:wardens_shriek, null, {targets})`, and always returns
  `WitchSkillUseResult.success(SHRIEK_COOLDOWN_TICKS)` (60 s), so the shared cooldown starts even with nobody in range.
  The caster is never told how many were hit.
- **Shriek Gun.** `sparkdlc:shriek_gun` is a plain `Item#use` hitscan on the Taser template, hidden in hand through
  `NoellesHiddenEquipmentRegistry` and never in `wathe:guns`. The client only swings and recoils. Any holder may fire and the
  role is never read (owner rule 2026-10-04, `util/OffMatchUse`). In every mode a spectator, a gun on cooldown, or a
  SparkTraits `blocksWeaponAction` holder is refused. A living, non-spectator, non-Wraith participant of an ACTIVE
  round fires the match shot below; a dead participant or active Wraith is refused. Everyone else (no match,
  STARTING/STOPPING, a lobby player during an ACTIVE match) fires a presentation shot: the `SONIC_BOOM` beam cut only
  at blocks, plus the fire sound; there is no target pick, Seeker seam, push, effect, fall record, or replay line.
  Every fired shot then writes the vanilla `ItemCooldownManager.set(gun, 600)`, hit or miss (Fast Hands applies).
  - The beam is one COLLIDER `world.raycast` from the eye over 12 blocks (closed doors stay solid through
    `RaycastShapeScope`). Candidates are filtered before geometry by
    `AbyssSuppression.canAffect(shooter, c, sparkdlc:abyss_listener_gun)` plus Vendetta exact-pair isolation (allies
    stay eligible), tested against `PlayerHitboxHistory.hitVolumes(…, 0.2)`, and only the first player on the beam is
    hit. A nearer Seeker device absorbs the beam exactly like the Taser, and a miss also breaks the nearest breakable
    device in reach.
  - A hit sets an absolute velocity, the beam's horizontal unit × 2.0 with vertical `max(vy, 0.45)` for a non-ally or
    × 3.0 with `max(vy, 0.2)` for an ally, every axis capped at the ±3.9 sync limit (`velocityModified = true`); every
    push, ally or enemy, is recorded for fall credit. A non-ally with real sanity also loses 0.60 sanity and gets Slowness II
    and Blindness for 2 s and `AbyssSuppression.forceCooldowns(40)`; a non-ally without real sanity is only pushed; an
    ally (`AbyssSuppression.isAlly`) gets Speed III for 2 s.
  - The gun never kills, never sends `GunShootPayload`, and never uses `wathe:gun_shot`. The server draws
    `ParticleTypes.SONIC_BOOM` every block up to the cut point (block, hit player, or the absorbing device, found by
    `SeekerDeviceHits.shriekGunAbsorber` with the break's own ray and `SeekerDamageRules.mayBreak` filter), plays
    `ENTITY_WARDEN_SONIC_BOOM` at the shooter, and records
    `GameRecordManager.recordItemUse(shooter, sparkdlc:shriek_gun, target, {hit, ally})` (`ally` only on a hit).
  - The client crosshair chains one more `@ModifyExpressionValue` on Wathe `CrosshairRenderer.CROSSHAIR`: a ready gun
    in the local player's main hand lights Wathe's target crosshair for any alive, survival, visible player on
    the beam (current boxes), the same for allies and enemies. There is no role gate (owner 2026-11-30: use never
    reads the role), but the hint lights only where the server would fire a match shot (`OffMatchUse.mode` is `MATCH`
    for a playing, living, non-spectator holder): an off-match holder's presentation shot hits nobody and gets no
    hint. It reads only public state, so it reveals nothing.
- **Fall credit.** `FirePokerFallAttributionService` is one train-fall push ledger for every pushing weapon: each record
  stores the pusher, the pushing `Item`, and the window end (`FirePokerRules.FALL_ATTRIBUTION_WINDOW_TICKS`, 200
  ticks), and the latest push wins regardless of weapon. `FirePokerFallKillMixin` still redirects only Wathe's
  fall-death `killPlayer`: a `wathe:fell_out_of_train` death inside the window is credited to the online pusher and
  runs inside `SparkTraitsApi.runWithNonFinalKillWeapon(recordedWeapon, kill)`, with Judge responsibility read
  first as before. The Fire Poker records itself as before; the Shriek Gun records every push, ally or enemy, with
  itself, so anyone it pushes off the train is the Abyss Listener's kill (kill money, mana, replay, attributed death
  for Wraith conversion; a dormant Fiend can die this way). Owner decision D12: a teammate knocked off the train is
  credited too, with its coins and mana.
- **Bound gun.** The gun is never granted from `RoleAssigned`. It is granted by the variant hook
  `afterPromotionCommitted` (after the promotion's shop rebuild) and, for a forced round-start Abyss Listener that has
  no gun yet, in the post-default `ON_FINISH_INITIALIZE` phase `sparkdlc:abyss_listener_finish_initialize` (the
  round is still STARTING, so it reads the role map and dead set directly). Both write `GUN_INITIAL_COOLDOWN_TICKS`
  (1200) through the vanilla `ItemCooldownManager.set`, so SparkTraits Fast Hands applies.
  - Placement is Wathe's `ShopEntry.insertStackInFreeSlot`. With a full hotbar the rightmost non-selected hotbar item
    moves into the slot a removed stray gun vacated (Time Stealer rule; a gun parked in SparkFactionAPI 0.1.5.13+'s
    visible row 27-35 is a stray), else an empty main slot, else an empty offhand, preferring the shown second row
    over hidden storage; with no room at all nothing is placed and the next sweep retries.
  - The gun is bound to its holder's life, never to the role (owner, 2026-11-30: "改为按 USEC/BEAR 的规则：不再从别人
    包里收走，谁持有谁能用"). `mayHold` (playing, alive, and exactly the Abyss Listener) only says whose gun the grants
    and the reconcile serve. A staggered 20-tick sweep covers only match participants
    (`OffMatchUse.isMatchParticipant`: a role in a running ACTIVE/STOPPING match) and does one of three things
    (`AbyssListenerGunSweep.action`): for the living Abyss Listener it keeps exactly one gun (the first hotbar copy,
    else a gun mid-move on the cursor, else a fresh hotbar grant that leaves the per-Item cooldown untouched) and
    removes duplicates and strays (hidden slots, offhand, crafting grid, containers); a participant who is not
    playing and alive (dead, a Wraith) is stripped whatever the role; any other living participant who holds a gun
    (a role change away from the Abyss Listener, a looted or given copy) is left alone: no strip, no grant, no
    dedupe. Everyone else is a free holder whose copy the sweep never strips, grants, or deduplicates.
    `KillPlayer.AFTER` removes the gun unless `SparkTraitsApi.isLastStandDeathIntercepted`; `ResetPlayer` and
    `ON_FINISH_FINALIZE` remove it. There is no creative exemption.
  - The binding matrix (`AbyssListenerInventoryRules`) is the strict `item/BoundItemRules` policy it shares with the
    Time Stealer, Potion Gunner and Wither Gohei rules, keyed on its own `isGun`. Its
    five guards in `mixin/role/witch/abysslistener/` are HEAD, cancellable, and delegation-only:
    `PlayerEntityAbyssListenerGunMixin` (`dropItem(ItemStack,ZZ)`), `ServerPlayerEntityAbyssListenerGunDropMixin`
    (`dropSelectedItem(Z)Z`), `ScreenHandlerAbyssListenerGunMixin` (`internalOnSlotClick`),
    `GameFunctionsAbyssListenerGunDropMixin` (`shouldDropOnDeath` → false), and
    `DecoratedPotBlockAbyssListenerGunMixin` (`onUseWithItem` → `SKIP_DEFAULT_BLOCK_INTERACTION`, so a pot never
    takes the gun and the gun still fires). A `UseEntityCallback` veto in `AbyssListenerLoadout` refuses item frames,
    armor stands and allays, which would otherwise take the gun and let the sweep mint another. These guards hold for
    every holder. A drop path that removed the stack before `dropItem` (cursor drop on close, full-inventory offer)
    loses it; the next sweep restores the living Abyss Listener's gun with its cooldown intact. A living holder whose
    copy no sweep decides (a free holder, or a living participant who is not the Abyss Listener) gets a closing
    screen's cursor gun straight back (`AbyssListenerLoadout.keepRefusedDrop`, placed like a sweep
    grant; with every slot full the displaced hotbar item drops instead), and no other refused drop is handed back, so
    `/give`'s pickup-animation copy never duplicates the gun.
- **Deep Dark Zone terrain.** The zone is a client-only overlay: the server world is never written.
  - A Deep Dark Spore Flask (item and thrown entity) is thrown only in an ACTIVE round by a living, non-creative,
    non-Wraith participant who passes `SparkTraitsApi.blocksWeaponAction`; it has no cooldown, and any holder
    may throw it. On the server it breaks on a block or on a living, survival, non-Wraith player other than its
    thrower; every non-player entity (e.g. Wathe `PlayerBodyEntity` corpses) is transparent. It opens a zone at the
    cell in front of the struck face (a player hit uses the hit-point cell). A landing that converts no block plays
    only the shatter cue and opens no zone (no heartbeat, no standing check).
  - A Riftwalker Rift Gate is the one non-player entity `canHit` accepts (Riftwalker D18,
    `RiftGateProjectileService.isProjectileTarget`): the gate's deflection moves the flask to another gate or reflects
    it, and nothing lands at the gate.
  - One snapshot at landing flood-fills 6-neighbour steps through cells whose entity-less collision shape is empty (open
    doors pass; closed doors and walls stop it) up to Euclidean `ZONE_RADIUS` from the landing cell, and every
    neighbouring block that passes `DeepDarkZoneEligibility` converts: inside the map `playArea`, outside the reset
    template source box, an opaque full cube with a full collision cube, no block entity, MODEL render, luminance 0, no
    redstone power, no properties or only `axis`, not a `FallingBlock`, vanilla slipperiness, velocity, and jump
    multipliers, namespace `minecraft` or `wathe` (never ban `wathe:`: the Harpy floors are Wathe blocks), not in the
    datapack tag `sparkdlc:sculk_conversion_immune` (seeded with `minecraft:magma_block`), and not already deep-dark
    palette (`DeepDarkZoneEligibility.isDeepDarkPalette`: sculk or any block whose id path contains `deepslate`, so
    every deepslate ore, infested and reinforced deepslate included; such blocks are never zone cells). Floors look like
    sculk; other faces hash their position (60 % sculk, the rest deepslate tiles, bricks, or cobbled).
  - Every block converts on the landing tick (owner D14, 2026-10-04: no spread phase; the same tick's
    `END_WORLD_TICK` advance shows the whole zone at once, with one charge burst sampled from centre to rim and one
    spread sound; the first heartbeat follows one interval later) and restores at
    `ZONE_HOLD_TICKS + round(ZONE_RESTORE_TICKS × (1 − d / R))`, so outer blocks restore first (distance clamped to the
    radius; `ZONE_RADIUS` is 10 since D14, was 8).
    `DeepDarkZoneService.isConverted(ServerWorld, BlockPos)` (convert ≤ now < restore in any live zone),
    `hasActiveZones(ServerWorld)`, and `ownersAt(ServerWorld, BlockPos)` read only the in-memory per-world registry.
    Overlapping zones keep one window per zone on a cell whose landing snapshot matches (a union, so the cell restores
    at its last owner's end); a cell whose snapshot differs is replaced, and its stale fake is resent as real.
  - Fake and real states reach only the chunk's trackers as vanilla `ChunkDeltaUpdateS2CPacket`s grouped per section.
    Every tick a section's fakes go to trackers that do not hold them yet (`DeepDarkZoneDelivery`, so a new, returning
    or re-tracking player gets them at once); such a newcomer stays pending and gets them again on every heal tick until
    one comes at least 20 ticks after its first send, because vanilla counts a player as tracking before its chunk data
    may have landed (a chunk that is not post-processed has no trackers). No send re-fakes a cell whose real block no
    longer equals its landing snapshot. Every 20 ticks a heal sweep drops such a cell (compare-and-swap, which stops its
    look and effect) and sends its real state to every tracker; every 100 ticks every tracker gets every fake again
    (owner decision 2026-10-22, was every 20 ticks). Nothing is
    persisted (no NBT, `shouldSave() = false`), so a crash needs no cleanup.
  - The zone restores instantly (real states resent, registry dropped) at `ON_FINISH_INITIALIZE` (stale),
    `ON_WIN_DETERMINED`, `ON_FINISH_FINALIZE` (which also discards flasks in flight), `SERVER_STOPPING`, and on any
    tick whose round is no longer ACTIVE (covers `/stop`); every such restore also clears the exposure of that world's
    players in the same tick. `ServerWorldEvents.UNLOAD` only forgets the registry.
  - Known cosmetic limits: other players' footsteps use the real block's sound (server-played), and a right-click on a
    converted block (or client break prediction) shows the real block to that player for up to 5 s, the full resend
    interval.
- **Standing and exposure.** Standing is checked every `ZONE_CHECK_INTERVAL_TICKS` (5) ticks, only in worlds where
  `DeepDarkZoneService.hasActiveZones`. A player stands on the zone when `AbyssSuppression.isParticipantTarget`,
  `isOnGround()`, and `DeepDarkZoneService.isConverted(world, getSteppingPos())` (the block vanilla uses for the step
  sound). The acting owner is the first thrower from `ownersAt` that is online and still a living participant;
  otherwise there is no actor, so a dead or departed thrower neither stops the zone nor lends it a SparkFactionAPI veto
  or a Wraith-isolated effect source. An ally (`AbyssSuppression.isAlly`) gets Speed III; anyone else that passes
  `AbyssSuppression.canAffect(actor, player, sparkdlc:abyss_listener_zone)` gets Slowness III and
  `AbyssZoneExposureComponent.expose(ZONE_EXPOSURE_TICKS)`. Both effects last `ZONE_EFFECT_REFRESH_TICKS` (2 s) and are
  re-applied only when missing, weaker, or at most half remaining, so they never lapse while standing and end at most
  2 s after stepping off. The standing check never changes blocks, mood, cooldowns, or Wathe's task map.
  - `sparkdlc:abyss_zone_exposure` (player, `NEVER_COPY`, appended right after `sparkdlc:accomplice_variant_round`
    in `custom.cardinal-components`, never
    persisted) holds the remaining exposure ticks. It syncs to its owner only, and only when exposure starts (0 to
    positive) or ends (back to 0); the client prediction stops at one tick, so only the server's zero sync ends it on
    the client. Exposure is cleared at once (zero synced to the owner) on `KillPlayer.AFTER`, `ResetPlayer`,
    `ON_FINISH_FINALIZE`, every instant zone restore (including `ON_WIN_DETERMINED`), and a committed Rift Gate entry,
    so the ×15 drain and the pseudo task stop with the blocks or at the gate; otherwise it runs out within 10 ticks of
    leaving. On entry, `RiftSessionService.begin` calls the public, null-safe `DeepDarkZoneStandingService.clearExposure`
    right after the SPECTATOR switch, never on a refusal or rollback (owner 2026-10-04). `isParticipantTarget` rejects
    spectators, so an occupant is never re-exposed, slowed or sped inside. Zone effects already applied run out (≤ 2 s).
- **Exposed drain.** While exposed (owner-synced, so both sides agree),
  `mixin/role/witch/abysslistener/PlayerMoodComponentAbyssZoneDrainMixin` turns Wathe's per-tick drain
  `if (!tasks.isEmpty()) setMood(mood - tasks.size() * MOOD_DRAIN)` into `(real tasks + 1) × MOOD_DRAIN × 15`
  (operands in `DeepDarkZoneStandingDrain`), also with zero real tasks. It has three `@ModifyExpressionValue` handlers
  on `serverTick` and `clientTick`, each `require = 2`, `allow = 2`, `remap = false`, never `@Redirect`: the ordinal-0
  `Map.isEmpty()` gate, the ordinal-0 `Map.size()` drain operand (`serverTick`'s second `size()` is the next-task timer
  and stays untouched), and the `MOOD_DRAIN` read. The ×15 multiplies with the Bell Ringer Echo ×1.5 on the same
  `MOOD_DRAIN` read (the Bell Ringer mixin is unchanged). No `setMood` call is added, so the SparkTraits and
  SparkStrength `setMood` argument adjusters (SparkStrength pins ordinal 0) still apply. Wathe's REAL gate and
  `setMood` pinning still exempt non-REAL players, and the Wraith HEAD cancel still skips the loop.
- **Pseudo task line.** The exposure task (`task.sparkdlc.abyss_zone_exposure`, 「快离开这里！！！」) is display-only:
  while the local player's synced exposure is set on a confirmed SparkWitch server,
  `client/mixin/hud/MoodRendererTaskTailMixin` draws it as the first line under Wathe's top-left task rows (above
  夏目安安's special-task rows, see `TaskListTail`), blinking between `PSEUDO_TASK_COLOR` and `PSEUDO_TASK_DIM_COLOR` every 10 ticks, and re-targets Wathe's public
  `moodOffset` / `moodTextWidth` so the mood bar sits under it (also with zero real tasks; its `renderers.isEmpty()` bar
  gate counts the line). It is never in Wathe's task map, so it cannot be completed, fires no `TaskComplete`, pays
  nothing, and never affects the Bell Ringer task hold. It is pinned to Wathe 1.5.6 `renderHud`: one `Map.isEmpty()`
  (the bar gate) and two `PUTSTATIC moodTextWidth` (one per branch, after the psycho return and every row draw, before
  the icon and bar). Its fade is static client state: `AbyssListenerClient` settles it every `HudRenderCallback`
  frame, dropping it when Wathe's layout skipped the line since the previous frame (death, round over, psycho, train
  HUD off) while the local player is not exposed, and resets it on every `ClientPlayConnectionEvents` disconnect and
  join, so a stale fade never flashes the line in a new round or on another server.
- **Replay.** `AbyssListenerReplayFormatters`, registered once from `AbyssListenerFeatureService.register()`, formats
  the Shriek Gun record as a hit, an ally launch, or a miss (`replay.item_use.sparkdlc.shriek_gun.hit` / `.ally` /
  `.miss`; the target is named only on a hit) and the flask record with the thrower only
  (`replay.item_use.sparkdlc.deep_dark_spore_flask`). The shriek uses Wathe's default skill line
  `replay.skill.sparkdlc.wardens_shriek`.
- **Item art.** The gun is not a Wathe gun, so its arm keeps the vanilla item pose, and `models/item/shriek_gun.json`
  copies the Taser's whole `display` block, which was solved for that pose. The block holds only while the sprite
  keeps the Taser's geometry: the muzzle points up-left with the barrel at θ = 135°, and grip rows 9–14 cover exactly
  the Taser's grip texels. A redraw with another barrel angle or grip must re-solve the third-person rotation
  (rz = 112 − θ, ry = ±90, mirrored left-hand entries) and move the grip texel to the hand at arm-local
  (−1, 8.5, −0.5). `models/item/deep_dark_spore_flask.json` is a plain `item/generated` icon, which the thrown flask
  also draws through `FlyingItemEntityRenderer`. Both 16×16 placeholder sprites use the role colour `0x0B5E78` and the
  sculk cyan `0x29DFEB`; their generator script `docs/plans/accomplice-sculk/art/L4-item-textures.py` is local and
  ignored.

Potion Gunner state never enters the shared `sparkdlc:player` schema, and the role has no component. It joins the
special-accomplice pool from `PotionGunnerFeatureService`, and its post-promotion hook grants the launcher
(`PotionGunnerLoadoutService.ensureLauncher`, idempotent). It has no witch skill and declares no panel skills (`ownSkillIds()` stays empty), so it renders nothing in the
`gui.sparkdlc.skills` panel; its kit is explained by the launcher and shell tooltips.
- **Loaded shell.** The single loaded shell is the stable CUSTOM_DATA key `LoadedShell` on the launcher
  (`PotionLauncherLoad`). Loading is inventory-only: `PotionLauncherItem.onClicked` takes one shell from the cursor
  on a right-click, refuses a second shell, and unloads onto an empty cursor. Wathe's inventory exposes only the
  hotbar, so both items must sit there. Any free holder or living participant may load, whatever the role; a dead
  participant may not (`PotionGunnerLoadoutService.mayLoad`, synced state on both sides).
- **Bound items.** The launcher and shells follow the Time Stealer bound-item rules (`PotionGunnerInventoryRules`
  plus the five `mixin/role/witch/potiongunner/` HEAD injects, with no creative exemption). They are never dropped, never an
  item entity, never in a container or the offhand, never handed to a world target, and never a death drop: a
  `UseEntityCallback` veto in `PotionGunnerLifecycle` refuses item frames, armor stands and allays, and
  `DecoratedPotBlockPotionGunnerItemMixin` makes a decorated pot answer `SKIP_DEFAULT_BLOCK_INTERACTION`, so the
  sweep never mints a second launcher. They are bound to the holder's life, never to the role (owner, 2026-11-30,
  the USEC rule): every holder is stripped on terminal death (not a SparkTraits-intercepted one), reset and finalize,
  and a staggered 20-tick sweep (`PotionGunnerLifecycle.sweepAction`) strips a participant who is not playing and
  alive, re-grants a living gunner exactly one launcher, and leaves any other living participant's launcher and
  shells alone (no strip, no grant, no dedupe, no surfacing). A role change strips nothing. Both items
  stay visible in hand; the launcher is outside `wathe:guns`.
  - Free holders (owner rule 2026-10-04): the sweep binds only match participants
    (`OffMatchUse.isMatchParticipant`), so it never strips, grants, deduplicates or surfaces anyone else's copies.
    A living free holder's refused drop, and that of a living participant of any role, goes back into the inventory;
    only a participant who is not playing and alive loses it. The reset and finalize strips still apply to everyone
    (Wathe's finalize clears every inventory anyway).
  - A holder's shell is never deleted. A removed duplicate launcher's shell loads the kept launcher or returns
    hotbar-first (the shown second row with SparkFactionAPI 0.1.5.13+, then a hidden slot, else the empty cursor, when
    the hotbar is full); a copy whose shell has nowhere to go stays put. A re-inserted drop keeps any remainder in its
    original stack. Vanilla `/give`'s cosmetic count-1 copy (`util/GiveCommandDropScope`) is only cancelled, never
    re-inserted or emptied, so a give yields exactly the requested launchers or shells and its message keeps the item
    name. With a full hotbar a new launcher, or a kept one in hidden storage, the offhand or armor, goes to
    the shown second row before hidden slots; a launcher in that row still moves into a free hotbar slot.
  - For a living gunner the sweep also
    moves shells from hidden main slots into shown room (same-type stacks first, then empty slots) and
    never displaces another item. Hidden means 9-35, or 9-26 when SparkFactionAPI 0.1.5.13+ shows 27-35: shells the
    player parks in that row stay there, and surfaced shells fill that row before an empty hotbar slot.
- **Scope and fire.** Holding use (main hand only) scopes, client-side only, through the shared `client/scope` module:
  `PotionScopeProfile`, whose provider `PotionGunnerClient.init()` registers once, answers while the local player is
  using the launcher, and the module's view gate adds first person, own camera, no screen and not a spectator. The
  scope therefore follows the player's Scope View (Full-Screen Zoom by default, or Picture-in-Picture), Lens Resolution
  and Scoped Sensitivity, and gets the module's lens picture, rim, scope shadow and first-person held-item hiding (the
  in-wall, underwater and fire overlays still draw); there is no black mask, glint or scope sound. The zoom is a true
  2.7× (owner, 2026-10-08: the real PGO-7, `PotionScopeRules.MAGNIFICATION`): `fovMultiplier()` reads the FOV option
  every frame, `zoomFactor(fov) = 2·atan(tan(fov/2)/2.7)/fov` (0.415 at 70, 0.452 at 90), and the base look scale
  follows it (`sensitivityScale`, the USEC convention: look scale = FOV multiplier). `PotionScopeClient.isScoped()` is
  exactly "the module renders this profile", so the loaded-shell HUD line hides exactly while the lens shows.
  - Reticle (owner, 2026-10-08: the RPG-7's PGO-7, illuminated amber; design spec `A_LIT_SPEC.md`): pure layout in
    `PotionScopeRules.layout`, drawn by `PotionScopeOverlay` in framebuffer px like the USEC reticle (stroke and text
    sizes × round(H/1080)). Every mark is placed by angle through the frame's exact tangent projection about the lens
    centre and, only while a lens composite distorts this frame (`ScopeClient.lensDistorts`: PiP, or Full-Screen Zoom
    without the HUD fallback ring), through the barrel inverse r(1 + k·r⁴) = ρ with
    `ScopeLensGeometry.BARREL_DISTORTION`; everything is clipped to pixel centres within the lens radius − 1.5 px.
    Range rows 70–150 (60 skipped; the centre row "5" is the 0–50 flat zone) are labelled in tens of LINE-OF-SIGHT
    blocks and stay pitch-tracked: each frame re-solves `PotionBallistics.angleBelowSightAtRange`, where the shell first
    reaches that distance from the eye on its per-tick path. Rows are aim lines (coordinator, 2026-10-08): a row is
    dropped only when its line comes within 3 strokes of the previous kept line (`ROW_LINE_CLEAR_PX`); a label that
    would touch the previous one (closer than the digit height + 2 strokes, `ROW_CLEAR_PX`) is left out while its line
    stays, except the doubled "10", which wins over its neighbours (rows bunch up at steep pitches and wide FOVs). The
    lead grid (columns every 20 mrad = 1 block/s, 5 a side, 4 if 5 do not fit, columns 3 and 4 heavy) ends at the
    doubled 100 row; deeper rows hang short on the cant line, and one whose label would touch the number line is
    dropped. A PGO-7 rangefinder for a 1.8-block player (heights atan(1.8/D), labels 5/8/10/12/15) sits under the
    grid; its first tick is chosen at pitch 0 and kept, so it never jumps with pitch. All fits use ρ ≤ 0.90. Paint
    (no glow): a dark key ring, then amber `0xFFFFC860` strokes and digits, no black fill. The strokes' 55 % key
    covers a pixel once through GUI depth order (the GUI layer keeps its quad order; each key quad sits a little
    farther, in negative z inside the crosshair layer); the digits' outline is opaque, because the text layer
    re-sorts its quads. The layout is cached until pitch, FOV, size or distortion changes. The loaded shell (swatch
    and name in its colour, or the empty text) sits at the lens's upper right (right edge 0.60 R, top 0.66 R), shrunk
    only when too narrow.
  - Fire: left-click sends `sparkdlc:fire_potion_launcher` (yaw and pitch at the press, tolerant codec),
    one shot per fresh press. Only an attack press edge drained in `MinecraftClient#handleInputEvents` while the
    launcher is in the main hand fires, scoped or not; `doAttack` and held-attack block breaking are only swallowed, and keyboard
    auto-repeat is ignored until the key is physically released. So a key held through a slot switch or past the end
    of a stun, Seeker or Kidnapper key lock never fires (`client/role/witch/potiongunner/PotionFireInput`, `PotionFireLatch`).
    The client's aim is trusted for direction only (Death Ray precedent); there is no server aim cone.
    AXMC parity (2026-10-09): on macOS `PotionLauncherMacControlClickMixin` keeps a Ctrl + left press with the
    launcher in the main hand (no screen) a left press, uncounted (releases stay vanilla's; `client/input`), so a
    sprinting click fires instead of scoping, and `requestFire` first flushes a same-tick hotbar slot
    (`client/mixin/input/SelectedSlotFlushInvoker`), which the server would otherwise refuse as not holding.
  - Use never checks the role (owner rule 2026-10-04, `util/OffMatchUse`). The server re-checks, in order: the
    shot's mode (a dead participant of an `ACTIVE` round is refused), launcher in the main hand, not a spectator, not
    stunned, no Seeker session, no SparkTraits weapon block, the 20-tick launcher cooldown, and a loaded shell.
  - A living participant of a round that is exactly `ACTIVE` fires a match shot, whatever its role (a non-gunner
    keeps a launcher it holds; only the +15 hit reward stays with the Potion Gunner). Anyone else (no match, `STARTING`, `STOPPING` once the winner is decided, or a lobby
    player during an `ACTIVE` match) fires a presentation shot: it consumes the shell, cools down and sounds like
    any shot, but its backblast and burst play only sound and particles, it breaks no Seeker device, and it records
    no replay line.
  - The payload is also on the stun and Seeker-session deny lists.
- **Third-person pose.** `client/mixin/role/witch/potiongunner/PotionLauncherArmPoseMixin` (priority 1600, the USEC rifle's
  pattern) gives the hand whose shown stack is the launcher `CROSSBOW_HOLD`, both arms, hip or scoped (the plan's
  two-handed carry; the launcher's third-person display transform is fitted to it). The shown stack is the single
  `getStackInHand` result after Wathe's held-item substitution, read by a `@ModifyVariable` at the STORE of vanilla's
  only `ItemStack` local into a `@Share` flag.
  - The answer comes from a `@WrapMethod` on `getArmPose`, inside the Blind gate's priority-2000 wrapper (Blind
    viewers still get EMPTY) and outside two cancellable TAIL injects: Wathe's bat pose (priority 1000) and
    NoellesRoles' Jester Moment pose (priority 1500). The launcher's use action is NONE, so vanilla always ends at the
    final `return ITEM`, where a `@ModifyReturnValue(RETURN)` is not woven next to those injects; the old hook never
    fired in game.
  - Only vanilla's plain `ITEM` answer becomes `CROSSBOW_HOLD`; an inner pose is kept. Owner, 2026-10-08: during a
    viewer's Jester Moment the Jester pose wins, since NoellesRoles then draws a bat in that hand
    (`JesterMomentHeldItemMixin`) and CROSSBOW_CHARGE, so the gunner looks like everyone else.
- **Flight.** The shell is a role-owned `ThrownItemEntity`, never Wathe's grenade, and it is never saved. While the
  path length from its synced launch point at the start of a tick is below 50 blocks, it moves straight at
  2.5 blocks/tick with no drag or gravity (`PotionShellFlight.isFlatTick`, snapped to the 2.5-block step).
  - After that, vanilla thrown physics apply.
  - The scope's range rows use the same predicate (`PotionBallistics`).
  - The shell bursts on the first block, closed door, or player its blast could catch, on a Seeker device in its
    path, or after 100 ticks (99 moves). It passes through Wathe corpses (`PlayerBodyEntity`), spectators, creative and
    Wathe-dead players (Wraiths) on both sides, and SparkTraits Last Escape players on the server only.
  - Players are lag-compensated on the server, because the gunner sees them a view delay late. Right after the Seeker
    sweep, each tick's path is also tested against every player's view-delayed volumes
    (`PlayerHitboxHistory.projectileHitVolumes`, 0.3 margin like vanilla).
    - Those volumes stop at the first jump (teleport, gate exit) and at the first spectator, creative or Last Escape
      sample (Rift Gate occupants, swallowed or dead players).
    - Entry follows `HitscanLagRules.laggedEntrySquared` (shared with the Mini Wither skull). A path that starts
      inside the margin still hits on entering the real box, and a start inside the real box counts once the shell
      has moved, never at the muzzle. Vanilla's ray misses both.
    - The gunner is never rewound. Only players that the shell's `canHit` and SparkFactionAPI's
      `sparkdlc:projectile` action accept count, as for vanilla.
    - The hit wins only when it is strictly nearer than vanilla's own collision
      (`PotionShellFlight.lagCompensatedHitFirst`), so blocks, doors and Rift Gates still shield a player.
    - It bursts on the player's current body (`PotionShellEntity.bodyBurst`: the axis, else the entered face) when
      the blast's line of sight reaches it from the rewound entry point, else at that entry point.
  - A Riftwalker Rift Gate never bursts it (Riftwalker D18): the gate's deflection moves it to another gate or reflects
    it. On a flat tick the shell keeps the gate's exit velocity (`onDeflected`) and re-bases its launch point behind the
    new position (`PotionShellFlight.flatPathAfterTick`), so the path length carries over the jump: still 20 flat ticks
    in total, and the lifetime is unchanged. A Seeker device in the same tick's path still bursts it first.
  - Once the round leaves `ACTIVE`, a match shell still in flight is discarded without exploding, and its
    detonation also requires `ACTIVE`, so no kill, gold or bounty lands after the result. A presentation shell flies
    the same, ignores the round status and skips the Seeker sweep. Finalize discards any shell left.
- **In-flight model.** The flying shell draws a 3D model, never the item sprite
  (`client/role/witch/potiongunner/PotionShellEntityRenderer`, presentation only), through the shared
  `client/render/entity/ProjectileModels` seam. `PotionShellModels` registers once, from `PotionGunnerClient.init()`, one
  textures-only child per `PotionShellType` (`item/projectile/potion_shell_<key>`, a 64×64 sheet coloured from that
  type's item sprite) of the shared geometry `item/projectile/potion_shell` (14 px, nose north, four-fold symmetric:
  fuse, glass warhead bulb, steel neck, band, cross fins, nozzle), plus the type-agnostic nozzle glow
  `item/projectile/potion_shell_flare`. No face uses a UV `rotation`; each region is painted in its face's default
  orientation.
  - The model follows the synced stack (`renderType()`, TR when it is not a shell), sits at the box centre, faces the
    client velocity (the vanilla projectile yaw/pitch when the velocity is zero), rolls 30° per tick clockwise seen
    from behind (`PotionShellModelPose`), and is scaled 0.75.
  - The body is entity cutout no-cull at the entity's light; the glow is the additive eyes layer at full bright (no
    depth write). The body must stay on an immediate layer: `getEntityCutout(BLOCK_ATLAS)` is a fixed entity buffer
    drawn after every entity, so it would paint over the glow. Like vanilla `FlyingItemEntityRenderer`, nothing (label included) is drawn while `age < 2` and the camera's
    focused entity is within 3.5 blocks.
  - The in-hand and GUI icons stay the flat `*_shell` sprites.
- **Blast.** It uses the grenade presentation; a presentation shell stops there (no Seeker device, target, effect, Judge
  attribution or reward). A shell that hits a body (vanilla or lag-compensated) bursts on that body's vertical axis at
  the entry height (`PotionBlastGeometry.bodyImpact`, 2026-10-30) when no block lies between the entered face and the
  axis, else on the face as before (a seated player's axis can be inside the stool or couch, and furniture still
  blocks): the flat-crowd probe showed a front-face centre reached only 2.2 blocks behind the struck player, where the
  rest of a crowd stands. The area is an N×N×N cube around the impact that any part of the body overlaps (box faces
  within N/2 on every axis, 2026-10-30; it was the feet point horizontally): N is 5 for GW-DK, 7 for GW-AC, 3 for
  GW-MR and 10 for TR (owner 2026-12-05, "爆炸范围扩大到半径为 5"; 9 from owner 2026-11-30, "炸的范围不知道为什么奇小无比";
  5 until then). Cover is
  `PotionBlastCover`, the grenades' hardness rays in cube form (Blast cover under Runtime Invariants), for all four
  shells since owner 2026-11-30 (TR together with its new size; GW-DK, GW-AC and GW-MR by "剩下三种弹也改成手雷一样的
  射线"): the ray from the blast centre to the feet + 0.1, the body centre or the eyes may add, inside blocks, at most
  N/2 minus `PotionBlastRings.cubeDistance` (the Chebyshev distance from the centre to the body's box), so furniture
  and other soft blocks only shorten the reach, while unbreakable blocks (the train's walls, doors and windows),
  hardness 5 or more and unloaded chunks stop it. Until then every shell needed line of sight, a clear COLLIDER
  segment to one of those three points (furniture and walls blocked; owner 2026-10-30). Where a body hit bursts
  (`bodyBurst`, above) still goes by clear segments for every shell. No shell catches spectators, Wathe-dead
  players, or SparkTraits Last Escape players. Falloff comes in rings by horizontal Chebyshev distance
  (`PotionBlastRings`: 5 → 100/67/33%, 7 → 100/75/50/25%, 3 → 100/50%; a 10 cube has rings 0-4, which TR, a kill,
  never reads).
  - Seeker devices break in the sphere of radius N/2 (`PotionBlastRings.half`, 5 for TR) that the shared blast cover
    reaches, and the BEAR smoke hole (`RangedSmokeCarve.blast`) has the same radius.
  - GW-DK, GW-AC and GW-MR skip the witch faction (effective faction, unknown fails closed) and the gunner.
  - TR keeps everyone, the gunner and witch allies included.
  - While the gunner is online, every non-self target also needs the gunner's `canAffectPlayer`, Vendetta isolation
    and exact-pair approval; an offline gunner vetoes nobody, and the faction filter still applies.
  - Effects run inside `JudgeKillAttribution.runWith` for the gunner.
  - +15 gold per caught player who is neither an ally nor the gunner, paid only to an online, living, non-spectator
    gunner who is still exactly the Potion Gunner after the effect. A gunner inside a Rift Gate counts as a
    non-spectator here (an alive spectator, Riftwalker D3; owner 2026-10-04, `PotionBlastRewards.notSpectating`).
- **Effects.**
  - GW-DK: Blindness + Slowness II for up to 7 s.
  - GW-MR: up to 150 coins taken and destroyed, never below 0.
  - GW-AC: every `ForcedCooldowns.slots` entry with a known nominal is extended by `ceil(nominal × 20% × falloff)`.
  - TR: an ordinary, non-forced `killPlayer` with `sparkdlc:potion_shell` (the gunner's own death has no killer and
    comes last). A survivor gets Blindness, Slowness II and 3 s of harmless burning. Prophecy group: Explosion.
    In health mode a target the body-health pool covers is not killed outright: the blast's rays inside the cube land
    on the body parts they strike as one hit, 5 vanilla points a ray (`PotionGunnerRules.TR_RAY_DAMAGE`), and the
    same kill runs only if that is lethal (Blasts in health mode under Runtime Invariants); a wounded target is a
    survivor and gets the fallback.
  - The harmless burn is a global `ServerLivingEntityEvents.ALLOW_DAMAGE` listener that vetoes fire damage only
    while a player holds an owned burn window (`PotionShellBurn`, server-only, never saved).
  - Kill bounties follow the normal faction rules; an ally kill still pays the SparkFactionAPI direct-kill reward
    (owner decision).
- **Backblast.** Every launched match shot also makes one ordinary, non-forced kill attempt with
  `sparkdlc:potion_backblast` on the nearest player in a 4-block lane straight behind the gunner; a presentation
  shot vents only the flame and sound. The lane follows the shot's yaw only: it runs
  horizontally from the eye whatever the pitch (half-width 0.5, clipped at the first block or door, line of sight),
  and only a player whose box centre lies behind the gunner counts. Any faction is hit, never the gunner, and never a
  vetoed or Last Escape player. The kill runs inside `JudgeKillAttribution.runWith` for the gunner. Prophecy group:
  Explosion, like the TR shell.
  - It is nearest-wins against Seeker devices with one measure: the player's distance is taken on the real box, and
    only a device strictly nearer absorbs it; a tie goes to the player (`SeekerDeviceHits.onPotionBackblast`).
  - It has no fallback effects and no reward.

The Riftwalker (`sparkdlc:riftwalker`, 隙行者) is a special accomplice whose Rift Gates (`sparkdlc:rift_gate`) let
witches hide in a gate and hop between gates (Dn/Cn: owner decisions, 2026-10-02). Numbers live in `RiftwalkerRules`;
`RiftGateUser`/`RiftGateUsers` classify gate users by RAW role (never the Black Raven acting role): Riftwalker, then
witch faction (effective `sparkdlc:witch`), Murderous Witch, Apprentice Witch. The server decides every outcome; the
client renders and sends requests. Its `gui.sparkdlc.skills` panel shows only `sparkdlc:witches_sabbath`
(`ownSkillIds()`).
- **Registration and shop.** Pool entry after `accomplice` in `SparkDlcRoleRegistry` (behind the Abyss Listener and
  the Potion Gunner, before the Wind Spirit; the assassin-guess order is the same), never drawn; exact-role
  gates `isRegisteredSkillRole`, `WitchManaRules.isManaRole` and `usesGrandWitchManaEconomy` (the Grand Witch
  economy, starting at 0, D7). `RiftwalkerShopService` appends `sparkdlc_rift_gate` (50 mana, charged in `onBuy`;
  label in `ShopCurrencyTexts`, a light purple mana price on Wathe's tag through `ShopCurrencyPriceMixin`) to the
  plain Accomplice entries.
- **State and packets.** `sparkdlc:rift_session` (player, `NEVER_COPY`, owner-only sync, never persisted) and
  `sparkdlc:rift_gates` (world, server-only). C2S `rift_hop`, `rift_exit`, `rift_gate_close`,
  `rift_gate_console_request` and S2C `rift_gate_console` are registered by `net/RiftwalkerNetworking`; the Control
  Expert stun and Seeker session guards also drop `rift_hop` and `rift_gate_close`, never `rift_exit`.
- **Gates** (`gate/`). `RiftGatePlacementService.tryPlace` (any living holder since 2026-11-30: use never reads the
  role; ACTIVE round, not Kidnapper-controlled, C16) floor-snaps at the feet facing the yaw; the 1×2 standing cell in
  front (`RiftGatePlacementRules.frontCell`) must be block-free, so no gate faces a wall as a dead exit (C15); ≥ 3.0 from
  other gates, clear of Seeker devices and `RiftGateNeighbourRules`. Of the Wathe play area only its fall line
  counts, base ≥ `playArea.minY` (`RiftGatePlacementRules.aboveFallLine`; owner 2026-10-05: server play areas
  refused every Harpy Express spot), and there is no height cap (owner 2026-10-06: the old y 148 cull cap refused
  every 星穹列车 spot). A refusal is free; a placement starts a 1 s item cooldown (N-2). Bought gates merge into the first gate stack of a shown slot, hotbar then second row (F-5).
  `RiftGateEntity` is an unsaved, indestructible, facing-rotated 1×2×0.25 slab; gates are unlimited (D4).
  Owner 2026-11-30: whoever holds a Rift Gate can place it (Ragpicker loot, kept inventory, `/give`); the gate joins
  the same world registry under the placer's UUID. Travelling through gates (`RiftGateUsers`) and the tablet console
  stay with the witch roles, and a non-witch placement makes no Magic Resonance.
  `RiftGateRegistry` is the only writer: per-round numbers never reused (C9), number order = hop ring, a level-31 chunk
  ticket per gate, `repair` respawns a lost entity, `close` ends in `RiftSessionService.onGateRemoved`.
  `RiftGateLifecycle` sweeps silently at round edges and has no death or role listener, so gates outlive their placer.
- **Session entry** (`session/RiftSessionService.tryEnter`, right-click, D2; order in `RiftSessionRules.entryDenial`).
  Non-users are refused silently; held players are refused (Taotie, Last Stand, Last Escape, Kidnapper, Control Expert
  stun, Seeker session, foreign camera, and per C10 a Hunter-trap root or SparkStrength capture stun, read by
  `RiftwalkerStatusProbes`, a direct read of SparkStrength's component since the fusion); then reach
  3.0, cooldown, and the fee last (Apprentice and Murderous Witches pay 100 mana per entry, hops free, C1). Stay
  30/20/15/10 s (Riftwalker/faction/Murderous/Apprentice, D5b); re-entry cooldown 30 s Riftwalker, 45 s others, after
  any exit but round end (D14), a session server tick untouched by `ForcedCooldowns` and auras (C3).
- **Session body.** An occupant is an ALIVE SPECTATOR held at the gate anchor (D3). Entry syncs `inside` before
  `changeGameMode(SPECTATOR)`; every exit restores the mode before syncing `inside=false`. Only a living release
  restores the recorded ADVENTURE/SURVIVAL mode (`RiftSessionRules.mayRestoreMode`); DIED, INTERCEPTED, DISCONNECTED and
  ROUND_END only clear state. The tick snaps drift back, ends as BODY_MOVED only after a foreign teleport beyond √2, and
  force-exits at the CURRENT gate on stay expiry (C2) or gate close (C3). A "moved too quickly" reset issued during the
  occupant's own move packet is snapped back to the anchor, never BODY_MOVED (B-1, `RiftSessionNetworkHandlerMixin`).
  Exit cells must be reachable from the gate by a block-free sweep of the standing body (B-2,
  `RiftExitSearch.sweptBody`; the pre-entry position is exempt); of the play area they keep only Wathe's fall line,
  feet ≥ `playArea.minY` (`RiftExitSafety.insideBounds`, matching the placement rule above). Hops wrap (`RiftHopRing`, 10-tick throttle, D11).
- **Session guards.** `mixin/role/witch/riftwalker/RiftSessionPayloadGuardMixin` drops `RiftSessionRules.BLOCKED_WHILE_INSIDE`;
  `RiftSessionGuards` fails use/attack callbacks and the shop; `RiftSessionNetworkHandlerMixin` and
  `RiftSessionPlayerMixin` close spectator teleport and possession; `voice/SparkDlcVoiceChatPlugin` mutes occupants.
  `session/RiftSessionAffectPolicy` (SFA `PlayerAffectPolicy`, fails closed) denies every action on an occupant except
  `RiftSessionRules.AFFECT_ALLOWED_ON_OCCUPANT`: `noellesroles:swapper` (the crush below), `wathe:poison` (D3), and the
  piercing terminal kills `sparkdlc:bell_toll` and `sparkdlc:time_stolen` (C13). `BellTollService.isTarget` admits
  occupants next to participants (C16); the kill drops the body at the gate and ends the session as DIED.
  Wathe's `isPlayerPlayingAndAlive` ignores the game mode, so a targeter that never asks SFA must skip spectators
  itself. Spectators are transparent (never a target, never a shield) to:
  - the Black Raven Feather Blade aim (`BlackRavenTargeting.findAimedPlayer`);
  - the shared aim `GrandWitchTargeting.findTarget`, used by Witch Factor and Emma;
  - its client hint mirror, `client/role/civilian/emma/EmmaClientTargeting`;
  - the Curser's 8-block confusion (`CurserFeatureService.use`; occupants alone read as "no target", no cooldown);
  - the Orthopedist aim and validator (`OrthopedistTargeting`) and its HUD hint (`client/hud/OrthopedistHudRenderer`);
  - the Guardian Angel aim and validator (`GuardianAngelTargeting`, `GuardianAngelRules.canTarget` takes a
    `targetSpectator` flag) and its HUD preview (`client/role/civilian/guardianangel/GuardianAngelTargetingPreview`).

  These use a spectator test, never SFA `canAffectPlayer`: the Curser and Guardian Angel casters are active Wraiths,
  which it denies outright. So an occupant is never marked, cursed, bone-set or newly shielded, and an
  occupied gate no longer fails an aim at the player behind it. The test covers every Wathe-alive spectator, so
  NoellesRoles Taotie-swallowed players and SparkTraits Last Stand / Depression holds are skipped the same way.
  `HolyFlashComponent` keeps a flash while `isInside`, so entering a gate never cleanses it
  (audit fixes, 2026-10-03). Deep Dark Zone exposure is the opposite: a committed entry clears it at once
  (`DeepDarkZoneStandingService.clearExposure`). A Potion Gunner inside a gate still earns its shell's hit reward.
  Both are owner picks from 2026-10-04.
- **Session client.** `client/role/witch/riftwalker/session/RiftSessionClient` sends only `rift_hop`/`rift_exit` and never predicts
  entry or exit; `client/mixin/riftwalker/RiftSession*Mixin` pass only `RiftSessionInputRules.ALLOWED_KEYS` (sneak, A/D,
  player list, screenshot, fullscreen, voice chat, instinct), hide the hand and force a crosshair MISS; A/D, scroll or
  1/2 + use hop, a fresh Shift exits. `RiftGrayscaleFilter` (private `PostEffectProcessor`) re-composites outlines so
  instinct colours stay (D10); `RiftSessionHud` draws ←/→, `#gate · n/m` and the stay seconds (red from 5 s, C2).
  An occupant keeps its own living-role instinct outlines: `WitchFactionRules` / `MurderousWitchRules`
  `shouldUseCustomInstinctHighlight` key on Wathe-alive only (a null answer would reach SparkFactionAPI's
  role-revealing faction-colour fallback), Obscure/Fear still apply, and the Wraith reveal (`WraithViewerRules`) and
  the glimmering-Fisher outline exemption (`FisherGlimmerInstinctHooks`) belong to Wathe-dead spectators only. The
  factor fallback (`WitchFactorClientHooks`) still stays off for any spectator. When `WitchInstinctPolicy` gives a
  Witch-faction viewer no Witch instinct (an ineligible Curser, or a member that is not Wathe-alive), it answers a
  skip at the ordinary Witch priority for player targets (`WitchFactionRules.shouldSkipUnansweredViewer`), never null;
  only a Wathe-dead spectator keeps null for Wathe's spectator colours (2026-11-04).
- **Melee.** A gate keeps `canHit()` only for the right-click entry and never shields a player behind it (client only;
  the server never re-raycasts melee). The client `RiftGateEntity.interact` returns PASS unless the local player could
  enter now (B-6, `RiftSessionService.claimsRightClick`), so a held item still fires.
  `client/mixin/role/witch/riftwalker/RiftGateCrosshairMixin` ANDs the crosshair predicate in `findCrosshairTarget` so non-users
  (and foreign cameras) ignore gates, and `RiftGateAttackMixin` (WrapOperation on `doAttack`'s `attackEntity`) re-picks
  a gate user's left-click on a gate without gates and hits what is behind it, or sends nothing. Classification and
  rules: `client/role/witch/riftwalker/gate/RiftGateCrosshairClient` / `RiftGateCrosshairRules`.
- **Projectiles** (`projectile/RiftGateProjectileService`, vanilla deflection seam). Any projectile, pearls included
  (D8, C5), moves to the front of a random other gate with rotated velocity, else reflects at full speed; at most 3
  passes. The NR throwing axe uses `mixin/role/witch/riftwalker/RiftThrowingAxeMixin`, the SparkStrength M67 `RiftGateM67Sweep`
  (matched by the registered type `SparkDlcEntities.m67()`). Hitscan ignores gates; a custom player-only `canHit` must accept gates via `isProjectileTarget`.
  D18: the Abyss Listener flask does so (`DeepDarkSporeFlaskEntity.canHit`), and the Potion Gunner shell, which every
  non-player entity already stops, keeps the gate's exit velocity and its flat-range path length across a pass
  (`PotionShellEntity.onDeflected`).
  `mixin/role/witch/riftwalker/RiftProjectileDeflectionMixin` keeps a gate deflection from flipping pickup to ALLOWED and from
  being remembered as `lastDeflectedEntity`; destinations must pass `RiftProjectileExitRules` (ticking exit/start, box
  clear of blocks, clear line), else another gate or reflect.
- **Witches' Sabbath** (`sabbath/WitchesSabbathService.use`; 150 mana, instant, 30 s cooldown after a
  successful cast, none at round start; owner 2026-10-05, replacing D6's "no cooldown"). A free,
  non-capture-stunned Riftwalker outside a gate pulls each living teammate whose effective faction is exactly
  `sparkdlc:witch` (C6) to a safe spot (`WitchesSabbathLandingPlan`, never on a live Hunter trap), skipping those
  inside a gate, swallowed, in Last Stand/Last Escape, Kidnapper-controlled, or SFA-vetoed
  (`sparkdlc:riftwalker_sabbath`). Control-Expert-stunned, Hunter-rooted and SparkStrength capture-stunned teammates
  are pulled and stay held at the landing spot (D19, superseding C10's Sabbath half and M-2): the stun and the root
  anchor no position, and `RiftwalkerStatusProbes.relockCaptureStun` calls SparkStrength's `stun(1)` (keeps the
  remaining ticks, re-locks at the current position) right after the teleport, so no captured teammate is ever
  skipped. A pulled Grand Witch's ceremonial-sword dash is cancelled. No target or no
  space costs nothing, the mana is refunded when nobody moved, and a caster in a doorway gets its own refusal (N-5).
- **Presentation** (`client/role/witch/riftwalker/gate/`). `RiftGateEntityRenderer` draws model B (`RiftGateModels`) full-bright
  for everyone, skipping the gate around an occupant's camera; `RiftGateClientEffects` adds sparse particles;
  `RiftGateInstinctHooks` (D9) outlines every gate through walls for living Grand Witch and accomplice-like viewers on
  instinct.
- **Tablet console** (D12, D16, C9). A living Riftwalker using `sparkdlc:tablet` (registry id only) from the hotbar
  gets `client/role/witch/riftwalker/tablet/RiftGateConsoleOpener` (a Seeker-opener copy; 「魔女网络」 returns to SparkStrength).
  `tablet/RiftGateConsoleService` re-validates every request, lists fixed `#n`, distance, direction and occupant names
  (D16), and closes through `RiftGateRegistry.close(CONSOLE)` after two clicks (`RiftGateCloseConfirm`); no close-all.
- **Rift Gate Remover** (`sparkdlc:rift_gate_remover`, 传送门清除工具, owner 2026-10-05). An operator tool listed only
  in vanilla's Operator Utilities tab (`SparkDlcItemGroups.operatorOnlyItems`, kept out of the SparkWitch tab).
  `gate/RiftGateRemoverService` checks `SparkDlcPermissions.ITEM_RIFT_GATE_REMOVER` (op level 2 by default), picks
  the gate on the look ray within 24 blocks (stopped by block outlines), and closes it through
  `RiftGateRegistry.close(ADMIN)`: occupants are released at the gate with no re-entry cooldown, also when a blocked
  first release is retried by the tick (`RiftSessionComponent.pendingCloseReason`, server-only). Works in any round
  state, for any role. `RiftGateEntity.interact` passes for a hand holding it, and `RiftGateCrosshairClient` keeps gates
  targetable while it is ready in the clicking hand (`RiftGateRemoverItem.isReadyIn`: main hand, or off-hand behind an
  empty main hand), so the click reaches the tool, not a gate entry or a block behind the gate.
- **Swapper crush** (D13, C4, C7, C8). `mixin/role/witch/riftwalker/RiftSwapperCrushMixin` (HEAD on NR's Swapper handler,
  `require = 1`, priority 1100 so SFA and SparkTraits guards decide first) calls `swapper/RiftSwapperCrushService`: if
  either target is inside a gate the swap is cancelled and the Swapper is killed on a safe cell in front of the gate
  (`RiftSwapperBodyCell`, one block out first, in sight of the gate by a COLLIDER ray, M-4); any other spectator
  target, dead or alive, cancels silently (M-3).
  `client/mixin/role/witch/riftwalker/RiftSwapperWidgetMixin` (C7, pinned in `verifyUpstreamMixinSelectors`) lets the Swapper pick an
  untracked, Wathe-alive spectator. Third owner-approved exception: `sparkdlc:portal_crushed` is a forced, terminal,
  killer-less environmental kill, registered as SparkTraits-terminal on `SERVER_STARTING` like `bell_toll` (the Swapper
  may still become a Wraith, D17). Its Prophecy group is Supernatural, and a correct guess reveals no killer. Its
  victim is always the Swapper, so the Saint and dormant-Fiend guards need no
  opt-out; a vetoed kill (older SparkTraits) moves the Swapper back with NR's 60 s cooldown.
- **Cross-mod seams.** SparkTraits only through existing bridges, failing closed: `isKillerInteractionBlocked`,
  `isRoleSkillBlocked`, `isLastEscapeActive`, `registerTerminalDeathReason` (`SparkTraitsApi`),
  `isLastStandPending` (`SparkTraitsApi`), `isLastStandDeathIntercepted` (`SparkTraitsApi`).
  SparkStrength's tablet, M67 and `sparkdlc:engineer_stunned` are referenced directly. SparkTraits
  `feat/accomplice-riftwalker-support` adds the Riftwalker to its five hard-coded accomplice id sets.
- **Gaps and tests.** Open owner calls:
  - C11: the NR Pathogen can still infect an occupant within 3 blocks (non-lethal).
  - Found by the 2026-10-04 audit:
    - A Potion Gunner inside a gate breaks no Seeker devices with a landing or in-flight shell
      (`SeekerDamageRules.mayBreak` requires a non-spectator participant), while an offline gunner's landing shell
      breaks them.
    - A Guardian Angel shield cast before entry lasts up to 10 s inside the gate. It blocks the D3 `wathe:poison` death,
      and its block sound plays at the gate.
    - Witch Maiden Focused Footsteps (`FocusedFootstepsSkillService`) takes a client-sent target with no spectator or
      SFA check, so it reaches an occupant: hidden mood drain, forced sprint and forward input for up to 30 s.
    - Black Raven mark settlement (`BlackRavenMarkRuntime`) kills a marked occupant when the marker is offline (no
      killer, so the SFA guard is skipped) and drops the body at the gate. With the marker online, SFA refuses the
      kill and the mark is lost.
    - The Apprentice Healing aura (`HealingAbility.applyPulse`) still raises an innocent occupant's mood, and an
      Apprentice inside a gate keeps pulsing from the anchor.
  - Left unchanged on 2026-10-04, when the owner picked only the other audit items for fixing:
    - Grand Witch Fear pulses, Blindness and Heaviness (`GrandWitchSpellService`) still reach Apprentice and Murderous
      Witch occupants.
    - A pending Emma backlash, a forced kill with no killer, still kills an occupant.

  Local tests: `role/witch/riftwalker/` and `client/role/witch/riftwalker/` under `src/test/java/dev/caecorthus/sparkdlc/`. The
  audit guards above are pinned by `session/RiftOccupantTargeterGuardsContractTest` and
  `session/RiftOccupantWraithAimGuardsContractTest`, the in-gate Potion Gunner reward by
  `roles/witch/potiongunner/shell/PotionGunnerRiftRewardContractTest`, and the exposure clear by
  `roles/witch/abysslistener/zone/AbyssZoneExposureRiftEntryContractTest`.

Active Wraiths do not absorb name-tag raycasts they are hidden from.
`client/render/WraithNameTagPassThrough` owns the presentation rule: a player
whose synced Wraith state is active is skipped when
`WraithViewerRules.shouldHideFromOrdinaryViewer` hides it. Wathe-dead spectators
(not a living Rift Gate occupant), killers viewing the promoted Saboteur, the
witch faction viewing the promoted Curser, and the bound killer viewing its
Vendetta keep selecting it.

`WraithViewerRules.shouldRevealCurserToWitch` is the one rule for the witch
faction (`WitchFactionRules.isWitchFactionMember` viewer) seeing the promoted
Curser. `shouldHideFromOrdinaryViewer` excludes it, so the witch faction sees the
Curser's held items and name tag, `WraithEntityInvisibilityMixin` shows its body
translucent, and `WraithWatheHighlightMixin` gives it an always-on outline in the
Curser's role colour (no instinct key) that the final `WraithMinecraftClientMixin`
`hasOutline` veto no longer cancels. Aim pass-through is unchanged: a witch's aim
still passes through the Curser.
`client/mixin/role/special/wraith/WraithNameTagRaycastMixin` narrows only the predicate of the first
(player) `ProjectileUtil.getCollision` in Wathe's `RoleNameRenderer.renderHud`;
`WitchCohortRoleNameMixin` and `InsiderCohortRoleNameMixin` apply the same filter
to their own raycasts so their labels follow the tagged player.

SparkDLC fusion note (2026-11-19): SparkTraits now always ships in the same jar, so the SparkWitch bridges
to it (`compat/SparkTraits*Bridge`, the role-owned probes and the client instinct hooks) call the public
`SparkTraitsApi` facade directly instead of through reflection and no longer gate on the `sparktraits` mod id.
The facade-only boundary below is unchanged. Where the following paragraphs and the role sections describe an
absent, older or failing SparkTraits build, that branch can no longer occur: only the bridges' own null-argument
answers remain, and a facade failure propagates instead of turning into a default. The Last Escape and Depression
vision bridges are gone as well: both reads are direct calls into the trait feature's `DepressionScreenEffects`.

SparkDLC fusion note, batch 2 (2026-11-19): SparkStrength and SparkAssist also always ship in the same jar, so the
SparkWitch seams into them are compiled calls on the same members the reflection used to resolve, with no
`sparkstrength` / `sparkassist` mod gate: the Kidnapper and the feign / decoy corpses (`CoronerService.hasKidnapperDisguise`,
`CoronerService.recordBodyRole` over `CoronerBodySnapshotComponent.KEY` + `setRoleId`), `DoubleBarrelShotgunItem`
(`JunctionBoxService.damageByWeapon`), `item/m67/M67MatchBlastHits` (`M67GrenadeEntity.getDetonateAt` /
`getThrowerUuid`), `role/killer/magician/MagicianM67Replay` (`M67UseService.refreshEquipment` /
`withReleaseAuthorization`), `role/killer/partyanimal/PartygoerWeaponTarget` (`PartygoerService`; `PartygoerCorpseComponent`
and `PartygoerHitGeometry` are asked directly), `RoleKitBlastOrigin` (`AttackOriginScope.currentBlast`), `BlackRavenDisguiseEconomy`
(`KillerTeamEconomyService.recordIncome`), `RiftwalkerStatusProbes` (`EngineerStunnedPlayerComponent.KEY`, `isStunned`,
`stun`), and on the client the mana row, Tarot table and inventory cards (`KillerTeamEconomyClientHooks.topRightHudBottom`),
`client/role/civilian/emma/EmmaVisibleName` (`MorphlingAppearanceClientHelper.resolveActiveDisplayName`); the scope settings, which only the SparkDLC settings screen shows (the Accessibility rows behind the former `SparkDlcSettingsApi.hostsScopeSettings` are removed). The former registry-id-only seams
(`tablet/TabletItemLookup`, `RiftGateM67Sweep`; the disguise flashlight now comes from `AttendantFlashlightService`) reference
the registered tablet and M67 type directly. Where the role sections below and above describe an absent, older or failing SparkStrength
or SparkAssist (fail closed, "disabled for the session", a logged warning),
that branch can no longer occur: a sibling failure propagates instead of turning into a default.
`compat/OptionalStaticMethod` is deleted (the
junction-box bridge was its last user). Which packages may name which is checked by `verifyLayering`, and that nothing
of the mod is looked up by name by `verifyNoLookupByName` (`gradle/verify/layering.gradle`); the local test
`LookupHelperRemovalSourceTest` keeps the helper deleted; no string-named target is left (the purse seam is a
`KillerTeamEconomyService.WalletRule` the disguise registers). The client voice receivers are a loader-resolved entrypoint (`voice/ClientVoiceReceivers`, `sparkdlc_client_voice`).
Still reflective by necessity: the real optional mods
(Iris through `SmokeShaderPackBridge` and the one shader-pack check `client.compat.iris.IrisShaderPacks`, EMF through `EmfVanillaModel`).

SparkTraits is optional and fail-closed. Reflection may target only
`dev.caecorthus.sparkdlc.trait.api.SparkTraitsApi`, never `sparktraits.impl` or
`sparktraits.component`. Black Raven may query only the public
`isInstinctHidden(viewer, target)` facade; an absent or older SparkTraits build
adds no suppression and must not break the client.

(Historical, deleted in fusion batch 2 once it had no user left.) `compat/OptionalStaticMethod` (2026-10-22) was the shared resolver for optional `SparkTraitsApi` static methods. The
mod check and the lookup each run once and stay latched, failure included. Every call passes its own absent,
unavailable and thrown fallbacks; the static/return-type check and `Class.forName` initialisation are opt-in, and a
warning is opt-in and fires at most once. Each bridge still owns its fallbacks, which deliberately differ (for example
`isRoleSkillBlocked` fails open in `SparkTraitsKillerBridge` but closed in `SparkTraitsGunBridge`, and
`WitchFactorTraitsBridge` treats a missing facade as an intercepted Last Stand death). The Wraith bridge, the Emma gun
protocol, Last Escape vision and the inventory presenter handshake stay bespoke.

For the Black Raven disguise, the allowlist grows by two queries:
- `isRoleSkillBlocked`, through the existing `SparkTraitsApi`, gates mask use and every
  switch;
- `hasActiveTrait`, through `SparkTraitsApi`, reads Conscience and Impostor
  only, to decide disguise task money.

When SparkTraits is absent, nothing is blocked and both traits count as inactive. When a present
build's facade lacks or fails a method, the result is "not blocked" for the first query, and "no
disguise task money" (Judge semantics) for the Noelles-native and SparkStrength good-role
policies. SparkWitch-policy task money is paid either way.

Bell Ringer may query only
`isRoleSkillBlocked`, `registerTerminalDeathReason`, and
`setExactItemCooldownRemaining` beyond the shared weapon-action gate; an absent
or older build means no block, no terminal registration, and a vanilla cooldown.
The Time Stealer may query only `isRoleSkillBlocked`, `blocksWeaponAction` (with its
`isKillerInteractionBlocked` and `getForcedMeleeCooldownTicks` reads), `isLastEscapeActive`,
`registerTerminalDeathReason`, and `setExactItemCooldownRemaining` through
`SparkTraitsApi`, and `isLastStandDeathIntercepted` directly on `SparkTraitsApi`; an absent or older build means no skill or weapon block, no Last Escape
refusal, no terminal registration (the Clock kill is then only forced), and a vanilla Clock
cooldown, while a present build whose facade lacks or fails `isLastStandDeathIntercepted` counts
every death as intercepted: the `KillPlayer.AFTER` cleanup is skipped and no Clock death moves the
round time or grants a stamp; the curse tick clears a victim who stops playing, and the 20-tick
non-holder sweep removes a dead Time Stealer's Clock and stamps.
The Riftwalker may query only `isKillerInteractionBlocked`, `isRoleSkillBlocked`, `isLastEscapeActive` and
`registerTerminalDeathReason` through `SparkTraitsApi`, `isLastStandPending` through
`SparkTraitsApi`, and the Last Stand interception read directly on `SparkTraitsApi` (details in its
section); an absent or older build means no block and no terminal registration for `sparkdlc:portal_crushed`.
The Ceremonial Sword and a credited Fire Poker fall may query only
`isNonFinalKillPending`, `getNonFinalKillCooldownTicks`, and
`runWithNonFinalKillWeapon` through `SparkTraitsApi` for non-final
(Depression fake death) kills; an absent or older build means no non-final
kill, the original cooldown, and the kill running directly exactly once. A credited Shriek Gun push fall takes the
same fall path (`runWithNonFinalKillWeapon` with the gun as the weapon) and the same fallbacks.
Control Expert may query only `getMarksmanRangeMultiplier` and `hasActiveTrait` (Impostor) through
`SparkTraitsApi`, and `isLastStandDeathIntercepted` directly on `SparkTraitsApi`, beyond the existing `SparkTraitsApi` seams
(`isRoleSkillBlocked`, `blocksWeaponAction`, `isLastEscapeActive`,
`setExactItemCooldownRemaining`). An absent SparkTraits means a 1.0 Taser range multiplier,
normal task money, a vanilla round-start cooldown, and death cleanup on every death; a present
build whose facade lacks or fails a method falls back per method to a 1.0 multiplier, no task
money (Judge semantics), a vanilla cooldown, or an intercepted death: the `KillPlayer.AFTER`
cleanup is skipped, the stun counters still drop once the victim stops participating, and
owned effects are removed at reset, finalize, or disconnect.
The Seeker may query only `isLastStandPending` and `hasActiveTrait` (Impostor) through
`SparkTraitsApi`, `isInstinctHidden` directly on
`SparkTraitsApi` (client), `discountShopEntryForCharisma` through
`SparkTraitsApi`, and `isLastStandDeathIntercepted` directly on `SparkTraitsApi`, beyond the existing `SparkTraitsApi` seams
(`isRoleSkillBlocked`, `blocksWeaponAction` with its `getForcedMeleeCooldownTicks` read,
`isKillerInteractionBlocked`, `setExactItemCooldownRemaining`). An absent SparkTraits means not
pending, not Impostor (devices and task money allowed), nothing instinct-hidden, full shop prices,
no skill or weapon block, a vanilla car cooldown, and cleanup on every death. A present build whose
facade lacks or fails a method falls back per method to not pending, Impostor-or-unknown (devices
and task money denied, `DENY_IMPOSTOR_DEVICES`), not hidden, full prices, no block, a vanilla
cooldown, or an intercepted death: the `KillPlayer.AFTER` cleanup is skipped and the component
tick's final-death fallback cleans up once the Seeker is dead and not Last Stand pending.
The Angler may query only `isInstinctHidden` directly on
`SparkTraitsApi` (client) and `isLastStandDeathIntercepted` directly on `SparkTraitsApi`, beyond the existing `SparkTraitsApi` seams
(`blocksWeaponAction`, `isLastEscapeActive`, `shouldCancelMeleeAttack`, `isNonFinalKillPending`)
and `TraitShopEntries.capture` / `restore`. An absent SparkTraits means nothing hidden, no weapon block, no
Last Escape, no parry, no pending fake death, and cleanup on every death; a present build whose
facade lacks or fails a method falls back per method as those bridges already define (an
intercepted death skips the Angler's `KillPlayer.AFTER` cleanup, which then runs at reset or finalize).
The Insider may query only `isInstinctHidden` directly on `SparkTraitsApi` (client, `InsiderInstinctClientHooks`);
an absent, older or failing build means nothing hidden. SparkTraits
`feat/insider-support` hard-codes `sparkdlc:insider` in `GoingDarkRules.PROTECTED_VIEWER_ROLE_IDS` (Going Dark
Veterans hidden from the Insider) and `isBlockingTeamWinNeutral` (a living Insider defers SparkTraits'
KILLERS/PASSENGERS verdicts like the Corrupt Cop); an older SparkTraits leaves the Veteran visible and may end
the round for killers or passengers while a lone Insider lives. Since 2026-11-17 SparkTraits lists
`sparkdlc:sphinx_hao` in both too (a Going Dark Veteran is hidden from a 狮身豪's instinct in blackouts; a living
狮身豪 defers those verdicts), and the Going Dark description names it.
狮身豪 may query only `isInstinctHidden` (its infected outline, through its own `OptionalStaticMethod` like Koko's),
`isRoleSkillBlocked` (both skills), `blocksWeaponAction` and `isLastEscapeActive` (the fist shot and its targets)
and `isLastStandDeathIntercepted` (an intercepted death: the shot is then no kill) through `SparkTraitsApi`,
`isLastStandDeathIntercepted` on `SparkTraitsApi` (the kit strip) and
`TraitShopEntries.capture` / `restore`. Trait effects that need no seam: Final Moment's +1000 coins stay hidden and
unspendable (`CanSeeMoney` DENY), money traits never roll for it, Fast Hands shortens the gun's 20-tick cooldown to
18, and Stands Firm cancels a fist kill between Team Jiahao members, which then pays the no-kill branch.
The Blind may query only `isRoleSkillBlocked` (Attune), `setExactItemCooldownRemaining` (the cane)
and `isLastStandDeathIntercepted` (the kit strip) through `SparkTraitsApi`, beyond
`TraitShopEntries.capture` / `restore` (its shop rebuild keeps the `sparkdlc:*` entries). An absent,
older or failing SparkTraits falls back per method to no skill block, a vanilla cane cooldown, and a
death that is not intercepted (fail closed): the `KillPlayer.AFTER` strip runs and the 20-tick
sweep spares no dead Blind.
Saint Karma may query only `setExactItemCooldownRemaining` (its per-tick raise of every carried item) through
`SparkTraitsApi`; an absent, older or failing SparkTraits means a vanilla Karma write.
The Abyss Listener may query only `isLastStandPending` and `hasActiveTrait` (Conscience and Impostor) through
`SparkTraitsApi`; `isLastEscapeActive`, `isRoleSkillBlocked` (the shriek), and
`blocksWeaponAction` (the gun and the flask throw, with its `isKillerInteractionBlocked` and
`getForcedMeleeCooldownTicks` reads) through the existing `SparkTraitsApi`; `isLastStandDeathIntercepted`
(gun removal at death) directly on `SparkTraitsApi`; and the push-fall queries above. Its Wraith
check uses SparkWitch's own `WraithStateService.isActive`, which SparkTraits `isWraithActive` delegates to, so it never
queries `isWraithActive`; Fast Hands reaches the gun through the vanilla cooldown write, with no SparkWitch call. An
absent SparkTraits means not pending, no Last Escape, no skill or weapon block, both traits inactive (real sanity
follows the base role), and gun removal on every death. A present build whose facade lacks or fails a method falls
back per method: not pending (the spectator gate still excludes a pending Last Stand player), no Last Escape and no
block (as `SparkTraitsApi` defines), traits unknown (which `hasRealSanity` never counts as real sanity), or an
intercepted death (the `KillPlayer.AFTER` removal is skipped, and the 20-tick sweep strips the dead holder).
USEC may query only `getMarksmanRangeMultiplier` (FMJ range and AP flight cost on the server, the reticle's AP holds
on the client, clamped to 1.0-1.3) and `hasActiveTrait` (Fast Reload, the 1.4 s bolt) through
`SparkTraitsApi`, `hasActiveTrait` (Impostor, task money) through `SparkTraitsApi`,
`discountShopEntryForCharisma` through `SparkTraitsApi`, and `isLastStandDeathIntercepted` directly on
`SparkTraitsApi`, beyond the existing `SparkTraitsApi` seams (`blocksWeaponAction` with its
`isKillerInteractionBlocked` and `getForcedMeleeCooldownTicks` reads, `isLastEscapeActive`, `isNonFinalKillPending`,
`setExactItemCooldownRemaining`) and `TraitShopEntries.capture` / `restore`. An absent SparkTraits means a 1.0 multiplier, a
2 s bolt, task money paid, full prices, no weapon block, no Last Escape, no pending fake death, a vanilla cooldown
write, and cleanup on every death. A present build whose facade lacks or fails a method falls back per method to a
1.0 multiplier, a 2 s bolt, no task money (unknown fails closed), full prices, no block, a vanilla write, or an
intercepted death: the `KillPlayer.AFTER` cleanup and revolver drop are skipped (reset and finalize still strip the
kit), and an innocent shot goes unpunished.
The Savior pistol may query only `getServerGunTargetRange` (the server's player-target distance for this shooter and
gun; a sneaking Niko holder gets 300 blocks) through `SparkTraitsApi`, beyond the existing
`SparkTraitsApi.blocksWeaponAction`; Niko's 60 s cooldown, Fast Reload and Fast Hands reach the pistol
through the vanilla cooldown write, with no SparkWitch call. An absent, older (before SparkTraits PR #76) or failing
SparkTraits means the 65-block tolerance; the answer is widen-only and capped at 300 blocks.

Black Raven disguise state never enters `sparkdlc:player`, `sparkdlc:black_raven_perception`,
or `sparkdlc:black_raven_mark`. `sparkdlc:black_raven_disguise` (`NEVER_COPY`, owner-only
sync, match-id bound) holds the acting role, round clock, unlock and switch times, visited
identities, the Tab B pool snapshot, the Raven wallet shown to the owner, and one stash per
identity. Each stash holds that identity's inventory, overflow, scalars, and wallet. Nothing in
it is ever synced to another player.
- **Role authority.** A disguise never mutates Wathe's role map and never fires `RoleAssigned`.
  The only acting seam is M1: a `@WrapMethod` on `GameWorldComponent#isRole(UUID, Role)` that
  adds exactly one case, a living disguised Raven checked against its exact acting role. It uses
  a server index on the server and only the local player on the client.
- **What stays raw.** `getRole`, `getAllWithRole`, faction, win checks, weapon legality,
  inspections of the Raven by others, and serialization all keep the real Black Raven role.
- **Self-gates only.** SparkWitch migrates only self, recipient, or local-viewer gates to `isRole`,
  and marks each one with the "Widened by the Black Raven acting overlay" comment. Target and
  inspection reads stay raw: Tarot identity resolution and counts, divination candidates,
  `countActiveFactions`, the Professor serum, and the Judge, Prophet, Wraith, and Emma
  inspections.
- **Shops.** The Wathe killer shop (M3) never reaches a disguised Raven; since the police rework the Raven itself
  has no shop.
  Perception is refused while disguised, the ledger stays in the Raven stash, and killer instinct
  and Feather marks keep working.
- **Per-identity inventories and wallets.**
  - Each switch is a server transaction that never drops an item. It captures the cursor and the
    crafting inputs before the screen closes, keeps keys, letters, and the mask pinned in place,
    ignores `ClickSlot` for 20 ticks after the switch, and routes `offerOrDrop` remainders into
    the stash overflow.
  - The live Wathe balance always belongs to the live identity. A disguise's first entry starts
    at 0.
  - The Raven's own police task pay (`BlackRavenEconomyService`) goes to the live wallet while undisguised and,
    while disguised, to the stashed Black Raven wallet (`BlackRavenDisguiseService.creditRavenWallet`), never to the
    disguise wallet; a disguised Raven without a bound Raven stash is paid nothing. A disguise's own task income
    (`BlackRavenDisguiseEconomy`, same as the real role) is paid separately into the disguise wallet and stacks.
  - Killer income earned while disguised goes to the stashed Black Raven wallet, not the
    disguise wallet. The routed sources are:
    - Wathe passive income (both the cap check and the credit) in
      `MurderGameModeBlackRavenWalletMixin`;
    - the kill reward, teammate share, and civilian-death pool in
      `GameFunctionsBlackRavenWalletMixin`;
    - the optional SparkStrength purse seam below.

    Since the police rework (2026-10-21) the raw Raven is no killer, so these routes no longer fire (plan v2 §3.4);
    the Hunter's poisoner and placer rewards now go straight to the live wallet like every other credit.
  - Known limitation: these SparkTraits killer receipts still land in the live disguise wallet:
    - the killer-trait rewards (Showman, Plunderer, Cornered, and Conscience's kill reward and
      dividend);
    - the Depression fake-death payouts from `DepressionTraitService.rewardFakeDeathKill`: half of
      Wathe's kill reward to the killer, and half of the killer-teammate share, which also reaches a
      disguised Raven when a teammate triggers the fake death. The fake death cancels the kill in
      `KillPlayer.BEFORE`, so `GameFunctionsBlackRavenWalletMixin` never sees it.

    While disguised, none of these receipts adds to the SparkStrength killer-team purse either,
    because the disguise's `KillerTeamEconomyService.WalletRule` rejects income that was not routed to the Raven
    wallet. Routing them would need a SparkTraits public-facade seam (for example a kill-income
    recipient hook on `SparkTraitsApi`) used through `SparkTraitsApi` and failing
    closed. A mixin into `sparktraits.impl` is not allowed.
- **Death and exits.** At death, `BlackRavenStashedDeathDrops` first takes every stashed stack that Wathe's
  `shouldDropOnDeath` would drop (the revolver) out of every stash and drops it like Wathe's death loop
  (`dropItem(stack, true, false)`). It runs in the `sparkdlc:black_raven_stashed_death_drops` phase of
  `KillPlayer.AFTER`, ordered before `Event.DEFAULT_PHASE`: after BEFORE (where a death can still be cancelled)
  and before SparkTraits consumes its Last Stand set. Then every stash (the rest of its inventory and wallet)
  vanishes. The live set goes through Wathe's drop rules, except the mask, which never drops. Role loss discards
  the stashes and keeps the live set. A `RoleAssigned(black_raven)` for a Raven that is still disguised (a
  forced role mid-round) reverts to the Raven set first, so the kit re-grant leaves exactly one
  blade, ledger, and mask, and grants no second revolver.
- **Round binding.** The Raven round binding (disguise `beginRound`, Perception `bindCurrentMatch`,
  and `restoreLedgerIfNeeded`) runs in the `sparkdlc:black_raven_finish_initialize` phase of
  `GameEvents.ON_FINISH_INITIALIZE`, ordered after `Event.DEFAULT_PHASE`, so Wathe's
  `GameRecordManager.startMatch` (the binding id) has run whatever the mod initializer order.
- **Skills panel.** The Raven and every disguise never render in the `gui.sparkdlc.skills`
  panel.

Black Raven disguise client seams. The client never predicts a switch; it reads only the
owner-only sync. `client/role/killer/blackraven/` adds no client mixin and registers these listeners:
- **Open packet.** `BlackRavenClientModule` registers the `OpenBlackRavenDisguiseS2CPacket`
  receiver, which opens Tab B with the server's session id. Registering it is also what lets the
  server's `canSend` check pass for the mask. A client disconnect clears the local acting entry.
  The client never learns the server's open tick, so the book counts ticks since the packet arrived
  and stops offering Tab B rows 20 ticks before the 60 s session TTL, showing "use the mask again".
  A select that still reaches the server on a dead session is refused with the `session_expired`
  actionbar message, never silently.
- **Acting-role changes.** `BlackRavenDisguiseClientState` installs the acting-role change
  listener. On any enter, exit, or switch it:
  - closes `LimitedInventoryScreen` and `TarotDivinationSelectorScreen`;
  - clears the Tarot client state;
  - clears Orthopedist observer data when leaving the Orthopedist identity.
- **Money visibility.** The `CanSeeMoney` phase `sparkdlc:black_raven_disguise_money` is ordered
  before `Event.DEFAULT_PHASE`. It answers only for the confirmed, disguised local Raven on the
  client world. The undisguised Raven is answered in the default phase by `BlackRavenEconomyService` (ALLOW for a
  playing, alive raw Raven; null while disguised).
- **Killer-teammate highlight.** `BlackRavenDisguiseInstinctClientHooks` restates Wathe 1.5.6's
  killer-teammate highlight at `PRIORITY_DEFAULT + 50`. That sits above the disguise role's
  `GetInstinctHighlight.EVENT` results (NoellesRoles and SparkTraits event listeners) and below explicit
  skips (`PRIORITY_HIGH`) and the Feather mark (`PRIORITY_HIGH + 1`). It does not outrank SparkTraits'
  HEAD-cancel mixin `client/mixin/trait/WatheClientMixin#getInstinctHighlight`, whose Toxicologist, Serial
  Killer, Morphling, and trait branches return before the event runs. No batch-1 role reaches those
  branches.
  - Batch-2 gate: before `noellesroles:toxicologist` becomes selectable, put the disguised-Raven
    teammate color ahead of that HEAD path (a higher-priority SparkWitch HEAD inject on
    `WatheClient.getInstinctHighlight`, or a SparkTraits public-facade check) and add a test.

Black Raven disguise shop and wallet seams (SparkStrength was optional and fail-closed; fused into SparkDLC it is
always present, see the batch 2 fusion note):
- **M2.** `mixin/role/killer/blackraven/ShopUtilsBlackRavenDisguiseMixin` is the outermost wrap of
  `ShopUtils.getShopEntriesForPlayer`, so every cross-player reader of a disguised Raven's shop
  sees only the disguise whitelist. SparkStrength `DemonHunterSniffRules` is such a consumer: it
  reads the target's entries for `psycho_mode`, which no disguise spec or fallback may emit.
- **Killer-team purse.** `BlackRavenDisguiseEconomy.register()` registers a `KillerTeamEconomyService.WalletRule`
  with the purse (until stage 3 this was the `@Pseudo` `KillerTeamEconomyBlackRavenWalletMixin` wrapping the same
  three purse entries): while disguised, income that was not routed to the Raven wallet is not counted and purchases
  stay on the personal balance. `BlackRavenDisguiseEconomy` also calls the purse's `recordIncome(PlayerEntity, long)`,
  to report routed kill rewards.
- **Where the disguise names SparkStrength.** It names SparkStrength implementation classes in
  only the imported purse class in `BlackRavenDisguiseEconomy`. (The dead Engineer-share
  seam was deleted on 2026-10-21: its SparkStrength target class no longer exists.)
  The Attendant disguise kit takes its flashlight (`sparkdlc:flashlight`) from `AttendantFlashlightService`.
- **Rest of SparkWitch.** Elsewhere, SparkStrength implementation classes are named by
  `item/m67/M67MatchBlastHits`, the callers of `CoronerService` (kidnapper disguise, body role),
  `DoubleBarrelShotgunItem` (the Hunter shotgun's junction-box hit), the users of `PartygoerWeaponTarget`,
  `PartygoerCorpseComponent` and `PartygoerHitGeometry` (the Party Animal's Partygoer, below), and the client
  `client/role/civilian/emma/EmmaVisibleName`.
- **SparkStrength Partygoer (2026-10-21).** The Party Animal's summoned zombie (`sparkdlc:partygoer`) dies in one
  hit to anything that can kill a player (owner rule). SparkStrength already answers the weapons it reaches through
  `SeekerDeviceHits`/`MagicianPuppetHits`; SparkWitch kills it itself on the paths those seams don't cover: the
  Swordfish stab (a nearest-wins candidate), a Mighty Force strike (ends the window), Magician bat/gun/knife replays
  (strictly nearer than the player pick), a **poisoned** Hunter trap (`wathe:poison`; an unpoisoned trap can't kill a
  player, so it ignores it) and a Time Stealer clock with no player aimed (SparkStrength's `onClockFired` hook handles
  the player-behind case, so the cooldown starts once). Its corpse is no passenger's: the Prophet's Necrology skips it,
  the Perfumer neither outlines it nor drains sanity near it, and the Kidnapper can't drag it. The Fear, Control Expert,
  Rift-session and Seeker-remote lists block `sparkdlc:partygoer_summon` and `partygoer_swallow`; the room picker
  request `partygoer_menu` stays allowed. `role/killer/partyanimal/PartygoerWeaponTarget` calls the frozen
  `PartygoerService#killByWeapon(ServerPlayerEntity, Entity, Identifier)` / `#isKillable(Entity)`;
  `PartygoerCorpseComponent#isPartygoerCorpse(Entity)` is asked directly.

Active Wraiths do not absorb another player's aimed action in the client
selectors listed below. `client/render/WraithAimPassThrough` owns the rule: a player whose synced
Wraith state is active is skipped as an aim or crosshair target, except by the
local bound killer of that active Vendetta. Invisibility and
`noellesroles:no_collision` are never Wraith signals. The Wathe revolver,
derringer, and knife selectors and the NoellesRoles Demon Hunter selector open a
thread-local shooter scope through `@WrapMethod` (so SparkTraits Marksman HEAD
replacements stay covered); only that shooter's
`ProjectileUtil.getCollision(Entity, Predicate, double)` is filtered. The vanilla
crosshair is filtered for the local non-spectator player, and Wathe's bed-hit
fallback drops a sleeping Wraith on the client. Server authority is unchanged:
SparkFactionAPI's affect policy still cancels any Wraith target that slips
through.

Active Wraiths pass closed Wathe doors, vanilla doors, trapdoors, and fence
gates for movement only. `mixin/role/special/wraith/WraithDoorPassingMixin` empties their collision
shape for the Wraith's own entity shape context, except inside
`util/RaycastShapeScope`. `mixin/minecraft/RaycastShapeScopeMixin` is the one
`@WrapMethod` on `RaycastContext#getBlockShape` (both sides, entity context kept),
so a Wraith's COLLIDER rays (`canSee`, `ProjectileUtil.getCollision`, explosion
exposure) still stop at doors: the Vendetta knife and the Guardian Angel shield
need real sight. Every SparkWitch door-passing exemption must honour this scope
instead of adding its own ray wrapper.

Wraiths cannot open or close doors or windows (owner decision 2026-10-04), and no
active Wraith can wake a sleeper through a bed (owner decision 2026-10-07). A
restricted Wraith's right-click fails on every block except food platters, drink
trays and unoccupied beds. A promoted Wraith's right-click fails only on passage
blocks and occupied beds, through `runtime/WraithPassageGuard` inside the single
Wraith `UseBlockCallback` (both sides). Passage blocks are:
- the door family above;
- Wathe `PrivacyBlock` train windows;
- vent hatches;
- any button with a door-family block in its 3x3x3 cube.

A click on a Wathe ornament is judged by the block behind it, through any chain of
ornaments. Sneaking with an item in either hand stays allowed, except with the
Wathe crowbar: vanilla then skips the block's own use, and only the held item's
`useOnBlock` runs. The Wathe lockpick is the other exception, because it is the
only Saboteur and Curser shop item: on a Wathe door it may still sneak-jam, or
unlock a closed locked door. A closed train door counts as locked; a small door
counts as locked when it has a key name. Its plain open and close stay blocked
(`WraithParticipationRules.mayUsePassageBlock`).

A bed is occupied when its head's synced `OCCUPIED` is set; a foot click is read
at the head, because Wathe redirects it there and wakes the head's sleeper
without checking who clicks. Both branches share `WraithPassageGuard.mayUseBed`
(`WraithParticipationRules.mayUseBed`), so free beds stay usable and the
restricted sleep task still works. A promoted Wraith's ornament click on a bed is
judged by that bed; a restricted Wraith's ornament click still fails. Sneaking
with an item stays allowed on an occupied bed, because vanilla then skips the
bed's own use.

A projectile thrown by an active Wraith (the Wind Spirit's wind charge) triggers
no blocks:
- `mixin/role/special/wraith/WraithExplosionTriggerMixin` makes `Explosion#canTriggerBlocks` false,
  so its explosion toggles no doors, trapdoors, gates, buttons, levers, bells or
  candles.
- `mixin/role/special/wraith/WraithProjectileBlockHitMixin` cancels the block's `onProjectileHit`
  (bells, target blocks, decorated pots).

Knockback is unchanged.

A credited train fall (`wathe:fell_out_of_train` with a pusher credited by
Wathe's last attacker, `FirePokerFallAttributionService` or
`WraithSwapperFallAttribution`; an uncredited fall stays ineligible) becomes a
Wraith only inside the victim's own room (owner request 2026-10-07).
`role/special/wraith/conversion/WraithRoomDestination` reads Wathe's round room
roster (`GameWorldComponent.getPlayerRoom`) and the map's
`MapEnhancementsWorldComponent.getRoomConfig(room index)`, and picks
`RoomConfig.getSpawnPoint(max(0, index in the roster))`, the round-start spawn.
No room, no room config or spawn points (legacy maps), or a spawn below the play
area's fall line (the only play-area bound it trusts) means no destination:
`WraithConversion.activate` returns before the capacity check, chance roll and
`tryConsume`, so the victim stays an ordinary dead spectator with no quota spent,
no role announcement and no body. A room conversion never spawns a body (Wathe
spawns none for falls; every other death keeps `ensureDeathBody`), keeps the
Vendetta binding to the credited pusher, and is moved after
`WraithLifecycle.activateConvertedPlayer` by the 7-arg teleport to the spawn's
yaw/pitch with zero velocity and fall distance. The move happens in the same
END_SERVER_TICK, so the next END_WORLD_TICK fall check in
`WraithLifecycle.tickWorld` already sees the room; `activateConvertedPlayer`
stays reason-agnostic and never teleports.

Black Raven Raven Form. Raven Form (化鸦, `role/killer/blackraven/crow/`) is keyed on the RAW role
`sparkdlc:black_raven` (`GameWorldComponent#getRole`), never on the disguise acting overlay. The body stays the
player's own server entity (never riding, the server camera never moves), invisible and frozen; the owner's client
switches its camera to a `BlackRavenCrowEntity` and streams client-predicted poses, like SparkStrength's drone and the
Seeker car.

- **Fixed ids.** Entity and component `sparkdlc:black_raven_crow`; C2S `sparkdlc:black_raven_crow_toggle` (empty),
  `sparkdlc:black_raven_crow_move` (`crowEntityId`, x, y, z, yaw, pitch every tick while flying),
  `sparkdlc:black_raven_crow_use` (`crowEntityId` + vanilla block hit), `sparkdlc:black_raven_crow_drop_feather`
  (empty); S2C `sparkdlc:black_raven_crow_correction` (`crowEntityId`, x, y, z, yaw, pitch; owner only). crow-world
  registers the Homing Feather (归羽) `sparkdlc:homing_feather` and the particle `sparkdlc:black_feather`.
  `net/BlackRavenCrowNetworking` is the only payload registration; all four C2S ids sit on the Control Expert stun,
  Seeker session, Riftwalker session and Fear deny-lists.
- **Unlock.** `BlackRavenCrowSkillService.onTaskComplete` counts `TaskComplete.EVENT` for a playing, alive RAW Black
  Raven in an ACTIVE round, disguised or not; Bell Ringer Echo tasks never fire the event. The second task tells the
  owner on the action bar with the Role Skill 2 keybind.
- **Toggle.** A press during a session always ends it (`PLAYER`). Otherwise `BlackRavenCrowRules.toggleVerdict` checks,
  in order: eligible (silent), crow-world's landing hold (silent), SparkTraits role-skill block or Taotie swallow
  (silent), locked x/2, Fear (Fear's own message), Control Expert stun, cooldown (shared key), disguised, kidnapped,
  inside a Rift Gate, in a Seeker remote view, sleeping, riding, then the footing check (on the ground, not in water).
- **Session.** At most 30 s; the 45 s cooldown is raised when the session ends (`BlackRavenCrowEndReason.startsCooldown`).
  `BlackRavenCrowSessions.end(player, reason)` is the only way to end it: it discards the crow, removes the session's
  own invisibility, clears the session fields (the Homing Feather fields stay for crow-world), raises the cooldown,
  lets the view resettle, tells the owner, then fires `BlackRavenCrowEvents.ENDED(owner, reason, crowPos)`. Only
  `PLAYER` and `TIMEOUT` have `usesHomingFeather()`. Per-tick exits, in order: round not ACTIVE, dead or spectator,
  Taotie-swallowed, Control Expert stun, Kidnapper control, Fear, crow lost, body riding / sleeping / beyond sqrt(2)
  of its anchor / hanging ungrounded for over 10 ticks, then the timeout. Role loss, death (`KillPlayer.AFTER`), reset,
  disconnect and round finalize end it too; only an intercepted death keeps the unlock progress. Anchor: the server
  anchors the body when it handles the toggle, but the client freezes it only when the sync lands, so for the first
  `BlackRavenCrowRules.anchorGraceTicks(ping)` ticks (round trip + 4, within 10-20) the anchor follows the body and
  nothing counts as ungrounded; afterwards x/z stay fixed and y only follows a falling body down (`nextAnchor`), and a
  descending body is never "hanging".
- **Body.** Server invisibility without particles or icon, refreshed every 20 ticks and taken over if another source's
  invisibility ends mid-session; sprint cleared; using an item cleared (never released). The component's active bit
  is synced to every client (Wathe already syncs every RAW role, so it leaks nothing), so the SparkFactionAPI
  collision exemption (`BlackRavenCrowForm::isHiddenBody`) agrees on every client. Vanilla invisibility hides the model
  and the vanilla name tag but not held items, armour or Wathe's `RoleNameRenderer` label: other client gates must
  read `BlackRavenCrowForm.isInCrowForm` / `isHiddenBody` / `isBodyOrCrow`. Weapons still hit the body (Wathe's guns
  ignore invisibility); its corpse stays at the body.
- **Flight.** `BlackRavenCrowFlightRules` is the pure math shared with client prediction: 1.2 blocks/tick horizontal
  (24 blocks/s, owner Q8) and 0.8 vertical, a per-axis budget of 3 steps refilled by world time, clamp to Wathe's play
  area (x/z intersected with the world border, y in [minY, maxY]; an axis already outside is never pulled back) and
  swept block collision. The server applies at most 2 moves per tick as they arrive; later moves of that tick merge
  into one latest pose the crow applies on its own tick (`BlackRavenCrowFlightService.applyDeferredMove`), and one
  server step may cover up to `CATCH_UP_STEPS` (2) caps when the budget allows, so a jitter or TPS-dip burst never
  leaves the server crow a step behind; the budget still bounds the average to 24 blocks/s. Client prediction keeps the
  single-cap `limitStep`. A result more than 0.0625 from the request is answered with a correction. The owner's
  client installs `BlackRavenCrowEntity.installClientPilotHook` so it ignores tracker updates for the crow its live
  view flies, predicts with `clientPilotMove` and applies corrections with `clientApplyCorrection`.
- **Client (crow-client, `client/role/killer/blackraven/crow/`).** Presentation only; the server decides everything.
  - *Key 2.* `BlackRavenCrowClient` registers the RAW-role `sparkdlc:black_raven` handler in `SecondaryAbilityRegistry`:
    a press sends the toggle (start, or end early); its `reset()` closes `BlackRavenPerceptionScreenEffects`.
  - *Pilot view.* `BlackRavenCrowPilotClient` follows only the owner-synced component (active bit + crow id; START tick):
    it never sends the toggle itself, so a view it gives up on (camera taken by `SetCameraEntity`, crow missing over
    40 ticks) waits for the server's end or the next key-2 press. The pilot hook holds only while that live view flies
    the crow: once given up, the owner's still-tracked crow glides to the server's tracked base and follows tracker
    updates like any other crow (never left drawn at the last prediction); the base stays exact while flying because
    `BlackRavenCrowNetworkHandlerMixin` (`onEntity`) advances it for the relative moves vanilla skips on a logical-side
    entity (`keepTrackedBase`). Start: clear (never release) the item in use, close
    gameplay screens, drain the locked keys, `BlackRavenCrowFrozenInput` on the body, chunk culling off, hand hidden,
    then `setCameraEntity(crow)` (bound by id every tick). The body stays `isCamera()` and its SELF moves are cancelled
    for the whole session, then until its chunks are back (`BlackRavenCrowBodyMixin`, the Seeker chunk-fall fix);
    during the session a body frozen in mid-air (a jump or ledge before the freeze landed) still falls straight down
    under gravity until it lands, while its chunks are loaded and it is out of water (the server's anchor follows). End
    (server session over or changed, death, respawn/join, disconnect, world change): the camera goes back to the body
    only while it is still ours. Flight (END tick): WASD/space/sneak read physically, `BlackRavenCrowClientRules`
    accelerates 35 % of the gap per tick toward 1.2 / 0.8 blocks per tick, capped with `BlackRavenCrowFlightRules.limitStep`,
    predicted with `clientPilotMove`, and one `black_raven_crow_move` per tick; mouse turns the crow (pitch +-89).
  - *Input lock.* `BlackRavenCrowClientRules.LOCKED_KEYS` (attack, use, pick, drop, swap, inventory, hotbar, sprint,
    movement) read as released (`BlackRavenCrowKeyBindingMixin`); instinct, Perception, key 2, chat and voice keep
    working. The drop key sends `black_raven_crow_drop_feather` once (the slot shows empty while 20 ticks pending or
    after `hasFeather()`); right-click sends `black_raven_crow_use` with the block the crow's eye looks at within
    3 blocks (also the crosshair target; never an entity); left click does nothing. Body attack/use/pick and
    interaction-manager calls are cancelled.
  - *HUD.* While flying, the real hotbar is replaced by a one-slot crow hotbar (the `sparkdlc:homing_feather` item
    model by registry id; air until crow-world registers it) and Wathe's crosshair by a plain one
    (`BlackRavenCrowInGameHudMixin`, priority 1100). `BlackRavenHudRenderer` draws the Raven Form line
    (`BlackRavenCrowHud.statusLine`: flying s left > landing s > locked x/2 > cooldown s > ready) on the free mode row,
    or one row above the disguise line; never in the witch skills panel.
  - *Boundary (owner Q10).* `BlackRavenCrowBoundaryOverlay` (HUD callback) reads Wathe's play area and the world border
    (the server's clamp box). A face warns only when useful: the four horizontal faces within 8 blocks of the hull
    (`WARN_DISTANCE`), the floor and ceiling only within 2 blocks (`VERTICAL_WARN_DISTANCE`) and only while the pilot's
    commanded velocity (`BlackRavenCrowPilotClient.commandedVelocity`, taken before collisions and the clamp) heads
    toward them, since the floor is the fall line under the train and usually within 8 blocks of a crow inside a
    carriage. Warning faces glow their screen edge(s) (fill gradients, smoothstep intensity), and an arrow points at the
    nearest warning face with "Edge x.x m" / "边界 x.x 格"; the math is `BlackRavenCrowBoundaryRules`.
  - *Vision.* Night vision through the crow is a lightmap override (`BlackRavenCrowLightmapMixin`: night vision at full
    strength, no darkness), never a status effect. Fog and sky read the camera entity, so the body's blackout
    blindness never shows through the crow; during Perception `BlackRavenCrowFogMixin` / `BlackRavenCrowSkyMixin` read
    the body instead, so Perception looks as on foot (desaturation and Steve skins already key on the local player).
    `BlackRavenCrowTerrainGridMixin` centres vanilla's render grid on the crow (skipped under Sodium by
    `SparkDlcClientMixinPlugin`, like the Seeker's).
  - *Hiding.* `BlackRavenInstinctVeto` vetoes `BlackRavenCrowForm.isBodyOrCrow` targets for every viewer without
    spectator information (`BlackRavenInstinctVeto.seesSpectatorInformation`: only dead spectators and admins are
    exempt, never a living participant in spectator mode). `BlackRavenCrowBodyRenderMixin`
    (`EntityRenderDispatcher#shouldRender`) skips the hidden body entirely (model, held items, armour, shadow) for the
    same viewers (`BlackRavenCrowBodyVisibility` shares that exemption); `WraithNameTagPassThrough` lets every name-tag
    raycast pass through it, and through everything for a viewer flying the crow (labels would be cast from its frozen
    body); `BlindClientGates` never forces it visible and always hides it from the Blind. The crow is a normal entity
    with no name tag.
  - *Renderer.* Crow model B ("Blackcoat crow", owner pick 2026-10-21, `docs/dev-harness/art/black-raven-crow/`):
    `BlackRavenCrowModel` (64x32 `textures/entity/black_raven_crow.png`, `RenderLayer::getEntityCutout`) posed by the
    pure `BlackRavenCrowAnimation` (flap 3.5-6 Hz by speed, glide when slow, hover under 1 block/s, perched idle when
    supported, 0.15 s blends); `BlackRavenCrowRenderer` draws it at 0.85x centred on the 0.5-block hitbox.
- **Streaming.** `BlackRavenCrowStreaming` and the three `BlackRavenCrow*Mixin`s copy the Seeker remote view: the
  owner's chunk view, chunk batches and entity tracking centre on the crow, a per-tick expiring
  `sparkdlc:black_raven_crow` ticket keeps the crow's chunks entity-ticking, and tracking re-evaluates for 40 ticks
  after the session. They chain with the Seeker's and the drone's mixins.
- **Hits.** `BlackRavenCrowSessions.killOwnerVia(crow, killer, deathReason)` ends the session (`CROW_KILLED`, no
  feather) and runs the standard `GameFunctions.killPlayer(owner, true, killer, deathReason)`. Vanilla `damage()` on
  the crow routes only a Wathe bat melee (`wathe:bat_hit`, reached only by creative attackers) or an explosion of at
  least 20 (`wathe:grenade`) there; everything else is ignored. Wathe's own weapons never damage a non-player, so
  `crow/hit/` wires each weapon at its own victim pick (plan v2 §2.5: every weapon that can directly kill a player):
  - **Owner substitution** (`BlackRavenCrowTargets.substitute`, the stable contract): where a weapon has its own
    player path, a crow it hits hands that path the crow's OWNER, so every rule the weapon applies to a player victim
    runs on the Black Raven, shooter consequences included (the Raven is an innocent police role: Wathe's revolver
    小脑/backfire/mood, the USEC, Swordfish and Mighty Force misfire deaths, faction vetoes, Vendetta isolation, Judge
    attribution, rewards, records). The substitution remembers the crow for that server tick only;
    `mixin/role/killer/blackraven/BlackRavenCrowKillLinkMixin` (non-cancelling HEAD of the 5-argument `killPlayer`) ends the
    session with `CROW_KILLED` when the weapon then attacks that owner, exactly `killOwnerVia`'s first half. Since
    2026-12-03 (mode parity) the link is the registered never-voiding immunity `sparkdlc:raven_crow_kill_link`
    (registered 7th, after the Knight's interference and before the Rope's interrupt) and the mixin its one-line
    `ClassicProtection` adapter, so on the pool a hit that only wounds a substituted owner, or that a shield takes,
    ends the session and is recorded for the grenade's crow pass as a classic kill attempt is. A
    substitution that never reaches `killPlayer` (a backfire, a refused target) expires at the end of the tick, and a
    receiver that resolves a real player id drops a pending one (`forget`). Weapons without a reusable player path
    (the bat, sphere blasts, add-on guns) call `killOwnerVia` directly.
  - **SparkFactionAPI veto** (`BlackRavenCrowTargets.mayAffect`, as `PlayerAffectGuard`: a non-player attacker,
    the owner itself or a null action pass): SparkFactionAPI's own guards resolve only player ids, and its
    `killPlayer` HEAD veto cancels a refused kill only after a session end, so a refused crow hit must leave the crow
    and its session alone. The kill link and `killOwnerVia` end nothing when the killer is refused for the death
    reason; where SparkFactionAPI vetoes players early, the crow entry refuses first with the same action: the Wathe
    gun (`wathe:gun`, the crow id stays a miss: no punishment) and knife (`wathe:knife`) receivers, the bat
    (`wathe:bat`), `crowMeleeStandIn` (`wathe:knife`), sphere blasts (their reason; not counted), and projectiles
    (`sparkdlc:projectile`: `projectileStandIn`, `crowBeforeDevice`, the throwing-axe sweep, and
    `projectileMayHit` in the shuriken, skull and shell `canHit`, so a refused crow is transparent like a refused
    player). Weapons without an early SparkFactionAPI veto keep the player parity: the crow absorbs the hit, the
    weapon's `killPlayer` is cancelled, the session stays.
  - **Who may hit** (`BlackRavenCrowTargets.hittable`): a live crow (its owner's session still flies it) in the
    attacker's world, never by its own owner, never by a spectator or creative player; a null attacker is an ownerless
    blast.
  - **Nearest wins**: a crow takes a ray or sweep only when strictly nearer than the player the weapon would hit, every
    Magician puppet it would end and every Seeker device it would break (ties go to them); the crow step runs before the
    weapon's puppet and device steps (or shrinks the reach they compete with). SparkStrength Bomber drones absorb
    inside the Seeker hooks: where the crow shrinks the reach (USEC, backblast) a nearer drone absorbs there, and where
    the crow skips the Seeker step (shotgun, Feather Blade, projectile and axe sweeps) SparkStrength adds its nearest
    drone to `BlackRavenCrowTargets.deviceSquared`, so the crow loses to it and the Seeker step's drone hook absorbs.
  - **Lag compensation**: the crow flies up to 24 blocks/s and is drawn on other clients with tracker interval 1 plus
    3-step interpolation, so every server check that confirms an aim (server rays, client-picked ids, melee reach)
    tests `BlackRavenCrowHitboxHistory.hitVolumes`: the crow's boxes over the shooter's ping-based rewind window
    (`HitscanLagRules.rewindTicks`, swept between ticks), like `PlayerHitboxHistory` for players. Projectiles and blasts
    keep the crow's current box (they are simulated on the server). Client picks (`BlackRavenCrowAim`) use the drawn box
    grown by 0.1 and never pick the local player's own crow.
  - **Coverage** (weapon: seam, death reason, shooter consequence):
    - Wathe revolver/derringer: client `getGunTarget` + crosshair prefer a nearer crow; `BlackRavenCrowGunReceiverMixin`
      resolves the crow id to the owner (65 cap, look ray on volumes +0.5) and passes the body-measured cap; `wathe:gun`;
      Wathe's whole player path (innocent-shot punishment, backfire, passenger mood loss, `ShouldPunishGunShooter`).
    - Wathe knife (killers, the Fiend stab, NoellesRoles instant stabs): client `getKnifeTarget`;
      `BlackRavenCrowKnifeReceiverMixin` (reach 3.5 on volumes, line of sight; the stab sound plays at the crow);
      `wathe:knife`; Wathe's stab path (no innocent rule in Wathe).
    - Wathe bat (also SparkStrength's Silencer bat): `BlackRavenCrowAttackHandlers` (full charge, reach 4, SparkTraits
      gate and parry); `killOwnerVia`, `wathe:bat`; none.
    - Wathe grenade (NoellesRoles Bomber and SparkTraits Bomb Maniac grenades too): `BlackRavenCrowGrenadeMixin`
      (`@WrapMethod` on `onCollision`) runs its own crow pass after a live grenade exploded (discarded by Wathe's
      server branch), never through Wathe's player list (SparkStrength refilters that by each player's own box):
      `onGrenadeBlast`, the 5-block sphere on the grenade box centre with the shared blast cover, inside the thrower's
      Judge attribution, skipping owners the loop already tried to kill (`recordBlastAttempts` through the kill link)
      and dead ones; `killOwnerVia`, `wathe:grenade`, thrower credited; none.
    - Hunter shotgun: crow step first on every pellet ray in `DoubleBarrelShotgunItem#fire` (read-only, volumes +0.5 vs
      that ray's nearest player, puppets, devices); the owner joins the victims at the crow's entry; `wathe:gun`; none
      (no shotgun innocent rule).
    - USEC AXMC: crow step first in `UsecRifleFireService.resolveMatchHit` (bullet polyline, volumes +0.1), then the
      puppet/device steps with the crow's distance; `wathe:gun`; `UsecFirePunishment.killAndPunish` (USEC 小脑).
    - 狮身豪 "手"枪 (2026-11-17): crow step first in `SphinxHaoGunService.resolve` through
      `BlackRavenCrowHits.onSphinxHaoFistFired` (the shotgun query on the block-clipped eye ray, volumes +0.2 vs the
      picked player, puppets and devices); the owner is the victim of the single fist kill, so the shooter's outcome is
      that owner's real death; `sparkdlc:sphinx_hao_fist`; none.
    - Feather Blade: crow step before the Seeker seam in `FeatherBladeItem#use`; marks the OWNER, because the mark is
      player state (`BlackRavenMarkPlayerComponent`) that settles 20 s later through `BlackRavenMarkRuntime` (the kill
      and the marker's 小脑 on an innocent) and must outlive the at most 30 s crow.
    - Angler Swordfish: `SwordfishStabService.resolveAimedCrow` (the server's own ray on volumes +0.25, strictly before
      every other candidate); `sparkdlc:swordfish_stab`; the Swordfish friendly-fire `shot_innocent`.
    - Mighty Force and the Ceremonial Sword strike: `BlackRavenCrowHits.meleeStandIn` at the top of their attack
      handlers (reach 4, line of sight); the sword dash: `onDashContact` after the puppet contact;
      `sparkdlc:mighty_force` (misfire `shot_innocent` / forfeit) and `sparkdlc:ceremonial_blade` (none).
    - Vendetta knife: `stabStandIn` in `VendettaKnifeService.use` (reach 3.5) and the client pick accepts the bound
      killer's crow; `VendettaTargetingPacketGuard` judges a crow id as its owner; `wathe:knife`; none.
    - Ninja shuriken and Witch Maiden crimson skull: vanilla collision already stops them on the crow;
      `projectileStandIn` hands the owner to their player branch; `crowBeforeDevice` skips the Seeker sweep for a
      nearer crow; `sparkdlc:ninja_shuriken_kill` / `sparkdlc:crimson_wither_skull`; none.
    - Ninja Knife and a Magician puppet's replayed revolver/knife/bat: `nearerOnLook` on their players-only server
      pick; `sparkdlc:ninja_knife_kill` / `wathe:gun` / `wathe:knife` / `wathe:bat`; none. A puppet's replayed punch
      (vanilla `attack()`, no reach check) picks players only (`MagicianPlaybackActionExecutor.pickPlayer`), so it
      never reaches a hidden body from afar.
    - NoellesRoles throwing axe: `BlackRavenCrowThrowingAxeMixin` (priority 900, before the Seeker sweep) hands each
      crow's owner on the tick segment to the axe's own `onEntityHit` (it pierces on); `noellesroles:throwing_axe`;
      none.
    - Potion Gunner: the shell bursts on a crow (vanilla collision; `crowBeforeDevice` before the Seeker sweep); only
      TR kills, and `PotionBlastResolver.addCrows` adds the owner of every crow the player rule catches (the 10×10×10
      cube and the shells' blast cover measured at the crow, `PotionBlastCover.catches`, since 2026-11-30; flags, reward);
      the backblast lane measures crows by the player rule (`backblastLane`);
      `sparkdlc:potion_shell` / `sparkdlc:potion_backblast`; none.
    - Murderous Witch Death Ray: `withPiercedCrows` adds every crow on the visible ray (volumes +0.2);
      `sparkdlc:pierced_by_ray`; none.
    - SparkStrength M67: `M67MatchBlastHits` → `onM67Blast` (sphere 5, shared blast cover); `killOwnerVia`,
      `wathe:grenade`; none. SparkStrength Serial Killer pistols: `SparkRoleApi.hitGunWorldTarget` →
      `onAddonGunShot` (SparkFactionAPI veto, `ShouldPunishGunShooter` custom punishment, `killOwnerVia`, `wathe:gun`).
    - SparkStrength Veteran knife, Coroner instant silent knife and Silencer knife: their HEAD takeovers in
      `KnifeStabPayload$Receiver` resolve a non-player id through `SparkRoleApi.crowMeleeStandIn` (reach 3 + 0.5) and
      run their own player path on the owner; `wathe:knife`; Veteran: `InnocentKnifeKillRules` 小脑
      (`wathe:shot_innocent`) as for any effective innocent; Coroner and Silencer: none (their own rules). In
      body-health mode the crow keeps that outcome (`WatheKnife.isStandIn`: the owner dies outright, no stance
      asked), while a stab at a player the pool covers follows the blade rules of `CONTEXT.md` (Body health): the
      Veteran and the instant Coroner stab only from the stance, which their use key raises at once (instant
      sharpening, owner 2026-11-30; their use key no longer stabs in body-health mode), and a Veteran use is spent
      by a lethal blow only; the Silencer sharpens like any knife, stabs from the stance and pays its cooldown for a
      lethal blow only.
    - SparkStrength Undercover tomahawk: the client gate accepts `isBlackRavenCrow`, the server strikes the owner from
      `crowMeleeStandIn` (reach 3 + 0.5, crit sound at the crow); `sparkdlc:tomahawk`; the tomahawk's 小脑 rule
      and its kill cooldown.
    - SparkStrength Bomber bomb drone: `DroneCombatService#detonate` calls `SparkRoleApi.killCrowsInBlast` after its
      player kills (radius 4, inside its `AttackOriginScope` blast); NoellesRoles `DEATH_REASON_BOMB` instance, the
      pilot credited; none. A grenade drone drops an ordinary M67 (covered by the M67 seam).
    - Not lethal to the Black Raven, so they never touch the crow: Taser, Shock Device, Holy Flash, Shriek Gun, Time
      Stealer Clock, Hunter traps, Taotie heads, and the Demon Hunter pistol (it kills only Jesters and frenzied
      players).
- **Perception.** `BlackRavenPerceptionCenter.of(player)` is Perception's distance centre; Raven Form's override
  answers the crow's position during a session.
- **Cooldown.** `cooldown/provider/RoleForcedCooldowns#blackRavenCrow` (`sparkdlc:black_raven_crow`, appended after the Mini
  Wither toggle) exposes it to the SparkFactionAPI forced-cooldown contract. The admin `clearCooldown` clears only the
  held item, so, like the Mini Wither toggle, it does not reach Raven Form.
- **Disguise.** The Raven Mask switch answers `window_active` while the crow flies; Raven Form refuses a disguised
  Raven (`disguised`).
- **Right-click (crow-world).** `BlackRavenCrowUseService` / `BlackRavenCrowUseRules` are Raven-owned copies of the
  Seeker car use (the Seeker's classes are untouched; only its two read-only vanilla-field accessors are reused):
  session-owned crow id, throttle (client 4 ticks, server 2), reach 3.0 from the crow's eye plus 1.5 server slack, an
  80° 3D look cone, outline sight ray, then Wathe small/train doors through `DoorInteraction.EVENT` with
  `ItemStack.EMPTY` and the body as the acting player (locked, key and jammed doors refuse with Wathe's tips), vanilla
  doors, trapdoors and fence gates sourced by the crow, buttons and levers. Never an item, entity or attack.
- **Homing Feather (归羽).** `BlackRavenFeatherRegistry` (from `SparkWitch`) registers the display-only item and the
  marker entity (both `sparkdlc:homing_feather`) and the particle `sparkdlc:black_feather`. The item is not in
  `SparkDlcItems`, is skipped by the SparkWitch tab and deletes itself in any player inventory. `handleDrop` spawns
  one `BlackRavenFeatherEntity` per session at the crow (silent refusal otherwise): it drifts down
  (`BlackRavenCrowFeatherRules`), rests, is visible to all within 64 blocks, cannot be picked up, hit, targeted, pushed
  or destroyed, reports its rest position through `updateFeatherPos`, and an expiring radius-2 chunk ticket keeps it
  ticking far behind the crow. It removes itself when its session no longer names it; every `ENDED` removes it first.
- **Landing.** `BlackRavenCrowLandingService` listens to `ENDED`: only `usesHomingFeather()` with a feather and a
  playing owner lands at the feather (a still-falling feather is projected to the floor); `BlackRavenCrowLandingSafety`
  (a copy of the package-private `RiftExitSafety`, driven by the public `RiftExitSearch` ring) picks the spot, else the
  owner stays at the body with `message.sparkdlc.black_raven_crow.feather_blocked`. A landing teleports (body
  yaw/pitch kept; the hold's per-tick pull-back passes the player's own yaw/pitch too, since `requestTeleport`'s
  rotation is absolute in 1.21.1), starts the 3 s `setLandingHoldUntil`, plays parrot fly 0.6 + phantom flap 0.5 at the spot, and
  swirls `black_feather` particles from 3 per tick to none: vanilla velocity-mode particle packets launched
  tangentially, the client particle turning its velocity by `SWIRL_TURN` each tick so it orbits (no custom packet).
- **Landing hold.** `ControlExpertStun.isStunned` answers true while `BlackRavenCrowLandingHold.isHeld` (server: world
  time; owner's client: until the server's zero sync), so the stun's interaction guards, payload deny-list, role
  refusals and client key lock apply with free mouse look. The hold service pulls a drifting player back with a
  rotation-relative teleport, lets a drift over 4 blocks (another system's teleport) end the hold, and zeroes the field
  when time is up. The player stays visible and attackable.
- **Frozen body.** `BlackRavenCrowBodyGuards` fails the five Fabric use/attack callbacks in crow form (phase
  `sparkdlc:black_raven_crow_body` before default); `BlackRavenCrowBodyInventoryGuardMixin` drops slot clicks, drops
  and hand swaps; `BlackRavenCrowBodyPayloadGuardMixin` drops the stun deny-list except the four crow ids and
  Perception's `sparkdlc:use_skill`.
- **Blackout, voice, Fear, Blind.** A `BlackoutEffect.BEFORE` listener cancels blackout blindness in crow form without
  removing existing blindness (Wathe re-applies it every tick, so a later end is blind like any police). The voice
  plugin mutes a crow-form speaker after the Rift branch; they still hear. Fear keeps `black_raven_crow_move` on its
  list but drops it silently (`GrandWitchFearService.isSilentlyBlockedPayload`). The Blind's server sound probe treats a
  hidden body as SILENT and the cane never lists it; the crow is an ordinary non-player source.

Blackout sight (sabotage feature, `sabotage/BlackoutSight*`, `sabotage/BlackoutLineSight*`,
`sabotage/BlackoutBlindnessLedger`). One owner-only S2C payload, `sparkdlc:sync_blackout_sight`
(`SyncBlackoutSightS2CPacket`: `active`, `lineSight`, then the receiver's own tablet links), carries both halves:
- **Instinct.** `BlackoutSightRules.keyMayReveal`: in the dark the instinct key reveals only teammates who already
  know each other (killer tablet links, the witch faction, the Corrupt Cop with Team Jiahao); the client releases the
  key per target (`BlackoutSightClient.highlight`). Dead viewers, spectators and Wraiths are exempt; a Rift Gate
  occupant, a living spectator who keeps instinct, is not (`RiftSessionService.isInside`).
- **Line vision** (owner 2026-12-02). A player the blackout itself leaves in the dark gets an 8-block line view of
  blocks, drawn on the client when `BlackoutSightClient.lineSightGranted()`. The server decides, in one of two ways.
  A plain Wathe blackout (`BlackoutLineSightRules.granted`): a Wathe blackout is on, the player is
  Wathe-playing-and-alive and not a spectator, Wathe applied its blackout Blindness to the player this tick or the
  last, the player has Blindness, has no Night Vision, and no other source blinds them. A lights-sabotage outage
  (`grantedInOutage`, since 2026-12-05: the outage blinds nobody, and with Wathe's shop entry gone it is the only
  blackout a round can start, so before this no round ever showed the lines): the same, except that the mark is the
  blackout Blindness the outage skipped for the player this tick or the last, and the player must have no Blindness
  at all, since any they have comes from something else. Either way killers, the Veteran, the Undercover, the Savior
  and anyone on gin (Night Vision) get nothing; the Blind, crow form, gin immunity, witch-faction immunity and every
  other `BlackoutEffect.BEFORE` cancel get nothing (never marked); and a player also blinded by anything else stays
  fully blind while that lasts.
- **Which Blindness is the blackout's** (`BlackoutBlindnessLedger`). `SabotageBlackoutEffectsMixin` runs Wathe's own
  Blindness call inside `applyingBlackoutBlindness`; `mixin/sabotage/BlackoutBlindnessObserverMixin` observes, without
  cancelling, the `onApplied` step of `LivingEntity#addStatusEffect` (reached when the effect was added, lengthened or
  absorbed; not when refused or cancelled, e.g. by the Wraith isolation) and `onStatusEffectRemoved`. Blindness that
  lands during Wathe's call marks the player with the server tick; Wathe repeats it every tick of a blackout after
  `BlackoutEffect.BEFORE`, so a cancel that starts mid-blackout (crow form) ends the grant within a tick whatever the
  listener order. In a lights-sabotage outage the same wrapper skips Wathe's call and marks the player with the tick
  instead (`outageDarkened`), so the mark follows the same players at the same pace. Any other Blindness, from this mod, NoellesRoles (a base spirit drunk without ice) or anything
  else, is recorded with the tick it runs out (vanilla infinite = forever) and forgotten the moment Blindness leaves
  the player. That covers, with no registration: the Grand Witch Blindness spell, the Shriek Gun, Potion Gunner
  shells, Noa's dog punishment, the Control Expert Taser and Shock Device, Sherry's wrong deduction, the restricted
  Wraith, Taotie heads, Natsume hypnosis and Book Fangs, Black Raven Perception, the Specter trigger, the Fire
  Poker's mana hit, Close Quarters' parry, the Last Stand and Depression fake deaths (and their effect restores), and
  the NoellesRoles base spirit.
- **Vetoes** (`BlackoutLineSightVetoes.register(Predicate<ServerPlayerEntity>)`): blinding that is not Blindness
  registers from its own wiring; the sabotage feature names no role. Registrants: the Holy Flash
  (`HolyFlashFeatureService`, `HolyFlashComponent#isActive`) and the Kidnapper's Knockout Drug control
  (`KidnapperKnockoutService`, `KidnapperControlGuards::isLocked`). The Perfumer's Cooling Oil only blurs, so it is
  not a veto. A new blinding source that is not vanilla Blindness adds itself here.
- **Sync.** `BlackoutSightService` sends a player only when their payload changed: on a blackout edge and once a
  second while it lasts (links and grant), every tick in between for the grant alone, and on join, respawn, world
  change and round reset (`clear`, which also forgets the ledger rows of that world's players). The payload is S2C
  only, so it has no row in `config/payload-policy/actions.tsv` (C2S only); both sides run the same jar version
  (handshake), so the added boolean needs no compatibility path. It carries a yes/no about the receiver alone: no
  role, UUID other than the receiver's own links, or name.

## Hot-Path Caches and Cadences

Performance pass 2026-10-22. Each entry names a cache or cadence on a hot path and what keeps it exact. A change to one
of these paths must keep its invalidation; everything not listed recomputes per call.

Client (render thread):
- `client/render/LocalViewerSnapshot`: a per-world-pass memo of local-viewer facts (role, liveness, Wraith state, Black
  Raven eligibility and Perception, Curser confusion, Control Expert block, Fear, Blind view, the Wraith and Raven
  viewer halves). It memoizes only between `WorldRenderEvents.START` and `END`, on the render thread, for the player,
  world and confirmed flag captured at START; every other call (ticks, HUD, screens, packets) recomputes. It is closed
  at `MinecraftClient#render` HEAD (`WraithMinecraftClientMixin`), START/END_CLIENT_TICK and disconnect. It never caches
  the instinct key (`isPressed`/`isInstinctEnabled`): SparkStrength Blackout and the USEC cloak release it per target.
- `client/sabotage/linesight/BlackoutLineSightView`: the blackout line vision decides once per main world pass at
  `WorldRenderEvents.START`, reading the server grant first (every other client leaves there) and Iris once per frame;
  the fog hooks, the capture and the composite only read that decision.
- `WitchInstinctSuppressionClientHooks` resolves SparkTraits `isFinalMomentActive` once (latched when absent) and reads it
  only when Fear or Obscure would suppress, since an active Final Moment only ever lifts a suppression. The swallowed
  check calls `NoellesTaotieSeekerBridge.isSwallowed` directly.
- Condition order only (pure `&&`, same answers): `WitchFactorClientHooks` checks carrier/Emma before the hard-hide
  gates; the Orthopedist hook and HUD and the Guardian Angel preview run `canSee` last; `WitchCohortRoleNameMixin` and
  `InsiderCohortRoleNameMixin` skip their raycast unless the viewer's raw role is witch-faction / Team Jiahao.
  `HunterRules.trapVisibility` has a lazy `BooleanSupplier` overload, and the trap outline listener uses
  `HunterTrapVisibilityHelper.isVisibleThroughWalls`, which never raycasts (line of sight only separates DIRECT_ONLY
  from HIDDEN). `WraithEntityInvisibilityMixin` returns early when the entity is already visible;
  `WraithMinecraftClientMixin`'s `hasOutline` veto deliberately does not, because it runs before Wathe's
  `hasInstinctOutline` and must still cancel it.
- HUD text caches (Seeker status, USEC ammo, Tarot table, Blind kit lines, Fiend Dash/Feign) key on their snapshot or
  parts plus the current `Language` and `TextRenderer` instances and `client/text/HudFontOptions` (Force Unicode Font
  and Japanese Glyph Variants, which swap glyph filters without a reload), so a language, resource or font-option change
  re-measures. A Tarot table that fell back to white for an unregistered faction is never reused.
- `SeekerCctvOverlay` batches each group of fills through `InventoryCardPaint.batch` (same order, text after).
  `SeekerCarUseClient` casts the car aim once per frame (cleared at `WorldRenderEvents.START`). `SwordfishCrosshairMixin`
  memoizes `showsTarget` per Wathe `CrosshairRenderer.renderCrosshair` call (a HEAD inject clears it).
- The crosshair aim wrappers (`MagicianPuppetAim`, `BlackRavenCrowAim`, `SeekerDeviceRaycast`'s knife target) query
  candidate entities first and return the original target when there are none.
- `NinjaGrappleClientPull` tracks hooks through Fabric `ClientEntityEvents` (weak references) and searches the world only
  while one is loaded. `UsecBoltWatchClient` skips a tracker tick that is provably a no-op (ticked since its reset, never
  carried a rifle).
- `BlackRavenPerceptionScreenEffects` reads the Last Escape parameters straight from SparkTraits'
  `DepressionScreenEffects.getLastEscapeComposition` (SparkDLC: the reflective `LastEscapeTraitsVisionBridge` and its
  protocol-version cache are gone; the neutral answer is one shared read-only array), and the screen effect returns
  early off a confirmed server when no processor is open. The owner inventory card visits the owner's traits through
  `SparkTraitsApi.visitOwnerInventoryTraits` every frame; the former V1 presenter handshake is gone.

Server:
- Specter sweeps (PR #207): `SpecterOtherworldService` (Otherworld slowness) and `SpecterPeachwoodService`
  (sword distribution) run every 10 server ticks and return at once while no world window is open (the sword sweep
  still strips swords from players who no longer qualify).
- `util/RaycastShapeScope` is a per-thread depth counter (`enter`/`exit` in `finally`, `query` kept); `isRaycast()` means
  depth above zero.
- The Wraith and Fisher door-passing mixins test the block type first. `WraithStateService` reads `getNullable`.
  `WraithCollisionRules` and `WraithPresence` cache NoellesRoles' `no_collision` RegistryEntry; absence is looked up
  again, never latched.
- `JudgeWorldComponent` compares viewers without allocating. JOIN syncs the Judge world component to the joiner only:
  Fabric fires JOIN before the joiner is added to its world, and CCA syncs world components to it in `sendWorldInfo`.
- `SaintKarmaRuntime` skips players without a Karma entry whose mirror is clear; `EmmaLifecycle` skips the empty penalty copy.
- `VendettaKnifeLoadoutService` reconciles the entitled Vendetta every world tick; the stray-knife sweep for everyone
  else runs once per 20 ticks per player, offset by entity id (owner decision 2026-10-22), so a stray knife can stay up
  to 1 s (drops stay blocked by the mixins). Since 2026-12-01 it takes a knife only from a holder who is not playing
  and alive (`VendettaKnifeRules.keepsKnife`); a living participant's knife is never a stray.
- `PlayerHitboxHistory` keeps recording every tick everywhere: off-match shells and early-round rewinds read across
  round edges. `SparkTraitsApi.isLastEscapeActive` is a plain static call.
- The Coroner queries (`CoronerService`) and the junction-box weapon hit are direct calls since the fusion (before, each
  bridge resolved its reflection once); `ShadowJesterShowdownBridge` calls the pinned NoellesRoles component
  directly. `CeremonialSwordDashService.DASHES` is cleared on SERVER_STOPPING.
- The Charon owns three per-tick sweeps, all no-ops for an idle round: `FerrymanPardonService.tick` walks the live
  player list once, reads each player's raw role and counts down a Charon's pardon and ferry cooldowns (syncing only
  when one reaches zero), and reads the world clock only while a pardon window is open or a 瞥视 mark is waiting out its delay; `FerrymanFeignService.tick`
  counts down every player's `sparkdlc:ferryman_feign_veil` (kept because instinct is drawn per client; it syncs only
  when a veil ends) and then acts only on players whose feign is active (camera pin, anchor pull-back, wake-up at the
  deadline); `FerrymanMomentService.tick` returns per world at once unless a Soul Moment runs, then prunes fallen souls
  and spawns soul-fire particles every third tick. None allocates for an idle round or syncs unless a value changed.
- `BlackoutSightService.tick` checks every player's blackout line vision grant every tick of a blackout (map reads,
  two status-effect reads and the vetoes' component flags) and sends only when it changed; outside a blackout it does
  nothing but compare the blackout state. `BlackoutBlindnessLedger` is pruned when a blackout ends, cleared on server
  stop and per player on round reset.

Network:
- `HunterTrapEntity` zeroes and syncs its velocity only when it was non-zero.
- `KidnapperControlComponent` syncs on start, on end and when the HUD's shown second changes; the client counts down
  locally but never below the first tick of the shown second, so the HUD and client `isControlled()` change exactly
  when the server's sync arrives. The controller's action bar is still sent every tick (other action-bar messages are
  overwritten the next tick), and the teleport still runs every tick.
- `MagicianPlayerComponent` syncs its timers when the shown second changes (at most once per tick) with the same client
  countdown floor, so READY shows only after the server's zero; role assignment sends one sync (`syncOnceAfter`).
- Periodic owner-only cooldown resyncs (Black Raven crow, Mini Wither, Apprentice, Orthopedist, Wraith task count,
  Vendetta) go to the owner only (`KEY.syncWith(owner, …)`); every write to a field other players see still syncs to
  all, and the Apprentice stays broad while an exposure runs.
- `WitchFactorWorldComponent` remembers per recipient what each client holds (`sentViews`) and syncs a recipient only
  on a difference; `WitchFactorService.onRoleChanged` syncs only when `recover()` removed a factor. An explicit
  `sync()` after a ledger change uses the same per-recipient diff (2026-11 review pass, second wave), so spreading a
  dormant factor, which is in nobody's view, sends nobody a packet.

2026-11 review pass, second wave (authority, private state and request cadence):
- The shared `sparkdlc:use_skill` dispatch (`WitchSkillUseService.use`) asks
  `SparkTraitsApi.isRoleSkillBlocked` after the role, life and Fear gates and before
  every registered skill, with the shared "unavailable" line. It is the rule the dedicated handlers already apply
  (Last Escape, or a silenced effective killer); the bridge fails open without SparkTraits, and Wathe-dead Wraiths
  never reach it.
- `WitchPlayerComponent` shares its private state (active skill, cooldown, mana, sword progress) with the owner,
  creative players and spectators who are not living round participants (`WitchPlayerSyncCodec.seesPrivateState`,
  one predicate for the recipient gate and the writer). A living player in spectator mode (Rift Gate occupant,
  Taotie-swallowed, feigning) receives nothing. No SparkWitch client code reads another player's copy.
- `BlackRavenMarkPlayerComponent` syncs a mark or its clear to the marking Raven alone (the packet's one bit is true
  only for that Raven; the victim and other tracking Ravens used to get a packet at the moment of the hit). CCA's
  tracking-start sync still follows `shouldSyncWith`.
- `HannaComponent` syncs writes of the owner-private ready and penalty ticks to the owner alone unless a float is set;
  `WraithPlayerComponent.setPromotionPending` syncs to the owner alone unless the call imported legacy data.
- The Grand Witch's Voodoo immunity also sits at the head of Wathe's `killPlayer`
  (`mixin/role/witch/grandwitch/GameFunctionsGrandWitchVoodooMixin`, the Witch Maiden guard's shape, non-forced kills only), so NoellesRoles'
  earlier `allowWithoutBody()` for a Taotie-swallowed victim no longer lets the curse through. The `KillPlayer.BEFORE`
  listener in `WitchFactionProtectionPolicy` stays registered with the same rule.
- The Raven Form crow's block aim (`BlackRavenCrowPilotClient.crowBlockTarget`) goes through
  `BlackRavenCrowUseRules.attributeHit`, like the Seeker car's, so a steep click on a door half is no longer refused
  by the server's hit tolerance.
- Request cadence: `MagicianPlayerComponent.setSelectedTarget` ignores an unchanged pick and a changed one is sent by
  the next tick; `NatsumeService.requestMenu` answered at most one menu per tick per caster (the menu was removed on
  2026-12-04); a refused `rift_exit` is
  not searched again within the same tick (`RiftSessionRules.mayRetryBlockedExit`; exit still has no stun, Fear or
  cooldown gate). When a dead owner loses the Magician role with a live puppet (a death that converts into a Wraith),
  the puppet ends with the same `PLAYBACK_FINISHED` replay line the playback tick records.

2026-11 review pass, third wave (connection edges and per-tick cost):
- Server disconnect cleanup: `util/ServerDisconnectCleanup.register((player, server) -> ...)` is how a module registers
  per-player cleanup for a leaving player (40 registrations, each still at its own module, in its old order). Fabric
  fires `ServerPlayConnectionEvents.DISCONNECT` once, usually from `channelInactive` on a Netty thread, where those
  cleanups used to edit inventories, components, entities and plain maps. The helper runs them on the server thread
  and keeps the order they were written for: before Wathe's ESCAPED kill (its listeners sit in the
  `sparkdlc:disconnect_cleanup` phase, ordered before the default phase where Wathe queues the kill with
  `server.execute`; the Dominator forced-shot and Schrödinger's Cat phases are the precedent) and before vanilla
  saves the player (`mixin/minecraft/ServerPlayNetworkHandlerDisconnectCleanupMixin` drains what is still queued at the head of
  `onDisconnected`, which leads to `PlayerManager.remove`). Each task runs once. `PlayerHitboxHistory`, Junker, the
  Hunter aim claims and the Magician keep their own default-phase `server.execute` (after the kill); the Dominator
  and the Cat keep their own early phases. One seam for all of them stays an owner decision.
- Client connection edges: `SparkDLCClient.resetConnectionState()` (login INIT, login DISCONNECT, play DISCONNECT;
  all off the client thread) clears the volatile confirmed flag at once and hands the rest to the client thread.
  Every module that resets per-session state on play DISCONNECT also resets it on JOIN, because a proxy backend
  switch re-joins without DISCONNECT or login INIT; play-phase state only arrives after JOIN, so nothing of the new
  session is wiped. The confirmed flag is never reset on JOIN (a direct connection's login query set it for this
  same connection), so a switch to a backend without SparkWitch still leaves it set: open owner call.
  `BlackRavenPerceptionScreenEffects.close()` defers to the render thread like its Specter and scope siblings.
- Per-tick cost with unchanged results: `WitchFactorWorldComponent` builds the living role-colour set once per pass;
  the Angler pufferfish tests contact before the role and participant lookups; the Dominator gaze tests the
  one-block distance before the liveness and Wraith reads.

Owner decisions 2026-11 on the review pass's open items:
- Kidnapper control also blocks role skills and the shop on the server (the stun deny-list); hotbar selection stays
  client-only. See the Kidnapper entry.
- Savior observation is sampled per kill attempt, not per tick. See the Savior entry.
- Free failed factor casts are closed (`WitchFactorService.attemptSpread` / `SpreadOutcome`): a refusal that only
  hidden state explains (the target holds a dormant factor, or its role carries none) spends no quota and inserts
  nothing, but the Grand Witch and Emma pay mana and cooldown and get the same answer as for a spread. A refusal the
  caster can see the reason for, or that hits every target alike, stays free: no target, a SparkFactionAPI veto, a
  closed quota, a mature holder in the caster's own view, Emma's explicit "invalid target" / "no capacity" lines.
  Open refusals are judged first, so a hidden one is only reported where an ordinary target would have succeeded.
- The Guardian Angel's shield is not spent on the four Knight duel deaths (`duel_suicide`, `duel_failed`,
  `duel_interference`, `duel_target_stolen`: forced kills it could never stop). Mental breakdown and the ESCAPED disconnect are unchanged.
- The Magician (ability and disguise pick), the Saboteur, the Bell toll and the Murderous Witch's Death Ray (opening,
  firing, and the armed window, which closes when the round leaves ACTIVE) require the game status to be exactly
  ACTIVE, like the newer roles; Wathe's `isRunning()` is also true during the post-win STOPPING fade.
- `GuardianAngelFeatureService.resumePlayer` (no caller: a reconnecting Guardian Angel is terminated on join) is
  deleted.

## Tofana Elixir Vocabulary

- **Tofana protection**: A single-use protection granted by possessing Tofana Elixir. It cancels one otherwise valid, non-forced Wathe kill by another active player and consumes one elixir.
- **Tofana retaliation**: The follow-up kill attempt against the player whose Wathe kill was cancelled by Tofana protection. It is a normal, non-forced Wathe kill attributed to the protected holder.
- **Tofana chain**: A finite sequence in which Tofana retaliation is itself cancelled by another Tofana protection, consuming one elixir at each link.
- **Holder**: Any player carrying Tofana Elixir in their main inventory, hotbar, or offhand. Tofana protection is not restricted by role.

## Verification

Use the Java 21 runtime explicitly:

```sh
export JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home
export PATH="$JAVA_HOME/bin:$PATH"
./gradlew --no-daemon --no-watch-fs --console=plain --no-parallel --max-workers=1 test verifyAll compileJava compileClientJava
git diff --check
```

GitHub Actions (`.github/workflows/build.yml`, since 2026-10-30) runs `build verifyAll`
and a whitespace check on a fresh clone for every PR and every push to `main`, and
uploads the jar as a 14-day artifact. It has no `src/test`, so it runs no unit tests and skips the local-only
architecture contract tests; the command above stays the full local check.

`verifyAll` also runs `verifySoundAssets`: every `.ogg` under `src/main/resources/assets` must be exactly one
Vorbis stream. Minecraft decodes only the first Ogg stream, so a file with embedded cover art that ffmpeg re-muxed into
a Theora stream plays silence (the Knight duel track shipped that way in #169). When re-encoding, keep audio only:
`ffmpeg -i in.ogg -map 0:a:0 -vn -map_metadata -1 -c:a libvorbis -q:a 4 out.ogg`.

Run a full sequential `build` for a release or after packet, NBT, resource,
metadata, mixin, or cross-module changes. Do not overlap SparkWitch and sibling
SparkFactionAPI clean/build tasks.

Client mixin changes also need `verifyUpstreamMixinSelectors`, which `verifyAll` runs and `build` and `check` do
not: for every entry in `watheClientMixinContracts`
(`gradle/verify/upstream-selectors.gradle`) it checks the selector and `@At` target the remapped jar actually ships against the
pinned Wathe and NoellesRoles jars, and fails on a missing handler or provider method, selector
drift, or an injection weakened to `require = 0`.
Since BEAR WP3 (2026-11-05) the same task also checks `watheCommonMixinContracts`: common mixins on Wathe or
NoellesRoles members against the shipped `sparkdlc.mixins.json` `mixins` list, plus an optional pinned class-level
`@Mixin` priority where HEAD order is part of the contract.

`verifyAll` runs `verifyBlackRavenSeams` (`gradle/verify/black-raven.gradle`), which you can also run on its
own.
- **What it does.** It scans the pinned Wathe and NoellesRoles jars for every `isRole`,
  `getAllWithRole`, role-equality, and role-id-equality read of the roles a Black Raven can
  disguise as. Each site must match the classified list in
  `config/blackraven/acting_role_seams.txt`, with the same kind, role, owner method,
  tag, and count.
- **When it fails.** It fails on an unclassified site, on count drift, and on any dynamic `isRole`
  whose role argument is not an immediately preceding `GETSTATIC` of a `Role` field.
- **Tracked input.** The list is committed outside `src/main/resources`, so it never ships in the
  jar and the audit also runs on a fresh clone.

`verifyContractFiles` requires `docs/roles/CONTEXT.md`, `docs/roles/DOWNSTREAM_MIGRATION_NOTES.md`, and the API and
rule sources listed in `gradle/verify/contracts.gradle`. The contract tests in `localContractTests` are
required only when the local `src/test/` tree exists. A fresh clone skips them and prints how many
it skipped.

Provider bump checklist for the Black Raven disguise. The seam audit covers only the pinned Wathe
and NoellesRoles jars, so a SparkStrength or SparkTraits compatibility-floor bump needs these
manual checks:
- **Wathe or NoellesRoles pin bump:** re-run `verifyBlackRavenSeams` and re-classify
  every reported site. Re-check the `addToBalance` counts pinned by
  `GameFunctionsBlackRavenWalletMixin` (`require = 3`, `allow = 3`) and
  `MurderGameModeBlackRavenWalletMixin`.
- **SparkStrength or SparkTraits floor bump:** re-grep that provider's `isRole` call sites,
  including calls whose role argument is not a constant, and every `getRole` equality on an
  allowed disguise role. Classify each one as a self gate (widened) or an inspection (raw).
- **SparkStrength floor bump:**
  - Re-check the `sparkdlc:flashlight` id used by the Attendant disguise kit (`AttendantFlashlightService`).
  - Re-check the three `KillerTeamEconomyService` entries that ask the disguise's `WalletRule` first (`recordIncome`,
    `availableForPurchase`, `personalBalanceAfterPurchase`): a new purse entry must ask it too.
  - Re-check `DemonHunterSniffRules`, which reads the shop through M2 and must never see
    `psycho_mode`.
