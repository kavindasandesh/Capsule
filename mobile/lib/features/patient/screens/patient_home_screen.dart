import 'dart:async';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import '../../../core/router/app_router.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/utils/date_helpers.dart';
import '../../../data/models/claim_request_model.dart';
import '../../../data/models/medicine_listing_model.dart';
import '../../../data/models/prescription_model.dart';
import '../../../data/models/user_model.dart';
import '../../../shared/widgets/app_button.dart';
import '../../../shared/widgets/match_card.dart';
import '../../../shared/widgets/status_chip.dart';
import '../../auth/controllers/auth_controller.dart';
import '../../notifications/controllers/notifications_controller.dart';
import '../controllers/patient_controller.dart';

/// Patient Home Dashboard wired to [PatientController] and [AuthController].
class PatientHomeScreen extends StatefulWidget {
  const PatientHomeScreen({super.key});

  @override
  State<PatientHomeScreen> createState() => _PatientHomeScreenState();
}

class _PatientHomeScreenState extends State<PatientHomeScreen> {
  final TextEditingController _searchController = TextEditingController();
  Timer? _debounce;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      final user = context.read<AuthController>().currentUser;
      if (user != null) {
        context.read<PatientController>().loadDashboardData(user.id);
      }
    });
  }

  @override
  void dispose() {
    _debounce?.cancel();
    _searchController.dispose();
    super.dispose();
  }

  void _onSearchChanged(String query) {
    _debounce?.cancel();
    _debounce = Timer(const Duration(milliseconds: 350), () {
      if (mounted) {
        context.read<PatientController>().searchMedicines(query.trim());
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthController>();
    final user = auth.currentUser;
    final unreadCount = context.watch<NotificationsController>().unreadCount;
    final patientCtrl = context.watch<PatientController>();

    final activeRx = patientCtrl.activePrescription;
    final medicines = patientCtrl.availableMedicines;

    return Scaffold(
      backgroundColor: AppColors.backgroundLight,
      body: SafeArea(
        child: RefreshIndicator(
          onRefresh: () async {
            if (user != null) {
              await patientCtrl.loadDashboardData(user.id);
            }
          },
          child: SingleChildScrollView(
            physics: const AlwaysScrollableScrollPhysics(),
            padding: const EdgeInsets.symmetric(horizontal: 20.0, vertical: 16.0),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                // Header: Greeting + Notification Bell
                Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const Text(
                          'Good morning',
                          style: TextStyle(
                            fontFamily: 'PlusJakartaSans',
                            fontSize: 13,
                            color: AppColors.textSecondaryLight,
                          ),
                        ),
                        const SizedBox(height: 2),
                        Text(
                          user?.name ?? 'Patient',
                          style: const TextStyle(
                            fontFamily: 'PlusJakartaSans',
                            fontSize: 22,
                            fontWeight: FontWeight.w800,
                            color: AppColors.textPrimaryLight,
                          ),
                        ),
                      ],
                    ),
                    InkWell(
                      onTap: () => context.push(AppRoutes.notifications),
                      borderRadius: BorderRadius.circular(100),
                      child: Container(
                        width: 44,
                        height: 44,
                        decoration: BoxDecoration(
                          color: Colors.white,
                          shape: BoxShape.circle,
                          border: Border.all(color: AppColors.borderLight),
                        ),
                        child: Stack(
                          alignment: Alignment.center,
                          children: [
                            const Icon(
                              Icons.notifications_outlined,
                              size: 22,
                              color: AppColors.textPrimaryLight,
                            ),
                            if (unreadCount > 0)
                              Positioned(
                                top: 10,
                                right: 12,
                                child: Container(
                                  width: 7,
                                  height: 7,
                                  decoration: const BoxDecoration(
                                    color: AppColors.capsuleRed,
                                    shape: BoxShape.circle,
                                  ),
                                ),
                              ),
                          ],
                        ),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 12),

                // Verification status chip
                StatusChip(
                  label: user?.status == UserStatus.approved
                      ? 'Identity and prescription verified · ${user?.district ?? "Colombo"}'
                      : 'Account review: ${user?.status.label ?? "Pending"}',
                  tone: user?.status == UserStatus.approved
                      ? StatusTone.success
                      : StatusTone.warning,
                  showDot: true,
                ),
                const SizedBox(height: 18),

                // Search Bar
                TextField(
                  controller: _searchController,
                  onChanged: _onSearchChanged,
                  decoration: InputDecoration(
                    hintText: 'Search medicine, e.g. Imatinib',
                    prefixIcon: const Icon(Icons.search, size: 20),
                    contentPadding: const EdgeInsets.symmetric(
                        horizontal: 16, vertical: 12),
                    fillColor: Colors.white,
                    filled: true,
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(100),
                      borderSide:
                          const BorderSide(color: AppColors.borderLight),
                    ),
                    enabledBorder: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(100),
                      borderSide:
                          const BorderSide(color: AppColors.borderLight),
                    ),
                  ),
                ),
                const SizedBox(height: 20),

                // Active Prescription Card (Featured Dark Card)
                if (activeRx != null) ...[
                  Container(
                    padding: const EdgeInsets.all(20),
                    decoration: BoxDecoration(
                      color: const Color(0xFF0F3631), // Dark forest teal
                      borderRadius: BorderRadius.circular(18),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(
                          mainAxisAlignment: MainAxisAlignment.spaceBetween,
                          children: [
                            const Text(
                              'ACTIVE PRESCRIPTION',
                              style: TextStyle(
                                fontFamily: 'PlusJakartaSans',
                                fontSize: 11,
                                fontWeight: FontWeight.w700,
                                letterSpacing: 0.5,
                                color: Color(0xFF80CBC4),
                              ),
                            ),
                            StatusChip(
                              label: activeRx.urgency == UrgencyLevel.urgent
                                  ? 'Urgent'
                                  : 'Normal',
                              tone: activeRx.urgency == UrgencyLevel.urgent
                                  ? StatusTone.danger
                                  : StatusTone.neutral,
                            ),
                          ],
                        ),
                        const SizedBox(height: 10),
                        Text(
                          activeRx.items.isNotEmpty
                              ? '${activeRx.items.first.genericName} ${activeRx.items.first.strength}'
                              : 'Prescription #${activeRx.id}',
                          style: const TextStyle(
                            fontFamily: 'PlusJakartaSans',
                            fontSize: 20,
                            fontWeight: FontWeight.w800,
                            color: Colors.white,
                          ),
                        ),
                        const SizedBox(height: 4),
                        Text(
                          activeRx.items.isNotEmpty
                              ? '${activeRx.items.first.dosageForm} · ${activeRx.items.first.quantityNeeded} needed · ${activeRx.isApproved ? 'verified by admin' : activeRx.status.label}'
                              : activeRx.isApproved
                                  ? 'Verified prescription'
                                  : 'Status: ${activeRx.status.label}',
                          style: const TextStyle(
                            fontFamily: 'PlusJakartaSans',
                            fontSize: 13,
                            color: Color(0xFFB2DFDB),
                          ),
                        ),
                        const SizedBox(height: 18),

                        // Action Buttons
                        Row(
                          children: [
                            Expanded(
                              child: AppButton(
                                text: 'See smart matches',
                                variant: AppButtonVariant.danger,
                                height: 46,
                                onPressed: () =>
                                    context.push(AppRoutes.smartMatches),
                              ),
                            ),
                            const SizedBox(width: 10),
                            SizedBox(
                              height: 46,
                              child: OutlinedButton(
                                style: OutlinedButton.styleFrom(
                                  foregroundColor: Colors.white,
                                  side: const BorderSide(color: Colors.white38),
                                  shape: RoundedRectangleBorder(
                                    borderRadius: BorderRadius.circular(12),
                                  ),
                                ),
                                onPressed: () =>
                                    context.push(AppRoutes.requestMedicine),
                                child: const Text('+ New Rx'),
                              ),
                            ),
                          ],
                        ),
                      ],
                    ),
                  ),
                ] else ...[
                  Container(
                    padding: const EdgeInsets.all(20),
                    decoration: BoxDecoration(
                      color: Colors.white,
                      borderRadius: BorderRadius.circular(18),
                      border: Border.all(color: AppColors.borderLight),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const Text(
                          'No active prescription',
                          style: TextStyle(
                            fontFamily: 'PlusJakartaSans',
                            fontSize: 16,
                            fontWeight: FontWeight.w700,
                            color: AppColors.textPrimaryLight,
                          ),
                        ),
                        const SizedBox(height: 6),
                        const Text(
                          'Upload a doctor prescription to get smart matches with verified donors.',
                          style: TextStyle(
                            fontFamily: 'PlusJakartaSans',
                            fontSize: 13,
                            color: AppColors.textSecondaryLight,
                          ),
                        ),
                        const SizedBox(height: 14),
                        AppButton(
                          text: 'Request medicine',
                          variant: AppButtonVariant.primary,
                          height: 44,
                          onPressed: () =>
                              context.push(AppRoutes.requestMedicine),
                        ),
                      ],
                    ),
                  ),
                ],
                // My Claims Section (Cancel + Confirm Handover)
                if (patientCtrl.claims.isNotEmpty) ...[
                  const SizedBox(height: 24),
                  const Text(
                    'My claims',
                    style: TextStyle(
                      fontFamily: 'PlusJakartaSans',
                      fontSize: 16,
                      fontWeight: FontWeight.w700,
                      color: AppColors.textPrimaryLight,
                    ),
                  ),
                  const SizedBox(height: 12),
                  ...patientCtrl.claims.take(5).map((claim) {
                    final canConfirm = claim.status == ClaimStatus.handedOver;
                    final canCancel = claim.status == ClaimStatus.requested ||
                        claim.status == ClaimStatus.approved ||
                        claim.status == ClaimStatus.handedOver;
                    return Container(
                      margin: const EdgeInsets.only(bottom: 10),
                      padding: const EdgeInsets.all(14),
                      decoration: BoxDecoration(
                        color: Colors.white,
                        borderRadius: BorderRadius.circular(16),
                        border: Border.all(color: AppColors.borderLight),
                      ),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Row(
                            mainAxisAlignment: MainAxisAlignment.spaceBetween,
                            children: [
                              Expanded(
                                child: Text(
                                  '${claim.medicineLabel} · ${claim.quantity} units',
                                  style: const TextStyle(
                                    fontFamily: 'PlusJakartaSans',
                                    fontSize: 14,
                                    fontWeight: FontWeight.w700,
                                    color: AppColors.textPrimaryLight,
                                  ),
                                ),
                              ),
                              StatusChip.claimStatus(claim.status),
                            ],
                          ),
                          if (claim.notes != null && claim.notes!.isNotEmpty) ...[
                            const SizedBox(height: 6),
                            Text(
                              'Handover: ${claim.notes!}',
                              style: const TextStyle(
                                fontFamily: 'PlusJakartaSans',
                                fontSize: 12,
                                color: AppColors.primary,
                                fontWeight: FontWeight.w600,
                              ),
                            ),
                          ],
                          if (canConfirm || canCancel) ...[
                            const SizedBox(height: 10),
                            Row(
                              children: [
                                if (canConfirm)
                                  Expanded(
                                    child: AppButton(
                                      text: 'Confirm Handover',
                                      height: 38,
                                      onPressed: () async {
                                        final ok = await patientCtrl
                                            .confirmHandover(claim.id);
                                        if (!context.mounted) return;
                                        ScaffoldMessenger.of(context).showSnackBar(
                                          SnackBar(
                                            content: Text(ok
                                                ? 'Handover confirmed!'
                                                : (patientCtrl.errorMessage ??
                                                    'Could not confirm handover.')),
                                            backgroundColor: ok
                                                ? AppColors.success
                                                : AppColors.capsuleRed,
                                          ),
                                        );
                                      },
                                    ),
                                  ),
                                if (canConfirm && canCancel)
                                  const SizedBox(width: 8),
                                if (canCancel)
                                  TextButton(
                                    onPressed: () async {
                                      final ok = await patientCtrl.cancelClaim(
                                        claim.id,
                                        reason: 'Cancelled by patient',
                                      );
                                      if (!context.mounted) return;
                                      ScaffoldMessenger.of(context).showSnackBar(
                                        SnackBar(
                                          content: Text(ok
                                              ? 'Claim cancelled.'
                                              : (patientCtrl.errorMessage ??
                                                  'Could not cancel claim.')),
                                          backgroundColor: ok
                                              ? AppColors.textPrimaryLight
                                              : AppColors.capsuleRed,
                                        ),
                                      );
                                    },
                                    child: const Text(
                                      'Cancel',
                                      style: TextStyle(color: AppColors.capsuleRed),
                                    ),
                                  ),
                              ],
                            ),
                          ],
                        ],
                      ),
                    );
                  }),
                ],
                const SizedBox(height: 24),

                // Section Header: Nearby listings
                Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    const Text(
                      'Nearby listings',
                      style: TextStyle(
                        fontFamily: 'PlusJakartaSans',
                        fontSize: 16,
                        fontWeight: FontWeight.w700,
                        color: AppColors.textPrimaryLight,
                      ),
                    ),
                    GestureDetector(
                      onTap: () => context.push(AppRoutes.smartMatches),
                      child: const Text(
                        'See all',
                        style: TextStyle(
                          fontFamily: 'PlusJakartaSans',
                          fontSize: 13,
                          fontWeight: FontWeight.w600,
                          color: AppColors.primary,
                        ),
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 12),

                // Nearby Match Cards from controller
                if (patientCtrl.isLoading) ...[
                  const Center(
                    child: Padding(
                      padding: EdgeInsets.all(24.0),
                      child: CircularProgressIndicator(),
                    ),
                  ),
                ] else if (medicines.isEmpty) ...[
                  Container(
                    padding: const EdgeInsets.all(24),
                    alignment: Alignment.center,
                    child: const Text(
                      'No medicines available nearby right now.\nWe will notify you when a donor lists one.',
                      textAlign: TextAlign.center,
                      style: TextStyle(
                        fontFamily: 'PlusJakartaSans',
                        fontSize: 13,
                        color: AppColors.textSecondaryLight,
                      ),
                    ),
                  ),
                ] else ...[
                  ...medicines.map(
                    (med) => Padding(
                      padding: const EdgeInsets.only(bottom: 12.0),
                      child: MatchCard(
                        medicineName: '${med.genericName} ${med.strength}',
                        subtitle: '${med.dosageForm} · ${med.donorDisplayName}',
                        quantityText: '${med.quantity} ${med.unit}',
                        distanceText: med.district,
                        expiryText: DateHelpers.formatExpiry(med.expiryDate),
                        statusLabel:
                            med.donorType.toLowerCase() == 'pharmacy'
                                ? 'Verified pharmacy'
                                : 'Verified donor',
                        statusTone: StatusTone.success,
                        tagLabel: med.offerType == OfferType.donate
                            ? 'Free donation'
                            : 'Fair price (Rs. ${med.price?.toInt() ?? 0})',
                        onTap: () => context.push(
                            '${AppRoutes.medicineDetails}/${med.id}'),
                      ),
                    ),
                  ),
                ],
              ],
            ),
          ),
        ),
      ),
    );
  }
}
