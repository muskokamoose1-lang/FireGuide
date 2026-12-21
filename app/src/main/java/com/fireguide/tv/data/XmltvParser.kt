package com.fireguide.tv.data

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.time.LocalDateTime
import java.time.ZoneOffset

/** Streams a (potentially huge) XMLTV file, keeping only wanted channels inside the time window. */
object XmltvParser {

    fun parse(
        input: InputStream,
        wanted: Set<String>,
        from: Long,
        to: Long,
    ): Map<String, List<Programme>> {
        val out = HashMap<String, MutableList<Programme>>()
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(input, null)

        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && p.name == "programme") {
                val ch = p.getAttributeValue(null, "channel")
                val s = parseTime(p.getAttributeValue(null, "start"))
                val e = parseTime(p.getAttributeValue(null, "stop"))
                val keep = ch != null && ch in wanted && e > from && s < to && e > s
                var title = ""
                var desc = ""
                var depth = 1
                while (depth > 0) {
                    ev = p.next()
                    when (ev) {
                        XmlPullParser.START_TAG -> {
                            depth++
                            if (keep && p.name == "title" && title.isEmpty()) {
                                title = p.nextText().trim()
                                depth--
                            } else if (keep && p.name == "desc" && desc.isEmpty()) {
                                desc = p.nextText().trim().take(400)
                                depth--
                            }
                        }
                        XmlPullParser.END_TAG -> depth--
                        XmlPullParser.END_DOCUMENT -> depth = 0
                    }
                }
                if (keep && ch != null) {
                    out.getOrPut(ch) { ArrayList() }.add(Programme(s, e, title.ifEmpty { "No title" }, desc))
                }
            }
            ev = p.next()
        }
        for (list in out.values) list.sortBy { it.s }
        return out
    }

    /** XMLTV time: "20261219190000 +0000" (offset optional; assumed UTC when missing). */
    fun parseTime(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val t = raw.trim()
        val digits = t.takeWhile { it.isDigit() }.padEnd(14, '0')
        if (digits.length < 14) return 0L
        return try {
            val ldt = LocalDateTime.of(
                digits.substring(0, 4).toInt(),
                digits.substring(4, 6).toInt(),
                digits.substring(6, 8).toInt(),
                digits.substring(8, 10).toInt(),
                digits.substring(10, 12).toInt(),
                digits.substring(12, 14).toInt(),
            )
            val rest = t.drop(t.takeWhile { it.isDigit() }.length).trim()
            val zone = if (rest.length >= 5 && (rest[0] == '+' || rest[0] == '-')) {
                ZoneOffset.of("${rest[0]}${rest.substring(1, 3)}:${rest.substring(3, 5)}")
            } else ZoneOffset.UTC
            ldt.toInstant(zone).toEpochMilli()
        } catch (e: Exception) {
            0L
        }
    }
}
