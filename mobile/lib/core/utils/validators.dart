import '../config/env.dart';

/// Form input validation utilities.
class Validators {
  Validators._();

  /// Validates an email address.
  static String? validateEmail(String? value) {
    if (value == null || value.trim().isEmpty) {
      return 'Email is required';
    }
    final emailRegex = RegExp(
      r'^[a-zA-Z0-9.!#$%&’*+/=?^_`{|}~-]+@[a-zA-Z0-9-]+(?:\.[a-zA-Z0-9-]+)*$',
    );
    if (!emailRegex.hasMatch(value.trim())) {
      return 'Please enter a valid email address';
    }
    return null;
  }

  /// Validates password strength (min 8 chars, at least 1 letter and 1 digit).
  static String? validatePassword(String? value, {int minLength = 8}) {
    if (value == null || value.isEmpty) {
      return 'Password is required';
    }
    if (value.length < minLength) {
      return 'Password must be at least $minLength characters';
    }
    if (!RegExp(r'[a-zA-Z]').hasMatch(value) || !RegExp(r'[0-9]').hasMatch(value)) {
      return 'Password must contain at least one letter and one digit';
    }
    return null;
  }

  /// Validates a required text field.
  static String? validateRequired(String? value, [String fieldName = 'This field']) {
    if (value == null || value.trim().isEmpty) {
      return '$fieldName is required';
    }
    return null;
  }

  /// Validates a Sri Lankan mobile phone number (+94 7X XXX XXXX or 07X XXX XXXX).
  static String? validatePhone(String? value) {
    if (value == null || value.trim().isEmpty) {
      return 'Phone number is required';
    }
    final cleanPhone = value.replaceAll(RegExp(r'[\s\-()]'), '');
    final slPhoneRegex = RegExp(r'^(?:\+94|0)?7[0-9]{8}$');
    if (!slPhoneRegex.hasMatch(cleanPhone)) {
      return 'Please enter a valid Sri Lankan mobile number (e.g. +94 7X XXX XXXX)';
    }
    return null;
  }

  /// Validates a Sri Lankan NIC (old: 9 digits + V/X, new: 12 digits).
  static String? validateNic(String? value) {
    if (value == null || value.trim().isEmpty) {
      return 'NIC is required';
    }
    final cleanNic = value.trim().toUpperCase();
    final oldNicRegex = RegExp(r'^[0-9]{9}[VX]$');
    final newNicRegex = RegExp(r'^[0-9]{12}$');
    if (!oldNicRegex.hasMatch(cleanNic) && !newNicRegex.hasMatch(cleanNic)) {
      return 'Enter a valid NIC (9 digits + V/X or 12 digits)';
    }
    return null;
  }

  /// Validates positive quantity or integer.
  static String? validateQuantity(String? value) {
    if (value == null || value.trim().isEmpty) {
      return 'Quantity is required';
    }
    final number = int.tryParse(value.trim());
    if (number == null || number <= 0) {
      return 'Quantity must be a positive number';
    }
    return null;
  }

  /// Allowed image file extensions (JPEG / PNG only).
  static const List<String> allowedImageExtensions = ['jpg', 'jpeg', 'png'];

  /// Validates a picked image: JPEG/PNG only and at most [Env.maxImageBytes].
  /// [mimeType] is optional because some platforms do not report it.
  static String? validateImageFile({
    required String fileName,
    required int sizeBytes,
    String? mimeType,
  }) {
    final lower = fileName.toLowerCase();
    final extension = lower.contains('.') ? lower.split('.').last : '';
    final mimeOk = mimeType == null ||
        mimeType == 'image/jpeg' ||
        mimeType == 'image/jpg' ||
        mimeType == 'image/png';
    if (!allowedImageExtensions.contains(extension) || !mimeOk) {
      return 'Only JPEG or PNG images are allowed.';
    }
    if (sizeBytes <= 0) {
      return 'The selected image is empty. Please choose another photo.';
    }
    if (sizeBytes > Env.maxImageBytes) {
      final maxMb = Env.maxImageBytes ~/ (1024 * 1024);
      final actualMb = (sizeBytes / (1024 * 1024)).toStringAsFixed(1);
      return 'This image is $actualMb MB. The maximum size is $maxMb MB.';
    }
    return null;
  }

  /// Validates how many images were attached (e.g. prescriptions 1-5, listings 2-5).
  static String? validateImageCount(
    int count, {
    required int min,
    required int max,
    String label = 'photos',
  }) {
    if (count < min) {
      return min == 1
          ? 'Please add at least 1 $label.'
          : 'Please add at least $min $label.';
    }
    if (count > max) {
      return 'You can add at most $max $label.';
    }
    return null;
  }
}
