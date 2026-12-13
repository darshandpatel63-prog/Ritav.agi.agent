//! Curated desktop launcher and project adapters for the paired Personal Host.
//!
//! App identifiers are allowlisted. Project paths must resolve inside a desktop-owner
//! configured root; canonicalization prevents lexical traversal and symlink escape at dispatch.
//! The launched editor retains the desktop user's OS permissions (this is not a sandbox).

use std::env;
use std::ffi::OsString;
use std::fs::{self, File, OpenOptions};
use std::io::{Read, Write};
use std::path::{Path, PathBuf};
use ritav_security_core::inspect_outbound_payload;
use sha2::{Digest, Sha256};
use std::process::{Child, Command};
use std::time::{SystemTime, UNIX_EPOCH};

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum HostPlatform {
    Windows,
    MacOs,
    Linux,
}

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum ProjectKind {
    Directory,
    File(&'static [&'static str]),
    UnrealProject,
    GodotProject,
    UnityProject,
    Unsupported,
}

pub struct DesktopAdapterDefinition {
    pub id: &'static str,
    pub display_name: &'static str,
    pub windows_target: &'static str,
    pub macos_bundle: &'static str,
    pub linux_target: &'static str,
    pub project_kind: ProjectKind,
}

#[derive(Clone, Debug, PartialEq, Eq)]
pub struct DesktopAdapterInfo {
    pub id: &'static str,
    pub display_name: &'static str,
    /// Version of Ritav's curated launcher adapter, not the third-party app build.
    pub version: &'static str,
}

const ADAPTER_VERSION: &str = "1.18.0";
const BLENDER_EXTENSIONS: &[&str] = &["blend"];
const KRITA_EXTENSIONS: &[&str] = &["kra", "ora"];
const GIMP_EXTENSIONS: &[&str] = &["xcf"];
const INKSCAPE_EXTENSIONS: &[&str] = &["svg", "svgz"];
const AUDACITY_EXTENSIONS: &[&str] = &["aup3", "aup"];

const CATALOG: [DesktopAdapterDefinition; 18] = [
    DesktopAdapterDefinition { id: "vscode", display_name: "Visual Studio Code", windows_target: "Code.exe", macos_bundle: "Visual Studio Code", linux_target: "code", project_kind: ProjectKind::Directory },
    DesktopAdapterDefinition { id: "android-studio", display_name: "Android Studio", windows_target: "studio64.exe", macos_bundle: "Android Studio", linux_target: "android-studio", project_kind: ProjectKind::Directory },
    DesktopAdapterDefinition { id: "intellij-idea", display_name: "IntelliJ IDEA", windows_target: "idea64.exe", macos_bundle: "IntelliJ IDEA", linux_target: "idea", project_kind: ProjectKind::Directory },
    DesktopAdapterDefinition { id: "pycharm", display_name: "PyCharm", windows_target: "pycharm64.exe", macos_bundle: "PyCharm", linux_target: "pycharm", project_kind: ProjectKind::Directory },
    DesktopAdapterDefinition { id: "webstorm", display_name: "WebStorm", windows_target: "webstorm64.exe", macos_bundle: "WebStorm", linux_target: "webstorm", project_kind: ProjectKind::Directory },
    DesktopAdapterDefinition { id: "rider", display_name: "Rider", windows_target: "rider64.exe", macos_bundle: "Rider", linux_target: "rider", project_kind: ProjectKind::Directory },
    DesktopAdapterDefinition { id: "blender", display_name: "Blender", windows_target: "blender.exe", macos_bundle: "Blender", linux_target: "blender", project_kind: ProjectKind::File(BLENDER_EXTENSIONS) },
    DesktopAdapterDefinition { id: "krita", display_name: "Krita", windows_target: "krita.exe", macos_bundle: "Krita", linux_target: "krita", project_kind: ProjectKind::File(KRITA_EXTENSIONS) },
    DesktopAdapterDefinition { id: "gimp", display_name: "GIMP", windows_target: "gimp.exe", macos_bundle: "GIMP", linux_target: "gimp", project_kind: ProjectKind::File(GIMP_EXTENSIONS) },
    DesktopAdapterDefinition { id: "inkscape", display_name: "Inkscape", windows_target: "inkscape.exe", macos_bundle: "Inkscape", linux_target: "inkscape", project_kind: ProjectKind::File(INKSCAPE_EXTENSIONS) },
    DesktopAdapterDefinition { id: "audacity", display_name: "Audacity", windows_target: "audacity.exe", macos_bundle: "Audacity", linux_target: "audacity", project_kind: ProjectKind::File(AUDACITY_EXTENSIONS) },
    DesktopAdapterDefinition { id: "obs-studio", display_name: "OBS Studio", windows_target: "obs64.exe", macos_bundle: "OBS", linux_target: "obs", project_kind: ProjectKind::Unsupported },
    DesktopAdapterDefinition { id: "postman", display_name: "Postman", windows_target: "Postman.exe", macos_bundle: "Postman", linux_target: "postman", project_kind: ProjectKind::Unsupported },
    DesktopAdapterDefinition { id: "insomnia", display_name: "Insomnia", windows_target: "Insomnia.exe", macos_bundle: "Insomnia", linux_target: "insomnia", project_kind: ProjectKind::Unsupported },
    DesktopAdapterDefinition { id: "unity", display_name: "Unity Hub", windows_target: "Unity Hub.exe", macos_bundle: "Unity Hub", linux_target: "unityhub", project_kind: ProjectKind::UnityProject },
    DesktopAdapterDefinition { id: "unreal", display_name: "Unreal Editor", windows_target: "UnrealEditor.exe", macos_bundle: "Unreal Editor", linux_target: "UnrealEditor", project_kind: ProjectKind::UnrealProject },
    DesktopAdapterDefinition { id: "godot", display_name: "Godot", windows_target: "Godot.exe", macos_bundle: "Godot", linux_target: "godot", project_kind: ProjectKind::GodotProject },
    DesktopAdapterDefinition { id: "steam", display_name: "Steam", windows_target: "steam.exe", macos_bundle: "Steam", linux_target: "steam", project_kind: ProjectKind::Unsupported },
];

pub fn current_platform() -> HostPlatform {
    #[cfg(target_os = "windows")]
    { return HostPlatform::Windows; }
    #[cfg(target_os = "macos")]
    { return HostPlatform::MacOs; }
    #[cfg(target_os = "linux")]
    { return HostPlatform::Linux; }
    #[allow(unreachable_code)]
    HostPlatform::Linux
}

fn target_for(adapter: &DesktopAdapterDefinition, platform: HostPlatform) -> &'static str {
    match platform {
        HostPlatform::Windows => adapter.windows_target,
        HostPlatform::MacOs => adapter.macos_bundle,
        HostPlatform::Linux => adapter.linux_target,
    }
}

/// Resolves only a single catalog identifier. Paths and control characters fail closed.
pub fn find_by_target(platform: HostPlatform, target: &str) -> Option<&'static DesktopAdapterDefinition> {
    let clean = target.trim();
    if clean.is_empty()
        || clean.contains('/')
        || clean.contains('\\')
        || clean.chars().any(|character| character.is_control())
    {
        return None;
    }
    CATALOG.iter().find(|adapter| target_for(adapter, platform).eq_ignore_ascii_case(clean))
}

fn find_by_id(id: &str) -> Option<&'static DesktopAdapterDefinition> {
    CATALOG.iter().find(|adapter| adapter.id == id)
}

fn executable_exists_on_path(name: &str) -> bool {
    let Some(path_value) = env::var_os("PATH") else { return false; };
    env::split_paths(&path_value).any(|directory| {
        let candidate = directory.join(name);
        let Ok(metadata) = fs::metadata(&candidate) else { return false; };
        if !metadata.is_file() { return false; }
        #[cfg(unix)]
        {
            use std::os::unix::fs::PermissionsExt;
            metadata.permissions().mode() & 0o111 != 0
        }
        #[cfg(not(unix))]
        { true }
    })
}

fn mac_app_bundle_exists(name: &str) -> bool {
    let bundle_name = format!("{name}.app");
    let mut roots = vec![PathBuf::from("/Applications")];
    if let Some(home) = env::var_os("HOME") {
        roots.push(PathBuf::from(home).join("Applications"));
    }
    roots.iter().any(|root| root.join(&bundle_name).is_dir())
}

fn is_installed(adapter: &DesktopAdapterDefinition, platform: HostPlatform) -> bool {
    if adapter.id == "steam" && !discover_steam_roots().is_empty() {
        return true;
    }
    match platform {
        HostPlatform::Windows => executable_exists_on_path(adapter.windows_target),
        HostPlatform::MacOs => mac_app_bundle_exists(adapter.macos_bundle),
        HostPlatform::Linux => executable_exists_on_path(adapter.linux_target),
    }
}

/// Returns only known apps that can be detected using conservative OS-specific checks.
pub fn detect_installed_adapters() -> Vec<DesktopAdapterInfo> {
    let platform = current_platform();
    CATALOG
        .iter()
        .filter(|adapter| is_installed(adapter, platform))
        .map(|adapter| DesktopAdapterInfo {
            id: adapter.id,
            display_name: adapter.display_name,
            version: ADAPTER_VERSION,
        })
        .collect()
}

// Steam's text VDF manifests are read-only metadata; no game executable or launch
// options are ever loaded from these files.
const MAX_STEAM_VDF_BYTES: usize = 128 * 1024;
const MAX_STEAM_VDF_DEPTH: usize = 16;
const MAX_STEAM_VDF_ENTRIES: usize = 8_192;
const MAX_STEAM_LIBRARIES: usize = 24;
const MAX_STEAM_MANIFESTS: usize = 512;
const MAX_STEAM_DIRECTORY_ENTRIES: usize = 4_096;
const MAX_STEAM_OUTPUT_GAMES: usize = 24;

#[derive(Clone, Debug, PartialEq, Eq)]
enum SteamVdfValue {
    Scalar(String),
    Object(Vec<(String, SteamVdfValue)>),
}

#[derive(Clone, Debug, PartialEq, Eq)]
struct SteamInstalledGame {
    app_id: String,
    name: String,
}

fn skip_steam_vdf_space_and_comments(chars: &[char], cursor: &mut usize) {
    loop {
        while *cursor < chars.len() && chars[*cursor].is_whitespace() {
            *cursor += 1;
        }
        if *cursor + 1 < chars.len() && chars[*cursor] == '/' && chars[*cursor + 1] == '/' {
            *cursor += 2;
            while *cursor < chars.len() && chars[*cursor] != '\n' {
                *cursor += 1;
            }
            continue;
        }
        if *cursor + 1 < chars.len() && chars[*cursor] == '/' && chars[*cursor + 1] == '*' {
            *cursor += 2;
            while *cursor + 1 < chars.len()
                && !(chars[*cursor] == '*' && chars[*cursor + 1] == '/')
            {
                *cursor += 1;
            }
            if *cursor + 1 < chars.len() {
                *cursor += 2;
            } else {
                *cursor = chars.len();
            }
            continue;
        }
        break;
    }
}

fn parse_steam_vdf_atom(chars: &[char], cursor: &mut usize) -> Result<String, String> {
    if *cursor >= chars.len() {
        return Err("Unexpected end of Steam VDF.".to_string());
    }
    if chars[*cursor] == '"' {
        *cursor += 1;
        let mut value = String::new();
        while *cursor < chars.len() {
            let ch = chars[*cursor];
            *cursor += 1;
            match ch {
                '"' => return Ok(value),
                '\\' if *cursor < chars.len() => {
                    let escaped = chars[*cursor];
                    *cursor += 1;
                    match escaped {
                        '"' => value.push('"'),
                        '\\' => value.push('\\'),
                        'n' => value.push('\n'),
                        'r' => value.push('\r'),
                        't' => value.push('\t'),
                        other => {
                            value.push('\\');
                            value.push(other);
                        }
                    }
                }
                other => value.push(other),
            }
            if value.len() > MAX_STEAM_VDF_BYTES {
                return Err("Steam VDF value exceeds the configured limit.".to_string());
            }
        }
        return Err("Unterminated quoted Steam VDF value.".to_string());
    }

    let start = *cursor;
    while *cursor < chars.len()
        && !chars[*cursor].is_whitespace()
        && !matches!(chars[*cursor], '{' | '}' | '"')
    {
        *cursor += 1;
    }
    if *cursor == start {
        return Err("Malformed Steam VDF token.".to_string());
    }
    Ok(chars[start..*cursor].iter().collect())
}

fn parse_steam_vdf_pairs(
    chars: &[char],
    cursor: &mut usize,
    depth: usize,
    require_close: bool,
    entry_count: &mut usize,
) -> Result<Vec<(String, SteamVdfValue)>, String> {
    if depth > MAX_STEAM_VDF_DEPTH {
        return Err("Steam VDF nesting exceeds the configured limit.".to_string());
    }
    let mut entries = Vec::new();
    loop {
        skip_steam_vdf_space_and_comments(chars, cursor);
        if *cursor >= chars.len() {
            if require_close {
                return Err("Unclosed Steam VDF object.".to_string());
            }
            break;
        }
        if chars[*cursor] == '}' {
            if !require_close {
                return Err("Unexpected closing brace in Steam VDF.".to_string());
            }
            *cursor += 1;
            break;
        }

        let key = parse_steam_vdf_atom(chars, cursor)?;
        skip_steam_vdf_space_and_comments(chars, cursor);
        if *cursor >= chars.len() {
            return Err("Steam VDF key has no value.".to_string());
        }

        let value = if chars[*cursor] == '{' {
            *cursor += 1;
            SteamVdfValue::Object(parse_steam_vdf_pairs(
                chars,
                cursor,
                depth + 1,
                true,
                entry_count,
            )?)
        } else {
            SteamVdfValue::Scalar(parse_steam_vdf_atom(chars, cursor)?)
        };

        *entry_count += 1;
        if *entry_count > MAX_STEAM_VDF_ENTRIES {
            return Err("Steam VDF contains too many entries.".to_string());
        }
        entries.push((key, value));
    }
    Ok(entries)
}

fn parse_steam_vdf_document(raw: &str) -> Result<Vec<(String, SteamVdfValue)>, String> {
    if raw.as_bytes().len() > MAX_STEAM_VDF_BYTES {
        return Err("Steam VDF file exceeds the configured size limit.".to_string());
    }
    let chars: Vec<char> = raw.trim_start_matches('\u{feff}').chars().collect();
    let mut cursor = 0;
    let mut entry_count = 0;
    parse_steam_vdf_pairs(&chars, &mut cursor, 0, false, &mut entry_count)
}

fn steam_vdf_value<'a>(
    entries: &'a [(String, SteamVdfValue)],
    key: &str,
) -> Option<&'a SteamVdfValue> {
    entries.iter()
        .find(|(candidate, _)| candidate.eq_ignore_ascii_case(key))
        .map(|(_, value)| value)
}

fn steam_vdf_scalar<'a>(
    entries: &'a [(String, SteamVdfValue)],
    key: &str,
) -> Option<&'a str> {
    match steam_vdf_value(entries, key)? {
        SteamVdfValue::Scalar(value) => Some(value.as_str()),
        SteamVdfValue::Object(_) => None,
    }
}

fn steam_vdf_object<'a>(
    entries: &'a [(String, SteamVdfValue)],
    key: &str,
) -> Option<&'a [(String, SteamVdfValue)]> {
    match steam_vdf_value(entries, key)? {
        SteamVdfValue::Object(value) => Some(value.as_slice()),
        SteamVdfValue::Scalar(_) => None,
    }
}

fn read_steam_vdf_file(path: &Path) -> Result<String, String> {
    let metadata = fs::symlink_metadata(path)
        .map_err(|_| "Steam metadata file is unavailable.".to_string())?;
    if !metadata.is_file() || metadata.file_type().is_symlink() || metadata.len() > MAX_STEAM_VDF_BYTES as u64 {
        return Err("Steam metadata file is not a bounded regular file.".to_string());
    }
    let mut bytes = Vec::new();
    File::open(path)
        .and_then(|file| file.take((MAX_STEAM_VDF_BYTES + 1) as u64).read_to_end(&mut bytes))
        .map_err(|_| "Could not read Steam metadata file.".to_string())?;
    if bytes.len() > MAX_STEAM_VDF_BYTES {
        return Err("Steam metadata file exceeds the configured size limit.".to_string());
    }
    String::from_utf8(bytes).map_err(|_| "Steam metadata file is not valid UTF-8.".to_string())
}

fn steam_root_candidates() -> Vec<PathBuf> {
    let mut roots = Vec::new();
    if let Some(configured) = env::var_os("RITAV_STEAM_ROOT") {
        roots.push(PathBuf::from(configured));
    }

    #[cfg(target_os = "windows")]
    {
        if let Some(path) = env::var_os("ProgramFiles(x86)") {
            roots.push(PathBuf::from(path).join("Steam"));
        }
        if let Some(path) = env::var_os("ProgramFiles") {
            roots.push(PathBuf::from(path).join("Steam"));
        }
        if let Some(path) = env::var_os("LOCALAPPDATA") {
            roots.push(PathBuf::from(path).join("Steam"));
        }
    }
    #[cfg(target_os = "macos")]
    {
        if let Some(home) = env::var_os("HOME") {
            roots.push(PathBuf::from(home).join("Library/Application Support/Steam"));
        }
    }
    #[cfg(target_os = "linux")]
    {
        if let Some(home) = env::var_os("HOME") {
            let home = PathBuf::from(home);
            roots.push(home.join(".local/share/Steam"));
            roots.push(home.join(".steam/steam"));
            roots.push(home.join(".steam/root"));
            roots.push(home.join(".steam/debian-installation"));
            roots.push(home.join(".var/app/com.valvesoftware.Steam/.local/share/Steam"));
        }
        if let Some(data_home) = env::var_os("XDG_DATA_HOME") {
            roots.push(PathBuf::from(data_home).join("Steam"));
        }
    }
    roots
}

fn canonical_steam_library_root(path: &Path) -> Option<PathBuf> {
    let canonical = fs::canonicalize(path).ok()?;
    if !canonical.is_absolute() || !is_safe_project_directory(&canonical) {
        return None;
    }
    let steamapps = canonical.join("steamapps");
    is_safe_project_directory(&steamapps).then_some(canonical)
}

fn discover_steam_roots() -> Vec<PathBuf> {
    let mut roots = Vec::new();
    for candidate in steam_root_candidates() {
        if let Some(canonical) = canonical_steam_library_root(&candidate) {
            if !roots.contains(&canonical) {
                roots.push(canonical);
            }
        }
    }
    roots
}

fn steam_library_roots(steam_root: &Path) -> Vec<PathBuf> {
    let mut libraries = vec![steam_root.to_path_buf()];
    let library_file = steam_root.join("steamapps").join("libraryfolders.vdf");
    let raw = match read_steam_vdf_file(&library_file) {
        Ok(value) => value,
        Err(_) => return libraries,
    };
    let document = match parse_steam_vdf_document(&raw) {
        Ok(value) => value,
        Err(_) => return libraries,
    };
    let library_entries = document.iter().find_map(|(key, value)| {
        if key.eq_ignore_ascii_case("libraryfolders") {
            match value {
                SteamVdfValue::Object(entries) => Some(entries.as_slice()),
                SteamVdfValue::Scalar(_) => None,
            }
        } else {
            None
        }
    });
    let Some(library_entries) = library_entries else { return libraries; };

    for (_, value) in library_entries {
        if libraries.len() >= MAX_STEAM_LIBRARIES {
            break;
        }
        let path_value = match value {
            SteamVdfValue::Scalar(path) => Some(path.as_str()),
            SteamVdfValue::Object(fields) => steam_vdf_scalar(fields, "path"),
        };
        let Some(path_value) = path_value else { continue; };
        let normalized_path = path_value.trim();
        if normalized_path.is_empty() || normalized_path.len() > 2_048 ||
            normalized_path.chars().any(|character| character.is_control())
        {
            continue;
        }
        let candidate = Path::new(normalized_path);
        if !candidate.is_absolute() {
            continue;
        }
        if let Some(canonical) = canonical_steam_library_root(candidate) {
            if !libraries.contains(&canonical) {
                libraries.push(canonical);
            }
        }
    }
    libraries
}

fn steam_manifest_identity(path: &Path) -> Option<(String, String, String)> {
    let filename = path.file_name()?.to_str()?;
    let lower = filename.to_ascii_lowercase();
    let app_id_from_file = lower.strip_prefix("appmanifest_")?.strip_suffix(".acf")?;
    if app_id_from_file.is_empty()
        || app_id_from_file.len() > 10
        || !app_id_from_file.chars().all(|character| character.is_ascii_digit())
        || app_id_from_file.parse::<u32>().ok()? == 0
    {
        return None;
    }

    let raw = read_steam_vdf_file(path).ok()?;
    let document = parse_steam_vdf_document(&raw).ok()?;
    let app_state = document.iter().find_map(|(key, value)| {
        if key.eq_ignore_ascii_case("AppState") {
            match value {
                SteamVdfValue::Object(fields) => Some(fields.as_slice()),
                SteamVdfValue::Scalar(_) => None,
            }
        } else {
            None
        }
    })?;

    let app_id = steam_vdf_scalar(app_state, "appid")?.trim().to_string();
    let name = steam_vdf_scalar(app_state, "name")?.trim().to_string();
    let install_dir = steam_vdf_scalar(app_state, "installdir")?.trim().to_string();
    let flags = steam_vdf_scalar(app_state, "StateFlags")?.parse::<u32>().ok()?;
    if app_id != app_id_from_file
        || flags & 4 == 0
        || name.is_empty()
        || name.chars().any(|character| character.is_control())
        || install_dir.is_empty()
        || install_dir.len() > 160
        || install_dir.chars().any(|character| character.is_control())
        || install_dir.contains('/')
        || install_dir.contains('\\')
        || install_dir.contains(':')
        || Path::new(&install_dir).components().count() != 1
        || !matches!(Path::new(&install_dir).components().next(), Some(std::path::Component::Normal(_)))
    {
        return None;
    }
    Some((app_id, name, install_dir))
}

fn scan_steam_games_in_roots(steam_roots: &[PathBuf]) -> Vec<SteamInstalledGame> {
    let mut games = std::collections::BTreeMap::<String, SteamInstalledGame>::new();
    let mut scanned = 0usize;
    let mut visited_entries = 0usize;
    let mut visited_libraries = 0usize;

    for steam_root in steam_roots {
        for library_root in steam_library_roots(steam_root) {
            if visited_libraries >= MAX_STEAM_LIBRARIES {
                break;
            }
            visited_libraries += 1;
            let steamapps = library_root.join("steamapps");
            if !is_safe_project_directory(&steamapps) {
                continue;
            }
            let entries = match fs::read_dir(&steamapps) {
                Ok(value) => value,
                Err(_) => continue,
            };
            for entry in entries.flatten() {
                if scanned >= MAX_STEAM_MANIFESTS || visited_entries >= MAX_STEAM_DIRECTORY_ENTRIES {
                    break;
                }
                visited_entries += 1;
                let file_type = match entry.file_type() {
                    Ok(value) => value,
                    Err(_) => continue,
                };
                if !file_type.is_file() || file_type.is_symlink() {
                    continue;
                }
                let filename = entry.file_name();
                let filename = filename.to_string_lossy();
                if !filename.to_ascii_lowercase().starts_with("appmanifest_")
                    || !filename.to_ascii_lowercase().ends_with(".acf")
                {
                    continue;
                }
                scanned += 1;
                let Some((app_id, name, install_dir)) = steam_manifest_identity(&entry.path()) else {
                    continue;
                };
                let common_directory = steamapps.join("common");
                if !is_safe_project_directory(&common_directory) {
                    continue;
                }
                let game_directory = common_directory.join(&install_dir);
                if !is_safe_project_directory(&game_directory) {
                    continue;
                }
                games.entry(app_id.clone()).or_insert(SteamInstalledGame { app_id, name });
            }
            if scanned >= MAX_STEAM_MANIFESTS || visited_entries >= MAX_STEAM_DIRECTORY_ENTRIES || visited_libraries >= MAX_STEAM_LIBRARIES {
                break;
            }
        }
        if scanned >= MAX_STEAM_MANIFESTS || visited_entries >= MAX_STEAM_DIRECTORY_ENTRIES || visited_libraries >= MAX_STEAM_LIBRARIES {
            break;
        }
    }

    let mut result: Vec<SteamInstalledGame> = games.into_values().collect();
    result.sort_by(|left, right| left.name.to_lowercase().cmp(&right.name.to_lowercase()));
    result
}

/// Read-only Steam inventory: scans only Steam's bounded text manifests in detected libraries.
pub fn discover_steam_games() -> Result<String, String> {
    let roots = discover_steam_roots();
    if roots.is_empty() {
        return Err("Steam was not found in the standard install locations. Configure RITAV_STEAM_ROOT on the desktop host and retry.".to_string());
    }
    let games = scan_steam_games_in_roots(&roots);
    if games.is_empty() {
        return Ok("Steam was detected, but no fully installed games with a matching local game folder were found.".to_string());
    }

    let shown = games.len().min(MAX_STEAM_OUTPUT_GAMES);
    let mut output = format!(
        "Steam library scan complete: {shown} of {} installed games/apps shown.\nApp ID | Installed title",
        games.len()
    );
    for game in games.iter().take(shown) {
        let safe_name: String = game.name.chars().take(80)
            .map(|character| if character.is_control() { ' ' } else { character })
            .collect();
        output.push_str(&format!("\n{} | {}", game.app_id, safe_name));
    }
    if games.len() > shown {
        output.push_str(&format!("\n{} more entries are installed but not shown.", games.len() - shown));
    }
    Ok(output)
}

fn validate_steam_app_id(raw: &str) -> Result<String, String> {
    let value = raw.trim();
    if value.is_empty()
        || value.len() > 10
        || !value.chars().all(|character| character.is_ascii_digit())
    {
        return Err("Steam App ID must contain 1 to 10 decimal digits only.".to_string());
    }
    let numeric = value.parse::<u32>()
        .map_err(|_| "Steam App ID is outside the supported numeric range.".to_string())?;
    if numeric == 0 || value != numeric.to_string() {
        return Err("Steam App ID must be a canonical positive number.".to_string());
    }
    Ok(value.to_string())
}

/// Launches only an App ID found in the local fully-installed manifest list.
/// The OS opens Steam's registered URL handler; no game binary or shell is invoked.
pub fn launch_steam_game(raw_app_id: &str) -> Result<String, String> {
    let app_id = validate_steam_app_id(raw_app_id)?;
    let roots = discover_steam_roots();
    if roots.is_empty() {
        return Err("Steam was not detected on the paired desktop.".to_string());
    }
    let game = scan_steam_games_in_roots(&roots)
        .into_iter()
        .find(|candidate| candidate.app_id == app_id)
        .ok_or_else(|| "That App ID is not present in the paired host's fully-installed Steam library.".to_string())?;

    let steam_uri = format!("steam://run/{app_id}");
    open_steam_protocol_uri(&steam_uri)?;
    Ok(format!(
        "Steam launch request submitted for '{}' (App ID {}). The Steam protocol handler was opened; game startup is not independently verified.",
        game.name,
        game.app_id
    ))
}

/// Validates a project against canonicalized owner-approved roots and adapter-specific project types.
fn is_safe_project_directory(path: &Path) -> bool {
    fs::symlink_metadata(path)
        .map(|metadata| metadata.is_dir() && !metadata.file_type().is_symlink())
        .unwrap_or(false)
}

fn is_safe_project_file(path: &Path) -> bool {
    fs::symlink_metadata(path)
        .map(|metadata| metadata.is_file() && !metadata.file_type().is_symlink())
        .unwrap_or(false)
}

pub fn validate_project_path(
    adapter_id: &str,
    requested_path: &str,
    allowed_roots: &[PathBuf],
) -> Result<PathBuf, String> {
    let adapter = find_by_id(adapter_id)
        .ok_or_else(|| "Unknown desktop adapter.".to_string())?;
    if adapter.project_kind == ProjectKind::Unsupported {
        return Err("This desktop app does not support project-folder opening through Ritav.".to_string());
    }
    if requested_path.trim().is_empty()
        || requested_path.len() > 2_048
        || requested_path.chars().any(|character| character.is_control())
    {
        return Err("Project path is empty, too long, or contains control characters.".to_string());
    }

    let requested = Path::new(requested_path.trim());
    if !requested.is_absolute() {
        return Err("Project path must be an absolute path on the paired desktop.".to_string());
    }
    let canonical = fs::canonicalize(requested)
        .map_err(|_| "Project path does not exist or cannot be resolved.".to_string())?;

    let inside_allowed_root = allowed_roots.iter().filter_map(|root| fs::canonicalize(root).ok())
        .any(|root| root.is_dir() && canonical.starts_with(root));
    if !inside_allowed_root {
        return Err("Project path is outside RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }

    let metadata = fs::metadata(&canonical)
        .map_err(|_| "Project path cannot be inspected.".to_string())?;
    let valid_type = match adapter.project_kind {
        ProjectKind::Directory => metadata.is_dir(),
        ProjectKind::File(extensions) => {
            metadata.is_file()
                && canonical.extension()
                    .and_then(|extension| extension.to_str())
                    .map(|extension| extensions.iter().any(|allowed| extension.eq_ignore_ascii_case(allowed)))
                    .unwrap_or(false)
        }
        ProjectKind::UnrealProject => {
            metadata.is_file()
                && canonical.extension().and_then(|extension| extension.to_str())
                    .map(|extension| extension.eq_ignore_ascii_case("uproject"))
                    .unwrap_or(false)
        }
        ProjectKind::GodotProject => metadata.is_dir() && is_safe_project_file(&canonical.join("project.godot")),
        ProjectKind::UnityProject => {
            metadata.is_dir()
                && is_safe_project_directory(&canonical.join("Assets"))
                && is_safe_project_directory(&canonical.join("ProjectSettings"))
                && (
                    is_safe_project_file(&canonical.join("ProjectSettings").join("ProjectVersion.txt"))
                    || (
                        is_safe_project_directory(&canonical.join("Packages"))
                            && is_safe_project_file(&canonical.join("Packages").join("manifest.json"))
                    )
                )
        }
        ProjectKind::Unsupported => false,
    };
    if !valid_type {
        return Err("Project path does not match the selected application's supported project type.".to_string());
    }
    Ok(canonical)
}

/// Returns fixed arguments for each supported project adapter; caller input is only a validated path.
fn project_launch_arguments(adapter_id: &str, project: &Path) -> Vec<OsString> {
    let mut args = Vec::new();
    match adapter_id {
        // Isolate the requested workspace instead of reusing an unrelated editor window.
        "vscode" => args.push(OsString::from("--new-window")),
        // Godot's default command opens/runs a project; --editor explicitly opens its editor UI.
        "godot" => {
            args.push(OsString::from("--editor"));
            args.push(OsString::from("--path"));
        }
        _ => {}
    }
    args.push(project.as_os_str().to_os_string());
    args
}

fn launch_project_process(adapter: &DesktopAdapterDefinition, project: &Path) -> Result<Child, std::io::Error> {
    let args = project_launch_arguments(adapter.id, project);
    #[cfg(target_os = "windows")]
    {
        return Command::new(adapter.windows_target).args(args).spawn();
    }
    #[cfg(target_os = "macos")]
    {
        return Command::new("open")
            .args(["-a", adapter.macos_bundle, "--args"])
            .args(args)
            .spawn();
    }
    #[cfg(target_os = "linux")]
    {
        return Command::new(adapter.linux_target).args(args).spawn();
    }
    #[allow(unreachable_code)]
    Err(std::io::Error::new(std::io::ErrorKind::Unsupported, "Unsupported desktop OS"))
}


const MAX_VSCODE_INSPECTION_FILES: usize = 60;
const MAX_VSCODE_INSPECTION_DIRECTORIES: usize = 80;
const MAX_VSCODE_INSPECTION_STEPS: usize = 4_000;
const MAX_VSCODE_INSPECTION_DEPTH: usize = 5;
const MAX_VSCODE_INSPECTION_FILE_BYTES: u64 = 8 * 1024 * 1024;
const MAX_VSCODE_INSPECTION_PATH_CHARS: usize = 180;
const MAX_VSCODE_INSPECTION_OUTPUT_BYTES: usize = 7 * 1024;

fn skip_vscode_inspection_directory(name: &str) -> bool {
    let lower = name.to_ascii_lowercase();
    lower.starts_with('.') || matches!(
        lower.as_str(),
        "node_modules" | "vendor" | "target" | "build" | "dist" | "out" |
        "coverage" | ".next" | ".turbo" | ".gradle" | ".venv" | "venv" |
        "__pycache__" | ".dart_tool" | "pods" | "deriveddata" | "library" |
        "temp" | "obj" | "logs" | "usersettings" | "memorycaptures" |
        "recordings" | "builds" | "exportedproject"
    )
}

fn include_vscode_inspection_file(name: &str) -> bool {
    let lower = name.to_ascii_lowercase();
    if lower.starts_with('.')
        || lower.contains("credential")
        || lower.contains("secret")
        || lower.contains("service-account")
        || lower.contains("firebase-adminsdk")
        || matches!(
            lower.as_str(),
            ".netrc" | ".npmrc" | ".pypirc" | "id_rsa" | "id_ed25519" |
            "gradle.properties" | "local.properties" | "application.properties" | "settings.xml"
        )
        || [".pem", ".key", ".p12", ".pfx", ".jks", ".keystore"]
            .iter().any(|suffix| lower.ends_with(*suffix))
    {
        return false;
    }
    let extension = Path::new(name)
        .extension()
        .and_then(|value| value.to_str())
        .map(|value| value.to_ascii_lowercase());
    matches!(
        extension.as_deref(),
        Some(
            "rs" | "kt" | "kts" | "java" | "py" | "js" | "jsx" | "ts" | "tsx" |
            "mjs" | "cjs" | "go" | "mod" | "rb" | "php" | "swift" | "c" | "h" | "cc" |
            "cpp" | "hpp" | "cs" | "html" | "css" | "scss" | "sass" | "vue" |
            "svelte" | "json" | "jsonc" | "md" | "txt" | "yaml" | "yml" |
            "toml" | "xml" | "gradle" | "properties" | "sql" | "graphql" |
            "gql" | "sh" | "ps1" | "bat" | "cmd" | "dart" | "iml" | "sln" | "slnx" | "csproj" |
            "gd" | "gdshader" | "tscn" | "tres" | "shader" | "compute" | "hlsl" | "cginc" | "asmdef" | "asset" | "ex" | "exs" |
            "erl" | "hs" | "lua" | "tf" | "proto" | "ipynb"
        )
    ) || matches!(
        lower.as_str(),
        "dockerfile" | "makefile" | "justfile" | "license" | "readme"
    )
}

/// Traverses only regular files; symlinks, hidden folders, build/dependency trees,
/// likely credential filenames and large files are skipped. No file content is opened.
fn collect_vscode_workspace_metadata(
    project: &Path
) -> Result<(Vec<(String, u64)>, bool), String> {
    let mut pending = vec![(project.to_path_buf(), 0usize)];
    let mut visited_directories = 0usize;
    let mut scanned_entries = 0usize;
    let mut files: Vec<(String, u64)> = Vec::new();
    let mut truncated = false;

    while let Some((directory, depth)) = pending.pop() {
        if visited_directories >= MAX_VSCODE_INSPECTION_DIRECTORIES {
            truncated = true;
            break;
        }
        visited_directories += 1;

        let read_entries = fs::read_dir(&directory)
            .map_err(|_| "VS Code workspace directory could not be inspected.".to_string())?;
        let mut child_directories = Vec::new();

        for next in read_entries {
            scanned_entries += 1;
            if scanned_entries > MAX_VSCODE_INSPECTION_STEPS {
                truncated = true;
                break;
            }
            let Ok(entry) = next else { continue; };
            let Ok(kind) = entry.file_type() else { continue; };
            if kind.is_symlink() {
                continue;
            }

            let name = entry.file_name().to_string_lossy().into_owned();
            if name.is_empty() || name.chars().any(|character| character.is_control()) {
                continue;
            }

            if kind.is_dir() {
                if depth < MAX_VSCODE_INSPECTION_DEPTH &&
                    !skip_vscode_inspection_directory(&name)
                {
                    child_directories.push(entry.path());
                }
                continue;
            }
            if !kind.is_file() || !include_vscode_inspection_file(&name) {
                continue;
            }

            let Ok(metadata) = entry.metadata() else { continue; };
            if metadata.len() > MAX_VSCODE_INSPECTION_FILE_BYTES {
                continue;
            }
            let Ok(relative) = entry.path().strip_prefix(project).map(Path::to_path_buf) else {
                continue;
            };
            let relative_path = relative.components()
                .map(|part| part.as_os_str().to_string_lossy().into_owned())
                .collect::<Vec<_>>()
                .join("/");
            if relative_path.is_empty() ||
                relative_path.chars().count() > MAX_VSCODE_INSPECTION_PATH_CHARS ||
                relative_path.chars().any(|character| character.is_control())
            {
                continue;
            }

            if files.len() >= MAX_VSCODE_INSPECTION_FILES {
                truncated = true;
                break;
            }
            files.push((relative_path, metadata.len()));
        }

        child_directories.sort();
        pending.extend(child_directories.into_iter().rev().map(|path| (path, depth + 1)));
        if truncated {
            break;
        }
    }

    files.sort_by(|left, right| left.0.cmp(&right.0));
    Ok((files, truncated))
}

fn parse_project_inspection_request(raw_payload: &str) -> Result<(String, String), String> {
    if raw_payload.len() > 4_096 {
        return Err("Project inspection request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "Project inspection request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "Project inspection request must be a JSON object.".to_string())?;
    if object.len() != 2 || object.keys().any(|key| key != "adapterId" && key != "path") {
        return Err("Project inspection accepts only adapterId and path.".to_string());
    }
    let adapter_id = object.get("adapterId").and_then(serde_json::Value::as_str)
        .filter(|id| matches!(*id, "vscode" | "android-studio" | "intellij-idea" | "pycharm" | "webstorm" | "rider" | "blender" | "unity" | "godot" | "krita" | "gimp" | "inkscape" | "audacity"))
        .map(str::to_string)
        .ok_or_else(|| "Read-only verification supports VS Code, JetBrains IDEs, Blender, Unity, Godot and selected creative-document adapters only.".to_string())?;
    let path = object.get("path").and_then(serde_json::Value::as_str)
        .filter(|path| !path.trim().is_empty())
        .map(str::to_string)
        .ok_or_else(|| "Approved project workspace path is missing.".to_string())?;
    Ok((adapter_id, path))
}

fn parse_vscode_inspection_path(raw_payload: &str) -> Result<String, String> {
    let (adapter_id, path) = parse_project_inspection_request(raw_payload)?;
    if adapter_id != "vscode" {
        return Err("This compatibility parser accepts VS Code only.".to_string());
    }
    Ok(path)
}

const MAX_CREATIVE_DOCUMENT_HEADER_BYTES: u64 = 4 * 1024;

fn read_creative_document_header(path: &Path) -> Option<Vec<u8>> {
    let metadata = fs::symlink_metadata(path).ok()?;
    if !metadata.is_file() || metadata.file_type().is_symlink() {
        return None;
    }
    let file = File::open(path).ok()?;
    let opened_metadata = file.metadata().ok()?;
    if !opened_metadata.is_file() {
        return None;
    }
    let mut bytes = Vec::new();
    file.take(MAX_CREATIVE_DOCUMENT_HEADER_BYTES)
        .read_to_end(&mut bytes)
        .ok()?;
    if bytes.is_empty() {
        return None;
    }
    Some(bytes)
}

fn has_prefix(bytes: &[u8], signature: &[u8]) -> bool {
    bytes.starts_with(signature)
}

fn document_signature_summary(adapter_id: &str, path: &Path) -> &'static str {
    let Some(header) = read_creative_document_header(path) else {
        return "File header could not be checked safely";
    };
    match adapter_id {
        "blender" if has_prefix(&header, b"BLENDER") => "Blender .blend header recognized",
        "blender" => "File extension accepted; Blender header not confirmed",
        "krita" if has_prefix(&header, b"PK\x03\x04") => "Krita/OpenRaster ZIP container signature recognized",
        "krita" => "File extension accepted; Krita/OpenRaster container signature not confirmed",
        "gimp" if has_prefix(&header, b"gimp xcf ") => "GIMP XCF signature recognized",
        "gimp" => "File extension accepted; GIMP XCF signature not confirmed",
        "inkscape" if path.extension().and_then(|value| value.to_str()).map(|value| value.eq_ignore_ascii_case("svgz")).unwrap_or(false)
            && has_prefix(&header, b"\x1f\x8b") => "Compressed SVG gzip signature recognized; document was not decompressed",
        "inkscape" if String::from_utf8_lossy(&header).contains("<svg") => "SVG root marker found in bounded header",
        "inkscape" => "File extension accepted; SVG root marker not confirmed in bounded header",
        "audacity" if has_prefix(&header, b"SQLite format 3\0") => "Audacity SQLite project signature recognized",
        "audacity" if String::from_utf8_lossy(&header).contains("<audacityproject") => "Legacy Audacity project marker found in bounded header",
        "audacity" => "File extension accepted; Audacity project signature not confirmed",
        _ => "Creative document header check not defined for this adapter",
    }
}



const MAX_GODOT_PROJECT_CONFIG_BYTES: u64 = 64 * 1024;
const MAX_GODOT_PROJECT_CONFIG_LINES: usize = 4_096;
const MAX_GODOT_SCENE_BYTES: u64 = 256 * 1024;
const MAX_GODOT_SCENE_LINES: usize = 20_000;
const MAX_GODOT_EXTERNAL_RESOURCES: usize = 128;
const MAX_GODOT_RESOURCE_PATH_CHARS: usize = 512;

fn parse_godot_main_scene_setting(config: &str) -> Result<Option<String>, String> {
    let mut section = String::new();
    let mut main_scene: Option<String> = None;
    for (line_index, line) in config.lines().enumerate() {
        if line_index >= MAX_GODOT_PROJECT_CONFIG_LINES {
            return Err("Godot project.godot exceeds the bounded line limit.".to_string());
        }
        let trimmed = line.trim();
        if trimmed.is_empty() || trimmed.starts_with(';') || trimmed.starts_with('#') {
            continue;
        }
        if trimmed.starts_with('[') && trimmed.ends_with(']') {
            section = trimmed[1..trimmed.len() - 1].trim().to_string();
            continue;
        }
        if section != "application" {
            continue;
        }
        let Some((key, value)) = trimmed.split_once('=') else { continue; };
        if key.trim() != "run/main_scene" {
            continue;
        }
        if main_scene.is_some() {
            return Err("Godot project.godot has duplicate main-scene settings.".to_string());
        }
        let value = value.trim();
        let Some(quoted) = value.strip_prefix('"') else {
            return Err("Godot main-scene setting must be one quoted literal path.".to_string());
        };
        let Some(end_quote) = quoted.find('"') else {
            return Err("Godot main-scene setting has an unterminated path.".to_string());
        };
        let path = &quoted[..end_quote];
        let trailing = quoted[end_quote + 1..].trim();
        if (!trailing.is_empty() && !trailing.starts_with('#') && !trailing.starts_with(';'))
            || path.is_empty()
            || path.len() > MAX_GODOT_RESOURCE_PATH_CHARS
            || path.contains('\\')
            || path.chars().any(|character| character.is_control())
        {
            return Err("Godot main-scene setting is not a safe literal resource path.".to_string());
        }
        main_scene = Some(path.to_string());
    }
    Ok(main_scene)
}

fn resolve_godot_project_resource(project: &Path, resource: &str) -> Result<Option<PathBuf>, String> {
    if let Some(uid) = resource.strip_prefix("uid://") {
        if uid.is_empty()
            || uid.len() > 128
            || !uid.chars().all(|character| character.is_ascii_alphanumeric() || matches!(character, '_' | '-' | '.'))
        {
            return Err("Godot resource UID is malformed.".to_string());
        }
        return Ok(None);
    }

    let relative = resource.strip_prefix("res://")
        .ok_or_else(|| "Godot resource is not project-local res:// data.".to_string())?;
    if relative.is_empty()
        || relative.len() > MAX_GODOT_RESOURCE_PATH_CHARS
        || relative.contains('\\')
        || relative.contains('%')
        || relative.contains(':')
        || relative.contains('?')
        || relative.contains('#')
        || relative.chars().any(|character| character.is_control())
    {
        return Err("Godot resource path contains unsupported characters.".to_string());
    }
    let components: Vec<&str> = relative.split('/').collect();
    if components.is_empty() || components.iter().any(|part| {
        part.is_empty() || *part == "." || *part == ".." || part.starts_with('.')
    }) {
        return Err("Godot resource path contains hidden or traversal components.".to_string());
    }

    let canonical_project = fs::canonicalize(project)
        .map_err(|_| "Godot project root could not be resolved.".to_string())?;
    let mut candidate = canonical_project.clone();
    for (index, component) in components.iter().enumerate() {
        candidate.push(component);
        let metadata = fs::symlink_metadata(&candidate)
            .map_err(|_| "Godot project resource is missing or inaccessible.".to_string())?;
        if metadata.file_type().is_symlink() {
            return Err("Godot project resource path contains a symlink.".to_string());
        }
        let is_last = index + 1 == components.len();
        if (is_last && !metadata.is_file()) || (!is_last && !metadata.is_dir()) {
            return Err("Godot project resource path does not resolve to a regular file.".to_string());
        }
    }
    let canonical = fs::canonicalize(&candidate)
        .map_err(|_| "Godot project resource could not be canonicalized.".to_string())?;
    if !canonical.starts_with(&canonical_project) {
        return Err("Godot project resource resolves outside the approved project.".to_string());
    }
    Ok(Some(canonical))
}

fn godot_scene_path_attribute(line: &str) -> Option<&str> {
    let start = line.find("path=")?;
    let quoted = line[start + "path=".len()..].trim_start().strip_prefix('"')?;
    let end = quoted.find('"')?;
    Some(&quoted[..end])
}

/// Bounded static inspection of the configured Godot main scene. Never reads scripts,
/// invokes Godot, executes project code or returns scene text.
fn inspect_godot_scene_summary(project: &Path) -> String {
    let config_path = project.join("project.godot");
    if !is_safe_project_file(&config_path) {
        return "Godot scene verification: project.godot is missing, unsafe or not a regular file.".to_string();
    }
    let config_bytes = match read_vscode_file_bounded(
        &config_path, MAX_GODOT_PROJECT_CONFIG_BYTES, "Godot project.godot"
    ) {
        Ok(bytes) => bytes,
        Err(_) => return "Godot scene verification: project.godot exceeded the bounded read policy.".to_string(),
    };
    let config = match String::from_utf8(config_bytes) {
        Ok(value) => value,
        Err(_) => return "Godot scene verification: project.godot is not valid UTF-8.".to_string(),
    };
    let main_scene = match parse_godot_main_scene_setting(&config) {
        Ok(Some(path)) => path,
        Ok(None) => return "Godot scene verification: no [application] run/main_scene setting was found.".to_string(),
        Err(_) => return "Godot scene verification: run/main_scene could not be interpreted safely.".to_string(),
    };

    let scene_path = match resolve_godot_project_resource(project, &main_scene) {
        Ok(Some(path)) => path,
        Ok(None) => return "Godot scene verification: the configured main scene uses a UID; filesystem resolution was not attempted.".to_string(),
        Err(_) => return "Godot scene verification: the configured main scene is missing or its path was rejected.".to_string(),
    };
    if scene_path.extension().and_then(|value| value.to_str())
        .map(|extension| extension.eq_ignore_ascii_case("scn")) == Some(true)
    {
        return "Godot scene verification: the configured binary .scn file exists inside the approved project; binary scene content was not inspected.".to_string();
    }
    if scene_path.extension().and_then(|value| value.to_str())
        .map(|extension| extension.eq_ignore_ascii_case("tscn")) != Some(true)
    {
        return "Godot scene verification: the configured main-scene file exists, but only text .tscn files are eligible for static inspection.".to_string();
    }

    let scene_bytes = match read_vscode_file_bounded(
        &scene_path, MAX_GODOT_SCENE_BYTES, "Godot main scene"
    ) {
        Ok(bytes) => bytes,
        Err(_) => return "Godot scene verification: the main .tscn file exceeded the bounded read policy.".to_string(),
    };
    let scene = match String::from_utf8(scene_bytes) {
        Ok(value) => value,
        Err(_) => return "Godot scene verification: the main .tscn file is not valid UTF-8.".to_string(),
    };
    if scene.chars().any(|character| {
        character == '\0' || (character.is_control() && character != '\n' && character != '\r' && character != '\t')
    }) {
        return "Godot scene verification: the main .tscn file contains unsupported control characters.".to_string();
    }

    let mut has_scene_header = false;
    let mut saw_first_content_line = false;
    let mut node_sections = 0usize;
    let mut sub_resource_sections = 0usize;
    let mut external_resources = 0usize;
    let mut verified_resources = 0usize;
    let mut uid_only_resources = 0usize;
    let mut rejected_resources = 0usize;
    let mut truncated = false;
    for (line_index, line) in scene.lines().enumerate() {
        if line_index >= MAX_GODOT_SCENE_LINES {
            truncated = true;
            break;
        }
        let trimmed = line.trim();
        if trimmed.is_empty() || trimmed.starts_with(';') || trimmed.starts_with('#') {
            continue;
        }
        if !saw_first_content_line {
            saw_first_content_line = true;
            has_scene_header = trimmed.starts_with("[gd_scene") && trimmed.ends_with(']');
        }
        if trimmed.starts_with("[node ") || trimmed == "[node]" {
            node_sections = node_sections.saturating_add(1);
        } else if trimmed.starts_with("[sub_resource ") {
            sub_resource_sections = sub_resource_sections.saturating_add(1);
        } else if trimmed.starts_with("[ext_resource ") {
            if external_resources >= MAX_GODOT_EXTERNAL_RESOURCES {
                truncated = true;
                break;
            }
            external_resources += 1;
            match godot_scene_path_attribute(trimmed) {
                Some(path) => match resolve_godot_project_resource(project, path) {
                    Ok(Some(_)) => verified_resources += 1,
                    Ok(None) => uid_only_resources += 1,
                    Err(_) => rejected_resources += 1,
                },
                None => rejected_resources += 1,
            }
        }
    }
    if !has_scene_header {
        return "Godot scene verification: the configured .tscn file does not start with a recognized [gd_scene] header.".to_string();
    }
    let truncation_note = if truncated { "; bounded scan stopped at its configured limit" } else { "" };
    format!(
        "Godot scene verification: main scene {main_scene}; node sections={node_sections}; sub-resource sections={sub_resource_sections}; external resources: {verified_resources} verified, {uid_only_resources} UID-only (not resolved), {rejected_resources} rejected/missing{truncation_note}. Static inspection only; script contents were not read and no project code was executed."
    )
}

const MAX_NODE_PACKAGE_MANIFESTS: usize = 3;

/// Reads only small package.json files inside an approved IDE workspace.
/// It reports syntax, counts and fixed framework labels; manifest values and scripts are never returned or executed.
fn inspect_node_package_manifests(
    project: &Path,
    files: &[(String, u64)]
) -> Option<String> {
    let package_paths: Vec<&(String, u64)> = files.iter().filter(|(relative_path, _)| {
        Path::new(relative_path).file_name()
            .and_then(|name| name.to_str())
            .map(|name| name.eq_ignore_ascii_case("package.json"))
            .unwrap_or(false)
    }).collect();
    if package_paths.is_empty() {
        return None;
    }

    let mut output = String::from("Node.js package manifest checks (read-only):\n");
    for (relative_path, listed_size) in package_paths.iter().take(MAX_NODE_PACKAGE_MANIFESTS) {
        if *listed_size > MAX_VSCODE_FILE_READ_BYTES {
            output.push_str(&format!("{relative_path}: skipped (over the 16 KiB manifest limit).\n"));
            continue;
        }
        let resolved = match resolve_vscode_file_path(project, relative_path) {
            Ok(path) => path,
            Err(_) => {
                output.push_str(&format!("{relative_path}: skipped (path failed safe resolution).\n"));
                continue;
            }
        };
        let bytes = match read_vscode_file_bounded(
            &resolved,
            MAX_VSCODE_FILE_READ_BYTES,
            "Node.js package manifest"
        ) {
            Ok(bytes) => bytes,
            Err(_) => {
                output.push_str(&format!("{relative_path}: skipped (bounded read failed).\n"));
                continue;
            }
        };
        let content = match String::from_utf8(bytes) {
            Ok(content) if !content.chars().any(|character| {
                character == '\0' || (character.is_control() && character != '\n' && character != '\r' && character != '\t')
            }) => content,
            _ => {
                output.push_str(&format!("{relative_path}: skipped (not safe UTF-8 text).\n"));
                continue;
            }
        };
        let manifest: serde_json::Value = match serde_json::from_str(&content) {
            Ok(value) => value,
            Err(_) => {
                output.push_str(&format!("{relative_path}: invalid JSON; manifest contents withheld.\n"));
                continue;
            }
        };
        let Some(object) = manifest.as_object() else {
            output.push_str(&format!("{relative_path}: JSON root must be an object; contents withheld.\n"));
            continue;
        };

        let mut dependency_names = std::collections::BTreeSet::new();
        let mut invalid_section = false;
        for section in ["dependencies", "devDependencies", "peerDependencies", "optionalDependencies"] {
            match object.get(section) {
                Some(serde_json::Value::Object(values)) => {
                    for name in values.keys() {
                        dependency_names.insert(name.to_ascii_lowercase());
                    }
                }
                Some(_) => invalid_section = true,
                None => {}
            }
        }
        let script_count = match object.get("scripts") {
            Some(serde_json::Value::Object(values)) => values.len(),
            Some(_) => invalid_section = true,
            None => 0,
        };
        if invalid_section {
            output.push_str(&format!("{relative_path}: JSON parsed, but dependency/script sections have an unexpected shape; contents withheld.\n"));
            continue;
        }

        let has = |name: &str| dependency_names.contains(name);
        let mut frameworks = std::collections::BTreeSet::new();
        if has("react") || has("react-dom") { frameworks.insert("React"); }
        if has("next") { frameworks.insert("Next.js"); }
        if has("vue") { frameworks.insert("Vue"); }
        if has("nuxt") { frameworks.insert("Nuxt"); }
        if has("svelte") || has("@sveltejs/kit") { frameworks.insert("Svelte"); }
        if has("@angular/core") { frameworks.insert("Angular"); }
        if has("express") { frameworks.insert("Express"); }
        if has("@nestjs/core") { frameworks.insert("NestJS"); }
        if has("vite") { frameworks.insert("Vite"); }
        if has("typescript") { frameworks.insert("TypeScript"); }
        if has("expo") { frameworks.insert("Expo"); }
        if has("react-native") { frameworks.insert("React Native"); }
        if has("electron") { frameworks.insert("Electron"); }
        if has("astro") { frameworks.insert("Astro"); }
        if has("@remix-run/react") { frameworks.insert("Remix"); }
        if has("solid-js") { frameworks.insert("SolidJS"); }
        let framework_summary = if frameworks.is_empty() {
            "none recognized".to_string()
        } else {
            frameworks.into_iter().collect::<Vec<_>>().join(", ")
        };
        output.push_str(&format!(
            "{relative_path}: valid JSON • {} dependency name(s) • {script_count} script entry(s) • frameworks: {framework_summary}. Values and script bodies were not returned or executed.\n",
            dependency_names.len()
        ));
    }
    if package_paths.len() > MAX_NODE_PACKAGE_MANIFESTS {
        output.push_str(&format!(
            "{} additional package.json file(s) omitted by the {}-manifest cap.\n",
            package_paths.len() - MAX_NODE_PACKAGE_MANIFESTS,
            MAX_NODE_PACKAGE_MANIFESTS
        ));
    }
    Some(output)
}


const MAX_PYTHON_REQUIREMENT_FILES: usize = 3;

fn normalize_python_requirement_name(raw: &str) -> String {
    let mut normalized = String::new();
    for character in raw.chars() {
        if matches!(character, '-' | '_' | '.') {
            if !normalized.is_empty() && !normalized.ends_with('-') {
                normalized.push('-');
            }
        } else {
            normalized.push(character.to_ascii_lowercase());
        }
    }
    normalized.trim_end_matches('-').to_string()
}

/// Extracts a PEP 508-style leading distribution name only; options, paths and bare URLs are ignored.
fn parse_python_requirement_name(line: &str) -> Option<String> {
    let clean = line.trim();
    if clean.is_empty() || clean.starts_with('#') || clean.starts_with('-') {
        return None;
    }
    let end = clean.char_indices()
        .find(|(_, character)| !(character.is_ascii_alphanumeric() || matches!(*character, '.' | '-' | '_')))
        .map(|(index, _)| index)
        .unwrap_or(clean.len());
    if end == 0 || !clean.as_bytes()[0].is_ascii_alphanumeric() {
        return None;
    }
    let suffix = clean[end..].trim_start();
    if !suffix.is_empty()
        && !suffix.starts_with('[')
        && !suffix.starts_with('=')
        && !suffix.starts_with('<')
        && !suffix.starts_with('>')
        && !suffix.starts_with('!')
        && !suffix.starts_with('~')
        && !suffix.starts_with(';')
        && !suffix.starts_with('#')
    {
        return None;
    }
    if suffix.starts_with('[') {
        let Some(close) = suffix.find(']') else { return None; };
        let after_extras = suffix[close + 1..].trim_start();
        if !after_extras.is_empty()
            && !after_extras.starts_with('=')
            && !after_extras.starts_with('<')
            && !after_extras.starts_with('>')
            && !after_extras.starts_with('!')
            && !after_extras.starts_with('~')
            && !after_extras.starts_with(';')
            && !after_extras.starts_with('#')
        {
            return None;
        }
    }
    let normalized = normalize_python_requirement_name(&clean[..end]);
    if normalized.is_empty() { None } else { Some(normalized) }
}

/// Reads at most three small requirements*.txt files inside the approved workspace.
/// Only fixed labels and counts are returned; raw lines, versions, URLs and credentials are never returned.
fn inspect_python_requirements_files(
    project: &Path,
    files: &[(String, u64)]
) -> Option<String> {
    let requirement_paths: Vec<&(String, u64)> = files.iter().filter(|(relative_path, _)| {
        Path::new(relative_path).file_name()
            .and_then(|name| name.to_str())
            .map(|name| {
                let lower = name.to_ascii_lowercase();
                lower.starts_with("requirements") && lower.ends_with(".txt")
            })
            .unwrap_or(false)
    }).collect();
    if requirement_paths.is_empty() {
        return None;
    }

    let mut output = String::from("Python requirements checks (read-only):\n");
    for (relative_path, listed_size) in requirement_paths.iter().take(MAX_PYTHON_REQUIREMENT_FILES) {
        if *listed_size > MAX_VSCODE_FILE_READ_BYTES {
            output.push_str(&format!("{relative_path}: skipped (over the 16 KiB file limit).\n"));
            continue;
        }
        let resolved = match resolve_vscode_file_path(project, relative_path) {
            Ok(path) => path,
            Err(_) => {
                output.push_str(&format!("{relative_path}: skipped (path failed safe resolution).\n"));
                continue;
            }
        };
        let bytes = match read_vscode_file_bounded(
            &resolved,
            MAX_VSCODE_FILE_READ_BYTES,
            "Python requirements file"
        ) {
            Ok(bytes) => bytes,
            Err(_) => {
                output.push_str(&format!("{relative_path}: skipped (bounded read failed).\n"));
                continue;
            }
        };
        let content = match String::from_utf8(bytes) {
            Ok(content) if !content.chars().any(|character| {
                character == '\0' || (character.is_control() && character != '\n' && character != '\r' && character != '\t')
            }) => content,
            _ => {
                output.push_str(&format!("{relative_path}: skipped (not safe UTF-8 text).\n"));
                continue;
            }
        };
        if contains_vscode_secret_marker(&content) {
            output.push_str(&format!("{relative_path}: skipped (sensitive token pattern detected).\n"));
            continue;
        }

        let mut package_names = std::collections::BTreeSet::new();
        let mut scanned_lines = 0usize;
        let mut truncated = false;
        for line in content.lines() {
            scanned_lines += 1;
            if scanned_lines > 512 {
                truncated = true;
                break;
            }
            if let Some(name) = parse_python_requirement_name(line) {
                package_names.insert(name);
            }
        }

        let mut recognized = std::collections::BTreeSet::new();
        let labels = [
            ("django", "Django"),
            ("flask", "Flask"),
            ("fastapi", "FastAPI"),
            ("starlette", "Starlette"),
            ("streamlit", "Streamlit"),
            ("gradio", "Gradio"),
            ("dash", "Plotly Dash"),
            ("sanic", "Sanic"),
            ("tornado", "Tornado"),
            ("celery", "Celery"),
            ("sqlalchemy", "SQLAlchemy"),
            ("pydantic", "Pydantic"),
            ("pytest", "pytest"),
            ("numpy", "NumPy"),
            ("pandas", "pandas"),
            ("scipy", "SciPy"),
            ("torch", "PyTorch"),
            ("tensorflow", "TensorFlow"),
            ("scikit-learn", "scikit-learn"),
            ("jupyter", "Jupyter"),
            ("jupyterlab", "JupyterLab"),
            ("transformers", "Hugging Face Transformers"),
            ("langchain", "LangChain"),
            ("opencv-python", "OpenCV"),
            ("pillow", "Pillow")
        ];
        for (package, label) in labels {
            if package_names.contains(package) {
                recognized.insert(label);
            }
        }
        let recognized_summary = if recognized.is_empty() {
            "none recognized".to_string()
        } else {
            recognized.into_iter().collect::<Vec<_>>().join(", ")
        };
        let truncation_note = if truncated { " • line scan capped at 512" } else { "" };
        output.push_str(&format!(
            "{relative_path}: {} package declaration(s) recognized • Python tools/frameworks: {recognized_summary}{truncation_note}. Raw requirements, versions, URLs and option values were not returned.\n",
            package_names.len()
        ));
    }
    if requirement_paths.len() > MAX_PYTHON_REQUIREMENT_FILES {
        output.push_str(&format!(
            "{} additional requirements file(s) omitted by the {}-file cap.\n",
            requirement_paths.len() - MAX_PYTHON_REQUIREMENT_FILES,
            MAX_PYTHON_REQUIREMENT_FILES
        ));
    }
    Some(output)
}


const MAX_PYPROJECT_FILES: usize = 3;

fn strip_toml_comment(line: &str) -> &str {
    let mut quote: Option<char> = None;
    let mut escaped = false;
    for (index, character) in line.char_indices() {
        if let Some(delimiter) = quote {
            if delimiter == '"' && escaped {
                escaped = false;
            } else if delimiter == '"' && character == '\\' {
                escaped = true;
            } else if character == delimiter {
                quote = None;
            }
        } else if character == '"' || character == '\'' {
            quote = Some(character);
        } else if character == '#' {
            return &line[..index];
        }
    }
    line
}

/// Parses only TOML arrays consisting of single-line basic/literal strings.
/// Multiline strings, nested values and non-string values deliberately fail closed.
fn parse_toml_dependency_array(
    lines: &[&str],
    start_line: usize,
    first_line_remainder: &str
) -> Result<(Vec<String>, usize), ()> {
    let mut values = Vec::new();
    let mut have_value = false;
    let mut after_comma = false;
    for line_index in start_line..lines.len().min(512) {
        let line = if line_index == start_line {
            first_line_remainder
        } else {
            lines[line_index]
        };
        let mut characters = line.char_indices().peekable();
        while let Some((_, character)) = characters.next() {
            if character.is_whitespace() {
                continue;
            }
            if character == '#' {
                break;
            }
            if character == ']' {
                let trailing: String = characters.map(|(_, item)| item).collect();
                let trailing = trailing.trim_start();
                if !trailing.is_empty() && !trailing.starts_with('#') {
                    return Err(());
                }
                return Ok((values, line_index));
            }
            if character == ',' {
                if !have_value || after_comma {
                    return Err(());
                }
                after_comma = true;
                continue;
            }
            if character != '"' && character != '\'' {
                return Err(());
            }
            if have_value && !after_comma {
                return Err(());
            }
            let delimiter = character;
            let mut value = String::new();
            let mut closed = false;
            while let Some((_, item)) = characters.next() {
                if item == delimiter {
                    closed = true;
                    break;
                }
                if item == '\\' || item == '\0' || item.is_control() {
                    return Err(());
                }
                value.push(item);
            }
            if !closed {
                return Err(());
            }
            if let Some((_, next)) = characters.peek() {
                if !next.is_whitespace() && *next != ',' && *next != ']' && *next != '#' {
                    return Err(());
                }
            }
            values.push(value);
            have_value = true;
            after_comma = false;
        }
    }
    Err(())
}

/// Reads only PEP 621 dependency arrays from [project] and
/// [project.optional-dependencies]. This is a constrained TOML subset parser, not a full TOML validator.
fn parse_pep621_dependency_arrays(content: &str) -> Result<(std::collections::BTreeSet<String>, usize), ()> {
    let lines: Vec<&str> = content.lines().take(513).collect();
    if lines.len() > 512 {
        return Err(());
    }
    let mut section = "";
    let mut project_dependencies_seen = false;
    let mut package_names = std::collections::BTreeSet::new();
    let mut declaration_count = 0usize;
    let mut index = 0usize;

    while index < lines.len() {
        let clean = strip_toml_comment(lines[index]).trim();
        if clean.is_empty() {
            index += 1;
            continue;
        }
        if clean.starts_with('[') && clean.ends_with(']') {
            section = match clean {
                "[project]" => "project",
                "[project.optional-dependencies]" => "optional",
                _ => "",
            };
            index += 1;
            continue;
        }

        let relevant = section == "optional" || (section == "project" && clean.starts_with("dependencies"));
        if !relevant {
            index += 1;
            continue;
        }
        let Some((key, value)) = clean.split_once('=') else {
            index += 1;
            continue;
        };
        let key = key.trim();
        let is_target = if section == "project" {
            key == "dependencies"
        } else {
            !key.is_empty()
        };
        if !is_target {
            index += 1;
            continue;
        }
        if section == "project" {
            if project_dependencies_seen {
                return Err(());
            }
            project_dependencies_seen = true;
        }
        let value = value.trim_start();
        let Some(remainder) = value.strip_prefix('[') else {
            return Err(());
        };
        let (entries, end_line) = parse_toml_dependency_array(&lines, index, remainder)?;
        for entry in entries {
            if let Some(name) = parse_python_requirement_name(&entry) {
                package_names.insert(name);
                declaration_count = declaration_count.saturating_add(1);
            }
        }
        index = end_line.saturating_add(1);
    }
    Ok((package_names, declaration_count))
}

fn inspect_pyproject_files(project: &Path, files: &[(String, u64)]) -> Option<String> {
    let paths: Vec<&(String, u64)> = files.iter().filter(|(relative_path, _)| {
        Path::new(relative_path).file_name()
            .and_then(|name| name.to_str())
            .map(|name| name.eq_ignore_ascii_case("pyproject.toml"))
            .unwrap_or(false)
    }).collect();
    if paths.is_empty() {
        return None;
    }

    let mut output = String::from("Python pyproject.toml checks (read-only, PEP 621 dependency subset):\n");
    for (relative_path, listed_size) in paths.iter().take(MAX_PYPROJECT_FILES) {
        if *listed_size > MAX_VSCODE_FILE_READ_BYTES {
            output.push_str(&format!("{relative_path}: skipped (over the 16 KiB file limit).\n"));
            continue;
        }
        let resolved = match resolve_vscode_file_path(project, relative_path) {
            Ok(path) => path,
            Err(_) => {
                output.push_str(&format!("{relative_path}: skipped (path failed safe resolution).\n"));
                continue;
            }
        };
        let bytes = match read_vscode_file_bounded(&resolved, MAX_VSCODE_FILE_READ_BYTES, "Python project manifest") {
            Ok(bytes) => bytes,
            Err(_) => {
                output.push_str(&format!("{relative_path}: skipped (bounded read failed).\n"));
                continue;
            }
        };
        let content = match String::from_utf8(bytes) {
            Ok(content) if !content.chars().any(|character| {
                character == '\0' || (character.is_control() && character != '\n' && character != '\r' && character != '\t')
            }) => content,
            _ => {
                output.push_str(&format!("{relative_path}: skipped (not safe UTF-8 text).\n"));
                continue;
            }
        };
        if contains_vscode_secret_marker(&content) {
            output.push_str(&format!("{relative_path}: skipped (sensitive token pattern detected).\n"));
            continue;
        }
        let (package_names, declaration_count) = match parse_pep621_dependency_arrays(&content) {
            Ok(parsed) => parsed,
            Err(_) => {
                output.push_str(&format!("{relative_path}: unsupported or malformed PEP 621 dependency-array syntax; contents withheld.\n"));
                continue;
            }
        };
        let mut recognized = std::collections::BTreeSet::new();
        let labels = [
            ("django", "Django"), ("flask", "Flask"), ("fastapi", "FastAPI"),
            ("starlette", "Starlette"), ("streamlit", "Streamlit"), ("gradio", "Gradio"),
            ("dash", "Plotly Dash"), ("sanic", "Sanic"), ("tornado", "Tornado"),
            ("celery", "Celery"), ("sqlalchemy", "SQLAlchemy"), ("pydantic", "Pydantic"),
            ("pytest", "pytest"), ("numpy", "NumPy"), ("pandas", "pandas"),
            ("scipy", "SciPy"), ("torch", "PyTorch"), ("tensorflow", "TensorFlow"),
            ("scikit-learn", "scikit-learn"), ("jupyter", "Jupyter"),
            ("jupyterlab", "JupyterLab"), ("transformers", "Hugging Face Transformers"),
            ("langchain", "LangChain"), ("opencv-python", "OpenCV"), ("pillow", "Pillow")
        ];
        for (package, label) in labels {
            if package_names.contains(package) {
                recognized.insert(label);
            }
        }
        let summary = if recognized.is_empty() {
            "none recognized".to_string()
        } else {
            recognized.into_iter().collect::<Vec<_>>().join(", ")
        };
        output.push_str(&format!(
            "{relative_path}: {declaration_count} PEP 621 dependency declaration(s) • Python tools/frameworks: {summary}. Package names, versions and dependency strings were not returned.\n"
        ));
    }
    if paths.len() > MAX_PYPROJECT_FILES {
        output.push_str(&format!("{} additional pyproject.toml file(s) omitted by the {}-file cap.\n", paths.len() - MAX_PYPROJECT_FILES, MAX_PYPROJECT_FILES));
    }
    Some(output)
}


const MAX_GO_MOD_FILES: usize = 3;

fn parse_go_module_requirements(content: &str) -> Result<(bool, usize, std::collections::BTreeSet<String>), ()> {
    let lines: Vec<&str> = content.lines().take(513).collect();
    if lines.len() > 512 {
        return Err(());
    }
    let mut saw_module = false;
    let mut require_block = false;
    let mut declaration_count = 0usize;
    let mut recognized_modules = std::collections::BTreeSet::new();

    for raw_line in lines {
        let line = raw_line.split("//").next().unwrap_or("").trim();
        if line.is_empty() {
            continue;
        }
        if require_block {
            if line == ")" {
                require_block = false;
                continue;
            }
            if line.starts_with("require ") {
                return Err(());
            }
            let fields: Vec<&str> = line.split_whitespace().collect();
            if fields.len() != 2 || !fields[1].starts_with('v') {
                return Err(());
            }
            if !is_safe_go_module_path(fields[0]) {
                return Err(());
            }
            declaration_count = declaration_count.saturating_add(1);
            if let Some(label) = go_module_label(fields[0]) {
                recognized_modules.insert(label);
            }
            continue;
        }

        if let Some(rest) = line.strip_prefix("module ") {
            let fields: Vec<&str> = rest.split_whitespace().collect();
            if fields.len() != 1 || !is_safe_go_module_path(fields[0]) || saw_module {
                return Err(());
            }
            saw_module = true;
            continue;
        }
        if line == "require (" {
            if require_block {
                return Err(());
            }
            require_block = true;
            continue;
        }
        if let Some(rest) = line.strip_prefix("require ") {
            let fields: Vec<&str> = rest.split_whitespace().collect();
            if fields.len() != 2 || !fields[1].starts_with('v') || !is_safe_go_module_path(fields[0]) {
                return Err(());
            }
            declaration_count = declaration_count.saturating_add(1);
            if let Some(label) = go_module_label(fields[0]) {
                recognized_modules.insert(label);
            }
        }
    }
    if require_block {
        return Err(());
    }
    Ok((saw_module, declaration_count, recognized_modules))
}

fn is_safe_go_module_path(path: &str) -> bool {
    if path.is_empty()
        || path.len() > 512
        || path.starts_with('/')
        || path.ends_with('/')
        || path.contains('\\')
        || path.contains("..")
        || path.chars().any(|character| character.is_control() || character.is_whitespace())
    {
        return false;
    }
    let Some((host, _)) = path.split_once('/') else {
        return false;
    };
    host.contains('.') && !host.starts_with('.') && !host.ends_with('.')
}

fn go_module_label(module_path: &str) -> Option<&'static str> {
    const KNOWN: &[(&str, &str)] = &[
        ("github.com/gin-gonic/gin", "Gin"),
        ("github.com/labstack/echo", "Echo"),
        ("github.com/gofiber/fiber", "Fiber"),
        ("github.com/go-chi/chi", "Chi"),
        ("github.com/gorilla/mux", "Gorilla Mux"),
        ("google.golang.org/grpc", "gRPC"),
        ("google.golang.org/protobuf", "Protocol Buffers"),
        ("gorm.io/gorm", "GORM"),
        ("entgo.io/ent", "Ent"),
        ("github.com/jackc/pgx", "pgx"),
        ("github.com/lib/pq", "PostgreSQL driver"),
        ("github.com/stretchr/testify", "Testify"),
        ("github.com/spf13/cobra", "Cobra"),
        ("github.com/redis/go-redis", "Redis client"),
        ("github.com/prometheus/client_golang", "Prometheus client"),
        ("github.com/aws/aws-sdk-go-v2", "AWS SDK for Go"),
        ("go.uber.org/zap", "Zap"),
        ("go.uber.org/fx", "Fx"),
        ("github.com/valyala/fasthttp", "fasthttp"),
    ];
    KNOWN.iter().find_map(|(known, label)| {
        (module_path == *known || module_path.strip_prefix(known)
            .map(|suffix| suffix.starts_with("/"))
            .unwrap_or(false))
            .then_some(*label)
    })
}

fn inspect_go_mod_files(project: &Path, files: &[(String, u64)]) -> Option<String> {
    let paths: Vec<&(String, u64)> = files.iter().filter(|(relative_path, _)| {
        Path::new(relative_path).file_name()
            .and_then(|name| name.to_str())
            .map(|name| name.eq_ignore_ascii_case("go.mod"))
            .unwrap_or(false)
    }).collect();
    if paths.is_empty() {
        return None;
    }

    let mut output = String::from("Go module checks (read-only):\n");
    for (relative_path, listed_size) in paths.iter().take(MAX_GO_MOD_FILES) {
        if *listed_size > MAX_VSCODE_FILE_READ_BYTES {
            output.push_str(&format!("{relative_path}: skipped (over the 16 KiB file limit).\n"));
            continue;
        }
        let resolved = match resolve_vscode_file_path(project, relative_path) {
            Ok(path) => path,
            Err(_) => {
                output.push_str(&format!("{relative_path}: skipped (path failed safe resolution).\n"));
                continue;
            }
        };
        let bytes = match read_vscode_file_bounded(&resolved, MAX_VSCODE_FILE_READ_BYTES, "Go module manifest") {
            Ok(bytes) => bytes,
            Err(_) => {
                output.push_str(&format!("{relative_path}: skipped (bounded read failed).\n"));
                continue;
            }
        };
        let content = match String::from_utf8(bytes) {
            Ok(content) if !content.chars().any(|character| {
                character == '\0' || (character.is_control() && character != '\n' && character != '\r' && character != '\t')
            }) => content,
            _ => {
                output.push_str(&format!("{relative_path}: skipped (not safe UTF-8 text).\n"));
                continue;
            }
        };
        if contains_vscode_secret_marker(&content) {
            output.push_str(&format!("{relative_path}: skipped (sensitive token pattern detected).\n"));
            continue;
        }
        let (has_module, declaration_count, recognized) = match parse_go_module_requirements(&content) {
            Ok(parsed) => parsed,
            Err(_) => {
                output.push_str(&format!("{relative_path}: unsupported or malformed go.mod syntax; contents withheld.\n"));
                continue;
            }
        };
        let summary = if recognized.is_empty() {
            "none recognized".to_string()
        } else {
            recognized.into_iter().collect::<Vec<_>>().join(", ")
        };
        output.push_str(&format!(
            "{relative_path}: module directive {}; {declaration_count} require declaration(s) • Go libraries: {summary}. Module paths and versions were not returned.\n",
            if has_module { "present" } else { "not found" }
        ));
    }
    if paths.len() > MAX_GO_MOD_FILES {
        output.push_str(&format!("{} additional go.mod file(s) omitted by the {}-file cap.\n", paths.len() - MAX_GO_MOD_FILES, MAX_GO_MOD_FILES));
    }
    Some(output)
}


const MAX_CARGO_MANIFEST_FILES: usize = 3;
fn parse_cargo_toml_string(value:&str)->Result<&str,()>{
 let value=value.trim();if value.len()<2{return Err(());}let bytes=value.as_bytes();let quote=bytes[0];
 if (quote!=b'"'&&quote!=b'\'')||bytes[bytes.len()-1]!=quote{return Err(());}
 let inner=&value[1..value.len()-1];
 if inner.is_empty()||inner.len()>256||inner.chars().any(|c|c=='\\'||c=='"'||c=='\''||c=='\0'||c.is_control()){return Err(());}Ok(inner)
}
fn parse_cargo_package_name(raw:&str)->Result<String,()>{
 let candidate=raw.trim();let name=if candidate.starts_with('"')||candidate.starts_with('\''){parse_cargo_toml_string(candidate)?}else{candidate};
 if name.is_empty()||name.len()>128||!name.bytes().all(|b|b.is_ascii_alphanumeric()||b==b'-'||b==b'_'){return Err(());}
 Ok(name.to_ascii_lowercase().replace('_',"-"))
}
fn parse_cargo_version_requirement(raw:&str)->Result<(),()>{
 let version=parse_cargo_toml_string(raw)?;
 if !version.chars().all(|c|c.is_ascii_alphanumeric()||matches!(c,'.'|'*'|'^'|'~'|'<'|'>'|'='|'!'|'+'|','|' '|'-'|'_')){return Err(());}Ok(())
}
fn split_cargo_inline_table_fields(input:&str)->Result<Vec<&str>,()>{
 let mut fields=Vec::new();let mut start=0usize;let mut quote:Option<char>=None;let mut depth=0usize;
 for (index,ch) in input.char_indices(){
  if let Some(delimiter)=quote{if ch=='\\'{return Err(());}if ch==delimiter{quote=None;}continue;}
  match ch{
   '"'|'\''=>quote=Some(ch),
   '['=>depth=depth.saturating_add(1),
   ']'=>{if depth==0{return Err(());}depth-=1;},
   '{'|'}'=>return Err(()),
   ',' if depth==0=>{let field=input[start..index].trim();if field.is_empty(){return Err(());}fields.push(field);start=index+1;},
   _=>{}
  }
 }
 if quote.is_some()||depth!=0{return Err(());}let tail=input[start..].trim();if tail.is_empty(){return Err(());}fields.push(tail);Ok(fields)
}
fn parse_cargo_dependency_value(value:&str)->Result<(bool,Option<String>),()>{
 let value=strip_toml_comment(value).trim();
 if value.starts_with('"')||value.starts_with('\''){parse_cargo_version_requirement(value)?;return Ok((true,None));}
 if !value.starts_with('{'){return Ok((false,None));}if !value.ends_with('}')||value.len()<2{return Err(());}
 let mut has_version=false;let mut package_override=None;
 for field in split_cargo_inline_table_fields(&value[1..value.len()-1])?{
  let Some((key,item))=field.split_once('=') else{return Err(());};let key=key.trim();let item=item.trim();if key.is_empty()||item.is_empty(){return Err(());}
  match key{
   "version"=>{if has_version{return Err(());}parse_cargo_version_requirement(item)?;has_version=true;},
   "package"=>{if package_override.is_some(){return Err(());}package_override=Some(parse_cargo_package_name(parse_cargo_toml_string(item)?)?);},
   _=>{if !key.bytes().all(|b|b.is_ascii_alphanumeric()||b==b'-'||b==b'_'){return Err(());}}
  }
 }
 Ok((has_version,package_override))
}
fn parse_cargo_manifest_dependencies(content:&str)->Result<(usize,std::collections::BTreeSet<String>),()>{
 let lines:Vec<&str>=content.lines().take(513).collect();if lines.len()>512{return Err(());}
 let mut section="";let mut count=0usize;let mut names=std::collections::BTreeSet::new();
 for raw in lines{
  let line=strip_toml_comment(raw).trim();if line.is_empty(){continue;}
  if line.starts_with('[')&&line.ends_with(']'){
   section=match line{"[dependencies]"=>"dependencies","[dev-dependencies]"=>"dev-dependencies","[build-dependencies]"=>"build-dependencies",_=>""};continue;
  }
  if section.is_empty(){continue;}let Some((raw_name,value))=line.split_once('=') else{return Err(());};
  let raw_name=raw_name.trim();if raw_name.contains('.') {continue;}
  let name=parse_cargo_package_name(raw_name)?;let (versioned,override_name)=parse_cargo_dependency_value(value)?;
  if versioned{count=count.saturating_add(1);names.insert(override_name.unwrap_or(name));}
 }
 Ok((count,names))
}
fn cargo_dependency_label(name:&str)->Option<&'static str>{
 const KNOWN:&[(&str,&str)]=&[
  ("tokio","Tokio"),("serde","Serde"),("serde-json","Serde JSON"),("reqwest","Reqwest"),("hyper","Hyper"),("axum","Axum"),
  ("actix-web","Actix Web"),("rocket","Rocket"),("warp","Warp"),("tonic","Tonic"),("prost","Protocol Buffers"),("prost-build","Protocol Buffers Build"),
  ("sqlx","SQLx"),("diesel","Diesel"),("sea-orm","SeaORM"),("rusqlite","Rusqlite"),("clap","Clap"),("anyhow","anyhow"),("thiserror","thiserror"),
  ("tracing","Tracing"),("tracing-subscriber","Tracing Subscriber"),("rayon","Rayon"),("bevy","Bevy"),("tauri","Tauri"),("wasm-bindgen","wasm-bindgen"),
  ("eframe","egui/eframe"),("egui","egui/eframe"),("image","Image"),("ndarray","ndarray"),("polars","Polars"),("uuid","UUID"),("chrono","Chrono"),
  ("rand","rand"),("regex","Regex"),("parking-lot","parking_lot"),("crossbeam","Crossbeam"),("futures","Futures"),("async-trait","async-trait")
 ];
 KNOWN.iter().find_map(|(key,label)|(*key==name).then_some(*label))
}
fn inspect_cargo_manifests(project:&Path,files:&[(String,u64)])->Option<String>{
 let paths:Vec<&(String,u64)>=files.iter().filter(|(path,_)|Path::new(path).file_name().and_then(|n|n.to_str()).map(|n|n.eq_ignore_ascii_case("Cargo.toml")).unwrap_or(false)).collect();
 if paths.is_empty(){return None;}let mut output=String::from("Rust Cargo.toml checks (read-only, dependency-table subset):\n");
 for (relative,size) in paths.iter().take(MAX_CARGO_MANIFEST_FILES){
  if *size>MAX_VSCODE_FILE_READ_BYTES{output.push_str(&format!("{relative}: skipped (over the 16 KiB file limit).\n"));continue;}
  let resolved=match resolve_vscode_file_path(project,relative){Ok(p)=>p,Err(_)=>{output.push_str(&format!("{relative}: skipped (path failed safe resolution).\n"));continue;}};
  let bytes=match read_vscode_file_bounded(&resolved,MAX_VSCODE_FILE_READ_BYTES,"Cargo manifest"){Ok(b)=>b,Err(_)=>{output.push_str(&format!("{relative}: skipped (bounded read failed).\n"));continue;}};
  let content=match String::from_utf8(bytes){Ok(c)if !c.chars().any(|x|x=='\0'||(x.is_control()&&x!='\n'&&x!='\r'&&x!='\t'))=>c,_=>{output.push_str(&format!("{relative}: skipped (not safe UTF-8 text).\n"));continue;}};
  if contains_vscode_secret_marker(&content){output.push_str(&format!("{relative}: skipped (sensitive token pattern detected).\n"));continue;}
  let (count,names)=match parse_cargo_manifest_dependencies(&content){Ok(v)=>v,Err(_)=>{output.push_str(&format!("{relative}: unsupported or malformed Cargo dependency-table syntax; contents withheld.\n"));continue;}};
  let labels:std::collections::BTreeSet<&str>=names.iter().filter_map(|n|cargo_dependency_label(n)).collect();
  let summary=if labels.is_empty(){"none recognized".to_string()}else{labels.into_iter().collect::<Vec<_>>().join(", ")};
  output.push_str(&format!("{relative}: {count} versioned dependency declaration(s) • Rust crates: {summary}. Crate names and version requirements were not returned.\n"));
 }
 if paths.len()>MAX_CARGO_MANIFEST_FILES{output.push_str(&format!("{} additional Cargo.toml file(s) omitted by the {}-file cap.\n",paths.len()-MAX_CARGO_MANIFEST_FILES,MAX_CARGO_MANIFEST_FILES));}
 Some(output)
}


const MAX_MAVEN_POM_FILES: usize = 3;

fn xml_local_name(raw_name: &str) -> &str {
    raw_name.rsplit(':').next().unwrap_or(raw_name)
}

fn xml_tag_end(content: &str, start: usize) -> Result<usize, ()> {
    let mut quote: Option<char> = None;
    for (offset, character) in content[start..].char_indices() {
        if let Some(delimiter) = quote {
            if character == delimiter {
                quote = None;
            }
            continue;
        }
        match character {
            '"' | '\'' => quote = Some(character),
            '>' => return Ok(start + offset),
            _ => {}
        }
    }
    Err(())
}

fn xml_safe_name(name: &str) -> bool {
    let mut chars = name.chars();
    let Some(first) = chars.next() else { return false; };
    (first.is_ascii_alphabetic() || first == '_' || first == ':') &&
        chars.all(|character| character.is_ascii_alphanumeric() || matches!(character, '_' | ':' | '-' | '.'))
}

/// Reads only direct project/dependencies/dependency/artifactId text from a
/// deliberately bounded XML subset. DTD/entity declarations and nested markup
/// inside artifactId values fail closed; Maven is never invoked.
fn parse_maven_pom_dependencies(content: &str) -> Result<(usize, std::collections::BTreeSet<String>), ()> {
    if content.len() > MAX_VSCODE_FILE_READ_BYTES as usize ||
        content.lines().take(513).count() > 512 ||
        content.to_ascii_lowercase().contains("<!doctype") ||
        content.to_ascii_lowercase().contains("<!entity") {
        return Err(());
    }

    let mut stack: Vec<String> = Vec::new();
    let mut position = 0usize;
    let mut root_seen = false;
    let mut root_closed = false;
    let mut direct_dependencies_sections = 0usize;
    let mut dependency_artifact: Option<String> = None;
    let mut capturing_artifact = false;
    let mut captured_artifact = String::new();
    let mut declaration_count = 0usize;
    let mut artifact_ids = std::collections::BTreeSet::new();

    while position < content.len() {
        let tag_start = content[position..].find('<')
            .map(|offset| position + offset)
            .unwrap_or(content.len());

        if capturing_artifact && tag_start > position {
            let text = &content[position..tag_start];
            if text.contains('&') || text.chars().any(|character| character.is_control() && !character.is_whitespace()) {
                return Err(());
            }
            if captured_artifact.len().saturating_add(text.len()) > 256 {
                return Err(());
            }
            captured_artifact.push_str(text);
        } else if stack.is_empty() && tag_start > position &&
            !content[position..tag_start].trim().is_empty() {
            return Err(());
        }

        if tag_start == content.len() {
            position = content.len();
            break;
        }

        if content[tag_start..].starts_with("<!--") {
            let end = content[tag_start + 4..].find("-->")
                .map(|offset| tag_start + 4 + offset)
                .ok_or(())?;
            position = end + 3;
            continue;
        }
        if content[tag_start..].starts_with("<?") {
            let end = content[tag_start + 2..].find("?>")
                .map(|offset| tag_start + 2 + offset)
                .ok_or(())?;
            position = end + 2;
            continue;
        }
        if content[tag_start..].starts_with("<![CDATA[") {
            if capturing_artifact { return Err(()); }
            let end = content[tag_start + 9..].find("]]>")
                .map(|offset| tag_start + 9 + offset)
                .ok_or(())?;
            position = end + 3;
            continue;
        }
        if content[tag_start..].starts_with("<!") {
            return Err(());
        }

        let tag_end = xml_tag_end(content, tag_start + 1)?;
        let raw_tag = content[tag_start + 1..tag_end].trim();
        if raw_tag.is_empty() { return Err(()); }
        let is_closing = raw_tag.starts_with('/');
        if is_closing {
            let closing_name = raw_tag[1..].trim();
            if !xml_safe_name(closing_name) || closing_name.split_whitespace().count() != 1 {
                return Err(());
            }
            let Some(open_name) = stack.last() else { return Err(()); };
            if open_name != closing_name { return Err(()); }
            let local = xml_local_name(closing_name);

            if capturing_artifact && local != "artifactId" {
                return Err(());
            }
            if local == "artifactId" &&
                stack.len() == 4 &&
                xml_local_name(&stack[0]) == "project" &&
                xml_local_name(&stack[1]) == "dependencies" &&
                xml_local_name(&stack[2]) == "dependency" {
                capturing_artifact = false;
                let value = captured_artifact.trim();
                if !value.is_empty() &&
                    value.len() <= 128 &&
                    value.bytes().all(|byte| byte.is_ascii_alphanumeric() || matches!(byte, b'-' | b'_' | b'.')) {
                    dependency_artifact = Some(value.to_ascii_lowercase());
                }
                captured_artifact.clear();
            }

            if local == "dependency" &&
                stack.len() == 3 &&
                xml_local_name(&stack[0]) == "project" &&
                xml_local_name(&stack[1]) == "dependencies" {
                if let Some(artifact_id) = dependency_artifact.take() {
                    declaration_count = declaration_count.saturating_add(1);
                    artifact_ids.insert(artifact_id);
                }
            }
            if local == "project" && stack.len() == 1 {
                root_closed = true;
            }
            stack.pop();
        } else {
            if capturing_artifact || root_closed { return Err(()); }
            let self_closing = raw_tag.ends_with('/');
            let body = if self_closing { raw_tag[..raw_tag.len() - 1].trim_end() } else { raw_tag };
            let name = body.split_whitespace().next().ok_or(())?;
            if !xml_safe_name(name) { return Err(()); }
            let local = xml_local_name(name);

            if stack.is_empty() {
                if root_seen || local != "project" { return Err(()); }
                root_seen = true;
            } else if stack.len() == 1 &&
                xml_local_name(&stack[0]) == "project" &&
                local == "dependencies" {
                direct_dependencies_sections = direct_dependencies_sections.saturating_add(1);
                if direct_dependencies_sections > 1 { return Err(()); }
            } else if stack.len() == 2 &&
                xml_local_name(&stack[0]) == "project" &&
                xml_local_name(&stack[1]) == "dependencies" &&
                local == "dependency" {
                if dependency_artifact.is_some() { return Err(()); }
                dependency_artifact = None;
            } else if stack.len() == 3 &&
                xml_local_name(&stack[0]) == "project" &&
                xml_local_name(&stack[1]) == "dependencies" &&
                xml_local_name(&stack[2]) == "dependency" &&
                local == "artifactId" {
                if dependency_artifact.is_some() { return Err(()); }
                capturing_artifact = true;
                captured_artifact.clear();
            }

            if !self_closing {
                stack.push(name.to_string());
            } else if stack.is_empty() {
                root_closed = true;
            }
        }
        position = tag_end + 1;
    }

    if !stack.is_empty() || !root_seen || !root_closed || capturing_artifact {
        return Err(());
    }
    Ok((declaration_count, artifact_ids))
}

fn maven_artifact_label(artifact_id: &str) -> Option<&'static str> {
    const KNOWN: &[(&str, &str)] = &[
        ("spring-boot-starter", "Spring Boot"),
        ("spring-boot-starter-web", "Spring Boot Web"),
        ("spring-boot-starter-test", "Spring Boot Test"),
        ("spring-context", "Spring Framework"),
        ("spring-webmvc", "Spring MVC"),
        ("spring-security-core", "Spring Security"),
        ("spring-security-web", "Spring Security"),
        ("spring-data-jpa", "Spring Data JPA"),
        ("hibernate-core", "Hibernate"),
        ("jakarta.servlet-api", "Jakarta Servlet"),
        ("javax.servlet-api", "Java Servlet"),
        ("slf4j-api", "SLF4J"),
        ("logback-classic", "Logback"),
        ("log4j-core", "Log4j"),
        ("junit", "JUnit"),
        ("junit-jupiter", "JUnit 5"),
        ("mockito-core", "Mockito"),
        ("assertj-core", "AssertJ"),
        ("jackson-databind", "Jackson"),
        ("lombok", "Lombok"),
        ("guava", "Guava"),
        ("commons-lang3", "Apache Commons Lang"),
        ("mysql-connector-j", "MySQL Connector"),
        ("postgresql", "PostgreSQL JDBC"),
        ("h2", "H2 Database"),
        ("mongodb-driver-sync", "MongoDB Java Driver"),
        ("kafka-clients", "Apache Kafka"),
        ("aws-java-sdk-s3", "AWS SDK for Java"),
        ("okhttp", "OkHttp"),
        ("gson", "Gson"),
        ("kotlin-stdlib", "Kotlin Standard Library"),
        ("kotlinx-coroutines-core", "Kotlin Coroutines"),
        ("kotlinx-serialization-json", "Kotlin Serialization")
    ];
    KNOWN.iter().find_map(|(name, label)| (*name == artifact_id).then_some(*label))
}

fn inspect_maven_pom_files(project: &Path, files: &[(String, u64)]) -> Option<String> {
    let paths: Vec<&(String, u64)> = files.iter().filter(|(relative_path, _)| {
        Path::new(relative_path).file_name()
            .and_then(|name| name.to_str())
            .map(|name| name.eq_ignore_ascii_case("pom.xml"))
            .unwrap_or(false)
    }).collect();
    if paths.is_empty() { return None; }

    let mut output = String::from("Maven pom.xml checks (read-only, direct dependency subset):\n");
    for (relative_path, listed_size) in paths.iter().take(MAX_MAVEN_POM_FILES) {
        if *listed_size > MAX_VSCODE_FILE_READ_BYTES {
            output.push_str(&format!("{relative_path}: skipped (over the 16 KiB file limit).\n"));
            continue;
        }
        let resolved = match resolve_vscode_file_path(project, relative_path) {
            Ok(path) => path,
            Err(_) => {
                output.push_str(&format!("{relative_path}: skipped (path failed safe resolution).\n"));
                continue;
            }
        };
        let bytes = match read_vscode_file_bounded(&resolved, MAX_VSCODE_FILE_READ_BYTES, "Maven POM") {
            Ok(bytes) => bytes,
            Err(_) => {
                output.push_str(&format!("{relative_path}: skipped (bounded read failed).\n"));
                continue;
            }
        };
        let content = match String::from_utf8(bytes) {
            Ok(content) if !content.chars().any(|character| {
                character == '\0' || (character.is_control() && character != '\n' && character != '\r' && character != '\t')
            }) => content,
            _ => {
                output.push_str(&format!("{relative_path}: skipped (not safe UTF-8 text).\n"));
                continue;
            }
        };
        if contains_vscode_secret_marker(&content) {
            output.push_str(&format!("{relative_path}: skipped (sensitive token pattern detected).\n"));
            continue;
        }
        let (declaration_count, artifact_ids) = match parse_maven_pom_dependencies(&content) {
            Ok(parsed) => parsed,
            Err(_) => {
                output.push_str(&format!("{relative_path}: unsupported or malformed Maven XML subset; contents withheld.\n"));
                continue;
            }
        };
        let recognized: std::collections::BTreeSet<&str> = artifact_ids.iter()
            .filter_map(|artifact_id| maven_artifact_label(artifact_id))
            .collect();
        let summary = if recognized.is_empty() {
            "none recognized".to_string()
        } else {
            recognized.into_iter().collect::<Vec<_>>().join(", ")
        };
        output.push_str(&format!(
            "{relative_path}: {declaration_count} direct dependency declaration(s) • Maven libraries: {summary}. Artifact IDs and versions were not returned.\n"
        ));
    }
    if paths.len() > MAX_MAVEN_POM_FILES {
        output.push_str(&format!(
            "{} additional pom.xml file(s) omitted by the {}-file cap.\n",
            paths.len() - MAX_MAVEN_POM_FILES,
            MAX_MAVEN_POM_FILES
        ));
    }
    Some(output)
}



const MAX_GRADLE_BUILD_FILES: usize = 3;

fn strip_gradle_line_comment(line: &str) -> Result<&str, ()> {
    let mut quote: Option<char> = None;
    let mut escaped = false;
    for (index, character) in line.char_indices() {
        if let Some(delimiter) = quote {
            if escaped { escaped = false; }
            else if character == '\\' { escaped = true; }
            else if character == delimiter { quote = None; }
            continue;
        }
        if character == '"' || character == '\'' { quote = Some(character); continue; }
        let rest = &line[index..];
        if rest.starts_with("//") { return Ok(&line[..index]); }
        if rest.starts_with("/*") || rest.starts_with("*/") { return Err(()); }
    }
    if quote.is_some() || escaped { return Err(()); }
    Ok(line)
}

fn gradle_line_brace_delta(line: &str) -> Result<i32, ()> {
    let mut quote: Option<char> = None;
    let mut escaped = false;
    let mut delta = 0i32;
    for character in line.chars() {
        if let Some(delimiter) = quote {
            if escaped { escaped = false; }
            else if character == '\\' { escaped = true; }
            else if character == delimiter { quote = None; }
            continue;
        }
        match character {
            '"' | '\'' => quote = Some(character),
            '{' => delta += 1,
            '}' => delta -= 1,
            _ => {}
        }
    }
    if quote.is_some() || escaped { return Err(()); }
    Ok(delta)
}

fn parse_gradle_quoted_literal(raw: &str) -> Option<&str> {
    let value = raw.trim();
    if value.len() < 2 { return None; }
    let bytes = value.as_bytes();
    let quote = bytes[0];
    if (quote != b'"' && quote != b'\'') || bytes[bytes.len() - 1] != quote { return None; }
    let inner = &value[1..value.len() - 1];
    if inner.is_empty() || inner.len() > 384 || inner.chars().any(|character| {
        character == '\\' || character == '
/// Project scans use bounded metadata only; creative documents expose only a fixed header signature.
pub fn inspect_project_workspace(raw_payload: &str) -> Result<String, String> {
    let (adapter_id, requested_path) = parse_project_inspection_request(raw_payload)?;
    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path(&adapter_id, &requested_path, &roots)?;
    let adapter = find_by_id(&adapter_id)
        .ok_or_else(|| "Selected IDE adapter is unavailable.".to_string())?;
    if !is_installed(adapter, current_platform()) {
        return Err(format!("{} was not detected as installed on this host.", adapter.display_name));
    }

    let project_metadata = fs::symlink_metadata(&project)
        .map_err(|_| "Selected project metadata could not be inspected.".to_string())?;
    let (files, mut truncated) = if project_metadata.is_dir() {
        collect_vscode_workspace_metadata(&project)?
    } else if project_metadata.is_file() && !project_metadata.file_type().is_symlink() {
        let file_name = project.file_name().map(|name| name.to_string_lossy().into_owned())
            .unwrap_or_else(|| "document".to_string());
        (vec![(file_name, project_metadata.len())], false)
    } else {
        return Err("Selected project must be a regular approved directory or supported document file.".to_string());
    };
    let workspace_name = project.file_name()
        .map(|name| name.to_string_lossy().into_owned())
        .unwrap_or_else(|| "workspace".to_string());
    let is_jetbrains = matches!(adapter_id.as_str(), "android-studio" | "intellij-idea" | "pycharm" | "webstorm" | "rider");
    let idea_path = project.join(".idea");
    let idea_metadata = fs::symlink_metadata(&idea_path).ok();
    let has_idea_directory = idea_metadata
        .as_ref()
        .map(|metadata| metadata.is_dir() && !metadata.file_type().is_symlink())
        .unwrap_or(false);
    let iml_count = files.iter().filter(|(path, _)| {
        Path::new(path).extension().and_then(|value| value.to_str())
            .map(|extension| extension.eq_ignore_ascii_case("iml"))
            .unwrap_or(false)
    }).count();
    let is_ide_workspace = project_metadata.is_dir() && matches!(
        adapter_id.as_str(), "vscode" | "android-studio" | "intellij-idea" | "pycharm" | "webstorm" | "rider"
    );
    let node_manifest_summary = if is_ide_workspace {
        inspect_node_package_manifests(&project, &files)
    } else {
        None
    };
    let python_requirements_summary = if is_ide_workspace {
        inspect_python_requirements_files(&project, &files)
    } else {
        None
    };
    let pyproject_summary = if is_ide_workspace {
        inspect_pyproject_files(&project, &files)
    } else {
        None
    };
    let go_mod_summary = if is_ide_workspace {
        inspect_go_mod_files(&project, &files)
    } else {
        None
    };
    let cargo_manifest_summary = if is_ide_workspace {
        inspect_cargo_manifests(&project, &files)
    } else {
        None
    };
    let maven_pom_summary = if is_ide_workspace {
        inspect_maven_pom_files(&project, &files)
    } else {
        None
    };

    let gradle_build_summary = if is_ide_workspace {
        inspect_gradle_build_files(&project, &files)
    } else {
        None
    };

    // Marker filenames and source extensions are metadata only.
    let mut markers = std::collections::BTreeSet::new();
    let mut source_kinds = std::collections::BTreeSet::new();
    for (relative_path, _) in &files {
        let lower = relative_path.to_ascii_lowercase();
        let file_name = lower.rsplit('/').next().unwrap_or(&lower);
        let marker = match file_name {
            "cargo.toml" => Some("Rust / Cargo"),
            "package.json" => Some("JavaScript / Node.js"),
            "pyproject.toml" | "requirements.txt" => Some("Python"),
            "go.mod" => Some("Go"),
            "pom.xml" | "build.gradle" | "build.gradle.kts" | "settings.gradle" | "settings.gradle.kts" => Some("JVM / Gradle or Maven"),
            "gemfile" => Some("Ruby"),
            "composer.json" => Some("PHP / Composer"),
            "pubspec.yaml" => Some("Dart / Flutter"),
            _ => None,
        };
        if let Some(value) = marker { markers.insert(value); }
        let extension = file_name.rsplit('.').next().unwrap_or("");
        let kind = match extension {
            "rs" => Some("Rust"),
            "kt" | "kts" | "java" => Some("Kotlin / Java"),
            "js" | "jsx" | "ts" | "tsx" | "mjs" | "cjs" => Some("JavaScript / TypeScript"),
            "py" => Some("Python"),
            "go" => Some("Go"),
            "cs" => Some("C#"),
            "cpp" | "cc" | "c" | "h" | "hpp" => Some("C / C++"),
            "swift" => Some("Swift"),
            "dart" => Some("Dart"),
            "gd" => Some("Godot GDScript"),
            "gdshader" => Some("Godot Shader"),
            "tscn" => Some("Godot Scene"),
            "tres" => Some("Godot Resource"),
            "shader" | "compute" | "hlsl" | "cginc" => Some("Unity/Graphics Shader"),
            "asmdef" => Some("Unity Assembly Definition"),
            _ => None,
        };
        if let Some(value) = kind { source_kinds.insert(value); }
    }
    if has_idea_directory { markers.insert("JetBrains .idea metadata directory"); }
    if iml_count > 0 { markers.insert("JetBrains module file(s)"); }

    match adapter_id.as_str() {
        "blender" | "krita" | "gimp" | "inkscape" | "audacity" => {
            markers.insert(document_signature_summary(&adapter_id, &project));
        }
        "unity" => {
            if is_safe_project_directory(&project.join("Assets")) { markers.insert("Unity Assets directory"); }
            if is_safe_project_directory(&project.join("ProjectSettings")) { markers.insert("Unity ProjectSettings directory"); }
            if is_safe_project_file(&project.join("ProjectSettings").join("ProjectVersion.txt")) {
                markers.insert("Unity ProjectVersion.txt manifest");
            }
            if is_safe_project_directory(&project.join("Packages"))
                && is_safe_project_file(&project.join("Packages").join("manifest.json"))
            {
                markers.insert("Unity Packages manifest");
            }
        }
        "godot" => {
            if is_safe_project_file(&project.join("project.godot")) {
                markers.insert("Godot project.godot manifest");
            }
        }
        _ => {}
    }

    let creative_file = matches!(adapter_id.as_str(), "blender" | "krita" | "gimp" | "inkscape" | "audacity");
    let inspection_mode = if creative_file {
        "bounded 4 KiB file-header check"
    } else if node_manifest_summary.is_some() || python_requirements_summary.is_some() || pyproject_summary.is_some() || go_mod_summary.is_some() || cargo_manifest_summary.is_some() || maven_pom_summary.is_some() {
        "bounded ecosystem manifest checks plus metadata"
    } else {
        "metadata only; file contents not read"
    };
    let mut output = format!(
        "{} project/document verification v{}\nTarget: {}\nAdapter: {}\n{} metadata entry(s) • {}\n",
        adapter.display_name,
        ADAPTER_VERSION,
        workspace_name,
        adapter_id,
        files.len(),
        inspection_mode
    );
    output.push_str("Detected project markers: ");
    output.push_str(if markers.is_empty() { "none recognized" } else { &markers.into_iter().collect::<Vec<_>>().join(", ") });
    output.push_str("\nDetected source kinds: ");
    output.push_str(if source_kinds.is_empty() { "none recognized" } else { &source_kinds.into_iter().collect::<Vec<_>>().join(", ") });
    if is_jetbrains {
        output.push_str(&format!("\nJetBrains metadata: .idea directory {}; {} .iml module file(s) detected.",
            if has_idea_directory { "present" } else { "not found" }, iml_count));
    }
    if let Some(summary) = &node_manifest_summary {
        output.push_str("\n");
        output.push_str(summary);
    }
    if let Some(summary) = &python_requirements_summary {
        output.push_str("\n");
        output.push_str(summary);
    }
    if let Some(summary) = &pyproject_summary {
        output.push_str("\n");
        output.push_str(summary);
    }
    if let Some(summary) = &go_mod_summary {
        output.push_str("\n");
        output.push_str(summary);
    }
    if let Some(summary) = &cargo_manifest_summary {
        output.push_str("\n");
        output.push_str(summary);
    }
    if let Some(summary) = &maven_pom_summary {
        output.push_str("\n");
        output.push_str(summary);
    }
    if let Some(summary) = &gradle_build_summary {
        output.push_str("\n");
        output.push_str(summary);
    }
    output.push_str(if creative_file {
        "\nChecks: owner-approved document path; only a bounded file header signature was read; no document content was parsed, edited, uploaded or executed.\n"
    } else if node_manifest_summary.is_some() || python_requirements_summary.is_some() || pyproject_summary.is_some() || go_mod_summary.is_some() || cargo_manifest_summary.is_some() || maven_pom_summary.is_some() || gradle_build_summary.is_some() {
        "\nChecks: owner-approved project path; metadata scan plus at most three package.json, three requirements*.txt, three pyproject.toml, three go.mod, three Cargo.toml, three pom.xml and three Gradle build script reads, each capped at 16 KiB. Only bounded JSON/TOML/Go/Cargo/Maven/Gradle dependency declarations, package identifiers, declaration counts and fixed framework labels were inspected; values, script bodies, versions, module paths, artifact IDs, dependency coordinates and URLs were not returned. No package installation, build or project command was run.\n"
    } else {
        "\nChecks: owner-approved project path; bounded metadata scan; symlinks and generated/dependency paths skipped; no source contents read and no build or project commands executed.\n"
    });
    if adapter_id == "godot" {
        output.push_str(&inspect_godot_scene_summary(&project));
        output.push('\n');
    }
    for (relative_path, size_bytes) in files {
        let line = format!("{} • {} bytes\n", relative_path, size_bytes);
        if output.len().saturating_add(line.len()).saturating_add(64) > MAX_VSCODE_INSPECTION_OUTPUT_BYTES {
            truncated = true;
            break;
        }
        output.push_str(&line);
    }
    if truncated { output.push_str("… results bounded; some entries were omitted"); }
    Ok(output)
}

/// Kept as a source-compatible wrapper for existing callers.
pub fn inspect_vscode_workspace(raw_payload: &str) -> Result<String, String> {
    let (adapter_id, _) = parse_project_inspection_request(raw_payload)?;
    if adapter_id != "vscode" {
        return Err("This compatibility endpoint accepts VS Code only.".to_string());
    }
    inspect_project_workspace(raw_payload)
}


const VSCODE_SECRET_PREFIXES: [(&str, usize); 10] = [
    ("sk-", 20),
    ("AIza", 28),
    ("ghp_", 24),
    ("gho_", 24),
    ("ghu_", 24),
    ("ghs_", 24),
    ("github_pat_", 24),
    ("xoxb-", 20),
    ("xoxp-", 20),
    ("glpat-", 20),
];


fn contains_vscode_secret_marker(content: &str) -> bool {
    VSCODE_SECRET_PREFIXES.iter().any(|(prefix, minimum_suffix)| {
        content.match_indices(prefix).any(|(index, _)| {
            content[index + prefix.len()..]
                .chars()
                .take_while(|character| character.is_ascii_alphanumeric() || *character == '_' || *character == '-')
                .count() >= *minimum_suffix
        })
    })
}

const MAX_VSCODE_FILE_READ_BYTES: u64 = 16 * 1024;
const MAX_VSCODE_FILE_READ_REQUEST_BYTES: usize = 4_096;
const MAX_VSCODE_FILE_READ_PATH_CHARS: usize = 180;

/// Resolves exactly one allowlisted relative text file. Each path component is checked
/// for symlinks and canonical containment; parent folders use the inspection denylist.
fn resolve_vscode_file_path(project: &Path, relative_path: &str) -> Result<PathBuf, String> {
    let clean = relative_path.trim();
    if clean.is_empty()
        || clean.chars().count() > MAX_VSCODE_FILE_READ_PATH_CHARS
        || clean.starts_with('/')
        || clean.ends_with('/')
        || clean.contains('\\')
        || clean.chars().any(|character| character.is_control() || character == ':')
    {
        return Err("Enter one safe relative file path inside the selected VS Code workspace.".to_string());
    }

    let components: Vec<&str> = clean.split('/').collect();
    if components.is_empty() || components.iter().any(|part| {
        part.is_empty()
            || *part == "."
            || *part == ".."
            || part.starts_with('.')
            || part.chars().any(|character| character.is_control())
    }) {
        return Err("Hidden, empty, dot or traversal path components are not allowed.".to_string());
    }
    if components.iter().take(components.len().saturating_sub(1))
        .any(|part| skip_vscode_inspection_directory(part))
    {
        return Err("Generated, dependency, hidden or cache directories cannot be read.".to_string());
    }
    let file_name = components.last().copied().unwrap_or("");
    if !include_vscode_inspection_file(file_name) {
        return Err("This filename or file type is not eligible for read-only inspection.".to_string());
    }

    let canonical_project = fs::canonicalize(project)
        .map_err(|_| "The selected workspace could not be resolved.".to_string())?;
    let mut current = canonical_project.clone();
    for component in components {
        let candidate = current.join(component);
        let link_metadata = fs::symlink_metadata(&candidate)
            .map_err(|_| "The selected file does not exist inside the approved workspace.".to_string())?;
        if link_metadata.file_type().is_symlink() {
            return Err("Symlink paths are not eligible for file-content inspection.".to_string());
        }
        current = fs::canonicalize(&candidate)
            .map_err(|_| "The selected file path could not be resolved safely.".to_string())?;
        if !current.starts_with(&canonical_project) {
            return Err("The selected file resolves outside the approved workspace.".to_string());
        }
    }

    let metadata = fs::metadata(&current)
        .map_err(|_| "The selected file could not be inspected.".to_string())?;
    if !metadata.is_file() {
        return Err("Only one regular text file can be read.".to_string());
    }
    if metadata.len() > MAX_VSCODE_FILE_READ_BYTES {
        return Err("The selected file exceeds the 16 KiB read limit.".to_string());
    }
    Ok(current)
}

fn read_vscode_file_from_workspace(project: &Path, relative_path: &str) -> Result<String, String> {
    let resolved = resolve_vscode_file_path(project, relative_path)?;
    let mut bounded_reader = File::open(&resolved)
        .map_err(|_| "The selected file could not be opened for read-only inspection.".to_string())?
        .take(MAX_VSCODE_FILE_READ_BYTES + 1);
    let mut bytes = Vec::with_capacity(MAX_VSCODE_FILE_READ_BYTES as usize);
    bounded_reader.read_to_end(&mut bytes)
        .map_err(|_| "The selected file could not be read.".to_string())?;
    if bytes.len() as u64 > MAX_VSCODE_FILE_READ_BYTES {
        return Err("The selected file grew beyond the 16 KiB read limit.".to_string());
    }

    let content = String::from_utf8(bytes)
        .map_err(|_| "Only UTF-8 text files are eligible for read-only inspection.".to_string())?;
    if content.chars().any(|character| {
        character == '\0' || (character.is_control() && character != '\n' && character != '\r' && character != '\t')
    }) {
        return Err("Binary or control-character content is not eligible for text inspection.".to_string());
    }

    let firewall = inspect_outbound_payload(&content);
    if !firewall.allowed || contains_vscode_secret_marker(&content) {
        return Err("The file contains a pattern protected by Ritav's sensitive-content filter; its contents were not returned.".to_string());
    }

    Ok(format!(
        "VS Code read-only file inspection v{}\nFile: {}\n{} bytes • one selected file • no changes made\n\n{}",
        ADAPTER_VERSION,
        relative_path,
        content.as_bytes().len(),
        content
    ))
}

fn parse_vscode_file_read_request(raw_payload: &str) -> Result<(String, String), String> {
    if raw_payload.len() > MAX_VSCODE_FILE_READ_REQUEST_BYTES {
        return Err("VS Code file-read request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "VS Code file-read request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "VS Code file-read request must be a JSON object.".to_string())?;
    if object.len() != 3 || object.keys().any(|key| {
        key != "adapterId" && key != "projectPath" && key != "relativePath"
    }) {
        return Err("VS Code file-read accepts only adapterId, projectPath and relativePath.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode") {
        return Err("Read-only file inspection is currently supported only for VS Code.".to_string());
    }
    let project_path = object.get("projectPath").and_then(serde_json::Value::as_str)
        .filter(|value| !value.trim().is_empty())
        .map(str::to_string)
        .ok_or_else(|| "Approved VS Code workspace path is missing.".to_string())?;
    let relative_path = object.get("relativePath").and_then(serde_json::Value::as_str)
        .filter(|value| !value.trim().is_empty())
        .map(str::to_string)
        .ok_or_else(|| "One relative file path is required.".to_string())?;
    Ok((project_path, relative_path))
}

/// Reads one explicitly selected VS Code text file after both controller and host-owner grants.
/// The returned contents travel in the paired-host HTTP response to a request authenticated with
/// the pairing token and HMAC; the host audit stores only a digest of the request target.
pub fn read_vscode_file(raw_payload: &str) -> Result<String, String> {
    let (requested_project, relative_path) = parse_vscode_file_read_request(raw_payload)?;
    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path("vscode", &requested_project, &roots)?;
    let adapter = find_by_id("vscode")
        .ok_or_else(|| "VS Code adapter is unavailable.".to_string())?;
    if !is_installed(adapter, current_platform()) {
        return Err("Visual Studio Code was not detected as installed on this host.".to_string());
    }
    read_vscode_file_from_workspace(&project, &relative_path)
}


const MAX_VSCODE_FILE_EDIT_REQUEST_BYTES: usize = 18 * 1024;
const MAX_VSCODE_FILE_EDIT_CONTENT_BYTES: usize = 8 * 1024;

/// Builds a full before/after review. It never writes to the workspace.
fn build_vscode_file_edit_preview(project: &Path, relative_path: &str, replacement: &str) -> Result<String, String> {
    if replacement.as_bytes().len() > MAX_VSCODE_FILE_EDIT_CONTENT_BYTES {
        return Err("Replacement text is limited to 8 KiB for this preview increment.".to_string());
    }
    if replacement.chars().any(|character| {
        character == '\0' || (character.is_control() && character != '\n' && character != '\r' && character != '\t')
    }) {
        return Err("Replacement must be plain UTF-8 text without binary/control characters.".to_string());
    }
    if !inspect_outbound_payload(replacement).allowed || contains_vscode_secret_marker(replacement) {
        return Err("Replacement text contains a protected secret or payment-card pattern.".to_string());
    }

    let resolved = resolve_vscode_file_path(project, relative_path)?;
    let before_bytes = read_vscode_file_bounded(&resolved, MAX_VSCODE_FILE_READ_BYTES, "The selected source file")?;
    let before = String::from_utf8(before_bytes)
        .map_err(|_| "Only UTF-8 source files can be previewed.".to_string())?;
    if before.chars().any(|character| {
        character == '\0' || (character.is_control() && character != '\n' && character != '\r' && character != '\t')
    }) {
        return Err("The existing file contains binary/control characters and cannot be previewed.".to_string());
    }
    if !inspect_outbound_payload(&before).allowed || contains_vscode_secret_marker(&before) {
        return Err("The existing file contains protected sensitive content and cannot be previewed.".to_string());
    }

    let base_sha256 = format!("{:x}", Sha256::digest(before.as_bytes()));
    let replacement_sha256 = format!("{:x}", Sha256::digest(replacement.as_bytes()));
    if base_sha256 == replacement_sha256 {
        return Err("The proposed content is identical to the current file; there is nothing to preview.".to_string());
    }

    let preview = format!(
        "VS CODE EDIT PREVIEW — NO FILE HAS BEEN CHANGED\nPath: {}\nCurrent SHA-256: {}\nProposed SHA-256: {}\n\n========== CURRENT FILE ==========\n{}\n\n========== PROPOSED FILE ==========\n{}",
        relative_path,
        base_sha256,
        replacement_sha256,
        before,
        replacement
    );
    let response = serde_json::json!({
        "previewVersion": "1.0.0",
        "adapterId": "vscode",
        "relativePath": relative_path,
        "baseSha256": base_sha256,
        "replacementSha256": replacement_sha256,
        "preview": preview,
        "writePerformed": false
    });
    serde_json::to_string(&response)
        .map_err(|_| "Could not encode the VS Code edit preview.".to_string())
}

const MAX_VSCODE_STRUCTURED_PATCH_BYTES: usize = 8 * 1024;
const MAX_VSCODE_PATCH_OPERATIONS: usize = 64;

/// Applies bounded, line-addressed patch operations only when every expected source
/// line still matches. Operations are applied from bottom to top to keep line indexes stable.
fn apply_vscode_structured_patch(source: &str, patch: &serde_json::Value) -> Result<String, String> {
    let operations = patch.as_array()
        .ok_or_else(|| "Structured patch must be an array of line operations.".to_string())?;
    if operations.is_empty() || operations.len() > MAX_VSCODE_PATCH_OPERATIONS {
        return Err("Structured patch must contain between 1 and 64 operations.".to_string());
    }
    if serde_json::to_vec(patch).map(|bytes| bytes.len()).unwrap_or(usize::MAX) > MAX_VSCODE_STRUCTURED_PATCH_BYTES {
        return Err("Structured patch exceeds the 8 KiB limit.".to_string());
    }

    let mut parsed = Vec::with_capacity(operations.len());
    let mut previous_end = 0usize;
    for operation in operations {
        let object = operation.as_object()
            .ok_or_else(|| "Each patch operation must be an object.".to_string())?;
        if object.len() != 3 || object.keys().any(|key| {
            key != "startLine" && key != "expectedLines" && key != "replacementLines"
        }) {
            return Err("Patch operations accept only startLine, expectedLines and replacementLines.".to_string());
        }
        let start = object.get("startLine").and_then(serde_json::Value::as_u64)
            .filter(|value| *value > 0)
            .ok_or_else(|| "Patch startLine must be a positive 1-based line number.".to_string())? as usize;
        let expected = object.get("expectedLines").and_then(serde_json::Value::as_array)
            .ok_or_else(|| "Patch expectedLines must be an array.".to_string())?
            .iter().map(|line| line.as_str().map(str::to_string)
                .ok_or_else(|| "Patch lines must be UTF-8 strings.".to_string()))
            .collect::<Result<Vec<_>, _>>()?;
        let replacement = object.get("replacementLines").and_then(serde_json::Value::as_array)
            .ok_or_else(|| "Patch replacementLines must be an array.".to_string())?
            .iter().map(|line| line.as_str().map(str::to_string)
                .ok_or_else(|| "Patch lines must be UTF-8 strings.".to_string()))
            .collect::<Result<Vec<_>, _>>()?;
        if expected.is_empty() || expected.len() > 256 || replacement.len() > 256 ||
            expected.iter().chain(replacement.iter()).any(|line| line.contains('\n') || line.contains('\r') || line.contains('\0'))
        {
            return Err("Each patch operation needs 1–256 expected lines and at most 256 replacement lines without embedded line breaks.".to_string());
        }
        let end = start.checked_add(expected.len())
            .ok_or_else(|| "Patch line range overflowed.".to_string())?;
        if start < previous_end {
            return Err("Patch operations must be ordered and must not overlap.".to_string());
        }
        previous_end = end;
        parsed.push((start - 1, expected, replacement));
    }

    let had_trailing_newline = source.ends_with('\n');
    let mut lines: Vec<String> = source.split('\n').map(str::to_string).collect();
    if had_trailing_newline { lines.pop(); }
    for (start, expected, replacement) in parsed.into_iter().rev() {
        let end = start.checked_add(expected.len())
            .ok_or_else(|| "Patch line range overflowed.".to_string())?;
        if end > lines.len() || lines[start..end] != expected[..] {
            return Err(format!("Patch context mismatch at line {}. Refresh the file and create a new patch.", start + 1));
        }
        lines.splice(start..end, replacement);
    }
    let mut output = lines.join("\n");
    if had_trailing_newline { output.push('\n'); }
    if output.as_bytes().len() > MAX_VSCODE_FILE_EDIT_CONTENT_BYTES {
        return Err("Patched file exceeds the 8 KiB replacement limit.".to_string());
    }
    Ok(output)
}

fn parse_vscode_structured_patch_request(raw_payload: &str) -> Result<(String, String, serde_json::Value), String> {
    if raw_payload.len() > MAX_VSCODE_FILE_EDIT_REQUEST_BYTES {
        return Err("Structured patch request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "Structured patch request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "Structured patch request must be a JSON object.".to_string())?;
    let expected = ["adapterId", "projectPath", "relativePath", "patch"];
    if object.len() != expected.len() || object.keys().any(|key| !expected.contains(&key.as_str())) {
        return Err("Structured patch accepts only adapterId, projectPath, relativePath and patch.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode") {
        return Err("Structured patch is currently supported only for VS Code.".to_string());
    }
    let project = object.get("projectPath").and_then(serde_json::Value::as_str)
        .filter(|value| !value.trim().is_empty()).map(str::to_string)
        .ok_or_else(|| "Approved VS Code workspace path is missing.".to_string())?;
    let relative = object.get("relativePath").and_then(serde_json::Value::as_str)
        .filter(|value| !value.trim().is_empty()).map(str::to_string)
        .ok_or_else(|| "One relative file path is required.".to_string())?;
    let patch = object.get("patch").cloned()
        .ok_or_else(|| "Structured patch operations are missing.".to_string())?;
    Ok((project, relative, patch))
}

/// Creates the same hash-bound, review-only preview as full-file editing, but derives
/// the proposed text from exact expected-line operations. No write occurs here.
pub fn preview_vscode_structured_file_patch(raw_payload: &str) -> Result<String, String> {
    let (requested_project, relative_path, patch) = parse_vscode_structured_patch_request(raw_payload)?;
    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path("vscode", &requested_project, &roots)?;
    let adapter = find_by_id("vscode")
        .ok_or_else(|| "VS Code adapter is unavailable.".to_string())?;
    if !is_installed(adapter, current_platform()) {
        return Err("Visual Studio Code was not detected as installed on this host.".to_string());
    }
    let resolved = resolve_vscode_file_path(&project, &relative_path)?;
    let before_bytes = read_vscode_file_bounded(&resolved, MAX_VSCODE_FILE_READ_BYTES, "The selected source file")?;
    let before = String::from_utf8(before_bytes)
        .map_err(|_| "Only UTF-8 source files can be patched.".to_string())?;
    validate_vscode_text_safety(&before, "Current file")?;
    let replacement = apply_vscode_structured_patch(&before, &patch)?;
    let preview = build_vscode_file_edit_preview(&project, &relative_path, &replacement)?;
    let mut response: serde_json::Value = serde_json::from_str(&preview)
        .map_err(|_| "Could not prepare the structured patch preview.".to_string())?;
    response["patchVersion"] = serde_json::Value::String("1.0.0".to_string());
    response["editMode"] = serde_json::Value::String("structured-line-patch".to_string());
    response["replacementContent"] = serde_json::Value::String(replacement);
    response["operationId"] = serde_json::Value::String(new_vscode_backup_id()?);
    serde_json::to_string(&response)
        .map_err(|_| "Could not encode the structured patch preview.".to_string())
}

fn parse_vscode_file_edit_request(raw_payload: &str) -> Result<(String, String, String), String> {
    if raw_payload.len() > MAX_VSCODE_FILE_EDIT_REQUEST_BYTES {
        return Err("VS Code edit preview request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "VS Code edit preview request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "VS Code edit preview request must be a JSON object.".to_string())?;
    if object.len() != 4 || object.keys().any(|key| {
        key != "adapterId" && key != "projectPath" &&
            key != "relativePath" && key != "replacementContent"
    }) {
        return Err("Edit preview accepts only adapterId, projectPath, relativePath and replacementContent.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode") {
        return Err("File edit preview is currently supported only for VS Code.".to_string());
    }
    let requested_project = object.get("projectPath").and_then(serde_json::Value::as_str)
        .filter(|value| !value.trim().is_empty())
        .map(str::to_string)
        .ok_or_else(|| "Approved VS Code workspace path is missing.".to_string())?;
    let relative_path = object.get("relativePath").and_then(serde_json::Value::as_str)
        .filter(|value| !value.trim().is_empty())
        .map(str::to_string)
        .ok_or_else(|| "One relative file path is required.".to_string())?;
    let replacement = object.get("replacementContent").and_then(serde_json::Value::as_str)
        .ok_or_else(|| "Replacement text is missing.".to_string())?
        .to_string();
    Ok((requested_project, relative_path, replacement))
}

const MAX_INKSCAPE_SVG_BYTES: u64 = 8 * 1024;
const MAX_CREATIVE_EDIT_REQUEST_BYTES: usize = 20 * 1024;

fn contains_svg_event_handler(lower: &str) -> bool {
    let bytes = lower.as_bytes();
    let mut index = 0usize;
    while index < bytes.len() {
        if bytes[index].is_ascii_whitespace() {
            let mut cursor = index + 1;
            if bytes.get(cursor) == Some(&b'o') && bytes.get(cursor + 1) == Some(&b'n') {
                cursor += 2;
                let name_start = cursor;
                while bytes.get(cursor).map(|byte| byte.is_ascii_alphanumeric() || *byte == b'-' || *byte == b'_').unwrap_or(false) {
                    cursor += 1;
                }
                if cursor > name_start {
                    while bytes.get(cursor).map(|byte| byte.is_ascii_whitespace()).unwrap_or(false) { cursor += 1; }
                    if bytes.get(cursor) == Some(&b'=') { return true; }
                }
            }
        }
        index += 1;
    }
    false
}

fn validate_inkscape_svg(content: &str, label: &str) -> Result<(), String> {
    if content.as_bytes().len() > MAX_INKSCAPE_SVG_BYTES as usize {
        return Err(format!("{label} exceeds the 8 KiB Inkscape SVG preview limit."));
    }
    if content.contains('\0') || content.chars().any(|character| character.is_control() && character != '\n' && character != '\r' && character != '\t') {
        return Err(format!("{label} contains binary or unsupported control characters."));
    }
    let lower = content.to_ascii_lowercase();
    if !lower.contains("<svg") || !lower.contains("</svg>") {
        return Err(format!("{label} must contain an SVG root and closing tag."));
    }
    let compact: String = lower.chars().filter(|character| !character.is_whitespace()).collect();
    if ["<!doctype", "<!entity", "<script", "<foreignobject", "javascript:", "data:text/html", "file://", "xlink:href=\"http", "href=\"http", "href='http", "xlink:href='http", "href=\"https", "href='https", "url(http", "url(//", "url(file", "url(data:"]
        .iter().any(|marker| compact.contains(marker)) || contains_svg_event_handler(&lower)
    {
        return Err(format!("{label} contains active script, event-handler, entity or external-reference content; it is not accepted by the safe SVG editor."));
    }
    if !inspect_outbound_payload(content).allowed || contains_vscode_secret_marker(content) {
        return Err(format!("{label} contains a protected sensitive-content pattern."));
    }
    Ok(())
}

/// Produces a review-only Inkscape SVG replacement preview. The file is never modified.
pub fn preview_inkscape_svg_edit(raw_payload: &str) -> Result<String, String> {
    if raw_payload.len() > MAX_CREATIVE_EDIT_REQUEST_BYTES {
        return Err("Creative document edit request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "Creative document edit request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "Creative document edit request must be a JSON object.".to_string())?;
    let expected = ["adapterId", "path", "replacementContent"];
    if object.len() != expected.len() || object.keys().any(|key| !expected.contains(&key.as_str())) {
        return Err("Creative document edit accepts only adapterId, path and replacementContent.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("inkscape") {
        return Err("This creative document editor currently supports Inkscape SVG only.".to_string());
    }
    let requested_path = object.get("path").and_then(serde_json::Value::as_str)
        .filter(|value| !value.trim().is_empty())
        .ok_or_else(|| "One approved absolute SVG file path is required.".to_string())?;
    let replacement = object.get("replacementContent").and_then(serde_json::Value::as_str)
        .ok_or_else(|| "Proposed SVG content is missing.".to_string())?;
    validate_inkscape_svg(replacement, "Proposed SVG")?;

    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let requested = Path::new(requested_path.trim());
    let requested_metadata = fs::symlink_metadata(requested)
        .map_err(|_| "Selected SVG file cannot be inspected.".to_string())?;
    if requested_metadata.file_type().is_symlink() || !requested_metadata.is_file() {
        return Err("Selected SVG must be a regular file, not a symlink or directory.".to_string());
    }
    if requested.extension().and_then(|value| value.to_str()).map(|value| value.eq_ignore_ascii_case("svg")) != Some(true) {
        return Err("The editable Inkscape target must be an uncompressed .svg file; .svgz is verification-only.".to_string());
    }
    let project = validate_project_path("inkscape", requested_path, &roots)?;
    let adapter = find_by_id("inkscape")
        .ok_or_else(|| "Inkscape adapter is unavailable.".to_string())?;
    if !is_installed(adapter, current_platform()) {
        return Err("Inkscape was not detected as installed on this host.".to_string());
    }
    let before_bytes = read_vscode_file_bounded(&project, MAX_INKSCAPE_SVG_BYTES, "Selected SVG document")?;
    let before = String::from_utf8(before_bytes.clone())
        .map_err(|_| "Only UTF-8 SVG documents can be edited.".to_string())?;
    validate_inkscape_svg(&before, "Current SVG")?;
    let base_sha256 = format!("{:x}", Sha256::digest(&before_bytes));
    let replacement_sha256 = format!("{:x}", Sha256::digest(replacement.as_bytes()));
    if base_sha256 == replacement_sha256 {
        return Err("Proposed SVG is identical to the current document; there is nothing to preview.".to_string());
    }
    let file_name = project.file_name().and_then(|value| value.to_str()).unwrap_or("document.svg");
    let preview = format!(
        "INKSCAPE SVG EDIT PREVIEW — NO FILE HAS BEEN CHANGED\nFile: {}\nCurrent SHA-256: {}\nProposed SHA-256: {}\n\n========== CURRENT SVG ==========\n{}\n\n========== PROPOSED SVG ==========\n{}",
        file_name, base_sha256, replacement_sha256, before, replacement
    );
    let response = serde_json::json!({
        "previewVersion": "1.0.0",
        "adapterId": "inkscape",
        "fileName": file_name,
        "path": project.to_string_lossy(),
        "baseSha256": base_sha256,
        "replacementSha256": replacement_sha256,
        "operationId": new_vscode_backup_id()?,
        "preview": preview,
        "writePerformed": false
    });
    serde_json::to_string(&response)
        .map_err(|_| "Could not encode the Inkscape SVG edit preview.".to_string())
}


const MAX_INKSCAPE_WRITE_REQUEST_BYTES: usize = 20 * 1024;
const MAX_INKSCAPE_BACKUP_SCAN_ENTRIES: usize = 128;
const MAX_INKSCAPE_BACKUP_RECORDS: usize = 20;
const MAX_INKSCAPE_BACKUP_STORE_BYTES: u64 = 512 * 1024;
const MAX_INKSCAPE_BACKUP_AGE_MS: u64 = 30 * 24 * 60 * 60 * 1_000;

fn resolve_inkscape_svg_target(requested_path: &str) -> Result<(PathBuf, Vec<PathBuf>), String> {
    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let requested = Path::new(requested_path.trim());
    let metadata = fs::symlink_metadata(requested)
        .map_err(|_| "Selected SVG document cannot be inspected.".to_string())?;
    if metadata.file_type().is_symlink() || !metadata.is_file() {
        return Err("Selected SVG must be a regular file, not a symlink or directory.".to_string());
    }
    let canonical = validate_project_path("inkscape", requested_path, &roots)?;
    if canonical.extension().and_then(|value| value.to_str())
        .map(|value| value.eq_ignore_ascii_case("svg")) != Some(true)
    {
        return Err("Only uncompressed .svg files can be edited; .svgz is verification-only.".to_string());
    }
    let adapter = find_by_id("inkscape").ok_or_else(|| "Inkscape adapter is unavailable.".to_string())?;
    if !is_installed(adapter, current_platform()) {
        return Err("Inkscape was not detected as installed on this host.".to_string());
    }
    Ok((canonical, roots))
}

fn read_inkscape_svg_target(path: &Path, label: &str) -> Result<Vec<u8>, String> {
    let metadata = fs::symlink_metadata(path)
        .map_err(|_| format!("{label} cannot be inspected."))?;
    if metadata.file_type().is_symlink() || !metadata.is_file() {
        return Err(format!("{label} must remain a regular non-symlink file."));
    }
    let bytes = read_vscode_file_bounded(path, MAX_INKSCAPE_SVG_BYTES, label)?;
    let content = String::from_utf8(bytes.clone())
        .map_err(|_| format!("{label} must be UTF-8 SVG text."))?;
    validate_inkscape_svg(&content, label)?;
    Ok(bytes)
}

/// Inkscape recovery records are kept in their own namespace and never masquerade as VS Code edits.
fn inkscape_svg_backup_directory(project: &Path, roots: &[PathBuf]) -> Result<PathBuf, String> {
    let shared = vscode_file_backup_directory(project)?;
    let path = shared.join("inkscape-svg");
    match fs::symlink_metadata(&path) {
        Ok(metadata) if metadata.file_type().is_symlink() || !metadata.is_dir() => {
            return Err("Inkscape backup storage must be a real owner-private directory.".to_string());
        }
        Ok(_) => {}
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => {
            fs::create_dir(&path)
                .map_err(|_| "Could not create the Inkscape backup namespace.".to_string())?;
        }
        Err(_) => return Err("Could not inspect the Inkscape backup namespace.".to_string()),
    }
    #[cfg(unix)]
    {
        use std::os::unix::fs::PermissionsExt;
        fs::set_permissions(&path, fs::Permissions::from_mode(0o700))
            .map_err(|_| "Could not restrict Inkscape backup storage to owner-only access.".to_string())?;
        let mode = fs::metadata(&path)
            .map_err(|_| "Could not verify Inkscape backup permissions.".to_string())?
            .permissions().mode();
        if mode & 0o077 != 0 {
            return Err("Inkscape backup storage is accessible to other users; refusing edits.".to_string());
        }
    }
    let canonical = fs::canonicalize(&path)
        .map_err(|_| "Could not resolve the Inkscape backup namespace.".to_string())?;
    for root in roots {
        let approved = fs::canonicalize(root)
            .map_err(|_| "An approved project root could not be resolved.".to_string())?;
        if canonical.starts_with(&approved) || approved.starts_with(&canonical) {
            return Err("Inkscape backups must remain outside every owner-approved project root.".to_string());
        }
    }
    Ok(canonical)
}

fn ensure_inkscape_backup_capacity(directory: &Path, new_backup_bytes: u64) -> Result<(), String> {
    let now_ms = current_unix_time_ms()?;
    let mut records: std::collections::BTreeMap<String, (Option<PathBuf>, Option<PathBuf>)> =
        std::collections::BTreeMap::new();
    let mut scanned = 0usize;
    for entry in fs::read_dir(directory)
        .map_err(|_| "Could not inspect the protected Inkscape backup store.".to_string())?
    {
        scanned += 1;
        if scanned > MAX_INKSCAPE_BACKUP_SCAN_ENTRIES {
            return Err("Inkscape backup storage exceeds its bounded entry limit.".to_string());
        }
        let entry = entry.map_err(|_| "Could not inspect an Inkscape backup entry.".to_string())?;
        let path = entry.path();
        let name = entry.file_name();
        let name = name.to_str().ok_or_else(|| "Inkscape backup filename is invalid.".to_string())?;
        let (id, extension) = name.rsplit_once('.')
            .ok_or_else(|| "Unexpected entry in the Inkscape backup namespace.".to_string())?;
        if !is_vscode_sha256(id) || !matches!(extension, "bak" | "json") {
            return Err("Unexpected entry in the Inkscape backup namespace; no new edit was started.".to_string());
        }
        let metadata = fs::symlink_metadata(&path)
            .map_err(|_| "Could not inspect an Inkscape backup entry.".to_string())?;
        if metadata.file_type().is_symlink() || !metadata.is_file() {
            return Err("Inkscape backup entries must be regular non-symlink files.".to_string());
        }
        if (extension == "bak" && metadata.len() > MAX_INKSCAPE_SVG_BYTES)
            || (extension == "json" && metadata.len() > BACKUP_MANIFEST_MAX_BYTES)
        {
            return Err("An Inkscape backup entry exceeds its size limit.".to_string());
        }
        let pair = records.entry(id.to_string()).or_insert((None, None));
        let slot = if extension == "bak" { &mut pair.0 } else { &mut pair.1 };
        if slot.is_some() {
            return Err("Duplicate Inkscape backup entry detected.".to_string());
        }
        *slot = Some(path);
    }

    let mut active_records = 0usize;
    let mut active_bytes = 0u64;
    for (id, (backup_path, manifest_path)) in records {
        let (Some(backup_path), Some(manifest_path)) = (backup_path, manifest_path) else {
            return Err("An incomplete Inkscape backup record needs manual inspection; no new edit was started.".to_string());
        };
        let manifest_bytes = read_vscode_file_bounded(
            &manifest_path, BACKUP_MANIFEST_MAX_BYTES, "Inkscape backup manifest"
        )?;
        let manifest: serde_json::Value = serde_json::from_slice(&manifest_bytes)
            .map_err(|_| "An Inkscape backup manifest is invalid.".to_string())?;
        let object = manifest.as_object()
            .ok_or_else(|| "An Inkscape backup manifest is invalid.".to_string())?;
        let base_sha = manifest.get("baseSha256").and_then(serde_json::Value::as_str)
            .filter(|value| is_vscode_sha256(value))
            .ok_or_else(|| "An Inkscape backup manifest has an invalid original hash.".to_string())?;
        if object.len() != 7
            || manifest.get("backupVersion").and_then(serde_json::Value::as_str) != Some("1.0.0")
            || manifest.get("adapterId").and_then(serde_json::Value::as_str) != Some("inkscape")
            || manifest.get("backupId").and_then(serde_json::Value::as_str) != Some(id.as_str())
            || manifest.get("filePath").and_then(serde_json::Value::as_str).map(str::is_empty) != Some(false)
            || !manifest.get("replacementSha256").and_then(serde_json::Value::as_str)
                .map(is_vscode_sha256).unwrap_or(false)
        {
            return Err("An Inkscape backup manifest failed its schema check.".to_string());
        }
        let created_at = manifest.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
            .ok_or_else(|| "An Inkscape backup manifest has no valid timestamp.".to_string())?;
        if now_ms.saturating_sub(created_at) > MAX_INKSCAPE_BACKUP_AGE_MS {
            fs::remove_file(&manifest_path)
                .map_err(|_| "Could not remove an expired Inkscape backup manifest.".to_string())?;
            fs::remove_file(&backup_path)
                .map_err(|_| "Could not remove an expired Inkscape backup file.".to_string())?;
            continue;
        }
        let backup = read_vscode_file_bounded(&backup_path, MAX_INKSCAPE_SVG_BYTES, "Inkscape backup file")?;
        if format!("{:x}", Sha256::digest(&backup)) != base_sha {
            return Err("An Inkscape backup failed its SHA-256 integrity check.".to_string());
        }
        active_records += 1;
        active_bytes = active_bytes
            .saturating_add(fs::metadata(&backup_path).map_err(|_| "Could not inspect backup size.".to_string())?.len())
            .saturating_add(fs::metadata(&manifest_path).map_err(|_| "Could not inspect manifest size.".to_string())?.len());
    }
    let projected_bytes = active_bytes.saturating_add(new_backup_bytes).saturating_add(1_024);
    if active_records >= MAX_INKSCAPE_BACKUP_RECORDS || projected_bytes > MAX_INKSCAPE_BACKUP_STORE_BYTES {
        return Err("Protected Inkscape backup storage is full. Restore or remove older backups before applying another edit.".to_string());
    }
    Ok(())
}

fn parse_inkscape_file_apply_request(raw_payload: &str) -> Result<(String, String, String, String, String), String> {
    if raw_payload.len() > MAX_INKSCAPE_WRITE_REQUEST_BYTES {
        return Err("Inkscape apply request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "Inkscape apply request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "Inkscape apply request must be a JSON object.".to_string())?;
    let expected = ["adapterId", "path", "baseSha256", "replacementSha256", "replacementContent", "operationId"];
    if object.len() != expected.len() || object.keys().any(|key| !expected.contains(&key.as_str())) {
        return Err("Inkscape apply accepts only adapterId, path, baseSha256, replacementSha256, replacementContent and operationId.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("inkscape") {
        return Err("This apply endpoint supports Inkscape SVG only.".to_string());
    }
    let field = |key: &str| -> Result<String, String> {
        object.get(key).and_then(serde_json::Value::as_str)
            .map(str::to_string)
            .ok_or_else(|| format!("Required Inkscape apply field '{key}' is missing or invalid."))
    };
    let path = field("path")?;
    let base_sha = field("baseSha256")?;
    let replacement_sha = field("replacementSha256")?;
    let replacement = field("replacementContent")?;
    let operation_id = field("operationId")?;
    if path.trim().is_empty() || !is_vscode_sha256(&base_sha)
        || !is_vscode_sha256(&replacement_sha) || !is_vscode_sha256(&operation_id)
    {
        return Err("Inkscape path, preview hashes or operation ID are invalid.".to_string());
    }
    Ok((path, base_sha, replacement_sha, replacement, operation_id))
}

fn atomic_replace_inkscape_svg(
    target: &Path,
    replacement: &[u8],
    expected_current_sha256: &str,
    roots: &[PathBuf],
) -> Result<(), String> {
    let requested = target.to_str()
        .ok_or_else(|| "The SVG path is not valid UTF-8.".to_string())?;
    let revalidated = validate_project_path("inkscape", requested, roots)?;
    if revalidated != target {
        return Err("The approved SVG path changed during replacement preparation.".to_string());
    }
    let parent = target.parent().ok_or_else(|| "SVG file has no parent directory.".to_string())?;
    let name = target.file_name().and_then(|value| value.to_str())
        .ok_or_else(|| "SVG filename is not valid UTF-8.".to_string())?;
    let temporary = parent.join(format!(".{name}.ritav-{}.tmp", new_vscode_backup_id()?));
    write_new_vscode_file(&temporary, replacement, 0o600)?;
    let _cleanup = VscodeTemporaryFileCleanup(temporary.clone());
    let permissions = fs::metadata(target)
        .map_err(|_| "Could not inspect the SVG file permissions.".to_string())?.permissions();
    fs::set_permissions(&temporary, permissions)
        .map_err(|_| "Could not preserve the SVG file permissions.".to_string())?;
    let metadata = fs::symlink_metadata(target)
        .map_err(|_| "SVG file disappeared before replacement.".to_string())?;
    if metadata.file_type().is_symlink() || !metadata.is_file() {
        return Err("SVG file became a symlink or non-regular file; replacement was refused.".to_string());
    }
    let current = read_inkscape_svg_target(target, "Current SVG before replacement")?;
    if format!("{:x}", Sha256::digest(&current)) != expected_current_sha256 {
        return Err("SVG changed after preview. Create a fresh preview before applying.".to_string());
    }
    replace_vscode_file_atomically(&temporary, target)
}

pub fn apply_inkscape_svg_edit(raw_payload: &str) -> Result<String, String> {
    let (requested_path, base_sha, replacement_sha, replacement, operation_id) =
        parse_inkscape_file_apply_request(raw_payload)?;
    validate_inkscape_svg(&replacement, "Replacement SVG")?;
    if format!("{:x}", Sha256::digest(replacement.as_bytes())) != replacement_sha {
        return Err("Replacement SVG no longer matches the SHA-256 shown in the preview.".to_string());
    }
    let (target, roots) = resolve_inkscape_svg_target(&requested_path)?;
    let before = read_inkscape_svg_target(&target, "Current SVG")?;
    let current_sha = format!("{:x}", Sha256::digest(&before));
    if current_sha != base_sha {
        return Err("SVG changed after preview. Create a fresh preview before applying.".to_string());
    }
    if current_sha == replacement_sha {
        return Err("The SVG already matches the proposed content; no edit is required.".to_string());
    }
    let backup_directory = inkscape_svg_backup_directory(&target, &roots)?;
    ensure_inkscape_backup_capacity(&backup_directory, before.len() as u64)?;
    let backup_path = backup_directory.join(format!("{operation_id}.bak"));
    let manifest_path = backup_directory.join(format!("{operation_id}.json"));
    let created_at = current_unix_time_ms()?;
    write_new_vscode_file(&backup_path, &before, 0o600)?;
    let manifest = serde_json::json!({
        "backupVersion": "1.0.0",
        "adapterId": "inkscape",
        "backupId": operation_id,
        "filePath": target.to_string_lossy(),
        "baseSha256": base_sha,
        "replacementSha256": replacement_sha,
        "createdAtUnixMs": created_at
    });
    let manifest_bytes = serde_json::to_vec(&manifest)
        .map_err(|_| "Could not encode the protected Inkscape rollback manifest.".to_string())?;
    if let Err(error) = write_new_vscode_file(&manifest_path, &manifest_bytes, 0o600) {
        let _ = fs::remove_file(&backup_path);
        return Err(error);
    }
    sync_vscode_directory(&backup_directory, "Inkscape backup")?;
    if let Err(error) = atomic_replace_inkscape_svg(&target, replacement.as_bytes(), &base_sha, &roots) {
        let unchanged = read_inkscape_svg_target(&target, "SVG after failed apply").ok()
            .map(|bytes| format!("{:x}", Sha256::digest(&bytes)) == base_sha)
            .unwrap_or(false);
        if unchanged {
            let _ = fs::remove_file(&backup_path);
            let _ = fs::remove_file(&manifest_path);
            let _ = sync_vscode_directory(&backup_directory, "Inkscape backup");
        }
        return Err(error);
    }
    let applied = read_inkscape_svg_target(&target, "SVG after apply verification")
        .map_err(|_| "SVG may have been replaced, but post-write verification failed. The protected rollback backup was retained.".to_string())?;
    let applied_sha = format!("{:x}", Sha256::digest(&applied));
    if applied_sha != replacement_sha {
        return Err("Post-write SHA-256 verification failed. The protected rollback backup was retained.".to_string());
    }
    serde_json::to_string(&serde_json::json!({
        "applyVersion": "1.0.0",
        "adapterId": "inkscape",
        "path": target.to_string_lossy(),
        "baseSha256": base_sha,
        "replacementSha256": replacement_sha,
        "backupId": operation_id,
        "writePerformed": true,
        "verified": true,
        "rollbackAvailable": true
    })).map_err(|_| "SVG was applied and verified, but the confirmation response could not be encoded.".to_string())
}

fn parse_inkscape_file_rollback_request(raw_payload: &str) -> Result<(String, String, String, String), String> {
    if raw_payload.len() > 4_096 {
        return Err("Inkscape rollback request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "Inkscape rollback request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "Inkscape rollback request must be a JSON object.".to_string())?;
    let expected = ["adapterId", "path", "backupId", "expectedCurrentSha256", "originalSha256"];
    if object.len() != expected.len() || object.keys().any(|key| !expected.contains(&key.as_str())) {
        return Err("Inkscape rollback accepts only adapterId, path, backupId, expectedCurrentSha256 and originalSha256.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("inkscape") {
        return Err("This rollback endpoint supports Inkscape SVG only.".to_string());
    }
    let field = |key: &str| -> Result<String, String> {
        object.get(key).and_then(serde_json::Value::as_str)
            .map(str::to_string)
            .ok_or_else(|| format!("Required Inkscape rollback field '{key}' is missing or invalid."))
    };
    let path = field("path")?;
    let backup_id = field("backupId")?;
    let expected_sha = field("expectedCurrentSha256")?;
    let original_sha = field("originalSha256")?;
    if path.trim().is_empty() || !is_vscode_sha256(&backup_id)
        || !is_vscode_sha256(&expected_sha) || !is_vscode_sha256(&original_sha)
    {
        return Err("Inkscape rollback path, backup ID or SHA-256 values are invalid.".to_string());
    }
    Ok((path, backup_id, expected_sha, original_sha))
}

pub fn rollback_inkscape_svg_edit(raw_payload: &str) -> Result<String, String> {
    let (requested_path, backup_id, expected_sha, original_sha) =
        parse_inkscape_file_rollback_request(raw_payload)?;
    let (target, roots) = resolve_inkscape_svg_target(&requested_path)?;
    let backup_directory = inkscape_svg_backup_directory(&target, &roots)?;
    let backup_path = backup_directory.join(format!("{backup_id}.bak"));
    let manifest_path = backup_directory.join(format!("{backup_id}.json"));
    let manifest_metadata = match fs::symlink_metadata(&manifest_path) {
        Ok(metadata) => metadata,
        Err(_) => {
            let current = read_inkscape_svg_target(&target, "Current SVG during rollback recovery")?;
            let current_sha = format!("{:x}", Sha256::digest(&current));
            if current_sha == original_sha {
                return serde_json::to_string(&serde_json::json!({
                    "rollbackVersion": "1.0.0",
                    "adapterId": "inkscape",
                    "path": target.to_string_lossy(),
                    "restoredSha256": current_sha,
                    "writePerformed": false,
                    "alreadyRestored": true,
                    "verified": true,
                    "rollbackAvailable": false
                })).map_err(|_| "Already-restored response could not be encoded.".to_string());
            }
            return Err("Protected Inkscape rollback record was not found and the SVG does not match the original hash.".to_string());
        }
    };
    if manifest_metadata.file_type().is_symlink() || !manifest_metadata.is_file()
        || manifest_metadata.len() > BACKUP_MANIFEST_MAX_BYTES
    {
        return Err("Protected Inkscape rollback manifest is unsafe or oversized.".to_string());
    }
    let manifest_bytes = read_vscode_file_bounded(&manifest_path, BACKUP_MANIFEST_MAX_BYTES, "Inkscape rollback manifest")?;
    let manifest: serde_json::Value = serde_json::from_slice(&manifest_bytes)
        .map_err(|_| "Protected Inkscape rollback manifest is invalid.".to_string())?;
    let object = manifest.as_object().ok_or_else(|| "Protected Inkscape rollback manifest is invalid.".to_string())?;
    if object.len() != 7
        || manifest.get("backupVersion").and_then(serde_json::Value::as_str) != Some("1.0.0")
        || manifest.get("adapterId").and_then(serde_json::Value::as_str) != Some("inkscape")
        || manifest.get("backupId").and_then(serde_json::Value::as_str) != Some(backup_id.as_str())
        || manifest.get("filePath").and_then(serde_json::Value::as_str) != Some(target.to_string_lossy().as_ref())
    {
        return Err("Protected Inkscape rollback manifest does not match this SVG and backup ID.".to_string());
    }
    let created_at = manifest.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
        .ok_or_else(|| "Protected Inkscape rollback manifest has an invalid timestamp.".to_string())?;
    if current_unix_time_ms()?.saturating_sub(created_at) > MAX_INKSCAPE_BACKUP_AGE_MS {
        return Err("This Inkscape rollback backup has expired under the 30-day retention policy.".to_string());
    }
    let base_sha = manifest.get("baseSha256").and_then(serde_json::Value::as_str)
        .filter(|value| is_vscode_sha256(value))
        .ok_or_else(|| "Protected Inkscape backup has an invalid original hash.".to_string())?;
    let replacement_sha = manifest.get("replacementSha256").and_then(serde_json::Value::as_str)
        .filter(|value| is_vscode_sha256(value))
        .ok_or_else(|| "Protected Inkscape backup has an invalid applied hash.".to_string())?;
    if base_sha != original_sha || replacement_sha != expected_sha {
        return Err("Rollback confirmation hashes do not match the original Inkscape preview.".to_string());
    }
    let current = read_inkscape_svg_target(&target, "Current SVG before rollback")?;
    let current_sha = format!("{:x}", Sha256::digest(&current));
    if current_sha == base_sha {
        let _ = fs::remove_file(&backup_path);
        let _ = fs::remove_file(&manifest_path);
        sync_vscode_directory(&backup_directory, "Inkscape backup")?;
        return serde_json::to_string(&serde_json::json!({
            "rollbackVersion": "1.0.0",
            "adapterId": "inkscape",
            "path": target.to_string_lossy(),
            "restoredSha256": current_sha,
            "writePerformed": false,
            "alreadyRestored": true,
            "verified": true,
            "rollbackAvailable": false
        })).map_err(|_| "Already-restored response could not be encoded.".to_string());
    }
    if current_sha != expected_sha {
        return Err("The SVG changed after apply. Rollback would overwrite newer edits, so it was refused.".to_string());
    }
    let backup_metadata = fs::symlink_metadata(&backup_path)
        .map_err(|_| "Protected Inkscape backup was not found or was already consumed.".to_string())?;
    if backup_metadata.file_type().is_symlink() || !backup_metadata.is_file()
        || backup_metadata.len() > MAX_INKSCAPE_SVG_BYTES
    {
        return Err("Protected Inkscape backup is unsafe or oversized.".to_string());
    }
    let original = read_vscode_file_bounded(&backup_path, MAX_INKSCAPE_SVG_BYTES, "Protected Inkscape backup")?;
    if format!("{:x}", Sha256::digest(&original)) != base_sha {
        return Err("Protected Inkscape backup failed its SHA-256 integrity check.".to_string());
    }
    let original_text = String::from_utf8(original.clone())
        .map_err(|_| "Protected Inkscape backup is not UTF-8.".to_string())?;
    validate_inkscape_svg(&original_text, "Protected original SVG")?;
    atomic_replace_inkscape_svg(&target, &original, &expected_sha, &roots)?;
    let restored = read_inkscape_svg_target(&target, "Restored SVG during rollback verification")?;
    let restored_sha = format!("{:x}", Sha256::digest(&restored));
    if restored_sha != base_sha {
        return Err("Inkscape rollback verification failed. The protected backup was retained.".to_string());
    }
    fs::remove_file(&backup_path)
        .map_err(|_| "SVG was restored, but the consumed backup file could not be removed.".to_string())?;
    fs::remove_file(&manifest_path)
        .map_err(|_| "SVG was restored, but the consumed rollback manifest could not be removed.".to_string())?;
    sync_vscode_directory(&backup_directory, "Inkscape backup")?;
    serde_json::to_string(&serde_json::json!({
        "rollbackVersion": "1.0.0",
        "adapterId": "inkscape",
        "path": target.to_string_lossy(),
        "restoredSha256": restored_sha,
        "writePerformed": true,
        "alreadyRestored": false,
        "verified": true,
        "rollbackAvailable": false
    })).map_err(|_| "Inkscape rollback completed and verified, but its response could not be encoded.".to_string())
}


/// Generates a review-only before/after preview after the desktop owner has approved
/// the dedicated file-content-write capability. No file is modified by this endpoint.
pub fn preview_vscode_file_edit(raw_payload: &str) -> Result<String, String> {
    let (requested_project, relative_path, replacement) = parse_vscode_file_edit_request(raw_payload)?;
    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path("vscode", &requested_project, &roots)?;
    let adapter = find_by_id("vscode")
        .ok_or_else(|| "VS Code adapter is unavailable.".to_string())?;
    if !is_installed(adapter, current_platform()) {
        return Err("Visual Studio Code was not detected as installed on this host.".to_string());
    }
    let preview = build_vscode_file_edit_preview(&project, &relative_path, &replacement)?;
    let mut response: serde_json::Value = serde_json::from_str(&preview)
        .map_err(|_| "Could not prepare the VS Code edit operation.".to_string())?;
    let operation_id = new_vscode_backup_id()?;
    response["operationId"] = serde_json::Value::String(operation_id);
    serde_json::to_string(&response)
        .map_err(|_| "Could not encode the VS Code edit operation.".to_string())
}


const MAX_VSCODE_FILE_WRITE_REQUEST_BYTES: usize = 18 * 1024;
const BACKUP_MANIFEST_MAX_BYTES: u64 = 8 * 1024;
const MAX_VSCODE_BACKUP_RECORDS: usize = 20;
const MAX_VSCODE_BACKUP_STORE_BYTES: u64 = 512 * 1024;
const MAX_VSCODE_BACKUP_AGE_MS: u64 = 30 * 24 * 60 * 60 * 1_000;
const MAX_VSCODE_BACKUP_SCAN_ENTRIES: usize = 128;

/// Resolve an owner-private directory outside the project. On Unix, permissions are
/// tightened and verified to 0700. Windows uses the current user's LOCALAPPDATA ACL.
fn vscode_file_backup_directory(project: &Path) -> Result<PathBuf, String> {
    let configured = env::var_os("RITAV_FILE_BACKUP_DIR").map(PathBuf::from);
    let path = if let Some(path) = configured {
        if !path.is_absolute() {
            return Err("RITAV_FILE_BACKUP_DIR must be an absolute owner-controlled path.".to_string());
        }
        path
    } else {
        #[cfg(windows)]
        {
            env::var_os("LOCALAPPDATA")
                .map(PathBuf::from)
                .ok_or_else(|| "LOCALAPPDATA is unavailable; configure RITAV_FILE_BACKUP_DIR.".to_string())?
                .join("Ritav").join("PersonalHost").join("file-backups")
        }
        #[cfg(target_os = "macos")]
        {
            env::var_os("HOME")
                .map(PathBuf::from)
                .ok_or_else(|| "HOME is unavailable; configure RITAV_FILE_BACKUP_DIR.".to_string())?
                .join("Library").join("Application Support").join("Ritav").join("PersonalHost").join("file-backups")
        }
        #[cfg(all(unix, not(target_os = "macos")))]
        {
            let root = env::var_os("XDG_STATE_HOME")
                .map(PathBuf::from)
                .or_else(|| env::var_os("HOME").map(|home| PathBuf::from(home).join(".local").join("state")))
                .ok_or_else(|| "No private state directory is available; configure RITAV_FILE_BACKUP_DIR.".to_string())?;
            if !root.is_absolute() {
                return Err("The configured state directory must be absolute.".to_string());
            }
            root.join("ritav").join("personal-host").join("file-backups")
        }
        #[cfg(not(any(windows, unix)))]
        {
            return Err("Secure file backups are not supported on this operating system.".to_string());
        }
    };

    fs::create_dir_all(&path)
        .map_err(|_| "Could not create the owner-private file backup directory.".to_string())?;
    let link_metadata = fs::symlink_metadata(&path)
        .map_err(|_| "Could not inspect the file backup directory.".to_string())?;
    if link_metadata.file_type().is_symlink() || !link_metadata.is_dir() {
        return Err("The file backup directory must be a real directory, not a symlink.".to_string());
    }
    #[cfg(unix)]
    {
        use std::os::unix::fs::PermissionsExt;
        fs::set_permissions(&path, fs::Permissions::from_mode(0o700))
            .map_err(|_| "Could not restrict backup-directory permissions to owner-only.".to_string())?;
        let permissions = fs::metadata(&path)
            .map_err(|_| "Could not verify backup-directory permissions.".to_string())?
            .permissions()
            .mode();
        if permissions & 0o077 != 0 {
            return Err("Backup directory is accessible to group or other users; refusing file edits.".to_string());
        }
    }

    let canonical = fs::canonicalize(&path)
        .map_err(|_| "Could not resolve the file backup directory.".to_string())?;
    let canonical_project = fs::canonicalize(project)
        .map_err(|_| "Could not resolve the selected project.".to_string())?;
    if canonical.starts_with(&canonical_project) || canonical_project.starts_with(&canonical) {
        return Err("The backup directory must be separate from the selected project.".to_string());
    }
    #[cfg(windows)]
    {
        let local_app_data = env::var_os("LOCALAPPDATA")
            .map(PathBuf::from)
            .ok_or_else(|| "LOCALAPPDATA is unavailable; secure Windows backups cannot be verified.".to_string())?;
        let canonical_local_app_data = fs::canonicalize(local_app_data)
            .map_err(|_| "Could not resolve the current user's LOCALAPPDATA directory.".to_string())?;
        if !canonical.starts_with(&canonical_local_app_data) {
            return Err("On Windows, RITAV_FILE_BACKUP_DIR must remain inside the current user's LOCALAPPDATA ACL boundary.".to_string());
        }
    }
    Ok(canonical)
}

fn new_vscode_backup_id() -> Result<String, String> {
    let mut random = [0u8; 32];
    getrandom::getrandom(&mut random)
        .map_err(|_| "The operating-system random generator is unavailable; no file was changed.".to_string())?;
    Ok(random.iter().map(|byte| format!("{:02x}", byte)).collect())
}

struct VscodeTemporaryFileCleanup(PathBuf);

impl Drop for VscodeTemporaryFileCleanup {
    fn drop(&mut self) {
        let _ = fs::remove_file(&self.0);
    }
}

fn read_vscode_file_bounded(path: &Path, max_bytes: u64, label: &str) -> Result<Vec<u8>, String> {
    let mut reader = File::open(path)
        .map_err(|_| format!("{label} could not be opened."))?
        .take(max_bytes.saturating_add(1));
    let mut bytes = Vec::with_capacity(max_bytes.min(16 * 1024) as usize);
    reader.read_to_end(&mut bytes)
        .map_err(|_| format!("{label} could not be read."))?;
    if bytes.len() as u64 > max_bytes {
        return Err(format!("{label} exceeds its {} byte limit.", max_bytes));
    }
    Ok(bytes)
}

fn current_unix_time_ms() -> Result<u64, String> {
    let duration = SystemTime::now().duration_since(UNIX_EPOCH)
        .map_err(|_| "System clock is before the Unix epoch; backup retention cannot be evaluated.".to_string())?;
    Ok(duration.as_millis().min(u64::MAX as u128) as u64)
}

/// Expired backups are pruned; live backups are never evicted to make room for a new edit.
/// A damaged or ambiguous backup entry blocks new writes rather than being deleted silently.
fn cleanup_expired_vscode_backups(directory: &Path, new_backup_bytes: u64) -> Result<(), String> {
    let now_ms = current_unix_time_ms()?;
    let mut records: Vec<(String, Option<PathBuf>, Option<PathBuf>)> = Vec::new();
    let mut scanned = 0usize;

    for entry in fs::read_dir(directory)
        .map_err(|_| "Could not enumerate the protected backup directory.".to_string())?
    {
        scanned += 1;
        if scanned > MAX_VSCODE_BACKUP_SCAN_ENTRIES {
            return Err("Protected backup directory has too many entries; no new file edit was started.".to_string());
        }
        let entry = entry.map_err(|_| "Could not inspect a protected backup entry.".to_string())?;
        let path = entry.path();
        let name = entry.file_name();
        let Some(name) = name.to_str() else { continue; };
        let Some((id, extension)) = name.rsplit_once('.') else { continue; };
        if extension != "bak" && extension != "json" { continue; }
        if !is_vscode_sha256(id) {
            return Err("Protected backup directory contains an unexpected backup filename; no new file edit was started.".to_string());
        }
        let existing_index = records.iter().position(|record| record.0 == id);
        let record_index = match existing_index {
            Some(index) => index,
            None => {
                records.push((id.to_string(), None, None));
                records.len() - 1
            }
        };
        let record = &mut records[record_index];
        let slot = if extension == "bak" { &mut record.1 } else { &mut record.2 };
        if slot.is_some() {
            return Err("Protected backup directory contains duplicate operation files.".to_string());
        }
        let metadata = fs::symlink_metadata(&path)
            .map_err(|_| "Could not inspect a protected backup file.".to_string())?;
        if metadata.file_type().is_symlink() || !metadata.is_file() {
            return Err("Protected backup entries must be regular non-symlink files.".to_string());
        }
        if (extension == "bak" && metadata.len() > MAX_VSCODE_FILE_READ_BYTES)
            || (extension == "json" && metadata.len() > BACKUP_MANIFEST_MAX_BYTES)
        {
            return Err("A protected backup entry exceeds its size limit.".to_string());
        }
        *slot = Some(path);
    }

    let mut active_records = 0usize;
    let mut active_bytes = 0u64;
    for (backup_id, backup_path, manifest_path) in records {
        match (backup_path, manifest_path) {
            (Some(backup), Some(manifest_path)) => {
                let manifest_bytes = read_vscode_file_bounded(
                    &manifest_path,
                    BACKUP_MANIFEST_MAX_BYTES,
                    "Protected rollback record"
                )?;
                let manifest: serde_json::Value = serde_json::from_slice(&manifest_bytes)
                    .map_err(|_| "Protected rollback record is invalid; no new file edit was started.".to_string())?;
                let object = manifest.as_object()
                    .ok_or_else(|| "Protected rollback record is invalid.".to_string())?;
                let base_sha = manifest.get("baseSha256").and_then(serde_json::Value::as_str)
                    .filter(|value| is_vscode_sha256(value))
                    .ok_or_else(|| "Protected rollback record has an invalid original hash.".to_string())?;
                let replacement_sha = manifest.get("replacementSha256").and_then(serde_json::Value::as_str)
                    .filter(|value| is_vscode_sha256(value))
                    .ok_or_else(|| "Protected rollback record has an invalid applied hash.".to_string())?;
                if object.len() != 8
                    || manifest.get("backupVersion").and_then(serde_json::Value::as_str) != Some("1.0.0")
                    || manifest.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode")
                    || manifest.get("backupId").and_then(serde_json::Value::as_str) != Some(backup_id.as_str())
                    || manifest.get("projectPath").and_then(serde_json::Value::as_str).map(str::is_empty) != Some(false)
                    || manifest.get("relativePath").and_then(serde_json::Value::as_str).map(str::is_empty) != Some(false)
                {
                    return Err("Protected rollback record does not match its backup filename or schema.".to_string());
                }
                let created_at = manifest.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
                    .ok_or_else(|| "Protected rollback record has no valid creation time.".to_string())?;
                let age_ms = now_ms.saturating_sub(created_at);
                if age_ms > MAX_VSCODE_BACKUP_AGE_MS {
                    fs::remove_file(&backup)
                        .map_err(|_| "Could not remove an expired protected backup.".to_string())?;
                    fs::remove_file(&manifest_path)
                        .map_err(|_| "Could not remove an expired rollback record.".to_string())?;
                    continue;
                }
                let stored_backup = read_vscode_file_bounded(
                    &backup,
                    MAX_VSCODE_FILE_READ_BYTES,
                    "Protected backup file"
                )?;
                if format!("{:x}", Sha256::digest(&stored_backup)) != base_sha {
                    return Err("Protected backup integrity check failed during retention inspection.".to_string());
                }
                let backup_meta = fs::symlink_metadata(&backup)
                    .map_err(|_| "Protected backup file disappeared during retention inspection.".to_string())?;
                let manifest_meta = fs::symlink_metadata(&manifest_path)
                    .map_err(|_| "Protected rollback record disappeared during retention inspection.".to_string())?;
                active_records += 1;
                active_bytes = active_bytes.saturating_add(backup_meta.len()).saturating_add(manifest_meta.len());
            }
            (Some(orphan_backup), None) => {
                // Apply writes the manifest before touching the project file, so an orphan
                // backup can only be left by an interrupted pre-apply operation.
                fs::remove_file(&orphan_backup)
                    .map_err(|_| "Could not remove an orphaned pre-apply backup.".to_string())?;
            }
            (None, Some(orphan_manifest)) => {
                // A manifest without its data file cannot be used for rollback.
                fs::remove_file(&orphan_manifest)
                    .map_err(|_| "Could not remove an orphaned rollback manifest.".to_string())?;
            }
            (None, None) => {}
        }
    }

    let projected_bytes = active_bytes
        .saturating_add(new_backup_bytes)
        .saturating_add(1_024);
    if active_records >= MAX_VSCODE_BACKUP_RECORDS || projected_bytes > MAX_VSCODE_BACKUP_STORE_BYTES {
        return Err(format!(
            "Protected backup storage is full ({} records, {} bytes). Roll back or remove old backups before applying another edit.",
            active_records,
            active_bytes
        ));
    }
    Ok(())
}

fn sync_vscode_directory(path: &Path, label: &str) -> Result<(), String> {
    #[cfg(unix)]
    {
        let directory = File::open(path)
            .map_err(|_| format!("Could not open the {label} directory for sync."))?;
        directory.sync_all()
            .map_err(|_| format!("Could not sync the {label} directory metadata."))?;
    }
    #[cfg(not(unix))]
    {
        let _ = (path, label);
        // Windows file handles are synced individually. Standard Rust does not expose a
        // portable directory FlushFileBuffers operation, so do not claim directory durability.
    }
    Ok(())
}

fn write_new_vscode_file(path: &Path, bytes: &[u8], unix_mode: u32) -> Result<(), String> {
    let mut options = OpenOptions::new();
    options.write(true).create_new(true);
    #[cfg(unix)]
    {
        use std::os::unix::fs::OpenOptionsExt;
        options.mode(unix_mode);
    }
    let mut file = options.open(path)
        .map_err(|_| "Could not create a protected backup or temporary file.".to_string())?;
    if let Err(_) = file.write_all(bytes).and_then(|_| file.sync_all()) {
        let _ = fs::remove_file(path);
        return Err("Could not fully write and sync the protected backup or temporary file.".to_string());
    }
    Ok(())
}

fn replace_vscode_file_atomically(source: &Path, target: &Path) -> Result<(), String> {
    #[cfg(unix)]
    {
        fs::rename(source, target)
            .map_err(|_| "The operating system could not atomically replace the selected file.".to_string())?;
    }
    #[cfg(windows)]
    {
        use std::os::windows::ffi::OsStrExt;
        #[link(name = "Kernel32")]
        extern "system" {
            fn ReplaceFileW(
                replaced_file_name: *const u16,
                replacement_file_name: *const u16,
                backup_file_name: *const u16,
                replace_flags: u32,
                exclude: *mut std::ffi::c_void,
                reserved: *mut std::ffi::c_void,
            ) -> i32;
        }
        let target_wide: Vec<u16> = target.as_os_str().encode_wide().chain(std::iter::once(0)).collect();
        let source_wide: Vec<u16> = source.as_os_str().encode_wide().chain(std::iter::once(0)).collect();
        let replaced = unsafe {
            ReplaceFileW(
                target_wide.as_ptr(),
                source_wide.as_ptr(),
                std::ptr::null(),
                0,
                std::ptr::null_mut(),
                std::ptr::null_mut(),
            )
        };
        if replaced == 0 {
            return Err(format!("Windows could not atomically replace the selected file: {}", std::io::Error::last_os_error()));
        }
    }
    #[cfg(not(any(unix, windows)))]
    {
        let _ = (source, target);
        return Err("Atomic file replacement is not supported on this operating system.".to_string());
    }
    #[cfg(unix)]
    if let Some(parent) = target.parent() {
        sync_vscode_directory(parent, "project")?;
    }
    Ok(())
}

/// Write to a same-directory temporary file and replace only when the old SHA still matches.
/// This keeps the rename on the same volume and fails closed on source drift.
fn atomic_replace_vscode_file(
    project: &Path,
    relative_path: &str,
    target: &Path,
    content: &[u8],
    expected_current_sha256: &str,
    original_permissions: fs::Permissions,
) -> Result<(), String> {
    let parent = target.parent()
        .ok_or_else(|| "Selected file has no parent directory.".to_string())?;
    let name = target.file_name()
        .and_then(|value| value.to_str())
        .ok_or_else(|| "Selected file name is not valid UTF-8.".to_string())?;
    let nonce = new_vscode_backup_id()?;
    let temporary = parent.join(format!(".{name}.ritav-{nonce}.tmp"));
    write_new_vscode_file(&temporary, content, 0o600)?;
    let _temporary_cleanup = VscodeTemporaryFileCleanup(temporary.clone());
    if fs::set_permissions(&temporary, original_permissions).is_err() {
        let _ = fs::remove_file(&temporary);
        return Err("Could not preserve the selected file's permissions.".to_string());
    }

    let revalidated = match resolve_vscode_file_path(project, relative_path) {
        Ok(path) => path,
        Err(error) => {
            let _ = fs::remove_file(&temporary);
            return Err(error);
        }
    };
    if revalidated.as_path() != target {
        let _ = fs::remove_file(&temporary);
        return Err("Selected file path changed during replacement preparation.".to_string());
    }
    let link_metadata = fs::symlink_metadata(target)
        .map_err(|_| "Selected file disappeared before replacement.".to_string())?;
    if link_metadata.file_type().is_symlink() || !link_metadata.is_file() {
        let _ = fs::remove_file(&temporary);
        return Err("Selected file became a symlink or non-regular file; no replacement was made.".to_string());
    }
    let mut current_reader = File::open(target)
        .map_err(|_| "Could not re-open the selected file immediately before replacement.".to_string())?
        .take(MAX_VSCODE_FILE_READ_BYTES + 1);
    let mut current = Vec::with_capacity(MAX_VSCODE_FILE_READ_BYTES as usize);
    current_reader.read_to_end(&mut current)
        .map_err(|_| "Could not re-read the selected file immediately before replacement.".to_string())?;
    if current.len() as u64 > MAX_VSCODE_FILE_READ_BYTES {
        let _ = fs::remove_file(&temporary);
        return Err("The selected file grew beyond the 16 KiB limit before replacement.".to_string());
    }
    let current_sha256 = format!("{:x}", Sha256::digest(&current));
    if current_sha256 != expected_current_sha256 {
        let _ = fs::remove_file(&temporary);
        return Err("The selected file changed after preview. Create a new preview before applying.".to_string());
    }
    if let Err(error) = replace_vscode_file_atomically(&temporary, target) {
        let _ = fs::remove_file(&temporary);
        return Err(error);
    }
    Ok(())
}

fn parse_vscode_file_apply_request(raw_payload: &str) -> Result<(String, String, String, String, String, String), String> {
    if raw_payload.len() > MAX_VSCODE_FILE_WRITE_REQUEST_BYTES {
        return Err("VS Code file-apply request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "VS Code file-apply request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "VS Code file-apply request must be a JSON object.".to_string())?;
    let expected = ["adapterId", "projectPath", "relativePath", "baseSha256", "replacementSha256", "replacementContent", "operationId"];
    if object.len() != expected.len() || object.keys().any(|key| !expected.contains(&key.as_str())) {
        return Err("File apply accepts only adapterId, projectPath, relativePath, baseSha256, replacementSha256, replacementContent and operationId.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode") {
        return Err("File apply is currently supported only for VS Code.".to_string());
    }
    let string_field = |key: &str| -> Result<String, String> {
        object.get(key).and_then(serde_json::Value::as_str)
            .map(str::to_string)
            .ok_or_else(|| format!("Required file-apply field '{key}' is missing or invalid."))
    };
    let project = string_field("projectPath")?;
    let relative = string_field("relativePath")?;
    let base_sha = string_field("baseSha256")?;
    let replacement_sha = string_field("replacementSha256")?;
    let replacement = string_field("replacementContent")?;
    let operation_id = string_field("operationId")?;
    if project.trim().is_empty() || relative.trim().is_empty() {
        return Err("Approved project path and relative file path are required.".to_string());
    }
    if !is_vscode_sha256(&base_sha) || !is_vscode_sha256(&replacement_sha) || !is_vscode_sha256(&operation_id) {
        return Err("Preview SHA-256 values and operation ID must be 64 lowercase hexadecimal characters.".to_string());
    }
    Ok((project, relative, base_sha, replacement_sha, replacement, operation_id))
}

fn is_vscode_sha256(value: &str) -> bool {
    value.len() == 64 && value.bytes().all(|byte| byte.is_ascii_digit() || (b'a'..=b'f').contains(&byte))
}

fn validate_vscode_text_safety(content: &str, label: &str) -> Result<(), String> {
    if content.chars().any(|character| {
        character == '\0' || (character.is_control() && character != '\n' && character != '\r' && character != '\t')
    }) {
        return Err(format!("{label} must be plain UTF-8 text without binary/control characters."));
    }
    if !inspect_outbound_payload(content).allowed || contains_vscode_secret_marker(content) {
        return Err(format!("{label} contains a protected sensitive-content pattern; no file was changed."));
    }
    Ok(())
}

fn validate_vscode_edit_text(content: &str, label: &str) -> Result<(), String> {
    if content.as_bytes().len() > MAX_VSCODE_FILE_EDIT_CONTENT_BYTES {
        return Err(format!("{label} exceeds the 8 KiB content limit."));
    }
    validate_vscode_text_safety(content, label)
}

/// Applies exactly the reviewed full-file replacement after fresh controller confirmation.
/// Source and replacement hashes are checked again on the host; the original is backed up first.
pub fn apply_vscode_file_edit(raw_payload: &str) -> Result<String, String> {
    let (requested_project, relative_path, base_sha, replacement_sha, replacement, operation_id) =
        parse_vscode_file_apply_request(raw_payload)?;
    validate_vscode_edit_text(&replacement, "Replacement text")?;
    if format!("{:x}", Sha256::digest(replacement.as_bytes())) != replacement_sha {
        return Err("Replacement content no longer matches the SHA-256 shown in the preview.".to_string());
    }

    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path("vscode", &requested_project, &roots)?;
    let adapter = find_by_id("vscode").ok_or_else(|| "VS Code adapter is unavailable.".to_string())?;
    if !is_installed(adapter, current_platform()) {
        return Err("Visual Studio Code was not detected as installed on this host.".to_string());
    }
    let resolved = resolve_vscode_file_path(&project, &relative_path)?;
    let before = read_vscode_file_bounded(&resolved, MAX_VSCODE_FILE_READ_BYTES, "The selected source file")?;
    let before_text = String::from_utf8(before.clone())
        .map_err(|_| "Only UTF-8 text files can be edited.".to_string())?;
    validate_vscode_text_safety(&before_text, "Current file")?;
    let current_sha = format!("{:x}", Sha256::digest(&before));
    if current_sha != base_sha {
        return Err("The selected file changed after preview. Create a new preview before applying.".to_string());
    }
    let permissions = fs::metadata(&resolved)
        .map_err(|_| "Could not inspect the selected file permissions.".to_string())?
        .permissions();

    let backup_directory = vscode_file_backup_directory(&project)?;
    let backup_id = operation_id;
    cleanup_expired_vscode_backups(&backup_directory, before.len() as u64)?;
    let backup_path = backup_directory.join(format!("{backup_id}.bak"));
    let manifest_path = backup_directory.join(format!("{backup_id}.json"));
    write_new_vscode_file(&backup_path, &before, 0o600)?;
    let created_at_unix_ms = current_unix_time_ms()?;
    let manifest = serde_json::json!({
        "backupVersion": "1.0.0",
        "adapterId": "vscode",
        "backupId": backup_id,
        "projectPath": project.to_string_lossy(),
        "relativePath": relative_path,
        "baseSha256": base_sha,
        "replacementSha256": replacement_sha,
        "createdAtUnixMs": created_at_unix_ms
    });
    let manifest_bytes = serde_json::to_vec(&manifest)
        .map_err(|_| "Could not encode the protected rollback manifest.".to_string())?;
    if let Err(error) = write_new_vscode_file(&manifest_path, &manifest_bytes, 0o600) {
        let _ = fs::remove_file(&backup_path);
        return Err(error);
    }
    if let Err(error) = sync_vscode_directory(&backup_directory, "backup") {
        let _ = fs::remove_file(&backup_path);
        let _ = fs::remove_file(&manifest_path);
        return Err(error);
    }
    if let Err(error) = atomic_replace_vscode_file(&project, &relative_path, &resolved, replacement.as_bytes(), &base_sha, permissions) {
        let current_after = read_vscode_file_bounded(&resolved, MAX_VSCODE_FILE_READ_BYTES, "The selected file after failed replacement").ok();
        let unchanged = current_after
            .as_ref()
            .map(|bytes| format!("{:x}", Sha256::digest(bytes)) == base_sha)
            .unwrap_or(false);
        if unchanged {
            let _ = fs::remove_file(&backup_path);
            let _ = fs::remove_file(&manifest_path);
            let _ = sync_vscode_directory(&backup_directory, "backup");
        }
        return Err(error);
    }

    let applied = read_vscode_file_bounded(
        &resolved,
        MAX_VSCODE_FILE_EDIT_CONTENT_BYTES as u64,
        "The replaced file during post-write verification"
    ).map_err(|_| "File replacement may have completed but post-write verification could not read the bounded file. A protected rollback backup was retained.".to_string())?;
    let applied_sha = format!("{:x}", Sha256::digest(&applied));
    if applied_sha != replacement_sha {
        return Err("Post-write SHA-256 verification failed. The protected rollback backup was retained for recovery.".to_string());
    }
    let response = serde_json::json!({
        "applyVersion": "1.0.0",
        "adapterId": "vscode",
        "relativePath": relative_path,
        "baseSha256": base_sha,
        "replacementSha256": replacement_sha,
        "backupId": backup_id,
        "writePerformed": true,
        "verified": true,
        "rollbackAvailable": true
    });
    serde_json::to_string(&response)
        .map_err(|_| "File was applied and verified, but the success response could not be encoded.".to_string())
}


const MAX_VSCODE_BACKUP_LIST_REQUEST_BYTES: usize = 4 * 1024;

/// Lists backup metadata for one owner-approved VS Code workspace. File contents never leave the host.
pub fn list_vscode_file_backups(raw_payload: &str) -> Result<String, String> {
    if raw_payload.len() > MAX_VSCODE_BACKUP_LIST_REQUEST_BYTES {
        return Err("VS Code backup-list request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "VS Code backup-list request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "VS Code backup-list request must be a JSON object.".to_string())?;
    if object.len() != 2 || object.keys().any(|key| key != "adapterId" && key != "projectPath") {
        return Err("Backup listing accepts only adapterId and projectPath.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode") {
        return Err("Backup listing is currently supported only for VS Code.".to_string());
    }
    let requested_project = object.get("projectPath").and_then(serde_json::Value::as_str)
        .ok_or_else(|| "Approved project path is required.".to_string())?;
    if requested_project.trim().is_empty() {
        return Err("Approved project path is required.".to_string());
    }

    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path("vscode", requested_project, &roots)?;
    let backup_directory = vscode_file_backup_directory(&project)?;
    let now_ms = current_unix_time_ms()?;
    let mut scanned = 0usize;
    let mut items: Vec<serde_json::Value> = Vec::new();

    for entry in fs::read_dir(&backup_directory)
        .map_err(|_| "Could not enumerate the protected backup directory.".to_string())?
    {
        scanned += 1;
        if scanned > MAX_VSCODE_BACKUP_SCAN_ENTRIES {
            return Err("Protected backup directory has too many entries to list safely.".to_string());
        }
        let entry = entry.map_err(|_| "Could not inspect a protected backup entry.".to_string())?;
        let path = entry.path();
        let Some(file_name) = entry.file_name().to_str().map(str::to_string) else { continue; };
        let Some((backup_id, extension)) = file_name.rsplit_once('.') else { continue; };
        if extension != "json" { continue; }
        if !is_vscode_sha256(backup_id) {
            return Err("Protected backup directory contains an unexpected manifest filename.".to_string());
        }
        let manifest_metadata = fs::symlink_metadata(&path)
            .map_err(|_| "Could not inspect a protected rollback record.".to_string())?;
        if manifest_metadata.file_type().is_symlink() || !manifest_metadata.is_file()
            || manifest_metadata.len() > BACKUP_MANIFEST_MAX_BYTES
        {
            return Err("A protected rollback record is unsafe or exceeds its size limit.".to_string());
        }
        let manifest_bytes = read_vscode_file_bounded(
            &path,
            BACKUP_MANIFEST_MAX_BYTES,
            "Protected rollback record"
        )?;
        let manifest: serde_json::Value = serde_json::from_slice(&manifest_bytes)
            .map_err(|_| "A protected rollback record is invalid.".to_string())?;
        let manifest_object = manifest.as_object()
            .ok_or_else(|| "A protected rollback record is invalid.".to_string())?;
        if manifest_object.len() != 8
            || manifest.get("backupVersion").and_then(serde_json::Value::as_str) != Some("1.0.0")
            || manifest.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode")
            || manifest.get("backupId").and_then(serde_json::Value::as_str) != Some(backup_id)
        {
            return Err("A protected rollback record does not match its filename.".to_string());
        }
        if manifest.get("projectPath").and_then(serde_json::Value::as_str)
            != Some(project.to_string_lossy().as_ref())
        {
            continue;
        }
        let created_at = manifest.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
            .ok_or_else(|| "A protected rollback record has an invalid creation timestamp.".to_string())?;
        if now_ms.saturating_sub(created_at) > MAX_VSCODE_BACKUP_AGE_MS {
            continue;
        }
        let relative_path = manifest.get("relativePath").and_then(serde_json::Value::as_str)
            .filter(|value| !value.trim().is_empty())
            .ok_or_else(|| "A protected rollback record has an invalid relative path.".to_string())?;
        let base_sha = manifest.get("baseSha256").and_then(serde_json::Value::as_str)
            .filter(|value| is_vscode_sha256(value))
            .ok_or_else(|| "A protected rollback record has an invalid original hash.".to_string())?;
        let replacement_sha = manifest.get("replacementSha256").and_then(serde_json::Value::as_str)
            .filter(|value| is_vscode_sha256(value))
            .ok_or_else(|| "A protected rollback record has an invalid applied hash.".to_string())?;

        let backup_path = backup_directory.join(format!("{backup_id}.bak"));
        let backup_metadata = fs::symlink_metadata(&backup_path)
            .map_err(|_| "A protected backup data file is missing.".to_string())?;
        if backup_metadata.file_type().is_symlink() || !backup_metadata.is_file()
            || backup_metadata.len() > MAX_VSCODE_FILE_READ_BYTES
        {
            return Err("A protected backup data file is unsafe or exceeds its size limit.".to_string());
        }
        let backup_bytes = read_vscode_file_bounded(
            &backup_path,
            MAX_VSCODE_FILE_READ_BYTES,
            "Protected backup file"
        )?;
        if format!("{:x}", Sha256::digest(&backup_bytes)) != base_sha {
            return Err("A protected backup failed its original SHA-256 integrity check.".to_string());
        }

        let current_status = match resolve_vscode_file_path(&project, relative_path) {
            Ok(file) => match read_vscode_file_bounded(&file, MAX_VSCODE_FILE_READ_BYTES, "Current project file") {
                Ok(bytes) if format!("{:x}", Sha256::digest(&bytes)) == replacement_sha => "ready",
                Ok(_) => "changed",
                Err(_) => "missing-or-unreadable",
            },
            Err(_) => "missing-or-unreadable",
        };
        items.push(serde_json::json!({
            "backupId": backup_id,
            "projectPath": project.to_string_lossy(),
            "relativePath": relative_path,
            "baseSha256": base_sha,
            "replacementSha256": replacement_sha,
            "createdAtUnixMs": created_at,
            "canRollback": current_status == "ready",
            "status": current_status
        }));
        if items.len() > MAX_VSCODE_BACKUP_RECORDS {
            return Err("Protected backup listing exceeds the maximum record count.".to_string());
        }
    }

    items.sort_by(|left, right| {
        right.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
            .unwrap_or(0)
            .cmp(&left.get("createdAtUnixMs").and_then(serde_json::Value::as_u64).unwrap_or(0))
    });
    serde_json::to_string(&serde_json::json!({
        "backupListVersion": "1.0.0",
        "adapterId": "vscode",
        "requestedProjectPath": requested_project,
        "projectPath": project.to_string_lossy(),
        "count": items.len(),
        "items": items
    })).map_err(|_| "Could not encode the protected backup listing.".to_string())
}

fn parse_vscode_file_rollback_request(raw_payload: &str) -> Result<(String, String, String, String, String), String> {
    if raw_payload.len() > 4_096 {
        return Err("VS Code rollback request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "VS Code rollback request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "VS Code rollback request must be a JSON object.".to_string())?;
    let expected = ["adapterId", "projectPath", "relativePath", "backupId", "expectedCurrentSha256", "originalSha256"];
    if object.len() != expected.len() || object.keys().any(|key| !expected.contains(&key.as_str())) {
        return Err("Rollback accepts only adapterId, projectPath, relativePath, backupId, expectedCurrentSha256 and originalSha256.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode") {
        return Err("Rollback is currently supported only for VS Code.".to_string());
    }
    let string_field = |key: &str| -> Result<String, String> {
        object.get(key).and_then(serde_json::Value::as_str)
            .map(str::to_string)
            .ok_or_else(|| format!("Required rollback field '{key}' is missing or invalid."))
    };
    let project = string_field("projectPath")?;
    let relative = string_field("relativePath")?;
    let backup_id = string_field("backupId")?;
    let expected_sha = string_field("expectedCurrentSha256")?;
    let original_sha = string_field("originalSha256")?;
    if project.trim().is_empty() || relative.trim().is_empty()
        || !is_vscode_sha256(&backup_id) || !is_vscode_sha256(&expected_sha)
        || !is_vscode_sha256(&original_sha)
    {
        return Err("Rollback path, backup ID or SHA-256 values are invalid.".to_string());
    }
    Ok((project, relative, backup_id, expected_sha, original_sha))
}

/// Restores a one-use protected backup only when the file still matches the applied SHA.
pub fn rollback_vscode_file_edit(raw_payload: &str) -> Result<String, String> {
    let (requested_project, relative_path, backup_id, expected_current_sha, requested_original_sha) =
        parse_vscode_file_rollback_request(raw_payload)?;
    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path("vscode", &requested_project, &roots)?;
    let backup_directory = vscode_file_backup_directory(&project)?;
    let backup_path = backup_directory.join(format!("{backup_id}.bak"));
    let manifest_path = backup_directory.join(format!("{backup_id}.json"));
    let manifest_metadata = match fs::symlink_metadata(&manifest_path) {
        Ok(metadata) => metadata,
        Err(_) => {
            let resolved = resolve_vscode_file_path(&project, &relative_path)?;
            let current = read_vscode_file_bounded(&resolved, MAX_VSCODE_FILE_READ_BYTES, "Current file during rollback recovery")?;
            let current_sha = format!("{:x}", Sha256::digest(&current));
            if current_sha == requested_original_sha {
                let response = serde_json::json!({
                    "rollbackVersion": "1.0.0",
                    "adapterId": "vscode",
                    "relativePath": relative_path,
                    "restoredSha256": current_sha,
                    "writePerformed": false,
                    "alreadyRestored": true,
                    "verified": true,
                    "rollbackAvailable": false
                });
                return serde_json::to_string(&response)
                    .map_err(|_| "Already-restored response could not be encoded.".to_string());
            }
            return Err("Protected rollback record was not found and the file does not match the original SHA-256.".to_string());
        }
    };
    if manifest_metadata.file_type().is_symlink() || !manifest_metadata.is_file()
        || manifest_metadata.len() > BACKUP_MANIFEST_MAX_BYTES
    {
        return Err("Protected rollback record is unsafe or exceeds its size limit.".to_string());
    }
    let manifest_bytes = read_vscode_file_bounded(&manifest_path, BACKUP_MANIFEST_MAX_BYTES, "Protected rollback record")?;
    let manifest: serde_json::Value = serde_json::from_slice(&manifest_bytes)
        .map_err(|_| "Protected rollback record is invalid.".to_string())?;
    let object = manifest.as_object()
        .ok_or_else(|| "Protected rollback record is invalid.".to_string())?;
    if object.len() != 8
        || manifest.get("backupVersion").and_then(serde_json::Value::as_str) != Some("1.0.0")
        || manifest.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode")
        || manifest.get("backupId").and_then(serde_json::Value::as_str) != Some(backup_id.as_str())
        || manifest.get("projectPath").and_then(serde_json::Value::as_str) != Some(project.to_string_lossy().as_ref())
        || manifest.get("relativePath").and_then(serde_json::Value::as_str) != Some(relative_path.as_str())
    {
        return Err("Protected rollback record does not match this project and file.".to_string());
    }
    let created_at = manifest.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
        .ok_or_else(|| "Protected rollback record has no valid creation time.".to_string())?;
    if current_unix_time_ms()?.saturating_sub(created_at) > MAX_VSCODE_BACKUP_AGE_MS {
        return Err("This protected backup has expired under the 30-day retention policy.".to_string());
    }
    let base_sha = manifest.get("baseSha256").and_then(serde_json::Value::as_str)
        .filter(|value| is_vscode_sha256(value))
        .ok_or_else(|| "Protected rollback record has an invalid original hash.".to_string())?;
    let applied_sha = manifest.get("replacementSha256").and_then(serde_json::Value::as_str)
        .filter(|value| is_vscode_sha256(value))
        .ok_or_else(|| "Protected rollback record has an invalid applied hash.".to_string())?;
    if applied_sha != expected_current_sha || base_sha != requested_original_sha {
        return Err("Rollback confirmation hashes do not match the original apply operation.".to_string());
    }

    let resolved = resolve_vscode_file_path(&project, &relative_path)?;
    let current = read_vscode_file_bounded(&resolved, MAX_VSCODE_FILE_READ_BYTES, "Current file before rollback")?;
    let current_sha = format!("{:x}", Sha256::digest(&current));
    if current_sha == base_sha {
        let _ = fs::remove_file(&backup_path);
        let _ = fs::remove_file(&manifest_path);
        sync_vscode_directory(&backup_directory, "backup")?;
        let response = serde_json::json!({
            "rollbackVersion": "1.0.0",
            "adapterId": "vscode",
            "relativePath": relative_path,
            "restoredSha256": current_sha,
            "writePerformed": false,
            "alreadyRestored": true,
            "verified": true,
            "rollbackAvailable": false
        });
        return serde_json::to_string(&response)
            .map_err(|_| "Already-restored response could not be encoded.".to_string());
    }
    if current_sha != expected_current_sha {
        return Err("The file changed after apply. Rollback would overwrite newer edits, so it was refused.".to_string());
    }

    let backup_metadata = fs::symlink_metadata(&backup_path)
        .map_err(|_| "Protected backup file was not found or was already used.".to_string())?;
    if backup_metadata.file_type().is_symlink() || !backup_metadata.is_file()
        || backup_metadata.len() > MAX_VSCODE_FILE_READ_BYTES
    {
        return Err("Protected backup file is unsafe or exceeds its size limit.".to_string());
    }
    let original = read_vscode_file_bounded(
        &backup_path,
        MAX_VSCODE_FILE_READ_BYTES,
        "Protected backup file"
    )?;
    if format!("{:x}", Sha256::digest(&original)) != base_sha {
        return Err("Protected backup integrity check failed; rollback was refused.".to_string());
    }
    let original_text = String::from_utf8(original.clone())
        .map_err(|_| "Protected backup is not valid UTF-8; rollback was refused.".to_string())?;
    validate_vscode_text_safety(&original_text, "Protected backup")?;
    let permissions = fs::metadata(&resolved)
        .map_err(|_| "Could not inspect file permissions for rollback.".to_string())?
        .permissions();
    atomic_replace_vscode_file(&project, &relative_path, &resolved, &original, &expected_current_sha, permissions)?;
    let restored = read_vscode_file_bounded(
        &resolved,
        MAX_VSCODE_FILE_READ_BYTES,
        "The restored file during rollback verification"
    ).map_err(|_| "Rollback may have completed but the restored file could not be read within the 16 KiB limit; protected backup was retained.".to_string())?;
    let restored_sha = format!("{:x}", Sha256::digest(&restored));
    if restored_sha != base_sha {
        return Err("Rollback post-write verification failed; protected backup was retained.".to_string());
    }
    let _ = fs::remove_file(&backup_path);
    let _ = fs::remove_file(&manifest_path);
    let response = serde_json::json!({
        "rollbackVersion": "1.0.0",
        "adapterId": "vscode",
        "relativePath": relative_path,
        "restoredSha256": restored_sha,
        "writePerformed": true,
        "alreadyRestored": false,
        "verified": true,
        "rollbackAvailable": false
    });
    serde_json::to_string(&response)
        .map_err(|_| "Rollback completed and was verified, but its response could not be encoded.".to_string())
}


/// Opens a structured {adapterId,path} request. Only owner-approved paths and fixed app arguments are used.
pub fn open_project(raw_payload: &str) -> Result<String, String> {
    if raw_payload.len() > 4_096 {
        return Err("Project request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "Project request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "Project request must be a JSON object.".to_string())?;
    if object.len() != 2 || object.keys().any(|key| key != "adapterId" && key != "path") {
        return Err("Project request must contain only adapterId and path.".to_string());
    }
    let adapter_id = object.get("adapterId").and_then(serde_json::Value::as_str)
        .ok_or_else(|| "Project adapter ID is missing.".to_string())?;
    if adapter_id == "unity" {
        return Err("Unity project launch through Unity Hub is not enabled; use read-only project verification.".to_string());
    }
    let requested_path = object.get("path").and_then(serde_json::Value::as_str)
        .ok_or_else(|| "Project path is missing.".to_string())?;
    let adapter = find_by_id(adapter_id)
        .ok_or_else(|| "Unknown desktop adapter.".to_string())?;

    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path(adapter_id, requested_path, &roots)?;
    if !is_installed(adapter, current_platform()) {
        return Err(format!("{} was not detected as installed on this host.", adapter.display_name));
    }
    launch_project_process(adapter, &project)
        .map(|_| format!("Opened approved project with {}.", adapter.display_name))
        .map_err(|error| format!("Could not open project with {}: {error}", adapter.display_name))
}

/// Opens only an internally constructed Steam protocol URI through the OS handler.
fn open_steam_protocol_uri(uri: &str) -> Result<(), String> {
    if !uri.starts_with("steam://")
        || uri.chars().any(|character| character.is_control() || character.is_whitespace())
    {
        return Err("Steam protocol URI is invalid.".to_string());
    }
    #[cfg(target_os = "windows")]
    let result = Command::new("explorer.exe").arg(uri).spawn();
    #[cfg(target_os = "macos")]
    let result = Command::new("open").arg(uri).spawn();
    #[cfg(target_os = "linux")]
    let result = Command::new("xdg-open").arg(uri).spawn();
    #[cfg(not(any(target_os = "windows", target_os = "macos", target_os = "linux")))]
    let result: Result<Child, std::io::Error> = Err(std::io::Error::new(
        std::io::ErrorKind::Unsupported,
        "Unsupported OS",
    ));
    result.map(|_| ()).map_err(|error| format!("Could not open the Steam URL handler: {error}"))
}

/// Launches a catalog app with no caller-controlled arguments or executable path.
pub fn launch(target: &str) -> Result<String, String> {
    let platform = current_platform();
    let adapter = find_by_target(platform, target)
        .ok_or_else(|| "App target is not in Ritav's supported desktop launch catalog.".to_string())?;
    if adapter.id == "steam" {
        open_steam_protocol_uri("steam://open/games")?;
        return Ok("Opened the Steam client through its registered protocol handler.".to_string());
    }

    #[cfg(target_os = "windows")]
    let result = Command::new(adapter.windows_target).spawn();
    #[cfg(target_os = "macos")]
    let result = Command::new("open").args(["-a", adapter.macos_bundle]).spawn();
    #[cfg(target_os = "linux")]
    let result = Command::new(adapter.linux_target).spawn();
    #[cfg(not(any(target_os = "windows", target_os = "macos", target_os = "linux")))]
    let result: Result<Child, std::io::Error> = Err(std::io::Error::new(
        std::io::ErrorKind::Unsupported,
        "Unsupported OS",
    ));

    result
        .map(|_| format!("Launched {} on the paired desktop host.", adapter.display_name))
        .map_err(|error| format!("Could not launch {}: {error}", adapter.display_name))
}


/// Parses the intentionally narrow host-wide inventory request.

const MAX_VSCODE_BACKUP_ACTION_REQUEST_BYTES: usize = 4 * 1024;

#[derive(Debug)]
struct VerifiedVscodeBackup {
    project: PathBuf,
    backup_directory: PathBuf,
    manifest_path: PathBuf,
    backup_path: PathBuf,
    relative_path: String,
    backup_id: String,
    original_sha256: String,
    applied_sha256: String,
    backup_bytes: Vec<u8>,
}

fn parse_vscode_backup_action_request(
    raw_payload: &str,
) -> Result<(String, String, String, String, String), String> {
    if raw_payload.len() > MAX_VSCODE_BACKUP_ACTION_REQUEST_BYTES {
        return Err("VS Code backup action request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "VS Code backup action request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "VS Code backup action request must be a JSON object.".to_string())?;
    let expected = ["adapterId", "projectPath", "relativePath", "backupId", "originalSha256", "appliedSha256"];
    if object.len() != expected.len() || object.keys().any(|key| !expected.contains(&key.as_str())) {
        return Err("Backup actions accept only adapterId, projectPath, relativePath, backupId, originalSha256 and appliedSha256.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode") {
        return Err("Protected backup actions are currently supported only for VS Code.".to_string());
    }
    let field = |key: &str| -> Result<String, String> {
        object.get(key).and_then(serde_json::Value::as_str)
            .map(str::to_string)
            .ok_or_else(|| format!("Required backup field '{key}' is missing or invalid."))
    };
    let project = field("projectPath")?;
    let relative = field("relativePath")?;
    let backup_id = field("backupId")?;
    let original_sha = field("originalSha256")?;
    let applied_sha = field("appliedSha256")?;
    if project.trim().is_empty()
        || project.len() > 2_048
        || project.chars().any(|character| character.is_control())
        || relative.trim().is_empty()
        || relative.chars().count() > MAX_VSCODE_FILE_READ_PATH_CHARS
        || relative.starts_with('/')
        || relative.ends_with('/')
        || relative.contains('\\')
        || relative.contains(':')
        || relative.chars().any(|character| character.is_control())
        || relative.split('/').any(|part| part.is_empty() || part == "." || part == ".." || part.starts_with('.'))
        || !is_vscode_sha256(&backup_id)
        || !is_vscode_sha256(&original_sha)
        || !is_vscode_sha256(&applied_sha)
    {
        return Err("Backup project path, relative path, ID or SHA-256 values are invalid.".to_string());
    }
    Ok((project, relative, backup_id, original_sha, applied_sha))
}

/// Reopens one selected record from the owner-private store and verifies every binding
/// before export or deletion. No caller-supplied filesystem path is used for the backup files.
fn load_verified_vscode_backup(raw_payload: &str) -> Result<VerifiedVscodeBackup, String> {
    let (requested_project, relative_path, backup_id, requested_original_sha, requested_applied_sha) =
        parse_vscode_backup_action_request(raw_payload)?;
    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path("vscode", &requested_project, &roots)?;
    let backup_directory = vscode_file_backup_directory(&project)?;
    let manifest_path = backup_directory.join(format!("{backup_id}.json"));
    let backup_path = backup_directory.join(format!("{backup_id}.bak"));

    let manifest_metadata = fs::symlink_metadata(&manifest_path)
        .map_err(|_| "Selected protected backup record was not found.".to_string())?;
    if manifest_metadata.file_type().is_symlink()
        || !manifest_metadata.is_file()
        || manifest_metadata.len() > BACKUP_MANIFEST_MAX_BYTES
    {
        return Err("Selected protected backup record is unsafe or exceeds its size limit.".to_string());
    }
    let manifest_bytes = read_vscode_file_bounded(
        &manifest_path,
        BACKUP_MANIFEST_MAX_BYTES,
        "Protected backup record",
    )?;
    let manifest: serde_json::Value = serde_json::from_slice(&manifest_bytes)
        .map_err(|_| "Selected protected backup record is invalid.".to_string())?;
    let object = manifest.as_object()
        .ok_or_else(|| "Selected protected backup record is invalid.".to_string())?;
    if object.len() != 8
        || manifest.get("backupVersion").and_then(serde_json::Value::as_str) != Some("1.0.0")
        || manifest.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode")
        || manifest.get("backupId").and_then(serde_json::Value::as_str) != Some(backup_id.as_str())
        || manifest.get("projectPath").and_then(serde_json::Value::as_str) != Some(project.to_string_lossy().as_ref())
        || manifest.get("relativePath").and_then(serde_json::Value::as_str) != Some(relative_path.as_str())
    {
        return Err("Selected protected backup does not match this approved project and file.".to_string());
    }
    let created_at = manifest.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
        .ok_or_else(|| "Selected protected backup has no valid creation time.".to_string())?;
    if current_unix_time_ms()?.saturating_sub(created_at) > MAX_VSCODE_BACKUP_AGE_MS {
        return Err("Selected protected backup has expired under the 30-day retention policy.".to_string());
    }
    let original_sha256 = manifest.get("baseSha256").and_then(serde_json::Value::as_str)
        .filter(|value| is_vscode_sha256(value))
        .ok_or_else(|| "Selected protected backup has an invalid original hash.".to_string())?
        .to_string();
    let applied_sha256 = manifest.get("replacementSha256").and_then(serde_json::Value::as_str)
        .filter(|value| is_vscode_sha256(value))
        .ok_or_else(|| "Selected protected backup has an invalid applied hash.".to_string())?
        .to_string();
    if original_sha256 != requested_original_sha || applied_sha256 != requested_applied_sha {
        return Err("Selected backup hashes do not match the displayed record.".to_string());
    }

    let backup_metadata = fs::symlink_metadata(&backup_path)
        .map_err(|_| "Selected protected backup data file was not found.".to_string())?;
    if backup_metadata.file_type().is_symlink()
        || !backup_metadata.is_file()
        || backup_metadata.len() > MAX_VSCODE_FILE_READ_BYTES
    {
        return Err("Selected protected backup data file is unsafe or exceeds its size limit.".to_string());
    }
    let backup_bytes = read_vscode_file_bounded(
        &backup_path,
        MAX_VSCODE_FILE_READ_BYTES,
        "Protected backup file",
    )?;
    if format!("{:x}", Sha256::digest(&backup_bytes)) != original_sha256 {
        return Err("Selected protected backup failed its original SHA-256 integrity check.".to_string());
    }

    Ok(VerifiedVscodeBackup {
        project,
        backup_directory,
        manifest_path,
        backup_path,
        relative_path,
        backup_id,
        original_sha256,
        applied_sha256,
        backup_bytes,
    })
}

/// Exports one integrity-checked UTF-8 backup only after an explicit controller action.
/// The response is transient and is never written to the host audit log.
pub fn export_vscode_file_backup(raw_payload: &str) -> Result<String, String> {
    let verified = load_verified_vscode_backup(raw_payload)?;
    let content = String::from_utf8(verified.backup_bytes)
        .map_err(|_| "Protected backup is not valid UTF-8 text; export was refused.".to_string())?;
    validate_vscode_text_safety(&content, "Protected backup export")?;
    serde_json::to_string(&serde_json::json!({
        "backupExportVersion": "1.0.0",
        "adapterId": "vscode",
        "backupId": verified.backup_id,
        "projectPath": verified.project.to_string_lossy(),
        "relativePath": verified.relative_path,
        "originalSha256": verified.original_sha256,
        "appliedSha256": verified.applied_sha256,
        "contentBytes": content.as_bytes().len(),
        "content": content
    })).map_err(|_| "Could not encode the verified backup export.".to_string())
}

/// Permanently removes exactly one selected backup after verifying its manifest and bytes.
/// The manifest is removed first; an interrupted data-file cleanup leaves only an inaccessible
/// orphan in the owner-private store, which the existing retention cleanup removes.
pub fn delete_vscode_file_backup(raw_payload: &str) -> Result<String, String> {
    let verified = load_verified_vscode_backup(raw_payload)?;
    fs::remove_file(&verified.manifest_path)
        .map_err(|_| "Could not remove the selected protected backup record.".to_string())?;
    let backup_file_removed = fs::remove_file(&verified.backup_path).is_ok();
    sync_vscode_directory(&verified.backup_directory, "backup")?;
    serde_json::to_string(&serde_json::json!({
        "backupDeleteVersion": "1.0.0",
        "adapterId": "vscode",
        "backupId": verified.backup_id,
        "projectPath": verified.project.to_string_lossy(),
        "relativePath": verified.relative_path,
        "originalSha256": verified.original_sha256,
        "appliedSha256": verified.applied_sha256,
        "deleted": true,
        "backupFileRemoved": backup_file_removed
    })).map_err(|_| "Backup was deleted, but the confirmation response could not be encoded.".to_string())
}

fn parse_vscode_backup_inventory_request(raw_payload: &str) -> Result<(), String> {
    if raw_payload.len() > MAX_VSCODE_BACKUP_LIST_REQUEST_BYTES {
        return Err("VS Code backup-inventory request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "VS Code backup-inventory request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "VS Code backup-inventory request must be a JSON object.".to_string())?;
    if object.len() != 1 || object.keys().any(|key| key != "adapterId") {
        return Err("Backup inventory accepts only adapterId.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode") {
        return Err("Backup inventory is currently supported only for VS Code.".to_string());
    }
    Ok(())
}

/// A manifest is visible only when its recorded project still resolves to an existing
/// canonical directory beneath one of the desktop owner's canonical approved roots.
fn canonical_approved_vscode_project(raw_project: &str, roots: &[PathBuf]) -> Option<PathBuf> {
    if raw_project.trim().is_empty()
        || raw_project.len() > 2_048
        || raw_project.chars().any(|character| character.is_control())
    {
        return None;
    }
    let requested = Path::new(raw_project);
    if !requested.is_absolute() {
        return None;
    }
    let canonical = fs::canonicalize(requested).ok()?;
    if canonical.to_string_lossy().as_ref() != raw_project {
        return None;
    }
    if !fs::metadata(&canonical).ok()?.is_dir() {
        return None;
    }
    roots.iter().any(|root| canonical.starts_with(root)).then_some(canonical)
}

/// Discovers protected VS Code backups across all approved, still-existing project roots.
/// The response is metadata only. Backup file bytes remain on the paired desktop host.
pub fn list_vscode_file_backups_for_approved_roots(raw_payload: &str) -> Result<String, String> {
    parse_vscode_backup_inventory_request(raw_payload)?;
    let configured_roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if configured_roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }

    let mut roots: Vec<PathBuf> = Vec::new();
    for configured in configured_roots {
        if !configured.is_absolute() {
            return Err("Every RITAV_ALLOWED_PROJECT_ROOTS entry must be an absolute path.".to_string());
        }
        let canonical = fs::canonicalize(&configured)
            .map_err(|_| "An approved project root does not exist or cannot be resolved.".to_string())?;
        if !fs::metadata(&canonical).map_err(|_| "An approved project root cannot be inspected.".to_string())?.is_dir() {
            return Err("Every approved project root must be a directory.".to_string());
        }
        if !roots.contains(&canonical) {
            roots.push(canonical);
        }
    }
    if roots.is_empty() {
        return Err("No valid approved project roots are configured.".to_string());
    }

    // The backup store is shared by all project roots. It must remain outside every
    // approved root so it can never be mistaken for a workspace or exposed to an editor.
    let backup_directory = vscode_file_backup_directory(&roots[0])?;
    if roots.iter().any(|root| backup_directory.starts_with(root) || root.starts_with(&backup_directory)) {
        return Err("Protected backup storage overlaps an approved project root.".to_string());
    }

    let now_ms = current_unix_time_ms()?;
    let mut scanned = 0usize;
    let mut items: Vec<serde_json::Value> = Vec::new();
    for entry in fs::read_dir(&backup_directory)
        .map_err(|_| "Could not enumerate the protected backup directory.".to_string())?
    {
        scanned += 1;
        if scanned > MAX_VSCODE_BACKUP_SCAN_ENTRIES {
            return Err("Protected backup directory has too many entries to inventory safely.".to_string());
        }
        let entry = entry.map_err(|_| "Could not inspect a protected backup entry.".to_string())?;
        let path = entry.path();
        let Some(file_name) = entry.file_name().to_str().map(str::to_string) else { continue; };
        let Some((backup_id, extension)) = file_name.rsplit_once('.') else { continue; };
        if extension != "json" { continue; }
        if !is_vscode_sha256(backup_id) {
            return Err("Protected backup directory contains an unexpected manifest filename.".to_string());
        }
        let manifest_metadata = fs::symlink_metadata(&path)
            .map_err(|_| "Could not inspect a protected rollback record.".to_string())?;
        if manifest_metadata.file_type().is_symlink() || !manifest_metadata.is_file()
            || manifest_metadata.len() > BACKUP_MANIFEST_MAX_BYTES
        {
            return Err("A protected rollback record is unsafe or exceeds its size limit.".to_string());
        }
        let manifest_bytes = read_vscode_file_bounded(
            &path,
            BACKUP_MANIFEST_MAX_BYTES,
            "Protected rollback record"
        )?;
        let manifest: serde_json::Value = serde_json::from_slice(&manifest_bytes)
            .map_err(|_| "A protected rollback record is invalid.".to_string())?;
        let manifest_object = manifest.as_object()
            .ok_or_else(|| "A protected rollback record is invalid.".to_string())?;
        if manifest_object.len() != 8
            || manifest.get("backupVersion").and_then(serde_json::Value::as_str) != Some("1.0.0")
            || manifest.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode")
            || manifest.get("backupId").and_then(serde_json::Value::as_str) != Some(backup_id)
        {
            return Err("A protected rollback record does not match its filename.".to_string());
        }

        let Some(project_path) = manifest.get("projectPath").and_then(serde_json::Value::as_str) else {
            continue;
        };
        let Some(project) = canonical_approved_vscode_project(project_path, &roots) else {
            // Never disclose a stored path after it has moved, disappeared, or fallen
            // outside the desktop owner's current approved-root configuration.
            continue;
        };

        let created_at = manifest.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
            .ok_or_else(|| "A protected rollback record has an invalid creation timestamp.".to_string())?;
        if now_ms.saturating_sub(created_at) > MAX_VSCODE_BACKUP_AGE_MS {
            continue;
        }
        let relative_path = manifest.get("relativePath").and_then(serde_json::Value::as_str)
            .filter(|value| {
                !value.trim().is_empty()
                    && value.len() <= 512
                    && !value.chars().any(|character| character.is_control())
                    && !value.starts_with('/')
                    && !value.contains('\\')
                    && !value.contains("//")
                    && value.split('/').all(|part| part != "." && part != ".." && !part.starts_with('.'))
            })
            .ok_or_else(|| "A protected rollback record has an unsafe relative path.".to_string())?;
        let base_sha = manifest.get("baseSha256").and_then(serde_json::Value::as_str)
            .filter(|value| is_vscode_sha256(value))
            .ok_or_else(|| "A protected rollback record has an invalid original hash.".to_string())?;
        let replacement_sha = manifest.get("replacementSha256").and_then(serde_json::Value::as_str)
            .filter(|value| is_vscode_sha256(value))
            .ok_or_else(|| "A protected rollback record has an invalid applied hash.".to_string())?;

        let backup_path = backup_directory.join(format!("{backup_id}.bak"));
        let backup_metadata = fs::symlink_metadata(&backup_path)
            .map_err(|_| "A protected backup data file is missing.".to_string())?;
        if backup_metadata.file_type().is_symlink() || !backup_metadata.is_file()
            || backup_metadata.len() > MAX_VSCODE_FILE_READ_BYTES
        {
            return Err("A protected backup data file is unsafe or exceeds its size limit.".to_string());
        }
        let backup_bytes = read_vscode_file_bounded(
            &backup_path,
            MAX_VSCODE_FILE_READ_BYTES,
            "Protected backup file"
        )?;
        if format!("{:x}", Sha256::digest(&backup_bytes)) != base_sha {
            return Err("A protected backup failed its original SHA-256 integrity check.".to_string());
        }

        let current_status = match resolve_vscode_file_path(&project, relative_path) {
            Ok(file) => match read_vscode_file_bounded(&file, MAX_VSCODE_FILE_READ_BYTES, "Current project file") {
                Ok(bytes) if format!("{:x}", Sha256::digest(&bytes)) == replacement_sha => "ready",
                Ok(_) => "changed",
                Err(_) => "missing-or-unreadable",
            },
            Err(_) => "missing-or-unreadable",
        };
        items.push(serde_json::json!({
            "backupId": backup_id,
            "projectPath": project.to_string_lossy(),
            "relativePath": relative_path,
            "baseSha256": base_sha,
            "replacementSha256": replacement_sha,
            "createdAtUnixMs": created_at,
            "canRollback": current_status == "ready",
            "status": current_status
        }));
        if items.len() > MAX_VSCODE_BACKUP_RECORDS {
            return Err("Protected backup inventory exceeds the maximum record count.".to_string());
        }
    }

    items.sort_by(|left, right| {
        right.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
            .unwrap_or(0)
            .cmp(&left.get("createdAtUnixMs").and_then(serde_json::Value::as_u64).unwrap_or(0))
    });
    serde_json::to_string(&serde_json::json!({
        "backupListVersion": "1.0.0",
        "scope": "approved-roots",
        "adapterId": "vscode",
        "count": items.len(),
        "items": items
    })).map_err(|_| "Could not encode the approved-root backup inventory.".to_string())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn vscode_backup_inventory_request_rejects_wrong_adapter_extra_fields_and_oversized_payloads() {
        assert!(parse_vscode_backup_inventory_request(r#"{"adapterId":"blender"}"#).is_err());
        assert!(parse_vscode_backup_inventory_request(r#"{"adapterId":"vscode","projectPath":"/tmp/project"}"#).is_err());
        assert!(parse_vscode_backup_inventory_request(r#"{"adapterId":"vscode","allProjects":true}"#).is_err());
        assert!(parse_vscode_backup_inventory_request(&" ".repeat(MAX_VSCODE_BACKUP_LIST_REQUEST_BYTES + 1)).is_err());
        assert!(parse_vscode_backup_inventory_request(r#"{"adapterId":"vscode"}"#).is_ok());
    }

    #[test]
    fn vscode_backup_action_parser_requires_exact_fields_and_safe_relative_paths() {
        let hash = "a".repeat(64);
        let valid = format!(
            r#"{{"adapterId":"vscode","projectPath":"/tmp/project","relativePath":"src/main.rs","backupId":"{hash}","originalSha256":"{hash}","appliedSha256":"{hash}"}}"#
        );
        assert!(parse_vscode_backup_action_request(&valid).is_ok());

        let extra_field = format!(
            r#"{{"adapterId":"vscode","projectPath":"/tmp/project","relativePath":"src/main.rs","backupId":"{hash}","originalSha256":"{hash}","appliedSha256":"{hash}","extra":true}}"#
        );
        assert!(parse_vscode_backup_action_request(&extra_field).is_err());

        let traversal = format!(
            r#"{{"adapterId":"vscode","projectPath":"/tmp/project","relativePath":"../secrets.txt","backupId":"{hash}","originalSha256":"{hash}","appliedSha256":"{hash}"}}"#
        );
        assert!(parse_vscode_backup_action_request(&traversal).is_err());

        let wrong_adapter = valid.replace(r#""adapterId":"vscode""#, r#""adapterId":"blender""#);
        assert!(parse_vscode_backup_action_request(&wrong_adapter).is_err());

        assert!(parse_vscode_backup_action_request(
            &" ".repeat(MAX_VSCODE_BACKUP_ACTION_REQUEST_BYTES + 1)
        ).is_err());
    }

    #[test]
    fn vscode_backup_inventory_only_accepts_existing_projects_inside_approved_roots() {
        let root = temp_root("vscode-inventory-approved");
        let project = root.join("project");
        fs::create_dir_all(&project).unwrap();
        let outside_root = temp_root("vscode-inventory-outside");
        let outside = outside_root.join("project");
        fs::create_dir_all(&outside).unwrap();
        let canonical_root = fs::canonicalize(&root).unwrap();
        let canonical_project = fs::canonicalize(&project).unwrap();
        assert_eq!(
            canonical_approved_vscode_project(canonical_project.to_str().unwrap(), &[canonical_root.clone()]),
            Some(canonical_project)
        );
        assert!(canonical_approved_vscode_project(outside.to_str().unwrap(), &[canonical_root.clone()]).is_none());
        assert!(canonical_approved_vscode_project("/not/a/real/project", &[canonical_root]).is_none());
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside_root);
    }


    use std::time::{SystemTime, UNIX_EPOCH};

    fn temp_root(label: &str) -> PathBuf {
        let nonce = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos();
        let root = env::temp_dir().join(format!("ritav-project-{label}-{}-{nonce}", std::process::id()));
        fs::create_dir_all(&root).unwrap();
        root
    }

    #[test]
    fn catalog_resolves_supported_targets_per_platform() {
        assert_eq!(find_by_target(HostPlatform::Windows, "Code.exe").unwrap().id, "vscode");
        assert_eq!(find_by_target(HostPlatform::MacOs, "Visual Studio Code").unwrap().id, "vscode");
        assert_eq!(find_by_target(HostPlatform::Linux, "code").unwrap().id, "vscode");
        assert_eq!(find_by_target(HostPlatform::Windows, "Unity Hub.exe").unwrap().id, "unity");
        assert_eq!(find_by_target(HostPlatform::Linux, "godot").unwrap().id, "godot");
        assert_eq!(find_by_target(HostPlatform::Windows, "pycharm64.exe").unwrap().id, "pycharm");
        assert_eq!(find_by_target(HostPlatform::MacOs, "WebStorm").unwrap().id, "webstorm");
        assert_eq!(find_by_target(HostPlatform::Linux, "rider").unwrap().id, "rider");
        assert_eq!(find_by_target(HostPlatform::Windows, "inkscape.exe").unwrap().id, "inkscape");
        assert_eq!(find_by_target(HostPlatform::MacOs, "Audacity").unwrap().id, "audacity");
        assert_eq!(find_by_target(HostPlatform::Linux, "obs").unwrap().id, "obs-studio");
        assert_eq!(find_by_target(HostPlatform::Windows, "Postman.exe").unwrap().id, "postman");
        assert_eq!(find_by_target(HostPlatform::MacOs, "Insomnia").unwrap().id, "insomnia");
    }

    #[test]
    fn arbitrary_app_paths_and_shell_payloads_are_rejected() {
        assert!(find_by_target(HostPlatform::Windows, r"C:\Temp\payload.exe").is_none());
        assert!(find_by_target(HostPlatform::Linux, "/tmp/payload").is_none());
        assert!(find_by_target(HostPlatform::Linux, "code; touch /tmp/pwned").is_none());
        assert!(find_by_target(HostPlatform::MacOs, "").is_none());
    }

    #[test]
    fn unknown_app_names_are_rejected() {
        assert!(find_by_target(HostPlatform::Windows, "powershell.exe").is_none());
        assert!(find_by_target(HostPlatform::MacOs, "Terminal").is_none());
        assert!(find_by_target(HostPlatform::Linux, "bash").is_none());
    }

    #[test]
    fn project_launch_arguments_use_editor_specific_safe_flags() {
        let path = Path::new("/safe/projects/sample");
        let vscode = project_launch_arguments("vscode", path);
        assert_eq!(vscode[0], OsString::from("--new-window"));
        assert_eq!(vscode[1].as_os_str(), path.as_os_str());

        let godot = project_launch_arguments("godot", path);
        assert_eq!(godot[0], OsString::from("--editor"));
        assert_eq!(godot[1], OsString::from("--path"));
        assert_eq!(godot[2].as_os_str(), path.as_os_str());

        let unreal = project_launch_arguments("unreal", Path::new("/safe/projects/Game.uproject"));
        assert_eq!(unreal, vec![OsString::from("/safe/projects/Game.uproject")]);
    }

    #[test]
    fn project_path_must_be_inside_an_approved_canonical_root() {
        let root = temp_root("allowed");
        let project = root.join("sample");
        fs::create_dir_all(&project).unwrap();
        let outside = temp_root("outside").join("other");
        fs::create_dir_all(&outside).unwrap();

        assert_eq!(
            validate_project_path("vscode", project.to_str().unwrap(), &[root.clone()]).unwrap(),
            fs::canonicalize(&project).unwrap()
        );
        assert!(validate_project_path("vscode", outside.to_str().unwrap(), &[root.clone()]).is_err());
        assert!(validate_project_path("vscode", project.to_str().unwrap(), &[]).is_err());

        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside.parent().unwrap());
    }

    #[test]
    fn project_adapter_rejects_wrong_extensions_and_unknown_adapters() {
        let root = temp_root("types");
        let valid = root.join("design.blend");
        let invalid = root.join("design.txt");
        let svg = root.join("vector.svg");
        let audio = root.join("session.aup3");
        fs::write(&valid, b"blend").unwrap();
        fs::write(&invalid, b"text").unwrap();
        fs::write(&svg, b"<svg></svg>").unwrap();
        fs::write(&audio, b"audacity").unwrap();

        assert!(validate_project_path("blender", valid.to_str().unwrap(), &[root.clone()]).is_ok());
        assert!(validate_project_path("blender", invalid.to_str().unwrap(), &[root.clone()]).is_err());
        assert!(validate_project_path("inkscape", svg.to_str().unwrap(), &[root.clone()]).is_ok());
        assert!(validate_project_path("audacity", audio.to_str().unwrap(), &[root.clone()]).is_ok());
        assert!(validate_project_path("inkscape", invalid.to_str().unwrap(), &[root.clone()]).is_err());
        assert!(validate_project_path("obs-studio", valid.to_str().unwrap(), &[root.clone()]).is_err());
        assert!(validate_project_path("steam", valid.to_str().unwrap(), &[root.clone()]).is_err());
        assert!(validate_project_path("missing", valid.to_str().unwrap(), &[root.clone()]).is_err());
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn node_package_manifest_inspector_checks_json_and_fixed_framework_names_without_returning_values() {
        let root = temp_root("node-manifest");
        let project = root.join("workspace");
        fs::create_dir_all(project.join("packages/app")).unwrap();
        fs::write(
            project.join("packages/app/package.json"),
            br#"{"name":"private-internal-project-name","version":"9.9.9","scripts":{"build":"echo PRIVATE_SCRIPT_BODY"},"dependencies":{"react":"^18","next":"^14","vite":"^5","private-package":"1"}}"#
        ).unwrap();

        let files = collect_vscode_workspace_metadata(&project).unwrap().0;
        let summary = inspect_node_package_manifests(&project, &files).unwrap();
        assert!(summary.contains("valid JSON"));
        assert!(summary.contains("React"));
        assert!(summary.contains("Next.js"));
        assert!(summary.contains("Vite"));
        assert!(summary.contains("4 dependency name(s)"));
        assert!(summary.contains("1 script entry(s)"));
        assert!(!summary.contains("private-internal-project-name"));
        assert!(!summary.contains("PRIVATE_SCRIPT_BODY"));
        assert!(!summary.contains("9.9.9"));
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn node_package_manifest_inspector_rejects_malformed_sections_and_oversized_files() {
        let root = temp_root("node-manifest-bounds");
        let project = root.join("workspace");
        fs::create_dir_all(&project).unwrap();
        let malformed = project.join("package.json");
        fs::write(&malformed, br#"{"dependencies":["not-an-object"]}"#).unwrap();
        let files = vec![("package.json".to_string(), fs::metadata(&malformed).unwrap().len())];
        let summary = inspect_node_package_manifests(&project, &files).unwrap();
        assert!(summary.contains("unexpected shape"));

        fs::write(&malformed, vec![b'a'; MAX_VSCODE_FILE_READ_BYTES as usize + 1]).unwrap();
        let files = vec![("package.json".to_string(), fs::metadata(&malformed).unwrap().len())];
        let oversized = inspect_node_package_manifests(&project, &files).unwrap();
        assert!(oversized.contains("over the 16 KiB manifest limit"));
        let _ = fs::remove_dir_all(root);
    }

    #[cfg(unix)]
    #[test]
    fn node_package_manifest_inspector_rejects_symlink_paths() {
        use std::os::unix::fs::symlink;
        let root = temp_root("node-manifest-symlink");
        let project = root.join("workspace");
        let outside = temp_root("node-manifest-symlink-outside");
        fs::create_dir_all(&project).unwrap();
        fs::write(outside.join("package.json"), br#"{"dependencies":{"react":"18"}}"#).unwrap();
        symlink(outside.join("package.json"), project.join("package.json")).unwrap();

        let files = vec![("package.json".to_string(), fs::metadata(outside.join("package.json")).unwrap().len())];
        let summary = inspect_node_package_manifests(&project, &files).unwrap();
        assert!(summary.contains("path failed safe resolution"));
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside);
    }

    #[test]
    fn python_requirements_inspector_recognizes_fixed_framework_names_without_returning_versions_or_private_names() {
        let root = temp_root("python-requirements");
        let project = root.join("workspace");
        fs::create_dir_all(&project).unwrap();
        fs::write(
            project.join("requirements.txt"),
            b"# pinned environment\nDjango==5.0.1\nfastapi[standard]>=0.100\nscikit_learn~=1.4\nprivate-internal-package==99.8\npytest>=8\n"
        ).unwrap();
        let files = collect_vscode_workspace_metadata(&project).unwrap().0;
        let summary = inspect_python_requirements_files(&project, &files).unwrap();
        assert!(summary.contains("Django"));
        assert!(summary.contains("FastAPI"));
        assert!(summary.contains("scikit-learn"));
        assert!(summary.contains("pytest"));
        assert!(summary.contains("5 package declaration(s) recognized"));
        assert!(!summary.contains("private-internal-package"));
        assert!(!summary.contains("5.0.1"));
        assert!(!summary.contains("99.8"));
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn python_requirements_parser_ignores_options_urls_and_local_paths() {
        assert_eq!(parse_python_requirement_name("Django==5.0"), Some("django".to_string()));
        assert_eq!(parse_python_requirement_name("fastapi[standard]>=0.100"), Some("fastapi".to_string()));
        assert_eq!(parse_python_requirement_name("scikit_learn~=1.4"), Some("scikit-learn".to_string()));
        assert_eq!(parse_python_requirement_name("--index-url=https://packages.invalid/simple"), None);
        assert_eq!(parse_python_requirement_name("git+https://example.invalid/repo.git"), None);
        assert_eq!(parse_python_requirement_name("https://example.invalid/package.whl"), None);
        assert_eq!(parse_python_requirement_name("private-package @ https://example.invalid/private.whl"), None);
        assert_eq!(parse_python_requirement_name("../local-package"), None);
        assert_eq!(parse_python_requirement_name("-r other.txt"), None);
    }

    #[test]
    fn python_requirements_inspector_rejects_oversized_and_symlink_files() {
        let root = temp_root("python-requirements-bounds");
        let project = root.join("workspace");
        fs::create_dir_all(&project).unwrap();
        let path = project.join("requirements.txt");
        fs::write(&path, vec![b'a'; MAX_VSCODE_FILE_READ_BYTES as usize + 1]).unwrap();
        let files = vec![("requirements.txt".to_string(), fs::metadata(&path).unwrap().len())];
        let oversized = inspect_python_requirements_files(&project, &files).unwrap();
        assert!(oversized.contains("over the 16 KiB file limit"));

        #[cfg(unix)]
        {
            use std::os::unix::fs::symlink;
            let outside = temp_root("python-requirements-outside");
            fs::write(outside.join("requirements.txt"), b"Django==5.0\n").unwrap();
            fs::remove_file(&path).unwrap();
            symlink(outside.join("requirements.txt"), &path).unwrap();
            let files = vec![("requirements.txt".to_string(), fs::metadata(outside.join("requirements.txt")).unwrap().len())];
            let symlink_summary = inspect_python_requirements_files(&project, &files).unwrap();
            assert!(symlink_summary.contains("path failed safe resolution"));
            let _ = fs::remove_dir_all(outside);
        }
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn pyproject_inspector_reads_pep621_dependency_arrays_without_exposing_names_or_versions() {
        let root = temp_root("pyproject-pep621");
        let project = root.join("workspace");
        fs::create_dir_all(&project).unwrap();
        fs::write(
            project.join("pyproject.toml"),
            "[build-system]\nrequires = [\"setuptools>=68\"]\n[project]\nname = \"private-internal-app\"\ndependencies = [\n  \"Django>=5.0\",\n  'fastapi[standard]>=0.110',\n]\n[project.optional-dependencies]\ntest = [\"pytest>=8\", \"private-internal-package==99.8\"]\n"
        ).unwrap();
        let files = collect_vscode_workspace_metadata(&project).unwrap().0;
        let summary = inspect_pyproject_files(&project, &files).unwrap();
        assert!(summary.contains("Django"));
        assert!(summary.contains("FastAPI"));
        assert!(summary.contains("pytest"));
        assert!(summary.contains("4 PEP 621 dependency declaration(s)"));
        assert!(!summary.contains("private-internal-app"));
        assert!(!summary.contains("private-internal-package"));
        assert!(!summary.contains("99.8"));
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn pyproject_dependency_parser_rejects_non_string_arrays_and_duplicate_project_dependencies() {
        assert!(parse_pep621_dependency_arrays("[project]\ndependencies = [{ include = \"secret\" }]\n").is_err());
        assert!(parse_pep621_dependency_arrays("[project]\ndependencies = [\"Django\"]\ndependencies = [\"Flask\"]\n").is_err());
        assert!(parse_pep621_dependency_arrays("[project]\ndependencies = [\"Django\" \"Flask\"]\n").is_err());
        assert_eq!(parse_pep621_dependency_arrays("[project]\ndependencies = [\"Django\"] # allowed comment\n").unwrap().1, 1);
        assert_eq!(
            parse_pep621_dependency_arrays("[project]\ndependencies = [\"Django>=5\"]\n").unwrap().1,
            1
        );
    }

    #[test]
    fn pyproject_inspector_skips_oversized_and_symlinked_manifests() {
        let root = temp_root("pyproject-bounds");
        let project = root.join("workspace");
        let outside = temp_root("pyproject-outside");
        fs::create_dir_all(&project).unwrap();
        let manifest = project.join("pyproject.toml");
        fs::write(&manifest, vec![b'a'; MAX_VSCODE_FILE_READ_BYTES as usize + 1]).unwrap();
        let files = vec![("pyproject.toml".to_string(), fs::metadata(&manifest).unwrap().len())];
        assert!(inspect_pyproject_files(&project, &files).unwrap().contains("over the 16 KiB file limit"));
        #[cfg(unix)]
        {
            use std::os::unix::fs::symlink;
            fs::write(outside.join("pyproject.toml"), "[project]\ndependencies = [\"Django\"]\n").unwrap();
            fs::remove_file(&manifest).unwrap();
            symlink(outside.join("pyproject.toml"), &manifest).unwrap();
            let files = vec![("pyproject.toml".to_string(), fs::metadata(outside.join("pyproject.toml")).unwrap().len())];
            assert!(inspect_pyproject_files(&project, &files).unwrap().contains("path failed safe resolution"));
        }
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside);
    }

    #[test]
    fn go_mod_parser_recognizes_module_and_require_blocks_without_returning_paths_or_versions() {
        let content = "module example.invalid/private/app\n\ngo 1.23.0\nrequire (\n\tgithub.com/gin-gonic/gin v1.10.0\n\tgoogle.golang.org/grpc v1.68.0 // indirect\n\tgorm.io/gorm v1.25.0\n)\nrequire github.com/stretchr/testify v1.9.0\n";
        let (has_module, count, recognized) = parse_go_module_requirements(content).unwrap();
        assert!(has_module);
        assert_eq!(count, 4);
        assert!(recognized.contains("Gin"));
        assert!(recognized.contains("gRPC"));
        assert!(recognized.contains("GORM"));
        assert!(recognized.contains("Testify"));
    }

    #[test]
    fn go_mod_parser_rejects_malformed_require_declarations_and_unclosed_blocks() {
        assert!(parse_go_module_requirements("module example.invalid/app\nrequire (\ngithub.com/gin-gonic/gin\n").is_err());
        assert!(parse_go_module_requirements("module example.invalid/app\nrequire github.com/gin-gonic/gin latest\n").is_err());
        assert!(parse_go_module_requirements("module example.invalid/app\nrequire (\ngithub.com/gin-gonic/gin v1.2.3\n").is_err());
        assert!(parse_go_module_requirements("module example.invalid/app\nrequire github.com/gin-gonic/gin v1.2.3 github.com/labstack/echo v4.0.0\n").is_err());
    }

    #[test]
    fn go_mod_inspector_withholds_private_module_paths_and_versions() {
        let root = temp_root("go-mod-private");
        let project = root.join("workspace");
        fs::create_dir_all(&project).unwrap();
        fs::write(
            project.join("go.mod"),
            "module corp.internal/private/service\nrequire github.com/gofiber/fiber/v2 v2.52.0\n"
        ).unwrap();
        let files = collect_vscode_workspace_metadata(&project).unwrap().0;
        assert!(files.iter().any(|(path, _)| path == "go.mod"));
        let summary = inspect_go_mod_files(&project, &files).unwrap();
        assert!(summary.contains("Fiber"));
        assert!(summary.contains("module directive present"));
        assert!(!summary.contains("corp.internal"));
        assert!(!summary.contains("private/service"));
        assert!(!summary.contains("v2.52.0"));
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn go_mod_inspector_rejects_oversized_and_symlinked_manifests() {
        let root = temp_root("go-mod-bounds");
        let project = root.join("workspace");
        let outside = temp_root("go-mod-outside");
        fs::create_dir_all(&project).unwrap();
        let manifest = project.join("go.mod");
        fs::write(&manifest, vec![b'a'; MAX_VSCODE_FILE_READ_BYTES as usize + 1]).unwrap();
        let files = vec![("go.mod".to_string(), fs::metadata(&manifest).unwrap().len())];
        assert!(inspect_go_mod_files(&project, &files).unwrap().contains("over the 16 KiB file limit"));
        #[cfg(unix)]
        {
            use std::os::unix::fs::symlink;
            fs::write(outside.join("go.mod"), "module example.invalid/app\n").unwrap();
            fs::remove_file(&manifest).unwrap();
            symlink(outside.join("go.mod"), &manifest).unwrap();
            let files = vec![("go.mod".to_string(), fs::metadata(outside.join("go.mod")).unwrap().len())];
            assert!(inspect_go_mod_files(&project, &files).unwrap().contains("path failed safe resolution"));
        }
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside);
    }

    #[test]
    fn cargo_manifest_parser_recognizes_root_dependency_tables_and_allowlisted_crates() {
        let content = "[package]\nname = \"private-app\"\n[dependencies]\ntokio = \"1.38\"\nserde = { version = \"1.0\", features = [\"derive\", \"rc\"] }\nmy_json = { package = \"serde_json\", version = \"1.0\" }\n[dev-dependencies]\nprost-build = \"0.13\"\n[build-dependencies]\ncc = \"1.0\"\n[target.'cfg(windows)'.dependencies]\nwindows = \"0.56\"\n";
        let (count, names) = parse_cargo_manifest_dependencies(content).unwrap();
        assert_eq!(count, 5); assert!(names.contains("tokio")); assert!(names.contains("serde"));
        assert!(names.contains("serde-json")); assert!(names.contains("prost-build")); assert!(!names.contains("windows"));
    }
    #[test]
    fn cargo_manifest_parser_rejects_malformed_inline_tables_and_duplicate_versions() {
        assert!(parse_cargo_manifest_dependencies("[dependencies]\ntokio = { version = \"1.0\", version = \"2.0\" }\n").is_err());
        assert!(parse_cargo_manifest_dependencies("[dependencies]\ntokio = { version = \"1.0\", features = [\"full\" }\n").is_err());
        assert!(parse_cargo_manifest_dependencies("[dependencies]\ntokio = { version = \"1.0\", bad key = true }\n").is_err());
        assert!(parse_cargo_manifest_dependencies(&format!("[dependencies]\ntokio = \"1\"\n{}", "x\n".repeat(512))).is_err());
    }
    #[test]
    fn cargo_manifest_inspector_withholds_private_crate_names_and_versions() {
        let root=temp_root("cargo-manifest-private");let project=root.join("workspace");fs::create_dir_all(&project).unwrap();
        fs::write(project.join("Cargo.toml"),"[package]\nname = \"private-app\"\n[dependencies]\nprivate-acme-crate = \"3.4.5\"\ntokio = \"1.42.0\"\n").unwrap();
        let files=collect_vscode_workspace_metadata(&project).unwrap().0;assert!(files.iter().any(|(path,_)|path=="Cargo.toml"));
        let summary=inspect_cargo_manifests(&project,&files).unwrap();assert!(summary.contains("Tokio"));
        assert!(!summary.contains("private-acme-crate"));assert!(!summary.contains("3.4.5"));assert!(!summary.contains("1.42.0"));
        let _=fs::remove_dir_all(root);
    }
    #[test]
    fn cargo_manifest_inspector_rejects_oversized_and_symlinked_manifests() {
        let root=temp_root("cargo-manifest-bounds");let project=root.join("workspace");let outside=temp_root("cargo-manifest-outside");fs::create_dir_all(&project).unwrap();
        let manifest=project.join("Cargo.toml");fs::write(&manifest,vec![b'a';MAX_VSCODE_FILE_READ_BYTES as usize+1]).unwrap();
        let files=vec![("Cargo.toml".to_string(),fs::metadata(&manifest).unwrap().len())];
        assert!(inspect_cargo_manifests(&project,&files).unwrap().contains("over the 16 KiB file limit"));
        #[cfg(unix)]{use std::os::unix::fs::symlink;fs::write(outside.join("Cargo.toml"),"[dependencies]\ntokio = \"1.0\"\n").unwrap();fs::remove_file(&manifest).unwrap();symlink(outside.join("Cargo.toml"),&manifest).unwrap();
        let files=vec![("Cargo.toml".to_string(),fs::metadata(outside.join("Cargo.toml")).unwrap().len())];assert!(inspect_cargo_manifests(&project,&files).unwrap().contains("path failed safe resolution"));}
        let _=fs::remove_dir_all(root);let _=fs::remove_dir_all(outside);
    }

    #[test]
    fn maven_pom_parser_recognizes_only_direct_allowlisted_dependencies() {
        let content = "<?xml version=\"1.0\"?>\n<project xmlns=\"http://maven.apache.org/POM/4.0.0\">\n<modelVersion>4.0.0</modelVersion>\n<dependencies>\n<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-web</artifactId><version>3.3.0</version></dependency>\n<dependency><groupId>com.fasterxml.jackson.core</groupId><artifactId>jackson-databind</artifactId><version>2.17.0</version></dependency>\n<dependency><groupId>junit</groupId><artifactId>junit</artifactId><version>4.13</version><scope>test</scope></dependency>\n</dependencies>\n<dependencyManagement><dependencies><dependency><artifactId>hibernate-core</artifactId></dependency></dependencies></dependencyManagement>\n<build><plugins><plugin><dependencies><dependency><artifactId>private-plugin</artifactId></dependency></dependencies></plugin></plugins></build>\n</project>";
        let (count, artifacts) = parse_maven_pom_dependencies(content).unwrap();
        assert_eq!(count, 3);
        assert!(artifacts.contains("spring-boot-starter-web"));
        assert!(artifacts.contains("jackson-databind"));
        assert!(artifacts.contains("junit"));
        assert!(!artifacts.contains("hibernate-core"));
        assert!(!artifacts.contains("private-plugin"));
    }

    #[test]
    fn maven_pom_parser_rejects_malformed_xml_and_entity_declarations() {
        assert!(parse_maven_pom_dependencies("<project><dependencies></project>").is_err());
        assert!(parse_maven_pom_dependencies("<!DOCTYPE project [<!ENTITY x \"bad\">]><project/>").is_err());
        assert!(parse_maven_pom_dependencies("<project><dependencies><dependency><artifactId><x>bad</x></artifactId></dependency></dependencies></project>").is_err());
    }

    #[test]
    fn maven_pom_inspector_withholds_private_artifact_ids_and_versions() {
        let root = temp_root("maven-pom-private");
        let project = root.join("workspace");
        fs::create_dir_all(&project).unwrap();
        fs::write(project.join("pom.xml"),
            "<project><dependencies><dependency><artifactId>private-acme-library</artifactId><version>7.8.9</version></dependency><dependency><artifactId>spring-boot-starter-web</artifactId></dependency></dependencies></project>"
        ).unwrap();
        let files = collect_vscode_workspace_metadata(&project).unwrap().0;
        assert!(files.iter().any(|(path, _)| path == "pom.xml"));
        let summary = inspect_maven_pom_files(&project, &files).unwrap();
        assert!(summary.contains("Spring Boot Web"));
        assert!(!summary.contains("private-acme-library"));
        assert!(!summary.contains("7.8.9"));
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn maven_pom_inspector_rejects_oversized_and_symlinked_manifests() {
        let root = temp_root("maven-pom-bounds");
        let project = root.join("workspace");
        let outside = temp_root("maven-pom-outside");
        fs::create_dir_all(&project).unwrap();
        let manifest = project.join("pom.xml");
        fs::write(&manifest, vec![b'a'; MAX_VSCODE_FILE_READ_BYTES as usize + 1]).unwrap();
        let files = vec![("pom.xml".to_string(), fs::metadata(&manifest).unwrap().len())];
        assert!(inspect_maven_pom_files(&project, &files).unwrap().contains("over the 16 KiB file limit"));
        #[cfg(unix)] {
            use std::os::unix::fs::symlink;
            fs::write(outside.join("pom.xml"), "<project/>").unwrap();
            fs::remove_file(&manifest).unwrap();
            symlink(outside.join("pom.xml"), &manifest).unwrap();
            let files = vec![("pom.xml".to_string(), fs::metadata(outside.join("pom.xml")).unwrap().len())];
            assert!(inspect_maven_pom_files(&project, &files).unwrap().contains("path failed safe resolution"));
        }
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside);
    }

    #[test]
    fn gradle_parser_recognizes_only_simple_direct_dependency_notations() {
        let content = "plugins {\n    id 'java'\n}\ndependencies {\n    implementation 'org.springframework.boot:spring-boot-starter-web:3.3.0' // comment\n    testImplementation(\"org.junit.jupiter:junit-jupiter:5.11.0\")\n    implementation(\"com.acme:private-sdk:1.2.3\")\n    constraints {\n        implementation(\"org.hibernate:hibernate-core:6.0.0\")\n    }\n    implementation(libs.jackson)\n}\n";
        let (count, artifacts) = parse_gradle_dependency_declarations(content).unwrap();
        assert_eq!(count, 3);
        assert!(artifacts.contains("spring-boot-starter-web"));
        assert!(artifacts.contains("junit-jupiter"));
        assert!(artifacts.contains("private-sdk"));
        assert!(!artifacts.contains("hibernate-core"));
        assert!(!artifacts.contains("jackson"));
    }

    #[test]
    fn gradle_parser_rejects_unclosed_blocks_and_ignores_dynamic_coordinates() {
        assert!(parse_gradle_dependency_declarations("dependencies {\n implementation(\"org.example:library:1.0.0\")\n").is_err());
        let (count, artifacts) = parse_gradle_dependency_declarations(
            "dependencies {\n implementation(\"org.example:library:$version\")\n implementation(\"org.example:dynamic:1.+\")\n implementation(project(\":shared\"))\n}\n"
        ).unwrap();
        assert_eq!(count, 0);
        assert!(artifacts.is_empty());
    }

    #[test]
    fn gradle_inspector_withholds_private_coordinates_and_versions() {
        let root = temp_root("gradle-build-private");
        let project = root.join("workspace");
        fs::create_dir_all(&project).unwrap();
        fs::write(project.join("build.gradle.kts"),
            "dependencies {\n implementation(\"org.springframework.boot:spring-boot-starter-web:3.3.0\")\n implementation(\"com.acme:private-sdk:7.8.9\")\n}\n"
        ).unwrap();
        let files = collect_vscode_workspace_metadata(&project).unwrap().0;
        assert!(files.iter().any(|(path, _)| path == "build.gradle.kts"));
        let summary = inspect_gradle_build_files(&project, &files).unwrap();
        assert!(summary.contains("Spring Boot Web"));
        assert!(!summary.contains("private-sdk"));
        assert!(!summary.contains("7.8.9"));
        assert!(!summary.contains("3.3.0"));
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn gradle_inspector_rejects_oversized_and_symlinked_manifests() {
        let root = temp_root("gradle-build-bounds");
        let project = root.join("workspace");
        let outside = temp_root("gradle-build-outside");
        fs::create_dir_all(&project).unwrap();
        let manifest = project.join("build.gradle");
        fs::write(&manifest, vec![b'a'; MAX_VSCODE_FILE_READ_BYTES as usize + 1]).unwrap();
        let files = vec![("build.gradle".to_string(), fs::metadata(&manifest).unwrap().len())];
        assert!(inspect_gradle_build_files(&project, &files).unwrap().contains("over the 16 KiB file limit"));
        #[cfg(unix)] {
            use std::os::unix::fs::symlink;
            fs::write(outside.join("build.gradle"), "dependencies {}\n").unwrap();
            fs::remove_file(&manifest).unwrap();
            symlink(outside.join("build.gradle"), &manifest).unwrap();
            let files = vec![("build.gradle".to_string(), fs::metadata(outside.join("build.gradle")).unwrap().len())];
            assert!(inspect_gradle_build_files(&project, &files).unwrap().contains("path failed safe resolution"));
        }
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside);
    }

    #[test]
    fn godot_project_requires_a_regular_project_manifest() {
        let root = temp_root("godot");
        let project = root.join("game");
        fs::create_dir_all(&project).unwrap();
        assert!(validate_project_path("godot", project.to_str().unwrap(), &[root.clone()]).is_err());
        fs::write(project.join("project.godot"), b"config_version=5").unwrap();
        assert!(validate_project_path("godot", project.to_str().unwrap(), &[root.clone()]).is_ok());
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn godot_scene_inspector_summarizes_safe_main_scene_and_local_resources_without_returning_content() {
        let root = temp_root("godot-scene-safe");
        let project = root.join("game");
        fs::create_dir_all(project.join("scenes")).unwrap();
        fs::create_dir_all(project.join("scripts")).unwrap();
        fs::write(project.join("project.godot"), b"[application]\nrun/main_scene=\"res://scenes/main.tscn\"\n").unwrap();
        fs::write(
            project.join("scenes/main.tscn"),
            b"[gd_scene load_steps=2 format=3]\n\n[ext_resource type=\"Script\" path=\"res://scripts/player.gd\" id=\"1\"]\n[node name=\"Main\" type=\"Node2D\"]\nscript = ExtResource(\"1\")\n[sub_resource type=\"Resource\" id=\"Resource_demo\"]\n"
        ).unwrap();
        fs::write(project.join("scripts/player.gd"), b"extends Node2D\nconst PRIVATE_LABEL = \"do-not-return-this-content\"\n").unwrap();

        let canonical = fs::canonicalize(&project).unwrap();
        let summary = inspect_godot_scene_summary(&canonical);
        assert!(summary.contains("res://scenes/main.tscn"));
        assert!(summary.contains("node sections=1"));
        assert!(summary.contains("sub-resource sections=1"));
        assert!(summary.contains("1 verified"));
        assert!(!summary.contains("extends Node2D"));
        assert!(!summary.contains("do-not-return-this-content"));
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn godot_scene_inspector_rejects_traversal_and_bounds_scene_reads() {
        let root = temp_root("godot-scene-bounds");
        let project = root.join("game");
        fs::create_dir_all(project.join("scenes")).unwrap();
        fs::write(project.join("project.godot"), b"[application]\nrun/main_scene=\"res://scenes/main.tscn\"\n").unwrap();
        fs::write(
            project.join("scenes/main.tscn"),
            b"[gd_scene load_steps=2 format=3]\n[ext_resource type=\"Script\" path=\"res://../outside.gd\" id=\"1\"]\n"
        ).unwrap();
        let canonical = fs::canonicalize(&project).unwrap();
        let summary = inspect_godot_scene_summary(&canonical);
        assert!(summary.contains("1 rejected/missing"));
        fs::write(project.join("scenes/main.tscn"), vec![b'a'; MAX_GODOT_SCENE_BYTES as usize + 1]).unwrap();
        let oversized = inspect_godot_scene_summary(&canonical);
        assert!(oversized.contains("bounded read policy"));
        let _ = fs::remove_dir_all(root);
    }

    #[cfg(unix)]
    #[test]
    fn godot_scene_inspector_rejects_symlinked_external_resources() {
        use std::os::unix::fs::symlink;
        let root = temp_root("godot-scene-symlink");
        let project = root.join("game");
        let outside = temp_root("godot-scene-symlink-outside");
        fs::create_dir_all(project.join("scenes")).unwrap();
        fs::create_dir_all(project.join("assets")).unwrap();
        fs::write(project.join("project.godot"), b"[application]\nrun/main_scene=\"res://scenes/main.tscn\"\n").unwrap();
        fs::write(project.join("scenes/main.tscn"), b"[gd_scene format=3]\n[ext_resource type=\"Texture2D\" path=\"res://assets/external.png\" id=\"1\"]\n").unwrap();
        fs::write(outside.join("external.png"), b"image").unwrap();
        symlink(outside.join("external.png"), project.join("assets/external.png")).unwrap();
        let canonical = fs::canonicalize(&project).unwrap();
        let summary = inspect_godot_scene_summary(&canonical);
        assert!(summary.contains("1 rejected/missing"));
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside);
    }

    #[test]
    fn godot_main_scene_parser_rejects_duplicate_and_unquoted_values() {
        assert!(parse_godot_main_scene_setting("[application]\nrun/main_scene=\"res://main.tscn\"\nrun/main_scene=\"res://other.tscn\"\n").is_err());
        assert!(parse_godot_main_scene_setting("[application]\nrun/main_scene=res://main.tscn\n").is_err());
        assert_eq!(
            parse_godot_main_scene_setting("[rendering]\nrenderer=\"gl_compatibility\"\n[application]\nrun/main_scene=\"res://main.tscn\"\n").unwrap(),
            Some("res://main.tscn".to_string())
        );
    }

    #[test]
    fn unity_project_requires_standard_project_markers_without_running_editor() {
        let root = temp_root("unity");
        let project = root.join("game");
        fs::create_dir_all(project.join("Assets")).unwrap();
        fs::create_dir_all(project.join("ProjectSettings")).unwrap();
        assert!(validate_project_path("unity", project.to_str().unwrap(), &[root.clone()]).is_err());
        fs::write(project.join("ProjectSettings").join("ProjectVersion.txt"), b"m_EditorVersion: 2022.3").unwrap();
        assert!(validate_project_path("unity", project.to_str().unwrap(), &[root.clone()]).is_ok());
        let _ = fs::remove_dir_all(root);
    }

    #[cfg(unix)]
    #[test]
    fn unity_project_rejects_a_symlinked_packages_manifest_parent() {
        use std::os::unix::fs::symlink;
        let root = temp_root("unity-symlink");
        let project = root.join("game");
        let outside = temp_root("unity-packages-outside");
        fs::create_dir_all(project.join("Assets")).unwrap();
        fs::create_dir_all(project.join("ProjectSettings")).unwrap();
        fs::create_dir_all(outside.join("Packages")).unwrap();
        fs::write(outside.join("Packages").join("manifest.json"), b"{}").unwrap();
        symlink(outside.join("Packages"), project.join("Packages")).unwrap();
        assert!(validate_project_path("unity", project.to_str().unwrap(), &[root.clone()]).is_err());
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside);
    }

    #[test]
    fn unity_hub_open_project_is_explicitly_disabled() {
        let result = open_project(r#"{"adapterId":"unity","path":"/tmp/UnityProject"}"#);
        assert!(result.unwrap_err().contains("read-only project verification"));
    }

    #[test]
    fn inkscape_svg_editor_accepts_benign_svg_and_rejects_active_content() {
        let safe = r#"<svg xmlns="http://www.w3.org/2000/svg"><rect width="20" height="10" fill="#fff"/></svg>"#;
        assert!(validate_inkscape_svg(safe, "SVG").is_ok());

        let script = r#"<svg><script>alert(1)</script></svg>"#;
        assert!(validate_inkscape_svg(script, "SVG").is_err());
        let event = r#"<svg><rect onload = "alert(1)"/></svg>"#;
        assert!(validate_inkscape_svg(event, "SVG").is_err());
        let external = r#"<svg><image href = "https://example.invalid/a.png"/></svg>"#;
        assert!(validate_inkscape_svg(external, "SVG").is_err());
        let doctype = r#"<!DOCTYPE svg [<!ENTITY x "y">]><svg>&x;</svg>"#;
        assert!(validate_inkscape_svg(doctype, "SVG").is_err());
        assert!(validate_inkscape_svg("<svg>", "SVG").is_err());
    }

    #[test]
    fn inkscape_svg_editor_rejects_oversized_replacement() {
        let oversized = format!("<svg>{}</svg>", "x".repeat(MAX_INKSCAPE_SVG_BYTES as usize));
        assert!(validate_inkscape_svg(&oversized, "SVG").unwrap_err().contains("8 KiB"));
    }

    #[test]
    fn inkscape_apply_and_rollback_parsers_require_exact_adapter_bound_hash_fields() {
        let hash = "a".repeat(64);
        let apply = format!(
            r#"{{"adapterId":"inkscape","path":"/tmp/design.svg","baseSha256":"{hash}","replacementSha256":"{hash}","replacementContent":"<svg></svg>","operationId":"{hash}"}}"#
        );
        assert!(parse_inkscape_file_apply_request(&apply).is_ok());
        let apply_extra = apply.replace(r#""operationId""#, r#""extra":true,"operationId""#);
        assert!(parse_inkscape_file_apply_request(&apply_extra).is_err());
        let wrong_apply = apply.replace(r#""inkscape""#, r#""vscode""#);
        assert!(parse_inkscape_file_apply_request(&wrong_apply).is_err());
        let rollback = format!(
            r#"{{"adapterId":"inkscape","path":"/tmp/design.svg","backupId":"{hash}","expectedCurrentSha256":"{hash}","originalSha256":"{hash}"}}"#
        );
        assert!(parse_inkscape_file_rollback_request(&rollback).is_ok());
        let rollback_extra = rollback.replace(r#""originalSha256""#, r#""extra":true,"originalSha256""#);
        assert!(parse_inkscape_file_rollback_request(&rollback_extra).is_err());
        let wrong_rollback = rollback.replace(r#""inkscape""#, r#""vscode""#);
        assert!(parse_inkscape_file_rollback_request(&wrong_rollback).is_err());
    }

    #[test]
    fn inkscape_svg_preview_requires_exact_adapter_and_request_fields() {
        assert!(preview_inkscape_svg_edit("{}").is_err());
        assert!(preview_inkscape_svg_edit(
            r#"{"adapterId":"vscode","path":"/tmp/design.svg","replacementContent":"<svg></svg>"}"#
        ).unwrap_err().contains("Inkscape SVG only"));
        assert!(preview_inkscape_svg_edit(
            r#"{"adapterId":"inkscape","path":"/tmp/design.svg","replacementContent":"<svg></svg>","unexpected":true}"#
        ).unwrap_err().contains("only adapterId, path and replacementContent"));
    }

    #[test]
    fn creative_document_header_checks_recognize_supported_container_signatures() {
        let root = temp_root("creative-signatures");
        let blender = root.join("scene.blend");
        let krita = root.join("image.kra");
        let gimp = root.join("image.xcf");
        let svg = root.join("art.svg");
        let audacity = root.join("audio.aup3");
        let mut blender_header = b"BLENDER-v300".to_vec();
        blender_header.extend(std::iter::repeat(b'x').take(8 * 1024));
        fs::write(&blender, &blender_header).unwrap();
        fs::write(&krita, b"PK\x03\x04archive").unwrap();
        fs::write(&gimp, b"gimp xcf v001\0").unwrap();
        fs::write(&svg, b"<?xml version=\"1.0\"?><svg xmlns=\"http://www.w3.org/2000/svg\"></svg>").unwrap();
        fs::write(&audacity, b"SQLite format 3\0database").unwrap();

        assert_eq!(document_signature_summary("blender", &blender), "Blender .blend header recognized");
        assert_eq!(document_signature_summary("krita", &krita), "Krita/OpenRaster ZIP container signature recognized");
        assert_eq!(document_signature_summary("gimp", &gimp), "GIMP XCF signature recognized");
        assert_eq!(document_signature_summary("inkscape", &svg), "SVG root marker found in bounded header");
        assert_eq!(document_signature_summary("audacity", &audacity), "Audacity SQLite project signature recognized");
        let _ = fs::remove_dir_all(root);
    }

    #[cfg(unix)]
    #[test]
    fn symlink_cannot_escape_an_approved_root() {
        use std::os::unix::fs::symlink;
        let root = temp_root("symlink-root");
        let outside = temp_root("symlink-outside");
        let outside_project = outside.join("project");
        fs::create_dir_all(&outside_project).unwrap();
        symlink(&outside_project, root.join("escape")).unwrap();

        assert!(validate_project_path("vscode", root.join("escape").to_str().unwrap(), &[root.clone()]).is_err());
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside);
    }

    #[test]
    fn vscode_workspace_inspector_lists_metadata_only_and_skips_sensitive_or_generated_paths() {
        let root = temp_root("vscode-inspect");
        fs::create_dir_all(root.join("src")).unwrap();
        fs::create_dir_all(root.join("node_modules/pkg")).unwrap();
        fs::create_dir_all(root.join("target/debug")).unwrap();
        fs::create_dir_all(root.join(".git")).unwrap();
        fs::write(root.join("src/main.rs"), b"fn main() {}").unwrap();
        fs::write(root.join("README.md"), b"private project notes").unwrap();
        fs::write(root.join(".env"), b"SECRET=value").unwrap();
        fs::write(root.join("service-credentials.json"), b"{}").unwrap();
        fs::write(root.join("node_modules/pkg/index.js"), b"module").unwrap();
        fs::write(root.join("target/debug/generated.rs"), b"generated").unwrap();
        fs::write(root.join(".git/config"), b"remote config").unwrap();

        let (files, truncated) = collect_vscode_workspace_metadata(&root).unwrap();
        let paths: Vec<String> = files.iter().map(|(path, _)| path.clone()).collect();
        assert!(paths.contains(&"src/main.rs".to_string()));
        assert!(paths.contains(&"README.md".to_string()));
        assert!(!paths.iter().any(|path| path.contains(".env")));
        assert!(!paths.iter().any(|path| path.contains("credentials")));
        assert!(!paths.iter().any(|path| path.contains("node_modules")));
        assert!(!paths.iter().any(|path| path.starts_with("target/")));
        assert!(!paths.iter().any(|path| path.starts_with(".git/")));
        assert!(!truncated);
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn vscode_workspace_inspector_is_bounded_and_reports_truncation() {
        let root = temp_root("vscode-inspect-bound");
        fs::create_dir_all(&root).unwrap();
        for index in 0..(MAX_VSCODE_INSPECTION_FILES + 12) {
            fs::write(root.join(format!("source-{index:03}.rs")), b"fn f() {}").unwrap();
        }
        let (files, truncated) = collect_vscode_workspace_metadata(&root).unwrap();
        assert_eq!(files.len(), MAX_VSCODE_INSPECTION_FILES);
        assert!(truncated);
        let _ = fs::remove_dir_all(root);
    }

    #[cfg(unix)]
    #[test]
    fn vscode_workspace_inspector_does_not_follow_symlinks() {
        use std::os::unix::fs::symlink;
        let root = temp_root("vscode-inspect-symlink");
        let outside = temp_root("vscode-inspect-outside");
        fs::write(outside.join("outside.rs"), b"outside").unwrap();
        symlink(outside.join("outside.rs"), root.join("linked.rs")).unwrap();
        let (files, _) = collect_vscode_workspace_metadata(&root).unwrap();
        assert!(!files.iter().any(|(path, _)| path == "linked.rs"));
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside);
    }

    #[test]
    fn vscode_workspace_inspector_rejects_other_adapters_and_extra_payload_fields() {
        assert!(parse_vscode_inspection_path(r#"{"adapterId":"blender","path":"/tmp/project"}"#).is_err());
        assert!(parse_vscode_inspection_path(r#"{"adapterId":"vscode","path":"/tmp/project","readContents":true}"#).is_err());
        assert!(parse_vscode_inspection_path(r#"{"adapterId":"vscode"}"#).is_err());
        assert_eq!(
            parse_vscode_inspection_path(r#"{"adapterId":"vscode","path":"/tmp/project"}"#).unwrap(),
            "/tmp/project"
        );
        assert_eq!(
            parse_project_inspection_request(r#"{"adapterId":"intellij-idea","path":"/tmp/idea-project"}"#).unwrap(),
            ("intellij-idea".to_string(), "/tmp/idea-project".to_string())
        );
        for supported in ["blender", "unity", "godot", "krita", "gimp", "inkscape", "audacity"] {
            let payload = format!(r#"{{"adapterId":"{}","path":"/tmp/project"}}"#, supported);
            assert!(parse_project_inspection_request(&payload).is_ok());
        }
        for unsupported in ["obs-studio", "steam"] {
            let payload = format!(r#"{{"adapterId":"{}","path":"/tmp/project"}}"#, unsupported);
            assert!(parse_project_inspection_request(&payload).is_err());
        }
        assert!(include_vscode_inspection_file("main.rs"));
        assert!(!include_vscode_inspection_file(".env"));
        assert!(!include_vscode_inspection_file("service-credentials.json"));
        assert!(!include_vscode_inspection_file("firebase-adminsdk.json"));
        assert!(include_vscode_inspection_file("Cargo.toml"));
        assert!(include_vscode_inspection_file("package.json"));
        assert!(include_vscode_inspection_file("pyproject.toml"));
        assert!(include_vscode_inspection_file("go.mod"));
        assert!(include_vscode_inspection_file("pubspec.yaml"));
        assert!(include_vscode_inspection_file("build.gradle"));
        assert!(include_vscode_inspection_file("build.gradle.kts"));
        assert!(include_vscode_inspection_file("app.iml"));
        assert!(include_vscode_inspection_file("solution.sln"));
        assert!(include_vscode_inspection_file("Project.csproj"));
        assert!(include_vscode_inspection_file("player.gd"));
        assert!(include_vscode_inspection_file("world.tscn"));
        assert!(include_vscode_inspection_file("terrain.compute"));
        assert!(include_vscode_inspection_file("Game.asmdef"));
    }



    #[test]
    fn vscode_file_reader_returns_one_small_safe_utf8_file_without_modifying_it() {
        let root = temp_root("vscode-file-read");
        let source = root.join("src");
        fs::create_dir_all(&source).unwrap();
        let file = source.join("main.rs");
        fs::write(&file, b"fn main() { println!(\"hello\"); }\n").unwrap();
        let project = fs::canonicalize(&root).unwrap();

        let output = read_vscode_file_from_workspace(&project, "src/main.rs").unwrap();
        assert!(output.contains("VS Code read-only file inspection"));
        assert!(output.contains("File: src/main.rs"));
        assert!(output.contains("println!"));
        assert_eq!(fs::read(&file).unwrap(), b"fn main() { println!(\"hello\"); }\n");
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn vscode_file_reader_rejects_traversal_hidden_generated_and_unapproved_paths() {
        let root = temp_root("vscode-file-paths");
        fs::create_dir_all(root.join("src")).unwrap();
        fs::create_dir_all(root.join("node_modules/pkg")).unwrap();
        fs::write(root.join("src/main.rs"), b"safe").unwrap();
        fs::write(root.join(".env"), b"PRIVATE=value").unwrap();
        fs::write(root.join("service-credentials.json"), b"{}").unwrap();
        fs::write(root.join("node_modules/pkg/index.js"), b"module").unwrap();
        let project = fs::canonicalize(&root).unwrap();

        for path in [
            "../outside.rs",
            "src/../../outside.rs",
            "/etc/passwd",
            "src\\main.rs",
            "src//main.rs",
            ".env",
            ".git/config",
            "node_modules/pkg/index.js",
            "service-credentials.json",
            "missing.rs",
        ] {
            assert!(read_vscode_file_from_workspace(&project, path).is_err(), "path should be rejected: {path}");
        }
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn vscode_file_reader_rejects_binary_large_and_sensitive_content() {
        let root = temp_root("vscode-file-content");
        fs::write(root.join("binary.rs"), b"safe\0binary").unwrap();
        fs::write(root.join("large.rs"), vec![b'a'; MAX_VSCODE_FILE_READ_BYTES as usize + 1]).unwrap();
        let secret_like = format!("const token = \"{}{}\";", "ghp_", "x".repeat(24));
        fs::write(root.join("sample.rs"), secret_like).unwrap();
        let project = fs::canonicalize(&root).unwrap();

        assert!(read_vscode_file_from_workspace(&project, "binary.rs").is_err());
        assert!(read_vscode_file_from_workspace(&project, "large.rs").is_err());
        assert!(read_vscode_file_from_workspace(&project, "sample.rs").is_err());
        let _ = fs::remove_dir_all(root);
    }

    #[cfg(unix)]
    #[test]
    fn vscode_file_reader_rejects_symlinks_even_when_the_target_is_inside_the_workspace() {
        use std::os::unix::fs::symlink;
        let root = temp_root("vscode-file-symlink");
        let source = root.join("src");
        fs::create_dir_all(&source).unwrap();
        fs::write(source.join("real.rs"), b"safe").unwrap();
        symlink(source.join("real.rs"), source.join("linked.rs")).unwrap();
        let project = fs::canonicalize(&root).unwrap();

        assert!(read_vscode_file_from_workspace(&project, "src/linked.rs").is_err());
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn vscode_file_reader_requires_exact_request_fields_and_vscode_adapter() {
        let valid = r#"{"adapterId":"vscode","projectPath":"/tmp/project","relativePath":"src/main.rs"}"#;
        assert_eq!(
            parse_vscode_file_read_request(valid).unwrap(),
            ("/tmp/project".to_string(), "src/main.rs".to_string())
        );
        assert!(parse_vscode_file_read_request(r#"{"adapterId":"blender","projectPath":"/tmp/project","relativePath":"src/main.rs"}"#).is_err());
        assert!(parse_vscode_file_read_request(r#"{"adapterId":"vscode","projectPath":"/tmp/project","relativePath":"src/main.rs","write":true}"#).is_err());
        assert!(parse_vscode_file_read_request(r#"{"adapterId":"vscode","projectPath":"/tmp/project"}"#).is_err());
        assert!(parse_vscode_file_read_request(&" ".repeat(MAX_VSCODE_FILE_READ_REQUEST_BYTES + 1)).is_err());
    }


    #[test]
    fn vscode_structured_patch_requires_exact_context_and_preserves_newlines() {
        let source = "alpha\nbeta\ngamma\n";
        let patch = serde_json::json!([
            {"startLine": 2, "expectedLines": ["beta"], "replacementLines": ["BETA", "between"]}
        ]);
        assert_eq!(
            apply_vscode_structured_patch(source, &patch).unwrap(),
            "alpha\nBETA\nbetween\ngamma\n"
        );

        let stale = serde_json::json!([
            {"startLine": 2, "expectedLines": ["old-beta"], "replacementLines": ["BETA"]}
        ]);
        assert!(apply_vscode_structured_patch(source, &stale).is_err());
    }

    #[test]
    fn vscode_structured_patch_rejects_overlaps_extra_fields_and_traversal_shape() {
        let source = "one\ntwo\nthree";
        let overlap = serde_json::json!([
            {"startLine": 1, "expectedLines": ["one", "two"], "replacementLines": ["x"]},
            {"startLine": 2, "expectedLines": ["two"], "replacementLines": ["y"]}
        ]);
        assert!(apply_vscode_structured_patch(source, &overlap).is_err());

        let extra = serde_json::json!([
            {"startLine": 1, "expectedLines": ["one"], "replacementLines": ["x"], "path": "../secrets"}
        ]);
        assert!(apply_vscode_structured_patch(source, &extra).is_err());

        let empty = serde_json::json!([]);
        assert!(apply_vscode_structured_patch(source, &empty).is_err());
    }

    #[test]
    fn vscode_edit_preview_shows_full_before_and_after_and_never_writes() {
        let root = temp_root("vscode-edit-preview");
        fs::write(root.join("main.rs"), b"fn main() { println!(\"old\"); }\n").unwrap();
        let project = fs::canonicalize(&root).unwrap();
        let output = build_vscode_file_edit_preview(
            &project,
            "main.rs",
            "fn main() { println!(\"new\"); }\n"
        ).unwrap();
        let json: serde_json::Value = serde_json::from_str(&output).unwrap();
        assert_eq!(json["writePerformed"], false);
        assert_eq!(json["relativePath"], "main.rs");
        assert!(json["preview"].as_str().unwrap().contains("CURRENT FILE"));
        assert!(json["preview"].as_str().unwrap().contains("PROPOSED FILE"));
        assert!(json["preview"].as_str().unwrap().contains("println!(\"new\")"));
        assert_eq!(fs::read(root.join("main.rs")).unwrap(), b"fn main() { println!(\"old\"); }\n");
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn vscode_edit_preview_rejects_oversized_binary_sensitive_and_unchanged_content() {
        let root = temp_root("vscode-edit-preview-guards");
        fs::write(root.join("main.rs"), b"fn main() {}\n").unwrap();
        let project = fs::canonicalize(&root).unwrap();
        let oversized = "a".repeat(MAX_VSCODE_FILE_EDIT_CONTENT_BYTES + 1);
        assert!(build_vscode_file_edit_preview(&project, "main.rs", &oversized).is_err());
        assert!(build_vscode_file_edit_preview(&project, "main.rs", "unsafe\0binary").is_err());
        let secret = format!("const token = \"{}{}\";", "ghp_", "x".repeat(24));
        assert!(build_vscode_file_edit_preview(&project, "main.rs", &secret).is_err());
        assert!(build_vscode_file_edit_preview(&project, "main.rs", "fn main() {}\n").is_err());
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn vscode_edit_preview_rejects_path_traversal_hidden_files_and_symlinks() {
        let root = temp_root("vscode-edit-preview-paths");
        fs::write(root.join("main.rs"), b"fn main() {}\n").unwrap();
        fs::write(root.join(".env"), b"PRIVATE=value").unwrap();
        let project = fs::canonicalize(&root).unwrap();
        assert!(build_vscode_file_edit_preview(&project, "../main.rs", "changed").is_err());
        assert!(build_vscode_file_edit_preview(&project, ".env", "changed").is_err());
        #[cfg(unix)] {
            use std::os::unix::fs::symlink;
            symlink(root.join("main.rs"), root.join("linked.rs")).unwrap();
            assert!(build_vscode_file_edit_preview(&project, "linked.rs", "changed").is_err());
        }
        let _ = fs::remove_dir_all(root);
    }


    #[test]
    fn vscode_edit_preview_request_requires_exact_vscode_fields() {
        let valid = r#"{"adapterId":"vscode","projectPath":"/tmp/project","relativePath":"src/main.rs","replacementContent":"fn main() {}\n"}"#;
        assert_eq!(
            parse_vscode_file_edit_request(valid).unwrap(),
            ("/tmp/project".to_string(), "src/main.rs".to_string(), "fn main() {}\n".to_string())
        );
        assert!(parse_vscode_file_edit_request(r#"{"adapterId":"blender","projectPath":"/tmp/project","relativePath":"src/main.rs","replacementContent":"x"}"#).is_err());
        assert!(parse_vscode_file_edit_request(r#"{"adapterId":"vscode","projectPath":"/tmp/project","relativePath":"src/main.rs","replacementContent":"x","write":true}"#).is_err());
        assert!(parse_vscode_file_edit_request(r#"{"adapterId":"vscode","projectPath":"/tmp/project","relativePath":"src/main.rs"}"#).is_err());
        assert!(parse_vscode_file_edit_request(&" ".repeat(MAX_VSCODE_FILE_EDIT_REQUEST_BYTES + 1)).is_err());
    }

    #[test]
    fn vscode_file_apply_parser_requires_exact_fields_and_matching_sha_shapes() {
        let base_sha = "a".repeat(64);
        let replacement_sha = "b".repeat(64);
        let operation_id = "c".repeat(64);
        let valid = serde_json::json!({
            "adapterId": "vscode",
            "projectPath": "/tmp/project",
            "relativePath": "src/main.rs",
            "baseSha256": base_sha,
            "replacementSha256": replacement_sha,
            "replacementContent": "fn main() {}",
            "operationId": operation_id
        }).to_string();
        let parsed = parse_vscode_file_apply_request(&valid).unwrap();
        assert_eq!(parsed.0, "/tmp/project");
        assert_eq!(parsed.1, "src/main.rs");
        assert_eq!(parsed.2, "a".repeat(64));
        assert_eq!(parsed.3, "b".repeat(64));
        assert_eq!(parsed.4, "fn main() {}");
        assert_eq!(parsed.5, "c".repeat(64));

        let mut extra: serde_json::Value = serde_json::from_str(&valid).unwrap();
        extra["unexpected"] = serde_json::Value::Bool(true);
        assert!(parse_vscode_file_apply_request(&extra.to_string()).is_err());

        let mut invalid_hash: serde_json::Value = serde_json::from_str(&valid).unwrap();
        invalid_hash["operationId"] = serde_json::Value::String("not-a-sha".to_string());
        assert!(parse_vscode_file_apply_request(&invalid_hash.to_string()).is_err());

        let mut wrong_adapter: serde_json::Value = serde_json::from_str(&valid).unwrap();
        wrong_adapter["adapterId"] = serde_json::Value::String("blender".to_string());
        assert!(parse_vscode_file_apply_request(&wrong_adapter.to_string()).is_err());
    }

    #[test]
    fn vscode_file_rollback_parser_requires_exact_fields_and_canonical_ids() {
        let valid = serde_json::json!({
            "adapterId": "vscode",
            "projectPath": "/tmp/project",
            "relativePath": "src/main.rs",
            "backupId": "d".repeat(64),
            "expectedCurrentSha256": "e".repeat(64),
            "originalSha256": "f".repeat(64)
        }).to_string();
        let parsed = parse_vscode_file_rollback_request(&valid).unwrap();
        assert_eq!(parsed, (
            "/tmp/project".to_string(),
            "src/main.rs".to_string(),
            "d".repeat(64),
            "e".repeat(64),
            "f".repeat(64)
        ));

        let mut extra: serde_json::Value = serde_json::from_str(&valid).unwrap();
        extra["force"] = serde_json::Value::Bool(true);
        assert!(parse_vscode_file_rollback_request(&extra.to_string()).is_err());

        let mut invalid_id: serde_json::Value = serde_json::from_str(&valid).unwrap();
        invalid_id["backupId"] = serde_json::Value::String("../backup".to_string());
        assert!(parse_vscode_file_rollback_request(&invalid_id.to_string()).is_err());
    }

    #[test]
    fn vscode_backup_retention_removes_orphans_and_expired_records_but_keeps_live_backups() {
        let root = temp_root("vscode-backup-retention");
        let orphan_id = "a".repeat(64);
        fs::write(root.join(format!("{orphan_id}.bak")), b"orphan").unwrap();

        let expired_id = "b".repeat(64);
        let expired_backup = root.join(format!("{expired_id}.bak"));
        let expired_manifest = root.join(format!("{expired_id}.json"));
        fs::write(&expired_backup, b"expired").unwrap();
        let expired = serde_json::json!({
            "backupVersion": "1.0.0",
            "adapterId": "vscode",
            "backupId": expired_id,
            "projectPath": "/tmp/project",
            "relativePath": "main.rs",
            "baseSha256": "1".repeat(64),
            "replacementSha256": "2".repeat(64),
            "createdAtUnixMs": 1u64
        });
        fs::write(&expired_manifest, serde_json::to_vec(&expired).unwrap()).unwrap();

        let live_id = "c".repeat(64);
        let live_backup = root.join(format!("{live_id}.bak"));
        let live_manifest = root.join(format!("{live_id}.json"));
        fs::write(&live_backup, b"live").unwrap();
        let live_sha = format!("{:x}", Sha256::digest(b"live"));
        let live = serde_json::json!({
            "backupVersion": "1.0.0",
            "adapterId": "vscode",
            "backupId": live_id,
            "projectPath": "/tmp/project",
            "relativePath": "main.rs",
            "baseSha256": live_sha,
            "replacementSha256": "4".repeat(64),
            "createdAtUnixMs": current_unix_time_ms().unwrap()
        });
        fs::write(&live_manifest, serde_json::to_vec(&live).unwrap()).unwrap();

        cleanup_expired_vscode_backups(&root, 128).unwrap();
        assert!(!root.join(format!("{orphan_id}.bak")).exists());
        assert!(!expired_backup.exists());
        assert!(!expired_manifest.exists());
        assert!(live_backup.exists());
        assert!(live_manifest.exists());

        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn vscode_backup_retention_fails_closed_at_record_limit_without_evicting_live_backups() {
        let root = temp_root("vscode-backup-limit");
        let now = current_unix_time_ms().unwrap();
        let live_sha = format!("{:x}", Sha256::digest(b"live"));
        for index in 0..MAX_VSCODE_BACKUP_RECORDS {
            let id = format!("{:064x}", index + 1);
            let backup = root.join(format!("{id}.bak"));
            let manifest_path = root.join(format!("{id}.json"));
            fs::write(&backup, b"live").unwrap();
            let manifest = serde_json::json!({
                "backupVersion": "1.0.0",
                "adapterId": "vscode",
                "backupId": id,
                "projectPath": "/tmp/project",
                "relativePath": "main.rs",
                "baseSha256": live_sha,
                "replacementSha256": "6".repeat(64),
                "createdAtUnixMs": now
            });
            fs::write(&manifest_path, serde_json::to_vec(&manifest).unwrap()).unwrap();
        }
        assert!(cleanup_expired_vscode_backups(&root, 64).is_err());
        assert_eq!(
            fs::read_dir(&root).unwrap().count(),
            MAX_VSCODE_BACKUP_RECORDS * 2
        );
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn vscode_backup_list_request_rejects_extra_fields_wrong_adapters_and_oversized_payloads() {
        assert!(list_vscode_file_backups(
            r#"{"adapterId":"blender","projectPath":"/tmp/project"}"#
        ).is_err());
        assert!(list_vscode_file_backups(
            r#"{"adapterId":"vscode","projectPath":"/tmp/project","allProjects":true}"#
        ).is_err());
        assert!(list_vscode_file_backups(
            r#"{"adapterId":"vscode","projectPath":" "}"#
        ).is_err());
        assert!(list_vscode_file_backups(
            &" ".repeat(MAX_VSCODE_BACKUP_LIST_REQUEST_BYTES + 1)
        ).is_err());
    }

    #[test]
    fn vscode_atomic_replace_checks_source_hash_and_preserves_original_on_conflict() {
        let root = temp_root("vscode-atomic-replace");
        let file = root.join("main.rs");
        let original = b"fn main() { old_value(); }\n";
        let replacement = b"fn main() { new_value(); }\n";
        fs::write(&file, original).unwrap();
        let project = fs::canonicalize(&root).unwrap();
        let target = file.canonicalize().unwrap();
        let permissions = fs::metadata(&target).unwrap().permissions();
        let wrong_sha = format!("{:x}", Sha256::digest(b"not the original"));
        assert!(atomic_replace_vscode_file(
            &project,
            "main.rs",
            &target,
            replacement,
            &wrong_sha,
            permissions.clone()
        ).is_err());
        assert_eq!(fs::read(&target).unwrap(), original);

        let correct_sha = format!("{:x}", Sha256::digest(original));
        atomic_replace_vscode_file(
            &project,
            "main.rs",
            &target,
            replacement,
            &correct_sha,
            permissions
        ).unwrap();
        assert_eq!(fs::read(&target).unwrap(), replacement);
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn steam_vdf_parser_handles_nested_objects_comments_and_escaped_paths() {
        let raw = r#"
            // Steam library metadata
            "libraryfolders"
            {
                "0"
                {
                    "path" "C:\\Program Files (x86)\\Steam"
                    "apps" { "730" "1234" }
                }
                "1" { "path" "D:\\SteamLibrary" }
            }
        "#;
        let document = parse_steam_vdf_document(raw).unwrap();
        let folders = steam_vdf_object(&document, "libraryfolders").unwrap();
        let primary = steam_vdf_object(folders, "0").unwrap();
        assert_eq!(
            steam_vdf_scalar(primary, "path"),
            Some("C:\\Program Files (x86)\\Steam")
        );
        let second = steam_vdf_object(folders, "1").unwrap();
        assert_eq!(steam_vdf_scalar(second, "path"), Some("D:\\SteamLibrary"));
    }

    #[test]
    fn steam_vdf_parser_rejects_unclosed_objects_and_excessive_nesting() {
        assert!(parse_steam_vdf_document(r#""AppState" { "appid" "730" "#).is_err());
        let mut nested = String::from(r#""root" {"#);
        for _ in 0..(MAX_STEAM_VDF_DEPTH + 2) {
            nested.push_str(r#""nested" {"#);
        }
        nested.push_str(r#""value" "too-deep""#);
        for _ in 0..(MAX_STEAM_VDF_DEPTH + 3) {
            nested.push('}');
        }
        assert!(parse_steam_vdf_document(&nested).is_err());
    }

    #[test]
    fn steam_manifest_inventory_only_lists_fully_installed_games_in_detected_libraries() {
        let primary = temp_root("steam-primary-library");
        let extra = temp_root("steam-extra-library");
        let primary_apps = primary.join("steamapps");
        let extra_apps = extra.join("steamapps");
        fs::create_dir_all(primary_apps.join("common").join("Primary Game")).unwrap();
        fs::create_dir_all(extra_apps.join("common").join("Extra Game")).unwrap();
        fs::create_dir_all(primary_apps.join("common").join("Partial Game")).unwrap();

        let library_folders = format!(
            r#""libraryfolders" {{
                "0" {{ "path" "{}" }}
                "1" {{ "path" "{}" }}
            }}"#,
            primary.to_string_lossy().replace('\\', "\\\\"),
            extra.to_string_lossy().replace('\\', "\\\\")
        );
        fs::write(primary_apps.join("libraryfolders.vdf"), library_folders).unwrap();
        fs::write(
            primary_apps.join("appmanifest_730.acf"),
            r#""AppState" {
                "appid" "730"
                "name" "Primary Game"
                "installdir" "Primary Game"
                "StateFlags" "4"
            }"#,
        ).unwrap();
        fs::write(
            primary_apps.join("appmanifest_1234.acf"),
            r#""AppState" {
                "appid" "1234"
                "name" "Partial Game"
                "installdir" "Partial Game"
                "StateFlags" "2"
            }"#,
        ).unwrap();
        fs::write(
            extra_apps.join("appmanifest_999999.acf"),
            r#""AppState" {
                "appid" "999999"
                "name" "Extra Game"
                "installdir" "Extra Game"
                "StateFlags" "4"
            }"#,
        ).unwrap();

        let found = scan_steam_games_in_roots(&[primary.clone()]);
        assert_eq!(found.len(), 2);
        assert!(found.iter().any(|game| game.app_id == "730" && game.name == "Primary Game"));
        assert!(found.iter().any(|game| game.app_id == "999999" && game.name == "Extra Game"));
        assert!(!found.iter().any(|game| game.app_id == "1234"));

        let _ = fs::remove_dir_all(primary);
        let _ = fs::remove_dir_all(extra);
    }

    #[test]
    fn steam_manifest_inventory_rejects_traversal_install_directories_and_mismatched_ids() {
        let root = temp_root("steam-invalid-manifests");
        let steamapps = root.join("steamapps");
        fs::create_dir_all(steamapps.join("common")).unwrap();
        fs::write(
            steamapps.join("appmanifest_730.acf"),
            r#""AppState" {
                "appid" "730"
                "name" "Traversal Game"
                "installdir" "../outside"
                "StateFlags" "4"
            }"#,
        ).unwrap();
        fs::write(
            steamapps.join("appmanifest_731.acf"),
            r#""AppState" {
                "appid" "730"
                "name" "Mismatched Game"
                "installdir" "game"
                "StateFlags" "4"
            }"#,
        ).unwrap();
        let found = scan_steam_games_in_roots(&[root.clone()]);
        assert!(found.is_empty());
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn steam_app_ids_must_be_canonical_positive_decimal_values() {
        assert_eq!(validate_steam_app_id("730").unwrap(), "730");
        for invalid in ["", "0", "0730", "-1", "steam://run/730", "730/other", "4294967296", "12345678901"] {
            assert!(validate_steam_app_id(invalid).is_err(), "accepted invalid App ID: {invalid}");
        }
    }


}
 || character == '"' || character == '\'' ||
            character == '\0' || character.is_control()
    }) { return None; }
    Some(inner)
}

fn parse_gradle_dependency_coordinate(raw: &str) -> Option<String> {
    let coordinate = parse_gradle_quoted_literal(raw)?;
    let mut parts = coordinate.split(':');
    let group = parts.next()?;
    let artifact = parts.next()?;
    let version = parts.next()?;
    if parts.next().is_some() || group.is_empty() || artifact.is_empty() || version.is_empty() ||
        group.starts_with('.') || group.ends_with('.') || group.contains("..") ||
        !group.chars().all(|character| character.is_ascii_alphanumeric() || matches!(character, '.' | '-' | '_')) ||
        artifact.starts_with('.') || artifact.ends_with('.') || artifact.contains("..") ||
        !artifact.chars().all(|character| character.is_ascii_alphanumeric() || matches!(character, '.' | '-' | '_')) ||
        !version.chars().any(|character| character.is_ascii_digit()) ||
        !version.chars().all(|character| character.is_ascii_alphanumeric() || matches!(character, '.' | '-' | '_'))
    { return None; }
    Some(artifact.to_ascii_lowercase())
}

/// Recognizes only literal group:artifact:version notations on a single direct
/// dependency line. Project references, catalogs, maps and dynamic versions are ignored.
fn parse_gradle_dependency_line(line: &str) -> Option<String> {
    const CONFIGURATIONS: &[&str] = &[
        "implementation", "api", "compileOnly", "runtimeOnly",
        "testImplementation", "testCompileOnly", "testRuntimeOnly",
        "annotationProcessor", "testAnnotationProcessor", "kapt", "ksp",
        "androidTestImplementation", "debugImplementation", "releaseImplementation",
        "testFixturesApi", "testFixturesImplementation", "testFixturesRuntimeOnly"
    ];
    for configuration in CONFIGURATIONS {
        let Some(remainder) = line.strip_prefix(configuration) else { continue; };
        let remainder = remainder.trim_start();
        let literal = if remainder.starts_with('(') && remainder.ends_with(')') {
            &remainder[1..remainder.len() - 1]
        } else if remainder.starts_with('"') || remainder.starts_with('\'') {
            remainder
        } else { continue; };
        if let Some(artifact) = parse_gradle_dependency_coordinate(literal) { return Some(artifact); }
    }
    None
}

/// Bounded Gradle DSL subset: one root dependencies block and direct, single-line
/// literal dependency coordinates. This never evaluates Gradle code.
fn parse_gradle_dependency_declarations(content: &str) -> Result<(usize, std::collections::BTreeSet<String>), ()> {
    if content.len() > MAX_VSCODE_FILE_READ_BYTES as usize ||
        content.lines().take(513).count() > 512 || content.contains('\0') { return Err(()); }
    let mut brace_depth = 0usize;
    let mut dependencies_seen = false;
    let mut in_dependencies = false;
    let mut declaration_count = 0usize;
    let mut artifact_ids = std::collections::BTreeSet::new();

    for raw in content.lines() {
        let code = strip_gradle_line_comment(raw)?.trim();
        if code.is_empty() { continue; }
        let opens_dependencies = brace_depth == 0 && matches!(code, "dependencies {" | "dependencies{");
        if brace_depth == 0 && code.starts_with("dependencies") && code.contains('{') && !opens_dependencies {
            return Err(());
        }
        if opens_dependencies {
            if dependencies_seen { return Err(()); }
            dependencies_seen = true;
            in_dependencies = true;
        } else if in_dependencies && brace_depth == 1 {
            if let Some(artifact) = parse_gradle_dependency_line(code) {
                declaration_count = declaration_count.saturating_add(1);
                artifact_ids.insert(artifact);
            }
        }
        let next_depth = brace_depth as i32 + gradle_line_brace_delta(code)?;
        if next_depth < 0 || next_depth > 32 { return Err(()); }
        brace_depth = next_depth as usize;
        if in_dependencies && brace_depth == 0 { in_dependencies = false; }
    }
    if brace_depth != 0 || in_dependencies { return Err(()); }
    Ok((declaration_count, artifact_ids))
}

fn gradle_dependency_label(artifact_id: &str) -> Option<&'static str> {
    const KNOWN: &[(&str, &str)] = &[
        ("spring-boot-starter-web", "Spring Boot Web"), ("spring-boot-starter", "Spring Boot"),
        ("spring-boot-starter-test", "Spring Boot Test"), ("spring-webmvc", "Spring MVC"),
        ("spring-security-core", "Spring Security"), ("spring-security-config", "Spring Security"),
        ("hibernate-core", "Hibernate"), ("jakarta.servlet-api", "Servlet API"),
        ("javax.servlet-api", "Servlet API"), ("slf4j-api", "SLF4J"), ("logback-classic", "Logback"),
        ("junit", "JUnit"), ("junit-jupiter", "JUnit 5"), ("mockito-core", "Mockito"),
        ("jackson-databind", "Jackson"), ("lombok", "Lombok"), ("postgresql", "PostgreSQL JDBC"),
        ("mysql-connector-j", "MySQL JDBC"), ("mariadb-java-client", "MariaDB JDBC"),
        ("sqlite-jdbc", "SQLite JDBC"), ("kafka-clients", "Apache Kafka"),
        ("aws-java-sdk-s3", "AWS SDK for Java"), ("s3", "AWS SDK for Java"),
        ("okhttp", "OkHttp"), ("gson", "Gson"), ("kotlin-stdlib", "Kotlin Standard Library"),
        ("kotlinx-coroutines-core", "Kotlin Coroutines"),
        ("kotlinx-serialization-json", "Kotlin Serialization"),
        ("ktor-client-core", "Ktor Client"), ("ktor-server-core", "Ktor Server")
    ];
    KNOWN.iter().find_map(|(name, label)| (*name == artifact_id).then_some(*label))
}

fn inspect_gradle_build_files(project: &Path, files: &[(String, u64)]) -> Option<String> {
    let paths: Vec<&(String, u64)> = files.iter().filter(|(relative_path, _)| {
        Path::new(relative_path).file_name().and_then(|name| name.to_str())
            .map(|name| name.eq_ignore_ascii_case("build.gradle") || name.eq_ignore_ascii_case("build.gradle.kts"))
            .unwrap_or(false)
    }).collect();
    if paths.is_empty() { return None; }
    let mut output = String::from("Gradle build script checks (read-only, direct literal dependency subset):\n");
    for (relative_path, listed_size) in paths.iter().take(MAX_GRADLE_BUILD_FILES) {
        if *listed_size > MAX_VSCODE_FILE_READ_BYTES {
            output.push_str(&format!("{relative_path}: skipped (over the 16 KiB file limit).\n"));
            continue;
        }
        let resolved = match resolve_vscode_file_path(project, relative_path) {
            Ok(path) => path,
            Err(_) => { output.push_str(&format!("{relative_path}: skipped (path failed safe resolution).\n")); continue; }
        };
        let bytes = match read_vscode_file_bounded(&resolved, MAX_VSCODE_FILE_READ_BYTES, "Gradle build script") {
            Ok(bytes) => bytes,
            Err(_) => { output.push_str(&format!("{relative_path}: skipped (bounded read failed).\n")); continue; }
        };
        let content = match String::from_utf8(bytes) {
            Ok(content) if !content.chars().any(|character| {
                character == '\0' || (character.is_control() && character != '\n' && character != '\r' && character != '\t')
            }) => content,
            _ => { output.push_str(&format!("{relative_path}: skipped (not safe UTF-8 text).\n")); continue; }
        };
        if contains_vscode_secret_marker(&content) {
            output.push_str(&format!("{relative_path}: skipped (sensitive token pattern detected).\n"));
            continue;
        }
        let (count, artifact_ids) = match parse_gradle_dependency_declarations(&content) {
            Ok(parsed) => parsed,
            Err(_) => {
                output.push_str(&format!("{relative_path}: unsupported or malformed Gradle DSL subset; contents withheld.\n"));
                continue;
            }
        };
        let labels: std::collections::BTreeSet<&str> =
            artifact_ids.iter().filter_map(|artifact_id| gradle_dependency_label(artifact_id)).collect();
        let summary = if labels.is_empty() { "none recognized".to_string() }
            else { labels.into_iter().collect::<Vec<_>>().join(", ") };
        output.push_str(&format!(
            "{relative_path}: {count} simple versioned dependency declaration(s) • Gradle libraries: {summary}. Artifact coordinates and versions were not returned.\n"
        ));
    }
    if paths.len() > MAX_GRADLE_BUILD_FILES {
        output.push_str(&format!(
            "{} additional Gradle build script(s) omitted by the {}-file cap.\n",
            paths.len() - MAX_GRADLE_BUILD_FILES, MAX_GRADLE_BUILD_FILES
        ));
    }
    Some(output)
}


/// Verifies supported IDE workspaces, game-engine projects and creative documents.
/// Project scans use bounded metadata only; creative documents expose only a fixed header signature.
pub fn inspect_project_workspace(raw_payload: &str) -> Result<String, String> {
    let (adapter_id, requested_path) = parse_project_inspection_request(raw_payload)?;
    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path(&adapter_id, &requested_path, &roots)?;
    let adapter = find_by_id(&adapter_id)
        .ok_or_else(|| "Selected IDE adapter is unavailable.".to_string())?;
    if !is_installed(adapter, current_platform()) {
        return Err(format!("{} was not detected as installed on this host.", adapter.display_name));
    }

    let project_metadata = fs::symlink_metadata(&project)
        .map_err(|_| "Selected project metadata could not be inspected.".to_string())?;
    let (files, mut truncated) = if project_metadata.is_dir() {
        collect_vscode_workspace_metadata(&project)?
    } else if project_metadata.is_file() && !project_metadata.file_type().is_symlink() {
        let file_name = project.file_name().map(|name| name.to_string_lossy().into_owned())
            .unwrap_or_else(|| "document".to_string());
        (vec![(file_name, project_metadata.len())], false)
    } else {
        return Err("Selected project must be a regular approved directory or supported document file.".to_string());
    };
    let workspace_name = project.file_name()
        .map(|name| name.to_string_lossy().into_owned())
        .unwrap_or_else(|| "workspace".to_string());
    let is_jetbrains = matches!(adapter_id.as_str(), "android-studio" | "intellij-idea" | "pycharm" | "webstorm" | "rider");
    let idea_path = project.join(".idea");
    let idea_metadata = fs::symlink_metadata(&idea_path).ok();
    let has_idea_directory = idea_metadata
        .as_ref()
        .map(|metadata| metadata.is_dir() && !metadata.file_type().is_symlink())
        .unwrap_or(false);
    let iml_count = files.iter().filter(|(path, _)| {
        Path::new(path).extension().and_then(|value| value.to_str())
            .map(|extension| extension.eq_ignore_ascii_case("iml"))
            .unwrap_or(false)
    }).count();
    let is_ide_workspace = project_metadata.is_dir() && matches!(
        adapter_id.as_str(), "vscode" | "android-studio" | "intellij-idea" | "pycharm" | "webstorm" | "rider"
    );
    let node_manifest_summary = if is_ide_workspace {
        inspect_node_package_manifests(&project, &files)
    } else {
        None
    };
    let python_requirements_summary = if is_ide_workspace {
        inspect_python_requirements_files(&project, &files)
    } else {
        None
    };
    let pyproject_summary = if is_ide_workspace {
        inspect_pyproject_files(&project, &files)
    } else {
        None
    };
    let go_mod_summary = if is_ide_workspace {
        inspect_go_mod_files(&project, &files)
    } else {
        None
    };
    let cargo_manifest_summary = if is_ide_workspace {
        inspect_cargo_manifests(&project, &files)
    } else {
        None
    };
    let maven_pom_summary = if is_ide_workspace {
        inspect_maven_pom_files(&project, &files)
    } else {
        None
    };

    // Marker filenames and source extensions are metadata only.
    let mut markers = std::collections::BTreeSet::new();
    let mut source_kinds = std::collections::BTreeSet::new();
    for (relative_path, _) in &files {
        let lower = relative_path.to_ascii_lowercase();
        let file_name = lower.rsplit('/').next().unwrap_or(&lower);
        let marker = match file_name {
            "cargo.toml" => Some("Rust / Cargo"),
            "package.json" => Some("JavaScript / Node.js"),
            "pyproject.toml" | "requirements.txt" => Some("Python"),
            "go.mod" => Some("Go"),
            "pom.xml" | "build.gradle" | "build.gradle.kts" | "settings.gradle" | "settings.gradle.kts" => Some("JVM / Gradle or Maven"),
            "gemfile" => Some("Ruby"),
            "composer.json" => Some("PHP / Composer"),
            "pubspec.yaml" => Some("Dart / Flutter"),
            _ => None,
        };
        if let Some(value) = marker { markers.insert(value); }
        let extension = file_name.rsplit('.').next().unwrap_or("");
        let kind = match extension {
            "rs" => Some("Rust"),
            "kt" | "kts" | "java" => Some("Kotlin / Java"),
            "js" | "jsx" | "ts" | "tsx" | "mjs" | "cjs" => Some("JavaScript / TypeScript"),
            "py" => Some("Python"),
            "go" => Some("Go"),
            "cs" => Some("C#"),
            "cpp" | "cc" | "c" | "h" | "hpp" => Some("C / C++"),
            "swift" => Some("Swift"),
            "dart" => Some("Dart"),
            "gd" => Some("Godot GDScript"),
            "gdshader" => Some("Godot Shader"),
            "tscn" => Some("Godot Scene"),
            "tres" => Some("Godot Resource"),
            "shader" | "compute" | "hlsl" | "cginc" => Some("Unity/Graphics Shader"),
            "asmdef" => Some("Unity Assembly Definition"),
            _ => None,
        };
        if let Some(value) = kind { source_kinds.insert(value); }
    }
    if has_idea_directory { markers.insert("JetBrains .idea metadata directory"); }
    if iml_count > 0 { markers.insert("JetBrains module file(s)"); }

    match adapter_id.as_str() {
        "blender" | "krita" | "gimp" | "inkscape" | "audacity" => {
            markers.insert(document_signature_summary(&adapter_id, &project));
        }
        "unity" => {
            if is_safe_project_directory(&project.join("Assets")) { markers.insert("Unity Assets directory"); }
            if is_safe_project_directory(&project.join("ProjectSettings")) { markers.insert("Unity ProjectSettings directory"); }
            if is_safe_project_file(&project.join("ProjectSettings").join("ProjectVersion.txt")) {
                markers.insert("Unity ProjectVersion.txt manifest");
            }
            if is_safe_project_directory(&project.join("Packages"))
                && is_safe_project_file(&project.join("Packages").join("manifest.json"))
            {
                markers.insert("Unity Packages manifest");
            }
        }
        "godot" => {
            if is_safe_project_file(&project.join("project.godot")) {
                markers.insert("Godot project.godot manifest");
            }
        }
        _ => {}
    }

    let creative_file = matches!(adapter_id.as_str(), "blender" | "krita" | "gimp" | "inkscape" | "audacity");
    let inspection_mode = if creative_file {
        "bounded 4 KiB file-header check"
    } else if node_manifest_summary.is_some() || python_requirements_summary.is_some() || pyproject_summary.is_some() || go_mod_summary.is_some() || cargo_manifest_summary.is_some() || maven_pom_summary.is_some() {
        "bounded ecosystem manifest checks plus metadata"
    } else {
        "metadata only; file contents not read"
    };
    let mut output = format!(
        "{} project/document verification v{}\nTarget: {}\nAdapter: {}\n{} metadata entry(s) • {}\n",
        adapter.display_name,
        ADAPTER_VERSION,
        workspace_name,
        adapter_id,
        files.len(),
        inspection_mode
    );
    output.push_str("Detected project markers: ");
    output.push_str(if markers.is_empty() { "none recognized" } else { &markers.into_iter().collect::<Vec<_>>().join(", ") });
    output.push_str("\nDetected source kinds: ");
    output.push_str(if source_kinds.is_empty() { "none recognized" } else { &source_kinds.into_iter().collect::<Vec<_>>().join(", ") });
    if is_jetbrains {
        output.push_str(&format!("\nJetBrains metadata: .idea directory {}; {} .iml module file(s) detected.",
            if has_idea_directory { "present" } else { "not found" }, iml_count));
    }
    if let Some(summary) = &node_manifest_summary {
        output.push_str("\n");
        output.push_str(summary);
    }
    if let Some(summary) = &python_requirements_summary {
        output.push_str("\n");
        output.push_str(summary);
    }
    if let Some(summary) = &pyproject_summary {
        output.push_str("\n");
        output.push_str(summary);
    }
    if let Some(summary) = &go_mod_summary {
        output.push_str("\n");
        output.push_str(summary);
    }
    if let Some(summary) = &cargo_manifest_summary {
        output.push_str("\n");
        output.push_str(summary);
    }
    if let Some(summary) = &maven_pom_summary {
        output.push_str("\n");
        output.push_str(summary);
    }
    output.push_str(if creative_file {
        "\nChecks: owner-approved document path; only a bounded file header signature was read; no document content was parsed, edited, uploaded or executed.\n"
    } else if node_manifest_summary.is_some() || python_requirements_summary.is_some() || pyproject_summary.is_some() || go_mod_summary.is_some() || cargo_manifest_summary.is_some() || maven_pom_summary.is_some() {
        "\nChecks: owner-approved project path; metadata scan plus at most three package.json, three requirements*.txt, three pyproject.toml, three go.mod, three Cargo.toml and three pom.xml reads, each capped at 16 KiB. Only bounded JSON/TOML/Go/Cargo/Maven dependency declarations, package identifiers, declaration counts and fixed framework labels were inspected; values, script bodies, versions, module paths, artifact IDs and URLs were not returned. No package installation, build or project command was run.\n"
    } else {
        "\nChecks: owner-approved project path; bounded metadata scan; symlinks and generated/dependency paths skipped; no source contents read and no build or project commands executed.\n"
    });
    if adapter_id == "godot" {
        output.push_str(&inspect_godot_scene_summary(&project));
        output.push('\n');
    }
    for (relative_path, size_bytes) in files {
        let line = format!("{} • {} bytes\n", relative_path, size_bytes);
        if output.len().saturating_add(line.len()).saturating_add(64) > MAX_VSCODE_INSPECTION_OUTPUT_BYTES {
            truncated = true;
            break;
        }
        output.push_str(&line);
    }
    if truncated { output.push_str("… results bounded; some entries were omitted"); }
    Ok(output)
}

/// Kept as a source-compatible wrapper for existing callers.
pub fn inspect_vscode_workspace(raw_payload: &str) -> Result<String, String> {
    let (adapter_id, _) = parse_project_inspection_request(raw_payload)?;
    if adapter_id != "vscode" {
        return Err("This compatibility endpoint accepts VS Code only.".to_string());
    }
    inspect_project_workspace(raw_payload)
}


const VSCODE_SECRET_PREFIXES: [(&str, usize); 10] = [
    ("sk-", 20),
    ("AIza", 28),
    ("ghp_", 24),
    ("gho_", 24),
    ("ghu_", 24),
    ("ghs_", 24),
    ("github_pat_", 24),
    ("xoxb-", 20),
    ("xoxp-", 20),
    ("glpat-", 20),
];


fn contains_vscode_secret_marker(content: &str) -> bool {
    VSCODE_SECRET_PREFIXES.iter().any(|(prefix, minimum_suffix)| {
        content.match_indices(prefix).any(|(index, _)| {
            content[index + prefix.len()..]
                .chars()
                .take_while(|character| character.is_ascii_alphanumeric() || *character == '_' || *character == '-')
                .count() >= *minimum_suffix
        })
    })
}

const MAX_VSCODE_FILE_READ_BYTES: u64 = 16 * 1024;
const MAX_VSCODE_FILE_READ_REQUEST_BYTES: usize = 4_096;
const MAX_VSCODE_FILE_READ_PATH_CHARS: usize = 180;

/// Resolves exactly one allowlisted relative text file. Each path component is checked
/// for symlinks and canonical containment; parent folders use the inspection denylist.
fn resolve_vscode_file_path(project: &Path, relative_path: &str) -> Result<PathBuf, String> {
    let clean = relative_path.trim();
    if clean.is_empty()
        || clean.chars().count() > MAX_VSCODE_FILE_READ_PATH_CHARS
        || clean.starts_with('/')
        || clean.ends_with('/')
        || clean.contains('\\')
        || clean.chars().any(|character| character.is_control() || character == ':')
    {
        return Err("Enter one safe relative file path inside the selected VS Code workspace.".to_string());
    }

    let components: Vec<&str> = clean.split('/').collect();
    if components.is_empty() || components.iter().any(|part| {
        part.is_empty()
            || *part == "."
            || *part == ".."
            || part.starts_with('.')
            || part.chars().any(|character| character.is_control())
    }) {
        return Err("Hidden, empty, dot or traversal path components are not allowed.".to_string());
    }
    if components.iter().take(components.len().saturating_sub(1))
        .any(|part| skip_vscode_inspection_directory(part))
    {
        return Err("Generated, dependency, hidden or cache directories cannot be read.".to_string());
    }
    let file_name = components.last().copied().unwrap_or("");
    if !include_vscode_inspection_file(file_name) {
        return Err("This filename or file type is not eligible for read-only inspection.".to_string());
    }

    let canonical_project = fs::canonicalize(project)
        .map_err(|_| "The selected workspace could not be resolved.".to_string())?;
    let mut current = canonical_project.clone();
    for component in components {
        let candidate = current.join(component);
        let link_metadata = fs::symlink_metadata(&candidate)
            .map_err(|_| "The selected file does not exist inside the approved workspace.".to_string())?;
        if link_metadata.file_type().is_symlink() {
            return Err("Symlink paths are not eligible for file-content inspection.".to_string());
        }
        current = fs::canonicalize(&candidate)
            .map_err(|_| "The selected file path could not be resolved safely.".to_string())?;
        if !current.starts_with(&canonical_project) {
            return Err("The selected file resolves outside the approved workspace.".to_string());
        }
    }

    let metadata = fs::metadata(&current)
        .map_err(|_| "The selected file could not be inspected.".to_string())?;
    if !metadata.is_file() {
        return Err("Only one regular text file can be read.".to_string());
    }
    if metadata.len() > MAX_VSCODE_FILE_READ_BYTES {
        return Err("The selected file exceeds the 16 KiB read limit.".to_string());
    }
    Ok(current)
}

fn read_vscode_file_from_workspace(project: &Path, relative_path: &str) -> Result<String, String> {
    let resolved = resolve_vscode_file_path(project, relative_path)?;
    let mut bounded_reader = File::open(&resolved)
        .map_err(|_| "The selected file could not be opened for read-only inspection.".to_string())?
        .take(MAX_VSCODE_FILE_READ_BYTES + 1);
    let mut bytes = Vec::with_capacity(MAX_VSCODE_FILE_READ_BYTES as usize);
    bounded_reader.read_to_end(&mut bytes)
        .map_err(|_| "The selected file could not be read.".to_string())?;
    if bytes.len() as u64 > MAX_VSCODE_FILE_READ_BYTES {
        return Err("The selected file grew beyond the 16 KiB read limit.".to_string());
    }

    let content = String::from_utf8(bytes)
        .map_err(|_| "Only UTF-8 text files are eligible for read-only inspection.".to_string())?;
    if content.chars().any(|character| {
        character == '\0' || (character.is_control() && character != '\n' && character != '\r' && character != '\t')
    }) {
        return Err("Binary or control-character content is not eligible for text inspection.".to_string());
    }

    let firewall = inspect_outbound_payload(&content);
    if !firewall.allowed || contains_vscode_secret_marker(&content) {
        return Err("The file contains a pattern protected by Ritav's sensitive-content filter; its contents were not returned.".to_string());
    }

    Ok(format!(
        "VS Code read-only file inspection v{}\nFile: {}\n{} bytes • one selected file • no changes made\n\n{}",
        ADAPTER_VERSION,
        relative_path,
        content.as_bytes().len(),
        content
    ))
}

fn parse_vscode_file_read_request(raw_payload: &str) -> Result<(String, String), String> {
    if raw_payload.len() > MAX_VSCODE_FILE_READ_REQUEST_BYTES {
        return Err("VS Code file-read request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "VS Code file-read request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "VS Code file-read request must be a JSON object.".to_string())?;
    if object.len() != 3 || object.keys().any(|key| {
        key != "adapterId" && key != "projectPath" && key != "relativePath"
    }) {
        return Err("VS Code file-read accepts only adapterId, projectPath and relativePath.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode") {
        return Err("Read-only file inspection is currently supported only for VS Code.".to_string());
    }
    let project_path = object.get("projectPath").and_then(serde_json::Value::as_str)
        .filter(|value| !value.trim().is_empty())
        .map(str::to_string)
        .ok_or_else(|| "Approved VS Code workspace path is missing.".to_string())?;
    let relative_path = object.get("relativePath").and_then(serde_json::Value::as_str)
        .filter(|value| !value.trim().is_empty())
        .map(str::to_string)
        .ok_or_else(|| "One relative file path is required.".to_string())?;
    Ok((project_path, relative_path))
}

/// Reads one explicitly selected VS Code text file after both controller and host-owner grants.
/// The returned contents travel in the paired-host HTTP response to a request authenticated with
/// the pairing token and HMAC; the host audit stores only a digest of the request target.
pub fn read_vscode_file(raw_payload: &str) -> Result<String, String> {
    let (requested_project, relative_path) = parse_vscode_file_read_request(raw_payload)?;
    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path("vscode", &requested_project, &roots)?;
    let adapter = find_by_id("vscode")
        .ok_or_else(|| "VS Code adapter is unavailable.".to_string())?;
    if !is_installed(adapter, current_platform()) {
        return Err("Visual Studio Code was not detected as installed on this host.".to_string());
    }
    read_vscode_file_from_workspace(&project, &relative_path)
}


const MAX_VSCODE_FILE_EDIT_REQUEST_BYTES: usize = 18 * 1024;
const MAX_VSCODE_FILE_EDIT_CONTENT_BYTES: usize = 8 * 1024;

/// Builds a full before/after review. It never writes to the workspace.
fn build_vscode_file_edit_preview(project: &Path, relative_path: &str, replacement: &str) -> Result<String, String> {
    if replacement.as_bytes().len() > MAX_VSCODE_FILE_EDIT_CONTENT_BYTES {
        return Err("Replacement text is limited to 8 KiB for this preview increment.".to_string());
    }
    if replacement.chars().any(|character| {
        character == '\0' || (character.is_control() && character != '\n' && character != '\r' && character != '\t')
    }) {
        return Err("Replacement must be plain UTF-8 text without binary/control characters.".to_string());
    }
    if !inspect_outbound_payload(replacement).allowed || contains_vscode_secret_marker(replacement) {
        return Err("Replacement text contains a protected secret or payment-card pattern.".to_string());
    }

    let resolved = resolve_vscode_file_path(project, relative_path)?;
    let before_bytes = read_vscode_file_bounded(&resolved, MAX_VSCODE_FILE_READ_BYTES, "The selected source file")?;
    let before = String::from_utf8(before_bytes)
        .map_err(|_| "Only UTF-8 source files can be previewed.".to_string())?;
    if before.chars().any(|character| {
        character == '\0' || (character.is_control() && character != '\n' && character != '\r' && character != '\t')
    }) {
        return Err("The existing file contains binary/control characters and cannot be previewed.".to_string());
    }
    if !inspect_outbound_payload(&before).allowed || contains_vscode_secret_marker(&before) {
        return Err("The existing file contains protected sensitive content and cannot be previewed.".to_string());
    }

    let base_sha256 = format!("{:x}", Sha256::digest(before.as_bytes()));
    let replacement_sha256 = format!("{:x}", Sha256::digest(replacement.as_bytes()));
    if base_sha256 == replacement_sha256 {
        return Err("The proposed content is identical to the current file; there is nothing to preview.".to_string());
    }

    let preview = format!(
        "VS CODE EDIT PREVIEW — NO FILE HAS BEEN CHANGED\nPath: {}\nCurrent SHA-256: {}\nProposed SHA-256: {}\n\n========== CURRENT FILE ==========\n{}\n\n========== PROPOSED FILE ==========\n{}",
        relative_path,
        base_sha256,
        replacement_sha256,
        before,
        replacement
    );
    let response = serde_json::json!({
        "previewVersion": "1.0.0",
        "adapterId": "vscode",
        "relativePath": relative_path,
        "baseSha256": base_sha256,
        "replacementSha256": replacement_sha256,
        "preview": preview,
        "writePerformed": false
    });
    serde_json::to_string(&response)
        .map_err(|_| "Could not encode the VS Code edit preview.".to_string())
}

const MAX_VSCODE_STRUCTURED_PATCH_BYTES: usize = 8 * 1024;
const MAX_VSCODE_PATCH_OPERATIONS: usize = 64;

/// Applies bounded, line-addressed patch operations only when every expected source
/// line still matches. Operations are applied from bottom to top to keep line indexes stable.
fn apply_vscode_structured_patch(source: &str, patch: &serde_json::Value) -> Result<String, String> {
    let operations = patch.as_array()
        .ok_or_else(|| "Structured patch must be an array of line operations.".to_string())?;
    if operations.is_empty() || operations.len() > MAX_VSCODE_PATCH_OPERATIONS {
        return Err("Structured patch must contain between 1 and 64 operations.".to_string());
    }
    if serde_json::to_vec(patch).map(|bytes| bytes.len()).unwrap_or(usize::MAX) > MAX_VSCODE_STRUCTURED_PATCH_BYTES {
        return Err("Structured patch exceeds the 8 KiB limit.".to_string());
    }

    let mut parsed = Vec::with_capacity(operations.len());
    let mut previous_end = 0usize;
    for operation in operations {
        let object = operation.as_object()
            .ok_or_else(|| "Each patch operation must be an object.".to_string())?;
        if object.len() != 3 || object.keys().any(|key| {
            key != "startLine" && key != "expectedLines" && key != "replacementLines"
        }) {
            return Err("Patch operations accept only startLine, expectedLines and replacementLines.".to_string());
        }
        let start = object.get("startLine").and_then(serde_json::Value::as_u64)
            .filter(|value| *value > 0)
            .ok_or_else(|| "Patch startLine must be a positive 1-based line number.".to_string())? as usize;
        let expected = object.get("expectedLines").and_then(serde_json::Value::as_array)
            .ok_or_else(|| "Patch expectedLines must be an array.".to_string())?
            .iter().map(|line| line.as_str().map(str::to_string)
                .ok_or_else(|| "Patch lines must be UTF-8 strings.".to_string()))
            .collect::<Result<Vec<_>, _>>()?;
        let replacement = object.get("replacementLines").and_then(serde_json::Value::as_array)
            .ok_or_else(|| "Patch replacementLines must be an array.".to_string())?
            .iter().map(|line| line.as_str().map(str::to_string)
                .ok_or_else(|| "Patch lines must be UTF-8 strings.".to_string()))
            .collect::<Result<Vec<_>, _>>()?;
        if expected.is_empty() || expected.len() > 256 || replacement.len() > 256 ||
            expected.iter().chain(replacement.iter()).any(|line| line.contains('\n') || line.contains('\r') || line.contains('\0'))
        {
            return Err("Each patch operation needs 1–256 expected lines and at most 256 replacement lines without embedded line breaks.".to_string());
        }
        let end = start.checked_add(expected.len())
            .ok_or_else(|| "Patch line range overflowed.".to_string())?;
        if start < previous_end {
            return Err("Patch operations must be ordered and must not overlap.".to_string());
        }
        previous_end = end;
        parsed.push((start - 1, expected, replacement));
    }

    let had_trailing_newline = source.ends_with('\n');
    let mut lines: Vec<String> = source.split('\n').map(str::to_string).collect();
    if had_trailing_newline { lines.pop(); }
    for (start, expected, replacement) in parsed.into_iter().rev() {
        let end = start.checked_add(expected.len())
            .ok_or_else(|| "Patch line range overflowed.".to_string())?;
        if end > lines.len() || lines[start..end] != expected[..] {
            return Err(format!("Patch context mismatch at line {}. Refresh the file and create a new patch.", start + 1));
        }
        lines.splice(start..end, replacement);
    }
    let mut output = lines.join("\n");
    if had_trailing_newline { output.push('\n'); }
    if output.as_bytes().len() > MAX_VSCODE_FILE_EDIT_CONTENT_BYTES {
        return Err("Patched file exceeds the 8 KiB replacement limit.".to_string());
    }
    Ok(output)
}

fn parse_vscode_structured_patch_request(raw_payload: &str) -> Result<(String, String, serde_json::Value), String> {
    if raw_payload.len() > MAX_VSCODE_FILE_EDIT_REQUEST_BYTES {
        return Err("Structured patch request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "Structured patch request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "Structured patch request must be a JSON object.".to_string())?;
    let expected = ["adapterId", "projectPath", "relativePath", "patch"];
    if object.len() != expected.len() || object.keys().any(|key| !expected.contains(&key.as_str())) {
        return Err("Structured patch accepts only adapterId, projectPath, relativePath and patch.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode") {
        return Err("Structured patch is currently supported only for VS Code.".to_string());
    }
    let project = object.get("projectPath").and_then(serde_json::Value::as_str)
        .filter(|value| !value.trim().is_empty()).map(str::to_string)
        .ok_or_else(|| "Approved VS Code workspace path is missing.".to_string())?;
    let relative = object.get("relativePath").and_then(serde_json::Value::as_str)
        .filter(|value| !value.trim().is_empty()).map(str::to_string)
        .ok_or_else(|| "One relative file path is required.".to_string())?;
    let patch = object.get("patch").cloned()
        .ok_or_else(|| "Structured patch operations are missing.".to_string())?;
    Ok((project, relative, patch))
}

/// Creates the same hash-bound, review-only preview as full-file editing, but derives
/// the proposed text from exact expected-line operations. No write occurs here.
pub fn preview_vscode_structured_file_patch(raw_payload: &str) -> Result<String, String> {
    let (requested_project, relative_path, patch) = parse_vscode_structured_patch_request(raw_payload)?;
    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path("vscode", &requested_project, &roots)?;
    let adapter = find_by_id("vscode")
        .ok_or_else(|| "VS Code adapter is unavailable.".to_string())?;
    if !is_installed(adapter, current_platform()) {
        return Err("Visual Studio Code was not detected as installed on this host.".to_string());
    }
    let resolved = resolve_vscode_file_path(&project, &relative_path)?;
    let before_bytes = read_vscode_file_bounded(&resolved, MAX_VSCODE_FILE_READ_BYTES, "The selected source file")?;
    let before = String::from_utf8(before_bytes)
        .map_err(|_| "Only UTF-8 source files can be patched.".to_string())?;
    validate_vscode_text_safety(&before, "Current file")?;
    let replacement = apply_vscode_structured_patch(&before, &patch)?;
    let preview = build_vscode_file_edit_preview(&project, &relative_path, &replacement)?;
    let mut response: serde_json::Value = serde_json::from_str(&preview)
        .map_err(|_| "Could not prepare the structured patch preview.".to_string())?;
    response["patchVersion"] = serde_json::Value::String("1.0.0".to_string());
    response["editMode"] = serde_json::Value::String("structured-line-patch".to_string());
    response["replacementContent"] = serde_json::Value::String(replacement);
    response["operationId"] = serde_json::Value::String(new_vscode_backup_id()?);
    serde_json::to_string(&response)
        .map_err(|_| "Could not encode the structured patch preview.".to_string())
}

fn parse_vscode_file_edit_request(raw_payload: &str) -> Result<(String, String, String), String> {
    if raw_payload.len() > MAX_VSCODE_FILE_EDIT_REQUEST_BYTES {
        return Err("VS Code edit preview request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "VS Code edit preview request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "VS Code edit preview request must be a JSON object.".to_string())?;
    if object.len() != 4 || object.keys().any(|key| {
        key != "adapterId" && key != "projectPath" &&
            key != "relativePath" && key != "replacementContent"
    }) {
        return Err("Edit preview accepts only adapterId, projectPath, relativePath and replacementContent.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode") {
        return Err("File edit preview is currently supported only for VS Code.".to_string());
    }
    let requested_project = object.get("projectPath").and_then(serde_json::Value::as_str)
        .filter(|value| !value.trim().is_empty())
        .map(str::to_string)
        .ok_or_else(|| "Approved VS Code workspace path is missing.".to_string())?;
    let relative_path = object.get("relativePath").and_then(serde_json::Value::as_str)
        .filter(|value| !value.trim().is_empty())
        .map(str::to_string)
        .ok_or_else(|| "One relative file path is required.".to_string())?;
    let replacement = object.get("replacementContent").and_then(serde_json::Value::as_str)
        .ok_or_else(|| "Replacement text is missing.".to_string())?
        .to_string();
    Ok((requested_project, relative_path, replacement))
}

const MAX_INKSCAPE_SVG_BYTES: u64 = 8 * 1024;
const MAX_CREATIVE_EDIT_REQUEST_BYTES: usize = 20 * 1024;

fn contains_svg_event_handler(lower: &str) -> bool {
    let bytes = lower.as_bytes();
    let mut index = 0usize;
    while index < bytes.len() {
        if bytes[index].is_ascii_whitespace() {
            let mut cursor = index + 1;
            if bytes.get(cursor) == Some(&b'o') && bytes.get(cursor + 1) == Some(&b'n') {
                cursor += 2;
                let name_start = cursor;
                while bytes.get(cursor).map(|byte| byte.is_ascii_alphanumeric() || *byte == b'-' || *byte == b'_').unwrap_or(false) {
                    cursor += 1;
                }
                if cursor > name_start {
                    while bytes.get(cursor).map(|byte| byte.is_ascii_whitespace()).unwrap_or(false) { cursor += 1; }
                    if bytes.get(cursor) == Some(&b'=') { return true; }
                }
            }
        }
        index += 1;
    }
    false
}

fn validate_inkscape_svg(content: &str, label: &str) -> Result<(), String> {
    if content.as_bytes().len() > MAX_INKSCAPE_SVG_BYTES as usize {
        return Err(format!("{label} exceeds the 8 KiB Inkscape SVG preview limit."));
    }
    if content.contains('\0') || content.chars().any(|character| character.is_control() && character != '\n' && character != '\r' && character != '\t') {
        return Err(format!("{label} contains binary or unsupported control characters."));
    }
    let lower = content.to_ascii_lowercase();
    if !lower.contains("<svg") || !lower.contains("</svg>") {
        return Err(format!("{label} must contain an SVG root and closing tag."));
    }
    let compact: String = lower.chars().filter(|character| !character.is_whitespace()).collect();
    if ["<!doctype", "<!entity", "<script", "<foreignobject", "javascript:", "data:text/html", "file://", "xlink:href=\"http", "href=\"http", "href='http", "xlink:href='http", "href=\"https", "href='https", "url(http", "url(//", "url(file", "url(data:"]
        .iter().any(|marker| compact.contains(marker)) || contains_svg_event_handler(&lower)
    {
        return Err(format!("{label} contains active script, event-handler, entity or external-reference content; it is not accepted by the safe SVG editor."));
    }
    if !inspect_outbound_payload(content).allowed || contains_vscode_secret_marker(content) {
        return Err(format!("{label} contains a protected sensitive-content pattern."));
    }
    Ok(())
}

/// Produces a review-only Inkscape SVG replacement preview. The file is never modified.
pub fn preview_inkscape_svg_edit(raw_payload: &str) -> Result<String, String> {
    if raw_payload.len() > MAX_CREATIVE_EDIT_REQUEST_BYTES {
        return Err("Creative document edit request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "Creative document edit request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "Creative document edit request must be a JSON object.".to_string())?;
    let expected = ["adapterId", "path", "replacementContent"];
    if object.len() != expected.len() || object.keys().any(|key| !expected.contains(&key.as_str())) {
        return Err("Creative document edit accepts only adapterId, path and replacementContent.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("inkscape") {
        return Err("This creative document editor currently supports Inkscape SVG only.".to_string());
    }
    let requested_path = object.get("path").and_then(serde_json::Value::as_str)
        .filter(|value| !value.trim().is_empty())
        .ok_or_else(|| "One approved absolute SVG file path is required.".to_string())?;
    let replacement = object.get("replacementContent").and_then(serde_json::Value::as_str)
        .ok_or_else(|| "Proposed SVG content is missing.".to_string())?;
    validate_inkscape_svg(replacement, "Proposed SVG")?;

    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let requested = Path::new(requested_path.trim());
    let requested_metadata = fs::symlink_metadata(requested)
        .map_err(|_| "Selected SVG file cannot be inspected.".to_string())?;
    if requested_metadata.file_type().is_symlink() || !requested_metadata.is_file() {
        return Err("Selected SVG must be a regular file, not a symlink or directory.".to_string());
    }
    if requested.extension().and_then(|value| value.to_str()).map(|value| value.eq_ignore_ascii_case("svg")) != Some(true) {
        return Err("The editable Inkscape target must be an uncompressed .svg file; .svgz is verification-only.".to_string());
    }
    let project = validate_project_path("inkscape", requested_path, &roots)?;
    let adapter = find_by_id("inkscape")
        .ok_or_else(|| "Inkscape adapter is unavailable.".to_string())?;
    if !is_installed(adapter, current_platform()) {
        return Err("Inkscape was not detected as installed on this host.".to_string());
    }
    let before_bytes = read_vscode_file_bounded(&project, MAX_INKSCAPE_SVG_BYTES, "Selected SVG document")?;
    let before = String::from_utf8(before_bytes.clone())
        .map_err(|_| "Only UTF-8 SVG documents can be edited.".to_string())?;
    validate_inkscape_svg(&before, "Current SVG")?;
    let base_sha256 = format!("{:x}", Sha256::digest(&before_bytes));
    let replacement_sha256 = format!("{:x}", Sha256::digest(replacement.as_bytes()));
    if base_sha256 == replacement_sha256 {
        return Err("Proposed SVG is identical to the current document; there is nothing to preview.".to_string());
    }
    let file_name = project.file_name().and_then(|value| value.to_str()).unwrap_or("document.svg");
    let preview = format!(
        "INKSCAPE SVG EDIT PREVIEW — NO FILE HAS BEEN CHANGED\nFile: {}\nCurrent SHA-256: {}\nProposed SHA-256: {}\n\n========== CURRENT SVG ==========\n{}\n\n========== PROPOSED SVG ==========\n{}",
        file_name, base_sha256, replacement_sha256, before, replacement
    );
    let response = serde_json::json!({
        "previewVersion": "1.0.0",
        "adapterId": "inkscape",
        "fileName": file_name,
        "path": project.to_string_lossy(),
        "baseSha256": base_sha256,
        "replacementSha256": replacement_sha256,
        "operationId": new_vscode_backup_id()?,
        "preview": preview,
        "writePerformed": false
    });
    serde_json::to_string(&response)
        .map_err(|_| "Could not encode the Inkscape SVG edit preview.".to_string())
}


const MAX_INKSCAPE_WRITE_REQUEST_BYTES: usize = 20 * 1024;
const MAX_INKSCAPE_BACKUP_SCAN_ENTRIES: usize = 128;
const MAX_INKSCAPE_BACKUP_RECORDS: usize = 20;
const MAX_INKSCAPE_BACKUP_STORE_BYTES: u64 = 512 * 1024;
const MAX_INKSCAPE_BACKUP_AGE_MS: u64 = 30 * 24 * 60 * 60 * 1_000;

fn resolve_inkscape_svg_target(requested_path: &str) -> Result<(PathBuf, Vec<PathBuf>), String> {
    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let requested = Path::new(requested_path.trim());
    let metadata = fs::symlink_metadata(requested)
        .map_err(|_| "Selected SVG document cannot be inspected.".to_string())?;
    if metadata.file_type().is_symlink() || !metadata.is_file() {
        return Err("Selected SVG must be a regular file, not a symlink or directory.".to_string());
    }
    let canonical = validate_project_path("inkscape", requested_path, &roots)?;
    if canonical.extension().and_then(|value| value.to_str())
        .map(|value| value.eq_ignore_ascii_case("svg")) != Some(true)
    {
        return Err("Only uncompressed .svg files can be edited; .svgz is verification-only.".to_string());
    }
    let adapter = find_by_id("inkscape").ok_or_else(|| "Inkscape adapter is unavailable.".to_string())?;
    if !is_installed(adapter, current_platform()) {
        return Err("Inkscape was not detected as installed on this host.".to_string());
    }
    Ok((canonical, roots))
}

fn read_inkscape_svg_target(path: &Path, label: &str) -> Result<Vec<u8>, String> {
    let metadata = fs::symlink_metadata(path)
        .map_err(|_| format!("{label} cannot be inspected."))?;
    if metadata.file_type().is_symlink() || !metadata.is_file() {
        return Err(format!("{label} must remain a regular non-symlink file."));
    }
    let bytes = read_vscode_file_bounded(path, MAX_INKSCAPE_SVG_BYTES, label)?;
    let content = String::from_utf8(bytes.clone())
        .map_err(|_| format!("{label} must be UTF-8 SVG text."))?;
    validate_inkscape_svg(&content, label)?;
    Ok(bytes)
}

/// Inkscape recovery records are kept in their own namespace and never masquerade as VS Code edits.
fn inkscape_svg_backup_directory(project: &Path, roots: &[PathBuf]) -> Result<PathBuf, String> {
    let shared = vscode_file_backup_directory(project)?;
    let path = shared.join("inkscape-svg");
    match fs::symlink_metadata(&path) {
        Ok(metadata) if metadata.file_type().is_symlink() || !metadata.is_dir() => {
            return Err("Inkscape backup storage must be a real owner-private directory.".to_string());
        }
        Ok(_) => {}
        Err(error) if error.kind() == std::io::ErrorKind::NotFound => {
            fs::create_dir(&path)
                .map_err(|_| "Could not create the Inkscape backup namespace.".to_string())?;
        }
        Err(_) => return Err("Could not inspect the Inkscape backup namespace.".to_string()),
    }
    #[cfg(unix)]
    {
        use std::os::unix::fs::PermissionsExt;
        fs::set_permissions(&path, fs::Permissions::from_mode(0o700))
            .map_err(|_| "Could not restrict Inkscape backup storage to owner-only access.".to_string())?;
        let mode = fs::metadata(&path)
            .map_err(|_| "Could not verify Inkscape backup permissions.".to_string())?
            .permissions().mode();
        if mode & 0o077 != 0 {
            return Err("Inkscape backup storage is accessible to other users; refusing edits.".to_string());
        }
    }
    let canonical = fs::canonicalize(&path)
        .map_err(|_| "Could not resolve the Inkscape backup namespace.".to_string())?;
    for root in roots {
        let approved = fs::canonicalize(root)
            .map_err(|_| "An approved project root could not be resolved.".to_string())?;
        if canonical.starts_with(&approved) || approved.starts_with(&canonical) {
            return Err("Inkscape backups must remain outside every owner-approved project root.".to_string());
        }
    }
    Ok(canonical)
}

fn ensure_inkscape_backup_capacity(directory: &Path, new_backup_bytes: u64) -> Result<(), String> {
    let now_ms = current_unix_time_ms()?;
    let mut records: std::collections::BTreeMap<String, (Option<PathBuf>, Option<PathBuf>)> =
        std::collections::BTreeMap::new();
    let mut scanned = 0usize;
    for entry in fs::read_dir(directory)
        .map_err(|_| "Could not inspect the protected Inkscape backup store.".to_string())?
    {
        scanned += 1;
        if scanned > MAX_INKSCAPE_BACKUP_SCAN_ENTRIES {
            return Err("Inkscape backup storage exceeds its bounded entry limit.".to_string());
        }
        let entry = entry.map_err(|_| "Could not inspect an Inkscape backup entry.".to_string())?;
        let path = entry.path();
        let name = entry.file_name();
        let name = name.to_str().ok_or_else(|| "Inkscape backup filename is invalid.".to_string())?;
        let (id, extension) = name.rsplit_once('.')
            .ok_or_else(|| "Unexpected entry in the Inkscape backup namespace.".to_string())?;
        if !is_vscode_sha256(id) || !matches!(extension, "bak" | "json") {
            return Err("Unexpected entry in the Inkscape backup namespace; no new edit was started.".to_string());
        }
        let metadata = fs::symlink_metadata(&path)
            .map_err(|_| "Could not inspect an Inkscape backup entry.".to_string())?;
        if metadata.file_type().is_symlink() || !metadata.is_file() {
            return Err("Inkscape backup entries must be regular non-symlink files.".to_string());
        }
        if (extension == "bak" && metadata.len() > MAX_INKSCAPE_SVG_BYTES)
            || (extension == "json" && metadata.len() > BACKUP_MANIFEST_MAX_BYTES)
        {
            return Err("An Inkscape backup entry exceeds its size limit.".to_string());
        }
        let pair = records.entry(id.to_string()).or_insert((None, None));
        let slot = if extension == "bak" { &mut pair.0 } else { &mut pair.1 };
        if slot.is_some() {
            return Err("Duplicate Inkscape backup entry detected.".to_string());
        }
        *slot = Some(path);
    }

    let mut active_records = 0usize;
    let mut active_bytes = 0u64;
    for (id, (backup_path, manifest_path)) in records {
        let (Some(backup_path), Some(manifest_path)) = (backup_path, manifest_path) else {
            return Err("An incomplete Inkscape backup record needs manual inspection; no new edit was started.".to_string());
        };
        let manifest_bytes = read_vscode_file_bounded(
            &manifest_path, BACKUP_MANIFEST_MAX_BYTES, "Inkscape backup manifest"
        )?;
        let manifest: serde_json::Value = serde_json::from_slice(&manifest_bytes)
            .map_err(|_| "An Inkscape backup manifest is invalid.".to_string())?;
        let object = manifest.as_object()
            .ok_or_else(|| "An Inkscape backup manifest is invalid.".to_string())?;
        let base_sha = manifest.get("baseSha256").and_then(serde_json::Value::as_str)
            .filter(|value| is_vscode_sha256(value))
            .ok_or_else(|| "An Inkscape backup manifest has an invalid original hash.".to_string())?;
        if object.len() != 7
            || manifest.get("backupVersion").and_then(serde_json::Value::as_str) != Some("1.0.0")
            || manifest.get("adapterId").and_then(serde_json::Value::as_str) != Some("inkscape")
            || manifest.get("backupId").and_then(serde_json::Value::as_str) != Some(id.as_str())
            || manifest.get("filePath").and_then(serde_json::Value::as_str).map(str::is_empty) != Some(false)
            || !manifest.get("replacementSha256").and_then(serde_json::Value::as_str)
                .map(is_vscode_sha256).unwrap_or(false)
        {
            return Err("An Inkscape backup manifest failed its schema check.".to_string());
        }
        let created_at = manifest.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
            .ok_or_else(|| "An Inkscape backup manifest has no valid timestamp.".to_string())?;
        if now_ms.saturating_sub(created_at) > MAX_INKSCAPE_BACKUP_AGE_MS {
            fs::remove_file(&manifest_path)
                .map_err(|_| "Could not remove an expired Inkscape backup manifest.".to_string())?;
            fs::remove_file(&backup_path)
                .map_err(|_| "Could not remove an expired Inkscape backup file.".to_string())?;
            continue;
        }
        let backup = read_vscode_file_bounded(&backup_path, MAX_INKSCAPE_SVG_BYTES, "Inkscape backup file")?;
        if format!("{:x}", Sha256::digest(&backup)) != base_sha {
            return Err("An Inkscape backup failed its SHA-256 integrity check.".to_string());
        }
        active_records += 1;
        active_bytes = active_bytes
            .saturating_add(fs::metadata(&backup_path).map_err(|_| "Could not inspect backup size.".to_string())?.len())
            .saturating_add(fs::metadata(&manifest_path).map_err(|_| "Could not inspect manifest size.".to_string())?.len());
    }
    let projected_bytes = active_bytes.saturating_add(new_backup_bytes).saturating_add(1_024);
    if active_records >= MAX_INKSCAPE_BACKUP_RECORDS || projected_bytes > MAX_INKSCAPE_BACKUP_STORE_BYTES {
        return Err("Protected Inkscape backup storage is full. Restore or remove older backups before applying another edit.".to_string());
    }
    Ok(())
}

fn parse_inkscape_file_apply_request(raw_payload: &str) -> Result<(String, String, String, String, String), String> {
    if raw_payload.len() > MAX_INKSCAPE_WRITE_REQUEST_BYTES {
        return Err("Inkscape apply request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "Inkscape apply request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "Inkscape apply request must be a JSON object.".to_string())?;
    let expected = ["adapterId", "path", "baseSha256", "replacementSha256", "replacementContent", "operationId"];
    if object.len() != expected.len() || object.keys().any(|key| !expected.contains(&key.as_str())) {
        return Err("Inkscape apply accepts only adapterId, path, baseSha256, replacementSha256, replacementContent and operationId.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("inkscape") {
        return Err("This apply endpoint supports Inkscape SVG only.".to_string());
    }
    let field = |key: &str| -> Result<String, String> {
        object.get(key).and_then(serde_json::Value::as_str)
            .map(str::to_string)
            .ok_or_else(|| format!("Required Inkscape apply field '{key}' is missing or invalid."))
    };
    let path = field("path")?;
    let base_sha = field("baseSha256")?;
    let replacement_sha = field("replacementSha256")?;
    let replacement = field("replacementContent")?;
    let operation_id = field("operationId")?;
    if path.trim().is_empty() || !is_vscode_sha256(&base_sha)
        || !is_vscode_sha256(&replacement_sha) || !is_vscode_sha256(&operation_id)
    {
        return Err("Inkscape path, preview hashes or operation ID are invalid.".to_string());
    }
    Ok((path, base_sha, replacement_sha, replacement, operation_id))
}

fn atomic_replace_inkscape_svg(
    target: &Path,
    replacement: &[u8],
    expected_current_sha256: &str,
    roots: &[PathBuf],
) -> Result<(), String> {
    let requested = target.to_str()
        .ok_or_else(|| "The SVG path is not valid UTF-8.".to_string())?;
    let revalidated = validate_project_path("inkscape", requested, roots)?;
    if revalidated != target {
        return Err("The approved SVG path changed during replacement preparation.".to_string());
    }
    let parent = target.parent().ok_or_else(|| "SVG file has no parent directory.".to_string())?;
    let name = target.file_name().and_then(|value| value.to_str())
        .ok_or_else(|| "SVG filename is not valid UTF-8.".to_string())?;
    let temporary = parent.join(format!(".{name}.ritav-{}.tmp", new_vscode_backup_id()?));
    write_new_vscode_file(&temporary, replacement, 0o600)?;
    let _cleanup = VscodeTemporaryFileCleanup(temporary.clone());
    let permissions = fs::metadata(target)
        .map_err(|_| "Could not inspect the SVG file permissions.".to_string())?.permissions();
    fs::set_permissions(&temporary, permissions)
        .map_err(|_| "Could not preserve the SVG file permissions.".to_string())?;
    let metadata = fs::symlink_metadata(target)
        .map_err(|_| "SVG file disappeared before replacement.".to_string())?;
    if metadata.file_type().is_symlink() || !metadata.is_file() {
        return Err("SVG file became a symlink or non-regular file; replacement was refused.".to_string());
    }
    let current = read_inkscape_svg_target(target, "Current SVG before replacement")?;
    if format!("{:x}", Sha256::digest(&current)) != expected_current_sha256 {
        return Err("SVG changed after preview. Create a fresh preview before applying.".to_string());
    }
    replace_vscode_file_atomically(&temporary, target)
}

pub fn apply_inkscape_svg_edit(raw_payload: &str) -> Result<String, String> {
    let (requested_path, base_sha, replacement_sha, replacement, operation_id) =
        parse_inkscape_file_apply_request(raw_payload)?;
    validate_inkscape_svg(&replacement, "Replacement SVG")?;
    if format!("{:x}", Sha256::digest(replacement.as_bytes())) != replacement_sha {
        return Err("Replacement SVG no longer matches the SHA-256 shown in the preview.".to_string());
    }
    let (target, roots) = resolve_inkscape_svg_target(&requested_path)?;
    let before = read_inkscape_svg_target(&target, "Current SVG")?;
    let current_sha = format!("{:x}", Sha256::digest(&before));
    if current_sha != base_sha {
        return Err("SVG changed after preview. Create a fresh preview before applying.".to_string());
    }
    if current_sha == replacement_sha {
        return Err("The SVG already matches the proposed content; no edit is required.".to_string());
    }
    let backup_directory = inkscape_svg_backup_directory(&target, &roots)?;
    ensure_inkscape_backup_capacity(&backup_directory, before.len() as u64)?;
    let backup_path = backup_directory.join(format!("{operation_id}.bak"));
    let manifest_path = backup_directory.join(format!("{operation_id}.json"));
    let created_at = current_unix_time_ms()?;
    write_new_vscode_file(&backup_path, &before, 0o600)?;
    let manifest = serde_json::json!({
        "backupVersion": "1.0.0",
        "adapterId": "inkscape",
        "backupId": operation_id,
        "filePath": target.to_string_lossy(),
        "baseSha256": base_sha,
        "replacementSha256": replacement_sha,
        "createdAtUnixMs": created_at
    });
    let manifest_bytes = serde_json::to_vec(&manifest)
        .map_err(|_| "Could not encode the protected Inkscape rollback manifest.".to_string())?;
    if let Err(error) = write_new_vscode_file(&manifest_path, &manifest_bytes, 0o600) {
        let _ = fs::remove_file(&backup_path);
        return Err(error);
    }
    sync_vscode_directory(&backup_directory, "Inkscape backup")?;
    if let Err(error) = atomic_replace_inkscape_svg(&target, replacement.as_bytes(), &base_sha, &roots) {
        let unchanged = read_inkscape_svg_target(&target, "SVG after failed apply").ok()
            .map(|bytes| format!("{:x}", Sha256::digest(&bytes)) == base_sha)
            .unwrap_or(false);
        if unchanged {
            let _ = fs::remove_file(&backup_path);
            let _ = fs::remove_file(&manifest_path);
            let _ = sync_vscode_directory(&backup_directory, "Inkscape backup");
        }
        return Err(error);
    }
    let applied = read_inkscape_svg_target(&target, "SVG after apply verification")
        .map_err(|_| "SVG may have been replaced, but post-write verification failed. The protected rollback backup was retained.".to_string())?;
    let applied_sha = format!("{:x}", Sha256::digest(&applied));
    if applied_sha != replacement_sha {
        return Err("Post-write SHA-256 verification failed. The protected rollback backup was retained.".to_string());
    }
    serde_json::to_string(&serde_json::json!({
        "applyVersion": "1.0.0",
        "adapterId": "inkscape",
        "path": target.to_string_lossy(),
        "baseSha256": base_sha,
        "replacementSha256": replacement_sha,
        "backupId": operation_id,
        "writePerformed": true,
        "verified": true,
        "rollbackAvailable": true
    })).map_err(|_| "SVG was applied and verified, but the confirmation response could not be encoded.".to_string())
}

fn parse_inkscape_file_rollback_request(raw_payload: &str) -> Result<(String, String, String, String), String> {
    if raw_payload.len() > 4_096 {
        return Err("Inkscape rollback request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "Inkscape rollback request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "Inkscape rollback request must be a JSON object.".to_string())?;
    let expected = ["adapterId", "path", "backupId", "expectedCurrentSha256", "originalSha256"];
    if object.len() != expected.len() || object.keys().any(|key| !expected.contains(&key.as_str())) {
        return Err("Inkscape rollback accepts only adapterId, path, backupId, expectedCurrentSha256 and originalSha256.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("inkscape") {
        return Err("This rollback endpoint supports Inkscape SVG only.".to_string());
    }
    let field = |key: &str| -> Result<String, String> {
        object.get(key).and_then(serde_json::Value::as_str)
            .map(str::to_string)
            .ok_or_else(|| format!("Required Inkscape rollback field '{key}' is missing or invalid."))
    };
    let path = field("path")?;
    let backup_id = field("backupId")?;
    let expected_sha = field("expectedCurrentSha256")?;
    let original_sha = field("originalSha256")?;
    if path.trim().is_empty() || !is_vscode_sha256(&backup_id)
        || !is_vscode_sha256(&expected_sha) || !is_vscode_sha256(&original_sha)
    {
        return Err("Inkscape rollback path, backup ID or SHA-256 values are invalid.".to_string());
    }
    Ok((path, backup_id, expected_sha, original_sha))
}

pub fn rollback_inkscape_svg_edit(raw_payload: &str) -> Result<String, String> {
    let (requested_path, backup_id, expected_sha, original_sha) =
        parse_inkscape_file_rollback_request(raw_payload)?;
    let (target, roots) = resolve_inkscape_svg_target(&requested_path)?;
    let backup_directory = inkscape_svg_backup_directory(&target, &roots)?;
    let backup_path = backup_directory.join(format!("{backup_id}.bak"));
    let manifest_path = backup_directory.join(format!("{backup_id}.json"));
    let manifest_metadata = match fs::symlink_metadata(&manifest_path) {
        Ok(metadata) => metadata,
        Err(_) => {
            let current = read_inkscape_svg_target(&target, "Current SVG during rollback recovery")?;
            let current_sha = format!("{:x}", Sha256::digest(&current));
            if current_sha == original_sha {
                return serde_json::to_string(&serde_json::json!({
                    "rollbackVersion": "1.0.0",
                    "adapterId": "inkscape",
                    "path": target.to_string_lossy(),
                    "restoredSha256": current_sha,
                    "writePerformed": false,
                    "alreadyRestored": true,
                    "verified": true,
                    "rollbackAvailable": false
                })).map_err(|_| "Already-restored response could not be encoded.".to_string());
            }
            return Err("Protected Inkscape rollback record was not found and the SVG does not match the original hash.".to_string());
        }
    };
    if manifest_metadata.file_type().is_symlink() || !manifest_metadata.is_file()
        || manifest_metadata.len() > BACKUP_MANIFEST_MAX_BYTES
    {
        return Err("Protected Inkscape rollback manifest is unsafe or oversized.".to_string());
    }
    let manifest_bytes = read_vscode_file_bounded(&manifest_path, BACKUP_MANIFEST_MAX_BYTES, "Inkscape rollback manifest")?;
    let manifest: serde_json::Value = serde_json::from_slice(&manifest_bytes)
        .map_err(|_| "Protected Inkscape rollback manifest is invalid.".to_string())?;
    let object = manifest.as_object().ok_or_else(|| "Protected Inkscape rollback manifest is invalid.".to_string())?;
    if object.len() != 7
        || manifest.get("backupVersion").and_then(serde_json::Value::as_str) != Some("1.0.0")
        || manifest.get("adapterId").and_then(serde_json::Value::as_str) != Some("inkscape")
        || manifest.get("backupId").and_then(serde_json::Value::as_str) != Some(backup_id.as_str())
        || manifest.get("filePath").and_then(serde_json::Value::as_str) != Some(target.to_string_lossy().as_ref())
    {
        return Err("Protected Inkscape rollback manifest does not match this SVG and backup ID.".to_string());
    }
    let created_at = manifest.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
        .ok_or_else(|| "Protected Inkscape rollback manifest has an invalid timestamp.".to_string())?;
    if current_unix_time_ms()?.saturating_sub(created_at) > MAX_INKSCAPE_BACKUP_AGE_MS {
        return Err("This Inkscape rollback backup has expired under the 30-day retention policy.".to_string());
    }
    let base_sha = manifest.get("baseSha256").and_then(serde_json::Value::as_str)
        .filter(|value| is_vscode_sha256(value))
        .ok_or_else(|| "Protected Inkscape backup has an invalid original hash.".to_string())?;
    let replacement_sha = manifest.get("replacementSha256").and_then(serde_json::Value::as_str)
        .filter(|value| is_vscode_sha256(value))
        .ok_or_else(|| "Protected Inkscape backup has an invalid applied hash.".to_string())?;
    if base_sha != original_sha || replacement_sha != expected_sha {
        return Err("Rollback confirmation hashes do not match the original Inkscape preview.".to_string());
    }
    let current = read_inkscape_svg_target(&target, "Current SVG before rollback")?;
    let current_sha = format!("{:x}", Sha256::digest(&current));
    if current_sha == base_sha {
        let _ = fs::remove_file(&backup_path);
        let _ = fs::remove_file(&manifest_path);
        sync_vscode_directory(&backup_directory, "Inkscape backup")?;
        return serde_json::to_string(&serde_json::json!({
            "rollbackVersion": "1.0.0",
            "adapterId": "inkscape",
            "path": target.to_string_lossy(),
            "restoredSha256": current_sha,
            "writePerformed": false,
            "alreadyRestored": true,
            "verified": true,
            "rollbackAvailable": false
        })).map_err(|_| "Already-restored response could not be encoded.".to_string());
    }
    if current_sha != expected_sha {
        return Err("The SVG changed after apply. Rollback would overwrite newer edits, so it was refused.".to_string());
    }
    let backup_metadata = fs::symlink_metadata(&backup_path)
        .map_err(|_| "Protected Inkscape backup was not found or was already consumed.".to_string())?;
    if backup_metadata.file_type().is_symlink() || !backup_metadata.is_file()
        || backup_metadata.len() > MAX_INKSCAPE_SVG_BYTES
    {
        return Err("Protected Inkscape backup is unsafe or oversized.".to_string());
    }
    let original = read_vscode_file_bounded(&backup_path, MAX_INKSCAPE_SVG_BYTES, "Protected Inkscape backup")?;
    if format!("{:x}", Sha256::digest(&original)) != base_sha {
        return Err("Protected Inkscape backup failed its SHA-256 integrity check.".to_string());
    }
    let original_text = String::from_utf8(original.clone())
        .map_err(|_| "Protected Inkscape backup is not UTF-8.".to_string())?;
    validate_inkscape_svg(&original_text, "Protected original SVG")?;
    atomic_replace_inkscape_svg(&target, &original, &expected_sha, &roots)?;
    let restored = read_inkscape_svg_target(&target, "Restored SVG during rollback verification")?;
    let restored_sha = format!("{:x}", Sha256::digest(&restored));
    if restored_sha != base_sha {
        return Err("Inkscape rollback verification failed. The protected backup was retained.".to_string());
    }
    fs::remove_file(&backup_path)
        .map_err(|_| "SVG was restored, but the consumed backup file could not be removed.".to_string())?;
    fs::remove_file(&manifest_path)
        .map_err(|_| "SVG was restored, but the consumed rollback manifest could not be removed.".to_string())?;
    sync_vscode_directory(&backup_directory, "Inkscape backup")?;
    serde_json::to_string(&serde_json::json!({
        "rollbackVersion": "1.0.0",
        "adapterId": "inkscape",
        "path": target.to_string_lossy(),
        "restoredSha256": restored_sha,
        "writePerformed": true,
        "alreadyRestored": false,
        "verified": true,
        "rollbackAvailable": false
    })).map_err(|_| "Inkscape rollback completed and verified, but its response could not be encoded.".to_string())
}


/// Generates a review-only before/after preview after the desktop owner has approved
/// the dedicated file-content-write capability. No file is modified by this endpoint.
pub fn preview_vscode_file_edit(raw_payload: &str) -> Result<String, String> {
    let (requested_project, relative_path, replacement) = parse_vscode_file_edit_request(raw_payload)?;
    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path("vscode", &requested_project, &roots)?;
    let adapter = find_by_id("vscode")
        .ok_or_else(|| "VS Code adapter is unavailable.".to_string())?;
    if !is_installed(adapter, current_platform()) {
        return Err("Visual Studio Code was not detected as installed on this host.".to_string());
    }
    let preview = build_vscode_file_edit_preview(&project, &relative_path, &replacement)?;
    let mut response: serde_json::Value = serde_json::from_str(&preview)
        .map_err(|_| "Could not prepare the VS Code edit operation.".to_string())?;
    let operation_id = new_vscode_backup_id()?;
    response["operationId"] = serde_json::Value::String(operation_id);
    serde_json::to_string(&response)
        .map_err(|_| "Could not encode the VS Code edit operation.".to_string())
}


const MAX_VSCODE_FILE_WRITE_REQUEST_BYTES: usize = 18 * 1024;
const BACKUP_MANIFEST_MAX_BYTES: u64 = 8 * 1024;
const MAX_VSCODE_BACKUP_RECORDS: usize = 20;
const MAX_VSCODE_BACKUP_STORE_BYTES: u64 = 512 * 1024;
const MAX_VSCODE_BACKUP_AGE_MS: u64 = 30 * 24 * 60 * 60 * 1_000;
const MAX_VSCODE_BACKUP_SCAN_ENTRIES: usize = 128;

/// Resolve an owner-private directory outside the project. On Unix, permissions are
/// tightened and verified to 0700. Windows uses the current user's LOCALAPPDATA ACL.
fn vscode_file_backup_directory(project: &Path) -> Result<PathBuf, String> {
    let configured = env::var_os("RITAV_FILE_BACKUP_DIR").map(PathBuf::from);
    let path = if let Some(path) = configured {
        if !path.is_absolute() {
            return Err("RITAV_FILE_BACKUP_DIR must be an absolute owner-controlled path.".to_string());
        }
        path
    } else {
        #[cfg(windows)]
        {
            env::var_os("LOCALAPPDATA")
                .map(PathBuf::from)
                .ok_or_else(|| "LOCALAPPDATA is unavailable; configure RITAV_FILE_BACKUP_DIR.".to_string())?
                .join("Ritav").join("PersonalHost").join("file-backups")
        }
        #[cfg(target_os = "macos")]
        {
            env::var_os("HOME")
                .map(PathBuf::from)
                .ok_or_else(|| "HOME is unavailable; configure RITAV_FILE_BACKUP_DIR.".to_string())?
                .join("Library").join("Application Support").join("Ritav").join("PersonalHost").join("file-backups")
        }
        #[cfg(all(unix, not(target_os = "macos")))]
        {
            let root = env::var_os("XDG_STATE_HOME")
                .map(PathBuf::from)
                .or_else(|| env::var_os("HOME").map(|home| PathBuf::from(home).join(".local").join("state")))
                .ok_or_else(|| "No private state directory is available; configure RITAV_FILE_BACKUP_DIR.".to_string())?;
            if !root.is_absolute() {
                return Err("The configured state directory must be absolute.".to_string());
            }
            root.join("ritav").join("personal-host").join("file-backups")
        }
        #[cfg(not(any(windows, unix)))]
        {
            return Err("Secure file backups are not supported on this operating system.".to_string());
        }
    };

    fs::create_dir_all(&path)
        .map_err(|_| "Could not create the owner-private file backup directory.".to_string())?;
    let link_metadata = fs::symlink_metadata(&path)
        .map_err(|_| "Could not inspect the file backup directory.".to_string())?;
    if link_metadata.file_type().is_symlink() || !link_metadata.is_dir() {
        return Err("The file backup directory must be a real directory, not a symlink.".to_string());
    }
    #[cfg(unix)]
    {
        use std::os::unix::fs::PermissionsExt;
        fs::set_permissions(&path, fs::Permissions::from_mode(0o700))
            .map_err(|_| "Could not restrict backup-directory permissions to owner-only.".to_string())?;
        let permissions = fs::metadata(&path)
            .map_err(|_| "Could not verify backup-directory permissions.".to_string())?
            .permissions()
            .mode();
        if permissions & 0o077 != 0 {
            return Err("Backup directory is accessible to group or other users; refusing file edits.".to_string());
        }
    }

    let canonical = fs::canonicalize(&path)
        .map_err(|_| "Could not resolve the file backup directory.".to_string())?;
    let canonical_project = fs::canonicalize(project)
        .map_err(|_| "Could not resolve the selected project.".to_string())?;
    if canonical.starts_with(&canonical_project) || canonical_project.starts_with(&canonical) {
        return Err("The backup directory must be separate from the selected project.".to_string());
    }
    #[cfg(windows)]
    {
        let local_app_data = env::var_os("LOCALAPPDATA")
            .map(PathBuf::from)
            .ok_or_else(|| "LOCALAPPDATA is unavailable; secure Windows backups cannot be verified.".to_string())?;
        let canonical_local_app_data = fs::canonicalize(local_app_data)
            .map_err(|_| "Could not resolve the current user's LOCALAPPDATA directory.".to_string())?;
        if !canonical.starts_with(&canonical_local_app_data) {
            return Err("On Windows, RITAV_FILE_BACKUP_DIR must remain inside the current user's LOCALAPPDATA ACL boundary.".to_string());
        }
    }
    Ok(canonical)
}

fn new_vscode_backup_id() -> Result<String, String> {
    let mut random = [0u8; 32];
    getrandom::getrandom(&mut random)
        .map_err(|_| "The operating-system random generator is unavailable; no file was changed.".to_string())?;
    Ok(random.iter().map(|byte| format!("{:02x}", byte)).collect())
}

struct VscodeTemporaryFileCleanup(PathBuf);

impl Drop for VscodeTemporaryFileCleanup {
    fn drop(&mut self) {
        let _ = fs::remove_file(&self.0);
    }
}

fn read_vscode_file_bounded(path: &Path, max_bytes: u64, label: &str) -> Result<Vec<u8>, String> {
    let mut reader = File::open(path)
        .map_err(|_| format!("{label} could not be opened."))?
        .take(max_bytes.saturating_add(1));
    let mut bytes = Vec::with_capacity(max_bytes.min(16 * 1024) as usize);
    reader.read_to_end(&mut bytes)
        .map_err(|_| format!("{label} could not be read."))?;
    if bytes.len() as u64 > max_bytes {
        return Err(format!("{label} exceeds its {} byte limit.", max_bytes));
    }
    Ok(bytes)
}

fn current_unix_time_ms() -> Result<u64, String> {
    let duration = SystemTime::now().duration_since(UNIX_EPOCH)
        .map_err(|_| "System clock is before the Unix epoch; backup retention cannot be evaluated.".to_string())?;
    Ok(duration.as_millis().min(u64::MAX as u128) as u64)
}

/// Expired backups are pruned; live backups are never evicted to make room for a new edit.
/// A damaged or ambiguous backup entry blocks new writes rather than being deleted silently.
fn cleanup_expired_vscode_backups(directory: &Path, new_backup_bytes: u64) -> Result<(), String> {
    let now_ms = current_unix_time_ms()?;
    let mut records: Vec<(String, Option<PathBuf>, Option<PathBuf>)> = Vec::new();
    let mut scanned = 0usize;

    for entry in fs::read_dir(directory)
        .map_err(|_| "Could not enumerate the protected backup directory.".to_string())?
    {
        scanned += 1;
        if scanned > MAX_VSCODE_BACKUP_SCAN_ENTRIES {
            return Err("Protected backup directory has too many entries; no new file edit was started.".to_string());
        }
        let entry = entry.map_err(|_| "Could not inspect a protected backup entry.".to_string())?;
        let path = entry.path();
        let name = entry.file_name();
        let Some(name) = name.to_str() else { continue; };
        let Some((id, extension)) = name.rsplit_once('.') else { continue; };
        if extension != "bak" && extension != "json" { continue; }
        if !is_vscode_sha256(id) {
            return Err("Protected backup directory contains an unexpected backup filename; no new file edit was started.".to_string());
        }
        let existing_index = records.iter().position(|record| record.0 == id);
        let record_index = match existing_index {
            Some(index) => index,
            None => {
                records.push((id.to_string(), None, None));
                records.len() - 1
            }
        };
        let record = &mut records[record_index];
        let slot = if extension == "bak" { &mut record.1 } else { &mut record.2 };
        if slot.is_some() {
            return Err("Protected backup directory contains duplicate operation files.".to_string());
        }
        let metadata = fs::symlink_metadata(&path)
            .map_err(|_| "Could not inspect a protected backup file.".to_string())?;
        if metadata.file_type().is_symlink() || !metadata.is_file() {
            return Err("Protected backup entries must be regular non-symlink files.".to_string());
        }
        if (extension == "bak" && metadata.len() > MAX_VSCODE_FILE_READ_BYTES)
            || (extension == "json" && metadata.len() > BACKUP_MANIFEST_MAX_BYTES)
        {
            return Err("A protected backup entry exceeds its size limit.".to_string());
        }
        *slot = Some(path);
    }

    let mut active_records = 0usize;
    let mut active_bytes = 0u64;
    for (backup_id, backup_path, manifest_path) in records {
        match (backup_path, manifest_path) {
            (Some(backup), Some(manifest_path)) => {
                let manifest_bytes = read_vscode_file_bounded(
                    &manifest_path,
                    BACKUP_MANIFEST_MAX_BYTES,
                    "Protected rollback record"
                )?;
                let manifest: serde_json::Value = serde_json::from_slice(&manifest_bytes)
                    .map_err(|_| "Protected rollback record is invalid; no new file edit was started.".to_string())?;
                let object = manifest.as_object()
                    .ok_or_else(|| "Protected rollback record is invalid.".to_string())?;
                let base_sha = manifest.get("baseSha256").and_then(serde_json::Value::as_str)
                    .filter(|value| is_vscode_sha256(value))
                    .ok_or_else(|| "Protected rollback record has an invalid original hash.".to_string())?;
                let replacement_sha = manifest.get("replacementSha256").and_then(serde_json::Value::as_str)
                    .filter(|value| is_vscode_sha256(value))
                    .ok_or_else(|| "Protected rollback record has an invalid applied hash.".to_string())?;
                if object.len() != 8
                    || manifest.get("backupVersion").and_then(serde_json::Value::as_str) != Some("1.0.0")
                    || manifest.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode")
                    || manifest.get("backupId").and_then(serde_json::Value::as_str) != Some(backup_id.as_str())
                    || manifest.get("projectPath").and_then(serde_json::Value::as_str).map(str::is_empty) != Some(false)
                    || manifest.get("relativePath").and_then(serde_json::Value::as_str).map(str::is_empty) != Some(false)
                {
                    return Err("Protected rollback record does not match its backup filename or schema.".to_string());
                }
                let created_at = manifest.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
                    .ok_or_else(|| "Protected rollback record has no valid creation time.".to_string())?;
                let age_ms = now_ms.saturating_sub(created_at);
                if age_ms > MAX_VSCODE_BACKUP_AGE_MS {
                    fs::remove_file(&backup)
                        .map_err(|_| "Could not remove an expired protected backup.".to_string())?;
                    fs::remove_file(&manifest_path)
                        .map_err(|_| "Could not remove an expired rollback record.".to_string())?;
                    continue;
                }
                let stored_backup = read_vscode_file_bounded(
                    &backup,
                    MAX_VSCODE_FILE_READ_BYTES,
                    "Protected backup file"
                )?;
                if format!("{:x}", Sha256::digest(&stored_backup)) != base_sha {
                    return Err("Protected backup integrity check failed during retention inspection.".to_string());
                }
                let backup_meta = fs::symlink_metadata(&backup)
                    .map_err(|_| "Protected backup file disappeared during retention inspection.".to_string())?;
                let manifest_meta = fs::symlink_metadata(&manifest_path)
                    .map_err(|_| "Protected rollback record disappeared during retention inspection.".to_string())?;
                active_records += 1;
                active_bytes = active_bytes.saturating_add(backup_meta.len()).saturating_add(manifest_meta.len());
            }
            (Some(orphan_backup), None) => {
                // Apply writes the manifest before touching the project file, so an orphan
                // backup can only be left by an interrupted pre-apply operation.
                fs::remove_file(&orphan_backup)
                    .map_err(|_| "Could not remove an orphaned pre-apply backup.".to_string())?;
            }
            (None, Some(orphan_manifest)) => {
                // A manifest without its data file cannot be used for rollback.
                fs::remove_file(&orphan_manifest)
                    .map_err(|_| "Could not remove an orphaned rollback manifest.".to_string())?;
            }
            (None, None) => {}
        }
    }

    let projected_bytes = active_bytes
        .saturating_add(new_backup_bytes)
        .saturating_add(1_024);
    if active_records >= MAX_VSCODE_BACKUP_RECORDS || projected_bytes > MAX_VSCODE_BACKUP_STORE_BYTES {
        return Err(format!(
            "Protected backup storage is full ({} records, {} bytes). Roll back or remove old backups before applying another edit.",
            active_records,
            active_bytes
        ));
    }
    Ok(())
}

fn sync_vscode_directory(path: &Path, label: &str) -> Result<(), String> {
    #[cfg(unix)]
    {
        let directory = File::open(path)
            .map_err(|_| format!("Could not open the {label} directory for sync."))?;
        directory.sync_all()
            .map_err(|_| format!("Could not sync the {label} directory metadata."))?;
    }
    #[cfg(not(unix))]
    {
        let _ = (path, label);
        // Windows file handles are synced individually. Standard Rust does not expose a
        // portable directory FlushFileBuffers operation, so do not claim directory durability.
    }
    Ok(())
}

fn write_new_vscode_file(path: &Path, bytes: &[u8], unix_mode: u32) -> Result<(), String> {
    let mut options = OpenOptions::new();
    options.write(true).create_new(true);
    #[cfg(unix)]
    {
        use std::os::unix::fs::OpenOptionsExt;
        options.mode(unix_mode);
    }
    let mut file = options.open(path)
        .map_err(|_| "Could not create a protected backup or temporary file.".to_string())?;
    if let Err(_) = file.write_all(bytes).and_then(|_| file.sync_all()) {
        let _ = fs::remove_file(path);
        return Err("Could not fully write and sync the protected backup or temporary file.".to_string());
    }
    Ok(())
}

fn replace_vscode_file_atomically(source: &Path, target: &Path) -> Result<(), String> {
    #[cfg(unix)]
    {
        fs::rename(source, target)
            .map_err(|_| "The operating system could not atomically replace the selected file.".to_string())?;
    }
    #[cfg(windows)]
    {
        use std::os::windows::ffi::OsStrExt;
        #[link(name = "Kernel32")]
        extern "system" {
            fn ReplaceFileW(
                replaced_file_name: *const u16,
                replacement_file_name: *const u16,
                backup_file_name: *const u16,
                replace_flags: u32,
                exclude: *mut std::ffi::c_void,
                reserved: *mut std::ffi::c_void,
            ) -> i32;
        }
        let target_wide: Vec<u16> = target.as_os_str().encode_wide().chain(std::iter::once(0)).collect();
        let source_wide: Vec<u16> = source.as_os_str().encode_wide().chain(std::iter::once(0)).collect();
        let replaced = unsafe {
            ReplaceFileW(
                target_wide.as_ptr(),
                source_wide.as_ptr(),
                std::ptr::null(),
                0,
                std::ptr::null_mut(),
                std::ptr::null_mut(),
            )
        };
        if replaced == 0 {
            return Err(format!("Windows could not atomically replace the selected file: {}", std::io::Error::last_os_error()));
        }
    }
    #[cfg(not(any(unix, windows)))]
    {
        let _ = (source, target);
        return Err("Atomic file replacement is not supported on this operating system.".to_string());
    }
    #[cfg(unix)]
    if let Some(parent) = target.parent() {
        sync_vscode_directory(parent, "project")?;
    }
    Ok(())
}

/// Write to a same-directory temporary file and replace only when the old SHA still matches.
/// This keeps the rename on the same volume and fails closed on source drift.
fn atomic_replace_vscode_file(
    project: &Path,
    relative_path: &str,
    target: &Path,
    content: &[u8],
    expected_current_sha256: &str,
    original_permissions: fs::Permissions,
) -> Result<(), String> {
    let parent = target.parent()
        .ok_or_else(|| "Selected file has no parent directory.".to_string())?;
    let name = target.file_name()
        .and_then(|value| value.to_str())
        .ok_or_else(|| "Selected file name is not valid UTF-8.".to_string())?;
    let nonce = new_vscode_backup_id()?;
    let temporary = parent.join(format!(".{name}.ritav-{nonce}.tmp"));
    write_new_vscode_file(&temporary, content, 0o600)?;
    let _temporary_cleanup = VscodeTemporaryFileCleanup(temporary.clone());
    if fs::set_permissions(&temporary, original_permissions).is_err() {
        let _ = fs::remove_file(&temporary);
        return Err("Could not preserve the selected file's permissions.".to_string());
    }

    let revalidated = match resolve_vscode_file_path(project, relative_path) {
        Ok(path) => path,
        Err(error) => {
            let _ = fs::remove_file(&temporary);
            return Err(error);
        }
    };
    if revalidated.as_path() != target {
        let _ = fs::remove_file(&temporary);
        return Err("Selected file path changed during replacement preparation.".to_string());
    }
    let link_metadata = fs::symlink_metadata(target)
        .map_err(|_| "Selected file disappeared before replacement.".to_string())?;
    if link_metadata.file_type().is_symlink() || !link_metadata.is_file() {
        let _ = fs::remove_file(&temporary);
        return Err("Selected file became a symlink or non-regular file; no replacement was made.".to_string());
    }
    let mut current_reader = File::open(target)
        .map_err(|_| "Could not re-open the selected file immediately before replacement.".to_string())?
        .take(MAX_VSCODE_FILE_READ_BYTES + 1);
    let mut current = Vec::with_capacity(MAX_VSCODE_FILE_READ_BYTES as usize);
    current_reader.read_to_end(&mut current)
        .map_err(|_| "Could not re-read the selected file immediately before replacement.".to_string())?;
    if current.len() as u64 > MAX_VSCODE_FILE_READ_BYTES {
        let _ = fs::remove_file(&temporary);
        return Err("The selected file grew beyond the 16 KiB limit before replacement.".to_string());
    }
    let current_sha256 = format!("{:x}", Sha256::digest(&current));
    if current_sha256 != expected_current_sha256 {
        let _ = fs::remove_file(&temporary);
        return Err("The selected file changed after preview. Create a new preview before applying.".to_string());
    }
    if let Err(error) = replace_vscode_file_atomically(&temporary, target) {
        let _ = fs::remove_file(&temporary);
        return Err(error);
    }
    Ok(())
}

fn parse_vscode_file_apply_request(raw_payload: &str) -> Result<(String, String, String, String, String, String), String> {
    if raw_payload.len() > MAX_VSCODE_FILE_WRITE_REQUEST_BYTES {
        return Err("VS Code file-apply request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "VS Code file-apply request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "VS Code file-apply request must be a JSON object.".to_string())?;
    let expected = ["adapterId", "projectPath", "relativePath", "baseSha256", "replacementSha256", "replacementContent", "operationId"];
    if object.len() != expected.len() || object.keys().any(|key| !expected.contains(&key.as_str())) {
        return Err("File apply accepts only adapterId, projectPath, relativePath, baseSha256, replacementSha256, replacementContent and operationId.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode") {
        return Err("File apply is currently supported only for VS Code.".to_string());
    }
    let string_field = |key: &str| -> Result<String, String> {
        object.get(key).and_then(serde_json::Value::as_str)
            .map(str::to_string)
            .ok_or_else(|| format!("Required file-apply field '{key}' is missing or invalid."))
    };
    let project = string_field("projectPath")?;
    let relative = string_field("relativePath")?;
    let base_sha = string_field("baseSha256")?;
    let replacement_sha = string_field("replacementSha256")?;
    let replacement = string_field("replacementContent")?;
    let operation_id = string_field("operationId")?;
    if project.trim().is_empty() || relative.trim().is_empty() {
        return Err("Approved project path and relative file path are required.".to_string());
    }
    if !is_vscode_sha256(&base_sha) || !is_vscode_sha256(&replacement_sha) || !is_vscode_sha256(&operation_id) {
        return Err("Preview SHA-256 values and operation ID must be 64 lowercase hexadecimal characters.".to_string());
    }
    Ok((project, relative, base_sha, replacement_sha, replacement, operation_id))
}

fn is_vscode_sha256(value: &str) -> bool {
    value.len() == 64 && value.bytes().all(|byte| byte.is_ascii_digit() || (b'a'..=b'f').contains(&byte))
}

fn validate_vscode_text_safety(content: &str, label: &str) -> Result<(), String> {
    if content.chars().any(|character| {
        character == '\0' || (character.is_control() && character != '\n' && character != '\r' && character != '\t')
    }) {
        return Err(format!("{label} must be plain UTF-8 text without binary/control characters."));
    }
    if !inspect_outbound_payload(content).allowed || contains_vscode_secret_marker(content) {
        return Err(format!("{label} contains a protected sensitive-content pattern; no file was changed."));
    }
    Ok(())
}

fn validate_vscode_edit_text(content: &str, label: &str) -> Result<(), String> {
    if content.as_bytes().len() > MAX_VSCODE_FILE_EDIT_CONTENT_BYTES {
        return Err(format!("{label} exceeds the 8 KiB content limit."));
    }
    validate_vscode_text_safety(content, label)
}

/// Applies exactly the reviewed full-file replacement after fresh controller confirmation.
/// Source and replacement hashes are checked again on the host; the original is backed up first.
pub fn apply_vscode_file_edit(raw_payload: &str) -> Result<String, String> {
    let (requested_project, relative_path, base_sha, replacement_sha, replacement, operation_id) =
        parse_vscode_file_apply_request(raw_payload)?;
    validate_vscode_edit_text(&replacement, "Replacement text")?;
    if format!("{:x}", Sha256::digest(replacement.as_bytes())) != replacement_sha {
        return Err("Replacement content no longer matches the SHA-256 shown in the preview.".to_string());
    }

    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path("vscode", &requested_project, &roots)?;
    let adapter = find_by_id("vscode").ok_or_else(|| "VS Code adapter is unavailable.".to_string())?;
    if !is_installed(adapter, current_platform()) {
        return Err("Visual Studio Code was not detected as installed on this host.".to_string());
    }
    let resolved = resolve_vscode_file_path(&project, &relative_path)?;
    let before = read_vscode_file_bounded(&resolved, MAX_VSCODE_FILE_READ_BYTES, "The selected source file")?;
    let before_text = String::from_utf8(before.clone())
        .map_err(|_| "Only UTF-8 text files can be edited.".to_string())?;
    validate_vscode_text_safety(&before_text, "Current file")?;
    let current_sha = format!("{:x}", Sha256::digest(&before));
    if current_sha != base_sha {
        return Err("The selected file changed after preview. Create a new preview before applying.".to_string());
    }
    let permissions = fs::metadata(&resolved)
        .map_err(|_| "Could not inspect the selected file permissions.".to_string())?
        .permissions();

    let backup_directory = vscode_file_backup_directory(&project)?;
    let backup_id = operation_id;
    cleanup_expired_vscode_backups(&backup_directory, before.len() as u64)?;
    let backup_path = backup_directory.join(format!("{backup_id}.bak"));
    let manifest_path = backup_directory.join(format!("{backup_id}.json"));
    write_new_vscode_file(&backup_path, &before, 0o600)?;
    let created_at_unix_ms = current_unix_time_ms()?;
    let manifest = serde_json::json!({
        "backupVersion": "1.0.0",
        "adapterId": "vscode",
        "backupId": backup_id,
        "projectPath": project.to_string_lossy(),
        "relativePath": relative_path,
        "baseSha256": base_sha,
        "replacementSha256": replacement_sha,
        "createdAtUnixMs": created_at_unix_ms
    });
    let manifest_bytes = serde_json::to_vec(&manifest)
        .map_err(|_| "Could not encode the protected rollback manifest.".to_string())?;
    if let Err(error) = write_new_vscode_file(&manifest_path, &manifest_bytes, 0o600) {
        let _ = fs::remove_file(&backup_path);
        return Err(error);
    }
    if let Err(error) = sync_vscode_directory(&backup_directory, "backup") {
        let _ = fs::remove_file(&backup_path);
        let _ = fs::remove_file(&manifest_path);
        return Err(error);
    }
    if let Err(error) = atomic_replace_vscode_file(&project, &relative_path, &resolved, replacement.as_bytes(), &base_sha, permissions) {
        let current_after = read_vscode_file_bounded(&resolved, MAX_VSCODE_FILE_READ_BYTES, "The selected file after failed replacement").ok();
        let unchanged = current_after
            .as_ref()
            .map(|bytes| format!("{:x}", Sha256::digest(bytes)) == base_sha)
            .unwrap_or(false);
        if unchanged {
            let _ = fs::remove_file(&backup_path);
            let _ = fs::remove_file(&manifest_path);
            let _ = sync_vscode_directory(&backup_directory, "backup");
        }
        return Err(error);
    }

    let applied = read_vscode_file_bounded(
        &resolved,
        MAX_VSCODE_FILE_EDIT_CONTENT_BYTES as u64,
        "The replaced file during post-write verification"
    ).map_err(|_| "File replacement may have completed but post-write verification could not read the bounded file. A protected rollback backup was retained.".to_string())?;
    let applied_sha = format!("{:x}", Sha256::digest(&applied));
    if applied_sha != replacement_sha {
        return Err("Post-write SHA-256 verification failed. The protected rollback backup was retained for recovery.".to_string());
    }
    let response = serde_json::json!({
        "applyVersion": "1.0.0",
        "adapterId": "vscode",
        "relativePath": relative_path,
        "baseSha256": base_sha,
        "replacementSha256": replacement_sha,
        "backupId": backup_id,
        "writePerformed": true,
        "verified": true,
        "rollbackAvailable": true
    });
    serde_json::to_string(&response)
        .map_err(|_| "File was applied and verified, but the success response could not be encoded.".to_string())
}


const MAX_VSCODE_BACKUP_LIST_REQUEST_BYTES: usize = 4 * 1024;

/// Lists backup metadata for one owner-approved VS Code workspace. File contents never leave the host.
pub fn list_vscode_file_backups(raw_payload: &str) -> Result<String, String> {
    if raw_payload.len() > MAX_VSCODE_BACKUP_LIST_REQUEST_BYTES {
        return Err("VS Code backup-list request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "VS Code backup-list request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "VS Code backup-list request must be a JSON object.".to_string())?;
    if object.len() != 2 || object.keys().any(|key| key != "adapterId" && key != "projectPath") {
        return Err("Backup listing accepts only adapterId and projectPath.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode") {
        return Err("Backup listing is currently supported only for VS Code.".to_string());
    }
    let requested_project = object.get("projectPath").and_then(serde_json::Value::as_str)
        .ok_or_else(|| "Approved project path is required.".to_string())?;
    if requested_project.trim().is_empty() {
        return Err("Approved project path is required.".to_string());
    }

    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path("vscode", requested_project, &roots)?;
    let backup_directory = vscode_file_backup_directory(&project)?;
    let now_ms = current_unix_time_ms()?;
    let mut scanned = 0usize;
    let mut items: Vec<serde_json::Value> = Vec::new();

    for entry in fs::read_dir(&backup_directory)
        .map_err(|_| "Could not enumerate the protected backup directory.".to_string())?
    {
        scanned += 1;
        if scanned > MAX_VSCODE_BACKUP_SCAN_ENTRIES {
            return Err("Protected backup directory has too many entries to list safely.".to_string());
        }
        let entry = entry.map_err(|_| "Could not inspect a protected backup entry.".to_string())?;
        let path = entry.path();
        let Some(file_name) = entry.file_name().to_str().map(str::to_string) else { continue; };
        let Some((backup_id, extension)) = file_name.rsplit_once('.') else { continue; };
        if extension != "json" { continue; }
        if !is_vscode_sha256(backup_id) {
            return Err("Protected backup directory contains an unexpected manifest filename.".to_string());
        }
        let manifest_metadata = fs::symlink_metadata(&path)
            .map_err(|_| "Could not inspect a protected rollback record.".to_string())?;
        if manifest_metadata.file_type().is_symlink() || !manifest_metadata.is_file()
            || manifest_metadata.len() > BACKUP_MANIFEST_MAX_BYTES
        {
            return Err("A protected rollback record is unsafe or exceeds its size limit.".to_string());
        }
        let manifest_bytes = read_vscode_file_bounded(
            &path,
            BACKUP_MANIFEST_MAX_BYTES,
            "Protected rollback record"
        )?;
        let manifest: serde_json::Value = serde_json::from_slice(&manifest_bytes)
            .map_err(|_| "A protected rollback record is invalid.".to_string())?;
        let manifest_object = manifest.as_object()
            .ok_or_else(|| "A protected rollback record is invalid.".to_string())?;
        if manifest_object.len() != 8
            || manifest.get("backupVersion").and_then(serde_json::Value::as_str) != Some("1.0.0")
            || manifest.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode")
            || manifest.get("backupId").and_then(serde_json::Value::as_str) != Some(backup_id)
        {
            return Err("A protected rollback record does not match its filename.".to_string());
        }
        if manifest.get("projectPath").and_then(serde_json::Value::as_str)
            != Some(project.to_string_lossy().as_ref())
        {
            continue;
        }
        let created_at = manifest.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
            .ok_or_else(|| "A protected rollback record has an invalid creation timestamp.".to_string())?;
        if now_ms.saturating_sub(created_at) > MAX_VSCODE_BACKUP_AGE_MS {
            continue;
        }
        let relative_path = manifest.get("relativePath").and_then(serde_json::Value::as_str)
            .filter(|value| !value.trim().is_empty())
            .ok_or_else(|| "A protected rollback record has an invalid relative path.".to_string())?;
        let base_sha = manifest.get("baseSha256").and_then(serde_json::Value::as_str)
            .filter(|value| is_vscode_sha256(value))
            .ok_or_else(|| "A protected rollback record has an invalid original hash.".to_string())?;
        let replacement_sha = manifest.get("replacementSha256").and_then(serde_json::Value::as_str)
            .filter(|value| is_vscode_sha256(value))
            .ok_or_else(|| "A protected rollback record has an invalid applied hash.".to_string())?;

        let backup_path = backup_directory.join(format!("{backup_id}.bak"));
        let backup_metadata = fs::symlink_metadata(&backup_path)
            .map_err(|_| "A protected backup data file is missing.".to_string())?;
        if backup_metadata.file_type().is_symlink() || !backup_metadata.is_file()
            || backup_metadata.len() > MAX_VSCODE_FILE_READ_BYTES
        {
            return Err("A protected backup data file is unsafe or exceeds its size limit.".to_string());
        }
        let backup_bytes = read_vscode_file_bounded(
            &backup_path,
            MAX_VSCODE_FILE_READ_BYTES,
            "Protected backup file"
        )?;
        if format!("{:x}", Sha256::digest(&backup_bytes)) != base_sha {
            return Err("A protected backup failed its original SHA-256 integrity check.".to_string());
        }

        let current_status = match resolve_vscode_file_path(&project, relative_path) {
            Ok(file) => match read_vscode_file_bounded(&file, MAX_VSCODE_FILE_READ_BYTES, "Current project file") {
                Ok(bytes) if format!("{:x}", Sha256::digest(&bytes)) == replacement_sha => "ready",
                Ok(_) => "changed",
                Err(_) => "missing-or-unreadable",
            },
            Err(_) => "missing-or-unreadable",
        };
        items.push(serde_json::json!({
            "backupId": backup_id,
            "projectPath": project.to_string_lossy(),
            "relativePath": relative_path,
            "baseSha256": base_sha,
            "replacementSha256": replacement_sha,
            "createdAtUnixMs": created_at,
            "canRollback": current_status == "ready",
            "status": current_status
        }));
        if items.len() > MAX_VSCODE_BACKUP_RECORDS {
            return Err("Protected backup listing exceeds the maximum record count.".to_string());
        }
    }

    items.sort_by(|left, right| {
        right.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
            .unwrap_or(0)
            .cmp(&left.get("createdAtUnixMs").and_then(serde_json::Value::as_u64).unwrap_or(0))
    });
    serde_json::to_string(&serde_json::json!({
        "backupListVersion": "1.0.0",
        "adapterId": "vscode",
        "requestedProjectPath": requested_project,
        "projectPath": project.to_string_lossy(),
        "count": items.len(),
        "items": items
    })).map_err(|_| "Could not encode the protected backup listing.".to_string())
}

fn parse_vscode_file_rollback_request(raw_payload: &str) -> Result<(String, String, String, String, String), String> {
    if raw_payload.len() > 4_096 {
        return Err("VS Code rollback request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "VS Code rollback request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "VS Code rollback request must be a JSON object.".to_string())?;
    let expected = ["adapterId", "projectPath", "relativePath", "backupId", "expectedCurrentSha256", "originalSha256"];
    if object.len() != expected.len() || object.keys().any(|key| !expected.contains(&key.as_str())) {
        return Err("Rollback accepts only adapterId, projectPath, relativePath, backupId, expectedCurrentSha256 and originalSha256.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode") {
        return Err("Rollback is currently supported only for VS Code.".to_string());
    }
    let string_field = |key: &str| -> Result<String, String> {
        object.get(key).and_then(serde_json::Value::as_str)
            .map(str::to_string)
            .ok_or_else(|| format!("Required rollback field '{key}' is missing or invalid."))
    };
    let project = string_field("projectPath")?;
    let relative = string_field("relativePath")?;
    let backup_id = string_field("backupId")?;
    let expected_sha = string_field("expectedCurrentSha256")?;
    let original_sha = string_field("originalSha256")?;
    if project.trim().is_empty() || relative.trim().is_empty()
        || !is_vscode_sha256(&backup_id) || !is_vscode_sha256(&expected_sha)
        || !is_vscode_sha256(&original_sha)
    {
        return Err("Rollback path, backup ID or SHA-256 values are invalid.".to_string());
    }
    Ok((project, relative, backup_id, expected_sha, original_sha))
}

/// Restores a one-use protected backup only when the file still matches the applied SHA.
pub fn rollback_vscode_file_edit(raw_payload: &str) -> Result<String, String> {
    let (requested_project, relative_path, backup_id, expected_current_sha, requested_original_sha) =
        parse_vscode_file_rollback_request(raw_payload)?;
    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path("vscode", &requested_project, &roots)?;
    let backup_directory = vscode_file_backup_directory(&project)?;
    let backup_path = backup_directory.join(format!("{backup_id}.bak"));
    let manifest_path = backup_directory.join(format!("{backup_id}.json"));
    let manifest_metadata = match fs::symlink_metadata(&manifest_path) {
        Ok(metadata) => metadata,
        Err(_) => {
            let resolved = resolve_vscode_file_path(&project, &relative_path)?;
            let current = read_vscode_file_bounded(&resolved, MAX_VSCODE_FILE_READ_BYTES, "Current file during rollback recovery")?;
            let current_sha = format!("{:x}", Sha256::digest(&current));
            if current_sha == requested_original_sha {
                let response = serde_json::json!({
                    "rollbackVersion": "1.0.0",
                    "adapterId": "vscode",
                    "relativePath": relative_path,
                    "restoredSha256": current_sha,
                    "writePerformed": false,
                    "alreadyRestored": true,
                    "verified": true,
                    "rollbackAvailable": false
                });
                return serde_json::to_string(&response)
                    .map_err(|_| "Already-restored response could not be encoded.".to_string());
            }
            return Err("Protected rollback record was not found and the file does not match the original SHA-256.".to_string());
        }
    };
    if manifest_metadata.file_type().is_symlink() || !manifest_metadata.is_file()
        || manifest_metadata.len() > BACKUP_MANIFEST_MAX_BYTES
    {
        return Err("Protected rollback record is unsafe or exceeds its size limit.".to_string());
    }
    let manifest_bytes = read_vscode_file_bounded(&manifest_path, BACKUP_MANIFEST_MAX_BYTES, "Protected rollback record")?;
    let manifest: serde_json::Value = serde_json::from_slice(&manifest_bytes)
        .map_err(|_| "Protected rollback record is invalid.".to_string())?;
    let object = manifest.as_object()
        .ok_or_else(|| "Protected rollback record is invalid.".to_string())?;
    if object.len() != 8
        || manifest.get("backupVersion").and_then(serde_json::Value::as_str) != Some("1.0.0")
        || manifest.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode")
        || manifest.get("backupId").and_then(serde_json::Value::as_str) != Some(backup_id.as_str())
        || manifest.get("projectPath").and_then(serde_json::Value::as_str) != Some(project.to_string_lossy().as_ref())
        || manifest.get("relativePath").and_then(serde_json::Value::as_str) != Some(relative_path.as_str())
    {
        return Err("Protected rollback record does not match this project and file.".to_string());
    }
    let created_at = manifest.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
        .ok_or_else(|| "Protected rollback record has no valid creation time.".to_string())?;
    if current_unix_time_ms()?.saturating_sub(created_at) > MAX_VSCODE_BACKUP_AGE_MS {
        return Err("This protected backup has expired under the 30-day retention policy.".to_string());
    }
    let base_sha = manifest.get("baseSha256").and_then(serde_json::Value::as_str)
        .filter(|value| is_vscode_sha256(value))
        .ok_or_else(|| "Protected rollback record has an invalid original hash.".to_string())?;
    let applied_sha = manifest.get("replacementSha256").and_then(serde_json::Value::as_str)
        .filter(|value| is_vscode_sha256(value))
        .ok_or_else(|| "Protected rollback record has an invalid applied hash.".to_string())?;
    if applied_sha != expected_current_sha || base_sha != requested_original_sha {
        return Err("Rollback confirmation hashes do not match the original apply operation.".to_string());
    }

    let resolved = resolve_vscode_file_path(&project, &relative_path)?;
    let current = read_vscode_file_bounded(&resolved, MAX_VSCODE_FILE_READ_BYTES, "Current file before rollback")?;
    let current_sha = format!("{:x}", Sha256::digest(&current));
    if current_sha == base_sha {
        let _ = fs::remove_file(&backup_path);
        let _ = fs::remove_file(&manifest_path);
        sync_vscode_directory(&backup_directory, "backup")?;
        let response = serde_json::json!({
            "rollbackVersion": "1.0.0",
            "adapterId": "vscode",
            "relativePath": relative_path,
            "restoredSha256": current_sha,
            "writePerformed": false,
            "alreadyRestored": true,
            "verified": true,
            "rollbackAvailable": false
        });
        return serde_json::to_string(&response)
            .map_err(|_| "Already-restored response could not be encoded.".to_string());
    }
    if current_sha != expected_current_sha {
        return Err("The file changed after apply. Rollback would overwrite newer edits, so it was refused.".to_string());
    }

    let backup_metadata = fs::symlink_metadata(&backup_path)
        .map_err(|_| "Protected backup file was not found or was already used.".to_string())?;
    if backup_metadata.file_type().is_symlink() || !backup_metadata.is_file()
        || backup_metadata.len() > MAX_VSCODE_FILE_READ_BYTES
    {
        return Err("Protected backup file is unsafe or exceeds its size limit.".to_string());
    }
    let original = read_vscode_file_bounded(
        &backup_path,
        MAX_VSCODE_FILE_READ_BYTES,
        "Protected backup file"
    )?;
    if format!("{:x}", Sha256::digest(&original)) != base_sha {
        return Err("Protected backup integrity check failed; rollback was refused.".to_string());
    }
    let original_text = String::from_utf8(original.clone())
        .map_err(|_| "Protected backup is not valid UTF-8; rollback was refused.".to_string())?;
    validate_vscode_text_safety(&original_text, "Protected backup")?;
    let permissions = fs::metadata(&resolved)
        .map_err(|_| "Could not inspect file permissions for rollback.".to_string())?
        .permissions();
    atomic_replace_vscode_file(&project, &relative_path, &resolved, &original, &expected_current_sha, permissions)?;
    let restored = read_vscode_file_bounded(
        &resolved,
        MAX_VSCODE_FILE_READ_BYTES,
        "The restored file during rollback verification"
    ).map_err(|_| "Rollback may have completed but the restored file could not be read within the 16 KiB limit; protected backup was retained.".to_string())?;
    let restored_sha = format!("{:x}", Sha256::digest(&restored));
    if restored_sha != base_sha {
        return Err("Rollback post-write verification failed; protected backup was retained.".to_string());
    }
    let _ = fs::remove_file(&backup_path);
    let _ = fs::remove_file(&manifest_path);
    let response = serde_json::json!({
        "rollbackVersion": "1.0.0",
        "adapterId": "vscode",
        "relativePath": relative_path,
        "restoredSha256": restored_sha,
        "writePerformed": true,
        "alreadyRestored": false,
        "verified": true,
        "rollbackAvailable": false
    });
    serde_json::to_string(&response)
        .map_err(|_| "Rollback completed and was verified, but its response could not be encoded.".to_string())
}


/// Opens a structured {adapterId,path} request. Only owner-approved paths and fixed app arguments are used.
pub fn open_project(raw_payload: &str) -> Result<String, String> {
    if raw_payload.len() > 4_096 {
        return Err("Project request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "Project request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "Project request must be a JSON object.".to_string())?;
    if object.len() != 2 || object.keys().any(|key| key != "adapterId" && key != "path") {
        return Err("Project request must contain only adapterId and path.".to_string());
    }
    let adapter_id = object.get("adapterId").and_then(serde_json::Value::as_str)
        .ok_or_else(|| "Project adapter ID is missing.".to_string())?;
    if adapter_id == "unity" {
        return Err("Unity project launch through Unity Hub is not enabled; use read-only project verification.".to_string());
    }
    let requested_path = object.get("path").and_then(serde_json::Value::as_str)
        .ok_or_else(|| "Project path is missing.".to_string())?;
    let adapter = find_by_id(adapter_id)
        .ok_or_else(|| "Unknown desktop adapter.".to_string())?;

    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path(adapter_id, requested_path, &roots)?;
    if !is_installed(adapter, current_platform()) {
        return Err(format!("{} was not detected as installed on this host.", adapter.display_name));
    }
    launch_project_process(adapter, &project)
        .map(|_| format!("Opened approved project with {}.", adapter.display_name))
        .map_err(|error| format!("Could not open project with {}: {error}", adapter.display_name))
}

/// Opens only an internally constructed Steam protocol URI through the OS handler.
fn open_steam_protocol_uri(uri: &str) -> Result<(), String> {
    if !uri.starts_with("steam://")
        || uri.chars().any(|character| character.is_control() || character.is_whitespace())
    {
        return Err("Steam protocol URI is invalid.".to_string());
    }
    #[cfg(target_os = "windows")]
    let result = Command::new("explorer.exe").arg(uri).spawn();
    #[cfg(target_os = "macos")]
    let result = Command::new("open").arg(uri).spawn();
    #[cfg(target_os = "linux")]
    let result = Command::new("xdg-open").arg(uri).spawn();
    #[cfg(not(any(target_os = "windows", target_os = "macos", target_os = "linux")))]
    let result: Result<Child, std::io::Error> = Err(std::io::Error::new(
        std::io::ErrorKind::Unsupported,
        "Unsupported OS",
    ));
    result.map(|_| ()).map_err(|error| format!("Could not open the Steam URL handler: {error}"))
}

/// Launches a catalog app with no caller-controlled arguments or executable path.
pub fn launch(target: &str) -> Result<String, String> {
    let platform = current_platform();
    let adapter = find_by_target(platform, target)
        .ok_or_else(|| "App target is not in Ritav's supported desktop launch catalog.".to_string())?;
    if adapter.id == "steam" {
        open_steam_protocol_uri("steam://open/games")?;
        return Ok("Opened the Steam client through its registered protocol handler.".to_string());
    }

    #[cfg(target_os = "windows")]
    let result = Command::new(adapter.windows_target).spawn();
    #[cfg(target_os = "macos")]
    let result = Command::new("open").args(["-a", adapter.macos_bundle]).spawn();
    #[cfg(target_os = "linux")]
    let result = Command::new(adapter.linux_target).spawn();
    #[cfg(not(any(target_os = "windows", target_os = "macos", target_os = "linux")))]
    let result: Result<Child, std::io::Error> = Err(std::io::Error::new(
        std::io::ErrorKind::Unsupported,
        "Unsupported OS",
    ));

    result
        .map(|_| format!("Launched {} on the paired desktop host.", adapter.display_name))
        .map_err(|error| format!("Could not launch {}: {error}", adapter.display_name))
}


/// Parses the intentionally narrow host-wide inventory request.

const MAX_VSCODE_BACKUP_ACTION_REQUEST_BYTES: usize = 4 * 1024;

#[derive(Debug)]
struct VerifiedVscodeBackup {
    project: PathBuf,
    backup_directory: PathBuf,
    manifest_path: PathBuf,
    backup_path: PathBuf,
    relative_path: String,
    backup_id: String,
    original_sha256: String,
    applied_sha256: String,
    backup_bytes: Vec<u8>,
}

fn parse_vscode_backup_action_request(
    raw_payload: &str,
) -> Result<(String, String, String, String, String), String> {
    if raw_payload.len() > MAX_VSCODE_BACKUP_ACTION_REQUEST_BYTES {
        return Err("VS Code backup action request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "VS Code backup action request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "VS Code backup action request must be a JSON object.".to_string())?;
    let expected = ["adapterId", "projectPath", "relativePath", "backupId", "originalSha256", "appliedSha256"];
    if object.len() != expected.len() || object.keys().any(|key| !expected.contains(&key.as_str())) {
        return Err("Backup actions accept only adapterId, projectPath, relativePath, backupId, originalSha256 and appliedSha256.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode") {
        return Err("Protected backup actions are currently supported only for VS Code.".to_string());
    }
    let field = |key: &str| -> Result<String, String> {
        object.get(key).and_then(serde_json::Value::as_str)
            .map(str::to_string)
            .ok_or_else(|| format!("Required backup field '{key}' is missing or invalid."))
    };
    let project = field("projectPath")?;
    let relative = field("relativePath")?;
    let backup_id = field("backupId")?;
    let original_sha = field("originalSha256")?;
    let applied_sha = field("appliedSha256")?;
    if project.trim().is_empty()
        || project.len() > 2_048
        || project.chars().any(|character| character.is_control())
        || relative.trim().is_empty()
        || relative.chars().count() > MAX_VSCODE_FILE_READ_PATH_CHARS
        || relative.starts_with('/')
        || relative.ends_with('/')
        || relative.contains('\\')
        || relative.contains(':')
        || relative.chars().any(|character| character.is_control())
        || relative.split('/').any(|part| part.is_empty() || part == "." || part == ".." || part.starts_with('.'))
        || !is_vscode_sha256(&backup_id)
        || !is_vscode_sha256(&original_sha)
        || !is_vscode_sha256(&applied_sha)
    {
        return Err("Backup project path, relative path, ID or SHA-256 values are invalid.".to_string());
    }
    Ok((project, relative, backup_id, original_sha, applied_sha))
}

/// Reopens one selected record from the owner-private store and verifies every binding
/// before export or deletion. No caller-supplied filesystem path is used for the backup files.
fn load_verified_vscode_backup(raw_payload: &str) -> Result<VerifiedVscodeBackup, String> {
    let (requested_project, relative_path, backup_id, requested_original_sha, requested_applied_sha) =
        parse_vscode_backup_action_request(raw_payload)?;
    let roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }
    let project = validate_project_path("vscode", &requested_project, &roots)?;
    let backup_directory = vscode_file_backup_directory(&project)?;
    let manifest_path = backup_directory.join(format!("{backup_id}.json"));
    let backup_path = backup_directory.join(format!("{backup_id}.bak"));

    let manifest_metadata = fs::symlink_metadata(&manifest_path)
        .map_err(|_| "Selected protected backup record was not found.".to_string())?;
    if manifest_metadata.file_type().is_symlink()
        || !manifest_metadata.is_file()
        || manifest_metadata.len() > BACKUP_MANIFEST_MAX_BYTES
    {
        return Err("Selected protected backup record is unsafe or exceeds its size limit.".to_string());
    }
    let manifest_bytes = read_vscode_file_bounded(
        &manifest_path,
        BACKUP_MANIFEST_MAX_BYTES,
        "Protected backup record",
    )?;
    let manifest: serde_json::Value = serde_json::from_slice(&manifest_bytes)
        .map_err(|_| "Selected protected backup record is invalid.".to_string())?;
    let object = manifest.as_object()
        .ok_or_else(|| "Selected protected backup record is invalid.".to_string())?;
    if object.len() != 8
        || manifest.get("backupVersion").and_then(serde_json::Value::as_str) != Some("1.0.0")
        || manifest.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode")
        || manifest.get("backupId").and_then(serde_json::Value::as_str) != Some(backup_id.as_str())
        || manifest.get("projectPath").and_then(serde_json::Value::as_str) != Some(project.to_string_lossy().as_ref())
        || manifest.get("relativePath").and_then(serde_json::Value::as_str) != Some(relative_path.as_str())
    {
        return Err("Selected protected backup does not match this approved project and file.".to_string());
    }
    let created_at = manifest.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
        .ok_or_else(|| "Selected protected backup has no valid creation time.".to_string())?;
    if current_unix_time_ms()?.saturating_sub(created_at) > MAX_VSCODE_BACKUP_AGE_MS {
        return Err("Selected protected backup has expired under the 30-day retention policy.".to_string());
    }
    let original_sha256 = manifest.get("baseSha256").and_then(serde_json::Value::as_str)
        .filter(|value| is_vscode_sha256(value))
        .ok_or_else(|| "Selected protected backup has an invalid original hash.".to_string())?
        .to_string();
    let applied_sha256 = manifest.get("replacementSha256").and_then(serde_json::Value::as_str)
        .filter(|value| is_vscode_sha256(value))
        .ok_or_else(|| "Selected protected backup has an invalid applied hash.".to_string())?
        .to_string();
    if original_sha256 != requested_original_sha || applied_sha256 != requested_applied_sha {
        return Err("Selected backup hashes do not match the displayed record.".to_string());
    }

    let backup_metadata = fs::symlink_metadata(&backup_path)
        .map_err(|_| "Selected protected backup data file was not found.".to_string())?;
    if backup_metadata.file_type().is_symlink()
        || !backup_metadata.is_file()
        || backup_metadata.len() > MAX_VSCODE_FILE_READ_BYTES
    {
        return Err("Selected protected backup data file is unsafe or exceeds its size limit.".to_string());
    }
    let backup_bytes = read_vscode_file_bounded(
        &backup_path,
        MAX_VSCODE_FILE_READ_BYTES,
        "Protected backup file",
    )?;
    if format!("{:x}", Sha256::digest(&backup_bytes)) != original_sha256 {
        return Err("Selected protected backup failed its original SHA-256 integrity check.".to_string());
    }

    Ok(VerifiedVscodeBackup {
        project,
        backup_directory,
        manifest_path,
        backup_path,
        relative_path,
        backup_id,
        original_sha256,
        applied_sha256,
        backup_bytes,
    })
}

/// Exports one integrity-checked UTF-8 backup only after an explicit controller action.
/// The response is transient and is never written to the host audit log.
pub fn export_vscode_file_backup(raw_payload: &str) -> Result<String, String> {
    let verified = load_verified_vscode_backup(raw_payload)?;
    let content = String::from_utf8(verified.backup_bytes)
        .map_err(|_| "Protected backup is not valid UTF-8 text; export was refused.".to_string())?;
    validate_vscode_text_safety(&content, "Protected backup export")?;
    serde_json::to_string(&serde_json::json!({
        "backupExportVersion": "1.0.0",
        "adapterId": "vscode",
        "backupId": verified.backup_id,
        "projectPath": verified.project.to_string_lossy(),
        "relativePath": verified.relative_path,
        "originalSha256": verified.original_sha256,
        "appliedSha256": verified.applied_sha256,
        "contentBytes": content.as_bytes().len(),
        "content": content
    })).map_err(|_| "Could not encode the verified backup export.".to_string())
}

/// Permanently removes exactly one selected backup after verifying its manifest and bytes.
/// The manifest is removed first; an interrupted data-file cleanup leaves only an inaccessible
/// orphan in the owner-private store, which the existing retention cleanup removes.
pub fn delete_vscode_file_backup(raw_payload: &str) -> Result<String, String> {
    let verified = load_verified_vscode_backup(raw_payload)?;
    fs::remove_file(&verified.manifest_path)
        .map_err(|_| "Could not remove the selected protected backup record.".to_string())?;
    let backup_file_removed = fs::remove_file(&verified.backup_path).is_ok();
    sync_vscode_directory(&verified.backup_directory, "backup")?;
    serde_json::to_string(&serde_json::json!({
        "backupDeleteVersion": "1.0.0",
        "adapterId": "vscode",
        "backupId": verified.backup_id,
        "projectPath": verified.project.to_string_lossy(),
        "relativePath": verified.relative_path,
        "originalSha256": verified.original_sha256,
        "appliedSha256": verified.applied_sha256,
        "deleted": true,
        "backupFileRemoved": backup_file_removed
    })).map_err(|_| "Backup was deleted, but the confirmation response could not be encoded.".to_string())
}

fn parse_vscode_backup_inventory_request(raw_payload: &str) -> Result<(), String> {
    if raw_payload.len() > MAX_VSCODE_BACKUP_LIST_REQUEST_BYTES {
        return Err("VS Code backup-inventory request exceeds the size limit.".to_string());
    }
    let payload: serde_json::Value = serde_json::from_str(raw_payload)
        .map_err(|_| "VS Code backup-inventory request must be valid JSON.".to_string())?;
    let object = payload.as_object()
        .ok_or_else(|| "VS Code backup-inventory request must be a JSON object.".to_string())?;
    if object.len() != 1 || object.keys().any(|key| key != "adapterId") {
        return Err("Backup inventory accepts only adapterId.".to_string());
    }
    if object.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode") {
        return Err("Backup inventory is currently supported only for VS Code.".to_string());
    }
    Ok(())
}

/// A manifest is visible only when its recorded project still resolves to an existing
/// canonical directory beneath one of the desktop owner's canonical approved roots.
fn canonical_approved_vscode_project(raw_project: &str, roots: &[PathBuf]) -> Option<PathBuf> {
    if raw_project.trim().is_empty()
        || raw_project.len() > 2_048
        || raw_project.chars().any(|character| character.is_control())
    {
        return None;
    }
    let requested = Path::new(raw_project);
    if !requested.is_absolute() {
        return None;
    }
    let canonical = fs::canonicalize(requested).ok()?;
    if canonical.to_string_lossy().as_ref() != raw_project {
        return None;
    }
    if !fs::metadata(&canonical).ok()?.is_dir() {
        return None;
    }
    roots.iter().any(|root| canonical.starts_with(root)).then_some(canonical)
}

/// Discovers protected VS Code backups across all approved, still-existing project roots.
/// The response is metadata only. Backup file bytes remain on the paired desktop host.
pub fn list_vscode_file_backups_for_approved_roots(raw_payload: &str) -> Result<String, String> {
    parse_vscode_backup_inventory_request(raw_payload)?;
    let configured_roots = env::var_os("RITAV_ALLOWED_PROJECT_ROOTS")
        .map(|value| env::split_paths(&value).collect::<Vec<_>>())
        .unwrap_or_default();
    if configured_roots.is_empty() {
        return Err("Desktop owner has not configured RITAV_ALLOWED_PROJECT_ROOTS.".to_string());
    }

    let mut roots: Vec<PathBuf> = Vec::new();
    for configured in configured_roots {
        if !configured.is_absolute() {
            return Err("Every RITAV_ALLOWED_PROJECT_ROOTS entry must be an absolute path.".to_string());
        }
        let canonical = fs::canonicalize(&configured)
            .map_err(|_| "An approved project root does not exist or cannot be resolved.".to_string())?;
        if !fs::metadata(&canonical).map_err(|_| "An approved project root cannot be inspected.".to_string())?.is_dir() {
            return Err("Every approved project root must be a directory.".to_string());
        }
        if !roots.contains(&canonical) {
            roots.push(canonical);
        }
    }
    if roots.is_empty() {
        return Err("No valid approved project roots are configured.".to_string());
    }

    // The backup store is shared by all project roots. It must remain outside every
    // approved root so it can never be mistaken for a workspace or exposed to an editor.
    let backup_directory = vscode_file_backup_directory(&roots[0])?;
    if roots.iter().any(|root| backup_directory.starts_with(root) || root.starts_with(&backup_directory)) {
        return Err("Protected backup storage overlaps an approved project root.".to_string());
    }

    let now_ms = current_unix_time_ms()?;
    let mut scanned = 0usize;
    let mut items: Vec<serde_json::Value> = Vec::new();
    for entry in fs::read_dir(&backup_directory)
        .map_err(|_| "Could not enumerate the protected backup directory.".to_string())?
    {
        scanned += 1;
        if scanned > MAX_VSCODE_BACKUP_SCAN_ENTRIES {
            return Err("Protected backup directory has too many entries to inventory safely.".to_string());
        }
        let entry = entry.map_err(|_| "Could not inspect a protected backup entry.".to_string())?;
        let path = entry.path();
        let Some(file_name) = entry.file_name().to_str().map(str::to_string) else { continue; };
        let Some((backup_id, extension)) = file_name.rsplit_once('.') else { continue; };
        if extension != "json" { continue; }
        if !is_vscode_sha256(backup_id) {
            return Err("Protected backup directory contains an unexpected manifest filename.".to_string());
        }
        let manifest_metadata = fs::symlink_metadata(&path)
            .map_err(|_| "Could not inspect a protected rollback record.".to_string())?;
        if manifest_metadata.file_type().is_symlink() || !manifest_metadata.is_file()
            || manifest_metadata.len() > BACKUP_MANIFEST_MAX_BYTES
        {
            return Err("A protected rollback record is unsafe or exceeds its size limit.".to_string());
        }
        let manifest_bytes = read_vscode_file_bounded(
            &path,
            BACKUP_MANIFEST_MAX_BYTES,
            "Protected rollback record"
        )?;
        let manifest: serde_json::Value = serde_json::from_slice(&manifest_bytes)
            .map_err(|_| "A protected rollback record is invalid.".to_string())?;
        let manifest_object = manifest.as_object()
            .ok_or_else(|| "A protected rollback record is invalid.".to_string())?;
        if manifest_object.len() != 8
            || manifest.get("backupVersion").and_then(serde_json::Value::as_str) != Some("1.0.0")
            || manifest.get("adapterId").and_then(serde_json::Value::as_str) != Some("vscode")
            || manifest.get("backupId").and_then(serde_json::Value::as_str) != Some(backup_id)
        {
            return Err("A protected rollback record does not match its filename.".to_string());
        }

        let Some(project_path) = manifest.get("projectPath").and_then(serde_json::Value::as_str) else {
            continue;
        };
        let Some(project) = canonical_approved_vscode_project(project_path, &roots) else {
            // Never disclose a stored path after it has moved, disappeared, or fallen
            // outside the desktop owner's current approved-root configuration.
            continue;
        };

        let created_at = manifest.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
            .ok_or_else(|| "A protected rollback record has an invalid creation timestamp.".to_string())?;
        if now_ms.saturating_sub(created_at) > MAX_VSCODE_BACKUP_AGE_MS {
            continue;
        }
        let relative_path = manifest.get("relativePath").and_then(serde_json::Value::as_str)
            .filter(|value| {
                !value.trim().is_empty()
                    && value.len() <= 512
                    && !value.chars().any(|character| character.is_control())
                    && !value.starts_with('/')
                    && !value.contains('\\')
                    && !value.contains("//")
                    && value.split('/').all(|part| part != "." && part != ".." && !part.starts_with('.'))
            })
            .ok_or_else(|| "A protected rollback record has an unsafe relative path.".to_string())?;
        let base_sha = manifest.get("baseSha256").and_then(serde_json::Value::as_str)
            .filter(|value| is_vscode_sha256(value))
            .ok_or_else(|| "A protected rollback record has an invalid original hash.".to_string())?;
        let replacement_sha = manifest.get("replacementSha256").and_then(serde_json::Value::as_str)
            .filter(|value| is_vscode_sha256(value))
            .ok_or_else(|| "A protected rollback record has an invalid applied hash.".to_string())?;

        let backup_path = backup_directory.join(format!("{backup_id}.bak"));
        let backup_metadata = fs::symlink_metadata(&backup_path)
            .map_err(|_| "A protected backup data file is missing.".to_string())?;
        if backup_metadata.file_type().is_symlink() || !backup_metadata.is_file()
            || backup_metadata.len() > MAX_VSCODE_FILE_READ_BYTES
        {
            return Err("A protected backup data file is unsafe or exceeds its size limit.".to_string());
        }
        let backup_bytes = read_vscode_file_bounded(
            &backup_path,
            MAX_VSCODE_FILE_READ_BYTES,
            "Protected backup file"
        )?;
        if format!("{:x}", Sha256::digest(&backup_bytes)) != base_sha {
            return Err("A protected backup failed its original SHA-256 integrity check.".to_string());
        }

        let current_status = match resolve_vscode_file_path(&project, relative_path) {
            Ok(file) => match read_vscode_file_bounded(&file, MAX_VSCODE_FILE_READ_BYTES, "Current project file") {
                Ok(bytes) if format!("{:x}", Sha256::digest(&bytes)) == replacement_sha => "ready",
                Ok(_) => "changed",
                Err(_) => "missing-or-unreadable",
            },
            Err(_) => "missing-or-unreadable",
        };
        items.push(serde_json::json!({
            "backupId": backup_id,
            "projectPath": project.to_string_lossy(),
            "relativePath": relative_path,
            "baseSha256": base_sha,
            "replacementSha256": replacement_sha,
            "createdAtUnixMs": created_at,
            "canRollback": current_status == "ready",
            "status": current_status
        }));
        if items.len() > MAX_VSCODE_BACKUP_RECORDS {
            return Err("Protected backup inventory exceeds the maximum record count.".to_string());
        }
    }

    items.sort_by(|left, right| {
        right.get("createdAtUnixMs").and_then(serde_json::Value::as_u64)
            .unwrap_or(0)
            .cmp(&left.get("createdAtUnixMs").and_then(serde_json::Value::as_u64).unwrap_or(0))
    });
    serde_json::to_string(&serde_json::json!({
        "backupListVersion": "1.0.0",
        "scope": "approved-roots",
        "adapterId": "vscode",
        "count": items.len(),
        "items": items
    })).map_err(|_| "Could not encode the approved-root backup inventory.".to_string())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn vscode_backup_inventory_request_rejects_wrong_adapter_extra_fields_and_oversized_payloads() {
        assert!(parse_vscode_backup_inventory_request(r#"{"adapterId":"blender"}"#).is_err());
        assert!(parse_vscode_backup_inventory_request(r#"{"adapterId":"vscode","projectPath":"/tmp/project"}"#).is_err());
        assert!(parse_vscode_backup_inventory_request(r#"{"adapterId":"vscode","allProjects":true}"#).is_err());
        assert!(parse_vscode_backup_inventory_request(&" ".repeat(MAX_VSCODE_BACKUP_LIST_REQUEST_BYTES + 1)).is_err());
        assert!(parse_vscode_backup_inventory_request(r#"{"adapterId":"vscode"}"#).is_ok());
    }

    #[test]
    fn vscode_backup_action_parser_requires_exact_fields_and_safe_relative_paths() {
        let hash = "a".repeat(64);
        let valid = format!(
            r#"{{"adapterId":"vscode","projectPath":"/tmp/project","relativePath":"src/main.rs","backupId":"{hash}","originalSha256":"{hash}","appliedSha256":"{hash}"}}"#
        );
        assert!(parse_vscode_backup_action_request(&valid).is_ok());

        let extra_field = format!(
            r#"{{"adapterId":"vscode","projectPath":"/tmp/project","relativePath":"src/main.rs","backupId":"{hash}","originalSha256":"{hash}","appliedSha256":"{hash}","extra":true}}"#
        );
        assert!(parse_vscode_backup_action_request(&extra_field).is_err());

        let traversal = format!(
            r#"{{"adapterId":"vscode","projectPath":"/tmp/project","relativePath":"../secrets.txt","backupId":"{hash}","originalSha256":"{hash}","appliedSha256":"{hash}"}}"#
        );
        assert!(parse_vscode_backup_action_request(&traversal).is_err());

        let wrong_adapter = valid.replace(r#""adapterId":"vscode""#, r#""adapterId":"blender""#);
        assert!(parse_vscode_backup_action_request(&wrong_adapter).is_err());

        assert!(parse_vscode_backup_action_request(
            &" ".repeat(MAX_VSCODE_BACKUP_ACTION_REQUEST_BYTES + 1)
        ).is_err());
    }

    #[test]
    fn vscode_backup_inventory_only_accepts_existing_projects_inside_approved_roots() {
        let root = temp_root("vscode-inventory-approved");
        let project = root.join("project");
        fs::create_dir_all(&project).unwrap();
        let outside_root = temp_root("vscode-inventory-outside");
        let outside = outside_root.join("project");
        fs::create_dir_all(&outside).unwrap();
        let canonical_root = fs::canonicalize(&root).unwrap();
        let canonical_project = fs::canonicalize(&project).unwrap();
        assert_eq!(
            canonical_approved_vscode_project(canonical_project.to_str().unwrap(), &[canonical_root.clone()]),
            Some(canonical_project)
        );
        assert!(canonical_approved_vscode_project(outside.to_str().unwrap(), &[canonical_root.clone()]).is_none());
        assert!(canonical_approved_vscode_project("/not/a/real/project", &[canonical_root]).is_none());
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside_root);
    }


    use std::time::{SystemTime, UNIX_EPOCH};

    fn temp_root(label: &str) -> PathBuf {
        let nonce = SystemTime::now().duration_since(UNIX_EPOCH).unwrap().as_nanos();
        let root = env::temp_dir().join(format!("ritav-project-{label}-{}-{nonce}", std::process::id()));
        fs::create_dir_all(&root).unwrap();
        root
    }

    #[test]
    fn catalog_resolves_supported_targets_per_platform() {
        assert_eq!(find_by_target(HostPlatform::Windows, "Code.exe").unwrap().id, "vscode");
        assert_eq!(find_by_target(HostPlatform::MacOs, "Visual Studio Code").unwrap().id, "vscode");
        assert_eq!(find_by_target(HostPlatform::Linux, "code").unwrap().id, "vscode");
        assert_eq!(find_by_target(HostPlatform::Windows, "Unity Hub.exe").unwrap().id, "unity");
        assert_eq!(find_by_target(HostPlatform::Linux, "godot").unwrap().id, "godot");
        assert_eq!(find_by_target(HostPlatform::Windows, "pycharm64.exe").unwrap().id, "pycharm");
        assert_eq!(find_by_target(HostPlatform::MacOs, "WebStorm").unwrap().id, "webstorm");
        assert_eq!(find_by_target(HostPlatform::Linux, "rider").unwrap().id, "rider");
        assert_eq!(find_by_target(HostPlatform::Windows, "inkscape.exe").unwrap().id, "inkscape");
        assert_eq!(find_by_target(HostPlatform::MacOs, "Audacity").unwrap().id, "audacity");
        assert_eq!(find_by_target(HostPlatform::Linux, "obs").unwrap().id, "obs-studio");
        assert_eq!(find_by_target(HostPlatform::Windows, "Postman.exe").unwrap().id, "postman");
        assert_eq!(find_by_target(HostPlatform::MacOs, "Insomnia").unwrap().id, "insomnia");
    }

    #[test]
    fn arbitrary_app_paths_and_shell_payloads_are_rejected() {
        assert!(find_by_target(HostPlatform::Windows, r"C:\Temp\payload.exe").is_none());
        assert!(find_by_target(HostPlatform::Linux, "/tmp/payload").is_none());
        assert!(find_by_target(HostPlatform::Linux, "code; touch /tmp/pwned").is_none());
        assert!(find_by_target(HostPlatform::MacOs, "").is_none());
    }

    #[test]
    fn unknown_app_names_are_rejected() {
        assert!(find_by_target(HostPlatform::Windows, "powershell.exe").is_none());
        assert!(find_by_target(HostPlatform::MacOs, "Terminal").is_none());
        assert!(find_by_target(HostPlatform::Linux, "bash").is_none());
    }

    #[test]
    fn project_launch_arguments_use_editor_specific_safe_flags() {
        let path = Path::new("/safe/projects/sample");
        let vscode = project_launch_arguments("vscode", path);
        assert_eq!(vscode[0], OsString::from("--new-window"));
        assert_eq!(vscode[1].as_os_str(), path.as_os_str());

        let godot = project_launch_arguments("godot", path);
        assert_eq!(godot[0], OsString::from("--editor"));
        assert_eq!(godot[1], OsString::from("--path"));
        assert_eq!(godot[2].as_os_str(), path.as_os_str());

        let unreal = project_launch_arguments("unreal", Path::new("/safe/projects/Game.uproject"));
        assert_eq!(unreal, vec![OsString::from("/safe/projects/Game.uproject")]);
    }

    #[test]
    fn project_path_must_be_inside_an_approved_canonical_root() {
        let root = temp_root("allowed");
        let project = root.join("sample");
        fs::create_dir_all(&project).unwrap();
        let outside = temp_root("outside").join("other");
        fs::create_dir_all(&outside).unwrap();

        assert_eq!(
            validate_project_path("vscode", project.to_str().unwrap(), &[root.clone()]).unwrap(),
            fs::canonicalize(&project).unwrap()
        );
        assert!(validate_project_path("vscode", outside.to_str().unwrap(), &[root.clone()]).is_err());
        assert!(validate_project_path("vscode", project.to_str().unwrap(), &[]).is_err());

        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside.parent().unwrap());
    }

    #[test]
    fn project_adapter_rejects_wrong_extensions_and_unknown_adapters() {
        let root = temp_root("types");
        let valid = root.join("design.blend");
        let invalid = root.join("design.txt");
        let svg = root.join("vector.svg");
        let audio = root.join("session.aup3");
        fs::write(&valid, b"blend").unwrap();
        fs::write(&invalid, b"text").unwrap();
        fs::write(&svg, b"<svg></svg>").unwrap();
        fs::write(&audio, b"audacity").unwrap();

        assert!(validate_project_path("blender", valid.to_str().unwrap(), &[root.clone()]).is_ok());
        assert!(validate_project_path("blender", invalid.to_str().unwrap(), &[root.clone()]).is_err());
        assert!(validate_project_path("inkscape", svg.to_str().unwrap(), &[root.clone()]).is_ok());
        assert!(validate_project_path("audacity", audio.to_str().unwrap(), &[root.clone()]).is_ok());
        assert!(validate_project_path("inkscape", invalid.to_str().unwrap(), &[root.clone()]).is_err());
        assert!(validate_project_path("obs-studio", valid.to_str().unwrap(), &[root.clone()]).is_err());
        assert!(validate_project_path("steam", valid.to_str().unwrap(), &[root.clone()]).is_err());
        assert!(validate_project_path("missing", valid.to_str().unwrap(), &[root.clone()]).is_err());
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn node_package_manifest_inspector_checks_json_and_fixed_framework_names_without_returning_values() {
        let root = temp_root("node-manifest");
        let project = root.join("workspace");
        fs::create_dir_all(project.join("packages/app")).unwrap();
        fs::write(
            project.join("packages/app/package.json"),
            br#"{"name":"private-internal-project-name","version":"9.9.9","scripts":{"build":"echo PRIVATE_SCRIPT_BODY"},"dependencies":{"react":"^18","next":"^14","vite":"^5","private-package":"1"}}"#
        ).unwrap();

        let files = collect_vscode_workspace_metadata(&project).unwrap().0;
        let summary = inspect_node_package_manifests(&project, &files).unwrap();
        assert!(summary.contains("valid JSON"));
        assert!(summary.contains("React"));
        assert!(summary.contains("Next.js"));
        assert!(summary.contains("Vite"));
        assert!(summary.contains("4 dependency name(s)"));
        assert!(summary.contains("1 script entry(s)"));
        assert!(!summary.contains("private-internal-project-name"));
        assert!(!summary.contains("PRIVATE_SCRIPT_BODY"));
        assert!(!summary.contains("9.9.9"));
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn node_package_manifest_inspector_rejects_malformed_sections_and_oversized_files() {
        let root = temp_root("node-manifest-bounds");
        let project = root.join("workspace");
        fs::create_dir_all(&project).unwrap();
        let malformed = project.join("package.json");
        fs::write(&malformed, br#"{"dependencies":["not-an-object"]}"#).unwrap();
        let files = vec![("package.json".to_string(), fs::metadata(&malformed).unwrap().len())];
        let summary = inspect_node_package_manifests(&project, &files).unwrap();
        assert!(summary.contains("unexpected shape"));

        fs::write(&malformed, vec![b'a'; MAX_VSCODE_FILE_READ_BYTES as usize + 1]).unwrap();
        let files = vec![("package.json".to_string(), fs::metadata(&malformed).unwrap().len())];
        let oversized = inspect_node_package_manifests(&project, &files).unwrap();
        assert!(oversized.contains("over the 16 KiB manifest limit"));
        let _ = fs::remove_dir_all(root);
    }

    #[cfg(unix)]
    #[test]
    fn node_package_manifest_inspector_rejects_symlink_paths() {
        use std::os::unix::fs::symlink;
        let root = temp_root("node-manifest-symlink");
        let project = root.join("workspace");
        let outside = temp_root("node-manifest-symlink-outside");
        fs::create_dir_all(&project).unwrap();
        fs::write(outside.join("package.json"), br#"{"dependencies":{"react":"18"}}"#).unwrap();
        symlink(outside.join("package.json"), project.join("package.json")).unwrap();

        let files = vec![("package.json".to_string(), fs::metadata(outside.join("package.json")).unwrap().len())];
        let summary = inspect_node_package_manifests(&project, &files).unwrap();
        assert!(summary.contains("path failed safe resolution"));
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside);
    }

    #[test]
    fn python_requirements_inspector_recognizes_fixed_framework_names_without_returning_versions_or_private_names() {
        let root = temp_root("python-requirements");
        let project = root.join("workspace");
        fs::create_dir_all(&project).unwrap();
        fs::write(
            project.join("requirements.txt"),
            b"# pinned environment\nDjango==5.0.1\nfastapi[standard]>=0.100\nscikit_learn~=1.4\nprivate-internal-package==99.8\npytest>=8\n"
        ).unwrap();
        let files = collect_vscode_workspace_metadata(&project).unwrap().0;
        let summary = inspect_python_requirements_files(&project, &files).unwrap();
        assert!(summary.contains("Django"));
        assert!(summary.contains("FastAPI"));
        assert!(summary.contains("scikit-learn"));
        assert!(summary.contains("pytest"));
        assert!(summary.contains("5 package declaration(s) recognized"));
        assert!(!summary.contains("private-internal-package"));
        assert!(!summary.contains("5.0.1"));
        assert!(!summary.contains("99.8"));
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn python_requirements_parser_ignores_options_urls_and_local_paths() {
        assert_eq!(parse_python_requirement_name("Django==5.0"), Some("django".to_string()));
        assert_eq!(parse_python_requirement_name("fastapi[standard]>=0.100"), Some("fastapi".to_string()));
        assert_eq!(parse_python_requirement_name("scikit_learn~=1.4"), Some("scikit-learn".to_string()));
        assert_eq!(parse_python_requirement_name("--index-url=https://packages.invalid/simple"), None);
        assert_eq!(parse_python_requirement_name("git+https://example.invalid/repo.git"), None);
        assert_eq!(parse_python_requirement_name("https://example.invalid/package.whl"), None);
        assert_eq!(parse_python_requirement_name("private-package @ https://example.invalid/private.whl"), None);
        assert_eq!(parse_python_requirement_name("../local-package"), None);
        assert_eq!(parse_python_requirement_name("-r other.txt"), None);
    }

    #[test]
    fn python_requirements_inspector_rejects_oversized_and_symlink_files() {
        let root = temp_root("python-requirements-bounds");
        let project = root.join("workspace");
        fs::create_dir_all(&project).unwrap();
        let path = project.join("requirements.txt");
        fs::write(&path, vec![b'a'; MAX_VSCODE_FILE_READ_BYTES as usize + 1]).unwrap();
        let files = vec![("requirements.txt".to_string(), fs::metadata(&path).unwrap().len())];
        let oversized = inspect_python_requirements_files(&project, &files).unwrap();
        assert!(oversized.contains("over the 16 KiB file limit"));

        #[cfg(unix)]
        {
            use std::os::unix::fs::symlink;
            let outside = temp_root("python-requirements-outside");
            fs::write(outside.join("requirements.txt"), b"Django==5.0\n").unwrap();
            fs::remove_file(&path).unwrap();
            symlink(outside.join("requirements.txt"), &path).unwrap();
            let files = vec![("requirements.txt".to_string(), fs::metadata(outside.join("requirements.txt")).unwrap().len())];
            let symlink_summary = inspect_python_requirements_files(&project, &files).unwrap();
            assert!(symlink_summary.contains("path failed safe resolution"));
            let _ = fs::remove_dir_all(outside);
        }
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn pyproject_inspector_reads_pep621_dependency_arrays_without_exposing_names_or_versions() {
        let root = temp_root("pyproject-pep621");
        let project = root.join("workspace");
        fs::create_dir_all(&project).unwrap();
        fs::write(
            project.join("pyproject.toml"),
            "[build-system]\nrequires = [\"setuptools>=68\"]\n[project]\nname = \"private-internal-app\"\ndependencies = [\n  \"Django>=5.0\",\n  'fastapi[standard]>=0.110',\n]\n[project.optional-dependencies]\ntest = [\"pytest>=8\", \"private-internal-package==99.8\"]\n"
        ).unwrap();
        let files = collect_vscode_workspace_metadata(&project).unwrap().0;
        let summary = inspect_pyproject_files(&project, &files).unwrap();
        assert!(summary.contains("Django"));
        assert!(summary.contains("FastAPI"));
        assert!(summary.contains("pytest"));
        assert!(summary.contains("4 PEP 621 dependency declaration(s)"));
        assert!(!summary.contains("private-internal-app"));
        assert!(!summary.contains("private-internal-package"));
        assert!(!summary.contains("99.8"));
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn pyproject_dependency_parser_rejects_non_string_arrays_and_duplicate_project_dependencies() {
        assert!(parse_pep621_dependency_arrays("[project]\ndependencies = [{ include = \"secret\" }]\n").is_err());
        assert!(parse_pep621_dependency_arrays("[project]\ndependencies = [\"Django\"]\ndependencies = [\"Flask\"]\n").is_err());
        assert!(parse_pep621_dependency_arrays("[project]\ndependencies = [\"Django\" \"Flask\"]\n").is_err());
        assert_eq!(parse_pep621_dependency_arrays("[project]\ndependencies = [\"Django\"] # allowed comment\n").unwrap().1, 1);
        assert_eq!(
            parse_pep621_dependency_arrays("[project]\ndependencies = [\"Django>=5\"]\n").unwrap().1,
            1
        );
    }

    #[test]
    fn pyproject_inspector_skips_oversized_and_symlinked_manifests() {
        let root = temp_root("pyproject-bounds");
        let project = root.join("workspace");
        let outside = temp_root("pyproject-outside");
        fs::create_dir_all(&project).unwrap();
        let manifest = project.join("pyproject.toml");
        fs::write(&manifest, vec![b'a'; MAX_VSCODE_FILE_READ_BYTES as usize + 1]).unwrap();
        let files = vec![("pyproject.toml".to_string(), fs::metadata(&manifest).unwrap().len())];
        assert!(inspect_pyproject_files(&project, &files).unwrap().contains("over the 16 KiB file limit"));
        #[cfg(unix)]
        {
            use std::os::unix::fs::symlink;
            fs::write(outside.join("pyproject.toml"), "[project]\ndependencies = [\"Django\"]\n").unwrap();
            fs::remove_file(&manifest).unwrap();
            symlink(outside.join("pyproject.toml"), &manifest).unwrap();
            let files = vec![("pyproject.toml".to_string(), fs::metadata(outside.join("pyproject.toml")).unwrap().len())];
            assert!(inspect_pyproject_files(&project, &files).unwrap().contains("path failed safe resolution"));
        }
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside);
    }

    #[test]
    fn go_mod_parser_recognizes_module_and_require_blocks_without_returning_paths_or_versions() {
        let content = "module example.invalid/private/app\n\ngo 1.23.0\nrequire (\n\tgithub.com/gin-gonic/gin v1.10.0\n\tgoogle.golang.org/grpc v1.68.0 // indirect\n\tgorm.io/gorm v1.25.0\n)\nrequire github.com/stretchr/testify v1.9.0\n";
        let (has_module, count, recognized) = parse_go_module_requirements(content).unwrap();
        assert!(has_module);
        assert_eq!(count, 4);
        assert!(recognized.contains("Gin"));
        assert!(recognized.contains("gRPC"));
        assert!(recognized.contains("GORM"));
        assert!(recognized.contains("Testify"));
    }

    #[test]
    fn go_mod_parser_rejects_malformed_require_declarations_and_unclosed_blocks() {
        assert!(parse_go_module_requirements("module example.invalid/app\nrequire (\ngithub.com/gin-gonic/gin\n").is_err());
        assert!(parse_go_module_requirements("module example.invalid/app\nrequire github.com/gin-gonic/gin latest\n").is_err());
        assert!(parse_go_module_requirements("module example.invalid/app\nrequire (\ngithub.com/gin-gonic/gin v1.2.3\n").is_err());
        assert!(parse_go_module_requirements("module example.invalid/app\nrequire github.com/gin-gonic/gin v1.2.3 github.com/labstack/echo v4.0.0\n").is_err());
    }

    #[test]
    fn go_mod_inspector_withholds_private_module_paths_and_versions() {
        let root = temp_root("go-mod-private");
        let project = root.join("workspace");
        fs::create_dir_all(&project).unwrap();
        fs::write(
            project.join("go.mod"),
            "module corp.internal/private/service\nrequire github.com/gofiber/fiber/v2 v2.52.0\n"
        ).unwrap();
        let files = collect_vscode_workspace_metadata(&project).unwrap().0;
        assert!(files.iter().any(|(path, _)| path == "go.mod"));
        let summary = inspect_go_mod_files(&project, &files).unwrap();
        assert!(summary.contains("Fiber"));
        assert!(summary.contains("module directive present"));
        assert!(!summary.contains("corp.internal"));
        assert!(!summary.contains("private/service"));
        assert!(!summary.contains("v2.52.0"));
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn go_mod_inspector_rejects_oversized_and_symlinked_manifests() {
        let root = temp_root("go-mod-bounds");
        let project = root.join("workspace");
        let outside = temp_root("go-mod-outside");
        fs::create_dir_all(&project).unwrap();
        let manifest = project.join("go.mod");
        fs::write(&manifest, vec![b'a'; MAX_VSCODE_FILE_READ_BYTES as usize + 1]).unwrap();
        let files = vec![("go.mod".to_string(), fs::metadata(&manifest).unwrap().len())];
        assert!(inspect_go_mod_files(&project, &files).unwrap().contains("over the 16 KiB file limit"));
        #[cfg(unix)]
        {
            use std::os::unix::fs::symlink;
            fs::write(outside.join("go.mod"), "module example.invalid/app\n").unwrap();
            fs::remove_file(&manifest).unwrap();
            symlink(outside.join("go.mod"), &manifest).unwrap();
            let files = vec![("go.mod".to_string(), fs::metadata(outside.join("go.mod")).unwrap().len())];
            assert!(inspect_go_mod_files(&project, &files).unwrap().contains("path failed safe resolution"));
        }
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside);
    }

    #[test]
    fn cargo_manifest_parser_recognizes_root_dependency_tables_and_allowlisted_crates() {
        let content = "[package]\nname = \"private-app\"\n[dependencies]\ntokio = \"1.38\"\nserde = { version = \"1.0\", features = [\"derive\", \"rc\"] }\nmy_json = { package = \"serde_json\", version = \"1.0\" }\n[dev-dependencies]\nprost-build = \"0.13\"\n[build-dependencies]\ncc = \"1.0\"\n[target.'cfg(windows)'.dependencies]\nwindows = \"0.56\"\n";
        let (count, names) = parse_cargo_manifest_dependencies(content).unwrap();
        assert_eq!(count, 5); assert!(names.contains("tokio")); assert!(names.contains("serde"));
        assert!(names.contains("serde-json")); assert!(names.contains("prost-build")); assert!(!names.contains("windows"));
    }
    #[test]
    fn cargo_manifest_parser_rejects_malformed_inline_tables_and_duplicate_versions() {
        assert!(parse_cargo_manifest_dependencies("[dependencies]\ntokio = { version = \"1.0\", version = \"2.0\" }\n").is_err());
        assert!(parse_cargo_manifest_dependencies("[dependencies]\ntokio = { version = \"1.0\", features = [\"full\" }\n").is_err());
        assert!(parse_cargo_manifest_dependencies("[dependencies]\ntokio = { version = \"1.0\", bad key = true }\n").is_err());
        assert!(parse_cargo_manifest_dependencies(&format!("[dependencies]\ntokio = \"1\"\n{}", "x\n".repeat(512))).is_err());
    }
    #[test]
    fn cargo_manifest_inspector_withholds_private_crate_names_and_versions() {
        let root=temp_root("cargo-manifest-private");let project=root.join("workspace");fs::create_dir_all(&project).unwrap();
        fs::write(project.join("Cargo.toml"),"[package]\nname = \"private-app\"\n[dependencies]\nprivate-acme-crate = \"3.4.5\"\ntokio = \"1.42.0\"\n").unwrap();
        let files=collect_vscode_workspace_metadata(&project).unwrap().0;assert!(files.iter().any(|(path,_)|path=="Cargo.toml"));
        let summary=inspect_cargo_manifests(&project,&files).unwrap();assert!(summary.contains("Tokio"));
        assert!(!summary.contains("private-acme-crate"));assert!(!summary.contains("3.4.5"));assert!(!summary.contains("1.42.0"));
        let _=fs::remove_dir_all(root);
    }
    #[test]
    fn cargo_manifest_inspector_rejects_oversized_and_symlinked_manifests() {
        let root=temp_root("cargo-manifest-bounds");let project=root.join("workspace");let outside=temp_root("cargo-manifest-outside");fs::create_dir_all(&project).unwrap();
        let manifest=project.join("Cargo.toml");fs::write(&manifest,vec![b'a';MAX_VSCODE_FILE_READ_BYTES as usize+1]).unwrap();
        let files=vec![("Cargo.toml".to_string(),fs::metadata(&manifest).unwrap().len())];
        assert!(inspect_cargo_manifests(&project,&files).unwrap().contains("over the 16 KiB file limit"));
        #[cfg(unix)]{use std::os::unix::fs::symlink;fs::write(outside.join("Cargo.toml"),"[dependencies]\ntokio = \"1.0\"\n").unwrap();fs::remove_file(&manifest).unwrap();symlink(outside.join("Cargo.toml"),&manifest).unwrap();
        let files=vec![("Cargo.toml".to_string(),fs::metadata(outside.join("Cargo.toml")).unwrap().len())];assert!(inspect_cargo_manifests(&project,&files).unwrap().contains("path failed safe resolution"));}
        let _=fs::remove_dir_all(root);let _=fs::remove_dir_all(outside);
    }

    #[test]
    fn maven_pom_parser_recognizes_only_direct_allowlisted_dependencies() {
        let content = "<?xml version=\"1.0\"?>\n<project xmlns=\"http://maven.apache.org/POM/4.0.0\">\n<modelVersion>4.0.0</modelVersion>\n<dependencies>\n<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-web</artifactId><version>3.3.0</version></dependency>\n<dependency><groupId>com.fasterxml.jackson.core</groupId><artifactId>jackson-databind</artifactId><version>2.17.0</version></dependency>\n<dependency><groupId>junit</groupId><artifactId>junit</artifactId><version>4.13</version><scope>test</scope></dependency>\n</dependencies>\n<dependencyManagement><dependencies><dependency><artifactId>hibernate-core</artifactId></dependency></dependencies></dependencyManagement>\n<build><plugins><plugin><dependencies><dependency><artifactId>private-plugin</artifactId></dependency></dependencies></plugin></plugins></build>\n</project>";
        let (count, artifacts) = parse_maven_pom_dependencies(content).unwrap();
        assert_eq!(count, 3);
        assert!(artifacts.contains("spring-boot-starter-web"));
        assert!(artifacts.contains("jackson-databind"));
        assert!(artifacts.contains("junit"));
        assert!(!artifacts.contains("hibernate-core"));
        assert!(!artifacts.contains("private-plugin"));
    }

    #[test]
    fn maven_pom_parser_rejects_malformed_xml_and_entity_declarations() {
        assert!(parse_maven_pom_dependencies("<project><dependencies></project>").is_err());
        assert!(parse_maven_pom_dependencies("<!DOCTYPE project [<!ENTITY x \"bad\">]><project/>").is_err());
        assert!(parse_maven_pom_dependencies("<project><dependencies><dependency><artifactId><x>bad</x></artifactId></dependency></dependencies></project>").is_err());
    }

    #[test]
    fn maven_pom_inspector_withholds_private_artifact_ids_and_versions() {
        let root = temp_root("maven-pom-private");
        let project = root.join("workspace");
        fs::create_dir_all(&project).unwrap();
        fs::write(project.join("pom.xml"),
            "<project><dependencies><dependency><artifactId>private-acme-library</artifactId><version>7.8.9</version></dependency><dependency><artifactId>spring-boot-starter-web</artifactId></dependency></dependencies></project>"
        ).unwrap();
        let files = collect_vscode_workspace_metadata(&project).unwrap().0;
        assert!(files.iter().any(|(path, _)| path == "pom.xml"));
        let summary = inspect_maven_pom_files(&project, &files).unwrap();
        assert!(summary.contains("Spring Boot Web"));
        assert!(!summary.contains("private-acme-library"));
        assert!(!summary.contains("7.8.9"));
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn maven_pom_inspector_rejects_oversized_and_symlinked_manifests() {
        let root = temp_root("maven-pom-bounds");
        let project = root.join("workspace");
        let outside = temp_root("maven-pom-outside");
        fs::create_dir_all(&project).unwrap();
        let manifest = project.join("pom.xml");
        fs::write(&manifest, vec![b'a'; MAX_VSCODE_FILE_READ_BYTES as usize + 1]).unwrap();
        let files = vec![("pom.xml".to_string(), fs::metadata(&manifest).unwrap().len())];
        assert!(inspect_maven_pom_files(&project, &files).unwrap().contains("over the 16 KiB file limit"));
        #[cfg(unix)] {
            use std::os::unix::fs::symlink;
            fs::write(outside.join("pom.xml"), "<project/>").unwrap();
            fs::remove_file(&manifest).unwrap();
            symlink(outside.join("pom.xml"), &manifest).unwrap();
            let files = vec![("pom.xml".to_string(), fs::metadata(outside.join("pom.xml")).unwrap().len())];
            assert!(inspect_maven_pom_files(&project, &files).unwrap().contains("path failed safe resolution"));
        }
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside);
    }

    #[test]
    fn godot_project_requires_a_regular_project_manifest() {
        let root = temp_root("godot");
        let project = root.join("game");
        fs::create_dir_all(&project).unwrap();
        assert!(validate_project_path("godot", project.to_str().unwrap(), &[root.clone()]).is_err());
        fs::write(project.join("project.godot"), b"config_version=5").unwrap();
        assert!(validate_project_path("godot", project.to_str().unwrap(), &[root.clone()]).is_ok());
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn godot_scene_inspector_summarizes_safe_main_scene_and_local_resources_without_returning_content() {
        let root = temp_root("godot-scene-safe");
        let project = root.join("game");
        fs::create_dir_all(project.join("scenes")).unwrap();
        fs::create_dir_all(project.join("scripts")).unwrap();
        fs::write(project.join("project.godot"), b"[application]\nrun/main_scene=\"res://scenes/main.tscn\"\n").unwrap();
        fs::write(
            project.join("scenes/main.tscn"),
            b"[gd_scene load_steps=2 format=3]\n\n[ext_resource type=\"Script\" path=\"res://scripts/player.gd\" id=\"1\"]\n[node name=\"Main\" type=\"Node2D\"]\nscript = ExtResource(\"1\")\n[sub_resource type=\"Resource\" id=\"Resource_demo\"]\n"
        ).unwrap();
        fs::write(project.join("scripts/player.gd"), b"extends Node2D\nconst PRIVATE_LABEL = \"do-not-return-this-content\"\n").unwrap();

        let canonical = fs::canonicalize(&project).unwrap();
        let summary = inspect_godot_scene_summary(&canonical);
        assert!(summary.contains("res://scenes/main.tscn"));
        assert!(summary.contains("node sections=1"));
        assert!(summary.contains("sub-resource sections=1"));
        assert!(summary.contains("1 verified"));
        assert!(!summary.contains("extends Node2D"));
        assert!(!summary.contains("do-not-return-this-content"));
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn godot_scene_inspector_rejects_traversal_and_bounds_scene_reads() {
        let root = temp_root("godot-scene-bounds");
        let project = root.join("game");
        fs::create_dir_all(project.join("scenes")).unwrap();
        fs::write(project.join("project.godot"), b"[application]\nrun/main_scene=\"res://scenes/main.tscn\"\n").unwrap();
        fs::write(
            project.join("scenes/main.tscn"),
            b"[gd_scene load_steps=2 format=3]\n[ext_resource type=\"Script\" path=\"res://../outside.gd\" id=\"1\"]\n"
        ).unwrap();
        let canonical = fs::canonicalize(&project).unwrap();
        let summary = inspect_godot_scene_summary(&canonical);
        assert!(summary.contains("1 rejected/missing"));
        fs::write(project.join("scenes/main.tscn"), vec![b'a'; MAX_GODOT_SCENE_BYTES as usize + 1]).unwrap();
        let oversized = inspect_godot_scene_summary(&canonical);
        assert!(oversized.contains("bounded read policy"));
        let _ = fs::remove_dir_all(root);
    }

    #[cfg(unix)]
    #[test]
    fn godot_scene_inspector_rejects_symlinked_external_resources() {
        use std::os::unix::fs::symlink;
        let root = temp_root("godot-scene-symlink");
        let project = root.join("game");
        let outside = temp_root("godot-scene-symlink-outside");
        fs::create_dir_all(project.join("scenes")).unwrap();
        fs::create_dir_all(project.join("assets")).unwrap();
        fs::write(project.join("project.godot"), b"[application]\nrun/main_scene=\"res://scenes/main.tscn\"\n").unwrap();
        fs::write(project.join("scenes/main.tscn"), b"[gd_scene format=3]\n[ext_resource type=\"Texture2D\" path=\"res://assets/external.png\" id=\"1\"]\n").unwrap();
        fs::write(outside.join("external.png"), b"image").unwrap();
        symlink(outside.join("external.png"), project.join("assets/external.png")).unwrap();
        let canonical = fs::canonicalize(&project).unwrap();
        let summary = inspect_godot_scene_summary(&canonical);
        assert!(summary.contains("1 rejected/missing"));
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside);
    }

    #[test]
    fn godot_main_scene_parser_rejects_duplicate_and_unquoted_values() {
        assert!(parse_godot_main_scene_setting("[application]\nrun/main_scene=\"res://main.tscn\"\nrun/main_scene=\"res://other.tscn\"\n").is_err());
        assert!(parse_godot_main_scene_setting("[application]\nrun/main_scene=res://main.tscn\n").is_err());
        assert_eq!(
            parse_godot_main_scene_setting("[rendering]\nrenderer=\"gl_compatibility\"\n[application]\nrun/main_scene=\"res://main.tscn\"\n").unwrap(),
            Some("res://main.tscn".to_string())
        );
    }

    #[test]
    fn unity_project_requires_standard_project_markers_without_running_editor() {
        let root = temp_root("unity");
        let project = root.join("game");
        fs::create_dir_all(project.join("Assets")).unwrap();
        fs::create_dir_all(project.join("ProjectSettings")).unwrap();
        assert!(validate_project_path("unity", project.to_str().unwrap(), &[root.clone()]).is_err());
        fs::write(project.join("ProjectSettings").join("ProjectVersion.txt"), b"m_EditorVersion: 2022.3").unwrap();
        assert!(validate_project_path("unity", project.to_str().unwrap(), &[root.clone()]).is_ok());
        let _ = fs::remove_dir_all(root);
    }

    #[cfg(unix)]
    #[test]
    fn unity_project_rejects_a_symlinked_packages_manifest_parent() {
        use std::os::unix::fs::symlink;
        let root = temp_root("unity-symlink");
        let project = root.join("game");
        let outside = temp_root("unity-packages-outside");
        fs::create_dir_all(project.join("Assets")).unwrap();
        fs::create_dir_all(project.join("ProjectSettings")).unwrap();
        fs::create_dir_all(outside.join("Packages")).unwrap();
        fs::write(outside.join("Packages").join("manifest.json"), b"{}").unwrap();
        symlink(outside.join("Packages"), project.join("Packages")).unwrap();
        assert!(validate_project_path("unity", project.to_str().unwrap(), &[root.clone()]).is_err());
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside);
    }

    #[test]
    fn unity_hub_open_project_is_explicitly_disabled() {
        let result = open_project(r#"{"adapterId":"unity","path":"/tmp/UnityProject"}"#);
        assert!(result.unwrap_err().contains("read-only project verification"));
    }

    #[test]
    fn inkscape_svg_editor_accepts_benign_svg_and_rejects_active_content() {
        let safe = r#"<svg xmlns="http://www.w3.org/2000/svg"><rect width="20" height="10" fill="#fff"/></svg>"#;
        assert!(validate_inkscape_svg(safe, "SVG").is_ok());

        let script = r#"<svg><script>alert(1)</script></svg>"#;
        assert!(validate_inkscape_svg(script, "SVG").is_err());
        let event = r#"<svg><rect onload = "alert(1)"/></svg>"#;
        assert!(validate_inkscape_svg(event, "SVG").is_err());
        let external = r#"<svg><image href = "https://example.invalid/a.png"/></svg>"#;
        assert!(validate_inkscape_svg(external, "SVG").is_err());
        let doctype = r#"<!DOCTYPE svg [<!ENTITY x "y">]><svg>&x;</svg>"#;
        assert!(validate_inkscape_svg(doctype, "SVG").is_err());
        assert!(validate_inkscape_svg("<svg>", "SVG").is_err());
    }

    #[test]
    fn inkscape_svg_editor_rejects_oversized_replacement() {
        let oversized = format!("<svg>{}</svg>", "x".repeat(MAX_INKSCAPE_SVG_BYTES as usize));
        assert!(validate_inkscape_svg(&oversized, "SVG").unwrap_err().contains("8 KiB"));
    }

    #[test]
    fn inkscape_apply_and_rollback_parsers_require_exact_adapter_bound_hash_fields() {
        let hash = "a".repeat(64);
        let apply = format!(
            r#"{{"adapterId":"inkscape","path":"/tmp/design.svg","baseSha256":"{hash}","replacementSha256":"{hash}","replacementContent":"<svg></svg>","operationId":"{hash}"}}"#
        );
        assert!(parse_inkscape_file_apply_request(&apply).is_ok());
        let apply_extra = apply.replace(r#""operationId""#, r#""extra":true,"operationId""#);
        assert!(parse_inkscape_file_apply_request(&apply_extra).is_err());
        let wrong_apply = apply.replace(r#""inkscape""#, r#""vscode""#);
        assert!(parse_inkscape_file_apply_request(&wrong_apply).is_err());
        let rollback = format!(
            r#"{{"adapterId":"inkscape","path":"/tmp/design.svg","backupId":"{hash}","expectedCurrentSha256":"{hash}","originalSha256":"{hash}"}}"#
        );
        assert!(parse_inkscape_file_rollback_request(&rollback).is_ok());
        let rollback_extra = rollback.replace(r#""originalSha256""#, r#""extra":true,"originalSha256""#);
        assert!(parse_inkscape_file_rollback_request(&rollback_extra).is_err());
        let wrong_rollback = rollback.replace(r#""inkscape""#, r#""vscode""#);
        assert!(parse_inkscape_file_rollback_request(&wrong_rollback).is_err());
    }

    #[test]
    fn inkscape_svg_preview_requires_exact_adapter_and_request_fields() {
        assert!(preview_inkscape_svg_edit("{}").is_err());
        assert!(preview_inkscape_svg_edit(
            r#"{"adapterId":"vscode","path":"/tmp/design.svg","replacementContent":"<svg></svg>"}"#
        ).unwrap_err().contains("Inkscape SVG only"));
        assert!(preview_inkscape_svg_edit(
            r#"{"adapterId":"inkscape","path":"/tmp/design.svg","replacementContent":"<svg></svg>","unexpected":true}"#
        ).unwrap_err().contains("only adapterId, path and replacementContent"));
    }

    #[test]
    fn creative_document_header_checks_recognize_supported_container_signatures() {
        let root = temp_root("creative-signatures");
        let blender = root.join("scene.blend");
        let krita = root.join("image.kra");
        let gimp = root.join("image.xcf");
        let svg = root.join("art.svg");
        let audacity = root.join("audio.aup3");
        let mut blender_header = b"BLENDER-v300".to_vec();
        blender_header.extend(std::iter::repeat(b'x').take(8 * 1024));
        fs::write(&blender, &blender_header).unwrap();
        fs::write(&krita, b"PK\x03\x04archive").unwrap();
        fs::write(&gimp, b"gimp xcf v001\0").unwrap();
        fs::write(&svg, b"<?xml version=\"1.0\"?><svg xmlns=\"http://www.w3.org/2000/svg\"></svg>").unwrap();
        fs::write(&audacity, b"SQLite format 3\0database").unwrap();

        assert_eq!(document_signature_summary("blender", &blender), "Blender .blend header recognized");
        assert_eq!(document_signature_summary("krita", &krita), "Krita/OpenRaster ZIP container signature recognized");
        assert_eq!(document_signature_summary("gimp", &gimp), "GIMP XCF signature recognized");
        assert_eq!(document_signature_summary("inkscape", &svg), "SVG root marker found in bounded header");
        assert_eq!(document_signature_summary("audacity", &audacity), "Audacity SQLite project signature recognized");
        let _ = fs::remove_dir_all(root);
    }

    #[cfg(unix)]
    #[test]
    fn symlink_cannot_escape_an_approved_root() {
        use std::os::unix::fs::symlink;
        let root = temp_root("symlink-root");
        let outside = temp_root("symlink-outside");
        let outside_project = outside.join("project");
        fs::create_dir_all(&outside_project).unwrap();
        symlink(&outside_project, root.join("escape")).unwrap();

        assert!(validate_project_path("vscode", root.join("escape").to_str().unwrap(), &[root.clone()]).is_err());
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside);
    }

    #[test]
    fn vscode_workspace_inspector_lists_metadata_only_and_skips_sensitive_or_generated_paths() {
        let root = temp_root("vscode-inspect");
        fs::create_dir_all(root.join("src")).unwrap();
        fs::create_dir_all(root.join("node_modules/pkg")).unwrap();
        fs::create_dir_all(root.join("target/debug")).unwrap();
        fs::create_dir_all(root.join(".git")).unwrap();
        fs::write(root.join("src/main.rs"), b"fn main() {}").unwrap();
        fs::write(root.join("README.md"), b"private project notes").unwrap();
        fs::write(root.join(".env"), b"SECRET=value").unwrap();
        fs::write(root.join("service-credentials.json"), b"{}").unwrap();
        fs::write(root.join("node_modules/pkg/index.js"), b"module").unwrap();
        fs::write(root.join("target/debug/generated.rs"), b"generated").unwrap();
        fs::write(root.join(".git/config"), b"remote config").unwrap();

        let (files, truncated) = collect_vscode_workspace_metadata(&root).unwrap();
        let paths: Vec<String> = files.iter().map(|(path, _)| path.clone()).collect();
        assert!(paths.contains(&"src/main.rs".to_string()));
        assert!(paths.contains(&"README.md".to_string()));
        assert!(!paths.iter().any(|path| path.contains(".env")));
        assert!(!paths.iter().any(|path| path.contains("credentials")));
        assert!(!paths.iter().any(|path| path.contains("node_modules")));
        assert!(!paths.iter().any(|path| path.starts_with("target/")));
        assert!(!paths.iter().any(|path| path.starts_with(".git/")));
        assert!(!truncated);
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn vscode_workspace_inspector_is_bounded_and_reports_truncation() {
        let root = temp_root("vscode-inspect-bound");
        fs::create_dir_all(&root).unwrap();
        for index in 0..(MAX_VSCODE_INSPECTION_FILES + 12) {
            fs::write(root.join(format!("source-{index:03}.rs")), b"fn f() {}").unwrap();
        }
        let (files, truncated) = collect_vscode_workspace_metadata(&root).unwrap();
        assert_eq!(files.len(), MAX_VSCODE_INSPECTION_FILES);
        assert!(truncated);
        let _ = fs::remove_dir_all(root);
    }

    #[cfg(unix)]
    #[test]
    fn vscode_workspace_inspector_does_not_follow_symlinks() {
        use std::os::unix::fs::symlink;
        let root = temp_root("vscode-inspect-symlink");
        let outside = temp_root("vscode-inspect-outside");
        fs::write(outside.join("outside.rs"), b"outside").unwrap();
        symlink(outside.join("outside.rs"), root.join("linked.rs")).unwrap();
        let (files, _) = collect_vscode_workspace_metadata(&root).unwrap();
        assert!(!files.iter().any(|(path, _)| path == "linked.rs"));
        let _ = fs::remove_dir_all(root);
        let _ = fs::remove_dir_all(outside);
    }

    #[test]
    fn vscode_workspace_inspector_rejects_other_adapters_and_extra_payload_fields() {
        assert!(parse_vscode_inspection_path(r#"{"adapterId":"blender","path":"/tmp/project"}"#).is_err());
        assert!(parse_vscode_inspection_path(r#"{"adapterId":"vscode","path":"/tmp/project","readContents":true}"#).is_err());
        assert!(parse_vscode_inspection_path(r#"{"adapterId":"vscode"}"#).is_err());
        assert_eq!(
            parse_vscode_inspection_path(r#"{"adapterId":"vscode","path":"/tmp/project"}"#).unwrap(),
            "/tmp/project"
        );
        assert_eq!(
            parse_project_inspection_request(r#"{"adapterId":"intellij-idea","path":"/tmp/idea-project"}"#).unwrap(),
            ("intellij-idea".to_string(), "/tmp/idea-project".to_string())
        );
        for supported in ["blender", "unity", "godot", "krita", "gimp", "inkscape", "audacity"] {
            let payload = format!(r#"{{"adapterId":"{}","path":"/tmp/project"}}"#, supported);
            assert!(parse_project_inspection_request(&payload).is_ok());
        }
        for unsupported in ["obs-studio", "steam"] {
            let payload = format!(r#"{{"adapterId":"{}","path":"/tmp/project"}}"#, unsupported);
            assert!(parse_project_inspection_request(&payload).is_err());
        }
        assert!(include_vscode_inspection_file("main.rs"));
        assert!(!include_vscode_inspection_file(".env"));
        assert!(!include_vscode_inspection_file("service-credentials.json"));
        assert!(!include_vscode_inspection_file("firebase-adminsdk.json"));
        assert!(include_vscode_inspection_file("Cargo.toml"));
        assert!(include_vscode_inspection_file("package.json"));
        assert!(include_vscode_inspection_file("pyproject.toml"));
        assert!(include_vscode_inspection_file("go.mod"));
        assert!(include_vscode_inspection_file("pubspec.yaml"));
        assert!(include_vscode_inspection_file("app.iml"));
        assert!(include_vscode_inspection_file("solution.sln"));
        assert!(include_vscode_inspection_file("Project.csproj"));
        assert!(include_vscode_inspection_file("player.gd"));
        assert!(include_vscode_inspection_file("world.tscn"));
        assert!(include_vscode_inspection_file("terrain.compute"));
        assert!(include_vscode_inspection_file("Game.asmdef"));
    }



    #[test]
    fn vscode_file_reader_returns_one_small_safe_utf8_file_without_modifying_it() {
        let root = temp_root("vscode-file-read");
        let source = root.join("src");
        fs::create_dir_all(&source).unwrap();
        let file = source.join("main.rs");
        fs::write(&file, b"fn main() { println!(\"hello\"); }\n").unwrap();
        let project = fs::canonicalize(&root).unwrap();

        let output = read_vscode_file_from_workspace(&project, "src/main.rs").unwrap();
        assert!(output.contains("VS Code read-only file inspection"));
        assert!(output.contains("File: src/main.rs"));
        assert!(output.contains("println!"));
        assert_eq!(fs::read(&file).unwrap(), b"fn main() { println!(\"hello\"); }\n");
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn vscode_file_reader_rejects_traversal_hidden_generated_and_unapproved_paths() {
        let root = temp_root("vscode-file-paths");
        fs::create_dir_all(root.join("src")).unwrap();
        fs::create_dir_all(root.join("node_modules/pkg")).unwrap();
        fs::write(root.join("src/main.rs"), b"safe").unwrap();
        fs::write(root.join(".env"), b"PRIVATE=value").unwrap();
        fs::write(root.join("service-credentials.json"), b"{}").unwrap();
        fs::write(root.join("node_modules/pkg/index.js"), b"module").unwrap();
        let project = fs::canonicalize(&root).unwrap();

        for path in [
            "../outside.rs",
            "src/../../outside.rs",
            "/etc/passwd",
            "src\\main.rs",
            "src//main.rs",
            ".env",
            ".git/config",
            "node_modules/pkg/index.js",
            "service-credentials.json",
            "missing.rs",
        ] {
            assert!(read_vscode_file_from_workspace(&project, path).is_err(), "path should be rejected: {path}");
        }
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn vscode_file_reader_rejects_binary_large_and_sensitive_content() {
        let root = temp_root("vscode-file-content");
        fs::write(root.join("binary.rs"), b"safe\0binary").unwrap();
        fs::write(root.join("large.rs"), vec![b'a'; MAX_VSCODE_FILE_READ_BYTES as usize + 1]).unwrap();
        let secret_like = format!("const token = \"{}{}\";", "ghp_", "x".repeat(24));
        fs::write(root.join("sample.rs"), secret_like).unwrap();
        let project = fs::canonicalize(&root).unwrap();

        assert!(read_vscode_file_from_workspace(&project, "binary.rs").is_err());
        assert!(read_vscode_file_from_workspace(&project, "large.rs").is_err());
        assert!(read_vscode_file_from_workspace(&project, "sample.rs").is_err());
        let _ = fs::remove_dir_all(root);
    }

    #[cfg(unix)]
    #[test]
    fn vscode_file_reader_rejects_symlinks_even_when_the_target_is_inside_the_workspace() {
        use std::os::unix::fs::symlink;
        let root = temp_root("vscode-file-symlink");
        let source = root.join("src");
        fs::create_dir_all(&source).unwrap();
        fs::write(source.join("real.rs"), b"safe").unwrap();
        symlink(source.join("real.rs"), source.join("linked.rs")).unwrap();
        let project = fs::canonicalize(&root).unwrap();

        assert!(read_vscode_file_from_workspace(&project, "src/linked.rs").is_err());
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn vscode_file_reader_requires_exact_request_fields_and_vscode_adapter() {
        let valid = r#"{"adapterId":"vscode","projectPath":"/tmp/project","relativePath":"src/main.rs"}"#;
        assert_eq!(
            parse_vscode_file_read_request(valid).unwrap(),
            ("/tmp/project".to_string(), "src/main.rs".to_string())
        );
        assert!(parse_vscode_file_read_request(r#"{"adapterId":"blender","projectPath":"/tmp/project","relativePath":"src/main.rs"}"#).is_err());
        assert!(parse_vscode_file_read_request(r#"{"adapterId":"vscode","projectPath":"/tmp/project","relativePath":"src/main.rs","write":true}"#).is_err());
        assert!(parse_vscode_file_read_request(r#"{"adapterId":"vscode","projectPath":"/tmp/project"}"#).is_err());
        assert!(parse_vscode_file_read_request(&" ".repeat(MAX_VSCODE_FILE_READ_REQUEST_BYTES + 1)).is_err());
    }


    #[test]
    fn vscode_structured_patch_requires_exact_context_and_preserves_newlines() {
        let source = "alpha\nbeta\ngamma\n";
        let patch = serde_json::json!([
            {"startLine": 2, "expectedLines": ["beta"], "replacementLines": ["BETA", "between"]}
        ]);
        assert_eq!(
            apply_vscode_structured_patch(source, &patch).unwrap(),
            "alpha\nBETA\nbetween\ngamma\n"
        );

        let stale = serde_json::json!([
            {"startLine": 2, "expectedLines": ["old-beta"], "replacementLines": ["BETA"]}
        ]);
        assert!(apply_vscode_structured_patch(source, &stale).is_err());
    }

    #[test]
    fn vscode_structured_patch_rejects_overlaps_extra_fields_and_traversal_shape() {
        let source = "one\ntwo\nthree";
        let overlap = serde_json::json!([
            {"startLine": 1, "expectedLines": ["one", "two"], "replacementLines": ["x"]},
            {"startLine": 2, "expectedLines": ["two"], "replacementLines": ["y"]}
        ]);
        assert!(apply_vscode_structured_patch(source, &overlap).is_err());

        let extra = serde_json::json!([
            {"startLine": 1, "expectedLines": ["one"], "replacementLines": ["x"], "path": "../secrets"}
        ]);
        assert!(apply_vscode_structured_patch(source, &extra).is_err());

        let empty = serde_json::json!([]);
        assert!(apply_vscode_structured_patch(source, &empty).is_err());
    }

    #[test]
    fn vscode_edit_preview_shows_full_before_and_after_and_never_writes() {
        let root = temp_root("vscode-edit-preview");
        fs::write(root.join("main.rs"), b"fn main() { println!(\"old\"); }\n").unwrap();
        let project = fs::canonicalize(&root).unwrap();
        let output = build_vscode_file_edit_preview(
            &project,
            "main.rs",
            "fn main() { println!(\"new\"); }\n"
        ).unwrap();
        let json: serde_json::Value = serde_json::from_str(&output).unwrap();
        assert_eq!(json["writePerformed"], false);
        assert_eq!(json["relativePath"], "main.rs");
        assert!(json["preview"].as_str().unwrap().contains("CURRENT FILE"));
        assert!(json["preview"].as_str().unwrap().contains("PROPOSED FILE"));
        assert!(json["preview"].as_str().unwrap().contains("println!(\"new\")"));
        assert_eq!(fs::read(root.join("main.rs")).unwrap(), b"fn main() { println!(\"old\"); }\n");
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn vscode_edit_preview_rejects_oversized_binary_sensitive_and_unchanged_content() {
        let root = temp_root("vscode-edit-preview-guards");
        fs::write(root.join("main.rs"), b"fn main() {}\n").unwrap();
        let project = fs::canonicalize(&root).unwrap();
        let oversized = "a".repeat(MAX_VSCODE_FILE_EDIT_CONTENT_BYTES + 1);
        assert!(build_vscode_file_edit_preview(&project, "main.rs", &oversized).is_err());
        assert!(build_vscode_file_edit_preview(&project, "main.rs", "unsafe\0binary").is_err());
        let secret = format!("const token = \"{}{}\";", "ghp_", "x".repeat(24));
        assert!(build_vscode_file_edit_preview(&project, "main.rs", &secret).is_err());
        assert!(build_vscode_file_edit_preview(&project, "main.rs", "fn main() {}\n").is_err());
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn vscode_edit_preview_rejects_path_traversal_hidden_files_and_symlinks() {
        let root = temp_root("vscode-edit-preview-paths");
        fs::write(root.join("main.rs"), b"fn main() {}\n").unwrap();
        fs::write(root.join(".env"), b"PRIVATE=value").unwrap();
        let project = fs::canonicalize(&root).unwrap();
        assert!(build_vscode_file_edit_preview(&project, "../main.rs", "changed").is_err());
        assert!(build_vscode_file_edit_preview(&project, ".env", "changed").is_err());
        #[cfg(unix)] {
            use std::os::unix::fs::symlink;
            symlink(root.join("main.rs"), root.join("linked.rs")).unwrap();
            assert!(build_vscode_file_edit_preview(&project, "linked.rs", "changed").is_err());
        }
        let _ = fs::remove_dir_all(root);
    }


    #[test]
    fn vscode_edit_preview_request_requires_exact_vscode_fields() {
        let valid = r#"{"adapterId":"vscode","projectPath":"/tmp/project","relativePath":"src/main.rs","replacementContent":"fn main() {}\n"}"#;
        assert_eq!(
            parse_vscode_file_edit_request(valid).unwrap(),
            ("/tmp/project".to_string(), "src/main.rs".to_string(), "fn main() {}\n".to_string())
        );
        assert!(parse_vscode_file_edit_request(r#"{"adapterId":"blender","projectPath":"/tmp/project","relativePath":"src/main.rs","replacementContent":"x"}"#).is_err());
        assert!(parse_vscode_file_edit_request(r#"{"adapterId":"vscode","projectPath":"/tmp/project","relativePath":"src/main.rs","replacementContent":"x","write":true}"#).is_err());
        assert!(parse_vscode_file_edit_request(r#"{"adapterId":"vscode","projectPath":"/tmp/project","relativePath":"src/main.rs"}"#).is_err());
        assert!(parse_vscode_file_edit_request(&" ".repeat(MAX_VSCODE_FILE_EDIT_REQUEST_BYTES + 1)).is_err());
    }

    #[test]
    fn vscode_file_apply_parser_requires_exact_fields_and_matching_sha_shapes() {
        let base_sha = "a".repeat(64);
        let replacement_sha = "b".repeat(64);
        let operation_id = "c".repeat(64);
        let valid = serde_json::json!({
            "adapterId": "vscode",
            "projectPath": "/tmp/project",
            "relativePath": "src/main.rs",
            "baseSha256": base_sha,
            "replacementSha256": replacement_sha,
            "replacementContent": "fn main() {}",
            "operationId": operation_id
        }).to_string();
        let parsed = parse_vscode_file_apply_request(&valid).unwrap();
        assert_eq!(parsed.0, "/tmp/project");
        assert_eq!(parsed.1, "src/main.rs");
        assert_eq!(parsed.2, "a".repeat(64));
        assert_eq!(parsed.3, "b".repeat(64));
        assert_eq!(parsed.4, "fn main() {}");
        assert_eq!(parsed.5, "c".repeat(64));

        let mut extra: serde_json::Value = serde_json::from_str(&valid).unwrap();
        extra["unexpected"] = serde_json::Value::Bool(true);
        assert!(parse_vscode_file_apply_request(&extra.to_string()).is_err());

        let mut invalid_hash: serde_json::Value = serde_json::from_str(&valid).unwrap();
        invalid_hash["operationId"] = serde_json::Value::String("not-a-sha".to_string());
        assert!(parse_vscode_file_apply_request(&invalid_hash.to_string()).is_err());

        let mut wrong_adapter: serde_json::Value = serde_json::from_str(&valid).unwrap();
        wrong_adapter["adapterId"] = serde_json::Value::String("blender".to_string());
        assert!(parse_vscode_file_apply_request(&wrong_adapter.to_string()).is_err());
    }

    #[test]
    fn vscode_file_rollback_parser_requires_exact_fields_and_canonical_ids() {
        let valid = serde_json::json!({
            "adapterId": "vscode",
            "projectPath": "/tmp/project",
            "relativePath": "src/main.rs",
            "backupId": "d".repeat(64),
            "expectedCurrentSha256": "e".repeat(64),
            "originalSha256": "f".repeat(64)
        }).to_string();
        let parsed = parse_vscode_file_rollback_request(&valid).unwrap();
        assert_eq!(parsed, (
            "/tmp/project".to_string(),
            "src/main.rs".to_string(),
            "d".repeat(64),
            "e".repeat(64),
            "f".repeat(64)
        ));

        let mut extra: serde_json::Value = serde_json::from_str(&valid).unwrap();
        extra["force"] = serde_json::Value::Bool(true);
        assert!(parse_vscode_file_rollback_request(&extra.to_string()).is_err());

        let mut invalid_id: serde_json::Value = serde_json::from_str(&valid).unwrap();
        invalid_id["backupId"] = serde_json::Value::String("../backup".to_string());
        assert!(parse_vscode_file_rollback_request(&invalid_id.to_string()).is_err());
    }

    #[test]
    fn vscode_backup_retention_removes_orphans_and_expired_records_but_keeps_live_backups() {
        let root = temp_root("vscode-backup-retention");
        let orphan_id = "a".repeat(64);
        fs::write(root.join(format!("{orphan_id}.bak")), b"orphan").unwrap();

        let expired_id = "b".repeat(64);
        let expired_backup = root.join(format!("{expired_id}.bak"));
        let expired_manifest = root.join(format!("{expired_id}.json"));
        fs::write(&expired_backup, b"expired").unwrap();
        let expired = serde_json::json!({
            "backupVersion": "1.0.0",
            "adapterId": "vscode",
            "backupId": expired_id,
            "projectPath": "/tmp/project",
            "relativePath": "main.rs",
            "baseSha256": "1".repeat(64),
            "replacementSha256": "2".repeat(64),
            "createdAtUnixMs": 1u64
        });
        fs::write(&expired_manifest, serde_json::to_vec(&expired).unwrap()).unwrap();

        let live_id = "c".repeat(64);
        let live_backup = root.join(format!("{live_id}.bak"));
        let live_manifest = root.join(format!("{live_id}.json"));
        fs::write(&live_backup, b"live").unwrap();
        let live_sha = format!("{:x}", Sha256::digest(b"live"));
        let live = serde_json::json!({
            "backupVersion": "1.0.0",
            "adapterId": "vscode",
            "backupId": live_id,
            "projectPath": "/tmp/project",
            "relativePath": "main.rs",
            "baseSha256": live_sha,
            "replacementSha256": "4".repeat(64),
            "createdAtUnixMs": current_unix_time_ms().unwrap()
        });
        fs::write(&live_manifest, serde_json::to_vec(&live).unwrap()).unwrap();

        cleanup_expired_vscode_backups(&root, 128).unwrap();
        assert!(!root.join(format!("{orphan_id}.bak")).exists());
        assert!(!expired_backup.exists());
        assert!(!expired_manifest.exists());
        assert!(live_backup.exists());
        assert!(live_manifest.exists());

        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn vscode_backup_retention_fails_closed_at_record_limit_without_evicting_live_backups() {
        let root = temp_root("vscode-backup-limit");
        let now = current_unix_time_ms().unwrap();
        let live_sha = format!("{:x}", Sha256::digest(b"live"));
        for index in 0..MAX_VSCODE_BACKUP_RECORDS {
            let id = format!("{:064x}", index + 1);
            let backup = root.join(format!("{id}.bak"));
            let manifest_path = root.join(format!("{id}.json"));
            fs::write(&backup, b"live").unwrap();
            let manifest = serde_json::json!({
                "backupVersion": "1.0.0",
                "adapterId": "vscode",
                "backupId": id,
                "projectPath": "/tmp/project",
                "relativePath": "main.rs",
                "baseSha256": live_sha,
                "replacementSha256": "6".repeat(64),
                "createdAtUnixMs": now
            });
            fs::write(&manifest_path, serde_json::to_vec(&manifest).unwrap()).unwrap();
        }
        assert!(cleanup_expired_vscode_backups(&root, 64).is_err());
        assert_eq!(
            fs::read_dir(&root).unwrap().count(),
            MAX_VSCODE_BACKUP_RECORDS * 2
        );
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn vscode_backup_list_request_rejects_extra_fields_wrong_adapters_and_oversized_payloads() {
        assert!(list_vscode_file_backups(
            r#"{"adapterId":"blender","projectPath":"/tmp/project"}"#
        ).is_err());
        assert!(list_vscode_file_backups(
            r#"{"adapterId":"vscode","projectPath":"/tmp/project","allProjects":true}"#
        ).is_err());
        assert!(list_vscode_file_backups(
            r#"{"adapterId":"vscode","projectPath":" "}"#
        ).is_err());
        assert!(list_vscode_file_backups(
            &" ".repeat(MAX_VSCODE_BACKUP_LIST_REQUEST_BYTES + 1)
        ).is_err());
    }

    #[test]
    fn vscode_atomic_replace_checks_source_hash_and_preserves_original_on_conflict() {
        let root = temp_root("vscode-atomic-replace");
        let file = root.join("main.rs");
        let original = b"fn main() { old_value(); }\n";
        let replacement = b"fn main() { new_value(); }\n";
        fs::write(&file, original).unwrap();
        let project = fs::canonicalize(&root).unwrap();
        let target = file.canonicalize().unwrap();
        let permissions = fs::metadata(&target).unwrap().permissions();
        let wrong_sha = format!("{:x}", Sha256::digest(b"not the original"));
        assert!(atomic_replace_vscode_file(
            &project,
            "main.rs",
            &target,
            replacement,
            &wrong_sha,
            permissions.clone()
        ).is_err());
        assert_eq!(fs::read(&target).unwrap(), original);

        let correct_sha = format!("{:x}", Sha256::digest(original));
        atomic_replace_vscode_file(
            &project,
            "main.rs",
            &target,
            replacement,
            &correct_sha,
            permissions
        ).unwrap();
        assert_eq!(fs::read(&target).unwrap(), replacement);
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn steam_vdf_parser_handles_nested_objects_comments_and_escaped_paths() {
        let raw = r#"
            // Steam library metadata
            "libraryfolders"
            {
                "0"
                {
                    "path" "C:\\Program Files (x86)\\Steam"
                    "apps" { "730" "1234" }
                }
                "1" { "path" "D:\\SteamLibrary" }
            }
        "#;
        let document = parse_steam_vdf_document(raw).unwrap();
        let folders = steam_vdf_object(&document, "libraryfolders").unwrap();
        let primary = steam_vdf_object(folders, "0").unwrap();
        assert_eq!(
            steam_vdf_scalar(primary, "path"),
            Some("C:\\Program Files (x86)\\Steam")
        );
        let second = steam_vdf_object(folders, "1").unwrap();
        assert_eq!(steam_vdf_scalar(second, "path"), Some("D:\\SteamLibrary"));
    }

    #[test]
    fn steam_vdf_parser_rejects_unclosed_objects_and_excessive_nesting() {
        assert!(parse_steam_vdf_document(r#""AppState" { "appid" "730" "#).is_err());
        let mut nested = String::from(r#""root" {"#);
        for _ in 0..(MAX_STEAM_VDF_DEPTH + 2) {
            nested.push_str(r#""nested" {"#);
        }
        nested.push_str(r#""value" "too-deep""#);
        for _ in 0..(MAX_STEAM_VDF_DEPTH + 3) {
            nested.push('}');
        }
        assert!(parse_steam_vdf_document(&nested).is_err());
    }

    #[test]
    fn steam_manifest_inventory_only_lists_fully_installed_games_in_detected_libraries() {
        let primary = temp_root("steam-primary-library");
        let extra = temp_root("steam-extra-library");
        let primary_apps = primary.join("steamapps");
        let extra_apps = extra.join("steamapps");
        fs::create_dir_all(primary_apps.join("common").join("Primary Game")).unwrap();
        fs::create_dir_all(extra_apps.join("common").join("Extra Game")).unwrap();
        fs::create_dir_all(primary_apps.join("common").join("Partial Game")).unwrap();

        let library_folders = format!(
            r#""libraryfolders" {{
                "0" {{ "path" "{}" }}
                "1" {{ "path" "{}" }}
            }}"#,
            primary.to_string_lossy().replace('\\', "\\\\"),
            extra.to_string_lossy().replace('\\', "\\\\")
        );
        fs::write(primary_apps.join("libraryfolders.vdf"), library_folders).unwrap();
        fs::write(
            primary_apps.join("appmanifest_730.acf"),
            r#""AppState" {
                "appid" "730"
                "name" "Primary Game"
                "installdir" "Primary Game"
                "StateFlags" "4"
            }"#,
        ).unwrap();
        fs::write(
            primary_apps.join("appmanifest_1234.acf"),
            r#""AppState" {
                "appid" "1234"
                "name" "Partial Game"
                "installdir" "Partial Game"
                "StateFlags" "2"
            }"#,
        ).unwrap();
        fs::write(
            extra_apps.join("appmanifest_999999.acf"),
            r#""AppState" {
                "appid" "999999"
                "name" "Extra Game"
                "installdir" "Extra Game"
                "StateFlags" "4"
            }"#,
        ).unwrap();

        let found = scan_steam_games_in_roots(&[primary.clone()]);
        assert_eq!(found.len(), 2);
        assert!(found.iter().any(|game| game.app_id == "730" && game.name == "Primary Game"));
        assert!(found.iter().any(|game| game.app_id == "999999" && game.name == "Extra Game"));
        assert!(!found.iter().any(|game| game.app_id == "1234"));

        let _ = fs::remove_dir_all(primary);
        let _ = fs::remove_dir_all(extra);
    }

    #[test]
    fn steam_manifest_inventory_rejects_traversal_install_directories_and_mismatched_ids() {
        let root = temp_root("steam-invalid-manifests");
        let steamapps = root.join("steamapps");
        fs::create_dir_all(steamapps.join("common")).unwrap();
        fs::write(
            steamapps.join("appmanifest_730.acf"),
            r#""AppState" {
                "appid" "730"
                "name" "Traversal Game"
                "installdir" "../outside"
                "StateFlags" "4"
            }"#,
        ).unwrap();
        fs::write(
            steamapps.join("appmanifest_731.acf"),
            r#""AppState" {
                "appid" "730"
                "name" "Mismatched Game"
                "installdir" "game"
                "StateFlags" "4"
            }"#,
        ).unwrap();
        let found = scan_steam_games_in_roots(&[root.clone()]);
        assert!(found.is_empty());
        let _ = fs::remove_dir_all(root);
    }

    #[test]
    fn steam_app_ids_must_be_canonical_positive_decimal_values() {
        assert_eq!(validate_steam_app_id("730").unwrap(), "730");
        for invalid in ["", "0", "0730", "-1", "steam://run/730", "730/other", "4294967296", "12345678901"] {
            assert!(validate_steam_app_id(invalid).is_err(), "accepted invalid App ID: {invalid}");
        }
    }


}
