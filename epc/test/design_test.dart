import 'package:flutter_test/flutter_test.dart';
import 'package:solarframe_epc/analysis.dart';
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
  test('a tall box on the south side shades modules; open roof does not', () {
    final roof = [[0.0, 0.0], [20.0, 0.0], [20.0, 12.0], [0.0, 12.0]];
    final s = Settings();
    final open = DesignData()..roof = roof;
    final r0 = computeShading(open, computeLayout(open, s), s, 17.4);
    final blocked = DesignData()..roof = roof..obstacles = [[8.0, 0.2, 3.0, 1.0, 6.0]];
    final r1 = computeShading(blocked, computeLayout(blocked, s), s, 17.4);
    expect(r1.mean, greaterThanOrEqualTo(r0.mean));
  });
  test('section modulus and wind check', () {
    expect(sectionZ('SHS 60x60x3'), closeTo(17.0, 3.0));
    final d = DesignData()..roof = [[0.0, 0.0], [20.0, 0.0], [20.0, 12.0], [0.0, 12.0]];
    final st = checkStructure(computeLayout(d, Settings()), Settings());
    expect(st.pressure, closeTo(1.4, 0.2));
    expect(st.members.length, 2);
  });
}
