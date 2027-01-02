import json, copy, os

base = {
  "schemaVersion": 1,
  "id": "sample_event_slug",
  "event": {
    "title": "샘플 사건 제목",
    "keywords": ["샘플 화면 문구", "샘플 키워드"],
    "source": "테스트 픽스처(가짜 데이터)",
    "version": "테스트",
    "checked_at": "2026-12-30"
  },
  "choices": [
    {
      "label": "샘플 선택지 A",
      "requires": [
        {"type": "ability", "name": "근력", "level": 3},
        {"type": "gadget", "name": "권총", "level": 1}
      ],
      "selectable": "green",
      "chance": {
        "displayed": 80,
        "guide": 75,
        "measured": {"rate": 60, "samples": 5},
        "status": "확인",
        "note": "가젯 레벨에 따라 변동"
      },
      "outcome": {
        "success": {"text": "샘플 성공 결과", "gain": ["능력: 근력 +1"]},
        "failure": {"text": "샘플 실패 결과", "loss": ["부상"]},
        "one_time": False
      },
      "sources": ["https://example.invalid/wiki/sample"],
      "checked_at": "2026-12-30"
    }
  ]
}

def ch(choices, **kw):
    d = copy.deepcopy(base); d.update(kw); d["choices"] = choices; return d

def choice(**kw):
    c = copy.deepcopy(base["choices"][0]); c.update(kw); return c

fx = {}

# --- valid ---
fx["valid_full.json"] = (base, True)
c2 = choice(label="샘플 선택지 B", selectable="red",
            requires=[],
            chance={"displayed": None, "guide": None, "measured": {"rate": None, "samples": 0}, "status": "미확인", "note": None},
            outcome={"success": {"text": "", "gain": []}, "failure": {"text": "", "loss": []}, "one_time": True},
            sources=[{"url": "https://example.invalid/wiki/sample2", "checked_at": "2026-12-29", "version": "테스트"}],
            checked_at="2026-12-29")
fx["valid_multi_choice.json"] = (ch([base["choices"][0], c2]), True)
fx["valid_unknown_chance.json"] = (ch([choice(label="샘플 선택지 C", selectable="unknown",
            chance={"displayed": None, "guide": None, "measured": {"rate": None, "samples": 0}, "status": "미확인", "note": None})]), True)
fx["valid_guide_only.json"] = (ch([choice(label="샘플 선택지 D",
            chance={"displayed": None, "guide": 65, "measured": {"rate": None, "samples": 0}, "status": "확인", "note": None})]), True)
# 2027-01-02: 선택적 chance.curve(능력치 보정 확률 곡선) 검증용 픽스처. 수치는 가짜 검증 예시.
fx["valid_chance_curve.json"] = (ch([choice(label="샘플 선택지 E",
            chance={**base["choices"][0]["chance"], "curve": {"stat": "교섭", "a": 0.9, "b": 4.5, "note": "가짜 테스트 수치(검증 예시)"}})]), True)

# --- invalid ---
fx["invalid_empty_choices.json"] = (ch([]), False)
fx["invalid_duplicate_label.json"] = (ch([base["choices"][0], choice(label="샘플 선택지 A")]), True, False)  # schema-valid, loader rejects
fx["invalid_selectable.json"] = (ch([choice(selectable="yellow")]), False)
fx["invalid_samples_zero_rate.json"] = (ch([choice(
    chance={"displayed": None, "guide": None, "measured": {"rate": 50, "samples": 0}, "status": "확인", "note": None})]), False)
fx["invalid_unknown_with_number.json"] = (ch([choice(
    chance={"displayed": 40, "guide": None, "measured": {"rate": None, "samples": 0}, "status": "미확인", "note": None})]), False)
fx["invalid_status_mismatch.json"] = (ch([choice(
    chance={"displayed": None, "guide": None, "measured": {"rate": None, "samples": 0}, "status": "확인", "note": None})]), False)
fx["invalid_missing_choice_checked_at.json"] = (ch([{k: v for k, v in base["choices"][0].items() if k != "checked_at"}]), False)
fx["invalid_bad_id.json"] = (dict(base, id="Sample Event"), False)
fx["invalid_schema_version.json"] = (dict(base, schemaVersion=2), False)
fx["invalid_extra_field.json"] = (ch([choice(chance={**base["choices"][0]["chance"], "probability": 80})]), False)
fx["invalid_rate_range.json"] = (ch([choice(
    chance={"displayed": 120, "guide": None, "measured": {"rate": None, "samples": 0}, "status": "확인", "note": None})]), False)
fx["invalid_empty_sources.json"] = (ch([choice(sources=[])]), False)
fx["invalid_missing_outcome.json"] = (ch([{k: v for k, v in base["choices"][0].items() if k != "outcome"}]), False)

out = os.path.join(os.path.dirname(os.path.abspath(__file__)), "fixtures")
os.makedirs(out, exist_ok=True)
manifest = {}
for name, spec in fx.items():
    data, ok = spec[0], spec[1]
    loader_ok = spec[2] if len(spec) > 2 else ok
    with open(os.path.join(out, name), "w", encoding="utf-8") as f:
        json.dump(data, f, ensure_ascii=False, indent=2)
        f.write("\n")
    manifest[name] = {"schemaValid": ok, "loaderValid": loader_ok}
with open(os.path.join(out, "expected.json"), "w", encoding="utf-8") as f:
    json.dump(manifest, f, ensure_ascii=False, indent=2)
    f.write("\n")
print(len(fx))
