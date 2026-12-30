import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../core/network/dio_client.dart';
import '../../core/theme/app_colors.dart';
import '../../data/models/admin_prescription_model.dart';
import '../../data/models/paged_result.dart';
import '../../data/repositories/api_admin_prescriptions_repository.dart';
import '../../data/repositories/api_admin_users_repository.dart';
import '../../shared/widgets/authenticated_file_viewer.dart';
import '../../shared/widgets/ocr_advisory_panel.dart';
import '../../shared/widgets/page_header.dart';
import '../../shared/widgets/pagination_bar.dart';
import '../../shared/widgets/reason_dialog.dart';
import '../../shared/widgets/status_badge.dart';

/// Admin Prescriptions Queue & Clinical Review Screen.
class PrescriptionsScreen extends StatefulWidget {
  const PrescriptionsScreen({super.key});

  @override
  State<PrescriptionsScreen> createState() => _PrescriptionsScreenState();
}

class _PrescriptionsScreenState extends State<PrescriptionsScreen> {
  PagedResult<AdminPrescriptionModel> _page = PagedResult.empty();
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
      final res =
          await context.read<ApiAdminPrescriptionsRepository>().listPrescriptions(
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

  Future<void> _openReview(AdminPrescriptionModel rx) async {
    final rxRepo = context.read<ApiAdminPrescriptionsRepository>();
    final usersRepo = context.read<ApiAdminUsersRepository>();
    final changed = await showDialog<bool>(
      context: context,
      builder: (_) => _PrescriptionReviewDialog(
        rx: rx,
        rxRepo: rxRepo,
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
          title: 'Prescriptions Verification',
          subtitle:
              'Inspect uploaded prescription scans against catalog items and escalate to doctors when needed',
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
                    ButtonSegment(value: false, label: Text('All Prescriptions')),
                  ],
                  selected: {_pendingOnly},
                  onSelectionChanged: (s) {
                    setState(() => _pendingOnly = s.first);
                    _load(0);
                  },
                ),
                if (!_pendingOnly)
                  SizedBox(
                    width: 180,
                    child: DropdownButtonFormField<String?>(
                      initialValue: _statusFilter,
                      decoration: const InputDecoration(labelText: 'Status'),
                      items: const [
                        DropdownMenuItem(value: null, child: Text('All Statuses')),
                        DropdownMenuItem(value: 'PENDING', child: Text('Pending')),
                        DropdownMenuItem(value: 'APPROVED', child: Text('Approved')),
                        DropdownMenuItem(value: 'REJECTED', child: Text('Rejected')),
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
                              child: Text('No prescriptions found.',
                                  style: TextStyle(color: AppColors.textSecondary)))
                          : SingleChildScrollView(
                              child: SingleChildScrollView(
                                scrollDirection: Axis.horizontal,
                                child: DataTable(
                                  columns: const [
                                    DataColumn(label: Text('ITEMS')),
                                    DataColumn(label: Text('URGENCY')),
                                    DataColumn(label: Text('ISSUED / VALID UNTIL')),
                                    DataColumn(label: Text('SCANS')),
                                    DataColumn(label: Text('OCR')),
                                    DataColumn(label: Text('STATUS')),
                                    DataColumn(label: Text('ACTION')),
                                  ],
                                  rows: _page.content.map((rx) {
                                    return DataRow(
                                      cells: [
                                        DataCell(
                                          ConstrainedBox(
                                            constraints:
                                                const BoxConstraints(maxWidth: 320),
                                            child: Text(
                                              rx.itemsSummary,
                                              overflow: TextOverflow.ellipsis,
                                              style: const TextStyle(
                                                  fontWeight: FontWeight.w600),
                                            ),
                                          ),
                                        ),
                                        DataCell(
                                          rx.urgent
                                              ? const StatusBadge(
                                                  label: 'URGENT',
                                                  fg: AppColors.error,
                                                  bg: AppColors.errorLight,
                                                )
                                              : const StatusBadge(label: 'NORMAL'),
                                        ),
                                        DataCell(Text(
                                            '${DioClient.formatDate(rx.issuedDate)} → ${DioClient.formatDate(rx.validUntil)}')),
                                        DataCell(
                                            Text('${rx.fileIds.length} file(s)')),
                                        DataCell(OcrAdvisoryPanel.badgeFor(
                                            rx.ocrResult)),
                                        DataCell(
                                            StatusBadge.fromStatus(rx.status)),
                                        DataCell(
                                          TextButton.icon(
                                            onPressed: () => _openReview(rx),
                                            icon: const Icon(
                                                Icons.visibility_outlined,
                                                size: 16),
                                            label: const Text('Review'),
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

class _PrescriptionReviewDialog extends StatefulWidget {
  final AdminPrescriptionModel rx;
  final ApiAdminPrescriptionsRepository rxRepo;
  final ApiAdminUsersRepository usersRepo;

  const _PrescriptionReviewDialog({
    required this.rx,
    required this.rxRepo,
    required this.usersRepo,
  });

  @override
  State<_PrescriptionReviewDialog> createState() =>
      _PrescriptionReviewDialogState();
}

class _PrescriptionReviewDialogState extends State<_PrescriptionReviewDialog> {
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
    final rx = widget.rx;
    return Dialog(
      child: SizedBox(
        width: 1020,
        height: 700,
        child: Padding(
          padding: const EdgeInsets.all(24),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                            'Prescription #${rx.id.length > 8 ? rx.id.substring(0, 8) : rx.id}',
                            style: const TextStyle(
                                fontSize: 19, fontWeight: FontWeight.w800)),
                        Text(
                          'Issued ${DioClient.formatDate(rx.issuedDate)} · Valid until ${DioClient.formatDate(rx.validUntil)}',
                          style: const TextStyle(
                              fontSize: 13, color: AppColors.textSecondary),
                        ),
                      ],
                    ),
                  ),
                  if (rx.urgent)
                    const Padding(
                      padding: EdgeInsets.only(right: 8),
                      child: StatusBadge(
                        label: 'URGENT',
                        fg: AppColors.error,
                        bg: AppColors.errorLight,
                      ),
                    ),
                  StatusBadge.fromStatus(rx.status),
                  IconButton(
                    icon: const Icon(Icons.close),
                    onPressed: () => Navigator.of(context).pop(false),
                  ),
                ],
              ),
              const Divider(height: 20),
              if (_error != null) ErrorBanner(message: _error!),
              Expanded(
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    // Left: Prescription items
                    Expanded(
                      flex: 2,
                      child: SingleChildScrollView(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            const Text('Prescribed Medicines',
                                style: TextStyle(
                                    fontWeight: FontWeight.w700, fontSize: 14)),
                            const SizedBox(height: 10),
                            ...rx.items.map(
                              (item) => Container(
                                margin: const EdgeInsets.only(bottom: 10),
                                padding: const EdgeInsets.all(12),
                                decoration: BoxDecoration(
                                  color: AppColors.background,
                                  borderRadius: BorderRadius.circular(10),
                                  border: Border.all(color: AppColors.border),
                                ),
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text(
                                      '${item.genericName} ${item.strength}',
                                      style: const TextStyle(
                                          fontWeight: FontWeight.w700,
                                          fontSize: 14),
                                    ),
                                    const SizedBox(height: 4),
                                    Text(
                                      '${item.dosageForm} · Qty ${item.quantity} ${item.quantityUnit}',
                                      style: const TextStyle(
                                          fontSize: 12,
                                          color: AppColors.textSecondary),
                                    ),
                                  ],
                                ),
                              ),
                            ),
                            if (rx.rejectionReason != null) ...[
                              const SizedBox(height: 12),
                              Text('Rejection Reason: ${rx.rejectionReason}',
                                  style: const TextStyle(
                                      color: AppColors.error,
                                      fontWeight: FontWeight.w600)),
                            ],
                            OcrAdvisoryPanel(ocrResult: rx.ocrResult),
                          ],
                        ),
                      ),
                    ),
                    const SizedBox(width: 20),
                    // Right: Prescription scan viewer
                    Expanded(
                      flex: 3,
                      child: rx.fileIds.isEmpty
                          ? const Center(
                              child: Text('No prescription scans attached.',
                                  style: TextStyle(color: AppColors.textSecondary)))
                          : ListView.separated(
                              itemCount: rx.fileIds.length,
                              separatorBuilder: (_, _) =>
                                  const SizedBox(height: 14),
                              itemBuilder: (_, idx) => AuthenticatedFileViewer(
                                fileId: rx.fileIds[idx],
                                label: 'Prescription Scan ${idx + 1}',
                                height: 340,
                              ),
                            ),
                    ),
                  ],
                ),
              ),
              const Divider(height: 20),
              Row(
                mainAxisAlignment: MainAxisAlignment.end,
                children: [
                  if (rx.status == 'PENDING') ...[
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
                                title: 'Request Doctor Confirmation',
                              );
                              if (pick != null) {
                                await _exec(
                                  () => widget.rxRepo.requestDoctorConfirmation(
                                    prescriptionId: rx.id,
                                    doctorId: pick.doctorId,
                                    note: pick.note,
                                  ),
                                  toast: 'Doctor confirmation request sent.',
                                );
                              }
                            },
                      icon: const Icon(Icons.medical_services_outlined, size: 17),
                      label: const Text('Ask Doctor to Confirm'),
                    ),
                    const SizedBox(width: 10),
                    OutlinedButton.icon(
                      style: OutlinedButton.styleFrom(
                          foregroundColor: AppColors.error),
                      onPressed: _busy
                          ? null
                          : () async {
                              final reason = await showReasonDialog(
                                context,
                                title: 'Reject Prescription',
                                hint:
                                    'Explain why this prescription is rejected (expired, illegible, invalid)...',
                                confirmLabel: 'Reject',
                              );
                              if (reason != null) {
                                await _exec(() =>
                                    widget.rxRepo.reject(rx.id, reason));
                              }
                            },
                      icon: const Icon(Icons.close, size: 17),
                      label: const Text('Reject'),
                    ),
                    const SizedBox(width: 10),
                    ElevatedButton.icon(
                      onPressed: _busy
                          ? null
                          : () => _exec(() => widget.rxRepo.approve(rx.id)),
                      icon: const Icon(Icons.check, size: 17),
                      label: const Text('Approve Prescription'),
                    ),
                  ],
                ],
              ),
            ],
          ),
        ),
      ),
    );
  }
}
