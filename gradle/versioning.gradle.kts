import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.io.File

private object VersioningOps {
    fun runGit(workDir: File, vararg args: String): Pair<Int, String> {
        return try {
            val process = ProcessBuilder(listOf("git") + args)
                .directory(workDir)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().readText().trim()
            val code = process.waitFor()
            code to output
        } catch (e: Exception) {
            -1 to (e.message ?: "git execution failed")
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun loadVersionManifest(versionFile: File): Map<String, Any?> {
        if (!versionFile.exists()) {
            throw GradleException("Missing version.json at repository root: ${versionFile.absolutePath}")
        }
        return JsonSlurper().parse(versionFile) as Map<String, Any?>
    }

    fun resolveChannel(versionFile: File, requestedChannel: String?): String {
        val manifest = loadVersionManifest(versionFile)
        val defaultChannel = (manifest["activeChannel"] as? String)?.lowercase() ?: "stable"
        val requested = requestedChannel?.lowercase() ?: defaultChannel
        if (requested !in setOf("stable", "beta")) {
            throw GradleException("Invalid releaseChannel '$requested'. Must be 'stable' or 'beta'.")
        }
        return requested
    }

    @Suppress("UNCHECKED_CAST")
    fun resolveChannelData(versionFile: File, channel: String): Map<String, Any?> {
        val manifest = loadVersionManifest(versionFile)
        val channels = manifest["channels"] as? Map<String, Any?>
            ?: throw GradleException("version.json missing 'channels' object.")
        return channels[channel] as? Map<String, Any?>
            ?: throw GradleException("version.json missing channel '$channel'.")
    }
}

val versionJsonFile: File = rootProject.file("version.json")
val repoRootDir: File = rootProject.projectDir
val changelogOutFile: File = rootProject.file("CHANGELOG.md")
val releaseNotesOutDir: File = rootProject.layout.buildDirectory.dir("release").get().asFile
val requestedReleaseChannel: String? = (findProperty("releaseChannel") as? String)?.lowercase()
val strictGitMode: Boolean = (findProperty("strictGit") as? String)?.toBooleanStrictOrNull() ?: false

val resolvedChannel: String = VersioningOps.resolveChannel(versionJsonFile, requestedReleaseChannel)
val resolvedChannelMap: Map<String, Any?> = VersioningOps.resolveChannelData(versionJsonFile, resolvedChannel)
val resolvedManifest: Map<String, Any?> = VersioningOps.loadVersionManifest(versionJsonFile)

extra["nexoAppVersionCode"] = (resolvedChannelMap["versionCode"] as Number).toInt()
extra["nexoAppVersionName"] = resolvedChannelMap["versionName"] as String
extra["nexoAppChannel"] = resolvedChannel
extra["nexoMinSupportedVersionCode"] = (resolvedManifest["minimumSupportedVersionCode"] as Number).toInt()
extra["nexoGithubRepoUrl"] = ((resolvedManifest["repository"] as? Map<*, *>)?.get("url") as? String).orEmpty()

tasks.register("printVersionInfo") {
    group = "versioning"
    description = "Prints resolved NexoTTS version metadata from version.json for the active channel."
    val vFile = versionJsonFile
    val reqCh = requestedReleaseChannel
    doLast {
        val manifest = VersioningOps.loadVersionManifest(vFile)
        val channel = VersioningOps.resolveChannel(vFile, reqCh)
        val chData = VersioningOps.resolveChannelData(vFile, channel)
        val payload = mapOf(
            "applicationId" to manifest["applicationId"],
            "appName" to manifest["appName"],
            "channel" to channel,
            "versionName" to chData["versionName"],
            "versionCode" to chData["versionCode"],
            "tag" to chData["tag"],
            "status" to chData["status"],
            "minimumSupportedVersionCode" to manifest["minimumSupportedVersionCode"],
            "latestVersionCode" to manifest["latestVersionCode"],
            "repository" to manifest["repository"]
        )
        println(JsonOutput.prettyPrint(JsonOutput.toJson(payload)))
    }
}

tasks.register("validateAppVersion") {
    group = "versioning"
    description = "Validates version.json integrity, monotonic versionCode, and Git history/tag consistency."
    val vFile = versionJsonFile
    val rootDir = repoRootDir
    val reqCh = requestedReleaseChannel
    val strictGit = strictGitMode
    doLast {
        val targetChannel = VersioningOps.resolveChannel(vFile, reqCh)
        val manifest = VersioningOps.loadVersionManifest(vFile)

        val schemaVersion = (manifest["schemaVersion"] as? Number)?.toInt()
            ?: throw GradleException("version.json missing schemaVersion.")
        if (schemaVersion != 1) {
            throw GradleException("Unsupported version.json schemaVersion: $schemaVersion")
        }

        val minSupported = (manifest["minimumSupportedVersionCode"] as? Number)?.toInt()
            ?: throw GradleException("version.json missing minimumSupportedVersionCode.")
        val latestCode = (manifest["latestVersionCode"] as? Number)?.toInt()
            ?: throw GradleException("version.json missing latestVersionCode.")

        @Suppress("UNCHECKED_CAST")
        val channels = manifest["channels"] as? Map<String, Map<String, Any?>>
            ?: throw GradleException("version.json missing channels.")
        val stable = channels["stable"] ?: throw GradleException("Missing stable channel.")
        val beta = channels["beta"] ?: throw GradleException("Missing beta channel.")

        val stableCode = (stable["versionCode"] as Number).toInt()
        val betaCode = (beta["versionCode"] as Number).toInt()
        val stableName = stable["versionName"] as String
        val betaName = beta["versionName"] as String

        if (stableCode < 1 || betaCode < 1) {
            throw GradleException("versionCode must be positive (>= 1).")
        }
        if (stableCode == betaCode) {
            throw GradleException("Stable ($stableCode) and Beta ($betaCode) cannot share the same versionCode.")
        }
        if (stableName == betaName) {
            throw GradleException("Stable and Beta cannot share the same versionName '$stableName'.")
        }
        val maxChannelCode = maxOf(stableCode, betaCode)
        if (latestCode < maxChannelCode) {
            throw GradleException("latestVersionCode ($latestCode) is lower than channel max ($maxChannelCode).")
        }
        if (minSupported > stableCode) {
            throw GradleException("minimumSupportedVersionCode ($minSupported) exceeds stable versionCode ($stableCode).")
        }

        @Suppress("UNCHECKED_CAST")
        val history = manifest["history"] as? List<Map<String, Any?>> ?: emptyList()
        val seenCodes = mutableMapOf<Int, Pair<String, String>>()
        val seenNamesByChannel = mutableMapOf<Pair<String, String>, Int>()

        for (entry in history) {
            val hChannel = (entry["channel"] as? String)?.lowercase()
                ?: throw GradleException("History entry missing channel.")
            val hName = entry["versionName"] as? String
                ?: throw GradleException("History entry missing versionName.")
            val hCode = (entry["versionCode"] as? Number)?.toInt()
                ?: throw GradleException("History entry missing versionCode.")
            val prevOwner = seenCodes[hCode]
            if (prevOwner != null && prevOwner != (hChannel to hName)) {
                throw GradleException("Duplicate versionCode $hCode in history for $hChannel:$hName and ${prevOwner.first}:${prevOwner.second}.")
            }
            seenCodes[hCode] = hChannel to hName

            val prevCode = seenNamesByChannel[hChannel to hName]
            if (prevCode != null && prevCode != hCode) {
                throw GradleException("Released versionName '$hName' on $hChannel changed versionCode from $prevCode to $hCode.")
            }
            seenNamesByChannel[hChannel to hName] = hCode
        }

        val targetData = channels[targetChannel]!!
        val targetCode = (targetData["versionCode"] as Number).toInt()
        val targetName = targetData["versionName"] as String
        val targetStatus = (targetData["status"] as? String)?.lowercase() ?: "draft"

        if (targetStatus != "released") {
            val maxHistCode = seenCodes.keys.maxOrNull() ?: 0
            if (targetCode <= maxHistCode) {
                throw GradleException(
                    "Target channel '$targetChannel' versionCode ($targetCode) must be strictly greater than max released code ($maxHistCode)."
                )
            }
            val codeConflict = seenCodes[targetCode]
            if (codeConflict != null && codeConflict != (targetChannel to targetName)) {
                throw GradleException("Target versionCode $targetCode was already used by ${codeConflict.first}:${codeConflict.second}.")
            }
        }

        val gitDir = File(rootDir, ".git")
        if (!gitDir.exists()) {
            if (strictGit) {
                throw GradleException("Git repository (.git) is required when strictGit=true.")
            }
            println("[validateAppVersion] Local schema & monotonicity passed (no .git directory present; Git history check skipped).")
            return@doLast
        }

        val (shallowCode, shallowOut) = VersioningOps.runGit(rootDir, "rev-parse", "--is-shallow-repository")
        if (shallowCode != 0) {
            throw GradleException("Unable to inspect Git repository: $shallowOut")
        }
        if (shallowOut == "true") {
            throw GradleException("Shallow Git clone detected. Full Git history (fetch-depth: 0) is required to validate version history.")
        }

        val (logCode, commitListRaw) = VersioningOps.runGit(rootDir, "log", "--format=%H", "--", "version.json")
        if (logCode == 0 && commitListRaw.isNotBlank()) {
            val historicalCommits = commitListRaw.lines().filter { it.isNotBlank() }
            var highestHistoricalReleasedCode = 0
            val historicalIdentity = mutableMapOf<Pair<String, String>, Int>()
            val historicalUsedCodes = mutableMapOf<Int, Pair<String, String>>()

            for (sha in historicalCommits) {
                val (showCode, jsonText) = VersioningOps.runGit(rootDir, "show", "$sha:version.json")
                if (showCode != 0 || jsonText.isBlank()) continue
                @Suppress("UNCHECKED_CAST")
                val oldManifest = JsonSlurper().parseText(jsonText) as? Map<String, Any?> ?: continue
                @Suppress("UNCHECKED_CAST")
                val oldChannels = oldManifest["channels"] as? Map<String, Map<String, Any?>> ?: continue
                for ((ch, chObj) in oldChannels) {
                    val status = (chObj["status"] as? String)?.lowercase()
                    val vName = chObj["versionName"] as? String ?: continue
                    val vCode = (chObj["versionCode"] as? Number)?.toInt() ?: continue
                    if (status == "released") {
                        highestHistoricalReleasedCode = maxOf(highestHistoricalReleasedCode, vCode)
                        val oldCode = historicalIdentity[ch to vName]
                        if (oldCode != null && oldCode != vCode) {
                            throw GradleException("Git history shows $ch:$vName changed versionCode ($oldCode -> $vCode).")
                        }
                        historicalIdentity[ch to vName] = vCode
                        val existingOwner = historicalUsedCodes[vCode]
                        if (existingOwner != null && existingOwner != (ch to vName)) {
                            throw GradleException("Git history shows versionCode $vCode reused across $existingOwner and $ch:$vName.")
                        }
                        historicalUsedCodes[vCode] = ch to vName
                    }
                }
            }

            for ((ch, chObj) in channels) {
                val vName = chObj["versionName"] as String
                val vCode = (chObj["versionCode"] as Number).toInt()
                val status = (chObj["status"] as? String)?.lowercase() ?: "draft"
                val oldCode = historicalIdentity[ch to vName]
                if (oldCode != null && oldCode != vCode) {
                    throw GradleException("Released version $ch:$vName cannot change versionCode from $oldCode to $vCode.")
                }
                val owner = historicalUsedCodes[vCode]
                if (owner != null && owner != (ch to vName)) {
                    throw GradleException("versionCode $vCode was already released as ${owner.first}:${owner.second}.")
                }
                if (status != "released" && vCode <= highestHistoricalReleasedCode) {
                    throw GradleException("Unreleased $ch versionCode ($vCode) must be > highest Git released code ($highestHistoricalReleasedCode).")
                }
            }
        }

        for (entry in history) {
            val status = (entry["status"] as? String)?.lowercase() ?: "released"
            if (status != "released") continue
            val tag = entry["tag"] as? String
                ?: throw GradleException("Released history entry missing 'tag'.")
            val recordedSha = entry["commitSha"] as? String ?: ""
            val (tagCheck, tagCommit) = VersioningOps.runGit(rootDir, "rev-list", "-n", "1", "refs/tags/$tag")
            if (tagCheck != 0 || tagCommit.isBlank()) {
                throw GradleException("Missing release Git tag '$tag' for released version ${entry["versionName"]}.")
            }
            if (recordedSha.isNotBlank() && !tagCommit.startsWith(recordedSha) && !recordedSha.startsWith(tagCommit)) {
                throw GradleException("Release tag '$tag' points to $tagCommit, expected $recordedSha.")
            }
        }

        println("[validateAppVersion] Verified $targetChannel ${targetData["versionName"]} ($targetCode) cleanly against Git history & tags.")
    }
}

tasks.register("generateChangelog") {
    group = "versioning"
    description = "Generates channel-separated CHANGELOG.md and release notes from version.json and Git history."
    val vFile = versionJsonFile
    val reqCh = requestedReleaseChannel
    val outChangelog = changelogOutFile
    val outReleaseDir = releaseNotesOutDir
    val rootDir = repoRootDir
    doLast {
        val targetChannel = VersioningOps.resolveChannel(vFile, reqCh)
        val manifest = VersioningOps.loadVersionManifest(vFile)
        @Suppress("UNCHECKED_CAST")
        val channels = manifest["channels"] as Map<String, Map<String, Any?>>
        @Suppress("UNCHECKED_CAST")
        val history = manifest["history"] as? List<Map<String, Any?>> ?: emptyList()

        val stableEntries = history.filter { (it["channel"] as? String)?.lowercase() == "stable" }
        val betaEntries = history.filter { (it["channel"] as? String)?.lowercase() == "beta" }

        fun formatSection(title: String, entries: List<Map<String, Any?>>, activeDraft: Map<String, Any?>?): String {
            val sb = StringBuilder()
            sb.append("## ").append(title).append("\n\n")
            if (activeDraft != null && (activeDraft["status"] as? String)?.lowercase() != "released") {
                sb.append("### ${activeDraft["versionName"]} (code ${activeDraft["versionCode"]} · pending)\n")
                @Suppress("UNCHECKED_CAST")
                val notes = activeDraft["releaseNotes"] as? List<String> ?: emptyList()
                for (note in notes) sb.append("- ").append(note).append("\n")
                sb.append("\n")
            }
            if (entries.isEmpty()) {
                sb.append("_No published releases yet._\n\n")
            } else {
                for (entry in entries.reversed()) {
                    val date = (entry["releasedAt"] as? String).orEmpty().ifBlank { "unreleased" }
                    sb.append("### ${entry["versionName"]} (code ${entry["versionCode"]} · $date)\n")
                    @Suppress("UNCHECKED_CAST")
                    val notes = entry["releaseNotes"] as? List<String> ?: emptyList()
                    for (note in notes) sb.append("- ").append(note).append("\n")
                    sb.append("\n")
                }
            }
            return sb.toString()
        }

        val fullChangelog = StringBuilder()
        fullChangelog.append("# NexoTTS Changelog\n\n")
        fullChangelog.append(formatSection("Stable Releases", stableEntries, channels["stable"]))
        fullChangelog.append(formatSection("Beta Releases", betaEntries, channels["beta"]))
        outChangelog.writeText(fullChangelog.toString())

        val activeData = channels[targetChannel]!!
        outReleaseDir.mkdirs()
        val notesFile = File(outReleaseDir, "RELEASE_NOTES.md")
        val releaseMd = buildString {
            append("# NexoTTS ${activeData["versionName"]} (${targetChannel.uppercase()})\n\n")
            append("- **Version Code**: ${activeData["versionCode"]}\n")
            append("- **Channel**: $targetChannel\n")
            append("- **Tag**: ${activeData["tag"]}\n\n")
            append("## Changes\n\n")
            @Suppress("UNCHECKED_CAST")
            val notes = activeData["releaseNotes"] as? List<String> ?: emptyList()
            for (note in notes) append("- ").append(note).append("\n")
        }
        notesFile.writeText(releaseMd)
        println("[generateChangelog] Wrote CHANGELOG.md and ${notesFile.relativeTo(rootDir)}")
    }
}
