"""EPC thin-wall (slender) rectangular hollow sections: effective-width section properties.

Port of epc-thin.js. Method: Winter effective width as written in EN 1993-1-5
(rho = (lp - 0.055(3+psi))/lp^2, lp = (b/t)/(28.4 eps sqrt(k))), the same physical
method that IS 801 uses for cold-formed steel; coefficients differ slightly, so a
structural engineer confirms against IS 801.
Units: mm, MPa. Corner radii Ro = 2t, Ri = t (flat width = b - 4t).
"""
import math


def rho(lp, psi):
    lim = 0.5 + math.sqrt(0.085 - 0.055 * psi)
    if lp <= lim:
        return 1.0
    return min(1.0, (lp - 0.055 * (3 + psi)) / (lp * lp))


def ks(psi):
    if psi >= 1:
        return 4.0
    if psi > 0:
        return 8.2 / (1.05 + psi)
    if psi > -1:
        return 7.81 - 6.29 * psi + 9.78 * psi * psi
    return 5.98 * (1 - psi) ** 2


def lam(bp, t, fy, k):
    return (bp / t) / (28.4 * math.sqrt(235 / fy) * math.sqrt(k))


def _rr(B, H, Rc):
    """Area and second moment of a rectangle with rounded corners of radius Rc."""
    As = Rc * Rc * (1 - math.pi / 4)
    Ics = Rc ** 4 * (1 / 3 - math.pi / 16)
    yo = H / 2 - Rc
    Isp = yo * yo * As + 2 * yo * (Rc ** 3 / 6) + Ics
    return {"A": B * H - 4 * As, "I": B * H ** 3 / 12 - 4 * Isp}


def gross(B, H, t):
    """Exact area and second moment about mid-depth (axis parallel to B)."""
    o = _rr(B, H, 2 * t)
    i = _rr(B - 2 * t, H - 2 * t, t)
    return {"A": o["A"] - i["A"], "I": o["I"] - i["I"]}


def rect(B, H, t, fy):
    """B = width of the compression flange, H = depth, t = wall; bending about the axis parallel to B."""
    if not (B > 0 and H > 0 and t > 0 and fy > 0) or 2 * t >= min(B, H):
        return None
    ro = 2 * t
    bpf = B - 2 * ro
    hpw = H - 2 * ro
    g = gross(B, H, t)
    out = {"A": g["A"], "I": g["I"], "Wg": g["I"] / (H / 2), "bpf": bpf, "hpw": hpw, "Ag": g["A"]}
    # uniform compression (stub column): four flat elements, k = 4, psi = 1
    rB = rho(lam(bpf, t, fy, 4), 1)
    rH = rho(lam(hpw, t, fy, 4), 1)
    out["Ac"] = g["A"] - 2 * t * ((1 - rB) * bpf + (1 - rH) * hpw)
    # bending: compression flange psi = 1, web with stress gradient from the effective neutral axis
    rf = rho(lam(bpf, t, fy, 4), 1)
    yc = H / 2
    rw = 1.0
    psi = -1.0
    Ae = g["A"]
    Ie = g["I"]
    it = 0
    for it in range(200):
        yt = yc - ro
        yb = H - yc - ro
        removed = []  # [area, y from top fibre, own inertia]
        rfRem = (1 - rf) * bpf
        if rfRem > 0:
            removed.append((t * rfRem, t / 2, rfRem * t ** 3 / 12))
        if yt > 0:
            psi = -yb / yt
            if psi > 1:
                psi = 1.0
            hc = hpw / (1 - psi)
            if hc > hpw:
                hc = hpw
            kk = ks(psi)
            rw = rho(lam(hpw, t, fy, kk), psi)
            beff = rw * hc
            rem = hc - beff
            if rem > 0:
                ys = ro + 0.4 * beff + rem / 2
                removed.append((t * rem, ys, t * rem ** 3 / 12))
                removed.append((t * rem, ys, t * rem ** 3 / 12))
        a = s = i2 = 0.0
        for q in removed:
            a += q[0]
            s += q[0] * q[1]
            i2 += q[0] * q[1] * q[1] + q[2]
        A2 = g["A"] - a
        S2 = g["A"] * H / 2 - s
        y2 = S2 / A2
        It = g["I"] + g["A"] * H / 2 * H / 2 - i2
        Ina = It - A2 * y2 * y2
        d = abs(y2 - yc)
        yc = y2
        Ae = A2
        Ie = Ina
        if d < 1e-9:
            break
    else:
        it = 200
    out.update({"Ab": Ae, "Ib": Ie, "W": Ie / max(yc, H - yc), "yc": yc, "rf": rf, "rw": rw, "psi": psi})
    out["iters"] = it
    out["reduced"] = bool(rB < 1 or rH < 1 or rf < 1 or rw < 1)
    eps = math.sqrt(250 / fy)
    out["tooThin"] = max(bpf, hpw) / t > 500            # flat width ratio limit for stiffened elements
    out["shearBuckling"] = hpw / t > 67 * eps          # IS 800 cl. 8.4.2: web shear buckling not covered
    return out
