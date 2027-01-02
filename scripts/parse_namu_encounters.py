#!/usr/bin/env python3
"""나무위키 「서울 2033 랜덤 인카운터」 정리 마크다운에서 본문 요약이 있는 신규 고유 인카운터를 뽑아
앱 오프라인 자산 `app/src/main/assets/community/namu_encounters_ext.json` 을 만든다.

입력: attachments/2027-01-02/namu-random-encounters-*.md (저장소 밖 첨부 파일, 2027-01-02 수집)
출력: app/src/main/assets/community/namu_encounters_ext.json

원칙
  - 포함: `## 확장팩 인카운터` 아래 `### N. 확장팩` -> `####`/`#####`/`######` 소제목(본문 요약 있음)
          + `## 기본 인카운터` -> `### 최근 추가 절 — 「7. 쥐 떼」` 아래 소제목.
  - 제외: `### 기본 인카운터 전체 항목` (제목만 있는 목록).
  - 중복 제거: 제목 정규화(소제목 번호 접두어 제거, 괄호 및 내용 제거, 문장부호·공백 제거, 소문자, NFC)가
          기존 나무위키 46건(assets/events/*.json) 또는 부록 A(seore_encounters.json 336건)와 겹치는 항목,
          그리고 파일 안에서 앞에 이미 나온 항목과 겹치는 항목은 뺀다.
  - 사실 보존: 확장팩명, 소제목 원문(번호 포함), 출처 namu.wiki URL, 문서 최근 수정일, 확률 원문
          (`- 확률:` 값 그대로, 없으면 "미확인"), 요약 본문(`- 내용:` 값 그대로)을 옮긴다.
  - 확률 숫자는 인게임 확정값이 아니라 위키 원문 표기다(displayed/guide/measured 는 모두 null).
  - 추정·창작 값 없음.

사용:
  python3 scripts/parse_namu_encounters.py --source <정리.md> [--repo-root .] [--out <dir>]
"""
from __future__ import annotations

import argparse
import json
import re
import unicodedata
from pathlib import Path
from typing import Any

COLLECTED_AT = "2027-01-02"
SOURCE_TYPE = "namu_wiki_summary"
NATURE = (
    "나무위키 원문을 namu.moe 미러에서 읽어 200자 안팎으로 줄인 요약 정리(2027-01-02 수집). "
    "인게임 화면 대조 미실시 — 게임 화면·최신 패치와 다를 수 있음."
)
UNCERTAINTY = (
    "위키 요약이라 원문 전문이 아니고 인게임 대조를 하지 않음. 확률 숫자는 원문에 적힌 퍼센트 표기를 그대로 "
    "옮긴 것이며 추정·확정하지 않음. 문서마다 최근 수정일이 다름(source.docLastModified)."
)

HEADING_RE = re.compile(r"^(#{1,6}) (.*)$")
NUMBER_PREFIX_RE = re.compile(r"^\d+(?:\.\d+)*\.?\s+")
PAREN_RE = re.compile(r"\([^()]*\)|（[^（）]*）")
CHANCE_FORMAT_RE = re.compile(r"^(\d+(?:\.\d+)?)%(?:\s*,\s*(\d+(?:\.\d+)?)%)*$")
DOC_LINE_RE = re.compile(r"^-\s*문서:\s*\[(.+?)\]\((https?://[^)]+)\)\s*$")
MODIFIED_RE = re.compile(r"^-\s*최근\s*수정:\s*(.+?)\s*$")
OVERVIEW_RE = re.compile(r"^-\s*개요:\s*(.*)$")


def strip_number(title_raw: str) -> str:
    """소제목 원문에서 '2.1. ' 같은 번호 접두어만 뗀 표시 제목."""
    return NUMBER_PREFIX_RE.sub("", title_raw).strip()


def norm_title(text: str) -> str:
    """제목 정규화: 괄호(및 내용)·문장부호·공백 제거, 소문자, NFC."""
    s = unicodedata.normalize("NFC", text)
    s = strip_number(s)
    s = PAREN_RE.sub("", s)
    s = re.sub(r"[\W_]+", "", s, flags=re.UNICODE)
    return s.lower()


def load_existing(repo_root: Path) -> tuple[dict[str, list[str]], dict[str, list[str]]]:
    """기존 데이터의 정규화 제목 -> 원래 제목 목록. (namu 46건, seore 336건)"""
    namu: dict[str, list[str]] = {}
    seore: dict[str, list[str]] = {}

    events_dir = repo_root / "app" / "src" / "main" / "assets" / "events"
    for path in sorted(events_dir.glob("*.json")):
        data = json.loads(path.read_text(encoding="utf-8"))
        title = data["event"]["title"]
        # 기존 나무위키 46건은 '제목 — 부제' 형태가 있어 본제목도 함께 견준다.
        for variant in (title, title.split(" — ")[0]):
            key = norm_title(variant)
            if key:
                namu.setdefault(key, []).append(title)

    seore_path = repo_root / "app" / "src" / "main" / "assets" / "community" / "seore_encounters.json"
    if seore_path.is_file():
        data = json.loads(seore_path.read_text(encoding="utf-8"))
        for e in data.get("encounters", []):
            key = norm_title(e["title"])
            if key:
                seore.setdefault(key, []).append(f"{e['id']}: {e['title']}")
    return namu, seore


def parse_source(text: str) -> tuple[list[dict[str, Any]], list[dict[str, Any]]]:
    """문서를 확장팩/기본 구역으로 나눠 소제목 블록을 뽑는다.

    반환: (문서 목록, 항목 목록). 각 항목은 pack 메타와 원문 제목·확률·내용을 보존한다.
    """
    lines = text.split("\n")

    def next_heading(i: int) -> int:
        j = i + 1
        while j < len(lines) and not HEADING_RE.match(lines[j]):
            j += 1
        return j

    documents: list[dict[str, Any]] = []
    entries: list[dict[str, Any]] = []

    section = None
    pack: dict[str, Any] | None = None
    i = 0
    while i < len(lines):
        line = lines[i]
        if line.startswith("## 확장팩 인카운터"):
            section = "expansion"
            i += 1
            continue
        if line.startswith("## 기본 인카운터"):
            section = "basic"
            # 기본 인카운터 문서 메타(문서·최근 수정)는 바로 아래 줄들에 있다.
            doc = {
                "key": "basic",
                "label": "기본 인카운터",
                "document": "기본 인카운터",
                "url": "",
                "lastModified": "",
                "overview": "",
                "section": "basic",
                "order": 0,
            }
            k = i + 1
            while k < len(lines) and not HEADING_RE.match(lines[k]):
                d = DOC_LINE_RE.match(lines[k])
                m = MODIFIED_RE.match(lines[k])
                o = OVERVIEW_RE.match(lines[k])
                if d:
                    doc["label"] = d.group(1).strip()
                    doc["url"] = d.group(2).strip()
                elif m:
                    doc["lastModified"] = m.group(1).strip()
                elif o:
                    doc["overview"] = o.group(1).strip()
                k += 1
            documents.append(doc)
            pack = {"key": "basic", "label": "기본 인카운터", "labelRaw": "## 기본 인카운터", "order": 0, "document": doc}
            i += 1
            continue

        m = HEADING_RE.match(line)
        if section == "expansion" and m and len(m.group(1)) == 3 and NUMBER_PREFIX_RE.match(m.group(2)):
            # `### N. 확장팩명`
            label_raw = m.group(2).strip()
            order = len([d for d in documents if d["section"] == "expansion"]) + 1
            doc = {
                "key": f"exp_{order:02d}",
                "label": strip_number(label_raw),
                "document": strip_number(label_raw),
                "number": NUMBER_PREFIX_RE.match(label_raw).group(0).strip().rstrip("."),
                "labelRaw": label_raw,
                "url": "",
                "lastModified": "",
                "overview": "",
                "section": "expansion",
                "order": order,
            }
            k = i + 1
            while k < len(lines) and not HEADING_RE.match(lines[k]):
                d = DOC_LINE_RE.match(lines[k])
                md = MODIFIED_RE.match(lines[k])
                o = OVERVIEW_RE.match(lines[k])
                if d:
                    doc["url"] = d.group(2).strip()
                elif md:
                    doc["lastModified"] = md.group(1).strip()
                elif o:
                    doc["overview"] = o.group(1).strip()
                k += 1
            documents.append(doc)
            pack = {"key": doc["key"], "label": doc["label"], "labelRaw": label_raw, "order": order, "document": doc}
            i += 1
            continue

        if section == "basic" and m and len(m.group(1)) == 3:
            # `### 최근 추가 절 — 「7. 쥐 떼」` 는 포함, `### 기본 인카운터 전체 항목` 은 제외
            heading = m.group(2).strip()
            if heading.startswith("기본 인카운터 전체 항목"):
                break
            pack = {"key": "basic", "label": "기본 인카운터", "labelRaw": heading, "order": 0,
                    "document": documents[-1]}
            i += 1
            continue

        if pack is not None and section in ("expansion", "basic") and m and 4 <= len(m.group(1)) <= 6:
            level = len(m.group(1))
            title_raw = m.group(2).strip()
            j = next_heading(i)
            block = lines[i + 1:j]
            chance_raw = None
            content_raw = None
            raw_lines = []
            for b in block:
                s = b.strip()
                if not s:
                    continue
                raw_lines.append(b.rstrip())
                if s.startswith("- 확률:"):
                    chance_raw = s.split(":", 1)[1].strip()
                elif s.startswith("- 내용:"):
                    content_raw = s.split(":", 1)[1].strip()
            if chance_raw is None or content_raw is None:
                raise SystemExit(f"확률/내용 줄이 없는 소제목: {title_raw}")
            entries.append({
                "section": section,
                "pack": pack,
                "headingLevel": level,
                "titleRaw": title_raw,
                "title": strip_number(title_raw),
                "chanceRaw": chance_raw,
                "summary": content_raw,
                "rawBody": "\n".join(raw_lines),
                "line": i + 1,
            })
            i = j
            continue

        i += 1

    return documents, entries


def parse_chance(raw: str) -> dict[str, Any]:
    raw = raw.strip()
    if raw == "미확인" or raw == "":
        return {
            "displayed": None,
            "guide": None,
            "measured": None,
            "status": "미확인",
            "raw": "미확인",
            "percents": [],
            "note": "원문에 확률 숫자 표기가 없어 미확인으로 둠.",
        }
    if not CHANCE_FORMAT_RE.match(raw):
        raise SystemExit(f"예상 밖 확률 표기: {raw!r}")
    percents = [float(x) for x in re.findall(r"(\d+(?:\.\d+)?)%", raw)]
    return {
        "displayed": None,
        "guide": None,
        "measured": None,
        "status": "원문표기",
        "raw": raw,
        "percents": percents,
        "note": "위키 원문에 적힌 퍼센트 표기를 그대로 옮김 — 인게임 표시값·확정값·실측치 아님.",
    }


def tokens_for_keywords(text: str) -> list[str]:
    s = re.sub(r"[,.!?;:'\"“”‘’()\[\]{}<>·/\\|~`]+", " ", text)
    return [t for t in s.split() if len(t) >= 1]


def dedupe(items: list[str]) -> list[str]:
    out: list[str] = []
    seen: set[str] = set()
    for it in items:
        v = it.strip()
        if not v or v in seen:
            continue
        seen.add(v)
        out.append(v)
    return out


def build(source: Path, repo_root: Path) -> dict[str, Any]:
    text = source.read_text(encoding="utf-8")
    documents, entries = parse_source(text)
    namu_existing, seore_existing = load_existing(repo_root)

    total_parsed = len(entries)
    expansion_parsed = sum(1 for e in entries if e["section"] == "expansion")
    basic_parsed = total_parsed - expansion_parsed

    # 1) 파일 안 중복 제거(정규화 제목이 앞서 나온 적 있으면 제외)
    unique_entries: list[dict[str, Any]] = []
    seen_in_file: dict[str, str] = {}
    within_dups: list[dict[str, str]] = []
    for e in entries:
        n = norm_title(e["title"])
        if not n:
            raise SystemExit(f"정규화 제목이 비었음: {e['titleRaw']}")
        if n in seen_in_file:
            within_dups.append({"titleRaw": e["titleRaw"], "pack": e["pack"]["label"],
                                "duplicateOf": seen_in_file[n]})
            continue
        seen_in_file[n] = f"{e['pack']['label']} / {e['titleRaw']}"
        unique_entries.append(e)

    # 2) 기존 namu 46건 · seore 336건과 겹치는 항목 제외
    kept: list[dict[str, Any]] = []
    existing_dups: list[dict[str, str]] = []
    for e in unique_entries:
        n = norm_title(e["title"])
        if n in namu_existing:
            existing_dups.append({"titleRaw": e["titleRaw"], "pack": e["pack"]["label"], "matched": "namu:" + namu_existing[n][0]})
            continue
        if n in seore_existing:
            existing_dups.append({"titleRaw": e["titleRaw"], "pack": e["pack"]["label"], "matched": "seore:" + seore_existing[n][0]})
            continue
        kept.append(e)

    # 3) 출력 항목 구성
    encounters: list[dict[str, Any]] = []
    pack_counts: dict[str, int] = {}
    counters = {"expansion": 0, "basic": 0}
    for e in kept:
        doc = e["pack"]["document"]
        counters[e["section"]] += 1
        prefix = "exp" if e["section"] == "expansion" else "basic"
        width = 4 if e["section"] == "expansion" else 3
        eid = f"namu_ext_{prefix}_{counters[e['section']]:0{width}d}"
        pack_counts[e["pack"]["key"]] = pack_counts.get(e["pack"]["key"], 0) + 1
        chance = parse_chance(e["chanceRaw"])
        title = e["title"]
        keywords = dedupe(
            [title, e["pack"]["label"]] + tokens_for_keywords(title) + [e["titleRaw"]]
        )
        encounters.append({
            "id": eid,
            "pack": e["pack"]["key"],
            "packLabel": e["pack"]["label"],
            "packLabelRaw": e["pack"]["labelRaw"],
            "sourceDocument": e["section"],
            "headingLevel": e["headingLevel"],
            "title": title,
            "titleRaw": e["titleRaw"],
            "summary": e["summary"],
            "rawBody": e["rawBody"],
            "keywords": keywords,
            "chance": chance,
            "source": {
                "url": doc["url"],
                "checkedAt": COLLECTED_AT,
                "docLastModified": doc["lastModified"],
                "sourceType": SOURCE_TYPE,
                "nature": NATURE,
            },
            "relatedNamuIds": [],
            "crossSourceNote": None,
        })

    packs = []
    for d in documents:
        packs.append({
            "key": d["key"],
            "label": d["label"],
            "labelRaw": d.get("labelRaw", d["label"]),
            "order": d["order"],
            "document": d["section"],
            "url": d["url"],
            "lastModified": d["lastModified"],
            "encounterCount": pack_counts.get(d["key"], 0),
        })

    numeric_included = sum(1 for e in encounters if e["chance"]["status"] == "원문표기")
    dedupe_stats = {
        "totalParsed": total_parsed,
        "expansionParsed": expansion_parsed,
        "basicParsed": basic_parsed,
        "withinFileDuplicatesRemoved": len(within_dups),
        "existingOverlapRemoved": len(existing_dups),
        "existingOverlapNamu": sum(1 for d in existing_dups if d["matched"].startswith("namu:")),
        "existingOverlapSeore": sum(1 for d in existing_dups if d["matched"].startswith("seore:")),
        "uniqueAfterWithinFileDedupe": len(unique_entries),
        "includedNewUnique": len(encounters),
        "numericChanceIncluded": numeric_included,
        "unconfirmedChanceIncluded": len(encounters) - numeric_included,
        "normalization": "NFC, 소제목 번호 접두어 제거, 괄호 및 내용 제거, 문장부호·공백 제거, 소문자",
        "withinFileDuplicateExamples": within_dups[:20],
        "existingOverlapExamples": existing_dups[:20],
    }

    return {
        "schemaVersion": 1,
        "dataset": "namu_encounters_ext",
        "title": "나무위키 서울 2033 랜덤 인카운터 — 확장팩·기본 「7. 쥐 떼」 본문 요약 신규 고유 항목",
        "collectedAt": COLLECTED_AT,
        "sourceType": SOURCE_TYPE,
        "sourceTypeNote": "나무위키 원문을 namu.moe 미러에서 읽어 요약한 자료. 인게임 화면 대조 미실시(인게임 미대조 위키 요약).",
        "attribution": {
            "source": "namu.wiki — 서울 2033/랜덤 인카운터/확장팩 인카운터(하위 확장팩 문서) 및 서울 2033/랜덤 인카운터/기본 인카운터",
            "nature": NATURE,
            "uncertainty": UNCERTAINTY,
        },
        "chancePolicy": (
            "displayed/guide/measured 는 모두 null(인게임 미확인). chance.raw 는 위키 원문 '- 확률:' 표기를 그대로, "
            "숫자가 없으면 '미확인'. chance.percents 는 raw 에서 뽑은 퍼센트 숫자 배열(원문 표기 그대로)."
        ),
        "dedupe": dedupe_stats,
        "documents": [
            {
                "key": d["key"],
                "label": d["label"],
                "document": d["label"] if d["section"] == "basic" else f"서울 2033/랜덤 인카운터/확장팩 인카운터/{d['label']}",
                "section": d["section"],
                "url": d["url"],
                "lastModified": d["lastModified"],
            }
            for d in documents
        ],
        "packs": packs,
        "encounters": encounters,
    }


def write_json(path: Path, data: Any) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(data, ensure_ascii=False, indent=1)
    path.write_text(text + "\n", encoding="utf-8")


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--source", required=True)
    ap.add_argument("--repo-root", default=str(Path(__file__).resolve().parent.parent))
    ap.add_argument("--out", default=None)
    args = ap.parse_args()
    repo_root = Path(args.repo_root).resolve()
    out_dir = Path(args.out).resolve() if args.out else repo_root / "app/src/main/assets/community"
    data = build(Path(args.source), repo_root)
    out_path = out_dir / "namu_encounters_ext.json"
    write_json(out_path, data)
    d = data["dedupe"]
    print(f"[ok] wrote {out_path}")
    print(f"  전체 파싱: {d['totalParsed']} (확장팩 {d['expansionParsed']} + 기본 최근 추가 절 {d['basicParsed']})")
    print(f"  파일 내 중복 제거: {d['withinFileDuplicatesRemoved']} → 고유 {d['uniqueAfterWithinFileDedupe']}")
    print(f"  기존 자료와 제목 겹침 제외: {d['existingOverlapRemoved']} (namu {d['existingOverlapNamu']} + seore {d['existingOverlapSeore']})")
    print(f"  최종 신규 고유: {d['includedNewUnique']} (확률 숫자 포함 {d['numericChanceIncluded']}, 미확인 {d['unconfirmedChanceIncluded']})")
    print(f"  문서 {len(data['documents'])}개(확장팩 {len(data['packs']) - 1} + 기본 1) · 확장팩 항목 {sum(p['encounterCount'] for p in data['packs'] if p['document'] == 'expansion')}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
