/// Environment configuration for the CAPSULE Admin Web Panel.
///
/// Override at build/run time via `--dart-define`:
/// ```
/// flutter run -d chrome --web-port 5000 --dart-define=BASE_URL=http://localhost:8080/api/v1
/// ```
class Env {
  Env._();

  static const String baseUrl = String.fromEnvironment(
    'BASE_URL',
    defaultValue: 'http://localhost:8080/api/v1',
  );

  static const Duration connectTimeout = Duration(seconds: 15);
  static const Duration receiveTimeout = Duration(seconds: 20);
}
