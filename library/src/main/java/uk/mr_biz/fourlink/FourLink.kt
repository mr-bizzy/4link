// SPDX-License-Identifier: Apache-2.0
package uk.mr_biz.fourlink

/**
 * The 4Link wire vocabulary: docs/4LINK-SPEC.md §4, §6, §11. Frozen once
 * shipped; adding a key is fine, changing one is a new major version.
 */
object FourLink {
    /**
     * The protocol version a catalogue carries, and the major a caller must know. Additive: majors match.
     * 1.1: State v2 (press reserve, refusal counts, values in pings, birth and ended).
     * 1.2: cards and art (§16).
     * 1.3: a state key for the list of cards (§16a).
     * 1.4: a card's rows can be pressed (§16b).
     */
    const val VERSION = "1.4"
    const val MAJOR = 1

    /** Every member's provider authority is its package name plus this. */
    const val AUTHORITY_SUFFIX = ".4link"
    fun authorityOf(packageName: String): String = packageName + AUTHORITY_SUFFIX

    const val METHOD_HELLO = "hello"
    const val METHOD_CATALOGUE = "catalogue"
    const val METHOD_INVOKE = "invoke"

    /** Bundle keys. */
    const val KEY_APP = "app"
    const val KEY_VERSION = "4link"
    const val KEY_CALLER = "caller"
    const val KEY_JSON = "json"
    /** §4a — an invoke reply's one frame, a read-only `SharedMemory`, described by its [KEY_JSON]. */
    const val KEY_FRAME = "frame"
    const val KEY_OK = "ok"
    const val KEY_ERROR = "error"
    const val KEY_MESSAGE = "message"
    /** Optional, on a `bad_arguments` answer only (§11a): a JSON [Suggestion]. */
    const val KEY_SUGGESTION = "suggestion"
    /** §11b — a provider's stable token beside a `refused` or `failed` sentence. */
    const val KEY_REASON = "reason"

    /** §11b — `fixable`: true when the user can fix the refusal in settings, false when not. */
    const val KEY_FIXABLE = "fixable"

    /**
     * §11b — what a reason token may be: a core token (`not_found`), or a provider's own, PREFIXED
     * with the provider (`4zones.grant_off`). Lower case, letters, digits and `_`, at most 64.
     */
    private val REASON = Regex("(?:[a-z0-9][a-z0-9_]{0,23}\\.)?[a-z][a-z0-9_]{0,39}")

    /** §11b — the shared core vocabulary. An unprefixed token MUST be one of these. */
    val CORE_REASONS: Set<String> = setOf(
        "not_set_up", "permission_off", "not_found", "busy", "unavailable", "rate_limited", "too_large", "user_declined",
        // §4c names it unprefixed, so it is shared like the core tokens; without it here, a provider's refusal would lose it.
        REASON_NOT_FOR_MODEL,
    )

    /** Well formed: what a READER accepts, so a core token added later still reads. */
    fun isReason(token: String): Boolean = REASON.matches(token)

    /** What a PROVIDER may send: well formed, and either core or prefixed (§11b's MUST). */
    fun mayDeclareReason(token: String): Boolean = isReason(token) && ('.' in token || token in CORE_REASONS)
    /** §4c — on an invoke: who chose the call, [ORIGIN_USER] or [ORIGIN_MODEL]. */
    const val EXTRA_ORIGIN = "origin"
    const val ORIGIN_USER = "user"
    const val ORIGIN_MODEL = "model"
    /** §4c — the reason a provider gives when it refuses something to a model (not fixable). */
    const val REASON_NOT_FOR_MODEL = "not_for_model"

    /** On an invoke: the function's major version the caller read from the catalogue. */
    const val KEY_FUNCTION_VERSION = "version"

    /** The pairing request (§6): an explicit intent to the provider app. */
    const val ACTION_PAIR = "uk.mr_biz.4link.action.PAIR"
    /** String array extra: function ids, or the effect names "read" / "create" / "change" / "delete". */
    const val EXTRA_FUNCTIONS = "uk.mr_biz.4link.extra.FUNCTIONS"

    /**
     * 4Dictate's release digest (§5a), the one 4Zones pins for its B75 door.
     * The family is a LIST of per-app release keys: the `fourlink_family_digests`
     * resource (the release certificates only in src/main; plus the debug
     * certificate in src/debug). These constants exist for tests and for
     * naming a key in code.
     */
    const val FAMILY_RELEASE_DIGEST = "7ffc5b0df6b4ffb420d8965db8e041fa4398b534608142d110885b9e67cfd8d9"

    /** 4Tasks' own release digest (owner's decision 2026-10-03: one key per app). */
    const val FOURTASKS_RELEASE_DIGEST = "92c51b99e38eb2f498375cd912cea900203ce6a19069d33ce8384203a1c2ad06"

    /** 4Home's own release digest (owner, 2026-10-06: Home Assistant by voice, its own key). */
    const val FOURHOME_RELEASE_DIGEST = "d511f22254f19fbb0a1c7d71576a0b8242e2796ee6f9c05adb5ad549c6198a8e"

    /** 4Screenshots' own release digest (owner, 2026-10-09: the family's first caller-only app). */
    const val FOURSCREENSHOTS_RELEASE_DIGEST = "6599bca48b5a7628663bf118d9d5990f78f36100e6266c213fc1991e7770e60f"

    /** 4PDFs' own release digest (owner, 2026-10-14). */
    const val FOURPDFS_RELEASE_DIGEST = "52bf661f8b14e2fbf716bb6a432645ca88ce8e2b8ad46360fbacb689c8ed49cc"

    /** 4StreamDeck's own release digest (owner, 2026-11-06). */
    const val FOURSTREAMDECK_RELEASE_DIGEST = "5c1c3f9c55247b189adf337b6509a3774488068ccf323cdeea91c680261f7e63"

    /**
     * 4Keys' own release digest (owner, 2026-11-16). **4StreamDeck renamed**: STREAM DECK is
     * Corsair's mark and the old name contained the whole of it, so the app has a new name, a new
     * package (`uk.mr_biz.fourkeys`) and a new key. Play's app signing key was CHANGED to this one,
     * which is what makes the digest knowable in advance — the October lesson from 4Screenshots.
     */
    const val FOURKEYS_RELEASE_DIGEST = "3dab05fabf4fe864abae0bffa03589716eaedbd80701d1264cd802eea387947a"

    /**
     * 4Usage's own release digest (owner, 2026-12-23). Package `uk.mr_biz.fourusage`; Play's app
     * signing key is this one, so it is the digest a device sees.
     */
    const val FOURUSAGE_RELEASE_DIGEST = "813c18e22bb8166e32499cb0bc5b41ea38100a5a6aa27710449b42b7f31a303c"

    /**
     * 4Zones' own release digest (owner, 2026-10-20: the family's first app; CN=4Zones,
     * O=mr-biz apps, C=GB). From the 4Zones PM's records (10 Oct 2026): its upload key and
     * Play app signing certificate are the same value.
     */
    const val FOURZONES_RELEASE_DIGEST = "98d58b42c8f6a02c26eb34e6c42981cc2b92ea67d4680b26e884593ab471f19d"

    /** A paired caller's calls a minute across `catalogue` and `invoke` (§6). */
    const val RATE_LIMIT_PER_MINUTE = 30
    /** A family caller's (owner, 2026-11-07): a slider or dial sweep is about 9 calls in 2 s (§15f). */
    const val RATE_LIMIT_FAMILY_PER_MINUTE = 120

    /**
     * State v2 §8: of a family caller's 120, this many are kept for calls declared `origin: user`;
     * background (catalogue, links.list, any invoke the app made on its own) stops at 100. Owner,
     * 2026-11-22: 20, "happy for now". `state.get` has its own limit and is in neither.
     */
    const val RESERVED_FOR_USER_PER_MINUTE = 20

    /** State v2 §9: a family caller reads its own refusal counts from a provider. Built in; no app declares it. */
    const val REFUSALS = "link.refusals"
    const val AUDIT_LIMIT = 500

    const val TITLE_MAX = 60
    const val DESCRIPTION_MAX = 300
    /** A property's own description inside a schema, if it has one. */
    const val PROPERTY_DESCRIPTION_MAX = 120
}

/** What the provider knows about who is calling (§4 `hello`). */
enum class Standing(val wire: String) {
    FAMILY("family"), PAIRED("paired"), UNKNOWN("unknown");

    companion object {
        fun fromWire(s: String?): Standing = entries.firstOrNull { it.wire == s } ?: UNKNOWN
    }
}

/** Whether a function reads, changes or deletes anything (§3). */
enum class Effect(val wire: String) {
    READ("read"), CREATE("create"), CHANGE("change"), DELETE("delete");

    /**
     * Needs the user's confirmation before a model-chosen call (P3). The library default is "yes" for everything but READ,
     * CREATE included; a calling app may let the user switch confirmation off for CREATE and/or CHANGE (never DELETE) and then
     * must tell the user what was done.
     */
    val needsConfirmation: Boolean get() = this != READ

    companion object {
        fun fromWire(s: String?): Effect? = entries.firstOrNull { it.wire == s }

        /**
         * Forward-compatible reading of a catalogue's effect: a word this version does not know is CHANGE, so a caller built before an
         * effect existed still asks before running it. A missing or empty value is not a function (null).
         */
        fun fromWireOrChange(s: String?): Effect? = if (s.isNullOrBlank()) null else fromWire(s) ?: CHANGE
    }
}

/** The error codes of §11, as they travel. */
enum class ErrorCode(val wire: String) {
    UNKNOWN_FUNCTION("unknown_function"),
    BAD_ARGUMENTS("bad_arguments"),
    NOT_PAIRED("not_paired"),
    NOT_GRANTED("not_granted"),
    RATE_LIMITED("rate_limited"),
    REFUSED("refused"),
    FAILED("failed");

    companion object {
        fun fromWire(s: String?): ErrorCode? = entries.firstOrNull { it.wire == s }
    }
}
