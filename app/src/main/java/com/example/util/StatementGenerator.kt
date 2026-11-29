package com.example.util

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.data.model.GullakTransaction
import com.example.data.model.TransactionType
import com.example.data.model.UserAccount
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object StatementGenerator {

    suspend fun writePdfStatement(
        context: Context,
        uri: Uri,
        account: UserAccount?,
        transactions: List<GullakTransaction>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val pdfDocument = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            var page = pdfDocument.startPage(pageInfo)
            var canvas = page.canvas

            val headerPaint = Paint().apply {
                color = Color.rgb(9, 110, 78)
                style = Paint.Style.FILL
            }
            val titlePaint = Paint().apply {
                color = Color.WHITE
                textSize = 20f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subHeaderPaint = Paint().apply {
                color = Color.rgb(255, 241, 204)
                textSize = 11f
            }
            val labelPaint = Paint().apply {
                color = Color.rgb(55, 71, 65)
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint().apply {
                color = Color.rgb(20, 35, 28)
                textSize = 10f
            }
            val dividerPaint = Paint().apply {
                color = Color.rgb(210, 221, 214)
                strokeWidth = 1f
            }

            // Header bar
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), 88f, headerPaint)
            canvas.drawText("DIGITAL GULLAK — ACCOUNT STATEMENT", 36f, 40f, titlePaint)
            val generatedDate = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).format(Date())
            canvas.drawText(
                "Personal Digital Savings Bank (Demo Virtual Currency) • Generated $generatedDate",
                36f,
                64f,
                subHeaderPaint
            )

            var y = 116f
            canvas.drawText("Account Holder: ${account?.displayName ?: "Gullak User"}", 36f, y, labelPaint)
            y += 16f
            canvas.drawText("Email: ${account?.email ?: "-"}", 36f, y, bodyPaint)
            y += 16f
            canvas.drawText(
                "Current Balance: ${formatRupees(account?.balancePaise ?: 0L)}   |   Total Deposited: ${formatRupees(account?.totalDepositedPaise ?: 0L)}   |   Total Withdrawn: ${formatRupees(account?.totalWithdrawnPaise ?: 0L)}",
                36f,
                y,
                labelPaint
            )
            y += 18f
            canvas.drawLine(36f, y, pageWidth - 36f, y, dividerPaint)
            y += 20f

            // Table headers
            canvas.drawText("DATE", 36f, y, labelPaint)
            canvas.drawText("REF ID", 150f, y, labelPaint)
            canvas.drawText("TYPE / METHOD", 285f, y, labelPaint)
            canvas.drawText("STATUS", 435f, y, labelPaint)
            canvas.drawText("AMOUNT", 500f, y, labelPaint)
            y += 8f
            canvas.drawLine(36f, y, pageWidth - 36f, y, dividerPaint)
            y += 18f

            if (transactions.isEmpty()) {
                canvas.drawText("No transactions recorded yet.", 36f, y, bodyPaint)
            } else {
                transactions.forEach { tx ->
                    if (y > pageHeight - 64) {
                        pdfDocument.finishPage(page)
                        pageNumber += 1
                        pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                        page = pdfDocument.startPage(pageInfo)
                        canvas = page.canvas
                        y = 54f
                    }
                    val sign = if (tx.type == TransactionType.DEPOSIT.name) "+" else "-"
                    canvas.drawText(formatShortDate(tx.createdAt), 36f, y, bodyPaint)
                    canvas.drawText(tx.referenceCode.take(18), 150f, y, bodyPaint)
                    canvas.drawText("${tx.type.take(7)} • ${tx.paymentMethod.take(16)}", 285f, y, bodyPaint)
                    canvas.drawText(tx.status, 435f, y, bodyPaint)
                    canvas.drawText("$sign${formatRupees(tx.amountPaise)}", 500f, y, labelPaint)
                    y += 18f
                }
            }

            y += 18f
            canvas.drawLine(36f, y, pageWidth - 36f, y, dividerPaint)
            y += 18f
            canvas.drawText(
                "Note: Prototype statement using virtual/demo money only. Not a regulated bank statement.",
                36f,
                y,
                bodyPaint
            )

            pdfDocument.finishPage(page)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                pdfDocument.writeTo(out)
            } ?: error("Unable to open destination file for PDF statement.")
            pdfDocument.close()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun writeCsvStatement(
        context: Context,
        uri: Uri,
        transactions: List<GullakTransaction>
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                OutputStreamWriter(out).use { writer ->
                    writer.appendLine("ReferenceCode,Date,Type,Status,Mode,AmountINR,FeeINR,NetINR,Method,DestinationOrSource,Note")
                    transactions.forEach { tx ->
                        val dateStr = formatTimestamp(tx.createdAt).replace(",", "")
                        val amt = String.format(Locale.US, "%.2f", tx.amountPaise / 100.0)
                        val fee = String.format(Locale.US, "%.2f", tx.feePaise / 100.0)
                        val net = String.format(Locale.US, "%.2f", tx.netAmountPaise / 100.0)
                        val safeNote = tx.note.replace("\"", "'").replace(",", " ")
                        val safeMethod = tx.paymentMethod.replace(",", " ")
                        val safeDest = tx.destinationOrSource.replace(",", " ")
                        writer.appendLine(
                            "${tx.referenceCode},$dateStr,${tx.type},${tx.status},${tx.mode},$amt,$fee,$net,$safeMethod,$safeDest,$safeNote"
                        )
                    }
                }
            } ?: error("Unable to open destination file for CSV export.")
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
