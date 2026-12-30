/// User roles in CAPSULE.
enum UserRole {
  patient,
  donor,
  pharmacy,
  doctor,
  admin;

  static UserRole fromString(String? role) {
    if (role == null) return UserRole.patient;
    final normalized = role.replaceAll('-', '_').toUpperCase().trim();
    switch (normalized) {
      case 'PATIENT':
        return UserRole.patient;
      case 'DONOR':
      case 'INDIVIDUAL_DONOR':
        return UserRole.donor;
      case 'PHARMACY':
      case 'PHARMACY_DONOR':
        return UserRole.pharmacy;
      case 'DOCTOR':
        return UserRole.doctor;
      case 'ADMIN':
        return UserRole.admin;
      default:
        return UserRole.patient;
    }
  }

  String toApi() {
    switch (this) {
      case UserRole.patient:
        return 'PATIENT';
      case UserRole.donor:
        return 'DONOR';
      case UserRole.pharmacy:
        return 'PHARMACY';
      case UserRole.doctor:
        return 'DOCTOR';
      case UserRole.admin:
        return 'ADMIN';
    }
  }

  String toShortString() => name;

  String get label {
    switch (this) {
      case UserRole.patient:
        return 'Patient';
      case UserRole.donor:
        return 'Individual Donor';
      case UserRole.pharmacy:
        return 'Pharmacy Donor';
      case UserRole.doctor:
        return 'Doctor';
      case UserRole.admin:
        return 'Admin';
    }
  }
}

/// Verification status of a user in CAPSULE.
enum UserStatus {
  pending,
  pendingReview,
  approved,
  rejected,
  blocked;

  static UserStatus fromString(String? status) {
    if (status == null) return UserStatus.pending;
    final normalized = status.replaceAll('-', '_').toUpperCase().trim();
    switch (normalized) {
      case 'PENDING':
        return UserStatus.pending;
      case 'PENDING_REVIEW':
      case 'IN_REVIEW':
        return UserStatus.pendingReview;
      case 'APPROVED':
      case 'VERIFIED':
        return UserStatus.approved;
      case 'REJECTED':
        return UserStatus.rejected;
      case 'BLOCKED':
        return UserStatus.blocked;
      default:
        return UserStatus.pending;
    }
  }

  String toApi() {
    switch (this) {
      case UserStatus.pending:
        return 'PENDING';
      case UserStatus.pendingReview:
        return 'PENDING_REVIEW';
      case UserStatus.approved:
        return 'APPROVED';
      case UserStatus.rejected:
        return 'REJECTED';
      case UserStatus.blocked:
        return 'BLOCKED';
    }
  }

  String get label {
    switch (this) {
      case UserStatus.pending:
      case UserStatus.pendingReview:
        return 'Pending Verification';
      case UserStatus.approved:
        return 'Verified';
      case UserStatus.rejected:
        return 'Rejected';
      case UserStatus.blocked:
        return 'Blocked';
    }
  }
}

/// User entity model.
class UserModel {
  // Key names in one place for backend contract alignment (camelCase Spring Boot default)
  static const String keyId = 'id';
  static const String keyName = 'name';
  static const String keyEmail = 'email';
  static const String keyPhone = 'phone';
  static const String keyNic = 'nic';
  static const String keyNicPhotoUrl = 'nicPhotoUrl';
  static const String keyNicBackPhotoUrl = 'nicBackPhotoUrl';
  static const String keySlmcNumber = 'slmcNumber';
  static const String keyPharmacyLicenseNumber = 'pharmacyLicenseNumber';
  static const String keyPharmacyLicensePhotoUrl = 'pharmacyLicensePhotoUrl';
  static const String keyRoles = 'roles';
  static const String keyActiveRole = 'activeRole';
  static const String keyStatus = 'status';
  static const String keyDistrict = 'district';
  static const String keyPharmacyName = 'pharmacyName';
  static const String keyRegistrationNumber = 'registrationNumber';
  static const String keyRejectionReason = 'rejectionReason';
  static const String keyMedicinesShared = 'medicinesShared';
  static const String keyPatientsHelped = 'patientsHelped';
  static const String keyHasUploadedPrescription = 'hasUploadedPrescription';
  static const String keyCreatedAt = 'createdAt';

  final String id;
  final String name;
  final String email;
  final String? phone;
  final String? nic;
  final String? nicPhotoUrl;
  final String? nicBackPhotoUrl;
  final String? slmcNumber;
  final String? pharmacyLicenseNumber;
  final String? pharmacyLicensePhotoUrl;
  final List<UserRole> roles;
  final UserRole activeRole;
  final UserStatus status;
  final String? district;
  final String? pharmacyName;
  final String? registrationNumber;
  final String? rejectionReason;
  final int medicinesShared;
  final int patientsHelped;
  final bool hasUploadedPrescription;
  final String? donorType;
  final String? publicAlias;
  final bool hasUploadedVerificationDocs;
  final DateTime? createdAt;

  const UserModel({
    required this.id,
    required this.name,
    required this.email,
    this.phone,
    this.nic,
    this.nicPhotoUrl,
    this.nicBackPhotoUrl,
    this.slmcNumber,
    this.pharmacyLicenseNumber,
    this.pharmacyLicensePhotoUrl,
    required this.roles,
    required this.activeRole,
    this.status = UserStatus.pending,
    this.district,
    this.pharmacyName,
    this.registrationNumber,
    this.rejectionReason,
    this.medicinesShared = 0,
    this.patientsHelped = 0,
    this.hasUploadedPrescription = false,
    this.donorType,
    this.publicAlias,
    this.hasUploadedVerificationDocs = false,
    this.createdAt,
  });

  bool hasRole(UserRole role) => roles.contains(role);
  bool get canDonate =>
      hasRole(UserRole.donor) ||
      hasRole(UserRole.pharmacy) ||
      (hasRole(UserRole.patient) && isApproved);
  bool get isApproved => status == UserStatus.approved;
  bool get isVerified => status == UserStatus.approved;
  UserRole get role => activeRole;

  factory UserModel.fromJson(Map<String, dynamic> json) {
    final rawDonorType = json['donorType']?.toString().toUpperCase();
    List<UserRole> parsedRoles = [];
    if (json[keyRoles] is List) {
      parsedRoles = (json[keyRoles] as List)
          .map((r) => UserRole.fromString(r?.toString()))
          .toList();
    } else if (json['role'] != null) {
      final rawRole = json['role'].toString().toUpperCase().trim();
      if (rawRole == 'DONOR' && rawDonorType == 'PHARMACY') {
        parsedRoles = [UserRole.pharmacy];
      } else {
        parsedRoles = [UserRole.fromString(rawRole)];
      }
    }
    if (parsedRoles.isEmpty) {
      parsedRoles = [UserRole.patient];
    }

    final active = json[keyActiveRole] != null
        ? UserRole.fromString(json[keyActiveRole].toString())
        : parsedRoles.first;

    final isBlocked = (json['blocked'] as bool?) ?? (json['isBlocked'] as bool?) ?? false;
    final isVer = json['is_verified'] as bool? ?? json['isVerified'] as bool?;
    final rawStatus = json[keyStatus] ?? json['verificationStatus'];
    final parsedStatus = isBlocked
        ? UserStatus.blocked
        : (rawStatus != null
            ? UserStatus.fromString(rawStatus.toString())
            : (isVer == true ? UserStatus.approved : UserStatus.pending));

    // Approved patients can also donate unused medicines on CAPSULE backend
    if (json[keyRoles] == null &&
        parsedRoles.length == 1 &&
        parsedRoles.first == UserRole.patient &&
        parsedStatus == UserStatus.approved) {
      parsedRoles = const [UserRole.patient, UserRole.donor];
    }

    final parsedSlmc =
        json[keySlmcNumber]?.toString() ?? json['doctorCouncilRegNo']?.toString();
    final parsedReg = json[keyRegistrationNumber]?.toString() ??
        json['doctorCouncilRegNo']?.toString() ??
        json['pharmacyRegistrationNo']?.toString();

    return UserModel(
      id: json[keyId]?.toString() ?? '',
      name: json[keyName]?.toString() ?? json['fullName']?.toString() ?? '',
      email: json[keyEmail]?.toString() ?? '',
      phone: json[keyPhone]?.toString(),
      nic: json[keyNic]?.toString() ?? json['nicNumber']?.toString(),
      nicPhotoUrl: json[keyNicPhotoUrl]?.toString(),
      nicBackPhotoUrl: json[keyNicBackPhotoUrl]?.toString(),
      slmcNumber: parsedSlmc,
      pharmacyLicenseNumber: json[keyPharmacyLicenseNumber]?.toString() ??
          json['pharmacyLicenseNo']?.toString(),
      pharmacyLicensePhotoUrl: json[keyPharmacyLicensePhotoUrl]?.toString(),
      roles: parsedRoles,
      activeRole: active,
      status: parsedStatus,
      district: json[keyDistrict]?.toString(),
      pharmacyName: json[keyPharmacyName]?.toString(),
      registrationNumber: parsedReg,
      rejectionReason: json[keyRejectionReason]?.toString(),
      medicinesShared: int.tryParse(json[keyMedicinesShared]?.toString() ?? '') ?? 0,
      patientsHelped: int.tryParse(json[keyPatientsHelped]?.toString() ?? '') ?? 0,
      hasUploadedPrescription: json[keyHasUploadedPrescription] as bool? ?? false,
      donorType: rawDonorType,
      publicAlias: json['publicAlias']?.toString(),
      hasUploadedVerificationDocs:
          json['hasUploadedVerificationDocs'] as bool? ?? false,
      createdAt: json[keyCreatedAt] != null
          ? DateTime.tryParse(json[keyCreatedAt].toString())
          : null,
    );
  }

  Map<String, dynamic> toJson() {
    return {
      keyId: id,
      keyName: name,
      keyEmail: email,
      if (phone != null) keyPhone: phone,
      if (nic != null) keyNic: nic,
      if (nicPhotoUrl != null) keyNicPhotoUrl: nicPhotoUrl,
      if (nicBackPhotoUrl != null) keyNicBackPhotoUrl: nicBackPhotoUrl,
      if (slmcNumber != null) keySlmcNumber: slmcNumber,
      if (pharmacyLicenseNumber != null)
        keyPharmacyLicenseNumber: pharmacyLicenseNumber,
      if (pharmacyLicensePhotoUrl != null)
        keyPharmacyLicensePhotoUrl: pharmacyLicensePhotoUrl,
      keyRoles: roles.map((r) => r.toApi()).toList(),
      keyActiveRole: activeRole.toApi(),
      keyStatus: status.toApi(),
      if (district != null) keyDistrict: district,
      if (pharmacyName != null) keyPharmacyName: pharmacyName,
      if (registrationNumber != null) keyRegistrationNumber: registrationNumber,
      if (rejectionReason != null) keyRejectionReason: rejectionReason,
      keyMedicinesShared: medicinesShared,
      keyPatientsHelped: patientsHelped,
      keyHasUploadedPrescription: hasUploadedPrescription,
      if (createdAt != null) keyCreatedAt: createdAt!.toIso8601String(),
    };
  }

  UserModel copyWith({
    String? id,
    String? name,
    String? email,
    String? phone,
    String? nic,
    String? nicPhotoUrl,
    String? nicBackPhotoUrl,
    String? slmcNumber,
    String? pharmacyLicenseNumber,
    String? pharmacyLicensePhotoUrl,
    List<UserRole>? roles,
    UserRole? activeRole,
    UserStatus? status,
    String? district,
    String? pharmacyName,
    String? registrationNumber,
    String? rejectionReason,
    int? medicinesShared,
    int? patientsHelped,
    bool? hasUploadedPrescription,
    String? donorType,
    String? publicAlias,
    bool? hasUploadedVerificationDocs,
    DateTime? createdAt,
  }) {
    return UserModel(
      id: id ?? this.id,
      name: name ?? this.name,
      email: email ?? this.email,
      phone: phone ?? this.phone,
      nic: nic ?? this.nic,
      nicPhotoUrl: nicPhotoUrl ?? this.nicPhotoUrl,
      nicBackPhotoUrl: nicBackPhotoUrl ?? this.nicBackPhotoUrl,
      slmcNumber: slmcNumber ?? this.slmcNumber,
      pharmacyLicenseNumber: pharmacyLicenseNumber ?? this.pharmacyLicenseNumber,
      pharmacyLicensePhotoUrl: pharmacyLicensePhotoUrl ?? this.pharmacyLicensePhotoUrl,
      roles: roles ?? this.roles,
      activeRole: activeRole ?? this.activeRole,
      status: status ?? this.status,
      district: district ?? this.district,
      pharmacyName: pharmacyName ?? this.pharmacyName,
      registrationNumber: registrationNumber ?? this.registrationNumber,
      rejectionReason: rejectionReason ?? this.rejectionReason,
      medicinesShared: medicinesShared ?? this.medicinesShared,
      patientsHelped: patientsHelped ?? this.patientsHelped,
      hasUploadedPrescription: hasUploadedPrescription ?? this.hasUploadedPrescription,
      donorType: donorType ?? this.donorType,
      publicAlias: publicAlias ?? this.publicAlias,
      hasUploadedVerificationDocs:
          hasUploadedVerificationDocs ?? this.hasUploadedVerificationDocs,
      createdAt: createdAt ?? this.createdAt,
    );
  }
}
