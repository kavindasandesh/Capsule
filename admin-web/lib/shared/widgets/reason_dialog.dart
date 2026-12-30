import 'package:flutter/material.dart';
import '../../core/theme/app_colors.dart';
import '../../data/models/admin_user_model.dart';

/// Prompts the admin for a mandatory reason (minimum [minChars] characters)
/// before rejecting, blocking, arranging handover, or resolving an issue.
Future<String?> showReasonDialog(
  BuildContext context, {
  required String title,
  required String hint,
  String confirmLabel = 'Submit',
  bool isDestructive = true,
  int minChars = 5,
}) async {
  final controller = TextEditingController();
  final formKey = GlobalKey<FormState>();

  try {
    return await showDialog<String>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(title, style: const TextStyle(fontWeight: FontWeight.w700)),
        content: SizedBox(
          width: 460,
          child: Form(
            key: formKey,
            child: TextFormField(
              controller: controller,
              maxLines: 4,
              autofocus: true,
              decoration: InputDecoration(hintText: hint),
              validator: (val) {
                final trimmed = val?.trim() ?? '';
                if (trimmed.length < minChars) {
                  return 'Please enter at least $minChars characters.';
                }
                return null;
              },
            ),
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.of(ctx).pop(),
            child: const Text('Cancel'),
          ),
          ElevatedButton(
            style: isDestructive
                ? ElevatedButton.styleFrom(backgroundColor: AppColors.error)
                : null,
            onPressed: () {
              if (formKey.currentState?.validate() ?? false) {
                Navigator.of(ctx).pop(controller.text.trim());
              }
            },
            child: Text(confirmLabel),
          ),
        ],
      ),
    );
  } finally {
    controller.dispose();
  }
}

class DoctorSelectionResult {
  final String doctorId;
  final String? note;

  const DoctorSelectionResult({required this.doctorId, this.note});
}

/// Dialog allowing the admin to pick an approved doctor and attach a clinical review note.
Future<DoctorSelectionResult?> showDoctorSelectionDialog(
  BuildContext context, {
  required List<AdminUserModel> doctors,
  required String title,
}) async {
  if (doctors.isEmpty) {
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(
        content: Text('No approved doctors are registered in the system.'),
        backgroundColor: AppColors.error,
      ),
    );
    return null;
  }

  String selectedDoctorId = doctors.first.id;
  final noteController = TextEditingController();

  try {
    return await showDialog<DoctorSelectionResult>(
      context: context,
      builder: (ctx) => StatefulBuilder(
        builder: (ctx, setState) => AlertDialog(
          title: Text(title, style: const TextStyle(fontWeight: FontWeight.w700)),
          content: SizedBox(
            width: 460,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                DropdownButtonFormField<String>(
                  initialValue: selectedDoctorId,
                  decoration: const InputDecoration(labelText: 'Select Approved Doctor'),
                  items: doctors
                      .map(
                        (d) => DropdownMenuItem(
                          value: d.id,
                          child: Text(
                            '${d.fullName}${d.doctorCouncilRegNo != null ? ' (${d.doctorCouncilRegNo})' : ''}',
                          ),
                        ),
                      )
                      .toList(),
                  onChanged: (v) {
                    if (v != null) setState(() => selectedDoctorId = v);
                  },
                ),
                const SizedBox(height: 14),
                TextField(
                  controller: noteController,
                  maxLines: 3,
                  decoration: const InputDecoration(
                    labelText: 'Note for Doctor (optional)',
                    hintText: 'Specify what needs clinical confirmation...',
                  ),
                ),
              ],
            ),
          ),
          actions: [
            TextButton(
              onPressed: () => Navigator.of(ctx).pop(),
              child: const Text('Cancel'),
            ),
            ElevatedButton(
              onPressed: () => Navigator.of(ctx).pop(
                DoctorSelectionResult(
                  doctorId: selectedDoctorId,
                  note: noteController.text.trim().isEmpty
                      ? null
                      : noteController.text.trim(),
                ),
              ),
              child: const Text('Send Request'),
            ),
          ],
        ),
      ),
    );
  } finally {
    noteController.dispose();
  }
}
