import 'dart:math' as math;
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import '../../core/network/dio_client.dart';
import '../../core/theme/app_colors.dart';
import 'pdf_web_helper_stub.dart'
    if (dart.library.js_interop) 'pdf_web_helper_web.dart' as pdf_helper;

class _DownloadedFile {
  final Uint8List bytes;
  final String contentType;
  final String? filename;

  const _DownloadedFile({
    required this.bytes,
    required this.contentType,
    this.filename,
  });
}

/// Fetches an encrypted file from `GET /api/v1/files/{fileId}` using Dio + Bearer JWT
/// (automatically recording an audit log entry on the server) and displays it with
/// zoom & rotate controls.
class AuthenticatedFileViewer extends StatefulWidget {
  final String fileId;
  final String? label;
  final double height;

  const AuthenticatedFileViewer({
    super.key,
    required this.fileId,
    this.label,
    this.height = 300,
  });

  @override
  State<AuthenticatedFileViewer> createState() =>
      _AuthenticatedFileViewerState();
}

class _AuthenticatedFileViewerState extends State<AuthenticatedFileViewer> {
  late Future<_DownloadedFile> _future;
  int _quarterTurns = 0;
  final TransformationController _transformController =
      TransformationController();

  @override
  void initState() {
    super.initState();
    _future = _download(widget.fileId);
  }

  @override
  void didUpdateWidget(covariant AuthenticatedFileViewer oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.fileId != widget.fileId) {
      _quarterTurns = 0;
      _transformController.value = Matrix4.identity();
      _future = _download(widget.fileId);
    }
  }

  @override
  void dispose() {
    _transformController.dispose();
    super.dispose();
  }

  Future<_DownloadedFile> _download(String id) async {
    final res = await DioClient.instance.dio.get<List<int>>(
      '/files/$id',
      options: Options(
        responseType: ResponseType.bytes,
        headers: const {'Accept': '*/*'},
      ),
    );
    final bytes = Uint8List.fromList(res.data ?? const []);
    final contentType =
        res.headers.value('content-type') ?? 'application/octet-stream';
    final disposition = res.headers.value('content-disposition');
    String? filename;
    if (disposition != null) {
      final match = RegExp(r'filename="?([^";]+)"?').firstMatch(disposition);
      filename = match?.group(1);
    }
    return _DownloadedFile(
      bytes: bytes,
      contentType: contentType,
      filename: filename,
    );
  }

  void _zoom(double factor) {
    final current = _transformController.value;
    final nextScale = (current.getMaxScaleOnAxis() * factor).clamp(0.5, 5.0);
    _transformController.value = Matrix4.diagonal3Values(nextScale, nextScale, 1.0);
  }

  void _resetView() {
    setState(() => _quarterTurns = 0);
    _transformController.value = Matrix4.identity();
  }

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: BoxDecoration(
        color: const Color(0xFFF8FBFC),
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: AppColors.border),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
            decoration: const BoxDecoration(
              color: Colors.white,
              borderRadius: BorderRadius.vertical(top: Radius.circular(12)),
              border: Border(bottom: BorderSide(color: AppColors.border)),
            ),
            child: Row(
              children: [
                const Icon(Icons.verified_user_outlined,
                    size: 16, color: AppColors.primary),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    widget.label ?? 'Document (${widget.fileId.substring(0, math.min(8, widget.fileId.length))})',
                    style: const TextStyle(
                      fontSize: 12,
                      fontWeight: FontWeight.w600,
                      color: AppColors.textPrimary,
                    ),
                    overflow: TextOverflow.ellipsis,
                  ),
                ),
                IconButton(
                  tooltip: 'Zoom in',
                  icon: const Icon(Icons.zoom_in, size: 18),
                  visualDensity: VisualDensity.compact,
                  onPressed: () => _zoom(1.35),
                ),
                IconButton(
                  tooltip: 'Zoom out',
                  icon: const Icon(Icons.zoom_out, size: 18),
                  visualDensity: VisualDensity.compact,
                  onPressed: () => _zoom(0.75),
                ),
                IconButton(
                  tooltip: 'Rotate 90°',
                  icon: const Icon(Icons.rotate_right, size: 18),
                  visualDensity: VisualDensity.compact,
                  onPressed: () =>
                      setState(() => _quarterTurns = (_quarterTurns + 1) % 4),
                ),
                IconButton(
                  tooltip: 'Reset view',
                  icon: const Icon(Icons.restart_alt, size: 18),
                  visualDensity: VisualDensity.compact,
                  onPressed: _resetView,
                ),
              ],
            ),
          ),
          SizedBox(
            height: widget.height,
            child: FutureBuilder<_DownloadedFile>(
              future: _future,
              builder: (context, snapshot) {
                if (snapshot.connectionState == ConnectionState.waiting) {
                  return const Center(child: CircularProgressIndicator());
                }
                if (snapshot.hasError || !snapshot.hasData) {
                  return Center(
                    child: Padding(
                      padding: const EdgeInsets.all(16),
                      child: Column(
                        mainAxisSize: MainAxisSize.min,
                        children: [
                          const Icon(Icons.broken_image_outlined,
                              size: 36, color: AppColors.error),
                          const SizedBox(height: 8),
                          Text(
                            'Failed to load file: ${snapshot.error ?? 'Unknown error'}',
                            textAlign: TextAlign.center,
                            style: const TextStyle(
                              fontSize: 12,
                              color: AppColors.textSecondary,
                            ),
                          ),
                        ],
                      ),
                    ),
                  );
                }
                final file = snapshot.data!;
                if (file.contentType.toLowerCase().contains('pdf')) {
                  final filename = file.filename ?? 'document.pdf';
                  return Center(
                    child: Column(
                      mainAxisSize: MainAxisSize.min,
                      children: [
                        const Icon(Icons.picture_as_pdf,
                            size: 48, color: AppColors.capsuleRed),
                        const SizedBox(height: 8),
                        Text(
                          filename,
                          style: const TextStyle(fontWeight: FontWeight.w700),
                        ),
                        const SizedBox(height: 4),
                        Text(
                          '${(file.bytes.length / 1024).toStringAsFixed(1)} KB · Encrypted PDF verified & decrypted',
                          style: const TextStyle(
                            fontSize: 12,
                            color: AppColors.textSecondary,
                          ),
                        ),
                        const SizedBox(height: 14),
                        Wrap(
                          spacing: 10,
                          runSpacing: 8,
                          alignment: WrapAlignment.center,
                          children: [
                            OutlinedButton.icon(
                              onPressed: () {
                                final opened = pdf_helper.openPdfInNewTab(
                                  file.bytes,
                                  file.contentType,
                                );
                                if (!opened && context.mounted) {
                                  ScaffoldMessenger.of(context).showSnackBar(
                                    const SnackBar(
                                      content: Text(
                                          'PDF preview is only supported in web browsers.'),
                                    ),
                                  );
                                }
                              },
                              icon: const Icon(Icons.open_in_new, size: 16),
                              label: const Text('Open PDF'),
                            ),
                            ElevatedButton.icon(
                              onPressed: () {
                                final saved = pdf_helper.downloadPdfFile(
                                  file.bytes,
                                  filename,
                                  file.contentType,
                                );
                                if (!saved && context.mounted) {
                                  ScaffoldMessenger.of(context).showSnackBar(
                                    const SnackBar(
                                      content: Text(
                                          'PDF download is only supported in web browsers.'),
                                    ),
                                  );
                                }
                              },
                              icon: const Icon(Icons.download, size: 16),
                              label: const Text('Download PDF'),
                            ),
                          ],
                        ),
                      ],
                    ),
                  );
                }

                return ClipRRect(
                  borderRadius:
                      const BorderRadius.vertical(bottom: Radius.circular(12)),
                  child: InteractiveViewer(
                    transformationController: _transformController,
                    minScale: 0.5,
                    maxScale: 5.0,
                    child: Center(
                      child: RotatedBox(
                        quarterTurns: _quarterTurns,
                        child: Image.memory(
                          file.bytes,
                          fit: BoxFit.contain,
                          errorBuilder: (_, _, _) => const Icon(
                            Icons.image_not_supported_outlined,
                            size: 40,
                            color: AppColors.textSecondary,
                          ),
                        ),
                      ),
                    ),
                  ),
                );
              },
            ),
          ),
        ],
      ),
    );
  }
}
