package com.mykeyboard.data.productivity

import android.content.Context
import com.mykeyboard.core.model.EmojiSkinTone
import java.io.File
import java.io.InputStream

enum class EmojiCategory(val label: String) {
    SMILEYS("Smileys & Emotion"),
    PEOPLE("People & Body"),
    ANIMALS("Animals & Nature"),
    FOOD("Food & Drink"),
    TRAVEL("Travel & Places"),
    ACTIVITIES("Activities"),
    OBJECTS("Objects"),
    SYMBOLS("Symbols"),
    FLAGS("Flags")
}

data class EmojiEntry(
    val glyph: String,
    val keywords: String,
    val category: EmojiCategory,
    val codePoints: String = "",
    val name: String = "",
    val subcategory: String = "",
    val unicodeVersion: String = "E16.0",
    val skinToneVariants: List<String> = emptyList(),
    val extraVariations: List<String> = emptyList()
) {
    val supportsSkinTone: Boolean
        get() = skinToneVariants.size == 5

    val hasAnyVariations: Boolean
        get() = skinToneVariants.isNotEmpty() || extraVariations.isNotEmpty()

    fun resolveForSkinTone(tone: EmojiSkinTone): String {
        if (tone == EmojiSkinTone.DEFAULT || !supportsSkinTone) return glyph
        val idx = tone.ordinal - 1
        return skinToneVariants.getOrNull(idx) ?: glyph
    }

    fun allPopupVariations(): List<String> {
        if (!hasAnyVariations) return emptyList()
        val seen = LinkedHashSet<String>(1 + skinToneVariants.size + extraVariations.size)
        seen.add(glyph)
        seen.addAll(skinToneVariants)
        seen.addAll(extraVariations)
        return seen.toList()
    }
}

/**
 * Offline Unicode 16.0 Emoji Catalog backed by bundled `unicode_emoji_db.json`.
 * Uses an in-memory inverted token index for instant multi-language search
 * across English, Hindi (Devanagari), and Hinglish keywords without main-thread I/O.
 */
object EmojiCatalog {
    private const val ASSET_NAME = "unicode_emoji_db.json"

    private class CatalogSnapshot(
        val entries: List<EmojiEntry>,
        val byCategory: Map<EmojiCategory, List<EmojiEntry>>,
        val byGlyph: Map<String, EmojiEntry>,
        val invertedIndex: Map<String, IntArray>,
        val vocabulary: List<String>
    )

    @Volatile
    private var snapshot: CatalogSnapshot? = null
    private val loadLock = Any()

    // Prioritizes canonical expressive emojis when multiple entries share a query token
    private val canonicalBoost: Map<String, Int> = mapOf(
        "😂" to 120, "🤣" to 115, "😆" to 110, "😊" to 108, "😁" to 105, "😄" to 102,
        "❤️" to 120, "💕" to 115, "😍" to 112, "🥰" to 110, "💖" to 106, "😘" to 102,
        "😢" to 120, "😭" to 115, "🥺" to 110, "😔" to 105,
        "🐶" to 120, "🐕" to 115, "🦮" to 110,
        "👍" to 115, "🙏" to 115, "🔥" to 115, "✨" to 110, "🎉" to 110, "🇮🇳" to 110
    )

    val all: List<EmojiEntry>
        get() = ensureLoadedInternal().entries

    fun isLoaded(): Boolean = snapshot != null

    fun ensureLoaded(context: Context?): List<EmojiEntry> {
        snapshot?.let { return it.entries }
        synchronized(loadLock) {
            snapshot?.let { return it.entries }
            val parsed = loadEntries(context)
            val built = buildSnapshot(parsed)
            snapshot = built
            return built.entries
        }
    }

    fun byCategory(category: EmojiCategory): List<EmojiEntry> {
        return ensureLoadedInternal().byCategory[category].orEmpty()
    }

    fun findByGlyph(glyph: String): EmojiEntry? {
        if (glyph.isEmpty()) return null
        return ensureLoadedInternal().byGlyph[glyph]
    }

    fun search(query: String, limit: Int = 72): List<EmojiEntry> {
        val snap = ensureLoadedInternal()
        val clean = query.trim().lowercase()
        if (clean.isEmpty()) return snap.entries.take(limit)

        val queryTokens = clean.split(TOKEN_SPLIT_REGEX).filter { it.isNotEmpty() }
        if (queryTokens.isEmpty()) return snap.entries.take(limit)

        val scores = HashMap<Int, Int>(128)
        var commonCandidates: MutableSet<Int>? = null

        for (qTok in queryTokens) {
            val matchedForToken = HashMap<Int, Int>(64)

            // 1. Exact token hit via O(1) hash lookup
            snap.invertedIndex[qTok]?.let { exactIds ->
                for (id in exactIds) {
                    matchedForToken[id] = (matchedForToken[id] ?: 0) + 100
                }
            }

            // 2. Prefix token hits across unique vocabulary
            if (qTok.length >= 2) {
                for (vocabTok in snap.vocabulary) {
                    if (vocabTok != qTok && vocabTok.startsWith(qTok)) {
                        snap.invertedIndex[vocabTok]?.let { prefixIds ->
                            for (id in prefixIds) {
                                val cur = matchedForToken[id] ?: 0
                                if (cur < 55) matchedForToken[id] = 55
                            }
                        }
                    }
                }
            }

            // 3. Substring fallback only when prefix/exact yields very few hits
            if (matchedForToken.size < 8 && qTok.length >= 3) {
                for (vocabTok in snap.vocabulary) {
                    if (vocabTok.length > qTok.length && !vocabTok.startsWith(qTok) && vocabTok.contains(qTok)) {
                        snap.invertedIndex[vocabTok]?.let { subIds ->
                            for (id in subIds) {
                                if (id !in matchedForToken) matchedForToken[id] = 25
                            }
                        }
                    }
                }
            }

            if (commonCandidates == null) {
                commonCandidates = matchedForToken.keys.toMutableSet()
            } else {
                commonCandidates.retainAll(matchedForToken.keys)
            }
            for ((id, pts) in matchedForToken) {
                scores[id] = (scores[id] ?: 0) + pts
            }
        }

        val finalIds = commonCandidates?.takeIf { it.isNotEmpty() } ?: scores.keys
        if (finalIds.isEmpty()) {
            // Category label fallback
            return snap.entries.filter { it.category.label.lowercase().contains(clean) }.take(limit)
        }

        return finalIds
            .map { id ->
                val entry = snap.entries[id]
                var score = scores[id] ?: 0
                val lowerName = entry.name.lowercase()
                if (lowerName == clean) score += 160
                else if (lowerName.startsWith(clean)) score += 90
                else if (lowerName.contains(clean)) score += 50
                if (entry.category == EmojiCategory.SMILEYS || entry.category == EmojiCategory.SYMBOLS) {
                    score += 12
                }
                score += canonicalBoost[entry.glyph] ?: 0
                id to score
            }
            .sortedWith(compareByDescending<Pair<Int, Int>> { it.second }.thenBy { it.first })
            .take(limit)
            .map { snap.entries[it.first] }
    }

    private fun ensureLoadedInternal(): CatalogSnapshot {
        snapshot?.let { return it }
        ensureLoaded(context = null)
        return snapshot!!
    }

    private fun loadEntries(context: Context?): List<EmojiEntry> {
        val stream = openDatabaseStream(context)
        if (stream != null) {
            val parsed = runCatching {
                stream.use { UnicodeEmojiJsonParser.parse(it) }
            }.getOrNull()
            if (!parsed.isNullOrEmpty()) return parsed
        }
        return FALLBACK_MINIMAL
    }

    private fun openDatabaseStream(context: Context?): InputStream? {
        if (context != null) {
            runCatching { return context.applicationContext.assets.open(ASSET_NAME) }
        }
        EmojiCatalog::class.java.classLoader?.getResourceAsStream(ASSET_NAME)?.let { return it }
        Thread.currentThread().contextClassLoader?.getResourceAsStream(ASSET_NAME)?.let { return it }
        val localPaths = listOf(
            "src/main/assets/$ASSET_NAME",
            "data/src/main/assets/$ASSET_NAME"
        )
        for (path in localPaths) {
            val f = File(path)
            if (f.exists() && f.isFile) {
                return f.inputStream()
            }
        }
        return null
    }

    private fun buildSnapshot(entries: List<EmojiEntry>): CatalogSnapshot {
        val byCategory = entries.groupBy { it.category }
        val byGlyph = HashMap<String, EmojiEntry>(entries.size * 3)
        val invertedLists = HashMap<String, MutableList<Int>>(4096)

        entries.forEachIndexed { idx, entry ->
            byGlyph[entry.glyph] = entry
            for (v in entry.skinToneVariants) {
                byGlyph[v] = entry
            }
            for (ev in entry.extraVariations) {
                byGlyph.putIfAbsent(ev, entry)
            }

            val tokenSource = "${entry.name.lowercase()} ${entry.keywords.lowercase()}"
            val seenTokens = HashSet<String>(16)
            for (tok in tokenSource.split(TOKEN_SPLIT_REGEX)) {
                if (tok.isNotEmpty() && seenTokens.add(tok)) {
                    invertedLists.getOrPut(tok) { ArrayList(4) }.add(idx)
                }
            }
        }

        val invertedIndex = HashMap<String, IntArray>(invertedLists.size)
        for ((tok, list) in invertedLists) {
            invertedIndex[tok] = list.toIntArray()
        }
        val vocab = invertedIndex.keys.sorted()
        return CatalogSnapshot(
            entries = entries,
            byCategory = byCategory,
            byGlyph = byGlyph,
            invertedIndex = invertedIndex,
            vocabulary = vocab
        )
    }

    private val TOKEN_SPLIT_REGEX = Regex("[\\s,;|/()\"']+")

    // Minimal safety fallback only if asset stream is somehow unreachable
    private val FALLBACK_MINIMAL = listOf(
        EmojiEntry("😀", "grinning face smile happy khush", EmojiCategory.SMILEYS, "1F600", "grinning face"),
        EmojiEntry("😂", "face with tears of joy laugh lol haha", EmojiCategory.SMILEYS, "1F602", "face with tears of joy"),
        EmojiEntry("❤️", "red heart love dil pyar", EmojiCategory.SYMBOLS, "2764 FE0F", "red heart"),
        EmojiEntry("👍", "thumbs up ok yes like", EmojiCategory.PEOPLE, "1F44D", "thumbs up",
            skinToneVariants = listOf("👍🏻", "👍🏼", "👍🏽", "👍🏾", "👍🏿")),
        EmojiEntry("🙏", "folded hands namaste pray thanks", EmojiCategory.PEOPLE, "1F64F", "folded hands",
            skinToneVariants = listOf("🙏🏻", "🙏🏼", "🙏🏽", "🙏🏾", "🙏🏿"))
    )
}

enum class SymbolGroup(val label: String) {
    KAOMOJI("Kaomoji"),
    MATH("Math"),
    CURRENCY("Currency"),
    SPECIAL("Arrows & Special")
}

object KaomojiAndSymbolsCatalog {
    val itemsByGroup: Map<SymbolGroup, List<String>> = mapOf(
        SymbolGroup.KAOMOJI to listOf(
            "(^_^)", "(^‿^)", "(✿◠‿◠)", "(づ｡◕‿‿◕｡)づ", "¯\\_(ツ)_/¯",
            "(╯°□°)╯︵ ┻━┻", "┬─┬ノ( º _ ºノ)", "(ಥ﹏ಥ)", "(ง •̀_•́)ง",
            "(¬‿¬)", "(☞ﾟヮﾟ)☞", "☜(ﾟヮﾟ☜)", "(•_•)", "(>_<)",
            "(*^▽^*)", "(｡♥‿♥｡)", "(づ￣ ³￣)づ", "ʕ•ᴥ•ʔ"
        ),
        SymbolGroup.MATH to listOf(
            "+", "-", "×", "÷", "=", "≠", "≈", "≡", "<", ">", "≤", "≥",
            "±", "√", "∞", "∑", "∏", "∫", "∂", "∆", "π", "θ", "°", "′", "″", "‰", "∈", "∉"
        ),
        SymbolGroup.CURRENCY to listOf(
            "₹", "$", "€", "£", "¥", "₩", "₽", "฿", "₿", "¢", "₱", "₫", "₪", "₴", "₦", "CHF"
        ),
        SymbolGroup.SPECIAL to listOf(
            "←", "→", "↑", "↓", "↔", "↕", "⇐", "⇒", "↵", "•", "◦", "▪",
            "—", "–", "…", "§", "¶", "†", "‡", "©", "®", "™", "✓", "★", "☆", "।", "॥"
        )
    )
}
