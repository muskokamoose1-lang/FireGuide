package com.fireguide.tv.data

/**
 * Sorts live channels into the Live TV tree using the provider's category name and the channel name.
 * Rules (in order):
 *  - adult channels go to their own Adult category (only shown if enabled in Settings)
 *  - only USA, Canada, and UK *movie* channels are kept; everything else becomes EXCLUDED
 *    (still stored, so you can rescue a channel from Settings > Channel Manager)
 *  - French-language channels are excluded
 */
object LiveClassifier {
    private val ADULT = Regex("""XXX|ADULT(?! ?SWIM)|18\+|PORN|EROTIC|(?<![A-Z])SEX(?![A-Z])""")

    private val US_TAG = Regex("""(?<![A-Z])(US|USA|UNITED STATES|U\.S\.A?\.?)(?![A-Z])""")
    private val CA_TAG = Regex("""(?<![A-Z])(CA|CAN|CANADA|CANADIAN)(?![A-Z])""")
    private val UK_TAG = Regex("""(?<![A-Z])(UK|GB|GBR|UNITED KINGDOM|BRITISH|BRITAIN)(?![A-Z])""")

    private val CA_BRAND = Regex(
        """(?<![A-Z])(TSN ?\d?|SPORTSNET|CBC|CTV|CITYTV|OMNI|TVO|APTN|CP24|CRAVE|YES ?TV|CHCH|BNN|TELETOON|YTV|TREEHOUSE|W NETWORK|SLICE|MUCH|FLAVOUR NETWORK|SUPER ?CHANNEL|MOVIE NETWORK)(?![A-Z])|GLOBAL (TV|NEWS)|THE WEATHER NETWORK"""
    )
    private val UK_BRAND = Regex("""SKY (CINEMA|MOVIES)|FILM ?4|TALKING PICTURES|GREAT! ?(MOVIES|ACTION|ROMANCE)|SONY MOVIES""")
    private val US_BRAND = Regex("""(?<![A-Z])(ESPN\d?|FS[12]|NFL|NBA|NHL|MLB|HBO|CINEMAX|SHOWTIME|STARZ|CNN|MSNBC|NBC|ABC|CBS|PBS|CNBC|TNT|TBS|USA NETWORK|AMC|FX|HGTV|DISCOVERY|NICKELODEON|DISNEY|MTV|BET)(?![A-Z])""")

    private val FRENCH = Regex(
        """(?<![A-Z])(FR|FRA|FRENCH|FRANCAIS|QC|QUEBEC)(?![A-Z])|FRANÇAIS|QUÉBEC|RADIO[- ]?CANADA|(?<![A-Z])(ICI|TVA|RDS2?|RDS INFO|NOOVO|LCN|VRAK|ADDIK|SAVOIR|UNIS)(?![A-Z])|TELE[- ]?QUEBEC|TÉLÉ|CINEPOP|CINÉPOP|CANAL (D|VIE|Z)|ELLE FICTION"""
    )

    private val MOVIE = Regex(
        """MOVIE|CINEMA|(?<![A-Z])FILMS?(?![A-Z])|FILM ?4|HBO|SHOWTIME|STARZ|ENCORE|MGM\+?|(?<![A-Z])EPIX(?![A-Z])|(?<![A-Z])TCM(?![A-Z])|TURNER CLASSIC|SUPER ?CHANNEL|CRAVE|(?<![A-Z])TMN(?![A-Z])|FLIX|SUNDANCE|(?<![A-Z])IFC(?![A-Z])|INDIEPLEX|MOVIEPLEX|TALKING PICTURES|ACTION ?MAX|THRILLERMAX|MOREMAX|5 ?STARMAX|OUTERMAX|GREAT! ?(ACTION|ROMANCE)"""
    )

    private val NFL = Regex("""(?<![A-Z])(NFL|RED ?ZONE|SUNDAY TICKET)(?![A-Z])""")
    private val NBA = Regex("""(?<![A-Z])NBA(?![A-Z])""")
    private val NHL = Regex("""(?<![A-Z])NHL(?![A-Z])|CENT(ER|RE) ICE""")
    private val MLB = Regex("""(?<![A-Z])MLB(?![A-Z])|EXTRA INNINGS|STRIKE ZONE""")
    private val SPORTS = Regex(
        """SPORT|ESPN|(?<![A-Z])FS[12](?![A-Z])|GOLF|TENNIS|(?<![A-Z])UFC(?![A-Z])|(?<![A-Z])WWE(?![A-Z])|BALLY|NESN|YES NETWORK|MASN|(?<![A-Z])MSG(?![A-Z])|SEC NETWORK|BIG ?TEN|ACC NETWORK|CBSSN|NBCSN|DAZN|RACING|NASCAR|(?<![A-Z])PGA(?![A-Z])|(?<![A-Z])MLS(?![A-Z])|SOCCER|FOOTBALL|BASKETBALL|BASEBALL|HOCKEY|BOXING|FIGHT|OLYMPIC|PREMIER LEAGUE|WRESTLING|STADIUM|MOTORSPORT|FORMULA"""
    )
    private val NEWS = Regex("""NEWS|(?<![A-Z])CNN(?![A-Z])|MSNBC|CNBC|BLOOMBERG|WEATHER|C-?SPAN|NEWSMAX|NEWSNATION|(?<![A-Z])HLN(?![A-Z])""")

    private val US_LOCAL = Regex("""^(THE )?(ABC|CBS|NBC|FOX|PBS|CW|ION|TELEMUNDO|UNIVISION|MY ?NETWORK ?TV|MYNETWORKTV)(?![A-Z])""")
    private val US_LOCAL_NOT = Regex("""FOX (NEWS|BUSINESS|SOUL|WEATHER|MOVIES|CLASSIC|LIFE|DEPORTES|FAMILY)|CBS (NEWS|SPORTS)|ABC NEWS (LIVE|NOW)|NBC (UNIVERSO|NEWS NOW)|CBSN|NEWSNATION|NBC (GOLF|SPORTS)""")
    private val CA_LOCAL = Regex("""^(CBC|CTV|GLOBAL|CITYTV|CITY|OMNI|TVO|APTN|YES ?TV|CHCH|CHEK|KNOWLEDGE|CJOH)(?![A-Z])""")
    private val CA_LOCAL_NOT = Regex("""NEWS|SPORT|COMEDY|DRAMA|LIFE|SCI|MUCH|TELETOON|MOVIES|MORE|SPEED|CP24""")
    private val CA_SPORTS_BRAND = Regex("""(?<![A-Z])(TSN ?\d?|SPORTSNET|CBC SPORTS|DAZN)""")

    private val LEADING_TAG = Regex("""^\s*(?:[\[(|｜]+\s*)?(US|USA|CA|CAN|UK|GB|GBR|EN|ENG|NA)\s*(?:[\])|｜]+|[:\-]+)\s*""", RegexOption.IGNORE_CASE)
    private val QUALITY = Regex(
        """(?i)(?<![A-Za-z0-9])(HD|FHD|UHD|SD|4K|8K|RAW|HEVC|H\.?265|H\.?264|50 ?FPS|60 ?FPS|1080P?|720P?|VIP|PREMIUM|BACKUP)(?![A-Za-z0-9])|ᴴᴰ|ᶠᴴᴰ|ᴿᴬᵂ|⁶⁰ᶠᵖˢ|\*+"""
    )

    fun cleanName(raw: String): String {
        var s = raw.trim()
        s = LEADING_TAG.replace(s, "")
        s = QUALITY.replace(s, " ")
        s = s.replace(Regex("""\s{2,}"""), " ").trim(' ', '-', '|', ':')
        return s.ifEmpty { raw.trim() }
    }

    private fun countryOf(cat: String, name: String): String? {
        fun tagged(s: String): String? {
            val us = US_TAG.containsMatchIn(s)
            val ca = CA_TAG.containsMatchIn(s)
            val uk = UK_TAG.containsMatchIn(s)
            return when {
                ca && !us && !uk -> "CA"
                us && !ca && !uk -> "US"
                uk && !us && !ca -> "UK"
                else -> null
            }
        }
        tagged(cat)?.let { return it }
        tagged(name)?.let { return it }
        // No usable country tag: fall back to well-known brands.
        val both = "$cat $name"
        if (CA_BRAND.containsMatchIn(both)) return "CA"
        if (UK_BRAND.containsMatchIn(both)) return "UK"
        if (US_BRAND.containsMatchIn(both)) return "US"
        return null
    }

    /**
     * @return (node id, cleaned display name), or null if the channel must be dropped entirely.
     * node may be LiveTree.EXCLUDED.
     */
    fun classify(rawName: String, catName: String): Pair<String, String>? {
        val display = cleanName(rawName)
        val cat = catName.uppercase()
        val nameU = display.uppercase()
        val both = "$cat $nameU"

        if (ADULT.containsMatchIn(both)) return LiveTree.ADULT to display

        val country = countryOf(cat, nameU) ?: return LiveTree.EXCLUDED to display
        if (FRENCH.containsMatchIn(both)) return LiveTree.EXCLUDED to display

        val isMovie = MOVIE.containsMatchIn(both)
        if (country == "UK") {
            return (if (isMovie) "movies" else LiveTree.EXCLUDED) to display
        }
        if (isMovie) return "movies" to display

        return if (country == "US") {
            val node = when {
                NFL.containsMatchIn(both) -> "us.sports.nfl"
                NBA.containsMatchIn(both) -> "us.sports.nba"
                NHL.containsMatchIn(both) -> "us.sports.nhl"
                MLB.containsMatchIn(both) -> "us.sports.mlb"
                SPORTS.containsMatchIn(both) -> "us.sports.more"
                US_LOCAL.containsMatchIn(nameU) && !US_LOCAL_NOT.containsMatchIn(nameU) -> "us.locals"
                NEWS.containsMatchIn(both) -> "us.news"
                else -> "us.other"
            }
            node to display
        } else {
            val node = when {
                CA_SPORTS_BRAND.containsMatchIn(both) || SPORTS.containsMatchIn(both) ||
                    NHL.containsMatchIn(both) || NBA.containsMatchIn(both) ||
                    MLB.containsMatchIn(both) || NFL.containsMatchIn(both) -> "ca.sports"
                CA_LOCAL.containsMatchIn(nameU) && !CA_LOCAL_NOT.containsMatchIn(nameU) -> "ca.locals"
                else -> "ca.other"
            }
            node to display
        }
    }

    /** Natural sort key so "TSN2" comes before "TSN10". */
    fun naturalKey(s: String): String =
        Regex("""\d+""").replace(s.lowercase()) { it.value.padStart(6, '0') }
}
