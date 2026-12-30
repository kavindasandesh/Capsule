class DailyCount {
  final String date;
  final int count;

  const DailyCount({required this.date, required this.count});

  factory DailyCount.fromJson(Map<String, dynamic> json) => DailyCount(
        date: json['date']?.toString() ?? '',
        count: int.tryParse(json['count']?.toString() ?? '') ?? 0,
      );
}

class StuckClaimItem {
  final String claimId;
  final double ageHours;

  const StuckClaimItem({required this.claimId, required this.ageHours});

  factory StuckClaimItem.fromJson(Map<String, dynamic> json) => StuckClaimItem(
        claimId: json['claimId']?.toString() ?? '',
        ageHours: double.tryParse(json['ageHours']?.toString() ?? '') ?? 0,
      );
}

Map<String, int> _parseIntMap(dynamic raw) {
  if (raw is! Map) return const {};
  return raw.map(
    (k, v) => MapEntry(k.toString(), int.tryParse(v.toString()) ?? 0),
  );
}

/// Aggregated dashboard snapshot combining the 4 `/api/v1/admin/reports/*-summary` endpoints.
class DashboardSummaryModel {
  final int pendingUsers;
  final int pendingPrescriptions;
  final int pendingListings;
  final int pendingClaims;
  final int openUserReports;
  final int expiringWithin30Days;
  final int expiringWithin60Days;
  final double? avgVerifyUsersHours;
  final double? avgVerifyPrescriptionsHours;
  final double? avgVerifyListingsHours;
  final Map<String, int> listingsByHandlingClass;
  final Map<String, int> claimsByStatus;
  final List<DailyCount> approvedPerDay;
  final List<StuckClaimItem> stuckClaims;

  const DashboardSummaryModel({
    this.pendingUsers = 0,
    this.pendingPrescriptions = 0,
    this.pendingListings = 0,
    this.pendingClaims = 0,
    this.openUserReports = 0,
    this.expiringWithin30Days = 0,
    this.expiringWithin60Days = 0,
    this.avgVerifyUsersHours,
    this.avgVerifyPrescriptionsHours,
    this.avgVerifyListingsHours,
    this.listingsByHandlingClass = const {},
    this.claimsByStatus = const {},
    this.approvedPerDay = const [],
    this.stuckClaims = const [],
  });

  factory DashboardSummaryModel.fromReports({
    required Map<String, dynamic> verifications,
    required Map<String, dynamic> listings,
    required Map<String, dynamic> handovers,
    required Map<String, dynamic> userReports,
  }) {
    final pendingMap = _parseIntMap(verifications['currentPendingCounts']);
    final claimsMap = _parseIntMap(handovers['claimsByStatus']);

    return DashboardSummaryModel(
      pendingUsers: pendingMap['users'] ?? 0,
      pendingPrescriptions: pendingMap['prescriptions'] ?? 0,
      pendingListings: pendingMap['listings'] ?? 0,
      pendingClaims: claimsMap['REQUESTED'] ?? 0,
      openUserReports:
          int.tryParse(userReports['openCount']?.toString() ?? '') ?? 0,
      expiringWithin30Days: int.tryParse(
            listings['approvedExpiringWithin30Days']?.toString() ?? '',
          ) ??
          0,
      expiringWithin60Days: int.tryParse(
            listings['approvedExpiringWithin60Days']?.toString() ?? '',
          ) ??
          0,
      avgVerifyUsersHours: double.tryParse(
        verifications['averageHoursToVerifyUsers']?.toString() ?? '',
      ),
      avgVerifyPrescriptionsHours: double.tryParse(
        verifications['averageHoursToVerifyPrescriptions']?.toString() ?? '',
      ),
      avgVerifyListingsHours: double.tryParse(
        verifications['averageHoursToVerifyListings']?.toString() ?? '',
      ),
      listingsByHandlingClass: _parseIntMap(listings['countsByHandlingClass']),
      claimsByStatus: claimsMap,
      approvedPerDay: (verifications['approvedPerDay'] as List<dynamic>? ?? const [])
          .whereType<Map<String, dynamic>>()
          .map(DailyCount.fromJson)
          .toList(),
      stuckClaims: (handovers['stuckClaims'] as List<dynamic>? ?? const [])
          .whereType<Map<String, dynamic>>()
          .map(StuckClaimItem.fromJson)
          .toList(),
    );
  }
}
