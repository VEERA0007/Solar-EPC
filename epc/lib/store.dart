import 'dart:convert';
import 'package:flutter/foundation.dart';
import 'package:shared_preferences/shared_preferences.dart';
import 'models.dart';
import 'settings.dart';

class Store extends ChangeNotifier {
  List<Project> projects = [];
  bool permsAsked = false;
  bool ready = false;
  final Settings settings = Settings();
  SharedPreferences? _p;

  Future<void> load() async {
    _p = await SharedPreferences.getInstance();
    permsAsked = _p!.getBool('permsAsked') ?? false;
    final rs = _p!.getString('settings');
    if (rs != null) {
      try { settings.apply(Map<String, dynamic>.from(jsonDecode(rs) as Map)); } catch (_) {}
    }
    final raw = _p!.getString('projects');
    if (raw != null) {
      try {
        projects = (jsonDecode(raw) as List).map((e) => Project.fromJson(Map<String, dynamic>.from(e as Map))).toList();
      } catch (_) {
        projects = [];
      }
    }
    ready = true;
    notifyListeners();
  }

  Future<void> markPermsAsked() async {
    permsAsked = true;
    await _p?.setBool('permsAsked', true);
    notifyListeners();
  }

  void add(Project p) {
    projects.insert(0, p);
    save();
  }

  void remove(Project p) {
    projects.removeWhere((e) => e.id == p.id);
    save();
  }

  void saveSettings() {
    _p?.setString('settings', jsonEncode(settings.toJson()));
    notifyListeners();
  }

  void save() {
    _p?.setString('projects', jsonEncode(projects.map((e) => e.toJson()).toList()));
    notifyListeners();
  }
}
