package com.example.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 100% free, zero-API-key, no-billing public HTTPS tools for Rani AI.
 *
 * Every endpoint used here requires NO API key, NO credit card, and NO paid plan:
 * 1. Open-Meteo (geocoding + live weather forecast)
 * 2. Google News public RSS feed (latest headlines in EN/UR/HI)
 * 3. Wikipedia REST summary API (fast encyclopedic search)
 * 4. OpenStreetMap Nominatim + OSRM public router (geocoding + real driving distance/ETA)
 * 5. Frankfurter ECB + open.er-api.com (live currency conversion including PKR/INR/AED/SAR/USD)
 * 6. Aladhan API (daily Islamic prayer timings by city)
 * 7. Free Dictionary API (word meanings, phonetics, examples)
 * 8. Cloudflare DNS-over-HTTPS + HTTPS uptime probe (public hosts only; SSRF-safe)
 * 9. Wikimedia Commons API (free Creative Commons / public-domain image search)
 */
object RaniFreeToolsClient {
    private const val CONNECT_TIMEOUT_MS = 4_500
    private const val READ_TIMEOUT_MS = 5_000
    private const val MAX_BODY_CHARS = 160_000
    private const val USER_AGENT = "RaniAI-Android/1.0 (FreeTools; non-commercial)"

    // 1. Live Weather (Open-Meteo — 100% free, no API key)
    suspend fun getLiveWeather(city: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanCity = city.trim().ifBlank { "Lahore" }
            val encoded = enc(cleanCity)
            val geoJson = httpGetJson(
                "https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json"
            )
            val first = geoJson.optJSONArray("results")?.optJSONObject(0)
                ?: error("City '$cleanCity' not found.")
            val lat = first.getDouble("latitude")
            val lon = first.getDouble("longitude")
            val placeName = listOf(
                first.optString("name"),
                first.optString("country")
            ).filter { it.isNotBlank() }.joinToString(", ")

            val forecast = httpGetJson(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m" +
                    "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=1"
            )
            val cur = forecast.getJSONObject("current")
            val daily = forecast.optJSONObject("daily")
            val temp = cur.optDouble("temperature_2m")
            val feels = cur.optDouble("apparent_temperature")
            val humidity = cur.optInt("relative_humidity_2m")
            val wind = cur.optDouble("wind_speed_10m")
            val code = cur.optInt("weather_code")
            val maxT = daily?.optJSONArray("temperature_2m_max")?.optDouble(0)
            val minT = daily?.optJSONArray("temperature_2m_min")?.optDouble(0)
            val rainPct = daily?.optJSONArray("precipitation_probability_max")?.optInt(0)

            val highLow = if (maxT != null && minT != null && !maxT.isNaN() && !minT.isNaN()) {
                " High ${maxT.roundToInt()}°C / Low ${minT.roundToInt()}°C."
            } else {
                ""
            }
            val rain = if (rainPct != null) " Rain chance $rainPct%." else ""
            "Yes sir, weather in $placeName: ${weatherCodeLabel(code)}, ${temp.roundToInt()}°C " +
                "(feels like ${feels.roundToInt()}°C), humidity $humidity%, wind ${wind.roundToInt()} km/h.$highLow$rain"
        }
    }

    // 2. Latest News Headlines (Google News public RSS — 100% free, no API key)
    suspend fun getFreeNewsHeadlines(
        topic: String = "",
        countryCode: String = "PK",
        languageCode: String = "en",
        maxItems: Int = 5
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val gl = countryCode.trim().uppercase(Locale.US).ifBlank { "PK" }.take(2)
            val hl = when (languageCode.trim().lowercase(Locale.US)) {
                "ur", "urdu" -> "ur"
                "hi", "hindi" -> "hi"
                else -> "en-$gl"
            }
            val cleanTopic = topic.trim()
            val url = if (cleanTopic.isBlank()) {
                "https://news.google.com/rss?hl=${enc(hl)}&gl=$gl&ceid=$gl:${hl.substringBefore('-')}"
            } else {
                "https://news.google.com/rss/search?q=${enc(cleanTopic)}&hl=${enc(hl)}&gl=$gl&ceid=$gl:${hl.substringBefore('-')}"
            }
            val xml = httpGetText(url)
            val headlines = parseRssTitles(xml, maxItems.coerceIn(1, 8))
            if (headlines.isEmpty()) error("No headlines returned right now.")
            val header = if (cleanTopic.isBlank()) "Latest headlines ($gl)" else "Latest news for '$cleanTopic'"
            "Yes sir, $header:\n" + headlines.mapIndexed { idx, title -> "${idx + 1}. $title" }.joinToString("\n")
        }
    }

    // 3. Wikipedia Free Summary Search (100% free, no API key)
    suspend fun searchWikipedia(
        query: String,
        lang: String = "en"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            if (clean.isEmpty()) error("Please give a topic to search on Wikipedia.")
            val wikiLang = when (lang.trim().lowercase(Locale.US)) {
                "ur", "urdu" -> "ur"
                "hi", "hindi" -> "hi"
                else -> "en"
            }
            val searchText = httpGetText(
                "https://$wikiLang.wikipedia.org/w/api.php?action=opensearch&search=${enc(clean)}&limit=1&namespace=0&format=json"
            )
            val searchArr = org.json.JSONArray(searchText)
            val titles = searchArr.optJSONArray(1)
            val bestTitle = titles?.optString(0)?.takeIf { it.isNotBlank() } ?: clean
            val summaryJson = httpGetJson(
                "https://$wikiLang.wikipedia.org/api/rest_v1/page/summary/${enc(bestTitle.replace(' ', '_'))}"
            )
            val title = summaryJson.optString("title", bestTitle)
            val extract = summaryJson.optString("extract").trim()
            if (extract.isBlank()) error("No Wikipedia summary found for '$clean'.")
            val shortExtract = if (extract.length > 420) extract.take(417) + "…" else extract
            "Yes sir, from Wikipedia ($title): $shortExtract"
        }
    }

    // 4. OpenStreetMap Nominatim Geocoding + OSRM Free Driving Distance/ETA (no API key)
    suspend fun freeGeocodeAndDistance(
        origin: String,
        destination: String = ""
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val a = origin.trim()
            if (a.isEmpty()) error("Please provide a place name.")
            val p1 = geocodePlace(a)
            val b = destination.trim()
            if (b.isEmpty()) {
                return@runCatching "Yes sir, ${p1.displayName} is at ${formatCoord(p1.lat)}, ${formatCoord(p1.lon)} (OpenStreetMap)."
            }
            val p2 = geocodePlace(b)
            val routeJson = httpGetJson(
                "https://router.project-osrm.org/route/v1/driving/${p1.lon},${p1.lat};${p2.lon},${p2.lat}?overview=false"
            )
            val route = routeJson.optJSONArray("routes")?.optJSONObject(0)
                ?: error("Driving route not found between '$a' and '$b'.")
            val distanceKm = route.optDouble("distance") / 1000.0
            val durationMin = (route.optDouble("duration") / 60.0).roundToInt()
            val hours = durationMin / 60
            val mins = durationMin % 60
            val eta = if (hours > 0) "${hours}h ${mins}m" else "${mins} min"
            "Yes sir, driving from ${p1.shortName} to ${p2.shortName}: ${String.format(Locale.US, "%.1f", distanceKm)} km, estimated $eta (OSRM Free Maps)."
        }
    }

    // 5. Currency Conversion (Frankfurter ECB + open.er-api.com fallback — supports PKR, INR, USD, AED, SAR, EUR, GBP)
    suspend fun convertCurrency(
        amount: Double,
        fromCurrency: String,
        toCurrency: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val from = fromCurrency.trim().uppercase(Locale.US).ifBlank { "USD" }.take(3)
            val to = toCurrency.trim().uppercase(Locale.US).ifBlank { "PKR" }.take(3)
            val safeAmount = if (amount.isFinite() && amount > 0.0) amount else 1.0
            if (from == to) {
                return@runCatching "Yes sir, ${fmtMoney(safeAmount)} $from = ${fmtMoney(safeAmount)} $to."
            }
            // Try Frankfurter first (fast, zero key), fall back to open.er-api.com (covers PKR/SAR/AED/INR)
            val rate = runCatching {
                val frank = httpGetJson("https://api.frankfurter.app/latest?amount=1&from=$from&to=$to")
                frank.getJSONObject("rates").getDouble(to)
            }.getOrElse {
                val er = httpGetJson("https://open.er-api.com/v6/latest/$from")
                er.getJSONObject("rates").getDouble(to)
            }
            val converted = safeAmount * rate
            "Yes sir, ${fmtMoney(safeAmount)} $from = ${fmtMoney(converted)} $to " +
                "(rate: 1 $from = ${String.format(Locale.US, "%.4f", rate)} $to)."
        }
    }

    // 6. Islamic Prayer Times (Aladhan — 100% free, no API key)
    suspend fun getPrayerTimes(
        city: String,
        country: String = "Pakistan"
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanCity = city.trim().ifBlank { "Lahore" }
            val cleanCountry = country.trim().ifBlank { "Pakistan" }
            val json = httpGetJson(
                "https://api.aladhan.com/v1/timingsByCity?city=${enc(cleanCity)}&country=${enc(cleanCountry)}&method=1"
            )
            val timings = json.getJSONObject("data").getJSONObject("timings")
            val fajr = timings.optString("Fajr")
            val sunrise = timings.optString("Sunrise")
            val dhuhr = timings.optString("Dhuhr")
            val asr = timings.optString("Asr")
            val maghrib = timings.optString("Maghrib")
            val isha = timings.optString("Isha")
            "Yes sir, prayer times in $cleanCity, $cleanCountry: " +
                "Fajr $fajr, Sunrise $sunrise, Dhuhr $dhuhr, Asr $asr, Maghrib $maghrib, Isha $isha."
        }
    }

    // 7. Free English Dictionary API (100% free, no API key)
    suspend fun lookupDictionary(word: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = word.trim().lowercase(Locale.US)
            if (clean.isEmpty()) error("Please give a word to look up.")
            val body = httpGetText("https://api.dictionaryapi.dev/api/v2/entries/en/${enc(clean)}")
            val firstEntry = org.json.JSONArray(body).optJSONObject(0)
                ?: error("No definition found for '$clean'.")
            val phonetic = firstEntry.optString("phonetic")
            val meaning = firstEntry.optJSONArray("meanings")?.optJSONObject(0)
                ?: error("No meaning found for '$clean'.")
            val pos = meaning.optString("partOfSpeech")
            val defObj = meaning.optJSONArray("definitions")?.optJSONObject(0)
            val def = defObj?.optString("definition").orEmpty()
            val example = defObj?.optString("example").orEmpty()
            val phoneticPart = if (phonetic.isNotBlank()) " ($phonetic)" else ""
            val examplePart = if (example.isNotBlank()) " Example: \"$example\"" else ""
            "Yes sir, '$clean'$phoneticPart [$pos]: $def$examplePart"
        }
    }

    // 8. Free DNS-over-HTTPS + HTTPS Uptime Monitor (Cloudflare DoH — SSRF-safe public hosts only)
    suspend fun checkFreeServerDnsAndUptime(rawHostOrUrl: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val candidate = rawHostOrUrl.trim().ifBlank { RaniFlyBackendClient.DEFAULT_BACKEND_BASE_URL }
            val normalizedUrl = RaniFlyBackendClient.validateHttpsBaseUrl(
                if (candidate.startsWith("https://", true)) candidate
                else "https://${candidate.removePrefix("http://").substringBefore("/")}"
            ) ?: error("Blocked or invalid host. Only public https:// domains are allowed.")

            val host = java.net.URI(normalizedUrl).host
            val dnsJson = httpGetJson(
                url = "https://cloudflare-dns.com/dns-query?name=${enc(host)}&type=A",
                extraHeaders = mapOf("Accept" to "application/dns-json")
            )
            val status = dnsJson.optInt("Status", -1)
            val ips = buildList {
                val arr = dnsJson.optJSONArray("Answer")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        if (obj.optInt("type") == 1) add(obj.optString("data"))
                    }
                }
            }
            val startMs = System.currentTimeMillis()
            val httpCode = runCatching {
                val conn = (URL(normalizedUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", USER_AGENT)
                }
                try {
                    conn.responseCode
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(0)
            val latencyMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val dnsNote = if (status == 0 && ips.isNotEmpty()) "DNS OK (${ips.take(2).joinToString(", ")})" else "DNS status $status"
            val httpNote = if (httpCode in 100..499) "HTTP $httpCode in ${latencyMs} ms" else "Unreachable (${latencyMs} ms)"
            "Yes sir, free monitor check for $host: $dnsNote • $httpNote."
        }
    }

    // 9. Free Wikimedia Commons Public Image Search (100% free, CC / public domain, no API key)
    suspend fun searchFreeWikimediaImages(
        query: String,
        limit: Int = 3
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = query.trim()
            if (clean.isEmpty()) error("Please specify what image to search.")
            val safeLimit = limit.coerceIn(1, 5)
            val json = httpGetJson(
                "https://commons.wikimedia.org/w/api.php?action=query&generator=search" +
                    "&gsrnamespace=6&gsrsearch=${enc(clean)}&gsrlimit=$safeLimit" +
                    "&prop=imageinfo&iiprop=url|mime|size&iiurlwidth=800&format=json"
            )
            val pages = json.optJSONObject("query")?.optJSONObject("pages")
                ?: error("No free Wikimedia images found for '$clean'.")
            val items = mutableListOf<String>()
            val keys = pages.keys()
            while (keys.hasNext()) {
                val page = pages.optJSONObject(keys.next()) ?: continue
                val title = page.optString("title").removePrefix("File:")
                val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val url = info.optString("thumburl").ifBlank { info.optString("url") }
                if (url.startsWith("https://")) {
                    items.add("$title — $url")
                }
            }
            if (items.isEmpty()) error("No downloadable HTTPS images found for '$clean'.")
            "Yes sir, free public images for '$clean' (Wikimedia Commons):\n" +
                items.mapIndexed { i, line -> "${i + 1}. $line" }.joinToString("\n")
        }
    }

    private data class GeoPlace(val displayName: String, val shortName: String, val lat: Double, val lon: Double)

    private fun geocodePlace(query: String): GeoPlace {
        val body = httpGetText(
            "https://nominatim.openstreetmap.org/search?q=${enc(query)}&format=jsonv2&limit=1"
        )
        val first = org.json.JSONArray(body).optJSONObject(0)
            ?: error("Place '$query' not found on OpenStreetMap.")
        val display = first.optString("display_name", query)
        return GeoPlace(
            displayName = display,
            shortName = first.optString("name", query).ifBlank { display.substringBefore(",") },
            lat = first.getString("lat").toDouble(),
            lon = first.getString("lon").toDouble()
        )
    }

    private fun httpGetJson(url: String, extraHeaders: Map<String, String> = emptyMap()): JSONObject {
        return JSONObject(httpGetText(url, extraHeaders))
    }

    private fun httpGetText(url: String, extraHeaders: Map<String, String> = emptyMap()): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json, text/xml, application/rss+xml, */*")
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = if (stream != null) {
                BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { br ->
                    val sb = StringBuilder()
                    val buf = CharArray(4096)
                    while (sb.length < MAX_BODY_CHARS) {
                        val read = br.read(buf)
                        if (read <= 0) break
                        sb.append(buf, 0, read)
                    }
                    sb.toString()
                }
            } else {
                ""
            }
            if (code !in 200..299) {
                error("Service returned HTTP $code")
            }
            text
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseRssTitles(xml: String, maxItems: Int): List<String> {
        val itemRegex = Regex("<item\\b[^>]*>([\\s\\S]*?)</item>", RegexOption.IGNORE_CASE)
        val titleRegex = Regex("<title\\b[^>]*>(?:<!\\[CDATA\\[)?([\\s\\S]*?)(?:\\]\\]>)?</title>", RegexOption.IGNORE_CASE)
        val results = mutableListOf<String>()
        for (match in itemRegex.findAll(xml)) {
            if (results.size >= maxItems) break
            val itemBody = match.groupValues[1]
            val rawTitle = titleRegex.find(itemBody)?.groupValues?.getOrNull(1) ?: continue
            val clean = decodeBasicXmlEntities(rawTitle).replace(Regex("\\s+"), " ").trim()
            if (clean.isNotBlank()) results.add(clean)
        }
        return results
    }

    private fun decodeBasicXmlEntities(text: String): String {
        return text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
    }

    internal fun weatherCodeLabel(code: Int): String = when (code) {
        0 -> "Clear sky"
        1, 2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Drizzle"
        61, 63, 65 -> "Rain"
        66, 67 -> "Freezing rain"
        71, 73, 75 -> "Snow"
        80, 81, 82 -> "Rain showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Moderate conditions"
    }

    private fun enc(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8.name())
    private fun formatCoord(v: Double): String = String.format(Locale.US, "%.4f", v)
    private fun fmtMoney(v: Double): String = String.format(Locale.US, "%.2f", v)
}
