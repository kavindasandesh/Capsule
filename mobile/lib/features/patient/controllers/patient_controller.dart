import 'package:flutter/foundation.dart';
import '../../../core/network/api_error.dart';
import '../../../data/models/claim_request_model.dart';
import '../../../data/models/medicine_listing_model.dart';
import '../../../data/models/prescription_model.dart';
import '../../../data/repositories/claim_repository.dart';
import '../../../data/repositories/medicine_repository.dart';
import '../../../data/repositories/prescription_repository.dart';

/// Controller coordinating patient workflows (browsing medicines, uploading Rx, smart matches, claims).
class PatientController extends ChangeNotifier {
  final MedicineRepository medicineRepository;
  final PrescriptionRepository prescriptionRepository;
  final ClaimRepository claimRepository;

  PatientController({
    required this.medicineRepository,
    required this.prescriptionRepository,
    required this.claimRepository,
  });

  List<MedicineListingModel> _availableMedicines = [];
  List<PrescriptionModel> _prescriptions = [];
  List<ClaimRequestModel> _claims = [];
  List<MedicineListingModel> _currentMatches = [];
  bool _isLoading = false;
  String? _errorMessage;

  List<MedicineListingModel> get availableMedicines => _availableMedicines;
  List<PrescriptionModel> get prescriptions => _prescriptions;
  List<ClaimRequestModel> get claims => _claims;
  List<MedicineListingModel> get currentMatches => _currentMatches;
  bool get isLoading => _isLoading;
  String? get errorMessage => _errorMessage;

  PrescriptionModel? get activePrescription {
    if (_prescriptions.isEmpty) return null;
    for (final rx in _prescriptions) {
      if (rx.isApproved && !rx.isExpired) return rx;
    }
    return _prescriptions.first;
  }

  /// Finds the approved, unexpired prescription item matching [med] so claims
  /// can send the exact `prescriptionItemId` required by the backend.
  PrescriptionItem? findMatchingPrescriptionItem(MedicineListingModel med) {
    final approvedRx = _prescriptions.where((rx) => rx.isApproved && !rx.isExpired);
    for (final rx in approvedRx) {
      for (final item in rx.items) {
        if (med.catalogId != null &&
            med.catalogId!.isNotEmpty &&
            item.catalogId == med.catalogId) {
          return item;
        }
        if (item.genericName.trim().toLowerCase() ==
                med.genericName.trim().toLowerCase() &&
            item.strength.trim().toLowerCase() ==
                med.strength.trim().toLowerCase()) {
          return item;
        }
      }
    }
    final fallbackRx = activePrescription;
    if (fallbackRx != null && fallbackRx.items.isNotEmpty) {
      return fallbackRx.items.first;
    }
    return null;
  }

  String _formatError(Object e) => e is ApiError ? e.message : e.toString();

  Future<void> loadDashboardData(String patientId) async {
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();
    try {
      final results = await Future.wait([
        medicineRepository.getAvailableMedicines(),
        prescriptionRepository.getPatientPrescriptions(patientId),
        claimRepository.getPatientClaims(patientId),
      ]);
      _availableMedicines = results[0] as List<MedicineListingModel>;
      _prescriptions = results[1] as List<PrescriptionModel>;
      _claims = results[2] as List<ClaimRequestModel>;
    } catch (e) {
      _errorMessage = _formatError(e);
    } finally {
      _isLoading = false;
      notifyListeners();
    }
  }

  Future<void> searchMedicines(String query) async {
    _isLoading = true;
    notifyListeners();
    try {
      _availableMedicines = await medicineRepository.getAvailableMedicines(
        searchQuery: query,
      );
    } catch (e) {
      _errorMessage = _formatError(e);
    } finally {
      _isLoading = false;
      notifyListeners();
    }
  }

  Future<List<MedicineListingModel>> loadSmartMatches({
    required PrescriptionItem item,
    required String district,
    String? prescriptionId,
  }) async {
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();
    try {
      _currentMatches = await medicineRepository.getMatches(
        genericName: item.genericName,
        strength: item.strength,
        dosageForm: item.dosageForm,
        district: district,
        neededQuantity: item.quantityNeeded,
        prescriptionId: prescriptionId ?? activePrescription?.id,
        prescriptionItemId: item.id,
      );
      return _currentMatches;
    } catch (e) {
      _errorMessage = _formatError(e);
      return [];
    } finally {
      _isLoading = false;
      notifyListeners();
    }
  }

  Future<MedicineListingModel> getMedicineDetails(String id) async {
    return medicineRepository.getMedicineById(id);
  }

  Future<bool> submitMedicineClaim({
    required String patientId,
    required String listingId,
    String? prescriptionId,
    String? prescriptionItemId,
    String? medicineName,
    String? medicineLabel,
    int quantity = 1,
    String? notes,
  }) async {
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();
    try {
      final claim = await claimRepository.submitClaim(
        patientId: patientId,
        listingId: listingId,
        prescriptionId: prescriptionId,
        prescriptionItemId: prescriptionItemId,
        medicineLabel: medicineLabel ?? medicineName,
        quantity: quantity,
        notes: notes,
      );
      _claims = [claim, ..._claims];
      _isLoading = false;
      notifyListeners();
      return true;
    } catch (e) {
      _errorMessage = _formatError(e);
      _isLoading = false;
      notifyListeners();
      return false;
    }
  }

  Future<bool> submitPrescription({
    required String patientId,
    required String patientName,
    required List<String> imageUrls,
    required List<PrescriptionItem> items,
    String? diagnosis,
    UrgencyLevel urgency = UrgencyLevel.normal,
  }) async {
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();
    try {
      final rx = await prescriptionRepository.uploadPrescription(
        patientId: patientId,
        patientName: patientName,
        imageUrls: imageUrls,
        items: items,
        diagnosis: diagnosis,
        urgency: urgency,
      );
      _prescriptions = [rx, ..._prescriptions];
      _isLoading = false;
      notifyListeners();
      return true;
    } catch (e) {
      _errorMessage = _formatError(e);
      _isLoading = false;
      notifyListeners();
      return false;
    }
  }

  Future<bool> cancelClaim(String claimId, {String? reason}) async {
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();
    try {
      final updated = await claimRepository.updateClaimStatus(
        claimId: claimId,
        status: ClaimStatus.cancelled,
        notes: reason,
      );
      _claims = _claims.map((c) => c.id == claimId ? updated : c).toList();
      _isLoading = false;
      notifyListeners();
      return true;
    } catch (e) {
      _errorMessage = _formatError(e);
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
      _claims = _claims.map((c) => c.id == claimId ? updated : c).toList();
      _isLoading = false;
      notifyListeners();
      return true;
    } catch (e) {
      _errorMessage = _formatError(e);
      _isLoading = false;
      notifyListeners();
      return false;
    }
  }
}
