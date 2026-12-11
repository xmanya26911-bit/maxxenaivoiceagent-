package com.example.core.workspace

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.util.Base64
import androidx.activity.result.IntentSenderRequest
import com.example.core.security.SensitiveDataFilter
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object WorkspaceScopes {
    const val CALENDAR_READONLY = "https://www.googleapis.com/auth/calendar.readonly"
    const val CALENDAR_EVENTS = "https://www.googleapis.com/auth/calendar.events"
    const val GMAIL_READONLY = "https://www.googleapis.com/auth/gmail.readonly"
    const val GMAIL_COMPOSE = "https://www.googleapis.com/auth/gmail.compose"
    const val TASKS = "https://www.googleapis.com/auth/tasks"
    const val USERINFO_EMAIL = "https://www.googleapis.com/auth/userinfo.email"

    val allScopes: List<Scope> = listOf(
        Scope(CALENDAR_READONLY),
        Scope(CALENDAR_EVENTS),
        Scope(GMAIL_READONLY),
        Scope(GMAIL_COMPOSE),
        Scope(TASKS),
        Scope(USERINFO_EMAIL),
    )
}

data class WorkspaceConnectionState(
    val isConnected: Boolean = false,
    val accountEmail: String? = null,
    val grantedScopeCount: Int = 0,
    val isAuthorizing: Boolean = false,
    val statusMessage: String = "Google Workspace disconnected. Connect to enable Calendar, Gmail, Tasks & Morning Briefings.",
)

data class CalendarEventSummary(
    val id: String,
    val summary: String,
    val startIso: String,
    val endIso: String,
    val location: String?,
)

data class GmailMessageSummary(
    val id: String,
    val from: String,
    val subject: String,
    val snippet: String,
)

data class GoogleTaskItem(
    val id: String,
    val title: String,
    val notes: String?,
    val due: String?,
    val status: String,
)

@JsonClass(generateAdapter = true)
data class UserInfoResponse(val email: String? = null)

@JsonClass(generateAdapter = true)
data class CalendarEventsListResponse(val items: List<CalendarEventDto>? = null)

@JsonClass(generateAdapter = true)
data class CalendarEventDto(
    val id: String? = null,
    val summary: String? = null,
    val location: String? = null,
    val start: CalendarDateTimeDto? = null,
    val end: CalendarDateTimeDto? = null,
)

@JsonClass(generateAdapter = true)
data class CalendarDateTimeDto(
    val dateTime: String? = null,
    val date: String? = null,
    val timeZone: String? = null,
)

@JsonClass(generateAdapter = true)
data class GmailMessagesListResponse(val messages: List<GmailMessageRefDto>? = null)

@JsonClass(generateAdapter = true)
data class GmailMessageRefDto(val id: String? = null)

@JsonClass(generateAdapter = true)
data class GmailMessageDetailDto(
    val id: String? = null,
    val snippet: String? = null,
    val payload: GmailPayloadDto? = null,
)

@JsonClass(generateAdapter = true)
data class GmailPayloadDto(val headers: List<GmailHeaderDto>? = null)

@JsonClass(generateAdapter = true)
data class GmailHeaderDto(val name: String? = null, val value: String? = null)

@JsonClass(generateAdapter = true)
data class GoogleTasksListResponse(val items: List<GoogleTaskDto>? = null)

@JsonClass(generateAdapter = true)
data class GoogleTaskDto(
    val id: String? = null,
    val title: String? = null,
    val notes: String? = null,
    val due: String? = null,
    val status: String? = null,
)

class WorkspaceAuthManager(
    private val context: Context,
) {
    private val _connectionState = MutableStateFlow(WorkspaceConnectionState())
    val connectionState: StateFlow<WorkspaceConnectionState> = _connectionState.asStateFlow()

    @Volatile
    private var cachedAccessToken: String? = null

    @Volatile
    private var tokenAcquiredAtMs: Long = 0L

    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun beginAuthorization(
        activity: Activity? = null,
        launchConsent: (IntentSenderRequest) -> Unit,
    ) {
        _connectionState.value = _connectionState.value.copy(
            isAuthorizing = true,
            statusMessage = "Requesting Google Workspace authorization...",
        )
        val authClient = if (activity != null) {
            Identity.getAuthorizationClient(activity)
        } else {
            Identity.getAuthorizationClient(context)
        }
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(WorkspaceScopes.allScopes)
            .build()

        authClient.authorize(request)
            .addOnSuccessListener { result ->
                if (result.hasResolution()) {
                    val pendingIntent = result.pendingIntent
                    if (pendingIntent != null) {
                        runCatching {
                            launchConsent(IntentSenderRequest.Builder(pendingIntent).build())
                        }.onFailure { err ->
                            _connectionState.value = _connectionState.value.copy(
                                isAuthorizing = false,
                                statusMessage = "Could not open Google consent dialog: ${err.message}",
                            )
                        }
                    } else {
                        _connectionState.value = _connectionState.value.copy(
                            isAuthorizing = false,
                            statusMessage = "Google consent UI was unavailable.",
                        )
                    }
                } else {
                    applyAuthorizedResult(result)
                }
            }
            .addOnFailureListener { err ->
                _connectionState.value = _connectionState.value.copy(
                    isConnected = false,
                    isAuthorizing = false,
                    statusMessage = "Google Workspace authorization failed: ${err.localizedMessage ?: "Play Services unavailable"}",
                )
            }
    }

    fun handleConsentActivityResult(data: Intent?) {
        if (data == null) {
            _connectionState.value = _connectionState.value.copy(
                isAuthorizing = false,
                statusMessage = "Google Workspace sign-in cancelled.",
            )
            return
        }
        runCatching {
            val result = Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data)
            applyAuthorizedResult(result)
        }.onFailure { err ->
            _connectionState.value = _connectionState.value.copy(
                isConnected = false,
                isAuthorizing = false,
                statusMessage = "Authorization verification failed: ${err.message}",
            )
        }
    }

    private fun applyAuthorizedResult(result: AuthorizationResult) {
        val token = result.accessToken
        if (token.isNullOrBlank()) {
            _connectionState.value = _connectionState.value.copy(
                isConnected = false,
                isAuthorizing = false,
                statusMessage = "Authorization completed without an active access token.",
            )
            return
        }
        cachedAccessToken = token
        tokenAcquiredAtMs = System.currentTimeMillis()
        val scopeCount = result.grantedScopes.size.coerceAtLeast(WorkspaceScopes.allScopes.size)
        _connectionState.value = WorkspaceConnectionState(
            isConnected = true,
            accountEmail = _connectionState.value.accountEmail,
            grantedScopeCount = scopeCount,
            isAuthorizing = false,
            statusMessage = "Connected to Google Workspace ($scopeCount scopes).",
        )
    }

    suspend fun getValidAccessToken(): String? {
        val existing = cachedAccessToken
        val ageMs = System.currentTimeMillis() - tokenAcquiredAtMs
        if (!existing.isNullOrBlank() && ageMs < 45 * 60 * 1000L) {
            return existing
        }
        if (!_connectionState.value.isConnected && existing.isNullOrBlank()) {
            return null
        }
        return runCatching {
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(WorkspaceScopes.allScopes)
                .build()
            val result = suspendCancellableCoroutine<AuthorizationResult> { cont ->
                Identity.getAuthorizationClient(context).authorize(request)
                    .addOnSuccessListener { res -> if (cont.isActive) cont.resume(res) }
                    .addOnFailureListener { e -> if (cont.isActive) cont.resumeWithException(e) }
            }
            if (!result.hasResolution() && !result.accessToken.isNullOrBlank()) {
                applyAuthorizedResult(result)
                result.accessToken
            } else {
                existing
            }
        }.getOrNull()
    }

    suspend fun refreshAccountProfile() = withContext(Dispatchers.IO) {
        val token = getValidAccessToken() ?: return@withContext
        val req = Request.Builder()
            .url("https://www.googleapis.com/oauth2/v2/userinfo")
            .header("Authorization", "Bearer $token")
            .get()
            .build()
        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val body = resp.body?.string().orEmpty()
                    val parsed = moshi.adapter(UserInfoResponse::class.java).fromJson(body)
                    val email = parsed?.email?.takeIf { it.isNotBlank() }
                    if (email != null) {
                        _connectionState.value = _connectionState.value.copy(
                            isConnected = true,
                            accountEmail = email,
                            statusMessage = "Connected as $email",
                        )
                    }
                }
            }
        }
    }

    fun disconnect() {
        cachedAccessToken = null
        tokenAcquiredAtMs = 0L
        runCatching { Identity.getSignInClient(context).signOut() }
        _connectionState.value = WorkspaceConnectionState(
            isConnected = false,
            accountEmail = null,
            grantedScopeCount = 0,
            isAuthorizing = false,
            statusMessage = "Google Workspace disconnected.",
        )
    }
}

class GoogleWorkspaceClient(
    private val authManager: WorkspaceAuthManager,
) {
    private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    private val mapAdapter = moshi.adapter<Map<String, Any>>(mapType)
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    suspend fun getUpcomingCalendarEvents(
        maxResults: Int = 6,
        hoursAhead: Int = 24,
    ): Result<List<CalendarEventSummary>> = withContext(Dispatchers.IO) {
        val token = authManager.getValidAccessToken()
            ?: return@withContext Result.failure(IllegalStateException("Google Workspace is not connected. Tap Connect Google Workspace in the Dashboard first."))

        val now = Date()
        val endCal = Calendar.getInstance().apply {
            time = now
            add(Calendar.HOUR_OF_DAY, hoursAhead.coerceIn(1, 168))
        }
        val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
        val timeMin = URLEncoder.encode(isoFormat.format(now), "UTF-8")
        val timeMax = URLEncoder.encode(isoFormat.format(endCal.time), "UTF-8")

        val url = "https://www.googleapis.com/calendar/v3/calendars/primary/events" +
            "?singleEvents=true&orderBy=startTime&timeMin=$timeMin&timeMax=$timeMax&maxResults=${maxResults.coerceIn(1, 20)}"

        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Google Calendar returned HTTP ${resp.code}.")
                }
                val parsed = moshi.adapter(CalendarEventsListResponse::class.java).fromJson(raw)
                parsed?.items.orEmpty().map { dto ->
                    CalendarEventSummary(
                        id = dto.id.orEmpty(),
                        summary = SensitiveDataFilter.redact(dto.summary?.ifBlank { "(Untitled Event)" } ?: "(Untitled Event)"),
                        startIso = dto.start?.dateTime ?: dto.start?.date ?: "",
                        endIso = dto.end?.dateTime ?: dto.end?.date ?: "",
                        location = dto.location?.let { SensitiveDataFilter.redact(it) },
                    )
                }
            }
        }
    }

    suspend fun createCalendarEvent(
        summary: String,
        startIsoOrTime: String?,
        durationMinutes: Int = 30,
        description: String? = null,
        location: String? = null,
    ): Result<CalendarEventSummary> = withContext(Dispatchers.IO) {
        val token = authManager.getValidAccessToken()
            ?: return@withContext Result.failure(IllegalStateException("Google Workspace is not connected. Connect your Google account in Dashboard first."))

        val cleanTitle = summary.trim().ifBlank { "MAXXENVOICE Event" }
        val (startStr, endStr) = resolveEventWindow(startIsoOrTime, durationMinutes.coerceIn(5, 480))
        val tzId = TimeZone.getDefault().id

        val payload = linkedMapOf<String, Any>(
            "summary" to cleanTitle,
            "start" to mapOf("dateTime" to startStr, "timeZone" to tzId),
            "end" to mapOf("dateTime" to endStr, "timeZone" to tzId),
        )
        if (!description.isNullOrBlank()) payload["description"] = description
        if (!location.isNullOrBlank()) payload["location"] = location

        val req = Request.Builder()
            .url("https://www.googleapis.com/calendar/v3/calendars/primary/events")
            .header("Authorization", "Bearer $token")
            .post(mapAdapter.toJson(payload).toRequestBody(jsonMediaType))
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Could not create calendar event (HTTP ${resp.code}).")
                }
                val dto = moshi.adapter(CalendarEventDto::class.java).fromJson(raw)
                CalendarEventSummary(
                    id = dto?.id.orEmpty(),
                    summary = dto?.summary ?: cleanTitle,
                    startIso = dto?.start?.dateTime ?: startStr,
                    endIso = dto?.end?.dateTime ?: endStr,
                    location = dto?.location ?: location,
                )
            }
        }
    }

    suspend fun listUnreadEmails(maxResults: Int = 5): Result<List<GmailMessageSummary>> = withContext(Dispatchers.IO) {
        val token = authManager.getValidAccessToken()
            ?: return@withContext Result.failure(IllegalStateException("Google Workspace is not connected. Connect your Google account in Dashboard first."))

        val listUrl = "https://www.googleapis.com/gmail/v1/users/me/messages?q=is:unread&maxResults=${maxResults.coerceIn(1, 10)}"
        val listReq = Request.Builder()
            .url(listUrl)
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        runCatching {
            val ids = httpClient.newCall(listReq).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Gmail returned HTTP ${resp.code}.")
                }
                moshi.adapter(GmailMessagesListResponse::class.java).fromJson(raw)?.messages.orEmpty()
                    .mapNotNull { it.id }
            }

            val detailAdapter = moshi.adapter(GmailMessageDetailDto::class.java)
            ids.mapNotNull { id ->
                val msgUrl = "https://www.googleapis.com/gmail/v1/users/me/messages/$id" +
                    "?format=metadata&metadataHeaders=From&metadataHeaders=Subject"
                val msgReq = Request.Builder()
                    .url(msgUrl)
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
                runCatching {
                    httpClient.newCall(msgReq).execute().use { resp ->
                        if (!resp.isSuccessful) return@runCatching null
                        val detail = detailAdapter.fromJson(resp.body?.string().orEmpty()) ?: return@runCatching null
                        val headers = detail.payload?.headers.orEmpty()
                        val from = headers.firstOrNull { it.name.equals("From", true) }?.value ?: "Unknown sender"
                        val subject = headers.firstOrNull { it.name.equals("Subject", true) }?.value ?: "(No subject)"
                        val snippet = detail.snippet.orEmpty()
                        // Filter out OTP / credential mails automatically for user safety
                        if (SensitiveDataFilter.containsSensitiveCredential("$subject $snippet")) {
                            GmailMessageSummary(
                                id = id,
                                from = SensitiveDataFilter.redact(from),
                                subject = "[Sensitive verification message hidden]",
                                snippet = "Contains a verification code or credential redacted by MAXXENVOICE security policy.",
                            )
                        } else {
                            GmailMessageSummary(
                                id = id,
                                from = SensitiveDataFilter.redact(from),
                                subject = SensitiveDataFilter.redact(subject),
                                snippet = SensitiveDataFilter.redact(snippet),
                            )
                        }
                    }
                }.getOrNull()
            }
        }
    }

    suspend fun sendOrDraftEmail(
        to: String,
        subject: String,
        body: String,
        sendImmediately: Boolean = true,
    ): Result<String> = withContext(Dispatchers.IO) {
        val token = authManager.getValidAccessToken()
            ?: return@withContext Result.failure(IllegalStateException("Google Workspace is not connected. Connect your Google account in Dashboard first."))

        val rfc2822 = buildString {
            append("To: ").append(to.trim()).append("\r\n")
            append("Subject: ").append(subject.trim().ifBlank { "Message from MAXXENVOICE" }).append("\r\n")
            append("MIME-Version: 1.0\r\n")
            append("Content-Type: text/plain; charset=UTF-8\r\n\r\n")
            append(body.trim())
        }
        val encoded = Base64.encodeToString(
            rfc2822.toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )

        val (url, jsonBody) = if (sendImmediately) {
            "https://www.googleapis.com/gmail/v1/users/me/messages/send" to
                mapAdapter.toJson(mapOf("raw" to encoded))
        } else {
            "https://www.googleapis.com/gmail/v1/users/me/drafts" to
                mapAdapter.toJson(mapOf("message" to mapOf("raw" to encoded)))
        }

        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .post(jsonBody.toRequestBody(jsonMediaType))
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Gmail failed with HTTP ${resp.code}.")
                }
                if (sendImmediately) "Email sent to $to." else "Saved Gmail draft to $to."
            }
        }
    }

    suspend fun listGoogleTasks(maxResults: Int = 8): Result<List<GoogleTaskItem>> = withContext(Dispatchers.IO) {
        val token = authManager.getValidAccessToken()
            ?: return@withContext Result.failure(IllegalStateException("Google Workspace is not connected. Connect your Google account in Dashboard first."))

        val url = "https://tasks.googleapis.com/tasks/v1/lists/@default/tasks?showCompleted=false&maxResults=${maxResults.coerceIn(1, 20)}"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .get()
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Google Tasks returned HTTP ${resp.code}.")
                }
                val parsed = moshi.adapter(GoogleTasksListResponse::class.java).fromJson(raw)
                parsed?.items.orEmpty()
                    .filter { !it.title.isNullOrBlank() }
                    .map { dto ->
                        GoogleTaskItem(
                            id = dto.id.orEmpty(),
                            title = SensitiveDataFilter.redact(dto.title.orEmpty()),
                            notes = dto.notes?.let { SensitiveDataFilter.redact(it) },
                            due = dto.due,
                            status = dto.status ?: "needsAction",
                        )
                    }
            }
        }
    }

    suspend fun addGoogleTask(title: String, notes: String? = null): Result<GoogleTaskItem> = withContext(Dispatchers.IO) {
        val token = authManager.getValidAccessToken()
            ?: return@withContext Result.failure(IllegalStateException("Google Workspace is not connected. Connect your Google account in Dashboard first."))

        val payload = linkedMapOf<String, Any>("title" to title.trim())
        if (!notes.isNullOrBlank()) payload["notes"] = notes.trim()

        val req = Request.Builder()
            .url("https://tasks.googleapis.com/tasks/v1/lists/@default/tasks")
            .header("Authorization", "Bearer $token")
            .post(mapAdapter.toJson(payload).toRequestBody(jsonMediaType))
            .build()

        runCatching {
            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Could not create Google Task (HTTP ${resp.code}).")
                }
                val dto = moshi.adapter(GoogleTaskDto::class.java).fromJson(raw)
                GoogleTaskItem(
                    id = dto?.id.orEmpty(),
                    title = dto?.title ?: title,
                    notes = dto?.notes ?: notes,
                    due = dto?.due,
                    status = dto?.status ?: "needsAction",
                )
            }
        }
    }

    private fun resolveEventWindow(startIsoOrTime: String?, durationMinutes: Int): Pair<String, String> {
        val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
        val startCal = Calendar.getInstance()
        val raw = startIsoOrTime?.trim().orEmpty()
        var parsed = false

        if (raw.contains("T")) {
            val patterns = listOf("yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss", "yyyy-MM-dd'T'HH:mm")
            for (p in patterns) {
                val dt = runCatching { SimpleDateFormat(p, Locale.US).parse(raw) }.getOrNull()
                if (dt != null) {
                    startCal.time = dt
                    parsed = true
                    break
                }
            }
        } else if (Regex("""\d{1,2}:\d{2}""").containsMatchIn(raw)) {
            val match = Regex("""(\d{1,2}):(\d{2})""").find(raw)
            if (match != null) {
                val hour = match.groupValues[1].toInt().coerceIn(0, 23)
                val minute = match.groupValues[2].toInt().coerceIn(0, 59)
                startCal.set(Calendar.HOUR_OF_DAY, hour)
                startCal.set(Calendar.MINUTE, minute)
                startCal.set(Calendar.SECOND, 0)
                if (startCal.timeInMillis < System.currentTimeMillis()) {
                    startCal.add(Calendar.DAY_OF_YEAR, 1)
                }
                parsed = true
            }
        }

        if (!parsed) {
            startCal.add(Calendar.HOUR_OF_DAY, 1)
            startCal.set(Calendar.MINUTE, 0)
            startCal.set(Calendar.SECOND, 0)
        }

        val endCal = (startCal.clone() as Calendar).apply {
            add(Calendar.MINUTE, durationMinutes)
        }
        return isoFormat.format(startCal.time) to isoFormat.format(endCal.time)
    }
}
