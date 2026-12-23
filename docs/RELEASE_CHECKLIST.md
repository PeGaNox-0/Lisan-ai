# Lisan AI v1.0.0 — Release & Verification Checklist

## 1. Identity & Privacy
- **Application ID**: `org.lisanai.app` (namespace `com.example` preserved for resource compatibility)
- **License**: Apache License 2.0
- **Minimum SDK**: API 26 (Android 8.0+)
- **Merged Manifest Permissions**: `INTERNET` is declared solely for optional user-initiated model downloads from Hugging Face in Model Management; zero `ACCESS_NETWORK_STATE`, zero broad storage permissions (`READ_EXTERNAL_STORAGE`, `READ_MEDIA_IMAGES`). All translation, OCR, history, glossary, and document processing run 100% locally.
- **Cloud Backup & Transfer**: `android:allowBackup="false"` plus explicit exclusions in `backup_rules.xml` and `data_extraction_rules.xml`.

## 2. Offline Translation Engine (ONNX Runtime)
- **Runtime**: `com.microsoft.onnxruntime:onnxruntime-android:1.22.0` (CPU + optional XNNPACK)
- **Model Provisioning**:
  - **One-Tap Direct Download** from `PEWTER/small100-onnx-int8` (Apache-2.0, ~585 MB) with automatic `tokenizer.json` → `vocab.json` conversion, SHA-256 verification, and engine initialization.
  - **Offline Folder Import** via SAF (`OpenDocumentTree`) for custom exported packages (`encoder/decoder .onnx`, `vocab.json`, `model_metadata.json`, `SHA256SUMS.txt`).
- **Model Audit**:
  - `alirezamsh/small100` (MIT License) — primary commercial-friendly candidate. Export script at `tools/export_small100_onnx.py`.
  - `facebook/nllb-200-distilled-600M` (CC-BY-NC-4.0) — strictly non-commercial research/evaluation only.
- **Honesty Guarantee**: When no verified model package is loaded, the app never generates mock or simulated translations.

## 3. Specialized Domain Pipeline
- Supports **General**, **Religious & Islamic Texts**, and **News & Journalism** across all 6 direct directions (`AR ↔ TR ↔ EN`).
- Pre-processing, protected-span detection (`[[LSN_*]]`), terminology guidance, Arabic normalization (with proclitic boundary handling), and post-translation consistency validation run strictly offline without modifying ONNX internals.

## 4. Local Data (Room) & Export
- Local SQLite database `lisan_ai_local.db` storing translation history, bundled + custom dictionary terms, user glossary overrides, translation memory, document queue metadata, and model metadata.
- JSON export for History and Glossary via system share sheet.
- Live storage counts and Clear History confirmation dialog in Settings.

## 5. Document Processing & OCR
- Zero-permission import via SAF (`OpenDocument`) for PDF, DOCX, TXT, and Markdown, and Photo Picker (`PickVisualMedia`) for scanned images.
- Digital PDF extraction via `com.tom-roush:pdfbox-android:2.0.27.0` (Apache 2.0) and pure-Kotlin OOXML `.docx` parser preserving paragraph structure.
- Bundled offline ML Kit Latin OCR (`com.google.mlkit:text-recognition:16.0.1`) supports **Turkish** and **English** locally.
- **Known Limitation**: Bundled ML Kit OCR does not support Arabic script. Digital Arabic PDF/DOCX/TXT work directly; Arabic scanned-image OCR requires integrating an external offline pack (e.g., Tesseract `ara.traineddata` or ONNX CRNN).

## 6. Release Build Notes
- ProGuard/R8 rules configured in `app/proguard-rules.pro` for ONNX Runtime, PDFBox-Android, Room, and ML Kit.
- Keep signing configs intact and verify APK/AAB merged manifest permissions before store distribution.
