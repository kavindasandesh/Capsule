import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';

import 'core/config/app_providers.dart';
import 'core/config/env.dart';
import 'core/router/app_router.dart';
import 'core/theme/app_theme.dart';
import 'features/auth/controllers/auth_controller.dart';

/// Root CAPSULE application widget.
/// Configures routing, dependency injection, themes, and application settings.
class CapsuleApp extends StatelessWidget {
  const CapsuleApp({super.key});

  @override
  Widget build(BuildContext context) {
    return AppProviders(
      child: Builder(
        builder: (ctx) {
          final auth = ctx.read<AuthController>();
          return _CapsuleMaterialApp(auth: auth);
        },
      ),
    );
  }
}

class _CapsuleMaterialApp extends StatefulWidget {
  final AuthController auth;
  const _CapsuleMaterialApp({required this.auth});

  @override
  State<_CapsuleMaterialApp> createState() => _CapsuleMaterialAppState();
}

class _CapsuleMaterialAppState extends State<_CapsuleMaterialApp> {
  late final GoRouter _router = AppRouter.create(widget.auth);

  @override
  Widget build(BuildContext context) {
    return MaterialApp.router(
      title: Env.appName,
      debugShowCheckedModeBanner: false,
      theme: AppTheme.lightTheme,
      themeMode: ThemeMode.light,
      routerConfig: _router,
    );
  }
}
