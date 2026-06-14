package com.invoice.generator.util

object NumberToWords {
    private val UNITS = arrayOf(
        "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten",
        "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"
    )

    private val TENS = arrayOf(
        "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    )

    fun convert(amount: Double): String {
        val number = Math.round(amount * 100.0) / 100.0
        val rupees = number.toLong()
        val paise = Math.round((number - rupees) * 100).toInt()

        val rupeesStr = if (rupees == 0L) {
            "Zero Rupees"
        } else {
            val words = convertNumber(rupees)
            if (rupees == 1L) "$words Rupee" else "$words Rupees"
        }

        val paiseStr = if (paise > 0) {
            val words = convertNumber(paise.toLong())
            " and $words Paise"
        } else {
            ""
        }

        return "$rupeesStr$paiseStr Only"
    }

    private fun convertNumber(number: Long): String {
        if (number < 0) return "Minus " + convertNumber(-number)
        if (number == 0L) return ""

        var n = number
        val result = StringBuilder()

        // Crores
        if (n >= 10000000) {
            result.append(convertNumber(n / 10000000)).append(" Crore ")
            n %= 10000000
        }

        // Lakhs
        if (n >= 100000) {
            result.append(convertNumber(n / 100000)).append(" Lakh ")
            n %= 100000
        }

        // Thousands
        if (n >= 1000) {
            result.append(convertNumber(n / 1000)).append(" Thousand ")
            n %= 1000
        }

        // Hundreds
        if (n >= 100) {
            result.append(convertNumber(n / 100)).append(" Hundred ")
            n %= 100
        }

        // Tens and Units
        if (n > 0) {
            if (result.isNotEmpty()) {
                result.append("and ")
            }
            if (n < 20) {
                result.append(UNITS[n.toInt()])
            } else {
                result.append(TENS[(n / 10).toInt()])
                if (n % 10 > 0) {
                    result.append("-").append(UNITS[(n % 10).toInt()])
                }
            }
        }

        return result.toString().trim()
    }
}
