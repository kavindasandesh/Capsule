import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:image_picker/image_picker.dart';
import '../../core/theme/app_colors.dart';
import '../../core/utils/validators.dart';

/// A locally picked image that already passed type/size validation.
@immutable
class PickedImage {
  final String path;
  final String name;
  final int sizeBytes;

  const PickedImage({
    required this.path,
    required this.name,
    required this.sizeBytes,
  });

  /// Human readable size, e.g. "820 KB" or "1.2 MB".
  String get sizeLabel {
    const mb = 1024 * 1024;
    if (sizeBytes < mb) return '${(sizeBytes / 1024).ceil()} KB';
    return '${(sizeBytes / mb).toStringAsFixed(1)} MB';
  }

  /// Text shown under the tile title, e.g. "nic_front.jpg · 1.2 MB".
  String get displayLabel => '$name · $sizeLabel';
}

/// Lets the user take a photo or choose one from the gallery, then validates it
/// (JPEG/PNG only, max 5 MB). Shows a SnackBar and returns null if the image is
/// rejected, the user cancels, or the camera/gallery cannot be opened.
Future<PickedImage?> pickValidatedImage(
  BuildContext context, {
  ImagePicker? picker,
}) async {
  final source = await showModalBottomSheet<ImageSource>(
    context: context,
    backgroundColor: Colors.white,
    shape: const RoundedRectangleBorder(
      borderRadius: BorderRadius.vertical(top: Radius.circular(20)),
    ),
    builder: (sheetContext) => SafeArea(
      child: Padding(
        padding: const EdgeInsets.symmetric(vertical: 8),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            _SourceOption(
              icon: Icons.photo_camera_outlined,
              label: 'Take a photo',
              onTap: () => Navigator.pop(sheetContext, ImageSource.camera),
            ),
            _SourceOption(
              icon: Icons.photo_library_outlined,
              label: 'Choose from gallery',
              onTap: () => Navigator.pop(sheetContext, ImageSource.gallery),
            ),
          ],
        ),
      ),
    ),
  );

  if (source == null || !context.mounted) return null;
  final messenger = ScaffoldMessenger.of(context);

  void showError(String message) {
    messenger.showSnackBar(
      SnackBar(content: Text(message), backgroundColor: AppColors.capsuleRed),
    );
  }

  try {
    final file = await (picker ?? ImagePicker()).pickImage(
      source: source,
      requestFullMetadata: false,
    );
    if (file == null) return null; // User cancelled.

    final sizeBytes = await file.length();
    final error = Validators.validateImageFile(
      fileName: file.name,
      sizeBytes: sizeBytes,
      mimeType: file.mimeType,
    );
    if (error != null) {
      showError(error);
      return null;
    }
    return PickedImage(path: file.path, name: file.name, sizeBytes: sizeBytes);
  } on PlatformException catch (e) {
    if (kDebugMode) debugPrint('Image picker failed: ${e.code}');
    showError(
      source == ImageSource.camera
          ? 'Could not open the camera. Please allow camera access or choose from the gallery.'
          : 'Could not open the gallery. Please allow photo access and try again.',
    );
    return null;
  }
}

/// Small rounded thumbnail for a local image, falling back to [fallback]
/// when the file cannot be shown (e.g. on web or if the file was removed).
class LocalImageThumbnail extends StatelessWidget {
  final String? path;
  final double size;
  final BorderRadius borderRadius;
  final Widget fallback;

  const LocalImageThumbnail({
    super.key,
    required this.path,
    required this.size,
    required this.borderRadius,
    required this.fallback,
  });

  @override
  Widget build(BuildContext context) {
    final localPath = path;
    if (kIsWeb || localPath == null || localPath.isEmpty) return fallback;
    return ClipRRect(
      borderRadius: borderRadius,
      child: Image.file(
        File(localPath),
        width: size,
        height: size,
        fit: BoxFit.cover,
        cacheWidth: (size * 3).round(), // Keep memory low for thumbnails.
        errorBuilder: (context, error, stackTrace) => fallback,
      ),
    );
  }
}

/// Reusable Upload Tile supporting dashed empty state and verified attached state.
class UploadTile extends StatelessWidget {
  final String title;
  final String subtitle;

  /// Text shown when a file is attached (e.g. "nic_front.jpg · 1.2 MB").
  final String? fileName;

  /// Local path of the attached image, used to show a thumbnail.
  final String? filePath;
  final VoidCallback onTap;
  final VoidCallback? onRemove;
  final bool allowTapWhenUploaded;

  const UploadTile({
    super.key,
    required this.title,
    this.subtitle = 'Tap to take or upload a clear photo',
    this.fileName,
    this.filePath,
    required this.onTap,
    this.onRemove,
    this.allowTapWhenUploaded = false,
  });

  @override
  Widget build(BuildContext context) {
    final isUploaded = fileName != null && fileName!.isNotEmpty;

    final statusIcon = Container(
      width: 44,
      height: 44,
      decoration: BoxDecoration(
        color: isUploaded
            ? AppColors.successLight
            : AppColors.surfaceSecondaryLight,
        shape: BoxShape.circle,
      ),
      child: Center(
        child: Icon(
          isUploaded ? Icons.check : Icons.file_upload_outlined,
          color: isUploaded ? AppColors.success : AppColors.primary,
          size: 22,
        ),
      ),
    );

    return Material(
      color: Colors.transparent,
      child: InkWell(
        onTap: (isUploaded && !allowTapWhenUploaded) ? null : onTap,
        borderRadius: BorderRadius.circular(16),
        child: Container(
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 16),
          decoration: BoxDecoration(
            color: isUploaded
                ? AppColors.surfaceLight
                : AppColors.surfaceSecondaryLight.withValues(alpha: 0.35),
            borderRadius: BorderRadius.circular(16),
            border: Border.all(
              color: isUploaded
                  ? AppColors.primary
                  : AppColors.primary.withValues(alpha: 0.5),
              width: isUploaded ? 1.5 : 1.2,
            ),
          ),
          child: Row(
            children: [
              if (isUploaded)
                LocalImageThumbnail(
                  path: filePath,
                  size: 44,
                  borderRadius: BorderRadius.circular(22),
                  fallback: statusIcon,
                )
              else
                statusIcon,
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      title,
                      style: const TextStyle(
                        fontFamily: 'PlusJakartaSans',
                        fontSize: 14,
                        fontWeight: FontWeight.w700,
                        color: AppColors.textPrimaryLight,
                      ),
                    ),
                    const SizedBox(height: 3),
                    Text(
                      isUploaded ? fileName! : subtitle,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: const TextStyle(
                        fontFamily: 'PlusJakartaSans',
                        fontSize: 12,
                        color: AppColors.textSecondaryLight,
                      ),
                    ),
                  ],
                ),
              ),
              if (isUploaded && onRemove != null)
                IconButton(
                  icon: const Icon(Icons.close, size: 20, color: AppColors.textSecondaryLight),
                  tooltip: 'Remove photo',
                  onPressed: onRemove,
                ),
            ],
          ),
        ),
      ),
    );
  }
}

class _SourceOption extends StatelessWidget {
  final IconData icon;
  final String label;
  final VoidCallback onTap;

  const _SourceOption({
    required this.icon,
    required this.label,
    required this.onTap,
  });

  @override
  Widget build(BuildContext context) {
    return ListTile(
      leading: Icon(icon, color: AppColors.primary),
      title: Text(
        label,
        style: const TextStyle(
          fontFamily: 'PlusJakartaSans',
          fontSize: 14,
          fontWeight: FontWeight.w600,
          color: AppColors.textPrimaryLight,
        ),
      ),
      onTap: onTap,
    );
  }
}
