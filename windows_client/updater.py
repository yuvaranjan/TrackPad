"""
GitHub Releases Auto-Updater for Windows Companion Receiver.
Checks yuvaranjan/TrackPad releases and applies TrackPad-Windows-*.zip in-place.
"""

import json
from pathlib import Path
import shutil
import tempfile
import urllib.request
import webbrowser
import zipfile

APP_VERSION = "1.2.1"
GITHUB_OWNER = "yuvaranjan"
GITHUB_REPO = "TrackPad"
LATEST_RELEASE_API = f"https://api.github.com/repos/{GITHUB_OWNER}/{GITHUB_REPO}/releases/latest"

ALLOWED_EXTENSIONS = {".py", ".bat", ".vbs", ".png"}


def _parse_version(ver: str) -> tuple[int, ...]:
    clean = ver.strip().lstrip("vV")
    parts = []
    for segment in clean.replace("-", ".").split("."):
        digits = ""
        for ch in segment:
            if ch.isdigit():
                digits += ch
            else:
                break
        if digits:
            parts.append(int(digits))
    return tuple(parts)


def is_newer_version(remote: str, current: str = APP_VERSION) -> bool:
    r = _parse_version(remote)
    c = _parse_version(current)
    max_len = max(len(r), len(c))
    r_pad = r + (0,) * (max_len - len(r))
    c_pad = c + (0,) * (max_len - len(c))
    return r_pad > c_pad


def check_for_update(timeout: float = 8.0) -> dict | None:
    req = urllib.request.Request(
        LATEST_RELEASE_API,
        headers={
            "Accept": "application/vnd.github+json",
            "User-Agent": f"TrackPad-Windows/{APP_VERSION}",
        },
    )
    with urllib.request.urlopen(req, timeout=timeout) as resp:
        data = json.loads(resp.read().decode("utf-8"))

    if data.get("draft"):
        return None

    tag = str(data.get("tag_name", "")).strip()
    version = tag.lstrip("vV")
    if not version or not is_newer_version(version, APP_VERSION):
        return None

    zip_url = None
    for asset in data.get("assets", []):
        name = str(asset.get("name", ""))
        if name.lower().endswith(".zip") and "windows" in name.lower():
            zip_url = asset.get("browser_download_url")
            break

    return {
        "version": version,
        "notes": str(data.get("body", "")).strip(),
        "html_url": str(data.get("html_url", "")),
        "zip_url": zip_url,
    }


def apply_update(release: dict, script_dir: Path) -> bool:
    """Downloads and applies the Windows zip update in-place.
    Returns True if files were updated and caller should restart.
    """
    zip_url = release.get("zip_url")
    if not zip_url:
        html_url = release.get("html_url")
        if html_url:
            webbrowser.open(html_url)
        return False

    with tempfile.TemporaryDirectory() as tmpdir:
        tmp_path = Path(tmpdir)
        zip_path = tmp_path / "update.zip"
        req = urllib.request.Request(
            zip_url,
            headers={"User-Agent": f"TrackPad-Windows/{APP_VERSION}"},
        )
        with urllib.request.urlopen(req, timeout=30.0) as resp, open(zip_path, "wb") as out:
            shutil.copyfileobj(resp, out)

        extract_dir = tmp_path / "extracted"
        with zipfile.ZipFile(zip_path, "r") as zf:
            zf.extractall(extract_dir)

        updated_any = False
        for item in extract_dir.rglob("*"):
            if not item.is_file():
                continue
            if ".venv" in item.parts or "__pycache__" in item.parts:
                continue
            if item.suffix.lower() not in ALLOWED_EXTENSIONS:
                continue
            dest = script_dir / item.name
            shutil.copy2(item, dest)
            updated_any = True

        return updated_any
