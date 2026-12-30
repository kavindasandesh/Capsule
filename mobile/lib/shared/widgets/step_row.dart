import 'package:flutter/material.dart';
import '../../core/theme/app_colors.dart';

enum CapsuleStepState { completed, active, pending }

class StepItem {
  final String title;
  final String subtitle;
  final CapsuleStepState state;

  const StepItem({
    required this.title,
    required this.subtitle,
    required this.state,
  });
}

/// Vertical timeline stepper matching the prototype design in Image 3 & Image 2.
class StepRow extends StatelessWidget {
  final List<StepItem> steps;

  const StepRow({
    super.key,
    required this.steps,
  });

  @override
  Widget build(BuildContext context) {
    return Column(
      children: List.generate(steps.length, (index) {
        final step = steps[index];
        final isLast = index == steps.length - 1;

        Widget indicator;
        Color lineColor;

        switch (step.state) {
          case CapsuleStepState.completed:
            indicator = Container(
              width: 24,
              height: 24,
              decoration: const BoxDecoration(
                color: AppColors.success,
                shape: BoxShape.circle,
              ),
              child: const Icon(Icons.check, size: 15, color: Colors.white),
            );
            lineColor = AppColors.success;
            break;
          case CapsuleStepState.active:
            indicator = Container(
              width: 24,
              height: 24,
              decoration: BoxDecoration(
                color: Colors.white,
                shape: BoxShape.circle,
                border: Border.all(color: AppColors.primary, width: 2.5),
              ),
              child: Center(
                child: Container(
                  width: 10,
                  height: 10,
                  decoration: const BoxDecoration(
                    color: AppColors.primary,
                    shape: BoxShape.circle,
                  ),
                ),
              ),
            );
            lineColor = AppColors.borderLight;
            break;
          case CapsuleStepState.pending:
            indicator = Container(
              width: 24,
              height: 24,
              decoration: BoxDecoration(
                color: Colors.white,
                shape: BoxShape.circle,
                border: Border.all(color: AppColors.borderLight, width: 2),
              ),
            );
            lineColor = AppColors.borderLight;
            break;
        }

        return IntrinsicHeight(
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Column(
                children: [
                  indicator,
                  if (!isLast)
                    Expanded(
                      child: Container(
                        width: 2,
                        margin: const EdgeInsets.symmetric(vertical: 4),
                        color: lineColor,
                      ),
                    ),
                ],
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Padding(
                  padding: EdgeInsets.only(bottom: isLast ? 0 : 20),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        step.title,
                        style: TextStyle(
                          fontFamily: 'PlusJakartaSans',
                          fontSize: 14,
                          fontWeight: step.state == CapsuleStepState.pending
                              ? FontWeight.w500
                              : FontWeight.w700,
                          color: step.state == CapsuleStepState.pending
                              ? AppColors.textSecondaryLight
                              : AppColors.textPrimaryLight,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        step.subtitle,
                        style: const TextStyle(
                          fontFamily: 'PlusJakartaSans',
                          fontSize: 12,
                          color: AppColors.textSecondaryLight,
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ],
          ),
        );
      }),
    );
  }
}
