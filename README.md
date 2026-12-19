# The Pay Strip — Hospital Employee Payroll Management System

**The Pay Strip** (`com.hospitalpayroll.paystrip`) is an offline-first Android application built with **Kotlin**, **Jetpack Compose**, **MongoDB Realm Kotlin**, and **Android Keystore cryptography** for **CityCare General Hospital** (48 seeded staff across 6 departments).

It handles monthly hospital payroll execution, attendance calendar verification, exception gating, multi-role separation of duties, approval/finalization locks, payslip PDFs, visual financial analytics, and multi-format exports—strictly scoped to hospital employee payroll administration.

---

## Core Highlights

- **Financial Precision (`:domain` module):** Pure Kotlin `BigDecimal` (`RoundingMode.HALF_UP`) calculation engine supporting `Nearest rupee` and `Exact paise`, Indian currency grouping (`₹13,23,000`), zero-gross statutory guards, proration checks, negative-net flooring, and automated audit tests.
- **Encrypted Offline NoSQL Storage (`MongoDB Realm 3.0.0`):** 21 collections stored locally in `pay_strip_mongodb.realm` sealed with a 64-byte AES-256-GCM key protected inside **Android Keystore** (`KeystoreCryptoHelper`), with non-destructive Schema v1 → v2 migration.
- **Real Authentication & App Lock:** Salted **PBKDF2-HMAC-SHA256** (`10,000` iterations) login and Staff ID self-activation (`HSP-1001`..`HSP-1048`), failed-attempt lockouts, session revocation, **BiometricPrompt** / device PIN confirmation (`AppLockConfirmSheet`), and 30-second masked Bank/PAN reveal.
- **Cross-Role Workflow & Notifications:**
  - **Employee (`My Pay / Calendar / Payslips / Account`):** View period breakdown & YTD payslips, generate PDFs, inspect `✓/✕/½/PL/UL/WO/PH/?` attendance marks, submit attendance corrections and pay queries, view non-monetary Recognition wall, and edit profile photo & contact identity.
  - **Operator (`Payroll / Employees / Reports / Account`):** Import CSV/XLSX spreadsheets with duplicate SHA-256 hash protection, enter manual/built-in inputs synced to daily calendar records, resolve blockers & employee attendance corrections, reply to pay queries, and submit drafts for approval.
  - **Approver (`Review / Exports / Reports / Account`):** Review all 48+ run employees with search/department/sort filters, inspect November vs December variance, flag items, approve pending arrears, and approve/finalize runs with Separation of Duties enforcement.
  - **Admin (`Home / Staff / Setup / Exports`):** Manage departments/designations/categories (with immutable codes), assign multi-role sets (`Set<UserRole>`) with permission matrix and SoD warnings, publish targeted priority/expiry/ack notices, and inspect audit logs.
- **Visual Reports & Export Center:** Interactive Compose `Canvas` charts (Multi-series trend area curve, grouped Gross vs Net columns, Department share ring & ranked bars, Bridge-connected Waterfall + Net-to-Gross gauge, and Attendance ring/capsule bar) plus 11 datasets exported cleanly to **formula-injection-safe CSV**, **multi-sheet OpenXML `.xlsx`**, **multi-page PDF**, and **Android System Print**.
- **Accessible Multilingual UI:** Bundled `AnekLatin`, `AnekGujarati`, and `JetBrainsMono` typography, Light & Dark hospital palettes, runtime English / ગુજરાતી (Gujarati) switching, tablet `NavigationRail`, and Reduced Motion support.

---

## Demo Credentials (Seeded Accounts)

Default password for all seeded accounts: **`Pass@1234`** (self-activation also works for any staff ID `HSP-1001`..`HSP-1048` under the **Activate Staff ID** tab).

| Role | Staff ID | Name | Code |
| :--- | :--- | :--- | :--- |
| **Operator** | `HSP-1001` | Asha Desai | `CC-HSP-1001` |
| **Approver** | `HSP-1004` | Kiran Mehta | `CC-HSP-1004` |
| **Multi-Role (`Operator + Approver`)** | `HSP-1027` | Dev Trivedi | `CC-HSP-1027` |
| **Admin** | `HSP-1016` | Priya Nair | `CC-HSP-1016` |
| **Employee** | `HSP-1014` | Meera Shah | `CC-HSP-1014` |

---

## Build, Test & Run

### Prerequisites
- Android Studio with **JDK 17** (`compileSdk = 35`, `minSdk = 26`)
- Android device (API 26+) or Emulator

### Gradle CLI (Windows PowerShell)
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"

# Run domain tests, Android unit tests, Debug APK build, and Lint
.\gradlew.bat :domain:test :app:testDebugUnitTest :app:assembleDebug :app:lintDebug --console=plain
```

Output APK: `app/build/outputs/apk/debug/app-debug.apk`

---

## Project Documentation

- [APP_WORKFLOW_GUIDE.md](APP_WORKFLOW_GUIDE.md) — End-to-end role workflows, credentials, and architecture guide
- [SCREEN_INVENTORY.md](SCREEN_INVENTORY.md) — Complete directory of all screens, routes, and permissions
- [PHASE_2_IMPLEMENTATION_REPORT.md](PHASE_2_IMPLEMENTATION_REPORT.md) — Calculation engine audit, Phase 2 deliverables, and verification summary

---

## Developer Attribution

- **Developer:** Viraj Garach
- **Institution:** Atmiya University
- **Programme:** B. Tech IT
- **Enrollment No.:** `240004022`

> Educational/project attribution only; this academic application is not an official institutional system of Atmiya University.
