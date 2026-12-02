import 'dart:math';
import 'design.dart';
import 'settings.dart';

class Sun {
  final double alt, az; // radians; az from north, clockwise
  Sun(this.alt, this.az);
}

Sun? sunAt(double latDeg, int dayOfYear, double hour) {
  final phi = latDeg * pi / 180;
  final dec = 23.45 * sin(2 * pi * (284 + dayOfYear) / 365) * pi / 180;
  final h = (hour - 12) * 15 * pi / 180;
  final sa = sin(phi) * sin(dec) + cos(phi) * cos(dec) * cos(h);
  final alt = asin(sa.clamp(-1.0, 1.0));
  if (alt <= 0.05) return null;
  var ca = (sin(dec) - sa * sin(phi)) / (cos(alt) * cos(phi));
  ca = ca.clamp(-1.0, 1.0);
  var az = acos(ca);
  if (h > 0) az = 2 * pi - az;
  return Sun(alt, az);
}

class ShadeDay {
  final String name;
  final List<double> hours; // 8..16
  final List<double> lossPerHour; // 0..1
  final double loss; // weighted by sun height
  ShadeDay(this.name, this.hours, this.lossPerHour, this.loss);
}

class ShadeResult {
  final List<ShadeDay> days;
  final double mean;
  final double facingAz; // degrees from north, direction the modules face (photo top = north)
  ShadeResult(this.days, this.mean, this.facingAz);
}

/// Shadow test for the centre of every module, hour by hour, on three days of the year. Obstacles are boxes; other tables are
/// tilted planes. Photo top is taken as north.
ShadeResult computeShading(DesignData d, Layout L, Settings s, double lat) {
  final t = s.tilt * pi / 180;
  final md = s.landscape ? s.mw : s.ml;
  final mwid = s.landscape ? s.ml : s.mw;
  // module centres in xy with height
  final pts = <List<double>>[];
  for (final tb in L.tables) {
    for (var r = 0; r < tb.rows; r++) {
      final f = (r + 0.5) / tb.rows;
      for (var i = 0; i < tb.n; i++) {
        final u = tb.u + i * (mwid + 0.02) + mwid / 2, v = tb.v + tb.d * f;
        final xy = L.uvToXy(u, v);
        pts.add([xy[0], xy[1], s.h0 + tb.rows * md * sin(t) * f + 0.1]);
      }
    }
  }
  final c = cos(L.theta), sn = sin(L.theta);
  bool underTable(double x, double y, double z, TableP tb) {
    final u = x * c + y * sn, v = -x * sn + y * c;
    if (u < tb.u || u > tb.u + tb.w || v < tb.v || v > tb.v + tb.d) return false;
    final plane = s.h0 + tb.rows * md * sin(t) * (v - tb.v) / tb.d;
    return z < plane + 0.12 && z > plane - 0.25;
  }
  final facing = atan2(sn, -c) ; // module faces -v: (sinθ, -cosθ) in xy, north = -y
  var facingAz = atan2(sn, c) * 180 / pi; // east component sinθ, north component cosθ
  facingAz = (facingAz % 360 + 360) % 360;
  if (facing.isNaN) facingAz = 180;

  final dayDefs = [['21 Dec', 355], ['21 Mar', 80], ['21 Jun', 172]];
  final days = <ShadeDay>[];
  for (final dd in dayDefs) {
    final hours = <double>[], losses = <double>[];
    var wl = 0.0, w = 0.0;
    for (var hr = 8; hr <= 16; hr++) {
      final sun = sunAt(lat, dd[1] as int, hr.toDouble());
      hours.add(hr.toDouble());
      if (sun == null || pts.isEmpty) { losses.add(0); continue; }
      final dx = sin(sun.az) * cos(sun.alt), dy = -cos(sun.az) * cos(sun.alt), dz = sin(sun.alt);
      var shaded = 0;
      for (final p in pts) {
        var hit = false;
        for (var step = 1; step <= 90 && !hit; step++) {
          final k = step * 0.3;
          final x = p[0] + dx * k, y = p[1] + dy * k, z = p[2] + dz * k;
          for (final o in d.obstacles) {
            if (z < o[4] && x > o[0] && x < o[0] + o[2] && y > o[1] && y < o[1] + o[3]) { hit = true; break; }
          }
          if (hit) break;
          for (final tb in L.tables) {
            if (underTable(x, y, z, tb)) { hit = true; break; }
          }
        }
        if (hit) shaded++;
      }
      final frac = shaded / pts.length;
      losses.add(frac);
      final wgt = sin(sun.alt);
      wl += frac * wgt;
      w += wgt;
    }
    days.add(ShadeDay(dd[0] as String, hours, losses, w == 0 ? 0 : wl / w));
  }
  final mean = days.fold(0.0, (a, x) => a + x.loss) / days.length;
  return ShadeResult(days, mean, facingAz);
}

class MemberCheck {
  final String name, section;
  final double zReq, zProv; // cm3
  final String note;
  MemberCheck(this.name, this.section, this.zReq, this.zProv, this.note);
  double get util => zProv <= 0 ? double.infinity : zReq / zProv;
}

/// Section modulus (cm3) read from a label such as "C 100x50x3" (depth x flange x thickness) or "SHS 60x60x3".
double sectionZ(String label) {
  final n = RegExp(r'(\d+(?:\.\d+)?)').allMatches(label).map((m) => double.parse(m.group(1)!)).toList();
  if (n.length < 3) return 0;
  final up = label.toUpperCase();
  if (up.contains('SHS') || up.contains('RHS') || up.contains('BOX')) {
    final b = n[0], h = n[1], t = n[2];
    final i = (b * pow(h, 3) - (b - 2 * t) * pow(h - 2 * t, 3)) / 12; // mm4
    return i / (h / 2) / 1000;
  }
  final h = n[0], b = n[1], t = n[2];
  final i = t * pow(h, 3) / 12 + 2 * b * t * pow(h / 2, 2); // thin-wall channel, mm4
  return i / (h / 2) / 1000;
}

class StructResult {
  final double pressure; // kN/m2
  final List<MemberCheck> members;
  final double uplift; // kN per column
  final double compression;
  StructResult(this.pressure, this.members, this.uplift, this.compression);
}

/// First-pass wind check on the typical table: simply supported rafter and purlin under net wind pressure, with the member
/// section modulus compared with what the section label provides. Indicative only.
StructResult checkStructure(Layout L, Settings s) {
  final pw = 0.6 * s.wind * s.wind * s.cp / 1000; // kN/m2
  final dead = 0.15; // kN/m2 modules and light steel
  final md = s.landscape ? s.mw : s.ml;
  final slope = (L.tables.isEmpty ? s.rows : L.tables.first.rows) * md;
  final fb = 0.66 * s.fy; // MPa allowable bending
  // rafter: span = slope length, load per metre = pressure x column spacing
  final wr = pw * s.colSpacing; // kN/m
  final mr = wr * slope * slope / 8; // kNm
  final zr = mr * 1e6 / fb / 1000; // cm3
  // purlin: span = column spacing, tributary width = slope / (purlins-1)
  final np = max(2, (L.tables.isEmpty ? s.rows : L.tables.first.rows) + 1);
  final wp = pw * slope / (np - 1);
  final mp = wp * s.colSpacing * s.colSpacing / 8;
  final zp = mp * 1e6 / fb / 1000;
  final uplift = max(0.0, (pw - dead) * slope * s.colSpacing / 2);
  final comp = (pw + dead) * slope * s.colSpacing / 2;
  return StructResult(pw, [
    MemberCheck('Rafter', s.rafterSec, zr, sectionZ(s.rafterSec), 'span ${slope.toStringAsFixed(2)} m, ${wr.toStringAsFixed(2)} kN/m'),
    MemberCheck('Purlin', s.purlinSec, zp, sectionZ(s.purlinSec), 'span ${s.colSpacing.toStringAsFixed(1)} m, ${wp.toStringAsFixed(2)} kN/m'),
  ], uplift, comp);
}
