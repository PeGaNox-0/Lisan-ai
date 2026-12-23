#!/usr/bin/env python3
"""
Reproducible export & INT8 quantization script for SMaLL-100 (alirezamsh/small100, MIT license)
to prepare an offline Android package compatible with Lisan AI's OnnxModelManager & OnnxTranslationEngine.

Requirements:
    pip install torch transformers sentencepiece optimum[onnxruntime] onnxruntime

Usage:
    python tools/export_small100_onnx.py --output ./build_small100_int8
"""

import argparse
import hashlib
import json
from pathlib import Path

from onnxruntime.quantization import QuantType, quantize_dynamic
from optimum.onnxruntime import ORTModelForSeq2SeqLM
from transformers import AutoConfig, AutoTokenizer


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            digest.update(chunk)
    return digest.hexdigest()


def main() -> None:
    parser = argparse.ArgumentParser(description="Export SMaLL-100 to INT8 ONNX for Lisan AI")
    parser.add_argument("--model-id", default="alirezamsh/small100")
    parser.add_argument("--output", required=True, help="Output directory for Android model package")
    args = parser.parse_args()

    out_dir = Path(args.output)
    raw_dir = out_dir / "_raw_fp32"
    out_dir.mkdir(parents=True, exist_ok=True)

    print(f"[1/4] Exporting {args.model_id} to ONNX (split encoder/decoder)...")
    ort_model = ORTModelForSeq2SeqLM.from_pretrained(args.model_id, export=True)
    ort_model.save_pretrained(raw_dir)

    config = AutoConfig.from_pretrained(args.model_id)
    tokenizer = AutoTokenizer.from_pretrained(args.model_id, trust_remote_code=True)

    print("[2/4] Quantizing encoder & decoder to INT8 (dynamic)...")
    enc_src = raw_dir / "encoder_model.onnx"
    dec_src = raw_dir / "decoder_model.onnx"
    enc_dst = out_dir / "encoder_model_quantized.onnx"
    dec_dst = out_dir / "decoder_model_quantized.onnx"

    quantize_dynamic(str(enc_src), str(enc_dst), weight_type=QuantType.QInt8)
    quantize_dynamic(str(dec_src), str(dec_dst), weight_type=QuantType.QInt8)

    print("[3/4] Writing vocab.json & model_metadata.json...")
    vocab_path = out_dir / "vocab.json"
    vocab_dict = tokenizer.get_vocab()
    vocab_path.write_text(json.dumps(vocab_dict, ensure_ascii=False), encoding="utf-8")

    checksums = {
        enc_dst.name: sha256_file(enc_dst),
        dec_dst.name: sha256_file(dec_dst),
        vocab_path.name: sha256_file(vocab_path),
    }

    metadata = {
        "id": "small100-int8",
        "displayName": "SMaLL-100 INT8",
        "version": "1.0.0",
        "architecture": config.model_type,
        "license": "MIT",
        "isCommercialFriendly": True,
        "encoderFile": enc_dst.name,
        "decoderFile": dec_dst.name,
        "vocabFile": vocab_path.name,
        "maxSourceTokens": 256,
        "maxTargetTokens": 256,
        "tensors": {
            "encoderInputIds": "input_ids",
            "encoderAttentionMask": "attention_mask",
            "encoderOutput": "last_hidden_state",
            "decoderInputIds": "input_ids",
            "decoderEncoderHiddenStates": "encoder_hidden_states",
            "decoderEncoderAttentionMask": "encoder_attention_mask",
            "decoderLogits": "logits",
        },
        "specialTokens": {
            "bosTokenId": int(config.bos_token_id if config.bos_token_id is not None else 0),
            "padTokenId": int(config.pad_token_id if config.pad_token_id is not None else 1),
            "eosTokenId": int(config.eos_token_id if config.eos_token_id is not None else 2),
            "unkTokenId": int(tokenizer.unk_token_id if tokenizer.unk_token_id is not None else 3),
            "decoderStartTokenId": int(
                config.decoder_start_token_id if config.decoder_start_token_id is not None else 2
            ),
            "langTokenPrefix": "__",
            "langTokenSuffix": "__",
            "prependTargetLangToEncoder": True,
        },
        "checksums": checksums,
    }
    (out_dir / "model_metadata.json").write_text(
        json.dumps(metadata, indent=2, ensure_ascii=False), encoding="utf-8"
    )

    print("[4/4] Writing SHA256SUMS.txt & LICENSE.txt...")
    sums_lines = [f"{sha}  {name}" for name, sha in checksums.items()]
    (out_dir / "SHA256SUMS.txt").write_text("\n".join(sums_lines) + "\n", encoding="utf-8")
    (out_dir / "LICENSE.txt").write_text(
        "Model: alirezamsh/small100\nLicense: MIT License\n"
        "Verify upstream LICENSE file at https://huggingface.co/alirezamsh/small100\n",
        encoding="utf-8",
    )
    print(f"Done. Import '{out_dir}' in Lisan AI -> Model Management (or bundle into assets/models/translation/).")


if __name__ == "__main__":
    main()
