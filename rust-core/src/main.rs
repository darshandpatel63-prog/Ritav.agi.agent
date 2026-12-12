//! Ritav Personal Host desktop bridge.
//!
//! Security defaults:
//! - Loopback-only listener unless LAN exposure is explicitly enabled.
//! - 256-bit CSPRNG pairing token; never included in dashboard HTML.
//! - Authenticated POST requests require timestamp + nonce + HMAC-SHA256.
//! - No shell-based command execution. `run-command` is a small read-only allowlist.
//! - Bounded request sizes, connection count, and read/write timeouts.

use hmac::{Hmac, Mac};
use ritav_security_core::inspect_outbound_payload;
use serde_json::{json, Value};
use sha2::{Digest, Sha256};
use std::collections::{HashMap, HashSet};
use std::env;
use std::fs::{self, OpenOptions};
use std::io::{BufReader, Read, Write};
use std::path::PathBuf;
use std::net::{IpAddr, TcpListener, TcpStream, UdpSocket};
use std::process::Command;
use std::sync::atomic::{AtomicUsize, Ordering};
use std::sync::{Arc, Mutex};
use std::thread;
use std::time::{Duration, SystemTime, UNIX_EPOCH};

mod browser_control;
mod desktop_adapters;

type HmacSha256 = Hmac<Sha256>;

const DEFAULT_PORT: u16 = 7742;
const MAX_HEADER_BYTES: usize = 16 * 1024;
const MAX_BODY_BYTES: usize = 24 * 1024;
const MAX_ACTIVE_CONNECTIONS: usize = 32;
const SIGNATURE_WINDOW_MS: u64 = 120_000;
const MAX_NONCE_CACHE: usize = 8_192;
const MAX_AUDIT_LOG_BYTES: u64 = 2 * 1024 * 1024;
const SUPPORTED_HOST_CAPABILITIES: [&str; 9] = ["system-info", "open-app", "open-url", "run-command", "file-workspace", "file-content-read", "file-content-write", "browser-control", "steam-library-read"];

struct HttpRequest {
    method: String,
    path: String,
    headers: HashMap<String, String>,
    body: String,
}

struct ActiveConnection(Arc<AtomicUsize>);

impl Drop for ActiveConnection {
    fn drop(&mut self) {
        self.0.fetch_sub(1, Ordering::SeqCst);
    }
}

fn detect_os_name() -> &'static str {
    if cfg!(target_os = "windows") {
        "Windows"
    } else if cfg!(target_os = "macos") {
        "macOS"
    } else if cfg!(target_os = "linux") {
        "Linux"
    } else {
        "Desktop OS"
    }
}

fn detect_hostname() -> String {
    env::var("COMPUTERNAME")
        .or_else(|_| env::var("HOSTNAME"))
        .unwrap_or_else(|_| format!("{}-Node", detect_os_name()))
}

fn detect_lan_ip() -> Option<IpAddr> {
    let socket = UdpSocket::bind("0.0.0.0:0").ok()?;
    socket.connect("1.1.1.1:80").ok()?;
    let address = socket.local_addr().ok()?.ip();
    if is_private_or_mesh_ip(address) {
        Some(address)
    } else {
        None
    }
}

fn http_url_for_ip(address: IpAddr, port: u16) -> String {
    match address {
        IpAddr::V4(ip) => format!("http://{}:{}", ip, port),
        IpAddr::V6(ip) => format!("http://[{}]:{}", ip, port),
    }
}

fn is_private_or_mesh_ip(address: IpAddr) -> bool {
    match address {
        IpAddr::V4(ip) => {
            let octets = ip.octets();
            let (a, b) = (octets[0], octets[1]);
            a == 10
                || (a == 172 && (16..=31).contains(&b))
                || (a == 192 && b == 168)
                || (a == 100 && (64..=127).contains(&b)) // Tailscale / CGNAT range
                || (a == 169 && b == 254) // Link-local
        }
        IpAddr::V6(ip) => ip.is_loopback() || ip.is_unspecified() || ip.is_unique_local() || ip.is_unicast_link_local(),
    }
}

fn now_ms() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|duration| duration.as_millis() as u64)
        .unwrap_or(0)
}

/// Parses the desktop owner's allowlist. Unknown capability names are discarded (fail closed).
fn parse_host_capabilities(raw: &str) -> HashSet<&'static str> {
    raw.split(',')
        .filter_map(|part| {
            let normalized = part.trim().to_ascii_lowercase();
            SUPPORTED_HOST_CAPABILITIES
                .iter()
                .copied()
                .find(|capability| *capability == normalized)
        })
        .collect()
}

fn configured_host_capabilities() -> Vec<&'static str> {
    let raw = env::var("RITAV_ALLOWED_CAPABILITIES")
        .unwrap_or_else(|_| "system-info".to_string());
    let allowed = parse_host_capabilities(&raw);
    let browser_ready = env::var("RITAV_BROWSER_ALLOWED_ORIGINS")
        .ok()
        .and_then(|value| browser_control::parse_allowed_origins(&value).ok())
        .is_some();
    SUPPORTED_HOST_CAPABILITIES
        .iter()
        .copied()
        .filter(|capability| allowed.contains(capability))
        .filter(|capability| *capability != "browser-control" || browser_ready)
        .collect()
}

fn required_host_capability(path: &str) -> Option<&'static str> {
    match path {
        "/api/control/system-info" => Some("system-info"),
        "/api/control/open-app" => Some("open-app"),
        "/api/control/steam-discover" => Some("steam-library-read"),
        "/api/control/steam-launch-game" => Some("open-app"),
        "/api/control/open-url" => Some("open-url"),
        "/api/control/run-command" => Some("run-command"),
        "/api/control/open-project" => Some("file-workspace"),
        "/api/control/inspect-project" => Some("file-workspace"),
        "/api/control/read-project-file" => Some("file-content-read"),
        "/api/control/preview-project-file-edit" => Some("file-content-write"),
        "/api/control/preview-creative-document-edit" => Some("file-content-write"),
        "/api/control/apply-creative-document-edit" => Some("file-content-write"),
        "/api/control/rollback-creative-document-edit" => Some("file-content-write"),
        "/api/control/preview-project-file-patch" => Some("file-content-write"),
        "/api/control/apply-project-file-edit" => Some("file-content-write"),
        "/api/control/rollback-project-file-edit" => Some("file-content-write"),
        "/api/control/list-project-file-backups" => Some("file-content-write"),
        "/api/control/list-approved-project-file-backups" => Some("file-content-write"),
        "/api/control/export-project-file-backup" => Some("file-content-write"),
        "/api/control/delete-project-file-backup" => Some("file-content-write"),
        "/api/control/browser-action" => Some("browser-control"),
        _ => None,
    }
}

fn host_audit_log_path() -> PathBuf {
    if let Ok(path) = env::var("RITAV_AUDIT_LOG_PATH") {
        let path = PathBuf::from(path);
        return if path.is_absolute() {
            path
        } else {
            env::current_dir().unwrap_or_else(|_| PathBuf::from(".")).join(path)
        };
    }
    if let Ok(directory) = env::var("RITAV_DATA_DIR") {
        return PathBuf::from(directory).join("audit.jsonl");
    }
    #[cfg(windows)]
    {
        return env::var_os("LOCALAPPDATA")
            .map(PathBuf::from)
            .unwrap_or_else(|| env::current_dir().unwrap_or_else(|_| PathBuf::from(".")))
            .join("Ritav").join("PersonalHost").join("audit.jsonl");
    }
    #[cfg(target_os = "macos")]
    {
        return env::var_os("HOME")
            .map(PathBuf::from)
            .unwrap_or_else(|| env::current_dir().unwrap_or_else(|_| PathBuf::from(".")))
            .join("Library").join("Application Support").join("Ritav").join("PersonalHost").join("audit.jsonl");
    }
    #[cfg(all(unix, not(target_os = "macos")))]
    {
        return env::var_os("XDG_STATE_HOME")
            .map(PathBuf::from)
            .or_else(|| env::var_os("HOME").map(|home| PathBuf::from(home).join(".local").join("state")))
            .unwrap_or_else(|| env::current_dir().unwrap_or_else(|_| PathBuf::from(".")))
            .join("ritav").join("personal-host").join("audit.jsonl");
    }
    #[cfg(not(any(windows, unix)))]
    {
        env::current_dir().unwrap_or_else(|_| PathBuf::from(".")).join("ritav-audit.jsonl")
    }
}

/// Persists metadata only: raw targets, tokens, prompts and file contents are never logged.
fn append_host_audit(controller_id: &str, route: &str, capability: &str, outcome: &str, target: &str) {
    let path = host_audit_log_path();
    let Some(parent) = path.parent() else { return; };
    if fs::create_dir_all(parent).is_err() { return; }
    if fs::metadata(&path).map(|meta| meta.len() > MAX_AUDIT_LOG_BYTES).unwrap_or(false) {
        let backup = path.with_file_name("audit.jsonl.1");
        let _ = fs::remove_file(&backup);
        let _ = fs::rename(&path, backup);
    }
    let record = json!({
        "timestamp_ms": now_ms(),
        "controller_id": controller_id.chars().take(80).collect::<String>(),
        "route": route,
        "capability": capability,
        "outcome": outcome,
        "target_sha256": hex_encode(&Sha256::digest(target.as_bytes()))
    });
    let mut options = OpenOptions::new();
    options.create(true).append(true);
    #[cfg(unix)]
    {
        use std::os::unix::fs::OpenOptionsExt;
        options.mode(0o600);
    }
    if let Ok(mut file) = options.open(&path) {
        #[cfg(unix)]
        {
            use std::os::unix::fs::PermissionsExt;
            let _ = fs::set_permissions(&path, fs::Permissions::from_mode(0o600));
        }
        let _ = writeln!(file, "{}", record);
    }
}


fn hex_encode(bytes: &[u8]) -> String {
    let mut output = String::with_capacity(bytes.len() * 2);
    for byte in bytes {
        output.push_str(&format!("{:02x}", byte));
    }
    output
}

fn hex_decode(input: &str) -> Option<Vec<u8>> {
    if input.len() % 2 != 0 || !input.bytes().all(|byte| byte.is_ascii_hexdigit()) {
        return None;
    }
    (0..input.len())
        .step_by(2)
        .map(|index| u8::from_str_radix(&input[index..index + 2], 16).ok())
        .collect()
}

fn generate_pairing_token() -> Result<String, String> {
    if let Ok(value) = env::var("RITAV_PAIRING_TOKEN") {
        let token = value.trim();
        if token.len() != 64 || hex_decode(token).map(|bytes| bytes.len()) != Some(32) {
            return Err(
                "RITAV_PAIRING_TOKEN must be exactly 64 hexadecimal characters (32 random bytes)."
                    .to_string(),
            );
        }
        return Ok(token.to_string());
    }

    let mut random = [0u8; 32];
    getrandom::getrandom(&mut random)
        .map_err(|error| format!("Operating-system CSPRNG unavailable: {error}"))?;
    Ok(format!("RITAV-{}", hex_encode(&random)))
}

fn secure_token_eq(provided: &str, expected: &str) -> bool {
    if provided.len() != expected.len() {
        return false;
    }
    let mut difference = 0u8;
    for (left, right) in provided.bytes().zip(expected.bytes()) {
        difference |= left ^ right;
    }
    difference == 0
}

fn make_signature(secret: &str, message: &str) -> String {
    let mut mac = HmacSha256::new_from_slice(secret.as_bytes())
        .expect("HMAC accepts keys of any length");
    mac.update(message.as_bytes());
    hex_encode(&mac.finalize().into_bytes())
}

fn constant_time_signature_verify(secret: &str, message: &str, signature: &str) -> bool {
    let Some(signature_bytes) = hex_decode(signature) else {
        return false;
    };
    if signature_bytes.len() != 32 {
        return false;
    }
    let Ok(mut mac) = HmacSha256::new_from_slice(secret.as_bytes()) else {
        return false;
    };
    mac.update(message.as_bytes());
    mac.verify_slice(&signature_bytes).is_ok()
}

fn read_bounded_line(reader: &mut BufReader<TcpStream>, limit: usize) -> Result<String, String> {
    let mut bytes = Vec::with_capacity(128);
    loop {
        let mut byte = [0u8; 1];
        let count = reader.read(&mut byte).map_err(|error| error.to_string())?;
        if count == 0 {
            if bytes.is_empty() {
                return Err("Unexpected end of HTTP request.".to_string());
            }
            break;
        }
        bytes.push(byte[0]);
        if bytes.len() > limit {
            return Err("HTTP line exceeds its size limit.".to_string());
        }
        if byte[0] == b'\n' {
            break;
        }
    }
    String::from_utf8(bytes).map_err(|_| "HTTP headers must be valid UTF-8.".to_string())
}

fn read_http_request(stream: &mut TcpStream) -> Result<HttpRequest, String> {
    stream
        .set_read_timeout(Some(Duration::from_secs(5)))
        .map_err(|error| error.to_string())?;
    let cloned = stream.try_clone().map_err(|error| error.to_string())?;
    let mut reader = BufReader::new(cloned);

    let request_line = read_bounded_line(&mut reader, 2_048)?;
    let mut request_parts = request_line.split_whitespace();
    let method = request_parts.next().unwrap_or("").to_ascii_uppercase();
    let target = request_parts.next().unwrap_or("");
    let version = request_parts.next().unwrap_or("");
    if method.is_empty()
        || target.is_empty()
        || request_parts.next().is_some()
        || !(version == "HTTP/1.1" || version == "HTTP/1.0")
    {
        return Err("Malformed HTTP request line.".to_string());
    }
    if target.len() > 2_048 || !target.starts_with('/') || target.contains('#') {
        return Err("Invalid request target.".to_string());
    }

    let mut headers = HashMap::new();
    let mut header_bytes = request_line.len();
    let mut content_length: Option<usize> = None;
    loop {
        let line = read_bounded_line(&mut reader, MAX_HEADER_BYTES)?;
        let read = line.len();
        header_bytes += read;
        if header_bytes > MAX_HEADER_BYTES {
            return Err("HTTP headers exceed the 16 KiB limit.".to_string());
        }
        if line == "\r\n" || line == "\n" {
            break;
        }
        let line = line.trim_end_matches(&['\r', '\n'][..]);
        if line.bytes().any(|byte| (byte < 0x20 && byte != b'\t') || byte == 0x7f) {
            return Err("Invalid control character in HTTP header.".to_string());
        }
        let (name, value) = line
            .split_once(':')
            .ok_or_else(|| "Malformed HTTP header.".to_string())?;
        let key = name.trim().to_ascii_lowercase();
        if !key.bytes().all(|byte| byte.is_ascii_alphanumeric() || byte == b'-') {
            return Err("Invalid HTTP header name.".to_string());
        }
        let value = value.trim().to_string();
        if key.is_empty() || headers.contains_key(&key) {
            return Err("Empty or duplicate HTTP header.".to_string());
        }
        if key == "transfer-encoding" {
            return Err("Transfer-Encoding is not supported.".to_string());
        }
        if key == "content-length" {
            let parsed = value
                .parse::<usize>()
                .map_err(|_| "Invalid Content-Length.".to_string())?;
            if parsed > MAX_BODY_BYTES {
                return Err("Request body exceeds the 8 KiB limit.".to_string());
            }
            content_length = Some(parsed);
        }
        headers.insert(key, value);
    }

    let body_length = content_length.unwrap_or(0);
    let mut body_bytes = vec![0u8; body_length];
    reader
        .read_exact(&mut body_bytes)
        .map_err(|_| "Incomplete HTTP request body.".to_string())?;
    let body = String::from_utf8(body_bytes)
        .map_err(|_| "Request body must be valid UTF-8 JSON.".to_string())?;

    Ok(HttpRequest {
        method,
        path: target.to_string(),
        headers,
        body,
    })
}

fn send_http(stream: &mut TcpStream, status: &str, content_type: &str, body: &str) {
    let response = format!(
        "HTTP/1.1 {}\r\nContent-Type: {}\r\nContent-Length: {}\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nReferrer-Policy: no-referrer\r\nCache-Control: no-store\r\nContent-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; frame-ancestors 'none'\r\nConnection: close\r\n\r\n{}",
        status,
        content_type,
        body.as_bytes().len(),
        body
    );
    let _ = stream.write_all(response.as_bytes());
    let _ = stream.flush();
}

fn json_response(stream: &mut TcpStream, status: &str, value: Value) {
    send_http(stream, status, "application/json; charset=utf-8", &value.to_string());
}

fn dashboard_html() -> String {
    format!(
        r##"<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; base-uri 'none'; form-action 'none'">
<title>Ritav Personal Host</title>
<style>
:root{{color-scheme:dark;--bg:#070c15;--card:#101a2c;--border:#1e3352;--cyan:#00e5cc;--text:#eef6ff;--muted:#9bb1cc}}
*{{box-sizing:border-box;font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif}}
body{{margin:0;background:radial-gradient(circle at top,#102542,var(--bg) 58%);color:var(--text);min-height:100vh;padding:24px}}
main{{max-width:760px;margin:5vh auto;display:grid;gap:16px}}
section{{background:var(--card);border:1px solid var(--border);border-radius:18px;padding:22px}}
h1{{color:var(--cyan);margin:0 0 8px;font-size:25px}}
p{{line-height:1.55;color:var(--muted)}}.tag{{display:inline-block;border:1px solid #2b806f;border-radius:20px;padding:5px 10px;color:#8bffda;font-size:12px}}
</style></head>
<body><main><section><span class="tag">RITAV PERSONAL HOST • {os}</span>
<h1>Desktop bridge is running</h1>
<p>This page is a local status screen only. It does not contain your pairing token and cannot issue computer-control commands.</p>
<p><strong>Secure by default:</strong> the host listens on 127.0.0.1. LAN access is disabled unless the owner explicitly configures it.</p>
<p><strong>Pairing:</strong> copy the pairing token from the host's local launch terminal into the Ritav app. Never share it in screenshots, chats, or public logs.</p>
<p><strong>Remote terminal:</strong> arbitrary shell execution is disabled. The command endpoint only allows a small set of read-only diagnostic commands.</p>
<p><strong>Browser actions:</strong> optional and disabled by default. They require the owner to grant browser-control, set exact HTTPS origins in RITAV_BROWSER_ALLOWED_ORIGINS, and attach only to a dedicated Chrome/Chromium profile on loopback. Never use your everyday browser profile.</p>
<p><strong>Network:</strong> this host does not provide an internet relay or TLS endpoint. For cross-network access, use a trusted VPN such as Tailscale; do not port-forward this HTTP service to the public internet.</p>
</section></main></body></html>"##,
        os = detect_os_name()
    )
}

fn open_url_in_os_browser(url: &str) -> Result<String, String> {
    let clean = url.trim();
    if !(clean.starts_with("http://") || clean.starts_with("https://"))
        || clean.chars().any(|character| character.is_control() || character.is_whitespace())
    {
        return Err("Only valid http:// and https:// URLs without whitespace are allowed.".to_string());
    }

    #[cfg(target_os = "windows")]
    let result = Command::new("explorer.exe").arg(clean).spawn();
    #[cfg(target_os = "macos")]
    let result = Command::new("open").arg(clean).spawn();
    #[cfg(target_os = "linux")]
    let result = Command::new("xdg-open").arg(clean).spawn();
    #[cfg(not(any(target_os = "windows", target_os = "macos", target_os = "linux")))]
    let result: Result<std::process::Child, std::io::Error> = Err(std::io::Error::new(
        std::io::ErrorKind::Unsupported,
        "Unsupported OS",
    ));

    result
        .map(|_| format!("Opened URL on {}.", detect_os_name()))
        .map_err(|error| format!("Failed to open URL: {error}"))
}

fn open_native_app(app_name: &str) -> Result<String, String> {
    desktop_adapters::launch(app_name)
}

/// Only launches a narrowly defined set of read-only diagnostics; no shell is involved.
fn run_safe_command(command: &str) -> Result<String, String> {
    let clean = command.trim();
    if clean.is_empty() || clean.len() > 120 || clean.chars().any(|character| character.is_control()) {
        return Err("Command is empty or too long.".to_string());
    }
    if clean.split_whitespace().count() != 1 {
        return Err("Only a single allowlisted diagnostic command without arguments is accepted.".to_string());
    }
    let firewall = inspect_outbound_payload(clean);
    if !firewall.allowed {
        return Err(format!("Blocked by security firewall ({}).", firewall.rule));
    }

    let allowed = if cfg!(target_os = "windows") {
        ["whoami", "hostname", "systeminfo"]
    } else {
        ["whoami", "hostname", "uname"]
    };
    if !allowed.iter().any(|item| clean.eq_ignore_ascii_case(item)) {
        return Err("Remote shell is disabled. Allowed read-only diagnostics: whoami, hostname, uname (Windows: systeminfo).".to_string());
    }

    let output = Command::new(clean)
        .output()
        .map_err(|error| format!("Diagnostic command failed: {error}"))?;
    let stdout = String::from_utf8_lossy(&output.stdout).trim().to_string();
    let stderr = String::from_utf8_lossy(&output.stderr).trim().to_string();
    let combined = match (stdout.is_empty(), stderr.is_empty()) {
        (false, true) => stdout,
        (true, false) => stderr,
        (false, false) => format!("{stdout}\n{stderr}"),
        (true, true) => format!("Diagnostic completed (exit {}).", output.status.code().unwrap_or(0)),
    };
    Ok(combined.chars().take(1_800).collect())
}

fn collect_system_info() -> String {
    let user = env::var("USERNAME")
        .or_else(|_| env::var("USER"))
        .unwrap_or_else(|_| "Owner".to_string());
    let cpus = thread::available_parallelism()
        .map(|value| value.get())
        .unwrap_or(1);
    format!(
        "OS: {} ({}) | Host: {} | User: {} | CPU Cores: {}",
        detect_os_name(),
        env::consts::ARCH,
        detect_hostname(),
        user,
        cpus
    )
}

fn verify_signed_post(
    request: &HttpRequest,
    token: &str,
    nonce_cache: &Mutex<HashMap<String, u64>>,
) -> Result<(), String> {
    let timestamp = request
        .headers
        .get("x-ritav-timestamp")
        .ok_or_else(|| "Missing signed-request timestamp.".to_string())?
        .parse::<u64>()
        .map_err(|_| "Invalid signed-request timestamp.".to_string())?;
    let current = now_ms();
    if current.abs_diff(timestamp) > SIGNATURE_WINDOW_MS {
        return Err("Signed request expired; check the controller clock and retry.".to_string());
    }

    let nonce = request
        .headers
        .get("x-ritav-nonce")
        .ok_or_else(|| "Missing signed-request nonce.".to_string())?;
    if nonce.len() < 16
        || nonce.len() > 128
        || !nonce
            .bytes()
            .all(|byte| byte.is_ascii_alphanumeric() || byte == b'-' || byte == b'_')
    {
        return Err("Invalid signed-request nonce.".to_string());
    }
    let signature = request
        .headers
        .get("x-ritav-signature")
        .ok_or_else(|| "Missing request HMAC signature.".to_string())?;
    let canonical = format!(
        "{}|{}|{}|{}|{}",
        request.method, request.path, timestamp, nonce, request.body
    );
    if !constant_time_signature_verify(token, &canonical, signature) {
        return Err("Request HMAC verification failed.".to_string());
    }

    let mut cache = nonce_cache
        .lock()
        .map_err(|_| "Request replay guard is unavailable.".to_string())?;
    cache.retain(|_, expires| *expires >= current);
    if cache.contains_key(nonce) {
        return Err("Duplicate request nonce; replay rejected.".to_string());
    }
    if cache.len() >= MAX_NONCE_CACHE {
        return Err("Request replay guard is at capacity; retry shortly.".to_string());
    }
    cache.insert(nonce.clone(), timestamp + SIGNATURE_WINDOW_MS);
    Ok(())
}

fn verify_optional_health_signature(request: &HttpRequest, token: &str) -> Result<(), String> {
    let Some(signature) = request.headers.get("x-ritav-signature") else {
        return Ok(()); // Token-only health probes remain compatible with the iOS companion.
    };
    let timestamp = request
        .headers
        .get("x-ritav-timestamp")
        .ok_or_else(|| "Missing health-probe timestamp.".to_string())?
        .parse::<u64>()
        .map_err(|_| "Invalid health-probe timestamp.".to_string())?;
    if now_ms().abs_diff(timestamp) > SIGNATURE_WINDOW_MS {
        return Err("Health-probe signature expired.".to_string());
    }
    let device_id = request
        .headers
        .get("x-ritav-device-id")
        .ok_or_else(|| "Missing health-probe device ID.".to_string())?;
    let canonical = format!("GET|/api/health|{}|{}", timestamp, device_id);
    if constant_time_signature_verify(token, &canonical, signature) {
        Ok(())
    } else {
        Err("Health-probe HMAC verification failed.".to_string())
    }
}

fn handle_client(
    mut stream: TcpStream,
    token: Arc<String>,
    nonce_cache: Arc<Mutex<HashMap<String, u64>>>,
) {
    let _ = stream.set_write_timeout(Some(Duration::from_secs(5)));
    let request = match read_http_request(&mut stream) {
        Ok(request) => request,
        Err(message) => {
            json_response(&mut stream, "400 Bad Request", json!({"ok": false, "message": message}));
            return;
        }
    };

    if request.path == "/" || request.path == "/index.html" {
        if request.method != "GET" {
            json_response(&mut stream, "405 Method Not Allowed", json!({"ok": false, "message": "GET required."}));
            return;
        }
        send_http(&mut stream, "200 OK", "text/html; charset=utf-8", &dashboard_html());
        return;
    }

    let provided_token = request.headers.get("x-ritav-token").map(String::as_str).unwrap_or("");
    if !secure_token_eq(provided_token, token.as_str()) {
        json_response(&mut stream, "401 Unauthorized", json!({"ok": false, "message": "Unauthorized: missing or invalid pairing token."}));
        return;
    }

    if request.path == "/api/health" {
        if request.method != "GET" {
            json_response(&mut stream, "405 Method Not Allowed", json!({"ok": false, "message": "GET required."}));
            return;
        }
        if let Err(message) = verify_optional_health_signature(&request, token.as_str()) {
            json_response(&mut stream, "401 Unauthorized", json!({"ok": false, "message": message}));
            return;
        }
        json_response(
            &mut stream,
            "200 OK",
            json!({
                "ok": true,
                "os": detect_os_name(),
                "arch": env::consts::ARCH,
                "hostname": detect_hostname(),
                "version": "2.3.0",
                "firewall": "active",
                "remote_shell": "disabled",
                "capabilities": configured_host_capabilities(),
                "adapters": desktop_adapters::detect_installed_adapters()
                    .iter()
                    .map(|adapter| json!({
                        "id": adapter.id,
                        "displayName": adapter.display_name,
                        "version": adapter.version
                    }))
                    .collect::<Vec<_>>(),
                "transport_mode": "direct-lan-vpn",
                "relay_supported": false,
                "audit_log": "local-jsonl"
            }),
        );
        return;
    }

    if request.method != "POST" {
        json_response(&mut stream, "405 Method Not Allowed", json!({"ok": false, "message": "POST required."}));
        return;
    }
    if request.path.contains('?') {
        json_response(&mut stream, "400 Bad Request", json!({"ok": false, "message": "Query parameters are not supported on control endpoints."}));
        return;
    }
    if !request.headers.get("content-type").map(|value| value.to_ascii_lowercase().starts_with("application/json")).unwrap_or(false) {
        json_response(&mut stream, "415 Unsupported Media Type", json!({"ok": false, "message": "Content-Type application/json required."}));
        return;
    }
    if let Err(message) = verify_signed_post(&request, token.as_str(), &nonce_cache) {
        json_response(&mut stream, "401 Unauthorized", json!({"ok": false, "message": message}));
        return;
    }

    let payload: Value = match serde_json::from_str(&request.body) {
        Ok(value) => value,
        Err(_) => {
            json_response(&mut stream, "400 Bad Request", json!({"ok": false, "message": "Malformed JSON request body."}));
            return;
        }
    };
    let target_value = if request.path == "/api/control/browser-action"
        || request.path == "/api/control/preview-project-file-edit"
        || request.path == "/api/control/preview-creative-document-edit"
        || request.path == "/api/control/apply-creative-document-edit"
        || request.path == "/api/control/rollback-creative-document-edit"
        || request.path == "/api/control/apply-project-file-edit"
        || request.path == "/api/control/rollback-project-file-edit"
        || request.path == "/api/control/list-project-file-backups"
        || request.path == "/api/control/list-approved-project-file-backups" {
        // Browser commands are nested JSON values so their content is encoded only once
        // and does not expand unpredictably against the bounded HTTP request body.
        payload.get("target").map(Value::to_string).unwrap_or_default()
    } else {
        ["target", "app", "url", "command"]
            .iter()
            .find_map(|key| payload.get(*key).and_then(Value::as_str))
            .unwrap_or("")
            .to_string()
    };
    let target = target_value.trim();

    let header_controller = request.headers.get("x-ritav-device-id").map(String::as_str);
    let body_controller = payload.get("controllerId").and_then(Value::as_str);
    if let (Some(header_id), Some(body_id)) = (header_controller, body_controller) {
        if header_id != body_id {
            json_response(&mut stream, "401 Unauthorized", json!({"ok": false, "message": "Controller identity does not match the signed request body."}));
            return;
        }
    }
    let controller_id = body_controller.or(header_controller).unwrap_or("unidentified-controller");
    let Some(capability) = required_host_capability(&request.path) else {
        json_response(&mut stream, "404 Not Found", json!({"ok": false, "message": "Unknown endpoint."}));
        return;
    };
    if !configured_host_capabilities().contains(&capability) {
        append_host_audit(controller_id, &request.path, capability, "DENIED_HOST_CAPABILITY", target);
        json_response(
            &mut stream,
            "403 Forbidden",
            json!({"ok": false, "message": format!("Host owner policy denied '{}'. Configure RITAV_ALLOWED_CAPABILITIES on the desktop host to grant it.", capability)}),
        );
        return;
    }

    let result = match request.path.as_str() {
        "/api/control/open-app" => open_native_app(target),
        "/api/control/steam-discover" => desktop_adapters::discover_steam_games(),
        "/api/control/steam-launch-game" => desktop_adapters::launch_steam_game(target),
        "/api/control/open-project" => desktop_adapters::open_project(target),
        "/api/control/inspect-project" => desktop_adapters::inspect_project_workspace(target),
        "/api/control/read-project-file" => desktop_adapters::read_vscode_file(target),
        "/api/control/preview-project-file-edit" => desktop_adapters::preview_vscode_file_edit(target),
        "/api/control/preview-creative-document-edit" => desktop_adapters::preview_inkscape_svg_edit(target),
        "/api/control/apply-creative-document-edit" => desktop_adapters::apply_inkscape_svg_edit(target),
        "/api/control/rollback-creative-document-edit" => desktop_adapters::rollback_inkscape_svg_edit(target),
        "/api/control/preview-project-file-patch" => desktop_adapters::preview_vscode_structured_file_patch(target),
        "/api/control/apply-project-file-edit" => desktop_adapters::apply_vscode_file_edit(target),
        "/api/control/rollback-project-file-edit" => desktop_adapters::rollback_vscode_file_edit(target),
        "/api/control/list-project-file-backups" => desktop_adapters::list_vscode_file_backups(target),
        "/api/control/list-approved-project-file-backups" => desktop_adapters::list_vscode_file_backups_for_approved_roots(target),
        "/api/control/export-project-file-backup" => desktop_adapters::export_vscode_file_backup(target),
        "/api/control/delete-project-file-backup" => desktop_adapters::delete_vscode_file_backup(target),
        "/api/control/open-url" => open_url_in_os_browser(target),
        "/api/control/run-command" => run_safe_command(target),
        "/api/control/browser-action" => {
            let allowlist = env::var("RITAV_BROWSER_ALLOWED_ORIGINS")
                .ok()
                .and_then(|value| browser_control::parse_allowed_origins(&value).ok())
                .unwrap_or_default();
            let port = env::var("RITAV_CHROME_DEBUGGING_PORT")
                .ok()
                .and_then(|value| value.parse::<u16>().ok())
                .unwrap_or(9222);
            browser_control::execute_browser_action(target, &allowlist, port)
        }
        "/api/control/system-info" => Ok(collect_system_info()),
        _ => {
            json_response(&mut stream, "404 Not Found", json!({"ok": false, "message": "Unknown endpoint."}));
            return;
        }
    };
    append_host_audit(controller_id, &request.path, capability, if result.is_ok() { "EXECUTED" } else { "FAILED_OR_BLOCKED" }, target);

    match result {
        Ok(output) => json_response(&mut stream, "200 OK", json!({"ok": true, "os": detect_os_name(), "output": output})),
        Err(message) => json_response(&mut stream, "403 Forbidden", json!({"ok": false, "message": message})),
    }
}

fn main() {
    let port = env::var("RITAV_PORT")
        .ok()
        .and_then(|value| value.parse::<u16>().ok())
        .unwrap_or(DEFAULT_PORT);
    let bind_address = env::var("RITAV_BIND_ADDRESS").unwrap_or_else(|_| "127.0.0.1".to_string());
    let bind_ip = match bind_address.parse::<IpAddr>() {
        Ok(value) => value,
        Err(_) => {
            eprintln!("Invalid RITAV_BIND_ADDRESS. Use an IP address such as 127.0.0.1 or 0.0.0.0.");
            std::process::exit(2);
        }
    };
    if !bind_ip.is_loopback() {
        let explicit_opt_in = env::var("RITAV_ALLOW_INSECURE_LAN")
            .map(|value| value.eq_ignore_ascii_case("true"))
            .unwrap_or(false);
        if !explicit_opt_in {
            eprintln!("Refusing non-loopback bind. Set RITAV_ALLOW_INSECURE_LAN=true only on a trusted private network, or keep the default 127.0.0.1.");
            std::process::exit(2);
        }
        if !bind_ip.is_unspecified() && !is_private_or_mesh_ip(bind_ip) {
            eprintln!("Refusing public bind address. Use a private LAN/VPN address (RFC1918, Tailscale/CGNAT, or IPv6 ULA) only.");
            std::process::exit(2);
        }
    }

    let token = match generate_pairing_token() {
        Ok(value) => Arc::new(value),
        Err(message) => {
            eprintln!("Unable to initialize secure pairing: {message}");
            std::process::exit(2);
        }
    };

    let listener = TcpListener::bind((bind_ip, port)).unwrap_or_else(|error| {
        eprintln!("Failed to bind {}:{}: {}", bind_ip, port, error);
        std::process::exit(1);
    });
    let nonce_cache = Arc::new(Mutex::new(HashMap::<String, u64>::new()));
    let active_connections = Arc::new(AtomicUsize::new(0));
    let dashboard_ip = if bind_ip.is_loopback() || bind_ip.is_unspecified() {
        "127.0.0.1".parse::<IpAddr>().expect("valid loopback address")
    } else {
        bind_ip
    };
    let local_url = http_url_for_ip(dashboard_ip, port);

    println!("==============================================================");
    println!("  Ritav Personal Host ({})", detect_os_name());
    println!("  Local Dashboard : {}", local_url);
    println!("  Bind Address    : {}:{}", bind_ip, port);
    if bind_ip.is_unspecified() {
        if let Some(lan_ip) = detect_lan_ip() {
            println!("  Device URL      : {}", http_url_for_ip(lan_ip, port));
        }
    } else if !bind_ip.is_loopback() {
        println!("  Device URL      : {}", http_url_for_ip(bind_ip, port));
    }
    println!("  Pairing Token   : {}", token);
    println!("  Remote Shell    : DISABLED (read-only diagnostics only)");
    println!("  Auth            : Pairing token + HMAC-SHA256 + nonce for POST");
    if !bind_ip.is_loopback() {
        println!("  WARNING         : HTTP is not encrypted; restrict to a trusted VPN/LAN.");
        println!("  WARNING         : Never port-forward this service to the public internet.");
    }
    println!("==============================================================");

    if env::var("RITAV_NO_BROWSER").is_err() {
        #[cfg(target_os = "windows")]
        let _ = Command::new("explorer.exe").arg(&local_url).spawn();
        #[cfg(target_os = "macos")]
        let _ = Command::new("open").arg(&local_url).spawn();
        #[cfg(target_os = "linux")]
        let _ = Command::new("xdg-open").arg(&local_url).spawn();
    }

    for incoming in listener.incoming() {
        match incoming {
            Ok(stream) => {
                let current = active_connections.fetch_add(1, Ordering::SeqCst);
                if current >= MAX_ACTIVE_CONNECTIONS {
                    active_connections.fetch_sub(1, Ordering::SeqCst);
                    let mut rejected = stream;
                    json_response(&mut rejected, "503 Service Unavailable", json!({"ok": false, "message": "Host is busy; retry shortly."}));
                    continue;
                }
                let token_copy = Arc::clone(&token);
                let cache_copy = Arc::clone(&nonce_cache);
                let active_copy = Arc::clone(&active_connections);
                thread::spawn(move || {
                    let _guard = ActiveConnection(active_copy);
                    handle_client(stream, token_copy, cache_copy);
                });
            }
            Err(error) => eprintln!("Incoming connection failed: {error}"),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn token_comparison_accepts_only_exact_match() {
        assert!(secure_token_eq("abc123", "abc123"));
        assert!(!secure_token_eq("abc123", "abc124"));
        assert!(!secure_token_eq("abc", "abcd"));
    }

    #[test]
    fn non_loopback_specific_bind_must_be_private_or_mesh_address() {
        assert!(is_private_or_mesh_ip("192.168.1.10".parse().unwrap()));
        assert!(is_private_or_mesh_ip("100.80.1.2".parse().unwrap()));
        assert!(!is_private_or_mesh_ip("8.8.8.8".parse().unwrap()));
    }

    #[test]
    fn signature_verification_rejects_invalid_hex_and_wrong_secret() {
        let secret = "a sufficiently long test secret";
        let message = "POST|/api/control/system-info|1000|0123456789abcdef|{}";
        let valid = make_signature(secret, message);
        assert!(constant_time_signature_verify(secret, message, &valid));
        assert!(!constant_time_signature_verify(secret, message, "not-hex"));
        assert!(!constant_time_signature_verify("wrong secret", message, &valid));
    }

    #[test]
    fn signed_post_rejects_reused_nonce() {
        let secret = "pairing-secret-for-tests";
        let timestamp = now_ms();
        let nonce = "01234567-89ab-cdef-0123-456789abcdef";
        let body = r#"{"target":"hostname"}"#;
        let message = format!("POST|/api/control/run-command|{}|{}|{}", timestamp, nonce, body);
        let signature = make_signature(secret, &message);
        let mut headers = HashMap::new();
        headers.insert("x-ritav-timestamp".to_string(), timestamp.to_string());
        headers.insert("x-ritav-nonce".to_string(), nonce.to_string());
        headers.insert("x-ritav-signature".to_string(), signature);
        let request = HttpRequest {
            method: "POST".to_string(),
            path: "/api/control/run-command".to_string(),
            headers,
            body: body.to_string(),
        };
        let cache = Mutex::new(HashMap::new());
        assert!(verify_signed_post(&request, secret, &cache).is_ok());
        assert!(verify_signed_post(&request, secret, &cache).is_err());
    }

    #[test]
    fn host_capability_parser_is_allowlisted_and_case_insensitive() {
        let parsed = parse_host_capabilities("SYSTEM-INFO, open-app, unknown, run-command");
        assert!(parsed.contains("system-info"));
        assert!(parsed.contains("open-app"));
        assert!(parsed.contains("run-command"));
        assert!(parse_host_capabilities("browser-control").contains("browser-control"));
        assert!(parse_host_capabilities("file-workspace").contains("file-workspace"));
        assert!(parse_host_capabilities("file-content-read").contains("file-content-read"));
        assert!(parse_host_capabilities("file-content-write").contains("file-content-write"));
        assert!(parse_host_capabilities("steam-library-read").contains("steam-library-read"));
        assert!(!parsed.contains("unknown"));
        assert!(!parsed.contains("open-url"));
    }

    #[test]
    fn host_routes_require_independent_owner_capability_grants() {
        let allowed = parse_host_capabilities("system-info,open-url");
        assert_eq!(required_host_capability("/api/control/system-info"), Some("system-info"));
        assert_eq!(required_host_capability("/api/control/open-url"), Some("open-url"));
        assert_eq!(required_host_capability("/api/control/open-app"), Some("open-app"));
        assert_eq!(required_host_capability("/api/control/steam-discover"), Some("steam-library-read"));
        assert_eq!(required_host_capability("/api/control/steam-launch-game"), Some("open-app"));
        assert_eq!(required_host_capability("/api/control/run-command"), Some("run-command"));
        assert_eq!(required_host_capability("/api/control/open-project"), Some("file-workspace"));
        assert_eq!(required_host_capability("/api/control/inspect-project"), Some("file-workspace"));
        assert_eq!(required_host_capability("/api/control/read-project-file"), Some("file-content-read"));
        assert_eq!(required_host_capability("/api/control/preview-project-file-edit"), Some("file-content-write"));
        assert_eq!(required_host_capability("/api/control/preview-creative-document-edit"), Some("file-content-write"));
        assert_eq!(required_host_capability("/api/control/apply-creative-document-edit"), Some("file-content-write"));
        assert_eq!(required_host_capability("/api/control/rollback-creative-document-edit"), Some("file-content-write"));
        assert_eq!(required_host_capability("/api/control/browser-action"), Some("browser-control"));
        assert!(allowed.contains(required_host_capability("/api/control/system-info").unwrap()));
        assert!(!allowed.contains(required_host_capability("/api/control/open-app").unwrap()));
        assert!(!allowed.contains(required_host_capability("/api/control/run-command").unwrap()));
        assert_eq!(required_host_capability("/api/relay/dispatch"), None);
    }

    #[test]
    fn host_default_capability_policy_is_telemetry_only() {
        let defaults = parse_host_capabilities("system-info");
        assert_eq!(defaults.len(), 1);
        assert!(defaults.contains("system-info"));
        assert!(!defaults.contains("open-app"));
        assert!(!defaults.contains("open-url"));
        assert!(!defaults.contains("run-command"));
        assert!(!defaults.contains("file-workspace"));
        assert!(!defaults.contains("file-content-read"));
        assert!(!defaults.contains("file-content-write"));
        assert!(!defaults.contains("browser-control"));
        assert!(!defaults.contains("steam-library-read"));
    }

    #[test]
    fn read_only_command_policy_rejects_shell_syntax_and_unknown_programs() {
        assert!(run_safe_command("hostname; whoami").is_err());
        assert!(run_safe_command("rm").is_err());
        assert!(run_safe_command("python -c").is_err());
    }
}
