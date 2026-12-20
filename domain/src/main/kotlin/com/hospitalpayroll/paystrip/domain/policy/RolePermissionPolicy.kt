package com.hospitalpayroll.paystrip.domain.policy

import com.hospitalpayroll.paystrip.domain.model.Permission
import com.hospitalpayroll.paystrip.domain.model.UserAccount
import com.hospitalpayroll.paystrip.domain.model.UserRole

/**
 * Least-privilege multi-role RBAC policy enforced at the domain/repository boundary.
 * UI role switching is strictly a view convenience and never bypasses permissions or SoD.
 */
object RolePermissionPolicy {

    val adminOnlyHrAndGovernance: Set<Permission> = setOf(
        Permission.EDIT_EMPLOYEE_PAYROLL,
        Permission.ARCHIVE_DELETE_EMPLOYEE,
        Permission.MANAGE_DEPARTMENTS,
        Permission.MANAGE_USERS_ROLES,
        Permission.MANAGE_PAYROLL_SETTINGS,
        Permission.MANAGE_NOTICES,
        Permission.MANAGE_RECOGNITION,
        Permission.VIEW_AUDIT_LOG
    )

    val defaultRolePermissions: Map<UserRole, Set<Permission>> = mapOf(
        UserRole.EMPLOYEE to setOf(
            Permission.VIEW_OWN_PAYSLIP
        ),
        UserRole.OPERATOR to setOf(
            Permission.VIEW_OWN_PAYSLIP,
            Permission.VIEW_EMPLOYEE_PAYROLL,
            Permission.EDIT_SALARY_STRUCTURES,
            Permission.ENTER_MANUAL_INPUTS,
            Permission.IMPORT_FILES,
            Permission.EDIT_ATTENDANCE_INPUTS,
            Permission.CALCULATE_PAYROLL,
            Permission.REVIEW_EXCEPTIONS,
            Permission.MANAGE_ARREARS,
            Permission.ANSWER_PAY_QUESTIONS,
            Permission.REVIEW_CORRECTION_REQUESTS
        ),
        UserRole.ADMIN to setOf(
            Permission.VIEW_OWN_PAYSLIP,
            Permission.CREATE_PAYROLL_RUN,
            Permission.VIEW_EMPLOYEE_DETAILS,
            Permission.VIEW_EMPLOYEE_PAYROLL,
            Permission.EDIT_EMPLOYEE_PAYROLL,
            Permission.EDIT_SALARY_STRUCTURES,
            Permission.ENTER_MANUAL_INPUTS,
            Permission.IMPORT_FILES,
            Permission.EDIT_ATTENDANCE_INPUTS,
            Permission.CALCULATE_PAYROLL,
            Permission.REVIEW_EXCEPTIONS,
            Permission.FINALIZE_LOCK_PAYROLL,
            Permission.ISSUE_PAYSLIPS,
            Permission.RECORD_PAYMENTS,
            Permission.VIEW_REPORTS,
            Permission.VIEW_AUDIT_LOG,
            Permission.MANAGE_USERS_ROLES,
            Permission.MANAGE_DEPARTMENTS,
            Permission.MANAGE_NOTICES,
            Permission.ARCHIVE_DELETE_EMPLOYEE,
            Permission.MANAGE_PAYROLL_SETTINGS,
            Permission.MANAGE_ARREARS,
            Permission.ANSWER_PAY_QUESTIONS,
            Permission.REVIEW_CORRECTION_REQUESTS,
            Permission.EXPORT_RECORDS,
            Permission.MANAGE_RECOGNITION
        )
    )

    @Volatile
    private var activeRolePermissions: Map<UserRole, Set<Permission>> = defaultRolePermissions

    fun mandatoryPermissionsFor(role: UserRole): Set<Permission> = when (role) {
        UserRole.EMPLOYEE -> setOf(Permission.VIEW_OWN_PAYSLIP)
        UserRole.ADMIN -> adminOnlyHrAndGovernance + Permission.VIEW_EMPLOYEE_DETAILS
        UserRole.OPERATOR -> emptySet()
    }

    fun isMandatoryPermission(role: UserRole, permission: Permission): Boolean =
        permission in mandatoryPermissionsFor(role)

    fun isRoleEligibleForPermission(role: UserRole, permission: Permission): Boolean = when (role) {
        UserRole.ADMIN -> true
        UserRole.OPERATOR -> permission !in adminOnlyHrAndGovernance
        UserRole.EMPLOYEE -> permission !in adminOnlyHrAndGovernance &&
            permission != Permission.EDIT_EMPLOYEE_PAYROLL &&
            permission != Permission.VIEW_EMPLOYEE_DETAILS
    }

    fun resolveWithGuardrails(overrides: Map<UserRole, Set<Permission>>): Map<UserRole, Set<Permission>> =
        UserRole.entries.associateWith { role ->
            val raw = overrides[role] ?: defaultRolePermissions[role].orEmpty()
            val cleaned = if (role == UserRole.OPERATOR) {
                raw - adminOnlyHrAndGovernance
            } else if (role == UserRole.EMPLOYEE) {
                raw - adminOnlyHrAndGovernance
            } else {
                raw
            }
            cleaned + mandatoryPermissionsFor(role)
        }

    fun setConfiguredPermissions(overrides: Map<UserRole, Set<Permission>>) {
        activeRolePermissions = resolveWithGuardrails(overrides)
    }

    fun resetToDefaults() {
        activeRolePermissions = defaultRolePermissions
    }

    fun currentPermissionMatrix(): Map<UserRole, Set<Permission>> = activeRolePermissions

    fun hasPermission(role: UserRole, permission: Permission): Boolean =
        activeRolePermissions[role]?.contains(permission) == true

    fun hasPermission(roles: Set<UserRole>, permission: Permission): Boolean =
        roles.any { hasPermission(it, permission) }

    fun hasPermission(account: UserAccount, permission: Permission): Boolean =
        hasPermission(account.effectiveRoles, permission)

    fun permissionsFor(role: UserRole): Set<Permission> =
        activeRolePermissions[role].orEmpty()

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

    fun roleDescriptionsFor(roles: Set<UserRole>): List<String> = buildList {
        if (roles.contains(UserRole.EMPLOYEE)) {
            add("See own payslips and attendance")
        }
        if (roles.contains(UserRole.OPERATOR)) {
            add("Edit inputs, sync attendance, and finalize payroll runs")
            add("Record salary payments and release payslips")
        }
        if (roles.contains(UserRole.ADMIN)) {
            add("Manage users, departments, category salary templates, and notices")
            add("Manage payroll settings, salary payments, and audit logs")
        }
    }
}
