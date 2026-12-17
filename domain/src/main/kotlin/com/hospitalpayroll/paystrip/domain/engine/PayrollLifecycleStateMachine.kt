package com.hospitalpayroll.paystrip.domain.engine

import com.hospitalpayroll.paystrip.domain.model.ComplianceRuleSet
import com.hospitalpayroll.paystrip.domain.model.PayrollRunCalculationSummary
import com.hospitalpayroll.paystrip.domain.model.PayrollRunRecord
import com.hospitalpayroll.paystrip.domain.model.PayrollRunState
import com.hospitalpayroll.paystrip.domain.model.Permission
import com.hospitalpayroll.paystrip.domain.model.UserAccount
import com.hospitalpayroll.paystrip.domain.policy.RolePermissionPolicy
import java.time.LocalDateTime

sealed interface TransitionOutcome {
    data class Success(val updatedRun: PayrollRunRecord, val auditMessage: String) : TransitionOutcome
    data class Rejected(val reason: String) : TransitionOutcome
}

/**
 * Formal payroll run lifecycle state machine enforcing preconditions,
 * online requirement for approvals/finalization, separation of duties,
 * and period-level locking.
 */
object PayrollLifecycleStateMachine {

    fun submitForApproval(
        run: PayrollRunRecord,
        summary: PayrollRunCalculationSummary,
        actor: UserAccount
    ): TransitionOutcome {
        if (!RolePermissionPolicy.hasPermission(actor.role, Permission.CALCULATE_PAYROLL)) {
            return TransitionOutcome.Rejected("Your role cannot submit a payroll run for review.")
        }
        if (run.state == PayrollRunState.FINALIZED_LOCKED) {
            return TransitionOutcome.Rejected("This period is locked and cannot be modified.")
        }
        if (run.state !in setOf(
                PayrollRunState.DRAFT,
                PayrollRunState.CALCULATED,
                PayrollRunState.RETURNED_FOR_CORRECTION
            )
        ) {
            return TransitionOutcome.Rejected("Run is already ${run.state.displayName.lowercase()}.")
        }
        if (summary.includedCount <= 0) {
            return TransitionOutcome.Rejected("At least one ready employee is required before submitting.")
        }
        return TransitionOutcome.Success(
            updatedRun = run.copy(state = PayrollRunState.REVIEW_REQUIRED, returnReason = null),
            auditMessage = "Submitted ${summary.period.label} calculation (${summary.includedCount} staff) for approval"
        )
    }

    fun approveRun(
        run: PayrollRunRecord,
        summary: PayrollRunCalculationSummary,
        actor: UserAccount,
        rules: ComplianceRuleSet,
        isOnline: Boolean
    ): TransitionOutcome {
        if (!RolePermissionPolicy.hasPermission(actor.role, Permission.APPROVE_PAYROLL)) {
            return TransitionOutcome.Rejected("Only an authorized approver can approve payroll.")
        }
        if (!isOnline) {
            return TransitionOutcome.Rejected("Approval needs an active connection to verify authoritative state.")
        }
        if (run.state == PayrollRunState.FINALIZED_LOCKED) {
            return TransitionOutcome.Rejected("This run is already locked.")
        }
        if (run.state != PayrollRunState.REVIEW_REQUIRED && run.state != PayrollRunState.DRAFT) {
            return TransitionOutcome.Rejected("Only runs awaiting review can be approved.")
        }
        if (!rules.preparerMayApprove && actor.userId == run.preparedById) {
            return TransitionOutcome.Rejected("Separation of duties: the preparer (${run.preparedByName}) cannot approve this run.")
        }
        if (summary.includedCount <= 0) {
            return TransitionOutcome.Rejected("Cannot approve a run with zero ready employees.")
        }
        val auditRef = "PS-${summary.period.periodId.replace("-", "").takeLast(4)}-APR"
        return TransitionOutcome.Success(
            updatedRun = run.copy(
                state = PayrollRunState.APPROVED,
                approvedById = actor.userId,
                approvedByName = actor.fullName,
                auditRef = auditRef,
                returnReason = null
            ),
            auditMessage = "Approved ${summary.period.label} payroll (${summary.includedCount} included)"
        )
    }

    fun sendBackForCorrection(
        run: PayrollRunRecord,
        actor: UserAccount,
        reason: String,
        isOnline: Boolean
    ): TransitionOutcome {
        if (!RolePermissionPolicy.hasPermission(actor.role, Permission.APPROVE_PAYROLL)) {
            return TransitionOutcome.Rejected("Only an authorized approver can return a payroll run.")
        }
        if (!isOnline) {
            return TransitionOutcome.Rejected("Returning a run requires an active connection.")
        }
        if (run.state == PayrollRunState.FINALIZED_LOCKED) {
            return TransitionOutcome.Rejected("A locked run cannot be sent back.")
        }
        if (reason.trim().isEmpty()) {
            return TransitionOutcome.Rejected("Write what must be fixed.")
        }
        return TransitionOutcome.Success(
            updatedRun = run.copy(
                state = PayrollRunState.RETURNED_FOR_CORRECTION,
                returnReason = reason.trim()
            ),
            auditMessage = "Sent back payroll run: ${reason.trim()}"
        )
    }

    fun finalizeAndLock(
        run: PayrollRunRecord,
        summary: PayrollRunCalculationSummary,
        actor: UserAccount,
        confirmedTotals: Boolean,
        isOnline: Boolean,
        now: LocalDateTime = LocalDateTime.now()
    ): TransitionOutcome {
        if (!RolePermissionPolicy.hasPermission(actor.role, Permission.FINALIZE_LOCK_PAYROLL)) {
            return TransitionOutcome.Rejected("Your role cannot finalize and lock payroll.")
        }
        if (!isOnline) {
            return TransitionOutcome.Rejected("Finalizing payroll requires an active connection.")
        }
        if (run.state == PayrollRunState.FINALIZED_LOCKED) {
            return TransitionOutcome.Rejected("This period is already locked.")
        }
        if (run.state != PayrollRunState.APPROVED) {
            return TransitionOutcome.Rejected("Payroll must be approved before it can be finalized and locked.")
        }
        if (!confirmedTotals) {
            return TransitionOutcome.Rejected("Confirm the totals and exclusions before locking.")
        }
        val lockRef = "PS-${summary.period.periodId.replace("-", "").takeLast(4)}-FIN-01"
        return TransitionOutcome.Success(
            updatedRun = run.copy(
                state = PayrollRunState.FINALIZED_LOCKED,
                finalizedByName = actor.fullName,
                finalizedAt = now,
                auditRef = lockRef
            ),
            auditMessage = "Finalized and locked ${summary.period.label} payroll ($lockRef)"
        )
    }

    fun ensureEditable(run: PayrollRunRecord): String? =
        if (run.state == PayrollRunState.FINALIZED_LOCKED) {
            "This payroll period is finalized and locked. Later changes require an adjustment in a future run."
        } else {
            null
        }
}
