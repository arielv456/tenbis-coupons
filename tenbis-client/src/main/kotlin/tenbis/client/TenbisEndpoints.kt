package tenbis.client

/**
 * Where the private 10bis API lives.
 *
 * All URLs live here, never inline in the calls. 10bis renames endpoints without notice (the
 * request-code call gained a `_V2` in 2026); when it does, fix the value here and rebuild.
 * See docs/10bis-api.md for what each call does and how well it is verified.
 */
data class TenbisEndpoints(
    val webBase: String = "https://www.10bis.co.il",
    val apiBase: String = "https://api.10bis.co.il/api",
    val requestCodePath: String = "/NextApi/GetUserAuthenticationDataAndSendAuthenticationCodeToUser_V2",
    val verifyCodePath: String = "/NextApi/GetUserV2",
    val getUserPath: String = "/NextApi/GetUser",
    val transactionsReportPath: String = "/NextApi/UserTransactionsReport",
    val cuisineTypesPath: String = "/NextApi/GetRestaurantCuisineTypes",
    val userVouchersPath: String = "/v1/VoucherCards/GetUserVouchers",
    val orderPath: String = "/v2/Orders",
    val refreshPath: String = "/v1/Authentication/RefreshToken",
    // The purchase sequence (UNVERIFIED, see TenbisPurchase). All on the www host.
    val userAddressesPath: String = "/NextApi/GetUserAddresses",
    val setAddressPath: String = "/NextApi/SetAddressInOrder",
    val setDeliveryMethodPath: String = "/NextApi/SetDeliveryMethodInOrder",
    val setRestaurantPath: String = "/NextApi/SetRestaurantInOrder",
    val setDishListPath: String = "/NextApi/SetDishListInShoppingCart",
    val paymentsPath: String = "/NextApi/GetPayments",
    val setPaymentsPath: String = "/NextApi/SetPaymentsInOrder",
    val submitOrderPath: String = "/NextApi/SubmitOrder",
    /** The supermarket voucher shop on the 10bis site, opened when in-app buying is off. */
    val voucherShopPath: String = "/next/restaurants/menu/delivery/26698",
) {
    val voucherShopUrl: String get() = webBase + voucherShopPath

    val homeUrl: String get() = "$webBase/"
    val requestCodeUrl: String get() = webBase + requestCodePath
    val verifyCodeUrl: String get() = webBase + verifyCodePath
    val getUserUrl: String get() = webBase + getUserPath
    val transactionsReportUrl: String get() = webBase + transactionsReportPath
    val cuisineTypesUrl: String get() = "$webBase$cuisineTypesPath?culture=$CULTURE&uiCulture=$UI_CULTURE"
    val refreshUrl: String get() = apiBase + refreshPath

    fun userVouchersUrl(restaurantId: Long): String = "$apiBase$userVouchersPath?restaurantId=$restaurantId"

    fun orderUrl(orderId: Long): String = "$apiBase$orderPath/$orderId"

    fun isApiHost(url: String): Boolean = url.startsWith(apiBase)

    companion object {
        const val CULTURE = "he-IL"
        const val UI_CULTURE = "he"

        /** Vendor ("restaurant") ids of the supermarket voucher shops. */
        const val SHUFERSAL: Long = 26698
        const val VICTORY: Long = 42962
    }
}
