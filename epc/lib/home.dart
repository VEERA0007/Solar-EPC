import 'package:flutter/material.dart';
import 'package:geolocator/geolocator.dart';
import 'main.dart';
import 'models.dart';
import 'project_page.dart';
import 'settings_page.dart';

class HomePage extends StatelessWidget {
  const HomePage({super.key});

  @override
  Widget build(BuildContext context) => ListenableBuilder(listenable: store, builder: (c, _) => _body(c));

  Widget _body(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    return Scaffold(
      appBar: AppBar(title: const Text('SolarFrame EPC'), actions: [IconButton(icon: const Icon(Icons.settings_outlined), tooltip: 'Settings', onPressed: () => Navigator.of(context).push(MaterialPageRoute(builder: (_) => const SettingsPage())))]),
      floatingActionButton: FloatingActionButton.extended(
        onPressed: () => _newProject(context),
        icon: const Icon(Icons.add),
        label: const Text('New project'),
      ),
      body: store.projects.isEmpty
          ? Center(
              child: Padding(
                padding: const EdgeInsets.all(32),
                child: Column(mainAxisSize: MainAxisSize.min, children: [
                  Icon(Icons.solar_power_rounded, size: 72, color: cs.primary),
                  const SizedBox(height: 12),
                  Text('No projects yet', style: Theme.of(context).textTheme.titleLarge),
                  const SizedBox(height: 6),
                  const Text('Start one to track it from site visit through procurement to handover.', textAlign: TextAlign.center),
                ]),
              ),
            )
          : ListView.builder(
              padding: const EdgeInsets.fromLTRB(12, 8, 12, 96),
              itemCount: store.projects.length,
              itemBuilder: (c, i) {
                final p = store.projects[i];
                return Card(
                  child: InkWell(
                    borderRadius: BorderRadius.circular(12),
                    onTap: () => Navigator.of(context).push(MaterialPageRoute(builder: (_) => ProjectPage(project: p))),
                    child: Padding(
                      padding: const EdgeInsets.all(14),
                      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                        Row(children: [
                          Expanded(child: Text(p.name, style: Theme.of(context).textTheme.titleMedium)),
                          Text('${(p.overall * 100).round()}%', style: Theme.of(context).textTheme.titleMedium),
                        ]),
                        if (p.client.isNotEmpty || p.address.isNotEmpty)
                          Text([p.client, p.address].where((e) => e.isNotEmpty).join('  ·  '), style: Theme.of(context).textTheme.bodySmall),
                        const SizedBox(height: 10),
                        for (final g in const ['Site', 'Design', 'Materials', 'Build'])
                          Padding(
                            padding: const EdgeInsets.only(bottom: 6),
                            child: Row(children: [
                              SizedBox(width: 92, child: Text(g, style: Theme.of(context).textTheme.labelMedium)),
                              Expanded(child: LinearProgressIndicator(value: g == 'Site' ? p.siteProgress : g == 'Design' ? p.designProgress : g == 'Materials' ? p.materialsProgress : p.buildProgress, minHeight: 6, borderRadius: BorderRadius.circular(3))),
                            ]),
                          ),
                        Text('${p.kwp.toStringAsFixed(1)} kWp  ·  Quote ${inr(p.quote)}  ·  Balance ${inr(p.balance)}',
                            style: Theme.of(context).textTheme.bodySmall),
                      ]),
                    ),
                  ),
                );
              },
            ),
    );
  }

  Future<void> _newProject(BuildContext context) async {
    final name = TextEditingController();
    final client = TextEditingController();
    final phone = TextEditingController();
    final address = TextEditingController();
    final kwp = TextEditingController();
    final quote = TextEditingController();
    double? lat;
    double? lon;
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setS) => AlertDialog(
          title: const Text('New project'),
          content: SingleChildScrollView(
            child: Column(mainAxisSize: MainAxisSize.min, children: [
              TextField(controller: name, decoration: const InputDecoration(labelText: 'Project name')),
              TextField(controller: client, decoration: const InputDecoration(labelText: 'Customer')),
              TextField(controller: phone, keyboardType: TextInputType.phone, decoration: const InputDecoration(labelText: 'Phone')),
              TextField(controller: address, decoration: const InputDecoration(labelText: 'Site address')),
              Row(children: [
                Expanded(child: TextField(controller: kwp, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'kWp'))),
                const SizedBox(width: 8),
                Expanded(child: TextField(controller: quote, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Quote (Rs.)'))),
              ]),
              const SizedBox(height: 8),
              OutlinedButton.icon(
                icon: const Icon(Icons.my_location),
                label: Text(lat == null ? 'Use my location' : '${lat!.toStringAsFixed(5)}, ${lon!.toStringAsFixed(5)}'),
                onPressed: () async {
                  try {
                    var perm = await Geolocator.checkPermission();
                    if (perm == LocationPermission.denied) perm = await Geolocator.requestPermission();
                    if (perm == LocationPermission.denied || perm == LocationPermission.deniedForever) return;
                    final pos = await Geolocator.getCurrentPosition();
                    setS(() { lat = pos.latitude; lon = pos.longitude; });
                  } catch (_) {}
                },
              ),
            ]),
          ),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Cancel')),
            FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Create')),
          ],
        ),
      ),
    );
    if (ok == true && name.text.trim().isNotEmpty) {
      final p = Project.create(
        name: name.text.trim(), client: client.text.trim(), phone: phone.text.trim(), address: address.text.trim(),
        lat: lat, lon: lon, kwp: double.tryParse(kwp.text) ?? 0, quote: double.tryParse(quote.text) ?? 0,
      );
      store.add(p);
      if (context.mounted) {
        Navigator.of(context).push(MaterialPageRoute(builder: (_) => ProjectPage(project: p)));
      }
    }
  }
}
