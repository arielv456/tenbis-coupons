package tenbis.app.ui.voucher

import tenbis.app.R
import tenbis.app.ui.components.Hebrew
import tenbis.app.ui.text.Strings
import tenbis.core.Voucher
import tenbis.core.VoucherSource
import tenbis.core.VoucherStatus
import tenbis.core.returnedToActive
import tenbis.core.status

/** Everything the voucher screen shows. [voucher] is null while loading and when the id is unknown. */
data class VoucherDetailsUiState(
    val loading: Boolean = true,
    val voucher: Voucher? = null,
    val status: VoucherStatus = VoucherStatus.ACTIVE,
    val nowMillis: Long = 0,
    val explanation: String? = null,
    /** Bought long before my other active vouchers and still unused: worth one look. */
    val forgotten: Boolean = false,
    /** Set when my used mark returned to active: why, and how to settle it. */
    val question: ReviewQuestion? = null,
    val actions: List<VoucherActionUi> = emptyList(),
    val timeline: List<TimelineStep> = emptyList(),
    val note: String = "",
    /** The note field differs from what is saved. */
    val noteDirty: Boolean = false,
    val undo: UndoOffer? = null,
)

data class VoucherActionUi(val label: String, val change: VoucherChange, val doneMessage: String, val primary: Boolean)

/** One point on "נקנה ← סומן כמומש ← אומת בתן ביס". [done] is also said in [detail], never by colour alone. */
data class TimelineStep(val title: String, val detail: String, val done: Boolean)

const val NOTE_MAX_LENGTH = 200

/** What the voucher screen holds for itself: the note being typed, and the last mark's undo. */
data class DetailsDraft(val noteDraft: String? = null, val undo: UndoOffer? = null)

fun voucherDetailsState(
    text: Strings,
    voucher: Voucher?,
    nowMillis: Long,
    draft: DetailsDraft,
    forgotten: Boolean = false,
): VoucherDetailsUiState {
    if (voucher == null) return VoucherDetailsUiState(loading = false, nowMillis = nowMillis, undo = draft.undo)
    val status = voucher.status(nowMillis)
    val note = draft.noteDraft ?: voucher.note
    return VoucherDetailsUiState(
        loading = false,
        voucher = voucher,
        status = status,
        nowMillis = nowMillis,
        forgotten = forgotten && status == VoucherStatus.ACTIVE && !voucher.returnedToActive(nowMillis),
        note = note,
        noteDirty = note.trim() != voucher.note,
        undo = draft.undo,
    ).withWords(text, voucher, status, nowMillis)
}

private fun VoucherDetailsUiState.withWords(
    text: Strings,
    voucher: Voucher,
    status: VoucherStatus,
    nowMillis: Long,
): VoucherDetailsUiState {
    val question = if (status == VoucherStatus.ACTIVE) returnedQuestion(text, voucher, nowMillis) else null
    return copy(
        explanation = statusExplanation(text, status),
        question = question,
        actions = question?.let(::answers) ?: voucherActions(text, status),
        timeline = timeline(text, voucher, status, returned = question != null),
    )
}

/** What I can do with a voucher in each state of its life. Every "used" mark has a way back. */
fun voucherActions(text: Strings, status: VoucherStatus): List<VoucherActionUi> =
    when (status) {
        VoucherStatus.ACTIVE -> listOf(markUsed(text, R.string.details_mark_used, primary = true))
        VoucherStatus.EXPIRED -> listOf(markUsed(text, R.string.details_used_it, primary = false))
        VoucherStatus.USED_PENDING -> listOf(backToActive(text))
        // 10bis says it was used: 10bis is the truth, so there is nothing to take back.
        VoucherStatus.USED_CONFIRMED, VoucherStatus.CANCELLED -> emptyList()
    }

private fun markUsed(text: Strings, label: Int, primary: Boolean) =
    VoucherActionUi(text.get(label), VoucherChange.MARK_USED, text.get(R.string.review_marked_used), primary)

private fun backToActive(text: Strings) =
    VoucherActionUi(
        text.get(R.string.review_return_active),
        VoucherChange.MARK_ACTIVE,
        text.get(R.string.review_returned_active),
        primary = false,
    )

private fun answers(question: ReviewQuestion) =
    listOf(
        VoucherActionUi(question.primary.label, question.primary.change, question.primary.doneMessage, primary = true),
        VoucherActionUi(question.secondary.label, question.secondary.change, question.secondary.doneMessage, primary = false),
    )

/** One sentence about the state. A mark that returned to active is explained by its [ReviewQuestion] instead. */
fun statusExplanation(text: Strings, status: VoucherStatus): String? =
    when (status) {
        VoucherStatus.ACTIVE -> null
        VoucherStatus.USED_PENDING -> text.get(R.string.details_explain_pending)
        VoucherStatus.USED_CONFIRMED -> text.get(R.string.details_explain_confirmed)
        VoucherStatus.EXPIRED -> text.get(R.string.details_explain_expired)
        VoucherStatus.CANCELLED -> text.get(R.string.details_explain_cancelled)
    }

fun timeline(text: Strings, voucher: Voucher, status: VoucherStatus, returned: Boolean = false): List<TimelineStep> =
    buildList {
        add(boughtStep(text, voucher))
        // Used according to 10bis alone: there is no mark of mine left to wait for.
        if (voucher.manualUsed || !voucher.tenbisUsed) add(markedStep(text, voucher))
        if (returned) add(TimelineStep(text.get(R.string.returned_step), text.get(R.string.returned_step_detail), done = true))
        add(if (voucher.tenbisUsed) tenbisUsedStep(text, voucher) else tenbisWaitingStep(text, voucher, status, returned))
        if (status == VoucherStatus.EXPIRED) add(expiredStep(text, voucher))
        if (status == VoucherStatus.CANCELLED) {
            add(TimelineStep(text.get(R.string.details_cancelled_at_tenbis), text.get(R.string.details_order_gone), done = true))
        }
    }

private fun expiredStep(text: Strings, voucher: Voucher): TimelineStep {
    val day = voucher.expiryDate?.let { Hebrew.date(it) } ?: text.get(R.string.details_date_unknown)
    return TimelineStep(text.get(R.string.details_expired), day, done = true)
}

private fun boughtStep(text: Strings, voucher: Voucher): TimelineStep =
    if (voucher.source == VoucherSource.MANUAL) {
        TimelineStep(text.get(R.string.details_added_manually), (voucher.purchasedAt ?: voucher.addedAt).dateOrUnknown(text), done = true)
    } else {
        TimelineStep(text.get(R.string.details_bought), voucher.purchasedAt.dateOrUnknown(text), done = true)
    }

private fun markedStep(text: Strings, voucher: Voucher): TimelineStep =
    if (voucher.manualUsed) {
        TimelineStep(text.get(R.string.review_marked_used), voucher.usedAt.dateOrUnknown(text), done = true)
    } else {
        TimelineStep(text.get(R.string.review_marked_used), text.get(R.string.details_not_marked_yet), done = false)
    }

private fun tenbisUsedStep(text: Strings, voucher: Voucher): TimelineStep {
    val whenUsed =
        voucher.tenbisUsedAt?.let { Hebrew.date(it) }
            ?: voucher.tenbisUsedSeenAt?.let { text.get(R.string.details_seen_in_sync, Hebrew.date(it)) }
            ?: text.get(R.string.details_tenbis_says_used)
    val branch = voucher.tenbisUsedBranch?.takeIf { it.isNotBlank() }?.trim()
    return TimelineStep(
        text.get(if (voucher.manualUsed) R.string.details_confirmed_by_tenbis else R.string.review_tenbis_source),
        if (branch == null) whenUsed else text.get(R.string.details_branch, whenUsed, branch),
        done = true,
    )
}

private fun tenbisWaitingStep(text: Strings, voucher: Voucher, status: VoucherStatus, returned: Boolean): TimelineStep {
    val waiting = voucher.manualUsed && !returned && status != VoucherStatus.CANCELLED
    val detail = if (waiting) text.get(R.string.details_waiting_tenbis) else text.get(R.string.details_not_yet)
    return TimelineStep(text.get(R.string.details_confirmed_by_tenbis), detail, done = false)
}

private fun Long?.dateOrUnknown(text: Strings): String = this?.let { Hebrew.date(it) } ?: text.get(R.string.details_date_unknown)

/** The words on the white barcode card for a voucher that should not be scanned any more. */
fun notUsableWords(text: Strings, status: VoucherStatus): String? =
    when (status) {
        VoucherStatus.ACTIVE -> null
        VoucherStatus.USED_PENDING, VoucherStatus.USED_CONFIRMED -> text.get(R.string.details_used)
        VoucherStatus.EXPIRED -> text.get(R.string.details_expired)
        VoucherStatus.CANCELLED -> text.get(R.string.details_cancelled)
    }

/** The answer to "ישן · כדאי לבדוק" that keeps the voucher: I looked, it is still mine. */
fun stillMine(text: Strings) =
    VoucherActionUi(
        text.get(R.string.details_still_mine),
        VoucherChange.CHECKED,
        text.get(R.string.details_still_mine_done),
        primary = false,
    )
