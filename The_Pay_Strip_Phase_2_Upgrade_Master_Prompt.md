# The Pay Strip — Phase 2 Upgrade Master Prompt

## Employee Pay Experience, Attendance Calendar, Approver Review, Employee Administration, Exports, Validation, Payroll Audit, Reports, and Developer About Page

> **Instruction to the coding agent:** Treat this document as the implementation brief for Phase 2 of the existing Android application. Inspect the current repository and the latest APK before changing code. Preserve working payroll behavior. Do not rebuild the app from scratch, do not create duplicate screens, and do not claim a feature works until it has been implemented and tested.

---

# 0. Mission and expected outcome

Act as a senior Android engineer, payroll-domain engineer, UX designer, data-model architect, application-security engineer, and test engineer.

Upgrade the existing **The Pay Strip — Hospital Employee Payroll Management System** Android application. The work requested in this phase is:

1. Upgrade the Employee role experience and add a proper **My Pay** system.
2. Add a monthly attendance calendar for each employee, with accurate Present, Absent, Leave, Holiday, Weekly Off, Missing and correction states.
3. Add a carefully governed employee recognition feature showing positive contribution/recognition. Do not turn this into a full performance-management system.
4. Upgrade Approver review so the approver can inspect **all employees in the selected payroll run**, not only employees still pending.
5. Add safe employee archive/deactivation and, only where allowed, permanent deletion.
6. Add a powerful Export Center with sorting, filtering, field selection, preview and professional CSV/XLSX/PDF/print outputs. Attendance information must be joined to the correct employee and period when requested.
7. Upgrade Admin management: dynamic departments/designations, employee detail administration, multi-role assignment, permissions, notices and governance.
8. Fix the Profile photo edit action and long registered-device names/layout.
9. Implement consistent, comprehensive validation across every relevant form and import.
10. Audit the payroll calculation engine with independent tests. Report any incorrect, unverified or ambiguous formula honestly.
11. Upgrade Reports with useful, readable and accurate chart types.
12. Add an About Developer page with the supplied academic details and the official Atmiya University logo.
13. Identify and implement any missing screens necessary to complete these workflows, without introducing unrelated hospital-management modules.

**This is an implementation task, not merely a proposal.** First produce a source-code audit and plan, then implement in safe increments, test, build, and report what is genuinely complete.

---

# 1. Strict product boundary

The product remains only:

**Hospital Employee Payroll Management System**

The Android app manages employee payroll data, salary components, payroll inputs, payroll calculations, review, approval, payslips, payroll reports and closely related employee payroll self-service.

## In scope

- Employee payroll profiles and employment/pay categories.
- Payroll-relevant departments, designations and employee classifications.
- Salary structures, revisions, effective dates, earnings, allowances, deductions, advances/recoveries and arrears.
- The three agreed payroll input methods:
  1. Authorized manual entry.
  2. CSV/Excel import from an existing source.
  3. A small built-in attendance/payable-days input module.
- Employee-facing attendance calendar derived from verified payroll input records.
- Employee My Pay experience and payslip access.
- Employee payroll questions/correction requests.
- Payroll calculation, exception validation, approval, finalization, locking and correction runs.
- Employee directory and payroll-related administration.
- Dynamic department/designation management.
- Multi-role user assignment with strict authorization safeguards.
- Payroll notices and notifications.
- Export/print/reporting for payroll and payroll-related attendance information.
- Audit history and secure profile/device management.
- A project/developer About page.

## Explicitly out of scope

Do not add patient registration, patient records, appointments, prescriptions, pharmacy inventory, laboratory workflows, beds/wards, clinical records, hospital billing, insurance, recruitment, performance appraisal, general HRMS, GPS tracking, biometric clock terminals, shift roster planning, or a standalone workforce-management product.

Attendance is included only as a payroll input and employee-facing calendar view. Do not turn this into a full attendance/time-clock/roster product.

There is no requirement in this phase to add a web application, a payment gateway, automatic bank disbursement, a cloud service, or external biometric hardware. Do not invent these integrations. If a feature depends on an external service that does not exist in the current source, show it as unavailable/configuration-required or document it as a future integration. Never simulate a successful external connection.

---

# 2. Existing project context — inspect and reconcile before coding

The public repository is:

`https://github.com/virajtemp43-boop/Hospital_Payroll`

Branch observed during research: `main`.

The repository currently contains an `app` Android module, a `domain` module, Gradle configuration, `Architecture.md`, `Design (1).md`, `APP_WORKFLOW_GUIDE.md`, and the original The Pay Strip design prototype.

The published workflow guide describes:

- Package: `com.hospitalpayroll.paystrip`.
- Kotlin and Jetpack Compose UI.
- Navigation Compose and a ViewModel/repository approach.
- Local Realm database with collections for employees, salary revisions, pay periods, payroll runs, payroll inputs, import batches, payslips, arrears, pay questions, user accounts, audit events, notices, compliance rules and app preferences.
- WorkManager-related offline/sync status handling.
- A separate `domain` module with a `BigDecimal`-based payroll calculation engine, input validation engine, lifecycle state machine, permission policy and money formatter.
- Four current user roles: Operator, Approver, Admin and Employee.
- A documented 26-screen workflow, including profile, notices, settings, offline diagnostics, payroll home, inputs, exceptions, preview, arrears, payments, pay questions, approval, finalization, employee directory, add employee, employee record, salary structure, reports, payslips, admin home, users/roles and audit log.

The documentation also contains conflicting technical direction: the workflow guide describes Realm, while the earlier architecture brief names Room as a preferred baseline. The uploaded APK inspection also indicated that the packaged build must be rechecked rather than assuming the documentation exactly matches the build. **Inspect the current source and Gradle dependency graph to establish the actual database and runtime behavior.**

### Mandatory baseline audit

Before editing, inspect:

- Current `main` branch source files, not only documentation.
- Gradle files, dependency versions, manifest permissions, application class and navigation graph.
- Actual Realm/Room persistence implementation and migration state.
- Employee, attendance/payroll input, salary, payroll run, role, audit, notice and device models.
- Employee home/profile routes and their ViewModels.
- Approver screen and payroll state transitions.
- Admin screens, department data, user roles and employee edit functions.
- Current CSV/Excel import and export implementations.
- PDF/payslip generation and Android file-sharing implementation.
- Profile image picker callback and image persistence.
- Existing tests, test fixtures and sample/seed data.

Build a concise **As-Is / Gap / Change** matrix. For each requested feature, state whether it is already complete, partially implemented, only documented, broken, missing or impossible to verify. Point to exact Kotlin files/classes/functions and tests. Do not create a duplicate implementation if an existing implementation can be safely extended.

### Preserve existing architecture unless there is a verified reason to change it

- Do not migrate Realm to Room or Room to Realm merely because one document recommends it. First identify what the current code actually uses, why, and the migration risk.
- Do not replace working repositories, payroll engine or navigation wholesale.
- Do not add a backend or internet-dependent feature as a shortcut.
- Do not claim multi-device synchronization unless there is a real authenticated remote endpoint, network permission, protocol, conflict policy and integration tests.
- If the latest APK/source does not support an external attendance terminal, do not label the existing screen as a working biometric-device integration. Keep the three agreed inputs and document any external device support as future work.
- Preserve current payroll records and migration compatibility. Any schema change requires a versioned migration and migration tests.

---

# 3. Global UX and visual direction

Use the approved **premium light healthcare-finance** visual direction already established for The Pay Strip.

- Bright, clean, professional, light-first UI.
- White cards/surfaces on a soft cool-neutral canvas.
- Restrained professional blue with subtle teal/green semantic accents.
- Strong, legible financial typography and tabular numerals.
- Clear spacing and alignment; no cramped data tables.
- Consistent Material 3 foundations, customized for the product.
- Static backgrounds only. No floating decorations or animated background.
- Subtle, quick transitions; never animate figures in a way that misrepresents final amounts.
- Responsive Compose layouts for small and large Android screens.
- Keyboard-aware forms, system insets, accessible touch targets, semantic labels and dynamic font support.

Do not use a generic AI dashboard template. Keep a consistent design system, but let each screen's information determine its layout. Professional and data-rich is more important than decorative.

---

# 4. Employee role — upgrade to a complete My Pay experience

The Employee role is a major focus of this phase. It should not open only into a list of payslips. Create a useful, polished employee-facing **My Pay Home** (or improve the current employee home route) that connects salary, payslips, payroll status, attendance visibility and payroll help.

## 4.1 Employee My Pay Home

Show only information the signed-in employee is authorized to see.

Recommended hierarchy:

1. Friendly greeting and employee identity.
2. Current payroll period and payroll status.
3. Latest released net pay, with a clear status label.
4. Current-period estimated pay only if the app can calculate it from an actual draft; label it **Estimated / Not Final** and never represent it as payable or approved.
5. Latest payslip with View / Download / Share actions.
6. Compact earnings and deductions summary.
7. Attendance month summary and calendar entry point.
8. Payroll notices and unresolved pay questions.
9. Recognition/appreciation card only if the recognition feature is enabled.

Do not display a payroll estimate if required inputs are missing or stale. Explain the missing information. Employee home must never expose other employees' salary or private data.

## 4.2 My Pay / salary details

Create a dedicated view that explains the employee's own compensation:

- Recurring basic salary and fixed allowances.
- Variable earnings for the selected pay period, such as approved overtime or arrears where applicable.
- Deductions by component.
- Gross earnings, total deductions and net pay.
- Payment/payslip status and date only when recorded.
- Historical salary revisions as an employee-readable summary, subject to policy.
- Year-to-date totals only if they are calculated from persisted finalized payroll records.
- Clear distinction between recurring salary, draft estimate and finalized payroll.

Never expose full bank account details, full PAN or internal payroll notes to the employee unless explicitly required and authorized.

## 4.3 Employee attendance calendar

Add a polished monthly calendar prominently in the Employee experience.

The calendar is a view of payroll-relevant attendance/payable-day inputs, not a replacement for a full attendance terminal or roster system.

### Supported day states

Use explicit state values such as:

- `PRESENT`
- `ABSENT`
- `HALF_DAY` (only if supported by a policy/input)
- `PAID_LEAVE`
- `UNPAID_LEAVE`
- `WEEKLY_OFF`
- `PUBLIC_HOLIDAY`
- `NOT_RECORDED` / `MISSING_DATA`
- `PENDING_CORRECTION`
- `VERIFIED` or approval metadata where needed

Important: **Missing attendance data is not the same as Absent.** Never infer an absent day merely because there is no imported/manual record. Show `Not recorded` or `Needs verification` until an authorized source confirms the day state.

### Calendar design and functions

- Month/year selector and previous/next month navigation.
- Clear weekday labels and correctly aligned calendar dates.
- Small, restrained day indicators with both colour and accessible text/shape cues.
- Legend explaining every status.
- Monthly summary: present days, absent days, paid leave, unpaid leave, weekly offs/holidays and unrecorded days.
- Tap a date to open a detail sheet showing date, recorded state, source (manual/import/built-in input), last update, verification state and correction history where authorized.
- Show the payroll period/cutoff so the employee understands which dates affect which payslip.
- Allow an employee to submit a correction request with reason and optional attachment only if the app has a safe local document workflow. The employee must not directly rewrite an authoritative attendance record.
- A correction request shows status: submitted, under review, accepted, rejected, with reviewer reason.
- Employee calendar should be read-only for authoritative records, with an explicit correction-request action.
- Do not display sensitive notes from payroll operators to employees.

### Automatic association of attendance to employees

When an authorized user saves manual attendance/payable-day data or imports a file:

1. Resolve each record using a stable unique employee ID, not employee name alone.
2. Validate that the employee exists and is active for the relevant date.
3. Normalize the date, period, day state and source.
4. Persist the input record with source/provenance and import-batch reference if applicable.
5. Automatically update the corresponding employee calendar from the saved records.
6. Prevent duplicates using a stable key such as employee ID + work date + source/record identity, with a reviewed conflict-resolution rule.
7. Recompute period summaries from authoritative stored records, not UI-only counters.
8. If an employee ID cannot be resolved, put the row in an import exception queue; never attach it to a similar name automatically.

If there is no real external attendance feed, the app must not claim that it automatically captures attendance. It can automatically reflect the manual/import/built-in records that have actually been entered.

## 4.4 Employee recognition / positive contribution board

The user requested a way to see employees who are doing good work. Add a carefully scoped **Recognition & Appreciation** feature, not a full HR performance-management system.

Recommended implementation:

- An optional Recognition board/card showing recent approved appreciation and positive contribution badges.
- Recognition is submitted by an authorized supervisor/admin and approved according to a configurable rule.
- If a leaderboard/rank is enabled, its scoring criteria must be explicit, transparent, consistently applied and visible to users.
- Prefer positive, verified recognition events over opaque algorithmic scoring.
- Allow the organization to disable rankings or show recognition cards without a numbered ranking.
- Provide a clear period selector and explain how points/badges are earned.
- Include review/correction process for disputed or mistaken recognition.
- Keep recognition separate from salary calculations, statutory payroll, payslips, approval decisions and employment decisions.

**Fairness and privacy guardrails:**

- Do not rank people simply by absence count, sick leave, disability-related absence, approved leave, part-time hours or overtime hours.
- Do not treat long hours as proof of good performance.
- Do not infer clinical quality, patient outcomes or professional competence from payroll/attendance data.
- Do not publish sensitive attendance or salary data on a leaderboard.
- Do not use the recognition score to change pay or employment status.
- Provide opt-in/organization policy controls and an option to show only individual recognition rather than a public leaderboard.

If a defensible, transparent ranking cannot be implemented from real verified data, implement recognition badges and manager-approved appreciation instead, and clearly report that the numerical ranking is deferred.

## 4.5 Employee payroll questions

Connect the existing payroll-query feature to My Pay:

- Ask about a payslip line, deduction, missing overtime or attendance correction.
- Link the query to the specific pay period/payslip where possible.
- Show submitted, in review, answered and resolved states.
- Preserve messages and resolution history.
- Do not allow an employee to edit a finalized payslip through a query.

---

# 5. Approver role — show the entire payroll population

The existing Approver experience must not show only employees who remain pending. The approver needs a complete view of the selected payroll run.

## 5.1 All-employee payroll review screen

At the top show:

- Payroll period and run ID.
- Total employees in the run population.
- Ready for review.
- Already reviewed/approved.
- Pending.
- Blocked.
- Held/excluded, with reasons.
- Total gross earnings, deductions and net payable for the relevant included population.
- Variance from the previous finalized run, if comparable data exists.

Create filterable status sections or tabs based on the actual lifecycle model:

- All employees.
- Ready / eligible.
- Pending review.
- Approved/reviewed.
- Blocked / exception.
- Held or excluded.
- Returned for correction.

**All means every employee record associated with the selected payroll run**, including employees who are already reviewed, blocked, held or excluded. Do not silently omit anyone. Make exclusion status and reason visible.

## 5.2 Search, sort and filters

Support:

- Search by employee name and employee ID.
- Department and designation.
- Employment/pay category.
- Payroll status.
- Attendance/input status.
- Exception type.
- Net pay range.
- Gross pay range.
- Variance from previous period.
- Input source (manual/import/built-in).

Sort by:

- Name A–Z / Z–A.
- Employee ID.
- Department.
- Gross pay.
- Deductions.
- Net pay.
- Payroll status.
- Largest positive/negative variance.
- Exception count.

Provide clear active-filter chips, Clear All, result count and stable sort behavior.

## 5.3 Employee-level review details

Tapping an employee opens a detailed approver view containing:

- Employee identity, department, designation and pay category.
- Run ID and period.
- Attendance/payable-day summary, with source provenance.
- Earnings component breakdown.
- Deductions component breakdown.
- Gross and net figures.
- Salary revision/effective-date context.
- Overtime/arrears/adjustments where present.
- Warnings, blockers and missing information.
- Comparison to prior finalized period where meaningful.
- Audit events relevant to that employee/run.
- Existing review status and reviewer comment.

Approver actions:

- Mark employee reviewed (if supported by the state machine).
- Flag for correction with a mandatory reason.
- Return one employee's data to the operator, if the current lifecycle supports employee-level correction.
- Approve the entire eligible run only when all mandatory run-level gates pass.
- Approve eligible records in bulk only if the payroll lifecycle supports partial review safely; do not accidentally represent a partially reviewed run as fully approved.

Do not mutate source attendance or salary values from an approver-only read screen. Corrections must be routed to the authorized operator/admin with an audit record.

## 5.4 Separation of duties

Preserve the existing rule that an operator cannot approve their own payroll run.

- Track who created, imported, edited and submitted each run.
- Track who reviewed and approved it.
- Reject self-approval even if the user has multiple roles.
- Preserve approver identity, timestamp, decision and comment.
- Require a reason for send-back/rejection.
- Recalculate and re-review after material payroll changes.
- Never let a bulk action bypass employee-level blockers or run-level gates.

---

# 6. Employee directory — archive, delete, detail and lifecycle

The user reports that there is no employee delete option. Add a clear and safe employee lifecycle action.

## 6.1 Employee detail administration

Admin/authorized staff should be able to inspect payroll-related employee information:

- Identity and employee ID.
- Department/designation/category.
- Active/inactive/terminated state and effective date.
- Contact details where needed.
- Payroll identifiers with masking for sensitive values.
- Salary structure and revision history.
- Attendance/payable-day history.
- Payroll run participation and payslip history.
- Arrears/adjustments and open payroll queries, according to permission.
- Audit trail of modifications.

Support authorized editing, but keep field-level permission checks in the domain/repository layer. A hidden button is not security.

Sensitive changes such as employee ID, PAN, bank data, salary structure, employment status and department must have appropriate validation, confirmation and audit details. Prefer effective-dated salary revisions instead of overwriting past salary values.

## 6.2 Delete versus archive/deactivate

Implement both concepts carefully:

**Default action: Archive / Deactivate employee.**

- Employee is no longer selectable for future payroll runs after the effective date.
- Historical payroll, payslips, attendance, audit and payment references remain intact.
- Show inactive status in the directory with filters.
- Require reason and effective date.
- Record who performed the action and when.

**Permanent deletion:**

- Only allow if the employee has no payroll run, payslip, salary revision, payment, attendance, audit or other legally/operationally required history, and if the configured retention policy permits it.
- Require high-level admin permission, re-authentication and explicit two-step confirmation.
- Explain exactly what will be deleted.
- If any financial history exists, block permanent deletion and offer archive/deactivation instead.
- Never cascade-delete finalized payroll or payslip data.
- Do not silently remove employee records referenced by historical reports or exports.

Use terminology that makes the difference clear. Do not present “Delete” as a simple trash icon action.

## 6.3 Employee directory improvements

- Search by name/ID.
- Filter by department, designation, category, status, payroll participation and join/exit dates.
- Sort by name, ID, department, join date, pay category and employee status.
- Bulk selection for safe actions such as export or archive (subject to role permissions).
- Clearly show active/inactive/archived state.
- Provide empty, error, loading and no-result states.

---

# 7. Admin improvements

Admin is responsible for application configuration, employee master data, roles/permissions, departments, notices and governance. Keep these inside the payroll product boundary.

## 7.1 Dynamic department management

The user wants to add/remove or edit departments such as Nursing, Laboratory, Doctors, Pharmacy, Support and Administration.

Create a Department Management screen with:

- Department list.
- Add department.
- Edit department name/code/description.
- Assign a department head/contact only if needed by the product.
- Active/inactive status.
- Search, sort and filter.
- Employee count and relevant payroll expenditure summary if data exists.
- Department history and audit log.

Also consider payroll-relevant Designations and Employee Categories as separate controlled master lists.

Rules:

- Do not hard-code the department list in UI logic.
- Use stable IDs/codes; never use the display name as the database key.
- Renaming a department must not break historical payroll/report records.
- Do not hard-delete a department while active employees or historical payroll records reference it.
- Archive/deactivate it or require employee reassignment first.
- Preserve the historical department snapshot used in finalized payroll records.
- Validate unique department code/name according to organization policy.

## 7.2 Multi-role user assignment

The user wants one account to have two or more roles.

Upgrade the role model from a single-role assumption to a safe multi-role assignment model if the current source truly stores only one role.

Requirements:

- A user can have multiple explicitly assigned roles.
- Show assigned roles as readable chips/list items.
- Admin can add/remove roles with confirmation and audit.
- Support permission scope where appropriate (for example, assigned department scope).
- Admin cannot grant roles beyond their own authority.
- Users cannot grant roles to themselves.
- Show effective permissions clearly before saving.
- Add a role/permission matrix to the Admin interface.
- Allow a user to switch the visible role/workspace context only as a UI convenience; this must not be the security control.
- Enforce authorization in domain/repository actions, not only by hiding UI elements.
- Deny by default for unrecognized permissions.
- Log role additions/removals, scope changes and permission changes.

**Segregation-of-duties guardrails:**

- Multi-role assignment must not allow a user to approve a payroll run they created, imported or materially modified.
- An Admin role alone must not silently grant Approver authorization unless that role is explicitly assigned and policy permits it.
- If a combination creates an unsafe conflict, warn and block assignment or block the conflicting action with a clear reason.
- Role combination policy must be explicit and tested.
- Preserve old role data through a versioned migration and test existing users.

## 7.3 Full employee detail access and editing

Admin should be able to view all payroll-relevant employee details and edit fields allowed by policy.

- Use a clear profile sections layout.
- Show read-only vs editable fields clearly.
- Mask sensitive identifiers by default.
- Require re-authentication or step-up confirmation for critical changes where appropriate.
- Record old value, new value, reason, user and timestamp in the audit history (mask sensitive values in logs).
- Salary changes must create effective-dated revisions.
- Finalized payroll snapshots must remain immutable. If employee data changes after finalization, use a correction/adjustment workflow for future payroll, not retroactive silent mutation.

## 7.4 Payroll notices and announcements

Add an Admin notice composer and improve the employee notice inbox.

Admin can create payroll-related notices targeted to:

- All employees.
- One or more departments.
- Selected employee categories.
- Selected roles.
- Specific employees.
- Operator/Approver/Admin audiences when appropriate.

Fields:

- Title.
- Message/body.
- Priority (normal/important/urgent).
- Audience/target.
- Publish time and expiry date.
- Optional action link to a payroll screen.
- Acknowledgement required toggle if genuinely needed.

Features:

- Preview before publishing.
- Confirmation with recipient count.
- Read/unread status and acknowledgement tracking where enabled.
- Edit/cancel rules for already-published notices.
- Audit history.
- Do not expose one employee's private payroll information in a general notice.
- Keep announcements payroll-related; do not turn this into a general hospital social feed.

## 7.5 Admin dashboard

Upgrade to show:

- Active employees and archived employees.
- Department counts.
- Current payroll period status.
- Pending payroll actions.
- User/account security alerts.
- Recent admin changes.
- Payroll notices.
- Import/export activity.

Do not duplicate the operator dashboard. Admin overview should focus on configuration, access, data governance and payroll oversight.

---

# 8. Export Center — filters, sorting, attendance joining and professional outputs

The export functionality must become a complete, reusable **Export Center**, not a single export button.

## 8.1 Export types

Offer only types supported by the current data model and permissions:

- Employee directory.
- Employee payroll master summary.
- Attendance/payable-day summary.
- Daily attendance detail for a selected period.
- Payroll register.
- Payroll earnings and deductions breakdown.
- Department-wise payroll summary.
- Payslip bundle.
- Payment/bank advice summary (record/export only; no bank disbursement).
- Statutory/compliance summary when calculations and rules are actually supported.
- Import batch/rejected-row report.
- Payroll exception report.
- Salary revision report.
- Audit report (restricted to authorized roles).

## 8.2 Filters and sorting

Support relevant filters:

- Date range / payroll period / financial year.
- Department.
- Designation.
- Employment/pay category.
- Employee active/inactive/archived status.
- Payroll run status.
- Attendance/day status.
- Input source.
- Exception status/type.
- Employee ID/name range or selected employees.
- Salary/net-pay range where authorized.

Support sorting by:

- Employee name.
- Employee ID.
- Department.
- Designation.
- Date.
- Attendance status.
- Gross pay.
- Deductions.
- Net pay.
- Payroll status.

Show applied filters, selected sort, number of records and generated date range.

## 8.3 Field selection and preview

Before generating an export:

- Let the user select permitted columns/fields.
- Provide useful field presets for Employee, Attendance, Payroll Register and Audit.
- Allow column ordering where practical.
- Preview the first rows and totals.
- Show warnings for masked/omitted sensitive fields.
- Show the exact number of employees/records that will be exported.
- Confirm the output format and destination/share action.

Sensitive fields such as full PAN, bank account, phone/email and other personal data must be permission-gated and masked by default. Do not export data merely because it exists in the database.

## 8.4 Automatically include attendance for each selected employee

When the user selects Employee Directory or Payroll Register export and enables **Include attendance for selected period**:

- Join attendance/payable-day summaries to each employee by stable employee ID and the selected date/pay period.
- Include present, absent, paid leave, unpaid leave, weekly off, public holiday and unrecorded totals where those states are available.
- Optionally include a second detailed sheet/file with each individual day record.
- Make it clear whether the export contains summary totals or daily rows.
- Employees with no attendance data must show `Not recorded`, not zero present/absent unless the source proves that value.
- Never create attendance records as a side effect of exporting.
- Never infer absence from missing data.
- Validate one-to-one/many-to-one join cardinality so attendance is not multiplied by duplicate joins.
- Report unmatched employee IDs separately.

## 8.5 Output formats

Provide only formats that can be generated and tested:

### CSV
- Correct UTF-8 encoding and delimiter handling.
- Quoted fields and consistent header names.
- Protect against spreadsheet formula injection for untrusted text beginning with formula-trigger characters such as `=`, `+`, `-` or `@`.
- Correct Indian currency/date formatting where a human-readable CSV is intended; also preserve machine-friendly numeric fields where appropriate.

### XLSX
- Professional workbook with appropriate sheet names.
- Summary sheet plus detailed employee/attendance sheet as applicable.
- Frozen headers, filters, useful column widths and number formats.
- No macros.
- No unintended formulas or external links.
- Totals that reconcile to the source query.

### PDF / Print
- The Pay Strip branding and hospital/employer header where configured.
- Report title, period/date range, generation timestamp and generated-by identity.
- Applied filters and record count.
- Clear table headings and repeating headers across pages.
- Page numbers, footer and confidentiality label.
- Proper page breaks, margins and column widths.
- Currency/date formatting and totals.
- No clipped content, overlapping text or illegible micro-fonts.
- Mark drafts clearly as `DRAFT` and finalized official records clearly as `FINAL` where appropriate.
- Payslip PDFs must remain individual, secure and employee-specific.

Use Android's safe file-sharing mechanism (content URI/FileProvider or appropriate system sharesheet). Do not share raw private file paths. Do not expose exported files to all applications by default.

## 8.6 Export history

Add an Export History screen or section showing:

- Export name/type.
- Date/time.
- Filter summary.
- Created by.
- Format.
- Record count.
- Completion/failure state.
- Expiry/retention information if files are stored.

Avoid storing highly sensitive exports indefinitely without a retention policy.

---

# 9. Profile page — fix photo edit and registered-device layout

The user reports that the **Edit Photo** button does not work. Treat this as a bug to reproduce and fix, not as a new cosmetic button.

## 9.1 Photo picker behavior

- Inspect the current ProfileScreen and photo picker Activity Result callback.
- Use Android's system Photo Picker through the current supported Activity Result API (for Compose, `PickVisualMedia` / `rememberLauncherForActivityResult`) where compatible with the project's dependency versions.
- Restrict selection to images.
- On result, validate the URI, MIME type, readable stream and image dimensions/size.
- Copy/normalize the image into app-private storage if a durable local profile photo is required; do not rely on a temporary URI grant after process death.
- Optionally provide crop/fit preview if feasible and accessible.
- Save the new photo path/reference in the profile record.
- Update the visible avatar immediately and after app restart.
- Add Remove Photo / Restore Initials action.
- Handle cancel, permission/provider errors, unsupported file and decode failure gracefully.
- Do not request broad storage permission unnecessarily.
- Add tests/manual checks for picker launch, selected image, persistence, restart, replacement and removal.

Official Android reference: https://developer.android.com/training/data-storage/shared/photo-picker/standard

## 9.2 Registered device names

The current registered-device area has a long device name that breaks the layout.

- Device name should wrap gracefully or ellipsize with a clear expansion/detail action.
- Keep a short human-readable device label on the first line.
- Put device model / identifier / last-active information in secondary text.
- Mask session tokens and sensitive identifiers.
- Add Copy ID only if useful and safe.
- Avoid horizontal overflow at small widths and large font scales.
- Test extremely long names, Unicode characters and missing device names.

---

# 10. Validation framework — consistent and complete

Create or improve a shared validation approach so the same rule is not implemented differently in multiple screens.

For each field, document:

- Data type.
- Required/optional status.
- Minimum/maximum length or value.
- Format/pattern where applicable.
- Allowed values.
- Cross-field relationships.
- Domain/business rule.
- Error message and recovery action.
- Whether the field is sensitive and how it is displayed/exported.

## 10.1 Employee validation

Examples:

- Employee ID required, unique and stable; do not silently rewrite it after payroll history exists.
- Name required; trim accidental whitespace; allow valid local-language characters.
- Email format validated if entered.
- Phone normalized and length/format validated for the chosen country.
- Department/designation must reference active master records.
- Joining/exit/effective dates must be chronologically valid.
- Employment/pay category must be one of configured values.
- Salary amount cannot be negative and must respect currency precision.
- Bank/PAN identifiers validated using the appropriate current format only when collected; mask in UI/logs/exports.

## 10.2 Salary and payroll validation

- Salary components have allowed type, amount/percentage and effective date.
- Percentage-based components must reference a defined base.
- No duplicate component for the same employee, type and effective period unless policy allows it.
- Effective date ranges must not overlap incorrectly.
- Gross/net values are calculated, not freely editable text.
- Deductions cannot create an invalid negative payable without an explicit authorized rule.
- Payable days cannot exceed eligible period days under the configured calendar policy.
- Paid/unpaid leave and attendance states must reconcile.
- Overtime hours must be non-negative and respect configured bounds/approval rules.
- Arrears/recoveries require period, reason and authorization.
- A finalized payroll run cannot be silently changed.

## 10.3 Form behavior

- Validate on blur and before submit; do not aggressively display every error before the user interacts.
- Provide field-level messages and a concise form-level error summary.
- Preserve valid entered values after validation failure.
- Focus/scroll to the first invalid field when appropriate.
- Use accessible error semantics.
- Prevent double-submit and duplicate save.
- Show progress and final result.
- Confirm destructive or high-impact actions.
- Show offline/permission failures explicitly.

## 10.4 Import validation

- File type, size, encoding and structure.
- Required columns and mapping.
- Duplicate file/batch detection.
- Duplicate employee/date rows.
- Unknown employee IDs.
- Invalid dates and numbers.
- Negative/over-limit values.
- Dates outside selected period.
- Conflicting records from two input sources.
- Rows referencing archived employees.
- Row-level Accepted / Warning / Rejected result with actionable message.
- Preview and explicit commit confirmation.

Never silently coerce invalid data into a valid payroll value.

---

# 11. Payroll calculation audit — do not assume it is correct

This is a mandatory audit, not a cosmetic refactor.

The published workflow guide says the domain uses `BigDecimal` and supports Indian payroll items including PF, ESI, PT and TDS. The agent must inspect the actual current calculation code and tests to verify that statement.

## 11.1 Audit existing engine

Inspect the actual `PayrollCalculationEngine`, helper functions, component definitions, rounding logic, compliance rule records and all call sites.

Produce a calculation inventory containing:

- Every earning component.
- Every deduction component.
- Recurring versus variable classification.
- Eligibility conditions.
- Formula and base amount.
- Proration method.
- Rounding point and mode.
- Effective-date behavior.
- Source of each input.
- Applicable payroll period.
- Rule version used.

Do not infer formulas from a UI label. Trace the calculation to code and stored rule definitions.

## 11.2 Arithmetic and precision

- Do not use `Float` or `Double` for currency calculations.
- Use `BigDecimal` or an equally exact minor-unit representation.
- Define scale, currency precision and rounding policy explicitly.
- Avoid rounding each intermediate value unless the applicable rule requires it.
- Test component-level and final-total rounding.
- Avoid double-counting allowances, overtime, arrears or deductions.
- Use a single authoritative calculation path for preview, approval, payslip and reports.
- Persist a reproducible payroll calculation snapshot/rule version with finalized payroll.

## 11.3 Required calculation scenarios

Create independent expected-value test vectors and unit tests for at least:

- Zero salary / zero earnings where valid.
- Exact paise values and rounding boundaries.
- Monthly employee with full payable period.
- Partial month / joining date / exit date.
- February 28/29 days and 30/31-day months.
- Paid leave and unpaid leave.
- Half-day only if policy supports it.
- Overtime with authorized hours and configured rate.
- Fixed and percentage allowances.
- Multiple deductions.
- Advances and recoveries.
- Arrears from previous periods.
- Salary revision effective mid-period.
- Different employee/pay categories (fixed monthly, per shift or visiting, if supported).
- Employee on hold/excluded.
- Duplicate input import.
- Recalculation after an approved correction.
- Rounding at component and final-pay levels.
- Statutory threshold/eligibility boundary cases.
- Empty/missing/invalid inputs.

Cross-check expected results independently (for example, a manually verified spreadsheet or separate reference calculation). Do not generate expected values using the same production function being tested.

## 11.4 India/Gujarat compliance rules

Do not hard-code old contribution/tax percentages as permanent constants.

- Use versioned, effective-dated statutory rule configuration.
- Store source, rule name, effective-from/effective-to, eligibility, wage base, ceiling, rate, rounding and rule version.
- Keep employer contributions separate from employee deductions and net pay.
- Distinguish tax-year/pay-date rules when applicable.
- Record the exact ruleset used for each payroll run.
- Add a clear “needs compliance review” warning if a rule has no verified current source.
- Do not describe the application as legally compliant merely because it displays PF/ESI/PT/TDS labels.

Research found that the Ministry of Labour publishes the four Labour Codes and 2026 Central Rules, and the Government announced the Codes' commencement from 21 November 2025. The Income Tax Department's current TDS guidance describes the Income Tax Act, 2025 treatment for salaries paid from 1 April 2026. Therefore, old tax section references or old payroll assumptions must not be reused without review.

Official references for verification:
- Ministry of Labour — Labour Codes and 2026 Central Rules: https://www.labour.gov.in/offerings/schemes-and-services/details/labour-codes-gzNzQzMtQWa
- PIB — implementation announcement, 21 November 2025: https://www.pib.gov.in/PressReleasePage.aspx?PRID=2192463&lang=2&reg=3
- Income Tax Department — TDS compliance and 2026 transition: https://www.incometax.gov.in/iec/foportal/help/all-topics/e-filing-services/tds-compliance
- Gujarat Commercial Tax — published profession-tax schedule (verify it is still current before applying): https://commercialtax.gujarat.gov.in/vatwebsite/download/schedule/Rate_of_Profession_Tax.pdf

These links are starting points for research, not permission to hard-code rates without verification. If a rate, threshold, wage definition or eligibility condition is uncertain, explicitly report it and keep the configuration pending review.

## 11.5 Calculation audit result

At completion, produce a table:

| Area | Code inspected | Test cases | Result | Defect / uncertainty | Fix |
|---|---|---|---|---|---|

Classify each result as:

- Verified correct for the stated rule and test coverage.
- Incorrect — defect identified and fixed.
- Incomplete — missing behavior/tests.
- Unverified — cannot confirm without current legal/policy source or expert review.

Never write “all calculations are perfect” unless the relevant code and tests actually support that conclusion. Even after passing tests, say what legal/business rules still require employer/payroll-professional confirmation.

---

# 12. Reports — more informative charts, not decorative charts

Improve the Reports screen with useful payroll analytics. Only show charts supported by actual data.

Suggested visualizations:

1. **Payroll trend line:** gross, deductions and net payroll across periods.
2. **Department-wise horizontal bar chart:** net payroll or gross payroll by department, sorted descending.
3. **Earnings vs deductions stacked bar:** compare components across periods.
4. **Gross-to-net waterfall:** explain how gross earnings become net pay.
5. **Salary composition donut:** earnings or deduction composition for one selected period, only when categories are meaningful.
6. **Payroll variance chart:** current period against prior period, with absolute and percentage difference.
7. **Attendance/payable-day summary chart:** present, absence, paid leave, unpaid leave and unrecorded data, with a warning that missing data is not absence.
8. **Exception trend chart:** import/validation/payroll exceptions across periods.

Report controls:

- Period/date range.
- Department.
- Employee category.
- Payroll status.
- Component type.
- Search/drill-down.
- Export current filtered report.

Chart quality rules:

- Clear titles, units, axes, legends and time period.
- No misleading truncated axes.
- No 3D charts.
- Do not use a pie/donut when categories are numerous or hard to compare.
- Use data labels/tooltips when they add value.
- Provide a textual/table alternative for accessibility.
- Tapping a chart segment/bar should open the matching detail list if possible.
- All graph values must reconcile exactly with the underlying report data.
- Show a meaningful empty state if there is insufficient data.

---

# 13. About Developer page — academic project identity

Add a dedicated **About Developer** or **About This Project** page. It should be accessible from a clear About entry in the app's More/Settings area and optionally from the login screen's secondary About link.

Display these exact details as supplied by the user:

**Name:** Viraj Garach  
**University:** Atmiya University  
**Program:** B. Tech IT  
**Enrollment No.:** 240004022  
**Project:** The Pay Strip — Hospital Employee Payroll Management System

Do not invent a semester, graduation year, faculty guide, official university partnership, university endorsement or contact information.

## 13.1 Official Atmiya University logo

Use the genuine Atmiya University logo/emblem from an official Atmiya University source. Do not recreate the emblem with AI, use an unofficial low-quality social-media image, or substitute another institution's seal.

Official source references identified during research:

- Atmiya University official website: https://atmiyauni.ac.in/
- Official Atmiya University public self-disclosure PDF containing institutional branding: https://atmiyauni.ac.in/public/file/1760612912.Public%20Self-Disclosure_UGC.pdf
- Official Atmiya University annual-report/event publication containing the university wordmark: https://atmiyauni.ac.in/public/file/1736268897.Annual%20Report%20of%20Event%20through%20clubs%20and%20Forums_2019-20.pdf

The publications show the Atmiya emblem/wordmark in blue and gold. Obtain the cleanest legitimate logo asset available from the official source, check resolution and transparency, and include it in the project assets with source/attribution note if required. If a clean standalone asset cannot be extracted, use the official publication image without distorting or fabricating the emblem. Do not use the NAAC mark as if it were the university logo.

## 13.2 Page design

- Premium light design consistent with The Pay Strip.
- Official university logo with correct aspect ratio and adequate clear space.
- Developer name and academic details in a respectful, clean profile layout.
- Project title and a concise description of what the app does.
- Optional technology stack section using only verified technologies actually used in this repository.
- Optional version/build information from the current application.
- Do not make the page look like a university-issued certificate or official institutional endorsement.
- Label it clearly as a student/developer project.

---

# 14. Missing screens and routes to consider

Inspect the existing route graph first. Reuse or expand existing screens where possible. Add new screens only where a complete workflow needs them.

Potential additions or expanded destinations:

1. Employee My Pay Home.
2. Employee Attendance Calendar.
3. Attendance Day Detail / Correction Request.
4. Employee Pay Breakdown.
5. Employee Recognition & Appreciation (optional, governed feature).
6. Approver All Employees in Run.
7. Approver Employee Payroll Detail.
8. Employee Archive/Deactivate Confirmation and History.
9. Department Management.
10. Designation/Employee Category Management.
11. Multi-Role Assignment / Permission Matrix.
12. Admin Notice Composer and Notice Audience Preview.
13. Export Center.
14. Export Field Selection and Preview.
15. Export History.
16. Payroll Calculation Audit/Diagnostics view for authorized users or internal test report.
17. About Developer.

Do not add duplicate routes if the current app already has the feature in an equivalent screen. Map each requested capability to the current route and state whether it should be extended, split into a detail screen, or left as-is.

---

# 15. Data-model and migration considerations

Do not design the schema in isolation from the current database. Inspect current Realm models and actual repository usage first.

Potential model changes (adapt to the current persistence system):

- `Department` with stable ID/code, name, active/archive state and timestamps.
- `Designation` or equivalent payroll-relevant master record.
- User-to-role assignment relationship supporting multiple roles and optional scopes.
- Attendance/payroll day record with employee ID, work date, status, source, source batch, recorded-by, verified-by, timestamps and correction references.
- Attendance correction request with requested state, reason, status, reviewer and decision timestamps.
- Employee lifecycle/archive state with effective date and reason.
- Recognition event with issuer, recipient, approved category, note, date, points/badge and review state; no payroll effect.
- Export job/history with export type, filters, selected fields, creator, timestamp, file type, record count and status.
- Notice audience/target relationship and read/acknowledgement state.

Data integrity:

- Stable foreign keys/IDs, not display-name joins.
- No destructive cascade from department archive to employee or payroll history.
- Snapshot important names/categories on finalized payroll records where historical reporting requires them.
- Versioned migrations with a backup/recovery plan appropriate to the local database.
- Test migration from a database created by the current released APK.
- Do not silently lose profile images, audit records, salary revisions or payslips during migration.

---

# 16. Security, privacy and audit requirements

Payroll data is sensitive. Apply least privilege and field-level protection.

- Employee can see only their own payroll/attendance/payslip data.
- Operator can access only permitted payroll and employee records.
- Approver sees the whole relevant payroll run and can review, but cannot bypass source correction controls.
- Admin access is governed by explicit permissions and audited changes.
- Multi-role assignments must preserve separation of duties.
- Sensitive identifiers are masked by default.
- No passwords, secrets, full bank details or full PAN in logs.
- Profile images are stored safely and not accidentally shared.
- Export files use controlled content URIs and permissions.
- Notice audiences are validated server/local-authority-side as applicable.
- Audit every sensitive update, role change, archive/delete action, salary revision, attendance correction, payroll approval/finalization and export of sensitive data.
- Do not allow audit events to be edited through ordinary UI.
- Re-authenticate for destructive and high-impact actions when configured.
- Preserve payroll history; use adjustment runs for changes after finalization.

Do not claim that local encryption alone provides multi-user security or centralized tamper-proof audit. State the actual protection boundaries of the current local-only architecture.

---

# 17. Testing and acceptance criteria

The phase is not finished just because screens compile.

## 17.1 Employee tests

- Employee sees only their own My Pay data.
- Correct current and historical payslips appear.
- Calendar month navigation works.
- Present/Absent/Leave/Holiday/Weekly Off/Not Recorded are visually and semantically distinct.
- Missing data never becomes Absent automatically.
- Manual/import/built-in entries appear under the correct employee and date.
- Duplicate import does not duplicate calendar entries or payroll input.
- Employee cannot modify authoritative attendance directly.
- Correction request saves, appears in the proper queue and updates status.
- Recognition is optional, transparent and never changes salary.

## 17.2 Approver tests

- All employees in the selected run are displayed, including reviewed, pending, blocked and excluded.
- Counts and totals match the run population.
- Search, sort and combined filters work.
- Every employee detail opens the correct calculation breakdown.
- Blocked employee cannot be silently approved/finalized.
- Bulk actions respect selection, state and permissions.
- Operator cannot approve their own run, including when they also hold another role.
- Send-back requires a reason and is auditable.

## 17.3 Admin and employee directory tests

- Add, rename, archive and reactivate departments.
- Department with employees cannot be hard-deleted without safe reassignment/retention handling.
- Multiple roles can be assigned and removed according to policy.
- Role changes alter effective permissions correctly after refresh/re-login as appropriate.
- User cannot grant themselves a role.
- Conflicting role combinations cannot bypass separation of duties.
- Employee edits validate and audit correctly.
- Employee archive prevents future selection while preserving history.
- Permanent deletion is blocked when payroll history exists.

## 17.4 Export tests

- Filters and sorting apply to the actual export query.
- Field selection works and respects permissions.
- Attendance is joined to the correct employee and period.
- No duplicate employee rows due to attendance join multiplication.
- Unknown employee IDs are reported.
- CSV/XLSX/PDF files open correctly.
- Print layout has no overlap, clipping or missing totals.
- CSV formula-injection protection is verified.
- Sensitive data is masked/omitted unless authorized.
- Export history accurately records the operation.

## 17.5 Profile tests

- Photo picker opens.
- Photo can be selected, previewed, saved, displayed after restart, replaced and removed.
- Cancel does not erase the previous photo.
- Invalid/unreadable/oversized image is handled gracefully.
- Long registered-device names do not clip or overflow.

## 17.6 Payroll calculation tests

Run the full calculation audit in Section 11. Compare independent expected values. Record exact results and any items needing payroll expert/legal validation.

## 17.7 Build and UI tests

- Run existing unit tests and add new domain/UI tests.
- Run lint/static analysis.
- Build debug APK successfully.
- Test compact and larger Android screens.
- Test large font sizes and keyboard open states.
- Test TalkBack semantics for custom calendar and charts.
- Test reduced-motion behavior.
- Capture screenshots of all changed major screens.
- Test critical workflows on an emulator or physical Android device where available.
- If runtime/device testing was not performed, state that clearly.

---

# 18. Implementation sequence

Work in this order. Do not start by making random UI edits.

### Phase A — Source audit and plan

1. Inspect the latest source and APK.
2. Build the As-Is / Gap / Change matrix.
3. Identify models/routes/screens that already satisfy each requirement.
4. Identify migrations and security risks.
5. Audit the payroll calculator and tests before changing formulas.
6. Write a concise implementation plan and risk list.

### Phase B — Domain and data integrity

1. Design/version the attendance day model and correction request flow.
2. Design safe employee archive lifecycle.
3. Design dynamic department/designation masters.
4. Design multi-role assignments and separation-of-duties rules.
5. Design export query/filter model.
6. Add migration and integrity tests.

### Phase C — Employee experience

1. Build My Pay Home.
2. Build attendance calendar and day detail.
3. Connect payroll inputs to employee calendar.
4. Build salary breakdown and payslip navigation.
5. Connect payroll questions/correction requests.
6. Add governed recognition feature if criteria can be implemented safely.

### Phase D — Approver experience

1. Build all-employee review list.
2. Add status tabs, filters and sort.
3. Add employee-level payroll review detail.
4. Add exception drill-down and review comments.
5. Verify approval gates and separation of duties.

### Phase E — Admin and employee directory

1. Employee edit/archive/delete-safe flow.
2. Department/designation management.
3. Multi-role assignment and permission matrix.
4. Admin notices and audience targeting.
5. Admin dashboard improvements.

### Phase F — Exports, profile, reports and About

1. Export Center, filters, sorting, field selection and preview.
2. Automatic attendance association in exports.
3. Professional PDF/XLSX/CSV/print templates.
4. Fix profile image flow.
5. Fix registered-device long-name layout.
6. Upgrade report chart types and drill-down.
7. Add About Developer page and official Atmiya logo asset.

### Phase G — Verification and delivery

1. Run full tests and calculator audit.
2. Run build/lint.
3. Test critical workflows on emulator/device.
4. Check migration from existing app data.
5. Capture screenshots.
6. Produce a final gap/verification report.

---

# 19. Required final delivery from the coding agent

Deliver all of the following:

1. Updated Android project source.
2. Updated debug APK (and release build only if properly signed/configured; never include private signing keys).
3. `PHASE_2_IMPLEMENTATION_REPORT.md` containing:
   - Baseline audit findings.
   - Files/classes changed.
   - New and updated screens.
   - Features completed, partial, deferred and not implemented.
   - Database/model migration notes.
   - Security and permission changes.
   - Export formats verified.
   - Calculation audit table with exact test results.
   - Open legal/payroll policy questions.
4. `SCREEN_INVENTORY.md` or equivalent mapping every screen/route to its purpose, roles, actions and states.
5. Screenshots of Employee My Pay, attendance calendar, approver all-employees list/detail, employee archive, department management, multi-role assignment, Export Center, profile photo, reports and About Developer.
6. Test results and build/lint results.
7. List of known limitations and steps still requiring physical-device or domain-expert verification.

Use the existing repository conventions and update relevant documentation. Do not overwrite unrelated design/architecture documents without explaining the change.

---

# 20. Final instruction — quality and honesty

Think like a team building a real payroll application for daily use in a hospital.

The Employee experience must feel useful, trustworthy and personal. The Approver must be able to inspect every employee in a payroll run. Admin must be able to maintain departments, roles, employee data and payroll notices without breaking historical records. Exports must be professional, filterable and accurate. Calculations must be tested rather than assumed. Attendance must have a clear source and must never be inferred from missing data. Recognition must be fair and must not become an opaque performance score.

**Do not expand beyond Hospital Employee Payroll Management System. Do not add patient/clinical/roster features. Do not fabricate integrations. Do not claim tests passed when they were not run. Do not claim calculations are correct without independent expected-value tests. Preserve existing working features and historical payroll data.**

The implementation is complete only when the actual Android app, its data model, its permission rules, its exports and its tested workflows agree with this specification.
