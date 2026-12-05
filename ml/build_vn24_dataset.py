"""Assemble, remap, deduplicate, and split the VN-24 YOLO dataset for CookFromHome AI.

Works both locally and inside Kaggle Notebooks.

Examples:
    # 1) Download from Roboflow + merge + dedup + split:
    ROBOFLOW_API_KEY=... python ml/build_vn24_dataset.py --download --output ml/data_vn24

    # 2) Merge already-downloaded Roboflow YOLO exports placed in ml/raw_datasets/<source_name>/:
    python ml/build_vn24_dataset.py --raw-dir ml/raw_datasets --output ml/data_vn24
"""

from __future__ import annotations

import argparse
import collections
import hashlib
import json
import os
import random
import re
import shutil
from pathlib import Path
from typing import Any

import yaml
from PIL import Image, ImageOps

IMAGE_EXTS = {".jpg", ".jpeg", ".png", ".webp", ".bmp"}
RF_AUG_RE = re.compile(r"(_jpg|_jpeg|_png)\.rf\.[0-9a-fA-F]+$")


def norm_label(name: str) -> str:
    s = name.strip().lower()
    s = re.sub(r"[^a-z0-9]+", "_", s)
    return s.strip("_")


def compute_sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def compute_dhash(path: Path, hash_size: int = 8) -> int | None:
    """Compute a 64-bit difference hash (dHash) using only Pillow."""
    try:
        with Image.open(path) as img:
            img = ImageOps.exif_transpose(img).convert("L").resize(
                (hash_size + 1, hash_size), Image.Resampling.LANCZOS
            )
            pixels = list(img.getdata())
        bits = 0
        for row in range(hash_size):
            row_start = row * (hash_size + 1)
            for col in range(hash_size):
                bits = (bits << 1) | (1 if pixels[row_start + col] > pixels[row_start + col + 1] else 0)
        return bits
    except Exception:
        return None


def hamming_distance(a: int, b: int) -> int:
    return (a ^ b).bit_count()


def load_ontology(path: Path) -> tuple[dict[int, str], dict[str, int], dict[str, str], list[dict[str, Any]]]:
    cfg = yaml.safe_load(path.read_text(encoding="utf-8"))
    id_to_key = {int(k): v["key"] for k, v in cfg["classes"].items()}
    key_to_id = {v: k for k, v in id_to_key.items()}
    alias_to_key: dict[str, str] = {}
    for canonical_key, alias_list in cfg["aliases"].items():
        if canonical_key not in key_to_id:
            raise ValueError(f"Alias references unknown canonical key: {canonical_key}")
        alias_to_key[norm_label(canonical_key)] = canonical_key
        for a in alias_list:
            alias_to_key[norm_label(a)] = canonical_key
    return id_to_key, key_to_id, alias_to_key, cfg.get("sources", [])


def download_one_source(rf: Any, src: dict[str, Any], raw_dir: Path) -> Path:
    raw_dir.mkdir(parents=True, exist_ok=True)
    target_dir = raw_dir / src["name"]
    if target_dir.exists() and (target_dir / "data.yaml").exists():
        print(f"[download] Skip existing: {src['name']} -> {target_dir}")
        return target_dir
    print(f"[download] Fetching {src['workspace']}/{src['project']} v{src['version']}...")
    project = rf.workspace(src["workspace"]).project(src["project"])
    try:
        version = project.version(src["version"])
    except Exception as exc:
        avail = project.versions()
        if not avail:
            raise RuntimeError(f"No available versions for {src['workspace']}/{src['project']}") from exc
        version = avail[0]
        print(f"[download] Requested v{src['version']} unavailable ({exc}); falling back to latest version {version.version}")
    dataset = version.download("yolov8", location=str(target_dir))
    print(f"[download] Saved to {dataset.location}")
    return target_dir


def download_sources(sources: list[dict[str, Any]], raw_dir: Path, api_key: str) -> None:
    from roboflow import Roboflow

    rf = Roboflow(api_key=api_key)
    for src in sources:
        download_one_source(rf, src, raw_dir)


def parse_source_names(data_yaml: Path) -> dict[int, str]:
    data = yaml.safe_load(data_yaml.read_text(encoding="utf-8"))
    names = data.get("names", {})
    if isinstance(names, list):
        return {i: str(n) for i, n in enumerate(names)}
    return {int(k): str(v) for k, v in names.items()}


def iter_yolo_pairs(source_dir: Path) -> list[tuple[Path, Path]]:
    pairs: list[tuple[Path, Path]] = []
    for img_path in sorted(source_dir.rglob("*")):
        if img_path.suffix.lower() not in IMAGE_EXTS:
            continue
        # Roboflow standard layout: <split>/images/<file>.jpg -> <split>/labels/<file>.txt
        parts = list(img_path.parts)
        lbl_path = None
        if "images" in parts:
            idx = len(parts) - 1 - parts[::-1].index("images")
            lbl_parts = parts[:idx] + ["labels"] + parts[idx + 1 :]
            lbl_path = Path(*lbl_parts).with_suffix(".txt")
        if lbl_path is None or not lbl_path.is_file():
            alt = img_path.with_suffix(".txt")
            if alt.is_file():
                lbl_path = alt
        if lbl_path and lbl_path.is_file():
            pairs.append((img_path, lbl_path))
    return pairs


def remap_label_file(
    lbl_path: Path,
    src_id_to_target_id: dict[int, int],
) -> list[tuple[int, float, float, float, float]]:
    boxes: list[tuple[int, float, float, float, float]] = []
    for raw_line in lbl_path.read_text(encoding="utf-8", errors="ignore").splitlines():
        parts = raw_line.strip().split()
        if len(parts) < 5:
            continue
        try:
            src_cls = int(float(parts[0]))
        except ValueError:
            continue
        if src_cls not in src_id_to_target_id:
            continue
        target_cls = src_id_to_target_id[src_cls]
        # Handle both standard bbox (5 cols) and polygon segmentation (>5 cols -> convert to bbox)
        coords = [float(x) for x in parts[1:]]
        if len(coords) == 4:
            cx, cy, w, h = coords
        elif len(coords) >= 6 and len(coords) % 2 == 0:
            xs = coords[0::2]
            ys = coords[1::2]
            x1, x2 = max(0.0, min(xs)), min(1.0, max(xs))
            y1, y2 = max(0.0, min(ys)), min(1.0, max(ys))
            w, h = x2 - x1, y2 - y1
            cx, cy = x1 + w / 2.0, y1 + h / 2.0
        else:
            continue
        # Clip & validate
        cx = min(max(cx, 0.0), 1.0)
        cy = min(max(cy, 0.0), 1.0)
        w = min(max(w, 0.0), 1.0)
        h = min(max(h, 0.0), 1.0)
        if w < 0.005 or h < 0.005:
            continue
        boxes.append((target_cls, cx, cy, w, h))
    return boxes


def build_dataset(
    ontology_path: Path,
    raw_dir: Path,
    output_dir: Path,
    seed: int = 42,
    val_ratio: float = 0.10,
    test_ratio: float = 0.10,
    dhash_threshold: int = 4,
    dedup_rf_aug: bool = True,
    max_per_class_override: int | None = None,
    stream_download_api_key: str = "",
    cleanup_raw: bool = False,
) -> dict[str, Any]:
    id_to_key, key_to_id, alias_to_key, sources = load_ontology(ontology_path)
    rng = random.Random(seed)

    rf = None
    if stream_download_api_key:
        from roboflow import Roboflow
        rf = Roboflow(api_key=stream_download_api_key)

    if output_dir.exists():
        shutil.rmtree(output_dir)
    staging_dir = output_dir / "_staging"
    staging_dir.mkdir(parents=True, exist_ok=True)

    seen_sha256: set[str] = set()
    seen_dhashes: list[int] = []
    seen_rf_stems: set[tuple[str, str]] = set()

    records: list[dict[str, Any]] = []
    stats: dict[str, Any] = {
        "ontology_classes": len(id_to_key),
        "sources": {},
        "duplicates_removed": {"sha256": 0, "dhash": 0, "rf_augmented_copy": 0},
        "skipped_no_valid_boxes": 0,
        "skipped_cap": 0,
        "unmapped_source_classes": {},
    }

    # Process sources in priority order (streaming download + immediate staging + optional cleanup)
    for src in sorted(sources, key=lambda s: s.get("priority", 99)):
        sname = src["name"]
        if rf is not None:
            try:
                download_one_source(rf, src, raw_dir)
            except Exception as exc:
                print(f"[warn] Download failed for {sname}: {exc} (skipping)")
                continue

        sdir = raw_dir / sname
        data_yaml = sdir / "data.yaml"
        if not data_yaml.is_file():
            print(f"[warn] Source folder not found or missing data.yaml: {sdir} (skipping)")
            continue

        src_names = parse_source_names(data_yaml)
        allowed_keys = set(src.get("only_target_keys") or id_to_key.values())
        src_id_to_target_id: dict[int, int] = {}
        unmapped: list[str] = []

        for sid, raw_name in src_names.items():
            n = norm_label(raw_name)
            canonical = alias_to_key.get(n)
            if canonical and canonical in allowed_keys:
                src_id_to_target_id[sid] = key_to_id[canonical]
            else:
                unmapped.append(raw_name)

        stats["unmapped_source_classes"][sname] = unmapped
        pairs = iter_yolo_pairs(sdir)
        rng.shuffle(pairs)

        src_cap = max_per_class_override or src.get("max_images_per_class", 999999)
        src_class_img_counts: collections.Counter[int] = collections.Counter()
        kept_from_source = 0

        for img_path, lbl_path in pairs:
            # 1) Optional Roboflow augmented copy dedup (keep 1 copy per base filename stem)
            if dedup_rf_aug:
                base_stem = RF_AUG_RE.sub("", img_path.stem)
                if base_stem != img_path.stem:
                    stem_key = (sname, base_stem)
                    if stem_key in seen_rf_stems:
                        stats["duplicates_removed"]["rf_augmented_copy"] += 1
                        continue
                    seen_rf_stems.add(stem_key)

            # 2) Remap boxes first (fast)
            boxes = remap_label_file(lbl_path, src_id_to_target_id)
            if not boxes:
                stats["skipped_no_valid_boxes"] += 1
                continue

            # 3) Per-source per-class cap (avoid one source dominating)
            img_classes = {b[0] for b in boxes}
            if all(src_class_img_counts[c] >= src_cap for c in img_classes):
                stats["skipped_cap"] += 1
                continue

            # 4) Exact SHA-256 dedup
            sha = compute_sha256(img_path)
            if sha in seen_sha256:
                stats["duplicates_removed"]["sha256"] += 1
                continue

            # 5) Perceptual dHash dedup across all sources
            dh = compute_dhash(img_path)
            if dh is None:
                continue
            if dhash_threshold >= 0 and any(hamming_distance(dh, prev) <= dhash_threshold for prev in seen_dhashes):
                stats["duplicates_removed"]["dhash"] += 1
                continue

            seen_sha256.add(sha)
            seen_dhashes.append(dh)
            for c in img_classes:
                src_class_img_counts[c] += 1
            kept_from_source += 1

            # Stage image immediately so raw source folder can be deleted safely
            ext = img_path.suffix.lower() if img_path.suffix.lower() in IMAGE_EXTS else ".jpg"
            staged_path = staging_dir / f"{sname}_{kept_from_source:06d}_{sha[:12]}{ext}"
            shutil.copy2(img_path, staged_path)

            records.append(
                {
                    "source": sname,
                    "img_path": staged_path,
                    "boxes": boxes,
                    "classes": img_classes,
                    "sha_prefix": sha[:12],
                }
            )

        stats["sources"][sname] = {
            "total_pairs_scanned": len(pairs),
            "kept_images": kept_from_source,
            "mapped_source_classes": len(src_id_to_target_id),
        }
        print(f"[merge] {sname}: scanned={len(pairs)}, kept={kept_from_source}")

        if cleanup_raw and sdir.exists():
            shutil.rmtree(sdir)
            print(f"[cleanup] Removed raw source dir: {sdir}")

    if not records:
        raise RuntimeError(f"No valid images found under {raw_dir}. Check download or folder layout.")

    # Stratified split by rarest class in each image
    global_class_freq: collections.Counter[int] = collections.Counter()
    for rec in records:
        for c in rec["classes"]:
            global_class_freq[c] += 1

    buckets: dict[int, list[dict[str, Any]]] = collections.defaultdict(list)
    for rec in records:
        rarest_cls = min(rec["classes"], key=lambda c: global_class_freq[c])
        buckets[rarest_cls].append(rec)

    split_records: dict[str, list[dict[str, Any]]] = {"train": [], "val": [], "test": []}
    for cls_id, items in buckets.items():
        rng.shuffle(items)
        n = len(items)
        n_test = max(1, int(round(n * test_ratio))) if n >= 5 else (1 if n >= 3 else 0)
        n_val = max(1, int(round(n * val_ratio))) if n >= 4 else (1 if n >= 2 else 0)
        split_records["test"].extend(items[:n_test])
        split_records["val"].extend(items[n_test : n_test + n_val])
        split_records["train"].extend(items[n_test + n_val :])

    # Move staged images into final YOLO train/val/test folders
    for split in ("train", "val", "test"):
        (output_dir / "images" / split).mkdir(parents=True, exist_ok=True)
        (output_dir / "labels" / split).mkdir(parents=True, exist_ok=True)

    per_class_boxes = {k: {"train": 0, "val": 0, "test": 0} for k in id_to_key.values()}
    per_class_images = {k: {"train": 0, "val": 0, "test": 0} for k in id_to_key.values()}

    for split, items in split_records.items():
        for idx, rec in enumerate(items):
            ext = rec["img_path"].suffix.lower()
            if ext not in IMAGE_EXTS:
                ext = ".jpg"
            stem = f"{rec['source']}_{idx:06d}_{rec['sha_prefix']}"
            dst_img = output_dir / "images" / split / f"{stem}{ext}"
            dst_lbl = output_dir / "labels" / split / f"{stem}.txt"
            shutil.move(str(rec["img_path"]), str(dst_img))

            lines = [f"{c} {cx:.6f} {cy:.6f} {w:.6f} {h:.6f}" for (c, cx, cy, w, h) in rec["boxes"]]
            dst_lbl.write_text("\n".join(lines) + "\n", encoding="utf-8")

            for c, *_ in rec["boxes"]:
                per_class_boxes[id_to_key[c]][split] += 1
            for c in rec["classes"]:
                per_class_images[id_to_key[c]][split] += 1

    if staging_dir.exists():
        shutil.rmtree(staging_dir)

    # Write data.yaml & labels.txt
    data_yaml_out = {
        "path": str(output_dir.resolve()),
        "train": "images/train",
        "val": "images/val",
        "test": "images/test",
        "names": id_to_key,
    }
    (output_dir / "data_vn24.yaml").write_text(
        yaml.safe_dump(data_yaml_out, sort_keys=False, allow_unicode=True), encoding="utf-8"
    )
    (output_dir / "vn24_labels.txt").write_text(
        "\n".join(id_to_key[i] for i in sorted(id_to_key)) + "\n", encoding="utf-8"
    )

    stats["splits"] = {s: len(v) for s, v in split_records.items()}
    stats["total_images"] = sum(stats["splits"].values())
    stats["per_class_boxes"] = per_class_boxes
    stats["per_class_images"] = per_class_images
    stats["underrepresented_classes_lt_100_train_imgs"] = [
        k for k, v in per_class_images.items() if v["train"] < 100
    ]

    (output_dir / "vn24_stats.json").write_text(
        json.dumps(stats, ensure_ascii=False, indent=2), encoding="utf-8"
    )
    print("\n=== VN-24 DATASET READY ===")
    print("Total images:", stats["total_images"], "| Splits:", stats["splits"])
    print("Duplicates removed:", stats["duplicates_removed"])
    if stats["underrepresented_classes_lt_100_train_imgs"]:
        print("WARNING (<100 train imgs):", stats["underrepresented_classes_lt_100_train_imgs"])
    return stats


def main() -> None:
    parser = argparse.ArgumentParser(description="Build merged & deduplicated VN-24 YOLO dataset.")
    parser.add_argument(
        "--ontology",
        type=Path,
        default=Path(__file__).resolve().parent / "vn24_ontology.yaml",
        help="Path to vn24_ontology.yaml",
    )
    parser.add_argument(
        "--raw-dir",
        type=Path,
        default=Path(__file__).resolve().parent / "raw_datasets",
        help="Directory for raw Roboflow exports",
    )
    parser.add_argument(
        "--output",
        type=Path,
        default=Path(__file__).resolve().parent / "data_vn24",
        help="Output merged YOLO dataset directory",
    )
    parser.add_argument("--download", action="store_true", help="Download sources from Roboflow API first")
    parser.add_argument("--api-key", type=str, default=os.environ.get("ROBOFLOW_API_KEY", ""), help="Roboflow API key")
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--dhash-threshold", type=int, default=4, help="Hamming distance threshold for dHash dedup (-1 disables)")
    parser.add_argument("--max-per-class", type=int, default=None, help="Override max images per class per source")
    parser.add_argument("--cleanup-raw", action="store_true", help="Delete each raw source dir immediately after merging to save disk space")
    args = parser.parse_args()

    if args.download and not args.api_key:
        raise SystemExit("ERROR: --download requires ROBOFLOW_API_KEY env var or --api-key argument.")

    build_dataset(
        ontology_path=args.ontology,
        raw_dir=args.raw_dir,
        output_dir=args.output,
        seed=args.seed,
        dhash_threshold=args.dhash_threshold,
        max_per_class_override=args.max_per_class,
        stream_download_api_key=args.api_key if args.download else "",
        cleanup_raw=args.cleanup_raw,
    )


if __name__ == "__main__":
    main()
