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
import tenbis.core.VoucherStatus
import tenbis.core.markActive
import tenbis.core.markChecked
import tenbis.core.markUsed
import tenbis.core.resolveReview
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
enum class VoucherChange { MARK_USED, MARK_ACTIVE, RESOLVE_USED, RESOLVE_ACTIVE, CHECKED }

fun Voucher.changed(change: VoucherChange, nowMillis: Long): Voucher =
    when (change) {
        VoucherChange.MARK_USED -> markUsed(nowMillis)
        VoucherChange.MARK_ACTIVE -> markActive()
        VoucherChange.RESOLVE_USED -> resolveReview(asUsed = true, nowMillis = nowMillis)
        VoucherChange.RESOLVE_ACTIVE -> resolveReview(asUsed = false, nowMillis = nowMillis)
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

// --- "For review" -----------------------------------------------------------------------------

data class ReviewAnswer(val label: String, val change: VoucherChange, val doneMessage: String)

/** One conflict between my mark and 10bis, in words, with its two answers. */
data class ReviewQuestion(
    val source: String,
    val headline: String,
    val explanation: String,
    val primary: ReviewAnswer,
    val secondary: ReviewAnswer,
    val footnote: String,
)

/** The question to ask about [voucher], or null when its [status] is not a conflict. */
fun reviewQuestion(text: Strings, voucher: Voucher, status: VoucherStatus): ReviewQuestion? =
    when (status) {
        VoucherStatus.REVIEW_UNCONFIRMED -> mineQuestion(text, voucher)
        else -> null
    }

/** I marked it used long ago and 10bis never confirmed. */
private fun mineQuestion(text: Strings, voucher: Voucher) =
    ReviewQuestion(
        source = text.get(R.string.review_mine_source),
        headline = text.get(R.string.review_mine_headline),
        explanation = text.get(R.string.review_mine_explanation, onDay(text, voucher.usedAt)),
        primary =
            answer(text, R.string.review_return_active, VoucherChange.RESOLVE_ACTIVE, R.string.review_returned_active),
        secondary = answer(text, R.string.review_keep_used, VoucherChange.RESOLVE_USED, R.string.review_kept_used),
        footnote = text.get(R.string.review_mine_footnote),
    )

private fun answer(text: Strings, label: Int, change: VoucherChange, done: Int) = ReviewAnswer(text.get(label), change, text.get(done))

/** " ב-05.03", or nothing when the day is unknown. */
private fun onDay(text: Strings, millis: Long?): String =
    millis?.let { " " + text.get(R.string.review_on_day, Hebrew.dayMonth(it)) }.orEmpty()
