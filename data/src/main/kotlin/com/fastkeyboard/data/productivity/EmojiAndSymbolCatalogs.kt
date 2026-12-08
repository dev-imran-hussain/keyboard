package com.fastkeyboard.data.productivity

enum class EmojiCategory(val label: String) {
    SMILEYS("Smileys"),
    PEOPLE("People"),
    HEARTS("Hearts"),
    NATURE("Nature"),
    FOOD("Food"),
    OBJECTS("Objects & Symbols")
}

data class EmojiEntry(
    val glyph: String,
    val keywords: String,
    val category: EmojiCategory
)

object EmojiCatalog {
    val all: List<EmojiEntry> = listOf(
        // Smileys
        EmojiEntry("😀", "grinning happy smile", EmojiCategory.SMILEYS),
        EmojiEntry("😃", "smiley happy open smile", EmojiCategory.SMILEYS),
        EmojiEntry("😄", "laugh happy eyes smile", EmojiCategory.SMILEYS),
        EmojiEntry("😁", "beam grin teeth", EmojiCategory.SMILEYS),
        EmojiEntry("😆", "haha lol laugh", EmojiCategory.SMILEYS),
        EmojiEntry("😅", "sweat nervous relief", EmojiCategory.SMILEYS),
        EmojiEntry("🤣", "rofl rolling laugh", EmojiCategory.SMILEYS),
        EmojiEntry("😂", "joy tears laugh lol", EmojiCategory.SMILEYS),
        EmojiEntry("🙂", "slightly smiling", EmojiCategory.SMILEYS),
        EmojiEntry("😉", "wink flirt", EmojiCategory.SMILEYS),
        EmojiEntry("😊", "blush happy warm", EmojiCategory.SMILEYS),
        EmojiEntry("😇", "angel halo innocent", EmojiCategory.SMILEYS),
        EmojiEntry("🥰", "love hearts cute", EmojiCategory.SMILEYS),
        EmojiEntry("😍", "heart eyes love crush", EmojiCategory.SMILEYS),
        EmojiEntry("🤩", "star struck wow", EmojiCategory.SMILEYS),
        EmojiEntry("😘", "kiss blow love", EmojiCategory.SMILEYS),
        EmojiEntry("😋", "yum delicious food", EmojiCategory.SMILEYS),
        EmojiEntry("😜", "tongue wink crazy", EmojiCategory.SMILEYS),
        EmojiEntry("🤪", "zany goofy", EmojiCategory.SMILEYS),
        EmojiEntry("🤗", "hug warm", EmojiCategory.SMILEYS),
        EmojiEntry("🤭", "giggle oops", EmojiCategory.SMILEYS),
        EmojiEntry("🤫", "shh quiet secret", EmojiCategory.SMILEYS),
        EmojiEntry("🤔", "think hmm question", EmojiCategory.SMILEYS),
        EmojiEntry("🤐", "zipper mouth quiet", EmojiCategory.SMILEYS),
        EmojiEntry("😐", "neutral straight face", EmojiCategory.SMILEYS),
        EmojiEntry("🙄", "eyeroll whatever", EmojiCategory.SMILEYS),
        EmojiEntry("😬", "grimace awkward", EmojiCategory.SMILEYS),
        EmojiEntry("😌", "relieved calm peace", EmojiCategory.SMILEYS),
        EmojiEntry("😔", "pensive sad", EmojiCategory.SMILEYS),
        EmojiEntry("😴", "sleep tired zzz", EmojiCategory.SMILEYS),
        EmojiEntry("🥳", "party celebrate birthday", EmojiCategory.SMILEYS),
        EmojiEntry("😎", "cool sunglasses swag", EmojiCategory.SMILEYS),
        EmojiEntry("🤓", "nerd glasses geek", EmojiCategory.SMILEYS),
        EmojiEntry("🧐", "monocle inspect", EmojiCategory.SMILEYS),
        EmojiEntry("😕", "confused unsure", EmojiCategory.SMILEYS),
        EmojiEntry("😟", "worried concerned", EmojiCategory.SMILEYS),
        EmojiEntry("😢", "cry sad tear", EmojiCategory.SMILEYS),
        EmojiEntry("😭", "sob cry loud", EmojiCategory.SMILEYS),
        EmojiEntry("😤", "triumph steam angry", EmojiCategory.SMILEYS),
        EmojiEntry("😡", "angry rage mad", EmojiCategory.SMILEYS),
        EmojiEntry("🤯", "mind blown shocked", EmojiCategory.SMILEYS),
        EmojiEntry("😱", "scream scared omg", EmojiCategory.SMILEYS),
        EmojiEntry("🥺", "pleading puppy eyes", EmojiCategory.SMILEYS),
        // People & Gestures
        EmojiEntry("👍", "thumbs up ok yes like", EmojiCategory.PEOPLE),
        EmojiEntry("👎", "thumbs down no dislike", EmojiCategory.PEOPLE),
        EmojiEntry("👌", "ok perfect nice", EmojiCategory.PEOPLE),
        EmojiEntry("✌️", "peace victory two", EmojiCategory.PEOPLE),
        EmojiEntry("🤞", "fingers crossed luck", EmojiCategory.PEOPLE),
        EmojiEntry("🤝", "handshake deal agree", EmojiCategory.PEOPLE),
        EmojiEntry("🙏", "namaste pray please thanks dhanyawad", EmojiCategory.PEOPLE),
        EmojiEntry("👏", "clap applause congrats", EmojiCategory.PEOPLE),
        EmojiEntry("🙌", "celebrate praise hands", EmojiCategory.PEOPLE),
        EmojiEntry("👋", "wave hello hi bye", EmojiCategory.PEOPLE),
        EmojiEntry("💪", "muscle strong gym power", EmojiCategory.PEOPLE),
        EmojiEntry("🫶", "heart hands love", EmojiCategory.PEOPLE),
        EmojiEntry("👀", "eyes look see", EmojiCategory.PEOPLE),
        EmojiEntry("🧠", "brain smart mind", EmojiCategory.PEOPLE),
        // Hearts & Celebration
        EmojiEntry("❤️", "red heart love pyar", EmojiCategory.HEARTS),
        EmojiEntry("🧡", "orange heart", EmojiCategory.HEARTS),
        EmojiEntry("💛", "yellow heart", EmojiCategory.HEARTS),
        EmojiEntry("💚", "green heart", EmojiCategory.HEARTS),
        EmojiEntry("💙", "blue heart", EmojiCategory.HEARTS),
        EmojiEntry("💜", "purple heart", EmojiCategory.HEARTS),
        EmojiEntry("🖤", "black heart", EmojiCategory.HEARTS),
        EmojiEntry("🤍", "white heart", EmojiCategory.HEARTS),
        EmojiEntry("💔", "broken heart sad", EmojiCategory.HEARTS),
        EmojiEntry("💖", "sparkling heart", EmojiCategory.HEARTS),
        EmojiEntry("💯", "100 percent perfect score", EmojiCategory.HEARTS),
        EmojiEntry("🔥", "fire lit hot", EmojiCategory.HEARTS),
        EmojiEntry("✨", "sparkles magic stars", EmojiCategory.HEARTS),
        EmojiEntry("🎉", "party popper congrats celebration", EmojiCategory.HEARTS),
        EmojiEntry("🎊", "confetti ball party", EmojiCategory.HEARTS),
        EmojiEntry("🏆", "trophy winner award", EmojiCategory.HEARTS),
        // Nature & Weather
        EmojiEntry("🌞", "sun morning morning subah", EmojiCategory.NATURE),
        EmojiEntry("🌙", "moon night raat", EmojiCategory.NATURE),
        EmojiEntry("⭐", "star favorite", EmojiCategory.NATURE),
        EmojiEntry("🌈", "rainbow", EmojiCategory.NATURE),
        EmojiEntry("☁️", "cloud weather", EmojiCategory.NATURE),
        EmojiEntry("🌧️", "rain weather barish", EmojiCategory.NATURE),
        EmojiEntry("🌸", "flower blossom sakura", EmojiCategory.NATURE),
        EmojiEntry("🌹", "rose flower love", EmojiCategory.NATURE),
        EmojiEntry("🌻", "sunflower", EmojiCategory.NATURE),
        EmojiEntry("🌿", "leaf herb nature", EmojiCategory.NATURE),
        EmojiEntry("🐶", "dog puppy", EmojiCategory.NATURE),
        EmojiEntry("🐱", "cat kitty", EmojiCategory.NATURE),
        // Food & Drink
        EmojiEntry("☕", "coffee chai tea", EmojiCategory.FOOD),
        EmojiEntry("🍵", "tea cup green chai", EmojiCategory.FOOD),
        EmojiEntry("🍕", "pizza food", EmojiCategory.FOOD),
        EmojiEntry("🍔", "burger food", EmojiCategory.FOOD),
        EmojiEntry("🍟", "fries snack", EmojiCategory.FOOD),
        EmojiEntry("🍛", "curry rice food khana", EmojiCategory.FOOD),
        EmojiEntry("🥟", "dumpling momo", EmojiCategory.FOOD),
        EmojiEntry("🍰", "cake dessert birthday", EmojiCategory.FOOD),
        EmojiEntry("🍫", "chocolate sweet", EmojiCategory.FOOD),
        EmojiEntry("🍎", "apple fruit", EmojiCategory.FOOD),
        EmojiEntry("🥭", "mango aam fruit", EmojiCategory.FOOD),
        // Objects & Symbols
        EmojiEntry("🇮🇳", "india bharat flag", EmojiCategory.OBJECTS),
        EmojiEntry("📱", "phone mobile smartphone", EmojiCategory.OBJECTS),
        EmojiEntry("💻", "laptop computer work", EmojiCategory.OBJECTS),
        EmojiEntry("⌨️", "keyboard typing", EmojiCategory.OBJECTS),
        EmojiEntry("📷", "camera photo", EmojiCategory.OBJECTS),
        EmojiEntry("🎵", "music song note", EmojiCategory.OBJECTS),
        EmojiEntry("🚀", "rocket launch fast", EmojiCategory.OBJECTS),
        EmojiEntry("✈️", "airplane travel flight", EmojiCategory.OBJECTS),
        EmojiEntry("🚗", "car drive", EmojiCategory.OBJECTS),
        EmojiEntry("🏠", "home house ghar", EmojiCategory.OBJECTS),
        EmojiEntry("📅", "calendar date", EmojiCategory.OBJECTS),
        EmojiEntry("⏰", "clock alarm time", EmojiCategory.OBJECTS),
        EmojiEntry("✅", "check done yes", EmojiCategory.OBJECTS),
        EmojiEntry("❌", "cross cancel no", EmojiCategory.OBJECTS),
        EmojiEntry("⚠️", "warning alert", EmojiCategory.OBJECTS),
        EmojiEntry("💡", "bulb idea tip", EmojiCategory.OBJECTS),
        EmojiEntry("🔒", "lock secure privacy", EmojiCategory.OBJECTS)
    )

    fun search(query: String, limit: Int = 48): List<EmojiEntry> {
        val clean = query.trim().lowercase()
        if (clean.isEmpty()) return all.take(limit)
        return all.filter { entry ->
            entry.keywords.contains(clean) || entry.category.label.lowercase().contains(clean)
        }.take(limit)
    }

    fun byCategory(category: EmojiCategory): List<EmojiEntry> =
        all.filter { it.category == category }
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
