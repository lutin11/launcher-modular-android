#!/usr/bin/env python3
"""Convert the launcher's own SVG icons into Android drawables.

Weather set (source of truth: ``qml/widgets/weather/assets/<code>.svg``, the
icons used by the original clickable widget): seventeen are flat monochrome
vector glyphs (black fill or stroke, no gradient, no text, no group
transform), which maps directly onto VectorDrawable paths. ``01n`` embeds a
PNG glyph instead: it is extracted and stored as
``weather_light_01n.png`` in ``drawable-nodpi``. The Android app tints the
result with the Home text colour, the same role QtGraphicalEffects'
ColorOverlay plays in QML.

Web-search icon (``qml/pages/home/assets/websearch.svg``): the flat glyph
used by the Home search bar of the original widget, converted the same way.

Usage:
    python3 tools/svg_to_vectordrawable.py \
        ../qml/widgets/weather/assets app/src/main/res
    python3 tools/svg_to_vectordrawable.py \
        ../qml/pages/home/assets/websearch.svg app/src/main/res \
        --prefix=ic_

The generated files are committed; rerun this script only when the source
SVGs change. Pillow is required only when an embedded raster is resized.
"""

import base64
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

SVG_NS = "{http://www.w3.org/2000/svg}"
XLINK_HREF = "{http://www.w3.org/1999/xlink}href"
CAP_MAP = {"butt": "butt", "square": "square", "round": "round"}
RASTER_SIZE = 256
# The few CSS colour names met in the launcher's icons; the widgets tint the
# result anyway (QML Icon/ColorOverlay), but the generated XML needs a value.
NAMED_COLOURS = {
    "black": "#000000",
    "white": "#ffffff",
    "gray": "#808080",
    "grey": "#808080",
    "red": "#ff0000",
    "transparent": None,
}


def style_map(element):
    style = {}
    raw = element.get("style", "")
    for declaration in raw.split(";"):
        if ":" in declaration:
            key, _, value = declaration.partition(":")
            style[key.strip()] = value.strip()
    for key in ("fill", "fill-opacity", "stroke", "stroke-width",
                "stroke-opacity", "stroke-linecap", "stroke-linejoin"):
        if key in element.attrib and key not in style:
            style[key] = element.get(key)
    return style


def colour(value, default=None):
    """Return an Android #AARRGGBB colour for an SVG paint value, or None.

    An absent value yields ``default`` (SVG defaults: black fill, no
    stroke); an explicit ``none`` yields None.
    """
    if value is None:
        return default
    if value in ("none", ""):
        return None
    if not value.startswith("#"):
        value = NAMED_COLOURS.get(value.lower(), value)
        if value is None:
            return None
    match = re.fullmatch(r"#([0-9a-fA-F]{3}|[0-9a-fA-F]{6})", value)
    if not match:
        raise ValueError(f"unsupported paint value: {value}")
    digits = match.group(1)
    if len(digits) == 3:
        digits = "".join(digit * 2 for digit in digits)
    return "#FF" + digits.upper()


def number(value, default=None):
    if value is None:
        return default
    try:
        return float(value)
    except ValueError:
        return default


def path_element(element):
    style = style_map(element)
    fill = colour(style.get("fill"), default=colour("#000000"))
    stroke = colour(style.get("stroke"))
    stroke_width = number(style.get("stroke-width"), 1.0)
    if stroke is not None and stroke_width <= 0:
        stroke = None

    attributes = {'android:pathData': element.get("d")}
    if fill is not None:
        attributes['android:fillColor'] = fill
        opacity = number(style.get("fill-opacity"), 1.0)
        if 0.0 <= opacity < 1.0:
            attributes['android:fillAlpha'] = f"{opacity:g}"
    if stroke is not None:
        attributes['android:strokeColor'] = stroke
        attributes['android:strokeWidth'] = f"{stroke_width:g}"
        opacity = number(style.get("stroke-opacity"), 1.0)
        if 0.0 <= opacity < 1.0:
            attributes['android:strokeAlpha'] = f"{opacity:g}"
        cap = style.get("stroke-linecap", "butt")
        if cap in CAP_MAP and CAP_MAP[cap] != "butt":
            attributes['android:strokeLineCap'] = CAP_MAP[cap]
    if 'android:fillColor' not in attributes and 'android:strokeColor' not in attributes:
        return None
    return attributes


def visible_elements(root):
    parents = {child: parent for parent in root.iter() for child in parent}

    def in_defs(element):
        node = element
        while node is not None:
            if node.tag.rpartition("}")[2] in ("defs", "clipPath", "mask", "metadata"):
                return True
            node = parents.get(node)
        return False

    return [element for element in root.iter() if not in_defs(element)]


def embedded_png(root):
    """Return the PNG bytes of the first visible <image>, if any."""
    for element in visible_elements(root):
        if element.tag.rpartition("}")[2] != "image":
            continue
        href = element.get(XLINK_HREF) or element.get("xlink:href") or ""
        prefix, _, payload = href.partition(",")
        if "image/png" in prefix and "base64" in prefix:
            return base64.b64decode(re.sub(r"\s+", "", payload))
    return None


def convert_vector(source):
    tree = ET.parse(source)
    root = tree.getroot()
    viewBox = root.get("viewBox")
    if viewBox is None:
        # Some flat icons carry only width/height: use them as the viewport.
        try:
            width = float(root.get("width", "0").rstrip("px"))
            height = float(root.get("height", "0").rstrip("px"))
        except ValueError:
            raise ValueError(f"{source}: viewBox is required")
        if width <= 0 or height <= 0:
            raise ValueError(f"{source}: viewBox is required")
    else:
        _, _, width, height = (float(part) for part in viewBox.split())
    body = []
    for element in visible_elements(root):
        if element.tag != SVG_NS + "path":
            continue
        attributes = path_element(element)
        if attributes is not None:
            body.append("    <path\n" + "".join(
                f'        {name}="{value}"\n' for name, value in attributes.items()
            ) + "    />")
    if not body:
        return None
    return (
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<!-- Generated from the QML launcher assets by '
        "tools/svg_to_vectordrawable.py; do not edit. -->\n"
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
        '    xmlns:tools="http://schemas.android.com/tools"\n'
        # The paths come verbatim from the QML SVG assets; lint only warns
        # about their length.
        '    tools:ignore="VectorPath"\n'
        f'    android:width="{width:g}dp"\n'
        f'    android:height="{height:g}dp"\n'
        f'    android:viewportWidth="{width:g}"\n'
        f'    android:viewportHeight="{height:g}">\n'
        + "\n".join(body) + "\n</vector>\n"
    )


def convert_raster(png_bytes, target_png):
    from PIL import Image
    import io

    image = Image.open(io.BytesIO(png_bytes)).convert("RGBA")
    image.thumbnail((RASTER_SIZE, RASTER_SIZE), Image.LANCZOS)
    image.save(target_png, "PNG", optimize=True)


def main(argv):
    flags = [a for a in argv[1:] if a.startswith("--")]
    args = [Path(a) for a in argv[1:] if not a.startswith("--")]
    prefix = "weather_light_"
    for flag in flags:
        if flag.startswith("--prefix="):
            prefix = flag.split("=", 1)[1]
    if len(args) != 2:
        print(__doc__)
        return 2
    source, res_dir = args[0], args[1]
    drawable = res_dir / "drawable"
    nodpi = res_dir / "drawable-nodpi"
    drawable.mkdir(parents=True, exist_ok=True)
    sources = [source] if source.is_file() else sorted(source.glob("*.svg"))
    for path in sources:
        vector = convert_vector(path)
        if vector is not None:
            (drawable / f"{prefix}{path.stem}.xml").write_text(vector)
            print(f"{path.name} -> drawable/{prefix}{path.stem}.xml")
            continue
        png_bytes = embedded_png(ET.parse(path).getroot())
        if png_bytes is None:
            raise ValueError(f"{path}: neither vector paths nor embedded PNG")
        nodpi.mkdir(parents=True, exist_ok=True)
        target = nodpi / f"{prefix}{path.stem}.png"
        convert_raster(png_bytes, target)
        print(f"{path.name} -> drawable-nodpi/{prefix}{path.stem}.png")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
