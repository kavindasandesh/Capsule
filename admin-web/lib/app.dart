import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import 'core/config/app_providers.dart';
import 'core/router/app_router.dart';
import 'core/theme/app_theme.dart';
import 'features/auth/auth_controller.dart';

class CapsuleAdminApp extends StatelessWidget {
  const CapsuleAdminApp({super.key});

  @override
  Widget build(BuildContext context) {
    return const AdminAppProviders(
      child: _AdminRouterHost(),
    );
  }
}

class _AdminRouterHost extends StatefulWidget {
  const _AdminRouterHost();

  @override
  State<_AdminRouterHost> createState() => _AdminRouterHostState();
}

class _AdminRouterHostState extends State<_AdminRouterHost> {
  late final GoRouter _router;

  @override
  void initState() {
    super.initState();
    _router = AdminAppRouter.create(context.read<AdminAuthController>());
  }

  @override
  void dispose() {
    _router.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AdminAuthController>();
    if (auth.isRestoring) {
      return MaterialApp(
        title: 'CAPSULE Admin Panel',
        debugShowCheckedModeBanner: false,
        theme: AppTheme.light,
        home: const Scaffold(
          body: Center(child: CircularProgressIndicator()),
        ),
      );
    }

    return MaterialApp.router(
      title: 'CAPSULE Admin Panel',
      debugShowCheckedModeBanner: false,
      theme: AppTheme.light,
      routerConfig: _router,
    );
  }
}
