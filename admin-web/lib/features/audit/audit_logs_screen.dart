import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../core/network/dio_client.dart';
import '../../core/theme/app_colors.dart';
import '../../data/models/audit_log_model.dart';
import '../../data/models/paged_result.dart';
import '../../data/repositories/api_admin_audit_repository.dart';
import '../../shared/widgets/page_header.dart';
import '../../shared/widgets/pagination_bar.dart';
import '../../shared/widgets/status_badge.dart';

/// Read-only append-only Audit Trail screen (`/api/v1/admin/audit-logs`).
class AuditLogsScreen extends StatefulWidget {
  const AuditLogsScreen({super.key});

  @override
  State<AuditLogsScreen> createState() => _AuditLogsScreenState();
}

class _AuditLogsScreenState extends State<AuditLogsScreen> {
  final _actionCtrl = TextEditingController();
  final _entityTypeCtrl = TextEditingController();
  PagedResult<AuditLogModel> _page = PagedResult.empty();
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load(0);
  }

  @override
  void dispose() {
    _actionCtrl.dispose();
    _entityTypeCtrl.dispose();
    super.dispose();
  }

  Future<void> _load(int page) async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final res = await context.read<ApiAdminAuditRepository>().listAuditLogs(
            action: _actionCtrl.text,
            entityType: _entityTypeCtrl.text,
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

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        PageHeader(
          title: 'Immutable Audit Logs',
          subtitle:
              'Read-only record of every admin approval, rejection, block, catalog update, and document download',
          onRefresh: () => _load(_page.page),
        ),
        const SizedBox(height: 16),
        if (_error != null) ErrorBanner(message: _error!, onRetry: () => _load(_page.page)),
        Card(
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
            child: Wrap(
              spacing: 12,
              runSpacing: 10,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                SizedBox(
                  width: 240,
                  child: TextField(
                    controller: _actionCtrl,
                    onSubmitted: (_) => _load(0),
                    decoration: const InputDecoration(
                      labelText: 'Action (e.g. FILE_DOWNLOAD)',
                    ),
                  ),
                ),
                SizedBox(
                  width: 220,
                  child: TextField(
                    controller: _entityTypeCtrl,
                    onSubmitted: (_) => _load(0),
                    decoration: const InputDecoration(
                      labelText: 'Entity Type (e.g. users, claims)',
                    ),
                  ),
                ),
                ElevatedButton.icon(
                  onPressed: () => _load(0),
                  icon: const Icon(Icons.filter_alt_outlined, size: 17),
                  label: const Text('Apply Filters'),
                ),
                TextButton(
                  onPressed: () {
                    _actionCtrl.clear();
                    _entityTypeCtrl.clear();
                    _load(0);
                  },
                  child: const Text('Reset'),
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
                              child: Text('No audit log entries match your filter.',
                                  style: TextStyle(color: AppColors.textSecondary)))
                          : SingleChildScrollView(
                              child: SingleChildScrollView(
                                scrollDirection: Axis.horizontal,
                                child: DataTable(
                                  columns: const [
                                    DataColumn(label: Text('TIMESTAMP')),
                                    DataColumn(label: Text('ACTION')),
                                    DataColumn(label: Text('ENTITY')),
                                    DataColumn(label: Text('TARGET ID')),
                                    DataColumn(label: Text('DETAILS')),
                                  ],
                                  rows: _page.content.map((log) {
                                    return DataRow(
                                      cells: [
                                        DataCell(Text(DioClient.formatDateTime(
                                            log.createdAt))),
                                        DataCell(StatusBadge(label: log.action)),
                                        DataCell(Text(log.entityType)),
                                        DataCell(SelectableText(
                                            log.entityId ?? '-')),
                                        DataCell(
                                          ConstrainedBox(
                                            constraints: const BoxConstraints(
                                                maxWidth: 360),
                                            child: SelectableText(
                                              log.details ?? '-',
                                              style: const TextStyle(
                                                fontFamily: 'monospace',
                                                fontSize: 12,
                                              ),
                                            ),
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
