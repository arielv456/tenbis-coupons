package tenbis.app.ui.review

import tenbis.app.R
import tenbis.app.ui.components.Hebrew
import tenbis.app.ui.components.shekel
import tenbis.app.ui.text.Strings
import tenbis.app.ui.voucher.ReviewQuestion
import tenbis.app.ui.voucher.UndoOffer
import tenbis.app.ui.voucher.reviewQuestion
import tenbis.core.ExpiryFirst
import tenbis.core.Voucher
import tenbis.core.chain
import tenbis.core.status

/** The conflicts that wait for my decision. Empty and not [loading] = nothing left: the screen closes. */
data class ReviewUiState(val loading: Boolean = true, val cards: List<ReviewCard> = emptyList(), val undo: UndoOffer? = null) {
    /** Nothing to ask and nothing to take back any more. */
    val finished: Boolean get() = !loading && cards.isEmpty() && undo == null
}

/** @param detail which voucher it is: "נקנה ב-19.11.2025 · ברקוד …1234" */
data class ReviewCard(val voucher: Voucher, val title: String, val detail: String, val question: ReviewQuestion)

fun reviewState(text: Strings, vouchers: List<Voucher>, nowMillis: Long, undo: UndoOffer?): ReviewUiState =
    ReviewUiState(
        loading = false,
        cards =
            vouchers.sortedWith(ExpiryFirst).mapNotNull { voucher ->
                reviewQuestion(text, voucher, voucher.status(nowMillis))?.let { question ->
                    ReviewCard(
                        voucher,
                        text.get(R.string.group_title, voucher.chain.name, shekel(voucher.amount)),
                        whichVoucher(text, voucher),
                        question,
                    )
                }
            },
        undo = undo,
    )

private fun whichVoucher(text: Strings, voucher: Voucher): String =
    listOfNotNull(
        voucher.purchasedAt?.let { text.get(R.string.review_bought_on, Hebrew.date(it)) },
        voucher.barcode.takeIf { it.isNotBlank() }?.let { text.get(R.string.review_barcode_tail, it.takeLast(4)) },
    ).joinToString(", ")
