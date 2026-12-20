package com.hospitalpayroll.paystrip.ui.navigation

import com.hospitalpayroll.paystrip.domain.model.UserRole

object Routes {
    const val LOGIN = "login"
    const val PAYROLL_RUN = "payroll_run"       // 1. Operator home
    const val ADD_INPUTS = "add_inputs?empId={empId}" // 2. Manual / Import
    const val PAYSLIP_DETAIL = "payslip/{id}"   // 4. Employee payslip
    const val PROFILE = "profile"               // 6. Account / Badge
    const val OFFLINE_ERRORS = "states"         // 7. Offline and errors
    const val ADMIN_HOME = "admin_home"         // 8. Admin home
    const val USERS_ROLES = "users"             // 9. Users and roles
    const val AUDIT_LOG = "audit"               // 10. Activity log
    const val PAYROLL_SETTINGS = "payroll_settings" // 11. Payroll settings
    const val EMPLOYEES = "employees"           // 12. Employees directory
    const val EMPLOYEE_RECORD = "employee/{id}" // 13. Employee record
    const val SALARY_STRUCTURE = "salary/{id}"  // 14. Salary structure
    const val FINALIZE_LOCK = "finalize"        // 15. Finalize and lock
    const val MY_PAYSLIPS = "my_payslips"       // 16. Employee home
    const val REPORTS = "reports"               // 17. Reports
    const val ADD_EMPLOYEE = "add_employee"     // 18. Add employee
    const val NEW_RUN = "new_run"               // 19. New payroll run
    const val NOTICES = "notices"               // 20. Notices
    const val PREVIEW = "preview"               // 21. Calculation preview
    const val EXCEPTIONS = "exceptions"         // 22. Exceptions
    const val APP_SETTINGS = "app_settings"     // 23. App settings
    const val ARREARS = "arrears"               // 24. Arrears
    const val PAYMENTS = "payments"             // 25. Payments
    const val PAY_QUESTIONS = "pay_questions"   // 26. Pay questions

    // Phase 2 Routes
    const val ATTENDANCE_CALENDAR = "attendance_calendar"
    const val PAYSLIP_ARCHIVE = "payslip_archive"
    const val RECOGNITION = "recognition"
    const val OPERATOR_PAYROLL_DETAIL = "payroll_detail/{id}"
    const val DEPARTMENTS = "departments"
    const val NOTICE_COMPOSER = "notice_composer"
    const val EXPORT_CENTER = "export_center"
    const val EXPORT_PREVIEW = "export_preview"
    const val EXPORT_HISTORY = "export_history"
    const val CALCULATION_AUDIT = "calculation_audit"
    const val ABOUT_DEVELOPER = "about_developer"

    fun payslip(id: String) = "payslip/$id"
    fun employeeRecord(id: String) = "employee/$id"
    fun salaryStructure(id: String) = "salary/$id"
    fun operatorPayrollDetail(id: String) = "payroll_detail/$id"
    fun addInputs(empId: String? = null) =
        if (empId.isNullOrBlank()) "add_inputs" else "add_inputs?empId=$empId"

    fun homeForRole(role: UserRole): String = when (role) {
        UserRole.EMPLOYEE -> MY_PAYSLIPS
        UserRole.OPERATOR -> PAYROLL_RUN
        UserRole.ADMIN -> ADMIN_HOME
    }
}
