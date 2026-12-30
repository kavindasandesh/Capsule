import '../../core/network/dio_client.dart';

/// Maps Spring Boot `ClaimResponse` (`GET /api/v1/admin/claims`).
class AdminClaimModel {
  final String id;
  final String prescriptionItemId;
  final String prescriptionId;
  final String listingId;
  final String patientId;
  final String patientPublicAlias;
  final String donorId;
  final String? donorType;
  final String? donorDistrict;
  final String? pharmacyName;
  final String medicineName;
  final String catalogCode;
  final String handlingClass;
  final String dosageForm;
  final String strength;
  final int quantityRequested;
  final String quantityUnit;
  final String status;
  final String? decisionReason;
  final DateTime? handoverArrangedAt;
  final String? handoverNote;
  final DateTime? patientConfirmedAt;
  final DateTime? donorConfirmedAt;
  final String? doctorConfirmationStatus;
  final String? issueReason;
  final String? cancelReason;
  final String? prescriptionStatus;
  final DateTime? prescriptionValidUntil;
  final bool prescriptionUrgent;
  final String? donorVerificationStatus;
  final bool donorBlocked;
  final List<String> warnings;
  final DateTime? createdAt;

  const AdminClaimModel({
    required this.id,
    required this.prescriptionItemId,
    required this.prescriptionId,
    required this.listingId,
    required this.patientId,
    required this.patientPublicAlias,
    required this.donorId,
    this.donorType,
    this.donorDistrict,
    this.pharmacyName,
    required this.medicineName,
    required this.catalogCode,
    required this.handlingClass,
    required this.dosageForm,
    required this.strength,
    required this.quantityRequested,
    required this.quantityUnit,
    required this.status,
    this.decisionReason,
    this.handoverArrangedAt,
    this.handoverNote,
    this.patientConfirmedAt,
    this.donorConfirmedAt,
    this.doctorConfirmationStatus,
    this.issueReason,
    this.cancelReason,
    this.prescriptionStatus,
    this.prescriptionValidUntil,
    this.prescriptionUrgent = false,
    this.donorVerificationStatus,
    this.donorBlocked = false,
    this.warnings = const [],
    this.createdAt,
  });

  bool get requiresDoctorConfirmation =>
      handlingClass.toUpperCase() == 'D' &&
      (doctorConfirmationStatus?.toUpperCase() != 'CONFIRMED');

  factory AdminClaimModel.fromJson(Map<String, dynamic> json) {
    return AdminClaimModel(
      id: json['id']?.toString() ?? '',
      prescriptionItemId: json['prescriptionItemId']?.toString() ?? '',
      prescriptionId: json['prescriptionId']?.toString() ?? '',
      listingId: json['listingId']?.toString() ?? '',
      patientId: json['patientId']?.toString() ?? '',
      patientPublicAlias: json['patientPublicAlias']?.toString() ?? '-',
      donorId: json['donorId']?.toString() ?? '',
      donorType: json['donorType']?.toString(),
      donorDistrict: json['donorDistrict']?.toString(),
      pharmacyName: json['pharmacyName']?.toString(),
      medicineName: json['medicineName']?.toString() ?? '',
      catalogCode: json['catalogCode']?.toString() ?? '',
      handlingClass: json['handlingClass']?.toString() ?? 'A',
      dosageForm: DioClient.formatDosageForm(json['dosageForm']?.toString() ?? ''),
      strength: DioClient.formatStrength(
        strengthValue: json['strengthValue'],
        strengthUnit: json['strengthUnit'],
        strengthLabel: json['strengthLabel'],
      ),
      quantityRequested:
          int.tryParse(json['quantityRequested']?.toString() ?? '') ?? 0,
      quantityUnit: json['quantityUnit']?.toString() ?? '',
      status: json['status']?.toString() ?? 'REQUESTED',
      decisionReason: json['decisionReason']?.toString(),
      handoverArrangedAt: json['handoverArrangedAt'] != null
          ? DateTime.tryParse(json['handoverArrangedAt'].toString())
          : null,
      handoverNote: json['handoverNote']?.toString(),
      patientConfirmedAt: json['patientConfirmedAt'] != null
          ? DateTime.tryParse(json['patientConfirmedAt'].toString())
          : null,
      donorConfirmedAt: json['donorConfirmedAt'] != null
          ? DateTime.tryParse(json['donorConfirmedAt'].toString())
          : null,
      doctorConfirmationStatus: json['doctorConfirmationStatus']?.toString(),
      issueReason: json['issueReason']?.toString(),
      cancelReason: json['cancelReason']?.toString(),
      prescriptionStatus: json['prescriptionStatus']?.toString(),
      prescriptionValidUntil: json['prescriptionValidUntil'] != null
          ? DateTime.tryParse(json['prescriptionValidUntil'].toString())
          : null,
      prescriptionUrgent: json['prescriptionUrgent'] as bool? ?? false,
      donorVerificationStatus: json['donorVerificationStatus']?.toString(),
      donorBlocked: json['donorBlocked'] as bool? ?? false,
      warnings: (json['warnings'] as List<dynamic>? ?? const [])
          .map((e) => e.toString())
          .toList(),
      createdAt: json['createdAt'] != null
          ? DateTime.tryParse(json['createdAt'].toString())
          : null,
    );
  }
}
