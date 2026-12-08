package com.fastkeyboard.intelligence

/**
 * Compact, frequency-ranked offline vocabularies and bigram transition tables
 * for English, Hindi (Devanagari), and Hinglish. Zero network dependency.
 */
internal object PredictionLexicons {

    // Descending frequency order (earlier index = higher frequency)
    val englishWords: List<String> = listOf(
        "the", "i", "to", "and", "a", "of", "in", "is", "you", "it",
        "that", "for", "on", "with", "have", "are", "be", "this", "not", "at",
        "we", "can", "will", "my", "your", "from", "all", "as", "but", "or",
        "what", "so", "if", "me", "do", "how", "yes", "no", "ok", "okay",
        "good", "hello", "hi", "hey", "thanks", "thank", "please", "sorry", "great", "nice",
        "morning", "night", "evening", "afternoon", "today", "tomorrow", "yesterday", "now", "soon", "later",
        "here", "there", "where", "when", "why", "who", "which", "they", "them", "their",
        "he", "she", "his", "her", "was", "were", "been", "has", "had", "did",
        "does", "doing", "done", "go", "going", "gone", "went", "come", "coming", "came",
        "get", "getting", "got", "make", "making", "made", "know", "knowing", "knew", "think",
        "see", "seeing", "saw", "want", "need", "like", "love", "hope", "wish", "feel",
        "time", "day", "week", "month", "year", "hour", "minute", "work", "home", "office",
        "meeting", "call", "message", "email", "phone", "number", "address", "name", "friend", "family",
        "very", "much", "more", "most", "some", "any", "many", "few", "only", "just",
        "also", "well", "really", "actually", "maybe", "probably", "sure", "fine", "right", "wrong",
        "happy", "birthday", "congratulations", "welcome", "awesome", "amazing", "perfect", "cool", "best", "better",
        "about", "after", "before", "between", "under", "over", "again", "always", "never", "sometimes",
        "send", "sent", "check", "checked", "update", "updated", "share", "shared", "help", "helped",
        "please", "wait", "waiting", "ready", "start", "started", "finish", "finished", "stop", "keep",
        "take", "took", "give", "gave", "tell", "told", "ask", "asked", "look", "looking",
        "use", "using", "used", "find", "found", "try", "trying", "tried", "leave", "left",
        "could", "would", "should", "might", "must", "shall", "able", "still", "even", "already",
        "because", "since", "while", "though", "until", "unless", "however", "therefore", "instead", "without",
        "people", "person", "everyone", "someone", "anyone", "nothing", "everything", "something", "anything", "another",
        "first", "second", "third", "next", "last", "new", "old", "big", "small", "long",
        "fast", "quick", "easy", "hard", "important", "possible", "available", "busy", "free", "offline",
        "android", "keyboard", "typing", "language", "theme", "clipboard", "privacy", "security", "battery", "memory",
        "receive", "received", "separate", "definitely", "tomorrow", "schedule", "calendar", "project", "report", "review",
        "water", "food", "coffee", "tea", "dinner", "lunch", "breakfast", "travel", "flight", "train",
        "house", "room", "car", "road", "city", "country", "india", "world", "school", "college",
        "study", "learn", "read", "write", "speak", "listen", "play", "watch", "movie", "music",
        "photo", "video", "file", "folder", "download", "install", "open", "close", "save", "delete",
        "back", "down", "into", "out", "up", "away", "near", "far", "together", "alone",
        "true", "false", "correct", "clear", "clean", "simple", "smart", "safe", "private", "local"
    ).distinct()

    val englishRankMap: Map<String, Int> by lazy {
        englishWords.withIndex().associate { (idx, word) -> word to idx }
    }

    val commonEnglishTypos: Map<String, String> = mapOf(
        "teh" to "the",
        "hte" to "the",
        "adn" to "and",
        "nad" to "and",
        "taht" to "that",
        "wiht" to "with",
        "whit" to "with",
        "helo" to "hello",
        "helllo" to "hello",
        "thnaks" to "thanks",
        "thnk" to "thank",
        "plz" to "please",
        "plese" to "please",
        "recieve" to "receive",
        "recieved" to "received",
        "seperate" to "separate",
        "definately" to "definitely",
        "tommorow" to "tomorrow",
        "tomorow" to "tomorrow",
        "untill" to "until",
        "wich" to "which",
        "becuase" to "because",
        "becasue" to "because",
        "mornign" to "morning",
        "nigt" to "night",
        "goood" to "good",
        "im" to "I'm",
        "dont" to "don't",
        "cant" to "can't",
        "wont" to "won't"
    )

    val englishBigrams: Map<String, List<String>> = mapOf(
        "i" to listOf("am", "will", "have"),
        "how" to listOf("are", "is", "was"),
        "are" to listOf("you", "we", "they"),
        "good" to listOf("morning", "night", "luck"),
        "thank" to listOf("you", "so", "for"),
        "thanks" to listOf("for", "a", "so"),
        "see" to listOf("you", "soon", "tomorrow"),
        "let" to listOf("me", "us", "know"),
        "please" to listOf("send", "check", "let"),
        "have" to listOf("a", "to", "you"),
        "happy" to listOf("birthday", "new", "to"),
        "in" to listOf("the", "this", "a"),
        "on" to listOf("the", "my", "time"),
        "for" to listOf("the", "you", "this"),
        "what" to listOf("is", "are", "about"),
        "can" to listOf("you", "we", "i"),
        "will" to listOf("be", "send", "check"),
        "do" to listOf("you", "not", "it"),
        "call" to listOf("me", "you", "later"),
        "talk" to listOf("to", "soon", "later")
    )

    val englishStarters: List<String> = listOf("I", "The", "Yes")

    val hindiWords: List<String> = listOf(
        "नमस्ते", "नमस्कार", "कैसे", "क्या", "है", "हैं", "हाँ", "नहीं", "मैं", "आप",
        "तुम", "हम", "वह", "यह", "ठीक", "बहुत", "अच्छा", "अच्छी", "बढ़िया", "धन्यवाद",
        "शुक्रिया", "कृपया", "स्वागत", "शुभ", "प्रभात", "रात्रि", "दिन", "आज", "कल", "अभी",
        "समय", "घर", "काम", "दोस्त", "परिवार", "भारत", "हिंदी", "हिन्दी", "नाम", "हाल",
        "सब", "लोग", "बात", "प्यार", "खुश", "मदद", "ज़रूर", "बिल्कुल", "शायद", "लेकिन",
        "क्योंकि", "इसलिए", "कहाँ", "यहाँ", "वहाँ", "कौन", "कुछ", "कोई", "सभी", "मेरा",
        "मेरी", "मेरे", "हमारा", "अपना", "करना", "करो", "रहा", "रही", "रहे", "होगा",
        "मिलते", "जाना", "आना", "देखो", "सुनो", "बताओ", "चाहिए", "शुरू", "ख़त्म", "नया"
    )

    val hindiBigrams: Map<String, List<String>> = mapOf(
        "आप" to listOf("कैसे", "क्या", "कहाँ"),
        "मैं" to listOf("ठीक", "अभी", "घर"),
        "क्या" to listOf("हाल", "हुआ", "कर"),
        "कैसे" to listOf("हैं", "हो", "है"),
        "बहुत" to listOf("अच्छा", "बढ़िया", "धन्यवाद"),
        "शुभ" to listOf("प्रभात", "रात्रि", "दिन"),
        "सब" to listOf("ठीक", "अच्छा", "लोग"),
        "कल" to listOf("मिलते", "सुबह", "शाम"),
        "नमस्ते" to listOf("आप", "कैसे", "जी")
    )

    val hindiStarters: List<String> = listOf("नमस्ते", "मैं", "क्या")

    val hinglishWords: List<String> = listOf(
        "namaste", "kaise", "kya", "hai", "hain", "haan", "nahi", "acha", "achha", "theek",
        "bahut", "badhiya", "dhanyawad", "shukriya", "kripya", "aap", "main", "mein", "tum", "hum",
        "kal", "aaj", "abhi", "subah", "shaam", "raat", "ghar", "kaam", "dost", "bhai",
        "behen", "bharat", "hindi", "sab", "log", "baat", "samay", "waqt", "khush", "madad",
        "zaroor", "bilkul", "shayad", "lekin", "kyunki", "isliye", "kahan", "yahan", "wahan", "kaun",
        "kuch", "koi", "mera", "meri", "mere", "hamara", "apna", "karna", "karo", "milte",
        "chalo", "batao", "suno", "dekho", "chahiye", "shubh", "prabhat", "ratri", "swagat", "yaar"
    )

    val hinglishBigrams: Map<String, List<String>> = mapOf(
        "kaise" to listOf("ho", "hain", "aap"),
        "kya" to listOf("haal", "hua", "baat"),
        "aap" to listOf("kaise", "kahan", "kab"),
        "main" to listOf("theek", "abhi", "ghar"),
        "bahut" to listOf("acha", "badhiya", "shukriya"),
        "shubh" to listOf("prabhat", "ratri", "din"),
        "kal" to listOf("milte", "subah", "shaam"),
        "sab" to listOf("theek", "badhiya", "log"),
        "namaste" to listOf("aap", "kaise", "bhai")
    )

    val hinglishStarters: List<String> = listOf("namaste", "kaise", "kya")
}
