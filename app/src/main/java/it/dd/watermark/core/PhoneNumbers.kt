package it.dd.watermark.core

/** Normalizza un numero di telefono nel formato richiesto da WhatsApp (solo cifre, con prefisso internazionale). */
object PhoneNumbers {
    fun forWhatsApp(raw: String?, defaultCountryCode: String = "39"): String? {
        if (raw.isNullOrBlank()) return null
        val t = raw.trim()
        val digits = t.filter { it.isDigit() }
        val n = when {
            t.startsWith("+") -> digits
            digits.startsWith("00") -> digits.drop(2)
            // Numero nazionale italiano (cellulare 3xx o fisso 0xx)
            defaultCountryCode == "39" && (digits.startsWith("3") || digits.startsWith("0")) && digits.length in 6..11 ->
                defaultCountryCode + digits
            digits.length <= 10 -> defaultCountryCode + digits
            else -> digits
        }
        return n.takeIf { it.length in 8..15 }
    }
}
