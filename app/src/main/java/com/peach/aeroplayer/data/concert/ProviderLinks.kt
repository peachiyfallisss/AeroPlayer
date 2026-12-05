package com.peach.aeroplayer.data.concert

import java.net.URI

/** Convert provider links to canonical public URLs; credentials and tracking parameters are never stored. */
internal object ProviderLinks {
    private val video = Regex("[A-Za-z0-9_-]{11}")
    private val playlist = Regex("[A-Za-z0-9_-]{2,120}")
    private val bv = Regex("BV[A-Za-z0-9]{10}")

    fun fromVideoId(id: String): String? = if (video.matches(id)) "https://music.youtube.com/watch?v=$id" else null

    fun fromPlaylistId(id: String): String? = if (playlist.matches(id)) "https://music.youtube.com/playlist?list=$id" else null

    fun youtubePlaylistId(input: String): String? = normalize(input)?.takeIf { it.startsWith("https://music.youtube.com/playlist?") }
        ?.substringAfter("?list=")

    fun isYouTubeKey(input: String) = Regex("[A-Za-z0-9_-]{20,120}").matches(input.trim())

    fun bilibiliLookupLink(input: String): String? {
        val value = input.trim()
        if (bv.matches(value)) return "https://www.bilibili.com/video/$value/"
        return normalize(value)?.takeIf { it.startsWith("https://www.bilibili.com/video/") }
    }

    fun bilibiliPartLink(id: String, part: Int): String? = if (bv.matches(id) && part in 1..10_000)
        "https://www.bilibili.com/video/$id/?p=$part" else null

    data class VideoEmbed(val host: String, val url: String)

    fun videoEmbed(input: String): VideoEmbed? {
        val url = normalize(input) ?: return null
        if (url.startsWith("https://music.youtube.com/watch?v=")) {
            val id = url.substringAfter("?v=")
            if (video.matches(id)) return VideoEmbed("www.youtube.com", "https://www.youtube.com/embed/$id?playsinline=1&fs=0")
        }
        if (url.startsWith("https://www.bilibili.com/video/")) {
            val id = url.substringAfter("/video/").substringBefore('/')
            val part = url.substringAfter("?p=", "").toIntOrNull() ?: 1
            if (bv.matches(id) && part in 1..10_000) return VideoEmbed("player.bilibili.com",
                "https://player.bilibili.com/player.html?bvid=$id&page=$part&autoplay=0")
        }
        return null
    }

    fun safeArtwork(input: String, bilibili: Boolean): String? {
        if (input.length > 2_048) return null
        val value = if (bilibili && input.startsWith("http://")) "https://" + input.removePrefix("http://") else input
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        val host = uri.host?.lowercase(java.util.Locale.ROOT) ?: return null
        if (uri.scheme != "https" || uri.userInfo != null || uri.port != -1 || uri.fragment != null) return null
        val base = if (bilibili) "hdslb.com" else "ytimg.com"
        return value.takeIf { host == base || host.endsWith(".$base") }
    }

    fun normalize(input: String): String? {
        if (input.length > 2_048) return null
        val uri = runCatching { URI(input.trim()) }.getOrNull() ?: return null
        if (uri.scheme != "https" || uri.userInfo != null || uri.port != -1) return null
        val host = uri.host?.lowercase(java.util.Locale.ROOT) ?: return null
        val path = uri.path ?: return null
        val query = uri.rawQuery.orEmpty().split('&').mapNotNull {
            val split = it.split('=', limit = 2)
            if (split.size == 2) split[0] to split[1] else null
        }.toMap()
        return when (host) {
            "music.youtube.com", "www.youtube.com", "youtube.com", "m.youtube.com" -> when (path) {
                "/watch" -> query["v"]?.let(::fromVideoId)
                "/playlist" -> query["list"]?.let(::fromPlaylistId)
                else -> null
            }
            "youtu.be" -> fromVideoId(path.removePrefix("/"))
            "www.bilibili.com", "bilibili.com", "m.bilibili.com" -> {
                val id = path.removePrefix("/video/").trimEnd('/').takeIf { path.startsWith("/video/") && bv.matches(it) } ?: return null
                val part = query["p"]?.toIntOrNull()?.takeIf { it in 1..10_000 }
                "https://www.bilibili.com/video/$id/" + (part?.let { "?p=$it" } ?: "")
            }
            else -> null
        }
    }

    /** Typical Google Takeout playlist CSV: header with Video ID, one video ID per row. */
    fun parseTakeout(input: String): List<String> {
        val rows = input.trimStart('\uFEFF').lineSequence().filter { it.isNotBlank() }.take(20_001).toList()
        val header = rows.indexOfFirst { line -> columns(line).any { it.equals("Video ID", ignoreCase = true) } }
        require(header >= 0) { "Choose a Takeout playlist CSV with a Video ID column" }
        val col = columns(rows[header]).indexOfFirst { it.equals("Video ID", ignoreCase = true) }
        return rows.asSequence().drop(header + 1).mapNotNull { columns(it).getOrNull(col)?.let(::fromVideoId) }
            .distinct().take(1_000).toList().also { require(it.isNotEmpty()) { "No video IDs found in this export" } }
    }

    // Takeout's ID field is a single line; preserve column alignment for quoted commas.
    private fun columns(line: String): List<String> {
        val result = mutableListOf<String>()
        val field = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            when (val ch = line[i++]) {
                '"' -> if (quoted && line.getOrNull(i) == '"') { field.append(ch); i++ } else quoted = !quoted
                ',' -> if (quoted) field.append(ch) else { result += field.toString().trim(); field.clear() }
                else -> field.append(ch)
            }
        }
        result += field.toString().trim()
        return result
    }
}
