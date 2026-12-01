# Page Sathi — Deployment, Configuration & Operations Guide

> **Note:** Page Sathi is an independent landing-page, Telegram Smart Tracking, Meta Conversions API, and manual UPI billing platform. It is not affiliated with, sponsored by, or endorsed by Meta or Telegram.

---

## 1. Architecture Overview

Page Sathi (Android Compose App + Local Encrypted Workspace Engine) includes:
- **UI & i18n**: Hindi-first Material 3 Jetpack Compose interface with persistent Hindi / English switcher, adaptive Compact / Medium / Expanded layouts (NavigationBar + NavigationRail), and lightweight 3D-style graphics.
- **Security & Auth**:
  - Salted PBKDF2 password hashing (`PBKDF2WithHmacSHA256`), rate-limited login/signup/reset, first-admin bootstrap (no hardcoded admin password), email verification & password reset tokens, and server-side RBAC (`user`, `support`, `admin`).
  - AES-GCM encrypted storage (`CryptoManager`) for Telegram bot tokens, webhook secrets, and Meta CAPI access tokens. Plaintext secrets are never rendered in UI, API error messages, or ordinary logs.
  - Strict workspace ownership checks across every repository method and path-traversal protection (`PathSecurity`) for HTML files and ZIP uploads.
- **Database & Non-Destructive Migrations**:
  - Room SQLite database (`PageSathiDatabase`, currently `version = 3`) with explicit non-destructive migrations (`MIGRATION_1_2`, `MIGRATION_2_3`) so upgrading preserves existing workspaces, pages, payments, and audit logs.
- **Landing Pages**:
  - Visual Page Builder with 12 block types, 8 industry templates + blank canvas, Desktop/Tablet/Mobile preview, SEO/favicon/OG settings, and draft vs. published snapshots.
  - HTML File Manager supporting `index.html`, CSS, JS, images, fonts, icons, inline code editor, missing-asset detection, folder & ZIP import/export, and sandboxed preview.

---

## 2. What Requires External Server / Owner Credentials ("Setup Required")

Because this project runs as an Android client app without a pre-deployed public HTTPS server or pre-populated third-party keys, the following integrations intentionally display **Setup required** until configured by the owner:

| Feature | What the Owner Must Configure |
| --- | --- |
| **Public Landing Page Hosting & `/t/{token}` Redirector** | Deploy a public HTTPS web edge/server (e.g., Cloudflare Workers / Nginx / Node / Go) serving published page HTML/assets and handling `GET /t/{smartTrackingToken}` (capturing `fbclid`, `_fbc`, `_fbp`, `utm_*`, creating a unique Telegram `createChatInviteLink` with `creates_join_request=true`, and redirecting to Telegram). Enter your public HTTPS domain in **Integrations → Meta CAPI → Public HTTPS Landing Domain**. |
| **Telegram Bot Webhook** | Create a **dedicated** bot via `@BotFather` (do not share this bot with another webhook service), add it as an Admin in your private Telegram channel/group with **Invite Users via Link** (`can_invite_users`) permission, and point your HTTPS webhook endpoint `/webhooks/telegram/{connectionId}` with `X-Telegram-Bot-Api-Secret-Token` and `allowed_updates=["chat_join_request"]`. |
| **Meta Pixel & Conversions API (Graph API v22.0)** | Obtain your **Meta Pixel / Dataset ID**, **Conversions API Access Token**, and active **Test Event Code** (`TESTxxxxx`) from Meta Events Manager → Data Sources → Settings / Test Events. |
| **Manual UPI Billing** | In **Admin Panel → Settings**, configure your business **Payee Name**, verified **UPI ID (VPA)** (e.g., `yourbrand@upi`), optional backup **UPI QR image**, and support contact. |
| **Custom Domains & TLS/SSL** | Point your domain's `CNAME` / `A` / `TXT` records at your hosting server and provision automatic TLS certificates (e.g., Let's Encrypt / Cloudflare). |
| **Transactional Email (SMTP)** | Connect your backend SMTP / transactional email provider (SES / Postmark / Resend) to deliver verification and password-reset links externally. |

---

## 3. First-Admin Bootstrap (No Hardcoded Passwords)

1. Launch Page Sathi on a fresh install.
2. The app automatically opens the **First-Admin Setup** screen because no `admin` user exists yet.
3. Enter the owner's email, full name, and a strong password (minimum 8 characters).
4. Once completed, the first-admin setup route is permanently locked. Additional `admin` or `support` accounts must be granted by an existing `admin` inside the protected Admin Panel.

---

## 4. Configuring Telegram Smart Tracking

1. Open Telegram → `@BotFather` → `/newbot` → copy the Bot Token.
   - **Important:** Telegram allows only **one webhook URL per bot**. Use a dedicated bot for Page Sathi.
2. Add the bot as an Administrator to your **private** Telegram channel or group and enable **Invite Users via Link**.
3. Open **Page Sathi → Integrations → Telegram → Add Bot & Channel**.
4. Enter Display Name, Bot Token, numeric Chat ID (`-100xxxxxxxxxx`), and your public HTTPS Webhook Base URL.
5. Tap **Test Connection** to verify `getMe` and `getChatMember` permissions live against `api.telegram.org`.
6. Tap **Setup Webhook** (`setWebhook` with `secret_token` and `allowed_updates=["chat_join_request"]`) and **Check Webhook** (`getWebhookInfo`).
7. In **Pages**, create or edit a page and choose **Smart Tracking** (requires an active Starter/Pro plan or admin grant).
8. Smart Tracking auto-generates a unique URL `https://<your-domain>/t/<smartTrackingToken>` that you can wire directly to your page's CTA button.

---

## 5. Configuring & Verifying Meta Pixel / Conversions API

Page Sathi sends Conversions API requests to **Graph API v22.0** (`POST https://graph.facebook.com/v22.0/{pixel_id}/events`) using `Authorization: Bearer <token>` (never placing the token in URL query parameters).

### Supported `action_source` Modes
- **`website`**: For landing-page web attribution. Strictly requires a real public HTTPS `event_source_url` (no `localhost`, `.local`, `.invalid`, or placeholder domains) and an unhashed `user_data.client_user_agent`.
- **`chat` / `other` / `system_generated`**: For direct server-side Telegram join requests. Cleanly omits `event_source_url` and `client_user_agent` so Meta never rejects placeholder website fields.

### 2-Step Verification Flow (No Fake Success)
1. Open **Integrations → Meta CAPI**.
2. Enter your **Pixel ID**, **CAPI Access Token**, choose **`action_source`** (`website` or `chat`), enter your **Public HTTPS Domain** (required for `website`), enable **Test Events Mode**, and paste the active **Test Event Code** from Meta Events Manager → Test Events.
3. Tap **Test Connection**.
   - Page Sathi runs local preflight validation first (checking `pixel_id`, `event_name`, `event_time` within 7 days, `event_id`, `action_source`, `event_source_url` & `client_user_agent` when `website`, SHA-256 `external_id`, public IP validation, and `test_event_code`).
   - On HTTP error, Meta's exact `code`, `error_subcode`, `error_user_title`, `error_user_msg`, and `fbtrace_id` are displayed safely with the access token redacted.
   - On HTTP 200 (`events_received >= 1`), status becomes **`TEST_SENT_AWAITING_CONFIRMATION`** — NOT `Verified`.
4. Open **Meta Events Manager → Data Sources → Your Pixel → Test Events** and confirm the `event_id` appeared under your `test_event_code`.
5. Return to Page Sathi and tap **Confirm Seen in Meta Test Events** to mark the workspace **`VERIFIED`**.

---

## 6. Manual UPI Billing Workflow (No AutoPay)

1. Admin sets `Payee Name`, `UPI ID (VPA)`, optional backup `UPI QR image`, and edits plans in **Admin Panel → Settings / Plans**.
   - Default Starter Plan: **₹799 / month**, **3 pages**, **1 Smart Tracking slot**, **100% manual renewal (no AutoPay / e-mandate)**.
2. User opens **Billing**, selects a plan, scans the dynamic `upi://pay` QR (or admin backup QR) or opens their UPI app, completes payment, and submits the **UTR / Reference Number** (plus optional payment screenshot).
3. Payment stays **`PENDING`** — user entitlements do NOT activate on submission. Duplicate UTRs are blocked.
4. Admin opens **Admin Panel → UPI Payments**, inspects the payment proof screenshot, verifies the UTR in their bank/UPI statement, and clicks **Approve** (idempotent — cannot double-activate) or **Reject** (with reason).
5. Admin can also **Grant** complimentary access (with custom expiry, max pages, and Smart Tracking slots) or **Revoke** workspace access with a mandatory audit reason.

---

## 7. Verification & Safe Publishing Checklist

### Running Automated Verification Tests
```bash
gradle :app:testDebugUnitTest
```
Covers:
- First-admin setup & lock, RBAC protection, duplicate UTR rejection, idempotent approval.
- Starter 1-slot Smart Tracking limit & atomic slot move between pages.
- Click-and-return without Telegram join request (0 conversions, 0 Meta events).
- Invalid webhook secret rejection, valid `chat_join_request` attribution, idempotent duplicate `update_id` handling.
- Meta CAPI preflight validation, Graph API v22.0 `Authorization: Bearer`, exact error parsing & secret redaction, `website` vs `chat` `action_source` payloads, and 2-step Test Events verification.
- HTML File Manager missing-asset detection, path-traversal blocking, and ZIP export.

### Before Public Release
1. **Signing**: Configure your release upload keystore via secure CI/CD environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) — never commit keystores or secrets to Git.
2. **Backend Infrastructure**: Deploy your public HTTPS hosting edge, Telegram webhook receiver, and transactional SMTP service, and verify TLS certificates.
3. **Secrets Hygiene**: Keep all production API tokens in encrypted storage / AI Studio Secrets panel. Never hardcode tokens or admin passwords.
4. **Live End-to-End Dry Run**: Test a full flow on a staging channel and Meta Test Events code before switching any workspace from Test Mode to Live Mode.
5. **Play Store Compliance**: Page Sathi uses zero-permission Android Photo Picker (`PickVisualMedia`) and Storage Access Framework (`OpenDocument`/`CreateDocument`) with no broad storage permissions. Ensure your privacy policy URL and data safety declarations accurately disclose Telegram/Meta attribution and consent toggles.
