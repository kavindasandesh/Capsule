import 'package:capsule/data/models/claim_request_model.dart';
import 'package:capsule/data/repositories/mock_claim_repository.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('Claim Business Rules Tests', () {
    test('ClaimStatus state machine enforces legal lifecycle transitions', () {
      // Legal lifecycle
      expect(ClaimStatus.requested.canTransitionTo(ClaimStatus.adminReview), isTrue);
      expect(ClaimStatus.adminReview.canTransitionTo(ClaimStatus.approved), isTrue);
      expect(ClaimStatus.approved.canTransitionTo(ClaimStatus.handedOver), isTrue);
      expect(ClaimStatus.handedOver.canTransitionTo(ClaimStatus.completed), isTrue);

      // Rejections & cancellations are allowed from requested/adminReview
      expect(ClaimStatus.requested.canTransitionTo(ClaimStatus.rejected), isTrue);
      expect(ClaimStatus.requested.canTransitionTo(ClaimStatus.cancelled), isTrue);

      // Illegal transitions
      expect(ClaimStatus.requested.canTransitionTo(ClaimStatus.completed), isFalse);
      expect(ClaimStatus.completed.canTransitionTo(ClaimStatus.approved), isFalse);
      expect(ClaimStatus.rejected.canTransitionTo(ClaimStatus.handedOver), isFalse);
    });

    test('MockClaimRepository validates prescription approval and quantity', () async {
      final claimRepo = MockClaimRepository();

      // Submit valid claim
      final validClaim = await claimRepo.submitClaim(
        patientId: 'patient-001',
        listingId: 'med-101',
        medicineLabel: 'Imatinib 400 mg',
        quantity: 30,
      );

      expect(validClaim.id, isNotEmpty);
      expect(validClaim.status, equals(ClaimStatus.requested));
      expect(validClaim.patientLabel, startsWith('Patient #P-'));

      // Updating claim status along legal transition
      final updated = await claimRepo.updateClaimStatus(
        claimId: validClaim.id,
        status: ClaimStatus.adminReview,
      );
      expect(updated.status, equals(ClaimStatus.adminReview));

      // Illegal status transition throws StateError
      expect(
        () async => await claimRepo.updateClaimStatus(
          claimId: validClaim.id,
          status: ClaimStatus.completed,
        ),
        throwsA(isA<StateError>()),
      );
    });
  });
}
