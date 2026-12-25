#!/usr/bin/env python3
"""Build RFTV's read-only CleanYourTV reference catalogue from an upstream checkout."""
from __future__ import annotations

import argparse
import json
import re
import shutil
import subprocess
import sys
from collections import defaultdict
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

SOURCE_URL = "https://github.com/Gathin23/cleanyourtv"
PACKAGE_RE = re.compile(r"^[A-Za-z0-9_]+(?:\.[A-Za-z0-9_]+)+$")

# Conservative Russian summaries; unknown packages are never assigned invented functions.
RU_HINTS = (
    (("launcher", "home screen", "home app"), "Штатный главный экран телевизора.", "Оболочка"),
    (("screensaver", "screen saver", "dreamservice", "ambient"), "Заставка или режим ожидания экрана.", "Экран ожидания"),
    (("analytics", "tracking", "acr", "usage stats"), "Аналитика или статистика использования; точный состав зависит от приложения.", "Аналитика"),
    (("advert", " ad ", "ads", "promotion", "promo", "recommendation"), "Реклама, промо-материалы или рекомендательные блоки.", "Реклама и рекомендации"),
    (("telemetry", "metrics"), "Телеметрия и диагностические метрики устройства или приложения.", "Диагностика"),
    (("feedback", "bugreport", "bug report", "reporter", "survey"), "Обратная связь, опросы или отправка диагностических отчётов.", "Диагностика"),
    (("updater", "update service", "ota", "firmware update", "update"), "Служба обновления приложения или прошивки.", "Обновления"),
    (("cast", "miracast", "dlna", "screen share", "screenshare", "mirror"), "Приём или передача изображения и медиаконтента.", "Трансляция"),
    (("browser", "webview"), "Браузер или компонент отображения веб-страниц.", "Интернет"),
    (("music", "audio", " zvuk"), "Музыкальное приложение или аудиосервис.", "Медиа"),
    (("video", "movie", "tv channel", "streaming", "cinema"), "Приложение для просмотра видео или онлайн-каналов.", "Медиа"),
    (("game", "gaming", "gamepad"), "Игровое приложение или служба игрового контроллера.", "Игры"),
    (("store", "market", "app catalogue", "app catalog", "appstore"), "Магазин или каталог приложений.", "Магазин"),
    (("voice", "assistant", "speech", "microphone"), "Голосовой помощник или компонент распознавания речи.", "Голос"),
    (("remote", "bluetooth", "input method", "keyboard", "ime"), "Компонент пульта, Bluetooth или ввода текста.", "Пульт и ввод"),
    (("parental", "child", "kids"), "Детский раздел или родительский контроль.", "Пользователи"),
    (("smart home", "smarthome", "iot"), "Приложение или компонент управления умным домом.", "Умный дом"),
    (("cleaner", "memory clean", "boost"), "Предустановленная утилита очистки или оптимизации.", "Обслуживание"),
    (("setup", "provision", "wizard"), "Мастер первоначальной настройки устройства.", "Настройка"),
    (("wifi", "wi-fi", "network", "connectivity"), "Компонент сетевого подключения; требует особой осторожности.", "Сеть"),
)


def read_json(path: Path) -> dict[str, Any]:
    try:
        value = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as exc:
        raise ValueError(f"Не удалось прочитать {path}: {exc}") from exc
    if not isinstance(value, dict):
        raise ValueError(f"Ожидался JSON-объект: {path}")
    return value


def package_description(package: str, comment: str) -> tuple[str, str, str]:
    haystack = f" {package.replace('.', ' ')} {comment.lower()} "
    for needles, description, group in RU_HINTS:
        if any(needle in haystack for needle in needles):
            label = comment.strip().rstrip(".") if comment.strip() else package
            return label[:80], description, group
    if comment.strip():
        return package, "Назначение указано в заметке CleanYourTV; требуется проверка перевода и функций на этой модели.", "Другое"
    return package, "Назначение не установлено по открытым заметкам источника.", "Другое"


def parse_debloat(path: Path) -> list[dict[str, Any]]:
    entries: dict[str, dict[str, Any]] = {}
    for raw in path.read_text(encoding="utf-8-sig", errors="replace").splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        package, _, comment = line.partition("#")
        package = package.strip().split()[0] if package.strip() else ""
        if not PACKAGE_RE.fullmatch(package):
            continue
        label, description, group = package_description(package, comment.strip())
        entries[package] = {
            "packageName": package,
            "label": label,
            "group": group,
            "description": description,
            "sourceComment": comment.strip(),
            "risk": "Не оценён",
            "evidence": "listed_in_upstream_debloat_file",
            "verifiedOptional": False,
            "confidenceHigh": False,
            "dependenciesVerified": False,
        }
    return [entries[key] for key in sorted(entries)]


# Preserve explicit operational notes before per-package descriptions are aggregated.
KEEP_NOTE = re.compile(r"^\s*(?:keep|do not disable)\b", re.IGNORECASE)
# A full-line usage caveat on an active ID is not an unconditional instruction.
# Keep the original KEEP for old readers. Do not match safety, accessibility
# or compound notes by looking only at the beginning of the comment.
USAGE_CAVEAT = re.compile(r"keep (?:this one )?if (?:used|you use (?:the )?[\w -]+ card)\.?", re.I)
NON_POSITIVE_NOTE = re.compile(
    r"\bre[ -]?enabled\b|\bre[ -]?installed (?:itself|during|after)\b|\buntested\b|\bnot tested\b",
    re.IGNORECASE,
)


# A newly installed app in an active owner list is not proof of failure to
# stay disabled. Nor is it proof that it survived the reboot. Keep it manual
# only, unless a different independent report supplies stronger evidence.
LATE_INSTALL_NOTE = re.compile(r"\binstalled (?:itself|during|after)\b", re.IGNORECASE)


CHECKED_KEEP_HEADER = re.compile(r"^\s*#\s*Kept deliberately, checked with `dumpsys package`:\s*$", re.I)
LEADING_IDS = re.compile(r"^((?:[A-Za-z0-9_]+(?:\.[A-Za-z0-9_]+)+)(?:,\s*[A-Za-z0-9_]+(?:\.[A-Za-z0-9_]+)+)*)(,?)(?:\s+(.*))?$")
OWNER_CHOICE = re.compile(r"\b(?:kept )?by (?:the )?owner(?:'s|’s) choice\b", re.I)


def checked_keep_block(lines: list[str]) -> tuple[set[str], set[str]]:
    """Explicit, indented results of a package inspection, not free prose.
    Only consume package IDs at the start of each row; a mentioned dependency
    in the explanation is not implicitly a KEEP. Preserve owner choices separately.
    """
    hard, choices = set(), set()
    for i, line in enumerate(lines):
        if not CHECKED_KEEP_HEADER.fullmatch(line):
            continue
        ids, reason, continued = [], [], False
        def flush():
            if not ids or not reason:
                return
            (choices if OWNER_CHOICE.search(" ".join(reason)) else hard).update(ids)
        for row in lines[i+1:]:
            m = re.match(r"^\s*#[ \t]{2,}(\S.*)$", row)
            if not m:
                break
            detail = m[1].strip()
            entry = LEADING_IDS.fullmatch(detail)
            if entry:
                if not continued:
                    flush(); ids, reason = [], []
                ids.extend(x.strip() for x in entry[1].split(','))
                if entry[3]: reason.append(entry[3])
                continued = bool(entry[2])
            elif ids:
                reason.append(detail)
        flush()
    return hard, choices - hard


def primary_safety_notes(path: Path) -> dict[str, list[str]]:
    if not path.is_file():
        return {}
    rows = parse_debloat(path)
    keep, usage, adverse = set(), set(), set()
    lines = path.read_text(encoding="utf-8-sig", errors="replace").splitlines()
    checked_keep, choices = checked_keep_block(lines)
    keep.update(checked_keep)
    for line in lines:
        active, _, note = line.partition("#")
        package = active.split()[0] if active.strip() else ""
        if not PACKAGE_RE.fullmatch(package):
            package = ""
        if package and NON_POSITIVE_NOTE.search(note):
            adverse.add(package)
        if package and KEEP_NOTE.search(note.strip()):
            # Read every occurrence: a duplicate conditional line must never
            # replace an earlier unconditional KEEP in the deduplicated rows.
            conditional = (path.name == "debloat.txt" and active.strip() == package
                           and USAGE_CAVEAT.fullmatch(note.strip()))
            (usage if conditional else keep).add(package)
        match = re.match(r"^\s*#\s*(?:keep|do not disable):\s*(.*)$", line, flags=re.IGNORECASE)
        if match:
            keep.update(token for token in re.findall(r"[\w.]+", match[1]) if PACKAGE_RE.fullmatch(token))
    non_positive = sorted(row["packageName"] for row in rows if NON_POSITIVE_NOTE.search(row["sourceComment"]))
    late = sorted(row["packageName"] for row in rows
                  if LATE_INSTALL_NOTE.search(row["sourceComment"])
                  and row["packageName"] not in non_positive)
    return {key: ids for key, ids in (
        ("nonPositivePrimaryPackages", non_positive),
        ("manualOnlyPrimaryPackages", late),
        ("keepPackages", sorted(keep | usage)),
        ("keepIfUsedPackages", sorted(usage - keep - adverse)),
        ("ownerChoiceKeepPackages", sorted(choices - keep - usage)),
    ) if ids}


def primary_header(header: list[str]) -> list[str]:
    """Only the description of the first unit may join its model to its build."""
    prefix = []
    for line in header[:8]:
        if re.match(r"^(?:Same\b|Second\b|Third\b|Another\b|Not (?:the )?same\b|Compared\b|Closest\b|Apply:|Undo:|Check:|STATUS:|Applied\b|Tested\b)", line, re.I):
            break
        prefix.append(line)
    return prefix


def primary_firmware_identity(header: list[str]) -> dict[str, str] | None:
    """Extract a full Android build pair from the initial description of the primary unit."""
    text = "\n".join(primary_header(header))
    build = r"[A-Z][A-Z0-9]{2,9}\.\d{6}\.\d{3}(?:\.[A-Z0-9]+)*"
    incremental = r"(?=[A-Za-z0-9._-]*\d)[A-Za-z0-9](?:[A-Za-z0-9._-]{0,38}[A-Za-z0-9])?"
    fingerprint_pattern = rf"(?P<fingerprint>[A-Za-z0-9._-]+/[A-Za-z0-9._-]+/[A-Za-z0-9._-]+:\d+(?:\.\d+){{0,2}}/(?P<build>{build})/(?P<incremental>{incremental}):(?:user|userdebug|eng)/(?:release-keys|test-keys|dev-keys))"
    fingerprints = {(m["build"], m["incremental"], m["fingerprint"])
                    for m in re.finditer(fingerprint_pattern, text)}
    # The label and build-ID grammar exclude generic Android release numbers and
    # vendor dates. Allow explicit "build", "incremental", or the recorded pair.
    pair_pattern = rf"\b(?:firmware|build)\s*[:=]?\s*(?P<build>{build})\s+(?:(?:build|/\s*incremental|\(incremental)\s+)?(?P<incremental>{incremental})(?=\s|[,.);]|$)"
    pairs = {(m["build"], m["incremental"]) for m in re.finditer(pair_pattern, text, re.I)}
    # Case-sensitive build tokens are preserved; alternative builds cannot be collapsed.
    pairs.update((b, i) for b, i, _ in fingerprints)
    if len(pairs) != 1 or len(fingerprints) > 1:
        return None
    b, i = next(iter(pairs))
    result = {"buildId": b, "incremental": i}
    if fingerprints:
        result["fingerprint"] = next(iter(fingerprints))[2]
    return result


def primary_tagged_model(first: str, fingerprint: str) -> str | None:
    """An actual model string, bound to the product/device in the first report."""
    first = HARDWARE_BOUNDARY.split(first, maxsplit=1)[0]
    parts = fingerprint.split("/")
    product, device = parts[1], parts[2].split(":", 1)[0]
    token = HARDWARE_TOKEN
    products = set(re.findall(rf'(?:^|[(,;:/])\s*product[ \t]+"?({token})"?(?=[ \t]*[,;)\n]|$)', first, re.M | re.I))
    products.update(re.findall(rf'\bro\.product\.name[ \t]*=[ \t]*"?({token})"?(?=[ \t]+ro\.|[,;) \t]|$)', first, re.I | re.M))
    if products != {product}:
        return None
    models = set(re.findall(r'\bmodel string[ \t]+"([^"\n]+)"', first, re.I))
    # Plain model labels can be retail descriptions, so require a separately
    # labelled device code in addition to the product and complete fingerprint.
    if re.search(rf'\bdevice[ \t]+"?{re.escape(device)}"?(?=[ \t]*[,;)/])', first, re.I):
        models.update(re.findall(r'(?:^|[(,;:/])\s*model[ \t]+"([^"\n]+)"(?=[ \t]*[,;)\n.]|$)', first, re.M | re.I))
        models.update(re.findall(rf'(?:^|[(,;:/])\s*model[ \t]+({token})(?=[ \t]*[,;)\n]|$)', first, re.M | re.I))
    return next(iter(models)) if len(models) == 1 else None


def primary_model(header: list[str], identity: dict[str, str], fingerprint: str) -> str | None:
    """A retail title, fingerprint brand and product name are never model evidence."""
    first = "\n".join(primary_header(header))
    device = fingerprint.split("/", 2)[-1].split(":", 1)[0]
    reported = set(re.findall(r'\breports as "([^"\n]+)"', first, re.I))
    if identity:
        if len(identity) != 3 or device != identity["device"]:
            return None
        for key, value in identity.items():
            if not re.search(rf'\bro\.product\.{key}\s*=\s*"?{re.escape(value)}"?(?=\s+ro\.|[,;()]|\n|$)', first):
                return None
        reported.add(identity["model"])
    else:
        # A reported Android model is not necessarily the retail SKU. Additional
        # source formats are accepted only with the same explicitly labelled product.
        tagged = primary_tagged_model(first, fingerprint)
        if tagged:
            reported.add(tagged)
        elif not re.search(rf'\bdevice\s+{re.escape(device)}(?=[,;)\s]|$)', first):
            return None
    if len(reported) != 1:
        return None
    model = next(iter(reported))
    return model if re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9 _./-]{1,79}", model) else None


def conditional_batches(lines: list[str]) -> list[str]:
    """Keep coupled, owner-specific and order-dependent batches out of automation."""
    excluded = set()
    conditional = False
    unnumbered_choice = False
    seen_package = False
    blank = True
    for line in lines:
        batch = re.match(r"^\s*#\s*Batch\s+\d+\s*:\s*(.*)", line, re.I)
        # Some owner lists use numbered sections instead of Batch headings.
        # An explicit "off by choice" section is not an automatic recommendation.
        section = re.match(r"^\s*#\s*-{3,}\s*(.*?)\s*-{3,}\s*$", line)
        heading = batch or section
        if heading:
            conditional = bool(re.search(
                r"\b(?:together|owner|wizard|after|before|only if|requires?|depends?|unless|check each|off by choice|not used)\b",
                heading[1], re.I))
            unnumbered_choice = False
        elif blank and line.lstrip().startswith("#"):
            # Unnumbered sections with explicit owner choices, scoped until the
            # next heading after a package block. Do not treat general prose as permission.
            if seen_package:
                unnumbered_choice = False
            if re.search(r"\b(?:off by (?:the )?owner(?:'s|’s) choice|off by choice|install a replacement launcher first)\b", line, re.I):
                unnumbered_choice = True
            seen_package = False
        package, _, comment = line.partition("#")
        package = package.strip()
        if PACKAGE_RE.fullmatch(package):
            seen_package = True
            if conditional or unnumbered_choice or re.search(r"\b(?:re-enable if|keep if|not present|off by choice)\b", comment, re.I):
                excluded.add(package)
        blank = not line.strip()
    return sorted(excluded)


def primary_report_evidence(path: Path) -> dict[str, Any]:
    """Only explicit primary-list headers, never notes inherited from alternatives."""
    if not path.is_file():
        return {}
    header = []
    for line in path.read_text(encoding="utf-8-sig", errors="replace").splitlines():
        # Stop at the first package: later comments may describe an unapplied block.
        if line.strip() and not line.lstrip().startswith("#"):
            break
        header.append(line.lstrip("# ").strip())
    text = "\n".join(header[:80])
    result = {}
    firmware_identity = primary_firmware_identity(header)
    if firmware_identity:
        result["primaryFirmwareIdentity"] = firmware_identity
    identity = {}
    for key in ("manufacturer", "model", "device"):
        # Values can contain blanks, but must end before a new property or prose separator.
        pattern = rf"\bro\.product\.{key}\s*=\s*(?:\"([^\"]+)\"|([^\n,;()]+?))(?=\s+ro\.|[,;()]|\n|$)"
        values = {next(x for x in m.groups() if x is not None).strip().rstrip(".")
                  for m in re.finditer(pattern, text, re.IGNORECASE)}
        # Do not combine conflicting identities from discussions of multiple units.
        if len(values) == 1:
            val = next(iter(values))
            if re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9 _./-]{0,79}", val):
                identity[key] = val
    # Require the manufacturer's explicit Android product and codename together.
    if len(identity) == 3:
        result["primaryProductIdentity"] = identity
    if firmware_identity and firmware_identity.get("fingerprint"):
        model = primary_model(header, identity, firmware_identity["fingerprint"])
        fingerprint_device = firmware_identity["fingerprint"].split("/", 2)[-1].split(":", 1)[0]
        if model and primary_device_code(path.parent, {}) == fingerprint_device:
            result["primaryAndroidModel"] = model
            excluded = conditional_batches(path.read_text(encoding="utf-8-sig").splitlines())
            if excluded:
                result["conditionalBatchPackages"] = excluded
    # Positive observed result, not a generic "tested" header or an unapplied footnote.
    if (re.search(r"^STATUS:\s*applied\b", text, re.I | re.M)
            and re.search(r"\bevery package stayed disabled across a reboot\b", text, re.I)):
        result["primaryRebootObserved"] = True
    return result


def first_match(patterns: tuple[str, ...], text: str) -> str:
    for pattern in patterns:
        match = re.search(pattern, text, flags=re.IGNORECASE | re.MULTILINE)
        if match:
            return match.group(1).strip().strip('"\'')
    return ""


# The retail label is not an Android identity. Extract hardware properties only
# from the first primary device record, never another owner's variant or prose.
HARDWARE_TOKEN = r"[A-Za-z0-9][A-Za-z0-9_.-]{1,39}"
HARDWARE_BOUNDARY = re.compile(
    r"(?:^|[.!?]\s+|\n)(?:Same\b|Second\b|Third\b|Another\b|Not (?:the )?same\b|Compared\b|Closest\b|"
    r"Unit\s+[2-9]\b|Apply:|Undo:|Check:|STATUS:|Applied\b|Tested\b)", re.I)


def primary_device_code(folder: Path, tv: dict[str, Any]) -> str | None:
    path = folder / "debloat.txt"
    lines = []
    if path.is_file():
        for line in path.read_text(encoding="utf-8-sig", errors="replace").splitlines()[:8]:
            if not line.strip():
                continue
            if not line.lstrip().startswith("#"):
                break
            lines.append(line.lstrip("# ").strip())
    text = HARDWARE_BOUNDARY.split("\n".join(lines), maxsplit=1)[0]
    token = HARDWARE_TOKEN
    # An explicit property and a device field are independent observations. A
    # conflict is uncertainty, not permission to pick whichever matches later.
    devices = set(re.findall(rf'\bro\.product\.device[ \t]*=[ \t]*"?({token})"?(?=[ \t]+ro\.|[,;) \t]|$)', text, re.I | re.M))
    devices.update(re.findall(rf'\bro\.product\.device[ \t]+"?({token})"?(?=[ \t]*[,;)])', text, re.I))
    devices.update(re.findall(rf'\b[A-Za-z0-9._-]+/[A-Za-z0-9._-]+/({token}):\d+(?:\.\d+)*/[A-Za-z0-9._-]+/[A-Za-z0-9._-]+:(?:user|userdebug|eng)/', text))
    devices.update(re.findall(rf'(?:^|[(,;:/])\s*(?:[A-Z0-9-]+[ \t]+)?(?:device|codename)[ \t]+"?({token})"?(?=[ \t]*[,;)/])', text, re.M))
    devices.update(re.findall(rf'^(?:device|codename)[ \t]*:[ \t]*"?({token})"?[ \t]*$', text, re.M | re.I))
    for key in ("device", "codename"):
        value = tv.get(key)
        if isinstance(value, str) and re.fullmatch(token, value.strip()):
            devices.add(value.strip())
    return next(iter(devices)) if len(devices) == 1 else None



def primary_board(folder: Path, tv: dict[str, Any]) -> str | None:
    """Only a labelled primary board value, never SoC/platform or descriptive prose."""
    path = folder / "debloat.txt"
    lines = []
    if path.is_file():
        for line in path.read_text(encoding="utf-8-sig", errors="replace").splitlines()[:8]:
            if not line.strip():
                continue
            if not line.lstrip().startswith("#"):
                break
            lines.append(line.lstrip("# ").strip())
    text = HARDWARE_BOUNDARY.split("\n".join(lines), maxsplit=1)[0]
    token = HARDWARE_TOKEN
    # Build.BOARD is ro.product.board, not ro.board.platform. A label in
    # the leading hardware description must end at a real field separator.
    candidates = set(re.findall(rf'\bro\.product\.board[ \t]*=[ \t]*"?({token})"?(?=[ \t]+ro\.|[,;) \t]|$)', text, re.I | re.M))
    candidates.update(re.findall(rf'^board[ \t]*:[ \t]*"?({token})"?[ \t]*$', text, re.I | re.M))
    # Structured parentheses/field lists and explicitly quoted board codes
    # are usable even without digits (e.g. Vestel BARTU and open_fhd).
    candidates.update(re.findall(rf'(?:[(,;]|product/)[ \t]*board[ \t]+"?({token})"?(?=[ \t]*[,;)])', text, re.M | re.I))
    candidates.update(re.findall(rf'\bboard[ \t]+"({token})"(?=[ \t]*[,;)]|$)', text, re.M | re.I))
    candidates.update(c for c in re.findall(rf'\bboard[ \t]+"?({token})"?(?=[ \t]*[,;)]|$)', text, re.M | re.I) if any(ch.isdigit() for ch in c))
    candidates = {c for c in candidates if not re.match(r'^(?:com|org|net|ru|android)\.', c, re.I)
                  and c.lower() not in {"the", "is", "and", "as", "with", "from", "this", "same", "family", "on", "in", "to", "kept", "notes"}}
    value = tv.get("board")
    if isinstance(value, str) and re.fullmatch(token, value.strip()) and not re.match(r'^(?:com|org|net|ru|android)\.', value.strip(), re.I):
        candidates.add(value.strip())
    return next(iter(candidates)) if len(candidates) == 1 else None


def extract_metadata(folder: Path, tv: dict[str, Any], slug: str) -> dict[str, Any]:
    debloat_files = sorted(folder.glob("debloat*.txt"))
    headers = "\n".join(
        "\n".join(line for line in path.read_text(encoding="utf-8-sig", errors="replace").splitlines()[:24]
                  if line.lstrip().startswith("#"))
        for path in debloat_files
    )
    title = str(tv.get("tv") or slug.replace("-", " ").title()).strip()
    manufacturer = str(tv.get("manufacturer") or tv.get("brand") or "").strip()
    if not manufacturer:
        manufacturer = re.split(r"\s+", title, maxsplit=1)[0].strip("(\"' ")
    model = str(tv.get("model") or re.sub(rf"^{re.escape(manufacturer)}\s+", "", title, flags=re.IGNORECASE).strip() or title)
    os_label = str(tv.get("os") or "").strip()
    android = first_match((r"(Android\s*(?:TV\s*)?\d+(?:\.\d+)?)",), os_label + "\n" + headers)
    board = primary_board(folder, tv)
    device = primary_device_code(folder, tv)
    firmware = str(tv.get("firmware") or tv.get("build") or first_match((
        r"(?:firmware|build(?:\s+fingerprint)?)\s*[:=]?\s*([^,;\n]+)",
    ), headers)).strip()
    if not firmware:
        vendor_os = re.search(r"(?:StarOS|Fire\s*OS)\s+[\w.\-/]+", os_label, re.IGNORECASE)
        firmware = vendor_os.group(0) if vendor_os else ""

    soc = first_match((
        r"\b(Amlogic\s+[A-Za-z0-9_-]+|MediaTek\s+[A-Za-z0-9_-]+|Realtek\s+[A-Za-z0-9_-]+|Allwinner\s+[A-Za-z0-9_-]+|Rockchip\s+[A-Za-z0-9_-]+)\b",
    ), title + "\n" + headers)
    return {
        "id": slug,
        "title": title,
        "manufacturer": manufacturer,
        "model": model,
        "board": board or None,
        "soc": soc or None,
        "device": device or None,
        "android": os_label or android,
        "androidVersion": android or None,
        "firmware": firmware or None,
        "source": f"{SOURCE_URL}/tree/main/examples/{slug}",
        "notes": str(tv.get("notes") or "").strip(),
    }



def separate_android_variant(primary: Path, alternate: Path) -> int | None:
    """Prove an explicitly separate Android-version list for the very same product.

    This is deliberately not inferred from a filename or casual board similarity.
    Only the same exact primary fingerprint can later recover its own positives.
    """
    filename = re.fullmatch(r"debloat-android(\d+)\.txt", alternate.name)
    if not filename or not primary.is_file():
        return None
    def leading(path):
        lines = []
        for line in path.read_text(encoding="utf-8-sig", errors="replace").splitlines()[:8]:
            if not line.strip():
                continue
            if not line.lstrip().startswith("#"):
                break
            lines.append(line.lstrip("# ").strip())
        return "\n".join(lines)
    p, v = leading(primary), leading(alternate)
    if alternate.name not in p or not re.search(r"\bdo not combine (?:the |these )?(?:two )?lists\b", p, re.I):
        return None
    def identity(text):
        first = text.splitlines()[0] if text else ""
        model = re.findall(r'\bmodel[ \t]+"?([A-Za-z0-9._-]+)"?(?=[ \t]*[,;)])', first, re.I)
        codename = re.findall(r'\b(?:device|codename)[ \t]+"?([A-Za-z0-9._-]+)"?(?=[ \t]*[,;)])', first, re.I)
        return (model[0], codename[0]) if len(model) == len(codename) == 1 else None
    p_id, v_id = identity(p), identity(v)
    if p_id is None or p_id != v_id:
        return None
    fp = primary_report_evidence(primary).get("primaryFirmwareIdentity", {}).get("fingerprint")
    if not fp or fp.split("/", 2)[2].split(":", 1)[0] != p_id[1]:
        return None
    p_sdk = set(re.findall(r"\b(?:SDK|API)\s+(\d+)\b", p, re.I))
    v_sdk = set(re.findall(r"\b(?:SDK|API)\s+(\d+)\b", v, re.I))
    if len(p_sdk) != 1 or len(v_sdk) != 1 or p_sdk == v_sdk or not re.search(r"\bfirmware\s+[A-Z0-9]+[.][0-9]", v):
        return None
    versions = {7: 24, 8: 26, 9: 28, 10: 29, 11: 30, 12: 31, 13: 33, 14: 34, 15: 35, 16: 36}
    sdk = versions.get(int(filename[1]))
    return sdk if v_sdk == {str(sdk)} else None


def build_catalog(source_dir: Path, imported_at: str | None = None) -> dict[str, Any]:
    examples = source_dir / "examples"
    if not examples.is_dir():
        raise ValueError(f"Не найдена папка examples в {source_dir}")
    profiles: list[dict[str, Any]] = []
    observations: dict[str, dict[str, Any]] = defaultdict(lambda: {
        "packageName": "", "label": "", "description": "", "group": "Другое",
        "observedInModels": set(), "observedInLists": set(), "sourceComments": set(),
    })
    for folder in sorted(path for path in examples.iterdir() if path.is_dir()):
        tv_path = folder / "tv.json"
        if not tv_path.is_file():
            continue
        tv = read_json(tv_path)
        profile = extract_metadata(folder, tv, folder.name)
        lists = []
        for list_path in sorted(folder.glob("debloat*.txt")):
            packages = parse_debloat(list_path)
            variant = "primary" if list_path.name == "debloat.txt" else list_path.stem.removeprefix("debloat-")
            separate_sdk = separate_android_variant(folder / "debloat.txt", list_path) if variant != "primary" else None
            lists.append({
                "id": variant,
                "sourceFile": list_path.name,
                "packages": [item["packageName"] for item in packages],
                **primary_safety_notes(list_path),
                **({"separateAndroidSdk": separate_sdk} if separate_sdk else {}),
            })
            for item in packages:
                aggregate = observations[item["packageName"]]
                aggregate["packageName"] = item["packageName"]
                aggregate["label"] = aggregate["label"] or item["label"]
                aggregate["description"] = aggregate["description"] or item["description"]
                if aggregate["group"] == "Другое":
                    aggregate["group"] = item["group"]
                aggregate["observedInModels"].add(folder.name)
        primary = next((entry for entry in lists if entry["id"] == "primary"), None)
        profile["packages"] = primary["packages"] if primary else []
        profile.update(primary_safety_notes(folder / "debloat.txt"))
        profile.update(primary_report_evidence(folder / "debloat.txt"))
        if any(entry.get("separateAndroidSdk") for entry in lists):
            # tv.json may describe both builds and name the *alternate* as
            # firmware. The explicitly separate primary fingerprint is stronger.
            fw = profile["primaryFirmwareIdentity"]
            release = fw["fingerprint"].split("/", 2)[2].split(":", 1)[1].split("/", 1)[0]
            profile["android"] = profile["androidVersion"] = f"Android TV {release}"
            profile["firmware"] = f'{fw["buildId"]}/{fw["incremental"]}'
        profile["additionalLists"] = [entry for entry in lists if entry["id"] != "primary"]
        profile["packageListFiles"] = [entry["sourceFile"] for entry in lists]
        profile["evidenceType"] = "upstream_owner_debloat_record"
        profile["safetyNote"] = (
            "Пакеты перечислены в списке отключения автора для этой записи/прошивки. "
            "Это не универсальная гарантия и не подтверждение GREEN в RFTV. "
            "Проверяйте точную модель, прошивку, наличие пакета и зависимости."
        )
        profiles.append(profile)

    common = []
    for package in sorted(observations):
        item = observations[package]
        common.append({
            "packageName": package,
            "label": item["label"] or package,
            "description": item["description"] or "Назначение не установлено по открытым заметкам источника.",
            "group": item["group"],
            "observedInModelCount": len(item["observedInModels"]),
            "status": "reference_only_not_universally_safe",
        })
    try:
        source_revision = subprocess.run(
            ["git", "-C", str(source_dir), "rev-parse", "HEAD"],
            check=True, capture_output=True, text=True
        ).stdout.strip()
    except (OSError, subprocess.CalledProcessError):
        source_revision = None
    return {
        "schemaVersion": 2,
        "source": SOURCE_URL,
        "sourceBranch": "main",
        "sourceRevision": source_revision,
        "license": "MIT",
        "copyright": "Copyright (c) 2026 Gathin",
        "importedAt": imported_at or datetime.now(timezone.utc).date().isoformat(),
        "profileCount": len(profiles),
        "packageCount": len(common),
        "safetyNote": (
            "Все данные CleanYourTV — справочные наблюдения владельцев конкретных устройств. "
            "Попадание пакета в список отключения на одной модели не означает безопасность на другой. "
            "Импортированные записи никогда не устанавливают verifiedOptional, confidenceHigh или "
            "dependenciesVerified; они остаются false. GREEN требует отдельного точного профиля "
            "и независимой проверки RFTV. RED-защита платформы всегда имеет приоритет."
        ),
        "profiles": profiles,
        "commonPackages": common,
    }


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--source-dir", type=Path, required=True, help="Путь к локальному checkout CleanYourTV")
    parser.add_argument("--output", type=Path, default=Path("app/src/main/assets/tv_manager/tv_profiles.json"))
    parser.add_argument("--license-output", type=Path, default=Path("app/src/main/assets/tv_manager/LICENSE"))
    parser.add_argument("--notice-output", type=Path, default=Path("app/src/main/assets/tv_manager/NOTICE"))
    parser.add_argument("--min-profiles", type=int, default=400, help="Минимум профилей для защиты от неполной выгрузки")
    args = parser.parse_args()

    license_path = args.source_dir / "LICENSE"
    if not license_path.is_file():
        print(f"ERROR: upstream MIT LICENSE not found: {license_path}", file=sys.stderr)
        return 2
    catalog = build_catalog(args.source_dir)
    if catalog["profileCount"] < args.min_profiles:
        print(
            f"ERROR: only {catalog['profileCount']} profiles found; expected at least "
            f"{args.min_profiles}; refusing to overwrite catalogue",
            file=sys.stderr,
        )
        return 3
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.license_output.parent.mkdir(parents=True, exist_ok=True)
    args.notice_output.parent.mkdir(parents=True, exist_ok=True)
    # A same-revision re-import with identical semantic fields must not create
    # an apparent update just by reordering JSON keys or changing importedAt.
    if args.output.is_file():
        previous = read_json(args.output)
        if {k: v for k, v in previous.items() if k != "importedAt"} == {k: v for k, v in catalog.items() if k != "importedAt"}:
            catalog = previous
    args.output.write_text(json.dumps(catalog, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    shutil.copyfile(license_path, args.license_output)
    args.notice_output.write_text(
        "CleanYourTV reference data\n\n"
        f"Source: {SOURCE_URL}\n"
        "Copyright: Copyright (c) 2026 Gathin\n"
        "License: MIT (see LICENSE)\n\n"
        "This catalogue is an adaptation of device-specific owner reports. A package listed for disable "
        "on one exact device/firmware is not universally safe. All imported entries are reference-only; "
        "none grants RFTV GREEN status or permission to disable a package. Exact device matching, "
        "platform RED protection and independent dependency verification remain mandatory.\n",
        encoding="utf-8",
    )
    print(f"Generated {args.output}: {catalog['profileCount']} profiles, {catalog['packageCount']} distinct packages")
    print(f"Copied upstream MIT license to {args.license_output}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
