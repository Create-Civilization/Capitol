# Sub-Claim Bugs (PR #24)

Bugs found reviewing the 3D-Subclaims PR (`subclaim-branch`). Severity worst-first. Fix #1 and #2 together — both need the real `BlockPos` threaded through `ProtectionManager`.

## Critical
- [x] **Protection resolved at a fabricated point (chunk-centre, y=64).** Every `ProtectionManager.check*` gets only a `ChunkPos`; callers in `PlayerInteractionEvents` discard the real `BlockPos` (`new ChunkPos(blockPos)`). `getSubClaimAt(Level, ChunkPos)` then fabricates `(getMiddleBlockX(), 64, getMiddleBlockZ())`. Result: a sub-claim only enforces if it happens to cover the chunk-centre column at y=64 — otherwise its perms do nothing, or get applied to the whole chunk. Breaks the enforcement half of the feature. Fix: thread the actual `BlockPos`/entity pos into the check methods.

## High
- [x] **DB SELECT on every protection check, uncached.** `getSubClaimAt` hits SQLite synchronously per block interaction / explosion block / fluid tick / crop trample / piston. No cache (team system caches via `chunkOwnerCache`). TPS risk on busy servers. Add a position→sub-claim cache.

## Medium
- [x] **Join sync bulk-sends every sub-claim, dedicated-server only.** `SubClaimEvents.onPlayerJoin` sends one `S2CSubClaimData` per `getAllSubClaims()` to each joiner — the anti-pattern `networking.md` warns against. Also `@EventBusSubscriber(value = Dist.DEDICATED_SERVER)` → no sync on singleplayer/LAN host, so borders vanish after a world reload. Move to lazy per-chunk sync; don't restrict to dedicated.
- [x] **Wand loses durability on rejected creation.** `SubClaimNamingScreen.confirm()` sends `C2SCreateSubClaim` then unconditionally `C2SDamageWand`. Server rejection (no perm / outside claim / overlap / dup name / too long) still burns 1 of 20 durability. Damage the wand server-side only after a successful create.
- [x] **`BoxCoords` normalization is broken (latent).** Compact constructor reassigns `minX` before computing `maxX = Math.max(minX, maxX)`, so reversed corners collapse the box (`(5,2)` → `(2,2)`). Masked today because all callers pre-order corners. Compute maxes from original values first.
- [x] **Sub-claim block checks ignore the exception whitelist.** `checkBlockAction`'s sub-claim branch calls `resolveSubClaimPermission` directly, never consulting the `ResourceMatcher exceptions` the team path uses. Whitelisted blocks become gated inside a sub-claim.

## Low
- [x] **Owner leaving orphans sub-claims.** `transferSubClaimsOnLeave` bails when no `owner`-role member remains (`leaderId == null`); the real owner's sub-claims are neither transferred nor deleted.
- [x] **FakePlayer bypasses sub-claim locks.** Create deployers/contraptions resolve to `ALLOW` whenever their chunk team matches the sub-claim team, ignoring the sub-claim bitfield — team machinery can edit a member's locked plot.
- [x] **Multi-chunk sub-claim only synced to centre-chunk trackers on creation** (`sendToPlayersTrackingChunk(centreChunk, …)`); edge-chunk trackers don't see the border until relog.
- [x] **`SubClaimProtection` skips bit 5** (`CROP_TRAMPLING` is `1L << 6`) — harmless now, a trap if anything iterates by ordinal.
