/*
 * Copyright (c) 2026 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.about

import android.os.Parcelable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.BuildConfig
import me.zhanghai.android.files.app.application
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

@Parcelize
class AppRelease(
    val tagName: String,
    val name: String,
    val body: String,
    val htmlUrl: String,
    val apkUrl: String,
    val apkSize: Long
) : Parcelable

val currentVersionTag: String
    get() = BuildConfig.RELEASE_TAG.ifEmpty { "v${BuildConfig.VERSION_NAME}" }

suspend fun fetchLatestRelease(): AppRelease = withContext(Dispatchers.IO) {
    val connection = openConnection(LATEST_RELEASE_API_URL)
    try {
        val responseCode = connection.responseCode
        if (responseCode != HttpURLConnection.HTTP_OK) {
            throw IOException("HTTP $responseCode")
        }
        val release = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
        val assets = release.optJSONArray("assets")
        var apkAsset: JSONObject? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val assetName = asset.optString("name")
                if (!assetName.endsWith(".apk")) {
                    continue
                }
                if (apkAsset == null || assetName == "app-release.apk") {
                    apkAsset = asset
                }
            }
        }
        apkAsset ?: throw NoSuchElementException()
        AppRelease(
            release.getString("tag_name"),
            release.optString("name"),
            release.optString("body"),
            release.optString("html_url"),
            apkAsset.getString("browser_download_url"),
            apkAsset.optLong("size")
        )
    } finally {
        connection.disconnect()
    }
}

fun isUpdateAvailable(remoteTag: String, currentTag: String = currentVersionTag): Boolean {
    val (remoteBase, remoteBuild) = parseVersionTag(remoteTag)
    val (currentBase, currentBuild) = parseVersionTag(currentTag)
    for (i in 0 until maxOf(remoteBase.size, currentBase.size)) {
        val remote = remoteBase.getOrElse(i) { 0 }
        val current = currentBase.getOrElse(i) { 0 }
        if (remote != current) {
            return remote > current
        }
    }
    return remoteBuild > currentBuild
}

private fun parseVersionTag(tag: String): Pair<List<Int>, Int> {
    val version = tag.trim().removePrefix("v").removePrefix("V")
    val base = version.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val build = version.substringAfter('-', "").split('.').lastOrNull()?.toIntOrNull() ?: 0
    return base to build
}

suspend fun downloadUpdateApk(
    release: AppRelease,
    target: File,
    onProgress: (received: Long, total: Long) -> Unit
) = withContext(Dispatchers.IO) {
    val connection = openConnection(release.apkUrl)
    try {
        val responseCode = connection.responseCode
        if (responseCode != HttpURLConnection.HTTP_OK) {
            throw IOException("HTTP $responseCode")
        }
        val total = connection.contentLength.toLong()
        target.parentFile?.mkdirs()
        var received = 0L
        connection.inputStream.use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    coroutineContext.ensureActive()
                    val bytesRead = input.read(buffer)
                    if (bytesRead == -1) {
                        break
                    }
                    output.write(buffer, 0, bytesRead)
                    received += bytesRead
                    onProgress(received, total)
                }
            }
        }
        if (total > 0 && received != total) {
            target.delete()
            throw IOException("Incomplete download: $received / $total")
        }
    } finally {
        connection.disconnect()
    }
}

fun updateApkFile(release: AppRelease): File {
    val fileName = "MaterialFiles-${release.tagName.replace(Regex("[^A-Za-z0-9._-]"), "_")}.apk"
    return File(File(application.cacheDir, "open_cache"), fileName)
}

private fun openConnection(url: String): HttpURLConnection =
    (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = READ_TIMEOUT_MS
        instanceFollowRedirects = true
        setRequestProperty("Accept", "application/vnd.github+json")
        setRequestProperty("User-Agent", "MaterialFiles-Fork/${BuildConfig.VERSION_NAME}")
    }

private const val LATEST_RELEASE_API_URL =
    "https://api.github.com/repos/MangTianYa/MaterialFiles/releases/latest"
private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 30_000