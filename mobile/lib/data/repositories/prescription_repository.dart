import '../models/prescription_model.dart';

/// Contract for patient prescription management, upload, and doctor confirmation.
abstract class PrescriptionRepository {
  Future<List<PrescriptionModel>> getPatientPrescriptions(String patientId);

  /// Prescriptions assigned to a specific doctor for clinical confirmation.
  Future<List<PrescriptionModel>> getDoctorConfirmationRequests(String doctorId);

  /// Backward compatibility for existing controllers
  Future<List<PrescriptionModel>> getPendingVerifications();

  Future<PrescriptionModel> getPrescriptionById(String id);

  Future<PrescriptionModel> uploadPrescription({
    required String patientId,
    required String patientName,
    required List<String> imageUrls,
    required List<PrescriptionItem> items,
    String? diagnosis,
    UrgencyLevel urgency = UrgencyLevel.normal,
  });

  Future<PrescriptionModel> respondToConfirmation({
    required String prescriptionId,
    required String doctorId,
    required String doctorName,
    required bool isApproved,
    String? notes,
  });

  /// Backward compatibility for existing controllers
  Future<PrescriptionModel> verifyPrescription({
    required String prescriptionId,
    required String doctorId,
    required String doctorName,
    required bool isVerified,
    String? notes,
  });
}
