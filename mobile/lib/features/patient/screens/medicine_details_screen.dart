import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import '../../../core/router/app_router.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/utils/date_helpers.dart';
import '../../../data/models/medicine_listing_model.dart';
import '../../../data/models/user_model.dart';
import '../../../data/repositories/report_repository.dart';
import '../../../shared/widgets/app_button.dart';
import '../../../shared/widgets/authenticated_image.dart';
import '../../auth/controllers/auth_controller.dart';
import '../controllers/patient_controller.dart';

/// Screen 7: "Medicine details" screen showing complete listing specifications and claim action.
class MedicineDetailsScreen extends StatefulWidget {
  final String? medicineId;

  const MedicineDetailsScreen({super.key, this.medicineId});

  @override
  State<MedicineDetailsScreen> createState() => _MedicineDetailsScreenState();
}

class _MedicineDetailsScreenState extends State<MedicineDetailsScreen> {
  MedicineListingModel? _medicine;
  bool _isLoading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _loadMedicineDetails();
  }

  Future<void> _loadMedicineDetails() async {
    final patientCtrl = context.read<PatientController>();
    final targetId = (widget.medicineId != null && widget.medicineId!.isNotEmpty)
        ? widget.medicineId!
        : (patientCtrl.availableMedicines.isNotEmpty
            ? patientCtrl.availableMedicines.first.id
            : 'med-101');

    try {
      final med = await patientCtrl.getMedicineDetails(targetId);
      if (mounted) {
        setState(() {
          _medicine = med;
          _isLoading = false;
        });
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _error = e.toString();
          _isLoading = false;
        });
      }
    }
  }

  Future<void> _handleClaim() async {
    final auth = context.read<AuthController>();
    final user = auth.currentUser;
    final patientCtrl = context.read<PatientController>();
    final activeRx = patientCtrl.activePrescription;

    if (user == null || _medicine == null) return;

    final matchedItem = patientCtrl.findMatchingPrescriptionItem(_medicine!);
    final requestedQty = matchedItem != null
        ? (_medicine!.quantity < matchedItem.remainingQuantity
            ? _medicine!.quantity
            : (matchedItem.remainingQuantity > 0
                ? matchedItem.remainingQuantity
                : _medicine!.quantity))
        : _medicine!.quantity;

    final success = await patientCtrl.submitMedicineClaim(
      patientId: user.id,
      listingId: _medicine!.id,
      prescriptionId: activeRx?.id,
      prescriptionItemId: matchedItem?.id,
      medicineLabel: '${_medicine!.genericName} ${_medicine!.strength}',
      quantity: requestedQty,
    );

    if (!mounted) return;

    if (success) {
      final createdClaim = patientCtrl.claims.isNotEmpty ? patientCtrl.claims.first : null;
      final claimId = createdClaim?.id ?? 'CLM-${DateTime.now().millisecondsSinceEpoch}';
      context.push('${AppRoutes.claimSuccess}/$claimId');
    } else {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(patientCtrl.errorMessage ?? 'Failed to submit claim. Please try again.'),
          backgroundColor: AppColors.capsuleRed,
        ),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthController>();
    final user = auth.currentUser;
    final patientCtrl = context.watch<PatientController>();
    final activeRx = patientCtrl.activePrescription;

    if (_isLoading) {
      return Scaffold(
        appBar: AppBar(title: const Text('Medicine details')),
        body: const Center(child: CircularProgressIndicator()),
      );
    }

    if (_medicine == null) {
      return Scaffold(
        appBar: AppBar(title: const Text('Medicine details')),
        body: Center(
          child: Text(
            _error ?? 'Medicine not found',
            style: const TextStyle(color: AppColors.textSecondaryLight),
          ),
        ),
      );
    }

    final med = _medicine!;
    final monthsRemaining = med.monthsLeft;
    final isApprovedUser = user?.status == UserStatus.approved;
    final hasValidRx =
        activeRx != null && activeRx.isApproved && !activeRx.isExpired;
    final isAvailable = med.status == ListingStatus.listed && !med.isExpired;

    final canClaim = isApprovedUser && hasValidRx && isAvailable;
    String? disabledReason;
    if (!isApprovedUser) {
      disabledReason = 'Your account is pending admin verification';
    } else if (!hasValidRx) {
      disabledReason = 'A valid, approved prescription is required to claim this medicine';
    } else if (!isAvailable) {
      disabledReason = 'This medicine listing is no longer available';
    }

    return Scaffold(
      backgroundColor: AppColors.backgroundLight,
      appBar: AppBar(
        leading: IconButton(
          icon: const Icon(Icons.arrow_back),
          onPressed: () => context.pop(),
        ),
        title: const Text(
          'Medicine details',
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
              // 1. Medicine Card (Green header from Figma)
              Container(
                width: double.infinity,
                padding: const EdgeInsets.all(20),
                decoration: BoxDecoration(
                  color: AppColors.primary,
                  borderRadius: BorderRadius.circular(20),
                ),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Row(
                      children: [
                        Container(
                          padding: const EdgeInsets.all(8),
                          decoration: BoxDecoration(
                            color: Colors.white.withValues(alpha: 0.15),
                            borderRadius: BorderRadius.circular(10),
                          ),
                          child: const Icon(Icons.medication, color: Colors.white, size: 24),
                        ),
                        const SizedBox(width: 14),
                        Expanded(
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                '${med.genericName} ${med.strength}',
                                style: const TextStyle(
                                  fontFamily: 'PlusJakartaSans',
                                  fontSize: 18,
                                  fontWeight: FontWeight.w700,
                                  color: Colors.white,
                                ),
                              ),
                              const SizedBox(height: 2),
                              Text(
                                '${med.dosageForm} · ${med.quantity} ${med.unit}',
                                style: const TextStyle(
                                  fontFamily: 'PlusJakartaSans',
                                  fontSize: 13,
                                  color: Colors.white70,
                                ),
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                    const SizedBox(height: 16),
                    // Badge Pills: Sealed, Unexpired, Admin verified
                    Wrap(
                      spacing: 8,
                      runSpacing: 8,
                      children: [
                        _BadgePill(
                          label: med.packaging.toLowerCase() == 'opened'
                              ? 'Opened pack'
                              : 'Sealed',
                        ),
                        _BadgePill(label: med.isExpired ? 'Expired' : 'Unexpired'),
                        const _BadgePill(label: 'Admin verified'),
                      ],
                    ),
                  ],
                ),
              ),
              if (med.imageUrls.isNotEmpty) ...[
                const SizedBox(height: 16),
                SizedBox(
                  height: 160,
                  child: ListView.separated(
                    scrollDirection: Axis.horizontal,
                    itemCount: med.imageUrls.length,
                    separatorBuilder: (_, _) => const SizedBox(width: 12),
                    itemBuilder: (_, idx) => ClipRRect(
                      borderRadius: BorderRadius.circular(14),
                      child: SizedBox(
                        width: 200,
                        child: AuthenticatedImage(
                          source: med.imageUrls[idx],
                          fit: BoxFit.cover,
                        ),
                      ),
                    ),
                  ),
                ),
              ],
              const SizedBox(height: 24),

              // 2. Specifications Data Table
              Container(
                padding: const EdgeInsets.all(18),
                decoration: BoxDecoration(
                  color: Colors.white,
                  borderRadius: BorderRadius.circular(18),
                  border: Border.all(color: AppColors.borderLight),
                ),
                child: Column(
                  children: [
                    _SpecRow(label: 'Generic name', value: med.genericName),
                    const Divider(height: 20, color: AppColors.borderLight),
                    _SpecRow(label: 'Strength', value: med.strength),
                    const Divider(height: 20, color: AppColors.borderLight),
                    _SpecRow(label: 'Dosage form', value: med.dosageForm),
                    const Divider(height: 20, color: AppColors.borderLight),
                    _SpecRow(label: 'Quantity', value: '${med.quantity} ${med.unit} available'),
                    const Divider(height: 20, color: AppColors.borderLight),
                    _SpecRow(label: 'Batch no.', value: med.batchNumber),
                    const Divider(height: 20, color: AppColors.borderLight),
                    _SpecRow(
                      label: 'Expiry',
                      value: '${DateHelpers.formatExpiry(med.expiryDate)} · $monthsRemaining months',
                    ),
                    if (med.storageNote != null && med.storageNote!.isNotEmpty) ...[
                      const Divider(height: 20, color: AppColors.borderLight),
                      _SpecRow(label: 'Storage', value: med.storageNote!),
                    ],
                    const Divider(height: 20, color: AppColors.borderLight),
                    _SpecRow(
                      label: 'Offer type',
                      value: med.offerType == OfferType.donate
                          ? 'Free donation'
                          : 'Fair price (Rs. ${med.price?.toInt() ?? 0})',
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 16),

              // 3. Donor Identity Card
              Container(
                padding: const EdgeInsets.all(16),
                decoration: BoxDecoration(
                  color: Colors.white,
                  borderRadius: BorderRadius.circular(18),
                  border: Border.all(color: AppColors.borderLight),
                ),
                child: Row(
                  children: [
                    Container(
                      padding: const EdgeInsets.all(10),
                      decoration: BoxDecoration(
                        color: AppColors.surfaceSecondaryLight,
                        borderRadius: BorderRadius.circular(12),
                      ),
                      child: Icon(
                        med.donorType.toLowerCase() == 'pharmacy'
                            ? Icons.local_pharmacy
                            : Icons.favorite_border,
                        color: AppColors.primary,
                        size: 24,
                      ),
                    ),
                    const SizedBox(width: 14),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            children: [
                              Text(
                                med.donorDisplayName,
                                style: const TextStyle(
                                  fontFamily: 'PlusJakartaSans',
                                  fontSize: 14,
                                  fontWeight: FontWeight.w700,
                                  color: AppColors.textPrimaryLight,
                                ),
                              ),
                              const SizedBox(width: 6),
                              Container(
                                padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 2),
                                decoration: BoxDecoration(
                                  color: AppColors.successLight,
                                  borderRadius: BorderRadius.circular(4),
                                ),
                                child: Text(
                                  med.donorType.toLowerCase() == 'pharmacy'
                                      ? 'Pharmacy'
                                      : 'Verified',
                                  style: const TextStyle(
                                    fontFamily: 'PlusJakartaSans',
                                    fontSize: 10,
                                    fontWeight: FontWeight.w600,
                                    color: AppColors.success,
                                  ),
                                ),
                              ),
                            ],
                          ),
                          const SizedBox(height: 2),
                          Text(
                            'Located in ${med.district} · licence/NIC verified',
                            style: const TextStyle(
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
              ),
              const SizedBox(height: 16),

              // 4. Privacy Notice Row
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: const [
                  Icon(Icons.lock_outline, size: 14, color: AppColors.textSecondaryLight),
                  SizedBox(width: 6),
                  Text(
                    'Your identity stays hidden from donors',
                    style: TextStyle(
                      fontFamily: 'PlusJakartaSans',
                      fontSize: 12,
                      color: AppColors.textSecondaryLight,
                    ),
                  ),
                ],
              ),
              const SizedBox(height: 20),

              // 5. Disabled guidance message if not eligible
              if (!canClaim && disabledReason != null) ...[
                Container(
                  padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
                  margin: const EdgeInsets.only(bottom: 12),
                  decoration: BoxDecoration(
                    color: AppColors.warningLight.withValues(alpha: 0.5),
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: Row(
                    children: [
                      const Icon(Icons.info_outline, size: 16, color: Color(0xFFC77700)),
                      const SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          disabledReason,
                          style: const TextStyle(
                            fontFamily: 'PlusJakartaSans',
                            fontSize: 12,
                            fontWeight: FontWeight.w600,
                            color: Color(0xFFC77700),
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              ],

              // 6. Action Button: "Claim this medicine"
              AppButton(
                text: 'Claim this medicine',
                variant: AppButtonVariant.danger,
                isLoading: patientCtrl.isLoading,
                onPressed: canClaim ? _handleClaim : null,
              ),
              const SizedBox(height: 10),
              Center(
                child: TextButton.icon(
                  onPressed: () => _openReportDialog(med),
                  icon: const Icon(Icons.flag_outlined,
                      size: 16, color: AppColors.textSecondaryLight),
                  label: const Text(
                    'Report suspicious listing',
                    style: TextStyle(
                      fontFamily: 'PlusJakartaSans',
                      fontSize: 12,
                      color: AppColors.textSecondaryLight,
                    ),
                  ),
                ),
              ),
              const SizedBox(height: 16),
            ],
          ),
        ),
      ),
    );
  }

  Future<void> _openReportDialog(MedicineListingModel med) async {
    final descCtrl = TextEditingController();
    final formKey = GlobalKey<FormState>();
    final submitted = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Report Suspicious Listing'),
        content: Form(
          key: formKey,
          child: TextFormField(
            controller: descCtrl,
            maxLines: 3,
            decoration: const InputDecoration(
              hintText: 'Describe the concern (min 10 characters)...',
            ),
            validator: (v) => (v == null || v.trim().length < 10)
                ? 'Please provide at least 10 characters.'
                : null,
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(false),
            child: const Text('Cancel'),
          ),
          ElevatedButton(
            onPressed: () {
              if (formKey.currentState?.validate() ?? false) {
                Navigator.of(ctx).pop(true);
              }
            },
            child: const Text('Submit Report'),
          ),
        ],
      ),
    );
    final description = descCtrl.text.trim();
    descCtrl.dispose();
    if (submitted != true || !mounted) return;
    try {
      await context.read<ReportRepository>().submitListingReport(
            listingId: med.id,
            description: description,
          );
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Report submitted confidentially for admin review.'),
          backgroundColor: AppColors.success,
        ),
      );
    } catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(e.toString()),
          backgroundColor: AppColors.capsuleRed,
        ),
      );
    }
  }
}

class _BadgePill extends StatelessWidget {
  final String label;

  const _BadgePill({required this.label});

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 4),
      decoration: BoxDecoration(
        color: Colors.white.withValues(alpha: 0.2),
        borderRadius: BorderRadius.circular(100),
      ),
      child: Text(
        label,
        style: const TextStyle(
          fontFamily: 'PlusJakartaSans',
          fontSize: 11,
          fontWeight: FontWeight.w600,
          color: Colors.white,
        ),
      ),
    );
  }
}

class _SpecRow extends StatelessWidget {
  final String label;
  final String value;

  const _SpecRow({required this.label, required this.value});

  @override
  Widget build(BuildContext context) {
    return Row(
      mainAxisAlignment: MainAxisAlignment.spaceBetween,
      children: [
        Text(
          label,
          style: const TextStyle(
            fontFamily: 'PlusJakartaSans',
            fontSize: 13,
            color: AppColors.textSecondaryLight,
          ),
        ),
        Text(
          value,
          style: const TextStyle(
            fontFamily: 'PlusJakartaSans',
            fontSize: 13,
            fontWeight: FontWeight.w700,
            color: AppColors.textPrimaryLight,
          ),
        ),
      ],
    );
  }
}
