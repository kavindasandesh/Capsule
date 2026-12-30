import 'package:capsule/core/config/env.dart';
import 'package:capsule/core/utils/date_helpers.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('DateHelpers Unit Tests', () {
    final fixedNow = DateTime(2025, 3, 15);

    test('monthsLeft calculates full months remaining accurately', () {
      final expiry10Months = DateTime(2026, 1, 15);
      final expiry2Months = DateTime(2025, 5, 20);
      final expiredDate = DateTime(2025, 2, 10);

      expect(DateHelpers.monthsLeft(expiry10Months, fixedNow), equals(10));
      expect(DateHelpers.monthsLeft(expiry2Months, fixedNow), equals(2));
      expect(DateHelpers.monthsLeft(expiredDate, fixedNow), equals(0));
    });

    test('isExpired detects past dates correctly', () {
      final pastDate = DateTime(2025, 3, 14);
      final futureDate = DateTime(2025, 3, 16);

      expect(DateHelpers.isExpired(pastDate, fixedNow), isTrue);
      expect(DateHelpers.isExpired(futureDate, fixedNow), isFalse);
    });

    test('formatExpiry formats dates to Exp MMM YYYY or Expired', () {
      final futureDate = DateTime(2027, 3, 1);
      final pastDate = DateTime(2024, 12, 31);

      expect(DateHelpers.formatExpiry(futureDate), equals('Exp Mar 2027'));
      expect(DateHelpers.formatExpiry(pastDate), equals('Expired'));
    });

    test('Minimum shelf life boundary rule (exactly 6 months)', () {
      final exactly6Months = DateTime(2025, 9, 15);
      final fiveMonths29Days = DateTime(2025, 9, 10);

      final months6 = DateHelpers.monthsLeft(exactly6Months, fixedNow);
      final months5 = DateHelpers.monthsLeft(fiveMonths29Days, fixedNow);

      expect(months6 >= Env.minShelfLifeMonths, isTrue);
      expect(months5 >= Env.minShelfLifeMonths, isFalse);
    });
  });
}
