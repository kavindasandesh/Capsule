import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import '../../../core/theme/app_colors.dart';
import '../../../data/models/prescription_model.dart';
import '../../../shared/widgets/app_button.dart';
import '../../../shared/widgets/authenticated_image.dart';
import '../../auth/controllers/auth_controller.dart';
import '../controllers/doctor_controller.dart';

/// Clinical review screen for doctors to inspect and validate prescriptions.
class VerifyPrescriptionScreen extends StatefulWidget {
  final String? requestId;

  const VerifyPrescriptionScreen({super.key, this.requestId});

  @override
  State<VerifyPrescriptionScreen> createState() => _VerifyPrescriptionScreenState();
}

class _VerifyPrescriptionScreenState extends State<VerifyPrescriptionScreen> {
  final _notesController = TextEditingController();

  @override
  void dispose() {
    _notesController.dispose();
    super.dispose();
  }

  Future<void> _handleDecision(PrescriptionModel rx, bool isApproved) async {
    final comment = _notesController.text.trim();

    // Comment is strictly mandatory on rejection
    if (!isApproved && comment.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('A comment/reason is mandatory when rejecting a prescription confirmation.'),
          backgroundColor: AppColors.capsuleRed,
        ),
      );
      return;
    }

    final auth = context.read<AuthController>();
    final user = auth.currentUser;
    final doctorCtrl = context.read<DoctorController>();

    if (user == null) return;

    final success = await doctorCtrl.respondToConfirmation(
      prescriptionId: rx.id,
      doctorId: user.id,
      doctorName: user.name,
      isApproved: isApproved,
      comment: comment.isNotEmpty ? comment : null,
    );

    if (!mounted) return;

    if (success) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            isApproved
                ? 'Prescription confirmed and clinical sign-off recorded.'
                : 'Prescription rejected with comment.',
          ),
          backgroundColor: isApproved ? AppColors.success : AppColors.capsuleRed,
        ),
      );
      context.pop();
    } else {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(doctorCtrl.errorMessage ?? 'Failed to submit response.'),
          backgroundColor: AppColors.capsuleRed,
        ),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final doctorCtrl = context.watch<DoctorController>();
    final matches = doctorCtrl.pendingVerifications
        .where((p) => p.id == widget.requestId)
        .toList();
    final rx = matches.isNotEmpty
        ? matches.first
        : (doctorCtrl.pendingVerifications.isNotEmpty
            ? doctorCtrl.pendingVerifications.first
            : null);

    if (rx == null) {
      return Scaffold(
        backgroundColor: Colors.white,
        appBar: AppBar(
          leading: IconButton(
            icon: const Icon(Icons.arrow_back),
            onPressed: () {
              if (context.canPop()) {
                context.pop();
              } else {
                context.go('/doctor');
              }
            },
          ),
          title: const Text('Confirm Prescription'),
          backgroundColor: Colors.white,
        ),
        body: const Center(
          child: Text(
            'No pending confirmation request found.',
            style: TextStyle(color: AppColors.textSecondaryLight),
          ),
        ),
      );
    }

    final requestedItems = rx.items
        .map((i) => '${i.genericName} ${i.strength} · ${i.dosageForm} · ${i.quantityNeeded} needed')
        .join('\n');

    return Scaffold(
      backgroundColor: Colors.white,
      appBar: AppBar(
        leading: IconButton(
          icon: const Icon(Icons.arrow_back),
          onPressed: () {
            if (context.canPop()) {
              context.pop();
            } else {
              context.go('/doctor');
            }
          },
        ),
        title: const Text(
          'Confirm Prescription',
          style: TextStyle(
            fontFamily: 'PlusJakartaSans',
            fontSize: 18,
            fontWeight: FontWeight.w700,
            color: AppColors.textPrimaryLight,
          ),
        ),
        backgroundColor: Colors.white,
      ),
      body: SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.symmetric(horizontal: 24.0, vertical: 16.0),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              // Prescription image container (supports multiple pages + pinch-to-zoom)
              if (rx.imageUrls.isEmpty)
                Container(
                  height: 220,
                  width: double.infinity,
                  decoration: BoxDecoration(
                    color: AppColors.surfaceSecondaryLight,
                    borderRadius: BorderRadius.circular(16),
                    border: Border.all(color: AppColors.borderLight),
                  ),
                  child: const Center(
                    child: Icon(
                      Icons.document_scanner_outlined,
                      size: 48,
                      color: AppColors.primary,
                    ),
                  ),
                )
              else
                SizedBox(
                  height: 260,
                  child: PageView.builder(
                    itemCount: rx.imageUrls.length,
                    itemBuilder: (context, idx) {
                      return Padding(
                        padding: EdgeInsets.only(
                          right: rx.imageUrls.length > 1 ? 8 : 0,
                        ),
                        child: Container(
                          decoration: BoxDecoration(
                            color: AppColors.surfaceSecondaryLight,
                            borderRadius: BorderRadius.circular(16),
                            border: Border.all(color: AppColors.borderLight),
                          ),
                          child: ClipRRect(
                            borderRadius: BorderRadius.circular(16),
                            child: Stack(
                              fit: StackFit.expand,
                              children: [
                                InteractiveViewer(
                                  minScale: 0.8,
                                  maxScale: 4.0,
                                  child: AuthenticatedImage(
                                    source: rx.imageUrls[idx],
                                    fit: BoxFit.contain,
                                    placeholder: const Center(
                                      child: Icon(
                                        Icons.description_outlined,
                                        size: 48,
                                        color: AppColors.primary,
                                      ),
                                    ),
                                  ),
                                ),
                                if (rx.imageUrls.length > 1)
                                  Positioned(
                                    right: 10,
                                    bottom: 10,
                                    child: Container(
                                      padding: const EdgeInsets.symmetric(
                                          horizontal: 8, vertical: 4),
                                      decoration: BoxDecoration(
                                        color: Colors.black54,
                                        borderRadius: BorderRadius.circular(12),
                                      ),
                                      child: Text(
                                        'Page ${idx + 1}/${rx.imageUrls.length}',
                                        style: const TextStyle(
                                          color: Colors.white,
                                          fontSize: 11,
                                          fontWeight: FontWeight.w600,
                                        ),
                                      ),
                                    ),
                                  ),
                              ],
                            ),
                          ),
                        ),
                      );
                    },
                  ),
                ),
              const SizedBox(height: 20),

              // Patient masked info & diagnosis
              const Text(
                'Prescription Details',
                style: TextStyle(
                  fontFamily: 'PlusJakartaSans',
                  fontSize: 16,
                  fontWeight: FontWeight.w700,
                  color: AppColors.textPrimaryLight,
                ),
              ),
              const SizedBox(height: 10),
              Container(
                padding: const EdgeInsets.all(16),
                decoration: BoxDecoration(
                  color: AppColors.surfaceSecondaryLight.withValues(alpha: 0.3),
                  borderRadius: BorderRadius.circular(14),
                  border: Border.all(color: AppColors.borderLight),
                ),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'Patient: ${rx.patientName}',
                      style: const TextStyle(
                        fontFamily: 'PlusJakartaSans',
                        fontSize: 14,
                        fontWeight: FontWeight.w700,
                        color: AppColors.textPrimaryLight,
                      ),
                    ),
                    const SizedBox(height: 6),
                    Text(
                      'Diagnosis: ${rx.diagnosis ?? "Clinical review requested"}',
                      style: const TextStyle(
                        fontFamily: 'PlusJakartaSans',
                        fontSize: 13,
                        color: AppColors.textSecondaryLight,
                      ),
                    ),
                    const Divider(height: 18, color: AppColors.borderLight),
                    const Text(
                      'Requested Medicine(s):',
                      style: TextStyle(
                        fontFamily: 'PlusJakartaSans',
                        fontSize: 12,
                        fontWeight: FontWeight.w700,
                        color: AppColors.primary,
                      ),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      requestedItems.isNotEmpty ? requestedItems : 'Imatinib 400 mg (30 Tablets)',
                      style: const TextStyle(
                        fontFamily: 'PlusJakartaSans',
                        fontSize: 13,
                        fontWeight: FontWeight.w600,
                        color: AppColors.textPrimaryLight,
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 20),

              // Doctor Clinical Notes / Comments
              const Text(
                'Clinical Notes / Reason for decision',
                style: TextStyle(
                  fontFamily: 'PlusJakartaSans',
                  fontSize: 14,
                  fontWeight: FontWeight.w600,
                  color: AppColors.textSecondaryLight,
                ),
              ),
              const SizedBox(height: 8),
              TextField(
                controller: _notesController,
                maxLines: 4,
                decoration: InputDecoration(
                  hintText: 'Enter clinical observations (mandatory if rejecting)...',
                  border: OutlineInputBorder(
                    borderRadius: BorderRadius.circular(12),
                    borderSide: const BorderSide(color: AppColors.borderLight),
                  ),
                ),
              ),
              const SizedBox(height: 32),

              // Action Buttons Row (Reject / Confirm)
              Row(
                children: [
                  Expanded(
                    child: AppButton(
                      text: 'Reject',
                      variant: AppButtonVariant.outline,
                      isLoading: doctorCtrl.isLoading,
                      onPressed: () => _handleDecision(rx, false),
                    ),
                  ),
                  const SizedBox(width: 14),
                  Expanded(
                    child: AppButton(
                      text: 'Confirm',
                      isLoading: doctorCtrl.isLoading,
                      onPressed: () => _handleDecision(rx, true),
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 16),
            ],
          ),
        ),
      ),
    );
  }
}
