import '../../core/network/dio_client.dart';

/// Claim request lifecycle status in CAPSULE.
enum ClaimStatus {
  requested,
  adminReview,
  approved,
  handedOver,
  completed,
  rejected,
  cancelled,
  expired;

  static ClaimStatus fromString(String? status) {
    if (status == null) return ClaimStatus.requested;
    final normalized = status.replaceAll('-', '_').toUpperCase().trim();
    switch (normalized) {
      case 'REQUESTED':
      case 'PENDING':
        return ClaimStatus.requested;
      case 'ADMIN_REVIEW':
      case 'UNDER_REVIEW':
      case 'AWAITING_ADMIN':
      case 'ISSUE_REPORTED':
        return ClaimStatus.adminReview;
      case 'APPROVED':
      case 'ADMIN_APPROVED':
        return ClaimStatus.approved;
      case 'HANDED_OVER':
      case 'HANDOVER_ARRANGED':
        return ClaimStatus.handedOver;
      case 'COMPLETED':
        return ClaimStatus.completed;
      case 'REJECTED':
      case 'ADMIN_REJECTED':
        return ClaimStatus.rejected;
      case 'CANCELLED':
        return ClaimStatus.cancelled;
      case 'EXPIRED':
        return ClaimStatus.expired;
      default:
        return ClaimStatus.requested;
    }
  }

  String toApi() {
    switch (this) {
      case ClaimStatus.requested:
        return 'REQUESTED';
      case ClaimStatus.adminReview:
        return 'ADMIN_REVIEW';
      case ClaimStatus.approved:
        return 'APPROVED';
      case ClaimStatus.handedOver:
        return 'HANDED_OVER';
      case ClaimStatus.completed:
        return 'COMPLETED';
      case ClaimStatus.rejected:
        return 'REJECTED';
      case ClaimStatus.cancelled:
        return 'CANCELLED';
      case ClaimStatus.expired:
        return 'EXPIRED';
    }
  }

  String get label {
    switch (this) {
      case ClaimStatus.requested:
        return 'Requested';
      case ClaimStatus.adminReview:
        return 'Awaiting admin';
      case ClaimStatus.approved:
        return 'Approved';
      case ClaimStatus.handedOver:
        return 'Handover arranged';
      case ClaimStatus.completed:
        return 'Completed';
      case ClaimStatus.rejected:
        return 'Rejected';
      case ClaimStatus.cancelled:
        return 'Cancelled';
      case ClaimStatus.expired:
        return 'Expired';
    }
  }

  /// Verifies if a transition to [newStatus] is allowed by business rules.
  bool canTransitionTo(ClaimStatus newStatus) {
    if (this == newStatus) return true;
    switch (this) {
      case ClaimStatus.requested:
        return newStatus == ClaimStatus.adminReview ||
            newStatus == ClaimStatus.cancelled ||
            newStatus == ClaimStatus.rejected;
      case ClaimStatus.adminReview:
        return newStatus == ClaimStatus.approved ||
            newStatus == ClaimStatus.rejected ||
            newStatus == ClaimStatus.cancelled;
      case ClaimStatus.approved:
        return newStatus == ClaimStatus.handedOver ||
            newStatus == ClaimStatus.cancelled ||
            newStatus == ClaimStatus.expired;
      case ClaimStatus.handedOver:
        return newStatus == ClaimStatus.completed;
      case ClaimStatus.completed:
      case ClaimStatus.rejected:
      case ClaimStatus.cancelled:
      case ClaimStatus.expired:
        return false;
    }
  }
}

/// Model representing a patient's claim request for a medicine listing.
class ClaimRequestModel {
  static const String keyId = 'id';
  static const String keyPatientId = 'patientId';
  static const String keyPatientLabel = 'patientLabel';
  static const String keyListingId = 'listingId';
  static const String keyPrescriptionId = 'prescriptionId';
  static const String keyDonorId = 'donorId';
  static const String keyDonorLabel = 'donorLabel';
  static const String keyMedicineLabel = 'medicineLabel';
  static const String keyQuantity = 'quantity';
  static const String keyStatus = 'status';
  static const String keyIsUrgent = 'isUrgent';
  static const String keyRejectionReason = 'rejectionReason';
  static const String keyNotes = 'notes';
  static const String keyRequestDate = 'requestDate';
  static const String keyReservedUntil = 'reservedUntil';
  static const String keyResolvedDate = 'resolvedDate';

  final String id;
  final String patientId;
  /// Masked patient label shown to donors for privacy (e.g. "Patient #A3F2" or "Patient #P-7731")
  final String patientLabel;
  final String listingId;
  final String? prescriptionId;
  final String? donorId;
  final String? donorLabel;
  final String medicineLabel;
  final int quantity;
  final ClaimStatus status;
  final bool isUrgent;
  final String? rejectionReason;
  final String? notes;
  final DateTime requestDate;
  final DateTime? reservedUntil;
  final DateTime? resolvedDate;

  ClaimRequestModel({
    required this.id,
    required this.patientId,
    required this.patientLabel,
    required this.listingId,
    this.prescriptionId,
    this.donorId,
    this.donorLabel,
    String? medicineLabel,
    String? medicineName,
    int? quantity,
    int? requestedQuantity,
    this.status = ClaimStatus.requested,
    this.isUrgent = false,
    this.rejectionReason,
    this.notes,
    required this.requestDate,
    this.reservedUntil,
    this.resolvedDate,
  })  : medicineLabel = medicineLabel ?? medicineName ?? 'Medicine',
        quantity = quantity ?? requestedQuantity ?? 1;

  /// Backward compatibility getters
  String get medicineName => medicineLabel;
  int get requestedQuantity => quantity;
  String get deliveryMethod => 'pickup';

  factory ClaimRequestModel.fromJson(Map<String, dynamic> json) {
    final baseMedicine = json[keyMedicineLabel]?.toString() ??
        json['medicineName']?.toString() ??
        json['medicine_name']?.toString() ??
        'Medicine';
    final strengthStr = DioClient.formatBackendStrength(
      strengthValue: json['strengthValue'],
      strengthUnit: json['strengthUnit'],
      strengthLabel: json['strengthLabel'],
    );
    final combinedLabel = (strengthStr.isNotEmpty && !baseMedicine.contains(strengthStr))
        ? '$baseMedicine $strengthStr'.trim()
        : baseMedicine;

    final rawPatientId = json[keyPatientId]?.toString() ?? json['patient_id']?.toString() ?? '';
    final fallbackAlias = rawPatientId.isNotEmpty
        ? 'Patient #${rawPatientId.substring(0, rawPatientId.length.clamp(0, 4)).toUpperCase()}'
        : 'Patient #USER';

    final rawDonorDistrict = json['donorDistrict']?.toString();
    final fallbackDonorLabel = json['pharmacyName']?.toString() ??
        (rawDonorDistrict != null && rawDonorDistrict.isNotEmpty
            ? 'Verified Donor ($rawDonorDistrict)'
            : null);

    final rawReqDate = json[keyRequestDate] ?? json['createdAt'];
    final rawResDate = json[keyResolvedDate] ?? json['updatedAt'];

    return ClaimRequestModel(
      id: json[keyId]?.toString() ?? '',
      patientId: rawPatientId,
      patientLabel: json[keyPatientLabel]?.toString() ??
          json['patientPublicAlias']?.toString() ??
          fallbackAlias,
      listingId: json[keyListingId]?.toString() ?? json['listing_id']?.toString() ?? '',
      prescriptionId: json[keyPrescriptionId]?.toString() ??
          json['prescription_id']?.toString(),
      donorId: json[keyDonorId]?.toString() ?? json['donor_id']?.toString(),
      donorLabel: json[keyDonorLabel]?.toString() ??
          json['donor_name']?.toString() ??
          fallbackDonorLabel,
      medicineLabel: combinedLabel,
      quantity: int.tryParse(
            json[keyQuantity]?.toString() ??
                json['quantityRequested']?.toString() ??
                json['requested_quantity']?.toString() ??
                '',
          ) ??
          1,
      status: ClaimStatus.fromString(json[keyStatus]?.toString()),
      isUrgent: (json[keyIsUrgent] as bool?) ??
          (json['prescriptionUrgent'] as bool?) ??
          (json['urgent'] as bool?) ??
          false,
      rejectionReason: json[keyRejectionReason]?.toString() ??
          json['decisionReason']?.toString() ??
          json['cancelReason']?.toString() ??
          json['issueReason']?.toString(),
      notes: json[keyNotes]?.toString() ?? json['handoverNote']?.toString(),
      requestDate: rawReqDate != null
          ? DateTime.tryParse(rawReqDate.toString()) ?? DateTime.now()
          : DateTime.now(),
      reservedUntil: json[keyReservedUntil] != null
          ? DateTime.tryParse(json[keyReservedUntil].toString())
          : null,
      resolvedDate: rawResDate != null
          ? DateTime.tryParse(rawResDate.toString())
          : null,
    );
  }

  Map<String, dynamic> toJson() {
    return {
      keyId: id,
      keyPatientId: patientId,
      keyPatientLabel: patientLabel,
      keyListingId: listingId,
      if (prescriptionId != null) keyPrescriptionId: prescriptionId,
      if (donorId != null) keyDonorId: donorId,
      if (donorLabel != null) keyDonorLabel: donorLabel,
      keyMedicineLabel: medicineLabel,
      keyQuantity: quantity,
      keyStatus: status.toApi(),
      keyIsUrgent: isUrgent,
      if (rejectionReason != null) keyRejectionReason: rejectionReason,
      if (notes != null) keyNotes: notes,
      keyRequestDate: requestDate.toIso8601String(),
      if (reservedUntil != null) keyReservedUntil: reservedUntil!.toIso8601String(),
      if (resolvedDate != null) keyResolvedDate: resolvedDate!.toIso8601String(),
    };
  }

  ClaimRequestModel copyWith({
    String? id,
    String? patientId,
    String? patientLabel,
    String? listingId,
    String? prescriptionId,
    String? donorId,
    String? donorLabel,
    String? medicineLabel,
    int? quantity,
    ClaimStatus? status,
    bool? isUrgent,
    String? rejectionReason,
    String? notes,
    DateTime? requestDate,
    DateTime? reservedUntil,
    DateTime? resolvedDate,
  }) {
    return ClaimRequestModel(
      id: id ?? this.id,
      patientId: patientId ?? this.patientId,
      patientLabel: patientLabel ?? this.patientLabel,
      listingId: listingId ?? this.listingId,
      prescriptionId: prescriptionId ?? this.prescriptionId,
      donorId: donorId ?? this.donorId,
      donorLabel: donorLabel ?? this.donorLabel,
      medicineLabel: medicineLabel ?? this.medicineLabel,
      quantity: quantity ?? this.quantity,
      status: status ?? this.status,
      isUrgent: isUrgent ?? this.isUrgent,
      rejectionReason: rejectionReason ?? this.rejectionReason,
      notes: notes ?? this.notes,
      requestDate: requestDate ?? this.requestDate,
      reservedUntil: reservedUntil ?? this.reservedUntil,
      resolvedDate: resolvedDate ?? this.resolvedDate,
    );
  }
}
