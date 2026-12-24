#!/usr/bin/env python3
"""
Weekly automated updater for LifeBalanceApp (runs every Friday via GitHub Actions Cron).

Supports all 9 Discover categories:
- Food: buffet, hotel_buffet, rooftop, cafe, dinner
- Activities: event, workshop, volunteer, cruise
And all 9 Event Venues:
- true_digital_cloud11, bitec, qsncc, ctw, paragon, seacon, lumpini, impact, other_venue

Priority of data sources (zero hardcoded secrets):
1. WEEKLY_EVENTS_FEED_URL (GitHub Secret / Variable, e.g. Google Apps Script Web App URL)
2. GEMINI_API_KEY (GitHub Secret) -> curates fresh weekly Bangkok events across all major venues
3. Built-in seasonal rotation & expiry filter using scripts/weekly_places_pool.json
"""

from __future__ import annotations

import datetime as dt
import json
import os
import sys
import urllib.error
import urllib.request
from pathlib import Path
from zoneinfo import ZoneInfo

BANGKOK_TZ = ZoneInfo("Asia/Bangkok")
ROOT_DIR = Path(__file__).resolve().parent.parent
ASSET_JSON_PATH = ROOT_DIR / "app" / "src" / "main" / "assets" / "life_plan_data.json"
EXPORT_JSON_PATH = ROOT_DIR / "gravity_export" / "life_plan_data.json"
POOL_JSON_PATH = ROOT_DIR / "scripts" / "weekly_places_pool.json"

VALID_CATEGORIES = {
    "buffet",
    "hotel_buffet",
    "rooftop",
    "cafe",
    "dinner",
    "event",
    "workshop",
    "volunteer",
    "cruise",
}

VALID_VENUES = {
    "true_digital_cloud11",
    "bitec",
    "qsncc",
    "ctw",
    "paragon",
    "seacon",
    "lumpini",
    "impact",
    "other_venue",
    "",
}

EVERGREEN_CATEGORIES = {
    "buffet",
    "hotel_buffet",
    "rooftop",
    "cafe",
    "dinner",
    "cruise",
    "workshop",
}


def compute_week_label(today: dt.date) -> str:
    end_day = today + dt.timedelta(days=6)
    return f"{today.isoformat()} ถึง {end_day.isoformat()}"


def sanitize_place(raw: dict) -> dict | None:
    name = str(raw.get("name", "")).strip()
    category = str(raw.get("category", "")).strip().lower()
    if not name or category not in VALID_CATEGORIES:
        return None

    venue = str(raw.get("venue", "")).strip().lower()
    if venue not in VALID_VENUES:
        venue = "other_venue"

    trending_raw = raw.get("trending", True)
    trending = bool(trending_raw) if isinstance(trending_raw, bool) else str(trending_raw).lower() != "false"

    item = {
        "name": name,
        "category": category,
        "area": str(raw.get("area", "")).strip(),
        "hours": str(raw.get("hours", "")).strip(),
        "highlight": str(raw.get("highlight", "")).strip(),
        "map_query": str(raw.get("map_query", "")).strip() or name,
        "venue": venue or "other_venue",
        "trending": trending,
        "trend_tag": str(raw.get("trend_tag", "")).strip(),
    }
    return item


def fetch_from_custom_feed(feed_url: str) -> list[dict] | None:
    print("[weekly-update] Fetching custom feed from WEEKLY_EVENTS_FEED_URL...")
    req = urllib.request.Request(
        feed_url,
        headers={"Accept": "application/json", "Cache-Control": "no-cache"},
        method="GET",
    )
    with urllib.request.urlopen(req, timeout=20) as resp:
        payload = json.loads(resp.read().decode("utf-8"))

    raw_places = payload.get("discover_places") if isinstance(payload, dict) else payload
    if not isinstance(raw_places, list):
        return None

    cleaned = [p for item in raw_places if isinstance(item, dict) and (p := sanitize_place(item))]
    return cleaned if cleaned else None


def fetch_events_via_gemini(api_key: str, week_label: str) -> list[dict] | None:
    print("[weekly-update] Requesting weekly events/trends refresh via GEMINI_API_KEY...")
    endpoint = (
        "https://generativelanguage.googleapis.com/v1beta/models/"
        f"gemini-2.5-flash:generateContent?key={api_key}"
    )
    prompt = (
        f"สรุปอีเวนต์และกิจกรรมติดเทรนด์ในกรุงเทพฯ สำหรับสัปดาห์ {week_label} จำนวน 11 รายการ "
        "โดยต้องครอบคลุมสถานที่จัดงานแต่ละแห่งต่อไปนี้อย่างน้อยแห่งละ 1 รายการ (category='event'): "
        "true_digital_cloud11 (True Digital Park / Cloud 11), bitec (ไบเทค บางนา), "
        "qsncc (ศูนย์ฯ สิริกิติ์), ctw (เซ็นทรัลเวิลด์), paragon (สยามพารากอน), "
        "seacon (ซีคอนสแควร์), lumpini (สวนลุมพินี), impact (อิมแพ็ค เมืองทองธานี), other_venue "
        "และเพิ่มกิจกรรมจิตอาสา (category='volunteer') อีก 2 รายการ "
        "ตอบเป็น JSON Array ของ object ที่มีฟิลด์: "
        "name, category, area, hours, highlight, map_query, venue, trending (true), trend_tag"
    )
    body = json.dumps(
        {
            "contents": [{"parts": [{"text": prompt}]}],
            "generationConfig": {
                "responseMimeType": "application/json",
                "temperature": 0.3,
            },
        }
    ).encode("utf-8")

    req = urllib.request.Request(
        endpoint,
        data=body,
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    with urllib.request.urlopen(req, timeout=30) as resp:
        result = json.loads(resp.read().decode("utf-8"))

    candidates = result.get("candidates") or []
    if not candidates:
        return None
    text = candidates[0].get("content", {}).get("parts", [{}])[0].get("text", "")
    parsed = json.loads(text)
    items = parsed if isinstance(parsed, list) else parsed.get("discover_places", [])
    cleaned = [
        p
        for item in items
        if isinstance(item, dict)
        and (p := sanitize_place(item))
        and p["category"] in {"event", "volunteer"}
    ]
    return cleaned if len(cleaned) >= 6 else None


def rotate_from_local_pool(today: dt.date) -> tuple[list[dict], list[dict]]:
    if not POOL_JSON_PATH.exists():
        return [], []
    pool = json.loads(POOL_JSON_PATH.read_text(encoding="utf-8"))
    iso_week = today.isocalendar().week

    active_events: list[dict] = []
    for entry in pool.get("seasonal_events", []):
        valid_until = entry.get("valid_until")
        if valid_until and dt.date.fromisoformat(valid_until) < today:
            continue
        months = entry.get("months") or list(range(1, 13))
        if today.month not in months:
            continue
        sanitized = sanitize_place(entry)
        if sanitized:
            active_events.append(sanitized)

    volunteers = [
        p for entry in pool.get("volunteer_pool", []) if (p := sanitize_place(entry))
    ]
    if len(volunteers) > 2:
        v_offset = iso_week % len(volunteers)
        v_doubled = volunteers + volunteers
        selected_volunteers = v_doubled[v_offset : v_offset + 2]
    else:
        selected_volunteers = volunteers

    return active_events, selected_volunteers


def main() -> int:
    source_path = ASSET_JSON_PATH if ASSET_JSON_PATH.exists() else EXPORT_JSON_PATH
    if not source_path.exists():
        print("ERROR: life_plan_data.json not found.", file=sys.stderr)
        return 1

    data = json.loads(source_path.read_text(encoding="utf-8"))
    now_bkk = dt.datetime.now(BANGKOK_TZ)
    today = now_bkk.date()
    week_label = compute_week_label(today)

    meta = data.setdefault("meta", {})
    meta["version"] = meta.get("version") or "1.2.0"
    meta["updated_week"] = week_label
    meta["timezone"] = "Asia/Bangkok"

    rules = data.setdefault("rules", {})
    rules.setdefault("wind_down_time", "23:30")

    existing_places = [
        p for raw in data.get("discover_places", []) if (p := sanitize_place(raw))
    ]
    evergreen_places = [
        p for p in existing_places if p["category"] in EVERGREEN_CATEGORIES
    ]

    updated_places: list[dict] | None = None

    feed_url = os.environ.get("WEEKLY_EVENTS_FEED_URL", "").strip()
    if feed_url:
        try:
            feed_places = fetch_from_custom_feed(feed_url)
            if feed_places:
                has_evergreen = any(p["category"] in EVERGREEN_CATEGORIES for p in feed_places)
                updated_places = feed_places if has_evergreen else (evergreen_places + feed_places)
                print(f"[weekly-update] Loaded {len(updated_places)} places from custom feed.")
        except (urllib.error.URLError, TimeoutError, ValueError, KeyError) as exc:
            print(f"[weekly-update] Custom feed unavailable ({exc}), falling back...")

    gemini_key = os.environ.get("GEMINI_API_KEY", "").strip()
    if updated_places is None and gemini_key:
        try:
            ai_events = fetch_events_via_gemini(gemini_key, week_label)
            if ai_events:
                updated_places = evergreen_places + ai_events
                print(f"[weekly-update] Enriched {len(ai_events)} weekly events via Gemini API.")
        except (urllib.error.URLError, TimeoutError, ValueError, KeyError) as exc:
            print(f"[weekly-update] Gemini API fallback ({exc}), using local curated pool...")

    if updated_places is None:
        events, volunteers = rotate_from_local_pool(today)
        if events or volunteers:
            dining_and_cruise = [
                p for p in evergreen_places if p["category"] != "workshop"
            ]
            workshops = [p for p in evergreen_places if p["category"] == "workshop"]
            updated_places = dining_and_cruise + events + workshops + volunteers
            print(
                f"[weekly-update] Updated {len(events)} venue events and "
                f"{len(volunteers)} volunteer items for week {week_label}."
            )
        else:
            updated_places = existing_places

    data["discover_places"] = updated_places

    formatted = json.dumps(data, ensure_ascii=False, indent=2) + "\n"
    ASSET_JSON_PATH.parent.mkdir(parents=True, exist_ok=True)
    EXPORT_JSON_PATH.parent.mkdir(parents=True, exist_ok=True)
    ASSET_JSON_PATH.write_text(formatted, encoding="utf-8")
    EXPORT_JSON_PATH.write_text(formatted, encoding="utf-8")

    print(f"[weekly-update] Successfully updated JSON files for week: {week_label}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
