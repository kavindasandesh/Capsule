import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../data/repositories/api_admin_audit_repository.dart';
import '../../data/repositories/api_admin_auth_repository.dart';
import '../../data/repositories/api_admin_catalog_repository.dart';
import '../../data/repositories/api_admin_claims_repository.dart';
import '../../data/repositories/api_admin_dashboard_repository.dart';
import '../../data/repositories/api_admin_listings_repository.dart';
import '../../data/repositories/api_admin_prescriptions_repository.dart';
import '../../data/repositories/api_admin_reports_repository.dart';
import '../../data/repositories/api_admin_users_repository.dart';
import '../../features/auth/auth_controller.dart';

/// Top-level dependency injection for all Admin Web repositories and controllers.
class AdminAppProviders extends StatelessWidget {
  final Widget child;

  const AdminAppProviders({super.key, required this.child});

  @override
  Widget build(BuildContext context) {
    return MultiProvider(
      providers: [
        Provider<ApiAdminAuthRepository>(create: (_) => ApiAdminAuthRepository()),
        Provider<ApiAdminDashboardRepository>(
            create: (_) => ApiAdminDashboardRepository()),
        Provider<ApiAdminUsersRepository>(
            create: (_) => ApiAdminUsersRepository()),
        Provider<ApiAdminPrescriptionsRepository>(
            create: (_) => ApiAdminPrescriptionsRepository()),
        Provider<ApiAdminListingsRepository>(
            create: (_) => ApiAdminListingsRepository()),
        Provider<ApiAdminClaimsRepository>(
            create: (_) => ApiAdminClaimsRepository()),
        Provider<ApiAdminCatalogRepository>(
            create: (_) => ApiAdminCatalogRepository()),
        Provider<ApiAdminReportsRepository>(
            create: (_) => ApiAdminReportsRepository()),
        Provider<ApiAdminAuditRepository>(
            create: (_) => ApiAdminAuditRepository()),
        ChangeNotifierProvider<AdminAuthController>(
          create: (ctx) => AdminAuthController(
            authRepository: ctx.read<ApiAdminAuthRepository>(),
          )..restoreSession(),
        ),
      ],
      child: child,
    );
  }
}
