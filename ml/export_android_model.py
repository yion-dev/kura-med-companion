#!/usr/bin/env python3
"""Export pretrained MobileNetV3-Large pill embedder to ONNX for Android on-device inference.

Outputs a single self-contained ONNX file (960-d L2-normalized embedding) and
verifies numerical parity against PyTorch using ONNX Runtime.

Usage:
    python export_android_model.py
    python export_android_model.py --checkpoint checkpoints/pill_v1/best_pill_embedder.pt
    python export_android_model.py --output ../android/app/src/main/assets/mobilenet_v3_large_embedder.onnx
"""

from __future__ import annotations

import argparse
from pathlib import Path

import numpy as np
import torch
from torchvision.models import MobileNet_V3_Large_Weights, mobilenet_v3_large

from train_pill_embedder import load_backbone_from_checkpoint

DEFAULT_OUTPUT = (
    Path(__file__).resolve().parent.parent
    / "android"
    / "app"
    / "src"
    / "main"
    / "assets"
    / "mobilenet_v3_large_embedder.onnx"
)


class MobileNetV3Embedder(torch.nn.Module):
    """Wraps MobileNetV3-Large feature extractor + L2 normalization into one graph."""

    def __init__(self, checkpoint_path: Path | None = None) -> None:
        super().__init__()
        if checkpoint_path is not None:
            backbone, meta = load_backbone_from_checkpoint(checkpoint_path)
            bname = meta.get("backbone", "mobilenet_v3_large")
            pooling = meta.get("pooling", "avg")
            dim = meta.get("embedding_dim", 960)
            print(f"Loaded fine-tuned pill checkpoint: {checkpoint_path} (backbone={bname}, dim={dim}, pooling={pooling})")
        else:
            weights = MobileNet_V3_Large_Weights.DEFAULT
            backbone = mobilenet_v3_large(weights=weights)
            backbone.classifier = torch.nn.Identity()
        self.backbone = backbone

    def forward(self, image: torch.Tensor) -> torch.Tensor:
        features = self.backbone(image)
        return torch.nn.functional.normalize(features, p=2.0, dim=1)


def _compress_weights_fp16(onnx_path: Path, min_elements: int = 1024) -> int:
    """Store large FP32 weight initializers as FP16 with Cast->FP32 nodes (ORT folds once on load)."""
    import onnx
    from onnx import TensorProto, helper, numpy_helper

    model = onnx.load(str(onnx_path))
    graph = model.graph
    cast_nodes = []
    for init in list(graph.initializer):
        if init.data_type == TensorProto.FLOAT:
            arr = numpy_helper.to_array(init)
            if arr.size >= min_elements:
                fp16_name = f"{init.name}__fp16"
                orig_name = init.name
                graph.initializer.remove(init)
                graph.initializer.append(numpy_helper.from_array(arr.astype(np.float16), name=fp16_name))
                cast_nodes.append(helper.make_node("Cast", [fp16_name], [orig_name], to=TensorProto.FLOAT))
    for node in reversed(cast_nodes):
        graph.node.insert(0, node)
    onnx.save(model, str(onnx_path))
    return len(cast_nodes)


def export_model(
    output_path: Path,
    *,
    quantize_int8: bool = False,
    fp16_weights: bool = False,
    checkpoint_path: Path | None = None,
    image_size: int | None = None,
) -> None:
    try:
        import onnx
        import onnxruntime as ort
    except ImportError as exc:
        raise SystemExit(
            "Missing export dependencies. Install with: "
            "uv pip install --python .venv/bin/python onnx onnxscript onnxruntime"
        ) from exc

    resolved_size = image_size
    if resolved_size is None and checkpoint_path is not None:
        ckpt_meta = torch.load(checkpoint_path, map_location="cpu", weights_only=True)
        if isinstance(ckpt_meta, dict) and "image_size" in ckpt_meta:
            resolved_size = int(ckpt_meta["image_size"])
    resolved_size = resolved_size or 224

    output_path.parent.mkdir(parents=True, exist_ok=True)
    model = MobileNetV3Embedder(checkpoint_path=checkpoint_path).eval()
    rng = np.random.default_rng(7)
    dummy = torch.from_numpy(rng.standard_normal((2, 3, resolved_size, resolved_size)).astype(np.float32))
    batch_dim = torch.export.Dim("batch", min=1, max=16)

    raw_export_path = output_path.with_suffix(".fp32.onnx") if quantize_int8 else output_path
    print(f"Exporting MobileNetV3-Large embedder ({resolved_size}x{resolved_size}, dynamic batch) to {raw_export_path} ...")
    with torch.inference_mode():
        torch.onnx.export(
            model,
            (dummy,),
            str(raw_export_path),
            export_params=True,
            opset_version=18,
            do_constant_folding=True,
            input_names=["image"],
            output_names=["embedding"],
            dynamic_shapes={"image": {0: batch_dim}},
            dynamo=True,
        )

    # Inline any external data so Android assets only needs one single .onnx file.
    proto = onnx.load(str(raw_export_path), load_external_data=True)
    onnx.save_model(proto, str(raw_export_path), save_as_external_data=False)
    data_sidecar = Path(f"{raw_export_path}.data")
    if data_sidecar.exists():
        data_sidecar.unlink()

    if quantize_int8:
        from onnxruntime.quantization import QuantType, quantize_dynamic

        print(f"Applying dynamic INT8 weight quantization -> {output_path} ...")
        quantize_dynamic(
            model_input=str(raw_export_path),
            model_output=str(output_path),
            weight_type=QuantType.QUInt8,
        )
        raw_export_path.unlink(missing_ok=True)
    elif fp16_weights:
        n_cast = _compress_weights_fp16(output_path)
        print(f"Compressed {n_cast} FP32 weight tensors to FP16 storage -> {output_path}")

    # Verify numerical parity between PyTorch and ONNX Runtime for BOTH batch=1 and batch=4 (Android 4-rot TTA).
    session = ort.InferenceSession(str(output_path), providers=["CPUExecutionProvider"])
    min_cosine = 0.985 if quantize_int8 else 0.9999
    size_mb = output_path.stat().st_size / (1024 * 1024)
    for test_bs in (1, 4):
        test_in = torch.from_numpy(rng.standard_normal((test_bs, 3, resolved_size, resolved_size)).astype(np.float32))
        with torch.inference_mode():
            pt_out = model(test_in).numpy()
        ort_out = session.run(["embedding"], {"image": test_in.numpy()})[0]
        max_diff = float(np.max(np.abs(pt_out - ort_out)))
        cosine = float(np.min(np.sum(pt_out * ort_out, axis=1)))
        print(
            f"Export verified (batch={test_bs}): shape={ort_out.shape}, size={size_mb:.2f} MB, "
            f"max_diff={max_diff:.2e}, min_cosine={cosine:.6f}"
        )
        if cosine < min_cosine:
            raise SystemExit(f"Verification failed (batch={test_bs}): max_diff={max_diff}, cosine={cosine} < {min_cosine}")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=DEFAULT_OUTPUT)
    parser.add_argument(
        "--checkpoint",
        type=Path,
        default=None,
        help="Optional fine-tuned .pt checkpoint produced by train_pill_embedder.py",
    )
    parser.add_argument(
        "--image-size",
        type=int,
        default=None,
        help="Input square image size (auto-read from checkpoint metadata, defaults to 224)",
    )
    parser.add_argument(
        "--quantize",
        action="store_true",
        help="Apply dynamic INT8 weight quantization to shrink APK asset size (~11.7 MB -> ~3.3 MB)",
    )
    parser.add_argument(
        "--fp16-weights",
        action="store_true",
        help="Store large FP32 weights as FP16 (halves file size with ~1.000000 cosine parity and full FP32 CPU speed)",
    )
    args = parser.parse_args()
    export_model(
        args.output,
        quantize_int8=args.quantize,
        fp16_weights=args.fp16_weights,
        checkpoint_path=args.checkpoint,
        image_size=args.image_size,
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
