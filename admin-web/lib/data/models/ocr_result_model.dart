/// Per-field comparison between user-entered value and OCR-extracted text.
class OcrFieldResultModel {
  final String field;
  final String? enteredValue;
  final String? foundValue;
  final double score;
  final bool match;
  final String status; // MATCH, PARTIAL, MISMATCH, NOT_FOUND, NOT_PROVIDED
  final String? note;

  const OcrFieldResultModel({
    required this.field,
    this.enteredValue,
    this.foundValue,
    this.score = 0.0,
    this.match = false,
    this.status = 'NOT_FOUND',
    this.note,
  });

  factory OcrFieldResultModel.fromJson(Map<String, dynamic> json) {
    return OcrFieldResultModel(
      field: json['field']?.toString() ?? '',
      enteredValue: json['enteredValue']?.toString(),
      foundValue: json['foundValue']?.toString(),
      score: double.tryParse(json['score']?.toString() ?? '') ?? 0.0,
      match: json['match'] as bool? ?? false,
      status: json['status']?.toString() ?? 'NOT_FOUND',
      note: json['note']?.toString(),
    );
  }
}

/// Maps Spring Boot `OcrResultResponse` (advisory OCR check; never stores raw OCR text).
class OcrResultModel {
  final String verdict; // PASS, WARN, FAIL
  final bool ocrAvailable;
  final double confidence;
  final String advisoryNotice;
  final List<OcrFieldResultModel> fields;
  final List<String> reasons;
  final List<String> warnings;
  final int processingTimeMs;
  final DateTime? createdAt;

  const OcrResultModel({
    required this.verdict,
    this.ocrAvailable = false,
    this.confidence = 0.0,
    this.advisoryNotice =
        'Automated OCR suggestion only. Final decision must be made by a human administrator.',
    this.fields = const [],
    this.reasons = const [],
    this.warnings = const [],
    this.processingTimeMs = 0,
    this.createdAt,
  });

  factory OcrResultModel.fromJson(Map<String, dynamic> json) {
    return OcrResultModel(
      verdict: (json['verdict']?.toString() ?? 'WARN').toUpperCase(),
      ocrAvailable: json['ocrAvailable'] as bool? ?? false,
      confidence: double.tryParse(json['confidence']?.toString() ?? '') ?? 0.0,
      advisoryNotice: json['advisoryNotice']?.toString() ??
          'Automated OCR suggestion only. Final decision must be made by a human administrator.',
      fields: (json['fields'] as List<dynamic>? ?? const [])
          .whereType<Map<String, dynamic>>()
          .map(OcrFieldResultModel.fromJson)
          .toList(),
      reasons: (json['reasons'] as List<dynamic>? ?? const [])
          .map((e) => e.toString())
          .toList(),
      warnings: (json['warnings'] as List<dynamic>? ?? const [])
          .map((e) => e.toString())
          .toList(),
      processingTimeMs:
          int.tryParse(json['processingTimeMs']?.toString() ?? '') ?? 0,
      createdAt: json['createdAt'] != null
          ? DateTime.tryParse(json['createdAt'].toString())
          : null,
    );
  }
}
