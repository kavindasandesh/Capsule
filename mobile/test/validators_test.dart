import 'package:capsule/core/config/env.dart';
import 'package:capsule/core/utils/validators.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('Validators Unit Tests', () {
    test('Email validator accepts valid emails and rejects invalid ones', () {
      expect(Validators.validateEmail('user@example.com'), isNull);
      expect(Validators.validateEmail('nimal.perera@lanka.lk'), isNull);
      expect(Validators.validateEmail('invalid-email'), isNotNull);
      expect(Validators.validateEmail(''), isNotNull);
      expect(Validators.validateEmail(null), isNotNull);
    });

    test('Password validator enforces min 8 chars, letter, and digit', () {
      expect(Validators.validatePassword('Password123'), isNull);
      expect(Validators.validatePassword('pass1234'), isNull);
      expect(Validators.validatePassword('short1'), isNotNull); // < 8 chars
      expect(Validators.validatePassword('onlyletters'), isNotNull); // no digit
      expect(Validators.validatePassword('12345678'), isNotNull); // no letter
      expect(Validators.validatePassword(null), isNotNull);
    });

    test('Sri Lankan phone validator enforces +94/07X formats', () {
      expect(Validators.validatePhone('+94 77 123 4567'), isNull);
      expect(Validators.validatePhone('0712345678'), isNull);
      expect(Validators.validatePhone('0771234567'), isNull);
      expect(Validators.validatePhone('12345'), isNotNull);
      expect(Validators.validatePhone('0112345678'), isNotNull); // landline
      expect(Validators.validatePhone(null), isNotNull);
    });

    test('NIC validator accepts 9-digit+V/X and 12-digit formats', () {
      expect(Validators.validateNic('891234567V'), isNull);
      expect(Validators.validateNic('951234567x'), isNull);
      expect(Validators.validateNic('199512345678'), isNull);
      expect(Validators.validateNic('200112345678'), isNull);
      expect(Validators.validateNic('1234567'), isNotNull); // too short
      expect(Validators.validateNic('891234567A'), isNotNull); // wrong letter
      expect(Validators.validateNic(null), isNotNull);
    });

    test('Quantity validator accepts positive numbers only', () {
      expect(Validators.validateQuantity('10'), isNull);
      expect(Validators.validateQuantity('1'), isNull);
      expect(Validators.validateQuantity('0'), isNotNull);
      expect(Validators.validateQuantity('-5'), isNotNull);
      expect(Validators.validateQuantity('abc'), isNotNull);
      expect(Validators.validateQuantity(null), isNotNull);
    });

    test('Image file validator checks extension, size limit, and mime type', () {
      expect(
        Validators.validateImageFile(
          fileName: 'rx.jpg',
          sizeBytes: 1024 * 1024,
          mimeType: 'image/jpeg',
        ),
        isNull,
      );
      expect(
        Validators.validateImageFile(
          fileName: 'photo.png',
          sizeBytes: 2 * 1024 * 1024,
        ),
        isNull,
      );

      // Invalid format
      expect(
        Validators.validateImageFile(
          fileName: 'doc.pdf',
          sizeBytes: 500 * 1024,
        ),
        isNotNull,
      );

      // Exceeds 5 MB max limit
      expect(
        Validators.validateImageFile(
          fileName: 'large.png',
          sizeBytes: (Env.maxImageBytes + 1),
        ),
        isNotNull,
      );
    });

    test('Image count validator checks min and max bounds', () {
      expect(Validators.validateImageCount(2, min: 2, max: 5), isNull);
      expect(Validators.validateImageCount(1, min: 2, max: 5), isNotNull);
      expect(Validators.validateImageCount(6, min: 2, max: 5), isNotNull);
    });
  });
}
