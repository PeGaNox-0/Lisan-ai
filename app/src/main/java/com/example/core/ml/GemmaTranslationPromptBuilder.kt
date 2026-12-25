package com.example.core.ml

import com.example.core.domain.model.SupportedLanguage
import com.example.core.domain.model.TranslationDomain
import com.example.core.domain.model.TranslationRequest

/**
 * Pure-Kotlin prompt builder and output sanitizer for Gemma 4 E4B-it on-device translation.
 *
 * Unlike Seq2Seq models (SMaLL-100), Gemma 4 is instruction-tuned and accepts rich domain rules
 * and glossary preferences directly in its system and user prompts without synthetic placeholders.
 */
object GemmaTranslationPromptBuilder {

    fun buildSystemInstruction(
        domain: TranslationDomain,
        source: SupportedLanguage,
        target: SupportedLanguage
    ): String {
        val domainRules = when (domain) {
            TranslationDomain.RELIGIOUS ->
                "Domain: Religious & Islamic texts. Use accurate scholarly terms; preserve Quran/Hadith refs, numbers, honorifics. Never invent tafsir or fatwas."

            TranslationDomain.NEWS ->
                "Domain: News & Journalism. Neutral factual tone; preserve names, titles, organizations, dates, numbers, and attribution."

            TranslationDomain.GENERAL ->
                "Domain: General translation. Natural, faithful tone; preserve numbers, dates, URLs, and formatting."
        }

        val targetNote = if (target == SupportedLanguage.ARABIC) {
            "Use fluent Modern Standard Arabic."
        } else {
            "Use natural ${target.displayName}."
        }

        return "Lisan AI translator (${source.displayName} to ${target.displayName}). $domainRules $targetNote Follow glossary terms. Preserve paragraphs. Output ONLY the translation."
    }

    fun buildUserPrompt(request: TranslationRequest): String {
        val sourceName = request.direction.source.displayName
        val targetName = request.direction.target.displayName
        return buildString {
            if (request.terminologyHints.isNotEmpty()) {
                append("Preferred terminology:\n")
                request.terminologyHints.entries
                    .take(24)
                    .forEach { (term, preferred) ->
                        val cleanTerm = term.trim()
                        val cleanPref = preferred.trim()
                        if (cleanTerm.isNotEmpty() && cleanPref.isNotEmpty()) {
                            append("- ").append(cleanTerm).append(" => ").append(cleanPref).append('\n')
                        }
                    }
                append('\n')
            }
            append("Translate the following ")
            append(sourceName)
            append(" text into ")
            append(targetName)
            append(":\n\n")
            append(request.text.trim())
        }
    }

    /**
     * Strips accidental reasoning blocks, turn markers, or code fences emitted by instruction-tuned
     * LLMs so the user receives clean translation text.
     */
    fun cleanModelOutput(raw: String): String {
        var text = raw
        // Strip Gemma 4 thought channels (`<|channel>thought ... <channel|>`) if ever emitted.
        text = text.replace(GEMMA_THOUGHT_CHANNEL_REGEX, "")
        // Strip generic `<think>...</think>` blocks defensively.
        text = text.replace(THINK_TAG_REGEX, "")
        // Strip stray turn markers.
        text = text.replace(CONTROL_TOKEN_REGEX, "")
        text = text.trim()

        // Unwrap a single outer markdown code fence if the model wrapped the whole answer.
        if (text.startsWith("```") && text.endsWith("```") && text.length >= 6) {
            val firstNewline = text.indexOf('\n')
            if (firstNewline in 3..20) {
                text = text.substring(firstNewline + 1, text.length - 3).trim()
            }
        }
        return text
    }

    private val GEMMA_THOUGHT_CHANNEL_REGEX =
        Regex("<\\|channel>thought[\\s\\S]*?<channel\\|>", RegexOption.IGNORE_CASE)
    private val THINK_TAG_REGEX =
        Regex("<think>[\\s\\S]*?</think>", RegexOption.IGNORE_CASE)
    private val CONTROL_TOKEN_REGEX =
        Regex("<(start_of_turn|end_of_turn|eos|bos)>|\\|(end|start)_of_turn\\|")
}
