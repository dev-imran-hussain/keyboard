package com.mykeyboard.data.productivity

import com.mykeyboard.core.model.EmojiSkinTone
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnicodeEmojiSystemTest {

    @Test
    fun `unicode emoji database loads complete multi-category catalog with sequences`() {
        val all = EmojiCatalog.all
        assertTrue("Expected > 1800 base Unicode emojis, got ${all.size}", all.size > 1800)

        EmojiCategory.entries.forEach { category ->
            val items = EmojiCatalog.byCategory(category)
            assertTrue("Category ${category.label} should not be empty", items.isNotEmpty())
        }

        // Check flags, keycaps, ZWJ families, and variation selector emojis
        assertNotNull(EmojiCatalog.findByGlyph("🇮🇳"))
        assertNotNull(EmojiCatalog.findByGlyph("1️⃣"))
        assertNotNull(EmojiCatalog.findByGlyph("👨‍👩‍👧"))
        assertNotNull(EmojiCatalog.findByGlyph("🏳️‍🌈"))
        assertNotNull(EmojiCatalog.findByGlyph("👍🏽")) // skinned sequence resolves back to base
    }

    @Test
    fun `offline multi-language search matches English, Hindi, and Hinglish terms`() {
        val laugh = EmojiCatalog.search("laugh").map { it.glyph }
        assertTrue(laugh.containsAll(listOf("😂", "🤣", "😆")))

        val love = EmojiCatalog.search("LOVE").map { it.glyph }
        assertTrue(love.containsAll(listOf("❤️", "💕", "😍", "🥰")))

        val sad = EmojiCatalog.search("sad").map { it.glyph }
        assertTrue(sad.containsAll(listOf("😢", "😭", "🥺")))

        val dog = EmojiCatalog.search("dog").map { it.glyph }
        assertTrue(dog.containsAll(listOf("🐶", "🐕", "🦮")))

        val khushi = EmojiCatalog.search("khushi").map { it.glyph }
        assertTrue(khushi.containsAll(listOf("😊", "😁", "😄")))

        val dil = EmojiCatalog.search("dil").map { it.glyph }
        assertTrue(dil.containsAll(listOf("❤️", "💕", "💖")))

        val hindi = EmojiCatalog.search("दिल")
        assertTrue(hindi.isNotEmpty())

        val noMatch = EmojiCatalog.search("zzzzzznonexistentemoji")
        assertTrue(noMatch.isEmpty())
    }

    @Test
    fun `skin tone application respects compatibility and mixed skin tone variations exist`() {
        val thumbsUp = EmojiCatalog.findByGlyph("👍")!!
        assertTrue(thumbsUp.supportsSkinTone)
        assertEquals("👍", thumbsUp.resolveForSkinTone(EmojiSkinTone.DEFAULT))
        assertEquals("👍🏻", thumbsUp.resolveForSkinTone(EmojiSkinTone.LIGHT))
        assertEquals("👍🏾", thumbsUp.resolveForSkinTone(EmojiSkinTone.MEDIUM_DARK))
        assertEquals(6, thumbsUp.allPopupVariations().size)

        // Unsupported emojis remain unchanged
        val heart = EmojiCatalog.findByGlyph("❤️")!!
        assertFalse(heart.supportsSkinTone)
        assertEquals("❤️", heart.resolveForSkinTone(EmojiSkinTone.DARK))

        // Handshake includes valid Unicode mixed skin-tone sequences
        val handshake = EmojiCatalog.findByGlyph("🤝")!!
        assertTrue(handshake.supportsSkinTone)
        assertTrue(handshake.extraVariations.contains("🫱🏻‍🫲🏼"))
    }

    @Test
    fun `recent and frequent emoji collections stay logically separate and deduplicated`() = runTest {
        val repo = InMemoryEmojiUsageRepository()
        repo.recordUsage("😂")
        repo.recordUsage("😂")
        repo.recordUsage("😂")
        repo.recordUsage("🔥")

        val recent = repo.observeRecentEmojis().first()
        val frequent = repo.observeFrequentEmojis().first()

        // No duplicates
        assertEquals(2, recent.size)
        assertEquals(2, frequent.size)
        // Most recent is 🔥, most frequent is 😂
        assertEquals("🔥", recent.first())
        assertEquals("😂", frequent.first())

        repo.clearHistory()
        assertTrue(repo.observeRecentEmojis().first().isEmpty())
        assertTrue(repo.observeFrequentEmojis().first().isEmpty())
    }
}
