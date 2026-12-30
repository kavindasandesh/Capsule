import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import '../../../core/router/app_router.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/utils/date_helpers.dart';
import '../../../data/models/medicine_listing_model.dart';
import '../../../shared/widgets/match_card.dart';
import '../../../shared/widgets/status_chip.dart';
import '../../auth/controllers/auth_controller.dart';
import '../controllers/patient_controller.dart';

/// Screen 6: "Smart matches" ranked listings computed from patient prescription.
class SmartMatchesScreen extends StatefulWidget {
  const SmartMatchesScreen({super.key});

  @override
  State<SmartMatchesScreen> createState() => _SmartMatchesScreenState();
}

class _SmartMatchesScreenState extends State<SmartMatchesScreen> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      final patientCtrl = context.read<PatientController>();
      final user = context.read<AuthController>().currentUser;
      final activeRx = patientCtrl.activePrescription;

      if (activeRx != null && activeRx.items.isNotEmpty) {
        patientCtrl.loadSmartMatches(
          item: activeRx.items.first,
          district: user?.district ?? 'Colombo',
          prescriptionId: activeRx.id,
        );
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    final patientCtrl = context.watch<PatientController>();
    final matches = patientCtrl.currentMatches;
    final activeRx = patientCtrl.activePrescription;
    final item = (activeRx != null && activeRx.items.isNotEmpty)
        ? activeRx.items.first
        : null;

    return Scaffold(
      backgroundColor: AppColors.backgroundLight,
      appBar: AppBar(
        leading: IconButton(
          icon: const Icon(Icons.arrow_back),
          onPressed: () {
            if (context.canPop()) {
              context.pop();
            } else {
              context.go(AppRoutes.patientHome);
            }
          },
        ),
        backgroundColor: Colors.white,
      ),
      body: SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.symmetric(horizontal: 20.0, vertical: 12.0),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Text(
                'Smart matches',
                style: TextStyle(
                  fontFamily: 'PlusJakartaSans',
                  fontSize: 24,
                  fontWeight: FontWeight.w800,
                  color: AppColors.textPrimaryLight,
                ),
              ),
              const SizedBox(height: 6),
              Text(
                item != null
                    ? '${matches.length} verified listings match ${item.genericName} ${item.strength} · ${item.dosageForm}'
                    : 'Upload and get an approved prescription to view smart matches.',
                style: const TextStyle(
                  fontFamily: 'PlusJakartaSans',
                  fontSize: 13,
                  color: AppColors.textSecondaryLight,
                ),
              ),
              const SizedBox(height: 16),

              // Ranking pill criteria banner
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
                decoration: BoxDecoration(
                  color: AppColors.surfaceSecondaryLight.withValues(alpha: 0.6),
                  borderRadius: BorderRadius.circular(100),
                ),
                child: Row(
                  children: const [
                    Icon(Icons.swap_vert, size: 16, color: AppColors.primary),
                    SizedBox(width: 8),
                    Expanded(
                      child: Text(
                        'Ranked by quantity → distance → expiry → urgency',
                        style: TextStyle(
                          fontFamily: 'PlusJakartaSans',
                          fontSize: 12,
                          fontWeight: FontWeight.w600,
                          color: AppColors.primaryDark,
                        ),
                      ),
                    ),
                  ],
                ),
              ),
              const SizedBox(height: 18),

              if (patientCtrl.isLoading) ...[
                const Center(
                  child: Padding(
                    padding: EdgeInsets.all(40.0),
                    child: CircularProgressIndicator(),
                  ),
                ),
              ] else if (matches.isEmpty) ...[
                Container(
                  padding: const EdgeInsets.all(32),
                  alignment: Alignment.center,
                  child: Column(
                    children: const [
                      Icon(Icons.search_off, size: 48, color: AppColors.textSecondaryLight),
                      SizedBox(height: 12),
                      Text(
                        'No matches found yet',
                        style: TextStyle(
                          fontFamily: 'PlusJakartaSans',
                          fontSize: 16,
                          fontWeight: FontWeight.w700,
                          color: AppColors.textPrimaryLight,
                        ),
                      ),
                      SizedBox(height: 6),
                      Text(
                        'We will notify you immediately when a verified donor or pharmacy lists this medicine.',
                        textAlign: TextAlign.center,
                        style: TextStyle(
                          fontFamily: 'PlusJakartaSans',
                          fontSize: 13,
                          color: AppColors.textSecondaryLight,
                        ),
                      ),
                    ],
                  ),
                ),
              ] else ...[
                ...matches.asMap().entries.map((entry) {
                  final index = entry.key;
                  final med = entry.value;
                  final neededQty = item?.quantityNeeded ?? 1;
                  final isBestMatch = index == 0 && med.quantity >= neededQty;
                  final isPartial = med.quantity < neededQty;

                  final statusLabel = isBestMatch
                      ? 'Best match'
                      : (isPartial
                          ? 'Partial quantity'
                          : (med.donorType.toLowerCase() == 'pharmacy'
                              ? 'Verified pharmacy'
                              : 'Donor verified'));

                  final statusTone = isBestMatch
                      ? StatusTone.success
                      : (isPartial
                          ? StatusTone.warning
                          : StatusTone.success);

                  final tagLabel = med.offerType == OfferType.donate
                      ? 'Free donation'
                      : 'Fair price (Rs. ${med.price?.toInt() ?? 0})';

                  return Padding(
                    padding: const EdgeInsets.only(bottom: 12.0),
                    child: MatchCard(
                      medicineName: '${med.genericName} ${med.strength}',
                      subtitle: '${med.dosageForm} · ${med.donorDisplayName}',
                      quantityText: '${med.quantity} ${med.unit}',
                      distanceText: med.district,
                      expiryText: DateHelpers.formatExpiry(med.expiryDate),
                      statusLabel: statusLabel,
                      statusTone: statusTone,
                      tagLabel: tagLabel,
                      onTap: () => context.push('${AppRoutes.medicineDetails}/${med.id}'),
                    ),
                  );
                }),
              ],
            ],
          ),
        ),
      ),
    );
  }
}
