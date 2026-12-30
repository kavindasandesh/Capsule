import '../../core/network/dio_client.dart';
import 'ocr_result_model.dart';

/// Maps Spring Boot `ListingResponse` (`GET /api/v1/admin/listings`).
class AdminListingModel {
  final String id;
  final String donorId;
  final String? donorType;
  final String catalogId;
  final String catalogCode;
  final String medicineName;
  final String handlingClass; // A, B, C, D
  final String nmraStatus; // REGISTERED, NOT_REGISTERED, UNKNOWN
  final bool nmraWarning;
  final String strength;
  final String dosageForm;
  final int quantityTotal;
  final int quantityReserved;
  final int quantityHandedOver;
  final int quantityAvailable;
  final String quantityUnit;
  final String? batchNumber;
  final DateTime? expiryDate;
  final String listingType; // DONATE, FAIR_PRICE
  final String? priceNote;
  final bool packagingSealed;
  final String? storageNote;
  final String status; // PENDING, APPROVED, REJECTED, WITHDRAWN, RESERVED, COMPLETED, EXPIRED
  final String? rejectionReason;
  final bool specialRiskVerified;
  final List<String> photoFileIds;
  final OcrResultModel? ocrResult;
  final DateTime? createdAt;

  const AdminListingModel({
    required this.id,
    required this.donorId,
    this.donorType,
    required this.catalogId,
    required this.catalogCode,
    required this.medicineName,
    required this.handlingClass,
    required this.nmraStatus,
    this.nmraWarning = false,
    required this.strength,
    required this.dosageForm,
    required this.quantityTotal,
    required this.quantityReserved,
    required this.quantityHandedOver,
    required this.quantityAvailable,
    required this.quantityUnit,
    this.batchNumber,
    this.expiryDate,
    required this.listingType,
    this.priceNote,
    this.packagingSealed = true,
    this.storageNote,
    required this.status,
    this.rejectionReason,
    this.specialRiskVerified = false,
    this.photoFileIds = const [],
    this.ocrResult,
    this.createdAt,
  });

  bool get needsSpecialRiskVerification =>
      handlingClass.toUpperCase() == 'D' && !specialRiskVerified;

  int get monthsLeft {
    if (expiryDate == null) return 0;
    final now = DateTime.now();
    return (expiryDate!.year - now.year) * 12 + (expiryDate!.month - now.month);
  }

  factory AdminListingModel.fromJson(Map<String, dynamic> json) {
    return AdminListingModel(
      id: json['id']?.toString() ?? '',
      donorId: json['donorId']?.toString() ?? '',
      donorType: json['donorType']?.toString(),
      catalogId: json['catalogId']?.toString() ?? '',
      catalogCode: json['catalogCode']?.toString() ?? '',
      medicineName: json['medicineName']?.toString() ?? '',
      handlingClass: json['handlingClass']?.toString() ?? 'A',
      nmraStatus: json['nmraStatus']?.toString() ?? 'UNKNOWN',
      nmraWarning: json['nmraWarning'] as bool? ?? false,
      strength: DioClient.formatStrength(
        strengthValue: json['strengthValue'],
        strengthUnit: json['strengthUnit'],
        strengthLabel: json['strengthLabel'],
      ),
      dosageForm: DioClient.formatDosageForm(json['dosageForm']?.toString() ?? ''),
      quantityTotal: int.tryParse(json['quantityTotal']?.toString() ?? '') ?? 0,
      quantityReserved: int.tryParse(json['quantityReserved']?.toString() ?? '') ?? 0,
      quantityHandedOver:
          int.tryParse(json['quantityHandedOver']?.toString() ?? '') ?? 0,
      quantityAvailable:
          int.tryParse(json['quantityAvailable']?.toString() ?? '') ?? 0,
      quantityUnit: json['quantityUnit']?.toString() ?? '',
      batchNumber: json['batchNumber']?.toString(),
      expiryDate: json['expiryDate'] != null
          ? DateTime.tryParse(json['expiryDate'].toString())
          : null,
      listingType: json['listingType']?.toString() ?? 'DONATE',
      priceNote: json['priceNote']?.toString(),
      packagingSealed: json['packagingSealed'] as bool? ?? true,
      storageNote: json['storageNote']?.toString(),
      status: json['status']?.toString() ?? 'PENDING',
      rejectionReason: json['rejectionReason']?.toString(),
      specialRiskVerified: json['specialRiskVerified'] as bool? ?? false,
      photoFileIds: (json['photoFileIds'] as List<dynamic>? ?? const [])
          .map((e) => e.toString())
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
