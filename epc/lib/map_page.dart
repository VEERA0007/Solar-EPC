import 'dart:convert';
import 'dart:math';
import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:geolocator/geolocator.dart';
import 'package:http/http.dart' as http;
import 'package:latlong2/latlong.dart';
import 'design.dart';
import 'main.dart';
import 'models.dart';

class Building {
  final List<LatLng> ring;
  final Map<String, dynamic> tags;
  Building(this.ring, this.tags);

  LatLng get centre {
    var la = 0.0, lo = 0.0;
    for (final p in ring) { la += p.latitude; lo += p.longitude; }
    return LatLng(la / ring.length, lo / ring.length);
  }

  bool contains(LatLng p) {
    var c = false;
    for (var i = 0, j = ring.length - 1; i < ring.length; j = i++) {
      final a = ring[i], b = ring[j];
      if (((a.latitude > p.latitude) != (b.latitude > p.latitude)) &&
          (p.longitude < (b.longitude - a.longitude) * (p.latitude - a.latitude) / (b.latitude - a.latitude) + a.longitude)) {
        c = !c;
      }
    }
    return c;
  }

  double get height {
    final h = double.tryParse((tags['height'] ?? '').toString().replaceAll(RegExp(r'[^0-9.]'), ''));
    if (h != null && h > 0) return h;
    final l = double.tryParse((tags['building:levels'] ?? '').toString());
    if (l != null && l > 0) return l * 3 + 1;
    return 6;
  }
}

/// Real satellite imagery (Esri World Imagery) you can zoom right in on. Buildings around the point come from OpenStreetMap;
/// tap one to use it as the roof, or draw the roof corner by corner. The buildings next to it become shade obstacles.
class MapPage extends StatefulWidget {
  final Project project;
  const MapPage({super.key, required this.project});
  @override
  State<MapPage> createState() => _MapPageState();
}

class _MapPageState extends State<MapPage> {
  final controller = MapController();
  final search = TextEditingController();
  List<Building> buildings = [];
  int selected = -1;
  final List<LatLng> drawn = [];
  bool drawing = false;
  bool loading = false;
  String msg = 'Search an address, or move the map to the site, then tap Find buildings.';
  late LatLng start;

  Project get p => widget.project;

  @override
  void initState() {
    super.initState();
    start = p.lat != null ? LatLng(p.lat!, p.lon!) : const LatLng(17.385, 78.4867);
  }

  Future<void> _myLocation() async {
    try {
      var perm = await Geolocator.checkPermission();
      if (perm == LocationPermission.denied) perm = await Geolocator.requestPermission();
      if (perm == LocationPermission.denied || perm == LocationPermission.deniedForever) {
        setState(() => msg = 'Location is off for this app. Allow it in the phone settings, or search an address.');
        return;
      }
      final pos = await Geolocator.getCurrentPosition();
      controller.move(LatLng(pos.latitude, pos.longitude), 19);
    } catch (_) {
      setState(() => msg = 'Could not read your location. Search an address instead.');
    }
  }

  Future<void> _search() async {
    final q = search.text.trim();
    if (q.isEmpty) return;
    setState(() { loading = true; msg = 'Searching…'; });
    try {
      final r = await http.get(
        Uri.parse('https://nominatim.openstreetmap.org/search?format=json&limit=1&q=${Uri.encodeQueryComponent(q)}'),
        headers: {'User-Agent': 'SolarFrameEPC/0.1'},
      ).timeout(const Duration(seconds: 20));
      final list = jsonDecode(r.body) as List;
      if (list.isEmpty) {
        setState(() { loading = false; msg = 'No place found for that search.'; });
        return;
      }
      final m = list.first as Map;
      controller.move(LatLng(double.parse(m['lat'].toString()), double.parse(m['lon'].toString())), 19);
      setState(() { loading = false; msg = 'Zoom in on the roof, then tap Find buildings.'; });
    } catch (_) {
      setState(() { loading = false; msg = 'Search needs the internet. Try again.'; });
    }
  }

  Future<void> _find() async {
    final c = controller.camera.center;
    setState(() { loading = true; msg = 'Looking for buildings…'; selected = -1; });
    try {
      final q = '[out:json][timeout:25];way["building"](around:120,${c.latitude},${c.longitude});out geom tags;';
      final r = await http
          .post(Uri.parse('https://overpass-api.de/api/interpreter'), body: {'data': q}, headers: {'User-Agent': 'SolarFrameEPC/0.1'})
          .timeout(const Duration(seconds: 35));
      final els = (jsonDecode(r.body)['elements'] as List?) ?? [];
      final out = <Building>[];
      for (final e in els) {
        final m = e as Map;
        final g = m['geometry'] as List?;
        if (g == null || g.length < 4) continue;
        final ring = g.map((x) => LatLng((x['lat'] as num).toDouble(), (x['lon'] as num).toDouble())).toList();
        if (ring.first.latitude == ring.last.latitude && ring.first.longitude == ring.last.longitude) ring.removeLast();
        out.add(Building(ring, Map<String, dynamic>.from((m['tags'] ?? {}) as Map)));
      }
      setState(() {
        buildings = out;
        loading = false;
        msg = out.isEmpty ? 'No mapped buildings here. Use Draw roof and tap the corners on the image.' : '${out.length} buildings found. Tap your building.';
      });
    } catch (_) {
      setState(() { loading = false; msg = 'Could not load buildings (needs the internet). You can still draw the roof by hand.'; });
    }
  }

  void _tap(LatLng pt) {
    if (drawing) {
      setState(() => drawn.add(pt));
      return;
    }
    for (var i = 0; i < buildings.length; i++) {
      if (buildings[i].contains(pt)) {
        setState(() { selected = i; msg = 'Building selected. Tap Use as roof.'; });
        return;
      }
    }
    setState(() { selected = -1; });
  }

  List<double> _xy(LatLng p0, double lat0, double lon0) =>
      [(p0.longitude - lon0) * 111320 * cos(lat0 * pi / 180), -(p0.latitude - lat0) * 110540];

  void _apply(List<LatLng> ring, int selfIndex) {
    var lat0 = 0.0, lon0 = 0.0;
    for (final q in ring) { lat0 += q.latitude; lon0 += q.longitude; }
    lat0 /= ring.length;
    lon0 /= ring.length;
    final roof = ring.map((q) => _xy(q, lat0, lon0)).toList();
    final obs = <List<double>>[];
    for (var i = 0; i < buildings.length; i++) {
      if (i == selfIndex) continue;
      final b = buildings[i];
      final c = _xy(b.centre, lat0, lon0);
      final dist = sqrt(c[0] * c[0] + c[1] * c[1]);
      if (dist < 3 || dist > 45) continue;
      final pts = b.ring.map((q) => _xy(q, lat0, lon0)).toList();
      final x0 = pts.map((e) => e[0]).reduce(min), x1 = pts.map((e) => e[0]).reduce(max);
      final y0 = pts.map((e) => e[1]).reduce(min), y1 = pts.map((e) => e[1]).reduce(max);
      obs.add([x0, y0, x1 - x0, y1 - y0, b.height]);
    }
    final xs = [...roof.map((e) => e[0]), ...obs.expand((o) => [o[0], o[0] + o[2]])];
    final ys = [...roof.map((e) => e[1]), ...obs.expand((o) => [o[1], o[1] + o[3]])];
    final minX = xs.reduce(min), maxX = xs.reduce(max), minY = ys.reduce(min), maxY = ys.reduce(max);
    final mpp = max(0.02, max((maxX - minX) / (1000 * 0.8), (maxY - minY) / (700 * 0.8)));
    final ox = 1000 * mpp / 2 - (minX + maxX) / 2, oy = 700 * mpp / 2 - (minY + maxY) / 2;
    final d = DesignData()
      ..imgW = 1000
      ..imgH = 700
      ..mPerPx = mpp
      ..scaled = true
      ..roof = roof.map((e) => [e[0] + ox, e[1] + oy]).toList()
      ..obstacles = obs.map((o) => [o[0] + ox, o[1] + oy, o[2], o[3], o[4]]).toList();
    p.design = d;
    p.lat = lat0;
    p.lon = lon0;
    store.save();
    Navigator.pop(context, true);
  }

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    final canUse = drawing ? drawn.length >= 3 : selected >= 0;
    return Scaffold(
      appBar: AppBar(title: const Text('Site map')),
      body: Column(children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(8, 8, 8, 4),
          child: Row(children: [
            Expanded(
              child: TextField(
                controller: search,
                textInputAction: TextInputAction.search,
                onSubmitted: (_) => _search(),
                decoration: InputDecoration(
                  hintText: 'Search address or place', isDense: true, border: const OutlineInputBorder(),
                  suffixIcon: IconButton(icon: const Icon(Icons.search), onPressed: _search),
                ),
              ),
            ),
            IconButton.filledTonal(onPressed: _myLocation, icon: const Icon(Icons.my_location), tooltip: 'My location'),
          ]),
        ),
        Expanded(
          child: Stack(children: [
            FlutterMap(
              mapController: controller,
              options: MapOptions(
                initialCenter: start,
                initialZoom: p.lat != null ? 19 : 12,
                maxZoom: 22,
                minZoom: 3,
                onTap: (tp, ll) => _tap(ll),
              ),
              children: [
                TileLayer(
                  urlTemplate: 'https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}',
                  userAgentPackageName: 'com.solarframe.epc',
                  maxNativeZoom: 19,
                  maxZoom: 22,
                ),
                PolygonLayer(polygons: [
                  for (var i = 0; i < buildings.length; i++)
                    Polygon(
                      points: buildings[i].ring,
                      color: i == selected ? const Color(0x66FFB020) : const Color(0x2200E5FF),
                      borderColor: i == selected ? const Color(0xFFFFB020) : const Color(0xCC00E5FF),
                      borderStrokeWidth: i == selected ? 3 : 1.5,
                    ),
                  if (drawn.length >= 2)
                    Polygon(points: drawn, color: const Color(0x55FFB020), borderColor: const Color(0xFFFF8F00), borderStrokeWidth: 3),
                ]),
                MarkerLayer(markers: [
                  for (final q in drawn)
                    Marker(point: q, width: 14, height: 14, child: Container(decoration: BoxDecoration(color: const Color(0xFFFF8F00), shape: BoxShape.circle, border: Border.all(color: Colors.white, width: 2)))),
                ]),
                const RichAttributionWidget(attributions: [TextSourceAttribution('Imagery © Esri, Maxar, Earthstar Geographics · Buildings © OpenStreetMap contributors')]),
              ],
            ),
            if (loading) const Positioned(top: 0, left: 0, right: 0, child: LinearProgressIndicator()),
          ]),
        ),
        Container(
          color: cs.surface,
          padding: const EdgeInsets.fromLTRB(12, 8, 12, 12),
          child: SafeArea(
            top: false,
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(msg, style: Theme.of(context).textTheme.bodySmall),
              const SizedBox(height: 8),
              Wrap(spacing: 8, runSpacing: 4, children: [
                FilledButton.tonalIcon(onPressed: loading ? null : _find, icon: const Icon(Icons.domain), label: const Text('Find buildings')),
                OutlinedButton.icon(
                  onPressed: () => setState(() { drawing = !drawing; if (drawing) { selected = -1; msg = 'Tap each roof corner on the image.'; } }),
                  icon: Icon(drawing ? Icons.touch_app : Icons.draw),
                  label: Text(drawing ? 'Drawing…' : 'Draw roof'),
                ),
                if (drawing && drawn.isNotEmpty) TextButton(onPressed: () => setState(drawn.removeLast), child: const Text('Undo')),
                FilledButton.icon(
                  onPressed: canUse ? () => drawing ? _apply(List<LatLng>.from(drawn), -1) : _apply(buildings[selected].ring, selected) : null,
                  icon: const Icon(Icons.check),
                  label: const Text('Use as roof'),
                ),
              ]),
            ]),
          ),
        ),
      ]),
    );
  }
}
