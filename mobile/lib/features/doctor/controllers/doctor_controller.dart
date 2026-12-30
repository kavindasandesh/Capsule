import 'package:flutter/foundation.dart';
import '../../../core/network/api_error.dart';
import '../../../data/models/prescription_model.dart';
import '../../../data/repositories/claim_repository.dart';
import '../../../data/repositories/prescription_repository.dart';

/// Controller coordinating doctor prescription confirmations and approvals.
class DoctorController extends ChangeNotifier {
  final PrescriptionRepository prescriptionRepository;
  final ClaimRepository? claimRepository;

  DoctorController({
    required this.prescriptionRepository,
    this.claimRepository,
  });

  List<PrescriptionModel> _pendingVerifications = [];
  bool _isLoading = false;
  String? _errorMessage;

  List<PrescriptionModel> get pendingVerifications => _pendingVerifications;
  bool get isLoading => _isLoading;
  String? get errorMessage => _errorMessage;

  Future<void> loadConfirmationRequests(String doctorId) async {
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();
    try {
      _pendingVerifications =
          await prescriptionRepository.getDoctorConfirmationRequests(doctorId);
    } catch (e) {
      _errorMessage = e is ApiError ? e.message : e.toString();
    } finally {
      _isLoading = false;
      notifyListeners();
    }
  }

  Future<void> loadPendingVerifications() async {
    _isLoading = true;
    _errorMessage = null;
    notifyListeners();
    try {
      _pendingVerifications =
          await prescriptionRepository.getPendingVerifications();
    } catch (e) {
      _errorMessage = e is ApiError ? e.message : e.toString();
    } finally {
      _isLoading = false;
      notifyListeners();
    }
  }

  Future<bool> respondToConfirmation({
    required String prescriptionId,
    required String doctorId,
    required String doctorName,
    required bool isApproved,
    String? comment,
  }) async {
    _isLoading = true;
    notifyListeners();
    try {
      await prescriptionRepository.respondToConfirmation(
        prescriptionId: prescriptionId,
        doctorId: doctorId,
        doctorName: doctorName,
        isApproved: isApproved,
        notes: comment,
      );
      _pendingVerifications.removeWhere((p) => p.id == prescriptionId);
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

  Future<bool> verifyPrescription({
    required String prescriptionId,
    required String doctorId,
    required String doctorName,
    required bool isVerified,
    String? notes,
  }) {
    return respondToConfirmation(
      prescriptionId: prescriptionId,
      doctorId: doctorId,
      doctorName: doctorName,
      isApproved: isVerified,
      comment: notes,
    );
  }
}
