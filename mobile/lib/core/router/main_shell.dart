import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import '../../data/models/user_model.dart';
import '../../features/auth/controllers/auth_controller.dart';
import '../../shared/widgets/capsule_bottom_nav.dart';
import 'app_router.dart';

/// Persistent shell container hosting [CapsuleBottomNav] for primary tab pages.
class MainShell extends StatelessWidget {
  final Widget child;
  final String location;

  const MainShell({
    super.key,
    required this.child,
    required this.location,
  });

  CapsuleNavTab _computeCurrentTab(String loc) {
    if (loc.startsWith(AppRoutes.notifications)) {
      return CapsuleNavTab.alerts;
    }
    if (loc.startsWith(AppRoutes.profile)) {
      return CapsuleNavTab.profile;
    }
    if (loc.startsWith(AppRoutes.smartMatches) ||
        loc.startsWith(AppRoutes.listMedicine) ||
        loc.startsWith('/donor/donate')) {
      return CapsuleNavTab.medicines;
    }
    return CapsuleNavTab.home;
  }

  void _onTabSelected(BuildContext context, CapsuleNavTab tab) {
    final auth = context.read<AuthController>();
    final role = auth.currentUser?.activeRole ?? UserRole.patient;

    switch (tab) {
      case CapsuleNavTab.home:
        if (role == UserRole.doctor) {
          context.go(AppRoutes.doctorHome);
        } else if (role == UserRole.donor || role == UserRole.pharmacy) {
          context.go(AppRoutes.donorHome);
        } else {
          context.go(AppRoutes.patientHome);
        }
        break;

      case CapsuleNavTab.medicines:
        if (role == UserRole.doctor) {
          context.go(AppRoutes.doctorHome);
        } else if (role == UserRole.donor || role == UserRole.pharmacy) {
          context.go(AppRoutes.listMedicine);
        } else {
          context.go(AppRoutes.smartMatches);
        }
        break;

      case CapsuleNavTab.alerts:
        context.go(AppRoutes.notifications);
        break;

      case CapsuleNavTab.profile:
        context.go(AppRoutes.profile);
        break;
    }
  }

  @override
  Widget build(BuildContext context) {
    final currentTab = _computeCurrentTab(location);

    return Scaffold(
      body: child,
      bottomNavigationBar: CapsuleBottomNav(
        currentTab: currentTab,
        onTabSelected: (tab) => _onTabSelected(context, tab),
      ),
    );
  }
}
