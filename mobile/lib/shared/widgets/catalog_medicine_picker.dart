import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../core/network/dio_client.dart';
import '../../core/theme/app_colors.dart';
import '../../data/models/catalog_medicine_model.dart';
import '../../data/repositories/catalog_repository.dart';

/// Opens a searchable bottom sheet of medicines from `GET /api/v1/catalog`.
Future<CatalogMedicineModel?> showCatalogMedicinePicker(
  BuildContext context, {
  bool excludeRestrictedForDonation = false,
}) async {
  CatalogRepository? repo;
  try {
    repo = context.read<CatalogRepository>();
  } catch (_) {
    return null;
  }

  return showModalBottomSheet<CatalogMedicineModel>(
    context: context,
    isScrollControlled: true,
    backgroundColor: Colors.white,
    shape: const RoundedRectangleBorder(
      borderRadius: BorderRadius.vertical(top: Radius.circular(20)),
    ),
    builder: (ctx) => _CatalogPickerSheet(
      catalogRepository: repo!,
      excludeRestrictedForDonation: excludeRestrictedForDonation,
    ),
  );
}

class _CatalogPickerSheet extends StatefulWidget {
  final CatalogRepository catalogRepository;
  final bool excludeRestrictedForDonation;

  const _CatalogPickerSheet({
    required this.catalogRepository,
    required this.excludeRestrictedForDonation,
  });

  @override
  State<_CatalogPickerSheet> createState() => _CatalogPickerSheetState();
}

class _CatalogPickerSheetState extends State<_CatalogPickerSheet> {
  final _searchController = TextEditingController();
  List<CatalogMedicineModel> _all = [];
  List<CatalogMedicineModel> _filtered = [];
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _loadCatalog();
  }

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  Future<void> _loadCatalog() async {
    try {
      final list = await widget.catalogRepository.searchMedicines(size: 100);
      final usable = widget.excludeRestrictedForDonation
          ? list.where((m) => !m.isRestrictedForDonation).toList()
          : list;
      if (mounted) {
        setState(() {
          _all = usable;
          _filtered = usable;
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

  void _onSearchChanged(String query) {
    final q = query.trim().toLowerCase();
    setState(() {
      if (q.isEmpty) {
        _filtered = _all;
      } else {
        _filtered = _all
            .where(
              (m) =>
                  m.displayName.toLowerCase().contains(q) ||
                  m.genericName.toLowerCase().contains(q) ||
                  m.category.toLowerCase().contains(q) ||
                  m.code.toLowerCase().contains(q) ||
                  (m.exampleBrand?.toLowerCase().contains(q) ?? false),
            )
            .toList();
      }
    });
  }

  @override
  Widget build(BuildContext context) {
    return DraggableScrollableSheet(
      initialChildSize: 0.78,
      minChildSize: 0.5,
      maxChildSize: 0.92,
      expand: false,
      builder: (context, scrollController) {
        return Padding(
          padding: const EdgeInsets.fromLTRB(20, 16, 20, 16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Center(
                child: Container(
                  width: 40,
                  height: 4,
                  decoration: BoxDecoration(
                    color: AppColors.borderLight,
                    borderRadius: BorderRadius.circular(2),
                  ),
                ),
              ),
              const SizedBox(height: 14),
              const Text(
                'Select Approved Medicine',
                style: TextStyle(
                  fontFamily: 'PlusJakartaSans',
                  fontSize: 18,
                  fontWeight: FontWeight.w800,
                  color: AppColors.textPrimaryLight,
                ),
              ),
              const SizedBox(height: 10),
              TextField(
                controller: _searchController,
                onChanged: _onSearchChanged,
                decoration: InputDecoration(
                  hintText: 'Search by generic name, brand, or category...',
                  prefixIcon: const Icon(Icons.search),
                  contentPadding:
                      const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
                  border: OutlineInputBorder(
                    borderRadius: BorderRadius.circular(12),
                    borderSide: const BorderSide(color: AppColors.borderLight),
                  ),
                ),
              ),
              const SizedBox(height: 12),
              Expanded(
                child: _loading
                    ? const Center(child: CircularProgressIndicator())
                    : _error != null
                        ? Center(
                            child: Text(
                              _error!,
                              style: const TextStyle(color: AppColors.capsuleRed),
                            ),
                          )
                        : _filtered.isEmpty
                            ? const Center(
                                child: Text(
                                  'No matching medicines in catalog.',
                                  style:
                                      TextStyle(color: AppColors.textSecondaryLight),
                                ),
                              )
                            : ListView.separated(
                                controller: scrollController,
                                itemCount: _filtered.length,
                                separatorBuilder: (_, _) =>
                                    const Divider(height: 1, color: AppColors.borderLight),
                                itemBuilder: (context, index) {
                                  final med = _filtered[index];
                                  final forms = med.allowedDosageForms
                                      .map(DioClient.formatDosageForm)
                                      .join(', ');
                                  return ListTile(
                                    contentPadding:
                                        const EdgeInsets.symmetric(vertical: 4),
                                    title: Text(
                                      med.displayName,
                                      style: const TextStyle(
                                        fontFamily: 'PlusJakartaSans',
                                        fontWeight: FontWeight.w700,
                                        fontSize: 14,
                                      ),
                                    ),
                                    subtitle: Text(
                                      '${med.category} · Class ${med.handlingClass}${forms.isNotEmpty ? ' · $forms' : ''}',
                                      style: const TextStyle(
                                        fontFamily: 'PlusJakartaSans',
                                        fontSize: 12,
                                        color: AppColors.textSecondaryLight,
                                      ),
                                    ),
                                    trailing: const Icon(
                                      Icons.chevron_right,
                                      color: AppColors.primary,
                                    ),
                                    onTap: () => Navigator.of(context).pop(med),
                                  );
                                },
                              ),
              ),
            ],
          ),
        );
      },
    );
  }
}
