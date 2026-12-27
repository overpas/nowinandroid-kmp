"""Guard the portrait phone comparison against missing remote artwork."""
from io import BytesIO
import subprocess
import time

from PIL import Image


def contains_artwork(png, route):
    # Sample inside the first card or the left-hand column of topic icons. The
    # Pixel Watch illustration has a large green and blue area. The topic icons
    # have thin gradient outlines. A label, shimmer or blank tile must not pass.
    regions = {
        "fresh": ((24, 144, 65, 274), 70),
        "feed": ((40, 80, 230, 167), 3500),
        "interests": ((25, 62, 61, 508), 450),
    }
    area, minimum = regions[route]
    with Image.open(BytesIO(png)) as screenshot:
        region = screenshot.convert("RGB").resize((270, 600)).crop(area)
        colors = region.getcolors(region.width * region.height)
    return sum(count for count, color in colors if max(color) - min(color) > 34) >= minimum


def verify_artwork(app, route):
    for attempt in range(4):
        png = subprocess.check_output(["adb", "exec-out", "screencap", "-p"], timeout=30)
        if contains_artwork(png, route):
            return
        if attempt < 3:
            time.sleep(1)
    raise RuntimeError(f"Missing artwork in {app} {route}. Check network access and phone layout.")
