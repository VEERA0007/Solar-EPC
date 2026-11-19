"""AutoCAD DXF (R12 ASCII, the version every CAD program opens) of the whole design, in millimetres.

Layers: ROOF, DIMENSIONS, OBSTACLES, WALKWAY, MODULES (3D faces), MODULE-EDGE, COLUMN, RAFTER, PURLIN, BRACE,
TITLE, NORTH. Sheet coordinates are kept as they are (x right, y up on the roof sheet); the NORTH layer shows
where north is. Heights are real (survey level + frame height).
"""
import datetime
import math

from . import survey as SV

LAYERS = [("ROOF", 7), ("DIMENSIONS", 8), ("OBSTACLES", 1), ("WALKWAY", 3), ("MODULES", 5), ("MODULE-EDGE", 4),
          ("COLUMN", 30), ("RAFTER", 2), ("PURLIN", 6), ("BRACE", 140), ("TITLE", 7), ("NORTH", 7)]
ROLE_LAYER = ["COLUMN", "RAFTER", "PURLIN", "BRACE"]
MM = 1000.0


class _W:
    def __init__(self):
        self.o = []

    def g(self, code, value):
        self.o.append("%d\n%s" % (code, value))

    def num(self, code, v):
        self.g(code, "%.3f" % v)

    def line(self, layer, a, b):
        self.g(0, "LINE"); self.g(8, layer)
        for i, c in enumerate(a): self.num(10 + i * 10, c * MM)
        for i, c in enumerate(b): self.num(11 + i * 10, c * MM)

    def face(self, layer, pts):
        pts = list(pts) + [pts[-1]] * (4 - len(pts))
        self.g(0, "3DFACE"); self.g(8, layer)
        for k, q in enumerate(pts[:4]):
            for i, c in enumerate(q): self.num(10 + k + i * 10, c * MM)

    def poly(self, layer, pts, z=0.0):
        self.g(0, "POLYLINE"); self.g(8, layer); self.g(66, 1); self.g(70, 9)
        for q in pts:
            self.g(0, "VERTEX"); self.g(8, layer); self.num(10, q[0] * MM); self.num(20, q[1] * MM)
            self.num(30, (q[2] if len(q) > 2 else z) * MM); self.g(70, 32)
        self.g(0, "SEQEND"); self.g(8, layer)

    def text(self, layer, x, y, z, h, s, rot=0.0):
        self.g(0, "TEXT"); self.g(8, layer)
        self.num(10, x * MM); self.num(20, y * MM); self.num(30, z * MM); self.num(40, h * MM)
        self.g(1, "".join(ch if 32 <= ord(ch) < 127 else "?" for ch in s)); self.num(50, rot)


def _dim(w, a, b, off, z, label=None):
    """A dimension line parallel to a-b, pushed out by off metres (negative = other side), with ticks and the length."""
    dx, dy = b[0] - a[0], b[1] - a[1]
    ln = math.hypot(dx, dy)
    if ln < 1e-6:
        return
    ux, uy = dx / ln, dy / ln
    nx, ny = -uy, ux
    a2 = [a[0] + nx * off, a[1] + ny * off, z]
    b2 = [b[0] + nx * off, b[1] + ny * off, z]
    w.line("DIMENSIONS", a2, b2)
    w.line("DIMENSIONS", [a[0], a[1], z], a2)
    w.line("DIMENSIONS", [b[0], b[1], z], b2)
    ang = math.degrees(math.atan2(dy, dx))
    if ang > 90 or ang <= -90:
        ang += 180
    mx, my = (a2[0] + b2[0]) / 2, (a2[1] + b2[1]) / 2
    w.text("DIMENSIONS", mx + nx * 0.15 * (1 if off > 0 else -1), my + ny * 0.15 * (1 if off > 0 else -1), z, 0.28,
           label or "%.2f m" % ln, ang)


def build(name, project, res, structure):
    """DXF text for the design. project = the project dict, res = survey result, structure = pipeline.structure() or None."""
    w = _W()
    w.g(0, "SECTION"); w.g(2, "HEADER"); w.g(9, "$ACADVER"); w.g(1, "AC1009"); w.g(0, "ENDSEC")
    w.g(0, "SECTION"); w.g(2, "TABLES")
    w.g(0, "TABLE"); w.g(2, "LTYPE"); w.g(70, 1)
    w.g(0, "LTYPE"); w.g(2, "CONTINUOUS"); w.g(70, 0); w.g(3, "Solid line"); w.g(72, 65); w.g(73, 0); w.num(40, 0.0)
    w.g(0, "ENDTAB")
    w.g(0, "TABLE"); w.g(2, "LAYER"); w.g(70, len(LAYERS))
    for n, c in LAYERS:
        w.g(0, "LAYER"); w.g(2, n); w.g(70, 0); w.g(62, c); w.g(6, "CONTINUOUS")
    w.g(0, "ENDTAB"); w.g(0, "ENDSEC")
    w.g(0, "SECTION"); w.g(2, "ENTITIES")

    parts = [p for p in (project.get("parts") or []) if p.get("use") is not False]
    xs, ys = [], []
    for p in parts:
        r = SV.part_rect(p)
        z = p.get("level") or 0
        w.poly("ROOF", [[q[0], q[1], z] for q in r])
        w.text("ROOF", r[0][0] + 0.2, r[0][1] + 0.2, z, 0.35, str(p.get("name") or "Roof"))
        _dim(w, r[0], r[1], -0.8, z)
        _dim(w, r[1], r[2], -0.8, z)
        for q in r:
            xs.append(q[0]); ys.append(q[1])
    for o in res.get("obstacles", []):
        pts = o["poly"]
        base = o["base"] if o["base"] > 0 else 0
        top = o["h"]
        walk = str(o.get("name") or "").strip().lower().startswith("walkway")
        if walk:
            w.poly("WALKWAY", [[q[0], q[1], 0.0] for q in pts])
            w.text("WALKWAY", pts[0][0] + 0.1, pts[0][1] + 0.1, 0, 0.25, str(o.get("name")))
            continue
        k = len(pts)
        w.poly("OBSTACLES", [[q[0], q[1], base] for q in pts])
        w.poly("OBSTACLES", [[q[0], q[1], top] for q in pts])
        for i in range(k):
            j = (i + 1) % k
            w.face("OBSTACLES", [[pts[i][0], pts[i][1], base], [pts[j][0], pts[j][1], base],
                                 [pts[j][0], pts[j][1], top], [pts[i][0], pts[i][1], top]])
        w.face("OBSTACLES", [[q[0], q[1], top] for q in pts[:4]])
        cx = sum(q[0] for q in pts) / k; cy = sum(q[1] for q in pts) / k
        w.text("OBSTACLES", cx, cy, top, 0.25, "%s h=%.2f m" % (o.get("name") or "Obstacle", top - base))
    nmod = 0
    for tb in res.get("tables", []):
        for ci, c in enumerate(tb["cells"]):
            zz = tb["cellZ"][ci]
            quad = [[q[0], q[1], zz[0] if k < 2 else zz[1]] for k, q in enumerate(c)]
            w.face("MODULES", quad)
            w.poly("MODULE-EDGE", quad)
            nmod += 1
    for ti, tb in enumerate(structure["tables"] if structure else []):
        for m in tb["members"]:
            w.line(ROLE_LAYER[m[0]], m[1:4], m[4:7])
    for tb in res.get("tables", []):
        if tb["cells"]:
            fl = [q for c in tb["cells"] for q in c]
            w.text("TITLE", min(q[0] for q in fl), min(q[1] for q in fl) - 0.6, tb.get("level") or 0, 0.3,
                   "%s: %d modules (%d x %d)" % (tb["name"], tb["modules"], tb["rows"], tb["perRow"]))
    # north arrow
    if xs:
        nx, ny = SV.en_to_sheet([0, 1], project.get("array", {}).get("sheetTopDeg", 0) or 0)
        ox, oy = max(xs) + 2.0, max(ys)
        w.line("NORTH", [ox, oy, 0], [ox + nx * 2.0, oy + ny * 2.0, 0])
        w.text("NORTH", ox + nx * 2.3, oy + ny * 2.3, 0, 0.5, "N")
        loc = project.get("location") or {}
        tx, ty = min(xs), min(ys) - 3.5
        w.text("TITLE", tx, ty, 0, 0.45, str(name or "SolarFrame design"))
        w.text("TITLE", tx, ty - 0.7, 0, 0.3, "Lat %.5f  Lon %.5f   %d modules  %.2f kWp  tilt %.1f deg" % (
            loc.get("lat", 0), loc.get("lon", 0), res.get("modules", nmod), res.get("kwp", 0), res.get("tilt", 0)))
        w.text("TITLE", tx, ty - 1.3, 0, 0.3, "Units: mm. SolarFrame preliminary design, %s. Verify on site." % datetime.date.today().isoformat())
    w.g(0, "ENDSEC"); w.g(0, "EOF")
    return "\n".join(w.o) + "\n"
