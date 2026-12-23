# Lisan AI — Phase 4 Domain-Aware Architecture

Phase 4 layers offline, model-agnostic domain specialization on top of the Phase 3 ONNX Runtime engine without altering `OnnxTranslationEngine` or introducing cloud dependencies.

## Processing Flow

```
TranslationRequest
  -> Domain Selection (GENERAL | RELIGIOUS | NEWS)
  -> ProtectedSpanProcessor (URLs, emails, versions, dates, numbers, refs, optional quotes)
  -> Domain Analysis (ReligiousTextProcessor / NewsTextProcessor)
  -> LocalTerminologyRepository (compiled lookup, Arabic normalization keys only)
  -> Context-Aware TextSegmenter (token-budget & span-safe)
  -> Existing OnnxTranslationEngine (serialized, mutex-safe, cancellable)
  -> ProtectedSpanProcessor.restore()
  -> TranslationValidator (non-destructive warning reports)
  -> PipelineTranslationResult (with prep / infer / post latency breakdown)
```

## Key Design Decisions

1. **No Naive Global Replacement**: Terminology entries provide contextual inspection, user override hints, and post-translation consistency warnings — never blind word substitution.
2. **Non-Destructive Arabic Normalization**: `ArabicNormalizer` folds tashkeel, tatweel, and alif/ya variants strictly for lookup keys while preserving diacritics and original orthography in the user's text.
3. **Explicit Disclaimer Boundaries**: Religious mode separates machine translation from terminology/transliteration notes and never fabricates Quranic/Hadith references or religious rulings. News mode tracks attribution, uncertainty phrasing, figures, and entities neutrally.
4. **Honest Evaluation**: `TranslationMetrics.chrF` computes real character n-gram F-scores (`beta = 2`, `n = 1..6`). Neural metrics such as COMET require an external neural evaluator and must be run offline outside the app rather than approximated.
5. **Phase 5 Room Readiness**: `TerminologyRepository` abstracts storage cleanly so Phase 5 can back it with Room entities (`DictionaryTerms`, `UserGlossary`) without changing domain processors or UI code.
