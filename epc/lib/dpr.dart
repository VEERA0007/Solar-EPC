import 'package:pdf/pdf.dart';
import 'package:pdf/widgets.dart' as pw;
import 'package:printing/printing.dart';
import 'models.dart';

String _mark(StageStatus s) => s == StageStatus.done ? 'Done' : s == StageStatus.active ? 'In progress' : 'Pending';

Future<void> shareDpr(Project p) async {
  final doc = pw.Document();
  pw.Widget h(String t) => pw.Padding(padding: const pw.EdgeInsets.only(top: 14, bottom: 6), child: pw.Text(t, style: pw.TextStyle(fontSize: 14, fontWeight: pw.FontWeight.bold)));
  pw.Widget table(List<String> head, List<List<String>> rows) => pw.TableHelper.fromTextArray(
        headers: head, data: rows, headerStyle: pw.TextStyle(fontWeight: pw.FontWeight.bold, fontSize: 9),
        cellStyle: const pw.TextStyle(fontSize: 9), headerDecoration: const pw.BoxDecoration(color: PdfColors.amber100),
        cellAlignment: pw.Alignment.centerLeft,
      );
  doc.addPage(pw.MultiPage(
    pageFormat: PdfPageFormat.a4,
    margin: const pw.EdgeInsets.all(32),
    build: (c) => [
      pw.Text('Detailed Project Report', style: pw.TextStyle(fontSize: 22, fontWeight: pw.FontWeight.bold)),
      pw.Text(p.name, style: const pw.TextStyle(fontSize: 14)),
      pw.Text('Generated ${today()}', style: const pw.TextStyle(fontSize: 9)),
      h('Project'),
      table(['Item', 'Detail'], [
        ['Customer', p.client], ['Phone', p.phone], ['Site address', p.address],
        ['Location', p.lat == null ? '-' : '${p.lat!.toStringAsFixed(5)}, ${p.lon!.toStringAsFixed(5)}'],
        ['System size', '${p.kwp.toStringAsFixed(2)} kWp'], ['Quotation value', inr(p.quote)],
        ['Payment mode', p.payMode == 'loan' ? 'Loan (${p.bank.isEmpty ? 'bank not set' : p.bank}, ${inr(p.loanAmount)})' : 'Full payment'],
        ['Photos on file', '${p.photos.length}'], ['Overall progress', '${(p.overall * 100).round()}%'],
      ]),
      for (final g in const ['Construction']) ...[
        h('$g  (${(p.progress(g) * 100).round()}%)'),
        table(['Stage', 'Status', 'Date', 'Notes'], [
          for (final s in p.group(g)) [s.name, _mark(s.status), s.date, s.notes],
        ]),
      ],
      if (p.approvals.isNotEmpty) ...[h('Procurement approvals'), for (final a in p.approvals) pw.Text(a, style: const pw.TextStyle(fontSize: 9))],
      h('Payments'),
      table(['Milestone', 'Amount', 'Received'], [
        for (final x in p.payments) [x.label, inr(x.amount), x.received ? 'Yes ${x.date}' : 'No'],
        ['Total received', inr(p.received), ''], ['Balance', inr(p.balance), ''],
      ]),
      h('Material dispatch'),
      table(['Material', 'Qty', 'Vehicle', 'Date', 'Status'], [
        for (final d in p.dispatches) [d.item, d.qty, d.vehicle, d.date, Dispatch.statusNames[d.status]],
      ]),
    ],
  ));
  final bytes = await doc.save();
  await Printing.sharePdf(bytes: bytes, filename: '${p.name.replaceAll(RegExp(r'[^A-Za-z0-9]+'), '_')}_DPR.pdf');
}
