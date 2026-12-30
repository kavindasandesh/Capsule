import 'package:flutter/material.dart';
import '../../core/theme/app_colors.dart';
import '../../data/models/paged_result.dart';

/// Standard footer bar for paginated admin tables.
class PaginationBar<T> extends StatelessWidget {
  final PagedResult<T> pageData;
  final void Function(int nextPage) onPageChanged;

  const PaginationBar({
    super.key,
    required this.pageData,
    required this.onPageChanged,
  });

  @override
  Widget build(BuildContext context) {
    final totalPages = pageData.totalPages == 0 ? 1 : pageData.totalPages;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
      decoration: const BoxDecoration(
        color: Colors.white,
        border: Border(top: BorderSide(color: AppColors.border)),
        borderRadius: BorderRadius.vertical(bottom: Radius.circular(14)),
      ),
      child: Row(
        mainAxisAlignment: MainAxisAlignment.spaceBetween,
        children: [
          Text(
            'Showing ${pageData.content.length} of ${pageData.totalElements} records · Page ${pageData.page + 1} of $totalPages',
            style: const TextStyle(
              fontSize: 12,
              color: AppColors.textSecondary,
            ),
          ),
          Row(
            children: [
              OutlinedButton.icon(
                onPressed:
                    pageData.first ? null : () => onPageChanged(pageData.page - 1),
                icon: const Icon(Icons.chevron_left, size: 18),
                label: const Text('Previous'),
              ),
              const SizedBox(width: 8),
              OutlinedButton.icon(
                onPressed:
                    pageData.last ? null : () => onPageChanged(pageData.page + 1),
                icon: const Icon(Icons.chevron_right, size: 18),
                label: const Text('Next'),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
