import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import '../../../core/config/env.dart';
import '../../../core/network/dio_client.dart';
import '../../../core/router/app_router.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/utils/date_helpers.dart';
import '../../../core/utils/validators.dart';
import '../../../data/models/catalog_medicine_model.dart';
import '../../../data/models/medicine_listing_model.dart';
import '../../../data/models/user_model.dart';
import '../../../shared/widgets/app_button.dart';
import '../../../shared/widgets/catalog_medicine_picker.dart';
import '../../../shared/widgets/upload_tile.dart';
import '../../auth/controllers/auth_controller.dart';
import '../controllers/donor_controller.dart';

/// Screen 2 in Prototype: "List a medicine" donation form wired to [DonorController].
class ListMedicineScreen extends StatefulWidget {
  const ListMedicineScreen({super.key});

  @override
  State<ListMedicineScreen> createState() => _ListMedicineScreenState();
}

class _ListMedicineScreenState extends State<ListMedicineScreen> {
  final _formKey = GlobalKey<FormState>();
  final _genericNameController = TextEditingController();
  final _brandNameController = TextEditingController();
  final _strengthController = TextEditingController();
  final _quantityController = TextEditingController();
  final _batchNumberController = TextEditingController();
  final _expiryDateController = TextEditingController();
  final _priceController = TextEditingController();

  String _dosageForm = 'Tablet';
  String _unit = 'tablets';
  DateTime? _selectedExpiryDate;
  bool _isDonate = true; // [ Donate | Fair price ]
  CatalogMedicineModel? _selectedCatalog;

  final List<String> _photoPaths = [];
  final List<String> _photoNames = [];

  List<String> _dosageForms = const [
    'Tablet',
    'Capsule',
    'Oral Solution',
    'Oral Granules',
    'SC Injection',
    'SC Pen',
    'IV Infusion',
    'IV Injection',
    'IM Injection',
    'Inhalation',
    'Implant',
  ];

  Future<void> _pickFromCatalog() async {
    final selected = await showCatalogMedicinePicker(
      context,
      excludeRestrictedForDonation: true,
    );
    if (selected != null && mounted) {
      final allowed = selected.allowedDosageForms
          .map(DioClient.formatDosageForm)
          .toList();
      setState(() {
        _selectedCatalog = selected;
        _genericNameController.text = selected.displayName;
        if (selected.exampleBrand != null && _brandNameController.text.isEmpty) {
          _brandNameController.text = selected.exampleBrand!;
        }
        if (allowed.isNotEmpty) {
          _dosageForms = allowed;
          _dosageForm = allowed.first;
          final apiForm = DioClient.mapDosageFormToApi(_dosageForm);
          _unit = DioClient.formatQuantityUnit(
            DioClient.defaultQuantityUnitForDosageForm(apiForm),
          );
        }
      });
    }
  }

  @override
  void dispose() {
    _genericNameController.dispose();
    _brandNameController.dispose();
    _strengthController.dispose();
    _quantityController.dispose();
    _batchNumberController.dispose();
    _expiryDateController.dispose();
    _priceController.dispose();
    super.dispose();
  }

  Future<void> _pickPhoto() async {
    if (_photoPaths.length >= 5) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Maximum 5 photos allowed.')),
      );
      return;
    }

    final picked = await pickValidatedImage(context);
    if (picked != null && mounted) {
      setState(() {
        _photoPaths.add(picked.path);
        _photoNames.add(picked.displayLabel);
      });
    }
  }

  Future<void> _selectExpiryDate() async {
    final now = DateTime.now();
    final picked = await showDatePicker(
      context: context,
      initialDate: now.add(const Duration(days: 240)), // ~8 months
      firstDate: now,
      lastDate: now.add(const Duration(days: 365 * 5)),
      helpText: 'SELECT EXPIRY DATE (MIN 6 MONTHS)',
    );

    if (picked != null) {
      final months = DateHelpers.monthsLeft(picked);
      if (months < Env.minShelfLifeMonths) {
        if (!mounted) return;
        showDialog(
          context: context,
          builder: (ctx) => AlertDialog(
            title: const Text('Invalid Shelf Life'),
            content: Text(
              'Medicines must have at least ${Env.minShelfLifeMonths} months of shelf life remaining to be listed on CAPSULE.\n\nSelected date only has $months months remaining.',
            ),
            actions: [
              TextButton(
                onPressed: () => Navigator.pop(ctx),
                child: const Text('OK'),
              ),
            ],
          ),
        );
        return;
      }

      setState(() {
        _selectedExpiryDate = picked;
        _expiryDateController.text = DateHelpers.formatExpiry(picked);
      });
    }
  }

  Future<void> _handleSubmit() async {
    if (!(_formKey.currentState?.validate() ?? false)) return;

    if (_selectedExpiryDate == null) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Please select an expiry date.'),
          backgroundColor: AppColors.capsuleRed,
        ),
      );
      return;
    }

    if (_photoPaths.length < 2) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Please attach at least 2 photos (pack front, batch no., expiry).'),
          backgroundColor: AppColors.capsuleRed,
        ),
      );
      return;
    }

    final auth = context.read<AuthController>();
    final user = auth.currentUser;
    final donorCtrl = context.read<DonorController>();

    if (user == null) return;

    final listing = MedicineListingModel(
      id: 'med-${DateTime.now().millisecondsSinceEpoch}',
      catalogId: _selectedCatalog?.id,
      catalogCode: _selectedCatalog?.code,
      handlingClass: _selectedCatalog?.handlingClass,
      isCombination: _selectedCatalog?.isCombination ?? false,
      donorId: user.id,
      donorDisplayName: user.name,
      donorType: user.activeRole == UserRole.pharmacy ? 'pharmacy' : 'individual',
      genericName: _genericNameController.text.trim(),
      brandName: _brandNameController.text.trim(),
      strength: _strengthController.text.trim(),
      dosageForm: _dosageForm,
      quantity: int.parse(_quantityController.text.trim()),
      unit: _unit,
      batchNumber: _batchNumberController.text.trim(),
      expiryDate: _selectedExpiryDate!,
      packaging: 'sealed',
      offerType: _isDonate ? OfferType.donate : OfferType.fairPrice,
      price: !_isDonate ? double.tryParse(_priceController.text.trim()) : null,
      district: user.district ?? 'Colombo',
      imageUrls: _photoPaths,
      status: ListingStatus.submitted,
      createdAt: DateTime.now(),
    );

    final success = await donorCtrl.createListing(listing);

    if (!mounted) return;

    if (success) {
      context.push(AppRoutes.listingSuccess);
    } else {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(donorCtrl.errorMessage ?? 'Failed to submit listing.'),
          backgroundColor: AppColors.capsuleRed,
        ),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final donorCtrl = context.watch<DonorController>();

    return Scaffold(
      backgroundColor: Colors.white,
      appBar: AppBar(
        leading: IconButton(
          icon: const Icon(Icons.arrow_back),
          onPressed: () {
            if (context.canPop()) {
              context.pop();
            } else {
              context.go(AppRoutes.donorHome);
            }
          },
        ),
        backgroundColor: Colors.white,
      ),
      body: SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.symmetric(horizontal: 24.0, vertical: 8.0),
          child: Form(
            key: _formKey,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                const Text(
                  'List a medicine',
                  style: TextStyle(
                    fontFamily: 'PlusJakartaSans',
                    fontSize: 24,
                    fontWeight: FontWeight.w800,
                    color: AppColors.textPrimaryLight,
                  ),
                ),
                const SizedBox(height: 6),
                const Text(
                  'Admins check every listing before it goes live.',
                  style: TextStyle(
                    fontFamily: 'PlusJakartaSans',
                    fontSize: 13,
                    color: AppColors.textSecondaryLight,
                  ),
                ),
                const SizedBox(height: 20),

                // Photos section (2-5 photos)
                Row(
                  mainAxisAlignment: MainAxisAlignment.spaceBetween,
                  children: [
                    const Text(
                      'Photos (2-5) · pack front, batch, expiry',
                      style: TextStyle(
                        fontFamily: 'PlusJakartaSans',
                        fontSize: 12,
                        fontWeight: FontWeight.w600,
                        color: AppColors.textSecondaryLight,
                      ),
                    ),
                    Text(
                      '${_photoPaths.length}/5 photos',
                      style: const TextStyle(
                        fontFamily: 'PlusJakartaSans',
                        fontSize: 11,
                        color: AppColors.primary,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 10),

                // Photo Boxes Row
                SizedBox(
                  height: 76,
                  child: ListView(
                    scrollDirection: Axis.horizontal,
                    children: [
                      // Render uploaded photo tiles
                      ..._photoNames.asMap().entries.map((entry) {
                        final idx = entry.key;
                        final name = entry.value;
                        return Container(
                          width: 80,
                          margin: const EdgeInsets.only(right: 10),
                          padding: const EdgeInsets.all(4),
                          decoration: BoxDecoration(
                            color: AppColors.surfaceSecondaryLight.withValues(alpha: 0.3),
                            borderRadius: BorderRadius.circular(14),
                            border: Border.all(color: AppColors.primary, width: 1.5),
                          ),
                          child: Stack(
                            alignment: Alignment.center,
                            children: [
                              Column(
                                mainAxisAlignment: MainAxisAlignment.center,
                                children: [
                                  const Icon(Icons.check, size: 20, color: AppColors.primary),
                                  const SizedBox(height: 4),
                                  Text(
                                    name,
                                    maxLines: 1,
                                    overflow: TextOverflow.ellipsis,
                                    style: const TextStyle(
                                      fontFamily: 'PlusJakartaSans',
                                      fontSize: 10,
                                      fontWeight: FontWeight.w600,
                                      color: AppColors.primary,
                                    ),
                                  ),
                                ],
                              ),
                              Positioned(
                                top: -4,
                                right: -4,
                                child: InkWell(
                                  onTap: () {
                                    setState(() {
                                      _photoPaths.removeAt(idx);
                                      _photoNames.removeAt(idx);
                                    });
                                  },
                                  child: const Icon(Icons.cancel, size: 18, color: AppColors.capsuleRed),
                                ),
                              ),
                            ],
                          ),
                        );
                      }),

                      // Add photo button
                      if (_photoPaths.length < 5)
                        InkWell(
                          onTap: _pickPhoto,
                          borderRadius: BorderRadius.circular(14),
                          child: Container(
                            width: 80,
                            decoration: BoxDecoration(
                              color: Colors.transparent,
                              borderRadius: BorderRadius.circular(14),
                              border: Border.all(
                                color: AppColors.primary.withValues(alpha: 0.5),
                                width: 1.2,
                              ),
                            ),
                            child: Column(
                              mainAxisAlignment: MainAxisAlignment.center,
                              children: const [
                                Icon(Icons.camera_alt_outlined, size: 20, color: AppColors.primary),
                                SizedBox(height: 4),
                                Text(
                                  'Add photo',
                                  style: TextStyle(
                                    fontFamily: 'PlusJakartaSans',
                                    fontSize: 11,
                                    fontWeight: FontWeight.w600,
                                    color: AppColors.primary,
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ),
                    ],
                  ),
                ),
                const SizedBox(height: 20),

                // Generic Name
                const Text(
                  'Generic name',
                  style: TextStyle(
                    fontFamily: 'PlusJakartaSans',
                    fontSize: 12,
                    fontWeight: FontWeight.w600,
                    color: AppColors.textSecondaryLight,
                  ),
                ),
                const SizedBox(height: 6),
                TextFormField(
                  controller: _genericNameController,
                  decoration: InputDecoration(
                    hintText: 'Tap search icon to pick from NMRA catalog',
                    suffixIcon: IconButton(
                      icon: const Icon(Icons.search, color: AppColors.primary),
                      tooltip: 'Browse approved catalog',
                      onPressed: _pickFromCatalog,
                    ),
                    contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(12),
                      borderSide: const BorderSide(color: AppColors.borderLight),
                    ),
                  ),
                  onChanged: (_) {
                    if (_selectedCatalog != null &&
                        _genericNameController.text.trim() !=
                            _selectedCatalog!.displayName) {
                      setState(() => _selectedCatalog = null);
                    }
                  },
                  validator: (v) => Validators.validateRequired(v, 'Generic Name'),
                ),
                const SizedBox(height: 14),

                // 2-Column Row: Strength & Dosage form
                Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Text(
                            'Strength',
                            style: TextStyle(
                              fontFamily: 'PlusJakartaSans',
                              fontSize: 12,
                              fontWeight: FontWeight.w600,
                              color: AppColors.textSecondaryLight,
                            ),
                          ),
                          const SizedBox(height: 6),
                          TextFormField(
                            controller: _strengthController,
                            decoration: InputDecoration(
                              hintText: 'e.g. 400 mg',
                              contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
                              border: OutlineInputBorder(
                                borderRadius: BorderRadius.circular(12),
                                borderSide: const BorderSide(color: AppColors.borderLight),
                              ),
                            ),
                            validator: (v) => Validators.validateRequired(v, 'Strength'),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Text(
                            'Dosage form',
                            style: TextStyle(
                              fontFamily: 'PlusJakartaSans',
                              fontSize: 12,
                              fontWeight: FontWeight.w600,
                              color: AppColors.textSecondaryLight,
                            ),
                          ),
                          const SizedBox(height: 6),
                          DropdownButtonFormField<String>(
                            initialValue: _dosageForm,
                            decoration: InputDecoration(
                              contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
                              border: OutlineInputBorder(
                                borderRadius: BorderRadius.circular(12),
                                borderSide: const BorderSide(color: AppColors.borderLight),
                              ),
                            ),
                            items: _dosageForms
                                .map((f) => DropdownMenuItem(value: f, child: Text(f)))
                                .toList(),
                            onChanged: (val) {
                              if (val != null) {
                                setState(() {
                                  _dosageForm = val;
                                  _unit = val == 'Tablet'
                                      ? 'tablets'
                                      : (val == 'Capsule' ? 'capsules' : 'units');
                                });
                              }
                            },
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 14),

                // 2-Column Row: Quantity & Batch number
                Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Text(
                            'Quantity',
                            style: TextStyle(
                              fontFamily: 'PlusJakartaSans',
                              fontSize: 12,
                              fontWeight: FontWeight.w600,
                              color: AppColors.textSecondaryLight,
                            ),
                          ),
                          const SizedBox(height: 6),
                          TextFormField(
                            controller: _quantityController,
                            keyboardType: TextInputType.number,
                            decoration: InputDecoration(
                              hintText: 'e.g. 30',
                              contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
                              border: OutlineInputBorder(
                                borderRadius: BorderRadius.circular(12),
                                borderSide: const BorderSide(color: AppColors.borderLight),
                              ),
                            ),
                            validator: Validators.validateQuantity,
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Text(
                            'Batch number',
                            style: TextStyle(
                              fontFamily: 'PlusJakartaSans',
                              fontSize: 12,
                              fontWeight: FontWeight.w600,
                              color: AppColors.textSecondaryLight,
                            ),
                          ),
                          const SizedBox(height: 6),
                          TextFormField(
                            controller: _batchNumberController,
                            decoration: InputDecoration(
                              hintText: 'e.g. IM-2291',
                              contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
                              border: OutlineInputBorder(
                                borderRadius: BorderRadius.circular(12),
                                borderSide: const BorderSide(color: AppColors.borderLight),
                              ),
                            ),
                            validator: (v) => Validators.validateRequired(v, 'Batch Number'),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 14),

                // 2-Column Row: Expiry date & Offer type
                Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Text(
                            'Expiry date (>= 6 mos)',
                            style: TextStyle(
                              fontFamily: 'PlusJakartaSans',
                              fontSize: 12,
                              fontWeight: FontWeight.w600,
                              color: AppColors.textSecondaryLight,
                            ),
                          ),
                          const SizedBox(height: 6),
                          TextFormField(
                            controller: _expiryDateController,
                            readOnly: true,
                            onTap: _selectExpiryDate,
                            decoration: InputDecoration(
                              hintText: 'Select date',
                              suffixIcon: const Icon(Icons.calendar_today, size: 18),
                              contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
                              border: OutlineInputBorder(
                                borderRadius: BorderRadius.circular(12),
                                borderSide: const BorderSide(color: AppColors.borderLight),
                              ),
                            ),
                          ),
                        ],
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Text(
                            'Offer type',
                            style: TextStyle(
                              fontFamily: 'PlusJakartaSans',
                              fontSize: 12,
                              fontWeight: FontWeight.w600,
                              color: AppColors.textSecondaryLight,
                            ),
                          ),
                          const SizedBox(height: 6),
                          Container(
                            height: 48,
                            decoration: BoxDecoration(
                              color: AppColors.surfaceSecondaryLight.withValues(alpha: 0.5),
                              borderRadius: BorderRadius.circular(12),
                              border: Border.all(color: AppColors.borderLight),
                            ),
                            child: Row(
                              children: [
                                Expanded(
                                  child: InkWell(
                                    onTap: () => setState(() => _isDonate = true),
                                    borderRadius: BorderRadius.circular(10),
                                    child: Container(
                                      margin: const EdgeInsets.all(4),
                                      decoration: BoxDecoration(
                                        color: _isDonate ? Colors.white : Colors.transparent,
                                        borderRadius: BorderRadius.circular(10),
                                        boxShadow: _isDonate
                                            ? [
                                                BoxShadow(
                                                  color: Colors.black.withValues(alpha: 0.05),
                                                  blurRadius: 4,
                                                ),
                                              ]
                                            : null,
                                      ),
                                      child: Center(
                                        child: Text(
                                          'Donate',
                                          style: TextStyle(
                                            fontFamily: 'PlusJakartaSans',
                                            fontSize: 12,
                                            fontWeight: _isDonate ? FontWeight.w700 : FontWeight.w500,
                                            color: _isDonate
                                                ? AppColors.primary
                                                : AppColors.textSecondaryLight,
                                          ),
                                        ),
                                      ),
                                    ),
                                  ),
                                ),
                                Expanded(
                                  child: InkWell(
                                    onTap: () => setState(() => _isDonate = false),
                                    borderRadius: BorderRadius.circular(10),
                                    child: Container(
                                      margin: const EdgeInsets.all(4),
                                      decoration: BoxDecoration(
                                        color: !_isDonate ? Colors.white : Colors.transparent,
                                        borderRadius: BorderRadius.circular(10),
                                        boxShadow: !_isDonate
                                            ? [
                                                BoxShadow(
                                                  color: Colors.black.withValues(alpha: 0.05),
                                                  blurRadius: 4,
                                                ),
                                              ]
                                            : null,
                                      ),
                                      child: Center(
                                        child: Text(
                                          'Fair price',
                                          style: TextStyle(
                                            fontFamily: 'PlusJakartaSans',
                                            fontSize: 12,
                                            fontWeight: !_isDonate ? FontWeight.w700 : FontWeight.w500,
                                            color: !_isDonate
                                                ? AppColors.primary
                                                : AppColors.textSecondaryLight,
                                          ),
                                        ),
                                      ),
                                    ),
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 14),

                // Price input field (visible ONLY when Fair price is selected)
                if (!_isDonate) ...[
                  const Text(
                    'Fair Price (LKR)',
                    style: TextStyle(
                      fontFamily: 'PlusJakartaSans',
                      fontSize: 12,
                      fontWeight: FontWeight.w600,
                      color: AppColors.textSecondaryLight,
                    ),
                  ),
                  const SizedBox(height: 6),
                  TextFormField(
                    controller: _priceController,
                    keyboardType: TextInputType.number,
                    decoration: InputDecoration(
                      prefixText: 'Rs. ',
                      hintText: 'e.g. 1500',
                      contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
                      border: OutlineInputBorder(
                        borderRadius: BorderRadius.circular(12),
                        borderSide: const BorderSide(color: AppColors.borderLight),
                      ),
                    ),
                    validator: (v) {
                      if (!_isDonate) {
                        if (v == null || v.trim().isEmpty) {
                          return 'Fair price is required';
                        }
                        final parsed = double.tryParse(v.trim());
                        if (parsed == null || parsed <= 0) {
                          return 'Enter a valid positive price';
                        }
                      }
                      return null;
                    },
                  ),
                  const SizedBox(height: 14),
                ],

                const SizedBox(height: 24),

                // Submit for verification Button
                AppButton(
                  text: 'Submit for verification',
                  isLoading: donorCtrl.isLoading,
                  onPressed: _handleSubmit,
                ),
                const SizedBox(height: 16),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
