import '../models/claim_request_model.dart';
import 'claim_repository.dart';

/// Mock implementation of [ClaimRepository] with in-memory sample records
/// strictly preserving patient privacy for donors and enforcing pickup handover rules.
class MockClaimRepository implements ClaimRepository {
  static final List<ClaimRequestModel> _seedClaims = [
    // 1. Patient Nimal Perera's claim on Lanka Care Pharmacy (Request #CP-1042 in Figma)
    ClaimRequestModel(
      id: 'CP-1042',
      patientId: 'user-001',
      patientLabel: 'Patient #P-7731',
      listingId: 'med-101',
      prescriptionId: 'rx-101',
      donorId: 'user-003',
      donorLabel: 'Lanka Care Pharmacy',
      medicineLabel: 'Imatinib 400 mg · 30 tablets',
      quantity: 30,
      status: ClaimStatus.adminReview,
      isUrgent: true,
      notes: 'Monthly maintenance medication.',
      requestDate: DateTime.now().subtract(const Duration(hours: 5)),
    ),
    // 2. Request for Nevini Fernando's medicine (seen on Donor Home in Figma)
    ClaimRequestModel(
      id: 'CP-1043',
      patientId: 'user-001',
      patientLabel: 'Patient #P-7731',
      listingId: 'med-102',
      prescriptionId: 'rx-101',
      donorId: 'user-002',
      donorLabel: 'Nevini Fernando',
      medicineLabel: 'Imatinib 400 mg',
      quantity: 30,
      status: ClaimStatus.requested,
      isUrgent: true,
      notes: 'identity masked',
      requestDate: DateTime.now().subtract(const Duration(hours: 1)),
    ),
  ];

  late final List<ClaimRequestModel> _claims = List.of(_seedClaims);

  @override
  Future<List<ClaimRequestModel>> getPatientClaims(String patientId) async {
    await Future.delayed(const Duration(milliseconds: 250));
    return _claims.where((c) => c.patientId == patientId).toList();
  }

  @override
  Future<List<ClaimRequestModel>> getDonorClaims(String donorId) async {
    await Future.delayed(const Duration(milliseconds: 250));
    return _claims.where((c) => c.donorId == donorId).toList();
  }

  @override
  Future<List<ClaimRequestModel>> getListingClaims(String listingId) async {
    await Future.delayed(const Duration(milliseconds: 250));
    return _claims.where((c) => c.listingId == listingId).toList();
  }

  @override
  Future<ClaimRequestModel> getClaimById(String id) async {
    await Future.delayed(const Duration(milliseconds: 150));
    return _claims.firstWhere(
      (c) => c.id == id,
      orElse: () => throw Exception('Claim not found: $id'),
    );
  }

  @override
  Future<ClaimRequestModel> submitClaim({
    required String patientId,
    required String listingId,
    String? medicineLabel,
    String? medicineName,
    int quantity = 1,
    String? prescriptionId,
    String? prescriptionItemId,
    String? donorId,
    String? donorLabel,
    bool isUrgent = false,
    String? notes,
  }) async {
    await Future.delayed(const Duration(milliseconds: 400));
    // Generate masked label for donor privacy
    final maskedCode = (patientId.hashCode.abs() % 9000 + 1000).toString();
    final effectiveLabel = medicineLabel ?? medicineName ?? 'Medicine';
    final newClaim = ClaimRequestModel(
      id: 'CP-${DateTime.now().millisecondsSinceEpoch % 10000}',
      patientId: patientId,
      patientLabel: 'Patient #P-$maskedCode',
      listingId: listingId,
      prescriptionId: prescriptionId,
      donorId: donorId,
      donorLabel: donorLabel,
      medicineLabel: effectiveLabel,
      quantity: quantity,
      isUrgent: isUrgent,
      notes: notes,
      status: ClaimStatus.requested,
      requestDate: DateTime.now(),
    );
    _claims.add(newClaim);
    return newClaim;
  }

  @override
  Future<ClaimRequestModel> updateClaimStatus({
    required String claimId,
    required ClaimStatus status,
    String? notes,
  }) async {
    await Future.delayed(const Duration(milliseconds: 300));
    final index = _claims.indexWhere((c) => c.id == claimId);
    if (index != -1) {
      final current = _claims[index];
      // Validate transition
      if (!current.status.canTransitionTo(status)) {
        throw StateError(
          'Cannot transition claim from ${current.status.name} to ${status.name}',
        );
      }
      final updated = current.copyWith(
        status: status,
        notes: notes ?? current.notes,
        resolvedDate: (status == ClaimStatus.completed ||
                status == ClaimStatus.rejected ||
                status == ClaimStatus.cancelled)
            ? DateTime.now()
            : current.resolvedDate,
      );
      _claims[index] = updated;
      return updated;
    }
    throw Exception('Claim not found: $claimId');
  }
}
