"""Small helpers that reproduce JavaScript number behaviour where the ported engines depend on it."""
import math
import re

_FLOAT_RE = re.compile(r"^\s*([+-]?(?:Infinity|\d+\.?\d*(?:[eE][+-]?\d+)?|\.\d+(?:[eE][+-]?\d+)?))")


def js_round(x):
    """Math.round: halves round toward +infinity."""
    return math.floor(x + 0.5)


def parse_float(v):
    """JavaScript parseFloat: parses a numeric prefix, NaN when there is none."""
    if isinstance(v, (int, float)) and not isinstance(v, bool):
        return float(v)
    if v is None:
        return float("nan")
    m = _FLOAT_RE.match(str(v))
    return float(m.group(1)) if m else float("nan")


def js_str(x):
    """String(number) as JavaScript prints it (5 not 5.0, 1e-7 not 1e-07, 1e+21)."""
    x = float(x)
    if math.isnan(x):
        return "NaN"
    if math.isinf(x):
        return "Infinity" if x > 0 else "-Infinity"
    if x == 0:
        return "0"
    r = repr(x)
    mant, _, exp = r.partition("e")
    neg = mant.startswith("-")
    mant = mant.lstrip("-")
    digits = mant.replace(".", "")
    point = mant.index(".") if "." in mant else len(mant)
    e10 = int(exp) if exp else 0
    stripped = digits.lstrip("0")
    lead = len(digits) - len(stripped)
    digits = stripped.rstrip("0") or "0"
    n = point - lead + e10                       # decimal point position relative to digits
    k = len(digits)
    if k <= n <= 21:
        s = digits + "0" * (n - k)
    elif 0 < n <= 21:
        s = digits[:n] + "." + digits[n:]
    elif -6 < n <= 0:
        s = "0." + "0" * (-n) + digits
    else:
        e = n - 1
        s = digits[0] + ("." + digits[1:] if k > 1 else "") + "e" + ("+" if e >= 0 else "-") + str(abs(e))
    return "-" + s if neg else s


def to_fixed(x, d=2):
    """Number.prototype.toFixed: exact binary value, ties round away from zero (Python's % rounds ties to even)."""
    from decimal import Decimal, ROUND_HALF_UP
    x = float(x)
    if math.isnan(x):
        return "NaN"
    if math.isinf(x):
        return "Infinity" if x > 0 else "-Infinity"
    if abs(x) >= 1e21:
        return js_str(x)
    q = Decimal(1).scaleb(-d)
    s = str(Decimal(x).quantize(q, rounding=ROUND_HALF_UP))
    if s.startswith("-") and float(s) == 0 and x == 0:
        s = s[1:]                                   # (-0).toFixed(2) is "0.00"
    return s
