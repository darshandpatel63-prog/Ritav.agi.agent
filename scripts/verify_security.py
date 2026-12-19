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
# One pinned upstream llama.cpp unit test intentionally uses a fake API-key
# string as its authentication fixture. Exempt only that exact test file; all
# Ritav-owned code and every other dependency file remain subject to scanning.
KNOWN_UPSTREAM_TEST_FIXTURES = {
    "third_party/llama.kt/third_party/llama.cpp/tools/server/tests/unit/test_security.py",
}


def scan_for_secrets() -> list[str]:
    findings: list[str] = []
    for path in ROOT.rglob("*"):
        if not path.is_file():
            continue
        if any(part in SKIP_DIRS for part in path.parts):
            continue
        if path.relative_to(ROOT).as_posix() in KNOWN_UPSTREAM_TEST_FIXTURES:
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



def verify_personal_host_security() -> list[str]:
    """Guard the desktop Personal Host defaults against critical regressions."""
    host_path = ROOT / "rust-core/src/main.rs"
    if not host_path.exists():
        return ["rust-core/src/main.rs is missing"]
    source = host_path.read_text(encoding="utf-8", errors="ignore")
    app_launcher = source.partition("fn open_native_app")[2].partition("fn run_safe_command")[0]
    personal_client_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/PersonalHostEngine.kt"
    device_bridge_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/DeviceControlBridge.kt"
    browser_control_path = ROOT / "rust-core/src/browser_control.rs"
    desktop_adapters_path = ROOT / "rust-core/src/desktop_adapters.rs"
    computer_use_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/ComputerUseAndCodingEngine.kt"
    connector_engine_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/IntegrationConnectorEngine.kt"
    slack_oauth_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/SlackOAuthClient.kt"
    slack_resolver_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/SlackOAuthAccessTokenResolver.kt"
    slack_callback_bus_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/SlackOAuthCallbackBus.kt"
    gitlab_oauth_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/GitLabOAuthClient.kt"
    gitlab_resolver_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/GitLabOAuthAccessTokenResolver.kt"
    gitlab_callback_bus_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/GitLabOAuthCallbackBus.kt"
    main_activity_path = ROOT / "app/src/main/java/ai/ritav/agiagent/MainActivity.kt"
    manifest_path = ROOT / "app/src/main/AndroidManifest.xml"
    protocol_runtime_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/AgentProtocolRuntime.kt"
    marketplace_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/EcosystemMarketplaceEngine.kt"
    bounded_reader_path = ROOT / "app/src/main/java/ai/ritav/agiagent/security/BoundedHttpResponseReader.kt"
    viewmodel_path = ROOT / "app/src/main/java/ai/ritav/agiagent/viewmodel/RitavViewModel.kt"
    remote_control_ui_path = ROOT / "app/src/main/java/ai/ritav/agiagent/ui/governance/MultiOsRemoteControlSection.kt"
    approvals_screen_path = ROOT / "app/src/main/java/ai/ritav/agiagent/ui/screens/ApprovalsConnectorsScreen.kt"
    integrations_ui_path = ROOT / "app/src/main/java/ai/ritav/agiagent/ui/integrations/IntegrationsHubDialog.kt"
    github_readonly_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/GitHubReadOnlyActions.kt"
    gitlab_readonly_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/GitLabReadOnlyActions.kt"
    gitlab_readonly_test_path = ROOT / "app/src/test/java/ai/ritav/agiagent/data/GitLabReadOnlyActionsTest.kt"
    slack_readonly_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/SlackReadOnlyActions.kt"
    slack_readonly_test_path = ROOT / "app/src/test/java/ai/ritav/agiagent/data/SlackReadOnlyActionsTest.kt"
    slack_messaging_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/SlackMessagingActions.kt"
    slack_messaging_test_path = ROOT / "app/src/test/java/ai/ritav/agiagent/data/SlackMessagingActionsTest.kt"
    telegram_messaging_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/TelegramMessagingActions.kt"
    telegram_messaging_test_path = ROOT / "app/src/test/java/ai/ritav/agiagent/data/TelegramMessagingActionsTest.kt"
    discord_messaging_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/DiscordMessagingActions.kt"
    discord_messaging_test_path = ROOT / "app/src/test/java/ai/ritav/agiagent/data/DiscordMessagingActionsTest.kt"
    oauth_pkce_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/OAuthPkce.kt"
    oauth_token_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/OAuthTokenClient.kt"
    oauth_account_identity_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/OAuthAccountIdentity.kt"
    oauth_account_identity_test_path = ROOT / "app/src/test/java/ai/ritav/agiagent/data/OAuthAccountIdentityTest.kt"
    github_device_oauth_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/GitHubDeviceOAuth.kt"
    github_oauth_revocation_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/GitHubOAuthRevocation.kt"
    gitlab_oauth_revocation_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/GitLabOAuthRevocation.kt"
    gitlab_oauth_revocation_test_path = ROOT / "app/src/test/java/ai/ritav/agiagent/data/GitLabOAuthRevocationTest.kt"
    slack_workspace_uninstall_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/SlackWorkspaceUninstall.kt"
    slack_workspace_uninstall_test_path = ROOT / "app/src/test/java/ai/ritav/agiagent/data/SlackWorkspaceUninstallTest.kt"
    github_oauth_test_path = ROOT / "app/src/test/java/ai/ritav/agiagent/data/GitHubDeviceOAuthTest.kt"
    slack_oauth_test_path = ROOT / "app/src/test/java/ai/ritav/agiagent/data/SlackOAuthClientTest.kt"
    gitlab_oauth_test_path = ROOT / "app/src/test/java/ai/ritav/agiagent/data/GitLabOAuthClientTest.kt"
    github_oauth_resolver_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/GitHubOAuthAccessTokenResolver.kt"
    microsoft_graph_oauth_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/MicrosoftGraphDeviceOAuth.kt"
    microsoft_graph_resolver_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/MicrosoftGraphOAuthAccessTokenResolver.kt"
    microsoft_graph_test_path = ROOT / "app/src/test/java/ai/ritav/agiagent/data/MicrosoftGraphDeviceOAuthTest.kt"
    microsoft_graph_readonly_path = ROOT / "app/src/main/java/ai/ritav/agiagent/data/MicrosoftGraphReadOnlyActions.kt"
    microsoft_graph_readonly_test_path = ROOT / "app/src/test/java/ai/ritav/agiagent/data/MicrosoftGraphReadOnlyActionsTest.kt"
    connector_model_path = ROOT / "app/src/main/java/ai/ritav/agiagent/domain/Models.kt"
    personal_client = personal_client_path.read_text(encoding="utf-8", errors="ignore") if personal_client_path.exists() else ""
    device_bridge = device_bridge_path.read_text(encoding="utf-8", errors="ignore") if device_bridge_path.exists() else ""
    browser_control = browser_control_path.read_text(encoding="utf-8", errors="ignore") if browser_control_path.exists() else ""
    desktop_adapters = desktop_adapters_path.read_text(encoding="utf-8", errors="ignore") if desktop_adapters_path.exists() else ""
    vscode_inspector = desktop_adapters.partition("const MAX_VSCODE_INSPECTION_FILES")[2].partition("const MAX_CREATIVE_DOCUMENT_HEADER_BYTES")[0]
    creative_document_reader = desktop_adapters.partition("const MAX_CREATIVE_DOCUMENT_HEADER_BYTES")[2].partition("const VSCODE_SECRET_PREFIXES")[0]
    inkscape_svg_editor = desktop_adapters.partition("const MAX_INKSCAPE_SVG_BYTES")[2].partition("/// Generates a review-only before/after preview")[0]
    vscode_file_reader = desktop_adapters.partition("const VSCODE_SECRET_PREFIXES")[2].partition("/// Opens a structured")[0]
    vscode_edit_preview = desktop_adapters.partition("const MAX_VSCODE_FILE_EDIT_REQUEST_BYTES")[2].partition("/// Opens a structured")[0]
    vscode_backup_actions = desktop_adapters.partition("const MAX_VSCODE_BACKUP_ACTION_REQUEST_BYTES")[2].partition("fn parse_vscode_backup_inventory_request")[0]
    vscode_structured_patch = desktop_adapters.partition("const MAX_VSCODE_STRUCTURED_PATCH_BYTES")[2].partition("fn parse_vscode_file_edit_request")[0]
    computer_use = computer_use_path.read_text(encoding="utf-8", errors="ignore") if computer_use_path.exists() else ""
    connector_engine = connector_engine_path.read_text(encoding="utf-8", errors="ignore") if connector_engine_path.exists() else ""
    slack_oauth = slack_oauth_path.read_text(encoding="utf-8", errors="ignore") if slack_oauth_path.exists() else ""
    slack_resolver = slack_resolver_path.read_text(encoding="utf-8", errors="ignore") if slack_resolver_path.exists() else ""
    slack_callback_bus = slack_callback_bus_path.read_text(encoding="utf-8", errors="ignore") if slack_callback_bus_path.exists() else ""
    gitlab_oauth = gitlab_oauth_path.read_text(encoding="utf-8", errors="ignore") if gitlab_oauth_path.exists() else ""
    gitlab_resolver = gitlab_resolver_path.read_text(encoding="utf-8", errors="ignore") if gitlab_resolver_path.exists() else ""
    gitlab_callback_bus = gitlab_callback_bus_path.read_text(encoding="utf-8", errors="ignore") if gitlab_callback_bus_path.exists() else ""
    main_activity = main_activity_path.read_text(encoding="utf-8", errors="ignore") if main_activity_path.exists() else ""
    manifest = manifest_path.read_text(encoding="utf-8", errors="ignore") if manifest_path.exists() else ""
    protocol_runtime = protocol_runtime_path.read_text(encoding="utf-8", errors="ignore") if protocol_runtime_path.exists() else ""
    marketplace = marketplace_path.read_text(encoding="utf-8", errors="ignore") if marketplace_path.exists() else ""
    bounded_reader = bounded_reader_path.read_text(encoding="utf-8", errors="ignore") if bounded_reader_path.exists() else ""
    viewmodel = viewmodel_path.read_text(encoding="utf-8", errors="ignore") if viewmodel_path.exists() else ""
    remote_control_ui = remote_control_ui_path.read_text(encoding="utf-8", errors="ignore") if remote_control_ui_path.exists() else ""
    approvals_screen = approvals_screen_path.read_text(encoding="utf-8", errors="ignore") if approvals_screen_path.exists() else ""
    integrations_ui = integrations_ui_path.read_text(encoding="utf-8", errors="ignore") if integrations_ui_path.exists() else ""
    github_readonly = github_readonly_path.read_text(encoding="utf-8", errors="ignore") if github_readonly_path.exists() else ""
    gitlab_readonly = gitlab_readonly_path.read_text(encoding="utf-8", errors="ignore") if gitlab_readonly_path.exists() else ""
    gitlab_readonly_test = gitlab_readonly_test_path.read_text(encoding="utf-8", errors="ignore") if gitlab_readonly_test_path.exists() else ""
    slack_readonly = slack_readonly_path.read_text(encoding="utf-8", errors="ignore") if slack_readonly_path.exists() else ""
    slack_readonly_test = slack_readonly_test_path.read_text(encoding="utf-8", errors="ignore") if slack_readonly_test_path.exists() else ""
    slack_messaging = slack_messaging_path.read_text(encoding="utf-8", errors="ignore") if slack_messaging_path.exists() else ""
    slack_messaging_test = slack_messaging_test_path.read_text(encoding="utf-8", errors="ignore") if slack_messaging_test_path.exists() else ""
    telegram_messaging = telegram_messaging_path.read_text(encoding="utf-8", errors="ignore") if telegram_messaging_path.exists() else ""
    telegram_messaging_test = telegram_messaging_test_path.read_text(encoding="utf-8", errors="ignore") if telegram_messaging_test_path.exists() else ""
    discord_messaging = discord_messaging_path.read_text(encoding="utf-8", errors="ignore") if discord_messaging_path.exists() else ""
    discord_messaging_test = discord_messaging_test_path.read_text(encoding="utf-8", errors="ignore") if discord_messaging_test_path.exists() else ""
    oauth_pkce = oauth_pkce_path.read_text(encoding="utf-8", errors="ignore") if oauth_pkce_path.exists() else ""
    oauth_token = oauth_token_path.read_text(encoding="utf-8", errors="ignore") if oauth_token_path.exists() else ""
    oauth_account_identity = oauth_account_identity_path.read_text(encoding="utf-8", errors="ignore") if oauth_account_identity_path.exists() else ""
    oauth_account_identity_test = oauth_account_identity_test_path.read_text(encoding="utf-8", errors="ignore") if oauth_account_identity_test_path.exists() else ""
    github_device_oauth = github_device_oauth_path.read_text(encoding="utf-8", errors="ignore") if github_device_oauth_path.exists() else ""
    github_oauth_revocation = github_oauth_revocation_path.read_text(encoding="utf-8", errors="ignore") if github_oauth_revocation_path.exists() else ""
    gitlab_oauth_revocation = gitlab_oauth_revocation_path.read_text(encoding="utf-8", errors="ignore") if gitlab_oauth_revocation_path.exists() else ""
    gitlab_oauth_revocation_test = gitlab_oauth_revocation_test_path.read_text(encoding="utf-8", errors="ignore") if gitlab_oauth_revocation_test_path.exists() else ""
    slack_workspace_uninstall = slack_workspace_uninstall_path.read_text(encoding="utf-8", errors="ignore") if slack_workspace_uninstall_path.exists() else ""
    slack_workspace_uninstall_test = slack_workspace_uninstall_test_path.read_text(encoding="utf-8", errors="ignore") if slack_workspace_uninstall_test_path.exists() else ""
    github_oauth_resolver = github_oauth_resolver_path.read_text(encoding="utf-8", errors="ignore") if github_oauth_resolver_path.exists() else ""
    github_oauth_test = github_oauth_test_path.read_text(encoding="utf-8", errors="ignore") if github_oauth_test_path.exists() else ""
    slack_oauth_test = slack_oauth_test_path.read_text(encoding="utf-8", errors="ignore") if slack_oauth_test_path.exists() else ""
    gitlab_oauth_test = gitlab_oauth_test_path.read_text(encoding="utf-8", errors="ignore") if gitlab_oauth_test_path.exists() else ""
    microsoft_graph_oauth = microsoft_graph_oauth_path.read_text(encoding="utf-8", errors="ignore") if microsoft_graph_oauth_path.exists() else ""
    microsoft_graph_resolver = microsoft_graph_resolver_path.read_text(encoding="utf-8", errors="ignore") if microsoft_graph_resolver_path.exists() else ""
    microsoft_graph_test = microsoft_graph_test_path.read_text(encoding="utf-8", errors="ignore") if microsoft_graph_test_path.exists() else ""
    microsoft_graph_readonly = microsoft_graph_readonly_path.read_text(encoding="utf-8", errors="ignore") if microsoft_graph_readonly_path.exists() else ""
    microsoft_graph_readonly_test = microsoft_graph_readonly_test_path.read_text(encoding="utf-8", errors="ignore") if microsoft_graph_readonly_test_path.exists() else ""
    connector_model_source = connector_model_path.read_text(encoding="utf-8", errors="ignore") if connector_model_path.exists() else ""
    saved_connector_model = connector_model_source.partition("data class SavedIntegrationConnector")[2].partition("enum class LocalLlmBackend")[0]
    auto_block = personal_client.partition("RemoteTransportMode.AUTO_FAILOVER -> {")[2].partition("            }\n        }\n        return list")[0]
    checks = {
        "loopback-only default": 'unwrap_or_else(|_| "127.0.0.1".to_string())' in source,
        "explicit non-loopback opt-in": "RITAV_ALLOW_INSECURE_LAN" in source,
        "public specific bind rejected": "is_private_or_mesh_ip" in source and "Refusing public bind address" in source,
        "operating-system CSPRNG": "getrandom::getrandom" in source,
        "HMAC request verification": "verify_signed_post" in source and "HmacSha256" in source,
        "nonce replay protection": "x-ritav-nonce" in source and "MAX_NONCE_CACHE" in source,
        "bounded HTTP request body": "MAX_BODY_BYTES" in source and "read_bounded_line" in source,
        "bounded concurrent connections": "MAX_ACTIVE_CONNECTIONS" in source,
        "token-free dashboard": "fn dashboard_html()" in source and "const TOKEN" not in source,
        "no wildcard CORS": "Access-Control-Allow-Origin: *" not in source,
        "no shell-based command dispatch": 'Command::new("sh")' not in source and 'Command::new("powershell")' not in source and 'args(["-c"' not in source,
        "read-only command allowlist": "fn run_safe_command" in source and "Remote shell is disabled" in source,
        "desktop host independently enforces owner allowlist": "RITAV_ALLOWED_CAPABILITIES" in source and "required_host_capability" in source and "DENIED_HOST_CAPABILITY" in source,
        "desktop host defaults to system-info only": 'RITAV_ALLOWED_CAPABILITIES' in source and '"system-info".to_string()' in source,
        "desktop host records metadata-only audit": "append_host_audit" in source and "target_sha256" in source and "audit.jsonl" in source,
        "health reports host capabilities and no bundled relay": '"capabilities": configured_host_capabilities()' in source and '"relay_supported": false' in source,
        "desktop adapter discovery is host-reported": '"adapters": desktop_adapters::detect_installed_adapters()' in source and "detect_installed_adapters" in desktop_adapters,
        "Node package manifests are bounded, syntax-only and never execute or disclose scripts": all(marker in desktop_adapters for marker in [
            "MAX_NODE_PACKAGE_MANIFESTS: usize = 3",
            "resolve_vscode_file_path(project, relative_path)",
            "MAX_VSCODE_FILE_READ_BYTES",
            "serde_json::from_str(&content)",
            "dependencies", "devDependencies", "peerDependencies", "optionalDependencies",
            "script entry(s)", "Values and script bodies were not returned or executed.",
            "node_package_manifest_inspector_checks_json_and_fixed_framework_names_without_returning_values",
            "node_package_manifest_inspector_rejects_malformed_sections_and_oversized_files",
            "node_package_manifest_inspector_rejects_symlink_paths"
        ]),
        "Composer manifests are bounded, read-only and withhold package names and version constraints": all(marker in desktop_adapters for marker in [
            "MAX_COMPOSER_MANIFESTS: usize = 3",
            "normalize_composer_requirement_name",
            "safe_component",
            "parse_composer_dependency_sections",
            "composer_dependency_label",
            "inspect_composer_manifests",
            "require-dev",
            "Package names and version constraints were not returned; scripts were not executed.",
            'include_vscode_inspection_file("composer.json")',
            "composer_parser_recognizes_require_and_dev_dependencies_without_returning_names_or_versions",
            "composer_parser_rejects_invalid_requirement_shapes_and_unsafe_package_names",
            "composer_inspector_withholds_private_package_names_and_version_constraints",
            "composer_inspector_rejects_oversized_and_symlinked_manifests"
        ]),
        "Flutter pubspec dependency inspection is bounded, read-only and discloses only fixed ecosystem labels": all(marker in desktop_adapters for marker in [
            "MAX_PUBSPEC_MANIFESTS: usize = 3",
            "normalize_pubspec_package_name",
            "strip_pubspec_inline_comment",
            "validate_pubspec_version_scalar",
            "parse_pubspec_dependency_sections",
            "pubspec_dependency_label",
            "inspect_pubspec_manifests",
            "dependencies",
            "dev_dependencies",
            "sdk: flutter",
            "Package names and version constraints were not returned; YAML was not executed.",
            'include_vscode_inspection_file("pubspec.yaml")',
            "pubspec_parser_recognizes_root_dependency_sections_and_flutter_sdk_entries_without_names_or_versions",
            "pubspec_parser_rejects_yaml_features_and_unsafe_dependency_entries",
            "pubspec_inspector_withholds_private_package_names_and_version_constraints",
            "pubspec_inspector_rejects_oversized_and_symlinked_manifests"
        ]),
        "Ruby Bundler lockfile inspection is bounded, read-only and withholds gem names and versions": all(marker in desktop_adapters for marker in [
            "MAX_GEMFILE_LOCK_MANIFESTS: usize = 3",
            "normalize_locked_gem_name",
            "parse_gemfile_lock_specs",
            "locked_gem_label",
            "inspect_gemfile_lock_manifests",
            'lower=="gemfile.lock"',
            'include_vscode_inspection_file("Gemfile.lock")',
            "resolved gem specification(s)",
            "Gem names and versions were not returned; Ruby/Gemfile code was not executed.",
            "gemfile_lock_parser_recognizes_locked_specs_without_names_or_versions",
            "gemfile_lock_parser_rejects_malformed_spec_entries_and_unsafe_names",
            "gemfile_lock_inspector_withholds_private_gem_names_and_versions",
            "gemfile_lock_inspector_rejects_oversized_and_symlinked_lockfiles"
        ]),
        ".NET NuGet packages.lock.json inspection is bounded, read-only and withholds package IDs, versions and hashes": all(marker in desktop_adapters for marker in [
            "MAX_NUGET_LOCK_MANIFESTS: usize = 3",
            "normalize_nuget_package_id",
            "parse_nuget_lock_dependencies",
            "nuget_package_label",
            "inspect_nuget_lock_manifests",
            '"version").and_then(serde_json::Value::as_u64)!=Some(1)',
            '"Direct"=>direct=direct.saturating_add(1)',
            '"Transitive"=>transitive=transitive.saturating_add(1)',
            'include_vscode_inspection_file("packages.lock.json")',
            "Package IDs, versions, hashes and framework values were not returned.",
            "nuget_lock_parser_recognizes_direct_and_transitive_packages_without_ids_or_versions",
            "nuget_lock_parser_rejects_invalid_schema_package_ids_and_version_shapes",
            "nuget_lock_inspector_withholds_private_package_ids_versions_hashes_and_frameworks",
            "nuget_lock_inspector_rejects_oversized_and_symlinked_manifests"
        ]),
        "SwiftPM Package.resolved schema 1–3 inspection is bounded, read-only and withholds package identities and source metadata": all(marker in desktop_adapters for marker in [
            "MAX_SWIFT_RESOLVED_MANIFESTS: usize = 3",
            "MAX_SWIFT_RESOLVED_PINS: usize = 256",
            "normalize_swift_package_identity",
            "validate_swift_resolved_state",
            "parse_swift_package_resolved",
            "swift_package_label",
            "inspect_swift_package_resolved_manifests",
            'if !(1..=3).contains(&schema)',
            '"Package.resolved"',
            'include_vscode_inspection_file("Package.resolved")',
            "Package identities, repository locations, revisions, branches and versions were not returned.",
            "swift_package_resolved_parser_recognizes_schema_versions_one_two_and_three",
            "swift_package_resolved_parser_rejects_unknown_schemas_and_unsafe_pin_shapes",
            "swift_package_resolved_inspector_withholds_private_names_locations_revisions_and_versions",
            "swift_package_resolved_inspector_rejects_oversized_and_symlinked_lockfiles"
        ]),
        "npm package-lock.json v1/v2/v3 inspection is bounded, read-only and withholds package names and resolved sources": all(marker in desktop_adapters for marker in [
            "MAX_NPM_LOCK_MANIFESTS: usize = 3",
            "MAX_NPM_LOCK_PACKAGES: usize = 512",
            "normalize_npm_lock_package_identity",
            "parse_npm_lock_package_path",
            "validate_npm_lock_dependency_map",
            "parse_npm_package_lock",
            "npm_lock_package_label",
            "inspect_npm_package_lock_manifests",
            "matches!(lockfile_version, 2 | 3)",
            '"package-lock.json"',
            'include_vscode_inspection_file("package-lock.json")',
            "Package names, versions, resolved sources and integrity values were not returned.",
            "npm_package_lock_parser_recognizes_v2_v3_and_scoped_nested_packages",
            "npm_package_lock_parser_rejects_unsupported_schemas_paths_and_shapes",
            "npm_package_lock_inspector_withholds_private_names_versions_sources_and_integrity",
            "npm_package_lock_inspector_rejects_oversized_and_symlinked_lockfiles"
        ]),
        "npm package-lock.json v1 nested tree parsing is depth/count bounded and read-only": all(marker in desktop_adapters for marker in [
            "MAX_NPM_LOCK_V1_DEPTH: usize = 32",
            "collect_npm_lock_v1_dependency_tree",
            "parse_npm_package_lock_v1",
            "validate_npm_lock_optional_bool",
            'validate_npm_lock_dependency_map(package, "requires")',
            'if lockfile_version == 1',
            "*package_count > MAX_NPM_LOCK_PACKAGES",
            "npm_package_lock_v1_parser_recognizes_nested_and_scoped_dependencies",
            "npm_package_lock_v1_dispatch_and_parser_rejects_bad_nested_shapes",
            "npm_package_lock_v1_parser_rejects_excessive_depth_and_package_count",
            "npm_package_lock_v1_inspector_withholds_private_tree_names_versions_and_sources"
        ]),
        "Pipenv Pipfile.lock pipfile-spec 6 inspection is bounded, read-only and withholds package metadata": all(marker in desktop_adapters for marker in [
            "MAX_PIPFILE_LOCK_FILES: usize = 3",
            "MAX_PIPFILE_LOCK_CATEGORIES: usize = 16",
            "MAX_PIPFILE_LOCK_PACKAGES: usize = 512",
            "MAX_PIPFILE_LOCK_HASHES: usize = 32",
            "MAX_PIPFILE_LOCK_SOURCES: usize = 16",
            "normalize_pipfile_lock_package_name",
            "validate_pipfile_lock_metadata",
            "const META_KEYS: &[&str] = &[",
            "const ALLOWED_KEYS: &[&str] = &[",
            "validate_pipfile_lock_package",
            "parse_pipfile_lock",
            "pipfile_lock_package_label",
            "inspect_pipfile_lock_manifests",
            'meta.get("pipfile-spec").and_then(serde_json::Value::as_u64) != Some(6)',
            'include_vscode_inspection_file("Pipfile.lock")',
            "Package names, versions, hashes, indexes, markers and source locations were not returned.",
            "pipfile_lock_parser_recognizes_default_develop_and_custom_categories",
            "pipfile_lock_parser_rejects_bad_spec_hash_categories_and_package_metadata",
            "pipfile_lock_inspector_withholds_private_names_versions_hashes_and_sources",
            "pipfile_lock_inspector_rejects_oversized_and_symlinked_lockfiles"
        ]),
        "Poetry lockfile inspection is bounded, read-only and discloses only fixed ecosystem labels": all(marker in desktop_adapters for marker in [
            "MAX_POETRY_LOCK_FILES: usize = 3",
            "MAX_POETRY_LOCK_PACKAGES: usize = 512",
            "MAX_POETRY_LOCK_LINES: usize = 512",
            "MAX_POETRY_LOCK_LINE_BYTES: usize = 2_048",
            "parse_poetry_lock",
            "inspect_poetry_lock_manifests",
            'include_vscode_inspection_file("poetry.lock")',
            "Package names, versions, groups, hashes and source metadata were not returned.",
            "poetry_lock_parser_recognizes_supported_package_records_without_returning_values",
            "poetry_lock_parser_rejects_unsupported_versions_malformed_records_and_excessive_packages",
            "poetry_lock_inspector_withholds_private_names_versions_hashes_and_sources",
            "poetry_lock_inspector_rejects_oversized_and_symlinked_lockfiles"
        ]),
        "Python requirements manifests are bounded and report only fixed package labels without exposing raw lines": all(marker in desktop_adapters for marker in [
            "MAX_PYTHON_REQUIREMENT_FILES: usize = 3",
            "parse_python_requirement_name",
            "resolve_vscode_file_path(project, relative_path)",
            "MAX_VSCODE_FILE_READ_BYTES",
            "scanned_lines > 512",
            "contains_vscode_secret_marker(&content)",
            "Raw requirements, versions, URLs and option values were not returned.",
            "python_requirements_inspector_recognizes_fixed_framework_names_without_returning_versions_or_private_names",
            "python_requirements_parser_ignores_options_urls_and_local_paths",
            "python_requirements_inspector_rejects_oversized_and_symlink_files"
        ]),
        "PEP 621 pyproject dependency inspection is bounded and never returns package values": all(marker in desktop_adapters for marker in [
            "MAX_PYPROJECT_FILES: usize = 3",
            "parse_pep621_dependency_arrays",
            "parse_toml_dependency_array",
            "unsupported or malformed PEP 621 dependency-array syntax; contents withheld.",
            "Package names, versions and dependency strings were not returned.",
            "pyproject_inspector_reads_pep621_dependency_arrays_without_exposing_names_or_versions",
            "pyproject_dependency_parser_rejects_non_string_arrays_and_duplicate_project_dependencies",
            "pyproject_inspector_skips_oversized_and_symlinked_manifests"
        ]),
        "Go module inspection is bounded, read-only and does not disclose module paths or versions": all(marker in desktop_adapters for marker in [
            "MAX_GO_MOD_FILES: usize = 3",
            '"mod" | "rb"',
            "parse_go_module_requirements",
            "is_safe_go_module_path",
            "github.com/gin-gonic/gin",
            "google.golang.org/grpc",
            "Module paths and versions were not returned.",
            "go_mod_parser_recognizes_module_and_require_blocks_without_returning_paths_or_versions",
            "go_mod_parser_rejects_malformed_require_declarations_and_unclosed_blocks",
            "go_mod_inspector_withholds_private_module_paths_and_versions",
            "go_mod_inspector_rejects_oversized_and_symlinked_manifests"
        ]),
        "Cargo manifest inspection is bounded, read-only and withholds crate names and versions": all(marker in desktop_adapters for marker in [
            "MAX_CARGO_MANIFEST_FILES: usize = 3",
            "parse_cargo_manifest_dependencies",
            "parse_cargo_dependency_value",
            "split_cargo_inline_table_fields",
            "cargo_dependency_label",
            "inspect_cargo_manifests",
            "Crate names and version requirements were not returned.",
            "cargo_manifest_parser_recognizes_root_dependency_tables_and_allowlisted_crates",
            "cargo_manifest_parser_rejects_malformed_inline_tables_and_duplicate_versions",
            "cargo_manifest_inspector_withholds_private_crate_names_and_versions",
            "cargo_manifest_inspector_rejects_oversized_and_symlinked_manifests"
        ]),
        "Maven POM inspection is bounded, rejects entity declarations and withholds artifact IDs and versions": all(marker in desktop_adapters for marker in [
            "MAX_MAVEN_POM_FILES: usize = 3",
            "parse_maven_pom_dependencies",
            "xml_tag_end",
            "xml_safe_name",
            "maven_artifact_label",
            "inspect_maven_pom_files",
            "Artifact IDs and versions were not returned.",
            "maven_pom_parser_recognizes_only_direct_allowlisted_dependencies",
            "maven_pom_parser_rejects_malformed_xml_and_entity_declarations",
            "maven_pom_inspector_withholds_private_artifact_ids_and_versions",
            "maven_pom_inspector_rejects_oversized_and_symlinked_manifests"
        ]),
        "Gradle version catalog inspection is bounded, read-only and withholds aliases and coordinates": all(marker in desktop_adapters for marker in [
            "MAX_GRADLE_VERSION_CATALOG_FILES: usize = 3",
            "MAX_GRADLE_VERSION_CATALOG_LIBRARIES: usize = 256",
            "MAX_GRADLE_VERSION_CATALOG_PLUGINS: usize = 128",
            "MAX_GRADLE_VERSION_CATALOG_LINE_BYTES: usize = 2_048",
            "parse_gradle_catalog_string",
            "split_gradle_catalog_fields",
            "parse_gradle_catalog_dependency",
            "parse_gradle_catalog_plugin",
            "gradle_plugin_label",
            "parse_gradle_version_catalog",
            "inspect_gradle_version_catalogs",
            'include_vscode_inspection_file("libs.versions.toml")',
            "Alias names, plugin IDs, module coordinates and versions were not returned.",
            "gradle_version_catalog_parser_recognizes_module_and_group_name_aliases",
            "gradle_version_catalog_parser_rejects_unsupported_tables_duplicates_and_bad_coordinates",
            "gradle_version_catalog_parser_recognizes_plugin_ids_and_withholds_plugin_values",
            "gradle_version_catalog_parser_rejects_invalid_plugins_and_plugin_overflow",
            "gradle_version_catalog_inspector_withholds_aliases_coordinates_and_versions",
            "gradle_version_catalog_inspector_rejects_oversized_and_symlinked_catalogs"
        ]),
        "Gradle build-script inspection is bounded, read-only and withholds dependency coordinates and versions": all(marker in desktop_adapters for marker in [
            "MAX_GRADLE_BUILD_FILES: usize = 3",
            "parse_gradle_dependency_coordinate",
            "gradle_brace_delta",
            "parse_gradle_dependency_declarations",
            "CONFIGURATIONS: &[&str]",
            "gradle_dependency_label",
            "inspect_gradle_build_files",
            "Artifact coordinates and versions were not returned.",
            'include_vscode_inspection_file("build.gradle")',
            'include_vscode_inspection_file("build.gradle.kts")',
            "gradle_parser_recognizes_direct_quoted_dependencies_and_ignores_dynamic_values",
            "gradle_parser_rejects_nested_blocks_and_unclosed_dependencies",
            "gradle_inspector_withholds_private_coordinates_and_versions",
            "gradle_inspector_rejects_oversized_and_symlinked_manifests"
        ]),
        "Unreal .uproject inspection is bounded, read-only and withholds private manifest identifiers": all(marker in desktop_adapters for marker in [
            "MAX_UNREAL_PROJECT_MODULES: usize = 64",
            "MAX_UNREAL_PROJECT_PLUGINS: usize = 128",
            "MAX_UNREAL_PROJECT_TARGET_PLATFORMS: usize = 32",
            "MAX_UNREAL_PROJECT_LINES: usize = 512",
            "parse_unreal_project_manifest",
            "inspect_unreal_project_manifest",
            "Module/plugin names, engine association, descriptions, dependency names and platform names were not returned.",
            "unreal_project_manifest_parser_accepts_safe_metadata_and_returns_counts_only",
            "unreal_project_manifest_parser_rejects_unknown_fields_invalid_arrays_and_oversized_input",
            "unreal_project_manifest_inspector_withholds_private_metadata",
            "unreal_project_manifest_inspector_rejects_oversized_and_symlinked_files"
        ]) and 'supportedGameProjectVerifierIds = setOf("unity", "godot", "unreal")' in remote_control_ui,
        "desktop adapter catalog version reflects cumulative read-only inspection v1.32": 'const ADAPTER_VERSION: &str = "1.32.0";' in desktop_adapters,
        "Unity enabled-scene inspection is bounded, read-only and withholds scene and asset identifiers": all(marker in desktop_adapters for marker in [
            "MAX_UNITY_BUILD_SETTINGS_BYTES: u64 = 16 * 1024",
            "MAX_UNITY_BUILD_SETTINGS_LINES: usize = 512",
            "MAX_UNITY_SCENE_FILES: usize = 8",
            "MAX_UNITY_SCENE_BYTES: u64 = 256 * 1024",
            "MAX_UNITY_SCENE_LINES: usize = 20_000",
            "parse_unity_enabled_scene_paths",
            "parse_unity_scene_yaml",
            "inspect_unity_scene_build_settings",
            "unity_build_settings_parser_accepts_enabled_scenes_and_skips_disabled_scenes",
            "unity_build_settings_parser_rejects_traversal_duplicates_and_excessive_scenes",
            "unity_scene_yaml_parser_counts_only_fixed_object_classes_and_rejects_bad_headers",
            "unity_scene_inspector_withholds_scene_paths_and_rejects_oversized_scene_files",
            "Scene names, object names, script identifiers, GUIDs, asset paths and serialized property values were withheld."
        ]) and 'const ADAPTER_VERSION: &str = "1.32.0";' in desktop_adapters and '"1.32.0"' in remote_control_ui,
        "Unity Package Manager manifest inspection is bounded, read-only and withholds package identifiers and specifications": all(marker in desktop_adapters for marker in [
            "MAX_UNITY_PACKAGE_MANIFEST_BYTES: usize = 16 * 1024",
            "MAX_UNITY_PACKAGE_MANIFEST_LINES: usize = 512",
            "MAX_UNITY_PACKAGE_DEPENDENCIES: usize = 256",
            "parse_unity_packages_manifest",
            "unity_package_label",
            "inspect_unity_packages_manifest",
            "Package identifiers, versions, registry URLs, hashes and private package names were not returned.",
            "unity_packages_manifest_parser_accepts_bounded_dependency_map_and_recognizes_labels",
            "unity_packages_manifest_parser_rejects_invalid_dependency_records_and_oversized_input",
            "unity_packages_manifest_inspector_withholds_package_ids_versions_and_registry_data",
            "unity_packages_manifest_inspector_rejects_oversized_and_symlinked_paths"
        ]) and 'const ADAPTER_VERSION: &str = "1.32.0";' in desktop_adapters and '"1.31.0", "1.32.0"' in remote_control_ui,
        "VS Code and JetBrains workspace verification route is guarded by the existing file-workspace host capability": '"/api/control/inspect-project" => Some("file-workspace")' in source and '"/api/control/inspect-project" => desktop_adapters::inspect_project_workspace(target)' in source,
        "desktop app launch uses the curated identifier catalog": "desktop_adapters::launch(app_name)" in source and "find_by_target" in desktop_adapters,
        "Steam discovery and launch routes use separate owner capabilities and fixed host actions": all(marker in source for marker in [
            '"/api/control/steam-discover" => Some("steam-library-read")',
            '"/api/control/steam-launch-game" => Some("open-app")',
            '"/api/control/steam-discover" => desktop_adapters::discover_steam_games()',
            '"/api/control/steam-launch-game" => desktop_adapters::launch_steam_game(target)'
        ]),
        "Steam library discovery reads bounded text VDF manifests and rejects incomplete, traversal and symlink entries": all(marker in desktop_adapters for marker in [
            "MAX_STEAM_VDF_BYTES: usize = 128 * 1024",
            "MAX_STEAM_VDF_DEPTH: usize = 16",
            "MAX_STEAM_LIBRARIES: usize = 24",
            "MAX_STEAM_DIRECTORY_ENTRIES: usize = 4_096",
            "MAX_STEAM_MANIFESTS: usize = 512",
            "MAX_STEAM_DIRECTORY_ENTRIES: usize = 4_096",
            "MAX_STEAM_OUTPUT_GAMES: usize = 24",
            "libraryfolders.vdf",
            "appmanifest_",
            "StateFlags",
            "flags & 4 == 0",
            "canonical_steam_library_root",
            "fs::symlink_metadata",
            "normalized_path.chars().any(|character| character.is_control())",
            "install_dir.chars().any(|character| character.is_control())",
            "visited_libraries >= MAX_STEAM_LIBRARIES",
            "visited_entries >= MAX_STEAM_DIRECTORY_ENTRIES",
            "steamapps.join(\"common\")",
            "read_steam_vdf_file"
        ]) and all(marker in desktop_adapters for marker in [
            "steam_vdf_parser_handles_nested_objects_comments_and_escaped_paths",
            "steam_vdf_parser_rejects_unclosed_objects_and_excessive_nesting",
            "steam_manifest_inventory_only_lists_fully_installed_games_in_detected_libraries",
            "steam_manifest_inventory_rejects_traversal_install_directories_and_mismatched_ids"
        ]),
        "Steam game launch accepts only a locally installed canonical numeric App ID and opens the fixed Steam URI handler without shell execution": all(marker in desktop_adapters for marker in [
            "fn validate_steam_app_id",
            "scan_steam_games_in_roots(&roots)",
            "steam://run/{app_id}",
            "open_steam_protocol_uri(&steam_uri)",
            'open_steam_protocol_uri("steam://open/games")',
            "steam_app_ids_must_be_canonical_positive_decimal_values"
        ]) and all(unsafe_call not in desktop_adapters.partition("pub fn launch_steam_game")[2].partition("/// Validates a project")[0] for unsafe_call in [
            'Command::new(\"sh\")', 'Command::new(\"cmd\")', 'Command::new(\"powershell\")'
        ]),
        "Existing IDE creative and game project adapter capability gates retain backward compatibility through v1.32.0": all(marker in remote_control_ui for marker in [
            '"1.10.0", "1.11.0", "1.12.0", "1.13.0", "1.14.0", "1.15.0", "1.16.0", "1.17.0", "1.18.0", "1.19.0", "1.20.0", "1.21.0", "1.22.0", "1.23.0", "1.24.0", "1.25.0", "1.26.0", "1.27.0", "1.28.0", "1.29.0", "1.30.0", "1.31.0", "1.32.0")',
            '"1.9.0", "1.10.0", "1.11.0", "1.12.0", "1.13.0", "1.14.0", "1.15.0", "1.16.0", "1.17.0", "1.18.0", "1.19.0", "1.20.0", "1.21.0", "1.22.0", "1.23.0", "1.24.0", "1.25.0", "1.26.0", "1.27.0", "1.28.0", "1.29.0", "1.30.0", "1.31.0", "1.32.0")',
            '"1.6.0", "1.7.0", "1.8.0", "1.9.0", "1.10.0", "1.11.0", "1.12.0", "1.13.0", "1.14.0", "1.15.0", "1.16.0", "1.17.0", "1.18.0", "1.19.0", "1.20.0", "1.21.0", "1.22.0", "1.23.0", "1.24.0", "1.25.0", "1.26.0", "1.27.0", "1.28.0", "1.29.0", "1.30.0", "1.31.0", "1.32.0")'
        ]),
        "Steam Android UI requires a reported supported adapter version, numeric App ID review and separate explicit launch confirmation": all(marker in remote_control_ui for marker in [
            'it.id == \"steam\" && it.version in setOf(\"1.11.0\", \"1.12.0\", \"1.13.0\", \"1.14.0\", \"1.15.0\", \"1.16.0\", \"1.17.0\", \"1.18.0\", \"1.19.0\", \"1.20.0\", \"1.21.0\", \"1.22.0\", \"1.23.0\", \"1.24.0\", \"1.25.0\", \"1.26.0\", \"1.27.0\", \"1.28.0\", \"1.29.0\", \"1.30.0\", \"1.31.0\", \"1.32.0\")',
            'onExecute(\"steam-discover\", \"\")',
            "steam_discover_library",
            "HostCapabilityScope.STEAM_LIBRARY_READ",
            'Regex(\"^[1-9][0-9]{0,9}$\")',
            "Launch this Steam game?",
            "steam_confirm_game_launch",
            'onExecute(\"steam-launch-game\", appId)'
        ]),
        "Steam controller dispatch maps discovery and launch to separate capabilities and permits an empty target only for discovery": all(marker in device_bridge for marker in [
            '"steam-discover" -> ai.ritav.agiagent.domain.HostCapabilityScope.STEAM_LIBRARY_READ',
            '"steam-launch-game" -> ai.ritav.agiagent.domain.HostCapabilityScope.OPEN_APP',
            '"steam-discover" -> "$cleanBase/api/control/steam-discover"',
            '"steam-launch-game" -> "$cleanBase/api/control/steam-launch-game"'
        ]) and all(marker in personal_client for marker in [
            '"steam-discover" -> HostCapabilityScope.STEAM_LIBRARY_READ',
            '"steam-launch-game" -> HostCapabilityScope.OPEN_APP',
            '"steam-discover" -> "/api/control/steam-discover"',
            '"steam-launch-game" -> "/api/control/steam-launch-game"'
        ]) and 'action != "steam-discover"' in viewmodel,
        "Steam health parsing returns the separately granted library-read permission to the controller": '"steam-library-read" -> HostCapabilityScope.STEAM_LIBRARY_READ' in personal_client,
        "Steam adapter v1.11.0 is accepted by the Android host adapter manifest policy": '"steam","displayName":"Steam","version":"1.11.0"' in (ROOT / "app/src/test/java/ai/ritav/agiagent/data/DesktopHostAdapterPolicyTest.kt").read_text(encoding="utf-8") and "id !in allowedIds" in (ROOT / "app/src/main/java/ai/ritav/agiagent/data/DesktopHostAdapterPolicy.kt").read_text(encoding="utf-8"),
        "Steam library permission is not exposed as a self-hosted server capability": "HostCapabilityScope.entries.filterNot { it == HostCapabilityScope.STEAM_LIBRARY_READ }" in (ROOT / "app/src/main/java/ai/ritav/agiagent/ui/team/TeamAndSelfHostedStudioDialog.kt").read_text(encoding="utf-8"),
        "Steam library discovery detection does not rely solely on Steam being present on PATH": 'adapter.id == "steam" && !discover_steam_roots().is_empty()' in desktop_adapters and 'env::var_os("RITAV_STEAM_ROOT")' in desktop_adapters,
        "Steam protocol handler uses only fixed OS URL launchers": all(marker in desktop_adapters.partition("fn open_steam_protocol_uri")[2].partition("/// Launches a catalog app")[0] for marker in [
            'Command::new("explorer.exe").arg(uri)',
            'Command::new("open").arg(uri)',
            'Command::new("xdg-open").arg(uri)'
        ]) and all(blocked not in desktop_adapters.partition("fn open_steam_protocol_uri")[2].partition("/// Launches a catalog app")[0] for blocked in [
            'Command::new("sh")', 'Command::new("cmd")', 'Command::new("powershell")'
        ]),
        "expanded desktop adapter catalog remains bounded and synchronized": "CATALOG: [DesktopAdapterDefinition; 18]" in desktop_adapters and all(f'id: "{app_id}"' in desktop_adapters and f'DesktopIntegrationPreset("{app_id}"' in (ROOT / "app/src/main/java/ai/ritav/agiagent/data/DesktopIntegrationCatalog.kt").read_text(encoding="utf-8") for app_id in ["pycharm", "webstorm", "rider", "inkscape", "audacity", "obs-studio", "postman", "insomnia"]),
        "file-workspace route has an independent host capability gate": '"/api/control/open-project" => Some("file-workspace")' in source and '"/api/control/inspect-project" => Some("file-workspace")' in source,
        "project opening requires configured owner roots": '"RITAV_ALLOWED_PROJECT_ROOTS"' in desktop_adapters and "validate_project_path" in desktop_adapters,
        "Android dispatch history redacts project paths": "open-project" in personal_client and "[PROJECT PATH REDACTED]" in personal_client and "safeDispatchLogTarget(action, target)" in personal_client,
        "project opening canonicalizes paths before containment": "fs::canonicalize(requested)" in desktop_adapters and "canonical.starts_with(root)" in desktop_adapters,
        "project opening rejects unknown adapters and extra payload fields": "object.len() != 2" in desktop_adapters and "find_by_id(adapter_id)" in desktop_adapters,
        "project opening uses fixed app arguments and no shell": "launch_project_process" in desktop_adapters and 'Command::new("sh")' not in desktop_adapters and 'Command::new("powershell")' not in desktop_adapters,
        "project launch requires explicit trust confirmation": "showProjectTrustDialog" in remote_control_ui and "confirm_trusted_project_open" in remote_control_ui and "Continue only when you trust this project" in remote_control_ui,
        "IDE workspace verification is bounded metadata-only and never reads contents": "collect_vscode_workspace_metadata" in desktop_adapters and "fs::read_dir" in vscode_inspector and "const MAX_VSCODE_INSPECTION_FILES: usize = 60" in desktop_adapters and "MAX_VSCODE_INSPECTION_STEPS" in vscode_inspector and "metadata.len()" in vscode_inspector and "File::open(" not in vscode_inspector and "read_to_string(" not in vscode_inspector and "read_to_end(" not in vscode_inspector,
        "IDE verification skips symlinks, generated/dependency folders and likely credentials": "kind.is_symlink()" in desktop_adapters and "skip_vscode_inspection_directory" in desktop_adapters and "include_vscode_inspection_file" in desktop_adapters and "lower.starts_with('.')" in desktop_adapters and "MAX_VSCODE_INSPECTION_FILE_BYTES" in desktop_adapters,
        "IDE and game-engine verification recognizes project markers while guarding manifests from symlinks": all(marker in desktop_adapters for marker in ["cargo.toml", "package.json", "pyproject.toml", "go.mod", "build.gradle", "pubspec.yaml", "JetBrains .idea metadata directory", "JetBrains module file(s)", "Unity Assets directory", "Unity ProjectSettings directory", "Godot project.godot manifest", "is_safe_project_file", '"gdshader"', '"tscn"', '"tres"', '"compute"', '"asmdef"']) and "JetBrains checks also report .idea directory and .iml module metadata" in remote_control_ui,
        "Godot main-scene inspection is bounded, read-only and validates project-local resource paths without following symlinks": all(marker in desktop_adapters for marker in ["MAX_GODOT_PROJECT_CONFIG_BYTES", "MAX_GODOT_SCENE_BYTES", "MAX_GODOT_SCENE_LINES", "parse_godot_main_scene_setting", "resolve_godot_project_resource", "inspect_godot_scene_summary", "run/main_scene", "[gd_scene", "res://", "uid://", "is_symlink()"]) and all(marker in desktop_adapters for marker in ["godot_scene_inspector_summarizes_safe_main_scene", "godot_scene_inspector_rejects_traversal", "godot_scene_inspector_rejects_symlinked_external_resources"]),
        "Project verification is limited to explicitly selected host-reported IDE engine and creative adapters with versioned game/document gates through v1.32": 'val supportedWorkspaceVerifierIds = setOf(' in remote_control_ui and all(adapter in remote_control_ui for adapter in ['"blender"', '"unity"', '"godot"', '"krita"', '"gimp"', '"inkscape"', '"audacity"']) and '"1.27.0", "1.28.0", "1.29.0", "1.30.0", "1.31.0", "1.32.0")' in remote_control_ui and "supportsProjectWorkspaceVerification" in remote_control_ui and "inspect_ide_workspace_readonly" in remote_control_ui and 'onExecute("inspect-project", payload)' in remote_control_ui,
        "Creative document verification reads only a bounded format header and never parses or edits the document": "MAX_CREATIVE_DOCUMENT_HEADER_BYTES: u64 = 4 * 1024" in creative_document_reader and "file.take(MAX_CREATIVE_DOCUMENT_HEADER_BYTES)" in creative_document_reader and "document_signature_summary" in creative_document_reader and "read_to_end" in creative_document_reader and "no document content was parsed, edited, uploaded or executed" in desktop_adapters,
        "Inkscape SVG replacement preview is exact-field, bounded, permission-gated and never writes": "preview_inkscape_svg_edit" in desktop_adapters and "MAX_CREATIVE_EDIT_REQUEST_BYTES" in inkscape_svg_editor and 'Some("inkscape")' in inkscape_svg_editor and "validate_inkscape_svg" in inkscape_svg_editor and '"writePerformed": false' in inkscape_svg_editor and '"/api/control/preview-creative-document-edit" => Some("file-content-write")' in source and '"/api/control/preview-creative-document-edit" => desktop_adapters::preview_inkscape_svg_edit(target)' in source,
        "Inkscape SVG preview rejects scripts event handlers entities and external references": all(marker in inkscape_svg_editor for marker in ['"<!doctype"', '"<!entity"', '"<script"', '"<foreignobject"', '"javascript:"', '"url(http"', "contains_svg_event_handler", "8 KiB"]) and "inkscape_svg_editor_accepts_benign_svg_and_rejects_active_content" in desktop_adapters,
        "Inkscape SVG Apply is adapter-specific, hash-bound and backed up before atomic replacement": all(marker in inkscape_svg_editor for marker in ["parse_inkscape_file_apply_request", "replacementSha256", "atomic_replace_inkscape_svg", "ensure_inkscape_backup_capacity", '"adapterId": "inkscape"', '"rollbackAvailable": true']),
        "Inkscape Apply remains available on adapter v1.9.0 and newer": "private fun isAdapterVersionAtLeast(" in viewmodel and "isAdapterVersionAtLeast(adapter.version, 1, 9)" in viewmodel,
        "Inkscape SVG rollback verifies manifest, backup bytes and current applied hash before restore": all(marker in inkscape_svg_editor for marker in ["parse_inkscape_file_rollback_request", "rollback_inkscape_svg_edit", "Protected Inkscape backup failed its SHA-256 integrity check", "SVG changed after apply. Rollback would overwrite newer edits", "fs::remove_file(&backup_path)"]),
        "Inkscape creative write routes are separately owner-gated": all(marker in source for marker in ['"/api/control/apply-creative-document-edit" => Some("file-content-write")', '"/api/control/rollback-creative-document-edit" => Some("file-content-write")', "desktop_adapters::apply_inkscape_svg_edit(target)", "desktop_adapters::rollback_inkscape_svg_edit(target)"]),
        "Inkscape Android bridge actions stay behind the independent file-content-write controller and host grants": all(marker in device_bridge for marker in ['"apply-creative-document-edit"', '"rollback-creative-document-edit"', "FILE_CONTENT_WRITE"]),
        "Inkscape Android preview stores proposed SVG only in transient state and validates its hash": all(marker in viewmodel for marker in ["pendingInkscapeSvgEdit = PendingInkscapeSvgEdit", "computedReplacementSha != replacementSha", "replacementContent = replacementContent", "applyRemoteInkscapeSvgEdit", "rollbackRemoteInkscapeSvgEdit", "previewText=<redacted>", "replacementContent=<redacted>"]),
        "Inkscape Android review UI requires separate Apply and Rollback actions": all(marker in remote_control_ui for marker in ["apply_inkscape_svg_edit", "rollback_inkscape_svg_edit", "Apply Reviewed SVG", "Rollback Original SVG"]),
        "Inkscape recovery callbacks are connected through the approvals screen": all(marker in approvals_screen for marker in ["pendingInkscapeSvgEdit", "applyRemoteInkscapeSvgEdit", "rollbackRemoteInkscapeSvgEdit"]),
        "Inkscape preview response is hash-checked and SVG preview state remains transient": 'action == "read-project-file" || action == "preview-creative-document-edit"' in viewmodel and 'preview.optString("adapterId") != "inkscape"' in viewmodel and 'preview.optBoolean("writePerformed", true)' in viewmodel and 'pendingInkscapeSvgEdit = PendingInkscapeSvgEdit(' in viewmodel and 'computedReplacementSha != replacementSha' in viewmodel and 'showBanner("SVG preview ready.' in viewmodel and "remoteTaskLogs =" not in viewmodel.partition('if (action == "read-project-file" || action == "preview-creative-document-edit")')[2].partition("val identity = ensureControllerIdentity()")[0] and "commitWorkspace(" not in viewmodel.partition('if (action == "read-project-file" || action == "preview-creative-document-edit")')[2].partition("val identity = ensureControllerIdentity()")[0],
        "Android exposes Inkscape preview only with explicit file-content-write permission": '"preview-creative-document-edit"' in device_bridge and 'ai.ritav.agiagent.domain.HostCapabilityScope.FILE_CONTENT_WRITE' in device_bridge and '"preview-creative-document-edit" -> "$cleanBase/api/control/preview-creative-document-edit"' in device_bridge and 'onExecute("preview-creative-document-edit", payload)' in remote_control_ui and '"preview_inkscape_svg_edit"' in remote_control_ui,
        "Unity project verification requires safe Assets ProjectSettings and non-symlink manifests while launch remains disabled": "ProjectKind::UnityProject" in desktop_adapters and 'is_safe_project_directory(&canonical.join("Assets"))' in desktop_adapters and 'is_safe_project_directory(&canonical.join("ProjectSettings"))' in desktop_adapters and 'is_safe_project_directory(&canonical.join("Packages"))' in desktop_adapters and 'if adapter_id == "unity"' in desktop_adapters and "Unity project launch through Unity Hub is not enabled" in desktop_adapters and "unity_project_rejects_a_symlinked_packages_manifest_parent" in desktop_adapters and "unity_hub_open_project_is_explicitly_disabled" in desktop_adapters,
        "Android inspect-project dispatch uses the file-workspace grant and redacts the workspace payload": '"file-workspace", "open-project", "inspect-project" -> HostCapabilityScope.FILE_WORKSPACE' in personal_client and '"inspect-project" -> "/api/control/inspect-project"' in personal_client and '"inspect-project" -> "[PROJECT INSPECTION PAYLOAD REDACTED]"' in personal_client,
        "VS Code file reader has its own host-owner capability route": '"file-content-read"' in source and '"/api/control/read-project-file" => Some("file-content-read")' in source and '"/api/control/read-project-file" => desktop_adapters::read_vscode_file(target)' in source,
        "VS Code file reader request contains only adapter, approved project path and one relative path": 'object.len() != 3' in vscode_file_reader and 'key != "adapterId" && key != "projectPath" && key != "relativePath"' in vscode_file_reader,
        "VS Code file reader rejects traversal and hidden/generated directory components": 'part == ".."' in vscode_file_reader and 'skip_vscode_inspection_directory(part)' in vscode_file_reader and "clean.starts_with('/')" in vscode_file_reader,
        "VS Code file reader rejects symlinks and canonical path escapes": "fs::symlink_metadata(&candidate)" in vscode_file_reader and "link_metadata.file_type().is_symlink()" in vscode_file_reader and "current.starts_with(&canonical_project)" in vscode_file_reader,
        "VS Code file reader is bounded to one 16 KiB UTF-8 text file": "MAX_VSCODE_FILE_READ_BYTES: u64 = 16 * 1024" in vscode_file_reader and "File::open(&resolved)" in vscode_file_reader and "MAX_VSCODE_FILE_READ_BYTES + 1" in vscode_file_reader and "String::from_utf8(bytes)" in vscode_file_reader,
        "VS Code file reader checks sensitive content before returning it": "inspect_outbound_payload(&content)" in vscode_file_reader and "if !firewall.allowed || contains_vscode_secret_marker(&content)" in vscode_file_reader and "contains_vscode_secret_marker" in desktop_adapters and all(prefix in desktop_adapters for prefix in ["github_pat_", "xoxb-", "xoxp-", "glpat-"]),
        "VS Code file reading requires adapter v1.4.0 or newer and a second explicit confirmation": 'val supportsVscodeFileRead = device.hostAdapters?.any' in remote_control_ui and '"1.27.0", "1.28.0", "1.29.0", "1.30.0", "1.31.0", "1.32.0")' in remote_control_ui and "showFileReadTrustDialog" in remote_control_ui and "confirm_read_vscode_file" in remote_control_ui and 'onExecute("read-project-file", payload)' in remote_control_ui,
        "VS Code file-read request metadata passes the Android outbound-sensitive-data firewall": 'if (action == "read-project-file")' in device_bridge and "SecurityEngine.inspectOutboundText(\"$action $target\")" in device_bridge,
        "VS Code file reading has a separate controller-side capability": '"read-project-file" -> ai.ritav.agiagent.domain.HostCapabilityScope.FILE_CONTENT_READ' in device_bridge and 'FILE_CONTENT_READ("Read Project File Contents")' in connector_model_source,
        "VS Code file reading content is transient and bypasses durable task history": 'if (action == "read-project-file")' in viewmodel and "DeviceControlBridge.executeRemoteOsControl(device, action, cleanTarget)" in viewmodel and "showBanner(outcome.message)" in viewmodel and "commitWorkspace(" not in viewmodel.partition('if (action == "read-project-file") {')[2].partition("val identity = ensureControllerIdentity()")[0],
        "VS Code file-read host tests cover path, secret, binary, size and symlink rejection": all(name in desktop_adapters for name in ["vscode_file_reader_returns_one_small_safe_utf8_file", "vscode_file_reader_rejects_traversal_hidden_generated", "vscode_file_reader_rejects_binary_large_and_sensitive", "vscode_file_reader_rejects_symlinks", "vscode_file_reader_requires_exact_request_fields"]),
        "VS Code adapter v1.28.0 retains the existing file-content-write preview route": 'const ADAPTER_VERSION: &str = "1.28.0";' in desktop_adapters and '"/api/control/preview-project-file-edit" => Some("file-content-write")' in source and '"/api/control/preview-project-file-edit" => desktop_adapters::preview_vscode_file_edit(target)' in source,
        "VS Code edit preview request is exact-field and size bounded": "MAX_VSCODE_FILE_EDIT_REQUEST_BYTES: usize = 18 * 1024" in vscode_edit_preview and 'object.len() != 4' in vscode_edit_preview and 'key != "replacementContent"' in vscode_edit_preview,
        "VS Code edit preview is read-only and returns writePerformed false": '"writePerformed": false' in vscode_edit_preview and "read_vscode_file_bounded(&resolved" in vscode_edit_preview and "fs::write(" not in vscode_edit_preview and "File::create(" not in vscode_edit_preview,
        "VS Code edit preview validates both old and proposed file contents": "MAX_VSCODE_FILE_EDIT_CONTENT_BYTES: usize = 8 * 1024" in vscode_edit_preview and "contains_vscode_secret_marker(replacement)" in vscode_edit_preview and "contains_vscode_secret_marker(&before)" in vscode_edit_preview,
        "VS Code edit preview path checks retain workspace and symlink protection": "resolve_vscode_file_path(project, relative_path)" in vscode_edit_preview and "validate_project_path" in vscode_edit_preview,
        "VS Code edit preview tests prove no-write behavior and reject risky content": all(name in desktop_adapters for name in ["vscode_edit_preview_shows_full_before_and_after_and_never_writes", "vscode_edit_preview_rejects_oversized_binary_sensitive_and_unchanged_content", "vscode_edit_preview_rejects_path_traversal_hidden_files_and_symlinks"]),
        "VS Code edit preview parser rejects extra fields and wrong adapter IDs": "parse_vscode_file_edit_request" in vscode_edit_preview and "vscode_edit_preview_request_requires_exact_vscode_fields" in desktop_adapters,
        "VS Code edit preview is gated by controller and owner scopes and explicit user tap": 'val supportsVscodeFileEditPreview = device.hostAdapters?.any' in remote_control_ui and '"1.27.0", "1.28.0", "1.29.0", "1.30.0", "1.31.0", "1.32.0")' in remote_control_ui and 'FILE_CONTENT_WRITE("Edit Project Files")' in connector_model_source and '"preview-project-file-edit" -> ai.ritav.agiagent.domain.HostCapabilityScope.FILE_CONTENT_WRITE' in device_bridge and "preview_vscode_file_edit" in remote_control_ui,
        "VS Code edit preview is held only in transient UI state": "pendingRemoteFileEditPreview" in viewmodel and "PendingRemoteFileEditPreview" in viewmodel and "commitWorkspace(" not in viewmodel.partition("fun previewRemoteProjectFileEdit")[2].partition("fun dismissRemoteFileEditPreview")[0],
        "Android accepts only a matching v1.5 VS Code preview with writePerformed false": "preview.optBoolean(\"writePerformed\", true)" in viewmodel and "responsePath != relativePath" in viewmodel,
        "VS Code edit preview request passes the Android outbound-sensitive-data firewall": 'if (action == "read-project-file" || action == "preview-project-file-edit"' in device_bridge and 'SecurityEngine.inspectOutboundText("$action $target")' in device_bridge,
        "desktop host default does not grant file-content-write": 'assert!(!defaults.contains("file-content-write"));' in source and 'const SUPPORTED_HOST_CAPABILITIES: [&str; 8]' in source,
        "desktop HTTP request body remains bounded for the larger preview envelope": "const MAX_BODY_BYTES: usize = 24 * 1024;" in source,
        "VS Code preview payload avoids double JSON string escaping": 'JSONObject().put("target", JSONObject(target)).toString()' in device_bridge and 'request.path == "/api/control/preview-project-file-edit"' in source,
        "VS Code apply and rollback routes are independently owner-gated by file-content-write": all(f'"/api/control/{route}" => Some("file-content-write")' in source and f'"/api/control/{route}" => desktop_adapters::{fn}(target)' in source for route, fn in [("apply-project-file-edit", "apply_vscode_file_edit"), ("rollback-project-file-edit", "rollback_vscode_file_edit")]),
        "VS Code apply parser is exact-field, bounded and validates SHA-256 values": "parse_vscode_file_apply_request" in vscode_edit_preview and "MAX_VSCODE_FILE_WRITE_REQUEST_BYTES" in vscode_edit_preview and 'expected = ["adapterId", "projectPath", "relativePath", "baseSha256", "replacementSha256", "replacementContent", "operationId"]' in vscode_edit_preview and "is_vscode_sha256" in vscode_edit_preview,
        "VS Code apply rechecks source and replacement hashes and sensitive content": "The selected file changed after preview" in vscode_edit_preview and "Replacement content no longer matches" in vscode_edit_preview and "validate_vscode_edit_text(&replacement" in vscode_edit_preview and "current_sha != base_sha" in vscode_edit_preview,
        "VS Code apply creates a protected backup outside the project": "RITAV_FILE_BACKUP_DIR" in vscode_edit_preview and "canonical.starts_with(&canonical_project)" in vscode_edit_preview and "0o700" in vscode_edit_preview and "0o600" in vscode_edit_preview and "backupId" in vscode_edit_preview,
        "VS Code apply uses platform atomic replacement and post-write verification": "ReplaceFileW" in vscode_edit_preview and "fs::rename(source, target)" in vscode_edit_preview and "atomic_replace_vscode_file" in vscode_edit_preview and '"verified": true' in vscode_edit_preview,
        "VS Code rollback verifies backup integrity and refuses changed targets": "rollback_vscode_file_edit" in vscode_edit_preview and "requested_original_sha" in vscode_edit_preview and "Protected backup integrity check failed" in vscode_edit_preview and "Rollback would overwrite newer edits" in vscode_edit_preview and "fs::remove_file(&backup_path)" in vscode_edit_preview,
        "VS Code apply and rollback parsers reject extra fields and malformed identifiers": "vscode_file_apply_parser_requires_exact_fields_and_matching_sha_shapes" in desktop_adapters and "vscode_file_rollback_parser_requires_exact_fields_and_canonical_ids" in desktop_adapters,
        "VS Code atomic replace rejects stale source hashes without changing original content": "vscode_atomic_replace_checks_source_hash_and_preserves_original_on_conflict" in desktop_adapters and "current_sha256 != expected_current_sha256" in vscode_edit_preview,
        "VS Code preview operation ID is cryptographically random and returned with preview": "new_vscode_backup_id" in vscode_edit_preview and 'response["operationId"]' in vscode_edit_preview and "getrandom::getrandom" in desktop_adapters,
        "VS Code apply reuses preview operation ID as deterministic protected backup ID": "let backup_id = operation_id" in vscode_edit_preview and '"backupId": backup_id' in vscode_edit_preview,
        "VS Code preview, apply and rollback all use bounded file reads": "fn read_vscode_file_bounded" in vscode_edit_preview and "read_vscode_file_bounded(&resolved, MAX_VSCODE_FILE_READ_BYTES" in vscode_edit_preview and "read_vscode_file_bounded(" in vscode_edit_preview and "&backup_path," in vscode_edit_preview and "MAX_VSCODE_FILE_READ_BYTES" in vscode_edit_preview and "read_vscode_file_bounded(&manifest_path, BACKUP_MANIFEST_MAX_BYTES" in vscode_edit_preview,
        "VS Code apply recovery is available when the HTTP response is lost": "applyAttempted" in viewmodel and "pending.operationId" in viewmodel and "backupId == pending.operationId" in viewmodel and "Check / Roll Back" in remote_control_ui,
        "VS Code rollback retries are idempotent after the backup is consumed": "alreadyRestored" in vscode_edit_preview and "current_sha == requested_original_sha" in vscode_edit_preview and "originalSha256" in viewmodel,
        "VS Code host backup directories are isolated by OS-specific owner boundary": "permissions().mode()" in vscode_edit_preview and "canonical_local_app_data" in vscode_edit_preview and "RITAV_FILE_BACKUP_DIR" in vscode_edit_preview,
        "VS Code POSIX backup/project directory sync precedes and follows file replacement": "sync_vscode_directory(&backup_directory, \"backup\")" in vscode_edit_preview and 'sync_vscode_directory(parent, "project")' in vscode_edit_preview and "let _temporary_cleanup = VscodeTemporaryFileCleanup" in vscode_edit_preview,
        "VS Code backup retention expires old records and enforces hard record and byte quotas": "MAX_VSCODE_BACKUP_RECORDS: usize = 20" in vscode_edit_preview and "MAX_VSCODE_BACKUP_STORE_BYTES: u64 = 512 * 1024" in vscode_edit_preview and "MAX_VSCODE_BACKUP_AGE_MS: u64 = 30 * 24 * 60 * 60 * 1_000" in vscode_edit_preview and "cleanup_expired_vscode_backups" in vscode_edit_preview,
        "VS Code backup retention fails closed and never evicts live backups": "Protected backup storage is full" in vscode_edit_preview and "orphaned pre-apply backup" in vscode_edit_preview and "MAX_VSCODE_BACKUP_SCAN_ENTRIES: usize = 128" in vscode_edit_preview,
        "VS Code backup retention tests cover orphan, expiry and quota behavior": "vscode_backup_retention_removes_orphans_and_expired_records_but_keeps_live_backups" in desktop_adapters and "vscode_backup_retention_fails_closed_at_record_limit_without_evicting_live_backups" in desktop_adapters,
"VS Code backup listing has its own owner-gated host route": '"/api/control/list-project-file-backups" => Some("file-content-write")' in source and '"/api/control/list-project-file-backups" => desktop_adapters::list_vscode_file_backups(target)' in source,
        "VS Code backup listing request is exact-field, bounded and project-root scoped": "MAX_VSCODE_BACKUP_LIST_REQUEST_BYTES: usize = 4 * 1024" in vscode_edit_preview and 'object.len() != 2 || object.keys().any(|key| key != "adapterId" && key != "projectPath")' in vscode_edit_preview and "validate_project_path(\"vscode\", requested_project, &roots)" in vscode_edit_preview,
        "VS Code backup listing returns metadata only and verifies backup integrity": "pub fn list_vscode_file_backups" in vscode_edit_preview and '"backupId": backup_id' in vscode_edit_preview and '"baseSha256": base_sha' in vscode_edit_preview and '"replacementSha256": replacement_sha' in vscode_edit_preview and "Sha256::digest(&backup_bytes)" in vscode_edit_preview and '"items": items' in vscode_edit_preview,
        "VS Code backup listing echoes the request and separately returns its canonical project path": '"requestedProjectPath": requested_project' in vscode_edit_preview and '"projectPath": project.to_string_lossy()' in vscode_edit_preview,
        "VS Code backup-list parser has malformed input unit coverage": "vscode_backup_list_request_rejects_extra_fields_wrong_adapters_and_oversized_payloads" in desktop_adapters,
        "VS Code backup listing reports restore eligibility from the live file hash": "current_status == \"ready\"" in vscode_edit_preview and '"canRollback": current_status == "ready"' in vscode_edit_preview and '"missing-or-unreadable"' in vscode_edit_preview,
        "Android backup listing is controller and host permission gated and firewall checked": '"list-project-file-backups" -> ai.ritav.agiagent.domain.HostCapabilityScope.FILE_CONTENT_WRITE' in device_bridge and 'action == "list-project-file-backups"' in device_bridge and 'SecurityEngine.inspectOutboundText("$action $target")' in device_bridge,
        "Android backup records are process-only and can be rediscovered after restart": "remoteFileBackups" in viewmodel and "fun loadRemoteProjectFileBackups" in viewmodel and "commitWorkspace(" not in viewmodel.partition("fun loadRemoteProjectFileBackups")[2].partition("fun requestRemoteFileBackupRestore")[0],
        "Android validates echoed request path, canonical host path, count, IDs, hashes and status": 'require(response.optString("requestedProjectPath") == cleanProjectPath)' in viewmodel and 'val canonicalProjectPath = response.optString("projectPath")' in viewmodel and 'require(itemProjectPath == canonicalProjectPath)' in viewmodel and 'response.optInt("count", -1) == items!!.length()' in viewmodel and 'id.matches(Regex("^[a-f0-9]{64}$"))' in viewmodel and 'canRollback == (status == "ready")' in viewmodel,
        "Android Recovery Manager exposes metadata-only list and disables unsafe restores": "find_vscode_file_backups" in remote_control_ui and "restore_remote_file_backup_" in remote_control_ui and '"changed" -> "Restore blocked' in remote_control_ui and 'supportsVscodeBackupRecovery' in remote_control_ui,
        "Host-wide VS Code backup inventory has a distinct owner-gated host route": '"/api/control/list-approved-project-file-backups" => Some("file-content-write")' in source and '"/api/control/list-approved-project-file-backups" => desktop_adapters::list_vscode_file_backups_for_approved_roots(target)' in source,
        "Host-wide VS Code backup inventory accepts exactly the adapter selector and is bounded": "parse_vscode_backup_inventory_request" in desktop_adapters and 'object.len() != 1 || object.keys().any(|key| key != "adapterId")' in desktop_adapters and "MAX_VSCODE_BACKUP_LIST_REQUEST_BYTES" in desktop_adapters,
        "Host-wide backup inventory confines current projects to canonical approved roots": "canonical_approved_vscode_project" in desktop_adapters and "fs::canonicalize(&configured)" in desktop_adapters and "canonical.starts_with(root)" in desktop_adapters and "backup_directory.starts_with(root)" in desktop_adapters,
        "Host-wide backup inventory is limited to 20 metadata records and verifies stored backup hashes": "MAX_VSCODE_BACKUP_SCAN_ENTRIES" in desktop_adapters and "MAX_VSCODE_BACKUP_RECORDS" in desktop_adapters and '"scope": "approved-roots"' in desktop_adapters and "Sha256::digest(&backup_bytes)" in desktop_adapters and '"projectPath": project.to_string_lossy()' in desktop_adapters,
        "Android host-wide backup inventory has its own permission, endpoint and firewall mapping": '"list-approved-project-file-backups" -> ai.ritav.agiagent.domain.HostCapabilityScope.FILE_CONTENT_WRITE' in device_bridge and 'action == "list-approved-project-file-backups"' in device_bridge and '"list-approved-project-file-backups" -> "$cleanBase/api/control/list-approved-project-file-backups"' in device_bridge,
        "Android host-wide backup inventory validates path, scope and record integrity before transient display": "fun loadRemoteApprovedProjectFileBackups" in viewmodel and 'response.optString("scope") == "approved-roots"' in viewmodel and "platformPathValid" in viewmodel and "remoteFileBackups = parsed" in viewmodel,
        "Host-wide backup inventory supports host adapters through v1.32.0 with a dedicated UI action": "supportsVscodeHostWideBackupInventory" in remote_control_ui and '"1.27.0", "1.28.0", "1.29.0", "1.30.0", "1.31.0", "1.32.0")' in remote_control_ui and '"find_all_approved_vscode_backups"' in remote_control_ui and '"Scan All Approved Projects"' in remote_control_ui,
        "Host-wide backup restore returns to the same inventory scope": "reloadApprovedRootInventory" in viewmodel and "loadRemoteApprovedProjectFileBackups(record.deviceId)" in viewmodel,
        "VS Code selected-backup request parser has exact-field and traversal unit coverage": "vscode_backup_action_parser_requires_exact_fields_and_safe_relative_paths" in desktop_adapters,
        "VS Code selected-backup action parser is exact-field and size bounded": "parse_vscode_backup_action_request" in vscode_backup_actions and "MAX_VSCODE_BACKUP_ACTION_REQUEST_BYTES" in vscode_backup_actions and 'expected = ["adapterId", "projectPath", "relativePath", "backupId", "originalSha256", "appliedSha256"]' in vscode_backup_actions,
        "VS Code selected-backup actions revalidate owner-approved project, manifest and retention": "load_verified_vscode_backup" in vscode_backup_actions and 'validate_project_path("vscode", &requested_project, &roots)' in vscode_backup_actions and "backupVersion" in vscode_backup_actions and "MAX_VSCODE_BACKUP_AGE_MS" in vscode_backup_actions,
        "VS Code backup export verifies original bytes and applies content safety checks": "export_vscode_file_backup" in vscode_backup_actions and "Sha256::digest(&backup_bytes)" in vscode_backup_actions and 'validate_vscode_text_safety(&content, "Protected backup export")' in vscode_backup_actions and '"appliedSha256": verified.applied_sha256' in vscode_backup_actions,
        "VS Code backup delete removes only the selected verified manifest and data file": "delete_vscode_file_backup" in vscode_backup_actions and "remove_file(&verified.manifest_path)" in vscode_backup_actions and "remove_file(&verified.backup_path)" in vscode_backup_actions and '"deleted": true' in vscode_backup_actions,
        "Selected backup export and delete routes are separately owner-gated": all(f'"/api/control/{route}" => Some("file-content-write")' in source and f'"/api/control/{route}" => desktop_adapters::{handler}(target)' in source for route, handler in [("export-project-file-backup", "export_vscode_file_backup"), ("delete-project-file-backup", "delete_vscode_file_backup")]),
        "Android selected backup actions enforce controller and host grants plus the outbound firewall": '"export-project-file-backup", "delete-project-file-backup" -> ai.ritav.agiagent.domain.HostCapabilityScope.FILE_CONTENT_WRITE' in device_bridge and all(f'action == "{action}"' in device_bridge for action in ["export-project-file-backup", "delete-project-file-backup"]) and "SecurityEngine.inspectOutboundText(\"$action $target\")" in device_bridge,
        "Android selected backup action routes use the two dedicated host endpoints": all(f'"{action}" -> "$cleanBase/api/control/{route}"' in device_bridge for action, route in [("export-project-file-backup", "export-project-file-backup"), ("delete-project-file-backup", "delete-project-file-backup")]),
        "Android export independently validates response binding, UTF-8 size and original SHA-256": "fun confirmRemoteFileBackupExport" in viewmodel and 'response.optString("backupExportVersion") == "1.0.0"' in viewmodel and 'response.optString("appliedSha256") == record.appliedSha256' in viewmodel and 'contentBytes.size <= 16 * 1024' in viewmodel and 'digest == record.originalSha256' in viewmodel,
        "Android backup export content remains transient until the user chooses a destination": "readyRemoteFileBackupExport" in viewmodel and "fun finishRemoteFileBackupExport" in viewmodel and "rememberLauncherForActivityResult" in remote_control_ui and "ActivityResultContracts.CreateDocument" in remote_control_ui and "contentResolver.openOutputStream" in remote_control_ui,
        "Android backup deletion verifies host response before clearing transient inventory": "fun confirmRemoteFileBackupDelete" in viewmodel and 'deletion.optString("backupId") == record.backupId' in viewmodel and 'deletion.optBoolean("deleted", false)' in viewmodel and "remoteFileBackups = it.remoteFileBackups.filterNot" in viewmodel,
        "Backup export and delete require separate explicit confirmation dialogs": "confirm_remote_file_backup_export" in remote_control_ui and "confirm_remote_file_backup_delete" in remote_control_ui and "Permanently delete this backup?" in remote_control_ui and "Export this original backup?" in remote_control_ui,
        "Backup export and delete actions are connected to the visible integrations screen": all(value in approvals_screen for value in ["pendingRemoteFileBackupDelete = uiState.pendingRemoteFileBackupDelete", "onConfirmBackupDelete = { viewModel.confirmRemoteFileBackupDelete() }", "pendingRemoteFileBackupExport = uiState.pendingRemoteFileBackupExport", "onConfirmBackupExport = { viewModel.confirmRemoteFileBackupExport() }", "onBackupExportSaved = { viewModel.finishRemoteFileBackupExport(it) }"]),
        "Android backup restore requires a second confirmation and reuses guarded rollback": "fun requestRemoteFileBackupRestore" in viewmodel and "fun confirmRemoteFileBackupRestore" in viewmodel and "pendingRemoteFileBackupRestore" in remote_control_ui and "confirm_remote_file_backup_restore" in remote_control_ui and 'put("originalSha256", record.originalSha256)' in viewmodel,
        "VS Code backup list and restore payloads use nested JSON and bounded host route": 'action == "list-project-file-backups"' in device_bridge and 'request.path == "/api/control/list-project-file-backups"' in source and '"/api/control/list-project-file-backups" => "$cleanBase/api/control/list-project-file-backups"' in device_bridge,
        "Android file apply and rollback remain transient and explicit": "fun applyRemoteProjectFileEdit()" in viewmodel and "fun rollbackRemoteProjectFileEdit()" in viewmodel and "2 * 60 * 1000L" in viewmodel and "pendingRemoteFileEditPreview" in viewmodel and "apply_vscode_edit" in remote_control_ui and "rollback_vscode_edit" in remote_control_ui,
        "VS Code structured patch parser is bounded, exact-field and context checked": "parse_vscode_structured_patch_request" in vscode_structured_patch and "MAX_VSCODE_STRUCTURED_PATCH_BYTES" in vscode_structured_patch and "expectedLines" in vscode_structured_patch and "Patch context mismatch" in vscode_structured_patch,
        "VS Code structured patch applies bottom-up and rejects overlapping operations": "parsed.into_iter().rev()" in vscode_structured_patch and "Patch operations must be ordered and must not overlap" in vscode_structured_patch and "MAX_VSCODE_PATCH_OPERATIONS" in vscode_structured_patch,
        "VS Code structured patch unit tests cover stale context, overlap and newline preservation": "vscode_structured_patch_requires_exact_context_and_preserves_newlines" in desktop_adapters and "vscode_structured_patch_rejects_overlaps_extra_fields_and_traversal_shape" in desktop_adapters,
        "Structured patch endpoint is separately owner-gated and wired through Android transport": '"/api/control/preview-project-file-patch" => Some("file-content-write")' in source and '"/api/control/preview-project-file-patch" => desktop_adapters::preview_vscode_structured_file_patch(target)' in source and '"preview-project-file-patch" -> "$cleanBase/api/control/preview-project-file-patch"' in device_bridge,
        "Android structured patch action requires both controller and host file-write grants plus firewall inspection": '"preview-project-file-edit", "preview-project-file-patch", "apply-project-file-edit", "rollback-project-file-edit",' in device_bridge and 'action == "preview-project-file-patch"' in device_bridge and 'SecurityEngine.inspectOutboundText("$action $target")' in device_bridge,
        "Android verifies structured patch mode, result hash and routes it to confirmed apply": "fun previewRemoteProjectFilePatch" in viewmodel and 'preview.optString("editMode") != "structured-line-patch"' in viewmodel and "MessageDigest.getInstance(\"SHA-256\")" in viewmodel and "viewModel.previewRemoteProjectFilePatch(id, target)" in approvals_screen,
        "Structured patch UI requires approved project, file, bounded JSON and write grant": "vscode_structured_patch_json" in remote_control_ui and "preview_vscode_structured_patch" in remote_control_ui and "canUse(HostCapabilityScope.FILE_CONTENT_WRITE)" in remote_control_ui,
        "Android enables both VS Code full-file and structured-patch Apply on adapter v1.6.0 or newer": "private fun isAdapterVersionAtLeast(" in viewmodel and "isAdapterVersionAtLeast(it.version, 1, 6)" in viewmodel and "isAdapterVersionAtLeast(adapter.version, 1, 6)" in viewmodel and "applySupported" in viewmodel,
        "VS Code preview, apply, rollback and backup-list requests pass the Android outbound-sensitive-data firewall": '"apply-project-file-edit" -> ai.ritav.agiagent.domain.HostCapabilityScope.FILE_CONTENT_WRITE' in device_bridge and '"rollback-project-file-edit" -> ai.ritav.agiagent.domain.HostCapabilityScope.FILE_CONTENT_WRITE' in device_bridge and '"list-project-file-backups" -> ai.ritav.agiagent.domain.HostCapabilityScope.FILE_CONTENT_WRITE' in device_bridge and 'SecurityEngine.inspectOutboundText("$action $target")' in device_bridge,
        "OAuth authorization requests require HTTPS and S256 PKCE": all(value in oauth_pkce for value in ['endpoint.scheme == "https"', '"code_challenge_method", "S256"', "MessageDigest.getInstance(\"SHA-256\")", "codeChallengeS256"]),
        "OAuth callbacks verify exact redirect and constant-time state": "matchesRedirect(expected, actual)" in oauth_pkce and "MessageDigest.isEqual" in oauth_pkce and "expectedState" in oauth_pkce,
        "Slack and GitLab PKCE sessions expire after ten minutes and stale callbacks are discarded": "10 * 60 * 1000L" in oauth_pkce and "pending.isExpired()" in integrations_ui and "Slack sign-in expired." in integrations_ui and "GitLab sign-in expired." in integrations_ui,
        "OAuth callbacks reject duplicate or ambiguous response parameters": "states.size != 1" in oauth_pkce and "codes.size + errors.size != 1" in oauth_pkce,
        "Slack and GitLab OAuth callback sessions are consumed before suspending token exchange": all(marker in integrations_ui for marker in ["val reconnectConnectorId = slackPendingConnectorId", "slackPendingAuthorization = null", "pending.codeVerifier", "reconnectConnectorId", "val reconnectConnectorId = gitLabPendingConnectorId", "gitLabPendingAuthorization = null"]),
        "OAuth PKCE verifier and callback code are redacted from string output": "codeVerifier=<redacted>" in oauth_pkce and "authorizationCode=<redacted>" in oauth_pkce,
        "OAuth connector workspace metadata contains no raw token fields": "usesOAuthTokens" in saved_connector_model and "oauthClientId" in saved_connector_model and "oauthGrantedScopes" in saved_connector_model and "oauthHasRefreshToken" in saved_connector_model and "val accessToken:" not in saved_connector_model and "val refreshToken:" not in saved_connector_model,
        "OAuth-managed GitHub API requests resolve a fresh token through the Keystore-backed resolver": "GitHubOAuthAccessTokenResolver.resolveAccessToken(connector, secretVault)" in connector_engine and "OAuthTokenVault.readAccessToken(vault, connector.id)" in github_oauth_resolver,
        "GitHub OAuth refresh is expiry-aware, request-scoped and serialized per connector": "lock.lock()" in github_oauth_resolver and "lock.unlock()" in github_oauth_resolver and "shouldRefreshAccessToken" in github_oauth_resolver and "GitHubDeviceOAuth.refreshAccessToken" in github_oauth_resolver,
        "All OAuth providers refresh or require reauthorization when access-token expiry metadata is missing": all("if (expiresAtEpochMs == null) return true" in resolver for resolver in [github_oauth_resolver, slack_resolver, gitlab_resolver, microsoft_graph_resolver]) and "unknownAccessTokenExpiryRequiresRefreshBeforeUse" in slack_oauth_test and "shouldRefreshAccessToken(null, now))" in github_oauth_test and "shouldRefreshAccessToken(null, now))" in gitlab_oauth_test,
        "OAuth invalid-grant failures are classified for reauthorization without exposing provider response bodies": "OAuthReauthorizationRequiredException" in oauth_token and "OAUTH_REAUTHORIZATION_ERROR_CODES" in oauth_token and "invalid_grant" in oauth_token and "response details were not exposed" in oauth_token,
        "OAuth reauthorization replaces an existing Keystore grant without retaining a stale refresh token": "replaceGrant: Boolean = false" in oauth_token and "tokens.refreshToken ?: if (replaceGrant) null else previousRefresh" in oauth_token and "else if (replaceGrant && nextRefresh == null) vault.wipeSecret(refreshKey)" in oauth_token and "else if (replaceGrant) vault.wipeSecret(refreshExpiresKey)" in oauth_token and "replaceGrant = existing != null" in viewmodel,
        "OAuth reauthorization snapshots an existing grant before replacing Keystore credentials": "OAuthTokenVault.snapshot(vault, connector.id)" in viewmodel and "class OAuthTokenVaultSnapshot" in oauth_token and "accessExpiryValue" in oauth_token and "refreshExpiryValue" in oauth_token,
        "Rejected OAuth reauthorization restores and verifies all previous Keystore values": "OAuthTokenVault.restoreSnapshot(vault, connectorId, existingVaultSnapshot)" in viewmodel and "restoreSecretStrict(vault, key, value)" in oauth_token and "One or more previous OAuth Keystore values could not be restored" in oauth_token,
        "OAuth reauthorization restores the prior grant after either Keystore failure or rejected workspace update": "val metadataResult = OAuthTokenVault.store(" in viewmodel and "OAuthTokenVault.restoreSnapshot(vault, connectorId, existingVaultSnapshot)" in viewmodel and "if (!persisted || commitFailure != null)" in viewmodel,
        "OAuth grant snapshot APIs remain module-internal and diagnostics redact their values": "internal fun snapshot(vault: KeystoreSecretVault" in oauth_token and "internal fun restoreSnapshot(" in oauth_token and "OAuthTokenVaultSnapshot(credentials=<redacted>, expiry=<redacted>)" in oauth_token,
        "OAuth reauthorization transaction remains at ViewModel class scope": "\\n    private fun saveOAuthConnectorGrant(" in viewmodel and "\\n    suspend fun connectGitHubDeviceAuthorization(" in viewmodel and "private fun saveOAuthConnectorGrant(" in viewmodel,
        "OAuth reauthorization refuses to switch the registered public-client application in place": "existing.oauthClientId != clientId.trim()" in viewmodel and "it.oauthClientId == existing?.oauthClientId" in viewmodel,
        "OAuth account identity uses only fixed HTTPS provider endpoints with bounded no-redirect HTTP": all(value in oauth_account_identity for value in ["https://api.github.com/user", "https://slack.com/api/auth.test", "https://gitlab.com/api/v4/user", "https://graph.microsoft.com/v1.0/me?%24select=id", "MAX_RESPONSE_BYTES", "followRedirects(false)", "followSslRedirects(false)"]),
        "OAuth account identity parses stable provider IDs and Slack workspace binding": all(value in oauth_account_identity for value in ['BuiltInConnectorPreset.GITHUB ->', 'BuiltInConnectorPreset.SLACK_WEB_API ->', 'BuiltInConnectorPreset.GITLAB ->', 'BuiltInConnectorPreset.MICROSOFT_GRAPH ->', 'requiredIdentifier("user_id")', 'field("team_id") ?: field("enterprise_id")']),
        "GitLab public-client OAuth requires read_user before requesting current-user identity": 'GitLabOAuthScope.READ_USER !in scopes' in gitlab_oauth and "requiresReadUserScopeForAccountIdentityVerification" in gitlab_oauth_test,
        "OAuth account-binding fingerprints are deleted with local connector credentials": "vault.wipeSecret(accountFingerprintKey(connectorId))" in oauth_token and "accountFingerprintKey(connectorId) to snapshot.accountFingerprint" in oauth_token,
        "OAuth account identity fingerprints are versioned SHA-256 and redact raw IDs": "MessageDigest.getInstance(\"SHA-256\")" in oauth_account_identity and '"v1:$hex"' in oauth_account_identity and "account=<redacted>" in oauth_account_identity and "workspace=<redacted>" in oauth_account_identity,
        "OAuth account fingerprints remain in Android Keystore and never enter workspace connector metadata": "accountFingerprintKey(connectorId)" in oauth_token and "internal fun readAccountFingerprint" in oauth_token and "internal fun storeAccountFingerprint" in oauth_token and "oauthAccountFingerprint" not in saved_connector_model and "accountFingerprint" not in saved_connector_model,
        "OAuth reauthorization snapshot and rollback include the prior account fingerprint": "internal val accountFingerprint: String?" in oauth_token and "accountFingerprint = vault.readSecret(accountFingerprintKey(connectorId))" in oauth_token and "accountFingerprintKey(connectorId) to snapshot.accountFingerprint" in oauth_token and "oauthGrantSnapshotRedactsStoredCredentials" in github_oauth_test,
        "New OAuth grant and in-place reauthorization verify the provider account before Keystore replacement": "OAuthAccountIdentityClient.resolve(preset, tokens.accessToken)" in viewmodel and "previousAccountFingerprint != newAccountFingerprint" in viewmodel and viewmodel.index("OAuthAccountIdentityClient.resolve(preset, tokens.accessToken)") < viewmodel.index("val metadataResult = OAuthTokenVault.store("),
        "Legacy OAuth connector is pinned from its current Keystore account before first reauthorization": all(marker in viewmodel for marker in ["GitHubOAuthAccessTokenResolver.resolveAccessToken(existing, vault)", "SlackOAuthAccessTokenResolver.resolveAccessToken(existing, vault)", "GitLabOAuthAccessTokenResolver.resolveAccessToken(existing, vault)", "MicrosoftGraphOAuthAccessTokenResolver.resolveAccessToken(existing, vault)"]) and "The existing account could not be verified with its saved grant" in viewmodel,
        "OAuth account mismatch preserves old connector and directs owner to a separate connector": "The authorized account does not match the account already bound to this connector" in viewmodel and "Existing credentials were kept. Connect the other account as a separate connector." in viewmodel,
        "OAuth identity response parsing tests cover all providers, workspace binding, failures and redaction": all(marker in oauth_account_identity_test for marker in ["parsesStableAccountIdentifiersForAllFourProviders", "fingerprintsAreStableAndProviderOrSlackWorkspaceBound", "identityDiagnosticsDoNotExposeRawProviderOrWorkspaceIds", "rejectsIncompleteOrUntrustedProviderIdentityResponses", "identityLookupUsesOnlyFixedHttpsProviderEndpoints"]),
        "OAuth grant rollback snapshot diagnostics redact access refresh and expiry values": 'OAuthTokenVaultSnapshot(credentials=<redacted>, expiry=<redacted>)' in oauth_token and "oauthGrantSnapshotRedactsStoredCredentials" in github_oauth_test,
        "All mobile OAuth providers preserve typed reauthorization failures while keeping transient refresh errors retryable": all(marker in github_oauth_resolver for marker in ["OAuthReauthorizationRequiredException", "temporarily"]) and all(marker in slack_resolver for marker in ["OAuthReauthorizationRequiredException", "temporarily"]) and all(marker in gitlab_resolver for marker in ["OAuthReauthorizationRequiredException", "temporarily"]) and all(marker in microsoft_graph_resolver for marker in ["OAuthReauthorizationRequiredException", "temporarily"]),
        "All four OAuth resolvers account for mutex wait time and require a known future access-token expiry for fallback": all("epochMillisAfterLockWait" in resolver and "isAccessTokenStillUsable" in resolver for resolver in [github_oauth_resolver, slack_resolver, gitlab_resolver, microsoft_graph_resolver]) and "epochMillisAfterLockWait" in oauth_token and "isAccessTokenStillUsable" in oauth_token,
        "OAuth resolver timing overflow and safe fallback are covered by unit tests": all(marker in github_oauth_test for marker in ["queuedResolverUsesElapsedLockWaitAndSaturatesEpochOverflow", "accessTokenFallbackRequiresKnownFutureExpiry", "Long.MAX_VALUE"]) and "unknownAccessTokenExpiryRequiresRefreshBeforeUse" in slack_oauth_test and "usesAOneMinuteEarlyRefreshWindowAndRejectsExpiredAccessTokens" in gitlab_oauth_test,
        "OAuth connector dispatch exposes a non-secret reauthorization-required result and persists its status": "reauthorizationRequired" in connector_engine and "tokenFailure is OAuthReauthorizationRequiredException" in connector_engine and '"REAUTHORIZE REQUIRED"' in viewmodel,
        "GitHub Slack and GitLab reauthorization update the selected connector in place": all(marker in viewmodel for marker in ["reconnectConnectorId", "Reauthorized the existing", "no duplicate was created"]) and all(marker in integrations_ui for marker in ["reauthorize_github_oauth", "reauthorize_slack_oauth", "reauthorize_gitlab_oauth"]) and "reconnectConnectorId" in blueprint_graph,
        "OAuth reauthorization target IDs and PKCE verifier state remain transient in the integrations UI": all(marker in integrations_ui for marker in ["githubPendingConnectorId", "slackPendingConnectorId", "gitLabPendingConnectorId", "codeVerifier", "remember { mutableStateOf<String?>(null) }"]),
        "OAuth expiry metadata is verified in Keystore and removed on local revoke": "storeAndVerify(vault, expiresKey" in oauth_token and "storeAndVerify(vault, refreshExpiresKey" in oauth_token and "vault.wipeSecret(expiresKey(connectorId))" in oauth_token and "vault.wipeSecret(refreshExpiresKey(connectorId))" in oauth_token,
        "Microsoft Graph Device Code flow uses fixed public-client endpoints and no embedded secret": all(value in microsoft_graph_oauth for value in ["https://login.microsoftonline.com/common/oauth2/v2.0/devicecode", "https://login.microsoftonline.com/common/oauth2/v2.0/token", "https://microsoft.com/devicelogin", "offline_access", "client_id"]) and "client_secret" not in microsoft_graph_oauth,
        "Microsoft Graph device authorization validates the fixed verification URL, bounded lifetime and polling interval": all(value in microsoft_graph_oauth for value in ["verificationUri == VERIFICATION_URI", "MAX_DEVICE_LIFETIME_SECONDS", "interval in 1..60", "MAX_RESPONSE_BYTES"]),
        "Microsoft Graph device tokens require delegated User.Read plus offline refresh access": all(value in microsoft_graph_oauth for value in ['USER_READ_SCOPE = "User.Read"', 'OFFLINE_ACCESS_SCOPE = "offline_access"', "hasUserReadScope(tokens.grantedScopes)", "tokens.refreshToken.isNullOrBlank()"]),
        "Microsoft Graph OAuth dispatch uses its dedicated Keystore-backed demand refresh resolver": "MicrosoftGraphOAuthAccessTokenResolver.resolveAccessToken(connector, secretVault)" in connector_engine and all(value in microsoft_graph_resolver for value in ["BuiltInConnectorPreset.MICROSOFT_GRAPH", "OAuthTokenVault.readAccessToken", "OAuthTokenVault.readRefreshToken", "OAuthTokenVault.store", "lock.lock()", "lock.unlock()", "temporarily"]),
        "Microsoft Graph device-code UI requires owner approval and blocks LOCAL-ONLY projects": all(value in integrations_ui for value in ["onRequestMicrosoftGraphDeviceAuthorization", "onConnectMicrosoftGraphDeviceAuthorization", "microsoft_graph_device_finish", "I've Approved on Microsoft", "!isLocalOnly"]) and "project.isLocalOnly" in viewmodel,
        "Microsoft Graph OAuth reauthorization updates the existing connector in place": all(value in viewmodel for value in ["BuiltInConnectorPreset.MICROSOFT_GRAPH", "reconnectConnectorId", "replaceGrant = existing != null"]) and "reauthorize_microsoft_graph_oauth" in integrations_ui and "onConnectMicrosoftGraphDeviceAuthorization" in blueprint_graph,
        "Microsoft Graph Device Code tests cover consent states, bounded response data, scope and redaction": all(value in microsoft_graph_test for value in ["deviceCodeFormRequestsOnlyUserReadAndOfflineAccessWithoutSecret", "rejectsUntrustedVerificationUrlsAndInvalidPollingMetadata", "authorization_declined", "bad_verification_code", "offline_access", "shouldRefreshAccessToken", "access-secret-value"]),
        "Microsoft Graph profile shortcut constructs only a fixed signed-in-user GET /me path with a bounded field selection": all(value in microsoft_graph_readonly for value in ["MY_PROFILE", '"/me?\\$select=$PROFILE_FIELDS"', "PROFILE_FIELDS", "buildPath(action"]) and "users/" not in microsoft_graph_readonly and "PATCH" not in microsoft_graph_readonly,
        "Microsoft Graph profile shortcut requires enabled official OAuth bearer connector and delegated User.Read": all(value in microsoft_graph_readonly for value in ["connector.enabled", "connector.usesOAuthTokens", "BuiltInConnectorPreset.MICROSOFT_GRAPH", "ConnectorAuthType.BEARER_TOKEN", "isOfficialApiBaseUrl(connector.baseUrl)", "hasUserReadScope(connector.oauthGrantedScopes)"]),
        "Microsoft Graph profile shortcut is owner-applied, blocks LOCAL-ONLY projects and locks GET console controls without workflow-node export": all(value in integrations_ui for value in ["apply_microsoft_graph_profile_btn", "microsoftGraphProfileApplied = true", 'consoleMethod = "GET"', "!isLocalOnly && microsoftGraphCanReadProfile", "microsoftGraphProfileLocked", "enabled = !microsoftGraphProfileLocked", "GET /me"]),
        "Microsoft Graph profile shortcut tests verify origin, fixed path, scope, connector state and no alternate actions": all(value in microsoft_graph_readonly_test for value in ["acceptsOnlyTheOfficialMicrosoftGraphV1BaseUrl", "buildsOnlyTheSignedInUsersFixedProfileGetPath", "requiresAnEnabledOfficialBearerOauthConnectorAndUserReadGrant", "v1.0.evil", "MY_PROFILE"]),
        "GitHub remote revoke opens only the official client-specific authorization settings page": "https://github.com/settings/connections/applications" in github_oauth_revocation and 'Regex("^[A-Za-z0-9._-]+$")' in github_oauth_revocation and "GitHubOAuthRevocation.authorizationSettingsUrl(conn.oauthClientId)" in integrations_ui,
        "GitHub remote revoke requires explicit owner confirmation before local credential wipe": "onConfirmGitHubRemoteRevocation(connector.id)" in integrations_ui and "remoteRevocationConfirmed" in viewmodel and "User confirmed GitHub OAuth authorization was revoked in GitHub settings" in viewmodel,
        "Slack workspace uninstall opens only the fixed official Manage Apps page": "https://slack.com/apps/manage" in slack_workspace_uninstall and "SlackWorkspaceUninstall.manageAppsUrl()" in integrations_ui and "opensTheFixedOfficialManageAppsPage" in slack_workspace_uninstall_test,
        "Slack workspace uninstall requires explicit owner confirmation before local credential wipe": "onConfirmSlackWorkspaceUninstall(connector.id)" in integrations_ui and "slackWorkspaceUninstallConfirmed" in viewmodel and "User confirmed the Ritav app was removed from the Slack workspace" in viewmodel and "slackWorkspaceUninstallConfirmed" in blueprint_graph,
        "Slack uninstall confirmation rejects other providers and multiple confirmations": "existing.preset != BuiltInConnectorPreset.SLACK_WEB_API" in viewmodel and "revocationConfirmationCount" in viewmodel and "slackWorkspaceUninstallConfirmed" in viewmodel,
        "GitLab remote revoke opens only the fixed official Authorized applications page": "https://gitlab.com/-/profile/applications" in gitlab_oauth_revocation and "GitLabOAuthRevocation.authorizationSettingsUrl()" in integrations_ui and "opensTheFixedOfficialAuthorizedApplicationsPage" in gitlab_oauth_revocation_test,
        "GitLab remote revoke requires explicit owner confirmation before local credential wipe": "onConfirmGitLabRemoteRevocation(connector.id)" in integrations_ui and "gitLabRemoteRevocationConfirmed" in viewmodel and "User confirmed GitLab OAuth authorization was revoked in GitLab Authorized applications" in viewmodel and "gitLabRemoteRevocationConfirmed" in blueprint_graph,
        "GitLab revocation confirmation rejects other providers and multiple confirmations": "existing.preset != BuiltInConnectorPreset.GITLAB" in viewmodel and "revocationConfirmationCount > 1" in viewmodel,
        "Ordinary local deletion clearly does not claim to revoke provider authorization": "this action does not revoke provider authorization" in viewmodel,
        "Slack OAuth uses fixed public-client endpoints and PKCE without a client secret": "https://slack.com/oauth/v2/authorize" in slack_oauth and "https://slack.com/api/oauth.v2.access" in slack_oauth and 'scopeParameterName = "user_scope"' in slack_oauth and "code_verifier" in oauth_token,
        "Slack OAuth callback is project-scoped and state-validated before token exchange": "SlackOAuthCallbackBus.callbackUris.collect" in integrations_ui and "OAuthPkce.validateCallback" in integrations_ui and "connectSlackOAuth" in viewmodel and 'android:path="/oauth/slack"' in manifest,
        "Slack OAuth access tokens refresh with a per-connector lock before Web API dispatch": "lock.lock()" in slack_resolver and "lock.unlock()" in slack_resolver and "SlackOAuthClient.refreshAccessToken" in slack_resolver and "SlackOAuthAccessTokenResolver.resolveAccessToken(connector, secretVault)" in connector_engine,
        "Slack access-token revocation uses the pinned API path and requires ok plus revoked": 'url = "/auth.revoke"' in viewmodel and "SlackOAuthClient.parseAccessTokenRevocationResponse(response.responseBody)" in viewmodel and 'response["ok"]' in slack_oauth and 'response["revoked"]' in slack_oauth,
        "Slack revoke UI warns that the workspace installation remains installed": "Revoke Slack access token" in integrations_ui and "workspace app installation remains" in integrations_ui and "Slack may still allow the installation to generate new tokens" in integrations_ui,
        "Slack local rotating credentials are wiped only after confirmed provider revocation": "deleteIntegrationConnector(connectorId, slackAccessTokenRevoked = true)" in viewmodel and "slackAccessTokenRevoked" in viewmodel and "local access/refresh credentials" in viewmodel,
        "GitLab mobile OAuth uses fixed GitLab.com endpoints and PKCE without a client secret": "https://gitlab.com/oauth/authorize" in gitlab_oauth and "https://gitlab.com/oauth/token" in gitlab_oauth and 'scopeParameterName = "scope"' in gitlab_oauth and "client_secret" not in gitlab_oauth,
        "GitLab OAuth callback validates exact custom redirect and state before exchange": "GitLabOAuthCallbackBus.callbackUris.collect" in integrations_ui and "OAuthPkce.validateCallback" in integrations_ui and "connectGitLabOAuth" in viewmodel and 'android:path="/oauth/gitlab"' in manifest and "GitLabOAuthCallbackBus.publish" in main_activity,
        "GitLab API calls use a Keystore-backed expiry-aware rotating-token resolver": "GitLabOAuthAccessTokenResolver.resolveAccessToken(connector, secretVault)" in connector_engine and "OAuthTokenVault.readAccessToken(vault, connector.id)" in gitlab_resolver and "lock.lock()" in gitlab_resolver and "GitLabOAuthClient.refreshAccessToken" in gitlab_resolver,
        "GitLab PKCE refresh request binds the original registered redirect URI": "redirectUri: String? = null" in oauth_token and 'add("redirect_uri", redirectUri)' in oauth_token and "redirectUri = REDIRECT_URI" in gitlab_oauth,
        "GitLab OAuth does not request the broad read-write API scope": "READ_API" in gitlab_oauth and '"read_api"' in gitlab_oauth and '"api"' not in gitlab_oauth,
        "GitHub OAuth consent requires an explicit user-approved device flow UI": "onRequestGitHubDeviceAuthorization" in integrations_ui and "onConnectGitHubDeviceAuthorization" in integrations_ui and "I've Approved on GitHub" in integrations_ui,
        "GitHub OAuth refresh UI is available and connector deletion wipes local tokens": "onRefreshGitHubOAuth(conn.id)" in integrations_ui and "existing.usesOAuthTokens" in viewmodel and "OAuthTokenVault.revokeLocal(vault, connectorId)" in viewmodel,
        "OAuth token exchange uses the authorization code and PKCE verifier for a public client": all(value in oauth_token for value in ['"grant_type", "authorization_code"', '"code_verifier"', '"client_id"']) and "client_secret" not in oauth_token,
        "OAuth token endpoint transport enforces HTTPS SSRF policy and disables redirects": "SecurityEngine.validateEndpointUrl" in oauth_token and "followRedirects(false)" in oauth_token and "followSslRedirects(false)" in oauth_token,
        "OAuth token response is bounded and Bearer-only": "MAX_TOKEN_RESPONSE_BYTES" in oauth_token and "BoundedHttpResponseReader.readUtf8" in oauth_token and 'tokenType.equals("Bearer", ignoreCase = true)' in oauth_token,
        "OAuth token storage verifies Android Keystore read-back": "vault.storeSecret(key, value)" in oauth_token and "vault.readSecret(key)" in oauth_token and "MessageDigest.isEqual" in oauth_token,
        "OAuth token vault supports local credential deletion": "fun revokeLocal" in oauth_token and "vault.wipeSecret(accessKey(connectorId))" in oauth_token and "vault.wipeSecret(refreshKey(connectorId))" in oauth_token,
        "OAuth token DTOs redact credentials from string output": "accessToken=<redacted>" in oauth_token and "refreshToken=<redacted>" in oauth_token,
        "GitHub Device Flow uses only fixed official endpoints": all(value in github_device_oauth for value in ["https://github.com/login/device/code", "https://github.com/login/oauth/access_token", "https://github.com/login/device"]),
        "GitHub Device Flow does not embed confidential application credentials": "device_code" in github_device_oauth and "client_id" in github_device_oauth and "client_secret" not in github_device_oauth,
        "GitHub Device Flow bounds responses and disables redirects": "BoundedHttpResponseReader.readUtf8" in github_device_oauth and "followRedirects(false)" in github_device_oauth and "MAX_RESPONSE_BYTES" in github_device_oauth,
        "GitHub Device Flow validates official verification URL and user-code format": "verificationUri == VERIFICATION_URI" in github_device_oauth and "^[A-Z0-9]{4,8}-[A-Z0-9]{4,8}$" in github_device_oauth,
        "GitHub Device Flow honors interval and slow-down responses": "GitHubDevicePollResult.SlowDown" in github_device_oauth and "SLOW_DOWN_INCREMENT_SECONDS" in github_device_oauth and "delay(" in github_device_oauth,
        "GitHub Device Flow refresh uses fixed token endpoint and rotation metadata": "OAuthTokenClient.refreshAccessToken" in github_device_oauth and "TOKEN_ENDPOINT" in github_device_oauth and "refresh_token_expires_in" in oauth_token and "restoreSecret(vault, refreshKey, previousRefresh)" in oauth_token,
        "GitHub shortcuts use fixed read-only API paths": all(value in github_readonly for value in ["MY_REPOSITORIES", "REPOSITORY_DETAILS", "OPEN_ISSUES", "OPEN_PULL_REQUESTS", "RECENT_COMMITS", "RECENT_WORKFLOW_RUNS", "WORKFLOW_RUN_DETAILS", "WORKFLOW_RUN_JOBS", "WORKFLOW_RUN_ARTIFACTS", "/user/repos?sort=updated&per_page=30", "/pulls?state=open&per_page=30", "/actions/runs?per_page=20", "/actions/runs/$numericRunId", "/actions/runs/$numericRunId/jobs?per_page=30", "/actions/runs/$numericRunId/artifacts?per_page=30"]),
        "GitLab shortcuts use fixed GET-only paths and canonical numeric project IDs": all(value in gitlab_readonly for value in ["MY_PROJECTS", "MY_OPEN_ISSUES", "ASSIGNED_OPEN_ISSUES", "MY_OPEN_MERGE_REQUESTS", "ASSIGNED_MERGE_REQUESTS", "REVIEW_REQUESTS", "PROJECT_DETAILS", "PROJECT_OPEN_ISSUES", "PROJECT_OPEN_MERGE_REQUESTS", "PROJECT_PIPELINES", "/projects?membership=true", "/issues?scope=created_by_me", "/issues?scope=assigned_to_me", "/merge_requests?scope=reviews_for_me", "/projects/$numericProjectId/pipelines?per_page=20", "projectId != numericProjectId.toString()"]),
        "GitLab shortcuts bind only to the official GitLab.com API origin": "isOfficialApiBaseUrl" in gitlab_readonly and "https://gitlab.com/api/v4" in gitlab_readonly and "GitLabReadOnlyActions.isOfficialApiBaseUrl(it.baseUrl)" in integrations_ui,
        "GitLab UI locks approved shortcuts to GET with explicit advanced unlock": "gitLabActionApplied" in integrations_ui and 'consoleMethod = "GET"' in integrations_ui and 'consoleHeaders = "Accept: application/json"' in integrations_ui and "readOnly = readOnlyActionLocked" in integrations_ui and 'readOnly = readOnlyActionLocked,\n                                label = { Text("Headers' in integrations_ui and 'readOnly = readOnlyActionLocked,\n                                label = { Text("Query Params' in integrations_ui and "gitlab_advanced_console_btn" in integrations_ui,
        "GitLab shortcut tests reject malformed and non-canonical project IDs": "GitLabReadOnlyActionsTest" in gitlab_readonly_test and '"01"' in gitlab_readonly_test and '"%2F"' in gitlab_readonly_test and '"9223372036854775808"' in gitlab_readonly_test,
        "Slack shortcuts use fixed GET-only methods and exact least-privilege scopes": all(value in slack_readonly for value in ["WORKSPACE_MEMBERS", "PUBLIC_CHANNELS", "PUBLIC_CHANNEL_HISTORY", "/users.list?limit=100", "/conversations.list?types=public_channel&exclude_archived=true&limit=100", "/conversations.history?channel=$normalized&limit=50", '"users:read"', '"channels:read"', '"channels:history"', 'Regex(\"^C[A-Z0-9]{8,31}$\")']),
        "Slack shortcuts bind only to the official HTTPS API origin and a Slack OAuth connector": "isOfficialApiBaseUrl" in slack_readonly and "https://slack.com/api" in slack_readonly and "SlackReadOnlyActions.isOfficialApiBaseUrl(it.baseUrl)" in integrations_ui and "it.usesOAuthTokens" in integrations_ui,
        "Slack shortcut UI locks method, URL, headers and query with explicit Advanced unlock": "slackActionApplied" in integrations_ui and 'consoleMethod = "GET"' in integrations_ui and 'consoleHeaders = "Accept: application/json"' in integrations_ui and "readOnly = readOnlyActionLocked" in integrations_ui and "slack_advanced_console_btn" in integrations_ui,
        "Slack shortcut UI enforces selected OAuth scope before apply": "selectedSlackConnector.oauthGrantedScopes" in integrations_ui and "selectedSlackAction.requiredScope" in integrations_ui,
        "Slack shortcut tests reject path/query injection and non-public channel IDs": "SlackReadOnlyActionsTest" in slack_readonly_test and '"C012ABCDEF3?limit=999"' in slack_readonly_test and '"D012ABCDEF3"' in slack_readonly_test and '"%43"' in slack_readonly_test,
        "Slack outbound messages are limited to enabled official OAuth user connectors with exact chat:write scope": "connector.usesOAuthTokens" in slack_messaging and "BuiltInConnectorPreset.SLACK_WEB_API" in slack_messaging and "SlackReadOnlyActions.isOfficialApiBaseUrl(connector.baseUrl)" in slack_messaging and '"chat:write"' in slack_messaging and "connector.enabled" in slack_messaging,
        "Slack outbound message requests use fixed chat.postMessage with bounded text and validated conversation IDs": '"/chat.postMessage"' in slack_messaging and "MAX_MESSAGE_LENGTH = 4_000" in slack_messaging and '"^[CDG][A-Z0-9]{8,31}$"' in slack_messaging and 'put("channel", normalizedChannel)' in slack_messaging and 'put("text", normalizedMessage)' in slack_messaging,
        "Slack message confirmation requires a manual review and a second explicit send action outside LOCAL-ONLY projects": all(marker in integrations_ui for marker in ["Review message before sending", "Confirm Slack message", "Send this message", "Ritav agents cannot trigger this screen silently", "SlackMessagingActions.POST_MESSAGE_PATH", "isLocalOnlyProject = isLocalOnly"]) and "onExecuteConsoleRequest" in integrations_ui,
        "Slack ambiguous send outcomes are not automatically retried and require an owner check before another review": all(marker in integrations_ui for marker in ["response.httpCode == 0 || response.httpCode >= 500", "slackMessageDeliveryUncertain", "No automatic retry will occur", "slack_message_retry_after_check", "Delivery unconfirmed"]) and "SlackMessageRejectedException" in slack_messaging,
        "Slack delivery requires a bounded response with ok:true and uses fixed errors for provider rejection": "MAX_RESPONSE_BYTES" in slack_messaging and 'response["ok"]' in slack_messaging and "Slack did not confirm that the message was sent" in slack_messaging and "response.toString()" not in slack_messaging,
        "Slack messaging tests cover scope, official origin, JSON escaping, invalid IDs, length and ok:false": all(marker in slack_messaging_test for marker in ["chat:write", "https://slack.com/api.evil", "messageBodyUsesOnlyValidatedConversationIdAndJsonEscaping", "Hello Ritav", "C012ABCDEF3/other", "4_001", '"ok":false', "missing_scope", "private detail", "SlackMessageRejectedException"]),
        "Telegram outbound messages require an enabled Keystore-backed official Bot API connector": all(marker in telegram_messaging for marker in ["connector.enabled", "BuiltInConnectorPreset.TELEGRAM_BOT", "ConnectorAuthType.URL_PATH_TOKEN", "isValidPathTokenTemplate"]),
        "Telegram sendMessage uses a fixed POST path, validated recipient, and bounded plain text": all(marker in telegram_messaging for marker in ["SEND_MESSAGE_PATH = \"/sendMessage\"", "MAX_MESSAGE_LENGTH = 4_096", "numericChatIdPattern", "publicUsernamePattern", 'put("chat_id", normalizedChat)', 'put("text", normalizedMessage)']),
        "Telegram sendMessage is denied to generic requests without the explicit owner confirmation bit": all(marker in connector_engine for marker in ["ownerConfirmedTelegramSend: Boolean = false", "isOwnerConfirmedTelegramSend(request)", "Telegram Messaging Confirmation Guard"]) and "ownerConfirmedTelegramSend = true" in integrations_ui,
        "Telegram message UI requires separate review and explicit confirmation and blocks LOCAL-ONLY": all(marker in integrations_ui for marker in ["Review message before sending", "Confirm Telegram message", "Send this message", "telegram_message_retry_after_check", "isLocalOnlyProject = isLocalOnly", "ownerConfirmedTelegramSend = true"]),
        "Telegram ambiguous delivery is not automatically retried and provider response must include ok:true and message_id": all(marker in telegram_messaging for marker in ['response["ok"]', '"message_id"', "MAX_RESPONSE_BYTES", "Telegram did not confirm that the message was sent"]) and all(marker in integrations_ui for marker in ["telegramMessageDeliveryUncertain", "No automatic retry will occur", "Check Telegram first"]),
        "Telegram message tests cover official connector, recipient validation, bounded text, response receipt and workflow guard": all(marker in telegram_messaging_test for marker in ["outboundMessagingRequiresAnEnabledOfficialTelegramBotConnector", "https://api.telegram.org.evil", "messageBodyUsesValidatedChatTargetAndJsonEscaping", "9223372036854775808", "4_097", '"ok":true', '"ok":false', "message_id", "genericWorkflowRequestsCannotBypassTelegramSendConfirmation"]),
        "Discord outbound messaging requires an enabled official Keystore-backed webhook connector": all(marker in discord_messaging for marker in ["connector.enabled", "BuiltInConnectorPreset.DISCORD_WEBHOOK", "ConnectorAuthType.URL_PATH_TOKEN", "isValidPathTokenTemplate"]),
        "Discord Execute Webhook is fixed to plain text, 2000 characters, and disables mention parsing": all(marker in discord_messaging for marker in ["MAX_MESSAGE_LENGTH = 2_000", "allowed_mentions", 'put("parse", buildJsonArray {})', "parse.isEmpty()", "snowflakePattern"]),
        "Discord webhook sends are denied to generic REST/workflow requests without the dedicated owner-confirmation bit": all(marker in connector_engine for marker in ["ownerConfirmedDiscordSend: Boolean = false", "isOwnerConfirmedDiscordSend(request)", "Discord Webhook Messaging Confirmation Guard"]) and "ownerConfirmedDiscordSend = true" in integrations_ui,
        "Discord message UI requires separate review and send confirmation and blocks LOCAL-ONLY": all(marker in integrations_ui for marker in ["Confirm Discord webhook message", "Review message before sending", "Send this message", "discord_message_retry_after_check", "isLocalOnlyProject = isLocalOnly", 'queryParams = mapOf("wait" to "true")', "ownerConfirmedDiscordSend = true"]),
        "Discord ambiguous delivery is not automatically retried and requires an owner check": all(marker in integrations_ui for marker in ["discordMessageDeliveryUncertain", "No automatic retry will occur", "Check Discord first", "response.httpCode == 429"]) and "parseExecuteResponse" in integrations_ui,
        "Discord messaging tests cover connector validation, no-mention payload, text bounds, receipts and workflow guard": all(marker in discord_messaging_test for marker in ["outboundMessagingRequiresAnEnabledOfficialDiscordWebhookConnector", "discord.com.evil", "messageBodyUsesOnlyPlainTextAndDisablesAllMentionParsing", "2_001", "allowed_mentions", "deliveryRequiresAValidDiscordMessageSnowflakeReceipt", "genericWorkflowRequestsCannotBypassDiscordWebhookConfirmation"]),
        "Discord webhook connector cannot run generic Test Live or be added as an agent graph node": "enabled = !isTesting && conn.preset != BuiltInConnectorPreset.DISCORD_WEBHOOK" in integrations_ui and "enabled = conn.preset != BuiltInConnectorPreset.DISCORD_WEBHOOK" in integrations_ui,
        "GitHub shortcuts are available only for the official HTTPS API origin": "isOfficialApiBaseUrl" in github_readonly and "https://api.github.com" in github_readonly and "isOfficialApiBaseUrl(it.baseUrl)" in integrations_ui,
        "GitHub workflow runs use the read-only Actions permission": 'Actions: read' in github_readonly and "RECENT_WORKFLOW_RUNS" in github_readonly and "/actions/runs?per_page=20" in github_readonly,
        "GitHub workflow run details validate positive numeric IDs": "WORKFLOW_RUN_DETAILS" in github_readonly and "workflowRunId.trim().toLongOrNull()" in github_readonly and "numericRunId <= 0L" in github_readonly and "/actions/runs/$numericRunId" in github_readonly,
        "GitHub run jobs and artifacts are fixed read-only metadata endpoints": "WORKFLOW_RUN_JOBS" in github_readonly and "WORKFLOW_RUN_ARTIFACTS" in github_readonly and "/actions/runs/$numericRunId/jobs?per_page=30" in github_readonly and "/actions/runs/$numericRunId/artifacts?per_page=30" in github_readonly,
        "GitHub shortcut repository identifiers reject URL and path injection": "ownerPattern.matches(owner)" in github_readonly and "repositoryPattern.matches(repo)" in github_readonly and "it == '?'" in github_readonly and "it == '%'" in github_readonly and "it.code == 92" in github_readonly,
        "GitHub quick actions lock the console to GET until advanced mode is chosen": "githubActionApplied" in integrations_ui and 'consoleMethod = "GET"' in integrations_ui and 'consoleHeaders = "Accept: application/json"' in integrations_ui and "readOnly = readOnlyActionLocked" in integrations_ui and "github_advanced_console_btn" in integrations_ui,
        "Godot project launch explicitly enters editor mode": '"--editor"' in desktop_adapters and 'args.push(OsString::from("--path"))' in desktop_adapters,
        "VS Code opens projects in a fresh window": '"--new-window"' in desktop_adapters,
        "project opening enforces app-specific project formats": "ProjectKind::UnrealProject" in desktop_adapters and "ProjectKind::GodotProject" in desktop_adapters and "BLENDER_EXTENSIONS" in desktop_adapters and "INKSCAPE_EXTENSIONS" in desktop_adapters and "AUDACITY_EXTENSIONS" in desktop_adapters,
        "auto failover excludes unshipped relay": bool(auto_block) and "ENCRYPTED_RELAY" not in auto_block,
        "PersonalHostEngine sends signed nonce requests": "POST|$endpointPath|$tsMs|$nonce|$payloadJson" in personal_client and '"X-Ritav-Nonce", nonce' in personal_client,
        "DeviceControlBridge sends signed nonce requests": "POST|$endpointPath|$timestamp|$nonce|$payload" in device_bridge and '"X-Ritav-Nonce", nonce' in device_bridge,
        "browser control requires explicit owner approval": 'payload.get("approved").and_then(Value::as_bool) != Some(true)' in browser_control,
        "browser control is pinned to exact HTTPS origins": "parse_allowed_origins" in browser_control and 'parsed.scheme() != "https"' in browser_control and "allowed_origins.contains(&origin)" in browser_control,
        "browser DevTools access remains loopback-only": "SocketAddr::from(([127, 0, 0, 1], port))" in browser_control and "validated_websocket_url" in browser_control,
        "browser DevTools response headers and body are bounded": "MAX_DEVTOOLS_HEADER_BYTES" in browser_control and "MAX_DEVTOOLS_HTTP_BYTES" in browser_control and "read_bounded_http_line" in browser_control,
        "browser fill rejects native and ARIA read-only fields": "e.readOnly" in browser_control and "aria-readonly" in browser_control,
        "browser form mutations reject cross-origin destinations": "Cross-origin links are blocked." in browser_control and "Cross-origin form submission is blocked." in browser_control,
        "HTML extraction strips comments and tracks nested hidden ancestors": "removeNonVisibleHtml" in computer_use and "HtmlVisibilityFrame" in computer_use and "htmlTagTokenRegex" in computer_use and "malformedComment" in computer_use,
        "HTML extraction suppresses non-content script/style/template tags": "nonContentHtmlTags" in computer_use and '"script", "style", "noscript", "template"' in computer_use,
        "HTML extraction filters hidden and sensitive form fields": "isVisibleHtmlAttributes" in computer_use and '"hidden", "password", "file"' in computer_use and "csrf" in computer_use,
        "HTML extraction input and output are bounded": "MAX_BROWSER_PAGE_BYTES" in computer_use and "maxElements.coerceIn(0, 60)" in computer_use,
        "HTML extraction sanitizes link URLs before summarizing": "safeSummaryHref" in computer_use and "parsed.rawUserInfo.isNullOrBlank()" in computer_use and "parsed.path" in computer_use,
        "HTML extraction excludes active link schemes": "scheme == \"http\"" in computer_use and "scheme == \"https\"" in computer_use and "Only HTTP(S) and relative links are summarized." in computer_use,
        "HTML extraction decodes numeric and common entities": "htmlEntityRegex" in computer_use and "Character.toChars(codePoint)" in computer_use,
        "connector path tokens use a dedicated Keystore auth type": "URL_PATH_TOKEN" in connector_engine and "buildPathTokenRequestUrl" in connector_engine,
        "legacy connector path tokens migrate into Android Keystore": "migrateLegacyPathCredential" in connector_engine and "vault.storeSecret(secretKey, migration.secret)" in viewmodel,
        "connector request and response bodies are bounded": "MAX_HTTP_REQUEST_BYTES" in connector_engine and "BoundedHttpResponseReader.readUtf8" in connector_engine,
        "MCP response bytes are bounded before full read": "BoundedHttpResponseReader.readUtf8" in protocol_runtime,
        "A2A Agent Card response bytes are bounded before full read": "BoundedHttpResponseReader.readUtf8" in marketplace,
        "unknown-length HTTP bodies are probed only through limit plus one": "source.request(maxBytes.toLong() + 1L)" in bounded_reader and "source.buffer.size > maxBytes.toLong()" in bounded_reader,
    }
    return [f"Personal Host security check failed: {label}" for label, passed in checks.items() if not passed]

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

    host_findings = verify_personal_host_security()
    if host_findings:
        print("ERROR: Personal Host security checks failed:")
        for finding in host_findings:
            print(f"  - {finding}")
        return 1

    missing = verify_required_assets()
    if missing:
        print("ERROR: Missing required assets:")
        for item in missing:
            print(f"  - {item}")
        return 1

    if len(sys.argv) > 2 and sys.argv[1] == "--checksums":
        write_checksum_manifest(pathlib.Path(sys.argv[2]))

    print("PASS: Zero secrets leaked; multi-platform assets and Personal Host security defaults verified.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
