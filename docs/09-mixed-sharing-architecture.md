# 09 — DL2 Mixed-Sharing Architecture

**Status:** Milestone 1 specification  
**Decision:** D6 — per-user/per-session isolation plus controlled shared workspace  
**Implementation status:** Specification and scaffolding only; no sharing UI or server component in Milestone 1.

---

## 1. Objective

DL2 must support both private and shared migration assets on a single Windows machine without weakening user isolation or introducing a network service.

The design has two independent concerns:

1. **Execution isolation** — every running JVM has its own writable config, status, temp, logs, and checkpoints.
2. **Content sharing** — selected project files, connection definitions, mappings, and templates can be stored in a controlled shared folder and read by authorized users.

Sharing content must never merge execution state or credentials.

---

## 2. Storage model

### 2.1 Private (default)

```text
%LOCALAPPDATA%\DL2\DataLoader\profile\
  projects\
  connections\
  mappings\
  templates\
  security\
  logs\
  state\
  sessions\
```

Private content is owned by the user. It is not visible to other standard users.

### 2.2 Shared

```text
C:\ProgramData\DL2\DataLoader\Shared\
  projects\
  connections\
  mappings\
  templates\
  catalog\
  locks\
  audit\
  quarantine\
```

Shared content is installed/created by an administrator or an authorized sharer. It is not a per-session runtime directory.

### 2.3 Session runtime

```text
%LOCALAPPDATA%\DL2\DataLoader\sessions\<session-id>\
  config\
  status\
  tmp\
  logs\
  session.lock
```

Session runtime is always private. No shared file is opened for write during a run.

---

## 3. Security groups and ACLs

### 3.1 Groups

Recommended local or domain groups:

| Group | Purpose | Rights on shared tree |
|---|---|---|
| `DL2-Shared-Readers` | Users allowed to use shared assets | Read & execute, read |
| `DL2-Shared-Authors` | Users allowed to create/edit shared assets | Modify on `projects`, `connections`, `mappings`, `templates`; read elsewhere |
| `DL2-Shared-Admins` | Administrators/owners | Full control |
| `DL2-Shared-Auditors` | Read-only audit access | Read on `audit`, read on catalog |

A user may be in both Readers and Authors. Authorship does not grant credential access.

### 3.2 ACL baseline

Shared root:

| Principal | Rights |
|---|---|
| `BUILTIN\Administrators` | Full control |
| `NT AUTHORITY\SYSTEM` | Full control |
| `DL2-Shared-Admins` | Full control |
| `DL2-Shared-Authors` | Read & execute; Modify on content subfolders only |
| `DL2-Shared-Readers` | Read & execute |
| `BUILTIN\Users` | No access |
| `Everyone` | No access |

Subfolders:

- `locks` — Authors create/write their own lock files; delete only own files; admins full.
- `audit` — append-only for the application service identity; ordinary users read only.
- `quarantine` — Authors read; admins full.
- `catalog` — application writes via a controlled service or an elevated maintenance tool; users read.

### 3.3 Fail-closed rules

- If the shared root ACL grants write to `BUILTIN\Users` or `Everyone`, DL2 refuses to use it for shared writes and reports a configuration error.
- If the security group cannot be resolved, shared write is disabled; read-only use may be allowed if ACLs permit.
- If a shared path is on a network share, it is treated as unsupported for v1 unless explicitly validated; file locking and ACL semantics are not assumed.
- Reparse points/symlinks inside the shared tree are rejected to prevent traversal.

---

## 4. Shared content model

### 4.1 Project package

A shared project is a directory, not a single opaque file:

```text
<project-id>/
  project.json
  project.lock.json          (transient, authoritative lock metadata)
  revisions/
    <revision-id>/
      project.json
      manifest.json
      signature.json         (optional integrity metadata)
  attachments/
    mappings/
    templates/
```

Rules:

- `project.json` contains no secrets.
- A project revision is immutable once published.
- `current.json` (inside the project directory) points to the active revision.
- The lock file governs edit sessions, not execution. Execution uses an immutable revision snapshot.

### 4.2 Connection definitions

Shared connection definitions contain:

- connection ID, display name, dialect,
- host/port/database/schema (if non-secret),
- TLS mode and allow-listed properties,
- **credential reference**, never username/password/token.

Example credential reference:

```json
{
  "credentialRef": "dl2://user/{userSid}/connection/{connectionId}"
}
```

The credential is resolved from the executing user's DPAPI-protected secret store. A shared connection cannot be used until the user has enrolled their own credential for it.

### 4.3 Mappings and templates

- Shared mappings are versioned and immutable after publication.
- Templates may be copied into a private project; the copy records the source template revision.
- A shared mapping cannot reference a private credential or private project file.
- Included files are referenced by content hash, not by absolute path.

### 4.4 Catalog

```text
catalog/
  projects.index.json
  connections.index.json
  mappings.index.json
  templates.index.json
```

The catalog contains metadata and revision hashes. It is an index, not the source of truth. Rebuild is possible by scanning the shared tree.

---

## 5. Locking and edit conflicts

### 5.1 Lock acquisition

To edit a shared project:

1. Resolve the project and current revision.
2. Create a lock request containing project ID, user SID, session ID, PID, machine name, timestamp, and intended base revision.
3. Atomically create `project.lock.json` with `CreateNew` semantics.
4. If the file exists:
   - if the owner is alive and the lease is valid, deny with owner information;
   - if the lease is expired, quarantine the stale lock and retry once;
   - never silently delete another live user's lock.

Lock lease:

```text
default = 30 minutes
heartbeat = every 5 minutes
maximum = 8 hours, then explicit renewal required
```

The lock is advisory for the UI and enforced by the application. It is not a substitute for NTFS permissions.

### 5.2 Editing

- The editor works on a private working copy seeded from the locked revision.
- The shared tree is not edited in place.
- On save:
  1. verify the lock is still owned by this session,
  2. verify the base revision still matches `current`,
  3. validate the project schema and references,
  4. write a new immutable revision directory,
  5. update `current.json` atomically,
  6. release the lock,
  7. append an audit event.

### 5.3 Conflict handling

If the base revision changed while editing:

- Do not overwrite.
- Present a three-way comparison: base, current shared, user's working copy.
- Allow:
  - rebase onto current and re-apply,
  - save as a new private project,
  - save as a new shared project with a new ID (authorized users only),
  - discard.
- Record the conflict and resolution in audit.
- Never auto-merge executable/migration semantics silently.

### 5.4 Versioning

- Revisions are immutable directories named by timestamp + random suffix or content hash.
- `current.json` is atomically replaced.
- A revision references exact mapping/template content hashes.
- Retention is configurable; no automatic deletion of the active revision or audit.
- A project can be exported/imported as a signed package for offline transfer.

### 5.5 Locks and execution

- Execution does **not** take the edit lock.
- Execution snapshots the selected revision into the per-session run area.
- A shared project can be executed by multiple users concurrently using the same immutable revision.
- Editing a project while another user executes it does not affect the running snapshot.

---

## 6. Credentials and identity

- Shared project files never contain credentials.
- Shared connection definitions contain a reference only.
- Each user enrolls credentials separately in their DPAPI-protected store.
- A shared definition can require a named credential type (for example, "Snowflake key pair"), but not the secret value.
- Execution identity is the signed-in Windows user, not a shared service account.
- If a scheduled task is used, it runs under a dedicated service account with its own protected credential store; it must not impersonate a human user's secrets.
- Credentials are redacted from shared audit and support bundles.

---

## 7. Execution visibility

"Controlled execution visibility" means:

- each user can see their own runs by default;
- an authorized group can see run *metadata* for shared projects (status, counts, timestamps, actor SID, project/revision, error class) without row data or secrets;
- visibility is enforced by ACL on the shared audit/status area and by application checks;
- no cross-user access to private logs or private project files;
- export of shared run metadata is audited.

Live execution control (cancel another user's run) is **not** part of v1 and requires a separate decision.

---

## 8. Audit

Shared audit is append-only JSONL under `Shared\audit\`:

- project create/edit/revision publish,
- lock acquire/release/expire,
- conflict detected/resolved,
- shared connection create/edit,
- execution registered/started/completed/failed for a shared project,
- ACL/group change detected by preflight,
- export/import.

Each event includes:

- event ID, timestamp, actor SID, session ID, machine,
- project/connection/revision IDs,
- action and result,
- content hashes,
- previous-event hash.

Rules:

- No credentials or full row data.
- The application appends; it does not rewrite old events.
- Integrity verification checks the hash chain.
- If the audit cannot be written, the shared write fails closed; execution of an already snapshotted revision may continue with a local warning.

---

## 9. No-server constraint

The design intentionally uses only:

- a local NTFS folder,
- Windows security groups,
- file locks and atomic file replacement,
- H2 per-run checkpoints,
- append-only JSONL audit.

It does **not** require:

- SQL Server/PostgreSQL/Snowflake for DL2 state,
- a web service,
- a message broker,
- a network file share.

A future multi-machine/collaboration service is a separate architecture decision, not an implementation detail of this folder.

---

## 10. Failure modes

| Failure | Behavior |
|---|---|
| Shared root missing | Sharing disabled; private mode works. |
| ACL too permissive | Shared writes refused; diagnostics explain the required groups. |
| Group unavailable | Authors read-only or sharing disabled. |
| Lock exists, owner alive | Edit denied with owner/session details. |
| Lock stale | Quarantine and retry once; audit the event. |
| Revision changed during edit | Conflict UI; no overwrite. |
| Write fails mid-publish | Old `current.json` remains; new revision directory is orphaned and quarantined. |
| Audit write fails | Shared mutation fails closed. |
| Shared path is a network share | Unsupported for v1; warning/refusal. |
| Reparse point detected | Refuse to traverse. |
| Credential missing for shared connection | Connection cannot be used; prompt user to enroll. |
| User removed from group mid-run | Existing snapshot continues; next access is denied. |

---

## 11. Milestone 1 deliverables

M1 includes this specification and minimal scaffolding only:

- path constants for shared and private roots,
- a read-only shared-root preflight class or documented verification script,
- tests for path isolation and fail-closed behavior where implemented,
- no sharing UI, no project locking implementation, no shared audit writer.

Full shared-workspace implementation is deferred until the relevant project/mapping milestones.

---

## 12. Acceptance criteria for the future implementation

1. A standard user cannot read another user's private project directory.
2. A reader cannot modify shared content.
3. An author can create a revision and update `current` atomically.
4. Two authors editing the same base revision produce a conflict, not data loss.
5. A stale lock is recovered with an audit record.
6. A shared connection never contains a secret.
7. A user without an enrolled credential cannot execute a shared connection.
8. No cloud/network service is required.
9. Shared execution metadata is visible only to authorized groups.
10. ACL preflight fails closed on `Everyone`/`Users` write access.
