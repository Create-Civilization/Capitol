# Commands

All commands are registered under the `/capitol` prefix via `CapitolCommands`.

---

## /capitol help

Prints a formatted list of all available commands to the player's chat.

---

## /capitol menu

Opens the Manager GUI for the player from anywhere, no capitol block needed. The sections are ribbons along the top of the page, and you only see the ones you have permission for. Players without a team just get the empty page. The `open_menu` keybind does the same thing as the command.
See [teams](teams.md) and [roles](roles.md).

---

## /capitol team

Team management commands. Most subcommands require the player to be in a team already.

| Command    | Syntax                                                                 | Description                                                                                                                                            | Permission                           |
|------------|------------------------------------------------------------------------|--------------------------------------------------------------------------------------------------------------------------------------------------------|--------------------------------------|
| create     | `/capitol team create <name> <tag> <color> [description]`              | Creates a new team with the player as owner. Color accepts named colors (e.g. `red`, `gold`) or a hex string (e.g. `FF0000`). Description is optional. | None (must not already be in a team) |
| info       | `/capitol team info`                                                   | Displays the team's name, tag, color, description, and claim count.                                                                                    | None                                 |
| invite     | `/capitol team invite <player>`                                        | Sends a team invite to an online player. The recipient accepts or denies via `/capitol invites`.                                                       | `INVITE_MEMBERS`                     |
| kick       | `/capitol team kick <player>`                                          | Kicks a player from your team. Provides autocomplete suggestions for team member names.                                                                | `KICK_MEMBERS`                       |
| transfer   | `/capitol team transfer <player>`                                      | Transfers ownership to a member. Swaps the owner/member base roles atomically and updates the Capital's mayor.                                         | Owner or op                          |
| leave      | `/capitol team leave [new_leader]`                                     | Leaves the team. Owners must pass a new leader (promote + leave in one transaction), or disband if they are the last member.                           | None                                 |
| disband    | `/capitol team disband [approve\|deny\|cancel\|status]`                | Starts a disband. Every member holding `APPROVE_DISBAND` must approve; with no approvers, confirm with `/capitol team confirm_disband <team>`.         | `DISBAND_TEAM` / `APPROVE_DISBAND`   |
| role       | `/capitol team role create\|edit\|assign\|unassign\|members`           | Manage roles: create, rename, recolour, toggle a permission, reorder, list, delete, and assign/unassign to members. Rules live in `RoleManager`.       | Varies (see `RoleManager`)           |
| protection | `/capitol team protection <name>`                                      | Toggles a team-level protection setting by name. See `TeamProtectionCommand`.                                                                          | `MANAGE_TEAM`                        |
| player     | `/capitol team player <player> permission <perm>`                      | Toggles an individual permission override for a team member. `reset` clears all overrides. Overrides can't grant more than the actor holds.            | `MANAGE_ROLES`                       |
| forceload  | `/capitol team forceload ...`                                          | Manage forceloaded chunks for the team. See `TeamForceloadCommand`.                                                                                    | `FORCELOAD_CHUNKS`                   |

- `confirm_disband <team>` is the typed-name confirmation step for a team with no approvers (triggered by the [YES] button in the disband prompt).

---

## /capitol claim

Land claiming commands. The player must be in a team to use these.

| Command        | Syntax                          | Description                                                                                              | Permission     |
|----------------|---------------------------------|----------------------------------------------------------------------------------------------------------|----------------|
| chunk          | `/capitol claim chunk`          | Claims the chunk the player is standing in for their team.                                               | `CLAIM_CHUNKS` |
| radius         | `/capitol claim radius <n>`     | Claims every connectable chunk within radius `n` (1-8), waving outward from existing territory or a Capitol block area. Skips others' chunks and stops at the claim limit. | `CLAIM_CHUNKS` |
| sub_level      | `/capitol claim sub_level`      | Claims the Create sub-level the player is currently inside. Only registered if Sable is loaded.          | `CLAIM_CHUNKS` |

---

## /capitol info

Location-based info for where the player is standing.

| Command        | Syntax                     | Description                                                                                                                             | Permission |
|----------------|----------------------------|-----------------------------------------------------------------------------------------------------------------------------------------|------------|
| info           | `/capitol info`            | Prints the team that owns the current chunk (or unclaimed), plus the containing sub-claim's name, owner, bounds, permissions and protections if standing in one. | None       |
| info sub_level | `/capitol info sub_level`  | Prints the team that owns the current sub-level. Only registered if Sable is loaded.                                                    | None       |

---

## /capitol unclaim

| Command   | Syntax                       | Description                                                                                       | Permission       |
|-----------|------------------------------|---------------------------------------------------------------------------------------------------|------------------|
| chunk     | `/capitol unclaim chunk`     | Unclaims the chunk the player is standing in. Must be owned by the player's team. Blocked if it would cut remaining territory off from a Capitol block. | `UNCLAIM_CHUNKS` |
| radius    | `/capitol unclaim radius <n>` | Unclaims the team's chunks within radius `n` (1-8), peeling from the outside in. Keeps any chunk whose removal would orphan territory. | `UNCLAIM_CHUNKS` |
| sub_level | `/capitol unclaim sub_level` | Unclaims the Create sub-level the player is currently inside. Only registered if Sable is loaded. | `UNCLAIM_CHUNKS` |

---

## /capitol subclaim

Manages the player's own [sub-claims](subclaims.md). Most subcommands require the target sub-claim's ID (shown by `list`). To view a sub-claim's full details, stand in it and run `/capitol info`.

| Command    | Syntax                                     | Description                                                                                              | Permission                                              |
|------------|--------------------------------------------|----------------------------------------------------------------------------------------------------------|---------------------------------------------------------|
| list       | `/capitol subclaim list [all]`             | Lists your sub-claims; `all` lists the team's whole directory, which every member may read. | None                                                    |
| transfer   | `/capitol subclaim transfer <id> <player>` | Transfers one of your sub-claims to another team member (renamed on a name collision).                   | Owner / `MANAGE_SUB_CLAIMS_OTHERS`                      |
| rename     | `/capitol subclaim rename <id> <name>`     | Renames a sub-claim (unique per owner, 32 chars max).                                                     | Owner / `MANAGE_SUB_CLAIMS_OTHERS`                      |
| permission | `/capitol subclaim permission <id> <perm>` | Toggles a member permission bit for the sub-claim.                                                        | Owner / `MANAGE_SUB_CLAIMS_OTHERS`                      |
| protection | `/capitol subclaim protection <id> <key>`  | Toggles a protection bit for the sub-claim.                                                               | Owner / `MANAGE_SUB_CLAIMS_OTHERS`                      |
| delete     | `/capitol subclaim delete <id>`            | Deletes a sub-claim and pushes the removal to clients.                                                    | Owner / `MANAGE_SUB_CLAIMS_OTHERS` / team owner          |

The `<id>` argument is the sub-claim's UUID from `list`. Sub-claim owners can always manage their own;
the team owner and ops can manage any in their team.

---

## /capitol invites

| Command | Syntax                           | Description                                                                                            | Permission |
|---------|----------------------------------|--------------------------------------------------------------------------------------------------------|------------|
| accept  | `/capitol invites <team> accept` | Accepts a pending team invite. Adds the player at the team's default role and notifies online members. | None       |
| deny    | `/capitol invites <team> deny`   | Denies a pending team invite.                                                                          | None       |

The `<team>` argument autocompletes to the names of teams that have invited the player.

---

## /capitol mail

Send and read mail. All three commands drive the same `MailManager` calls used by the Manager GUI. An inbox holds the seven messages the Manager GUI can show as boxes, so `inbox` page 0 is the whole inbox; an eighth message evicts the oldest.

| Command | Syntax                                        | Description                                                                             | Permission                                        |
|---------|-----------------------------------------------|-----------------------------------------------------------------------------------------|---------------------------------------------------|
| send    | `/capitol mail send team <subject> <body>`    | Mails the whole team.                                                                   | `SEND_MAIL_TEAM_WIDE`                             |
| send    | `/capitol mail send role <role> ...`          | Mails everyone holding a mailable role.                                                 | `SEND_MAIL_ROLES`                                 |
| send    | `/capitol mail send member <player> ...`      | Mails one member.                                                                       | `SEND_MAIL_MEMBERS`                               |
| send    | `/capitol mail send external <team> ...`      | Mails a target team's `RECEIVE_EXTERNAL_MAIL` holders.                                  | `SEND_MAIL_EXTERNAL`                              |
| inbox   | `/capitol mail inbox [page]`                  | Lists the inbox (headers only); page 0 holds all seven.                                 | None                                              |
| sent    | `/capitol mail sent [page]`                   | Lists a page of sent mail.                                                              | None                                              |
| read    | `/capitol mail read <id>`                     | Prints a mail's body and clears its unread flag.                                        | None                                              |
| delete  | `/capitol mail delete <id>`                   | Deletes a mail for you only.                                                            | None                                              |

---

## Permissions

Commands are gated by a bitfield permission system defined in `Permission.java`. Each team member has a role with a permission bitfield. The relevant permissions for commands are:

| Permission         | Description                                               |
|--------------------|-----------------------------------------------------------|
| `MANAGE_TEAM`      | Rename/edit the team and toggle protection settings       |
| `KICK_MEMBERS`     | Required to kick players from the team                    |
| `INVITE_MEMBERS`   | Required to invite players to the team                    |
| `MANAGE_ROLES`     | Required to toggle individual player permission overrides |
| `ASSIGN_ROLES`     | Required to assign roles to members                       |
| `CLAIM_CHUNKS`     | Claim land for the team                                   |
| `UNCLAIM_CHUNKS`   | Unclaim team land                                         |
| `FORCELOAD_CHUNKS` | Manage forceloaded chunks                                 |
| `DISBAND_TEAM`     | Start a team disband                                      |
| `APPROVE_DISBAND`  | Approve or deny a pending disband                         |
| `SEND_MAIL_MEMBERS`/`SEND_MAIL_ROLES`/`SEND_MAIL_TEAM_WIDE`/`SEND_MAIL_EXTERNAL`| Send mail to that kind of target |
| `RECEIVE_EXTERNAL_MAIL`| Be a valid recipient of another team's mail           |
| `ASSIGN_MAYORS`    | Set or clear a capitol block's mayor                      |
| `MANAGE_SUB_CLAIMS_OTHERS` / `VIEW_ALL_SUB_CLAIMS` | Act on (`MANAGE_SUB_CLAIMS_OTHERS`) or read (`VIEW_ALL_SUB_CLAIMS`, read-only) other members' sub-claims |

See `Permission.java` for the full list of gameplay permissions (block interaction, containers, entities, etc.).
