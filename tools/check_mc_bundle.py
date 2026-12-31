#!/usr/bin/env python3
"""校验内置离线 Minecraft 网页客户端的必备资产与 SHA256 完整性。

index.html 内置了四大运行时文件的 SHA256，浏览器启动前会强制校验；
本脚本在构建门禁阶段提前执行同样的校验，避免把损坏或不完整的包打进 APK。
"""
import hashlib
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MC = os.path.join(ROOT, "assets", "mc")

REQUIRED = [
    "index.html", "game.epw",
    "js-runtime/classes.js", "js-runtime/assets.epk", "js-runtime/lang/en_us.json",
    "touch/controls.js", "touch/controls.css",
    "fabric/fflate.min.js", "fabric/scanner.js", "fabric/fabric2sr.js", "fabric/engine.js",
    "mods/manifest.json", "mods/example_notice/index.js", "mods/example_notice/mod.json",
]
CORE = {
    "epw": "game.epw",
    "classes": "js-runtime/classes.js",
    "epk": "js-runtime/assets.epk",
    "lang": "js-runtime/lang/en_us.json",
}


def sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(65536), b""):
            h.update(chunk)
    return h.hexdigest()


def main():
    missing = [p for p in REQUIRED if not os.path.isfile(os.path.join(MC, p))]
    if missing:
        print("MC 离线包缺少必要文件: " + ", ".join(missing), file=sys.stderr)
        return 1
    html = open(os.path.join(MC, "index.html"), encoding="utf-8").read()
    expected = dict(re.findall(r"(\w+):\s*'([0-9a-f]{64})'", html))
    for key, rel in CORE.items():
        want = expected.get(key)
        got = sha256_file(os.path.join(MC, rel))
        if want != got:
            print("MC 核心文件校验失败: %s expect=%s actual=%s" % (rel, want, got), file=sys.stderr)
            return 1
    # 允许启动页说明里出现 wss/https 文本，但不允许硬编码外部资源加载
    for m in re.findall(r'(?:src|href)\s*=\s*["\'](https?://[^"\']+)', html):
        print("MC 启动页不允许外链资源: " + m, file=sys.stderr)
        return 1
    print("MC 离线包校验通过：%d 个必备文件，4 个核心运行时 SHA256 一致" % len(REQUIRED))
    return 0


if __name__ == "__main__":
    sys.exit(main())
