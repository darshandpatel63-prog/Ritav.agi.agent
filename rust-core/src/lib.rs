//! Ritav.Agi-agent.ai — Memory-Safe Rust Security & Graph Policy Core
//! Implements Blueprint v2.1 deterministic guards:
//! - Sensitive-Information & Finance Firewall (API keys, PEM keys, Luhn payment cards)
//! - Effective Authority Intersection (User ∧ Project ∧ Agent ∧ Connector ∧ OS ∧ SafetyPolicy)
//! - SSRF / Private-IP Custom Endpoint Guard
//! - Typed Blueprint Port Wire Validator

#[derive(Debug, Clone, PartialEq, Eq)]
pub enum PortType {
    Task,
    Message,
    Data,
    File,
    Image,
    Audio,
    Video,
    Event,
    Approval,
    Status,
    Output,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct FirewallDecision {
    pub allowed: bool,
    pub rule: &'static str,
    pub message: &'static str,
}

/// Inspects outbound chat or prompt payloads before storage or network egress.
pub fn inspect_outbound_payload(input: &str) -> FirewallDecision {
    if contains_secret_prefix(input) {
        return FirewallDecision {
            allowed: false,
            rule: "SECRET_KEY_PATTERN",
            message: "Blocked: API or personal access secret detected.",
        };
    }
    if input.contains("-----BEGIN ") && input.contains("PRIVATE KEY-----") {
        return FirewallDecision {
            allowed: false,
            rule: "PRIVATE_KEY_PEM",
            message: "Blocked: Cryptographic private key material detected.",
        };
    }
    if contains_luhn_card(input) {
        return FirewallDecision {
            allowed: false,
            rule: "PAYMENT_CARD_LUHN",
            message: "Blocked: Payment card sequence denied by Finance Firewall.",
        };
    }
    FirewallDecision {
        allowed: true,
        rule: "PASS",
        message: "Payload cleared by Rust Zero-Trust Firewall.",
    }
}

/// Narrowest boundary always wins (Blueprint §47).
pub fn evaluate_effective_authority(
    user_granted: bool,
    project_allows: bool,
    agent_allows: bool,
    connector_allows: bool,
    os_allows: bool,
    safety_allows: bool,
) -> bool {
    user_granted
        && project_allows
        && agent_allows
        && connector_allows
        && os_allows
        && safety_allows
}

/// Validates custom BYOK endpoint URLs against SSRF and cleartext downgrade (BYOK §7).
pub fn validate_endpoint_url(url: &str, marked_local_server: bool) -> FirewallDecision {
    let trimmed = url.trim().to_ascii_lowercase();
    let is_https = trimmed.starts_with("https://");
    let is_http = trimmed.starts_with("http://");

    if !is_https && !(marked_local_server && is_http) {
        return FirewallDecision {
            allowed: false,
            rule: "HTTPS_REQUIRED",
            message: "External endpoints must enforce HTTPS with TLS validation.",
        };
    }

    let without_scheme = trimmed
        .strip_prefix("https://")
        .or_else(|| trimmed.strip_prefix("http://"))
        .unwrap_or("");
    let host_port = without_scheme.split('/').next().unwrap_or("");
    let host = host_port.split(':').next().unwrap_or("");

    let is_rfc1918_172 = host
        .strip_prefix("172.")
        .and_then(|rest| rest.split('.').next())
        .and_then(|octet| octet.parse::<u8>().ok())
        .map(|o| (16..=31).contains(&o))
        .unwrap_or(false);

    let is_private = host == "localhost"
        || host == "127.0.0.1"
        || host == "0.0.0.0"
        || host.starts_with("10.")
        || host.starts_with("192.168.")
        || host.starts_with("169.254.")
        || is_rfc1918_172;

    if is_private && !marked_local_server {
        return FirewallDecision {
            allowed: false,
            rule: "SSRF_PRIVATE_IP",
            message: "Private/loopback host refused unless explicitly marked Local Server.",
        };
    }

    FirewallDecision {
        allowed: true,
        rule: "PASS",
        message: "Endpoint host verified.",
    }
}

/// Typed Blueprint Port compatibility check (Blueprint §6).
pub fn are_ports_compatible(source: &PortType, target: &PortType) -> bool {
    if source == target {
        return true;
    }
    matches!(
        (source, target),
        (
            PortType::Output,
            PortType::Data | PortType::Message | PortType::Task | PortType::Output
        ) | (PortType::Task, PortType::Message)
    )
}

fn contains_secret_prefix(text: &str) -> bool {
    for token in text.split_whitespace() {
        if (token.starts_with("sk-") && token.len() >= 20)
            || (token.starts_with("AIza") && token.len() >= 28)
            || (token.starts_with("ghp_") && token.len() >= 24)
        {
            return true;
        }
    }
    false
}

fn contains_luhn_card(text: &str) -> bool {
    let mut digits = Vec::new();
    for ch in text.chars() {
        if ch.is_ascii_digit() {
            digits.push(ch as u8 - b'0');
        } else if ch != ' ' && ch != '-' {
            if (13..=19).contains(&digits.len()) && passes_luhn(&digits) {
                return true;
            }
            digits.clear();
        }
    }
    (13..=19).contains(&digits.len()) && passes_luhn(&digits)
}

fn passes_luhn(digits: &[u8]) -> bool {
    let mut sum: u32 = 0;
    let mut double = false;
    for &d in digits.iter().rev() {
        let mut val = d as u32;
        if double {
            val *= 2;
            if val > 9 {
                val -= 9;
            }
        }
        sum += val;
        double = !double;
    }
    sum % 10 == 0
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn firewall_blocks_secret_keys() {
        let res = inspect_outbound_payload("Use key sk-1234567890abcdefghijklmnop");
        assert!(!res.allowed);
        assert_eq!(res.rule, "SECRET_KEY_PATTERN");
    }

    #[test]
    fn ssrf_blocks_loopback_unless_local() {
        assert!(!validate_endpoint_url("http://127.0.0.1:11434/v1", false).allowed);
        assert!(validate_endpoint_url("http://127.0.0.1:11434/v1", true).allowed);
        assert!(validate_endpoint_url("https://api.openai.com/v1", false).allowed);
    }

    #[test]
    fn effective_authority_narrowest_wins() {
        assert!(evaluate_effective_authority(true, true, true, true, true, true));
        assert!(!evaluate_effective_authority(true, true, false, true, true, true));
    }

    #[test]
    fn typed_ports_validate_correctly() {
        assert!(are_ports_compatible(&PortType::Task, &PortType::Task));
        assert!(are_ports_compatible(&PortType::Output, &PortType::Data));
        assert!(!are_ports_compatible(&PortType::Audio, &PortType::Approval));
    }
}
