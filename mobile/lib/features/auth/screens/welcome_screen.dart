import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import '../../../core/router/app_router.dart';
import '../../../shared/widgets/app_button.dart';
import '../../../shared/widgets/capsule_logo.dart';

/// Screen 1 in Prototype: Welcome / Splash screen with branding & quick actions.
class WelcomeScreen extends StatelessWidget {
  const WelcomeScreen({super.key});

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: const Color(0xFF004D40), // Dark green-teal backdrop
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 24.0, vertical: 20.0),
          child: Column(
            children: [
              const Spacer(flex: 2),

              // Capsule Logo
              const CapsuleLogo(size: 130),
              const SizedBox(height: 28),

              // App Name
              const Text(
                'C A P S U L E',
                style: TextStyle(
                  fontFamily: 'PlusJakartaSans',
                  fontSize: 22,
                  fontWeight: FontWeight.w800,
                  letterSpacing: 4.0,
                  color: Colors.white,
                ),
              ),
              const SizedBox(height: 14),

              // Tagline
              const Text(
                'Share medicine. Save lives.',
                textAlign: TextAlign.center,
                style: TextStyle(
                  fontFamily: 'PlusJakartaSans',
                  fontSize: 20,
                  fontWeight: FontWeight.w700,
                  color: Colors.white,
                ),
              ),
              const SizedBox(height: 10),

              // Mission subtitle
              Text(
                'A trusted bridge between patients and verified donors across Sri Lanka.',
                textAlign: TextAlign.center,
                style: TextStyle(
                  fontFamily: 'PlusJakartaSans',
                  fontSize: 14,
                  fontWeight: FontWeight.w400,
                  color: Colors.white.withValues(alpha: 0.85),
                  height: 1.4,
                ),
              ),
              const SizedBox(height: 24),

              // Feature badges row (Verified, Admin checked, Traceable)
              Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: const [
                  _FeatureTag(text: 'Verified'),
                  SizedBox(width: 8),
                  _FeatureTag(text: 'Admin checked'),
                  SizedBox(width: 8),
                  _FeatureTag(text: 'Traceable'),
                ],
              ),

              const Spacer(flex: 3),

              // Buttons
              AppButton(
                text: 'Get started',
                variant: AppButtonVariant.white,
                onPressed: () => context.push(AppRoutes.roleSelection),
              ),
              const SizedBox(height: 12),
              AppButton(
                text: 'I already have an account',
                variant: AppButtonVariant.outlineWhite,
                onPressed: () => context.push(AppRoutes.login),
              ),
              const SizedBox(height: 16),
            ],
          ),
        ),
      ),
    );
  }
}

class _FeatureTag extends StatelessWidget {
  final String text;

  const _FeatureTag({required this.text});

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
      decoration: BoxDecoration(
        color: Colors.white.withValues(alpha: 0.12),
        borderRadius: BorderRadius.circular(100),
        border: Border.all(
          color: Colors.white.withValues(alpha: 0.25),
        ),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          const Icon(
            Icons.verified_outlined,
            size: 13,
            color: Colors.white,
          ),
          const SizedBox(width: 4),
          Text(
            text,
            style: const TextStyle(
              fontFamily: 'PlusJakartaSans',
              fontSize: 11,
              fontWeight: FontWeight.w600,
              color: Colors.white,
            ),
          ),
        ],
      ),
    );
  }
}
