package com.example.sidequest.feature.paywall

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.sidequest.R
import com.example.sidequest.core.ExternalLinks
import com.example.sidequest.data.billing.GenerationQuota
import com.example.sidequest.data.billing.PurchaseState
import com.example.sidequest.data.billing.StoreState
import com.example.sidequest.data.billing.SubscriptionPlan

@Composable
fun PaywallScreen(
    premium: Boolean,
    storeState: StoreState,
    purchaseState: PurchaseState,
    onSubscribe: (SubscriptionPlan) -> Unit,
    onRestore: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
        Text(
            text = stringResource(R.string.premium_title),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Black,
            color = MaterialTheme.colorScheme.primary,
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Benefit(
                stringResource(
                    R.string.premium_benefit_adventures,
                    GenerationQuota.PREMIUM_DAILY_LIMIT,
                    GenerationQuota.FREE_LIMIT,
                ),
            )
            Benefit(stringResource(R.string.premium_benefit_everything))
            Benefit(stringResource(R.string.premium_benefit_support))
        }

        if (premium) {
            StatusText(stringResource(R.string.premium_active), MaterialTheme.colorScheme.secondary)
            OutlinedButton(
                onClick = { ExternalLinks.open(context, ExternalLinks.manageSubscription) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.premium_manage)) }
        } else {
            when (storeState) {
                StoreState.Connecting -> Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.premium_loading))
                }
                StoreState.Unavailable -> {
                    StatusText(stringResource(R.string.premium_unavailable), MaterialTheme.colorScheme.error)
                    OutlinedButton(
                        onClick = onRestore,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.retry_loading)) }
                }
                is StoreState.Ready -> PlanPicker(storeState.plans, purchaseState, onSubscribe)
            }
            when (purchaseState) {
                PurchaseState.PENDING -> StatusText(stringResource(R.string.premium_pending), MaterialTheme.colorScheme.secondary)
                PurchaseState.FAILED -> StatusText(stringResource(R.string.premium_failed), MaterialTheme.colorScheme.error)
                PurchaseState.ALREADY_OWNED -> StatusText(stringResource(R.string.premium_already_owned), MaterialTheme.colorScheme.secondary)
                else -> Unit
            }
            TextButton(onClick = onRestore, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.premium_restore))
            }
        }

        Text(
            text = stringResource(R.string.premium_legal),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { ExternalLinks.open(context, ExternalLinks.TERMS_OF_USE) }) {
                Text(stringResource(R.string.terms_of_use))
            }
            TextButton(onClick = { ExternalLinks.open(context, ExternalLinks.PRIVACY_POLICY) }) {
                Text(stringResource(R.string.privacy_policy))
            }
        }
    }
}

@Composable
private fun PlanPicker(
    plans: List<SubscriptionPlan>,
    purchaseState: PurchaseState,
    onSubscribe: (SubscriptionPlan) -> Unit,
) {
    var selectedId by rememberSaveable { mutableStateOf(plans.last().basePlanId) }
    val selected = plans.firstOrNull { it.basePlanId == selectedId } ?: plans.last()
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        plans.forEach { plan ->
            val isSelected = plan == selected
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = isSelected, onClick = { selectedId = plan.basePlanId }, role = Role.RadioButton),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(
                    if (isSelected) 2.dp else 1.dp,
                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = isSelected, onClick = null)
                    Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.premium_price_per_period, plan.formattedPrice, periodText(plan.billingPeriod)),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        plan.freeTrialPeriod?.let { trial ->
                            Text(
                                text = stringResource(R.string.premium_free_trial, periodText(trial)),
                                color = MaterialTheme.colorScheme.secondary,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
    }
    Button(
        onClick = { onSubscribe(selected) },
        enabled = purchaseState != PurchaseState.LAUNCHING && purchaseState != PurchaseState.PENDING,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
    ) {
        Text(stringResource(if (selected.freeTrialPeriod != null) R.string.premium_start_trial else R.string.premium_subscribe))
    }
}

/** Formats an ISO-8601 period such as P1M, P1Y, P1W, or P7D. */
@Composable
private fun periodText(isoPeriod: String): String {
    val match = Regex("^P(\\d+)([DWMY])$").matchEntire(isoPeriod) ?: return isoPeriod
    val count = match.groupValues[1].toInt()
    val unit = match.groupValues[2]
    // "4.99 / month" reads better than "4.99 / 1 month"; plurals always carry the number.
    if (count == 1 && unit != "D") {
        return stringResource(
            when (unit) {
                "W" -> R.string.period_one_week
                "M" -> R.string.period_one_month
                else -> R.string.period_one_year
            },
        )
    }
    val plural = when (unit) {
        "D" -> R.plurals.period_days
        "W" -> R.plurals.period_weeks
        "M" -> R.plurals.period_months
        else -> R.plurals.period_years
    }
    return pluralStringResource(plural, count, count)
}

@Composable
private fun Benefit(text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("✦", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun StatusText(text: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        text = text,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = color,
        style = MaterialTheme.typography.bodyMedium,
    )
}
