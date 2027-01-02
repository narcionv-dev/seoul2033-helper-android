#!/usr/bin/env python3
"""app/src/main/assets/community/*.json 오프라인 통합 공략 데이터 정적 검증(표준 라이브러리만 사용).

검사 항목
  - 부록 A: 336건 · 문서 구분별 건수(114/51/50/116/5) · id 유일·형식 · 출처 호스트 seore.org
            · chance displayed/guide/measured 모두 null(미확인) · numericMentions 는 rawBody 의 % 문장만
            · choices[].raw 는 rawBody 에 포함된 원문 줄 · relatedNamuIds 는 실제 기존 46건 id
  - 부록 B: 문서 6개 · 각 문서 rawMarkdown 보존 · [출처: URL] 이 sources 에 모두 포함
  - 부록 C: 글 13개(본문 11 + 미확인 이미지 글 88815/88203) · 제외 글 69918 기록 · 호스트 gall.dcinside.com
  - 충돌: integrated_conflicts.json 항목이 참조하는 문서 id 가 실제 존재하고 양쪽 값(2개 이상)을 보존
  - 나무위키 확장팩·기본 「7. 쥐 떼」 신규 자산(namu_encounters_ext.json): 건수·id·팩·출처 namu.wiki
            · 문서 최근 수정일 · 확률 원문 그대로(displayed/guide/measured null) · 요약 원문 보존
            · 기존 namu 46건·seore 336건 및 파일 안 중복 제목 없음 · 제목만 있는 목록 미포함
  - 기존 assets/events 46건(나무위키)은 그대로 존재하며 커뮤니티 데이터가 이를 덮어쓰지 않음
"""
from __future__ import annotations

import json
import re
import sys
import unicodedata
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
COMMUNITY = ROOT / "app" / "src" / "main" / "assets" / "community"
EVENTS = ROOT / "app" / "src" / "main" / "assets" / "events"

EXPECTED_A_COUNTS = {"basic": 114, "special": 51, "conditional": 50, "expansion": 116, "jamsil": 5}
EXPECTED_A_TOTAL = 336
EXPECTED_B_DOCS = 6
EXPECTED_C_POSTS = 13
EXPECTED_C_UNCONFIRMED = {"88815", "88203"}
EXPECTED_C_EXCLUDED = {"69918"}
ID_RE = re.compile(r"^[a-z0-9][a-z0-9_-]{1,63}$")
PERCENT_RE = re.compile(r"\d+(?:\.\d+)?\s*%")


def fail(errors: list[str], msg: str) -> None:
    errors.append(msg)


def main() -> int:
    errors: list[str] = []

    files = {
        "a": COMMUNITY / "seore_encounters.json",
        "b": COMMUNITY / "guides_appendix_b.json",
        "c": COMMUNITY / "guides_appendix_c.json",
        "conflicts": COMMUNITY / "integrated_conflicts.json",
        "namu_ext": COMMUNITY / "namu_encounters_ext.json",
    }
    for key, path in files.items():
        if not path.is_file():
            fail(errors, f"필수 커뮤니티 자산이 없습니다: {path}")
    if errors:
        for e in errors:
            print("[FAIL]", e)
        return 1

    a = json.loads(files["a"].read_text(encoding="utf-8"))
    b = json.loads(files["b"].read_text(encoding="utf-8"))
    c = json.loads(files["c"].read_text(encoding="utf-8"))
    conflicts = json.loads(files["conflicts"].read_text(encoding="utf-8"))

    # 기존 나무위키 46건 (namu_ 접두) + seore.org 원문 이식분(seore_ev_ 접두, batch 1 = 50건 · batch 2 = 100건 · batch 3 = 42건)
    namu_ids: set[str] = set()
    namu_titles: set[str] = set()
    for path in sorted(EVENTS.glob("*.json")):
        d = json.loads(path.read_text(encoding="utf-8"))
        namu_ids.add(d["id"])
        namu_titles.add(d["event"]["title"])
    namu_only = {i for i in namu_ids if i.startswith("namu_")}
    if len(namu_only) != 46:
        fail(errors, f"기존 나무위키 사건이 46건이 아닙니다: {len(namu_only)}")

    # ---- 부록 A
    if a.get("schemaVersion") != 1 or a.get("dataset") != "seore_encounters":
        fail(errors, "부록 A 헤더(schemaVersion/dataset)가 올바르지 않습니다")
    encounters = a.get("encounters", [])
    if len(encounters) != EXPECTED_A_TOTAL:
        fail(errors, f"부록 A 건수가 336이 아닙니다: {len(encounters)}")
    counts: dict[str, int] = {}
    ids: set[str] = set()
    doc_keys = {d["key"] for d in a.get("documents", [])}
    for e in encounters:
        eid = e["id"]
        if eid in ids:
            fail(errors, f"부록 A id 중복: {eid}")
        ids.add(eid)
        if not ID_RE.match(eid):
            fail(errors, f"부록 A id 형식 오류: {eid}")
        counts[e["doc"]] = counts.get(e["doc"], 0) + 1
        if e["doc"] not in doc_keys:
            fail(errors, f"부록 A 문서 키 오류: {e['doc']}")
        if not e["title"] or not e["rawBody"]:
            fail(errors, f"부록 A 제목/본문 누락: {eid}")
        if not e["summary"]:
            fail(errors, f"부록 A 요약 누락: {eid}")
        if not e["keywords"]:
            fail(errors, f"부록 A 키워드 누락: {eid}")
        if e["source"]["url"] == "" or "seore.org" not in e["source"]["url"]:
            fail(errors, f"부록 A 출처 URL 오류: {eid} -> {e['source']['url']}")
        if e["source"]["checkedAt"] != "2027-01-02":
            fail(errors, f"부록 A 확인일 오류: {eid}")
        ch = e["chance"]
        if ch["displayed"] is not None or ch["guide"] is not None or ch["measured"] is not None:
            fail(errors, f"부록 A 확률은 displayed/guide/measured 모두 null 이어야 함: {eid}")
        if ch["status"] != "미확인":
            fail(errors, f"부록 A 확률 상태는 미확인이어야 함: {eid}")
        numeric = ch["numericMentions"]
        if bool(numeric) != bool(ch["guideNote"]):
            fail(errors, f"부록 A guideNote/numericMentions 불일치: {eid}")
        raw_display_lines = {
            re.sub(r"\s+", " ", line.replace("**", "").replace("~~", "").replace("`", "")).strip()
            for line in e["rawBody"].split("\n")
        }
        for mention in numeric:
            if not PERCENT_RE.search(mention):
                fail(errors, f"부록 A numericMentions 에 % 없는 문장: {eid}")
            if mention not in raw_display_lines:
                fail(errors, f"부록 A numericMentions 문장이 원문 줄에 없음: {eid} -> {mention[:40]}")
        for choice in e["choices"]:
            if choice["raw"] not in e["rawBody"] and choice["raw"].strip() not in e["rawBody"]:
                fail(errors, f"부록 A choice.raw 가 원문에 없음: {eid} -> {choice['raw'][:40]}")
        for rid in e["relatedNamuIds"]:
            if rid not in namu_only:
                fail(errors, f"부록 A relatedNamuIds 가 기존 46건에 없음: {eid} -> {rid}")
    if counts != EXPECTED_A_COUNTS:
        fail(errors, f"부록 A 문서별 건수 불일치: {counts} != {EXPECTED_A_COUNTS}")
    for d in a.get("documents", []):
        if d["count"] != EXPECTED_A_COUNTS.get(d["key"]):
            fail(errors, f"부록 A documents.count 불일치: {d['key']} {d['count']}")

    # ---- 부록 B
    if b.get("schemaVersion") != 1 or b.get("dataset") != "guides_appendix_b":
        fail(errors, "부록 B 헤더가 올바르지 않습니다")
    b_docs = b.get("documents", [])
    if len(b_docs) != EXPECTED_B_DOCS:
        fail(errors, f"부록 B 문서 수가 6이 아닙니다: {len(b_docs)}")
    b_ids: set[str] = set()
    for d in b_docs:
        if d["id"] in b_ids:
            fail(errors, f"부록 B id 중복: {d['id']}")
        b_ids.add(d["id"])
        if not ID_RE.match(d["id"]):
            fail(errors, f"부록 B id 형식 오류: {d['id']}")
        if not d["rawMarkdown"].strip():
            fail(errors, f"부록 B rawMarkdown 누락: {d['id']}")
        for url in re.findall(r"\[출처:\s*(https?://[^\]]+)\]", d["rawMarkdown"]):
            if url not in d["sources"]:
                fail(errors, f"부록 B 출처 URL 이 sources 에 없음: {d['id']} -> {url}")
        for s in d["sources"]:
            if not s.startswith("http"):
                fail(errors, f"부록 B 출처 형식 오류: {d['id']} -> {s}")
        if not d.get("uncertainty"):
            fail(errors, f"부록 B 불확실성 메모 누락: {d['id']}")

    # ---- 부록 C
    if c.get("schemaVersion") != 1 or c.get("dataset") != "guides_appendix_c":
        fail(errors, "부록 C 헤더가 올바르지 않습니다")
    posts = c.get("posts", [])
    if len(posts) != EXPECTED_C_POSTS:
        fail(errors, f"부록 C 글 수가 13이 아닙니다: {len(posts)}")
    c_ids: set[str] = set()
    unconfirmed: set[str] = set()
    for p in posts:
        if p["id"] in c_ids:
            fail(errors, f"부록 C id 중복: {p['id']}")
        c_ids.add(p["id"])
        if not ID_RE.match(p["id"]):
            fail(errors, f"부록 C id 형식 오류: {p['id']}")
        if not p.get("url", "").startswith("https://gall.dcinside.com/"):
            fail(errors, f"부록 C URL 오류: {p['id']} -> {p.get('url')}")
        if p["status"] == "미확인":
            unconfirmed.add(str(p.get("postNo")))
            if not p.get("statusNote"):
                fail(errors, f"부록 C 미확인 글에 statusNote 없음: {p['id']}")
            if p.get("sections"):
                fail(errors, f"부록 C 미확인 글에 본문 섹션이 있음: {p['id']}")
        else:
            if not p["rawMarkdown"].strip():
                fail(errors, f"부록 C 본문 누락: {p['id']}")
            if not p.get("sources"):
                fail(errors, f"부록 C 출처 누락: {p['id']}")
    if unconfirmed != EXPECTED_C_UNCONFIRMED:
        fail(errors, f"부록 C 미확인 글 목록 불일치: {unconfirmed}")
    excluded = {e["postNo"] for e in c.get("excluded", [])}
    if excluded != EXPECTED_C_EXCLUDED:
        fail(errors, f"부록 C 제외 글 목록 불일치: {excluded}")
    if not c.get("uncertainty"):
        fail(errors, "부록 C 불확실성·주의 목록 누락")

    # ---- 충돌 기록
    if conflicts.get("dataset") != "integrated_conflicts" or not conflicts.get("conflicts"):
        fail(errors, "충돌 기록 데이터가 비어 있습니다")
    all_ids = b_ids | c_ids
    for cf in conflicts.get("conflicts", []):
        if len(cf.get("values", [])) < 2:
            fail(errors, f"충돌 항목은 양쪽 값 2개 이상이어야 합니다: {cf.get('id')}")
        for v in cf.get("values", []):
            if v.get("ref") not in all_ids:
                fail(errors, f"충돌 참조 문서 id 없음: {cf.get('id')} -> {v.get('ref')}")
            if not v.get("quote") or not v.get("value"):
                fail(errors, f"충돌 값/인용 누락: {cf.get('id')}")

    # 충돌 예시가 실제 원문에 양쪽 다 남아 있는지(핵심 대수 확인)
    b4 = next(d for d in b_docs if d["id"] == "guide_b_4")
    if "무술 63" not in b4["rawMarkdown"].replace(" ", "") and "무술63" not in b4["rawMarkdown"].replace(" ", ""):
        fail(errors, "부록 B 원문에 무술 63 충돌 값이 없습니다")
    if "무술 65" not in b4["rawMarkdown"].replace(" ", "") and "무술65" not in b4["rawMarkdown"].replace(" ", ""):
        fail(errors, "부록 B 원문에 무술 65 충돌 값이 없습니다")
    c73405 = next(p for p in posts if p.get("postNo") == "73405")
    if "수유동 탐사" not in c73405["rawMarkdown"]:
        fail(errors, "부록 C 글 73405 원문에 수유동 탐사가 없습니다")
    b6 = next(d for d in b_docs if d["id"] == "guide_b_6")
    if "수유동 탐사" not in b6["rawMarkdown"]:
        fail(errors, "부록 B 확률 문서 원문에 수유동 탐사가 없습니다")

    # ---- 나무위키 확장팩·기본 최근 추가 절 (namu_encounters_ext.json)
    namu_ext = json.loads(files["namu_ext"].read_text(encoding="utf-8"))
    if namu_ext.get("schemaVersion") != 1 or namu_ext.get("dataset") != "namu_encounters_ext":
        fail(errors, "나무위키 신규 자산 헤더(schemaVersion/dataset)가 올바르지 않습니다")
    if namu_ext.get("sourceType") != "namu_wiki_summary" or "미대조" not in str(namu_ext.get("sourceTypeNote", "")):
        fail(errors, "나무위키 신규 자산에 인게임 미대조 위키 요약 표기가 없습니다")
    ne_enc = namu_ext.get("encounters", [])
    ne_packs = namu_ext.get("packs", [])
    ne_docs = namu_ext.get("documents", [])
    ne_stats = namu_ext.get("dedupe", {})

    def norm_title(text: str) -> str:
        s = unicodedata.normalize("NFC", text)
        s = re.sub(r"^\d+(?:\.\d+)*\.?\s+", "", s)
        s = re.sub(r"\([^()]*\)|（[^（）]*）", "", s)
        s = re.sub(r"[\W_]+", "", s, flags=re.UNICODE)
        return s.lower()

    def norm_existing(text: str) -> set[str]:
        out = {norm_title(text)}
        if " — " in text:
            out.add(norm_title(text.split(" — ")[0]))
        out.discard("")
        return out

    existing_norms: dict[str, str] = {}
    for path in sorted(EVENTS.glob("*.json")):
        d = json.loads(path.read_text(encoding="utf-8"))
        for n in norm_existing(d["event"]["title"]):
            existing_norms[n] = f"namu:{d['id']}"
    for e in encounters:
        existing_norms[norm_title(e["title"])] = f"seore:{e['id']}"

    if len(ne_packs) != 51:
        fail(errors, f"나무위키 신규 팩 수가 51(확장팩 50 + 기본 1)이 아닙니다: {len(ne_packs)}")
    pack_keys = {p["key"] for p in ne_packs}
    if len(pack_keys) != len(ne_packs):
        fail(errors, "나무위키 신규 packs key 중복")
    if sum(1 for p in ne_packs if p.get("document") == "expansion") != 50:
        fail(errors, "나무위키 신규 확장팩 문서가 50개가 아닙니다")
    if sum(1 for p in ne_packs if p.get("document") == "basic") != 1:
        fail(errors, "나무위키 신규 기본 인카운터 문서가 1개가 아닙니다")
    if len(ne_docs) != len(ne_packs):
        fail(errors, f"나무위키 신규 documents 수 불일치: {len(ne_docs)} != {len(ne_packs)}")
    for p in ne_packs:
        if not p.get("url", "").startswith("https://namu.wiki/w/"):
            fail(errors, f"나무위키 신규 팩 출처 URL 오류: {p['key']} -> {p.get('url')}")
        if not p.get("lastModified"):
            fail(errors, f"나무위키 신규 팩 최근 수정일 누락: {p['key']}")
    if not ne_stats:
        fail(errors, "나무위키 신규 dedupe 통계 누락")
    else:
        if ne_stats["totalParsed"] != 1599 or ne_stats["expansionParsed"] != 1592 or ne_stats["basicParsed"] != 7:
            fail(errors, f"나무위키 신규 파싱 건수 불일치: {ne_stats}")
        if ne_stats["uniqueAfterWithinFileDedupe"] != ne_stats["totalParsed"] - ne_stats["withinFileDuplicatesRemoved"]:
            fail(errors, "나무위키 신규 파일 내 중복 통계 산식 불일치")
        if ne_stats["includedNewUnique"] != ne_stats["uniqueAfterWithinFileDedupe"] - ne_stats["existingOverlapRemoved"]:
            fail(errors, "나무위키 신규 최종 건수 통계 산식 불일치")
        if ne_stats["existingOverlapRemoved"] != ne_stats["existingOverlapNamu"] + ne_stats["existingOverlapSeore"]:
            fail(errors, "나무위키 신규 기존 겹침 통계 산식 불일치")
        if ne_stats["numericChanceIncluded"] + ne_stats["unconfirmedChanceIncluded"] != ne_stats["includedNewUnique"]:
            fail(errors, "나무위키 신규 확률 포함/미확인 통계 산식 불일치")
        if ne_stats["includedNewUnique"] != len(ne_enc):
            fail(errors, f"나무위키 신규 최종 건수와 encounters 수 불일치: {ne_stats['includedNewUnique']} != {len(ne_enc)}")
    if len(ne_enc) < 1420 or len(ne_enc) > 1450:
        fail(errors, f"나무위키 신규 반영 건수가 기대 범위(~1,438) 밖입니다: {len(ne_enc)}")

    ne_ids: set[str] = set()
    ne_norm_seen: set[str] = set()
    ne_pack_counts: dict[str, int] = {}
    ne_numeric = 0
    ne_unconfirmed = 0
    for e in ne_enc:
        eid = e["id"]
        if eid in ne_ids:
            fail(errors, f"나무위키 신규 id 중복: {eid}")
        ne_ids.add(eid)
        if not ID_RE.match(eid):
            fail(errors, f"나무위키 신규 id 형식 오류: {eid}")
        if e["pack"] not in pack_keys:
            fail(errors, f"나무위키 신규 pack 키 오류: {eid} -> {e['pack']}")
        ne_pack_counts[e["pack"]] = ne_pack_counts.get(e["pack"], 0) + 1
        if e.get("headingLevel") not in (4, 5, 6):
            fail(errors, f"나무위키 신규 소제목 단계 오류: {eid}")
        if not e.get("title") or not e.get("titleRaw") or not e.get("summary") or not e.get("rawBody"):
            fail(errors, f"나무위키 신규 제목/요약/원문 누락: {eid}")
        if not re.match(r"^\d+(?:\.\d+)*\.?\s+", e.get("titleRaw", "")):
            fail(errors, f"나무위키 신규 소제목 원문에 번호가 없음: {eid} -> {e.get('titleRaw')}")
        if f"- 내용: {e['summary']}" not in e["rawBody"]:
            fail(errors, f"나무위키 신규 요약이 원문 블록과 불일치: {eid}")
        if f"- 확률: {e['chance']['raw']}" not in e["rawBody"]:
            fail(errors, f"나무위키 신규 확률이 원문 블록과 불일치: {eid}")
        if not e.get("keywords"):
            fail(errors, f"나무위키 신규 키워드 누락: {eid}")
        src = e.get("source", {})
        if not src.get("url", "").startswith("https://namu.wiki/w/"):
            fail(errors, f"나무위키 신규 출처 URL 오류: {eid} -> {src.get('url')}")
        if src.get("checkedAt") != "2027-01-02":
            fail(errors, f"나무위키 신규 확인일 오류: {eid}")
        if not src.get("docLastModified") or not re.match(r"^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$", src.get("docLastModified", "")):
            fail(errors, f"나무위키 신규 문서 최근 수정일 오류: {eid} -> {src.get('docLastModified')}")
        if src.get("sourceType") != "namu_wiki_summary" or not ("미대조" in src.get("nature", "") or "대조 미실시" in src.get("nature", "")):
            fail(errors, f"나무위키 신규 위키 요약·미대조 표기 누락: {eid}")
        ch = e.get("chance", {})
        if ch.get("displayed") is not None or ch.get("guide") is not None or ch.get("measured") is not None:
            fail(errors, f"나무위키 신규 확률 displayed/guide/measured 는 null 이어야 함: {eid}")
        if ch.get("status") == "원문표기":
            ne_numeric += 1
            if not PERCENT_RE.search(ch.get("raw", "")) or not ch.get("percents"):
                fail(errors, f"나무위키 신규 원문표기 확률에 퍼센트 없음: {eid} -> {ch.get('raw')}")
            nums = [float(x) for x in re.findall(r"(\d+(?:\.\d+)?)%", ch["raw"])]
            if nums != ch.get("percents"):
                fail(errors, f"나무위키 신규 percents 와 raw 불일치: {eid}")
        elif ch.get("status") == "미확인":
            ne_unconfirmed += 1
            if ch.get("raw") != "미확인" or ch.get("percents"):
                fail(errors, f"나무위키 신규 미확인 확률 형식 오류: {eid}")
        else:
            fail(errors, f"나무위키 신규 확률 status 오류: {eid} -> {ch.get('status')}")
        nt = norm_title(e["title"])
        if not nt:
            fail(errors, f"나무위키 신규 정규화 제목 비어 있음: {eid}")
        if nt in ne_norm_seen:
            fail(errors, f"나무위키 신규 파일 안 중복 제목: {eid} -> {e['title']}")
        ne_norm_seen.add(nt)
        if nt in existing_norms:
            fail(errors, f"나무위키 신규 항목이 기존 자료와 제목 겹침: {eid} -> {e['title']} ({existing_norms[nt]})")
    for p in ne_packs:
        if p["encounterCount"] != ne_pack_counts.get(p["key"], 0):
            fail(errors, f"나무위키 신규 packs.encounterCount 불일치: {p['key']} {p['encounterCount']} != {ne_pack_counts.get(p['key'], 0)}")
    if ne_stats:
        if ne_numeric != ne_stats.get("numericChanceIncluded") or ne_unconfirmed != ne_stats.get("unconfirmedChanceIncluded"):
            fail(errors, f"나무위키 신규 확률 집계 불일치: {ne_numeric}/{ne_unconfirmed}")
    if norm_title("고통스러운 신음소리") in ne_norm_seen:
        fail(errors, "제목만 있는 목록의 항목이 포함되었습니다: 고통스러운 신음소리")
    if norm_title("번식을 억제할 방법") not in ne_norm_seen:
        fail(errors, "기본 인카운터 「7. 쥐 떼」 항목이 빠졌습니다")

    if errors:
        print(f"[FAIL] 커뮤니티 데이터 검증 실패 {len(errors)}건")
        for e in errors[:80]:
            print(" -", e)
        return 1
    print("[OK] 커뮤니티 데이터 검증 통과")
    print(f"  - 부록 A: {len(encounters)}건 {counts} · choices {sum(len(e['choices']) for e in encounters)}개 · 원문 숫자 확률 메모 {sum(1 for e in encounters if e['chance']['numericMentions'])}건")
    print(f"  - 부록 B: {len(b_docs)}개 문서")
    print(f"  - 부록 C: {len(posts)}개 글(미확인 {sorted(unconfirmed)}), 제외 {sorted(excluded)}")
    print(f"  - 충돌 기록: {len(conflicts.get('conflicts', []))}건 · 기존 나무위키 {len(namu_only)}건 유지 · 전체 사건 {len(namu_ids)}건")
    print(f"  - 나무위키 확장팩·기본 최근 추가 절 신규: {len(ne_enc)}건(확률 숫자 포함 {ne_numeric} · 미확인 {ne_unconfirmed}) · 팩 {len(ne_packs)}개")
    return 0


if __name__ == "__main__":
    sys.exit(main())
