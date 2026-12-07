package tenbis.client

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

/** Lenient on purpose: 10bis adds fields all the time, and we read only a handful. */
val TenbisJson: Json =
    Json {
        ignoreUnknownKeys = true
        explicitNulls = false
    }

/** Wrapper around every `www.10bis.co.il/NextApi/…` response. */
@Serializable
data class NextApiEnvelope<T>(
    @SerialName("Success") val success: Boolean = false,
    @SerialName("Errors") val errors: List<NextApiError> = emptyList(),
    @SerialName("Data") val data: T? = null,
    @SerialName("ShoppingCartGuid") val shoppingCartGuid: String? = null,
)

@Serializable
data class NextApiError(
    @SerialName("ErrorDesc") val description: String? = null,
)

/** Error body of `api.10bis.co.il` (HTTP 400). */
@Serializable
data class ApiError(val description: String? = null, val code: String? = null, val traceId: String? = null)

// --- Login -----------------------------------------------------------------

@Serializable
data class RequestCodeData(
    /** "Code" for a one-time code, "Password" for accounts that sign in with a password. */
    val authenticationMethod: String? = null,
    val codeAuthenticationData: CodeAuthenticationData? = null,
)

@Serializable
data class CodeAuthenticationData(
    /** One-time token that must be sent back together with the code. A new one per request. */
    val authenticationToken: String? = null,
    val sendingMethod: String? = null,
    val lastFourPhoneDigits: String? = null,
)

// --- Vouchers --------------------------------------------------------------

/** One item of `GetUserVouchers`: a voucher 10bis still considers unused. */
@Serializable
data class VoucherSummary(val orderId: Long, val orderDate: String? = null, val amount: Double = 0.0, val validTill: String? = null) {
    val purchasedAt: LocalDateTime? get() = TenbisDates.isoDateTime(orderDate)
    val expiresAt: LocalDateTime? get() = TenbisDates.isoDateTime(validTill)
}

/** `api/v2/Orders/{orderId}`. Only the parts a voucher needs. */
@Serializable
data class OrderDetail(
    val orderId: Long,
    val orderDate: String? = null,
    val orderTime: String? = null,
    val isBarcodeOrder: Boolean = false,
    /** Epoch seconds, UTC. */
    val orderPlacementDateTime: Long? = null,
    val restaurant: OrderRestaurant? = null,
    val barcode: VoucherBarcode? = null,
)

@Serializable
data class OrderRestaurant(val restaurantId: Long = 0, val restaurantName: String? = null, val businessType: String? = null)

@Serializable
data class VoucherBarcode(
    val barCodeNumber: String,
    val vendor: String? = null,
    /** A string such as "15.00". */
    val amount: String? = null,
    /** 10bis's own flag. It lags behind reality; my manual mark wins. */
    val used: Boolean = false,
    val validDate: String? = null,
    val dateUsed: String? = null,
    val voucherDateUsed: String? = null,
    val usedInBranchName: String? = null,
) {
    val amountValue: BigDecimal? get() = amount?.toBigDecimalOrNull()
    val expiresOn: LocalDate? get() = TenbisDates.dayMonthYear(validDate)

    /** When 10bis says it was redeemed; null while unused (10bis sends year 0001 then). */
    val usedAt: LocalDateTime? get() = TenbisDates.dayMonthYearTime(dateUsed)
    val usedInBranch: String? get() = usedInBranchName?.takeIf { it.isNotBlank() }
}

// --- Monthly report and balance --------------------------------------------

@Serializable
data class ReportData(val dateBias: Int = 0, val moneycards: List<Moneycard> = emptyList(), val orderList: List<ReportOrder> = emptyList())

@Serializable
data class Moneycard(
    val moneycardId: Long? = null,
    val cardSuffix: String? = null,
    val isTenbisCredit: Boolean = false,
    val cardDeleted: Boolean = false,
    val isPrepaid: Boolean = false,
    /** Size of the budget. */
    val limitation: BudgetPeriods = BudgetPeriods(),
    /** Spent so far. */
    val usage: BudgetPeriods = BudgetPeriods(),
    /** What is left. */
    val balance: BudgetPeriods = BudgetPeriods(),
)

@Serializable
data class BudgetPeriods(val daily: Double = 0.0, val weekly: Double = 0.0, val monthly: Double = 0.0)

@Serializable
data class ReportOrder(
    val orderId: Long,
    val orderDateStr: String? = null,
    val orderTimeStr: String? = null,
    val total: Double = 0.0,
    val restaurantId: Long = 0,
    val restaurantName: String? = null,
    val isBarCodeOrder: Boolean = false,
    val orderType: String? = null,
    val payments: List<ReportPayment> = emptyList(),
)

@Serializable
data class ReportPayment(val paymentMethod: String? = null, val total: Double = 0.0, val cardSuffix: String? = null)

// --- Parsing ---------------------------------------------------------------

object TenbisParser {
    fun requestCode(body: String): NextApiEnvelope<RequestCodeData> =
        TenbisJson.decodeFromString(NextApiEnvelope.serializer(RequestCodeData.serializer()), body)

    fun report(body: String): NextApiEnvelope<ReportData> =
        TenbisJson.decodeFromString(NextApiEnvelope.serializer(ReportData.serializer()), body)

    fun vouchers(body: String): List<VoucherSummary> = TenbisJson.decodeFromString(ListSerializer(VoucherSummary.serializer()), body)

    fun order(body: String): OrderDetail = TenbisJson.decodeFromString(OrderDetail.serializer(), body)

    fun apiError(body: String): ApiError = TenbisJson.decodeFromString(ApiError.serializer(), body)
}
