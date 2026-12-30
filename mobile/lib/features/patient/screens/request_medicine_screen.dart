import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import '../../../core/network/dio_client.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/utils/validators.dart';
import '../../../data/models/catalog_medicine_model.dart';
import '../../../data/models/prescription_model.dart';
import '../../../shared/widgets/app_button.dart';
import '../../../shared/widgets/catalog_medicine_picker.dart';
import '../../../shared/widgets/step_row.dart';
import '../../../shared/widgets/upload_tile.dart';
import '../../auth/controllers/auth_controller.dart';
import '../controllers/patient_controller.dart';

/// Screen where patients submit a prescription with structured items and images.
class RequestMedicineScreen extends StatefulWidget {
  const RequestMedicineScreen({super.key});

  @override
  State<RequestMedicineScreen> createState() => _RequestMedicineScreenState();
}

class _RequestMedicineScreenState extends State<RequestMedicineScreen> {
  final _formKey = GlobalKey<FormState>();
  final _genericNameController = TextEditingController();
  final _strengthController = TextEditingController();
  final _quantityController = TextEditingController();
  final _notesController = TextEditingController();

  String _dosageForm = 'Tablet';
  UrgencyLevel _urgency = UrgencyLevel.normal;
  CatalogMedicineModel? _selectedCatalog;

  final List<String> _imagePaths = [];
  final List<String> _imageNames = [];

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
    final selected = await showCatalogMedicinePicker(context);
    if (selected != null && mounted) {
      final allowed = selected.allowedDosageForms
          .map(DioClient.formatDosageForm)
          .toList();
      setState(() {
        _selectedCatalog = selected;
        _genericNameController.text = selected.displayName;
        if (allowed.isNotEmpty) {
          _dosageForms = allowed;
          _dosageForm = allowed.first;
        }
      });
    }
  }

  @override
  void dispose() {
    _genericNameController.dispose();
    _strengthController.dispose();
    _quantityController.dispose();
    _notesController.dispose();
    super.dispose();
  }

  Future<void> _pickPrescriptionPhoto() async {
    if (_imagePaths.length >= 5) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Maximum 5 prescription photos allowed.'),
          backgroundColor: AppColors.capsuleRed,
        ),
      );
      return;
    }
    final picked = await pickValidatedImage(context);
    if (picked != null && mounted) {
      setState(() {
        _imagePaths.add(picked.path);
        _imageNames.add(picked.displayLabel);
      });
    }
  }

  Future<void> _handleSubmit() async {
    if (!(_formKey.currentState?.validate() ?? false)) return;

    if (_imagePaths.isEmpty) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Please upload at least 1 prescription photo (1-5 photos required).'),
          backgroundColor: AppColors.capsuleRed,
        ),
      );
      return;
    }

    final auth = context.read<AuthController>();
    final user = auth.currentUser;
    final patientCtrl = context.read<PatientController>();

    if (user == null) return;

    final success = await patientCtrl.submitPrescription(
      patientId: user.id,
      patientName: user.name,
      imageUrls: _imagePaths,
      items: [
        PrescriptionItem(
          catalogId: _selectedCatalog?.id,
          isCombination: _selectedCatalog?.isCombination ?? false,
          genericName: _genericNameController.text.trim(),
          strength: _strengthController.text.trim(),
          dosageForm: _dosageForm,
          quantityNeeded: int.parse(_quantityController.text.trim()),
        ),
      ],
      diagnosis: _notesController.text.trim(),
      urgency: _urgency,
    );

    if (!mounted) return;

    if (success) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Prescription submitted successfully for admin review!'),
          backgroundColor: AppColors.success,
        ),
      );
      context.pop();
    } else {
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(patientCtrl.errorMessage ?? 'Submission failed.'),
          backgroundColor: AppColors.capsuleRed,
        ),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final patientCtrl = context.watch<PatientController>();

    return Scaffold(
      backgroundColor: Colors.white,
      appBar: AppBar(
        leading: IconButton(
          icon: const Icon(Icons.arrow_back),
          onPressed: () => context.pop(),
        ),
        title: const Text(
          'Request Medicine',
          style: TextStyle(
            fontFamily: 'PlusJakartaSans',
            fontSize: 18,
            fontWeight: FontWeight.w700,
          ),
        ),
        backgroundColor: Colors.white,
      ),
      body: SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.symmetric(horizontal: 24.0, vertical: 12.0),
          child: Form(
            key: _formKey,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                // Stepper progress
                Container(
                  padding: const EdgeInsets.all(16),
                  decoration: BoxDecoration(
                    color: AppColors.backgroundLight,
                    borderRadius: BorderRadius.circular(16),
                    border: Border.all(color: AppColors.borderLight),
                  ),
                  child: const StepRow(
                    steps: [
                      StepItem(
                        title: 'Request Details',
                        subtitle: 'Specify medicine and quantity',
                        state: CapsuleStepState.active,
                      ),
                      StepItem(
                        title: 'Admin Verification',
                        subtitle: 'Review prescription & doctor check',
                        state: CapsuleStepState.pending,
                      ),
                      StepItem(
                        title: 'Smart Matches & Claim',
                        subtitle: 'Matched with verified donors',
                        state: CapsuleStepState.pending,
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 24),

                // Generic Name
                const Text(
                  'Generic Medicine Name',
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
                    prefixIcon: const Icon(Icons.medication_outlined),
                    suffixIcon: IconButton(
                      icon: const Icon(Icons.search, color: AppColors.primary),
                      tooltip: 'Browse approved catalog',
                      onPressed: _pickFromCatalog,
                    ),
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
                const SizedBox(height: 16),

                // Strength & Dosage Form in a Row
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
                    const SizedBox(width: 14),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Text(
                            'Dosage Form',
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
                              border: OutlineInputBorder(
                                borderRadius: BorderRadius.circular(12),
                                borderSide: const BorderSide(color: AppColors.borderLight),
                              ),
                            ),
                            items: _dosageForms
                                .map((f) => DropdownMenuItem(value: f, child: Text(f)))
                                .toList(),
                            onChanged: (val) {
                              if (val != null) setState(() => _dosageForm = val);
                            },
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 16),

                // Quantity & Urgency
                Row(
                  children: [
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Text(
                            'Quantity Needed',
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
                              prefixIcon: const Icon(Icons.format_list_numbered),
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
                    const SizedBox(width: 14),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const Text(
                            'Urgency',
                            style: TextStyle(
                              fontFamily: 'PlusJakartaSans',
                              fontSize: 12,
                              fontWeight: FontWeight.w600,
                              color: AppColors.textSecondaryLight,
                            ),
                          ),
                          const SizedBox(height: 6),
                          DropdownButtonFormField<UrgencyLevel>(
                            initialValue: _urgency,
                            decoration: InputDecoration(
                              border: OutlineInputBorder(
                                borderRadius: BorderRadius.circular(12),
                                borderSide: const BorderSide(color: AppColors.borderLight),
                              ),
                            ),
                            items: const [
                              DropdownMenuItem(value: UrgencyLevel.normal, child: Text('Normal')),
                              DropdownMenuItem(value: UrgencyLevel.urgent, child: Text('Urgent')),
                            ],
                            onChanged: (val) {
                              if (val != null) setState(() => _urgency = val);
                            },
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
                const SizedBox(height: 18),

                // Upload Tile: Prescription photos (1-5)
                UploadTile(
                  title: _imagePaths.isEmpty
                      ? 'Prescription Photo(s) (1-5)'
                      : 'Add another photo (${_imagePaths.length}/5)',
                  subtitle: _imageNames.isEmpty
                      ? 'Tap to take or upload doctor prescription (JPEG/PNG, max 5 MB)'
                      : '${_imageNames.length} photo(s) attached · tap to add more',
                  fileName: _imagePaths.length >= 5 ? _imageNames.join(', ') : null,
                  filePath: _imagePaths.isNotEmpty ? _imagePaths.last : null,
                  allowTapWhenUploaded: _imagePaths.length < 5,
                  onTap: _pickPrescriptionPhoto,
                  onRemove: _imageNames.isNotEmpty
                      ? () {
                          setState(() {
                            _imagePaths.clear();
                            _imageNames.clear();
                          });
                        }
                      : null,
                ),
                if (_imageNames.isNotEmpty) ...[
                  const SizedBox(height: 10),
                  Wrap(
                    spacing: 8,
                    runSpacing: 8,
                    children: List.generate(_imageNames.length, (i) {
                      return Chip(
                        label: Text(
                          _imageNames[i],
                          overflow: TextOverflow.ellipsis,
                          style: const TextStyle(fontSize: 12),
                        ),
                        onDeleted: () {
                          setState(() {
                            _imagePaths.removeAt(i);
                            _imageNames.removeAt(i);
                          });
                        },
                      );
                    }),
                  ),
                ],
                const SizedBox(height: 18),

                const Text(
                  'Additional Notes / Diagnosis (Optional)',
                  style: TextStyle(
                    fontFamily: 'PlusJakartaSans',
                    fontSize: 12,
                    fontWeight: FontWeight.w600,
                    color: AppColors.textSecondaryLight,
                  ),
                ),
                const SizedBox(height: 6),
                TextFormField(
                  controller: _notesController,
                  maxLines: 2,
                  decoration: InputDecoration(
                    hintText: 'Any special instructions or doctor diagnosis notes...',
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(12),
                      borderSide: const BorderSide(color: AppColors.borderLight),
                    ),
                  ),
                ),
                const SizedBox(height: 28),

                AppButton(
                  text: 'Submit Request',
                  isLoading: patientCtrl.isLoading,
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
