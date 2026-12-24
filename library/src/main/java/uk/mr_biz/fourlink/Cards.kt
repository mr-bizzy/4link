// SPDX-License-Identifier: Apache-2.0
package uk.mr_biz.fourlink

import org.json.JSONArray
import org.json.JSONObject

/**
 * Cards and art (§16): one app's whole widget as content, for a control surface to lay out.
 * `cards.list` names an app's cards, `cards.get` gives one, `art.get` gives one painted picture as a
 * FRAME (§4a). Both sides use this object, so the provider and the caller cannot drift. The reader
 * enforces every limit: what is over one or ill-formed is dropped with a log line and the rest is
 * kept. A card is content, never layout, and its text is untrusted like any description (§8).
 * Family callers only in 1.0 ([ProviderGate]); never offered to a model ([Plumbing]).
 */
object Cards {
    const val LIST = "cards.list"
    const val GET = "cards.get"
    const val ART = "art.get"
    const val VERSION = "1.0"
    /** `cards.list` alone is 1.1: its reply may carry the list's own [KEY_STATE] (§16a). */
    const val LIST_VERSION = "1.1"
    /** `cards.get` is 1.1: a row may carry an id, and a card a [Press] (§16b). */
    const val GET_VERSION = "1.1"

    const val KEY_CARDS = "cards"
    const val KEY_CARD = "card"
    /** Beside [KEY_CARDS] in the `cards.list` reply: the state key of the LIST. */
    const val KEY_STATE = "state"
    const val KEY_ID = "id"

    /** An id of a card, a picture or an action: as long as a link's (§14a). */
    const val ID_MAX = Links.ID_MAX
    /** A title, a headline, a row's name: a link's name length (§14a). */
    const val NAME_MAX = Links.NAME_MAX
    /** The card's status, which is a sentence. */
    const val STATUS_MAX = 120
    /** One value of a row. */
    const val VALUE_MAX = 24
    /** One item of the list. */
    const val ITEM_MAX = 40
    /** A row's id: shorter than [ID_MAX], because 64 of them must fit [CARD_BYTES_MAX] in any script. */
    const val ROW_ID_MAX = 100
    /** A [Press]: its function's id, its argument's name, its verb. */
    const val FUNCTION_MAX = 200
    const val ARGUMENT_MAX = 60
    const val LABEL_MAX = 24

    const val MAX_CARDS = 16
    const val MAX_SECTIONS = 8
    const val MAX_ROWS = 8
    const val MAX_VALUES = 3
    const val MAX_ITEMS = 12
    const val MAX_ACTIONS = 6
    /** The card's text, in UTF-8 bytes (64 KiB): a guard against a faulty provider, which a card within the other limits never meets. */
    const val CARD_BYTES_MAX = 65_536

    /** The four things a bar or figure may say, and the only names `bands` may colour. */
    enum class Band(val wire: String) {
        GO("go"), WATCH("watch"), CAUTION("caution"), DANGER("danger");

        companion object {
            /** An unknown band reads as none. */
            fun ofWire(s: String?): Band? = entries.firstOrNull { it.wire == s }
        }
    }

    private val COLOUR = Regex("#[0-9A-Fa-f]{6}")

    /** Exactly `#RRGGBB`, six hex digits of either case: no alpha, no short form, no name, no space. */
    fun isColour(s: String): Boolean = COLOUR.matches(s)

    /** An id in the manner of a link's: not blank, at most [ID_MAX]. */
    fun isId(s: String): Boolean = Links.isIconId(s)

    /** One element of `cards.list`. A ping for [state] (§15c) means "read this card again". */
    data class Entry(val id: String, val title: String, val state: String? = null)

    /** A whole `cards.list` reply. A ping for [state] (§15c) means "the LIST changed: read it again". */
    data class Listing(val cards: List<Entry> = emptyList(), val state: String? = null)

    /**
     * One card. [title] is null when the provider sent none that keeps to the limits; the surface then
     * has the one from `cards.list`. [bands] are the provider's own colours, for THIS card's bars,
     * figures and section headlines, and nothing else (§16b). [actions] are link ids, resolved by [actionsOf].
     */
    data class Card(
        val title: String? = null,
        val status: String? = null,
        val bands: Map<Band, String> = emptyMap(),
        val sections: List<Section> = emptyList(),
        val list: Items? = null,
        val actions: List<String> = emptyList(),
        val press: Press? = null,
    )

    /**
     * What a press on any row with an id does (§16b): the ordinary invoke of [function], one of the same
     * provider's own, with the row's id in its text argument [argument]. [label] is the verb to show.
     */
    data class Press(val function: String, val argument: String, val label: String? = null)

    /**
     * [picture] is an art id: `art.get` for the painted picture, `icons.get` for the one-path fallback.
     * [band] colours the [headline], as a row's band colours the row.
     */
    data class Section(
        val title: String? = null,
        val picture: String? = null,
        val headline: String? = null,
        val rows: List<Row> = emptyList(),
        val band: Band? = null,
    ) {
        /** Nothing to show: a band alone colours nothing. */
        internal val isEmpty: Boolean get() = title == null && picture == null && headline == null && rows.isEmpty()
    }

    /** [values] are in columns, so a blank one keeps its place. [level] is 0 to 100 ([State.isLevel]). */
    data class Row(
        val name: String,
        val values: List<String> = emptyList(),
        val level: Double? = null,
        val band: Band? = null,
        /** Opaque to the surface: what [Press] sends. Without one, the row is not pressable. */
        val id: String? = null,
    )

    data class Items(val title: String? = null, val items: List<String> = emptyList())

    // ---- cards.list ----

    /** Why [e] breaks §16a, or null when it is fine (uniqueness and `state` apart). */
    fun problem(e: Entry): String? = when {
        e.id.isBlank() -> "no id"
        e.id.length > ID_MAX -> "id over $ID_MAX"
        e.title.isBlank() -> "no title"
        e.title.length > NAME_MAX -> "title over $NAME_MAX"
        else -> null
    }

    private fun kept(entries: List<Pair<Int, Entry>>, onDrop: (String) -> Unit): List<Entry> {
        val out = mutableListOf<Entry>()
        val seen = mutableSetOf<String>()
        for ((i, e) in entries) {
            val why = problem(e) ?: when {
                e.id in seen -> "duplicate id"
                out.size == MAX_CARDS -> "over $MAX_CARDS cards"
                else -> null
            }
            if (why != null) { onDrop("card $i dropped: $why"); continue }
            seen += e.id
            out += if (e.state != null && !State.isName(e.state)) e.copy(state = null).also { onDrop("card $i: state dropped, card kept") } else e
        }
        return out
    }

    /** The `cards` output as the provider sends it, by the same rules as [parseList]. */
    fun listToText(entries: List<Entry>, onDrop: (String) -> Unit = {}): String = JSONArray().also { a ->
        for (e in kept(entries.mapIndexed { i, e -> i to e }, onDrop)) {
            a.put(JSONObject().put("id", e.id).put("title", e.title).also { o -> e.state?.let { o.put("state", it) } })
        }
    }.toString()

    /** The cards in [text], in the array's order. A bad element is dropped, a bad `state` alone is not the card's end. */
    fun parseList(text: String?, onDrop: (String) -> Unit = {}): List<Entry> {
        val a = runCatching { JSONArray(text ?: return emptyList()) }.getOrElse { onDrop("not a JSON array"); return emptyList() }
        val read = mutableListOf<Pair<Int, Entry>>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i)
            if (o == null) { onDrop("card $i dropped: not an object"); continue }
            read += i to Entry(
                (o.opt("id") as? String)?.trim().orEmpty(), (o.opt("title") as? String)?.trim().orEmpty(),
                text(o, "state", "card $i", onDrop),
            )
        }
        return kept(read, onDrop)
    }

    /**
     * The whole `cards.list` reply, from its [json]: the cards by [parseList]'s rules, and the list's own
     * state key, null when the provider sent none (a 1.2 provider) or an ill-formed one.
     */
    fun parseListing(json: String?, onDrop: (String) -> Unit = {}): Listing {
        val o = runCatching { JSONObject(json ?: return Listing()) }.getOrElse { onDrop("not a JSON object"); return Listing() }
        return Listing(parseList(text(o, KEY_CARDS, "list", onDrop), onDrop), listState(text(o, KEY_STATE, "list", onDrop), onDrop))
    }

    private fun listState(key: String?, onDrop: (String) -> Unit): String? =
        key?.takeIf { State.isName(it).also { ok -> if (!ok) onDrop("list: state dropped, cards kept") } }

    // ---- cards.get ----

    /** [o]'s [key] as trimmed text; null when absent or blank, and dropped with a reason when it is not text. */
    private fun text(o: JSONObject, key: String, where: String, onDrop: (String) -> Unit): String? {
        val raw = o.opt(key) ?: return null
        return (raw as? String)?.trim()?.ifEmpty { null }.also { if (raw !is String) onDrop("$where: $key dropped, not text") }
    }

    /** [o]'s [key] as an array; empty when absent, and dropped with a reason when it is not one. */
    private fun array(o: JSONObject, key: String, where: String, onDrop: (String) -> Unit): JSONArray {
        val raw = o.opt(key) ?: return JSONArray()
        return raw as? JSONArray ?: JSONArray().also { onDrop("$where: $key dropped, not an array") }
    }

    private fun within(s: String?, max: Int, what: String, onDrop: (String) -> Unit): String? = when {
        s.isNullOrBlank() -> null
        s.length > max -> { onDrop("$what dropped: over $max"); null }
        else -> s
    }

    private fun <T> List<T>.atMost(max: Int, what: String, onDrop: (String) -> Unit): List<T> {
        if (size > max) onDrop("$what: ${size - max} dropped, over $max")
        return take(max)
    }

    /**
     * [card] within every limit of §16b but its total size: what is over one or ill-formed goes, and
     * the rest stays. The one place the limits are applied, for the provider and for the reader.
     */
    fun limited(card: Card, onDrop: (String) -> Unit = {}): Card = Card(
        title = within(card.title, NAME_MAX, "title", onDrop),
        status = within(card.status, STATUS_MAX, "status", onDrop),
        bands = card.bands.filter { (band, colour) ->
            isColour(colour).also { if (!it) onDrop("bands: ${band.wire} dropped, not #RRGGBB") }
        },
        sections = card.sections.mapIndexedNotNull { i, s ->
            val kept = Section(
                title = within(s.title, NAME_MAX, "section $i title", onDrop),
                picture = within(s.picture, ID_MAX, "section $i picture", onDrop),
                headline = within(s.headline, NAME_MAX, "section $i headline", onDrop),
                rows = s.rows.mapIndexedNotNull { j, r -> limited(r, "section $i row $j", onDrop) }.atMost(MAX_ROWS, "section $i rows", onDrop),
                band = s.band,
            )
            kept.takeIf { !it.isEmpty }.also { if (it == null) onDrop("section $i dropped: empty") }
        }.atMost(MAX_SECTIONS, "sections", onDrop),
        list = card.list?.let { l ->
            Items(
                within(l.title, NAME_MAX, "list title", onDrop),
                l.items.mapIndexedNotNull { i, s ->
                    if (s.isBlank()) { onDrop("list item $i dropped: empty"); null } else within(s, ITEM_MAX, "list item $i", onDrop)
                }.atMost(MAX_ITEMS, "list items", onDrop),
            ).takeIf { it != Items() }
        },
        actions = card.actions.filterIndexed { i, id -> isId(id).also { if (!it) onDrop("action $i dropped: not a link id") } }
            .distinct().atMost(MAX_ACTIONS, "actions", onDrop),
        press = card.press?.let { limited(it, onDrop) },
    )

    private fun limited(p: Press, onDrop: (String) -> Unit): Press? {
        val why = when {
            p.function.length > FUNCTION_MAX || !FunctionSpec.ID.matches(p.function) -> "function is not a 4Link id"
            p.argument.isBlank() || p.argument.length > ARGUMENT_MAX -> "argument is empty or over $ARGUMENT_MAX"
            else -> return Press(p.function, p.argument, within(p.label, LABEL_MAX, "press label", onDrop))
        }
        onDrop("press dropped: $why")
        return null
    }

    private fun limited(r: Row, where: String, onDrop: (String) -> Unit): Row? {
        val name = within(r.name, NAME_MAX, "$where name", onDrop)
        if (name == null) { onDrop("$where dropped: no name"); return null }
        return Row(
            name,
            // Values are columns: one that is dropped leaves a blank, so the next does not move into its place.
            r.values.atMost(MAX_VALUES, "$where values", onDrop).mapIndexed { i, v -> within(v, VALUE_MAX, "$where value $i", onDrop).orEmpty() },
            r.level?.takeIf { l -> State.isLevel(l).also { if (!it) onDrop("$where: level dropped") } },
            r.band,
            within(r.id, ROW_ID_MAX, "$where id", onDrop),
        )
    }

    /**
     * [card] as `cards.get` returns it, by the same rules as [parse], so nothing written here is dropped
     * there. Null when the text is still over [CARD_BYTES_MAX] (the provider answers `too_large`).
     */
    fun toText(card: Card, onDrop: (String) -> Unit = {}): String? {
        val c = limited(card, onDrop)
        val o = JSONObject()
        c.title?.let { o.put("title", it) }
        c.status?.let { o.put("status", it) }
        if (c.bands.isNotEmpty()) o.put("bands", JSONObject().also { b -> c.bands.forEach { (k, v) -> b.put(k.wire, v) } })
        if (c.sections.isNotEmpty()) o.put("sections", JSONArray().also { a -> c.sections.forEach { a.put(json(it)) } })
        c.list?.let { l -> o.put("list", JSONObject().also { j -> l.title?.let { j.put("title", it) } }.put("items", JSONArray(l.items))) }
        if (c.actions.isNotEmpty()) o.put("actions", JSONArray(c.actions))
        c.press?.let { p -> o.put("press", JSONObject().put("function", p.function).put("argument", p.argument).also { j -> p.label?.let { j.put("label", it) } }) }
        val text = o.toString()
        return text.takeIf(::fits).also { if (it == null) onDrop("card over $CARD_BYTES_MAX bytes") }
    }

    private fun json(s: Section): JSONObject = JSONObject().also { o ->
        s.title?.let { o.put("title", it) }
        s.picture?.let { o.put("picture", it) }
        s.headline?.let { o.put("headline", it) }
        s.band?.let { o.put("band", it.wire) }
        if (s.rows.isNotEmpty()) o.put("rows", JSONArray().also { a -> s.rows.forEach { a.put(json(it)) } })
    }

    private fun json(r: Row): JSONObject = JSONObject().put("name", r.name).also { o ->
        if (r.values.isNotEmpty()) o.put("values", JSONArray(r.values))
        r.level?.let { o.put("level", if (it % 1.0 == 0.0) it.toLong() else it) }
        r.band?.let { o.put("band", it.wire) }
        r.id?.let { o.put("id", it) }
    }

    /** The length first: UTF-8 is never shorter than the text, so a huge text is not encoded to be refused. */
    private fun fits(text: String): Boolean = text.length <= CARD_BYTES_MAX && text.toByteArray().size <= CARD_BYTES_MAX

    /**
     * The card in [text]. What is over a limit or ill-formed is dropped, [onDrop] is told why (never the
     * card's own text), and the rest is kept. Null only when the whole is over [CARD_BYTES_MAX] or is
     * not a JSON object.
     */
    fun parse(text: String?, onDrop: (String) -> Unit = {}): Card? {
        if (text == null) return null
        if (!fits(text)) { onDrop("card over $CARD_BYTES_MAX bytes"); return null }
        val o = runCatching { JSONObject(text) }.getOrElse { onDrop("not a JSON object"); return null }
        return limited(
            Card(
                title = text(o, "title", "card", onDrop),
                status = text(o, "status", "card", onDrop),
                bands = bands(o.opt("bands"), onDrop),
                sections = objects(array(o, "sections", "card", onDrop), "section", onDrop).map { (i, s) -> section(s, i, onDrop) },
                list = o.opt("list")?.let { raw ->
                    (raw as? JSONObject)?.let { Items(text(it, "title", "list", onDrop), strings(array(it, "items", "list", onDrop), "list item", onDrop)) }
                        .also { if (it == null) onDrop("list dropped: not an object") }
                },
                actions = strings(array(o, "actions", "card", onDrop), "action", onDrop),
                press = o.opt("press")?.let { raw ->
                    (raw as? JSONObject)?.let { Press(text(it, "function", "press", onDrop).orEmpty(), text(it, "argument", "press", onDrop).orEmpty(), text(it, "label", "press", onDrop)) }
                        .also { if (it == null) onDrop("press dropped: not an object") }
                },
            ),
            onDrop,
        )
    }

    private fun bands(raw: Any?, onDrop: (String) -> Unit): Map<Band, String> {
        if (raw == null) return emptyMap()
        val o = raw as? JSONObject ?: return emptyMap<Band, String>().also { onDrop("bands dropped: not an object") }
        val out = linkedMapOf<Band, String>()
        for (key in o.keys()) {
            val band = Band.ofWire(key)
            if (band == null) onDrop("bands: an unknown band dropped")
            // Not trimmed, and a value that is not text becomes one that is no colour: `limited` says so.
            else out[band] = o.opt(key) as? String ?: ""
        }
        return out
    }

    private fun section(o: JSONObject, i: Int, onDrop: (String) -> Unit): Section {
        val where = "section $i"
        return Section(
            text(o, "title", where, onDrop), text(o, "picture", where, onDrop), text(o, "headline", where, onDrop),
            objects(array(o, "rows", where, onDrop), "$where row", onDrop).map { (j, r) -> row(r, "$where row $j", onDrop) },
            band(o, where, onDrop),
        )
    }

    private fun row(o: JSONObject, where: String, onDrop: (String) -> Unit): Row = Row(
        text(o, "name", where, onDrop).orEmpty(),
        strings(array(o, "values", where, onDrop), "$where value", onDrop),
        o.opt("level")?.let { raw -> (raw as? Number)?.toDouble().also { if (it == null) onDrop("$where: level dropped") } },
        band(o, where, onDrop),
        text(o, "id", where, onDrop),
    )

    /** A section's or a row's `band`; an unknown one reads as none. */
    private fun band(o: JSONObject, where: String, onDrop: (String) -> Unit): Band? =
        o.opt("band")?.let { raw -> Band.ofWire(raw as? String).also { if (it == null) onDrop("$where: unknown band dropped") } }

    private fun objects(a: JSONArray, what: String, onDrop: (String) -> Unit): List<Pair<Int, JSONObject>> =
        (0 until a.length()).mapNotNull { i ->
            a.optJSONObject(i)?.let { i to it }.also { if (it == null) onDrop("$what $i dropped: not an object") }
        }

    /** An element that is not text reads as blank: [limited] drops it, or keeps its column empty. */
    private fun strings(a: JSONArray, what: String, onDrop: (String) -> Unit): List<String> = (0 until a.length()).map { i ->
        (a.opt(i) as? String)?.trim() ?: "".also { onDrop("$what $i is not text") }
    }

    /**
     * The links [card]'s actions name, in the card's order, from the same provider's latest [links]
     * (§14b). An id that is not there is not shown. A press is the ordinary invoke, [Origin.USER].
     */
    fun actionsOf(card: Card, links: List<Links.Link>): List<Links.Link> =
        card.actions.mapNotNull { id -> links.firstOrNull { it.id == id } }

    /**
     * The function a press on [card]'s rows runs, as the same provider's [catalogue] declares it, or null
     * when no row is pressable (§16b): no `press`, or one naming a function that is not in the catalogue,
     * is a read, carries a frame, does not take that argument as text, or cannot run on it alone. [onIgnored]
     * is told why. Its effect, `confirm` and `origin` come from here, never from the card: the surface asks
     * its user by them (§3b, §3d) and invokes with [Origin.USER].
     */
    fun pressOf(card: Card, catalogue: Catalogue, onIgnored: (String) -> Unit = {}): FunctionSpec? {
        val press = card.press ?: return null
        val f = catalogue.find(press.function)
        val why = when {
            f == null -> "its function is not in the catalogue"
            f.effect == Effect.READ -> "its function is a read"
            f.frame -> "its function carries a frame"
            f.input.properties[press.argument] !is Schema.Str -> "its argument is not a text argument of the function"
            (f.input.required - press.argument).isNotEmpty() -> "its function requires another argument"
            else -> return f
        }
        onIgnored("press ignored: $why")
        return null
    }

    /** What a press on [row] sends: exactly the row's id in [press]'s argument. Null for a row without an id, which is not pressable. */
    fun pressArguments(press: Press, row: Row): JSONObject? = row.id?.let { JSONObject().put(press.argument, it) }

    // ---- art.get ----

    /** At most this many pixels a side, and this many bytes a frame (256 x 256 x 4). */
    const val ART_SIDE_MAX = 256
    const val ART_BYTES_MAX = ART_SIDE_MAX * ART_SIDE_MAX * 4
    const val ART_FORMAT = "RGBA_8888"

    /** How a frame's bytes lie, from the reply's json (§4a). */
    data class ArtLayout(val width: Int, val height: Int, val stride: Int) {
        val bytes: Int get() = stride * height

        fun toJson(): String = JSONObject().put("width", width).put("height", height).put("stride", stride).put("format", ART_FORMAT).toString()
    }

    /**
     * One painted picture: rows packed (`width * 4` bytes each), each pixel R, G, B, A in that order with
     * the colour premultiplied by alpha. That is what `Bitmap.copyPixelsToBuffer` writes, and
     * `copyPixelsFromBuffer` reads, for an ordinary `ARGB_8888` bitmap.
     */
    class ArtPixels(val width: Int, val height: Int, val rgba: ByteArray)

    /** Why [art] may not go out, or null when it is fine. */
    fun problem(art: ArtPixels): String? = when {
        art.width !in 1..ART_SIDE_MAX || art.height !in 1..ART_SIDE_MAX -> "over $ART_SIDE_MAX x $ART_SIDE_MAX"
        art.rgba.size != art.width * art.height * 4 -> "its bytes are not width x height x 4"
        else -> null
    }

    /**
     * The reader's check of an art frame BEFORE it is mapped: [json] must describe an [ART_FORMAT]
     * picture within the cap, and the frame's own [frameBytes] must hold it and be within the cap too.
     * Null when it does not, with [onProblem] told why; the caller answers that as `failed`.
     */
    fun artLayout(json: String?, frameBytes: Int, onProblem: (String) -> Unit = {}): ArtLayout? {
        fun no(why: String): ArtLayout? { onProblem(why); return null }
        val o = runCatching { JSONObject(json ?: "") }.getOrNull() ?: return no("its description is not a JSON object")
        fun whole(key: String, max: Int): Int? =
            (o.opt(key) as? Number)?.toDouble()?.takeIf { it % 1.0 == 0.0 && it >= 1.0 && it <= max }?.toInt()
        if (o.opt("format") != ART_FORMAT) return no("format is not $ART_FORMAT")
        val width = whole("width", ART_SIDE_MAX) ?: return no("width is not 1 to $ART_SIDE_MAX")
        val height = whole("height", ART_SIDE_MAX) ?: return no("height is not 1 to $ART_SIDE_MAX")
        val stride = whole("stride", ART_BYTES_MAX)?.takeIf { it >= width * 4 } ?: return no("stride is not a row's bytes")
        if (stride.toLong() * height > ART_BYTES_MAX) return no("over $ART_BYTES_MAX bytes")
        if (frameBytes > ART_BYTES_MAX) return no("the frame is over $ART_BYTES_MAX bytes")
        if (frameBytes < stride * height) return no("the frame is shorter than its description")
        return ArtLayout(width, height, stride)
    }

    // ---- The catalogue entries and the provider's handlers ----

    private val ID_INPUT = Schema.Obj(mapOf(KEY_ID to Schema.Str(maxLength = ID_MAX)), setOf(KEY_ID))

    val LIST_SPEC = FunctionSpec(
        LIST, LIST_VERSION, "Cards",
        "The cards a control surface may show for this app. Not for a person's request.",
        Effect.READ,
        Schema.NOTHING,
        Schema.Obj(mapOf(KEY_CARDS to Schema.Str(description = "JSON array of {id, title, state}"), KEY_STATE to Schema.Str(description = "State key of the list itself"))),
    )

    val GET_SPEC = FunctionSpec(
        GET, GET_VERSION, "One card",
        "One card's content for a control surface. Not for a person's request.",
        Effect.READ,
        ID_INPUT,
        Schema.Obj(mapOf(KEY_CARD to Schema.Str(description = "JSON object: title, status, bands, sections, list, actions, press"))),
        reasons = listOf("not_found", "too_large"),
    )

    val ART_SPEC = FunctionSpec(
        ART, VERSION, "A card's picture",
        "One painted picture for a control surface, as a frame. Not for a person's request.",
        Effect.READ,
        ID_INPUT,
        Schema.Obj(mapOf("width" to Schema.Num(), "height" to Schema.Num(), "stride" to Schema.Num(), "format" to Schema.Str(enum = listOf(ART_FORMAT)))),
        frame = true,
        reasons = listOf("not_found"),
    )

    /** The provider's `cards.list`. */
    fun handleList(cards: List<Entry>, onDrop: (String) -> Unit = {}): Outcome = handleList(cards, null, onDrop)

    /**
     * The provider's `cards.list` with the list's own key [state] (§16a), also when [cards] is empty. The
     * provider sets that key in its store as its process starts, and touches it when a card is added or
     * removed or its id, title or state changes; never for a card's content.
     */
    fun handleList(cards: List<Entry>, state: String?, onDrop: (String) -> Unit = {}): Outcome = Outcome.Ok(
        JSONObject().put(KEY_CARDS, listToText(cards, onDrop))
            .also { o -> listState(state, onDrop)?.let { o.put(KEY_STATE, it) } }.toString(),
    )

    /** The provider's `cards.get`: [card] gives the card with that id, or null for one it does not have. */
    fun handleGet(arguments: JSONObject, card: (String) -> Card?, onDrop: (String) -> Unit = {}): Outcome {
        val id = id(arguments) ?: return BAD_ID
        val found = card(id) ?: return Outcome.Refused("There is no such card.", "not_found", false)
        val text = toText(found, onDrop) ?: return Outcome.Failed("The card is too large to send.", "too_large", false)
        return Outcome.Ok(JSONObject().put(KEY_CARD, text).toString())
    }

    /**
     * The provider's `art.get`: [pixels] gives the picture with that id, or null for one it does not
     * have; [share] puts its bytes in a read-only frame (on Android, `FourLinkArt.handle` passes it).
     */
    fun handleArt(arguments: JSONObject, pixels: (String) -> ArtPixels?, share: (ByteArray) -> Any): Outcome {
        val id = id(arguments) ?: return BAD_ID
        val art = pixels(id) ?: return Outcome.Refused("There is no such picture.", "not_found", false)
        problem(art)?.let { return Outcome.Failed("The picture could not be sent: $it.") }
        return Outcome.Ok(ArtLayout(art.width, art.height, art.width * 4).toJson(), share(art.rgba))
    }

    private val BAD_ID = Outcome.BadArguments("id must be text of at most $ID_MAX characters.")

    private fun id(arguments: JSONObject): String? = (arguments.opt(KEY_ID) as? String)?.takeIf(::isId)
}
