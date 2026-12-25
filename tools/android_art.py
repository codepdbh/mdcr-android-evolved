"""Icon and launcher background of MDCR ANDROID EVOLVED, from the PC port's own (MIT) artwork."""
import os, sys
from PIL import Image, ImageDraw, ImageFont
here = os.path.dirname(os.path.abspath(__file__)); src = os.path.join(here, "..", "..")
res = os.path.join(here, "..", "android", "app", "src", "main", "res")
font = lambda n: ImageFont.truetype(os.path.join(src, "third_party", "fonts", "BarlowSemiCondensed-ExtraBoldItalic.ttf"), n)
im = Image.open(os.path.join(src, "res", "icon.png")).convert("RGBA")
mask = Image.new("L", im.size, 0); ImageDraw.Draw(mask).rounded_rectangle((26, 36, 998, 988), 190, fill=255)
im.putalpha(mask)
d = ImageDraw.Draw(im)
d.rectangle((130, 665, 895, 810), fill=(12, 12, 13, 255))         # the "PC PORT" line
for t, y, n in (("MDCR ANDROID", 672, 104), ("EVOLVED", 775, 104)):
    w = d.textlength(t, font=font(n)); d.text(((1024 - w) / 2, y), t, font=font(n), fill="white")
fg = Image.new("RGBA", (432, 432)); s = im.resize((288, 288), Image.LANCZOS); fg.paste(s, (72, 72), s)
fg.save(os.path.join(res, "drawable-nodpi", "ic_launcher_foreground.png"))
im.resize((256, 256), Image.LANCZOS).save(os.path.join(res, "drawable-nodpi", "logo.png"))
im.resize((192, 192), Image.LANCZOS).save(os.path.join(res, "mipmap-xxxhdpi", "ic_launcher.png"))
bg = Image.open(os.path.join(src, "backgrounds_port", "tokyo.jpg")).convert("RGB")
bg.resize((1600, 905), Image.LANCZOS).save(os.path.join(res, "drawable-nodpi", "background.jpg"), quality=82)
