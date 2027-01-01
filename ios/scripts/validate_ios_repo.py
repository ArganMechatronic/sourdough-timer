#!/usr/bin/env python3
"""Automated Linux validation suite for Crumb iOS repository (Milestone M4)."""

from __future__ import annotations

import pathlib
import plistlib
import re
import sys
import xml.etree.ElementTree as ET
import yaml

ROOT = pathlib.Path(__file__).resolve().parents[2]
IOS_DIR = ROOT / "ios"
VIEWS_DIR = IOS_DIR / "CrumbApp" / "Sources" / "Views"
CRUMB_CORE_DIR = IOS_DIR / "Packages" / "CrumbCore"


def assert_true(cond: bool, msg: str) -> None:
    if not cond:
        raise AssertionError(msg)


def validate_yaml_files() -> None:
    project_yml = IOS_DIR / "project.yml"
    workflow_yml = ROOT / ".github" / "workflows" / "build-ios.yml"

    project_data = yaml.safe_load(project_yml.read_text(encoding="utf-8"))
    assert_true(project_data["name"] == "CrumbApp", "project.yml name must be CrumbApp")
    assert_true(
        project_data["options"]["deploymentTarget"]["iOS"] == "17.0",
        "project.yml must target iOS 17.0",
    )
    assert_true("CrumbCore" in project_data["packages"], "project.yml must link CrumbCore")
    assert_true("CrumbApp" in project_data["targets"], "project.yml must define CrumbApp target")

    # Guard against self-referential $(VAR) target overrides masking xcconfig values
    app_settings = project_data["targets"]["CrumbApp"].get("settings", {}).get("base", {})
    for key, val in app_settings.items():
        if isinstance(val, str):
            assert_true(
                val.strip() != f"$({key})",
                f"Self-referential setting {key}: {val} in project.yml masks xcconfig",
            )

    workflow_data = yaml.safe_load(workflow_yml.read_text(encoding="utf-8"))
    assert_true("jobs" in workflow_data, "build-ios.yml must define jobs")
    runs_ons = [j.get("runs-on") for j in workflow_data["jobs"].values()]
    assert_true(
        all(r in {"macos-15", "macos-15-intel"} for r in runs_ons),
        f"Expected macos-15 / macos-15-intel runners, got {runs_ons}",
    )
    wf_text = workflow_yml.read_text(encoding="utf-8")
    assert_true("swift test" in wf_text, "CI must run swift test")
    assert_true("xcodegen generate" in wf_text, "CI must run xcodegen generate")
    assert_true("CODE_SIGNING_ALLOWED=NO" in wf_text, "CI must disable code signing")


def validate_plist() -> None:
    plist_path = IOS_DIR / "CrumbApp" / "Resources" / "Info.plist"
    with plist_path.open("rb") as fh:
        plist = plistlib.load(fh)

    url_types = plist.get("CFBundleURLTypes", [])
    assert_true(bool(url_types), "Info.plist missing CFBundleURLTypes")
    schemes = url_types[0].get("CFBundleURLSchemes", [])
    assert_true(
        schemes == ["$(GOOGLE_IOS_URL_SCHEME)"],
        f"CFBundleURLSchemes must reference $(GOOGLE_IOS_URL_SCHEME), got {schemes}",
    )
    assert_true(
        plist.get("NSAppTransportSecurity", {}).get("NSAllowsLocalNetworking") is True,
        "Info.plist must enable NSAllowsLocalNetworking",
    )
    assert_true(bool(plist.get("NSLocalNetworkUsageDescription")), "Missing NSLocalNetworkUsageDescription")
    assert_true(bool(plist.get("NSLocationWhenInUseUsageDescription")), "Missing NSLocationWhenInUseUsageDescription")
    assert_true(
        plist.get("UILaunchStoryboardName") == "LaunchScreen",
        "Info.plist must define UILaunchStoryboardName == LaunchScreen",
    )
    orientations = plist.get("UISupportedInterfaceOrientations", [])
    assert_true(
        bool(orientations) and "UIInterfaceOrientationPortrait" in orientations,
        "Info.plist must define UISupportedInterfaceOrientations",
    )
    assert_true(bool(plist.get("NSCameraUsageDescription")), "Missing NSCameraUsageDescription")
    assert_true(bool(plist.get("NSPhotoLibraryUsageDescription")), "Missing NSPhotoLibraryUsageDescription")


def validate_r1_launch_and_navigation() -> None:
    storyboard_path = IOS_DIR / "CrumbApp" / "Resources" / "LaunchScreen.storyboard"
    assert_true(storyboard_path.is_file(), "LaunchScreen.storyboard missing")
    tree = ET.parse(storyboard_path)
    root = tree.getroot()
    assert_true(root.tag == "document", "LaunchScreen.storyboard root tag must be <document>")

    content_view_path = VIEWS_DIR / "ContentView.swift"
    assert_true(content_view_path.is_file(), "ContentView.swift missing")
    content_text = content_view_path.read_text(encoding="utf-8")
    assert_true("TabView" not in content_text, "R1 violation: ContentView.swift must not contain TabView")
    assert_true(
        "NavigationStack" not in content_text,
        "R1 violation: ContentView.swift must not contain outer NavigationStack",
    )


def validate_configs_and_gitignore() -> None:
    gitignore = (ROOT / ".gitignore").read_text(encoding="utf-8")
    assert_true("ios/Config/Signing.xcconfig" in gitignore, ".gitignore must exclude ios/Config/Signing.xcconfig")
    assert_true(".gradle" in gitignore and "*.keystore" in gitignore, ".gitignore broke existing Android rules")

    base_cfg = (IOS_DIR / "Config" / "Base.xcconfig").read_text(encoding="utf-8")
    assert_true(
        "GOOGLE_IOS_URL_SCHEME = com.googleusercontent.apps.placeholder" in base_cfg,
        "Base.xcconfig must set valid non-empty placeholder GOOGLE_IOS_URL_SCHEME",
    )
    assert_true("GOOGLE_IOS_CLIENT_ID =" in base_cfg, "Base.xcconfig must define GOOGLE_IOS_CLIENT_ID")
    assert_true('#include? "Signing.xcconfig"' in base_cfg, "Base.xcconfig must optionally include Signing.xcconfig")
    assert_true((IOS_DIR / "Config" / "Signing.xcconfig.example").is_file(), "Signing.xcconfig.example missing")
    assert_true(not (IOS_DIR / "Config" / "Signing.xcconfig").exists(), "Signing.xcconfig must not be committed")


def validate_no_hardcoded_secrets() -> None:
    files_to_scan = list(IOS_DIR.rglob("*")) + [ROOT / ".github" / "workflows" / "build-ios.yml"]
    for path in files_to_scan:
        if not path.is_file() or path.name == "validate_ios_repo.py" or "__pycache__" in path.parts:
            continue
        text = path.read_text(encoding="utf-8", errors="ignore")
        assert_true("GOCSPX-" not in text, f"Found Google OAuth secret in {path}")
        for match in re.findall(r"([A-Za-z0-9._-]+)\.apps\.googleusercontent\.com", text):
            assert_true(
                match in {"placeholder", "your-ios-client-id", "<client-id-prefix>"},
                f"Suspicious non-placeholder Google Client ID '{match}' in {path}",
            )
        team_matches = re.findall(r"DEVELOPMENT_TEAM\s*=\s*([A-Z0-9]{10})", text)
        assert_true(not team_matches, f"Hardcoded Apple Team ID {team_matches} in {path}")


def validate_swiftui_flat_style_and_shaping() -> None:
    view_files = sorted(VIEWS_DIR.glob("*.swift"))
    assert_true(len(view_files) >= 10, f"Expected >= 10 SwiftUI view files, found {len(view_files)}")

    divider_count = 0
    for vf in view_files:
        text = vf.read_text(encoding="utf-8")
        assert_true("GroupBox" not in text, f"Forbidden GroupBox in {vf.name}")
        assert_true(".border(" not in text, f"Forbidden .border( in {vf.name}")
        assert_true(
            re.search(r"\.overlay\([^)]*\.stroke", text) is None,
            f"Forbidden outlined .overlay(...stroke...) card in {vf.name}",
        )
        if "Divider()" in text:
            divider_count += 1

    assert_true(divider_count >= 7, f"Expected Divider() across views, found in {divider_count} files")

    shaping_text = (VIEWS_DIR / "ShapingView.swift").read_text(encoding="utf-8")
    cold_proof_text = (VIEWS_DIR / "ColdProofView.swift").read_text(encoding="utf-8")
    assert_true("perLoafWeightLabel" in shaping_text, "ShapingView must display per-loaf weight")
    assert_true("perLoafWeightLabel" in cold_proof_text, "ColdProofView must display per-loaf weight")


def validate_crumb_core_parity() -> None:
    scaling = (CRUMB_CORE_DIR / "Sources" / "CrumbCore" / "ScalingCalculator.swift").read_text(encoding="utf-8")
    session = (CRUMB_CORE_DIR / "Sources" / "CrumbCore" / "BakeSession.swift").read_text(encoding="utf-8")
    client = (CRUMB_CORE_DIR / "Sources" / "CrumbCore" / "CrumbApiClient.swift").read_text(encoding="utf-8")

    for symbol in [
        "q10Fermentation = 2.3",
        "singleLoafDoughWeightGrams",
        "bulkMixFactor",
        "projectDynamicBulk",
        "TempSample",
        "HourlyTempForecast",
    ]:
        assert_true(symbol in scaling, f"ScalingCalculator.swift missing {symbol}")

    for symbol in ["afterReset", "copy.name = \"\"", "splitOneLoafToBaking", "parentBakeUuid", "batchUuid"]:
        assert_true(symbol in session, f"BakeSession.swift missing {symbol}")

    for endpoint in [
        "/health",
        "/api/v1/bakes",
        "/api/v1/bakes/sync",
        "/api/v1/stats",
        "/api/v1/auth/google",
        "/api/v1/auth/logout",
        "/api/v1/me",
        "/api/v1/leaderboard",
        "/api/v1/users/",
        "/api/v1/families",
        "/api/v1/families/join",
        "/api/v1/families/current",
        "/api/v1/families/leave",
        "/api/v1/families/current/bakes",
        "/actions",
        "status == 409",
    ]:
        assert_true(endpoint in client, f"CrumbApiClient.swift missing {endpoint}")

    test_files = list((CRUMB_CORE_DIR / "Tests" / "CrumbCoreTests").glob("*.swift"))
    assert_true(len(test_files) >= 3, "Expected >= 3 CrumbCoreTests suites")
    assert_true((ROOT / "docs" / "IOS_SETUP.md").is_file(), "docs/IOS_SETUP.md missing")


def validate_swift_compile_guards() -> None:
    google_auth = (IOS_DIR / "CrumbApp" / "Sources" / "Services" / "GoogleAuthService.swift").read_text(encoding="utf-8")
    assert_true("import UIKit" in google_auth, "GoogleAuthService.swift must import UIKit for UIApplication/UIWindowScene")

    for swift_file in IOS_DIR.rglob("*.swift"):
        text = swift_file.read_text(encoding="utf-8")
        assert_true(
            re.search(r"String\s*\(\s*format\s*:\s*Locale\(", text) is None,
            f"Swapped String(format: Locale(...) argument order in {swift_file}",
        )
        assert_true(
            "%@" not in text,
            f"Avoid Objective-C %@ format specifier with Swift.String in {swift_file}; use Swift interpolation",
        )


def main() -> int:
    checks = [
        ("YAML (project.yml & build-ios.yml)", validate_yaml_files),
        ("Info.plist XML & URL schemes", validate_plist),
        ("R1 LaunchScreen.storyboard XML & ContentView navigation", validate_r1_launch_and_navigation),
        ("Config xcconfig & .gitignore", validate_configs_and_gitignore),
        ("Zero hardcoded Team IDs / OAuth secrets", validate_no_hardcoded_secrets),
        ("SwiftUI X-style Divider & Shaping weight", validate_swiftui_flat_style_and_shaping),
        ("CrumbCore SPEC v4 & Q10 parity", validate_crumb_core_parity),
        ("Swift compile & XcodeGen guards", validate_swift_compile_guards),
    ]
    for label, fn in checks:
        fn()
        print(f"[PASS] {label}")
    print("All iOS validation checks passed.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
