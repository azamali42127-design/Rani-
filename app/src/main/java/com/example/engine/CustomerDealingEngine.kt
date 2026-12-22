package com.example.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * Editable rule template for Azam sir to fill in.
 * Rani will ONLY promise terms explicitly filled in here; anything else escalates to sir.
 */
data class DealRulesConfig(
    val appPitchSummary: String = "[FILL IN: App name & main audio-video room features]",
    val coinRate: String = "[FILL IN: Coin price / rate per bundle]",
    val bonusPerCoins: String = "[FILL IN: Bonus coins per tier]",
    val resellerConditions: String = "[FILL IN: Minimum purchase, commission, & reseller eligibility]",
    val refundPolicy: String = "[FILL IN: Official refund & cancellation policy]",
    val maxAutoDiscountPercent: Int = 0,
    val customInstructions: String = ""
) {
    fun hasUnfilledCoreTerms(): Boolean {
        return coinRate.contains("[FILL IN") ||
            bonusPerCoins.contains("[FILL IN") ||
            resellerConditions.contains("[FILL IN")
    }

    fun toInstructionBlock(): String = buildString {
        appendLine("CUSTOMER DEALING RULES (STRICT — never promise beyond these terms):")
        appendLine("• App pitch: $appPitchSummary")
        appendLine("• Coin rate: $coinRate")
        appendLine("• Bonus per coins: $bonusPerCoins")
        appendLine("• Reseller conditions: $resellerConditions")
        appendLine("• Refund policy: $refundPolicy")
        appendLine("• Max auto-discount allowed: ${maxAutoDiscountPercent}%")
        if (customInstructions.isNotBlank()) {
            appendLine("• Extra instructions: $customInstructions")
        }
        append("ESCALATION RULE: If a customer asks for anything outside these terms, custom discounts, refunds, exceptions, or filled-in values are missing, HOLD the reply and escalate to Azam sir first.")
    }
}

data class PendingDealEscalation(
    val id: String = UUID.randomUUID().toString(),
    val customerLabel: String,
    val customerMessage: String,
    val reasonForEscalation: String,
    val status: String = "awaiting_owner",
    val createdAtMs: Long = System.currentTimeMillis()
)

data class DealConversationEntry(
    val id: String = UUID.randomUUID().toString(),
    val customerLabel: String,
    val customerMessage: String,
    val raniDraftOrReply: String,
    val escalatedToOwner: Boolean,
    val timestampMs: Long = System.currentTimeMillis()
)

data class CustomerDealingState(
    val rules: DealRulesConfig = DealRulesConfig(),
    val escalations: List<PendingDealEscalation> = emptyList(),
    val conversations: List<DealConversationEntry> = emptyList(),
    val lastStatusNote: String = "Fill in Deal Rules (coin rate, bonus, reseller terms) before auto-closing deals."
)

/**
 * Engine 23: Customer-Dealing Engine
 * Talks to prospects found by CustomerFinderEngine, explains app/coin/reseller benefits
 * strictly within sir's editable DealRulesConfig, and escalates anything beyond those rules
 * BEFORE sending a reply.
 */
class CustomerDealingEngine {

    private val _state = MutableStateFlow(CustomerDealingState())
    val state: StateFlow<CustomerDealingState> = _state.asStateFlow()

    fun updateRules(newRules: DealRulesConfig) {
        _state.update {
            it.copy(
                rules = newRules.copy(maxAutoDiscountPercent = newRules.maxAutoDiscountPercent.coerceIn(0, 100)),
                lastStatusNote = if (newRules.hasUnfilledCoreTerms()) {
                    "Rules saved (some [FILL IN] placeholders still empty — inquiries needing those escalate to sir)."
                } else {
                    "Deal rules complete and active."
                }
            )
        }
    }

    /**
     * Checks whether a customer inquiry can be answered within DealRulesConfig
     * or must be held & escalated to sir before replying.
     */
    fun checkNeedsOwnerEscalation(customerMessage: String): String? {
        val q = customerMessage.lowercase()
        val rules = _state.value.rules

        val alwaysEscalateKeywords = listOf(
            "discount", "extra bonus", "free coins", "refund", "chargeback",
            "special deal", "commission increase", "loan", "credit", "contract",
            "partnership", "custom rate", "legal", "complaint", "fraud", "scam",
            "riyat", "chhoot", "udhaar", "waapis", "wapas"
        )
        val hit = alwaysEscalateKeywords.firstOrNull { it in q }
        if (hit != null) {
            return "Customer asked about '$hit' — beyond standard automated deal rules."
        }

        val asksPricingOrReseller = listOf("coin", "rate", "price", "bonus", "reseller", "agency", "package")
            .any { it in q }
        if (asksPricingOrReseller && rules.hasUnfilledCoreTerms()) {
            return "Core deal rules (coin rate / bonus / reseller terms) still have [FILL IN] placeholders."
        }

        return null
    }

    fun handleCustomerInquiry(
        customerLabel: String,
        customerMessage: String
    ): DealConversationEntry {
        val escalationReason = checkNeedsOwnerEscalation(customerMessage)
        val rules = _state.value.rules

        val entry = if (escalationReason != null) {
            val esc = PendingDealEscalation(
                customerLabel = customerLabel,
                customerMessage = customerMessage,
                reasonForEscalation = escalationReason
            )
            _state.update { cur ->
                cur.copy(
                    escalations = (listOf(esc) + cur.escalations).take(40),
                    lastStatusNote = "Escalated inquiry from $customerLabel to sir before replying."
                )
            }
            DealConversationEntry(
                customerLabel = customerLabel,
                customerMessage = customerMessage,
                raniDraftOrReply = "[HELD FOR AZAM SIR] Reason: $escalationReason",
                escalatedToOwner = true
            )
        } else {
            val reply = buildString {
                appendLine("Assalam-o-Alaikum! Here are our official details:")
                appendLine("• App: ${rules.appPitchSummary}")
                appendLine("• Coin Rate: ${rules.coinRate}")
                appendLine("• Bonus Coins: ${rules.bonusPerCoins}")
                appendLine("• Reseller Terms: ${rules.resellerConditions}")
                append("Let me know which package you'd like to proceed with!")
            }
            DealConversationEntry(
                customerLabel = customerLabel,
                customerMessage = customerMessage,
                raniDraftOrReply = reply,
                escalatedToOwner = false
            )
        }

        _state.update { cur ->
            cur.copy(conversations = (listOf(entry) + cur.conversations).take(60))
        }
        return entry
    }

    fun resolveEscalation(escalationId: String, ownerDecisionNote: String) {
        _state.update { cur ->
            cur.copy(
                escalations = cur.escalations.map {
                    if (it.id == escalationId) it.copy(status = "resolved: ${ownerDecisionNote.take(80)}") else it
                }
            )
        }
    }
}
