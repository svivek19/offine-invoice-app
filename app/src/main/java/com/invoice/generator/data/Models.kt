package com.invoice.generator.data

import org.json.JSONArray
import org.json.JSONObject

data class BankDetails(
    val bankName: String = "",
    val accountName: String = "",
    val accountNumber: String = "",
    val ifsc: String = "",
    val branch: String = ""
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("bankName", bankName)
        put("accountName", accountName)
        put("accountNumber", accountNumber)
        put("ifsc", ifsc)
        put("branch", branch)
    }

    companion object {
        fun fromJsonObject(json: JSONObject?): BankDetails {
            if (json == null) return BankDetails()
            return BankDetails(
                bankName = json.optString("bankName", ""),
                accountName = json.optString("accountName", ""),
                accountNumber = json.optString("accountNumber", ""),
                ifsc = json.optString("ifsc", ""),
                branch = json.optString("branch", "")
            )
        }
    }
}

data class BusinessProfile(
    val name: String = "",
    val gstin: String = "",
    val address: String = "",
    val phone: String = "",
    val email: String = "",
    val logoPath: String = "",
    val bankDetails: BankDetails = BankDetails()
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("name", name)
        put("gstin", gstin)
        put("address", address)
        put("phone", phone)
        put("email", email)
        put("logoPath", logoPath)
        put("bankDetails", bankDetails.toJsonObject())
    }

    companion object {
        fun fromJsonObject(json: JSONObject?): BusinessProfile {
            if (json == null) return BusinessProfile()
            return BusinessProfile(
                name = json.optString("name", ""),
                gstin = json.optString("gstin", ""),
                address = json.optString("address", ""),
                phone = json.optString("phone", ""),
                email = json.optString("email", ""),
                logoPath = json.optString("logoPath", ""),
                bankDetails = BankDetails.fromJsonObject(json.optJSONObject("bankDetails"))
            )
        }
    }
}

data class Customer(
    val name: String = "",
    val gstin: String = "",
    val address: String = "",
    val phone: String = "",
    val email: String = "",
    val state: String = ""
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("name", name)
        put("gstin", gstin)
        put("address", address)
        put("phone", phone)
        put("email", email)
        put("state", state)
    }

    companion object {
        fun fromJsonObject(json: JSONObject?): Customer {
            if (json == null) return Customer()
            return Customer(
                name = json.optString("name", ""),
                gstin = json.optString("gstin", ""),
                address = json.optString("address", ""),
                phone = json.optString("phone", ""),
                email = json.optString("email", ""),
                state = json.optString("state", "")
            )
        }
    }
}

data class ProductItem(
    val description: String = "",
    val hsnSac: String = "",
    val quantity: Double = 0.0,
    val rate: Double = 0.0,
    val discountPercent: Double = 0.0,
    val cgstRate: Double = 0.0,
    val sgstRate: Double = 0.0,
    val igstRate: Double = 0.0
) {
    val taxableValue: Double
        get() = (quantity * rate) * (1.0 - discountPercent / 100.0)

    val cgstAmount: Double
        get() = taxableValue * (cgstRate / 100.0)

    val sgstAmount: Double
        get() = taxableValue * (sgstRate / 100.0)

    val igstAmount: Double
        get() = taxableValue * (igstRate / 100.0)

    val totalAmount: Double
        get() = taxableValue + cgstAmount + sgstAmount + igstAmount

    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("description", description)
        put("hsnSac", hsnSac)
        put("quantity", quantity)
        put("rate", rate)
        put("discountPercent", discountPercent)
        put("cgstRate", cgstRate)
        put("sgstRate", sgstRate)
        put("igstRate", igstRate)
    }

    companion object {
        fun fromJsonObject(json: JSONObject): ProductItem {
            return ProductItem(
                description = json.optString("description", ""),
                hsnSac = json.optString("hsnSac", ""),
                quantity = json.optDouble("quantity", 0.0),
                rate = json.optDouble("rate", 0.0),
                discountPercent = json.optDouble("discountPercent", 0.0),
                cgstRate = json.optDouble("cgstRate", 0.0),
                sgstRate = json.optDouble("sgstRate", 0.0),
                igstRate = json.optDouble("igstRate", 0.0)
            )
        }
    }
}

enum class DocumentType {
    INVOICE,
    ADVANCE_INVOICE,
    PROFORMA_INVOICE,
    QUOTATION
}

enum class PaymentStatus {
    PAID,
    PENDING,
    PARTIAL
}

data class Invoice(
    val id: String = "",
    val number: String = "",
    val prefix: String = "",
    val date: String = "",
    val dueDate: String = "",
    val type: DocumentType = DocumentType.INVOICE,
    val customer: Customer = Customer(),
    val products: List<ProductItem> = emptyList(),
    val paymentMode: String = "",
    val paymentStatus: PaymentStatus = PaymentStatus.PENDING,
    val notes: String = "",
    val terms: String = "",
    val stateOfSupply: String = "",
    val reverseCharge: Boolean = false,
    val amountPaid: Double = 0.0
) {
    val subTotal: Double
        get() = products.sumOf { it.taxableValue }

    val cgstTotal: Double
        get() = products.sumOf { it.cgstAmount }

    val sgstTotal: Double
        get() = products.sumOf { it.sgstAmount }

    val igstTotal: Double
        get() = products.sumOf { it.igstAmount }

    val totalTax: Double
        get() = cgstTotal + sgstTotal + igstTotal

    val grandTotalBeforeRound: Double
        get() = subTotal + totalTax

    val grandTotal: Double
        get() = Math.round(grandTotalBeforeRound).toDouble()

    val roundOff: Double
        get() = grandTotal - grandTotalBeforeRound

    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("id", id)
        put("number", number)
        put("prefix", prefix)
        put("date", date)
        put("dueDate", dueDate)
        put("type", type.name)
        put("customer", customer.toJsonObject())
        
        val productsArray = JSONArray()
        products.forEach { productsArray.put(it.toJsonObject()) }
        put("products", productsArray)
        
        put("paymentMode", paymentMode)
        put("paymentStatus", paymentStatus.name)
        put("notes", notes)
        put("terms", terms)
        put("stateOfSupply", stateOfSupply)
        put("reverseCharge", reverseCharge)
        put("amountPaid", amountPaid)
    }

    companion object {
        fun fromJsonObject(json: JSONObject): Invoice {
            val productsList = mutableListOf<ProductItem>()
            val productsArray = json.optJSONArray("products")
            if (productsArray != null) {
                for (i in 0 until productsArray.length()) {
                    productsList.add(ProductItem.fromJsonObject(productsArray.getJSONObject(i)))
                }
            }

            return Invoice(
                id = json.optString("id", ""),
                number = json.optString("number", ""),
                prefix = json.optString("prefix", ""),
                date = json.optString("date", ""),
                dueDate = json.optString("dueDate", ""),
                type = DocumentType.valueOf(json.optString("type", DocumentType.INVOICE.name)),
                customer = Customer.fromJsonObject(json.optJSONObject("customer")),
                products = productsList,
                paymentMode = json.optString("paymentMode", ""),
                paymentStatus = PaymentStatus.valueOf(json.optString("paymentStatus", PaymentStatus.PENDING.name)),
                notes = json.optString("notes", ""),
                terms = json.optString("terms", ""),
                stateOfSupply = json.optString("stateOfSupply", ""),
                reverseCharge = json.optBoolean("reverseCharge", false),
                amountPaid = json.optDouble("amountPaid", 0.0)
            )
        }
    }
}
