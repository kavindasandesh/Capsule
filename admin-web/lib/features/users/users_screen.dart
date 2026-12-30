import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../core/network/dio_client.dart';
import '../../core/theme/app_colors.dart';
import '../../data/models/admin_user_model.dart';
import '../../data/models/paged_result.dart';
import '../../data/repositories/api_admin_users_repository.dart';
import '../../shared/widgets/authenticated_file_viewer.dart';
import '../../shared/widgets/page_header.dart';
import '../../shared/widgets/pagination_bar.dart';
import '../../shared/widgets/reason_dialog.dart';
import '../../shared/widgets/status_badge.dart';

/// Admin Users Queue & Identity Verification Review Screen.
class UsersScreen extends StatefulWidget {
  const UsersScreen({super.key});

  @override
  State<UsersScreen> createState() => _UsersScreenState();
}

class _UsersScreenState extends State<UsersScreen> {
  final _searchCtrl = TextEditingController();
  PagedResult<AdminUserModel> _page = PagedResult.empty();
  bool _pendingOnly = true;
  String? _statusFilter;
  String? _roleFilter;
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load(0);
  }

  @override
  void dispose() {
    _searchCtrl.dispose();
    super.dispose();
  }

  Future<void> _load(int page) async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final res = await context.read<ApiAdminUsersRepository>().listUsers(
            pendingOnly: _pendingOnly,
            status: _statusFilter,
            role: _roleFilter,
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

  Future<void> _openUserReview(AdminUserModel user) async {
    final repo = context.read<ApiAdminUsersRepository>();
    final updated = await showDialog<bool>(
      context: context,
      builder: (_) => _UserReviewDialog(user: user, repo: repo),
    );
    if (updated == true && mounted) {
      _load(_page.page);
    }
  }

  List<AdminUserModel> get _filteredUsers {
    final q = _searchCtrl.text.trim().toLowerCase();
    if (q.isEmpty) return _page.content;
    return _page.content.where((u) {
      return u.fullName.toLowerCase().contains(q) ||
          u.email.toLowerCase().contains(q) ||
          (u.district?.toLowerCase().contains(q) ?? false);
    }).toList();
  }

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        PageHeader(
          title: 'Users & Verification Queue',
          subtitle:
              'Verify NIC, pharmacy licences, SLMC credentials, and manage account blocks',
          onRefresh: () => _load(_page.page),
        ),
        const SizedBox(height: 16),
        if (_error != null) ErrorBanner(message: _error!, onRetry: () => _load(_page.page)),

        // Filter bar
        Card(
          child: Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
            child: Wrap(
              spacing: 12,
              runSpacing: 10,
              crossAxisAlignment: WrapCrossAlignment.center,
              children: [
                SegmentedButton<bool>(
                  segments: const [
                    ButtonSegment(value: true, label: Text('Pending Queue')),
                    ButtonSegment(value: false, label: Text('All Users')),
                  ],
                  selected: {_pendingOnly},
                  onSelectionChanged: (s) {
                    setState(() => _pendingOnly = s.first);
                    _load(0);
                  },
                ),
                if (!_pendingOnly) ...[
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
                  SizedBox(
                    width: 180,
                    child: DropdownButtonFormField<String?>(
                      initialValue: _roleFilter,
                      decoration: const InputDecoration(labelText: 'Role'),
                      items: const [
                        DropdownMenuItem(value: null, child: Text('All Roles')),
                        DropdownMenuItem(value: 'PATIENT', child: Text('Patient')),
                        DropdownMenuItem(value: 'DONOR', child: Text('Donor / Pharmacy')),
                        DropdownMenuItem(value: 'DOCTOR', child: Text('Doctor')),
                        DropdownMenuItem(value: 'ADMIN', child: Text('Admin')),
                      ],
                      onChanged: (v) {
                        setState(() => _roleFilter = v);
                        _load(0);
                      },
                    ),
                  ),
                ],
                SizedBox(
                  width: 240,
                  child: TextField(
                    controller: _searchCtrl,
                    onChanged: (_) => setState(() {}),
                    decoration: const InputDecoration(
                      hintText: 'Filter by name, email, district...',
                      prefixIcon: Icon(Icons.search, size: 18),
                    ),
                  ),
                ),
              ],
            ),
          ),
        ),
        const SizedBox(height: 14),

        // Table
        Expanded(
          child: Card(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Expanded(
                  child: _loading
                      ? const Center(child: CircularProgressIndicator())
                      : _filteredUsers.isEmpty
                          ? const Center(
                              child: Text(
                                'No users match the current filter.',
                                style: TextStyle(color: AppColors.textSecondary),
                              ),
                            )
                          : SingleChildScrollView(
                              child: SingleChildScrollView(
                                scrollDirection: Axis.horizontal,
                                child: DataTable(
                                  columns: const [
                                    DataColumn(label: Text('NAME')),
                                    DataColumn(label: Text('EMAIL')),
                                    DataColumn(label: Text('ROLE')),
                                    DataColumn(label: Text('DISTRICT')),
                                    DataColumn(label: Text('STATUS')),
                                    DataColumn(label: Text('REGISTERED')),
                                    DataColumn(label: Text('ACTION')),
                                  ],
                                  rows: _filteredUsers.map((u) {
                                    return DataRow(
                                      cells: [
                                        DataCell(Text(u.fullName,
                                            style: const TextStyle(
                                                fontWeight: FontWeight.w600))),
                                        DataCell(Text(u.email)),
                                        DataCell(Text(u.roleDisplay)),
                                        DataCell(Text(u.district ?? '-')),
                                        DataCell(
                                          Row(
                                            mainAxisSize: MainAxisSize.min,
                                            children: [
                                              StatusBadge.fromStatus(
                                                u.blocked
                                                    ? 'BLOCKED'
                                                    : u.verificationStatus,
                                              ),
                                            ],
                                          ),
                                        ),
                                        DataCell(Text(
                                            DioClient.formatDate(u.createdAt))),
                                        DataCell(
                                          TextButton.icon(
                                            onPressed: () => _openUserReview(u),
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

class _UserReviewDialog extends StatefulWidget {
  final AdminUserModel user;
  final ApiAdminUsersRepository repo;

  const _UserReviewDialog({required this.user, required this.repo});

  @override
  State<_UserReviewDialog> createState() => _UserReviewDialogState();
}

class _UserReviewDialogState extends State<_UserReviewDialog> {
  late AdminUserModel _user;
  List<StoredFileModel> _files = [];
  bool _loadingFiles = true;
  bool _busy = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _user = widget.user;
    _loadFiles();
  }

  Future<void> _loadFiles() async {
    try {
      final files = await widget.repo.getUserFiles(_user.id);
      if (mounted) {
        setState(() {
          _files = files;
          _loadingFiles = false;
        });
      }
    } catch (e) {
      if (mounted) {
        setState(() {
          _error = e.toString();
          _loadingFiles = false;
        });
      }
    }
  }

  Future<void> _runAction(Future<AdminUserModel> Function() action) async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await action();
      if (mounted) Navigator.of(context).pop(true);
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
    return Dialog(
      child: SizedBox(
        width: 960,
        height: 680,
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
                          _user.fullName,
                          style: const TextStyle(
                              fontSize: 19, fontWeight: FontWeight.w800),
                        ),
                        Text(
                          '${_user.email} · ${_user.roleDisplay}',
                          style: const TextStyle(
                              fontSize: 13, color: AppColors.textSecondary),
                        ),
                      ],
                    ),
                  ),
                  StatusBadge.fromStatus(
                      _user.blocked ? 'BLOCKED' : _user.verificationStatus),
                  const SizedBox(width: 8),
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
                    // Left: Details
                    Expanded(
                      flex: 2,
                      child: SingleChildScrollView(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            _InfoRow('User ID', _user.id),
                            _InfoRow('Phone', _user.phone ?? '-'),
                            _InfoRow('District', _user.district ?? '-'),
                            _InfoRow('NIC Number', _user.nicNumber ?? '-'),
                            if (_user.publicAlias != null)
                              _InfoRow('Public Alias', _user.publicAlias!),
                            if (_user.pharmacyName != null) ...[
                              _InfoRow('Pharmacy Name', _user.pharmacyName!),
                              _InfoRow('Pharmacy Reg No.',
                                  _user.pharmacyRegistrationNo ?? '-'),
                              _InfoRow('Pharmacy Licence No.',
                                  _user.pharmacyLicenseNo ?? '-'),
                            ],
                            if (_user.doctorCouncilRegNo != null)
                              _InfoRow(
                                  'SLMC Reg No.', _user.doctorCouncilRegNo!),
                            if (_user.rejectionReason != null)
                              _InfoRow(
                                  'Rejection Reason', _user.rejectionReason!),
                            _InfoRow('Created',
                                DioClient.formatDateTime(_user.createdAt)),
                          ],
                        ),
                      ),
                    ),
                    const SizedBox(width: 20),
                    // Right: Encrypted verification documents
                    Expanded(
                      flex: 3,
                      child: _loadingFiles
                          ? const Center(child: CircularProgressIndicator())
                          : _files.isEmpty
                              ? const Center(
                                  child: Text(
                                    'No verification documents uploaded yet.\n(Backend requires NIC — plus Pharmacy Licence for pharmacies — before approval.)',
                                    textAlign: TextAlign.center,
                                    style: TextStyle(
                                        color: AppColors.textSecondary),
                                  ),
                                )
                              : ListView.separated(
                                  itemCount: _files.length,
                                  separatorBuilder: (_, _) =>
                                      const SizedBox(height: 14),
                                  itemBuilder: (_, idx) {
                                    final f = _files[idx];
                                    return AuthenticatedFileViewer(
                                      fileId: f.id,
                                      label:
                                          '${f.purpose} · ${f.originalName}',
                                      height: 260,
                                    );
                                  },
                                ),
                    ),
                  ],
                ),
              ),
              const Divider(height: 20),
              // Decision bar
              Row(
                mainAxisAlignment: MainAxisAlignment.end,
                children: [
                  if (!_user.isAdmin) ...[
                    if (_user.blocked)
                      OutlinedButton.icon(
                        onPressed: _busy
                            ? null
                            : () => _runAction(
                                () => widget.repo.unblockUser(_user.id)),
                        icon: const Icon(Icons.lock_open, size: 17),
                        label: const Text('Unblock User'),
                      )
                    else
                      OutlinedButton.icon(
                        style: OutlinedButton.styleFrom(
                            foregroundColor: AppColors.error),
                        onPressed: _busy
                            ? null
                            : () async {
                                final reason = await showReasonDialog(
                                  context,
                                  title: 'Block User Account',
                                  hint:
                                      'Explain why this user is being blocked (revokes tokens & cancels pending claims)...',
                                  confirmLabel: 'Block User',
                                );
                                if (reason != null) {
                                  await _runAction(() =>
                                      widget.repo.blockUser(_user.id, reason));
                                }
                              },
                        icon: const Icon(Icons.block, size: 17),
                        label: const Text('Block'),
                      ),
                    const SizedBox(width: 10),
                  ],
                  if (_user.verificationStatus == 'PENDING') ...[
                    OutlinedButton.icon(
                      style: OutlinedButton.styleFrom(
                          foregroundColor: AppColors.error),
                      onPressed: _busy
                          ? null
                          : () async {
                              final reason = await showReasonDialog(
                                context,
                                title: 'Reject User Verification',
                                hint:
                                    'Provide a clear reason (e.g. blurred NIC image, licence mismatch)...',
                                confirmLabel: 'Reject',
                              );
                              if (reason != null) {
                                await _runAction(() =>
                                    widget.repo.rejectUser(_user.id, reason));
                              }
                            },
                      icon: const Icon(Icons.close, size: 17),
                      label: const Text('Reject'),
                    ),
                    const SizedBox(width: 10),
                    ElevatedButton.icon(
                      onPressed: _busy
                          ? null
                          : () => _runAction(
                              () => widget.repo.approveUser(_user.id)),
                      icon: const Icon(Icons.check, size: 17),
                      label: const Text('Approve User'),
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

class _InfoRow extends StatelessWidget {
  final String label;
  final String value;

  const _InfoRow(this.label, this.value);

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 10),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(label,
              style: const TextStyle(
                  fontSize: 11,
                  fontWeight: FontWeight.w700,
                  color: AppColors.textSecondary)),
          const SizedBox(height: 2),
          SelectableText(value,
              style:
                  const TextStyle(fontSize: 13, color: AppColors.textPrimary)),
        ],
      ),
    );
  }
}
