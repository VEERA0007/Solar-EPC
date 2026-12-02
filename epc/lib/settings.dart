class Settings {
  int theme = 0; // 0 system, 1 light, 2 dark
  String company = '';
  double wp = 545, ml = 2.278, mw = 1.134;
  bool landscape = true;
  double tilt = 15, sunAlt = 25, edge = 0.5, clear = 0.3, h0 = 0.5, colSpacing = 2.0;
  int rows = 2, maxPerTable = 10, perString = 20;
  double acRun = 20;
  bool base = true;
  String purlinSec = 'C 75x40x2.5', rafterSec = 'C 100x50x3', colSec = 'SHS 60x60x3';
  double gst = 18;
  double wind = 44, cp = 1.2, fy = 250;

  Map<String, dynamic> toJson() => {
        'theme': theme, 'company': company, 'wp': wp, 'ml': ml, 'mw': mw, 'landscape': landscape, 'tilt': tilt, 'sunAlt': sunAlt,
        'edge': edge, 'clear': clear, 'h0': h0, 'colSpacing': colSpacing, 'rows': rows, 'maxPerTable': maxPerTable,
        'perString': perString, 'acRun': acRun, 'base': base, 'purlinSec': purlinSec, 'rafterSec': rafterSec, 'colSec': colSec, 'gst': gst, 'wind': wind, 'cp': cp, 'fy': fy,
      };

  void apply(Map<String, dynamic> j) {
    double d(String k, double v) => (j[k] as num?)?.toDouble() ?? v;
    int i(String k, int v) => (j[k] as num?)?.toInt() ?? v;
    theme = i('theme', theme);
    company = (j['company'] ?? company) as String;
    wp = d('wp', wp); ml = d('ml', ml); mw = d('mw', mw);
    landscape = (j['landscape'] ?? landscape) as bool;
    tilt = d('tilt', tilt); sunAlt = d('sunAlt', sunAlt); edge = d('edge', edge); clear = d('clear', clear);
    h0 = d('h0', h0); colSpacing = d('colSpacing', colSpacing);
    rows = i('rows', rows); maxPerTable = i('maxPerTable', maxPerTable); perString = i('perString', perString);
    acRun = d('acRun', acRun); base = (j['base'] ?? base) as bool;
    purlinSec = (j['purlinSec'] ?? purlinSec) as String; rafterSec = (j['rafterSec'] ?? rafterSec) as String;
    colSec = (j['colSec'] ?? colSec) as String; gst = d('gst', gst);
    wind = d('wind', wind); cp = d('cp', cp); fy = d('fy', fy);
  }
}
