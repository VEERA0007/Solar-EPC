import 'dart:io';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:geolocator/geolocator.dart';
import 'package:image_picker/image_picker.dart';
import 'package:path_provider/path_provider.dart';
import 'main.dart';
import 'design.dart';
import 'map_page.dart';
import 'models.dart';

Future<String> keepFile(XFile f) async {
  if (kIsWeb) return f.path;
  try {
    final dir = Directory('${(await getApplicationDocumentsDirectory()).path}/site');
    await dir.create(recursive: true);
    final name = '${DateTime.now().microsecondsSinceEpoch}_${f.name}';
    final out = await File(f.path).copy('${dir.path}/$name');
    return out.path;
  } catch (_) {
    return f.path;
  }
}

class SiteTab extends StatelessWidget {
  final Project p;
  final VoidCallback onDesign;
  const SiteTab(this.p, {super.key, required this.onDesign});

  Future<void> _add(BuildContext context, ImageSource src, bool video) async {
    try {
      final picker = ImagePicker();
      final f = video ? await picker.pickVideo(source: src) : await picker.pickImage(source: src, maxWidth: 2200);
      if (f == null) return;
      p.photos.add(SitePhoto(await keepFile(f), video: video));
      store.save();
    } catch (_) {}
  }

  Future<void> _locate() async {
    try {
      var perm = await Geolocator.checkPermission();
      if (perm == LocationPermission.denied) perm = await Geolocator.requestPermission();
      if (perm == LocationPermission.denied || perm == LocationPermission.deniedForever) return;
      final pos = await Geolocator.getCurrentPosition();
      p.lat = pos.latitude;
      p.lon = pos.longitude;
      store.save();
    } catch (_) {}
  }

  @override
  Widget build(BuildContext context) {
    final t = Theme.of(context).textTheme;
    return ListView(padding: const EdgeInsets.all(12), children: [
      Card(
        child: ListTile(
          leading: const Icon(Icons.place),
          title: Text(p.lat == null ? 'Pin the site' : '${p.lat!.toStringAsFixed(5)}, ${p.lon!.toStringAsFixed(5)}'),
          subtitle: Text(p.address.isEmpty ? 'Stand on the roof or at the site and tap Pin' : p.address),
          trailing: FilledButton.tonal(onPressed: _locate, child: Text(p.lat == null ? 'Pin' : 'Update')),
        ),
      ),
      Card(
        color: Theme.of(context).colorScheme.primaryContainer,
        child: ListTile(
          leading: const Icon(Icons.satellite_alt),
          title: const Text('Find the roof on the satellite map'),
          subtitle: const Text('Zoom in, pick the building, and its outline and the buildings around it become the design.'),
          trailing: const Icon(Icons.chevron_right),
          onTap: () async {
            final done = await Navigator.of(context).push<bool>(MaterialPageRoute(builder: (_) => MapPage(project: p)));
            if (done == true) onDesign();
          },
        ),
      ),
      Card(
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text('Photos and videos', style: t.titleMedium),
            const SizedBox(height: 2),
            Text('Take a clear photo of the roof from above or from the front. Use one as the base of the design.', style: t.bodySmall),
            const SizedBox(height: 10),
            Wrap(spacing: 8, runSpacing: 8, children: [
              FilledButton.icon(onPressed: () => _add(context, ImageSource.camera, false), icon: const Icon(Icons.photo_camera), label: const Text('Camera')),
              OutlinedButton.icon(onPressed: () => _add(context, ImageSource.gallery, false), icon: const Icon(Icons.photo_library), label: const Text('Gallery')),
              OutlinedButton.icon(onPressed: () => _add(context, ImageSource.camera, true), icon: const Icon(Icons.videocam), label: const Text('Video')),
            ]),
            const SizedBox(height: 12),
            if (p.photos.isEmpty) const Text('Nothing added yet.'),
            GridView.count(
              crossAxisCount: 3, shrinkWrap: true, physics: const NeverScrollableScrollPhysics(), mainAxisSpacing: 8, crossAxisSpacing: 8,
              children: [for (final ph in p.photos) _Tile(p, ph, onDesign)],
            ),
          ]),
        ),
      ),
    ]);
  }
}

class _Tile extends StatelessWidget {
  final Project p;
  final SitePhoto ph;
  final VoidCallback onDesign;
  const _Tile(this.p, this.ph, this.onDesign);

  @override
  Widget build(BuildContext context) {
    final base = p.design.photo == ph.path;
    return InkWell(
      onTap: () => _menu(context),
      child: ClipRRect(
        borderRadius: BorderRadius.circular(10),
        child: Stack(fit: StackFit.expand, children: [
          if (ph.video || kIsWeb)
            ColoredBox(color: Theme.of(context).colorScheme.surfaceContainerHighest, child: Icon(ph.video ? Icons.play_circle : Icons.image, size: 36))
          else
            Image.file(File(ph.path), fit: BoxFit.cover, errorBuilder: (c, e, s) => const Icon(Icons.broken_image)),
          if (base)
            Positioned(
              left: 4, top: 4,
              child: Container(
                padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                decoration: BoxDecoration(color: Theme.of(context).colorScheme.primary, borderRadius: BorderRadius.circular(6)),
                child: Text('Design base', style: TextStyle(fontSize: 10, color: Theme.of(context).colorScheme.onPrimary)),
              ),
            ),
        ]),
      ),
    );
  }

  Future<void> _menu(BuildContext context) async {
    final cap = TextEditingController(text: ph.caption);
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      builder: (ctx) => Padding(
        padding: EdgeInsets.fromLTRB(16, 16, 16, 16 + MediaQuery.of(ctx).viewInsets.bottom),
        child: Column(mainAxisSize: MainAxisSize.min, children: [
          TextField(controller: cap, decoration: const InputDecoration(labelText: 'Caption (north side, tank, parapet…)')),
          const SizedBox(height: 8),
          Wrap(spacing: 8, children: [
            if (!ph.video)
              FilledButton.icon(
                icon: const Icon(Icons.architecture),
                label: const Text('Use for design'),
                onPressed: () {
                  p.design = DesignData()..photo = ph.path;
                  ph.caption = cap.text.trim();
                  store.save();
                  Navigator.pop(ctx);
                  onDesign();
                },
              ),
            OutlinedButton(
              onPressed: () { ph.caption = cap.text.trim(); store.save(); Navigator.pop(ctx); },
              child: const Text('Save caption'),
            ),
            TextButton(
              onPressed: () {
                p.photos.remove(ph);
                if (p.design.photo == ph.path) p.design = DesignData();
                store.save();
                Navigator.pop(ctx);
              },
              child: const Text('Delete'),
            ),
          ]),
        ]),
      ),
    );
  }
}
