"""Declarative, non-executable presentation labels for one signed cloud revision."""
from __future__ import annotations

import hashlib
import json
from pathlib import Path
import re

SOURCE = "cloud/live-presentation.json"
MAX_BYTES = 131_072
MIN_BYTES = 31  # compact empty default
MAX_KEYS = 256
LABEL_KEY = re.compile(r"[a-z][a-z0-9_.-]{0,63}")
LOCALES = frozenset(("pt", "en", "es", "default"))
SHA256 = re.compile(r"[a-f0-9]{64}")


class PresentationError(ValueError):
    pass


def canonical(value):
    return json.dumps(value, ensure_ascii=False, sort_keys=True,
                      separators=(",", ":")).encode("utf-8")


def _unique(pairs):
    result = {}
    for key, value in pairs:
        if key in result:
            raise PresentationError("Duplicate live presentation member")
        result[key] = value
    return result


def _invalid_constant(_):
    raise PresentationError("Invalid live presentation JSON constant")


def parse(data, require_canonical=False):
    """Validate source JSON, or canonical artifact bytes during R2 readback."""
    if not isinstance(data, bytes) or not MIN_BYTES <= len(data) <= MAX_BYTES:
        raise PresentationError("Live presentation data exceeds size limit")
    try:
        value = json.loads(data.decode("utf-8"), object_pairs_hook=_unique,
                           parse_constant=_invalid_constant)
    except (UnicodeDecodeError, ValueError, RecursionError) as exc:
        raise PresentationError("Invalid live presentation JSON") from exc
    if (not isinstance(value, dict) or set(value) != {"schemaVersion", "labels"}
            or type(value["schemaVersion"]) is not int or value["schemaVersion"] != 1
            or not isinstance(value["labels"], dict) or len(value["labels"]) > MAX_KEYS):
        raise PresentationError("Unsupported live presentation schema or label inventory")
    for key, translations in value["labels"].items():
        if (LABEL_KEY.fullmatch(key) is None or not isinstance(translations, dict)
                or not translations or not set(translations) <= LOCALES):
            raise PresentationError("Invalid live presentation label key or locale map")
        for label in translations.values():
            if not isinstance(label, str):
                raise PresentationError("Live presentation labels must be text")
            try:
                units = len(label.encode("utf-16-le")) // 2
            except UnicodeEncodeError as exc:
                raise PresentationError("Invalid Unicode in live presentation label") from exc
            if (not 1 <= units <= 120 or any(ord(c) < 32 or 127 <= ord(c) <= 159 for c in label)):
                raise PresentationError("Live presentation label has invalid length or control characters")
    payload = canonical(value)
    if len(payload) > MAX_BYTES or (require_canonical and data != payload):
        raise PresentationError("Live presentation payload is oversized or not canonical")
    return payload


def source_bytes(tree):
    """Resolve the pinned immutable Git source, not the moving worktree."""
    from cloud_release import run_git
    rows = tree.inputs([SOURCE])
    if len(rows) != 1 or rows[0][0] != SOURCE:
        raise PresentationError("Live presentation source missing from pinned tree")
    return parse(run_git(tree.root, "show", f"{tree.commit}:{SOURCE}"))


def validate_descriptor(value):
    if (not isinstance(value, dict) or set(value) != {"sha256", "sizeBytes"}
            or not isinstance(value["sha256"], str) or SHA256.fullmatch(value["sha256"]) is None
            or type(value["sizeBytes"]) is not int or not MIN_BYTES <= value["sizeBytes"] <= MAX_BYTES):
        raise PresentationError("Invalid signed live presentation descriptor")
    return value


def descriptor(data):
    parse(data, require_canonical=True)
    return {"sha256": hashlib.sha256(data).hexdigest(), "sizeBytes": len(data)}


def inspect_copy(copy):
    return parse(copy.read_bytes(), require_canonical=True)


def stage(data, bucket, directory):
    result = descriptor(data)
    artifact = Path(directory) / "ui-presentation.json"
    artifact.write_bytes(data)
    bucket.stage(result["sha256"], result["sizeBytes"], artifact,
                 inspect=inspect_copy, content_type="application/json")
    return result


def readback(result, bucket):
    validate_descriptor(result)
    bucket.stage(result["sha256"], result["sizeBytes"], inspect=inspect_copy,
                 content_type="application/json")
