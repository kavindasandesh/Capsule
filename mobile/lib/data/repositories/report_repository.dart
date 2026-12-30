/// Contract for submitting misuse/safety reports (`POST /api/v1/reports`).
abstract class ReportRepository {
  Future<void> submitListingReport({
    required String listingId,
    required String description,
  });

  Future<void> submitUserReport({
    required String claimId,
    required String description,
  });
}
