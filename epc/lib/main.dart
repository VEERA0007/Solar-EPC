import 'package:flutter/material.dart';
import 'home.dart';
import 'permissions_page.dart';
import 'store.dart';

final store = Store();

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  runApp(const EpcApp());
}

class EpcApp extends StatelessWidget {
  const EpcApp({super.key});
  @override
  Widget build(BuildContext context) {
    const amber = Color(0xFFFFB020);
    return ListenableBuilder(listenable: store, builder: (context, _) => MaterialApp(
      title: 'SolarFrame EPC',
      debugShowCheckedModeBanner: false,
      themeMode: store.settings.theme == 1 ? ThemeMode.light : store.settings.theme == 2 ? ThemeMode.dark : ThemeMode.system,
      theme: ThemeData(useMaterial3: true, colorScheme: ColorScheme.fromSeed(seedColor: amber, brightness: Brightness.light)),
      darkTheme: ThemeData(useMaterial3: true, colorScheme: ColorScheme.fromSeed(seedColor: amber, brightness: Brightness.dark)),
      home: const Gate(),
    ));
  }
}

class Gate extends StatefulWidget {
  const Gate({super.key});
  @override
  State<Gate> createState() => _GateState();
}

class _GateState extends State<Gate> {
  @override
  void initState() {
    super.initState();
    store.load();
  }

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: store,
      builder: (context, _) {
        if (!store.ready) return const Scaffold(body: Center(child: CircularProgressIndicator()));
        if (!store.permsAsked) return PermissionsPage(onDone: store.markPermsAsked);
        return const HomePage();
      },
    );
  }
}
