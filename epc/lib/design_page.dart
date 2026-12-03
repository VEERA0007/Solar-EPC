import 'dart:convert';
import 'dart:math';
import 'dart:typed_data';
import 'dart:ui' as ui;
import 'package:flutter/material.dart';
import 'package:image_picker/image_picker.dart';
import 'package:share_plus/share_plus.dart';
import 'design.dart';
import 'main.dart';
import 'settings.dart';
import 'models.dart';

class DesignTab extends StatefulWidget {
  final Project p;
  final VoidCallback onMaterials;
  const DesignTab(this.p, {super.key, required this.onMaterials});
  @override
  State<DesignTab> createState() => _DesignTabState();
}

class _DesignTabState extends State<DesignTab> {
  ui.Image? img;
  String loaded = '';
  int view = 0; // 0 plan, 1 3D
  int tool = 1; // 0 scale, 1 roof, 2 obstacle
  final List<Offset> scalePts = [];
  Offset? corner;
  double yaw = 0.6, pitch = 0.9, zoom = 1, zoom0 = 1;
  bool showStructure = true, showPanels = true;

  Project get p => widget.p;
  DesignData get d => p.design;

  @override
  void initState() {
    super.initState();
    tool = d.photo.isNotEmpty && !d.scaled ? 0 : 1;
    _load();
  }

  Future<void> _load() async {
    if (d.photo.isEmpty || d.photo == loaded) return;
    try {
      final bytes = await XFile(d.photo).readAsBytes();
      final image = await decodeImageFromList(bytes);
      loaded = d.photo;
      d.imgW = image.width.toDouble();
      d.imgH = image.height.toDouble();
      if (mounted) setState(() => img = image);
    } catch (_) {}
  }

  Future<double?> _ask(String title, String label, String initial) async {
    final c = TextEditingController(text: initial);
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(title),
        content: TextField(controller: c, keyboardType: const TextInputType.numberWithOptions(decimal: true), autofocus: true, decoration: InputDecoration(labelText: label)),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Cancel')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('OK')),
        ],
      ),
    );
    return ok == true ? double.tryParse(c.text) : null;
  }

  Future<void> _tap(Offset px) async {
    if (tool == 0) {
      scalePts.add(px);
      if (scalePts.length == 2) {
        final dist = (scalePts[0] - scalePts[1]).distance;
        final real = await _ask('Real length', 'Distance between the two points (m)', '');
        if (real != null && real > 0 && dist > 1) {
          d.mPerPx = real / dist;
          d.scaled = true;
          d.roof = [];
          d.obstacles = [];
          tool = 1;
          store.save();
        }
        scalePts.clear();
      }
    } else if (tool == 1) {
      d.roof.add([px.dx * d.mPerPx, px.dy * d.mPerPx]);
      store.save();
    } else {
      if (corner == null) {
        corner = px;
      } else {
        final a = corner!;
        corner = null;
        final h = await _ask('Obstacle height', 'Height above the roof (m)', '1.5');
        if (h != null) {
          d.obstacles.add([min(a.dx, px.dx) * d.mPerPx, min(a.dy, px.dy) * d.mPerPx, (a.dx - px.dx).abs() * d.mPerPx, (a.dy - px.dy).abs() * d.mPerPx, h]);
          store.save();
        }
      }
    }
    if (mounted) setState(() {});
  }

  Future<void> _roofBySize() async {
    final w = await _ask('Roof length', 'Length (m)', '');
    if (w == null || w <= 0) return;
    final h = await _ask('Roof width', 'Width (m)', '');
    if (h == null || h <= 0) return;
    final ox = max(0.0, (d.imgW * d.mPerPx - w) / 2), oy = max(0.0, (d.imgH * d.mPerPx - h) / 2);
    d.roof = [[ox, oy], [ox + w, oy], [ox + w, oy + h], [ox, oy + h]];
    store.save();
    setState(() {});
  }

  Future<void> _dxf(Layout L) async {
    final txt = buildDxf(d, L, store.settings);
    final name = '${p.name.replaceAll(RegExp(r'[^A-Za-z0-9]+'), '_')}_plan.dxf';
    await Share.shareXFiles([XFile.fromData(Uint8List.fromList(utf8.encode(txt)), mimeType: 'application/dxf', name: name)], fileNameOverrides: [name]);
  }

  @override
  Widget build(BuildContext context) {
    _load();
    final s = store.settings;
    final L = computeLayout(d, s);
    final cs = Theme.of(context).colorScheme;
    return Column(children: [
      Padding(
        padding: const EdgeInsets.fromLTRB(12, 8, 12, 0),
        child: Row(children: [
          Expanded(
            child: SegmentedButton<int>(
              segments: const [ButtonSegment(value: 0, label: Text('Plan'), icon: Icon(Icons.map_outlined)), ButtonSegment(value: 1, label: Text('3D'), icon: Icon(Icons.view_in_ar))],
              selected: {view},
              onSelectionChanged: (v) => setState(() => view = v.first),
            ),
          ),
          const SizedBox(width: 8),
          IconButton.filledTonal(onPressed: L.modules == 0 ? null : () => _dxf(L), icon: const Icon(Icons.download), tooltip: 'Export DXF for AutoCAD'),
        ]),
      ),
      if (view == 0) _tools(L),
      if (view == 1)
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 12),
          child: Wrap(spacing: 8, children: [
            FilterChip(label: const Text('Panels'), selected: showPanels, onSelected: (v) => setState(() => showPanels = v)),
            FilterChip(label: const Text('Structure'), selected: showStructure, onSelected: (v) => setState(() => showStructure = v)),
            const Padding(padding: EdgeInsets.only(top: 8), child: Text('Drag to turn, pinch to zoom')),
          ]),
        ),
      Expanded(
        child: Container(
          margin: const EdgeInsets.all(12),
          decoration: BoxDecoration(border: Border.all(color: cs.outlineVariant), borderRadius: BorderRadius.circular(12)),
          clipBehavior: Clip.antiAlias,
          child: view == 0 ? _plan(L) : _threeD(L),
        ),
      ),
      Padding(
        padding: const EdgeInsets.fromLTRB(12, 0, 12, 10),
        child: Row(children: [
          Expanded(
            child: Text(
              d.roof.length < 3 ? 'Mark the roof corners to get the layout.' : '${L.modules} modules  ·  ${L.kwp.toStringAsFixed(2)} kWp  ·  ${L.tableCount} tables  ·  ${L.rafters(s)} rafters',
              style: Theme.of(context).textTheme.titleSmall,
            ),
          ),
          FilledButton(onPressed: L.modules == 0 ? null : widget.onMaterials, child: const Text('Materials')),
        ]),
      ),
    ]);
  }

  Widget _tools(Layout L) {
    final hasPhoto = d.photo.isNotEmpty;
    return Padding(
      padding: const EdgeInsets.fromLTRB(12, 4, 12, 0),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Wrap(spacing: 8, children: [
          if (hasPhoto) ChoiceChip(label: Text(d.scaled ? 'Scale ✓' : '1  Scale'), selected: tool == 0, onSelected: (_) => setState(() { tool = 0; scalePts.clear(); })),
          ChoiceChip(label: Text('${hasPhoto ? '2' : '1'}  Roof'), selected: tool == 1, onSelected: (_) => setState(() => tool = 1)),
          ChoiceChip(label: Text('${hasPhoto ? '3' : '2'}  Obstacles'), selected: tool == 2, onSelected: (_) => setState(() { tool = 2; corner = null; })),
        ]),
        Wrap(spacing: 4, children: [
          TextButton.icon(onPressed: _roofBySize, icon: const Icon(Icons.crop_square), label: const Text('Roof by size')),
          TextButton.icon(
            onPressed: () {
              setState(() {
                if (tool == 2 && d.obstacles.isNotEmpty) {
                  d.obstacles.removeLast();
                } else if (d.roof.isNotEmpty) {
                  d.roof.removeLast();
                }
                store.save();
              });
            },
            icon: const Icon(Icons.undo),
            label: const Text('Undo'),
          ),
          TextButton.icon(onPressed: () => setState(() { d.roof = []; d.obstacles = []; store.save(); }), icon: const Icon(Icons.delete_outline), label: const Text('Clear')),
        ]),
        Text(
          tool == 0 ? 'Tap both ends of something you know the length of.' : tool == 1 ? 'Tap each roof corner in order.' : 'Tap two opposite corners of a tank, stair room or parapet.',
          style: Theme.of(context).textTheme.bodySmall,
        ),
      ]),
    );
  }

  Widget _plan(Layout L) {
    return LayoutBuilder(builder: (c, box) {
      final ar = d.imgW / d.imgH;
      var w = box.maxWidth, h = w / ar;
      if (h > box.maxHeight) { h = box.maxHeight; w = h * ar; }
      final k = w / d.imgW;
      return InteractiveViewer(
        maxScale: 6,
        child: Center(
          child: SizedBox(
            width: w, height: h,
            child: GestureDetector(
              onTapUp: (t) => _tap(t.localPosition / k),
              child: CustomPaint(painter: PlanPainter(d.photo.isEmpty ? null : img, d, L, store.settings, k, scalePts, corner, Theme.of(context).colorScheme.primary)),
            ),
          ),
        ),
      );
    });
  }

  Widget _threeD(Layout L) {
    if (d.roof.length < 3) return const Center(child: Text('Draw the roof first.'));
    return GestureDetector(
      onScaleStart: (_) => zoom0 = zoom,
      onScaleUpdate: (u) => setState(() {
        yaw += u.focalPointDelta.dx * 0.01;
        pitch = (pitch - u.focalPointDelta.dy * 0.008).clamp(0.15, 1.5);
        zoom = (zoom0 * u.scale).clamp(0.4, 5.0);
      }),
      child: CustomPaint(size: Size.infinite, painter: Painter3D(d, L, store.settings, yaw, pitch, zoom, showPanels, showStructure, Theme.of(context).brightness == Brightness.dark)),
    );
  }
}

class PlanPainter extends CustomPainter {
  final ui.Image? img;
  final DesignData d;
  final Layout L;
  final Settings s;
  final double k;
  final List<Offset> scalePts;
  final Offset? corner;
  final Color accent;
  PlanPainter(this.img, this.d, this.L, this.s, this.k, this.scalePts, this.corner, this.accent);

  Offset m(double x, double y) => Offset(x / d.mPerPx * k, y / d.mPerPx * k);

  @override
  void paint(Canvas canvas, Size size) {
    if (img != null) {
      canvas.drawImageRect(img!, Rect.fromLTWH(0, 0, d.imgW, d.imgH), Rect.fromLTWH(0, 0, size.width, size.height), Paint());
    } else {
      canvas.drawRect(Offset.zero & size, Paint()..color = const Color(0xFFF4F6F8));
      final g = Paint()..color = const Color(0x22000000)..strokeWidth = 1;
      final step = 1 / d.mPerPx * k;
      if (step > 6) {
        for (var x = 0.0; x < size.width; x += step) { canvas.drawLine(Offset(x, 0), Offset(x, size.height), g); }
        for (var y = 0.0; y < size.height; y += step) { canvas.drawLine(Offset(0, y), Offset(size.width, y), g); }
      }
    }
    if (d.roof.isNotEmpty) {
      final path = Path()..moveTo(m(d.roof[0][0], d.roof[0][1]).dx, m(d.roof[0][0], d.roof[0][1]).dy);
      for (final r in d.roof.skip(1)) { final o = m(r[0], r[1]); path.lineTo(o.dx, o.dy); }
      if (d.roof.length >= 3) {
        path.close();
        canvas.drawPath(path, Paint()..color = const Color(0x33FFB020));
      }
      canvas.drawPath(path, Paint()..color = const Color(0xFFFF8F00)..style = PaintingStyle.stroke..strokeWidth = 2.5);
      for (final r in d.roof) { canvas.drawCircle(m(r[0], r[1]), 5, Paint()..color = const Color(0xFFFF8F00)); }
    }
    for (final o in d.obstacles) {
      final r = Rect.fromPoints(m(o[0], o[1]), m(o[0] + o[2], o[1] + o[3]));
      canvas.drawRect(r, Paint()..color = const Color(0x88D32F2F));
      canvas.drawRect(r, Paint()..color = const Color(0xFFD32F2F)..style = PaintingStyle.stroke..strokeWidth = 2);
    }
    final mw = s.landscape ? s.ml : s.mw;
    final fill = Paint()..color = const Color(0xCC1565C0);
    final edge = Paint()..color = Colors.white..style = PaintingStyle.stroke..strokeWidth = 1;
    for (final t in L.tables) {
      for (var r = 0; r < t.rows; r++) {
        for (var i = 0; i < t.n; i++) {
          final u0 = t.u + i * (mw + 0.02), v0 = t.v + r * (t.d / t.rows);
          final pts = [[u0, v0], [u0 + mw, v0], [u0 + mw, v0 + t.d / t.rows], [u0, v0 + t.d / t.rows]].map((q) { final xy = L.uvToXy(q[0], q[1]); return m(xy[0], xy[1]); }).toList();
          final path = Path()..addPolygon(pts, true);
          canvas.drawPath(path, fill);
          canvas.drawPath(path, edge);
        }
      }
    }
    final red = Paint()..color = Colors.redAccent..strokeWidth = 3;
    for (final p in scalePts) { canvas.drawCircle(p * k, 6, red); }
    if (scalePts.length == 2) canvas.drawLine(scalePts[0] * k, scalePts[1] * k, red);
    if (corner != null) canvas.drawCircle(corner! * k, 6, Paint()..color = const Color(0xFFD32F2F));
  }

  @override
  bool shouldRepaint(covariant PlanPainter o) => true;
}

class Painter3D extends CustomPainter {
  final DesignData d;
  final Layout L;
  final Settings s;
  final double yaw, pitch, zoom;
  final bool panels, structure, dark;
  Painter3D(this.d, this.L, this.s, this.yaw, this.pitch, this.zoom, this.panels, this.structure, this.dark);

  @override
  void paint(Canvas canvas, Size size) {
    final xs = d.roof.map((e) => e[0]), ys = d.roof.map((e) => e[1]);
    final cx = (xs.reduce(min) + xs.reduce(max)) / 2, cy = (ys.reduce(min) + ys.reduce(max)) / 2;
    final ext = max(max(xs.reduce(max) - xs.reduce(min), ys.reduce(max) - ys.reduce(min)), 4.0);
    final sc = min(size.width, size.height) * 0.85 / ext * zoom;
    double dep(double x, double y, double z) {
      final dx = x - cx, dy = y - cy;
      final ry = dx * sin(yaw) + dy * cos(yaw);
      return ry * cos(pitch) + z * sin(pitch);
    }
    Offset P(double x, double y, double z) {
      final dx = x - cx, dy = y - cy;
      final rx = dx * cos(yaw) - dy * sin(yaw), ry = dx * sin(yaw) + dy * cos(yaw);
      return Offset(size.width / 2 + rx * sc, size.height / 2 + (ry * sin(pitch) - z * cos(pitch)) * sc);
    }
    final items = <MapEntry<double, void Function()>>[];

    // roof slab
    final slab = Path()..addPolygon(d.roof.map((e) => P(e[0], e[1], 0)).toList(), true);
    canvas.drawPath(slab, Paint()..color = dark ? const Color(0xFF3B4250) : const Color(0xFFCFD4DA));
    canvas.drawPath(slab, Paint()..color = const Color(0xFFFF8F00)..style = PaintingStyle.stroke..strokeWidth = 2);

    // obstacles as boxes
    for (final o in d.obstacles) {
      final x0 = o[0], y0 = o[1], x1 = o[0] + o[2], y1 = o[1] + o[3], h = o[4];
      items.add(MapEntry(dep((x0 + x1) / 2, (y0 + y1) / 2, h / 2), () {
        void face(List<List<double>> pts, Color c) {
          final path = Path()..addPolygon(pts.map((q) => P(q[0], q[1], q[2])).toList(), true);
          canvas.drawPath(path, Paint()..color = c);
          canvas.drawPath(path, Paint()..color = Colors.black26..style = PaintingStyle.stroke);
        }
        face([[x0, y0, 0], [x1, y0, 0], [x1, y0, h], [x0, y0, h]], const Color(0xFFB71C1C));
        face([[x1, y0, 0], [x1, y1, 0], [x1, y1, h], [x1, y0, h]], const Color(0xFFC62828));
        face([[x1, y1, 0], [x0, y1, 0], [x0, y1, h], [x1, y1, h]], const Color(0xFFB71C1C));
        face([[x0, y1, 0], [x0, y0, 0], [x0, y0, h], [x0, y1, h]], const Color(0xFFC62828));
        face([[x0, y0, h], [x1, y0, h], [x1, y1, h], [x0, y1, h]], const Color(0xFFE57373));
      }));
    }

    final t = s.tilt * pi / 180;
    final md = s.landscape ? s.mw : s.ml;
    final mwid = s.landscape ? s.ml : s.mw;
    for (final tb in L.tables) {
      final cxy = L.uvToXy(tb.u + tb.w / 2, tb.v + tb.d / 2);
      items.add(MapEntry(dep(cxy[0], cxy[1], s.h0 + 0.5), () {
        List<double> w(double u, double v, double z) { final xy = L.uvToXy(u, v); return [xy[0], xy[1], z]; }
        Offset q(List<double> a) => P(a[0], a[1], a[2]);
        final rise = tb.rows * md * sin(t);
        if (structure) {
          final line = Paint()..color = const Color(0xFF8E9AAF)..strokeWidth = 2;
          final raf = Paint()..color = const Color(0xFFFFB020)..strokeWidth = 2.5;
          final nc = L.columnsPerTable(tb, s);
          for (var i = 0; i < nc; i++) {
            final u = tb.u + 0.15 + (tb.w - 0.3) * i / (nc - 1);
            canvas.drawLine(q(w(u, tb.v, 0)), q(w(u, tb.v, s.h0)), line);
            canvas.drawLine(q(w(u, tb.v + tb.d, 0)), q(w(u, tb.v + tb.d, s.h0 + rise)), line);
            canvas.drawLine(q(w(u, tb.v, s.h0)), q(w(u, tb.v + tb.d, s.h0 + rise)), raf);
            canvas.drawCircle(q(w(u, tb.v, 0)), 2.5, Paint()..color = Colors.black54);
            canvas.drawCircle(q(w(u, tb.v + tb.d, 0)), 2.5, Paint()..color = Colors.black54);
          }
          final np = L.purlinsPerTable(tb);
          for (var k = 0; k < np; k++) {
            final f = k / (np - 1);
            canvas.drawLine(q(w(tb.u - 0.1, tb.v + tb.d * f, s.h0 + rise * f)), q(w(tb.u + tb.w + 0.1, tb.v + tb.d * f, s.h0 + rise * f)), Paint()..color = const Color(0xFF26A69A)..strokeWidth = 2);
          }
        }
        if (panels) {
          for (var r = 0; r < tb.rows; r++) {
            final f0 = r / tb.rows, f1 = (r + 1) / tb.rows;
            for (var i = 0; i < tb.n; i++) {
              final u0 = tb.u + i * (mwid + 0.02), u1 = u0 + mwid;
              final path = Path()..addPolygon([
                q(w(u0, tb.v + tb.d * f0, s.h0 + rise * f0 + 0.08)), q(w(u1, tb.v + tb.d * f0, s.h0 + rise * f0 + 0.08)),
                q(w(u1, tb.v + tb.d * f1, s.h0 + rise * f1 + 0.08)), q(w(u0, tb.v + tb.d * f1, s.h0 + rise * f1 + 0.08)),
              ], true);
              canvas.drawPath(path, Paint()..color = const Color(0xEE1E3A8A));
              canvas.drawPath(path, Paint()..color = Colors.white70..style = PaintingStyle.stroke..strokeWidth = 0.8);
            }
          }
        }
      }));
    }
    items.sort((a, b) => a.key.compareTo(b.key));
    for (final i in items) { i.value(); }
  }

  @override
  bool shouldRepaint(covariant Painter3D o) => true;
}
