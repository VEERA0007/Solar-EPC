"""EPC structural analysis engine: 3D frame / truss finite-element solver.

Port of epc-fem.js (direct stiffness, Euler-Bernoulli beams).
Units: kN, m, kN/m2.  Global axes: X and Y horizontal, Z up.
"""
import math
import numpy as np

E_STEEL = 2.0e8
G_STEEL = 7.6923e7
GAMMA_STEEL = 78.5   # kN/m3
E = E_STEEL
G = G_STEEL
GAMMA = GAMMA_STEEL


# ---------- sections (SI units m) ----------
def _rr(B, H, Rc):
    As = Rc * Rc * (1 - math.pi / 4)
    Ics = Rc ** 4 * (1 / 3 - math.pi / 16)
    yo = H / 2 - Rc
    Isp = yo * yo * As + 2 * yo * (Rc ** 3 / 6) + Ics
    return B * H - 4 * As, B * H ** 3 / 12 - 4 * Isp


def rhs(b, h, t):
    """b = width (local y), h = depth (local z); Ro = 2t, Ri = t."""
    if not (b > 0 and h > 0 and t > 0) or 2 * t >= min(b, h):
        return None

    def integ(B, H):
        oA, oI = _rr(B, H, 2 * t)
        iA, iI = _rr(B - 2 * t, H - 2 * t, t)
        return oA - iA, oI - iI

    aA, aI = integ(b, h)
    cA, cI = integ(h, b)
    bm, hm = b - t, h - t
    J = 4 * bm * bm * hm * hm * t / (2 * (bm + hm))   # closed thin-walled box
    return {"type": "RHS", "A": aA, "Iy": aI, "Iz": cI, "J": J,
            "Zy": aI / (h / 2), "Zz": cI / (b / 2),
            "Av": aA * h / (b + h), "Avz": aA * b / (b + h),
            "b": b, "h": h, "t": t,
            "ry": math.sqrt(aI / aA), "rz": math.sqrt(cI / aA)}


def chs(D, t):
    if not (D > 0 and t > 0) or 2 * t >= D:
        return None
    d = D - 2 * t
    A = math.pi / 4 * (D * D - d * d)
    I = math.pi / 64 * (D ** 4 - d ** 4)
    Z = I / (D / 2)
    av = 2 * A / math.pi
    return {"type": "CHS", "A": A, "Iy": I, "Iz": I, "J": 2 * I, "Zy": Z, "Zz": Z,
            "Av": av, "Avz": av, "b": D, "h": D, "t": t,
            "ry": math.sqrt(I / A), "rz": math.sqrt(I / A)}


# ---------- linear algebra: banded Cholesky ----------
def band_solve(n, bw, Lb, rhs_list):
    """Solve K x = b for several right-hand sides.

    Lb is an (n, bw+1) array holding the lower band of K: Lb[i, j-i+bw] = K[i, j].
    It is overwritten with the Cholesky factor. Returns {'x': [arrays]} or
    {'error': True, 'dof': i, 'pivot': s} when a pivot is not positive.
    """
    for i in range(n):
        j0 = max(0, i - bw)
        for j in range(j0, i + 1):
            k0 = max(0, i - bw, j - bw)
            s = Lb[i, j - i + bw]
            if j > k0:
                s -= np.dot(Lb[i, k0 - i + bw:j - i + bw], Lb[j, k0 - j + bw:bw])
            if i == j:
                if not (s > 1e-14):
                    return {"error": True, "dof": i, "pivot": float(s)}
                Lb[i, bw] = math.sqrt(s)
            else:
                Lb[i, j - i + bw] = s / Lb[j, bw]
    out = []
    for b in rhs_list:
        y = np.zeros(n)
        x = np.zeros(n)
        for i in range(n):
            k0 = max(0, i - bw)
            s = b[i]
            if i > k0:
                s -= np.dot(Lb[i, k0 - i + bw:bw], y[k0:i])
            y[i] = s / Lb[i, bw]
        for i in range(n - 1, -1, -1):
            k1 = min(n - 1, i + bw)
            s = y[i]
            if k1 > i:
                # L[k][i] for k in i+1..k1 lives at Lb[k, i-k+bw]
                ks = np.arange(i + 1, k1 + 1)
                s -= np.dot(Lb[ks, i - ks + bw], x[i + 1:k1 + 1])
            x[i] = s / Lb[i, bw]
        out.append(x)
    return {"x": out}


# ---------- geometry ----------
def _cross(a, b):
    return np.array([a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]])


def _norm(a):
    return a / math.sqrt(float(np.dot(a, a)))


def axes(p, q, rollDeg=0):
    """Rows of R are local x', y', z' in global coordinates."""
    d = np.array([q[0] - p[0], q[1] - p[1], q[2] - p[2]], dtype=float)
    L = math.sqrt(float(np.dot(d, d)))
    ex = d / L
    ref = np.array([1.0, 0, 0]) if abs(ex[2]) > 0.999 else np.array([0, 0, 1.0])
    ey = _norm(_cross(ref, ex))
    ez = _cross(ex, ey)
    if rollDeg:
        c = math.cos(rollDeg * math.pi / 180)
        s = math.sin(rollDeg * math.pi / 180)
        ey, ez = c * ey + s * ez, -s * ey + c * ez
    return {"L": L, "R": np.array([ex, ey, ez])}


def local_k(m, L):
    """12x12 local stiffness."""
    s = m["sec"]
    Em = m.get("E") or E_STEEL
    Gm = m.get("G") or G_STEEL
    K = np.zeros((12, 12))
    ea = Em * s["A"] / L
    K[0, 0] = K[6, 6] = ea
    K[0, 6] = K[6, 0] = -ea
    if m.get("type") == "truss":
        return K
    gj = Gm * s["J"] / L
    K[3, 3] = K[9, 9] = gj
    K[3, 9] = K[9, 3] = -gj
    a = Em * s["Iz"] / L ** 3          # bending in x-y plane: dofs 1,5,7,11
    idx = [1, 5, 7, 11]
    M = np.array([[12, 6 * L, -12, 6 * L], [6 * L, 4 * L * L, -6 * L, 2 * L * L],
                  [-12, -6 * L, 12, -6 * L], [6 * L, 2 * L * L, -6 * L, 4 * L * L]])
    K[np.ix_(idx, idx)] += a * M
    b = Em * s["Iy"] / L ** 3          # bending in x-z plane: dofs 2,4,8,10
    idz = [2, 4, 8, 10]
    N = np.array([[12, -6 * L, -12, -6 * L], [-6 * L, 4 * L * L, 6 * L, 2 * L * L],
                  [-12, 6 * L, 12, 6 * L], [-6 * L, 2 * L * L, 6 * L, 4 * L * L]])
    K[np.ix_(idz, idz)] += b * N
    return K


def add_kg(K, mtype, P, L):
    """Geometric stiffness (P-delta) added in place to the local matrix for axial force P
    (tension positive, kN). Consistent cubic form; torsional term ignored.
    Truss: transverse terms P/L only."""
    if mtype == "truss":
        t = P / L
        K[1, 1] += t; K[7, 7] += t; K[1, 7] -= t; K[7, 1] -= t
        K[2, 2] += t; K[8, 8] += t; K[2, 8] -= t; K[8, 2] -= t
        return
    c = P / (30 * L)
    M = [[36, 3 * L, -36, 3 * L], [3 * L, 4 * L * L, -3 * L, -L * L],
         [-36, -3 * L, 36, -3 * L], [3 * L, -L * L, -3 * L, 4 * L * L]]
    ixy = [1, 5, 7, 11]
    ixz = [2, 4, 8, 10]
    for i in range(4):
        for j in range(4):
            K[ixy[i], ixy[j]] += c * M[i][j]
            sg = -1 if ((i in (1, 3)) != (j in (1, 3))) else 1   # w-theta_y coupling has the opposite sign
            K[ixz[i], ixz[j]] += c * M[i][j] * sg


def _t12(R):
    T = np.zeros((12, 12))
    for b in range(4):
        T[3 * b:3 * b + 3, 3 * b:3 * b + 3] = R
    return T


def _eq_load(wl, L, truss):
    """Equivalent nodal loads (local) for a UDL wl=[wx,wy,wz]."""
    f = np.zeros(12)
    f[0] = f[6] = wl[0] * L / 2
    if truss:
        return f
    f[1] = f[7] = wl[1] * L / 2
    f[5] = wl[1] * L * L / 12
    f[11] = -wl[1] * L * L / 12
    f[2] = f[8] = wl[2] * L / 2
    f[4] = -wl[2] * L * L / 12
    f[10] = wl[2] * L * L / 12
    return f


def _get(d, k):
    """Look up k in a JSON-style dict/list whose keys may be ints or strings."""
    if d is None:
        return None
    if isinstance(d, (list, tuple)):
        return d[k] if isinstance(k, int) and 0 <= k < len(d) else None
    if k in d:
        return d[k]
    return d.get(str(k))


def solve(model):
    """Solve a 3D frame model.

    model: {nodes:[[x,y,z]], members:[{a,b,type:'beam'|'truss',sec,roll}],
            supports:{node:[ux,uy,uz,rx,ry,rz] 1=fixed},
            cases:{name:{nodal:{node:[Fx,Fy,Fz,Mx,My,Mz]}, udl:{member:[wx,wy,wz]} (global), selfweight:bool}}}
    Returns a result dict, or {'error': message}.
    """
    nodes = model["nodes"]
    nn = len(nodes)
    nd = 6 * nn
    kgN = model.get("kgN")
    mem = []
    for mi, m in enumerate(model["members"]):
        ax = axes(nodes[m["a"]], nodes[m["b"]], m.get("roll") or 0)
        if not ax["L"] > 1e-9:
            raise ValueError("Zero-length member")
        Kl = local_k(m, ax["L"])
        T = _t12(ax["R"])
        kg = _get(kgN, mi) if kgN is not None else None
        if kg is not None:
            add_kg(Kl, m.get("type"), kg, ax["L"])
        mem.append({"m": m, "L": ax["L"], "R": ax["R"], "T": T, "Kl": Kl})

    supports = {int(k): v for k, v in (model.get("supports") or {}).items()}
    fixed = np.zeros(nd, dtype=bool)
    for n, flags in supports.items():
        for d, f in enumerate(flags):
            if f:
                fixed[6 * n + d] = True
    dmap = -np.ones(nd, dtype=int)
    nf = 0
    for i in range(nd):
        if not fixed[i]:
            dmap[i] = nf
            nf += 1
    if nf == 0:
        return {"error": "No free degrees of freedom"}

    bw = 0
    for e in mem:
        d = [dmap[6 * n + q] for n in (e["m"]["a"], e["m"]["b"]) for q in range(6) if dmap[6 * n + q] >= 0]
        if d:
            bw = max(bw, max(d) - min(d))
    Kb = np.zeros((nf, bw + 1))
    for e in mem:
        Kg = e["T"].T @ e["Kl"] @ e["T"]
        dof = [6 * n + q for n in (e["m"]["a"], e["m"]["b"]) for q in range(6)]
        e["dof"] = dof
        g = [int(dmap[x]) for x in dof]
        for r in range(12):
            gr = g[r]
            if gr < 0:
                continue
            for c in range(12):
                gc = g[c]
                if gc < 0 or gc > gr:
                    continue
                Kb[gr, gc - gr + bw] += Kg[r, c]

    names = list(model["cases"].keys())
    F = []
    feqs = []
    for nm in names:
        c = model["cases"][nm]
        f = np.zeros(nf)
        eq = []
        for n, vals in (c.get("nodal") or {}).items():
            for d, v in enumerate(vals):
                g = dmap[6 * int(n) + d]
                if g >= 0:
                    f[g] += v
        udl = c.get("udl") or {}
        for mi, e in enumerate(mem):
            wg = [0.0, 0.0, 0.0]
            u = _get(udl, mi)
            if u:
                wg = [u[0], u[1], u[2]]
            if c.get("selfweight"):
                wg[2] -= e["m"]["sec"]["A"] * GAMMA_STEEL
            wl = e["R"] @ np.array(wg)
            fl = _eq_load(wl, e["L"], e["m"].get("type") == "truss")
            eq.append({"wl": [float(x) for x in wl], "fl": fl})
            gv = e["T"].T @ fl
            for r in range(12):
                g2 = dmap[e["dof"][r]]
                if g2 >= 0:
                    f[g2] += gv[r]
        F.append(f)
        feqs.append(eq)

    sol = band_solve(nf, bw, Kb, F)
    if sol.get("error"):
        dof_idx = -1
        for i in range(nd):
            if dmap[i] == sol["dof"]:
                dof_idx = i
                break
        node = dof_idx // 6
        dn = ["ux", "uy", "uz", "rx", "ry", "rz"][dof_idx % 6]
        return {"error": "Structure is unstable (mechanism) near node %d, %s. Add bracing or fix the base." % (node + 1, dn),
                "node": node}

    res = {"cases": {}, "mem": [{"L": e["L"], "R": e["R"].tolist()} for e in mem], "nodes": nodes, "model": model}
    for ci, nm in enumerate(names):
        U = np.zeros(nd)
        for i in range(nd):
            if dmap[i] >= 0:
                U[i] = sol["x"][ci][dmap[i]]
        end = []
        react = np.zeros(nd)
        for mi, e in enumerate(mem):
            ul = e["T"] @ U[e["dof"]]
            fl = e["Kl"] @ ul - feqs[ci][mi]["fl"]
            end.append({"u": ul.tolist(), "f": fl.tolist(), "wl": feqs[ci][mi]["wl"]})
            gv2 = e["T"].T @ fl
            for r in range(12):
                react[e["dof"][r]] += gv2[r]
        rea = {}
        nodal = model["cases"][nm].get("nodal") or {}
        nodal = {int(k): v for k, v in nodal.items()}
        for n, flags in supports.items():
            v = []
            for d in range(6):
                val = react[6 * n + d] if flags[d] else 0.0
                cn = nodal.get(n)
                if cn is not None and flags[d]:
                    val -= cn[d]
                v.append(float(val))
            rea[str(n)] = v
        disp = [[float(U[6 * i + d]) for d in range(6)] for i in range(nn)]
        res["cases"][nm] = {"disp": disp, "end": end, "reactions": rea}
    return res


def combine(res, combo):
    """Linear combination of load cases: combo = {name: factor}."""
    names = list(combo.keys())
    first = res["cases"][names[0]]
    out = {"disp": [], "end": [], "reactions": {}}
    for i in range(len(res["nodes"])):
        d = [0.0] * 6
        for n in names:
            for j in range(6):
                d[j] += combo[n] * res["cases"][n]["disp"][i][j]
        out["disp"].append(d)
    for mi in range(len(first["end"])):
        u = [0.0] * 12
        f = [0.0] * 12
        wl = [0.0] * 3
        for n in names:
            q = res["cases"][n]["end"][mi]
            for j in range(12):
                u[j] += combo[n] * q["u"][j]
                f[j] += combo[n] * q["f"][j]
            for j in range(3):
                wl[j] += combo[n] * q["wl"][j]
        out["end"].append({"u": u, "f": f, "wl": wl})
    for n in first["reactions"].keys():
        v = [0.0] * 6
        for c in names:
            for j in range(6):
                v[j] += combo[c] * res["cases"][c]["reactions"][n][j]
        out["reactions"][n] = v
    return out


def solve_second(model, factors, o=None):
    """Second-order (P-delta) solution of one load combination.

    The combined load is solved repeatedly with the member axial forces of the previous
    pass in the geometric stiffness until forces change by less than 0.1 %.
    Returns {res, cres, iters, N, converged} or {error, unstable}.
    """
    o = o or {}
    names = list(factors.keys())
    cm = {"nodes": model["nodes"], "members": model["members"], "supports": model.get("supports"),
          "cases": {"C": {"nodal": {}, "udl": {}, "selfweight": False}}}
    C = cm["cases"]["C"]
    selfw = False
    for n in names:
        c = model["cases"].get(n)
        f = factors[n]
        if not c:
            continue
        for k, vals in (c.get("nodal") or {}).items():
            a = C["nodal"].setdefault(k, [0.0] * 6)
            for d, v in enumerate(vals):
                a[d] += f * v
        for k, vals in (c.get("udl") or {}).items():
            a = C["udl"].setdefault(k, [0.0] * 3)
            for d, v in enumerate(vals):
                a[d] += f * v
        if c.get("selfweight"):
            selfw = True
    if selfw:
        return {"error": "Second-order solution does not support the selfweight flag; add self weight as a member load"}

    def axial(end, memL):
        """Mean axial force per member, tension +, kN."""
        return [-(e["f"][0] + 0.5 * e["wl"][0] * memL[mi]["L"]) for mi, e in enumerate(end)]

    mx = o.get("maxIter") or 15
    if o.get("first") and o.get("memL"):
        N = axial(o["first"]["end"], o["memL"])
        res = None
    else:
        res = solve(cm)
        if res.get("error"):
            return {"error": res["error"]}
        N = axial(res["cases"]["C"]["end"], res["mem"])
    it = 0
    for it in range(1, mx + 1):
        cm["kgN"] = N
        res = solve(cm)
        if res.get("error"):
            return {"error": "Second-order analysis unstable: the loads reach the elastic buckling load of the frame "
                             "(K + Kg is not positive definite).", "unstable": True}
        N2 = axial(res["cases"]["C"]["end"], res["mem"])
        dm = 0.0
        nm = 1.0
        for i, v in enumerate(N2):
            dm = max(dm, abs(v - N[i]))
            nm = max(nm, abs(v))
        N = N2
        if dm <= 1e-3 * nm + 1e-9:
            break
    else:
        it = mx + 1
    return {"res": res, "cres": combine(res, {"C": 1}), "iters": it, "N": N, "converged": it <= mx}


def stations(res, cres, mi, nst, sec=None):
    """Internal forces and relative deflection along member mi at nst+1 stations."""
    L = res["mem"][mi]["L"]
    e = cres["end"][mi]
    f = e["f"]
    wl = e["wl"]
    u = e["u"]
    out = []
    for k in range(nst + 1):
        x = L * k / nst
        xi = x / L
        N = -(f[0] + wl[0] * x)
        Vy = -(f[1] + wl[1] * x)
        Vz = -(f[2] + wl[2] * x)
        T = -f[3]
        Mz = -f[5] + x * f[1] + wl[1] * x * x / 2
        My = -f[4] - x * f[2] - wl[2] * x * x / 2
        h1 = 1 - 3 * xi ** 2 + 2 * xi ** 3
        h2 = L * (xi - 2 * xi ** 2 + xi ** 3)
        h3 = 3 * xi ** 2 - 2 * xi ** 3
        h4 = L * (-xi ** 2 + xi ** 3)
        v = h1 * u[1] + h2 * u[5] + h3 * u[7] + h4 * u[11]
        w = h1 * u[2] + h2 * (-u[4]) + h3 * u[8] + h4 * (-u[10])
        dv = v - (u[1] * (1 - xi) + u[7] * xi)
        dw = w - (u[2] * (1 - xi) + u[8] * xi)
        if sec and e.get("sectionKnown") is not False and sec["Iz"] > 0 and sec["Iy"] > 0:
            dv += wl[1] * x * x * (L - x) ** 2 / (24 * E_STEEL * sec["Iz"])
            dw += wl[2] * x * x * (L - x) ** 2 / (24 * E_STEEL * sec["Iy"])
        out.append({"x": x, "N": N, "Vy": Vy, "Vz": Vz, "T": T, "Mz": Mz, "My": My, "dv": dv, "dw": dw})
    return out
