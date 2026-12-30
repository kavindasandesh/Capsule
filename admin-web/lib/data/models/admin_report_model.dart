/// Maps Spring Boot `AdminReportResponse` (`GET /api/v1/admin/user-reports`).
class AdminReportModel {
  final String id;
  final String reportType; // SUSPICIOUS_LISTING, SUSPICIOUS_USER
  final String reporterId;
  final String? reporterEmail;
  final String? reporterFullName;
  final String? reportedUserId;
  final String? reportedUserEmail;
  final String? reportedUserFullName;
  final String? reportedListingId;
  final String? claimId;
  final String description;
  final String status; // OPEN, REVIEWED, RESOLVED, DISMISSED
  final String? reviewedBy;
  final String? resolutionNote;
  final DateTime? createdAt;
  final DateTime? updatedAt;

  const AdminReportModel({
    required this.id,
    required this.reportType,
    required this.reporterId,
    this.reporterEmail,
    this.reporterFullName,
    this.reportedUserId,
    this.reportedUserEmail,
    this.reportedUserFullName,
    this.reportedListingId,
    this.claimId,
    required this.description,
    required this.status,
    this.reviewedBy,
    this.resolutionNote,
    this.createdAt,
    this.updatedAt,
  });

  factory AdminReportModel.fromJson(Map<String, dynamic> json) {
    return AdminReportModel(
      id: json['id']?.toString() ?? '',
      reportType: json['reportType']?.toString() ?? '',
      reporterId: json['reporterId']?.toString() ?? '',
      reporterEmail: json['reporterEmail']?.toString(),
      reporterFullName: json['reporterFullName']?.toString(),
      reportedUserId: json['reportedUserId']?.toString(),
      reportedUserEmail: json['reportedUserEmail']?.toString(),
      reportedUserFullName: json['reportedUserFullName']?.toString(),
      reportedListingId: json['reportedListingId']?.toString(),
      claimId: json['claimId']?.toString(),
      description: json['description']?.toString() ?? '',
      status: json['status']?.toString() ?? 'OPEN',
      reviewedBy: json['reviewedBy']?.toString(),
      resolutionNote: json['resolutionNote']?.toString(),
      createdAt: json['createdAt'] != null
          ? DateTime.tryParse(json['createdAt'].toString())
          : null,
      updatedAt: json['updatedAt'] != null
          ? DateTime.tryParse(json['updatedAt'].toString())
          : null,
    );
  }
}
