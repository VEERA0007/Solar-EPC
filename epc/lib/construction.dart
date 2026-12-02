import 'package:flutter/material.dart';
import 'dpr.dart';
import 'main.dart';
import 'models.dart';
import 'project_page.dart';

class ConstructionTab extends StatelessWidget {
  final Project p;
  const ConstructionTab(this.p, {super.key});

  @override
  Widget build(BuildContext context) {
    return ListView(padding: const EdgeInsets.fromLTRB(12, 12, 12, 40), children: [
      _Summary(p),
      StageList(p, 'Construction'),
      _PaymentCard(p),
      _DispatchCard(p),
      Padding(
        padding: const EdgeInsets.symmetric(vertical: 8),
        child: FilledButton.icon(
          icon: const Icon(Icons.picture_as_pdf),
          label: const Text('Detailed project report (PDF)'),
          onPressed: () => shareDpr(p),
        ),
      ),
    ]);
  }
}

class _Summary extends StatelessWidget {
  final Project p;
  const _Summary(this.p);
  @override
  Widget build(BuildContext context) {
    final t = Theme.of(context).textTheme;
    Widget stat(String l, String v) => Expanded(
          child: Column(children: [Text(v, style: t.titleMedium), Text(l, style: t.labelSmall)]),
        );
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Row(children: [
          stat('Overall', '${(p.overall * 100).round()}%'),
          stat('Quote', inr(p.quote)),
          stat('Received', inr(p.received)),
          stat('Balance', inr(p.balance)),
        ]),
      ),
    );
  }
}

class _PaymentCard extends StatelessWidget {
  final Project p;
  const _PaymentCard(this.p);

  @override
  Widget build(BuildContext context) {
    const loanSteps = ['Not applied', 'Applied', 'Sanctioned', 'Disbursed'];
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text('Payment', style: Theme.of(context).textTheme.titleMedium),
          const SizedBox(height: 8),
          SegmentedButton<String>(
            segments: const [
              ButtonSegment(value: 'full', label: Text('Full payment'), icon: Icon(Icons.payments)),
              ButtonSegment(value: 'loan', label: Text('Loan'), icon: Icon(Icons.account_balance)),
            ],
            selected: {p.payMode},
            onSelectionChanged: (v) {
              p.payMode = v.first;
              store.save();
            },
          ),
          if (p.payMode == 'loan') ...[
            const SizedBox(height: 8),
            TextFormField(
              initialValue: p.bank,
              decoration: const InputDecoration(labelText: 'Bank / financier'),
              onChanged: (v) { p.bank = v; store.save(); },
            ),
            TextFormField(
              initialValue: p.loanAmount == 0 ? '' : p.loanAmount.toStringAsFixed(0),
              keyboardType: TextInputType.number,
              decoration: const InputDecoration(labelText: 'Loan amount (Rs.)'),
              onChanged: (v) { p.loanAmount = double.tryParse(v) ?? 0; store.save(); },
            ),
            const SizedBox(height: 8),
            Wrap(spacing: 6, children: [
              for (var i = 0; i < loanSteps.length; i++)
                ChoiceChip(
                  label: Text(loanSteps[i]),
                  selected: p.loanStage == i,
                  onSelected: (_) { p.loanStage = i; store.save(); },
                ),
            ]),
            if (p.loanAmount > 0)
              Padding(
                padding: const EdgeInsets.only(top: 6),
                child: Text('Customer margin: ${inr(p.quote - p.loanAmount)}', style: Theme.of(context).textTheme.bodySmall),
              ),
          ],
          const Divider(height: 24),
          for (final pay in p.payments)
            CheckboxListTile(
              dense: true,
              contentPadding: EdgeInsets.zero,
              value: pay.received,
              title: Text(pay.label),
              subtitle: Text('${inr(pay.amount)}${pay.date.isEmpty ? '' : '  ·  ${pay.date}'}'),
              onChanged: (v) {
                pay.received = v ?? false;
                pay.date = pay.received ? today() : '';
                store.save();
              },
              secondary: IconButton(
                icon: const Icon(Icons.delete_outline),
                onPressed: () { p.payments.remove(pay); store.save(); },
              ),
            ),
          Align(
            alignment: Alignment.centerLeft,
            child: TextButton.icon(
              icon: const Icon(Icons.add),
              label: const Text('Add payment'),
              onPressed: () => _add(context),
            ),
          ),
        ]),
      ),
    );
  }

  Future<void> _add(BuildContext context) async {
    final label = TextEditingController();
    final amt = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Add payment'),
        content: Column(mainAxisSize: MainAxisSize.min, children: [
          TextField(controller: label, decoration: const InputDecoration(labelText: 'Label')),
          TextField(controller: amt, keyboardType: TextInputType.number, decoration: const InputDecoration(labelText: 'Amount (Rs.)')),
        ]),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Cancel')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Add')),
        ],
      ),
    );
    if (ok == true && label.text.trim().isNotEmpty) {
      p.payments.add(Payment(label.text.trim(), double.tryParse(amt.text) ?? 0));
      store.save();
    }
  }
}

class _DispatchCard extends StatelessWidget {
  final Project p;
  const _DispatchCard(this.p);

  @override
  Widget build(BuildContext context) {
    return Card(
      child: Padding(
        padding: const EdgeInsets.all(14),
        child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
          Text('Material dispatch', style: Theme.of(context).textTheme.titleMedium),
          if (p.dispatches.isEmpty) const Padding(padding: EdgeInsets.only(top: 6), child: Text('Nothing dispatched yet.')),
          for (final d in p.dispatches)
            ListTile(
              dense: true,
              contentPadding: EdgeInsets.zero,
              leading: const Icon(Icons.local_shipping),
              title: Text('${d.item}  ·  ${d.qty}'),
              subtitle: Text([if (d.vehicle.isNotEmpty) d.vehicle, d.date].join('  ·  ')),
              trailing: ActionChip(
                label: Text(Dispatch.statusNames[d.status]),
                onPressed: () { d.status = (d.status + 1) % 3; store.save(); },
              ),
              onLongPress: () { p.dispatches.remove(d); store.save(); },
            ),
          TextButton.icon(
            icon: const Icon(Icons.add),
            label: const Text('Add dispatch'),
            onPressed: () => _add(context),
          ),
        ]),
      ),
    );
  }

  Future<void> _add(BuildContext context) async {
    final item = TextEditingController();
    final qty = TextEditingController();
    final veh = TextEditingController();
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Add dispatch'),
        content: Column(mainAxisSize: MainAxisSize.min, children: [
          TextField(controller: item, decoration: const InputDecoration(labelText: 'Material (panels, purlins, inverter…)')),
          TextField(controller: qty, decoration: const InputDecoration(labelText: 'Quantity')),
          TextField(controller: veh, decoration: const InputDecoration(labelText: 'Vehicle / LR number')),
        ]),
        actions: [
          TextButton(onPressed: () => Navigator.pop(ctx, false), child: const Text('Cancel')),
          FilledButton(onPressed: () => Navigator.pop(ctx, true), child: const Text('Add')),
        ],
      ),
    );
    if (ok == true && item.text.trim().isNotEmpty) {
      p.dispatches.add(Dispatch(item.text.trim(), qty.text.trim(), veh.text.trim(), today()));
      store.save();
    }
  }
}
