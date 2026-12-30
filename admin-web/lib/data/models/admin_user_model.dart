/// Maps Spring Boot `FileUploadResponse` (`GET /api/v1/admin/users/{id}/files`).
class StoredFileModel {
  final String id;
  final String purpose;
  final String originalName;
  final String contentType;
  final int sizeBytes;
  final DateTime? createdAt;

  const StoredFileModel({
    required this.id,
    required this.purpose,
    required this.originalName,
    required this.contentType,
    required this.sizeBytes,
    this.createdAt,
  });

  factory StoredFileModel.fromJson(Map<String, dynamic> json) {
    return StoredFileModel(
      id: json['id']?.toString() ?? '',
      purpose: json['purpose']?.toString() ?? '',
      originalName: json['originalName']?.toString() ?? 'file',
      contentType: json['contentType']?.toString() ?? 'application/octet-stream',
      sizeBytes: int.tryParse(json['sizeBytes']?.toString() ?? '') ?? 0,
      createdAt: json['createdAt'] != null
          ? DateTime.tryParse(json['createdAt'].toString())
          : null,
    );
  }
}

/// Maps Spring Boot `UserAdminResponse` and `UserResponse`.
/// Note: Lombok serializes `boolean isBlocked` as `"blocked"`.
class AdminUserModel {
  final String id;
  final String email;
  final String fullName;
  final String? phone;
  final String role; // PATIENT, DONOR, DOCTOR, ADMIN
  final String? donorType; // INDIVIDUAL, PHARMACY
  final String? nicNumber;
  final String? district;
  final String verificationStatus; // PENDING, APPROVED, REJECTED
  final String? rejectionReason;
  final String? verifiedBy;
  final DateTime? verifiedAt;
  final bool blocked;
  final String? pharmacyName;
  final String? pharmacyRegistrationNo;
  final String? pharmacyLicenseNo;
  final String? doctorCouncilRegNo;
  final String? publicAlias;
  final DateTime? createdAt;
  final DateTime? updatedAt;

  const AdminUserModel({
    required this.id,
    required this.email,
    required this.fullName,
    this.phone,
    required this.role,
    this.donorType,
    this.nicNumber,
    this.district,
    required this.verificationStatus,
    this.rejectionReason,
    this.verifiedBy,
    this.verifiedAt,
    this.blocked = false,
    this.pharmacyName,
    this.pharmacyRegistrationNo,
    this.pharmacyLicenseNo,
    this.doctorCouncilRegNo,
    this.publicAlias,
    this.createdAt,
    this.updatedAt,
  });

  bool get isAdmin => role.toUpperCase() == 'ADMIN';
  String get roleDisplay =>
      donorType != null && donorType!.isNotEmpty ? '$role ($donorType)' : role;

  factory AdminUserModel.fromJson(Map<String, dynamic> json) {
    return AdminUserModel(
      id: json['id']?.toString() ?? '',
      email: json['email']?.toString() ?? '',
      fullName: json['fullName']?.toString() ?? json['name']?.toString() ?? '',
      phone: json['phone']?.toString(),
      role: json['role']?.toString() ?? 'PATIENT',
      donorType: json['donorType']?.toString(),
      nicNumber: json['nicNumber']?.toString(),
      district: json['district']?.toString(),
      verificationStatus: json['verificationStatus']?.toString() ?? 'PENDING',
      rejectionReason: json['rejectionReason']?.toString(),
      verifiedBy: json['verifiedBy']?.toString(),
      verifiedAt: json['verifiedAt'] != null
          ? DateTime.tryParse(json['verifiedAt'].toString())
          : null,
      blocked: (json['blocked'] as bool?) ?? (json['isBlocked'] as bool?) ?? false,
      pharmacyName: json['pharmacyName']?.toString(),
      pharmacyRegistrationNo: json['pharmacyRegistrationNo']?.toString(),
      pharmacyLicenseNo: json['pharmacyLicenseNo']?.toString(),
      doctorCouncilRegNo: json['doctorCouncilRegNo']?.toString(),
      publicAlias: json['publicAlias']?.toString(),
      createdAt: json['createdAt'] != null
          ? DateTime.tryParse(json['createdAt'].toString())
          : null,
      updatedAt: json['updatedAt'] != null
          ? DateTime.tryParse(json['updatedAt'].toString())
          : null,
    );
  }
}
