import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../core/network/dio_client.dart';
import '../../core/theme/app_colors.dart';
import '../../data/models/admin_listing_model.dart';
import '../../data/models/paged_result.dart';
import '../../data/repositories/api_admin_listings_repository.dart';
import '../../shared/widgets/authenticated_file_viewer.dart';
import '../../shared/widgets/ocr_advisory_panel.dart';
import '../../shared/widgets/page_header.dart';
import '../../shared/widgets/pagination_bar.dart';
import '../../shared/widgets/reason_dialog.dart';
import '../../shared/widgets/status_badge.dart';

/// Admin Medicine Listings Queue & Review Screen (with Class D special-risk flow).
class ListingsScreen extends StatefulWidget {
  const ListingsScreen({super.key});

  @override
  State<ListingsScreen> createState() => _ListingsScreenState();
}

class _ListingsScreenState extends State<ListingsScreen> {
  PagedResult<AdminListingModel> _page = PagedResult.empty();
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
      final res = await context.read<ApiAdminListingsRepository>().listListings(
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

  Future<void> _openReview(AdminListingModel listing) async {
    final repo = context.read<ApiAdminListingsRepository>();
    final changed = await showDialog<bool>(
      context: context,
      builder: (_) => _ListingReviewDialog(listing: listing, repo: repo),
    );
    if (changed == true && mounted) _load(_page.page);
  }

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        PageHeader(
          title: 'Medicine Listings Verification',
          subtitle:
              'Verify pack photos, expiry dates, batch numbers, and Class D special-risk sign-off',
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
                    ButtonSegment(value: false, label: Text('All Listings')),
                  ],
                  selected: {_pendingOnly},
                  onSelectionChanged: (s) {
                    setState(() => _pendingOnly = s.first);
                    _load(0);
                  },
                ),
                if (!_pendingOnly)
                  SizedBox(
                    width: 190,
                    child: DropdownButtonFormField<String?>(
                      initialValue: _statusFilter,
                      decoration: const InputDecoration(labelText: 'Status'),
                      items: const [
                        DropdownMenuItem(value: null, child: Text('All Statuses')),
                        DropdownMenuItem(value: 'PENDING', child: Text('Pending')),
                        DropdownMenuItem(value: 'APPROVED', child: Text('Approved')),
                        DropdownMenuItem(value: 'RESERVED', child: Text('Reserved')),
                        DropdownMenuItem(value: 'COMPLETED', child: Text('Completed')),
                        DropdownMenuItem(value: 'REJECTED', child: Text('Rejected')),
                        DropdownMenuItem(value: 'WITHDRAWN', child: Text('Withdrawn')),
                        DropdownMenuItem(value: 'EXPIRED', child: Text('Expired')),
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
                              child: Text('No listings found.',
                                  style: TextStyle(color: AppColors.textSecondary)))
                          : SingleChildScrollView(
                              child: SingleChildScrollView(
                                scrollDirection: Axis.horizontal,
                                child: DataTable(
                                  columns: const [
                                    DataColumn(label: Text('MEDICINE')),
                                    DataColumn(label: Text('CLASS')),
                                    DataColumn(label: Text('QTY (AVAIL / TOTAL)')),
                                    DataColumn(label: Text('EXPIRY')),
                                    DataColumn(label: Text('TYPE')),
                                    DataColumn(label: Text('OCR')),
                                    DataColumn(label: Text('STATUS')),
                                    DataColumn(label: Text('ACTION')),
                                  ],
                                  rows: _page.content.map((l) {
                                    return DataRow(
                                      cells: [
                                        DataCell(Text(
                                          '${l.medicineName} ${l.strength}',
                                          style: const TextStyle(
                                              fontWeight: FontWeight.w600),
                                        )),
                                        DataCell(StatusBadge.handlingClass(
                                            l.handlingClass)),
                                        DataCell(Text(
                                            '${l.quantityAvailable} / ${l.quantityTotal} ${l.quantityUnit}')),
                                        DataCell(Text(
                                            '${DioClient.formatDate(l.expiryDate)} (${l.monthsLeft}m)')),
                                        DataCell(Text(l.listingType == 'DONATE'
                                            ? 'Donate'
                                            : 'Fair Price')),
                                        DataCell(OcrAdvisoryPanel.badgeFor(
                                            l.ocrResult)),
                                        DataCell(
                                            StatusBadge.fromStatus(l.status)),
                                        DataCell(
                                          TextButton.icon(
                                            onPressed: () => _openReview(l),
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

class _ListingReviewDialog extends StatefulWidget {
  final AdminListingModel listing;
  final ApiAdminListingsRepository repo;

  const _ListingReviewDialog({required this.listing, required this.repo});

  @override
  State<_ListingReviewDialog> createState() => _ListingReviewDialogState();
}

class _ListingReviewDialogState extends State<_ListingReviewDialog> {
  late AdminListingModel _listing;
  bool _busy = false;
  bool _changed = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _listing = widget.listing;
  }

  Future<void> _verifySpecialRisk() async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final updated = await widget.repo.verifySpecialRisk(_listing.id);
      if (mounted) {
        setState(() {
          _listing = updated;
          _changed = true;
          _busy = false;
        });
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

  Future<void> _decide(Future<AdminListingModel> Function() fn) async {
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      await fn();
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
    final l = _listing;
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) Navigator.of(context).pop(_changed);
      },
      child: Dialog(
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
                        Text('${l.medicineName} ${l.strength}',
                            style: const TextStyle(
                                fontSize: 19, fontWeight: FontWeight.w800)),
                        Text(
                          '${l.catalogCode} · ${l.dosageForm} · Donor Type: ${l.donorType ?? '-'}',
                          style: const TextStyle(
                              fontSize: 13, color: AppColors.textSecondary),
                        ),
                      ],
                    ),
                  ),
                  StatusBadge.handlingClass(l.handlingClass),
                  const SizedBox(width: 8),
                  StatusBadge.fromStatus(l.status),
                  IconButton(
                    icon: const Icon(Icons.close),
                    onPressed: () => Navigator.of(context).pop(_changed),
                  ),
                ],
              ),
              const Divider(height: 20),
              if (_error != null) ErrorBanner(message: _error!),
              if (l.nmraWarning || l.needsSpecialRiskVerification)
                Container(
                  margin: const EdgeInsets.only(bottom: 12),
                  padding: const EdgeInsets.all(12),
                  decoration: BoxDecoration(
                    color: AppColors.warningLight,
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: Row(
                    children: [
                      const Icon(Icons.warning_amber_rounded,
                          color: AppColors.warning),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Text(
                          [
                            if (l.nmraWarning)
                              'NMRA registration status is UNKNOWN — manually verify registration & pack authenticity.',
                            if (l.needsSpecialRiskVerification)
                              'Class D Special-Risk Medicine: You must click "Verify Special Risk" before approving.',
                          ].join(' '),
                          style: const TextStyle(
                            fontSize: 12,
                            fontWeight: FontWeight.w600,
                            color: AppColors.textPrimary,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),
              Expanded(
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Expanded(
                      flex: 2,
                      child: SingleChildScrollView(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            _KV('Batch Number', l.batchNumber ?? '-'),
                            _KV('Expiry Date',
                                '${DioClient.formatDate(l.expiryDate)} (${l.monthsLeft} months left)'),
                            _KV('Quantity',
                                'Available ${l.quantityAvailable} / Total ${l.quantityTotal} (Reserved: ${l.quantityReserved}, Handed Over: ${l.quantityHandedOver})'),
                            _KV('Packaging',
                                l.packagingSealed ? 'Sealed' : 'Opened'),
                            _KV('Offer Type',
                                l.listingType == 'DONATE'
                                    ? 'Free Donation'
                                    : 'Fair Price (${l.priceNote ?? '-'})'),
                            _KV('NMRA Status', l.nmraStatus),
                            _KV('Special-Risk Verified',
                                l.specialRiskVerified ? 'Yes' : 'No'),
                            if (l.storageNote != null)
                              _KV('Storage Note', l.storageNote!),
                            if (l.rejectionReason != null)
                              _KV('Rejection Reason', l.rejectionReason!),
                            OcrAdvisoryPanel(ocrResult: l.ocrResult),
                          ],
                        ),
                      ),
                    ),
                    const SizedBox(width: 20),
                    Expanded(
                      flex: 3,
                      child: l.photoFileIds.isEmpty
                          ? const Center(
                              child: Text('No medicine pack photos uploaded.',
                                  style: TextStyle(color: AppColors.textSecondary)))
                          : ListView.separated(
                              itemCount: l.photoFileIds.length,
                              separatorBuilder: (_, _) =>
                                  const SizedBox(height: 14),
                              itemBuilder: (_, idx) => AuthenticatedFileViewer(
                                fileId: l.photoFileIds[idx],
                                label: 'Pack Photo ${idx + 1}',
                                height: 300,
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
                  if (l.status == 'PENDING') ...[
                    if (l.needsSpecialRiskVerification) ...[
                      OutlinedButton.icon(
                        style: OutlinedButton.styleFrom(
                          foregroundColor: AppColors.warning,
                          side: const BorderSide(color: AppColors.warning),
                        ),
                        onPressed: _busy ? null : _verifySpecialRisk,
                        icon: const Icon(Icons.shield_outlined, size: 17),
                        label: const Text('1. Verify Special Risk (Class D)'),
                      ),
                      const SizedBox(width: 10),
                    ],
                    OutlinedButton.icon(
                      style: OutlinedButton.styleFrom(
                          foregroundColor: AppColors.error),
                      onPressed: _busy
                          ? null
                          : () async {
                              final reason = await showReasonDialog(
                                context,
                                title: 'Reject Listing',
                                hint:
                                    'Explain why this listing is rejected (broken seal, unreadable batch, short expiry)...',
                                confirmLabel: 'Reject',
                              );
                              if (reason != null) {
                                await _decide(
                                    () => widget.repo.reject(l.id, reason));
                              }
                            },
                      icon: const Icon(Icons.close, size: 17),
                      label: const Text('Reject'),
                    ),
                    const SizedBox(width: 10),
                    ElevatedButton.icon(
                      onPressed: (_busy || l.needsSpecialRiskVerification)
                          ? null
                          : () => _decide(() => widget.repo.approve(l.id)),
                      icon: const Icon(Icons.check, size: 17),
                      label: const Text('Approve Listing'),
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

class _KV extends StatelessWidget {
  final String k;
  final String v;

  const _KV(this.k, this.v);

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 10),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(k,
              style: const TextStyle(
                  fontSize: 11,
                  fontWeight: FontWeight.w700,
                  color: AppColors.textSecondary)),
          const SizedBox(height: 2),
          Text(v,
              style: const TextStyle(fontSize: 13, color: AppColors.textPrimary)),
        ],
      ),
    );
  }
}
