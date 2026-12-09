"""Build the Google Play feature graphic from the app icon's own colours.

Pillow only. Run from anywhere; paths are resolved from this file.
"""

from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parent.parent
ICON = ROOT / "fastlane" / "metadata" / "android" / "en-US" / "images" / "icon.png"
OUT = ROOT / "fastlane" / "metadata" / "android" / "en-US" / "images" / "featureGraphic.png"

WIDTH, HEIGHT = 1024, 500
MARGIN = 60
ICON_SIZE = 220
GREEN = (46, 204, 113)
TEXT = (255, 255, 255)
SUBTEXT = (190, 204, 196)

BOLD_FONTS = (
    "C:/Windows/Fonts/seguisb.ttf",
    "C:/Windows/Fonts/segoeuib.ttf",
    "C:/Windows/Fonts/arialbd.ttf",
    "C:/Windows/Fonts/calibrib.ttf",
)
REGULAR_FONTS = (
    "C:/Windows/Fonts/segoeui.ttf",
    "C:/Windows/Fonts/arial.ttf",
    "C:/Windows/Fonts/calibri.ttf",
)


def load_font(candidates, size):
    for name in candidates:
        path = Path(name)
        if path.is_file():
            return ImageFont.truetype(str(path), size)
    return ImageFont.load_default(size=size)


def background():
    top = (0, 0, 0)
    bottom = (8, 24, 15)
    image = Image.new("RGB", (WIDTH, HEIGHT), top)
    draw = ImageDraw.Draw(image)
    for y in range(HEIGHT):
        t = y / (HEIGHT - 1)
        rgb = tuple(round(a + (b - a) * t) for a, b in zip(top, bottom))
        draw.line([(0, y), (WIDTH, y)], fill=rgb)
    return image


def rounded_icon(size):
    icon = Image.open(ICON).convert("RGBA")
    icon = icon.resize((size, size), Image.LANCZOS)
    scale = 4
    mask = Image.new("L", (size * scale, size * scale), 0)
    ImageDraw.Draw(mask).rounded_rectangle(
        [0, 0, size * scale - 1, size * scale - 1],
        radius=int(size * 0.2) * scale,
        fill=255,
    )
    mask = mask.resize((size, size), Image.LANCZOS)
    return icon, mask


def fit_font(candidates, text, start_size, max_width, minimum=20):
    size = start_size
    while size > minimum:
        font = load_font(candidates, size)
        if font.getlength(text) <= max_width:
            return font
        size -= 2
    return load_font(candidates, minimum)


def sparkline(image):
    left, right = 320, WIDTH - MARGIN
    points = [
        (left, 434), (left + 55, 424), (left + 105, 428), (left + 155, 408),
        (left + 210, 414), (left + 262, 396), (left + 318, 402), (left + 375, 382),
        (left + 430, 388), (left + 486, 374), (left + 542, 380), (left + 600, 364),
        (right, 368),
    ]
    layer = Image.new("RGBA", image.size, (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    draw.line(points, fill=(GREEN[0], GREEN[1], GREEN[2], 36), width=9, joint="curve")
    draw.line(points, fill=(GREEN[0], GREEN[1], GREEN[2], 190), width=3, joint="curve")
    draw.ellipse([right - 3, 365, right + 3, 371], fill=(GREEN[0], GREEN[1], GREEN[2], 220))
    return Image.alpha_composite(image.convert("RGBA"), layer)


def main():
    image = background().convert("RGBA")

    icon, mask = rounded_icon(ICON_SIZE)
    icon_layer = Image.new("RGBA", image.size, (0, 0, 0, 0))
    icon_layer.paste(icon, (MARGIN, (HEIGHT - ICON_SIZE) // 2), mask)
    image = Image.alpha_composite(image, icon_layer)

    border = Image.new("RGBA", image.size, (0, 0, 0, 0))
    ImageDraw.Draw(border).rounded_rectangle(
        [MARGIN, (HEIGHT - ICON_SIZE) // 2, MARGIN + ICON_SIZE - 1, (HEIGHT + ICON_SIZE) // 2 - 1],
        radius=int(ICON_SIZE * 0.2),
        outline=(GREEN[0], GREEN[1], GREEN[2], 70),
        width=2,
    )
    image = Image.alpha_composite(image, border)

    image = sparkline(image)

    draw = ImageDraw.Draw(image)
    text_left = 320
    text_width = WIDTH - MARGIN - text_left
    title = "Stock Widget"
    subtitle = "Watchlists, portfolio and home screen widgets"

    title_font = fit_font(BOLD_FONTS, title, 82, text_width)
    subtitle_font = fit_font(REGULAR_FONTS, subtitle, 30, text_width, minimum=18)

    draw.text((text_left, 162), title, font=title_font, fill=TEXT)
    draw.text((text_left + 2, 268), subtitle, font=subtitle_font, fill=SUBTEXT)

    OUT.parent.mkdir(parents=True, exist_ok=True)
    image.convert("RGB").save(OUT, "PNG", optimize=True)
    print(f"wrote {OUT} ({WIDTH}x{HEIGHT}, RGB)")


if __name__ == "__main__":
    main()
