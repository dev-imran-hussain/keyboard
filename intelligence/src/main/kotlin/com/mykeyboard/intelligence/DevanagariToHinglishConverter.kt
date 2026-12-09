package com.mykeyboard.intelligence

/**
 * Converts Devanagari Hindi speech recognition output into natural Roman/Latin Hinglish script
 * while preserving embedded English words, numbers, emojis, and punctuation.
 */
object DevanagariToHinglishConverter {

    private val commonWords: Map<String, String> = mapOf(
        "नमस्ते" to "namaste", "नमस्कार" to "namaskar", "प्रणाम" to "pranam",
        "कैसे" to "kaise", "कैसा" to "kaisa", "कैसी" to "kaisi",
        "क्या" to "kya", "क्यों" to "kyun", "क्योंकि" to "kyunki",
        "कहाँ" to "kahan", "कहां" to "kahan", "कब" to "kab", "कौन" to "kaun",
        "यहाँ" to "yahan", "यहां" to "yahan", "वहाँ" to "wahan", "वहां" to "wahan",
        "है" to "hai", "हैं" to "hain", "हो" to "ho", "हूँ" to "hoon", "हूं" to "hoon",
        "था" to "tha", "थी" to "thi", "थे" to "the", "होंगे" to "honge", "होगा" to "hoga", "होगी" to "hogi",
        "हाँ" to "haan", "हां" to "haan", "जी" to "ji", "नहीं" to "nahi", "नही" to "nahi", "ना" to "na",
        "मैं" to "main", "मेरा" to "mera", "मेरी" to "meri", "मेरे" to "mere", "मुझे" to "mujhe", "मुझको" to "mujhko",
        "आप" to "aap", "आपका" to "aapka", "आपकी" to "aapki", "आपके" to "aapke", "आपको" to "aapko",
        "तुम" to "tum", "तुम्हारा" to "tumhara", "तुम्हारी" to "tumhari", "तुम्हारे" to "tumhare", "तुम्हें" to "tumhe",
        "तू" to "tu", "तेरा" to "tera", "तेरी" to "teri", "तेरे" to "tere",
        "हम" to "hum", "हमारा" to "hamara", "हमारी" to "hamari", "हमारे" to "hamare", "हमें" to "humein",
        "यह" to "yeh", "ये" to "ye", "वह" to "woh", "वे" to "we",
        "इसका" to "iska", "इसकी" to "iski", "इसके" to "iske", "उसका" to "uska", "उसकी" to "uski", "उसके" to "uske",
        "अपना" to "apna", "अपनी" to "apni", "अपने" to "apne",
        "ठीक" to "theek", "बहुत" to "bahut", "अच्छा" to "achha", "अच्छी" to "achhi", "अच्छे" to "achhe",
        "बढ़िया" to "badhiya", "मस्त" to "mast", "ज़बरदस्त" to "zabardast", "शानदार" to "shandaar",
        "धन्यवाद" to "dhanyawad", "शुक्रिया" to "shukriya", "कृपया" to "kripya", "स्वागत" to "swagat",
        "आज" to "aaj", "कल" to "kal", "परसों" to "parson", "अभी" to "abhi", "अब" to "ab",
        "तुरंत" to "turant", "जल्दी" to "jaldi", "सुबह" to "subah", "शाम" to "shaam", "रात" to "raat", "दिन" to "din",
        "समय" to "samay", "वक़्त" to "waqt", "वक्त" to "waqt",
        "घर" to "ghar", "काम" to "kaam", "दोस्त" to "dost", "भाई" to "bhai", "भैया" to "bhaiya", "बहन" to "behen",
        "माँ" to "maa", "पापा" to "papa", "परिवार" to "parivaar", "लोग" to "log", "सब" to "sab", "सभी" to "sabhi",
        "कुछ" to "kuch", "कोई" to "koi", "बात" to "baat", "प्यार" to "pyaar", "दिल" to "dil",
        "खुश" to "khush", "खुशी" to "khushi", "मदद" to "madad", "ज़रूर" to "zaroor", "जरूर" to "zaroor",
        "बिल्कुल" to "bilkul", "शायद" to "shayad", "लेकिन" to "lekin", "पर" to "par", "इसलिए" to "isliye",
        "अगर" to "agar", "वरना" to "warna", "मतलब" to "matlab", "समझ" to "samajh", "समझा" to "samjha",
        "करना" to "karna", "करो" to "karo", "करते" to "karte", "करता" to "karta", "करती" to "karti", "किया" to "kiya",
        "जाना" to "jaana", "जाओ" to "jao", "जा" to "ja", "आना" to "aana", "आओ" to "aao", "आ" to "aa",
        "रहा" to "raha", "रही" to "rahi", "रहे" to "rahe", "मिलते" to "milte", "मिलेंगे" to "milenge", "मिलना" to "milna",
        "देखो" to "dekho", "देख" to "dekh", "सुनो" to "suno", "बताओ" to "batao", "बता" to "bata",
        "बोलो" to "bolo", "लिखो" to "likho", "भेजो" to "bhejo", "भेज" to "bhej", "रुको" to "ruko", "चलो" to "chalo",
        "खाना" to "khana", "पानी" to "paani", "चाय" to "chai", "पैसा" to "paisa", "पैसे" to "paise", "चाहिए" to "chahiye",
        "नया" to "naya", "नई" to "nayi", "पुराना" to "purana", "बड़ा" to "bada", "छोटा" to "chhota",
        "सही" to "sahi", "गलत" to "galat", "याद" to "yaad", "भूल" to "bhool", "पसंद" to "pasand",
        "माफ़" to "maaf", "माफी" to "maafi", "बधाई" to "badhai", "जन्मदिन" to "janamdin", "मुबारक" to "mubarak",
        "भारत" to "bharat", "हिंदी" to "hindi", "हिन्दी" to "hindi", "नाम" to "naam", "पता" to "pata", "हाल" to "haal",
        "का" to "ka", "की" to "ki", "के" to "ke", "को" to "ko", "में" to "mein", "से" to "se",
        "और" to "aur", "या" to "ya", "भी" to "bhi", "तो" to "toh", "ही" to "hi", "ने" to "ne",
        "लिए" to "liye", "साथ" to "saath", "बाद" to "baad", "पहले" to "pehle", "पास" to "paas", "दूर" to "door", "अंदर" to "andar"
    )

    private val independentVowels: Map<Char, String> = mapOf(
        'अ' to "a", 'आ' to "aa", 'इ' to "i", 'ई' to "ee", 'उ' to "u", 'ऊ' to "oo",
        'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au", 'ऑ' to "o", 'ऍ' to "e"
    )

    private val vowelMatras: Map<Char, String> = mapOf(
        'ा' to "aa", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "oo",
        'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au", 'ॉ' to "o", 'ॅ' to "e"
    )

    private val consonants: Map<Char, String> = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "chh", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'श' to "sh",
        'ष' to "sh", 'स' to "s", 'ह' to "h", 'ळ' to "l",
        '\u0958' to "q", '\u0959' to "kh", '\u095A' to "gh", '\u095B' to "z",
        '\u095C' to "d", '\u095D' to "dh", '\u095E' to "f", '\u095F' to "y"
    )

    private val nuktaReplacements: Map<Pair<Char, Char>, String> = mapOf(
        ('क' to '\u093C') to "q",
        ('ख' to '\u093C') to "kh",
        ('ग' to '\u093C') to "gh",
        ('ज' to '\u093C') to "z",
        ('ड' to '\u093C') to "d",
        ('ढ' to '\u093C') to "dh",
        ('फ' to '\u093C') to "f",
        ('य' to '\u093C') to "y"
    )

    private val devanagariDigits: Map<Char, Char> = mapOf(
        '०' to '0', '१' to '1', '२' to '2', '३' to '3', '४' to '4',
        '५' to '5', '६' to '6', '७' to '7', '८' to '8', '९' to '9'
    )

    fun convert(input: String): String {
        if (input.isEmpty()) return input
        var hasDevanagari = false
        for (ch in input) {
            if (ch in '\u0900'..'\u097F') {
                hasDevanagari = true
                break
            }
        }
        if (!hasDevanagari) return input

        val out = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val ch = input[i]
            if (isDevanagariLetterOrSign(ch)) {
                val start = i
                while (i < input.length && isDevanagariLetterOrSign(input[i])) {
                    i++
                }
                val token = input.substring(start, i)
                out.append(transliterateWord(token))
            } else {
                out.append(devanagariDigits[ch] ?: ch)
                i++
            }
        }
        return out.toString()
    }

    private fun isDevanagariLetterOrSign(ch: Char): Boolean {
        return ch in '\u0900'..'\u0963' || ch in '\u0970'..'\u097F'
    }

    private fun transliterateWord(word: String): String {
        commonWords[word]?.let { return it }

        val sb = StringBuilder(word.length * 2)
        var i = 0
        val n = word.length

        while (i < n) {
            val ch = word[i]
            // Special conjuncts
            if (i + 2 < n && word[i + 1] == '्') {
                when {
                    ch == 'क' && word[i + 2] == 'ष' -> {
                        sb.append("ksh")
                        i += 3
                        i = consumeFollowingVowelOrHalant(word, i, n, sb)
                        continue
                    }
                    ch == 'त' && word[i + 2] == 'र' -> {
                        sb.append("tr")
                        i += 3
                        i = consumeFollowingVowelOrHalant(word, i, n, sb)
                        continue
                    }
                    ch == 'ज' && word[i + 2] == 'ञ' -> {
                        sb.append("gy")
                        i += 3
                        i = consumeFollowingVowelOrHalant(word, i, n, sb)
                        continue
                    }
                }
            }

            // Consonants (including optional nukta combining mark \u093C)
            val baseConsonant = if (i + 1 < n && word[i + 1] == '\u093C') {
                val mapped = nuktaReplacements[ch to '\u093C']
                if (mapped != null) {
                    i++ // consume nukta
                    mapped
                } else {
                    consonants[ch]
                }
            } else {
                consonants[ch]
            }

            if (baseConsonant != null) {
                sb.append(baseConsonant)
                i++
                i = consumeFollowingVowelOrHalant(word, i, n, sb)
                continue
            }

            val indep = independentVowels[ch]
            if (indep != null) {
                sb.append(indep)
                i++
                continue
            }

            when (ch) {
                'ं', 'ँ' -> sb.append('n')
                'ः' -> sb.append('h')
                else -> devanagariDigits[ch]?.let { sb.append(it) }
            }
            i++
        }

        // Common final 'aa' simplification when it looks like trailing aa -> a isn't needed unless already 'aa'
        return sb.toString().ifEmpty { word }
    }

    private fun consumeFollowingVowelOrHalant(
        word: String,
        startIdx: Int,
        n: Int,
        sb: StringBuilder
    ): Int {
        if (startIdx >= n) return startIdx
        val next = word[startIdx]
        if (next == '्') {
            return startIdx + 1
        }
        val matra = vowelMatras[next]
        if (matra != null) {
            sb.append(matra)
            return startIdx + 1
        }
        // Implicit schwa 'a' between consonants, suppress at final consonant of multi-char words
        val isWordEnd = startIdx >= n
        if (!isWordEnd && next !in listOf('ं', 'ँ', 'ः')) {
            sb.append('a')
        } else if (!isWordEnd && (next == 'ं' || next == 'ँ' || next == 'ः')) {
            sb.append('a')
        }
        return startIdx
    }
}
