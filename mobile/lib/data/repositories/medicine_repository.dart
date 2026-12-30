import '../models/medicine_listing_model.dart';

/// Contract for medicine listing, inventory, and matching operations.
abstract class MedicineRepository {
  Future<List<MedicineListingModel>> getAvailableMedicines({
    String? searchQuery,
    String? district,
    String? dosageForm,
  });

  Future<List<MedicineListingModel>> getDonorMedicines(String donorId);

  Future<MedicineListingModel> getMedicineById(String id);

  Future<MedicineListingModel> createMedicineListing(MedicineListingModel listing);

  Future<MedicineListingModel> updateMedicineListing(MedicineListingModel listing);

  Future<void> deleteMedicineListing(String id);

  /// Returns matching active listings for a patient's prescription item.
  /// Matches exact generic name, strength, and dosage form.
  /// Only returns LISTED medicines meeting minimum shelf life (>= 6 months).
  Future<List<MedicineListingModel>> getMatches({
    required String genericName,
    required String strength,
    required String dosageForm,
    String? district,
    int neededQuantity = 1,
    String? prescriptionId,
    String? prescriptionItemId,
  });
}
