import 'dart:io';
import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:image_picker/image_picker.dart';
import 'analysis_tab.dart';
import 'construction.dart';
import 'design_page.dart';
import 'main.dart';
import 'materials.dart';
import 'models.dart';
import 'site_tab.dart';

class ProjectPage extends StatelessWidget {
  final Project project;
  const ProjectPage({super.key, required this.project});

  @override
  Widget build(BuildContext context) {
    return DefaultTabController(
      length: 5,
      child: ListenableBuilder(
        listenable: store,
        builder: (context, _) => Scaffold(
          appBar: AppBar(
            title: Text(project.name),
            actions: [
              IconButton(
                icon: const Icon(Icons.delete_outline),
                tooltip: 'Delete project',
                onPressed: () async {
                  final ok = await showDialog<bool>(
                    context: context,
                    builder: (c) => AlertDialog(
                      title: const Text('Delete this project?'),
                      content: const Text('Photos, design, payments and dispatch records will be removed from this device.'),
                      actions: [
                        TextButton(onPressed: () => Navigator.pop(c, false), child: const Text('Keep')),
                        FilledButton(onPressed: () => Navigator.pop(c, true), child: const Text('Delete')),
                      ],
                    ),
                  );
                  if (ok == true) {
                    store.remove(project);
                    if (context.mounted) Navigator.pop(context);
                  }
                },
              ),
            ],
            bottom: const TabBar(isScrollable: true, tabAlignment: TabAlignment.start, tabs: [Tab(text: 'Site'), Tab(text: 'Design'), Tab(text: 'Check'), Tab(text: 'Materials'), Tab(text: 'Build')]),
          ),
          body: Builder(builder: (ctx) {
            final tc = DefaultTabController.of(ctx);
            return TabBarView(physics: const NeverScrollableScrollPhysics(), children: [
              SiteTab(project, onDesign: () => tc.animateTo(1)),
              DesignTab(project, onMaterials: () => tc.animateTo(3)),
              CheckTab(project),
              MaterialsTab(project),
              ConstructionTab(project),
            ]);
          }),
        ),
      ),
    );
  }
}

/// A tappable checklist of stages for one group. Tap the icon to move a stage along, tap the row to add notes and photos.
class StageList extends StatelessWidget {
  final Project p;
  final String group;
  const StageList(this.p, this.group, {super.key});

  @override
  Widget build(BuildContext context) {
    final list = p.group(group);
    final cs = Theme.of(context).colorScheme;
    return Card(
      child: Column(children: [
        Padding(
          padding: const EdgeInsets.fromLTRB(14, 12, 14, 4),
          child: Row(children: [
            Expanded(child: Text(group, style: Theme.of(context).textTheme.titleMedium)),
            Text('${(p.progress(group) * 100).round()}%'),
          ]),
        ),
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 6),
          child: LinearProgressIndicator(value: p.progress(group), minHeight: 6, borderRadius: BorderRadius.circular(3)),
        ),
        for (final s in list)
          ListTile(
            dense: true,
            leading: IconButton(
              icon: Icon(
                s.status == StageStatus.done ? Icons.check_circle : s.status == StageStatus.active ? Icons.timelapse : Icons.radio_button_unchecked,
                color: s.status == StageStatus.done ? Colors.green : s.status == StageStatus.active ? cs.primary : cs.outline,
              ),
              onPressed: () {
                s.status = StageStatus.values[(s.status.index + 1) % 3];
                s.date = s.status == StageStatus.done ? today() : s.date;
                store.save();
              },
            ),
            title: Text(s.name),
            subtitle: Text([
              if (s.date.isNotEmpty) s.date,
              if (s.notes.isNotEmpty) s.notes,
              if (s.photos.isNotEmpty) '${s.photos.length} photo${s.photos.length == 1 ? '' : 's'}',
            ].join('  ·  ')),
            onTap: () => _edit(context, s),
          ),
      ]),
    );
  }

  Future<void> _edit(BuildContext context, Stage s) async {
    final notes = TextEditingController(text: s.notes);
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setS) => Padding(
          padding: EdgeInsets.fromLTRB(16, 16, 16, 16 + MediaQuery.of(ctx).viewInsets.bottom),
          child: Column(mainAxisSize: MainAxisSize.min, crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text(s.name, style: Theme.of(ctx).textTheme.titleMedium),
            const SizedBox(height: 8),
            SegmentedButton<StageStatus>(
              segments: const [
                ButtonSegment(value: StageStatus.pending, label: Text('To do')),
                ButtonSegment(value: StageStatus.active, label: Text('Working')),
                ButtonSegment(value: StageStatus.done, label: Text('Done')),
              ],
              selected: {s.status},
              onSelectionChanged: (v) => setS(() {
                s.status = v.first;
                if (s.status == StageStatus.done && s.date.isEmpty) s.date = today();
              }),
            ),
            TextField(controller: notes, decoration: const InputDecoration(labelText: 'Notes'), maxLines: 2),
            const SizedBox(height: 8),
            Wrap(spacing: 8, runSpacing: 8, children: [
              for (final path in s.photos)
                kIsWeb
                    ? const Icon(Icons.image, size: 56)
                    : ClipRRect(borderRadius: BorderRadius.circular(8), child: Image.file(File(path), width: 64, height: 64, fit: BoxFit.cover)),
            ]),
            Row(children: [
              TextButton.icon(
                icon: const Icon(Icons.photo_camera),
                label: const Text('Camera'),
                onPressed: () async {
                  try {
                    final f = await ImagePicker().pickImage(source: ImageSource.camera, maxWidth: 1600);
                    if (f != null) setS(() => s.photos.add(f.path));
                  } catch (_) {}
                },
              ),
              TextButton.icon(
                icon: const Icon(Icons.photo_library),
                label: const Text('Gallery'),
                onPressed: () async {
                  try {
                    final f = await ImagePicker().pickImage(source: ImageSource.gallery, maxWidth: 1600);
                    if (f != null) setS(() => s.photos.add(f.path));
                  } catch (_) {}
                },
              ),
            ]),
            Align(
              alignment: Alignment.centerRight,
              child: FilledButton(
                onPressed: () {
                  s.notes = notes.text.trim();
                  store.save();
                  Navigator.pop(ctx);
                },
                child: const Text('Save'),
              ),
            ),
          ]),
        ),
      ),
    );
    store.save();
  }
}
