/// Maps Spring Boot `AuditLogResponse` (`GET /api/v1/admin/audit-logs`).
class AuditLogModel {
  final String id;
  final String? adminId;
  final String action;
  final String entityType;
  final String? entityId;
  final String? details;
  final DateTime? createdAt;

  const AuditLogModel({
    required this.id,
    this.adminId,
    required this.action,
    required this.entityType,
    this.entityId,
    this.details,
    this.createdAt,
  });

  factory AuditLogModel.fromJson(Map<String, dynamic> json) {
    return AuditLogModel(
      id: json['id']?.toString() ?? '',
      adminId: json['adminId']?.toString(),
      action: json['action']?.toString() ?? '',
      entityType: json['entityType']?.toString() ?? '',
      entityId: json['entityId']?.toString(),
      details: json['details']?.toString(),
      createdAt: json['createdAt'] != null
          ? DateTime.tryParse(json['createdAt'].toString())
          : null,
    );
  }
}
