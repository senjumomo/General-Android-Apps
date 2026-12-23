package com.blackfile.data

/** Tidies image addresses, and drops the ones that are page decoration rather than pictures of anything. */
object ImageUrls {
    private val wikidotFile = Regex("""^https?://([\w-]+)\.(?:wikidot\.com|wdfiles\.com)/(local--(?:files|resized-images)/.*)$""", RegexOption.IGNORE_CASE)
    private val decoration = Regex(
        """component(?::|%3a)|theme(?::|%3a)|/(?:component|theme)-|classified-lv|avatar\.php|userkarma|emblem|logo|blank\.|divider|spacer|banner|header|background|signature|/icon|arrow|\.svg""",
        RegexOption.IGNORE_CASE,
    )

    /** Every wikidot file is also served over https from wdfiles.com; the app allows no plain http. */
    fun normalize(url: String): String {
        val u = when {
            url.startsWith("//") -> "https:$url"
            else -> url
        }
        wikidotFile.find(u)?.let { return "https://${it.groupValues[1].lowercase()}.wdfiles.com/${it.groupValues[2]}" }
        val viaWww = Regex("""^https?://(?:www\.)?scp-?wiki\.(?:com|net)/(local--(?:files|resized-images)/.*)$""", RegexOption.IGNORE_CASE).find(u)
        if (viaWww != null) return "https://scp-wiki.wdfiles.com/${viaWww.groupValues[1]}"
        return if (u.startsWith("http://")) "https://" + u.removePrefix("http://") else u
    }

    fun isPicture(url: String) = !decoration.containsMatchIn(url)

    fun clean(urls: List<String>): List<String> = urls.map(::normalize).filter(::isPicture).distinct()
}
