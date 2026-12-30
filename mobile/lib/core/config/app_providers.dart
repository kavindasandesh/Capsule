import 'package:flutter/material.dart';
import 'package:provider/provider.dart';
import '../../data/repositories/api_auth_repository.dart';
import '../../data/repositories/api_catalog_repository.dart';
import '../../data/repositories/api_claim_repository.dart';
import '../../data/repositories/api_medicine_repository.dart';
import '../../data/repositories/api_notification_repository.dart';
import '../../data/repositories/api_prescription_repository.dart';
import '../../data/repositories/api_report_repository.dart';
import '../../data/repositories/auth_repository.dart';
import '../../data/repositories/catalog_repository.dart';
import '../../data/repositories/claim_repository.dart';
import '../../data/repositories/medicine_repository.dart';
import '../../data/repositories/mock_auth_repository.dart';
import '../../data/repositories/mock_catalog_repository.dart';
import '../../data/repositories/mock_claim_repository.dart';
import '../../data/repositories/mock_medicine_repository.dart';
import '../../data/repositories/mock_notification_repository.dart';
import '../../data/repositories/mock_prescription_repository.dart';
import '../../data/repositories/mock_report_repository.dart';
import '../../data/repositories/notification_repository.dart';
import '../../data/repositories/prescription_repository.dart';
import '../../data/repositories/report_repository.dart';
import '../../features/auth/controllers/auth_controller.dart';
import '../../features/doctor/controllers/doctor_controller.dart';
import '../../features/donor/controllers/donor_controller.dart';
import '../../features/notifications/controllers/notifications_controller.dart';
import '../../features/patient/controllers/patient_controller.dart';
import '../../features/profile/controllers/profile_controller.dart';
import '../network/dio_client.dart';
import 'env.dart';

/// Top-level dependency injection configuration.
/// Ensures single instances of repositories and controllers are shared across screens.
class AppProviders extends StatelessWidget {
  final Widget child;

  const AppProviders({super.key, required this.child});

  @override
  Widget build(BuildContext context) {
    return MultiProvider(
      providers: [
        // 1. Repositories (singletons based on Env.useMockApi)
        Provider<CatalogRepository>(
          create: (_) =>
              Env.useMockApi ? MockCatalogRepository() : ApiCatalogRepository(),
        ),
        Provider<AuthRepository>(
          create: (_) =>
              Env.useMockApi ? MockAuthRepository() : ApiAuthRepository(),
        ),
        Provider<MedicineRepository>(
          create: (ctx) => Env.useMockApi
              ? MockMedicineRepository()
              : ApiMedicineRepository(
                  catalogRepository: ctx.read<CatalogRepository>(),
                ),
        ),
        Provider<PrescriptionRepository>(
          create: (ctx) => Env.useMockApi
              ? MockPrescriptionRepository()
              : ApiPrescriptionRepository(
                  catalogRepository: ctx.read<CatalogRepository>(),
                ),
        ),
        Provider<ClaimRepository>(
          create: (_) =>
              Env.useMockApi ? MockClaimRepository() : ApiClaimRepository(),
        ),
        Provider<NotificationRepository>(
          create: (_) => Env.useMockApi
              ? MockNotificationRepository()
              : ApiNotificationRepository(),
        ),
        Provider<ReportRepository>(
          create: (_) =>
              Env.useMockApi ? MockReportRepository() : ApiReportRepository(),
        ),

        // 2. State Controllers
        ChangeNotifierProvider<AuthController>(
          create: (ctx) {
            final auth = AuthController(
              authRepository: ctx.read<AuthRepository>(),
            );
            DioClient.instance.setOnSessionExpired(auth.handleSessionExpired);
            auth.restoreSession();
            return auth;
          },
        ),
        ChangeNotifierProvider<PatientController>(
          create: (ctx) => PatientController(
            medicineRepository: ctx.read<MedicineRepository>(),
            prescriptionRepository: ctx.read<PrescriptionRepository>(),
            claimRepository: ctx.read<ClaimRepository>(),
          ),
        ),
        ChangeNotifierProvider<DonorController>(
          create: (ctx) => DonorController(
            medicineRepository: ctx.read<MedicineRepository>(),
            claimRepository: ctx.read<ClaimRepository>(),
          ),
        ),
        ChangeNotifierProvider<DoctorController>(
          create: (ctx) => DoctorController(
            prescriptionRepository: ctx.read<PrescriptionRepository>(),
            claimRepository: ctx.read<ClaimRepository>(),
          ),
        ),
        ChangeNotifierProvider<NotificationsController>(
          create: (ctx) => NotificationsController(
            notificationRepository: ctx.read<NotificationRepository>(),
          ),
        ),
        ChangeNotifierProvider<ProfileController>(
          create: (ctx) => ProfileController(
            authRepository: ctx.read<AuthRepository>(),
          ),
        ),
      ],
      child: child,
    );
  }
}
