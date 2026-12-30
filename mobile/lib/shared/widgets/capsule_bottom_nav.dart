import 'package:flutter/material.dart';
import '../../core/theme/app_colors.dart';

enum CapsuleNavTab { home, medicines, alerts, profile }

/// Bottom Navigation Bar matching the exact variants shown in Image 3.
class CapsuleBottomNav extends StatelessWidget {
  final CapsuleNavTab currentTab;
  final ValueChanged<CapsuleNavTab> onTabSelected;

  const CapsuleBottomNav({
    super.key,
    required this.currentTab,
    required this.onTabSelected,
  });

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: const BoxDecoration(
        color: Colors.white,
        border: Border(
          top: BorderSide(color: AppColors.borderLight, width: 1),
        ),
      ),
      padding: const EdgeInsets.symmetric(vertical: 8),
      child: SafeArea(
        top: false,
        child: Row(
          mainAxisAlignment: MainAxisAlignment.spaceAround,
          children: [
            _NavItem(
              label: 'Home',
              icon: Icons.home_outlined,
              activeIcon: Icons.home_filled,
              isSelected: currentTab == CapsuleNavTab.home,
              onTap: () => onTabSelected(CapsuleNavTab.home),
            ),
            _NavItem(
              label: 'Medicines',
              icon: Icons.medication_outlined,
              activeIcon: Icons.medication,
              isSelected: currentTab == CapsuleNavTab.medicines,
              onTap: () => onTabSelected(CapsuleNavTab.medicines),
            ),
            _NavItem(
              label: 'Alerts',
              icon: Icons.notifications_outlined,
              activeIcon: Icons.notifications,
              isSelected: currentTab == CapsuleNavTab.alerts,
              onTap: () => onTabSelected(CapsuleNavTab.alerts),
            ),
            _NavItem(
              label: 'Profile',
              icon: Icons.person_outline,
              activeIcon: Icons.person,
              isSelected: currentTab == CapsuleNavTab.profile,
              onTap: () => onTabSelected(CapsuleNavTab.profile),
            ),
          ],
        ),
      ),
    );
  }
}

class _NavItem extends StatelessWidget {
  final String label;
  final IconData icon;
  final IconData activeIcon;
  final bool isSelected;
  final VoidCallback onTap;

  const _NavItem({
    required this.label,
    required this.icon,
    required this.activeIcon,
    required this.isSelected,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(16),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 4),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Container(
              padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 4),
              decoration: BoxDecoration(
                color: isSelected
                    ? AppColors.surfaceSecondaryLight
                    : Colors.transparent,
                borderRadius: BorderRadius.circular(100),
              ),
              child: Icon(
                isSelected ? activeIcon : icon,
                color: isSelected
                    ? AppColors.primary
                    : AppColors.textSecondaryLight,
                size: 24,
              ),
            ),
            const SizedBox(height: 3),
            Text(
              label,
              style: TextStyle(
                fontFamily: 'PlusJakartaSans',
                fontSize: 12,
                fontWeight: isSelected ? FontWeight.w700 : FontWeight.w500,
                color: isSelected
                    ? AppColors.primary
                    : AppColors.textSecondaryLight,
              ),
            ),
          ],
        ),
      ),
    );
  }
}
