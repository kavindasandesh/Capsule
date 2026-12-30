import 'package:dio/dio.dart';
import '../config/env.dart';
import '../storage/web_token_storage.dart';

/// Attaches the JWT Bearer header and performs single-flight token refresh once on 401.
class AuthInterceptor extends Interceptor {
  final WebTokenStorage _storage;
  void Function()? onSessionExpired;

  Future<String?>? _refreshInFlight;

  AuthInterceptor({
    WebTokenStorage? storage,
    this.onSessionExpired,
  }) : _storage = storage ?? WebTokenStorage.instance;

  static bool _isPublicAuthPath(String path) {
    return path.endsWith('/auth/login') ||
        path.endsWith('/auth/refresh') ||
        path.endsWith('/auth/logout');
  }

  @override
  Future<void> onRequest(
    RequestOptions options,
    RequestInterceptorHandler handler,
  ) async {
    if (!_isPublicAuthPath(options.path)) {
      final token = await _storage.getAccessToken();
      if (token != null && token.isNotEmpty) {
        options.headers['Authorization'] = 'Bearer $token';
      }
    }
    options.headers.putIfAbsent('Accept', () => 'application/json');
    super.onRequest(options, handler);
  }

  @override
  Future<void> onError(
    DioException err,
    ErrorInterceptorHandler handler,
  ) async {
    final statusCode = err.response?.statusCode;
    final req = err.requestOptions;
    final alreadyRetried = req.extra['_retried'] == true;

    if (statusCode == 401 && !alreadyRetried && !_isPublicAuthPath(req.path)) {
      final newAccess = await _refreshAccessToken();
      if (newAccess != null && newAccess.isNotEmpty) {
        try {
          final retryDio = Dio(
            BaseOptions(
              baseUrl: req.baseUrl.isNotEmpty ? req.baseUrl : Env.baseUrl,
              connectTimeout: Env.connectTimeout,
              receiveTimeout: Env.receiveTimeout,
            ),
          );
          final headers = Map<String, dynamic>.from(req.headers);
          headers['Authorization'] = 'Bearer $newAccess';
          final response = await retryDio.request<dynamic>(
            req.path,
            data: req.data,
            queryParameters: req.queryParameters,
            options: Options(
              method: req.method,
              headers: headers,
              responseType: req.responseType,
              contentType: req.contentType,
              extra: {...req.extra, '_retried': true},
            ),
          );
          return handler.resolve(response);
        } on DioException catch (retryErr) {
          return handler.next(retryErr);
        }
      } else {
        await _storage.clearAll();
        onSessionExpired?.call();
      }
    }

    super.onError(err, handler);
  }

  Future<String?> _refreshAccessToken() {
    _refreshInFlight ??= _doRefresh().whenComplete(() {
      _refreshInFlight = null;
    });
    return _refreshInFlight!;
  }

  Future<String?> _doRefresh() async {
    try {
      final refreshToken = await _storage.getRefreshToken();
      if (refreshToken == null || refreshToken.isEmpty) return null;

      final plainDio = Dio(
        BaseOptions(
          baseUrl: Env.baseUrl,
          connectTimeout: Env.connectTimeout,
          receiveTimeout: Env.receiveTimeout,
          headers: const {'Accept': 'application/json'},
        ),
      );
      final res = await plainDio.post<dynamic>(
        '/auth/refresh',
        data: {'refreshToken': refreshToken},
      );
      final data = res.data;
      if (data is Map<String, dynamic>) {
        final access = data['accessToken']?.toString();
        final refresh = data['refreshToken']?.toString() ?? refreshToken;
        if (access != null && access.isNotEmpty) {
          await _storage.saveTokens(accessToken: access, refreshToken: refresh);
          return access;
        }
      }
      return null;
    } catch (_) {
      return null;
    }
  }
}
