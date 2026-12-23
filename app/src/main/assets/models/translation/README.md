# Translation Model Assets Directory

Large ONNX model binaries are intentionally excluded from Git.
Place verified model packages here (or in Play Asset Delivery packs) during Phase 3 packaging.

Expected files per model package:
- `encoder_model_quantized.onnx` (or monolithic ONNX if verified)
- `decoder_model_quantized.onnx`
- `decoder_with_past_model_quantized.onnx` (if KV-cache enabled)
- `sentencepiece.bpe.model` / `tokenizer.json`
- `vocab.json` / `config.json` / `generation_config.json`
- `model_metadata.json` (version, architecture, tensor names, special token IDs, language codes)
- `LICENSE.txt` (model & tokenizer attribution)
- `SHA256SUMS.txt` (integrity verification manifest)

## Pre-Integration Candidate Audit

1. **SMaLL-100 (`alirezamsh/small100`) — Primary Candidate**
   - Architecture: M2M-100 Encoder-Decoder Seq2Seq (~333M parameters, 12 layers)
   - Tokenizer: Custom `SMALL100Tokenizer` (SentencePiece BPE, vocab 128,112)
   - License: **MIT** (compatible with Apache 2.0 redistribution)
   - Caution: Upstream FP32 `model.onnx` is ~1.9 GB; requires INT8 quantization and split encoder/decoder export verification before mobile packaging.

2. **NLLB-200 Distilled 600M (`facebook/nllb-200-distilled-600M` / `Xenova/nllb-200-distilled-600M`) — Secondary Evaluation Candidate**
   - License: **CC-BY-NC-4.0** (non-commercial use only; attribution required)
   - Caution: Do not bundle into any commercial redistribution.
