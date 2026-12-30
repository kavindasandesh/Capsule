import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import '../../data/models/user_model.dart';
import '../../data/repositories/mock_auth_repository.dart';
import '../../features/auth/controllers/auth_controller.dart';
import '../../features/auth/screens/admin_review_screen.dart';
import '../../features/auth/screens/login_screen.dart';
import '../../features/auth/screens/register_screen.dart';
import '../../features/auth/screens/role_selection_screen.dart';
import '../../features/auth/screens/verify_identity_screen.dart';
import '../../features/auth/screens/welcome_screen.dart';
import '../../features/doctor/screens/doctor_home_screen.dart';
import '../../features/doctor/screens/verify_prescription_screen.dart';
import '../../features/donor/screens/donor_home_screen.dart';
import '../../features/donor/screens/list_medicine_screen.dart';
import '../../features/donor/screens/listing_success_screen.dart';
import '../../features/notifications/screens/notifications_screen.dart';
import '../../features/patient/screens/claim_success_screen.dart';
import '../../features/patient/screens/medicine_details_screen.dart';
import '../../features/patient/screens/patient_home_screen.dart';
import '../../features/patient/screens/request_medicine_screen.dart';
import '../../features/patient/screens/smart_matches_screen.dart';
import '../../features/profile/screens/profile_screen.dart';
import 'main_shell.dart';

/// Route path definitions for the CAPSULE application.
class AppRoutes {
  AppRoutes._();

  static const String initial = '/';
  static const String login = '/auth/login';
  static const String register = '/auth/register';
  static const String roleSelection = '/auth/role-selection';
  static const String verifyIdentity = '/auth/verify-identity';
  static const String adminReview = '/auth/admin-review';

  static const String patientHome = '/patient';
  static const String smartMatches = '/patient/smart-matches';
  static const String medicineDetails = '/patient/medicine-details';
  static const String claimSuccess = '/patient/claim-success';
  static const String requestMedicine = '/patient/request';

  static const String donorHome = '/donor';
  static const String listMedicine = '/donor/list-medicine';
  static const String donateMedicine = '/donor/list-medicine'; // alias
  static const String listingSuccess = '/donor/listing-success';

  static const String doctorHome = '/doctor';
  static const String verifyPrescription = '/doctor/verify';

  static const String notifications = '/notifications';
  static const String profile = '/profile';
}

/// Central GoRouter configuration for CAPSULE.
class AppRouter {
  AppRouter._();

  static GoRouter? _defaultRouter;
  static GoRouter get router =>
      _defaultRouter ??= create(AuthController(authRepository: MockAuthRepository()));

  /// Creates a GoRouter instance wired to the [AuthController] for reactive route redirection.
  static GoRouter create(AuthController auth) {
    return GoRouter(
      initialLocation: AppRoutes.initial,
      refreshListenable: auth,
      redirect: (context, state) {
        final user = auth.currentUser;
        final isAuth = auth.isAuthenticated;
        final loc = state.matchedLocation;

        final isAuthRoute = loc == AppRoutes.initial ||
            loc == AppRoutes.login ||
            loc == AppRoutes.register ||
            loc == AppRoutes.roleSelection;

        // 1. Not logged in: allow only onboarding and auth routes
        if (!isAuth) {
          return isAuthRoute ? null : AppRoutes.initial;
        }

        // 2. Blocked or unsupported admin account on mobile
        if (user != null &&
            (user.status == UserStatus.blocked ||
                user.activeRole == UserRole.admin)) {
          if (loc != AppRoutes.login) return AppRoutes.login;
          return null;
        }

        // 2b. Rejected user: route to VerifyIdentityScreen so they can see the reason and resubmit
        if (user != null && user.status == UserStatus.rejected) {
          if (loc != AppRoutes.verifyIdentity && loc != AppRoutes.login) {
            return AppRoutes.verifyIdentity;
          }
          return null;
        }

        // 3. Pending verification: route to verify-identity or admin-review
        if (user != null &&
            (user.status == UserStatus.pending ||
                user.status == UserStatus.pendingReview)) {
          final isPendingRoute =
              loc == AppRoutes.verifyIdentity || loc == AppRoutes.adminReview;
          if (!isPendingRoute) {
            final awaitingAdmin = user.status == UserStatus.pendingReview ||
                user.hasUploadedVerificationDocs;
            return awaitingAdmin
                ? AppRoutes.adminReview
                : AppRoutes.verifyIdentity;
          }
          return null;
        }

        // 4. Approved user trying to access onboarding / review screens
        if (isAuthRoute ||
            loc == AppRoutes.adminReview ||
            loc == AppRoutes.verifyIdentity) {
          switch (user?.activeRole) {
            case UserRole.doctor:
              return AppRoutes.doctorHome;
            case UserRole.donor:
            case UserRole.pharmacy:
              return AppRoutes.donorHome;
            case UserRole.patient:
            default:
              return AppRoutes.patientHome;
          }
        }

        // 5. Restrict access to other roles' home areas
        if (loc.startsWith('/patient') && user?.activeRole != UserRole.patient) {
          return user?.activeRole == UserRole.doctor
              ? AppRoutes.doctorHome
              : AppRoutes.donorHome;
        }
        if (loc.startsWith('/donor') &&
            user?.activeRole != UserRole.donor &&
            user?.activeRole != UserRole.pharmacy) {
          return user?.activeRole == UserRole.doctor
              ? AppRoutes.doctorHome
              : AppRoutes.patientHome;
        }
        if (loc.startsWith('/doctor') && user?.activeRole != UserRole.doctor) {
          return user?.activeRole == UserRole.patient
              ? AppRoutes.patientHome
              : AppRoutes.donorHome;
        }

        return null;
      },
      routes: [
        // ==========================================
        // ROUTES OUTSIDE SHELL (No bottom navigation)
        // ==========================================
        GoRoute(
          path: AppRoutes.initial,
          builder: (context, state) => const WelcomeScreen(),
        ),
        GoRoute(
          path: AppRoutes.login,
          builder: (context, state) => const LoginScreen(),
        ),
        GoRoute(
          path: AppRoutes.register,
          builder: (context, state) {
            final role = state.extra as UserRole? ?? UserRole.patient;
            return RegisterScreen(role: role);
          },
        ),
        GoRoute(
          path: AppRoutes.roleSelection,
          builder: (context, state) => const RoleSelectionScreen(),
        ),
        GoRoute(
          path: AppRoutes.verifyIdentity,
          builder: (context, state) {
            final role = state.extra as UserRole? ??
                auth.currentUser?.activeRole ??
                UserRole.patient;
            return VerifyIdentityScreen(role: role);
          },
        ),
        GoRoute(
          path: AppRoutes.adminReview,
          builder: (context, state) {
            final role = state.extra as UserRole? ??
                auth.currentUser?.activeRole ??
                UserRole.patient;
            return AdminReviewScreen(role: role);
          },
        ),

        // Detail / Form screens outside shell
        GoRoute(
          path: '${AppRoutes.medicineDetails}/:id',
          builder: (context, state) {
            final medicineId = state.pathParameters['id'] ?? '';
            return MedicineDetailsScreen(medicineId: medicineId);
          },
        ),
        GoRoute(
          path: AppRoutes.medicineDetails,
          builder: (context, state) => const MedicineDetailsScreen(),
        ),
        GoRoute(
          path: '${AppRoutes.claimSuccess}/:id',
          builder: (context, state) {
            final claimId = state.pathParameters['id'] ?? '';
            return ClaimSuccessScreen(claimId: claimId);
          },
        ),
        GoRoute(
          path: AppRoutes.claimSuccess,
          builder: (context, state) => const ClaimSuccessScreen(),
        ),
        GoRoute(
          path: AppRoutes.requestMedicine,
          builder: (context, state) => const RequestMedicineScreen(),
        ),
        GoRoute(
          path: AppRoutes.listingSuccess,
          builder: (context, state) => const ListingSuccessScreen(),
        ),
        GoRoute(
          path: '${AppRoutes.verifyPrescription}/:id',
          builder: (context, state) {
            final requestId = state.pathParameters['id'] ?? '';
            return VerifyPrescriptionScreen(requestId: requestId);
          },
        ),
        GoRoute(
          path: AppRoutes.verifyPrescription,
          builder: (context, state) => const VerifyPrescriptionScreen(),
        ),

        // ==========================================
        // SHELL ROUTE (Hosting CapsuleBottomNav)
        // ==========================================
        ShellRoute(
          builder: (context, state, child) {
            return MainShell(
              location: state.matchedLocation,
              child: child,
            );
          },
          routes: [
            // Patient tabs
            GoRoute(
              path: AppRoutes.patientHome,
              builder: (context, state) => const PatientHomeScreen(),
            ),
            GoRoute(
              path: AppRoutes.smartMatches,
              builder: (context, state) => const SmartMatchesScreen(),
            ),

            // Donor tabs
            GoRoute(
              path: AppRoutes.donorHome,
              builder: (context, state) => const DonorHomeScreen(),
            ),
            GoRoute(
              path: AppRoutes.listMedicine,
              builder: (context, state) => const ListMedicineScreen(),
            ),

            // Doctor tabs
            GoRoute(
              path: AppRoutes.doctorHome,
              builder: (context, state) => const DoctorHomeScreen(),
            ),

            // Shared tabs
            GoRoute(
              path: AppRoutes.notifications,
              builder: (context, state) => const NotificationsScreen(),
            ),
            GoRoute(
              path: AppRoutes.profile,
              builder: (context, state) => const ProfileScreen(),
            ),
          ],
        ),
      ],
      errorBuilder: (context, state) => Scaffold(
        body: Center(
          child: Text('Page not found: ${state.uri.toString()}'),
        ),
      ),
    );
  }
}
