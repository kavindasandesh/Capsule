# CAPSULE API Security Matrix

This document is automatically verified by `AuthorizationSweepIntegrationTest` against the actual controller definitions and `@PreAuthorize` security configuration.

| HTTP Method | Endpoint Path | Access Policy / Required Condition | Handler Method |
|-------------|---------------|-----------------------------------|----------------|
| `GET` | `/api/v1/admin/audit-logs` | `hasRole('ADMIN')` | `AdminVerificationController.getAuditLogs` |
| `POST` | `/api/v1/admin/catalog` | `hasRole('ADMIN')` | `AdminMedicineCatalogController.create` |
| `PUT` | `/api/v1/admin/catalog/{id}` | `hasRole('ADMIN')` | `AdminMedicineCatalogController.update` |
| `PATCH` | `/api/v1/admin/catalog/{id}/active` | `hasRole('ADMIN')` | `AdminMedicineCatalogController.setActive` |
| `POST` | `/api/v1/admin/catalog/{id}/dosage-forms` | `hasRole('ADMIN')` | `AdminMedicineCatalogController.addDosageForm` |
| `DELETE` | `/api/v1/admin/catalog/{id}/dosage-forms/{dosageForm}` | `hasRole('ADMIN')` | `AdminMedicineCatalogController.removeDosageForm` |
| `GET` | `/api/v1/admin/claims` | `hasRole('ADMIN')` | `AdminClaimController.getClaims` |
| `GET` | `/api/v1/admin/claims/pending` | `hasRole('ADMIN')` | `AdminClaimController.getPendingClaims` |
| `GET` | `/api/v1/admin/claims/{id}` | `hasRole('ADMIN')` | `AdminClaimController.getClaimDetail` |
| `POST` | `/api/v1/admin/claims/{id}/approve` | `hasRole('ADMIN')` | `AdminClaimController.approveClaim` |
| `POST` | `/api/v1/admin/claims/{id}/arrange-handover` | `hasRole('ADMIN')` | `AdminClaimController.arrangeHandover` |
| `POST` | `/api/v1/admin/claims/{id}/reject` | `hasRole('ADMIN')` | `AdminClaimController.rejectClaim` |
| `POST` | `/api/v1/admin/claims/{id}/request-doctor-confirmation` | `hasRole('ADMIN')` | `AdminClaimController.requestDoctorConfirmation` |
| `POST` | `/api/v1/admin/claims/{id}/resolve-issue` | `hasRole('ADMIN')` | `AdminClaimController.resolveIssue` |
| `GET` | `/api/v1/admin/listings` | `hasRole('ADMIN')` | `AdminVerificationController.getListings` |
| `GET` | `/api/v1/admin/listings/pending` | `hasRole('ADMIN')` | `AdminVerificationController.getPendingListings` |
| `GET` | `/api/v1/admin/listings/{id}` | `hasRole('ADMIN')` | `AdminVerificationController.getListingDetail` |
| `POST` | `/api/v1/admin/listings/{id}/approve` | `hasRole('ADMIN')` | `AdminVerificationController.approveListing` |
| `POST` | `/api/v1/admin/listings/{id}/reject` | `hasRole('ADMIN')` | `AdminVerificationController.rejectListing` |
| `POST` | `/api/v1/admin/listings/{id}/verify-special-risk` | `hasRole('ADMIN')` | `AdminVerificationController.verifySpecialRisk` |
| `GET` | `/api/v1/admin/prescriptions` | `hasRole('ADMIN')` | `AdminVerificationController.getPrescriptions` |
| `GET` | `/api/v1/admin/prescriptions/pending` | `hasRole('ADMIN')` | `AdminVerificationController.getPendingPrescriptions` |
| `GET` | `/api/v1/admin/prescriptions/{id}` | `hasRole('ADMIN')` | `AdminVerificationController.getPrescriptionDetail` |
| `POST` | `/api/v1/admin/prescriptions/{id}/approve` | `hasRole('ADMIN')` | `AdminVerificationController.approvePrescription` |
| `POST` | `/api/v1/admin/prescriptions/{id}/reject` | `hasRole('ADMIN')` | `AdminVerificationController.rejectPrescription` |
| `POST` | `/api/v1/admin/prescriptions/{id}/request-doctor-confirmation` | `hasRole('ADMIN')` | `AdminVerificationController.requestDoctorConfirmation` |
| `GET` | `/api/v1/admin/reports/handovers-summary` | `hasRole('ADMIN')` | `AdminReportsController.getHandoversSummary` |
| `GET` | `/api/v1/admin/reports/listings-summary` | `hasRole('ADMIN')` | `AdminReportsController.getListingsSummary` |
| `GET` | `/api/v1/admin/reports/user-reports-summary` | `hasRole('ADMIN')` | `AdminReportsController.getUserReportsSummary` |
| `GET` | `/api/v1/admin/reports/verifications-summary` | `hasRole('ADMIN')` | `AdminReportsController.getVerificationsSummary` |
| `GET` | `/api/v1/admin/user-reports` | `hasRole('ADMIN')` | `AdminUserReportController.getReports` |
| `GET` | `/api/v1/admin/user-reports/{id}` | `hasRole('ADMIN')` | `AdminUserReportController.getReportDetail` |
| `POST` | `/api/v1/admin/user-reports/{id}/resolve` | `hasRole('ADMIN')` | `AdminUserReportController.resolveReport` |
| `POST` | `/api/v1/admin/user-reports/{id}/start-review` | `hasRole('ADMIN')` | `AdminUserReportController.startReview` |
| `GET` | `/api/v1/admin/users` | `hasRole('ADMIN')` | `AdminVerificationController.getUsers` |
| `GET` | `/api/v1/admin/users/pending` | `hasRole('ADMIN')` | `AdminVerificationController.getPendingUsers` |
| `GET` | `/api/v1/admin/users/{id}` | `hasRole('ADMIN')` | `AdminVerificationController.getUserDetail` |
| `POST` | `/api/v1/admin/users/{id}/approve` | `hasRole('ADMIN')` | `AdminVerificationController.approveUser` |
| `POST` | `/api/v1/admin/users/{id}/block` | `hasRole('ADMIN')` | `AdminVerificationController.blockUser` |
| `GET` | `/api/v1/admin/users/{id}/files` | `hasRole('ADMIN')` | `AdminVerificationController.getUserFiles` |
| `POST` | `/api/v1/admin/users/{id}/reject` | `hasRole('ADMIN')` | `AdminVerificationController.rejectUser` |
| `POST` | `/api/v1/admin/users/{id}/unblock` | `hasRole('ADMIN')` | `AdminVerificationController.unblockUser` |
| `POST` | `/api/v1/auth/login` | `permitAll()` | `AuthController.login` |
| `POST` | `/api/v1/auth/logout` | `permitAll()` | `AuthController.logout` |
| `POST` | `/api/v1/auth/refresh` | `permitAll()` | `AuthController.refreshToken` |
| `POST` | `/api/v1/auth/register` | `permitAll()` | `AuthController.register` |
| `GET` | `/api/v1/catalog` | `isAuthenticated()` | `MedicineCatalogController.searchCatalog` |
| `GET` | `/api/v1/catalog/{id}` | `isAuthenticated()` | `MedicineCatalogController.getById` |
| `POST` | `/api/v1/claims/{id}/confirm-handover` | `isAuthenticated()` | `ClaimController.confirmHandover` |
| `POST` | `/api/v1/claims/{id}/report-issue` | `isAuthenticated()` | `ClaimController.reportIssue` |
| `POST` | `/api/v1/devices` | `isAuthenticated()` | `DeviceTokenController.registerDevice` |
| `DELETE` | `/api/v1/devices/{id}` | `isAuthenticated()` | `DeviceTokenController.deleteDevice` |
| `GET` | `/api/v1/doctor/confirmations` | `hasRole('DOCTOR')` | `DoctorConfirmationController.getConfirmations` |
| `GET` | `/api/v1/doctor/confirmations/pending` | `hasRole('DOCTOR')` | `DoctorConfirmationController.getPendingConfirmations` |
| `POST` | `/api/v1/doctor/confirmations/{id}/confirm` | `hasRole('DOCTOR')` | `DoctorConfirmationController.confirm` |
| `POST` | `/api/v1/doctor/confirmations/{id}/reject` | `hasRole('DOCTOR')` | `DoctorConfirmationController.reject` |
| `GET` | `/api/v1/donor/claims` | `hasRole('DONOR')` | `DonorClaimController.getDonorClaims` |
| `GET` | `/api/v1/donor/claims/{id}` | `hasRole('DONOR')` | `DonorClaimController.getDonorClaimById` |
| `GET` | `/api/v1/donor/listings` | `hasAnyRole('DONOR', 'PATIENT')` | `DonorListingController.getMyListings` |
| `POST` | `/api/v1/donor/listings` | `hasAnyRole('DONOR', 'PATIENT')` | `DonorListingController.createListing` |
| `GET` | `/api/v1/donor/listings/{id}` | `hasAnyRole('DONOR', 'PATIENT')` | `DonorListingController.getListingById` |
| `PUT` | `/api/v1/donor/listings/{id}` | `hasAnyRole('DONOR', 'PATIENT')` | `DonorListingController.updateListing` |
| `POST` | `/api/v1/donor/listings/{id}/withdraw` | `hasAnyRole('DONOR', 'PATIENT')` | `DonorListingController.withdrawListing` |
| `GET` | `/api/v1/donor/requests` | `hasRole('DONOR')` | `DonorClaimController.getDonorRequests` |
| `POST` | `/api/v1/files` | `isAuthenticated()` | `FileController.upload` |
| `GET` | `/api/v1/files/mine` | `isAuthenticated()` | `FileController.getMyFiles` |
| `GET` | `/api/v1/files/{id}` | `isAuthenticated()` | `FileController.download` |
| `GET` | `/api/v1/health` | `permitAll()` | `HealthController.checkHealth` |
| `GET` | `/api/v1/listings/search` | `hasAnyRole('PATIENT', 'DONOR')` | `PublicListingController.searchListings` |
| `GET` | `/api/v1/notifications` | `isAuthenticated()` | `NotificationController.getNotifications` |
| `POST` | `/api/v1/notifications/read-all` | `isAuthenticated()` | `NotificationController.markAllAsRead` |
| `GET` | `/api/v1/notifications/unread-count` | `isAuthenticated()` | `NotificationController.getUnreadCount` |
| `POST` | `/api/v1/notifications/{id}/read` | `isAuthenticated()` | `NotificationController.markAsRead` |
| `GET` | `/api/v1/patient/claims` | `hasRole('PATIENT')` | `PatientClaimController.getMyClaims` |
| `POST` | `/api/v1/patient/claims` | `hasRole('PATIENT')` | `PatientClaimController.createClaim` |
| `GET` | `/api/v1/patient/claims/{id}` | `hasRole('PATIENT')` | `PatientClaimController.getClaimById` |
| `POST` | `/api/v1/patient/claims/{id}/cancel` | `hasRole('PATIENT')` | `PatientClaimController.cancelClaim` |
| `GET` | `/api/v1/patient/prescriptions` | `hasRole('PATIENT')` | `PatientPrescriptionController.getMyPrescriptions` |
| `POST` | `/api/v1/patient/prescriptions` | `hasRole('PATIENT')` | `PatientPrescriptionController.createPrescription` |
| `GET` | `/api/v1/patient/prescriptions/{id}` | `hasRole('PATIENT')` | `PatientPrescriptionController.getMyPrescriptionById` |
| `GET` | `/api/v1/patient/prescriptions/{prescriptionId}/items/{itemId}/matches` | `hasRole('PATIENT')` | `PatientMatchingController.getMatchesForItem` |
| `POST` | `/api/v1/reports` | `isAuthenticated()` | `UserReportController.createReport` |
| `GET` | `/api/v1/reports/mine` | `isAuthenticated()` | `UserReportController.getMyReports` |
| `GET` | `/api/v1/test-security/admin-test` | `hasRole('ADMIN')` | `TestSecurityController.adminOnly` |
| `GET` | `/api/v1/test-security/approved-test` | `@userSecurity.isApproved(principal.id)` | `TestSecurityController.approvedOnly` |
| `GET` | `/api/v1/test-security/doctor-test` | `hasRole('DOCTOR')` | `TestSecurityController.doctorOnly` |
| `GET` | `/api/v1/test-security/donor-test` | `hasRole('DONOR')` | `TestSecurityController.donorOnly` |
| `GET` | `/api/v1/test-security/forced-error` | `isAuthenticated()` | `TestSecurityController.forcedError` |
| `GET` | `/api/v1/test-security/patient-test` | `hasRole('PATIENT')` | `TestSecurityController.patientOnly` |
| `GET` | `/api/v1/users/me` | `isAuthenticated()` | `UserController.getCurrentUser` |
| `PUT` | `/api/v1/users/me/profile` | `isAuthenticated()` | `UserController.updateProfile` |
| `POST` | `/api/v1/users/me/resubmit` | `isAuthenticated()` | `UserController.resubmitVerification` |
