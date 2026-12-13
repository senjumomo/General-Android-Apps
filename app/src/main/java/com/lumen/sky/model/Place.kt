package com.lumen.sky.model

import java.time.ZoneId

data class Place(
    val name: String,
    val region: String,
    val lat: Double,
    val lon: Double,
    val zoneId: String,
    val isDevice: Boolean = false,
) {
    val zone: ZoneId get() = ZoneId.of(zoneId)
    val key: String get() = if (isDevice) "device" else name
}

object Places {
    val all = listOf(
        Place("Reykjavík", "Iceland", 64.1466, -21.9426, "Atlantic/Reykjavik"),
        Place("Tromsø", "Norway", 69.6492, 18.9553, "Europe/Oslo"),
        Place("Lisbon", "Portugal", 38.7223, -9.1393, "Europe/Lisbon"),
        Place("London", "United Kingdom", 51.5072, -0.1276, "Europe/London"),
        Place("Paris", "France", 48.8566, 2.3522, "Europe/Paris"),
        Place("Santorini", "Greece", 36.3932, 25.4615, "Europe/Athens"),
        Place("Istanbul", "Türkiye", 41.0082, 28.9784, "Europe/Istanbul"),
        Place("Cairo", "Egypt", 30.0444, 31.2357, "Africa/Cairo"),
        Place("Marrakech", "Morocco", 31.6295, -7.9811, "Africa/Casablanca"),
        Place("Cape Town", "South Africa", -33.9249, 18.4241, "Africa/Johannesburg"),
        Place("Nairobi", "Kenya", -1.2921, 36.8219, "Africa/Nairobi"),
        Place("Dubai", "United Arab Emirates", 25.2048, 55.2708, "Asia/Dubai"),
        Place("Mumbai", "India", 19.0760, 72.8777, "Asia/Kolkata"),
        Place("Hyderabad", "India", 17.3850, 78.4867, "Asia/Kolkata"),
        Place("Kathmandu", "Nepal", 27.7172, 85.3240, "Asia/Kathmandu"),
        Place("Bali", "Indonesia", -8.3405, 115.0920, "Asia/Makassar"),
        Place("Singapore", "Singapore", 1.3521, 103.8198, "Asia/Singapore"),
        Place("Hong Kong", "China", 22.3193, 114.1694, "Asia/Hong_Kong"),
        Place("Kyoto", "Japan", 35.0116, 135.7681, "Asia/Tokyo"),
        Place("Sydney", "Australia", -33.8688, 151.2093, "Australia/Sydney"),
        Place("Queenstown", "New Zealand", -45.0312, 168.6626, "Pacific/Auckland"),
        Place("Honolulu", "Hawaiʻi", 21.3069, -157.8583, "Pacific/Honolulu"),
        Place("San Francisco", "United States", 37.7749, -122.4194, "America/Los_Angeles"),
        Place("Banff", "Canada", 51.1784, -115.5708, "America/Edmonton"),
        Place("Mexico City", "Mexico", 19.4326, -99.1332, "America/Mexico_City"),
        Place("New York", "United States", 40.7128, -74.0060, "America/New_York"),
        Place("Patagonia", "Argentina", -50.3379, -72.2648, "America/Argentina/Rio_Gallegos"),
        Place("Rio de Janeiro", "Brazil", -22.9068, -43.1729, "America/Sao_Paulo"),
        Place("Svalbard", "Norway", 78.2232, 15.6267, "Arctic/Longyearbyen"),
    )

    val default = all.first { it.name == "Santorini" }

    fun byKey(key: String?): Place? = all.firstOrNull { it.key == key }
}
