package com.example.data

import java.util.Locale

data class CountryOption(
    val code: String,
    val name: String,
    val flag: String
)

object CountryCatalog {
    val AVATAR_OPTIONS: List<String> = listOf("🍬", "🍭", "🍓", "🦊", "🐼", "👑")

    val COUNTRIES: List<CountryOption> = listOf(
        CountryOption("IN", "India", flagForCode("IN")),
        CountryOption("US", "United States", flagForCode("US")),
        CountryOption("GB", "United Kingdom", flagForCode("GB")),
        CountryOption("CA", "Canada", flagForCode("CA")),
        CountryOption("AU", "Australia", flagForCode("AU")),
        CountryOption("PK", "Pakistan", flagForCode("PK")),
        CountryOption("BD", "Bangladesh", flagForCode("BD")),
        CountryOption("NP", "Nepal", flagForCode("NP")),
        CountryOption("AE", "United Arab Emirates", flagForCode("AE")),
        CountryOption("SA", "Saudi Arabia", flagForCode("SA")),
        CountryOption("DE", "Germany", flagForCode("DE")),
        CountryOption("FR", "France", flagForCode("FR")),
        CountryOption("ES", "Spain", flagForCode("ES")),
        CountryOption("IT", "Italy", flagForCode("IT")),
        CountryOption("BR", "Brazil", flagForCode("BR")),
        CountryOption("MX", "Mexico", flagForCode("MX")),
        CountryOption("JP", "Japan", flagForCode("JP")),
        CountryOption("KR", "South Korea", flagForCode("KR")),
        CountryOption("ID", "Indonesia", flagForCode("ID")),
        CountryOption("PH", "Philippines", flagForCode("PH")),
        CountryOption("MY", "Malaysia", flagForCode("MY")),
        CountryOption("SG", "Singapore", flagForCode("SG")),
        CountryOption("TR", "Turkey", flagForCode("TR")),
        CountryOption("EG", "Egypt", flagForCode("EG")),
        CountryOption("NG", "Nigeria", flagForCode("NG")),
        CountryOption("ZA", "South Africa", flagForCode("ZA")),
        CountryOption("RU", "Russia", flagForCode("RU")),
        CountryOption("NL", "Netherlands", flagForCode("NL")),
        CountryOption("SE", "Sweden", flagForCode("SE")),
        CountryOption("PL", "Poland", flagForCode("PL"))
    )

    fun normalizeCode(raw: String?): String {
        val cleaned = raw?.trim()?.uppercase(Locale.US).orEmpty()
        return if (cleaned.length == 2 && cleaned.all { it in 'A'..'Z' }) cleaned else ""
    }

    fun defaultCountryCode(): String {
        return normalizeCode(Locale.getDefault().country)
    }

    fun flagForCode(code: String?): String {
        val normalized = normalizeCode(code)
        if (normalized.length != 2) return "🌍"
        val first = Character.codePointAt(normalized, 0) - 0x41 + 0x1F1E6
        val second = Character.codePointAt(normalized, 1) - 0x41 + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }

    fun nameForCode(code: String?): String {
        val normalized = normalizeCode(code)
        if (normalized.isEmpty()) return "Global"
        COUNTRIES.firstOrNull { it.code == normalized }?.let { return it.name }
        return try {
            Locale.Builder().setRegion(normalized).build().getDisplayCountry(Locale.ENGLISH).ifBlank { normalized }
        } catch (_: Throwable) {
            normalized
        }
    }

    fun labelForCode(code: String?): String {
        val normalized = normalizeCode(code)
        return if (normalized.isEmpty()) {
            "🌍 Global"
        } else {
            "${flagForCode(normalized)} ${nameForCode(normalized)}"
        }
    }

    fun shortLabelForCode(code: String?): String {
        val normalized = normalizeCode(code)
        return if (normalized.isEmpty()) {
            "🌍"
        } else {
            "${flagForCode(normalized)} $normalized"
        }
    }
}
