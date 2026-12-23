---
schema: 4.3
id: T-YYYYMMDD-XXXXXXXX
title: "<SHORT TASK TITLE>"
slug: "<brief-slug>"
kind: "<feature | bug | refactor | research | build | setup | other>"
status: PLANNED
verification: NOT_VERIFIED
latest_verification: "NONE"
created: "<YYYY-MM-DD>"
updated: "<YYYY-MM-DD>"
---

# TASK: <SHORT TASK TITLE>

## 1. User Requirement

> `<IMPORTANT USER REQUEST — PRESERVE ACCURATELY; KEEP CONSTRAINTS AND PROHIBITIONS>`

---

## 2. AI Understanding

`<WHAT THE AI UNDERSTANDS THE USER WANTS>`

### Acceptance Criteria

- [ ] `<criterion>`
- [ ] `<criterion>`

---

## 3. Investigation

**Current Behavior:**  
`<WHAT THE PROJECT CURRENTLY DOES>`

**Finding / Root Cause:**  
`<KNOWN CAUSE OR UNKNOWN>`

**Relevant Areas:**  
- `<file/component>`

---

## 4. Implementation Plan

**Objective:**  
`<WHAT MUST BECOME TRUE>`

**Approach:**  
`<HOW IT WILL BE IMPLEMENTED>`

**Affected Areas:**  
- `<file/component>`

**Risks:**  
- `<risk or NONE>`

### Steps

- [ ] `<step>`
- [ ] `<step>`
- [ ] `<validation step>`

If the plan changes materially, record why in the next history entry.

---

## 5. Durable Dead Ends

Record only failed approaches that future AI should not repeat.

### `<Attempt>`

**Result:** `<FAILED / REJECTED>`

**Why:** `<REASON>`

**Preferred Direction:** `<ALTERNATIVE>`

---

## 6. History

Each meaningful checkpoint gets its own entry.

### `<YYYY-MM-DD HH:MM TZ> — <AI / DEVICE>`

**User Input / Correction:**  
`<IMPORTANT REQUEST OR CORRECTION / NONE>`

**Understanding / Finding:**  
`<WHAT WAS LEARNED>`

**Plan Change:**  
`<NONE / CHANGE>`

**Action:**  
`<WHAT WAS ACTUALLY DONE>`

**Files / Areas:**  
`<MEANINGFUL CHANGES; INSPECT GIT WHEN AVAILABLE>`

**Result:**  
`<RESULT>`

**Evidence**

- **Type:** `<AUTOMATED_TEST / BUILD / STATIC_CHECK / MANUAL_TEST / INSPECTION / OTHER / NONE>`
- **Command / Procedure:** `<COMMAND OR STEPS>`
- **Exit Code:** `<INTEGER / N/A>`
- **Result / Metric:** `<CONCISE RESULT>`
- **Relevant Output:** `<ONLY RELEVANT LINES / NONE>`
- **Evidence Artifact:** `<PATH OR NONE>`
- **Verification:** `<VERIFIED / NOT_VERIFIED / NOT_APPLICABLE>`

**Unresolved:**  
`<NONE / DETAILS>`

**Next Action:**  
`<ONE CONCRETE ACTION>`

**Task Status After Entry:**  
`<PLANNED / IN_PROGRESS / BLOCKED / DONE / ABANDONED>`

---

## 7. Latest Verification

**Entry:** `<HISTORY ENTRY IDENTIFIER OR NONE>`

**Verification Type:** `<TYPE / NONE>`

**Result:** `<RESULT / NONE>`

This section is only a pointer. The evidence itself belongs in the corresponding history entry.

---

## 8. Related Work

**Related Tasks:**  
- `<TASK-ID>`

**Related Decisions:**  
- `<DECISION-ID>`

---

## 9. Latest Handoff

**Completed:**  
`<WHAT IS FINISHED>`

**Remaining:**  
`<WHAT IS NOT FINISHED>`

**Last Verified State:**  
`<LAST VERIFIED CONDITION>`

**Unverified Changes:**  
`<NONE / DETAILS>`

**Blocker:**  
`<NONE / DETAILS>`

**Exact Next Action:**  
`<ONE CONCRETE ACTION>`

**Warning:**  
`<NONE / IMPORTANT CAUTION>`

**AI:** `<MODEL>`

**Device:** `<DEVICE-ID>`

---

# Task Update Rule

Update this file when durable knowledge or meaningful work state changes.

A section may be omitted when it genuinely does not apply. Empty applicable sections should not be filled with fake placeholders.
