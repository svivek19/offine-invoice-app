package com.invoice.generator.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.invoice.generator.data.*
import com.invoice.generator.util.NumberToWords
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

// --- DASHBOARD SCREEN ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    documents: List<Invoice>,
    profile: BusinessProfile,
    onNavigateToEdit: (Invoice?) -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToPreview: (Invoice) -> Unit,
    onDeleteInvoices: (List<String>) -> Unit,
    onDuplicateInvoice: (Invoice) -> Unit,
    onExportCsv: (List<Invoice>) -> Unit,
    onBackupZip: () -> Unit,
    onRestoreZip: () -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var selectedTypeFilter by remember { mutableStateOf<DocumentType?>(null) }
    var selectedIds by remember { mutableStateOf(setOf<String>()) }
    var selectMode by remember { mutableStateOf(false) }

    val filteredDocs = remember(documents, searchQuery, selectedTypeFilter) {
        documents.filter { doc ->
            val matchesSearch = doc.number.contains(searchQuery, ignoreCase = true) ||
                    doc.prefix.contains(searchQuery, ignoreCase = true) ||
                    doc.customer.name.contains(searchQuery, ignoreCase = true)
            val matchesType = selectedTypeFilter == null || doc.type == selectedTypeFilter
            matchesSearch && matchesType
        }
    }

    // Stats calculations
    val totalRevenue = remember(documents) {
        documents.filter { it.type == DocumentType.INVOICE || it.type == DocumentType.ADVANCE_INVOICE }
            .sumOf { it.grandTotal }
    }
    val totalPaid = remember(documents) {
        documents.filter { it.type == DocumentType.INVOICE || it.type == DocumentType.ADVANCE_INVOICE }
            .sumOf { if (it.paymentStatus == PaymentStatus.PAID) it.grandTotal else if (it.paymentStatus == PaymentStatus.PARTIAL) it.amountPaid else 0.0 }
    }
    val totalPending = remember(documents) {
        documents.filter { it.type == DocumentType.INVOICE || it.type == DocumentType.ADVANCE_INVOICE }
            .sumOf { if (it.paymentStatus == PaymentStatus.PENDING) it.grandTotal else if (it.paymentStatus == PaymentStatus.PARTIAL) (it.grandTotal - it.amountPaid) else 0.0 }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Offline Invoice Generator", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = onNavigateToProfile) {
                        Icon(Icons.Default.AccountBox, contentDescription = "Business Profile")
                    }
                    IconButton(onClick = onBackupZip) {
                        Icon(Icons.Default.Share, contentDescription = "Backup ZIP")
                    }
                    IconButton(onClick = onRestoreZip) {
                        Icon(Icons.Default.Refresh, contentDescription = "Restore Backup")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        floatingActionButton = {
            if (!selectMode) {
                FloatingActionButton(
                    onClick = { onNavigateToEdit(null) },
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(Icons.Default.Add, contentDescription = "New Document", tint = Color.White)
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            // Summary Cards row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatsCard("Sales", "₹${formatAmount(totalRevenue)}", Modifier.weight(1f), MaterialTheme.colorScheme.primaryContainer)
                StatsCard("Paid", "₹${formatAmount(totalPaid)}", Modifier.weight(1f), Color(0xFFD1FAE5))
                StatsCard("Pending", "₹${formatAmount(totalPending)}", Modifier.weight(1f), Color(0xFFFEE2E2))
            }

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search by No. or Customer") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                shape = RoundedCornerShape(10.dp)
            )

            // Tabs for Document Types
            ScrollableTabRow(
                selectedTabIndex = when (selectedTypeFilter) {
                    null -> 0
                    DocumentType.INVOICE -> 1
                    DocumentType.ADVANCE_INVOICE -> 2
                    DocumentType.PROFORMA_INVOICE -> 3
                    DocumentType.QUOTATION -> 4
                },
                edgePadding = 0.dp,
                modifier = Modifier.padding(bottom = 12.dp)
            ) {
                Tab(selected = selectedTypeFilter == null, onClick = { selectedTypeFilter = null }) {
                    Text("All", modifier = Modifier.padding(12.dp), fontSize = 13.sp)
                }
                Tab(selected = selectedTypeFilter == DocumentType.INVOICE, onClick = { selectedTypeFilter = DocumentType.INVOICE }) {
                    Text("Invoice", modifier = Modifier.padding(12.dp), fontSize = 13.sp)
                }
                Tab(selected = selectedTypeFilter == DocumentType.ADVANCE_INVOICE, onClick = { selectedTypeFilter = DocumentType.ADVANCE_INVOICE }) {
                    Text("Advance", modifier = Modifier.padding(12.dp), fontSize = 13.sp)
                }
                Tab(selected = selectedTypeFilter == DocumentType.PROFORMA_INVOICE, onClick = { selectedTypeFilter = DocumentType.PROFORMA_INVOICE }) {
                    Text("Proforma", modifier = Modifier.padding(12.dp), fontSize = 13.sp)
                }
                Tab(selected = selectedTypeFilter == DocumentType.QUOTATION, onClick = { selectedTypeFilter = DocumentType.QUOTATION }) {
                    Text("Quotation", modifier = Modifier.padding(12.dp), fontSize = 13.sp)
                }
            }

            // Multi-select bulk options
            if (selectMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp))
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("${selectedIds.size} Selected", fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = {
                            val selectedDocs = documents.filter { selectedIds.contains(it.id) }
                            onExportCsv(selectedDocs)
                        }) {
                            Icon(Icons.Default.List, contentDescription = "Export CSV", tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = {
                            onDeleteInvoices(selectedIds.toList())
                            selectedIds = emptySet()
                            selectMode = false
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Selected", tint = MaterialTheme.colorScheme.error)
                        }
                        IconButton(onClick = {
                            selectedIds = emptySet()
                            selectMode = false
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            } else if (filteredDocs.isNotEmpty()) {
                // Option to export all filtered to CSV
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = { onExportCsv(filteredDocs) }) {
                        Icon(Icons.Default.List, contentDescription = "Export All CSV", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Export Filtered CSV")
                    }
                }
            }

            if (filteredDocs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No documents found. Tap '+' to create one.", color = Color.Gray, textAlign = TextAlign.Center)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredDocs, key = { it.id }) { doc ->
                        DocumentRow(
                            invoice = doc,
                            isSelected = selectedIds.contains(doc.id),
                            selectMode = selectMode,
                            onToggleSelect = {
                                selectedIds = if (selectedIds.contains(doc.id)) {
                                    selectedIds - doc.id
                                } else {
                                    selectedIds + doc.id
                                }
                                if (selectedIds.isEmpty()) {
                                    selectMode = false
                                }
                            },
                            onLongClick = {
                                selectMode = true
                                selectedIds = setOf(doc.id)
                            },
                            onClick = {
                                if (selectMode) {
                                    selectedIds = if (selectedIds.contains(doc.id)) {
                                        selectedIds - doc.id
                                    } else {
                                        selectedIds + doc.id
                                    }
                                    if (selectedIds.isEmpty()) {
                                        selectMode = false
                                    }
                                } else {
                                    onNavigateToPreview(doc)
                                }
                            },
                            onEdit = { onNavigateToEdit(doc) },
                            onDuplicate = { onDuplicateInvoice(doc) },
                            onConvertToInvoice = {
                                if (doc.type == DocumentType.QUOTATION || doc.type == DocumentType.PROFORMA_INVOICE) {
                                    val converted = doc.copy(
                                        id = UUID.randomUUID().toString(),
                                        type = DocumentType.INVOICE,
                                        number = "", // Let it auto-generate in editor
                                        prefix = "INV-",
                                        date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                                    )
                                    onNavigateToEdit(converted)
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun StatsCard(label: String, value: String, modifier: Modifier, containerColor: Color) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Black)
        }
    }
}

@Composable
fun DocumentRow(
    invoice: Invoice,
    isSelected: Boolean,
    selectMode: Boolean,
    onToggleSelect: () -> Unit,
    onLongClick: () -> Unit,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDuplicate: () -> Unit,
    onConvertToInvoice: () -> Unit
) {
    var expandedMenu by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .border(
                1.dp,
                if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                RoundedCornerShape(8.dp)
            ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selectMode) {
                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() })
                Spacer(modifier = Modifier.width(8.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${invoice.prefix}${invoice.number}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    DocumentBadge(invoice.type)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(invoice.customer.name.ifEmpty { "No Customer" }, fontSize = 13.sp, color = Color.DarkGray)
                Text("Date: ${invoice.date}", fontSize = 12.sp, color = Color.Gray)
            }

            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.padding(start = 8.dp)
            ) {
                Text(
                    "₹${formatAmount(invoice.grandTotal)}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                StatusBadge(invoice.paymentStatus)
            }

            if (!selectMode) {
                Box {
                    IconButton(onClick = { expandedMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Actions")
                    }
                    DropdownMenu(expanded = expandedMenu, onDismissRequest = { expandedMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Edit") },
                            onClick = {
                                expandedMenu = false
                                onEdit()
                            },
                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = "Edit") }
                        )
                        DropdownMenuItem(
                            text = { Text("Duplicate") },
                            onClick = {
                                expandedMenu = false
                                onDuplicate()
                            },
                            leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = "Duplicate") }
                        )
                        if (invoice.type == DocumentType.QUOTATION || invoice.type == DocumentType.PROFORMA_INVOICE) {
                            DropdownMenuItem(
                                text = { Text("Convert to Tax Invoice") },
                                onClick = {
                                    expandedMenu = false
                                    onConvertToInvoice()
                                },
                                leadingIcon = { Icon(Icons.Default.Check, contentDescription = "Convert") }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DocumentBadge(type: DocumentType) {
    val (text, color) = when (type) {
        DocumentType.INVOICE -> "Tax Invoice" to MaterialTheme.colorScheme.primary
        DocumentType.ADVANCE_INVOICE -> "Advance" to MaterialTheme.colorScheme.tertiary
        DocumentType.PROFORMA_INVOICE -> "Proforma" to MaterialTheme.colorScheme.secondary
        DocumentType.QUOTATION -> "Quotation" to Color(0xFFD97706)
    }

    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun StatusBadge(status: PaymentStatus) {
    val (text, color, bgColor) = when (status) {
        PaymentStatus.PAID -> Triple("Paid", Color(0xFF047857), Color(0xFFD1FAE5))
        PaymentStatus.PENDING -> Triple("Pending", Color(0xFFB91C1C), Color(0xFFFEE2E2))
        PaymentStatus.PARTIAL -> Triple("Partial", Color(0xFFB45309), Color(0xFFFEF3C7))
    }

    Box(
        modifier = Modifier
            .background(bgColor, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

// --- EDIT DOCUMENT SCREEN ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditDocumentScreen(
    initialInvoice: Invoice?,
    profile: BusinessProfile,
    onSave: (Invoice) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    var docType by remember { mutableStateOf(initialInvoice?.type ?: DocumentType.INVOICE) }
    var prefix by remember { mutableStateOf(initialInvoice?.prefix ?: when (docType) {
        DocumentType.INVOICE -> "INV-"
        DocumentType.ADVANCE_INVOICE -> "ADV-"
        DocumentType.PROFORMA_INVOICE -> "PRO-"
        DocumentType.QUOTATION -> "QT-"
    }) }
    var number by remember { mutableStateOf(initialInvoice?.number ?: "") }
    var date by remember { mutableStateOf(initialInvoice?.date ?: SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())) }
    var dueDate by remember { mutableStateOf(initialInvoice?.dueDate ?: "") }
    var stateOfSupply by remember { mutableStateOf(initialInvoice?.stateOfSupply ?: profile.bankDetails.branch.ifEmpty { "State Name" }) }
    var reverseCharge by remember { mutableStateOf(initialInvoice?.reverseCharge ?: false) }

    // Customer
    var custName by remember { mutableStateOf(initialInvoice?.customer?.name ?: "") }
    var custGstin by remember { mutableStateOf(initialInvoice?.customer?.gstin ?: "") }
    var custAddress by remember { mutableStateOf(initialInvoice?.customer?.address ?: "") }
    var custPhone by remember { mutableStateOf(initialInvoice?.customer?.phone ?: "") }
    var custEmail by remember { mutableStateOf(initialInvoice?.customer?.email ?: "") }
    var custState by remember { mutableStateOf(initialInvoice?.customer?.state ?: "") }

    // Products
    var productsList by remember { mutableStateOf(initialInvoice?.products ?: emptyList()) }

    // Payment
    var paymentMode by remember { mutableStateOf(initialInvoice?.paymentMode ?: "Bank Transfer") }
    var paymentStatus by remember { mutableStateOf(initialInvoice?.paymentStatus ?: PaymentStatus.PENDING) }
    var amountPaidStr by remember { mutableStateOf(initialInvoice?.amountPaid?.toString() ?: "0.0") }

    // Notes
    var notes by remember { mutableStateOf(initialInvoice?.notes ?: "") }
    var terms by remember { mutableStateOf(initialInvoice?.terms ?: "1. Interest @ 18% p.a. will be charged if payment is not received within due date.\n2. Subject to local jurisdiction.") }

    var showProductDialog by remember { mutableStateOf(false) }
    var editingProductIndex by remember { mutableStateOf<Int?>(null) }
    var productToEdit by remember { mutableStateOf(ProductItem()) }

    // Fetch next number if blank and it's a new document
    LaunchedEffect(docType, prefix) {
        if (initialInvoice == null && number.isBlank()) {
            number = StorageManager.getNextInvoiceNumber(context, docType, prefix)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (initialInvoice == null) "Create Document" else "Edit Document") },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        if (number.isBlank()) {
                            Toast.makeText(context, "Document number is required", Toast.LENGTH_SHORT).show()
                            return@IconButton
                        }
                        if (custName.isBlank()) {
                            Toast.makeText(context, "Customer name is required", Toast.LENGTH_SHORT).show()
                            return@IconButton
                        }
                        if (productsList.isEmpty()) {
                            Toast.makeText(context, "Add at least one product", Toast.LENGTH_SHORT).show()
                            return@IconButton
                        }

                        val invoice = Invoice(
                            id = initialInvoice?.id ?: UUID.randomUUID().toString(),
                            number = number,
                            prefix = prefix,
                            date = date,
                            dueDate = dueDate,
                            type = docType,
                            customer = Customer(custName, custGstin, custAddress, custPhone, custEmail, custState),
                            products = productsList,
                            paymentMode = paymentMode,
                            paymentStatus = paymentStatus,
                            notes = notes,
                            terms = terms,
                            stateOfSupply = stateOfSupply,
                            reverseCharge = reverseCharge,
                            amountPaid = amountPaidStr.toDoubleOrNull() ?: 0.0
                        )
                        onSave(invoice)
                    }) {
                        Icon(Icons.Default.Check, contentDescription = "Save")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Document type selector
            Text("Document Type", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DocumentType.values().forEach { type ->
                    val isSelected = docType == type
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .background(
                                if (isSelected) MaterialTheme.colorScheme.primary else Color.LightGray.copy(alpha = 0.2f),
                                RoundedCornerShape(8.dp)
                            )
                            .clickable {
                                docType = type
                                prefix = when (type) {
                                    DocumentType.INVOICE -> "INV-"
                                    DocumentType.ADVANCE_INVOICE -> "ADV-"
                                    DocumentType.PROFORMA_INVOICE -> "PRO-"
                                    DocumentType.QUOTATION -> "QT-"
                                }
                                number = "" // Force recalculate
                            }
                            .padding(8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when (type) {
                                DocumentType.INVOICE -> "Invoice"
                                DocumentType.ADVANCE_INVOICE -> "Advance"
                                DocumentType.PROFORMA_INVOICE -> "Proforma"
                                DocumentType.QUOTATION -> "Quotation"
                            },
                            color = if (isSelected) Color.White else Color.Black,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Prefix and Number
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = prefix,
                    onValueChange = { prefix = it },
                    label = { Text("Prefix") },
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it },
                    label = { Text("Document No") },
                    modifier = Modifier.weight(2f)
                )
            }

            // Dates
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it },
                    label = { Text("Date (YYYY-MM-DD)") },
                    modifier = Modifier.weight(1f)
                )
                if (docType != DocumentType.QUOTATION) {
                    OutlinedTextField(
                        value = dueDate,
                        onValueChange = { dueDate = it },
                        label = { Text("Due Date (Optional)") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // GST specific details
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = stateOfSupply,
                    onValueChange = { stateOfSupply = it },
                    label = { Text("State of Supply") },
                    modifier = Modifier.weight(1f)
                )
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    Text("Reverse Charge", fontSize = 12.sp)
                    Checkbox(checked = reverseCharge, onCheckedChange = { reverseCharge = it })
                }
            }

            Divider()

            // Customer Details
            Text("Customer Details", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            OutlinedTextField(
                value = custName,
                onValueChange = { custName = it },
                label = { Text("Customer Name *") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = custGstin,
                onValueChange = { custGstin = it },
                label = { Text("GSTIN (Optional)") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = custAddress,
                onValueChange = { custAddress = it },
                label = { Text("Address") },
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = custPhone,
                    onValueChange = { custPhone = it },
                    label = { Text("Phone") },
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )
                OutlinedTextField(
                    value = custState,
                    onValueChange = { custState = it },
                    label = { Text("Customer State") },
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = custEmail,
                onValueChange = { custEmail = it },
                label = { Text("Email") },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
            )

            Divider()

            // Products list
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Products & Services", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Button(onClick = {
                    editingProductIndex = null
                    // Suggest tax based on state
                    val sameState = custState.equals(profile.address.substringAfterLast(" ").trim(), ignoreCase = true) || custState.isBlank()
                    productToEdit = ProductItem(
                        cgstRate = if (sameState) 9.0 else 0.0,
                        sgstRate = if (sameState) 9.0 else 0.0,
                        igstRate = if (!sameState) 18.0 else 0.0
                    )
                    showProductDialog = true
                }) {
                    Icon(Icons.Default.Add, contentDescription = "Add Item")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Item")
                }
            }

            if (productsList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.LightGray.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("No items added yet.", color = Color.Gray)
                }
            } else {
                productsList.forEachIndexed { idx, item ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(12.dp)
                                .fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.description, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("HSN: ${item.hsnSac} | Qty: ${item.quantity} | Rate: ₹${formatAmount(item.rate)}", fontSize = 11.sp, color = Color.DarkGray)
                                val gstLabel = if (item.igstRate > 0) "IGST: ${item.igstRate}%" else "CGST: ${item.cgstRate}% + SGST: ${item.sgstRate}%"
                                Text("Disc: ${item.discountPercent}% | $gstLabel", fontSize = 11.sp, color = Color.DarkGray)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("₹${formatAmount(item.totalAmount)}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Row {
                                    IconButton(
                                        onClick = {
                                            editingProductIndex = idx
                                            productToEdit = item
                                            showProductDialog = true
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit Item", modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    IconButton(
                                        onClick = {
                                            productsList = productsList.toMutableList().apply { removeAt(idx) }
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete Item", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Divider()

            // Payment mode & status
            if (docType != DocumentType.QUOTATION) {
                Text("Payment Details", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = paymentMode,
                        onValueChange = { paymentMode = it },
                        label = { Text("Payment Mode") },
                        modifier = Modifier.weight(1f)
                    )
                    
                    var expandedStatus by remember { mutableStateOf(false) }
                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedTextField(
                            value = when (paymentStatus) {
                                PaymentStatus.PAID -> "Paid"
                                PaymentStatus.PENDING -> "Pending"
                                PaymentStatus.PARTIAL -> "Partial"
                            },
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Status") },
                            trailingIcon = {
                                IconButton(onClick = { expandedStatus = true }) {
                                    Icon(Icons.Default.ArrowDropDown, contentDescription = "Select")
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        DropdownMenu(expanded = expandedStatus, onDismissRequest = { expandedStatus = false }) {
                            DropdownMenuItem(text = { Text("Paid") }, onClick = { paymentStatus = PaymentStatus.PAID; expandedStatus = false })
                            DropdownMenuItem(text = { Text("Pending") }, onClick = { paymentStatus = PaymentStatus.PENDING; expandedStatus = false })
                            DropdownMenuItem(text = { Text("Partial") }, onClick = { paymentStatus = PaymentStatus.PARTIAL; expandedStatus = false })
                        }
                    }
                }

                if (paymentStatus == PaymentStatus.PARTIAL) {
                    OutlinedTextField(
                        value = amountPaidStr,
                        onValueChange = { amountPaidStr = it },
                        label = { Text("Amount Paid (₹)") },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
            }

            // Notes and terms
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (Optional)") },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3
            )

            OutlinedTextField(
                value = terms,
                onValueChange = { terms = it },
                label = { Text("Terms & Conditions") },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 5
            )

            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    // Add/Edit Product Dialog
    if (showProductDialog) {
        ProductDialog(
            item = productToEdit,
            onDismiss = { showProductDialog = false },
            onConfirm = { addedItem ->
                if (editingProductIndex == null) {
                    productsList = productsList + addedItem
                } else {
                    productsList = productsList.toMutableList().apply {
                        set(editingProductIndex!!, addedItem)
                    }
                }
                showProductDialog = false
            }
        )
    }
}

@Composable
fun ProductDialog(
    item: ProductItem,
    onDismiss: () -> Unit,
    onConfirm: (ProductItem) -> Unit
) {
    var desc by remember { mutableStateOf(item.description) }
    var hsn by remember { mutableStateOf(item.hsnSac) }
    var qtyStr by remember { mutableStateOf(if (item.quantity > 0) item.quantity.toString() else "1") }
    var rateStr by remember { mutableStateOf(if (item.rate > 0) item.rate.toString() else "") }
    var discStr by remember { mutableStateOf(item.discountPercent.toString()) }
    var cgstStr by remember { mutableStateOf(item.cgstRate.toString()) }
    var sgstStr by remember { mutableStateOf(item.sgstRate.toString()) }
    var igstStr by remember { mutableStateOf(item.igstRate.toString()) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Product / Service Info",
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
                
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text("Description *") },
                    modifier = Modifier.fillMaxWidth()
                )
                
                OutlinedTextField(
                    value = hsn,
                    onValueChange = { hsn = it },
                    label = { Text("HSN / SAC Code") },
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyStr,
                        onValueChange = { qtyStr = it },
                        label = { Text("Qty") },
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = rateStr,
                        onValueChange = { rateStr = it },
                        label = { Text("Rate (₹) *") },
                        modifier = Modifier.weight(2f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }

                OutlinedTextField(
                    value = discStr,
                    onValueChange = { discStr = it },
                    label = { Text("Discount (%)") },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cgstStr,
                        onValueChange = {
                            cgstStr = it
                            if (it.toDoubleOrNull() ?: 0.0 > 0) igstStr = "0.0"
                        },
                        label = { Text("CGST %") },
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = sgstStr,
                        onValueChange = {
                            sgstStr = it
                            if (it.toDoubleOrNull() ?: 0.0 > 0) igstStr = "0.0"
                        },
                        label = { Text("SGST %") },
                        modifier = Modifier.weight(1f),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }

                OutlinedTextField(
                    value = igstStr,
                    onValueChange = {
                        igstStr = it
                        if (it.toDoubleOrNull() ?: 0.0 > 0) {
                            cgstStr = "0.0"
                            sgstStr = "0.0"
                        }
                    },
                    label = { Text("IGST %") },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(onClick = {
                        if (desc.isBlank() || rateStr.isBlank()) return@Button
                        
                        onConfirm(
                            ProductItem(
                                description = desc,
                                hsnSac = hsn,
                                quantity = qtyStr.toDoubleOrNull() ?: 1.0,
                                rate = rateStr.toDoubleOrNull() ?: 0.0,
                                discountPercent = discStr.toDoubleOrNull() ?: 0.0,
                                cgstRate = cgstStr.toDoubleOrNull() ?: 0.0,
                                sgstRate = sgstStr.toDoubleOrNull() ?: 0.0,
                                igstRate = igstStr.toDoubleOrNull() ?: 0.0
                            )
                        )
                    }) {
                        Text("Confirm")
                    }
                }
            }
        }
    }
}

// --- PROFILE SCREEN ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    initialProfile: BusinessProfile,
    onSave: (BusinessProfile, Uri?) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(initialProfile.name) }
    var gstin by remember { mutableStateOf(initialProfile.gstin) }
    var address by remember { mutableStateOf(initialProfile.address) }
    var phone by remember { mutableStateOf(initialProfile.phone) }
    var email by remember { mutableStateOf(initialProfile.email) }
    var logoUri by remember { mutableStateOf<Uri?>(null) }
    var logoPath by remember { mutableStateOf(initialProfile.logoPath) }

    // Bank Details
    var bankName by remember { mutableStateOf(initialProfile.bankDetails.bankName) }
    var accountName by remember { mutableStateOf(initialProfile.bankDetails.accountName) }
    var accountNumber by remember { mutableStateOf(initialProfile.bankDetails.accountNumber) }
    var ifsc by remember { mutableStateOf(initialProfile.bankDetails.ifsc) }
    var branch by remember { mutableStateOf(initialProfile.bankDetails.branch) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            logoUri = uri
            logoPath = "" // Will be overwritten when saving
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Business Profile") },
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        if (name.isBlank()) {
                            Toast.makeText(context, "Business name is required", Toast.LENGTH_SHORT).show()
                            return@IconButton
                        }

                        val updatedProfile = BusinessProfile(
                            name = name,
                            gstin = gstin,
                            address = address,
                            phone = phone,
                            email = email,
                            logoPath = logoPath,
                            bankDetails = BankDetails(bankName, accountName, accountNumber, ifsc, branch)
                        )
                        onSave(updatedProfile, logoUri)
                    }) {
                        Icon(Icons.Default.Check, contentDescription = "Save")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Business Information", fontWeight = FontWeight.Bold, fontSize = 15.sp)

            // Logo Section
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .background(Color.LightGray.copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                        .border(1.dp, Color.LightGray, RoundedCornerShape(8.dp))
                        .clickable { photoPickerLauncher.launch("image/*") },
                    contentAlignment = Alignment.Center
                ) {
                    if (logoUri != null) {
                        // Temp selected image
                        val inputStream = context.contentResolver.openInputStream(logoUri!!)
                        val bitmap = BitmapFactory.decodeStream(inputStream)
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Logo",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                        }
                    } else if (logoPath.isNotEmpty() && File(logoPath).exists()) {
                        val bitmap = BitmapFactory.decodeFile(logoPath)
                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Logo",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.AddCircle, contentDescription = "Add Logo", tint = Color.Gray)
                            Text("Logo", fontSize = 10.sp, color = Color.Gray)
                        }
                    }
                }
                Column {
                    Button(onClick = { photoPickerLauncher.launch("image/*") }) {
                        Text("Choose Logo")
                    }
                    if (logoUri != null || logoPath.isNotEmpty()) {
                        TextButton(onClick = {
                            logoUri = null
                            logoPath = ""
                            StorageManager.deleteLogo(context)
                        }) {
                            Text("Remove Logo", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Store / Business Name *") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = gstin,
                onValueChange = { gstin = it },
                label = { Text("GSTIN") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Address") },
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone") },
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone)
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Email") },
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                )
            }

            Divider()

            Text("Bank Details", fontWeight = FontWeight.Bold, fontSize = 15.sp)

            OutlinedTextField(
                value = bankName,
                onValueChange = { bankName = it },
                label = { Text("Bank Name") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = accountName,
                onValueChange = { accountName = it },
                label = { Text("Account Holder Name") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = accountNumber,
                onValueChange = { accountNumber = it },
                label = { Text("Account Number") },
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = ifsc,
                    onValueChange = { ifsc = it },
                    label = { Text("IFSC Code") },
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = branch,
                    onValueChange = { branch = it },
                    label = { Text("Branch / State") },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

// --- PREVIEW SCREEN ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewScreen(
    invoice: Invoice,
    onSavePdf: () -> Unit,
    onSharePdf: () -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Invoice Preview") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
        ) {
            // Document mock visual preview
            Card(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = when (invoice.type) {
                            DocumentType.INVOICE -> "TAX INVOICE"
                            DocumentType.ADVANCE_INVOICE -> "ADVANCE INVOICE"
                            DocumentType.PROFORMA_INVOICE -> "PROFORMA INVOICE"
                            DocumentType.QUOTATION -> "QUOTATION"
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                    
                    Divider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Doc No: ${invoice.prefix}${invoice.number}", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Text("Date: ${invoice.date}", fontSize = 11.sp)
                            if (invoice.dueDate.isNotEmpty()) {
                                Text("Due Date: ${invoice.dueDate}", fontSize = 11.sp)
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Supply State: ${invoice.stateOfSupply}", fontSize = 11.sp)
                            Text("Reverse Charge: ${if (invoice.reverseCharge) "Yes" else "No"}", fontSize = 11.sp)
                        }
                    }

                    Divider()

                    Text("Bill To:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text(invoice.customer.name, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                    if (invoice.customer.gstin.isNotEmpty()) {
                        Text("GSTIN: ${invoice.customer.gstin}", fontSize = 11.sp)
                    }
                    if (invoice.customer.address.isNotEmpty()) {
                        Text(invoice.customer.address, fontSize = 11.sp, color = Color.DarkGray)
                    }
                    if (invoice.customer.phone.isNotEmpty()) {
                        Text("Phone: ${invoice.customer.phone}", fontSize = 11.sp)
                    }

                    Divider()

                    // Products list table
                    Text("Products Details", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    invoice.products.forEachIndexed { index, product ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${index + 1}. ${product.description}", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                val gstLabel = if (product.igstRate > 0) "IGST:${product.igstRate}%" else "CGST:${product.cgstRate}% + SGST:${product.sgstRate}%"
                                Text("HSN: ${product.hsnSac} | Qty: ${product.quantity} | Rate: ₹${formatAmount(product.rate)} | $gstLabel", fontSize = 10.sp, color = Color.Gray)
                            }
                            Text("₹${formatAmount(product.totalAmount)}", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    Divider()

                    // Totals block
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text("Subtotal: ₹${formatAmount(invoice.subTotal)}", fontSize = 11.sp)
                        if (invoice.cgstTotal > 0) Text("CGST: ₹${formatAmount(invoice.cgstTotal)}", fontSize = 11.sp)
                        if (invoice.sgstTotal > 0) Text("SGST: ₹${formatAmount(invoice.sgstTotal)}", fontSize = 11.sp)
                        if (invoice.igstTotal > 0) Text("IGST: ₹${formatAmount(invoice.igstTotal)}", fontSize = 11.sp)
                        if (Math.abs(invoice.roundOff) > 0.01) Text("Round Off: ₹${formatAmount(invoice.roundOff)}", fontSize = 11.sp)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Grand Total: ₹${formatAmount(invoice.grandTotal)}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
                    }

                    Text("Amount in words: ${NumberToWords.convert(invoice.grandTotal)}", fontSize = 10.sp, fontWeight = FontWeight.Medium, color = Color.DarkGray)

                    Divider()

                    // Payment details
                    if (invoice.type != DocumentType.QUOTATION) {
                        Text("Payment Details:", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        Text("Mode: ${invoice.paymentMode.ifEmpty { "N/A" }}", fontSize = 11.sp)
                        Text("Status: ${invoice.paymentStatus.name}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        if (invoice.paymentStatus == PaymentStatus.PARTIAL) {
                            Text("Paid: ₹${formatAmount(invoice.amountPaid)} | Pending: ₹${formatAmount(invoice.grandTotal - invoice.amountPaid)}", fontSize = 11.sp)
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onSavePdf,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.Default.Share, contentDescription = "Download")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save PDF")
                }
                Button(
                    onClick = onSharePdf,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary)
                ) {
                    Icon(Icons.Default.Send, contentDescription = "Share")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Share PDF")
                }
            }
        }
    }
}

// --- HELPER FUNCTIONS ---

fun formatAmount(amount: Double): String {
    return String.format(Locale.US, "%,.2f", amount)
}
