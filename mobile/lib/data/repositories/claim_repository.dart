import '../models/claim_request_model.dart';

/// Contract for patient medicine claim requests and handover lifecycle.
abstract class ClaimRepository {
  Future<List<ClaimRequestModel>> getPatientClaims(String patientId);

  Future<List<ClaimRequestModel>> getDonorClaims(String donorId);

  Future<List<ClaimRequestModel>> getListingClaims(String listingId);

  Future<ClaimRequestModel> getClaimById(String id);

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
  });

  Future<ClaimRequestModel> updateClaimStatus({
    required String claimId,
    required ClaimStatus status,
    String? notes,
  });
}
