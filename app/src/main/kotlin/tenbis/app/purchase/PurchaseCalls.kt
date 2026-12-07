package tenbis.app.purchase

import kotlinx.coroutines.withContext
import tenbis.app.di.AppDispatchers
import tenbis.client.TenbisEndpoints
import tenbis.client.TenbisPurchase
import tenbis.core.Vendor
import javax.inject.Inject

/** The 10bis ids of one voucher on the menu. */
data class Dish(val restaurantId: Long, val dishId: Long, val categoryId: Long)

object VoucherDishes {
    /** The dish of a voucher. Only Shufersal ₪15 was seen on a real order. */
    fun dish(vendor: Vendor, amount: Int): Dish? {
        if (vendor != Vendor.SHUFERSAL) return null
        val dishId = SHUFERSAL_DISHES[amount] ?: return null
        return Dish(TenbisEndpoints.SHUFERSAL, dishId, categoryId = 278344L)
    }

    private val SHUFERSAL_DISHES =
        mapOf(15 to 6552646L, 30 to 2046839L, 40 to 2046840L, 50 to 2046841L, 100 to 2046845L, 200 to 6552647L)
}

/** The 10bis purchase calls, off the main thread. */
class PurchaseCalls
    @Inject
    constructor(private val purchase: TenbisPurchase, private val dispatchers: AppDispatchers) {
        /** Builds the cart and, only if that fully worked, places the order. */
        suspend fun buy(dish: Dish, amount: Int, fromBudget: Double): TenbisPurchase.Outcome<Unit> =
            withContext(dispatchers.io) {
                when (val prepared = purchase.prepare(dish.restaurantId, dish.dishId, dish.categoryId, amount, fromBudget)) {
                    is TenbisPurchase.Outcome.Ok -> purchase.submit(prepared.value)
                    is TenbisPurchase.Outcome.Failed -> prepared
                    is TenbisPurchase.Outcome.Unknown -> prepared
                }
            }
    }
