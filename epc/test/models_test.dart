import 'package:flutter_test/flutter_test.dart';
import 'package:solarframe_epc/models.dart';

void main() {
  test('milestones add up to the quote', () {
    final p = Project.create(name: 'T', quote: 500000, kwp: 5);
    expect(p.payments.fold<double>(0, (a, x) => a + x.amount), 500000);
    expect(p.balance, 500000);
    p.payments.first.received = true;
    expect(p.received, 150000);
  });
  test('indian grouping', () {
    expect(inr(1234567), 'Rs. 12,34,567');
    expect(inr(950), 'Rs. 950');
  });
  test('json round trip', () {
    final p = Project.create(name: 'T', quote: 1000);
    final q = Project.fromJson(p.toJson());
    expect(q.stages.length, p.stages.length);
  });
}
