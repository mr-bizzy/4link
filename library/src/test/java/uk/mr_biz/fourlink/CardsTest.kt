// SPDX-License-Identifier: Apache-2.0
package uk.mr_biz.fourlink

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.mr_biz.fourlink.Cards.Band

/** §16: cards and art. Every limit, what is dropped and what is kept, and the art frame's description. */
class CardsTest {

    private val card = Cards.Card(
        title = "4Usage", status = "Updated 2 min ago",
        bands = mapOf(Band.GO to "#2E7D32", Band.WATCH to "#F9A825", Band.CAUTION to "#EF6C00", Band.DANGER to "#C62828"),
        sections = listOf(
            Cards.Section("Claude", "burn.fast", "On course to run out", listOf(
                Cards.Row("5 hours", listOf("82%", "34.7%/h", "1h 30m"), 82.0, Band.CAUTION, "row/5h"),
                Cards.Row("Week", listOf("12.5%"), 12.5, Band.GO),
            ), Band.DANGER),
            Cards.Section(headline = "Nothing else"),
        ),
        list = Cards.Items("Upcoming resets", listOf("Today 14:00", "Friday 09:00")),
        actions = listOf("usage.refresh", "usage.open"),
        press = Cards.Press("tasks.complete", "id", "Complete"),
    )

    private fun read(o: JSONObject, drops: MutableList<String> = mutableListOf()) = Cards.parse(o.toString()) { drops += it }!!
    private fun rows(vararg r: JSONObject) = JSONObject().put("sections", JSONArray().put(JSONObject().put("title", "S").put("rows", JSONArray(r.toList()))))
    private fun row() = JSONObject().put("name", "n")

    // ---- cards.list ----

    @Test fun `the list survives its own text, in order`() {
        val list = listOf(Cards.Entry("b", "B", "4usage.card"), Cards.Entry("a", "A"))
        assertEquals(list, Cards.parseList(Cards.listToText(list)))
        assertFalse(JSONArray(Cards.listToText(list)).getJSONObject(1).has("state"))
    }

    @Test fun `each list limit drops the element, exactly at the limit is kept`() {
        fun el(id: Any?, title: Any?) = JSONObject().put("id", id).put("title", title)
        val a = JSONArray().put(el("i".repeat(200), "A")).put(el("i".repeat(201), "A")).put(el("t60", "t".repeat(60))).put(el("t61", "t".repeat(61)))
            .put(el(5, "A")).put(el("", "A")).put(el("x", null)).put("text").put(el("t60", "again"))
        val drops = mutableListOf<String>()
        assertEquals(listOf("i".repeat(200), "t60"), Cards.parseList(a.toString()) { drops += it }.map { it.id })
        assertEquals(7, drops.size)
    }

    @Test fun `at most 16 cards, the first 16 good ones, on both sides`() {
        val many = (1..18).map { Cards.Entry("c$it", "C") }
        val a = JSONArray().also { a -> many.forEach { a.put(JSONObject().put("id", it.id).put("title", it.title)) } }
        assertEquals(many.take(16), Cards.parseList(a.toString()))
        assertEquals(many.take(16), Cards.parseList(Cards.listToText(many)))
    }

    @Test fun `a bad state key goes and the card stays`() {
        val a = JSONArray().put(JSONObject().put("id", "a").put("title", "A").put("state", "Not A Key"))
            .put(JSONObject().put("id", "b").put("title", "B").put("state", 4))
        val drops = mutableListOf<String>()
        assertEquals(listOf(Cards.Entry("a", "A"), Cards.Entry("b", "B")), Cards.parseList(a.toString()) { drops += it })
        assertEquals(2, drops.size)
    }

    @Test fun `text that is not an array gives no cards`() {
        listOf(null, "{}", "nonsense").forEach { assertTrue(Cards.parseList(it).isEmpty()) }
    }

    // ---- The list's own state key ----

    private val entries = listOf(Cards.Entry("usage", "4Usage", "4usage.card"))
    private fun json(o: Outcome) = (o as Outcome.Ok).json

    @Test fun `the list's key travels beside the cards, never inside them`() {
        val reply = json(Cards.handleList(entries, "4usage.cards"))
        assertEquals(setOf("cards", "state"), JSONObject(reply).keys().asSequence().toSet())
        assertEquals("4usage.cards", JSONObject(reply).get("state"))
        assertEquals(Cards.Listing(entries, "4usage.cards"), Cards.parseListing(reply))
        assertEquals("a 1.2 reader sees the same cards", entries, Cards.parseList(JSONObject(reply).getString("cards")))
    }

    @Test fun `an empty list keeps its key, so a surface can wait for the first card`() {
        val reply = json(Cards.handleList(emptyList(), "4usage.cards"))
        assertEquals("[]", JSONObject(reply).getString("cards"))
        assertEquals(Cards.Listing(emptyList(), "4usage.cards"), Cards.parseListing(reply))
    }

    @Test fun `without a key the reply is as in 1_2`() {
        val reply = json(Cards.handleList(entries))
        assertEquals(setOf("cards"), JSONObject(reply).keys().asSequence().toSet())
        assertEquals(reply, json(Cards.handleList(entries, null)))
        val drops = mutableListOf<String>()
        assertEquals(Cards.Listing(entries, null), Cards.parseListing(reply) { drops += it })
        assertEquals("absent is not a drop", emptyList<String>(), drops)
    }

    @Test fun `an ill-formed list key goes and the cards stay, on both sides`() {
        for (bad in listOf<Any>("Not A Key", "nodot", "a." + "b".repeat(39), 7, JSONObject())) {
            val drops = mutableListOf<String>()
            val reply = JSONObject().put("cards", Cards.listToText(entries)).put("state", bad).toString()
            assertEquals("$bad", Cards.Listing(entries, null), Cards.parseListing(reply) { drops += it })
            assertEquals("$bad", 1, drops.size)
        }
        assertEquals("a." + "b".repeat(38), Cards.parseListing(json(Cards.handleList(entries, "a." + "b".repeat(38)))).state)
        val drops = mutableListOf<String>()
        assertFalse(JSONObject(json(Cards.handleList(entries, "nodot") { drops += it })).has("state"))
        assertEquals(1, drops.size)
    }

    @Test fun `a reply that cannot be read is no cards and no key`() {
        listOf(null, "[]", "nonsense", "{}").forEach { assertEquals(Cards.Listing(), Cards.parseListing(it)) }
        assertEquals(Cards.Listing(emptyList(), "4usage.cards"), Cards.parseListing("""{"cards":5,"state":"4usage.cards"}"""))
    }

    // ---- cards.get ----

    @Test fun `a card survives its own text`() {
        val drops = mutableListOf<String>()
        assertEquals(card, Cards.parse(Cards.toText(card) { drops += it }) { drops += it })
        assertEquals(emptyList<String>(), drops)
    }

    @Test fun `the order's own example reads as written`() {
        val text = """{ "title": "T", "status": "S",
          "bands": { "go": "#2E7D32", "watch": "#F9A825", "caution": "#EF6C00", "danger": "#C62828" },
          "sections": [ { "title": "A", "picture": "burn.fast", "headline": "H",
                          "rows": [ { "name": "N", "values": ["82%", "34.7%/h", "1h 30m"], "level": 82, "band": "caution" } ] } ],
          "list": { "title": "Upcoming resets", "items": ["x", "y"] }, "actions": ["l1", "l2"], "new": {"ignored": 1} }"""
        assertEquals(
            Cards.Card("T", "S", card.bands, listOf(Cards.Section("A", "burn.fast", "H", listOf(Cards.Row("N", listOf("82%", "34.7%/h", "1h 30m"), 82.0, Band.CAUTION)))),
                Cards.Items("Upcoming resets", listOf("x", "y")), listOf("l1", "l2")),
            Cards.parse(text),
        )
    }

    @Test fun `names at 60 are kept, at 61 the field goes and the rest stays`() {
        val at = "n".repeat(60)
        val over = "n".repeat(61)
        fun with(s: String) = JSONObject().put("title", s)
            .put("sections", JSONArray().put(JSONObject().put("title", s).put("headline", s).put("picture", "p").put("rows", JSONArray().put(row().put("name", s)).put(row()))))
            .put("list", JSONObject().put("title", s).put("items", JSONArray().put("i")))
        assertEquals(
            Cards.Card(at, sections = listOf(Cards.Section(at, "p", at, listOf(Cards.Row(at), Cards.Row("n")))), list = Cards.Items(at, listOf("i"))),
            read(with(at)),
        )
        val drops = mutableListOf<String>()
        assertEquals(
            Cards.Card(sections = listOf(Cards.Section(picture = "p", rows = listOf(Cards.Row("n")))), list = Cards.Items(null, listOf("i"))),
            read(with(over), drops),
        )
        assertTrue(drops.toString(), drops.size >= 5)
        assertTrue("a reason never carries the card's text", drops.none { "nnn" in it })
    }

    @Test fun `a picture or action id is at most 200`() {
        val o = JSONObject().put("sections", JSONArray().put(JSONObject().put("title", "a").put("picture", "p".repeat(200))).put(JSONObject().put("title", "b").put("picture", "p".repeat(201))))
            .put("actions", JSONArray().put("a".repeat(200)).put("a".repeat(201)).put("").put(7).put("ok").put("ok"))
        val c = read(o)
        assertEquals(listOf("p".repeat(200), null), c.sections.map { it.picture })
        assertEquals(listOf("a".repeat(200), "ok"), c.actions)
    }

    @Test fun `a value over 24 leaves its column blank, so the next keeps its place`() {
        val c = read(rows(row().put("values", JSONArray().put("v".repeat(25)).put("v".repeat(24)).put(3)), row().put("values", JSONArray(listOf("1", "2", "3", "4")))))
        assertEquals(listOf("", "v".repeat(24), ""), c.sections[0].rows[0].values)
        assertEquals(listOf("1", "2", "3"), c.sections[0].rows[1].values)
        assertEquals(c, Cards.parse(Cards.toText(c)))
    }

    @Test fun `a status at 120 is kept, at 121 it goes and the card stays`() {
        assertEquals(Cards.Card("T", "s".repeat(120)), read(JSONObject().put("title", "T").put("status", "s".repeat(120))))
        assertEquals(Cards.Card("T"), read(JSONObject().put("title", "T").put("status", "s".repeat(121))))
        assertEquals("s".repeat(120), Cards.parse(Cards.toText(Cards.Card(status = "s".repeat(120))))!!.status)
        assertNull(Cards.parse(Cards.toText(Cards.Card(status = "s".repeat(121))))!!.status)
    }

    @Test fun `a list item at 40 is kept, at 41 it goes and the rest stay`() {
        val items = listOf("i".repeat(41), "i".repeat(40), "x")
        assertEquals(items.drop(1), read(JSONObject().put("list", JSONObject().put("items", JSONArray(items)))).list!!.items)
        assertEquals(items.drop(1), Cards.parse(Cards.toText(Cards.Card(list = Cards.Items(items = items))))!!.list!!.items)
    }

    @Test fun `a section's band is one of the four, else none with the section kept`() {
        fun section(band: Any?) = JSONObject().put("headline", "H").put("band", band)
        val drops = mutableListOf<String>()
        val c = read(JSONObject().put("sections", JSONArray(listOf("go", "watch", "caution", "danger", null, "purple", "GO", 1).map(::section))), drops)
        assertEquals(listOf(Band.GO, Band.WATCH, Band.CAUTION, Band.DANGER, null, null, null, null), c.sections.map { it.band })
        assertTrue(c.sections.all { it.headline == "H" })
        assertEquals("absent is not a drop", 3, drops.size)
        assertEquals(c, Cards.parse(Cards.toText(c)))
        assertFalse("band" in Cards.toText(Cards.Card(sections = listOf(Cards.Section(headline = "H"))))!!)
    }

    @Test fun `a section with only a band is empty`() {
        assertTrue(read(JSONObject().put("sections", JSONArray().put(JSONObject().put("band", "go")))).sections.isEmpty())
    }

    @Test fun `a list item over the limit, blank or not text is dropped, and 12 are kept`() {
        val c = read(JSONObject().put("list", JSONObject().put("items", JSONArray().put("i".repeat(41)).put("").put(1).also { a -> (1..13).forEach { a.put("i$it") } })))
        assertEquals((1..12).map { "i$it" }, c.list!!.items)
    }

    @Test fun `too many sections, rows and actions keep the first`() {
        val eleven = 1..11
        val drops = mutableListOf<String>()
        val c = read(
            JSONObject().put("sections", JSONArray().also { a -> eleven.forEach { i -> a.put(JSONObject().put("title", "s$i").put("rows", JSONArray(eleven.map { JSONObject().put("name", "r$it") }))) } })
                .put("actions", JSONArray(eleven.map { "a$it" })), drops,
        )
        assertEquals((1..8).map { "s$it" }, c.sections.map { it.title })
        assertEquals((1..8).map { "r$it" }, c.sections[7].rows.map { it.name })
        assertEquals((1..6).map { "a$it" }, c.actions)
        assertTrue("sections: 3 dropped, over 8" in drops && "actions: 5 dropped, over 6" in drops)
    }

    @Test fun `a row with no name and a section with nothing in it are dropped`() {
        val c = read(JSONObject().put("sections", JSONArray().put(JSONObject()).put("x").put(JSONObject().put("rows", JSONArray().put(JSONObject().put("level", 5)))).put(JSONObject().put("title", "kept"))))
        assertEquals(listOf(Cards.Section("kept")), c.sections)
    }

    @Test fun `a level is 0 to 100, else dropped with the row kept`() {
        val c = read(rows(*listOf<Any>(0, 100, 12.5, -1, 100.5, "82", true).map { row().put("level", it) }.toTypedArray()))
        assertEquals(listOf(0.0, 100.0, 12.5, null, null, null, null), c.sections[0].rows.map { it.level })
        val text = Cards.toText(Cards.Card(sections = listOf(Cards.Section(rows = listOf(Cards.Row("a", level = Double.NaN), Cards.Row("b", level = 40.0))))))!!
        assertEquals(listOf(null, 40.0), Cards.parse(text)!!.sections[0].rows.map { it.level })
        assertTrue(text, "\"level\":40" in text && "40.0" !in text)
    }

    @Test fun `an unknown band reads as none`() {
        val c = read(rows(*listOf<Any>("go", "watch", "caution", "danger", "GO", "purple", 1).map { row().put("band", it) }.toTypedArray()))
        assertEquals(listOf(Band.GO, Band.WATCH, Band.CAUTION, Band.DANGER, null, null, null), c.sections[0].rows.map { it.band })
    }

    @Test fun `a colour is exactly #RRGGBB, of either case`() {
        listOf("#2E7D32", "#2e7d32", "#aBcDeF", "#000000").forEach { assertTrue(it, Cards.isColour(it)) }
        listOf("#FFF", "#2E7D32FF", "2E7D32", "#2E7D3", "#2E7D3G", "red", "", " #2E7D32", "#2E7D32 ", "#2E7D32\n", "rgb(1,2,3)", "#２E7D32")
            .forEach { assertFalse(it, Cards.isColour(it)) }
    }

    @Test fun `a bad or unknown band colour goes, the others stay`() {
        val drops = mutableListOf<String>()
        val c = read(JSONObject().put("bands", JSONObject().put("go", "#2e7d32").put("watch", "#FFF").put("caution", "#EF6C00FF").put("danger", 3).put("purple", "#112233")), drops)
        assertEquals(mapOf(Band.GO to "#2e7d32"), c.bands)
        assertEquals(4, drops.size)
        assertTrue(read(JSONObject().put("bands", "red").put("title", "T")).let { it.bands.isEmpty() && it.title == "T" })
    }

    @Test fun `a field of the wrong shape goes and the rest stays`() {
        val c = read(JSONObject().put("title", 5).put("status", "S").put("sections", "x").put("list", JSONArray()).put("actions", JSONObject()))
        assertEquals(Cards.Card(status = "S"), c)
    }

    // ---- Pressing a row ----

    @Test fun `a row id at 100 is kept, else it goes and the row stays, not pressable`() {
        val drops = mutableListOf<String>()
        val c = read(rows(*listOf<Any>("i".repeat(100), "i".repeat(101), 7, "").map { row().put("id", it) }.toTypedArray(), row()), drops)
        assertEquals(listOf("i".repeat(100), null, null, null, null), c.sections[0].rows.map { it.id })
        assertEquals(2, drops.size)
        assertNull(Cards.parse(Cards.toText(Cards.Card(sections = listOf(Cards.Section(rows = listOf(Cards.Row("a", id = "i".repeat(101))))))))!!.sections[0].rows[0].id)
    }

    @Test fun `press limits, a bad function or argument ends the press, a bad label only itself`() {
        fun press(f: Any?, a: Any?, l: Any? = null) =
            read(JSONObject().put("title", "T").put("press", JSONObject().put("function", f).put("argument", a).put("label", l))).also { assertEquals("T", it.title) }.press
        val f200 = "a." + "b".repeat(198)
        assertEquals(Cards.Press(f200, "a".repeat(60), "l".repeat(24)), press(f200, "a".repeat(60), "l".repeat(24)))
        assertEquals(Cards.Press("tasks.complete", "id"), press("tasks.complete", "id"))
        assertEquals(Cards.Press("tasks.complete", "id"), press("tasks.complete", "id", "l".repeat(25)))
        assertEquals(Cards.Press("tasks.complete", "id"), press("tasks.complete", "id", 5))
        for ((f, a) in listOf(f200 + "b" to "id", "Tasks.Complete" to "id", "nodot" to "id", 5 to "id", null to "id", "a.b" to "a".repeat(61), "a.b" to "", "a.b" to null, "a.b" to 3)) {
            assertNull("$f $a", press(f, a))
        }
        assertEquals(Cards.Card("T"), read(JSONObject().put("title", "T").put("press", "tasks.complete")))
        assertNull(Cards.parse(Cards.toText(card.copy(press = Cards.Press("BAD", "id"))))!!.press)
    }

    private fun fn(id: String = "tasks.complete", effect: Effect = Effect.CHANGE, frame: Boolean = false, required: Set<String> = emptySet(), confirm: Boolean = false) = FunctionSpec(
        id, "2.1", "Complete", "Completes a task.", effect,
        Schema.Obj(mapOf("id" to Schema.Str(), "number" to Schema.Num(), "title" to Schema.Str()), required), frame = frame, confirmAlways = confirm, userOnly = confirm,
    )

    @Test fun `the pressable function comes from the catalogue, with its own effect, confirm and origin`() {
        for (e in listOf(Effect.CREATE, Effect.CHANGE, Effect.DELETE)) {
            val f = fn(effect = e, required = setOf("id"), confirm = true)
            assertSame(f, Cards.pressOf(card, Catalogue("4Tasks", listOf(fn("tasks.other"), f))))
        }
        assertNull(Cards.pressOf(card.copy(press = null), Catalogue("4Tasks", listOf(fn()))))
    }

    @Test fun `a press that may not run is ignored, with the card kept`() {
        fun ignored(f: FunctionSpec, argument: String = "id"): String {
            val why = mutableListOf<String>()
            assertNull(Cards.pressOf(card.copy(press = Cards.Press("tasks.complete", argument)), Catalogue("4Tasks", listOf(f))) { why += it })
            return why.single()
        }
        assertTrue("catalogue" in ignored(fn("tasks.other")))
        assertTrue("read" in ignored(fn(effect = Effect.READ)))
        assertTrue("frame" in ignored(fn(frame = true)))
        assertTrue("text" in ignored(fn(), "number"))
        assertTrue("text" in ignored(fn(), "missing"))
        assertTrue("another" in ignored(fn(required = setOf("id", "title"))))
    }

    @Test fun `a press sends exactly the row's id, and a row without one sends nothing`() {
        val (withId, without) = card.sections[0].rows
        val a = Cards.pressArguments(card.press!!, withId)!!
        assertEquals("""{"id":"row/5h"}""", a.toString())
        assertNull(Validation.problem(fn(required = setOf("id")), a.toString()))
        assertNull(Cards.pressArguments(card.press, without))
        assertEquals(setOf("task"), Cards.pressArguments(Cards.Press("tasks.complete", "task"), withId)!!.keys().asSequence().toSet())
    }

    @Test fun `without ids or a press the text is as in 1_3`() {
        val o = JSONObject(Cards.toText(Cards.Card("T", sections = listOf(Cards.Section(rows = listOf(Cards.Row("a"))))))!!)
        assertFalse(o.has("press"))
        assertEquals(setOf("name"), o.getJSONArray("sections").getJSONObject(0).getJSONArray("rows").getJSONObject(0).keys().asSequence().toSet())
    }

    @Test fun `text that is not an object is no card`() {
        listOf(null, "[]", "nonsense", "{").forEach { assertNull(Cards.parse(it)) }
    }

    @Test fun `64 KiB of text is read, one byte more is not, counted in UTF-8`() {
        fun sized(n: Int, c: String) = """{"title":"T","x":""}""".let { base ->
            val bytes = c.toByteArray().size
            val room = n - base.length
            base.replace("\"x\":\"\"", "\"x\":\"" + c.repeat(room / bytes) + "a".repeat(room % bytes) + "\"")
        }
        for (c in listOf("a", "é", "€")) {
            assertEquals(65_536, sized(65_536, c).toByteArray().size)
            assertEquals("T", Cards.parse(sized(65_536, c))?.title)
            val drops = mutableListOf<String>()
            assertNull(Cards.parse(sized(65_537, c)) { drops += it })
            assertEquals(listOf("card over 65536 bytes"), drops)
        }
    }

    /** A card with every count at its limit, and every text and id at its limit and made by [fill]. */
    private fun full(fill: (Int) -> String) = Cards.Card(
        fill(60), fill(120), Band.entries.associateWith { "#2E7D32" },
        List(8) { Cards.Section(fill(60), fill(200), fill(60), List(8) { Cards.Row(fill(60), List(3) { fill(24) }, 33.333333333333336, Band.CAUTION, fill(100)) }, Band.CAUTION) },
        Cards.Items(fill(60), List(12) { fill(40) }), List(6) { "$it" + fill(199) },
        Cards.Press("a." + "b".repeat(198), fill(60), fill(24)),
    )

    /** Three-byte characters throughout, ids too, and a slash in each, which Android's JSON writes as two bytes. */
    @Test fun `the largest legal card is under the cap`() {
        val largest = full { n -> "/" + "漢".repeat(n - 1) }
        val drops = mutableListOf<String>()
        val text = Cards.toText(largest) { drops += it }!!
        assertEquals(largest, Cards.parse(text) { drops += it })
        assertEquals(emptyList<String>(), drops)
        val here = text.toByteArray().size
        val onAndroid = here + text.count { it == '/' }
        assertEquals(63_858 to 64_225, here to onAndroid)
        assertTrue(onAndroid < Cards.CARD_BYTES_MAX)
    }

    /** Only control characters, six bytes each in JSON, can take a card within the other limits over the cap. */
    private val huge = full { "\u0001".repeat(it) }

    @Test fun `the provider never sends a card over the size, it answers too_large`() {
        assertNull(Cards.toText(huge))
        assertEquals("too_large", (Cards.handleGet(args("id" to "c"), { huge }) as Outcome.Failed).reason)
    }

    @Test fun `building applies the same rules, so the reader drops nothing of it`() {
        val drops = mutableListOf<String>()
        val text = Cards.toText(card.copy(title = "t".repeat(61), bands = mapOf(Band.GO to "green"), actions = List(9) { "a$it" }))!!
        assertEquals(card.copy(title = null, bands = emptyMap(), actions = List(6) { "a$it" }), Cards.parse(text) { drops += it })
        assertEquals(emptyList<String>(), drops)
    }

    @Test fun `an action not in the provider's links is not shown`() {
        fun link(id: String) = Links.Link(id, id, "usage.refresh", "1.0", JSONObject())
        assertEquals(listOf("usage.open"), Cards.actionsOf(card, listOf(link("other"), link("usage.open"))).map { it.id })
    }

    // ---- art.get ----

    private fun layout(w: Any? = 256, h: Any? = 256, stride: Any? = 1024, format: Any? = "RGBA_8888", bytes: Int = 262_144) =
        Cards.artLayout(JSONObject().put("width", w).put("height", h).put("stride", stride).put("format", format).toString(), bytes)

    @Test fun `a frame at the cap is read, and a padded stride within it`() {
        assertEquals(Cards.ArtLayout(256, 256, 1024), layout())
        assertEquals(Cards.ArtLayout(10, 10, 64), layout(10, 10, 64, bytes = 4096))
        assertEquals(Cards.ArtLayout(1, 1, 4), layout(1, 1, 4, bytes = 4))
    }

    @Test fun `over the cap in any way is refused`() {
        assertNull(layout(w = 257, h = 1, stride = 1028))
        assertNull(layout(w = 1, h = 257, stride = 4))
        assertNull(layout(stride = 1028))
        assertNull(layout(w = 1, h = 1, stride = 4, bytes = 262_145))
        assertNull(layout(w = 1, h = 256, stride = Int.MAX_VALUE))
    }

    @Test fun `a mis-described frame is refused`() {
        assertNull(layout(stride = 1023))
        assertNull(layout(bytes = 262_143))
        assertNull(layout(format = "RGB_565"))
        assertNull(layout(format = null))
        assertNull(layout(w = 0))
        assertNull(layout(h = -1))
        assertNull(layout(w = 1.5))
        assertNull(layout(w = "256"))
        val why = mutableListOf<String>()
        assertNull(Cards.artLayout("nonsense", 4) { why += it })
        assertNull(Cards.artLayout(null, 4) { why += it })
        assertEquals(2, why.size)
    }

    @Test fun `the provider describes what it shares, and shares nothing over the cap`() {
        val rgba = ByteArray(2 * 3 * 4) { it.toByte() }
        val shared = mutableListOf<ByteArray>()
        val frame = Any()
        fun art(a: Cards.ArtPixels?) = Cards.handleArt(args("id" to "burn.fast"), { a }) { shared += it; frame }
        val ok = art(Cards.ArtPixels(2, 3, rgba)) as Outcome.Ok
        assertSame(frame, ok.frame)
        assertArrayEquals(rgba, shared.single())
        assertEquals(Cards.ArtLayout(2, 3, 8), Cards.artLayout(ok.json, rgba.size))
        assertTrue(art(Cards.ArtPixels(257, 1, ByteArray(1028))) is Outcome.Failed)
        assertTrue(art(Cards.ArtPixels(2, 3, ByteArray(23))) is Outcome.Failed)
        assertEquals(1, shared.size)
    }

    // ---- The functions ----

    @Test fun `an unknown card or picture is refused as not_found, an ill id is bad_arguments`() {
        for (o in listOf(Cards.handleGet(args("id" to "x"), { null }), Cards.handleArt(args("id" to "x"), { null }) { it })) {
            assertEquals("not_found" to false, (o as Outcome.Refused).let { it.reason to it.fixable })
        }
        for (bad in listOf(args(), args("id" to ""), args("id" to 3), args("id" to "i".repeat(201)))) {
            assertTrue(Cards.handleGet(bad, { card }) is Outcome.BadArguments)
            assertTrue(Cards.handleArt(bad, { null }) { it } is Outcome.BadArguments)
        }
    }

    @Test fun `the three entries are reads in the schema subset, and only art carries a frame`() {
        val back = Catalogue.parse(Catalogue("x", listOf(Cards.LIST_SPEC, Cards.GET_SPEC, Cards.ART_SPEC)).toJson())!!
        assertTrue(back.dropped.isEmpty())
        assertEquals(listOf("cards.list", "cards.get", "art.get"), back.catalogue.functions.map { it.id })
        assertTrue(back.catalogue.functions.all { it.effect == Effect.READ })
        assertEquals(listOf("1.1", "1.1", "1.0"), back.catalogue.functions.map { it.version })
        assertEquals(listOf(false, false, true), back.catalogue.functions.map { it.frame })
        assertEquals(listOf(Cards.LIST_SPEC, Cards.GET_SPEC, Cards.ART_SPEC), back.catalogue.functions)
    }

    private val catalogue = Catalogue("4Usage", ECHO.functions + listOf(Cards.LIST_SPEC, Cards.GET_SPEC, Cards.ART_SPEC))

    @Test fun `none is ever offered to a model or called for one`() {
        assertEquals(ECHO.functions, Plumbing.forModel(catalogue).functions)
        listOf(Cards.LIST, Cards.GET, Cards.ART).forEach { assertNotNull(Plumbing.refusalForModel(it)) }
        assertNull(Plumbing.refusalForModel("article.read"))
    }

    @Test fun `through the core, family reads a card and a paired app is not_granted whatever its grant`() {
        val signers = FakeSigners().install(1, "uk.mr_biz.fourkeys", OUR_DIGEST).install(2, "com.other", OTHER_DIGEST)
        val pairings = PairingStore(MemoryStorage())
        pairings.put(Pairing("com.other", OTHER_DIGEST, setOf(Cards.LIST, Cards.GET, Cards.ART), 1L, FourLink.VERSION))
        val gate = ProviderGate(family(), pairings, signers, RateLimiter(now = FixedClock()), AuditLog(MemoryStorage()), FixedClock())
        val core = ProviderCore("4Usage", { catalogue }, gate) { f, a, _ ->
            when (f.id) {
                Cards.LIST -> Cards.handleList(listOf(Cards.Entry("usage", "4Usage", "4usage.card")))
                Cards.GET -> Cards.handleGet(a, { id -> card.takeIf { id == "usage" } })
                else -> Cards.handleArt(a, { Cards.ArtPixels(1, 1, ByteArray(4)) }) { it }
            }
        }
        val us = CallerIdentity.identify(1, signers)
        val list = core.invoke(us, Cards.LIST, "{}", "1") as Reply.Json
        assertEquals("usage", Cards.parseList(JSONObject(list.json).getString("cards")).single().id)
        val got = core.invoke(us, Cards.GET, """{"id":"usage"}""", "1") as Reply.Json
        assertEquals(card, Cards.parse(JSONObject(got.json).getString("card")))
        assertNotNull((core.invoke(us, Cards.ART, """{"id":"burn.fast"}""", "1") as Reply.Json).frame)
        val gone = core.invoke(us, Cards.GET, """{"id":"gone"}""", "1") as Reply.Error
        assertEquals(ErrorCode.REFUSED to "not_found", gone.code to gone.reason)
        val stranger = CallerIdentity.identify(2, signers)
        listOf(Cards.LIST, Cards.GET, Cards.ART).forEach {
            assertEquals(it, ErrorCode.NOT_GRANTED, (core.invoke(stranger, it, """{"id":"usage"}""", "1") as Reply.Error).code)
        }
    }

    @Test fun `the library says 1_4, and the major still matches`() {
        assertEquals("1.4", FourLink.VERSION)
        assertTrue(HelloReply("x", "1.0", Standing.FAMILY).usable && HelloReply("x", FourLink.VERSION, Standing.FAMILY).usable)
    }
}
