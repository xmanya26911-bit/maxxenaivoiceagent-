package com.example.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.example.BuildConfig
import com.google.android.play.core.appupdate.AppUpdateInfo
import com.google.android.play.core.appupdate.AppUpdateManager
import com.google.android.play.core.appupdate.AppUpdateManagerFactory
import com.google.android.play.core.appupdate.AppUpdateOptions
import com.google.android.play.core.install.InstallStateUpdatedListener
import com.google.android.play.core.install.model.AppUpdateType
import com.google.android.play.core.install.model.InstallStatus
import com.google.android.play.core.install.model.UpdateAvailability
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

sealed class AppUpdateState {
    data object Idle : AppUpdateState()
    data object Checking : AppUpdateState()
    data class UpToDate(
        val currentVersion: String,
        val versionCode: Int,
        val detail: String,
    ) : AppUpdateState()
    data class PlayUpdateAvailable(
        val availableVersionCode: Int,
        val stalenessDays: Int?,
    ) : AppUpdateState()
    data class PlayUpdateDownloading(val progressPercent: Int) : AppUpdateState()
    data object PlayUpdateDownloaded : AppUpdateState()
    data class ReleaseFeedUpdateAvailable(
        val latestVersionName: String,
        val latestVersionCode: Int,
        val releaseNotes: String,
        val releaseUrl: String,
    ) : AppUpdateState()
    data class Error(val message: String) : AppUpdateState()
}

data class ParsedUpdateManifest(
    val latestVersionCode: Int,
    val latestVersionName: String,
    val releaseNotes: String,
    val releasePageUrl: String,
    val isNewerThanCurrent: Boolean,
)

object UpdateManifestParser {

    private val moshi = Moshi.Builder().build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java),
    )

    fun validateHttpsUrl(rawUrl: String): Result<String> {
        val clean = rawUrl.trim()
        if (clean.isEmpty()) {
            return Result.failure(IllegalArgumentException("Release feed URL cannot be empty."))
        }
        val parsed = clean.toHttpUrlOrNull()
            ?: return Result.failure(IllegalArgumentException("Malformed release feed URL."))
        if (!parsed.scheme.equals("https", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Update feed URL must use https://."))
        }
        return Result.success(parsed.toString())
    }

    fun parseAndCompare(
        jsonBody: String,
        currentVersionCode: Int,
        currentVersionName: String,
        fallbackStoreUrl: String,
    ): Result<ParsedUpdateManifest> {
        return runCatching {
            val map = mapAdapter.fromJson(jsonBody)
                ?: throw IllegalArgumentException("Empty update manifest JSON.")

            // Supports either explicit JSON manifest {versionCode, versionName, releaseNotes, updateUrl}
            // or GitHub Releases API {tag_name, name, body, html_url}
            val parsedCode = (map["versionCode"] as? Number)?.toInt() ?: -1
            val parsedName = (map["versionName"] as? String).orEmpty().trim()
                .ifBlank { (map["tag_name"] as? String).orEmpty().trim().removePrefix("v").removePrefix("V") }
                .ifBlank { (map["name"] as? String).orEmpty().trim() }
                .ifBlank { currentVersionName }

            val notes = (map["releaseNotes"] as? String).orEmpty().trim()
                .ifBlank { (map["body"] as? String).orEmpty().trim() }
                .ifBlank { "New MAXXENVOICE release available." }
                .take(400)

            val rawUrl = (map["updateUrl"] as? String).orEmpty().trim()
                .ifBlank { (map["html_url"] as? String).orEmpty().trim() }
                .ifBlank { fallbackStoreUrl }

            val safeUrl = validateHttpsUrl(rawUrl).getOrElse { fallbackStoreUrl }

            val isNewer = when {
                parsedCode > 0 -> parsedCode > currentVersionCode
                else -> compareSemver(parsedName, currentVersionName) > 0
            }

            ParsedUpdateManifest(
                latestVersionCode = if (parsedCode > 0) parsedCode else currentVersionCode,
                latestVersionName = parsedName,
                releaseNotes = notes,
                releasePageUrl = safeUrl,
                isNewerThanCurrent = isNewer,
            )
        }
    }

    fun compareSemver(remote: String, local: String): Int {
        val rParts = remote.trim().split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.mapNotNull { it.toIntOrNull() }
        val lParts = local.trim().split(Regex("[^0-9]+")).filter { it.isNotEmpty() }.mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }
}

/**
 * Play-Policy-Compliant Auto-Update Controller:
 * 1) Uses Google Play In-App Updates (AppUpdateManager) when installed via Play Store.
 * 2) Supports optional user-configured HTTPS Release Manifest feed (or Play Store listing link)
 *    opening official release/store pages via Intent.ACTION_VIEW without dynamic APK/DEX loading.
 */
class AppUpdateController(private val context: Context) {

    private val playStoreUrl: String =
        "https://play.google.com/store/apps/details?id=${context.packageName}"

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    private val playUpdateManager: AppUpdateManager? = runCatching {
        AppUpdateManagerFactory.create(context)
    }.getOrNull()

    private var cachedPlayUpdateInfo: AppUpdateInfo? = null

    private val _state = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val state: StateFlow<AppUpdateState> = _state.asStateFlow()

    private val installListener = InstallStateUpdatedListener { installState ->
        when (installState.installStatus()) {
            InstallStatus.DOWNLOADING -> {
                val total = installState.totalBytesToDownload().coerceAtLeast(1L)
                val progress = ((installState.bytesDownloaded() * 100L) / total).toInt().coerceIn(0, 100)
                _state.value = AppUpdateState.PlayUpdateDownloading(progress)
            }
            InstallStatus.DOWNLOADED -> {
                _state.value = AppUpdateState.PlayUpdateDownloaded
            }
            InstallStatus.INSTALLED -> {
                _state.value = AppUpdateState.UpToDate(
                    currentVersion = BuildConfig.VERSION_NAME,
                    versionCode = BuildConfig.VERSION_CODE,
                    detail = "Updated to v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}).",
                )
            }
            else -> Unit
        }
    }

    init {
        runCatching { playUpdateManager?.registerListener(installListener) }
    }

    suspend fun checkForUpdates(customFeedUrl: String = "") {
        _state.value = AppUpdateState.Checking

        // Step 1: If user configured a custom HTTPS release manifest URL, check it cleanly
        val trimmedFeed = customFeedUrl.trim()
        if (trimmedFeed.isNotEmpty()) {
            val manifestState = checkHttpsManifestFeed(trimmedFeed)
            if (manifestState != null) {
                _state.value = manifestState
                return
            }
        }

        // Step 2: Check Google Play In-App Update API
        val playInfo = fetchPlayUpdateInfo()
        if (playInfo != null) {
            cachedPlayUpdateInfo = playInfo
            if (playInfo.installStatus() == InstallStatus.DOWNLOADED) {
                _state.value = AppUpdateState.PlayUpdateDownloaded
                return
            }
            if (playInfo.updateAvailability() == UpdateAvailability.UPDATE_AVAILABLE &&
                (playInfo.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) || playInfo.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE))
            ) {
                _state.value = AppUpdateState.PlayUpdateAvailable(
                    availableVersionCode = playInfo.availableVersionCode(),
                    stalenessDays = playInfo.clientVersionStalenessDays(),
                )
                return
            }
            if (playInfo.updateAvailability() == UpdateAvailability.UPDATE_NOT_AVAILABLE) {
                _state.value = AppUpdateState.UpToDate(
                    currentVersion = BuildConfig.VERSION_NAME,
                    versionCode = BuildConfig.VERSION_CODE,
                    detail = "Up to date via Google Play • v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}).",
                )
                return
            }
        }

        // Step 3: Local/sideloaded build where Play Store in-app updates aren't bound
        _state.value = AppUpdateState.UpToDate(
            currentVersion = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            detail = "Current build v${BuildConfig.VERSION_NAME} (#${BuildConfig.VERSION_CODE}). Add an HTTPS release feed URL or open Play Store to check store releases.",
        )
    }

    private suspend fun checkHttpsManifestFeed(rawUrl: String): AppUpdateState? = withContext(Dispatchers.IO) {
        val validUrl = UpdateManifestParser.validateHttpsUrl(rawUrl).getOrElse { err ->
            return@withContext AppUpdateState.Error(err.message ?: "Invalid HTTPS update feed URL.")
        }

        runCatching {
            val req = Request.Builder()
                .url(validUrl)
                .addHeader("Accept", "application/json")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext AppUpdateState.Error("Update feed returned HTTP ${resp.code}.")
                }
                val body = resp.body?.string().orEmpty()
                val parsed = UpdateManifestParser.parseAndCompare(
                    jsonBody = body,
                    currentVersionCode = BuildConfig.VERSION_CODE,
                    currentVersionName = BuildConfig.VERSION_NAME,
                    fallbackStoreUrl = playStoreUrl,
                ).getOrElse { parseErr ->
                    return@withContext AppUpdateState.Error("Malformed update JSON: ${parseErr.message}")
                }

                if (parsed.isNewerThanCurrent) {
                    AppUpdateState.ReleaseFeedUpdateAvailable(
                        latestVersionName = parsed.latestVersionName,
                        latestVersionCode = parsed.latestVersionCode,
                        releaseNotes = parsed.releaseNotes,
                        releaseUrl = parsed.releasePageUrl,
                    )
                } else {
                    AppUpdateState.UpToDate(
                        currentVersion = BuildConfig.VERSION_NAME,
                        versionCode = BuildConfig.VERSION_CODE,
                        detail = "Up to date • v${BuildConfig.VERSION_NAME} (#${BuildConfig.VERSION_CODE}) matches release feed.",
                    )
                }
            }
        }.getOrElse { err ->
            AppUpdateState.Error("Update check failed: ${err.message ?: "Network error"}")
        }
    }

    private suspend fun fetchPlayUpdateInfo(): AppUpdateInfo? = suspendCancellableCoroutine { cont ->
        val mgr = playUpdateManager
        if (mgr == null) {
            cont.resume(null)
            return@suspendCancellableCoroutine
        }
        mgr.appUpdateInfo
            .addOnSuccessListener { info ->
                if (cont.isActive) cont.resume(info)
            }
            .addOnFailureListener {
                if (cont.isActive) cont.resume(null)
            }
    }

    fun startPlayUpdateFlow(launcher: ActivityResultLauncher<IntentSenderRequest>): Boolean {
        val mgr = playUpdateManager ?: return false
        val info = cachedPlayUpdateInfo ?: return false
        val type = when {
            info.isUpdateTypeAllowed(AppUpdateType.FLEXIBLE) -> AppUpdateType.FLEXIBLE
            info.isUpdateTypeAllowed(AppUpdateType.IMMEDIATE) -> AppUpdateType.IMMEDIATE
            else -> return false
        }
        return runCatching {
            mgr.startUpdateFlowForResult(
                info,
                launcher,
                AppUpdateOptions.defaultOptions(type),
            )
        }.getOrDefault(false)
    }

    fun completePlayUpdate() {
        runCatching { playUpdateManager?.completeUpdate() }
    }

    fun openExternalReleaseOrStoreIntent(customUrl: String? = null): Intent {
        val target = customUrl?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: playStoreUrl
        return Intent(Intent.ACTION_VIEW, Uri.parse(target)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun release() {
        runCatching { playUpdateManager?.unregisterListener(installListener) }
    }
}
