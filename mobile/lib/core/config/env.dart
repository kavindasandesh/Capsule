/// Environment configuration for the Capsule application.
class Env {
  Env._();

  /// Base URL for backend APIs.
  /// Default: Android emulator to host PC (`http://10.0.2.2:8080/api/v1`).
  /// Real phone uses `--dart-define=BASE_URL=http://<PC-IP>:8080/api/v1`.
  static const String baseUrl = String.fromEnvironment(
    'BASE_URL',
    defaultValue: 'http://10.0.2.2:8080/api/v1',
  );

  /// Toggle for whether the application should use mock repository implementations.
  static const bool useMockApi = bool.fromEnvironment(
    'USE_MOCK_API',
    defaultValue: true,
  );

  /// Toggle for demo shortcuts (e.g. simulate approval, switch view).
  static const bool demoMode = bool.fromEnvironment(
    'DEMO_MODE',
    defaultValue: true,
  );

  /// App details
  static const String appName = 'CAPSULE';
  static const String appVersion = '1.0.0';

  /// Business rules constants
  static const int minShelfLifeMonths = 6;
  static const int prescriptionValidityDays = 30;
  static const int maxImageBytes = 5 * 1024 * 1024; // 5 MB

  /// Network timeout configurations
  static const Duration connectTimeout = Duration(seconds: 15);
  static const Duration receiveTimeout = Duration(seconds: 15);
}
