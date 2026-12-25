#!/usr/bin/env python3
"""Download a balanced, high-diversity subset of the official CURE pill dataset from Google Drive.

Fetches up to `--max-per-class` real-world photos per pill class across all CURE pill folders
(default: 12 photos/class across all classes -> ~1,800-2,300 real unconstrained phone photos)
into `data/raw/cure/<class_id>/` without hitting Google Drive's folder-zip quota limits.
"""

from __future__ import annotations

import argparse
import concurrent.futures
import re
from pathlib import Path

import requests

CURE_PILL_IMAGES_FOLDER_ID = "1SIMocIZr5LKU1_LGqDClxWMBVK4fYVl8"
ENTRY_RE = re.compile(r'id="entry-([^"]+)".*?flip-entry-title">([^<]+)', re.S)


def list_drive_folder(session: requests.Session, folder_id: str) -> list[tuple[str, str]]:
    url = f"https://drive.google.com/embeddedfolderview?id={folder_id}"
    resp = session.get(url, timeout=20)
    resp.raise_for_status()
    return ENTRY_RE.findall(resp.text)


def download_drive_file(session: requests.Session, file_id: str, dest: Path) -> bool:
    if dest.is_file() and dest.stat().st_size > 1024:
        return True
    dest.parent.mkdir(parents=True, exist_ok=True)
    url = f"https://drive.google.com/uc?export=download&id={file_id}"
    try:
        resp = session.get(url, timeout=30, stream=True)
        resp.raise_for_status()
        ct = resp.headers.get("Content-Type", "").lower()
        if "text/html" in ct:
            return False
        tmp = dest.with_suffix(dest.suffix + ".tmp")
        with tmp.open("wb") as f:
            for chunk in resp.iter_content(chunk_size=65536):
                if chunk:
                    f.write(chunk)
        if tmp.stat().st_size < 1024:
            tmp.unlink(missing_ok=True)
            return False
        tmp.rename(dest)
        return True
    except Exception:
        return False


def collect_images_in_class(
    session: requests.Session,
    folder_id: str,
    max_images: int,
    depth: int = 0,
    prefix: str = "",
) -> list[tuple[str, str]]:
    if depth > 3:
        return []
    entries = list_drive_folder(session, folder_id)
    images: list[tuple[str, str]] = []
    subfolders: list[tuple[str, str]] = []
    for fid, name in entries:
        lower = name.lower()
        if lower.endswith((".jpg", ".jpeg", ".png", ".webp", ".bmp")):
            images.append((fid, f"{prefix}{name}"))
        elif "." not in name:
            subfolders.append((fid, name))

    if images:
        if len(images) > max_images:
            step = max(1, len(images) // max_images)
            images = images[::step][:max_images]
        return images[:max_images]

    if subfolders:
        # Allocate budget evenly across top/bottom and Customer/Reference buckets (favoring Customer slightly).
        per_sub = max(2, (max_images + len(subfolders) - 1) // len(subfolders))
        for sf_id, sf_name in subfolders:
            sub_budget = per_sub if sf_name.lower() != "reference" else max(1, per_sub // 2)
            images.extend(
                collect_images_in_class(
                    session,
                    sf_id,
                    sub_budget,
                    depth=depth + 1,
                    prefix=f"{prefix}{sf_name}_",
                )
            )
    return images[:max_images]


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--output", type=Path, default=Path("data/raw/cure"))
    parser.add_argument("--max-classes", type=int, default=196)
    parser.add_argument("--max-per-class", type=int, default=12)
    parser.add_argument("--workers", type=int, default=8)
    args = parser.parse_args()

    session = requests.Session()
    session.headers["User-Agent"] = "Mozilla/5.0"

    classes = list_drive_folder(session, CURE_PILL_IMAGES_FOLDER_ID)
    print(f"Found {len(classes)} CURE pill classes in Google Drive")
    classes = classes[: args.max_classes]

    tasks: list[tuple[str, str, Path]] = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as pool:
        futs = {
            pool.submit(collect_images_in_class, requests.Session(), fid, args.max_per_class): name
            for fid, name in classes
        }
        for fut in concurrent.futures.as_completed(futs):
            cls_name = futs[fut]
            try:
                imgs = fut.result()
                for img_id, img_name in imgs:
                    safe_name = re.sub(r"[^a-zA-Z0-9_.-]+", "_", img_name)
                    tasks.append((cls_name, img_id, args.output / cls_name / safe_name))
            except Exception as exc:
                print(f"[warn] Could not list class {cls_name}: {exc}")

    print(f"Downloading {len(tasks)} diverse CURE images across {len(classes)} classes -> {args.output}")
    ok = 0
    failed = 0
    with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as pool:
        futs = [pool.submit(download_drive_file, requests.Session(), img_id, dest) for _, img_id, dest in tasks]
        for i, fut in enumerate(concurrent.futures.as_completed(futs), 1):
            if fut.result():
                ok += 1
            else:
                failed += 1
            if i % 200 == 0 or i == len(tasks):
                print(f"  Progress: {i}/{len(tasks)} (ok={ok}, failed={failed})")

    print(f"CURE download complete: {ok} images saved to {args.output} (failed={failed})")
    return 0 if ok > 0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
