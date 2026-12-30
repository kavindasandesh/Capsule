import 'package:flutter/material.dart';
import '../../core/theme/app_colors.dart';
import '../../data/models/ocr_result_model.dart';
import 'status_badge.dart';

/// Displays an advisory side-by-side OCR verification summary inside Admin Web review dialogs.
class OcrAdvisoryPanel extends StatelessWidget {
  final OcrResultModel? ocrResult;

  const OcrAdvisoryPanel({super.key, this.ocrResult});

  static StatusBadge badgeFor(OcrResultModel? ocr) {
    if (ocr == null) {
      return const StatusBadge(
        label: 'NO OCR',
        fg: AppColors.textSecondary,
        bg: AppColors.surfaceMuted,
      );
    }
    return switch (ocr.verdict.toUpperCase()) {
      'PASS' => const StatusBadge(
          label: 'OCR PASS',
          fg: AppColors.success,
          bg: AppColors.successLight,
        ),
      'FAIL' => const StatusBadge(
          label: 'OCR FAIL',
          fg: AppColors.error,
          bg: AppColors.errorLight,
        ),
      _ => StatusBadge(
          label: ocr.ocrAvailable ? 'OCR WARN' : 'MANUAL REVIEW',
          fg: AppColors.warning,
          bg: AppColors.warningLight,
        ),
    };
  }

  String _formatFieldName(String raw) {
    return raw
        .split('_')
        .where((s) => s.isNotEmpty)
        .map((s) => s[0].toUpperCase() + s.substring(1))
        .join(' ');
  }

  @override
  Widget build(BuildContext context) {
    final ocr = ocrResult;
    if (ocr == null) {
      return Container(
        margin: const EdgeInsets.only(top: 12),
        padding: const EdgeInsets.all(12),
        decoration: BoxDecoration(
          color: AppColors.surfaceMuted,
          borderRadius: BorderRadius.circular(10),
          border: Border.all(color: AppColors.border),
        ),
        child: const Row(
          children: [
            Icon(Icons.document_scanner_outlined,
                size: 18, color: AppColors.textSecondary),
            SizedBox(width: 8),
            Expanded(
              child: Text(
                'No automated OCR check recorded for this submission. Proceed with manual review.',
                style: TextStyle(fontSize: 12, color: AppColors.textSecondary),
              ),
            ),
          ],
        ),
      );
    }

    final borderColor = switch (ocr.verdict.toUpperCase()) {
      'PASS' => AppColors.success.withValues(alpha: 0.35),
      'FAIL' => AppColors.error.withValues(alpha: 0.35),
      _ => AppColors.warning.withValues(alpha: 0.4),
    };

    return Container(
      margin: const EdgeInsets.only(top: 14),
      padding: const EdgeInsets.all(14),
      decoration: BoxDecoration(
        color: AppColors.surface,
        borderRadius: BorderRadius.circular(12),
        border: Border.all(color: borderColor, width: 1.2),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              const Icon(Icons.document_scanner_outlined,
                  size: 18, color: AppColors.primary),
              const SizedBox(width: 8),
              const Expanded(
                child: Text(
                  'OCR Advisory Verification',
                  style: TextStyle(
                    fontSize: 13,
                    fontWeight: FontWeight.w800,
                    color: AppColors.textPrimary,
                  ),
                ),
              ),
              badgeFor(ocr),
              if (ocr.ocrAvailable) ...[
                const SizedBox(width: 8),
                Text(
                  '${(ocr.confidence * 100).round()}% · ${ocr.processingTimeMs} ms',
                  style: const TextStyle(
                    fontSize: 11,
                    fontWeight: FontWeight.w600,
                    color: AppColors.textSecondary,
                  ),
                ),
              ],
            ],
          ),
          const SizedBox(height: 8),
          Container(
            padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
            decoration: BoxDecoration(
              color: AppColors.surfaceMuted,
              borderRadius: BorderRadius.circular(8),
            ),
            child: Text(
              ocr.advisoryNotice,
              style: const TextStyle(
                fontSize: 11,
                fontWeight: FontWeight.w600,
                color: AppColors.textSecondary,
              ),
            ),
          ),
          if (ocr.warnings.isNotEmpty) ...[
            const SizedBox(height: 8),
            ...ocr.warnings.map(
              (w) => Padding(
                padding: const EdgeInsets.only(bottom: 4),
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    const Icon(Icons.warning_amber_rounded,
                        size: 15, color: AppColors.warning),
                    const SizedBox(width: 6),
                    Expanded(
                      child: Text(
                        w,
                        style: const TextStyle(
                            fontSize: 11, color: AppColors.warning),
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ],
          if (ocr.reasons.isNotEmpty) ...[
            const SizedBox(height: 6),
            ...ocr.reasons.map(
              (r) => Padding(
                padding: const EdgeInsets.only(bottom: 3),
                child: Text(
                  '• $r',
                  style: const TextStyle(
                      fontSize: 12, color: AppColors.textPrimary),
                ),
              ),
            ),
          ],
          if (ocr.fields.isNotEmpty) ...[
            const SizedBox(height: 10),
            Container(
              decoration: BoxDecoration(
                border: Border.all(color: AppColors.border),
                borderRadius: BorderRadius.circular(8),
              ),
              child: Column(
                children: [
                  Container(
                    padding:
                        const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
                    color: AppColors.surfaceMuted,
                    child: const Row(
                      children: [
                        Expanded(
                          flex: 2,
                          child: Text('FIELD',
                              style: TextStyle(
                                  fontSize: 10, fontWeight: FontWeight.w800)),
                        ),
                        Expanded(
                          flex: 3,
                          child: Text('ENTERED',
                              style: TextStyle(
                                  fontSize: 10, fontWeight: FontWeight.w800)),
                        ),
                        Expanded(
                          flex: 3,
                          child: Text('FOUND BY OCR',
                              style: TextStyle(
                                  fontSize: 10, fontWeight: FontWeight.w800)),
                        ),
                        SizedBox(
                          width: 64,
                          child: Text('SCORE',
                              textAlign: TextAlign.right,
                              style: TextStyle(
                                  fontSize: 10, fontWeight: FontWeight.w800)),
                        ),
                      ],
                    ),
                  ),
                  ...ocr.fields.map((f) {
                    final color = switch (f.status.toUpperCase()) {
                      'MATCH' => AppColors.success,
                      'MISMATCH' => AppColors.error,
                      'PARTIAL' => AppColors.warning,
                      _ => AppColors.textSecondary,
                    };
                    final icon = switch (f.status.toUpperCase()) {
                      'MATCH' => Icons.check_circle_outline,
                      'MISMATCH' => Icons.cancel_outlined,
                      'PARTIAL' => Icons.info_outline,
                      _ => Icons.remove_circle_outline,
                    };
                    return Container(
                      padding: const EdgeInsets.symmetric(
                          horizontal: 10, vertical: 6),
                      decoration: const BoxDecoration(
                        border: Border(top: BorderSide(color: AppColors.border)),
                      ),
                      child: Row(
                        children: [
                          Expanded(
                            flex: 2,
                            child: Text(
                              _formatFieldName(f.field),
                              style: const TextStyle(
                                  fontSize: 11, fontWeight: FontWeight.w700),
                            ),
                          ),
                          Expanded(
                            flex: 3,
                            child: Text(
                              f.enteredValue ?? '-',
                              style: const TextStyle(fontSize: 11),
                              overflow: TextOverflow.ellipsis,
                            ),
                          ),
                          Expanded(
                            flex: 3,
                            child: Text(
                              f.foundValue ?? 'Not found',
                              style: TextStyle(
                                fontSize: 11,
                                color: f.foundValue != null
                                    ? AppColors.textPrimary
                                    : AppColors.textSecondary,
                                fontStyle: f.foundValue != null
                                    ? FontStyle.normal
                                    : FontStyle.italic,
                              ),
                              overflow: TextOverflow.ellipsis,
                            ),
                          ),
                          SizedBox(
                            width: 64,
                            child: Row(
                              mainAxisAlignment: MainAxisAlignment.end,
                              children: [
                                Icon(icon, size: 13, color: color),
                                const SizedBox(width: 3),
                                Text(
                                  '${(f.score * 100).round()}%',
                                  style: TextStyle(
                                    fontSize: 11,
                                    fontWeight: FontWeight.w700,
                                    color: color,
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    );
                  }),
                ],
              ),
            ),
          ],
        ],
      ),
    );
  }
}
