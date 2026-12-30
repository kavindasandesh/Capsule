/// Generic paginated result parsing both Spring Boot `PageResponse<T>`
/// (`pageNumber`/`pageSize`) and raw Spring `Page<T>` (`number`/`size`).
class PagedResult<T> {
  final List<T> content;
  final int page;
  final int size;
  final int totalElements;
  final int totalPages;
  final bool first;
  final bool last;

  const PagedResult({
    required this.content,
    required this.page,
    required this.size,
    required this.totalElements,
    required this.totalPages,
    required this.first,
    required this.last,
  });

  factory PagedResult.empty() => const PagedResult(
        content: [],
        page: 0,
        size: 20,
        totalElements: 0,
        totalPages: 0,
        first: true,
        last: true,
      );

  factory PagedResult.fromJson(
    dynamic json,
    T Function(Map<String, dynamic>) itemFromJson,
  ) {
    if (json is List) {
      final list = json
          .whereType<Map<String, dynamic>>()
          .map(itemFromJson)
          .toList();
      return PagedResult(
        content: list,
        page: 0,
        size: list.length,
        totalElements: list.length,
        totalPages: list.isEmpty ? 0 : 1,
        first: true,
        last: true,
      );
    }
    if (json is Map<String, dynamic>) {
      final raw = (json['content'] as List<dynamic>? ?? const []);
      final items = raw
          .whereType<Map<String, dynamic>>()
          .map(itemFromJson)
          .toList();
      final pageNum =
          int.tryParse((json['pageNumber'] ?? json['number'] ?? 0).toString()) ?? 0;
      final pageSize =
          int.tryParse((json['pageSize'] ?? json['size'] ?? 20).toString()) ?? 20;
      final total =
          int.tryParse((json['totalElements'] ?? items.length).toString()) ??
              items.length;
      final pages =
          int.tryParse((json['totalPages'] ?? 1).toString()) ?? 1;
      return PagedResult(
        content: items,
        page: pageNum,
        size: pageSize,
        totalElements: total,
        totalPages: pages,
        first: json['first'] as bool? ?? pageNum == 0,
        last: json['last'] as bool? ?? (pageNum + 1 >= pages),
      );
    }
    return PagedResult.empty();
  }
}
