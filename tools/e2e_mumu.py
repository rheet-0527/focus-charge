#!/usr/bin/env python3
"""MuMu + adb 端到端验证，零第三方依赖。

flow=full（默认）：P8 完整闭环
    首页 → 设置（音效/震动/干扰/强度/方向写档）→ 主题页（8 套/锁定/切护眼深色生效 FC_THEME/切回暖陶）→
    记录页 → 选包页（9 包/锁态，均已填充题库）→ 数字冲锋·热身（暂停/继续、通关、结算、FC_ACH 成就、
    写档、再来一局、退出）→ 记录页刷新 → 成就页（1/6 初次专注）→
    语文·静夜思（文字题与提示）→ 自动方向下对局中横竖屏切换保进度（FC_LAYOUT/FC_BOARD）→
    恢复方向为竖屏 → 休息提醒（fc_rest_sec 缩短阈值：提示出现/知道了关闭/只触发一次/退出清零）→
    内容包接入（英语短句 / 图标序列含 icon 渲染 / fc_unlock_packs=pack_ai 后 AI 通识 RAG 全流程）→ 重启保档。
flow=single：单局回归（数字或文字题）
    支持 --verify-disturb-off / --verify-replay / --expect-disturb / --board-shot-wait。
flow=release：release 包实跑（无 run-as、无 FC_ 日志；含「检查更新 → 已是最新」真实 GitHub 链路）。
flow=update：P10 在线升级全链路（debug：本机 HTTP 更新服务 + adb reverse，1.1.0 → 当前版本：
    静默发现新版本 → 下载 → 权限门 → 系统安装器 → 升级保档 → 缓存/校验失败/HTTP 500/稍后/节流/已是最新）。
flow=upgrade：P10 release 跨版本在线升级（dist 里旧版 release → GitHub 最新版：玩一局 → 检查更新 →
    下载真实 Release APK → 系统安装器 → 新版本启动且存档保留）。
"""
from __future__ import annotations

import argparse
import hashlib
import http.server
import json
import re
import subprocess
import sys
import threading
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
TOOLS = ROOT / "tools"
APK = ROOT / "app/build/outputs/apk/debug/app-debug.apk"
RELEASE_APK = ROOT / "app/build/outputs/apk/release/app-release.apk"
PKG = "com.myhome.focuscharge"
ACTIVITY = f"{PKG}/.ui.MainActivity"
UPDATE_TARGET_DIR = ROOT / ".e2e/update-target"
# 旧版（1.1.0）debug/release 包作为「升级前」载体；当前源码版本作为「升级后」目标
OLD_VERSION = "1.1.0"
OLD_VERSION_CODE = 2
UPDATE_OLD_DEBUG_APK = UPDATE_TARGET_DIR / f"app-debug-{OLD_VERSION}.apk"
UPDATE_OLD_RELEASE_APK = ROOT / "dist" / f"focus-charge-{OLD_VERSION}-release.apk"


def _gradle_version() -> tuple[int, str]:
    """版本号唯一来源：app/build.gradle.kts（与 tools/sync_version.py 同源）。"""
    text = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
    code = re.search(r"versionCode\s*=\s*(\d+)", text)
    name = re.search(r'versionName\s*=\s*"([^"]+)"', text)
    if not code or not name:
        raise RuntimeError("app/build.gradle.kts 缺少 versionCode / versionName")
    return int(code.group(1)), name.group(1)


APP_VERSION_CODE, APP_VERSION = _gradle_version()
UPDATE_NEW_DEBUG_APK = UPDATE_TARGET_DIR / f"app-debug-{APP_VERSION}.apk"
ADB = Path(r"C:\Program Files\Netease\MuMu\nx_main\adb.exe")
CLI = Path(r"C:\Program Files\Netease\MuMu\nx_main\mumu-cli.exe")
SCREEN_RESULT = TOOLS / "e2e_result.png"
SCREEN_SELECT = TOOLS / "e2e_select.png"
SCREEN_BOARD = TOOLS / "e2e_board.png"

PACK_NAMES = {
    "pack_number": "数字冲锋",
    "pack_icon_seq": "图标序列",
    "pack_chinese": "语文",
    "pack_english": "英语",
    "pack_science_primary": "小学科学",
    "pack_grade7": "七年级",
    "pack_grade8": "八年级",
    "pack_grade9": "九年级",
    "pack_ai": "AI 通识",
}
ALL_PACK_NAMES = list(PACK_NAMES.values())
LAYOUT_RE = re.compile(
    r"FC_LAYOUT rows=(\d+) cols=(\d+) cell=(\d+) gap=(\d+) boardW=(\d+) boardH=(\d+) "
    r"w=(\d+) h=(\d+) landscape=(true|false)"
)


def run(cmd: list[str], timeout: int = 90) -> str:
    proc = subprocess.run(
        cmd, capture_output=True, text=True, encoding="utf-8", errors="replace", timeout=timeout
    )
    return proc.stdout or ""


ADB_TARGET: str | None = None


def adb(*args: str, timeout: int = 90) -> str:
    cmd = [str(ADB)]
    # 本机可能同时存在其它 adb 设备/emulator-5554；显式绑定 MuMu 端口，避免 "more than one device"
    if ADB_TARGET and args and args[0] not in ("connect", "devices", "start-server", "kill-server"):
        cmd += ["-s", ADB_TARGET]
    return run([*cmd, *args], timeout=timeout)


# ---------------------------------------------------------------- device / app

def ensure_emulator() -> tuple[int, bool]:
    """返回 (adb_port, 是否由本脚本启动)。冷启动时需等 adbd 与包管理真正就绪。"""
    info = json.loads(run([str(CLI), "info", "-v", "0"]))
    started_by_me = False
    if not info.get("is_android_started"):
        run([str(CLI), "control", "-v", "0", "launch"], timeout=180)
        started_by_me = True
        deadline = time.time() + 90
        while time.time() < deadline:
            info = json.loads(run([str(CLI), "info", "-v", "0"]))
            if info.get("is_android_started") and info.get("player_state") == "start_finished":
                break
            time.sleep(2)
        else:
            raise RuntimeError("MuMu 模拟器启动超时")
    port = int(info.get("adb_port", 16384))
    global ADB_TARGET
    ADB_TARGET = f"127.0.0.1:{port}"
    deadline = time.time() + 120
    while time.time() < deadline:
        adb("connect", f"127.0.0.1:{port}")
        state = adb("get-state").strip()
        if state == "device":
            boot = adb("shell", "getprop", "sys.boot_completed").strip()
            pm_ok = adb("shell", "pm", "path", "android").strip()
            if boot == "1" and pm_ok.startswith("package:"):
                return port, started_by_me
        time.sleep(2)
    raise RuntimeError("MuMu adb 未就绪（boot_completed / 包管理超时）")


def _install_ok(out: str) -> bool:
    # MuMu 的 adb 在签名冲突时会先打印假的 "Success" 行再打印 Failure，必须同时排除 Failure
    return "Success" in out and "Failure" not in out and "INSTALL_FAILED" not in out


def install_apk(apk: Path) -> str:
    """安装 APK；debug/release 签名不同导致 UPDATE_INCOMPATIBLE 时先卸载再装（避免静默装失败）。"""
    out = adb("install", "-r", str(apk))
    if _install_ok(out):
        return out
    if "INSTALL_FAILED_UPDATE_INCOMPATIBLE" in out or "signatures do not match" in out:
        adb("uninstall", PKG)
        second = adb("install", str(apk))
        if _install_ok(second):
            return second
        raise RuntimeError(f"卸载旧签名后安装仍失败: {second.strip()}")
    raise RuntimeError(f"安装 {apk.name} 失败: {out.strip()}")


def launch_fresh(clear_data: bool = False) -> dict:
    adb("shell", "am", "force-stop", PKG)
    install_apk(APK)
    if clear_data:
        adb("shell", "pm", "clear", PKG)
    adb("logcat", "-c")
    adb("shell", "am", "start", "-n", ACTIVITY)
    deadline = time.time() + 20
    last_err: Exception | None = None
    time.sleep(2.2)
    while time.time() < deadline:
        try:
            return read_profile()
        except RuntimeError as exc:
            last_err = exc
            time.sleep(0.5)
    raise RuntimeError(f"应用启动后未能读取存档: {last_err}")


def read_profile() -> dict:
    last = ""
    for _ in range(5):
        text = adb("shell", "run-as", PKG, "cat", "files/save/profile.json").strip()
        try:
            return json.loads(text)
        except json.JSONDecodeError:
            last = text
            time.sleep(0.25)
    raise RuntimeError(f"读取 profile.json 失败: {last[:200]}")


def wait_profile(pred, desc: str, timeout: float = 5.0) -> dict:
    deadline = time.time() + timeout
    profile = None
    while time.time() < deadline:
        profile = read_profile()
        if pred(profile):
            return profile
        time.sleep(0.25)
    raise AssertionError(f"存档未达到预期（{desc}）: {json.dumps(profile, ensure_ascii=False)[:400]}")


# ---------------------------------------------------------------- UI automation

def dump_tree(retries: int = 6):
    """导出当前界面 XML：exec-out 直接读回，不落临时文件。

    仅在 uiautomator 明确报告 dumped 后才读取文件——dump 失败（如对局计时动画导致
    could not get idle state）时设备上仍是上一屏的 window.xml，读回旧树会让点击落到错误坐标。
    """
    last = ""
    for _ in range(retries):
        out = adb("shell", "uiautomator", "dump", "/sdcard/window.xml")
        if "dumped to" not in out:
            last = out.strip()
            time.sleep(0.45)
            continue
        raw = adb("exec-out", "cat", "/sdcard/window.xml")
        start = raw.find("<?xml")
        if start < 0:
            start = raw.find("<hierarchy")
        if start >= 0:
            try:
                return ET.ElementTree(ET.fromstring(raw[start:]))
            except ET.ParseError as exc:
                last = str(exc)
        else:
            last = raw[:200]
        time.sleep(0.45)
    raise RuntimeError(f"uiautomator dump 失败: {last[:200]}")


def parse_nodes(tree):
    for node in tree.getroot().iter("node"):
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds") or "")
        if m:
            yield (node.get("text") or ""), tuple(int(g) for g in m.groups())


def screen_size(tree) -> tuple[int, int]:
    for node in tree.getroot().iter("node"):
        m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds") or "")
        if m:
            x1, y1, x2, y2 = (int(g) for g in m.groups())
            if x2 - x1 > 100 and y2 - y1 > 100:
                return x2 - x1, y2 - y1
    raise RuntimeError("无法读取屏幕边界")


def visible_texts(tree) -> set[str]:
    return {t for t, _ in parse_nodes(tree) if t}


def swipe(tree, forward: bool) -> None:
    w, h = screen_size(tree)
    cx = w // 2
    if forward:
        y1, y2 = int(h * 0.74), int(h * 0.40)
    else:
        y1, y2 = int(h * 0.36), int(h * 0.70)
    adb("shell", "input", "swipe", str(cx), str(y1), str(cx), str(y2), "260")
    time.sleep(0.35)


def _scan(text: str):
    tree = dump_tree()
    w, h = screen_size(tree)
    for t, b in parse_nodes(tree):
        if t == text:
            return b, tree, w, h
    return None, tree, w, h


def _in_view(bounds, h: int) -> bool:
    cy = (bounds[1] + bounds[3]) // 2
    return 40 <= cy <= h - 40


def locate(text: str, timeout: float = 8.0, scroll: bool = True, max_swipes: int = 8):
    deadline = time.time() + timeout
    b, tree, w, h = _scan(text)
    if b is not None and _in_view(b, h):
        return b
    if not scroll:
        while time.time() < deadline:
            time.sleep(0.35)
            b, tree, w, h = _scan(text)
            if b is not None:
                return b
        return None
    # 节点存在但在屏幕外：朝它所在方向滚动
    if b is not None:
        for _ in range(max_swipes):
            swipe(tree, forward=((b[1] + b[3]) // 2) > h - 40)
            b, tree, w, h = _scan(text)
            if b is not None and _in_view(b, h):
                return b
    # 先向下扫
    for _ in range(max_swipes):
        swipe(tree, forward=True)
        b, tree, w, h = _scan(text)
        if b is not None and _in_view(b, h):
            return b
    # 回到顶部再向下扫（覆盖目标位于当前视口上方的情况）
    for _ in range(max_swipes + 2):
        swipe(tree, forward=False)
        b, tree, w, h = _scan(text)
        if b is not None and _in_view(b, h):
            return b
    for _ in range(max_swipes):
        swipe(tree, forward=True)
        b, tree, w, h = _scan(text)
        if b is not None and _in_view(b, h):
            return b
    return None


def tap_text(text: str, timeout: float = 8.0, scroll: bool = True) -> tuple[int, int, int, int]:
    b = locate(text, timeout=timeout, scroll=scroll)
    if b is None:
        raise RuntimeError(f"当前界面找不到文案: {text}")
    adb("shell", "input", "tap", str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2))
    time.sleep(0.55)
    return b


def expect_text(text: str, timeout: float = 8.0, scroll: bool = False) -> None:
    if locate(text, timeout=timeout, scroll=scroll) is None:
        raise RuntimeError(f"未出现预期文案: {text}")


def tap_and_expect(tap_value: str, expect_value: str, attempts: int = 3) -> None:
    """点击后确认目标页出现；冷启动卡顿时偶发点击未生效，自动重试，避免整条流程假失败。"""
    last: Exception | None = None
    for _ in range(attempts):
        try:
            tap_text(tap_value)
        except RuntimeError as exc:
            if locate(expect_value, timeout=1.5, scroll=False) is not None:
                return
            raise exc
        if locate(expect_value, timeout=3.0, scroll=False) is not None:
            return
        last = RuntimeError(f"点击「{tap_value}」后未出现「{expect_value}」")
    raise last if last is not None else RuntimeError("tap_and_expect 失败")


def expect_prefix(prefix: str, timeout: float = 6.0, scroll: bool = False) -> None:
    deadline = time.time() + timeout
    while time.time() < deadline:
        tree = dump_tree()
        if any(t.startswith(prefix) for t in visible_texts(tree)):
            return
        if scroll:
            swipe(tree, forward=True)
        else:
            time.sleep(0.3)
    raise RuntimeError(f"未出现预期前缀文案: {prefix}")


def enter_pack_detail(name: str, prefix: str, tries: int = 3) -> None:
    """从选包页单击进入内容包详情，并确认详情页题量前缀出现。

    慢模拟器上「点击 → 导航」偶发延迟：单击可能被延后到下一屏才生效而误入首个关卡
    （full 2026-12-31 22:39 实测：点 AI 通识后落到「大模型一次生成流程」对局）。
    这里不盲目重点，而是先看当前在哪一屏：误入对局就点「退出」回详情页；仍在选包页才再点。
    """
    for _ in range(tries):
        tree = dump_tree()
        texts = visible_texts(tree)
        if "退出" in texts and "暂停" in texts:
            tap_text("退出", scroll=False)
            time.sleep(1.0)
            continue
        if "返回选包" in texts and any(t.startswith(prefix) for t in texts):
            return
        if "选择训练内容包" not in texts and "返回选包" in texts:
            # 停在别的详情页：先回选包页
            tap_text("返回选包", scroll=False)
            time.sleep(0.8)
            continue
        time.sleep(0.5)
        tap_text(name, scroll=True)
        deadline = time.time() + 12.0
        while time.time() < deadline:
            tree = dump_tree()
            texts = visible_texts(tree)
            if "返回选包" in texts and any(t.startswith(prefix) for t in texts):
                return
            if "退出" in texts and "暂停" in texts:
                break  # 误入对局，下一轮点「退出」
    raise RuntimeError(f"无法进入内容包详情: {name}（期望文案前缀 {prefix}）")


def go_home(max_steps: int = 5) -> None:
    for _ in range(max_steps):
        tree = dump_tree()
        texts = visible_texts(tree)
        if {"开始训练", "记录", "设置"} <= texts:
            return
        if "返回首页" in texts:
            tap_text("返回首页")
        elif "返回选包" in texts:
            tap_text("返回选包")
        else:
            raise RuntimeError(f"无法回到首页，当前文案: {sorted(texts)[:16]}")
    raise RuntimeError("回到首页步数过多")


def screenshot(name: str) -> Path:
    path = TOOLS / name
    adb("shell", "screencap", "-p", "/sdcard/focus_e2e.png")
    adb("pull", "/sdcard/focus_e2e.png", str(path))
    return path


# ---------------------------------------------------------------- logs / gameplay

def debug_log() -> str:
    return adb("logcat", "-d", "-s", "FocusChargeE2E", "FocusChargeVM")


def clear_log() -> None:
    adb("logcat", "-c")


def wait_board(level_id: str, timeout: float = 15.0) -> dict[int, tuple[int, int]]:
    deadline = time.time() + timeout
    pat = re.compile(rf"FC_BOARD level={re.escape(level_id)} cells=(.*)")
    while time.time() < deadline:
        matches = pat.findall(debug_log())
        if matches:
            cells = {
                int(idx): (int(x), int(y))
                for idx, x, y in re.findall(r"t(\d+)@(\d+),(\d+)", matches[-1])
            }
            if cells:
                return cells
        time.sleep(0.25)
    raise RuntimeError(f"未捕获到 {level_id} 的 FC_BOARD 确定性棋盘日志")


def start_manual_round() -> None:
    """学习类（序列题）关卡：预览不自动倒计时，需点击「开始」进入 PLAYING。"""
    expect_text("开始", timeout=8.0)
    tap_text("开始", scroll=False)


def wait_log_contains(needle: str, timeout: float = 10.0) -> str:
    deadline = time.time() + timeout
    while time.time() < deadline:
        log = debug_log()
        if needle in log:
            return log
        time.sleep(0.25)
    raise RuntimeError(f"日志中未出现: {needle}")


def wait_layout(landscape: bool, timeout: float = 10.0) -> dict:
    needle = "true" if landscape else "false"
    deadline = time.time() + timeout
    while time.time() < deadline:
        matches = [m for m in LAYOUT_RE.findall(debug_log()) if m[8] == needle]
        if matches:
            m = matches[-1]
            return {
                "rows": int(m[0]),
                "cols": int(m[1]),
                "cell": int(m[2]),
                "gap": int(m[3]),
                "boardW": int(m[4]),
                "boardH": int(m[5]),
                "w": int(m[6]),
                "h": int(m[7]),
                "landscape": m[8] == "true",
            }
        time.sleep(0.25)
    raise RuntimeError(f"未捕获到 landscape={landscape} 的 FC_LAYOUT 日志")


def tap_cells(cells: dict[int, tuple[int, int]], indexes=None) -> None:
    keys = sorted(cells) if indexes is None else list(indexes)
    for idx in keys:
        x, y = cells[idx]
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(0.1)


def set_rotation(landscape: bool) -> None:
    adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
    adb("shell", "settings", "put", "system", "user_rotation", "1" if landscape else "0")


def wait_screen_landscape(expected: bool, timeout: float = 8.0) -> None:
    deadline = time.time() + timeout
    last = None
    while time.time() < deadline:
        try:
            tree = dump_tree(retries=2)
            w, h = screen_size(tree)
            last = w > h
            if last == expected:
                return
        except RuntimeError:
            pass
        time.sleep(0.35)
    raise RuntimeError(f"屏幕方向未变为 landscape={expected}（当前 landscape={last}）")


def toggle_setting(label: str, key: str, desired: bool) -> None:
    state = read_profile()["settings"][key]
    if state == desired:
        return
    tap_text(f"{label} {'开' if state else '关'}")
    wait_profile(lambda p: bool(p["settings"][key]) == desired, f"{key}={desired}")


# ---------------------------------------------------------------- flows

def flow_full(args) -> int:
    # 清空应用数据后启动：默认设置、空记录、免费包解锁态均为确定性基线
    base = launch_fresh(clear_data=True)

    # 1. 首页
    expect_text("焦点冲锋")
    expect_text("开始训练")
    expect_text("记录")
    expect_text("成就")
    expect_text("设置")
    expect_text("累计星数")
    expect_text("完成第一局，点亮你的专注记录")
    screenshot("p7_home.png")
    print("[PASS] 首页：标题 / 三项统计 / 开始训练·记录·成就·设置 入口可见")

    # 2. 设置页：所有开关与档位写档并持久化
    tap_and_expect("设置", "体验反馈")
    screenshot("p6_settings.png")
    s0 = base["settings"]
    toggle_setting("音效", "sound", not s0["sound"])
    toggle_setting("音效", "sound", s0["sound"])
    toggle_setting("震动", "vibration", not s0["vibration"])
    toggle_setting("震动", "vibration", s0["vibration"])
    toggle_setting("干扰", "disturb_enabled", not s0["disturb_enabled"])
    toggle_setting("干扰", "disturb_enabled", s0["disturb_enabled"])
    for label, value in (("低", "low"), ("高", "high"), ("中", "mid")):
        tap_text(label, scroll=True)
        wait_profile(lambda p, v=value: p["settings"]["quality"] == v, f"quality={value}")
    tap_text("自动", scroll=True)
    wait_profile(lambda p: p["settings"]["orientation"] == "auto", "orientation=auto")
    screenshot("p6_settings_auto.png")

    # 2b. 主题页（P7）：8 套主题 / 锁定条件 / 切换即时生效并落盘 / 切回默认
    tap_and_expect("主题皮肤", "共 8 套 · 已解锁 3 套")
    expect_text("暖陶手作")
    expect_text("护眼深色")
    screenshot("p7_themes.png")
    theme_seen: set[str] = set()
    for _ in range(5):
        tree = dump_tree()
        theme_seen |= visible_texts(tree)
        if "森林" in theme_seen:
            break
        swipe(tree, forward=True)
    assert "水墨国风" in theme_seen, f"主题页缺少水墨国风: {sorted(t for t in theme_seen if '星' in t or '风' in t)}"
    assert "未解锁 · 累计 10 星解锁" in theme_seen, "水墨国风未显示 10 星解锁条件"
    assert "未解锁 · 累计 80 星解锁" in theme_seen, "森林未显示 80 星解锁条件"
    screenshot("p7_themes_bottom.png")
    tap_text("水墨国风", scroll=True)
    assert read_profile()["settings"]["theme"] == "warm_terracotta", "锁定主题不应被选中"
    clear_log()
    tap_text("护眼深色", scroll=True)
    wait_profile(lambda p: p["settings"]["theme"] == "default_dark", "theme=default_dark")
    wait_log_contains("FC_THEME id=default_dark")
    time.sleep(0.4)
    screenshot("p7_theme_dark.png")
    tap_text("暖陶手作", scroll=True)
    wait_profile(lambda p: p["settings"]["theme"] == "warm_terracotta", "theme=warm_terracotta")
    wait_log_contains("FC_THEME id=warm_terracotta")
    time.sleep(0.3)
    tap_and_expect("返回设置", "体验反馈")
    print("[PASS] 主题页：8 套列出，锁定主题显示星数条件且不可选，护眼深色切换生效(FC_THEME)并落盘，切回暖陶手作")

    assert "FATAL EXCEPTION" not in adb("logcat", "-d", "-t", "400"), "设置页出现崩溃"
    tap_and_expect("返回首页", "开始训练")
    print("[PASS] 设置页：音效/震动/干扰开关往返写档，强度低→高→中，方向自动，均持久化")

    # 3. 记录页（初始）
    tap_and_expect("记录", "训练记录")
    expect_text("累计星数")
    expect_text("最佳记录")
    expect_text("最近训练")
    expect_text("还没有训练记录，完成第一局后会出现在这里")
    expect_text("暂无最近训练")
    screenshot("p6_records.png")
    tap_and_expect("返回首页", "开始训练")
    print("[PASS] 记录页：累计数据 / 最佳记录 / 最近训练区块可见")

    # 4. 选包页：9 个内容包全部出现，锁定包显示解锁条件，P8 起均已填充题库
    tap_and_expect("开始训练", "选择训练内容包")
    screenshot("p6_packs.png")
    seen: set[str] = set()
    for _ in range(10):
        tree = dump_tree()
        seen |= visible_texts(tree)
        swipe(tree, forward=True)
    missing = [name for name in ALL_PACK_NAMES if name not in seen]
    assert not missing, f"选包页缺少内容包: {missing}"
    assert any("未解锁 · 15★ 解锁" == t for t in seen), "小学科学未显示 15★ 解锁"
    assert any("未解锁 · 30★ 解锁" == t for t in seen), "七年级/AI 通识未显示 30★ 解锁"
    assert any("未解锁 · 45★ 解锁" == t for t in seen), "八年级未显示 45★ 解锁"
    assert any("未解锁 · 60★ 解锁" == t for t in seen), "九年级未显示 60★ 解锁"
    assert not any("题库准备中" == t for t in seen), "P8 起所有内容包均应已填充题库"
    assert "已解锁 4 / 9 个内容包" in seen, f"解锁包计数异常，可见文案: {sorted(t for t in seen if '解锁' in t)}"
    screenshot("p6_packs_bottom.png")
    print("[PASS] 选包页：9 个内容包全部列出，锁定包显示 15/30/45/60★ 解锁条件，无空题库，已解锁 4/9")

    # 5. 数字冲锋 · 热身
    tap_and_expect("数字冲锋", "返回选包")
    expect_prefix("共 6 档")
    expect_text("热身", scroll=True)
    screenshot("p6_pack_number.png")
    portrait_layout = None
    clear_log()
    tap_text("热身")
    cells = wait_board("warmup")
    assert len(cells) == 12, f"热身棋盘应为 12 格: {len(cells)}"
    portrait_layout = wait_layout(landscape=False)
    assert portrait_layout["cell"] >= 44
    time.sleep(0.3)
    screenshot("p6_board.png")
    # 暂停 / 继续
    tap_text("暂停")
    expect_text("已暂停")
    expect_text("继续训练")
    tap_text("继续训练")
    time.sleep(0.3)
    for idx in sorted(cells):
        x, y = cells[idx]
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(0.1)
    wait_log_contains("type=FINISH", timeout=6.0)
    expect_text("完成！")
    expect_text("再来一局")
    expect_text("返回选关")
    time.sleep(0.2)
    screenshot("p6_result.png")
    warm_key = "pack_number:warmup"
    before = base.get("records", {}).get(warm_key, {}).get("play_count", 0)
    after = wait_profile(
        lambda p: p["records"].get(warm_key, {}).get("play_count", 0) == before + 1,
        "warmup play_count +1",
    )
    rec = after["records"][warm_key]
    assert rec["best_stars"] >= 1 and rec["best_errors"] == 0, f"热身结算异常: {rec}"
    assert after["checkin"]["days"] >= 1, "打卡未推进"
    assert "FC_ACH unlock=first_clear" in debug_log(), "首次通关未解锁成就日志 FC_ACH"
    assert after["achievements"].get("first_clear") == after["checkin"]["last_date"], \
        f"成就未写档: {after.get('achievements')}"
    assert "新成就：初次专注" in visible_texts(dump_tree()), "结算浮层未提示新成就"
    before_runs = len(base.get("recent_runs", {}).get(warm_key, []))
    assert len(after["recent_runs"][warm_key]) == min(before_runs + 1, 10), "recent_runs 未追加"
    # 再来一局：重新产出 12 格且未完成不误写存档
    clear_log()
    tap_text("再来一局")
    replay = wait_board("warmup")
    assert len(replay) == 12, f"再来一局棋盘格数不一致: {len(replay)}"
    assert read_profile()["records"][warm_key]["play_count"] == rec["play_count"], "再来一局未完成却误写存档"
    tap_and_expect("退出", "返回选包")
    print("[PASS] 数字冲锋·热身：暂停/继续 → 12 格通关 → 结算 3★/0 失误 → 写档+打卡+最近局 → 再来一局未误写 → 退出回包详情")

    # 6. 记录页刷新
    tap_and_expect("返回选包", "选择训练内容包")
    tap_and_expect("返回首页", "开始训练")
    expect_text("最近训练")
    expect_text("数字冲锋 · 热身")
    tap_and_expect("记录", "训练记录")
    expect_text("数字冲锋 · 热身", scroll=True)
    expect_prefix("最佳 ", scroll=True)
    screenshot("p6_records_after.png")
    tap_and_expect("返回首页", "开始训练")
    print("[PASS] 记录页：新成绩「数字冲锋 · 热身」进入最佳记录与最近训练，首页最近训练同步")

    # 6b. 成就页（P7）：首通解锁「初次专注」，其余保持未达成
    tap_and_expect("成就", "已解锁 1 / 6 枚徽章")
    expect_text("初次专注")
    expect_text("完成第一局训练")
    expect_prefix("20", scroll=True)  # 已解锁项带 YYYY-MM-DD 达成日期
    expect_text("未达成", scroll=True)
    screenshot("p7_achievements.png")
    tap_and_expect("返回首页", "开始训练")
    print("[PASS] 成就页：已解锁 1/6，初次专注带达成日期，其余徽章置灰未达成")

    # 7. 语文 · 静夜思
    tap_and_expect("开始训练", "选择训练内容包")
    tap_and_expect("语文", "返回选包")
    expect_prefix("共 3 道题")
    expect_text("静夜思")
    screenshot("p6_pack_chinese.png")
    cn_key = "pack_chinese:cn_poem_jingyesi_001"
    cn_before = read_profile()["records"].get(cn_key, {}).get("play_count", 0)
    clear_log()
    tap_text("静夜思")
    start_manual_round()
    cells = wait_board("cn_poem_jingyesi_001")
    assert len(cells) == 4, f"静夜思目标卡应为 4 张: {cells}"
    screenshot("p6_text_board.png")
    for idx in sorted(cells):
        x, y = cells[idx]
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(0.1)
    wait_log_contains("type=FINISH", timeout=6.0)
    expect_text("完成！")
    time.sleep(0.2)
    assert any(t.startswith("提示：") for t in visible_texts(dump_tree())), "结算未展示诗句提示"
    screenshot("p6_text_result.png")
    wait_profile(
        lambda p: p["records"].get(cn_key, {}).get("play_count", 0) == cn_before + 1,
        "静夜思 play_count +1",
    )
    tap_and_expect("返回选关", "返回选包")
    tap_and_expect("返回选包", "选择训练内容包")
    tap_and_expect("返回首页", "开始训练")
    print("[PASS] 语文·静夜思：4 目标 + 8 干扰卡棋盘 → 通关 → 结算诗句提示 → 写档 → 返回包详情")

    # 8. 旋屏保状态（当前方向设置为 auto）
    assert read_profile()["settings"]["orientation"] == "auto", "方向设置应为自动"
    tap_and_expect("开始训练", "选择训练内容包")
    tap_and_expect("数字冲锋", "返回选包")
    clear_log()
    tap_text("热身", scroll=True)
    portrait_cells = wait_board("warmup")
    assert len(portrait_cells) == 12
    for idx in (1, 2):
        x, y = portrait_cells[idx]
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(0.12)
    time.sleep(0.3)
    count_before_rot = read_profile()["records"][warm_key]["play_count"]
    clear_log()
    set_rotation(True)
    land_layout = wait_layout(landscape=True, timeout=12.0)
    land_cells = wait_board("warmup", timeout=12.0)
    assert land_layout["rows"] == 3 and land_layout["cols"] == 4, f"横屏布局行列异常: {land_layout}"
    assert land_layout["cell"] >= 44, f"横屏格子小于 44dp: {land_layout}"
    assert len(land_cells) == 12, f"横屏棋盘格数异常: {len(land_cells)}"
    time.sleep(0.3)
    screenshot("p6_landscape_board.png")
    assert {"rows": 3, "cols": 4, "cell": land_layout["cell"]} != {"rows": 3, "cols": 4, "cell": portrait_layout["cell"]}, \
        "横屏格子尺寸未按高度重排"
    print(
        f"[PASS] 横屏重排：cell={land_layout['cell']}dp gap={land_layout['gap']} "
        f"boardH={land_layout['boardH']} (竖屏 cell={portrait_layout['cell']}dp，仍 >=44dp)"
    )
    for idx in sorted(k for k in land_cells if k >= 3):
        x, y = land_cells[idx]
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(0.1)
    wait_log_contains("type=FINISH", timeout=6.0)
    expect_text("完成！")
    wait_screen_landscape(True, timeout=4.0)
    screenshot("p6_landscape_result.png")
    after_rot = wait_profile(
        lambda p: p["records"].get(warm_key, {}).get("play_count", 0) == count_before_rot + 1,
        "旋屏后通关写档",
    )
    assert "type=ERROR" not in debug_log(), "旋屏续点出现失误点击"
    assert after_rot["records"][warm_key]["best_errors"] == 0, "旋屏后通关成绩异常"
    print("[PASS] 旋屏保状态：已点 t1/t2 进度保留，横屏续点 t3..t12 通关并写档")

    # 转回竖屏并验证棋盘恢复竖屏布局
    set_rotation(False)
    wait_screen_landscape(False, timeout=6.0)
    tap_and_expect("返回选关", "返回选包")
    clear_log()
    tap_text("热身")
    p_layout = wait_layout(landscape=False, timeout=8.0)
    assert p_layout["cell"] == portrait_layout["cell"], f"竖屏布局未恢复: {p_layout} vs {portrait_layout}"
    tap_and_expect("退出", "返回选包")
    tap_and_expect("返回选包", "选择训练内容包")
    tap_and_expect("返回首页", "开始训练")
    print(f"[PASS] 转回竖屏：棋盘恢复 cell={p_layout['cell']}dp，状态保持")

    # 9. 恢复方向设置为竖屏
    tap_and_expect("设置", "体验反馈")
    tap_text("竖屏", scroll=True)
    wait_profile(lambda p: p["settings"]["orientation"] == "portrait", "orientation=portrait")
    tap_and_expect("返回首页", "开始训练")

    # 9b. 休息提醒（P7）：debug 入口 fc_rest_sec 缩短阈值；提示只弹一次、关闭后不复发、退出对局清零
    adb("shell", "am", "force-stop", PKG)
    clear_log()
    adb("shell", "am", "start", "-n", ACTIVITY, "--ei", "fc_rest_sec", "5")
    time.sleep(2.2)
    expect_text("开始训练")
    tap_and_expect("开始训练", "选择训练内容包")
    tap_and_expect("数字冲锋", "返回选包")
    clear_log()
    tap_text("热身")
    # 对局中 50ms tick 让 uiautomator 每次 dump 都要等约 10s 空闲超时：先按日志确认弹窗已触发，再放宽文案等待（16s 只够 1~2 次 dump，模拟器变慢时会漏采）
    wait_log_contains("FC_REST", timeout=16.0)
    expect_text("休息一下", timeout=40.0)
    expect_text("已经练了 5 分钟，休息一下眼睛吧", timeout=20.0)
    assert "FC_REST" in debug_log(), "休息提醒未打点 FC_REST"
    screenshot("p7_rest.png")
    tap_text("知道了", scroll=False, timeout=15.0)
    time.sleep(0.4)
    assert locate("休息一下", timeout=1.5, scroll=False) is None, "点「知道了」后提醒浮层未关闭"
    time.sleep(2.6)
    assert debug_log().count("FC_REST") == 1, f"同一局休息提醒重复触发: {debug_log().count('FC_REST')}"
    tap_and_expect("退出", "返回选包")
    clear_log()
    tap_text("热身")
    time.sleep(2.2)
    assert "FC_REST" not in debug_log(), "退出对局后休息计时未清零"
    tap_and_expect("退出", "返回选包")
    tap_and_expect("返回选包", "选择训练内容包")
    tap_and_expect("返回首页", "开始训练")
    print("[PASS] 休息提醒：fc_rest_sec=5 对局中弹出提示并 FC_REST 打点，知道了关闭只触发一次，退出清零")

    # 9c. 内容包接入（P8）：英语 / 图标序列（免费包），AI 通识用 debug 预置解锁后验证 llm-radar 知识点题库
    # 9b 的 fc_rest_sec=5 会留在当前进程里（对局 5 秒就弹休息浮层挡住后续点击），先不带参数重启回默认 5 分钟阈值
    adb("shell", "am", "force-stop", PKG)
    clear_log()
    adb("shell", "am", "start", "-n", ACTIVITY)
    time.sleep(2.2)
    expect_text("开始训练")
    tap_and_expect("开始训练", "选择训练内容包")
    tap_and_expect("英语", "返回选包")
    expect_prefix("共 10 道题")
    expect_text("My Morning")
    screenshot("p8_pack_english.png")
    en_key = "pack_english:en_daily_routine_001"
    en_before = read_profile()["records"].get(en_key, {}).get("play_count", 0)
    clear_log()
    tap_text("My Morning")
    start_manual_round()
    cells = wait_board("en_daily_routine_001")
    assert len(cells) == 4, f"英语 My Morning 目标卡应为 4 张: {cells}"
    time.sleep(0.3)
    screenshot("p8_english_board.png")
    for idx in sorted(cells):
        x, y = cells[idx]
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(0.1)
    wait_log_contains("type=FINISH", timeout=6.0)
    expect_text("完成！")
    wait_profile(
        lambda p: p["records"].get(en_key, {}).get("play_count", 0) == en_before + 1,
        "英语题写档",
    )
    tap_and_expect("返回选关", "返回选包")
    tap_and_expect("返回选包", "选择训练内容包")
    print("[PASS] 英语：10 道短句排序题，My Morning 4 张目标卡 + 干扰卡按序通关并写档")

    tap_and_expect("图标序列", "返回选包")
    expect_prefix("共 4 道题")
    expect_text("植物生长顺序")
    screenshot("p8_pack_icon.png")
    ic_key = "pack_icon_seq:icon_life_plant_001"
    ic_before = read_profile()["records"].get(ic_key, {}).get("play_count", 0)
    clear_log()
    tap_text("植物生长顺序")
    start_manual_round()
    cells = wait_board("icon_life_plant_001")
    assert len(cells) == 5, f"图标题目标卡应为 5 张: {cells}"
    time.sleep(0.3)
    screenshot("p8_icon_board.png")
    for idx in sorted(cells):
        x, y = cells[idx]
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(0.1)
    wait_log_contains("type=FINISH", timeout=6.0)
    expect_text("完成！")
    ic_after = wait_profile(
        lambda p: p["records"].get(ic_key, {}).get("play_count", 0) == ic_before + 1,
        "图标序列写档",
    )
    # 星数达标（15★）后结算应把小学科学写入 unlocked_packs
    stars_after_icon = sum(r.get("best_stars", 0) for r in ic_after["records"].values())
    if stars_after_icon >= 15:
        assert "pack_science_primary" in ic_after.get("unlocked_packs", []), \
            f"星数 {stars_after_icon} 达标后未把小学科学写入 unlocked_packs"
    tap_and_expect("返回选关", "返回选包")
    tap_and_expect("返回选包", "选择训练内容包")
    print("[PASS] 图标序列：植物生长顺序 5 张图标卡通关写档；星数达标后解锁包自动落盘")

    adb("shell", "am", "force-stop", PKG)
    clear_log()
    adb("shell", "am", "start", "-n", ACTIVITY, "--es", "fc_unlock_packs", "pack_ai")
    time.sleep(2.2)
    expect_text("开始训练")
    prof = wait_profile(lambda p: "pack_ai" in p.get("unlocked_packs", []), "fc_unlock_packs=pack_ai")
    assert "FC_PACK_UNLOCK debug=pack_ai" in debug_log(), "debug 预置解锁未打点 FC_PACK_UNLOCK"
    stars_now = sum(r.get("best_stars", 0) for r in prof["records"].values())
    pack_need = {"pack_science_primary": 15, "pack_grade7": 30, "pack_ai": 30, "pack_grade8": 45, "pack_grade9": 60}
    unlocked = 4 + sum(1 for pid, need in pack_need.items()
                       if stars_now >= need or pid in prof.get("unlocked_packs", []))
    tap_and_expect("开始训练", "选择训练内容包")
    expect_text(f"已解锁 {unlocked} / 9 个内容包")
    screenshot("p8_packs_unlocked.png")
    enter_pack_detail("AI 通识", "共 30 道题")
    expect_prefix("共 30 道题")
    expect_text("RAG 全流程", scroll=True)
    expect_text("存储并购时间线", scroll=True)
    screenshot("p8_ai_detail.png")
    ai_key = "pack_ai:ai_rag_pipeline_001"
    ai_before = read_profile()["records"].get(ai_key, {}).get("play_count", 0)
    clear_log()
    tap_text("RAG 全流程", scroll=True)
    start_manual_round()
    cells = wait_board("ai_rag_pipeline_001")
    assert len(cells) == 5, f"AI 通识 RAG 全流程目标卡应为 5 张: {cells}"
    time.sleep(0.3)
    screenshot("p8_ai_board.png")
    for idx in sorted(cells):
        x, y = cells[idx]
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(0.1)
    wait_log_contains("type=FINISH", timeout=6.0)
    expect_text("完成！")
    time.sleep(0.3)
    screenshot("p8_ai_result.png")
    wait_profile(
        lambda p: p["records"].get(ai_key, {}).get("play_count", 0) == ai_before + 1,
        "AI 通识写档",
    )
    # 结算浮层用系统返回键退出（与「返回选关」等价：backToIdle 回到发起页），
    # 避免 uiautomator 对相邻「再来一局 / 返回选关」两枚小芯片偶发点错（曾误触再来一局）
    adb("shell", "input", "keyevent", "4")
    expect_text("返回选包", timeout=10.0)
    tap_and_expect("返回选包", "选择训练内容包")
    tap_and_expect("返回首页", "开始训练")
    print("[PASS] AI 通识：30 道题（llm-radar 20 题 + 存储与内存生态 10 题），RAG 全流程 5 目标通关写档（fc_unlock_packs 预置解锁）")

    # 10. 重启保档
    expected = read_profile()
    adb("shell", "am", "force-stop", PKG)
    clear_log()
    adb("shell", "am", "start", "-n", ACTIVITY)
    time.sleep(2.2)
    expect_text("开始训练")
    expect_text("累计星数")
    assert read_profile() == expected, "重启后存档不一致"
    screenshot("p6_home_final.png")
    crash = adb("logcat", "-d", "-t", "800")
    assert "FATAL EXCEPTION" not in crash, "全流程出现 FATAL 崩溃"
    assert f"Force finishing activity {ACTIVITY}" not in crash, "Activity 被异常终止"
    print("[PASS] 重启保档：记录 / 设置 / 打卡与重启前完全一致")
    print(f"[PASS] P8 全流程通过，截图已保存到 {TOOLS}/p6_*.png、p7_*.png、p8_*.png")
    return 0


def _launch_release(clear_data: bool = False) -> None:
    """安装并冷启动 release 包（不可调试，无法 run-as 读存档）。"""
    adb("shell", "am", "force-stop", PKG)
    install_apk(RELEASE_APK)
    pkg_info = adb("shell", "dumpsys", "package", PKG)
    if "DEBUGGABLE" in pkg_info:
        raise RuntimeError("安装后仍是 debug 包（DEBUGGABLE），release 实跑中止")
    if clear_data:
        adb("shell", "pm", "clear", PKG)
    adb("logcat", "-c")
    adb("shell", "am", "start", "-n", ACTIVITY)


def _release_digits(count: int, timeout: float = 24.0) -> dict[int, tuple[int, int]]:
    """release 无 FC_BOARD 日志：等预览倒计时结束，从 uiautomator 文本节点取数字卡中心坐标。"""
    deadline = time.time() + timeout
    last: dict[int, tuple[int, int]] = {}
    while time.time() < deadline:
        tree = dump_tree(retries=3)
        cells: dict[int, tuple[int, int]] = {}
        for text, (x1, y1, x2, y2) in parse_nodes(tree):
            if text.isdigit() and 1 <= int(text) <= count:
                cells[int(text)] = ((x1 + x2) // 2, (y1 + y2) // 2)
        last = cells
        if len(cells) == count:
            return cells
        time.sleep(0.4)
    raise RuntimeError(f"release 棋盘未找齐 1..{count} 数字卡: {len(last)}/{count}")


def flow_release(args) -> int:
    """P9 release 实跑：无 run-as / 无 FC_ 调试日志，全部断言走 uiautomator 文案与界面。"""
    # 1. 冷启动首页（清数据后的确定性基线）
    _launch_release(clear_data=True)
    expect_text("开始训练", timeout=15.0)
    expect_text("记录")
    expect_text("成就")
    expect_text("设置")
    expect_text("累计星数")
    expect_text("完成第一局，点亮你的专注记录")
    expect_text(f"v{APP_VERSION} · 内容包 9 个")
    screenshot("p9_release_home.png")
    print(f"[PASS] release 首页：标题/统计/四入口可见，空档提示与「v{APP_VERSION} · 内容包 9 个」")

    # 2. 设置页与主题页可用（release 读不到存档，用 UI 文案核对开关往返）
    tap_and_expect("设置", "体验反馈")
    expect_text("主题皮肤")
    tap_text("音效 开")
    expect_text("音效 关")
    tap_text("音效 关")
    expect_text("音效 开")
    tap_and_expect("主题皮肤", "共 8 套 · 已解锁 3 套")
    expect_text("暖陶手作")
    expect_text("护眼深色")
    expect_text("使用中")
    tap_and_expect("返回设置", "体验反馈")
    screenshot("p9_release_settings.png")
    tap_and_expect("返回首页", "开始训练")
    print("[PASS] release 设置页：音效开关往返、主题页 8 套/已解锁 3 套/使用中标识正常")

    # 3. 记录页初始态
    tap_and_expect("记录", "训练记录")
    expect_text("还没有训练记录，完成第一局后会出现在这里")
    tap_and_expect("返回首页", "开始训练")
    print("[PASS] release 记录页：空档初始态正常")

    # 4. release 忽略 debug 预置参数 fc_unlock_packs；选包页 9 包 / 4 解锁 / 无空题库
    adb("shell", "am", "force-stop", PKG)
    clear_log()
    adb("shell", "am", "start", "-n", ACTIVITY, "--es", "fc_unlock_packs", "pack_ai")
    time.sleep(2.6)
    expect_text("开始训练", timeout=15.0)
    assert "FC_" not in debug_log(), f"release 仍输出调试日志: {debug_log()[:300]}"
    tap_and_expect("开始训练", "选择训练内容包")
    expect_text("已解锁 4 / 9 个内容包")
    seen: set[str] = set()
    for _ in range(10):
        tree = dump_tree()
        seen |= visible_texts(tree)
        if "AI 通识" in seen:
            break
        swipe(tree, forward=True)
    missing = [name for name in ALL_PACK_NAMES if name not in seen]
    assert not missing, f"选包页缺少内容包: {missing}"
    assert "未解锁 · 30★ 解锁" in seen, "release 下 AI 通识应保持未解锁（fc_unlock_packs 必须无效）"
    assert not any("题库准备中" == t for t in seen), "release 选包页仍出现空题库标记"
    tap_text("AI 通识", scroll=True)
    time.sleep(0.8)
    assert locate("返回选包", timeout=1.2, scroll=False) is None, "release 下锁定包竟可进入详情"
    screenshot("p9_release_packs.png")
    print("[PASS] release 选包页：9 包齐全、已解锁 4/9、锁定包显示星数条件且不可进，--es fc_unlock_packs 被忽略")

    # 5. 数字冲锋 · 热身：uiautomator 数字文本坐标点击 1..12 通关（无 FC_BOARD）
    tap_and_expect("数字冲锋", "返回选包")
    expect_prefix("共 6 档")
    expect_text("热身", scroll=True)
    tap_text("热身")
    time.sleep(5.0)  # 等 4s 预览倒计时结束进入 PLAYING，否则预览期的点击会被忽略
    cells = _release_digits(12)
    screenshot("p9_release_board.png")
    # 12 次点击合并成一条 shell 命令：逐次 adb 往返在慢机器上会把总耗时拖过 3★ 阈值（曾只得 2★）
    adb("shell", "; ".join(f"input tap {cells[i][0]} {cells[i][1]}" for i in sorted(cells)))
    expect_text("完成！", timeout=10.0)
    expect_text("再来一局")
    expect_text("返回选关")
    time.sleep(0.8)
    result_texts = visible_texts(dump_tree())
    assert "新成就：初次专注" in result_texts, "首通结算未提示「新成就：初次专注」"
    # 星数取结算浮层的三颗星文案（模拟器慢时探索性 dump 会拉长用时，可能得 2★）：按实际星数校验统计聚合
    star_text = next((t for t in result_texts if len(t) == 3 and set(t) <= {"★", "☆"}), "")
    assert star_text and "★" in star_text, f"结算未显示星数: {sorted(result_texts)}"
    stars = star_text.count("★")
    screenshot("p9_release_result.png")
    assert "FC_" not in debug_log(), "release 对局仍输出调试日志"
    print(f"[PASS] release 数字冲锋·热身：12 格按序点完 → {stars}★ / 完成！ / 再来一局 / 新成就：初次专注")

    # 6. 回首页看最近训练与统计（release 无法 run-as，以界面为准）
    tap_and_expect("返回选关", "返回选包")
    tap_and_expect("返回选包", "选择训练内容包")
    tap_and_expect("返回首页", "开始训练")
    expect_text("最近训练")
    expect_text("数字冲锋 · 热身")
    home_tree = dump_tree()
    home_texts = visible_texts(home_tree)
    home_nodes = [t for t, _ in parse_nodes(home_tree)]
    assert any(t.startswith("连续打卡") and "最近打卡" in t for t in home_texts), \
        f"首页打卡行异常: {sorted(home_texts)}"
    assert "完成第一局，点亮你的专注记录" not in home_texts, "通关后首页仍显示空档提示"
    assert str(stars) in home_texts and home_nodes.count("1") >= 2, \
        f"首页统计（{stars} 星 / 1 局 / 1 天）异常: {sorted(home_texts)}"
    assert any(t.startswith(f"{stars}★ · ") for t in home_texts), \
        f"首页最近训练星数异常: {sorted(home_texts)}"
    screenshot("p9_release_home_after.png")

    # 7. 重启保档：最近训练 / 统计 / 记录页均保留
    adb("shell", "am", "force-stop", PKG)
    clear_log()
    adb("shell", "am", "start", "-n", ACTIVITY)
    time.sleep(2.6)
    expect_text("开始训练", timeout=15.0)
    expect_text("最近训练")
    expect_text("数字冲锋 · 热身")
    home_after_tree = dump_tree()
    home_after = visible_texts(home_after_tree)
    home_after_nodes = [t for t, _ in parse_nodes(home_after_tree)]
    assert any(t.startswith("连续打卡") and "最近打卡" in t for t in home_after), \
        f"重启后打卡行丢失: {sorted(home_after)}"
    assert "完成第一局，点亮你的专注记录" not in home_after, "重启后首页回退为空档"
    assert str(stars) in home_after and home_after_nodes.count("1") >= 2, "重启后统计丢失"
    tap_and_expect("记录", "训练记录")
    expect_text("数字冲锋 · 热身", scroll=True)
    expect_prefix("最佳 ", scroll=True)
    screenshot("p9_release_records.png")

    # 8. P10：设置页「检查更新」真实链路（release 用 app_config 的 GitHub Releases 地址，忽略 debug 参数）→ 已是最新
    tap_and_expect("返回首页", "开始训练")
    tap_and_expect("设置", "体验反馈")
    tap_text("检查更新", scroll=True)
    expect_text("已是最新版本", timeout=25.0)
    expect_text(f"当前版本 v{APP_VERSION}，已是最新。")
    screenshot("p10_release_update.png")
    tap_and_expect("知道了", "检查更新")
    print(f"[PASS] release 检查更新：真实 GitHub 清单 → 已是最新版本 v{APP_VERSION}，知道了关闭浮层")

    crash = adb("logcat", "-d", "-t", "800")
    assert "FATAL EXCEPTION" not in crash, "release 流程出现 FATAL 崩溃"
    assert f"Force finishing activity {ACTIVITY}" not in crash, "release Activity 被异常终止"
    print("[PASS] release 重启保档：最近训练/累计星数/记录页保留，无 FATAL，全程无 FC_ 调试日志")
    print(f"[PASS] P9 release 实跑通过，截图已保存到 {TOOLS}/p9_release_*.png")
    return 0


# ---------------------------------------------------------------- P10 在线升级

INSTALL_BUTTON_TEXTS = ("继续安装", "安装", "更新", "确定", "Install", "Update")


def package_version() -> tuple[int, str]:
    out = adb("shell", "dumpsys", "package", PKG)
    code = re.search(r"versionCode=(\d+)", out)
    name = re.search(r"versionName=(\S+)", out)
    return (int(code.group(1)) if code else -1, name.group(1) if name else "")


def set_install_permission(allow: bool) -> None:
    """模拟用户在系统「安装未知应用」页开关：appops 的 allow / default(拒绝)。"""
    adb("shell", "appops", "set", PKG, "REQUEST_INSTALL_PACKAGES", "allow" if allow else "default")


def app_is_foreground() -> bool:
    out = adb("shell", "dumpsys", "activity", "activities")
    for line in out.splitlines():
        if ("ResumedActivity" in line or "mFocusedApp" in line) and PKG in line:
            return True
    return False


def clean_installer_task() -> None:
    """清掉系统安装器的残留任务。

    MuMu（OPPO Android 15 底包）的安装器被定制过：如果上次安装界面（InstallSuccess）还留在后台，
    新的 ACTION_VIEW 安装 intent 会被投递到那个旧任务并立即返回（START_DELIVERED_TO_TOP），
    系统不会真正开始安装，表现为「已安装应用」弹窗但版本号不变。所以每次调起安装器前和安装后都要清。
    """
    adb("shell", "am", "force-stop", "com.android.packageinstaller")
    time.sleep(0.4)


def complete_system_install(expected_version: str, timeout: float = 120.0) -> None:
    """系统安装器界面：点「安装/更新」（可能两段式），直到 dumpsys package 的 versionName 变成目标版本。"""
    deadline = time.time() + timeout
    tapped: list[str] = []
    last_note = 0.0
    while time.time() < deadline:
        _, name = package_version()
        if name == expected_version:
            return
        if time.time() - last_note > 10:
            last_note = time.time()
            print(f"    [installer] 等待系统安装完成… 当前 v{name}，已点按钮 {tapped}")
        if app_is_foreground():
            time.sleep(0.8)
            continue
        try:
            nodes = list(parse_nodes(dump_tree(retries=2)))
        except RuntimeError:
            time.sleep(0.6)
            continue
        hit = None
        for label in INSTALL_BUTTON_TEXTS:
            for text, bounds in nodes:
                if text == label:
                    hit = (label, (bounds[0] + bounds[2]) // 2, (bounds[1] + bounds[3]) // 2)
                    break
            if hit:
                break
        if hit:
            label, x, y = hit
            adb("shell", "input", "tap", str(x), str(y))
            tapped.append(label)
            time.sleep(1.0)
        else:
            time.sleep(0.6)
    code, name = package_version()
    raise RuntimeError(f"系统安装未完成（当前 {name} / code={code}，已点 {tapped}）")


class UpdateServer:
    """本机 HTTP 更新服务：/version.json（可切错误码）+ /focus-charge-test.apk。"""

    def __init__(self, apk_path: Path):
        self.apk_path = apk_path
        self.manifest: bytes | None = None
        self.error_code: int | None = None
        self.requests: list[str] = []
        outer = self

        class Handler(http.server.BaseHTTPRequestHandler):
            def do_GET(self) -> None:  # noqa: N802
                outer.requests.append(self.path)
                if self.path.startswith("/version.json"):
                    if outer.error_code is not None:
                        self.send_response(outer.error_code)
                        self.send_header("Content-Length", "0")
                        self.end_headers()
                        return
                    body = outer.manifest or b"{}"
                    self.send_response(200)
                    self.send_header("Content-Type", "application/json; charset=utf-8")
                    self.send_header("Content-Length", str(len(body)))
                    self.end_headers()
                    self.wfile.write(body)
                    return
                if self.path.startswith("/focus-charge-test.apk"):
                    data = outer.apk_path.read_bytes()
                    self.send_response(200)
                    self.send_header("Content-Type", "application/vnd.android.package-archive")
                    self.send_header("Content-Length", str(len(data)))
                    self.end_headers()
                    self.wfile.write(data)
                    return
                self.send_response(404)
                self.send_header("Content-Length", "0")
                self.end_headers()

            def log_message(self, *args) -> None:  # 静默访问日志
                pass

        self.httpd = http.server.ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        self.port = self.httpd.server_address[1]
        self.thread = threading.Thread(target=self.httpd.serve_forever, daemon=True)

    def start(self) -> None:
        self.thread.start()

    def set_manifest(
        self,
        code: int,
        name: str,
        *,
        apk: Path | None = None,
        sha256: str | None = None,
        notes: str = "测试更新说明",
    ) -> None:
        path = apk or self.apk_path
        digest = sha256 or hashlib.sha256(path.read_bytes()).hexdigest()
        doc = {
            "version_code": code,
            "version_name": name,
            "apk_url": "focus-charge-test.apk",
            "sha256": digest,
            "size_bytes": path.stat().st_size,
            "notes": notes,
        }
        self.manifest = json.dumps(doc, ensure_ascii=False).encode("utf-8")
        self.error_code = None

    def set_error(self, code: int = 500) -> None:
        self.error_code = code

    def close(self) -> None:
        self.httpd.shutdown()
        self.httpd.server_close()


def _launch_update_app(update_url: str, clear_data: bool = False) -> None:
    """冷启动 debug 包并把更新清单地址指向 update_url（仅 debug 生效）。"""
    adb("shell", "am", "force-stop", PKG)
    if clear_data:
        adb("shell", "pm", "clear", PKG)
    adb("logcat", "-c")
    adb("shell", "am", "start", "-n", ACTIVITY, "--es", "fc_update_url", update_url)
    time.sleep(2.5)


def _play_warmup_and_home() -> None:
    """从首页进数字冲锋·热身，点完 12 格通关，回到首页（用 uiautomator 数字坐标，release/debug 通用）。"""
    tap_and_expect("开始训练", "选择训练内容包")
    tap_and_expect("数字冲锋", "返回选包")
    expect_text("热身", scroll=True)
    tap_text("热身")
    time.sleep(5.0)  # 等预览倒计时结束进入 PLAYING
    cells = _release_digits(12)
    for idx in sorted(cells):
        x, y = cells[idx]
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(0.12)
    expect_text("完成！", timeout=10.0)
    expect_text("再来一局")
    tap_and_expect("返回选关", "返回选包")
    tap_and_expect("返回选包", "选择训练内容包")
    tap_and_expect("返回首页", "开始训练")


def flow_update(args) -> int:
    """P10 debug 在线升级全链路：本机 HTTP 服务 + adb reverse，旧版 1.1.0 → 当前源码版本。"""
    old_apk, new_apk = UPDATE_OLD_DEBUG_APK, UPDATE_NEW_DEBUG_APK
    for path in (old_apk, new_apk):
        if not path.is_file():
            raise FileNotFoundError(f"缺少升级测试包：{path}（先按 README「在线升级 E2E」准备）")
    if APP_VERSION == OLD_VERSION:
        raise RuntimeError(f"当前源码版本仍为 {OLD_VERSION}，不能作为升级目标（先升到 1.1.1+ 再跑）")

    server = UpdateServer(new_apk)
    server.start()
    adb("reverse", f"tcp:{server.port}", f"tcp:{server.port}")
    manifest_url = f"http://127.0.0.1:{server.port}/version.json"
    dead_url = "http://127.0.0.1:1/version.json"  # 连接被拒：静默检查快速失败且不写节流时间
    new_code, new_ver = APP_VERSION_CODE, APP_VERSION
    try:
        # 1. 装旧版并清数据；用不可达地址启动（不触发真实检查），热身一局留下存档
        clean_installer_task()
        adb("shell", "am", "force-stop", PKG)
        if package_version()[0] >= 0:
            adb("uninstall", PKG)
        install_apk(old_apk)
        assert package_version() == (OLD_VERSION_CODE, OLD_VERSION), f"旧版安装异常: {package_version()}"
        _launch_update_app(dead_url, clear_data=True)
        expect_text("开始训练", timeout=15.0)
        expect_text(f"v{OLD_VERSION} · 内容包 9 个")
        _play_warmup_and_home()
        profile_before = read_profile()
        key = "pack_number:warmup"
        assert key in profile_before.get("records", {}), "旧版热身未写档"
        print(f"[PASS] 旧版 v{OLD_VERSION}：热身 12 格通关写档，等待在线升级")

        # 2. 更新服务发布 v{new_ver}，带更新地址重启 → 启动静默检查弹出「发现新版本」
        server.set_manifest(
            new_code, new_ver,
            notes=f"{new_ver} 测试更新：\n1. 在线升级通道验证\n2. 修复若干问题",
        )
        _launch_update_app(manifest_url)
        # 浮层会盖住首页（底层文案不在无障碍树里），直接等「发现新版本」
        expect_text(f"发现新版本 v{new_ver}", timeout=15.0)
        expect_text("立即更新")
        expect_text("稍后")
        log = debug_log()
        assert "FC_UPDATE available" in log and f"version={new_ver}" in log, f"未记录发现新版本日志: {log[-400:]}"
        screenshot("p10_update_available.png")
        print(f"[PASS] 启动静默检查：发现新版本 v{new_ver}（浮层含说明/大小/立即更新/稍后）")

        # 3. 未授权「安装未知应用」：下载 → SHA-256 校验 → 去授权页 → 返回后按钮变「立即安装」
        set_install_permission(False)
        tap_text("立即更新")
        expect_text("安装包已就绪", timeout=30.0)
        log = debug_log()
        assert "FC_UPDATE ready" in log and "needsPermission=true" in log, f"未进入未授权就绪态: {log[-400:]}"
        expect_text("去开启安装权限")
        screenshot("p10_update_ready_permission.png")
        tap_text("去开启安装权限")
        time.sleep(1.6)
        assert not app_is_foreground(), "点击「去开启安装权限」后仍停留在 App（系统授权页未打开）"
        set_install_permission(True)  # 模拟用户在系统授权页打开开关
        adb("shell", "input", "keyevent", "4")
        expect_text("立即安装", timeout=10.0)
        assert "FC_UPDATE install permission granted" in debug_log(), "从授权页返回后未刷新权限状态"
        screenshot("p10_update_ready.png")
        print("[PASS] 下载并校验 SHA-256：未授权先跳系统授权页，返回后自动变为「立即安装」")

        # 4. 调起系统安装器并确认 → 升级到 v{new_ver}，存档原样保留
        clean_installer_task()
        clear_log()
        tap_text("立即安装")
        complete_system_install(new_ver, timeout=150.0)
        time.sleep(1.2)
        assert "FC_UPDATE install launched" in debug_log(), "未记录调起系统安装器日志"
        assert package_version() == (new_code, new_ver), f"升级后版本异常: {package_version()}"
        clean_installer_task()
        adb("shell", "am", "force-stop", PKG)
        adb("logcat", "-c")
        adb("shell", "am", "start", "-n", ACTIVITY, "--es", "fc_update_url", dead_url)
        time.sleep(2.8)
        expect_text(f"v{new_ver} · 内容包 9 个", timeout=15.0)
        expect_text("开始训练")
        profile_after = read_profile()
        for section in ("records", "checkin", "recent_runs", "achievements", "unlocked_packs", "unlocked_themes"):
            assert profile_after.get(section) == profile_before.get(section), f"升级后存档 {section} 不一致"
        screenshot("p10_update_upgraded.png")
        assert "FATAL EXCEPTION" not in adb("logcat", "-d", "-t", "800"), "升级流程出现 FATAL 崩溃"
        print(f"[PASS] 系统安装器确认安装 → 升级到 v{new_ver}，首页显示新版本且存档完全一致")

        # 5. 手动检查更新（更新服务给 v1.9.9）：下载 → 授权门 → 返回可安装 → 稍后关闭
        # 注意：改 REQUEST_INSTALL_PACKAGES 的 appop 会被系统杀掉进程（ActivityManager: ... changed），
        # 所以必须先 force-stop 再改权限，然后冷启动（步骤 2 已写入 6 小时节流时间，静默检查不会再弹）。
        future_code, future_name = new_code + 1, "1.9.9"
        server.set_manifest(future_code, future_name)
        adb("shell", "am", "force-stop", PKG)
        set_install_permission(False)
        time.sleep(0.6)
        adb("logcat", "-c")
        adb("shell", "am", "start", "-n", ACTIVITY, "--es", "fc_update_url", manifest_url)
        time.sleep(2.8)
        expect_text("开始训练", timeout=15.0)
        tap_and_expect("设置", "体验反馈")
        tap_text("检查更新", scroll=True)
        expect_text(f"发现新版本 v{future_name}", timeout=12.0)
        screenshot("p10_update_manual.png")
        tap_text("立即更新")
        expect_text("安装包已就绪", timeout=30.0)
        expect_text("去开启安装权限")
        tap_text("去开启安装权限")
        time.sleep(1.6)
        assert not app_is_foreground(), "系统授权页未打开"
        set_install_permission(True)
        adb("shell", "input", "keyevent", "4")
        expect_text("立即安装", timeout=10.0)
        tap_and_expect("稍后", "检查更新")
        assert "FC_UPDATE dismissed" in debug_log(), "未记录关闭浮层日志"
        print("[PASS] 手动检查更新：v1.9.9 → 下载 → 授权页往返 → 立即安装 → 稍后关闭")

        # 6. SHA-256 不一致：拒绝安装、清理残留
        server.set_manifest(future_code, future_name, sha256="0" * 64)
        tap_text("检查更新", scroll=True)
        expect_text(f"发现新版本 v{future_name}", timeout=12.0)
        tap_text("立即更新")
        expect_text("更新失败", timeout=30.0)
        expect_text("安装包校验失败（SHA-256 不一致）")
        screenshot("p10_update_sha_failed.png")
        assert "FC_UPDATE download failed" in debug_log(), "未记录下载失败日志"
        tap_and_expect("关闭", "检查更新")
        print("[PASS] SHA-256 不一致：显示「更新失败 / 安装包校验失败（SHA-256 不一致）」，关闭回到设置页")

        # 7. 更新服务 HTTP 500 → 检查失败；恢复后「重新检查」成功
        server.set_error(500)
        tap_text("检查更新", scroll=True)
        expect_text("检查更新失败", timeout=12.0)
        expect_text("服务器返回 HTTP 500")
        screenshot("p10_update_http500.png")
        server.set_manifest(future_code, future_name)
        tap_text("重新检查")
        expect_text(f"发现新版本 v{future_name}", timeout=12.0)
        tap_and_expect("稍后", "检查更新")
        print("[PASS] HTTP 500 →「检查更新失败 / 服务器返回 HTTP 500」→ 服务恢复后「重新检查」发现新版本")

        # 8. 已是最新版本
        server.set_manifest(new_code, new_ver)
        tap_text("检查更新", scroll=True)
        expect_text("已是最新版本", timeout=12.0)
        expect_text(f"当前版本 v{new_ver}，已是最新。")
        screenshot("p10_update_uptodate.png")
        tap_and_expect("知道了", "检查更新")
        print(f"[PASS] 检查更新：服务端为 v{new_ver} 时显示「已是最新版本 / 当前版本 v{new_ver}」")

        # 9. 稍后 + 6 小时节流：清数据后首次静默弹出 → 稍后 → 再冷启动不再弹；手动检查不受节流/跳过影响
        server.set_manifest(future_code, future_name)
        _launch_update_app(manifest_url, clear_data=True)
        expect_text(f"发现新版本 v{future_name}", timeout=15.0)
        tap_and_expect("稍后", "开始训练")
        _launch_update_app(manifest_url)
        expect_text("开始训练", timeout=15.0)
        time.sleep(2.5)
        texts = visible_texts(dump_tree())
        assert not any("发现新版本" in t for t in texts), f"节流/跳过失效：再次冷启动仍弹更新浮层: {sorted(texts)}"
        assert "FC_UPDATE available" not in debug_log(), "节流/跳过失效：再次冷启动又记录了 available"
        tap_and_expect("设置", "体验反馈")
        tap_text("检查更新", scroll=True)
        expect_text(f"发现新版本 v{future_name}", timeout=12.0)
        tap_and_expect("稍后", "检查更新")
        assert "FATAL EXCEPTION" not in adb("logcat", "-d", "-t", "800"), "在线升级流程出现 FATAL 崩溃"
        print("[PASS] 稍后 + 6 小时节流：再次冷启动不重复弹窗，手动检查仍可发现新版本")
        print(f"[PASS] P10 在线升级 debug 全链路通过，截图见 {TOOLS}/p10_update_*.png")
        return 0
    finally:
        adb("reverse", "--remove", f"tcp:{server.port}")
        server.close()


def flow_upgrade(args) -> int:
    """P10 release 跨版本在线升级：dist 旧版 release → GitHub 最新 Release（真实网络 + 系统安装器）。"""
    old_apk = UPDATE_OLD_RELEASE_APK
    if not old_apk.is_file():
        raise FileNotFoundError(f"缺少旧版 release APK：{old_apk}")
    new_ver = APP_VERSION
    if new_ver == OLD_VERSION:
        raise RuntimeError(f"当前源码版本仍为 {OLD_VERSION}，不能作为升级目标")
    # 1. 卸载现装包 → 装旧版 release → 清数据 → 冷启动
    clean_installer_task()
    adb("shell", "am", "force-stop", PKG)
    adb("uninstall", PKG)
    install_apk(old_apk)
    assert "DEBUGGABLE" not in adb("shell", "dumpsys", "package", PKG), "安装的不是 release 包"
    assert package_version()[1] == OLD_VERSION, f"旧版安装异常: {package_version()}"
    adb("shell", "pm", "clear", PKG)
    set_install_permission(True)
    adb("logcat", "-c")
    adb("shell", "am", "start", "-n", ACTIVITY)
    # 旧版 1.1.0 已带启动静默检查：首启清数据后 last_check_ms=0，会直接从 GitHub 发现新版本
    expect_text(f"发现新版本 v{new_ver}", timeout=30.0)
    tap_and_expect("稍后", "开始训练")
    expect_text(f"v{OLD_VERSION} · 内容包 9 个")
    # 2. 热身一局留下存档
    _play_warmup_and_home()
    expect_text("最近训练")
    expect_text("数字冲锋 · 热身")
    # 3. 设置 → 检查更新（真实 GitHub Releases）→ 下载 → 系统安装器 → 升级
    tap_and_expect("设置", "体验反馈")
    tap_text("检查更新", scroll=True)
    expect_text(f"发现新版本 v{new_ver}", timeout=25.0)
    screenshot("p10_upgrade_available.png")
    tap_text("立即更新")
    # GitHub 资产 CDN 在模拟器网络下可能只有几 KB/s，1.3MB 的包给足 5 分钟
    expect_text("安装包已就绪", timeout=300.0)
    screenshot("p10_upgrade_ready.png")
    clean_installer_task()
    tap_text("立即安装")
    complete_system_install(new_ver, timeout=180.0)
    time.sleep(1.5)
    clean_installer_task()
    # 4. 新版本启动：版本号更新、最近训练仍在、再检查为已是最新
    adb("shell", "am", "force-stop", PKG)
    adb("logcat", "-c")
    adb("shell", "am", "start", "-n", ACTIVITY)
    time.sleep(2.8)
    expect_text("开始训练", timeout=15.0)
    expect_text(f"v{new_ver} · 内容包 9 个")
    expect_text("最近训练")
    expect_text("数字冲锋 · 热身")
    screenshot("p10_upgrade_done.png")
    tap_and_expect("设置", "体验反馈")
    tap_text("检查更新", scroll=True)
    expect_text("已是最新版本", timeout=20.0)
    expect_text(f"当前版本 v{new_ver}，已是最新。")
    tap_and_expect("知道了", "检查更新")
    crash = adb("logcat", "-d", "-t", "800")
    assert "FATAL EXCEPTION" not in crash, "release 升级流程出现 FATAL 崩溃"
    assert "FC_" not in debug_log(), "release 升级流程出现调试日志"
    print(f"[PASS] release 在线升级：v{OLD_VERSION} 经 GitHub Release 下载安装升级到 v{new_ver}，最近训练保留，再查为已是最新，无 FATAL/无 FC_ 日志")
    return 0


def flow_rest(args) -> int:
    """P12：休息提醒造型轮换——同一进程连续开局 4 次，依次弹出 圆形 / 花瓣 / 六边形 / 卵石。"""
    install_apk(APK)
    adb("shell", "pm", "clear", PKG)
    adb("shell", "am", "force-stop", PKG)
    clear_log()
    adb("shell", "am", "start", "-n", ACTIVITY, "--ei", "fc_rest_sec", "4")
    time.sleep(2.2)
    expect_text("开始训练")
    tap_and_expect("开始训练", "选择训练内容包")
    rounds = [
        ("CIRCLE", "p12_rest_circle.png"),
        ("BLOSSOM", "p12_rest_blossom.png"),
        ("HEX", "p12_rest_hex.png"),
        ("PEBBLE", "p12_rest_pebble.png"),
    ]
    for index, (style, shot) in enumerate(rounds):
        tap_and_expect("数字冲锋", "返回选包")
        clear_log()
        tap_text("热身")
        wait_log_contains(f"style={style}", timeout=20.0)
        expect_text("休息一下", timeout=40.0)
        expect_text("已经练了 5 分钟，休息一下眼睛吧", timeout=20.0)
        log = debug_log()
        assert f"FC_REST" in log and f"style={style}" in log, f"第 {index + 1} 次造型不是 {style}: {log[-200:]}"
        time.sleep(0.3)
        screenshot(shot)
        # 浮层始终居中：不滚动（scroll=True 会在 60Hz 对局里连续滑动并拖慢定位）
        tap_text("知道了", scroll=False, timeout=15.0)
        time.sleep(0.4)
        assert locate("休息一下", timeout=1.5, scroll=False) is None, "点「知道了」后提醒浮层未关闭"
        assert debug_log().count("FC_REST") == 1, "同一局休息提醒重复触发"
        tap_and_expect("退出", "返回选包")
        print(f"[PASS] 休息提醒第 {index + 1} 次造型 {style}（{shot}）")
    adb("shell", "am", "force-stop", PKG)
    crash_log = adb("logcat", "-d", "-t", "400")
    assert "FATAL EXCEPTION" not in crash_log, "休息提醒轮换期间出现 FATAL 崩溃"
    print("[PASS] 休息提醒四种造型按次轮换：圆形 → 花瓣 → 六边形 → 卵石，知道了关闭且每局只弹一次")
    return 0


def flow_single(args) -> int:
    base = launch_fresh()
    pack_name = args.pack_name or PACK_NAMES.get(args.pack, args.pack)
    key = f"{args.pack}:{args.level}"
    before_count = base.get("records", {}).get(key, {}).get("play_count", 0)
    before_runs = len(base.get("recent_runs", {}).get(key, []))
    expect_text("开始训练")
    screenshot("e2e_select.png")

    def enter_level() -> None:
        tap_and_expect("开始训练", "选择训练内容包")
        tap_and_expect(pack_name, "返回选包")
        clear_log()
        tap_text(args.level_label, scroll=True)

    disturb_original = base["settings"]["disturb_enabled"]
    if args.verify_disturb_off:
        tap_and_expect("设置", "体验反馈")
        toggle_setting("干扰", "disturb_enabled", False)
        adb("logcat", "-c")
        tap_and_expect("返回首页", "开始训练")
        enter_level()
        if args.pack != "pack_number":
            start_manual_round()
        wait_board(args.level)
        time.sleep(2.0)
        assert "FC_DISTURB" not in debug_log(), "关闭干扰后仍有粒子产出"
        tap_and_expect("退出", "返回选包")
        go_home()
        tap_and_expect("设置", "体验反馈")
        toggle_setting("干扰", "disturb_enabled", disturb_original)
        tap_and_expect("返回首页", "开始训练")

    enter_level()
    if args.pack != "pack_number":
        start_manual_round()
    cells = wait_board(args.level)
    expected = len(cells)
    if args.board_shot_wait > 0:
        time.sleep(args.board_shot_wait)
        screenshot("e2e_board.png")
    for idx in sorted(cells):
        x, y = cells[idx]
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(0.1)
    time.sleep(0.8)

    log = debug_log()
    crash_log = adb("logcat", "-d", "-t", "500")
    assert "type=FINISH" in log, "未收到 FINISH 事件"
    assert "FATAL EXCEPTION" not in crash_log, "对局期间出现 FATAL 崩溃"
    assert f"Force finishing activity {ACTIVITY}" not in crash_log, "Activity 被异常终止"
    if args.expect_disturb:
        assert "FC_DISTURB" in debug_log(), "干扰档未产生粒子"

    screenshot("e2e_result.png")
    profile = read_profile()
    assert key in profile["records"], f"结算未写入记录 {key}"
    rec = profile["records"][key]
    assert rec["best_stars"] >= 1 and rec["best_errors"] == 0, f"结算数据异常: {rec}"
    assert rec["play_count"] == before_count + 1, f"play_count 未递增: {rec}"
    assert profile["checkin"]["days"] >= 1, "打卡未推进"
    assert len(profile["recent_runs"][key]) == min(before_runs + 1, 10), "recent_runs 未追加"

    if args.verify_replay:
        clear_log()
        tap_text("再来一局")
        if args.pack != "pack_number":
            start_manual_round()
        replay_cells = wait_board(args.level)
        assert len(replay_cells) == expected, f"再来一局棋盘格数不一致: {len(replay_cells)} != {expected}"
        assert read_profile()["records"][key]["play_count"] == profile["records"][key]["play_count"], \
            "再来一局尚未完成却误写存档"
        tap_and_expect("退出", "返回选包")

    adb("shell", "am", "force-stop", PKG)
    adb("shell", "am", "start", "-n", ACTIVITY)
    time.sleep(1.5)
    expect_text("开始训练")
    assert read_profile() == profile, "重启后存档不一致"
    print(f"[PASS] {key} 棋盘 {expected} 格按序点完，结算 3★ / 0 失误，存档重启保留")
    print(f"[PASS] 截图：{SCREEN_RESULT}")
    return 0


def main() -> int:
    parser = argparse.ArgumentParser(description="MuMu 端到端验证（全流程 / 单局 / release 实跑 / P10 在线升级）")
    parser.add_argument(
        "--flow",
        choices=["full", "single", "release", "update", "upgrade", "rest"],
        default="full",
        help="full=完整闭环（默认），single=单局回归，release=release 包实跑，update=debug 在线升级全链路，upgrade=release 跨版本在线升级，rest=P12 休息提醒四种造型轮换",
    )
    parser.add_argument("--pack", default="pack_number", help="single: 内容包 id，默认 pack_number")
    parser.add_argument("--pack-name", default="", help="single: 选包页展示的包名，默认按 id 推导")
    parser.add_argument("--level", default="warmup", help="single: 难度 id 或文字题 sequence id，默认 warmup")
    parser.add_argument("--level-label", default="热身", help="single: 包详情页展示的关卡名，默认 热身")
    parser.add_argument("--expect-disturb", action="store_true", help="single: 断言本档产生了 P4 干扰产物")
    parser.add_argument("--board-shot-wait", type=float, default=0.0, help="single: 进入棋盘后等待秒数再截图")
    parser.add_argument("--verify-disturb-off", action="store_true", help="single: 先在设置页关闭干扰并断言零粒子，再恢复")
    parser.add_argument("--verify-replay", action="store_true", help="single: 结算后点再来一局，校验不误写存档")
    parser.add_argument("--keep-emulator", action="store_true", help="结束后不关闭模拟器")
    args = parser.parse_args()

    if args.flow == "release":
        if not RELEASE_APK.is_file():
            raise FileNotFoundError(f"缺少 release APK：{RELEASE_APK}（先跑 gradle assembleRelease）")
    elif args.flow in ("full", "single", "rest") and not APK.is_file():
        raise FileNotFoundError(f"缺少 APK：{APK}（先跑 gradle assembleDebug）")

    started_by_me = ensure_emulator()[1]
    prev_rotation = adb("shell", "settings", "get", "system", "accelerometer_rotation").strip() or "1"
    prev_user_rotation = adb("shell", "settings", "get", "system", "user_rotation").strip() or "0"
    store_disabled = "com.mumu.store" in adb("shell", "pm", "list", "packages", "-d")
    # 排除 MuMu 商店推广弹窗与自动旋转对确定性坐标的干扰
    adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
    adb("shell", "settings", "put", "system", "user_rotation", "0")
    adb("shell", "pm", "disable-user", "--user", "0", "com.mumu.store")
    adb("shell", "am", "force-stop", "com.mumu.store")
    adb("shell", "am", "force-stop", "com.android.chromium")
    adb("shell", "am", "force-stop", PKG)

    try:
        if args.flow == "full":
            return flow_full(args)
        if args.flow == "release":
            return flow_release(args)
        if args.flow == "update":
            return flow_update(args)
        if args.flow == "upgrade":
            return flow_upgrade(args)
        if args.flow == "rest":
            return flow_rest(args)
        return flow_single(args)
    finally:
        adb("shell", "settings", "put", "system", "accelerometer_rotation", prev_rotation)
        adb("shell", "settings", "put", "system", "user_rotation", prev_user_rotation)
        if not store_disabled:
            adb("shell", "pm", "enable", "--user", "0", "com.mumu.store")
        if started_by_me and not args.keep_emulator:
            run([str(CLI), "control", "-v", "0", "shutdown"])


if __name__ == "__main__":
    sys.exit(main())
