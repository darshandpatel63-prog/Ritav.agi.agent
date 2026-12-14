# Roadmap

## Phase 0 — Locked foundation
- blueprint;
- documentation;
- schemas;
- event model;
- workflow governance;
- security model.

## Phase 1 — Visual workspace
- Blueprint-style graph;
- nodes/ports/wires;
- desktop marquee;
- mobile long-press selection;
- pan/zoom/minimap;
- project/group panels;
- agent chat.

## Phase 2 — Agent factory
- user agent creation;
- CEO;
- prompt-based team generation;
- multiple CEO orchestration;
- agent-created groups/projects.

## Phase 3 — Runtime
- durable tasks;
- routing;
- wrong-task correction;
- approvals;
- dependencies;
- outputs;
- recovery.

## Phase 4 — Local intelligence
- model registry;
- model loading;
- shared runtime;
- memory;
- retrieval;
- procedural skills;
- offline execution.

## Phase 5 — Computer/app/web
- app discovery;
- browser;
- website nodes;
- permission engine;
- desktop/mobile computer use.

## Phase 6 — Learning
- curriculum;
- multimodal ingestion;
- evidence;
- generalization;
- continuous verified learning.

## Phase 7 — Device automation
- capability detection;
- scheduler;
- thermal/resource governor;
- sleep timer;
- safe auto-resume.

## Phase 8 — Integrations
- communication apps;
- IDEs;
- creative software;
- game engines;
- games;
- additional connectors.

### Phase 8 — delivered scope and remaining work

Phase 8 is **in progress**, not complete.

Delivered increments:
- Owner-configured API presets for GitHub, GitLab, Figma, Slack, Microsoft Graph, Linear, Notion, Telegram and Discord, with credentials held in Android Keystore.
- GitHub fixed GET-only shortcuts for repositories, repository details, issues, pull requests, commits, workflow runs, individual run details, jobs and artifact metadata.
- GitLab fixed GET-only shortcuts for membership projects, created/assigned issues, created/assigned/review merge requests, project details, project issues/merge requests and pipeline metadata, locked to the official GitLab.com API origin.
- Slack fixed GET-only shortcuts for workspace members, public channels and recent public-channel history, enabled only when the Slack OAuth token carries the exact required user scope and locked to the official Slack Web API origin.
- Owner-confirmed Slack user messaging through the fixed `POST /chat.postMessage` endpoint. Ritav requires the exact `chat:write` grant, a validated conversation ID and bounded message text; every send opens a review dialog and requires a separate explicit confirmation. Slack `ok: true` is required before reporting delivery; ambiguous transport or unrecognized-response outcomes are not retried automatically, and a fresh review requires the owner to acknowledge checking Slack first. This is a manual UI action, not an agent-triggerable or background messaging capability.
- Owner-confirmed Telegram Bot API text messaging through the fixed `POST /sendMessage` endpoint. It reuses the saved Telegram Bot connector and its Keystore-only URL-path token; the Integrations Hub accepts only a validated numeric chat ID or public `@username` plus 1–4,096 characters of plain text. A separate review screen and second explicit Send action are required; LOCAL-ONLY projects are blocked. The connector dispatcher rejects Telegram `sendMessage` calls without the dedicated in-memory owner-confirmation bit, including generic REST/workflow requests. Only Telegram `ok: true` with a positive `result.message_id` is reported as delivered; network/5xx or unrecognized receipts are not retried automatically. The bot must already have access to the recipient; users/groups/channels may need to start, invite or grant posting rights to the bot.
- Owner-confirmed Discord incoming-webhook text messaging through the fixed `POST` Execute Webhook endpoint with `wait=true`. It reuses a saved Discord Webhook connector and its Keystore-only URL-path token; the request cannot choose a channel, route, thread, username, avatar, embed, file, poll, component or other webhook option. The Integrations Hub caps plain text at 2,000 characters, disables all mention parsing (`allowed_mentions.parse=[]`), shows a separate review dialog and requires a second explicit Send action; LOCAL-ONLY projects are blocked. The connector dispatcher denies Discord webhook routes unless a dedicated in-memory owner-confirmation bit accompanies the exact fixed POST, exact `wait=true` query, safe JSON body and official Discord webhook connector. Only a bounded response containing a valid Discord message snowflake is reported as created; connection loss, 5xx or an unrecognized receipt is not retried automatically, and the owner must check Discord before reopening the review. This is a manual one-message action, not agent-triggerable or background posting.
- An 18-target desktop launch catalog spanning IDEs, creative software, API clients, game engines and Steam, with controller and host-side capability checks.
- Steam local-library discovery through desktop adapter v1.11.0. A bounded, read-only KeyValues/VDF reader checks the default Steam roots (or owner-configured `RITAV_STEAM_ROOT`) plus up to 24 configured libraries, visits at most 4,096 `steamapps` directory entries, scans at most 512 app manifests of at most 128 KiB each, and lists up to 24 fully-installed entries only when `StateFlags` includes the installed bit and a regular `steamapps/common/<installdir>` folder exists. The Android UI requires the host to report adapter v1.11.0; scan requires the separate dual controller/desktop-owner `STEAM_LIBRARY_READ` (`steam-library-read`) grant; game launch requires the dual `OPEN_APP` grant. Launch is separately reviewed and confirmed, accepts only an App ID found in the local installed list, and opens the fixed `steam://run/<AppID>` protocol handler. The Steam quick-launch chip opens `steam://open/games`. No game executable, launch arguments, library writes, install/uninstall, account data, game telemetry or background game control is added; Steam/game startup is not independently verified.
- Approved desktop project opening for supported IDEs and selected creative/game-engine project formats, constrained by owner-configured project roots.
- Versioned VS Code workspace inspection v1.3.0, returning bounded file-path and size metadata only; it skips symlinks, common generated/dependency paths and likely credential files without reading or changing source contents.
- Desktop adapter v1.9.0 adds read-only host verification for VS Code/JetBrains project metadata, Blender/Unity/Godot project identification and bounded creative-file signatures. Inkscape now has a separate SVG replacement workflow behind the dual controller / desktop-owner `file-content-write` grants: preview-only review, two-minute hash-bound Apply, protected adapter-specific backup, post-write verification and one-use hash-guarded Rollback. One uncompressed SVG is limited to 8 KiB; active content is blocked by a conservative lexical filter, not a formal XML sanitizer. The controller selects an installed adapter explicitly under the existing **Workspace Files** / `file-workspace` permission gate; owner-approved canonical project roots remain mandatory. The 4 KiB creative header probe is not document parsing or editing. Legacy 1.8.0 hosts retain only their previously shipped verification capabilities; creative document and game-project identification requires 1.9.0, while Godot main-scene inspection requires 1.10.0.
- Desktop adapter v1.10.0 adds bounded read-only Godot main-scene inspection. It reads only the project.godot main-scene setting and a size/line-capped .tscn text scene, counts node/sub-resource sections, and checks res:// external references remain regular non-symlink files inside the approved project. uid:// references are reported as unresolved, not guessed. Scripts are not read, Godot is not launched, and no scene is modified; this is static structure checking, not engine parsing or build validation.
- Versioned IDE workspace verification for VS Code and JetBrains (Android Studio, IntelliJ IDEA, PyCharm, WebStorm and Rider). The selected installed adapter is bound to the explicit read-only request and existing owner-approved roots / `file-workspace` gate. A bounded metadata-only scan recognizes common language/build markers, JetBrains `.idea` directory presence and `.iml` module files, while skipping symlinks, hidden/generated/dependency and likely credential paths. It does not read source/config contents, run build scripts or modify projects; this is project identification, not compile/build validation.
- VS Code workspace verification now adds a metadata-only project summary: recognizes common Rust, JavaScript/Node.js, Python, Go, JVM, Ruby, PHP and Dart/Flutter project markers plus source-language extensions from the bounded path inventory. It does not read source/config contents, invoke compilers, run build scripts or modify the project; the output remains subject to the existing 7 KiB response cap.
- Desktop adapter v1.12.0 adds bounded read-only JavaScript/Node.js package-manifest validation to VS Code and JetBrains workspace verification: at most three `package.json` files, each no larger than 16 KiB, are safely resolved and JSON-parsed. Only validity, dependency-name counts and fixed allowlisted framework labels are reported; package values and script bodies are never returned, and no install/build/script is executed. Malformed manifests, unsafe paths and symlinks fail closed. This is structural manifest validation, not package installation, type checking, linting or runtime validation.
- Desktop adapter v1.13.0 adds bounded read-only Python requirements recognition to VS Code and JetBrains workspace verification: at most three `requirements*.txt` files, each no larger than 16 KiB and 512 lines, are safely resolved and inspected. Only declaration counts and fixed allowlisted labels for known Python frameworks/tools (including Django, Flask, FastAPI, Streamlit, Gradio, SQLAlchemy, Pydantic, pytest, NumPy, pandas, PyTorch, TensorFlow, scikit-learn and Jupyter) are reported. Raw lines, versions, URLs and private package names are withheld; options, direct URLs, local paths, unsafe files and known token patterns are skipped. This is not full PEP 508 validation or dependency resolution.
- Desktop adapter v1.14.0 adds bounded read-only PEP 621 dependency-array recognition from `pyproject.toml` in VS Code and JetBrains workspaces: at most three files, each no larger than 16 KiB and 512 lines, are safely resolved and inspected. Only supported `[project].dependencies` and `[project.optional-dependencies]` arrays of single-line TOML strings are recognized. The result reports declaration counts and fixed framework/tool labels without returning project metadata, package names, versions or dependency strings. Unsupported TOML constructs and malformed arrays are skipped; this is not a full TOML parser, Poetry validator or dependency resolver.
- Desktop adapter v1.15.0 adds bounded read-only Go module recognition to VS Code and JetBrains verification: at most three `go.mod` files, each no larger than 16 KiB and 512 lines, are checked for module and `require` declarations. The result exposes only require counts and labels from a fixed Go library allowlist; module paths and versions remain hidden. Malformed declarations and unsafe files are skipped. This does not resolve Go dependencies, download modules or run Go tools/builds.
- Desktop adapter v1.16.0 adds bounded read-only Cargo manifest inspection to VS Code and JetBrains workspace verification. It checks at most three `Cargo.toml` files, each no larger than 16 KiB and 512 lines, and recognizes versioned dependencies in the root dependency/dev-dependency/build-dependency tables with a constrained inline-table subset. Only counts and fixed allowlisted Rust crate labels are returned; crate names and versions are withheld. It is not full Cargo parsing, dependency resolution or build validation.
- Desktop adapter v1.17.0 adds bounded read-only Maven POM recognition to VS Code and JetBrains workspace verification. It checks at most three `pom.xml` files, each no larger than 16 KiB and 512 lines, and recognizes only direct root dependency `artifactId` entries using a fixed Java/Kotlin library allowlist. Only counts and fixed labels are returned; artifact IDs and versions are withheld. DTD/entity declarations and malformed or unsupported XML structures fail closed. Maven is not executed and effective-POM/dependency resolution is not performed.
- Desktop adapter v1.18.0 adds bounded read-only Gradle dependency recognition to VS Code and JetBrains workspace verification. It checks at most three `build.gradle` or `build.gradle.kts` files, each no larger than 16 KiB and 512 lines, and considers only direct one-line double-quoted `group:artifact:version` declarations in a single root `dependencies` block. It supports Groovy whitespace notation and Groovy/Kotlin function-call notation; single-quoted Groovy coordinates and unsupported DSL forms are skipped. Fixed allowlisted Java/Kotlin library labels and declaration counts are returned; dependency coordinates and versions are withheld. Dynamic versions, project references, version catalogs, map notation and nested constraints are skipped or fail closed. Gradle scripts are never evaluated; this is not full Gradle parsing or dependency resolution.
- Desktop adapter v1.19.0 adds bounded read-only Composer dependency recognition to VS Code and JetBrains workspace verification. It checks at most three `composer.json` files, each no larger than 16 KiB and 512 lines, and reads only the root `require` and `require-dev` maps. It validates package/platform identifiers and string constraints, then returns only declaration counts and fixed allowlisted PHP ecosystem labels; package names and version constraints are withheld. Malformed structures, unsafe identifiers, symlinks and oversized manifests fail closed. Composer scripts, plugins and dependency installation are never executed; this is not full Composer schema validation or dependency resolution.
- Desktop adapter v1.20.0 adds bounded read-only Dart/Flutter `pubspec.yaml` dependency recognition to VS Code and JetBrains workspace verification. It checks at most three manifests, each no larger than 16 KiB and 512 lines, and reads only root `dependencies` and `dev_dependencies` maps. Direct scalar version constraints and the exact nested `sdk: flutter` declaration are recognized; only declaration counts and fixed Dart/Flutter labels are returned, while package names and constraints are withheld. YAML aliases, tags, collections, path/Git/hosted maps, unsupported indentation and duplicate declarations fail closed. No Flutter/Dart command is run; this is not full YAML/pubspec validation or dependency resolution.
- Desktop adapter v1.21.0 adds bounded read-only Ruby/Bundler `Gemfile.lock` dependency inspection to VS Code and JetBrains workspace verification. It checks at most three lockfiles, each no larger than 16 KiB and 512 lines, and recognizes package specification rows only under `GEM`, `GIT` and `PATH` source sections. Only resolved gem counts and fixed Ruby ecosystem labels are returned; gem names, versions and source/remote values are withheld. Ruby `Gemfile` DSL and Bundler commands are never executed; this is not full lockfile validation or dependency resolution.
- Desktop adapter v1.22.0 adds bounded read-only .NET/NuGet `packages.lock.json` dependency inspection to VS Code and JetBrains workspace verification. It checks at most three lockfiles, each no larger than 16 KiB and 512 lines, and accepts root lock version 1 with target-framework package maps containing `Direct`/`Transitive` specifications and resolved version strings. It validates optional requested ranges, hashes and nested dependency maps, but returns only direct/transitive counts and fixed .NET ecosystem labels; package IDs, versions, hashes and framework names are withheld. No `dotnet restore`, build or project command is run; this is not full NuGet schema validation or dependency resolution.
- Desktop adapter v1.23.0 adds bounded read-only Swift Package Manager `Package.resolved` inspection to VS Code and JetBrains workspace verification. It checks at most three lockfiles, each no larger than 16 KiB and 512 lines, with at most 256 pins per file. It recognizes SwiftPM schema v1 (`object.pins`) and v2/v3 (`pins`), validates supported package identity/kind/location/state shapes, and validates the v3 origin hash. Only pin counts and fixed Swift ecosystem labels are returned; package identities, repository locations, revisions, branches, versions and origin hashes are withheld. Unsupported schemas, malformed pins, unsafe paths, symlinks and known token patterns fail closed. No Swift/Xcode command runs; this is not full SwiftPM schema validation, dependency resolution or build validation.
- Desktop adapter v1.25.0 expands bounded read-only npm `package-lock.json` inspection to lockfile versions 1, 2 and 3 for VS Code and JetBrains workspaces. It checks at most three lockfiles, each no larger than 16 KiB and 512 lines, with at most 512 package records per file; the legacy v1 nested `dependencies` tree is additionally capped at 32 levels. It validates scoped package names, nested package trees, version strings, resolved/integrity fields, optional booleans and dependency ranges, while ignoring the v2/v3 workspace-root record in package counts. Only package counts and fixed Node.js ecosystem labels are returned; package names, versions, resolved URLs/paths and integrity strings are withheld. Unknown schemas, malformed structures, excessive v1 nesting/counts, unsafe paths, symlinks and known token patterns fail closed. No npm command or lifecycle script runs; this is not full npm schema validation, dependency resolution or build validation.
- Versioned VS Code workspace adapter v1.4.0 adds one-file, read-only UTF-8 content inspection after explicit screen confirmation and separate controller/desktop-owner file-content-read grants. It accepts only a relative path inside an owner-approved workspace, rejects symlink/traversal/hidden/generated/credential-like paths, caps content at 16 KiB, applies the existing sensitive-content firewall plus provider-token prefix checks and returns the result transiently without retaining it in workspace history or host audit logs. This is not a complete secret detector and does not add editing or execution.
- Versioned VS Code workspace adapter v1.5.0 adds a user-initiated before/after replacement preview for one existing UTF-8 text file. It requires a separate controller grant and desktop-owner file-content-write grant, rejects unsafe paths and known sensitive patterns, caps the existing file at 16 KiB and proposed content at 8 KiB, and displays SHA-256 hashes plus complete current/proposed text in a transient review dialog. This adapter version remains preview-only.
- VS Code workspace adapter v1.6.0 adds separately routed Apply and Rollback operations behind the same default-denied file-content-write scope. Android requires a fresh confirmation within a two-minute transient preview window. The host re-resolves the owner-approved workspace and safe relative path, rechecks the source SHA-256 immediately before replacement, validates the replacement SHA-256 and content, creates a protected backup outside the project, writes a same-directory temporary file, atomically replaces the target (POSIX rename / Windows ReplaceFileW), then reads the result back and verifies its SHA-256. The returned operation ID supports one-use rollback only while the file still matches the applied SHA-256; rollback verifies the backup and restored content. Unix backup directories/files are restricted to 0700/0600. Windows uses the current user's LOCALAPPDATA ACL. A bounded retention policy expires backups older than 30 days, allows at most 20 active records and 512 KiB total, scans at most 128 entries, and refuses new edits rather than evicting live backups when storage is full. File contents and backup IDs remain transient in Android UI state; host audit keeps request digests only. This is not a full secret detector or a sandbox against privileged local processes.
- VS Code Backup Recovery Manager v1.6 provides an owner-gated, metadata-only per-project listing route. VS Code host adapter v1.7 adds a separate host-wide inventory route that scans the same protected store and returns records only for existing canonical project directories still inside the current desktop-owner `RITAV_ALLOWED_PROJECT_ROOTS`. Host adapter v1.8 adds selected-backup **Export Original** and **Delete Backup** actions. Discovery routes cap results at 20 records and 128 directory entries, enforce the 30-day retention rule, verify stored backup SHA-256 values and never return backup bytes. The host-wide response omits projects that have moved, disappeared or are no longer approved. Android validates response scope, platform-absolute project paths, item count, unique 256-bit IDs, relative paths, hash shapes and host rollback status, then stores records only in transient UI state. Restore keeps the selected project path, requires a second explicit confirmation and reuses the hash-guarded one-use rollback protocol; newer or missing files cannot be restored. Export and delete independently require the desktop owner's default-denied `file-content-write` grant and the Android **Edit Project Files** controller grant, re-verify the selected backup manifest and original SHA-256, and require explicit confirmations. Export is limited to one UTF-8 file of at most 16 KiB, applies sensitive-content checks, verifies the digest again on Android and opens the Android save-location picker; content remains transient and is not added to workspace/chat history. Delete removes only the selected protected backup and refreshes the inventory; interrupted data-file cleanup leaves an inaccessible private orphan for retention cleanup.
- OAuth 2.0 Authorization Code + PKCE (S256) primitives and user-facing GitHub Device Flow, Slack public-client PKCE user-token integration, GitLab.com public-client PKCE, and Microsoft Graph public-client Device Code flow (fixed Microsoft identity-platform endpoints; delegated User.Read + offline_access; owner-entered Application ID; no client secret): owner-supplied Application IDs, explicit scopes, validated custom-scheme callbacks, project-bound connectors, Keystore-only access/refresh credentials and expiry metadata, demand-driven refresh with per-connector rotation locks, GitHub owner-confirmed remote revoke, Slack single-access-token revoke via `auth.revoke` with strict response validation and local credential wipe, and GitLab owner-confirmed manual revoke through its Authorized applications page (the public client does not call the confidential-client revoke endpoint). Recovery now classifies provider invalid-grant/revoked-token errors without exposing response bodies, shows a persistent non-secret reauthorization-required status after connector tests, and provides reauthorization controls that update the existing connector in place. A newly authorized grant clears stale refresh-token state when the provider omits a new refresh token.
- Slack workspace-app removal: Integrations Hub opens Slack Manage Apps, the owner removes Ritav from Installed Apps, then separately confirms in Ritav before local OAuth credential wipe. The Android public client does not call `apps.uninstall` because Slack requires the confidential client secret; remote removal is owner-confirmed, not provider-verified.

Still required before Phase 8 can close:
- Add consent/login flows for additional providers and complete GitHub, Slack, GitLab and Microsoft Graph end-to-end tests, including browser/device callback recovery, tenant/account behavior and rotated-token failure cases. Microsoft Graph Device Code currently requests only delegated User.Read + offline_access; broader Graph scopes need separate least-privilege review. Refresh remains demand-driven before connector requests, not a background schedule. GitLab API-based token revocation remains unavailable to this public client because its revoke endpoint requires a client secret; the delivered owner-mediated Authorized applications flow is not independently provider-verified.
- Delivered bounded read-only verification for VS Code/JetBrains, Blender, Unity and Godot, plus 4 KiB header-signature checks for Blender/Krita/GIMP/Inkscape/Audacity document formats. Inkscape also supports the separately confirmed SVG preview/apply/protected-backup/rollback flow. Unity requires `Assets`, `ProjectSettings` and a recognized manifest; Godot now additionally checks the configured main `.tscn` structure and project-local external resource references under adapter v1.10.0. Unity Hub project launching remains disabled. Still required: safe language/framework-specific validation beyond markers, additional creative-format editing, engine-scene editing, and deeper game integrations. The Godot check does not parse scripts, launch the engine, run builds or automate editor GUIs.
- The VS Code v1.6.0 apply/rollback path is the first generic bounded full-file replacement adapter, not a complete editor integration. Adapter v1.8.0 now adds a bounded, context-checked structured line-patch preview (1–64 non-overlapping operations, exact expected-line matching, SHA-256-bound preview and reuse of the existing confirmed atomic apply/backup/rollback path). This is a deterministic line-edit primitive, not an AST-aware merge. Still add language/app-specific verification for ecosystems beyond the bounded JavaScript/Node.js, PHP Composer, Dart/Flutter pubspec, Ruby/Bundler, .NET/NuGet, SwiftPM and npm lockfiles, Python requirements/PEP 621, Go module, Rust Cargo manifest, Java/Kotlin Maven POM and Gradle dependency checks, plus creative documents, engine scenes and game projects; continue to treat secret scanning as heuristic, not complete. The Recovery Manager supports per-project and approved-root inventory plus selected-backup restore, export and delete.
- Additional app-specific communication workflows beyond the delivered Slack and Telegram text-message actions and the Discord Incoming Webhook plain-text action. Microsoft Graph now has an owner-initiated, fixed GET `/me` profile shortcut under the delegated `User.Read` grant; richer Graph workflows and additional Discord capabilities remain pending. Game-specific controls and deeper Unity, Unreal and Godot runtime integrations beyond Steam's local inventory and URL-handler launch also remain pending.
- End-to-end integration tests for each supported provider, desktop host OS and adapter version.

Security boundary: desktop quick-launch and approved project opening do not sandbox a launched application. The application retains the desktop user's normal OS permissions. See `docs/CONNECTOR_PROTOCOL.md` for the connector and host boundaries.

## Phase 9 — Ecosystem
- Ritav.ai interop;
- shared model registry;
- shared capability protocol;
- entitlement boundaries.

## Phase 10 — Hardening/release
- security;
- accessibility;
- platform testing;
- large-graph performance;
- model integrity;
- workflow-only production release.

No phase may remove a locked requirement.
