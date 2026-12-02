import 'package:flutter/material.dart';
import 'package:permission_handler/permission_handler.dart';

/// Asked once, at first start: location (pin the site), camera (site photos and videos), photos and storage (attachments).
class PermissionsPage extends StatefulWidget {
  final Future<void> Function() onDone;
  const PermissionsPage({super.key, required this.onDone});
  @override
  State<PermissionsPage> createState() => _PermissionsPageState();
}

class _PermissionsPageState extends State<PermissionsPage> {
  bool busy = false;

  Future<void> _allow() async {
    setState(() => busy = true);
    try {
      await [Permission.locationWhenInUse, Permission.camera, Permission.photos].request();
    } catch (_) {}
    await widget.onDone();
  }

  @override
  Widget build(BuildContext context) {
    final cs = Theme.of(context).colorScheme;
    Widget row(IconData i, String t, String d) => Padding(
          padding: const EdgeInsets.symmetric(vertical: 10),
          child: Row(children: [
            CircleAvatar(backgroundColor: cs.primaryContainer, child: Icon(i, color: cs.onPrimaryContainer)),
            const SizedBox(width: 14),
            Expanded(child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              Text(t, style: Theme.of(context).textTheme.titleMedium),
              Text(d, style: Theme.of(context).textTheme.bodyMedium),
            ])),
          ]),
        );
    return Scaffold(
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            const SizedBox(height: 24),
            Icon(Icons.wb_sunny_rounded, size: 56, color: cs.primary),
            const SizedBox(height: 12),
            Text('SolarFrame EPC', style: Theme.of(context).textTheme.headlineMedium),
            const SizedBox(height: 4),
            Text('Engineering, procurement and construction in one place.', style: Theme.of(context).textTheme.bodyLarge),
            const SizedBox(height: 24),
            row(Icons.my_location, 'Location', 'Pin the site and the project on the map.'),
            row(Icons.photo_camera, 'Camera', 'Site photos and videos, and progress pictures.'),
            row(Icons.folder, 'Photos and storage', 'Attach pictures and save project reports.'),
            const Spacer(),
            SizedBox(
              width: double.infinity,
              child: FilledButton(onPressed: busy ? null : _allow, child: Text(busy ? 'Asking…' : 'Allow and continue')),
            ),
            Center(child: TextButton(onPressed: busy ? null : widget.onDone, child: const Text('Not now'))),
          ]),
        ),
      ),
    );
  }
}
