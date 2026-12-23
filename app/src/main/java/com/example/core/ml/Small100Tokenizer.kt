package com.example.core.ml

import com.example.core.domain.model.SupportedLanguage
import org.json.JSONObject
import java.io.File

/**
 * Pure-Kotlin SentencePiece-style vocabulary tokenizer designed for SMaLL-100 / M2M-100 exports.
 *
 * Matches Hugging Face's `WhitespaceSplit` + `Metaspace('▁', add_prefix_space=True)` pre-tokenizer:
 * normalizes diacritics/punctuation that would otherwise emit `<unk>`, splits on whitespace,
 * prefixes each word with `'▁'` (U+2581), and performs longest-match subword encoding per word.
 *
 * For SMaLL-100 (`alirezamsh/small100` / `PEWTER/small100-onnx-int8`), the encoder input format is:
 * `[target_lang_token] + source_tokens + [eos_token_id]`
 */
class Small100Tokenizer(
    private val tokenToId: Map<String, Int>,
    private val spec: ModelPackageSpec
) {
    private val idToToken: Map<Int, String> = tokenToId.entries.associate { (k, v) -> v to k }
    val languageTokenIds: Set<Int> = tokenToId.entries
        .asSequence()
        .filter { (token, _) -> isLanguageToken(token) }
        .map { (_, id) -> id }
        .toSet()

    private val maxPieceLength: Int = tokenToId.keys
        .asSequence()
        .filterNot { isLanguageToken(it) }
        .maxOfOrNull { it.length }
        ?.coerceAtMost(32)
        ?: 16

    val vocabSize: Int get() = tokenToId.size

    fun getLanguageTokenId(language: SupportedLanguage): Int {
        val token = spec.formatLanguageToken(language.code)
        return tokenToId[token]
            ?: error("Language token '$token' not found in tokenizer vocabulary (size=$vocabSize)")
    }

    fun encode(
        text: String,
        targetLanguage: SupportedLanguage,
        sourceLanguage: SupportedLanguage? = null
    ): LongArray {
        val words = normalizeForEncoder(text)
            .split(Regex("""\s+"""))
            .filter { it.isNotEmpty() }

        val pieces = mutableListOf<Int>()

        if (spec.prependTargetLangToEncoder) {
            pieces.add(getLanguageTokenId(targetLanguage))
        } else if (sourceLanguage != null) {
            pieces.add(getLanguageTokenId(sourceLanguage))
        }

        val maxBodyTokens = (spec.maxSourceTokens - 2).coerceAtLeast(1)
        var bodyCount = 0

        for (word in words) {
            if (bodyCount >= maxBodyTokens) break
            // Match Metaspace(replacement='▁', add_prefix_space=True) per whitespace-split word.
            val spWord = "$SPIECE_UNDERLINE$word"
            var index = 0
            while (index < spWord.length && bodyCount < maxBodyTokens) {
                val remaining = spWord.length - index
                val upper = minOf(maxPieceLength, remaining)
                var matchedId: Int? = null
                var matchedLen = 0

                for (len in upper downTo 1) {
                    val candidate = spWord.substring(index, index + len)
                    val id = tokenToId[candidate]
                    if (id != null) {
                        matchedId = id
                        matchedLen = len
                        break
                    }
                }

                if (matchedId != null) {
                    pieces.add(matchedId)
                    index += matchedLen
                } else {
                    // Fallback to lowercase single char if uppercase char wasn't indexed separately
                    val single = spWord[index].toString().lowercase()
                    val fallbackId = tokenToId[single]
                    if (fallbackId != null) {
                        pieces.add(fallbackId)
                    } else if (spWord[index] != SPIECE_UNDERLINE) {
                        pieces.add(spec.unkTokenId)
                    }
                    index += 1
                }
                bodyCount++
            }
        }

        pieces.add(spec.eosTokenId)
        return LongArray(pieces.size) { pieces[it].toLong() }
    }

    fun decode(tokenIds: LongArray, skipSpecialTokens: Boolean = true): String {
        val builder = StringBuilder()
        for (rawId in tokenIds) {
            val id = rawId.toInt()
            if (skipSpecialTokens && isSpecialTokenId(id)) continue
            val token = idToToken[id] ?: continue
            if (skipSpecialTokens && isLanguageToken(token)) continue
            builder.append(token)
        }
        return builder
            .toString()
            .replace(SPIECE_UNDERLINE, ' ')
            .replace(Regex("""\s+([.,!?;:،؛؟…])"""), "$1")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }

    fun isSpecialTokenId(id: Int): Boolean =
        id == spec.bosTokenId || id == spec.padTokenId || id == spec.eosTokenId || id == spec.unkTokenId

    private fun isLanguageToken(token: String): Boolean =
        spec.langTokenPrefix.isNotEmpty() &&
            spec.langTokenSuffix.isNotEmpty() &&
            token.length > spec.langTokenPrefix.length + spec.langTokenSuffix.length &&
            token.startsWith(spec.langTokenPrefix) &&
            token.endsWith(spec.langTokenSuffix)

    private fun normalizeForEncoder(raw: String): String {
        return raw.trim()
            // Strip Arabic tashkeel/harakat and tatweel ONLY for encoder lookup so BPE vocab matches cleanly
            .replace(ARABIC_DIACRITICS_REGEX, "")
            .replace("\u0640", "")
            // Normalize smart quotes and typographic dashes that otherwise emit <unk>
            .replace('“', '"')
            .replace('”', '"')
            .replace('’', '\'')
            .replace('‘', '\'')
            .replace('—', '-')
            .replace('–', '-')
            .replace(Regex("""\s+"""), " ")
    }

    companion object {
        const val SPIECE_UNDERLINE: Char = '\u2581'
        private val ARABIC_DIACRITICS_REGEX = Regex("""[\u064B-\u065F\u0670\u06D6-\u06ED]""")

        fun fromVocabJson(jsonString: String, spec: ModelPackageSpec): Small100Tokenizer {
            val json = JSONObject(jsonString)
            val map = HashMap<String, Int>(json.length())
            val keys = json.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                map[key] = json.getInt(key)
            }
            return Small100Tokenizer(tokenToId = map, spec = spec)
        }

        fun loadFromFile(vocabFile: File, spec: ModelPackageSpec): Small100Tokenizer =
            fromVocabJson(vocabFile.readText(Charsets.UTF_8), spec)
    }
}
