package com.invoice.generator

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.core.content.FileProvider
import com.invoice.generator.data.*
import com.invoice.generator.ui.*
import com.invoice.generator.util.PdfGenerator
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

enum class AppScreen {
    Dashboard,
    EditDocument,
    Profile,
    Preview
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            InvoiceAppTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppContent()
                }
            }
        }
    }

    @Composable
    fun AppContent() {
        var currentScreen by remember { mutableStateOf(AppScreen.Dashboard) }
        var profile by remember { mutableStateOf(BusinessProfile()) }
        var documents by remember { mutableStateOf(emptyList<Invoice>()) }
        
        var editingDocument by remember { mutableStateOf<Invoice?>(null) }
        var previewingDocument by remember { mutableStateOf<Invoice?>(null) }

        // Holders for SAF callbacks
        var selectedInvoicesToExport by remember { mutableStateOf<List<Invoice>>(emptyList()) }
        var invoiceToSavePdf by remember { mutableStateOf<Invoice?>(null) }

        // --- SAF Launchers ---

        // CSV Export Launcher
        val csvLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("text/csv")
        ) { uri ->
            if (uri != null && selectedInvoicesToExport.isNotEmpty()) {
                try {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        StorageManager.exportToCsv(out, selectedInvoicesToExport)
                    }
                    Toast.makeText(this, "CSV exported successfully", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "Failed to export CSV: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // PDF Save Launcher
        val savePdfLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/pdf")
        ) { uri ->
            val invoice = invoiceToSavePdf
            if (uri != null && invoice != null) {
                try {
                    val tempFile = File(cacheDir, "temp_invoice.pdf")
                    val success = PdfGenerator.generateInvoicePdf(this, invoice, tempFile)
                    if (success) {
                        contentResolver.openOutputStream(uri)?.use { out ->
                            tempFile.inputStream().copyTo(out)
                        }
                        Toast.makeText(this, "PDF saved successfully", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(this, "Failed to generate PDF", Toast.LENGTH_SHORT).show()
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "Failed to save PDF: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // Backup Launcher
        val backupLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/zip")
        ) { uri ->
            if (uri != null) {
                try {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        StorageManager.backupToZip(this, out)
                    }
                    Toast.makeText(this, "Backup zip saved successfully", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "Failed to save backup: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // Restore Launcher
        val restoreLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri ->
            if (uri != null) {
                try {
                    contentResolver.openInputStream(uri)?.use { input ->
                        val success = StorageManager.restoreFromZip(this, input)
                        if (success) {
                            profile = StorageManager.loadProfile(this)
                            documents = StorageManager.getAllDocuments(this)
                            Toast.makeText(this, "Backup restored successfully", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(this, "Failed to parse backup ZIP", Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "Failed to restore: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }

        // Load data initially
        LaunchedEffect(Unit) {
            profile = StorageManager.loadProfile(this@MainActivity)
            documents = StorageManager.getAllDocuments(this@MainActivity)
        }

        // Navigation Controller
        when (currentScreen) {
            AppScreen.Dashboard -> {
                DashboardScreen(
                    documents = documents,
                    profile = profile,
                    onNavigateToEdit = { doc ->
                        editingDocument = doc
                        currentScreen = AppScreen.EditDocument
                    },
                    onNavigateToProfile = {
                        currentScreen = AppScreen.Profile
                    },
                    onNavigateToPreview = { doc ->
                        previewingDocument = doc
                        currentScreen = AppScreen.Preview
                    },
                    onDeleteInvoices = { ids ->
                        StorageManager.deleteDocuments(this, ids)
                        documents = StorageManager.getAllDocuments(this)
                        Toast.makeText(this, "Deleted ${ids.size} documents", Toast.LENGTH_SHORT).show()
                    },
                    onDuplicateInvoice = { doc ->
                        val nextNum = StorageManager.getNextInvoiceNumber(this, doc.type, doc.prefix)
                        val duplicated = doc.copy(
                            id = UUID.randomUUID().toString(),
                            number = nextNum,
                            date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                        )
                        StorageManager.saveDocument(this, duplicated)
                        documents = StorageManager.getAllDocuments(this)
                        Toast.makeText(this, "Invoice duplicated", Toast.LENGTH_SHORT).show()
                    },
                    onExportCsv = { selected ->
                        selectedInvoicesToExport = selected
                        csvLauncher.launch("invoice_summary_${SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())}.csv")
                    },
                    onBackupZip = {
                        backupLauncher.launch("invoice_backup_${SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())}.zip")
                    },
                    onRestoreZip = {
                        restoreLauncher.launch(arrayOf("application/zip"))
                    }
                )
            }
            AppScreen.EditDocument -> {
                EditDocumentScreen(
                    initialInvoice = editingDocument,
                    profile = profile,
                    onSave = { doc ->
                        StorageManager.saveDocument(this, doc)
                        documents = StorageManager.getAllDocuments(this)
                        previewingDocument = doc
                        currentScreen = AppScreen.Preview
                    },
                    onCancel = {
                        currentScreen = AppScreen.Dashboard
                    }
                )
            }
            AppScreen.Profile -> {
                ProfileScreen(
                    initialProfile = profile,
                    onSave = { updatedProfile, newLogoUri ->
                        var logoPath = updatedProfile.logoPath
                        if (newLogoUri != null) {
                            logoPath = StorageManager.saveLogo(this, newLogoUri)
                        }
                        val finalProfile = updatedProfile.copy(logoPath = logoPath)
                        StorageManager.saveProfile(this, finalProfile)
                        profile = finalProfile
                        Toast.makeText(this, "Profile saved", Toast.LENGTH_SHORT).show()
                        currentScreen = AppScreen.Dashboard
                    },
                    onCancel = {
                        currentScreen = AppScreen.Dashboard
                    }
                )
            }
            AppScreen.Preview -> {
                val doc = previewingDocument
                if (doc != null) {
                    PreviewScreen(
                        invoice = doc,
                        onSavePdf = {
                            invoiceToSavePdf = doc
                            savePdfLauncher.launch("invoice_${doc.prefix}${doc.number}.pdf")
                        },
                        onSharePdf = {
                            shareInvoicePdf(doc)
                        },
                        onBack = {
                            currentScreen = AppScreen.Dashboard
                        }
                    )
                } else {
                    currentScreen = AppScreen.Dashboard
                }
            }
        }
    }

    private fun shareInvoicePdf(invoice: Invoice) {
        try {
            val pdfDir = File(cacheDir, "pdfs")
            if (!pdfDir.exists()) {
                pdfDir.mkdirs()
            }
            val pdfFile = File(pdfDir, "invoice_${invoice.prefix}${invoice.number}.pdf")
            val success = PdfGenerator.generateInvoicePdf(this, invoice, pdfFile)
            if (success) {
                val uri = FileProvider.getUriForFile(
                    this,
                    "com.invoice.generator.fileprovider",
                    pdfFile
                )
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(intent, "Share Invoice PDF"))
            } else {
                Toast.makeText(this, "Failed to generate PDF for sharing", Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Error sharing PDF: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }
}
