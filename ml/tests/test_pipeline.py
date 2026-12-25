"""Unit and integration tests for the BlindVision / MedAssist ML baseline."""

from __future__ import annotations

import contextlib
import io
import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

import numpy as np
import torch
from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
if str(ROOT) not in sys.path:
    sys.path.insert(0, str(ROOT))

import evaluate
import image_utils
import label_reading
import pill_matching


def _make_pill_image(
    path: Path,
    *,
    bg_color: tuple[int, int, int],
    pill_color: tuple[int, int, int],
    center: tuple[int, int] = (160, 160),
    radius_xy: tuple[int, int] = (45, 45),
    size: tuple[int, int] = (320, 320),
    add_imprint: str | None = None,
) -> Path:
    rng = np.random.default_rng(42)
    arr = np.full((size[1], size[0], 3), bg_color, dtype=np.int16)
    # Mild realistic surface texture.
    noise = rng.integers(-6, 7, size=arr.shape, dtype=np.int16)
    arr = np.clip(arr + noise, 0, 255).astype(np.uint8)
    img = Image.fromarray(arr, mode="RGB")
    draw = ImageDraw.Draw(img)
    cx, cy = center
    rx, ry = radius_xy
    # Subtle drop shadow.
    draw.ellipse(
        [cx - rx + 4, cy - ry + 5, cx + rx + 4, cy + ry + 5],
        fill=tuple(max(0, c - 35) for c in bg_color),
    )
    draw.ellipse([cx - rx, cy - ry, cx + rx, cy + ry], fill=pill_color)
    if add_imprint:
        draw.text((cx - 10, cy - 6), add_imprint, fill=(60, 60, 60))
    img.save(path)
    return path


class _DummyEmbeddingModel(torch.nn.Module):
    """Deterministic lightweight offline feature extractor for fast tests."""

    def forward(self, x: torch.Tensor) -> torch.Tensor:
        # Pool 4x4 RGB spatial grid -> 48-d descriptor sensitive to object appearance.
        pooled = torch.nn.functional.adaptive_avg_pool2d(x, (4, 4))
        return pooled.flatten(start_dim=1)


def _dummy_transform(image: Image.Image) -> torch.Tensor:
    resized = image.resize((64, 64), Image.Resampling.BILINEAR)
    arr = np.asarray(resized, dtype=np.float32) / 255.0
    return torch.from_numpy(arr).permute(2, 0, 1)


class TestImageUtils(unittest.TestCase):
    def test_load_image_applies_exif_orientation(self):
        with tempfile.TemporaryDirectory() as tmp:
            img_path = Path(tmp) / "rotated.jpg"
            img = Image.new("RGB", (80, 40), color=(200, 100, 50))
            exif = img.getexif()
            exif[274] = 6  # Orientation: rotate 90° CW -> becomes 40x80
            img.save(img_path, exif=exif)

            loaded = image_utils.load_image(img_path)
            self.assertEqual(loaded.size, (40, 80))

    def test_load_image_errors_on_missing_and_corrupt(self):
        with tempfile.TemporaryDirectory() as tmp:
            missing = Path(tmp) / "missing.jpg"
            with self.assertRaises(FileNotFoundError):
                image_utils.load_image(missing)

            corrupt = Path(tmp) / "corrupt.jpg"
            corrupt.write_bytes(b"not an image")
            with self.assertRaises(ValueError):
                image_utils.load_image(corrupt)

    def test_assess_image_quality_warnings(self):
        # Sharp checkerboard -> no warnings.
        checker = np.indices((200, 200)).sum(axis=0) % 2 * 140 + 50
        sharp_img = Image.fromarray(np.stack([checker] * 3, axis=-1).astype(np.uint8))
        q_sharp = image_utils.assess_image_quality(sharp_img)
        self.assertEqual(q_sharp["warnings"], [])

        # Blurry + dark image -> warns on both blur and darkness.
        dark_img = Image.new("RGB", (200, 200), color=(20, 20, 20))
        q_dark = image_utils.assess_image_quality(dark_img)
        joined = " ".join(q_dark["warnings"]).lower()
        self.assertIn("blurry", joined)
        self.assertIn("dark", joined)

        # Glare image -> warns on glare/overexposed.
        glare_img = Image.new("RGB", (200, 200), color=(253, 253, 253))
        q_glare = image_utils.assess_image_quality(glare_img)
        joined_glare = " ".join(q_glare["warnings"]).lower()
        self.assertIn("glare", joined_glare)

    def test_crop_pill_finds_off_center_pill(self):
        with tempfile.TemporaryDirectory() as tmp:
            p = _make_pill_image(
                Path(tmp) / "offcenter.png",
                bg_color=(120, 95, 70),
                pill_color=(245, 220, 60),
                center=(245, 90),
                radius_xy=(32, 24),
                size=(360, 360),
            )
            img = image_utils.load_image(p)
            cropped, info = image_utils.crop_pill(img)
            self.assertTrue(info["cropped"])
            x1, y1, x2, y2 = info["bbox"]
            # The off-center pill center (245, 90) must lie cleanly inside the crop box.
            self.assertTrue(x1 < 245 < x2)
            self.assertTrue(y1 < 90 < y2)
            self.assertLess(cropped.size[0], img.size[0])

    def test_crop_pill_fallback_on_blank_image(self):
        blank = Image.new("RGB", (240, 240), color=(150, 150, 150))
        cropped, info = image_utils.crop_pill(blank)
        self.assertFalse(info["cropped"])
        self.assertEqual(cropped.size, blank.size)

    def test_crop_pill_full_masks_background_and_returns_fg_mask(self):
        with tempfile.TemporaryDirectory() as tmp:
            p = _make_pill_image(
                Path(tmp) / "yellow_on_blue.png",
                bg_color=(30, 80, 200),
                pill_color=(245, 215, 45),
                center=(160, 160),
                radius_xy=(35, 22),
                size=(320, 320),
            )
            img = image_utils.load_image(p)
            unmasked, masked, fg_mask, info = image_utils.crop_pill_full(img)
            self.assertTrue(info["cropped"])
            self.assertEqual(unmasked.size, masked.size)
            self.assertIsNotNone(fg_mask)
            self.assertEqual(fg_mask.shape, (96, 96))
            # Corner pixel of masked crop must be replaced with ImageNet neutral gray.
            self.assertEqual(masked.getpixel((0, 0)), image_utils.NEUTRAL_BG_RGB)

    def test_color_histogram_discriminates_colors(self):
        yellow1 = Image.new("RGB", (128, 128), color=(240, 215, 50))
        yellow2 = Image.new("RGB", (128, 128), color=(235, 210, 55))
        blue = Image.new("RGB", (128, 128), color=(45, 110, 230))

        h_y1 = image_utils.extract_color_histogram(yellow1)
        h_y2 = image_utils.extract_color_histogram(yellow2)
        h_b = image_utils.extract_color_histogram(blue)

        self.assertGreater(float(np.dot(h_y1, h_y2)), 0.90)
        self.assertLess(float(np.dot(h_y1, h_b)), 0.10)


class TestLabelReading(unittest.TestCase):
    def test_parse_languages(self):
        self.assertEqual(label_reading.parse_languages("en, ch_sim , "), ["en", "ch_sim"])
        with self.assertRaises(ValueError):
            label_reading.parse_languages(" , ")

    def test_extract_label_hints(self):
        records = [
            {"text": "IBUPROFEN 200 mg TABLETS", "confidence": 0.95, "bbox": [0, 0, 100, 20]},
            {"text": "Take 1 tablet every 8 hours with food", "confidence": 0.90, "bbox": [0, 30, 100, 50]},
            {"text": "EXP 12/2027 LOT AB123", "confidence": 0.88, "bbox": [0, 60, 100, 80]},
        ]
        hints = label_reading.extract_label_hints(records)
        self.assertEqual(hints["dosages"], ["200 mg"])
        self.assertTrue(any("take 1 tablet" in t.lower() for t in hints["timing_or_frequency"]))
        self.assertTrue(any("every 8 hours" in t.lower() for t in hints["timing_or_frequency"]))
        self.assertEqual(len(hints["expiry_or_lot"]), 2)

    def test_auto_rotate_picks_upright_orientation(self):
        class MockReader:
            def readtext(self, bgr, detail=1, paragraph=False):
                # Pretend the label is only readable when rotated 90° CW (width > height -> height > width).
                h, w = bgr.shape[:2]
                if h > w:
                    return [
                        ([[10, 40], [180, 40], [180, 60], [10, 60]], "Take 1 tablet daily", 0.92),
                        ([[10, 10], [160, 10], [160, 30], [10, 30]], "AMOXICILLIN 500 mg", 0.95),
                    ]
                return [([[0, 0], [10, 0], [10, 10], [0, 10]], "x", 0.2)]

        with tempfile.TemporaryDirectory() as tmp:
            img_path = Path(tmp) / "sideways_label.png"
            Image.new("RGB", (200, 100), color=(220, 220, 220)).save(img_path)

            res = label_reading.read_label(img_path, MockReader(), auto_rotate=True)
            self.assertEqual(res["rotation_degrees"], 90)
            # Lines should be sorted top-to-bottom (y=10 before y=40).
            self.assertEqual(res["lines"][0]["text"], "AMOXICILLIN 500 mg")
            self.assertEqual(res["lines"][1]["text"], "Take 1 tablet daily")
            self.assertEqual(res["unverified_hints"]["dosages"], ["500 mg"])

    def test_cli_json_is_strictly_valid(self):
        class MockReader:
            def readtext(self, bgr, detail=1, paragraph=False):
                return [
                    ([[5, 5], [150, 5], [150, 25], [5, 25]], "ASPIRIN 81 mg", 0.91),
                    ([[5, 35], [150, 35], [150, 55], [5, 55]], "Once daily", 0.89),
                ]

        with tempfile.TemporaryDirectory() as tmp:
            img_path = Path(tmp) / "label.png"
            Image.new("RGB", (200, 120), color=(200, 200, 200)).save(img_path)

            stdout_buf, stderr_buf = io.StringIO(), io.StringIO()
            with mock.patch.object(label_reading, "create_reader", return_value=MockReader()):
                with contextlib.redirect_stdout(stdout_buf), contextlib.redirect_stderr(stderr_buf):
                    rc = label_reading.main([str(img_path), "--json"])

            self.assertEqual(rc, 0)
            parsed = json.loads(stdout_buf.getvalue())
            self.assertEqual(parsed["lines"][0]["text"], "ASPIRIN 81 mg")
            self.assertIn("disclaimer", parsed)
            self.assertIn("not a dosing", stderr_buf.getvalue().lower())


class TestPillMatching(unittest.TestCase):
    def setUp(self):
        self.matcher = pill_matching.PillMatcher(
            model=_DummyEmbeddingModel(),
            transform=_dummy_transform,
        )

    def test_sanitize_name(self):
        self.assertEqual(pill_matching.sanitize_name("Vitamin C 500mg"), "vitamin_c_500mg")
        for bad in ("", "   ", "../etc/passwd", "a/b", "a\\b", "..."):
            with self.assertRaises(ValueError):
                pill_matching.sanitize_name(bad)

    def test_enroll_append_overwrite_list_remove(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            gallery = root / "gallery"
            p1 = _make_pill_image(root / "p1.png", bg_color=(90, 90, 90), pill_color=(240, 210, 40))
            p2 = _make_pill_image(root / "p2.png", bg_color=(110, 110, 110), pill_color=(240, 210, 40))

            s1 = self.matcher.enroll("Vitamin D", [p1], gallery)
            self.assertEqual(s1["total_images"], 1)

            # Re-enroll without flags must fail instead of silently overwriting.
            with self.assertRaises(FileExistsError):
                self.matcher.enroll("Vitamin D", [p2], gallery)

            # Append increases view count to 2.
            s2 = self.matcher.enroll("Vitamin D", [p2], gallery, append=True)
            self.assertEqual(s2["total_images"], 2)

            entries = pill_matching.list_gallery(gallery)
            self.assertEqual(len(entries), 1)
            self.assertEqual(entries[0]["views"], 2)

            # Overwrite replaces back to 1.
            s3 = self.matcher.enroll("Vitamin D", [p1], gallery, overwrite=True)
            self.assertEqual(s3["total_images"], 1)

            pill_matching.remove_from_gallery("Vitamin D", gallery)
            self.assertEqual(pill_matching.list_gallery(gallery), [])

    def test_match_handles_background_change_and_unknown_rejection(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            gallery = root / "gallery"

            # Enroll yellow pill on dark wood and blue pill on light surface.
            y_enroll = _make_pill_image(
                root / "yellow_wood.png",
                bg_color=(75, 55, 40),
                pill_color=(245, 215, 45),
                center=(160, 160),
                radius_xy=(38, 38),
            )
            b_enroll = _make_pill_image(
                root / "blue_white.png",
                bg_color=(230, 230, 230),
                pill_color=(40, 115, 235),
                center=(160, 160),
                radius_xy=(38, 38),
            )
            self.matcher.enroll("yellow_tablet", [y_enroll], gallery)
            self.matcher.enroll("blue_tablet", [b_enroll], gallery)

            # Query: off-center yellow pill on a WHITE background (same bg as blue_tablet!).
            y_query = _make_pill_image(
                root / "yellow_on_white.png",
                bg_color=(235, 235, 235),
                pill_color=(242, 212, 48),
                center=(240, 100),
                radius_xy=(34, 34),
            )
            res = self.matcher.match(y_query, gallery, threshold=0.72, min_margin=0.04)
            self.assertTrue(res["crop"]["cropped"])
            self.assertEqual(res["status"], "match")
            self.assertEqual(res["predicted_name"], "yellow_tablet")

            # Query: completely different green/dark pill should be rejected as no_match.
            unknown_query = _make_pill_image(
                root / "green_unknown.png",
                bg_color=(220, 220, 220),
                pill_color=(35, 165, 65),
                center=(150, 180),
                radius_xy=(35, 22),
            )
            res_unk = self.matcher.match(unknown_query, gallery, threshold=0.80, min_margin=0.04)
            self.assertIn(res_unk["status"], {"no_match", "uncertain"})
            self.assertIsNone(res_unk["predicted_name"])

    def test_match_uncertain_when_margin_small(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            gallery = root / "gallery"
            p1 = _make_pill_image(root / "a.png", bg_color=(100, 100, 100), pill_color=(230, 230, 230))
            p2 = _make_pill_image(root / "b.png", bg_color=(100, 100, 100), pill_color=(232, 232, 232))
            self.matcher.enroll("white_a", [p1], gallery)
            self.matcher.enroll("white_b", [p2], gallery)

            res = self.matcher.match(p1, gallery, threshold=0.70, min_margin=0.05)
            self.assertEqual(res["status"], "uncertain")
            self.assertIsNone(res["predicted_name"])

    def test_decide_match_enforces_neural_color_and_shape_gates(self):
        low_neural = [
            {"name": "a", "similarity": 0.72, "embedding_similarity": 0.35, "color_similarity": 0.95, "shape_similarity": 0.95},
            {"name": "b", "similarity": 0.40, "embedding_similarity": 0.20, "color_similarity": 0.50, "shape_similarity": 0.80},
        ]
        st, pred, _ = pill_matching.decide_match(low_neural)
        self.assertEqual(st, "no_match")
        self.assertIsNone(pred)

        bad_shape = [
            {"name": "a", "similarity": 0.75, "embedding_similarity": 0.80, "color_similarity": 0.90, "shape_similarity": 0.60},
            {"name": "b", "similarity": 0.50, "embedding_similarity": 0.40, "color_similarity": 0.50, "shape_similarity": 0.80},
        ]
        st_shp, pred_shp, _ = pill_matching.decide_match(bad_shape)
        self.assertEqual(st_shp, "uncertain")
        self.assertIsNone(pred_shp)

        # evaluate._score_decision must enforce the exact same gates.
        self.assertEqual(evaluate._score_decision(low_neural, 0.66, 0.05), ("no_match", None))
        self.assertEqual(evaluate._score_decision(bad_shape, 0.66, 0.05), ("uncertain", None))

    def test_single_pill_gallery_requires_stricter_threshold(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            gallery = root / "gallery"
            p1 = _make_pill_image(root / "white_a.png", bg_color=(100, 100, 100), pill_color=(235, 235, 235))
            # Slightly different off-white oval tablet that might score in [0.72, 0.84).
            p2 = _make_pill_image(
                root / "cream_b.png",
                bg_color=(100, 100, 100),
                pill_color=(225, 210, 170),
                radius_xy=(48, 28),
            )
            self.matcher.enroll("white_a", [p1], gallery)

            # Same photo passes the strict single-pill threshold.
            res_same = self.matcher.match(p1, gallery, threshold=0.72, single_pill_threshold=0.84)
            self.assertEqual(res_same["status"], "match")

            # Moderate-similarity different pill must never be accepted as a confident match.
            res_diff = self.matcher.match(p2, gallery, threshold=0.50, single_pill_threshold=0.99)
            self.assertEqual(res_diff["status"], "uncertain")
            self.assertIsNone(res_diff["predicted_name"])

    def test_backward_compatible_with_v1_gallery(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            gallery = root / "gallery"
            gallery.mkdir()
            p1 = _make_pill_image(root / "p1.png", bg_color=(90, 90, 90), pill_color=(240, 200, 50))
            feat = self.matcher.extract_features(p1)
            # Legacy v1 format had only 'name' and 'vectors'.
            torch.save({"name": "legacy_pill", "vectors": feat["embedding"].unsqueeze(0)}, gallery / "legacy_pill.pt")

            res = self.matcher.match(p1, gallery)
            self.assertEqual(res["status"], "match")
            self.assertEqual(res["predicted_name"], "legacy_pill")
            self.assertIsNone(res["nearest"][0]["color_similarity"])

    def test_cli_match_outputs_strict_valid_json(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            gallery = root / "gallery"
            p1 = _make_pill_image(root / "p1.png", bg_color=(80, 80, 80), pill_color=(245, 215, 45))
            self.matcher.enroll("vitamin_a", [p1], gallery)

            stdout_buf, stderr_buf = io.StringIO(), io.StringIO()
            with mock.patch.object(pill_matching, "PillMatcher", return_value=self.matcher):
                with contextlib.redirect_stdout(stdout_buf), contextlib.redirect_stderr(stderr_buf):
                    rc = pill_matching.main(["match", str(p1), "--gallery", str(gallery)])

            self.assertEqual(rc, 0)
            parsed = json.loads(stdout_buf.getvalue())
            self.assertEqual(parsed["predicted_name"], "vitamin_a")
            self.assertIn("experimental visual score", stderr_buf.getvalue().lower())


class TestEvaluate(unittest.TestCase):
    def test_evaluate_pills_and_markdown_report(self):
        matcher = pill_matching.PillMatcher(
            model=_DummyEmbeddingModel(),
            transform=_dummy_transform,
        )
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            enroll_dir = root / "enroll"
            test_dir = root / "test"
            (enroll_dir / "yellow").mkdir(parents=True)
            (enroll_dir / "blue").mkdir(parents=True)
            (test_dir / "yellow").mkdir(parents=True)
            (test_dir / "blue").mkdir(parents=True)
            (test_dir / "_unknown").mkdir(parents=True)

            _make_pill_image(enroll_dir / "yellow" / "e1.png", bg_color=(80, 60, 50), pill_color=(245, 215, 45))
            _make_pill_image(enroll_dir / "blue" / "e1.png", bg_color=(220, 220, 220), pill_color=(40, 110, 235))
            _make_pill_image(test_dir / "yellow" / "t1.png", bg_color=(230, 230, 230), pill_color=(242, 212, 48))
            _make_pill_image(test_dir / "blue" / "t1.png", bg_color=(70, 70, 70), pill_color=(42, 115, 230))
            _make_pill_image(test_dir / "_unknown" / "u1.png", bg_color=(150, 150, 150), pill_color=(30, 170, 60))

            report = evaluate.evaluate_pills(
                enroll_dir, test_dir, matcher, threshold=0.78, min_margin=0.04
            )
            self.assertEqual(report["enrolled_classes"], 2)
            self.assertEqual(report["known_test_images"], 2)
            self.assertEqual(report["unknown_test_images"], 1)
            self.assertEqual(report["metrics"]["closed_set_top1_accuracy"], 1.0)
            self.assertEqual(report["metrics"]["false_accept_rate"], 0.0)
            self.assertGreater(len(report["threshold_sweep"]), 5)

            md = evaluate.format_pill_report_markdown(report)
            self.assertIn("# Pill Matching Evaluation Report", md)
            self.assertIn("Threshold Sweep", md)

    def test_evaluate_labels_manifest(self):
        class MockReader:
            def readtext(self, bgr, detail=1, paragraph=False):
                return [
                    ([[0, 0], [100, 0], [100, 20], [0, 20]], "IBUPROFEN 200 mg", 0.94),
                    ([[0, 30], [100, 30], [100, 50], [0, 50]], "Take twice daily", 0.90),
                ]

        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            img = root / "l1.png"
            Image.new("RGB", (180, 100), color=(210, 210, 210)).save(img)
            manifest = root / "manifest.json"
            manifest.write_text(
                json.dumps([{"image": "l1.png", "expected_terms": ["ibuprofen", "200 mg", "500 mg"]}]),
                encoding="utf-8",
            )

            report = evaluate.evaluate_labels(manifest, MockReader())
            self.assertEqual(report["total_images"], 1)
            self.assertAlmostEqual(report["micro_term_recall"], 2 / 3, places=3)
            self.assertEqual(report["results"][0]["missed_terms"], ["500 mg"])


if __name__ == "__main__":
    unittest.main()
