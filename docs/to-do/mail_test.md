# Mail test matrix
Manual checks for the mail backend. Ran with an owner, a plain member, a role with "mailable" off, and a second team with and without `RECEIVE_EXTERNAL_MAIL` holders.

## Permissions
- [ ] Each target kind (members/roles/team-wide/external) is refused without its send permission.
- [ ] A role with the mailable flag off is refused as a group target.
- [ ] External mail is refused when disabled, the target team is missing, or it has no external-mail holders.
- [ ] System mail (invite, transfer, disband, role assign/remove) arrives with no sender.

## Limits
- [ ] Subject/body are trimmed, control chars stripped, and length capped.
- [ ] More than `maxRecipients` is refused.
- [ ] Each inbox stops at seven messages: an eighth send evicts that recipient's oldest mail instead of refusing the send.
- [ ] A mail shared by several recipients only loses the body once none of them still holds it.
- [ ] Inboxes with more than seven messages in an old world are trimmed on server start.
- [ ] Send and external cooldowns are enforced per player.
- [ ] `purgeMailOlderThan` removes only mail past `retentionDays` on server start.

## Views
- [ ] Inbox lists headers only; opening a mail fetches the body and clears its unread flag.
- [ ] Delete removes the mail for that player only.
- [ ] Unread counts push on login and update on send/read/delete.
- [ ] Recipients keep mail after the sending team disbands.

## Manager GUI Mail section
Run with an owner, a member holding only some `SEND_MAIL_*` bits, a member with none, and a second team.
- [ ] The Mail ribbon opens on **Inbox**, which shows up to seven rounded, outlined parchment boxes under the tabs: unread boxes carry a dot and a shadowed subject, read ones lose both, and the Inbox tab's tooltip shows the unread count.
- [ ] Sender names stay out of the boxes and appear as the hover tooltip for each box.
- [ ] Clicking a box opens the reader over the boxes with subject, sender, date and the wrapped body; a long body scrolls with the wheel or its bar.
- [ ] There is no inbox scrollbar or pager: seven boxes fill the page and any extra mail has already been evicted.
- [ ] With the Inbox open, a newly arriving mail appears immediately and the oldest box disappears without reopening the tab, even when the unread count stays seven.
- [ ] Back returns to the boxes and Escape closes the reader before the Manager GUI; switching sections also closes it.
- [ ] Delete in the reader removes the mail for that player only and the list is fetched again.
- [ ] **Send** shows only the kinds the viewer may address (members/roles/team/external) and says so when there are none; External is absent when the server disallows it.
- [ ] The members and mailable-roles tick-lists pick several targets, scroll past the visible rows, and keep their ticks while switching kind.
- [ ] The subject and message fields stop at the server's caps, and Send stays inert until there is a subject and a target.
- [ ] A send that the server refuses shows its red chat line and leaves the form intact; a successful send shows "Mail sent." and also leaves it as it was (nothing is cleared).
- [ ] With `enabled=false` the Mail ribbon is not in the row at all.
