import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../core/network/dio_client.dart';
import '../../core/theme/app_colors.dart';
import '../../data/models/admin_claim_model.dart';
import '../../data/models/paged_result.dart';
import '../../data/repositories/api_admin_claims_repository.dart';
import '../../data/repositories/api_admin_users_repository.dart';
import '../../shared/widgets/page_header.dart';
import '../../shared/widgets/pagination_bar.dart';
import '../../shared/widgets/reason_dialog.dart';
import '../../shared/widgets/status_badge.dart';

/// Admin Claims Approval, Handover Arrangement & Issue Resolution Screen.
class ClaimsScreen extends StatefulWidget {
  const ClaimsScreen({super.key});

  @override
  State<ClaimsScreen> createState() => _ClaimsScreenState();
}

class _ClaimsScreenState extends State<ClaimsScreen> {
  PagedResult<AdminClaimModel> _page = PagedResult.empty();
  bool _pendingOnly = true;
  String? _statusFilter;
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load(0);
  }

  Future<void> _load(int page) async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final res = await context.read<ApiAdminClaimsRepository>().listClaims(
            pendingOnly: _pendingOnly,
            status: _statusFilter,
            page: page,
          );
      if (mounted) {
        setState(() {
          _page = res;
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

  Future<void> _openClaim(AdminClaimModel claim) async {
    final claimsRepo = context.read<ApiAdminClaimsRepository>();
    final usersRepo = context.read<ApiAdminUsersRepository>();
    // Fetch fresh single claim (which also populates `doctorConfirmationStatus`)
    AdminClaimModel fresh = claim;
    try {
      fresh = await claimsRepo.getClaim(claim.id);
    } catch (_) {}

    if (!mounted) return;
    final changed = await showDialog<bool>(
      context: context,
      builder: (_) => _ClaimReviewDialog(
        claim: fresh,
        claimsRepo: claimsRepo,
        usersRepo: usersRepo,
      ),
    );
    if (changed == true && mounted) _load(_page.page);
  }

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        PageHeader(
          title: 'Claims & Handover Desk',
          subtitle:
              'Approve claims (urgent first), arrange admin-mediated handovers, and resolve reported issues',
          onRefresh: () => _load(_page.page),
        ),
        const SizedBox(height: 16),
        if (_error != null) ErrorBanner(message: _error!, onRetry: () => _load(_page.page)),
        Card(
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
            child: Wrap(
              spacing: 12,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                SegmentedButton<bool>(
                  segments: const [
                    ButtonSegment(value: true, label: Text('Pending Queue')),
                    ButtonSegment(value: false, label: Text('All Claims')),
                  ],
                  selected: {_pendingOnly},
                  onSelectionChanged: (s) {
                    setState(() => _pendingOnly = s.first);
                    _load(0);
                  },
                ),
                if (!_pendingOnly)
                  SizedBox(
                    width: 210,
                    child: DropdownButtonFormField<String?>(
                      initialValue: _statusFilter,
                      decoration: const InputDecoration(labelText: 'Status'),
                      items: const [
                        DropdownMenuItem(value: null, child: Text('All Statuses')),
                        DropdownMenuItem(value: 'REQUESTED', child: Text('Requested')),
                        DropdownMenuItem(value: 'ADMIN_APPROVED', child: Text('Admin Approved')),
                        DropdownMenuItem(value: 'HANDOVER_ARRANGED', child: Text('Handover Arranged')),
                        DropdownMenuItem(value: 'COMPLETED', child: Text('Completed')),
                        DropdownMenuItem(value: 'ISSUE_REPORTED', child: Text('Issue Reported')),
                        DropdownMenuItem(value: 'ADMIN_REJECTED', child: Text('Admin Rejected')),
                        DropdownMenuItem(value: 'CANCELLED', child: Text('Cancelled')),
                      ],
                      onChanged: (v) {
                        setState(() => _statusFilter = v);
                        _load(0);
                      },
                    ),
                  ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 14),
        Expanded(
          child: Card(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Expanded(
                  child: _loading
                      ? const Center(child: CircularProgressIndicator())
                      : _page.content.isEmpty
                          ? const Center(
                              child: Text('No claims match the current filter.',
                                  style: TextStyle(color: AppColors.textSecondary)))
                          : SingleChildScrollView(
                              child: SingleChildScrollView(
                                scrollDirection: Axis.horizontal,
                                child: DataTable(
                                  columns: const [
                                    DataColumn(label: Text('MEDICINE')),
                                    DataColumn(label: Text('PATIENT ALIAS')),
                                    DataColumn(label: Text('QTY')),
                                    DataColumn(label: Text('URGENCY')),
                                    DataColumn(label: Text('CLASS')),
                                    DataColumn(label: Text('STATUS')),
                                    DataColumn(label: Text('ACTION')),
                                  ],
                                  rows: _page.content.map((c) {
                                    return DataRow(
                                      cells: [
                                        DataCell(Text(
                                          '${c.medicineName} ${c.strength}',
                                          style: const TextStyle(
                                              fontWeight: FontWeight.w600),
                                        )),
                                        DataCell(Text(c.patientPublicAlias)),
                                        DataCell(Text(
                                            '${c.quantityRequested} ${c.quantityUnit}')),
                                        DataCell(
                                          c.prescriptionUrgent
                                              ? const StatusBadge(
                                                  label: 'URGENT',
                                                  fg: AppColors.error,
                                                  bg: AppColors.errorLight,
                                                )
                                              : const StatusBadge(label: 'NORMAL'),
                                        ),
                                        DataCell(StatusBadge.handlingClass(
                                            c.handlingClass)),
                                        DataCell(
                                            StatusBadge.fromStatus(c.status)),
                                        DataCell(
                                          TextButton.icon(
                                            onPressed: () => _openClaim(c),
                                            icon: const Icon(
                                                Icons.gavel_outlined,
                                                size: 16),
                                            label: const Text('Manage'),
                                          ),
                                        ),
                                      ],
                                    );
                                  }).toList(),
                                ),
                              ),
                            ),
                ),
                PaginationBar(pageData: _page, onPageChanged: _load),
              ],
            ),
          ),
        ),
      ],
    );
  }
}

class _ClaimReviewDialog extends StatefulWidget {
  final AdminClaimModel claim;
  final ApiAdminClaimsRepository claimsRepo;
  final ApiAdminUsersRepository usersRepo;

  const _ClaimReviewDialog({
    required this.claim,
    required this.claimsRepo,
    required this.usersRepo,
  });

  @override
  State<_ClaimReviewDialog> createState() => _ClaimReviewDialogState();
}

class _ClaimReviewDialogState extends State<_ClaimReviewDialog> {
  bool _busy = false;
  String? _error;

  Future<void> _exec(Future<void> Function() fn, {String? toast}) async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await fn();
      if (mounted) {
        if (toast != null) {
          ScaffoldMessenger.of(context).showSnackBar(
            SnackBar(content: Text(toast), backgroundColor: AppColors.success),
          );
        }
        Navigator.of(context).pop(true);
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _error = e.toString();
          _busy = false;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final c = widget.claim;
    return Dialog(
      child: SizedBox(
        width: 760,
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: SingleChildScrollView(
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text('${c.medicineName} ${c.strength}',
                              style: const TextStyle(
                                  fontSize: 19, fontWeight: FontWeight.w800)),
                          Text(
                            'Claim #${c.id.length > 8 ? c.id.substring(0, 8) : c.id} · Qty ${c.quantityRequested} ${c.quantityUnit}',
                            style: const TextStyle(
                                fontSize: 13, color: AppColors.textSecondary),
                          ),
                        ],
                      ),
                    ),
                    StatusBadge.handlingClass(c.handlingClass),
                    const SizedBox(width: 8),
                    StatusBadge.fromStatus(c.status),
                    IconButton(
                      icon: const Icon(Icons.close),
                      onPressed: () => Navigator.of(context).pop(false),
                    ),
                  ],
                ),
                const Divider(height: 20),
                if (_error != null) ErrorBanner(message: _error!),
                if (c.warnings.isNotEmpty)
                  Container(
                    margin: const EdgeInsets.only(bottom: 14),
                    padding: const EdgeInsets.all(12),
                    decoration: BoxDecoration(
                      color: AppColors.warningLight,
                      borderRadius: BorderRadius.circular(10),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        const Text('Safety Warnings:',
                            style: TextStyle(
                                fontWeight: FontWeight.w700, fontSize: 12)),
                        const SizedBox(height: 4),
                        ...c.warnings.map((w) => Text('• $w',
                            style: const TextStyle(fontSize: 12))),
                      ],
                    ),
                  ),
                Wrap(
                  spacing: 24,
                  runSpacing: 12,
                  children: [
                    _Field('Patient Alias', c.patientPublicAlias),
                    _Field('Donor',
                        '${c.pharmacyName ?? c.donorType ?? '-'} (${c.donorDistrict ?? '-'})'),
                    _Field('Prescription Status',
                        '${c.prescriptionStatus ?? '-'} (Valid until ${DioClient.formatDate(c.prescriptionValidUntil)})'),
                    _Field('Doctor Confirmation',
                        c.doctorConfirmationStatus ?? 'NONE'),
                    _Field('Patient Confirmed Handover',
                        DioClient.formatDateTime(c.patientConfirmedAt)),
                    _Field('Donor Confirmed Handover',
                        DioClient.formatDateTime(c.donorConfirmedAt)),
                    if (c.handoverNote != null)
                      _Field('Handover Note', c.handoverNote!),
                    if (c.issueReason != null)
                      _Field('Reported Issue', c.issueReason!),
                    if (c.decisionReason != null)
                      _Field('Decision Reason', c.decisionReason!),
                  ],
                ),
                const Divider(height: 24),
                Wrap(
                  alignment: WrapAlignment.end,
                  spacing: 10,
                  runSpacing: 10,
                  children: [
                    if (c.status == 'REQUESTED') ...[
                      if (c.requiresDoctorConfirmation)
                        OutlinedButton.icon(
                          onPressed: _busy
                              ? null
                              : () async {
                                  List<dynamic> doctorsRaw;
                                  try {
                                    doctorsRaw = await widget.usersRepo
                                        .listApprovedDoctors();
                                  } catch (e) {
                                    if (!mounted) return;
                                    setState(() => _error = e.toString());
                                    return;
                                  }
                                  if (!context.mounted) return;
                                  final pick = await showDoctorSelectionDialog(
                                    context,
                                    doctors: doctorsRaw.cast(),
                                    title:
                                        'Request Doctor Confirmation (Class D)',
                                  );
                                  if (pick != null) {
                                    await _exec(
                                      () => widget.claimsRepo
                                          .requestDoctorConfirmation(
                                        claimId: c.id,
                                        doctorId: pick.doctorId,
                                        note: pick.note,
                                      ),
                                      toast: 'Doctor confirmation requested.',
                                    );
                                  }
                                },
                          icon: const Icon(Icons.medical_services_outlined,
                              size: 17),
                          label: const Text('Request Doctor Confirmation'),
                        ),
                      OutlinedButton.icon(
                        style: OutlinedButton.styleFrom(
                            foregroundColor: AppColors.error),
                        onPressed: _busy
                            ? null
                            : () async {
                                final reason = await showReasonDialog(
                                  context,
                                  title: 'Reject Claim',
                                  hint: 'Explain why this claim is rejected...',
                                  confirmLabel: 'Reject Claim',
                                );
                                if (reason != null) {
                                  await _exec(() =>
                                      widget.claimsRepo.reject(c.id, reason));
                                }
                              },
                        icon: const Icon(Icons.close, size: 17),
                        label: const Text('Reject'),
                      ),
                      ElevatedButton.icon(
                        onPressed: (_busy || c.requiresDoctorConfirmation)
                            ? null
                            : () => _exec(
                                  () => widget.claimsRepo.approve(c.id),
                                  toast: 'Claim approved & stock reserved.',
                                ),
                        icon: const Icon(Icons.check, size: 17),
                        label: const Text('Approve Claim'),
                      ),
                    ],
                    if (c.status == 'ADMIN_APPROVED')
                      ElevatedButton.icon(
                        onPressed: _busy
                            ? null
                            : () async {
                                final note = await showReasonDialog(
                                  context,
                                  title: 'Arrange Handover',
                                  hint:
                                      'Enter pickup location, counter, date/time, and handover instructions...',
                                  confirmLabel: 'Confirm Handover Details',
                                  isDestructive: false,
                                );
                                if (note != null) {
                                  await _exec(
                                    () => widget.claimsRepo
                                        .arrangeHandover(c.id, note),
                                    toast:
                                        'Handover arranged. Both parties notified.',
                                  );
                                }
                              },
                        icon: const Icon(Icons.handshake_outlined, size: 17),
                        label: const Text('Arrange Handover'),
                      ),
                    if (c.status == 'ISSUE_REPORTED') ...[
                      OutlinedButton.icon(
                        style: OutlinedButton.styleFrom(
                            foregroundColor: AppColors.error),
                        onPressed: _busy
                            ? null
                            : () async {
                                final reason = await showReasonDialog(
                                  context,
                                  title: 'Cancel Claim & Release Stock',
                                  hint: 'Resolution note...',
                                  confirmLabel: 'Cancel Claim',
                                );
                                if (reason != null) {
                                  await _exec(() => widget.claimsRepo.resolveIssue(
                                        id: c.id,
                                        action: 'CANCEL',
                                        reason: reason,
                                      ));
                                }
                              },
                        icon: const Icon(Icons.cancel_outlined, size: 17),
                        label: const Text('Resolve: Cancel Claim'),
                      ),
                      ElevatedButton.icon(
                        onPressed: _busy
                            ? null
                            : () async {
                                final reason = await showReasonDialog(
                                  context,
                                  title: 'Resume Handover',
                                  hint: 'Resolution note for resuming handover...',
                                  confirmLabel: 'Resume Handover',
                                  isDestructive: false,
                                );
                                if (reason != null) {
                                  await _exec(() => widget.claimsRepo.resolveIssue(
                                        id: c.id,
                                        action: 'RESUME',
                                        reason: reason,
                                      ));
                                }
                              },
                        icon: const Icon(Icons.play_arrow, size: 17),
                        label: const Text('Resolve: Resume Handover'),
                      ),
                    ],
                  ],
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _Field extends StatelessWidget {
  final String label;
  final String value;

  const _Field(this.label, this.value);

  @override
  Widget build(BuildContext context) {
    return SizedBox(
      width: 320,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(label,
              style: const TextStyle(
                  fontSize: 11,
                  fontWeight: FontWeight.w700,
                  color: AppColors.textSecondary)),
          const SizedBox(height: 2),
          Text(value,
              style:
                  const TextStyle(fontSize: 13, color: AppColors.textPrimary)),
        ],
      ),
    );
  }
}
