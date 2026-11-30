package com.openguide.tv

import com.openguide.tv.data.*
import org.junit.Assert.*
import org.junit.Test

class BarLogicTest {
    private val min = 60_000L
    private fun special(
        id: String = "s",
        start: Long = 1000 * min,
        end: Long = 1180 * min,
        timeout: Int? = 30,
        repeat: Int? = null,
        takeover: Boolean = false,
    ) = Special(id, id, null, null, takeover, timeout, repeat, listOf(Occurrence(start, end)))

    @Test fun nothingBeforeOrAfter() {
        val s = special()
        assertNull(dueAppearance(listOf(s), 999 * min, emptySet()))
        assertNull(dueAppearance(listOf(s), 1180 * min, emptySet()))
    }

    @Test fun showsAtStartForItsTimeout() {
        val a = dueAppearance(listOf(special(timeout = 30)), 1000 * min, emptySet())!!
        assertEquals(1000 * min + 30_000, a.until)
    }

    @Test fun showsOnceWithoutRepeat() {
        val s = special()
        val a = dueAppearance(listOf(s), 1000 * min, emptySet())!!
        assertNull(dueAppearance(listOf(s), 1001 * min, setOf(a.key)))
        assertNull(dueAppearance(listOf(s), 1170 * min, setOf(a.key)))
    }

    @Test fun repeatsEveryInterval() {
        val s = special(repeat = 20)
        val first = dueAppearance(listOf(s), 1000 * min, emptySet())!!
        assertNull(dueAppearance(listOf(s), 1019 * min, setOf(first.key)))
        val second = dueAppearance(listOf(s), 1020 * min, setOf(first.key))!!
        assertNotEquals(first.key, second.key)
    }

    @Test fun showsTheLatestAppearanceWhenSwitchedOnPartway() {
        val s = special(repeat = 20)
        val a = dueAppearance(listOf(s), 1065 * min, emptySet())!!
        assertTrue(a.key.endsWith("#3"))
        // ...and not the three it missed, one after another.
        assertNull(dueAppearance(listOf(s), 1066 * min, setOf(a.key)))
    }

    @Test fun untilTheEndMeansUntilTheSpecialEnds() {
        val a = dueAppearance(listOf(special(timeout = null)), 1010 * min, emptySet())!!
        assertEquals(1180 * min, a.until)
    }

    @Test fun neverOutlastsTheSpecial() {
        val a = dueAppearance(listOf(special(timeout = 600)), 1179 * min, emptySet())!!
        assertEquals(1180 * min, a.until)
    }

    @Test fun specialsDueTogetherTakeTurns() {
        val early = special("early", start = 1000 * min)
        val late = special("late", start = 1005 * min)
        val first = dueAppearance(listOf(late, early), 1006 * min, emptySet())!!
        assertEquals("early", first.special.id)
        val second = dueAppearance(listOf(late, early), 1007 * min, setOf(first.key))!!
        assertEquals("late", second.special.id)
    }

    @Test fun eachOccurrenceIsSeparate() {
        val s = Special("s", "s", null, null, false, 30, null, listOf(Occurrence(1000 * min, 1060 * min), Occurrence(2000 * min, 2060 * min)))
        val monday = dueAppearance(listOf(s), 1000 * min, emptySet())!!
        assertNotNull(dueAppearance(listOf(s), 2000 * min, setOf(monday.key)))
    }

    @Test fun upcomingEventsSkipFinishedOnes() {
        val events = listOf(
            BarEvent("past", "Past", null, null, 0, 10),
            BarEvent("later", "Later", null, null, 300, null),
            BarEvent("now", "Now", null, null, 50, 200),
        )
        assertEquals(listOf("now", "later"), upcomingEvents(events, 100).map { it.id })
    }

    @Test fun parsesTheServerFeed() {
        val json = """
            {"version":3,"serverTime":1,"venue":{"name":"Corner Tap","logo":"http://x/img/a.png","timezone":"America/New_York"},
             "screen":{"id":"sc","name":"Bar left"},
             "menus":[{"id":"m1","title":"Drinks","kind":"list","image":null,
                       "sections":[{"title":"Beer","items":[{"name":"Lager","price":"${'$'}5","description":null}]}]},
                      {"id":"m2","title":"Food","kind":"image","image":"http://x/img/b.png","sections":null}],
             "events":[{"id":"e","title":"Trivia","description":null,"image":null,"start":10,"end":null}],
             "specials":[{"id":"s","title":"Happy Hour","text":"${'$'}3 drafts","image":null,"display":"takeover",
                          "timeoutSeconds":null,"repeatMinutes":20,"occurrences":[{"start":5,"end":9}]}]}
        """.trimIndent()
        val f = parseBarFeed(json)
        assertEquals("Corner Tap", f.venue.name)
        assertEquals("Bar left", f.screenName)
        assertEquals("Lager", f.menus[0].sections[0].items[0].name)
        assertEquals("\$5", f.menus[0].sections[0].items[0].price)
        assertNull(f.menus[0].image)
        assertEquals("http://x/img/b.png", f.menus[1].image)
        assertTrue(f.menus[1].sections.isEmpty())
        assertNull(f.events[0].end)
        val s = f.specials[0]
        assertTrue(s.takeover)
        assertNull(s.timeoutSeconds)
        assertEquals(20, s.repeatMinutes)
        assertEquals(listOf(Occurrence(5, 9)), s.occurrences)
    }

    @Test fun parsesPictureSpecials() {
        val base = """{"version":1,"venue":{"name":"X","logo":null,"timezone":"UTC"},"screen":{"id":"s","name":"A"},"menus":[],"events":[],
            "specials":[{"id":"p","title":"Poster","text":null,"image":IMG,"display":"picture","timeoutSeconds":15,"repeatMinutes":null,"occurrences":[]}]}"""
        val s = parseBarFeed(base.replace("IMG", "\"http://x/p.png\"")).specials[0]
        assertTrue(s.takeover)
        assertTrue(s.pictureOnly)
        // Without its picture it falls back to an ordinary takeover, rather than an empty screen.
        val noImage = parseBarFeed(base.replace("IMG", "null")).specials[0]
        assertTrue(noImage.takeover)
        assertFalse(noImage.pictureOnly)
    }

    @Test fun parsesFullScreenEvents() {
        val json = """{"version":1,"venue":{"name":"X","logo":null,"timezone":"UTC"},"screen":{"id":"s","name":"A"},"menus":[],"specials":[],
            "events":[{"id":"a","title":"Gig","description":null,"image":"http://x/a.png","fullScreen":true,"start":1,"end":null},
                      {"id":"b","title":"No picture","description":null,"image":null,"fullScreen":true,"start":2,"end":null},
                      {"id":"c","title":"Older server","description":null,"image":"http://x/c.png","start":3,"end":null}]}"""
        assertEquals(listOf(true, false, false), parseBarFeed(json).events.map { it.fullScreen })
    }

    @Test fun parsesBarChannelSettings() {
        val base = """{"version":1,"venue":{"name":"X","logo":null,"timezone":"UTC"CHANNEL},"screen":{"id":"s","name":"A"},"menus":[],"events":[],"specials":[]}"""
        assertEquals(BarChannelSettings(), parseBarFeed(base.replace("CHANNEL", "")).channel)
        val c = parseBarFeed(base.replace("CHANNEL", ""","channel":{"enabled":false,"onNow":true,"later":false,"events":true,"posters":false,"hiddenMenus":["m1"],"seconds":20}""")).channel
        assertEquals(BarChannelSettings(enabled = false, later = false, posters = false, hiddenMenus = setOf("m1"), seconds = 20), c)
    }

    @Test fun barChannelIsVirtual() {
        assertTrue(isVirtualChannel(BAR_CHANNEL_ID))
        assertTrue(isVirtualChannel(GUIDE_CHANNEL_ID))
        assertFalse(isVirtualChannel("cnn.us"))
    }

    private fun feed(layout: BarLayout, vararg specials: Special) =
        BarFeed(1, BarVenue("Bar", null, "UTC"), "TV", layout, emptyList(), emptyList(), specials.toList())

    @Test fun framedDuringSpecialsOnlyWhileOneIsOn() {
        val f = feed(BarLayout.DURING_SPECIALS, special())
        assertFalse(framedAt(f, 999 * min))
        assertTrue(framedAt(f, 1000 * min))
        assertTrue(framedAt(f, 1179 * min))
        assertFalse(framedAt(f, 1180 * min))
        assertTrue(framedAt(feed(BarLayout.FRAMED), 0))
        assertFalse(framedAt(feed(BarLayout.FULL, special()), 1000 * min))
    }

    @Test fun readsLayoutsAndItemPictures() {
        val json = """{"version":1,"venue":{"name":"Bar","logo":null,"timezone":"UTC"},
            "screen":{"id":"s","name":"A","layout":"specials"},"events":[],"specials":[],
            "menus":[{"id":"m","title":"Food","kind":"list","image":null,"sections":[{"title":null,"items":[
              {"name":"Wings","price":"$9","description":null,"image":"https://x/img/a.png"},
              {"name":"Fries","price":null,"description":null,"image":null}]}]}]}"""
        val f = parseBarFeed(json)
        assertEquals(BarLayout.DURING_SPECIALS, f.layout)
        val items = f.menus[0].sections[0].items
        assertEquals("https://x/img/a.png", items[0].image)
        assertNull(items[1].image)
        // A layout this app doesn't know yet shows the full picture.
        assertEquals(BarLayout.FULL, parseBarFeed(json.replace("\"layout\":\"specials\"", "\"layout\":\"later\"")).layout)
    }

    @Test fun readsMetNorwayForecasts() {
        // 20 °C now and clear at night, then rain the hour after.
        val json = """{"properties":{"timeseries":[
            {"time":"2026-11-25T20:00:00Z","data":{"instant":{"details":{"air_temperature":20.0}},"next_1_hours":{"summary":{"symbol_code":"clearsky_night"}}}},
            {"time":"2026-11-25T21:00:00Z","data":{"instant":{"details":{"air_temperature":18.0}},"next_1_hours":{"summary":{"symbol_code":"rain"}}}}]}}"""
        val at2030 = 1795638600000L // 2026-11-25T20:30:00Z
        val w = parseMetForecast(json, at2030, us = true)!!
        assertEquals(Weather(68, "F", "clear", false), w)
        assertEquals("🌙 68°", weatherText(w))
        assertEquals(Weather(18, "C", "rain", true), parseMetForecast(json, at2030 + 3_600_000L, us = false))
        // Before the first hour, the first is used.
        assertEquals(20, parseMetForecast(json, 0L, us = false)!!.temp)
        assertNull(parseMetForecast("""{"properties":{"timeseries":[]}}""", at2030, us = true))
        assertEquals("☀️", weatherIcon(w.copy(day = true)))
        // A kind this app doesn't know yet gets a cloud.
        assertEquals("☁️", weatherIcon(w.copy(kind = "something new")))
    }

    @Test fun skyKinds() {
        assertEquals("partly" to false, skyOf("partlycloudy_night"))
        assertEquals("storm" to true, skyOf("heavyrainandthunder"))
        assertEquals("snow" to true, skyOf("lightsnowshowers_day"))
        assertEquals("sleet" to true, skyOf("sleet"))
        assertEquals("fog" to true, skyOf("fog"))
        assertEquals("cloudy" to true, skyOf(null))
        assertEquals(
            "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=42.60&lon=-82.88",
            metForecastUrl(WeatherPlace(42.5978, -82.8823, true)),
        )
    }

    @Test fun readsAdBreakChoices() {
        val base = """{"version":1,"venue":{"name":"Bar","logo":null,"timezone":"UTC"AD},
            "screen":{"id":"s","name":"A","layout":"full"},"menus":[],"events":[],"specials":[]}"""
        // Older servers don't say: events, sound off.
        assertEquals(AdBreaks(), parseBarFeed(base.replace("AD", "")).adBreaks)
        val menu = parseBarFeed(base.replace("AD", ""","adBreaks":{"show":"menu","menuId":"m1","image":null,"mute":false}""")).adBreaks
        assertEquals(AdBreaks(AdBreakShow.MENU, "m1", null, false), menu)
        val picture = parseBarFeed(base.replace("AD", ""","adBreaks":{"show":"picture","menuId":null,"image":"https://x/img/a.png","mute":true}""")).adBreaks
        assertEquals(AdBreaks(AdBreakShow.PICTURE, null, "https://x/img/a.png", true), picture)
        assertEquals(AdBreakShow.OFF, AdBreakShow.of("off"))
        assertEquals(AdBreakShow.EVENTS, AdBreakShow.of("something new"))
    }

    @Test fun readsWhereTheWeatherIsFor() {
        val json = """{"version":1,"venue":{"name":"Bar","logo":null,"timezone":"UTC"},
            "screen":{"id":"s","name":"A","layout":"framed"},"menus":[],"events":[],"specials":[],
            "weather":{"lat":42.5978,"lon":-82.8823,"place":"Mount Clemens, MI","us":true,"source":"zip"}}"""
        assertEquals(WeatherPlace(42.5978, -82.8823, true), parseBarFeed(json).weatherPlace)
        assertNull(parseBarFeed(json.replace(""""weather":{"lat":42.5978,"lon":-82.8823,"place":"Mount Clemens, MI","us":true,"source":"zip"}""", """"weather":null""")).weatherPlace)
    }

    @Test fun bingoColumns() {
        assertEquals('B', bingoLetter(1))
        assertEquals('B', bingoLetter(15))
        assertEquals('I', bingoLetter(16))
        assertEquals('N', bingoLetter(45))
        assertEquals('G', bingoLetter(46))
        assertEquals('O', bingoLetter(75))
        assertEquals("N 34", bingoCall(34))
    }

    @Test fun readsBingo() {
        val s = parseBingo("""{"game":3,"called":[7,34,71],"host":false,"hostName":"Bar left","version":9}""")
        assertEquals(BingoState(3, listOf(7, 34, 71), false, "Bar left", 9), s)
        assertEquals(71, s.last)
        assertFalse(s.finished)
        val empty = parseBingo("""{"game":1,"called":[],"host":true,"hostName":null,"version":1}""")
        assertNull(empty.last)
        assertNull(empty.hostName)
        assertTrue(isVirtualChannel(BINGO_CHANNEL_ID))
        assertTrue(BingoState(1, (1..75).toList(), true, null, 1).finished)
        assertEquals(BingoPattern.REGULAR, s.pattern)
        assertEquals(BingoPattern.X, parseBingo("""{"game":1,"called":[],"host":true,"hostName":null,"version":1,"pattern":"x"}""").pattern)
    }

    @Test fun bingoPatterns() {
        // Regular bingo: 5 rows, 5 columns and 2 diagonals, each five squares.
        assertEquals(12, BingoPattern.REGULAR.examples.size)
        assertTrue(BingoPattern.REGULAR.examples.all { it.size == 5 })
        assertEquals(13, BingoPattern.Z.examples.single().size)
        assertEquals(9, BingoPattern.X.examples.single().size)
        assertEquals(16, BingoPattern.BOX.examples.single().size)
        assertFalse(12 in BingoPattern.BOX.examples.single())
        assertEquals(25, BingoPattern.COVERALL.examples.single().size)
        assertEquals(setOf(0, 4, 20, 24), BingoPattern.FOUR_CORNERS.examples.single())
        assertEquals(4, BingoPattern.STAMP.examples.size)
        assertTrue(BingoPattern.STAMP.examples.all { it.size == 4 })
        assertEquals(13, BingoPattern.N.examples.single().size)
        assertTrue(setOf(0, 6, 12, 18, 24, 20, 4) .all { it in BingoPattern.N.examples.single() })
        assertEquals(17, BingoPattern.WINDMILL.examples.single().size)
        assertFalse(2 in BingoPattern.WINDMILL.examples.single())
        assertEquals(BingoPattern.REGULAR, BingoPattern.of("something new"))
    }

    @Test fun streamFailuresReadPlainly() {
        assertEquals("timed out", streamFailureReason(null))
        assertEquals("server refused (HTTP 403) [2004]", streamFailureReason(2004, 403))
        assertEquals("server not found [2001]", streamFailureReason(2001, causes = listOf("ExoPlaybackException", "UnknownHostException")))
        assertEquals("secure connection failed [2001]", streamFailureReason(2001, causes = listOf("SSLHandshakeException")))
        assertEquals("couldn't connect [2001]", streamFailureReason(2001))
        assertEquals("unreadable stream [3002]", streamFailureReason(3002))
        assertEquals("video decoder failed [4001]", streamFailureReason(4001))
        assertEquals("this device can't play it [4005]", streamFailureReason(4005))
        assertEquals("sound output failed [5001]", streamFailureReason(5001))
        assertEquals("timed out, no answer", timedOutDetail(false, 0, null, 0, null))
        assertEquals("timed out (got list, 0s loaded, no tracks)", timedOutDetail(true, 400, null, 0, null))
        assertEquals("timed out (got list, 12s loaded, avc1.64001f 1280x720, 0 shown, mp4a.40.2)",
            timedOutDetail(true, 12_300, "avc1.64001f 1280x720", 0, "mp4a.40.2"))
        assertEquals("no video tracks yet", videoTracksDetail(0, 0))
        assertEquals("video 0 of 4 playable", videoTracksDetail(4, 0))
        assertEquals("piece 1.5 MB in 2.3s", pieceDetail(200, 1_500_000, 2_310))
        assertEquals("piece HTTP 403", pieceDetail(403, 0, 100))
        assertEquals("piece failed: SocketTimeoutException", pieceDetail(null, 0, 0, "SocketTimeoutException"))
        assertEquals("timed out; sound output failed [5001]",
            failureSummary(listOf("timed out", "sound output failed [5001]", "timed out")))
    }
}
