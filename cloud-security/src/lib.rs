//! Read-only verifier for the application's own published artifacts.
//! The host must authenticate the official catalogue and module digests before
//! invoking this library. A matching digest is a local measurement, not a
//! substitute for catalogue signatures or server authorization.
use jni::{objects::{JByteArray, JClass}, sys::jbyteArray, JNIEnv};
use serde::{Deserialize, Serialize};
use sha2::{Digest, Sha256};
use std::{
    collections::{BTreeMap, BTreeSet},
    ffi::CString,
    fs::{File, Metadata},
    io::{self, Read, Seek, SeekFrom},
    os::{fd::{AsRawFd, FromRawFd}, unix::{ffi::OsStrExt, fs::MetadataExt}},
    path::{Component, Path, PathBuf},
};
use zip::ZipArchive;

const MAX_REQUEST: usize = 8 * 1024 * 1024;
const MAX_CATALOG: usize = 4 * 1024 * 1024;
const MAX_ARTIFACT: u64 = 250_000_000;
const MAX_ZIP_EXPANDED: u64 = 500_000_000;
const MAX_FILES_TOTAL: u64 = 2 * 1024 * 1024 * 1024;
const MAX_ENTRIES: usize = 16_384;
const MAX_FILES: usize = 1_024;
const MAX_PATH: usize = 1_024;
const MAX_REASONS: usize = 64;

#[derive(Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
struct Request {
    schema: u32,
    apk_path: String,
    catalog: Catalog,
    files: Vec<ExpectedFile>,
}

// Field order is the official compact canonical JSON key order.
#[derive(Deserialize, Serialize, Debug, PartialEq, Eq)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
struct Catalog {
    apk_sha256: String,
    apk_size_bytes: u64,
    cert_sha256: String,
    entries: Vec<Entry>,
    schema_version: u32,
    version_code: i32,
}

#[derive(Deserialize, Serialize, Debug, PartialEq, Eq)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
struct Entry {
    path: String,
    sha256: String,
    size_bytes: u64,
}

#[derive(Deserialize)]
#[serde(rename_all = "camelCase", deny_unknown_fields)]
struct ExpectedFile {
    id: String,
    path: String,
    sha256: String,
    size_bytes: u64,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq, Serialize)]
#[serde(rename_all = "snake_case")]
enum Status { Verified, Corrupt, Unavailable }

#[derive(Debug, Serialize)]
struct Reason {
    code: &'static str,
    subject: String,
}

#[derive(Debug, Serialize)]
#[serde(rename_all = "camelCase")]
struct Report {
    schema: u32,
    status: Status,
    reasons: Vec<Reason>,
    #[serde(skip_serializing_if = "Option::is_none")]
    measurement_sha256: Option<String>,
}

impl Report {
    fn new() -> Self {
        Self { schema: 1, status: Status::Verified, reasons: Vec::new(), measurement_sha256: None }
    }
    fn add(&mut self, status: Status, code: &'static str, subject: &str) {
        let priority = |s: Status| match s {
            Status::Verified => 0, Status::Unavailable => 1, Status::Corrupt => 2,
        };
        let elevated = priority(status) > priority(self.status);
        if elevated { self.status = status; }
        if self.reasons.len() < MAX_REASONS {
            self.reasons.push(Reason { code, subject: subject.to_owned() });
        } else if elevated {
            self.reasons[MAX_REASONS - 1] = Reason { code, subject: subject.to_owned() };
        }
    }
    fn invalid() -> Self {
        let mut report = Self::new();
        report.add(Status::Unavailable, "request_invalid", "request");
        report
    }
}

fn valid_hash(s: &str) -> bool {
    s.len() == 64 && s.bytes().all(|b| b.is_ascii_digit() || (b'a'..=b'f').contains(&b))
}

fn valid_id(s: &str) -> bool {
    !s.is_empty() && s.len() <= 96 && s.bytes().all(|b| b.is_ascii_alphanumeric() || b"_.-".contains(&b))
}

fn valid_entry_path(s: &str) -> bool {
    !s.is_empty() && s.len() <= MAX_PATH && s.split('/').count() <= 32
        && s.split('/').all(|p| !p.is_empty() && p != "." && p != ".."
            && p.bytes().all(|b| b.is_ascii_alphanumeric() || b"_.$@+()-".contains(&b)))
}

fn valid_local_path(s: &str) -> bool {
    s.starts_with('/') && s.len() <= MAX_PATH && !s.as_bytes().contains(&0)
        && s.split('/').skip(1).all(|p| !p.is_empty() && p != "." && p != "..")
}

fn validate_request(r: &Request) -> bool {
    let c = &r.catalog;
    if r.schema != 1 || c.schema_version != 1 || c.version_code <= 0
        || !valid_local_path(&r.apk_path) || !valid_hash(&c.apk_sha256)
        || !valid_hash(&c.cert_sha256) || c.apk_size_bytes == 0 || c.apk_size_bytes > MAX_ARTIFACT
        || c.entries.is_empty() || c.entries.len() > MAX_ENTRIES
        || r.files.is_empty() || r.files.len() > MAX_FILES {
        return false;
    }
    let mut previous = "";
    let mut total = 0u64;
    for e in &c.entries {
        if !valid_entry_path(&e.path) || e.path.as_str() <= previous || e.size_bytes > MAX_ARTIFACT
            || !valid_hash(&e.sha256) {
            return false;
        }
        previous = &e.path;
        total = match total.checked_add(e.size_bytes) {
            Some(n) if n <= MAX_ZIP_EXPANDED => n,
            _ => return false,
        };
    }
    if !serde_json::to_vec(c).is_ok_and(|b| b.len() <= MAX_CATALOG) { return false; }

    let mut ids = BTreeSet::new();
    let mut paths = BTreeSet::new();
    let mut total = 0u64;
    for f in &r.files {
        if !valid_id(&f.id) || !valid_local_path(&f.path) || f.path == r.apk_path
            || f.size_bytes > MAX_ARTIFACT || !valid_hash(&f.sha256)
            || !ids.insert(f.id.as_str()) || !paths.insert(f.path.as_str()) {
            return false;
        }
        total = match total.checked_add(f.size_bytes) {
            Some(n) if n <= MAX_FILES_TOTAL => n,
            _ => return false,
        };
    }
    true
}

// Only the host-selected own installation and own app data are readable on
// Android. The desktop build is solely for synthetic test fixtures.
#[cfg(target_os = "android")]
fn permitted_path(path: &Path, apk: bool) -> bool {
    const PACKAGE: &str = "com.jonathha.ffgameoptimizer";
    let parts: Vec<_> = path.components().filter_map(|p| match p {
        Component::Normal(s) => s.to_str(), _ => None,
    }).collect();
    if apk {
        let installed = parts.starts_with(&["data", "app"])
            || (parts.len() >= 5 && parts[0] == "mnt" && parts[1] == "expand" && parts[3] == "app")
            || parts.starts_with(&["mnt", "asec"]);
        return installed && parts.last() == Some(&"base.apk")
            && parts.iter().any(|p| p.starts_with(&format!("{PACKAGE}-")));
    }
    let offset = if parts.starts_with(&["data", "data"]) { Some(2) }
        else if parts.len() >= 4 && parts[0] == "data" && matches!(parts[1], "user" | "user_de")
            && !parts[2].is_empty() && parts[2].bytes().all(|b| b.is_ascii_digit()) { Some(3) }
        else if parts.len() >= 6 && parts[0] == "mnt" && parts[1] == "expand"
            && matches!(parts[3], "user" | "user_de") && !parts[4].is_empty()
            && parts[4].bytes().all(|b| b.is_ascii_digit()) { Some(5) }
        else { None };
    offset.is_some_and(|i| parts.len() > i + 1 && parts[i] == PACKAGE)
}

#[cfg(not(target_os = "android"))]
fn permitted_path(path: &Path, _: bool) -> bool {
    let Ok(root) = std::env::temp_dir().canonicalize() else { return false; };
    let Ok(relative) = path.strip_prefix(root) else { return false; };
    let mut components = relative.components();
    matches!(components.next(), Some(Component::Normal(s))
        if s.to_str().is_some_and(|p| p.starts_with("guarly-stage8-fixtures-")))
        && components.next().is_some()
}

// The host supplies canonical local paths. Never traverse a symlink to an
// unrelated file; open each directory without following symlinks and retain
// the descriptor during measurement. O_PATH is traversal-only for ancestors.
fn open_regular(path: &str, apk: bool) -> io::Result<(File, PathBuf)> {
    let canonical = PathBuf::from(path);
    if !valid_local_path(path) || !permitted_path(&canonical, apk) {
        return Err(io::Error::new(io::ErrorKind::PermissionDenied, "not permitted artifact"));
    }
    let root = unsafe { libc::open(c"/".as_ptr(), libc::O_PATH | libc::O_DIRECTORY | libc::O_CLOEXEC) };
    if root < 0 { return Err(io::Error::last_os_error()); }
    // SAFETY: open returned a new owned descriptor.
    let mut parent = unsafe { File::from_raw_fd(root) };
    let parts: Vec<_> = canonical.components().filter_map(|p| match p {
        Component::Normal(s) => Some(s), _ => None,
    }).collect();
    for (i, part) in parts.iter().enumerate() {
        let name = CString::new(part.as_bytes())
            .map_err(|_| io::Error::new(io::ErrorKind::InvalidInput, "invalid path"))?;
        let flags = libc::O_CLOEXEC | libc::O_NOFOLLOW
            | if i + 1 == parts.len() { libc::O_RDONLY | libc::O_NONBLOCK }
            else { libc::O_PATH | libc::O_DIRECTORY };
        // SAFETY: open parent FD, NUL-terminated component, no creation flags.
        let fd = unsafe { libc::openat(parent.as_raw_fd(), name.as_ptr(), flags) };
        if fd < 0 { return Err(io::Error::last_os_error()); }
        parent = unsafe { File::from_raw_fd(fd) };
    }
    if !parent.metadata()?.is_file() {
        return Err(io::Error::new(io::ErrorKind::InvalidInput, "not a regular artifact"));
    }
    Ok((parent, canonical))
}

fn same_metadata(a: &Metadata, b: &Metadata) -> bool {
    a.is_file() && b.is_file() && a.dev() == b.dev() && a.ino() == b.ino()
        && a.len() == b.len() && a.mtime() == b.mtime() && a.mtime_nsec() == b.mtime_nsec()
        && a.ctime() == b.ctime() && a.ctime_nsec() == b.ctime_nsec()
}

fn stable(file: &File, canonical: &Path, before: &Metadata, apk: bool) -> bool {
    file.metadata().is_ok_and(|m| same_metadata(before, &m))
        && canonical.to_str().and_then(|path| open_regular(path, apk).ok())
            .and_then(|(reopened, _)| reopened.metadata().ok())
            .is_some_and(|m| same_metadata(before, &m))
}

fn digest_reader(reader: &mut impl Read, max: u64) -> io::Result<(String, u64)> {
    let mut hash = Sha256::new();
    let mut size = 0u64;
    let mut buf = [0u8; 64 * 1024];
    loop {
        let n = reader.read(&mut buf)?;
        if n == 0 { break; }
        size = size.checked_add(n as u64).filter(|n| *n <= max)
            .ok_or_else(|| io::Error::new(io::ErrorKind::InvalidData, "size bound exceeded"))?;
        hash.update(&buf[..n]);
    }
    Ok((format!("{:x}", hash.finalize()), size))
}

// A stable exact mismatch is corruption. A read error, missing file, or
// concurrent replacement is unavailable, not a proven content mismatch.
fn check_file(expected: &ExpectedFile, report: &mut Report) {
    let Ok((mut file, canonical)) = open_regular(&expected.path, false) else {
        report.add(Status::Unavailable, "file_unreadable", &expected.id); return;
    };
    let Ok(before) = file.metadata() else {
        report.add(Status::Unavailable, "file_unreadable", &expected.id); return;
    };
    if before.len() != expected.size_bytes {
        if stable(&file, &canonical, &before, false) {
            report.add(Status::Corrupt, "file_size_mismatch", &expected.id);
        } else {
            report.add(Status::Unavailable, "file_changed_during_read", &expected.id);
        }
        return;
    }
    let measured = digest_reader(&mut file, expected.size_bytes);
    if !stable(&file, &canonical, &before, false) {
        report.add(Status::Unavailable, "file_changed_during_read", &expected.id);
        return;
    }
    match measured {
        Ok((hash, size)) if size == expected.size_bytes => {
            if hash != expected.sha256 { report.add(Status::Corrupt, "file_hash_mismatch", &expected.id); }
        },
        _ => report.add(Status::Unavailable, "file_unreadable", &expected.id),
    }
}

// zip's API uses a name-indexed map; inspect raw central records as well so
// duplicate entries or file/directory aliases cannot disappear in that map.
fn raw_central_names(file: &mut File, start: u64) -> Result<BTreeSet<String>, &'static str> {
    const BAD: &str = "apk_zip_invalid";
    let file_size = file.metadata().map_err(|_| BAD)?.len();
    if start >= file_size { return Err(BAD); }
    file.seek(SeekFrom::Start(start)).map_err(|_| BAD)?;
    let mut names = BTreeSet::new();
    let mut canonical = BTreeSet::new();
    let mut signature_seen = false;
    loop {
        let mut sig = [0u8; 4];
        file.read_exact(&mut sig).map_err(|_| BAD)?;
        match u32::from_le_bytes(sig) {
            0x0605_4b50 | 0x0606_4b50 => break, // ordinary or ZIP64 EOCD
            0x0505_4b50 if !signature_seen => {
                let mut size = [0u8; 2];
                file.read_exact(&mut size).map_err(|_| BAD)?;
                let next = file.seek(SeekFrom::Current(i64::from(u16::from_le_bytes(size)))).map_err(|_| BAD)?;
                if next >= file_size { return Err(BAD); }
                signature_seen = true;
            },
            0x0201_4b50 if !signature_seen => {
                if names.len() >= MAX_ENTRIES { return Err(BAD); }
                let mut header = [0u8; 42];
                file.read_exact(&mut header).map_err(|_| BAD)?;
                let field = |i: usize| u16::from_le_bytes([header[i], header[i + 1]]) as usize;
                let name_len = field(24);
                if name_len == 0 || name_len > MAX_PATH + 1 { return Err(BAD); }
                let mut raw = vec![0u8; name_len];
                file.read_exact(&mut raw).map_err(|_| BAD)?;
                let name = String::from_utf8(raw).map_err(|_| BAD)?;
                let path = name.strip_suffix('/').unwrap_or(&name);
                if !valid_entry_path(path) || !canonical.insert(path.to_owned()) || !names.insert(name) {
                    return Err(BAD);
                }
                let next = file.seek(SeekFrom::Current((field(26) + field(28)) as i64)).map_err(|_| BAD)?;
                if next >= file_size { return Err(BAD); }
            },
            _ => return Err(BAD),
        }
    }
    if names.is_empty() { return Err(BAD); }
    Ok(names)
}

fn inspect_zip(file: &mut File) -> Result<Vec<Entry>, &'static str> {
    const BAD: &str = "apk_zip_invalid";
    file.seek(SeekFrom::Start(0)).map_err(|_| "apk_unreadable")?;
    let mut archive = ZipArchive::new(file).map_err(|_| BAD)?;
    if archive.len() == 0 || archive.len() > MAX_ENTRIES { return Err(BAD); }
    let central_start = archive.central_directory_start();
    let mut names = BTreeSet::new();
    let mut canonical = BTreeSet::new();
    let mut entries = BTreeMap::new();
    let mut total = 0u64;
    for index in 0..archive.len() {
        let mut entry = archive.by_index(index).map_err(|_| BAD)?;
        let name = std::str::from_utf8(entry.name_raw()).map_err(|_| BAD)?.to_owned();
        let directory = entry.is_dir();
        let path = if directory { name.strip_suffix('/').ok_or(BAD)? } else { &name };
        if !valid_entry_path(path) || !canonical.insert(path.to_owned()) || !names.insert(name.clone())
            || entry.unix_mode().is_some_and(|mode| {
                let kind = mode & 0o170000;
                kind != 0 && kind != if directory { 0o040000 } else { 0o100000 }
            }) {
            return Err(BAD);
        }
        let declared_size = entry.size();
        if declared_size > MAX_ARTIFACT || (directory && declared_size != 0) { return Err(BAD); }
        total = total.checked_add(declared_size).filter(|n| *n <= MAX_ZIP_EXPANDED).ok_or(BAD)?;
        let (sha256, size_bytes) = digest_reader(&mut entry, declared_size).map_err(|_| BAD)?;
        if size_bytes != declared_size { return Err(BAD); }
        if !directory {
            entries.insert(path.to_owned(), Entry { path: path.to_owned(), sha256, size_bytes });
        }
    }
    if entries.is_empty() || raw_central_names(archive.into_inner(), central_start)? != names {
        return Err(BAD);
    }
    Ok(entries.into_values().collect())
}

fn check_apk(path: &str, expected: &Catalog, report: &mut Report) -> Option<String> {
    let Ok((mut file, canonical)) = open_regular(path, true) else {
        report.add(Status::Unavailable, "apk_unreadable", "apk"); return None;
    };
    let Ok(before) = file.metadata() else {
        report.add(Status::Unavailable, "apk_unreadable", "apk"); return None;
    };
    if before.len() != expected.apk_size_bytes {
        if stable(&file, &canonical, &before, true) {
            report.add(Status::Corrupt, "apk_size_mismatch", "apk");
        } else {
            report.add(Status::Unavailable, "apk_changed_during_read", "apk");
        }
        return None;
    }
    let observed = digest_reader(&mut file, expected.apk_size_bytes);
    if !stable(&file, &canonical, &before, true) {
        report.add(Status::Unavailable, "apk_changed_during_read", "apk"); return None;
    }
    let (apk_sha256, apk_size_bytes) = match observed {
        Ok((hash, size)) if size == expected.apk_size_bytes => (hash, size),
        _ => { report.add(Status::Unavailable, "apk_unreadable", "apk"); return None; },
    };
    if apk_sha256 != expected.apk_sha256 {
        report.add(Status::Corrupt, "apk_hash_mismatch", "apk"); return None;
    }
    let inventory = inspect_zip(&mut file);
    if !stable(&file, &canonical, &before, true) {
        report.add(Status::Unavailable, "apk_changed_during_read", "apk"); return None;
    }
    let entries = match inventory {
        Ok(entries) => entries,
        Err(code) => { report.add(Status::Unavailable, code, "apk"); return None; },
    };
    // If the complete APK digest agrees, any conflicting entry inventory is
    // inconsistent official metadata, not evidence of corrupt local bytes.
    if entries.len() != expected.entries.len()
        || entries.iter().zip(&expected.entries).any(|(a,b)| a.path != b.path) {
        report.add(Status::Unavailable, "apk_inventory_mismatch", "apk"); return None;
    }
    if entries.iter().zip(&expected.entries).any(|(a,b)| a.size_bytes != b.size_bytes) {
        report.add(Status::Unavailable, "apk_entry_size_mismatch", "apk"); return None;
    }
    if entries.iter().zip(&expected.entries).any(|(a,b)| a.sha256 != b.sha256) {
        report.add(Status::Unavailable, "apk_entry_hash_mismatch", "apk"); return None;
    }

    // Digest actual observed bytes/entries. Version and certificate metadata
    // are supplied only after the host authenticates the official catalogue.
    let measured = Catalog {
        apk_sha256, apk_size_bytes, cert_sha256: expected.cert_sha256.clone(),
        entries, schema_version: expected.schema_version, version_code: expected.version_code,
    };
    match serde_json::to_vec(&measured) {
        Ok(payload) if payload.len() <= MAX_CATALOG => Some(format!("{:x}", Sha256::digest(payload))),
        _ => { report.add(Status::Unavailable, "internal_failure", "request"); None }
    }
}

fn inspect(request: &[u8]) -> Report {
    if request.is_empty() || request.len() > MAX_REQUEST { return Report::invalid(); }
    let Ok(request) = serde_json::from_slice::<Request>(request) else { return Report::invalid(); };
    if !validate_request(&request) { return Report::invalid(); }
    let mut report = Report::new();
    let measurement = check_apk(&request.apk_path, &request.catalog, &mut report);
    for file in &request.files { check_file(file, &mut report); }
    if report.status == Status::Verified {
        if measurement.is_some() { report.measurement_sha256 = measurement; }
        else { report.add(Status::Unavailable, "internal_failure", "request"); }
    }
    report
}

const FALLBACK: &[u8] = br#"{"schema":1,"status":"unavailable","reasons":[{"code":"internal_failure","subject":"request"}]}"#;

/// Pure read-only verification JNI boundary. No process, device, or network
/// inspection. The caller receives only bounded typed results, never file data.
#[no_mangle]
pub extern "system" fn Java_com_example_cloud_security_PostKeyNative_inspect(
    env: JNIEnv, _class: JClass, request: JByteArray
) -> jbyteArray {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let length = env.get_array_length(&request).ok()? as usize;
        let report = if length > MAX_REQUEST { Report::invalid() } else {
            inspect(&env.convert_byte_array(&request).ok()?)
        };
        serde_json::to_vec(&report).ok()
    })).ok().flatten();
    env.byte_array_from_slice(result.as_deref().unwrap_or(FALLBACK))
        .map(|a| a.into_raw()).unwrap_or(std::ptr::null_mut())
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::{json, Value};
    use std::{fs, io::Write, sync::atomic::{AtomicUsize, Ordering}};
    use zip::{write::SimpleFileOptions, CompressionMethod, ZipWriter};

    static NEXT: AtomicUsize = AtomicUsize::new(0);
    fn sha(bytes: &[u8]) -> String { format!("{:x}", Sha256::digest(bytes)) }

    struct Fixture { dir: PathBuf, apk: PathBuf, file: PathBuf }
    impl Fixture {
        fn new() -> Self {
            let dir = std::env::temp_dir().join(format!("guarly-stage8-fixtures-{}-{}", std::process::id(), NEXT.fetch_add(1, Ordering::Relaxed)));
            fs::create_dir(&dir).unwrap();
            let dir = dir.canonicalize().unwrap();
            let apk = dir.join("base.apk");
            let file = dir.join("module.jar");
            let mut zip = ZipWriter::new(File::create(&apk).unwrap());
            let opts = SimpleFileOptions::default().compression_method(CompressionMethod::Deflated);
            zip.start_file("classes.dex", opts).unwrap();
            zip.write_all(b"dex payload").unwrap();
            zip.add_directory("assets/", SimpleFileOptions::default()).unwrap();
            zip.start_file("assets/data.json", opts).unwrap();
            zip.write_all(b"{}").unwrap();
            zip.finish().unwrap();
            fs::write(&file, b"module data").unwrap();
            Self { dir, apk, file }
        }
        fn request(&self) -> Value {
            let apk = fs::read(&self.apk).unwrap();
            json!({
                "schema":1,
                "apkPath":self.apk.to_str().unwrap(),
                "catalog":{
                    "schemaVersion":1,"versionCode":720,"apkSha256":sha(&apk),
                    "apkSizeBytes":apk.len(),"certSha256":"a".repeat(64),
                    "entries":[
                        {"path":"assets/data.json","sizeBytes":2,"sha256":sha(b"{}")},
                        {"path":"classes.dex","sizeBytes":11,"sha256":sha(b"dex payload")}
                    ]
                },
                "files":[{"id":"ui-shell","path":self.file.to_str().unwrap(),"sizeBytes":11,"sha256":sha(b"module data")}]
            })
        }
        fn run(&self, request: &Value) -> Report { inspect(&serde_json::to_vec(request).unwrap()) }
    }
    impl Drop for Fixture { fn drop(&mut self) { let _ = fs::remove_dir_all(&self.dir); } }

    fn expect(report: &Report, status: Status, code: &str, subject: &str) {
        assert_eq!(report.status, status, "{report:?}");
        assert!(report.measurement_sha256.is_none());
        assert!(report.reasons.iter().any(|r| r.code == code && r.subject == subject), "{report:?}");
    }

    #[test]
    fn exact_catalog_has_independent_canonical_measurement() {
        let f = Fixture::new();
        let request = f.request();
        let report = f.run(&request);
        assert_eq!(report.status, Status::Verified, "{report:?}");
        assert!(report.reasons.is_empty());
        let canonical = serde_json::to_vec(&request["catalog"]).unwrap();
        assert_eq!(report.measurement_sha256, Some(sha(&canonical)));
        assert_eq!(fs::read(&f.file).unwrap(), b"module data");
    }

    #[test]
    fn stable_same_size_file_corruption() {
        let f = Fixture::new();
        let request = f.request();
        fs::write(&f.file, b"wrong bytes").unwrap();
        expect(&f.run(&request), Status::Corrupt, "file_hash_mismatch", "ui-shell");
        assert_eq!(fs::read(&f.file).unwrap(), b"wrong bytes");
    }

    #[test]
    fn stable_file_size_and_apk_hash_mismatches() {
        let f = Fixture::new();
        let request = f.request();
        fs::write(&f.file, b"short").unwrap();
        expect(&f.run(&request), Status::Corrupt, "file_size_mismatch", "ui-shell");
        let mut apk = fs::read(&f.apk).unwrap();
        apk[10] ^= 1;
        fs::write(&f.apk, apk).unwrap();
        expect(&f.run(&request), Status::Corrupt, "apk_hash_mismatch", "apk");
    }

    #[test]
    fn stable_apk_size_mismatch() {
        let f = Fixture::new();
        let request = f.request();
        fs::write(&f.apk, b"short").unwrap();
        expect(&f.run(&request), Status::Corrupt, "apk_size_mismatch", "apk");
    }

    #[test]
    fn missing_or_nonregular_file_is_unavailable() {
        let f = Fixture::new();
        let request = f.request();
        fs::remove_file(&f.file).unwrap();
        expect(&f.run(&request), Status::Unavailable, "file_unreadable", "ui-shell");
        fs::create_dir(&f.file).unwrap();
        expect(&f.run(&request), Status::Unavailable, "file_unreadable", "ui-shell");
    }

    #[test]
    fn symlink_alias_is_not_a_valid_artifact_path() {
        let f = Fixture::new();
        let request = f.request();
        let moved = f.dir.join("moved.jar");
        fs::rename(&f.file, &moved).unwrap();
        std::os::unix::fs::symlink(&moved, &f.file).unwrap();
        expect(&f.run(&request), Status::Unavailable, "file_unreadable", "ui-shell");
        assert_eq!(fs::read(&moved).unwrap(), b"module data");
    }

    #[test]
    fn unrelated_desktop_paths_are_not_read() {
        let f = Fixture::new();
        let mut request = f.request();
        let outside = f.dir.with_file_name(format!("guarly-other-synthetic-{}-{}", std::process::id(), NEXT.fetch_add(1, Ordering::Relaxed)));
        fs::create_dir(&outside).unwrap();
        let unrelated = outside.join("unrelated.txt");
        fs::write(&unrelated, b"unrelated synthetic data").unwrap();
        request["files"][0]["path"] = json!(unrelated.to_str().unwrap());
        expect(&f.run(&request), Status::Unavailable, "file_unreadable", "ui-shell");
        fs::remove_dir_all(outside).unwrap();
    }

    #[test]
    fn contradictory_catalog_inventory_is_unavailable() {
        let f = Fixture::new();
        let mut request = f.request();
        request["catalog"]["entries"][0]["sha256"] = json!("f".repeat(64));
        expect(&f.run(&request), Status::Unavailable, "apk_entry_hash_mismatch", "apk");
        request = f.request();
        request["catalog"]["entries"][0]["sizeBytes"] = json!(3);
        expect(&f.run(&request), Status::Unavailable, "apk_entry_size_mismatch", "apk");
        request = f.request();
        request["catalog"]["entries"].as_array_mut().unwrap().remove(0);
        expect(&f.run(&request), Status::Unavailable, "apk_inventory_mismatch", "apk");
    }

    #[test]
    fn malformed_matching_zip_is_unavailable() {
        let f = Fixture::new();
        fs::write(&f.apk, b"not a zip").unwrap();
        expect(&f.run(&f.request()), Status::Unavailable, "apk_zip_invalid", "apk");
    }

    #[test]
    fn traversal_entry_is_rejected_without_extraction() {
        let f = Fixture::new();
        let mut zip = ZipWriter::new(File::create(&f.apk).unwrap());
        zip.start_file("../outside", SimpleFileOptions::default()).unwrap();
        zip.write_all(b"x").unwrap();
        zip.finish().unwrap();
        expect(&f.run(&f.request()), Status::Unavailable, "apk_zip_invalid", "apk");
    }

    #[test]
    fn duplicate_central_entries_are_rejected() {
        let f = Fixture::new();
        let mut zip = ZipWriter::new(File::create(&f.apk).unwrap());
        for name in ["assets/aa", "assets/bb"] {
            zip.start_file(name, SimpleFileOptions::default()).unwrap();
            zip.write_all(b"x").unwrap();
        }
        zip.finish().unwrap();
        let mut bytes = fs::read(&f.apk).unwrap();
        let mut n = 0;
        for i in 0..=bytes.len()-9 {
            if &bytes[i..i+9] == b"assets/bb" { bytes[i..i+9].copy_from_slice(b"assets/aa"); n += 1; }
        }
        assert_eq!(n, 2);
        fs::write(&f.apk, bytes).unwrap();
        expect(&f.run(&f.request()), Status::Unavailable, "apk_zip_invalid", "apk");
    }

    #[test]
    fn malformed_and_oversized_requests_are_unavailable() {
        let f = Fixture::new();
        expect(&inspect(b"{"), Status::Unavailable, "request_invalid", "request");
        expect(&inspect(&vec![0; MAX_REQUEST + 1]), Status::Unavailable, "request_invalid", "request");
        let mut request = f.request();
        request["files"][0]["id"] = json!("bad/id");
        expect(&f.run(&request), Status::Unavailable, "request_invalid", "request");
        request = f.request();
        request["catalog"]["entries"].as_array_mut().unwrap().reverse();
        expect(&f.run(&request), Status::Unavailable, "request_invalid", "request");
        request = f.request();
        request["files"] = json!([]);
        expect(&f.run(&request), Status::Unavailable, "request_invalid", "request");
        request = f.request();
        request["catalog"]["apkSizeBytes"] = json!(MAX_ARTIFACT + 1);
        expect(&f.run(&request), Status::Unavailable, "request_invalid", "request");
    }

    #[test]
    fn no_result_contains_local_paths_or_file_contents() {
        let f = Fixture::new();
        let request = f.request();
        fs::remove_file(&f.file).unwrap();
        let bytes = serde_json::to_string(&f.run(&request)).unwrap();
        assert!(!bytes.contains(f.dir.to_str().unwrap()));
        assert!(!bytes.contains("module data"));
        assert!(!bytes.contains("module.jar"));
        assert!(bytes.contains("ui-shell"));
    }
}
