package com.hospitalpayroll.paystrip.domain.engine

import com.hospitalpayroll.paystrip.domain.model.*
import com.hospitalpayroll.paystrip.domain.policy.RolePermissionPolicy
import java.time.LocalDateTime

sealed interface TransitionOutcome {
    data class Success(val updatedRun: PayrollRunRecord, val auditMessage: String) : TransitionOutcome
    data class Rejected(val reason: String) : TransitionOutcome
}

/**
 * Streamlined payroll run lifecycle state machine enforcing preconditions,
 * online requirement for finalization, readiness checks, and period-level locking.
 */
object PayrollLifecycleStateMachine {

    fun markCalculated(
        run: PayrollRunRecord,
        summary: PayrollRunCalculationSummary,
        actor: UserAccount
    ): TransitionOutcome {
        if (!RolePermissionPolicy.hasPermission(actor, Permission.CALCULATE_PAYROLL)) {
            return TransitionOutcome.Rejected("Your role cannot calculate payroll.")
        }
        if (run.state == PayrollRunState.FINALIZED_LOCKED) {
            return TransitionOutcome.Rejected("This period is locked and cannot be modified.")
        }
        if (summary.includedCount <= 0) {
            return TransitionOutcome.Rejected("At least one ready employee is required.")
        }
        return TransitionOutcome.Success(
            updatedRun = run.copy(
                state = PayrollRunState.CALCULATED,
                returnReason = null,
                contributorIds = run.contributorIds + actor.userId
            ),
            auditMessage = "Calculated ${summary.period.label} payroll (${summary.includedCount} ready staff)"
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
        if (!RolePermissionPolicy.hasPermission(actor, Permission.FINALIZE_LOCK_PAYROLL)) {
            return TransitionOutcome.Rejected("Your role cannot finalize and lock payroll.")
        }
        if (!isOnline) {
            return TransitionOutcome.Rejected("Finalizing payroll requires an active connection.")
        }
        if (run.state == PayrollRunState.FINALIZED_LOCKED) {
            return TransitionOutcome.Rejected("This period is already locked.")
        }
        if (summary.includedCount <= 0) {
            return TransitionOutcome.Rejected("At least one ready employee is required before finalizing.")
        }
        if (!confirmedTotals) {
            return TransitionOutcome.Rejected("Confirm the totals and biometric/PIN verification before locking.")
        }
        val lockRef = "PS-${summary.period.periodId.replace("-", "").takeLast(4)}-FIN-01"
        return TransitionOutcome.Success(
            updatedRun = run.copy(
                state = PayrollRunState.FINALIZED_LOCKED,
                approvedById = actor.userId,
                approvedByName = actor.fullName,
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
