package com.nexo.tts.core.data

import com.nexo.tts.core.model.AppVersionInfo
import com.nexo.tts.core.model.ReleaseChannel
import com.nexo.tts.core.model.UpdateCheckResult
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
private data class GithubReleaseDto(
  val tag_name: String = "",
  val name: String = "",
  val body: String = "",
  val prerelease: Boolean = false,
  val draft: Boolean = false,
  val html_url: String = "",
  val published_at: String = "",
)

class UpdateRepository {
  private val client = OkHttpClient.Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .build()
  private val json = Json { ignoreUnknownKeys = true }

  suspend fun checkForUpdates(
    current: AppVersionInfo,
    channel: ReleaseChannel,
    repoUrl: String,
  ): UpdateCheckResult = withContext(Dispatchers.IO) {
    val slug = extractOwnerRepo(repoUrl)
      ?: return@withContext UpdateCheckResult.Error("Invalid GitHub repository URL: $repoUrl")

    runCatching {
      val req = Request.Builder()
        .url("https://api.github.com/repos/$slug/releases?per_page=15")
        .header("Accept", "application/vnd.github+json")
        .get()
        .build()

      client.newCall(req).execute().use { resp ->
        if (!resp.isSuccessful) {
          return@runCatching UpdateCheckResult.Error("GitHub Releases unavailable (HTTP ${resp.code}).")
        }
        val body = resp.body?.string().orEmpty()
        val releases = json.decodeFromString<List<GithubReleaseDto>>(body)
          .filterNot { it.draft }
          .filter { rel ->
            if (channel == ReleaseChannel.STABLE) !rel.prerelease else true
          }

        val candidate = releases.firstOrNull()
          ?: return@runCatching UpdateCheckResult.UpToDate(current.versionName)

        val remoteCode = extractVersionCode(candidate.body)
        val remoteVersionName = candidate.tag_name.removePrefix("beta-").removePrefix("v")
        val isNewer = when {
          remoteCode != null -> remoteCode > current.versionCode
          else -> compareSemver(remoteVersionName, current.versionName) > 0
        }

        if (!isNewer) {
          UpdateCheckResult.UpToDate(current.versionName)
        } else {
          val minCode = extractMinSupportedCode(candidate.body) ?: current.minimumSupportedVersionCode
          UpdateCheckResult.UpdateAvailable(
            latestVersionName = remoteVersionName,
            latestVersionCode = remoteCode,
            channel = if (candidate.prerelease) ReleaseChannel.BETA else ReleaseChannel.STABLE,
            releaseNotes = candidate.body.ifBlank { candidate.name },
            releaseUrl = candidate.html_url,
            publishedAt = candidate.published_at.take(10),
            mandatoryUpdate = current.versionCode < minCode,
          )
        }
      }
    }.getOrElse { err ->
      UpdateCheckResult.Error(err.message ?: "Unable to check for updates.")
    }
  }

  internal fun extractOwnerRepo(repoUrl: String): String? {
    val cleaned = repoUrl.trim().removeSuffix("/").removeSuffix(".git")
    val match = Regex("""github\.com/([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+)$""").find(cleaned)
    return match?.groupValues?.getOrNull(1)
      ?: cleaned.takeIf { it.count { ch -> ch == '/' } == 1 && !it.contains(" ") }
  }

  internal fun extractVersionCode(releaseBody: String): Int? {
    return Regex("""Version Code\*?\*?\s*:\s*(\d+)""", RegexOption.IGNORE_CASE)
      .find(releaseBody)?.groupValues?.getOrNull(1)?.toIntOrNull()
  }

  private fun extractMinSupportedCode(releaseBody: String): Int? {
    return Regex("""Minimum Supported\*?\*?\s*:\s*(\d+)""", RegexOption.IGNORE_CASE)
      .find(releaseBody)?.groupValues?.getOrNull(1)?.toIntOrNull()
  }

  internal fun compareSemver(a: String, b: String): Int {
    val pa = a.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val pb = b.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    val maxLen = maxOf(pa.size, pb.size)
    for (i in 0 until maxLen) {
      val va = pa.getOrElse(i) { 0 }
      val vb = pb.getOrElse(i) { 0 }
      if (va != vb) return va.compareTo(vb)
    }
    return 0
  }
}
