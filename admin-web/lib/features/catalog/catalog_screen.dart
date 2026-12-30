import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../core/network/dio_client.dart';
import '../../core/theme/app_colors.dart';
import '../../data/models/catalog_medicine_model.dart';
import '../../data/models/paged_result.dart';
import '../../data/repositories/api_admin_catalog_repository.dart';
import '../../shared/widgets/page_header.dart';
import '../../shared/widgets/pagination_bar.dart';
import '../../shared/widgets/status_badge.dart';

/// Admin NMRA Medicine Catalog Management Screen (Create, Edit, Deactivate).
class CatalogScreen extends StatefulWidget {
  const CatalogScreen({super.key});

  @override
  State<CatalogScreen> createState() => _CatalogScreenState();
}

class _CatalogScreenState extends State<CatalogScreen> {
  final _searchController = TextEditingController();
  PagedResult<CatalogMedicineModel> _page = PagedResult.empty();
  String? _classFilter;
  bool? _activeFilter;
  bool _loading = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _load(0);
  }

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  Future<void> _load(int page) async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final res = await context.read<ApiAdminCatalogRepository>().listCatalog(
            query: _searchController.text,
            handlingClass: _classFilter,
            active: _activeFilter,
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

  Future<void> _openForm([CatalogMedicineModel? existing]) async {
    final repo = context.read<ApiAdminCatalogRepository>();
    final saved = await showDialog<bool>(
      context: context,
      builder: (_) => _CatalogFormDialog(existing: existing, repo: repo),
    );
    if (saved == true && mounted) _load(_page.page);
  }

  Future<void> _toggleActive(CatalogMedicineModel med, bool activate) async {
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(activate ? 'Reactivate Medicine?' : 'Deactivate Medicine?'),
        content: Text(
          activate
              ? 'Reactivating "${med.displayName}" (${med.code}) makes it available again for new prescriptions and donor listings.'
              : 'Deactivating "${med.displayName}" (${med.code}) removes it from new prescriptions and donor listings without deleting historical records.',
        ),
        actions: [
          TextButton(
              onPressed: () => Navigator.of(ctx).pop(false),
              child: const Text('Cancel')),
          ElevatedButton(
            style: ElevatedButton.styleFrom(
                backgroundColor:
                    activate ? AppColors.success : AppColors.error),
            onPressed: () => Navigator.of(ctx).pop(true),
            child: Text(activate ? 'Reactivate' : 'Deactivate'),
          ),
        ],
      ),
    );
    if (ok != true || !mounted) return;
    try {
      await context.read<ApiAdminCatalogRepository>().setActive(med.id, activate);
      if (mounted) _load(_page.page);
    } catch (e) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          SnackBar(content: Text(e.toString()), backgroundColor: AppColors.error),
        );
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        PageHeader(
          title: 'Approved Medicine Catalog',
          subtitle:
              'Manage NMRA handling classes (A: Open, B: Pharmacy, C: Blocked Cold-Chain, D: Special-Risk) and dosage forms',
          onRefresh: () => _load(_page.page),
          actions: [
            ElevatedButton.icon(
              onPressed: () => _openForm(),
              icon: const Icon(Icons.add, size: 18),
              label: const Text('Add Medicine'),
            ),
          ],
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
                  width: 300,
                  child: TextField(
                    controller: _searchController,
                    onSubmitted: (_) => _load(0),
                    decoration: InputDecoration(
                      hintText: 'Search generic name, brand, or code...',
                      prefixIcon: const Icon(Icons.search, size: 18),
                      suffixIcon: IconButton(
                        icon: const Icon(Icons.arrow_forward, size: 18),
                        onPressed: () => _load(0),
                      ),
                    ),
                  ),
                ),
                SizedBox(
                  width: 210,
                  child: DropdownButtonFormField<String?>(
                    initialValue: _classFilter,
                    decoration: const InputDecoration(labelText: 'Handling Class'),
                    items: const [
                      DropdownMenuItem(value: null, child: Text('All Classes')),
                      DropdownMenuItem(value: 'A', child: Text('Class A (Standard)')),
                      DropdownMenuItem(value: 'B', child: Text('Class B (Pharmacy)')),
                      DropdownMenuItem(value: 'C', child: Text('Class C (Blocked)')),
                      DropdownMenuItem(value: 'D', child: Text('Class D (Special Risk)')),
                    ],
                    onChanged: (v) {
                      setState(() => _classFilter = v);
                      _load(0);
                    },
                  ),
                ),
                SizedBox(
                  width: 170,
                  child: DropdownButtonFormField<bool?>(
                    initialValue: _activeFilter,
                    decoration: const InputDecoration(labelText: 'Visibility'),
                    items: const [
                      DropdownMenuItem(value: null, child: Text('All Entries')),
                      DropdownMenuItem(value: true, child: Text('Active Only')),
                      DropdownMenuItem(value: false, child: Text('Inactive Only')),
                    ],
                    onChanged: (v) {
                      setState(() => _activeFilter = v);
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
                              child: Text(
                                'No catalog medicines match your filters.',
                                style: TextStyle(color: AppColors.textSecondary),
                              ),
                            )
                          : SingleChildScrollView(
                              child: SingleChildScrollView(
                                scrollDirection: Axis.horizontal,
                                child: DataTable(
                                  columns: const [
                                    DataColumn(label: Text('CODE')),
                                    DataColumn(label: Text('NAME')),
                                    DataColumn(label: Text('CATEGORY')),
                                    DataColumn(label: Text('CLASS')),
                                    DataColumn(label: Text('NMRA')),
                                    DataColumn(label: Text('STATUS')),
                                    DataColumn(label: Text('DOSAGE FORMS')),
                                    DataColumn(label: Text('ACTIONS')),
                                  ],
                                  rows: _page.content.map((m) {
                                    return DataRow(
                                      cells: [
                                        DataCell(Text(m.code,
                                            style: const TextStyle(
                                                fontWeight: FontWeight.w700))),
                                        DataCell(Text(
                                            '${m.displayName}${m.combination ? ' (Combo)' : ''}')),
                                        DataCell(Text(m.category)),
                                        DataCell(
                                            StatusBadge.handlingClass(m.handlingClass)),
                                        DataCell(StatusBadge.fromStatus(m.nmraStatus)),
                                        DataCell(StatusBadge.fromStatus(
                                            m.active ? 'ACTIVE' : 'INACTIVE')),
                                        DataCell(Text(m.allowedDosageForms
                                            .map(DioClient.formatDosageForm)
                                            .join(', '))),
                                        DataCell(
                                          Row(
                                            mainAxisSize: MainAxisSize.min,
                                            children: [
                                              IconButton(
                                                tooltip: 'Edit',
                                                icon: const Icon(Icons.edit_outlined,
                                                    size: 18),
                                                onPressed: () => _openForm(m),
                                              ),
                                              if (m.active)
                                                IconButton(
                                                  tooltip: 'Deactivate',
                                                  icon: const Icon(
                                                      Icons.visibility_off_outlined,
                                                      size: 18,
                                                      color: AppColors.error),
                                                  onPressed: () =>
                                                      _toggleActive(m, false),
                                                )
                                              else
                                                IconButton(
                                                  tooltip: 'Reactivate',
                                                  icon: const Icon(
                                                      Icons.visibility_outlined,
                                                      size: 18,
                                                      color: AppColors.success),
                                                  onPressed: () =>
                                                      _toggleActive(m, true),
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

class _CatalogFormDialog extends StatefulWidget {
  final CatalogMedicineModel? existing;
  final ApiAdminCatalogRepository repo;

  const _CatalogFormDialog({this.existing, required this.repo});

  @override
  State<_CatalogFormDialog> createState() => _CatalogFormDialogState();
}

class _CatalogFormDialogState extends State<_CatalogFormDialog> {
  final _formKey = GlobalKey<FormState>();
  late final TextEditingController _codeCtrl;
  late final TextEditingController _genericCtrl;
  late final TextEditingController _displayCtrl;
  late final TextEditingController _categoryCtrl;
  late final TextEditingController _brandCtrl;
  late String _handlingClass;
  late String _nmraStatus;
  late bool _combination;
  late Set<String> _selectedForms;
  bool _busy = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    final e = widget.existing;
    _codeCtrl = TextEditingController(text: e?.code ?? '');
    _genericCtrl = TextEditingController(text: e?.genericName ?? '');
    _displayCtrl = TextEditingController(text: e?.displayName ?? '');
    _categoryCtrl = TextEditingController(text: e?.category ?? 'Oncology');
    _brandCtrl = TextEditingController(text: e?.exampleBrand ?? '');
    _handlingClass = e?.handlingClass ?? 'A';
    _nmraStatus = e?.nmraStatus ?? 'REGISTERED';
    _combination = e?.combination ?? false;
    _selectedForms = Set.of(e?.allowedDosageForms ?? const ['TABLET']);
  }

  @override
  void dispose() {
    _codeCtrl.dispose();
    _genericCtrl.dispose();
    _displayCtrl.dispose();
    _categoryCtrl.dispose();
    _brandCtrl.dispose();
    super.dispose();
  }

  Future<void> _save() async {
    if (!(_formKey.currentState?.validate() ?? false)) return;
    if (_selectedForms.isEmpty) {
      setState(() => _error = 'Select at least one allowed dosage form.');
      return;
    }
    setState(() {
      _busy = true;
      _error = null;
    });
    final model = CatalogMedicineModel(
      id: widget.existing?.id ?? '',
      code: _codeCtrl.text.trim(),
      genericName: _genericCtrl.text.trim(),
      displayName: _displayCtrl.text.trim(),
      category: _categoryCtrl.text.trim(),
      indicationGroup: widget.existing?.indicationGroup,
      drugClass: widget.existing?.drugClass,
      exampleBrand: _brandCtrl.text.trim().isEmpty ? null : _brandCtrl.text.trim(),
      formDescription: widget.existing?.formDescription,
      handlingClass: _handlingClass,
      nmraStatus: _nmraStatus,
      combination: _combination,
      active: widget.existing?.active ?? true,
      allowedDosageForms: _selectedForms.toList(),
    );
    try {
      if (widget.existing == null) {
        await widget.repo.create(model);
      } else {
        await widget.repo.update(widget.existing!.id, model);
      }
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
    return AlertDialog(
      title: Text(
        widget.existing == null ? 'Add Catalog Medicine' : 'Edit Catalog Medicine',
        style: const TextStyle(fontWeight: FontWeight.w800),
      ),
      content: SizedBox(
        width: 560,
        child: SingleChildScrollView(
          child: Form(
            key: _formKey,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (_error != null) ErrorBanner(message: _error!),
                Row(
                  children: [
                    Expanded(
                      child: TextFormField(
                        controller: _codeCtrl,
                        decoration: const InputDecoration(labelText: 'Code (e.g. ONC-99)'),
                        validator: (v) =>
                            (v == null || v.trim().isEmpty) ? 'Required' : null,
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: TextFormField(
                        controller: _categoryCtrl,
                        decoration: const InputDecoration(labelText: 'Category'),
                        validator: (v) =>
                            (v == null || v.trim().isEmpty) ? 'Required' : null,
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 12),
                TextFormField(
                  controller: _genericCtrl,
                  decoration: const InputDecoration(labelText: 'Generic Name'),
                  validator: (v) =>
                      (v == null || v.trim().isEmpty) ? 'Required' : null,
                ),
                const SizedBox(height: 12),
                TextFormField(
                  controller: _displayCtrl,
                  decoration: const InputDecoration(labelText: 'Display Name'),
                  validator: (v) =>
                      (v == null || v.trim().isEmpty) ? 'Required' : null,
                ),
                const SizedBox(height: 12),
                TextFormField(
                  controller: _brandCtrl,
                  decoration: const InputDecoration(labelText: 'Example Brand (Optional)'),
                ),
                const SizedBox(height: 12),
                Row(
                  children: [
                    Expanded(
                      child: DropdownButtonFormField<String>(
                        initialValue: _handlingClass,
                        decoration: const InputDecoration(labelText: 'Handling Class'),
                        items: const [
                          DropdownMenuItem(value: 'A', child: Text('A — Standard')),
                          DropdownMenuItem(value: 'B', child: Text('B — Pharmacy Only')),
                          DropdownMenuItem(value: 'C', child: Text('C — Cold Chain (Blocked)')),
                          DropdownMenuItem(value: 'D', child: Text('D — Special Risk')),
                        ],
                        onChanged: (v) {
                          if (v != null) setState(() => _handlingClass = v);
                        },
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: DropdownButtonFormField<String>(
                        initialValue: _nmraStatus,
                        decoration: const InputDecoration(labelText: 'NMRA Status'),
                        items: const [
                          DropdownMenuItem(value: 'REGISTERED', child: Text('REGISTERED')),
                          DropdownMenuItem(value: 'UNKNOWN', child: Text('UNKNOWN')),
                          DropdownMenuItem(value: 'NOT_REGISTERED', child: Text('NOT_REGISTERED')),
                        ],
                        onChanged: (v) {
                          if (v != null) setState(() => _nmraStatus = v);
                        },
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 8),
                SwitchListTile(
                  contentPadding: EdgeInsets.zero,
                  title: const Text('Combination Medicine (e.g. 24mg/26mg)',
                      style: TextStyle(fontSize: 13)),
                  value: _combination,
                  onChanged: (v) => setState(() => _combination = v),
                ),
                const SizedBox(height: 8),
                const Text('Allowed Dosage Forms',
                    style: TextStyle(
                        fontSize: 12,
                        fontWeight: FontWeight.w700,
                        color: AppColors.textSecondary)),
                const SizedBox(height: 6),
                Wrap(
                  spacing: 6,
                  runSpacing: 6,
                  children: DioClient.allDosageForms.map((f) {
                    final selected = _selectedForms.contains(f);
                    return FilterChip(
                      label: Text(DioClient.formatDosageForm(f)),
                      selected: selected,
                      onSelected: (on) {
                        setState(() {
                          if (on) {
                            _selectedForms.add(f);
                          } else {
                            _selectedForms.remove(f);
                          }
                        });
                      },
                    );
                  }).toList(),
                ),
              ],
            ),
          ),
        ),
      ),
      actions: [
        TextButton(
            onPressed: _busy ? null : () => Navigator.of(context).pop(false),
            child: const Text('Cancel')),
        ElevatedButton(
          onPressed: _busy ? null : _save,
          child: Text(widget.existing == null ? 'Create' : 'Save Changes'),
        ),
      ],
    );
  }
}
