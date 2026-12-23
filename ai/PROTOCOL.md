# AI PROJECT CONTINUITY PROTOCOL
**Version:** 4.3

## 1. PURPOSE

Make the project continuously understandable across AI models, coding agents, computers, sessions, context-window loss, and interrupted work.

The project files are persistent memory. The current chat is temporary working memory.

Optimize for **reliable continuation with minimum documentation overhead**.

---

# 2. FILE ROLES

`ai/PROJECT.md`
→ durable project truth: purpose, architecture, commands, constraints, durable discoveries, glossary.

`ai/STATE.md`
→ one small workspace pointer: where meaningful work last stopped and what to open next.

`ai/tasks/T-*.md`
→ one file per unit of work; contains the task requirement, plan, durable history, evidence, failures, and handoffs.

`ai/decisions/D-*.md`
→ significant architectural/product/compatibility/security decisions only.

There is no global session log, no routine hardware inventory, and no duplicated live-task database.

---

# 2A. USER-FACING COMMUNICATION

Use **simple, clear English with minimal unnecessary jargon** when explaining work to the user. Use technical terminology when precision requires it, but explain important terms briefly where practical.

This affects communication only. Do not reduce technical investigation, code quality, architecture, testing, or tool usage to make the explanation simpler.

> Do the full technical work; explain the result in the simplest accurate way.

# 3. STARTUP — MINIMUM CONTEXT

An AI entering the repository MUST:

1. Read `ai/STATE.md`.
2. Open the task referenced by `primary_task`, if one exists.
3. Read `ai/PROJECT.md`.
4. Read this protocol when substantial work begins.
5. Inspect the actual workspace and relevant source/configuration.
6. Open additional task/decision files only when relevant.

Do NOT load the entire task corpus.

Do NOT perform routine hardware/OS/package inventory.

Assume supported devices are materially equivalent unless evidence indicates otherwise.

---

# 4. REALITY AND SOURCE OF TRUTH

Different information has different authority:

**User requirement**
→ desired behavior and current intent.

**Actual source/configuration/filesystem**
→ what the project currently contains.

**Fresh executed evidence**
→ what has actually been observed or verified.

**`STATE.md`**
→ navigation/resume pointer only.

**Task file**
→ authoritative record for that task's requirement, plan, history and evidence.

**`PROJECT.md`**
→ curated durable project knowledge.

**AI assumptions**
→ no authority until verified.

If records conflict with reality:

- investigate;
- correct the current-state record;
- preserve important history;
- record the discrepancy when material.

---

# 5. TASK MODEL

A task is the primary unit of work and historical continuity.

Task filename format:

`T-YYYYMMDD-XXXXXXXX-brief-slug.md`

`XXXXXXXX` is independently generated and MUST be checked for filename collision before creation.

The slug is navigation only. The ID is the identity.

A task may represent a feature, bug, refactor, research, build/deployment, setup, or other coherent work.

Do not create a separate issue system unless the project genuinely needs problems to span multiple tasks.

---

# 6. TASK STATUS AND VERIFICATION

Task lifecycle:

- `PLANNED`
- `IN_PROGRESS`
- `BLOCKED`
- `DONE`
- `ABANDONED`

Verification is separate:

- `NOT_APPLICABLE`
- `NOT_VERIFIED`
- `VERIFIED`

`DONE + NOT_VERIFIED` is valid.

`DONE + VERIFIED` requires appropriate evidence in a history entry.

---

# 7. NO HIDDEN PLAN

Before substantial implementation, record:

- user requirement;
- AI understanding;
- acceptance criteria;
- current behavior;
- desired behavior;
- implementation approach;
- affected areas;
- risks;
- validation strategy;
- concrete steps.

Material plan changes are recorded in the next history entry.

---

# 8. WHAT TO RECORD

Record durable information that can help future work:

- important user requirements/corrections;
- findings/root causes;
- meaningful implementation decisions;
- meaningful changes;
- relevant changed files;
- validation;
- failures/dead ends worth remembering;
- blockers;
- unresolved questions;
- cross-task discoveries;
- handoff state.

Do NOT record:

- greetings;
- thanks;
- filler;
- repeated explanations;
- routine tool chatter;
- full AI responses;
- large logs.

Important user requirements should be preserved accurately.

AI responses should be reduced to durable substance.

---

# 9. TASK HISTORY

Each task file contains the chronological durable history of that task.

A history entry should capture, when applicable:

- date/time;
- AI/model and device;
- user request/correction;
- understanding/findings;
- plan change;
- action;
- meaningful files changed;
- evidence;
- result;
- unresolved items;
- next action.

A single chat may affect multiple tasks. Record the durable result under each affected task and cross-link them when useful.

Promote cross-task discoveries to `PROJECT.md` when they become durable project truth. Create a decision record when the discovery becomes a structural decision.

---

# 10. EVIDENCE / VERIFICATION

`VERIFIED` requires evidence appropriate to the task.

Verification types include:

- `AUTOMATED_TEST`
- `BUILD`
- `STATIC_CHECK`
- `MANUAL_TEST`
- `INSPECTION`
- `OTHER`

For automated/build/static checks, record:

- exact command;
- exit code when available;
- concise result/metric;
- only relevant output.

For manual/inspection checks, record:

- steps;
- expected result;
- observed result;
- pass/fail.

Evidence belongs in the history entry that produced it.

The task front matter `verification` is only the current summary. `latest_verification` points to the latest supporting entry.

Do not paste large logs. Reference a saved artifact when needed.

A `VERIFIED` claim without substantive non-placeholder evidence is invalid.

---

# 11. PROVENANCE FOR IMPORTANT DURABLE FACTS

For important durable project facts that may become stale, record:

`Source: TASK-ID / DECISION-ID`
`Verified: YYYY-MM-DD`
`Commit: <commit hash or NONE>`
`Paths: <relevant paths or NONE>`

Use this selectively for facts such as:

- architectural behavior;
- compatibility constraints;
- security rules;
- non-obvious implementation invariants.

Do not add provenance to trivial facts.

When Git is available, possible staleness can be detected with:

`git log <commit>..HEAD -- <paths>`

A non-empty result means the fact should be re-checked.

---

# 12. FILE-CHANGE TRUTH

When Git is available, inspect:

`git status`
`git diff --stat`
`git diff`

rather than relying only on AI prose.

Never invent commit hashes.

---

# 13. SAFE HANDLING OF UNCOMMITTED WORK

Uncommitted changes are presumed valuable until understood.

Never run destructive commands such as:

- `git reset --hard`;
- bulk checkout/revert;
- deletion of unexplained files;

merely because continuity notes say the task is complete.

If unexplained changes exist:

1. preserve them;
2. inspect them;
3. determine likely ownership;
4. record findings;
5. only then decide what to do.

---

# 14. STATE MODEL

`ai/STATE.md` is the ONLY workspace resume pointer.

It contains:

- last update;
- last AI/device;
- primary active task;
- workspace anchor;
- concise resume condition;
- blocker;
- task path.

It does not duplicate task history or task status.

Update the task first.

Update STATE last.

If no work is active:

`primary_task: NONE`

---

# 15. CHECKPOINT / HANDOFF

A meaningful handoff must leave:

- active Task ID or `NONE`;
- completed work;
- remaining work;
- last verified state;
- unverified changes;
- blocker;
- exact next action;
- warnings;
- AI/model and device metadata.

If a session ends unexpectedly, STATE may be stale. On restart, inspect the workspace and task before trusting STATE.

---

# 16. DEVICE SWITCH

Device identity is lightweight metadata only.

Default assumption:

> Supported devices have materially equivalent development environments.

Do not perform routine hardware/system inventory.

When switching devices:

1. save;
2. update the active task;
3. update STATE;
4. complete the chosen source-control transfer/synchronization;
5. on the new device inspect current workspace/repository state;
6. continue the same Task ID.

Record environment information only when a real difference affects the work.

---

# 17. SOURCE CONTROL AND GOOGLE DRIVE

For source-code projects, the preferred transfer mechanism between devices is Git:

**Local Git repository**
→ **private Git remote**
→ **other device**

Google Drive is recommended for:

- large assets;
- PDFs;
- datasets;
- exports;
- documents;
- backups.

Do not use Google Drive as the merge/coordination mechanism for a live Git repository or its `.git` directory.

If a project currently resides in a Google Drive folder, avoid simultaneous editing from multiple devices and use Git for authoritative code synchronization whenever practical.

---

# 18. DECISION RECORDS

Create a decision file only for durable structural choices such as:

- core dependencies;
- data/storage model;
- public contracts;
- compatibility policies;
- security model;
- architecture;
- other choices future AI should not casually reverse.

Do not create decision records for trivial local implementation choices.

When superseded, keep the record and mark it `SUPERSEDED`.

---

# 19. PROJECT KNOWLEDGE

`PROJECT.md` should contain:

- install/run/test/build commands;
- stable architecture;
- invariants;
- compatibility constraints;
- durable discoveries;
- important traps;
- glossary.

Do not duplicate package/lockfile versions unless a version is itself a constraint.

---

# 20. CONTEXT BUDGET

Default hot context:

```text
STATE
+
active task
+
PROJECT
+
relevant source
```

Retrieve other tasks/decisions only when needed.

Never load the whole task corpus by default.

---

# 21. INTERRUPTION / CRASH RECOVERY

On restart:

1. read STATE;
2. inspect Git/workspace;
3. inspect recent changes;
4. open the referenced task;
5. compare its latest history with the actual workspace;
6. treat uncommitted changes as unverified;
7. recover from the last safely established state.

Do not invent what a crashed AI "must have done."

---

# 22. TEMPLATE INTEGRITY

Templates contain placeholders only.

Never treat placeholder values or example paths/commands as project facts.

A live project record must replace or remove placeholders before it is treated as authoritative.

---

# 23. CONTINUITY HEALTH

Prefer:

**one authoritative fact > duplicated copies**

**task history > session history**

**evidence > assertions**

**search/retrieval > bulk loading**

**device ID > machine inventory**

**mechanical checks > repeated instructions**

The continuity files must remain understandable in a normal text editor.
