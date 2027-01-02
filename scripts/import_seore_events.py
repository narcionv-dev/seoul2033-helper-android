#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""서울 2033 헬퍼 — seore.org(부록 A) 인카운터 원문을 기존 사건 JSON 형식(events/*.json)으로 이식한다.

첫 배치(batch 1) 50건. 원본: app/src/main/assets/community/seore_encounters.json

변환 규칙(그룹 합의):
  * 스키마(schema/event.schema.json)는 건드리지 않는다. 필드를 지어내지 않는다.
  * label = 원문 선택지 문구 그대로. 같은 사건 안 라벨이 겹치는 원문 항목은 이 배치에서 제외(보류).
  * requires = 원문 괄호 조건을 ability/gadget 으로만 옮긴다. 스키마의 두 타입에 넣을 수 없는
    조건(예: '미쳐버림' 같은 상태·칭호)이 하나라도 있으면 그 사건은 보류한다.
  * selectable = unknown (게임 화면의 초록/빨강 표시는 앱에서 확인하지 않았다).
  * chance = 전부 미확인(displayed/guide null, measured.rate null, samples 0).
    원문에 확률 숫자가 있으면 그 문장을 note 에만 그대로 인용하고 숫자를 확률 값으로 승격하지 않는다.
  * outcome.success.text = 원문 결과 문장. gain/loss 는 원문에 목록으로 정리돼 있지 않아 비운다.
    failure.text 는 원문이 성공/실패를 나눠 적지 않은 경우가 많아 비워 두고, 결과 문장 안에 함께 남긴다.
  * outcome.next 는 원문에 드러난 경우에만: '인카운터 종료' → 종료, '다음 인카운터 진행' →
    다음 인카운터로 진행, '아래/다음 선택지' → 아래 선택지 단계로 이동. 그 외는 미확인.
  * sources / checked_at = 원문 문서 URL + 확인일 2027-01-02.

실행: python3 scripts/import_seore_events.py [--check]
"""
from __future__ import annotations

import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "app" / "src" / "main" / "assets" / "community" / "seore_encounters.json"
OUT_DIR = ROOT / "app" / "src" / "main" / "assets" / "events"

CHECKED_AT = "2027-01-02"

# 원문 조건 토큰 → 스키마 requires.type. 스키마 enum 이 ability|gadget 두 가지뿐이라
# 상태·칭호(예: 미쳐버림)는 넣을 곳이 없어 해당 사건을 보류한다.
ABILITIES = {
    "날렵함", "교섭", "근력", "관찰력", "영어", "음악적 재능", "컴퓨터 기술", "은신술",
    "험악한 얼굴", "강력한 직감", "거짓말 탐지", "요리 실력", "기계공학", "자물쇠 따기",
    "웅변", "손재주", "회계학", "저격총 사격술", "통솔력", "응급처치", "도둑", "철학",
    "역사학", "유머", "술 셈", "마술", "불굴의 투지", "서울 생태 지식", "야생의 친구",
    "능숙한 거짓말", "순수한 얼굴", "유도", "로망",
}
GADGETS = {
    "돈", "권총", "조립식 저격소총", "살충제", "롱패딩", "오토바이", "의약품", "생고기",
    "MP3", "방독면", "풀떼기", "인터넷 연결", "삽", "통기타", "우산", "초콜릿", "각설탕",
    "진통제", "쿠키", "개박하", "휴대용 발전기", "화염 방사기", "성경", "맥주", "검찰 배지",
    "찍찍이", "오목이 요리법", "비건요리법", "리트리버",  # 리트리버 = 동료 개(기존 사건의 '강아지'와 같은 가젯 취급)
}
# 상태·칭호라서 스키마 타입에 넣을 수 없는 토큰 — 이 토큰이 걸린 사건은 보류한다.
UNSUPPORTED_TYPES = {"미쳐버림"}

DOC_LABELS = {
    "기본 인카운터", "확장팩 인카운터", "확장팩 인카운터 — 잠실 칼리파",
    "랜덤 인카운터 (대형 스토리·위기·하드·레벨·기간한정)", "조건부 인카운터",
}

# 이 배치에서 이식하는 50건 (제목이 기존 events 46건과 겹치는 9건, 라벨 중복 사건,
# 조건 타입 미지원 사건은 제외).
BATCH1_IDS = [
    "seore_basic_004", "seore_basic_010", "seore_basic_011", "seore_basic_012",
    "seore_basic_014", "seore_basic_015", "seore_basic_016", "seore_basic_022",
    "seore_basic_028", "seore_basic_030", "seore_basic_036", "seore_basic_039",
    "seore_basic_041", "seore_basic_042", "seore_basic_046", "seore_basic_049",
    "seore_basic_050", "seore_basic_057", "seore_basic_058", "seore_basic_060",
    "seore_basic_062", "seore_basic_065", "seore_basic_067", "seore_basic_071",
    "seore_basic_072", "seore_basic_073", "seore_basic_074", "seore_basic_075",
    "seore_basic_077", "seore_basic_082", "seore_basic_087", "seore_basic_092",
    "seore_basic_093", "seore_basic_096", "seore_basic_098", "seore_basic_101",
    "seore_basic_102", "seore_basic_104", "seore_basic_111",
    "seore_special_002", "seore_special_006", "seore_special_012", "seore_special_015",
    "seore_special_021", "seore_special_026", "seore_special_027", "seore_special_029",
    "seore_special_041", "seore_expansion_014", "seore_expansion_040",
]


def clean(text: str) -> str:
    return re.sub(r"\s+", " ", (text or "")).strip()


def event_id(src_id: str) -> str:
    """community 쪽 id(seore_basic_014 등)와 겹치지 않게 seore_ev_ 접두를 붙인다."""
    return "seore_ev_" + src_id[len("seore_"):]


def parse_requires(tokens: list[str]) -> list[dict]:
    out: list[dict] = []
    for token in tokens:
        for part in re.split(r"[,+]", token):
            part = clean(part)
            if not part:
                continue
            level = None
            m = re.match(r"^(.*?)\s*(?:Lv\.?|레벨)\s*(\d+)$", part, re.I)
            if m:
                part, level = clean(m.group(1)), int(m.group(2))
            if part in UNSUPPORTED_TYPES:
                raise ValueError(f"스키마 타입에 넣을 수 없는 조건: {part}")
            if part in ABILITIES:
                kind = "ability"
            elif part in GADGETS:
                kind = "gadget"
            else:
                raise ValueError(f"조건 분류 불가: {part}")
            item: dict = {"type": kind, "name": part}
            if level is not None:
                item["level"] = level
            out.append(item)
    return out


def next_route(result: str) -> str:
    """원문 결과 문장에서 드러난 다음 루트만 옮긴다. 나머지는 미확인."""
    text = clean(result)
    signals: set[str] = set()
    if re.search(r"인카운터(?:가)?\s*종료|인카운터\s*끝", text):
        signals.add("종료")
    if "다음 인카운터 진행" in text:
        signals.add("다음 인카운터로 진행")
    if re.search(r"(?:아래|다음)(?:의)?\s*(?:두\s*)?선택지(?:로|가|만|에 진입|가 나타|지만)", text):
        signals.add("아래 선택지 단계로 이동")
    return signals.pop() if len(signals) == 1 else "미확인"


def chance_notes(encounter: dict) -> dict[str, str]:
    """numericMentions 의 확률 숫자 문장을 선택지 라벨에 붙일 note 로만 옮긴다(값 승격 없음)."""
    labels = [clean(c["label"]) for c in encounter["choices"]]
    notes: dict[str, str] = {}
    for mention in encounter.get("chance", {}).get("numericMentions") or []:
        text = clean(mention.lstrip("*").strip())
        head = clean(re.split(r"\s[-–]\s", text)[0])
        head_norm = re.sub(r"[\s\.,·:;'\"]", "", head)
        for label in labels:
            label_norm = re.sub(r"[\s\.,·:;'\"]", "", label)
            if label_norm and (label_norm in head_norm or head_norm in label_norm):
                # 확률 값으로 승격하지 않고 원문 문장만 남긴다.
                notes.setdefault(label, "원문 확률 문장: " + text)
                break
    return notes


def build(encounter: dict) -> dict:
    src_id = encounter["id"]
    source_url = encounter["source"]["url"]
    notes = chance_notes(encounter)

    keywords: list[str] = []

    def add_keyword(kw: str) -> None:
        kw = clean(kw)
        # 한 글자 조각·숫자만 있는 조각·영문 기호는 검색에 쓸모가 없어 뺀다.
        if len(kw) < 2 or kw.isdigit() or kw in {"vs"}:
            return
        if kw in DOC_LABELS or kw == encounter.get("section"):
            return
        if kw not in keywords:
            keywords.append(kw)

    add_keyword(clean(encounter["title"]))
    for kw in encounter.get("keywords", []):
        add_keyword(kw)

    choices = []
    for c in encounter["choices"]:
        label = clean(c["label"])
        result = clean(c["result"])
        choices.append({
            "label": label,
            "requires": parse_requires(c["requirements"]),
            "selectable": "unknown",
            "chance": {
                "displayed": None,
                "guide": None,
                "measured": {"rate": None, "samples": 0},
                "status": "미확인",
                "note": notes.get(label),
            },
            "outcome": {
                "success": {"text": result, "gain": []},
                "failure": {"text": "", "loss": []},
                "one_time": False,
                "next": {"success": next_route(result), "failure": "미확인"},
            },
            "sources": [{"url": source_url, "checked_at": CHECKED_AT, "version": None}],
            "checked_at": CHECKED_AT,
        })

    for c in choices:
        for req in c["requires"]:
            add_keyword(req["name"])

    return {
        "schemaVersion": 1,
        "id": event_id(src_id),
        "event": {
            "title": clean(encounter["title"]),
            "keywords": keywords or [clean(encounter["title"])],
            "source": source_url,
            "version": None,
            "checked_at": CHECKED_AT,
        },
        "choices": choices,
    }


def main() -> int:
    data = json.loads(SRC.read_text(encoding="utf-8"))
    by_id = {e["id"]: e for e in data["encounters"]}
    missing = [i for i in BATCH1_IDS if i not in by_id]
    if missing:
        print(f"[FAIL] 원본에 없는 id: {missing}")
        return 1

    written = 0
    for src_id in BATCH1_IDS:
        event = build(by_id[src_id])
        labels = [c["label"] for c in event["choices"]]
        if len(labels) != len(set(labels)):
            print(f"[FAIL] 라벨 중복: {src_id}")
            return 1
        path = OUT_DIR / f"{event['id']}.json"
        text = json.dumps(event, ensure_ascii=False, indent=2) + "\n"
        if "--check" in sys.argv:
            if not path.exists() or path.read_text(encoding="utf-8") != text:
                print(f"[DIFF] {path.name}")
                return 1
        else:
            path.write_text(text, encoding="utf-8")
        written += 1
    print(f"[OK] {written}건 {'검사' if '--check' in sys.argv else '작성'} 완료")
    return 0


if __name__ == "__main__":
    sys.exit(main())
