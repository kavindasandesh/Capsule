import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import '../../../core/router/app_router.dart';
import '../../../core/theme/app_colors.dart';
import '../../../data/models/user_model.dart';
import '../../../shared/widgets/app_button.dart';
import '../../../shared/widgets/upload_tile.dart';
import '../controllers/auth_controller.dart';

/// Screen 3: "Verify your identity" (Step 1 of 2).
class VerifyIdentityScreen extends StatefulWidget {
  final UserRole role;

  const VerifyIdentityScreen({
    super.key,
    this.role = UserRole.patient,
  });

  @override
  State<VerifyIdentityScreen> createState() => _VerifyIdentityScreenState();
}

class _VerifyIdentityScreenState extends State<VerifyIdentityScreen> {
  // Patient / individual donor documents
  PickedImage? _nicFront;
  PickedImage? _nicBack;

  // Pharmacy inputs
  final _pharmacyNameController = TextEditingController();
  PickedImage? _pharmacyLicence;

  // Doctor input
  final _slmcController = TextEditingController();

  @override
  void dispose() {
    _pharmacyNameController.dispose();
    _slmcController.dispose();
    super.dispose();
  }

  Future<void> _pick(void Function(PickedImage image) onPicked) async {
    final image = await pickValidatedImage(context);
    if (image != null && mounted) {
      setState(() => onPicked(image));
    }
  }

  /// Returns a simple message explaining what is still missing, or null if ready.
  String? _missingInput(UserRole role) {
    switch (role) {
      case UserRole.patient:
      case UserRole.donor:
        if (_nicFront == null || _nicBack == null) {
          return 'Please add photos of both the front and back of your NIC.';
        }
        return null;
      case UserRole.pharmacy:
        if (_nicFront == null) {
          return 'Please add a photo of the pharmacist NIC.';
        }
        if (_pharmacyLicence == null) {
          return 'Please add a photo of the pharmacy licence.';
        }
        return null;
      case UserRole.doctor:
        if (_nicFront == null) {
          return 'Please add a photo of your NIC for identity verification.';
        }
        return null;
      case UserRole.admin:
        return null;
    }
  }

  Future<void> _handleSubmit() async {
    final auth = context.read<AuthController>();
    final user = auth.currentUser;
    final role = user?.activeRole ?? widget.role;

    final missing = _missingInput(role);
    if (missing != null) {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(content: Text(missing), backgroundColor: AppColors.capsuleRed),
      );
      return;
    }

    final success = await auth.submitVerification(
      nic: user?.nic,
      nicPhotoUrl: _nicFront?.path,
      nicBackPhotoUrl: _nicBack?.path,
      slmcNumber: role == UserRole.doctor ? _slmcController.text.trim() : null,
      pharmacyName: role == UserRole.pharmacy
          ? _pharmacyNameController.text.trim()
          : null,
      pharmacyLicenseNumber:
          role == UserRole.pharmacy ? user?.pharmacyLicenseNumber : null,
      pharmacyLicensePhotoUrl: _pharmacyLicence?.path,
    );

    if (!mounted) return;

    if (success) {
      context.push(AppRoutes.adminReview, extra: role);
    } else {
      final msg = auth.errorMessage ?? 'Submission failed. Please try again.';
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(msg),
          backgroundColor: AppColors.capsuleRed,
        ),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthController>();
    final role = auth.currentUser?.activeRole ?? widget.role;

    return Scaffold(
      backgroundColor: Colors.white,
      appBar: AppBar(
        leading: IconButton(
          icon: const Icon(Icons.arrow_back),
          onPressed: () {
            if (context.canPop()) {
              context.pop();
            } else {
              context.go('/auth/login');
            }
          },
        ),
        backgroundColor: Colors.white,
      ),
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 24.0, vertical: 8.0),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Text(
                'Verify your identity',
                style: TextStyle(
                  fontFamily: 'PlusJakartaSans',
                  fontSize: 24,
                  fontWeight: FontWeight.w800,
                  color: AppColors.textPrimaryLight,
                ),
              ),
              const SizedBox(height: 6),
              const Text(
                'Step 1 of 2 · takes about 2 minutes',
                style: TextStyle(
                  fontFamily: 'PlusJakartaSans',
                  fontSize: 13,
                  color: AppColors.textSecondaryLight,
                ),
              ),
              const SizedBox(height: 12),

              // Progress bar
              ClipRRect(
                borderRadius: BorderRadius.circular(10),
                child: const LinearProgressIndicator(
                  value: 0.5,
                  minHeight: 5,
                  backgroundColor: AppColors.borderLight,
                  valueColor: AlwaysStoppedAnimation<Color>(AppColors.primary),
                ),
              ),
              const SizedBox(height: 24),

              Expanded(
                child: SingleChildScrollView(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      if (auth.currentUser?.status == UserStatus.rejected) ...[
                        Container(
                          width: double.infinity,
                          padding: const EdgeInsets.all(14),
                          margin: const EdgeInsets.only(bottom: 16),
                          decoration: BoxDecoration(
                            color: AppColors.capsuleRed.withValues(alpha: 0.08),
                            borderRadius: BorderRadius.circular(12),
                            border: Border.all(
                                color: AppColors.capsuleRed.withValues(alpha: 0.35)),
                          ),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              const Row(
                                children: [
                                  Icon(Icons.error_outline,
                                      size: 18, color: AppColors.capsuleRed),
                                  SizedBox(width: 8),
                                  Text(
                                    'Verification Rejected — Please Resubmit',
                                    style: TextStyle(
                                      fontFamily: 'PlusJakartaSans',
                                      fontSize: 13,
                                      fontWeight: FontWeight.w700,
                                      color: AppColors.capsuleRed,
                                    ),
                                  ),
                                ],
                              ),
                              if (auth.currentUser?.rejectionReason != null &&
                                  auth.currentUser!.rejectionReason!.isNotEmpty) ...[
                                const SizedBox(height: 6),
                                Text(
                                  auth.currentUser!.rejectionReason!,
                                  style: const TextStyle(
                                    fontFamily: 'PlusJakartaSans',
                                    fontSize: 12,
                                    color: AppColors.textPrimaryLight,
                                  ),
                                ),
                              ],
                              const SizedBox(height: 4),
                              const Text(
                                'Upload updated document photo(s) below and resubmit for admin review.',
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
                      if (role == UserRole.patient || role == UserRole.donor) ...[
                        UploadTile(
                          title: 'National ID (NIC Front)',
                          subtitle: 'Tap to take or upload the front of your NIC',
                          fileName: _nicFront?.displayLabel,
                          filePath: _nicFront?.path,
                          onTap: () => _pick((image) => _nicFront = image),
                          onRemove: () => setState(() => _nicFront = null),
                        ),
                        const SizedBox(height: 14),
                        UploadTile(
                          title: 'National ID (NIC Back)',
                          subtitle: 'Tap to take or upload the back of your NIC',
                          fileName: _nicBack?.displayLabel,
                          filePath: _nicBack?.path,
                          onTap: () => _pick((image) => _nicBack = image),
                          onRemove: () => setState(() => _nicBack = null),
                        ),
                      ],

                      if (role == UserRole.pharmacy) ...[
                        UploadTile(
                          title: 'Pharmacist / Owner NIC (Front)',
                          subtitle: 'Tap to take or upload the front of your NIC',
                          fileName: _nicFront?.displayLabel,
                          filePath: _nicFront?.path,
                          onTap: () => _pick((image) => _nicFront = image),
                          onRemove: () => setState(() => _nicFront = null),
                        ),
                        const SizedBox(height: 14),
                        UploadTile(
                          title: 'Pharmacy Business Licence',
                          subtitle: 'Tap to take or upload the licence certificate',
                          fileName: _pharmacyLicence?.displayLabel,
                          filePath: _pharmacyLicence?.path,
                          onTap: () => _pick((image) => _pharmacyLicence = image),
                          onRemove: () => setState(() => _pharmacyLicence = null),
                        ),
                      ],

                      if (role == UserRole.doctor) ...[
                        UploadTile(
                          title: 'National ID (NIC Front)',
                          subtitle: 'Tap to take or upload the front of your NIC',
                          fileName: _nicFront?.displayLabel,
                          filePath: _nicFront?.path,
                          onTap: () => _pick((image) => _nicFront = image),
                          onRemove: () => setState(() => _nicFront = null),
                        ),
                        const SizedBox(height: 14),
                        TextFormField(
                          controller: _slmcController,
                          decoration: const InputDecoration(
                            labelText: 'SLMC Medical Registration Number (Optional if entered)',
                            prefixIcon: Icon(Icons.medical_services_outlined),
                            hintText: 'e.g. SLMC #8821',
                          ),
                        ),
                      ],

                      const SizedBox(height: 8),
                      const Text(
                        'JPEG or PNG only · max 5 MB per photo',
                        style: TextStyle(
                          fontFamily: 'PlusJakartaSans',
                          fontSize: 11,
                          color: AppColors.textSecondaryLight,
                        ),
                      ),
                      const SizedBox(height: 20),

                      // Privacy & encryption card
                      Container(
                        padding: const EdgeInsets.all(16),
                        decoration: BoxDecoration(
                          color: AppColors.surfaceSecondaryLight.withValues(alpha: 0.5),
                          borderRadius: BorderRadius.circular(14),
                        ),
                        child: Row(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            const Icon(
                              Icons.lock_outline,
                              size: 20,
                              color: AppColors.primary,
                            ),
                            const SizedBox(width: 12),
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: const [
                                  Text(
                                    'Private and encrypted',
                                    style: TextStyle(
                                      fontFamily: 'PlusJakartaSans',
                                      fontSize: 13,
                                      fontWeight: FontWeight.w700,
                                      color: AppColors.textPrimaryLight,
                                    ),
                                  ),
                                  SizedBox(height: 4),
                                  Text(
                                    'Donors never see your documents or personal details — only the medicine you need.',
                                    style: TextStyle(
                                      fontFamily: 'PlusJakartaSans',
                                      fontSize: 12,
                                      color: AppColors.textSecondaryLight,
                                      height: 1.35,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),
              ),

              // Submit for review button
              AppButton(
                text: 'Submit for review',
                isLoading: auth.isLoading,
                onPressed: _handleSubmit,
              ),
              const SizedBox(height: 16),
            ],
          ),
        ),
      ),
    );
  }
}
