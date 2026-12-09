"""Module entrypoint for `python -m madhumangal_connect` and PyInstaller."""

from __future__ import annotations

import sys
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parent.parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

from madhumangal_connect.server import main  # noqa: E402

if __name__ == "__main__":
    raise SystemExit(main())
