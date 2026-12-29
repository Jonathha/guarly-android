// Cifra o ZIP do bundle com a chave do Worker (AES-256-GCM) e gera os assets
// embutidos no APK: app/src/main/assets/bundle-v<versão>.enc + bundle-v<versão>.meta.json.
//
// Uso:
//   node scripts/encrypt-bundled-bundle.mjs <caminho-do-zip> [caminho-do-bundleKey.ts]
//
// A chave é lida do arquivo do Worker (let-keys-panel/src/worker/bundleKey.ts) e
// nunca é impressa. Formato do .enc: nonce(12) || ciphertext || tag(16).
// O .meta.json leva só metadados públicos (versão, tamanho e SHA-256 do ZIP em
// texto puro) para o app conferir antes de pedir a chave. Ao trocar de versão,
// o nome do asset muda e a constante BUNDLED_BUNDLE_VERSION em
// BundledBundleCrypto.kt precisa acompanhar.
import { randomBytes, createCipheriv, createHash } from "node:crypto";
import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { join, dirname, basename } from "node:path";
import { fileURLToPath } from "node:url";

const zipPath = process.argv[2];
const keyFile =
  process.argv[3] ||
  join(dirname(fileURLToPath(import.meta.url)), "..", "..", "let-keys-panel", "src", "worker", "bundleKey.ts");
if (!zipPath) {
  console.error("Uso: node scripts/encrypt-bundled-bundle.mjs <caminho-do-zip> [caminho-do-bundleKey.ts]");
  process.exit(1);
}

const keySource = readFileSync(keyFile, "utf8");
const keyMatch = keySource.match(/BUNDLED_BUNDLE_KEY_BASE64 = "([^"]+)"/);
if (!keyMatch) throw new Error("Constante BUNDLED_BUNDLE_KEY_BASE64 não encontrada em " + keyFile);
const bundleKey = Buffer.from(keyMatch[1], "base64");
if (bundleKey.length !== 32) throw new Error("A chave do pacote precisa ter 32 bytes.");
const versionMatch = keySource.match(/BUNDLED_BUNDLE_VERSION = (\d+)/);
if (!versionMatch) throw new Error("Constante BUNDLED_BUNDLE_VERSION não encontrada em " + keyFile);
const bundledVersion = Number(versionMatch[1]);

const zipBytes = readFileSync(zipPath);
// Lê bundle.json de dentro do ZIP para confirmar versão/nome (sem extrair nada).
const bundleJson = JSON.parse(
  await (async () => {
    const { execFileSync } = await import("node:child_process");
    return execFileSync("python3", ["-c", "import sys,zipfile,json;print(zipfile.ZipFile(sys.argv[1]).read('bundle.json').decode())", zipPath], { encoding: "utf8" });
  })()
);
if (bundleJson.bundleVersion !== bundledVersion) {
  throw new Error(`O ZIP é a versão ${bundleJson.bundleVersion}, mas BUNDLED_BUNDLE_VERSION é ${bundledVersion}.`);
}

const nonce = randomBytes(12);
const cipher = createCipheriv("aes-256-gcm", bundleKey, nonce);
const ciphertext = Buffer.concat([cipher.update(zipBytes), cipher.final()]);
const tag = cipher.getAuthTag();
const blob = Buffer.concat([nonce, ciphertext, tag]);

const assetsDir = join(dirname(fileURLToPath(import.meta.url)), "..", "app", "src", "main", "assets");
mkdirSync(assetsDir, { recursive: true });
const encName = `bundle-v${bundledVersion}.enc`;
const metaName = `bundle-v${bundledVersion}.meta.json`;
writeFileSync(join(assetsDir, encName), blob);
writeFileSync(
  join(assetsDir, metaName),
  JSON.stringify(
    {
      versionCode: bundleJson.bundleVersion,
      versionName: bundleJson.versionName,
      sizeBytes: zipBytes.length,
      sha256: createHash("sha256").update(zipBytes).digest("hex"),
    },
    null,
    2
  ) + "\n"
);
console.log(`OK: ${encName} (${blob.length} bytes) + ${metaName} a partir de ${basename(zipPath)}`);
console.log(`Versão ${bundleJson.bundleVersion} (${bundleJson.versionName}), ZIP ${zipBytes.length} bytes.`);
