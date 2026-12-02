import 'package:flutter/material.dart';
import 'package:pdf/pdf.dart';
import 'package:pdf/widgets.dart' as pw;
import 'package:printing/printing.dart';
import 'design.dart';
import 'main.dart';
import 'models.dart';

double _rate(Project p, String key) => ((p.rates[key]?['rate']) as num?)?.toDouble() ?? 0;
String _vendor(Project p, String key) => p.vendorMode == 'single' ? p.singleVendor : ((p.rates[key]?['vendor']) as String? ?? '');

class MaterialsTab extends StatelessWidget {
  final Project p;
  const MaterialsTab(this.p, {super.key});

  @override
  Widget build(BuildContext context) {
    final s = store.settings;
    final L = computeLayout(p.design, s);
    final t = Theme.of(context).textTheme;
    if (L.modules == 0) {
      return const Center(
        child: Padding(padding: EdgeInsets.all(32), child: Text('Draw the roof in Design first. The material list is worked out from the structure.', textAlign: TextAlign.center)),
      );
    }
    final bom = buildBom(L, s).where((b) => b.qty > 0).toList();
    final sub = bom.fold(0.0, (a, b) => a + b.qty * _rate(p, b.key));
    final gst = sub * s.gst / 100;
    return ListView(padding: const EdgeInsets.fromLTRB(12, 8, 12, 40), children: [
      Card(
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text('Vendors', style: t.titleMedium),
            const SizedBox(height: 8),
            SegmentedButton<String>(
              segments: const [ButtonSegment(value: 'single', label: Text('One vendor for all')), ButtonSegment(value: 'separate', label: Text('Separate vendors'))],
              selected: {p.vendorMode},
              onSelectionChanged: (v) { p.vendorMode = v.first; store.save(); },
            ),
            if (p.vendorMode == 'single')
              TextFormField(initialValue: p.singleVendor, decoration: const InputDecoration(labelText: 'Vendor name'), onChanged: (v) { p.singleVendor = v; store.save(); }),
          ]),
        ),
      ),
      Card(
        child: Padding(
          padding: const EdgeInsets.all(14),
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text('Material list from the design', style: t.titleMedium),
            Text('Enter the rate each vendor quotes. Quantities come from the structure.', style: t.bodySmall),
            const SizedBox(height: 8),
            for (final b in bom)
              Padding(
                padding: const EdgeInsets.symmetric(vertical: 6),
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Row(children: [
                    Expanded(child: Text(b.name, style: t.titleSmall)),
                    Text('${b.qty == b.qty.roundToDouble() ? b.qty.toStringAsFixed(0) : b.qty.toStringAsFixed(1)} ${b.unit}', style: t.titleSmall),
                  ]),
                  if (b.spec.isNotEmpty) Text(b.spec, style: t.bodySmall),
                  Row(children: [
                    SizedBox(
                      width: 110,
                      child: TextFormField(
                        key: ValueKey('r_${b.key}'),
                        initialValue: _rate(p, b.key) == 0 ? '' : _rate(p, b.key).toString(),
                        keyboardType: const TextInputType.numberWithOptions(decimal: true),
                        decoration: InputDecoration(labelText: 'Rate / ${b.unit}', isDense: true),
                        onChanged: (v) {
                          p.rates.putIfAbsent(b.key, () => {})['rate'] = double.tryParse(v) ?? 0;
                          store.save();
                        },
                      ),
                    ),
                    const SizedBox(width: 8),
                    if (p.vendorMode == 'separate')
                      Expanded(
                        child: TextFormField(
                          key: ValueKey('v_${b.key}'),
                          initialValue: (p.rates[b.key]?['vendor'] as String?) ?? '',
                          decoration: const InputDecoration(labelText: 'Vendor', isDense: true),
                          onChanged: (v) { p.rates.putIfAbsent(b.key, () => {})['vendor'] = v; store.save(); },
                        ),
                      )
                    else
                      const Spacer(),
                    Text(inr(b.qty * _rate(p, b.key))),
                  ]),
                ]),
              ),
            const Divider(),
            Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [const Text('Subtotal'), Text(inr(sub))]),
            Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [Text('GST ${s.gst.toStringAsFixed(0)}%'), Text(inr(gst))]),
            Row(mainAxisAlignment: MainAxisAlignment.spaceBetween, children: [Text('Total', style: t.titleMedium), Text(inr(sub + gst), style: t.titleMedium)]),
          ]),
        ),
      ),
      _Approvals(p),
      Padding(
        padding: const EdgeInsets.only(top: 6),
        child: FilledButton.icon(icon: const Icon(Icons.picture_as_pdf), label: const Text('Proposal for approval (PDF)'), onPressed: () => shareProposal(p, bom, sub, gst)),
      ),
    ]);
  }
}

class _Approvals extends StatelessWidget {
  final Project p;
  const _Approvals(this.p);

  @override
  Widget build(BuildContext context) {
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text('Approval', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 6),
          if (p.approvals.isEmpty) const Text('Not sent yet.'),
          for (final a in p.approvals) Text('•  $a'),
          const SizedBox(height: 8),
          Wrap(spacing: 8, children: [
            OutlinedButton(onPressed: () => _approve(context, 'Level 1'), child: const Text('Record Level 1')),
            OutlinedButton(onPressed: () => _approve(context, 'Level 2'), child: const Text('Record Level 2')),
          ]),
          SwitchListTile(
            contentPadding: EdgeInsets.zero,
            title: const Text('Purchase order placed'),
            value: p.poPlaced,
            onChanged: (v) { p.poPlaced = v; store.save(); },
          ),
        ]),
      ),
    );
  }

  Future<void> _approve(BuildContext context, String level) async {
    final who = TextEditingController();
    String role = 'Manager';
    String result = 'Approved';
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setS) => AlertDialog(
          title: Text('$level approval'),
          content: Column(mainAxisSize: MainAxisSize.min, children: [
            TextField(controller: who, decoration: const InputDecoration(labelText: 'Name')),
            DropdownButton<String>(
              isExpanded: true, value: role,
              items: const ['MD', 'CEO', 'Head of sales', 'Manager'].map((e) => DropdownMenuItem(value: e, child: Text(e))).toList(),
              onChanged: (v) => setS(() => role = v ?? role),
            ),
            DropdownButton<String>(
              isExpanded: true, value: result,
              items: const ['Approved', 'Rejected', 'Needs changes'].map((e) => DropdownMenuItem(value: e, child: Text(e))).toList(),
              onChanged: (v) => setS(() => result = v ?? result),
            ),
          ]),
          actions: [
            TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Cancel')),
            FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Save')),
          ],
        ),
      ),
    );
    if (ok == true) {
      p.approvals.add('$level · $result · ${who.text.trim().isEmpty ? role : '${who.text.trim()} ($role)'} · ${today()}');
      store.save();
    }
  }
}

Future<void> shareProposal(Project p, List<BomLine> bom, double sub, double gst) async {
  final doc = pw.Document();
  final company = store.settings.company;
  doc.addPage(pw.MultiPage(
    margin: const pw.EdgeInsets.all(32),
    build: (c) => [
      pw.Text('Purchase proposal', style: pw.TextStyle(fontSize: 22, fontWeight: pw.FontWeight.bold)),
      pw.Text('${p.name}${company.isEmpty ? '' : '  ·  $company'}'),
      pw.Text('${p.kwp > 0 ? p.kwp : ''} ${p.client}  ·  ${today()}', style: const pw.TextStyle(fontSize: 9)),
      pw.SizedBox(height: 10),
      pw.TableHelper.fromTextArray(
        headers: ['Item', 'Specification', 'Qty', 'Unit', 'Vendor', 'Rate', 'Amount'],
        data: [
          for (final b in bom)
            [b.name, b.spec, b.qty.toStringAsFixed(b.qty == b.qty.roundToDouble() ? 0 : 1), b.unit, _vendor(p, b.key), inr(_rate(p, b.key)), inr(b.qty * _rate(p, b.key))],
        ],
        headerStyle: pw.TextStyle(fontWeight: pw.FontWeight.bold, fontSize: 8),
        cellStyle: const pw.TextStyle(fontSize: 8),
        headerDecoration: const pw.BoxDecoration(color: PdfColors.amber100),
      ),
      pw.SizedBox(height: 8),
      pw.Text('Subtotal ${inr(sub)}   GST ${inr(gst)}   Total ${inr(sub + gst)}', style: pw.TextStyle(fontWeight: pw.FontWeight.bold)),
      pw.SizedBox(height: 16),
      pw.Text('Approvals', style: pw.TextStyle(fontWeight: pw.FontWeight.bold)),
      pw.Text('Level 1: ____________________      Level 2: ____________________'),
      for (final a in p.approvals) pw.Text(a, style: const pw.TextStyle(fontSize: 9)),
    ],
  ));
  await Printing.sharePdf(bytes: await doc.save(), filename: '${p.name.replaceAll(RegExp(r'[^A-Za-z0-9]+'), '_')}_proposal.pdf');
}
