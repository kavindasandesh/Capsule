import 'package:flutter/foundation.dart';
import '../../../core/network/api_error.dart';
import '../../../data/models/claim_request_model.dart';
import '../../../data/models/medicine_listing_model.dart';
import '../../../data/repositories/claim_repository.dart';
import '../../../data/repositories/medicine_repository.dart';

/// Controller coordinating donor listings and medicine donation workflows.
class DonorController extends ChangeNotifier {
  final MedicineRepository medicineRepository;
  final ClaimRepository claimRepository;

  DonorController({
    required this.medicineRepository,
    required this.claimRepository,
  });

  List<MedicineListingModel> _myDonations = [];
  List<ClaimRequestModel> _incomingRequests = [];
  MedicineListingModel? _lastCreatedListing;
  bool _isLoading = false;
  String? _errorMessage;

  List<MedicineListingModel> get myDonations => _myDonations;
  List<ClaimRequestModel> get incomingRequests => _incomingRequests;
  MedicineListingModel? get lastCreatedListing => _lastCreatedListing;
  bool get isLoading => _isLoading;
  String? get errorMessage => _errorMessage;

  int get sharedCount => _myDonations.where((m) => m.status == ListingStatus.listed).length;
  int get matchedCount => _myDonations.where((m) => m.status == ListingStatus.reserved).length;

  Future<void> loadDonorDashboard(String donorId) async {
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();
    try {
      final results = await Future.wait([
        medicineRepository.getDonorMedicines(donorId),
        claimRepository.getDonorClaims(donorId),
      ]);
      _myDonations = results[0] as List<MedicineListingModel>;
      _incomingRequests = results[1] as List<ClaimRequestModel>;
    } catch (e) {
      _errorMessage = e is ApiError ? e.message : e.toString();
    } finally {
      _isLoading = false;
      notifyListeners();
    }
  }

  Future<void> loadMyDonations(String donorId) async {
    return loadDonorDashboard(donorId);
  }

  Future<bool> createListing(MedicineListingModel listing) async {
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();
    try {
      final created = await medicineRepository.createMedicineListing(listing);
      _myDonations = [created, ..._myDonations];
      _lastCreatedListing = created;
      _isLoading = false;
      notifyListeners();
      return true;
    } catch (e) {
      _errorMessage = e is ApiError ? e.message : e.toString();
      _isLoading = false;
      notifyListeners();
      return false;
    }
  }

  Future<bool> donateMedicine(MedicineListingModel listing) {
    return createListing(listing);
  }

  Future<bool> withdrawListing(String listingId) async {
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();
    try {
      await medicineRepository.deleteMedicineListing(listingId);
      _myDonations = _myDonations
          .map((m) =>
              m.id == listingId ? m.copyWith(status: ListingStatus.withdrawn) : m)
          .toList();
      _isLoading = false;
      notifyListeners();
      return true;
    } catch (e) {
      _errorMessage = e is ApiError ? e.message : e.toString();
      _isLoading = false;
      notifyListeners();
      return false;
    }
  }

  Future<bool> confirmHandover(String claimId) async {
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();
    try {
      final updated = await claimRepository.updateClaimStatus(
        claimId: claimId,
        status: ClaimStatus.completed,
      );
      _incomingRequests =
          _incomingRequests.map((c) => c.id == claimId ? updated : c).toList();
      _isLoading = false;
      notifyListeners();
      return true;
    } catch (e) {
      _errorMessage = e is ApiError ? e.message : e.toString();
      _isLoading = false;
      notifyListeners();
      return false;
    }
  }
}
