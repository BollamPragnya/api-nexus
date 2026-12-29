# ADR 004 — Organization and workspace access

Phase 3. Every active account can create an organization and becomes its first organization admin. Organization admins inherit admin rights in each of that organization's workspaces. Other accounts, including global Super Admins, must join each workspace explicitly. An ordinary organization membership alone grants no workspace rights.

| Action | Organization admin | Workspace admin | Developer, QA Engineer, Viewer |
|---|---|---|---|
| Edit organization, create workspaces, manage organization members | Yes | No | No |
| Read workspace roster and activity | All in organization | Assigned only | Assigned only |
| Rename workspace and manage non-admin members | All in organization | Assigned only | No |
| Assign or remove workspace admins | Yes | No | No |
| Read organization activity and directory | Yes | No | No |

An organization admin cannot remove or demote themselves. A workspace admin cannot change an organization grant or promote an admin. Invitations expire in 48 hours and bind to the active account found by normalized email. Accepting a workspace invitation creates organization membership if needed. Send no email or link. Show pending invitations at sign-in and refresh the inbox every 30 seconds. Only the recipient can accept or decline. Recheck issuer grants on acceptance, lock scope changes, invalidate outstanding grants on removal and retain history pending a retention policy. Inherited access is calculated on every request. The UI clears remote state on scope changes. No global role grants implicit tenant access.
