package tenbis.client

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import tenbis.client.NextApiJson.text
import java.io.IOException

/**
 * Buys one voucher through the 10bis cart API.
 *
 * **UNVERIFIED.** The call sequence comes from open-source clients (docs/10bis-api.md, "Purchase");
 * it has never been run by this project, and the two-payment body (10bis card + credit card)
 * is a guess. The app keeps it switched off until a real purchase has been captured and compared.
 *
 * Every step stops at the first answer that is not exactly as expected. Steps 1–8 only build a
 * cart; money moves at [submit]. The paths come from [TenbisEndpoints].
 */
class TenbisPurchase(private val client: TenbisClient) {
    private val paths get() = client.endpoints

    class Prepared internal constructor(internal val cartGuid: String, val fromBudget: Double, val fromCreditCard: Double)

    sealed interface Outcome<out T> {
        data class Ok<T>(val value: T) : Outcome<T>

        /** Nothing was bought: 10bis refused, or an answer looked wrong before submitting. */
        data class Failed(val message: String) : Outcome<Nothing>

        /** The network broke after the order may have been sent. Do not retry; sync decides. */
        data class Unknown(val message: String) : Outcome<Nothing>
    }

    /**
     * Builds the cart and assigns payments. No money moves.
     *
     * @param fromBudget how much of [amount] the 10bis budget pays (the caller's split, the same one
     *   the confirm screen showed); the rest goes on the credit card
     */
    fun prepare(restaurantId: Long, dishId: Long, categoryId: Long, amount: Int, fromBudget: Double): Outcome<Prepared> {
        require(fromBudget in 0.0..amount.toDouble()) { "fromBudget out of range" }
        return beforeOrder {
            val cart = openCart()
            setAddress(cart)
            setRestaurant(cart, restaurantId)
            setDish(cart, dishId, categoryId)
            Outcome.Ok(assignPayments(cart, amount, fromBudget))
        }
    }

    /** Places the order. **This is the call that spends money, and it cannot be cancelled.** */
    fun submit(prepared: Prepared): Outcome<Unit> =
        duringOrder {
            post(paths.submitOrderPath) {
                put("shoppingCartGuid", prepared.cartGuid)
                put("isMobileDevice", true)
                put("dontWantCutlery", false)
                put("orderRemarks", JsonNull)
            }
            Outcome.Ok(Unit)
        }

    /** Before the order: whatever the answer was, nothing was bought. */
    private inline fun <T> beforeOrder(steps: () -> Outcome<T>): Outcome<T> =
        try {
            steps()
        } catch (e: Refused) {
            Outcome.Failed(e.message ?: "תן ביס דחתה את הבקשה")
        } catch (e: Unclear) {
            Outcome.Failed(e.message ?: "תן ביס לא ענתה כצפוי")
        } catch (ignored: IOException) {
            Outcome.Failed("אין חיבור לתן ביס")
        }

    /** Sending the order: only an explicit refusal means nothing was bought. */
    private inline fun <T> duringOrder(send: () -> Outcome<T>): Outcome<T> =
        try {
            send()
        } catch (e: Refused) {
            // 10bis itself said no (Success: false, or no session): the order was not placed.
            Outcome.Failed(e.message ?: "תן ביס דחתה את ההזמנה")
        } catch (e: Unclear) {
            // An error page, a block or an unreadable answer: the order may have gone through.
            Outcome.Unknown(e.message ?: "תן ביס לא ענתה כצפוי בזמן הקנייה")
        } catch (ignored: IOException) {
            Outcome.Unknown("החיבור נפל בזמן הקנייה")
        }

    private class Cart(val guid: String, val userId: Long)

    private fun openCart(): Cart {
        val user = post(paths.getUserPath) {}
        val guid = (user["ShoppingCartGuid"] as? JsonPrimitive)?.contentOrNull ?: throw Refused("אין עגלה")
        val data = user["Data"] as? JsonObject
        val userId = (data?.get("userId") as? JsonPrimitive)?.longOrNull?.takeIf { it != 0L } ?: throw Refused("לא מחובר לתן ביס")
        return Cart(guid, userId)
    }

    /** Delivers to the first saved address. */
    private fun setAddress(cart: Cart) {
        val addresses = post(paths.userAddressesPath) {}["Data"] as? JsonArray
        val address = addresses?.firstOrNull() as? JsonObject ?: throw Refused("אין כתובת שמורה בתן ביס")
        post(paths.setAddressPath) {
            put("shoppingCartGuid", cart.guid)
            address.forEach { (key, value) -> put(key, value) }
        }
        post(paths.setDeliveryMethodPath) {
            put("shoppingCartGuid", cart.guid)
            put("deliveryMethod", "delivery")
        }
    }

    private fun setRestaurant(cart: Cart, restaurantId: Long) {
        post(paths.setRestaurantPath) {
            put("shoppingCartGuid", cart.guid)
            put("isMobileDevice", true)
            put("restaurantId", restaurantId.toString())
        }
    }

    private fun setDish(cart: Cart, dishId: Long, categoryId: Long) {
        post(paths.setDishListPath) {
            put("shoppingCartGuid", cart.guid)
            put("dishList", JsonArray(listOf(dish(cart, dishId, categoryId))))
        }
    }

    private fun dish(cart: Cart, dishId: Long, categoryId: Long): JsonObject =
        buildJsonObject {
            put("dishId", dishId)
            put("shoppingCartDishId", 1)
            put("quantity", 1)
            put("assignedUserId", cart.userId)
            put("choices", JsonArray(emptyList()))
            put("dishNotes", JsonNull)
            put("categoryId", categoryId)
        }

    /** The 10bis card pays [fromBudget]; a saved credit card pays the rest. */
    private fun assignPayments(cart: Cart, amount: Int, fromBudget: Double): Prepared {
        val methods = paymentMethods(cart)
        val moneycard = methods.firstOrNull { it.text("paymentMethod") == "Moneycard" } ?: throw Refused("לא נמצא כרטיס תן ביס לתשלום")
        val rest = amount - fromBudget
        val creditCard = methods.firstOrNull { it.text("paymentMethod") == "Creditcard" }
        if (rest > 0 && creditCard == null) throw Refused("היתרה לא מכסה את השובר ואין כרטיס אשראי שמור")
        val payments =
            listOfNotNull(
                payment(moneycard, cart.userId, fromBudget),
                creditCard?.takeIf { rest > 0 }?.let { payment(it, cart.userId, rest) },
            )
        post(paths.setPaymentsPath) { putPayments(cart, payments) }
        return Prepared(cart.guid, fromBudget, rest)
    }

    private fun JsonObjectBuilder.putPayments(cart: Cart, payments: List<JsonObject>) {
        put("shoppingCartGuid", cart.guid)
        put("payments", JsonArray(payments))
    }

    /** The cart's payment methods that belong to me. */
    private fun paymentMethods(cart: Cart): List<JsonObject> {
        val query = "shoppingCartGuid=${cart.guid}&culture=${TenbisEndpoints.CULTURE}&uiCulture=${TenbisEndpoints.UI_CULTURE}"
        val data = get("${paths.paymentsPath}?$query")["Data"] as? JsonArray
        return data?.filterIsInstance<JsonObject>()?.filter { (it["userId"] as? JsonPrimitive)?.longOrNull == cart.userId }.orEmpty()
    }

    /** One payment line. The keys keep the order the open-source clients send. */
    private fun payment(method: JsonObject, userId: Long, sum: Double): JsonObject =
        buildJsonObject {
            putCard(method, userId)
            put("sum", sum)
            put("assigned", true)
            put("remarks", JsonNull)
            put("expirationDate", JsonNull)
            put("isDisabled", false)
            put("editMode", false)
        }

    private fun JsonObjectBuilder.putCard(method: JsonObject, userId: Long) {
        put("paymentMethod", method.text("paymentMethod") ?: "Moneycard")
        put("creditCardType", method.text("creditCardType") ?: "none")
        put("cardId", method["cardId"] ?: JsonNull)
        put("cardToken", method.text("cardToken").orEmpty())
        put("userId", userId)
        put("userName", method.text("userName").orEmpty())
        put("cardLastDigits", method.text("cardLastDigits").orEmpty())
    }

    /** 10bis answered and said no. */
    private class Refused(message: String?) : Exception(message)

    /** The answer was not a 10bis answer at all (HTTP error, Cloudflare, not JSON): its meaning is unknown. */
    private class Unclear(message: String?) : Exception(message)

    private fun post(path: String, fields: JsonObjectBuilder.() -> Unit): JsonObject = checked(client.nextApiPost(path, fields))

    private fun get(pathAndQuery: String): JsonObject = checked(client.nextApiGet(pathAndQuery))

    /** Accepts only a JSON object with `Success: true`; anything else stops the purchase. */
    private fun checked(raw: RawResponse): JsonObject {
        val obj = raw.takeIf { it.status in 200..299 && !it.isCloudflareChallenge && !it.isUnauthorized }?.jsonObjectOrNull()
        if (obj != null && NextApiJson.success(obj)) return obj
        throw problem(raw, obj)
    }

    private fun problem(raw: RawResponse, obj: JsonObject?): Exception =
        when {
            raw.isCloudflareChallenge -> Unclear("תן ביס חסמה את הבקשה")
            raw.isUnauthorized -> Refused("לא מחובר לתן ביס")
            raw.status !in 200..299 -> Unclear("תן ביס לא ענתה כצפוי (${raw.status})")
            obj == null -> Unclear("תשובה לא צפויה מתן ביס")
            else -> Refused(NextApiJson.firstError(obj) ?: "תן ביס דחתה את הבקשה")
        }
}
