import '../../core/network/dio_client.dart';
import 'ocr_result_model.dart';

/// Maps Spring Boot `PrescriptionItemResponse`.
class AdminPrescriptionItemModel {
  final String id;
  final String catalogId;
  final String genericName;
  final String strength;
  final String dosageForm;
  final int quantity;
  final String quantityUnit;

  const AdminPrescriptionItemModel({
    required this.id,
    required this.catalogId,
    required this.genericName,
    required this.strength,
    required this.dosageForm,
    required this.quantity,
    required this.quantityUnit,
  });

  factory AdminPrescriptionItemModel.fromJson(Map<String, dynamic> json) {
    return AdminPrescriptionItemModel(
      id: json['id']?.toString() ?? '',
      catalogId: json['catalogId']?.toString() ?? '',
      genericName: json['genericName']?.toString() ?? '',
      strength: DioClient.formatStrength(
        strengthValue: json['strengthValue'],
        strengthUnit: json['strengthUnit'],
        strengthLabel: json['strengthLabel'],
      ),
      dosageForm: DioClient.formatDosageForm(json['dosageForm']?.toString() ?? ''),
      quantity: int.tryParse(json['quantity']?.toString() ?? '') ?? 0,
      quantityUnit: json['quantityUnit']?.toString() ?? '',
    );
  }
}

/// Maps Spring Boot `PrescriptionResponse`.
class AdminPrescriptionModel {
  final String id;
  final String patientId;
  final String status; // PENDING, APPROVED, REJECTED
  final String? rejectionReason;
  final DateTime? issuedDate;
  final DateTime? validUntil;
  final bool urgent;
  final String? verifiedBy;
  final DateTime? verifiedAt;
  final List<String> fileIds;
  final List<AdminPrescriptionItemModel> items;
  final OcrResultModel? ocrResult;
  final DateTime? createdAt;

  const AdminPrescriptionModel({
    required this.id,
    required this.patientId,
    required this.status,
    this.rejectionReason,
    this.issuedDate,
    this.validUntil,
    this.urgent = false,
    this.verifiedBy,
    this.verifiedAt,
    this.fileIds = const [],
    this.items = const [],
    this.ocrResult,
    this.createdAt,
  });

  String get itemsSummary => items.isEmpty
      ? '-'
      : items.map((i) => '${i.genericName} ${i.strength} (x${i.quantity})').join(', ');

  factory AdminPrescriptionModel.fromJson(Map<String, dynamic> json) {
    return AdminPrescriptionModel(
      id: json['id']?.toString() ?? '',
      patientId: json['patientId']?.toString() ?? '',
      status: json['status']?.toString() ?? 'PENDING',
      rejectionReason: json['rejectionReason']?.toString(),
      issuedDate: json['issuedDate'] != null
          ? DateTime.tryParse(json['issuedDate'].toString())
          : null,
      validUntil: json['validUntil'] != null
          ? DateTime.tryParse(json['validUntil'].toString())
          : null,
      urgent: json['urgent'] as bool? ?? false,
      verifiedBy: json['verifiedBy']?.toString(),
      verifiedAt: json['verifiedAt'] != null
          ? DateTime.tryParse(json['verifiedAt'].toString())
          : null,
      fileIds: (json['fileIds'] as List<dynamic>? ?? const [])
          .map((e) => e.toString())
          .toList(),
      items: (json['items'] as List<dynamic>? ?? const [])
          .whereType<Map<String, dynamic>>()
          .map(AdminPrescriptionItemModel.fromJson)
          .toList(),
      ocrResult: json['ocrResult'] is Map<String, dynamic>
          ? OcrResultModel.fromJson(json['ocrResult'] as Map<String, dynamic>)
          : null,
      createdAt: json['createdAt'] != null
          ? DateTime.tryParse(json['createdAt'].toString())
          : null,
    );
  }
}
