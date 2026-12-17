# -*- coding: utf-8 -*-
"""Generate v2.5.18 Ku'an banner, info card and usage image."""
from PIL import Image, ImageDraw, ImageFont
import os, re

W = 1080
BG = (245, 245, 250)
CARD = (255, 255, 255)
TEXT = (30, 30, 60)
SUB = (100, 100, 125)
ACCENT = (240, 90, 140)
GREEN = (36, 150, 88)
ORANGE = (225, 116, 20)
BLUE = (56, 110, 210)

FONT_DIR = r"C:\Windows\Fonts"
def font(name, size):
    return ImageFont.truetype(os.path.join(FONT_DIR, name), size)

F_TITLE = font("msyhbd.ttc", 72)
F_VERSION = font("msyh.ttc", 32)
F_SECTION = font("msyhbd.ttc", 40)
F_BULLET = font("msyh.ttc", 31)
F_BOLD = font("msyhbd.ttc", 31)
F_SMALL = font("msyh.ttc", 26)
F_FOOT = font("msyh.ttc", 24)

OUT = r"F:\DeepSeek\gongzuoqu\酷安发布-v2.5.18"
os.makedirs(OUT, exist_ok=True)
ICON = r"F:\DeepSeek\gongzuoqu\bili_unlock_repo\icon-512.png"
SHOT = r"F:\DeepSeek\gongzuoqu\wx\module_settings3.png"


def wrap(draw, text, font, maxw):
    tokens = re.findall(r"[A-Za-z0-9_./:+\-]+|\s+|.", text)
    lines, line = [], ""
    for tok in tokens:
        while tok:
            if draw.textlength(line + tok, font=font) <= maxw:
                line += tok
                tok = ""
            else:
                if line:
                    lines.append(line.rstrip())
                    line = ""
                    if tok.isspace():
                        tok = ""
                    continue
                # A single long token (URL / path): split it by characters.
                cut = 1
                while cut < len(tok) and draw.textlength(tok[:cut + 1], font=font) <= maxw:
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
    # icon
    icon = Image.open(ICON).convert("RGBA").resize((190, 190), Image.LANCZOS)
    img.paste(icon, (64, 170), icon)
    d.text((300, 80), "跳广告拿奖励", font=font("msyhbd.ttc", 88), fill="white")
    d.text((306, 212), "B站 + 微信小程序 / 小游戏", font=font("msyh.ttc", 37), fill=(255, 255, 255))
    d.text((306, 274), "跳过广告，照样拿奖励", font=font("msyhbd.ttc", 36), fill=(255, 210, 232))
    d.text((306, 350), "普通激励视频 · 直玩 · 视频号直播 · 全适配", font=font("msyh.ttc", 28), fill=(230, 218, 245))
    d.text((306, 405), "LSPosed 模块 · v2.5.18 · 微信 8.0.81 / 3240 · commLib 1688", font=font("msyh.ttc", 24), fill=(210, 198, 230))
    img.save(os.path.join(OUT, "banner-1080x540.png"))


def make_info():
    W, H = 1080, 1350
    img = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(img)
    d.text((64, 80), "跳广告拿奖励", font=font("msyhbd.ttc", 82), fill=TEXT)
    d.text((68, 190), "v2.5.18 正式版 · B站 + 微信小程序/小游戏", font=font("msyh.ttc", 30), fill=SUB)
    cards = [
        ("支持的微信版本", [
            "微信 8.0.81 / versionCode 3240",
            "基础库 commLib 1688 / WAVersion 3.18.2",
            "官网 Android 64 位包（32 位为旧版 8.0.42）",
        ], ACCENT),
        ("支持广告", [
            "普通激励视频 · 直玩广告 · 视频号直播广告",
            "B站开屏、激励视频、小游戏、短剧",
        ], GREEN),
        ("模块版本", [
            "v2.5.18（versionCode 69）",
            "LSPosed · 需 root · 作用域勾选微信",
        ], BLUE),
    ]
    y = 280
    for title, lines, color in cards:
        h = 150 + 48 * len(lines)
        d.rounded_rectangle([60, y, W - 60, y + h], 30, fill=CARD)
        d.text((100, y + 30), title, font=font("msyhbd.ttc", 40), fill=color)
        yy = y + 92
        for line in lines:
            d.text((104, yy), line, font=font("msyh.ttc", 31), fill=TEXT)
            yy += 48
        y += h + 26
    d.text((68, H - 100), "官方微信下载：weixin.qq.com", font=font("msyh.ttc", 27), fill=SUB)
    d.text((68, H - 60), "仅用于学习交流 · 作者：玩了个机儿", font=font("msyh.ttc", 24), fill=SUB)
    img.save(os.path.join(OUT, "info-1080x1350.png"))


def make_usage():
    # Precompute layout with a temporary image/draw.
    tmp = Image.new("RGB", (W, 10), BG)
    td = ImageDraw.Draw(tmp)
    margin = 48
    cw = W - margin * 2
    sections = [
        ("一、先核对微信版本", ACCENT, [
            ("b", "微信显示版本：8.0.81，官网 Android 64 位安装包"),
            ("b", "用 MT 管理器打开微信安装包，versionCode 应为 3240"),
            ("b", "小程序基础库：commLib 1688（WAVersion 3.18.2）"),
            ("s", "官网下载：weixin8081android3240_0x28005131_arm64_1.apk"),
            ("s", "https://dldir1v6.qq.com/weixin/android/weixin8081android3240_0x28005131_arm64_1.apk"),
            ("s", "官网 Android 32 位仍是 8.0.42，不要用"),
        ]),
        ("二、检查小程序基础库", ORANGE, [
            ("b", "MT 管理器（root）进入："),
            ("s", "/data/data/com.tencent.mm/MicroMsg/appbrand/pkg/commLib"),
            ("b", "确认存在：_1123949441_1688.wxapkg"),
            ("s", "目录里可能同时有 1686 / 1688 等多个版本；以日志实际 reader 为准"),
        ]),
        ("三、安装与启用", ACCENT, [
            ("b", "安装模块 v2.5.18（versionCode 69）"),
            ("b", "LSPosed 作用域勾选「微信（com.tencent.mm）」"),
            ("b", "强停微信所有进程，或软重启一次"),
            ("b", "打开小游戏，点「免费」按钮测试"),
        ]),
        ("四、支持的广告类型", GREEN, [
            ("b", "普通激励视频：点开后 3~5 秒关闭，奖励照样到账"),
            ("b", "直玩广告：1 秒倒计时，关闭后到账"),
            ("b", "视频号直播广告：跳过直播间，直接成功回调发奖"),
            ("b", "B站：开屏 / 激励视频 / 小游戏 / 短剧原有功能保留"),
        ]),
        ("五、日志确认", BLUE, [
            ("s", "active app classloader=dalvik.system.DelegateLastClassLoader"),
            ("s", "commlib text read: WAGame.js reader=PkgReader[1688] [3.18.2]"),
            ("s", "direct worker rewardedTime=1 patched path=WAGame.js"),
            ("s", "live ad bypass patched path=WAGameAd.js api=_s"),
            ("s", "日志：/sdcard/Android/media/com.tencent.mm/bili_unlockad_wx.log"),
        ]),
    ]
    padding = 28
    inner_w = cw - padding * 2
    heights = []
    for title, color, items in sections:
        h = padding + 58
        for kind, txt in items:
            f = F_BULLET if kind == "b" else F_SMALL
            lineh = 44 if kind == "b" else 38
            lines = wrap(td, txt, f, inner_w - (30 if kind == "b" else 0))
            h += max(1, len(lines)) * lineh + (8 if kind == "b" else 4)
        h += padding - 8
        heights.append(h)
    total = 250 + sum(heights) + 28 * (len(heights) - 1) + 120
    img = Image.new("RGB", (W, total), BG)
    d = ImageDraw.Draw(img)
    d.text((margin, 46), "跳广告拿奖励", font=F_TITLE, fill=TEXT)
    d.text((margin + 4, 142), "v2.5.18 正式版 · 使用说明", font=F_VERSION, fill=SUB)
    d.text((margin + 4, 188), "B站 + 微信小程序 · 跳过广告照样拿奖励", font=font("msyh.ttc", 30), fill=ACCENT)
    y = 260
    for si, (title, color, items) in enumerate(sections):
        h = heights[si]
        d.rounded_rectangle([margin, y, W - margin, y + h], 30, fill=CARD)
        d.text((margin + padding, y + 18), title, font=F_SECTION, fill=color)
        yy = y + 18 + 58
        for kind, txt in items:
            f = F_BULLET if kind == "b" else F_SMALL
            lineh = 44 if kind == "b" else 38
            lines = wrap(d, txt, f, inner_w - (30 if kind == "b" else 0))
            if kind == "b":
                d.ellipse([margin + padding, yy + 13, margin + padding + 10, yy + 23], fill=color)
            for ln in lines:
                d.text((margin + padding + (28 if kind == "b" else 0), yy), ln, font=f, fill=TEXT if kind == "b" else SUB)
                yy += lineh
            yy += 8 if kind == "b" else 4
        y += h + 28
    d.text((margin, total - 88), "问题反馈 QQ 群：1009764004 · 作者：玩了个机儿", font=F_FOOT, fill=SUB)
    d.text((margin, total - 54), "当前实测：微信 8.0.81 / 3240 · commLib 1688 / 3.18.2 · 模块 2.5.18 (69)", font=F_FOOT, fill=SUB)
    img.save(os.path.join(OUT, f"使用说明-{W}x{total}.png"))
    print("usage size", W, total)


if __name__ == "__main__":
    make_banner()
    make_info()
    make_usage()
    if os.path.exists(SHOT):
        Image.open(SHOT).save(os.path.join(OUT, "软件截图-设置页.png"))
        Image.open(SHOT).convert("RGB").save(os.path.join(OUT, "软件截图-设置页.jpg"), quality=92)
    print("saved to", OUT)
