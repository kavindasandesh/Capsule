import 'package:capsule/data/repositories/mock_medicine_repository.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('Smart Matching Engine Tests', () {
    test('Exact generic + strength + form matching & ranking logic', () async {
      final repo = MockMedicineRepository();

      final matches = await repo.getMatches(
        genericName: 'Imatinib mesylate',
        strength: '400 mg',
        dosageForm: 'Tablet',
        district: 'Colombo',
        neededQuantity: 30,
      );

      // Should find matching unexpired listings with >= 6 months shelf life
      expect(matches, isNotEmpty);
      for (final match in matches) {
        expect(match.genericName.toLowerCase(), contains('imatinib'));
        expect(match.strength.toLowerCase(), equals('400 mg'));
        expect(match.meetsMinShelfLife, isTrue);
        expect(match.isExpired, isFalse);
      }

      // Pharmacy listing with full quantity in Colombo should rank first
      final firstMatch = matches.first;
      expect(firstMatch.donorDisplayName, equals('Lanka Care Pharmacy'));
      expect(firstMatch.quantity, greaterThanOrEqualTo(30));
      expect(firstMatch.district, equals('Colombo'));

      // Partial quantity listing (20 tablets) is included but ranked lower
      final hasPartial = matches.any((m) => m.quantity < 30);
      expect(hasPartial, isTrue);
    });

    test('Excludes expired and short shelf-life (<6 months) listings', () async {
      final repo = MockMedicineRepository();
      final allListings = await repo.getAvailableMedicines();

      // Find any listing with shelf life < 6 months in seed data
      final shortLifeListings = allListings.where((l) => !l.meetsMinShelfLife).toList();

      for (final shortListing in shortLifeListings) {
        final matches = await repo.getMatches(
          genericName: shortListing.genericName,
          strength: shortListing.strength,
          dosageForm: shortListing.dosageForm,
          district: shortListing.district,
          neededQuantity: 1,
        );

        // Ensure short shelf life listing is excluded from match results
        expect(matches.any((m) => m.id == shortListing.id), isFalse);
      }
    });
  });
}
