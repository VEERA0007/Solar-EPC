import 'package:flutter/material.dart';
import 'main.dart';

class SettingsPage extends StatefulWidget {
  const SettingsPage({super.key});
  @override
  State<SettingsPage> createState() => _SettingsPageState();
}

class _SettingsPageState extends State<SettingsPage> {
  final s = store.settings;

  Widget num(String label, double v, void Function(double) set, {String? help}) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 4),
        child: TextFormField(
          initialValue: v == v.roundToDouble() ? v.toStringAsFixed(0) : v.toString(),
          keyboardType: const TextInputType.numberWithOptions(decimal: true),
          decoration: InputDecoration(labelText: label, helperText: help, border: const OutlineInputBorder()),
          onChanged: (t) {
            final x = double.tryParse(t);
            if (x != null) { set(x); store.saveSettings(); }
          },
        ),
      );

  Widget text(String label, String v, void Function(String) set) => Padding(
        padding: const EdgeInsets.symmetric(vertical: 4),
        child: TextFormField(
          initialValue: v,
          decoration: InputDecoration(labelText: label, border: const OutlineInputBorder()),
          onChanged: (t) { set(t); store.saveSettings(); },
        ),
      );

  Widget section(String t) => Padding(padding: const EdgeInsets.only(top: 18, bottom: 6), child: Text(t, style: Theme.of(context).textTheme.titleMedium));

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: const Text('Settings')),
      body: ListView(padding: const EdgeInsets.all(16), children: [
        section('Appearance'),
        SegmentedButton<int>(
          segments: const [ButtonSegment(value: 0, label: Text('Auto')), ButtonSegment(value: 1, label: Text('Light')), ButtonSegment(value: 2, label: Text('Dark'))],
          selected: {s.theme},
          onSelectionChanged: (v) => setState(() { s.theme = v.first; store.saveSettings(); }),
        ),
        section('Company'),
        text('Company name on reports', s.company, (v) => s.company = v),
        section('Solar module'),
        num('Power (Wp)', s.wp, (v) => s.wp = v),
        num('Length (m)', s.ml, (v) => s.ml = v),
        num('Width (m)', s.mw, (v) => s.mw = v),
        SwitchListTile(contentPadding: EdgeInsets.zero, title: const Text('Landscape (long side along the row)'), value: s.landscape, onChanged: (v) => setState(() { s.landscape = v; store.saveSettings(); })),
        section('Layout'),
        num('Tilt (degrees)', s.tilt, (v) => s.tilt = v),
        num('Design sun height (degrees)', s.sunAlt, (v) => s.sunAlt = v, help: 'Row spacing keeps the next row out of shade at this sun height. Lower is safer.'),
        num('Edge clearance (m)', s.edge, (v) => s.edge = v),
        num('Obstacle clearance (m)', s.clear, (v) => s.clear = v),
        num('Rows of modules per table', s.rows.toDouble(), (v) => s.rows = v.round().clamp(1, 4)),
        num('Most modules in a row of one table', s.maxPerTable.toDouble(), (v) => s.maxPerTable = v.round().clamp(1, 30)),
        num('Modules per string', s.perString.toDouble(), (v) => s.perString = v.round().clamp(1, 40)),
        section('Structure'),
        num('Height of the low edge above the roof (m)', s.h0, (v) => s.h0 = v),
        num('Column spacing (m)', s.colSpacing, (v) => s.colSpacing = v),
        text('Rafter section', s.rafterSec, (v) => s.rafterSec = v),
        text('Purlin section', s.purlinSec, (v) => s.purlinSec = v),
        text('Column section', s.colSec, (v) => s.colSec = v),
        SwitchListTile(contentPadding: EdgeInsets.zero, title: const Text('Base plates required'), value: s.base, onChanged: (v) => setState(() { s.base = v; store.saveSettings(); })),
        section('Wind and steel'),
        num('Design wind speed (m/s)', s.wind, (v) => s.wind = v, help: 'Basic wind speed for your location, from IS 875 Part 3'),
        num('Pressure coefficient on panels', s.cp, (v) => s.cp = v),
        num('Steel yield strength (MPa)', s.fy, (v) => s.fy = v),
        section('Cost'),
        num('GST (%)', s.gst, (v) => s.gst = v),
        num('AC cable run (m)', s.acRun, (v) => s.acRun = v),
        const SizedBox(height: 12),
        Text(
          'The layout and material list follow these values. Structure sizes here are labels for the purchase list; check member sizes with your structural engineer before ordering.',
          style: Theme.of(context).textTheme.bodySmall,
        ),
      ]),
    );
  }
}
