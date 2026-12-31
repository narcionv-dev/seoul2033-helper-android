#!/usr/bin/env python3
"""서울 2033 스키마 v2(ZIP 원본) 픽스처 17개를 expected.json 과 대조 검증한다.

- JSON Schema: Draft 2020-12 (`Draft202012Validator`) + `FormatChecker()` (날짜 format 포함)
- loaderValid: schemaValid 이고, 사건 안 choices[].label 중복이 없고, 파일 단독 기준 id 규칙(스키마) 통과.
  (전역 id 중복은 여러 파일을 함께 로드할 때의 로더 규칙이므로 17개 픽스처 단독 대조에서는 제외한다.)
- loadable = schemaValid && loaderValid 파생 확인.
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

from jsonschema import Draft202012Validator, FormatChecker

ROOT = Path(__file__).resolve().parent.parent
SCHEMA_PATH = ROOT / "schema" / "event.schema.json"
FIXTURES_DIR = ROOT / "schema" / "fixtures"
EXPECTED_PATH = FIXTURES_DIR / "expected.json"


def loader_errors(instance: object) -> list[str]:
    """스키마로 표현할 수 없는 로더 규칙(사건 안 choice label 중복)."""
    errors: list[str] = []
    if not isinstance(instance, dict):
        return errors
    choices = instance.get("choices")
    if isinstance(choices, list):
        labels: list[str] = []
        for choice in choices:
            if isinstance(choice, dict) and isinstance(choice.get("label"), str):
                labels.append(choice["label"])
        seen: set[str] = set()
        dupes: set[str] = set()
        for label in labels:
            if label in seen:
                dupes.add(label)
            seen.add(label)
        if dupes:
            errors.append(f"duplicate choice label within event: {sorted(dupes)}")
    return errors


def main() -> int:
    schema = json.loads(SCHEMA_PATH.read_text(encoding="utf-8"))
    expected: dict[str, dict[str, bool]] = json.loads(EXPECTED_PATH.read_text(encoding="utf-8"))

    # expected.json 은 schemaValid, loaderValid 두 키만 유지해야 한다.
    for name, exp in expected.items():
        keys = set(exp.keys())
        if keys != {"schemaValid", "loaderValid"}:
            print(f"[FAIL] expected.json 키 오류: {name} -> {sorted(keys)}")
            return 1

    checker = FormatChecker()
    if "date" not in checker.checkers:
        print("[FAIL] FormatChecker 에 date 검사기가 없습니다.")
        return 1
    # 날짜 format 검증기가 실제로 존재하지 않는 날짜를 거부하는지 확인한다.
    if checker.conforms("2026-02-31", "date") or not checker.conforms("2026-12-30", "date"):
        print("[FAIL] FormatChecker date 동작이 기대와 다릅니다.")
        return 1

    validator = Draft202012Validator(schema, format_checker=checker)

    fixture_files = sorted(
        p for p in FIXTURES_DIR.glob("*.json") if p.name != "expected.json"
    )
    names = [p.name for p in fixture_files]

    missing = sorted(set(expected) - set(names))
    extra = sorted(set(names) - set(expected))
    if missing or extra:
        print(f"[FAIL] 픽스처 목록 불일치 missing={missing} extra={extra}")
        return 1

    print(f"schema: {SCHEMA_PATH.relative_to(ROOT)} (Draft 2020-12 + FormatChecker)")
    print(f"fixtures: {len(names)}개, expected.json: {len(expected)}개")
    print("-" * 92)
    print(f"{'fixture':44} {'schema':>8} {'loader':>8} {'loadable':>9}  result")
    print("-" * 92)

    mismatches: list[str] = []
    schema_valid_count = 0
    loader_valid_count = 0
    loadable_count = 0

    for path in fixture_files:
        name = path.name
        try:
            instance = json.loads(path.read_text(encoding="utf-8"))
            schema_valid = validator.is_valid(instance)
            errors = [e.message for e in validator.iter_errors(instance)]
        except json.JSONDecodeError as exc:
            instance = None
            schema_valid = False
            errors = [f"JSON parse error: {exc}"]
        loader_errs = loader_errors(instance) if schema_valid else []
        loader_valid = bool(schema_valid and not loader_errs)
        loadable = bool(schema_valid and loader_valid)

        exp = expected[name]
        ok = (exp["schemaValid"] == schema_valid) and (exp["loaderValid"] == loader_valid)
        if schema_valid:
            schema_valid_count += 1
        if loader_valid:
            loader_valid_count += 1
        if loadable:
            loadable_count += 1
        if not ok:
            mismatches.append(
                f"{name}: expected schemaValid={exp['schemaValid']} loaderValid={exp['loaderValid']}, "
                f"actual schemaValid={schema_valid} loaderValid={loader_valid}"
            )

        status = "OK" if ok else "MISMATCH"
        print(f"{name:44} {str(schema_valid):>8} {str(loader_valid):>8} {str(loadable):>9}  {status}")
        if not schema_valid and name in ("invalid_duplicate_label.json",):
            print(f"    schema errors: {errors[:1]}")

    print("-" * 92)
    print(
        f"합계: fixtures={len(names)} schemaValid={schema_valid_count} "
        f"loaderValid={loader_valid_count} loadable={loadable_count} "
        f"schemaInvalid={len(names) - schema_valid_count}"
    )
    print(
        "expected 대조: "
        + ("17/17 일치" if not mismatches else f"{len(names) - len(mismatches)}/{len(names)} 일치, {len(mismatches)}건 불일치")
    )
    if mismatches:
        for m in mismatches:
            print(f"[MISMATCH] {m}")
        return 1
    if len(names) != 17:
        print(f"[FAIL] 픽스처 수가 17개가 아닙니다: {len(names)}")
        return 1
    print("PASS: 17개 픽스처 모두 expected.json 과 일치 (loadable = schemaValid && loaderValid)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
