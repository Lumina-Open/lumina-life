# lumina-life

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android-0284C7?style=for-the-badge&logo=android&logoColor=white" alt="Android" />
  <img src="https://img.shields.io/badge/Version-1.1.0-blueviolet?style=for-the-badge" alt="Version 1.1.0" />
  <img src="https://img.shields.io/badge/Kotlin-2.2.20-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin 2.2" />
  <img src="https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="Material 3" />
  <img src="https://img.shields.io/badge/Privacy-100%25_Offline-059669?style=for-the-badge" alt="Pure Offline" />
  <img src="https://img.shields.io/badge/License-MIT-blue?style=for-the-badge" alt="License MIT" />
</p>

<p align="center">
  <b>A Minimalist, Privacy-First Personal Life Accounting &amp; Ledger Application for Android</b><br/>
  <i>100% Pure Kotlin · Android Material 3 Expressive · 3-Second Lightning Entry with 'Save & Continue' · Expense Calendar &amp; Stream Timeline · Monthly Budget Progress · Multi-Account Net Worth · Pure Canvas Visualizations · Biometric Protection · Zero Ads · Zero Telemetry</i>
</p>

---

## 🌟 Key Features

### ⚡ 3-Second Lightning Entry (极速记账 & 连续录入)
- **Ergonomic Built-in Keypad**: Zero software keyboard layout shifts;
- **Integrated Arithmetic**: Quick `+` and `-` calculations with live evaluated previews directly in the keypad;
- **"Save & Continue" (再记一笔)**: High-efficiency continuous recording without modal re-opening;
- **Multi-Column Category Grid**: Intuitive 5-column category icon grid with tactile feedback;
- **Auxiliary Action Strip**: Native M3 AssistChips for one-tap date picking (Today/Yesterday/Custom via M3 DatePicker), payment account switching, and quick tags;
- **Expense, Income & Transfer**: Native M3 `SingleChoiceSegmentedButtonRow` mode switching.

### 📅 Dual View Modes: Stream Timeline & Expense Calendar (收支日历与流水双视图)
- **Stream Timeline**: Date-grouped ledger feed with daily summary headers;
- **Monthly Expense Calendar**: 7-column calendar grid showing daily expense totals and indicators; click any day to expand its ledger immediately below;
- **Transaction Detail & In-place Editing**: View full transaction metadata, edit amounts/accounts/notes seamlessly, or delete with atomic balance restoration.

### 🎯 Monthly Budget Management (月度预算进度)
- **M3 Linear Progress Indicator**: Real-time spending progress with round stroke caps;
- **Threshold Warnings**: Automatic color transitions (Primary <80%, Amber Warning 80-100%, Crimson Alert >100%);
- **Remaining Budget Computation**: Instant view of remaining quota or over-budget amounts.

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
