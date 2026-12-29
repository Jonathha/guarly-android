"""Canonical OB label and native APK metadata verification (no signing key access)."""
import argparse
import os
import re
import unicodedata
from zipfile import ZipFile

# JavaScript String.trim() whitespace, excluding Cc which is rejected before trimming.
EDGE_WHITESPACE = " \u00a0\u1680\u2000\u2001\u2002\u2003\u2004\u2005\u2006\u2007\u2008\u2009\u200a\u2028\u2029\u202f\u205f\u3000\ufeff"
MARKER = re.compile(rb"FF_OB_V1:([0-9a-f]{0,400}):\x00")
LIB = re.compile(r"lib/[^/]+/libintegrity_guard\.so")

def normalized_ob(raw):
    if any(unicodedata.category(c) in {"Cc", "Cs"} for c in raw):
        raise ValueError("A OB não pode conter caracteres de controle ou Unicode inválido.")
    label = raw.strip(EDGE_WHITESPACE)
    if len(label) > 50:
        raise ValueError("A OB pode ter até 50 caracteres Unicode.")
    return label

def verify_apk_ob(apk, expected):
    expected_hex = expected.encode("utf-8").hex().encode("ascii")
    with ZipFile(apk) as archive:
        libs = [info for info in archive.infolist() if LIB.fullmatch(info.filename)]
        if not libs or len(libs) != len({info.filename for info in libs}):
            raise ValueError("Bibliotecas nativas de integridade ausentes ou duplicadas no APK.")
        for info in libs:
            if not (0 < info.file_size <= 10_000_000):
                raise ValueError("Tamanho inesperado da biblioteca de integridade.")
            binary = archive.read(info)
            if not binary.startswith(b"\x7fELF") or MARKER.findall(binary) != [expected_hex]:
                raise ValueError("A OB compilada não corresponde à solicitação em " + info.filename)
    return expected or None

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--apk")
    opts = parser.parse_args()
    try:
        label = normalized_ob(os.environ.get("RELEASE_OB_NAME", ""))
        if opts.apk:
            verify_apk_ob(opts.apk, label)
            print("Metadado OB conferido em todas as bibliotecas nativas empacotadas.")
    except (OSError, ValueError) as error:
        parser.exit(1, str(error) + "\n")
