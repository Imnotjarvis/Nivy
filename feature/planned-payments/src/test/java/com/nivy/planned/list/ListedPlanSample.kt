package com.nivy.planned.list

import com.nivy.data.model.PlannedPaymentRule
import com.nivy.domain.usecase.planned.PlanDates
import java.time.Instant

/** [rule] in the list, due [next] on its first date unless given, with nothing overdue unless given. */
internal fun listed(
    rule: PlannedPaymentRule,
    next: Instant? = rule.startDate,
    overdueSince: Instant? = null,
) = ListedPlan(rule, PlanDates(next = next, overdueSince = overdueSince))
