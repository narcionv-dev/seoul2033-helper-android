#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""서울 2033 헬퍼 — seore.org(부록 A) 인카운터 원문을 기존 사건 JSON 형식(events/*.json)으로 이식한다.

batch 1 = 50건(2027-01-02, PR #8), batch 2 = 100건(2027-01-02). 원본: app/src/main/assets/community/seore_encounters.json

변환 규칙(그룹 합의):
  * 스키마(schema/event.schema.json)는 batch 1 에서 건드리지 않았다. batch 2 에서 requires.type enum 에
    state(상태)·title(칭호)만 추가했다(주인 결정 #296 ②, 예: '미쳐버림').
  * label = 원문 선택지 문구 그대로. batch 2 에서 같은 사건 안 라벨이 겹치는 25건은 라벨 뒤에
    분기명을 괄호로 붙여 구분한다(주인 결정 #296 ①, PR #4 방식 — 예: '네, 좋아요! (수레 수리 부탁)').
    분기명은 원문의 소제목·부모 선택지 라벨·원문에 적힌 구획 이름에서만 따온다. 아래 BRANCH_NAMES 참고.
  * requires = 원문 괄호 조건을 ability/gadget/state 로 옮긴다. batch 2 에서 분류가 안 되던 조건은
    ability/gadget 으로 한 번 더 분류하고, 조건이 아닌 문구(확률·결과 서술·상태 수치 등)는 조건 없이
    (requires 빈 배열) 이식한다(주인 결정 #296 ③). 버린 문구는 DROP_TOKENS 에 적어 둔다.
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

# 원문 조건 토큰 → 스키마 requires.type.
ABILITIES = {
    "날렵함", "교섭", "근력", "관찰력", "영어", "음악적 재능", "컴퓨터 기술", "은신술",
    "험악한 얼굴", "강력한 직감", "거짓말 탐지", "요리 실력", "기계공학", "자물쇠 따기",
    "웅변", "손재주", "회계학", "저격총 사격술", "통솔력", "응급처치", "도둑", "철학",
    "역사학", "유머", "술 셈", "마술", "불굴의 투지", "서울 생태 지식", "야생의 친구",
    "능숙한 거짓말", "순수한 얼굴", "유도", "로망",
    # batch 2 에서 추가로 분류한 능력(주인 결정 #296 ③)
    "전기기술", "사격술", "소매치기", "야간 시야", "정치학", "게임 실력", "낚시 실력",
}
GADGETS = {
    "돈", "권총", "조립식 저격소총", "살충제", "롱패딩", "오토바이", "의약품", "생고기",
    "MP3", "방독면", "풀떼기", "인터넷 연결", "삽", "통기타", "우산", "초콜릿", "각설탕",
    "진통제", "쿠키", "개박하", "휴대용 발전기", "화염 방사기", "성경", "맥주", "검찰 배지",
    "찍찍이", "오목이 요리법", "비건요리법", "리트리버",  # 리트리버 = 동료 개(기존 사건의 '강아지'와 같은 가젯 취급)
    # batch 2 에서 추가로 분류한 가젯(주인 결정 #296 ③)
    "불꽃 일렉 기타", "부목", "화염병", "전자기 펄스 수류탄", "아스피린", "대전차포",
    # 원문이 가젯이라고 적은 것들: "실버 가젯 획득", "사자머리 가젯 획득", "진범, 실버 가젯 획득"
    "실버", "사자머리", "진범",
    # 동료(리트리버와 같은 가젯 취급): 원문에 '범창이 출동!', '적들을 쓸어버려! (독수리)', '초우에게 연락'
    "범창이", "독수리", "초우",
}
# 상태·칭호 — batch 2 에서 스키마 requires.type 에 state·title 을 추가했다(주인 결정 #296 ②).
# batch 3 에서는 배치 2 가 조건 없이 버렸던 상태 문구 가운데 원문이 조건으로 적은 3건을 state 로 옮겼다
# (주인 결정 #312 ①). 원문에서 선택지 결과로 적힌 '감기 획득'·'두통'은 조건이 아니라 GAINS 로 옮겼다.
STATES = {"미쳐버림", "좋은 평판", "예삐와 구면", "미군과 우호적"}
TITLES: set[str] = set()

# 원문 표기 흔들림을 스키마에 쓰는 이름으로 맞춘다.
NAME_ALIASES = {
    "자물쇠따기": "자물쇠 따기",
    "낚시실력": "낚시 실력",
    "불꽃일렉기타": "불꽃 일렉 기타",
    "서울생태지식": "서울 생태 지식",
    "게임실력": "게임 실력",
    "전기 기술": "전기기술",
    "화염방사기": "화염 방사기",
    "돈 한칸": "돈",
    "돈 1칸": "돈",
    "전자기 펄스 수류탄 2개": "전자기 펄스 수류탄",
}
# OR 조건 — batch 3 에서 스키마에 anyOf 를 추가해 표현한다(주인 결정 #312 ②).
# 원문 문구 → 대안 목록 + 원문 표기 메모. 화염병/화염방사기는 띄어쓰기만 다른 두 문구를
# 한 항목(같은 대안 목록)으로 정규화하고 원문 문구는 note 에 보존한다(주인 결정 #312 ③).
OR_GROUPS = {
    "맥주 or 요리 실력": {
        "anyOf": [{"type": "gadget", "name": "맥주"}, {"type": "ability", "name": "요리 실력"}],
        "note": "원문: 맥주 or 요리 실력",
    },
    "화염병 or 화염방사기": {
        "anyOf": [{"type": "gadget", "name": "화염병"}, {"type": "gadget", "name": "화염 방사기"}],
        "note": "원문: 화염병 or 화염방사기",
    },
    "화염 방사기 or 화염병": {
        "anyOf": [{"type": "gadget", "name": "화염병"}, {"type": "gadget", "name": "화염 방사기"}],
        "note": "원문: 화염 방사기 or 화염병",
    },
}
# 원문에서 선택지 결과로 적힌 획득 표기('+술 셈, 두통', '감기 획득' 등)는 조건이 아니라
# outcome.success.gain 으로 옮긴다(배치 3, 규칙 ① 상태 문구를 살피다 확인). key = (부록 A id, 선택지 인덱스).
# gain = outcome.success.gain 에 넣을 원문 표기, drop = 조건에서 빼야 하는 이름(원문에 '+X' 로 적힌 것).
GAINS: dict[tuple[str, int], dict] = {
    ("seore_special_009", 2): {"gain": ["감기"], "drop": []},
    ("seore_expansion_087", 6): {"gain": ["돈 1칸"], "drop": ["돈"]},
    ("seore_expansion_087", 8): {"gain": ["술 셈", "두통"], "drop": ["술 셈"]},
}
# 조건이 아닌 문구 — 확률 숫자, 결과·통과 서술, 능력/가젯이 아닌 수치·상태·소속.
# 주인 결정 #296 ③ 에 따라 조건 없이(requires 빈 배열) 이식한다.
DROP_TOKENS = {
    # 확률 숫자
    "5%", "10%", "30%", "50%", "60%", "80%", "100%",
    "5% 확률로 잭팟", "50% 확률로 폭탄!", "50% 확률로 -멘탈 1칸",
    # 통과·진행·종료 서술
    "통과", "확률적으로 통과", "이어짐", "진행", "인카운터 종료",
    # 결과 서술
    "일정 확률로 멘탈 -1", "멘탈 1칸 잃고 통과", "방탄조끼 또는 체력을 잃고 통과",
    "사격술 Lv.3이 있으면 돈을 얻고 통과", "손재주가 없다면 멘탈1을 잃고 손재주 획득",
    "멘탈 피해를 받고 체력 전부 회복", "체력 1칸 회복 후 통과", "강력한 직감 보유시 찍어서 통과",
    "멘탈 1칸과 돈 1칸을 얻고 통과",
    # 등장·해금 서술
    "85%확률을 뚫고 롱패딩을 획득했을 시 출몰", "첫 번째 조우에서 구매했어야만 가능",
    "두 번째 시도부터 가능",
    # 수치(체력·멘탈)
    "체력", "멘탈", "-체력", "-체력 1칸", "체력 1칸", "멘탈 1칸",
    # 상태·관계·소속 가운데 조건이 아닌 것 — 소속(교황군·기술자·자연주의자)은 state 가 아니다.
    # 좋은 평판·예삐와 구면·미군과 우호적은 batch 3 에서 state 로 옮겼다.
    # 감기 획득·두통은 원문에서 선택지 결과 표기라 state 조건이 아니라 GAINS 로 옮겼다(조건에서는 뺀다).
    "교황군", "기술자", "자연주의자", "감기 획득", "두통",
}

DOC_LABELS = {
    "기본 인카운터", "확장팩 인카운터", "확장팩 인카운터 — 잠실 칼리파",
    "랜덤 인카운터 (대형 스토리·위기·하드·레벨·기간한정)", "조건부 인카운터",
}

# batch 1(PR #8)에서 이식한 50건. 제목이 기존 events 46건과 겹치는 9건, 라벨 중복 사건,
# 조건 타입 미지원 사건은 제외했다.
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

# batch 2(2027-01-02) 100건 = batch 1 보류 53건(규칙 ①②③ 적용) + 다음 후보 100건 중 47건.
BATCH2_IDS = [
    # --- 보류 53건: 선택지 라벨 중복 25건 (규칙 ① 분기명 부여)
    "seore_basic_002", "seore_basic_007", "seore_basic_019", "seore_basic_031",
    "seore_basic_044", "seore_basic_045", "seore_basic_048", "seore_basic_068",
    "seore_basic_090", "seore_basic_094", "seore_basic_095", "seore_basic_099",
    "seore_basic_100", "seore_basic_107", "seore_special_007", "seore_special_028",
    "seore_conditional_012", "seore_expansion_018", "seore_expansion_037",
    "seore_expansion_056", "seore_expansion_062", "seore_expansion_102",
    "seore_jamsil_002", "seore_jamsil_003", "seore_jamsil_004",
    # --- 보류 53건: 요구 조건 타입 미지원 2건 (규칙 ② state 타입 추가)
    "seore_basic_056", "seore_basic_108",
    # --- 보류 53건: 요구 조건 분류 불가 26건 (규칙 ③ 재분류 / 조건 없이 이식)
    "seore_basic_017", "seore_basic_032", "seore_basic_038", "seore_basic_054",
    "seore_basic_069", "seore_basic_076", "seore_basic_080", "seore_special_009",
    "seore_special_010", "seore_special_020", "seore_special_022", "seore_special_023",
    "seore_special_024", "seore_special_025", "seore_special_034", "seore_special_042",
    "seore_conditional_011", "seore_conditional_031", "seore_expansion_005",
    "seore_expansion_031", "seore_expansion_043", "seore_expansion_053",
    "seore_expansion_060", "seore_expansion_066", "seore_expansion_087", "seore_jamsil_001",
    # --- 다음 후보 100건 중 47건(문서별 번갈아 뽑음: basic 14 · special 6 · conditional 14 · expansion 13)
    "seore_basic_003", "seore_special_008", "seore_conditional_001", "seore_expansion_003",
    "seore_basic_005", "seore_special_016", "seore_conditional_002", "seore_expansion_004",
    "seore_basic_006", "seore_special_030", "seore_conditional_003", "seore_expansion_006",
    "seore_basic_008", "seore_special_038", "seore_conditional_005", "seore_expansion_007",
    "seore_basic_009", "seore_special_043", "seore_conditional_006", "seore_expansion_008",
    "seore_basic_013", "seore_special_044", "seore_conditional_007", "seore_expansion_009",
    "seore_basic_018", "seore_conditional_008", "seore_expansion_011", "seore_basic_020",
    "seore_conditional_009", "seore_expansion_012", "seore_basic_021", "seore_conditional_010",
    "seore_expansion_013", "seore_basic_023", "seore_conditional_013", "seore_expansion_017",
    "seore_basic_025", "seore_conditional_016", "seore_expansion_019", "seore_basic_035",
    "seore_conditional_017", "seore_expansion_020", "seore_basic_037", "seore_conditional_020",
    "seore_expansion_021", "seore_basic_043", "seore_conditional_021",
]

# batch 3(2027-01-02) 42건 = batch 2 뒤에 남은 후보 전부(직업 목록 10건·제목 겹침 1건은 제외 유지).
BATCH3_IDS = [
    # basic 14
    "seore_basic_053", "seore_basic_055", "seore_basic_059", "seore_basic_061",
    "seore_basic_064", "seore_basic_070", "seore_basic_078", "seore_basic_083",
    "seore_basic_084", "seore_basic_097", "seore_basic_103", "seore_basic_105",
    "seore_basic_106", "seore_basic_110",
    # conditional 12
    "seore_conditional_022", "seore_conditional_025", "seore_conditional_026",
    "seore_conditional_027", "seore_conditional_028", "seore_conditional_030",
    "seore_conditional_032", "seore_conditional_033", "seore_conditional_042",
    "seore_conditional_043", "seore_conditional_044", "seore_conditional_045",
    # expansion 16
    "seore_expansion_027", "seore_expansion_029", "seore_expansion_030",
    "seore_expansion_051", "seore_expansion_054", "seore_expansion_055",
    "seore_expansion_057", "seore_expansion_058", "seore_expansion_059",
    "seore_expansion_061", "seore_expansion_063", "seore_expansion_064",
    "seore_expansion_065", "seore_expansion_067", "seore_expansion_068",
    "seore_expansion_069",
]

# 규칙 ① — 같은 사건 안에서 선택지 라벨이 겹치는 경우 라벨 뒤에 붙일 분기명.
# 값은 원문 구조에서만 따온다: 원문의 소제목(####·굵은 줄), 부모 선택지 라벨, 원문에 적힌 구획 이름.
# 원문 어디에도 맥락이 없는 첫 화면 선택지는 '처음 선택지'로 표시한다.
BRANCH_NAMES: dict[str, dict[int, str]] = {
    "seore_basic_002": {1: "읽어본다", 4: "무시한다", 2: "읽어본다", 5: "무시한다"},
    "seore_basic_007": {4: "안볼래요!", 10: "이상한 남자", 15: "창조주 좀 불러와 보거라."},
    "seore_basic_019": {0: "길리슈트", 2: "군복", 1: "길리슈트", 3: "군복"},
    "seore_basic_031": {
        3: "로망",
        4: "각설탕+능숙한 거짓말+거짓말 탐지",
        5: "로망을 판다고?",
        6: "처음 선택지",
    },
    "seore_basic_044": {0: "처음 선택지", 5: "내지 않는다"},
    "seore_basic_045": {4: "외적을 막는 것을 도와준다.", 5: "처음 선택지"},
    "seore_basic_048": {3: "처음 선택지", 4: "한 번 더"},
    "seore_basic_068": {1: "읽어본다", 3: "처음 선택지"},
    "seore_basic_090": {
        9: "흰 고라니 고기를 먹고 있는 약탈자",
        15: "비둘기 고기를 먹고 있는 약탈자",
        12: "흰 고라니 고기를 먹고 있는 약탈자",
        17: "비둘기 고기를 먹고 있는 약탈자",
    },
    "seore_basic_094": {2: "무슨물건?", 4: "다시 만났을 때"},
    "seore_basic_095": {0: "처음 선택지", 6: "다시 만났을 때"},
    "seore_basic_099": {2: "민병대에게 다가간다.", 4: "처음 선택지"},
    "seore_basic_100": {
        10: "지원을 위해 왔다", 17: "협찬할게!",
        7: "신자다.", 14: "지원을 위해 왔다", 21: "협찬할게!",
    },
    "seore_basic_107": {2: "처음 선택지", 10: "여기서 뭘 할 수 있지?"},
    "seore_special_007": {8: "첫 번째 조우", 16: "두 번째 조우"},
    "seore_special_028": {
        4: "물고기 낚을 시", 14: "크라켄 낚을 시",
        7: "배스 입질", 9: "크라켄 입질", 10: "크라켄 입질 후속",
        8: "배스 입질", 12: "크라켄 입질 후속", 13: "크라켄 입질",
    },
    "seore_conditional_012": {0: "의약품", 1: "진통제"},
    "seore_expansion_018": {
        34: "전자기 펄스 수류탄을 판다고?", 36: "강화 수술은 뭐야?",
        37: "첫 번째 문제", 41: "두 번째 문제",
        46: "함정", 49: "어려울 것 같습니다.",
    },
    "seore_expansion_037": {
        7: "작은 일개미 무리", 23: "병정 개미", 28: "방패병 개미", 40: "검객 개미",
        36: "총을 쏜 뒤", 37: "총을 쏜 뒤", 38: "총을 쏜 뒤", 39: "총을 쏜 뒤",
        41: "검객 개미", 42: "검객 개미", 43: "검객 개미", 44: "검객 개미",
    },
    "seore_expansion_056": {7: "담쟁이덩굴로 뒤덮인 방음벽", 10: "황소너구리의 소굴"},
    "seore_expansion_062": {3: "골키퍼", 7: "수비수", 11: "미드필더", 15: "공격수"},
    "seore_expansion_102": {12: "기술자 편", 16: "자연주의자 편"},
    "seore_jamsil_002": {47: "38층 오염된 공기", 49: "39층 웅덩이", 51: "40층 부패한 냄새"},
    "seore_jamsil_003": {
        25: "54층 화염 방사 터렛", 28: "55층 대테러 로봇 전투부대",
        30: "56층 전뇌침투바이러스", 33: "57층 극세 사이즈 곤충형 폭탄",
    },
    "seore_jamsil_004": {7: "65층 다트", 20: "72층 수영장"},
}


def clean(text: str) -> str:
    return re.sub(r"\s+", " ", (text or "")).strip()


def event_id(src_id: str) -> str:
    """community 쪽 id(seore_basic_014 등)와 겹치지 않게 seore_ev_ 접두를 붙인다."""
    return "seore_ev_" + src_id[len("seore_"):]


LEVEL_RES = (
    re.compile(r"^(.*?)\s*(?:Lv\.?|Lvl\.?|레벨)\s*(\d+)$", re.I),
    re.compile(r"^(.*?)\s*(\d+)\s*레벨$", re.I),
)


def parse_requires(tokens: list[str]) -> list[dict]:
    out: list[dict] = []
    for token in tokens:
        for part in re.split(r"[,+]", token):
            part = clean(part).lstrip("+-").strip()
            if not part:
                continue
            if part in DROP_TOKENS:
                continue
            if part in OR_GROUPS:
                group = OR_GROUPS[part]
                item: dict = {"anyOf": [dict(alt) for alt in group["anyOf"]]}
                if group.get("note"):
                    item["note"] = group["note"]
                out.append(item)
                continue
            level = None
            for regex in LEVEL_RES:
                m = regex.match(part)
                if m:
                    part, level = clean(m.group(1)), int(m.group(2))
                    break
            name = NAME_ALIASES.get(part, part)
            if name in STATES:
                kind = "state"
            elif name in TITLES:
                kind = "title"
            elif name in ABILITIES:
                kind = "ability"
            elif name in GADGETS:
                kind = "gadget"
            else:
                raise ValueError(f"조건 분류 불가: {part}")
            req: dict = {"type": kind, "name": name}
            if level is not None:
                req["level"] = level
            out.append(req)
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
    branches = BRANCH_NAMES.get(src_id, {})

    keywords: list[str] = []

    def add_keyword(kw: str) -> None:
        kw = clean(kw)
        # 한 글자 조각·숫자만 있는 조각·영문 기호는 검색에 쓸모가 없어 뺀다.
        if len(kw) < 2 or kw.isdigit() or kw in {"vs"}:
            return
        if kw in DOC_LABELS or kw == encounter.get("section"):
            return
        # 규칙 ③: 'A or B' 원문 문구는 검색어로 넣지 않는다(대안 이름은 requires 루프에서 각각 넣는다).
        if " or " in kw:
            return
        if kw not in keywords:
            keywords.append(kw)

    add_keyword(clean(encounter["title"]))
    for kw in encounter.get("keywords", []):
        add_keyword(kw)

    choices = []
    for index, c in enumerate(encounter["choices"]):
        label = clean(c["label"])
        branch = branches.get(index)
        if branch:
            # 규칙 ①: 같은 사건 안 라벨 중복을 분기명으로 구분한다(PR #4 방식).
            label = f"{label} ({branch})"
        result = clean(c["result"])
        requires = parse_requires(c["requirements"])
        gain_entry = GAINS.get((src_id, index))
        gain: list[str] = []
        if gain_entry:
            # 원문에서 결과(획득)로 적힌 표기는 조건이 아니다 — requires 에서 빼고 gain 에 넣는다.
            drop = set(gain_entry.get("drop", []))
            requires = [req for req in requires if req.get("name") not in drop]
            gain = list(gain_entry["gain"])
        choices.append({
            "label": label,
            "requires": requires,
            "selectable": "unknown",
            "chance": {
                "displayed": None,
                "guide": None,
                "measured": {"rate": None, "samples": 0},
                "status": "미확인",
                "note": notes.get(clean(c["label"])),
            },
            "outcome": {
                "success": {"text": result, "gain": gain},
                "failure": {"text": "", "loss": []},
                "one_time": False,
                "next": {"success": next_route(result), "failure": "미확인"},
            },
            "sources": [{"url": source_url, "checked_at": CHECKED_AT, "version": None}],
            "checked_at": CHECKED_AT,
        })

    for c in choices:
        for req in c["requires"]:
            if "anyOf" in req:
                # anyOf(OR 조건)는 대안 이름을 각각 검색 키워드로 넣는다.
                for alt in req["anyOf"]:
                    add_keyword(alt["name"])
                continue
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
    ids = BATCH1_IDS + BATCH2_IDS + BATCH3_IDS
    if len(set(ids)) != len(ids):
        print("[FAIL] 배치 목록에 같은 id 가 두 번 있습니다")
        return 1
    missing = [i for i in ids if i not in by_id]
    if missing:
        print(f"[FAIL] 원본에 없는 id: {missing}")
        return 1

    written = 0
    for src_id in ids:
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
    print(f"[OK] {written}건 {'검사' if '--check' in sys.argv else '작성'} 완료 (batch 1 {len(BATCH1_IDS)} + batch 2 {len(BATCH2_IDS)} + batch 3 {len(BATCH3_IDS)})")
    return 0


if __name__ == "__main__":
    sys.exit(main())
