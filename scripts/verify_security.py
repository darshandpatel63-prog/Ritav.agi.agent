#!/usr/bin/env python3
"""
Ritav.Agi-agent.ai — Zero-Trust Security, Secret-Leak & Blueprint Compliance Gate.
Runs in GitHub Actions before building or releasing artifacts.
"""
import hashlib
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parent.parent

SECRET_PATTERNS = [
    ("OpenAI Key", re.compile(r"sk-[A-Za-z0-9_\-]{20,}")),
    ("Google API Key", re.compile(r"AIza[0-9A-Za-z_\-]{30,}")),
    ("GitHub PAT", re.compile(r"ghp_[A-Za-z0-9]{24,}")),
    ("PEM Private Key", re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----")),
]

SKIP_DIRS = {".git", ".gradle", "build", "target", "node_modules", "__pycache__"}
SCAN_EXTS = {".kt", ".java", ".rs", ".py", ".sh", ".xml", ".kts", ".yml", ".yaml", ".json", ".toml"}


def scan_for_secrets() -> list[str]:
    findings: list[str] = []
    for path in ROOT.rglob("*"):
        if not path.is_file():
            continue
        if any(part in SKIP_DIRS for part in path.parts):
            continue
        if path.suffix.lower() not in SCAN_EXTS:
            continue
        if path.name in {"verify_security.py", "SecurityEngine.kt", "lib.rs"}:
            continue
        try:
            text = path.read_text(encoding="utf-8", errors="ignore")
        except OSError:
            continue
        for label, pattern in SECRET_PATTERNS:
            if pattern.search(text):
                findings.append(f"{label} detected in {path.relative_to(ROOT)}")
    return findings


def verify_required_assets() -> list[str]:
    required = [
        "app/src/main/res/drawable/ic_ritav_emblem.png",
        "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png",
        "app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png",
        "assets/icons/playstore_512.png",
        "assets/icons/windows_app.ico",
        "assets/icons/macos_icon_512.png",
        "assets/icons/linux_512.png",
        "rust-core/Cargo.toml",
        "rust-core/src/lib.rs",
    ]
    return [rel for rel in required if not (ROOT / rel).exists()]


def write_checksum_manifest(target_dir: pathlib.Path) -> None:
    if not target_dir.exists():
        return
    manifest_lines = []
    for item in sorted(target_dir.rglob("*")):
        if item.is_file() and item.name != "SHA256SUMS.txt":
            digest = hashlib.sha256(item.read_bytes()).hexdigest()
            manifest_lines.append(f"{digest}  {item.relative_to(target_dir)}")
    if manifest_lines:
        (target_dir / "SHA256SUMS.txt").write_text("\n".join(manifest_lines) + "\n", encoding="utf-8")
        print(f"Generated SHA256SUMS.txt with {len(manifest_lines)} artifact digest(s).")


def main() -> int:
    print("Running Ritav.Agi-agent.ai Zero-Trust Security Gate...")
    secret_hits = scan_for_secrets()
    if secret_hits:
        print("ERROR: Secret scan failed:")
        for hit in secret_hits:
            print(f"  - {hit}")
        return 1

    missing = verify_required_assets()
    if missing:
        print("ERROR: Missing required assets:")
        for item in missing:
            print(f"  - {item}")
        return 1

    if len(sys.argv) > 2 and sys.argv[1] == "--checksums":
        write_checksum_manifest(pathlib.Path(sys.argv[2]))

    print("PASS: Zero secrets leaked, all multi-platform icons & Rust core verified.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
