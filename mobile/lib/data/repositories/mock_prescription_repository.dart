import '../../core/config/env.dart';
import '../models/prescription_model.dart';
import 'prescription_repository.dart';

/// Mock implementation of [PrescriptionRepository] with in-memory sample records.
class MockPrescriptionRepository implements PrescriptionRepository {
  static final List<PrescriptionModel> _seedPrescriptions = [
    // 1. Nimal Perera's active approved prescription for Imatinib 400 mg (Seen on Patient Home in Figma)
    PrescriptionModel(
      id: 'rx-101',
      patientId: 'user-001',
      patientName: 'Nimal Perera',
      doctorId: 'user-004',
      doctorName: 'Dr. Sarah Connor',
      diagnosis: 'Chronic Myeloid Leukemia refill',
      items: const [
        PrescriptionItem(
          genericName: 'Imatinib mesylate',
          strength: '400 mg',
          dosageForm: 'Tablet',
          quantityNeeded: 30,
          instructions: '1 tablet once daily after meals',
        ),
      ],
      imageUrls: const [
        'https://images.unsplash.com/photo-1584308666744-24d5c474f2ae?w=600',
      ],
      prescriptionDate: DateTime.now().subtract(const Duration(days: 2)),
      expiresAt: DateTime.now().add(Duration(days: Env.prescriptionValidityDays - 2)),
      status: PrescriptionStatus.approved,
      doctorConfirmation: DoctorConfirmation.confirmed,
      urgency: UrgencyLevel.urgent,
      notes: 'Prescription verified by admin and confirmed by Dr. Sarah Connor.',
      verifiedAt: DateTime.now().subtract(const Duration(days: 2)),
      createdAt: DateTime.now().subtract(const Duration(days: 2)),
    ),
    // 2. Pending doctor confirmation request assigned to Dr. Sarah Connor
    PrescriptionModel(
      id: 'rx-102',
      patientId: 'user-005',
      patientName: 'Kavindu Silva',
      doctorId: 'user-004',
      doctorName: 'Dr. Sarah Connor',
      diagnosis: 'Type 2 Diabetes Routine Refill',
      items: const [
        PrescriptionItem(
          genericName: 'Metformin hydrochloride',
          strength: '500 mg',
          dosageForm: 'Tablet',
          quantityNeeded: 60,
          instructions: '1 tablet twice daily with food',
        ),
      ],
      imageUrls: const [
        'https://images.unsplash.com/photo-1584308666744-24d5c474f2ae?w=600',
      ],
      prescriptionDate: DateTime.now().subtract(const Duration(hours: 4)),
      expiresAt: DateTime.now().add(Duration(days: Env.prescriptionValidityDays)),
      status: PrescriptionStatus.doctorReview,
      doctorConfirmation: DoctorConfirmation.requested,
      urgency: UrgencyLevel.normal,
      notes: 'Admin requested confirmation of dosage adjustment.',
      createdAt: DateTime.now().subtract(const Duration(hours: 4)),
    ),
  ];

  late final List<PrescriptionModel> _prescriptions = List.of(_seedPrescriptions);

  @override
  Future<List<PrescriptionModel>> getPatientPrescriptions(String patientId) async {
    await Future.delayed(const Duration(milliseconds: 300));
    return _prescriptions.where((p) => p.patientId == patientId).toList();
  }

  @override
  Future<List<PrescriptionModel>> getDoctorConfirmationRequests(String doctorId) async {
    await Future.delayed(const Duration(milliseconds: 300));
    return _prescriptions.where((p) {
      final matchesDoc = p.doctorId == null || p.doctorId == doctorId;
      final isPending = p.doctorConfirmation == DoctorConfirmation.requested ||
          p.status == PrescriptionStatus.doctorReview;
      return matchesDoc && isPending;
    }).toList();
  }

  @override
  Future<PrescriptionModel> getPrescriptionById(String id) async {
    await Future.delayed(const Duration(milliseconds: 150));
    return _prescriptions.firstWhere(
      (p) => p.id == id,
      orElse: () => throw Exception('Prescription not found: $id'),
    );
  }

  @override
  Future<PrescriptionModel> uploadPrescription({
    required String patientId,
    required String patientName,
    required List<String> imageUrls,
    required List<PrescriptionItem> items,
    String? diagnosis,
    UrgencyLevel urgency = UrgencyLevel.normal,
  }) async {
    await Future.delayed(const Duration(milliseconds: 500));
    final newPrescription = PrescriptionModel(
      id: 'rx-${DateTime.now().millisecondsSinceEpoch}',
      patientId: patientId,
      patientName: patientName,
      imageUrls: imageUrls,
      items: items,
      diagnosis: diagnosis,
      urgency: urgency,
      status: PrescriptionStatus.submitted,
      doctorConfirmation: DoctorConfirmation.none,
      prescriptionDate: DateTime.now(),
      expiresAt: DateTime.now().add(Duration(days: Env.prescriptionValidityDays)),
      createdAt: DateTime.now(),
    );
    _prescriptions.add(newPrescription);
    return newPrescription;
  }

  @override
  Future<PrescriptionModel> respondToConfirmation({
    required String prescriptionId,
    required String doctorId,
    required String doctorName,
    required bool isApproved,
    String? notes,
  }) async {
    await Future.delayed(const Duration(milliseconds: 400));
    final index = _prescriptions.indexWhere((p) => p.id == prescriptionId);
    if (index != -1) {
      final updated = _prescriptions[index].copyWith(
        doctorId: doctorId,
        doctorName: doctorName,
        doctorConfirmation: isApproved
            ? DoctorConfirmation.confirmed
            : DoctorConfirmation.rejected,
        status: isApproved
            ? PrescriptionStatus.approved
            : PrescriptionStatus.rejected,
        notes: notes ?? (isApproved ? 'Confirmed by doctor.' : 'Rejected by doctor.'),
        verifiedAt: DateTime.now(),
      );
      _prescriptions[index] = updated;
      return updated;
    }
    throw Exception('Prescription not found: $prescriptionId');
  }

  @override
  Future<List<PrescriptionModel>> getPendingVerifications() async {
    return _prescriptions.where((p) => !p.isVerified).toList();
  }

  @override
  Future<PrescriptionModel> verifyPrescription({
    required String prescriptionId,
    required String doctorId,
    required String doctorName,
    required bool isVerified,
    String? notes,
  }) async {
    return respondToConfirmation(
      prescriptionId: prescriptionId,
      doctorId: doctorId,
      doctorName: doctorName,
      isApproved: isVerified,
      notes: notes,
    );
  }
}
