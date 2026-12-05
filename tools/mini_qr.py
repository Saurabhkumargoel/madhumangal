#!/usr/bin/env python3
"""Pure-Python ISO/IEC 18004 QR encoder (Versions 1-10, EC Level L, Byte mode)."""

from __future__ import annotations

# Version -> (ec_per_blk, g1_n, g1_k, g2_n, g2_k, align_coords)
_VERSION_SPECS: dict[int, tuple[int, int, int, int, int, list[int]]] = {
    1: (7, 1, 19, 0, 0, []), 2: (10, 1, 34, 0, 0, [6, 18]),
    3: (15, 1, 55, 0, 0, [6, 22]), 4: (20, 1, 80, 0, 0, [6, 26]),
    5: (26, 1, 108, 0, 0, [6, 30]), 6: (18, 2, 68, 0, 0, [6, 34]),
    7: (20, 2, 78, 0, 0, [6, 22, 38]), 8: (24, 2, 97, 0, 0, [6, 24, 42]),
    9: (30, 2, 116, 0, 0, [6, 26, 46]), 10: (18, 2, 68, 2, 69, [6, 28, 50]),
}

_MASK_FNS = [
    lambda r, c: (r + c) % 2 == 0,
    lambda r, c: r % 2 == 0,
    lambda r, c: c % 3 == 0,
    lambda r, c: (r + c) % 3 == 0,
    lambda r, c: (r // 2 + c // 3) % 2 == 0,
    lambda r, c: (r * c) % 2 + (r * c) % 3 == 0,
    lambda r, c: ((r * c) % 2 + (r * c) % 3) % 2 == 0,
    lambda r, c: ((r + c) % 2 + (r * c) % 3) % 2 == 0,
]


def _gf_mul(a: int, b: int) -> int:
    res = 0
    for _ in range(8):
        if b & 1:
            res ^= a
        hi = a & 0x80
        a = (a << 1) & 0xFF
        if hi:
            a ^= 0x1D
        b >>= 1
    return res


def _rs_remainder(data: list[int], ec_len: int) -> list[int]:
    gen, root = [1], 1
    for _ in range(ec_len):
        nxt = [0] * (len(gen) + 1)
        for i, g in enumerate(gen):
            nxt[i] ^= g
            nxt[i + 1] ^= _gf_mul(g, root)
        gen, root = nxt, _gf_mul(root, 2)
    rem = [0] * ec_len
    for byte in data:
        factor = byte ^ rem[0]
        rem = rem[1:] + [0]
        if factor:
            for i in range(ec_len):
                rem[i] ^= _gf_mul(gen[i + 1], factor)
    return rem


def bch_format_bits(mask: int) -> int:
    data = (0b01 << 3) | mask  # EC Level L = 01
    rem = data << 10
    for shift in range(4, -1, -1):
        if rem & (1 << (shift + 10)):
            rem ^= 0x537 << shift
    return ((data << 10) | rem) ^ 0x5412


def bch_version_bits(version: int) -> int:
    rem = version << 12
    for shift in range(5, -1, -1):
        if rem & (1 << (shift + 12)):
            rem ^= 0x1F25 << shift
    return (version << 12) | rem


def _select_version_and_encode_bytes(payload: bytes) -> tuple[int, list[int]]:
    for ver in range(1, 11):
        ec_len, g1_n, g1_k, g2_n, g2_k, _ = _VERSION_SPECS[ver]
        total_data = g1_n * g1_k + g2_n * g2_k
        cc_bits = 8 if ver <= 9 else 16
        if 4 + cc_bits + len(payload) * 8 > total_data * 8:
            continue
        bits = [(0b0100 >> i) & 1 for i in range(3, -1, -1)]
        bits.extend((len(payload) >> i) & 1 for i in range(cc_bits - 1, -1, -1))
        bits.extend((b >> i) & 1 for b in payload for i in range(7, -1, -1))
        bits.extend([0] * min(4, total_data * 8 - len(bits)))
        bits.extend([0] * ((-len(bits)) % 8))
        codewords = [sum(bits[i + j] << (7 - j) for j in range(8)) for i in range(0, len(bits), 8)]
        for idx in range(total_data - len(codewords)):
            codewords.append((0xEC, 0x11)[idx % 2])
        blocks, offset = [], 0
        for count, size in ((g1_n, g1_k), (g2_n, g2_k)):
            for _ in range(count):
                blocks.append(codewords[offset : offset + size])
                offset += size
        ec_blocks = [_rs_remainder(b, ec_len) for b in blocks]
        interleaved = [b[i] for i in range(max(len(b) for b in blocks)) for b in blocks if i < len(b)]
        interleaved.extend(ec[i] for i in range(ec_len) for ec in ec_blocks)
        return ver, interleaved
    raise ValueError("Payload too long for mini_qr (max 271 bytes)")


def _build_base_matrix(version: int) -> tuple[list[list[bool]], list[list[bool]]]:
    n = version * 4 + 17
    grid = [[False] * n for _ in range(n)]
    func = [[False] * n for _ in range(n)]

    def set_func(r: int, c: int, val: bool) -> None:
        grid[r][c] = val
        func[r][c] = True

    def place_finder(top: int, left: int) -> None:
        for dr in range(-1, 8):
            for dc in range(-1, 8):
                r, c = top + dr, left + dc
                if 0 <= r < n and 0 <= c < n:
                    dark = 0 <= dr <= 6 and 0 <= dc <= 6 and (dr in (0, 6) or dc in (0, 6) or (2 <= dr <= 4 and 2 <= dc <= 4))
                    set_func(r, c, dark)

    place_finder(0, 0)
    place_finder(0, n - 7)
    place_finder(n - 7, 0)
    for i in range(8, n - 8):
        set_func(6, i, i % 2 == 0)
        set_func(i, 6, i % 2 == 0)
    set_func(n - 8, 8, True)

    for ar in _VERSION_SPECS[version][5]:
        for ac in _VERSION_SPECS[version][5]:
            if not func[ar][ac]:
                for dr in range(-2, 3):
                    for dc in range(-2, 3):
                        set_func(ar + dr, ac + dc, max(abs(dr), abs(dc)) != 1)

    for i in range(9):
        if not func[8][i]:
            set_func(8, i, False)
        if not func[i][8]:
            set_func(i, 8, False)
        if i < 8:
            set_func(8, n - 1 - i, False)
        if i < 7:
            set_func(n - 1 - i, 8, False)

    if version >= 7:
        vbits = bch_version_bits(version)
        for i in range(18):
            bit = bool((vbits >> i) & 1)
            r, c = i // 3, n - 11 + (i % 3)
            set_func(r, c, bit)
            set_func(c, r, bit)
    return grid, func


def _apply_format(grid: list[list[bool]], mask: int) -> None:
    n = len(grid)
    fbits = bch_format_bits(mask)
    for i in range(15):
        bit = bool((fbits >> i) & 1)
        grid[i if i < 6 else 7 if i == 6 else 8 if i == 7 else n - 15 + i][8] = bit
        grid[8][n - 1 - i if i < 8 else 7 if i == 8 else 14 - i] = bit


def _penalty(grid: list[list[bool]]) -> int:
    n, score = len(grid), 0
    p1 = [True, False, True, True, True, False, True, False, False, False, False]
    p2 = [False, False, False, False, True, False, True, True, True, False, True]
    for line_iter in (grid, [[grid[r][c] for r in range(n)] for c in range(n)]):
        for row in line_iter:
            run = 1
            for i in range(1, n):
                if row[i] == row[i - 1]:
                    run += 1
                else:
                    if run >= 5:
                        score += 3 + (run - 5)
                    run = 1
            if run >= 5:
                score += 3 + (run - 5)
            for i in range(n - 10):
                seg = row[i : i + 11]
                if seg == p1 or seg == p2:
                    score += 40
    for r in range(n - 1):
        for c in range(n - 1):
            if grid[r][c] == grid[r][c + 1] == grid[r + 1][c] == grid[r + 1][c + 1]:
                score += 3
    dark = sum(cell for row in grid for cell in row)
    return score + (abs(dark * 100 // (n * n) - 50) // 5) * 10


def encode_qr_matrix(text: str) -> list[list[bool]]:
    """Encode UTF-8 text into a boolean QR matrix (True = dark module)."""
    ver, codewords = _select_version_and_encode_bytes(text.encode("utf-8"))
    base, func = _build_base_matrix(ver)
    n = len(base)
    bits = [(cw >> s) & 1 for cw in codewords for s in range(7, -1, -1)]
    bit_idx, col, upward = 0, n - 1, True
    while col > 0:
        if col == 6:
            col -= 1
        for r in (range(n - 1, -1, -1) if upward else range(n)):
            for c in (col, col - 1):
                if not func[r][c] and bit_idx < len(bits):
                    base[r][c] = bool(bits[bit_idx])
                    bit_idx += 1
        upward, col = not upward, col - 2

    best_grid, best_score = base, 10**9
    for mask_id, mask_fn in enumerate(_MASK_FNS):
        cand = [row[:] for row in base]
        for r in range(n):
            for c in range(n):
                if not func[r][c] and mask_fn(r, c):
                    cand[r][c] = not cand[r][c]
        _apply_format(cand, mask_id)
        sc = _penalty(cand)
        if sc < best_score:
            best_score, best_grid = sc, cand
    return best_grid


def render_unicode_qr(matrix: list[list[bool]], quiet: int = 2) -> str:
    """Render QR matrix for terminal output using Unicode half-blocks."""
    full_w = len(matrix) + quiet * 2
    padded = [[False] * full_w for _ in range(quiet)] + [[False] * quiet + row + [False] * quiet for row in matrix] + [[False] * full_w for _ in range(quiet)]
    if len(padded) % 2 == 1:
        padded.append([False] * full_w)
    lines = []
    for r in range(0, len(padded), 2):
        lines.append("".join(
            "█" if (not padded[r][c] and not padded[r + 1][c]) else "▀" if not padded[r][c] else "▄" if not padded[r + 1][c] else " "
            for c in range(full_w)
        ))
    return "\n".join(lines)
