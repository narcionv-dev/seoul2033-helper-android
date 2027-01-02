#!/usr/bin/env python3
"""「서울 2033 통합 공략 프롬프트(2027-01-02)」 마크다운을 앱 오프라인 자산 JSON으로 변환한다.

입력: attachments/2027-01-02/seoul2033-integrated-prompt-2027-01-02-*.md (저장소 밖 첨부 파일)
출력: app/src/main/assets/community/
  - seore_encounters.json      부록 A. 서울 통신망(seore.org) 랜덤 인카운터 336건
  - guides_appendix_b.json     부록 B. 보완 공략 문서 6개(머리말 + 5개 주제)
  - guides_appendix_c.json     부록 C. 디시인사이드 공략 글 13개(본문 11 + 이미지 글 2 미확인) + 제외 글 1
  - integrated_conflicts.json  자료 간 수치·서술 충돌 기록(양쪽 모두 보존)

원칙
  - 추정값을 만들지 않는다. 원문에 있는 문장·숫자만 옮긴다.
  - 표시 확률(displayed)·실측(measured)·가이드 확정값(guide)은 모두 null(미확인)로 두고,
    위키 원문에 숫자 확률(%)이 적힌 문장만 numericMentions/guideNote 로 분리한다.
  - 원문 본문(rawBody / rawMarkdown)을 통째로 보존해 파서가 놓친 정보가 없게 한다.
  - 기존 나무위키 실데이터(assets/events/*.json, 46건)는 읽기만 하고 수정하지 않는다.
    제목이 겹치는 부록 A 항목에는 relatedNamuIds(병렬 출처)만 표시한다.

사용:
  python3 scripts/parse_integrated_guide.py --source <통합공략.md> [--repo-root .]
"""
from __future__ import annotations

import argparse
import json
import re
import unicodedata
from pathlib import Path
from typing import Any

APPENDIX_A_DOC_KEYS = {
    "기본 인카운터": "basic",
    "랜덤 인카운터 (대형 스토리·위기·하드·레벨·기간한정)": "special",
    "조건부 인카운터": "conditional",
    "확장팩 인카운터": "expansion",
    "확장팩 인카운터 — 잠실 칼리파": "jamsil",
}

COLLECTED_AT = "2027-01-02"
ISO_DATE_RE = re.compile(r"^\d{4}-\d{2}-\d{2}$")

BULLET_RE = re.compile(r"^(\s*)(\*+|\d+[.)])\s*(.*)$")
BOLD_LABEL_RE = re.compile(r"^\*\*(.+?)\*\*\s*(.*)$")
PAREN_TAIL_RE = re.compile(r"^(.*?)\s*\(([^()]*)\)\s*$")
PERCENT_RE = re.compile(r"\d+(?:\.\d+)?\s*%")
ANCHOR_RE = re.compile(r"\[anchor\(([^)]*)\)\]")
SOURCE_TAG_RE = re.compile(r"\[출처:\s*(https?://[^\]]+)\]")
POST_NO_RE = re.compile(r"글\s*(\d+)")
POST_DATE_RE = re.compile(r"\((\d{4}-\d{2}-\d{2})")
POST_AUTHOR_RE = re.compile(r"\((\d{4}-\d{2}-\d{2}),\s*([^)]+)\)")


# ---------------------------------------------------------------------------
# 공통 텍스트 유틸
# ---------------------------------------------------------------------------

def strip_md(text: str) -> str:
    """화면·검색용 표시 문자열. 원문은 rawBody/rawMarkdown 에 따로 보존한다."""
    s = ANCHOR_RE.sub("", text)
    s = s.replace("**", "").replace("~~", "").replace("`", "")
    s = re.sub(r"\s+", " ", s)
    return s.strip()


def is_hr(line: str) -> bool:
    return line.strip() == "---"


def is_heading(line: str) -> bool:
    return line.lstrip().startswith("#")


def bullet_match(line: str):
    """위키 불릿만 판별한다. 들여쓰기 0의 `**굵은 문단**`은 불릿이 아니라 문단으로 본다."""
    m = BULLET_RE.match(line)
    if not m:
        return None
    indent, marker, rest = m.group(1), m.group(2), m.group(3)
    if indent == "" and marker.startswith("**"):
        return None
    return m


def clean_title(raw: str) -> str:
    return strip_md(raw)


def tokens_for_keywords(text: str) -> list[str]:
    s = strip_md(text)
    s = re.sub(r"[,.!?;:'\"“”‘’()\[\]{}<>·/\\|~`]+", " ", s)
    return [t for t in s.split() if len(t) >= 1]


def dedupe(items: list[str], limit: int | None = None) -> list[str]:
    out: list[str] = []
    seen: set[str] = set()
    for item in items:
        v = item.strip()
        if not v or v in seen:
            continue
        seen.add(v)
        out.append(v)
        if limit is not None and len(out) >= limit:
            break
    return out


# ---------------------------------------------------------------------------
# 기존 나무위키 46건과 제목 병렬 출처 판별
# ---------------------------------------------------------------------------

def norm_title(s: str) -> str:
    s = ANCHOR_RE.sub("", s)
    s = re.sub(r"\(.*?\)", "", s)
    s = re.sub(r"[\s\-—–/·,:]+", "", s)
    return unicodedata.normalize("NFC", s).strip()


def load_namu_index(repo_root: Path) -> list[dict[str, str]]:
    events_dir = repo_root / "app" / "src" / "main" / "assets" / "events"
    out: list[dict[str, str]] = []
    if not events_dir.is_dir():
        return out
    for path in sorted(events_dir.glob("*.json")):
        data = json.loads(path.read_text(encoding="utf-8"))
        title = data["event"]["title"]
        out.append({"id": data["id"], "title": title, "base": title.split(" — ")[0]})
    return out


def related_namu_ids(title: str, namu: list[dict[str, str]]) -> list[str]:
    nt = norm_title(title)
    if not nt:
        return []
    hits: list[str] = []
    for item in namu:
        if nt == norm_title(item["base"]) or nt == norm_title(item["title"]):
            hits.append(item["id"])
    return hits


# ---------------------------------------------------------------------------
# 부록 A
# ---------------------------------------------------------------------------

def split_appendix_blocks(lines: list[str]) -> dict[str, tuple[int, int]]:
    """문서의 부록 경계를 찾는다."""
    idx = {}
    for i, line in enumerate(lines):
        if line.startswith("## 부록 A."):
            idx["a"] = i
        elif line.startswith("## 부록 B."):
            idx["b"] = i
        elif line.startswith("## 부록 C."):
            idx["c"] = i
    if not all(k in idx for k in ("a", "b", "c")):
        raise SystemExit("부록 A/B/C 경계를 찾지 못했습니다")
    return {"a": (idx["a"], idx["b"]), "b": (idx["b"], idx["c"]), "c": (idx["c"], len(lines))}


def parse_choices(body_lines: list[str]) -> list[dict[str, Any]]:
    """위키 불릿에서 항목(선택지·조건·결과)을 best-effort로 뽑는다. raw 는 원문 그대로."""
    raw_bullets: list[tuple[int, int, str, str, str]] = []  # (line_idx, indent, marker, content, raw)
    for i, line in enumerate(body_lines):
        m = bullet_match(line)
        if not m:
            continue
        indent, marker, content = m.group(1), m.group(2), m.group(3)
        raw_bullets.append((i, len(indent), marker, content.strip(), line.strip()))
    if not raw_bullets:
        return []
    min_indent = min(b[1] for b in raw_bullets)
    # 들여쓰기 깊이를 상대 단계(1..3)로 단순화
    def depth_for(indent: int) -> int:
        if indent <= min_indent + 1:
            return 1
        if indent <= min_indent + 3:
            return 2
        return 3

    choices: list[dict[str, Any]] = []
    for pos, (line_idx, indent, marker, content, raw) in enumerate(raw_bullets):
        next_line_idx = raw_bullets[pos + 1][0] if pos + 1 < len(raw_bullets) else len(body_lines)
        # 바로 뒤의 들여쓴 비불릿 줄을 detail 로 모은다(빈 줄에서 멈춤).
        detail_lines: list[str] = []
        for j in range(line_idx + 1, next_line_idx):
            nxt = body_lines[j]
            if not nxt.strip():
                break
            if bullet_match(nxt):
                break
            if is_heading(nxt) or is_hr(nxt):
                break
            if nxt[:1].isspace():
                detail_lines.append(strip_md(nxt))
            else:
                break
        detail = " ".join(x for x in detail_lines if x).strip()
        if not detail:
            # 다음 불릿 전까지의 비어있지 않은 첫 문장이 들여쓰기 없이 이어지는 경우(위키 들여쓰기 누락)
            for j in range(line_idx + 1, next_line_idx):
                nxt = body_lines[j]
                if not nxt.strip() or bullet_match(nxt) or is_heading(nxt) or is_hr(nxt):
                    continue
                prev_blank = j == 0 or not body_lines[j - 1].strip()
                if prev_blank and not nxt[:1].isspace():
                    continue
                if nxt[:1].isspace() or body_lines[j - 1][:1].isspace():
                    detail_lines.append(strip_md(nxt))
            detail = " ".join(x for x in detail_lines if x).strip()

        label = ""
        result_part = ""
        mb = BOLD_LABEL_RE.match(content)
        if mb:
            label_part = strip_md(mb.group(1))
            rest_after = mb.group(2).strip()
            dash_m = re.match(r"^[-–—:]\s*(.*)$", rest_after)
            if dash_m:
                # `**선택지** - 결과` 형태
                label = label_part
                result_part = strip_md(dash_m.group(1))
            elif rest_after.startswith("(") or rest_after.startswith("."):
                # `**선택지**(요구 조건) - 결과` 처럼 괄호·마침표가 라벨에 붙은 형태
                combined = strip_md(label_part + rest_after)
                parts = re.split(r"\s+[-–—]\s+", combined, maxsplit=1)
                if len(parts) == 2:
                    label, result_part = parts[0].strip(), parts[1].strip()
                else:
                    label = combined
            else:
                # 굵은 부분이 문장 일부인 경우(예: **손재주**가 있으면...)는 전체를 하나의 항목으로 본다.
                combined = strip_md(content)
                parts = re.split(r"\s+[-–—]\s+", combined, maxsplit=1)
                if len(parts) == 2:
                    label, result_part = parts[0].strip(), parts[1].strip()
                else:
                    label = combined
        else:
            text = strip_md(content)
            parts = re.split(r"\s+[-–—]\s+", text, maxsplit=1)
            if len(parts) == 2:
                label, result_part = parts[0].strip(), parts[1].strip()
            else:
                label = text
        requirements: list[str] = []
        mp = PAREN_TAIL_RE.match(label)
        if mp and mp.group(1).strip():
            inner = mp.group(2).strip()
            # 괄호 안이 짧은 요구 조건 목록일 때만 requirements 로 분리한다(긴 문장은 라벨의 일부로 둔다).
            if len(inner) <= 30 and not inner.endswith((".", "다", "요")):
                label = mp.group(1).strip()
                requirements = dedupe([x.strip() for x in inner.split("/") if x.strip()])
        label = label.strip()
        if not label and not result_part and not detail:
            continue
        choices.append({
            "label": label or strip_md(content),
            "requirements": requirements,
            "result": result_part,
            "detail": detail,
            "depth": depth_for(indent),
            "raw": raw,
        })
    return choices


def extract_bold_keywords(body_lines: list[str]) -> list[str]:
    out: list[str] = []
    for line in body_lines:
        # 불릿 라벨(선택지 이름)은 키워드에서 제외하고, 산문 속 굵은 가젯·능력 토큰만 모은다.
        if not bullet_match(line):
            for m in re.finditer(r"\*\*(.+?)\*\*", line):
                v = strip_md(m.group(1))
                if 1 <= len(v) <= 24 and not v.endswith((".", "!", "?", ")", "”", "\"")) and " " not in v.strip():
                    out.append(v)
        for m in ANCHOR_RE.finditer(line):
            out.append(strip_md(m.group(1)))
    return out


def parse_appendix_a(section_lines: list[str], namu: list[dict[str, str]]) -> dict[str, Any]:
    doc_key: str | None = None
    doc_label: str = ""
    doc_url: str = ""
    section_name: str = ""
    documents: list[dict[str, Any]] = []
    doc_counts: dict[str, int] = {}
    doc_urls: dict[str, str] = {}

    entries: list[tuple[int, str, str, dict[str, Any], str, list[str]]] = []
    # 먼저 수집: (line_idx, doc_key, doc_label, section)
    current: dict[str, Any] | None = None

    def flush(end_idx: int) -> None:
        nonlocal current
        if current is None:
            return
        entries.append((current["line_idx"], current["doc_key"], current["doc_label"], current, current["section"], current["body"]))
        current = None

    for i, line in enumerate(section_lines):
        if line.startswith("# ") and not line.startswith("## "):
            heading = line[2:].strip()
            if heading in APPENDIX_A_DOC_KEYS:
                flush(i)
                doc_key = APPENDIX_A_DOC_KEYS[heading]
                doc_label = heading
                section_name = ""
                if doc_key not in doc_counts:
                    documents.append({"key": doc_key, "label": heading, "count": 0, "url": ""})
                    doc_counts[doc_key] = 0
                continue
            if heading.startswith("서울 2033 — 서울 통신망"):
                continue
            # 문서 밖 다른 # 제목(예: 부록 B/C)은 경계 밖이므로 무시
            continue
        if doc_key is not None and line.startswith("원문:"):
            m = re.search(r"원문:\s*(\S+)", line)
            if m:
                doc_url = m.group(1)
                doc_urls[doc_key] = doc_url
                for d in documents:
                    if d["key"] == doc_key:
                        d["url"] = doc_url
            continue
        if line.startswith("## ") and not line.startswith("### "):
            flush(i)
            section_name = line[3:].strip()
            continue
        if line.startswith("### ") and not line.startswith("#### "):
            flush(i)
            if doc_key is None:
                continue
            current = {
                "line_idx": i,
                "doc_key": doc_key,
                "doc_label": doc_label,
                "section": section_name,
                "title_raw": line[4:].strip(),
                "body": [],
            }
            doc_counts[doc_key] += 1
            continue
        if current is not None:
            current["body"].append(line)
    flush(len(section_lines))

    encounters: list[dict[str, Any]] = []
    per_doc_counter: dict[str, int] = {}
    for idx, doc_key, doc_label, cur, section, body_lines in entries:
        per_doc_counter[doc_key] = per_doc_counter.get(doc_key, 0) + 1
        title_raw = cur["title_raw"]
        title = clean_title(title_raw)
        while body_lines and not body_lines[0].strip():
            body_lines = body_lines[1:]
        while body_lines and not body_lines[-1].strip():
            body_lines = body_lines[:-1]
        raw_body = "\n".join(l.rstrip() for l in body_lines).strip("\n")

        subheadings = []
        for line in body_lines:
            if line.startswith("#### "):
                subheadings.append(clean_title(line[5:]))

        # 요약: 첫 산문 문단(불릿·제목·구분선 제외). 산문이 없으면 첫 불릿 문장을 그대로 발췌.
        blocks: list[list[str]] = []
        buf: list[str] = []
        for line in body_lines:
            if not line.strip():
                if buf:
                    blocks.append(buf)
                    buf = []
            else:
                buf.append(line)
        if buf:
            blocks.append(buf)
        summary = ""
        for block in blocks:
            first = block[0]
            if is_hr(first) or is_heading(first) or bullet_match(first):
                continue
            joined = strip_md(" ".join(block))
            if joined:
                summary = joined
                break
        flat = strip_md(raw_body)
        body_status = "ok"
        if flat in ("(위키에 내용 없음)", "(위키에 내용 없음)."):
            body_status = "empty_in_source"
            summary = "(위키에 내용 없음)"
        elif not summary:
            choices_probe = parse_choices(body_lines)
            if choices_probe:
                first_choice = choices_probe[0]
                probe = first_choice["label"]
                if first_choice["result"]:
                    probe = f"{probe} — {first_choice['result']}"
                summary = probe
                body_status = "bullets_only"
            elif flat:
                summary = flat
            else:
                summary = ""
                body_status = "empty_in_source"

        choices = parse_choices(body_lines)
        numeric_mentions: list[str] = []
        for line in body_lines:
            if PERCENT_RE.search(line):
                cleaned = strip_md(line)
                if cleaned and cleaned not in numeric_mentions:
                    numeric_mentions.append(cleaned)
        guide_note = None
        if numeric_mentions:
            guide_note = (
                "위키 원문에 숫자 확률(%) 표기가 있음 — 선택지·조건마다 값이 달라 단일 guide 값으로 확정하지 않고 "
                "원문 문장을 numericMentions 에 그대로 보존함."
            )

        keywords: list[str] = [title]
        keywords += tokens_for_keywords(title)
        keywords += [doc_label, section] if section else [doc_label]
        keywords += subheadings
        keywords += extract_bold_keywords(body_lines)
        for ch in choices:
            keywords += ch["requirements"]
        keywords = dedupe([k for k in keywords if k], limit=80)

        related = related_namu_ids(title, namu)
        cross_note = None
        if related:
            names = [f"{n['title']} ({n['id']})" for n in namu if n["id"] in related]
            cross_note = (
                "같은 제목·취지의 나무위키 실데이터(기존 46건)가 별도로 있음 — 덮어쓰지 않고 병렬 출처로 표시: "
                + "; ".join(names)
            )

        encounters.append({
            "id": f"seore_{doc_key}_{per_doc_counter[doc_key]:03d}",
            "doc": doc_key,
            "docLabel": doc_label,
            "section": section,
            "title": title,
            "titleRaw": title_raw,
            "summary": summary,
            "bodyStatus": body_status,
            "subheadings": subheadings,
            "rawBody": raw_body,
            "choices": choices,
            "keywords": keywords,
            "chance": {
                "displayed": None,
                "guide": None,
                "measured": None,
                "status": "미확인",
                "guideNote": guide_note,
                "numericMentions": numeric_mentions,
            },
            "source": {
                "url": doc_urls.get(doc_key, ""),
                "checkedAt": COLLECTED_AT,
                "nature": "커뮤니티 위키(seore.org) 원문 정리 · 게임 화면 대조 미실시",
            },
            "relatedNamuIds": related,
            "crossSourceNote": cross_note,
        })

    for d in documents:
        d["count"] = doc_counts.get(d["key"], 0)
    return {
        "schemaVersion": 1,
        "dataset": "seore_encounters",
        "title": "부록 A. 서울 통신망(seore.org) 랜덤 인카운터 336건",
        "appendix": "A",
        "collectedAt": COLLECTED_AT,
        "attribution": {
            "source": "서울 통신망 seore.org — 서울 2033/랜덤 인카운터 문서와 하위 문서 5개",
            "nature": "커뮤니티 위키 원문 정리. 게임 화면 대조 미실시.",
            "uncertainty": "위키 기준이라 최신 패치·게임 화면과 다를 수 있음. 확률 숫자는 추정하지 않고, 위키에 적힌 숫자만 numericMentions 로 보존.",
        },
        "chancePolicy": "displayed=null, measured=null, guide=null(미확인). 위키 원문에 숫자 확률(%)이 적힌 문장만 guideNote·numericMentions 로 분리.",
        "choiceParse": "choices 는 위키 불릿에서 기계적으로 뽑은 항목(선택지·조건·결과)이며, 모든 항목에 원문 raw 를 함께 보존하고 rawBody 도 통째로 보존한다.",
        "documents": documents,
        "encounters": encounters,
    }


# ---------------------------------------------------------------------------
# 공통 가이드 문서 파싱 (부록 B / C)
# ---------------------------------------------------------------------------

def parse_guide_items(raw_text: str) -> list[dict[str, Any]]:
    items: list[dict[str, Any]] = []
    current: dict[str, Any] | None = None
    for line in raw_text.split("\n"):
        m = re.match(r"^\s*[-*]\s+(.*)$", line)
        if m:
            if current is not None:
                items.append(current)
            body = m.group(1).strip()
            srcs = SOURCE_TAG_RE.findall(body)
            text = strip_md(SOURCE_TAG_RE.sub("", body))
            current = {"text": text, "sources": dedupe(srcs), "raw": line.strip()}
        elif current is not None and line.strip() and not is_heading(line) and not is_hr(line):
            # 이어지는 설명 줄
            extra_srcs = SOURCE_TAG_RE.findall(line)
            extra = strip_md(SOURCE_TAG_RE.sub("", line))
            if extra:
                current["text"] = (current["text"] + " " + extra).strip()
                current["sources"] = dedupe(current["sources"] + extra_srcs)
    if current is not None:
        items.append(current)
    return items


def split_sections(raw_markdown: str, level: int = 2) -> list[tuple[str, str]]:
    """`## ` (또는 지정 레벨) 제목 기준으로 (heading, text) 목록을 만든다. 머리 부분은 heading ''."""
    prefix = "#" * level + " "
    sections: list[tuple[str, str]] = []
    heading = ""
    buf: list[str] = []
    for line in raw_markdown.split("\n"):
        if line.startswith(prefix) and not line.startswith("#" * (level + 1) + " "):
            sections.append((heading, "\n".join(buf).strip("\n")))
            heading = line[len(prefix):].strip()
            buf = []
        else:
            buf.append(line)
    sections.append((heading, "\n".join(buf).strip("\n")))
    return sections


def guide_doc_from_raw(
    *,
    doc_id: str,
    appendix: str,
    title: str,
    raw_markdown: str,
    nature: str,
    meta: str | None = None,
    status: str = "ok",
    status_note: str | None = None,
    post_no: str | None = None,
    date: str | None = None,
    author: str | None = None,
    url: str | None = None,
) -> dict[str, Any]:
    sections_out: list[dict[str, Any]] = []
    all_sources: list[str] = []
    uncertainty_parts: list[str] = []
    for heading, text in split_sections(raw_markdown, level=2):
        items = parse_guide_items(text)
        for it in items:
            all_sources += it["sources"]
        all_sources += SOURCE_TAG_RE.findall(text)
        sections_out.append({
            "heading": heading,
            "items": items,
            "rawText": text,
        })
        if heading.startswith("불확실성"):
            uncertainty_parts.append(strip_md(text))
    source_urls = dedupe(all_sources)
    if url and url not in source_urls:
        source_urls.append(url)
    return {
        "id": doc_id,
        "appendix": appendix,
        "title": title,
        "meta": meta,
        "status": status,
        "statusNote": status_note,
        "postNo": post_no,
        "date": date,
        "author": author,
        "url": url,
        "nature": nature,
        "sections": sections_out,
        "sources": source_urls,
        "uncertainty": "\n".join(p for p in uncertainty_parts if p) or None,
        "rawMarkdown": raw_markdown,
    }


# ---------------------------------------------------------------------------
# 부록 B
# ---------------------------------------------------------------------------

def parse_appendix_b(section_lines: list[str]) -> dict[str, Any]:
    # `# ` 단위 문서 분리
    docs_raw: list[tuple[str, list[str]]] = []
    heading = ""
    buf: list[str] = []
    for line in section_lines:
        if line.startswith("# ") and not line.startswith("## "):
            if heading:
                docs_raw.append((heading, buf))
            heading = line[2:].strip()
            buf = []
        else:
            buf.append(line)
    if heading:
        docs_raw.append((heading, buf))

    documents: list[dict[str, Any]] = []
    for i, (title, lines) in enumerate(docs_raw, start=1):
        # 문서 끝의 `---` 구분선 제거
        while lines and (not lines[-1].strip() or is_hr(lines[-1])):
            lines = lines[:-1]
        while lines and not lines[0].strip():
            lines = lines[1:]
        raw = "\n".join(l.rstrip() for l in lines)
        doc_id = f"guide_b_{i}"
        meta = None
        first_lines = strip_md(" ".join(l for l in lines[:3] if l.strip() and not l.startswith("-")))
        if first_lines:
            meta = first_lines[:300]
        doc = guide_doc_from_raw(
            doc_id=doc_id,
            appendix="B",
            title=title,
            raw_markdown=raw,
            nature="나무위키·공식 공지(제작자 공지)·개인 공략(티스토리·아카라이브 등) 혼합 · 항목마다 출처와 확실성 메모 포함 · 게임 화면 대조 미실시",
            meta=meta,
        )
        # `## 불확실성` 은 모든 섹션을 순회하므로 여기서는 이미 포함됨. 굵은 문단 `**불확실성:** ...` 도 보존한다.
        if not doc.get("uncertainty"):
            m_unc = re.search(r"\*\*불확실성(?::|·[^*]*)?[:\*]*\*\*\s*(.+)", raw)
            if m_unc:
                doc["uncertainty"] = strip_md(m_unc.group(1))
        if not doc.get("uncertainty"):
            doc["uncertainty"] = "머리말·확률 갱신 규칙 문서 — 항목별 확실성 메모는 각 문서와 integrated_conflicts.json 에 분리 보존."
        documents.append(doc)

    return {
        "schemaVersion": 1,
        "dataset": "guides_appendix_b",
        "title": "부록 B. 보완 공략 (시스템·메인 스토리·확장팩·업적·확률)",
        "appendix": "B",
        "collectedAt": COLLECTED_AT,
        "attribution": {
            "source": "서울 2033 보완 공략 — 나무위키·공식 공지·개인 공략 혼합",
            "nature": "나무위키·공식 공지·개인 공략 혼합. 항목마다 출처와 확실성 메모 포함. 공식 규칙처럼 단정하지 않음. 게임 화면 대조 미실시.",
            "uncertainty": "유저 편집 위키/개인 공략을 공식 규칙처럼 단정하지 않음. 확률은 출처에 명시된 수치만 기록했고 실제 관찰 횟수/성공 횟수 데이터가 없어 가중 추정을 계산하지 않음. 조건·분모가 다른 확률은 섞지 않음. 수치 충돌은 양쪽을 모두 보존(integrated_conflicts.json).",
        },
        "documents": documents,
    }


# ---------------------------------------------------------------------------
# 부록 C
# ---------------------------------------------------------------------------

def post_url(post_no: str) -> str:
    return f"https://gall.dcinside.com/mgallery/board/view/?id=seoul2033&no={post_no}"


NATURE_C = "디시인사이드 유저 공략·제보 · 공식 자료 아님 · 인게임 화면 대조 미실시"


def parse_heading_meta(heading: str) -> dict[str, Any]:
    """`1. 제목 — 글 73405 (2024-06-29, latte)` 형태에서 제목·글번호·날짜·작성자를 뽑는다."""
    no_m = POST_NO_RE.search(heading)
    post_no = no_m.group(1) if no_m else None
    date = None
    author = None
    am = POST_AUTHOR_RE.search(heading)
    if am:
        date, author = am.group(1), am.group(2).strip()
    else:
        dm = POST_DATE_RE.search(heading)
        if dm:
            date = dm.group(1)
    title = heading
    # 번호 접두어 제거(6-1. 같은 하위 번호 포함)
    title = re.sub(r"^\d+(?:-\d+)?\.\s*", "", title).strip()
    # ` — 글 NNNNN (...)` 꼬리 제거
    title = re.sub(r"\s*[—-]\s*글\s*\d+.*$", "", title).strip()
    title = re.sub(r"\s*※.*$", "", title).strip()
    return {"post_no": post_no, "date": date, "author": author, "title": title}


def parse_appendix_c(section_lines: list[str]) -> dict[str, Any]:
    # 부록 C 첫 줄 `# 서울 2033 디시인사이드 공략 자료 (2027-01-02 수집)` 은 머리말
    lines = list(section_lines)
    intro_md = ""
    # 상위 `# ` 섹션 분리
    top_sections: list[tuple[str, list[str]]] = []
    heading = ""
    buf: list[str] = []
    for line in lines:
        if line.startswith("# ") and not line.startswith("## "):
            if heading:
                top_sections.append((heading, buf))
            heading = line[2:].strip()
            buf = []
        else:
            buf.append(line)
    if heading:
        top_sections.append((heading, buf))

    if top_sections and top_sections[0][0].startswith("서울 2033 디시인사이드 공략 자료"):
        intro_md = "\n".join(l.rstrip() for l in top_sections[0][1]).strip("\n")
        top_sections = top_sections[1:]

    posts: list[dict[str, Any]] = []
    excluded: list[dict[str, str]] = []
    uncertainty: list[str] = []

    for head, body_lines in top_sections:
        # 꼬리 구분선 제거
        while body_lines and (not body_lines[-1].strip() or is_hr(body_lines[-1])):
            body_lines = body_lines[:-1]
        if head.startswith("7.") or head.startswith("7. 불확실성"):
            for line in body_lines:
                m = re.match(r"^\s*[-*]\s+(.*)$", line)
                if m:
                    uncertainty.append(strip_md(m.group(1)))
            continue
        if head.startswith("6."):
            # 6-x 하위 글 단위로 분리
            sub_head = ""
            sub_buf: list[str] = []

            def flush_sub() -> None:
                nonlocal sub_head, sub_buf
                if not sub_head:
                    return
                if "본문 텍스트가 없는" in sub_head:
                    # 이미지 글·제외 글 메타 목록
                    for line in sub_buf:
                        m = re.match(r"^\s*[-*]\s+\*\*(.+?)\*\*\s*[—-]\s*글\s*(\d+)(.*)$", line)
                        if not m:
                            continue
                        name = strip_md(m.group(1))
                        no = m.group(2)
                        tail = strip_md(m.group(3))
                        if no == "69918":
                            excluded.append({
                                "postNo": no,
                                "title": name,
                                "url": post_url(no),
                                "reason": "분량이 커서 이번 파일에서 제외됨(미확인). " + tail,
                            })
                        else:
                            status_note = "이미지 글이라 본문 텍스트 없음 — 미확인. " + tail
                            posts.append({
                                "id": f"guide_c_{no}",
                                "appendix": "C",
                                "title": name,
                                "meta": f"글 {no}",
                                "status": "미확인",
                                "statusNote": status_note.strip(),
                                "postNo": no,
                                "date": None,
                                "author": None,
                                "url": post_url(no),
                                "nature": NATURE_C,
                                "sections": [],
                                "sources": [post_url(no)],
                                "uncertainty": "원문이 이미지(스크린샷)뿐이라 본문을 옮기지 못함 — 미확인.",
                                "rawMarkdown": "\n".join(l.rstrip() for l in sub_buf).strip("\n"),
                            })
                    sub_head = ""
                    sub_buf = []
                    return
                meta = parse_heading_meta(sub_head)
                no = meta["post_no"] or "unknown"
                raw = "\n".join(l.rstrip() for l in sub_buf).strip("\n")
                doc = guide_doc_from_raw(
                    doc_id=f"guide_c_{no}",
                    appendix="C",
                    title=meta["title"],
                    raw_markdown=raw,
                    nature=NATURE_C,
                    meta=f"글 {no}" + (f" · {meta['date']}" if meta["date"] else "") + (f" · {meta['author']}" if meta["author"] else ""),
                    post_no=no,
                    date=meta["date"],
                    author=meta["author"],
                    url=post_url(no),
                )
                doc["headingRaw"] = sub_head
                posts.append(doc)
                sub_head = ""
                sub_buf = []

            for line in body_lines:
                if line.startswith("## ") and not line.startswith("### "):
                    flush_sub()
                    sub_head = line[3:].strip()
                    sub_buf = []
                else:
                    if sub_head:
                        sub_buf.append(line)
            flush_sub()
            continue

        # 1~5번: `# N. ... — 글 ...` 한 글
        meta = parse_heading_meta(head)
        no = meta["post_no"] or "unknown"
        raw = "\n".join(l.rstrip() for l in body_lines).strip("\n")
        doc = guide_doc_from_raw(
            doc_id=f"guide_c_{no}",
            appendix="C",
            title=meta["title"],
            raw_markdown=raw,
            nature=NATURE_C,
            meta=f"글 {no}" + (f" · {meta['date']}" if meta["date"] else "") + (f" · {meta['author']}" if meta["author"] else ""),
            post_no=no,
            date=meta["date"],
            author=meta["author"],
            url=post_url(no),
        )
        doc["headingRaw"] = head
        posts.append(doc)

    return {
        "schemaVersion": 1,
        "dataset": "guides_appendix_c",
        "title": "부록 C. 디시인사이드 공략 자료 (13개 글)",
        "appendix": "C",
        "collectedAt": COLLECTED_AT,
        "attribution": {
            "source": "디시인사이드 서울 2033 마이너 갤러리 게시글 (글번호는 갤러리 글번호 no)",
            "nature": "유저 제보·개인 공략. 공식 자료 아님. 인게임 화면 대조 미실시.",
            "uncertainty": "오래된 글(2024~2025)은 이후 패치로 바뀌었을 수 있음. 작성자가 '모름'·'확인 못 함'이라고 적은 부분은 그대로 표시. RTP는 작성자 계산이며 게임 내부 수치가 공개된 것이 아님. 수유동 탐사 획득법은 부록 B(나무위키) 서술과 다름 — 충돌로 표시.",
        },
        "introMarkdown": intro_md,
        "posts": posts,
        "excluded": excluded,
        "uncertainty": uncertainty,
    }


# ---------------------------------------------------------------------------
# 충돌 기록 (양쪽 보존)
# ---------------------------------------------------------------------------

def build_conflicts(seore: dict[str, Any], guides_b: dict[str, Any], guides_c: dict[str, Any]) -> dict[str, Any]:
    def sources_of(doc: dict[str, Any]) -> list[str]:
        return doc.get("sources") or []

    b_bounty = next((d for d in guides_b["documents"] if "프린세슘" in d["title"]), None)
    b_prob = next((d for d in guides_b["documents"] if d["title"].startswith("확률·조건부")), None)
    c_suyu = next((p for p in guides_c["posts"] if p.get("postNo") == "73405"), None)
    c_casino = next((p for p in guides_c["posts"] if p.get("postNo") == "84004"), None)

    conflicts = [
        {
            "id": "conflict_princesseum_bounty_hunter_martial",
            "topic": "프린세슘 메이커 '현상금 사냥꾼' 엔딩 조건 — 무술 수치",
            "keywords": ["현상금 사냥꾼", "프린세슘", "무술", "엔딩", "63", "65"],
            "values": [
                {
                    "sourceLabel": "부록 B — 2024-05-06 공식 힌트 / 2026-08-15 나무위키 엔딩 문서",
                    "value": "무술 63",
                    "quote": "무술·기술·지성 63 및 감성 50이면 현상금 사냥꾼",
                    "ref": b_bounty["id"] if b_bounty else "guide_b_3",
                    "refTitle": b_bounty["title"] if b_bounty else "",
                    "sources": sources_of(b_bounty) if b_bounty else [],
                },
                {
                    "sourceLabel": "부록 B — 나무위키 업적 문서",
                    "value": "무술 65",
                    "quote": "현상금 사냥꾼 엔딩 조건은 2024 공식 힌트와 2026년 나무위키 엔딩 문서가 무술 63이라고 적지만, 나무위키 업적 문서는 무술 65로 적는다.",
                    "ref": b_bounty["id"] if b_bounty else "guide_b_3",
                    "refTitle": b_bounty["title"] if b_bounty else "",
                    "sources": sources_of(b_bounty) if b_bounty else [],
                },
            ],
            "note": "공식 발표가 더 이르므로 최신 수치 확정 불가. 안전 목표로 65를 고려할 수 있으나 이는 권장 여유치이지 확정 조건이 아니다. 임의로 하나를 고르지 않고 양쪽을 모두 표시한다.",
        },
        {
            "id": "conflict_suyudong_exploration_acquisition",
            "topic": "수유동 탐사(드랍 이야기) 획득법",
            "keywords": ["수유동 탐사", "수유동", "망원역", "망원동", "자물쇠따기", "드랍이야기"],
            "values": [
                {
                    "sourceLabel": "부록 B — 나무위키 유저 공략(확률·조건부 인카운터 보완)",
                    "value": "망원역 모텔에서 잠을 청할 때 1% 확률로 획득",
                    "quote": "망원역 모텔에서 잠을 청할 때 ‘수유동 탐사’를 1% 확률로 얻는다",
                    "ref": b_prob["id"] if b_prob else "guide_b_6",
                    "refTitle": b_prob["title"] if b_prob else "",
                    "sources": sources_of(b_prob) if b_prob else [],
                },
                {
                    "sourceLabel": "부록 C — 디시인사이드 글 73405(2024-06-29, latte)",
                    "value": "망원동 조사 인카운터에서 '카페/모텔 위층으로 올라간다' 선택, 필요 가젯 자물쇠따기",
                    "quote": "인카: 망원동 조사 인카운터 / 얻는 법: 마지막에 카페/모텔 위층으로 올라간다 선택 / 필요 가젯: 자물쇠따기",
                    "ref": c_suyu["id"] if c_suyu else "guide_c_73405",
                    "refTitle": c_suyu["title"] if c_suyu else "",
                    "sources": [c_suyu["url"]] if c_suyu else [],
                },
            ],
            "note": "부록 C 원문도 '보조 자료(나무위키)에는 망원역 모텔에서 잠을 청할 때 1% 확률로 적혀 있어 서술이 달라요. 어느 쪽이 최신인지는 미확인.'이라고 명시한다. 양쪽 서술을 모두 보존한다.",
        },
        {
            "id": "conflict_casino_royal_rtp_author_calc",
            "topic": "카지노 로얄 RTP(환수율) — 작성자 계산값과 인게임 공개값 구분",
            "keywords": ["카지노 로얄", "RTP", "환수율", "바카라", "러시안 룰렛"],
            "values": [
                {
                    "sourceLabel": "부록 C — 디시인사이드 글 84004(2026-05-21)",
                    "value": "RTP 순위: 바카라 100.00~200.00%, 러시안 룰렛 4발 129.20% 등 (작성자 계산)",
                    "quote": "원문 기준 RTP(환수율) = 유저가 100개를 걸었을 때 평균적으로 돌려받는 비율.",
                    "ref": c_casino["id"] if c_casino else "guide_c_84004",
                    "refTitle": c_casino["title"] if c_casino else "",
                    "sources": [c_casino["url"]] if c_casino else [],
                },
                {
                    "sourceLabel": "부록 C — 불확실성·주의",
                    "value": "RTP는 작성자 계산이며 게임 내부 수치가 공개된 것은 아님",
                    "quote": "확률 수치는 인게임 공개값(드랍이야기 n%)과 작성자가 계산한 값(RTP)이 섞여 있어요. RTP는 작성자 계산이며 게임 내부 수치가 공개된 것은 아니에요.",
                    "ref": c_casino["id"] if c_casino else "guide_c_84004",
                    "refTitle": c_casino["title"] if c_casino else "",
                    "sources": [c_casino["url"]] if c_casino else [],
                },
            ],
            "note": "작성자 계산 RTP를 공식/인게임 확률처럼 다루지 않도록 두 서술을 함께 표시한다.",
        },
    ]
    return {
        "schemaVersion": 1,
        "dataset": "integrated_conflicts",
        "title": "자료 간 충돌 기록 — 양쪽 모두 보존",
        "collectedAt": COLLECTED_AT,
        "note": "자료끼리 수치·서술이 충돌할 때 임의로 하나를 고르지 않고 양쪽 출처·값·원문 인용을 모두 보존한다.",
        "conflicts": conflicts,
    }


# ---------------------------------------------------------------------------
# main
# ---------------------------------------------------------------------------

def write_json(path: Path, data: Any) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    text = json.dumps(data, ensure_ascii=False, indent=2)
    path.write_text(text + "\n", encoding="utf-8")


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--source", required=True, help="통합 공략 프롬프트 마크다운 경로")
    ap.add_argument("--repo-root", default=str(Path(__file__).resolve().parent.parent))
    ap.add_argument("--out", default=None)
    args = ap.parse_args()

    repo_root = Path(args.repo_root).resolve()
    out_dir = Path(args.out).resolve() if args.out else repo_root / "app" / "src" / "main" / "assets" / "community"
    lines = Path(args.source).read_text(encoding="utf-8").split("\n")
    blocks = split_appendix_blocks(lines)
    a_lines = lines[blocks["a"][0] + 1 : blocks["a"][1]]
    b_lines = lines[blocks["b"][0] + 1 : blocks["b"][1]]
    c_lines = lines[blocks["c"][0] + 1 : blocks["c"][1]]

    namu = load_namu_index(repo_root)
    seore = parse_appendix_a(a_lines, namu)
    guides_b = parse_appendix_b(b_lines)
    guides_c = parse_appendix_c(c_lines)
    conflicts = build_conflicts(seore, guides_b, guides_c)

    write_json(out_dir / "seore_encounters.json", seore)
    write_json(out_dir / "guides_appendix_b.json", guides_b)
    write_json(out_dir / "guides_appendix_c.json", guides_c)
    write_json(out_dir / "integrated_conflicts.json", conflicts)

    print(f"[ok] seore encounters: {len(seore['encounters'])}")
    for d in seore["documents"]:
        print(f"     - {d['key']}: {d['count']} ({d['url']})")
    print(f"[ok] appendix B docs: {len(guides_b['documents'])}")
    for d in guides_b["documents"]:
        print(f"     - {d['id']}: {d['title']} (sections={len(d['sections'])}, sources={len(d['sources'])})")
    print(f"[ok] appendix C posts: {len(guides_c['posts'])} (미확인 {sum(1 for p in guides_c['posts'] if p['status'] == '미확인')})")
    for p in guides_c["posts"]:
        print(f"     - {p['id']}: [{p['status']}] {p['title']} ({p.get('postNo')})")
    print(f"[excluded] {[e['postNo'] for e in guides_c['excluded']]}")
    print(f"[ok] conflicts: {len(conflicts['conflicts'])}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
