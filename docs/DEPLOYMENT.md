# CAPSULE Platform Deployment & Production Guide

This guide details deployment procedures for two primary targets:
1. **Target A: Local Laptop on Wi-Fi** (for evaluator demonstrations and offline presentation).
2. **Target B: Cloud Linux VM with Docker & Caddy HTTPS** (for production pilot testing).
It also documents the production readiness checklist and operational strategies to achieve a 99% uptime SLA.

---

## 1. Target A: Local Laptop on Wi-Fi (Evaluator Presentation)

This configuration enables evaluators to connect mobile devices over local Wi-Fi to a host laptop running CAPSULE without external internet access.

### 1.1 Host Preparation (Windows / macOS)
1. Find the laptop's local IPv4 address on the Wi-Fi network:
   ```powershell
   # PowerShell
   (Get-NetIPAddress -InterfaceAlias 'Wi-Fi' -AddressFamily IPv4).IPAddress
   # Example output: 192.168.8.105
   ```
2. Open Windows Firewall port 8080 (if inbound connections are blocked):
   ```powershell
   New-NetFirewallRule -DisplayName "CAPSULE Backend 8080" -Direction Inbound -LocalPort 8080 -Protocol TCP -Action Allow
   ```
3. Launch the containerized demo environment:
   ```powershell
   $env:DEMO_PASSWORD = "<your-demo-password-min-12-chars>"
   .\scripts\demo-reset.ps1
   ```
4. Configure the Flutter application on the mobile device to point to `http://192.168.8.105:8080/api/v1`.

---

## 2. Target B: Linux VM with Docker & Caddy Reverse Proxy (Production Pilot)

This configuration deploys CAPSULE behind Caddy v2, providing automated TLS certificates, HTTP/2, secure reverse-proxy headers, and IP forwarding.

### 2.1 Caddyfile (`/etc/caddy/Caddyfile`)
```caddy
api.capsule.lk {
    # TLS is provisioned automatically via Let's Encrypt / ZeroSSL

    # Security Headers
    header {
        Strict-Transport-Security "max-age=31536000; includeSubDomains; preload"
        X-Content-Type-Options "nosniff"
        X-Frame-Options "DENY"
        Referrer-Policy "strict-origin-when-cross-origin"
    }

    # Proxy to Spring Boot application container
    reverse_proxy app:8080 {
        # Trusted Proxy Header forwarding
        header_up X-Forwarded-For {remote_host}
        header_up X-Forwarded-Proto {scheme}
        header_up X-Forwarded-Host {host}
        header_up X-Real-IP {remote_host}
    }
}
```

### 2.2 Application Production Configuration
In `/opt/capsule/.env`:
```ini
SPRING_PROFILES_ACTIVE=prod
PORT=8080
DB_NAME=capsule_prod
DB_USER=capsule_admin
DB_PASSWORD=GeneratedStrongDbPassword9988!#
JWT_SECRET=production-secret-must-be-at-least-32-bytes-long-super-secure!
CAPSULE_FILE_ENCRYPTION_KEY=Base64Encoded32ByteRandomKeyForAESGCM==
CAPSULE_STORAGE_PATH=/var/capsule/storage
ADMIN_EMAIL=admin@capsule.lk
ADMIN_PASSWORD=ProductionAdminPassword2026!#
CAPSULE_SECURITY_TRUST_PROXY=true
CAPSULE_SECURITY_TRUSTED_PROXY_HOPS=1
CAPSULE_CORS_ALLOWED_ORIGINS=https://app.capsule.lk,https://admin.capsule.lk
CAPSULE_DOCS_ENABLED=false
```

---

## 3. Production Readiness Checklist

Before moving to live deployment with real patient and prescription data:

- [ ] **Spring Profile**: Ensure `SPRING_PROFILES_ACTIVE=prod`. The backend will execute `ProductionProfileValidator` and refuse to boot if defaults or placeholders are detected.
- [ ] **Rate Limiting**: Enforce `capsule.rate-limit.enabled=true`. Production validator aborts startup if rate limiting is disabled.
- [ ] **JWT Key Rotation**: Secret must exceed 32 characters and never match test examples.
- [ ] **File Encryption**: Key must be valid 32-byte Base64 AES key. Back up this key securely; lost keys permanently brick uploaded prescriptions and verification files.
- [ ] **CORS Restrictions**: Must specify explicit production origins (no wildcards `*`, no `http://localhost`).
- [ ] **Actuator Exposure**: Ensure only `/actuator/health` is exposed. All metrics and env actuators must remain disabled.
- [ ] **Swagger / OpenAPI**: Verify `/swagger-ui.html` and `/v3/api-docs` return `404 Not Found`.

---

## 4. 99% Uptime Target & High Availability Discussion

### 4.1 Single-Node Limitations
A 99.0% uptime SLA allows at most **7.2 hours of downtime per month** or **3.65 days per year**. While a well-managed single Linux VM can achieve 99% uptime under normal circumstances, single-node architecture introduces single points of failure (hardware faults, host kernel updates, hypervisor restarts).

### 4.2 High Availability Roadmap
To achieve robust 99.9% ("three nines") availability:
1. **Container Auto-Restart Policies**: Use `restart: always` or systemd service wrappers to automatically recover from container OOM or JVM crashes.
2. **PostgreSQL WAL Archiving & Automated Backups**:
   - Enable Continuous Archiving (Write-Ahead Logging / WAL) to an S3-compatible offsite object store (e.g. AWS S3 or Cloudflare R2) using `pgBackRest` or `WAL-G`.
   - Implement point-in-time recovery (PITR) with RPO < 5 minutes and RTO < 30 minutes.
3. **Healthcheck-Driven Self Healing**:
   - Docker container healthchecks poll `/actuator/health`.
   - If 3 consecutive checks fail, orchestrator triggers an automatic container restart.
4. **Horizontal Scaling**:
   - Extract stateful components: migrate PostgreSQL to Managed Database (e.g. Amazon RDS Multi-AZ or Supabase).
   - Migrate encrypted local disk storage to S3 object storage.
   - Run multiple stateless Spring Boot containers behind a Layer 7 load balancer.
