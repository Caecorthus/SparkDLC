# ARTS stream — working notes (WIP file, deleted before the final commit)

Brief: scratchpad `sg-streams.md` + design section 6 + spec 3.4, 3.5, 4.1–4.9. Worktree `sg-arts` (`wip/sg-arts`).
Sub-worktree `sg-arts-effigy` (`wip/sg-arts-effigy`) is for an effigy subagent; cherry-pick its commits, then remove it.

## Decisions taken (keep when resuming)

- Entry: `GhostArtItem.use` (server) -> `GhostArtCasting.cast(holder, stack, art)`. Client `use` answers SUCCESS
  (StarRail's sidedSuccess). Block and entity clicks are FORWARDED to the item-use flow by `UseBlockCallback` /
  `UseEntityCallback` in the arts block of the hub (StarRail forwards block clicks so the art wins over the block):
  server side calls `player.interactionManager.interactItem(...)` so every UseItemCallback lock phase and the vanilla
  cooldown check apply through ONE path. While the item is on vanilla cooldown the callbacks PASS (a door still opens);
  item frames / armour stands / allays are always refused (`BoundItemRules.takesHeldStack`).
- Vanilla `interactItem` refuses `use` during an item cooldown on both sides, so the Echo's 25 s cooldown cannot start
  at the first cast (the return would be unreachable): it is set when the echo FINISHES, to `500 - elapsed`, so it ends
  at "first cast + 500" exactly as the spec. Shroud: 600 from its end (spec).
- Echo "same stack": no token (design: no token binding). Pending echo is per holder; any Echo art in hand returns;
  consumption settles on the remembered stack object if still in the inventory, else on any Echo art of the holder
  (stacks are fungible).
- Per-holder upkeep `GhostArtUpkeep` (END_SERVER_TICK), ticks for every online player with state, paused by
  `SackGhostClock.paused(holder)`; it alone counts SHROUD_REMAINING / ECHO_REMAINING / wail / parasites / motions.
  Shroud keeps vanilla Invisibility topped up to the remaining time.
- Guards (`art/GhostArtGuards`, item only): dropItem HEAD -> destroyed (returns null); slot clicks: CLONE refused, any
  click involving an art in a handler that is not the player's own `playerScreenHandler` refused; `canBeNested` false
  (bundles); decorated pot mixin; `shouldDropOnDeath` false + strip in `KillPlayer.AFTER` (not when Last Stand
  intercepted); round end: strip everyone + discard item entities.
- Mixins go after `item.rivallongblade.ServerPlayNetworkHandlerRivalLongbladeSwingMixin` in `sparkdlc.mixins.json`.
- Parasite execution: ONE `Attacks.strike(BodyHit.of(victim, source, caster, SACK_GHOST_PARASITE).outright().build(), kill)`.

## Steps

1. [ ] casting + seven arts + upkeep + motions (commit)
2. [ ] effigy entity AI + Effigy cast (subagent, cherry-pick)
3. [ ] guards + mixins + Shroud breakers
4. [ ] `SackGhostArtsGameTest` + gametest fabric.mod.json
5. [ ] docs (`docs/roles/CONTEXT.md`), `lang-keys.tsv`, `THIRD_PARTY_NOTICES.md`, damage-parity entry
6. [ ] build, verifyAll, runGameTest; delete this file; final report
