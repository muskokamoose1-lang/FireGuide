package com.fireguide.tv.data

/** Genre, year, network and language helpers for On Demand movies and series. */
object VodClassifier {
    private val GENRE_RULES: List<Pair<Regex, String>> = listOf(
        Regex("DRAMA", RegexOption.IGNORE_CASE) to "Drama",
        Regex("COMED", RegexOption.IGNORE_CASE) to "Comedy",
        Regex("ACTION", RegexOption.IGNORE_CASE) to "Action",
        Regex("THRILL", RegexOption.IGNORE_CASE) to "Thriller",
        Regex("HORROR", RegexOption.IGNORE_CASE) to "Horror",
        Regex("SCI-?\\s?FI|SCIENCE FICTION", RegexOption.IGNORE_CASE) to "Sci-Fi",
        Regex("ROMANC", RegexOption.IGNORE_CASE) to "Romance",
        Regex("(?<![A-Za-z])WAR(?![A-Za-z])|MILITARY", RegexOption.IGNORE_CASE) to "War",
        Regex("DOCU", RegexOption.IGNORE_CASE) to "Documentary",
        Regex("ANIM|CARTOON", RegexOption.IGNORE_CASE) to "Animation",
        Regex("FAMILY|KIDS|CHILDREN", RegexOption.IGNORE_CASE) to "Family",
        Regex("CRIME|POLICE|DETECTIVE", RegexOption.IGNORE_CASE) to "Crime",
        Regex("WESTERN", RegexOption.IGNORE_CASE) to "Western",
        Regex("FANTASY", RegexOption.IGNORE_CASE) to "Fantasy",
        Regex("ADVENTURE", RegexOption.IGNORE_CASE) to "Adventure",
        Regex("MYSTER", RegexOption.IGNORE_CASE) to "Mystery",
        Regex("MUSIC", RegexOption.IGNORE_CASE) to "Music",
        Regex("HISTOR", RegexOption.IGNORE_CASE) to "History",
        Regex("BIOGRAPH", RegexOption.IGNORE_CASE) to "Biography",
        Regex("(?<![A-Za-z])SPORT", RegexOption.IGNORE_CASE) to "Sport",
        Regex("REALITY", RegexOption.IGNORE_CASE) to "Reality",
    )

    /** Preferred shelf order for genres. */
    val genreOrder: List<String> = GENRE_RULES.map { it.second }

    fun genresFrom(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val out = LinkedHashSet<String>()
        for ((rx, g) in GENRE_RULES) if (rx.containsMatchIn(text)) out.add(g)
        return out.toList()
    }

    private val YEAR_PAREN = Regex("""[(\[]\s*((?:19|20)\d{2})\s*[)\]]""")
    private val YEAR_TRAIL = Regex("""[\s\-]((?:19|20)\d{2})\s*$""")
    private val YEAR_LEAD = Regex("""^\s*((?:19|20)\d{2})\s*[\-|:]\s*""")
    private val LANG_PREFIX = Regex("""^\s*(?:[\[(|｜]+\s*)?([A-Za-z]{2,3})\s*(?:[\])|｜]+|[:\-]+)\s*""")
    private val QUALITY = Regex("""(?i)(?<![A-Za-z0-9])(HD|FHD|UHD|4K|8K|HEVC|1080P?|720P?|WEB-?DL|BLURAY|BDRIP|DVDRIP|CAM|MULTI)(?![A-Za-z0-9])""")

    /** @return (clean title, year or 0) */
    fun titleAndYear(raw: String): Pair<String, Int> {
        var s = raw.trim()
        var year = 0
        YEAR_PAREN.find(s)?.let { year = it.groupValues[1].toInt(); s = s.replace(it.value, " ") }
        if (year == 0) YEAR_TRAIL.find(s)?.let { year = it.groupValues[1].toInt(); s = s.removeRange(it.range) }
        if (year == 0) YEAR_LEAD.find(s)?.let { year = it.groupValues[1].toInt(); s = s.removeRange(it.range) }
        val lm = LANG_PREFIX.find(s)
        if (lm != null && lm.groupValues[1].uppercase() in TAGS_TO_STRIP) s = s.removeRange(lm.range)
        s = QUALITY.replace(s, " ").replace(Regex("""\s{2,}"""), " ").trim(' ', '-', '|', ':')
        return s.ifEmpty { raw.trim() } to year
    }

    private val TAGS_TO_STRIP = setOf("EN", "ENG", "US", "USA", "UK", "GB", "CA", "MV", "TV", "AU")

    private val FOREIGN_TAGS = setOf(
        "FR", "FRA", "AR", "ARA", "ES", "SP", "DE", "GER", "IT", "ITA", "TR", "TUR", "PT", "POR", "BR", "IN", "PK",
        "RU", "RUS", "PL", "NL", "SE", "NO", "DK", "FI", "GR", "ZH", "CN", "JP", "KR", "KO", "HI", "TH", "VN", "ID",
        "RO", "AL", "BG", "HU", "CZ", "SK", "RS", "HR", "IR", "IL", "LAT", "MX", "PH", "BD", "NG", "AF", "SO", "KU",
        "TA", "TE", "ML", "PUN", "EXYU", "AZ", "UA", "KZ", "PER", "FA", "HE", "ALB", "SRB", "HRV", "BIH", "MK",
    )

    /** True when a category looks like a non-English language bucket (e.g. "FR| Films", "|AR| Series"). */
    fun isForeignCategory(cat: String): Boolean {
        val m = Regex("""^\s*(?:[\[(|｜]+\s*)?([A-Za-z]{2,5})\s*(?:[\])|｜]+|[:\-]+)""").find(cat) ?: return false
        return m.groupValues[1].uppercase() in FOREIGN_TAGS
    }

    private val ADULT = Regex("""XXX|ADULT(?! ?SWIM)|18\+|PORN|EROTIC|(?<![A-Za-z])SEX(?![A-Za-z])""", RegexOption.IGNORE_CASE)
    fun isAdult(text: String) = ADULT.containsMatchIn(text)

    private val NETWORKS: List<Pair<Regex, String>> = listOf(
        Regex("NETFLIX|(?<![A-Za-z])NF(?![A-Za-z])", RegexOption.IGNORE_CASE) to "Netflix",
        Regex("(?<![A-Za-z])HBO|(?<![A-Za-z])MAX(?![A-Za-z])", RegexOption.IGNORE_CASE) to "HBO / Max",
        Regex("AMAZON|PRIME", RegexOption.IGNORE_CASE) to "Amazon Prime",
        Regex("DISNEY", RegexOption.IGNORE_CASE) to "Disney+",
        Regex("APPLE", RegexOption.IGNORE_CASE) to "Apple TV+",
        Regex("HULU", RegexOption.IGNORE_CASE) to "Hulu",
        Regex("PARAMOUNT|(?<![A-Za-z])P\\+", RegexOption.IGNORE_CASE) to "Paramount+",
        Regex("PEACOCK", RegexOption.IGNORE_CASE) to "Peacock",
        Regex("SHOWTIME", RegexOption.IGNORE_CASE) to "Showtime",
        Regex("STARZ", RegexOption.IGNORE_CASE) to "Starz",
        Regex("(?<![A-Za-z])AMC(?![A-Za-z])", RegexOption.IGNORE_CASE) to "AMC",
        Regex("(?<![A-Za-z])FXX?(?![A-Za-z])", RegexOption.IGNORE_CASE) to "FX",
        Regex("CRAVE", RegexOption.IGNORE_CASE) to "Crave",
        Regex("BBC", RegexOption.IGNORE_CASE) to "BBC",
        Regex("(?<![A-Za-z])ITV(?![A-Za-z])", RegexOption.IGNORE_CASE) to "ITV",
        Regex("(?<![A-Za-z])CBS(?![A-Za-z])", RegexOption.IGNORE_CASE) to "CBS",
        Regex("(?<![A-Za-z])NBC(?![A-Za-z])", RegexOption.IGNORE_CASE) to "NBC",
        Regex("(?<![A-Za-z])ABC(?![A-Za-z])", RegexOption.IGNORE_CASE) to "ABC",
        Regex("(?<![A-Za-z])FOX(?![A-Za-z])", RegexOption.IGNORE_CASE) to "FOX",
        Regex("(?<![A-Za-z])CW(?![A-Za-z])", RegexOption.IGNORE_CASE) to "The CW",
        Regex("(?<![A-Za-z])CBC(?![A-Za-z])", RegexOption.IGNORE_CASE) to "CBC",
        Regex("DISCOVERY", RegexOption.IGNORE_CASE) to "Discovery",
        Regex("SYFY", RegexOption.IGNORE_CASE) to "Syfy",
        Regex("TUBI", RegexOption.IGNORE_CASE) to "Tubi",
    )

    val networkOrder: List<String> = NETWORKS.map { it.second }

    fun networkFrom(vararg texts: String): String {
        for (t in texts) {
            if (t.isBlank()) continue
            for ((rx, n) in NETWORKS) if (rx.containsMatchIn(t)) return n
        }
        return ""
    }
}
