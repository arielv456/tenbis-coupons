package tenbis.app.ui.voucher

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import tenbis.app.R
import tenbis.app.data.AppStore
import tenbis.app.ui.components.Hebrew
import tenbis.app.ui.text.Strings
import tenbis.core.Voucher
import tenbis.core.keepUsed
import tenbis.core.markActive
import tenbis.core.markChecked
import tenbis.core.markUsed
import tenbis.core.returnedToActive
import tenbis.core.withMarksOf
import javax.inject.Inject

/** The current time now and then every minute, so "expires today" and "synced 5 minutes ago" stay true. */
internal fun minuteTicker(): Flow<Long> =
    flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(60_000)
        }
    }

/** The things I can decide about a voucher. None of them touches a 10bis-owned field. */
enum class VoucherChange { MARK_USED, MARK_ACTIVE, KEEP_USED, CHECKED }

fun Voucher.changed(change: VoucherChange, nowMillis: Long): Voucher =
    when (change) {
        VoucherChange.MARK_USED -> markUsed(nowMillis)
        VoucherChange.MARK_ACTIVE -> markActive()
        VoucherChange.KEEP_USED -> keepUsed(nowMillis)
        VoucherChange.CHECKED -> markChecked(nowMillis)
    }

/** A change that was just made and can still be taken back from the snackbar. */
data class UndoOffer(val id: Long, val message: String, val previous: Voucher)

/**
 * Writes my marks. Runs in the application scope, so a mark is saved even when the screen is
 * closed right after the tap.
 */
class MarkEditor
    @Inject
    constructor(private val store: AppStore, private val scope: CoroutineScope) {
        fun apply(voucher: Voucher, change: VoucherChange, message: String, nowMillis: Long = System.currentTimeMillis()): UndoOffer {
            scope.launch { store.update(voucher.orderId) { it.changed(change, nowMillis) } }
            return UndoOffer(id = System.nanoTime(), message = message, previous = voucher)
        }

        /** @return the write, for callers that need to know when the voucher is back */
        fun undo(offer: UndoOffer): Job = scope.launch { store.update(offer.previous.orderId) { it.withMarksOf(offer.previous) } }

        fun saveNote(orderId: String, note: String) {
            scope.launch { store.update(orderId) { it.copy(note = note) } }
        }
    }

// --- A mark that returned to active -----------------------------------------------------------

data class ReviewAnswer(val label: String, val change: VoucherChange, val doneMessage: String)

/** Why my used mark no longer counts, in words, with the two ways to settle it. */
data class ReviewQuestion(
    val headline: String,
    val explanation: String,
    val primary: ReviewAnswer,
    val secondary: ReviewAnswer,
    val footnote: String,
)

/**
 * I marked it used three weeks ago, 10bis still shows it unused, so it is active again
 * ([returnedToActive]). Null for any other voucher.
 */
fun returnedQuestion(text: Strings, voucher: Voucher, nowMillis: Long): ReviewQuestion? =
    if (!voucher.returnedToActive(nowMillis)) {
        null
    } else {
        ReviewQuestion(
            headline = text.get(R.string.returned_headline),
            explanation = text.get(R.string.returned_explanation, onDay(text, voucher.usedAt)),
            primary = answer(text, R.string.review_keep_used, VoucherChange.KEEP_USED, R.string.review_kept_used),
            secondary = answer(text, R.string.details_still_mine, VoucherChange.MARK_ACTIVE, R.string.returned_still_mine_done),
            footnote = text.get(R.string.returned_footnote),
        )
    }

private fun answer(text: Strings, label: Int, change: VoucherChange, done: Int) = ReviewAnswer(text.get(label), change, text.get(done))

/** " ב-05.03", or nothing when the day is unknown. */
private fun onDay(text: Strings, millis: Long?): String =
    millis?.let { " " + text.get(R.string.review_on_day, Hebrew.dayMonth(it)) }.orEmpty()
