package com.hospitalpayroll.paystrip.domain.policy

import com.hospitalpayroll.paystrip.domain.model.Permission
import com.hospitalpayroll.paystrip.domain.model.UserRole

/**
 * Least-privilege RBAC matrix enforced at the domain/repository boundary.
 * UI hiding is secondary; every action checks this policy independently.
 */
object RolePermissionPolicy {

    private val rolePermissions: Map<UserRole, Set<Permission>> = mapOf(
        UserRole.EMPLOYEE to setOf(
            Permission.VIEW_OWN_PAYSLIP
        ),
        UserRole.OPERATOR to setOf(
            Permission.VIEW_EMPLOYEE_PAYROLL,
            Permission.EDIT_EMPLOYEE_PAYROLL,
            Permission.EDIT_SALARY_STRUCTURES,
            Permission.ENTER_MANUAL_INPUTS,
            Permission.IMPORT_FILES,
            Permission.EDIT_ATTENDANCE_INPUTS,
            Permission.CALCULATE_PAYROLL,
            Permission.REVIEW_EXCEPTIONS,
            Permission.VIEW_REPORTS,
            Permission.EXPORT_RECORDS,
            Permission.MANAGE_ARREARS,
            Permission.ANSWER_PAY_QUESTIONS
        ),
        UserRole.APPROVER to setOf(
            Permission.VIEW_EMPLOYEE_PAYROLL,
            Permission.REVIEW_EXCEPTIONS,
            Permission.APPROVE_PAYROLL,
            Permission.FINALIZE_LOCK_PAYROLL,
            Permission.ISSUE_PAYSLIPS,
            Permission.VIEW_REPORTS,
            Permission.EXPORT_RECORDS
        ),
        UserRole.ADMIN to setOf(
            Permission.VIEW_EMPLOYEE_PAYROLL,
            Permission.VIEW_REPORTS,
            Permission.VIEW_AUDIT_LOG,
            Permission.MANAGE_USERS_ROLES,
            Permission.MANAGE_PAYROLL_SETTINGS,
            Permission.EXPORT_RECORDS
        )
    )

    fun hasPermission(role: UserRole, permission: Permission): Boolean =
        rolePermissions[role]?.contains(permission) == true

    fun permissionsFor(role: UserRole): Set<Permission> =
        rolePermissions[role].orEmpty()

    fun requirePermission(role: UserRole, permission: Permission, actionName: String) {
        if (!hasPermission(role, permission)) {
            throw SecurityException("Role ${role.label} cannot perform '$actionName'.")
        }
    }
}
