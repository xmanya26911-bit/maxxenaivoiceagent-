package com.example.core.web

import com.example.core.security.SensitiveDataFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sqrt

data class WebCitation(
    val title: String,
    val url: String,
)

data class WebToolResult(
    val summary: String,
    val citations: List<WebCitation> = emptyList(),
)

object PublicUrlValidator {
    private val blockedHosts = setOf("localhost", "localhost.localdomain", "0.0.0.0", "127.0.0.1", "::1")

    fun validateHttpsUrl(rawUrl: String): Result<String> {
        val clean = rawUrl.trim()
        val parsed = clean.toHttpUrlOrNull()
            ?: return Result.failure(IllegalArgumentException("Malformed URL."))
        if (!parsed.scheme.equals("https", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Only https:// public URLs are permitted."))
        }
        val host = parsed.host.lowercase(Locale.US)
        if (host.isBlank() || host in blockedHosts || host.endsWith(".local") || host.endsWith(".internal")) {
            return Result.failure(IllegalArgumentException("Private or local network addresses are blocked."))
        }
        if (isPrivateIpLiteral(host)) {
            return Result.failure(IllegalArgumentException("Private IP ranges are blocked."))
        }
        // Best-effort DNS check for non-literal hostnames when online
        runCatching {
            val addrs = InetAddress.getAllByName(host)
            for (addr in addrs) {
                if (addr.isLoopbackAddress || addr.isSiteLocalAddress || addr.isLinkLocalAddress || addr.isAnyLocalAddress) {
                    return Result.failure(IllegalArgumentException("Target resolves to a non-public address."))
                }
            }
        }
        return Result.success(parsed.toString())
    }

    private fun isPrivateIpLiteral(host: String): Boolean {
        val clean = host.removePrefix("[").removeSuffix("]")
        if (clean.startsWith("127.") ||
            clean.startsWith("10.") ||
            clean.startsWith("169.254.") ||
            clean.startsWith("192.168.") ||
            clean.startsWith("fc", ignoreCase = true) ||
            clean.startsWith("fd", ignoreCase = true) ||
            clean.startsWith("fe80", ignoreCase = true)
        ) {
            return true
        }
        if (clean.startsWith("172.")) {
            val second = clean.split('.').getOrNull(1)?.toIntOrNull()
            if (second != null && second in 16..31) return true
        }
        return false
    }
}

class WebAndWorldTools {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val userAgent = "MAXXENVOICE-Android/1.0 (https://github.com)"

    suspend fun searchWeb(query: String): Result<WebToolResult> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Search query cannot be empty."))
        }

        val citations = linkedMapOf<String, WebCitation>()
        val snippets = mutableListOf<String>()

        // 1. DuckDuckGo Instant Answer API
        runCatching {
            val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
            val ddgUrl = "https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1"
            fetchText(ddgUrl)?.let { raw ->
                val obj = JSONObject(raw)
                val heading = obj.optString("Heading").trim()
                val abstractText = obj.optString("AbstractText").trim()
                val abstractUrl = obj.optString("AbstractURL").trim()
                val answer = obj.optString("Answer").trim()

                if (answer.isNotBlank()) snippets.add(answer)
                if (abstractText.isNotBlank()) snippets.add(abstractText)
                if (abstractUrl.startsWith("https://")) {
                    citations[abstractUrl] = WebCitation(
                        title = heading.ifBlank { abstractUrl.substringAfter("://").substringBefore('/') },
                        url = abstractUrl,
                    )
                }

                val related = obj.optJSONArray("RelatedTopics")
                if (related != null) {
                    for (i in 0 until minOf(related.length(), 4)) {
                        val item = related.optJSONObject(i) ?: continue
                        val txt = item.optString("Text").trim()
                        val firstUrl = item.optString("FirstURL").trim()
                        if (txt.isNotBlank() && snippets.size < 4) {
                            snippets.add(txt.take(220))
                        }
                        if (firstUrl.startsWith("https://") && citations.size < 5) {
                            citations[firstUrl] = WebCitation(
                                title = txt.substringBefore(" - ").take(42).ifBlank { "DuckDuckGo Topic" },
                                url = firstUrl,
                            )
                        }
                    }
                }
            }
        }

        // 2. DuckDuckGo HTML Search Results for fresh web links
        runCatching {
            val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
            val html = fetchText("https://html.duckduckgo.com/html/?q=$encoded")
            if (!html.isNullOrBlank()) {
                val linkRegex = Regex("""<a[^>]*class="result__a"[^>]*href="([^"]+)"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
                val snippetRegex = Regex("""<a[^>]*class="result__snippet"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
                val links = linkRegex.findAll(html).toList()
                val bodySnips = snippetRegex.findAll(html).toList()

                for (i in 0 until minOf(links.size, 4)) {
                    val rawHref = links[i].groupValues[1]
                    val resolvedUrl = resolveDdgRedirectUrl(rawHref) ?: continue
                    val title = stripHtml(links[i].groupValues[2]).take(60)
                    if (title.isNotBlank() && resolvedUrl.startsWith("https://")) {
                        citations.putIfAbsent(resolvedUrl, WebCitation(title = title, url = resolvedUrl))
                    }
                    val snipText = bodySnips.getOrNull(i)?.groupValues?.get(1)?.let { stripHtml(it) }.orEmpty()
                    if (snipText.isNotBlank() && snippets.size < 5) {
                        snippets.add("$title: ${snipText.take(200)}")
                    }
                }
            }
        }

        // 3. Wikipedia REST fallback when factual results are still empty
        if (snippets.isEmpty()) {
            runCatching {
                val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
                val searchJson = fetchText(
                    "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&format=json&srlimit=2",
                )
                if (!searchJson.isNullOrBlank()) {
                    val arr = JSONObject(searchJson).optJSONObject("query")?.optJSONArray("search")
                    val firstTitle = arr?.optJSONObject(0)?.optString("title").orEmpty()
                    if (firstTitle.isNotBlank()) {
                        val slug = URLEncoder.encode(firstTitle.replace(' ', '_'), "UTF-8")
                        val sumJson = fetchText("https://en.wikipedia.org/api/rest_v1/page/summary/$slug")
                        if (!sumJson.isNullOrBlank()) {
                            val sumObj = JSONObject(sumJson)
                            val extract = sumObj.optString("extract").trim()
                            val pageUrl = sumObj.optJSONObject("content_urls")
                                ?.optJSONObject("desktop")
                                ?.optString("page")
                                .orEmpty()
                            if (extract.isNotBlank()) snippets.add(extract.take(500))
                            if (pageUrl.startsWith("https://")) {
                                citations[pageUrl] = WebCitation(title = "Wikipedia: $firstTitle", url = pageUrl)
                            }
                        }
                    }
                }
            }
        }

        val combined = if (snippets.isEmpty()) {
            "No live web snippets matched '$cleanQuery'. Check internet connectivity or rephrase the search."
        } else {
            SensitiveDataFilter.redact(snippets.distinct().take(4).joinToString("\n\n"))
        }
        Result.success(WebToolResult(summary = combined, citations = citations.values.take(5)))
    }

    suspend fun readWebpage(rawUrl: String): Result<WebToolResult> = withContext(Dispatchers.IO) {
        val validUrl = PublicUrlValidator.validateHttpsUrl(rawUrl).getOrElse {
            return@withContext Result.failure(it)
        }
        val body = fetchText(validUrl, maxBytes = 128_000)
            ?: return@withContext Result.failure(IllegalStateException("Unable to load webpage content from $validUrl"))

        val titleMatch = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(body)
            ?.groupValues
            ?.get(1)
            ?.let { stripHtml(it) }
            ?.take(80)
            ?.ifBlank { validUrl.substringAfter("://").substringBefore('/') }
            ?: validUrl.substringAfter("://").substringBefore('/')

        val cleanText = SensitiveDataFilter.redact(stripHtml(body)).take(2400)
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Webpage had no readable text."))
        }
        Result.success(
            WebToolResult(
                summary = "Page '$titleMatch': $cleanText",
                citations = listOf(WebCitation(title = titleMatch, url = validUrl)),
            ),
        )
    }

    suspend fun getWeatherForecast(locationQuery: String): Result<WebToolResult> = withContext(Dispatchers.IO) {
        val cleanLoc = locationQuery.trim().ifBlank { "New Delhi" }
        val encoded = URLEncoder.encode(cleanLoc, "UTF-8")
        val geoJson = fetchText("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=1&language=en&format=json")
            ?: return@withContext Result.failure(IllegalStateException("Weather geocoding service unreachable."))
        val forecastResult = parseOpenMeteoGeocodingAndFetch(geoJson, cleanLoc)
        forecastResult
    }

    internal suspend fun parseOpenMeteoGeocodingAndFetch(geoJson: String, fallbackLabel: String): Result<WebToolResult> {
        val geoObj = JSONObject(geoJson)
        val first = geoObj.optJSONArray("results")?.optJSONObject(0)
            ?: return Result.failure(IllegalArgumentException("Could not find location '$fallbackLabel'."))

        val lat = first.getDouble("latitude")
        val lon = first.getDouble("longitude")
        val name = first.optString("name", fallbackLabel)
        val admin = first.optString("admin1", "")
        val country = first.optString("country", "")
        val placeLabel = listOf(name, admin, country).filter { it.isNotBlank() }.distinct().joinToString(", ")

        val forecastUrl = String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max&timezone=auto&forecast_days=2",
            lat,
            lon,
        )
        val weatherJson = fetchText(forecastUrl)
            ?: return Result.failure(IllegalStateException("Weather forecast API unreachable."))

        val aqiUrl = String.format(
            Locale.US,
            "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.4f&longitude=%.4f&current=us_aqi,pm2_5",
            lat,
            lon,
        )
        val aqiJson = runCatching { fetchText(aqiUrl) }.getOrNull()

        return formatWeatherJson(placeLabel, weatherJson, aqiJson)
    }

    internal fun formatWeatherJson(placeLabel: String, weatherJson: String, aqiJson: String?): Result<WebToolResult> {
        return runCatching {
            val w = JSONObject(weatherJson)
            val current = w.getJSONObject("current")
            val tempC = current.optDouble("temperature_2m", Double.NaN)
            val feelsC = current.optDouble("apparent_temperature", Double.NaN)
            val humidity = current.optInt("relative_humidity_2m", -1)
            val wind = current.optDouble("wind_speed_10m", Double.NaN)
            val code = current.optInt("weather_code", -1)
            val condition = mapWmoWeatherCode(code)

            val daily = w.optJSONObject("daily")
            val maxToday = daily?.optJSONArray("temperature_2m_max")?.optDouble(0, Double.NaN) ?: Double.NaN
            val minToday = daily?.optJSONArray("temperature_2m_min")?.optDouble(0, Double.NaN) ?: Double.NaN
            val rainProb = daily?.optJSONArray("precipitation_probability_max")?.optInt(0, -1) ?: -1

            val aqiPart = aqiJson?.let { raw ->
                runCatching {
                    val aq = JSONObject(raw).optJSONObject("current")
                    val usAqi = aq?.optInt("us_aqi", -1) ?: -1
                    val pm25 = aq?.optDouble("pm2_5", Double.NaN) ?: Double.NaN
                    if (usAqi >= 0) {
                        " US AQI is $usAqi" + (if (!pm25.isNaN()) " (PM2.5 ${"%.1f".format(Locale.US, pm25)} ug/m3)." else ".")
                    } else ""
                }.getOrDefault("")
            }.orEmpty()

            val summary = buildString {
                append("$placeLabel: $condition, ${"%.1f".format(Locale.US, tempC)}°C")
                if (!feelsC.isNaN()) append(" (feels like ${"%.1f".format(Locale.US, feelsC)}°C)")
                append(".")
                if (humidity >= 0) append(" Humidity $humidity%.")
                if (!wind.isNaN()) append(" Wind ${"%.1f".format(Locale.US, wind)} km/h.")
                if (!minToday.isNaN() && !maxToday.isNaN()) {
                    append(" Today's range ${"%.0f".format(Locale.US, minToday)}°C to ${"%.0f".format(Locale.US, maxToday)}°C")
                    if (rainProb >= 0) append(" with $rainProb% rain chance")
                    append(".")
                }
                append(aqiPart)
            }
            WebToolResult(
                summary = summary.trim(),
                citations = listOf(WebCitation(title = "Open-Meteo Weather • $placeLabel", url = "https://open-meteo.com/")),
            )
        }
    }

    private fun resolveDdgRedirectUrl(rawHref: String): String? {
        val clean = rawHref.trim()
        if (clean.startsWith("https://")) return clean
        val idx = clean.indexOf("uddg=")
        if (idx >= 0) {
            val encoded = clean.substring(idx + 5).substringBefore('&')
            val decoded = runCatching { URLDecoder.decode(encoded, "UTF-8") }.getOrNull()
            if (decoded != null && decoded.startsWith("https://")) return decoded
        }
        return null
    }

    private fun fetchText(url: String, maxBytes: Int = 250_000): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept-Language", "en-US,en;q=0.9")
            .get()
            .build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val bytes = resp.body?.bytes() ?: return@use null
            val limited = if (bytes.size > maxBytes) bytes.copyOf(maxBytes) else bytes
            String(limited, Charsets.UTF_8)
        }
    }

    internal fun stripHtml(raw: String): String {
        return raw
            .replace(Regex("""<(script|style|noscript|svg)[^>]*>.*?</\1>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
            .replace(Regex("""<[^>]+>"""), " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private fun mapWmoWeatherCode(code: Int): String = when (code) {
        0 -> "Clear sky"
        1 -> "Mainly clear"
        2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51, 53, 55 -> "Drizzle"
        61, 63, 65 -> "Rain"
        66, 67 -> "Freezing rain"
        71, 73, 75, 77 -> "Snow"
        80, 81, 82 -> "Rain showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Variable weather"
    }
}

/**
 * Deterministic safe local math & unit conversion evaluator (no external scripting or DCL).
 */
object SafeMathEvaluator {

    fun evaluate(rawInput: String): Result<String> {
        val clean = rawInput.trim()
        if (clean.isEmpty()) return Result.failure(IllegalArgumentException("Expression cannot be empty."))

        // Quick unit conversions
        convertUnitsIfMatched(clean)?.let { return Result.success(it) }

        // Percent phrasing: e.g., "18% of 2450"
        val pctOf = Regex("""^(\d+(?:\.\d+)?)\s*%\s*of\s*(-?\d+(?:\.\d+)?)$""", RegexOption.IGNORE_CASE)
            .matchEntire(clean)
        if (pctOf != null) {
            val pct = pctOf.groupValues[1].toDouble()
            val base = pctOf.groupValues[2].toDouble()
            val res = (pct / 100.0) * base
            return Result.success("$clean = ${formatNumber(res)}")
        }

        // Normalize unicode operators
        val expr = clean
            .replace("×", "*")
            .replace("÷", "/")
            .replace(",", "")
            .trim()

        return runCatching {
            val parser = ArithmeticParser(expr)
            val value = parser.parseExpression()
            if (!parser.isAtEnd()) {
                throw IllegalArgumentException("Unexpected token near '${expr.substring(parser.pos)}'")
            }
            if (value.isNaN() || value.isInfinite()) {
                throw ArithmeticException("Undefined arithmetic result.")
            }
            "$clean = ${formatNumber(value)}"
        }
    }

    private fun convertUnitsIfMatched(input: String): String? {
        val match = Regex(
            """^(-?\d+(?:\.\d+)?)\s*(km|kilometers?|mi|miles?|c|celsius|f|fahrenheit|kg|kilograms?|lbs?|pounds?|m|meters?|ft|feet)\s+(?:to|in)\s+(km|kilometers?|mi|miles?|c|celsius|f|fahrenheit|kg|kilograms?|lbs?|pounds?|m|meters?|ft|feet)$""",
            RegexOption.IGNORE_CASE,
        ).matchEntire(input) ?: return null

        val v = match.groupValues[1].toDouble()
        val from = normalizeUnit(match.groupValues[2])
        val to = normalizeUnit(match.groupValues[3])
        val out = when (from to to) {
            "km" to "mi" -> v * 0.621371
            "mi" to "km" -> v * 1.60934
            "c" to "f" -> (v * 9.0 / 5.0) + 32.0
            "f" to "c" -> (v - 32.0) * 5.0 / 9.0
            "kg" to "lb" -> v * 2.20462
            "lb" to "kg" -> v / 2.20462
            "m" to "ft" -> v * 3.28084
            "ft" to "m" -> v / 3.28084
            else -> return null
        }
        return "${formatNumber(v)} $from = ${formatNumber(out)} $to"
    }

    private fun normalizeUnit(raw: String): String = when (raw.lowercase(Locale.US)) {
        "km", "kilometer", "kilometers" -> "km"
        "mi", "mile", "miles" -> "mi"
        "c", "celsius" -> "c"
        "f", "fahrenheit" -> "f"
        "kg", "kilogram", "kilograms" -> "kg"
        "lb", "lbs", "pound", "pounds" -> "lb"
        "m", "meter", "meters" -> "m"
        "ft", "feet" -> "ft"
        else -> raw.lowercase(Locale.US)
    }

    private fun formatNumber(value: Double): String {
        val rounded = value.roundToLong()
        return if (abs(value - rounded) < 1e-9) {
            rounded.toString()
        } else {
            String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
        }
    }

    private class ArithmeticParser(private val s: String) {
        var pos = 0

        fun isAtEnd(): Boolean {
            skipWhitespace()
            return pos >= s.length
        }

        private fun skipWhitespace() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        private fun matchChar(c: Char): Boolean {
            skipWhitespace()
            if (pos < s.length && s[pos] == c) {
                pos++
                return true
            }
            return false
        }

        fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                x = when {
                    matchChar('+') -> x + parseTerm()
                    matchChar('-') -> x - parseTerm()
                    else -> return x
                }
            }
        }

        private fun parseTerm(): Double {
            var x = parsePower()
            while (true) {
                x = when {
                    matchChar('*') -> x * parsePower()
                    matchChar('/') -> {
                        val d = parsePower()
                        if (d == 0.0) throw ArithmeticException("Division by zero")
                        x / d
                    }
                    matchChar('%') -> {
                        val d = parsePower()
                        if (d == 0.0) throw ArithmeticException("Modulo by zero")
                        x % d
                    }
                    else -> return x
                }
            }
        }

        private fun parsePower(): Double {
            val base = parseUnary()
            return if (matchChar('^')) base.pow(parsePower()) else base
        }

        private fun parseUnary(): Double {
            if (matchChar('+')) return parseUnary()
            if (matchChar('-')) return -parseUnary()
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            skipWhitespace()
            if (matchChar('(')) {
                val inner = parseExpression()
                if (!matchChar(')')) throw IllegalArgumentException("Missing ')'")
                return inner
            }
            val start = pos
            if (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) {
                while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
                return s.substring(start, pos).toDouble()
            }
            if (pos < s.length && s[pos].isLetter()) {
                while (pos < s.length && s[pos].isLetter()) pos++
                val fn = s.substring(start, pos).lowercase(Locale.US)
                if (fn == "pi") return Math.PI
                if (fn == "e") return Math.E
                if (!matchChar('(')) throw IllegalArgumentException("Expected '(' after function $fn")
                val arg = parseExpression()
                if (!matchChar(')')) throw IllegalArgumentException("Missing ')' after $fn")
                return when (fn) {
                    "sqrt" -> sqrt(arg)
                    "abs" -> abs(arg)
                    else -> throw IllegalArgumentException("Unsupported function '$fn'")
                }
            }
            throw IllegalArgumentException("Unexpected character at index $pos")
        }
    }
}
