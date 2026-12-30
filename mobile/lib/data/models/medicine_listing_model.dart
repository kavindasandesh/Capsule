import '../../core/config/env.dart';
import '../../core/network/dio_client.dart';
import '../../core/utils/date_helpers.dart';

/// Listing lifecycle status in CAPSULE.
enum ListingStatus {
  submitted,
  autoChecked,
  underReview,
  listed,
  reserved,
  handedOver,
  rejected,
  withdrawn,
  expired;

  static ListingStatus fromString(String? status) {
    if (status == null) return ListingStatus.submitted;
    final normalized = status.replaceAll('-', '_').toUpperCase().trim();
    switch (normalized) {
      case 'SUBMITTED':
        return ListingStatus.submitted;
      case 'AUTO_CHECKED':
        return ListingStatus.autoChecked;
      case 'UNDER_REVIEW':
      case 'IN_REVIEW':
      case 'PENDING':
        return ListingStatus.underReview;
      case 'LISTED':
      case 'AVAILABLE':
      case 'APPROVED':
        return ListingStatus.listed;
      case 'RESERVED':
      case 'MATCHED':
        return ListingStatus.reserved;
      case 'HANDED_OVER':
      case 'COMPLETED':
        return ListingStatus.handedOver;
      case 'REJECTED':
        return ListingStatus.rejected;
      case 'WITHDRAWN':
        return ListingStatus.withdrawn;
      case 'EXPIRED':
        return ListingStatus.expired;
      default:
        return ListingStatus.submitted;
    }
  }

  String toApi() {
    switch (this) {
      case ListingStatus.submitted:
        return 'SUBMITTED';
      case ListingStatus.autoChecked:
        return 'AUTO_CHECKED';
      case ListingStatus.underReview:
        return 'UNDER_REVIEW';
      case ListingStatus.listed:
        return 'LISTED';
      case ListingStatus.reserved:
        return 'RESERVED';
      case ListingStatus.handedOver:
        return 'HANDED_OVER';
      case ListingStatus.rejected:
        return 'REJECTED';
      case ListingStatus.withdrawn:
        return 'WITHDRAWN';
      case ListingStatus.expired:
        return 'EXPIRED';
    }
  }

  String get label {
    switch (this) {
      case ListingStatus.submitted:
        return 'In review';
      case ListingStatus.autoChecked:
        return 'Auto Checked';
      case ListingStatus.underReview:
        return 'In review';
      case ListingStatus.listed:
        return 'Listed';
      case ListingStatus.reserved:
        return 'Matched';
      case ListingStatus.handedOver:
        return 'Handed Over';
      case ListingStatus.rejected:
        return 'Rejected';
      case ListingStatus.withdrawn:
        return 'Withdrawn';
      case ListingStatus.expired:
        return 'Expired';
    }
  }
}

/// Offer type for a medicine listing.
enum OfferType {
  donate,
  fairPrice;

  static const OfferType donation = OfferType.donate;

  static OfferType fromString(String? type) {
    if (type == null) return OfferType.donate;
    final normalized = type.replaceAll('-', '_').toUpperCase().trim();
    switch (normalized) {
      case 'FAIR_PRICE':
      case 'FAIRPRICE':
        return OfferType.fairPrice;
      case 'DONATE':
      case 'DONATION':
      default:
        return OfferType.donate;
    }
  }

  String toApi() => this == OfferType.donate ? 'DONATE' : 'FAIR_PRICE';

  String get label => this == OfferType.donate ? 'Free donation' : 'Fair price';
}

/// Backward compatibility alias for older code
typedef MedicineStatus = ListingStatus;

/// Model representing a medicine donated or listed in CAPSULE.
class MedicineListingModel {
  static const String keyId = 'id';
  static const String keyDonorId = 'donorId';
  static const String keyDonorDisplayName = 'donorDisplayName';
  static const String keyDonorType = 'donorType';
  static const String keyGenericName = 'genericName';
  static const String keyBrandName = 'brandName';
  static const String keyStrength = 'strength';
  static const String keyDosageForm = 'dosageForm';
  static const String keyQuantity = 'quantity';
  static const String keyUnit = 'unit';
  static const String keyBatchNumber = 'batchNumber';
  static const String keyExpiryDate = 'expiryDate';
  static const String keyPackaging = 'packaging';
  static const String keyStorageNote = 'storageNote';
  static const String keyOfferType = 'offerType';
  static const String keyPrice = 'price';
  static const String keyDistrict = 'district';
  static const String keyDistanceKm = 'distanceKm';
  static const String keyIsSealed = 'isSealed';
  static const String keyIsTamperEvident = 'isTamperEvident';
  static const String keyIsExcludedDrug = 'isExcludedDrug';
  static const String keyAdminVerified = 'adminVerified';
  static const String keyImageUrls = 'imageUrls';
  static const String keyStatus = 'status';
  static const String keyRejectionReason = 'rejectionReason';
  static const String keyCreatedAt = 'createdAt';

  final String id;
  final String? catalogId;
  final String? catalogCode;
  final String? handlingClass;
  final bool isCombination;
  final String? priceNote;
  final String donorId;
  final String donorDisplayName;
  final String donorType; // 'INDIVIDUAL' or 'PHARMACY'
  final String genericName;
  final String brandName;
  final String strength; // e.g. '400 mg' (formerly dosage)
  final String dosageForm; // e.g. 'Tablet', 'Capsule', 'Pen', 'Liquid'
  final int quantity;
  final String unit; // e.g. 'tablets', 'capsules', 'pens'
  final String batchNumber;
  final DateTime expiryDate;
  final String packaging; // 'Sealed' or 'Opened'
  final String? storageNote;
  final OfferType offerType;
  final double? price;
  final String district; // e.g. 'Colombo', 'Kandy'
  final double? distanceKm;
  final bool isSealed;
  final bool isTamperEvident;
  final bool isExcludedDrug;
  final bool adminVerified;
  final List<String> imageUrls;
  final ListingStatus status;
  final String? rejectionReason;
  final DateTime? createdAt;

  const MedicineListingModel({
    required this.id,
    this.catalogId,
    this.catalogCode,
    this.handlingClass,
    this.isCombination = false,
    this.priceNote,
    required this.donorId,
    this.donorDisplayName = 'Verified Donor',
    this.donorType = 'INDIVIDUAL',
    required this.genericName,
    this.brandName = '',
    required this.strength,
    this.dosageForm = 'Tablet',
    required this.quantity,
    this.unit = 'tablets',
    this.batchNumber = '',
    required this.expiryDate,
    this.packaging = 'Sealed',
    this.storageNote,
    this.offerType = OfferType.donate,
    this.price,
    this.district = 'Colombo',
    this.distanceKm,
    this.isSealed = true,
    this.isTamperEvident = true,
    this.isExcludedDrug = false,
    this.adminVerified = false,
    this.imageUrls = const [],
    this.status = ListingStatus.submitted,
    this.rejectionReason,
    this.createdAt,
  });

  /// User-facing display title (e.g. "Imatinib 400 mg").
  String get medicineName {
    final name = brandName.isNotEmpty ? brandName : genericName;
    if (strength.isNotEmpty && !name.contains(strength)) {
      return '$name $strength'.trim();
    }
    return name;
  }

  /// Backward compatibility getters
  String get dosage => strength;
  String get location => district;
  List<String> get photos => imageUrls;
  bool get isAvailable => status == ListingStatus.listed;
  double? get fairPriceAmount => price;

  /// Months remaining until expiry.
  int get monthsLeft => DateHelpers.monthsLeft(expiryDate);

  /// Checks if the medicine has expired.
  bool get isExpired => DateHelpers.isExpired(expiryDate);

  /// Respects business rule: Minimum shelf life 6 months.
  bool get meetsMinShelfLife => monthsLeft >= Env.minShelfLifeMonths;

  factory MedicineListingModel.fromJson(Map<String, dynamic> json) {
    final rawDonorType = json[keyDonorType]?.toString() ?? 'INDIVIDUAL';
    final isPharmacyDonor = rawDonorType.toUpperCase() == 'PHARMACY';

    final rawStrength = json[keyStrength]?.toString() ?? json['dosage']?.toString();
    final parsedStrength = (rawStrength != null && rawStrength.isNotEmpty)
        ? rawStrength
        : DioClient.formatBackendStrength(
            strengthValue: json['strengthValue'],
            strengthUnit: json['strengthUnit'],
            strengthLabel: json['strengthLabel'],
          );

    final rawDosageForm = json[keyDosageForm]?.toString() ?? 'Tablet';
    final parsedDosageForm = rawDosageForm == rawDosageForm.toUpperCase()
        ? DioClient.formatDosageForm(rawDosageForm)
        : rawDosageForm;

    final rawUnit = json[keyUnit]?.toString() ?? json['quantityUnit']?.toString() ?? 'tablets';
    final parsedUnit = rawUnit == rawUnit.toUpperCase()
        ? DioClient.formatQuantityUnit(rawUnit)
        : rawUnit;

    final isSealedVal =
        (json[keyIsSealed] as bool?) ?? (json['packagingSealed'] as bool?) ?? true;
    final parsedPackaging =
        json[keyPackaging]?.toString() ?? (isSealedVal ? 'Sealed' : 'Opened');

    final parsedStatus = json[keyStatus] != null
        ? ListingStatus.fromString(json[keyStatus]?.toString())
        : (json['listingId'] != null ? ListingStatus.listed : ListingStatus.submitted);

    final rawPriceNote = json['priceNote']?.toString();
    double? parsedPrice =
        json[keyPrice] != null ? double.tryParse(json[keyPrice].toString()) : null;
    if (parsedPrice == null && rawPriceNote != null) {
      final numMatch = RegExp(r'(\d+(?:\.\d+)?)').firstMatch(rawPriceNote.replaceAll(',', ''));
      if (numMatch != null) {
        parsedPrice = double.tryParse(numMatch.group(1)!);
      }
    }

    return MedicineListingModel(
      id: json[keyId]?.toString() ?? json['listingId']?.toString() ?? '',
      catalogId: json['catalogId']?.toString(),
      catalogCode: json['catalogCode']?.toString(),
      handlingClass: json['handlingClass']?.toString(),
      isCombination: json['strengthLabel'] != null &&
          json['strengthLabel'].toString().trim().isNotEmpty,
      priceNote: rawPriceNote,
      donorId: json[keyDonorId]?.toString() ?? '',
      donorDisplayName: json[keyDonorDisplayName]?.toString() ??
          json['pharmacyName']?.toString() ??
          json['donorName']?.toString() ??
          (isPharmacyDonor ? 'Verified Pharmacy' : 'Verified Donor'),
      donorType: rawDonorType,
      genericName: json[keyGenericName]?.toString() ??
          json['medicineName']?.toString() ??
          '',
      brandName: json[keyBrandName]?.toString() ?? '',
      strength: parsedStrength,
      dosageForm: parsedDosageForm,
      quantity: int.tryParse(
            json[keyQuantity]?.toString() ??
                json['quantityAvailable']?.toString() ??
                json['quantityTotal']?.toString() ??
                '',
          ) ??
          1,
      unit: parsedUnit,
      batchNumber: json[keyBatchNumber]?.toString() ?? '',
      expiryDate: json[keyExpiryDate] != null
          ? DateTime.tryParse(json[keyExpiryDate].toString()) ?? DateTime.now()
          : DateTime.now(),
      packaging: parsedPackaging,
      storageNote: json[keyStorageNote]?.toString(),
      offerType: OfferType.fromString(
        (json[keyOfferType] ?? json['listingType'])?.toString(),
      ),
      price: parsedPrice,
      district: json[keyDistrict]?.toString() ??
          json['donorDistrict']?.toString() ??
          json['location']?.toString() ??
          'Colombo',
      distanceKm: json[keyDistanceKm] != null
          ? double.tryParse(json[keyDistanceKm].toString())
          : null,
      isSealed: isSealedVal,
      isTamperEvident: json[keyIsTamperEvident] as bool? ?? isSealedVal,
      isExcludedDrug: json[keyIsExcludedDrug] as bool? ?? false,
      adminVerified:
          json[keyAdminVerified] as bool? ?? (parsedStatus == ListingStatus.listed),
      imageUrls: (json[keyImageUrls] as List<dynamic>?)
              ?.map((e) => e.toString())
              .toList() ??
          (json['photoFileIds'] as List<dynamic>?)?.map((e) => e.toString()).toList() ??
          (json['photos'] as List<dynamic>?)?.map((e) => e.toString()).toList() ??
          const [],
      status: parsedStatus,
      rejectionReason: json[keyRejectionReason]?.toString(),
      createdAt: json[keyCreatedAt] != null
          ? DateTime.tryParse(json[keyCreatedAt].toString())
          : null,
    );
  }

  Map<String, dynamic> toJson() {
    return {
      keyId: id,
      keyDonorId: donorId,
      keyDonorDisplayName: donorDisplayName,
      keyDonorType: donorType,
      keyGenericName: genericName,
      keyBrandName: brandName,
      keyStrength: strength,
      keyDosageForm: dosageForm,
      keyQuantity: quantity,
      keyUnit: unit,
      keyBatchNumber: batchNumber,
      keyExpiryDate: expiryDate.toIso8601String(),
      keyPackaging: packaging,
      if (storageNote != null) keyStorageNote: storageNote,
      keyOfferType: offerType.toApi(),
      if (price != null) keyPrice: price,
      keyDistrict: district,
      if (distanceKm != null) keyDistanceKm: distanceKm,
      keyIsSealed: isSealed,
      keyIsTamperEvident: isTamperEvident,
      keyIsExcludedDrug: isExcludedDrug,
      keyAdminVerified: adminVerified,
      keyImageUrls: imageUrls,
      keyStatus: status.toApi(),
      if (rejectionReason != null) keyRejectionReason: rejectionReason,
      if (createdAt != null) keyCreatedAt: createdAt!.toIso8601String(),
    };
  }

  MedicineListingModel copyWith({
    String? id,
    String? catalogId,
    String? catalogCode,
    String? handlingClass,
    bool? isCombination,
    String? priceNote,
    String? donorId,
    String? donorDisplayName,
    String? donorType,
    String? genericName,
    String? brandName,
    String? strength,
    String? dosageForm,
    int? quantity,
    String? unit,
    String? batchNumber,
    DateTime? expiryDate,
    String? packaging,
    String? storageNote,
    OfferType? offerType,
    double? price,
    String? district,
    double? distanceKm,
    bool? isSealed,
    bool? isTamperEvident,
    bool? isExcludedDrug,
    bool? adminVerified,
    List<String>? imageUrls,
    ListingStatus? status,
    String? rejectionReason,
    DateTime? createdAt,
  }) {
    return MedicineListingModel(
      id: id ?? this.id,
      catalogId: catalogId ?? this.catalogId,
      catalogCode: catalogCode ?? this.catalogCode,
      handlingClass: handlingClass ?? this.handlingClass,
      isCombination: isCombination ?? this.isCombination,
      priceNote: priceNote ?? this.priceNote,
      donorId: donorId ?? this.donorId,
      donorDisplayName: donorDisplayName ?? this.donorDisplayName,
      donorType: donorType ?? this.donorType,
      genericName: genericName ?? this.genericName,
      brandName: brandName ?? this.brandName,
      strength: strength ?? this.strength,
      dosageForm: dosageForm ?? this.dosageForm,
      quantity: quantity ?? this.quantity,
      unit: unit ?? this.unit,
      batchNumber: batchNumber ?? this.batchNumber,
      expiryDate: expiryDate ?? this.expiryDate,
      packaging: packaging ?? this.packaging,
      storageNote: storageNote ?? this.storageNote,
      offerType: offerType ?? this.offerType,
      price: price ?? this.price,
      district: district ?? this.district,
      distanceKm: distanceKm ?? this.distanceKm,
      isSealed: isSealed ?? this.isSealed,
      isTamperEvident: isTamperEvident ?? this.isTamperEvident,
      isExcludedDrug: isExcludedDrug ?? this.isExcludedDrug,
      adminVerified: adminVerified ?? this.adminVerified,
      imageUrls: imageUrls ?? this.imageUrls,
      status: status ?? this.status,
      rejectionReason: rejectionReason ?? this.rejectionReason,
      createdAt: createdAt ?? this.createdAt,
    );
  }
}
