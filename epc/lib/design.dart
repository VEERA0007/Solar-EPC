import 'dart:math';
import 'settings.dart';

/// Everything the user draws or types for one site. Metres, measured from the top left of the photo (y points down).
class DesignData {
  String photo = '';
  double imgW = 1000, imgH = 700; // pixels of the base image
  double mPerPx = 0.02;
  bool scaled = false;
  List<List<double>> roof = []; // [x, y] metres
  List<List<double>> obstacles = []; // [x, y, w, h, height] metres

  Map<String, dynamic> toJson() => {
        'photo': photo, 'imgW': imgW, 'imgH': imgH, 'mPerPx': mPerPx, 'scaled': scaled, 'roof': roof, 'obstacles': obstacles,
      };
  static DesignData fromJson(Map<String, dynamic> j) {
    final d = DesignData();
    d.photo = (j['photo'] ?? '') as String;
    d.imgW = ((j['imgW'] ?? 1000) as num).toDouble();
    d.imgH = ((j['imgH'] ?? 700) as num).toDouble();
    d.mPerPx = ((j['mPerPx'] ?? 0.02) as num).toDouble();
    d.scaled = (j['scaled'] ?? false) as bool;
    d.roof = ((j['roof'] ?? []) as List).map((e) => (e as List).map((x) => (x as num).toDouble()).toList()).toList();
    d.obstacles = ((j['obstacles'] ?? []) as List).map((e) => (e as List).map((x) => (x as num).toDouble()).toList()).toList();
    return d;
  }
}

class TableP {
  final double u, v, w, d; // footprint in the roof frame
  final int n, rows;
  TableP(this.u, this.v, this.w, this.d, this.n, this.rows);
}

class BomLine {
  final String key, name, unit, spec;
  final double qty;
  BomLine(this.key, this.name, this.qty, this.unit, [this.spec = '']);
}

class Layout {
  double theta = 0;
  List<TableP> tables = [];
  int modules = 0;
  double kwp = 0;
  double minU = 0, maxU = 0, minV = 0, maxV = 0;
  int columnsPerTable(TableP t, Settings s) => max(2, (t.w / s.colSpacing).ceil() + 1);
  double slope(Settings s) => s.landscape ? s.mw : s.ml; // module depth along the slope
  double rise(TableP t, Settings s) => t.rows * slope(s) * sin(s.tilt * pi / 180);

  List<double> uvToXy(double u, double v) => [u * cos(theta) - v * sin(theta), u * sin(theta) + v * cos(theta)];

  // ---- structure counts ----
  int get tableCount => tables.length;
  int rafters(Settings s) => tables.fold(0, (a, t) => a + columnsPerTable(t, s));
  int columns(Settings s) => rafters(s) * 2;
  int purlinsPerTable(TableP t) => max(2, t.rows + 1);
  int purlins() => tables.fold(0, (a, t) => a + purlinsPerTable(t));
  double purlinMetres() => tables.fold(0.0, (a, t) => a + purlinsPerTable(t) * (t.w + 0.2));
  double rafterLen(TableP t, Settings s) => t.rows * slope(s) + 0.2;
  double rafterMetres(Settings s) => tables.fold(0.0, (a, t) => a + columnsPerTable(t, s) * rafterLen(t, s));
  double columnMetres(Settings s) =>
      tables.fold(0.0, (a, t) => a + columnsPerTable(t, s) * ((s.h0) + (s.h0 + rise(t, s))));
}

bool _inside(List<List<double>> p, double x, double y) {
  var c = false;
  for (var i = 0, j = p.length - 1; i < p.length; j = i++) {
    final xi = p[i][0], yi = p[i][1], xj = p[j][0], yj = p[j][1];
    if (((yi > y) != (yj > y)) && (x < (xj - xi) * (y - yi) / (yj - yi) + xi)) c = !c;
  }
  return c;
}

double _distSeg(double px, double py, List<double> a, List<double> b) {
  final dx = b[0] - a[0], dy = b[1] - a[1];
  final l2 = dx * dx + dy * dy;
  var t = l2 == 0 ? 0.0 : ((px - a[0]) * dx + (py - a[1]) * dy) / l2;
  t = t.clamp(0.0, 1.0);
  return sqrt(pow(px - (a[0] + t * dx), 2) + pow(py - (a[1] + t * dy), 2));
}

bool _ok(List<List<double>> poly, double x, double y, double margin) {
  if (!_inside(poly, x, y)) return false;
  for (var i = 0; i < poly.length; i++) {
    if (_distSeg(x, y, poly[i], poly[(i + 1) % poly.length]) < margin - 1e-9) return false;
  }
  return true;
}

/// Places tables of modules inside the roof outline, away from edges and obstacles, with row spacing that clears the shadow
/// of the row in front at the design sun height.
Layout computeLayout(DesignData d, Settings s) {
  final L = Layout();
  if (d.roof.length < 3) return L;
  // roof frame follows the longest edge
  var best = 0.0;
  for (var i = 0; i < d.roof.length; i++) {
    final a = d.roof[i], b = d.roof[(i + 1) % d.roof.length];
    final len = sqrt(pow(b[0] - a[0], 2) + pow(b[1] - a[1], 2));
    if (len > best) {
      best = len;
      L.theta = atan2(b[1] - a[1], b[0] - a[0]);
    }
  }
  final c = cos(L.theta), sn = sin(L.theta);
  List<double> toUv(double x, double y) => [x * c + y * sn, -x * sn + y * c];
  final poly = d.roof.map((p) => toUv(p[0], p[1])).toList();
  L.minU = poly.map((p) => p[0]).reduce(min);
  L.maxU = poly.map((p) => p[0]).reduce(max);
  L.minV = poly.map((p) => p[1]).reduce(min);
  L.maxV = poly.map((p) => p[1]).reduce(max);

  final obs = <List<double>>[]; // uv boxes inflated by clearance: [u0, v0, u1, v1]
  for (final o in d.obstacles) {
    final cs = [toUv(o[0], o[1]), toUv(o[0] + o[2], o[1]), toUv(o[0] + o[2], o[1] + o[3]), toUv(o[0], o[1] + o[3])];
    obs.add([
      cs.map((p) => p[0]).reduce(min) - s.clear, cs.map((p) => p[1]).reduce(min) - s.clear,
      cs.map((p) => p[0]).reduce(max) + s.clear, cs.map((p) => p[1]).reduce(max) + s.clear,
    ]);
  }

  final mWidth = s.landscape ? s.ml : s.mw;
  final mDepth = s.landscape ? s.mw : s.ml;
  final t = s.tilt * pi / 180;
  final dh = s.rows * mDepth * cos(t);
  final shadow = s.rows * mDepth * sin(t) / tan(max(5.0, s.sunAlt) * pi / 180);
  final pitch = dh + shadow;

  bool fits(double u, double v, double w) {
    for (final p in [[u, v], [u + w, v], [u, v + dh], [u + w, v + dh], [u + w / 2, v], [u + w / 2, v + dh]]) {
      if (!_ok(poly, p[0], p[1], s.edge)) return false;
    }
    for (final o in obs) {
      if (u < o[2] && u + w > o[0] && v < o[3] && v + dh > o[1]) return false;
    }
    return true;
  }

  var v = L.minV + s.edge;
  var guard = 0;
  while (v + dh <= L.maxV - s.edge + 1e-9 && guard++ < 400) {
    var u = L.minU + s.edge;
    var g2 = 0;
    while (u < L.maxU && g2++ < 2000) {
      var placed = false;
      for (var n = s.maxPerTable; n >= 1; n--) {
        final w = n * mWidth + (n - 1) * 0.02;
        if (fits(u, v, w)) {
          L.tables.add(TableP(u, v, w, dh, n, s.rows));
          L.modules += n * s.rows;
          u += w + 0.3;
          placed = true;
          break;
        }
      }
      if (!placed) u += 0.1;
    }
    v += pitch;
  }
  L.kwp = L.modules * s.wp / 1000.0;
  return L;
}

List<BomLine> buildBom(Layout L, Settings s) {
  final raf = L.rafters(s), col = L.columns(s), pur = L.purlins();
  final base = s.base ? col : 0;
  // DC cable: each table to an inverter placed at the middle of the front edge of the layout
  double dc = 0;
  if (L.tables.isNotEmpty) {
    final iu = (L.minU + L.maxU) / 2, iv = L.minV;
    for (final t in L.tables) {
      dc += ((t.u + t.w / 2 - iu).abs() + (t.v - iv).abs() + 3) * 2;
    }
  }
  final strings = (L.modules / max(1, s.perString)).ceil();
  final bolts = raf * 4 + raf * L.purlinsPerTableAvg() * 2;
  final earth = L.tables.fold(0.0, (a, t) => a + t.w + 1);
  return [
    BomLine('modules', 'Solar modules', L.modules.toDouble(), 'nos', '${s.wp.toStringAsFixed(0)} Wp'),
    BomLine('rafters', 'Rafters', raf.toDouble(), 'nos', '${s.rafterSec}, ${L.tables.isEmpty ? 0 : L.rafterLen(L.tables.first, s).toStringAsFixed(2)} m each'),
    BomLine('purlins', 'Purlins', pur.toDouble(), 'nos', '${s.purlinSec}, ${L.purlinMetres().toStringAsFixed(0)} m in all'),
    BomLine('columns', 'Columns', col.toDouble(), 'nos', '${s.colSec}, ${L.columnMetres(s).toStringAsFixed(0)} m in all'),
    BomLine('base', 'Base plates', base.toDouble(), 'nos', s.base ? 'one under every column' : 'not required'),
    BomLine('anchors', 'Anchor bolts', (base * 4).toDouble(), 'nos', 'M12 chemical anchors'),
    BomLine('bolts', 'Structure bolts, nuts, washers', bolts.toDouble(), 'sets', 'M12 galvanised'),
    BomLine('clamps', 'Module clamps', (L.modules * 4).toDouble(), 'nos', 'mid and end clamps'),
    BomLine('braces', 'Diagonal braces', (L.tableCount * 2).toDouble(), 'nos', 'angle 40x40x4'),
    BomLine('dc', 'DC cable', dc.ceilToDouble(), 'm', '4 sq mm, $strings string${strings == 1 ? '' : 's'}'),
    BomLine('ac', 'AC cable', s.acRun, 'm', 'inverter to meter'),
    BomLine('earth', 'Earthing strip', earth.ceilToDouble(), 'm', 'GI strip along the tables'),
    BomLine('inverter', 'Inverter', L.kwp > 0 ? 1.0 : 0.0, 'nos', '${max(1, (L.kwp / 1.15).ceil())} kW'),
    BomLine('pits', 'Earthing pits and lightning arrester', L.kwp > 0 ? 3.0 : 0.0, 'sets', '2 earthing, 1 LA'),
  ];
}

extension on Layout {
  double purlinsPerTableAvg() => tables.isEmpty ? 0 : purlins() / tables.length;
}

/// A DXF drawing (plan view) with layers for roof, obstacles, modules, rafters, purlins and columns. Opens in AutoCAD and others.
String buildDxf(DesignData d, Layout L, Settings s) {
  final b = StringBuffer('0\nSECTION\n2\nENTITIES\n');
  void line(String layer, double x1, double y1, double x2, double y2) {
    b.write('0\nLINE\n8\n$layer\n10\n${x1.toStringAsFixed(4)}\n20\n${(-y1).toStringAsFixed(4)}\n30\n0\n11\n${x2.toStringAsFixed(4)}\n21\n${(-y2).toStringAsFixed(4)}\n31\n0\n');
  }
  void loop(String layer, List<List<double>> pts) {
    for (var i = 0; i < pts.length; i++) {
      final a = pts[i], c = pts[(i + 1) % pts.length];
      line(layer, a[0], a[1], c[0], c[1]);
    }
  }
  loop('ROOF', d.roof);
  for (final o in d.obstacles) {
    loop('OBSTACLE', [[o[0], o[1]], [o[0] + o[2], o[1]], [o[0] + o[2], o[1] + o[3]], [o[0], o[1] + o[3]]]);
  }
  final mw = s.landscape ? s.ml : s.mw;
  for (final t in L.tables) {
    for (var r = 0; r < t.rows; r++) {
      for (var k = 0; k < t.n; k++) {
        final u0 = t.u + k * (mw + 0.02), v0 = t.v + r * (t.d / t.rows);
        final pts = [[u0, v0], [u0 + mw, v0], [u0 + mw, v0 + t.d / t.rows], [u0, v0 + t.d / t.rows]].map((p) => L.uvToXy(p[0], p[1])).toList();
        loop('MODULES', pts);
      }
    }
    final nc = L.columnsPerTable(t, s);
    for (var i = 0; i < nc; i++) {
      final u = t.u + 0.15 + (t.w - 0.3) * i / (nc - 1);
      final f = L.uvToXy(u, t.v), r = L.uvToXy(u, t.v + t.d);
      line('RAFTERS', f[0], f[1], r[0], r[1]);
      for (final v in [t.v, t.v + t.d]) {
        final p = L.uvToXy(u, v);
        loop('COLUMNS', [[p[0] - 0.05, p[1] - 0.05], [p[0] + 0.05, p[1] - 0.05], [p[0] + 0.05, p[1] + 0.05], [p[0] - 0.05, p[1] + 0.05]]);
      }
    }
    for (var k = 0; k < L.purlinsPerTable(t); k++) {
      final v = t.v + t.d * k / (L.purlinsPerTable(t) - 1);
      final a = L.uvToXy(t.u - 0.1, v), c = L.uvToXy(t.u + t.w + 0.1, v);
      line('PURLINS', a[0], a[1], c[0], c[1]);
    }
  }
  b.write('0\nENDSEC\n0\nEOF\n');
  return b.toString();
}
