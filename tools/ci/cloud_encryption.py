"""Bounded, interoperable AES-256-GCM envelope for protected cloud modules.

The signed module digest and size always describe canonical plaintext. R2 stores
ciphertext under a distinct immutable object name. Each content-derived key is
used for exactly one plaintext digest; the per-chunk counter never repeats for
that digest except when reproducing the exact same immutable object.
"""
from __future__ import annotations

import base64
import binascii
import hashlib
import hmac
import os
import re
import struct
import tempfile
from pathlib import Path

VERSION = 1
CHUNK = 1_048_576
TAG = 16
MAX_SIZE = 250_000_000
SECRET = "FF_CLOUD_ENCRYPTION_KEY"
HEX = re.compile(r"[a-f0-9]{64}")
_CAPTURED_SECRET: str | None = None


class EncryptionError(RuntimeError):
    pass


def capture_secret() -> None:
    """CLI boundary: keep the Secret private to Python, never inherit it in a child process."""
    global _CAPTURED_SECRET
    if _CAPTURED_SECRET is None:
        _CAPTURED_SECRET = os.environ.pop(SECRET, "")


def master_key() -> bytes:
    value = _CAPTURED_SECRET if _CAPTURED_SECRET is not None else os.environ.get(SECRET, "")
    try:
        if len(value) != 44:
            raise ValueError
        raw = base64.b64decode(value, validate=True)
        if len(raw) != 32 or base64.b64encode(raw).decode("ascii") != value:
            raise ValueError
    except (ValueError, binascii.Error):
        raise EncryptionError("Missing or invalid FF_CLOUD_ENCRYPTION_KEY; expected canonical Base64 for 32 random bytes") from None
    return raw


def _validate(sha: str, size: int) -> None:
    if not isinstance(sha, str) or not HEX.fullmatch(sha) or type(size) is not int or not 0 < size <= MAX_SIZE:
        raise EncryptionError("Invalid encrypted module identity")


def ciphertext_size(size: int) -> int:
    if type(size) is not int or not 0 < size <= MAX_SIZE:
        raise EncryptionError("Invalid encrypted module size")
    return size + TAG * ((size + CHUNK - 1) // CHUNK)


def module_key(master: bytes, sha: str) -> bytes:
    if len(master) != 32 or not isinstance(sha, str) or not HEX.fullmatch(sha):
        raise EncryptionError("Invalid encrypted module key input")
    return hmac.digest(master, ("guarly-module-key-v1:" + sha).encode("utf-8"), "sha256")


def _aead(master: bytes, sha: str):
    # Lazy import preserves existing host contract tools and legacy builds.
    try:
        from cryptography.hazmat.primitives.ciphers.aead import AESGCM
    except ImportError:
        raise EncryptionError("Python cryptography is required to stage protected modules") from None
    return AESGCM(module_key(master, sha))


def _nonce(index: int) -> bytes:
    return struct.pack(">IQ", VERSION, index)


def _aad(sha: str, size: int, index: int) -> bytes:
    return f"guarly-module-v1:{sha}:{size}:{index}".encode("utf-8")


def encrypt_file(source: Path, output: Path, sha: str, size: int, master: bytes) -> None:
    """Authenticate the plaintext identity before encrypting; never upload partial output."""
    _validate(sha, size)
    if source.resolve() == output.resolve() or output.exists():
        raise EncryptionError("Encrypted module output already exists or aliases its input")
    if not source.is_file() or source.stat().st_size != size:
        raise EncryptionError("Plaintext module size or SHA does not match its descriptor")
    # Snapshot to a private, anonymous temporary file and authenticate *that*
    # complete byte sequence before encrypting anything. A concurrent writer
    # to the source may cause rejection, but cannot induce nonce reuse on
    # different plaintext, even in temporary ciphertext.
    digest = hashlib.sha256()
    created = False
    try:
        with source.open("rb") as incoming, tempfile.TemporaryFile() as verified:
            for offset in range(0, size, CHUNK):
                count = min(CHUNK, size - offset)
                block = incoming.read(count)
                if len(block) != count:
                    raise EncryptionError("Plaintext module changed during snapshot")
                digest.update(block)
                verified.write(block)
            if incoming.read(1) or digest.hexdigest() != sha:
                raise EncryptionError("Plaintext module size or SHA does not match its descriptor")
            verified.seek(0)
            cipher = _aead(master, sha)
            with output.open("xb") as outgoing:
                created = True
                for i, offset in enumerate(range(0, size, CHUNK)):
                    block = verified.read(min(CHUNK, size - offset))
                    outgoing.write(cipher.encrypt(_nonce(i), block, _aad(sha, size, i)))
        if output.stat().st_size != ciphertext_size(size):
            raise EncryptionError("Encrypted module size mismatch")
    except BaseException:
        if created:
            output.unlink(missing_ok=True)
        raise


def decrypt_file(source: Path, output: Path, sha: str, size: int, master: bytes) -> None:
    """Fail closed on malformed ciphertext/tag/identity; authenticate every chunk and final SHA."""
    _validate(sha, size)
    if source.resolve() == output.resolve() or output.exists():
        raise EncryptionError("Decrypted module output already exists or aliases its input")
    if not source.is_file() or source.stat().st_size != ciphertext_size(size):
        raise EncryptionError("Encrypted module size mismatch")
    cipher = _aead(master, sha)
    from cryptography.exceptions import InvalidTag
    digest = hashlib.sha256()
    created = False
    try:
        with source.open("rb") as incoming, output.open("xb") as outgoing:
            created = True
            for i, offset in enumerate(range(0, size, CHUNK)):
                count = min(CHUNK, size - offset)
                block = incoming.read(count + TAG)
                if len(block) != count + TAG:
                    raise EncryptionError("Encrypted module is truncated")
                try:
                    plaintext = cipher.decrypt(_nonce(i), block, _aad(sha, size, i))
                except InvalidTag:
                    raise EncryptionError("Encrypted module authentication failed") from None
                digest.update(plaintext)
                outgoing.write(plaintext)
            if incoming.read(1) or digest.hexdigest() != sha:
                raise EncryptionError("Decrypted module SHA does not match its descriptor")
    except BaseException:
        if created:
            output.unlink(missing_ok=True)
        raise
