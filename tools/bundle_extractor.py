"""Rebuild the TikTok extractor resource from its pinned, verified upstream wheel."""
import hashlib
import io
import json
from pathlib import Path
from urllib.request import urlopen
from zipfile import ZIP_DEFLATED, ZipFile, ZipInfo

VERSION = "2026.12.6"
SHA256 = "68889fa4cd4a5fc89487cd0c53bb7e33ec1ec8213df249604a6a6bb7adde1992"
resource = Path(__file__).resolve().parents[1] / "app/src/main/res/raw/ytdlp"

with urlopen(f"https://pypi.org/pypi/yt-dlp/{VERSION}/json") as response:
    release = json.load(response)
wheel = next(f for f in release["urls"] if f["filename"].endswith("-py3-none-any.whl"))
with urlopen(wheel["url"]) as response:
    payload = response.read()
if hashlib.sha256(payload).hexdigest() != SHA256:
    raise ValueError("Unexpected upstream wheel checksum")
with ZipFile(io.BytesIO(payload)) as src, ZipFile(resource, "w") as out:
    for name in src.namelist():
        out.writestr(ZipInfo(name), src.read(name), compress_type=ZIP_DEFLATED)
    out.writestr(ZipInfo("__main__.py"), "from yt_dlp import main\nmain()\n", compress_type=ZIP_DEFLATED)
