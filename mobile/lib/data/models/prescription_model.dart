import '../../core/config/env.dart';
import '../../core/network/dio_client.dart';

/// Urgency level of a prescription.
enum UrgencyLevel {
  normal,
  urgent;

  static UrgencyLevel fromString(String? level) {
    if (level == null) return UrgencyLevel.normal;
    final normalized = level.toUpperCase().trim();
    return normalized == 'URGENT' ? UrgencyLevel.urgent : UrgencyLevel.normal;
  }

  String toApi() => name.toUpperCase();
  String get label => this == UrgencyLevel.urgent ? 'Urgent' : 'Normal';
}

/// Prescription review lifecycle status.
enum PrescriptionStatus {
  submitted,
  autoChecked,
  underReview,
  doctorReview,
  approved,
  rejected,
  expired;

  static PrescriptionStatus fromString(String? status) {
    if (status == null) return PrescriptionStatus.submitted;
    final normalized = status.replaceAll('-', '_').toUpperCase().trim();
    switch (normalized) {
      case 'SUBMITTED':
        return PrescriptionStatus.submitted;
      case 'AUTO_CHECKED':
        return PrescriptionStatus.autoChecked;
      case 'UNDER_REVIEW':
      case 'PENDING':
        return PrescriptionStatus.underReview;
      case 'DOCTOR_REVIEW':
        return PrescriptionStatus.doctorReview;
      case 'APPROVED':
      case 'VERIFIED':
        return PrescriptionStatus.approved;
      case 'REJECTED':
        return PrescriptionStatus.rejected;
      case 'EXPIRED':
        return PrescriptionStatus.expired;
      default:
        return PrescriptionStatus.submitted;
    }
  }

  String toApi() {
    switch (this) {
      case PrescriptionStatus.submitted:
        return 'SUBMITTED';
      case PrescriptionStatus.autoChecked:
        return 'AUTO_CHECKED';
      case PrescriptionStatus.underReview:
        return 'UNDER_REVIEW';
      case PrescriptionStatus.doctorReview:
        return 'DOCTOR_REVIEW';
      case PrescriptionStatus.approved:
        return 'APPROVED';
      case PrescriptionStatus.rejected:
        return 'REJECTED';
      case PrescriptionStatus.expired:
        return 'EXPIRED';
    }
  }

  String get label {
    switch (this) {
      case PrescriptionStatus.submitted:
        return 'Submitted';
      case PrescriptionStatus.autoChecked:
        return 'Auto Checked';
      case PrescriptionStatus.underReview:
        return 'Admin Review';
      case PrescriptionStatus.doctorReview:
        return 'Doctor Confirmation';
      case PrescriptionStatus.approved:
        return 'Approved';
      case PrescriptionStatus.rejected:
        return 'Rejected';
      case PrescriptionStatus.expired:
        return 'Expired';
    }
  }
}

/// Doctor confirmation status for a prescription.
enum DoctorConfirmation {
  none,
  requested,
  confirmed,
  rejected;

  static DoctorConfirmation fromString(String? val) {
    if (val == null) return DoctorConfirmation.none;
    final normalized = val.replaceAll('-', '_').toUpperCase().trim();
    switch (normalized) {
      case 'REQUESTED':
        return DoctorConfirmation.requested;
      case 'CONFIRMED':
        return DoctorConfirmation.confirmed;
      case 'REJECTED':
        return DoctorConfirmation.rejected;
      case 'NONE':
      default:
        return DoctorConfirmation.none;
    }
  }

  String toApi() => name.toUpperCase();

  String get label {
    switch (this) {
      case DoctorConfirmation.none:
        return 'None';
      case DoctorConfirmation.requested:
        return 'Confirmation Requested';
      case DoctorConfirmation.confirmed:
        return 'Confirmed by Doctor';
      case DoctorConfirmation.rejected:
        return 'Rejected by Doctor';
    }
  }
}

/// An individual medicine prescribed in a prescription.
class PrescriptionItem {
  static const String keyId = 'id';
  static const String keyCatalogId = 'catalogId';
  static const String keyGenericName = 'genericName';
  static const String keyStrength = 'strength';
  static const String keyDosageForm = 'dosageForm';
  static const String keyQuantityNeeded = 'quantityNeeded';
  static const String keyQuantityClaimed = 'quantityClaimed';
  static const String keyInstructions = 'instructions';

  final String? id;
  final String? catalogId;
  final bool isCombination;
  final String genericName;
  final String strength; // e.g. '400 mg'
  final String dosageForm; // e.g. 'Tablet'
  final int quantityNeeded;
  final int quantityClaimed;
  final String? instructions;

  const PrescriptionItem({
    this.id,
    this.catalogId,
    this.isCombination = false,
    required this.genericName,
    required this.strength,
    this.dosageForm = 'Tablet',
    this.quantityNeeded = 30,
    this.quantityClaimed = 0,
    this.instructions,
  });

  int get quantity => quantityNeeded;
  int get remainingQuantity => (quantityNeeded - quantityClaimed).clamp(0, quantityNeeded);
  bool get isFulfilled => remainingQuantity == 0;

  factory PrescriptionItem.fromJson(Map<String, dynamic> json) {
    final rawStrength = json[keyStrength]?.toString();
    final parsedStrength = (rawStrength != null && rawStrength.isNotEmpty)
        ? rawStrength
        : DioClient.formatBackendStrength(
            strengthValue: json['strengthValue'],
            strengthUnit: json['strengthUnit'],
            strengthLabel: json['strengthLabel'],
          );

    final rawForm = json[keyDosageForm]?.toString() ?? 'Tablet';
    final parsedForm = rawForm == rawForm.toUpperCase()
        ? DioClient.formatDosageForm(rawForm)
        : rawForm;

    return PrescriptionItem(
      id: json[keyId]?.toString(),
      catalogId: json[keyCatalogId]?.toString(),
      isCombination: json['strengthLabel'] != null &&
          json['strengthLabel'].toString().trim().isNotEmpty,
      genericName: json[keyGenericName]?.toString() ?? '',
      strength: parsedStrength,
      dosageForm: parsedForm,
      quantityNeeded: int.tryParse(json[keyQuantityNeeded]?.toString() ?? '') ??
          int.tryParse(json['quantity']?.toString() ?? '') ??
          30,
      quantityClaimed: int.tryParse(json[keyQuantityClaimed]?.toString() ?? '') ?? 0,
      instructions: json[keyInstructions]?.toString(),
    );
  }

  Map<String, dynamic> toJson() {
    return {
      if (id != null) keyId: id,
      if (catalogId != null) keyCatalogId: catalogId,
      keyGenericName: genericName,
      keyStrength: strength,
      keyDosageForm: dosageForm,
      keyQuantityNeeded: quantityNeeded,
      keyQuantityClaimed: quantityClaimed,
      if (instructions != null) keyInstructions: instructions,
    };
  }

  PrescriptionItem copyWith({
    String? id,
    String? catalogId,
    bool? isCombination,
    String? genericName,
    String? strength,
    String? dosageForm,
    int? quantityNeeded,
    int? quantityClaimed,
    String? instructions,
  }) {
    return PrescriptionItem(
      id: id ?? this.id,
      catalogId: catalogId ?? this.catalogId,
      isCombination: isCombination ?? this.isCombination,
      genericName: genericName ?? this.genericName,
      strength: strength ?? this.strength,
      dosageForm: dosageForm ?? this.dosageForm,
      quantityNeeded: quantityNeeded ?? this.quantityNeeded,
      quantityClaimed: quantityClaimed ?? this.quantityClaimed,
      instructions: instructions ?? this.instructions,
    );
  }
}

/// Patient Prescription model.
class PrescriptionModel {
  static const String keyId = 'id';
  static const String keyPatientId = 'patientId';
  static const String keyPatientName = 'patientName';
  static const String keyItems = 'items';
  static const String keyImageUrls = 'imageUrls';
  static const String keyPrescriptionDate = 'prescriptionDate';
  static const String keyExpiresAt = 'expiresAt';
  static const String keyUrgency = 'urgency';
  static const String keyDoctorId = 'doctorId';
  static const String keyDoctorName = 'doctorName';
  static const String keyStatus = 'status';
  static const String keyRejectionReason = 'rejectionReason';
  static const String keyDoctorConfirmation = 'doctorConfirmation';
  static const String keyDoctorComment = 'doctorComment';
  static const String keyDiagnosis = 'diagnosis';
  static const String keyNotes = 'notes';
  static const String keyVerifiedAt = 'verifiedAt';
  static const String keyCreatedAt = 'createdAt';

  final String id;
  final String patientId;
  final String patientName; // Never sent to donors
  final List<PrescriptionItem> items;
  final List<String> imageUrls; // 1-5 images
  final DateTime prescriptionDate;
  final DateTime expiresAt;
  final UrgencyLevel urgency;
  final String? doctorId;
  final String? doctorName;
  final PrescriptionStatus status;
  final String? rejectionReason;
  final DoctorConfirmation doctorConfirmation;
  final String? doctorComment;
  final String? diagnosis;
  final String? notes;
  final DateTime? verifiedAt;
  final DateTime createdAt;

  PrescriptionModel({
    required this.id,
    required this.patientId,
    required this.patientName,
    this.items = const [],
    this.imageUrls = const [],
    DateTime? prescriptionDate,
    DateTime? expiresAt,
    this.urgency = UrgencyLevel.normal,
    this.doctorId,
    this.doctorName,
    this.status = PrescriptionStatus.submitted,
    this.rejectionReason,
    this.doctorConfirmation = DoctorConfirmation.none,
    this.doctorComment,
    this.diagnosis,
    this.notes,
    this.verifiedAt,
    DateTime? createdAt,
  })  : prescriptionDate = prescriptionDate ?? DateTime.now(),
        expiresAt = expiresAt ??
            (prescriptionDate != null
                ? prescriptionDate.add(const Duration(days: Env.prescriptionValidityDays))
                : DateTime.now().add(const Duration(days: Env.prescriptionValidityDays))),
        createdAt = createdAt ?? DateTime.now();

  bool get isApproved => status == PrescriptionStatus.approved;
  bool get isVerified => isApproved;
  bool get isUrgent => urgency == UrgencyLevel.urgent;
  bool get isExpired => DateTime.now().isAfter(expiresAt);
  DateTime get validUntil => expiresAt;
  String get imageUrl => imageUrls.isNotEmpty ? imageUrls.first : '';
  List<String> get prescribedMedicines =>
      items.map((i) => '${i.genericName} ${i.strength}'.trim()).toList();

  factory PrescriptionModel.fromJson(Map<String, dynamic> json) {
    List<PrescriptionItem> parsedItems = [];
    if (json[keyItems] is List) {
      parsedItems = (json[keyItems] as List)
          .map((item) => PrescriptionItem.fromJson(item as Map<String, dynamic>))
          .toList();
    } else if (json['prescribed_medicines'] is List) {
      parsedItems = (json['prescribed_medicines'] as List).map((e) {
        return PrescriptionItem(
          genericName: e.toString(),
          strength: '',
          dosageForm: 'Tablet',
          quantityNeeded: 30,
        );
      }).toList();
    }

    final rawPDate = json[keyPrescriptionDate] ?? json['issuedDate'];
    final pDate = rawPDate != null
        ? DateTime.tryParse(rawPDate.toString()) ?? DateTime.now()
        : DateTime.now();

    final rawExpDate = json[keyExpiresAt] ?? json['validUntil'];
    final expDate = rawExpDate != null
        ? DateTime.tryParse(rawExpDate.toString()) ??
            pDate.add(const Duration(days: Env.prescriptionValidityDays))
        : pDate.add(const Duration(days: Env.prescriptionValidityDays));

    final isVer = json['is_verified'] as bool? ?? json['isVerified'] as bool?;
    final parsedStatus = json[keyStatus] != null
        ? PrescriptionStatus.fromString(json[keyStatus]?.toString())
        : (isVer == true ? PrescriptionStatus.approved : PrescriptionStatus.submitted);

    final parsedUrgency = json[keyUrgency] != null
        ? UrgencyLevel.fromString(json[keyUrgency]?.toString())
        : ((json['urgent'] as bool? ?? false)
            ? UrgencyLevel.urgent
            : UrgencyLevel.normal);

    return PrescriptionModel(
      id: json[keyId]?.toString() ?? '',
      patientId: json[keyPatientId]?.toString() ?? json['patient_id']?.toString() ?? '',
      patientName: json[keyPatientName]?.toString() ??
          json['patient_name']?.toString() ??
          json['patientPublicAlias']?.toString() ??
          '',
      items: parsedItems,
      imageUrls: (json[keyImageUrls] as List<dynamic>?)
              ?.map((e) => e.toString())
              .toList() ??
          (json['fileIds'] as List<dynamic>?)?.map((e) => e.toString()).toList() ??
          (json['image_url'] != null ? [json['image_url'].toString()] : const []),
      prescriptionDate: pDate,
      expiresAt: expDate,
      urgency: parsedUrgency,
      doctorId: json[keyDoctorId]?.toString() ?? json['doctor_id']?.toString(),
      doctorName: json[keyDoctorName]?.toString() ?? json['doctor_name']?.toString(),
      status: parsedStatus,
      rejectionReason: json[keyRejectionReason]?.toString(),
      doctorConfirmation:
          DoctorConfirmation.fromString(json[keyDoctorConfirmation]?.toString()),
      doctorComment: json[keyDoctorComment]?.toString(),
      diagnosis: json[keyDiagnosis]?.toString(),
      notes: json[keyNotes]?.toString(),
      verifiedAt: json[keyVerifiedAt] != null
          ? DateTime.tryParse(json[keyVerifiedAt].toString())
          : null,
      createdAt: json[keyCreatedAt] != null
          ? DateTime.tryParse(json[keyCreatedAt].toString()) ?? DateTime.now()
          : DateTime.now(),
    );
  }

  /// Maps a backend `DoctorConfirmationResponse` (for either PRESCRIPTION or CLAIM targets)
  /// into a [PrescriptionModel] so doctor confirmation screens can display and respond to it.
  factory PrescriptionModel.fromDoctorConfirmationJson(Map<String, dynamic> json) {
    final targetType = json['targetType']?.toString().toUpperCase() ?? 'PRESCRIPTION';
    final rawItems = json['prescriptionItems'];
    List<PrescriptionItem> parsedItems = [];
    if (rawItems is List && rawItems.isNotEmpty) {
      parsedItems = rawItems
          .map((item) => PrescriptionItem.fromJson(item as Map<String, dynamic>))
          .toList();
    } else if (json['medicineName'] != null) {
      parsedItems = [
        PrescriptionItem(
          genericName: json['medicineName'].toString(),
          strength: json['strength']?.toString() ?? '',
          dosageForm: 'Tablet',
          quantityNeeded: int.tryParse(json['quantity']?.toString() ?? '') ?? 1,
        ),
      ];
    }

    final rawStatus = json['status']?.toString().toUpperCase() ?? 'PENDING';
    final docConf = switch (rawStatus) {
      'CONFIRMED' => DoctorConfirmation.confirmed,
      'REJECTED' => DoctorConfirmation.rejected,
      _ => DoctorConfirmation.requested,
    };
    final rxStatus = switch (rawStatus) {
      'CONFIRMED' => PrescriptionStatus.approved,
      'REJECTED' => PrescriptionStatus.rejected,
      _ => PrescriptionStatus.doctorReview,
    };

    final issued = json['prescriptionIssuedDate'] != null
        ? DateTime.tryParse(json['prescriptionIssuedDate'].toString())
        : null;
    final validUntil = json['prescriptionValidUntil'] != null
        ? DateTime.tryParse(json['prescriptionValidUntil'].toString())
        : null;

    return PrescriptionModel(
      // Store the confirmation ID in `id` so confirm/reject calls hit `/doctor/confirmations/{id}/...`
      id: json['id']?.toString() ?? '',
      patientId: json['targetId']?.toString() ?? '',
      patientName: json['patientPublicAlias']?.toString() ?? 'Patient (Masked)',
      items: parsedItems,
      imageUrls: (json['fileIds'] as List<dynamic>?)
              ?.map((e) => e.toString())
              .toList() ??
          const [],
      prescriptionDate: issued ?? DateTime.now(),
      expiresAt: validUntil,
      urgency: (json['prescriptionUrgent'] as bool? ?? false)
          ? UrgencyLevel.urgent
          : UrgencyLevel.normal,
      doctorId: json['doctorId']?.toString(),
      doctorName: json['doctorName']?.toString(),
      status: rxStatus,
      doctorConfirmation: docConf,
      doctorComment: json['note']?.toString(),
      diagnosis: targetType == 'CLAIM'
          ? 'Special-risk / Class D Claim Confirmation'
          : (json['note']?.toString() ?? 'Prescription Clinical Confirmation'),
      notes: json['note']?.toString(),
      verifiedAt: json['decidedAt'] != null
          ? DateTime.tryParse(json['decidedAt'].toString())
          : null,
      createdAt: json['createdAt'] != null
          ? DateTime.tryParse(json['createdAt'].toString()) ?? DateTime.now()
          : DateTime.now(),
    );
  }

  Map<String, dynamic> toJson() {
    return {
      keyId: id,
      keyPatientId: patientId,
      keyPatientName: patientName,
      keyItems: items.map((i) => i.toJson()).toList(),
      keyImageUrls: imageUrls,
      keyPrescriptionDate: prescriptionDate.toIso8601String(),
      keyExpiresAt: expiresAt.toIso8601String(),
      keyUrgency: urgency.toApi(),
      if (doctorId != null) keyDoctorId: doctorId,
      if (doctorName != null) keyDoctorName: doctorName,
      keyStatus: status.toApi(),
      if (rejectionReason != null) keyRejectionReason: rejectionReason,
      keyDoctorConfirmation: doctorConfirmation.toApi(),
      if (doctorComment != null) keyDoctorComment: doctorComment,
      if (diagnosis != null) keyDiagnosis: diagnosis,
      if (notes != null) keyNotes: notes,
      if (verifiedAt != null) keyVerifiedAt: verifiedAt!.toIso8601String(),
      keyCreatedAt: createdAt.toIso8601String(),
    };
  }

  PrescriptionModel copyWith({
    String? id,
    String? patientId,
    String? patientName,
    List<PrescriptionItem>? items,
    List<String>? imageUrls,
    DateTime? prescriptionDate,
    DateTime? expiresAt,
    UrgencyLevel? urgency,
    String? doctorId,
    String? doctorName,
    PrescriptionStatus? status,
    String? rejectionReason,
    DoctorConfirmation? doctorConfirmation,
    String? doctorComment,
    String? diagnosis,
    String? notes,
    DateTime? verifiedAt,
    DateTime? createdAt,
  }) {
    return PrescriptionModel(
      id: id ?? this.id,
      patientId: patientId ?? this.patientId,
      patientName: patientName ?? this.patientName,
      items: items ?? this.items,
      imageUrls: imageUrls ?? this.imageUrls,
      prescriptionDate: prescriptionDate ?? this.prescriptionDate,
      expiresAt: expiresAt ?? this.expiresAt,
      urgency: urgency ?? this.urgency,
      doctorId: doctorId ?? this.doctorId,
      doctorName: doctorName ?? this.doctorName,
      status: status ?? this.status,
      rejectionReason: rejectionReason ?? this.rejectionReason,
      doctorConfirmation: doctorConfirmation ?? this.doctorConfirmation,
      doctorComment: doctorComment ?? this.doctorComment,
      diagnosis: diagnosis ?? this.diagnosis,
      notes: notes ?? this.notes,
      verifiedAt: verifiedAt ?? this.verifiedAt,
      createdAt: createdAt ?? this.createdAt,
    );
  }
}
