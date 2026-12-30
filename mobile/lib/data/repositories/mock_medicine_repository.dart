import '../models/medicine_listing_model.dart';
import 'medicine_repository.dart';

/// Mock implementation of [MedicineRepository] with in-memory sample records
/// and smart matching conforming to Sri Lankan prototype data and business rules.
class MockMedicineRepository implements MedicineRepository {
  static final List<MedicineListingModel> _seedMedicines = [
    // 1. Imatinib 400 mg - Lanka Care Pharmacy (Best Match)
    MedicineListingModel(
      id: 'med-101',
      donorId: 'user-003',
      donorDisplayName: 'Lanka Care Pharmacy',
      donorType: 'PHARMACY',
      distanceKm: 3.2,
      genericName: 'Imatinib mesylate',
      brandName: 'Imatinib',
      strength: '400 mg',
      dosageForm: 'Tablet',
      quantity: 30,
      unit: 'tablets',
      batchNumber: 'IM-2291',
      expiryDate: DateTime.now().add(const Duration(days: 510)), // ~17 months
      status: ListingStatus.listed,
      offerType: OfferType.donate,
      district: 'Colombo',
      isSealed: true,
      isTamperEvident: true,
      isExcludedDrug: false,
      adminVerified: true,
      imageUrls: const ['assets/images/imatinib_front.png'],
      createdAt: DateTime.now().subtract(const Duration(days: 2)),
    ),
    // 2. Imatinib 400 mg - Individual donor #A-2041 (Nevini Fernando)
    MedicineListingModel(
      id: 'med-102',
      donorId: 'user-002',
      donorDisplayName: 'Individual donor #A-2041',
      donorType: 'INDIVIDUAL',
      distanceKm: 7.8,
      genericName: 'Imatinib mesylate',
      brandName: 'Imatinib',
      strength: '400 mg',
      dosageForm: 'Tablet',
      quantity: 30,
      unit: 'tablets',
      batchNumber: 'IM-8842',
      expiryDate: DateTime.now().add(const Duration(days: 450)), // ~15 months
      status: ListingStatus.listed,
      offerType: OfferType.donate,
      district: 'Colombo',
      isSealed: true,
      isTamperEvident: true,
      isExcludedDrug: false,
      adminVerified: true,
      imageUrls: const ['assets/images/imatinib_pack.png'],
      createdAt: DateTime.now().subtract(const Duration(days: 5)),
    ),
    // 3. Imatinib 400 mg - MediPlus Colombo (Partial quantity, Fair price)
    MedicineListingModel(
      id: 'med-103',
      donorId: 'user-006',
      donorDisplayName: 'MediPlus Colombo',
      donorType: 'PHARMACY',
      distanceKm: 12.4,
      genericName: 'Imatinib mesylate',
      brandName: 'Imatinib',
      strength: '400 mg',
      dosageForm: 'Tablet',
      quantity: 20, // partial quantity (20 < 30)
      unit: 'tablets',
      batchNumber: 'IM-1104',
      expiryDate: DateTime.now().add(const Duration(days: 660)), // ~22 months
      status: ListingStatus.listed,
      offerType: OfferType.fairPrice,
      price: 1500.0,
      district: 'Colombo',
      isSealed: true,
      isTamperEvident: true,
      isExcludedDrug: false,
      adminVerified: true,
      imageUrls: const ['assets/images/imatinib_front.png'],
      createdAt: DateTime.now().subtract(const Duration(days: 3)),
    ),
    // 4. Metformin 500 mg - Nevini Fernando (Listed)
    MedicineListingModel(
      id: 'med-104',
      donorId: 'user-002',
      donorDisplayName: 'Individual donor #A-2041',
      donorType: 'INDIVIDUAL',
      distanceKm: 7.8,
      genericName: 'Metformin hydrochloride',
      brandName: 'Metformin',
      strength: '500 mg',
      dosageForm: 'Tablet',
      quantity: 40,
      unit: 'tablets',
      batchNumber: 'MET-8911',
      expiryDate: DateTime.now().add(const Duration(days: 540)), // ~18 months
      status: ListingStatus.listed,
      offerType: OfferType.donate,
      district: 'Colombo',
      isSealed: true,
      isTamperEvident: true,
      isExcludedDrug: false,
      adminVerified: true,
      imageUrls: const [],
      createdAt: DateTime.now().subtract(const Duration(days: 10)),
    ),
    // 5. Insulin glargine - Nevini Fernando (In review)
    MedicineListingModel(
      id: 'med-105',
      donorId: 'user-002',
      donorDisplayName: 'Individual donor #A-2041',
      donorType: 'INDIVIDUAL',
      distanceKm: 7.8,
      genericName: 'Insulin glargine',
      brandName: 'Insulin glargine',
      strength: '100 units/ml',
      dosageForm: 'Pen',
      quantity: 2,
      unit: 'pens',
      batchNumber: 'INS-0041',
      expiryDate: DateTime.now().add(const Duration(days: 390)), // ~13 months
      status: ListingStatus.submitted, // In review
      offerType: OfferType.donate,
      district: 'Colombo',
      isSealed: true,
      isTamperEvident: true,
      isExcludedDrug: false,
      adminVerified: false,
      imageUrls: const [],
      createdAt: DateTime.now().subtract(const Duration(hours: 8)),
    ),
    // 6. Test item with shelf life < 6 months (Filtered out by minimum shelf life)
    MedicineListingModel(
      id: 'med-106',
      donorId: 'user-002',
      donorDisplayName: 'Individual donor #A-2041',
      donorType: 'INDIVIDUAL',
      distanceKm: 7.8,
      genericName: 'Amoxicillin',
      brandName: 'Amoxicillin',
      strength: '500 mg',
      dosageForm: 'Capsule',
      quantity: 15,
      unit: 'capsules',
      batchNumber: 'AMX-0012',
      expiryDate: DateTime.now().add(const Duration(days: 60)), // only 2 months (< 6 months)
      status: ListingStatus.rejected,
      offerType: OfferType.donate,
      district: 'Colombo',
      isSealed: true,
      isTamperEvident: true,
      createdAt: DateTime.now().subtract(const Duration(days: 20)),
    ),
  ];

  late final List<MedicineListingModel> _medicines = List.of(_seedMedicines);

  @override
  Future<List<MedicineListingModel>> getAvailableMedicines({
    String? searchQuery,
    String? district,
    String? dosageForm,
  }) async {
    await Future.delayed(const Duration(milliseconds: 300));
    return _medicines.where((med) {
      if (med.status != ListingStatus.listed) return false;
      if (!med.meetsMinShelfLife) return false;

      if (district != null &&
          district.isNotEmpty &&
          med.district.toLowerCase() != district.toLowerCase()) {
        return false;
      }
      if (dosageForm != null &&
          dosageForm.isNotEmpty &&
          med.dosageForm.toLowerCase() != dosageForm.toLowerCase()) {
        return false;
      }
      if (searchQuery != null && searchQuery.trim().isNotEmpty) {
        final query = searchQuery.trim().toLowerCase();
        final matchesName = med.medicineName.toLowerCase().contains(query);
        final matchesGeneric = med.genericName.toLowerCase().contains(query);
        final matchesBatch = med.batchNumber.toLowerCase().contains(query);
        if (!matchesName && !matchesGeneric && !matchesBatch) return false;
      }
      return true;
    }).toList();
  }

  @override
  Future<List<MedicineListingModel>> getDonorMedicines(String donorId) async {
    await Future.delayed(const Duration(milliseconds: 250));
    return _medicines.where((med) => med.donorId == donorId).toList();
  }

  @override
  Future<MedicineListingModel> getMedicineById(String id) async {
    await Future.delayed(const Duration(milliseconds: 150));
    return _medicines.firstWhere(
      (m) => m.id == id,
      orElse: () => throw Exception('Medicine not found: $id'),
    );
  }

  @override
  Future<MedicineListingModel> createMedicineListing(
    MedicineListingModel listing,
  ) async {
    await Future.delayed(const Duration(milliseconds: 400));
    final newListing = listing.copyWith(
      id: 'med-${DateTime.now().millisecondsSinceEpoch}',
      status: ListingStatus.submitted, // In review
      createdAt: DateTime.now(),
    );
    _medicines.add(newListing);
    return newListing;
  }

  @override
  Future<MedicineListingModel> updateMedicineListing(
    MedicineListingModel listing,
  ) async {
    await Future.delayed(const Duration(milliseconds: 300));
    final index = _medicines.indexWhere((m) => m.id == listing.id);
    if (index != -1) {
      _medicines[index] = listing;
      return listing;
    }
    throw Exception('Medicine not found: ${listing.id}');
  }

  @override
  Future<void> deleteMedicineListing(String id) async {
    await Future.delayed(const Duration(milliseconds: 200));
    _medicines.removeWhere((m) => m.id == id);
  }

  @override
  Future<List<MedicineListingModel>> getMatches({
    required String genericName,
    required String strength,
    required String dosageForm,
    String? district,
    int neededQuantity = 1,
    String? prescriptionId,
    String? prescriptionItemId,
  }) async {
    await Future.delayed(const Duration(milliseconds: 350));
    final cleanGeneric = genericName.trim().toLowerCase();
    final cleanStrength = strength.trim().toLowerCase();
    final cleanForm = dosageForm.trim().toLowerCase();

    // 1. Filter: exact match on generic, strength, dosageForm + LISTED + meets min shelf life
    final matches = _medicines.where((med) {
      if (med.status != ListingStatus.listed) return false;
      if (!med.meetsMinShelfLife) return false;

      final gMatch = med.genericName.trim().toLowerCase() == cleanGeneric ||
          med.genericName.toLowerCase().contains(cleanGeneric) ||
          cleanGeneric.contains(med.genericName.toLowerCase());
      final sMatch = med.strength.trim().toLowerCase() == cleanStrength;
      final fMatch = med.dosageForm.trim().toLowerCase() == cleanForm;
      return gMatch && sMatch && fMatch;
    }).toList();

    // 2. Rank:
    //  a. Sufficient quantity first (quantity >= neededQuantity)
    //  b. Same district first
    //  c. Expiry date descending (longer shelf life)
    //  d. Quantity descending
    //  e. Distance ascending
    matches.sort((a, b) {
      final aCovers = a.quantity >= neededQuantity ? 1 : 0;
      final bCovers = b.quantity >= neededQuantity ? 1 : 0;
      if (aCovers != bCovers) return bCovers.compareTo(aCovers);

      if (district != null && district.isNotEmpty) {
        final aSameDist = (a.district.toLowerCase() == district.toLowerCase()) ? 1 : 0;
        final bSameDist = (b.district.toLowerCase() == district.toLowerCase()) ? 1 : 0;
        if (aSameDist != bSameDist) return bSameDist.compareTo(aSameDist);
      }

      final expiryCmp = b.expiryDate.compareTo(a.expiryDate);
      if (expiryCmp != 0) return expiryCmp;

      final qtyCmp = b.quantity.compareTo(a.quantity);
      if (qtyCmp != 0) return qtyCmp;

      return (a.distanceKm ?? 999.0).compareTo(b.distanceKm ?? 999.0);
    });

    return matches;
  }
}
