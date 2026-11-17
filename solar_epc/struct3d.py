"""EPC Survey: real steel members of every table at its level, in sheet coordinates, plus the material schedule.

Port of epc-struct3d.js. Uses the same geometry and member builder as the Analysis engine, so 3D, analysis and
quantities are one record.
"""
import math

from . import analysis as E
from . import survey as SV
from .jsnum import js_round, js_str

RHO = 7850          # kg/m3
ROLE = {"column": "col", "rafter": "raf", "purlin": "pur", "brace": "brc", "tie": "brc"}
NAME = {"col": "Column", "raf": "Rafter", "pur": "Purlin", "brc": "Brace and tie"}


def _ge0(v):
    return isinstance(v, (int, float)) and not isinstance(v, bool) and v == v and v >= 0


def members(res, inp, cfg):
    """res = Survey calc() result, inp = its input, cfg = {S:{frameSpacing,colSpacingH,colInset,rafterOvh,purlinOvh},
    sec:{pur,raf,col,brc} (fem sections), labels:{pur,raf,col,brc}, fixed, tieFrac, brcFrac}."""
    if not res or res.get("state") != "ok":
        return {"state": "missing", "missing": ["Survey result"]}
    S0 = cfg["S"]
    miss = []
    for k in ("frameSpacing", "colSpacingH", "colInset", "rafterOvh", "purlinOvh"):
        if not _ge0(S0.get(k)):
            miss.append("Layout " + k)
    for k in ("pur", "raf", "col", "brc"):
        if not cfg.get("sec") or not cfg["sec"].get(k):
            miss.append("section: " + k)
    if miss:
        return {"state": "missing", "missing": miss}
    out = {"state": "ok", "tables": [], "warnings": []}
    acc = {}
    order = []
    port = inp["mod"]["port"]
    for tb in res["tables"]:
        if not tb.get("st"):
            continue
        S = {"blocks": [{"name": tb["name"], "rows": tb["rows"], "perRow": tb["perRow"], "low": inp["lowMm"]}],
             "module": {"len": inp["mod"]["l"] * 1000, "wid": inp["mod"]["w"] * 1000,
                        "orient": "portrait" if port else "landscape"},
             "tilt": inp["tilt"], "gap": inp["gapMm"], "frameSpacing": S0["frameSpacing"],
             "colSpacingH": S0["colSpacingH"], "colInset": S0["colInset"], "rafterOvh": S0["rafterOvh"],
             "purlinOvh": S0["purlinOvh"]}
        c = E.geometry(S, 0)
        sec = cfg["sec"]
        P = {"pur": sec["pur"], "raf": sec["raf"], "col": sec["col"], "brc": sec["brc"], "tie": sec["brc"],
             "fixed": bool(cfg.get("fixed")), "tieFrac": cfg.get("tieFrac"), "brcFrac": cfg.get("brcFrac"),
             "s": 1, "dead": 0, "live": 0, "wd": 0, "wu": 0, "wx": 0}
        B = E.build(c, P)
        xm0 = (c["purlinLen"] - c["runLen"]) / 2 / 1000
        ct = c["ct"]
        yOff = S0["rafterOvh"] * ct / 1000
        lvl = tb.get("level") or 0
        st = tb["st"]

        def mp(p, st=st, xm0=xm0, yOff=yOff, lvl=lvl):
            s = st["s0"] + (p["x"] - xm0)
            t = st["t0"] + st["dPlan"] - (p["y"] - yOff)
            en = SV.st_to_en([s, t], res["az"])
            sh = SV.en_to_sheet(en, res["top"])
            return [sh[0], sh[1], lvl + p["z"]]

        lst = []
        for m in B["mem"]:
            role = ROLE[m["kind"]]
            a = mp(m["a"])
            b = mp(m["b"])
            ln = math.sqrt((m["b"]["x"] - m["a"]["x"]) ** 2 + (m["b"]["y"] - m["a"]["y"]) ** 2
                           + (m["b"]["z"] - m["a"]["z"]) ** 2)
            lst.append({"kind": m["kind"], "role": role, "label": m["label"], "piece": m["piece"], "a": a, "b": b,
                        "len": ln})
            s2 = sec[role]
            if role not in acc:
                acc[role] = {"role": role, "name": NAME[role], "section": cfg["labels"][role], "kgm": s2["A"] * RHO,
                             "len": 0.0, "pieces": {}, "seg": 0}
                order.append(role)
            acc[role]["len"] += ln
            acc[role]["seg"] += 1
            acc[role]["pieces"]["%s|%s|%s" % (tb["name"], m["kind"], m["piece"])] = 1
        out["tables"].append({"name": tb["name"], "level": lvl, "part": tb["part"], "members": lst,
                              "geom": {"nRaf": c["nRaf"], "nCol": c["nCol"], "rafterLen": c["rafterLen"],
                                       "purlinLen": c["purlinLen"]}})
        dz = (S0["colInset"] - S0["rafterOvh"]) * c["st"] / 1000
        if dz > 0.02 and not out["warnings"]:
            out["warnings"].append(
                "The analysed columns are measured at the column inset (%s mm from the rafter end), so the rafters sit "
                "about %d cm higher at the module edge than the low-edge height entered in the Survey."
                % (js_str(S0["colInset"]), js_round(dz * 100)))
    rows = []
    for k in order:
        a = acc[k]
        rows.append({"role": a["role"], "name": a["name"], "section": a["section"], "pieces": len(a["pieces"]),
                     "lengthM": a["len"], "kgPerM": a["kgm"], "kg": a["len"] * a["kgm"]})
    tot = sum(r["kg"] for r in rows)
    ln = sum(r["lengthM"] for r in rows)
    out["schedule"] = {"rows": rows, "totalKg": tot, "totalLengthM": ln, "tables": len(out["tables"])}
    return out
