import 'dart:async';

import 'package:dio/dio.dart';
import '../config/env.dart';
import '../storage/secure_token_storage.dart';

/// Interceptor that attaches the JWT Bearer token and transparently refreshes
/// expired access tokens once on HTTP 401 before retrying the failed request.
class AuthInterceptor extends Interceptor {
  final SecureTokenStorage _tokenStorage;
  void Function()? onSessionExpired;

  // Single-flight refresh guard so concurrent 401s share one refresh call.
  Future<String?>? _refreshInFlight;

  AuthInterceptor({
    SecureTokenStorage? tokenStorage,
    this.onSessionExpired,
  }) : _tokenStorage = tokenStorage ?? SecureTokenStorage.instance;

  static bool _isPublicAuthPath(String path) {
    return path.endsWith('/auth/login') ||
        path.endsWith('/auth/register') ||
        path.endsWith('/auth/refresh') ||
        path.endsWith('/auth/logout');
  }

  @override
  Future<void> onRequest(
    RequestOptions options,
    RequestInterceptorHandler handler,
  ) async {
    if (!_isPublicAuthPath(options.path)) {
      final token = await _tokenStorage.getAccessToken();
      if (token != null && token.isNotEmpty) {
        options.headers['Authorization'] = 'Bearer $token';
      }
    }
    options.headers.putIfAbsent('Accept', () => 'application/json');
    // Do NOT hard-code Content-Type: application/json here as it breaks multipart uploads.
    super.onRequest(options, handler);
  }

  @override
  Future<void> onError(
    DioException err,
    ErrorInterceptorHandler handler,
  ) async {
    final statusCode = err.response?.statusCode;
    final requestOptions = err.requestOptions;
    final alreadyRetried = requestOptions.extra['_retried'] == true;

    if (statusCode == 401 &&
        !alreadyRetried &&
        !_isPublicAuthPath(requestOptions.path)) {
      // Do not retry finalized multipart FormData bodies — Dio throws StateError.
      if (requestOptions.data is FormData) {
        return handler.next(err);
      }

      // Guard against staggered 401s: if another request already refreshed the
      // token after this request was sent, reuse the newer stored token instead
      // of triggering a second refresh-token rotation.
      final sentAuth = requestOptions.headers['Authorization']?.toString();
      final currentStored = await _tokenStorage.getAccessToken();
      final String? tokenToUse;
      if (currentStored != null &&
          currentStored.isNotEmpty &&
          sentAuth != 'Bearer $currentStored') {
        tokenToUse = currentStored;
      } else {
        tokenToUse = await _refreshAccessToken();
      }

      if (tokenToUse != null && tokenToUse.isNotEmpty) {
        final retryDio = Dio(
          BaseOptions(
            baseUrl: requestOptions.baseUrl.isNotEmpty
                ? requestOptions.baseUrl
                : Env.baseUrl,
            connectTimeout: Env.connectTimeout,
            receiveTimeout: Env.receiveTimeout,
          ),
        );
        try {
          final headers = Map<String, dynamic>.from(requestOptions.headers);
          headers['Authorization'] = 'Bearer $tokenToUse';
          final response = await retryDio.request<dynamic>(
            requestOptions.path,
            data: requestOptions.data,
            queryParameters: requestOptions.queryParameters,
            options: Options(
              method: requestOptions.method,
              headers: headers,
              responseType: requestOptions.responseType,
              contentType: requestOptions.contentType,
              extra: {...requestOptions.extra, '_retried': true},
            ),
          );
          return handler.resolve(response);
        } on DioException catch (retryErr) {
          return handler.next(retryErr);
        } finally {
          retryDio.close(force: false);
        }
      } else {
        await _tokenStorage.clearAll();
        onSessionExpired?.call();
      }
    }

    super.onError(err, handler);
  }

  Future<String?> _refreshAccessToken() {
    _refreshInFlight ??= _performRefresh().whenComplete(() {
      _refreshInFlight = null;
    });
    return _refreshInFlight!;
  }

  Future<String?> _performRefresh() async {
    final plainDio = Dio(
      BaseOptions(
        baseUrl: Env.baseUrl,
        connectTimeout: Env.connectTimeout,
        receiveTimeout: Env.receiveTimeout,
        headers: const {'Accept': 'application/json'},
      ),
    );
    try {
      final refreshToken = await _tokenStorage.getRefreshToken();
      if (refreshToken == null || refreshToken.isEmpty) return null;

      final response = await plainDio.post<dynamic>(
        '/auth/refresh',
        data: {'refreshToken': refreshToken},
      );
      final data = response.data;
      if (data is Map<String, dynamic>) {
        final newAccess = (data['accessToken'] ?? data['token'])?.toString();
        final newRefresh = data['refreshToken']?.toString() ?? refreshToken;
        if (newAccess != null && newAccess.isNotEmpty) {
          await _tokenStorage.saveTokens(
            accessToken: newAccess,
            refreshToken: newRefresh,
          );
          return newAccess;
        }
      }
      return null;
    } catch (_) {
      return null;
    } finally {
      plainDio.close(force: false);
    }
  }
}
