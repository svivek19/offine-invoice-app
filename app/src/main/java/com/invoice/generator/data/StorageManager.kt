package com.invoice.generator.data

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.*
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object StorageManager {
    private const val PROFILE_FILE = "profile.json"
    private const val LOGO_FILE = "logo.png"
    private const val DOCS_DIR = "documents"

    // --- Profile Management ---

    fun saveProfile(context: Context, profile: BusinessProfile) {
        val file = File(context.filesDir, PROFILE_FILE)
        try {
            val jsonStr = profile.toJsonObject().toString(4)
            FileWriter(file).use { it.write(jsonStr) }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun loadProfile(context: Context): BusinessProfile {
        val file = File(context.filesDir, PROFILE_FILE)
        if (!file.exists()) return BusinessProfile()
        return try {
            val jsonStr = file.readText()
            BusinessProfile.fromJsonObject(JSONObject(jsonStr))
        } catch (e: Exception) {
            e.printStackTrace()
            BusinessProfile()
        }
    }

    fun saveLogo(context: Context, uri: Uri): String {
        val logoFile = File(context.filesDir, LOGO_FILE)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(logoFile).use { output ->
                    input.copyTo(output)
                }
            }
            return logoFile.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
        }
        return ""
    }

    fun deleteLogo(context: Context) {
        val logoFile = File(context.filesDir, LOGO_FILE)
        if (logoFile.exists()) {
            logoFile.delete()
        }
    }

    fun getLogoFile(context: Context): File? {
        val logoFile = File(context.filesDir, LOGO_FILE)
        return if (logoFile.exists()) logoFile else null
    }

    // --- Invoice & Quotation Management ---

    private fun getDocsDir(context: Context): File {
        val dir = File(context.filesDir, DOCS_DIR)
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun saveDocument(context: Context, invoice: Invoice) {
        val dir = getDocsDir(context)
        val file = File(dir, "${invoice.id}.json")
        try {
            val jsonStr = invoice.toJsonObject().toString(4)
            FileWriter(file).use { it.write(jsonStr) }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun getDocument(context: Context, id: String): Invoice? {
        val dir = getDocsDir(context)
        val file = File(dir, "$id.json")
        if (!file.exists()) return null
        return try {
            val jsonStr = file.readText()
            Invoice.fromJsonObject(JSONObject(jsonStr))
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun deleteDocuments(context: Context, ids: List<String>) {
        val dir = getDocsDir(context)
        for (id in ids) {
            val file = File(dir, "$id.json")
            if (file.exists()) {
                file.delete()
            }
        }
    }

    fun getAllDocuments(context: Context): List<Invoice> {
        val dir = getDocsDir(context)
        val files = dir.listFiles { _, name -> name.endsWith(".json") } ?: return emptyList()
        val list = mutableListOf<Invoice>()
        for (file in files) {
            try {
                val jsonStr = file.readText()
                list.add(Invoice.fromJsonObject(JSONObject(jsonStr)))
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        // Sort by date descending, then number descending
        return list.sortedWith(compareByDescending<Invoice> { it.date }.thenByDescending { it.number })
    }

    fun getNextInvoiceNumber(context: Context, type: DocumentType, prefix: String): String {
        val docs = getAllDocuments(context).filter { it.type == type && it.prefix == prefix }
        var maxNum = 0
        for (doc in docs) {
            val numStr = doc.number
            // Try to extract numerical suffix
            val suffix = numStr.filter { it.isDigit() }
            if (suffix.isNotEmpty()) {
                try {
                    val num = suffix.toInt()
                    if (num > maxNum) {
                        maxNum = num
                    }
                } catch (e: Exception) {
                    // Ignore parsing error
                }
            }
        }
        val nextNum = maxNum + 1
        // Maintain format padding if possible, e.g. "0001"
        return String.format("%04d", nextNum)
    }

    // --- CSV Export ---

    fun exportToCsv(out: OutputStream, invoices: List<Invoice>) {
        val writer = BufferedWriter(OutputStreamWriter(out))
        try {
            writer.write("Document Type,Document No,Prefix,Date,Due Date,Customer Name,Customer GSTIN,Subtotal (Rs),CGST (Rs),SGST (Rs),IGST (Rs),Total Tax (Rs),Round Off (Rs),Grand Total (Rs),Paid Amount (Rs),Payment Mode,Payment Status,State of Supply,Reverse Charge\n")
            for (inv in invoices) {
                val csvRow = StringBuilder()
                csvRow.append("\"${inv.type.name.replace("_", " ")}\",")
                csvRow.append("\"${inv.number}\",")
                csvRow.append("\"${inv.prefix}\",")
                csvRow.append("\"${inv.date}\",")
                csvRow.append("\"${inv.dueDate}\",")
                csvRow.append("\"${inv.customer.name.replace("\"", "\"\"")}\",")
                csvRow.append("\"${inv.customer.gstin}\",")
                csvRow.append(String.format("%.2f,", inv.subTotal))
                csvRow.append(String.format("%.2f,", inv.cgstTotal))
                csvRow.append(String.format("%.2f,", inv.sgstTotal))
                csvRow.append(String.format("%.2f,", inv.igstTotal))
                csvRow.append(String.format("%.2f,", inv.totalTax))
                csvRow.append(String.format("%.2f,", inv.roundOff))
                csvRow.append(String.format("%.2f,", inv.grandTotal))
                csvRow.append(String.format("%.2f,", inv.amountPaid))
                csvRow.append("\"${inv.paymentMode}\",")
                csvRow.append("\"${inv.paymentStatus.name}\",")
                csvRow.append("\"${inv.stateOfSupply}\",")
                csvRow.append("${inv.reverseCharge}\n")
                writer.write(csvRow.toString())
            }
            writer.flush()
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            try { writer.close() } catch (e: Exception) {}
        }
    }

    // --- Bulk Export / Backup to ZIP ---

    fun backupToZip(context: Context, out: OutputStream, selectedIds: List<String>? = null) {
        val zipOut = ZipOutputStream(out)
        try {
            val profileFile = File(context.filesDir, PROFILE_FILE)
            if (profileFile.exists() && selectedIds == null) {
                addFileToZip(zipOut, profileFile, PROFILE_FILE)
            }
            val logoFile = File(context.filesDir, LOGO_FILE)
            if (logoFile.exists() && selectedIds == null) {
                addFileToZip(zipOut, logoFile, LOGO_FILE)
            }

            val docsDir = getDocsDir(context)
            val files = docsDir.listFiles { _, name -> name.endsWith(".json") } ?: emptyArray()
            for (file in files) {
                val docId = file.nameWithoutExtension
                if (selectedIds == null || selectedIds.contains(docId)) {
                    // Place document json under documents/ path inside zip
                    addFileToZip(zipOut, file, "$DOCS_DIR/${file.name}")
                }
            }
            zipOut.finish()
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            try { zipOut.close() } catch (e: Exception) {}
        }
    }

    private fun addFileToZip(zipOut: ZipOutputStream, file: File, zipPath: String) {
        val entry = ZipEntry(zipPath)
        zipOut.putNextEntry(entry)
        FileInputStream(file).use { input ->
            input.copyTo(zipOut)
        }
        zipOut.closeEntry()
    }

    // --- Restore from ZIP ---

    fun restoreFromZip(context: Context, inputStream: InputStream): Boolean {
        val zipIn = ZipInputStream(inputStream)
        val buffer = ByteArray(1024)
        var entry: ZipEntry? = zipIn.nextEntry
        try {
            // Ensure docs dir is created
            val docsDir = getDocsDir(context)
            
            while (entry != null) {
                val name = entry.name
                if (name == PROFILE_FILE) {
                    val file = File(context.filesDir, PROFILE_FILE)
                    FileOutputStream(file).use { out ->
                        zipIn.copyTo(out)
                    }
                } else if (name == LOGO_FILE) {
                    val file = File(context.filesDir, LOGO_FILE)
                    FileOutputStream(file).use { out ->
                        zipIn.copyTo(out)
                    }
                } else if (name.startsWith("$DOCS_DIR/")) {
                    val fileName = name.substring(DOCS_DIR.length + 1)
                    if (fileName.isNotEmpty()) {
                        val file = File(docsDir, fileName)
                        FileOutputStream(file).use { out ->
                            zipIn.copyTo(out)
                        }
                    }
                }
                zipIn.closeEntry()
                entry = zipIn.nextEntry
            }
            return true
        } catch (e: Exception) {
            e.printStackTrace()
            return false
        } finally {
            try { zipIn.close() } catch (e: Exception) {}
        }
    }
}
