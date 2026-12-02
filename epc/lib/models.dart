enum StageStatus { pending, active, done }

class Stage {
  String name;
  String group; // Engineering, Procurement, Construction
  StageStatus status;
  String date;
  String notes;
  List<String> photos;
  Stage(this.name, this.group, {this.status = StageStatus.pending, this.date = '', this.notes = '', List<String>? photos})
      : photos = photos ?? [];

  Map<String, dynamic> toJson() => {
        'name': name, 'group': group, 'status': status.index, 'date': date, 'notes': notes, 'photos': photos,
      };
  factory Stage.fromJson(Map<String, dynamic> j) => Stage(
        j['name'] as String, j['group'] as String,
        status: StageStatus.values[(j['status'] as num).toInt().clamp(0, 2)],
        date: (j['date'] ?? '') as String, notes: (j['notes'] ?? '') as String,
        photos: ((j['photos'] ?? []) as List).map((e) => e.toString()).toList(),
      );
}

class Payment {
  String label;
  double amount;
  bool received;
  String date;
  Payment(this.label, this.amount, {this.received = false, this.date = ''});
  Map<String, dynamic> toJson() => {'label': label, 'amount': amount, 'received': received, 'date': date};
  factory Payment.fromJson(Map<String, dynamic> j) => Payment(
        j['label'] as String, (j['amount'] as num).toDouble(),
        received: (j['received'] ?? false) as bool, date: (j['date'] ?? '') as String,
      );
}

class Dispatch {
  String item;
  String qty;
  String vehicle;
  String date;
  int status; // 0 planned, 1 in transit, 2 delivered
  Dispatch(this.item, this.qty, this.vehicle, this.date, {this.status = 0});
  static const statusNames = ['Planned', 'In transit', 'Delivered'];
  Map<String, dynamic> toJson() => {'item': item, 'qty': qty, 'vehicle': vehicle, 'date': date, 'status': status};
  factory Dispatch.fromJson(Map<String, dynamic> j) => Dispatch(
        j['item'] as String, (j['qty'] ?? '') as String, (j['vehicle'] ?? '') as String, (j['date'] ?? '') as String,
        status: ((j['status'] ?? 0) as num).toInt().clamp(0, 2),
      );
}

const engineeringStages = [
  'Site visit booked', 'Location pinned on map', 'Photos and videos collected', 'Roof and surroundings dimensions',
  'Shade objects identified', 'Roof drawing (AutoCAD reference)', 'Structure design', 'Panel placement layout',
  'Shading analysis (PVsyst reference)', 'Design approved',
];
const procurementStages = [
  'Bill of materials from design', 'Rafters, purlins and bases counted', 'Bolts and cable lengths counted',
  'Vendor quotes collected', 'Vendors compared (cost and quality)', 'Proposal prepared', 'Level 1 approval', 'Level 2 approval',
  'Purchase order placed',
];
const constructionStages = [
  'Quotation sent', 'Quotation accepted', 'Loan or full payment confirmed', 'Material dispatched', 'Material received at site',
  'Foundation and base work', 'Structure erection', 'Panel installation', 'DC and AC cabling', 'Inverter and earthing',
  'Net metering and Discom approval', 'Commissioning', 'Handover to customer', 'Detailed project report issued',
];

class Project {
  String id;
  String name;
  String client;
  String phone;
  String address;
  double? lat;
  double? lon;
  double kwp;
  double quote;
  String payMode; // full or loan
  String bank;
  double loanAmount;
  int loanStage; // 0 not applied, 1 applied, 2 sanctioned, 3 disbursed
  List<Stage> stages;
  List<Payment> payments;
  List<Dispatch> dispatches;
  List<String> approvals; // log lines
  Project({
    required this.id, required this.name, this.client = '', this.phone = '', this.address = '', this.lat, this.lon,
    this.kwp = 0, this.quote = 0, this.payMode = 'full', this.bank = '', this.loanAmount = 0, this.loanStage = 0,
    List<Stage>? stages, List<Payment>? payments, List<Dispatch>? dispatches, List<String>? approvals,
  })  : stages = stages ?? [],
        payments = payments ?? [],
        dispatches = dispatches ?? [],
        approvals = approvals ?? [];

  factory Project.create({
    required String name, String client = '', String phone = '', String address = '', double? lat, double? lon,
    double kwp = 0, double quote = 0,
  }) {
    final p = Project(
      id: DateTime.now().microsecondsSinceEpoch.toString(), name: name, client: client, phone: phone, address: address,
      lat: lat, lon: lon, kwp: kwp, quote: quote,
    );
    p.stages = [
      ...engineeringStages.map((s) => Stage(s, 'Engineering')),
      ...procurementStages.map((s) => Stage(s, 'Procurement')),
      ...constructionStages.map((s) => Stage(s, 'Construction')),
    ];
    p.resetMilestones();
    return p;
  }

  void resetMilestones() {
    payments = [
      Payment('Advance with order', quote * 0.30),
      Payment('On material dispatch', quote * 0.40),
      Payment('On installation complete', quote * 0.20),
      Payment('On commissioning', quote * 0.10),
    ];
  }

  List<Stage> group(String g) => stages.where((s) => s.group == g).toList();
  double progress(String g) {
    final l = group(g);
    if (l.isEmpty) return 0;
    return l.where((s) => s.status == StageStatus.done).length / l.length;
  }

  double get overall => stages.isEmpty ? 0 : stages.where((s) => s.status == StageStatus.done).length / stages.length;
  double get received => payments.where((p) => p.received).fold(0.0, (a, p) => a + p.amount);
  double get balance => quote - received;

  Map<String, dynamic> toJson() => {
        'id': id, 'name': name, 'client': client, 'phone': phone, 'address': address, 'lat': lat, 'lon': lon, 'kwp': kwp,
        'quote': quote, 'payMode': payMode, 'bank': bank, 'loanAmount': loanAmount, 'loanStage': loanStage,
        'stages': stages.map((e) => e.toJson()).toList(), 'payments': payments.map((e) => e.toJson()).toList(),
        'dispatches': dispatches.map((e) => e.toJson()).toList(), 'approvals': approvals,
      };
  factory Project.fromJson(Map<String, dynamic> j) => Project(
        id: j['id'] as String, name: j['name'] as String, client: (j['client'] ?? '') as String, phone: (j['phone'] ?? '') as String,
        address: (j['address'] ?? '') as String, lat: (j['lat'] as num?)?.toDouble(), lon: (j['lon'] as num?)?.toDouble(),
        kwp: ((j['kwp'] ?? 0) as num).toDouble(), quote: ((j['quote'] ?? 0) as num).toDouble(),
        payMode: (j['payMode'] ?? 'full') as String, bank: (j['bank'] ?? '') as String,
        loanAmount: ((j['loanAmount'] ?? 0) as num).toDouble(), loanStage: ((j['loanStage'] ?? 0) as num).toInt(),
        stages: ((j['stages'] ?? []) as List).map((e) => Stage.fromJson(Map<String, dynamic>.from(e as Map))).toList(),
        payments: ((j['payments'] ?? []) as List).map((e) => Payment.fromJson(Map<String, dynamic>.from(e as Map))).toList(),
        dispatches: ((j['dispatches'] ?? []) as List).map((e) => Dispatch.fromJson(Map<String, dynamic>.from(e as Map))).toList(),
        approvals: ((j['approvals'] ?? []) as List).map((e) => e.toString()).toList(),
      );
}

String inr(double v) {
  final neg = v < 0;
  final s = v.abs().round().toString();
  String out;
  if (s.length <= 3) {
    out = s;
  } else {
    final last3 = s.substring(s.length - 3);
    var rest = s.substring(0, s.length - 3);
    final parts = <String>[];
    while (rest.length > 2) {
      parts.insert(0, rest.substring(rest.length - 2));
      rest = rest.substring(0, rest.length - 2);
    }
    if (rest.isNotEmpty) parts.insert(0, rest);
    out = '${parts.join(',')},$last3';
  }
  return '${neg ? '-' : ''}Rs. $out';
}

String today() {
  final d = DateTime.now();
  return '${d.day.toString().padLeft(2, '0')}-${d.month.toString().padLeft(2, '0')}-${d.year}';
}
