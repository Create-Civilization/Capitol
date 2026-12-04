# Networking
Chunk claim data is synced between server and client via NeoForge's networking layer. `CapitolNetworking` registers all packet types and routes them to their handlers.

### Packets
- **S2CChunkData** — server tells client a chunk is claimed (sends ChunkPos + Team data)
- **S2CChunkRemove** — server tells client a chunk was unclaimed
- **C2SChunkRequest** — client asks server for a chunk's ownership info
- **S2CSubClaimData** — server tells client a sub-claim exists (id, dimension, min/max XYZ); on a dedicated server, sent to a player on join for every sub-claim, and to players tracking the centre chunk on creation
- **S2CSubClaimRemove** — server tells client a sub-claim was removed (delete command, or an unclaim that intersects it)
- **C2SCreateSubClaim** — client submits a new sub-claim's name, dimension and box after the naming screen

### Manager GUI / mail packets (registrar `8`)
- **Role/member** — `C2SCreateRole`, `C2SEditRole`, `C2SSetRolePermissions`, `C2SDeleteRole`, `C2SMoveRole`, `C2SAssignRole`, `C2SKickMember`; the server answers any of them with `S2CActionResult(success, langKey, args)`.
- **Lifecycle** — `C2STransferLeadership`, `C2SLeaveTeam`, `C2SRequestDisband`, `C2SRespondDisband`, `C2SCancelDisband`.
- **Mail** — `C2SSendMail`, `C2SRequestInbox`, `C2SOpenMail`, `C2SMailAction` up; `S2CInboxPage`, `S2CMailBody`, `S2CMailUnread` down. The Inbox and Send tabs use only these. A new mail also sends the online recipients a fresh `S2CInboxPage`, so an open inbox updates by itself.
- **Team directory** — `S2CTeamDirectory` is one read-only snapshot per team (members, roles, pending invites, the team's custom sub-tabs, capability flags) so the team screens need no per-tab round trips; `C2SRequestTeamDirectory` asks for it and `C2SRevokeInvite` cancels a pending invite.
- **Custom sub-tabs** — `C2SCreateSubTab(name, colour)` adds one of the Sub-Claims section's custom tab filters. They are **personal**: each row carries an `owner_uuid`, they are capped at three per player per team, and `S2CTeamDirectory` hands each viewer only their own. The server re-checks the name (1-24 chars), the colour (one of the sheet's five) and the player's own three-tab cap, then broadcasts the refreshed directory, which each member reads with their own tabs in it. `C2SRenameSubTab(id, name, colour)` and `C2SDeleteSubTab(id)` edit or remove one: both are scoped to the sender's team *and* their own tabs (a forged id cannot touch another team's or another player's), and rename keeps the same name/colour checks.
- **Sub-claim detail and per-player permissions** — `C2SRequestSubClaimDetail(id)` answers `S2CSubClaimDetail(id, permissions, players)`: the sub-claim's shared bits plus every player holding their own set. `C2SSetSubClaimPermissions(id, bits)` writes the shared set, while `C2SSetSubClaimPlayerPermission(id, player, bits)`, `C2SAddSubClaimPlayer(id, username)` (resolves a name so anyone can be added, team-mate or not) and `C2SRemoveSubClaimPlayer(id, player)` write the per-player ones. Each one checks ownership again and sends the new detail back. A per-player set is exact: inside the sub-claim only those bits count, not the shared ones or the team's roles.
- **Team editing** — `C2SEditTeam` saves the team's name/tag/description/colour; the server re-validates every field and `MANAGE_TEAM`.
- **Manager GUI** — `C2SOpenManagerGui` up, `S2COpenManagerGui` down (the viewer's team, their permissions and the server's mail settings), opened by `/capitol menu` or the keybind; the sections read the shared snapshot below.

### Rate limiting
Read requests (`C2SOpenManagerGui`, `C2SRequestInbox`, `C2SRequestSubClaims`, `C2SRequestTeamDirectory`) pass through `RequestThrottle`, a per-player limit of 5/second, so a spammed request can't turn into packet spam. The limiter is cleared on logout.

Role, member and lifecycle changes refresh the Manager GUI by broadcasting `S2CTeamDirectory` to the team's online members (`TeamDirectoryManager.broadcast`), the same push the sub-tab flow uses, so an open Manager GUI re-reads without a per-viewer invalidation packet.

### Client Side
- `ClientClaimCache` stores a `HashMap<ChunkPos, Team>` of all known claims
- `ClientSubClaimCache` stores a `Map<UUID, SubClaimRenderData>` of synced sub-claim boxes for rendering
- `ChunkEvents` keeps the caches in sync: sends a `C2SChunkRequest` on chunk load, removes from cache on chunk unload, clears everything (both caches) on disconnect
- `ClientPayloadHandler` receives S2C packets and updates the caches
- `ServerPayloadHandler` receives C2S requests and responds with the chunk's owner from the database; also validates and persists `C2SCreateSubClaim` and damages the wand on `C2SDamageWand`
- `ClientMailCache` mirrors the last inbox page, open mail and unread count; cleared on logout with the other caches
- `ClientTeamDirectoryCache` mirrors the last `S2CTeamDirectory` snapshot; cleared on logout with the other caches
- `ClientSubClaimCache` also keeps the last `S2CSubClaimDetail`, which the sub-claim panel uses for its switches