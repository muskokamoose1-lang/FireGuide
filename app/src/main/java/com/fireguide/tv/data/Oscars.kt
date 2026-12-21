package com.fireguide.tv.data

import android.content.Context
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import kotlin.math.abs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Oscar winners. Two sources are merged:
 *  1. assets/best_picture.txt - a built-in Best Picture list (works offline, never fails)
 *  2. Wikidata - every film with an Academy Award win, fetched on update. If that query fails the
 *     built-in list is still used, and Settings shows which one is active.
 */
class OscarList(private val titleYears: Map<String, Set<Int>>) {
    val size: Int get() = titleYears.size

    fun matches(title: String, year: Int): Boolean {
        val years = titleYears[norm(title)] ?: return false
        if (year == 0) return true
        return years.any { abs(it - year) <= 1 }
    }

    companion object {
        fun norm(s: String): String =
            s.lowercase().replace("&", "and").replace(Regex("""^(the|a|an)\s+"""), "")
                .replace(Regex("""[^a-z0-9]"""), "")
    }
}

object Oscars {
    private const val CACHE = "oscars_wikidata.txt"

    private val QUERY = """
        SELECT DISTINCT ?title ?year WHERE {
          { VALUES ?award { wd:Q19020 } }
          UNION
          { ?award (wdt:P31|wdt:P279|wdt:P361)/(wdt:P31|wdt:P279|wdt:P361)? wd:Q19020 . }
          ?film wdt:P166 ?award .
          ?film wdt:P31/wdt:P279* wd:Q11424 .
          ?film rdfs:label ?title . FILTER(LANG(?title) = "en")
          OPTIONAL { ?film wdt:P577 ?date . }
          BIND(YEAR(?date) AS ?year)
        }
    """.trimIndent()

    private fun builtIn(ctx: Context): List<Pair<String, Int>> =
        ctx.assets.open("best_picture.txt").bufferedReader().useLines { lines ->
            lines.mapNotNull { line ->
                val i = line.lastIndexOf('|')
                if (i <= 0) null else line.substring(0, i).trim() to (line.substring(i + 1).trim().toIntOrNull() ?: 0)
            }.toList()
        }

    private fun cached(ctx: Context): List<Pair<String, Int>> {
        val f = File(ctx.filesDir, CACHE)
        if (!f.exists()) return emptyList()
        return f.readLines().mapNotNull { line ->
            val i = line.lastIndexOf('|')
            if (i <= 0) null else line.substring(0, i) to (line.substring(i + 1).toIntOrNull() ?: 0)
        }
    }

    fun load(ctx: Context): OscarList {
        val map = HashMap<String, MutableSet<Int>>()
        for ((t, y) in builtIn(ctx) + cached(ctx)) map.getOrPut(OscarList.norm(t)) { HashSet() }.add(y)
        return OscarList(map)
    }

    /**
     * Downloads the full Oscar-winning films list from Wikidata.
     * @return number of titles fetched, or throws if the service is unreachable.
     */
    fun refreshFromWikidata(ctx: Context): Int {
        val url = "https://query.wikidata.org/sparql?format=json&query=" + URLEncoder.encode(QUERY, "UTF-8")
        val req = Request.Builder().url(url)
            .header("Accept", "application/sparql-results+json")
            .header("User-Agent", "FireGuide/1.0 (personal IPTV guide app)")
            .build()
        val resp = XtreamApi.http.newCall(req).execute()
        try {
            if (!resp.isSuccessful) throw java.io.IOException("Wikidata answered HTTP ${resp.code}")
            val text = resp.body?.string() ?: throw java.io.IOException("Wikidata sent an empty reply")
            val root: JsonObject = Json.parseToJsonElement(text).jsonObject
            val rows: JsonArray = root["results"]!!.jsonObject["bindings"]!!.jsonArray
            val lines = ArrayList<String>(rows.size)
            for (row in rows) {
                val o = row.jsonObject
                val title = o["title"]?.jsonObject?.get("value")?.jsonPrimitive?.content ?: continue
                val year = o["year"]?.jsonObject?.get("value")?.jsonPrimitive?.content?.toIntOrNull() ?: 0
                lines.add("${title.replace("|", " ")}|$year")
            }
            if (lines.isEmpty()) throw java.io.IOException("Wikidata returned no Oscar winners")
            File(ctx.filesDir, CACHE).writeText(lines.joinToString("\n"))
            return lines.map { it.substringBeforeLast('|') }.toSet().size
        } finally {
            resp.close()
        }
    }
}
