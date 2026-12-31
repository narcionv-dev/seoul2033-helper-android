#!/usr/bin/env python3
"""AndroidManifest.xml 정적 검증 — 금지 권한/구성요소가 없고 필수 선언만 있는지 확인한다.

사용: python3 scripts/check_manifest.py <AndroidManifest.xml> [...]
     (여러 파일을 넘기면 모두 검사한다. 예: 소스 매니페스트 + CI 병합 매니페스트)
"""
from __future__ import annotations

import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ANDROID = "{http://schemas.android.com/apk/res/android}"

FORBIDDEN_PERMISSIONS = {
    "android.permission.INTERNET",
    "android.permission.ACCESS_NETWORK_STATE",
    "android.permission.ACCESS_WIFI_STATE",
    "android.permission.CAMERA",
    "android.permission.RECORD_AUDIO",
    "android.permission.BIND_ACCESSIBILITY_SERVICE",
    "android.permission.ACCESS_FINE_LOCATION",
    "android.permission.ACCESS_COARSE_LOCATION",
    "android.permission.READ_EXTERNAL_STORAGE",
    "android.permission.WRITE_EXTERNAL_STORAGE",
    "android.permission.QUERY_ALL_PACKAGES",
    "android.permission.REQUEST_INSTALL_PACKAGES",
}

FORBIDDEN_COMPONENTS = (
    "AccessibilityService",
    "MediaProjection",
    "MediaProjectionManager",
    "ScreenCapture",
    "VoiceInteractionService",
    "NotificationListenerService",
)

REQUIRED_PERMISSIONS = {
    "android.permission.SYSTEM_ALERT_WINDOW",
    "android.permission.FOREGROUND_SERVICE",
    "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
    "android.permission.POST_NOTIFICATIONS",
}


def check(path: Path) -> list[str]:
    errors: list[str] = []
    tree = ET.parse(path)
    root = tree.getroot()

    permissions: list[str] = []
    removed: list[str] = []
    for el in root.iter():
        tag = el.tag.split("}")[-1]
        if tag in ("uses-permission", "uses-permission-sdk-23"):
            name = el.get(ANDROID + "name", "")
            # tools:node="remove" 는 병합 시 제거 지시(실제 권한 아님) — 제거 목록으로 따로 확인한다.
            if el.get("{http://schemas.android.com/tools}node") == "remove":
                removed.append(name)
                continue
            permissions.append(name)

    perm_set = set(permissions)
    if removed:
        print(f"[manifest] {path}: remove 지시(병합 시 제거)={sorted(removed)}")
    for p in sorted(perm_set):
        if p in FORBIDDEN_PERMISSIONS:
            errors.append(f"금지 권한이 있습니다: {p}")
        if "ACCESSIBILITY" in p.upper() or "MEDIA_PROJECTION" in p.upper():
            errors.append(f"금지 계열 권한이 있습니다: {p}")

    for p in sorted(REQUIRED_PERMISSIONS):
        if p not in perm_set:
            errors.append(f"필수 권한이 없습니다: {p}")

    # 모든 구성요소 이름/속성 검사
    service_count = 0
    for el in root.iter():
        tag = el.tag.split("}")[-1]
        if tag == "service":
            service_count += 1
            name = el.get(ANDROID + "name", "")
            exported = el.get(ANDROID + "exported", "")
            fgs_type = el.get(ANDROID + "foregroundServiceType", "")
            for bad in FORBIDDEN_COMPONENTS:
                if bad.lower() in name.lower():
                    errors.append(f"금지 서비스 이름: {name}")
            if exported.lower() != "false":
                errors.append(f"서비스는 exported=false 여야 합니다: {name} (exported={exported!r})")
            if "specialUse" not in fgs_type.split("|"):
                errors.append(f"서비스 foregroundServiceType 에 specialUse 가 없습니다: {name} ({fgs_type!r})")
            props = [p for p in el if p.tag.split("}")[-1] == "property"]
            subt = [
                p for p in props
                if p.get(ANDROID + "name") == "android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
                and (p.get(ANDROID + "value") or "").strip() != ""
            ]
            if not subt:
                errors.append(f"서비스에 PROPERTY_SPECIAL_USE_FGS_SUBTYPE property 가 없습니다: {name}")
        for bad in FORBIDDEN_COMPONENTS:
            for attr in (ANDROID + "name",):
                val = el.get(attr, "")
                if tag == "activity" and bad.lower() in val.lower():
                    errors.append(f"금지 액티비티/컴포넌트: {val}")

    if service_count != 1:
        errors.append(f"서비스는 플로팅 참고창 1개만 있어야 합니다 (현재 {service_count}개)")

    # 리시버는 자동 시작(BOOT_COMPLETED 등) 트리거만 금지한다.
    # 예: androidx.profileinstaller 의 ProfileInstallReceiver 는 자동 시작과 무관한 라이브러리 리시버.
    boot_actions = (
        "BOOT_COMPLETED",
        "LOCKED_BOOT_COMPLETED",
        "QUICKBOOT_POWERON",
        "MY_PACKAGE_REPLACED",
        "PACKAGE_REPLACED",
        "USER_PRESENT",
        "PACKAGE_ADDED",
    )
    benign_receivers: list[str] = []
    for el in root.iter():
        tag = el.tag.split("}")[-1]
        if tag == "receiver":
            name = el.get(ANDROID + "name", "")
            receiver_actions = [
                a.get(ANDROID + "name", "")
                for a in el.iter()
                if a.tag.split("}")[-1] == "action"
            ]
            bad_actions = [a for a in receiver_actions if any(b in a for b in boot_actions)]
            if bad_actions:
                errors.append(f"자동 시작 리시버 금지: {name} actions={bad_actions}")
            else:
                benign_receivers.append(name)
    for el in root.iter():
        tag = el.tag.split("}")[-1]
        if tag == "action":
            val = el.get(ANDROID + "name", "")
            if "BOOT_COMPLETED" in val:
                errors.append("BOOT_COMPLETED 수신이 선언되어 있습니다.")
    if benign_receivers:
        print(f"[manifest] {path}: non-boot receivers (허용): {benign_receivers}")

    # application allowBackup=false 확인(선택적 경고성)
    print(f"[manifest] {path}: permissions={len(perm_set)}, services={service_count}, errors={len(errors)}")
    print("  permissions: " + ", ".join(sorted(p.rsplit('.', 1)[-1] for p in perm_set)))
    return errors


def main() -> int:
    if len(sys.argv) < 2:
        print("usage: check_manifest.py <AndroidManifest.xml> [...]")
        return 2
    all_errors: list[str] = []
    for arg in sys.argv[1:]:
        path = Path(arg)
        if not path.is_file():
            print(f"[FAIL] 파일 없음: {path}")
            return 2
        all_errors.extend(f"{path.name}: {e}" for e in check(path))
    if all_errors:
        for e in all_errors:
            print(f"[FAIL] {e}")
        return 1
    print("PASS: manifest 정적 검증 통과 (AccessibilityService·MediaProjection·INTERNET 등 금지 권한/구성요소 없음, 필수 선언 존재)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
