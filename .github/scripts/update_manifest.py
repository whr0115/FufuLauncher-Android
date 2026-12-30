#!/usr/bin/env python3
"""刷新仓库根目录的 app-update.json（GitHub Pages 部署后即 https://fufu.111240.xyz/app-update.json）。

- launcher 段：取自 app/build.gradle.kts 的 versionCode / versionName，notes 取最新 Release 正文；
- genshin 段：取自 HoYoPlay 公开接口 hk4e_cn 分支的 tag（当前线上版本号）。
任何一步失败都保留原值，不写坏文件。
"""
import json
import os
import re
import urllib.request
from datetime import datetime, timedelta, timezone

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
MANIFEST = os.path.join(ROOT, "app-update.json")
GRADLE = os.path.join(ROOT, "app", "build.gradle.kts")

REPO = "whr0115/FufuLauncher-Android"
HOME = "https://fufu.111240.xyz/#download"
HYP = (
    "https://hyp-api.mihoyo.com/hyp/hyp-connect/api/getGameBranches"
    "?launcher_id=jGHBHlcOq1&game_id=1Z8W5NHUQb&language=zh-cn"
)


def get_json(url, headers=None):
    req = urllib.request.Request(url, headers=headers or {})
    with urllib.request.urlopen(req, timeout=20) as r:
        return json.loads(r.read().decode("utf-8"))


def gradle_version():
    s = open(GRADLE, encoding="utf-8").read()
    code = int(re.search(r"versionCode\s*=\s*(\d+)", s).group(1))
    name = re.search(r'versionName\s*=\s*"([^"]+)"', s).group(1)
    return code, name


def latest_release_notes():
    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    h = {"Accept": "application/vnd.github+json", "User-Agent": "fufu-manifest-bot"}
    if token:
        h["Authorization"] = "Bearer " + token
    d = get_json("https://api.github.com/repos/%s/releases/latest" % REPO, h)
    notes = []
    for line in (d.get("body") or "").splitlines():
        line = line.strip().lstrip("-* ").strip()
        if line and not line.startswith("#"):
            notes.append(line)
    return notes[:6]


def genshin_version():
    d = get_json(HYP, {"User-Agent": "HYP/1.11.0"})
    for b in d["data"]["game_branches"]:
        if b.get("game", {}).get("biz") == "hk4e_cn":
            return (b.get("main") or {}).get("tag") or None
    return None


def latest_release_apk():
    """取最新 Release 的 APK 直链与大小（MB），供客户端镜像下载使用。"""
    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    h = {"Accept": "application/vnd.github+json", "User-Agent": "fufu-manifest-bot"}
    if token:
        h["Authorization"] = "Bearer " + token
    d = get_json("https://api.github.com/repos/%s/releases/latest" % REPO, h)
    for a in d.get("assets") or []:
        name = a.get("name") or ""
        if name.endswith(".apk"):
            return a.get("browser_download_url"), round((a.get("size") or 0) / 1024 / 1024, 1)
    return None, None


def main():
    prev = {}
    if os.path.exists(MANIFEST):
        with open(MANIFEST, encoding="utf-8") as f:
            prev = json.load(f)
    cur = json.loads(json.dumps(prev))

    launcher = cur.setdefault("launcher", {})
    launcher["url"] = launcher.get("url") or HOME
    try:
        code, name = gradle_version()
        launcher["versionCode"] = code
        launcher["versionName"] = name
    except Exception as e:  # noqa: BLE001
        print("启动器版本号读取失败，保留原值:", e)
    try:
        notes = latest_release_notes()
        if notes:
            launcher["notes"] = notes
    except Exception as e:  # noqa: BLE001
        print("Release 说明读取失败，保留原值:", e)
    try:
        apk_url, apk_size = latest_release_apk()
        if apk_url:
            launcher["apkUrl"] = apk_url
        if apk_size:
            launcher["apkSizeMb"] = apk_size
    except Exception as e:  # noqa: BLE001
        print("Release APK 直链读取失败，保留原值:", e)

    genshin = cur.setdefault("genshin", {"version": "", "url": HOME})
    genshin["url"] = genshin.get("url") or HOME
    try:
        v = genshin_version()
        if v:
            genshin["version"] = v
    except Exception as e:  # noqa: BLE001
        print("genshin 段更新失败，保留原值:", e)

    strip = lambda d: {k: v for k, v in d.items() if k != "updatedAt"}
    if prev and strip(prev) == strip(cur):
        print("app-update.json 无变化")
        return
    cur["updatedAt"] = datetime.now(timezone(timedelta(hours=8))).isoformat(timespec="seconds")
    with open(MANIFEST, "w", encoding="utf-8") as f:
        json.dump(cur, f, ensure_ascii=False, indent=2)
        f.write("\n")
    print("app-update.json 已更新")


if __name__ == "__main__":
    main()
