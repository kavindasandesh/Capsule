import 'package:dio/dio.dart';
import '../../core/network/api_error.dart';
import '../../core/network/dio_client.dart';
import '../models/notification_model.dart';
import 'notification_repository.dart';

/// Remote REST implementation of [NotificationRepository] backed by `/api/v1/notifications`.
class ApiNotificationRepository implements NotificationRepository {
  final Dio _dio;

  ApiNotificationRepository({Dio? dio}) : _dio = dio ?? DioClient.instance.dio;

  @override
  Future<List<NotificationModel>> getNotifications({bool unreadOnly = false}) async {
    try {
      final response = await _dio.get<dynamic>(
        '/notifications',
        queryParameters: {
          'unreadOnly': unreadOnly,
          'size': 50,
        },
      );
      final list = DioClient.extractList(response.data);
      return list
          .map((e) => NotificationModel.fromJson(e as Map<String, dynamic>))
          .toList();
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<void> markAsRead(String id) async {
    try {
      await _dio.post<dynamic>('/notifications/$id/read');
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }

  @override
  Future<void> markAllAsRead() async {
    try {
      await _dio.post<dynamic>('/notifications/read-all');
    } on DioException catch (e) {
      throw ApiError.fromDioException(e);
    }
  }
}
