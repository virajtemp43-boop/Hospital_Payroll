# The Pay Strip — Phase 2 Implementation & Verification Report

**Package:** `com.hospitalpayroll.paystrip`  
**Organization:** CityCare General Hospital  
**Build & Version:** `versionName = "2.0"` (`BuildConfig.VERSION_NAME`), `versionCode = 2`  
**Report Date:** December 19, 2026

---

## 1. Executive Summary

Phase 2 upgrades **The Pay Strip** across 17 new and redesigned Page 2 views while keeping all Page 1 design tokens (`#EAF5F3` pale teal canvas, `#0B6E69` teal action primary, `#0A5C5A` deep teal header, `HospitalWayStripe`, `CrossSectionHeader`, `ClipboardChartCard`, `TactileButton`, `HospitalTag`, Dark Theme, English/Gujarati localization, and Reduced Motion support) and verified baseline payroll totals intact:

- **December 2026 (Draft):** `₹13,23,000`
- **November 2026 (Paid / Locked):** `₹15,58,350`
- **October 2026 Payslips & Attendance History:** Backfilled non-destructively into MongoDB Realm Schema v2 (`PayStripRealmDb.kt`).

---

## 2. Summary of Phase 2 Deliverables

### A. Employee Experience (`My Pay`, `Calendar`, `Payslip Archive`, `Recognition`)
- **`MyPayHomeScreen`** (`EmployeePhase2Screens.kt`): Period selector (`December 2026 Draft`, `November 2026`, `October 2026`), hero take-home clipboard card, `Overview / Breakdown / History` tabs, 2×2 period metric tiles (`Payable days`, `Overtime`, `Paid / Unpaid leave`, `Total deductions`), quick navigation tools, pay query composer modal + status list, and active notices.
- **`AttendanceCalendarScreen`** (`EmployeePhase2Screens.kt`): Interactive Mon–Sun calendar grid showing `✓ Present`, `✕ Absent`, `½ Half day`, `PL Paid leave`, `UL Unpaid leave`, `WO Weekly off`, `PH Public holiday`, and `? Not recorded`. Days with missing records (`Dec 3`, `Dec 4`, `Dec 16–31`) stay `NOT_RECORDED` (`?`) and are never coerced to `ABSENT`. Includes selected-day inspector, `Request attendance correction` workflow, employee request tracker, and Operator/Admin correction review actions (`reviewAttendanceCorrection`).
- **`PayslipHistoryScreen`** (`EmployeePhase2Screens.kt`): Yearly filter (`2026` / `2025`), YTD gross and YTD net totals, finalized payslip list, and direct `PDF` share/export action.
- **`RecognitionScreen`** (`EmployeePhase2Screens.kt`): Non-monetary peer/supervisor appreciation feed (`Hospital wall` / `My awards`), explicit policy notice keeping appreciation separate from salary/leave/overtime/ranking (`recognitionRankingsEnabled = false`), Admin/authorized nomination sheet, and employee `Report concern` (`disputeRecognition`) flow.

### B. Approver Review & Separation of Duties
- **`ApprovePayrollScreen`** (`ApproverAndFinalizationScreens.kt`): Lists all **48+ employees** in the run with period switcher, `All / To review / Reviewed / Pending / Blocked` tabs, live search by name/ID/department, department filter chips, sorting (`Flagged first`, `Name A-Z`, `Net ↓`), reviewed counter, per-run Separation of Duties (`contributorIds` + `preparedById`) check, `Send back` with required reason, and biometric/password-gated `Approve run`.
- **`ApproverEmployeeDetailScreen`** (`ApproverAndFinalizationScreens.kt`): Read-only breakdown, November vs December net comparison (`Δ`), attendance summary, approval/audit flags, custom flag editor (`flagEmployeeInRun`), and `Mark reviewed` toggle (`markEmployeeReviewed`).

### C. Employee Lifecycle & Sensitive Data Controls
- **`EmployeesDirectoryScreen`** & **`EmployeeRecordScreen`** (`EmployeeAndRecordsScreens.kt`):
  - `Active / Archived` filter in Directory; archived staff remain viewable without re-entering future payroll calculations.
  - 4-tab `Employee File` (`Overview`, `Payroll`, `Attendance`, `Lifecycle`).
  - Temporary 30-second password/biometric-gated reveal (`Reveal IDs`) for masked Bank & PAN numbers that auto-hides after 30s.
  - Audit-logged edits requiring a written reason (`updateEmployeeProfileWithReason`).
  - `Archive / Deactivate employee` with reason, effective date, and password confirmation; `Reactivate employee`; and retention-blocked `Attempt permanent deletion` (`attemptDeleteEmployee`) that blocks deletion whenever payslips, payroll inputs, attendance days, salary revisions, or audit references exist.

### D. Multi-Role Admin Governance
- **`AdminHomeScreen`** (`AdminAndReportsScreens.kt`): Admin KPI summary (`Active/Archived staff`, `Users & multi-role`, `Departments & designations`, `Open alerts`) and navigation hub.
- **`DepartmentsScreen`** (`Phase2AdminAndExportScreens.kt`): CRUD for `Departments` (immutable uppercase code once created, active-staff deactivation guard), `Designations`, and `Categories`.
- **`UsersAndRolesScreen`** (`AdminAndReportsScreens.kt`): Multi-role `Set<UserRole>` assignment (`Dev Trivedi (HSP-1027)` seeded as `OPERATOR + APPROVER`), domain-enforced self-role-edit block, Separation of Duties warning banner, expandable Role Permission Matrix, invite modal, and device session revoke/restore.
- **`NoticeComposerScreen`** (`Phase2AdminAndExportScreens.kt`): Audience, priority (`Normal`, `Important`, `Urgent`), expiry date, required acknowledgement toggle, and live preview card.

### E. Profile Photo Preview, Device Drawer & Role Context Switcher
- **`ProfileScreen`** (`LoginAndAccountScreens.kt`):
  - **Avatar Photo Flow:** Bottom sheet (`Choose from gallery` / `Remove photo, use hospital avatar`) -> gallery picker -> Bitmap decode/bounds check & preview sheet (`Use this photo` / `Choose another`) -> downscaled JPEG saved privately in `filesDir/avatars/` (`PayrollRepository.decodeAndSaveAvatar`).
  - **Long Registered Device Fix:** Multi-line clamped device card (`maxLines = 2`, ellipsis) + Device Detail bottom sheet showing full device description, Device ID copy-to-clipboard, and `Sign out this device` (`signOutSpecificDevice`).
  - **Multi-Role Switcher:** Displays assigned roles and allows switching `activeRole` (`switchActiveRole`) without bypassing domain permissions or Separation of Duties.

### F. Export Center, Print, Visual Reports & About Developer
- **`ExportCenterEngine.kt`**, **`ExportCenterScreen`**, **`ExportPreviewScreen`**, **`ExportHistoryScreen`**:
  - Supports **11 datasets** (`Employee directory`, `Payroll register`, `Attendance summary`, `Daily attendance detail`, `Department summary`, `Payslip bundle`, `Bank advice summary`, `Exceptions report`, `Import batch report`, `Salary revisions`, and permission-gated `Audit report`).
  - Supports filtering, sorting, archived inclusion, sensitive masking, attendance summary join by `employeeId` (isolating unmatched IDs without multiplying rows), column presets & custom fields, 5-row data preview with totals, formula-injection-safe CSV (`sanitizeSpreadsheetCell`), multi-sheet OpenXML `.xlsx` archive (`Data` + `Summary` sheets), multi-page landscape Android `PdfDocument` (`DRAFT` vs `FINAL` stamp), Android `PrintManager` print adapter, `FileProvider` sharing, and persisted `ExportJobRealm` log.
- **`ReportsScreen`** (`AdminAndReportsScreens.kt`): 4 native Jetpack Compose `Canvas` charts (`Trend` multi-series line, `Department` sorted bars, `Gross→Net` waterfall, `Attendance` stacked mix) paired with accessible tabular figures.
- **`CalculationAuditScreen`** & **`AboutDeveloperScreen`** (`Phase2AdminAndExportScreens.kt`): Displays calculation engine verification findings and the developer profile (**Viraj Garach**, **Atmiya University**, **B. Tech IT**, **Enrollment No. `240004022`**) with official university emblem (`R.drawable.atmiya_university_logo`) and non-endorsement attribution note.

---

## 3. Calculation Engine Audit Table

Findings verified in `PayrollCalculationEngine.kt` (`PayrollCalculationEngine.auditFindingsInventory()`) and covered by `PayrollCalculationAuditTest.kt` + `DomainTests.kt`:

| Area | Status | Defect / Check | Resolution & Verification |
| :--- | :--- | :--- | :--- |
| Zero recurring salary statutory guard | `Fixed` | Zero recurring salary with `0` gross could incur flat PF + PT deductions | Skip flat PF/PT when `grossBeforeDeductions <= 0` (`gross == 0 -> net = 0`) |
| Proration & unpaid leave double deduction | `Fixed` | Combining `prorateByPayableDays = true` with `unpaidLeaveDailyRate * days` double-charged absent days | Only subtract daily leave penalty when calculating on un-prorated monthly base (`prorateByPayableDays == false`) |
| Negative net floor | `Verified` | Excess deductions must not produce negative net payable | Floored at `₹0` with excess flagged in `approvalFlags` |
| Archive & future-join gating | `Verified` | Inactive or post-period employees must be blocked cleanly | Excluded archived records; future `joinedDate > period.endDate` marked `BLOCKED` |
| Rounding precision & Feb leap proration | `Verified` | Monthly `HALF_UP` rounding (`Nearest ₹1` & `Exact Paise`) and Feb 28/29 divisors | Tested directly in `PayrollCalculationAuditTest` |
| Multi-role Separation of Duties | `Verified` | Users holding `OPERATOR + APPROVER` must not approve runs they contributed to | `PayrollLifecycleStateMachine` checks `preparedById` and `contributorIds` |

---

## 4. Verification Results

Verified after final Phase 2 code edits:
- **Gradle JVM Unit Tests & Lint & APK:**
  - `.\gradlew.bat :domain:test :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --console=plain` -> **BUILD SUCCESSFUL** (exit code 0)
  - `:domain:test`: `DomainTests` (`7/7` passed, `0` failed, `0` skipped) + `PayrollCalculationAuditTest` (`8/8` passed, `0` failed, `0` skipped) = **15/15 domain tests passed**.
  - `:app:testDebugUnitTest`: `CsvAndSeedTest` (`1/1` passed) + `Phase2ExportAndDeviceTest` (`5/5` passed) + `SecurityAndBarcodeTest` (`3/3` passed) = **9/9 app unit tests passed**.
  - Debug APK assembled: `app/build/outputs/apk/debug/app-debug.apk` (`55,932,548` bytes).
  - Lint report generated: `app/build/reports/lint-results-debug.html`.
- **Android Emulator Runtime Smoke Test (`emulator-5554`):**
  - Installed `app-debug.apk` via `adb -s emulator-5554 install -r`, launched `com.hospitalpayroll.paystrip/.MainActivity` (`Displayed com.hospitalpayroll.paystrip/.MainActivity`), confirmed zero `FATAL` / `AndroidRuntime` crash logs, and visually verified live screenshots on `emulator-5554` for Sign In, Employees Directory + Add Employee, Meera Shah (`HSP-1014`) `My Pay`, `Attendance Calendar`, `My correction requests`, and `Account` badge.
  - Note: Android instrumentation UI suite (`connectedDebugAndroidTest`) and physical device gallery/PrintManager hardware dialogs were not run; profile gallery decoding and `.xlsx`/`.csv` generation were verified via JVM tests (`Phase2ExportAndDeviceTest`) and manual UI smoke navigation.
