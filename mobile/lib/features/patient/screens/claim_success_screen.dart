import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import '../../../core/router/app_router.dart';
import '../../../core/theme/app_colors.dart';
import '../../../data/models/claim_request_model.dart';
import '../../../shared/widgets/app_button.dart';
import '../../../shared/widgets/status_chip.dart';
import '../../../shared/widgets/step_row.dart';
import '../controllers/patient_controller.dart';

/// Screen 8: "Claim sent!" with real claim summary and 4-step handover progress.
class ClaimSuccessScreen extends StatelessWidget {
  final String? claimId;

  const ClaimSuccessScreen({super.key, this.claimId});

  @override
  Widget build(BuildContext context) {
    final patientCtrl = context.watch<PatientController>();
    final claim = patientCtrl.claims.firstWhere(
      (c) => c.id == claimId,
      orElse: () => patientCtrl.claims.isNotEmpty
          ? patientCtrl.claims.first
          : ClaimRequestModel(
              id: claimId ?? 'CLM-101',
              patientId: 'patient-1',
              patientLabel: 'Patient #P-101',
              listingId: 'med-101',
              medicineLabel: 'Imatinib 400 mg',
              quantity: 30,
              status: ClaimStatus.adminReview,
              requestDate: DateTime.now(),
            ),
    );

    return Scaffold(
      backgroundColor: Colors.white,
      appBar: AppBar(
        automaticallyImplyLeading: false,
        backgroundColor: Colors.white,
      ),
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 24.0, vertical: 8.0),
          child: Column(
            children: [
              Expanded(
                child: SingleChildScrollView(
                  child: Column(
                    children: [
                      const SizedBox(height: 12),
                      // 1. Success Circle Check
                      Container(
                        width: 76,
                        height: 76,
                        decoration: const BoxDecoration(
                          color: AppColors.surfaceSecondaryLight,
                          shape: BoxShape.circle,
                        ),
                        child: const Center(
                          child: Icon(Icons.check, size: 40, color: AppColors.primary),
                        ),
                      ),
                      const SizedBox(height: 20),

                      // 2. Title & Subtitle
                      const Text(
                        'Claim sent!',
                        style: TextStyle(
                          fontFamily: 'PlusJakartaSans',
                          fontSize: 24,
                          fontWeight: FontWeight.w800,
                          color: AppColors.textPrimaryLight,
                        ),
                      ),
                      const SizedBox(height: 6),
                      const Text(
                        'An admin will review both sides before the\nhandover is arranged.',
                        textAlign: TextAlign.center,
                        style: TextStyle(
                          fontFamily: 'PlusJakartaSans',
                          fontSize: 13,
                          color: AppColors.textSecondaryLight,
                          height: 1.4,
                        ),
                      ),
                      const SizedBox(height: 24),

                      // 3. Claimed Medicine Summary Card
                      Container(
                        padding: const EdgeInsets.all(16),
                        decoration: BoxDecoration(
                          color: Colors.white,
                          borderRadius: BorderRadius.circular(16),
                          border: Border.all(color: AppColors.borderLight),
                        ),
                        child: Column(
                          children: [
                            Row(
                              children: [
                                Container(
                                  padding: const EdgeInsets.all(8),
                                  decoration: BoxDecoration(
                                    color: AppColors.surfaceSecondaryLight,
                                    borderRadius: BorderRadius.circular(10),
                                  ),
                                  child: const Icon(
                                    Icons.medication_outlined,
                                    color: AppColors.primary,
                                    size: 20,
                                  ),
                                ),
                                const SizedBox(width: 12),
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment: CrossAxisAlignment.start,
                                    children: [
                                      Text(
                                        '${claim.medicineLabel} · ${claim.quantity} units',
                                        style: const TextStyle(
                                          fontFamily: 'PlusJakartaSans',
                                          fontSize: 14,
                                          fontWeight: FontWeight.w700,
                                          color: AppColors.textPrimaryLight,
                                        ),
                                      ),
                                      const SizedBox(height: 2),
                                      const Text(
                                        'Pickup handover (off-app)',
                                        style: TextStyle(
                                          fontFamily: 'PlusJakartaSans',
                                          fontSize: 12,
                                          color: AppColors.textSecondaryLight,
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                              ],
                            ),
                            const Divider(height: 24, color: AppColors.borderLight),
                            Row(
                              mainAxisAlignment: MainAxisAlignment.spaceBetween,
                              children: [
                                Text(
                                  'Request #${claim.id}',
                                  style: const TextStyle(
                                    fontFamily: 'PlusJakartaSans',
                                    fontSize: 12,
                                    fontWeight: FontWeight.w600,
                                    color: AppColors.textSecondaryLight,
                                  ),
                                ),
                                StatusChip.claimStatus(claim.status),
                              ],
                            ),
                          ],
                        ),
                      ),
                      const SizedBox(height: 28),

                      // 4. 4-Step Handover Timeline
                      StepRow(
                        steps: [
                          const StepItem(
                            title: 'Claim sent',
                            subtitle: 'You requested this medicine',
                            state: CapsuleStepState.completed,
                          ),
                          StepItem(
                            title: 'Admin approval',
                            subtitle: 'Admin reviews prescription & identity',
                            state: claim.status == ClaimStatus.approved
                                ? CapsuleStepState.completed
                                : CapsuleStepState.active,
                          ),
                          StepItem(
                            title: 'Handover arranged',
                            subtitle: 'Pickup details shared upon approval',
                            state: (claim.status == ClaimStatus.handedOver ||
                                    claim.status == ClaimStatus.completed)
                                ? CapsuleStepState.completed
                                : (claim.status == ClaimStatus.approved
                                    ? CapsuleStepState.active
                                    : CapsuleStepState.pending),
                          ),
                          StepItem(
                            title: 'Both confirm completion',
                            subtitle: 'Confirm receipt of the medicine',
                            state: claim.status == ClaimStatus.completed
                                ? CapsuleStepState.completed
                                : CapsuleStepState.pending,
                          ),
                        ],
                      ),
                      const SizedBox(height: 20),
                    ],
                  ),
                ),
              ),

              // 5. Back to Home Button
              AppButton(
                text: 'Back to home',
                onPressed: () => context.go(AppRoutes.patientHome),
              ),
              const SizedBox(height: 12),
            ],
          ),
        ),
      ),
    );
  }
}
