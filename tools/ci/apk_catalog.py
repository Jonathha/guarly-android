"""Create an integrity inventory of an already verified official APK.

The caller must first verify the APK signature, certificate, version and OB
metadata using the release workflow. This program only measures file bytes.
It has no runtime/device inspection, signing key, network or upload logic.
"""
from __future__ import annotations

import argparse
import hashlib
import json
from pathlib import Path
import re
import tempfile
import zipfile

MAX_CATALOG_BYTES = 4_194_304
MAX_ENTRIES = 16_384
MAX_APK_BYTES = 250_000_000
MAX_ENTRY_BYTES = 250_000_000
MAX_EXPANDED_BYTES = 500_000_000
MODULE_ID = "security-engine"
MAX_PATH = 1024
SEGMENT = re.compile(r"[A-Za-z0-9_.$@+()\-]+")
SHA256 = re.compile(r"[0-9a-f]{64}")


class CatalogError(ValueError):
    pass


def canonical(value):
    return json.dumps(value, ensure_ascii=True, sort_keys=True,
                      separators=(",", ":")).encode("ascii")


def file_sha256(path):
    with Path(path).open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def valid_hash(value):
    return isinstance(value, str) and SHA256.fullmatch(value) is not None


def valid_path(value):
    if not isinstance(value, str) or not 1 <= len(value) <= MAX_PATH:
        return False
    parts = value.split("/")
    return 1 <= len(parts) <= 32 and all(
        part not in (".", "..") and SEGMENT.fullmatch(part) for part in parts
    )


def identity(version_code, apk_sha256, apk_size_bytes, cert_sha256):
    if (type(version_code) is not int or not 703 <= version_code <= 2_100_000_000
            or not valid_hash(apk_sha256) or not valid_hash(cert_sha256)
            or type(apk_size_bytes) is not int or not 0 < apk_size_bytes <= MAX_APK_BYTES):
        raise CatalogError("Invalid verified APK identity")
    return {
        "schemaVersion": 1,
        "versionCode": version_code,
        "apkSha256": apk_sha256,
        "apkSizeBytes": apk_size_bytes,
        "certSha256": cert_sha256,
    }


def parse_catalog(data, expected):
    """Validate strict canonical data and the exact expected release identity."""
    if not 100 <= len(data) <= MAX_CATALOG_BYTES:
        raise CatalogError("APK catalog size outside limit")
    try:
        value = json.loads(data.decode("ascii"))
    except (ValueError, RecursionError) as exc:
        raise CatalogError("Invalid APK catalog JSON") from exc
    if (not isinstance(value, dict) or set(value) != set(expected) | {"entries"}
            or any(type(value[key]) is not type(item) or value[key] != item
                   for key, item in expected.items())
            or not isinstance(value["entries"], list)
            or not 1 <= len(value["entries"]) <= MAX_ENTRIES):
        raise CatalogError("APK catalog identity or inventory mismatch")
    previous = ""
    expanded = 0
    for entry in value["entries"]:
        if (not isinstance(entry, dict) or set(entry) != {"path", "sha256", "sizeBytes"}
                or not valid_path(entry["path"]) or entry["path"] <= previous
                or not valid_hash(entry["sha256"])
                or type(entry["sizeBytes"]) is not int
                or not 0 <= entry["sizeBytes"] <= MAX_ENTRY_BYTES):
            raise CatalogError("Invalid, duplicate or unsorted catalog entry")
        expanded += entry["sizeBytes"]
        if expanded > MAX_EXPANDED_BYTES:
            raise CatalogError("Expanded catalog inventory exceeds limit")
        previous = entry["path"]
    # Round-trip canonical bytes also reject duplicate JSON keys and alternate
    # spellings: no ambiguity about the catalog bytes that are authenticated.
    if canonical(value) != data:
        raise CatalogError("APK catalog JSON is not canonical")
    return value


def apk_matches(path, expected):
    return (path.is_file() and not path.is_symlink()
            and path.stat().st_size == expected["apkSizeBytes"]
            and file_sha256(path) == expected["apkSha256"])


def generate(apk, expected):
    """Hash all regular non-directory ZIP entries from the verified APK."""
    apk = Path(apk)
    # Reject malformed identity even when this function is called directly.
    if expected != identity(expected["versionCode"], expected["apkSha256"],
                            expected["apkSizeBytes"], expected["certSha256"]):
        raise CatalogError("Invalid verified APK identity")
    if not apk_matches(apk, expected):
        raise CatalogError("APK bytes differ from verified APK identity")
    rows = []
    names = set()
    total = 0
    try:
        with zipfile.ZipFile(apk) as archive:
            infos = archive.infolist()
            if not 1 <= len(infos) <= MAX_ENTRIES:
                raise CatalogError("APK ZIP entry count exceeds limit")
            for info in infos:
                name = info.filename
                directory = info.is_dir()
                path = name[:-1] if directory else name
                mode = (info.external_attr >> 16) & 0o170000
                if (not valid_path(path) or path in names or info.orig_filename != name
                        or info.flag_bits & 1
                        or mode not in (0, 0o040000 if directory else 0o100000)
                        or (directory and info.file_size != 0)
                        or (not directory and info.external_attr & 0x10)):
                    raise CatalogError("APK ZIP has unsafe, duplicate or nonregular entry")
                names.add(path)
                total += info.file_size
                if not 0 <= info.file_size <= MAX_ENTRY_BYTES or total > MAX_EXPANDED_BYTES:
                    raise CatalogError("APK expanded entry inventory exceeds limit")
                digest = hashlib.sha256()
                copied = 0
                with archive.open(info) as stream:
                    while chunk := stream.read(65_536):
                        copied += len(chunk)
                        if copied > info.file_size or copied > MAX_ENTRY_BYTES:
                            raise CatalogError("APK entry exceeds declared size")
                        digest.update(chunk)
                if copied != info.file_size:
                    raise CatalogError("APK ZIP entry incomplete")
                if not directory:
                    rows.append({"path": path, "sizeBytes": copied, "sha256": digest.hexdigest()})
    except (zipfile.BadZipFile, NotImplementedError, RuntimeError) as exc:
        raise CatalogError("APK ZIP could not be read and verified") from exc
    if not apk_matches(apk, expected):
        raise CatalogError("APK changed during catalog generation")
    data = canonical(dict(expected, entries=sorted(rows, key=lambda row: row["path"])))
    parse_catalog(data, expected)
    return data


def write_catalog(apk, expected, output):
    output = Path(output)
    if output.resolve() == Path(apk).resolve():
        raise CatalogError("Catalog output must not overwrite the APK")
    data = generate(apk, expected)
    output.parent.mkdir(parents=True, exist_ok=True)
    # Atomic publication of the completed local file, not a network operation.
    with tempfile.NamedTemporaryFile(dir=output.parent, prefix=".apk-catalog-", delete=False) as f:
        temp = Path(f.name)
        try:
            f.write(data)
            f.close()
            temp.replace(output)
        finally:
            temp.unlink(missing_ok=True)
    return {"sha256": hashlib.sha256(data).hexdigest(), "sizeBytes": len(data)}


def validate_descriptor(value):
    if (not isinstance(value, dict) or set(value) != {"sha256", "sizeBytes"}
            or not valid_hash(value["sha256"])
            or type(value["sizeBytes"]) is not int
            or not 100 <= value["sizeBytes"] <= MAX_CATALOG_BYTES):
        raise CatalogError("Invalid immutable APK catalog descriptor")
    return value


def stage(apk, expected, bucket, directory, expected_descriptor=None):
    """Use the existing immutable R2 stage/readback contract (no new credentials)."""
    path = Path(directory) / "apk-entry-catalog.json"
    descriptor = write_catalog(apk, expected, path)
    if expected_descriptor is not None and descriptor != validate_descriptor(expected_descriptor):
        raise CatalogError("Recreated APK catalog differs from the immutable original")
    bucket.stage(descriptor["sha256"], descriptor["sizeBytes"], path,
                 inspect=lambda copy: parse_catalog(copy.read_bytes(), expected),
                 content_type="application/json")
    return descriptor


def readback(descriptor, expected, bucket):
    validate_descriptor(descriptor)
    bucket.stage(descriptor["sha256"], descriptor["sizeBytes"],
                 inspect=lambda copy: parse_catalog(copy.read_bytes(), expected),
                 content_type="application/json")


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", required=True)
    parser.add_argument("--version-code", type=int, required=True)
    parser.add_argument("--apk-sha256", required=True)
    parser.add_argument("--apk-size-bytes", type=int, required=True)
    parser.add_argument("--cert-sha256", required=True)
    parser.add_argument("--output", required=True)
    args = parser.parse_args(argv)
    try:
        expected = identity(args.version_code, args.apk_sha256,
                            args.apk_size_bytes, args.cert_sha256)
        descriptor = write_catalog(args.apk, expected, args.output)
    except (CatalogError, OSError, zipfile.BadZipFile) as exc:
        parser.exit(1, "APK catalog: " + str(exc) + "\n")
    print("APK integrity catalog generated: " + canonical(descriptor).decode("ascii"))


if __name__ == "__main__":
    main()
