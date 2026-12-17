# Master Prompt — Hospital Employee Payroll Management System: Android UI/UX Design

> **Purpose of this file:** Give this prompt to an AI product designer, Android UI engineer, or design agent to produce the complete visual and interaction specification for the **Hospital Employee Payroll Management System**. The output of that work must be a separate, implementation-ready `Design.md` document. This file is the design instruction brief; it does not authorize features outside the payroll-system boundary.

---

## 1. Your role and mission

Act as a principal mobile product designer, Android interaction designer, visual-design-system lead, accessibility specialist, and Jetpack Compose design engineer.

Design a distinctive, premium, highly polished, and exceptionally smooth **native Android application** for a Hospital Employee Payroll Management System.

The product must look and feel like a carefully crafted financial/workflow application: trustworthy, precise, calm, modern, efficient, and easy to understand. Do not produce a generic college-project interface, a web dashboard squeezed into a phone, or an AI-generated template full of repetitive cards and gradients.

Do not start coding. Produce a complete design specification that can be implemented consistently using Kotlin and Jetpack Compose.

## 2. Product boundary — non-negotiable

The application is only:

**Hospital Employee Payroll Management System**

Its purpose is employee payroll records, salary structures, payroll inputs, salary calculation, payroll review and approval, payslips, payroll reports, payroll configuration, and payroll audit/security.

### In scope

- Payroll-focused employee profile and salary records.
- Salary components, salary revisions, allowances, deductions, and adjustments.
- Three payroll-input methods:
  1. Manual payroll-input entry.
  2. File import from a selected spreadsheet/delimited file.
  3. A small built-in attendance-input experience limited to payroll-relevant totals/events.
- Payroll preview, validation, calculation, review, approval, finalization, and locking.
- Payslip list, detailed payslip, download/share controls, and salary history.
- Payroll reports and payroll-related audit views for authorized users.
- Employee payroll self-service within the Android application.
- Role-specific navigation and access states.
- Offline, sync, stale-data, import-validation, and error states.

### Explicitly out of scope

Do not design screens for patients, appointments, billing, pharmacy, inventory, clinical work, recruitment, performance management, training, complete HRMS, full shift rostering, biometric attendance, GPS/geofencing, or general hospital operations.

Do not build a standalone attendance application. The limited attendance-input screens exist only to feed payroll calculations.

Do not design a separate web portal, desktop UI, or website. All required user experiences belong in Android.

If a screen or component does not help an authorized user maintain, calculate, verify, approve, explain, access, or report payroll, exclude it.

## 3. Design goals

Prioritize these goals in this order:

1. **Clarity:** Users should understand payroll totals, salary components, exceptions, and next actions without guessing.
2. **Trust:** Amounts, dates, employee identity, approval status, and calculation origins must be visually unambiguous.
3. **Speed:** Common payroll tasks should require as few meaningful steps as possible without skipping validation or approval controls.
4. **Smoothness:** Navigation, scrolling, form interaction, loading, and transitions must feel responsive and stable on mid-range Android devices.
5. **Distinctiveness:** Create a coherent visual identity and custom component language rather than copying a competitor or relying on default Material components unchanged.
6. **Accessibility:** The interface must work for different font sizes, contrast needs, screen readers, and motor abilities.
7. **Consistency:** Every role and module must use the same design tokens and interaction rules.

## 4. Visual direction

Explore a visual direction that can be described as:

**Premium financial precision + calm hospital professionalism + modern native Android.**

A working visual concept such as **LedgerFlow** may be used internally as a design codename, but do not rename the project or replace its official title.

A possible initial palette to test is:

- Deep navy: `#142A3A` — primary text, emphasis, and selected dark surfaces.
- Teal: `#247C79` — primary action and positive workflow emphasis.
- Mist: `#E9F1EE` — quiet supporting surfaces.
- Warm ivory: `#F6F4EF` — light background option.
- Muted amber: `#D4A45D` — limited attention or pending-state accent.

These are starting values, not fixed requirements. Validate contrast in light and dark themes and adjust as needed. Define complete semantic tokens for primary, secondary, background, surface, border, text, disabled, success, warning, error, info, selected, and focus states. Do not communicate meaning by color alone.

Avoid:

- Excessive gradients or glassmorphism.
- A giant rounded card around every small piece of information.
- Decorative charts that do not answer a payroll question.
- Too many accent colors.
- Tiny low-contrast labels.
- Dense desktop-style tables squeezed into narrow mobile screens.
- Unnecessary illustrations, mascots, or motion.
- Generic AI-looking interfaces and default placeholder content.
- Copying any one reference product screen pixel-for-pixel.

Use shape, spacing, typography, alignment, hierarchy, and restrained color to create the identity.

## 5. Android design foundation

Design for native Android, preferably using Kotlin and Jetpack Compose with Material 3 as a foundation and a custom design system layered on top.

Specify:

- Design tokens: color, typography, spacing, shape, elevation, border, icon size, and motion.
- Responsive layout rules for compact phones, larger phones, and tablets.
- Portrait-first layouts with deliberate landscape behavior where useful.
- Edge-to-edge behavior and system-bar styling.
- Navigation structure and back behavior.
- Compose component specifications and state contracts.
- Light and dark themes.
- Dynamic font scaling and content resizing.
- Touch targets of at least 48dp where applicable.
- Screen-reader labels, semantic grouping, and logical focus order.
- High-contrast and color-vision considerations.
- Reduced-motion behavior.

Do not assume a single fixed screen size. Show how key screens adapt between compact and expanded widths.

## 6. Navigation and role experiences

Design a clear navigation model for the proposed roles. The exact role set may be configured, but the initial design should consider:

- Administrator.
- Payroll operator / HR payroll user.
- Payroll reviewer / approver.
- Employee.

Do not give every role the same navigation if their responsibilities differ. Do not make hidden UI the only security control; the architecture must enforce permissions independently.

Recommended navigation areas may include:

- Overview.
- Employees (payroll records only).
- Payroll runs.
- Payroll inputs.
- Payslips.
- Reports.
- Audit / activity (authorized roles only).
- Settings / payroll configuration (authorized roles only).

Choose an Android-appropriate navigation pattern. Explain when to use bottom navigation, a navigation rail, a navigation drawer, top-level tabs, or contextual navigation. Avoid putting every destination in one crowded bottom bar.

An employee should see a simple personal payroll experience, not administrative controls. A payroll operator should have efficient data-entry and payroll-run workflows. An approver should be able to review totals, exceptions, and supporting detail before approving.

## 7. Required screen inventory

Produce a screen inventory with screen ID, purpose, user roles, entry points, primary action, secondary actions, data shown, permission requirements, and important states.

Design at least the following screens where applicable:

### 7.1 Access and setup

- Launch / session restoration.
- Sign-in.
- Secure re-authentication for sensitive payroll actions.
- First-run or organization setup only if required by the chosen deployment model.
- Session-expired and account/device-revoked states.

Do not invent a particular identity provider before the architecture selects one.

### 7.2 Role dashboards

**Payroll administrator/operator dashboard:**

- Current payroll period.
- Payroll-run status and next action.
- Counts of employees included, verified, pending, or blocked.
- Total gross, deductions, and net payroll where authorized.
- High-priority validation exceptions.
- Recent payroll activity.
- Clear primary action such as continue draft, validate inputs, or review payroll.

**Approver dashboard:**

- Payroll runs awaiting review.
- Key totals and period comparisons.
- Exception count and severity.
- Approval history and pending decisions.
- Clear review/approve/reject actions with confirmation and reason capture where required.

**Employee dashboard:**

- Latest finalized payslip and net amount.
- Pay-period label and payment status if available.
- Salary breakdown entry point.
- Previous payslips and relevant payroll notices.
- Payroll query/correction status if that feature is included.

Use sample data only when clearly marked as illustrative. Do not present fictional values as real hospital data.

### 7.3 Payroll employee records

- Employee payroll directory with search, filters, and sorting.
- Employee payroll profile.
- Employment category and payroll status.
- Salary structure summary.
- Salary revision history.
- Authorized edit/add flows.
- Empty, no-results, access-denied, and loading states.

Do not turn these screens into full HR personnel files. Show only the information required for payroll.

### 7.4 Salary structure and components

- Salary structure list.
- Salary structure detail.
- Create/edit salary structure.
- Earning and deduction component editor.
- Effective-date selection.
- Salary revision preview and confirmation.
- Validation for missing, overlapping, or invalid effective dates.

Make fixed, variable, one-time, and policy-driven components visually distinct. Explain units and calculation bases in plain language.

### 7.5 Payroll input hub — three methods

Create a unified entry point with three clearly explained methods:

**A. Manual entry**
- Select pay period and employee.
- Enter payable days, leave totals, overtime quantity, and authorized adjustments.
- Show units, validation hints, reason fields, save-draft, and review state.

**B. File import**
- Choose a file through Android's document picker.
- File details and supported-format feedback.
- Sheet/header selection if relevant.
- Column mapping.
- Preview rows.
- Summary of accepted, rejected, duplicate, and warning rows.
- Row-level error detail and correction guidance.
- Import confirmation and completed import summary.
- Previous import batches and their status.

Do not make a successful file selection look like a successful import. The interface must show the validation and commit stages separately.

**C. Built-in attendance input (payroll-only)**
- Pay-period employee list or monthly entry sheet.
- Payable/present days, paid leave, unpaid leave, and overtime totals where applicable.
- Clear distinction between entered values and derived totals.
- Validation for totals outside the allowed period or policy range.
- Save, submit, and correction states.

Do not create shift rosters, time clocks, GPS attendance, biometric setup, or full workforce scheduling screens.

### 7.6 Payroll processing

- Payroll period list.
- Create payroll run.
- Input completeness and validation summary.
- Calculation progress state.
- Payroll preview with gross earnings, deductions, and net payable.
- Employee-level payroll result list.
- Individual employee calculation breakdown.
- Variance and exception review.
- Reviewer/approver screen.
- Approval/rejection confirmation.
- Finalization/locking confirmation.
- Finalized payroll summary.
- Correction/adjustment workflow.

The interface must make it obvious whether a run is a draft, preview, awaiting review, approved, finalized, locked, or corrected. Never make a preview resemble a final payslip without a clear status label.

### 7.7 Payslips

- Employee payslip list by period.
- Payslip detail.
- Earnings and deductions breakdown.
- Net-pay emphasis.
- Calculation explanation or traceability entry points where appropriate.
- Secure download/share flow.
- No-payslip, unavailable, and failed-download states.

Make financial values easy to scan. Keep the payslip professional, printable, and readable when exported to PDF. Do not expose another employee's payslip through navigation, previews, or shared links.

### 7.8 Reports and audit

- Monthly payroll summary.
- Department/cost-centre payroll summary where applicable.
- Earnings and deductions report.
- Employee salary history report.
- Payroll variance report.
- Audit/activity timeline for authorized roles.
- Export options with clear sensitivity warnings and confirmation.

Use charts only where they provide a meaningful comparison or trend. Pair charts with accessible labels and tabular alternatives. Avoid dashboard decoration.

### 7.9 Settings and system states

- Payroll configuration summary.
- Salary component/rule configuration entry points.
- Role/permission summary for authorized administrators.
- Currency, date, and locale preferences where supported.
- Offline/sync status.
- Notification preferences if included.
- Help/about and version information.

Do not expose dangerous configuration actions to ordinary employees.

## 8. Critical interaction flows

Document step-by-step flows, including screen transitions, user feedback, validation, error recovery, and permission checks for:

1. Add a payroll employee record.
2. Create or revise a salary structure with an effective date.
3. Enter payroll inputs manually.
4. Import a CSV/XLSX file, map columns, validate rows, resolve errors, and commit an import batch.
5. Enter the limited built-in attendance/payable-day inputs.
6. Create a payroll run for a period.
7. Validate inputs and resolve blocking exceptions.
8. Preview salary calculations and inspect an employee's breakdown.
9. Submit a payroll run for review.
10. Approve or reject a payroll run with appropriate confirmation.
11. Finalize and lock a payroll period.
12. Generate and view a payslip.
13. Employee views their own payslip.
14. Report or correct a payroll discrepancy if that capability is included.
15. Handle a stale/offline record or a payroll period locked elsewhere.

For each flow, show the normal path, key error paths, cancellation behavior, and what happens if the user loses connectivity.

## 9. Smoothness and motion design — first-class requirement

The product must feel smooth in actual use, not merely look animated in a mockup.

Define a motion system with:

- Duration ranges and easing curves for small, medium, and large transitions.
- Navigation and detail transitions.
- Sheet/dialog entry and exit.
- Button press and loading feedback.
- Validation and inline error reveal.
- List insertion/removal where helpful.
- Progress feedback for import and payroll calculation.
- Subtle chart transitions.
- Shared-element or container-transform transitions only when they improve spatial continuity.
- Reduced-motion alternatives.

Prefer subtle, purposeful motion. Do not animate large amounts, every list row, or decorative elements unnecessarily. Do not delay an important action with an animation. Avoid motion that can misrepresent a changing salary value or status.

Specify loading patterns:

- Skeletons for known layouts.
- Inline progress for local operations.
- Determinate progress for measurable imports/calculations.
- Indeterminate progress only when total work cannot be known.
- Clear retry/cancel behavior.

Specify performance-sensitive interaction expectations:

- Scrolling remains responsive with large employee and payslip lists.
- Search and filtering do not visibly freeze the UI.
- Forms preserve entered values through expected lifecycle changes.
- Navigation does not repeatedly reload unchanged data without reason.
- Large import files show progress and recoverable errors.
- Offline status changes do not cause layout jumps or obscure primary actions.

Recommend measurable UI performance goals, but do not claim they are achieved without profiling. Include Android Macrobenchmark, Baseline Profile, and Compose performance verification in the design QA plan where appropriate.

## 10. Data visualization and financial number design

Financial data requires exceptional clarity.

Specify:

- Currency formatting (initially INR unless configuration states otherwise).
- Grouping separators and decimal precision.
- Negative values and deductions.
- Zero, missing, and unavailable values.
- Large totals and compact summaries.
- Date and pay-period formatting.
- Percentage and quantity formatting.
- Alignment of numerical columns.
- Labels for gross, deductions, and net payable.

Never rely on green/red alone to communicate financial status. Use labels, icons, and supporting text.

Use charts only for actual payroll questions, such as changes over pay periods or department-level cost composition. Always provide an accessible text/table alternative. Avoid misleading scales and unsupported comparisons.

## 11. Design system and component library

Define a reusable component library for Jetpack Compose. For every component specify purpose, anatomy, variants, states, sizing, spacing, accessibility semantics, and usage rules.

Include at least:

- App bars and navigation components.
- Page headers and section headers.
- Primary, secondary, tonal, text, icon, and destructive buttons.
- Text fields and numeric/money inputs.
- Date/pay-period selectors.
- Search, filters, and sort controls.
- Employee rows and employee identity blocks.
- Salary component rows.
- Financial summary sections.
- Status labels/chips with text and icon.
- Approval and warning banners.
- Validation summaries.
- Import file cards and row-validation tables/lists.
- Bottom sheets and dialogs.
- Confirmation and reason-entry dialogs.
- Empty, error, offline, and permission-denied states.
- Payslip preview and export controls.
- Chart containers and accessible data summaries.
- Loading skeletons and progress components.

Do not create a new component variant without a documented reason. Avoid unnecessary component duplication.

## 12. Copywriting and content design

Use plain, professional, respectful English. Prefer action labels that describe the result: “Review payroll”, “Validate 12 rows”, “Save draft”, “Approve payroll”, “Download payslip”.

Avoid unclear labels such as “Process”, “Do it”, or “Submit” when a more specific action is possible.

For money-related errors, explain:

- What failed.
- Which record or field is affected.
- Whether the user's data was saved.
- What the user can do next.

Never blame the user. Never imply that a payroll action succeeded before the system confirms it. Clearly distinguish “saved on this device”, “sync pending”, “submitted for review”, “approved”, and “finalized”.

Use realistic but fictional sample employee names and amounts. Mark sample/demo data clearly. Do not include real personal information.

## 13. Accessibility and localization

Specify:

- Minimum practical touch target sizes.
- Text and non-text contrast.
- Dynamic font scaling without clipped salary amounts or buttons.
- TalkBack labels and semantic ordering.
- Keyboard and switch-access behavior where relevant.
- Visible focus states.
- Color-independent status communication.
- Reduced-motion behavior.
- Error identification that does not depend on color alone.
- Locale-aware date, number, and INR formatting.
- Gujarati and other-language expansion considerations even if English is the initial language.

Do not hard-code text into images. Keep labels translatable.

## 14. Privacy and security UX

The design must reinforce, not replace, the security architecture.

Specify the UX for:

- Role-restricted screens and fields.
- Re-authentication before sensitive actions.
- Confirmation before salary changes, exports, approvals, or finalization.
- Safe masking of sensitive values where appropriate.
- Employee-only payslip access.
- Secure file sharing and download warnings.
- Session expiry and device revocation.
- Offline/stale data warnings.
- Audit history visibility.
- No-results and access-denied states that do not reveal protected information.

Do not show sensitive salary values in unnecessary push-notification previews. Do not treat hiding a button as authorization; server/data-layer enforcement must exist.

## 15. Required Design.md output structure

The final `Design.md` produced from this prompt must contain:

1. Design vision and product boundary.
2. Design principles and visual personality.
3. Reference/research findings with citations and notes on what is inspiration versus adopted.
4. Brand/visual identity direction and palette rationale.
5. Light and dark theme color tokens with contrast checks.
6. Typography scale and numerical typography rules.
7. Spacing, shape, elevation, border, icon, and motion tokens.
8. Navigation map and role-specific information architecture.
9. Complete screen inventory with IDs and permission notes.
10. Screen-by-screen specifications.
11. Text wireframes or annotated layout descriptions for major screens.
12. Critical user-flow diagrams.
13. Manual, import, and built-in payroll-input UX specifications.
14. Payroll calculation, review, approval, and finalization UX.
15. Payslip and report specifications.
16. Component library with Compose implementation guidance.
17. Interaction, animation, loading, and feedback specifications.
18. Empty, error, offline, stale, sync, and permission-denied states.
19. Accessibility and localization requirements.
20. Privacy and security UX requirements.
21. Responsive behavior for phone and tablet sizes.
22. Design QA checklist and acceptance criteria.
23. Open design decisions and assumptions.

Use Mermaid or concise text diagrams for navigation and user flows where useful. For each major screen, include a layout hierarchy, data fields, actions, component choices, states, and accessibility notes. Do not provide only a collection of generic screen names.

## 16. Research quality rules

Before finalizing the design:

- Research current Android Material 3 and Compose design guidance.
- Review Android accessibility and adaptive-layout guidance.
- Review Android animation and performance guidance.
- Study current payroll/financial app patterns for information hierarchy, without copying their branding or layouts.
- Compare relevant hospital payroll and payroll-mobile products to identify common patterns and avoid unsupported uniqueness claims.
- Prefer official Android/Google guidance and primary product documentation.
- Record source title, publisher, URL, publication/update date where available, and access date.
- Separate research findings from design opinions and recommendations.
- Do not fabricate studies, design statistics, competitor features, or citations.

## 17. Design acceptance criteria

The design is acceptable only when:

- Every screen belongs to the Hospital Employee Payroll Management System boundary.
- The Android app supports the required payroll user journeys without depending on a web UI.
- All three input methods are clear and converge on understandable validation/review states.
- Users can distinguish draft, preview, pending review, approved, finalized, locked, and corrected payroll states.
- Salary figures are readable, aligned, correctly formatted, and explainable.
- The experience has a recognizable visual identity rather than a generic template appearance.
- The interface is smooth by design and has a measurable performance-verification plan.
- Motion is purposeful, restrained, accessible, and never blocks essential actions.
- Light/dark themes and different Android screen sizes are supported.
- Accessibility, localization, privacy, and error recovery are designed from the beginning.
- No patient, clinical, full HRMS, rostering, or unrelated hospital modules appear.

**Final instruction:** Produce a complete, implementation-ready `Design.md` for the Android application. Do not generate application source code yet. Do not redefine the backend or domain architecture here; align with the separate `Architecture.md` and record any inconsistency as an open decision rather than silently changing it.
