//! Ritav Agi-Agent — Native Desktop App & Zero-Trust Multi-OS Control Server
//! Compiles into standalone native executables:
//!   - Windows: ritav-agi-agent.exe (double-click to open UI & control Windows PC)
//!   - macOS:   Ritav Agi-Agent.app (double-click to open UI & control Mac)
//!   - Linux:   ritav-agi-agent     (run to open UI & control Linux workstation)
//!
//! Zero external dependencies (pure Rust std + ritav_security_core) for fast,
//! reproducible, verifiable cross-platform builds.

use ritav_security_core::inspect_outbound_payload;
use std::collections::HashMap;
use std::env;
use std::io::{Read, Write};
use std::net::{TcpListener, TcpStream, UdpSocket};
use std::process::Command;
use std::sync::Arc;
use std::thread;
use std::time::{SystemTime, UNIX_EPOCH};

const DEFAULT_PORT: u16 = 7742;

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

fn detect_lan_ip() -> String {
    if let Ok(sock) = UdpSocket::bind("0.0.0.0:0") {
        if sock.connect("8.8.8.8:80").is_ok() {
            if let Ok(addr) = sock.local_addr() {
                return addr.ip().to_string();
            }
        }
    }
    "127.0.0.1".to_string()
}

fn generate_pairing_token() -> String {
    if let Ok(env_tok) = env::var("RITAV_PAIRING_TOKEN") {
        let trimmed = env_tok.trim().to_string();
        if trimmed.len() >= 6 {
            return trimmed;
        }
    }
    let nanos = SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|d| d.as_nanos())
        .unwrap_or(987654321);
    let pid = std::process::id() as u128;
    let mixed = nanos ^ (pid << 21) ^ 0x5A3C_9F11_7B2E;
    format!("RITAV-{:04X}-{:04X}", (mixed >> 16) & 0xFFFF, mixed & 0xFFFF)
}

fn json_escape(input: &str) -> String {
    let mut out = String::with_capacity(input.len() + 8);
    for ch in input.chars() {
        match ch {
            '"' => out.push_str("\\\""),
            '\\' => out.push_str("\\\\"),
            '\n' => out.push_str("\\n"),
            '\r' => out.push_str("\\r"),
            '\t' => out.push_str("\\t"),
            c if (c as u32) < 0x20 => {}
            c => out.push(c),
        }
    }
    out
}

fn extract_json_string(body: &str, key: &str) -> String {
    let pattern = format!("\"{}\"", key);
    let Some(pos) = body.find(&pattern) else {
        return String::new();
    };
    let rest = &body[pos + pattern.len()..];
    let Some(colon) = rest.find(':') else {
        return String::new();
    };
    let after_colon = rest[colon + 1..].trim_start();
    if !after_colon.starts_with('"') {
        return String::new();
    }
    let mut chars = after_colon[1..].chars();
    let mut result = String::new();
    let mut escaped = false;
    while let Some(c) = chars.next() {
        if escaped {
            match c {
                'n' => result.push('\n'),
                'r' => result.push('\r'),
                't' => result.push('\t'),
                '"' => result.push('"'),
                '\\' => result.push('\\'),
                other => result.push(other),
            }
            escaped = false;
        } else if c == '\\' {
            escaped = true;
        } else if c == '"' {
            break;
        } else {
            result.push(c);
        }
    }
    result
}

fn is_catastrophic_command(cmd: &str) -> bool {
    let lower = cmd.to_lowercase();
    let blocked = [
        "rm -rf /",
        "rm -rf /*",
        "format c:",
        "del /s /q c:\\",
        "rd /s /q c:\\",
        "mkfs.",
        "dd if=/dev/zero",
        ":(){ :|:& };:",
        "shutdown /p",
    ];
    blocked.iter().any(|pat| lower.contains(pat))
}

fn open_url_in_os_browser(url: &str) -> Result<String, String> {
    let clean = url.trim();
    if !(clean.starts_with("http://") || clean.starts_with("https://")) {
        return Err("Only http:// and https:// URLs are allowed.".to_string());
    }
    #[cfg(target_os = "windows")]
    let status = Command::new("cmd").args(["/C", "start", "", clean]).spawn();
    #[cfg(target_os = "macos")]
    let status = Command::new("open").arg(clean).spawn();
    #[cfg(target_os = "linux")]
    let status = Command::new("xdg-open").arg(clean).spawn();
    #[cfg(not(any(target_os = "windows", target_os = "macos", target_os = "linux")))]
    let status: Result<std::process::Child, std::io::Error> = Err(std::io::Error::new(
        std::io::ErrorKind::Unsupported,
        "Unsupported OS",
    ));

    status
        .map(|_| format!("Opened {} on {}.", clean, detect_os_name()))
        .map_err(|e| format!("Failed to open URL: {}", e))
}

fn open_native_app(app_name: &str) -> Result<String, String> {
    let clean = app_name.trim();
    if clean.is_empty() {
        return Err("App name is empty.".to_string());
    }
    if is_catastrophic_command(clean) {
        return Err("Blocked by Ritav Zero-Trust Safety Policy.".to_string());
    }
    #[cfg(target_os = "windows")]
    let spawn_res = Command::new("cmd").args(["/C", "start", "", clean]).spawn();
    #[cfg(target_os = "macos")]
    let spawn_res = Command::new("open").args(["-a", clean]).spawn();
    #[cfg(target_os = "linux")]
    let spawn_res = Command::new("sh")
        .args(["-c", &format!("nohup {} >/dev/null 2>&1 &", clean)])
        .spawn();
    #[cfg(not(any(target_os = "windows", target_os = "macos", target_os = "linux")))]
    let spawn_res: Result<std::process::Child, std::io::Error> = Err(std::io::Error::new(
        std::io::ErrorKind::Unsupported,
        "Unsupported OS",
    ));

    spawn_res
        .map(|_| format!("Launched '{}' on {}.", clean, detect_os_name()))
        .map_err(|e| format!("Could not launch '{}': {}", clean, e))
}

fn run_os_command(command: &str) -> Result<String, String> {
    let clean = command.trim();
    if clean.is_empty() {
        return Err("Command is empty.".to_string());
    }
    if is_catastrophic_command(clean) {
        return Err("Blocked by Ritav Zero-Trust Safety Policy (destructive command denied).".to_string());
    }
    let fw = inspect_outbound_payload(clean);
    if !fw.allowed {
        return Err(format!("Blocked by Rust Firewall ({}): {}", fw.rule, fw.message));
    }

    #[cfg(target_os = "windows")]
    let output_res = Command::new("powershell")
        .args(["-NoProfile", "-NonInteractive", "-Command", clean])
        .output();
    #[cfg(target_os = "macos")]
    let output_res = Command::new("zsh").args(["-c", clean]).output();
    #[cfg(target_os = "linux")]
    let output_res = Command::new("sh").args(["-c", clean]).output();
    #[cfg(not(any(target_os = "windows", target_os = "macos", target_os = "linux")))]
    let output_res: Result<std::process::Output, std::io::Error> = Err(std::io::Error::new(
        std::io::ErrorKind::Unsupported,
        "Unsupported OS",
    ));

    match output_res {
        Ok(out) => {
            let stdout = String::from_utf8_lossy(&out.stdout).trim().to_string();
            let stderr = String::from_utf8_lossy(&out.stderr).trim().to_string();
            let combined = match (stdout.is_empty(), stderr.is_empty()) {
                (false, true) => stdout,
                (true, false) => stderr,
                (false, false) => format!("{}\n{}", stdout, stderr),
                (true, true) => format!("Command completed (exit {}).", out.status.code().unwrap_or(0)),
            };
            Ok(combined.chars().take(1800).collect())
        }
        Err(e) => Err(format!("Execution failed: {}", e)),
    }
}

fn collect_system_info() -> String {
    let cwd = env::current_dir()
        .map(|p| p.display().to_string())
        .unwrap_or_else(|_| ".".to_string());
    let user = env::var("USERNAME")
        .or_else(|_| env::var("USER"))
        .unwrap_or_else(|_| "Owner".to_string());
    let cpus = thread::available_parallelism()
        .map(|n| n.get())
        .unwrap_or(1);
    format!(
        "OS: {} ({}) | Host: {} | User: {} | CPU Cores: {} | Dir: {}",
        detect_os_name(),
        env::consts::ARCH,
        detect_hostname(),
        user,
        cpus,
        cwd
    )
}

fn send_http(stream: &mut TcpStream, status: &str, content_type: &str, body: &str) {
    let response = format!(
        "HTTP/1.1 {}\r\nContent-Type: {}\r\nContent-Length: {}\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Allow-Headers: Content-Type, X-Ritav-Token\r\nAccess-Control-Allow-Methods: GET, POST, OPTIONS\r\nConnection: close\r\n\r\n{}",
        status,
        content_type,
        body.len(),
        body
    );
    let _ = stream.write_all(response.as_bytes());
    let _ = stream.flush();
}

fn build_dashboard_html(lan_url: &str, token: &str) -> String {
    format!(
        r##"<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1" />
<title>Ritav Agi-Agent Desktop ({os})</title>
<style>
  :root {{ --bg:#070C15; --card:#101A2C; --border:#1E3352; --cyan:#00E5CC; --mint:#2BFFB4; --amber:#FFB84D; --txt:#EEF6FF; --mut:#9BB1CC; }}
  * {{ box-sizing:border-box; font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif; }}
  body {{ margin:0; background:radial-gradient(circle at top,#102542,var(--bg) 55%); color:var(--txt); min-height:100vh; padding:24px; }}
  .wrap {{ max-width:920px; margin:0 auto; display:grid; gap:18px; }}
  .card {{ background:rgba(16,26,44,.9); border:1px solid var(--border); border-radius:20px; padding:20px; box-shadow:0 12px 32px rgba(0,0,0,.4); }}
  h1 {{ margin:0 0 6px; font-size:24px; color:var(--cyan); }}
  .badge {{ display:inline-block; padding:4px 10px; border-radius:999px; font-size:12px; font-weight:700; background:rgba(43,255,180,.15); color:var(--mint); border:1px solid rgba(43,255,180,.4); }}
  .row {{ display:flex; gap:10px; flex-wrap:wrap; align-items:center; }}
  input {{ flex:1; min-width:200px; background:#09111F; color:var(--txt); border:1px solid var(--border); border-radius:12px; padding:11px 14px; font-size:14px; }}
  button {{ background:linear-gradient(135deg,var(--cyan),var(--mint)); color:#04121E; border:none; border-radius:12px; padding:11px 16px; font-weight:700; cursor:pointer; }}
  button.sec {{ background:#16243D; color:var(--txt); border:1px solid var(--border); }}
  pre {{ background:#060B13; border:1px solid var(--border); border-radius:14px; padding:14px; overflow:auto; color:var(--mint); min-height:64px; white-space:pre-wrap; }}
  code {{ background:#09111F; padding:4px 8px; border-radius:8px; color:var(--amber); font-weight:700; }}
  p {{ color:var(--mut); line-height:1.5; }}
</style>
</head>
<body>
<div class="wrap">
  <div class="card">
    <span class="badge">LIVE • {os} NATIVE ENGINE • RUST ZERO-TRUST FIREWALL ACTIVE</span>
    <h1>Ritav Agi-Agent Desktop Control Center</h1>
    <p>Pair this {os} computer with your Android / iOS Ritav Agi-Agent app on the same Wi-Fi so your AI agents can launch desktop apps, open websites, and execute approved OS workflows.</p>
    <div class="row">
      <div><strong>LAN URL:</strong> <code id="lanUrl">{lan_url}</code></div>
      <div><strong>Pairing Token:</strong> <code id="tok">{token}</code></div>
      <button class="sec" onclick="navigator.clipboard.writeText('{lan_url} | Token: {token}')">Copy Pairing Details</button>
    </div>
  </div>
  <div class="card">
    <h2 style="margin-top:0;color:var(--mint);">Direct {os} OS Control Test</h2>
    <div class="row">
      <input id="target" placeholder="Enter app name (e.g. notepad / Safari / code), URL, or OS command..." />
      <button onclick="run('open-app')">Open App</button>
      <button class="sec" onclick="run('open-url')">Open URL</button>
      <button class="sec" onclick="run('run-command')">Run Command</button>
      <button class="sec" onclick="run('system-info')">OS Info</button>
    </div>
    <pre id="out">Ready. Enter an app, URL, or command above.</pre>
  </div>
</div>
<script>
const TOKEN = "{token}";
async function run(action) {{
  const val = document.getElementById('target').value;
  document.getElementById('out').textContent = 'Running ' + action + '...';
  try {{
    const res = await fetch('/api/control/' + action, {{
      method: 'POST',
      headers: {{ 'Content-Type': 'application/json', 'X-Ritav-Token': TOKEN }},
      body: JSON.stringify({{ target: val, app: val, url: val, command: val }})
    }});
    const data = await res.json();
    document.getElementById('out').textContent = data.output || data.message || JSON.stringify(data, null, 2);
  }} catch (err) {{
    document.getElementById('out').textContent = 'Error: ' + err;
  }}
}}
</script>
</body>
</html>"##,
        os = detect_os_name(),
        lan_url = lan_url,
        token = token
    )
}

fn handle_client(mut stream: TcpStream, token: Arc<String>, lan_url: Arc<String>) {
    let mut buf = [0u8; 16384];
    let Ok(n) = stream.read(&mut buf) else {
        return;
    };
    if n == 0 {
        return;
    }
    let req_str = String::from_utf8_lossy(&buf[..n]);
    let mut sections = req_str.splitn(2, "\r\n\r\n");
    let header_block = sections.next().unwrap_or("");
    let body = sections.next().unwrap_or("").trim();

    let mut lines = header_block.lines();
    let request_line = lines.next().unwrap_or("");
    let mut parts = request_line.split_whitespace();
    let method = parts.next().unwrap_or("GET");
    let path = parts.next().unwrap_or("/");

    if method == "OPTIONS" {
        send_http(&mut stream, "204 No Content", "text/plain", "");
        return;
    }

    let mut headers: HashMap<String, String> = HashMap::new();
    for line in lines {
        if let Some((k, v)) = line.split_once(':') {
            headers.insert(k.trim().to_lowercase(), v.trim().to_string());
        }
    }

    if path == "/" || path == "/index.html" {
        let html = build_dashboard_html(&lan_url, &token);
        send_http(&mut stream, "200 OK", "text/html; charset=utf-8", &html);
        return;
    }

    let provided_token = headers.get("x-ritav-token").map(|s| s.as_str()).unwrap_or("");
    if provided_token != token.as_str() {
        let err_json = r#"{"ok":false,"message":"Unauthorized: Missing or invalid X-Ritav-Token pairing header."}"#;
        send_http(&mut stream, "401 Unauthorized", "application/json", err_json);
        return;
    }

    if path == "/api/health" {
        let json = format!(
            r#"{{"ok":true,"os":"{}","arch":"{}","hostname":"{}","version":"2.1.0","firewall":"active"}}"#,
            json_escape(detect_os_name()),
            json_escape(env::consts::ARCH),
            json_escape(&detect_hostname())
        );
        send_http(&mut stream, "200 OK", "application/json", &json);
        return;
    }

    let target = {
        let t = extract_json_string(body, "target");
        if !t.is_empty() {
            t
        } else {
            let a = extract_json_string(body, "app");
            if !a.is_empty() {
                a
            } else {
                let u = extract_json_string(body, "url");
                if !u.is_empty() {
                    u
                } else {
                    extract_json_string(body, "command")
                }
            }
        }
    };

    let result = match path {
        "/api/control/open-app" => open_native_app(&target),
        "/api/control/open-url" => open_url_in_os_browser(&target),
        "/api/control/run-command" => run_os_command(&target),
        "/api/control/system-info" => Ok(collect_system_info()),
        _ => Err(format!("Unknown endpoint: {}", path)),
    };

    match result {
        Ok(output) => {
            let json = format!(
                r#"{{"ok":true,"os":"{}","output":"{}"}}"#,
                json_escape(detect_os_name()),
                json_escape(&output)
            );
            send_http(&mut stream, "200 OK", "application/json", &json);
        }
        Err(err) => {
            let json = format!(r#"{{"ok":false,"message":"{}"}}"#, json_escape(&err));
            send_http(&mut stream, "400 Bad Request", "application/json", &json);
        }
    }
}

fn main() {
    let port: u16 = env::var("RITAV_PORT")
        .ok()
        .and_then(|v| v.parse().ok())
        .unwrap_or(DEFAULT_PORT);
    let token = Arc::new(generate_pairing_token());
    let lan_ip = detect_lan_ip();
    let local_url = format!("http://127.0.0.1:{}", port);
    let lan_url = Arc::new(format!("http://{}:{}", lan_ip, port));

    println!("==============================================================");
    println!("  Ritav Agi-Agent Desktop Control Server ({})", detect_os_name());
    println!("  Local Dashboard : {}", local_url);
    println!("  LAN Pair URL    : {}", lan_url);
    println!("  Pairing Token   : {}", token);
    println!("  Security Engine : Rust Zero-Trust Firewall ACTIVE");
    println!("==============================================================");

    let listener = TcpListener::bind(("0.0.0.0", port)).unwrap_or_else(|e| {
        eprintln!("Failed to bind port {}: {}", port, e);
        std::process::exit(1);
    });

    if env::var("RITAV_NO_BROWSER").is_err() {
        let _ = open_url_in_os_browser(&local_url);
    }

    for incoming in listener.incoming().flatten() {
        let tok = Arc::clone(&token);
        let lurl = Arc::clone(&lan_url);
        thread::spawn(move || handle_client(incoming, tok, lurl));
    }
}
