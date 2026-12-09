"""Crisp SVG QR code renderer built on top of tools/mini_qr.py."""

from __future__ import annotations

import sys
from pathlib import Path

TOOLS_DIR = Path(__file__).resolve().parent.parent
if str(TOOLS_DIR) not in sys.path:
    sys.path.insert(0, str(TOOLS_DIR))

from mini_qr import encode_qr_matrix  # noqa: E402


def render_svg_qr(uri: str, cell_size: int = 8, quiet_zone: int = 4) -> str:
    """Render a scannable, crisp SVG QR code for the given payload URI."""
    matrix = encode_qr_matrix(uri)
    dim = len(matrix)
    total = (dim + quiet_zone * 2) * cell_size

    path_parts: list[str] = []
    for r, row in enumerate(matrix):
        y = (r + quiet_zone) * cell_size
        c = 0
        while c < dim:
            if not row[c]:
                c += 1
                continue
            start = c
            while c < dim and row[c]:
                c += 1
            x = (start + quiet_zone) * cell_size
            w = (c - start) * cell_size
            path_parts.append(f"M{x},{y}h{w}v{cell_size}h-{w}z")

    d_attr = "".join(path_parts)
    return (
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {total} {total}" '
        f'width="{total}" height="{total}" shape-rendering="crispEdges" role="img" '
        f'aria-label="Madhumangal pairing QR code">'
        f'<rect width="100%" height="100%" fill="#ffffff"/>'
        f'<path d="{d_attr}" fill="#0f172a"/>'
        f"</svg>"
    )
