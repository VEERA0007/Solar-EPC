import 'package:flutter_test/flutter_test.dart';
import 'package:solarframe_epc/design.dart';
import 'package:solarframe_epc/settings.dart';

void main() {
  test('a 20 x 12 m roof gets tables inside its edges and a material list', () {
    final d = DesignData()..roof = [[0, 0], [20, 0], [20, 12], [0, 12]];
    final s = Settings();
    final L = computeLayout(d, s);
    expect(L.modules, greaterThan(20));
    for (final t in L.tables) {
      expect(t.u, greaterThanOrEqualTo(L.minU + s.edge - 1e-6));
      expect(t.u + t.w, lessThanOrEqualTo(L.maxU - s.edge + 1e-6));
    }
    final bom = buildBom(L, s);
    expect(bom.firstWhere((b) => b.key == 'rafters').qty, greaterThan(0));
    expect(bom.firstWhere((b) => b.key == 'base').qty, L.columns(s));
  });
  test('an obstacle keeps modules away', () {
    final d = DesignData()
      ..roof = [[0, 0], [20, 0], [20, 12], [0, 12]]
      ..obstacles = [[8, 4, 4, 4, 2]];
    final free = computeLayout(DesignData()..roof = d.roof, Settings());
    final L = computeLayout(d, Settings());
    expect(L.modules, lessThan(free.modules));
  });
  test('dxf has the layers', () {
    final d = DesignData()..roof = [[0, 0], [20, 0], [20, 12], [0, 12]];
    final txt = buildDxf(d, computeLayout(d, Settings()), Settings());
    expect(txt.contains('MODULES'), true);
    expect(txt.contains('PURLINS'), true);
  });
}
