# Lumina Ledger (Lumina 账本)

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android-0284C7?style=for-the-badge&logo=android&logoColor=white" alt="Android" />
  <img src="https://img.shields.io/badge/Version-1.0.0-blueviolet?style=for-the-badge" alt="Version 1.0.0" />
  <img src="https://img.shields.io/badge/Kotlin-2.2.20-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.2" />
  <img src="https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Material 3" />
  <img src="https://img.shields.io/badge/Privacy-100%25_Offline-059669?style=for-the-badge" alt="Pure Offline" />
  <img src="https://img.shields.io/badge/License-MIT-blue?style=for-the-badge" alt="License MIT" />
</p>

<p align="center">
  <b>A Minimalist, Privacy-First Personal Accounting &amp; Ledger Application for Android</b><br/>
  <i>100% Pure Kotlin · 3-Second Lightning Entry · Multi-Account Net Worth · Pure Canvas Visualizations · Biometric Protection · Zero Ads · Zero Telemetry</i>
</p>

---

## 🌟 Key Features

### ⚡ 3-Second Lightning Entry (极速记账)
- **Ergonomic Built-in Keypad**: Zero software keyboard layout shifts;
- **Integrated Arithmetic**: Quick `+` and `-` calculations directly in the keypad;
- **Tactile Haptic Feedback**: Subtle vibration on every tap;
- **Expense, Income & Transfer**: Instant one-tap mode switching.

### 💼 Multi-Account & Net Worth Management (多账户资产总览)
- **Net Assets Tracking**: Real-time `Net Worth = Total Assets - Total Liabilities`;
- **Diverse Account Types**: Cash, Bank Cards, Credit Cards, Digital Wallets (WeChat/Alipay), and Investments;
- **Frictionless Transfer**: Atomic balance transfers between any two accounts.

### 📊 Pure Compose Canvas Analytics (硬件加速图表)
- **Interactive Donut Chart**: Dynamic sweep angle animations, category percentage breakdown, and segment selection;
- **Cash Flow Trend Bar Chart**: Side-by-side comparison of income and expenses over the last 6 months;
- **Zero Third-Party Chart Bloat**: 100% written in pure Jetpack Compose Canvas for tiny APK size and instant loading.

### 🔒 Biometric Privacy & Security (隐私与安全)
- **Biometric Lock**: Fingerprint and face authentication prompt on launch or resume;
- **Privacy Mask Mode**: One-tap eye icon hides all sensitive amounts with `¥ ••••••`;
- **Strictly Offline**: No `android.permission.INTERNET` requested. Your financial data never leaves your device.

### 💾 Data Portability & Backup (本地备份与恢复)
- **CSV Export**: Standard CSV file format readable by Microsoft Excel, Apple Numbers, and Google Sheets;
- **Full JSON Snapshot**: Complete backup and one-click restoration for seamless device upgrades.

### 🌓 Dual Dark Themes (Lumina Design System)
- **Slate Charcoal (`#0F172A`)**: Eye-care dark palette tailored for night sessions;
- **AMOLED Pure Black (`#000000`)**: Complete `#000000` dark mode for battery savings on OLED displays;
- **Pure Light**: Clean, high-contrast day theme.

---

## 🛠️ Tech Stack & Architecture

- **Language**: Kotlin 2.2.x
- **UI Framework**: Jetpack Compose Material 3 (Compose BOM 2024.11+)
- **Architecture**: Unidirectional Data Flow (`ViewModel` + `StateFlow` + immutable UI states)
- **Local Persistence**: High-Performance SQLiteOpenHelper with StateFlow reactivity
- **Security**: AndroidX Biometric 1.2+
- **Minimum SDK**: Android 8.0 (API 26+)
- **Target SDK**: Android 16 (API 36)

---

## 🏗️ Build & Verification

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Assemble Release APK (requires unified keystore)
./gradlew assembleRelease
```

---

## 📄 License

Author: **eddy**  
Licensed under the [MIT License](LICENSE).
