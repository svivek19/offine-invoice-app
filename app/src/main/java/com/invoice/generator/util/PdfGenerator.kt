package com.invoice.generator.util

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.invoice.generator.data.BusinessProfile
import com.invoice.generator.data.DocumentType
import com.invoice.generator.data.Invoice
import com.invoice.generator.data.StorageManager
import java.io.File
import java.io.FileOutputStream

object PdfGenerator {
    private const val PAGE_WIDTH = 595 // A4 width in points (72 points/inch)
    private const val PAGE_HEIGHT = 842 // A4 height in points
    private const val MARGIN = 40f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2)

    fun generateInvoicePdf(context: Context, invoice: Invoice, outputFile: File): Boolean {
        val pdfDocument = PdfDocument()
        val paint = Paint()
        val textPaint = Paint().apply {
            color = Color.BLACK
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            isAntiAlias = true
        }
        val headerPaint = Paint(textPaint).apply {
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        var pageNumber = 1
        var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
        var page = pdfDocument.startPage(pageInfo)
        var canvas = page.canvas
        var y = MARGIN

        val profile = StorageManager.loadProfile(context)

        // Helper to draw horizontal line
        fun drawLine(cy: Float, strokeWidth: Float = 0.5f) {
            val oldStroke = paint.strokeWidth
            val oldStyle = paint.style
            val oldColor = paint.color
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = strokeWidth
            paint.color = Color.LTGRAY
            canvas.drawLine(MARGIN, cy, PAGE_WIDTH - MARGIN, cy, paint)
            paint.style = oldStyle
            paint.strokeWidth = oldStroke
            paint.color = oldColor
        }

        // Helper to handle pagination
        fun checkNewPage(requiredSpace: Float) {
            if (y + requiredSpace > PAGE_HEIGHT - MARGIN) {
                pdfDocument.finishPage(page)
                pageNumber++
                pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
                page = pdfDocument.startPage(pageInfo)
                canvas = page.canvas
                y = MARGIN
                // Draw brief page header on subsequent pages
                headerPaint.textSize = 10f
                canvas.drawText("${invoice.type.name.replace("_", " ")}: ${invoice.prefix}${invoice.number}", MARGIN, y + 10, headerPaint)
                canvas.drawText("Page $pageNumber", PAGE_WIDTH - MARGIN - 40, y + 10, textPaint)
                y += 25
                drawLine(y)
                y += 15
            }
        }

        // Helper to draw text and wrap it
        fun drawWrappedText(text: String, x: Float, maxWidth: Float, textPaint: Paint): Float {
            val words = text.split(" ")
            var currentLine = ""
            var currentY = y
            val leading = textPaint.descent() - textPaint.ascent() + 2
            
            for (word in words) {
                val testLine = if (currentLine.isEmpty()) word else "$currentLine $word"
                val width = textPaint.measureText(testLine)
                if (width <= maxWidth) {
                    currentLine = testLine
                } else {
                    canvas.drawText(currentLine, x, currentY, textPaint)
                    currentY += leading
                    checkNewPage(leading)
                    currentLine = word
                }
            }
            if (currentLine.isNotEmpty()) {
                canvas.drawText(currentLine, x, currentY, textPaint)
                currentY += leading
            }
            return currentY
        }

        // --- DRAW HEADER SECTION ---
        // Draw Logo if available
        var logoHeight = 0f
        val logoFile = StorageManager.getLogoFile(context)
        if (logoFile != null && logoFile.exists()) {
            try {
                val options = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                BitmapFactory.decodeFile(logoFile.absolutePath, options)
                val scale = Math.min(80f / options.outWidth, 60f / options.outHeight)
                val width = (options.outWidth * scale).toInt()
                val height = (options.outHeight * scale).toInt()

                options.inJustDecodeBounds = false
                val bitmap = BitmapFactory.decodeFile(logoFile.absolutePath, options)
                if (bitmap != null) {
                    val scaledBitmap = android.graphics.Bitmap.createScaledBitmap(bitmap, width, height, true)
                    canvas.drawBitmap(scaledBitmap, MARGIN, y, paint)
                    logoHeight = height.toFloat() + 10
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        // Draw Business details (Right-aligned or to the right of the logo)
        val bizX = if (logoHeight > 0) MARGIN + 90f else MARGIN
        val bizWidth = PAGE_WIDTH - MARGIN - bizX

        headerPaint.textSize = 14f
        canvas.drawText(profile.name.ifEmpty { "Your Business Name" }, bizX, y + 12, headerPaint)
        
        textPaint.textSize = 8.5f
        var bizY = y + 24
        if (profile.gstin.isNotEmpty()) {
            canvas.drawText("GSTIN: ${profile.gstin}", bizX, bizY, textPaint)
            bizY += 11
        }
        if (profile.phone.isNotEmpty() || profile.email.isNotEmpty()) {
            val contactStr = listOfNotNull(
                profile.phone.takeIf { it.isNotEmpty() }?.let { "Mob: $it" },
                profile.email.takeIf { it.isNotEmpty() }?.let { "Email: $it" }
            ).joinToString(" | ")
            canvas.drawText(contactStr, bizX, bizY, textPaint)
            bizY += 11
        }
        
        // Address wrap
        if (profile.address.isNotEmpty()) {
            val oldY = y
            y = bizY
            y = drawWrappedText(profile.address, bizX, bizWidth, textPaint)
            y = Math.max(y, oldY + logoHeight)
        } else {
            y = Math.max(bizY + 5, y + logoHeight)
        }

        y += 5
        drawLine(y, 1.5f)
        y += 15

        // --- DRAW TITLE & INVOICE DETAILS ---
        val titleText = when (invoice.type) {
            DocumentType.INVOICE -> "TAX INVOICE"
            DocumentType.ADVANCE_INVOICE -> "ADVANCE INVOICE"
            DocumentType.PROFORMA_INVOICE -> "PROFORMA INVOICE"
            DocumentType.QUOTATION -> "QUOTATION"
        }

        headerPaint.textSize = 12f
        val titleWidth = headerPaint.measureText(titleText)
        canvas.drawText(titleText, (PAGE_WIDTH - titleWidth) / 2, y, headerPaint)
        y += 18

        // Invoice Metadata table (2 columns)
        textPaint.textSize = 9f
        val colWidth = CONTENT_WIDTH / 2
        
        // Col 1
        canvas.drawText("Document No: ${invoice.prefix}${invoice.number}", MARGIN, y, textPaint)
        canvas.drawText("Date: ${invoice.date}", MARGIN, y + 12, textPaint)
        if (invoice.dueDate.isNotEmpty() && invoice.type != DocumentType.QUOTATION) {
            canvas.drawText("Due Date: ${invoice.dueDate}", MARGIN, y + 24, textPaint)
        }
        
        // Col 2
        val col2X = MARGIN + colWidth
        canvas.drawText("State of Supply: ${invoice.stateOfSupply}", col2X, y, textPaint)
        canvas.drawText("Reverse Charge: ${if (invoice.reverseCharge) "Yes" else "No"}", col2X, y + 12, textPaint)
        
        y += 38
        drawLine(y)
        y += 15

        // --- BILL TO / CUSTOMER DETAILS ---
        headerPaint.textSize = 10f
        canvas.drawText("BILLED TO (CUSTOMER):", MARGIN, y, headerPaint)
        
        textPaint.textSize = 9f
        var custY = y + 14
        canvas.drawText(invoice.customer.name.ifEmpty { "Customer Name" }, MARGIN, custY, headerPaint)
        custY += 12
        if (invoice.customer.gstin.isNotEmpty()) {
            canvas.drawText("GSTIN: ${invoice.customer.gstin}", MARGIN, custY, textPaint)
            custY += 12
        }
        if (invoice.customer.phone.isNotEmpty() || invoice.customer.email.isNotEmpty()) {
            val custContact = listOfNotNull(
                invoice.customer.phone.takeIf { it.isNotEmpty() }?.let { "Phone: $it" },
                invoice.customer.email.takeIf { it.isNotEmpty() }?.let { "Email: $it" }
            ).joinToString(" | ")
            canvas.drawText(custContact, MARGIN, custY, textPaint)
            custY += 12
        }
        if (invoice.customer.address.isNotEmpty()) {
            y = custY
            y = drawWrappedText("Address: ${invoice.customer.address}", MARGIN, CONTENT_WIDTH - 20, textPaint)
        } else {
            y = custY
        }
        
        y += 10
        drawLine(y, 1.0f)
        y += 15

        // --- PRODUCT TABLE ---
        // Column widths: S.No (25), Description (130), HSN/SAC (50), Qty (30), Rate (50), Disc% (35), Taxable (55), GST%/% (80), Total (60)
        // Total width = 25+130+50+30+50+35+55+80+60 = 515
        val colSNo = 25f
        val colDesc = 130f
        val colHsn = 50f
        val colQty = 30f
        val colRate = 50f
        val colDisc = 35f
        val colTaxable = 55f
        val colGst = 80f
        val colTotal = 60f

        val startX = MARGIN
        val xSNo = startX
        val xDesc = xSNo + colSNo
        val xHsn = xDesc + colDesc
        val xQty = xHsn + colHsn
        val xRate = xQty + colQty
        val xDisc = xRate + colRate
        val xTaxable = xDisc + colDisc
        val xGst = xTaxable + colTaxable
        val xTotal = xGst + colGst

        // Draw Table Header
        headerPaint.textSize = 8.5f
        canvas.drawRect(MARGIN, y - 10, PAGE_WIDTH - MARGIN, y + 12, Paint().apply { color = Color.rgb(245, 245, 245) })
        canvas.drawText("S.No", xSNo + 2, y + 5, headerPaint)
        canvas.drawText("Description", xDesc + 4, y + 5, headerPaint)
        canvas.drawText("HSN/SAC", xHsn + 4, y + 5, headerPaint)
        canvas.drawText("Qty", xQty + 4, y + 5, headerPaint)
        canvas.drawText("Rate", xRate + 4, y + 5, headerPaint)
        canvas.drawText("Disc%", xDisc + 2, y + 5, headerPaint)
        canvas.drawText("Taxable Val", xTaxable + 4, y + 5, headerPaint)
        canvas.drawText("GST", xGst + 4, y + 5, headerPaint)
        canvas.drawText("Total", xTotal + 4, y + 5, headerPaint)
        
        y += 18
        drawLine(y, 1f)
        y += 12

        // Draw Table Rows
        textPaint.textSize = 8f
        var index = 1
        for (item in invoice.products) {
            checkNewPage(30f) // Check space for row

            // Draw line numbers
            canvas.drawText("$index", xSNo + 4, y, textPaint)

            // Draw HSN, Qty, Rate, Disc, Taxable
            canvas.drawText(item.hsnSac, xHsn + 4, y, textPaint)
            canvas.drawText(String.format("%.1f", item.quantity), xQty + 4, y, textPaint)
            canvas.drawText(String.format("%.2f", item.rate), xRate + 4, y, textPaint)
            canvas.drawText(String.format("%.1f%%", item.discountPercent), xDisc + 4, y, textPaint)
            canvas.drawText(String.format("%.2f", item.taxableValue), xTaxable + 4, y, textPaint)

            // Draw GST rate and amount
            val gstStr = if (item.igstRate > 0) {
                "IGST:${item.igstRate}% (Rs.${String.format("%.2f", item.igstAmount)})"
            } else {
                "CGST:${item.cgstRate}%\nSGST:${item.sgstRate}%"
            }
            if (item.igstRate > 0) {
                canvas.drawText(gstStr, xGst + 2, y, textPaint)
            } else {
                canvas.drawText("CGST:${item.cgstRate}% (Rs.${String.format("%.2f", item.cgstAmount)})", xGst + 2, y - 4, textPaint)
                canvas.drawText("SGST:${item.sgstRate}% (Rs.${String.format("%.2f", item.sgstAmount)})", xGst + 2, y + 5, textPaint)
            }

            canvas.drawText(String.format("%.2f", item.totalAmount), xTotal + 4, y, textPaint)

            // Draw Description (might wrap, so draw last and update y)
            val descStartY = y
            val descEndY = drawWrappedText(item.description, xDesc + 4, colDesc - 8, textPaint)
            
            // Adjust y based on description length and GST text height
            val gstTextHeight = if (item.igstRate > 0) 10f else 18f
            y = Math.max(descEndY, descStartY + gstTextHeight) + 8
            
            drawLine(y)
            y += 12
            index++
        }

        // --- BILL SUMMARY / TOTALS ---
        checkNewPage(120f)
        
        val summaryX = PAGE_WIDTH - MARGIN - 200f
        val labelX = summaryX
        val valX = PAGE_WIDTH - MARGIN - 80f
        
        textPaint.textSize = 8.5f
        headerPaint.textSize = 8.5f
        
        canvas.drawText("Sub Total (Taxable):", labelX, y, textPaint)
        canvas.drawText("Rs. ${String.format("%.2f", invoice.subTotal)}", valX, y, textPaint)
        y += 12

        if (invoice.cgstTotal > 0) {
            canvas.drawText("Total CGST:", labelX, y, textPaint)
            canvas.drawText("Rs. ${String.format("%.2f", invoice.cgstTotal)}", valX, y, textPaint)
            y += 12
        }
        if (invoice.sgstTotal > 0) {
            canvas.drawText("Total SGST:", labelX, y, textPaint)
            canvas.drawText("Rs. ${String.format("%.2f", invoice.sgstTotal)}", valX, y, textPaint)
            y += 12
        }
        if (invoice.igstTotal > 0) {
            canvas.drawText("Total IGST:", labelX, y, textPaint)
            canvas.drawText("Rs. ${String.format("%.2f", invoice.igstTotal)}", valX, y, textPaint)
            y += 12
        }
        
        if (Math.abs(invoice.roundOff) > 0.01) {
            canvas.drawText("Round Off:", labelX, y, textPaint)
            canvas.drawText("Rs. ${String.format("%.2f", invoice.roundOff)}", valX, y, textPaint)
            y += 12
        }

        drawLine(y)
        y += 12

        headerPaint.textSize = 9.5f
        canvas.drawText("Grand Total:", labelX, y, headerPaint)
        canvas.drawText("Rs. ${String.format("%.2f", invoice.grandTotal)}", valX, y, headerPaint)
        y += 15

        // Draw Amount in Words
        textPaint.textSize = 8.5f
        val amountInWords = NumberToWords.convert(invoice.grandTotal)
        canvas.drawText("Amount in Words: ", MARGIN, y, headerPaint)
        val oldY = y
        y = drawWrappedText(amountInWords, MARGIN + 85f, PAGE_WIDTH - MARGIN - (MARGIN + 85f), textPaint)
        y = Math.max(y, oldY + 12) + 10
        drawLine(y)
        y += 15

        // --- PAYMENT & BANK DETAILS ---
        checkNewPage(90f)
        val halfWidth = CONTENT_WIDTH / 2
        
        // Left Column: Payment Details
        headerPaint.textSize = 9f
        canvas.drawText("Payment Mode: ${invoice.paymentMode.ifEmpty { "N/A" }}", MARGIN, y, headerPaint)
        canvas.drawText("Status: ${invoice.paymentStatus.name}", MARGIN, y + 12, headerPaint)
        if (invoice.paymentStatus == com.invoice.generator.data.PaymentStatus.PARTIAL) {
            canvas.drawText("Paid: Rs. ${String.format("%.2f", invoice.amountPaid)} | Pending: Rs. ${String.format("%.2f", invoice.grandTotal - invoice.amountPaid)}", MARGIN, y + 24, textPaint)
        }
        
        // Right Column: Bank Details
        val bankX = MARGIN + halfWidth
        if (profile.bankDetails.bankName.isNotEmpty()) {
            canvas.drawText("Bank Details:", bankX, y, headerPaint)
            textPaint.textSize = 8f
            canvas.drawText("Bank Name: ${profile.bankDetails.bankName}", bankX, y + 12, textPaint)
            canvas.drawText("A/C Name: ${profile.bankDetails.accountName}", bankX, y + 22, textPaint)
            canvas.drawText("A/C No: ${profile.bankDetails.accountNumber}", bankX, y + 32, textPaint)
            canvas.drawText("IFSC Code: ${profile.bankDetails.ifsc}", bankX, y + 42, textPaint)
        }
        
        y += 55
        drawLine(y)
        y += 15

        // --- NOTES & TERMS ---
        val notesAndTermsHeight = 40f
        checkNewPage(notesAndTermsHeight)
        
        textPaint.textSize = 7.5f
        var termsY = y
        if (invoice.notes.isNotEmpty()) {
            canvas.drawText("Notes:", MARGIN, termsY, headerPaint)
            termsY = drawWrappedText(invoice.notes, MARGIN, halfWidth - 10, textPaint) + 5
        }
        
        var tcY = y
        if (invoice.terms.isNotEmpty()) {
            canvas.drawText("Terms & Conditions:", bankX, tcY, headerPaint)
            tcY = drawWrappedText(invoice.terms, bankX, halfWidth - 10, textPaint) + 5
        }
        
        y = Math.max(termsY, tcY) + 15

        // --- DECLARATION & SIGNATURE ---
        checkNewPage(50f)
        textPaint.textSize = 8f
        canvas.drawText("Declaration: Certified that the particulars given above are true and correct.", MARGIN, y, textPaint)
        
        headerPaint.textSize = 8.5f
        val sigText = "For ${profile.name.ifEmpty { "Your Business Name" }}"
        val sigWidth = headerPaint.measureText(sigText)
        val sigX = PAGE_WIDTH - MARGIN - sigWidth
        canvas.drawText(sigText, sigX, y + 12, headerPaint)
        
        canvas.drawText("Authorized Signatory", PAGE_WIDTH - MARGIN - headerPaint.measureText("Authorized Signatory"), y + 42, headerPaint)

        pdfDocument.finishPage(page)

        return try {
            outputFile.parentFile?.mkdirs()
            val out = FileOutputStream(outputFile)
            pdfDocument.writeTo(out)
            out.flush()
            out.close()
            pdfDocument.close()
            true
        } catch (e: Exception) {
            e.printStackTrace()
            pdfDocument.close()
            false
        }
    }
}
