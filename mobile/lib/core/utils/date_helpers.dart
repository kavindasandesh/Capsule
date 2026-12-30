/// Date and expiry calculation helpers.
class DateHelpers {
  DateHelpers._();

  /// Calculates the number of full months left until [expiryDate] from [now].
  /// Returns 0 if already expired or expiring within current month.
  static int monthsLeft(DateTime expiryDate, [DateTime? fromDate]) {
    final now = fromDate ?? DateTime.now();
    if (expiryDate.isBefore(now)) return 0;

    final yearsDiff = expiryDate.year - now.year;
    final monthsDiff = expiryDate.month - now.month;
    var totalMonths = yearsDiff * 12 + monthsDiff;

    if (expiryDate.day < now.day) {
      totalMonths -= 1;
    }

    return totalMonths < 0 ? 0 : totalMonths;
  }

  /// Checks if a date has expired compared to [now].
  static bool isExpired(DateTime date, [DateTime? fromDate]) {
    final now = fromDate ?? DateTime.now();
    return date.isBefore(now);
  }

  /// Formats a DateTime object as YYYY-MM-DD.
  static String formatDate(DateTime date) {
    final year = date.year.toString().padLeft(4, '0');
    final month = date.month.toString().padLeft(2, '0');
    final day = date.day.toString().padLeft(2, '0');
    return '$year-$month-$day';
  }

  static const List<String> _monthNames = [
    'Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun',
    'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec',
  ];

  /// Formats expiry date as "Exp Mar 2027" or "Expired".
  static String formatExpiry(DateTime date) {
    if (isExpired(date)) return 'Expired';
    final month = _monthNames[date.month - 1];
    return 'Exp $month ${date.year}';
  }

  /// Formats expiry status as a user-friendly badge text.
  static String formatExpiryStatus(DateTime expiryDate) {
    final months = monthsLeft(expiryDate);
    if (isExpired(expiryDate)) {
      return 'Expired';
    } else if (months == 0) {
      return 'Expiring this month';
    } else if (months == 1) {
      return '1 month left';
    } else {
      return '$months months left';
    }
  }
}
