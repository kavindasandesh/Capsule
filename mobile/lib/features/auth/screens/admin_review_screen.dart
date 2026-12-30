import 'dart:async';
import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../../core/config/env.dart';
import '../../../core/theme/app_colors.dart';
import '../../../data/models/user_model.dart';
import '../../../shared/widgets/app_button.dart';
import '../../../shared/widgets/status_chip.dart';
import '../../../shared/widgets/step_row.dart';
import '../controllers/auth_controller.dart';

/// Screen 4: "Admin is reviewing" screen with vertical 4-step progress and real-time polling.
class AdminReviewScreen extends StatefulWidget {
  final UserRole role;

  const AdminReviewScreen({
    super.key,
    this.role = UserRole.patient,
  });

  @override
  State<AdminReviewScreen> createState() => _AdminReviewScreenState();
}

class _AdminReviewScreenState extends State<AdminReviewScreen> {
  Timer? _pollingTimer;

  @override
  void initState() {
    super.initState();
    // Poll status every 15 seconds while waiting for admin review
    _pollingTimer = Timer.periodic(const Duration(seconds: 15), (_) {
      if (mounted) {
        context.read<AuthController>().refreshStatus();
      }
    });
  }

  @override
  void dispose() {
    _pollingTimer?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthController>();
    final user = auth.currentUser;
    final isApproved = user?.status == UserStatus.approved;

    return Scaffold(
      backgroundColor: Colors.white,
      appBar: AppBar(
        automaticallyImplyLeading: false,
        backgroundColor: Colors.white,
        actions: [
          IconButton(
            icon: const Icon(Icons.refresh, color: AppColors.primary),
            tooltip: 'Check review status',
            onPressed: () => context.read<AuthController>().refreshStatus(),
          ),
        ],
      ),
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 24.0, vertical: 8.0),
          child: Column(
            children: [
              const SizedBox(height: 8),

              // Shield circular badge
              Container(
                width: 68,
                height: 68,
                decoration: const BoxDecoration(
                  color: AppColors.surfaceSecondaryLight,
                  shape: BoxShape.circle,
                ),
                child: const Center(
                  child: Icon(
                    Icons.security,
                    size: 34,
                    color: AppColors.primary,
                  ),
                ),
              ),
              const SizedBox(height: 20),

              const Text(
                'Admin is reviewing',
                style: TextStyle(
                  fontFamily: 'PlusJakartaSans',
                  fontSize: 22,
                  fontWeight: FontWeight.w800,
                  color: AppColors.textPrimaryLight,
                ),
              ),
              const SizedBox(height: 8),
              const Text(
                "We're checking your credentials and documents. You'll get a notification as soon as you're approved.",
                textAlign: TextAlign.center,
                style: TextStyle(
                  fontFamily: 'PlusJakartaSans',
                  fontSize: 13,
                  color: AppColors.textSecondaryLight,
                  height: 1.4,
                ),
              ),
              const SizedBox(height: 14),

              // Status badge
              StatusChip(
                label: isApproved ? 'Approved by Admin' : 'Usually within 24 hours',
                tone: isApproved ? StatusTone.success : StatusTone.warning,
              ),
              const SizedBox(height: 28),

              // Stepper Card showing real status
              Container(
                padding: const EdgeInsets.all(20),
                decoration: BoxDecoration(
                  color: Colors.white,
                  borderRadius: BorderRadius.circular(16),
                  border: Border.all(color: AppColors.borderLight),
                ),
                child: StepRow(
                  steps: [
                    const StepItem(
                      title: 'Documents uploaded',
                      subtitle: 'Credentials received securely',
                      state: CapsuleStepState.completed,
                    ),
                    StepItem(
                      title: 'Admin review',
                      subtitle: 'Verifying identity & registration',
                      state: isApproved
                          ? CapsuleStepState.completed
                          : CapsuleStepState.active,
                    ),
                    StepItem(
                      title: 'Doctor confirmation',
                      subtitle: 'Only if the admin requests it',
                      state: isApproved
                          ? CapsuleStepState.completed
                          : CapsuleStepState.pending,
                    ),
                    StepItem(
                      title: 'Approved',
                      subtitle: 'Access full features of CAPSULE',
                      state: isApproved
                          ? CapsuleStepState.completed
                          : CapsuleStepState.pending,
                    ),
                  ],
                ),
              ),

              const Spacer(),

              // Demo simulate approval button (visible only in demoMode)
              if (Env.demoMode) ...[
                AppButton(
                  text: 'Demo: simulate approval',
                  variant: AppButtonVariant.secondary,
                  isLoading: auth.isLoading,
                  onPressed: () async {
                    await context.read<AuthController>().simulateAdminApproval();
                  },
                ),
                const SizedBox(height: 16),
              ],
            ],
          ),
        ),
      ),
    );
  }
}
