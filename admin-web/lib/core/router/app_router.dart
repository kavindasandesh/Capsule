import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import '../../features/audit/audit_logs_screen.dart';
import '../../features/auth/auth_controller.dart';
import '../../features/auth/login_screen.dart';
import '../../features/catalog/catalog_screen.dart';
import '../../features/claims/claims_screen.dart';
import '../../features/dashboard/dashboard_screen.dart';
import '../../features/listings/listings_screen.dart';
import '../../features/prescriptions/prescriptions_screen.dart';
import '../../features/reports/reports_screen.dart';
import '../../features/users/users_screen.dart';
import 'admin_shell.dart';

/// Central GoRouter configuration for the CAPSULE Admin Web Panel.
class AdminAppRouter {
  AdminAppRouter._();

  static GoRouter create(AdminAuthController auth) {
    return GoRouter(
      initialLocation: '/dashboard',
      refreshListenable: auth,
      redirect: (context, state) {
        if (auth.isRestoring) return null;
        final isLoggedIn = auth.isAuthenticated;
        final onLogin = state.matchedLocation == '/login';

        if (!isLoggedIn && !onLogin) return '/login';
        if (isLoggedIn && onLogin) return '/dashboard';
        return null;
      },
      routes: [
        GoRoute(
          path: '/login',
          builder: (_, _) => const AdminLoginScreen(),
        ),
        ShellRoute(
          builder: (context, state, child) => AdminShell(
            currentLocation: state.matchedLocation,
            child: child,
          ),
          routes: [
            GoRoute(
              path: '/dashboard',
              builder: (_, _) => const DashboardScreen(),
            ),
            GoRoute(
              path: '/users',
              builder: (_, _) => const UsersScreen(),
            ),
            GoRoute(
              path: '/prescriptions',
              builder: (_, _) => const PrescriptionsScreen(),
            ),
            GoRoute(
              path: '/listings',
              builder: (_, _) => const ListingsScreen(),
            ),
            GoRoute(
              path: '/claims',
              builder: (_, _) => const ClaimsScreen(),
            ),
            GoRoute(
              path: '/catalog',
              builder: (_, _) => const CatalogScreen(),
            ),
            GoRoute(
              path: '/reports',
              builder: (_, _) => const ReportsScreen(),
            ),
            GoRoute(
              path: '/audit',
              builder: (_, _) => const AuditLogsScreen(),
            ),
          ],
        ),
      ],
      errorBuilder: (context, state) => Scaffold(
        body: Center(
          child: Text('Route not found: ${state.uri}'),
        ),
      ),
    );
  }
}
