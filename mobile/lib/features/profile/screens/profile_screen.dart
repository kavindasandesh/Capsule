import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../../core/config/env.dart';
import '../../../core/theme/app_colors.dart';
import '../../../data/models/user_model.dart';
import '../../../shared/widgets/app_button.dart';
import '../../../shared/widgets/status_chip.dart';
import '../../auth/controllers/auth_controller.dart';

/// Profile screen displaying real user details, role toggles, and logout.
class ProfileScreen extends StatelessWidget {
  const ProfileScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthController>();
    final user = auth.currentUser;

    final hasBothRoles = user != null &&
        (user.roles.contains(UserRole.patient) &&
            (user.roles.contains(UserRole.donor) ||
                user.roles.contains(UserRole.pharmacy)));

    return Scaffold(
      backgroundColor: AppColors.backgroundLight,
      appBar: AppBar(
        automaticallyImplyLeading: false,
        title: const Text(
          'Profile',
          style: TextStyle(
            fontFamily: 'PlusJakartaSans',
            fontSize: 22,
            fontWeight: FontWeight.w800,
            color: AppColors.textPrimaryLight,
          ),
        ),
        backgroundColor: Colors.white,
      ),
      body: SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.symmetric(horizontal: 20.0, vertical: 16.0),
          child: Column(
            children: [
              // User Avatar & Name
              Center(
                child: Column(
                  children: [
                    Stack(
                      children: [
                        Container(
                          width: 80,
                          height: 80,
                          decoration: const BoxDecoration(
                            color: AppColors.primary,
                            shape: BoxShape.circle,
                          ),
                          child: Center(
                            child: Text(
                              (user?.name.isNotEmpty ?? false)
                                  ? user!.name[0].toUpperCase()
                                  : 'U',
                              style: const TextStyle(
                                fontFamily: 'PlusJakartaSans',
                                fontSize: 32,
                                fontWeight: FontWeight.w800,
                                color: Colors.white,
                              ),
                            ),
                          ),
                        ),
                        if (user?.status == UserStatus.approved)
                          Positioned(
                            bottom: 0,
                            right: 0,
                            child: Container(
                              width: 24,
                              height: 24,
                              decoration: const BoxDecoration(
                                color: AppColors.success,
                                shape: BoxShape.circle,
                              ),
                              child: const Icon(Icons.check, size: 15, color: Colors.white),
                            ),
                          ),
                      ],
                    ),
                    const SizedBox(height: 12),
                    Text(
                      user?.name ?? 'Guest User',
                      style: const TextStyle(
                        fontFamily: 'PlusJakartaSans',
                        fontSize: 18,
                        fontWeight: FontWeight.w800,
                        color: AppColors.textPrimaryLight,
                      ),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      user?.email ?? 'No email linked',
                      style: const TextStyle(
                        fontFamily: 'PlusJakartaSans',
                        fontSize: 13,
                        color: AppColors.textSecondaryLight,
                      ),
                    ),
                    const SizedBox(height: 8),
                    StatusChip(
                      label: '${user?.activeRole.label ?? "Patient"} · ${user?.district ?? "Sri Lanka"}',
                      tone: user?.status == UserStatus.approved
                          ? StatusTone.success
                          : StatusTone.warning,
                      showDot: true,
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 24),

              // Dual-role Switcher (shown only when user actually holds both Patient & Donor roles)
              if (hasBothRoles) ...[
                Container(
                  padding: const EdgeInsets.all(16),
                  decoration: BoxDecoration(
                    color: Colors.white,
                    borderRadius: BorderRadius.circular(16),
                    border: Border.all(color: AppColors.borderLight),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      const Text(
                        'ROLE MODE',
                        style: TextStyle(
                          fontFamily: 'PlusJakartaSans',
                          fontSize: 11,
                          fontWeight: FontWeight.w700,
                          letterSpacing: 0.5,
                          color: AppColors.textSecondaryLight,
                        ),
                      ),
                      const SizedBox(height: 10),
                      _RoleNavTile(
                        title: user.activeRole == UserRole.patient
                            ? 'Switch to Donor Mode'
                            : 'Switch to Patient Mode',
                        subtitle: user.activeRole == UserRole.patient
                            ? 'List medicines and manage donor requests'
                            : 'Search medicines and manage claims',
                        icon: user.activeRole == UserRole.patient
                            ? Icons.volunteer_activism_outlined
                            : Icons.person_outline,
                        onTap: () {
                          final target = user.activeRole == UserRole.patient
                              ? UserRole.donor
                              : UserRole.patient;
                          auth.switchActiveRole(target);
                        },
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 18),
              ],

              // Demo Interface Navigation Cards (Switch Roles - visible ONLY when Env.demoMode is true)
              if (Env.demoMode) ...[
                Container(
                  padding: const EdgeInsets.all(16),
                  decoration: BoxDecoration(
                    color: Colors.white,
                    borderRadius: BorderRadius.circular(16),
                    border: Border.all(color: AppColors.borderLight),
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      const Text(
                        'SWITCH DEMO VIEW',
                        style: TextStyle(
                          fontFamily: 'PlusJakartaSans',
                          fontSize: 11,
                          fontWeight: FontWeight.w700,
                          letterSpacing: 0.5,
                          color: AppColors.textSecondaryLight,
                        ),
                      ),
                      const SizedBox(height: 10),
                      _RoleNavTile(
                        title: 'Patient View (Nimal Perera)',
                        subtitle: 'Active Rx, Smart Matches, Claiming',
                        icon: Icons.person_outline,
                        onTap: () => auth.switchActiveRole(UserRole.patient),
                      ),
                      const Divider(height: 16),
                      _RoleNavTile(
                        title: 'Donor View (Nevini Fernando)',
                        subtitle: 'Listings, 12/9 Stats, Donate form',
                        icon: Icons.volunteer_activism_outlined,
                        onTap: () => auth.switchActiveRole(UserRole.donor),
                      ),
                      const Divider(height: 16),
                      _RoleNavTile(
                        title: 'Doctor View (Dr. Sarah Connor)',
                        subtitle: 'Prescription Verification Portal',
                        icon: Icons.medical_services_outlined,
                        onTap: () => auth.switchActiveRole(UserRole.doctor),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 24),
              ],

              // Sign Out Button
              AppButton(
                text: 'Sign Out',
                variant: AppButtonVariant.outline,
                isLoading: auth.isLoading,
                onPressed: () async {
                  await auth.logout();
                },
              ),
              const SizedBox(height: 16),
            ],
          ),
        ),
      ),
    );
  }
}

class _RoleNavTile extends StatelessWidget {
  final String title;
  final String subtitle;
  final IconData icon;
  final VoidCallback onTap;

  const _RoleNavTile({
    required this.title,
    required this.subtitle,
    required this.icon,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(10),
      child: Padding(
        padding: const EdgeInsets.symmetric(vertical: 4),
        child: Row(
          children: [
            Container(
              width: 36,
              height: 36,
              decoration: const BoxDecoration(
                color: AppColors.surfaceSecondaryLight,
                shape: BoxShape.circle,
              ),
              child: Icon(icon, size: 18, color: AppColors.primary),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    title,
                    style: const TextStyle(
                      fontFamily: 'PlusJakartaSans',
                      fontSize: 13,
                      fontWeight: FontWeight.w700,
                      color: AppColors.textPrimaryLight,
                    ),
                  ),
                  Text(
                    subtitle,
                    style: const TextStyle(
                      fontFamily: 'PlusJakartaSans',
                      fontSize: 11,
                      color: AppColors.textSecondaryLight,
                    ),
                  ),
                ],
              ),
            ),
            const Icon(Icons.arrow_forward_ios, size: 13, color: AppColors.textSecondaryLight),
          ],
        ),
      ),
    );
  }
}
