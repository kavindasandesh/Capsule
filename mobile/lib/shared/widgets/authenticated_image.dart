import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import '../../core/network/dio_client.dart';
import '../../core/theme/app_colors.dart';

/// Displays an image from either:
/// - a backend `StoredFile` UUID via authenticated `GET /api/v1/files/{id}` (Dio + Bearer JWT), or
/// - a standard `http://` / `https://` URL (used in mock mode).
class AuthenticatedImage extends StatefulWidget {
  final String source;
  final BoxFit fit;
  final Widget? placeholder;

  const AuthenticatedImage({
    super.key,
    required this.source,
    this.fit = BoxFit.cover,
    this.placeholder,
  });

  @override
  State<AuthenticatedImage> createState() => _AuthenticatedImageState();
}

class _AuthenticatedImageState extends State<AuthenticatedImage> {
  Future<Uint8List?>? _bytesFuture;

  @override
  void initState() {
    super.initState();
    _initLoad();
  }

  @override
  void didUpdateWidget(covariant AuthenticatedImage oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.source != widget.source) {
      _initLoad();
    }
  }

  void _initLoad() {
    if (DioClient.isUuid(widget.source)) {
      _bytesFuture = _fetchFileBytes(widget.source);
    } else {
      _bytesFuture = null;
    }
  }

  Future<Uint8List?> _fetchFileBytes(String fileId) async {
    try {
      final response = await DioClient.instance.dio.get<List<int>>(
        '/files/$fileId',
        options: Options(
          responseType: ResponseType.bytes,
          headers: const {'Accept': '*/*'},
        ),
      );
      final data = response.data;
      if (data == null || data.isEmpty) return null;
      return Uint8List.fromList(data);
    } catch (_) {
      return null;
    }
  }

  Widget _fallback() {
    return widget.placeholder ??
        const Center(
          child: Icon(
            Icons.description_outlined,
            size: 48,
            color: AppColors.primary,
          ),
        );
  }

  @override
  Widget build(BuildContext context) {
    if (widget.source.startsWith('http://') || widget.source.startsWith('https://')) {
      return Image.network(
        widget.source,
        fit: widget.fit,
        errorBuilder: (_, _, _) => _fallback(),
      );
    }

    if (_bytesFuture == null) {
      return _fallback();
    }

    return FutureBuilder<Uint8List?>(
      future: _bytesFuture,
      builder: (context, snapshot) {
        if (snapshot.connectionState == ConnectionState.waiting) {
          return const Center(
            child: SizedBox(
              width: 24,
              height: 24,
              child: CircularProgressIndicator(strokeWidth: 2),
            ),
          );
        }
        final bytes = snapshot.data;
        if (bytes == null || bytes.isEmpty) {
          return _fallback();
        }
        return Image.memory(
          bytes,
          fit: widget.fit,
          errorBuilder: (_, _, _) => _fallback(),
        );
      },
    );
  }
}
