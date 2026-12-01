//! Narrow, owner-approved Chrome DevTools Protocol actions for the desktop Personal Host.
//!
//! Security boundary:
//! - CDP is reachable only through loopback on the host machine.
//! - The owner must grant `browser-control` and configure exact HTTPS origins.
//! - The user must open the exact URL in a dedicated, non-default Chrome/Chromium profile.
//! - Only explicit click, fill, and submit actions are accepted, each requiring approval.
//! - Password, OTP, payment, secret, hidden, and file inputs are never filled; cross-origin
//!   links/forms are rejected. No cookies, storage, arbitrary JavaScript, or page source is read.

use ritav_security_core::inspect_outbound_payload;
use serde_json::{json, Value};
use std::collections::HashSet;
use std::io::{BufRead, BufReader, Read, Write};
use std::net::{SocketAddr, TcpStream};
use std::time::{Duration, Instant};
use tungstenite::{accept, client, Message, WebSocket};
use url::{Host, Url};

const MAX_DEVTOOLS_HTTP_BYTES: usize = 512 * 1024;
const MAX_DEVTOOLS_HEADER_BYTES: usize = 16 * 1024;
const MAX_SELECTOR_CHARS: usize = 512;
const MAX_INPUT_CHARS: usize = 2_048;
const CDP_TIMEOUT: Duration = Duration::from_secs(5);

#[derive(Debug, Clone, PartialEq, Eq)]
struct BrowserActionRequest {
    action: String,
    url: String,
    selector: String,
    value: String,
    origin: String,
}

pub fn parse_allowed_origins(raw: &str) -> Result<HashSet<String>, String> {
    let mut origins = HashSet::new();
    for item in raw.split(',').map(str::trim).filter(|item| !item.is_empty()) {
        let parsed = Url::parse(item)
            .map_err(|_| format!("Invalid URL in RITAV_BROWSER_ALLOWED_ORIGINS: {item}"))?;
        if parsed.scheme() != "https"
            || !parsed.username().is_empty()
            || parsed.password().is_some()
            || parsed.path() != "/"
            || parsed.query().is_some()
            || parsed.fragment().is_some()
        {
            return Err(format!(
                "Browser allow-list entries must be bare credential-free HTTPS origins: {item}"
            ));
        }
        origins.insert(parsed.origin().ascii_serialization());
    }
    if origins.is_empty() {
        return Err("RITAV_BROWSER_ALLOWED_ORIGINS is empty; browser control stays disabled.".to_string());
    }
    Ok(origins)
}

fn public_https_url(raw: &str) -> Result<Url, String> {
    if raw.len() > 4_096 || raw.chars().any(char::is_control) {
        return Err("Browser URL is too long or contains control characters.".to_string());
    }
    let parsed = Url::parse(raw).map_err(|_| "Browser target URL is invalid.".to_string())?;
    if parsed.scheme() != "https" || !parsed.username().is_empty() || parsed.password().is_some() {
        return Err("Browser actions require a credential-free HTTPS URL.".to_string());
    }
    match parsed.host() {
        Some(Host::Domain(domain)) => {
            let domain = domain.to_ascii_lowercase();
            if domain == "localhost"
                || domain.ends_with(".localhost")
                || domain.ends_with(".local")
                || domain.ends_with(".internal")
                || domain.ends_with(".test")
                || domain.ends_with(".invalid")
                || domain.ends_with(".example")
            {
                return Err("Local, reserved, and internal website hosts are blocked.".to_string());
            }
        }
        _ => return Err("IP-literal and opaque browser target hosts are blocked.".to_string()),
    }
    Ok(parsed)
}

fn parse_browser_action_request(
    raw: &str,
    allowed_origins: &HashSet<String>,
) -> Result<BrowserActionRequest, String> {
    if raw.len() > 6_000 {
        return Err("Browser action payload exceeds the host limit.".to_string());
    }
    let payload: Value = serde_json::from_str(raw)
        .map_err(|_| "Browser action payload must be JSON.".to_string())?;
    if payload.get("approved").and_then(Value::as_bool) != Some(true) {
        return Err("Browser action requires an explicit owner-approved action record.".to_string());
    }
    let action = payload.get("action").and_then(Value::as_str).unwrap_or("").trim();
    if !matches!(action, "CLICK_SELECTOR" | "FILL_INPUT" | "SUBMIT_FORM") {
        return Err("Desktop browser host accepts only CLICK_SELECTOR, FILL_INPUT, and SUBMIT_FORM.".to_string());
    }
    let raw_url = payload.get("url").and_then(Value::as_str).unwrap_or("").trim();
    let parsed_url = public_https_url(raw_url)?;
    let origin = parsed_url.origin().ascii_serialization();
    if !allowed_origins.contains(&origin) {
        return Err("Desktop host owner has not allow-listed this exact website origin.".to_string());
    }

    let selector = payload.get("selector").and_then(Value::as_str).unwrap_or("").trim();
    if selector.is_empty()
        || selector.chars().count() > MAX_SELECTOR_CHARS
        || selector.chars().any(char::is_control)
    {
        return Err("A CSS selector of 1–512 printable characters is required.".to_string());
    }
    let value = payload.get("value").and_then(Value::as_str).unwrap_or("");
    if value.chars().count() > MAX_INPUT_CHARS || value.chars().any(char::is_control) {
        return Err("Browser input value is too long or contains control characters.".to_string());
    }
    if action != "FILL_INPUT" && !value.is_empty() {
        return Err("Only FILL_INPUT may include a value.".to_string());
    }
    if action == "FILL_INPUT" && value.is_empty() {
        return Err("FILL_INPUT requires a non-empty user-approved value.".to_string());
    }
    let firewall = inspect_outbound_payload(value);
    if !firewall.allowed {
        return Err(format!("Browser input was blocked by the sensitive-data firewall ({}).", firewall.rule));
    }

    Ok(BrowserActionRequest {
        action: action.to_string(),
        url: parsed_url.to_string(),
        selector: selector.to_string(),
        value: value.to_string(),
        origin,
    })
}

fn normalized_url_without_fragment(raw: &str) -> Result<String, String> {
    let mut parsed = Url::parse(raw).map_err(|_| "Browser tab URL is invalid.".to_string())?;
    parsed.set_fragment(None);
    Ok(parsed.to_string())
}

/// Select only an exact page target; background/service-worker targets and near-match URLs
/// must never receive a user-approved browser action.
fn find_exact_page_target<'a>(pages: &'a [Value], desired_url: &str) -> Option<&'a Value> {
    pages.iter().find(|page| {
        page.get("type").and_then(Value::as_str) == Some("page")
            && page.get("url").and_then(Value::as_str)
                .and_then(|url| normalized_url_without_fragment(url).ok())
                .as_deref() == Some(desired_url)
    })
}

fn read_bounded_http_line(reader: &mut impl BufRead, max_bytes: usize) -> Result<String, String> {
    let mut bytes = Vec::with_capacity(128);
    let read = (&mut *reader)
        .take(max_bytes.saturating_add(1) as u64)
        .read_until(b'\n', &mut bytes)
        .map_err(|error| format!("Could not read local DevTools response line: {error}"))?;
    if read == 0 {
        return Err("Local DevTools response ended before its headers completed.".to_string());
    }
    if read > max_bytes {
        return Err("Local DevTools response headers exceed the 16 KiB limit.".to_string());
    }
    String::from_utf8(bytes)
        .map_err(|_| "Local DevTools response headers must be valid UTF-8.".to_string())
}

fn read_devtools_target_list(port: u16) -> Result<Vec<Value>, String> {
    let address = SocketAddr::from(([127, 0, 0, 1], port));
    let mut stream = TcpStream::connect_timeout(&address, Duration::from_secs(2))
        .map_err(|_| "No local Chrome/Chromium DevTools session is listening on the configured loopback port.".to_string())?;
    stream.set_read_timeout(Some(CDP_TIMEOUT)).map_err(|e| e.to_string())?;
    stream.set_write_timeout(Some(CDP_TIMEOUT)).map_err(|e| e.to_string())?;
    write!(
        stream,
        "GET /json/list HTTP/1.1\r\nHost: 127.0.0.1:{port}\r\nConnection: close\r\nAccept: application/json\r\n\r\n"
    )
    .map_err(|e| format!("Could not request local DevTools targets: {e}"))?;

    let mut reader = BufReader::new(stream);
    let mut header_bytes = 0usize;
    let status_line = read_bounded_http_line(&mut reader, MAX_DEVTOOLS_HEADER_BYTES)?;
    header_bytes += status_line.len();
    if !status_line.starts_with("HTTP/1.1 200 ") && !status_line.starts_with("HTTP/1.0 200 ") {
        return Err("Local Chrome DevTools did not return HTTP 200 for /json/list.".to_string());
    }

    let mut content_length = None;
    loop {
        let remaining = MAX_DEVTOOLS_HEADER_BYTES.saturating_sub(header_bytes);
        let line = read_bounded_http_line(&mut reader, remaining)?;
        header_bytes = header_bytes.saturating_add(line.len());
        if line == "\r\n" || line == "\n" {
            break;
        }
        let (name, value) = line.trim_end_matches(&['\r', '\n'][..])
            .split_once(':')
            .ok_or_else(|| "Malformed local DevTools response header.".to_string())?;
        if name.eq_ignore_ascii_case("transfer-encoding") {
            return Err("Chunked DevTools responses are not accepted.".to_string());
        }
        if name.eq_ignore_ascii_case("content-length") {
            content_length = Some(
                value.trim().parse::<usize>()
                    .map_err(|_| "Invalid local DevTools Content-Length.".to_string())?
            );
        }
    }

    let length = content_length.ok_or_else(|| "Local DevTools response omitted Content-Length.".to_string())?;
    if length == 0 || length > MAX_DEVTOOLS_HTTP_BYTES {
        return Err("Local DevTools target response is empty or exceeds 512 KiB.".to_string());
    }
    let mut body = vec![0u8; length];
    reader.read_exact(&mut body).map_err(|e| format!("Incomplete local DevTools target response: {e}"))?;
    let parsed: Value = serde_json::from_slice(&body)
        .map_err(|_| "Local DevTools target list is malformed JSON.".to_string())?;
    parsed.as_array().cloned().ok_or_else(|| "Local DevTools target list is not an array.".to_string())
}

fn validated_websocket_url(raw: &str, port: u16) -> Result<Url, String> {
    let parsed = Url::parse(raw).map_err(|_| "Chrome returned an invalid DevTools WebSocket URL.".to_string())?;
    if parsed.scheme() != "ws"
        || !matches!(parsed.host_str(), Some("127.0.0.1" | "localhost"))
        || parsed.port_or_known_default() != Some(port)
        || !parsed.username().is_empty()
        || parsed.password().is_some()
        || parsed.query().is_some()
        || parsed.fragment().is_some()
        || !parsed.path().starts_with("/devtools/page/")
    {
        return Err("DevTools WebSocket URL must remain on the configured local page endpoint.".to_string());
    }
    Ok(parsed)
}

fn cdp_command(
    socket: &mut WebSocket<TcpStream>,
    id: u64,
    method: &str,
    params: Value,
) -> Result<Value, String> {
    let request = json!({"id": id, "method": method, "params": params});
    socket.send(Message::Text(request.to_string().into()))
        .map_err(|e| format!("Could not send a local browser command: {e}"))?;

    let deadline = Instant::now() + Duration::from_secs(10);
    for _ in 0..128 {
        if Instant::now() >= deadline {
            return Err("Local browser did not answer within the 10-second action deadline.".to_string());
        }
        let message = socket.read().map_err(|e| format!("Local browser command timed out or disconnected: {e}"))?;
        let text = match message {
            Message::Text(text) => text.to_string(),
            Message::Binary(bytes) => String::from_utf8(bytes.to_vec())
                .map_err(|_| "Local browser returned a non-text protocol message.".to_string())?,
            Message::Ping(payload) => {
                socket.send(Message::Pong(payload)).map_err(|e| e.to_string())?;
                continue;
            }
            Message::Pong(_) => continue,
            Message::Close(_) => return Err("Local browser closed the DevTools connection.".to_string()),
            Message::Frame(_) => continue,
        };
        let response: Value = serde_json::from_str(&text)
            .map_err(|_| "Local browser returned malformed DevTools JSON.".to_string())?;
        if response.get("id").and_then(Value::as_u64) != Some(id) {
            continue;
        }
        if let Some(error) = response.get("error") {
            return Err(format!("Local browser rejected the command: {}", error.get("message").and_then(Value::as_str).unwrap_or("unknown CDP error")));
        }
        return Ok(response);
    }
    Err("Local browser did not answer the DevTools command.".to_string())
}

fn create_isolated_page_context(socket: &mut WebSocket<TcpStream>) -> Result<i64, String> {
    cdp_command(socket, 10, "Page.enable", json!({}))?;
    let frame_tree = cdp_command(socket, 11, "Page.getFrameTree", json!({}))?;
    let frame_id = frame_tree.pointer("/result/frameTree/frame/id")
        .and_then(Value::as_str)
        .ok_or_else(|| "Local browser did not expose the main frame ID.".to_string())?;
    let isolated = cdp_command(
        socket,
        12,
        "Page.createIsolatedWorld",
        json!({
            "frameId": frame_id,
            "worldName": "RitavPolicyIsolatedWorld",
            "grantUniveralAccess": false
        }),
    )?;
    isolated.pointer("/result/executionContextId")
        .and_then(Value::as_i64)
        .ok_or_else(|| "Local browser could not create the isolated policy execution world.".to_string())
}

fn evaluate_page(
    socket: &mut WebSocket<TcpStream>,
    id: u64,
    context_id: i64,
    expression: &str,
) -> Result<Value, String> {
    let response = cdp_command(
        socket,
        id,
        "Runtime.evaluate",
        json!({
            "expression": expression,
            "contextId": context_id,
            "returnByValue": true,
            "awaitPromise": false,
            "userGesture": true
        }),
    )?;
    let evaluation = response.pointer("/result")
        .ok_or_else(|| "Local browser omitted the evaluation result.".to_string())?;
    if evaluation.get("exceptionDetails").is_some() {
        return Err("The browser page rejected the requested action.".to_string());
    }
    evaluation.pointer("/result/value").cloned()
        .ok_or_else(|| "The browser page returned no action result.".to_string())
}

fn action_expression(request: &BrowserActionRequest) -> Result<String, String> {
    let selector = serde_json::to_string(&request.selector).map_err(|e| e.to_string())?;
    let value = serde_json::to_string(&request.value).map_err(|e| e.to_string())?;
    let action = serde_json::to_string(&request.action).map_err(|e| e.to_string())?;
    Ok(format!(
        r#"(() => {{
            const e = document.querySelector({selector});
            const value = {value};
            const action = {action};
            if (!e) throw new Error("Selector did not match an element.");
            const style = window.getComputedStyle(e);
            if (!e.getClientRects().length || style.display === "none" || style.visibility === "hidden" || style.opacity === "0") {{
                throw new Error("The selected element is not visible.");
            }}
            if (e.disabled || e.getAttribute("aria-disabled") === "true") {{
                throw new Error("The selected element is disabled.");
            }}
            const sensitive = (node) => {{
                const type = (node.type || "").toLowerCase();
                const hints = [node.name, node.id, node.autocomplete, node.getAttribute("aria-label"), node.getAttribute("placeholder")].join(" ");
                return type === "password" || type === "hidden" || type === "file" ||
                    /password|passcode|one-time-code|otp|credit|card|cvv|cvc|secret|token|api.?key|ssn|social.?security/i.test(hints);
            }};
            if (action === "CLICK_SELECTOR") {{
                const control = e.closest("a,button,[role='button'],input[type='button']") || e;
                if (!control.matches("a,button,[role='button'],input[type='button']")) {{
                    throw new Error("Click is limited to links and button controls.");
                }}
                if (sensitive(control)) throw new Error("Sensitive controls cannot be activated by this adapter.");
                if (control instanceof HTMLButtonElement && control.type !== "button") {{
                    throw new Error("Form submit buttons require the separate Submit Form action.");
                }}
                if (control instanceof HTMLAnchorElement) {{
                    const destination = new URL(control.href, location.href);
                    if (destination.origin !== location.origin) throw new Error("Cross-origin links are blocked.");
                }}
                control.click();
            }} else if (action === "FILL_INPUT") {{
                if (sensitive(e)) throw new Error("Password, OTP, payment, secret, hidden, and file inputs are blocked.");
                if (e.readOnly || e.getAttribute("aria-readonly") === "true") {{
                    throw new Error("Read-only fields cannot be modified by this adapter.");
                }}
                if (e instanceof HTMLInputElement) {{
                    if (!["text","search","email","tel","url","number"].includes((e.type || "text").toLowerCase())) {{
                        throw new Error("Only ordinary text-like inputs can be filled.");
                    }}
                    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, "value").set.call(e, value);
                }} else if (e instanceof HTMLTextAreaElement) {{
                    Object.getOwnPropertyDescriptor(HTMLTextAreaElement.prototype, "value").set.call(e, value);
                }} else {{
                    throw new Error("Fill is limited to text-like input and textarea elements.");
                }}
                e.dispatchEvent(new Event("input", {{bubbles:true, composed:true}}));
                e.dispatchEvent(new Event("change", {{bubbles:true}}));
            }} else if (action === "SUBMIT_FORM") {{
                const form = e instanceof HTMLFormElement ? e : e.form || e.closest("form");
                if (!form) throw new Error("The selected element is not inside a form.");
                if (e !== form && !e.matches("button[type='submit'],input[type='submit']")) {{
                    throw new Error("Select the form or its submit button.");
                }}
                if (Array.from(form.elements).some(sensitive)) {{
                    throw new Error("Forms containing password, OTP, payment, secret, or file controls are blocked.");
                }}
                const destination = new URL(form.action || location.href, location.href);
                if (destination.origin !== location.origin) throw new Error("Cross-origin form submission is blocked.");
                if (e === form) form.requestSubmit(); else form.requestSubmit(e);
            }} else {{
                throw new Error("Unsupported browser action.");
            }}
            return "Action dispatched; the website response is not verified.";
        }})()"#,
        selector = selector,
        value = value,
        action = action
    ))
}

pub fn execute_browser_action(
    raw: &str,
    allowed_origins: &HashSet<String>,
    port: u16,
) -> Result<String, String> {
    if !(1_024..=65_535).contains(&port) {
        return Err("Chrome DevTools port must be between 1024 and 65535.".to_string());
    }
    let request = parse_browser_action_request(raw, allowed_origins)?;
    let desired_url = normalized_url_without_fragment(&request.url)?;
    let pages = read_devtools_target_list(port)?;
    let target = find_exact_page_target(&pages, &desired_url)
        .ok_or_else(|| "Open the exact allow-listed HTTPS page in the dedicated Chrome/Chromium profile, then retry.".to_string())?;

    let websocket_raw = target.get("webSocketDebuggerUrl").and_then(Value::as_str)
        .ok_or_else(|| "The selected browser tab did not provide a DevTools page endpoint.".to_string())?;
    let websocket_url = validated_websocket_url(websocket_raw, port)?;
    let address = SocketAddr::from(([127, 0, 0, 1], port));
    let stream = TcpStream::connect_timeout(&address, Duration::from_secs(2))
        .map_err(|_| "Could not connect to the local Chrome/Chromium DevTools socket.".to_string())?;
    stream.set_read_timeout(Some(CDP_TIMEOUT)).map_err(|e| e.to_string())?;
    stream.set_write_timeout(Some(CDP_TIMEOUT)).map_err(|e| e.to_string())?;
    let (mut socket, _) = client(websocket_url.as_str(), stream)
        .map_err(|e| format!("Could not establish the local DevTools session: {e}"))?;

    // Isolated-world built-ins prevent a hostile page from replacing the DOM/URL helpers
    // used by the policy adapter in the page's ordinary JavaScript world.
    let context_id = create_isolated_page_context(&mut socket)?;
    let page_state = evaluate_page(
        &mut socket,
        1,
        context_id,
        "({href: location.href, origin: location.origin, ready: document.readyState})",
    )?;
    let actual_url = page_state.get("href").and_then(Value::as_str)
        .ok_or_else(|| "The browser page did not expose its current URL.".to_string())?;
    let actual_origin = page_state.get("origin").and_then(Value::as_str).unwrap_or("");
    if actual_origin != request.origin || normalized_url_without_fragment(actual_url)? != desired_url {
        return Err("The active browser tab changed after discovery; no action was performed.".to_string());
    }
    if page_state.get("ready").and_then(Value::as_str) == Some("loading") {
        return Err("The selected browser page is still loading; retry after it finishes.".to_string());
    }

    let expression = action_expression(&request)?;
    let output = evaluate_page(&mut socket, 2, context_id, &expression)?;
    let _ = socket.close(None);
    let browser_message = output.as_str().unwrap_or("Action dispatched; the website response is not verified.");
    Ok(format!("{} — {}", request.action, browser_message))
}

#[cfg(test)]
mod tests {
    use super::*;

    fn allowed() -> HashSet<String> {
        parse_allowed_origins("https://example.com,https://portal.example.org").unwrap()
    }

    fn payload(action: &str, url: &str, selector: &str, value: &str, approved: bool) -> String {
        json!({
            "action": action,
            "url": url,
            "selector": selector,
            "value": value,
            "approved": approved
        }).to_string()
    }

    fn read_targets_from_local_reply(response: String) -> Result<Vec<Value>, String> {
        let listener = std::net::TcpListener::bind(("127.0.0.1", 0)).unwrap();
        let port = listener.local_addr().unwrap().port();
        let server = std::thread::spawn(move || {
            let (mut stream, _) = listener.accept().unwrap();
            stream.set_read_timeout(Some(Duration::from_secs(2))).unwrap();
            let mut request = Vec::new();
            let mut byte = [0u8; 1];
            while request.len() < 8_192 && !request.ends_with(b"\r\n\r\n") {
                match stream.read(&mut byte) {
                    Ok(0) | Err(_) => break,
                    Ok(_) => request.push(byte[0]),
                }
            }
            stream.write_all(response.as_bytes()).unwrap();
        });
        let result = read_devtools_target_list(port);
        server.join().unwrap();
        result
    }

    fn devtools_http_response(status: &str, headers: &str, body: &str) -> String {
        format!(
            "HTTP/1.1 {status}\r\n{headers}\r\n\r\n{body}"
        )
    }

    fn spawn_mock_devtools(
        target_url: String,
        active_url: String,
        ready_state: &'static str,
    ) -> (u16, std::thread::JoinHandle<Vec<String>>) {
        let listener = std::net::TcpListener::bind(("127.0.0.1", 0)).unwrap();
        let port = listener.local_addr().unwrap().port();
        let handle = std::thread::spawn(move || {
            let (mut http, _) = listener.accept().unwrap();
            let mut http_reader = BufReader::new(http.try_clone().unwrap());
            let mut request = Vec::new();
            let mut byte = [0u8; 1];
            while request.len() < 8_192 && !request.ends_with(b"\r\n\r\n") {
                match http_reader.read(&mut byte) {
                    Ok(0) | Err(_) => break,
                    Ok(_) => request.push(byte[0]),
                }
            }
            drop(http_reader);

            let target_body = json!([{
                "type": "page",
                "url": target_url.clone(),
                "webSocketDebuggerUrl": format!("ws://127.0.0.1:{port}/devtools/page/mock")
            }]).to_string();
            write!(
                http,
                "HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: {}\r\nConnection: close\r\n\r\n{}",
                target_body.len(),
                target_body
            ).unwrap();
            drop(http);

            let (websocket_stream, _) = listener.accept().unwrap();
            let mut websocket = accept(websocket_stream).unwrap();
            let active_origin = Url::parse(&active_url).unwrap().origin().ascii_serialization();
            let mut methods = Vec::new();

            loop {
                let message = match websocket.read() {
                    Ok(message) => message,
                    Err(_) => break,
                };
                let text = match message {
                    Message::Text(text) => text.to_string(),
                    Message::Ping(payload) => {
                        let _ = websocket.send(Message::Pong(payload));
                        continue;
                    }
                    Message::Close(_) => break,
                    _ => continue,
                };
                let request: Value = match serde_json::from_str(&text) {
                    Ok(value) => value,
                    Err(_) => break,
                };
                let id = request.get("id").and_then(Value::as_u64).unwrap_or(0);
                let method = request.get("method").and_then(Value::as_str).unwrap_or("").to_string();
                methods.push(method);

                let response = match id {
                    10 => json!({"id":10,"result":{}}),
                    11 => json!({"id":11,"result":{"frameTree":{"frame":{"id":"frame-1"}}}}),
                    12 => json!({"id":12,"result":{"executionContextId":7}}),
                    1 => json!({
                        "id":1,
                        "result":{
                            "result":{
                                "type":"object",
                                "value":{
                                    "href":active_url.clone(),
                                    "origin":active_origin.clone(),
                                    "ready":ready_state
                                }
                            }
                        }
                    }),
                    2 => json!({
                        "id":2,
                        "result":{
                            "result":{
                                "type":"string",
                                "value":"Action dispatched; the website response is not verified."
                            }
                        }
                    }),
                    _ => break,
                };
                if websocket.send(Message::Text(response.to_string().into())).is_err() {
                    break;
                }
                if id == 2 || (id == 1 && (active_url != target_url || ready_state == "loading")) {
                    break;
                }
            }
            let _ = websocket.close(None);
            methods
        });
        (port, handle)
    }

    #[test]
    fn browser_allowlist_accepts_only_exact_bare_https_origins() {
        let origins = allowed();
        assert!(origins.contains("https://example.com"));
        assert!(origins.contains("https://portal.example.org"));
        assert!(parse_allowed_origins("http://example.com").is_err());
        assert!(parse_allowed_origins("https://user:pass@example.com").is_err());
        assert!(parse_allowed_origins("https://example.com/path").is_err());
        assert!(parse_allowed_origins("").is_err());
    }

    #[test]
    fn browser_action_requires_owner_approval_and_an_exact_allowlisted_origin() {
        let origins = allowed();
        assert!(parse_browser_action_request(
            &payload("CLICK_SELECTOR", "https://example.com/account", "#continue", "", false),
            &origins
        ).is_err());
        assert!(parse_browser_action_request(
            &payload("CLICK_SELECTOR", "https://attacker.example/account", "#continue", "", true),
            &origins
        ).is_err());
        assert!(parse_browser_action_request(
            &payload("CLICK_SELECTOR", "http://example.com/account", "#continue", "", true),
            &origins
        ).is_err());
        assert!(parse_browser_action_request(
            &payload("CLICK_SELECTOR", "https://user:pass@example.com/account", "#continue", "", true),
            &origins
        ).is_err());
    }

    #[test]
    fn browser_action_restricts_payload_size_selectors_and_input_kinds() {
        let origins = allowed();
        assert!(parse_browser_action_request(
            &payload("FILL_INPUT", "https://example.com/form", "#name", "Hello", true),
            &origins
        ).is_ok());
        assert!(parse_browser_action_request(
            &payload("FILL_INPUT", "https://example.com/form", "#name", "", true),
            &origins
        ).is_err());
        assert!(parse_browser_action_request(
            &payload("SUBMIT_FORM", "https://example.com/form", "form", "unexpected", true),
            &origins
        ).is_err());
        assert!(parse_browser_action_request(
            &payload("RUN_SCRIPT", "https://example.com/", "body", "", true),
            &origins
        ).is_err());
        let too_long = "x".repeat(MAX_SELECTOR_CHARS + 1);
        assert!(parse_browser_action_request(
            &payload("CLICK_SELECTOR", "https://example.com/", &too_long, "", true),
            &origins
        ).is_err());
    }

    #[test]
    fn browser_action_expression_is_escaped_and_contains_sensitive_field_guards() {
        let request = parse_browser_action_request(
            &payload("FILL_INPUT", "https://example.com/form", r#"input[name="display"]"#, "O'Reilly", true),
            &allowed()
        ).unwrap();
        let expression = action_expression(&request).unwrap();
        assert!(expression.contains("O\\'Reilly") || expression.contains("O\\u0027Reilly") || expression.contains("O'Reilly"));
        assert!(expression.contains("one-time-code"));
        assert!(expression.contains("Cross-origin form submission is blocked."));
    }

    #[test]
    fn browser_target_urls_reject_local_reserved_and_ip_literal_hosts() {
        for url in [
            "https://localhost/",
            "https://printer.local/",
            "https://service.internal/",
            "https://dev.test/",
            "https://sample.invalid/",
            "https://docs.example/",
            "https://127.0.0.1/",
            "https://192.168.1.10/",
            "https://[::1]/",
        ] {
            assert!(public_https_url(url).is_err(), "unexpectedly accepted {url}");
        }
        assert!(public_https_url("http://example.com/").is_err());
        assert!(public_https_url("https://user@example.com/").is_err());
        assert!(public_https_url("https://example.com/").is_ok());
    }

    #[test]
    fn browser_payload_rejects_control_characters_secrets_and_payment_cards() {
        let origins = allowed();
        assert!(parse_browser_action_request(
            &payload("CLICK_SELECTOR", "https://example.com/\naccount", "#continue", "", true),
            &origins
        ).is_err());
        assert!(parse_browser_action_request(
            &payload("CLICK_SELECTOR", "https://example.com/", "button\nsubmit", "", true),
            &origins
        ).is_err());
        let synthetic_key = ["sk", "-", "1234567890abcdefghijklmnop"].concat();
        assert!(parse_browser_action_request(
            &payload("FILL_INPUT", "https://example.com/form", "#name", &synthetic_key, true),
            &origins
        ).is_err());
        assert!(parse_browser_action_request(
            &payload("FILL_INPUT", "https://example.com/form", "#name", "4111111111111111", true),
            &origins
        ).is_err());
        let oversized = payload("FILL_INPUT", "https://example.com/form", "#name", &"x".repeat(6_100), true);
        assert!(parse_browser_action_request(&oversized, &origins).is_err());
    }

    #[test]
    fn browser_page_selection_requires_an_exact_page_url_and_ignores_fragments_only() {
        let pages = vec![
            json!({"type":"service_worker","url":"https://example.com/account"}),
            json!({"type":"page","url":"https://example.com/account#section","id":"exact"}),
            json!({"type":"page","url":"https://example.com/account?admin=1","id":"query"}),
            json!({"type":"page","url":"https://attacker.example/account","id":"other-origin"}),
        ];
        let selected = find_exact_page_target(&pages, "https://example.com/account").unwrap();
        assert_eq!(selected.get("id").and_then(Value::as_str), Some("exact"));
        assert!(find_exact_page_target(&pages, "https://example.com/account/").is_none());
    }

    #[test]
    fn local_devtools_http_parser_requires_bounded_complete_json_response() {
        let body = r#"[{"type":"page","url":"https://example.com/"}]"#;
        let ok = devtools_http_response(
            "200 OK",
            &format!("Content-Length: {}\r\nConnection: close", body.len()),
            body
        );
        assert_eq!(read_targets_from_local_reply(ok).unwrap().len(), 1);

        let chunked = devtools_http_response(
            "200 OK",
            "Transfer-Encoding: chunked\r\nConnection: close",
            "0\r\n\r\n"
        );
        assert!(read_targets_from_local_reply(chunked).unwrap_err().contains("Chunked"));

        let missing_length = devtools_http_response("200 OK", "Connection: close", "[]");
        assert!(read_targets_from_local_reply(missing_length).unwrap_err().contains("Content-Length"));

        let malformed_json = devtools_http_response(
            "200 OK",
            "Content-Length: 1\r\nConnection: close",
            "{"
        );
        assert!(read_targets_from_local_reply(malformed_json).unwrap_err().contains("malformed JSON"));

        let too_large = devtools_http_response(
            "200 OK",
            &format!("Content-Length: {}\r\nConnection: close", MAX_DEVTOOLS_HTTP_BYTES + 1),
            ""
        );
        assert!(read_targets_from_local_reply(too_large).unwrap_err().contains("exceeds 512 KiB"));

        let oversized_header = devtools_http_response(
            "200 OK",
            &format!("X-Long: {}\r\nContent-Length: 2", "x".repeat(MAX_DEVTOOLS_HEADER_BYTES + 10)),
            "[]"
        );
        assert!(read_targets_from_local_reply(oversized_header).unwrap_err().contains("headers exceed the 16 KiB limit"));

        let unavailable = devtools_http_response("503 Service Unavailable", "Content-Length: 0", "");
        assert!(read_targets_from_local_reply(unavailable).unwrap_err().contains("HTTP 200"));
    }

    #[test]
    fn mock_cdp_dispatches_only_after_exact_tab_revalidation() {
        let desired_url = "https://example.com/app".to_string();
        let (port, server) = spawn_mock_devtools(
            desired_url.clone(),
            desired_url.clone(),
            "complete",
        );
        assert!(port >= 1_024);

        let request = payload("CLICK_SELECTOR", &desired_url, "#continue", "", true);
        let result = execute_browser_action(&request, &allowed(), port).unwrap();
        assert!(result.contains("CLICK_SELECTOR"));
        assert!(result.contains("not verified"));

        let methods = server.join().unwrap();
        assert_eq!(
            methods,
            vec![
                "Page.enable",
                "Page.getFrameTree",
                "Page.createIsolatedWorld",
                "Runtime.evaluate",
                "Runtime.evaluate"
            ]
        );
    }

    #[test]
    fn mock_cdp_aborts_when_the_active_tab_changes_or_is_still_loading() {
        let desired_url = "https://example.com/app".to_string();
        let changed_url = "https://example.com/other".to_string();
        let (port, server) = spawn_mock_devtools(
            desired_url.clone(),
            changed_url,
            "complete",
        );
        let request = payload("CLICK_SELECTOR", &desired_url, "#continue", "", true);
        assert!(execute_browser_action(&request, &allowed(), port).unwrap_err().contains("active browser tab changed"));
        let methods = server.join().unwrap();
        assert_eq!(methods.last().map(String::as_str), Some("Runtime.evaluate"));
        assert_eq!(methods.iter().filter(|method| method.as_str() == "Runtime.evaluate").count(), 1);

        let (port, server) = spawn_mock_devtools(
            desired_url.clone(),
            desired_url.clone(),
            "loading",
        );
        let request = payload("CLICK_SELECTOR", &desired_url, "#continue", "", true);
        assert!(execute_browser_action(&request, &allowed(), port).unwrap_err().contains("still loading"));
        let methods = server.join().unwrap();
        assert_eq!(methods.iter().filter(|method| method.as_str() == "Runtime.evaluate").count(), 1);
    }

    #[test]
    fn browser_fill_expression_blocks_readonly_fields_and_never_uses_the_page_main_world() {
        let request = parse_browser_action_request(
            &payload("FILL_INPUT", "https://example.com/form", "#display", "safe value", true),
            &allowed()
        ).unwrap();
        let expression = action_expression(&request).unwrap();
        assert!(expression.contains("e.readOnly"));
        assert!(expression.contains("aria-readonly"));
        assert!(expression.contains("Object.getOwnPropertyDescriptor"));
        assert!(expression.contains("input"));
        assert!(expression.contains("change"));
    }

    #[test]
    fn websocket_endpoint_must_remain_on_the_local_configured_page_port() {
        assert!(validated_websocket_url("ws://127.0.0.1:9222/devtools/page/abc", 9222).is_ok());
        assert!(validated_websocket_url("ws://evil.example:9222/devtools/page/abc", 9222).is_err());
        assert!(validated_websocket_url("ws://127.0.0.1:9333/devtools/page/abc", 9222).is_err());
        assert!(validated_websocket_url("ws://127.0.0.1:9222/devtools/browser/abc", 9222).is_err());
    }
}
