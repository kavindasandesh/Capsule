import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import '../../core/theme/app_colors.dart';
import '../../data/models/admin_claim_model.dart';
import '../../data/models/dashboard_summary_models.dart';
import '../../data/models/paged_result.dart';
import '../../data/repositories/api_admin_claims_repository.dart';
import '../../data/repositories/api_admin_dashboard_repository.dart';
import '../../shared/widgets/page_header.dart';
import '../../shared/widgets/status_badge.dart';

/// Main Admin Dashboard displaying live KPI counts, quick-review urgent claims,
/// stuck-claim alerts, and handling-class / claim-status breakdowns.
class DashboardScreen extends StatefulWidget {
  const DashboardScreen({super.key});

  @override
  State<DashboardScreen> createState() => _DashboardScreenState();
}

class _DashboardScreenState extends State<DashboardScreen> {
  DashboardSummaryModel? _summary;
  List<AdminClaimModel> _pendingClaims = [];
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final dashRepo = context.read<ApiAdminDashboardRepository>();
      final claimsRepo = context.read<ApiAdminClaimsRepository>();
      final results = await Future.wait([
        dashRepo.loadSummary(),
        claimsRepo.listClaims(pendingOnly: true, size: 6),
      ]);
      if (mounted) {
        setState(() {
          _summary = results[0] as DashboardSummaryModel;
          _pendingClaims =
              (results[1] as PagedResult<AdminClaimModel>).content;
          _loading = false;
        });
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _error = e.toString();
          _loading = false;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final s = _summary ?? const DashboardSummaryModel();

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        PageHeader(
          title: 'Admin Dashboard',
          subtitle:
              'Live verification queues, expiring stock, and handover oversight (last 30 days)',
          onRefresh: _load,
        ),
        const SizedBox(height: 20),
        if (_error != null) ErrorBanner(message: _error!, onRetry: _load),
        Expanded(
          child: _loading && _summary == null
              ? const Center(child: CircularProgressIndicator())
              : SingleChildScrollView(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      // Row 1: Actionable Pending Queue KPIs
                      Wrap(
                        spacing: 14,
                        runSpacing: 14,
                        children: [
                          _KpiCard(
                            label: 'Pending Users',
                            value: s.pendingUsers.toString(),
                            icon: Icons.person_add_alt_1_outlined,
                            color: AppColors.primary,
                            onTap: () => context.go('/users'),
                          ),
                          _KpiCard(
                            label: 'Pending Prescriptions',
                            value: s.pendingPrescriptions.toString(),
                            icon: Icons.description_outlined,
                            color: AppColors.secondary,
                            onTap: () => context.go('/prescriptions'),
                          ),
                          _KpiCard(
                            label: 'Pending Listings',
                            value: s.pendingListings.toString(),
                            icon: Icons.medication_outlined,
                            color: AppColors.warning,
                            onTap: () => context.go('/listings'),
                          ),
                          _KpiCard(
                            label: 'Pending Claims',
                            value: s.pendingClaims.toString(),
                            icon: Icons.assignment_late_outlined,
                            color: AppColors.capsuleRed,
                            onTap: () => context.go('/claims'),
                          ),
                          _KpiCard(
                            label: 'Open Misuse Reports',
                            value: s.openUserReports.toString(),
                            icon: Icons.flag_outlined,
                            color: AppColors.error,
                            onTap: () => context.go('/reports'),
                          ),
                          _KpiCard(
                            label: 'Expiring ≤ 30 Days',
                            value: s.expiringWithin30Days.toString(),
                            icon: Icons.schedule_outlined,
                            color: AppColors.textSecondary,
                            onTap: () => context.go('/listings'),
                          ),
                        ],
                      ),
                      const SizedBox(height: 20),

                      // Row 2: Quick Review Claims + Needs Attention (Stuck Claims & SLA)
                      Row(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Expanded(
                            flex: 3,
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.stretch,
                              children: [
                                Card(
                              child: Padding(
                                padding: const EdgeInsets.all(20),
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Row(
                                      mainAxisAlignment:
                                          MainAxisAlignment.spaceBetween,
                                      children: [
                                        const Text(
                                          'Urgent / Pending Claims Queue',
                                          style: TextStyle(
                                            fontSize: 15,
                                            fontWeight: FontWeight.w700,
                                          ),
                                        ),
                                        TextButton(
                                          onPressed: () => context.go('/claims'),
                                          child: const Text('View All Claims →'),
                                        ),
                                      ],
                                    ),
                                    const Divider(height: 20),
                                    if (_pendingClaims.isEmpty)
                                      const Padding(
                                        padding: EdgeInsets.symmetric(vertical: 28),
                                        child: Center(
                                          child: Text(
                                            'All pending claim requests are cleared.',
                                            style: TextStyle(
                                              color: AppColors.textSecondary,
                                            ),
                                          ),
                                        ),
                                      )
                                    else
                                      ..._pendingClaims.map(
                                        (c) => ListTile(
                                          contentPadding: EdgeInsets.zero,
                                          leading: CircleAvatar(
                                            backgroundColor: c.prescriptionUrgent
                                                ? AppColors.errorLight
                                                : AppColors.surfaceMuted,
                                            child: Icon(
                                              c.prescriptionUrgent
                                                  ? Icons.priority_high
                                                  : Icons.medication,
                                              color: c.prescriptionUrgent
                                                  ? AppColors.error
                                                  : AppColors.primary,
                                              size: 18,
                                            ),
                                          ),
                                          title: Text(
                                            '${c.medicineName} ${c.strength} (x${c.quantityRequested})',
                                            style: const TextStyle(
                                              fontWeight: FontWeight.w700,
                                              fontSize: 13,
                                            ),
                                          ),
                                          subtitle: Text(
                                            'Patient ${c.patientPublicAlias} · Class ${c.handlingClass}${c.warnings.isNotEmpty ? ' · ${c.warnings.length} warning(s)' : ''}',
                                            style: const TextStyle(fontSize: 12),
                                          ),
                                          trailing: Row(
                                            mainAxisSize: MainAxisSize.min,
                                            children: [
                                              StatusBadge.fromStatus(c.status),
                                              const SizedBox(width: 8),
                                              TextButton(
                                                onPressed: () =>
                                                    context.go('/claims'),
                                                child: const Text('Review'),
                                              ),
                                            ],
                                          ),
                                        ),
                                      ),
                                  ],
                                ),
                              ),
                            ),
                            const SizedBox(height: 16),
                            // Native Bar Chart: Daily Approvals & Handling Class Breakdown
                            Card(
                              child: Padding(
                                padding: const EdgeInsets.all(20),
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    const Text(
                                      'Recent Daily Approvals & Handling Classes',
                                      style: TextStyle(
                                        fontSize: 15,
                                        fontWeight: FontWeight.w700,
                                      ),
                                    ),
                                    const Divider(height: 20),
                                    if (s.approvedPerDay.isEmpty)
                                      const Text(
                                        'No daily verification counts recorded in the selected window yet.',
                                        style: TextStyle(
                                          fontSize: 12,
                                          color: AppColors.textSecondary,
                                        ),
                                      )
                                    else
                                      SizedBox(
                                        height: 130,
                                        child: _DailyBarChart(
                                          items: s.approvedPerDay.length > 10
                                              ? s.approvedPerDay.sublist(
                                                  s.approvedPerDay.length - 10)
                                              : s.approvedPerDay,
                                        ),
                                      ),
                                    if (s.listingsByHandlingClass.isNotEmpty) ...[
                                      const Divider(height: 24),
                                      Wrap(
                                        spacing: 12,
                                        runSpacing: 8,
                                        children: s.listingsByHandlingClass.entries
                                            .map(
                                              (e) => Row(
                                                mainAxisSize: MainAxisSize.min,
                                                children: [
                                                  StatusBadge.handlingClass(e.key),
                                                  const SizedBox(width: 6),
                                                  Text(
                                                    '${e.value}',
                                                    style: const TextStyle(
                                                      fontWeight: FontWeight.w700,
                                                      fontSize: 13,
                                                    ),
                                                  ),
                                                ],
                                              ),
                                            )
                                            .toList(),
                                      ),
                                    ],
                                  ],
                                ),
                              ),
                            ),
                              ],
                            ),
                          ),
                          const SizedBox(width: 16),
                          Expanded(
                            flex: 2,
                            child: Column(
                              children: [
                                Card(
                                  child: Padding(
                                    padding: const EdgeInsets.all(20),
                                    child: Column(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.start,
                                      children: [
                                        const Text(
                                          'Needs Attention & SLA',
                                          style: TextStyle(
                                            fontSize: 15,
                                            fontWeight: FontWeight.w700,
                                          ),
                                        ),
                                        const Divider(height: 20),
                                        _StatLine(
                                          'Avg User Verification',
                                          s.avgVerifyUsersHours != null
                                              ? '${s.avgVerifyUsersHours!.toStringAsFixed(1)} hrs'
                                              : 'N/A',
                                        ),
                                        _StatLine(
                                          'Avg Prescription Review',
                                          s.avgVerifyPrescriptionsHours != null
                                              ? '${s.avgVerifyPrescriptionsHours!.toStringAsFixed(1)} hrs'
                                              : 'N/A',
                                        ),
                                        _StatLine(
                                          'Avg Listing Review',
                                          s.avgVerifyListingsHours != null
                                              ? '${s.avgVerifyListingsHours!.toStringAsFixed(1)} hrs'
                                              : 'N/A',
                                        ),
                                        const Divider(height: 20),
                                        if (s.stuckClaims.isEmpty)
                                          const Text(
                                            'No stuck handover claims (>14 days).',
                                            style: TextStyle(
                                              fontSize: 12,
                                              color: AppColors.success,
                                              fontWeight: FontWeight.w600,
                                            ),
                                          )
                                        else ...[
                                          Text(
                                            '${s.stuckClaims.length} Stuck Claim(s) Requiring Follow-up',
                                            style: const TextStyle(
                                              fontSize: 12,
                                              color: AppColors.error,
                                              fontWeight: FontWeight.w700,
                                            ),
                                          ),
                                          const SizedBox(height: 8),
                                          ...s.stuckClaims.take(5).map(
                                                (sc) => Padding(
                                                  padding: const EdgeInsets.only(
                                                    bottom: 4,
                                                  ),
                                                  child: Text(
                                                    '• Claim ${sc.claimId.length > 8 ? sc.claimId.substring(0, 8) : sc.claimId} — ${sc.ageHours.toStringAsFixed(0)}h old',
                                                    style: const TextStyle(
                                                      fontSize: 12,
                                                    ),
                                                  ),
                                                ),
                                              ),
                                        ],
                                      ],
                                    ),
                                  ),
                                ),
                                const SizedBox(height: 16),
                                Card(
                                  child: Padding(
                                    padding: const EdgeInsets.all(20),
                                    child: Column(
                                      crossAxisAlignment:
                                          CrossAxisAlignment.start,
                                      children: [
                                        const Text(
                                          'Claims Breakdown by Status',
                                          style: TextStyle(
                                            fontSize: 15,
                                            fontWeight: FontWeight.w700,
                                          ),
                                        ),
                                        const Divider(height: 20),
                                        if (s.claimsByStatus.isEmpty)
                                          const Text(
                                            'No claims recorded yet.',
                                            style: TextStyle(
                                              fontSize: 12,
                                              color: AppColors.textSecondary,
                                            ),
                                          )
                                        else
                                          ...s.claimsByStatus.entries.map(
                                            (e) => Padding(
                                              padding: const EdgeInsets.only(
                                                bottom: 8,
                                              ),
                                              child: Row(
                                                mainAxisAlignment:
                                                    MainAxisAlignment.spaceBetween,
                                                children: [
                                                  StatusBadge.fromStatus(e.key),
                                                  Text(
                                                    e.value.toString(),
                                                    style: const TextStyle(
                                                      fontWeight: FontWeight.w700,
                                                    ),
                                                  ),
                                                ],
                                              ),
                                            ),
                                          ),
                                      ],
                                    ),
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
        ),
      ],
    );
  }
}

class _KpiCard extends StatelessWidget {
  final String label;
  final String value;
  final IconData icon;
  final Color color;
  final VoidCallback onTap;

  const _KpiCard({
    required this.label,
    required this.value,
    required this.icon,
    required this.color,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: 210,
      child: Card(
        child: InkWell(
          borderRadius: BorderRadius.circular(14),
          onTap: onTap,
          child: Padding(
            padding: const EdgeInsets.all(18),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    Container(
                      padding: const EdgeInsets.all(8),
                      decoration: BoxDecoration(
                        color: color.withValues(alpha: 0.12),
                        borderRadius: BorderRadius.circular(10),
                      ),
                      child: Icon(icon, color: color, size: 20),
                    ),
                    const Icon(Icons.arrow_forward_ios,
                        size: 13, color: AppColors.textSecondary),
                  ],
                ),
                const SizedBox(height: 14),
                Text(
                  value,
                  style: const TextStyle(
                    fontSize: 28,
                    fontWeight: FontWeight.w800,
                    color: AppColors.textPrimary,
                  ),
                ),
                const SizedBox(height: 2),
                Text(
                  label,
                  style: const TextStyle(
                    fontSize: 12,
                    color: AppColors.textSecondary,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _StatLine extends StatelessWidget {
  final String label;
  final String value;

  const _StatLine(this.label, this.value);

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 8),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Text(label,
              style: const TextStyle(
                  fontSize: 13, color: AppColors.textSecondary)),
          Text(value,
              style: const TextStyle(
                  fontSize: 13, fontWeight: FontWeight.w700)),
        ],
      ),
    );
  }
}

class _DailyBarChart extends StatelessWidget {
  final List<DailyCount> items;

  const _DailyBarChart({required this.items});

  @override
  Widget build(BuildContext context) {
    final maxCount = items.fold<int>(1, (m, e) => e.count > m ? e.count : m);
    return Row(
      crossAxisAlignment: CrossAxisAlignment.end,
      children: items.map((item) {
        final ratio = (item.count / maxCount).clamp(0.08, 1.0);
        final shortDate =
            item.date.length >= 10 ? item.date.substring(5) : item.date;
        return Expanded(
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 4),
            child: Column(
              mainAxisAlignment: MainAxisAlignment.end,
              children: [
                Text(
                  '${item.count}',
                  style: const TextStyle(
                    fontSize: 11,
                    fontWeight: FontWeight.w700,
                    color: AppColors.textPrimary,
                  ),
                ),
                const SizedBox(height: 4),
                Expanded(
                  child: Align(
                    alignment: Alignment.bottomCenter,
                    child: FractionallySizedBox(
                      heightFactor: ratio,
                      widthFactor: 0.65,
                      child: Container(
                        decoration: BoxDecoration(
                          color: AppColors.primary,
                          borderRadius: BorderRadius.circular(6),
                        ),
                      ),
                    ),
                  ),
                ),
                const SizedBox(height: 6),
                Text(
                  shortDate,
                  style: const TextStyle(
                    fontSize: 10,
                    color: AppColors.textSecondary,
                  ),
                  overflow: TextOverflow.ellipsis,
                ),
              ],
            ),
          ),
        );
      }).toList(),
    );
  }
}
