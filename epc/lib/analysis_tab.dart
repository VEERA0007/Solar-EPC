import 'dart:math';
import 'package:flutter/material.dart';
import 'analysis.dart';
import 'design.dart';
import 'main.dart';
import 'models.dart';

class CheckTab extends StatefulWidget {
  final Project p;
  const CheckTab(this.p, {super.key});
  @override
  State<CheckTab> createState() => _CheckTabState();
}

class _CheckTabState extends State<CheckTab> {
  ShadeResult? shade;
  bool busy = false;

  Future<void> _run(Layout L) async {
    setState(() => busy = true);
    await Future<void>.delayed(const Duration(milliseconds: 60));
    final r = computeShading(widget.p.design, L, store.settings, widget.p.lat ?? 17.4);
    if (mounted) setState(() { shade = r; busy = false; });
  }

  @override
  Widget build(BuildContext context) {
    final s = store.settings;
    final p = widget.p;
    final L = computeLayout(p.design, s);
    final t = Theme.of(context).textTheme;
    if (L.modules == 0) {
      return const Center(child: Padding(padding: EdgeInsets.all(32), child: Text('Draw the roof in Design first.', textAlign: TextAlign.center)));
    }
    final st = checkStructure(L, s);
    return ListView(padding: const EdgeInsets.all(12), children: [
      Card(
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text('Shading', style: t.titleMedium),
            Text('Hour by hour, 8:00 to 16:00, on 21 Dec, 21 Mar and 21 Jun, at ${(p.lat ?? 17.4).toStringAsFixed(1)}° latitude${p.lat == null ? ' (pin the site for your own)' : ''}. Top of the photo is taken as north.', style: t.bodySmall),
            const SizedBox(height: 8),
            FilledButton.icon(onPressed: busy ? null : () => _run(L), icon: const Icon(Icons.wb_sunny), label: Text(busy ? 'Working…' : 'Run shading analysis')),
            if (shade != null) ...[
              const SizedBox(height: 12),
              Text('Average shading loss ${(shade!.mean * 100).toStringAsFixed(1)}%', style: t.titleMedium),
              if ((shade!.facingAz - 180).abs() > 60)
                Text('The rows face ${shade!.facingAz.toStringAsFixed(0)}° from north, not south. Redraw the roof so its longest edge runs east to west, or the result will not match the site.', style: TextStyle(color: Theme.of(context).colorScheme.error)),
              for (final dday in shade!.days) ...[
                const SizedBox(height: 10),
                Text('${dday.name}   ${(dday.loss * 100).toStringAsFixed(1)}%', style: t.titleSmall),
                SizedBox(
                  height: 56,
                  child: Row(crossAxisAlignment: CrossAxisAlignment.end, children: [
                    for (var i = 0; i < dday.hours.length; i++)
                      Expanded(
                        child: Column(mainAxisAlignment: MainAxisAlignment.end, children: [
                          Container(height: max(2.0, 38 * dday.lossPerHour[i]), margin: const EdgeInsets.symmetric(horizontal: 2), color: dday.lossPerHour[i] > 0.15 ? Colors.deepOrange : Colors.amber),
                          Text('${dday.hours[i].toInt()}', style: const TextStyle(fontSize: 9)),
                        ]),
                      ),
                  ]),
                ),
              ],
            ],
          ]),
        ),
      ),
      Card(
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text('Structure check (wind)', style: t.titleMedium),
            Text('Wind pressure ${st.pressure.toStringAsFixed(2)} kN/m² from ${s.wind.toStringAsFixed(0)} m/s. A first-pass check of one table, not a design certificate.', style: t.bodySmall),
            const SizedBox(height: 8),
            for (final m in st.members)
              ListTile(
                dense: true,
                contentPadding: EdgeInsets.zero,
                leading: Icon(m.zProv <= 0 ? Icons.help_outline : m.util <= 1 ? Icons.check_circle : Icons.error, color: m.zProv <= 0 ? null : m.util <= 1 ? Colors.green : Colors.red),
                title: Text('${m.name}  ${m.section}'),
                subtitle: Text(m.zProv <= 0
                    ? 'Section size not read. Write it like C 100x50x3. Needs Z of ${m.zReq.toStringAsFixed(1)} cm³.'
                    : 'Needs Z ${m.zReq.toStringAsFixed(1)} cm³, has ${m.zProv.toStringAsFixed(1)} cm³ (${(m.util * 100).toStringAsFixed(0)}% used). ${m.note}'),
              ),
            ListTile(
              dense: true,
              contentPadding: EdgeInsets.zero,
              leading: const Icon(Icons.anchor),
              title: const Text('Each column'),
              subtitle: Text('Wind uplift ${st.uplift.toStringAsFixed(1)} kN and push ${st.compression.toStringAsFixed(1)} kN at the base. Size the anchors and footing for these.'),
            ),
          ]),
        ),
      ),
    ]);
  }
}
