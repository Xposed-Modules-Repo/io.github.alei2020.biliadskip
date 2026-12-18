# -*- coding: utf-8 -*-
"""Generate Ku'an assets for v2.5.21: banner, info, usage, settings screenshot."""
from PIL import Image, ImageDraw, ImageFont
import os
import re
import shutil

OUT = r"F:\DeepSeek\gongzuoqu\酷安素材-v2.5.21"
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
    d.text((306, 212), "B站 + 微信小程序 / 小游戏", font=font("msyh.ttc", 37), fill="white")
    d.text((306, 266), "跳过广告，照样拿奖励", font=font("msyhbd.ttc", 36), fill=(255, 210, 232))
    d.text((306, 328), "普通小程序更流畅 · 支持应用内更新", font=font("msyh.ttc", 28), fill=(230, 218, 245))
    d.text((306, 390), "普通激励视频 · 直玩 · 视频号直播 · 全适配", font=font("msyh.ttc", 24), fill=(210, 198, 230))
    d.text((306, 440), "LSPosed 模块 · v2.5.21 · 微信 8.0.81 / 3240 · commLib 1688", font=font("msyh.ttc", 22), fill=(210, 198, 230))
    img.save(os.path.join(OUT, "banner-1080x540.png"))

def make_info():
    W, H = 1080, 1350
    img = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(img)
    d.text((64, 70), "跳广告拿奖励", font=font("msyhbd.ttc", 82), fill=TEXT)
    d.text((68, 182), "v2.5.21 · B站 + 微信小程序 / 小游戏", font=font("msyh.ttc", 30), fill=SUB)
    cards = [
        ("这次更新了什么", [
            "普通小程序不再卡顿",
            "设置页新增「检查更新」",
            "应用内下载安装新版",
        ], ACCENT),
        ("支持的广告", [
            "普通激励视频 · 直玩广告 · 视频号直播",
            "B站开屏 / 激励视频 / 小游戏 / 短剧",
        ], GREEN),
        ("适配环境", [
            "微信 8.0.81 / versionCode 3240",
            "基础库 commLib 1688 / WAVersion 3.18.2",
            "模块 v2.5.21 / versionCode 72",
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
    d.text((68, 166), "v2.5.21 正式版 · 使用说明", font=font("msyh.ttc", 30), fill=SUB)
    d.text((68, 210), "B站 + 微信小程序 · 跳过广告照样拿奖励", font=font("msyh.ttc", 28), fill=ACCENT)
    sections = [
        ("一、先核对微信版本", [
            "微信显示版本：8.0.81（Android 64 位包）",
            "用 MT 管理器查看安装包，versionCode 应为 3240",
            "小程序基础库：commLib 1688（WAVersion 3.18.2）",
            "官网 Android 32 位仍是旧版 8.0.42，不要用",
        ], ACCENT),
        ("二、检查小程序基础库", [
            "MT 管理器（root）进入：",
            "/data/data/com.tencent.mm/MicroMsg/appbrand/pkg/commLib",
            "确认存在：_1123949441_1688.wxapkg",
            "目录里可能有多个版本，以模块日志 reader 为准",
        ], ORANGE),
        ("三、安装与启用", [
            "安装模块 v2.5.21（versionCode 72）",
            "LSPosed 作用域勾选「微信（com.tencent.mm）」",
            "强停微信所有进程，或软重启一次",
            "打开小游戏后点广告测试",
        ], ACCENT),
        ("四、支持的广告类型", [
            "普通激励视频：按提示关闭后照常拿奖励",
            "直玩广告：跳过倒计时",
            "视频号直播广告：跳过直播间直接回调发奖",
            "B站：开屏 / 激励视频 / 小游戏 / 短剧保留",
        ], GREEN),
        ("五、应用内更新", [
            "设置页 → 检查更新",
            "支持 GitHub 拉取更新",
            "无法访问时使用备用更新入口",
            "首次安装需允许「安装未知应用」，装完建议重启",
        ], BLUE),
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
    d.text((68, H - 70), "仅个人学习交流 · 作者：玩了个机儿 · 问题反馈见酷安评论区", font=font("msyh.ttc", 22), fill=SUB)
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
    sub = "v2.5.21 (72)"
    sf = font("msyh.ttc", 28)
    d.text(((W - d.textlength(sub, font=sf)) / 2, 158), sub, font=sf, fill=SUB)

    # status card
    round_rect(d, [50, 250, W - 50, 430], 34, (232, 249, 238))
    d.text((90, 285), "已生效 · 微信小程序", font=font("msyhbd.ttc", 42), fill=TEXT)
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
    d.text((80, 700), "开屏 1 · 激励 10 · 小游戏 518 · 微信 10", font=font("msyh.ttc", 21), fill=SUB)

    # settings card
    round_rect(d, [50, 820, W - 50, 1610], 32, CARD)
    d.text((90, 855), "功能开关", font=font("msyh.ttc", 28), fill=SUB)
    rows = [
        ("跳过开屏广告", "从图标点开直接进主页", True),
        ("激进模式", "全自动：广告不播直接发奖", False),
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
    d.text((90, 1510), "GitHub 拉取 / 备用更新入口", font=font("msyh.ttc", 24), fill=SUB)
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
