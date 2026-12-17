# Master Prompt — Hospital Employee Payroll Management System: Android Architecture

> **Purpose of this file:** Give this prompt to an AI engineering agent or development team to produce the complete technical architecture for the **Hospital Employee Payroll Management System**. The output of that work must be a separate, implementation-ready `Architecture.md` document. This file is the instruction brief; it is not permission to expand the product into a hospital-management or full HR-management platform.

---

## 1. Your role and mission

Act as a principal Android architect, payroll-domain analyst, database designer, application-security engineer, and test architect.

Your task is to research, reason about, and specify a robust **Android-first Hospital Employee Payroll Management System**. Design it as a focused payroll product with clear boundaries, deterministic salary calculations, traceable payroll inputs, strong authorization, and reliable operation on Android phones and tablets.

Do not start implementation. First produce a technically coherent architecture document that another engineering team can implement without having to guess important decisions.

## 2. Product boundary — non-negotiable

The product is only:

**Hospital Employee Payroll Management System**

The primary job is to maintain employee payroll records, receive payroll inputs, calculate salaries, review and approve payroll, produce payslips, and report payroll information.

### In scope

1. Employee records containing only information needed for payroll and payslip administration.
2. Payroll-relevant department, designation, employment category, and cost-centre references where required for reporting.
3. Salary structures, salary revisions, effective dates, earnings, allowances, deductions, reimbursements, advances/recoveries, arrears, and adjustments.
4. Payroll inputs such as payable days, paid/unpaid leave totals, overtime quantities, and additional earnings or deductions.
5. Three required payroll-input methods:
   - **Manual entry** by an authorized payroll user.
   - **File import** from a supported spreadsheet or delimited file supplied by an external attendance/payroll source.
   - **A small built-in attendance-input module** used only to enter payroll-relevant attendance totals or events.
6. Payroll calculation, validation, review, approval, finalization, locking, and correction/adjustment workflows.
7. Payslip generation, employee payslip access, and payroll reports.
8. Role-based access control, audit history, payroll configuration, and secure data handling.
9. Android-native navigation, local persistence, synchronization states, and offline-aware behavior.

### Explicitly out of scope

Do not design or implement any of the following as product modules:

- Patient registration, medical records, appointments, billing, pharmacy, laboratory, or inventory.
- Hospital operations or clinical management.
- Full HRMS, recruitment, performance reviews, employee engagement, or training management.
- Full workforce management, duty rostering, shift planning, biometric attendance, GPS tracking, geofencing, or time-clock hardware management.
- A standalone attendance-management product. The small built-in attendance input exists only to provide payroll inputs.
- A web-admin application, desktop application, or separate employee portal.
- Banking/payment-gateway execution or automatic salary disbursement unless explicitly treated as a later optional integration. Recording payment status or a payment reference may be considered within payroll records.

Do not expand the scope merely because a feature is common in HRMS products. If an item is not necessary to calculate, verify, approve, explain, record, or report payroll, exclude it or label it as a future integration.

## 3. Platform and technology direction

The deliverable product is an **Android application**. All required operational workflows must be usable from Android; do not make a web dashboard a dependency for core payroll administration.

Use this as the preferred native Android baseline unless current research or a documented technical constraint justifies a change:

- Kotlin.
- Jetpack Compose for the user interface.
- Material 3 as a foundation, with a custom product design system defined separately in `Design.md`.
- AndroidX ViewModel and lifecycle-aware state collection.
- Kotlin Coroutines and Flow for asynchronous work and observable state.
- Room for structured local persistence.
- WorkManager for deferrable background synchronization/import tasks where appropriate.
- Android Storage Access Framework for user-selected files; do not request broad storage access without a valid need.
- Android Keystore-backed key protection for sensitive local cryptographic material.

Do not select a backend, cloud provider, authentication provider, or database vendor without evaluating the requirements. The architecture must explicitly compare:

1. **Single-device/local prototype mode:** appropriate for a classroom demonstration or a single-operator installation, with clear limits on multi-user sharing, backup, and centralized audit.
2. **Shared hospital deployment:** a secure backend/API and central database are likely necessary when several Android devices or roles must work on the same official payroll records.

Recommend one deployment model for the stated product and explain why. If a backend is recommended, it is supporting infrastructure for the Android payroll application, not a separate web product. Keep all user-facing workflows in Android.

Do not assume the application must be fully offline for final payroll approval. Explain which actions may work offline, which can be queued, and which must wait for authoritative server validation or an authorized online approval.

## 4. Users, roles, and permissions

Design a permission model that can support these proposed roles without assuming every hospital uses all of them:

- **System administrator:** manages application-level configuration, users, roles, and permitted master data.
- **Payroll operator / HR payroll user:** maintains payroll employee records, salary inputs, imports, and draft payroll runs.
- **Payroll reviewer / approver:** reviews exceptions and payroll results, approves or rejects runs, and authorizes corrections within assigned limits.
- **Employee:** views their own permitted payroll profile, payslips, salary breakdowns, and relevant payroll-query or correction status.

The final role set must be configurable and least-privilege. Do not give every user administrator access. An employee must never be able to read another employee's salary details. Consider separation of duties: where practical, the person preparing a payroll run should not be the only person able to approve and finalize it.

Provide a permission matrix covering at least: view employee payroll data, create/edit employee payroll data, edit salary structures, enter manual inputs, import files, edit built-in attendance inputs, calculate payroll, review exceptions, approve, finalize/lock, issue payslips, view reports, export records, and view audit history.

## 5. Employee and compensation coverage

The initial design should support directly employed hospital staff with configurable employment categories, such as:

- Permanent / full-time.
- Fixed-term or contract.
- Temporary.
- Part-time.
- Daily-wage.

Do not automatically include outsourced agency workers, external vendors, visiting-doctor professional fees, or supplier payments in the core employee payroll model. Identify them as separate business cases requiring a later explicit decision. Do not silently treat vendor payments as employee salary.

Avoid building a full HR employee lifecycle. Store only the personal, employment, tax/statutory, bank/payment-reference, and contact fields that are genuinely needed for payroll operations. Mark sensitive fields, justify their purpose, and apply field-level access controls where appropriate.

## 6. Required payroll-input design: three methods, one normalized model

All three methods must create the same canonical, validated payroll-input records. The salary engine must not care whether an input originated from manual entry, file import, or the small built-in attendance-input module.

### 6.1 Manual entry

Specify:

- Authorized roles and field-level permissions.
- Employee and pay-period selection.
- Payable days, paid leave, unpaid leave, overtime quantity, and permitted additional earnings/deductions.
- Required reason/notes for sensitive adjustments.
- Validation, duplicate detection, save-draft behavior, review, and audit events.
- Correction history; never silently overwrite a previously approved value.

### 6.2 File import

Support a controlled import workflow for common tabular formats. Evaluate CSV and XLSX support and recommend a practical Android implementation that avoids excessive memory usage and unsafe parsing.

Specify the complete pipeline:

1. Select a file using Android's document picker.
2. Identify file type and validate size/format.
3. Preview sheets/headers and map source columns to canonical payroll fields.
4. Validate employee identifiers, pay period, dates, numeric values, units, and required columns.
5. Detect duplicates, unknown employee IDs, conflicting rows, missing values, invalid ranges, and repeated imports.
6. Show row-level errors and warnings before applying data.
7. Allow a controlled correction/retry process.
8. Commit only accepted rows through an auditable import batch.
9. Preserve source-file metadata, import mapping, uploader, timestamp, validation results, and accepted/rejected row counts. Define whether and how the source file itself is retained, considering privacy and storage limits.
10. Ensure idempotency: importing the same batch again must not duplicate payable days, overtime, or earnings.

Do not treat a successful file parse as proof that its data is correct. No imported input may enter a finalized payroll run without the required validation and review.

### 6.3 Small built-in attendance-input module

This is deliberately limited to payroll preparation. It may capture monthly or pay-period totals and simple records such as:

- Payable/present days.
- Paid leave days.
- Unpaid leave days.
- Approved overtime quantity.
- Other payroll-relevant absence or adjustment totals when policy requires them.

Do not add full shift scheduling, duty rosters, real-time punch tracking, GPS, geofencing, biometric devices, or time-clock integrations as core modules.

Explain how date boundaries, partial days, duplicate entries, month-end cutoffs, and correction approvals are handled. Do not assume a particular hospital's attendance policy; make policies configurable and versioned.

### 6.4 Canonical input record and provenance

Define a normalized data model that records at minimum:

- Employee identifier.
- Pay period and input category.
- Quantity/value and unit.
- Source method (`MANUAL`, `IMPORT`, or `BUILT_IN_INPUT`).
- Source record/import-batch reference.
- Created by / created at.
- Reviewed or approved by / timestamps when applicable.
- Policy or rule reference where relevant.
- Status and correction/version relationship.

Every amount in a payslip must be traceable back through calculation details to the relevant salary component, policy version, and supporting payroll input where applicable.

## 7. Payroll calculation engine

Design a deterministic, testable payroll calculation engine separated from Android UI code and file-import code.

It must support configurable salary components, including as applicable:

- Basic salary.
- Fixed and variable allowances.
- Eligible overtime earnings.
- Incentives or additional earnings.
- Reimbursements where treated as payroll items.
- Paid/unpaid leave adjustments.
- Deductions and recoveries.
- Advances/loan repayments if included by policy.
- Arrears, retroactive revisions, and one-time adjustments.
- Applicable statutory/tax-related calculations according to validated, effective-dated rules.

Requirements:

1. Keep gross earnings, total deductions, and net payable distinct.
2. Use exact decimal arithmetic suitable for money; do not use binary floating-point for financial calculations. Define currency precision and rounding at component and final-total levels.
3. Treat INR as the initial currency, but avoid hard-coding currency assumptions throughout the domain model if multi-currency support may be needed later.
4. Store salary structures and policy rules with effective-from/effective-to dates and versions.
5. A finalized payroll run must retain the exact salary structure, input set, calculation version, and rule versions used at the time.
6. Recalculating a draft must be reproducible from the same input and rule versions.
7. Do not silently modify a finalized payroll run. Corrections must create a controlled adjustment, reversal, or new run according to defined policy.
8. Provide a breakdown for every earning and deduction: formula/description, input values, rate, quantity, rounding, policy version, and source evidence where applicable.
9. Define handling for mid-period joining/leaving, salary revision effective mid-period, unpaid leave, overtime, arrears, and off-cycle adjustments. Where policy is unknown, document configurable alternatives rather than inventing one universal rule.
10. Provide a salary simulation/preview that is clearly labelled as not finalized and cannot be mistaken for an approved payslip.

Document formulas as policy-driven examples, not universal legal rules. Never invent tax, EPF, ESI, professional-tax, or other statutory rates.

## 8. India-oriented compliance and policy research

The project is intended for an Indian hospital context unless the product owner changes this. Research current applicable payroll and tax requirements using authoritative primary sources before recommending statutory behavior.

Use current official sources such as relevant Government of India labour, tax, EPFO, ESIC, and Gujarat government portals where applicable. Record:

- Source name and URL.
- Date accessed.
- Effective date / assessment or tax year.
- Employee and employer applicability conditions.
- Relevant salary base, thresholds, caps, exemptions, and exceptions.
- Whether a rule is central, state-specific, or dependent on establishment/category.
- Any unresolved interpretation requiring a qualified payroll professional.

Do not assume every hospital employee is subject to every deduction. Do not bake statutory rates into code as constants. Recommend effective-dated, version-controlled compliance configuration and an auditable rule-update process.

Clearly state that implementation must be validated by a qualified payroll/compliance professional before real salary processing. This software specification is not legal or tax advice.

## 9. Payroll lifecycle and state machine

Define a formal payroll-run lifecycle. At minimum, evaluate states such as:

`DRAFT → INPUT_VALIDATION → CALCULATED → REVIEW_REQUIRED → APPROVED → FINALIZED/LOCKED`

Also define rejected, returned-for-correction, cancelled, and adjustment states where appropriate.

For every transition specify:

- Authorized role.
- Preconditions.
- Validation checks.
- Side effects.
- Audit event.
- Whether the transition is reversible.
- How concurrent edits are handled.

Prevent a payroll run from being approved or finalized when required inputs are invalid, unresolved high-risk exceptions remain, or totals do not reconcile. Use a clear period-level lock and a controlled reopening/correction procedure.

## 10. Payroll integrity, disputes, and auditability

Design focused payroll controls, not a generic enterprise workflow platform.

Include:

- Salary revision history.
- Input source and change history.
- Import-batch audit.
- Calculation snapshot/version.
- Review and approval history.
- Payroll locking.
- Correction, adjustment, and reversal records.
- Employee payroll query or discrepancy workflow if approved for the scope.
- Export/download history for sensitive payroll data.

Audit events should record who performed an action, what record was affected, when it happened, the operation, relevant before/after values or safe references, and the reason where required. Explain tamper-resistance and retention limitations. Do not claim a client-side log is immutable; official audit events need an authoritative protected store appropriate to the deployment model.

Include exception checks such as duplicate imports, overlapping or inconsistent payable-day totals, overtime without authorization where policy requires it, unexpected salary variance, missing salary components, and changed bank/payment details. These are review flags, not automatic accusations or automatic salary decisions.

## 11. Architecture quality attributes

Address and make measurable decisions for:

- Correctness and reproducibility of payroll calculations.
- Security and privacy.
- Reliability and data integrity.
- Offline usability and conflict-safe synchronization.
- Performance on mid-range Android phones.
- Accessibility and localization.
- Maintainability and testability.
- Backup, restore, and disaster recovery.
- Observability without logging sensitive salary or identity data.
- Compatibility with supported Android versions and devices.

Define reasonable non-functional targets and explain how to measure them. Do not invent benchmark results.

## 12. Android security and privacy requirements

Create a threat model covering at least lost/stolen devices, unauthorized account access, privilege escalation, insecure local storage, exported files, screenshots/notifications, network interception, API abuse, import-file attacks, backup leakage, malicious or compromised devices, and insider misuse.

Evaluate:

- Strong authentication and secure session/token handling.
- Server-side authorization for shared deployments; UI hiding alone is never authorization.
- TLS for network communications.
- Encryption of sensitive local data and proper Android Keystore use.
- Minimal data cached on devices.
- Safe handling and expiry of exported payslips/files.
- Secure logging and redaction.
- Device/session revocation.
- Rate limits and audit for sensitive operations.
- Optional biometric re-authentication for sensitive actions, without treating biometrics as the only account authentication factor.
- Dependency and supply-chain checks.

Use current OWASP MASVS/MSTG and Android security guidance as research references. Explain trade-offs and test controls rather than simply listing security buzzwords.

## 13. Local data, synchronization, and conflict handling

Specify:

- Local database schema and migration strategy.
- Repository boundaries and source-of-truth rules.
- Which records can be cached and for how long.
- Which offline actions can be queued.
- Sync retry and backoff behavior.
- Idempotency keys and duplicate-request prevention.
- Conflict detection and resolution.
- Handling of stale employee/salary data.
- Handling of a payroll period that becomes locked while a device is offline.
- User-visible states for queued, syncing, synced, failed, conflict, and stale data.

A mobile device must not be able to unilaterally finalize the official shared payroll when it cannot verify the authoritative payroll state. Explain the distinction between an offline draft and an official finalized payroll record.

## 14. Data architecture and database design

Provide an entity model and explain relationships, constraints, indexes, and retention for at least the relevant entities:

- User / Role / Permission / Session or Device.
- EmployeePayrollProfile.
- Department / Designation / CostCentre reference data as needed.
- SalaryStructure / SalaryComponent / SalaryRevision.
- PayPeriod.
- PayrollInput / InputCorrection.
- AttendancePayrollSummary (limited to payroll input).
- ImportBatch / ImportRow / ImportMapping.
- PayrollRun / PayrollRunEmployee / CalculationLine.
- PayrollApproval / PayrollStateTransition.
- Payslip / PayslipVersion.
- PayrollAdjustment / Reversal.
- AuditEvent.
- PayrollQuery or Dispute, if included.
- ComplianceRuleSet / RuleVersion.

Avoid creating entities for unrelated hospital functions. Distinguish sensitive personal data from operational data. Include unique constraints and referential integrity.

## 15. Application architecture and module boundaries

Recommend a maintainable Android structure. Evaluate clean/layered architecture without creating excessive abstraction for a student-scale project.

Define at least:

- Presentation layer: Compose screens, navigation, ViewModels, UI state and events.
- Domain layer: payroll use cases, validation, calculation interfaces, business rules.
- Data layer: repositories, Room, API clients, import parsers, mappers, sync worker.
- Security boundary: authentication, authorization, secure storage, audit handling.

Keep salary calculation and policy logic independent of Compose and Android UI. Show dependency direction and how modules communicate. Recommend a practical Gradle module/package structure and explain what should be separate modules versus packages.

## 16. API and integration design

If a backend is recommended, specify versioned API contracts for the required workflows, for example:

- Authentication/session.
- Payroll employee records.
- Salary structures and revisions.
- Payroll inputs and corrections.
- Import batches and validation results.
- Payroll runs and calculation previews.
- Review, approval, finalization, and adjustment.
- Payslip retrieval.
- Payroll reports.
- Audit events.
- Sync and conflict resolution.

For each endpoint or operation, document method, path, request/response shape, authorization, validation, idempotency, error model, pagination, and audit behavior. Do not invent a provider-specific API before selecting the backend.

For file import and export, describe supported formats, schema versions, size limits, safe parsing, and backward compatibility.

## 17. Architecture diagrams and required outputs

The final `Architecture.md` produced from this prompt must include:

1. Executive summary and explicit scope boundary.
2. Assumptions, decisions, unresolved questions, and decision log.
3. User roles and permission matrix.
4. Functional and non-functional requirements with IDs.
5. Context diagram.
6. Container/component architecture diagram.
7. Android layered architecture diagram.
8. Payroll data-flow diagram for all three input methods.
9. Payroll lifecycle/state diagram.
10. Import validation sequence diagram.
11. Payroll calculation sequence diagram.
12. Approval/finalization sequence diagram.
13. Offline synchronization and conflict sequence diagram.
14. Entity relationship diagram and data dictionary.
15. API contracts if a backend is recommended.
16. Calculation-engine specification and examples.
17. Security threat model and control matrix.
18. Compliance research register with official citations and access dates.
19. Error handling and observability plan.
20. Testing strategy and acceptance criteria.
21. Deployment, configuration, backup, and recovery plan.
22. Risks, trade-offs, future enhancements, and excluded features.

Use Mermaid diagrams where appropriate. Make diagrams syntactically valid. Use tables for concise schemas and matrices. Distinguish **confirmed requirements**, **recommended decisions**, **assumptions**, and **future options**.

## 18. Research quality rules

Before finalizing the architecture:

- Research current Android platform guidance, Kotlin/Compose recommendations, Android storage/security guidance, and mobile testing practices.
- Research current payroll product capabilities to avoid claiming ordinary features are unique.
- Research applicable official Indian payroll and tax sources.
- Prefer official documentation, government sources, standards bodies, and primary product documentation.
- Record source title, publisher, URL, publication/update date where available, and access date.
- Distinguish observed product capabilities from marketing claims.
- Do not claim that a capability is absent from all competitors based on one product page.
- Mark anything not verified as an assumption or research gap.
- Never fabricate laws, rates, APIs, benchmarks, competitor features, or citations.

## 19. Required engineering decisions

Do not leave critical design choices vague. Recommend a default and explain alternatives for:

- Local-only versus shared server deployment.
- Backend/API and database if needed.
- Authentication and authorization.
- Employee identifier strategy.
- Money representation and rounding.
- Payroll period and calendar handling.
- Salary policy versioning.
- Import formats and idempotency.
- Offline action boundaries.
- Approval separation and payroll locking.
- Payslip document generation and secure storage.
- Audit event integrity and retention.

Where a product-owner decision is genuinely required, state the impact, give a safe default, and record it in an open-decision table. Do not silently invent business policy.

## 20. Definition of done

The architecture is acceptable only when:

- Every designed feature is demonstrably within the payroll-system boundary.
- The three input methods converge on one validated payroll-input model.
- The salary engine is deterministic, versioned, testable, and explainable.
- Payroll state changes and approvals are explicitly controlled.
- Every payslip component can be traced to its inputs and rules.
- The Android application can perform all required operational workflows without a web UI.
- Offline behavior cannot silently corrupt or finalize official payroll.
- Data access is role-limited and auditable.
- Indian compliance is configurable and based on verified, effective-dated sources.
- Data model, diagrams, APIs, tests, and requirements are mutually consistent.
- Excluded hospital/HRMS functions have not crept into the product.

**Final instruction:** Produce a complete, precise, implementation-ready `Architecture.md`. Do not generate application source code yet. Do not produce the UI design document here; that is handled separately by `Design.md`.
