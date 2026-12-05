#!/usr/bin/env python3
"""Anki 模板渲染冒烟测试。

用法：
    python3 tools/anki_template_preview.py [--out app/build/template-preview]

依赖：playwright（python 包）+ chromium。
会校验模板分段/CSS 括号，并用示例数据渲染正反面、亮暗主题和各 Tab 截图。
任一校验失败时以非 0 退出。
"""

import argparse
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "app/template-src/Anki划词助手-默认模板"
ASSETS = ROOT / "app/src/main/assets"

SAMPLE_TAGS = "四级 · 高频 考研核心词"
SAMPLE_SENTENCE = "The <b>abandon</b> of the project surprised everyone, but nobody dared to ask why."
SAMPLE_DEF = "### abandon\n\n**v.** 放弃；抛弃；离弃\n\n- *to abandon a plan* 放弃计划\n- *abandon oneself to* 沉溺于\n\n> 例：He abandoned his car in the snow."


def read_source():
    files = {name: (SRC / name).read_text(encoding="utf-8").strip()
             for name in ("cards.txt", "fields.txt", "front.html", "back.html", "card.css", "shared.js")}
    return files


def build_template(files):
    return "\n@@@\n".join([
        files["cards.txt"], files["fields.txt"], files["front.html"], files["back.html"],
        files["card.css"] + "\n</style>\n" + files["shared.js"],
    ])


def check_structure(template):
    errors = []
    parts = template.split("@@@")
    if len(parts) != 5:
        errors.append(f"模板应为 5 段，实际 {len(parts)} 段")
        return errors, parts
    fields = parts[1].split("|")
    if len(parts[0].split("|")) != 1:
        errors.append("卡片名解析异常（应为 1 个）")
    if len(fields) != 9:
        errors.append(f"字段数应为 9，实际 {len(fields)}")
    if len(parts[2]) == 0 or len(parts[3]) == 0:
        errors.append("正面或背面模板为空")
    css = parts[4].split("</style>", 1)[0]
    clean = re.sub(r"/\*.*?\*/", "", css, flags=re.S)
    if clean.count("{") != clean.count("}"):
        errors.append(f"CSS 括号不平衡：{{={clean.count('{')} }}={clean.count('}')}")
    if "@@@" in css or "@@@" in parts[2] or "@@@" in parts[3]:
        errors.append("模板内容中不允许出现 @@@")
    if '<style>' in parts[2] or '<style>' in parts[3]:
        errors.append("正/背面模板内不应再包含 <style>，样式应统一放在 card.css")
    return errors, parts


def substitute(part):
    t = re.sub(r"\{\{#Tags\}\}(.*?)\{\{/Tags\}\}", r"\1", part, flags=re.S)
    t = t.replace("{{Tags}}", SAMPLE_TAGS)
    t = re.sub(r"\{\{#摘取例句加粗\}\}(.*?)\{\{/摘取例句加粗\}\}", r"\1", t, flags=re.S)
    t = t.replace("{{摘取例句加粗}}", SAMPLE_SENTENCE)
    t = re.sub(r"\{\{#例句\}\}(.*?)\{\{/例句\}\}", r"\1", t, flags=re.S)
    t = t.replace("{{例句}}", SAMPLE_SENTENCE)
    t = re.sub(r"\{\{#释义\}\}(.*?)\{\{/释义\}\}", r"\1", t, flags=re.S)
    t = t.replace("{{释义}}", SAMPLE_DEF)
    t = re.sub(r"\{\{#关键字\}\}(.*?)\{\{/关键字\}\}", r"\1", t, flags=re.S)
    t = t.replace("{{关键字}}", "abandon")
    t = re.sub(r"\{\{\^关键字\}\}(.*?)\{\{/关键字\}\}", "", t, flags=re.S)
    t = re.sub(r"\{\{#Remarks\}\}(.*?)\{\{/Remarks\}\}", "", t, flags=re.S)
    t = re.sub(r"\{\{#自动发音\}\}(.*?)\{\{/自动发音\}\}", r"\1", t, flags=re.S)
    t = re.sub(r"\{\{#url\}\}(.*?)\{\{/url\}\}", r"\1", t, flags=re.S)
    t = t.replace("{{url}}", "#").replace("{{type:关键字}}", '<input type="text" value="abandon">')
    t = t.replace("{{Note ID}}", "20261019")
    return re.sub(r"\{\{[^}]+\}\}", "", t)


def render(files, out_dir):
    try:
        from playwright.sync_api import sync_playwright
    except ImportError:
        print("跳过截图：未安装 playwright（pip install playwright && playwright install chromium）")
        return []

    parts = build_template(files).split("@@@")
    css = parts[4].split("</style>", 1)[0] + "</style>"
    tail = parts[4].split("</style>", 1)[1]
    tail = tail.replace('src="_marked.min.js"', f'src="file://{(ASSETS / "marked.min.js").as_posix()}"')

    out_dir.mkdir(parents=True, exist_ok=True)
    shots = []
    with sync_playwright() as p:
        browser = p.chromium.launch(args=["--allow-file-access-from-files"])
        page = browser.new_page(viewport={"width": 420, "height": 800}, device_scale_factor=2)
        for name, html in (("front", substitute(parts[2])), ("back", substitute(parts[3]))):
            for dark in (False, True):
                doc = (
                    '<!doctype html><html><head><meta charset="utf-8">'
                    '<meta name="viewport" content="width=device-width,initial-scale=1">'
                    f'<style>{css}</head><body class="card{" nightMode" if dark else ""}">'
                    f'{html}{tail}</body></html>'
                )
                path = out_dir / f"{name}-{'dark' if dark else 'light'}.html"
                path.write_text(doc, encoding="utf-8")
                page.goto(path.as_uri())
                page.evaluate("localStorage.clear()")
                page.reload()
                page.wait_for_timeout(600)
                shot = out_dir / f"{name}-{'dark' if dark else 'light'}.png"
                page.screenshot(path=shot, full_page=True)
                shots.append(shot)
                if name == "front":
                    overflow = page.evaluate("document.documentElement.scrollWidth > document.documentElement.clientWidth + 1")
                    if overflow:
                        raise AssertionError(f"{path.name}: 页面出现横向溢出")
                    for mode in ("def", "spell"):
                        page.click(f'.front-tab[data-mode="{mode}"]')
                        page.wait_for_timeout(350)
                        shot = out_dir / f"front-{mode}{'-dark' if dark else '-light'}.png"
                        page.screenshot(path=shot, full_page=True)
                        shots.append(shot)
        browser.close()
    return shots


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", default=str(ROOT / "app/build/template-preview"))
    args = parser.parse_args()

    files = read_source()
    errors, _ = check_structure(build_template(files))
    if errors:
        print("模板校验失败：")
        for e in errors:
            print("  -", e)
        return 1
    print("模板结构校验通过")

    shots = render(files, Path(args.out))
    for shot in shots:
        print("截图:", shot)
    print("完成")
    return 0


if __name__ == "__main__":
    sys.exit(main())
