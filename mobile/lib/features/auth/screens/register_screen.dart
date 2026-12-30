import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';
import 'package:provider/provider.dart';
import '../../../core/router/app_router.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/utils/validators.dart';
import '../../../data/models/user_model.dart';
import '../../../shared/widgets/app_button.dart';
import '../controllers/auth_controller.dart';

/// User registration screen wired to [AuthController].
class RegisterScreen extends StatefulWidget {
  final UserRole role;

  const RegisterScreen({
    super.key,
    this.role = UserRole.patient,
  });

  @override
  State<RegisterScreen> createState() => _RegisterScreenState();
}

class _RegisterScreenState extends State<RegisterScreen> {
  final _formKey = GlobalKey<FormState>();
  final _nameController = TextEditingController();
  final _emailController = TextEditingController();
  final _passwordController = TextEditingController();
  final _phoneController = TextEditingController(text: '+94 7');
  final _nicController = TextEditingController();
  final _slmcController = TextEditingController();
  final _pharmacyNameController = TextEditingController();
  final _pharmacyRegNoController = TextEditingController();
  final _pharmacyLicenseController = TextEditingController();
  String _selectedDistrict = 'Colombo';

  final List<String> _districts = const [
    'Colombo',
    'Gampaha',
    'Kalutara',
    'Kandy',
    'Matale',
    'Nuwara Eliya',
    'Galle',
    'Matara',
    'Hambantota',
    'Jaffna',
    'Kilinochchi',
    'Mannar',
    'Vavuniya',
    'Mullaitivu',
    'Batticaloa',
    'Ampara',
    'Trincomalee',
    'Kurunegala',
    'Puttalam',
    'Anuradhapura',
    'Polonnaruwa',
    'Badulla',
    'Monaragala',
    'Ratnapura',
    'Kegalle',
  ];

  @override
  void dispose() {
    _nameController.dispose();
    _emailController.dispose();
    _passwordController.dispose();
    _phoneController.dispose();
    _nicController.dispose();
    _slmcController.dispose();
    _pharmacyNameController.dispose();
    _pharmacyRegNoController.dispose();
    _pharmacyLicenseController.dispose();
    super.dispose();
  }

  Future<void> _handleRegister() async {
    if (!(_formKey.currentState?.validate() ?? false)) return;

    final auth = context.read<AuthController>();
    final success = await auth.register(
      name: _nameController.text.trim(),
      email: _emailController.text.trim(),
      password: _passwordController.text,
      role: widget.role,
      phone: _phoneController.text.trim(),
      district: _selectedDistrict,
      nic: (widget.role == UserRole.patient || widget.role == UserRole.donor)
          ? _nicController.text.trim().toUpperCase()
          : null,
      slmcNumber: widget.role == UserRole.doctor
          ? _slmcController.text.trim()
          : null,
      pharmacyName: widget.role == UserRole.pharmacy
          ? _pharmacyNameController.text.trim()
          : null,
      pharmacyRegistrationNumber: widget.role == UserRole.pharmacy
          ? _pharmacyRegNoController.text.trim()
          : null,
      pharmacyLicenseNumber: widget.role == UserRole.pharmacy
          ? _pharmacyLicenseController.text.trim()
          : null,
    );

    if (!mounted) return;

    if (success) {
      context.go(AppRoutes.verifyIdentity, extra: widget.role);
    } else {
      final msg = auth.errorMessage ?? 'Registration failed. Please try again.';
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(msg),
          backgroundColor: AppColors.capsuleRed,
        ),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    final auth = context.watch<AuthController>();

    return Scaffold(
      backgroundColor: Colors.white,
      appBar: AppBar(
        title: const Text('Create Account'),
        leading: IconButton(
          icon: const Icon(Icons.arrow_back),
          onPressed: () => context.pop(),
        ),
        backgroundColor: Colors.white,
      ),
      body: SafeArea(
        child: SingleChildScrollView(
          padding: const EdgeInsets.symmetric(horizontal: 24.0, vertical: 16.0),
          child: Form(
            key: _formKey,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Text(
                  'Register as ${widget.role.label}',
                  style: const TextStyle(
                    fontFamily: 'PlusJakartaSans',
                    fontSize: 22,
                    fontWeight: FontWeight.w800,
                    color: AppColors.textPrimaryLight,
                  ),
                ),
                const SizedBox(height: 6),
                const Text(
                  'Please provide your real details. All accounts are verified by an admin.',
                  style: TextStyle(
                    fontFamily: 'PlusJakartaSans',
                    fontSize: 13,
                    color: AppColors.textSecondaryLight,
                  ),
                ),
                const SizedBox(height: 20),

                // Full Name
                TextFormField(
                  controller: _nameController,
                  decoration: InputDecoration(
                    labelText: widget.role == UserRole.pharmacy
                        ? 'Contact Person / Pharmacist Name'
                        : 'Full Name',
                    prefixIcon: const Icon(Icons.person_outline),
                  ),
                  validator: (v) => Validators.validateRequired(v, 'Name'),
                ),
                const SizedBox(height: 14),

                // Email
                TextFormField(
                  controller: _emailController,
                  keyboardType: TextInputType.emailAddress,
                  decoration: const InputDecoration(
                    labelText: 'Email Address',
                    prefixIcon: Icon(Icons.email_outlined),
                  ),
                  validator: Validators.validateEmail,
                ),
                const SizedBox(height: 14),

                // Phone
                TextFormField(
                  controller: _phoneController,
                  keyboardType: TextInputType.phone,
                  decoration: const InputDecoration(
                    labelText: 'Mobile Phone (+94 7X...)',
                    prefixIcon: Icon(Icons.phone_outlined),
                  ),
                  validator: Validators.validatePhone,
                ),
                const SizedBox(height: 14),

                // District Dropdown
                DropdownButtonFormField<String>(
                  initialValue: _selectedDistrict,
                  decoration: const InputDecoration(
                    labelText: 'District',
                    prefixIcon: Icon(Icons.location_on_outlined),
                  ),
                  items: _districts
                      .map((d) => DropdownMenuItem(value: d, child: Text(d)))
                      .toList(),
                  onChanged: (val) {
                    if (val != null) setState(() => _selectedDistrict = val);
                  },
                ),
                const SizedBox(height: 14),

                // Conditional role-specific inputs
                if (widget.role == UserRole.patient || widget.role == UserRole.donor) ...[
                  TextFormField(
                    controller: _nicController,
                    decoration: const InputDecoration(
                      labelText: 'National Identity Card (NIC)',
                      prefixIcon: Icon(Icons.badge_outlined),
                      hintText: 'e.g. 199512345678 or 891234567V',
                    ),
                    validator: Validators.validateNic,
                  ),
                  const SizedBox(height: 14),
                ],

                if (widget.role == UserRole.doctor) ...[
                  TextFormField(
                    controller: _slmcController,
                    decoration: const InputDecoration(
                      labelText: 'SLMC Registration Number',
                      prefixIcon: Icon(Icons.medical_services_outlined),
                      hintText: 'e.g. SLMC #8821',
                    ),
                    validator: (v) =>
                        Validators.validateRequired(v, 'SLMC Number'),
                  ),
                  const SizedBox(height: 14),
                ],

                if (widget.role == UserRole.pharmacy) ...[
                  TextFormField(
                    controller: _pharmacyNameController,
                    decoration: const InputDecoration(
                      labelText: 'Registered Pharmacy Name',
                      prefixIcon: Icon(Icons.local_pharmacy_outlined),
                      hintText: 'e.g. Lanka Care Pharmacy',
                    ),
                    validator: (v) =>
                        Validators.validateRequired(v, 'Pharmacy Name'),
                  ),
                  const SizedBox(height: 14),
                  TextFormField(
                    controller: _pharmacyRegNoController,
                    decoration: const InputDecoration(
                      labelText: 'Pharmacy Registration Number',
                      prefixIcon: Icon(Icons.assignment_ind_outlined),
                      hintText: 'e.g. NMRA-REG-4421',
                    ),
                    validator: (v) =>
                        Validators.validateRequired(v, 'Registration Number'),
                  ),
                  const SizedBox(height: 14),
                  TextFormField(
                    controller: _pharmacyLicenseController,
                    decoration: const InputDecoration(
                      labelText: 'Pharmacy Licence Number',
                      prefixIcon: Icon(Icons.storefront_outlined),
                      hintText: 'e.g. PH-2023-8812',
                    ),
                    validator: (v) =>
                        Validators.validateRequired(v, 'Pharmacy Licence'),
                  ),
                  const SizedBox(height: 14),
                ],

                // Password
                TextFormField(
                  controller: _passwordController,
                  obscureText: true,
                  decoration: const InputDecoration(
                    labelText: 'Password (min 10 chars, letter + number)',
                    prefixIcon: Icon(Icons.lock_outline),
                  ),
                  validator: (v) => Validators.validatePassword(v, minLength: 10),
                ),
                const SizedBox(height: 24),

                // Submit Button
                AppButton(
                  text: 'Register as ${widget.role.label}',
                  isLoading: auth.isLoading,
                  onPressed: _handleRegister,
                ),
                const SizedBox(height: 16),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
