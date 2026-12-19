package com.hospitalpayroll.paystrip.domain.policy

import com.hospitalpayroll.paystrip.domain.model.Permission
import com.hospitalpayroll.paystrip.domain.model.UserAccount
import com.hospitalpayroll.paystrip.domain.model.UserRole

/**
 * Least-privilege multi-role RBAC policy enforced at the domain/repository boundary.
 * UI role switching is strictly a view convenience and never bypasses permissions or SoD.
 */
object RolePermissionPolicy {

    private val rolePermissions: Map<UserRole, Set<Permission>> = mapOf(
        UserRole.EMPLOYEE to setOf(
            Permission.VIEW_OWN_PAYSLIP
        ),
        UserRole.OPERATOR to setOf(
            Permission.VIEW_OWN_PAYSLIP,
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
            Permission.ANSWER_PAY_QUESTIONS,
            Permission.REVIEW_CORRECTION_REQUESTS
        ),
        UserRole.APPROVER to setOf(
            Permission.VIEW_OWN_PAYSLIP,
            Permission.VIEW_EMPLOYEE_PAYROLL,
            Permission.REVIEW_EXCEPTIONS,
            Permission.APPROVE_PAYROLL,
            Permission.FINALIZE_LOCK_PAYROLL,
            Permission.ISSUE_PAYSLIPS,
            Permission.VIEW_REPORTS,
            Permission.EXPORT_RECORDS,
            Permission.VIEW_AUDIT_LOG
        ),
        UserRole.ADMIN to setOf(
            Permission.VIEW_OWN_PAYSLIP,
            Permission.VIEW_EMPLOYEE_PAYROLL,
            Permission.EDIT_EMPLOYEE_PAYROLL,
            Permission.VIEW_REPORTS,
            Permission.VIEW_AUDIT_LOG,
            Permission.MANAGE_USERS_ROLES,
            Permission.MANAGE_DEPARTMENTS,
            Permission.MANAGE_NOTICES,
            Permission.ARCHIVE_DELETE_EMPLOYEE,
            Permission.MANAGE_PAYROLL_SETTINGS,
            Permission.EXPORT_RECORDS,
            Permission.MANAGE_RECOGNITION
        )
    )

    fun hasPermission(role: UserRole, permission: Permission): Boolean =
        rolePermissions[role]?.contains(permission) == true

    fun hasPermission(roles: Set<UserRole>, permission: Permission): Boolean =
        roles.any { hasPermission(it, permission) }

    fun hasPermission(account: UserAccount, permission: Permission): Boolean =
        hasPermission(account.effectiveRoles, permission)

    fun permissionsFor(role: UserRole): Set<Permission> =
        rolePermissions[role].orEmpty()

    fun permissionsFor(roles: Set<UserRole>): Set<Permission> =
        roles.flatMap { permissionsFor(it) }.toSet()

    fun requirePermission(role: UserRole, permission: Permission, actionName: String) {
        if (!hasPermission(role, permission)) {
            throw SecurityException("Role ${role.label} cannot perform '$actionName'.")
        }
    }

    fun requirePermission(account: UserAccount, permission: Permission, actionName: String) {
        if (!hasPermission(account, permission)) {
            throw SecurityException("Assigned roles (${account.rolesSummary}) cannot perform '$actionName'.")
        }
    }

    fun validateRoleAssignment(
        actor: UserAccount,
        target: UserAccount,
        newRoles: Set<UserRole>
    ): String? {
        if (!hasPermission(actor, Permission.MANAGE_USERS_ROLES)) {
            return "Only an administrator can change user roles."
        }
        if (actor.userId == target.userId) {
            return "You cannot change your own roles. Ask another admin."
        }
        if (newRoles.isEmpty()) {
            return "Select at least one role for ${target.fullName}."
        }
        return null
    }

    fun hasOperatorApproverConflict(roles: Set<UserRole>): Boolean =
        roles.contains(UserRole.OPERATOR) && roles.contains(UserRole.APPROVER)

    fun roleDescriptionsFor(roles: Set<UserRole>): List<String> = buildList {
        if (roles.contains(UserRole.EMPLOYEE)) {
            add("See own payslips and attendance")
        }
        if (roles.contains(UserRole.OPERATOR)) {
            add("Edit inputs and employee records")
            add("Prepare payroll runs")
        }
        if (roles.contains(UserRole.APPROVER)) {
            add("Review every employee in a run")
            add("Approve runs prepared by someone else")
        }
        if (roles.contains(UserRole.ADMIN)) {
            add("Manage users, departments and notices")
            add("Archive employees")
            add("Read the audit log")
        }
    }
}
