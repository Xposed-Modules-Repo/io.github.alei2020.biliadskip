# -*- coding: utf-8 -*-
"""Generate Ku'an assets for v2.5.26: banner, info, usage, settings screenshot."""
from PIL import Image, ImageDraw, ImageFont
import os
import re
import shutil

OUT = r"F:\DeepSeek\gongzuoqu\酷安素材-v2.5.26"
OLD = r"F:\DeepSeek\gongzuoqu\bili_unlock_repo\酷安素材-v2.5.18"
ICON = r"F:\DeepSeek\gongzuoqu\bili_unlock_repo\icon-512.png"
FONT_DIR = r"C:\Windows\Fonts"

BG = (242, 242, 247)
CARD = (255, 255, 255)
TEXT = (28, 28, 30)
SUB = (120, 120, 128)
ACCENT = (251, 114, 153)
GREEN = (52, 199, 89)
BLUE = (70, 120, 210)
ORANGE = (230, 120, 30)

def font(name, size):
    return ImageFont.truetype(os.path.join(FONT_DIR, name), size)

def round_rect(draw, box, radius, fill):
    draw.rounded_rectangle(box, radius=radius, fill=fill)

def wrap_lines(draw, text, font_obj, maxw):
    tokens = re.findall(r"[A-Za-z0-9_./:+\-]+|\s+|.", text)
    lines, line = [], ""
    for tok in tokens:
        while tok:
            if draw.textlength(line + tok, font=font_obj) <= maxw:
                line += tok
                tok = ""
            else:
                if line:
                    lines.append(line.rstrip())
                    line = ""
                    if tok.isspace():
                        tok = ""
                    continue
                cut = 1
                while cut < len(tok) and draw.textlength(tok[:cut + 1], font=font_obj) <= maxw:
                    cut += 1
                lines.append(tok[:cut])
                tok = tok[cut:]
    if line:
        lines.append(line.rstrip())
    return lines

def gradient(size, c1, c2):
    img = Image.new("RGB", size, c1)
    px = img.load()
    w, h = size
    for y in range(h):
        t = y / max(1, h - 1)
        c = tuple(int(c1[i] * (1 - t) + c2[i] * t) for i in range(3))
        for x in range(w):
            px[x, y] = c
    return img

def make_banner():
    img = gradient((1080, 540), (28, 15, 62), (78, 24, 98))
    d = ImageDraw.Draw(img, "RGBA")
    d.ellipse([820, -180, 1200, 200], fill=(255, 255, 255, 24))
    d.ellipse([900, 360, 1260, 720], fill=(255, 255, 255, 18))
    icon = Image.open(ICON).convert("RGBA").resize((190, 190), Image.LANCZOS)
    img.paste(icon, (64, 170), icon)
    d.text((300, 80), "跳广告拿奖励", font=font("msyhbd.ttc", 88), fill="white")
    d.text((306, 212), "B站 + 微信 + 抖音小游戏", font=font("msyh.ttc", 37), fill="white")
    d.text((306, 266), "跳过广告，照样拿奖励", font=font("msyhbd.ttc", 36), fill=(255, 210, 232))
    d.text((306, 328), "支持抖音小游戏 · 修复浏览激励广告", font=font("msyh.ttc", 28), fill=(230, 218, 245))
    d.text((306, 390), "B站 · 微信 · 抖音 · 多平台广告跳过", font=font("msyh.ttc", 24), fill=(210, 198, 230))
    d.text((306, 440), "LSPosed 模块 · v2.5.26 · 微信 8.0.81 · 抖音 41.8.0", font=font("msyh.ttc", 22), fill=(210, 198, 230))
    img.save(os.path.join(OUT, "banner-1080x540.png"))

def make_info():
    W, H = 1080, 1350
    img = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(img)
    d.text((64, 70), "跳广告拿奖励", font=font("msyhbd.ttc", 82), fill=TEXT)
    d.text((68, 182), "v2.5.26 · B站 + 微信 + 抖音小游戏", font=font("msyh.ttc", 30), fill=SUB)
    cards = [
        ("这次更新了什么", [
            "新增抖音小游戏激励视频",
            "修复微信浏览型广告倒计时",
            "设置页权限强检",
        ], ACCENT),
        ("支持的广告", [
            "B站：开屏 / 激励 / 小游戏 / 短剧",
            "微信：开屏 / 激励 / 直玩 / 直播",
            "抖音：小游戏奖励视频（41.8.0 实测）",
        ], GREEN),
        ("适配环境", [
            "微信 8.0.81 / versionCode 3240",
            "抖音 41.8.0 / versionCode 410800",
            "模块 v2.5.26 / versionCode 77",
        ], BLUE),
    ]
    y = 270
    for title, lines, color in cards:
        h = 140 + 50 * len(lines)
        round_rect(d, [60, y, W - 60, y + h], 30, CARD)
        d.text((100, y + 28), title, font=font("msyhbd.ttc", 40), fill=color)
        yy = y + 92
        for line in lines:
            d.text((104, yy), line, font=font("msyh.ttc", 31), fill=TEXT)
            yy += 50
        y += h + 26
    d.text((68, H - 100), "仅个人学习交流 · 作者：玩了个机儿", font=font("msyh.ttc", 24), fill=SUB)
    img.save(os.path.join(OUT, "info-1080x1350.png"))

def make_usage():
    W, H = 1080, 2146
    img = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(img)
    d.text((64, 62), "跳广告拿奖励", font=font("msyhbd.ttc", 76), fill=TEXT)
    d.text((68, 166), "v2.5.26 正式版 · 使用说明", font=font("msyh.ttc", 30), fill=SUB)
    d.text((68, 210), "B站 + 微信 + 抖音小游戏 · 跳过广告照样拿奖励", font=font("msyh.ttc", 28), fill=ACCENT)
    sections = [
        ("一、适用范围", [
            "B站：9.21.0（开屏 / 激励 / 小游戏 / 短剧）",
            "微信：8.0.81 / versionCode 3240",
            "抖音：41.8.0 / versionCode 410800",
            "抖音小游戏已实测通过",
        ], ACCENT),
        ("二、安装与启用", [
            "安装模块 v2.5.26（versionCode 77）",
            "LSPosed 作用域勾选 B站、微信、抖音",
            "强停对应应用，或软重启一次",
            "打开广告页面后测试是否直接回调完成",
        ], ORANGE),
        ("三、支持能力", [
            "B站：开屏 / 激励视频 / 小游戏 / 短剧",
            "微信：开屏 / 激励视频 / 直玩 / 直播",
            "微信：浏览型激励广告倒计时修复",
            "抖音：小游戏 / 小程序激励视频",
            "激进模式仅作用于 B站",
        ], GREEN),
        ("四、权限检查", [
            "设置页会检查所有文件访问权限",
            "未授权时可选择去授权或退出",
            "Android 10 及以下检查存储权限",
        ], BLUE),
        ("五、更新与反馈", [
            "设置页 → 检查更新",
            "支持应用内检查更新",
            "问题反馈见酷安评论区",
            "服务端校验奖励以游戏实际到账为准",
        ], ACCENT),
    ]
    y = 270
    for title, lines, color in sections:
        h = 92 + 44 * len(lines) + 18
        round_rect(d, [60, y, W - 60, y + h], 30, CARD)
        d.text((98, y + 20), title, font=font("msyhbd.ttc", 38), fill=color)
        yy = y + 78
        for line in lines:
            if len(line) > 29:
                sub = wrap_lines(d, line, font("msyh.ttc", 27), 840)
                for s in sub:
                    d.text((102, yy), s, font=font("msyh.ttc", 27), fill=TEXT)
                    yy += 38
            else:
                d.text((102, yy), line, font=font("msyh.ttc", 28), fill=TEXT)
                yy += 38
        y = y + h + 22
    d.text((68, H - 178), "部分小游戏会使用自身的广告完成时长或服务端校验；", font=font("msyh.ttc", 23), fill=SUB)
    d.text((68, H - 142), "这类限制不属于通用模块的广告跳过逻辑，具体以游戏实际行为为准。", font=font("msyh.ttc", 23), fill=SUB)
    d.text((68, H - 70), "仅个人学习交流 · 可能触发平台风控，账号风险自担 · 作者：玩了个机儿", font=font("msyh.ttc", 22), fill=SUB)
    img.save(os.path.join(OUT, "使用说明-1080x2146.png"))

def make_settings_shot():
    W, H = 1080, 2400
    img = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(img)
    # title
    title = "跳广告拿奖励"
    tf = font("msyhbd.ttc", 60)
    tw = d.textlength(title, font=tf)
    d.text(((W - tw) / 2, 72), title, font=tf, fill=TEXT)
    sub = "v2.5.26 (77)"
    sf = font("msyh.ttc", 28)
    d.text(((W - d.textlength(sub, font=sf)) / 2, 158), sub, font=sf, fill=SUB)

    # status card
    round_rect(d, [50, 250, W - 50, 430], 34, (232, 249, 238))
    d.text((90, 285), "已生效 · 微信 / 抖音", font=font("msyhbd.ttc", 42), fill=TEXT)
    d.text((90, 355), "模块运行中 · 保守 · 更新于 刚刚", font=font("msyh.ttc", 26), fill=(70, 110, 90))
    d.ellipse([850, 285, 980, 415], fill=GREEN)
    d.line([(885, 350), (920, 385), (970, 315)], fill="white", width=12)

    # stats
    round_rect(d, [50, 480, 520, 760], 32, CARD)
    round_rect(d, [560, 480, W - 50, 760], 32, CARD)
    d.text((90, 510), "支持场景", font=font("msyh.ttc", 28), fill=SUB)
    d.text((90, 565), "5", font=font("msyhbd.ttc", 82), fill=TEXT)
    d.text((600, 510), "拦截次数", font=font("msyh.ttc", 28), fill=SUB)
    d.text((600, 565), "529", font=font("msyhbd.ttc", 82), fill=TEXT)
    d.text((80, 700), "B站 1 · 微信 10 · 抖音 50", font=font("msyh.ttc", 21), fill=SUB)

    # settings card
    round_rect(d, [50, 820, W - 50, 1610], 32, CARD)
    d.text((90, 855), "功能开关", font=font("msyh.ttc", 28), fill=SUB)
    rows = [
        ("跳过开屏广告", "从图标点开直接进主页", True),
        ("激进模式（仅 B站）", "仅 B站：广告不播直接发奖", False),
        ("记录日志", "反馈问题时需要", True),
    ]
    y = 930
    for name, desc, on in rows:
        d.text((90, y), name, font=font("msyhbd.ttc", 34), fill=TEXT)
        d.text((90, y + 48), desc, font=font("msyh.ttc", 23), fill=SUB)
        # switch
        sw_x, sw_y = 900, y + 8
        d.rounded_rectangle([sw_x, sw_y, sw_x + 78, sw_y + 44], 22, fill=(210, 210, 216) if not on else (118, 136, 180))
        d.ellipse([sw_x + (46 if on else 4), sw_y + 4, sw_x + (74 if on else 32), sw_y + 40], fill="white")
        y += 150
    d.text((90, 1455), "检查更新", font=font("msyhbd.ttc", 36), fill=ACCENT)
    d.text((90, 1510), "应用内检查更新", font=font("msyh.ttc", 24), fill=SUB)
    d.text((900, 1470), "›", font=font("msyh.ttc", 48), fill=SUB)
    img.save(os.path.join(OUT, "软件截图-设置页.png"))
    img.save(os.path.join(OUT, "软件截图-设置页.jpg"), quality=94)

if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    make_banner()
    make_info()
    make_usage()
    make_settings_shot()
    for name in ("软件截图-游戏内.png", "直播广告示例.jpg"):
        src = os.path.join(OLD, name)
        if os.path.exists(src):
            shutil.copyfile(src, os.path.join(OUT, name))
    print("done", OUT)
