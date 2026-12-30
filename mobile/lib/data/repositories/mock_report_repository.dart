import 'report_repository.dart';

/// Offline mock implementation of [ReportRepository].
class MockReportRepository implements ReportRepository {
  @override
  Future<void> submitListingReport({
    required String listingId,
    required String description,
  }) async {
    await Future.delayed(const Duration(milliseconds: 250));
  }

  @override
  Future<void> submitUserReport({
    required String claimId,
    required String description,
  }) async {
    await Future.delayed(const Duration(milliseconds: 250));
  }
}
