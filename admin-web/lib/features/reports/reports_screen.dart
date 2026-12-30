import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../core/network/dio_client.dart';
import '../../core/theme/app_colors.dart';
import '../../data/models/admin_report_model.dart';
import '../../data/models/paged_result.dart';
import '../../data/repositories/api_admin_reports_repository.dart';
import '../../shared/widgets/page_header.dart';
import '../../shared/widgets/pagination_bar.dart';
import '../../shared/widgets/status_badge.dart';

/// Admin Misuse & Safety Reports Queue Screen (`/api/v1/admin/user-reports`).
class ReportsScreen extends StatefulWidget {
  const ReportsScreen({super.key});

  @override
  State<ReportsScreen> createState() => _ReportsScreenState();
}

class _ReportsScreenState extends State<ReportsScreen> {
  PagedResult<AdminReportModel> _page = PagedResult.empty();
  String? _statusFilter;
  String? _typeFilter;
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
      final res = await context.read<ApiAdminReportsRepository>().listReports(
            status: _statusFilter,
            type: _typeFilter,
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

  Future<void> _startReview(AdminReportModel r) async {
    try {
      await context.read<ApiAdminReportsRepository>().startReview(r.id);
      if (mounted) _load(_page.page);
    } catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text(e.toString()), backgroundColor: AppColors.error),
        );
      }
    }
  }

  Future<void> _openResolve(AdminReportModel r) async {
    String selectedAction =
        (r.reportType == 'SUSPICIOUS_LISTING' && r.reportedListingId != null)
            ? 'REJECT_LISTING'
            : 'RESOLVE_NO_ACTION';
    final noteCtrl = TextEditingController();
    final formKey = GlobalKey<FormState>();

    final confirmed = await showDialog<bool>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setDlgState) => AlertDialog(
          title: const Text('Resolve Misuse Report',
              style: TextStyle(fontWeight: FontWeight.w800)),
          content: SizedBox(
            width: 480,
            child: Form(
              key: formKey,
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  Text('Description: ${r.description}',
                      style: const TextStyle(fontSize: 13)),
                  const SizedBox(height: 14),
                  DropdownButtonFormField<String>(
                    initialValue: selectedAction,
                    decoration: const InputDecoration(labelText: 'Resolution Action'),
                    items: [
                      const DropdownMenuItem(
                          value: 'DISMISS', child: Text('Dismiss Report')),
                      const DropdownMenuItem(
                          value: 'RESOLVE_NO_ACTION',
                          child: Text('Resolve (No Enforcement Action)')),
                      if (r.reportedUserId != null)
                        const DropdownMenuItem(
                            value: 'BLOCK_USER',
                            child: Text('Block Reported User')),
                      if (r.reportedListingId != null)
                        const DropdownMenuItem(
                            value: 'REJECT_LISTING',
                            child: Text('Reject Reported Listing')),
                    ],
                    onChanged: (v) {
                      if (v != null) setDlgState(() => selectedAction = v);
                    },
                  ),
                  const SizedBox(height: 12),
                  TextFormField(
                    controller: noteCtrl,
                    maxLines: 3,
                    decoration: const InputDecoration(
                      labelText: 'Resolution Note (mandatory)',
                      hintText: 'Summarize investigation outcome...',
                    ),
                    validator: (v) => (v == null || v.trim().length < 5)
                        ? 'Enter at least 5 characters.'
                        : null,
                  ),
                ],
              ),
            ),
          ),
          actions: [
            TextButton(
                onPressed: () => Navigator.of(ctx).pop(false),
                child: const Text('Cancel')),
            ElevatedButton(
              onPressed: () {
                if (formKey.currentState?.validate() ?? false) {
                  Navigator.of(ctx).pop(true);
                }
              },
              child: const Text('Confirm Resolution'),
            ),
          ],
        ),
      ),
    );

    final note = noteCtrl.text.trim();
    noteCtrl.dispose();
    if (confirmed != true || !mounted) return;
    try {
      await context.read<ApiAdminReportsRepository>().resolve(
            id: r.id,
            action: selectedAction,
            note: note,
          );
      if (mounted) _load(_page.page);
    } catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text(e.toString()), backgroundColor: AppColors.error),
        );
      }
    }
  }

  Future<void> _openDetails(AdminReportModel r) async {
    await showDialog<void>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: const Text('Report Details',
            style: TextStyle(fontWeight: FontWeight.w800)),
        content: SizedBox(
          width: 520,
          child: SingleChildScrollView(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              children: [
                Text('Type: ${r.reportType.replaceAll('_', ' ')}',
                    style: const TextStyle(fontWeight: FontWeight.w700)),
                const SizedBox(height: 6),
                Text('Status: ${r.status}'),
                Text('Reporter: ${r.reporterFullName ?? r.reporterEmail ?? '-'}'),
                if (r.reportedUserId != null)
                  Text('Reported User ID: ${r.reportedUserId}'),
                if (r.reportedListingId != null)
                  Text('Reported Listing ID: ${r.reportedListingId}'),
                if (r.claimId != null) Text('Claim ID: ${r.claimId}'),
                const SizedBox(height: 12),
                const Text('Description',
                    style: TextStyle(fontWeight: FontWeight.w700)),
                const SizedBox(height: 4),
                Text(r.description),
                if (r.resolutionNote != null &&
                    r.resolutionNote!.trim().isNotEmpty) ...[
                  const SizedBox(height: 12),
                  const Text('Resolution Note',
                      style: TextStyle(fontWeight: FontWeight.w700)),
                  const SizedBox(height: 4),
                  Text(r.resolutionNote!),
                ],
              ],
            ),
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(),
            child: const Text('Close'),
          ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        PageHeader(
          title: 'Misuse & Safety Reports',
          subtitle:
              'Investigate suspicious listings or users (reporter identity stays hidden from reported accounts)',
          onRefresh: () => _load(_page.page),
        ),
        const SizedBox(height: 16),
        if (_error != null) ErrorBanner(message: _error!, onRetry: () => _load(_page.page)),
        Card(
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
            child: Wrap(
              spacing: 12,
              children: [
                SizedBox(
                  width: 180,
                  child: DropdownButtonFormField<String?>(
                    initialValue: _statusFilter,
                    decoration: const InputDecoration(labelText: 'Status'),
                    items: const [
                      DropdownMenuItem(value: null, child: Text('All Statuses')),
                      DropdownMenuItem(value: 'OPEN', child: Text('Open')),
                      DropdownMenuItem(value: 'REVIEWED', child: Text('In Review')),
                      DropdownMenuItem(value: 'RESOLVED', child: Text('Resolved')),
                      DropdownMenuItem(value: 'DISMISSED', child: Text('Dismissed')),
                    ],
                    onChanged: (v) {
                      setState(() => _statusFilter = v);
                      _load(0);
                    },
                  ),
                ),
                SizedBox(
                  width: 210,
                  child: DropdownButtonFormField<String?>(
                    initialValue: _typeFilter,
                    decoration: const InputDecoration(labelText: 'Report Type'),
                    items: const [
                      DropdownMenuItem(value: null, child: Text('All Types')),
                      DropdownMenuItem(
                          value: 'SUSPICIOUS_LISTING',
                          child: Text('Suspicious Listing')),
                      DropdownMenuItem(
                          value: 'SUSPICIOUS_USER', child: Text('Suspicious User')),
                    ],
                    onChanged: (v) {
                      setState(() => _typeFilter = v);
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
                              child: Text('No misuse reports found.',
                                  style: TextStyle(color: AppColors.textSecondary)))
                          : SingleChildScrollView(
                              child: SingleChildScrollView(
                                scrollDirection: Axis.horizontal,
                                child: DataTable(
                                  columns: const [
                                    DataColumn(label: Text('TYPE')),
                                    DataColumn(label: Text('REPORTER')),
                                    DataColumn(label: Text('DESCRIPTION')),
                                    DataColumn(label: Text('STATUS')),
                                    DataColumn(label: Text('CREATED')),
                                    DataColumn(label: Text('ACTIONS')),
                                  ],
                                  rows: _page.content.map((r) {
                                    return DataRow(
                                      cells: [
                                        DataCell(Text(
                                            r.reportType.replaceAll('_', ' '),
                                            style: const TextStyle(
                                                fontWeight: FontWeight.w600))),
                                        DataCell(Text(r.reporterFullName ??
                                            r.reporterEmail ??
                                            '-')),
                                        DataCell(
                                          ConstrainedBox(
                                            constraints: const BoxConstraints(
                                                maxWidth: 320),
                                            child: Text(r.description,
                                                overflow: TextOverflow.ellipsis),
                                          ),
                                        ),
                                        DataCell(StatusBadge.fromStatus(r.status)),
                                        DataCell(Text(
                                            DioClient.formatDate(r.createdAt))),
                                        DataCell(
                                          Row(
                                            mainAxisSize: MainAxisSize.min,
                                            children: [
                                              TextButton(
                                                onPressed: () => _openDetails(r),
                                                child: const Text('View'),
                                              ),
                                              if (r.status == 'OPEN')
                                                TextButton(
                                                  onPressed: () => _startReview(r),
                                                  child: const Text('Start Review'),
                                                ),
                                              if (r.status == 'OPEN' ||
                                                  r.status == 'REVIEWED')
                                                TextButton(
                                                  onPressed: () => _openResolve(r),
                                                  child: const Text('Resolve'),
                                                ),
                                            ],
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
